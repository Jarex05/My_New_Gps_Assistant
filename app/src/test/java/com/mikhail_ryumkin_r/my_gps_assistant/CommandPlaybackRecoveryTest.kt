package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.CommandPlaybackRecovery
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredPointWarning
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.PlaybackCommand
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.canReplayCommandAt
import org.junit.Assert.*
import org.junit.Test

class CommandPlaybackRecoveryTest {
    @Test
    fun retriesOnlyTheInterruptedStageOnce() {
        for (odd in listOf(false, true)) {
            for (slot in 9..13) {
                val recovery = CommandPlaybackRecovery()
                val command = PlaybackCommand("$slot:1", odd)
                recovery.started(command, endsAt = 2000)
                assertNull(recovery.gpsLost(1500))
                assertEquals(listOf(command), recovery.takeInterrupted())
                assertTrue(recovery.takeInterrupted().isEmpty())
                recovery.started(command, endsAt = 4000)
                assertEquals(command, recovery.finished())
                assertNull(recovery.gpsLost(4500))
                assertTrue(recovery.takeInterrupted().isEmpty())
            }
        }
    }

    @Test
    fun lossAtEndOfAudioDoesNotRetryDuringThePause() {
        val recovery = CommandPlaybackRecovery()
        val command = PlaybackCommand("11:1", false)
        recovery.started(command, endsAt = 2000)
        assertEquals(command, recovery.gpsLost(2000))
        assertTrue(recovery.takeInterrupted().isEmpty())
    }

    @Test
    fun retryWaitingInQueueSurvivesAnotherLossButClearsOnRouteChange() {
        val recovery = CommandPlaybackRecovery()
        val command = PlaybackCommand("9:1", false)
        recovery.keepWaiting(command)
        recovery.keepWaiting(command)
        assertEquals(listOf(command), recovery.takeInterrupted())
        recovery.keepWaiting(command)
        recovery.clear()
        assertTrue(recovery.takeInterrupted().isEmpty())
    }

    @Test
    fun retryRespectsEachStagesCurrentDistanceWindow() {
        for ((slot, lead, nextStage) in listOf(
            Triple(9, 500, 0), Triple(10, 500, 0), Triple(11, 800, 0),
            Triple(12, 4000, 500), Triple(13, 3000, 800),
        )) {
            val point = MeasuredPointWarning(1, slot, 5000.0, lead, nextStage)
            assertTrue(point.canReplayCommandAt(5000.0 - lead))
            assertFalse(point.canReplayCommandAt(5000.0 - lead - 1))
            assertTrue(point.canReplayCommandAt(4999.0 - nextStage))
            assertFalse(point.canReplayCommandAt(5000.0 - nextStage))
        }
    }
}
