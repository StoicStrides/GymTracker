package com.stoicstrides.exercitium.data

import android.database.sqlite.SQLiteException
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What to do when the phone can't save or load, nearly always because its storage is full: say so
 * and carry on, instead of closing. Anything else that goes wrong is a fault and still stops the app.
 */
object StorageTrouble {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private fun Throwable.chain() = generateSequence(this) { it.cause }.take(8)

    fun isStorage(e: Throwable): Boolean = e.chain().any { it is SQLiteException || it is IOException }

    fun words(e: Throwable): String {
        val all = e.chain().joinToString(" ") { "${it.javaClass.simpleName} ${it.message}" }
        // "cannot rollback" is what SQLite says after it has already undone everything for lack of room.
        val full = listOf("ENOSPC", "No space", "SQLITE_FULL", "disk is full", "SQLiteFull", "SQLITE_IOERR", "cannot rollback").any { all.contains(it, ignoreCase = true) }
        return if (full) "the phone's storage is full" else e.message ?: "something went wrong"
    }

    fun report(e: Throwable) {
        _message.value = "Exercitium couldn't save or load just now: ${words(e)}. Your saved workouts are safe, but the last thing you did may not have been kept."
    }

    fun clear() {
        _message.value = null
    }

    val handler = CoroutineExceptionHandler { _, e ->
        if (isStorage(e)) report(e) else Thread.currentThread().let { t -> (Thread.getDefaultUncaughtExceptionHandler() ?: throw e).uncaughtException(t, e) }
    }
}
