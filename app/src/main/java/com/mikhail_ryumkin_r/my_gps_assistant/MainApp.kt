package com.mikhail_ryumkin_r.my_gps_assistant

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import androidx.annotation.StringRes
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.MainDb
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val mode = PreferenceManager.getDefaultSharedPreferences(this)
            .getInt(DISPLAY_MODE, AppCompatDelegate.MODE_NIGHT_NO)
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    companion object {
        const val DISPLAY_MODE = "display_night_mode"
    }

    val database by lazy { MainDb.getDatabase(this) }
    internal val recordingDraft by lazy { RecordingDraftStore(database.getDao()) }
    private val startupMutex = Mutex()
    private var databasesReady = false

    // # Кодекс: открываем обе базы и выполняем миграции в фоне, один раз за запуск процесса.
    internal suspend fun prepareStartup() = withContext(Dispatchers.IO) {
        startupMutex.withLock {
            if (databasesReady) return@withLock
            // # Кодекс: Room открывает базу своим обычным путём выполнения запросов.
            checkStartupStorage(R.string.startup_routes_failed) { database.getDao().hasRoutes() }
            checkStartupStorage(R.string.startup_warnings_failed) {
                // # Кодекс: до Android 10 SQLiteOpenHelper не реализует AutoCloseable.
                val helper = MyDbHelper(applicationContext)
                try {
                    helper.writableDatabase
                } finally {
                    helper.close()
                }
            }
            databasesReady = true
        }
    }

    private suspend fun checkStartupStorage(@StringRes message: Int, open: suspend () -> Unit) {
        try {
            open()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw StartupDatabaseException(message, e)
        }
    }

    // # Кодекс: различаем ошибки базы маршрутов и базы предупреждений.
    internal class StartupDatabaseException(@get:StringRes val messageRes: Int, cause: Exception) :
        RuntimeException(cause)
}
