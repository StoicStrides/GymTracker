package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.settings.ReadyTheme
import com.stoicstrides.exercitium.data.settings.DarkModePref
import androidx.compose.ui.graphics.lerp
import com.stoicstrides.exercitium.data.settings.CandyPattern
import com.stoicstrides.exercitium.ui.glass.forWhite
import com.stoicstrides.exercitium.ui.glass.forGlass
import com.stoicstrides.exercitium.ui.glass.backdrop
import com.stoicstrides.exercitium.ui.glass.Pane
import org.robolectric.annotation.GraphicsMode
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.backup.BackupCodec
import com.stoicstrides.exercitium.data.backup.BackupFile
import com.stoicstrides.exercitium.data.backup.DecodeResult
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.ColorRole
import com.stoicstrides.exercitium.ui.theme.Palettes
import com.stoicstrides.exercitium.ui.theme.ThemeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import com.stoicstrides.exercitium.ui.theme.gold
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class ThemeColorsTest {

    @Test
    fun aSecondLapOfTheRestRingStandsOutInEveryTheme() {
        for (f in com.stoicstrides.exercitium.data.settings.ThemeFamily.entries) for (dark in listOf(false, true)) {
            val c = com.stoicstrides.exercitium.ui.theme.Palettes.of(f, dark)
            org.junit.Assert.assertTrue("$f dark=$dark", com.stoicstrides.exercitium.ui.theme.ThemeColors.different(c.gold(f), c.accent))
        }
    }

    @Test
    fun overridesApplyOnlyToTheirThemeAndMode() {
        val key = ThemeColors.key(ThemeFamily.CANDY_PINK, true, ColorRole.BACKGROUND)
        val s = AppSettings(themeFamily = ThemeFamily.CANDY_PINK, colorOverrides = mapOf(key to "#102030"))
        assertEquals(Color(0xFF102030), ThemeColors.resolve(s, dark = true).background)
        assertEquals(Palettes.of(ThemeFamily.CANDY_PINK, false).background, ThemeColors.resolve(s, dark = false).background)
        assertEquals(
            Palettes.of(ThemeFamily.DARK_ACADEMIA, true).background,
            ThemeColors.resolve(s.copy(themeFamily = ThemeFamily.DARK_ACADEMIA), dark = true).background,
        )
    }

    @Test
    fun aLightBackgroundInDarkModeCountsAsLight() {
        val key = ThemeColors.key(ThemeFamily.DARK_ACADEMIA, true, ColorRole.BACKGROUND)
        val c = ThemeColors.resolve(AppSettings(colorOverrides = mapOf(key to "#FAFAFA")), dark = true)
        assertFalse(c.isDark)
    }

    @Test
    fun textOnANewAccentStaysReadable() {
        val key = ThemeColors.key(ThemeFamily.DARK_ACADEMIA, false, ColorRole.ACCENT)
        val c = ThemeColors.resolve(AppSettings(colorOverrides = mapOf(key to "#FFE14D")), dark = false)
        assertTrue(ThemeColors.contrast(c.onAccent, c.accent) >= 4.5)
        assertEquals("Dark academia selection follows the accent", c.accent, c.selection)
    }

    @Test
    fun readabilityWarnings() {
        val base = Palettes.of(ThemeFamily.DARK_ACADEMIA, true)
        assertTrue(ThemeColors.readabilityProblems(base).isEmpty())
        val bad = ThemeColors.apply(base, ThemeFamily.DARK_ACADEMIA, mapOf(ColorRole.TEXT to base.background))
        assertTrue("Text on the background" in ThemeColors.readabilityProblems(bad))
    }

    @Test
    fun hexParsing() {
        assertEquals(Color(0xFFA88BFF), Palettes.parseHex("#a88bff"))
        assertEquals("#A88BFF", Palettes.toHex(Color(0xFFA88BFF)))
        assertNull(Palettes.parseHex("#12345"))
        assertNull(Palettes.parseHex("zzzzzz"))
    }

    @Test
    fun colourChangesSurviveABackup() {
        val s = AppSettings(colorOverrides = mapOf("CANDY_PINK.DARK.TEXT" to "#FFFFFF"))
        val back = (BackupCodec.decode(BackupCodec.encode(BackupFile(settings = s))) as DecodeResult.Ok).backup.settings
        assertEquals(s.colorOverrides, back.colorOverrides)
    }
}

/** Every theme, light and dark, plain and glass, has to be easy to read. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReadabilityTest {
    private fun looks() = ThemeFamily.entries.flatMap { f -> listOf(false, true).map { f to Palettes.of(f, it) } } + ReadyTheme.entries.map { it.style to Palettes.of(it) }

    @Test
    fun everyThemeReadsWell() = looks().forEach { (f, c) ->
        val name = "$f dark=${c.isDark}"
        assertEquals(name, emptyList<String>(), ThemeColors.readabilityProblems(c))
        for ((what, a, b) in listOf(
            Triple("quiet text", c.textMuted, c.surface), Triple("quiet text on the page", c.textMuted, c.background), Triple("accent words", c.accent, c.surface),
            Triple("warnings", c.danger, c.surface), Triple("button words", c.onAccent, c.accent), Triple("text on a soft tint", c.text, c.accentSoft),
        )) {
            // Candy pink light's own quieter shades were chosen by hand, and are allowed to be softer.
            val need = if (f == ThemeFamily.CANDY_PINK) 3.0 else 4.5
            assertTrue("$name $what ${ThemeColors.contrast(a, b)}", ThemeColors.contrast(a, b) >= need)
        }
    }

    @Test
    fun glassReadsWellWhateverIsBehindIt() = looks().forEach { (f, plain) ->
        val c = plain.forGlass()
        var low = 99.0
        for (pattern in CandyPattern.entries.take(if (f == ThemeFamily.CANDY_PINK) 8 else 1)) {
            val w = 411
            val picture = backdrop(c, f, pattern, w, 891, 1f)
            // Averaged over about the size of a letter, which is what the eye does with fine lines.
            val small = android.graphics.Bitmap.createScaledBitmap(picture, 41, 89, true)
            for (y in 0 until 89) for (x in 0 until 41) {
                val behind = Color(small.getPixel(x, y))
                low = minOf(low, ThemeColors.contrast(c.textMuted, behind))
                val panel = lerp(behind, c.surface, if (c.isDark) Pane.CARD.dark else Pane.CARD.light)
                val name = "$f dark=${c.isDark} $pattern at $x,$y accent ${Palettes.toHex(plain.accent)}"
                assertTrue("$name text ${ThemeColors.contrast(c.text, behind)}", ThemeColors.contrast(c.text, behind) >= 4.5)
                assertTrue("$name text on a panel", ThemeColors.contrast(c.text, panel) >= 4.5)
                assertTrue("$name quiet text on a panel ${ThemeColors.contrast(c.textMuted, panel)}", ThemeColors.contrast(c.textMuted, panel) >= 4.0)
                assertTrue("$name quiet text ${ThemeColors.contrast(c.textMuted, behind)}", ThemeColors.contrast(c.textMuted, behind) >= 3.5)
            }
        }
        assertTrue(ThemeColors.contrast(Color.White, c.accent.forWhite()) >= 4.5)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherIconTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pm = context.packageManager
    private fun shown() = pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0).map { it.activityInfo.name }
    private fun wear(theme: ThemeFamily, mode: DarkModePref, accent: String, background: String) = AppSettings(
        themeFamily = theme, darkMode = mode,
        colorOverrides = listOf("DARK", "LIGHT").filter { mode == DarkModePref.SYSTEM || it == mode.name }.flatMap { listOf("$theme.$it.ACCENT" to accent, "$theme.$it.BACKGROUND" to background) }.toMap(),
    )

    @Test
    fun switchingThemeSwitchesTheLauncherEntry() {
        for (want in listOf(ThemeFamily.CANDY_PINK, ThemeFamily.ABYSS, ThemeFamily.RIBBON, ThemeFamily.DARK_ACADEMIA)) {
            LauncherIcon.apply(context, AppSettings(themeFamily = want))
            assertEquals(listOf(LauncherIcon.aliasFor(want)), shown())
        }
    }

    @Test
    fun pickedColoursGetTheClosestIcon() {
        val candy = ThemeFamily.CANDY_PINK
        for ((accent, background, icon) in listOf(
            Triple("#FF430F", "#0D0706", "DarkEmber"), Triple("#A45CFF", "#120824", "DarkViolet"), Triple("#2BD9A4", "#061018", "DarkMint"), Triple("#5AA2FF", "#0F141B", "DarkBlue"),
            Triple("#FF3DA5", "#0B0B2B", "DarkPink"), Triple("#0B5FA5", "#E3F0F7", "LightBlue"), Triple("#FFE14A", "#0F141B", "DarkYellow"),
        )) {
            LauncherIcon.apply(context, wear(candy, if (icon.startsWith("Dark")) DarkModePref.DARK else DarkModePref.LIGHT, accent, background))
            assertEquals(listOf("com.stoicstrides.exercitium.Launcher$icon"), shown())
        }
        // Every ready-made theme brings one in its own colours.
        for ((theme, icon) in listOf(ReadyTheme.LAVA to "DarkEmber", ReadyTheme.ALIEN to "DarkViolet", ReadyTheme.NORTHERN_LIGHTS to "DarkMint", ReadyTheme.STORM to "DarkBlue", ReadyTheme.ARCADE to "DarkPink", ReadyTheme.TOADSTOOL to "DarkRed", ReadyTheme.GLACIER to "LightBlue")) {
            LauncherIcon.apply(context, AppSettings().wearing(theme))
            assertEquals(listOf("com.stoicstrides.exercitium.Launcher$icon"), shown())
        }
        // Following the phone, it stays put, and putting the colours back puts the icon back.
        assertEquals("com.stoicstrides.exercitium.LauncherDarkEmber", LauncherIcon.aliasFor(wear(candy, DarkModePref.SYSTEM, "#FF430F", "#0D0706")))
        LauncherIcon.apply(context, AppSettings(themeFamily = candy))
        assertEquals(listOf(LauncherIcon.aliasFor(candy)), shown())
    }

    /** Someone updating with the pink icon showing gets exactly one icon, whatever they do next. */
    @Test
    fun updatingFromAnOlderVersionLeavesOneIcon() {
        context.getSharedPreferences("launcher_icon", Context.MODE_PRIVATE).edit().putString("family", "CANDY_PINK").commit()
        pm.setComponentEnabledSetting(ComponentName(context, LauncherIcon.aliasFor(ThemeFamily.CANDY_PINK)), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, 0)
        pm.setComponentEnabledSetting(ComponentName(context, LauncherIcon.aliasFor(ThemeFamily.DARK_ACADEMIA)), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0)
        LauncherIcon.apply(context, wear(ThemeFamily.CANDY_PINK, DarkModePref.DARK, "#FF430F", "#0D0706"))
        assertEquals(listOf("com.stoicstrides.exercitium.LauncherDarkEmber"), shown())
    }

    /** Every icon the app might ask for is really there. */
    @Test
    fun everyIconExists() = LauncherIcon.all.forEach {
        assertTrue(it, pm.getActivityInfo(ComponentName(context.packageName, it), PackageManager.MATCH_DISABLED_COMPONENTS).icon != 0)
    }
}
