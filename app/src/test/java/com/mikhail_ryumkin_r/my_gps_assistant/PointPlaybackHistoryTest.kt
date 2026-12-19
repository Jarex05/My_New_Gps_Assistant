package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PointPlaybackHistoryTest {
    private var persisted: PointPlaybackHistory.State? = null
    private fun restart() = PointPlaybackHistory({ persisted }, { persisted = it })

    @Test
    fun restartKeepsOnlyCompletedStagesAndStillAnnouncesSpeed() {
        for (odd in listOf(false, true)) {
            persisted = null
            val events = RouteWarningEvents(null, 5, odd, nominalMileage = 0..9999999)
            val address = WarningAddress(6917, 5)
            events.addBrake(RouteWarningPoint(1, address, null, "Проба тормозов"))
            events.addBrake(RouteWarningPoint(2, address, null, "Оживление тормозов"))
            events.addPantograph(RouteWarningPoint(1, address, null, ""))
            events.addLimit(RouteWarningLimit(1, address, address, null, 25))
            val target = events.points.first().target
            var time = 0L
            fun at(before: Int, finish: Set<Int> = emptySet()): List<Int> {
                val history = restart()
                val position = target - before
                history.update(5, odd, ++time, position, events.points)
                val frame = MeasuredRouteWarnings().update(
                    position, 10.0, 1044.0, events.points, events.limits, history.played)
                if (before in 1..2000) assertEquals(1, frame.advances.size)
                for (clip in frame.clips) if (clip.slot in finish) {
                    history.completed(5, odd, clip.point!!.playbackKey!!, ++time)
                }
                return frame.clips.map { it.slot }
            }
            assertEquals(listOf(12, 12), at(4000))
            assertEquals(listOf(12, 12), at(3900, setOf(12)))
            assertTrue(at(3500).isEmpty())
            assertEquals(listOf(13), at(3000, setOf(13)))
            assertTrue(at(2500).isEmpty())
            assertTrue(at(1700).isEmpty())
            assertEquals(listOf(11), at(800, setOf(11)))
            assertTrue(at(700).isEmpty())
            assertEquals(listOf(9, 10), at(500, setOf(9)))
            assertEquals(listOf(10), at(400, setOf(10)))
            assertTrue(at(300).isEmpty())
        }
    }

    @Test
    fun allCustomFieldsAreIndependentAndRearmOnANewApproach() {
        val events = RouteWarningEvents(null, 7, false, nominalMileage = 0..9999999)
        listOf("Нейтральная вставка", "Посадка бригады", "Высадка бригады", "Включите саут",
            "Выключите саут", "Впереди блокпост", "Правильность пути", "Переезд").forEachIndexed { i, kind ->
            events.addCustomField(RouteWarningPoint(i, WarningAddress(12, i + 1), null, kind))
        }
        assertEquals(8, events.points.size)
        for (point in events.points) {
            val history = restart()
            history.update(7, false, 1000, point.target, events.points)
            val key = point.playbackKey!!
            assertTrue(key !in history.played)
            history.completed(7, false, key, 1001)
            val resumed = restart()
            resumed.update(7, false, 1002, point.target + 50, events.points)
            assertTrue(MeasuredRouteWarnings().update(point.target + 50, 20.0, 50.0,
                events.points, emptyList(), resumed.played).clips.isEmpty())
            resumed.update(7, false, 1003, point.target + 300, events.points)
            assertTrue(key !in resumed.played)
        }
    }

    @Test
    fun unrelatedTripsAndChangedRecordsDoNotInheritPlayback() {
        val source = RouteWarningPoint(1, WarningAddress(10, 5), null, "Проба тормозов")
        val point = MeasuredPointWarning(1, 12, 4000.0, 4000, 500, source)
        val key = point.playbackKey!!
        for ((route, odd, time) in listOf(Triple(5, true, 10L), Triple(6, false, 10L),
            Triple(5, false, 3600000L))) {
            persisted = null
            val history = restart()
            history.update(5, false, 1, 0.0, listOf(point))
            history.completed(5, false, key, 2)
            val resumed = restart()
            resumed.update(route, odd, time, 50.0, listOf(point))
            assertTrue(resumed.played.isEmpty())
        }
        assertTrue(key != point.copy(source = source.copy(address = WarningAddress(10, 6))).playbackKey)
        assertTrue(key != point.copy(source = source.copy(kind = "Оживление тормозов")).playbackKey)
        assertEquals(key, point.copy(target = 3900.0).playbackKey)
    }
}
