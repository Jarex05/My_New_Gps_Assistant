package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.ActiveLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService.ListOgrFakt1
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveLimitationsTest {
    @Test
    fun repeatedGpsUpdatesKeepOneEntryAndRefreshProgress() {
        val active = ActiveLimitations()
        val limit = ListOgrFakt1(1, 11, 1, 11, 3, 40)
        repeat(3600) { active.put(limit) }

        assertEquals(0, active.snapshot(10001f, false, 50f).single().progressPercent)
        val later = active.snapshot(10151f, false, 50f).single()
        assertTrue(later.progressPercent > 0)
        assertEquals(40, later.speed)
    }

    @Test
    fun updateAndDeleteUseTheIdWithinTheCurrentDirection() {
        val active = ActiveLimitations()
        active.selectDirection(false)
        val first = ListOgrFakt1(1, 11, 1, 11, 3, 40)
        val second = ListOgrFakt1(2, 11, 4, 11, 6, 40)
        active.put(second)
        active.put(first)
        active.update(first.copy(speed = 25))
        assertEquals(listOf(1, 2), active.snapshot(10150f, false, 50f).map { it.idService })
        assertEquals(25, active.snapshot(10150f, false, 50f).first().speed)

        active.retain(setOf(1))
        assertEquals(1, active.snapshot(10150f, false, 50f).single().idService)
        active.remove(1)
        assertTrue(active.snapshot(10150f, false, 50f).isEmpty())

        active.put(first)
        active.selectDirection(true)
        assertTrue(active.snapshot(10150f, true, 50f).isEmpty())
    }
}
