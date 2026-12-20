package com.mikhail_ryumkin_r.my_gps_assistant

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.MainDb
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SelectedRouteDeletionTest {
    @Test
    fun aFreshScreenRestoresOnlyTheSavedNavigationRoute() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, MainDb::class.java).build()
        try {
            val other = TrackItemChet(1, "Другой маршрут", "1", "")
            val active = TrackItemChet(2, "Активный маршрут", "2", "")
            database.getDao().insertTrack(other)
            database.getDao().insertTrack(active)
            withContext(Dispatchers.Main) {
                val fresh = MainViewModel(database)
                fresh.restoreNavigationTrack { active.id }
                assertEquals(active, fresh.currentTrack.value)
                fresh.currentTrack.value = other
                fresh.restoreNavigationTrack { active.id }
                assertEquals(other, fresh.currentTrack.value)

                val stopped = MainViewModel(database)
                var readCount = 0
                stopped.restoreNavigationTrack { if (readCount++ == 0) active.id else null }
                assertNull(stopped.currentTrack.value)
                val missing = MainViewModel(database)
                missing.restoreNavigationTrack { 9999 }
                assertNull(missing.currentTrack.value)
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun deletingAnotherRouteKeepsSelectionAndDeletingSelectedRouteClearsIt() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, MainDb::class.java).build()
        try {
            val selected = TrackItemChet(1, "Первый маршрут", "1", "")
            val other = TrackItemChet(2, "Второй маршрут", "2", "")
            val model = MainViewModel(database)
            model.insertTrack(selected)
            model.insertTrack(other)
            withContext(Dispatchers.Main) {
                model.currentTrack.value = selected
                model.deleteTrack(other)
                assertEquals(selected, model.currentTrack.value)
                model.deleteTrack(selected)
                assertNull(model.currentTrack.value)
            }
            assertNull(database.getDao().getTrack(1))
            assertNull(database.getDao().getTrack(2))
        } finally {
            database.close()
        }
    }
}
