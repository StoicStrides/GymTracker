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

    private companion object {
        const val DB = "migration-test.db"
    }
}
