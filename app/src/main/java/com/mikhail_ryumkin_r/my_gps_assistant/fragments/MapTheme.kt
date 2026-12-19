package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.content.res.Configuration
import android.graphics.ColorMatrixColorFilter
import org.osmdroid.views.MapView

internal val MapView.isNightMap: Boolean
    get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

// Фильтр действует только на подложку. Маршрут, состав и курсор рисуются поверх.
internal fun MapView.applyMapTheme() {
    if (!isNightMap) return
    overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(floatArrayOf(
        -0.22f, -0.42f, -0.07f, 0f, 194f,
        -0.21f, -0.43f, -0.08f, 0f, 204f,
        -0.20f, -0.44f, -0.09f, 0f, 216f,
        0f, 0f, 0f, 1f, 0f,
    )))
}
