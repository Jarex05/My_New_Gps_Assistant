package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Locale

@Entity(tableName = "recording_draft_points")
data class RecordingDraftPoint(
    val latitude: Double,
    val longitude: Double,
    val meters: Float,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

internal fun recordingDistanceKm(meters: Float): String = String.format(Locale.US, "%.3f", meters / 1000)

internal fun List<RecordingDraftPoint>.toRecordedTrack(title: String): TrackItemChet {
    val points = joinToString(separator = "", transform = { "${it.latitude}, ${it.longitude}, ${it.meters} /" })
    return TrackItemChet(null, title, recordingDistanceKm(last().meters), points)
}
