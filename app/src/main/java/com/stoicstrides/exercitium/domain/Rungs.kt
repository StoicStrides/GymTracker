package com.stoicstrides.exercitium.domain

import com.stoicstrides.exercitium.data.db.ExerciseSetRow
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units
import kotlin.math.abs

/** The weights a stack or dial can stop at, in kg, lightest first. [own] are the ones that were typed in. */
data class Rungs(val all: List<Double>, val own: Set<Double> = emptySet()) {
    /** The rung a weight sits on (or the nearest one). */
    fun indexOf(kg: Double): Int = all.indices.minByOrNull { abs(all[it] - kg) } ?: 0
    fun isOwn(index: Int): Boolean = all.getOrNull(index) in own
}

/**
 * Works out the weights to offer for an exercise. Typed weights aren't stored anywhere special: a
 * weight that isn't one of the machine's plates shows up because a set was logged with it (or
 * [also] holds one just typed), and is forgotten again if it never gets used. One that was taken off
 * stays off until it's lifted again: `removedAt` says when, if it was.
 */
object RungLogic {
    private const val EPS = 0.005
    private const val MAX_OWN = 4

    private fun List<Double>.has(kg: Double) = any { abs(it - kg) < EPS }

    /** A machine's plates, plus this exercise's own recent weights in between. */
    fun stack(ladderKg: List<Double>, history: List<ExerciseSetRow>, also: Collection<Double>, removedAt: (Double) -> Long? = { null }): Rungs =
        withOwn(ladderKg.filter { it > 0 }.distinct().sorted(), history, also, removedAt)

    /** Every kilogram (or 2.5 lb), plus this exercise's own recent weights in between. */
    fun dial(unit: GymWeightUnit, history: List<ExerciseSetRow>, also: Collection<Double>, removedAt: (Double) -> Long? = { null }): Rungs {
        val step = if (unit == GymWeightUnit.KILOGRAMS) 1.0 else 2.5
        // Follows heavier weights up, but not a slip of the finger: past the limit it's one stop of its own.
        val top = maxOf(if (unit == GymWeightUnit.KILOGRAMS) 200.0 else 450.0, Units.gymValue(also.maxOrNull() ?: 0.0, unit) + step * 20)
            .coerceAtMost(if (unit == GymWeightUnit.KILOGRAMS) 1_000.0 else 2_000.0)
        val base = (0..(top / step).toInt()).map { Units.gymValueToKg(it * step, unit) }
        return withOwn(base, history, also, removedAt)
    }

    private fun withOwn(base: List<Double>, history: List<ExerciseSetRow>, also: Collection<Double>, removedAt: (Double) -> Long?): Rungs {
        val own = mutableListOf<Double>()
        // These still take up a place, so taking one off never brings an older one back.
        val gone = mutableListOf<Double>()
        also.forEach { if (it > 0 && !base.has(it) && !own.has(it)) own += it }
        history.asReversed().forEach { row ->
            val kg = row.set.weightKg ?: return@forEach
            if (own.size + gone.size >= MAX_OWN || kg <= 0 || base.has(kg) || own.has(kg) || gone.has(kg)) return@forEach
            val removed = removedAt(kg)
            if (removed != null && (row.set.completedAt ?: 0L) <= removed) gone += kg else own += kg
        }
        return Rungs((base + own).sorted(), own.toSet())
    }

    /** What + and − move through. Plain buttons keep the steps from Settings. */
    fun forPicker(
        picker: WeightPicker,
        ladderKg: List<Double>,
        unit: GymWeightUnit,
        history: List<ExerciseSetRow>,
        also: Collection<Double>,
        removedAt: (Double) -> Long? = { null },
    ): Rungs = when (picker) {
        WeightPicker.STACK -> if (ladderKg.any { it > 0 }) stack(ladderKg, history, also, removedAt) else dial(unit, history, also, removedAt)
        WeightPicker.DIAL -> dial(unit, history, also, removedAt)
        WeightPicker.BUTTONS -> Rungs(ladderKg.filter { it > 0 }.distinct().sorted())
    }
}

/** The plates that fall for a personal best: up to [MAX] already beaten, then the new one. */
data class PlateDrop(val beaten: List<String>, val best: String) {
    companion object {
        const val MAX = 7

        fun of(
            type: ExerciseType,
            set: WorkoutSet,
            lowerIsBetter: Boolean,
            ladderKg: List<Double>,
            gym: GymWeightUnit,
            distance: DistanceUnit,
        ): PlateDrop {
            val best = WorkoutLogic.summary(type, set.copy(durationSec = if (type == ExerciseType.WEIGHT_REPS || type == ExerciseType.REPS) null else set.durationSec), gym, distance)
            val beaten: List<String> = when (type) {
                ExerciseType.WEIGHT_REPS -> {
                    val kg = set.weightKg ?: 0.0
                    val step = Units.gymValueToKg(if (gym == GymWeightUnit.KILOGRAMS) 2.5 else 5.0, gym)
                    val ladder = ladderKg.filter { it > 0 }.distinct().sorted()
                    if (lowerIsBetter) {
                        val above = ladder.filter { it > kg + 0.005 }.take(MAX)
                        (above.ifEmpty { (1..MAX).map { kg + step * it } }).asReversed()
                    } else {
                        val below = ladder.filter { it < kg - 0.005 }.takeLast(MAX)
                        // Heavier than the whole stack: carry on in plain steps.
                        val from = below.lastOrNull() ?: 0.0
                        val gap = if (ladder.isNotEmpty() && kg <= ladder.last() + 0.005) emptyList()
                        else generateSequence(kg - step) { it - step }.takeWhile { it > from + 0.005 && it > 0 }.take(MAX).toList().asReversed()
                        (below + gap).takeLast(MAX)
                    }.map { Units.formatGymNumber(it, gym) }
                }
                ExerciseType.REPS -> (set.reps ?: 0).let { r -> (maxOf(1, r - MAX) until r).map { "$it" } }
                ExerciseType.TIME -> (set.durationSec ?: 0).let { s -> (MAX downTo 1).map { s - it * 5 }.filter { it > 0 }.map(Units::formatDuration) }
                ExerciseType.DISTANCE_TIME -> {
                    val d = Units.distanceValue(set.distanceM ?: 0.0, distance)
                    (MAX downTo 1).map { d - it * 0.5 }.filter { it > 0 }.map { Units.formatDistanceNumber(Units.distanceValueToMetres(it, distance), distance) }
                }
            }
            return PlateDrop(beaten, best)
        }
    }
}
