package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

/** Converts actual distance to recorded mileage over each correction interval. */
internal class RecordingMileageCorrection {
    data class Rule(val id: Int, val start: Int, val step: Int) {
        val end: Int get() = start + 20 * SEGMENT_METERS
        val actualMetersPerMapMeter: Double get() = (SEGMENT_METERS - step).toDouble() / SEGMENT_METERS

        fun completedSegments(position: Double): Int =
            ((position - start) / SEGMENT_METERS).toInt().coerceIn(0, 20)
    }

    data class Result(val meters: Double, val appliedSteps: Int)

    private val farthestPosition = mutableMapOf<Boolean, Double>()

    fun advance(meters: Double, traveledMeters: Double, odd: Boolean, rules: List<Rule>): Result {
        if (traveledMeters <= 0.0) return Result(meters, 0)
        val sign = if (odd) -1 else 1
        var position = meters * sign
        var remaining = traveledMeters
        var steps = 0

        // A manual adjustment backwards must not apply a correction a second time.
        val alreadyRecorded = farthestPosition.getOrDefault(odd, position)
        if (position < alreadyRecorded) {
            val travel = minOf(remaining, alreadyRecorded - position)
            position += travel
            remaining -= travel
        }
        // Finish the earliest interval first if two editor entries overlap.
        val ordered = rules.sortedWith(compareBy<Rule> { it.start }.thenBy { it.id })
        for (rule in ordered) {
            if (remaining <= 0.0) break
            if (position >= rule.end) continue
            if (position < rule.start) {
                val gap = rule.start - position
                if (remaining < gap) break
                position = rule.start.toDouble()
                remaining -= gap
            }
            val completed = rule.completedSegments(position)
            val actualToEnd = (rule.end - position) * rule.actualMetersPerMapMeter
            if (remaining >= actualToEnd) {
                position = rule.end.toDouble()
                remaining -= actualToEnd
            } else {
                position += remaining / rule.actualMetersPerMapMeter
                remaining = 0.0
            }
            steps += rule.completedSegments(position) - completed
        }
        position += remaining
        farthestPosition[odd] = maxOf(alreadyRecorded, position)
        return Result(position * sign, steps)
    }


    companion object {
        private const val SEGMENT_METERS = 50

        fun rule(id: Int, kilometer: Int, picket: Int, minus: String, plus: String, odd: Boolean): Rule? {
            if (kilometer !in 1..(if (odd) 9999 else 10000) || picket !in 1..10) return null
            val add = plus.toIntOrNull()?.takeIf { it in 0..999 } ?: 0
            val subtract = minus.toIntOrNull()?.takeIf { it in 0..999 } ?: 0
            val step = add / 20 - subtract / 20
            if (step == 0) return null
            val address = EvenRoutePicket(kilometer, picket)
            // The interval ends at the far edge of the selected picket, in travel order.
            val start = if (odd) -address.end - 901 else address.start - 901
            return Rule(id, start, step)
        }
    }
}
