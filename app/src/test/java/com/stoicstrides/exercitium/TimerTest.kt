package com.stoicstrides.exercitium

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.ExerciseType
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import com.stoicstrides.exercitium.timers.Countdown
import com.stoicstrides.exercitium.timers.CountdownKind
import com.stoicstrides.exercitium.timers.Stopwatch
import com.stoicstrides.exercitium.timers.TimerController
import com.stoicstrides.exercitium.timers.TimerMath
import java.time.LocalDate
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
import org.robolectric.shadows.ShadowAlarmManager

class TimerMathTest {
    private val running = Countdown(totalMs = 90_000, endAt = 100_000)

    @Test
    fun remainingAndFraction() {
        assertEquals(90_000, TimerMath.remainingMs(running, 10_000))
        assertEquals(0, TimerMath.remainingMs(running, 200_000))
        assertEquals(0.5f, TimerMath.fractionLeft(running, 55_000), 0.001f)
    }

    @Test
    fun addingAndRemovingTime() {
        val longer = TimerMath.addTime(running, 15_000, 40_000)
        assertEquals(115_000L, longer.endAt)
        assertEquals(105_000L, longer.totalMs)
        val nearlyDone = TimerMath.addTime(running, -15_000, 95_000)
        assertEquals("never below one second left", 96_000L, nearlyDone.endAt)
    }

    @Test
    fun pauseAndResumeKeepTheRemainingTime() {
        val paused = TimerMath.pause(running, 40_000)
        assertNull(paused.endAt)
        assertEquals(60_000, TimerMath.remainingMs(paused, 999_999))
        val resumed = TimerMath.resume(paused, 500_000)
        assertEquals(560_000L, resumed.endAt)
    }

    @Test
    fun stopwatchCountsOnlyRunningTime() {
        var s = Stopwatch(startedAt = 1_000)
        s = TimerMath.pause(s, 11_000)
        assertEquals(10_000, TimerMath.elapsedMs(s, 50_000))
        s = TimerMath.resume(s, 60_000)
        assertEquals(15_000, TimerMath.elapsedMs(s, 65_000))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimerControllerTest {

    private lateinit var context: Context
    private lateinit var db: GymDatabase
    private lateinit var repo: GymRepository
    private lateinit var timers: TimerController
    private var now = 1_765_000_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).allowMainThreadQueries().build()
        repo = GymRepository(db, { now }, { LocalDate.of(2026, 12, 7) })
        timers = TimerController(context, repo, SettingsRepository(context), { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun nextAlarmAt(): Long? = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime

    @Test
    fun countdownSchedulesASystemAlarmAndStoppingCancelsIt() {
        timers.startRest(90, null)
        assertEquals(now + 90_000, nextAlarmAt())
        timers.addTime(15)
        assertEquals(now + 105_000, nextAlarmAt())
        timers.pauseCountdown()
        assertNull(nextAlarmAt())
        timers.resumeCountdown()
        assertNotNull(nextAlarmAt())
        timers.stopCountdown()
        assertNull(nextAlarmAt())
        assertNull(timers.state.value.countdown)
    }

    @Test
    fun timerStateSurvivesTheAppRestarting() {
        timers.startRest(60, 7)
        val reborn = TimerController(context, repo, SettingsRepository(context), { now + 1_000 })
        assertEquals(timers.state.value.countdown, reborn.state.value.countdown)
    }

    @Test
    fun earlyAlarmIsIgnoredAndReArmed() = runBlocking {
        timers.startRest(60, null)
        timers.onAlarm()
        assertNotNull(timers.state.value.countdown)
        assertEquals(now + 60_000, nextAlarmAt())
    }

    @Test
    fun setTimerTicksTheSetThenStartsRest() = runBlocking {
        val plank = repo.createExercise(Exercise(name = "Plank", type = ExerciseType.TIME))
        val routine = repo.createRoutine("Core")
        repo.addToRoutine(routine, plank)
        val w = repo.startWorkout(routine, 20.0)
        val sets = repo.dao.workoutSets(w)
        val first = sets.first()

        timers.startCountdown(CountdownKind.SET, "Plank", first.durationSec!!, first.id, w)
        now += first.durationSec!! * 1000L
        timers.onAlarm()

        assertTrue(repo.dao.set(first.id)!!.isDone)
        val rest = timers.state.value.countdown!!
        assertEquals(CountdownKind.REST, rest.kind)
        assertEquals(now + 90_000, rest.endAt)
    }

    @Test
    fun noRestAfterTheLastSet() = runBlocking {
        val plank = repo.createExercise(Exercise(name = "Plank", type = ExerciseType.TIME))
        val w = repo.startWorkout(null, 20.0)
        repo.addExerciseToWorkout(w, plank, 20.0)
        val sets = repo.dao.workoutSets(w)
        sets.dropLast(1).forEach { repo.setDone(it.id, true) }
        val last = sets.last()

        timers.startCountdown(CountdownKind.SET, "Plank", 30, last.id, w)
        now += 30_000
        timers.onAlarm()
        assertTrue(repo.dao.set(last.id)!!.isDone)
        assertNull(timers.state.value.countdown)
    }

    @Test
    fun stopwatchWritesItsTimeIntoTheSet() = runBlocking {
        val run = repo.createExercise(Exercise(name = "Run", type = ExerciseType.DISTANCE_TIME))
        val w = repo.startWorkout(null, 20.0)
        repo.addExerciseToWorkout(w, run, 20.0)
        val set = repo.dao.workoutSets(w).first()

        timers.startStopwatch(set.id, w)
        now += 600_000
        timers.pauseStopwatch()
        now += 120_000
        timers.resumeStopwatch()
        now += 30_400
        assertEquals(630, timers.finishStopwatch())
        assertEquals(630, repo.dao.set(set.id)!!.durationSec)
        assertFalse(timers.state.value.stopwatch != null)
    }
}
