package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.EditDocument
import com.example.domain.model.EffectConfig
import com.example.domain.model.ToolCatalog
import com.example.engine.NonDestructiveRenderEngine
import com.example.engine.OnDeviceAiAndUtilityEngine
import com.example.ui.screens.AboutPrivacyScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.ImgEngineTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches IMG Engine`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("IMG Engine", appName)
    }

    @Test
    fun `onboarding skip triggers completion`() {
        var finished = false
        composeRule.setContent {
            ImgEngineTheme(dynamicColor = false) {
                OnboardingScreen(onFinish = { finished = true })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed().performClick()
        assertTrue(finished)
    }

    @Test
    fun `about screen displays zero cloud privacy manifesto`() {
        composeRule.setContent {
            ImgEngineTheme(dynamicColor = false) {
                AboutPrivacyScreen(onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Zero-Cloud Privacy Architecture").assertIsDisplayed()
    }

    @Test
    fun `upscaleBitmap preserves aspect ratio when clamped to max edge`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = OnDeviceAiAndUtilityEngine(context)
        val src = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888)
        val upscaled = engine.upscaleBitmap(src, factor = 4)
        assertEquals(4096, upscaled.width)
        assertEquals(2048, upscaled.height)
        val srcRatio = src.width.toFloat() / src.height
        val dstRatio = upscaled.width.toFloat() / upscaled.height
        assertTrue(abs(srcRatio - dstRatio) < 0.01f)
    }

    @Test
    fun `buildPassportSheet generates 4x6 300dpi sheet without overflow`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = OnDeviceAiAndUtilityEngine(context)
        val src = Bitmap.createBitmap(800, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val sheet = engine.buildPassportSheet(src, ToolCatalog.passportPresets.first(), copies = 6)
        assertEquals(1800, sheet.width)
        assertEquals(1200, sheet.height)
    }

    @Test
    fun `render replaces masked background without erasing replacement color`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = NonDestructiveRenderEngine(context)
        val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        // Top half transparent in mask, bottom half opaque
        val mask = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) {
            val c = if (y < 32) Color.TRANSPARENT else Color.WHITE
            for (x in 0 until 64) mask.setPixel(x, y, c)
        }
        val doc = EditDocument(
            effects = EffectConfig(
                removeBackground = true,
                replacementBgArgb = 0xFF0000FFL
            )
        )
        val out = engine.render(src, doc, subjectMask = mask)
        assertEquals(Color.BLUE, out.getPixel(32, 8))
        assertEquals(Color.RED, out.getPixel(32, 48))
    }
}
