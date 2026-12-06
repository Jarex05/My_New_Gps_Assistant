package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentDu61ImportBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Parser
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61PdfReader
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Row
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Du61ImportFragment : Fragment() {
    private var binding: FragmentDu61ImportBinding? = null
    private var rows = emptyList<Du61Row>()
    private var fileLabel: String? = null
    private var fileDirection: Du61Direction? = null
    private var directionBeforePdfReplacement: Du61Direction? = null
    private var dialog: AlertDialog? = null
    private var busy = false
    private lateinit var dbManager: MyDbManagerLimitations

    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val previousDirection = directionBeforePdfReplacement
        directionBeforePdfReplacement = null
        val screen = binding ?: return@registerForActivityResult
        if (uri != null) {
            readPdf(uri)
        } else if (previousDirection != null) {
            checkDirection(screen, previousDirection)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val view = FragmentDu61ImportBinding.inflate(inflater, container, false)
        binding = view
        return view.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val screen = checkNotNull(binding)
        dbManager = MyDbManagerLimitations(requireContext().applicationContext)
        screen.selectPdf.setOnClickListener {
            openPdf.launch(arrayOf("application/pdf"))
        }
        // Codex: проверяем соответствие уже загруженному PDF при ручном выборе направления.
        val onDirectionClick = View.OnClickListener {
            val detected = fileDirection
            if (detected != null && detected != selectedDirection(screen)) {
                showDirectionMismatch(screen, detected, manuallyChanged = true)
            }
        }
        screen.du61Even.setOnClickListener(onDirectionClick)
        screen.du61Odd.setOnClickListener(onDirectionClick)
        // Codex: правила ввода доступны в отдельном окне, чтобы форма помещалась целиком.
        screen.filterHelp.setOnClickListener {
            dialog = AlertDialog.Builder(requireContext())
                .setTitle(R.string.du61_filter_help_title)
                .setMessage(R.string.du61_filter_help)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        screen.previewImport.setOnClickListener { showPreview(screen) }
        screen.deleteImported.setOnClickListener { confirmDelete(selectedDirection(screen)) }
        render()
    }

    private fun readPdf(uri: Uri) {
        val context = requireContext().applicationContext
        rows = emptyList()
        fileLabel = null
        fileDirection = null
        perform(R.string.du61_read_failed, {
            withContext(Dispatchers.IO) {
                val parsed = Du61PdfReader.read(context, uri)
                val name = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                }.getOrNull()
                parsed to name
            }
        }) { (parsed, name) ->
            rows = parsed
            fileLabel = if (name == null) getString(R.string.du61_pdf_loaded)
                else getString(R.string.du61_file_selected, name)
            showStatus(getString(R.string.du61_rows_loaded, parsed.size))
            val screen = binding ?: return@perform
            val detected = Du61Parser.detectDirection(parsed)
            fileDirection = detected
            if (detected != null && detected != selectedDirection(screen)) {
                showDirectionMismatch(screen, detected, manuallyChanged = false)
            }
        }
    }

    // Codex: после ручной смены предлагаем другой PDF или возвращаем направление текущего файла.
    private fun showDirectionMismatch(
        screen: FragmentDu61ImportBinding,
        detected: Du61Direction,
        manuallyChanged: Boolean
    ) {
        val message = if (detected == Du61Direction.EVEN) R.string.du61_direction_mismatch_even
            else R.string.du61_direction_mismatch_odd
        val builder = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_direction_mismatch_title)
            .setMessage(message)
        if (manuallyChanged) {
            builder.setNegativeButton(R.string.du61_restore_pdf_direction) { _, _ ->
                checkDirection(screen, detected)
            }.setPositiveButton(R.string.du61_pick_another_pdf) { _, _ ->
                directionBeforePdfReplacement = detected
                openPdf.launch(arrayOf("application/pdf"))
            }.setOnCancelListener {
                checkDirection(screen, detected)
            }
        } else {
            builder.setNegativeButton(R.string.du61_keep_direction, null)
                .setPositiveButton(R.string.du61_switch_direction) { _, _ -> checkDirection(screen, detected) }
        }
        dialog = builder.show()
    }

    private fun checkDirection(screen: FragmentDu61ImportBinding, direction: Du61Direction) {
        screen.direction.check(if (direction == Du61Direction.EVEN) R.id.du61Even else R.id.du61Odd)
    }

    // Codex: выборка и удаление используют одно и то же выбранное направление.
    private fun selectedDirection(screen: FragmentDu61ImportBinding): Du61Direction =
        if (screen.direction.checkedRadioButtonId == R.id.du61Even) Du61Direction.EVEN else Du61Direction.ODD

    // Codex: каждая выборка добавляется отдельной операцией после просмотра диапазонов.
    private fun showPreview(screen: FragmentDu61ImportBinding) {
        val direction = selectedDirection(screen)
        val kmFrom = screen.kmFrom.text.toString().toIntOrNull()
        val kmTo = screen.kmTo.text.toString().toIntOrNull()
        // Codex: проверяем километры в порядке выбранного направления.
        val kilometers = direction.kilometerRange(kmFrom, kmTo)
        if (kilometers == null) {
            val message = if (direction == Du61Direction.EVEN) R.string.du61_invalid_km
                else R.string.du61_invalid_km_odd
            showStatus(getString(message))
            return
        }

        val speedFrom = screen.speedFrom.text.toString().ifBlank { "1" }.toIntOrNull()
        val speedTo = screen.speedTo.text.toString().ifBlank { "999" }.toIntOrNull()
        if (speedFrom == null || speedTo == null || speedFrom !in 1..999 || speedTo !in speedFrom..999) {
            showStatus(getString(R.string.du61_invalid_speed))
            return
        }

        val selection = Du61Parser.select(rows, direction, kilometers, speedFrom..speedTo)
        val status = if (selection.matches.isEmpty()) getString(R.string.du61_no_matches, selection.unsupportedSpeeds)
            else getString(R.string.du61_matches, selection.matches.size, selection.unsupportedSpeeds)
        showStatus(status)
        if (selection.matches.isEmpty()) return

        val items = selection.matches.map { match ->
            val limit = match.limit
            val item = getString(
                R.string.du61_preview_row, limit.start.km, limit.start.picket,
                limit.end.km, limit.end.picket, limit.speed, match.source.page, match.source.place
            )
            // Codex: отмечаем графу сигнала и наличие озвучивания для импортируемой скорости.
            if (match.speedFromSignalColumn) {
                val label = if (limit.speed in MyDbNameClass.ANNOUNCED_LIMITATION_SPEEDS)
                    R.string.du61_speed_from_signal_column else R.string.du61_signal_speed_without_audio
                item + "\n" + getString(label)
            } else item
        }.toTypedArray()
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_preview)
            .setItems(items, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.du61_add) { _, _ ->
                perform(R.string.du61_write_failed, {
                    dbManager.insertDu61(direction, selection.matches.map { it.limit })
                }) { inserted ->
                    // Codex: очищаем поля выборки после успешного сохранения.
                    screen.kmFrom.text?.clear()
                    screen.kmTo.text?.clear()
                    screen.speedFrom.text?.clear()
                    screen.speedTo.text?.clear()
                    showStatus(getString(R.string.du61_inserted, inserted, items.size - inserted))
                }
            }
            .show()
    }

    private fun confirmDelete(direction: Du61Direction) {
        val message = if (direction == Du61Direction.EVEN) R.string.du61_delete_prompt_even
            else R.string.du61_delete_prompt_odd
        dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.du61_delete)
            .setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.du61_confirm_delete) { _, _ ->
                perform(R.string.du61_write_failed, { dbManager.deleteDu61(direction) }) { deleted ->
                    showStatus(getString(R.string.du61_deleted, deleted))
                }
            }
            .show()
    }

    private fun <T> perform(@StringRes errorMessage: Int, action: suspend () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        render()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                done(action())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Du61ImportFragment", "Операция с предупреждениями ДУ-61 не завершилась", e)
                showStatus(getString(errorMessage))
            } finally {
                busy = false
                render()
            }
        }
    }

    private fun showStatus(text: String) {
        binding?.status?.text = text
    }

    private fun render() {
        val screen = binding ?: return
        screen.fileName.text = fileLabel ?: getString(R.string.du61_no_file)
        screen.progress.isVisible = busy
        // Codex: не меняем направление, пока приложение читает PDF или обновляет базу.
        screen.du61Even.isEnabled = !busy
        screen.du61Odd.isEnabled = !busy
        screen.selectPdf.isEnabled = !busy
        screen.previewImport.isEnabled = !busy && rows.isNotEmpty()
        screen.deleteImported.isEnabled = !busy
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        binding = null
        super.onDestroyView()
    }
}
