package com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import androidx.annotation.MainThread
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.MainDb
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RouteImportResult
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.LocationModel
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationModel.LocationModelRecording

@Suppress("UNCHECKED_CAST")
class MainViewModel(db : MainDb) : ViewModel() {

    private val dao = db.getDao()
    val locationUpdates = MutableLiveData<LocationModel?>()
    val locationUpdatesRecording = MutableLiveData<LocationModelRecording?>()
    val currentTrack = MutableLiveData<TrackItemChet?>()
    val tracks = dao.getAllTracks().asLiveData()
    internal val catalogTitles = dao.observeCatalogTitles().asLiveData()
    internal val routeImporter = RouteImporter(viewModelScope, dao::hasCatalogRoute) { track, digest ->
        when {
            track.fromCatalog -> dao.importCatalogTrack(track, digest)
            dao.importTrack(track, digest) -> RouteImportResult.RESTORED
            else -> RouteImportResult.ADDED
        }
    }
    internal val deletingTracks = mutableSetOf<Int>()

    @MainThread
    internal suspend fun restoreNavigationTrack(readSessionRouteId: () -> Int?) {
        while (currentTrack.value == null) {
            val id = readSessionRouteId() ?: return
            val restored = dao.getTrack(id)
            if (readSessionRouteId() != id) continue
            if (currentTrack.value == null) currentTrack.value = restored
            return
        }
    }

    // # Кодекс: ждём завершения записи маршрута, чтобы экран мог обработать ошибку.
    suspend fun insertTrack(trackItem: TrackItemChet) {
        dao.insertTrack(trackItem)
    }

    @MainThread
    suspend fun deleteTrack(trackItem: TrackItemChet, pointsDigest: ByteArray? = null) {
        dao.removeTrack(trackItem, pointsDigest)
        if (trackItem.id != null && currentTrack.value?.id == trackItem.id) currentTrack.value = null
    }


    class ViewModelFactory(private val db: MainDb) : ViewModelProvider.Factory{
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MainViewModel::class.java)){
                return MainViewModel(db) as T
            }
            throw IllegalArgumentException("Неизвестный ViewModelClass")
        }
    }
}
