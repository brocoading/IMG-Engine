package com.example.engine

import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImageMath {

    fun evaluateCurveLut(points: List<NormPoint>): IntArray {
        val sorted = if (points.isEmpty()) {
            listOf(NormPoint(0f, 0f), NormPoint(1f, 1f))
        } else {
            points.sortedBy { it.x }.map {
                NormPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f))
            }
        }
        val lut = IntArray(256)
        for (i in 0..255) {
            val x = i / 255f
            val y = when {
                x <= sorted.first().x -> sorted.first().y
                x >= sorted.last().x -> sorted.last().y
                else -> {
                    var idx = 0
                    while (idx < sorted.lastIndex && sorted[idx + 1].x < x) {
                        idx++
                    }
                    val p0 = sorted[idx]
                    val p1 = sorted[idx + 1]
                    val dx = p1.x - p0.x
                    if (dx <= 1e-5f) p0.y else {
                        val t = (x - p0.x) / dx
                        // Smoothstep cubic Hermite interpolation for natural S-curves
                        val smoothT = t * t * (3f - 2f * t)
                        p0.y + (p1.y - p0.y) * smoothT
                    }
                }
            }
            lut[i] = (y.coerceIn(0f, 1f) * 255f).roundToInt()
        }
        return lut
    }

    fun rgbToHsl(r: Int, g: Int, b: Int, out: FloatArray) {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxVal = max(rf, max(gf, bf))
        val minVal = min(rf, min(gf, bf))
        val l = (maxVal + minVal) * 0.5f
        val d = maxVal - minVal
        if (d < 1e-5f) {
            out[0] = 0f
            out[1] = 0f
            out[2] = l
            return
        }
        val s = if (l > 0.5f) d / (2f - maxVal - minVal) else d / (maxVal + minVal)
        var h = when (maxVal) {
            rf -> (gf - bf) / d + (if (gf < bf) 6f else 0f)
            gf -> (bf - rf) / d + 2f
            else -> (rf - gf) / d + 4f
        }
        h *= 60f
        out[0] = (h % 360f + 360f) % 360f
        out[1] = s.coerceIn(0f, 1f)
        out[2] = l.coerceIn(0f, 1f)
    }

    fun hslToRgb(h: Float, s: Float, l: Float): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val lum = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * lum - 1f)) * sat
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = lum - c * 0.5f
        val (rf, gf, bf) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun computeTargetDimensions(
        srcWidth: Int,
        srcHeight: Int,
        requestedWidth: Int,
        requestedHeight: Int,
        lockAspect: Boolean
    ): Pair<Int, Int> {
        val safeSrcW = srcWidth.coerceAtLeast(1)
        val safeSrcH = srcHeight.coerceAtLeast(1)
        if (requestedWidth <= 0 && requestedHeight <= 0) return safeSrcW to safeSrcH
        if (!lockAspect) {
            val w = if (requestedWidth > 0) requestedWidth.coerceAtMost(8192) else safeSrcW
            val h = if (requestedHeight > 0) requestedHeight.coerceAtMost(8192) else safeSrcH
            return w to h
        }
        val aspect = safeSrcW.toFloat() / safeSrcH.toFloat()
        return when {
            requestedWidth > 0 -> {
                val w = requestedWidth.coerceIn(1, 8192)
                val h = (w / aspect).roundToInt().coerceIn(1, 8192)
                w to h
            }
            else -> {
                val h = requestedHeight.coerceIn(1, 8192)
                val w = (h * aspect).roundToInt().coerceIn(1, 8192)
                w to h
            }
        }
    }

    fun computeAspectCropRect(srcWidth: Int, srcHeight: Int, targetRatio: Float): NormRect {
        if (srcWidth <= 0 || srcHeight <= 0 || targetRatio <= 0f) return NormRect()
        val currentRatio = srcWidth.toFloat() / srcHeight.toFloat()
        return if (currentRatio > targetRatio) {
            val normWidth = (targetRatio / currentRatio).coerceIn(0.05f, 1f)
            val margin = (1f - normWidth) * 0.5f
            NormRect(left = margin, top = 0f, right = 1f - margin, bottom = 1f)
        } else {
            val normHeight = (currentRatio / targetRatio).coerceIn(0.05f, 1f)
            val margin = (1f - normHeight) * 0.5f
            NormRect(left = 0f, top = margin, right = 1f, bottom = 1f - margin)
        }
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(java.util.Locale.US, "%.2f MB", mb)
    }
}
