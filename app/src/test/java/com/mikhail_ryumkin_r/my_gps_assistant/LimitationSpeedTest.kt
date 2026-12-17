package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.fragments.parseLimitationSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LimitationSpeedTest {
    @Test
    fun manualEntryAcceptsOnlyAnnouncedSpeeds() {
        val allowed = listOf(15, 25, 40, 50, 55, 60, 65, 70, 75)
        assertEquals(allowed, (0..999).mapNotNull { parseLimitationSpeed(it.toString()) })
    }

    @Test
    fun rejectsMissingMalformedAndOverflowingInput() {
        for (input in listOf("", "25.5", "40км", "999999999999999")) {
            assertNull(parseLimitationSpeed(input))
        }
    }
}
