package com.stoicstrides.exercitium.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * All values are stored in canonical units: kilograms, metres, seconds.
 * Every field has a default so backups from older versions always load.
 * Entities double as backup records (kotlinx.serialization).
 */
enum class ExerciseType { WEIGHT_REPS, REPS, TIME, DISTANCE_TIME }

enum class ExerciseStatus { ACTIVE, SKIPPED }

/** How an exercise's weight is chosen: a machine's stack, a flickable dial, or just + and −. */
enum class WeightPicker { STACK, DIAL, BUTTONS }

@Serializable
@Entity(tableName = "exercises")
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val notes: String? = null,
    val archived: Boolean = false,
    val createdAt: Long = 0,
    /** Optional slowest-safe pace: a set faster than this many seconds per rep gets a warning. */
    val targetSecPerRep: Double? = null,
    /** True for assisted machines (such as dip assist), where less weight means progress. */
    @ColumnInfo(defaultValue = "0") val lowerIsBetter: Boolean = false,
    /** The weight chooser for this exercise, or null to follow the one in Settings. */
    val weightPicker: WeightPicker? = null,
)

@Serializable
@Entity(tableName = "routines")
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val position: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable
@Entity(
    tableName = "routine_exercises",
    foreignKeys = [
        ForeignKey(entity = Routine::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineId"), Index("exerciseId")],
)
data class RoutineExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long = 0,
    val exerciseId: Long = 0,
    val position: Int = 0,
    val targetSets: Int = 3,
)

/**
 * A workout as performed. [routineName] is a snapshot, so renaming or deleting the routine
 * later never rewrites history. [epochDay] is the calendar day it counts towards.
 */
@Serializable
@Entity(tableName = "workouts", indices = [Index("epochDay"), Index("endedAt")])
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long? = null,
    val routineName: String? = null,
    val epochDay: Long = 0,
    val startedAt: Long = 0,
    val endedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(entity = Workout::class, parentColumns = ["id"], childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE),
        // No cascade: an exercise with history is archived, never deleted.
        ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"]),
    ],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long = 0,
    val exerciseId: Long = 0,
    val position: Int = 0,
    val status: ExerciseStatus = ExerciseStatus.ACTIVE,
    val swappedFromExerciseId: Long? = null,
    /** Why it was skipped, if a reason was given. */
    val skipReason: String? = null,
)

/** A set. Not yet ticked while [completedAt] is null. */
@Serializable
@Entity(
    tableName = "sets",
    foreignKeys = [
        ForeignKey(entity = WorkoutExercise::class, parentColumns = ["id"], childColumns = ["workoutExerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("workoutExerciseId")],
)
data class WorkoutSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long = 0,
    val position: Int = 0,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
    val distanceM: Double? = null,
    val completedAt: Long? = null,
) {
    val isDone: Boolean get() = completedAt != null
}

/**
 * A goal drawn as a line on a graph. [scope] is EXERCISE (with [exerciseId]) or BODY (stage 5).
 * [metric] names what the value measures; [value] is in canonical units (kg, seconds, metres).
 */
@Serializable
@Entity(tableName = "goals", indices = [Index(value = ["scope", "exerciseId", "metric"])])
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scope: String = SCOPE_EXERCISE,
    val exerciseId: Long? = null,
    val metric: String = "",
    val value: Double = 0.0,
) {
    companion object {
        const val SCOPE_EXERCISE = "EXERCISE"
        const val SCOPE_BODY = "BODY"
    }
}

// ---- Query results ----

/** A ticked set with the day its workout counts towards. */
data class ExerciseSetRow(
    @Embedded val set: WorkoutSet,
    val epochDay: Long,
    val workoutId: Long,
)

/** A workout on the calendar. */
data class WorkoutDay(
    val id: Long,
    val epochDay: Long,
    val routineName: String?,
)

data class RoutineSummary(
    @Embedded val routine: Routine,
    val exerciseCount: Int,
)

data class RoutineItem(
    @Embedded val entry: RoutineExercise,
    val exerciseName: String,
    val exerciseType: ExerciseType,
    val exerciseInverted: Boolean = false,
)

data class WorkoutSummary(
    @Embedded val workout: Workout,
    val setCount: Int,
)

data class WorkoutExerciseRow(
    @Embedded val entry: WorkoutExercise,
    val exerciseName: String,
    val exerciseType: ExerciseType,
    val exerciseNotes: String?,
    val exerciseTargetPace: Double? = null,
    val exerciseInverted: Boolean = false,
    val exercisePicker: WeightPicker? = null,
)
