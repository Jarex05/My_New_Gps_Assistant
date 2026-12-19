package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.LiveMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredPointWarning
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredRouteWarnings
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningDistance
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningEvents
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningLimit
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningPoint
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.useTwoKilometerOpening
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFilePoint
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
    fun mileageChangeKeepsPlayedPointWarningsButRequeuesUnplayedOnes() {
        val scheduler = MeasuredRouteWarnings()
        val points = listOf(
            MeasuredPointWarning(1, 9, 500.0, 500, 0),
            MeasuredPointWarning(2, 11, 800.0, 800, 0),
        )
        val initial = scheduler.update(100.0, 40.0, 50.0, points, emptyList())
        scheduler.onClipAttempt(initial.clips.single { it.slot == 9 }, started = true)
        scheduler.reprojectMileage()
        val recalibrated = points.map { it.copy(target = it.target - 50) }
        val next = scheduler.update(100.0, 40.0, 50.0, recalibrated, emptyList())
        assertEquals(listOf(11), next.clips.map { it.slot })
    }

    @Test
    fun calibrationMovesSpeedAndPointWarningsAndKeepsTailClearanceInRouteMeters() {
        val raw = 6_905_910.0
        val corrected = 6_906_250
        val address = WarningAddress(6908, 10)
        val corrections = RouteMileageCorrections(listOf(MileageMark(raw.toInt(), corrected)))
        val events = RouteWarningEvents(
            null, 1, reverse = false, corrections = corrections, nominalMileage = 6_900_000..6_920_000,
        )
        events.addLimit(RouteWarningLimit(1, address, address, null, 25, temporary = true))
        events.addCustomField(RouteWarningPoint(2, address, null, "Переезд"))
        events.addBrake(RouteWarningPoint(3, address, null, "Проба тормозов"))
        events.addPantograph(RouteWarningPoint(4, address, null, ""))
        val limit = events.limits.single()
        val ahead = limit.limit.metersAhead(raw.toFloat(), raw)
        assertEquals(1651f, ahead, 0f)
        assertFalse(useTwoKilometerOpening(ahead))
        assertEquals(setOf(0, 500, 800, 3000, 4000), events.points.map { it.lead }.toSet())
        assertTrue(events.points.all { it.target == limit.start })
        val clearAt = limit.end + 1044.0
        val scheduler = MeasuredRouteWarnings()
        assertTrue(scheduler.update(clearAt - 1, 25.0, 1044.0, emptyList(), events.limits).clips.none { it.slot == 33 })
        assertEquals(limit, scheduler.update(clearAt, 25.0, 1044.0, emptyList(), events.limits).clips.single().clearedLimit)
        assertEquals(limit.end, events.lastTemporaryEnd!!, 0.0)
    }

    @Test
    fun reverseTravelUsesCorrectedEndAndCannotClearAtTheOldBoundary() {
        val address = WarningAddress(10, 4)
        val corrections = RouteMileageCorrections(listOf(MileageMark(9_200, 9_350)))
        val events = RouteWarningEvents(null, 1, reverse = true, corrections = corrections, nominalMileage = 0..15_000)
        events.addLimit(RouteWarningLimit(1, address, address, null, 25, temporary = true))
        val limit = events.limits.single()
        val oldClearance = -9_301.0 + 1_044
        val scheduler = MeasuredRouteWarnings()
        fun at(position: Double) = scheduler.update(position, 25.0, 1_044.0, emptyList(), events.limits)
        assertTrue(at(oldClearance - 1).clips.none { it.slot == 33 })
        assertTrue(at(oldClearance).clips.none { it.slot == 33 })
        assertEquals(limit, at(oldClearance + 150).clips.single().clearedLimit)
    }

    @Test
    fun correctedAddressResolutionKeepsBranchBindingAndPhysicalDistance() {
        var index = 0
        val route = RouteWarningDistance.read(900) {
            val raw = if (index < 500) index + 1000 else index - 500
            TrackFilePoint(0.0, index++ * 0.00001, raw.toDouble())
        }
        val corrections = RouteMileageCorrections(
            listOf(MileageMark(1150, 1100, section = 0), MileageMark(1250, 1250, section = 0)),
            route.mileageRanges(),
        )
        val first = WarningAddress(2, 2)
        val second = WarningAddress(1, 2)
        val corrected = route.resolveRange(first, second, 0, false, 1, corrections, true)!!
        val expected = route.atPoint(150) + (route.atPoint(151) - route.atPoint(150)) * (2.0 / 3.0)
        assertEquals(expected, corrected.first, 0.0001)
        assertEquals(route.atPoint(699), corrected.second, 0.0001)
        assertEquals(route.atPoint(601), route.resolve(second, 1, false,
            corrections = corrections, correctionsBySection = true)!!, 0.0001)
    }

    @Test
    fun lastTemporaryLimitIsChosenByTailClearanceInEachDirection() {
        val route = readCatalog("moscow-st-petersburg")
        val first = WarningAddress(205, 1)
        val second = WarningAddress(211, 1)
        for (reverse in listOf(false, true)) {
            val events = RouteWarningEvents(route, 1, reverse)
            val start = if (reverse) second else first
            val end = if (reverse) first else second
            events.addLimit(RouteWarningLimit(1, start, end, null, 25, temporary = true))
            events.addLimit(RouteWarningLimit(2, start, start, null, 40, temporary = true))
            events.addLimit(RouteWarningLimit(3, end, end, null, 50))
            val temporary = events.limits.single { it.id == 1 }
            assertEquals(temporary.end, events.lastTemporaryEnd!!, 0.0)
            val scheduler = MeasuredRouteWarnings()
            val clearAt = temporary.end + 1044.0
            fun at(position: Double) = scheduler.update(position, 0.0, 1044.0, events.points, events.limits).clips
            assertTrue(at(clearAt - 1).none { it.slot == 33 })
            assertEquals(setOf(1, 3), at(clearAt).mapNotNull { it.clearedLimit?.id }.toSet())
            assertTrue(at(clearAt + 1).none { it.slot == 33 })
        }
    }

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
        val route = readCatalog("Борзя-Краснокаменск")
        assertEquals(listOf(1, 2), route.sectionsFor(WarningAddress(9, 1)))
        assertEquals(listOf(1, 2), route.sectionsFor(WarningAddress(16, 1)))
        assertEquals(listOf(1), route.sectionsFor(WarningAddress(16, 2)))
        assertEquals(listOf(1), route.sectionsFor(WarningAddress(17, 1)))
        val events = RouteWarningEvents(route, 21, reverse = false)
        val target = WarningAddress(1, 1)
        events.addLimit(RouteWarningLimit(1, target, target, null, 15))
        events.addLimit(RouteWarningLimit(2, target, target, WarningRouteBinding(21, 2), 15))
        events.addLimit(RouteWarningLimit(3, target, target, WarningRouteBinding(22, 0), 15))
        assertEquals(1, events.unresolved)
        assertEquals(2, events.limits.single().id)
        val scheduler = MeasuredRouteWarnings()
        assertTrue(scheduler.update(route.atPoint(1), 20.0, 50.0, events.points, events.limits).advances.isEmpty())
        assertTrue(scheduler.update(route.atPoint(40679 + 124200), 20.0, 50.0, events.points, events.limits).advances.isEmpty())
        assertEquals(2, scheduler.update(
            route.atPoint(40679 + 124400), 20.0, 50.0, events.points, events.limits
        ).advances.single().id)
    }

    @Test
    fun neryungriKeepsSavedAndLiveOffsetsOnTheirSideOfGorely() {
        val profile = checkNotNull(RouteWarningProfile.forTitle("Сковородино — Нерюнгри"))
        assertTrue(profile.mileageUsesSections)
        val route = readCatalog("Сковородино-Нерюнги")
        val ranges = route.mileageRanges()
        assertEquals(listOf(7277240..7305700, 0..408300), ranges)
        assertEquals(0, route.sectionAt(28460))
        assertEquals(1, route.sectionAt(28461))
        // Existing marks from before the split have no section.
        val main = RouteMileageCorrections(listOf(MileageMark(7280000, 7279660)), ranges)
        assertEquals(7276900.0, main.correctedMeters(7277240.0, 0), 0.001)
        assertEquals(0.0, main.correctedMeters(0.0, 1), 0.001)
        val branch = RouteMileageCorrections(listOf(MileageMark(1000, 1050)), ranges)
        assertEquals(7277240.0, branch.correctedMeters(7277240.0, 0), 0.001)
        assertEquals(408350.0, branch.correctedMeters(408300.0, 1), 0.001)
        val live = LiveMileageCorrections()
        live.read(7277800.0, 0)
        live.update(main, 7277800.0, 0)
        assertEquals(7277290.0, live.read(7277460.0, 0), 0.001)
        assertEquals(0.0, live.read(0.0, 1), 0.001)
        assertEquals(7276900.0, live.read(7277240.0, 0), 0.001)
        for (odd in listOf(false, true)) {
            val reverse = route.reverseFor(odd)
            for ((address, section, offsets) in listOf(
                Triple(WarningAddress(7279, 1), 0, branch),
                Triple(WarningAddress(1, 1), 1, main),
            )) {
                val original = route.resolve(address, section, reverse)!!
                val actual = route.resolve(address, section, reverse, corrections = offsets,
                    correctionsBySection = profile.mileageUsesSections)!!
                assertEquals(original, actual, 0.001)
            }
        }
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

    @Test
    fun gpsLossRequeuesOnlyPointWarningsThatDidNotStart() {
        val route = readCatalog("moscow-st-petersburg")
        val address = WarningAddress(211, 1)
        val events = RouteWarningEvents(route, 1, reverse = false)
        val target = route.resolve(address, null, false)!!
        events.addBrake(RouteWarningPoint(1, address, null, "Проба тормозов"))
        events.addPantograph(RouteWarningPoint(1, address, null, ""))
        val scheduler = MeasuredRouteWarnings()
        val position = target - 2950.0
        val initial = scheduler.update(position, 20.0, 50.0, events.points, emptyList()).clips
        val brake = initial.single { it.slot == 12 }
        val pantograph = initial.single { it.slot == 13 }
        scheduler.onClipAttempt(brake, started = true)
        scheduler.dropQueuedPoints()

        assertEquals(listOf(pantograph), scheduler.update(
            position, 20.0, 50.0, events.points, emptyList()
        ).clips)
        scheduler.update(position, 20.0, 50.0, events.points.filter { it.slot != 13 }, emptyList())
        assertFalse(scheduler.isClipCurrent(pantograph, position))
    }

    @Test
    fun limitsCrossMileageResetInBothDirectionsWithTheirSavedEndpoints() {
        data class Crossing(val file: String, val from: WarningAddress, val to: WarningAddress, val section: Int)
        val routes = listOf(
            Crossing("Борзя-Краснокаменск", WarningAddress(127, 2), WarningAddress(1, 1), 1),
            Crossing("Борзя-Краснокаменск", WarningAddress(6583, 6), WarningAddress(1, 1), 0),
            Crossing("Борзя-Приаргунск", WarningAddress(6583, 6), WarningAddress(1, 1), 0),
            Crossing("Сковородино-Нерюнги", WarningAddress(7278, 3), WarningAddress(1, 1), 0),
        )
        for ((file, main, branch, section) in routes) {
            val route = readCatalog(file)
            for (reverse in listOf(false, true)) {
                val start = if (reverse) branch else main
                val finish = if (reverse) main else branch
                val options = route.rangeSections(start, finish, reverse)
                val startSection = if (reverse) section + 1 else section
                val finishSection = if (reverse) section else section + 1
                val crossReset = options.single { it.start == startSection && it.finish == finishSection }
                if (file == "Борзя-Краснокаменск" && section == 0) {
                    assertEquals(2, options.size)
                } else {
                    assertEquals(1, options.size)
                }
                val events = RouteWarningEvents(route, 3, reverse)
                val binding = WarningRouteBinding(3, crossReset.start, crossReset.finish)
                events.addLimit(RouteWarningLimit(5, start, finish, binding, 25))
                val limit = events.limits.single()
                assertTrue(file, limit.end - limit.start in 1.0..450.0)
                val frame = MeasuredRouteWarnings().update(
                    limit.start - 1995, 20.0, 50.0, emptyList(), events.limits,
                )
                assertEquals(listOf(limit), frame.advances)
            }
        }
    }

    @Test
    fun petersburgAcrossShortcutUsesPhysicalLengthInSpeech() {
        val route = readCatalog("moscow-st-petersburg")
        val beforeShortcut = WarningAddress(205, 1)
        val afterShortcut = WarningAddress(210, 10)
        val missing = WarningAddress(210, 1)
        assertTrue(route.rangeSections(beforeShortcut, missing, reverse = false).isEmpty())
        assertTrue(route.rangeSections(missing, beforeShortcut, reverse = true).isEmpty())
        for (reverse in listOf(false, true)) {
            val start = if (reverse) afterShortcut else beforeShortcut
            val finish = if (reverse) beforeShortcut else afterShortcut
            val section = route.rangeSections(start, finish, reverse).single()
            val events = RouteWarningEvents(route, 3, reverse)
            events.addLimit(RouteWarningLimit(5, start, finish, WarningRouteBinding(3, section.start, section.finish), 25))
            val event = events.limits.single()
            val length = event.end - event.start
            assertEquals(1117.3, length, 0.1)
            assertTrue(event.limit.speechParts().section.endsWith("Длиной один километр сто метров."))
        }
    }

    @Test
    fun mileageCorrectionsAreIndependentAtTheSameAddressOnBothBranches() {
        val route = readCatalog("Борзя-Краснокаменск")
        val ranges = route.mileageRanges()
        val firstPicket = WarningAddress(9, 1)
        val common = 40679 + 8001
        val branch = 40679 + 126292 + 8001
        assertEquals(route.atPoint(common), route.resolve(firstPicket, 1, false)!!, 0.001)
        assertEquals(route.atPoint(branch), route.resolve(firstPicket, 2, false)!!, 0.001)
        assertEquals(1, route.sectionAt(common))
        assertEquals(2, route.sectionAt(branch))
        val old = MileageMark(8001, 8121)
        val legacy = RouteMileageCorrections(listOf(old, MileageMark(20_000, 20_050)), ranges)
        assertEquals(8051.0, legacy.correctedMeters(8001.0, 1), 0.001)
        assertEquals(8001.0, legacy.correctedMeters(8001.0, 2), 0.001)
        assertEquals(20_050.0, legacy.correctedMeters(20_000.0, 1), 0.001)
        val marks = listOf(old.copy(section = 1), MileageMark(8001, 7951, section = 2))
        assertTrue(RouteMileageCorrections.isValid(marks))
        val corrections = RouteMileageCorrections(marks, ranges)
        assertEquals(8121.0, corrections.correctedMeters(8001.0, 1), 0.001)
        assertEquals(7951.0, corrections.correctedMeters(8001.0, 2), 0.001)
        val remaining = RouteMileageCorrections(marks.drop(1), ranges)
        assertEquals(8001.0, remaining.correctedMeters(8001.0, 1), 0.001)
        assertEquals(7951.0, remaining.correctedMeters(8001.0, 2), 0.001)
    }

    @Test
    fun mileageCorrectionsStayOnTheirSideOfTheKharanorReset() {
        for ((file, title) in listOf(
            "Борзя-Краснокаменск" to "Борзя — Краснокаменск",
            "Борзя-Приаргунск" to "Борзя — Приаргунск",
        )) {
            val profile = checkNotNull(RouteWarningProfile.forTitle(title))
            assertTrue(profile.mileageUsesSections)
            assertEquals("Борзя — Харанор", profile.sectionName(0))
            val route = readCatalog(file)
            val ranges = route.mileageRanges()
            assertEquals(6541900..6582578, ranges.first())
            assertEquals(0, ranges[1].first)
            assertEquals(0, route.sectionAt(40678))
            assertEquals(1, route.sectionAt(40679))
            assertTrue(route.atPoint(40679) - route.atPoint(40678) in 10.0..12.0)
            val before = MileageMark(6582578, 6582628, section = 0)
            val after = MileageMark(0, 30, section = 1)
            val beforeOnly = RouteMileageCorrections(listOf(before), ranges)
            assertEquals(0.0, beforeOnly.correctedMeters(0.0, 1), 0.001)
            val afterOnly = RouteMileageCorrections(listOf(after), ranges)
            assertEquals(6582578.0, afterOnly.correctedMeters(6582578.0, 0), 0.001)
            val corrections = RouteMileageCorrections(listOf(before, after), ranges)
            assertEquals(6582628.0, corrections.correctedMeters(6582578.0, 0), 0.001)
            assertEquals(30.0, corrections.correctedMeters(0.0, 1), 0.001)
        }
    }

    @Test
    fun allMeasuredWarningTypesUsePhysicalPositionsAtKharanor() {
        val customFields = listOf(
            "Нейтральная вставка", "Посадка бригады", "Высадка бригады", "Включите саут",
            "Выключите саут", "Впереди блокпост", "Правильность пути", "Переезд",
        )
        for (file in listOf("Борзя-Краснокаменск", "Борзя-Приаргунск")) {
            val route = readCatalog(file)
            for (reverse in listOf(false, true)) {
                val address = if (reverse) WarningAddress(6583, 6) else WarningAddress(1, 1)
                val binding = WarningRouteBinding(1, if (reverse) 0 else 1)
                val events = RouteWarningEvents(route, 1, reverse)
                customFields.forEachIndexed { index, kind ->
                    events.addCustomField(RouteWarningPoint(index, address, binding, kind))
                }
                events.addBrake(RouteWarningPoint(9, address, binding, "Проба тормозов"))
                events.addBrake(RouteWarningPoint(10, address, binding, "Оживление тормозов"))
                events.addPantograph(RouteWarningPoint(11, address, binding, ""))
                val target = events.points.first().target
                val scheduler = MeasuredRouteWarnings()
                fun at(before: Int) = scheduler.update(target - before, 25.0, 1044.0, events.points, emptyList())
                    .clips.map { it.slot }.sorted()
                assertTrue(at(4001).isEmpty())
                assertEquals(listOf(12, 12), at(3995))
                assertEquals(listOf(13), at(2995))
                assertEquals(listOf(11), at(795))
                assertEquals(listOf(9, 10), at(495))
                assertEquals((1..8).toList(), at(-5))
                assertTrue(at(-10).isEmpty())
            }
        }
    }

    @Test
    fun importedPantographSchedulesPreparationAndLoweringSeparately() {
        val route = readCatalog("moscow-st-petersburg")
        val address = WarningAddress(211, 1)
        val events = RouteWarningEvents(route, 1, reverse = false)
        val target = route.resolve(address, null, false)!!
        events.addPantograph(RouteWarningPoint(1, address, null, ""))
        val scheduler = MeasuredRouteWarnings()
        fun at(remaining: Double) = scheduler.update(target - remaining, 20.0, 50.0, events.points, emptyList())
            .clips.map { it.slot }
        assertEquals(listOf(13), at(3000.0))
        assertTrue(at(2900.0).isEmpty())
        assertTrue(at(801.0).isEmpty())
        assertEquals(listOf(11), at(800.0))
        assertTrue(at(799.0).isEmpty())
        assertTrue(at(-10.0).isEmpty())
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
