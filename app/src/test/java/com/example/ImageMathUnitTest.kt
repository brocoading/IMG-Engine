package com.example

import com.example.domain.model.AdjustmentConfig
import com.example.domain.model.FilterCatalog
import com.example.domain.model.NormPoint
import com.example.domain.model.ToolCatalog
import com.example.engine.ImageMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ImageMathUnitTest {

    @Test
    fun `identity curve lut maps 0 to 255 linearly`() {
        val lut = ImageMath.evaluateCurveLut(AdjustmentConfig.defaultCurve())
        assertEquals(256, lut.size)
        assertEquals(0, lut[0])
        assertEquals(128, lut[128])
        assertEquals(255, lut[255])
    }

    @Test
    fun `s-curve lut boosts highlights and deepens shadows`() {
        val curve = listOf(
            NormPoint(0f, 0f),
            NormPoint(0.25f, 0.15f),
            NormPoint(0.5f, 0.5f),
            NormPoint(0.75f, 0.85f),
            NormPoint(1f, 1f)
        )
        val lut = ImageMath.evaluateCurveLut(curve)
        assertTrue(lut[64] < 64)
        assertTrue(lut[192] > 192)
    }

    @Test
    fun `rgb to hsl roundtrip preserves color within 2 levels`() {
        val hsl = FloatArray(3)
        val r0 = 79
        val g0 = 70
        val b0 = 229
        ImageMath.rgbToHsl(r0, g0, b0, hsl)
        val packed = ImageMath.hslToRgb(hsl[0], hsl[1], hsl[2])
        val r1 = (packed ushr 16) and 0xFF
        val g1 = (packed ushr 8) and 0xFF
        val b1 = packed and 0xFF
        assertTrue(abs(r0 - r1) <= 2)
        assertTrue(abs(g0 - g1) <= 2)
        assertTrue(abs(b0 - b1) <= 2)
    }

    @Test
    fun `computeTargetDimensions maintains aspect ratio when locked`() {
        val (w, h) = ImageMath.computeTargetDimensions(1920, 1080, 1280, 0, lockAspect = true)
        assertEquals(1280, w)
        assertEquals(720, h)
    }

    @Test
    fun `computeAspectCropRect centers square crop on landscape source`() {
        val rect = ImageMath.computeAspectCropRect(2000, 1000, 1f)
        assertEquals(0.25f, rect.left, 0.01f)
        assertEquals(0.75f, rect.right, 0.01f)
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(1f, rect.bottom, 0.01f)
    }

    @Test
    fun `catalogs meet minimum preset and tool counts`() {
        assertTrue(FilterCatalog.presets.size >= 43) // Original + 42 LUTs
        assertTrue(ToolCatalog.allTools.size >= 35)
        assertTrue(ToolCatalog.socialPresets.size >= 8)
        assertTrue(ToolCatalog.passportPresets.size >= 6)
    }
}
