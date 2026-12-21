package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class WarningEditorRoute(val id: Int, val title: String)

enum class RouteImportResult { ADDED, RESTORED, ALREADY_ADDED }

@Dao
interface DaoInterface {
    @Insert
    suspend fun insertTrack(trackItemChet: TrackItemChet)
    @Query("SELECT * FROM TRACKCHET")
    fun getAllTracks(): Flow<List<TrackItemChet>>

    @Query("SELECT DISTINCT title FROM trackChet WHERE from_catalog = 1")
    fun observeCatalogTitles(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM trackChet WHERE from_catalog = 1 AND title = :title)")
    suspend fun hasCatalogRoute(title: String): Boolean

    @Query("SELECT id, title FROM trackChet ORDER BY title COLLATE NOCASE, id")
    fun observeWarningEditorRoutes(): Flow<List<WarningEditorRoute>>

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun rememberRemovedRoute(route: RemovedRoute)

    @Query("SELECT title FROM removed_routes WHERE routeId = :routeId")
    suspend fun removedRouteTitle(routeId: Int): String?

    @Query(
        "SELECT routeId FROM removed_routes " +
            "WHERE title = :title AND pointsDigest = :pointsDigest AND fromCatalog = :fromCatalog LIMIT 2"
    )
    suspend fun removedRouteIds(title: String, pointsDigest: ByteArray, fromCatalog: Boolean): List<Int>

    @Query("DELETE FROM removed_routes WHERE routeId = :routeId")
    suspend fun forgetRemovedRoute(routeId: Int)

    @Transaction
    suspend fun removeTrack(track: TrackItemChet, pointsDigest: ByteArray?) {
        val routeId = track.id ?: return
        if (getTrack(routeId)?.geoPoints != track.geoPoints) return
        if (pointsDigest != null) {
            rememberRemovedRoute(RemovedRoute(routeId, track.title.trim(), pointsDigest, track.fromCatalog))
        }
        deleteTrack(track)
    }

    @Transaction
    suspend fun importTrack(track: TrackItemChet, pointsDigest: ByteArray): Boolean {
        val removedId = removedRouteIds(track.title.trim(), pointsDigest, track.fromCatalog).singleOrNull()
        insertTrack(track.copy(id = removedId))
        if (removedId != null) forgetRemovedRoute(removedId)
        return removedId != null
    }

    @Transaction
    suspend fun importCatalogTrack(track: TrackItemChet, pointsDigest: ByteArray): RouteImportResult {
        require(track.fromCatalog)
        if (hasCatalogRoute(track.title)) return RouteImportResult.ALREADY_ADDED
        return if (importTrack(track, pointsDigest)) RouteImportResult.RESTORED else RouteImportResult.ADDED
    }

    @Insert
    suspend fun appendRecordingDraftPoint(point: RecordingDraftPoint)

    @Query("SELECT meters FROM recording_draft_points ORDER BY id DESC LIMIT 1")
    suspend fun lastRecordingDraftMeters(): Float?

    @Query("SELECT MIN(meters) AS minMeters, MAX(meters) AS maxMeters FROM recording_draft_points")
    suspend fun recordingDraftBounds(): RecordingDraftBounds

    @Query("""
        SELECT DISTINCT CAST(meters / 100 AS INTEGER)
        FROM recording_draft_points
        WHERE meters BETWEEN CAST(meters / 100 AS INTEGER) * 100 + 1
            AND CAST(meters / 100 AS INTEGER) * 100 + 99
    """)
    suspend fun recordingDraftOccupiedPickets(): List<Int>

    @Transaction
    suspend fun recordingDraftMissingPickets(): List<Int> {
        val (first, last) = recordingDraftBounds()
        if (first == null || last == null) return emptyList()
        return missingRecordingPickets(first, last, recordingDraftOccupiedPickets().toSet())
    }

    @Query("SELECT * FROM recording_draft_points ORDER BY id")
    suspend fun recordingDraftPoints(): List<RecordingDraftPoint>

    @Insert
    suspend fun appendRecordingDraftGap(gap: RecordingDraftGap)

    @Query("SELECT * FROM recording_draft_gaps ORDER BY id")
    suspend fun recordingDraftGaps(): List<RecordingDraftGap>

    @Query("DELETE FROM recording_draft_gaps")
    suspend fun clearRecordingDraftGaps()

    @Query("DELETE FROM recording_draft_points")
    suspend fun clearRecordingDraftPoints()

    @Transaction
    suspend fun discardRecordingDraft() {
        clearRecordingDraftPoints()
        clearRecordingDraftGaps()
    }

    @Transaction
    suspend fun saveRecordingDraft(title: String) {
        val points = recordingDraftPoints()
        check(points.isNotEmpty()) { "No recorded points to save" }
        insertTrack(points.toRecordedTrack(title))
        discardRecordingDraft()
    }
}

data class RecordingDraftBounds(val minMeters: Float?, val maxMeters: Float?)

internal fun missingRecordingPickets(first: Float, last: Float, occupied: Set<Int>): List<Int> {
    val firstFull = kotlin.math.ceil((first.toDouble() - 1) / 100).toInt().coerceAtLeast(0)
    val lastFull = kotlin.math.floor((last.toDouble() - 99) / 100).toInt()
    return (firstFull..lastFull).filterNot { it in occupied }
}
