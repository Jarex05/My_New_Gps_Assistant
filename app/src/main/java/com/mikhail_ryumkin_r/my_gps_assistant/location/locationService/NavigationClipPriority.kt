package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal enum class NavigationClipPriority(val precedesAdvanceWarning: Boolean) {
    CUSTOM_FIELD(true),
    BRAKE_NEAR(true),
    PANTOGRAPH_NEAR(true),
    SPEED_LIMIT_IN_EFFECT(true),
    SPEED_LIMIT_APPROACH(true),
    BRAKE_PREPARATION(false),
    PANTOGRAPH_PREPARATION(false),
    TRAIN_CLEARED(false);

    companion object {
        val beforeAdvance = entries.filter { it.precedesAdvanceWarning }
        val afterAdvance = entries.filterNot { it.precedesAdvanceWarning }

        fun forSlot(slot: Int): NavigationClipPriority = when (slot) {
            in 1..8 -> CUSTOM_FIELD
            9, 10 -> BRAKE_NEAR
            11 -> PANTOGRAPH_NEAR
            in 14..22 -> SPEED_LIMIT_IN_EFFECT
            23 -> SPEED_LIMIT_APPROACH
            12 -> BRAKE_PREPARATION
            13 -> PANTOGRAPH_PREPARATION
            33 -> TRAIN_CLEARED
            else -> error("Неизвестный слот навигационного звука: $slot")
        }
    }
}

internal fun navigationClipPlaybackIntervalMillis(durationMillis: Long): Long = durationMillis.coerceAtLeast(8_000L)
