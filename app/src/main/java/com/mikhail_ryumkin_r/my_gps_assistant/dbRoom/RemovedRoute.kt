package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "removed_routes")
data class RemovedRoute(
    @PrimaryKey val routeId: Int,
    val title: String,
    val pointsDigest: ByteArray,
    val fromCatalog: Boolean,
)
