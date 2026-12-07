package com.stoicstrides.exercitium.ui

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

class MainViewModel(private val container: AppContainer) : ViewModel() {

    /** Null until the first read from disk, so the first frame never shows the wrong theme. */
    val settings: StateFlow<AppSettings?> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _pendingRestore = MutableStateFlow<BackupFile?>(null)
    val pendingRestore: StateFlow<BackupFile?> = _pendingRestore.asStateFlow()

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

    fun inspectBackup(uri: Uri) {
        viewModelScope.launch {
            container.backup.read(uri)
                .onSuccess { result ->
                    when (result) {
                        is DecodeResult.Ok -> _pendingRestore.value = result.backup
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
        val backup = _pendingRestore.value ?: return
        _pendingRestore.value = null
        viewModelScope.launch {
            container.backup.restore(backup)
                .onSuccess { _messages.send("Restored from backup") }
                .onFailure { _messages.send("Restore failed: ${it.message ?: "unknown error"}") }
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
