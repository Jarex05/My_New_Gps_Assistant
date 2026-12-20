package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import kotlin.math.abs

// # Кодекс: отделяем оценку движения при записи от получения координат Android.
internal class RecordingGpsFilter<T>(private val distanceBetween: (T, T) -> Float) {
    data class Fix<T>(
        val point: T,
        val elapsedRealtimeNanos: Long,
        val accuracyMeters: Float,
        val speedMetersPerSecond: Float?,
        val speedAccuracyMetersPerSecond: Float? = null
    )

    data class Update(
        val distanceMeters: Float,
        val recordPoint: Boolean,
        val speedMetersPerSecond: Float,
        val gapMillis: Long? = null,
    )

    private var latestTimestamp = 0L
    private var previousFix: Fix<T>? = null
    private var lastRecordedPoint: T? = null
    private var distanceSincePoint = 0f
    private var positionAnchor: Fix<T>? = null
    private var positionCandidate: Fix<T>? = null
    private var pendingMovement: Float? = null
    private var confirmedMovement = false

    fun update(fix: Fix<T>): Update? {
        if (fix.elapsedRealtimeNanos <= latestTimestamp) return null
        latestTimestamp = fix.elapsedRealtimeNanos
        if (!fix.accuracyMeters.isFinite() || fix.accuracyMeters < 0f ||
            fix.accuracyMeters > MAX_ACCURACY_METERS
        ) return null

        val previous = previousFix
        val speed = reliableSpeed(fix)
        if (previous == null || secondsBetween(previous, fix) > MAX_GAP_SECONDS) {
            // # Кодекс: после потери сигнала начинаем новый отсчёт без прибавления скачка.
            previousFix = fix
            positionAnchor = fix
            positionCandidate = null
            pendingMovement = null
            confirmedMovement = false
            distanceSincePoint = 0f
            if (previous == null) lastRecordedPoint = fix.point
            return Update(0f, recordPoint = previous == null, speedMetersPerSecond = speed ?: 0f,
                gapMillis = previous?.let { unrecordedGapMillis(it, fix, speed) })
        }

        val seconds = secondsBetween(previous, fix)
        val previousSpeed = reliableSpeed(previous)
        val step = distanceBetween(previous.point, fix.point)
        if (!step.isFinite() || step < 0f || isJump(previous, fix, previousSpeed, speed, step, seconds)) {
            return null
        }

        previousFix = fix
        val anchor = positionAnchor
        val distance = if (speed != null) {
            positionAnchor = fix
            positionCandidate = null
            distanceFromSpeed(previousSpeed, speed, seconds)
        } else {
            pendingMovement = null
            confirmedMovement = false
            distanceFromPosition(fix)
        }

        // # Кодекс: сохраняем точку после накопления хода и заметного смещения координат.
        distanceSincePoint += distance
        val spacing = if (speed != null && speed in MOVEMENT_THRESHOLD..SLOW_SPEED_METERS_PER_SECOND) {
            1f
        } else {
            (fix.accuracyMeters / 2f).coerceIn(MIN_POINT_SPACING_METERS, 5f)
        }
        val recorded = lastRecordedPoint
        val recordPoint = distance > 0f && distanceSincePoint >= spacing &&
            (recorded == null || distanceBetween(recorded, fix.point) >= spacing)
        if (recordPoint) {
            lastRecordedPoint = fix.point
            distanceSincePoint = 0f
        }
        val recordedSpeed = speed ?: if (distance > 0f && anchor != null) {
            distance / secondsBetween(anchor, fix)
        } else {
            0f
        }
        return Update(distance, recordPoint, recordedSpeed)
    }

    private fun unrecordedGapMillis(previous: Fix<T>, current: Fix<T>, speed: Float?): Long? {
        val durationNanos = current.elapsedRealtimeNanos - previous.elapsedRealtimeNanos
        val estimatedMeters = when (val previousSpeed = reliableSpeed(previous)) {
            null -> speed?.let { it * (durationNanos / 1_000_000_000.0) }
            else -> ((previousSpeed + (speed ?: previousSpeed)) / 2.0) * (durationNanos / 1_000_000_000.0)
        } ?: distanceBetween(previous.point, current.point).toDouble()
        return (durationNanos / 1_000_000).takeIf { estimatedMeters.isFinite() && estimatedMeters >= 100.0 }
    }

    private fun reliableSpeed(fix: Fix<T>): Float? {
        val speed = fix.speedMetersPerSecond ?: return null
        if (!speed.isFinite() || speed !in 0f..MAX_SPEED_METERS_PER_SECOND) return null
        val accuracy = fix.speedAccuracyMetersPerSecond ?: return speed
        if (!accuracy.isFinite() || accuracy !in 0f..maxOf(0.5f, speed / 2f)) return null
        if (speed - accuracy >= 0.075f) return speed
        // # Кодекс: Неточная нулевая скорость ещё не подтверждает стоянку.
        // В этом случае движение проверяется по серии координат.
        return if (speed + accuracy < MOVEMENT_THRESHOLD) 0f else null
    }

    private fun isJump(
        previous: Fix<T>,
        current: Fix<T>,
        previousSpeed: Float?,
        speed: Float?,
        distance: Float,
        seconds: Float
    ): Boolean {
        if (previousSpeed != null && speed != null &&
            abs(speed - previousSpeed) > 1f + SPEED_CHANGE_ALLOWANCE * seconds
        ) return true

        val speedBound = maxOf(
            previousSpeed ?: speed ?: MAX_SPEED_METERS_PER_SECOND,
            speed ?: previousSpeed ?: MAX_SPEED_METERS_PER_SECOND
        )
        val traveledLimit = minOf(
            MAX_SPEED_METERS_PER_SECOND,
            speedBound + SPEED_CHANGE_ALLOWANCE * seconds
        ) * seconds
        val coordinateUncertainty = minOf(15f, previous.accuracyMeters + current.accuracyMeters)
        return distance > traveledLimit + coordinateUncertainty
    }

    // # Кодекс: измеренная скорость даёт метраж на малом ходу без суммирования дрожания координат.
    private fun distanceFromSpeed(previousSpeed: Float?, speed: Float, seconds: Float): Float {
        if (speed < MOVEMENT_THRESHOLD) {
            pendingMovement = null
            confirmedMovement = false
            return 0f
        }
        val step = ((previousSpeed ?: speed) + speed) * seconds / 2f
        if (confirmedMovement) return step
        val pending = pendingMovement
        if (pending == null) {
            pendingMovement = step
            return 0f
        }
        pendingMovement = null
        confirmedMovement = true
        return pending + step
    }

    // # Кодекс: без надёжной скорости учитываем только подтверждённое смещение за пределы погрешности.
    private fun distanceFromPosition(fix: Fix<T>): Float {
        val anchor = positionAnchor ?: fix
        positionAnchor = anchor
        val displacement = distanceBetween(anchor.point, fix.point)
        if (displacement <= MIN_POINT_SPACING_METERS) {
            positionCandidate = null
            return 0f
        }
        val candidate = positionCandidate
        if (candidate == null) {
            if (displacement >= maxOf(anchor.accuracyMeters, fix.accuracyMeters)) {
                positionCandidate = fix
            }
            return 0f
        }
        val precedingDisplacement = distanceBetween(anchor.point, candidate.point)
        val step = distanceBetween(candidate.point, fix.point)
        val bend = precedingDisplacement + step - displacement
        if (displacement < precedingDisplacement || bend > fix.accuracyMeters) {
            positionCandidate = fix
            return 0f
        }
        // # Кодекс: При медленном движении один замер может добавлять меньше метра.
        if (displacement < precedingDisplacement + 1f ||
            displacement <= maxOf(4f, anchor.accuracyMeters + fix.accuracyMeters)
        ) return 0f
        positionAnchor = fix
        positionCandidate = null
        return displacement
    }

    private fun secondsBetween(previous: Fix<T>, current: Fix<T>): Float =
        (current.elapsedRealtimeNanos - previous.elapsedRealtimeNanos) / 1_000_000_000f

    private companion object {
        const val MAX_ACCURACY_METERS = 30f
        const val MAX_GAP_SECONDS = 5f
        const val MAX_SPEED_METERS_PER_SECOND = 120f
        const val SPEED_CHANGE_ALLOWANCE = 4f
        const val MOVEMENT_THRESHOLD = 0.25f
        const val SLOW_SPEED_METERS_PER_SECOND = 6f / 3.6f
        const val MIN_POINT_SPACING_METERS = 2f
    }
}

internal fun skipsCompleteRecordingPicket(previousMeters: Double, currentMeters: Double): Boolean =
    abs(kotlin.math.floor(currentMeters / 100) - kotlin.math.floor(previousMeters / 100)) >= 2.0
