package com.stoicstrides.exercitium.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stoicstrides.exercitium.data.db.WeightPicker
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import java.io.IOException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    // An unreadable file would otherwise block every change for good.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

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
        val restSeconds = intPreferencesKey("rest_seconds")
        val autoRest = booleanPreferencesKey("auto_rest")
        val timerSound = booleanPreferencesKey("timer_sound")
        val customTimers = stringPreferencesKey("custom_timers")
        val accentHex = stringPreferencesKey("accent_hex")
        val candyPattern = stringPreferencesKey("candy_pattern")
        val colorOverrides = stringPreferencesKey("color_overrides")
        val themeNames = stringPreferencesKey("theme_names")
        val ready = stringPreferencesKey("theme_ready")
        val themePatterns = stringPreferencesKey("theme_patterns")
        val weightSteps = stringPreferencesKey("weight_steps")
        val countIn = intPreferencesKey("count_in")
        val stopOffset = intPreferencesKey("stop_offset")
        val autoNextSet = booleanPreferencesKey("auto_next_set")
        // Renamed in 0.9.0, so Dark academia moves on to Stack drop and Total lifted once.
        val pbAcademia = stringPreferencesKey("pb_style_academia_2")
        val pbCandy = stringPreferencesKey("pb_style_candy")
        val finishAcademia = stringPreferencesKey("finish_style_academia_2")
        val finishCandy = stringPreferencesKey("finish_style_candy")
        val showOnLock = booleanPreferencesKey("show_on_lock_screen")
        val weightPicker = stringPreferencesKey("weight_picker")
        val effects = booleanPreferencesKey("effects")
        val setFlare = booleanPreferencesKey("set_flare")
        val restLight = booleanPreferencesKey("rest_light")
        val platesLift = booleanPreferencesKey("plates_lift")
        val vibration = stringPreferencesKey("vibration")
        val removedWeights = stringPreferencesKey("removed_weights")
        val glass = booleanPreferencesKey("glass")
        val pbAbyss = stringPreferencesKey("pb_style_abyss")
        val finishAbyss = stringPreferencesKey("finish_style_abyss")
        val pbRibbon = stringPreferencesKey("pb_style_ribbon")
        val finishRibbon = stringPreferencesKey("finish_style_ribbon")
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
            restSeconds = this[Keys.restSeconds] ?: d.restSeconds,
            autoRest = this[Keys.autoRest] ?: d.autoRest,
            timerSound = this[Keys.timerSound] ?: d.timerSound,
            customTimers = this[Keys.customTimers]?.let { csv ->
                csv.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }
            } ?: d.customTimers,
            accentHex = this[Keys.accentHex],
            candyPattern = this[Keys.candyPattern].toEnum(d.candyPattern),
            colorOverrides = this[Keys.colorOverrides]?.let { json ->
                runCatching { Json.decodeFromString(overridesSerializer, json) }.getOrNull()
            } ?: emptyMap(),
            ready = ReadyTheme.entries.firstOrNull { it.name == this[Keys.ready] },
            themePatterns = this[Keys.themePatterns]?.let { json ->
                runCatching { Json.decodeFromString(overridesSerializer, json) }.getOrNull()
            } ?: emptyMap(),
            themeNames = this[Keys.themeNames]?.let { json ->
                runCatching { Json.decodeFromString(overridesSerializer, json) }.getOrNull()
            } ?: emptyMap(),
            weightStepsKg = this[Keys.weightSteps]?.let { csv ->
                csv.split(',').mapNotNull { it.trim().toDoubleOrNull() }.filter { it > 0 }.distinct().sorted()
            } ?: d.weightStepsKg,
            countInSeconds = this[Keys.countIn] ?: d.countInSeconds,
            stopOffsetSeconds = this[Keys.stopOffset] ?: d.stopOffsetSeconds,
            autoNextSet = this[Keys.autoNextSet] ?: d.autoNextSet,
            pbStyleAcademia = this[Keys.pbAcademia].toEnum(d.pbStyleAcademia),
            pbStyleCandy = this[Keys.pbCandy].toEnum(d.pbStyleCandy),
            finishStyleAcademia = this[Keys.finishAcademia].toEnum(d.finishStyleAcademia),
            finishStyleCandy = this[Keys.finishCandy].toEnum(d.finishStyleCandy),
            showOnLockScreen = this[Keys.showOnLock] ?: d.showOnLockScreen,
            weightPicker = this[Keys.weightPicker].toEnum<WeightPicker>(d.weightPicker),
            effects = this[Keys.effects] ?: d.effects,
            setFlare = this[Keys.setFlare],
            restLight = this[Keys.restLight],
            platesLift = this[Keys.platesLift],
            vibration = this[Keys.vibration]?.let { n -> VibrationLevel.entries.firstOrNull { it.name == n } },
            removedWeights = this[Keys.removedWeights]?.let { json ->
                runCatching { Json.decodeFromString(removedSerializer, json) }.getOrNull()
            } ?: emptyMap(),
            glass = this[Keys.glass] ?: d.glass,
            pbStyleAbyss = this[Keys.pbAbyss].toEnum(d.pbStyleAbyss),
            finishStyleAbyss = this[Keys.finishAbyss].toEnum(d.finishStyleAbyss),
            pbStyleRibbon = this[Keys.pbRibbon].toEnum(d.pbStyleRibbon),
            finishStyleRibbon = this[Keys.finishRibbon].toEnum(d.finishStyleRibbon),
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
        this[Keys.restSeconds] = s.restSeconds
        this[Keys.autoRest] = s.autoRest
        this[Keys.timerSound] = s.timerSound
        this[Keys.customTimers] = s.customTimers.joinToString(",")
        val hex = s.accentHex
        if (hex != null) this[Keys.accentHex] = hex else remove(Keys.accentHex)
        this[Keys.candyPattern] = s.candyPattern.name
        this[Keys.colorOverrides] = Json.encodeToString(overridesSerializer, s.colorOverrides)
        this[Keys.ready] = s.ready?.name ?: ""
        this[Keys.themePatterns] = Json.encodeToString(overridesSerializer, s.themePatterns)
        this[Keys.themeNames] = Json.encodeToString(overridesSerializer, s.themeNames)
        this[Keys.weightSteps] = s.weightStepsKg.joinToString(",")
        this[Keys.countIn] = s.countInSeconds
        this[Keys.stopOffset] = s.stopOffsetSeconds
        this[Keys.autoNextSet] = s.autoNextSet
        this[Keys.pbAcademia] = s.pbStyleAcademia.name
        this[Keys.pbCandy] = s.pbStyleCandy.name
        this[Keys.finishAcademia] = s.finishStyleAcademia.name
        this[Keys.finishCandy] = s.finishStyleCandy.name
        this[Keys.showOnLock] = s.showOnLockScreen
        this[Keys.weightPicker] = s.weightPicker.name
        this[Keys.effects] = s.effects
        put(Keys.setFlare, s.setFlare)
        put(Keys.restLight, s.restLight)
        put(Keys.platesLift, s.platesLift)
        put(Keys.vibration, s.vibration?.name)
        this[Keys.glass] = s.glass
        this[Keys.pbAbyss] = s.pbStyleAbyss.name
        this[Keys.finishAbyss] = s.finishStyleAbyss.name
        this[Keys.pbRibbon] = s.pbStyleRibbon.name
        this[Keys.finishRibbon] = s.finishStyleRibbon.name
        this[Keys.removedWeights] = Json.encodeToString(removedSerializer, s.removedWeights)
    }
}

private fun <T : Any> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
    if (value != null) this[key] = value else remove(key)
}

private val overridesSerializer = MapSerializer(String.serializer(), String.serializer())
private val removedSerializer = MapSerializer(String.serializer(), Long.serializer())

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
