package com.stoicstrides.exercitium.data

import androidx.room.withTransaction
import com.stoicstrides.exercitium.data.db.BodyEntry
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.BodyValue
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.db.MeasureKind
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class BodyRepository(private val db: GymDatabase) {
    val dao = db.bodyDao()

    /** The readings on the result sheet. Added once; renaming or hiding them is kept. */
    suspend fun ensureBuiltIns() = db.withTransaction {
        BUILT_INS.forEachIndexed { i, (code, name, kind) ->
            if (dao.measureByCode(code) == null) {
                dao.insertMeasure(BodyMeasure(code = code, name = name, kind = kind, position = i))
            }
        }
    }

    suspend fun addMeasure(name: String, kind: MeasureKind, unitLabel: String?): Long =
        dao.insertMeasure(
            BodyMeasure(
                code = "custom-" + UUID.randomUUID(),
                name = name.trim(),
                kind = kind,
                unitLabel = unitLabel?.trim()?.ifBlank { null },
                position = dao.nextMeasurePosition(),
            ),
        )

    suspend fun updateMeasure(m: BodyMeasure) = dao.updateMeasure(m.copy(name = m.name.trim()))

    suspend fun hasValues(measureId: Long): Boolean = dao.valueCount(measureId) > 0

    /** Readings with history, and built-ins, are hidden rather than deleted. */
    suspend fun removeMeasure(measureId: Long) = db.withTransaction {
        val m = dao.measure(measureId) ?: return@withTransaction
        if (dao.valueCount(measureId) > 0 || BUILT_INS.any { it.first == m.code }) {
            dao.updateMeasure(m.copy(archived = true))
        } else {
            dao.deleteMeasure(m)
        }
    }

    /**
     * Saves an entry with exactly [values] (measure id to canonical value).
     * Readings left out are removed. Returns the entry id.
     */
    suspend fun saveEntry(entryId: Long?, takenAt: Long, values: Map<Long, Double>): Long = db.withTransaction {
        val day = Instant.ofEpochMilli(takenAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val existing = entryId?.let { dao.entry(it) }
        val id = if (existing != null) {
            dao.updateEntry(existing.copy(epochDay = day, takenAt = takenAt))
            existing.id
        } else {
            dao.insertEntry(BodyEntry(epochDay = day, takenAt = takenAt))
        }
        dao.deleteValuesFor(id)
        dao.insertValues(values.map { (m, v) -> BodyValue(entryId = id, measureId = m, value = v) })
        id
    }

    suspend fun deleteEntry(entryId: Long) {
        dao.entry(entryId)?.let { dao.deleteEntry(it) }
    }

    companion object {
        const val WEIGHT = "weight"
        val BUILT_INS = listOf(
            Triple(WEIGHT, "Weight", MeasureKind.BODY_WEIGHT),
            Triple("muscle", "Muscle", MeasureKind.PERCENT),
            Triple("fat", "Fat", MeasureKind.PERCENT),
            Triple("hydration", "Hydration", MeasureKind.PERCENT),
        )
    }
}
