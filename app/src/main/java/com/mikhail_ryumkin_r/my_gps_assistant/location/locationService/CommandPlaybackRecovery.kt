package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

internal data class PlaybackCommand(val key: String, val odd: Boolean)

internal class CommandPlaybackRecovery {
    private data class Playing(val command: PlaybackCommand, val endsAt: Long)

    private var playing: Playing? = null
    private val interrupted = linkedSetOf<PlaybackCommand>()

    fun started(command: PlaybackCommand, endsAt: Long) {
        playing = Playing(command, endsAt)
    }

    fun finished(): PlaybackCommand? = playing?.command.also { playing = null }

    fun gpsLost(now: Long): PlaybackCommand? {
        val active = playing ?: return null
        playing = null
        if (now >= active.endsAt) return active.command
        interrupted.add(active.command)
        return null
    }

    fun keepWaiting(command: PlaybackCommand) {
        interrupted.add(command)
    }

    fun takeInterrupted(): List<PlaybackCommand> = interrupted.toList().also { interrupted.clear() }

    fun clear() {
        playing = null
        interrupted.clear()
    }
}

internal fun MeasuredPointWarning.canReplayCommandAt(position: Double): Boolean =
    slot in 9..13 && (target - position).let { it <= lead && it > expiresBefore }
