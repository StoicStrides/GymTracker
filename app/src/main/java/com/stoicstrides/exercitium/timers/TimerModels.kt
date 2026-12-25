package com.stoicstrides.exercitium.timers

import kotlin.math.max
import kotlinx.serialization.Serializable

enum class CountdownKind { REST, SET, CUSTOM }

/**
 * A countdown. Running when [endAt] is set (wall-clock millis); paused when [remainingMs] is set.
 * Wall-clock times let the system alarm fire at the right moment even if the app is killed.
 */
@Serializable
data class Countdown(
    val kind: CountdownKind = CountdownKind.CUSTOM,
    val label: String = "",
    val totalMs: Long = 0,
    val endAt: Long? = null,
    val remainingMs: Long? = null,
    /** For a set timer: the set. For a rest: the set that comes next. */
    val setId: Long? = null,
    val workoutId: Long? = null,
    /** When a count-in is used, the moment the real timing starts. */
    val startsAt: Long? = null,
    /** It has ended and said so, but its set couldn't be saved yet. */
    val alerted: Boolean = false,
) {
    val running: Boolean get() = endAt != null
}

/** A count-up stopwatch, optionally tied to a set whose time it fills in. */
@Serializable
data class Stopwatch(
    val setId: Long? = null,
    val workoutId: Long? = null,
    val startedAt: Long? = null,
    val accumulatedMs: Long = 0,
) {
    val running: Boolean get() = startedAt != null
}

@Serializable
data class TimerState(
    val countdown: Countdown? = null,
    val stopwatch: Stopwatch? = null,
    /** A set that has been stopped, waiting for its reps. Saved, so closing the app doesn't lose it. */
    val askSetId: Long? = null,
    /** The clock less the time since the phone started, when a timer was last set: shows if the clock is changed. */
    val clockLead: Long? = null,
    /** Which start of the phone [clockLead] belongs to. */
    val boot: Int = 0,
)

object TimerMath {
    /** Never more than the total, so a count-in shows a full ring. */
    fun remainingMs(c: Countdown, now: Long): Long =
        (c.endAt?.let { max(0L, it - now) } ?: max(0L, c.remainingMs ?: 0L)).coerceAtMost(max(c.totalMs, 0L))

    /** Seconds of count-in left (0 once timing has started). */
    fun countInLeft(startsAt: Long?, now: Long): Int =
        if (startsAt == null || now >= startsAt) 0 else ((startsAt - now + 999) / 1000).toInt()

    /** Fraction left, 1 at the start and 0 at the end. */
    fun fractionLeft(c: Countdown, now: Long): Float =
        if (c.totalMs <= 0) 0f else (remainingMs(c, now).toFloat() / c.totalMs).coerceIn(0f, 1f)

    /** Adds (or with a negative value removes) time. Never goes below one second left. */
    fun addTime(c: Countdown, deltaMs: Long, now: Long): Countdown {
        val remaining = max(1_000L, remainingMs(c, now) + deltaMs)
        val total = max(c.totalMs + deltaMs, remaining)
        return if (c.running) c.copy(endAt = now + remaining, totalMs = total)
        else c.copy(remainingMs = remaining, totalMs = total)
    }

    /** Exactly [leftMs] left from now. The total only grows, so shortening a rest leaves the bar part-drained. */
    fun withRemaining(c: Countdown, leftMs: Long, now: Long): Countdown {
        val left = max(1_000L, leftMs)
        val total = max(c.totalMs, left)
        return if (c.running) c.copy(endAt = now + left, totalMs = total) else c.copy(remainingMs = left, totalMs = total)
    }

    fun pause(c: Countdown, now: Long): Countdown =
        if (!c.running) c else c.copy(endAt = null, remainingMs = remainingMs(c, now))

    fun resume(c: Countdown, now: Long): Countdown =
        if (c.running) c else c.copy(endAt = now + max(0L, c.remainingMs ?: 0L), remainingMs = null)

    fun elapsedMs(s: Stopwatch, now: Long): Long = s.accumulatedMs + (s.startedAt?.let { max(0L, now - it) } ?: 0L)

    /** Moves every time along with the clock, when somebody changes it. */
    fun shift(t: TimerState, by: Long): TimerState = t.copy(
        countdown = t.countdown?.let { c -> c.copy(endAt = c.endAt?.plus(by), startsAt = c.startsAt?.plus(by)) },
        stopwatch = t.stopwatch?.let { s -> s.copy(startedAt = s.startedAt?.plus(by)) },
    )

    fun pause(s: Stopwatch, now: Long): Stopwatch =
        if (!s.running) s else s.copy(startedAt = null, accumulatedMs = elapsedMs(s, now))

    fun resume(s: Stopwatch, now: Long): Stopwatch = if (s.running) s else s.copy(startedAt = now)
}
