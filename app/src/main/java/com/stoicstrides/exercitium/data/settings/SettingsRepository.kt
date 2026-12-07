package com.stoicstrides.exercitium.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsStore

    private object Keys {
        val themeFamily = stringPreferencesKey("theme_family")
        val darkMode = stringPreferencesKey("dark_mode")
        val bodyWeightUnit = stringPreferencesKey("body_weight_unit")
        val gymWeightUnit = stringPreferencesKey("gym_weight_unit")
        val distanceUnit = stringPreferencesKey("distance_unit")
        val backupReminder = stringPreferencesKey("backup_reminder")
        val lastBackupAt = longPreferencesKey("last_backup_at")
    }

    val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeFamily = this[Keys.themeFamily].toEnum(d.themeFamily),
            darkMode = this[Keys.darkMode].toEnum(d.darkMode),
            bodyWeightUnit = this[Keys.bodyWeightUnit].toEnum<BodyWeightUnit>(d.bodyWeightUnit),
            gymWeightUnit = this[Keys.gymWeightUnit].toEnum<GymWeightUnit>(d.gymWeightUnit),
            distanceUnit = this[Keys.distanceUnit].toEnum<DistanceUnit>(d.distanceUnit),
            backupReminder = this[Keys.backupReminder].toEnum(d.backupReminder),
            lastBackupAtMillis = this[Keys.lastBackupAt],
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[Keys.themeFamily] = s.themeFamily.name
        this[Keys.darkMode] = s.darkMode.name
        this[Keys.bodyWeightUnit] = s.bodyWeightUnit.name
        this[Keys.gymWeightUnit] = s.gymWeightUnit.name
        this[Keys.distanceUnit] = s.distanceUnit.name
        this[Keys.backupReminder] = s.backupReminder.name
        val last = s.lastBackupAtMillis
        if (last != null) this[Keys.lastBackupAt] = last else remove(Keys.lastBackupAt)
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
