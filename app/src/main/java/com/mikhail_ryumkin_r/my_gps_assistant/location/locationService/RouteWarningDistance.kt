package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFilePoint
import com.mikhail_ryumkin_r.my_gps_assistant.utils.routeGeometryDistance
import kotlin.math.abs

internal enum class RouteWarningProfile(private vararg val sectionNames: String) {
    PETERSBURG,
    KRASNOKAMENSK("Харанор — Урулюнгуй", "Урулюнгуй — Краснокаменск"),
    NERYUNGRI,
    BORZYA_KRASNOKAMENSK("Борзя — Харанор", "Харанор — Урулюнгуй", "Урулюнгуй — Краснокаменск"),
    BORZYA_PRIARGUNSK("Борзя — Харанор", "Харанор — Приаргунск");

    val mileageUsesSections: Boolean get() = sectionNames.isNotEmpty()

    fun sectionName(index: Int): String = sectionNames.getOrNull(index) ?: "Участок ${index + 1}"

    companion object {
        fun forTitle(title: String?): RouteWarningProfile? =
            when (title?.lowercase()?.filter(Char::isLetter)) {
                "москвасанктпетербург" -> PETERSBURG
                "хараноркраснокаменск" -> KRASNOKAMENSK
                "борзякраснокаменск" -> BORZYA_KRASNOKAMENSK
                "борзяприаргунск" -> BORZYA_PRIARGUNSK
                "сковородинонерюнги", "сковородинонерюнгри" -> NERYUNGRI
                else -> null
            }
    }
}

internal data class WarningAddress(val kilometer: Int, val picket: Int) {
    val isValid: Boolean get() = kilometer in 1..10000 && picket in 1..10
    val firstMeter: Int get() = (kilometer - 1) * 1000 + (picket - 1) * 100 + 1
}

internal data class WarningRangeSections(val start: Int, val finish: Int)

internal class RouteWarningDistance private constructor(
    private val mileage: IntArray,
    private val alongRoute: DoubleArray,
    private val sections: List<IntRange>,
) {
    fun atPoint(index: Int): Double = alongRoute[index]

    fun sectionAt(pointIndex: Int): Int? =
        sections.indexOfFirst { pointIndex in it }.takeIf { it >= 0 }

    fun mileageRanges(): List<IntRange> = sections.map { section ->
        val first = mileage[section.first]
        val last = mileage[section.last]
        minOf(first, last)..maxOf(first, last)
    }

    fun reverseFor(oddDirection: Boolean): Boolean {
        val first = sections.first()
        val initiallyIncreasing = mileage[first.first] <= mileage[first.last]
        return oddDirection == initiallyIncreasing
    }

    fun sectionsFor(address: WarningAddress): List<Int> =
        if (!address.isValid) emptyList() else sections.indices.filter {
            availableMeters(address, sections[it]) != null
        }

    fun resolve(
        address: WarningAddress,
        sectionIndex: Int?,
        reverse: Boolean,
        end: Boolean = false,
    ): Double? {
        val section = sections.getOrNull(sectionIndex ?: sectionsFor(address).singleOrNull() ?: return null)
            ?: return null
        if (!address.isValid) return null
        val meters = availableMeters(address, section) ?: return null
        val increasing = mileage[section.first] <= mileage[section.last]
        val upper = (reverse == increasing) != end
        val target = if (upper) meters.last else meters.first
        var low = section.first
        var high = section.last
        while (low <= high) {
            val middle = (low + high) ushr 1
            val meter = mileage[middle]
            if (meter == target) return alongRoute[middle]
            if ((meter < target) == increasing) low = middle + 1 else high = middle - 1
        }
        return null
    }

    fun resolveRange(
        start: WarningAddress,
        finish: WarningAddress,
        sectionIndex: Int?,
        reverse: Boolean,
        finishSection: Int? = null,
    ): Pair<Double, Double>? {
        val from = resolve(start, sectionIndex, reverse) ?: return null
        val endSection = finishSection ?: sectionIndex?.takeIf { it in sectionsFor(finish) }
        val to = resolve(finish, endSection, reverse, end = true) ?: return null
        return (from to to).takeIf { if (reverse) from >= to else from <= to }
    }

    fun rangeSections(start: WarningAddress, finish: WarningAddress, reverse: Boolean): List<WarningRangeSections> {
        val finishSections = sectionsFor(finish)
        return sectionsFor(start).flatMap { startSection ->
            // Equal addresses in the form specify one picket on the chosen section.
            val candidates = if (start == finish) listOf(startSection) else finishSections
            candidates.mapNotNull { finishSection ->
                resolveRange(start, finish, startSection, reverse, finishSection)?.let {
                    WarningRangeSections(startSection, finishSection)
                }
            }
        }
    }

    private fun availableMeters(address: WarningAddress, section: IntRange): IntRange? {
        val first = mileage[section.first]
        val last = mileage[section.last]
        val lower = maxOf(address.firstMeter, minOf(first, last))
        val upper = minOf(address.firstMeter + 98, maxOf(first, last))
        return (lower..upper).takeUnless { it.isEmpty() }
    }

    companion object {
        fun read(count: Int, nextPoint: () -> TrackFilePoint): RouteWarningDistance {
            val mileage = IntArray(count)
            val alongRoute = DoubleArray(count)
            val sections = mutableListOf<IntRange>()
            var start = 0
            var direction = 0
            var previous: TrackFilePoint? = null
            for (index in 0 until count) {
                val point = nextPoint()
                mileage[index] = point.distance.toInt()
                if (previous != null) {
                    val delta = mileage[index] - mileage[index - 1]
                    alongRoute[index] = alongRoute[index - 1] + routeGeometryDistance(previous, point)
                    if (abs(delta) != 1 || (direction != 0 && direction != delta)) {
                        sections.add(start until index)
                        start = index
                        direction = 0
                    } else {
                        direction = delta
                    }
                }
                previous = point
            }
            if (count > 0) sections.add(start until count)
            return RouteWarningDistance(mileage, alongRoute, sections)
        }
    }
}
