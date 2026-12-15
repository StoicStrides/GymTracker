package com.stoicstrides.exercitium.data.settings

import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import kotlinx.serialization.Serializable

enum class ThemeFamily { DARK_ACADEMIA, CANDY_PINK }

enum class DarkModePref { SYSTEM, LIGHT, DARK }

/** Celebration animations. Each belongs to one theme. */
enum class CelebrationStyle(val label: String, val family: ThemeFamily) {
    GILDED_SEAL("Gilded seal", ThemeFamily.DARK_ACADEMIA),
    CONSTELLATION("Constellation", ThemeFamily.DARK_ACADEMIA),
    INK_BLOOM("Ink bloom", ThemeFamily.DARK_ACADEMIA),
    CONFETTI("Confetti", ThemeFamily.CANDY_PINK),
    HEART_BURST("Heart burst", ThemeFamily.CANDY_PINK),
    SPARKLES("Sparkles", ThemeFamily.CANDY_PINK),
    BUBBLES("Bubbles", ThemeFamily.CANDY_PINK),
}

/** Candy pink's background print. */
enum class CandyPattern(val label: String) {
    BOWS("Bows"), BUBBLES("Bubbles"), HEARTS("Hearts"), CLOUDS("Clouds"),
    STARS("Stars"), GINGHAM("Gingham"), POLKA_DOTS("Polka dots"), GARDEN("Garden"),
}

enum class BackupReminder(val days: Int?) { OFF(null), WEEKLY(7), MONTHLY(30) }

/**
 * Per-phone settings. Every field has a default so older backups and older installs always load.
 */
@Serializable
data class AppSettings(
    val themeFamily: ThemeFamily = ThemeFamily.DARK_ACADEMIA,
    val darkMode: DarkModePref = DarkModePref.SYSTEM,
    val bodyWeightUnit: BodyWeightUnit = BodyWeightUnit.STONE_POUNDS,
    val gymWeightUnit: GymWeightUnit = GymWeightUnit.KILOGRAMS,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETRES,
    val backupReminder: BackupReminder = BackupReminder.OFF,
    val lastBackupAtMillis: Long? = null,
    val restSeconds: Int = 90,
    val autoRest: Boolean = true,
    val timerSound: Boolean = true,
    val customTimers: List<Int> = listOf(30, 60, 120, 300),
    /** Custom accent colour as "#RRGGBB", or null for the theme's own. */
    val accentHex: String? = null,
    val candyPattern: CandyPattern = CandyPattern.POLKA_DOTS,
    /** This phone's colour changes, per theme and mode ("CANDY_PINK.DARK.BACKGROUND" to "#RRGGBB"). */
    val colorOverrides: Map<String, String> = emptyMap(),
    /** Weights the steppers move between, in kg (a Matrix machine stack by default). Empty: plain steps. */
    val weightStepsKg: List<Double> = MATRIX_STACK_KG,
    /** Seconds of "3, 2, 1" before a set's timer starts. */
    val countInSeconds: Int = 3,
    /** Seconds taken off a set when Stop is tapped (putting the weight down, picking up the phone). */
    val stopOffsetSeconds: Int = 2,
    /** Start the next set's timer by itself when the rest ends. */
    val autoNextSet: Boolean = false,
    /** Chosen celebrations, kept per theme so switching theme keeps each one's choice. */
    val pbStyleAcademia: CelebrationStyle = CelebrationStyle.GILDED_SEAL,
    val pbStyleCandy: CelebrationStyle = CelebrationStyle.CONFETTI,
    val finishStyleAcademia: CelebrationStyle = CelebrationStyle.CONSTELLATION,
    val finishStyleCandy: CelebrationStyle = CelebrationStyle.HEART_BURST,
    /** Show the workout screen over the lock screen during a workout. */
    val showOnLockScreen: Boolean = true,
) {
    fun pbStyle(): CelebrationStyle = if (themeFamily == ThemeFamily.CANDY_PINK) pbStyleCandy else pbStyleAcademia
    fun finishStyle(): CelebrationStyle = if (themeFamily == ThemeFamily.CANDY_PINK) finishStyleCandy else finishStyleAcademia
}

val MATRIX_STACK_KG = listOf(14.0, 18.0, 23.0, 25.0, 27.0, 32.0, 37.0, 39.0, 45.0, 52.0, 59.0)

/** True when the optional reminder is on and the last backup is older than its interval. */
fun AppSettings.backupDue(nowMillis: Long): Boolean {
    val days = backupReminder.days ?: return false
    val last = lastBackupAtMillis ?: return true
    return nowMillis - last >= days * 24L * 60 * 60 * 1000
}
