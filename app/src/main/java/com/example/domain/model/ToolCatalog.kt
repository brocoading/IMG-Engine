package com.example.domain.model

enum class ToolCategory(val title: String) {
    EDIT("Edit"),
    CONVERT("Convert"),
    COMPRESS("Compress"),
    AI("AI Studio"),
    CREATE("Create"),
    UTILITIES("Utilities")
}

enum class StudioToolId {
    EDITOR_PRO,
    CROP_TRANSFORM,
    COLOR_CURVES,
    FILTERS_LUT,
    BLUR_REDACT,
    DRAW_SHAPES,
    TEXT_STICKERS,
    WATERMARK_STUDIO,
    SOCIAL_RESIZE,
    FORMAT_CONVERTER,
    TARGET_COMPRESSOR,
    IMAGE_TO_PDF,
    PDF_TO_IMAGES,
    AI_BG_REMOVER,
    AI_OBJECT_REMOVER,
    AI_UPSCALER,
    AI_DENOISE,
    AI_FACE_ENHANCE,
    AI_COLORIZE,
    AI_OCR,
    AI_AUTO_CAPTION,
    CREATE_COLLAGE,
    CREATE_MEME,
    CREATE_LONG_STITCH,
    CREATE_GIF_MAKER,
    CREATE_PASSPORT_ID,
    CREATE_SIGNATURE,
    CREATE_STICKER,
    CREATE_APP_ICON,
    UTIL_EXIF,
    UTIL_PALETTE,
    UTIL_QR_SCAN,
    UTIL_QR_GEN,
    UTIL_COMPARE,
    UTIL_IMAGE_INFO,
    UTIL_WALLPAPER,
    UTIL_BATCH_RENAME
}

data class StudioToolSpec(
    val id: StudioToolId,
    val name: String,
    val subtitle: String,
    val category: ToolCategory,
    val keywords: String
)

data class SocialSizePreset(
    val id: String,
    val platform: String,
    val label: String,
    val width: Int,
    val height: Int
)

data class PassportCountryPreset(
    val id: String,
    val country: String,
    val label: String,
    val widthPx300Dpi: Int,
    val heightPx300Dpi: Int
)

object ToolCatalog {
    val allTools: List<StudioToolSpec> = listOf(
        // Edit
        StudioToolSpec(StudioToolId.EDITOR_PRO, "Full Studio Editor", "Non-destructive layers, curves, LUTs", ToolCategory.EDIT, "edit photo studio pro layers"),
        StudioToolSpec(StudioToolId.CROP_TRANSFORM, "Crop & Perspective", "Ratios, straighten, keystone, resize", ToolCategory.EDIT, "crop rotate flip straighten perspective resize"),
        StudioToolSpec(StudioToolId.COLOR_CURVES, "Adjust, Curves & HSL", "16 controls, RGB curves, 8-band HSL", ToolCategory.EDIT, "brightness contrast exposure curves hsl color"),
        StudioToolSpec(StudioToolId.FILTERS_LUT, "42 LUT Filters", "Cinematic, Film, Mono, Moody presets", ToolCategory.EDIT, "filter lut preset film cinematic"),
        StudioToolSpec(StudioToolId.BLUR_REDACT, "Blur & Region Redact", "Gaussian, motion, tilt-shift, mosaic", ToolCategory.EDIT, "blur gaussian motion tilt shift pixelate mosaic redact"),
        StudioToolSpec(StudioToolId.DRAW_SHAPES, "Draw & Annotate", "Brush, highlighter, shapes, arrows", ToolCategory.EDIT, "draw brush highlighter eraser arrow shape"),
        StudioToolSpec(StudioToolId.TEXT_STICKERS, "Text, Curved & Stickers", "Fonts, stroke, shadow, frames", ToolCategory.EDIT, "text font curved sticker emoji frame border"),
        StudioToolSpec(StudioToolId.WATERMARK_STUDIO, "Watermark Studio", "Text/logo mark, position, batch", ToolCategory.EDIT, "watermark copyright stamp opacity batch"),
        StudioToolSpec(StudioToolId.SOCIAL_RESIZE, "Social Media Presets", "IG, YT, X, LinkedIn, WhatsApp one-tap", ToolCategory.EDIT, "instagram youtube facebook whatsapp linkedin twitter x resize"),
        // Convert
        StudioToolSpec(StudioToolId.FORMAT_CONVERTER, "Format Converter", "JPG, PNG, WEBP, HEIC, AVIF, BMP, GIF, TIFF, ICO", ToolCategory.CONVERT, "convert jpg png webp heic avif bmp gif tiff ico batch"),
        // Compress
        StudioToolSpec(StudioToolId.TARGET_COMPRESSOR, "Smart Compressor", "Exact KB/MB target, EXIF strip, batch", ToolCategory.COMPRESS, "compress size kb mb quality lossless lossy exif"),
        // PDF inside Convert/Compress? Listed in Convert & Tools
        StudioToolSpec(StudioToolId.IMAGE_TO_PDF, "Images to PDF", "Page size, margins, drag reorder", ToolCategory.CONVERT, "pdf merge document a4 letter"),
        StudioToolSpec(StudioToolId.PDF_TO_IMAGES, "PDF to Images", "Render pages to PNG/JPG batch", ToolCategory.CONVERT, "pdf extract pages images"),
        // AI Studio (100% On-Device)
        StudioToolSpec(StudioToolId.AI_BG_REMOVER, "Background Remover", "On-device ML Kit subject cutout", ToolCategory.AI, "ai background remove transparent cutout mlkit"),
        StudioToolSpec(StudioToolId.AI_OBJECT_REMOVER, "Object Remover", "Brush region patch-inpainting", ToolCategory.AI, "ai object erase inpaint heal remove"),
        StudioToolSpec(StudioToolId.AI_UPSCALER, "2x / 4x Upscaler", "Edge-directed super resolution", ToolCategory.AI, "ai upscale 2x 4x resolution sharpen"),
        StudioToolSpec(StudioToolId.AI_DENOISE, "Smart Denoise", "Bilateral detail-preserving denoise", ToolCategory.AI, "ai denoise grain noise clean"),
        StudioToolSpec(StudioToolId.AI_FACE_ENHANCE, "Face Enhancer", "ML Kit face locate & clarity polish", ToolCategory.AI, "ai face portrait skin enhance"),
        StudioToolSpec(StudioToolId.AI_COLORIZE, "B&W Colorizer", "On-device luminance tone tinting", ToolCategory.AI, "ai colorize vintage black white"),
        StudioToolSpec(StudioToolId.AI_OCR, "OCR Text Extractor", "Copy & share text from any photo", ToolCategory.AI, "ai ocr text scan copy read"),
        StudioToolSpec(StudioToolId.AI_AUTO_CAPTION, "Auto-Caption & Alt Text", "Offline scene, face & OCR summary", ToolCategory.AI, "ai caption alt text accessibility describe"),
        // Create
        StudioToolSpec(StudioToolId.CREATE_COLLAGE, "Collage Grid Maker", "Multi-photo grids, spacing & radius", ToolCategory.CREATE, "collage grid layout multi photo"),
        StudioToolSpec(StudioToolId.CREATE_MEME, "Meme Studio", "Top/bottom impact caption & stroke", ToolCategory.CREATE, "meme caption text funny"),
        StudioToolSpec(StudioToolId.CREATE_LONG_STITCH, "Long Screenshot Stitch", "Seamless vertical/horizontal join", ToolCategory.CREATE, "stitch long screenshot combine"),
        StudioToolSpec(StudioToolId.CREATE_GIF_MAKER, "Animated GIF Maker", "Multi-frame sequencer & FPS control", ToolCategory.CREATE, "gif animation frames loop"),
        StudioToolSpec(StudioToolId.CREATE_PASSPORT_ID, "Passport & ID Photo", "Country presets & printable sheet", ToolCategory.CREATE, "passport id visa photo country print"),
        StudioToolSpec(StudioToolId.CREATE_SIGNATURE, "Signature Maker", "Smooth vector ink & transparent PNG", ToolCategory.CREATE, "signature sign autographs transparent"),
        StudioToolSpec(StudioToolId.CREATE_STICKER, "Sticker Pack Maker", "Subject cutout + white outline", ToolCategory.CREATE, "sticker whatsapp telegram outline"),
        StudioToolSpec(StudioToolId.CREATE_APP_ICON, "App Icon & Favicon", "Android mipmap & web icon pack", ToolCategory.CREATE, "icon favicon android adaptive launcher"),
        // Utilities
        StudioToolSpec(StudioToolId.UTIL_EXIF, "EXIF Inspector & Strip", "View, edit, or scrub camera tags", ToolCategory.UTILITIES, "exif metadata gps camera strip remove"),
        StudioToolSpec(StudioToolId.UTIL_PALETTE, "Color Palette Extractor", "Dominant hex swatches & copy", ToolCategory.UTILITIES, "color picker palette hex rgb swatch"),
        StudioToolSpec(StudioToolId.UTIL_QR_SCAN, "QR & Barcode Scanner", "Camera & photo code decoder", ToolCategory.UTILITIES, "qr barcode scan decode camera"),
        StudioToolSpec(StudioToolId.UTIL_QR_GEN, "QR & Barcode Studio", "Generate QR, Code128, EAN13, Aztec", ToolCategory.UTILITIES, "qr barcode generate create"),
        StudioToolSpec(StudioToolId.UTIL_COMPARE, "Image Compare Slider", "Interactive split-screen A/B view", ToolCategory.UTILITIES, "compare before after split slider"),
        StudioToolSpec(StudioToolId.UTIL_IMAGE_INFO, "Deep Image Info", "Dimensions, megapixels, color space", ToolCategory.UTILITIES, "info size resolution megapixels"),
        StudioToolSpec(StudioToolId.UTIL_WALLPAPER, "Wallpaper Setter", "Home, lock, or both screens", ToolCategory.UTILITIES, "wallpaper home lock screen"),
        StudioToolSpec(StudioToolId.UTIL_BATCH_RENAME, "Batch File Renamer", "Prefix, sequence & date tokens", ToolCategory.UTILITIES, "rename batch files prefix sequence")
    )

    val socialPresets: List<SocialSizePreset> = listOf(
        SocialSizePreset("ig_sq", "Instagram", "Square (1:1)", 1080, 1080),
        SocialSizePreset("ig_port", "Instagram", "Portrait (4:5)", 1080, 1350),
        SocialSizePreset("ig_story", "Instagram", "Story / Reel (9:16)", 1080, 1920),
        SocialSizePreset("yt_thumb", "YouTube", "Thumbnail (16:9)", 1280, 720),
        SocialSizePreset("fb_cover", "Facebook", "Page Cover", 1640, 624),
        SocialSizePreset("wa_dp", "WhatsApp", "Profile DP", 640, 640),
        SocialSizePreset("x_post", "X (Twitter)", "Stream Image", 1600, 900),
        SocialSizePreset("li_banner", "LinkedIn", "Cover Banner", 1584, 396)
    )

    val passportPresets: List<PassportCountryPreset> = listOf(
        PassportCountryPreset("us", "United States", "2 × 2 in (600×600 px)", 600, 600),
        PassportCountryPreset("in", "India", "35 × 45 mm (413×531 px)", 413, 531),
        PassportCountryPreset("bd", "Bangladesh", "45 × 55 mm (531×650 px)", 531, 650),
        PassportCountryPreset("uk", "United Kingdom", "35 × 45 mm (413×531 px)", 413, 531),
        PassportCountryPreset("eu", "Schengen / EU", "35 × 45 mm (413×531 px)", 413, 531),
        PassportCountryPreset("jp", "Japan", "35 × 45 mm (413×531 px)", 413, 531)
    )
}
