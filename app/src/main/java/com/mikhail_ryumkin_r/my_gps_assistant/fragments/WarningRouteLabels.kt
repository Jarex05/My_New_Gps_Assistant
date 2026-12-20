package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.content.Context
import android.graphics.Color
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.graphics.ColorUtils
import androidx.core.view.allViews
import com.mikhail_ryumkin_r.my_gps_assistant.MainApp
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningProfile

internal fun CardView.applyWarningCardTextColor() {
    val background = cardBackgroundColor.defaultColor or 0xff000000.toInt()
    val color = if (ColorUtils.calculateLuminance(background) > 0.179) Color.BLACK else Color.WHITE
    allViews.filterIsInstance<TextView>().forEach { it.setTextColor(color) }
}

internal suspend fun Context.loadWarningRouteLabels(
    bindings: List<WarningRouteBinding?>,
): Map<WarningRouteBinding?, String> {
    val dao = (applicationContext as MainApp).database.getDao()
    val routeIds = bindings.mapNotNull { it?.routeId }.distinct()
    val routeTitles = routeIds.associateWith { dao.getTrackTitle(it) }
    val removedTitles = routeIds.filter { routeTitles[it] == null }.associateWith { dao.removedRouteTitle(it) }
    return bindings.distinct().associateWith { binding ->
        val routeId = binding?.routeId
        warningRouteLabel(binding, routeTitles[routeId], removedTitles[routeId])
    }
}

internal fun Context.warningRouteLabel(binding: WarningRouteBinding?, title: String?, removedTitle: String? = null): String {
    if (binding == null) return getString(R.string.warning_list_no_route)
    val route = title?.takeIf { it.isNotBlank() }
        ?: removedTitle?.let { getString(R.string.warning_list_waiting_route, it) }
        ?: getString(R.string.warning_list_missing_route, binding.routeId)
    val section = warningSectionLabel(binding, RouteWarningProfile.forTitle(title ?: removedTitle)) ?: return route
    return "$route\n$section"
}

internal fun Context.warningSectionLabel(binding: WarningRouteBinding, profile: RouteWarningProfile?): String? {
    val start = binding.section ?: binding.finishSection ?: return null
    fun sectionName(index: Int) = profile?.sectionName(index) ?: getString(R.string.warning_list_section_number, index + 1)
    val finish = binding.finishSection
    return if (finish == null || finish == start) sectionName(start)
    else getString(R.string.warning_section_range, sectionName(start), sectionName(finish))
}
