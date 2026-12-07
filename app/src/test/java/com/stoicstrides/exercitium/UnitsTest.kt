package com.stoicstrides.exercitium

import com.stoicstrides.exercitium.domain.units.BodyWeightUnit
import com.stoicstrides.exercitium.domain.units.DistanceUnit
import com.stoicstrides.exercitium.domain.units.GymWeightUnit
import com.stoicstrides.exercitium.domain.units.StonePounds
import com.stoicstrides.exercitium.domain.units.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitsTest {

    @Test
    fun resultSheetWeightShowsInStoneAndPounds() {
        // 71 kg from the sample result sheet
        assertEquals("11 st 2.5 lb", Units.formatBodyWeight(71.0, BodyWeightUnit.STONE_POUNDS))
        assertEquals("71 kg", Units.formatBodyWeight(71.0, BodyWeightUnit.KILOGRAMS))
    }

    @Test
    fun poundsThatRoundToFourteenCarryIntoTheNextStone() {
        val kg = Units.stonePoundsToKg(10, 13.97)
        assertEquals(StonePounds(11, 0.0), Units.kgToStonePounds(kg))
        assertEquals("11 st 0 lb", Units.formatBodyWeight(kg, BodyWeightUnit.STONE_POUNDS))
    }

    @Test
    fun stonePoundsRoundTrip() {
        for (st in 6..20) for (tenths in 0 until 140 step 5) {
            val lb = tenths / 10.0
            val back = Units.kgToStonePounds(Units.stonePoundsToKg(st, lb))
            assertEquals(StonePounds(st, lb), back)
        }
    }

    @Test
    fun switchingUnitsNeverChangesStoredValue() {
        val stored = 61.235
        val viaLb = Units.gymValueToKg(Units.gymValue(stored, GymWeightUnit.POUNDS), GymWeightUnit.POUNDS)
        assertEquals(stored, viaLb, 1e-9)
    }

    @Test
    fun steppingInPoundsLandsOnWholePounds() {
        var kg = Units.lbToKg(135.0)
        kg = Units.stepGymWeight(kg, GymWeightUnit.POUNDS, 5.0, 1)
        assertEquals("140 lb", Units.formatGymWeight(kg, GymWeightUnit.POUNDS))
        kg = Units.stepGymWeight(kg, GymWeightUnit.POUNDS, 5.0, -3)
        assertEquals("125 lb", Units.formatGymWeight(kg, GymWeightUnit.POUNDS))
    }

    @Test
    fun steppingNeverGoesBelowZero() {
        val kg = Units.stepGymWeight(1.0, GymWeightUnit.KILOGRAMS, 2.5, -1)
        assertEquals(0.0, kg, 0.0)
    }

    @Test
    fun kgFormatting() {
        assertEquals("62.5 kg", Units.formatGymWeight(62.5, GymWeightUnit.KILOGRAMS))
        assertEquals("20 kg", Units.formatGymWeight(20.0, GymWeightUnit.KILOGRAMS))
        assertEquals("1.25 kg", Units.formatGymWeight(1.25, GymWeightUnit.KILOGRAMS))
    }

    @Test
    fun distanceFormatting() {
        assertEquals("5 km", Units.formatDistance(5000.0, DistanceUnit.KILOMETRES))
        assertEquals("1 mi", Units.formatDistance(1609.344, DistanceUnit.MILES))
    }

    @Test
    fun parsingDecimals() {
        assertEquals(71.5, Units.parseDecimal("71,5")!!, 0.0)
        assertEquals(71.5, Units.parseDecimal(" 71.5 ")!!, 0.0)
        assertNull(Units.parseDecimal("abc"))
        assertNull(Units.parseDecimal("-3"))
        assertNull(Units.parseDecimal(""))
    }

    @Test
    fun parsingStonePounds() {
        val expected = Units.stonePoundsToKg(11, 2.5)
        assertEquals(expected, Units.parseStonePounds("11 st 2.5 lb")!!, 1e-9)
        assertEquals(expected, Units.parseStonePounds("11st 2.5")!!, 1e-9)
        assertEquals(expected, Units.parseStonePounds("11 2,5")!!, 1e-9)
        assertEquals(expected, Units.parseStonePounds("11-2.5")!!, 1e-9)
        assertEquals(Units.stonePoundsToKg(11, 0.0), Units.parseStonePounds("11 stone")!!, 1e-9)
        assertNull(Units.parseStonePounds("11 15"))
        assertNull(Units.parseStonePounds("eleven"))
    }

    @Test
    fun matrixStackSteps() {
        val ladder = listOf(14.0, 18.0, 23.0, 25.0, 27.0, 32.0, 37.0, 39.0, 45.0, 52.0, 59.0)
        val kg = GymWeightUnit.KILOGRAMS
        assertEquals(18.0, Units.stepGymWeightLadder(14.0, kg, ladder, 1), 0.0)
        assertEquals(25.0, Units.stepGymWeightLadder(14.0, kg, ladder, 3), 0.0)
        assertEquals(37.0, Units.stepGymWeightLadder(39.0, kg, ladder, -1), 0.0)
        assertEquals("off-stack values join the next rung", 23.0, Units.stepGymWeightLadder(20.0, kg, ladder, 1), 0.0)
        assertEquals(18.0, Units.stepGymWeightLadder(20.0, kg, ladder, -1), 0.0)
        assertEquals("above the stack: plain steps", 61.5, Units.stepGymWeightLadder(59.0, kg, ladder, 1), 0.0)
        assertEquals("coming back down lands on the top rung", 59.0, Units.stepGymWeightLadder(60.0, kg, ladder, -1), 0.0)
        assertEquals("below the stack: plain steps", 11.5, Units.stepGymWeightLadder(14.0, kg, ladder, -1), 0.0)
        assertEquals(14.0, Units.stepGymWeightLadder(12.5, kg, ladder, 1), 0.0)
        assertEquals(0.0, Units.stepGymWeightLadder(1.0, kg, ladder, -1), 0.0)
        assertEquals("empty ladder: plain steps", 22.5, Units.stepGymWeightLadder(20.0, kg, emptyList(), 1), 0.0)
    }
}
