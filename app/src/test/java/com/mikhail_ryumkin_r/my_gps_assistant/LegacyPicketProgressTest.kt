package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.LegacyPicketProgress
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningEvents
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningPoint
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.atLegacyTrigger
import org.junit.Assert.*
import org.junit.Test

class LegacyPicketProgressTest {
    @Test
    fun bothCommandsAreEligibleOnTheFirstFixInTheirSharedPicket() {
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(null, 1, odd, nominalMileage = 0..100_000)
            events.addBrake(RouteWarningPoint(1, WarningAddress(23, if (odd) 5 else 6), null, "Проба тормозов"))
            events.addPantograph(RouteWarningPoint(1, WarningAddress(23, if (odd) 2 else 9), null, ""))
            val trigger = if (odd) -22_999 else 22_001
            val points = events.points.atLegacyTrigger(trigger, emptySet())
            assertEquals(listOf(9, 11), points.map { it.slot })
            assertEquals(listOf(11), events.points.atLegacyTrigger(
                trigger, setOf(checkNotNull(points.first().playbackKey)),
            ).map { it.slot })
        }
    }

    @Test
    fun skippedPicketReleasesEveryCategoryAndArmsTheNextInBothDirections() {
        for (odd in listOf(false, true)) {
            val sign = if (odd) -1 else 1
            fun address(step: Int) = if (odd) 12999 + step * sign * 100 else 10001 + step * 100
            for (category in 0 until 8) {
                val progress = LegacyPicketProgress()
                val queues = List(8) { mutableListOf<Int>() }
                val candidates = List(8) { if (it == category) listOf(address(1), address(3)) else emptyList() }
                progress.advance(address(0), odd, queues)
                progress.arm(address(0), odd, queues, candidates, false)
                assertEquals(listOf(address(1)), queues[category])
                val skipped = progress.advance(address(2), odd, queues)
                assertTrue(skipped!!.contains((sign * address(1)).toDouble()))
                assertTrue(queues.all { it.isEmpty() })
                progress.arm(address(2), odd, queues, candidates, true)
                assertEquals(listOf(address(3)), queues[category])
            }
        }
    }

    @Test
    fun arrivingDirectlyAtTheNextWarningArmsItOnlyOnce() {
        for (odd in listOf(false, true)) {
            val first = if (odd) 11999 else 10001
            val sign = if (odd) -1 else 1
            val current = first + sign * 200
            val progress = LegacyPicketProgress()
            val queues = List(8) { mutableListOf<Int>() }
            val candidates = List(8) { if (it == 2) listOf(current) else emptyList() }
            progress.advance(first, odd, queues)
            val skipped = progress.advance(current, odd, queues)
            progress.arm(current, odd, queues, candidates, skipped != null)
            assertEquals(listOf(current), queues[2])
            queues[2].clear()
            val repeat = progress.advance(current, odd, queues)
            assertNull(repeat)
            progress.arm(current, odd, queues, candidates, repeat != null)
            assertTrue(queues.all { it.isEmpty() })
        }
    }

    @Test
    fun normalPicketAdvancePreservesAlreadyScheduledCurrentWarning() {
        val progress = LegacyPicketProgress()
        val queues = List(8) { mutableListOf<Int>() }
        queues[0].add(10101)
        progress.advance(10001, false, queues)
        assertNull(progress.advance(10101, false, queues))
        assertEquals(listOf(10101), queues[0])
    }
}
