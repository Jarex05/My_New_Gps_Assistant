package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.widget.EditText
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass

internal fun parseLimitationSpeed(input: String): Int? =
    input.toIntOrNull()?.takeIf { it in MyDbNameClass.ANNOUNCED_LIMITATION_SPEEDS }

internal fun EditText.readLimitationSpeed(): Int? {
    parseLimitationSpeed(text.toString())?.let { return it }

    requestFocus()
    val allowed = MyDbNameClass.ANNOUNCED_LIMITATION_SPEEDS.sorted().joinToString(", ")
    error = context.getString(R.string.unsupported_limitation_speed, allowed)
    return null
}
