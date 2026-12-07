package com.stoicstrides.exercitium.domain

import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.domain.units.Units
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What was read from a result sheet: the date (if found) and values by measure id, in canonical units. */
data class ParsedSheet(val takenAt: LocalDateTime?, val values: Map<Long, Double>)

/**
 * Turns recognised text such as "weight: 71kg  muscle: 46%  fat: 20%" into readings.
 * Labels are matched longest first, and each match is blanked out, so "Visceral fat: 7"
 * is never read as "Fat". Common recognition slips (l for 1, O for 0) in numbers are fixed.
 */
object SheetParser {

    private val synonyms = mapOf(
        "weight" to listOf("body weight", "weight", "wt"),
        "muscle" to listOf("muscle mass", "muscle"),
        "fat" to listOf("body fat", "fat"),
        "hydration" to listOf("body water", "hydration", "water"),
    )

    private const val NUM = "([0-9][0-9oOlIi]*(?:[.,][0-9oOlIi]+)?)"

    fun parse(text: String, measures: List<BodyMeasure>): ParsedSheet {
        var work = text.lowercase().replace(' ', ' ')
        val values = mutableMapOf<Long, Double>()

        val labelled = measures.flatMap { m ->
            (synonyms[m.code].orEmpty() + m.name.lowercase().trim()).distinct().filter { it.isNotBlank() }.map { it to m }
        }.sortedByDescending { it.first.length }

        for ((label, m) in labelled) {
            if (m.id in values) continue
            val pattern = Regex(
                "(?<![a-z])" + Regex.escape(label).replace(" ", "\\E\\s+\\Q") + "(?![a-z])" +
                    "\\s*[:=\\-]?\\s*" + NUM + "\\s*(kgs?|lbs?|st|%)?(?:\\s*" + NUM + "\\s*(lbs?))?",
            )
            val match = pattern.find(work) ?: continue
            val number = clean(match.groupValues[1]) ?: continue
            val unit = match.groupValues[2]
            val extraLb = clean(match.groupValues[3])
            convert(m, number, unit, extraLb, match.groupValues[4].isNotEmpty())?.let { values[m.id] = it }
            work = work.replaceRange(match.range, " ".repeat(match.value.length))
        }
        return ParsedSheet(findDateTime(text.lowercase()), values)
    }

    /** "7l" → 71, "4O.5" → 40.5, "71," → 71. */
    private fun clean(raw: String): Double? {
        if (raw.isBlank()) return null
        val fixed = raw.replace('o', '0').replace('O', '0').replace('l', '1').replace('I', '1').replace('i', '1')
            .replace(',', '.').trimEnd('.')
        return fixed.toDoubleOrNull()
    }

    private fun convert(m: BodyMeasure, v: Double, unit: String, extraLb: Double?, hasExtraLb: Boolean): Double? = when (m.kind) {
        MeasureKind.PERCENT -> v.takeIf { it in 0.0..100.0 }
        MeasureKind.NUMBER -> v
        MeasureKind.BODY_WEIGHT, MeasureKind.MASS -> when {
            unit == "st" -> Units.stonePoundsToKg(v.toInt(), if (hasExtraLb) extraLb ?: 0.0 else 0.0)
            unit.startsWith("lb") -> Units.lbToKg(v)
            unit.startsWith("kg") -> v
            m.kind == MeasureKind.BODY_WEIGHT && v > 250 -> Units.lbToKg(v) // no unit and too heavy for kg
            else -> v
        }.takeIf { it > 0 }
    }

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val wordDate = Regex("(\\d{1,2})\\s*(?:st|nd|rd|th)?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?,?\\s+(\\d{4})")
    private val numericDate = Regex("(?<!\\d)(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4}|\\d{2})(?!\\d)")
    private val time = Regex("(?<!\\d)(\\d{1,2})[:.](\\d{2})\\s*(am|pm|a\\.m\\.|p\\.m\\.)?")

    /** UK order for numeric dates (day/month/year). */
    fun findDateTime(input: String): LocalDateTime? {
        val text = input.lowercase()
        val date: LocalDate
        val after: Int
        val w = wordDate.find(text)
        val n = numericDate.find(text)
        when {
            w != null -> {
                date = runCatching {
                    LocalDate.of(w.groupValues[3].toInt(), months.indexOf(w.groupValues[2].take(3)) + 1, w.groupValues[1].toInt())
                }.getOrNull() ?: return null
                after = w.range.last + 1
            }
            n != null -> {
                val y = n.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
                date = runCatching { LocalDate.of(y, n.groupValues[2].toInt(), n.groupValues[1].toInt()) }.getOrNull() ?: return null
                after = n.range.last + 1
            }
            else -> return null
        }
        val t = time.find(text, after)
        val clock = t?.let {
            var h = it.groupValues[1].toInt()
            val min = it.groupValues[2].toInt()
            val ampm = it.groupValues[3]
            if (ampm.startsWith("p") && h < 12) h += 12
            if (ampm.startsWith("a") && h == 12) h = 0
            if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
        } ?: LocalTime.NOON
        return date.atTime(clock)
    }
}
