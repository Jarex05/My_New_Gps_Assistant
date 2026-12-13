package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredRouteWarnings
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningDistance
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningEvents
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningLimit
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningPoint
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteWarningDistanceTest {
    @Test
    fun petersburgSpeedWarningTriggersBeforeMileageJumpInBothDirections() {
        val route = readCatalog("moscow-st-petersburg")
        val forward = RouteWarningEvents(route, 1, reverse = false)
        val target = WarningAddress(211, 1)
        forward.addLimit(RouteWarningLimit(7, target, target, null, 25))
        val limit = forward.limits.single()
        val scheduler = MeasuredRouteWarnings()
        assertTrue(scheduler.update(route.atPoint(203100 - 200), 20.0, 50.0, emptyList(), forward.limits).advances.isEmpty())
        assertEquals(listOf(limit), scheduler.update(
            route.atPoint(203150 - 200), 20.0, 50.0, emptyList(), forward.limits
        ).advances)
        assertTrue(scheduler.update(route.atPoint(203151 - 200), 20.0, 50.0, emptyList(), forward.limits).advances.isEmpty())
        assertNull(route.resolve(WarningAddress(208, 1), null, false))

        val reverse = RouteWarningEvents(route, 1, reverse = true)
        val reverseTarget = WarningAddress(205, 10)
        reverse.addLimit(RouteWarningLimit(8, reverseTarget, reverseTarget, null, 25))
        val reverseLimit = reverse.limits.single()
        val afterJump = route.atPoint(209950 - 5000 - 200)
        assertTrue(-reverseLimit.start < afterJump)
        assertTrue(-reverseLimit.start + 2000 > afterJump)
        assertEquals(listOf(reverseLimit), MeasuredRouteWarnings().update(
            reverseLimit.start - 1999, 20.0, 50.0, emptyList(), reverse.limits
        ).advances)
    }

    @Test
    fun krasnokamenskPromptsOnlyForRepeatedPicketsAndWarnsForSelectedBranch() {
        val route = readCatalog("Харанор-Краснокаменск")
        assertEquals(listOf(0, 1), route.sectionsFor(WarningAddress(9, 1)))
        assertEquals(listOf(0, 1), route.sectionsFor(WarningAddress(16, 1)))
        assertEquals(listOf(0), route.sectionsFor(WarningAddress(16, 2)))
        assertEquals(listOf(0), route.sectionsFor(WarningAddress(17, 1)))
        val events = RouteWarningEvents(route, 21, reverse = false)
        val target = WarningAddress(1, 1)
        events.addLimit(RouteWarningLimit(1, target, target, null, 15))
        events.addLimit(RouteWarningLimit(2, target, target, WarningRouteBinding(21, 1), 15))
        events.addLimit(RouteWarningLimit(3, target, target, WarningRouteBinding(22, 0), 15))
        assertEquals(1, events.unresolved)
        assertEquals(2, events.limits.single().id)
        val scheduler = MeasuredRouteWarnings()
        assertTrue(scheduler.update(route.atPoint(1), 20.0, 50.0, events.points, events.limits).advances.isEmpty())
        assertTrue(scheduler.update(route.atPoint(124200), 20.0, 50.0, events.points, events.limits).advances.isEmpty())
        assertEquals(2, scheduler.update(
            route.atPoint(124400), 20.0, 50.0, events.points, events.limits
        ).advances.single().id)
    }

    @Test
    fun neryungriUsesTheLineBeforeTheResetWithoutAnAmbiguousAddress() {
        assertEquals(RouteWarningProfile.NERYUNGRI, RouteWarningProfile.forTitle("Сковородино-Нерюнги"))
        assertNull(RouteWarningProfile.forTitle("Харанор — Приаргунск"))
        val route = readCatalog("Сковородино-Нерюнги")
        assertFalse(route.reverseFor(oddDirection = true))
        assertTrue(route.reverseFor(oddDirection = false))
        val target = WarningAddress(1, 1)
        assertEquals(listOf(1), route.sectionsFor(target))
        val main = route.resolve(WarningAddress(7279, 1), null, false)!!
        val branch = route.resolve(target, null, false)!!
        assertTrue(branch > main)
        assertTrue(branch - route.atPoint(28460) in 1.0..4.0)
    }

    @Test
    fun brakePantographAndCustomFieldUseDistinctPhysicalWindowsWithoutDuplicates() {
        val route = readCatalog("moscow-st-petersburg")
        val address = WarningAddress(211, 1)
        val events = RouteWarningEvents(route, 1, reverse = false)
        val target = route.resolve(address, null, false)!!
        events.addBrake(RouteWarningPoint(1, address, null, "Проба тормозов"))
        events.addPantograph(RouteWarningPoint(1, address, null, ""))
        events.addCustomField(RouteWarningPoint(1, address, null, "Переезд"))
        val scheduler = MeasuredRouteWarnings()
        fun at(remaining: Double) = scheduler.update(target - remaining, 20.0, 50.0, events.points, events.limits)
        assertTrue(at(4100.0).clips.isEmpty())
        val preparation = at(3900.0).clips.single()
        assertEquals(12, preparation.slot)
        assertFalse(preparation.isCurrent(target - 500))
        assertTrue(preparation.isCurrent(target - 501))
        assertFalse(preparation.isCurrent(null))
        assertEquals(listOf(13), at(2900.0).clips.map { it.slot })
        // A GPS update can pass both near thresholds before the target.
        assertEquals(listOf(11, 9), at(450.0).clips.map { it.slot })
        assertTrue(at(449.0).clips.isEmpty())
        assertEquals(listOf(8), at(-4.0).clips.map { it.slot })
        assertTrue(at(-5.0).clips.isEmpty())
    }

    private fun readCatalog(name: String): RouteWarningDistance {
        val relative = "src/main/assets/route_catalog/$name.routepack"
        val file = File(relative).takeIf { it.isFile } ?: File("app/$relative")
        val raw = GZIPInputStream(file.inputStream()).bufferedReader().use { it.readText() }.substringAfterLast('#')
        val points = raw.splitToSequence('/').filter { it.isNotBlank() }
        val count = points.count()
        val iterator = points.iterator()
        return RouteWarningDistance.read(count) { TrackFileFormat.parsePoint(iterator.next()) }
    }
}
