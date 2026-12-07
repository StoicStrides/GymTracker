package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.data.db.BodyMeasure
import com.stoicstrides.exercitium.data.db.MeasureKind
import com.stoicstrides.exercitium.domain.SheetParser
import com.stoicstrides.exercitium.domain.units.Units
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SheetParserTest {
    private val weight = BodyMeasure(id = 1, code = "weight", name = "Weight", kind = MeasureKind.BODY_WEIGHT)
    private val muscle = BodyMeasure(id = 2, code = "muscle", name = "Muscle", kind = MeasureKind.PERCENT)
    private val fat = BodyMeasure(id = 3, code = "fat", name = "Fat", kind = MeasureKind.PERCENT)
    private val hydration = BodyMeasure(id = 4, code = "hydration", name = "Hydration", kind = MeasureKind.PERCENT)
    private val builtIns = listOf(weight, muscle, fat, hydration)

    @Test
    fun theSampleResultSheet() {
        val text = """
            FitQuest
            Body Composition
            8th Nov 2026 12:54 PM
            weight: 71kg
            muscle: 46%  fat: 20%
            hydration: 59%
        """.trimIndent()
        val parsed = SheetParser.parse(text, builtIns)
        assertEquals(mapOf(1L to 71.0, 2L to 46.0, 3L to 20.0, 4L to 59.0), parsed.values)
        assertEquals(LocalDateTime.of(2026, 11, 8, 12, 54), parsed.takenAt)
    }

    @Test
    fun recognitionSlipsAndMissingColons() {
        val parsed = SheetParser.parse("Weight 7l.4 kg\nmuscle:46 %\nFat:2O%", builtIns)
        assertEquals(71.4, parsed.values[1]!!, 1e-9)
        assertEquals(46.0, parsed.values[2]!!, 0.0)
        assertEquals(20.0, parsed.values[3]!!, 0.0)
        assertFalse(4L in parsed.values)
    }

    @Test
    fun poundsAndStones() {
        assertEquals(Units.lbToKg(156.5), SheetParser.parse("Weight: 156.5 lbs", builtIns).values[1]!!, 1e-9)
        assertEquals(Units.stonePoundsToKg(11, 2.5), SheetParser.parse("Weight: 11st 2.5lb", builtIns).values[1]!!, 1e-9)
    }

    @Test
    fun longerLabelsWinAndAreNotReadTwice() {
        val visceral = BodyMeasure(id = 9, code = "custom-1", name = "Visceral fat", kind = MeasureKind.NUMBER)
        val parsed = SheetParser.parse("Visceral fat: 7\nFat: 20%", builtIns + visceral)
        assertEquals(7.0, parsed.values[9]!!, 0.0)
        assertEquals(20.0, parsed.values[3]!!, 0.0)
    }

    @Test
    fun impossiblePercentagesAreLeftOut() {
        assertFalse(3L in SheetParser.parse("Fat: 200%", builtIns).values)
    }

    @Test
    fun numericUkDatesAndMissingDates() {
        assertEquals(LocalDateTime.of(2026, 11, 8, 18, 5), SheetParser.findDateTime("08/11/2026 6:05 pm"))
        assertEquals(LocalDateTime.of(2026, 11, 8, 12, 0), SheetParser.findDateTime("8 November 2026"))
        assertNull(SheetParser.findDateTime("weight: 71kg"))
    }
}
