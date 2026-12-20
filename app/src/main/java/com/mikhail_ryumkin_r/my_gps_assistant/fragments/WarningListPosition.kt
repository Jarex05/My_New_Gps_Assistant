package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import androidx.annotation.IdRes
import androidx.core.os.bundleOf
import androidx.core.view.doOnNextLayout
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.OrientationHelper
import androidx.recyclerview.widget.RecyclerView

private const val SAVED_WARNING_ROW = "saved_warning_row"

internal fun Fragment.showSavedWarning(@IdRes destination: Int, rowId: Long) {
    findNavController().navigate(destination, bundleOf(SAVED_WARNING_ROW to rowId))
}

internal fun Fragment.revealSavedWarning(list: RecyclerView, positionOf: (Long) -> Int) {
    val rowId = arguments?.getLong(SAVED_WARNING_ROW) ?: return
    if (rowId <= 0) return
    val position = positionOf(rowId)
    if (position == RecyclerView.NO_POSITION) {
        arguments?.remove(SAVED_WARNING_ROW)
        return
    }
    val layout = list.layoutManager as? LinearLayoutManager ?: return
    layout.scrollToPositionWithOffset(position, 0)
    list.doOnNextLayout {
        list.post {
            if (view == null || !list.isAttachedToWindow || arguments?.getLong(SAVED_WARNING_ROW) != rowId) return@post
            val item = layout.findViewByPosition(positionOf(rowId)) ?: return@post
            val bounds = OrientationHelper.createVerticalHelper(layout)
            val center = (bounds.getDecoratedStart(item) + bounds.getDecoratedEnd(item)) / 2
            val viewportCenter = (bounds.startAfterPadding + bounds.endAfterPadding) / 2
            arguments?.remove(SAVED_WARNING_ROW)
            list.scrollBy(0, center - viewportCenter)
        }
    }
}
