package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass

internal const val SPEED_APPROACH_SLOT = 23

internal fun isInSpeedApproachWindow(ahead: Double): Boolean = ahead > 0 && ahead <= 500

internal fun isSpeedApproachRelevant(ahead: Double, speedKmh: Double, posted: Int): Boolean =
    isInSpeedApproachWindow(ahead) && speedKmh >= posted

internal data class MeasuredPointWarning(
    val id: Int,
    val slot: Int,
    val target: Double,
    val lead: Int,
    val expiresBefore: Int,
    val source: RouteWarningPoint? = null,
) {
    // Сохраняем адрес записи, а не вычисленное расстояние, которое меняется с поправками.
    val playbackKey: String? get() = source?.let {
        "$slot:$id:${it.address.kilometer}:${it.address.picket}:${it.binding?.section}:${it.kind}"
    }

}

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
    val speedWarning: MeasuredSpeedWarning? = null,
) {
    val limitationId: Int? get() = (speedWarning ?: clearedLimit)?.id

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
    private var currentLimits = emptySet<MeasuredSpeedWarning>()
    private var previousPosition: Double? = null
    private var mileageChanged = false

    fun update(
        position: Double,
        speedKmh: Double,
        trainClearance: Double,
        points: List<MeasuredPointWarning>,
        limits: List<MeasuredSpeedWarning>,
        played: Set<String> = emptySet(),
    ): MeasuredWarningFrame {
        if (mileageChanged) {
            val spokenPoints = startedPoints.mapTo(hashSetOf()) { it.id to it.slot }
            startedPoints.clear()
            points.filterTo(startedPoints) { (it.id to it.slot) in spokenPoints }
            retainReprojected(speeding, limits)
            retainReprojected(speedApproach, limits)
            retainReprojected(cleared, limits)
            mileageChanged = false
        }
        val savedPoints = points.toSet()
        queuedPoints.retainAll(savedPoints)
        startedPoints.retainAll(savedPoints)
        val savedLimits = limits.toSet()
        currentLimits = savedLimits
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
                warning.playbackKey !in played &&
                warning !in startedPoints && queuedPoints.add(warning)
            ) {
                // The distance window applies when entering the queue.
                clips.add(MeasuredClip(warning.slot, Double.POSITIVE_INFINITY, warning))
            }
        }

        for (warning in limits.sortedBy { it.start }) {
            val posted = warning.limit.speed
            val ahead = warning.start - position
            val clearAt = warning.end + trainClearance
            if (ahead <= 2000 && position < clearAt) active.add(warning)
            if (ahead > 0 && ahead <= 2000 && advanced.add(warning)) advances.add(warning)
            if (isSpeedApproachRelevant(ahead, speedKmh, posted) && speedApproach.add(warning)) {
                clips.add(MeasuredClip(SPEED_APPROACH_SLOT, warning.start, speedWarning = warning))
            }
            if (ahead <= 0 && position <= maxOf(warning.end, clearAt - 200)) {
                if (speedKmh <= posted - 3) speeding.remove(warning)
                if (speedKmh >= posted - 1 && speeding.add(warning)) {
                    speedSlots[posted]?.let { clips.add(MeasuredClip(it, clearAt, speedWarning = warning)) }
                }
            }
            if (position >= clearAt && position <= clearAt + 85 &&
                previousPosition?.let { it < clearAt } == true && cleared.add(warning)
            ) {
                // The window detects the crossing. Once queued, playback can wait for preceding clips.
                clips.add(MeasuredClip(33, Double.POSITIVE_INFINITY, clearedLimit = warning))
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
        currentLimits = emptySet()
        previousPosition = null
        mileageChanged = false
    }

    fun reprojectMileage() {
        advanced.clear()
        queuedPoints.clear()
        previousPosition = null
        mileageChanged = true
    }

    fun rebindQueuedClip(
        clip: MeasuredClip,
        points: List<MeasuredPointWarning>,
        limits: List<MeasuredSpeedWarning>,
        clearance: Double,
    ): MeasuredClip? {
        fun updated(old: MeasuredSpeedWarning) = limits.firstOrNull {
            it.id == old.id && it.limit.sameSavedWarning(old.limit) && it.temporary == old.temporary
        }
        clip.point?.let { old ->
            val point = points.firstOrNull { it.playbackKey == old.playbackKey && it.id == old.id && it.slot == old.slot }
                ?: return null
            queuedPoints.add(point)
            return clip.copy(point = point)
        }
        clip.speedWarning?.let { old ->
            val limit = updated(old) ?: return null
            val approach = clip.slot == SPEED_APPROACH_SLOT
            (if (approach) speedApproach else speeding).add(limit)
            return clip.copy(expiresAt = if (approach) limit.start else limit.end + clearance, speedWarning = limit)
        }
        clip.clearedLimit?.let { old ->
            val limit = updated(old) ?: return null
            cleared.add(limit)
            return clip.copy(clearedLimit = limit)
        }
        return null
    }

    fun preserveWaitingPoint(point: MeasuredPointWarning) {
        queuedPoints.add(point)
    }

    fun setCurrentLimits(limits: List<MeasuredSpeedWarning>) {
        currentLimits = limits.toSet()
    }

    fun stationaryFrame(
        position: Double,
        clearance: Double,
        points: List<MeasuredPointWarning>,
        limits: List<MeasuredSpeedWarning>,
    ): MeasuredWarningFrame {
        setCurrentLimits(limits)
        queuedPoints.retainAll(points.toSet())
        val ordered = limits.sortedBy { it.start }
        return MeasuredWarningFrame(
            clips = emptyList(),
            advances = ordered.filter { it.start - position > 0 && it.start - position <= 2000 },
            active = ordered.filter { it.start - position <= 2000 && position < it.end + clearance },
        )
    }

    fun recoverWaitingTail(warning: MeasuredSpeedWarning, position: Double, clearance: Double): MeasuredClip? {
        if (position < warning.end + clearance) {
            cleared.remove(warning)
            return null
        }
        cleared.add(warning)
        return MeasuredClip(33, Double.POSITIVE_INFINITY, clearedLimit = warning)
    }

    private fun retainReprojected(
        previous: MutableSet<MeasuredSpeedWarning>,
        limits: List<MeasuredSpeedWarning>,
    ) {
        val saved = previous.associateBy { it.id }
        previous.clear()
        limits.filterTo(previous) { next -> saved[next.id]?.limit?.sameSavedWarning(next.limit) == true }
    }

    fun resetAdvance() = advanced.clear()

    fun dropQueuedPoints() = queuedPoints.clear()

    fun cancelWaitingSpeedApproaches(clips: Iterable<MeasuredClip>) {
        for (clip in clips) {
            if (clip.slot == SPEED_APPROACH_SLOT) onClipAttempt(clip, started = false)
        }
    }

    fun hasCurrentLimit(clip: MeasuredClip): Boolean =
        (clip.speedWarning ?: clip.clearedLimit)?.let { it in currentLimits } ?: true

    fun isClipCurrent(clip: MeasuredClip, position: Double?): Boolean =
        clip.isCurrent(position) && hasCurrentLimit(clip) && (clip.point == null || clip.point in queuedPoints)

    fun onClipAttempt(clip: MeasuredClip, started: Boolean) {
        if (!started) {
            clip.speedWarning?.let { warning ->
                if (clip.slot == SPEED_APPROACH_SLOT) speedApproach.remove(warning) else speeding.remove(warning)
            }
        }
        val point = clip.point ?: return
        if (queuedPoints.remove(point) && started) startedPoints.add(point)
    }
}
