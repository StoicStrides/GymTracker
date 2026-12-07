package com.stoicstrides.exercitium.domain.units

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

/**
 * Everything is stored in one canonical unit (kilograms, metres, seconds).
 * These helpers convert only for display and input, so switching units never changes stored history.
 */
enum class BodyWeightUnit { STONE_POUNDS, KILOGRAMS }

enum class GymWeightUnit { KILOGRAMS, POUNDS }

enum class DistanceUnit { KILOMETRES, MILES }

data class StonePounds(val stone: Int, val pounds: Double)

object Units {
    const val KG_PER_LB = 0.45359237
    const val LB_PER_STONE = 14
    const val METRES_PER_MILE = 1609.344

    fun kgToLb(kg: Double): Double = kg / KG_PER_LB
    fun lbToKg(lb: Double): Double = lb * KG_PER_LB

    /** Half-up rounding that is not fooled by binary floating point (62.4999999 -> 62.5). */
    fun round(value: Double, decimals: Int): Double =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).toDouble()

    /** "71.5", "71", "0.25". Trailing zeros dropped, always a dot as the separator. */
    fun formatNumber(value: Double, maxDecimals: Int): String {
        val rounded = BigDecimal.valueOf(value).setScale(maxDecimals, RoundingMode.HALF_UP)
        val plain = rounded.stripTrailingZeros().toPlainString()
        return if (plain == "-0") "0" else plain
    }

    // ---- Body weight ----

    fun kgToStonePounds(kg: Double, poundDecimals: Int = 1): StonePounds {
        val totalLb = round(max(0.0, kgToLb(kg)), poundDecimals)
        var stone = floor(totalLb / LB_PER_STONE).toInt()
        var pounds = round(totalLb - stone * LB_PER_STONE, poundDecimals)
        if (pounds >= LB_PER_STONE) {
            stone += 1
            pounds = round(pounds - LB_PER_STONE, poundDecimals)
        }
        return StonePounds(stone, pounds)
    }

    fun stonePoundsToKg(stone: Int, pounds: Double): Double = lbToKg(stone * LB_PER_STONE + pounds)

    fun formatBodyWeight(kg: Double, unit: BodyWeightUnit): String = when (unit) {
        BodyWeightUnit.KILOGRAMS -> "${formatNumber(kg, 1)} kg"
        BodyWeightUnit.STONE_POUNDS -> {
            val sp = kgToStonePounds(kg)
            "${sp.stone} st ${formatNumber(sp.pounds, 1)} lb"
        }
    }

    // ---- Gym weights ----

    fun gymValue(kg: Double, unit: GymWeightUnit): Double = when (unit) {
        GymWeightUnit.KILOGRAMS -> kg
        GymWeightUnit.POUNDS -> kgToLb(kg)
    }

    fun gymValueToKg(value: Double, unit: GymWeightUnit): Double = when (unit) {
        GymWeightUnit.KILOGRAMS -> value
        GymWeightUnit.POUNDS -> lbToKg(value)
    }

    fun gymSymbol(unit: GymWeightUnit): String = when (unit) {
        GymWeightUnit.KILOGRAMS -> "kg"
        GymWeightUnit.POUNDS -> "lb"
    }

    fun defaultGymStep(unit: GymWeightUnit): Double = when (unit) {
        GymWeightUnit.KILOGRAMS -> 2.5
        GymWeightUnit.POUNDS -> 5.0
    }

    fun formatGymNumber(kg: Double, unit: GymWeightUnit): String = formatNumber(gymValue(kg, unit), 2)

    fun formatGymWeight(kg: Double, unit: GymWeightUnit): String =
        "${formatGymNumber(kg, unit)} ${gymSymbol(unit)}"

    /**
     * Steps a stored kg value by [steps] increments of [step] in the display unit,
     * so 135 lb + 5 lb is exactly 140 lb on screen.
     */
    fun stepGymWeight(kg: Double, unit: GymWeightUnit, step: Double, steps: Int): Double {
        val shown = round(gymValue(kg, unit), 2)
        val next = max(0.0, shown + step * steps)
        return gymValueToKg(next, unit)
    }

    /**
     * Steps through a ladder of set weights (such as a machine's stack), in kg.
     * Below or above the ladder it moves in plain steps (2.5 kg or 5 lb) and joins the ladder at its ends.
     */
    fun stepGymWeightLadder(kg: Double, unit: GymWeightUnit, ladder: List<Double>, steps: Int): Double {
        val rungs = ladder.filter { it > 0 }.distinct().sorted()
        if (rungs.isEmpty()) return stepGymWeight(kg, unit, defaultGymStep(unit), steps)
        val eps = 1e-6
        var v = kg
        repeat(kotlin.math.abs(steps)) {
            val plain = stepGymWeight(v, unit, defaultGymStep(unit), if (steps > 0) 1 else -1)
            v = if (steps > 0) {
                if (v < rungs.first() - eps) minOf(plain, rungs.first())
                else rungs.firstOrNull { it > v + eps } ?: plain
            } else {
                if (v > rungs.last() + eps) maxOf(plain, rungs.last())
                else rungs.lastOrNull { it < v - eps } ?: plain
            }
        }
        return v
    }

    // ---- Distance ----

    fun formatDistance(metres: Double, unit: DistanceUnit): String = when (unit) {
        DistanceUnit.KILOMETRES -> "${formatNumber(metres / 1000.0, 2)} km"
        DistanceUnit.MILES -> "${formatNumber(metres / METRES_PER_MILE, 2)} mi"
    }

    fun distanceValue(metres: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KILOMETRES -> metres / 1000.0
        DistanceUnit.MILES -> metres / METRES_PER_MILE
    }

    fun distanceValueToMetres(value: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KILOMETRES -> value * 1000.0
        DistanceUnit.MILES -> value * METRES_PER_MILE
    }

    fun distanceSymbol(unit: DistanceUnit): String = when (unit) {
        DistanceUnit.KILOMETRES -> "km"
        DistanceUnit.MILES -> "mi"
    }

    fun formatDistanceNumber(metres: Double, unit: DistanceUnit): String =
        formatNumber(distanceValue(metres, unit), 2)

    /** Steps distance by [steps] x [step] in the display unit (0.1 km or 0.1 mi by default). */
    fun stepDistance(metres: Double, unit: DistanceUnit, steps: Int, step: Double = 0.1): Double {
        val shown = round(distanceValue(metres, unit), 2)
        return distanceValueToMetres(max(0.0, shown + step * steps), unit)
    }

    // ---- Durations ----

    /** "0:45", "12:05", "1:02:03". */
    fun formatDuration(totalSeconds: Int): String {
        val s = max(0, totalSeconds)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.UK, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.UK, "%d:%02d", m, sec)
    }

    // ---- Input parsing ----

    /** Accepts "71.5", "71,5", " 71 ". Returns null for anything else or negatives. */
    fun parseDecimal(text: String): Double? {
        val cleaned = text.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        val v = cleaned.toDoubleOrNull() ?: return null
        return if (v < 0 || v.isNaN() || v.isInfinite()) null else v
    }

    /**
     * Accepts "11 st 2.5 lb", "11st 2", "11 2.5", "11-2", "11st". Returns kilograms, or null.
     */
    fun parseStonePounds(text: String): Double? {
        val lowered = text.trim().lowercase(Locale.UK)
            .replace(',', '.')
            .replace("stone", " ")
            .replace("st", " ")
            .replace("lbs", " ")
            .replace("lb", " ")
            .replace('-', ' ')
        val parts = lowered.split(' ').filter { it.isNotBlank() }
        if (parts.isEmpty() || parts.size > 2) return null
        val stone = parts[0].toIntOrNull() ?: return null
        val pounds = if (parts.size == 2) parts[1].toDoubleOrNull() ?: return null else 0.0
        if (stone < 0 || pounds < 0 || pounds >= LB_PER_STONE) return null
        return stonePoundsToKg(stone, pounds)
    }
}
