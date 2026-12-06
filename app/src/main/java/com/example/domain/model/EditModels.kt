package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class NormRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
)

@Serializable
data class NormPoint(
    val x: Float,
    val y: Float
)

@Serializable
enum class AspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f),
    FOUR_FIVE("4:5", 4f / 5f)
}

@Serializable
data class TransformConfig(
    val crop: NormRect = NormRect(),
    val aspectPreset: AspectPreset = AspectPreset.FREE,
    val rotation90Count: Int = 0,
    val straightenDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val perspectiveX: Float = 0f, // -0.25..0.25 keystone tilt
    val perspectiveY: Float = 0f,
    val targetWidth: Int = 0, // 0 = original
    val targetHeight: Int = 0,
    val lockAspect: Boolean = true
)

@Serializable
data class HslBand(
    val hueShift: Float = 0f,      // -30..30
    val saturation: Float = 0f,    // -100..100
    val luminance: Float = 0f      // -100..100
)

@Serializable
data class AdjustmentConfig(
    val brightness: Float = 0f,    // -100..100
    val contrast: Float = 0f,      // -100..100
    val exposure: Float = 0f,      // -2f..2f EV
    val highlights: Float = 0f,    // -100..100
    val shadows: Float = 0f,       // -100..100
    val saturation: Float = 0f,    // -100..100
    val vibrance: Float = 0f,      // -100..100
    val warmth: Float = 0f,        // -100..100
    val tint: Float = 0f,          // -100..100
    val hue: Float = 0f,           // -180..180
    val sharpness: Float = 0f,     // 0..100
    val clarity: Float = 0f,       // 0..100
    val vignette: Float = 0f,      // 0..100
    val grain: Float = 0f,         // 0..100
    val masterCurve: List<NormPoint> = defaultCurve(),
    val redCurve: List<NormPoint> = defaultCurve(),
    val greenCurve: List<NormPoint> = defaultCurve(),
    val blueCurve: List<NormPoint> = defaultCurve(),
    val hslBands: List<HslBand> = List(8) { HslBand() } // Red, Orange, Yellow, Green, Aqua, Blue, Purple, Magenta
) {
    companion object {
        fun defaultCurve(): List<NormPoint> = listOf(
            NormPoint(0f, 0f),
            NormPoint(0.25f, 0.25f),
            NormPoint(0.5f, 0.5f),
            NormPoint(0.75f, 0.75f),
            NormPoint(1f, 1f)
        )
    }
}

@Serializable
enum class BlurMode(val label: String) {
    NONE("None"),
    GAUSSIAN("Gaussian"),
    MOTION("Motion"),
    TILT_SHIFT("Tilt-Shift"),
    SUBJECT_BLUR("Portrait Blur")
}

@Serializable
enum class RedactStyle { PIXELATE, SOLID_BLACK, BLUR_PATCH }

@Serializable
data class RedactRegion(
    val id: String,
    val rect: NormRect,
    val style: RedactStyle = RedactStyle.PIXELATE,
    val strength: Float = 0.6f
)

@Serializable
data class EffectConfig(
    val blurMode: BlurMode = BlurMode.NONE,
    val blurIntensity: Float = 0.4f,
    val tiltCenterY: Float = 0.5f,
    val tiltBandWidth: Float = 0.28f,
    val redactRegions: List<RedactRegion> = emptyList(),
    val removeBackground: Boolean = false,
    val replacementBgArgb: Long? = null
)

@Serializable
enum class DrawToolMode(val label: String) {
    BRUSH("Brush"),
    HIGHLIGHTER("Highlighter"),
    ERASER("Eraser"),
    LINE("Line"),
    RECT("Rectangle"),
    CIRCLE("Circle"),
    ARROW("Arrow")
}

@Serializable
data class DrawStroke(
    val id: String,
    val mode: DrawToolMode,
    val points: List<NormPoint>,
    val colorArgb: Long,
    val widthNorm: Float = 0.012f
)

@Serializable
enum class OverlayFontStyle(val label: String) {
    DISPLAY("Space"),
    SANS("Jakarta"),
    MONO("Mono")
}

@Serializable
data class TextOverlayItem(
    val id: String,
    val text: String,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val colorArgb: Long = 0xFFFFFFFF,
    val strokeColorArgb: Long = 0xFF000000,
    val strokeWidth: Float = 4f,
    val shadowEnabled: Boolean = true,
    val curveAmount: Float = 0f, // -1f..1f
    val fontStyle: OverlayFontStyle = OverlayFontStyle.DISPLAY
)

@Serializable
data class StickerOverlayItem(
    val id: String,
    val symbol: String,
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f
)

@Serializable
enum class FrameStyle(val label: String) {
    NONE("None"),
    CLASSIC_WHITE("Classic Mat"),
    POLAROID("Polaroid"),
    DARK_GALLERY("Dark Gallery"),
    ROUNDED_CARD("Rounded"),
    NEON_INDIGO("Indigo Glow")
}

@Serializable
data class FrameConfig(
    val style: FrameStyle = FrameStyle.NONE,
    val thicknessNorm: Float = 0.04f,
    val colorArgb: Long = 0xFFFFFFFF
)

@Serializable
enum class WatermarkPosition(val label: String) {
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left"),
    CENTER("Center"),
    TILED("Tiled Grid")
}

@Serializable
data class WatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "© IMG Engine",
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val opacity: Float = 0.45f,
    val scale: Float = 1f,
    val colorArgb: Long = 0xFFFFFFFF
)

@Serializable
data class EditDocument(
    val transform: TransformConfig = TransformConfig(),
    val adjustments: AdjustmentConfig = AdjustmentConfig(),
    val filterId: String = "none",
    val filterIntensity: Float = 1f,
    val effects: EffectConfig = EffectConfig(),
    val strokes: List<DrawStroke> = emptyList(),
    val texts: List<TextOverlayItem> = emptyList(),
    val stickers: List<StickerOverlayItem> = emptyList(),
    val frame: FrameConfig = FrameConfig(),
    val watermark: WatermarkConfig = WatermarkConfig()
)

@Serializable
enum class ImageOutputFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val supportsLossyQuality: Boolean
) {
    JPG("JPG", "jpg", "image/jpeg", true),
    PNG("PNG", "png", "image/png", false),
    WEBP("WEBP", "webp", "image/webp", true),
    HEIC("HEIC", "heic", "image/heic", true),
    AVIF("AVIF", "avif", "image/avif", true),
    BMP("BMP", "bmp", "image/bmp", false),
    GIF("GIF", "gif", "image/gif", false),
    TIFF("TIFF", "tiff", "image/tiff", false),
    ICO("ICO", "ico", "image/x-icon", false),
    PDF("PDF", "pdf", "application/pdf", false)
}
