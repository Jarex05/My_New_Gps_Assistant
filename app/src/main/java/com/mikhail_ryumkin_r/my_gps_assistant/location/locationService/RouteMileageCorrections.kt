package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import kotlin.math.abs

internal const val MAX_ROUTE_METERS = 9_999_999

internal data class KlubMileage(val kilometer: Int, val meter: Int) {
    val routeMeters: Int get() = kilometer * 1000 + meter

    companion object {
        val kilometers = 0..(MAX_ROUTE_METERS / 1000)
        val meters = 0..999

        fun at(routeMeters: Int): KlubMileage = KlubMileage(routeMeters / 1000, routeMeters % 1000)
    }
}

internal data class MileageMark(
    val routeMeters: Int,
    val referenceMeters: Int? = null,
    val referenceNeedsReview: Boolean = false,
) {
    val confirmed: Boolean get() = referenceMeters != null && !referenceNeedsReview
    // Older versions subtracted one kilometer from the number the user typed.
    val enteredReferenceMeters: Int?
        get() = referenceMeters?.let { if (referenceNeedsReview) it + 1000 else it }
}

internal class RouteMileageCorrections(marks: List<MileageMark> = emptyList()) {
    private val anchors = marks.filter { it.confirmed }.sortedBy { it.routeMeters }
    val isEnabled: Boolean get() = anchors.isNotEmpty()

    fun correctedMeters(routeMeters: Double): Double {
        if (anchors.isEmpty()) return routeMeters

        val index = anchors.binarySearchBy(routeMeters) { it.routeMeters.toDouble() }
        if (index >= 0) return anchors[index].referenceMeters!!.toDouble()

        val next = -index - 1
        if (next == 0) return taper(routeMeters, anchors.first(), -1)
        if (next == anchors.size) return taper(routeMeters, anchors.last(), 1)

        val start = anchors[next - 1]
        val end = anchors[next]
        val fraction = (routeMeters - start.routeMeters) / (end.routeMeters - start.routeMeters)
        return start.referenceMeters!! + fraction * (end.referenceMeters!! - start.referenceMeters)
    }

    private fun taper(routeMeters: Double, anchor: MileageMark, direction: Int): Double {
        val offset = anchor.referenceMeters!! - anchor.routeMeters
        // Keep the corrected mileage increasing even when the offset is larger than a kilometer.
        val taperLength = maxOf(1000, abs(offset) + 1)
        val fraction = (1 - direction * (routeMeters - anchor.routeMeters) / taperLength)
            .coerceIn(0.0, 1.0)
        return (routeMeters + offset * fraction).coerceIn(0.0, MAX_ROUTE_METERS.toDouble())
    }

    companion object {
        fun isValid(marks: List<MileageMark>): Boolean {
            if (marks.any { mark ->
                    mark.routeMeters !in 0..MAX_ROUTE_METERS ||
                        (mark.referenceNeedsReview && mark.referenceMeters == null) ||
                        (mark.referenceMeters != null && mark.referenceMeters !in 0..MAX_ROUTE_METERS)
                }) return false
            return marks.map { it.routeMeters }.distinct().size == marks.size &&
                marks.filter { it.confirmed }.sortedBy { it.routeMeters }
                    .zipWithNext().all { (first, second) ->
                        first.referenceMeters!! < second.referenceMeters!!
                    }
        }
    }
}
