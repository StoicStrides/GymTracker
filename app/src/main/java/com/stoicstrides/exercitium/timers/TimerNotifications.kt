package com.stoicstrides.exercitium.timers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.stoicstrides.exercitium.MainActivity
import com.stoicstrides.exercitium.R
import com.stoicstrides.exercitium.domain.units.Units

/**
 * Notifications for timers:
 *  - a silent ongoing one with a live countdown (lock screen too), with +15 s and Skip buttons;
 *  - a loud one when a countdown ends (sound and vibration, or vibration only).
 */
class TimerNotifications(private val context: Context) {

    private val nm = context.getSystemService(NotificationManager::class.java)

    init {
        createChannels()
    }

    private fun createChannels() {
        val running = NotificationChannel(CH_RUNNING, "Running timers", NotificationManager.IMPORTANCE_LOW).apply {
            description = "The countdown or stopwatch while it runs"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        val pattern = longArrayOf(0, 450, 180, 450, 180, 700)
        val sound = NotificationChannel(CH_DONE_SOUND, "Timer alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a rest, set or custom timer ends"
            enableVibration(true)
            vibrationPattern = pattern
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        val quiet = NotificationChannel(CH_DONE_QUIET, "Timer alerts (vibrate only)", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When a timer ends and alert sound is off in Exercitium"
            enableVibration(true)
            vibrationPattern = pattern
            setSound(null, null)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannels(listOf(running, sound, quiet))
    }

    fun canNotify(): Boolean = nm.areNotificationsEnabled()

    /** Whether the end of a timer would be heard or felt: notifications are on, and so is the alert's own channel. */
    fun canAlert(sound: Boolean): Boolean = canNotify() &&
        nm.getNotificationChannel(if (sound) CH_DONE_SOUND else CH_DONE_QUIET)?.importance != NotificationManager.IMPORTANCE_NONE

    fun showCountdown(c: Countdown, now: Long) {
        if (!canNotify()) return
        nm.notify(ID_COUNTDOWN, withPublicCopy { countdownBuilder(c, now) })
    }

    private fun countdownBuilder(c: Countdown, now: Long): NotificationCompat.Builder {
        val b = base(CH_RUNNING, c.workoutId)
            .setContentTitle(c.label)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .addAction(0, if (c.running) "Pause" else "Resume", broadcast(TimerReceiver.ACTION_PAUSE_RESUME, 14))
            .addAction(0, "+15 s", broadcast(TimerReceiver.ACTION_ADD_15, 11))
            .addAction(0, if (c.kind == CountdownKind.REST) "Skip" else "Stop", broadcast(TimerReceiver.ACTION_STOP, 12))
        val end = c.endAt
        if (end != null) {
            b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(end).setShowWhen(true)
        } else {
            b.setContentText("Paused \u00b7 ${Units.formatDuration((TimerMath.remainingMs(c, now) / 1000).toInt())} left")
                .setShowWhen(false)
        }
        return promoted(b)
    }

    fun showStopwatch(s: Stopwatch, now: Long) {
        if (!canNotify()) return
        nm.notify(ID_STOPWATCH, withPublicCopy { stopwatchBuilder(s, now) })
    }

    private fun stopwatchBuilder(s: Stopwatch, now: Long): NotificationCompat.Builder {
        val b = base(CH_RUNNING, s.workoutId)
            .setContentTitle(if (s.setId != null) "Set in progress" else "Stopwatch")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
        if (s.setId != null) {
            b.addAction(0, "Stop", broadcast(TimerReceiver.ACTION_STOP_SET, 15))
        } else {
            b.addAction(0, if (s.running) "Pause" else "Resume", broadcast(TimerReceiver.ACTION_STOPWATCH_PAUSE_RESUME, 16))
        }
        b.addAction(0, "Cancel", broadcast(TimerReceiver.ACTION_CANCEL_STOPWATCH, 13))
        if (s.running) {
            // During a count-in the chronometer starts below zero and counts up to the start.
            b.setUsesChronometer(true).setWhen((s.startedAt ?: now) - s.accumulatedMs).setShowWhen(true)
        } else {
            b.setContentText("Paused \u00b7 ${Units.formatDuration((TimerMath.elapsedMs(s, now) / 1000).toInt())}").setShowWhen(false)
        }
        return promoted(b)
    }

    /** Asks Android 16+ to show this as a Live Update (Samsung's Now Bar, the status bar chip). */
    private fun promoted(b: NotificationCompat.Builder): NotificationCompat.Builder {
        b.extras.putBoolean("android.requestPromotedOngoing", true)
        return b
    }

    /**
     * Attaches an identical public copy. When the lock screen hides notification content,
     * Android shows the public copy, so the timer and its buttons stay visible there.
     * It only ever contains timer details, never anything private.
     */
    private fun withPublicCopy(make: () -> NotificationCompat.Builder): android.app.Notification {
        val public = make().build()
        return make().setPublicVersion(public).build()
    }

    fun showDone(c: Countdown, sound: Boolean) {
        if (!canNotify()) return
        val title = when (c.kind) {
            CountdownKind.REST -> "Rest over"
            CountdownKind.SET -> "Set done"
            CountdownKind.CUSTOM -> "${c.label} done"
        }
        val n = base(if (sound) CH_DONE_SOUND else CH_DONE_QUIET, c.workoutId)
            .setContentTitle(title)
            .setContentText(if (c.kind == CountdownKind.REST) "Time for the next set" else "Tap to open Exercitium")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        nm.notify(ID_DONE, n)
    }

    fun cancelCountdown() = nm.cancel(ID_COUNTDOWN)
    fun cancelStopwatch() = nm.cancel(ID_STOPWATCH)
    fun cancelDone() = nm.cancel(ID_DONE)

    private fun base(channel: String, workoutId: Long?): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context, workoutId))

    private fun broadcast(action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            code,
            Intent(context, TimerReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val CH_RUNNING = "timer_running"
        const val CH_DONE_SOUND = "timer_done"
        const val CH_DONE_QUIET = "timer_done_quiet"
        private const val ID_COUNTDOWN = 1001
        private const val ID_STOPWATCH = 1002
        private const val ID_DONE = 1003

        /** Opens the app, and the workout when one is given. */
        fun openApp(context: Context, workoutId: Long?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (workoutId != null) intent.putExtra(MainActivity.EXTRA_OPEN_WORKOUT, workoutId)
            return PendingIntent.getActivity(
                context,
                if (workoutId != null) 20 else 21,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}
