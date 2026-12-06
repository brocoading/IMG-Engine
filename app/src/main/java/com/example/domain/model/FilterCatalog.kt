package com.example.domain.model

data class LutPreset(
    val id: String,
    val name: String,
    val category: String,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val brightness: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fadeBlack: Float = 0f,
    val sepia: Float = 0f,
    val mono: Boolean = false,
    val accentHueColor: Long = 0xFF4F46E5
)

object FilterCatalog {
    val presets: List<LutPreset> = listOf(
        LutPreset("none", "Original", "Core", accentHueColor = 0xFF64748B),
        // Cinematic (8)
        LutPreset("cine_teal", "Teal & Orange", "Cinematic", contrast = 1.18f, saturation = 1.12f, warmth = 18f, tint = -8f, accentHueColor = 0xFF06B6D4),
        LutPreset("cine_blade", "Neon Noir", "Cinematic", contrast = 1.25f, saturation = 1.15f, warmth = -22f, tint = 16f, fadeBlack = 10f, accentHueColor = 0xFF6366F1),
        LutPreset("cine_dune", "Dune Amber", "Cinematic", contrast = 1.14f, saturation = 0.92f, warmth = 36f, fadeBlack = 8f, accentHueColor = 0xFFF59E0B),
        LutPreset("cine_anamorphic", "Anamorphic", "Cinematic", contrast = 1.2f, saturation = 0.96f, warmth = -12f, tint = -6f, accentHueColor = 0xFF3B82F6),
        LutPreset("cine_blockbuster", "Blockbuster", "Cinematic", contrast = 1.22f, saturation = 1.08f, warmth = 10f, fadeBlack = 6f, accentHueColor = 0xFF0EA5E9),
        LutPreset("cine_tokyo", "Tokyo Night", "Cinematic", contrast = 1.18f, saturation = 1.22f, warmth = -26f, tint = 12f, accentHueColor = 0xFFA855F7),
        LutPreset("cine_cinema_gold", "Cinema Gold", "Cinematic", contrast = 1.1f, saturation = 1.04f, warmth = 28f, brightness = 4f, accentHueColor = 0xFFEAB308),
        LutPreset("cine_steel", "Cold Steel", "Cinematic", contrast = 1.16f, saturation = 0.78f, warmth = -28f, accentHueColor = 0xFF64748B),
        // Film (8)
        LutPreset("film_portra", "Portra 400", "Film", contrast = 1.05f, saturation = 0.96f, warmth = 14f, brightness = 6f, fadeBlack = 12f, accentHueColor = 0xFFFB7185),
        LutPreset("film_kodak", "Gold 200", "Film", contrast = 1.1f, saturation = 1.14f, warmth = 24f, fadeBlack = 8f, accentHueColor = 0xFFF59E0B),
        LutPreset("film_velvia", "Velvia 50", "Film", contrast = 1.22f, saturation = 1.32f, warmth = 4f, accentHueColor = 0xFFEC4899),
        LutPreset("film_ektar", "Ektar 100", "Film", contrast = 1.18f, saturation = 1.26f, warmth = 10f, accentHueColor = 0xFFEF4444),
        LutPreset("film_fuji_pro", "Pro 400H", "Film", contrast = 1.04f, saturation = 0.94f, warmth = -8f, tint = -10f, fadeBlack = 10f, accentHueColor = 0xFF10B981),
        LutPreset("film_cinestill", "CineStill 800T", "Film", contrast = 1.16f, saturation = 1.08f, warmth = -20f, tint = 8f, accentHueColor = 0xFF06B6D4),
        LutPreset("film_superia", "Superia 400", "Film", contrast = 1.08f, saturation = 1.05f, tint = -12f, fadeBlack = 9f, accentHueColor = 0xFF22C55E),
        LutPreset("film_instant", "Instant 600", "Film", contrast = 0.96f, saturation = 0.88f, warmth = 12f, fadeBlack = 22f, accentHueColor = 0xFFD97706),
        // Monochrome (7)
        LutPreset("bw_leica", "Leica Mono", "B&W", contrast = 1.28f, mono = true, accentHueColor = 0xFF94A3B8),
        LutPreset("bw_tri_x", "Tri-X 400", "B&W", contrast = 1.35f, mono = true, fadeBlack = 6f, accentHueColor = 0xFF64748B),
        LutPreset("bw_silver", "Silver Halide", "B&W", contrast = 1.12f, brightness = 8f, mono = true, accentHueColor = 0xFFCBD5E1),
        LutPreset("bw_noir", "Deep Noir", "B&W", contrast = 1.45f, brightness = -10f, mono = true, accentHueColor = 0xFF475569),
        LutPreset("bw_fade", "Matte Mono", "B&W", contrast = 1.05f, mono = true, fadeBlack = 24f, accentHueColor = 0xFF9CA3AF),
        LutPreset("bw_sepia", "Archival Sepia", "B&W", contrast = 1.1f, sepia = 0.85f, fadeBlack = 10f, accentHueColor = 0xFFB45309),
        LutPreset("bw_platinum", "Platinum Print", "B&W", contrast = 1.16f, sepia = 0.25f, mono = true, accentHueColor = 0xFF78716C),
        // Moody (7)
        LutPreset("mood_forest", "Nordic Pine", "Moody", contrast = 1.14f, saturation = 0.82f, warmth = -10f, tint = -14f, fadeBlack = 14f, accentHueColor = 0xFF059669),
        LutPreset("mood_slate", "Rain Slate", "Moody", contrast = 1.12f, saturation = 0.72f, warmth = -22f, fadeBlack = 16f, accentHueColor = 0xFF334155),
        LutPreset("mood_espresso", "Espresso", "Moody", contrast = 1.2f, saturation = 0.84f, warmth = 20f, brightness = -8f, fadeBlack = 12f, accentHueColor = 0xFF78350F),
        LutPreset("mood_obsidian", "Obsidian", "Moody", contrast = 1.3f, saturation = 0.78f, brightness = -12f, accentHueColor = 0xFF312E81),
        LutPreset("mood_fog", "Morning Fog", "Moody", contrast = 0.92f, saturation = 0.76f, brightness = 10f, fadeBlack = 22f, accentHueColor = 0xFF94A3B8),
        LutPreset("mood_plum", "Velvet Plum", "Moody", contrast = 1.15f, saturation = 0.9f, tint = 22f, fadeBlack = 12f, accentHueColor = 0xFF7E22CE),
        LutPreset("mood_dusk", "Blue Hour", "Moody", contrast = 1.16f, saturation = 1.04f, warmth = -32f, tint = 8f, accentHueColor = 0xFF1D4ED8),
        // Vibrant (6)
        LutPreset("vib_pop", "Studio Pop", "Vibrant", contrast = 1.15f, saturation = 1.28f, brightness = 6f, accentHueColor = 0xFF6366F1),
        LutPreset("vib_summer", "Golden Hour", "Vibrant", contrast = 1.08f, saturation = 1.22f, warmth = 26f, brightness = 8f, accentHueColor = 0xFFF97316),
        LutPreset("vib_cyber", "Cyber Prism", "Vibrant", contrast = 1.24f, saturation = 1.34f, warmth = -18f, tint = 24f, accentHueColor = 0xFFD946EF),
        LutPreset("vib_coral", "Coral Reef", "Vibrant", contrast = 1.12f, saturation = 1.25f, warmth = 14f, tint = 10f, accentHueColor = 0xFFF43F5E),
        LutPreset("vib_emerald", "Lush Tropics", "Vibrant", contrast = 1.14f, saturation = 1.26f, tint = -16f, accentHueColor = 0xFF10B981),
        LutPreset("vib_hdr", "Crisp Micro", "Vibrant", contrast = 1.26f, saturation = 1.16f, accentHueColor = 0xFF0284C7),
        // Retro (6)
        LutPreset("ret_70s", "70s Polar", "Retro", contrast = 1.02f, saturation = 0.88f, warmth = 24f, sepia = 0.28f, fadeBlack = 20f, accentHueColor = 0xFFD97706),
        LutPreset("ret_80s", "80s VHS", "Retro", contrast = 1.1f, saturation = 1.12f, tint = 20f, fadeBlack = 18f, accentHueColor = 0xFFEC4899),
        LutPreset("ret_90s", "90s Disposable", "Retro", contrast = 1.08f, saturation = 1.05f, warmth = 8f, tint = -12f, fadeBlack = 16f, accentHueColor = 0xFF14B8A6),
        LutPreset("ret_faded", "Sunbleached", "Retro", contrast = 0.9f, saturation = 0.8f, warmth = 18f, brightness = 10f, fadeBlack = 28f, accentHueColor = 0xFFFBBF24),
        LutPreset("ret_cross", "Cross Process", "Retro", contrast = 1.2f, saturation = 1.18f, warmth = -16f, tint = -20f, accentHueColor = 0xFF84CC16),
        LutPreset("ret_lomography", "Lomo Toy", "Retro", contrast = 1.32f, saturation = 1.28f, warmth = 12f, accentHueColor = 0xFFEF4444)
    )

    fun byId(id: String): LutPreset = presets.firstOrNull { it.id == id } ?: presets.first()
}
