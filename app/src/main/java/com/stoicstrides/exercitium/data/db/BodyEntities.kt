package com.stoicstrides.exercitium.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/**
 * BODY_WEIGHT: the main weight, shown in the body-weight unit (st & lb or kg).
 * MASS: other masses (such as bone mass), shown in kg or lb. PERCENT: 0 to 100. NUMBER: anything else.
 */
enum class MeasureKind { BODY_WEIGHT, MASS, PERCENT, NUMBER }

/** A kind of reading. Built-in ones have fixed [code]s; added ones get "custom-…". */
@Serializable
@Entity(tableName = "body_measures", indices = [Index(value = ["code"], unique = true)])
data class BodyMeasure(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String = "",
    val name: String = "",
    val kind: MeasureKind = MeasureKind.NUMBER,
    val unitLabel: String? = null,
    val position: Int = 0,
    val showOnGraph: Boolean = true,
    val archived: Boolean = false,
)

/** One dated set of readings (one result sheet). */
@Serializable
@Entity(tableName = "body_entries", indices = [Index("epochDay")])
data class BodyEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long = 0,
    val takenAt: Long = 0,
    val notes: String? = null,
)

/** One reading in an entry, in canonical units (kg for masses). */
@Serializable
@Entity(
    tableName = "body_values",
    foreignKeys = [
        ForeignKey(entity = BodyEntry::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = BodyMeasure::class, parentColumns = ["id"], childColumns = ["measureId"]),
    ],
    indices = [Index(value = ["entryId", "measureId"], unique = true), Index("measureId")],
)
data class BodyValue(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long = 0,
    val measureId: Long = 0,
    val value: Double = 0.0,
)

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_measures ORDER BY position, id")
    fun observeMeasures(): Flow<List<BodyMeasure>>

    @Query("SELECT * FROM body_measures WHERE code = :code")
    suspend fun measureByCode(code: String): BodyMeasure?

    @Query("SELECT * FROM body_measures WHERE id = :id")
    suspend fun measure(id: Long): BodyMeasure?

    @Insert suspend fun insertMeasure(m: BodyMeasure): Long
    @Update suspend fun updateMeasure(m: BodyMeasure)
    @Delete suspend fun deleteMeasure(m: BodyMeasure)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM body_measures")
    suspend fun nextMeasurePosition(): Int

    @Query("SELECT COUNT(*) FROM body_values WHERE measureId = :measureId")
    suspend fun valueCount(measureId: Long): Int

    @Query("SELECT * FROM body_entries ORDER BY takenAt DESC, id DESC")
    fun observeEntries(): Flow<List<BodyEntry>>

    @Query("SELECT * FROM body_values")
    fun observeValues(): Flow<List<BodyValue>>

    @Query("SELECT * FROM body_entries WHERE id = :id")
    suspend fun entry(id: Long): BodyEntry?

    @Query("SELECT * FROM body_values WHERE entryId = :entryId")
    suspend fun valuesFor(entryId: Long): List<BodyValue>

    @Insert suspend fun insertEntry(e: BodyEntry): Long
    @Update suspend fun updateEntry(e: BodyEntry)
    @Delete suspend fun deleteEntry(e: BodyEntry)

    @Query("DELETE FROM body_values WHERE entryId = :entryId")
    suspend fun deleteValuesFor(entryId: Long)

    @Insert suspend fun insertValues(values: List<BodyValue>)

    // Backup
    @Query("SELECT * FROM body_measures") suspend fun allMeasures(): List<BodyMeasure>
    @Query("SELECT * FROM body_entries") suspend fun allEntries(): List<BodyEntry>
    @Query("SELECT * FROM body_values") suspend fun allValues(): List<BodyValue>
    @Insert suspend fun insertMeasures(items: List<BodyMeasure>)
    @Insert suspend fun insertEntries(items: List<BodyEntry>)
    @Query("DELETE FROM body_values") suspend fun clearValues()
    @Query("DELETE FROM body_entries") suspend fun clearEntries()
    @Query("DELETE FROM body_measures") suspend fun clearMeasures()
}
