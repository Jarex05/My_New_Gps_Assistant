package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.KlubMileage
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageStore
import kotlin.math.roundToInt

internal class RouteMileageDialog(
    private val context: Context,
    private val routeId: Int,
    private val routeTitle: String,
    private val exportFile: () -> Unit,
    private val importFile: () -> Unit,
    private val currentRouteMeters: () -> Int?,
) {
    private val store = RouteMileageStore(context)
    private var dialog: AlertDialog? = null

    fun show() {
        val marks = store.load(routeId)
        val builder = AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.mileage_route_title, routeTitle))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.mileage_record_here) { _, _ -> record() }
            .setNeutralButton(R.string.mileage_file_actions) { _, _ -> showFileActions(marks.isNotEmpty()) }
        if (marks.isEmpty()) {
            builder.setMessage(R.string.mileage_no_marks)
        } else {
            val descriptions = marks.map { mark ->
                val raw = address(mark.routeMeters)
                val reference = mark.referenceMeters
                when {
                    mark.referenceNeedsReview -> context.getString(R.string.mileage_review_mark, raw)
                    reference == null -> context.getString(R.string.mileage_draft, raw)
                    else -> context.getString(R.string.mileage_mark, raw, address(reference), reference - mark.routeMeters)
                }
            }
            val adapter = ArrayAdapter(builder.context, R.layout.item_mileage_mark, descriptions)
            builder.setAdapter(adapter) { _, index -> edit(marks[index]) }
        }
        dialog = builder.show()
    }

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }

    private fun showFileActions(hasMarks: Boolean) {
        val actions = buildList<Pair<Int, () -> Unit>> {
            if (hasMarks) add(R.string.mileage_export to exportFile)
            add(R.string.mileage_import to importFile)
        }
        dialog = AlertDialog.Builder(context)
            .setTitle(routeTitle)
            .setItems(actions.map { context.getString(it.first) }.toTypedArray()) { _, index ->
                actions[index].second()
            }
            .setNegativeButton(R.string.mileage_back) { _, _ -> show() }
            .show()
    }

    private fun record() {
        val routeMeters = currentRouteMeters()
        if (routeMeters == null) {
            Toast.makeText(context, R.string.mileage_wait_for_fix, Toast.LENGTH_SHORT).show()
            show()
            return
        }
        val marks = store.load(routeId)
        val existing = marks.firstOrNull { it.routeMeters == routeMeters }
        if (existing != null) {
            edit(existing)
        } else {
            val mark = MileageMark(routeMeters)
            store.save(routeId, marks + mark)
            edit(mark)
        }
    }

    private fun edit(mark: MileageMark) {
        val kilometer = numberField(R.string.mileage_kilometer)
        val meter = numberField(R.string.mileage_meter)
        mark.enteredReferenceMeters?.let {
            val reference = KlubMileage.at(it)
            kilometer.setText(reference.kilometer.toString())
            meter.setText(reference.meter.toString().padStart(3, '0'))
        }
        val padding = (24 * context.resources.displayMetrics.density).roundToInt()
        val fields = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, 0)
            addView(TextView(context).apply {
                text = context.getString(R.string.mileage_map_reading, address(mark.routeMeters))
            })
            addView(kilometer)
            addView(meter)
            if (mark.referenceNeedsReview) {
                addView(TextView(context).apply { setText(R.string.mileage_review_reference) })
            }
            addView(TextView(context).apply { setText(R.string.mileage_next_start) })
        }
        val editor = AlertDialog.Builder(context)
            .setTitle(R.string.mileage_reference)
            .setView(fields)
            .setPositiveButton(R.string.mileage_save, null)
            .setNegativeButton(R.string.mileage_back) { _, _ -> show() }
            .setNeutralButton(R.string.mileage_delete) { _, _ -> confirmDelete(mark) }
            .show()
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val km = kilometer.text.toString().toIntOrNull()
            val meters = meter.text.toString().toIntOrNull()
            when {
                km == null || km !in KlubMileage.kilometers ->
                    kilometer.error = context.getString(R.string.mileage_kilometer_error)
                meters == null || meters !in KlubMileage.meters ->
                    meter.error = context.getString(R.string.mileage_meter_error)
                else -> {
                    val updated = MileageMark(mark.routeMeters, KlubMileage(km, meters).routeMeters)
                    val marks = store.load(routeId).filterNot { it.routeMeters == mark.routeMeters }
                    if (store.save(routeId, marks + updated)) {
                        editor.dismiss()
                        show()
                    } else {
                        meter.error = context.getString(R.string.mileage_conflicting_mark)
                    }
                }
            }
        }
        dialog = editor
    }

    private fun confirmDelete(mark: MileageMark) {
        dialog = AlertDialog.Builder(context)
            .setMessage(context.getString(R.string.mileage_confirm_delete, address(mark.routeMeters)))
            .setNegativeButton(android.R.string.cancel) { _, _ -> edit(mark) }
            .setPositiveButton(R.string.mileage_delete) { _, _ ->
                store.save(routeId, store.load(routeId).filterNot { it.routeMeters == mark.routeMeters })
                show()
            }
            .show()
    }

    private fun address(meters: Int): String {
        val mileage = KlubMileage.at(meters)
        return context.getString(R.string.mileage_address, mileage.kilometer, mileage.meter)
    }

    private fun numberField(label: Int) = EditText(context).apply {
        hint = context.getString(label)
        inputType = InputType.TYPE_CLASS_NUMBER
    }
}
