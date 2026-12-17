package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.View.MeasureSpec
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SimpleAdapter
import android.widget.TextView
import android.widget.Toast
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.KlubMileage
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageStore
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.sectionsForMileage
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.withKnownMileageSections
import kotlin.math.roundToInt

internal class RouteMileageDialog(
    private val context: Context,
    private val routeId: Int,
    private val routeTitle: String,
    private val exportFile: () -> Unit,
    private val importFile: () -> Unit,
    private val mileageRanges: List<IntRange>?,
    private val profile: RouteWarningProfile?,
    private val currentMark: () -> MileageMark?,
) {
    private val store = RouteMileageStore(context)
    private var dialog: AlertDialog? = null
    private fun loadMarks() = store.load(routeId).withKnownMileageSections(mileageRanges)

    fun show() {
        val saved = loadMarks()
        val corrections = RouteMileageCorrections(saved, mileageRanges)
        val marks = saved.sortedWith(compareBy(MileageMark::routeMeters, MileageMark::section))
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
                    else -> {
                        val reading = context.getString(R.string.mileage_mark, raw, address(reference), reference - mark.routeMeters)
                        if (corrections.uses(mark) || (mileageRanges != null && mark.section == null)) reading
                        else "$reading\n${context.getString(R.string.mileage_mark_overridden)}"
                    }
                }
            }
            val adapter = if (mileageRanges == null) {
                ArrayAdapter(builder.context, R.layout.item_mileage_mark, descriptions)
            } else {
                SimpleAdapter(
                    builder.context,
                    marks.zip(descriptions).map { (mark, description) ->
                        mapOf("reading" to description, "section" to sectionLabel(mark.section))
                    },
                    R.layout.item_mileage_section_mark,
                    arrayOf("reading", "section"),
                    intArrayOf(R.id.mileage_mark_reading, R.id.mileage_mark_section),
                )
            }
            val screen = context.resources.configuration.screenHeightDp
            val height = (screen * 0.45f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
            val list = object : ListView(builder.context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    val available = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) height
                    else minOf(height, MeasureSpec.getSize(heightMeasureSpec))
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST))
                }
            }
            list.adapter = adapter
            list.setOnItemClickListener { _, _, index, _ ->
                dismiss()
                openMark(marks[index])
            }
            builder.setView(list)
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
            if (hasMarks) add(R.string.mileage_delete_all to ::confirmDeleteAll)
        }
        dialog = AlertDialog.Builder(context)
            .setTitle(routeTitle)
            .setItems(actions.map { context.getString(it.first) }.toTypedArray()) { _, index ->
                actions[index].second()
            }
            .setNegativeButton(R.string.mileage_back) { _, _ -> show() }
            .show()
    }

    private fun confirmDeleteAll() {
        dialog = AlertDialog.Builder(context)
            .setTitle(R.string.mileage_delete_all)
            .setMessage(context.getString(R.string.mileage_confirm_delete_all, routeTitle))
            .setNegativeButton(android.R.string.cancel) { _, _ -> showFileActions(loadMarks().isNotEmpty()) }
            .setPositiveButton(R.string.mileage_delete_all) { _, _ ->
                store.save(routeId, emptyList())
                show()
            }
            .show()
    }

    private fun record() {
        val mark = currentMark()
        if (mark == null || (mileageRanges != null && mark.section == null)) {
            Toast.makeText(context, R.string.mileage_wait_for_fix, Toast.LENGTH_SHORT).show()
            show()
            return
        }
        val marks = loadMarks()
        val existing = marks.firstOrNull { it.position == mark.position }
        if (existing != null) {
            edit(existing)
        } else {
            store.save(routeId, marks + mark)
            edit(mark)
        }
    }

    private fun sectionLabel(section: Int?): String = section?.let { profile?.sectionName(it) }
        ?: context.getString(R.string.mileage_section_pending)

    private fun openMark(mark: MileageMark) {
        val ranges = mileageRanges
        if (ranges == null || mark.section != null) {
            edit(mark)
            return
        }
        val sections = ranges.sectionsForMileage(mark.routeMeters)
        val builder = AlertDialog.Builder(context)
            .setTitle(R.string.mileage_choose_section)
            .setNegativeButton(R.string.mileage_back) { _, _ -> show() }
            .setNeutralButton(R.string.mileage_delete) { _, _ -> confirmDelete(mark) }
        if (sections.isEmpty()) builder.setMessage(R.string.mileage_section_unavailable)
        else builder.setItems(sections.map(::sectionLabel).toTypedArray()) { _, index -> edit(mark, sections[index]) }
        dialog = builder.show()
    }

    private fun edit(mark: MileageMark, section: Int? = mark.section) {
        val kilometer = numberField(R.string.mileage_kilometer, KlubMileage.kilometers.last.toString().length)
        val meter = numberField(R.string.mileage_meter, KlubMileage.meters.last.toString().length)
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
            if (section != null) addView(TextView(context).apply { text = sectionLabel(section) })
            addView(kilometer)
            addView(meter)
            if (mark.referenceNeedsReview) {
                addView(TextView(context).apply { setText(R.string.mileage_review_reference) })
            }
            addView(TextView(context).apply { setText(R.string.mileage_live_update) })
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
                    val updated = mark.copy(
                        referenceMeters = KlubMileage(km, meters).routeMeters,
                        referenceNeedsReview = false,
                        section = section,
                    )
                    val marks = loadMarks().filterNot { it.position == mark.position }
                    if (marks.any { it.position == updated.position }) {
                        meter.error = context.getString(R.string.mileage_section_mark_exists)
                    } else if (store.save(routeId, marks + updated)) {
                        editor.dismiss()
                        show()
                    } else {
                        meter.error = context.getString(R.string.mileage_save_error)
                    }
                }
            }
        }
        dialog = editor
    }

    private fun confirmDelete(mark: MileageMark) {
        dialog = AlertDialog.Builder(context)
            .setMessage(context.getString(R.string.mileage_confirm_delete, address(mark.routeMeters)) +
                if (mileageRanges == null) "" else "\n${sectionLabel(mark.section)}")
            .setNegativeButton(android.R.string.cancel) { _, _ -> openMark(mark) }
            .setPositiveButton(R.string.mileage_delete) { _, _ ->
                store.save(routeId, loadMarks().filterNot { it.position == mark.position })
                show()
            }
            .show()
    }

    private fun address(meters: Int): String {
        val mileage = KlubMileage.at(meters)
        return context.getString(R.string.mileage_address, mileage.kilometer, mileage.meter)
    }

    private fun numberField(label: Int, maxDigits: Int) = EditText(context).apply {
        hint = context.getString(label)
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(maxDigits))
    }
}
