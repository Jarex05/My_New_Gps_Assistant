package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.EvenRoutePicket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EvenRoutePicketTest {
    @Test
    fun firstTwoKilometersResolveTheirPickets() {
        assertEquals(EvenRoutePicket(1, 1), EvenRoutePicket.at(50f))
        assertEquals(EvenRoutePicket(1, 10), EvenRoutePicket.at(999f))
        assertEquals(EvenRoutePicket(2, 1), EvenRoutePicket.at(1001f))
        assertEquals(EvenRoutePicket(2, 6), EvenRoutePicket.at(1550f))
        assertEquals(EvenRoutePicket(2, 10), EvenRoutePicket.at(1999f))
        assertEquals(EvenRoutePicket(3, 1), EvenRoutePicket.at(2001f))
        assertEquals(1501, EvenRoutePicket(2, 6).start)
        assertEquals(1599, EvenRoutePicket(2, 6).end)
    }

    @Test
    fun returningToTheFirstKilometersResolvesTheNewPicket() {
        val positions = listOf(2050f, 2150f, 250f, 1950f, 1050f, 150f, 50f)
        val expected = listOf(3 to 1, 3 to 2, 1 to 3, 2 to 10, 2 to 1, 1 to 2, 1 to 1)
        assertEquals(expected, positions.map { position ->
            val picket = checkNotNull(EvenRoutePicket.at(position))
            picket.kilometer to picket.picket
        })
    }

    @Test
    fun lastSupportedKilometerResolvesWhileMileageDecreases() {
        val positions = listOf(9_999_950f, 9_999_850f, 9_999_050f, 9_998_950f)
        val addresses = positions.map { checkNotNull(EvenRoutePicket.at(it)) }
        assertEquals(
            listOf(EvenRoutePicket(10_000, 10), EvenRoutePicket(10_000, 9),
                EvenRoutePicket(10_000, 1), EvenRoutePicket(9_999, 10)),
            addresses,
        )
        assertEquals(9_999_999, addresses.first().end)
        assertEquals(9_999_901, addresses.first().start)
    }

    @Test
    fun establishedPicketEdgesApplyThroughoutSupportedRange() {
        for (km in 1..10000) {
            for (picket in 1..10) {
                val address = EvenRoutePicket(km, picket)
                val base = (km - 1) * 1000 + (picket - 1) * 100
                assertNull(EvenRoutePicket.at(base.toFloat()))
                assertEquals(address, EvenRoutePicket.at((base + 1).toFloat()))
                assertEquals(address, EvenRoutePicket.at((base + 99).toFloat()))
            }
        }
        assertNull(EvenRoutePicket.at(Float.NaN))
        assertNull(EvenRoutePicket.at(10_000_001f))
    }
}
