package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import android.app.Service
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat

// Both the UI and onStartCommand run on the main thread in the same process.
// Stopping before startForeground can make Android terminate the entire process.
internal class ForegroundLaunch(private val service: Class<out Service>) {
    private var sequence = 0L
    private var pending: Long? = null
    private var cancelled = false
    val pendingStart: Boolean get() = pending != null
    val starting: Boolean get() = pendingStart && !cancelled

    @MainThread
    fun start(context: Context, configure: Intent.() -> Unit = {}): Boolean {
        val id = ++sequence
        val intent = Intent(context, service).apply(configure).putExtra(REQUEST, id)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: IllegalStateException) {
            Log.w(service.simpleName, "Запуск сервиса сейчас недоступен", e)
            return false
        } catch (e: SecurityException) {
            Log.w(service.simpleName, "Нет разрешения на запуск сервиса", e)
            return false
        }
        pending = id
        cancelled = false
        return true
    }

    @MainThread
    fun stop(context: Context) {
        if (pending != null) cancelled = true
        else context.stopService(Intent(context, service))
    }

    // Only the latest request consumes a pending stop. Earlier commands must
    // still publish their notification before calling stopSelf(startId).
    @MainThread
    fun accept(intent: Intent?): Boolean {
        val id = pending ?: return true
        if (intent?.getLongExtra(REQUEST, 0L) != id) return false
        pending = null
        return !cancelled
    }

    private companion object {
        const val REQUEST = "foreground_launch_id"
    }
}
