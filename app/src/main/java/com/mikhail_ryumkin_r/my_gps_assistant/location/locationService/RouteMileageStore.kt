package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class RouteMileageStore(context: Context) {
    private val preferences = context.getSharedPreferences("route_mileage", Context.MODE_PRIVATE)

    fun addListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        preferences.registerOnSharedPreferenceChangeListener(listener)

    fun removeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        preferences.unregisterOnSharedPreferenceChangeListener(listener)

    fun load(routeId: Int): List<MileageMark> {
        val stored = preferences.getString(routeId.toString(), null) ?: return emptyList()
        return try {
            val entries = JSONArray(stored)
            List(entries.length()) { index ->
                val entry = entries.getJSONArray(index)
                val reference = if (entry.isNull(1)) null else entry.getInt(1)
                val section = if (entry.isNull(3)) null else entry.getInt(3)
                MileageMark(entry.getInt(0), reference, entry.optBoolean(2, reference != null), section)
            }.takeIf { RouteMileageCorrections.isValid(it) }.orEmpty()
                .sortedWith(compareBy(MileageMark::routeMeters, MileageMark::section))
        } catch (_: JSONException) {
            emptyList()
        }
    }

    fun save(routeId: Int, marks: List<MileageMark>): Boolean {
        if (!RouteMileageCorrections.isValid(marks)) return false
        preferences.edit {
            if (marks.isEmpty()) {
                remove(routeId.toString())
            } else {
                val entries = JSONArray()
                marks.forEach { mark ->
                    entries.put(
                        JSONArray()
                            .put(mark.routeMeters)
                            .put(mark.referenceMeters ?: JSONObject.NULL)
                            .put(mark.referenceNeedsReview)
                            .put(mark.section ?: JSONObject.NULL)
                    )
                }
                putString(routeId.toString(), entries.toString())
            }
        }
        return true
    }
}
