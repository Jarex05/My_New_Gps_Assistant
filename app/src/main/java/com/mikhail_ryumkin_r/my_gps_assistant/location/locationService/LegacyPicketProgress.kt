package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

/** Keeps the legacy address lists moving even when a GPS update skips a picket. */
internal class LegacyPicketProgress {
    private var previous: Int? = null
    private var previousOdd: Boolean? = null

    fun reset() {
        previous = null
        previousOdd = null
    }

    private fun oriented(picket: Int, odd: Boolean): Int = if (odd) -picket else picket

    fun isPast(address: Int, picket: Int, odd: Boolean): Boolean =
        oriented(address, odd) < oriented(picket, odd)

    fun advance(picket: Int, odd: Boolean, queues: List<MutableList<Int>>): ClosedFloatingPointRange<Double>? {
        val current = oriented(picket, odd)
        val last = previous.takeIf { previousOdd == odd }?.let { oriented(it, odd) }
        queues.forEach { queue -> queue.removeAll { isPast(it, picket, odd) } }
        if (last == null || current > last) {
            previous = picket
            previousOdd = odd
        }
        // The current picket is handled by the regular scheduler, and the previous one
        // was already available to it. Only recover triggers in the skipped pickets.
        return if (last != null && current - last > 100) {
            (last + 100).toDouble()..(current - 1).toDouble()
        } else null
    }

    fun arm(picket: Int, odd: Boolean, queues: List<MutableList<Int>>,
            candidates: List<List<Int>>, skipped: Boolean) {
        if (queues.any { it.isNotEmpty() }) return
        val next = picket + if (odd) -100 else 100
        val address = if (skipped && candidates.any { picket in it }) picket else next
        val index = candidates.indexOfFirst { address in it }
        if (index >= 0) queues[index].add(address)
    }
}

/** The legacy map uses one trigger address per picket for all commands at that address. */
internal fun List<MeasuredPointWarning>.atLegacyTrigger(
    orientedPicket: Int, played: Set<String>,
): List<MeasuredPointWarning> = filter {
    it.target - it.lead == orientedPicket.toDouble() && it.playbackKey !in played
}
