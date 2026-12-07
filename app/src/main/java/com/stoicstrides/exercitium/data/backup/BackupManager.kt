package com.stoicstrides.exercitium.data.backup

import android.content.Context
import android.net.Uri
import com.stoicstrides.exercitium.BuildConfig
import androidx.room.withTransaction
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BackupManager(
    context: Context,
    private val settings: SettingsRepository,
    private val db: GymDatabase,
) {
    private val dao = db.dao()
    private val body = db.bodyDao()

    private val resolver = context.applicationContext.contentResolver

    fun suggestedFileName(now: LocalDateTime = LocalDateTime.now()): String =
        "Exercitium-backup-" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".json"

    /** Writes a full backup to [uri] (chosen by the person through the system file picker). */
    suspend fun writeTo(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val backup = BackupFile(
                appVersion = BuildConfig.VERSION_NAME,
                createdAtMillis = now,
                settings = settings.current().copy(lastBackupAtMillis = now),
                data = exportData(),
            )
            val text = BackupCodec.encode(backup)
            val out = resolver.openOutputStream(uri, "wt") ?: error("Could not open the file for writing")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            settings.update { it.copy(lastBackupAtMillis = now) }
        }
    }

    /** Reads and checks a backup without changing anything. */
    suspend fun read(uri: Uri): Result<DecodeResult> = withContext(Dispatchers.IO) {
        runCatching {
            val input = resolver.openInputStream(uri) ?: error("Could not open the file")
            val bytes = input.use { stream ->
                val buffer = stream.readBytes()
                require(buffer.size <= MAX_BYTES) { "That file is too large to be an Exercitium backup" }
                buffer
            }
            BackupCodec.decode(bytes.toString(Charsets.UTF_8))
        }
    }

    /** Replaces everything on this phone with the backup's contents. */
    suspend fun restore(backup: BackupFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            importData(backup.data)
            settings.update { current ->
                val restoredLast = listOfNotNull(
                    current.lastBackupAtMillis,
                    backup.createdAtMillis.takeIf { it > 0 },
                ).maxOrNull()
                backup.settings.copy(lastBackupAtMillis = restoredLast)
            }
        }
    }

    suspend fun exportData(): BackupData = db.withTransaction {
        BackupData(
            exercises = dao.allExercises(),
            routines = dao.allRoutines(),
            routineExercises = dao.allRoutineExercises(),
            workouts = dao.allWorkouts(),
            workoutExercises = dao.allWorkoutExercises(),
            sets = dao.allSets(),
            goals = dao.allGoals(),
            bodyMeasures = body.allMeasures(),
            bodyEntries = body.allEntries(),
            bodyValues = body.allValues(),
        )
    }

    /** Replaces all data in one transaction. If anything fails, nothing on the phone changes. */
    suspend fun importData(data: BackupData) = db.withTransaction {
        body.clearValues()
        body.clearEntries()
        body.clearMeasures()
        dao.clearGoals()
        dao.clearSets()
        dao.clearWorkoutExercises()
        dao.clearWorkouts()
        dao.clearRoutineExercises()
        dao.clearRoutines()
        dao.clearExercises()
        dao.insertExercises(data.exercises)
        dao.insertRoutines(data.routines)
        dao.insertRoutineExercises(data.routineExercises)
        dao.insertWorkouts(data.workouts)
        dao.insertWorkoutExercises(data.workoutExercises)
        dao.insertSets(data.sets)
        dao.insertGoals(data.goals)
        body.insertMeasures(data.bodyMeasures)
        body.insertEntries(data.bodyEntries)
        body.insertValues(data.bodyValues)
    }

    private companion object {
        const val MAX_BYTES = 200 * 1024 * 1024
    }
}
