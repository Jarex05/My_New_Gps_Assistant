package com.mikhail_ryumkin_r.my_gps_assistant

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.MainDb
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftPoint
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RecordingDraftGap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RecordingDraftPersistenceTest {
    @Test
    fun boundaryPointsDoNotFillARecordingPicketInEitherDirection() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, MainDb::class.java).build()
        try {
            val dao = database.getDao()
            for (odd in listOf(false, true)) {
                for ((meters, expected) in listOf(
                    listOf(10_051f, 10_151f) to emptyList(),
                    listOf(10_050f, 10_100f, 10_200f, 10_250f) to listOf(101),
                )) {
                    dao.discardRecordingDraft()
                    val ordered = if (odd) meters.asReversed() else meters
                    for (meter in ordered) dao.appendRecordingDraftPoint(RecordingDraftPoint(52.0, 120.0, meter))
                    assertEquals(expected, dao.recordingDraftMissingPickets())
                }
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun draftSurvivesReopeningAndIsClearedOnlyWhenSaved() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "recording-draft-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, MainDb::class.java, name)
            .addMigrations(MainDb.MIGRATION_2_3, MainDb.MIGRATION_3_4, MainDb.MIGRATION_4_5).build()
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                db.execSQL(
                    "CREATE TABLE trackChet (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, " +
                        "distance TEXT NOT NULL, geo_points TEXT NOT NULL, from_catalog INTEGER NOT NULL DEFAULT 0)"
                )
                db.execSQL("INSERT INTO trackChet (title, distance, geo_points) VALUES ('Старый маршрут', '0', '')")
                db.version = 2
            }
            val first = RecordingDraftPoint(50.0, 116.0, 8001f)
            val second = RecordingDraftPoint(50.001, 116.001, 8077f)
            val gap = RecordingDraftGap(8001f, 10_000L)
            val initialDb = open()
            try {
                val db = initialDb
                val dao = db.getDao()
                assertEquals("Старый маршрут", dao.getAllTracks().first().single().title)
                dao.appendRecordingDraftPoint(first)
                dao.appendRecordingDraftGap(gap)
                dao.appendRecordingDraftPoint(second)
            } finally {
                initialDb.close()
            }
            val restoredDb = open()
            try {
                val db = restoredDb
                val dao = db.getDao()
                assertEquals(listOf(first, second), dao.recordingDraftPoints().map { it.copy(id = 0) })
                db.openHelper.writableDatabase.execSQL(
                    "CREATE TRIGGER reject_test_title BEFORE INSERT ON trackChet " +
                        "WHEN NEW.title = 'Отказ' BEGIN SELECT RAISE(ABORT, 'Test error'); END"
                )
                assertTrue(runCatching { dao.saveRecordingDraft("Отказ") }.isFailure)
                assertEquals(2, dao.recordingDraftPoints().size)
                assertEquals(gap, dao.recordingDraftGaps().single().copy(id = 0))
                dao.saveRecordingDraft("Восстановленный маршрут")
                assertNull(dao.lastRecordingDraftMeters())
                assertTrue(dao.recordingDraftGaps().isEmpty())
                assertTrue(runCatching { dao.saveRecordingDraft("Дубликат") }.isFailure)
                val restored = dao.getAllTracks().first().single { it.title == "Восстановленный маршрут" }
                assertEquals("8.077", restored.distance)
            } finally {
                restoredDb.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
