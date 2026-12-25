package com.stoicstrides.exercitium.timers

import com.stoicstrides.exercitium.data.StorageTrouble
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stoicstrides.exercitium.ExercitiumApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives the timer alarm, the buttons on the notifications, and news that the phone has restarted
 * or had its clock changed. Not exported, so no other app can press the buttons.
 */
class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val timers = (context.applicationContext as ExercitiumApp).container.timers
        val pending = goAsync()
        scope.launch(StorageTrouble.handler) {
            try {
                when (intent.action) {
                    ACTION_ALARM -> timers.onAlarm()
                    ACTION_ADD_15 -> timers.addTime(15)
                    ACTION_STOP -> timers.stopCountdownFromNotification()
                    // Starting the app set the timers going again. This waits for one that ended meanwhile to be saved.
                    Intent.ACTION_BOOT_COMPLETED -> timers.onAlarm()
                    Intent.ACTION_TIME_CHANGED -> timers.followClock()
                    ACTION_CANCEL_STOPWATCH -> timers.cancelStopwatch()
                    ACTION_PAUSE_RESUME -> timers.toggleCountdownPause()
                    ACTION_STOPWATCH_PAUSE_RESUME -> timers.toggleStopwatchPause()
                    ACTION_STOP_SET -> timers.stopSetFromNotification()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_ALARM = "com.stoicstrides.exercitium.TIMER_ALARM"
        const val ACTION_ADD_15 = "com.stoicstrides.exercitium.TIMER_ADD_15"
        const val ACTION_STOP = "com.stoicstrides.exercitium.TIMER_STOP"
        const val ACTION_CANCEL_STOPWATCH = "com.stoicstrides.exercitium.STOPWATCH_CANCEL"
        const val ACTION_PAUSE_RESUME = "com.stoicstrides.exercitium.TIMER_PAUSE_RESUME"
        const val ACTION_STOPWATCH_PAUSE_RESUME = "com.stoicstrides.exercitium.STOPWATCH_PAUSE_RESUME"
        const val ACTION_STOP_SET = "com.stoicstrides.exercitium.SET_STOP"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
