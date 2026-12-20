package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RecordingMileageCorrection
import org.junit.Assert.*
import org.junit.Test

class RecordingMileageCorrectionTest {
    @Test
    fun fullCorrectionUsesTwentyStepsAtEveryTestedSpeedAndDirection() {
        for (odd in listOf(false, true)) {
            val sign = if (odd) -1 else 1
            val start = if (odd) 11_000.0 else 10_000.0
            for (delta in listOf(-500, -300, -200, 200, 300, 500, 980)) {
                val rule = RecordingMileageCorrection.rule(1, 11, if (odd) 1 else 10,
                    if (delta < 0) (-delta).toString() else "",
                    if (delta > 0) delta.toString() else "", odd)!!
                assertEquals(start * sign, rule.start.toDouble(), 0.0)
                for (speedKmh in listOf(36, 72, 90, 120, 160, 200)) {
                    val correction = RecordingMileageCorrection()
                    var meters = start - sign * 100
                    val totalTravel = 100.0 + 1000 - delta
                    var remaining = totalTravel
                    var applied = 0
                    while (remaining > 0.000001) {
                        val travel = minOf(speedKmh / 3.6, remaining)
                        val result = correction.advance(meters, travel, odd, listOf(rule))
                        assertTrue(sign * (result.meters - meters) > 0)
                        meters = result.meters
                        applied += result.appliedSteps
                        remaining -= travel
                    }
                    // Do not miss the last step due to binary rounding at the exact boundary.
                    val after = correction.advance(meters, 0.001, odd, listOf(rule))
                    assertEquals(20, applied + after.appliedSteps)
                    assertEquals(start + sign * 1000.001, after.meters, 0.00001)
                    val farther = correction.advance(after.meters, 400.0, odd, listOf(rule))
                    assertEquals(0, farther.appliedSteps)
                }
            }
        }
    }

    @Test
    fun singleLargeGpsStepCanCrossMultipleCorrectionThresholds() {
        val rule = RecordingMileageCorrection.rule(1, 11, 10, "500", "", false)!!
        val result = RecordingMileageCorrection().advance(10_000.0, 1_500.0, false, listOf(rule))
        assertEquals(20, result.appliedSteps)
        assertEquals(11_000.0, result.meters, 0.0)
    }

    @Test
    fun neighboringKilometersHaveIndependentProgress() {
        val first = RecordingMileageCorrection.rule(1, 11, 10, "200", "", false)!!
        val next = RecordingMileageCorrection.rule(2, 12, 10, "", "200", false)!!
        val result = RecordingMileageCorrection().advance(10_000.0, 2_000.0, false, listOf(first, next))
        assertEquals(40, result.appliedSteps)
        assertEquals(12_000.0, result.meters, 0.0)
    }

    @Test
    fun manualShiftDoesNotReplayAlreadyCompletedSteps() {
        val rule = RecordingMileageCorrection.rule(1, 11, 10, "", "200", false)!!
        val correction = RecordingMileageCorrection()
        val first = correction.advance(10_000.0, 400.0, false, listOf(rule))
        assertEquals(10, first.appliedSteps)
        val after = correction.advance(10_450.0, 450.0, false, listOf(rule))
        assertEquals(10, after.appliedSteps)
        assertEquals(11_000.0, after.meters, 0.0)
    }

    @Test
    fun shortFixesKeepMileageMovingForwardAcrossPicketsInBothDirections() {
        for (odd in listOf(false, true)) {
            val sign = if (odd) -1 else 1
            val start = if (odd) 11_000.0 else 10_000.0
            val rule = RecordingMileageCorrection.rule(1, 11, if (odd) 1 else 10, "300", "", odd)!!
            val correction = RecordingMileageCorrection()
            var meters = start
            repeat(1300) { index ->
                val result = correction.advance(meters, 1.0, odd, listOf(rule))
                assertTrue(sign * (result.meters - meters) > 0.0)
                assertEquals(start + sign * (index + 1) / 1.3, result.meters, 0.000001)
                meters = result.meters
            }
            assertEquals(start + sign * 1000, meters, 0.000001)
        }
    }

    @Test
    fun manualMoveBackDoesNotRepeatCorrectionOverRecordedDistance() {
        for (odd in listOf(false, true)) {
            val sign = if (odd) -1 else 1
            val start = if (odd) 11_000.0 else 10_000.0
            val rule = RecordingMileageCorrection.rule(1, 11, if (odd) 1 else 10, "300", "", odd)!!
            val correction = RecordingMileageCorrection()
            val middle = correction.advance(start, 650.0, odd, listOf(rule))
            val revisit = correction.advance(middle.meters - sign * 20, 20.0, odd, listOf(rule))
            assertEquals(middle.meters, revisit.meters, 0.0)
            assertEquals(0, revisit.appliedSteps)
            val finish = correction.advance(revisit.meters, 650.0, odd, listOf(rule))
            assertEquals(10, finish.appliedSteps)
            assertEquals(start + sign * 1000, finish.meters, 0.0)
        }
    }
}
