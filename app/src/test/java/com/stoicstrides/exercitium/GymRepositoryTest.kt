package com.stoicstrides.exercitium

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.backup.BackupCodec
import com.stoicstrides.exercitium.data.backup.BackupFile
import com.stoicstrides.exercitium.data.backup.BackupManager
import com.stoicstrides.exercitium.data.backup.DecodeResult
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseStatus
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GymRepositoryTest {

    private lateinit var db: GymDatabase
    private lateinit var repo: GymRepository
    private var now = 1_765_000_000_000L
    private var day = LocalDate.of(2026, 12, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).allowMainThreadQueries().build()
        repo = GymRepository(db, { now }, { day })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun exercise(name: String, type: ExerciseType = ExerciseType.WEIGHT_REPS) =
        repo.createExercise(Exercise(name = name, type = type))

    private suspend fun routine(vararg exerciseIds: Long): Long {
        val r = repo.createRoutine("Leg day")
        exerciseIds.forEach { repo.addToRoutine(r, it) }
        return r
    }

    private suspend fun setsOf(workoutId: Long): List<WorkoutSet> =
        repo.dao.workoutExercises(workoutId).flatMap { repo.dao.setsFor(it.id) }

    @Test
    fun firstWorkoutUsesDefaultsAndNextOnePrefillsFromLastTime() = runBlocking {
        val squat = exercise("Squat")
        val r = routine(squat)

        val w1 = repo.startWorkout(r, 20.0)
        val first = setsOf(w1)
        assertEquals(3, first.size)
        assertTrue(first.all { it.weightKg == 20.0 && it.reps == 8 && !it.isDone })

        repo.editSet(first[0].id) { it.copy(weightKg = 60.0, reps = 5) }
        repo.setDone(first[0].id, true)
        repo.editSet(first[1].id) { it.copy(weightKg = 62.5, reps = 5) }
        repo.setDone(first[1].id, true)
        repo.finishWorkout(w1)
        assertEquals("unticked set is dropped on finish", 2, setsOf(w1).size)

        day = day.plusDays(2)
        now += 86_400_000L * 2
        val w2 = repo.startWorkout(r, 20.0)
        val second = setsOf(w2)
        assertEquals(listOf(60.0, 62.5, 62.5), second.map { it.weightKg })
        assertEquals(listOf(5, 5, 5), second.map { it.reps })
        assertEquals(day.toEpochDay(), repo.dao.workout(w2)!!.epochDay)
    }

    @Test
    fun tickingCarriesTheWeightToTheNextSets() = runBlocking {
        val w = repo.startWorkout(routine(exercise("Press")), 14.0)
        val (first, second, third) = setsOf(w)
        repo.editSet(first.id) { it.copy(weightKg = 32.0) }
        repo.setDone(first.id, true)
        assertEquals(32.0, repo.dao.set(second.id)!!.weightKg!!, 0.0)
        assertEquals(32.0, repo.dao.set(third.id)!!.weightKg!!, 0.0)
        assertEquals("first-ever sets start at the given default", 14.0, first.weightKg!!, 0.0)
    }

    @Test
    fun setsAndExercisesCanBeReordered() = runBlocking {
        val a = exercise("A")
        val b = exercise("B")
        val w = repo.startWorkout(routine(a, b), 14.0)
        val (weA, weB) = repo.dao.workoutExercises(w)
        val sets = repo.dao.setsFor(weA.id)
        repo.moveSet(sets[2].id, 0)
        assertEquals(listOf(sets[2].id, sets[0].id, sets[1].id), repo.dao.setsFor(weA.id).map { it.id })
        assertEquals(listOf(0, 1, 2), repo.dao.setsFor(weA.id).map { it.position })
        repo.moveWorkoutExercise(weB.id, 0)
        assertEquals(listOf(weB.id, weA.id), repo.dao.workoutExercises(w).map { it.id })
    }

    @Test
    fun startingWhileOneIsActiveResumesIt() = runBlocking {
        val r = routine(exercise("Squat"))
        val a = repo.startWorkout(r, 20.0)
        val b = repo.startWorkout(null, 20.0)
        assertEquals(a, b)
    }

    @Test
    fun swapChangesOnlyThisWorkoutAndIsBlockedAfterATick() = runBlocking {
        val squat = exercise("Squat")
        val press = exercise("Leg press")
        val r = routine(squat)
        val w = repo.startWorkout(r, 20.0)
        val we = repo.dao.workoutExercises(w).single()

        assertTrue(repo.swapExercise(we.id, press, 20.0))
        val swapped = repo.dao.workoutExercise(we.id)!!
        assertEquals(press, swapped.exerciseId)
        assertEquals(squat, swapped.swappedFromExerciseId)
        assertEquals(3, repo.dao.setsFor(we.id).size)
        assertEquals("routine is untouched", squat, repo.dao.routineItems(r).single().entry.exerciseId)

        repo.setDone(repo.dao.setsFor(we.id).first().id, true)
        assertFalse(repo.swapExercise(we.id, squat, 20.0))
        assertFalse(repo.removeFromWorkout(we.id))
    }

    @Test
    fun finishMarksExercisesWithNothingTickedAsSkipped() = runBlocking {
        val squat = exercise("Squat")
        val plank = exercise("Plank", ExerciseType.TIME)
        val w = repo.startWorkout(routine(squat, plank), 20.0)
        val (weSquat, wePlank) = repo.dao.workoutExercises(w)
        repo.setDone(repo.dao.setsFor(weSquat.id).first().id, true)
        repo.finishWorkout(w)

        assertEquals(ExerciseStatus.ACTIVE, repo.dao.workoutExercise(weSquat.id)!!.status)
        assertEquals(ExerciseStatus.SKIPPED, repo.dao.workoutExercise(wePlank.id)!!.status)
        assertNotNull(repo.dao.workout(w)!!.endedAt)
        assertNull(repo.dao.activeWorkout())
    }

    @Test
    fun deletedSetComesBackExactlyOnUndo() = runBlocking {
        val w = repo.startWorkout(routine(exercise("Squat")), 20.0)
        val set = setsOf(w)[1]
        repo.editSet(set.id) { it.copy(weightKg = 70.0) }
        val deleted = repo.deleteSet(set.id)!!
        assertEquals(2, setsOf(w).size)
        repo.restoreSet(deleted)
        assertEquals(deleted, repo.dao.set(set.id))
        assertEquals(3, setsOf(w).size)
    }

    @Test
    fun rapidStepperPressesAreNeverLost() = runBlocking {
        val w = repo.startWorkout(routine(exercise("Squat")), 20.0)
        val set = setsOf(w).first()
        (1..50).map { async { repo.editSet(set.id) { it.copy(reps = (it.reps ?: 0) + 1) } } }.awaitAll()
        assertEquals(8 + 50, repo.dao.set(set.id)!!.reps)
    }

    @Test
    fun setsAddedToAFinishedWorkoutCountAsDone() = runBlocking {
        val squat = exercise("Squat")
        val w = repo.startWorkout(routine(squat), 20.0)
        repo.setDone(setsOf(w).first().id, true)
        repo.finishWorkout(w)
        val we = repo.dao.workoutExercises(w).single()
        val added = repo.addSet(we.id, 20.0)
        assertTrue(repo.dao.set(added)!!.isDone)
    }

    @Test
    fun exerciseWithHistoryIsArchivedNotDeleted() = runBlocking {
        val squat = exercise("Squat")
        val unused = exercise("Unused")
        val w = repo.startWorkout(routine(squat), 20.0)
        repo.setDone(setsOf(w).first().id, true)
        repo.finishWorkout(w)

        repo.removeExercise(squat)
        repo.removeExercise(unused)
        assertTrue(repo.dao.exercise(squat)!!.archived)
        assertNull(repo.dao.exercise(unused))
        assertEquals(1, setsOf(w).size)
    }

    @Test
    fun routineReorderAndRemove() = runBlocking {
        val a = exercise("A")
        val b = exercise("B")
        val c = exercise("C")
        val r = routine(a, b, c)
        val bEntry = repo.dao.routineItems(r)[1].entry
        repo.moveInRoutine(r, bEntry.id, -1)
        assertEquals(listOf(b, a, c), repo.dao.routineItems(r).map { it.entry.exerciseId })
        repo.removeFromRoutine(repo.dao.routineItems(r)[0].entry)
        val left = repo.dao.routineItems(r).map { it.entry }
        assertEquals(listOf(a, c), left.map { it.exerciseId })
        assertEquals(listOf(0, 1), left.map { it.position })
    }

    @Test
    fun backfillMakesAFinishedWorkoutOnThatDayWithSetsDone() = runBlocking {
        val squat = exercise("Squat")
        val r = routine(squat)
        val past = day.minusDays(5).toEpochDay()
        val w = repo.backfillWorkout(r, past, 20.0)
        val workout = repo.dao.workout(w)!!
        assertEquals(past, workout.epochDay)
        assertNotNull(workout.endedAt)
        assertEquals(3, setsOf(w).count { it.isDone })
        assertNull("backfill is never the active workout", repo.dao.activeWorkout())
    }

    @Test
    fun changingTypeKeepsHistoryAndConvertsOpenSets() = runBlocking {
        val hold = exercise("Hold", ExerciseType.TIME)
        val r = routine(hold)
        val past = repo.startWorkout(r, 20.0)
        setsOf(past).forEach { repo.setDone(it.id, true) }
        repo.finishWorkout(past)
        val open = repo.startWorkout(r, 20.0)

        repo.updateExercise(repo.dao.exercise(hold)!!.copy(type = ExerciseType.REPS))

        assertTrue("past sets keep their time", setsOf(past).all { it.durationSec == 30 && it.reps == null })
        assertTrue("open sets get reps", setsOf(open).all { it.reps == 10 })
        val summary = com.stoicstrides.exercitium.domain.WorkoutLogic.summary(
            ExerciseType.REPS, setsOf(past).first(),
            com.stoicstrides.exercitium.domain.units.GymWeightUnit.KILOGRAMS,
            com.stoicstrides.exercitium.domain.units.DistanceUnit.KILOMETRES,
        )
        assertEquals("old sets still read sensibly", "0:30", summary)
    }

    @Test
    fun goalsSetChangeAndClear() = runBlocking {
        val squat = exercise("Squat")
        repo.setGoal("EXERCISE", squat, "HEAVIEST", 100.0)
        repo.setGoal("EXERCISE", squat, "HEAVIEST", 110.0)
        assertEquals(110.0, repo.dao.goal("EXERCISE", squat, "HEAVIEST")!!.value, 0.0)
        assertEquals(1, repo.dao.allGoals().size)
        repo.setGoal("EXERCISE", squat, "HEAVIEST", null)
        assertTrue(repo.dao.allGoals().isEmpty())
    }

    @Test
    fun backupRoundTripRestoresEverything() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = BackupManager(context, SettingsRepository(context), db)
        val squat = exercise("Squat")
        val run = exercise("Run", ExerciseType.DISTANCE_TIME)
        val w = repo.startWorkout(routine(squat, run), 20.0)
        setsOf(w).take(4).forEach { repo.setDone(it.id, true) }
        repo.finishWorkout(w)
        repo.setGoal("EXERCISE", squat, "HEAVIEST", 100.0)

        val before = manager.exportData()
        assertEquals(1, before.goals.size)
        val text = BackupCodec.encode(BackupFile(data = before))

        // Wipe, then restore from the encoded file.
        manager.importData(com.stoicstrides.exercitium.data.backup.BackupData())
        assertTrue(repo.dao.allSets().isEmpty())
        val decoded = BackupCodec.decode(text) as DecodeResult.Ok
        manager.importData(decoded.backup.data)

        assertEquals(before, manager.exportData())
        // The restored database keeps working: new workouts prefill from restored history.
        day = day.plusDays(1)
        val w2 = repo.startWorkout(repo.dao.allRoutines().single().id, 20.0)
        assertTrue(setsOf(w2).isNotEmpty())
    }
}
