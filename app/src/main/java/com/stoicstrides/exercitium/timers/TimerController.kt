package com.stoicstrides.exercitium.timers

import android.provider.Settings
import com.stoicstrides.exercitium.data.StorageTrouble
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** Time since the phone started, which nobody can change. Without it, clock changes aren't followed. */
    private val sinceBoot: (() -> Long)? = null,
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + StorageTrouble.handler)

    /** One at a time, so the alarm and the app starting up never both finish the same timer. */
    private val finishing = Mutex()

    init {
        // A timer started before the app kept note of the clock: note it now.
        if (sinceBoot != null && _state.value.let { it.clockLead == null && (it.countdown != null || it.stopwatch != null) }) {
            change { it.copy(clockLead = clock() - sinceBoot.invoke(), boot = bootCount()) }
        }
        // After a restart: set the alarm and notification again, or finish what ended meanwhile.
        val t = _state.value
        val end = t.countdown?.endAt
        if (end != null && end <= clock() + EARLY_MS) {
            scope.launch { onAlarm() }
        } else {
            if (end != null) schedule(end, t.countdown.workoutId)
            t.countdown?.let { notifications.showCountdown(it, clock()) }
        }
        t.stopwatch?.let { notifications.showStopwatch(it, clock()) }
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
        followClock()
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
        change { it.copy(countdown = c) }
        schedule(c.endAt!!, workoutId)
        notifications.showCountdown(c, now)
    }

    /** Starts the rest. [nextSetId] is the set that follows, for going straight into it afterwards. */
    fun startRest(seconds: Int, workoutId: Long?, nextSetId: Long? = null) =
        startCountdown(CountdownKind.REST, "Rest", seconds, setId = nextSetId, workoutId = workoutId)

    /** The person picked a different exercise during the rest: that is what follows now. */
    fun setRestNext(setId: Long?) {
        change { t -> if (t.countdown?.kind == CountdownKind.REST) t.copy(countdown = t.countdown.copy(setId = setId)) else t }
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
        change { it.copy(countdown = null) }
    }

    /** Ends the timers that belong to a workout which has been finished or thrown away. */
    suspend fun stopFor(workoutId: Long) {
        val t = _state.value
        if (t.countdown?.workoutId == workoutId && t.countdown.kind != CountdownKind.CUSTOM) stopCountdown()
        if (t.stopwatch?.workoutId == workoutId && t.stopwatch.setId != null) cancelStopwatch()
        forgetMissingSets()
    }

    /** Everything stops: the workouts they belonged to have been replaced. */
    fun stopAll() {
        stopCountdown()
        cancelStopwatch()
        clearAsk()
    }

    /** Ends a timer whose set is no longer there. */
    suspend fun forgetMissingSets() {
        val t = _state.value
        t.countdown?.setId?.let { if (t.countdown.kind == CountdownKind.SET && gym.dao.set(it) == null) stopCountdown() }
        t.stopwatch?.setId?.let { if (gym.dao.set(it) == null) cancelStopwatch() }
        t.askSetId?.let { if (gym.dao.set(it) == null) clearAsk() }
    }

    private fun updateCountdown(how: (Countdown, Long) -> Countdown) {
        val now = clock()
        val next = change { t -> t.copy(countdown = t.countdown?.let { how(it, now) }) }.countdown ?: return
        val end = next.endAt
        if (end != null) schedule(end, next.workoutId) else cancelAlarm()
        notifications.showCountdown(next, now)
    }

    /**
     * Called when the alarm fires, and when the app starts and finds a timer already over. Alerts,
     * ticks the set for a set timer and, if auto-start is on and sets remain, starts the rest.
     */
    suspend fun onAlarm() = finishing.withLock {
        followClock()
        val c = _state.value.countdown ?: return@withLock
        val end = c.endAt ?: return@withLock
        val lateSec = (clock() - end) / 1000
        if (lateSec < 0 && end > clock() + EARLY_MS) {
            schedule(end, c.workoutId) // fired early (time added): re-arm
            return@withLock
        }
        // Take it, unless it was changed in this very moment.
        var mine = false
        change { t -> if (t.countdown == c) t.copy(countdown = null).also { mine = true } else t }
        if (!mine) return@withLock
        notifications.cancelCountdown()
        val s = settings.current()
        // Long over (the phone was off): an alert now would only confuse.
        if (!c.alerted && lateSec < STALE_SEC) notifications.showDone(c, s.timerSound)
        val setId = c.setId
        val workoutId = c.workoutId
        if (c.kind == CountdownKind.SET && setId != null) {
            try {
                tickAndRest(setId, workoutId, s, lateSec.coerceAtLeast(0))
            } catch (e: Exception) {
                if (!StorageTrouble.isStorage(e)) throw e
                // No room to save it. Hold on to the timer and try again each minute.
                StorageTrouble.report(e)
                change { t -> if (t.countdown == null) t.copy(countdown = c.copy(alerted = true)) else t }
                schedule(clock() + RETRY_MS, workoutId)
            }
        } else if (c.kind == CountdownKind.REST && s.autoNextSet && setId != null && workoutId != null && lateSec < 10) {
            startSetTimer(setId, workoutId, s.countInSeconds)
        }
    }

    /** Ticks a timed set, celebrates a record and starts the rest, less however late it is. */
    private suspend fun tickAndRest(setId: Long, workoutId: Long?, s: AppSettings, lateSec: Long = 0) {
        // As of when it ended, which matters if the phone was off for days in between.
        gym.setDone(setId, true, at = clock() - lateSec * 1000L)
        gym.newRecord(setId)?.let { (exercise, set) -> celebrations.record(exercise, set) }
        val next = workoutId?.let { nextSet(it, setId) }
        if (s.autoRest && next != null && lateSec < s.restSeconds) startRest(s.restSeconds - lateSec.toInt(), workoutId, next)
    }

    /**
     * Stops a hold early. Returns the seconds held, less [offsetSeconds]; null if that leaves
     * nothing, in which case it's as if it never started.
     */
    fun stopHold(offsetSeconds: Int): Int? {
        val c = _state.value.countdown?.takeIf { it.kind == CountdownKind.SET } ?: return null
        val held = ((c.totalMs - TimerMath.remainingMs(c, clock())) / 1000).toInt() - offsetSeconds
        stopCountdown()
        return held.takeIf { it > 0 }
    }

    /** Stop or Skip on the countdown's notification. A hold keeps the time held, as Stop does in the app. */
    suspend fun stopCountdownFromNotification() {
        val c = _state.value.countdown ?: return
        val setId = c.setId
        if (c.kind != CountdownKind.SET || setId == null) return stopCountdown()
        val s = settings.current()
        val held = stopHold(s.stopOffsetSeconds) ?: return
        gym.editSet(setId) { it.copy(durationSec = held) }
        tickAndRest(setId, c.workoutId, s)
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
            startCountdown(CountdownKind.SET, exercise.name, holdSeconds(set), set.id, workoutId, countInSeconds)
        } else {
            startStopwatch(set.id, workoutId, countInSeconds)
        }
    }

    /** How long to hold. Nought seconds can't be counted down, so it becomes the usual 30. */
    private suspend fun holdSeconds(set: WorkoutSet): Int = set.durationSec?.takeIf { it > 0 } ?: USUAL_HOLD_SEC.also { usual ->
        gym.editSet(set.id) { it.copy(durationSec = usual) }
    }

    // ---- Stopwatch ----

    fun startStopwatch(setId: Long?, workoutId: Long?, countInSeconds: Int = 0) {
        followClock()
        val now = clock()
        val s = Stopwatch(setId = setId, workoutId = workoutId, startedAt = now + countInSeconds.coerceAtLeast(0) * 1000L)
        change { it.copy(stopwatch = s) }
        notifications.showStopwatch(s, now)
    }

    fun pauseStopwatch() = updateStopwatch { s, now -> TimerMath.pause(s, now) }

    fun resumeStopwatch() = updateStopwatch { s, now -> TimerMath.resume(s, now) }

    fun cancelStopwatch() {
        notifications.cancelStopwatch()
        change { it.copy(stopwatch = null) }
    }

    /**
     * Stops the stopwatch and writes its time into the set it belongs to, less [offsetSeconds]
     * (the moment it takes to put the weight down and pick the phone up). With [ask], the reps are
     * asked for next, even if the app is closed first. Returns the seconds.
     */
    suspend fun finishStopwatch(offsetSeconds: Int = 0, ask: Boolean = false): Int? {
        val s = _state.value.stopwatch ?: return null
        val seconds = ((TimerMath.elapsedMs(s, clock()) / 1000.0).roundToInt() - offsetSeconds).coerceAtLeast(0)
        s.setId?.let { id -> gym.editSet(id) { it.copy(durationSec = seconds) } }
        notifications.cancelStopwatch()
        change { it.copy(stopwatch = null, askSetId = if (ask) s.setId else it.askSetId) }
        return seconds
    }

    private fun updateStopwatch(how: (Stopwatch, Long) -> Stopwatch) {
        val now = clock()
        val next = change { t -> t.copy(stopwatch = t.stopwatch?.let { how(it, now) }) }.stopwatch ?: return
        notifications.showStopwatch(next, now)
    }

    /** Stop pressed on the notification: save the time and leave the reps to be entered in the app. */
    suspend fun stopSetFromNotification() {
        finishStopwatch(settings.current().stopOffsetSeconds, ask = true)
    }

    /** Asks for a set's reps, until they're saved or thrown away. */
    fun ask(setId: Long) {
        change { it.copy(askSetId = setId) }
    }

    fun clearAsk() {
        change { it.copy(askSetId = null) }
    }

    // ---- The phone's clock ----

    /** If somebody has changed the clock, moves the timers along with it, so they still end on time. */
    fun followClock() {
        val up = sinceBoot ?: return
        val lead = clock() - up()
        val boot = bootCount()
        val t = _state.value
        val by = lead - (t.clockLead ?: return)
        if (t.boot != boot || kotlin.math.abs(by) < 2_000) return
        val moved = change { TimerMath.shift(it, by).copy(clockLead = lead) }
        moved.countdown?.let { c ->
            c.endAt?.let { schedule(it, c.workoutId) }
            notifications.showCountdown(c, clock())
        }
        moved.stopwatch?.let { notifications.showStopwatch(it, clock()) }
    }

    private fun bootCount() = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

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

    /** The only way the timers change, so two changes at the same moment both count. */
    @Synchronized
    private fun change(how: (TimerState) -> TimerState): TimerState {
        val before = _state.value
        var next = how(before)
        if (next == before) return before
        // Note the clock whenever a timer starts from nothing, to compare with later.
        val idle = before.countdown == null && before.stopwatch == null
        if (sinceBoot != null && (idle || next.clockLead == null)) next = next.copy(clockLead = clock() - sinceBoot.invoke(), boot = bootCount())
        _state.value = next
        prefs.edit().putString(KEY, json.encodeToString(TimerState.serializer(), next)).commit()
        return next
    }

    private companion object {
        const val KEY = "state"

        /** Alarms can come a touch early; closer than this counts as over. */
        const val EARLY_MS = 1_500L

        /** Past this, a timer that ended while the phone was off is finished without an alert. */
        const val STALE_SEC = 10 * 60
        const val RETRY_MS = 60_000L
        const val USUAL_HOLD_SEC = 30
    }
}
