package com.stoicstrides.exercitium

import android.app.Application
import kotlinx.coroutines.flow.stateIn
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
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val settings = SettingsRepository(app)
    val db = GymDatabase.create(app)
    val gym = GymRepository(db)
    val body = BodyRepository(db)
    val backup = BackupManager(app, settings, db)
    val timers = TimerController(app, gym, settings)

    /** The latest settings, for defaults chosen outside the screens (such as a new exercise's first weight). */
    val settingsNow = settings.settings.stateIn(
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default),
        kotlinx.coroutines.flow.SharingStarted.Eagerly,
        com.stoicstrides.exercitium.data.settings.AppSettings(),
    )
}
