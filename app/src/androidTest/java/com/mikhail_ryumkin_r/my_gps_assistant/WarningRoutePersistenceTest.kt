package com.mikhail_ryumkin_r.my_gps_assistant

import android.content.Context
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointSaveResult.DUPLICATE
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointSaveResult.Saved
import com.mikhail_ryumkin_r.my_gps_assistant.db.customField.MyDbManagerCustomField
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.brake.MyDbManagerBrake
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.LimitationSaveResult
import com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph.MyDbManagerPantograph
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Limit
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.Du61LimitImport
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.Du61PantographImport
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
    fun manualSpeedLimitsReportWriteRejectionAndMissingRows() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = SQLiteDatabase.create(null)
        val limits = MyDbManagerLimitations(context)
        try {
            MyDbHelper(context).onCreate(database)
            limits.db = database
            for (odd in listOf(false, true)) {
                val table = if (odd) MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET
                    else MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET
                fun insert() = if (odd) limits.insertToDbLimitationsNechet(10, 2, 10, 1, 40, 0)
                    else limits.insertToDbLimitationsChet(10, 1, 10, 2, 40, 0)
                fun update(id: Int) = if (odd) limits.updateDbDataLimitationsNechet(10, 2, 10, 1, 25, 0, id)
                    else limits.updateDbDataLimitationsChet(10, 1, 10, 2, 25, 0, id)

                database.execSQL("CREATE TRIGGER reject_test_insert BEFORE INSERT ON $table " +
                    "BEGIN SELECT RAISE(ABORT, 'Test write rejection'); END")
                assertEquals(LimitationSaveResult.FAILED, insert())
                database.execSQL("DROP TRIGGER reject_test_insert")
                val saved = insert() as LimitationSaveResult.Saved

                val id = if (odd) limits.readDbDataLimitationsNechet().single().idNechet
                    else limits.readDbDataLimitationsChet().single().idChet
                assertEquals(id.toLong(), saved.rowId)
                assertEquals(saved, update(id))
                if (odd) limits.deleteDbDataLimitationsNechet(id) else limits.deleteDbDataLimitationsChet(id)
                assertEquals(LimitationSaveResult.MISSING, update(id))
            }
        } finally {
            database.close()
        }
    }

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
                assertTrue(fields.insertToDbCustomFieldChet(km, 5, "Переезд", binding) is Saved)
                assertEquals(DUPLICATE, fields.insertToDbCustomFieldChet(km, 5, "Нейтральная вставка", binding))
                assertTrue(fields.insertToDbCustomFieldNechet(km, 5, "Переезд", binding) is Saved)
                assertEquals(DUPLICATE, fields.insertToDbCustomFieldNechet(km, 5, "Нейтральная вставка", binding))
                assertTrue(brakes.insertToDbBrakeChet(km, 5, "Проба тормозов", binding) is Saved)
                assertEquals(DUPLICATE, brakes.insertToDbBrakeChet(km, 5, "Оживление тормозов", binding))
                assertTrue(brakes.insertToDbBrakeNechet(km, 5, "Проба тормозов", binding) is Saved)
                assertEquals(DUPLICATE, brakes.insertToDbBrakeNechet(km, 5, "Оживление тормозов", binding))
                assertTrue(pantographs.insertToDbPantographChet(km, 5, binding) is Saved)
                assertEquals(DUPLICATE, pantographs.insertToDbPantographChet(km, 5, binding))
                assertTrue(pantographs.insertToDbPantographNechet(km, 5, binding) is Saved)
                assertEquals(DUPLICATE, pantographs.insertToDbPantographNechet(km, 5, binding))
            }
            val id = fields.readDbDataCustomFieldChet().single { it.warningRoute == route }.idChetCustom
            assertTrue(fields.updateDbDataCustomFieldChet(11, 5, "Нейтральная вставка", id, route) is Saved)
            assertTrue(fields.insertToDbCustomFieldChet(11, 6, "Переезд", route) is Saved)
            assertEquals(DUPLICATE, fields.updateDbDataCustomFieldChet(11, 6, "Нейтральная вставка", id, route))
            assertEquals(5, fields.readDbDataCustomFieldChet().single { it.idChetCustom == id }.picketStartChetCustom)
            assertTrue(fields.insertToDbCustomFieldChet(11, 5, "Переезд", WarningRouteBinding(7, 1)) is Saved)
            assertTrue(fields.insertToDbCustomFieldChet(11, 5, "Переезд", WarningRouteBinding(8, 0)) is Saved)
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
                    MyDbNameClass.CREATE_TABLE_LIMITATIONS_CHET.substringBefore(",warning_route_id").replace(" AUTOINCREMENT", "") + ")",
                    MyDbNameClass.CREATE_TABLE_LIMITATIONS_NECHET.substringBefore(",warning_route_id").replace(" AUTOINCREMENT", "") + ")",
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
                assertEquals(1, old.idChet)
                limits.insertToDbLimitationsChet(9, 1, 9, 1, 15, 0, WarningRouteBinding(7, 0))
                limits.insertToDbLimitationsChet(9, 1, 9, 1, 25, 0, WarningRouteBinding(7, 1))
                val acrossReset = WarningRouteBinding(7, 0, 1)
                limits.insertToDbLimitationsChet(127, 2, 1, 1, 25, 0, acrossReset)
                val restored = limits.readDbDataLimitationsChet().mapNotNull { it.warningRoute }
                assertEquals(setOf(WarningRouteBinding(7, 0), WarningRouteBinding(7, 1), acrossReset), restored.toSet())
                val reverse = WarningRouteBinding(7, 1, 0)
                limits.insertToDbLimitationsNechet(1, 1, 127, 2, 25, 0, reverse)
                assertEquals(reverse, limits.readDbDataLimitationsNechet().single().warningRoute)

                val oldEvenId = limits.readDbDataLimitationsChet().single { it.warningRoute == acrossReset }.idChet
                val oldOddId = limits.readDbDataLimitationsNechet().single().idNechet
                limits.deleteDbDataLimitationsChet(oldEvenId)
                limits.deleteDbDataLimitationsNechet(oldOddId)
                val otherRoute = WarningRouteBinding(8, 0)
                limits.insertToDbLimitationsChet(10, 3, 10, 5, 70, 0, otherRoute)
                limits.insertToDbLimitationsNechet(10, 5, 10, 3, 70, 0, otherRoute)
                assertEquals(false, limits.speedLimitExists(oldEvenId, oddDirection = false))
                assertEquals(false, limits.speedLimitExists(oldOddId, oddDirection = true))
                assertTrue(limits.readDbDataLimitationsChet().single { it.warningRoute == otherRoute }.idChet > oldEvenId)
                assertTrue(limits.readDbDataLimitationsNechet().single().idNechet > oldOddId)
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
            assertEquals(1, limits.insertTestDu61(Du61Direction.ODD, emptyList(), listOf(point), routeId = 7).saved)
            assertEquals(0, limits.insertTestDu61(Du61Direction.ODD, emptyList(), listOf(point), routeId = 7).saved)
            assertEquals(1, limits.insertTestDu61(Du61Direction.EVEN, emptyList(), listOf(point), routeId = 7).saved)
            val pantographs = MyDbManagerPantograph(context)
            pantographs.openDb()
            try {
                assertTrue(pantographs.readDbDataPantographNechet().single().importedFromDu61)
                assertTrue(pantographs.readDbDataPantographChet().single().importedFromDu61)
                assertEquals(WarningRouteBinding(7, null), pantographs.readDbDataPantographChet().single().warningRoute)
                pantographs.insertToDbPantographNechet(6943, 5)
            } finally {
                pantographs.closeDb()
            }
            val sharedPoint = Du61Point(9, 1)
            for (direction in Du61Direction.entries) {
                val first = Du61Point(16, 1)
                val second = Du61Point(16, 2)
                val limit = if (direction == Du61Direction.EVEN) Du61Limit(first, second, 40)
                    else Du61Limit(second, first, 40)
                val section = WarningRouteBinding(7, 1)
                assertEquals(1, limits.insertTestDu61(direction, listOf(limit), routeId = 7).saved)
                assertEquals(1, limits.insertTestDu61(direction, listOf(limit), routeId = 8).saved)
                assertEquals(1, limits.insertTestDu61(direction, listOf(limit), routeId = 7,
                    sections = mapOf(limit to section)).saved)
                assertEquals(0, limits.insertTestDu61(direction, listOf(limit), routeId = 7,
                    sections = mapOf(limit to section)).saved)
                limits.openDb()
                try {
                    val bindings = if (direction == Du61Direction.EVEN)
                        limits.readDbDataLimitationsChet().filter { it.startChet == 16 }.map { it.warningRoute }
                    else
                        limits.readDbDataLimitationsNechet().filter { it.startNechet == 16 }.map { it.warningRoute }
                    assertEquals(2, bindings.size)
                    assertEquals(setOf(section, WarningRouteBinding(8, null)), bindings.toSet())
                } finally {
                    limits.closeDb()
                }
                for (binding in listOf(WarningRouteBinding(7, 1), WarningRouteBinding(7, 2), WarningRouteBinding(8, 1))) {
                    val sections = mapOf(sharedPoint to binding)
                    assertEquals(1, limits.insertTestDu61(direction, emptyList(), listOf(sharedPoint),
                        routeId = binding.routeId, pantographSections = sections).saved)
                    assertEquals(0, limits.insertTestDu61(direction, emptyList(), listOf(sharedPoint),
                        routeId = binding.routeId, pantographSections = sections).saved)
                }
            }
            pantographs.openDb()
            try {
                val expected = setOf(WarningRouteBinding(7, 1), WarningRouteBinding(7, 2), WarningRouteBinding(8, 1))
                assertEquals(expected, pantographs.readDbDataPantographChet()
                    .filter { it.startChet == 9 }.map { it.warningRoute }.toSet())
                assertEquals(expected, pantographs.readDbDataPantographNechet()
                    .filter { it.startNechet == 9 }.map { it.warningRoute }.toSet())
            } finally {
                pantographs.closeDb()
            }
            assertEquals(6, limits.deleteDu61(Du61Direction.ODD))
            pantographs.openDb()
            try {
                assertEquals(6943, pantographs.readDbDataPantographNechet().single().startNechet)
                assertEquals(listOf(9, 9, 9, 6942), pantographs.readDbDataPantographChet().map { it.startChet }.sorted())
            } finally {
                pantographs.closeDb()
            }
            val evenLimit = Du61Limit(Du61Point(6942, 1), Du61Point(6942, 3), 40)
            val oddLimit = Du61Limit(evenLimit.end, evenLimit.start, evenLimit.speed)
            limits.openDb()
            val previousId = try {
                limits.insertToDbLimitationsChet(6942, 1, 6942, 3, 40, 1)
                val oldImport = limits.readDbDataLimitationsChet().single { it.startChet == 6942 }
                val values = android.content.ContentValues().apply {
                    put(MyDbNameClass.COLUMN_LIMITATION_SOURCE, MyDbNameClass.DU61_SOURCE)
                }
                checkNotNull(limits.db).update(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, values,
                    "_id = ?", arrayOf(oldImport.idChet.toString()))
                oldImport.idChet
            } finally {
                limits.closeDb()
            }
            for ((direction, limit) in listOf(Du61Direction.EVEN to evenLimit, Du61Direction.ODD to oddLimit)) {
                assertEquals(1, limits.insertTestDu61(direction, listOf(limit), routeId = 7).saved)
                assertEquals(0, limits.insertTestDu61(direction, listOf(limit), routeId = 7).saved)
                assertEquals(1, limits.insertTestDu61(direction, listOf(limit), routeId = 8).saved)
            }
            limits.openDb()
            try {
                val expected = setOf(WarningRouteBinding(7, null), WarningRouteBinding(8, null))
                val allEven = limits.readDbDataLimitationsChet().filter { it.importSource == MyDbNameClass.DU61_SOURCE }
                assertEquals(listOf(16, 16, 6942, 6942), allEven.map { it.startChet }.sorted())
                val even = allEven.filter { it.startChet == 6942 }
                val odd = limits.readDbDataLimitationsNechet().filter { it.importSource == MyDbNameClass.DU61_SOURCE }
                assertEquals(2, even.size)
                assertEquals(2, odd.size)
                assertEquals(expected, even.map { it.warningRoute }.toSet())
                assertEquals(expected, odd.map { it.warningRoute }.toSet())
                assertEquals(WarningRouteBinding(7, null), even.single { it.idChet == previousId }.warningRoute)
                limits.insertToDbLimitationsChet(6940, 1, 6940, 1, 40, 0)
                limits.insertToDbLimitationsNechet(6940, 1, 6940, 1, 40, 0, WarningRouteBinding(7, null))
            } finally {
                limits.closeDb()
            }
            val sameAsPermanent = Du61Limit(Du61Point(6940, 1), Du61Point(6940, 1), 40)
            for (direction in Du61Direction.entries) {
                val changedBoundary = if (direction == Du61Direction.EVEN)
                    sameAsPermanent.copy(end = Du61Point(6940, 3))
                else sameAsPermanent.copy(start = Du61Point(6940, 3))
                val changedSpeed = sameAsPermanent.copy(speed = 25)
                val selection = listOf(sameAsPermanent, changedBoundary, changedSpeed)
                val result = limits.insertTestDu61(direction, selection, routeId = 7)
                assertEquals(2, result.saved)
                assertEquals(listOf(sameAsPermanent), result.matchingPermanentLimits)
                val repeated = limits.insertTestDu61(direction, selection, routeId = 7)
                assertEquals(0, repeated.saved)
                assertEquals(listOf(sameAsPermanent), repeated.matchingPermanentLimits)
                assertTrue(limits.deleteDu61(direction) > 0)
            }
            limits.openDb()
            try {
                val evenPermanent = limits.readDbDataLimitationsChet().single { it.startChet == 6940 }
                val oddPermanent = limits.readDbDataLimitationsNechet().single { it.startNechet == 6940 }
                assertEquals(0, evenPermanent.switchChetAdd)
                assertEquals(0, oddPermanent.switchNechetAdd)
                assertTrue(limits.speedLimitExists(evenPermanent.idChet, oddDirection = false))
                limits.deleteDbDataLimitationsChet(evenPermanent.idChet)
                assertEquals(false, limits.speedLimitExists(evenPermanent.idChet, oddDirection = false))
                assertTrue(limits.speedLimitExists(oddPermanent.idNechet, oddDirection = true))
            } finally {
                limits.closeDb()
            }
            val oldOrder = Du61Limit(Du61Point(1, 1), Du61Point(6583, 6), 40)
            val crossing = WarningRouteBinding(7, 0, 1)
            val direction = Du61Direction.EVEN
            assertEquals(1, limits.insertTestDu61(direction, listOf(oldOrder), routeId = 7).saved)
            repeat(2) { attempt ->
                val imported = limits.insertTestDu61(direction, listOf(oldOrder), routeId = 7,
                    sections = mapOf(oldOrder to crossing), reversedLimits = setOf(oldOrder))
                assertEquals(1 - attempt, imported.saved)
            }
            limits.openDb()
            try {
                val saved = limits.readDbDataLimitationsChet().single { it.importSource == MyDbNameClass.DU61_SOURCE }
                assertEquals(6583, saved.startChet)
                assertEquals(6, saved.picketStartChet)
                assertEquals(1, saved.finishChet)
                assertEquals(1, saved.picketFinishChet)
                assertEquals(crossing, saved.warningRoute)
            } finally {
                limits.closeDb()
            }
            val shared = Du61Point(9, 1)
            val ninthKm = Du61Limit(shared, shared, 40)
            val expected = setOf(WarningRouteBinding(7, 1), WarningRouteBinding(7, 2))
            val choices = expected.toList() + expected.first()
            val limitEntries = choices.map { Du61LimitImport(ninthKm, it) }
            val pointEntries = choices.map { Du61PantographImport(shared, it) }
            for (odd in listOf(false, true)) {
                val side = if (odd) Du61Direction.ODD else Du61Direction.EVEN
                assertEquals(4, limits.insertDu61(side, limitEntries, pointEntries, routeId = 7).saved)
                assertEquals(0, limits.insertDu61(side, limitEntries, pointEntries, routeId = 7).saved)
                limits.openDb()
                pantographs.openDb()
                try {
                    val savedLimits = if (odd)
                        limits.readDbDataLimitationsNechet().filter { it.startNechet == 9 }.map { it.warningRoute }
                    else
                        limits.readDbDataLimitationsChet().filter { it.startChet == 9 && it.importSource != null }.map { it.warningRoute }
                    val savedPoints = if (odd)
                        pantographs.readDbDataPantographNechet().filter { it.startNechet == 9 }.map { it.warningRoute }
                    else
                        pantographs.readDbDataPantographChet().filter { it.startChet == 9 }.map { it.warningRoute }
                    assertEquals(2, savedLimits.size)
                    assertEquals(2, savedPoints.size)
                    assertEquals(expected, savedLimits.toSet())
                    assertEquals(expected, savedPoints.toSet())
                } finally {
                    pantographs.closeDb()
                    limits.closeDb()
                }
            }
        } finally {
            target.deleteDatabase(fileName)
        }
    }
}

private suspend fun MyDbManagerLimitations.insertTestDu61(
    direction: Du61Direction,
    limits: List<Du61Limit>,
    pantographs: List<Du61Point> = emptyList(),
    routeId: Int,
    sections: Map<Du61Limit, WarningRouteBinding> = emptyMap(),
    pantographSections: Map<Du61Point, WarningRouteBinding> = emptyMap(),
    reversedLimits: Set<Du61Limit> = emptySet(),
) = insertDu61(
    direction,
    limits.map { Du61LimitImport(it, sections[it], reverseAddresses = it in reversedLimits) },
    pantographs.map { Du61PantographImport(it, pantographSections[it]) },
    routeId,
)
