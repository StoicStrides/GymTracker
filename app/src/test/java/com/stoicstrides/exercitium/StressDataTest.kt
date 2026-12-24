package com.stoicstrides.exercitium

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.BodyRepository
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.backup.BackupCodec
import com.stoicstrides.exercitium.data.backup.BackupData
import com.stoicstrides.exercitium.data.backup.BackupFile
import com.stoicstrides.exercitium.data.backup.BackupManager
import com.stoicstrides.exercitium.data.backup.DecodeResult
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.db.Workout
import com.stoicstrides.exercitium.data.db.WorkoutExercise
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import com.stoicstrides.exercitium.domain.RungLogic
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.timers.TimerController
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Tries to lose or damage saved data: backups, restores, full storage, corrupt files. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StressDataTest {
    private lateinit var context: Context
    private lateinit var db: GymDatabase
    private lateinit var repo: GymRepository
    private lateinit var settings: SettingsRepository
    private lateinit var backups: BackupManager
    private var now = 1_765_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.databaseBuilder(context, GymDatabase::class.java, "stress.db").allowMainThreadQueries().build()
        repo = GymRepository(db, { now }, { LocalDate.of(2026, 12, 7) })
        settings = SettingsRepository(context)
        backups = BackupManager(context, settings, db)
    }

    @After
    fun tearDown() = db.close()

    /** One finished workout: press, three ticked sets. Returns the press. */
    private suspend fun history(): Long {
        val press = repo.createExercise(Exercise(name = "Chest press"))
        val routine = repo.createRoutine("Push day")
        repo.addToRoutine(routine, press)
        val w = repo.startWorkout(routine, 32.0)
        repo.dao.workoutSets(w).forEach { s ->
            repo.editSet(s.id) { it.copy(durationSec = 26) }
            repo.setDone(s.id, true)
        }
        repo.finishWorkout(w)
        return press
    }

    private fun file(name: String, text: String) = File(context.cacheDir, name).apply { writeText(text) }
    private suspend fun counts() = backups.exportData().let { listOf(it.exercises.size, it.routines.size, it.workouts.size, it.sets.size) }

    // ---------------------------------------------------------------- Restore

    @Test
    fun anotherAppsJsonIsNotTakenForABackup() {
        listOf("{}", """{"name":"some-app","version":"1.0"}""", """{"settings":{"theme":"dark"},"data":{"notes":[]}}""").forEach {
            assertEquals("must be refused: $it", DecodeResult.NotABackup, BackupCodec.decode(it))
        }
    }

    @Test
    fun pickingTheWrongJsonFileNeverWipesThePhone() = runBlocking {
        history()
        val before = counts()
        val picked = Uri.fromFile(file("package.json", """{"name":"some-app","version":"1.0"}"""))
        val read = backups.read(picked).getOrThrow()
        if (read is DecodeResult.Ok) backups.restore(read.backup).getOrThrow()
        assertEquals("exercises, routines, workouts, sets", before, counts())
    }

    @Test
    fun cutOffBackupIsRefused() = runBlocking {
        history()
        val whole = BackupCodec.encode(BackupFile(data = backups.exportData()))
        listOf(whole.length / 4, whole.length / 2, whole.length - 3).forEach {
            assertEquals(DecodeResult.NotABackup, BackupCodec.decode(whole.take(it)))
        }
    }

    @Test
    fun damagedBackupChangesNothing() = runBlocking {
        history()
        val good = backups.exportData()
        val before = counts()
        val orphan = good.copy(sets = good.sets + WorkoutSet(id = 900, workoutExerciseId = 12345))
        val twice = good.copy(exercises = good.exercises + good.exercises)
        listOf(orphan, twice).forEach { bad ->
            assertTrue(backups.restore(BackupFile(data = bad)).isFailure)
            assertEquals(before, counts())
        }
    }

    @Test
    fun oddNamesSurviveABackup() = runBlocking {
        listOf("🏋️‍♀️ \"Press\"", "ضغط الصدر", "line\nbreak\ttab", "'; DROP TABLE sets;--", "\u0000nul", "a".repeat(20_000)).forEach { repo.createExercise(Exercise(name = it)) }
        val before = backups.exportData()
        val back = BackupCodec.decode(BackupCodec.encode(BackupFile(data = before))) as DecodeResult.Ok
        backups.restore(back.backup).getOrThrow()
        assertEquals(before, backups.exportData())
    }

    @Test
    fun restoringWhileASetIsBeingTimedLeavesRestoredHistoryAlone() = runBlocking {
        // The backup: a finished workout whose sets took 26 s each.
        history()
        val backup = BackupFile(data = backups.exportData())
        val timedSet = backup.data.sets.first().id
        // The phone: the same ids, but that set is being timed right now.
        val timers = TimerController(context, repo, settings, { now })
        timers.startStopwatch(timedSet, 1L)
        now += 5 * 60_000
        backups.restore(backup).getOrThrow()
        timers.finishStopwatch(2)
        assertEquals("a set from the past must not change", 26, repo.dao.set(timedSet)!!.durationSec)
    }

    // ---------------------------------------------------------------- Writing a backup

    /** A place to save that behaves like a real file, but fails or loses bytes after [limit]. */
    private class Flaky(private val file: File, private val limit: Int, private val silent: Boolean) : OutputStream() {
        private var n = 0
        init { file.writeBytes(ByteArray(0)) } // "wt" empties it first
        override fun write(b: Int) {
            if (n++ < limit) file.appendBytes(byteArrayOf(b.toByte())) else if (!silent) throw IOException("No space left on device")
        }
    }

    private suspend fun writeThrough(target: File, limit: Int, silent: Boolean): Result<Unit> {
        val uri = Uri.parse("content://files/${target.name}")
        shadowOf(context.contentResolver).registerOutputStream(uri, Flaky(target, limit, silent))
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { target.inputStream() }
        return backups.writeTo(uri)
    }

    @Test
    fun aBackupIsOnlyCalledSavedWhenItCanBeReadBack() = runBlocking {
        history()
        val target = File(context.cacheDir, "drive.json")
        val result = writeThrough(target, 300, silent = true)
        val readable = BackupCodec.decode(target.readText()) is DecodeResult.Ok
        assertTrue("said saved=${result.isSuccess} but readable=$readable", result.isFailure || readable)
    }

    @Test
    fun aFailedBackupDoesNotCountAsTheLastBackup() = runBlocking {
        history()
        val last = settings.current().lastBackupAtMillis
        assertTrue(writeThrough(File(context.cacheDir, "full.json"), 300, silent = false).isFailure)
        assertEquals(last, settings.current().lastBackupAtMillis)
    }

    @Test
    fun aFailedBackupNeverRuinsTheOneItWasReplacing() = runBlocking {
        history()
        val target = file("only-backup.json", BackupCodec.encode(BackupFile(data = backups.exportData())))
        assertTrue(BackupCodec.decode(target.readText()) is DecodeResult.Ok)
        writeThrough(target, 300, silent = false)
        assertTrue("the old backup is now ${target.length()} bytes of nothing", BackupCodec.decode(target.readText()) is DecodeResult.Ok)
    }

    // ---------------------------------------------------------------- Storage

    @Test
    fun aDamagedDatabaseIsKeptNotDeleted() {
        db.close()
        val real = context.getDatabasePath("exercitium.db")
        real.parentFile!!.mkdirs()
        val junk = ByteArray(200_000) { (it * 31).toByte() }
        real.writeBytes(junk)
        val opened = GymDatabase.create(context)
        val outcome = runCatching { runBlocking { opened.dao().allExercises() } }
        opened.close()
        val kept = real.parentFile!!.listFiles().orEmpty().any { it.length() >= junk.size && it.readBytes().contentEquals(junk) }
        assertTrue("opening gave $outcome and the damaged file was ${if (kept) "kept" else "deleted"}", kept)
    }

    private fun fill() = db.fillStorage()

    @Test
    fun aRestoreThatRunsOutOfRoomChangesNothing() = runBlocking {
        history()
        val before = counts()
        val big = BackupData(exercises = (1L..4000L).map { Exercise(id = it, name = "Exercise number $it ".repeat(20)) })
        fill()
        val r = backups.restore(BackupFile(data = big))
        assertTrue(r.isFailure)
        println("STRESS full storage: restore said ${r.exceptionOrNull()?.message}")
        assertEquals(before, counts())
        assertTrue("and the app still works", repo.createRoutine("Another") > 0)
    }

    @Test
    fun anUnreadablePhotoIsAnOrdinaryErrorNotACrash() = runBlocking {
        listOf("text" to "not a photo".toByteArray(), "empty" to ByteArray(0), "cut off" to byteArrayOf(-1, -40, -1, -32, 0, 16)).forEach { (what, bytes) ->
            val f = File(context.cacheDir, "photo.jpg").apply { writeBytes(bytes) }
            val e = runCatching { com.stoicstrides.exercitium.data.sheet.SheetReader.load(context, Uri.fromFile(f)) }.exceptionOrNull()
            assertTrue("$what: $e", e is Exception) // what BodyEntryScreen catches, to show "Couldn't read that image"
        }
        val gone = runCatching { com.stoicstrides.exercitium.data.sheet.SheetReader.load(context, Uri.parse("content://gone/1")) }.exceptionOrNull()
        assertTrue("$gone", gone is Exception)
    }

    // ---------------------------------------------------------------- Lists and history

    @Test
    fun aRemovedExerciseLeavesItsRoutinesAsTheMessageSays() = runBlocking {
        val press = history()
        val routine = repo.dao.allRoutines().single().id
        repo.removeExercise(press)
        assertEquals("\"It disappears from your exercise list and routines\"", emptyList<String>(), repo.dao.routineItems(routine).map { it.exerciseName })
    }

    @Test
    fun undoAfterFinishingDoesNotAddAnUntickedSetToHistory() = runBlocking {
        val press = repo.createExercise(Exercise(name = "Press"))
        val w = repo.startWorkout(null, 20.0)
        repo.addExerciseToWorkout(w, press, 20.0)
        val sets = repo.dao.workoutSets(w)
        repo.setDone(sets[0].id, true)
        val gone = repo.deleteSet(sets[2].id)!!
        repo.finishWorkout(w)
        repo.restoreSet(gone)
        assertTrue("a finished workout only holds ticked sets", repo.dao.workoutSets(w).all { it.isDone })
    }

    @Test
    fun aMistypedWeightDoesNotBuildAnEndlessDial() {
        val rungs = RungLogic.dial(GymWeightUnit.KILOGRAMS, emptyList(), listOf(1_000_000.0))
        assertTrue("${rungs.all.size} stops", rungs.all.size < 5_000)
    }

    @Test
    fun bodyReadingsStillHaveBoxesAfterRestoringAnOldBackup() = runBlocking {
        val body = BodyRepository(db)
        body.ensureBuiltIns()
        val old = BackupCodec.decode("""{"app":"Exercitium","formatVersion":3,"data":{}}""") as DecodeResult.Ok
        backups.restore(old.backup).getOrThrow()
        assertFalse("the Body page has nothing to fill in until the app restarts", body.dao.allMeasures().isEmpty())
    }

    @Test
    fun twelveYearsOfTrainingBacksUpAndRestores() = runBlocking {
        val exercises = (1L..60L).map { Exercise(id = it, name = "Exercise $it") }
        val workouts = (1L..2500L).map { Workout(id = it, routineName = "Push day", epochDay = 16_000 + it, startedAt = it, endedAt = it) }
        val wes = workouts.flatMap { w -> (0 until 6).map { i -> WorkoutExercise(id = w.id * 10 + i, workoutId = w.id, exerciseId = 1 + (w.id + i) % 60, position = i) } }
        val sets = wes.flatMap { we -> (0 until 4).map { i -> WorkoutSet(id = we.id * 10 + i, workoutExerciseId = we.id, position = i, weightKg = 40.0, reps = 8, durationSec = 30, completedAt = 1) } }
        val t0 = System.currentTimeMillis()
        val text = BackupCodec.encode(BackupFile(data = BackupData(exercises, workouts = workouts, workoutExercises = wes, sets = sets)))
        backups.restore((BackupCodec.decode(text) as DecodeResult.Ok).backup).getOrThrow()
        val ms = System.currentTimeMillis() - t0
        println("STRESS ${sets.size} sets, ${text.length / 1_000_000} MB, $ms ms")
        assertEquals(sets.size, repo.dao.allSets().size)
        assertTrue("took $ms ms", ms < 60_000)
    }
}

/** On its own, since the settings file is opened once per process. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = ["stress.settings"])
class StressSettingsFileTest {
    @Test
    fun aDamagedSettingsFileDoesNotBreakTheAppForGood() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.filesDir, "datastore").mkdirs()
        File(context.filesDir, "datastore/settings.preferences_pb").writeBytes(ByteArray(500) { (it * 37 + 11).toByte() })
        val s = SettingsRepository(context)
        runBlocking {
            assertEquals(90, s.current().restSeconds)
            val r = runCatching { s.update { it.copy(restSeconds = 120) } }
            assertTrue("changing any setting: ${r.exceptionOrNull()}", r.isSuccess)
            assertEquals(120, s.current().restSeconds)
        }
    }
}
