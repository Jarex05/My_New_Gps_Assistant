package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DaoInterface {
    @Insert
    suspend fun insertTrack(trackItemChet: TrackItemChet)
    @Query("SELECT * FROM TRACKCHET")
    fun getAllTracks(): Flow<List<TrackItemChet>>

    // Codex: Загружаем точки по идентификатору маршрута из Intent.
    @Query("SELECT geo_points FROM trackChet WHERE id = :id")
    suspend fun getTrackPoints(id: Int): String?
    @Delete
    suspend fun deleteTrack(trackItemChet: TrackItemChet)
}