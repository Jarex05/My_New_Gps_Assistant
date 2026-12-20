package com.mikhail_ryumkin_r.my_gps_assistant.utils

import android.app.AlertDialog
import android.view.View
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftGap
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.recordingDistanceKm
import android.content.Context
import android.graphics.Color
import android.util.Log
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.graphics.drawable.toDrawable
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.SaveDialogBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object DialogManager {

    // ************************************************************

    fun showLocEnableDialog(context: Context, listener: Listener){
        val builder = AlertDialog.Builder(context)
        val dialog = builder.create()
        dialog.setTitle(R.string.location_disabled)
        dialog.setMessage(context.getString(R.string.location_dialog_message))
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, "Да"){
                _, _ -> listener.onClick()
        }

        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "Нет"){
                _, _ -> dialog.dismiss()
        }
        dialog.show()
    }

    interface Listener{
        fun onClick()
    }

    // ************************************************************

    fun showLocEnableDialogRecording(context: Context, listenerRecording: ListenerRecording){
        val builder = AlertDialog.Builder(context)
        val dialog = builder.create()
        dialog.setTitle(R.string.location_disabled)
        dialog.setMessage(context.getString(R.string.location_dialog_message))
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, "Да"){
                _, _ -> listenerRecording.onClickRecording()
        }

        dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "Нет"){
                _, _ -> dialog.dismiss()
        }
        dialog.show()
    }

    interface ListenerRecording{
        fun onClickRecording()
    }

    // ************************************************************

    // # Кодекс: подтверждаем сохранение только после завершения записи в базу.
    fun showSaveDialog(
        context: Context,
        scope: CoroutineScope,
        distance: String,
        gaps: List<RecordingDraftGap>,
        recovered: Boolean,
        onDismiss: () -> Unit,
        discardTrack: suspend () -> Unit,
        saveTrack: suspend (String) -> Unit
    ): AlertDialog {
        val binding = SaveDialogBinding.inflate(LayoutInflater.from(context), null, false)
        val dialog = AlertDialog.Builder(context).setView(binding.root).create()
        // # Кодекс: случайное нажатие снаружи или кнопка «Назад» не закрывают черновик.
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        val distanceText = if (recovered) R.string.track_recovered_distance else R.string.track_save_distance
        binding.tvDistance.text = context.getString(distanceText, distance)
        binding.recordingGpsGapNotice.visibility = if (gaps.isEmpty()) View.GONE else View.VISIBLE
        if (gaps.isNotEmpty()) {
            binding.recordingGpsGapNotice.text = buildString {
                append(context.getString(R.string.recording_gps_gap_summary, gaps.size))
                for (gap in gaps.take(3)) {
                    append('\n')
                    append(context.getString(R.string.recording_gps_gap_detail,
                        recordingDistanceKm(gap.meters), (gap.durationMillis + 500) / 1000))
                }
                if (gaps.size > 3) {
                    append('\n')
                    append(context.getString(R.string.recording_gps_gap_more, gaps.size - 3))
                }
            }
        }

        fun setSaving(saving: Boolean) {
            binding.bSave.isEnabled = !saving
            binding.bCancel.isEnabled = !saving
            binding.idTrackTitle.isEnabled = !saving
        }

        binding.bSave.setOnClickListener {
            if (!dialog.isShowing || !binding.bSave.isEnabled) return@setOnClickListener
            val title = binding.idTrackTitle.text.toString()
            if (title.isBlank()) {
                binding.idTrackTitle.error = context.getString(R.string.track_save_title_required)
                return@setOnClickListener
            }

            // # Кодекс: блокируем повторное нажатие, а при ошибке оставляем название в форме.
            setSaving(true)
            scope.launch {
                try {
                    val catalogNameTaken = withContext(Dispatchers.IO) {
                        RouteCatalog.containsTitle(context.assets, title)
                    }
                    if (catalogNameTaken) {
                        setSaving(false)
                        binding.idTrackTitle.requestFocus()
                        binding.idTrackTitle.error = context.getString(R.string.track_save_title_in_catalog)
                        return@launch
                    }
                    saveTrack(title)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("DialogManager", "Не удалось сохранить запись маршрута", e)
                    setSaving(false)
                    Toast.makeText(context, R.string.track_save_failed, Toast.LENGTH_LONG).show()
                    return@launch
                }

                dialog.dismiss()
                Toast.makeText(context, R.string.track_save_success, Toast.LENGTH_SHORT).show()
            }
        }
        // # Кодекс: отменяем запись только после явного подтверждения.
        val discardDialog = AlertDialog.Builder(context)
            .setTitle(R.string.track_discard_title)
            .setMessage(R.string.track_discard_message)
            .setNegativeButton(R.string.track_discard_keep, null)
            .setPositiveButton(R.string.track_discard_confirm) { _, _ ->
                setSaving(true)
                scope.launch {
                    try {
                        discardTrack()
                        dialog.dismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("DialogManager", "Не удалось удалить черновик маршрута", e)
                        setSaving(false)
                        Toast.makeText(context, R.string.track_discard_failed, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .create()
        binding.bCancel.setOnClickListener {
            if (dialog.isShowing && binding.bCancel.isEnabled && !discardDialog.isShowing) {
                discardDialog.show()
            }
        }
        dialog.setOnDismissListener {
            discardDialog.dismiss()
            onDismiss()
        }

        dialog.show()
        dialog.window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        return dialog
    }

    // ************************************************************
}
