package com.stoicstrides.exercitium.domain

import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.WorkoutExerciseRow
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerState

/** A set in context: which exercise, and its number out of that exercise's sets. */
data class SetInfo(val row: WorkoutExerciseRow, val set: WorkoutSet, val number: Int, val of: Int)

/** The single thing the focused workout screen shows. */
sealed interface FocusStep {
    /** "What are we working out first?" or "What's next?". */
    data class PickExercise(val firstPick: Boolean) : FocusStep

    /** Weight (or target) box and the big Start timer. */
    data class Ready(val info: SetInfo) : FocusStep

    /** The set's timer is running (count-up stopwatch, or countdown for timed exercises). */
    data class Running(val info: SetInfo) : FocusStep

    /** Timer stopped: "How many reps?" (or "How far?"). */
    data class Ask(val info: SetInfo) : FocusStep

    /** Rest countdown, with the next set waiting. */
    data class Rest(val next: SetInfo) : FocusStep
}

object FocusLogic {
    /** Current-exercise value meaning "the person asked to choose again". */
    const val PICK = -1L

    /**
     * Works out the step from what is stored, so the screen always comes back to the right
     * place after leaving the workout or the app being closed.
     */
    fun step(
        exercises: List<WorkoutExerciseRow>,
        sets: List<WorkoutSet>,
        timers: TimerState,
        currentExerciseId: Long?,
        askingSetId: Long?,
    ): FocusStep {
        val byExercise = sets.groupBy { it.workoutExerciseId }.mapValues { (_, v) -> v.sortedBy { it.position } }
        val rows = exercises.associateBy { it.entry.id }

        fun info(set: WorkoutSet): SetInfo? {
            val row = rows[set.workoutExerciseId] ?: return null
            val own = byExercise[row.entry.id].orEmpty()
            return SetInfo(row, set, own.indexOfFirst { it.id == set.id } + 1, own.size)
        }
        fun undone(id: Long?): WorkoutSet? = sets.firstOrNull { it.id == id && !it.isDone }

        undone(askingSetId)?.let { s -> info(s)?.let { return FocusStep.Ask(it) } }
        undone(timers.stopwatch?.setId)?.let { s -> info(s)?.let { return FocusStep.Running(it) } }
        timers.countdown?.takeIf { it.kind == CountdownKind.SET }?.let { cd ->
            undone(cd.setId)?.let { s -> info(s)?.let { return FocusStep.Running(it) } }
        }

        val active = exercises.filter { it.entry.status == ExerciseStatus.ACTIVE }.sortedBy { it.entry.position }
        val current = if (currentExerciseId == PICK) null else active.firstOrNull { it.entry.id == currentExerciseId }
            ?: active.firstOrNull { row ->
                val own = byExercise[row.entry.id].orEmpty()
                own.any { it.isDone } && own.any { !it.isDone }
            }
        val next = current?.let { row -> byExercise[row.entry.id].orEmpty().firstOrNull { !it.isDone } }
            ?.let { info(it) }
            ?: return FocusStep.PickExercise(firstPick = sets.none { it.isDone })

        return if (timers.countdown?.kind == CountdownKind.REST) FocusStep.Rest(next) else FocusStep.Ready(next)
    }
}
