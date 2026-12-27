package com.stoicstrides.exercitium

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
        LauncherIcon.apply(context, ThemeFamily.DARK_ACADEMIA)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state(ThemeFamily.DARK_ACADEMIA))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(ThemeFamily.CANDY_PINK))
    }
}
