package com.mikhail_ryumkin_r.my_gps_assistant

import android.content.Context
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointSaveResult.DUPLICATE
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointSaveResult.SAVED
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WarningRoutePersistenceTest {
    @Test
    fun blocksRepeatedPointsPerCategoryDirectionAndSection() = runBlocking {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val database = SQLiteDatabase.create(null)
        val fields = MyDbManagerCustomField(target)
        val brakes = MyDbManagerBrake(target)
        val pantographs = MyDbManagerPantograph(target)
        try {
            com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper(target).onCreate(database)
            fields.db = database
            brakes.db = database
            pantographs.db = database
            val route = WarningRouteBinding(7, 0)
            for (binding in listOf(null, route)) {
                val km = if (binding == null) 10 else 11
                assertEquals(SAVED, fields.insertToDbCustomFieldChet(km, 5, "Переезд", binding))
                assertEquals(DUPLICATE, fields.insertToDbCustomFieldChet(km, 5, "Нейтральная вставка", binding))
                assertEquals(SAVED, fields.insertToDbCustomFieldNechet(km, 5, "Переезд", binding))
                assertEquals(DUPLICATE, fields.insertToDbCustomFieldNechet(km, 5, "Нейтральная вставка", binding))
                assertEquals(SAVED, brakes.insertToDbBrakeChet(km, 5, "Проба тормозов", binding))
                assertEquals(DUPLICATE, brakes.insertToDbBrakeChet(km, 5, "Оживление тормозов", binding))
                assertEquals(SAVED, brakes.insertToDbBrakeNechet(km, 5, "Проба тормозов", binding))
                assertEquals(DUPLICATE, brakes.insertToDbBrakeNechet(km, 5, "Оживление тормозов", binding))
                assertEquals(SAVED, pantographs.insertToDbPantographChet(km, 5, binding))
                assertEquals(DUPLICATE, pantographs.insertToDbPantographChet(km, 5, binding))
                assertEquals(SAVED, pantographs.insertToDbPantographNechet(km, 5, binding))
                assertEquals(DUPLICATE, pantographs.insertToDbPantographNechet(km, 5, binding))
            }
            val id = fields.readDbDataCustomFieldChet().single { it.warningRoute == route }.idChetCustom
            assertEquals(SAVED, fields.updateDbDataCustomFieldChet(11, 5, "Нейтральная вставка", id, route))
            assertEquals(SAVED, fields.insertToDbCustomFieldChet(11, 6, "Переезд", route))
            assertEquals(DUPLICATE, fields.updateDbDataCustomFieldChet(11, 6, "Нейтральная вставка", id, route))
            assertEquals(5, fields.readDbDataCustomFieldChet().single { it.idChetCustom == id }.picketStartChetCustom)
            assertEquals(SAVED, fields.insertToDbCustomFieldChet(11, 5, "Переезд", WarningRouteBinding(7, 1)))
            assertEquals(SAVED, fields.insertToDbCustomFieldChet(11, 5, "Переезд", WarningRouteBinding(8, 0)))
            assertEquals(DUPLICATE, pantographs.insertToDbPantographChet(10, 5, route))
        } finally {
            database.close()
        }
    }

    @Test
    fun nativeDatabaseUpgradePreservesOldWarningsAndSeparatesRepeatedPickets() = runBlocking {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val fileName = "route-test-${UUID.randomUUID()}.db"
        val context = object : ContextWrapper(target) {
            override fun getDatabasePath(name: String) = target.getDatabasePath(fileName)
            override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?) =
                target.openOrCreateDatabase(fileName, mode, factory)

            override fun openOrCreateDatabase(
                name: String,
                mode: Int,
                factory: SQLiteDatabase.CursorFactory?,
                errorHandler: DatabaseErrorHandler?,
            ) = target.openOrCreateDatabase(fileName, mode, factory, errorHandler)
        }
        try {
            context.openOrCreateDatabase(fileName, Context.MODE_PRIVATE, null).use { db ->
                listOf(
                    MyDbNameClass.CREATE_TABLE_LIMITATIONS_CHET, MyDbNameClass.CREATE_TABLE_LIMITATIONS_NECHET,
                    MyDbNameClass.CREATE_TABLE_BRAKE_CHET, MyDbNameClass.CREATE_TABLE_BRAKE_NECHET,
                    MyDbNameClass.CREATE_TABLE_PANTOGRAPH_CHET, MyDbNameClass.CREATE_TABLE_PANTOGRAPH_NECHET,
                    MyDbNameClass.CREATE_TABLE_CUSTOM_FIELD_CHET, MyDbNameClass.CREATE_TABLE_CUSTOM_FIELD_NECHET,
                ).forEach(db::execSQL)
                db.execSQL(
                    "INSERT INTO ${MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET} (" +
                        "${MyDbNameClass.COLUMN_START_LIMITATIONS_CHET}, ${MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET}) " +
                        "VALUES (9, 25)"
                )
                db.version = 6
            }
            val limits = MyDbManagerLimitations(context)
            limits.openDb()
            try {
                val old = limits.readDbDataLimitationsChet().single()
                assertEquals(25, old.speedChet)
                assertNull(old.warningRoute)
                limits.insertToDbLimitationsChet(9, 1, 9, 1, 15, 0, WarningRouteBinding(7, 0))
                limits.insertToDbLimitationsChet(9, 1, 9, 1, 25, 0, WarningRouteBinding(7, 1))
                val acrossReset = WarningRouteBinding(7, 0, 1)
                limits.insertToDbLimitationsChet(127, 2, 1, 1, 25, 0, acrossReset)
                val restored = limits.readDbDataLimitationsChet().mapNotNull { it.warningRoute }
                assertEquals(setOf(WarningRouteBinding(7, 0), WarningRouteBinding(7, 1), acrossReset), restored.toSet())
                val reverse = WarningRouteBinding(7, 1, 0)
                limits.insertToDbLimitationsNechet(1, 1, 127, 2, 25, 0, reverse)
                assertEquals(reverse, limits.readDbDataLimitationsNechet().single().warningRoute)
            } finally {
                limits.closeDb()
            }
            val brakes = MyDbManagerBrake(context)
            brakes.openDb()
            try {
                brakes.insertToDbBrakeNechet(9, 1, "Проба тормозов", WarningRouteBinding(7, 1))
                assertEquals(WarningRouteBinding(7, 1), brakes.readDbDataBrakeNechet().single().warningRoute)
            } finally {
                brakes.closeDb()
            }
            val point = Du61Point(6942, 2)
            assertEquals(1, limits.insertDu61(Du61Direction.ODD, emptyList(), listOf(point)))
            assertEquals(0, limits.insertDu61(Du61Direction.ODD, emptyList(), listOf(point)))
            assertEquals(1, limits.insertDu61(Du61Direction.EVEN, emptyList(), listOf(point)))
            val pantographs = MyDbManagerPantograph(context)
            pantographs.openDb()
            try {
                assertTrue(pantographs.readDbDataPantographNechet().single().importedFromDu61)
                assertTrue(pantographs.readDbDataPantographChet().single().importedFromDu61)
                pantographs.insertToDbPantographNechet(6943, 5)
            } finally {
                pantographs.closeDb()
            }
            assertEquals(1, limits.deleteDu61(Du61Direction.ODD))
            pantographs.openDb()
            try {
                assertEquals(6943, pantographs.readDbDataPantographNechet().single().startNechet)
                assertEquals(6942, pantographs.readDbDataPantographChet().single().startChet)
            } finally {
                pantographs.closeDb()
            }
        } finally {
            target.deleteDatabase(fileName)
        }
    }
}
