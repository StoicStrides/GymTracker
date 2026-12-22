package com.stoicstrides.exercitium

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.stoicstrides.exercitium.data.db.GymDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every schema version must upgrade without losing data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), GymDatabase::class.java)

    @Test
    fun version1To2KeepsEverythingAndAddsTargetPace() {
        helper.createDatabase(DB, 1).apply {
            execSQL("INSERT INTO exercises (id, name, type, notes, archived, createdAt) VALUES (1, 'Squat', 'WEIGHT_REPS', 'Seat 4', 0, 5)")
            execSQL("INSERT INTO workouts (id, routineId, routineName, epochDay, startedAt, endedAt) VALUES (1, NULL, 'Legs', 20000, 1, 2)")
            execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseId, position, status, swappedFromExerciseId) VALUES (1, 1, 1, 0, 'ACTIVE', NULL)")
            execSQL("INSERT INTO sets (id, workoutExerciseId, position, weightKg, reps, durationSec, distanceM, completedAt) VALUES (1, 1, 0, 60.0, 8, NULL, NULL, 3)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 2, true)
        db.query("SELECT name, notes, targetSecPerRep FROM exercises").use {
            assertTrue(it.moveToFirst())
            assertEquals("Squat", it.getString(0))
            assertEquals("Seat 4", it.getString(1))
            assertTrue(it.isNull(2))
        }
        db.query("SELECT weightKg, reps FROM sets").use {
            assertTrue(it.moveToFirst())
            assertEquals(60.0, it.getDouble(0), 0.0)
            assertEquals(8, it.getInt(1))
        }
    }

    @Test
    fun version2To3AddsGoalsAndKeepsData() {
        helper.createDatabase(DB3, 2).apply {
            execSQL("INSERT INTO exercises (id, name, type, notes, archived, createdAt, targetSecPerRep) VALUES (1, 'Bench', 'WEIGHT_REPS', NULL, 0, 5, 2.5)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB3, 3, true)
        db.query("SELECT targetSecPerRep FROM exercises").use {
            assertTrue(it.moveToFirst())
            assertEquals(2.5, it.getDouble(0), 0.0)
        }
        db.execSQL("INSERT INTO goals (scope, exerciseId, metric, value) VALUES ('EXERCISE', 1, 'HEAVIEST', 100.0)")
        db.query("SELECT COUNT(*) FROM goals").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun version3To4AddsBodyTablesAndKeepsData() {
        helper.createDatabase(DB4, 3).apply {
            execSQL("INSERT INTO goals (id, scope, exerciseId, metric, value) VALUES (1, 'EXERCISE', NULL, 'HEAVIEST', 100.0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB4, 4, true)
        db.query("SELECT value FROM goals").use {
            assertTrue(it.moveToFirst())
            assertEquals(100.0, it.getDouble(0), 0.0)
        }
        db.execSQL("INSERT INTO body_measures (id, code, name, kind, unitLabel, position, showOnGraph, archived) VALUES (1, 'weight', 'Weight', 'BODY_WEIGHT', NULL, 0, 1, 0)")
        db.execSQL("INSERT INTO body_entries (id, epochDay, takenAt, notes) VALUES (1, 20400, 1, NULL)")
        db.execSQL("INSERT INTO body_values (entryId, measureId, value) VALUES (1, 1, 71.0)")
        db.query("SELECT value FROM body_values").use {
            assertTrue(it.moveToFirst())
            assertEquals(71.0, it.getDouble(0), 0.0)
        }
    }

    @Test
    fun version4To5AddsLessIsBetterDefaultingOff() {
        helper.createDatabase(DB5, 4).apply {
            execSQL("INSERT INTO exercises (id, name, type, notes, archived, createdAt, targetSecPerRep) VALUES (1, 'Dip assist', 'WEIGHT_REPS', NULL, 0, 5, NULL)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB5, 5, true)
        db.query("SELECT name, lowerIsBetter FROM exercises").use {
            assertTrue(it.moveToFirst())
            assertEquals("Dip assist", it.getString(0))
            assertEquals(0, it.getInt(1))
        }
    }

    @Test
    fun version5To6AddsSkipReason() {
        helper.createDatabase(DB6, 5).apply {
            execSQL("INSERT INTO exercises (id, name, type, notes, archived, createdAt, targetSecPerRep, lowerIsBetter) VALUES (1, 'Row', 'WEIGHT_REPS', NULL, 0, 5, NULL, 0)")
            execSQL("INSERT INTO workouts (id, routineId, routineName, epochDay, startedAt, endedAt) VALUES (1, NULL, 'Back', 20000, 1, 2)")
            execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseId, position, status, swappedFromExerciseId) VALUES (1, 1, 1, 0, 'SKIPPED', NULL)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB6, 6, true)
        db.query("SELECT status, skipReason FROM workout_exercises").use {
            assertTrue(it.moveToFirst())
            assertEquals("SKIPPED", it.getString(0))
            assertTrue(it.isNull(1))
        }
    }

    @Test
    fun version6To7AddsWeightChooserAndKeepsData() {
        helper.createDatabase(DB7, 6).apply {
            execSQL("INSERT INTO exercises (id, name, type, notes, archived, createdAt, targetSecPerRep, lowerIsBetter) VALUES (1, 'Lat pulldown', 'WEIGHT_REPS', 'Slow', 0, 5, 3.0, 0)")
            execSQL("INSERT INTO workouts (id, routineId, routineName, epochDay, startedAt, endedAt) VALUES (1, NULL, 'Pull', 20000, 1, 2)")
            execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseId, position, status, swappedFromExerciseId, skipReason) VALUES (1, 1, 1, 0, 'ACTIVE', NULL, NULL)")
            execSQL("INSERT INTO sets (id, workoutExerciseId, position, weightKg, reps, durationSec, distanceM, completedAt) VALUES (1, 1, 0, 37.0, 10, 42, NULL, 9)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB7, 7, true)
        db.query("SELECT name, notes, targetSecPerRep, weightPicker FROM exercises").use {
            assertTrue(it.moveToFirst())
            assertEquals("Lat pulldown", it.getString(0))
            assertEquals("Slow", it.getString(1))
            assertEquals(3.0, it.getDouble(2), 0.0)
            assertTrue(it.isNull(3))
        }
        db.query("SELECT weightKg, reps, durationSec FROM sets").use {
            assertTrue(it.moveToFirst())
            assertEquals(37.0, it.getDouble(0), 0.0)
            assertEquals(10, it.getInt(1))
            assertEquals(42, it.getInt(2))
        }
    }

    private companion object {
        const val DB7 = "migration-test-7.db"
        const val DB6 = "migration-test-6.db"
        const val DB5 = "migration-test-5.db"
        const val DB4 = "migration-test-4.db"
        const val DB3 = "migration-test-3.db"
        const val DB = "migration-test.db"
    }
}
