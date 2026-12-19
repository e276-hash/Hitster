package app.songline.theme

private fun preset(
    id: String,
    name: String,
    bg: Long,
    bgEnd: Long,
    primary: Long,
    secondary: Long,
    accent: Long,
    neon: Long,
    card: Long,
    cardBack: Long,
    cardBackEnd: Long,
    border: Long,
    nav: Long,
    dialog: Long,
    text: Long = 0xFFFFFFFF,
    buttonText: Long = 0xFFFFFFFF,
    button: Long = primary,
    glow: Float = 0.7f,
    effect: Int = BgEffect.NOTES,
    intensity: Float = 0.5f,
) = ThemeSpec(
    id = id, name = name,
    background = bg, backgroundEnd = bgEnd,
    primary = primary, secondary = secondary,
    button = button, buttonText = buttonText,
    accent = accent, neon = neon, text = text,
    cardBackground = card, cardBack = cardBack, cardBackEnd = cardBackEnd,
    border = border, navBackground = nav, navSelected = primary,
    dialogBackground = dialog,
    glow = glow, bgEffect = effect, bgEffectIntensity = intensity,
    builtIn = true,
)

object ThemePresets {
    const val ORIGINAL_ID = "preset_neon_pink"

    val ORIGINAL = preset(
        id = ORIGINAL_ID, name = "Neon Pink",
        bg = 0xFF120A1E, bgEnd = 0xFF2A1250,
        primary = 0xFFE83E9B, secondary = 0xFF7B3FE4, accent = 0xFF7B3FE4, neon = 0xFFFF2DA0,
        card = 0xFF2A1F3D, cardBack = 0xFF7B3FE4, cardBackEnd = 0xFFE83E9B,
        border = 0xFF8E82A6, nav = 0xFF1A1030, dialog = 0xFF241A38,
    )

    val CYBERPUNK = preset(
        id = "preset_cyberpunk", name = "Cyberpunk",
        bg = 0xFF05050A, bgEnd = 0xFF0B1A24,
        primary = 0xFF00E5FF, secondary = 0xFFFF2BD6, accent = 0xFFFF2BD6, neon = 0xFF00F0FF,
        card = 0xFF10151F, cardBack = 0xFF00E5FF, cardBackEnd = 0xFFFF2BD6,
        border = 0xFF3A5A78, nav = 0xFF080B12, dialog = 0xFF0E131C,
        buttonText = 0xFF001014, glow = 0.9f, effect = BgEffect.EQUALIZER,
    )

    val NEON_GREEN = preset(
        id = "preset_neon_green", name = "Neon Green",
        bg = 0xFF030A04, bgEnd = 0xFF0A1F0C,
        primary = 0xFF39FF14, secondary = 0xFF00C853, accent = 0xFFB6FF00, neon = 0xFF39FF14,
        card = 0xFF0E1A10, cardBack = 0xFF00C853, cardBackEnd = 0xFF39FF14,
        border = 0xFF3E6B44, nav = 0xFF06100A, dialog = 0xFF0C170E,
        buttonText = 0xFF03140A, glow = 0.85f, effect = BgEffect.SPARKS,
    )

    val BLUE_NIGHT = preset(
        id = "preset_blue_night", name = "Blue Night",
        bg = 0xFF050B1E, bgEnd = 0xFF0D2154,
        primary = 0xFF3D7BFF, secondary = 0xFF00B7FF, accent = 0xFF8AB4FF, neon = 0xFF4DA3FF,
        card = 0xFF101B3A, cardBack = 0xFF1E3FA8, cardBackEnd = 0xFF00B7FF,
        border = 0xFF5470B8, nav = 0xFF081230, dialog = 0xFF0E1A3C,
        glow = 0.75f, effect = BgEffect.STARS, intensity = 0.7f,
    )

    val RED_INFERNO = preset(
        id = "preset_red_inferno", name = "Red Inferno",
        bg = 0xFF0A0303, bgEnd = 0xFF2A0606,
        primary = 0xFFFF2A2A, secondary = 0xFFFF7A00, accent = 0xFFFF7A00, neon = 0xFFFF3B3B,
        card = 0xFF1F0B0B, cardBack = 0xFFB00020, cardBackEnd = 0xFFFF7A00,
        border = 0xFF7A3A3A, nav = 0xFF130505, dialog = 0xFF1B0909,
        glow = 0.85f, effect = BgEffect.SPARKS, intensity = 0.7f,
    )

    val GOLD = preset(
        id = "preset_gold", name = "Gold Edition",
        bg = 0xFF0A0804, bgEnd = 0xFF1F1706,
        primary = 0xFFFFC83D, secondary = 0xFFB8860B, accent = 0xFFFFE082, neon = 0xFFFFD54F,
        card = 0xFF1C1608, cardBack = 0xFFB8860B, cardBackEnd = 0xFFFFE082,
        border = 0xFF8A6D24, nav = 0xFF120D04, dialog = 0xFF191307,
        buttonText = 0xFF1A1200, glow = 0.6f, effect = BgEffect.STARS, intensity = 0.4f,
    )

    val MINIMAL = preset(
        id = "preset_minimal_dark", name = "Minimal Dark",
        bg = 0xFF000000, bgEnd = 0xFF121212,
        primary = 0xFFFFFFFF, secondary = 0xFF9E9E9E, accent = 0xFFBDBDBD, neon = 0xFFFFFFFF,
        card = 0xFF141414, cardBack = 0xFF2A2A2A, cardBackEnd = 0xFF4A4A4A,
        border = 0xFF555555, nav = 0xFF0A0A0A, dialog = 0xFF161616,
        buttonText = 0xFF000000, glow = 0.1f, effect = BgEffect.NONE,
    )

    val ALL: List<ThemeSpec> = listOf(ORIGINAL, CYBERPUNK, NEON_GREEN, BLUE_NIGHT, RED_INFERNO, GOLD, MINIMAL)
}
