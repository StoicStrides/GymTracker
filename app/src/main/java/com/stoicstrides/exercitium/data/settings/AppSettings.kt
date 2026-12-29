package com.stoicstrides.exercitium.data.settings

import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import kotlinx.serialization.Serializable

enum class ThemeFamily(val label: String, /** Rounded, springy and gentle, with quieter effects to start with. */ val soft: Boolean) {
    DARK_ACADEMIA("Dark academia", false),
    CANDY_PINK("Candy pink", true),
    ABYSS("Abyss", false),
    RIBBON("Ribbon", true),
}

enum class DarkModePref { SYSTEM, LIGHT, DARK }

/** How strong the app's vibrations are. The phone's own touch-vibration switch still wins. */
enum class VibrationLevel(val label: String) { OFF("Off"), LIGHT("Light"), FULL("Full"), HEAVY("Heavy") }

/** Celebration animations. Most belong to one theme; those without a family suit both. */
enum class CelebrationStyle(val label: String, val family: ThemeFamily?, val forRecord: Boolean = true, val forFinish: Boolean = true) {
    STACK_DROP("Stack drop", null, forFinish = false),
    TOTAL_LIFTED("Total lifted", null, forRecord = false),
    GILDED_SEAL("Gilded seal", ThemeFamily.DARK_ACADEMIA),
    CONSTELLATION("Constellation", ThemeFamily.DARK_ACADEMIA),
    INK_BLOOM("Ink bloom", ThemeFamily.DARK_ACADEMIA),
    CONFETTI("Confetti", ThemeFamily.CANDY_PINK),
    HEART_BURST("Heart burst", ThemeFamily.CANDY_PINK),
    SPARKLES("Sparkles", ThemeFamily.CANDY_PINK),
    BUBBLES("Bubbles", ThemeFamily.CANDY_PINK),
    SURFACING("Rising lights", ThemeFamily.ABYSS),
    BIG_BOW("Big bow", ThemeFamily.RIBBON),
    OFF("Off", null);

    /** Whether it's offered in a theme. The newer themes borrow the ones that suit them. */
    fun suits(theme: ThemeFamily): Boolean = family == null || family == theme ||
        (theme == ThemeFamily.ABYSS && this == BUBBLES) ||
        (theme == ThemeFamily.RIBBON && (this == CONFETTI || this == HEART_BURST || this == SPARKLES))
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
    val pbStyleAcademia: CelebrationStyle = CelebrationStyle.STACK_DROP,
    val pbStyleCandy: CelebrationStyle = CelebrationStyle.CONFETTI,
    val finishStyleAcademia: CelebrationStyle = CelebrationStyle.TOTAL_LIFTED,
    val finishStyleCandy: CelebrationStyle = CelebrationStyle.HEART_BURST,
    /** Show the workout screen over the lock screen during a workout. */
    val showOnLockScreen: Boolean = true,
    /** The weight chooser for exercises that haven't been given their own. */
    val weightPicker: WeightPicker = WeightPicker.STACK,
    /** The one switch for every effect and celebration. */
    val effects: Boolean = true,
    /** Each effect: null follows the theme (on for Dark academia, off for Candy pink) until it's changed. */
    val setFlare: Boolean? = null,
    val restLight: Boolean? = null,
    val platesLift: Boolean? = null,
    /** Null follows the theme: Heavy for Dark academia, Full for Candy pink. */
    val vibration: VibrationLevel? = null,
    /** Added weights taken off an exercise's stack or dial, and when. Lifting one again brings it back. */
    val removedWeights: Map<String, Long> = emptyMap(),
    /** Every panel and button as liquid glass, in whichever theme is on. */
    val glass: Boolean = false,
    val pbStyleAbyss: CelebrationStyle = CelebrationStyle.SURFACING,
    val finishStyleAbyss: CelebrationStyle = CelebrationStyle.TOTAL_LIFTED,
    val pbStyleRibbon: CelebrationStyle = CelebrationStyle.BIG_BOW,
    val finishStyleRibbon: CelebrationStyle = CelebrationStyle.SPARKLES,
) {
    private fun weightKey(exerciseId: Long, kg: Double) = "$exerciseId:" + String.format(java.util.Locale.ROOT, "%.2f", kg)
    fun weightRemovedAt(exerciseId: Long, kg: Double): Long? = removedWeights[weightKey(exerciseId, kg)]
    fun withWeightRemoved(exerciseId: Long, kg: Double, at: Long?): AppSettings =
        copy(removedWeights = if (at == null) removedWeights - weightKey(exerciseId, kg) else removedWeights + (weightKey(exerciseId, kg) to at))

    private val quiet: Boolean get() = themeFamily.soft
    val setFlareOn: Boolean get() = effects && (setFlare ?: !quiet)
    val restLightOn: Boolean get() = effects && (restLight ?: !quiet)
    val platesLiftOn: Boolean get() = effects && (platesLift ?: !quiet)
    val vibrationLevel: VibrationLevel get() = vibration ?: if (quiet) VibrationLevel.FULL else VibrationLevel.HEAVY


    /** The celebration chosen for a personal best, even while effects are off. */
    fun pbStyle(): CelebrationStyle = when (themeFamily) {
        ThemeFamily.DARK_ACADEMIA -> pbStyleAcademia
        ThemeFamily.CANDY_PINK -> pbStyleCandy
        ThemeFamily.ABYSS -> pbStyleAbyss
        ThemeFamily.RIBBON -> pbStyleRibbon
    }
    fun finishStyle(): CelebrationStyle = when (themeFamily) {
        ThemeFamily.DARK_ACADEMIA -> finishStyleAcademia
        ThemeFamily.CANDY_PINK -> finishStyleCandy
        ThemeFamily.ABYSS -> finishStyleAbyss
        ThemeFamily.RIBBON -> finishStyleRibbon
    }

    fun withPbStyle(s: CelebrationStyle): AppSettings = when (themeFamily) {
        ThemeFamily.DARK_ACADEMIA -> copy(pbStyleAcademia = s)
        ThemeFamily.CANDY_PINK -> copy(pbStyleCandy = s)
        ThemeFamily.ABYSS -> copy(pbStyleAbyss = s)
        ThemeFamily.RIBBON -> copy(pbStyleRibbon = s)
    }
    fun withFinishStyle(s: CelebrationStyle): AppSettings = when (themeFamily) {
        ThemeFamily.DARK_ACADEMIA -> copy(finishStyleAcademia = s)
        ThemeFamily.CANDY_PINK -> copy(finishStyleCandy = s)
        ThemeFamily.ABYSS -> copy(finishStyleAbyss = s)
        ThemeFamily.RIBBON -> copy(finishStyleRibbon = s)
    }

    /** What a celebration goes back to when it's switched on again: the one each theme starts with. */
    fun usualPbStyle(): CelebrationStyle = AppSettings(themeFamily = themeFamily).pbStyle()
    fun usualFinishStyle(): CelebrationStyle = AppSettings(themeFamily = themeFamily).finishStyle()

    /** What actually plays: [CelebrationStyle.OFF] shows a short message instead. */
    fun pbStyleNow(): CelebrationStyle = if (effects) pbStyle() else CelebrationStyle.OFF
    fun finishStyleNow(): CelebrationStyle = if (effects) finishStyle() else CelebrationStyle.OFF
}

val MATRIX_STACK_KG = listOf(14.0, 18.0, 23.0, 25.0, 27.0, 32.0, 37.0, 39.0, 45.0, 52.0, 59.0)

/** True when the optional reminder is on and the last backup is older than its interval. */
fun AppSettings.backupDue(nowMillis: Long): Boolean {
    val days = backupReminder.days ?: return false
    val last = lastBackupAtMillis ?: return true
    return nowMillis - last >= days * 24L * 60 * 60 * 1000
}
