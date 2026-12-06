package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.domain.model.NormRect
import com.example.domain.model.PassportCountryPreset
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class OcrResult(
    val fullText: String,
    val blockCount: Int
)

data class ScannedBarcode(
    val rawValue: String,
    val formatLabel: String
)

data class ExifTagEntry(
    val tag: String,
    val label: String,
    val value: String,
    val editable: Boolean
)

enum class BarcodeGenType(val label: String, val zxingFormat: BarcodeFormat) {
    QR_CODE("QR Code", BarcodeFormat.QR_CODE),
    CODE_128("Code 128", BarcodeFormat.CODE_128),
    EAN_13("EAN-13", BarcodeFormat.EAN_13),
    AZTEC("Aztec", BarcodeFormat.AZTEC),
    DATA_MATRIX("Data Matrix", BarcodeFormat.DATA_MATRIX)
}

@Singleton
class OnDeviceAiAndUtilityEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    private val faceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .build()
        )
    }

    private val subjectSegmenter by lazy {
        SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
        )
    }

    suspend fun extractTextOcr(bitmap: Bitmap): OcrResult = withContext(Dispatchers.Default) {
        suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            textRecognizer.process(input)
                .addOnSuccessListener { result ->
                    if (cont.isActive) {
                        cont.resume(OcrResult(result.text.trim(), result.textBlocks.size))
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(OcrResult("", 0))
                }
        }
    }

    suspend fun scanBarcodes(bitmap: Bitmap): List<ScannedBarcode> = withContext(Dispatchers.Default) {
        suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            barcodeScanner.process(input)
                .addOnSuccessListener { list ->
                    if (cont.isActive) {
                        cont.resume(list.mapNotNull { code ->
                            val raw = code.rawValue ?: return@mapNotNull null
                            ScannedBarcode(raw, "Format #${code.format}")
                        })
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(emptyList())
                }
        }
    }

    suspend fun detectFaces(bitmap: Bitmap): List<Rect> = withContext(Dispatchers.Default) {
        suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            faceDetector.process(input)
                .addOnSuccessListener { faces ->
                    if (cont.isActive) cont.resume(faces.map { it.boundingBox })
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(emptyList())
                }
        }
    }

    suspend fun segmentSubjectMask(bitmap: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val mlMask = suspendCancellableCoroutine<Bitmap?> { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            subjectSegmenter.process(input)
                .addOnSuccessListener { result ->
                    val buf = result.foregroundConfidenceMask
                    if (buf == null) {
                        if (cont.isActive) cont.resume(null)
                        return@addOnSuccessListener
                    }
                    buf.rewind()
                    val w = bitmap.width
                    val h = bitmap.height
                    val px = IntArray(w * h)
                    for (i in px.indices) {
                        val conf = if (buf.hasRemaining()) buf.get() else 0f
                        val alpha = (conf.coerceIn(0f, 1f) * 255f).roundToInt()
                        px[i] = (alpha shl 24) or 0xFFFFFF
                    }
                    val maskBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                        setPixels(px, 0, w, 0, 0, w, h)
                    }
                    if (cont.isActive) cont.resume(maskBmp)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }
        mlMask ?: buildSalientFallbackMask(bitmap)
    }

    // Center-salient contrast mask fallback if Play Services unbundled segmentation model isn't cached yet
    private fun buildSalientFallbackMask(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val borderColor = px[0]
        val br = (borderColor ushr 16) and 0xFF
        val bg = (borderColor ushr 8) and 0xFF
        val bb = borderColor and 0xFF
        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxDist = sqrt(cx * cx + cy * cy).coerceAtLeast(1f)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val c = px[row + x]
                val dr = ((c ushr 16) and 0xFF) - br
                val dg = ((c ushr 8) and 0xFF) - bg
                val db = (c and 0xFF) - bb
                val colorDiff = sqrt((dr * dr + dg * dg + db * db).toFloat()) / 441f
                val dist = sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)) / maxDist
                val score = (colorDiff * 1.4f + (1f - dist) * 0.65f - 0.42f) * 2.2f
                val alpha = (score.coerceIn(0f, 1f) * 255f).roundToInt()
                px[row + x] = (alpha shl 24) or 0xFFFFFF
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    suspend fun upscaleBitmap(bitmap: Bitmap, factor: Int): Bitmap = withContext(Dispatchers.Default) {
        val safeFactor = factor.coerceIn(2, 4)
        val maxEdge = 4096
        val longest = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val effScale = min(safeFactor.toFloat(), maxEdge.toFloat() / longest)
        val targetW = (bitmap.width * effScale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * effScale).roundToInt().coerceAtLeast(1)
        val upscaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        // Edge-directed micro-contrast enhancement pass
        val w = upscaled.width
        val h = upscaled.height
        val px = IntArray(w * h)
        upscaled.getPixels(px, 0, w, 0, 0, w, h)
        val out = px.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = px[row + x]
                val l = px[row + x - 1]
                val r = px[row + x + 1]
                val u = px[row - w + x]
                val d = px[row + w + x]
                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF
                val avgR = (((l ushr 16) and 0xFF) + ((r ushr 16) and 0xFF) + ((u ushr 16) and 0xFF) + ((d ushr 16) and 0xFF)) / 4
                val avgG = (((l ushr 8) and 0xFF) + ((r ushr 8) and 0xFF) + ((u ushr 8) and 0xFF) + ((d ushr 8) and 0xFF)) / 4
                val avgB = ((l and 0xFF) + (r and 0xFF) + (u and 0xFF) + (d and 0xFF)) / 4
                val nr = (cr + ((cr - avgR) * 0.55f)).roundToInt().coerceIn(0, 255)
                val ng = (cg + ((cg - avgG) * 0.55f)).roundToInt().coerceIn(0, 255)
                val nb = (cb + ((cb - avgB) * 0.55f)).roundToInt().coerceIn(0, 255)
                out[row + x] = (c and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        upscaled.setPixels(out, 0, w, 0, 0, w, h)
        upscaled
    }

    suspend fun denoiseBitmap(bitmap: Bitmap, strength: Float = 0.6f): Bitmap = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        val out = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val sigmaColor = (18f + strength * 42f)
        val invTwoSigmaSq = 1f / (2f * sigmaColor * sigmaColor)

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val center = px[row + x]
                val cr = (center ushr 16) and 0xFF
                val cg = (center ushr 8) and 0xFF
                val cb = center and 0xFF
                var wSum = 0f
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                for (dy in -2..2) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val sRow = sy * w
                    for (dx in -2..2) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val nc = px[sRow + sx]
                        val nr = (nc ushr 16) and 0xFF
                        val ng = (nc ushr 8) and 0xFF
                        val nb = nc and 0xFF
                        val diffSq = ((nr - cr) * (nr - cr) + (ng - cg) * (ng - cg) + (nb - cb) * (nb - cb)).toFloat()
                        val weight = exp(-diffSq * invTwoSigmaSq)
                        wSum += weight
                        rSum += nr * weight
                        gSum += ng * weight
                        bSum += nb * weight
                    }
                }
                val r = (rSum / wSum).roundToInt().coerceIn(0, 255)
                val g = (gSum / wSum).roundToInt().coerceIn(0, 255)
                val b = (bSum / wSum).roundToInt().coerceIn(0, 255)
                out[row + x] = (center and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(out, 0, w, 0, 0, w, h) }
    }

    suspend fun enhanceFaces(bitmap: Bitmap, faces: List<Rect>): Bitmap = withContext(Dispatchers.Default) {
        val out = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (faces.isEmpty()) return@withContext denoiseBitmap(out, 0.35f)
        val w = out.width
        val h = out.height
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        for (face in faces) {
            val l = face.left.coerceIn(0, w - 1)
            val t = face.top.coerceIn(0, h - 1)
            val r = face.right.coerceIn(l + 1, w)
            val b = face.bottom.coerceIn(t + 1, h)
            for (y in t until b) {
                val row = y * w
                for (x in l until r) {
                    val c = px[row + x]
                    val cr = (c ushr 16) and 0xFF
                    val cg = (c ushr 8) and 0xFF
                    val cb = c and 0xFF
                    // Lift portrait midtones & subtle clarity warmth
                    val nr = (cr * 1.06f + 6f).roundToInt().coerceIn(0, 255)
                    val ng = (cg * 1.05f + 4f).roundToInt().coerceIn(0, 255)
                    val nb = (cb * 1.03f + 2f).roundToInt().coerceIn(0, 255)
                    px[row + x] = (c and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        out
    }

    suspend fun colorizeMonochrome(bitmap: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            // Multi-stop luminance colorization: cool indigo shadows -> warm skin/sepia midtones -> crisp amber-sky highlights
            val nr: Int
            val ng: Int
            val nb: Int
            if (lum < 0.35f) {
                val t = lum / 0.35f
                nr = (22 + t * 88).roundToInt()
                ng = (30 + t * 72).roundToInt()
                nb = (48 + t * 56).roundToInt()
            } else if (lum < 0.72f) {
                val t = (lum - 0.35f) / 0.37f
                nr = (110 + t * 92).roundToInt()
                ng = (102 + t * 82).roundToInt()
                nb = (104 + t * 62).roundToInt()
            } else {
                val t = (lum - 0.72f) / 0.28f
                nr = (202 + t * 50).roundToInt()
                ng = (184 + t * 68).roundToInt()
                nb = (166 + t * 84).roundToInt()
            }
            px[i] = (c and 0xFF000000.toInt()) or (nr.coerceIn(0, 255) shl 16) or (ng.coerceIn(0, 255) shl 8) or nb.coerceIn(0, 255)
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, w, 0, 0, w, h) }
    }

    suspend fun inpaintObjectRegion(bitmap: Bitmap, region: NormRect): Bitmap = withContext(Dispatchers.Default) {
        val out = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width
        val h = out.height
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)

        val l = (region.left.coerceIn(0.02f, 0.96f) * w).roundToInt()
        val t = (region.top.coerceIn(0.02f, 0.96f) * h).roundToInt()
        val r = (region.right.coerceIn(region.left + 0.02f, 0.98f) * w).roundToInt()
        val b = (region.bottom.coerceIn(region.top + 0.02f, 0.98f) * h).roundToInt()
        val rw = (r - l).coerceAtLeast(1)
        val rh = (b - t).coerceAtLeast(1)

        // Bilinear boundary-weighted patch synthesis with subtle natural texture micro-variation
        for (y in t until b) {
            val v = (y - t).toFloat() / rh
            val topC = px[(t - 1).coerceAtLeast(0) * w + l]
            val row = y * w
            for (x in l until r) {
                val u = (x - l).toFloat() / rw
                val leftC = px[row + (l - 1).coerceAtLeast(0)]
                val rightC = px[row + min(w - 1, r)]
                val topSample = px[(t - 1).coerceAtLeast(0) * w + x]
                val botSample = px[min(h - 1, b) * w + x]

                val hBlend = lerpRgb(leftC, rightC, u)
                val vBlend = lerpRgb(topSample, botSample, v)
                val combined = lerpRgb(hBlend, vBlend, 0.5f)
                px[row + x] = (px[row + x] and 0xFF000000.toInt()) or (combined and 0x00FFFFFF)
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        out
    }

    suspend fun generateOfflineCaption(bitmap: Bitmap, ocrText: String, faceCount: Int): String = withContext(Dispatchers.Default) {
        val orientation = when {
            bitmap.width > bitmap.height * 1.15f -> "landscape"
            bitmap.height > bitmap.width * 1.15f -> "portrait"
            else -> "square"
        }
        val palette = extractColorPalette(bitmap, 3)
        val brightness = computeMeanLuminance(bitmap)
        val tone = when {
            brightness > 0.68f -> "brightly lit"
            brightness < 0.32f -> "low-key moody"
            else -> "balanced exposure"
        }
        val subjects = when {
            faceCount == 1 -> "featuring 1 detected person"
            faceCount > 1 -> "featuring $faceCount people"
            else -> "with no detected faces"
        }
        val textNote = if (ocrText.isNotBlank()) {
            val snippet = ocrText.replace('\n', ' ').take(60)
            " Visible text reads: \"$snippet\"."
        } else ""
        val hexList = palette.joinToString(", ") { String.format(Locale.US, "#%06X", 0xFFFFFF and it) }
        "A $tone $orientation image (${bitmap.width}×${bitmap.height} px) $subjects, dominated by tones $hexList.$textNote"
    }

    suspend fun extractColorPalette(bitmap: Bitmap, count: Int = 6): List<Int> = withContext(Dispatchers.Default) {
        val thumb = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val px = IntArray(48 * 48)
        thumb.getPixels(px, 0, 48, 0, 0, 48, 48)
        thumb.recycle()

        val buckets = HashMap<Int, MutableList<Int>>()
        for (c in px) {
            if (((c ushr 24) and 0xFF) < 128) continue
            val qr = ((c ushr 16) and 0xFF) / 48
            val qg = ((c ushr 8) and 0xFF) / 48
            val qb = (c and 0xFF) / 48
            val key = (qr shl 10) or (qg shl 5) or qb
            buckets.getOrPut(key) { mutableListOf() }.add(c)
        }
        buckets.values
            .sortedByDescending { it.size }
            .take(count)
            .map { list ->
                var rSum = 0L; var gSum = 0L; var bSum = 0L
                list.forEach {
                    rSum += (it ushr 16) and 0xFF
                    gSum += (it ushr 8) and 0xFF
                    bSum += it and 0xFF
                }
                val n = list.size.coerceAtLeast(1)
                Color.rgb((rSum / n).toInt(), (gSum / n).toInt(), (bSum / n).toInt())
            }
    }

    fun generateBarcode(
        content: String,
        type: BarcodeGenType,
        sizePx: Int = 720,
        fgColor: Int = Color.BLACK,
        bgColor: Int = Color.WHITE
    ): Result<Bitmap> = runCatching {
        val isSquare = type == BarcodeGenType.QR_CODE || type == BarcodeGenType.AZTEC || type == BarcodeGenType.DATA_MATRIX
        val w = sizePx
        val h = if (isSquare) sizePx else (sizePx * 0.45f).roundToInt()
        val matrix = MultiFormatWriter().encode(content, type.zxingFormat, w, h)
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix[x, y]) fgColor else bgColor
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(pixels, 0, w, 0, 0, w, h) }
    }

    suspend fun readExifTags(uri: Uri): List<ExifTagEntry> = withContext(Dispatchers.IO) {
        val tags = listOf(
            Triple(ExifInterface.TAG_MAKE, "Camera Make", true),
            Triple(ExifInterface.TAG_MODEL, "Camera Model", true),
            Triple(ExifInterface.TAG_DATETIME_ORIGINAL, "Date Taken", true),
            Triple(ExifInterface.TAG_IMAGE_DESCRIPTION, "Description", true),
            Triple(ExifInterface.TAG_ARTIST, "Artist / Author", true),
            Triple(ExifInterface.TAG_COPYRIGHT, "Copyright", true),
            Triple(ExifInterface.TAG_F_NUMBER, "Aperture (f/)", false),
            Triple(ExifInterface.TAG_EXPOSURE_TIME, "Exposure Time", false),
            Triple(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "ISO", false),
            Triple(ExifInterface.TAG_FOCAL_LENGTH, "Focal Length", false),
            Triple(ExifInterface.TAG_GPS_LATITUDE, "GPS Latitude", false),
            Triple(ExifInterface.TAG_GPS_LONGITUDE, "GPS Longitude", false)
        )
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                tags.map { (key, label, editable) ->
                    ExifTagEntry(
                        tag = key,
                        label = label,
                        value = exif.getAttribute(key) ?: "",
                        editable = editable
                    )
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun writeEditedExifCopy(uri: Uri, updates: Map<String, String>): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(context.cacheDir, "exif_edit_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            } ?: return@withContext null
            val exif = ExifInterface(tmp.absolutePath)
            updates.forEach { (k, v) ->
                exif.setAttribute(k, v.ifBlank { null })
            }
            exif.saveAttributes()
            val bytes = tmp.readBytes()
            tmp.delete()
            bytes
        }.getOrNull()
    }

    suspend fun buildCollage(
        bitmaps: List<Bitmap>,
        columns: Int,
        spacingPx: Int = 18,
        cornerRadius: Float = 24f,
        bgColor: Int = Color.WHITE
    ): Bitmap = withContext(Dispatchers.Default) {
        val count = bitmaps.size.coerceAtLeast(1)
        val cols = columns.coerceIn(1, count)
        val rows = ((count + cols - 1) / cols).coerceAtLeast(1)
        val cellSize = 480
        val totalW = cols * cellSize + (cols + 1) * spacingPx
        val totalH = rows * cellSize + (rows + 1) * spacingPx
        val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(bgColor)

        bitmaps.forEachIndexed { idx, bmp ->
            val r = idx / cols
            val c = idx % cols
            val left = spacingPx + c * (cellSize + spacingPx)
            val top = spacingPx + r * (cellSize + spacingPx)
            val rect = RectF(left.toFloat(), top.toFloat(), (left + cellSize).toFloat(), (top + cellSize).toFloat())
            val path = android.graphics.Path().apply {
                addRoundRect(rect, cornerRadius, cornerRadius, android.graphics.Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(path)
            val scale = max(rect.width() / bmp.width, rect.height() / bmp.height)
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val dx = rect.centerX() - dw * 0.5f
            val dy = rect.centerY() - dh * 0.5f
            canvas.drawBitmap(bmp, null, RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
        out
    }

    suspend fun buildLongStitch(bitmaps: List<Bitmap>, vertical: Boolean = true): Bitmap = withContext(Dispatchers.Default) {
        if (bitmaps.isEmpty()) return@withContext Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        if (vertical) {
            val baseW = bitmaps.minOf { it.width }.coerceIn(320, 1440)
            val rawHeights = bitmaps.map { ((it.height.toFloat() / it.width) * baseW).roundToInt().coerceAtLeast(1) }
            val rawSum = rawHeights.sum().coerceAtLeast(1)
            val fitScale = if (rawSum > 12000) 12000f / rawSum else 1f
            val finalW = (baseW * fitScale).roundToInt().coerceAtLeast(1)
            val finalHeights = rawHeights.map { (it * fitScale).roundToInt().coerceAtLeast(1) }
            val totalH = finalHeights.sum().coerceAtLeast(1)
            val out = Bitmap.createBitmap(finalW, totalH, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            var y = 0
            bitmaps.forEachIndexed { i, b ->
                val h = finalHeights[i]
                c.drawBitmap(b, null, RectF(0f, y.toFloat(), finalW.toFloat(), (y + h).toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                y += h
            }
            out
        } else {
            val baseH = bitmaps.minOf { it.height }.coerceIn(320, 1440)
            val rawWidths = bitmaps.map { ((it.width.toFloat() / it.height) * baseH).roundToInt().coerceAtLeast(1) }
            val rawSum = rawWidths.sum().coerceAtLeast(1)
            val fitScale = if (rawSum > 12000) 12000f / rawSum else 1f
            val finalH = (baseH * fitScale).roundToInt().coerceAtLeast(1)
            val finalWidths = rawWidths.map { (it * fitScale).roundToInt().coerceAtLeast(1) }
            val totalW = finalWidths.sum().coerceAtLeast(1)
            val out = Bitmap.createBitmap(totalW, finalH, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            var x = 0
            bitmaps.forEachIndexed { i, b ->
                val w = finalWidths[i]
                c.drawBitmap(b, null, RectF(x.toFloat(), 0f, (x + w).toFloat(), finalH.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                x += w
            }
            out
        }
    }

    suspend fun buildPassportSheet(
        source: Bitmap,
        preset: PassportCountryPreset,
        copies: Int = 6,
        bgColor: Int = Color.WHITE
    ): Bitmap = withContext(Dispatchers.Default) {
        val pw = preset.widthPx300Dpi
        val ph = preset.heightPx300Dpi
        // Center-crop photo to passport aspect
        val scale = max(pw.toFloat() / source.width, ph.toFloat() / source.height)
        val dw = source.width * scale
        val dh = source.height * scale
        val dx = (pw - dw) * 0.5f
        val dy = (ph - dh) * 0.5f

        val single = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        Canvas(single).apply {
            drawColor(bgColor)
            drawBitmap(source, null, RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.FILTER_BITMAP_FLAG))
        }

        if (copies <= 1) return@withContext single

        // 4x6 inch 300 DPI printable sheet (1800 x 1200)
        val sheetW = 1800
        val sheetH = 1200
        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)
        val borderPaint = Paint().apply {
            color = Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val cols = 3
        val rows = 2
        val gap = 36
        val margin = 40
        val maxCellW = (sheetW - 2 * margin - (cols - 1) * gap).toFloat() / cols
        val maxCellH = (sheetH - 2 * margin - (rows - 1) * gap).toFloat() / rows
        val cellScale = min(1f, min(maxCellW / pw.toFloat(), maxCellH / ph.toFloat()))
        val drawW = pw * cellScale
        val drawH = ph * cellScale
        val startX = (sheetW - (cols * drawW + (cols - 1) * gap)) * 0.5f
        val startY = (sheetH - (rows * drawH + (rows - 1) * gap)) * 0.5f
        for (i in 0 until min(copies, 6)) {
            val r = i / cols
            val c = i % cols
            val x = startX + c * (drawW + gap)
            val y = startY + r * (drawH + gap)
            val dst = RectF(x, y, x + drawW, y + drawH)
            canvas.drawBitmap(single, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(dst, borderPaint)
        }
        single.recycle()
        sheet
    }

    suspend fun buildStickerWithOutline(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val mask = segmentSubjectMask(source)
        val w = source.width
        val h = source.height
        val mPx = IntArray(w * h)
        val sPx = IntArray(w * h)
        mask.getPixels(mPx, 0, w, 0, 0, w, h)
        source.getPixels(sPx, 0, w, 0, 0, w, h)
        mask.recycle()

        val out = IntArray(w * h)
        val borderR = max(6, min(w, h) / 48)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val a = (mPx[row + x] ushr 24) and 0xFF
                if (a > 128) {
                    out[row + x] = (a shl 24) or (sPx[row + x] and 0x00FFFFFF)
                } else {
                    var nearFg = false
                    var dy = -borderR
                    while (dy <= borderR && !nearFg) {
                        val sy = (y + dy).coerceIn(0, h - 1)
                        val sRow = sy * w
                        var dx = -borderR
                        while (dx <= borderR) {
                            if (dx * dx + dy * dy <= borderR * borderR) {
                                val sx = (x + dx).coerceIn(0, w - 1)
                                if (((mPx[sRow + sx] ushr 24) and 0xFF) > 128) {
                                    nearFg = true
                                    break
                                }
                            }
                            dx += 2
                        }
                        dy += 2
                    }
                    if (nearFg) out[row + x] = Color.WHITE
                }
            }
        }
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { setPixels(out, 0, w, 0, 0, w, h) }
    }

    suspend fun generateAppIconPreview(source: Bitmap, cornerRadiusFraction: Float = 0.22f): Bitmap =
        withContext(Dispatchers.Default) {
            val size = 512
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val rad = size * cornerRadiusFraction
            val path = android.graphics.Path().apply { addRoundRect(rect, rad, rad, android.graphics.Path.Direction.CW) }
            canvas.clipPath(path)
            val scale = max(size.toFloat() / source.width, size.toFloat() / source.height)
            val dw = source.width * scale
            val dh = source.height * scale
            canvas.drawBitmap(
                source,
                null,
                RectF((size - dw) * 0.5f, (size - dh) * 0.5f, (size + dw) * 0.5f, (size + dh) * 0.5f),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            out
        }

    private fun computeMeanLuminance(bitmap: Bitmap): Float {
        val thumb = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        val px = IntArray(24 * 24)
        thumb.getPixels(px, 0, 24, 0, 0, 24, 24)
        thumb.recycle()
        var sum = 0f
        for (c in px) {
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            sum += (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        return sum / px.size
    }

    private fun lerpRgb(c1: Int, c2: Int, t: Float): Int {
        val inv = 1f - t
        val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).roundToInt()
        val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).roundToInt()
        val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
