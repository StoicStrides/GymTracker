package com.stoicstrides.exercitium.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.ThemeFamily

/** Every colour the person can change, in plain words. */
enum class ColorRole(val label: String, val hint: String) {
    BACKGROUND("Background", "Behind everything"),
    SURFACE("Panels", "Cards and bars"),
    SURFACE_RAISED("Pop-ups and boxes", "Dialogs, set rows and the timer bar"),
    OUTLINE("Edges", "Borders, lines and the background pattern"),
    TEXT("Text", "Main writing"),
    TEXT_MUTED("Quiet text", "Hints, dates and labels"),
    ICON("Icons", "Back, menu and tab icons"),
    ACCENT("Accent", "Buttons, rings, ticks and graphs"),
    ON_ACCENT("Text on accent", "Writing on accent buttons"),
    SELECTION("Selection", "Chosen options and the tab highlight"),
    ON_SELECTION("Text on selection", "Writing on chosen options"),
    DANGER("Warnings", "Delete and too-fast warnings"),
}

fun ExColors.get(role: ColorRole): Color = when (role) {
    ColorRole.BACKGROUND -> background
    ColorRole.SURFACE -> surface
    ColorRole.SURFACE_RAISED -> surfaceRaised
    ColorRole.OUTLINE -> outline
    ColorRole.TEXT -> text
    ColorRole.TEXT_MUTED -> textMuted
    ColorRole.ICON -> icon
    ColorRole.ACCENT -> accent
    ColorRole.ON_ACCENT -> onAccent
    ColorRole.SELECTION -> selection
    ColorRole.ON_SELECTION -> onSelection
    ColorRole.DANGER -> danger
}

private fun ExColors.with(role: ColorRole, c: Color): ExColors = when (role) {
    ColorRole.BACKGROUND -> copy(background = c)
    ColorRole.SURFACE -> copy(surface = c)
    ColorRole.SURFACE_RAISED -> copy(surfaceRaised = c)
    ColorRole.OUTLINE -> copy(outline = c)
    ColorRole.TEXT -> copy(text = c)
    ColorRole.TEXT_MUTED -> copy(textMuted = c)
    ColorRole.ICON -> copy(icon = c)
    ColorRole.ACCENT -> copy(accent = c)
    ColorRole.ON_ACCENT -> copy(onAccent = c)
    ColorRole.SELECTION -> copy(selection = c)
    ColorRole.ON_SELECTION -> copy(onSelection = c)
    ColorRole.DANGER -> copy(danger = c)
}

object ThemeColors {

    /** Overrides are kept per theme and per mode: "CANDY_PINK.DARK.BACKGROUND" -> "#2E1027". */
    fun key(family: ThemeFamily, dark: Boolean, role: ColorRole) = key(family.name, dark, role)
    fun key(theme: String, dark: Boolean, role: ColorRole) = "$theme.${if (dark) "DARK" else "LIGHT"}.${role.name}"

    fun overridesFor(settings: AppSettings, dark: Boolean): Map<ColorRole, Color> =
        ColorRole.entries.mapNotNull { r ->
            Palettes.parseHex(settings.colorOverrides[key(settings.themeKey, dark, r)])?.let { r to it }
        }.toMap()

    /** The theme's colours as they come. */
    fun original(settings: AppSettings, dark: Boolean): ExColors = settings.ready?.let { Palettes.of(it) } ?: Palettes.of(settings.themeFamily, dark)

    /** The theme's colours with this phone's changes applied. */
    fun resolve(settings: AppSettings, dark: Boolean): ExColors {
        val base = original(settings, dark)
        val legacy = Palettes.parseHex(settings.accentHex)?.let { Palettes.withAccent(base, settings.themeFamily, it) } ?: base
        return apply(legacy, settings.themeFamily, overridesFor(settings, dark))
    }

    /**
     * Applies chosen colours. Colours not chosen but tied to one that was follow along:
     * the accent's soft tint, text on a new accent, the selection (except in Candy pink), and whether
     * the background counts as dark.
     */
    fun apply(base: ExColors, family: ThemeFamily, overrides: Map<ColorRole, Color>): ExColors {
        var c = base
        overrides.forEach { (r, col) -> c = c.with(r, col) }
        if (ColorRole.BACKGROUND in overrides) c = c.copy(isDark = c.background.luminance() < 0.4f)
        if (ColorRole.ACCENT in overrides && ColorRole.ON_ACCENT !in overrides) c = c.copy(onAccent = readableOn(c.accent))
        if (ColorRole.ACCENT in overrides || ColorRole.BACKGROUND in overrides) {
            c = c.copy(accentSoft = lerp(c.background, c.accent, if (c.isDark) 0.28f else 0.2f))
        }
        if (family != ThemeFamily.CANDY_PINK && ColorRole.ACCENT in overrides && ColorRole.SELECTION !in overrides) {
            c = c.copy(selection = c.accent, onSelection = if (ColorRole.ON_SELECTION in overrides) c.onSelection else c.onAccent)
        }
        if (ColorRole.SELECTION in overrides && ColorRole.ON_SELECTION !in overrides) c = c.copy(onSelection = readableOn(c.selection))
        return c
    }

    fun readableOn(bg: Color): Color = if (bg.luminance() > 0.45f) Color(0xFF1B1030) else Color.White

    /** WCAG contrast ratio, 1 to 21. 4.5 or more reads comfortably. */
    fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return if (la > lb) la / lb else lb / la
    }

    /** Whether two colours side by side are plainly different, in shade or in hue. */
    fun different(a: Color, b: Color): Boolean =
        kotlin.math.sqrt((a.red - b.red).let { it * it } + (a.green - b.green).let { it * it } + (a.blue - b.blue).let { it * it }) >= 0.35f

    /** Pairs that have become hard to read. */
    fun readabilityProblems(c: ExColors): List<String> = buildList {
        if (contrast(c.text, c.background) < 4.5) add("Text on the background")
        if (contrast(c.text, c.surface) < 4.5) add("Text on panels")
        if (contrast(c.onAccent, c.accent) < 3.0) add("Text on accent buttons")
        if (contrast(c.onSelection, c.selection) < 3.0) add("Text on selections")
        if (contrast(c.icon, c.surface) < 3.0) add("Icons on panels")
    }
}
