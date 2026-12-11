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
