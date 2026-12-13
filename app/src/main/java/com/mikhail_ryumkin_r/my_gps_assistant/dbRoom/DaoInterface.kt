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

    // # Кодекс: проверяем доступность таблицы маршрутов при старте без чтения всех точек.
    @Query("SELECT EXISTS(SELECT 1 FROM trackChet)")
    suspend fun hasRoutes(): Boolean

    // # Кодекс: Загружаем точки по идентификатору маршрута из Intent.
    @Query("SELECT geo_points FROM trackChet WHERE id = :id")
    suspend fun getTrackPoints(id: Int): String?

    @Query("SELECT title FROM trackChet WHERE id = :id")
    suspend fun getTrackTitle(id: Int): String?

    @Query("SELECT * FROM trackChet WHERE id = :id")
    suspend fun getTrack(id: Int): TrackItemChet?
    @Delete
    suspend fun deleteTrack(trackItemChet: TrackItemChet)
}
