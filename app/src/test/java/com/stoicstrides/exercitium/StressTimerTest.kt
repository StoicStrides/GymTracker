package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.settings.CandyPattern
import com.stoicstrides.exercitium.data.settings.ReadyTheme
import com.stoicstrides.exercitium.data.settings.CelebrationStyle
import com.stoicstrides.exercitium.data.settings.ThemeFamily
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

    @Test
    fun glassAndCelebrationsAreRemembered() = runBlocking {
        settings.update { it.copy(themeFamily = ThemeFamily.ABYSS, glass = true).withPbStyle(CelebrationStyle.BUBBLES).withFinishStyle(CelebrationStyle.OFF) }
        settings.update { it.copy(themeFamily = ThemeFamily.RIBBON).withFinishStyle(CelebrationStyle.HEART_BURST) }
        val back = SettingsRepository(context).current()
        assertTrue(back.glass)
        assertEquals(CelebrationStyle.HEART_BURST, back.finishStyle())
        assertEquals(CelebrationStyle.BIG_BOW, back.pbStyle())
        assertEquals(CelebrationStyle.BUBBLES to CelebrationStyle.OFF, back.copy(themeFamily = ThemeFamily.ABYSS).let { it.pbStyle() to it.finishStyle() })
    }

    @Test
    fun readyThemesNamesAndPatternsAreRemembered() = runBlocking {
        val hers = mapOf("CANDY_PINK.DARK.ACCENT" to "#FF430F")
        settings.update { it.wearing(ThemeFamily.CANDY_PINK).copy(colorOverrides = hers, candyPattern = CandyPattern.BOWS).withThemeName("  Bubblegum \n") }
        settings.update { it.wearing(ReadyTheme.LAVA).withThemeName("Volcano").withPattern(CandyPattern.HEARTS) }
        val back = SettingsRepository(context).current()
        assertEquals(ReadyTheme.LAVA, back.ready)
        assertEquals("Volcano", back.themeName)
        assertEquals(CandyPattern.HEARTS, back.pattern())
        assertTrue(back.isDark(false))
        // Candy pink is just as it was left.
        val candy = back.wearing(ThemeFamily.CANDY_PINK)
        assertEquals("Bubblegum", candy.themeName)
        assertEquals(CandyPattern.BOWS, candy.pattern())
        assertEquals(hers, candy.colorOverrides)
        assertEquals("Alien", back.wearing(ReadyTheme.ALIEN).themeName)
        val file = com.stoicstrides.exercitium.data.settings.AppSettings.serializer()
        assertEquals(back, kotlinx.serialization.json.Json.decodeFromString(file, kotlinx.serialization.json.Json.encodeToString(file, back)))
        assertEquals("Lava", back.withThemeName(" ").themeName)
        assertEquals(24, back.withThemeName("x".repeat(80)).themeName.length)
        settings.update { it.wearing(ThemeFamily.DARK_ACADEMIA) }
        assertEquals(null, SettingsRepository(context).current().ready)
    }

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
        assertTrue("nothing says the plank ever happened", pump { runBlocking { repo.dao.set(set)!!.isDone } })
        assertNull("and no rest from ten minutes ago", after.state.value.countdown)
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
        timers.stopCountdownFromNotification() // what TimerReceiver does for the notification's Stop
        val s = repo.dao.set(set)!!
        assertEquals("less the 2 s for reaching the phone", 43, s.durationSec)
        assertEquals("the rest follows, as in the app", CountdownKind.REST, timers.state.value.countdown?.kind)
        assertTrue("held 45 s, saved ${s.durationSec} s, ticked=${s.isDone}, asks=${timers.state.value.askSetId}", s.isDone || timers.state.value.askSetId == set)
    }

    // ---------------------------------------------------------------- The clock

    /** Real time: [now] is what the phone's clock says, [up] can't be changed by anybody. */
    private var up = 500_000L
    private fun pass(ms: Long) { now += ms; up += ms }
    private fun following() = TimerController(context, repo, settings, { now }, sinceBoot = { up })

    @Test
    fun aRestEndsOnTimeWhenTheClockIsPutBack() = runBlocking {
        val t = following()
        t.startRest(90, 1)
        pass(10_000)
        now -= 60 * 60_000
        t.followClock() // Android says the clock has changed
        val alarm = context.getSystemService(AlarmManager::class.java).nextAlarmClock!!.triggerTime - now
        assertEquals("the alarm moves with it", 80_000, alarm)
        pass(80_000)
        t.onAlarm()
        assertTrue("shown: $seen", "Rest over" in seen)
    }

    @Test
    fun aSetIsNotAnHourLongBecauseTheClockChanged() = runBlocking {
        val (w, set) = workout(ExerciseType.WEIGHT_REPS)
        val t = following()
        t.startStopwatch(set, w)
        pass(20_000)
        now += 60 * 60_000
        t.followClock()
        pass(10_000)
        assertEquals(30, t.finishStopwatch(0))
    }

    @Test
    fun aNewTimerRightAfterTheClockChangesIsNotMovedTwice() {
        val t = following()
        t.startRest(90, 1)
        now += 60 * 60_000
        t.startRest(60, 1) // before Android's message about the clock arrives
        t.followClock()
        assertEquals(60_000, TimerMath.remainingMs(t.state.value.countdown!!, now))
    }

    @Test
    fun aRestartOfThePhoneIsNotMistakenForAClockChange() {
        val t = following()
        t.startRest(300, 1)
        val end = t.state.value.countdown!!.endAt
        android.provider.Settings.Global.putInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 7)
        now += 60_000
        up = 20_000
        following().followClock()
        val again = following()
        again.followClock()
        assertEquals(end, again.state.value.countdown!!.endAt)
        assertEquals("and its alarm is set again", end, context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime)
    }

    @Test
    fun aTimerFromTheVersionBeforeAlsoFollowsTheClock() {
        timers.startRest(300, 1) // saved without a note of the clock
        val t = following()
        pass(10_000)
        now += 60 * 60_000
        t.followClock()
        assertEquals(290_000, TimerMath.remainingMs(t.state.value.countdown!!, now))
    }

    @Test
    fun smallCorrectionsToTheClockChangeNothing() {
        val t = following()
        t.startRest(90, 1)
        val end = t.state.value.countdown!!.endAt
        now += 900
        t.followClock()
        assertEquals(end, t.state.value.countdown!!.endAt)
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
    fun aHoldThatEndsWithStorageFullIsSavedOnceThereIsRoom() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        timers.startSetTimer(set, w, 0)
        // Every write to the sets fails, just as it does on a full phone.
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER full BEFORE UPDATE ON sets BEGIN SELECT RAISE(ABORT, 'database or disk is full'); END")
        now += 60_000
        timers.onAlarm() // must not throw: that closes the app
        assertTrue("shown: $seen", "Set done" in seen)
        assertTrue("it holds on to the plank", timers.state.value.countdown?.setId == set)
        assertTrue(com.stoicstrides.exercitium.data.StorageTrouble.message.value!!.contains("storage is full"))
        context.getSystemService(NotificationManager::class.java).cancelAll()
        now += 60_000
        timers.onAlarm()
        assertTrue("one alert is enough: $seen", "Set done" !in seen)
        sql.execSQL("DROP TRIGGER full")
        now += 60_000
        timers.onAlarm()
        assertTrue("saved once there's room", repo.dao.set(set)!!.isDone)
        com.stoicstrides.exercitium.data.StorageTrouble.clear()
    }

    @Test
    fun theAlarmAndTheAppStartingNeverFinishATimerTwice() = runBlocking {
        val (w, set) = workout(ExerciseType.TIME, 60)
        timers.startSetTimer(set, w, 0)
        now += 61_000
        val t = fresh() // starts finishing it by itself
        repeat(5) { t.onAlarm() }
        val rest = t.state.value.countdown!!
        assertEquals("one rest, less the second it was late", now + 89_000, rest.endAt)
        assertEquals(1, repo.dao.workoutSets(w).count { it.isDone })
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
    fun deletingAnOldWorkoutLeavesTodaysQuestionAlone() {
        val (old, _) = runBlocking { workout(ExerciseType.TIME, 60).also { repo.finishWorkout(it.first) } }
        val (today, set) = runBlocking { workout(ExerciseType.WEIGHT_REPS) }
        timers.startStopwatch(set, today)
        runBlocking { timers.finishStopwatch(ask = true) }
        var gone = false
        WorkoutViewModel(repo, old, timers, MutableStateFlow(AppSettings())).delete { gone = true }
        assertTrue(pump { gone })
        assertEquals("today's set is still waiting for its reps", set, timers.state.value.askSetId)
    }

    @Test
    fun aPlankFinishedLateIsTickedAsOfWhenItEnded() {
        val (w, set) = runBlocking { workout(ExerciseType.TIME, 60) }
        runBlocking { timers.startSetTimer(set, w, 0) }
        val end = timers.state.value.countdown!!.endAt!!
        now += 2 * 86_400_000L // the phone died, and is charged again two days later
        fresh()
        assertTrue(pump { runBlocking { repo.dao.set(set)!!.isDone } })
        assertEquals("not two days later, which would make the old workout look like today's", end, runBlocking { repo.dao.set(set)!!.completedAt })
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
        assertTrue("a timer for a set that no longer exists", pump { timers.state.value.countdown == null })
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
        assertTrue(pump { timers.state.value.countdown != null })
        vm.stopSet(info, AppSettings())
        val until = System.currentTimeMillis() + 2_000
        while (System.currentTimeMillis() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }
        val s = repo.dao.set(set)!!
        assertTrue("saved as done with ${s.durationSec} s", !s.isDone)
        assertEquals("its own time is left as it was", 60, s.durationSec)
        assertNull(timers.state.value.countdown)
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
