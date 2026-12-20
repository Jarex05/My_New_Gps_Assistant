package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.AdvanceLimitation
import com.mikhail_ryumkin_r.my_gps_assistant.db.matchesPermanentLimitScope
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Parser
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Row
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61SectionOrder
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.LiveMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredClip
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredPointWarning
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredRouteWarnings
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredSpeedWarning
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.NavigationClipPriority
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.navigationClipPlaybackIntervalMillis
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningDistance
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningEvents
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningLimit
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningPoint
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.mergeMatchingSpeedWarnings
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.SPEED_APPROACH_SLOT
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.useTwoKilometerOpening
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.isNavigationMoving
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFilePoint
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import java.io.File
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet

class RouteWarningDistanceTest {
    @Test
    fun onlyCatalogTracksUseBuiltInWarningProfiles() {
        for (title in listOf("Сковородино-Нерюнги", "СКОВОРОДИНО — НЕРЮНГИ", "Борзя — Приаргунск")) {
            val recorded = TrackItemChet(1, title, "1", "50.0, 120.0, 1000.0 / ")
            assertNull(RouteWarningProfile.forTrack(recorded))
            assertEquals(RouteWarningProfile.forTitle(title),
                RouteWarningProfile.forTrack(recorded.copy(fromCatalog = true)))
        }
    }

    @Test
    fun stationaryNavigationKeepsTheAdvanceWarningAndLeavesCrossingsForMovement() {
        assertFalse(isNavigationMoving(0f))
        assertFalse(isNavigationMoving(0.4f))
        assertTrue(isNavigationMoving(0.41f))
        for (odd in listOf(false, true)) {
            val scheduler = MeasuredRouteWarnings()
            val crossing = MeasuredPointWarning(1, 8, 2000.0, 0, -99)
            val limit = MeasuredSpeedWarning(2, AdvanceLimitation(40, 4, 1, 4, 1, odd), 3000.0, 3099.0)
            val points = listOf(crossing)
            val limits = listOf(limit)
            val stopped = scheduler.stationaryFrame(2000.0, 50.0, points, limits)
            assertEquals(limits, stopped.advances)
            assertEquals(limits, stopped.active)
            assertTrue(stopped.clips.isEmpty())
            assertFalse(useTwoKilometerOpening(1000f))
            assertTrue(scheduler.stationaryFrame(2002.0, 50.0, points, limits).clips.isEmpty())
            val moving = scheduler.update(2003.0, 5.0, 50.0, points, limits)
            assertEquals(listOf(8), moving.clips.map { it.slot })
        }
    }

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
    fun mileageChangeKeepsWaitingCrossingWithoutRepeatingItOutsideTheNewWindow() {
        for (odd in listOf(false, true)) {
            val source = RouteWarningPoint(1, WarningAddress(9, 1), WarningRouteBinding(7, 1), "Переезд")
            val point = MeasuredPointWarning(1, 8, 200.0, 0, -99, source)
            val scheduler = MeasuredRouteWarnings()
            val queued = scheduler.update(202.0, 40.0, 50.0, listOf(point), emptyList()).clips.single()
            scheduler.reprojectMileage()
            val moved = point.copy(target = 100.0)
            val rebound = checkNotNull(scheduler.rebindQueuedClip(queued, listOf(moved), emptyList(), 50.0))
            assertEquals(queued.point!!.playbackKey, rebound.point!!.playbackKey)
            assertTrue(scheduler.update(202.0, 40.0, 50.0, listOf(moved), emptyList()).clips.isEmpty())
            assertTrue(scheduler.isClipCurrent(rebound, 202.0))
            scheduler.onClipAttempt(rebound, started = true)
            assertTrue(scheduler.update(110.0, 40.0, 50.0, listOf(moved), emptyList()).clips.isEmpty())
            assertNull(scheduler.rebindQueuedClip(queued, emptyList(), emptyList(), 50.0))

            val warning = MeasuredSpeedWarning(3, AdvanceLimitation(40, 9, 1, 9, 1, odd), 200.0, 299.0)
            val scheduler2 = MeasuredRouteWarnings()
            val approach = scheduler2.update(180.0, 50.0, 50.0, emptyList(), listOf(warning))
                .clips.single { it.slot == SPEED_APPROACH_SLOT }
            val earlier = warning.copy(start = 150.0, end = 249.0)
            scheduler2.reprojectMileage()
            val reboundApproach = checkNotNull(scheduler2.rebindQueuedClip(approach, emptyList(), listOf(earlier), 50.0))
            scheduler2.update(180.0, 50.0, 50.0, emptyList(), listOf(earlier))
            assertFalse(scheduler2.isClipCurrent(reboundApproach, 180.0))
        }
    }

    @Test
    fun mileageChangePreservesWaitingTailAndDoesNotScheduleAnotherToneForTheSamePassage() {
        val warning = MeasuredSpeedWarning(3, AdvanceLimitation(40, 9, 1, 9, 1, false), 200.0, 299.0, true)
        val scheduler = MeasuredRouteWarnings()
        scheduler.update(348.0, 25.0, 50.0, emptyList(), listOf(warning))
        val tail = scheduler.update(349.0, 25.0, 50.0, emptyList(), listOf(warning)).clips.single()
        scheduler.reprojectMileage()
        val moved = warning.copy(start = 250.0, end = 349.0)
        val rebound = checkNotNull(scheduler.rebindQueuedClip(tail, emptyList(), listOf(moved), 50.0))
        assertEquals(moved, rebound.clearedLimit)
        assertTrue(scheduler.update(398.0, 25.0, 50.0, emptyList(), listOf(moved)).clips.isEmpty())
        assertTrue(scheduler.update(399.0, 25.0, 50.0, emptyList(), listOf(moved)).clips.isEmpty())
        assertTrue(scheduler.isClipCurrent(rebound, 399.0))
    }

    @Test
    fun gpsRecoveryRestoresAWaitingTailOnlyPastItsCurrentClearance() {
        for (odd in listOf(false, true)) {
            val scheduler = MeasuredRouteWarnings()
            val warning = MeasuredSpeedWarning(3, AdvanceLimitation(40, 9, 1, 9, 1, odd), 200.0, 299.0, true)
            val limits = listOf(warning)
            val clearance = 1044.0
            val tail = warning.end + clearance
            scheduler.update(tail - 1, 25.0, clearance, emptyList(), limits)
            val original = scheduler.update(tail, 25.0, clearance, emptyList(), limits).clips.single()
            scheduler.dropQueuedPoints()
            scheduler.resetAdvance()
            assertNull(scheduler.recoverWaitingTail(warning, tail - 1, clearance))
            val restored = scheduler.recoverWaitingTail(warning, tail + 100, clearance)
            assertEquals(original, restored)
            val after = scheduler.update(tail + 100, 25.0, clearance, emptyList(), limits)
            assertTrue(after.clips.isEmpty())
            scheduler.update(tail + 101, 25.0, clearance, emptyList(), emptyList())
            assertFalse(scheduler.isClipCurrent(checkNotNull(restored), tail + 101))

            val beforeBoundary = MeasuredRouteWarnings()
            beforeBoundary.update(tail - 1, 25.0, clearance, emptyList(), limits)
            assertEquals(original, beforeBoundary.update(tail, 25.0, clearance, emptyList(), limits).clips.single())
            assertNull(beforeBoundary.recoverWaitingTail(warning, tail - 1, clearance))
            beforeBoundary.update(tail - 1, 25.0, clearance, emptyList(), limits)
            assertEquals(original, beforeBoundary.update(tail, 25.0, clearance, emptyList(), limits).clips.single())
        }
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
    fun du61UsesActualTravelOrderAfterGorelyInBothDirections() {
        val route = readCatalog("Сковородино-Нерюнги")
        for (odd in listOf(false, true)) {
            val reverse = route.reverseFor(odd)
            for (km in listOf(9, 20, 7279)) {
                val low = WarningAddress(km, 1)
                val high = WarningAddress(km, 3)
                val start = if (odd) high else low
                val finish = if (odd) low else high
                val events = RouteWarningEvents(route, 1, reverse, odd)
                events.addLimit(RouteWarningLimit(1, start, finish, null, 40,
                    temporary = true, importedDu61 = true))
                val warning = events.limits.single()
                val actualStart = if (km < 100) finish else start
                val actualFinish = if (km < 100) start else finish
                assertEquals(actualStart.picket, warning.limit.startPicket)
                assertEquals(actualFinish.picket, warning.limit.endPicket)
                assertTrue(warning.start < warning.end)
                assertEquals(warning.end, events.lastTemporaryEnd!!, 0.0)
                assertEquals(0, events.unresolved)
                val scheduler = MeasuredRouteWarnings()
                assertEquals(listOf(warning), scheduler.update(warning.start - 2000, 60.0,
                    50.0, emptyList(), events.limits).advances)
                scheduler.update(warning.end + 49, 40.0, 50.0, emptyList(), events.limits)
                assertEquals(warning, scheduler.update(warning.end + 50, 40.0, 50.0,
                    emptyList(), events.limits).clips.single { it.slot == 33 }.clearedLimit)
            }
        }
    }

    @Test
    fun du61DoesNotGuessAnAmbiguousSectionOrReverseManualLimits() {
        val route = readCatalog("Сковородино-Нерюнги")
        val manual = RouteWarningEvents(route, 1, route.reverseFor(true), true)
        manual.addLimit(RouteWarningLimit(1, WarningAddress(9, 3), WarningAddress(9, 1), null, 40))
        assertTrue(manual.limits.isEmpty())
        val borzya = readCatalog("Борзя-Краснокаменск")
        val ambiguous = RouteWarningEvents(borzya, 1, borzya.reverseFor(false), false)
        ambiguous.addLimit(RouteWarningLimit(2, WarningAddress(9, 1), WarningAddress(9, 3), null, 40,
            temporary = true, importedDu61 = true))
        assertTrue(ambiguous.limits.isEmpty())
        assertEquals(1, ambiguous.unresolved)
        assertNull(ambiguous.lastTemporaryEnd)
    }

    @Test
    fun temporaryCompletionWaitsForTheLastImportedLimitAfterGorely() {
        val route = readCatalog("Сковородино-Нерюнги")
        val low = WarningAddress(20, 1)
        val high = WarningAddress(20, 3)
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(route, 1, route.reverseFor(odd), odd)
            val earlier = WarningAddress(if (odd) 17 else 25, 1)
            val laterPermanent = WarningAddress(if (odd) 26 else 16, 1)
            events.addLimit(RouteWarningLimit(1, earlier, earlier, null, 25, temporary = true))
            events.addLimit(RouteWarningLimit(2, if (odd) high else low, if (odd) low else high,
                null, 40, temporary = true, importedDu61 = true))
            events.addLimit(RouteWarningLimit(3, laterPermanent, laterPermanent, null, 50))

            val (first, last, permanent) = events.limits
            assertTrue(first.end < last.end)
            assertTrue(last.end < permanent.end)
            assertEquals(last.end, events.lastTemporaryEnd!!, 0.0)
            val scheduler = MeasuredRouteWarnings()
            val clearance = 1_044.0
            fun at(position: Double) =
                scheduler.update(position, 0.0, clearance, emptyList(), events.limits).clips
            fun completionTail(position: Double) = at(position).singleOrNull {
                it.clearedLimit?.temporary == true && it.clearedLimit.end == events.lastTemporaryEnd
            }?.clearedLimit

            at(first.end + clearance - 1)
            assertNull(completionTail(first.end + clearance))
            assertNull(completionTail(last.end + clearance - 1))
            assertEquals(last, completionTail(last.end + clearance))
        }
    }

    @Test
    fun unresolvedTemporaryLimitsOnTheRouteBlockCompletion() {
        val route = readCatalog("Сковородино-Нерюнги")
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(route, 1, route.reverseFor(odd), odd)
            val branch = WarningAddress(20, 1)
            val main = WarningAddress(7279, 1)
            val (start, end) = if (odd) branch to main else main to branch
            events.addLimit(RouteWarningLimit(1, branch, branch, null, 25, temporary = true))
            events.addLimit(RouteWarningLimit(2, start, end, null, 40))
            assertEquals(0, events.unresolved)
            assertEquals(events.limits.single().end, events.lastTemporaryEnd!!, 0.0)

            events.addLimit(RouteWarningLimit(3, start, end, null, 40,
                temporary = true, importedDu61 = true))
            assertEquals(1, events.unresolved)
            assertEquals(1, events.limits.size)
            assertNull(events.lastTemporaryEnd)
        }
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
        assertTrue(preparation.isCurrent(target - 500))
        assertTrue(preparation.isCurrent(target - 501))
        assertTrue(preparation.isCurrent(target))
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

                val odd = listOf(false, true).single { route.reverseFor(it) == reverse }
                val low = minOf(main, branch, compareBy(WarningAddress::kilometer, WarningAddress::picket))
                val high = if (low == main) branch else main
                val (pdfStart, pdfFinish) = if (odd) high to low else low to high
                val choices = route.du61ResetRangeChoices(pdfStart, pdfFinish, reverse)
                val selected = choices.single { it.sections == crossReset }
                assertEquals(file, pdfStart != start, selected.reverseAddresses)
                val imported = RouteWarningEvents(route, 3, reverse, odd)
                imported.addLimit(RouteWarningLimit(5,
                    if (selected.reverseAddresses) pdfFinish else pdfStart,
                    if (selected.reverseAddresses) pdfStart else pdfFinish,
                    binding, 25, temporary = true, importedDu61 = true))
                val saved = imported.limits.single()
                assertEquals(file, 0, imported.unresolved)
                assertEquals(file, limit.start, saved.start, 0.0)
                assertEquals(file, limit.end, saved.end, 0.0)
                assertEquals(file, start.kilometer, saved.limit.startKm)
                val scheduler = MeasuredRouteWarnings()
                val tail = saved.end + 71 * 14 + 50
                assertTrue(scheduler.update(tail - 1, 0.0, 1044.0, emptyList(), imported.limits)
                    .clips.none { it.slot == 33 })
                assertEquals(saved, scheduler.update(tail, 0.0, 1044.0, emptyList(), imported.limits)
                    .clips.single { it.slot == 33 }.clearedLimit)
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
    fun borzyaTemporaryCompletionFollowsTrainTailAcrossEveryMileageReset() {
        val kharanor = WarningAddress(6583, 6)
        val urulyunguy = WarningAddress(127, 2)
        val firstPicket = WarningAddress(1, 1)
        val routes = mapOf(
            "Борзя-Приаргунск" to listOf(kharanor),
            "Борзя-Краснокаменск" to listOf(kharanor, urulyunguy),
        )
        val clearance = 71 * 14.0 + 50.0
        for ((file, beforeResets) in routes) {
            val route = readCatalog(file)
            assertEquals(file, beforeResets.size + 1, route.mileageRanges().size)
            for (odd in listOf(false, true)) {
                val reverse = route.reverseFor(odd)
                for ((section, beforeReset) in beforeResets.withIndex()) {
                    val context = "$file, section ${section + 1}, odd=$odd"
                    val events = RouteWarningEvents(route, 1, reverse, odd)
                    // Insert in catalogue order in both directions.
                    events.addLimit(RouteWarningLimit(1, beforeReset, beforeReset,
                        WarningRouteBinding(1, section), 40, temporary = true))
                    events.addLimit(RouteWarningLimit(2, firstPicket, firstPicket,
                        WarningRouteBinding(1, section + 1), 25, temporary = true))
                    assertEquals(context, 0, events.unresolved)
                    assertEquals(context, 2, events.limits.size)
                    val (first, last) = if (reverse) events.limits.reversed() else events.limits
                    assertTrue(context, first.end < last.end)
                    assertEquals(context, last.end, events.lastTemporaryEnd!!, 0.0)

                    val scheduler = MeasuredRouteWarnings()
                    fun tailAt(position: Double) =
                        scheduler.update(position, 0.0, clearance, emptyList(), events.limits)
                            .clips.filter { it.slot == 33 }.map { checkNotNull(it.clearedLimit) }
                    assertTrue(context, tailAt(first.end + clearance - 1).isEmpty())
                    val earlierTail = tailAt(first.end + clearance).single()
                    assertEquals(context, first, earlierTail)
                    assertTrue(context, earlierTail.end != events.lastTemporaryEnd)
                    assertTrue(context, tailAt(last.end + clearance - 1).isEmpty())
                    val finalTail = tailAt(last.end + clearance).single()
                    assertEquals(context, last, finalTail)
                    assertEquals(context, events.lastTemporaryEnd, finalTail.end)
                    assertTrue(context, tailAt(last.end + clearance + 1).isEmpty())

                    if (beforeResets.size == 2) {
                        val low = WarningAddress(9, 1)
                        val high = WarningAddress(9, 3)
                        events.addLimit(RouteWarningLimit(3, if (odd) high else low, if (odd) low else high,
                            null, 40, temporary = true, importedDu61 = true))
                        assertEquals(context, 1, events.unresolved)
                        assertEquals(context, 2, events.limits.size)
                        assertNull(context, events.lastTemporaryEnd)
                    }
                }
            }
        }
    }

    @Test
    fun borzyaDu61ChoiceResolvesOnlyTheSelectedSectionOfTheRepeatedKilometer() {
        val route = readCatalog("Борзя-Краснокаменск")
        val priargunsk = readCatalog("Борзя-Приаргунск")
        val low = WarningAddress(9, 1)
        val high = WarningAddress(9, 3)
        for (odd in listOf(false, true)) {
            val reverse = route.reverseFor(odd)
            val (start, end) = if (odd) high to low else low to high
            val candidates = checkNotNull(route.repeatedAddressRangeSections(start, end, reverse))
            assertTrue(route.du61ResetRangeChoices(start, end, reverse).isEmpty())
            assertTrue(candidates.all { it.start == it.finish })
            val options = candidates.map { it.start }
            assertEquals(listOf(1, 2), options)
            assertNull(priargunsk.repeatedAddressRangeSections(start, end, priargunsk.reverseFor(odd)))
            for (section in options) {
                val events = RouteWarningEvents(route, 1, reverse, odd)
                val item = RouteWarningLimit(1, start, end, WarningRouteBinding(1, section), 40,
                    temporary = true, importedDu61 = true)
                events.addLimit(item)
                assertEquals(0, events.unresolved)
                val warning = events.limits.single()
                val (actualStart, actualEnd) = checkNotNull(route.resolveRange(start, end, section, reverse))
                val sign = if (reverse) -1 else 1
                assertEquals(sign * actualStart, warning.start, 0.0)
                assertEquals(sign * actualEnd, warning.end, 0.0)
                assertEquals(warning.end, events.lastTemporaryEnd!!, 0.0)
                val otherRoute = RouteWarningEvents(route, 2, reverse, odd)
                otherRoute.addLimit(item)
                assertTrue(otherRoute.limits.isEmpty())
            }
        }
    }

    @Test
    fun borzyaPdfRowOrderSuggestsDifferentSectionsForTheSameAddress() {
        val route = readCatalog("Борзя-Краснокаменск")
        for (direction in Du61Direction.entries) {
            val odd = direction == Du61Direction.ODD
            fun row(km: Int) = Du61Row(1, "$km ПК 1 ПТ.${direction.mainTrack}", "40",
                conditions = "ОПУСТИТЬ ТОКОПРИЕМНИК")
            val selection = Du61Parser.select(listOf(row(9), row(125), row(9)), direction, 1..126, 40..40)
            val reverse = route.reverseFor(odd)
            val order = Du61SectionOrder(route, reverse, selection)
            val first = if (odd) 2 else 1
            val last = if (odd) 1 else 2
            val address = Du61Point(9, 1)
            assertEquals(first, order.suggest(1, listOf(1, 2), { address }, { it }))
            assertEquals(last, order.suggest(3, listOf(1, 2), { address }, { it }))

            val unordered = if (odd) listOf(row(50), row(9), row(125)) else listOf(row(125), row(9), row(50))
            val unorderedSelection = Du61Parser.select(unordered, direction, 1..126, 40..40)
            assertNull(Du61SectionOrder(route, reverse, unorderedSelection).suggest(2, listOf(1, 2), { address }, { it }))

            val events = RouteWarningEvents(route, 7, reverse, odd)
            for (section in listOf(first, last)) {
                val binding = WarningRouteBinding(7, section)
                val picket = WarningAddress(9, 1)
                events.addLimit(RouteWarningLimit(section, picket, picket, binding, 40, temporary = true))
                events.addPantograph(RouteWarningPoint(section, picket, binding, ""))
            }
            assertEquals(2, events.limits.map { it.start }.distinct().size)
            assertEquals(2, events.points.filter { it.slot == 11 }.map { it.target }.distinct().size)
        }
    }

    @Test
    fun borzyaDu61AutomaticallyBindsWhenOnlyOneRangeFitsBothPickets() {
        val route = readCatalog("Борзя-Краснокаменск")
        val low = WarningAddress(16, 1)
        val high = WarningAddress(16, 2)
        assertEquals(listOf(1, 2), route.sectionsFor(low))
        assertEquals(listOf(1), route.sectionsFor(high))
        for (odd in listOf(false, true)) {
            val reverse = route.reverseFor(odd)
            val (start, end) = if (odd) high to low else low to high
            assertNull(route.resolveRange(start, end, null, reverse))
            assertTrue(route.du61ResetRangeChoices(start, end, reverse).isEmpty())
            val selected = checkNotNull(route.repeatedAddressRangeSections(start, end, reverse)).single()
            assertEquals(1, selected.start)
            assertEquals(1, selected.finish)
            val events = RouteWarningEvents(route, 7, reverse, odd)
            events.addLimit(RouteWarningLimit(1, start, end, WarningRouteBinding(7, selected.start), 40,
                temporary = true, importedDu61 = true))
            assertEquals(0, events.unresolved)
            assertEquals(events.limits.single().end, events.lastTemporaryEnd!!, 0.0)
            assertTrue(checkNotNull(route.repeatedAddressRangeSections(low, WarningAddress(10000, 1), reverse)).isEmpty())
        }
    }

    @Test
    fun petersburgReportsDu61EndpointInMileageGapAndWithholdsTemporaryCompletion() {
        val route = readCatalog("moscow-st-petersburg")
        val before = WarningAddress(205, 1)
        val after = WarningAddress(210, 10)
        val missing = WarningAddress(208, 1)
        val outside = WarningAddress(700, 1)
        assertTrue(route.isInMileageGap(missing))
        assertFalse(route.isInMileageGap(before))
        assertFalse(route.isInMileageGap(after))
        assertFalse(route.isInMileageGap(outside))

        for (odd in listOf(false, true)) {
            val reverse = route.reverseFor(odd)
            val (start, end) = if (reverse) after to before else before to after
            for ((missingStart, missingEnd) in listOf(missing to missing, start to missing, missing to end)) {
                val events = RouteWarningEvents(route, 1, reverse, odd)
                events.addLimit(RouteWarningLimit(1, start, end, null, 25,
                    temporary = true, importedDu61 = true))
                events.addLimit(RouteWarningLimit(2, outside, outside, null, 40,
                    temporary = true, importedDu61 = true))
                val crossing = events.limits.single()
                assertEquals(1, crossing.id)
                assertEquals(0, events.unresolved)
                assertEquals(crossing.end, events.lastTemporaryEnd!!, 0.0)

                events.addLimit(RouteWarningLimit(3, missingStart, missingEnd, null, 40,
                    temporary = true, importedDu61 = true))
                assertEquals(1, events.unresolved)
                assertEquals(listOf(crossing), events.limits)
                assertNull(events.lastTemporaryEnd)
            }
        }
    }

    @Test
    fun routeOnlyDu61BindingKeepsNominalAndMeasuredWarningsOnTheSelectedRoute() {
        val neryungri = readCatalog("Сковородино-Нерюнги")
        for (odd in listOf(false, true)) {
            val low = WarningAddress(20, 1)
            val high = WarningAddress(20, 3)
            val (start, end) = if (odd) high to low else low to high
            val item = RouteWarningLimit(1, start, end, WarningRouteBinding(7, null), 40,
                temporary = true, importedDu61 = true)
            for (route in listOf(null, neryungri)) {
                val reverse = route?.reverseFor(odd) ?: odd
                val events = RouteWarningEvents(route, 7, reverse, odd, nominalMileage = 0..30_000)
                val other = RouteWarningEvents(route, 8, reverse, odd, nominalMileage = 0..30_000)
                events.addLimit(item)
                other.addLimit(item)
                assertEquals(0, events.unresolved)
                val warning = events.limits.single()
                assertEquals(if (route == null) start.picket else end.picket, warning.limit.startPicket)
                assertEquals(warning.end, events.lastTemporaryEnd!!, 0.0)
                assertTrue(other.limits.isEmpty())
                assertNull(other.lastTemporaryEnd)
            }
        }
    }

    @Test
    fun importedPantographKeepsBothSignalsOnTheSelectedRouteAndSection() {
        val route = readCatalog("Борзя-Краснокаменск")
        val address = WarningAddress(9, 1)
        for (odd in listOf(false, true)) {
            val reverse = route.reverseFor(odd)
            for (section in route.sectionsFor(address)) {
                val point = RouteWarningPoint(1, address, WarningRouteBinding(7, section), "")
                val events = RouteWarningEvents(route, 7, reverse, odd)
                val other = RouteWarningEvents(route, 8, reverse, odd)
                events.addPantograph(point)
                other.addPantograph(point)
                assertTrue(other.points.isEmpty())
                val position = checkNotNull(route.resolve(address, section, reverse))
                val target = if (reverse) -position else position
                val scheduler = MeasuredRouteWarnings()
                fun at(before: Double) = scheduler.update(target - before, 25.0, 50.0, events.points, emptyList())
                    .clips.map { it.slot }
                assertEquals(listOf(13), at(3000.0))
                assertEquals(listOf(11), at(800.0))
            }
        }
    }

    @Test
    fun matchingPermanentAndDu61LimitsPlayOnceAndKeepTemporaryCompletion() {
        val route = readCatalog("Борзя-Приаргунск")
        for (odd in listOf(false, true)) {
            val start = WarningAddress(20, 1)
            val differentEnd = if (odd) WarningAddress(19, 5) else WarningAddress(20, 3)
            val permanent = RouteWarningLimit(1, start, start, WarningRouteBinding(7, 1), 40)
            val temporary = RouteWarningLimit(2, start, start, WarningRouteBinding(7, null), 40,
                temporary = true, importedDu61 = true)
            val longer = temporary.copy(id = 3, finish = differentEnd)
            val differentSpeed = temporary.copy(id = 4, speed = 25)
            val reverse = route.reverseFor(odd)

            for (saved in listOf(listOf(permanent, temporary), listOf(temporary, permanent))) {
                val events = RouteWarningEvents(route, 7, reverse, odd)
                saved.forEach(events::addLimit)
                val warning = events.limits.single()
                assertEquals(2, warning.id)
                assertTrue(warning.temporary)
                assertEquals(warning.end, events.lastTemporaryEnd!!, 0.0)
                val scheduler = MeasuredRouteWarnings()
                val clearance = 1_044.0
                fun at(position: Double) = scheduler.update(position, 60.0, clearance, emptyList(), events.limits)
                assertEquals(listOf(warning), at(warning.start - 2_000).advances)
                assertEquals(1, at(warning.start - 300).clips.count { it.slot == 23 })
                assertEquals(listOf(warning), at(warning.end + clearance).clips.mapNotNull { it.clearedLimit })

                events.addLimit(longer)
                events.addLimit(differentSpeed)
                assertEquals(setOf(2, 3, 4), events.limits.map { it.id }.toSet())
                assertEquals(events.limits.single { it.id == 3 }.end, events.lastTemporaryEnd!!, 0.0)

                val legacy = (saved + longer + differentSpeed).mergeMatchingSpeedWarnings(
                    { Triple(it.start, it.finish, it.speed) }, { it.temporary },
                )
                assertEquals(setOf(2, 3, 4), legacy.map { it.id }.toSet())
            }
        }
    }

    @Test
    fun permanentLimitCanSuppressAnImportOnlyInTheSameRouteScope() {
        val routeOnly = WarningRouteBinding(7, null)
        val inferred = WarningRouteBinding(7, 1, 1)
        assertTrue(matchesPermanentLimitScope(null, routeOnly, requiresSection = false))
        assertTrue(matchesPermanentLimitScope(routeOnly, inferred, requiresSection = false))
        assertTrue(matchesPermanentLimitScope(WarningRouteBinding(7, 1), inferred, requiresSection = true))
        assertFalse(matchesPermanentLimitScope(WarningRouteBinding(8, 1), inferred, requiresSection = false))
        assertFalse(matchesPermanentLimitScope(WarningRouteBinding(7, 2), inferred, requiresSection = true))
        assertFalse(matchesPermanentLimitScope(WarningRouteBinding(7, 1, 2), inferred, requiresSection = true))
        assertFalse(matchesPermanentLimitScope(routeOnly, inferred, requiresSection = true))
        assertFalse(matchesPermanentLimitScope(null, inferred, requiresSection = true))
    }

    @Test
    fun deletingOneLimitCancelsOnlyItsWaitingSound() {
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(null, 7, odd, nominalMileage = 0..2_000)
            for (picket in 1..5) {
                val address = WarningAddress(1, picket)
                events.addLimit(RouteWarningLimit(picket, address, address, null, 40))
            }
            val scheduler = MeasuredRouteWarnings()
            val warnings = events.limits
            val position = warnings.minOf { it.start } - 10
            val queued = scheduler.update(position, 60.0, 50.0, emptyList(), warnings).clips
            assertEquals(5, queued.size)
            assertTrue(queued.all { scheduler.isClipCurrent(it, position) })
            val removed = queued.last()
            val remaining = warnings.filter { it.id != removed.limitationId }
            scheduler.update(position, 60.0, 50.0, emptyList(), remaining)
            assertEquals(queued.dropLast(1), queued.filter { scheduler.isClipCurrent(it, position) })

            val lastLimit = remaining.maxBy { it.end }
            val clearance = lastLimit.end + 50
            scheduler.update(clearance - 1, 0.0, 50.0, emptyList(), remaining)
            val tail = scheduler.update(clearance, 0.0, 50.0, emptyList(), remaining)
                .clips.single { it.clearedLimit == lastLimit }
            assertTrue(scheduler.isClipCurrent(tail, clearance))
            val afterWaiting = clearance + 200
            scheduler.update(afterWaiting, 0.0, 50.0, emptyList(), remaining)
            assertTrue(scheduler.isClipCurrent(tail, afterWaiting))
            scheduler.update(afterWaiting, 0.0, 50.0, emptyList(), remaining.filter { it.id != lastLimit.id })
            assertFalse(scheduler.isClipCurrent(tail, afterWaiting))
        }
    }

    @Test
    fun gpsRecoveryRequeuesOnlyWaitingApproachesThatAreStillRelevant() {
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(null, 7, odd, nominalMileage = 0..10_000)
            for (picket in 2..3) {
                val address = WarningAddress(5, picket)
                events.addLimit(RouteWarningLimit(picket, address, address, null, 40))
            }
            val warnings = events.limits.sortedBy { it.start }
            val (alreadyPlayed, waiting) = warnings
            fun scenario(recoveryPosition: Double, speed: Double, saved: List<MeasuredSpeedWarning>): List<Int> {
                val scheduler = MeasuredRouteWarnings()
                val beforeLoss = waiting.start - 350
                val queued = scheduler.update(beforeLoss, 60.0, 50.0, emptyList(), warnings).clips
                assertEquals(2, queued.size)
                val playedClip = queued.single { it.limitationId == alreadyPlayed.id }
                scheduler.onClipAttempt(playedClip, started = true)
                scheduler.resetAdvance()
                scheduler.cancelWaitingSpeedApproaches(queued.filter { it != playedClip })
                val after = scheduler.update(recoveryPosition, speed, 50.0, emptyList(), saved)
                val approaches = after.clips.filter { it.slot == SPEED_APPROACH_SLOT }
                assertTrue(scheduler.update(recoveryPosition, speed, 50.0, emptyList(), saved)
                    .clips.none { it.slot == SPEED_APPROACH_SLOT })
                return approaches.map { checkNotNull(it.limitationId) }
            }

            assertEquals(listOf(waiting.id), scenario(waiting.start - 300, 60.0, warnings))
            assertTrue(scenario(waiting.start + 1, 60.0, warnings).isEmpty())
            assertTrue(scenario(waiting.start - 300, 39.0, warnings).isEmpty())
            assertTrue(scenario(waiting.start - 300, 60.0, listOf(alreadyPlayed)).isEmpty())
        }
    }

    @Test
    fun fourAdjacentCustomMessagesStayQueuedAfterTheirTriggerWindows() {
        val messages = listOf("Переезд", "Нейтральная вставка", "Высадка бригады", "Включите саут")
        val durationMillis = 6_000L
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(null, 7, odd, nominalMileage = 0..10_000)
            for ((index, message) in messages.withIndex()) {
                val picket = if (odd) 8 - index else 2 + index
                events.addCustomField(RouteWarningPoint(index, WarningAddress(5, picket), null, message))
            }
            val scheduler = MeasuredRouteWarnings()
            val queue = ArrayDeque<MeasuredClip>()
            val played = mutableListOf<Pair<Int, Long>>()
            val first = events.points.minOf { it.target }
            var nextAllowedMillis = 0L
            for (second in 0..30) {
                val position = first + second * 60 / 3.6
                val now = second * 1_000L
                queue.addAll(scheduler.update(position, 60.0, 0.0, events.points, emptyList()).clips)
                while (queue.isNotEmpty() && now >= nextAllowedMillis) {
                    val clip = queue.removeFirst()
                    val current = scheduler.isClipCurrent(clip, position)
                    scheduler.onClipAttempt(clip, started = current)
                    if (current) {
                        played.add(checkNotNull(clip.point).id to now)
                        nextAllowedMillis = now + navigationClipPlaybackIntervalMillis(durationMillis)
                    }
                }
            }
            assertEquals(listOf(0 to 0L, 1 to 8_000L, 2 to 16_000L, 3 to 24_000L), played)

            val firstPoint = events.points.minBy { it.target }
            val freshScheduler = MeasuredRouteWarnings()
            val pastWindow = firstPoint.target + 100
            val newClips = freshScheduler.update(pastWindow, 60.0, 0.0, events.points, emptyList()).clips
            assertTrue(newClips.none { it.point == firstPoint })
        }
        assertEquals(8_000L, navigationClipPlaybackIntervalMillis(6_000L))
        assertEquals(9_000L, navigationClipPlaybackIntervalMillis(9_000L))
    }

    @Test
    fun allFourBrakeAndPantographStagesStayQueuedUntilPlayed() {
        for (odd in listOf(false, true)) {
            val events = RouteWarningEvents(null, 7, odd, nominalMileage = 0..15_000)
            val address = WarningAddress(8, 3)
            events.addPantograph(RouteWarningPoint(1, address, null, ""))
            events.addBrake(RouteWarningPoint(1, address, null, "Проба тормозов"))
            val near = events.points.single { it.slot == 11 }
            val trigger = near.target - near.lead
            val crossing = MeasuredPointWarning(2, 8, trigger, 0, -99)
            val checkpoint = MeasuredPointWarning(3, 6, trigger + 100, 0, -99)
            val points = events.points + listOf(crossing, checkpoint)
            val scheduler = MeasuredRouteWarnings()
            fun at(position: Double) = scheduler.update(position, 60.0, 0.0, points, emptyList()).clips

            val brakePreparation = at(near.target - 4000).single()
            val preparation = at(near.target - 3000).single()
            val pending = at(trigger)
            val command = pending.single { it.slot == 11 }
            val first = pending.minBy { NavigationClipPriority.forSlot(it.slot).ordinal }
            assertEquals(8, first.slot)
            scheduler.onClipAttempt(first, started = true)

            val afterFirst = trigger + 8 * 60 / 3.6
            val second = at(afterFirst).single()
            assertEquals(6, second.slot)
            scheduler.onClipAttempt(second, started = true)
            val afterSecond = trigger + 16 * 60 / 3.6
            at(afterSecond)
            assertTrue(afterSecond > trigger + 99)
            assertTrue(scheduler.isClipCurrent(command, afterSecond))
            assertTrue(scheduler.isClipCurrent(preparation, afterSecond))
            val brakeCommand = at(near.target - 500).single()
            val afterPoint = near.target + 10
            assertTrue(at(afterPoint).isEmpty())
            val remaining = listOf(brakePreparation, preparation, command, brakeCommand)
                .sortedBy { NavigationClipPriority.forSlot(it.slot).ordinal }
            assertEquals(listOf(9, 11, 12, 13), remaining.map { it.slot })
            for (clip in remaining) {
                assertTrue(scheduler.isClipCurrent(clip, afterPoint))
                scheduler.onClipAttempt(clip, started = true)
                assertFalse(scheduler.isClipCurrent(clip, afterPoint))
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
