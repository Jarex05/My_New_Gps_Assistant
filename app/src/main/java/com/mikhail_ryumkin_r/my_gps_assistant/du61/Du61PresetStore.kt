package com.mikhail_ryumkin_r.my_gps_assistant.du61

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException

internal data class Du61Preset(
    val kmFrom: String = "",
    val kmTo: String = "",
    val speedFrom: String = "",
    val speedTo: String = ""
)

// # Кодекс: сохраняем в настройках даже незаполненные поля и делим пресеты по направлению.
internal class Du61PresetStore(context: Context) {
    private val preferences = context.getSharedPreferences("du61_presets", Context.MODE_PRIVATE)

    fun load(direction: Du61Direction): List<Du61Preset> {
        val saved = preferences.getString(direction.name, null) ?: return listOf(Du61Preset())
        val array = try {
            JSONArray(saved)
        } catch (_: JSONException) {
            return listOf(Du61Preset())
        }
        return List(array.length()) { index ->
            val fields = array.optJSONArray(index)
            Du61Preset(
                fields?.optString(0).orEmpty(), fields?.optString(1).orEmpty(),
                fields?.optString(2).orEmpty(), fields?.optString(3).orEmpty()
            )
        }
    }

    fun save(direction: Du61Direction, presets: List<Du61Preset>) {
        val saved = JSONArray()
        for (preset in presets) {
            saved.put(JSONArray().put(preset.kmFrom).put(preset.kmTo)
                .put(preset.speedFrom).put(preset.speedTo))
        }
        preferences.edit { putString(direction.name, saved.toString()) }
    }
}
