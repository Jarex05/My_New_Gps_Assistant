package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal fun isNavigationMoving(speedMetersPerSecond: Float): Boolean = speedMetersPerSecond > 0.4f

internal enum class NavigationGpsStatus {
    WAITING,
    AVAILABLE,
    SIGNAL_LOST,
    DISABLED,
    NO_PERMISSION
}

// # Кодекс: измеряем свежесть по монотонной метке Android, независимо от перевода часов.
internal class NavigationGpsWatchdog(startedAtNanos: Long) {
    private var waitingSince = startedAtNanos
    private var lastFix: Long? = null

    fun acceptFix(fixNanos: Long, now: Long): Boolean {
        if (!isFresh(fixNanos, now) || fixNanos < waitingSince ||
            lastFix?.let { fixNanos <= it } == true
        ) return false
        lastFix = fixNanos
        return true
    }

    fun status(now: Long, hasPermission: Boolean, gpsEnabled: Boolean): NavigationGpsStatus {
        if (!hasPermission || !gpsEnabled) {
            // # Кодекс: после включения геолокации ждём новую точку.
            waitingSince = now
            lastFix = null
            return if (!hasPermission) NavigationGpsStatus.NO_PERMISSION else NavigationGpsStatus.DISABLED
        }
        val fix = lastFix
        return when {
            now - (fix ?: waitingSince) >= TIMEOUT_NANOS -> NavigationGpsStatus.SIGNAL_LOST
            fix == null -> NavigationGpsStatus.WAITING
            else -> NavigationGpsStatus.AVAILABLE
        }
    }

    companion object {
        const val TIMEOUT_NANOS = 15_000_000_000L

        fun isFresh(fixNanos: Long, now: Long): Boolean =
            fixNanos > 0 && fixNanos <= now && now - fixNanos < TIMEOUT_NANOS
    }
}
