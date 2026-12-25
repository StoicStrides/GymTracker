package com.stoicstrides.exercitium.data.backup

import kotlinx.coroutines.delay
import android.database.sqlite.SQLiteConstraintException
import com.stoicstrides.exercitium.data.BodyRepository
import com.stoicstrides.exercitium.data.StorageTrouble
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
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
    private val onReplaced: () -> Unit = {},
) {
    private val dao = db.dao()
    private val body = db.bodyDao()

    private val resolver = context.applicationContext.contentResolver

    fun suggestedFileName(now: LocalDateTime = LocalDateTime.now()): String =
        "Exercitium-backup-" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".json"

    /** Copies kept inside the app: what was here before the last restore, and the last backup made. */
    private val folder = File(context.applicationContext.filesDir, "safety")
    private val beforeRestore = File(folder, "before-restore.json")
    private val lastBackup = File(folder, "last-backup.json")

    enum class Kept { BEFORE_RESTORE, LAST_BACKUP }

    private fun file(kept: Kept) = if (kept == Kept.BEFORE_RESTORE) beforeRestore else lastBackup

    /** When each kept copy was made. */
    fun keptCopies(): Map<Kept, Long> = Kept.entries.filter { file(it).length() > 0 }.associateWith { file(it).lastModified() }

    suspend fun readKept(kept: Kept): Result<DecodeResult> = withContext(Dispatchers.IO) {
        runCatching { BackupCodec.decode(file(kept).readText()) }
    }

    /** Writes a copy beside the old one. It takes its place only when [swapIn] is called, so there is always a whole one. */
    private fun prepare(target: File, text: String): File {
        folder.mkdirs()
        val part = File(folder, target.name + ".part")
        try {
            part.writeText(text)
        } catch (e: IOException) {
            part.delete()
            throw e
        }
        return part
    }

    private fun swapIn(part: File, target: File) = check(part.renameTo(target)) { "Couldn't keep a copy" }

    private suspend fun everything(now: Long) = BackupCodec.encode(
        BackupFile(
            appVersion = BuildConfig.VERSION_NAME,
            createdAtMillis = now,
            settings = settings.current().copy(lastBackupAtMillis = now),
            data = exportData(),
        ),
    )

    /**
     * Writes a full backup to [uri] (chosen by the person through the system file picker), and reads
     * it back before calling it saved. If it goes wrong, whatever was in that file is put back.
     */
    suspend fun writeTo(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val bytes = everything(now).toByteArray(Charsets.UTF_8)
            val old = runCatching { readAll(uri) }.getOrNull()?.takeIf { it.isNotEmpty() }
            try {
                write(uri, bytes)
                // Some places take a moment to show a new file.
                var whole = false
                for (wait in listOf(0L, 400L, 1_200L)) {
                    delay(wait)
                    whole = runCatching { readAll(uri).contentEquals(bytes) }.getOrDefault(false)
                    if (whole) break
                }
                check(whole) { "the file couldn't be read back whole" }
            } catch (e: Exception) {
                val putBack = old != null && runCatching { write(uri, old); readAll(uri).contentEquals(old) }.getOrDefault(false)
                throw IOException(StorageTrouble.words(e) + if (putBack) ". The backup that was there is unharmed" else ". Don't rely on that file", e)
            }
            // Helpful extras: the backup itself is already safe.
            runCatching { swapIn(prepare(lastBackup, bytes.toString(Charsets.UTF_8)), lastBackup) }
            runCatching { settings.update { it.copy(lastBackupAtMillis = now) } }
            Unit
        }
    }

    private fun write(uri: Uri, bytes: ByteArray) {
        val out = resolver.openOutputStream(uri, "wt") ?: error("the file couldn't be opened")
        out.use { it.write(bytes) }
    }

    private fun readAll(uri: Uri): ByteArray {
        val input = resolver.openInputStream(uri) ?: error("the file couldn't be opened")
        return input.use { stream ->
            // Stops at the limit, rather than reading a whole film into memory first.
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                require(out.size() <= MAX_BYTES) { "That file is too large to be an Exercitium backup" }
            }
            out.toByteArray()
        }
    }

    /** Reads and checks a backup without changing anything. */
    suspend fun read(uri: Uri): Result<DecodeResult> = withContext(Dispatchers.IO) {
        runCatching {
            BackupCodec.decode(readAll(uri).toString(Charsets.UTF_8))
        }
    }

    /**
     * Replaces everything on this phone with the backup's contents. What was here is kept first, so it
     * can be undone; if that copy can't be made, nothing is changed.
     */
    suspend fun restore(backup: BackupFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val copy = runCatching { prepare(beforeRestore, everything(System.currentTimeMillis())) }
                .getOrElse { e -> throw IOException("${StorageTrouble.words(e)}. Nothing was changed", e) }
            try {
                importData(backup.data)
            } catch (e: Exception) {
                copy.delete()
                val why = if (StorageTrouble.isStorage(e) && e !is SQLiteConstraintException) StorageTrouble.words(e) else "the backup is damaged"
                throw IOException("$why. Nothing was changed", e)
            }
            // Only now, in case this restore was itself undoing one from the older copy.
            swapIn(copy, beforeRestore)
            // A timer running now belongs to a set that has just been replaced.
            onReplaced()
            // Backups from before body readings leave the page without its usual boxes.
            if (backup.formatVersion < 4) BodyRepository(db).ensureBuiltIns()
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
        const val MAX_BYTES = 100 * 1024 * 1024
    }
}
