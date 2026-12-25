package com.stoicstrides.exercitium

import android.app.Application
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.stoicstrides.exercitium.data.BodyRepository
import com.stoicstrides.exercitium.data.GymRepository
import com.stoicstrides.exercitium.data.backup.BackupManager
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.timers.TimerController
import com.stoicstrides.exercitium.data.settings.SettingsRepository

class ExercitiumApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.stoicstrides.exercitium.ui.theme.Buzz.attach(this)
        com.stoicstrides.exercitium.data.db.KeepDamaged.load(this)
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val settings = SettingsRepository(app)
    val db = GymDatabase.create(app)
    val gym = GymRepository(db)
    val body = BodyRepository(db)
    val timers = TimerController(app, gym, settings, sinceBoot = android.os.SystemClock::elapsedRealtime)
    val backup = BackupManager(app, settings, db, onReplaced = timers::stopAll)

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default + com.stoicstrides.exercitium.data.StorageTrouble.handler)

    init {
        // Vibrations follow the settings and theme straight away, wherever they're felt.
        scope.launch {
            settings.settings.collect {
                com.stoicstrides.exercitium.ui.theme.Buzz.level = it.vibrationLevel
                com.stoicstrides.exercitium.ui.theme.Buzz.candy = it.themeFamily == com.stoicstrides.exercitium.data.settings.ThemeFamily.CANDY_PINK
            }
        }
    }

    /** The latest settings, for defaults chosen outside the screens (such as a new exercise's first weight). */
    val settingsNow = settings.settings.stateIn(
        scope,
        kotlinx.coroutines.flow.SharingStarted.Eagerly,
        com.stoicstrides.exercitium.data.settings.AppSettings(),
    )
}
