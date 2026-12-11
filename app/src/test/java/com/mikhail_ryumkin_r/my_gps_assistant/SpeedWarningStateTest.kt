package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.SpeedWarningState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedWarningStateTest {
    @Test
    fun separateRestrictionsWithSameSpeedBothWarnInEitherDirection() {
        for (odd in listOf(false, true)) {
            val state = SpeedWarningState()
            val first = if (odd) 20000 else 10000
            val second = if (odd) 10000 else 20000

            assertTrue(state.schedule(1, first, odd, first + 500f, 45.0))
            assertFalse(state.schedule(1, first, odd, first + 500f, 45.0))
            assertFalse(state.schedule(1, first, odd, 15000f, 30.0))
            assertTrue(state.schedule(2, second, odd, second + 500f, 45.0))
        }
    }

    @Test
    fun busyAudioSlotDoesNotMarkWarningAsScheduled() {
        val state = SpeedWarningState()
        assertFalse(state.schedule(1, 10000, false, 10500f, 45.0, available = false))
        assertTrue(state.schedule(1, 10000, false, 10501f, 45.0))
    }

    @Test
    fun slowingDownRearmsOnlyThatRestriction() {
        val state = SpeedWarningState()
        assertTrue(state.schedule(1, 10000, false, 10500f, 39.0))
        assertFalse(state.schedule(1, 10000, false, 10500f, 38.0))
        assertFalse(state.schedule(1, 10000, false, 10500f, 39.0))
        assertFalse(state.schedule(1, 10000, false, 10500f, 37.0))
        assertTrue(state.schedule(1, 10000, false, 10500f, 39.0))
    }

    private fun SpeedWarningState.schedule(
        id: Int,
        base: Int,
        odd: Boolean,
        position: Float,
        speed: Double,
        available: Boolean = true,
    ): Boolean {
        val start = base + if (odd) 999 else 1
        val end = base + if (odd) 1 else 999
        return trySchedule(id, start, end, 40, odd, position, speed, 50f, available)
    }
}
