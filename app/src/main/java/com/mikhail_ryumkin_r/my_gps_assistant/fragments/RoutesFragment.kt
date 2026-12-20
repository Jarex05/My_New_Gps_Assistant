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
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageBackupRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.RouteImporter
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.RouteCatalog
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import com.mikhail_ryumkin_r.my_gps_assistant.utils.openFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class RoutesFragment : Fragment(), TrackAdapter.Listener {

    private lateinit var binding: FragmentRoutesBinding
    private lateinit var adapter: TrackAdapter
    private var trackItem: TrackItemChet? = null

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
            RouteImporter.Source(stream, size)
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
        importTrack(catalogTitle = route.title) { checkActive ->
            checkActive()
            RouteImporter.Source(assets.open(RouteCatalog.assetPath(route)), route.bytes, compressed = true)
        }
    }

    private fun importTrack(
        catalogTitle: String? = null,
        openSource: (checkActive: () -> Unit) -> RouteImporter.Source,
    ) {
        if (model.deletingTracks.isNotEmpty()) return
        model.routeImporter.start(requireContext(), catalogTitle, openSource)
    }

    private fun showImportProgress(progress: RouteImporter.Progress?) = with(binding) {
        routeImportProgress.visibility = if (progress == null) View.GONE else View.VISIBLE
        routeImportCancel.isEnabled = progress is RouteImporter.Progress.Opening || progress is RouteImporter.Progress.Reading
        routeImportBar.isIndeterminate = (progress as? RouteImporter.Progress.Reading)?.totalBytes == null
        when (progress) {
            is RouteImporter.Progress.Opening -> routeImportStatus.setText(
                if (progress.fromCatalog) R.string.route_catalog_opening else R.string.route_import_opening,
            )
            is RouteImporter.Progress.Reading -> {
                val total = progress.totalBytes
                if (total == null) {
                    val size = Formatter.formatFileSize(root.context, progress.bytesRead)
                    routeImportStatus.text = getString(R.string.route_import_bytes, size)
                } else {
                    val percent = (100.0 * progress.bytesRead / total).toInt().coerceIn(0, 99)
                    routeImportBar.progress = percent
                    routeImportStatus.text = getString(R.string.route_import_percent, percent)
                }
            }
            RouteImporter.Progress.Cancelling -> routeImportStatus.setText(R.string.route_import_cancelling)
            RouteImporter.Progress.Saving -> routeImportStatus.setText(R.string.route_import_saving)
            null -> Unit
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
            if (!model.routeImporter.rejectIfBusy(requireContext())) importChooser.launch("*/*")
        }
        binding.routeImportCancel.setOnClickListener { model.routeImporter.cancel() }
        viewLifecycleOwner.lifecycleScope.launch {
            model.routeImporter.progress.collect(::showImportProgress)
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
        val routeId = track.id ?: return
        if (routeId in model.deletingTracks) return
        when (type) {
            TrackAdapter.ClickType.SAVE -> {
                if (track.fromCatalog) return
                trackItem = track
                exportChooser.launch(null)
            }
            TrackAdapter.ClickType.DELETE -> {
                if (model.routeImporter.progress.value != null) return
                val context = requireContext().applicationContext
                model.deletingTracks.add(routeId)
                lifecycleScope.launch {
                    try {
                        val pointsDigest = withContext(Dispatchers.IO) {
                            val job = currentCoroutineContext()
                            try {
                                MileageBackupRoute.forTrack(context.filesDir, track, job::ensureActive).pointsDigest
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w("RoutesFragment", "Не удалось сверить удаляемую карту", e)
                                null
                            }
                        }
                        withContext(NonCancellable) {
                            model.deleteTrack(track, pointsDigest)
                            if (!MyLocationService.launcher.starting || model.currentTrack.value == null) {
                                MyLocationService.stopNavigationForRemovedRoute(context, routeId)
                            }
                            withContext(Dispatchers.IO) {
                                LongTrack.fileFor(context.filesDir, track.geoPoints)?.delete()
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("RoutesFragment", "Не удалось удалить маршрут", e)
                        Toast.makeText(context, R.string.track_delete_failed, Toast.LENGTH_SHORT).show()
                    } finally {
                        model.deletingTracks.remove(routeId)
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
