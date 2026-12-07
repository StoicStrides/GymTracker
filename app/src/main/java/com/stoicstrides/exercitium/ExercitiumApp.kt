package com.stoicstrides.exercitium

import android.app.Application
import com.stoicstrides.exercitium.data.backup.BackupManager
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
    val backup = BackupManager(app, settings)
}
