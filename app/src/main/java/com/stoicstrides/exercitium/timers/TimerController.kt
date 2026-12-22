package com.stoicstrides.exercitium.timers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import com.stoicstrides.exercitium.domain.WorkoutLogic
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * One countdown (rest, set or custom) and one stopwatch at a time.
 *
 * State is saved on every change, so timers survive the app being closed. The end of a countdown
 * is a system alarm clock, which Samsung and ColorOS deliver even with the screen locked and the
 * app in the background.
 */
class TimerController(
    private val context: Context,
    private val gym: GymRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    val celebrations: Celebrations = Celebrations(),
) {
    private val prefs = context.getSharedPreferences("timers", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val alarms = context.getSystemService(AlarmManager::class.java)
    val notifications = TimerNotifications(context)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    init {
        // Tidy up after a restart: forget countdowns that ended long ago, re-arm ones still running.
        val c = _state.value.countdown
        val end = c?.endAt
        if (c != null && end != null) {
            if (end < clock() - 5_000) save(_state.value.copy(countdown = null)) else schedule(end, c.workoutId)
        }
    }

    // ---- Countdowns ----

    fun startCountdown(
        kind: CountdownKind,
        label: String,
        seconds: Int,
        setId: Long? = null,
        workoutId: Long? = null,
        countInSeconds: Int = 0,
    ) {
        if (seconds <= 0) return
        val now = clock()
        val lead = countInSeconds.coerceAtLeast(0) * 1000L
        val c = Countdown(
            kind, label, seconds * 1000L,
            endAt = now + lead + seconds * 1000L,
            setId = setId,
            workoutId = workoutId,
            startsAt = if (lead > 0) now + lead else null,
        )
        notifications.cancelDone()
        save(_state.value.copy(countdown = c))
        schedule(c.endAt!!, workoutId)
        notifications.showCountdown(c, now)
    }

    /** Starts the rest. [nextSetId] is the set that follows, for going straight into it afterwards. */
    fun startRest(seconds: Int, workoutId: Long?, nextSetId: Long? = null) =
        startCountdown(CountdownKind.REST, "Rest", seconds, setId = nextSetId, workoutId = workoutId)

    /** The person picked a different exercise during the rest: that is what follows now. */
    fun setRestNext(setId: Long?) {
        val c = _state.value.countdown ?: return
        if (c.kind == CountdownKind.REST) save(_state.value.copy(countdown = c.copy(setId = setId)))
    }

    fun addTime(seconds: Int) = updateCountdown { c, now -> TimerMath.addTime(c, seconds * 1000L, now) }

    /** Sets the time left outright, as when the ring is turned. */
    fun setRemaining(seconds: Int) = updateCountdown { c, now -> TimerMath.withRemaining(c, seconds * 1000L, now) }

    fun pauseCountdown() = updateCountdown { c, now -> TimerMath.pause(c, now) }

    fun resumeCountdown() = updateCountdown { c, now -> TimerMath.resume(c, now) }

    fun toggleCountdownPause() {
        val c = _state.value.countdown ?: return
        if (c.running) pauseCountdown() else resumeCountdown()
    }

    fun toggleStopwatchPause() {
        val s = _state.value.stopwatch ?: return
        if (s.running) pauseStopwatch() else resumeStopwatch()
    }

    fun stopCountdown() {
        cancelAlarm()
        notifications.cancelCountdown()
        save(_state.value.copy(countdown = null))
    }

    private fun updateCountdown(change: (Countdown, Long) -> Countdown) {
        val c = _state.value.countdown ?: return
        val now = clock()
        val next = change(c, now)
        save(_state.value.copy(countdown = next))
        val end = next.endAt
        if (end != null) schedule(end, next.workoutId) else cancelAlarm()
        notifications.showCountdown(next, now)
    }

    /**
     * Called when the alarm fires. Alerts, ticks the set for a set timer and, if auto-start is on
     * and sets remain, starts the rest.
     */
    suspend fun onAlarm() {
        val c = _state.value.countdown ?: return
        val end = c.endAt ?: return
        if (end > clock() + 1_500) {
            schedule(end, c.workoutId) // fired early (time added): re-arm
            return
        }
        save(_state.value.copy(countdown = null))
        notifications.cancelCountdown()
        val s = settings.current()
        notifications.showDone(c, s.timerSound)
        val setId = c.setId
        val workoutId = c.workoutId
        if (c.kind == CountdownKind.SET && setId != null) {
            gym.setDone(setId, true)
            gym.newRecord(setId)?.let { (exercise, set) -> celebrations.record(exercise, set) }
            val next = workoutId?.let { nextSet(it, setId) }
            if (s.autoRest && next != null) startRest(s.restSeconds, workoutId, next)
        } else if (c.kind == CountdownKind.REST && s.autoNextSet && setId != null && workoutId != null) {
            startSetTimer(setId, workoutId, s.countInSeconds)
        }
    }

    private suspend fun nextSet(workoutId: Long, after: Long): Long? =
        WorkoutLogic.nextSetToDo(gym.dao.workoutExercises(workoutId), gym.dao.workoutSets(workoutId), after)

    /** Starts timing a set: a countdown for timed exercises, otherwise a count-up stopwatch. */
    suspend fun startSetTimer(setId: Long, workoutId: Long, countInSeconds: Int) {
        val set = gym.dao.set(setId)?.takeIf { !it.isDone } ?: return
        val we = gym.dao.workoutExercise(set.workoutExerciseId) ?: return
        val exercise = gym.dao.exercise(we.exerciseId) ?: return
        if (_state.value.countdown?.kind == CountdownKind.REST) stopCountdown()
        if (exercise.type == com.stoicstrides.exercitium.data.db.ExerciseType.TIME) {
            startCountdown(CountdownKind.SET, exercise.name, set.durationSec ?: 0, set.id, workoutId, countInSeconds)
        } else {
            startStopwatch(set.id, workoutId, countInSeconds)
        }
    }

    // ---- Stopwatch ----

    fun startStopwatch(setId: Long?, workoutId: Long?, countInSeconds: Int = 0) {
        val now = clock()
        val s = Stopwatch(setId = setId, workoutId = workoutId, startedAt = now + countInSeconds.coerceAtLeast(0) * 1000L)
        save(_state.value.copy(stopwatch = s))
        notifications.showStopwatch(s, now)
    }

    fun pauseStopwatch() = updateStopwatch { s, now -> TimerMath.pause(s, now) }

    fun resumeStopwatch() = updateStopwatch { s, now -> TimerMath.resume(s, now) }

    fun cancelStopwatch() {
        notifications.cancelStopwatch()
        save(_state.value.copy(stopwatch = null))
    }

    /**
     * Stops the stopwatch and writes its time into the set it belongs to, less [offsetSeconds]
     * (the moment it takes to put the weight down and pick the phone up). Returns the seconds.
     */
    suspend fun finishStopwatch(offsetSeconds: Int = 0): Int? {
        val s = _state.value.stopwatch ?: return null
        val seconds = ((TimerMath.elapsedMs(s, clock()) / 1000.0).roundToInt() - offsetSeconds).coerceAtLeast(0)
        cancelStopwatch()
        s.setId?.let { id -> gym.editSet(id) { it.copy(durationSec = seconds) } }
        return seconds
    }

    private fun updateStopwatch(change: (Stopwatch, Long) -> Stopwatch) {
        val s = _state.value.stopwatch ?: return
        val now = clock()
        val next = change(s, now)
        save(_state.value.copy(stopwatch = next))
        notifications.showStopwatch(next, now)
    }

    /** Stop pressed on the notification: save the time and leave the reps to be entered in the app. */
    suspend fun stopSetFromNotification() {
        val s = _state.value.stopwatch ?: return
        val setId = s.setId
        val offset = settings.current().stopOffsetSeconds
        finishStopwatch(offset)
        if (setId != null) save(_state.value.copy(askSetId = setId))
    }

    fun clearAsk() {
        if (_state.value.askSetId != null) save(_state.value.copy(askSetId = null))
    }

    // ---- Alarm and storage ----

    private fun schedule(endAt: Long, workoutId: Long?) {
        val op = alarmIntent()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(endAt, TimerNotifications.openApp(context, workoutId)), op)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, op)
        }
    }

    private fun cancelAlarm() = alarms.cancel(alarmIntent())

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        10,
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_ALARM),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun load(): TimerState = prefs.getString(KEY, null)?.let {
        runCatching { json.decodeFromString(TimerState.serializer(), it) }.getOrNull()
    } ?: TimerState()

    @Synchronized
    private fun save(state: TimerState) {
        _state.value = state
        prefs.edit().putString(KEY, json.encodeToString(TimerState.serializer(), state)).commit()
    }

    private companion object {
        const val KEY = "state"
    }
}
