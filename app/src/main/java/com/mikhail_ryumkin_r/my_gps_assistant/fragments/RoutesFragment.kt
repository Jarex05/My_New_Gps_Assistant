package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.documentfile.provider.DocumentFile
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentRoutesBinding
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackAdapter
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.RouteCatalog
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import com.mikhail_ryumkin_r.my_gps_assistant.utils.openFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

class RoutesFragment : Fragment(), TrackAdapter.Listener {

    private lateinit var binding: FragmentRoutesBinding
    private lateinit var adapter: TrackAdapter
    private var trackItem: TrackItemChet? = null
    private var importJob: Job? = null

    private val model: MainViewModel by activityViewModels {
        MainViewModel.ViewModelFactory((requireContext().applicationContext as MainApp).database)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentRoutesBinding.inflate(inflater, container, false)
        return binding.root
    }

    // # Кодекс: читаем и проверяем файл до добавления маршрута в базу.
    private val importChooser = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importFromPhone(uri)
    }

    private fun importFromPhone(uri: Uri) {
        val resolver = requireContext().applicationContext.contentResolver
        importTrack { checkActive ->
            val size = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) {
                        cursor.getLong(column).takeIf { it > 0 }
                    } else null
                }
            }.getOrNull()
            checkActive()
            val stream = resolver.openInputStream(uri)
                ?: throw IOException("Файловый провайдер не открыл поток")
            ImportSource(stream, size)
        }
    }

    private fun importFromCatalog(asset: String) {
        val context = requireContext()
        val assets = context.assets
        val route = try {
            RouteCatalog.read(assets).firstOrNull { it.file == asset }
        } catch (e: Exception) {
            Log.w("RoutesFragment", "Не удалось открыть каталог маршрутов", e)
            null
        }
        if (route == null) {
            Toast.makeText(context, R.string.route_catalog_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        importTrack(fromCatalog = true) { checkActive ->
            checkActive()
            ImportSource(assets.open(RouteCatalog.assetPath(route)), route.bytes, compressed = true)
        }
    }

    private fun importTrack(
        fromCatalog: Boolean = false,
        openSource: (checkActive: () -> Unit) -> ImportSource,
    ) {
        if (importJob?.isCompleted == false) return
        val context = requireContext().applicationContext
        val views = binding
        val progress = MutableStateFlow<ImportProgress?>(null)
        views.routeImportProgress.visibility = View.VISIBLE
        views.routeImportBar.isIndeterminate = true
        views.routeImportStatus.setText(
            if (fromCatalog) R.string.route_catalog_opening else R.string.route_import_opening,
        )
        views.routeImportCancel.isEnabled = true
        views.idFileInOpen.isEnabled = false
        var cancelledByUser = false

        val job = viewLifecycleOwner.lifecycleScope.launch {
            val updates = launch {
                progress.collect { state ->
                    if (state == null || !views.routeImportCancel.isEnabled) return@collect
                    val size = state.totalBytes
                    views.routeImportBar.isIndeterminate = size == null
                    if (size != null) {
                        val percent = (100.0 * state.bytesRead / size).toInt().coerceIn(0, 99)
                        views.routeImportBar.progress = percent
                        views.routeImportStatus.text = context.getString(R.string.route_import_percent, percent)
                    } else {
                        val sizeRead = Formatter.formatFileSize(context, state.bytesRead)
                        views.routeImportStatus.text = context.getString(R.string.route_import_bytes, sizeRead)
                    }
                }
            }
            val result = try {
                withContext(Dispatchers.IO) {
                    val jobContext = currentCoroutineContext()
                    var file: File? = null
                    var saved = false
                    try {
                        jobContext.ensureActive()
                        val source = openSource(jobContext::ensureActive)
                        val track = source.stream.use { stream ->
                            progress.value = ImportProgress(0, source.bytes)
                            val counted = ImportProgressStream(stream, jobContext::ensureActive) { bytes ->
                                progress.value = ImportProgress(bytes, source.bytes)
                            }
                            val input = if (source.compressed) GZIPInputStream(counted, 64 * 1024) else counted
                            InputStreamReader(input, Charsets.UTF_8.newDecoder()).use { reader ->
                                val route = LongTrack.import(context.filesDir, reader, jobContext::ensureActive)
                                file = LongTrack.fileFor(context.filesDir, route.geoPoints)
                                route
                            }
                        }
                        withContext(Dispatchers.Main.immediate) {
                            views.routeImportCancel.isEnabled = false
                            views.routeImportBar.isIndeterminate = true
                            views.routeImportStatus.setText(R.string.route_import_saving)
                        }
                        // # Кодекс: При отмене сохраняем согласованность записи в базе и готового файла.
                        withContext(NonCancellable) {
                            model.insertTrack(track.copy(fromCatalog = fromCatalog))
                            saved = true
                        }
                    } finally {
                        if (!saved) file?.delete()
                    }
                }
                R.string.track_import_success
            } catch (e: CancellationException) {
                if (cancelledByUser) Toast.makeText(context, R.string.route_import_cancelled, Toast.LENGTH_SHORT).show()
                throw e
            } catch (e: IllegalArgumentException) {
                R.string.track_import_invalid
            } catch (e: Exception) {
                Log.w("RoutesFragment", "Не удалось импортировать маршрут", e)
                R.string.track_import_failed
            } finally {
                updates.cancel()
                views.routeImportProgress.visibility = View.GONE
                views.routeImportCancel.setOnClickListener(null)
                views.idFileInOpen.isEnabled = true
            }
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
        importJob = job
        views.routeImportCancel.setOnClickListener {
            cancelledByUser = true
            views.routeImportCancel.isEnabled = false
            views.routeImportBar.isIndeterminate = true
            views.routeImportStatus.setText(R.string.route_import_cancelling)
            job.cancel()
        }
    }

    private data class ImportProgress(val bytesRead: Long, val totalBytes: Long?)
    private data class ImportSource(val stream: InputStream, val bytes: Long?, val compressed: Boolean = false)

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

    // # Кодекс: сохраняем в выбранную папку файл нового формата.
    private val exportChooser = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val item = trackItem
        trackItem = null
        if (uri != null && item != null) exportTrack(uri, item)
    }

    private fun exportTrack(uri: Uri, track: TrackItemChet) {
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val fileForTrack = LongTrack.fileFor(context.filesDir, track.geoPoints)
                    val indexed = fileForTrack?.let(LongTrack::read)
                    val jobContext = currentCoroutineContext()
                    val directory = DocumentFile.fromTreeUri(context, uri)
                        ?: throw IOException("Папка экспорта недоступна")
                    val name = track.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
                        .trim().take(100).ifBlank { "маршрут" }
                    val file = directory.createFile("text/plain", "gps_name_$name.txt")
                        ?: throw IOException("Не удалось создать файл маршрута")
                    try {
                        val stream = context.contentResolver.openOutputStream(file.uri)
                            ?: throw IOException("Файловый провайдер не открыл поток записи")
                        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                            if (indexed != null) indexed.write(track, writer, jobContext::ensureActive)
                            else writer.write(TrackFileFormat.encode(track))
                        }
                    } catch (e: Exception) {
                        // # Кодекс: при ошибке убираем только что созданный неполный файл.
                        runCatching { file.delete() }
                        throw e
                    }
                }
                R.string.track_export_success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("RoutesFragment", "Не удалось экспортировать маршрут", e)
                R.string.track_export_failed
            }
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initRcView()
        getTracks()
        binding.idFileInOpen.setOnClickListener {
            importChooser.launch("*/*")
        }
        arguments?.getString(CATALOG_ASSET)?.let { asset ->
            arguments?.remove(CATALOG_ASSET)
            importFromCatalog(asset)
        }
    }

    private fun getTracks() {
        model.tracks.observe(viewLifecycleOwner) {
            adapter.submitList(it)
            binding.tvEmpty.visibility = if (it.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun initRcView() = with(binding) {
        adapter = TrackAdapter(this@RoutesFragment)
        rcView.layoutManager = LinearLayoutManager(requireContext())
        rcView.adapter = adapter
    }

    override fun onClick(track: TrackItemChet, type: TrackAdapter.ClickType) {
        when (type) {
            TrackAdapter.ClickType.SAVE -> {
                if (track.fromCatalog) return
                trackItem = track
                exportChooser.launch(null)
            }
            TrackAdapter.ClickType.DELETE -> {
                val context = requireContext().applicationContext
                lifecycleScope.launch {
                    withContext(Dispatchers.IO + NonCancellable) {
                        model.deleteTrack(track)
                        LongTrack.fileFor(context.filesDir, track.geoPoints)?.delete()
                    }
                }
            }
            TrackAdapter.ClickType.OPEN -> {
                model.currentTrack.value = track
                openFragment(HomeFragment.newInstance())
            }
        }
    }

    companion object {
        private const val CATALOG_ASSET = "catalogAsset"

        @JvmStatic
        fun newInstance(catalogAsset: String? = null) = RoutesFragment().apply {
            if (catalogAsset != null) arguments = bundleOf(CATALOG_ASSET to catalogAsset)
        }
    }
}
