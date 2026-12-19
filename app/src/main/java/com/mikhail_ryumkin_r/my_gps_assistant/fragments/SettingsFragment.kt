package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.annotation.ArrayRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.databinding.FragmentResponsiveSettingsBinding
import com.mikhail_ryumkin_r.my_gps_assistant.utils.openFragment

class SettingsFragment : Fragment(R.layout.fragment_responsive_settings) {

    private val preferences by lazy { PreferenceManager.getDefaultSharedPreferences(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val screen = FragmentResponsiveSettingsBinding.bind(view)
        val modes = listOf(AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES,
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        val labels = resources.getStringArray(R.array.display_modes)
        fun selected() = modes.indexOf(preferences.getInt(MainApp.DISPLAY_MODE, modes.first())).coerceAtLeast(0)
        screen.displayMode.text = getString(R.string.display_mode_button, labels[selected()])
        screen.displayMode.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.display_mode)
                .setSingleChoiceItems(labels, selected()) { dialog, index ->
                    preferences.edit { putInt(MainApp.DISPLAY_MODE, modes[index]) }
                    screen.displayMode.text = getString(R.string.display_mode_button, labels[index])
                    dialog.dismiss()
                    AppCompatDelegate.setDefaultNightMode(modes[index])
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        // # Кодекс: сохраняем прежние ключи и значения настроек на новом экране.
        screen.detailedSwitch.isChecked = preferences.getBoolean("detailed_advance_warning", true)
        screen.detailedSwitch.setOnCheckedChangeListener { _, checked ->
            preferences.edit { putBoolean("detailed_advance_warning", checked) }
        }
        screen.detailedRow.setOnClickListener { screen.detailedSwitch.performClick() }
        screen.importDu61.setOnClickListener { openFragment(Du61ImportFragment()) }

        bindColor(screen.permanentColor, "color_limitation_key",
            R.array.backgroundLimitations, R.array.backgroundLimitations_value)
        bindColor(screen.temporaryColor, "color_limitation_time_key",
            R.array.backgroundLimitationsTime, R.array.backgroundLimitations_valueTime)
        bindColor(screen.brakeColor, "color_brake_key",
            R.array.backgroundBrake, R.array.backgroundBrake_value)
        bindColor(screen.brakeRefreshColor, "color_brake_refresh_key",
            R.array.backgroundBrakeRefresh, R.array.backgroundBrakeRefresh_value)
    }

    private fun bindColor(button: Button, key: String, @ArrayRes namesRes: Int, @ArrayRes valuesRes: Int) {
        val dot = AppCompatResources.getDrawable(requireContext(), R.drawable.ic_circle)?.mutate()
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null)
        val values = resources.getStringArray(valuesRes)

        fun updateColor() {
            val value = preferences.getString(key, DEFAULT_COLOR)
            val color = runCatching { Color.parseColor(value) }.getOrElse { Color.parseColor(DEFAULT_COLOR) }
            button.setCompoundDrawableTintList(ColorStateList.valueOf(color))
        }

        updateColor()
        button.setOnClickListener {
            val selected = values.indexOf(preferences.getString(key, DEFAULT_COLOR))
            AlertDialog.Builder(requireContext())
                .setTitle(button.text)
                .setSingleChoiceItems(namesRes, selected) { dialog, index ->
                    preferences.edit { putString(key, values[index]) }
                    updateColor()
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private companion object {
        const val DEFAULT_COLOR = "#FF009EDA"
    }
}
