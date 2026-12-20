package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFilePoint
import com.mikhail_ryumkin_r.my_gps_assistant.utils.routeGeometryDistance
import kotlin.math.abs

internal enum class RouteWarningProfile(private vararg val sectionNames: String) {
    PETERSBURG,
    KRASNOKAMENSK("Харанор — Урулюнгуй", "Урулюнгуй — Краснокаменск"),
    NERYUNGRI("Сковородино — Горелый", "Горелый — Нерюнгри"),
    BORZYA_KRASNOKAMENSK("Борзя — Харанор", "Харанор — Урулюнгуй", "Урулюнгуй — Краснокаменск"),
    BORZYA_PRIARGUNSK("Борзя — Харанор", "Харанор — Приаргунск");

    val mileageUsesSections: Boolean get() = sectionNames.isNotEmpty()

    fun sectionName(index: Int): String = sectionNames.getOrNull(index) ?: "Участок ${index + 1}"

    companion object {
        fun forTrack(track: TrackItemChet?): RouteWarningProfile? =
            forTitle(track?.takeIf { it.fromCatalog }?.title)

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
internal data class Du61RangeChoice(val sections: WarningRangeSections, val reverseAddresses: Boolean)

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

    fun isInMileageGap(address: WarningAddress): Boolean {
        if (!address.isValid) return false
        val ranges = mileageRanges()
        val before = ranges.any { it.last < address.firstMeter }
        val after = ranges.any { it.first > address.firstMeter + 98 }
        return before && after && sectionsFor(address).isEmpty()
    }

    fun resolve(
        address: WarningAddress,
        sectionIndex: Int?,
        reverse: Boolean,
        end: Boolean = false,
        corrections: RouteMileageCorrections? = null,
        correctionsBySection: Boolean = false,
    ): Double? {
        if (!address.isValid) return null
        val index = sectionIndex ?: run {
            val candidates = sectionsFor(address)
            candidates.singleOrNull() ?: if (candidates.isEmpty() && corrections?.isEnabled == true) {
                sections.indices.singleOrNull { candidate ->
                    correctedAddressRange(address, sections[candidate], corrections, candidate.takeIf { correctionsBySection }) != null
                }
            } else null
        } ?: return null
        val section = sections.getOrNull(index) ?: return null
        val correctionSection = index.takeIf { correctionsBySection }
        val meters = if (corrections?.isEnabled == true) {
            correctedAddressRange(address, section, corrections, correctionSection) ?: return null
        } else {
            val original = availableMeters(address, section) ?: return null
            original.first.toDouble()..original.last.toDouble()
        }
        val increasing = mileage[section.first] <= mileage[section.last]
        val upper = (reverse == increasing) != end
        val addressEdge = if (upper) meters.endInclusive else meters.start
        val target = corrections?.originalMeters(addressEdge, correctionSection)?.coerceIn(
            minOf(mileage[section.first], mileage[section.last]).toDouble(),
            maxOf(mileage[section.first], mileage[section.last]).toDouble(),
        ) ?: addressEdge
        var low = section.first
        var high = section.last
        while (low <= high) {
            val middle = (low + high) ushr 1
            val meter = mileage[middle].toDouble()
            if (meter == target) return alongRoute[middle]
            if ((meter < target) == increasing) low = middle + 1 else high = middle - 1
        }
        if (corrections?.isEnabled != true || high !in section || low !in section) return null
        val fraction = (target - mileage[high]) / (mileage[low] - mileage[high])
        return alongRoute[high] + fraction * (alongRoute[low] - alongRoute[high])
    }

    fun resolveRange(
        start: WarningAddress,
        finish: WarningAddress,
        sectionIndex: Int?,
        reverse: Boolean,
        finishSection: Int? = null,
        corrections: RouteMileageCorrections? = null,
        correctionsBySection: Boolean = false,
    ): Pair<Double, Double>? {
        val from = resolve(start, sectionIndex, reverse, corrections = corrections, correctionsBySection = correctionsBySection)
            ?: return null
        val endSection = finishSection ?: sectionIndex?.takeIf { it in sectionsFor(finish) }
        val to = resolve(finish, endSection, reverse, end = true, corrections, correctionsBySection) ?: return null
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

    fun duplicateRangeSections(start: WarningAddress, finish: WarningAddress, reverse: Boolean): List<Int> {
        val common = sectionsFor(start).intersect(sectionsFor(finish).toSet())
        if (common.size < 2) return emptyList()
        return common.filter { resolveRange(start, finish, it, reverse, it) != null }
            .takeIf { it.size > 1 }.orEmpty()
    }

    fun repeatedAddressRangeSections(
        start: WarningAddress,
        finish: WarningAddress,
        reverse: Boolean,
    ): List<WarningRangeSections>? {
        if (sectionsFor(start).size <= 1 && sectionsFor(finish).size <= 1) return null
        val sameSectionChoices = duplicateRangeSections(start, finish, reverse)
        if (sameSectionChoices.isNotEmpty()) {
            return sameSectionChoices.map { WarningRangeSections(it, it) }
        }
        return rangeSections(start, finish, reverse)
    }

    fun du61ResetRangeChoices(
        start: WarningAddress,
        finish: WarningAddress,
        reverse: Boolean,
    ): List<Du61RangeChoice> {
        val direct = rangeSections(start, finish, reverse)
        // Keep the existing meaning of a range within one kilometer when it fits one section.
        if (start.kilometer == finish.kilometer && direct.any { it.start == it.finish }) return emptyList()
        val reversed = rangeSections(finish, start, reverse).filter { it.start != it.finish }
        if (reversed.isEmpty() && direct.none { it.start != it.finish }) return emptyList()
        return direct.map { Du61RangeChoice(it, reverseAddresses = false) } +
            reversed.map { Du61RangeChoice(it, reverseAddresses = true) }
    }

    private fun availableMeters(address: WarningAddress, section: IntRange): IntRange? {
        val first = mileage[section.first]
        val last = mileage[section.last]
        val lower = maxOf(address.firstMeter, minOf(first, last))
        val upper = minOf(address.firstMeter + 98, maxOf(first, last))
        return (lower..upper).takeUnless { it.isEmpty() }
    }

    private fun correctedAddressRange(
        address: WarningAddress,
        section: IntRange,
        corrections: RouteMileageCorrections,
        correctionSection: Int?,
    ): ClosedFloatingPointRange<Double>? {
        val first = corrections.correctedMeters(mileage[section.first].toDouble(), correctionSection)
        val last = corrections.correctedMeters(mileage[section.last].toDouble(), correctionSection)
        val lower = maxOf(address.firstMeter.toDouble(), minOf(first, last))
        val upper = minOf(address.firstMeter + 98.0, maxOf(first, last))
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
