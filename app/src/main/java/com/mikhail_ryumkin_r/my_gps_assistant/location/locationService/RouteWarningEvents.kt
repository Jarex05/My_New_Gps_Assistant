package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class RouteWarningPoint(
    val id: Int,
    val address: WarningAddress,
    val binding: WarningRouteBinding?,
    val kind: String,
)

internal data class RouteWarningLimit(
    val id: Int,
    val start: WarningAddress,
    val finish: WarningAddress,
    val binding: WarningRouteBinding?,
    val speed: Int,
    val temporary: Boolean = false,
)

internal class RouteWarningEvents(
    private val distances: RouteWarningDistance?,
    private val routeId: Int,
    private val reverse: Boolean,
    private val oddDirection: Boolean = reverse,
    private val corrections: RouteMileageCorrections? = null,
    private val correctionsBySection: Boolean = false,
    private val nominalMileage: IntRange? = null,
) {
    val points = mutableListOf<MeasuredPointWarning>()
    val limits = mutableListOf<MeasuredSpeedWarning>()
    var unresolved = 0
        private set
    private var unresolvedTemporary = false
    val lastTemporaryEnd: Double?
        get() = if (unresolvedTemporary) null else limits.asSequence().filter { it.temporary }.maxOfOrNull { it.end }

    fun addLimit(item: RouteWarningLimit) {
        if (item.binding != null && item.binding.routeId != routeId) return
        val range = if (distances != null) {
            distances.resolveRange(
                item.start, item.finish, item.binding?.section, reverse, item.binding?.finishSection,
                corrections, correctionsBySection,
            )
        } else {
            val start = nominalTarget(item.start)
            val finish = nominalTarget(item.finish, end = true)
            if (start != null && finish != null && oriented(start) <= oriented(finish)) start to finish else null
        }
        if (range == null) {
            val before = unresolved
            checkUnresolved(item.start, item.binding, item.finish)
            if (item.temporary && unresolved > before) unresolvedTemporary = true
            return
        }
        val (start, end) = range
        val length = ((abs(end - start) + 1) / 100).roundToInt().coerceAtLeast(1) * 100
        val limit = AdvanceLimitation(
            item.speed, item.start.kilometer, item.start.picket, item.finish.kilometer, item.finish.picket,
            oddDirection, measuredStart = oriented(start), measuredLength = length,
        )
        limits.add(MeasuredSpeedWarning(item.id, limit, oriented(start), oriented(end), item.temporary))
    }

    fun addBrake(item: RouteWarningPoint) {
        val slot = when (item.kind) {
            "Проба тормозов" -> 9
            "Оживление тормозов" -> 10
            else -> return
        }
        val target = target(item) ?: return
        points.add(MeasuredPointWarning(item.id, 12, target, 4000, 500))
        points.add(MeasuredPointWarning(item.id, slot, target, 500, 0))
    }

    fun addPantograph(item: RouteWarningPoint, preparation: Boolean = true) {
        val target = target(item) ?: return
        if (preparation) points.add(MeasuredPointWarning(item.id, 13, target, 3000, 800))
        points.add(MeasuredPointWarning(item.id, 11, target, 800, 0))
    }

    fun addCustomField(item: RouteWarningPoint) {
        val slot = when (item.kind) {
            "Нейтральная вставка" -> 1
            "Посадка бригады" -> 2
            "Высадка бригады" -> 3
            "Включите саут" -> 4
            "Выключите саут" -> 5
            "Впереди блокпост" -> 6
            "Правильность пути" -> 7
            "Переезд" -> 8
            else -> return
        }
        val target = target(item) ?: return
        points.add(MeasuredPointWarning(item.id, slot, target, 0, -99))
    }

    private fun oriented(value: Double): Double = if (reverse) -value else value

    private fun target(item: RouteWarningPoint): Double? {
        if (item.binding != null && item.binding.routeId != routeId) return null
        val value = if (distances != null) {
            distances.resolve(item.address, item.binding?.section, reverse,
                corrections = corrections, correctionsBySection = correctionsBySection)
        } else nominalTarget(item.address)
        if (value == null) checkUnresolved(item.address, item.binding)
        return value?.let(::oriented)
    }

    private fun nominalTarget(address: WarningAddress, end: Boolean = false): Double? {
        val range = nominalMileage ?: return null
        if (!address.isValid) return null
        val first = corrections?.correctedMeters(range.first.toDouble()) ?: range.first.toDouble()
        val last = corrections?.correctedMeters(range.last.toDouble()) ?: range.last.toDouble()
        val lower = maxOf(address.firstMeter.toDouble(), first)
        val upper = minOf(address.firstMeter + 98.0, last)
        if (lower > upper) return null
        val target = if (reverse != end) upper else lower
        return corrections?.originalMeters(target)?.coerceIn(range.first.toDouble(), range.last.toDouble()) ?: target
    }

    private fun checkUnresolved(
        address: WarningAddress,
        binding: WarningRouteBinding?,
        finish: WarningAddress? = null,
    ) {
        if (binding != null || (distances?.sectionsFor(address)?.size ?: 0) > 1 ||
            (finish != null && (distances?.sectionsFor(finish)?.size ?: 0) > 1)
        ) unresolved++
    }
}
