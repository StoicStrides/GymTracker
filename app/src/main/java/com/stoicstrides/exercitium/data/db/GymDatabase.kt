package com.stoicstrides.exercitium.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version history (never use destructive migration: updates must never wipe data).
 *  1: exercises, routines, workouts, sets (stage 2).
 *  2: exercises.targetSecPerRep (focused workout flow).
 *  3: goals (stage 4).
 *  4: body_measures, body_entries, body_values (stage 5).
 */
@Database(
    entities = [
        Exercise::class, Routine::class, RoutineExercise::class, Workout::class, WorkoutExercise::class,
        WorkoutSet::class, Goal::class, BodyMeasure::class, BodyEntry::class, BodyValue::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class GymDatabase : RoomDatabase() {
    abstract fun dao(): GymDao
    abstract fun bodyDao(): BodyDao

    companion object {
        fun create(context: Context): GymDatabase =
            Room.databaseBuilder(context.applicationContext, GymDatabase::class.java, "exercitium.db")
                .build()
    }
}
