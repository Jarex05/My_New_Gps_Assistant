package com.mikhail_ryumkin_r.my_gps_assistant.utils

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal data class RoutePosition(val distance: Float, val train: TrainRouteDisplay, val pointIndex: Int = -1)

internal data class TrainRouteDisplay(val points: List<TrackFilePoint>, val forwardBearing: Float?)

// # Кодекс: строим отрезок от головы назад по точкам пути, включая все вершины на изгибах.
internal fun trainRouteDisplay(
    pointCount: Int,
    pointAt: (Int) -> TrackFilePoint,
    nearestIndex: Int,
    latitude: Double,
    longitude: Double,
    oddDirection: Boolean,
    lengthMeters: Float,
    reverseInFile: Boolean? = null,
): TrainRouteDisplay {
    if (pointCount < 2) return TrainRouteDisplay(emptyList(), null)
    // После обнуления километража сравнение концов маршрута может развернуть состав.
    val reverse = reverseInFile ?: (oddDirection == (pointAt(0).distance <= pointAt(pointCount - 1).distance))
    val stepBehind = if (reverse) 1 else -1
    val longitudeScale = cos(Math.toRadians(latitude))
    val candidates = (maxOf(nearestIndex - 1, 0)..minOf(nearestIndex, pointCount - 2)).map { index ->
        val first = pointAt(index)
        val last = pointAt(index + 1)
        val dx = longitudeDelta(first.longitude, last.longitude) * longitudeScale
        val dy = last.latitude - first.latitude
        val x = longitudeDelta(first.longitude, longitude) * longitudeScale
        val y = latitude - first.latitude
        val lengthSquared = dx * dx + dy * dy
        val fraction = if (lengthSquared > 0) ((x * dx + y * dy) / lengthSquared).coerceIn(0.0, 1.0) else 0.0
        val gapX = x - dx * fraction
        val gapY = y - dy * fraction
        Projection(index, interpolate(first, last, fraction), gapX * gapX + gapY * gapY)
    }
    val projection = candidates.minBy { it.gapSquared }
    val forward = -stepBehind
    // # Кодекс: на вершине берём следующий изгиб по ходу движения, у края — направление подхода.
    val ahead = projection.segment + if (forward > 0) 1 else 0
    val behind = projection.segment + if (stepBehind > 0) 1 else 0
    fun nearby(start: Int, step: Int): TrackFilePoint? {
        var index = start
        while (index in 0 until pointCount) {
            val point = pointAt(index)
            if (routeGeometryDistance(projection.point, point) > 0.01) return point
            index += step
        }
        return null
    }
    val forwardBearing = nearby(ahead, forward)?.let { bearing(projection.point, it) }
        ?: nearby(behind, stepBehind)?.let { bearing(it, projection.point) }
    if (!lengthMeters.isFinite() || lengthMeters <= 0f) return TrainRouteDisplay(emptyList(), forwardBearing)
    val points = mutableListOf(projection.point)
    var index = behind
    var remaining = lengthMeters.toDouble()
    var previous = projection.point
    while (index in 0 until pointCount && remaining > 0.0) {
        val next = pointAt(index)
        val length = routeGeometryDistance(previous, next)
        if (length > remaining) {
            points.add(interpolate(previous, next, remaining / length))
            break
        }
        if (length > 0.0) points.add(next)
        remaining -= length
        previous = next
        index += stepBehind
    }
    return TrainRouteDisplay(if (points.size >= 2) points else emptyList(), forwardBearing)
}

private data class Projection(val segment: Int, val point: TrackFilePoint, val gapSquared: Double)

private fun longitudeDelta(from: Double, to: Double) = Math.IEEEremainder(to - from, 360.0)

private fun bearing(from: TrackFilePoint, to: TrackFilePoint): Float {
    val startLat = Math.toRadians(from.latitude)
    val endLat = Math.toRadians(to.latitude)
    val lon = Math.toRadians(longitudeDelta(from.longitude, to.longitude))
    val east = sin(lon) * cos(endLat)
    val north = cos(startLat) * sin(endLat) - sin(startLat) * cos(endLat) * cos(lon)
    return ((Math.toDegrees(atan2(east, north)) + 360.0) % 360.0).toFloat()
}

private fun interpolate(from: TrackFilePoint, to: TrackFilePoint, fraction: Double) =
    TrackFilePoint(
        from.latitude + (to.latitude - from.latitude) * fraction,
        Math.IEEEremainder(from.longitude + longitudeDelta(from.longitude, to.longitude) * fraction, 360.0),
        from.distance + (to.distance - from.distance) * fraction,
    )

internal fun routeGeometryDistance(from: TrackFilePoint, to: TrackFilePoint): Double {
    val lat = Math.toRadians(to.latitude - from.latitude)
    val lon = Math.toRadians(longitudeDelta(from.longitude, to.longitude))
    val h = sin(lat / 2) * sin(lat / 2) + cos(Math.toRadians(from.latitude)) *
        cos(Math.toRadians(to.latitude)) * sin(lon / 2) * sin(lon / 2)
    return 2 * 6_371_008.8 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}
