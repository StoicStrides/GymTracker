package com.stoicstrides.exercitium.data

import androidx.room.withTransaction
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.Goal
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.db.Routine
import com.stoicstrides.exercitium.data.db.RoutineExercise
import com.stoicstrides.exercitium.data.db.Workout
import com.stoicstrides.exercitium.data.db.WorkoutExercise
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.domain.WorkoutLogic
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * All writes that touch more than one row run in a transaction, so a crash or a killed app
 * never leaves half a change behind.
 */
class GymRepository(
    private val db: GymDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = LocalDate::now,
) {
    val dao = db.dao()

    /** Serialises read-modify-write edits so fast stepper repeats never lose a press. */
    private val editLock = Mutex()

    // ---- Exercises ----

    suspend fun createExercise(exercise: Exercise): Long =
        dao.insertExercise(exercise.copy(id = 0, name = exercise.name.trim(), createdAt = clock()))

    /**
     * Saves changes. If the type changed, unticked sets in a workout in progress switch to the
     * new type's values; ticked and past sets keep exactly what they recorded.
     */
    suspend fun updateExercise(exercise: Exercise) = db.withTransaction {
        val before = dao.exercise(exercise.id)
        dao.updateExercise(exercise.copy(name = exercise.name.trim()))
        if (before != null && before.type != exercise.type) {
            dao.openSetsFor(exercise.id).forEach { s ->
                val values = WorkoutLogic.valuesFrom(s, exercise.type, 20.0)
                dao.updateSet(values.copy(id = s.id, workoutExerciseId = s.workoutExerciseId, position = s.position))
            }
        }
    }

    /** The weight chooser for one exercise, or null to follow Settings. */
    suspend fun setWeightPicker(exerciseId: Long, picker: com.stoicstrides.exercitium.data.db.WeightPicker?) {
        val e = dao.exercise(exerciseId) ?: return
        dao.updateExercise(e.copy(weightPicker = picker))
    }

    suspend fun isExerciseUsed(exerciseId: Long): Boolean = dao.workoutUsage(exerciseId) > 0

    /** Exercises with history are archived (hidden), so past workouts keep their names. */
    suspend fun removeExercise(exerciseId: Long) = db.withTransaction {
        val e = dao.exercise(exerciseId) ?: return@withTransaction
        if (dao.workoutUsage(exerciseId) > 0) {
            dao.updateExercise(e.copy(archived = true))
            dao.takeOutOfRoutines(exerciseId)
        } else {
            dao.deleteExerciseGoals(exerciseId)
            dao.deleteExercise(e)
        }
    }

    // ---- Routines ----

    suspend fun createRoutine(name: String): Long =
        dao.insertRoutine(Routine(name = name, position = dao.nextRoutinePosition(), createdAt = clock()))

    suspend fun renameRoutine(id: Long, name: String) {
        val r = dao.routine(id) ?: return
        dao.updateRoutine(r.copy(name = name))
    }

    /** Hidden rather than deleted. Past workouts keep their own snapshot either way. */
    suspend fun archiveRoutine(id: Long) {
        val r = dao.routine(id) ?: return
        dao.updateRoutine(r.copy(archived = true))
    }

    suspend fun addToRoutine(routineId: Long, exerciseId: Long) {
        dao.insertRoutineExercise(
            RoutineExercise(routineId = routineId, exerciseId = exerciseId, position = dao.nextRoutineItemPosition(routineId)),
        )
    }

    suspend fun setTargetSets(entry: RoutineExercise, sets: Int) {
        dao.updateRoutineExercise(entry.copy(targetSets = sets.coerceIn(1, 20)))
    }

    suspend fun removeFromRoutine(entry: RoutineExercise) = db.withTransaction {
        dao.deleteRoutineExercise(entry)
        renumberRoutine(entry.routineId)
    }

    /** Moves an entry up (-1) or down (+1). */
    suspend fun moveInRoutine(routineId: Long, entryId: Long, direction: Int) = db.withTransaction {
        val items = dao.routineItems(routineId).map { it.entry }.toMutableList()
        val i = items.indexOfFirst { it.id == entryId }
        val j = i + direction
        if (i < 0 || j !in items.indices) return@withTransaction
        val moved = items.removeAt(i)
        items.add(j, moved)
        dao.updateRoutineExercises(items.mapIndexed { idx, e -> e.copy(position = idx) })
    }

    private suspend fun renumberRoutine(routineId: Long) {
        val items = dao.routineItems(routineId).map { it.entry }
        dao.updateRoutineExercises(items.mapIndexed { idx, e -> e.copy(position = idx) })
    }

    // ---- Workouts ----

    /** Starts a workout from a routine (or empty when [routineId] is null). Returns the active one if any. */
    suspend fun startWorkout(routineId: Long?, defaultWeightKg: Double): Long = db.withTransaction {
        dao.activeWorkout()?.let { return@withTransaction it.id }
        val routine = routineId?.let { dao.routine(it) }
        val workoutId = dao.insertWorkout(
            Workout(
                routineId = routine?.id,
                routineName = routine?.name,
                epochDay = today().toEpochDay(),
                startedAt = clock(),
            ),
        )
        if (routine != null) {
            dao.routineItems(routine.id).forEachIndexed { idx, item ->
                val weId = dao.insertWorkoutExercise(
                    WorkoutExercise(workoutId = workoutId, exerciseId = item.entry.exerciseId, position = idx),
                )
                prefillSets(weId, item.entry.exerciseId, item.entry.targetSets, workoutId, defaultWeightKg)
            }
        }
        workoutId
    }

    private suspend fun prefillSets(weId: Long, exerciseId: Long, count: Int, workoutId: Long, defaultWeightKg: Double) {
        val exercise = dao.exercise(exerciseId) ?: return
        val last = dao.lastCompletedSets(exerciseId, workoutId)
        val sets = WorkoutLogic.prefill(exercise.type, last, count, defaultWeightKg)
            .map { it.copy(workoutExerciseId = weId) }
        dao.insertSets(sets)
    }

    suspend fun lastTime(exerciseId: Long, excludeWorkoutId: Long): List<WorkoutSet> =
        dao.lastCompletedSets(exerciseId, excludeWorkoutId)

    suspend fun addExerciseToWorkout(workoutId: Long, exerciseId: Long, defaultWeightKg: Double): Long = db.withTransaction {
        val weId = dao.insertWorkoutExercise(
            WorkoutExercise(workoutId = workoutId, exerciseId = exerciseId, position = dao.nextWorkoutExercisePosition(workoutId)),
        )
        prefillSets(weId, exerciseId, 0, workoutId, defaultWeightKg)
        val workout = dao.workout(workoutId)
        // In a finished workout, added sets count as done straight away.
        if (workout?.endedAt != null) {
            dao.setsFor(weId).forEach { dao.updateSet(it.copy(completedAt = workout.endedAt)) }
        }
        weId
    }

    /** Swaps this workout's exercise only. The saved routine is untouched. Not allowed once a set is ticked. */
    suspend fun swapExercise(workoutExerciseId: Long, newExerciseId: Long, defaultWeightKg: Double): Boolean = db.withTransaction {
        val we = dao.workoutExercise(workoutExerciseId) ?: return@withTransaction false
        if (dao.setsFor(we.id).any { it.isDone }) return@withTransaction false
        val count = dao.setsFor(we.id).size
        dao.deleteSetsFor(we.id)
        dao.updateWorkoutExercise(
            we.copy(exerciseId = newExerciseId, swappedFromExerciseId = we.swappedFromExerciseId ?: we.exerciseId, status = ExerciseStatus.ACTIVE),
        )
        prefillSets(we.id, newExerciseId, count, we.workoutId, defaultWeightKg)
        true
    }

    suspend fun setSkipped(workoutExerciseId: Long, skipped: Boolean, reason: String? = null) {
        val we = dao.workoutExercise(workoutExerciseId) ?: return
        dao.updateWorkoutExercise(
            we.copy(
                status = if (skipped) ExerciseStatus.SKIPPED else ExerciseStatus.ACTIVE,
                skipReason = if (skipped) reason?.trim()?.ifBlank { null } else null,
            ),
        )
    }

    /** The just-ticked set's record, if it beat every earlier set of its exercise. */
    suspend fun newRecord(setId: Long): Pair<Exercise, WorkoutSet>? {
        val set = dao.set(setId)?.takeIf { it.isDone } ?: return null
        val we = dao.workoutExercise(set.workoutExerciseId) ?: return null
        val exercise = dao.exercise(we.exerciseId) ?: return null
        val history = dao.exerciseHistory(exercise.id).map { it.set }
        return if (WorkoutLogic.isRecord(exercise, set, history)) exercise to set else null
    }

    /** Removes an exercise from this workout. Not allowed once a set is ticked. */
    suspend fun removeFromWorkout(workoutExerciseId: Long): Boolean = db.withTransaction {
        val we = dao.workoutExercise(workoutExerciseId) ?: return@withTransaction false
        if (dao.setsFor(we.id).any { it.isDone }) return@withTransaction false
        dao.deleteWorkoutExercise(we)
        true
    }

    /** Adds a set copying the exercise's last set. Returns its id. */
    suspend fun addSet(workoutExerciseId: Long, defaultWeightKg: Double): Long = db.withTransaction {
        val we = dao.workoutExercise(workoutExerciseId) ?: return@withTransaction -1L
        val exercise = dao.exercise(we.exerciseId) ?: return@withTransaction -1L
        val workout = dao.workout(we.workoutId)
        val previous = dao.setsFor(we.id).lastOrNull()
        val values = if (previous != null) WorkoutLogic.valuesFrom(previous, exercise.type, defaultWeightKg)
        else WorkoutLogic.defaultSet(exercise.type, defaultWeightKg)
        dao.insertSet(
            values.copy(
                workoutExerciseId = we.id,
                position = dao.nextSetPosition(we.id),
                completedAt = workout?.endedAt,
            ),
        )
    }

    /**
     * Ticks or unticks a set. Ticking carries its weight on to the exercise's later unticked sets,
     * so the next set starts at the weight just lifted.
     */
    suspend fun setDone(setId: Long, done: Boolean, at: Long = clock()) = editLock.withLock {
        val s = dao.set(setId) ?: return@withLock
        dao.updateSet(s.copy(completedAt = if (done) (s.completedAt ?: at) else null))
        val weight = s.weightKg
        if (done && weight != null) {
            dao.setsFor(s.workoutExerciseId)
                .filter { it.position > s.position && !it.isDone && it.weightKg != null }
                .forEach { dao.updateSet(it.copy(weightKg = weight)) }
        }
    }

    /** Read-modify-write under a lock, so rapid repeats always build on the latest value. */
    suspend fun editSet(setId: Long, change: (WorkoutSet) -> WorkoutSet) = editLock.withLock {
        val s = dao.set(setId) ?: return@withLock
        dao.updateSet(change(s).copy(id = s.id, workoutExerciseId = s.workoutExerciseId, position = s.position))
    }

    suspend fun deleteSet(setId: Long): WorkoutSet? = editLock.withLock {
        val s = dao.set(setId) ?: return@withLock null
        dao.deleteSet(s)
        s
    }

    /** Moves a set to a new place among its exercise's sets. */
    suspend fun moveSet(setId: Long, toIndex: Int) = db.withTransaction {
        val s = dao.set(setId) ?: return@withTransaction
        val list = dao.setsFor(s.workoutExerciseId).toMutableList()
        val from = list.indexOfFirst { it.id == setId }
        if (from < 0) return@withTransaction
        val moved = list.removeAt(from)
        list.add(toIndex.coerceIn(0, list.size), moved)
        list.forEachIndexed { i, x -> if (x.position != i) dao.updateSet(x.copy(position = i)) }
    }

    /** Moves an exercise to a new place in its workout. */
    suspend fun moveWorkoutExercise(workoutExerciseId: Long, toIndex: Int) = db.withTransaction {
        val we = dao.workoutExercise(workoutExerciseId) ?: return@withTransaction
        val list = dao.workoutExercises(we.workoutId).toMutableList()
        val from = list.indexOfFirst { it.id == workoutExerciseId }
        if (from < 0) return@withTransaction
        val moved = list.removeAt(from)
        list.add(toIndex.coerceIn(0, list.size), moved)
        list.forEachIndexed { i, x -> if (x.position != i) dao.updateWorkoutExercise(x.copy(position = i)) }
    }

    /** Puts a deleted set back exactly as it was (undo). */
    suspend fun restoreSet(set: WorkoutSet) = db.withTransaction {
        val we = dao.workoutExercise(set.workoutExerciseId) ?: return@withTransaction
        // Once a workout is finished it only holds ticked sets.
        if (!set.isDone && dao.workout(we.workoutId)?.endedAt != null) return@withTransaction
        if (dao.set(set.id) == null) dao.insertSet(set)
    }

    /**
     * Finishes the workout as performed: unticked sets are dropped and exercises with nothing
     * ticked are marked skipped.
     */
    suspend fun finishWorkout(workoutId: Long, at: Long = clock()) = db.withTransaction {
        val w = dao.workout(workoutId) ?: return@withTransaction
        dao.deleteUnfinishedSets(workoutId)
        dao.workoutExercises(workoutId).forEach { we ->
            if (dao.setsFor(we.id).isEmpty() && we.status != ExerciseStatus.SKIPPED) {
                dao.updateWorkoutExercise(we.copy(status = ExerciseStatus.SKIPPED))
            }
        }
        dao.updateWorkout(w.copy(endedAt = at))
    }

    /** A workout that was opened on another day but never used simply begins now. */
    suspend fun beginToday(workoutId: Long) = db.withTransaction {
        val w = dao.workout(workoutId) ?: return@withTransaction
        if (w.endedAt == null && dao.workoutSets(workoutId).none { it.isDone }) {
            dao.updateWorkout(w.copy(epochDay = today().toEpochDay(), startedAt = clock()))
        }
    }

    // ---- Goals ----

    /** Sets (or with null, clears) the goal for one metric. */
    suspend fun setGoal(scope: String, exerciseId: Long?, metric: String, value: Double?) = db.withTransaction {
        val existing = dao.goal(scope, exerciseId, metric)
        when {
            value == null -> existing?.let { dao.deleteGoal(it) }
            existing == null -> dao.insertGoal(Goal(scope = scope, exerciseId = exerciseId, metric = metric, value = value))
            else -> dao.updateGoal(existing.copy(value = value))
        }
        Unit
    }

    // ---- Backfill ----

    /**
     * Logs a past day's workout: finished straight away, with the routine's sets pre-filled
     * from last time and counted as done, ready to adjust.
     */
    suspend fun backfillWorkout(routineId: Long?, epochDay: Long, defaultWeightKg: Double): Long = db.withTransaction {
        val routine = routineId?.let { dao.routine(it) }
        val noon = LocalDate.ofEpochDay(epochDay).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val workoutId = dao.insertWorkout(
            Workout(routineId = routine?.id, routineName = routine?.name, epochDay = epochDay, startedAt = noon, endedAt = noon + 3_600_000),
        )
        if (routine != null) {
            dao.routineItems(routine.id).forEachIndexed { idx, item ->
                val weId = dao.insertWorkoutExercise(
                    WorkoutExercise(workoutId = workoutId, exerciseId = item.entry.exerciseId, position = idx),
                )
                prefillSets(weId, item.entry.exerciseId, item.entry.targetSets, workoutId, defaultWeightKg)
                dao.setsFor(weId).forEach { dao.updateSet(it.copy(completedAt = noon + 3_600_000)) }
            }
        }
        workoutId
    }

    suspend fun deleteWorkout(workoutId: Long) {
        dao.workout(workoutId)?.let { dao.deleteWorkout(it) }
    }
}
