package com.stoicstrides.exercitium.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.stoicstrides.exercitium.data.settings.ThemeFamily

/** Colour roles used across the app. Stage 6 adds the colour picker and hex entry on top of these. */
@Immutable
data class ExColors(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val outline: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val selection: Color,
    val onSelection: Color,
    val danger: Color,
    val isDark: Boolean,
    val icon: Color = textMuted,
)

object Palettes {

    // Dark academia: walnut brown, parchment text, ultraviolet accents.
    private val academiaDark = ExColors(
        background = Color(0xFF21170F),
        surface = Color(0xFF2E2118),
        surfaceRaised = Color(0xFF3A2A1F),
        outline = Color(0xFF574231),
        text = Color(0xFFEADBC0),
        textMuted = Color(0xFFB5A083),
        accent = Color(0xFFA88BFF),
        onAccent = Color(0xFF1B1030),
        accentSoft = Color(0xFF3B2C4A),
        selection = Color(0xFFA88BFF),
        onSelection = Color(0xFF1B1030),
        danger = Color(0xFFE58A78),
        isDark = true,
    )

    private val academiaLight = ExColors(
        background = Color(0xFFF1E6D0),
        surface = Color(0xFFF8F0DF),
        surfaceRaised = Color(0xFFFFF8EA),
        outline = Color(0xFFD2BE9A),
        text = Color(0xFF2E2018),
        textMuted = Color(0xFF6E5A47),
        accent = Color(0xFF5B32D6),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFE4DAF5),
        selection = Color(0xFF5B32D6),
        onSelection = Color(0xFFFFFFFF),
        danger = Color(0xFFB3402F),
        isDark = false,
    )

    // Candy pink: pink-edged cream panels, glossy pink buttons, yellow for selections.
    private val candyLight = ExColors(
        background = Color(0xFFFFE3EE),
        surface = Color(0xFFFFF8EC),
        surfaceRaised = Color(0xFFFFFDF6),
        outline = Color(0xFFFF8DB8),
        text = Color(0xFF5B2342),
        textMuted = Color(0xFF9A5A7A),
        accent = Color(0xFFE8337A),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFFFD0E2),
        selection = Color(0xFFFFD43B),
        onSelection = Color(0xFF5B2342),
        danger = Color(0xFFD93A3A),
        isDark = false,
    )

    private val candyDark = ExColors(
        background = Color(0xFF2E1027),
        surface = Color(0xFF47203D),
        surfaceRaised = Color(0xFF57284B),
        outline = Color(0xFFC25A92),
        text = Color(0xFFFFEAF3),
        textMuted = Color(0xFFE0A9C6),
        accent = Color(0xFFFF7AB2),
        onAccent = Color(0xFF2E1027),
        accentSoft = Color(0xFF6A2E58),
        selection = Color(0xFFFFD43B),
        onSelection = Color(0xFF3A1630),
        danger = Color(0xFFFF8A8A),
        isDark = true,
    )

    /** "#A88BFF" or "a88bff" to a colour; null if it isn't six hex digits. */
    fun parseHex(text: String?): Color? {
        val t = text?.trim()?.removePrefix("#") ?: return null
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return Color(0xFF000000 or t.toLong(16))
    }

    fun toHex(c: Color): String {
        val argb = c.toArgb()
        return "#%06X".format(argb and 0xFFFFFF)
    }

    /** The theme with a chosen accent; text on it and its soft tint are worked out for contrast. */
    fun withAccent(base: ExColors, family: ThemeFamily, accent: Color): ExColors {
        val onAccent = if (accent.luminance() > 0.45f) Color(0xFF1B1030) else Color.White
        val soft = lerp(base.background, accent, if (base.isDark) 0.28f else 0.2f)
        return if (family == ThemeFamily.DARK_ACADEMIA) {
            base.copy(accent = accent, onAccent = onAccent, accentSoft = soft, selection = accent, onSelection = onAccent)
        } else {
            base.copy(accent = accent, onAccent = onAccent, accentSoft = soft)
        }
    }

    fun of(family: ThemeFamily, dark: Boolean): ExColors = when (family) {
        ThemeFamily.DARK_ACADEMIA -> if (dark) academiaDark else academiaLight
        ThemeFamily.CANDY_PINK -> if (dark) candyDark else candyLight
    }
}

/** The brass pin and gold plates: Candy pink uses its own sunny yellow. */
fun ExColors.gold(family: ThemeFamily): Color = if (family == ThemeFamily.CANDY_PINK) selection else Color(0xFFD4AF37)
fun ExColors.onGold(family: ThemeFamily): Color = if (family == ThemeFamily.CANDY_PINK) onSelection else Color(0xFF1B1030)
