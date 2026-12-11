package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.NavigationClipPriority
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteApproachAnnouncements
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.hasPassedPicket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteApproachAnnouncementsTest {
    @Test
    fun crossingAndBothBrakeSignalsCanShareAPicketInEitherDirection() {
        for (odd in listOf(false, true)) {
            val announcements = RouteApproachAnnouncements()
            val edge = if (odd) 10599 else 10501
            val target = edge + if (odd) -500 else 500
            announcements.updatePosition(10550f, odd)
            val clips = listOfNotNull(
                announcements.collectBrake(edge, target, "Проба тормозов"),
                announcements.collectBrake(edge, target, "Оживление тормозов"),
                8, // Переезд
            )
            val byPriority = clips.groupBy(NavigationClipPriority::forSlot)
            assertEquals(
                listOf(8, 9, 10),
                NavigationClipPriority.beforeAdvance.flatMap { byPriority[it].orEmpty() }
            )

            announcements.updatePosition(10560f, odd)
            assertNull(announcements.collectBrake(edge, target, "Проба тормозов"))
            assertNull(announcements.collectBrake(edge, target, "Оживление тормозов"))
        }
    }

    @Test
    fun nextPicketCanAnnounceTheSameBrakeSignal() {
        for (odd in listOf(false, true)) {
            val announcements = RouteApproachAnnouncements()
            val edge = if (odd) 10599 else 10501
            val step = if (odd) -100 else 100
            announcements.updatePosition(10550f, odd)
            assertNull(announcements.collectBrake(edge + step, edge + 6 * step, "Проба тормозов"))
            assertEquals(9, announcements.collectBrake(edge, edge + 5 * step, "Проба тормозов"))

            announcements.updatePosition(10550f + step, odd)
            assertNull(announcements.collectBrake(edge, edge + 5 * step, "Проба тормозов"))
            assertEquals(9, announcements.collectBrake(edge + step, edge + 6 * step, "Проба тормозов"))
        }
    }

    @Test
    fun jumpOverPreparationPicketsQueuesBothSignalsThenContinuesNormally() {
        for (odd in listOf(false, true)) {
            val announcements = RouteApproachAnnouncements()
            val direction = if (odd) -1 else 1
            val brakePrep = if (odd) 10599 else 10501
            val pantographPrep = brakePrep + direction * 100
            val brakeApproach = brakePrep + direction * 3500
            val pantographApproach = pantographPrep + direction * 2200
            announcements.updatePosition((brakePrep - direction * 20).toFloat(), odd)
            assertFalse(announcements.collect(brakePrep, brakeApproach, 12))

            val afterJump = (brakePrep + direction * 250).toFloat()
            announcements.updatePosition(afterJump, odd)
            assertTrue(hasPassedPicket(afterJump, brakePrep, odd))
            assertTrue(announcements.collect(brakePrep, brakeApproach, 12))
            assertTrue(announcements.collect(pantographPrep, pantographApproach, 13))
            assertFalse(announcements.collect(brakePrep, brakeApproach, 12))

            announcements.updatePosition((pantographApproach + direction * 150).toFloat(), odd)
            assertTrue(announcements.collect(pantographApproach, pantographApproach + direction * 800, 11))
        }
    }

    @Test
    fun jumpPastNearWarningWindowPlaysOnlyTheStillRelevantSignal() {
        for (odd in listOf(false, true)) {
            val announcements = RouteApproachAnnouncements()
            val direction = if (odd) -1 else 1
            val preparation = if (odd) 10599 else 10501
            val approach = preparation + direction * 3500
            val target = approach + direction * 500
            announcements.updatePosition((preparation - direction * 10).toFloat(), odd)
            announcements.updatePosition((approach + direction * 120).toFloat(), odd)
            assertFalse(announcements.collect(preparation, approach, 12))
            assertEquals(9, announcements.collectBrake(approach, target, "Проба тормозов"))

            announcements.reset()
            announcements.updatePosition((approach - direction * 10).toFloat(), odd)
            announcements.updatePosition((target + direction * 10).toFloat(), odd)
            assertNull(announcements.collectBrake(approach, target, "Проба тормозов"))
        }
    }
}
