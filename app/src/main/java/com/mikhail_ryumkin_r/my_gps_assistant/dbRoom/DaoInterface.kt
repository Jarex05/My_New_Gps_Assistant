package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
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

    @Insert
    suspend fun appendRecordingDraftPoint(point: RecordingDraftPoint)

    @Query("SELECT meters FROM recording_draft_points ORDER BY id DESC LIMIT 1")
    suspend fun lastRecordingDraftMeters(): Float?

    @Query("SELECT * FROM recording_draft_points ORDER BY id")
    suspend fun recordingDraftPoints(): List<RecordingDraftPoint>

    @Query("DELETE FROM recording_draft_points")
    suspend fun discardRecordingDraft()

    @Transaction
    suspend fun saveRecordingDraft(title: String) {
        val points = recordingDraftPoints()
        check(points.isNotEmpty()) { "No recorded points to save" }
        insertTrack(points.toRecordedTrack(title))
        discardRecordingDraft()
    }
}
