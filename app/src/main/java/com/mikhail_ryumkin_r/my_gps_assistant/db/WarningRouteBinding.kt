package com.mikhail_ryumkin_r.my_gps_assistant.db

import android.content.ContentValues
import android.database.Cursor
import android.os.Parcel

data class WarningRouteBinding(val routeId: Int, val section: Int?)

internal const val WARNING_ROUTE_ID = "warning_route_id"
internal const val WARNING_SECTION = "warning_section"

internal fun ContentValues.putWarningRoute(binding: WarningRouteBinding?) {
    if (binding == null) return
    put(WARNING_ROUTE_ID, binding.routeId)
    put(WARNING_SECTION, binding.section)
}

internal fun Cursor.readWarningRoute(): WarningRouteBinding? {
    val route = getInt(getColumnIndexOrThrow(WARNING_ROUTE_ID))
    val section = getColumnIndexOrThrow(WARNING_SECTION)
    return route.takeIf { it > 0 }?.let {
        WarningRouteBinding(it, getInt(section).takeUnless { isNull(section) })
    }
}

internal fun Parcel.writeWarningRoute(binding: WarningRouteBinding?) {
    writeInt(binding?.routeId ?: 0)
    writeInt(binding?.section ?: -1)
}

internal fun Parcel.readWarningRoute(): WarningRouteBinding? {
    val route = readInt()
    val section = readInt()
    return route.takeIf { it > 0 }?.let { WarningRouteBinding(it, section.takeIf { it >= 0 }) }
}
