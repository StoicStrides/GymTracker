package com.stoicstrides.exercitium.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GymDao {

    // ---- Exercises ----

    @Query("SELECT * FROM exercises WHERE archived = 0 ORDER BY name COLLATE NOCASE")
    fun observeExercises(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun exercise(id: Long): Exercise?

    @Insert
    suspend fun insertExercise(exercise: Exercise): Long

    @Update
    suspend fun updateExercise(exercise: Exercise)

    @Delete
    suspend fun deleteExercise(exercise: Exercise)

    @Query("SELECT COUNT(*) FROM workout_exercises WHERE exerciseId = :exerciseId")
    suspend fun workoutUsage(exerciseId: Long): Int

    // ---- Routines ----

    @Query(
        """SELECT r.*, (SELECT COUNT(*) FROM routine_exercises re WHERE re.routineId = r.id) AS exerciseCount
           FROM routines r WHERE r.archived = 0 ORDER BY r.position, r.id""",
    )
    fun observeRoutines(): Flow<List<RoutineSummary>>

    @Query("SELECT * FROM routines WHERE id = :id")
    fun observeRoutine(id: Long): Flow<Routine?>

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun routine(id: Long): Routine?

    @Insert
    suspend fun insertRoutine(routine: Routine): Long

    @Update
    suspend fun updateRoutine(routine: Routine)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM routines")
    suspend fun nextRoutinePosition(): Int

    @Query(
        """SELECT re.*, e.name AS exerciseName, e.type AS exerciseType, e.lowerIsBetter AS exerciseInverted
           FROM routine_exercises re JOIN exercises e ON e.id = re.exerciseId
           WHERE re.routineId = :routineId ORDER BY re.position""",
    )
    fun observeRoutineItems(routineId: Long): Flow<List<RoutineItem>>

    @Query(
        """SELECT re.*, e.name AS exerciseName, e.type AS exerciseType, e.lowerIsBetter AS exerciseInverted
           FROM routine_exercises re JOIN exercises e ON e.id = re.exerciseId
           WHERE re.routineId = :routineId ORDER BY re.position""",
    )
    suspend fun routineItems(routineId: Long): List<RoutineItem>

    @Insert
    suspend fun insertRoutineExercise(entry: RoutineExercise): Long

    @Update
    suspend fun updateRoutineExercise(entry: RoutineExercise)

    @Update
    suspend fun updateRoutineExercises(entries: List<RoutineExercise>)

    @Delete
    suspend fun deleteRoutineExercise(entry: RoutineExercise)

    @Query("DELETE FROM routine_exercises WHERE exerciseId = :exerciseId")
    suspend fun takeOutOfRoutines(exerciseId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM routine_exercises WHERE routineId = :routineId")
    suspend fun nextRoutineItemPosition(routineId: Long): Int

    // ---- Workouts ----

    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveWorkout(): Flow<Workout?>

    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeWorkout(): Workout?

    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observeWorkout(id: Long): Flow<Workout?>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun workout(id: Long): Workout?

    @Insert
    suspend fun insertWorkout(workout: Workout): Long

    @Update
    suspend fun updateWorkout(workout: Workout)

    @Delete
    suspend fun deleteWorkout(workout: Workout)

    @Query(
        """SELECT w.*, (SELECT COUNT(*) FROM sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId
                        WHERE we.workoutId = w.id AND s.completedAt IS NOT NULL) AS setCount
           FROM workouts w WHERE w.endedAt IS NOT NULL
           ORDER BY w.epochDay DESC, w.startedAt DESC LIMIT :limit""",
    )
    fun observeRecentWorkouts(limit: Int): Flow<List<WorkoutSummary>>

    @Query(
        """SELECT we.*, e.name AS exerciseName, e.type AS exerciseType, e.notes AS exerciseNotes,
                  e.targetSecPerRep AS exerciseTargetPace, e.lowerIsBetter AS exerciseInverted,
                  e.weightPicker AS exercisePicker
           FROM workout_exercises we JOIN exercises e ON e.id = we.exerciseId
           WHERE we.workoutId = :workoutId ORDER BY we.position""",
    )
    fun observeWorkoutExercises(workoutId: Long): Flow<List<WorkoutExerciseRow>>

    @Query("SELECT * FROM workout_exercises WHERE workoutId = :workoutId ORDER BY position")
    suspend fun workoutExercises(workoutId: Long): List<WorkoutExercise>

    @Query("SELECT * FROM workout_exercises WHERE id = :id")
    suspend fun workoutExercise(id: Long): WorkoutExercise?

    @Insert
    suspend fun insertWorkoutExercise(entry: WorkoutExercise): Long

    @Update
    suspend fun updateWorkoutExercise(entry: WorkoutExercise)

    @Delete
    suspend fun deleteWorkoutExercise(entry: WorkoutExercise)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun nextWorkoutExercisePosition(workoutId: Long): Int

    // ---- Sets ----

    @Query(
        """SELECT s.* FROM sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId
           WHERE we.workoutId = :workoutId ORDER BY s.position""",
    )
    fun observeWorkoutSets(workoutId: Long): Flow<List<WorkoutSet>>

    @Query(
        """SELECT s.* FROM sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId
           WHERE we.workoutId = :workoutId ORDER BY s.position""",
    )
    suspend fun workoutSets(workoutId: Long): List<WorkoutSet>

    @Query("SELECT * FROM sets WHERE workoutExerciseId = :workoutExerciseId ORDER BY position")
    suspend fun setsFor(workoutExerciseId: Long): List<WorkoutSet>

    @Query("SELECT * FROM sets WHERE id = :id")
    suspend fun set(id: Long): WorkoutSet?

    @Insert
    suspend fun insertSet(set: WorkoutSet): Long

    @Insert
    suspend fun insertSets(sets: List<WorkoutSet>)

    @Update
    suspend fun updateSet(set: WorkoutSet)

    @Delete
    suspend fun deleteSet(set: WorkoutSet)

    @Query("DELETE FROM sets WHERE workoutExerciseId = :workoutExerciseId")
    suspend fun deleteSetsFor(workoutExerciseId: Long)

    @Query(
        """DELETE FROM sets WHERE completedAt IS NULL AND workoutExerciseId IN
           (SELECT id FROM workout_exercises WHERE workoutId = :workoutId)""",
    )
    suspend fun deleteUnfinishedSets(workoutId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM sets WHERE workoutExerciseId = :workoutExerciseId")
    suspend fun nextSetPosition(workoutExerciseId: Long): Int

    /** Ticked sets from the most recent other workout that ticked a set of this exercise. */
    @Query(
        """SELECT * FROM sets WHERE completedAt IS NOT NULL AND workoutExerciseId = (
               SELECT we.id FROM workout_exercises we JOIN workouts w ON w.id = we.workoutId
               WHERE we.exerciseId = :exerciseId AND we.workoutId != :excludeWorkoutId
                 AND EXISTS (SELECT 1 FROM sets s2 WHERE s2.workoutExerciseId = we.id AND s2.completedAt IS NOT NULL)
               ORDER BY w.epochDay DESC, w.startedAt DESC LIMIT 1)
           ORDER BY position""",
    )
    suspend fun lastCompletedSets(exerciseId: Long, excludeWorkoutId: Long): List<WorkoutSet>

    /** Unticked sets of an exercise in workouts still in progress. */
    @Query(
        """SELECT s.* FROM sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId
           JOIN workouts w ON w.id = we.workoutId
           WHERE we.exerciseId = :exerciseId AND s.completedAt IS NULL AND w.endedAt IS NULL""",
    )
    suspend fun openSetsFor(exerciseId: Long): List<WorkoutSet>

    @Query(
        """SELECT s.*, w.epochDay AS epochDay, w.id AS workoutId
           FROM sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId
           JOIN workouts w ON w.id = we.workoutId
           WHERE we.exerciseId = :exerciseId AND s.completedAt IS NOT NULL""",
    )
    suspend fun exerciseHistory(exerciseId: Long): List<ExerciseSetRow>

    // ---- History, personal bests and graphs ----

    /** Every ticked set of an exercise, with its day. Personal bests are worked out from these. */
    @Query(
        """SELECT s.*, w.epochDay AS epochDay, w.id AS workoutId
           FROM sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId
           JOIN workouts w ON w.id = we.workoutId
           WHERE we.exerciseId = :exerciseId AND s.completedAt IS NOT NULL
           ORDER BY w.epochDay, w.startedAt, s.position""",
    )
    fun observeExerciseHistory(exerciseId: Long): Flow<List<ExerciseSetRow>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeExercise(id: Long): Flow<Exercise?>

    // ---- Calendar ----

    @Query(
        """SELECT id, epochDay, routineName FROM workouts
           WHERE endedAt IS NOT NULL AND epochDay BETWEEN :fromDay AND :toDay ORDER BY epochDay, startedAt""",
    )
    fun observeWorkoutDays(fromDay: Long, toDay: Long): Flow<List<WorkoutDay>>

    @Query("SELECT COUNT(DISTINCT epochDay) FROM workouts WHERE endedAt IS NOT NULL AND epochDay BETWEEN :fromDay AND :toDay")
    fun observeGymDayCount(fromDay: Long, toDay: Long): Flow<Int>

    // ---- Goals ----

    @Query("SELECT * FROM goals WHERE scope = :scope AND ((:exerciseId IS NULL AND exerciseId IS NULL) OR exerciseId = :exerciseId)")
    fun observeGoals(scope: String, exerciseId: Long?): Flow<List<Goal>>

    @Query("SELECT * FROM goals WHERE scope = :scope AND ((:exerciseId IS NULL AND exerciseId IS NULL) OR exerciseId = :exerciseId) AND metric = :metric LIMIT 1")
    suspend fun goal(scope: String, exerciseId: Long?, metric: String): Goal?

    @Insert
    suspend fun insertGoal(goal: Goal): Long

    @Update
    suspend fun updateGoal(goal: Goal)

    @Delete
    suspend fun deleteGoal(goal: Goal)

    @Query("DELETE FROM goals WHERE scope = 'EXERCISE' AND exerciseId = :exerciseId")
    suspend fun deleteExerciseGoals(exerciseId: Long)

    // ---- Backup ----

    @Query("SELECT * FROM exercises") suspend fun allExercises(): List<Exercise>
    @Query("SELECT * FROM routines") suspend fun allRoutines(): List<Routine>
    @Query("SELECT * FROM routine_exercises") suspend fun allRoutineExercises(): List<RoutineExercise>
    @Query("SELECT * FROM workouts") suspend fun allWorkouts(): List<Workout>
    @Query("SELECT * FROM workout_exercises") suspend fun allWorkoutExercises(): List<WorkoutExercise>
    @Query("SELECT * FROM sets") suspend fun allSets(): List<WorkoutSet>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<Goal>
    @Insert suspend fun insertGoals(items: List<Goal>)
    @Query("DELETE FROM goals") suspend fun clearGoals()

    @Insert suspend fun insertExercises(items: List<Exercise>)
    @Insert suspend fun insertRoutines(items: List<Routine>)
    @Insert suspend fun insertRoutineExercises(items: List<RoutineExercise>)
    @Insert suspend fun insertWorkouts(items: List<Workout>)
    @Insert suspend fun insertWorkoutExercises(items: List<WorkoutExercise>)

    @Query("DELETE FROM sets") suspend fun clearSets()
    @Query("DELETE FROM workout_exercises") suspend fun clearWorkoutExercises()
    @Query("DELETE FROM workouts") suspend fun clearWorkouts()
    @Query("DELETE FROM routine_exercises") suspend fun clearRoutineExercises()
    @Query("DELETE FROM routines") suspend fun clearRoutines()
    @Query("DELETE FROM exercises") suspend fun clearExercises()
}
