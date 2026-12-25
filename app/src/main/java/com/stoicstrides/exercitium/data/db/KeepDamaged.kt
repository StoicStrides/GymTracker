package com.stoicstrides.exercitium.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android's answer to a damaged database is to delete it and start an empty one without a word.
 * This moves the damaged file aside first, and remembers to tell the person.
 */
class KeepDamaged(private val context: Context) : SupportSQLiteOpenHelper.Factory {
    private val usual = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val inner = configuration.callback
        val keeping = object : SupportSQLiteOpenHelper.Callback(inner.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = inner.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = inner.onCreate(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = inner.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = inner.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SupportSQLiteDatabase) = inner.onOpen(db)
            override fun onCorruption(db: SupportSQLiteDatabase) {
                configuration.name?.let { setAside(context, it) }
                inner.onCorruption(db)
            }
        }
        return usual.create(
            SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(keeping)
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
                .build(),
        )
    }

    companion object {
        private const val MARK = ".damaged-"
        private val _found = MutableStateFlow(false)

        /** True until the person has been told. */
        val found: StateFlow<Boolean> = _found.asStateFlow()

        private fun note(context: Context) = File(context.filesDir, "database-was-damaged")

        fun load(context: Context) {
            _found.value = note(context).exists()
        }

        fun told(context: Context) {
            note(context).delete()
            _found.value = false
        }

        private fun setAside(context: Context, name: String) {
            val main = context.getDatabasePath(name)
            if (!main.exists()) return
            val stamp = System.currentTimeMillis()
            // Moving needs no spare room. The newest three are plenty.
            listOf("", "-wal").forEach { end -> File(main.path + end).takeIf { it.exists() }?.renameTo(File(main.path + MARK + stamp + end)) }
            main.parentFile?.listFiles().orEmpty().filter { MARK in it.name && !it.name.endsWith("-wal") }.sortedByDescending { it.name }.drop(3).forEach { it.delete() }
            runCatching { note(context).writeText("$stamp") }
            _found.value = true
        }
    }
}
