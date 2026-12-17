package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass

internal data class MeasuredPointWarning(
    val id: Int,
    val slot: Int,
    val target: Double,
    val lead: Int,
    val expiresBefore: Int,
)

internal data class MeasuredSpeedWarning(
    val id: Int,
    val limit: AdvanceLimitation,
    val start: Double,
    val end: Double,
    val temporary: Boolean = false,
)

internal data class MeasuredClip(
    val slot: Int,
    val expiresAt: Double,
    val point: MeasuredPointWarning? = null,
    val clearedLimit: MeasuredSpeedWarning? = null,
) {
    fun isCurrent(position: Double?): Boolean = position != null && position < expiresAt
}

internal data class MeasuredWarningFrame(
    val clips: List<MeasuredClip>,
    val advances: List<MeasuredSpeedWarning>,
    val active: List<MeasuredSpeedWarning>,
)

/** Positions increase in the direction of travel, including across jumps in the displayed mileage. */
internal class MeasuredRouteWarnings {
    private val speedSlots = MyDbNameClass.ANNOUNCED_LIMITATION_SPEEDS.sorted()
        .mapIndexed { index, speed -> speed to index + 14 }.toMap()
    private val queuedPoints = mutableSetOf<MeasuredPointWarning>()
    private val startedPoints = mutableSetOf<MeasuredPointWarning>()
    private val advanced = mutableSetOf<MeasuredSpeedWarning>()
    private val speeding = mutableSetOf<MeasuredSpeedWarning>()
    private val speedApproach = mutableSetOf<MeasuredSpeedWarning>()
    private val cleared = mutableSetOf<MeasuredSpeedWarning>()
    private var previousPosition: Double? = null

    fun update(
        position: Double,
        speedKmh: Double,
        trainClearance: Double,
        points: List<MeasuredPointWarning>,
        limits: List<MeasuredSpeedWarning>,
    ): MeasuredWarningFrame {
        val savedPoints = points.toSet()
        queuedPoints.retainAll(savedPoints)
        startedPoints.retainAll(savedPoints)
        val savedLimits = limits.toSet()
        advanced.retainAll(savedLimits)
        speeding.retainAll(savedLimits)
        speedApproach.retainAll(savedLimits)
        cleared.retainAll(savedLimits)

        val clips = mutableListOf<MeasuredClip>()
        val advances = mutableListOf<MeasuredSpeedWarning>()
        val active = mutableListOf<MeasuredSpeedWarning>()
        for (warning in points.sortedBy { it.target - it.lead }) {
            val before = warning.target - position
            if (before <= warning.lead && before > warning.expiresBefore &&
                warning !in startedPoints && queuedPoints.add(warning)
            ) {
                clips.add(MeasuredClip(warning.slot, warning.target - warning.expiresBefore, warning))
            }
        }

        for (warning in limits.sortedBy { it.start }) {
            val posted = warning.limit.speed
            val ahead = warning.start - position
            val clearAt = warning.end + trainClearance
            if (ahead <= 2000 && position < clearAt) active.add(warning)
            if (ahead > 0 && ahead <= 2000 && advanced.add(warning)) advances.add(warning)
            if (ahead > 0 && ahead <= 500 && speedKmh >= posted && speedApproach.add(warning)) {
                clips.add(MeasuredClip(23, warning.start))
            }
            if (ahead <= 0 && position <= maxOf(warning.end, clearAt - 200)) {
                if (speedKmh <= posted - 3) speeding.remove(warning)
                if (speedKmh >= posted - 1 && speeding.add(warning)) {
                    speedSlots[posted]?.let { clips.add(MeasuredClip(it, clearAt)) }
                }
            }
            if (position >= clearAt && position <= clearAt + 85 &&
                previousPosition?.let { it < clearAt } == true && cleared.add(warning)
            ) {
                clips.add(MeasuredClip(33, clearAt + 85, clearedLimit = warning))
                speeding.remove(warning)
            }
        }
        previousPosition = position
        return MeasuredWarningFrame(clips, advances, active)
    }

    fun reset() {
        queuedPoints.clear()
        startedPoints.clear()
        advanced.clear()
        speeding.clear()
        speedApproach.clear()
        cleared.clear()
        previousPosition = null
    }

    fun resetAdvance() = advanced.clear()

    fun dropQueuedPoints() = queuedPoints.clear()

    fun isClipCurrent(clip: MeasuredClip, position: Double?): Boolean =
        clip.isCurrent(position) && (clip.point == null || clip.point in queuedPoints)

    fun onClipAttempt(clip: MeasuredClip, started: Boolean) {
        val point = clip.point ?: return
        if (queuedPoints.remove(point) && started) startedPoints.add(point)
    }
}
