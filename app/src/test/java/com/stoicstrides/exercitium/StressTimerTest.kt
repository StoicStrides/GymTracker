package com.stoicstrides.exercitium

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.settings.AppSettings
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import com.stoicstrides.exercitium.domain.FocusStep
import com.stoicstrides.exercitium.domain.SetInfo
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.TimerController
import com.stoicstrides.exercitium.timers.TimerMath
import com.stoicstrides.exercitium.ui.WorkoutViewModel
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** Storage full, as SQLite sees it: the file can't grow by even a page. */
internal fun GymDatabase.fillStorage() {
    val w = openHelper.writableDatabase
    // Inside a transaction, so it's the connection that writes.
    w.beginTransaction()
    try {
        val pages = w.query("PRAGMA page_count").use { it.moveToFirst(); it.getLong(0) }
        w.query("PRAGMA max_page_count = $pages").use { it.moveToFirst() }
        w.setTransactionSuccessful()
    } finally {
        w.endTransaction()
    }
}

/** Tries to make timers go quiet, lose a set or never end. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StressTimerTest {
    private lateinit var context: Context
    private lateinit var db: GymDatabase
    private lateinit var repo: GymRepository
    private lateinit var settings: SettingsRepository
    private lateinit var timers: TimerController
    private var now = 1_765_000_000_000L
    private val seen get() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.map { it.extras.getCharSequence("android.title").toString() }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        db = Room.databaseBuilder(context, GymDatabase::class.java, "timers.db").allowMainThreadQueries().build()
        repo = GymRepository(db, { now }, { LocalDate.of(2026, 12, 7) })
        settings = SettingsRepository(context)
        timers = fresh()
    }

    @After
    fun tearDown() = db.close()

    /** What a new process gets: the same saved timers, nothing in memory. */
    private fun fresh() = TimerController(context, repo, settings, { now })

    private suspend fun workout(type: ExerciseType, seconds: Int? = null): Pair<Long, Long> {
        val e = repo.createExercise(Exercise(name = if (type == ExerciseType.TIME) "Plank" else "Chest press", type = type))
        val routine = repo.createRoutine("Push day")
        repo.addToRoutine(routine, e)
        val w = repo.startWorkout(routine, 32.0)
        val set = repo.dao.workoutSets(w).first().id
        if (seconds != null) repo.editSet(set) { it.copy(durationSec = seconds) }
        return w to set
    }

    // ---------------------------------------------------------------- Alerts

    @Test
    fun aRestStillAlertsWhenTheAlarmWakesTheAppSixSecondsLate() = runBlocking {
        timers.startRest(90, 1)
        now += 96_000
        fresh().onAlarm()
        assertTrue("shown: $seen", "Rest over" in seen)
    }

    @Test
    fun aRestAlertsWhenTheAlarmWakesTheAppOnTime() = runBlocking {
        timers.startRest(90, 1)
        now += 90_500
        fresh().onAlarm()
        assertTrue("shown: $seen", "Rest over" in seen)
    }

    @Test
    fun aFinishedHoldIsKeptWhenTheAlarmComesLate() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        timers.startSetTimer(set, w, 0)
        now += 66_000
        fresh().onAlarm()
        assertTrue("the plank was done but isn't ticked", repo.dao.set(set)!!.isDone)
    }

    @Test
    fun aHoldThatEndedWhileThePhoneWasOffIsNotForgottenInSilence() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        timers.startSetTimer(set, w, 0)
        now += 10 * 60_000 // no alarm came: the phone restarted
        val after = fresh()
        val told = repo.dao.set(set)!!.isDone || after.state.value.askSetId == set || after.state.value.countdown != null
        assertTrue("nothing says the plank ever happened", told)
    }

    @Test
    fun theTimerNotificationComesBackWithTheTimer() = runBlocking {
        timers.startRest(90, 1)
        context.getSystemService(NotificationManager::class.java).cancelAll() // restarted, or force stopped
        now += 10_000
        val again = fresh()
        assertTrue(again.state.value.countdown != null)
        assertTrue("the rest is running with no notification", seen.isNotEmpty())
    }

    // ---------------------------------------------------------------- The notification's buttons

    @Test
    fun stopOnTheNotificationKeepsAHoldLikeStopInTheApp() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        timers.startSetTimer(set, w, 0)
        now += 45_000
        timers.stopCountdown() // what TimerReceiver does for the notification's Stop
        val s = repo.dao.set(set)!!
        assertTrue("held 45 s, saved ${s.durationSec} s, ticked=${s.isDone}, asks=${timers.state.value.askSetId}", s.isDone || timers.state.value.askSetId == set)
    }

    // ---------------------------------------------------------------- The clock

    @Test
    fun aRestEndsOnTimeWhenTheClockIsPutBack() {
        timers.startRest(90, 1)
        now += 10_000
        now -= 60 * 60_000 // the phone corrects its clock
        now += 85_000 // 95 real seconds since it began
        val left = timers.state.value.countdown?.let { TimerMath.remainingMs(it, now) } ?: 0
        val alarm = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.minus(now)
        assertEquals("time left; the alarm is ${alarm?.div(60_000)} min away", 0L, left)
    }

    @Test
    fun aSetIsNotAnHourLongBecauseTheClockChanged() = runBlocking {
        val (w, set) = workout(ExerciseType.WEIGHT_REPS)
        timers.startStopwatch(set, w)
        now += 20_000
        now += 60 * 60_000 // clock put forward
        now += 10_000
        assertEquals(30, timers.finishStopwatch(0))
    }

    // ---------------------------------------------------------------- Two things at once

    @Test
    fun twoThreadsNeverLoseAChange() {
        timers.startRest(90, 1)
        val go = CountDownLatch(1)
        val a = thread { go.await(); repeat(400) { timers.addTime(15) } }
        val b = thread { go.await(); repeat(400) { timers.startStopwatch(5, 1); timers.cancelStopwatch() } }
        go.countDown(); a.join(); b.join()
        assertEquals("every +15 counts", 90 + 400 * 15, (timers.state.value.countdown!!.totalMs / 1000).toInt())
        assertNull("the cancelled stopwatch stays cancelled", timers.state.value.stopwatch)
    }

    // ---------------------------------------------------------------- Storage full

    @Test
    fun aHoldThatEndsWithStorageFullIsNotLost() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        // Use up the spare room in the file, then stop it growing.
        db.fillStorage()
        var spare = 0
        while (spare < 2000 && runCatching { repo.createExercise(Exercise(name = "x".repeat(900))) }.isSuccess) spare++
        timers.startSetTimer(set, w, 0)
        now += 60_000
        val threw = runCatching { timers.onAlarm() }.exceptionOrNull()
        val s = repo.dao.set(set)!!
        println("STRESS full storage: alarm threw $threw, ticked=${s.isDone}, timer=${timers.state.value.countdown}")
        assertTrue("the alarm threw $threw, which closes the app", threw == null)
    }

    // ---------------------------------------------------------------- Coming back

    /** Keeps the main thread turning until [done], as it does on a phone. */
    private fun pump(ms: Long = 5_000, done: () -> Boolean): Boolean {
        val until = System.currentTimeMillis() + ms
        while (!done() && System.currentTimeMillis() < until) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        return done()
    }

    @Test
    fun howManyRepsIsStillAskedAfterAndroidClosesTheApp() {
        val (w, set) = runBlocking { workout(ExerciseType.WEIGHT_REPS) }
        val background = CoroutineScope(Dispatchers.Default)
        var step: FocusStep? = null
        val vm = WorkoutViewModel(repo, w, timers, MutableStateFlow(AppSettings()))
        val job = background.launch { vm.focus.collect { step = it } }
        assertTrue("starts by asking which exercise, not $step", pump { step is FocusStep.PickExercise })
        val info = runBlocking { SetInfo(repo.dao.observeWorkoutExercises(w).first().first(), repo.dao.set(set)!!, 1, 3) }
        vm.startSet(info, AppSettings(countInSeconds = 0))
        assertTrue(pump { step is FocusStep.Running })
        now += 30_000
        vm.stopSet(info, AppSettings())
        assertTrue("asks for the reps", pump { step is FocusStep.Ask })
        job.cancel()

        // Android closes the app while it's in a pocket; the person opens it again.
        var later: FocusStep? = null
        val again = WorkoutViewModel(repo, w, fresh(), MutableStateFlow(AppSettings()))
        val job2 = background.launch { again.focus.collect { later = it } }
        assertTrue(pump { later != null })
        job2.cancel()
        assertTrue("after a restart it shows ${later?.javaClass?.simpleName} instead of asking for the reps", later is FocusStep.Ask)
    }

    @Test
    fun timersStopWhenTheirWorkoutEnds() = runBlocking {
        val (w, set) = workout(ExerciseType.WEIGHT_REPS)
        val vm = WorkoutViewModel(repo, w, timers, MutableStateFlow(AppSettings()))
        repo.setDone(set, true)
        timers.startRest(90, w)
        timers.startStopwatch(repo.dao.workoutSets(w)[1].id, w)
        var finished = false
        vm.finish { finished = true }
        val until = System.currentTimeMillis() + 5_000
        while (!finished && System.currentTimeMillis() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5) }
        assertTrue(finished)
        assertEquals("still running after the workout is finished", listOf<Any?>(null, null), timers.state.value.let { listOf(it.countdown?.label, it.stopwatch?.let { "stopwatch" }) })
    }

    @Test
    fun deletingTheSetBeingTimedStopsItsTimer() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        val vm = WorkoutViewModel(repo, w, timers, MutableStateFlow(AppSettings()))
        timers.startSetTimer(set, w, 0)
        var gone = false
        vm.deleteSet(set) { gone = true }
        val until = System.currentTimeMillis() + 5_000
        while (!gone && System.currentTimeMillis() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5) }
        assertTrue(gone)
        assertNull("a timer for a set that no longer exists", timers.state.value.countdown)
    }

    @Test
    fun aZeroLengthHoldIsNeverSavedAsDone() = runBlocking {
        // Stop tapped a second after a plank starts, with 2 s taken off for putting the phone down.
        val (w, set) = workout(ExerciseType.TIME, 60)
        val vm = WorkoutViewModel(repo, w, timers, MutableStateFlow(AppSettings()))
        val rows = repo.dao.observeWorkoutExercises(w).first()
        val info = SetInfo(rows.first(), repo.dao.set(set)!!, 1, 3)
        val realNow = System.currentTimeMillis()
        now = realNow // stopSet reads the phone's own clock
        vm.startSet(info, AppSettings(countInSeconds = 0))
        vm.stopSet(info, AppSettings())
        val until = System.currentTimeMillis() + 2_000
        while (System.currentTimeMillis() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }
        val s = repo.dao.set(set)!!
        assertTrue("saved as done with ${s.durationSec} s", !s.isDone || s.durationSec!! > 0)
    }

    @Test
    fun startWorksEvenWhenLastTimeWasZeroSeconds() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 0)
        timers.startSetTimer(set, w, 0)
        assertTrue("START did nothing at all", timers.state.value.countdown != null || timers.state.value.stopwatch != null)
    }

    @Test
    fun aCorruptTimerFileIsSurvived() {
        context.getSharedPreferences("timers", Context.MODE_PRIVATE).edit().putString("state", "{\"countdown\":{\"kind\":\"NOPE\",\"endAt\":\"soon\"").commit()
        assertNull(fresh().state.value.countdown)
        assertEquals(CountdownKind.CUSTOM, com.stoicstrides.exercitium.timers.Countdown().kind)
    }
}
