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

/**
 * Themes that are a set of colours over one of the styles above, always dark or always light.
 * [colours] are in the order of the Colours page: background, panels, pop-ups, edges, text, quiet text, icons,
 * accent, text on accent, selection, text on selection, warnings.
 */
enum class ReadyTheme(val label: String, val style: ThemeFamily, val dark: Boolean, val pattern: CandyPattern, val colours: String, val gentle: Boolean = false) {
    LAVA("Lava", ThemeFamily.CANDY_PINK, dark = true, CandyPattern.BUBBLES, "0D0706 1B100E 2B1814 B5330A FFF0E0 D2A898 FF9440 FF430F 1F0500 FFC21F 2A1500 FF9DB5"),
    ALIEN("Alien", ThemeFamily.CANDY_PINK, dark = true, CandyPattern.STARS, "120824 1E1038 2A184C 5B3A9E F1E9FF B9A3E3 C79BFF A45CFF 16042B 9DFF3C 122200 FF6B7D"),
    NORTHERN_LIGHTS("Northern lights", ThemeFamily.CANDY_PINK, dark = true, CandyPattern.STARS, "061018 0C1B26 132836 27505F F0FFFB C4E3DF 7FE9D0 26CC99 03231A A78BFF 140A33 FF7F8E"),
    ARCADE("Arcade", ThemeFamily.CANDY_PINK, dark = true, CandyPattern.GINGHAM, "0B0B2B 15153F 202056 4343A8 F3F0FF CBC7F7 5CE9FF FF3DA5 2A0018 29E3FF 00232B FFB03D"),
    TOADSTOOL("Toadstool", ThemeFamily.DARK_ACADEMIA, dark = true, CandyPattern.STARS, "101A12 1A2819 253722 4F6B41 F8F0DC B9BF9C E8D9AE F0604F 240503 F3E3BE 2A1A0C FFC04A"),
    STORM("Storm", ThemeFamily.CANDY_PINK, dark = true, CandyPattern.CLOUDS, "0F141B 19212B 243040 47596F EEF4FA B9C8D8 C4D6E8 5AA2FF 051A33 FFE14A 211C00 FF7B6B"),
    SORBET("Sorbet", ThemeFamily.CANDY_PINK, dark = false, CandyPattern.BUBBLES, "FFF0E3 FFFAF4 FFFFFF FFB98F 5A1F2B 94505A C2385C D42E5F FFFFFF FFC04D 4A2300 A34700", gentle = true),
    GLACIER("Glacier", ThemeFamily.DARK_ACADEMIA, dark = false, CandyPattern.STARS, "E3F0F7 F5FBFE FFFFFF 9CC4DA 0F2F45 3F6379 1B5E86 0B5FA5 FFFFFF FF8A5C 331000 B3261E");
}

/** Short enough to fit the theme picker. */
const val THEME_NAME_MAX = 24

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
    /** The ready-made theme in use, or null for [themeFamily] as it comes. When there is one, [themeFamily] is its style. */
    val ready: ReadyTheme? = null,
    /** Patterns picked for ready-made themes ("LAVA" to "HEARTS"). [candyPattern] is Candy pink's own. */
    val themePatterns: Map<String, String> = emptyMap(),
    /** Names given to themes ("CANDY_PINK" to "Bubblegum"). A theme without one keeps its own. */
    val themeNames: Map<String, String> = emptyMap(),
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

    val quiet: Boolean get() = ready?.gentle ?: themeFamily.soft
    val setFlareOn: Boolean get() = effects && (setFlare ?: !quiet)
    val restLightOn: Boolean get() = effects && (restLight ?: !quiet)
    val platesLiftOn: Boolean get() = effects && (platesLift ?: !quiet)
    val vibrationLevel: VibrationLevel get() = vibration ?: if (quiet) VibrationLevel.FULL else VibrationLevel.HEAVY


    /** The celebration chosen for a personal best, even while effects are off. */
    /** What this theme's own colours, name and pattern are kept under. */
    val themeKey: String get() = ready?.name ?: themeFamily.name
    val themeLabel: String get() = ready?.label ?: themeFamily.label
    val themeName: String get() = themeNames[themeKey]?.takeIf { it.isNotBlank() } ?: themeLabel

    fun wearing(theme: ThemeFamily): AppSettings = copy(themeFamily = theme, ready = null)
    fun wearing(theme: ReadyTheme): AppSettings = copy(themeFamily = theme.style, ready = theme)

    fun isDark(phoneIsDark: Boolean): Boolean = ready?.dark ?: when (darkMode) {
        DarkModePref.SYSTEM -> phoneIsDark
        DarkModePref.LIGHT -> false
        DarkModePref.DARK -> true
    }

    fun pattern(): CandyPattern = ready?.let { r -> CandyPattern.entries.firstOrNull { it.name == themePatterns[r.name] } ?: r.pattern } ?: candyPattern
    fun withPattern(p: CandyPattern): AppSettings = ready?.let { copy(themePatterns = themePatterns + (it.name to p.name)) } ?: copy(candyPattern = p)

    /** Gives the theme in use a new name. An empty one, or its own, puts the original back. */
    fun withThemeName(name: String): AppSettings {
        val clean = name.replace(Regex("\\s+"), " ").trim().take(THEME_NAME_MAX).trim()
        return copy(themeNames = if (clean.isEmpty() || clean == themeLabel) themeNames - themeKey else themeNames + (themeKey to clean))
    }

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
