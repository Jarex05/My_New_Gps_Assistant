package com.mikhail_ryumkin_r.my_gps_assistant.du61

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningDistance
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import java.util.TreeMap

internal class Du61SectionOrder(
    private val distances: RouteWarningDistance,
    private val reverse: Boolean,
    selection: Du61Selection,
) {
    private val anchors = TreeMap<Int, Double>()

    init {
        for (match in selection.matches) {
            val point = match.limit.start
            uniquePosition(point)?.let { anchors[match.rowNumber] = it }
        }
        for (match in selection.pantographs) {
            uniquePosition(match.point)?.let { anchors.putIfAbsent(match.rowNumber, it) }
        }
        // Some PDFs group warnings by type or concatenate separate lists.
        if (anchors.values.zipWithNext().any { (first, next) -> first > next }) anchors.clear()
    }

    fun <T> suggest(rowNumber: Int, options: List<T>, address: (T) -> Du61Point, section: (T) -> Int?): T? {
        val before = anchors.lowerEntry(rowNumber)?.value
        val after = anchors.higherEntry(rowNumber)?.value
        if (before == null && after == null) return null
        return options.singleOrNull { choice ->
            val position = position(address(choice), section(choice)) ?: return@singleOrNull false
            (before == null || position >= before) && (after == null || position <= after)
        }
    }

    private fun uniquePosition(point: Du61Point): Double? {
        val section = distances.sectionsFor(WarningAddress(point.km, point.picket)).singleOrNull() ?: return null
        return position(point, section)
    }

    private fun position(point: Du61Point, section: Int?): Double? =
        distances.resolve(WarningAddress(point.km, point.picket), section, reverse)?.let {
            if (reverse) -it else it
        }
}
