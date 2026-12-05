package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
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
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import com.mikhail_ryumkin_r.my_gps_assistant.utils.openFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStreamReader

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

    // Codex: читаем и проверяем файл до добавления маршрута в базу.
    private val importChooser = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importTrack(uri)
    }

    private fun importTrack(uri: Uri) {
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            val result = try {
                val track = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw IOException("Файловый провайдер не открыл поток")
                    InputStreamReader(stream, Charsets.UTF_8.newDecoder()).use(TrackFileFormat::read)
                }
                model.insertTrack(track)
                R.string.track_import_success
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                R.string.track_import_invalid
            } catch (e: Exception) {
                Log.w("RoutesFragment", "Не удалось импортировать маршрут", e)
                R.string.track_import_failed
            }
            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
        }
    }

    // Codex: сохраняем в выбранную папку файл нового формата.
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
                    val content = TrackFileFormat.encode(track)
                    val directory = DocumentFile.fromTreeUri(context, uri)
                        ?: throw IOException("Папка экспорта недоступна")
                    val name = track.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
                        .trim().take(100).ifBlank { "маршрут" }
                    val file = directory.createFile("text/plain", "gps_name_$name.txt")
                        ?: throw IOException("Не удалось создать файл маршрута")
                    try {
                        val stream = context.contentResolver.openOutputStream(file.uri)
                            ?: throw IOException("Файловый провайдер не открыл поток записи")
                        stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    } catch (e: Exception) {
                        // Codex: при ошибке убираем только что созданный неполный файл.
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
                trackItem = track
                exportChooser.launch(null)
            }
            TrackAdapter.ClickType.DELETE -> model.deleteTrack(track)
            TrackAdapter.ClickType.OPEN -> {
                model.currentTrack.value = track
                openFragment(HomeFragment.newInstance())
            }
        }
    }

    companion object {
        @JvmStatic
        fun newInstance() = RoutesFragment()
    }
}
