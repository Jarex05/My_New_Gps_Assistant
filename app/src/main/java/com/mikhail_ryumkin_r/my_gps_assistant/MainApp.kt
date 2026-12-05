package com.mikhail_ryumkin_r.my_gps_assistant

import android.app.Application
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.MainDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainApp : Application() {
    val database by lazy { MainDb.getDatabase(this) }
    private val startupMutex = Mutex()
    private var databasesReady = false

    // Codex: открываем обе базы и выполняем миграции в фоне, один раз за запуск процесса.
    internal suspend fun prepareStartup() = withContext(Dispatchers.IO) {
        startupMutex.withLock {
            if (databasesReady) return@withLock
            database.openHelper.writableDatabase
            MyDbHelper(applicationContext).use { it.writableDatabase }
            databasesReady = true
        }
    }
}