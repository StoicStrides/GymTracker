package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.backup.BackupCodec
import com.stoicstrides.exercitium.data.backup.BackupFile
import com.stoicstrides.exercitium.data.backup.DecodeResult
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.BackupReminder
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.data.settings.CelebrationStyle
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.data.settings.backupDue
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val sample = BackupFile(
        appVersion = "0.1.0",
        createdAtMillis = 1_765_000_000_000,
        settings = AppSettings(
            themeFamily = ThemeFamily.CANDY_PINK,
            darkMode = DarkModePref.DARK,
            bodyWeightUnit = BodyWeightUnit.KILOGRAMS,
            gymWeightUnit = GymWeightUnit.POUNDS,
            backupReminder = BackupReminder.MONTHLY,
            lastBackupAtMillis = 123L,
        ),
    )

    @Test
    fun roundTrip() {
        val result = BackupCodec.decode(BackupCodec.encode(sample))
        assertTrue(result is DecodeResult.Ok)
        assertEquals(sample.settings, (result as DecodeResult.Ok).backup.settings)
        assertEquals(sample.createdAtMillis, result.backup.createdAtMillis)
    }

    @Test
    fun newThemesAndGlassRoundTrip() {
        val s = AppSettings(themeFamily = ThemeFamily.ABYSS, glass = true).withPbStyle(CelebrationStyle.BUBBLES).withFinishStyle(CelebrationStyle.SURFACING)
            .copy(themeFamily = ThemeFamily.RIBBON).withPbStyle(CelebrationStyle.CONFETTI)
        assertEquals(s, (BackupCodec.decode(BackupCodec.encode(sample.copy(settings = s))) as DecodeResult.Ok).backup.settings)
        // Each theme keeps its own.
        assertEquals(CelebrationStyle.CONFETTI, s.pbStyle())
        assertEquals(CelebrationStyle.BUBBLES, s.copy(themeFamily = ThemeFamily.ABYSS).pbStyle())
        assertEquals(CelebrationStyle.STACK_DROP, s.copy(themeFamily = ThemeFamily.DARK_ACADEMIA).pbStyle())
        // And each starts with ones it offers.
        ThemeFamily.entries.forEach { f ->
            val fresh = AppSettings(themeFamily = f)
            assertTrue("$f", fresh.pbStyle().suits(f) && fresh.pbStyle().forRecord && fresh.finishStyle().suits(f) && fresh.finishStyle().forFinish)
        }
    }

    @Test
    fun olderFileWithMissingSectionsStillLoads() {
        val old = """{"app":"Exercitium","formatVersion":1,"settings":{"themeFamily":"CANDY_PINK"}}"""
        val result = BackupCodec.decode(old) as DecodeResult.Ok
        assertEquals(ThemeFamily.CANDY_PINK, result.backup.settings.themeFamily)
        assertEquals(BodyWeightUnit.STONE_POUNDS, result.backup.settings.bodyWeightUnit)
    }

    @Test
    fun unknownFieldsAndValuesAreIgnored() {
        val text = """{"app":"Exercitium","formatVersion":1,"futureThing":[1,2],
            "settings":{"themeFamily":"SOME_FUTURE_THEME","gymWeightUnit":"POUNDS"},
            "data":{"exercises":[]}}"""
        val result = BackupCodec.decode(text) as DecodeResult.Ok
        assertEquals(ThemeFamily.DARK_ACADEMIA, result.backup.settings.themeFamily)
        assertEquals(GymWeightUnit.POUNDS, result.backup.settings.gymWeightUnit)
    }

    @Test
    fun newerFormatIsRefused() {
        val text = """{"app":"Exercitium","formatVersion":99}"""
        assertEquals(DecodeResult.TooNew(99), BackupCodec.decode(text))
    }

    @Test
    fun otherFilesAreRefused() {
        assertEquals(DecodeResult.NotABackup, BackupCodec.decode("hello"))
        assertEquals(DecodeResult.NotABackup, BackupCodec.decode("""{"app":"SomethingElse"}"""))
        assertEquals(DecodeResult.NotABackup, BackupCodec.decode("[1,2,3]"))
    }

    @Test
    fun reminderTiming() {
        val day = 24L * 60 * 60 * 1000
        val off = AppSettings(backupReminder = BackupReminder.OFF)
        assertFalse(off.backupDue(100 * day))
        val weekly = AppSettings(backupReminder = BackupReminder.WEEKLY, lastBackupAtMillis = 10 * day)
        assertFalse(weekly.backupDue(16 * day))
        assertTrue(weekly.backupDue(17 * day))
        assertTrue(AppSettings(backupReminder = BackupReminder.MONTHLY).backupDue(0))
    }
}
