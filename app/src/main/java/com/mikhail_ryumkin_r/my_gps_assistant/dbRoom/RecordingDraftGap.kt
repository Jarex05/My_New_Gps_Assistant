package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recording_draft_gaps")
data class RecordingDraftGap(
    val meters: Float,
    val durationMillis: Long,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)
