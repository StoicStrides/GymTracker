package com.stoicstrides.exercitium.data.backup

import com.stoicstrides.exercitium.data.settings.AppSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One versioned JSON file holds everything.
 *
 * Rules that keep old backups readable forever:
 *  - every field has a default, so a section missing from an older file simply loads empty;
 *  - unknown fields and unknown enum values are ignored rather than failing;
 *  - [formatVersion] only goes up; a file from a newer app is refused with a clear message
 *    instead of being half-read.
 *
 * Later stages add exercises, routines, workouts, sets, body entries, goals, coins, quests,
 * the garden and custom messages to [BackupData].
 */
@Serializable
data class BackupFile(
    val app: String = BackupCodec.APP_ID,
    val formatVersion: Int = BackupCodec.CURRENT_FORMAT,
    val appVersion: String = "",
    val createdAtMillis: Long = 0,
    val settings: AppSettings = AppSettings(),
    val data: BackupData = BackupData(),
)

@Serializable
class BackupData

sealed interface DecodeResult {
    data class Ok(val backup: BackupFile) : DecodeResult
    data class TooNew(val formatVersion: Int) : DecodeResult
    data object NotABackup : DecodeResult
}

object BackupCodec {
    const val APP_ID = "Exercitium"
    const val CURRENT_FORMAT = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        explicitNulls = false
        prettyPrint = true
    }

    fun encode(backup: BackupFile): String = json.encodeToString(BackupFile.serializer(), backup)

    fun decode(text: String): DecodeResult {
        val parsed = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            return DecodeResult.NotABackup
        } catch (e: IllegalArgumentException) {
            return DecodeResult.NotABackup
        }
        if (parsed.app != APP_ID) return DecodeResult.NotABackup
        if (parsed.formatVersion > CURRENT_FORMAT) return DecodeResult.TooNew(parsed.formatVersion)
        return DecodeResult.Ok(parsed)
    }
}
