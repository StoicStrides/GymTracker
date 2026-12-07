package com.stoicstrides.exercitium

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stoicstrides.exercitium.data.BodyRepository
import com.stoicstrides.exercitium.data.backup.BackupCodec
import com.stoicstrides.exercitium.data.backup.BackupData
import com.stoicstrides.exercitium.data.backup.BackupFile
import com.stoicstrides.exercitium.data.backup.BackupManager
import com.stoicstrides.exercitium.data.backup.DecodeResult
import com.stoicstrides.exercitium.data.db.BodyEntry
import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.GymDatabase
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.data.settings.SettingsRepository
import com.stoicstrides.exercitium.domain.BodyStats
import com.stoicstrides.exercitium.domain.EntryWithValues
import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class BodyStatsTest {
    private val weight = BodyMeasure(id = 1, code = "weight", name = "Weight", kind = MeasureKind.BODY_WEIGHT)
    private val fat = BodyMeasure(id = 3, code = "fat", name = "Fat", kind = MeasureKind.PERCENT)

    private fun e(id: Long, at: Long, vararg v: Pair<Long, Double>) =
        EntryWithValues(BodyEntry(id = id, epochDay = at / 10, takenAt = at), mapOf(*v))

    @Test
    fun latestAndChange() {
        val entries = listOf(e(1, 100, 1L to 72.0, 3L to 21.0), e(2, 200, 1L to 71.0), e(3, 300, 3L to 20.0))
        val w = BodyStats.latest(entries, 1)!!
        assertEquals(71.0, w.value, 0.0)
        assertEquals(72.0, w.previous!!, 0.0)
        assertEquals("▼ 1 kg", BodyStats.change(weight, w, BodyWeightUnit.KILOGRAMS))
        assertEquals("▼ 2.2 lb", BodyStats.change(weight, w, BodyWeightUnit.STONE_POUNDS))
        assertEquals("▼ 1%", BodyStats.change(fat, BodyStats.latest(entries, 3)!!, BodyWeightUnit.KILOGRAMS))
    }

    @Test
    fun seriesIsOldestFirstAndSkipsMissing() {
        val entries = listOf(e(3, 300, 1L to 70.0), e(1, 100, 1L to 72.0), e(2, 200, 3L to 20.0))
        assertEquals(listOf(72.0, 70.0), BodyStats.series(entries, 1).map { it.value })
    }

    @Test
    fun formattingAndParsing() {
        assertEquals("11 st 2.5 lb", BodyStats.format(weight, 71.0, BodyWeightUnit.STONE_POUNDS))
        assertEquals("20%", BodyStats.format(fat, 20.0, BodyWeightUnit.KILOGRAMS))
        assertNull("percent over 100 is refused", BodyStats.parse(fat, "120", BodyWeightUnit.KILOGRAMS))
        val bone = BodyMeasure(kind = MeasureKind.MASS)
        assertEquals(1.0, BodyStats.parse(bone, "2.20462", BodyWeightUnit.STONE_POUNDS)!!, 1e-4)
        assertEquals(2.9, BodyStats.parse(bone, "2,9", BodyWeightUnit.KILOGRAMS)!!, 0.0)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BodyRepositoryTest {
    private lateinit var db: GymDatabase
    private lateinit var body: BodyRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        body = BodyRepository(db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun builtInsAreAddedOnceAndKeepRenames() = runBlocking {
        body.ensureBuiltIns()
        val weight = body.dao.measureByCode("weight")!!
        body.updateMeasure(weight.copy(name = "Body weight"))
        body.ensureBuiltIns()
        assertEquals(4, body.dao.allMeasures().size)
        assertEquals("Body weight", body.dao.measureByCode("weight")!!.name)
    }

    @Test
    fun editingAnEntryReplacesItsReadings() = runBlocking {
        body.ensureBuiltIns()
        val w = body.dao.measureByCode("weight")!!.id
        val fat = body.dao.measureByCode("fat")!!.id
        val id = body.saveEntry(null, 1_765_000_000_000, mapOf(w to 71.0, fat to 20.0))
        body.saveEntry(id, 1_765_000_000_000, mapOf(w to 70.5))
        val values = body.dao.valuesFor(id).associate { it.measureId to it.value }
        assertEquals(mapOf(w to 70.5), values)
        assertEquals(1, body.dao.allEntries().size)
    }

    @Test
    fun measuresWithReadingsAndBuiltInsAreHiddenNotDeleted() = runBlocking {
        body.ensureBuiltIns()
        val bone = body.addMeasure("Bone mass", MeasureKind.MASS, null)
        val bmr = body.addMeasure("BMR", MeasureKind.NUMBER, "kcal")
        body.saveEntry(null, 1_765_000_000_000, mapOf(bone to 2.9))
        body.removeMeasure(bone)
        body.removeMeasure(bmr)
        body.removeMeasure(body.dao.measureByCode("hydration")!!.id)
        assertTrue(body.dao.measure(bone)!!.archived)
        assertNull(body.dao.measure(bmr))
        assertTrue(body.dao.measureByCode("hydration")!!.archived)
        assertEquals(1, body.dao.allValues().size)
    }

    @Test
    fun backupRoundTripIncludesBody() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = BackupManager(context, SettingsRepository(context), db)
        body.ensureBuiltIns()
        val bone = body.addMeasure("Bone mass", MeasureKind.MASS, null)
        body.saveEntry(null, 1_765_000_000_000, mapOf(body.dao.measureByCode("weight")!!.id to 71.0, bone to 2.9))
        val before = manager.exportData()
        val text = BackupCodec.encode(BackupFile(data = before))
        manager.importData(BackupData())
        assertTrue(body.dao.allValues().isEmpty())
        manager.importData((BackupCodec.decode(text) as DecodeResult.Ok).backup.data)
        assertEquals(before, manager.exportData())
    }
}
