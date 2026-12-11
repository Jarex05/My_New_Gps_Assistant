package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal data class EvenRoutePicket(val kilometer: Int, val picket: Int) {
    val start: Int get() = limitationPicketEdge(kilometer, picket, upperEdge = false)
    val end: Int get() = limitationPicketEdge(kilometer, picket, upperEdge = true)

    companion object {
        // # Кодекс: сохраняем действующие границы от первого по девяносто девятый метр пикета.
        fun at(position: Float): EvenRoutePicket? {
            if (position !in 1f..9_999_999f) return null
            val meters = position.toInt()
            val address = EvenRoutePicket(meters / 1000 + 1, (meters % 1000) / 100 + 1)
            return address.takeIf { position >= it.start && position <= it.end }
        }
    }
}
