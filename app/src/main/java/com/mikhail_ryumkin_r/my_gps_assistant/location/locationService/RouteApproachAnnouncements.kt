package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal class RouteApproachAnnouncements {
    private var position: Float? = null
    private var previousPosition: Float? = null
    private var oddDirection = false
    private val queued = mutableSetOf<Notice>()

    private data class Notice(val trigger: Int, val expiresAt: Int, val slot: Int)

    fun updatePosition(position: Float, odd: Boolean) {
        if (!position.isFinite() || position < 1f) return
        if (odd != oddDirection) reset()
        oddDirection = odd
        previousPosition = this.position
        this.position = position
        queued.removeAll { metersFrom(it.expiresAt, position) >= 0f }
    }

    fun collectBrake(approach: Int, target: Int, type: String): Int? {
        val slot = when (type) {
            "Проба тормозов" -> 9
            "Оживление тормозов" -> 10
            else -> return null
        }
        return slot.takeIf { collect(approach, target, slot) }
    }

    // # Кодекс: догоняем пройденную отметку только пока открыто её окно.
    fun collect(trigger: Int, expiresAt: Int, slot: Int): Boolean {
        val current = position ?: return false
        if (trigger < 1 || metersFrom(expiresAt, current) >= 0f) return false
        val metersAfterTrigger = metersFrom(trigger, current)
        if (metersAfterTrigger < 0f) return false
        val crossed = previousPosition?.let { metersFrom(trigger, it) < 0f } == true
        if (!crossed && metersAfterTrigger > 98f) return false
        return queued.add(Notice(trigger, expiresAt, slot))
    }

    fun reset() {
        position = null
        previousPosition = null
        queued.clear()
    }

    private fun metersFrom(mark: Int, at: Float): Float =
        if (oddDirection) mark - at else at - mark
}

internal fun hasPassedPicket(position: Float, picketEdge: Int, oddDirection: Boolean): Boolean =
    if (oddDirection) position <= picketEdge - 99 else position >= picketEdge + 99
