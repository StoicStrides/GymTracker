package com.stoicstrides.exercitium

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

    /** Set when a timer notification asks to open a workout. */
    private var openWorkoutRequest by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        reducedMotion = readReducedMotion()
        if (savedInstanceState == null) openWorkoutRequest = intent.workoutExtra()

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
                ExercitiumTheme(
                    family = settings.themeFamily,
                    colors = colors,
                    reducedMotion = reducedMotion,
                    pattern = settings.candyPattern,
                ) {
                    AppRoot(
                        vm = vm,
                        settings = settings,
                        openWorkoutRequest = openWorkoutRequest,
                        onOpenWorkoutHandled = { openWorkoutRequest = null },
                    )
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

    override fun onResume() {
        super.onResume()
        reducedMotion = readReducedMotion()
    }

    private fun readReducedMotion(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    companion object {
        const val EXTRA_OPEN_WORKOUT = "open_workout"
    }
}
