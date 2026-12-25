package com.stoicstrides.exercitium.domain

import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WorkoutExercise
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.Units

/** Which value a stepper or number pad is changing. */
enum class SetField { WEIGHT, REPS, DURATION, DISTANCE }

fun ExerciseType.fields(): List<SetField> = when (this) {
    ExerciseType.WEIGHT_REPS -> listOf(SetField.WEIGHT, SetField.REPS)
    ExerciseType.REPS -> listOf(SetField.REPS)
    ExerciseType.TIME -> listOf(SetField.DURATION)
    ExerciseType.DISTANCE_TIME -> listOf(SetField.DISTANCE, SetField.DURATION)
}

fun ExerciseType.label(): String = when (this) {
    ExerciseType.WEIGHT_REPS -> "Weight and reps"
    ExerciseType.REPS -> "Reps only"
    ExerciseType.TIME -> "Time"
    ExerciseType.DISTANCE_TIME -> "Distance and time"
}

object WorkoutLogic {

    fun isRecord(exercise: com.stoicstrides.exercitium.data.db.Exercise, set: WorkoutSet, history: List<WorkoutSet>): Boolean =
        Stats.isNewRecord(exercise.type, exercise.lowerIsBetter, set, history)

    /** Starting values when an exercise has no history yet. */
    fun defaultSet(type: ExerciseType, defaultWeightKg: Double): WorkoutSet = when (type) {
        ExerciseType.WEIGHT_REPS -> WorkoutSet(weightKg = defaultWeightKg, reps = 8)
        ExerciseType.REPS -> WorkoutSet(reps = 10)
        ExerciseType.TIME -> WorkoutSet(durationSec = 30)
        ExerciseType.DISTANCE_TIME -> WorkoutSet(distanceM = 1000.0, durationSec = 360)
    }

    /** Copies only the values (not ids or tick state) from [source]. */
    fun valuesFrom(source: WorkoutSet, type: ExerciseType, defaultWeightKg: Double): WorkoutSet {
        val d = defaultSet(type, defaultWeightKg)
        return when (type) {
            ExerciseType.WEIGHT_REPS -> WorkoutSet(weightKg = source.weightKg ?: d.weightKg, reps = source.reps ?: d.reps)
            ExerciseType.REPS -> WorkoutSet(reps = source.reps ?: d.reps)
            // Nought seconds can't be started, so it's never carried on.
            ExerciseType.TIME -> WorkoutSet(durationSec = source.durationSec?.takeIf { it > 0 } ?: d.durationSec)
            ExerciseType.DISTANCE_TIME -> WorkoutSet(
                distanceM = source.distanceM ?: d.distanceM,
                durationSec = source.durationSec ?: d.durationSec,
            )
        }
    }

    /**
     * The sets to create for an exercise: [count] sets (or as many as last time when [count] is 0),
     * each pre-filled from the matching set last time.
     */
    fun prefill(
        type: ExerciseType,
        lastTime: List<WorkoutSet>,
        count: Int,
        defaultWeightKg: Double,
    ): List<WorkoutSet> {
        val n = when {
            count > 0 -> count
            lastTime.isNotEmpty() -> lastTime.size
            else -> 3
        }
        return (0 until n).map { i ->
            val source = lastTime.getOrNull(i) ?: lastTime.lastOrNull()
            val values = if (source != null) valuesFrom(source, type, defaultWeightKg) else defaultSet(type, defaultWeightKg)
            values.copy(position = i)
        }
    }

    /**
     * The next set still to do after [afterSetId], in workout order, wrapping round to the start.
     * Skipped exercises are passed over. Returns null when everything is ticked.
     */
    fun nextSetToDo(exercises: List<WorkoutExercise>, sets: List<WorkoutSet>, afterSetId: Long?): Long? {
        val ordered = orderedActiveSets(exercises, sets)
        if (ordered.isEmpty()) return null
        val start = ordered.indexOfFirst { it.id == afterSetId }
        for (offset in 1..ordered.size) {
            val idx = if (start < 0) offset - 1 else (start + offset) % ordered.size
            val candidate = ordered[idx]
            if (!candidate.isDone) return candidate.id
        }
        return null
    }

    fun orderedActiveSets(exercises: List<WorkoutExercise>, sets: List<WorkoutSet>): List<WorkoutSet> {
        val byExercise = sets.groupBy { it.workoutExerciseId }
        return exercises
            .filter { it.status == ExerciseStatus.ACTIVE }
            .sortedBy { it.position }
            .flatMap { e -> byExercise[e.id].orEmpty().sortedBy { it.position } }
    }

    /** An exercise counts as done when it has sets and all are ticked. */
    fun exercisesDone(exercises: List<WorkoutExercise>, sets: List<WorkoutSet>): Pair<Int, Int> {
        val active = exercises.filter { it.status == ExerciseStatus.ACTIVE }
        val byExercise = sets.groupBy { it.workoutExerciseId }
        val done = active.count { e -> byExercise[e.id].orEmpty().let { it.isNotEmpty() && it.all(WorkoutSet::isDone) } }
        return done to active.size
    }

    /** Total weight moved by the ticked sets, leaving out [assisted] exercises (whose weight is help, not load). */
    fun volumeKg(sets: List<WorkoutSet>, assisted: Set<Long> = emptySet()): Double =
        sets.filter { it.isDone && it.workoutExerciseId !in assisted }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }

    /** Seconds per rep, when the set was timed. */
    fun secondsPerRep(set: WorkoutSet): Double? {
        val d = set.durationSec ?: return null
        val r = set.reps ?: return null
        return if (d > 0 && r > 0) d.toDouble() / r else null
    }

    /** True when the set was faster than the exercise's target pace. */
    fun tooFast(set: WorkoutSet, targetSecPerRep: Double?): Boolean {
        val pace = secondsPerRep(set) ?: return false
        return targetSecPerRep != null && targetSecPerRep > 0 && pace < targetSecPerRep
    }

    private fun timed(set: WorkoutSet): String =
        set.durationSec?.takeIf { it > 0 }?.let { " · ${Units.formatDuration(it)}" } ?: ""

    /**
     * "60 kg × 8 · 0:42", "12 reps", "1:30", "5 km in 28:30". A set logged before the exercise's
     * type was changed is described by whatever it recorded.
     */
    fun summary(type: ExerciseType, set: WorkoutSet, gym: GymWeightUnit, distance: DistanceUnit): String {
        val missing = when (type) {
            ExerciseType.WEIGHT_REPS -> set.reps == null
            ExerciseType.REPS -> set.reps == null
            ExerciseType.TIME -> set.durationSec == null
            ExerciseType.DISTANCE_TIME -> set.distanceM == null
        }
        return if (missing) describe(set, gym, distance) else typedSummary(type, set, gym, distance)
    }

    private fun describe(set: WorkoutSet, gym: GymWeightUnit, distance: DistanceUnit): String = listOfNotNull(
        set.weightKg?.let { Units.formatGymWeight(it, gym) },
        set.reps?.let { "$it reps" },
        set.distanceM?.let { Units.formatDistance(it, distance) },
        set.durationSec?.let { Units.formatDuration(it) },
    ).joinToString(" \u00b7 ").ifBlank { "\u2014" }

    private fun typedSummary(type: ExerciseType, set: WorkoutSet, gym: GymWeightUnit, distance: DistanceUnit): String = when (type) {
        ExerciseType.WEIGHT_REPS -> "${Units.formatGymWeight(set.weightKg ?: 0.0, gym)} × ${set.reps ?: 0}${timed(set)}"
        ExerciseType.REPS -> "${set.reps ?: 0} reps${timed(set)}"
        ExerciseType.TIME -> Units.formatDuration(set.durationSec ?: 0)
        ExerciseType.DISTANCE_TIME ->
            "${Units.formatDistanceNumber(set.distanceM ?: 0.0, distance)} ${Units.distanceSymbol(distance)} in " +
                Units.formatDuration(set.durationSec ?: 0)
    }

    /** Applies [steps] stepper presses to one field, in the display unit. */
    fun step(
        set: WorkoutSet,
        field: SetField,
        steps: Int,
        gym: GymWeightUnit,
        distance: DistanceUnit,
        durationStep: Int,
        weightLadderKg: List<Double> = emptyList(),
    ): WorkoutSet =
        when (field) {
            SetField.WEIGHT -> set.copy(weightKg = Units.stepGymWeightLadder(set.weightKg ?: 0.0, gym, weightLadderKg, steps))
            SetField.REPS -> set.copy(reps = ((set.reps ?: 0) + steps).coerceIn(0, 9999))
            SetField.DURATION -> set.copy(durationSec = ((set.durationSec ?: 0) + steps * durationStep).coerceIn(0, 24 * 3600))
            SetField.DISTANCE -> set.copy(distanceM = Units.stepDistance(set.distanceM ?: 0.0, distance, steps))
        }

    fun durationStep(type: ExerciseType): Int = if (type == ExerciseType.DISTANCE_TIME) 15 else 5
}
