package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.widget.EditText
import androidx.annotation.StringRes
import androidx.core.widget.doAfterTextChanged
import com.mikhail_ryumkin_r.my_gps_assistant.R

private fun CharSequence.isValidCorrectionInput(): Boolean =
    length <= 3 && all { it in '0'..'9' }

internal fun EditText.watchRedacktorCorrection() {
    fun showCorrectionError(value: CharSequence) {
        error = if (value.isValidCorrectionInput()) null else context.getString(R.string.redacktor_correction_digits)
    }

    showCorrectionError(text)
    doAfterTextChanged { showCorrectionError(it ?: "") }
}

@StringRes
internal fun redacktorValidationError(startKm: Int, startPk: Int, minus: String, plus: String): Int? =
    when {
        startKm == 0 || startPk == 0 -> R.string.redacktor_coordinates_required
        minus.isEmpty() && plus.isEmpty() -> R.string.redacktor_correction_required
        minus.isNotEmpty() && plus.isNotEmpty() -> R.string.redacktor_single_correction
        startPk !in 1..10 -> R.string.redacktor_picket_range
        !minus.isValidCorrectionInput() || !plus.isValidCorrectionInput() -> R.string.redacktor_correction_digits
        else -> null
    }
