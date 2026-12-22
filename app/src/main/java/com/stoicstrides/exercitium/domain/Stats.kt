package com.stoicstrides.exercitium.domain

import com.stoicstrides.exercitium.data.db.ExerciseSetRow
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToLong

/** How a value is shown. Values are always stored canonically: kg, seconds, metres, seconds per km. */
enum class ValueKind { WEIGHT, COUNT, DURATION, DISTANCE, RUN_PACE, SECONDS }

/** Something an exercise can be graphed by (and given a goal for). */
enum class Metric(val label: String, val kind: ValueKind) {
    HEAVIEST("Heaviest", ValueKind.WEIGHT),
    VOLUME("Volume", ValueKind.WEIGHT),
    MOST_REPS("Most reps", ValueKind.COUNT),
    TOTAL_REPS("Total reps", ValueKind.COUNT),
    REP_PACE("Seconds per rep", ValueKind.SECONDS),
    LONGEST_TIME("Longest time", ValueKind.DURATION),
    LONGEST_DISTANCE("Distance", ValueKind.DISTANCE),
    RUN_PACE("Pace", ValueKind.RUN_PACE),
}

fun metricsFor(type: ExerciseType): List<Metric> = when (type) {
    ExerciseType.WEIGHT_REPS -> listOf(Metric.HEAVIEST, Metric.VOLUME, Metric.MOST_REPS, Metric.REP_PACE)
    ExerciseType.REPS -> listOf(Metric.MOST_REPS, Metric.TOTAL_REPS, Metric.REP_PACE)
    ExerciseType.TIME -> listOf(Metric.LONGEST_TIME)
    ExerciseType.DISTANCE_TIME -> listOf(Metric.RUN_PACE, Metric.LONGEST_DISTANCE)
}

data class ChartPoint(val epochDay: Long, val value: Double)

enum class PbKind { HEAVIEST, LIGHTEST, MOST_REPS, LONGEST_TIME, LONGEST_DISTANCE, FASTEST_PACE, FASTEST_AT_DISTANCE }

/** A record, with the set that holds it. [distanceM] is set for "fastest at a distance". */
data class PersonalBest(
    val kind: PbKind,
    val value: Double,
    val epochDay: Long,
    val set: WorkoutSet,
    val distanceM: Double? = null,
)

object Stats {

    /** The best point on a graph: the highest, or the lowest for paces and assisted weights. The first time it was reached. */
    fun bestIndex(points: List<ChartPoint>, metric: Metric, lowerIsBetter: Boolean): Int? {
        // Seconds per rep has no best: slower is often the point.
        if (points.size < 2 || metric == Metric.REP_PACE) return null
        val low = metric == Metric.RUN_PACE || (lowerIsBetter && metric == Metric.HEAVIEST)
        return if (low) points.indices.minByOrNull { points[it].value } else points.indices.maxByOrNull { points[it].value }
    }

    /** Seconds per kilometre for a cardio set, or null if it can't be worked out. */
    fun runPace(set: WorkoutSet): Double? {
        val d = set.distanceM ?: return null
        val t = set.durationSec ?: return null
        return if (d > 0 && t > 0) t / (d / 1000.0) else null
    }

    /** One point per workout, in date order. Workouts without the value are left out. */
    /** One point per workout. With [inverted] (assisted exercises), "heaviest" becomes the lightest. */
    fun series(rows: List<ExerciseSetRow>, metric: Metric, inverted: Boolean = false): List<ChartPoint> =
        rows.groupBy { it.workoutId }.mapNotNull { (_, group) ->
            val sets = group.map { it.set }
            value(sets, metric, inverted)?.let { ChartPoint(group.first().epochDay, it) }
        }.sortedBy { it.epochDay }

    fun metricLabel(metric: Metric, inverted: Boolean): String =
        if (inverted && metric == Metric.HEAVIEST) "Lightest" else metric.label

    private fun value(sets: List<WorkoutSet>, metric: Metric, inverted: Boolean): Double? = when (metric) {
        Metric.HEAVIEST -> sets.mapNotNull { it.weightKg }.filter { it > 0 }.let { if (inverted) it.minOrNull() else it.maxOrNull() }
        Metric.VOLUME -> sets.filter { it.weightKg != null && it.reps != null }
            .takeIf { it.isNotEmpty() }?.sumOf { it.weightKg!! * it.reps!! }
        Metric.MOST_REPS -> sets.mapNotNull { it.reps }.maxOrNull()?.toDouble()
        Metric.TOTAL_REPS -> sets.mapNotNull { it.reps }.takeIf { it.isNotEmpty() }?.sum()?.toDouble()
        Metric.REP_PACE -> {
            val timed = sets.filter { (it.durationSec ?: 0) > 0 && (it.reps ?: 0) > 0 }
            if (timed.isEmpty()) null else timed.sumOf { it.durationSec!! }.toDouble() / timed.sumOf { it.reps!! }
        }
        Metric.LONGEST_TIME -> sets.mapNotNull { it.durationSec }.maxOrNull()?.toDouble()
        Metric.LONGEST_DISTANCE -> sets.mapNotNull { it.distanceM }.maxOrNull()
        Metric.RUN_PACE -> sets.mapNotNull { runPace(it) }.minOrNull()
    }

    /** Personal bests, worked out fresh from ticked sets so an edit or undo always corrects them. */
    fun personalBests(type: ExerciseType, rows: List<ExerciseSetRow>, inverted: Boolean = false): List<PersonalBest> {
        if (rows.isEmpty()) return emptyList()
        val out = mutableListOf<PersonalBest>()
        fun best(kind: PbKind, select: (WorkoutSet) -> Double?, tieBreak: (WorkoutSet) -> Double = { 0.0 }, lowerIsBetter: Boolean = false) {
            val candidates = rows.mapNotNull { r -> select(r.set)?.takeIf { it > 0 }?.let { r to it } }
            if (candidates.isEmpty()) return
            val comparator = compareBy<Pair<ExerciseSetRow, Double>>({ if (lowerIsBetter) -it.second else it.second }, { tieBreak(it.first.set) })
                .thenByDescending { it.first.epochDay } // earliest wins a full tie: it was set first
            val (row, v) = candidates.maxWith(comparator)
            out += PersonalBest(kind, v, row.epochDay, row.set)
        }
        when (type) {
            ExerciseType.WEIGHT_REPS -> {
                if (inverted) {
                    best(PbKind.LIGHTEST, { it.weightKg }, { (it.reps ?: 0).toDouble() }, lowerIsBetter = true)
                } else {
                    best(PbKind.HEAVIEST, { it.weightKg }, { (it.reps ?: 0).toDouble() })
                }
                best(PbKind.MOST_REPS, { it.reps?.toDouble() }, { it.weightKg ?: 0.0 })
            }
            ExerciseType.REPS -> best(PbKind.MOST_REPS, { it.reps?.toDouble() })
            ExerciseType.TIME -> best(PbKind.LONGEST_TIME, { it.durationSec?.toDouble() })
            ExerciseType.DISTANCE_TIME -> {
                best(PbKind.LONGEST_DISTANCE, { it.distanceM })
                best(PbKind.FASTEST_PACE, { runPace(it) }, lowerIsBetter = true)
                // Fastest time at the distances done most often (rounded to 10 m), up to three.
                rows.filter { (it.set.distanceM ?: 0.0) > 0 && (it.set.durationSec ?: 0) > 0 }
                    .groupBy { ((it.set.distanceM!! / 10.0).roundToLong() * 10).toDouble() }
                    .entries.sortedByDescending { it.value.size }.take(3)
                    .sortedBy { it.key }
                    .forEach { (distance, group) ->
                        val fastest = group.minWith(compareBy<ExerciseSetRow> { it.set.durationSec!! }.thenBy { it.epochDay })
                        out += PersonalBest(PbKind.FASTEST_AT_DISTANCE, fastest.set.durationSec!!.toDouble(), fastest.epochDay, fastest.set, distance)
                    }
            }
        }
        return out
    }

    /** The measure a routine's graph uses for each exercise type. */
    fun primaryMetric(type: ExerciseType): Metric = metricsFor(type).first()

    /**
     * Progress as % change from the first session: +10% means 10% better. Pace counts as better
     * when it goes down. Empty if there is no starting value to compare with.
     */
    fun progressPercent(points: List<ChartPoint>, metric: Metric, inverted: Boolean = false): List<ChartPoint> {
        val first = points.firstOrNull()?.value ?: return emptyList()
        if (first == 0.0) return emptyList()
        val lowerIsBetter = metric == Metric.RUN_PACE || (inverted && metric == Metric.HEAVIEST)
        return points.map {
            ChartPoint(it.epochDay, if (lowerIsBetter) (first - it.value) / first * 100 else (it.value - first) / first * 100)
        }
    }

    /**
     * True when [set] beats every earlier ticked set of the exercise in [history]: heavier
     * (lighter for assisted ones), more reps, longer, or a faster pace or further distance.
     * A first-ever set is not a record: there is nothing to beat.
     */
    fun isNewRecord(type: ExerciseType, inverted: Boolean, set: WorkoutSet, history: List<WorkoutSet>): Boolean {
        val others = history.filter { it.id != set.id }
        if (others.isEmpty()) return false
        return when (type) {
            ExerciseType.WEIGHT_REPS -> {
                val w = set.weightKg ?: return false
                val prev = others.mapNotNull { it.weightKg }.filter { it > 0 }
                prev.isNotEmpty() && w > 0 && if (inverted) w < prev.min() else w > prev.max()
            }
            ExerciseType.REPS -> (set.reps ?: 0) > (others.mapNotNull { it.reps }.maxOrNull() ?: Int.MAX_VALUE)
            ExerciseType.TIME -> (set.durationSec ?: 0) > (others.mapNotNull { it.durationSec }.maxOrNull() ?: Int.MAX_VALUE)
            ExerciseType.DISTANCE_TIME -> {
                val pace = runPace(set)
                val bestPace = others.mapNotNull { runPace(it) }.minOrNull()
                val far = (set.distanceM ?: 0.0) > (others.mapNotNull { it.distanceM }.maxOrNull() ?: Double.MAX_VALUE)
                far || (pace != null && bestPace != null && pace < bestPace)
            }
        }
    }

    // ---- Display ----

    fun format(kind: ValueKind, value: Double, gym: GymWeightUnit, distance: DistanceUnit): String = when (kind) {
        ValueKind.WEIGHT -> Units.formatGymWeight(value, gym)
        ValueKind.COUNT -> Units.formatNumber(value, 0)
        ValueKind.DURATION -> Units.formatDuration(value.toInt())
        ValueKind.DISTANCE -> Units.formatDistance(value, distance)
        ValueKind.RUN_PACE -> "${Units.formatDuration(paceInUnit(value, distance).toInt())} /${Units.distanceSymbol(distance)}"
        ValueKind.SECONDS -> "${Units.formatNumber(value, 1)} s"
    }

    /** Seconds per km to seconds per the chosen distance unit. */
    fun paceInUnit(secondsPerKm: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KILOMETRES -> secondsPerKm
        DistanceUnit.MILES -> secondsPerKm * Units.METRES_PER_MILE / 1000.0
    }

    fun paceFromUnit(seconds: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KILOMETRES -> seconds
        DistanceUnit.MILES -> seconds * 1000.0 / Units.METRES_PER_MILE
    }

    fun pbLabel(pb: PersonalBest, distance: DistanceUnit): String = when (pb.kind) {
        PbKind.HEAVIEST -> "Heaviest"
        PbKind.LIGHTEST -> "Least weight"
        PbKind.MOST_REPS -> "Most reps"
        PbKind.LONGEST_TIME -> "Longest"
        PbKind.LONGEST_DISTANCE -> "Furthest"
        PbKind.FASTEST_PACE -> "Fastest pace"
        PbKind.FASTEST_AT_DISTANCE -> "Fastest ${Units.formatDistance(pb.distanceM ?: 0.0, distance)}"
    }

    fun pbKind(kind: PbKind): ValueKind = when (kind) {
        PbKind.HEAVIEST, PbKind.LIGHTEST -> ValueKind.WEIGHT
        PbKind.MOST_REPS -> ValueKind.COUNT
        PbKind.LONGEST_TIME, PbKind.FASTEST_AT_DISTANCE -> ValueKind.DURATION
        PbKind.LONGEST_DISTANCE -> ValueKind.DISTANCE
        PbKind.FASTEST_PACE -> ValueKind.RUN_PACE
    }

    // ---- Calendar ----

    /** Monday to Sunday containing [day]. */
    fun weekOf(day: LocalDate): Pair<LocalDate, LocalDate> {
        val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return monday to monday.plusDays(6)
    }
}
