package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.WorkoutExercise
import com.stoicstrides.exercitium.data.db.WorkoutExerciseRow
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.domain.FocusLogic
import com.stoicstrides.exercitium.domain.FocusStep
import com.stoicstrides.exercitium.domain.WorkoutLogic
import com.stoicstrides.exercitium.timers.Countdown
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.Stopwatch
import com.stoicstrides.exercitium.timers.TimerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusLogicTest {

    private fun row(id: Long, pos: Int, status: ExerciseStatus = ExerciseStatus.ACTIVE) = WorkoutExerciseRow(
        entry = WorkoutExercise(id = id, workoutId = 1, exerciseId = id * 10, position = pos, status = status),
        exerciseName = "E$id",
        exerciseType = ExerciseType.WEIGHT_REPS,
        exerciseNotes = null,
    )

    private fun set(id: Long, we: Long, pos: Int, done: Boolean = false) =
        WorkoutSet(id = id, workoutExerciseId = we, position = pos, weightKg = 60.0, reps = 8, completedAt = if (done) 1L else null)

    private val rows = listOf(row(1, 0), row(2, 1))
    private val fresh = listOf(set(11, 1, 0), set(12, 1, 1), set(21, 2, 0))
    private val none = TimerState()

    @Test
    fun startsByAskingWhichExerciseFirst() {
        assertEquals(FocusStep.PickExercise(firstPick = true), FocusLogic.step(rows, fresh, none, null, null))
    }

    @Test
    fun choosingAnExerciseShowsItsFirstSet() {
        val step = FocusLogic.step(rows, fresh, none, 2, null) as FocusStep.Ready
        assertEquals(21L, step.info.set.id)
        assertEquals(1, step.info.number)
        assertEquals(1, step.info.of)
    }

    @Test
    fun runningStopwatchThenAskThenRestThenNextSet() {
        val running = TimerState(stopwatch = Stopwatch(setId = 11, startedAt = 5))
        assertTrue(FocusLogic.step(rows, fresh, running, 1, null) is FocusStep.Running)

        val ask = FocusLogic.step(rows, fresh, none, 1, 11) as FocusStep.Ask
        assertEquals(11L, ask.info.set.id)

        val afterSave = listOf(set(11, 1, 0, done = true), set(12, 1, 1), set(21, 2, 0))
        val resting = TimerState(countdown = Countdown(kind = CountdownKind.REST, totalMs = 90_000, endAt = 100_000))
        val rest = FocusLogic.step(rows, afterSave, resting, 1, null) as FocusStep.Rest
        assertEquals(12L, rest.next.set.id)
        assertEquals(2, rest.next.number)

        // Rest over: the next set appears by itself.
        val ready = FocusLogic.step(rows, afterSave, none, 1, null) as FocusStep.Ready
        assertEquals(12L, ready.info.set.id)
    }

    @Test
    fun afterTheLastSetItAsksWhatsNext() {
        val done = listOf(set(11, 1, 0, true), set(12, 1, 1, true), set(21, 2, 0))
        assertEquals(FocusStep.PickExercise(firstPick = false), FocusLogic.step(rows, done, none, 1, null))
    }

    @Test
    fun reopeningMidExerciseCarriesOn() {
        val half = listOf(set(11, 1, 0, true), set(12, 1, 1), set(21, 2, 0))
        val step = FocusLogic.step(rows, half, none, null, null) as FocusStep.Ready
        assertEquals(12L, step.info.set.id)
    }

    @Test
    fun chooseAgainOverridesCarryingOn() {
        val half = listOf(set(11, 1, 0, true), set(12, 1, 1), set(21, 2, 0))
        assertTrue(FocusLogic.step(rows, half, none, FocusLogic.PICK, null) is FocusStep.PickExercise)
    }

    @Test
    fun skippedExerciseIsNotCarriedOn() {
        val skippedRows = listOf(row(1, 0, ExerciseStatus.SKIPPED), row(2, 1))
        val half = listOf(set(11, 1, 0, true), set(12, 1, 1), set(21, 2, 0))
        assertTrue(FocusLogic.step(skippedRows, half, none, 1, null) is FocusStep.PickExercise)
    }

    @Test
    fun pace() {
        val s = WorkoutSet(reps = 8, durationSec = 20)
        assertEquals(2.5, WorkoutLogic.secondsPerRep(s)!!, 1e-9)
        assertTrue(WorkoutLogic.tooFast(s, 3.0))
        assertFalse(WorkoutLogic.tooFast(s, 2.0))
        assertFalse(WorkoutLogic.tooFast(s, null))
        assertFalse(WorkoutLogic.tooFast(WorkoutSet(reps = 8), 3.0))
    }
}
