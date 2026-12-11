package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal class SpeedWarningState {
    private data class Restriction(val id: Int, val start: Int, val end: Int, val speed: Int, val odd: Boolean)

    private val scheduled = mutableSetOf<Restriction>()

    fun beginUpdate(odd: Boolean, savedIds: Set<Int>) {
        scheduled.removeAll { it.odd != odd || it.id !in savedIds }
    }

    fun trySchedule(
        id: Int,
        start: Int,
        end: Int,
        speed: Int,
        odd: Boolean,
        position: Float,
        currentSpeedKmh: Double,
        clearance: Float,
        canSchedule: Boolean,
    ): Boolean {
        val restriction = Restriction(id, start, end, speed, odd)
        scheduled.removeAll { it.id == id && it.odd == odd && it != restriction }

        val inside = if (odd) position <= start && position >= end - clearance + 200
            else position >= start && position <= end + clearance - 200
        if (!inside || currentSpeedKmh <= speed - 3) {
            scheduled.remove(restriction)
            return false
        }
        // # Кодекс: если слот занят, сигнал можно назначить на следующей точке.
        return canSchedule && currentSpeedKmh >= speed - 1 && scheduled.add(restriction)
    }

    fun clear() = scheduled.clear()
}
