package com.stoicstrides.exercitium.ui

import com.stoicstrides.exercitium.data.backup.BackupManager
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stoicstrides.exercitium.AppContainer
import com.stoicstrides.exercitium.ExercitiumApp
import com.stoicstrides.exercitium.data.backup.BackupFile
import com.stoicstrides.exercitium.data.backup.DecodeResult
import com.stoicstrides.exercitium.data.settings.AppSettings
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A backup waiting for a yes, beside what this phone has now. */
data class RestoreQuestion(val backup: BackupFile, val hereWorkouts: Int, val hereReadings: Int)

class MainViewModel(private val container: AppContainer) : ViewModel(safeScope()) {

    /** Null until the first read from disk, so the first frame never shows the wrong theme. */
    val settings: StateFlow<AppSettings?> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _pendingRestore = MutableStateFlow<RestoreQuestion?>(null)
    val pendingRestore: StateFlow<RestoreQuestion?> = _pendingRestore.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { container.settings.update(transform) }
    }

    fun suggestedBackupName(): String = container.backup.suggestedFileName()

    fun backupTo(uri: Uri) {
        viewModelScope.launch {
            container.backup.writeTo(uri)
                .onSuccess { _messages.send("Backup saved") }
                .onFailure { _messages.send("Backup failed: ${it.message ?: "unknown error"}") }
        }
    }

    private val _undoFrom = MutableStateFlow<Long?>(null)

    /** When the phone's own data was last set aside by a restore, or null if there's nothing to undo. */
    val undoFrom: StateFlow<Long?> = _undoFrom.asStateFlow()

    /** When the copy of the last backup kept inside the app was made. */
    val lastBackupCopy: Long? get() = container.backup.keptCopies()[BackupManager.Kept.LAST_BACKUP]

    private fun refreshKept() {
        _undoFrom.value = container.backup.keptCopies()[BackupManager.Kept.BEFORE_RESTORE]
    }

    init {
        refreshKept()
    }

    fun inspectBackup(uri: Uri) = inspect { container.backup.read(uri) }

    fun inspectKept(kept: BackupManager.Kept) = inspect { container.backup.readKept(kept) }

    private fun inspect(read: suspend () -> Result<DecodeResult>) {
        viewModelScope.launch {
            read()
                .onSuccess { result ->
                    when (result) {
                        is DecodeResult.Ok -> container.backup.exportData().let { here ->
                            _pendingRestore.value = RestoreQuestion(result.backup, here.workouts.size, here.bodyEntries.size)
                        }
                        is DecodeResult.TooNew -> _messages.send(
                            "This backup was made by a newer version of Exercitium. Update the app first.",
                        )
                        DecodeResult.NotABackup -> _messages.send("That file isn't an Exercitium backup.")
                    }
                }
                .onFailure { _messages.send("Couldn't read that file: ${it.message ?: "unknown error"}") }
        }
    }

    fun cancelRestore() {
        _pendingRestore.value = null
    }

    fun confirmRestore() {
        val backup = _pendingRestore.value?.backup ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            container.backup.restore(backup)
                .onSuccess { _messages.send("Restored from backup. To undo it, see Backup in Settings.") }
                .onFailure { _messages.send("Restore failed: ${it.message ?: "unknown error"}") }
            refreshKept()
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ExercitiumApp
                MainViewModel(app.container)
            }
        }
    }
}
