package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RecordingGpsFilter
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.skipsCompleteRecordingPicket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

// # Кодекс: воспроизводим дрожание, трогание и потерю сигнала без оборудования GPS.
class RecordingGpsFilterTest {
    @Test
    fun stationaryDriftDoesNotAddDistanceOrPoints() {
        val filter = newFilter()
        assertTrue(filter.update(fix(1, 0f, 0.05f))!!.recordPoint)
        listOf(3f, -2f, 4f, -3f, 2f, 0f).forEachIndexed { index, point ->
            val update = filter.update(fix(index + 2, point, 0.05f))
            assertNotNull(update)
            assertFalse(update!!.recordPoint)
            assertEquals(0f, update.distanceMeters, 0f)
        }
    }

    @Test
    fun speedWithinMeasurementErrorIsTreatedAsStationary() {
        val filter = newFilter()
        filter.update(fix(1, 0f, 0.3f).copy(speedAccuracyMetersPerSecond = 0.35f))
        val first = filter.update(fix(2, 2f, 0.3f).copy(speedAccuracyMetersPerSecond = 0.35f))!!
        val second = filter.update(fix(3, -2f, 0.3f).copy(speedAccuracyMetersPerSecond = 0.35f))!!
        assertEquals(0f, first.distanceMeters, 0f)
        assertEquals(0f, second.distanceMeters, 0f)
        assertFalse(second.recordPoint)
    }

    @Test
    fun slowStartCountsBothConfirmedIntervals() {
        val filter = newFilter()
        filter.update(fix(1, 0f, 0f))
        val firstMoving = filter.update(fix(2, 0.4f, 0.4f))!!
        assertEquals(0f, firstMoving.distanceMeters, 0f)
        val confirmed = filter.update(fix(3, 0.9f, 0.6f))!!
        assertEquals(0.7f, confirmed.distanceMeters, 0.001f)
        val further = filter.update(fix(4, 1.65f, 0.9f))!!
        assertEquals(0.75f, further.distanceMeters, 0.001f)
        val newPoint = filter.update(fix(5, 2.7f, 1.2f))!!
        assertTrue(newPoint.recordPoint)
    }

    @Test
    fun recordsTwoKilometersPerHourWithModerateSpeedUncertainty() {
        val filter = newFilter()
        val speed = 2f / 3.6f
        filter.update(fix(1, 0f, speed = 0f, accuracy = 12f))
        val updates = (1..9).map { seconds ->
            filter.update(
                fix(seconds + 1, seconds * speed, speed, accuracy = 12f)
                    .copy(speedAccuracyMetersPerSecond = 0.45f)
            )!!
        }
        assertEquals(8.5f * speed, updates.sumOf { it.distanceMeters.toDouble() }.toFloat(), 0.001f)
        assertEquals(listOf(3, 5, 7, 9), updates.mapIndexedNotNull { i, update ->
            if (update.recordPoint) i + 1 else null
        })
    }

    @Test
    fun recordsMotionAtOneAndThreeKilometersPerHour() {
        for (speedKmh in listOf(1f, 3f)) {
            val filter = newFilter()
            val speed = speedKmh / 3.6f
            filter.update(fix(1, 0f, 0f))
            val updates = (1..9).map { seconds ->
                filter.update(
                    fix(seconds + 1, (seconds - 0.5f) * speed, speed)
                        .copy(speedAccuracyMetersPerSecond = 0.2f)
                )!!
            }
            assertTrue(updates.any { it.recordPoint })
            assertEquals(8.5f * speed, updates.sumOf { it.distanceMeters.toDouble() }.toFloat(), 0.001f)
        }
    }

    @Test
    fun uncertainSpeedAndPositionJumpsOnStopDoNotMoveTheRoute() {
        val filter = newFilter()
        filter.update(fix(1, 0f, 0.4f, accuracy = 12f).copy(speedAccuracyMetersPerSecond = 0.45f))
        listOf(2f, -3f, 80f, 1f, 4f, 0f).forEachIndexed { index, point ->
            val update = filter.update(
                fix(index + 2, point, 0.4f, accuracy = 12f).copy(speedAccuracyMetersPerSecond = 0.45f)
            )
            assertNotNull(update)
            assertFalse(update!!.recordPoint)
            assertEquals(0f, update.distanceMeters, 0f)
        }
    }

    @Test
    fun recordsConfirmedMovementWhenGpsKeepsReportingUncertainZeroSpeed() {
        val filter = newFilter()
        val speed = 2f / 3.6f
        fun location(seconds: Int) = fix(seconds + 1, seconds * speed, 0f)
            .copy(speedAccuracyMetersPerSecond = 0.5f)
        assertTrue(filter.update(location(0))!!.recordPoint)

        val updates = (1..24).map { filter.update(location(it))!! }
        assertTrue(updates.any { it.recordPoint })
        assertEquals(speed, updates.first { it.recordPoint }.speedMetersPerSecond, 0.001f)
    }

    @Test
    fun recordsTwoManualEmulatorPositionChangesWithStationaryFixesBetweenThem() {
        val filter = newFilter()
        val updates = (1..26).map { seconds ->
            val point = when {
                seconds < 9 -> 0f
                seconds < 19 -> 6f
                else -> 12f
            }
            filter.update(fix(seconds, point, 0f).copy(speedAccuracyMetersPerSecond = 0.5f))!!
        }
        assertEquals(listOf(1, 19), updates.mapIndexedNotNull { i, update ->
            if (update.recordPoint) i + 1 else null
        })
        assertEquals(12f, updates.sumOf { it.distanceMeters.toDouble() }.toFloat(), 0.001f)
        assertTrue(updates[18].speedMetersPerSecond > 0f)
    }

    @Test
    fun jumpIsRejectedAndDoesNotBecomeTheReferencePoint() {
        val filter = newFilter()
        filter.update(fix(1, 0f, 10f))
        filter.update(fix(2, 10f, 10f))
        assertNull(filter.update(fix(3, 180f, 10f)))
        val recovered = filter.update(fix(4, 30f, 10f))!!
        assertEquals(30f, recovered.distanceMeters, 0.001f)
        assertTrue(recovered.recordPoint)
    }

    @Test
    fun abruptSpeedSpikeAtRestDoesNotAddDistance() {
        val filter = newFilter()
        filter.update(fix(1, 0f, 0f))
        assertNull(filter.update(fix(2, 2f, 22f)))
        assertEquals(0f, filter.update(fix(3, 1f, 0f))!!.distanceMeters, 0f)
    }

    @Test
    fun poorAccuracyOldFixAndLongGapDoNotBridgeDistance() {
        val filter = newFilter()
        filter.update(fix(1, 0f, 12f))
        assertNull(filter.update(fix(2, 180f, 12f, accuracy = 80f)))
        assertNull(filter.update(fix(1, 0f, 12f)))
        val resumed = filter.update(fix(12, 160f, 12f))!!
        assertEquals(0f, resumed.distanceMeters, 0f)
        assertFalse(resumed.recordPoint)
        assertEquals(11_000L, resumed.gapMillis!!)
        assertEquals(0f, filter.update(fix(13, 172f, 12f))!!.distanceMeters, 0f)
        assertEquals(24f, filter.update(fix(14, 184f, 12f))!!.distanceMeters, 0.001f)
    }

    @Test
    fun withoutSpeedOnlyContinuedMovementOutsideAccuracyIsCounted() {
        val filter = newFilter()
        filter.update(fix(1, 0f, null))
        assertEquals(0f, filter.update(fix(2, 2f, null))!!.distanceMeters, 0f)
        assertEquals(0f, filter.update(fix(3, 12f, null))!!.distanceMeters, 0f)
        assertEquals(0f, filter.update(fix(4, 0f, null))!!.distanceMeters, 0f)
        assertEquals(0f, filter.update(fix(5, 11f, null))!!.distanceMeters, 0f)
        assertEquals(13f, filter.update(fix(6, 13f, null))!!.distanceMeters, 0.001f)
    }

    @Test
    fun explicitlyReportedZeroAccuracyIsAccepted() {
        val filter = newFilter()
        assertTrue(filter.update(fix(1, 0f, 0f, accuracy = 0f))!!.recordPoint)
        assertEquals(0f, filter.update(fix(2, 0f, 0f, accuracy = 0f))!!.distanceMeters, 0f)
    }

    @Test
    fun marksOnlyUnrecordedGapsEstimatedAtOneHundredMetersOrMore() {
        for ((seconds, speed, expected) in listOf(
            Triple(3, 40f, null),
            Triple(4, 25f, null),
            Triple(5, 25f, null),
            Triple(6, 16f, null),
            Triple(6, 20f, 6000L),
            Triple(7, 0f, null),
            Triple(10, 10f, 10_000L),
        )) {
            val filter = newFilter()
            assertNull(filter.update(fix(1, 0f, speed))!!.gapMillis)
            val resumed = filter.update(fix(seconds + 1, seconds * speed, speed))!!
            assertEquals(expected, resumed.gapMillis)
            if (expected != null) assertEquals(0f, resumed.distanceMeters, 0f)
            assertNull(filter.update(fix(seconds + 2, (seconds + 1) * speed, speed))!!.gapMillis)
        }
    }

    @Test
    fun usesDisplacementDuringLongGapWhenNeitherFixHasSpeed() {
        for (displacement in listOf(99f, 100f)) {
            val filter = newFilter()
            filter.update(fix(1, 0f, null))
            val resumed = filter.update(fix(8, displacement, null))!!
            assertEquals(if (displacement >= 100f) 7000L else null, resumed.gapMillis)
            assertEquals(0f, resumed.distanceMeters, 0f)
        }
    }

    @Test
    fun detectsAnEntirePicketWithoutRecordedPointsInEitherDirection() {
        assertTrue(skipsCompleteRecordingPicket(10_099.0, 10_200.0))
        assertTrue(skipsCompleteRecordingPicket(10_200.0, 10_099.0))
        assertFalse(skipsCompleteRecordingPicket(10_050.0, 10_150.0))
        assertFalse(skipsCompleteRecordingPicket(10_150.0, 10_050.0))
    }

    private fun newFilter() = RecordingGpsFilter<Float> { first, second -> abs(first - second) }

    private fun fix(second: Int, point: Float, speed: Float?, accuracy: Float = 5f) =
        RecordingGpsFilter.Fix(point, second * 1_000_000_000L, accuracy, speed, 0.1f)
}
