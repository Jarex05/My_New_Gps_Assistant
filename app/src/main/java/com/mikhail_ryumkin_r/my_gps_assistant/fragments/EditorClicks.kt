package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.view.View
import androidx.annotation.IdRes
import androidx.navigation.findNavController

// The previous view may still receive a second tap while the navigation
// transaction is queued. Ignore it before writing another row or navigating.
internal fun View.onEditorClick(@IdRes destination: Int, action: () -> Unit) {
    setOnClickListener {
        if (isAttachedToWindow && findNavController().currentDestination?.id == destination) action()
    }
}
