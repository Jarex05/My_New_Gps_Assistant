package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftPoint
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.toRecordedTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingDraftTrackTest {
    @Test
    fun restoredPointsKeepTheirOrderAndMeasuredMileage() {
        val original = listOf(
            RecordingDraftPoint(50.0, 116.0, 126291f),
            RecordingDraftPoint(50.001, 116.001, 0f),
            RecordingDraftPoint(50.002, 116.002, 123f),
        )
        val track = original.toRecordedTrack("Запись маршрута")
        val points = track.geoPoints.split('/').filter { it.isNotBlank() }.map(TrackFileFormat::parsePoint)
        assertEquals(original.map { it.latitude }, points.map { it.latitude })
        assertEquals(original.map { it.longitude }, points.map { it.longitude })
        assertEquals(original.map { it.meters.toDouble() }, points.map { it.distance })
        assertEquals("0.123", track.distance)
    }
}
