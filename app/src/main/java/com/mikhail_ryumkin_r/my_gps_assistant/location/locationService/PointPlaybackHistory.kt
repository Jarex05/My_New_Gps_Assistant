package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

/** Только завершённые этапы, которые ещё могут повториться на текущем подходе. */
internal class PointPlaybackHistory(
    private val load: () -> State?,
    private val save: (State) -> Unit,
) {
    data class State(val route: Int, val odd: Boolean, val time: Long, val played: Set<String>)
    private var state = load()
    private var active = emptySet<String>()
    val played get() = state?.played.orEmpty()

    fun update(route: Int, odd: Boolean, now: Long, position: Double, points: List<MeasuredPointWarning>) {
        val prior = state
        val sameTrip = prior != null && prior.route == route && prior.odd == odd &&
            now - prior.time in 0L..RESUME_MILLIS
        active = points.mapNotNullTo(mutableSetOf()) { point ->
            val ahead = point.target - position
            // Небольшой запас на колебания GPS около границы пикета.
            if (ahead <= point.lead + 100 && ahead > point.expiresBefore - 100) point.playbackKey else null
        }
        val retained = if (sameTrip) played.intersect(active) else emptySet()
        if (!sameTrip || retained != played || now - prior!!.time >= 60_000L) {
            val changed = retained.isNotEmpty() || played.isNotEmpty()
            state = State(route, odd, now, retained)
            if (changed) save(checkNotNull(state))
        }
    }

    fun completed(route: Int, odd: Boolean, key: String, now: Long) {
        val current = state ?: return
        if (route != current.route || odd != current.odd || key !in active || key in current.played) return
        val next = current.copy(time = now, played = current.played + key)
        state = next
        save(next)
    }

    private companion object {
        const val RESUME_MILLIS = 30 * 60_000L
    }
}
