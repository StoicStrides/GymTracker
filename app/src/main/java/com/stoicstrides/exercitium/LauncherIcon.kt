package com.stoicstrides.exercitium

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.ColorRole
import com.stoicstrides.exercitium.ui.theme.ThemeColors

/**
 * Shows the launcher icon that matches the theme, by switching between launcher entries. Android only allows
 * icons that came with the app, so for colours picked by hand it's the closest of a set, on dark or on light.
 */
object LauncherIcon {

    private const val PACKAGE = "com.stoicstrides.exercitium"

    /** The colours there are icons for. Each has an entry in the manifest for dark and for light. */
    private val hues = linkedMapOf(
        "Red" to Color(0xFFF0453A),
        "Ember" to Color(0xFFFF430F),
        "Orange" to Color(0xFFFF8A1F),
        "Gold" to Color(0xFFD4AF37),
        "Yellow" to Color(0xFFFFDD40),
        "Lime" to Color(0xFF9DFF3C),
        "Green" to Color(0xFF3FBF5A),
        "Mint" to Color(0xFF2BD9A4),
        "Cyan" to Color(0xFF29D3F0),
        "Blue" to Color(0xFF4F9BFF),
        "Indigo" to Color(0xFF6C63FF),
        "Violet" to Color(0xFFA45CFF),
        "Magenta" to Color(0xFFE04BD8),
        "Pink" to Color(0xFFFF3DA5),
        "Blush" to Color(0xFFF7A8C4),
        "Cream" to Color(0xFFF3E3BE),
        "Silver" to Color(0xFFC4CFDA),
    )

    private val themed = ThemeFamily.entries.associateWith { aliasFor(it) }
    val all: List<String> = themed.values + hues.keys.flatMap { listOf("$PACKAGE.LauncherDark$it", "$PACKAGE.LauncherLight$it") }

    fun aliasFor(family: ThemeFamily): String = when (family) {
        ThemeFamily.DARK_ACADEMIA -> "$PACKAGE.LauncherAcademia"
        ThemeFamily.CANDY_PINK -> "$PACKAGE.LauncherCandy"
        ThemeFamily.ABYSS -> "$PACKAGE.LauncherAbyss"
        ThemeFamily.RIBBON -> "$PACKAGE.LauncherRibbon"
    }

    /** The theme's own icon, or the closest match when its accent or background has been changed. */
    fun aliasFor(settings: AppSettings): String {
        fun changed(dark: Boolean) = settings.ready != null || settings.accentHex != null ||
            ThemeColors.overridesFor(settings, dark).keys.any { it == ColorRole.ACCENT || it == ColorRole.BACKGROUND }
        // When light and dark follow the phone, the icon doesn't: one that changed every evening could lose its place on the home screen.
        val dark = settings.ready?.dark ?: when (settings.darkMode) {
            DarkModePref.DARK -> true
            DarkModePref.LIGHT -> false
            DarkModePref.SYSTEM -> changed(true) || !changed(false)
        }
        if (!changed(dark)) return aliasFor(settings.themeFamily)
        val c = ThemeColors.resolve(settings, dark)
        return "$PACKAGE.Launcher${if (c.isDark) "Dark" else "Light"}${closest(c.accent)}"
    }

    /** By how alike they look, rather than by their numbers. */
    private fun closest(to: Color): String {
        val a = to.convert(ColorSpaces.Oklab)
        return hues.minBy { (_, h) ->
            val b = h.convert(ColorSpaces.Oklab)
            // Which colour it is matters more than how bright it is.
            val l = (a.red - b.red) * 0.6f
            l * l + (a.green - b.green).let { it * it } + (a.blue - b.blue).let { it * it }
        }.key
    }

    fun apply(context: Context, settings: AppSettings) {
        val prefs = context.getSharedPreferences("launcher_icon", Context.MODE_PRIVATE)
        val want = aliasFor(settings)
        // Before 0.10.1 only the theme was noted.
        val shown = prefs.getString("alias", null)
            ?: ThemeFamily.entries.firstOrNull { it.name == prefs.getString("family", null) }?.let { aliasFor(it) }
            ?: aliasFor(ThemeFamily.DARK_ACADEMIA)
        if (shown == want) return
        val pm = context.packageManager
        // Enable the new entry before disabling the old one, so there is always one to tap.
        pm.setComponentEnabledSetting(ComponentName(context.packageName, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (other in all) {
            if (other == want) continue
            val name = ComponentName(context.packageName, other)
            val on = when (pm.getComponentEnabledSetting(name)) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> other == aliasFor(ThemeFamily.DARK_ACADEMIA)
                else -> false
            }
            if (on) pm.setComponentEnabledSetting(name, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        prefs.edit().putString("alias", want).apply()
    }
}
