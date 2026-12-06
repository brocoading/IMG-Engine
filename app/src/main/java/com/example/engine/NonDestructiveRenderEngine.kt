package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.model.AdjustmentConfig
import com.example.domain.model.BlurMode
import com.example.domain.model.DrawStroke
import com.example.domain.model.DrawToolMode
import com.example.domain.model.EditDocument
import com.example.domain.model.FilterCatalog
import com.example.domain.model.FrameStyle
import com.example.domain.model.OverlayFontStyle
import com.example.domain.model.RedactStyle
import com.example.domain.model.WatermarkPosition
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Singleton
class NonDestructiveRenderEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val spaceTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
    }
    private val jakartaTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull()
    }
    private val monoTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
    }

    suspend fun render(
        source: Bitmap,
        doc: EditDocument,
        subjectMask: Bitmap? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        var working = applyTransform(source, doc)
        working = applyColorAndAdjustments(working, doc)
        working = applyEffects(working, doc, subjectMask)
        working = applyOverlays(working, doc)
        working
    }

    private fun applyTransform(source: Bitmap, doc: EditDocument): Bitmap {
        val t = doc.transform
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)

        val cropL = (t.crop.left.coerceIn(0f, 0.95f) * srcW).roundToInt()
        val cropT = (t.crop.top.coerceIn(0f, 0.95f) * srcH).roundToInt()
        val cropR = (t.crop.right.coerceIn(t.crop.left + 0.05f, 1f) * srcW).roundToInt()
        val cropB = (t.crop.bottom.coerceIn(t.crop.top + 0.05f, 1f) * srcH).roundToInt()
        val cropW = (cropR - cropL).coerceAtLeast(1)
        val cropH = (cropB - cropT).coerceAtLeast(1)

        var current = if (cropL == 0 && cropT == 0 && cropW == srcW && cropH == srcH) {
            source.copy(Bitmap.Config.ARGB_8888, true)
        } else {
            Bitmap.createBitmap(source, cropL, cropT, cropW, cropH).copy(Bitmap.Config.ARGB_8888, true)
        }

        // Rotation, flip, straighten
        val totalAngle = (t.rotation90Count % 4) * 90f + t.straightenDegrees
        if (totalAngle != 0f || t.flipHorizontal || t.flipVertical) {
            val matrix = Matrix().apply {
                postScale(if (t.flipHorizontal) -1f else 1f, if (t.flipVertical) -1f else 1f)
                postRotate(totalAngle)
            }
            val transformed = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
            if (transformed != current) current.recycle()
            current = transformed
        }

        // Perspective keystone warp
        if (abs(t.perspectiveX) > 0.005f || abs(t.perspectiveY) > 0.005f) {
            val w = current.width.toFloat()
            val h = current.height.toFloat()
            val dx = t.perspectiveX * w * 0.45f
            val dy = t.perspectiveY * h * 0.45f
            val srcPts = floatArrayOf(0f, 0f, w, 0f, 0f, h, w, h)
            val dstPts = floatArrayOf(
                max(0f, dx), max(0f, dy),
                min(w, w - dx), max(0f, -dy),
                max(0f, -dx), min(h, h + dy),
                min(w, w + dx), min(h, h - dy)
            )
            val polyMatrix = Matrix().apply { setPolyToPoly(srcPts, 0, dstPts, 0, 4) }
            val out = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawBitmap(current, polyMatrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            current.recycle()
            current = out
        }

        // Resize if specified
        if (t.targetWidth > 0 || t.targetHeight > 0) {
            val (tw, th) = ImageMath.computeTargetDimensions(
                current.width,
                current.height,
                t.targetWidth,
                t.targetHeight,
                t.lockAspect
            )
            if (tw != current.width || th != current.height) {
                val resized = Bitmap.createScaledBitmap(current, tw, th, true)
                if (resized != current) current.recycle()
                current = resized
            }
        }
        return current
    }

    private fun applyColorAndAdjustments(bitmap: Bitmap, doc: EditDocument): Bitmap {
        val adj = doc.adjustments
        val lutPreset = FilterCatalog.byId(doc.filterId)
        val filterMix = doc.filterIntensity.coerceIn(0f, 1f)

        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Compose ColorMatrix: Exposure + Brightness + Contrast + Saturation + Warmth/Tint + Hue + LUT
        val cm = ColorMatrix()
        val exposureScale = 2f.pow(adj.exposure)
        val brightnessOffset = adj.brightness * 1.2f + (lutPreset.brightness * filterMix)
        val contrastScale = ((100f + adj.contrast) / 100f).coerceIn(0.2f, 2.5f) *
            (1f + (lutPreset.contrast - 1f) * filterMix)
        val translate = 128f * (1f - contrastScale) + brightnessOffset

        val warm = adj.warmth * 0.45f + (lutPreset.warmth * filterMix * 0.45f)
        val tint = adj.tint * 0.4f + (lutPreset.tint * filterMix * 0.4f)

        val baseMat = floatArrayOf(
            contrastScale * exposureScale + warm * 0.002f, 0f, 0f, 0f, translate + warm,
            0f, contrastScale * exposureScale - tint * 0.002f, 0f, 0f, translate - tint,
            0f, 0f, contrastScale * exposureScale - warm * 0.002f, 0f, translate - warm,
            0f, 0f, 0f, 1f, 0f
        )
        cm.postConcat(ColorMatrix(baseMat))

        val satValue = ((100f + adj.saturation) / 100f).coerceIn(0f, 2.5f) *
            (if (lutPreset.mono) 1f - filterMix else (1f + (lutPreset.saturation - 1f) * filterMix))
        val satCm = ColorMatrix().apply { setSaturation(satValue) }
        cm.postConcat(satCm)

        if (abs(adj.hue) > 0.5f) {
            cm.postConcat(hueRotationMatrix(adj.hue))
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        bitmap.recycle()

        // Fast per-pixel pass for Curves, Highlights/Shadows, Vibrance, HSL mixer, Fade/Sepia, Grain
        val needsPixelPass = hasNonDefaultPixelOps(adj, lutPreset.fadeBlack * filterMix, lutPreset.sepia * filterMix)
        if (needsPixelPass) {
            applyPixelTonePass(out, adj, lutPreset.fadeBlack * filterMix, lutPreset.sepia * filterMix)
        }

        // Clarity & Sharpness convolution
        val crisp = (adj.sharpness + adj.clarity * 0.65f).coerceIn(0f, 130f)
        if (crisp > 2f) {
            val sharpened = applyUnsharpMask(out, crisp / 100f)
            out.recycle()
            return applyVignette(sharpened, adj.vignette)
        }

        return applyVignette(out, adj.vignette)
    }

    private fun hasNonDefaultPixelOps(
        adj: AdjustmentConfig,
        fadeBlack: Float,
        sepia: Float
    ): Boolean {
        val defaultCurve = AdjustmentConfig.defaultCurve()
        return abs(adj.highlights) > 0.5f ||
            abs(adj.shadows) > 0.5f ||
            abs(adj.vibrance) > 0.5f ||
            adj.grain > 0.5f ||
            fadeBlack > 0.5f ||
            sepia > 0.02f ||
            adj.masterCurve != defaultCurve ||
            adj.redCurve != defaultCurve ||
            adj.greenCurve != defaultCurve ||
            adj.blueCurve != defaultCurve ||
            adj.hslBands.any { abs(it.hueShift) > 0.5f || abs(it.saturation) > 0.5f || abs(it.luminance) > 0.5f }
    }

    private fun applyPixelTonePass(
        bitmap: Bitmap,
        adj: AdjustmentConfig,
        fadeBlack: Float,
        sepia: Float
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val mLut = ImageMath.evaluateCurveLut(adj.masterCurve)
        val rLut = ImageMath.evaluateCurveLut(adj.redCurve)
        val gLut = ImageMath.evaluateCurveLut(adj.greenCurve)
        val bLut = ImageMath.evaluateCurveLut(adj.blueCurve)

        val hasHsl = adj.hslBands.any {
            abs(it.hueShift) > 0.5f || abs(it.saturation) > 0.5f || abs(it.luminance) > 0.5f
        }
        val hsl = FloatArray(3)
        val vibFactor = adj.vibrance / 100f
        val shadowLift = adj.shadows * 0.55f
        val highlightRecover = adj.highlights * 0.55f
        val grainAmp = (adj.grain * 0.45f).toInt()
        var seed = 1337

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue

            var r = mLut[rLut[(c ushr 16) and 0xFF]]
            var g = mLut[gLut[(c ushr 8) and 0xFF]]
            var b = mLut[bLut[c and 0xFF]]

            // Highlights & Shadows
            if (abs(shadowLift) > 0.5f || abs(highlightRecover) > 0.5f) {
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val sWeight = (1f - lum) * (1f - lum)
                val hWeight = lum * lum
                val delta = shadowLift * sWeight + highlightRecover * hWeight
                r = (r + delta).roundToInt().coerceIn(0, 255)
                g = (g + delta).roundToInt().coerceIn(0, 255)
                b = (b + delta).roundToInt().coerceIn(0, 255)
            }

            // Vibrance (boosts less-saturated colors preferentially)
            if (abs(vibFactor) > 0.01f) {
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val sat = if (maxC == 0) 0f else (maxC - minC) / 255f
                val boost = 1f + vibFactor * (1f - sat)
                val avg = (r + g + b) / 3f
                r = (avg + (r - avg) * boost).roundToInt().coerceIn(0, 255)
                g = (avg + (g - avg) * boost).roundToInt().coerceIn(0, 255)
                b = (avg + (b - avg) * boost).roundToInt().coerceIn(0, 255)
            }

            // 8-band HSL mixer
            if (hasHsl) {
                ImageMath.rgbToHsl(r, g, b, hsl)
                if (hsl[1] > 0.03f) {
                    val bandIdx = (((hsl[0] + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
                    val band = adj.hslBands[bandIdx]
                    val newH = hsl[0] + band.hueShift
                    val newS = (hsl[1] * (1f + band.saturation / 100f)).coerceIn(0f, 1f)
                    val newL = (hsl[2] + band.luminance / 220f).coerceIn(0f, 1f)
                    val packed = ImageMath.hslToRgb(newH, newS, newL)
                    r = (packed ushr 16) and 0xFF
                    g = (packed ushr 8) and 0xFF
                    b = packed and 0xFF
                }
            }

            // Sepia & Fade Black
            if (sepia > 0.01f) {
                val sr = (r * 0.393f + g * 0.769f + b * 0.189f).coerceAtMost(255f)
                val sg = (r * 0.349f + g * 0.686f + b * 0.168f).coerceAtMost(255f)
                val sb = (r * 0.272f + g * 0.534f + b * 0.131f).coerceAtMost(255f)
                r = (r + (sr - r) * sepia).roundToInt().coerceIn(0, 255)
                g = (g + (sg - g) * sepia).roundToInt().coerceIn(0, 255)
                b = (b + (sb - b) * sepia).roundToInt().coerceIn(0, 255)
            }
            if (fadeBlack > 0.5f) {
                val f = fadeBlack.roundToInt()
                r = max(f, r)
                g = max(f, g)
                b = max(f, b)
            }

            // Film grain
            if (grainAmp > 0) {
                seed = (seed * 1664525 + 1013904223)
                val noise = ((seed shr 16) and 0xFF) - 128
                val gDelta = (noise * grainAmp) / 128
                r = (r + gDelta).coerceIn(0, 255)
                g = (g + gDelta).coerceIn(0, 255)
                b = (b + gDelta).coerceIn(0, 255)
            }

            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applyVignette(bitmap: Bitmap, vignetteAmount: Float): Bitmap {
        if (vignetteAmount <= 1f) return bitmap
        val canvas = Canvas(bitmap)
        val cx = bitmap.width * 0.5f
        val cy = bitmap.height * 0.5f
        val radius = max(bitmap.width, bitmap.height) * 0.72f
        val alpha = ((vignetteAmount / 100f) * 215).roundToInt().coerceIn(0, 220)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        return bitmap
    }

    private fun applyEffects(bitmap: Bitmap, doc: EditDocument, subjectMask: Bitmap?): Bitmap {
        var current = bitmap
        val fx = doc.effects

        // Background removal / replacement via ML Kit mask
        if (fx.removeBackground && subjectMask != null) {
            val w = current.width
            val h = current.height
            val scaledMask = if (subjectMask.width != w || subjectMask.height != h) {
                Bitmap.createScaledBitmap(subjectMask, w, h, true)
            } else subjectMask

            val curPx = IntArray(w * h)
            val maskPx = IntArray(w * h)
            val outPx = IntArray(w * h)
            current.getPixels(curPx, 0, w, 0, 0, w, h)
            scaledMask.getPixels(maskPx, 0, w, 0, 0, w, h)

            val bgArgb = fx.replacementBgArgb?.toInt()
            val bgA = if (bgArgb != null) (bgArgb ushr 24) and 0xFF else 0
            val bgR = if (bgArgb != null) (bgArgb ushr 16) and 0xFF else 0
            val bgG = if (bgArgb != null) (bgArgb ushr 8) and 0xFF else 0
            val bgB = if (bgArgb != null) bgArgb and 0xFF else 0

            for (i in curPx.indices) {
                val c = curPx[i]
                val maskAlpha = (maskPx[i] ushr 24) and 0xFF
                val srcA = (c ushr 24) and 0xFF
                val fgA = (srcA * maskAlpha) / 255
                if (bgArgb == null) {
                    outPx[i] = (fgA shl 24) or (c and 0x00FFFFFF)
                } else {
                    val t = fgA / 255f
                    val inv = 1f - t
                    val sr = (c ushr 16) and 0xFF
                    val sg = (c ushr 8) and 0xFF
                    val sb = c and 0xFF
                    val outA = (fgA + bgA * inv).roundToInt().coerceIn(0, 255)
                    val outR = (sr * t + bgR * inv).roundToInt().coerceIn(0, 255)
                    val outG = (sg * t + bgG * inv).roundToInt().coerceIn(0, 255)
                    val outB = (sb * t + bgB * inv).roundToInt().coerceIn(0, 255)
                    outPx[i] = (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }

            val resultBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPx, 0, w, 0, 0, w, h)
            }
            if (scaledMask != subjectMask) scaledMask.recycle()
            current.recycle()
            current = resultBmp
        }

        // Blur modes
        val radius = (fx.blurIntensity * 22f).roundToInt().coerceIn(1, 24)
        when (fx.blurMode) {
            BlurMode.NONE -> Unit
            BlurMode.GAUSSIAN -> {
                val blurred = fastStackBlur(current, radius)
                current.recycle()
                current = blurred
            }
            BlurMode.MOTION -> {
                val motion = applyMotionBlur(current, radius)
                current.recycle()
                current = motion
            }
            BlurMode.TILT_SHIFT -> {
                val blurred = fastStackBlur(current, radius)
                val out = current.copy(Bitmap.Config.ARGB_8888, true)
                val w = out.width
                val h = out.height
                val origPx = IntArray(w * h)
                val blurPx = IntArray(w * h)
                out.getPixels(origPx, 0, w, 0, 0, w, h)
                blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
                val center = fx.tiltCenterY * h
                val halfBand = (fx.tiltBandWidth * 0.5f * h).coerceAtLeast(12f)
                for (y in 0 until h) {
                    val dist = abs(y - center)
                    val mix = ((dist - halfBand) / (halfBand * 1.2f)).coerceIn(0f, 1f)
                    if (mix > 0.01f) {
                        val rowOffset = y * w
                        for (x in 0 until w) {
                            val idx = rowOffset + x
                            origPx[idx] = lerpColor(origPx[idx], blurPx[idx], mix)
                        }
                    }
                }
                out.setPixels(origPx, 0, w, 0, 0, w, h)
                blurred.recycle()
                current.recycle()
                current = out
            }
            BlurMode.SUBJECT_BLUR -> {
                val blurred = fastStackBlur(current, radius)
                val out = blurred.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(out)
                if (subjectMask != null) {
                    val scaledMask = if (subjectMask.width != current.width || subjectMask.height != current.height) {
                        Bitmap.createScaledBitmap(subjectMask, current.width, current.height, true)
                    } else subjectMask
                    val fg = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
                    val fgCanvas = Canvas(fg)
                    fgCanvas.drawBitmap(current, 0f, 0f, null)
                    fgCanvas.drawBitmap(
                        scaledMask,
                        0f,
                        0f,
                        Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
                    )
                    canvas.drawBitmap(fg, 0f, 0f, null)
                    fg.recycle()
                    if (scaledMask != subjectMask) scaledMask.recycle()
                } else {
                    // Fallback radial portrait focus when mask isn't supplied yet
                    val fg = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
                    val fgCanvas = Canvas(fg)
                    val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            current.width * 0.5f,
                            current.height * 0.45f,
                            min(current.width, current.height) * 0.45f,
                            intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                            floatArrayOf(0f, 0.55f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    fgCanvas.drawRect(0f, 0f, current.width.toFloat(), current.height.toFloat(), maskPaint)
                    fgCanvas.drawBitmap(
                        current,
                        0f,
                        0f,
                        Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
                    )
                    canvas.drawBitmap(fg, 0f, 0f, null)
                    fg.recycle()
                }
                blurred.recycle()
                current.recycle()
                current = out
            }
        }

        // Redact / Pixelate / Mosaic regions
        if (fx.redactRegions.isNotEmpty()) {
            val canvas = Canvas(current)
            for (region in fx.redactRegions) {
                val left = (region.rect.left.coerceIn(0f, 0.99f) * current.width).roundToInt()
                val top = (region.rect.top.coerceIn(0f, 0.99f) * current.height).roundToInt()
                val right = (region.rect.right.coerceIn(region.rect.left + 0.01f, 1f) * current.width).roundToInt()
                val bottom = (region.rect.bottom.coerceIn(region.rect.top + 0.01f, 1f) * current.height).roundToInt()
                val rw = (right - left).coerceAtLeast(2)
                val rh = (bottom - top).coerceAtLeast(2)
                when (region.style) {
                    RedactStyle.SOLID_BLACK -> {
                        canvas.drawRect(
                            left.toFloat(),
                            top.toFloat(),
                            right.toFloat(),
                            bottom.toFloat(),
                            Paint().apply { color = Color.BLACK }
                        )
                    }
                    RedactStyle.PIXELATE -> {
                        val sub = Bitmap.createBitmap(current, left, top, rw, rh)
                        val blockDiv = (8 + (region.strength * 24)).roundToInt().coerceAtLeast(4)
                        val tinyW = (rw / blockDiv).coerceAtLeast(2)
                        val tinyH = (rh / blockDiv).coerceAtLeast(2)
                        val tiny = Bitmap.createScaledBitmap(sub, tinyW, tinyH, false)
                        val pixelated = Bitmap.createScaledBitmap(tiny, rw, rh, false)
                        canvas.drawBitmap(pixelated, left.toFloat(), top.toFloat(), null)
                        sub.recycle()
                        tiny.recycle()
                        pixelated.recycle()
                    }
                    RedactStyle.BLUR_PATCH -> {
                        val sub = Bitmap.createBitmap(current, left, top, rw, rh)
                        val blurredSub = fastStackBlur(sub, 14)
                        canvas.drawBitmap(blurredSub, left.toFloat(), top.toFloat(), null)
                        sub.recycle()
                        blurredSub.recycle()
                    }
                }
            }
        }

        return current
    }

    private fun applyOverlays(bitmap: Bitmap, doc: EditDocument): Bitmap {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()

        // 1. Vector Draw Strokes (on isolated layer so ERASER removes ink without punching background)
        if (doc.strokes.isNotEmpty()) {
            val inkLayer = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val inkCanvas = Canvas(inkLayer)
            for (stroke in doc.strokes) {
                drawStroke(inkCanvas, stroke, w, h)
            }
            Canvas(bitmap).drawBitmap(inkLayer, 0f, 0f, null)
            inkLayer.recycle()
        }

        val canvas = Canvas(bitmap)

        // 2. Text Overlays
        for (item in doc.texts) {
            val tf = when (item.fontStyle) {
                OverlayFontStyle.DISPLAY -> spaceTypeface
                OverlayFontStyle.SANS -> jakartaTypeface
                OverlayFontStyle.MONO -> monoTypeface
            }
            val textSizePx = min(w, h) * 0.065f * item.scale
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.colorArgb.toInt()
                textSize = textSizePx
                typeface = tf
                textAlign = Paint.Align.CENTER
                if (item.shadowEnabled) {
                    setShadowLayer(textSizePx * 0.14f, 0f, textSizePx * 0.08f, Color.argb(170, 0, 0, 0))
                }
            }
            val strokePaint = if (item.strokeWidth > 0.5f) {
                Paint(fillPaint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = item.strokeWidth * (textSizePx / 48f)
                    strokeJoin = Paint.Join.ROUND
                    color = item.strokeColorArgb.toInt()
                    clearShadowLayer()
                }
            } else null

            val cx = item.xNorm * w
            val cy = item.yNorm * h
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(item.rotationDeg)
            if (abs(item.curveAmount) > 0.05f) {
                val radius = (min(w, h) * 0.45f) / abs(item.curveAmount).coerceAtLeast(0.15f)
                val path = Path()
                val sweep = 110f * abs(item.curveAmount)
                if (item.curveAmount > 0f) {
                    val oval = RectF(-radius, 0f, radius, radius * 2f)
                    path.addArc(oval, -90f - sweep / 2f, sweep)
                } else {
                    val oval = RectF(-radius, -radius * 2f, radius, 0f)
                    path.addArc(oval, 90f + sweep / 2f, -sweep)
                }
                strokePaint?.let { canvas.drawTextOnPath(item.text, path, 0f, 0f, it) }
                canvas.drawTextOnPath(item.text, path, 0f, 0f, fillPaint)
            } else {
                val baseline = -(fillPaint.descent() + fillPaint.ascent()) * 0.5f
                strokePaint?.let { canvas.drawText(item.text, 0f, baseline, it) }
                canvas.drawText(item.text, 0f, baseline, fillPaint)
            }
            canvas.restore()
        }

        // 3. Stickers & Emoji Overlays
        for (sticker in doc.stickers) {
            val sizePx = min(w, h) * 0.14f * sticker.scale
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = sizePx
                textAlign = Paint.Align.CENTER
            }
            canvas.save()
            canvas.translate(sticker.xNorm * w, sticker.yNorm * h)
            canvas.rotate(sticker.rotationDeg)
            val baseline = -(paint.descent() + paint.ascent()) * 0.5f
            canvas.drawText(sticker.symbol, 0f, baseline, paint)
            canvas.restore()
        }

        // 4. Watermark
        if (doc.watermark.enabled && doc.watermark.text.isNotBlank()) {
            drawWatermark(canvas, doc, w, h)
        }

        // 5. Frame & Border
        val frame = doc.frame
        if (frame.style != FrameStyle.NONE) {
            return applyFrame(bitmap, frame.style, frame.thicknessNorm, frame.colorArgb.toInt())
        }

        return bitmap
    }

    private fun drawStroke(canvas: Canvas, stroke: DrawStroke, w: Float, h: Float) {
        if (stroke.points.isEmpty()) return
        val strokePx = (min(w, h) * stroke.widthNorm).coerceAtLeast(3f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = strokePx
            style = Paint.Style.STROKE
            color = stroke.colorArgb.toInt()
        }
        when (stroke.mode) {
            DrawToolMode.HIGHLIGHTER -> {
                paint.alpha = 115
                paint.strokeWidth = strokePx * 2.2f
            }
            DrawToolMode.ERASER -> {
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                paint.strokeWidth = strokePx * 2.4f
            }
            else -> Unit
        }
        val pts = stroke.points
        when (stroke.mode) {
            DrawToolMode.BRUSH, DrawToolMode.HIGHLIGHTER, DrawToolMode.ERASER -> {
                val path = Path()
                path.moveTo(pts.first().x * w, pts.first().y * h)
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].x * w, pts[i].y * h)
                }
                if (pts.size == 1) {
                    path.lineTo(pts.first().x * w + 0.5f, pts.first().y * h + 0.5f)
                }
                canvas.drawPath(path, paint)
            }
            DrawToolMode.LINE -> {
                val a = pts.first()
                val b = pts.last()
                canvas.drawLine(a.x * w, a.y * h, b.x * w, b.y * h, paint)
            }
            DrawToolMode.RECT -> {
                val a = pts.first()
                val b = pts.last()
                canvas.drawRect(
                    min(a.x, b.x) * w,
                    min(a.y, b.y) * h,
                    max(a.x, b.x) * w,
                    max(a.y, b.y) * h,
                    paint
                )
            }
            DrawToolMode.CIRCLE -> {
                val a = pts.first()
                val b = pts.last()
                canvas.drawOval(
                    RectF(
                        min(a.x, b.x) * w,
                        min(a.y, b.y) * h,
                        max(a.x, b.x) * w,
                        max(a.y, b.y) * h
                    ),
                    paint
                )
            }
            DrawToolMode.ARROW -> {
                val a = pts.first()
                val b = pts.last()
                val x1 = a.x * w
                val y1 = a.y * h
                val x2 = b.x * w
                val y2 = b.y * h
                canvas.drawLine(x1, y1, x2, y2, paint)
                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val headLen = strokePx * 4.2f
                val p1x = (x2 - headLen * cos(angle - PI / 6)).toFloat()
                val p1y = (y2 - headLen * sin(angle - PI / 6)).toFloat()
                val p2x = (x2 - headLen * cos(angle + PI / 6)).toFloat()
                val p2y = (y2 - headLen * sin(angle + PI / 6)).toFloat()
                canvas.drawLine(x2, y2, p1x, p1y, paint)
                canvas.drawLine(x2, y2, p2x, p2y, paint)
            }
        }
    }

    private fun drawWatermark(canvas: Canvas, doc: EditDocument, w: Float, h: Float) {
        val wm = doc.watermark
        val textSizePx = (min(w, h) * 0.042f * wm.scale).coerceAtLeast(14f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = wm.colorArgb.toInt()
            alpha = (wm.opacity.coerceIn(0.05f, 1f) * 255).roundToInt()
            textSize = textSizePx
            typeface = spaceTypeface
            setShadowLayer(4f, 1f, 2f, Color.argb(120, 0, 0, 0))
        }
        val pad = min(w, h) * 0.04f
        when (wm.position) {
            WatermarkPosition.BOTTOM_RIGHT -> {
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(wm.text, w - pad, h - pad, paint)
            }
            WatermarkPosition.BOTTOM_LEFT -> {
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText(wm.text, pad, h - pad, paint)
            }
            WatermarkPosition.TOP_RIGHT -> {
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(wm.text, w - pad, pad + textSizePx, paint)
            }
            WatermarkPosition.TOP_LEFT -> {
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText(wm.text, pad, pad + textSizePx, paint)
            }
            WatermarkPosition.CENTER -> {
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(wm.text, w * 0.5f, h * 0.5f, paint)
            }
            WatermarkPosition.TILED -> {
                paint.textAlign = Paint.Align.CENTER
                val stepX = max(w / 3f, paint.measureText(wm.text) * 1.4f)
                val stepY = max(h / 4f, textSizePx * 3.2f)
                var y = stepY * 0.5f
                while (y < h + stepY) {
                    var x = stepX * 0.4f
                    while (x < w + stepX) {
                        canvas.save()
                        canvas.translate(x, y)
                        canvas.rotate(-25f)
                        canvas.drawText(wm.text, 0f, 0f, paint)
                        canvas.restore()
                        x += stepX
                    }
                    y += stepY
                }
            }
        }
    }

    private fun applyFrame(bitmap: Bitmap, style: FrameStyle, thicknessNorm: Float, colorInt: Int): Bitmap {
        val border = (min(bitmap.width, bitmap.height) * thicknessNorm).roundToInt().coerceAtLeast(8)
        val bottomExtra = if (style == FrameStyle.POLAROID) border * 3 else border
        val newW = bitmap.width + border * 2
        val newH = bitmap.height + border + bottomExtra
        val out = Bitmap.createBitmap(newW, newH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val bg = when (style) {
            FrameStyle.CLASSIC_WHITE, FrameStyle.POLAROID -> Color.WHITE
            FrameStyle.DARK_GALLERY -> Color.rgb(18, 20, 28)
            FrameStyle.ROUNDED_CARD -> colorInt
            FrameStyle.NEON_INDIGO -> Color.rgb(79, 70, 229)
            FrameStyle.NONE -> colorInt
        }
        c.drawColor(bg)
        if (style == FrameStyle.ROUNDED_CARD || style == FrameStyle.NEON_INDIGO) {
            val rect = RectF(
                border.toFloat(),
                border.toFloat(),
                (newW - border).toFloat(),
                (newH - bottomExtra).toFloat()
            )
            val radius = border * 0.9f
            val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
            c.save()
            c.clipPath(path)
            c.drawBitmap(bitmap, border.toFloat(), border.toFloat(), null)
            c.restore()
            if (style == FrameStyle.NEON_INDIGO) {
                c.drawRoundRect(
                    rect,
                    radius,
                    radius,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE
                        strokeWidth = max(4f, border * 0.25f)
                        color = Color.rgb(6, 182, 212)
                        pathEffect = DashPathEffect(floatArrayOf(28f, 10f), 0f)
                    }
                )
            }
        } else {
            c.drawBitmap(bitmap, border.toFloat(), border.toFloat(), null)
        }
        bitmap.recycle()
        return out
    }

    private fun hueRotationMatrix(degrees: Float): ColorMatrix {
        val rad = Math.toRadians(degrees.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        val mat = floatArrayOf(
            lumR + cosA * (1 - lumR) + sinA * (-lumR), lumG + cosA * (-lumG) + sinA * (-lumG), lumB + cosA * (-lumB) + sinA * (1 - lumB), 0f, 0f,
            lumR + cosA * (-lumR) + sinA * 0.143f, lumG + cosA * (1 - lumG) + sinA * 0.140f, lumB + cosA * (-lumB) + sinA * (-0.283f), 0f, 0f,
            lumR + cosA * (-lumR) + sinA * (-(1 - lumR)), lumG + cosA * (-lumG) + sinA * lumG, lumB + cosA * (1 - lumB) + sinA * lumB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        return ColorMatrix(mat)
    }

    private fun applyUnsharpMask(src: Bitmap, amount: Float): Bitmap {
        val blurred = fastStackBlur(src, 2)
        val w = src.width
        val h = src.height
        val sPx = IntArray(w * h)
        val bPx = IntArray(w * h)
        src.getPixels(sPx, 0, w, 0, 0, w, h)
        blurred.getPixels(bPx, 0, w, 0, 0, w, h)
        blurred.recycle()

        val k = amount * 1.15f
        for (i in sPx.indices) {
            val sc = sPx[i]
            val bc = bPx[i]
            val a = (sc ushr 24) and 0xFF
            val sr = (sc ushr 16) and 0xFF
            val sg = (sc ushr 8) and 0xFF
            val sb = sc and 0xFF
            val br = (bc ushr 16) and 0xFF
            val bg = (bc ushr 8) and 0xFF
            val bb = bc and 0xFF
            val r = (sr + k * (sr - br)).roundToInt().coerceIn(0, 255)
            val g = (sg + k * (sg - bg)).roundToInt().coerceIn(0, 255)
            val b = (sb + k * (sb - bb)).roundToInt().coerceIn(0, 255)
            sPx[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(sPx, 0, w, 0, 0, w, h)
        }
    }

    private fun applyMotionBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val sPx = IntArray(w * h)
        val dPx = IntArray(w * h)
        src.getPixels(sPx, 0, w, 0, 0, w, h)
        val span = radius.coerceIn(1, 20)
        val count = span * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                var aSum = 0
                for (dx in -span..span) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val c = sPx[row + sx]
                    aSum += (c ushr 24) and 0xFF
                    rSum += (c ushr 16) and 0xFF
                    gSum += (c ushr 8) and 0xFF
                    bSum += c and 0xFF
                }
                dPx[row + x] = ((aSum / count) shl 24) or ((rSum / count) shl 16) or ((gSum / count) shl 8) or (bSum / count)
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dPx, 0, w, 0, 0, w, h)
        }
    }

    fun fastStackBlur(src: Bitmap, radius: Int): Bitmap {
        val r = radius.coerceIn(1, 25)
        val downscale = if (max(src.width, src.height) > 900 && r > 6) 2 else 1
        val work = if (downscale > 1) {
            Bitmap.createScaledBitmap(
                src,
                (src.width / downscale).coerceAtLeast(1),
                (src.height / downscale).coerceAtLeast(1),
                true
            )
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true)
        }
        val effR = (r / downscale).coerceAtLeast(1)
        boxBlurPass(work, effR)
        boxBlurPass(work, effR)
        return if (downscale > 1) {
            val up = Bitmap.createScaledBitmap(work, src.width, src.height, true)
            work.recycle()
            up
        } else work
    }

    private fun boxBlurPass(bmp: Bitmap, radius: Int) {
        val w = bmp.width
        val h = bmp.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        bmp.getPixels(pix, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        // Horizontal
        for (y in 0 until h) {
            val row = y * w
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = pix[row + i.coerceIn(0, w - 1)]
                aSum += (c ushr 24) and 0xFF
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val add = pix[row + (x + radius + 1).coerceIn(0, w - 1)]
                val rem = pix[row + (x - radius).coerceIn(0, w - 1)]
                aSum += ((add ushr 24) and 0xFF) - ((rem ushr 24) and 0xFF)
                rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                bSum += (add and 0xFF) - (rem and 0xFF)
            }
        }
        // Vertical
        for (x in 0 until w) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                aSum += (c ushr 24) and 0xFF
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                pix[y * w + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val add = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                val rem = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                aSum += ((add ushr 24) and 0xFF) - ((rem ushr 24) and 0xFF)
                rSum += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                gSum += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                bSum += (add and 0xFF) - (rem and 0xFF)
            }
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h)
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val inv = 1f - t
        val a = (((c1 ushr 24) and 0xFF) * inv + ((c2 ushr 24) and 0xFF) * t).roundToInt()
        val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).roundToInt()
        val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).roundToInt()
        val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).roundToInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
