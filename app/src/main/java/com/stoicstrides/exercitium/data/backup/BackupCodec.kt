package com.stoicstrides.exercitium.data.backup

import com.stoicstrides.exercitium.data.db.BodyEntry
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.BodyValue
import com.stoicstrides.exercitium.data.db.Exercise
import com.stoicstrides.exercitium.data.db.Goal
import com.stoicstrides.exercitium.data.db.Routine
import com.stoicstrides.exercitium.data.db.RoutineExercise
import com.stoicstrides.exercitium.data.db.Workout
import com.stoicstrides.exercitium.data.db.WorkoutExercise
import com.stoicstrides.exercitium.data.db.WorkoutSet
import com.stoicstrides.exercitium.data.settings.AppSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * One versioned JSON file holds everything.
 *
 * Rules that keep old backups readable forever:
 *  - every field has a default, so a section missing from an older file simply loads empty;
 *  - unknown fields and unknown enum values are ignored rather than failing;
 *  - [formatVersion] only goes up; a file from a newer app is refused with a clear message
 *    instead of being half-read.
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
data class BackupData(
    val exercises: List<Exercise> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val routineExercises: List<RoutineExercise> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val workoutExercises: List<WorkoutExercise> = emptyList(),
    val sets: List<WorkoutSet> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val bodyMeasures: List<BodyMeasure> = emptyList(),
    val bodyEntries: List<BodyEntry> = emptyList(),
    val bodyValues: List<BodyValue> = emptyList(),
)

sealed interface DecodeResult {
    data class Ok(val backup: BackupFile) : DecodeResult
    data class TooNew(val formatVersion: Int) : DecodeResult
    data object NotABackup : DecodeResult
}

object BackupCodec {
    const val APP_ID = "Exercitium"
    /**
     * 1: settings only (stage 1).
     * 2: adds exercises, routines, workouts and sets (stage 2).
     * 3: adds goals (stage 4).
     * 4: adds body measures, entries and values (stage 5).
     * 5: adds skip reasons.
     * 6: adds each exercise's weight chooser and the effect settings.
     */
    const val CURRENT_FORMAT = 6

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        explicitNulls = false
        prettyPrint = true
    }

    fun encode(backup: BackupFile): String = json.encodeToString(BackupFile.serializer(), backup)

    /** Longer than any note a person writes, and short enough for Android to read back. */
    private const val MAX_TEXT = 200_000

    fun decode(text: String): DecodeResult {
        val parsed = try {
            // Every backup names itself. Without this, any other app's JSON would load as an empty one.
            val top = json.parseToJsonElement(text) as? JsonObject ?: return DecodeResult.NotABackup
            if ((top["app"] as? JsonPrimitive)?.contentOrNull != APP_ID || "formatVersion" !in top) return DecodeResult.NotABackup
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            return DecodeResult.NotABackup
        } catch (e: IllegalArgumentException) {
            return DecodeResult.NotABackup
        }
        if (parsed.formatVersion > CURRENT_FORMAT) return DecodeResult.TooNew(parsed.formatVersion)
        val d = parsed.data
        val texts = d.exercises.asSequence().flatMap { sequenceOf(it.name, it.notes) } + d.routines.asSequence().map { it.name } +
            d.workouts.asSequence().map { it.routineName } + d.workoutExercises.asSequence().map { it.skipReason } +
            d.goals.asSequence().map { it.metric } + d.bodyMeasures.asSequence().flatMap { sequenceOf(it.name, it.code, it.unitLabel) } + d.bodyEntries.asSequence().map { it.notes }
        if (texts.any { (it?.length ?: 0) > MAX_TEXT }) return DecodeResult.NotABackup
        return DecodeResult.Ok(parsed)
    }
}
