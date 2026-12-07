package com.stoicstrides.exercitium.domain

import com.stoicstrides.exercitium.data.db.BodyEntry
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.BodyValue
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.Units

/** An entry with its readings, by measure id. */
data class EntryWithValues(val entry: BodyEntry, val values: Map<Long, Double>)

/** The latest reading of one measure and the one before it, for the change shown. */
data class Latest(val value: Double, val entry: BodyEntry, val previous: Double?)

object BodyStats {

    fun join(entries: List<BodyEntry>, values: List<BodyValue>): List<EntryWithValues> {
        val byEntry = values.groupBy { it.entryId }
        return entries.map { e -> EntryWithValues(e, byEntry[e.id].orEmpty().associate { it.measureId to it.value }) }
    }

    /** Oldest first, one point per entry that has this reading. */
    fun series(entries: List<EntryWithValues>, measureId: Long): List<ChartPoint> =
        entries.sortedWith(compareBy({ it.entry.takenAt }, { it.entry.id }))
            .mapNotNull { e -> e.values[measureId]?.let { ChartPoint(e.entry.epochDay, it) } }

    fun latest(entries: List<EntryWithValues>, measureId: Long): Latest? {
        val withIt = entries.sortedWith(compareByDescending<EntryWithValues> { it.entry.takenAt }.thenByDescending { it.entry.id })
            .filter { measureId in it.values }
        val first = withIt.firstOrNull() ?: return null
        return Latest(first.values.getValue(measureId), first.entry, withIt.getOrNull(1)?.values?.get(measureId))
    }

    fun format(m: BodyMeasure, value: Double, unit: BodyWeightUnit): String = when (m.kind) {
        MeasureKind.BODY_WEIGHT -> Units.formatBodyWeight(value, unit)
        MeasureKind.MASS -> massText(value, unit)
        MeasureKind.PERCENT -> "${Units.formatNumber(value, 1)}%"
        MeasureKind.NUMBER -> Units.formatNumber(value, 1) + (m.unitLabel?.let { " $it" } ?: "")
    }

    /** "▲ 0.4 kg", "▼ 1.5%"; null when unchanged or nothing to compare with. */
    fun change(m: BodyMeasure, latest: Latest, unit: BodyWeightUnit): String? {
        val prev = latest.previous ?: return null
        val diff = latest.value - prev
        if (kotlin.math.abs(diff) < 1e-6) return "No change"
        val arrow = if (diff > 0) "▲" else "▼"
        val amount = when (m.kind) {
            MeasureKind.BODY_WEIGHT -> if (unit == BodyWeightUnit.KILOGRAMS) "${Units.formatNumber(kotlin.math.abs(diff), 1)} kg"
            else "${Units.formatNumber(Units.kgToLb(kotlin.math.abs(diff)), 1)} lb"
            MeasureKind.MASS -> massText(kotlin.math.abs(diff), unit)
            MeasureKind.PERCENT -> "${Units.formatNumber(kotlin.math.abs(diff), 1)}%"
            MeasureKind.NUMBER -> Units.formatNumber(kotlin.math.abs(diff), 1) + (m.unitLabel?.let { " $it" } ?: "")
        }
        return "$arrow $amount"
    }

    /** Other masses: kg, or lb when body weight is shown in stone and pounds. */
    fun massInLb(unit: BodyWeightUnit) = unit == BodyWeightUnit.STONE_POUNDS

    private fun massText(kg: Double, unit: BodyWeightUnit) =
        if (massInLb(unit)) "${Units.formatNumber(Units.kgToLb(kg), 1)} lb" else "${Units.formatNumber(kg, 1)} kg"

    /** Checks a typed reading; returns the canonical value or null if it isn't valid. */
    fun parse(m: BodyMeasure, text: String, unit: BodyWeightUnit): Double? {
        val v = Units.parseDecimal(text) ?: return null
        return when (m.kind) {
            MeasureKind.PERCENT -> v.takeIf { it <= 100.0 }
            MeasureKind.MASS -> if (massInLb(unit)) Units.lbToKg(v) else v
            MeasureKind.BODY_WEIGHT -> v // typed in kg; stone and pounds use two boxes
            MeasureKind.NUMBER -> v
        }
    }
}
