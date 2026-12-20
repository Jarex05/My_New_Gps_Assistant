package com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.annotation.MainThread
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RouteImportResult
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageBackupRoute
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

internal class RouteImporter(
    private val scope: CoroutineScope,
    private val hasCatalogRoute: suspend (String) -> Boolean,
    private val save: suspend (TrackItemChet, ByteArray) -> RouteImportResult,
) {
    sealed interface Progress {
        data class Opening(val fromCatalog: Boolean) : Progress
        data class Reading(val bytesRead: Long, val totalBytes: Long?) : Progress
        data object Saving : Progress
        data object Cancelling : Progress
    }

    data class Source(val stream: InputStream, val bytes: Long?, val compressed: Boolean = false)

    private val progressState = MutableStateFlow<Progress?>(null)
    val progress = progressState.asStateFlow()
    private var job: Job? = null

    fun rejectIfBusy(context: Context): Boolean {
        if (progress.value == null) return false
        Toast.makeText(context.applicationContext, R.string.route_import_already_running, Toast.LENGTH_SHORT).show()
        return true
    }

    @MainThread
    fun start(context: Context, catalogTitle: String?, openSource: (checkActive: () -> Unit) -> Source) {
        if (rejectIfBusy(context)) return
        val app = context.applicationContext
        progressState.value = Progress.Opening(catalogTitle != null)
        job = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    importRoute(app, catalogTitle, openSource)
                }
                showResult(app, when (result) {
                    RouteImportResult.ADDED -> R.string.track_import_success
                    RouteImportResult.RESTORED -> R.string.track_import_restored
                    RouteImportResult.ALREADY_ADDED -> R.string.track_catalog_already_added
                })
            } catch (e: CancellationException) {
                if (progress.value == Progress.Cancelling) showResult(app, R.string.route_import_cancelled)
                throw e
            } catch (_: IllegalArgumentException) {
                showResult(app, R.string.track_import_invalid)
            } catch (e: Exception) {
                Log.w("RouteImporter", "Не удалось импортировать маршрут", e)
                showResult(app, R.string.track_import_failed)
            } finally {
                progressState.value = null
            }
        }
    }

    @MainThread
    fun cancel() {
        when (progress.value) {
            is Progress.Opening, is Progress.Reading -> {
                progressState.value = Progress.Cancelling
                job?.cancel()
            }
            else -> Unit
        }
    }

    private suspend fun importRoute(
        context: Context,
        catalogTitle: String?,
        openSource: (checkActive: () -> Unit) -> Source,
    ): RouteImportResult {
        if (catalogTitle != null && hasCatalogRoute(catalogTitle)) return RouteImportResult.ALREADY_ADDED
        val checkActive = currentCoroutineContext()::ensureActive
        var file: File? = null
        var saved = false
        try {
            val source = openSource(checkActive)
            val track = source.stream.use { stream ->
                publishReading(0, source.bytes)
                val counted = ImportProgressStream(stream, checkActive) { bytes -> publishReading(bytes, source.bytes) }
                val input = if (source.compressed) GZIPInputStream(counted, 64 * 1024) else counted
                InputStreamReader(input, Charsets.UTF_8.newDecoder()).use { reader ->
                    LongTrack.import(context.filesDir, reader, checkActive).also {
                        file = LongTrack.fileFor(context.filesDir, it.geoPoints)
                    }
                }
            }
            require(catalogTitle == null || track.title == catalogTitle)
            val identity = MileageBackupRoute.forTrack(context.filesDir, track, checkActive)
            return withContext(Dispatchers.Main.immediate) {
                progressState.value = Progress.Saving
                withContext(NonCancellable) {
                    val result = save(track.copy(fromCatalog = catalogTitle != null), identity.pointsDigest)
                    saved = result != RouteImportResult.ALREADY_ADDED
                    result
                }
            }
        } finally {
            if (!saved) file?.delete()
        }
    }

    private fun publishReading(bytesRead: Long, totalBytes: Long?) {
        progressState.update { current ->
            when (current) {
                is Progress.Opening, is Progress.Reading -> Progress.Reading(bytesRead, totalBytes)
                else -> current
            }
        }
    }

    private fun showResult(context: Context, message: Int) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    private class ImportProgressStream(
        input: InputStream,
        private val checkActive: () -> Unit,
        private val publish: (Long) -> Unit,
    ) : FilterInputStream(input) {
        private var bytesRead = 0L
        private var nextUpdate = 1L

        override fun read(): Int {
            checkActive()
            return super.read().also { if (it >= 0) advance(1) else publish(bytesRead) }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            checkActive()
            return super.read(buffer, offset, length).also {
                if (it > 0) advance(it) else if (it < 0) publish(bytesRead)
            }
        }

        private fun advance(count: Int) {
            bytesRead += count
            if (bytesRead >= nextUpdate) {
                publish(bytesRead)
                nextUpdate = bytesRead + 256L * 1024
            }
        }
    }
}
