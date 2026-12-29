package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.ui.glass.GlassHouse
import com.stoicstrides.exercitium.ui.glass.glassPossible
import com.stoicstrides.exercitium.ui.glass.forGlass
import com.stoicstrides.exercitium.data.StorageTrouble
import kotlinx.coroutines.flow.catch
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.stoicstrides.exercitium.data.settings.ThemeFamily
import com.stoicstrides.exercitium.ui.theme.ThemeColors
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stoicstrides.exercitium.data.settings.DarkModePref
import com.stoicstrides.exercitium.ui.AppRoot
import com.stoicstrides.exercitium.ui.MainViewModel
import com.stoicstrides.exercitium.ui.theme.ExercitiumTheme

class MainActivity : ComponentActivity() {

    /** True when the phone's "Remove animations" accessibility setting is on. */
    private var reducedMotion by mutableStateOf(false)

    /** Whether the phone is locked, for showing only the workout over the lock screen. */
    private var keyguardLocked by mutableStateOf(false)
    private val keyguardReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            keyguardLocked = isLocked()
        }
    }

    private fun isLocked(): Boolean =
        getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true

    /** Set when a timer notification asks to open a workout. */
    private var openWorkoutRequest by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        reducedMotion = readReducedMotion()
        if (savedInstanceState == null) openWorkoutRequest = intent.workoutExtra()
        keyguardLocked = isLocked()
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            keyguardReceiver,
            android.content.IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val container = (application as ExercitiumApp).container

        setContent {
            val vm: MainViewModel = viewModel(factory = MainViewModel.Factory)
            val loaded by vm.settings.collectAsStateWithLifecycle()
            val settings = loaded
            if (settings != null) {
                val systemDark = isSystemInDarkTheme()
                val dark = when (settings.darkMode) {
                    DarkModePref.SYSTEM -> systemDark
                    DarkModePref.LIGHT -> false
                    DarkModePref.DARK -> true
                }
                val colors = remember(settings, dark) { ThemeColors.resolve(settings, dark) }
                currentFamily = settings.themeFamily
                val barsDark = colors.isDark
                DisposableEffect(barsDark) {
                    val style = if (barsDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose {}
                }
                val glassy = settings.glass && glassPossible
                ExercitiumTheme(
                    family = settings.themeFamily,
                    colors = if (glassy) colors.forGlass() else colors,
                    reducedMotion = reducedMotion,
                    pattern = settings.candyPattern,
                    glass = glassy,
                    alive = settings.effects,
                ) {
                    // During a workout (if allowed in Settings) the app can show over the lock screen,
                    // and then shows only that workout.
                    val active by remember {
                        container.gym.dao.observeActiveWorkout().catch { e -> if (StorageTrouble.isStorage(e)) StorageTrouble.report(e) else throw e }
                    }.collectAsStateWithLifecycle(null)
                    val showOnLock = settings.showOnLockScreen && active != null
                    androidx.compose.runtime.LaunchedEffect(showOnLock) { setShowWhenLocked(showOnLock) }
                    GlassHouse(glassy) { AppRoot(
                        lockedWorkoutId = if (keyguardLocked && showOnLock) active?.id else null,
                        onLeaveLocked = { moveTaskToBack(true) },
                        vm = vm,
                        settings = settings,
                        openWorkoutRequest = openWorkoutRequest,
                        onOpenWorkoutHandled = { openWorkoutRequest = null },
                    ) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.workoutExtra()?.let { openWorkoutRequest = it }
    }

    private fun Intent.workoutExtra(): Long? = getLongExtra(EXTRA_OPEN_WORKOUT, -1L).takeIf { it > 0 }

    /** The launcher icon follows the theme. It is switched when leaving the app, so it never interrupts. */
    private var currentFamily: ThemeFamily? = null

    override fun onStop() {
        super.onStop()
        currentFamily?.let { LauncherIcon.apply(this, it) }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(keyguardReceiver) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        keyguardLocked = isLocked()
        reducedMotion = readReducedMotion()
    }

    private fun readReducedMotion(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    companion object {
        const val EXTRA_OPEN_WORKOUT = "open_workout"
    }
}
