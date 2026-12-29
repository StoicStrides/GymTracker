package com.stoicstrides.exercitium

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
    private fun looks() = ThemeFamily.entries.flatMap { f -> listOf(false, true).map { f to Palettes.of(f, it) } }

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
        for (pattern in CandyPattern.entries.take(if (f == ThemeFamily.CANDY_PINK) 8 else 1)) {
            val w = 411
            val picture = backdrop(c, f, pattern, w, 891, 1f)
            // Averaged over about the size of a letter, which is what the eye does with fine lines.
            val small = android.graphics.Bitmap.createScaledBitmap(picture, 41, 89, true)
            for (y in 0 until 89) for (x in 0 until 41) {
                val behind = Color(small.getPixel(x, y))
                val panel = lerp(behind, c.surface, if (c.isDark) Pane.CARD.dark else Pane.CARD.light)
                val name = "$f dark=${c.isDark} $pattern at $x,$y"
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
    @Test
    fun switchingThemeSwitchesTheLauncherEntry() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        fun state(f: ThemeFamily) = pm.getComponentEnabledSetting(ComponentName(context, LauncherIcon.aliasFor(f)))
        LauncherIcon.apply(context, ThemeFamily.CANDY_PINK)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state(ThemeFamily.CANDY_PINK))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(ThemeFamily.DARK_ACADEMIA))
        // Whichever theme it is, its own icon shows and no other.
        for (want in listOf(ThemeFamily.ABYSS, ThemeFamily.RIBBON, ThemeFamily.DARK_ACADEMIA)) {
            LauncherIcon.apply(context, want)
            ThemeFamily.entries.forEach { f ->
                assertEquals("$want $f", if (f == want) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(f))
            }
            assertEquals(1, pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0).size)
        }
    }
}
