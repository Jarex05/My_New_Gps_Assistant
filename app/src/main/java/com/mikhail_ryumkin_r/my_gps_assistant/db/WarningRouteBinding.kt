package com.mikhail_ryumkin_r.my_gps_assistant.db

import android.content.ContentValues
import android.database.Cursor
import android.os.Parcel

data class WarningRouteBinding(val routeId: Int, val section: Int?, val finishSection: Int? = null)

internal fun WarningRouteBinding?.overlapsPointScope(other: WarningRouteBinding?): Boolean =
    this == null || other == null || (routeId == other.routeId &&
        (section == null || other.section == null || section == other.section))

internal fun matchesPermanentLimitScope(
    permanent: WarningRouteBinding?,
    imported: WarningRouteBinding?,
    requiresSection: Boolean,
): Boolean {
    if (imported == null) return permanent == null
    if (permanent == null) return !requiresSection
    if (permanent.routeId != imported.routeId) return false
    if (permanent.section == null && permanent.finishSection == null) return !requiresSection
    return permanent.section == imported.section &&
        (permanent.finishSection ?: permanent.section) == (imported.finishSection ?: imported.section)
}

internal const val WARNING_ROUTE_ID = "warning_route_id"
internal const val WARNING_SECTION = "warning_section"
internal const val WARNING_FINISH_SECTION = "warning_finish_section"

internal fun ContentValues.putWarningRoute(binding: WarningRouteBinding?) {
    if (binding == null) return
    put(WARNING_ROUTE_ID, binding.routeId)
    put(WARNING_SECTION, binding.section)
    binding.finishSection?.let { put(WARNING_FINISH_SECTION, it) }
}

internal fun Cursor.readWarningRoute(): WarningRouteBinding? {
    val route = getInt(getColumnIndexOrThrow(WARNING_ROUTE_ID))
    val section = getColumnIndexOrThrow(WARNING_SECTION)
    val finish = getColumnIndex(WARNING_FINISH_SECTION)
    return route.takeIf { it > 0 }?.let {
        WarningRouteBinding(it, getInt(section).takeUnless { isNull(section) },
            if (finish >= 0 && !isNull(finish)) getInt(finish) else null)
    }
}

internal fun Parcel.writeWarningRoute(binding: WarningRouteBinding?) {
    writeInt(binding?.routeId ?: 0)
    writeInt(binding?.section ?: -1)
    writeInt(binding?.finishSection ?: -1)
}

internal fun Parcel.readWarningRoute(): WarningRouteBinding? {
    val route = readInt()
    val section = readInt()
    val finish = readInt()
    return route.takeIf { it > 0 }?.let {
        WarningRouteBinding(it, section.takeIf { it >= 0 }, finish.takeIf { it >= 0 })
    }
}
