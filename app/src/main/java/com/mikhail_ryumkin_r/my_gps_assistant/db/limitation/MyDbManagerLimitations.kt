package com.mikhail_ryumkin_r.my_gps_assistant.db.limitation

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.provider.BaseColumns
import androidx.core.database.sqlite.transaction
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointWarningChanges
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.WARNING_ROUTE_ID
import com.mikhail_ryumkin_r.my_gps_assistant.db.WARNING_SECTION
import com.mikhail_ryumkin_r.my_gps_assistant.db.WARNING_FINISH_SECTION
import com.mikhail_ryumkin_r.my_gps_assistant.db.putWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.overlapsPointScope
import com.mikhail_ryumkin_r.my_gps_assistant.db.matchesPermanentLimitScope
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Limit
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

internal data class Du61ImportResult(val saved: Int, val matchingPermanentLimits: List<Du61Limit>)

internal data class Du61LimitImport(
    val limit: Du61Limit,
    val section: WarningRouteBinding? = null,
    val resolvedSection: WarningRouteBinding? = null,
    val reverseAddresses: Boolean = false,
) {
    val orderedLimit: Du61Limit
        get() = if (reverseAddresses) Du61Limit(limit.end, limit.start, limit.speed) else limit
}

internal data class Du61PantographImport(val point: Du61Point, val section: WarningRouteBinding? = null)

sealed interface LimitationSaveResult {
    data class Saved(val rowId: Long) : LimitationSaveResult
    data object MISSING : LimitationSaveResult
    data object FAILED : LimitationSaveResult
}

class MyDbManagerLimitations(private val context: Context) {

    private val myDbHelper = MyDbHelper(context)
    var db: SQLiteDatabase? = null

    fun openDb(){
        db = myDbHelper.writableDatabase
    }

    private fun saveLimitation(table: String, values: ContentValues, id: Int? = null): LimitationSaveResult {
        val database = db ?: return LimitationSaveResult.FAILED
        return try {
            if (id == null) {
                val rowId = database.insertOrThrow(table, null, values)
                if (rowId > 0) LimitationSaveResult.Saved(rowId) else LimitationSaveResult.FAILED
            } else {
                val changed = database.update(table, values, "${BaseColumns._ID} = ?", arrayOf(id.toString()))
                if (changed == 1) LimitationSaveResult.Saved(id.toLong()) else LimitationSaveResult.MISSING
            }
        } catch (_: SQLiteException) {
            LimitationSaveResult.FAILED
        } catch (_: IllegalStateException) {
            LimitationSaveResult.FAILED
        }
    }

    internal suspend fun speedLimitExists(id: Int, oddDirection: Boolean): Boolean = withContext(Dispatchers.IO) {
        val table = if (oddDirection) du61OddTable else du61EvenTable
        // A separate helper keeps playback checks independent from the GPS reader.
        val helper = MyDbHelper(context)
        try {
            helper.readableDatabase.query(table.name, arrayOf(BaseColumns._ID),
                "${BaseColumns._ID} = ?", arrayOf(id.toString()), null, null, null, "1")
                .use { it.moveToFirst() }
        } finally {
            // SQLiteOpenHelper implements AutoCloseable only from API 29.
            helper.close()
        }
    }

    // Функции для ограничения скорости четных поездов

    fun insertToDbLimitationsChet(startLimitationsChet: Int, picketStartLimitationsChet: Int, finishLimitationsChet: Int, picketFinishLimitationsChet: Int, speedLimitationsChet: Int, switchAdd: Int, warningRoute: WarningRouteBinding? = null): LimitationSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_CHET, startLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_CHET, picketStartLimitationsChet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_CHET, finishLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_CHET, picketFinishLimitationsChet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET, speedLimitationsChet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_CHET, switchAdd)
        }
        return saveLimitation(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, values)
    }

    @SuppressLint("Range")
    suspend fun readDbDataLimitationsChet() : ArrayList<ListItemLimitationsChet> = withContext(Dispatchers.IO) {
        val dataListLimitationsChet = ArrayList<ListItemLimitationsChet>()

        val cursor = db?.query(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, null,null,null,null,null,null)

        while (cursor?.moveToNext()!!){
            val dataStartLimitationsChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_START_LIMITATIONS_CHET))
            val dataPicketStartLimitationsChet: Int = cursor.getInt(cursor.getColumnIndex(
                MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_CHET
            ))
            val dataFinishLimitationsChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_CHET))
            val dataPicketFinishLimitationsChet: Int = cursor.getInt(cursor.getColumnIndex(
                MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_CHET
            ))
            val dataSpeedLimitationsChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET))
            val dataSwitchAdd: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_CHET))
            val dataIdLimitationsChet = cursor.getInt(cursor.getColumnIndex(BaseColumns._ID))
            val itemLimitationsChet = ListItemLimitationsChet()
            itemLimitationsChet.warningRoute = cursor.readWarningRoute()
            itemLimitationsChet.startChet = dataStartLimitationsChet
            itemLimitationsChet.picketStartChet = dataPicketStartLimitationsChet
            itemLimitationsChet.finishChet = dataFinishLimitationsChet
            itemLimitationsChet.picketFinishChet = dataPicketFinishLimitationsChet
            itemLimitationsChet.speedChet = dataSpeedLimitationsChet
            itemLimitationsChet.switchChetAdd = dataSwitchAdd
            itemLimitationsChet.importSource = cursor.getString(cursor.getColumnIndexOrThrow(MyDbNameClass.COLUMN_LIMITATION_SOURCE))
            itemLimitationsChet.idChet = dataIdLimitationsChet
            dataListLimitationsChet.add(itemLimitationsChet)
        }
        cursor.close()

        return@withContext dataListLimitationsChet
    }

    fun updateDbDataLimitationsChet(startLimitationsChet: Int, picketStartLimitationsChet: Int, finishLimitationsChet: Int, picketFinishLimitationsChet: Int, speedLimitationsChet: Int, switchUpdate: Int, idLimitationsChet: Int, warningRoute: WarningRouteBinding? = null): LimitationSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_CHET, startLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_CHET, picketStartLimitationsChet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_CHET, finishLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_CHET, picketFinishLimitationsChet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET, speedLimitationsChet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_CHET, switchUpdate)
        }
        return saveLimitation(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, values, idLimitationsChet)
    }

    fun deleteDbDataLimitationsChet(idLimitationsChet: Int){
        val selection = BaseColumns._ID + "=$idLimitationsChet"
        if ((db?.delete(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, selection, null) ?: 0) > 0) {
            deletedSpeedLimitVersion.incrementAndGet()
        }
    }

    //---------------------------------------------------------------------------------------------------//

    // Функции для ограничения скорости нечетных поездов

    fun insertToDbLimitationsNechet(startLimitationsNechet: Int, picketStartLimitationsNechet: Int, finishLimitationsNechet: Int, picketFinishLimitationsNechet: Int, speedLimitationsNechet: Int, switchAdd: Int, warningRoute: WarningRouteBinding? = null): LimitationSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_NECHET, startLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_NECHET, picketStartLimitationsNechet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_NECHET, finishLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_NECHET, picketFinishLimitationsNechet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_NECHET, speedLimitationsNechet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_NECHET, switchAdd)
        }
        return saveLimitation(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, values)
    }

    @SuppressLint("Range")
    suspend fun readDbDataLimitationsNechet() : ArrayList<ListItemLimitationsNechet> = withContext(Dispatchers.IO) {
        val dataListLimitationsNechet = ArrayList<ListItemLimitationsNechet>()

        val cursor = db?.query(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, null,null,null,null,null,null)

        while (cursor?.moveToNext()!!){
            val dataStartLimitationsNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_START_LIMITATIONS_NECHET))
            val dataPicketStartLimitationsNechet: Int = cursor.getInt(cursor.getColumnIndex(
                MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_NECHET
            ))
            val dataFinishLimitationsNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_NECHET))
            val dataPicketFinishLimitationsNechet: Int = cursor.getInt(cursor.getColumnIndex(
                MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_NECHET
            ))
            val dataSpeedLimitationsNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_NECHET))
            val dataSwitchAdd: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_NECHET))
            val dataIdLimitationsNechet = cursor.getInt(cursor.getColumnIndex(BaseColumns._ID))
            val itemLimitationsNechet = ListItemLimitationsNechet()
            itemLimitationsNechet.warningRoute = cursor.readWarningRoute()
            itemLimitationsNechet.startNechet = dataStartLimitationsNechet
            itemLimitationsNechet.picketStartNechet = dataPicketStartLimitationsNechet
            itemLimitationsNechet.finishNechet = dataFinishLimitationsNechet
            itemLimitationsNechet.picketFinishNechet = dataPicketFinishLimitationsNechet
            itemLimitationsNechet.speedNechet = dataSpeedLimitationsNechet
            itemLimitationsNechet.switchNechetAdd = dataSwitchAdd
            itemLimitationsNechet.importSource = cursor.getString(cursor.getColumnIndexOrThrow(MyDbNameClass.COLUMN_LIMITATION_SOURCE))
            itemLimitationsNechet.idNechet = dataIdLimitationsNechet
            dataListLimitationsNechet.add(itemLimitationsNechet)
        }
        cursor.close()

        return@withContext dataListLimitationsNechet
    }

    fun updateDbDataLimitationsNechet(startLimitationsNechet: Int, picketStartLimitationsNechet: Int, finishLimitationsNechet: Int, picketFinishLimitationsNechet: Int, speedLimitationsNechet: Int, switchUpdate: Int, idLimitationsNechet: Int, warningRoute: WarningRouteBinding? = null): LimitationSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_NECHET, startLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_NECHET, picketStartLimitationsNechet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_NECHET, finishLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_NECHET, picketFinishLimitationsNechet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_NECHET, speedLimitationsNechet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_NECHET, switchUpdate)
        }
        return saveLimitation(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, values, idLimitationsNechet)
    }

    fun deleteDbDataLimitationsNechet(idLimitationsNechet: Int){
        val selection = BaseColumns._ID + "=$idLimitationsNechet"
        if ((db?.delete(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, selection, null) ?: 0) > 0) {
            deletedSpeedLimitVersion.incrementAndGet()
        }
    }

    //---------------------------------------------------------------------------------------------------//



    // # Кодекс: добавляем выбранные ограничения одной транзакцией и пропускаем точные повторы.
    internal suspend fun insertDu61(
        direction: Du61Direction,
        limits: List<Du61LimitImport>,
        pantographs: List<Du61PantographImport> = emptyList(),
        routeId: Int? = null,
    ): Du61ImportResult =
        withContext(Dispatchers.IO) {
            require((limits.isEmpty() && pantographs.isEmpty()) || (routeId != null && routeId > 0))
            require(limits.all { entry ->
                (entry.section == null || entry.section.routeId == routeId) &&
                    (entry.resolvedSection == null || entry.resolvedSection.routeId == routeId) &&
                    (!entry.reverseAddresses || entry.section != null)
            })
            require(pantographs.all { it.section == null || it.section.routeId == routeId })
            val route = routeId?.let { WarningRouteBinding(it, section = null) }
            val importedLimits = limits.mapTo(hashSetOf()) { it.limit }
            val sectionLimits = limits.filter { it.section != null }.mapTo(hashSetOf()) { it.limit }
            val permanentCandidates = limits.mapTo(hashSetOf()) { it.orderedLimit }
            val table = if (direction == Du61Direction.EVEN) du61EvenTable else du61OddTable
            writeDu61 {
                val existing = mutableSetOf<Pair<Du61Limit, WarningRouteBinding?>>()
                val oldImports = mutableMapOf<Du61Limit, MutableList<Int>>()
                val permanent = mutableMapOf<Du61Limit, MutableList<WarningRouteBinding?>>()
                val source = MyDbNameClass.COLUMN_LIMITATION_SOURCE
                val fields = table.fields + arrayOf(
                    BaseColumns._ID, source, table.switchColumn, WARNING_ROUTE_ID, WARNING_SECTION, WARNING_FINISH_SECTION,
                )
                query(table.name, fields, null, null, null, null, null).use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
                    val sourceColumn = cursor.getColumnIndexOrThrow(source)
                    val temporaryColumn = cursor.getColumnIndexOrThrow(table.switchColumn)
                    while (cursor.moveToNext()) {
                        val limit = Du61Limit(
                            Du61Point(cursor.getInt(0), cursor.getInt(1)),
                            Du61Point(cursor.getInt(2), cursor.getInt(3)),
                            cursor.getInt(4),
                        )
                        val binding = cursor.readWarningRoute()
                        val fromDu61 = cursor.getString(sourceColumn) == MyDbNameClass.DU61_SOURCE
                        if (binding == null || fromDu61) existing.add(limit to binding)
                        if (!fromDu61 && cursor.getInt(temporaryColumn) == 0 && limit in permanentCandidates) {
                            permanent.getOrPut(limit) { mutableListOf() }.add(binding)
                        }
                        val needsSection = limit in sectionLimits && binding == route
                        if ((binding == null || needsSection) && fromDu61 && limit in importedLimits) {
                            oldImports.getOrPut(limit) { mutableListOf() }.add(cursor.getInt(idColumn))
                        }
                    }
                }
                var inserted = 0
                val matchingPermanent = mutableListOf<Du61Limit>()
                val processed = hashSetOf<Pair<Du61Limit, WarningRouteBinding?>>()
                for (entry in limits) {
                    val ordered = entry.orderedLimit
                    val binding = entry.section ?: route
                    if (!processed.add(ordered to binding)) continue
                    val location = entry.section ?: entry.resolvedSection ?: route
                    if (permanent[ordered].orEmpty().any { saved ->
                            matchesPermanentLimitScope(saved, location, requiresSection = entry.section != null)
                        }
                    ) {
                        matchingPermanent.add(ordered)
                        continue
                    }
                    val newEntry = existing.add(ordered to binding)
                    val previousIds = if (binding != null) oldImports.remove(entry.limit).orEmpty() else emptyList()
                    if (previousIds.isNotEmpty()) {
                        // Reuse the old DU-61 row so it cannot remain as an ambiguous warning.
                        val previousId = previousIds.first()
                        if (newEntry) {
                            val routeValues = ContentValues().apply {
                                putWarningRoute(binding)
                                put(table.fields[0], ordered.start.km)
                                put(table.fields[1], ordered.start.picket)
                                put(table.fields[2], ordered.end.km)
                                put(table.fields[3], ordered.end.picket)
                            }
                            check(update(table.name, routeValues, "${BaseColumns._ID} = ?",
                                arrayOf(previousId.toString())) == 1)
                            inserted++
                        }
                        for (id in if (newEntry) previousIds.drop(1) else previousIds) {
                            delete(table.name, "${BaseColumns._ID} = ?", arrayOf(id.toString()))
                        }
                        continue
                    }
                    if (!newEntry) continue
                    val values = ContentValues().apply {
                        put(table.fields[0], ordered.start.km)
                        put(table.fields[1], ordered.start.picket)
                        put(table.fields[2], ordered.end.km)
                        put(table.fields[3], ordered.end.picket)
                        put(table.fields[4], ordered.speed)
                        put(table.switchColumn, 1)
                        put(MyDbNameClass.COLUMN_LIMITATION_SOURCE, MyDbNameClass.DU61_SOURCE)
                        putWarningRoute(binding)
                    }
                    insertOrThrow(table.name, null, values)
                    inserted++
                }
                if (pantographs.isNotEmpty()) {
                    inserted += insertDu61Pantographs(direction, pantographs, checkNotNull(route))
                }
                Du61ImportResult(inserted, matchingPermanent)
            }
        }

    // # Кодекс: удаляем импортированные предупреждения только из таблицы выбранного направления.
    internal suspend fun deleteDu61(direction: Du61Direction): Int = withContext(Dispatchers.IO) {
        val table = if (direction == Du61Direction.EVEN) du61EvenTable else du61OddTable
        var removedLimits = 0
        writeDu61 {
            val selection = "${MyDbNameClass.COLUMN_LIMITATION_SOURCE} = ?"
            val args = arrayOf(MyDbNameClass.DU61_SOURCE)
            removedLimits = delete(table.name, selection, args)
            removedLimits + delete(
                pantographTable(direction).name, "${MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE} = ?", args,
            )
        }.also { if (removedLimits > 0) deletedSpeedLimitVersion.incrementAndGet() }
    }

    private data class PantographTable(val name: String, val kilometer: String, val picket: String)

    private fun pantographTable(direction: Du61Direction) = if (direction == Du61Direction.EVEN) {
        PantographTable(
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET,
            MyDbNameClass.COLUMN_START_PANTOGRAPH_CHET, MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_CHET,
        )
    } else {
        PantographTable(
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET,
            MyDbNameClass.COLUMN_START_PANTOGRAPH_NECHET, MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_NECHET,
        )
    }

    private fun SQLiteDatabase.insertDu61Pantographs(
        direction: Du61Direction,
        points: List<Du61PantographImport>,
        route: WarningRouteBinding,
    ): Int {
        val table = pantographTable(direction)
        val source = MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE
        val idWhere = "${BaseColumns._ID} = ?"
        var inserted = 0
        for ((point, section) in points.distinct()) {
            val binding = section ?: route
            val legacyIds = mutableListOf<Int>()
            var duplicate = false
            query(table.name, null, "${table.kilometer} = ? AND ${table.picket} = ?",
                arrayOf(point.km.toString(), point.picket.toString()), null, null, null).use { rows ->
                val idColumn = rows.getColumnIndexOrThrow(BaseColumns._ID)
                val sourceColumn = rows.getColumnIndexOrThrow(source)
                while (rows.moveToNext()) {
                    val previous = rows.readWarningRoute()
                    val fromDu61 = rows.getString(sourceColumn) == MyDbNameClass.DU61_SOURCE
                    if (fromDu61 && (previous == null || (section != null && previous == route))) {
                        legacyIds.add(rows.getInt(idColumn))
                    } else if (previous.overlapsPointScope(binding)) {
                        duplicate = true
                    }
                }
            }
            if (legacyIds.isNotEmpty()) {
                if (!duplicate) {
                    val routeValues = ContentValues().apply { putWarningRoute(binding) }
                    check(update(table.name, routeValues, idWhere, arrayOf(legacyIds.first().toString())) == 1)
                    inserted++
                }
                for (id in if (duplicate) legacyIds else legacyIds.drop(1)) {
                    delete(table.name, idWhere, arrayOf(id.toString()))
                }
                continue
            }
            if (duplicate) continue
            insertOrThrow(table.name, null, ContentValues().apply {
                put(table.kilometer, point.km)
                put(table.picket, point.picket)
                put(source, MyDbNameClass.DU61_SOURCE)
                putWarningRoute(binding)
            })
            inserted++
        }
        return inserted
    }

    private fun <T> writeDu61(block: SQLiteDatabase.() -> T): T {
        val database = myDbHelper.writableDatabase
        try {
            return database.transaction { block() }.also { PointWarningChanges.changed() }
        } finally {
            myDbHelper.close()
        }
    }

    private class Du61Table(val name: String, val fields: Array<String>, val switchColumn: String)

    companion object {
        private val deletedSpeedLimitVersion = AtomicLong()
        internal val speedLimitDeletionVersion: Long get() = deletedSpeedLimitVersion.get()

        private val du61EvenTable = Du61Table(
            MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET,
            arrayOf(
                MyDbNameClass.COLUMN_START_LIMITATIONS_CHET,
                MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_CHET,
                MyDbNameClass.COLUMN_FINISH_LIMITATIONS_CHET,
                MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_CHET,
                MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET
            ),
            MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_CHET
        )
        private val du61OddTable = Du61Table(
            MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET,
            arrayOf(
                MyDbNameClass.COLUMN_START_LIMITATIONS_NECHET,
                MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_NECHET,
                MyDbNameClass.COLUMN_FINISH_LIMITATIONS_NECHET,
                MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_NECHET,
                MyDbNameClass.COLUMN_SPEED_LIMITATIONS_NECHET
            ),
            MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_NECHET
        )
    }

    fun  closeDb(){
        myDbHelper.close()
    }
}
