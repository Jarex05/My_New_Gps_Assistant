package com.mikhail_ryumkin_r.my_gps_assistant.db.limitation

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.provider.BaseColumns
import androidx.core.database.sqlite.transaction
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.WARNING_ROUTE_ID
import com.mikhail_ryumkin_r.my_gps_assistant.db.putWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Limit
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MyDbManagerLimitations(context: Context) {

    private val myDbHelper = MyDbHelper(context)
    var db: SQLiteDatabase? = null

    fun openDb(){
        db = myDbHelper.writableDatabase
    }

    // Функции для ограничения скорости четных поездов

    fun insertToDbLimitationsChet(startLimitationsChet: Int, picketStartLimitationsChet: Int, finishLimitationsChet: Int, picketFinishLimitationsChet: Int, speedLimitationsChet: Int, switchAdd: Int, warningRoute: WarningRouteBinding? = null) {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_CHET, startLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_CHET, picketStartLimitationsChet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_CHET, finishLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_CHET, picketFinishLimitationsChet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET, speedLimitationsChet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_CHET, switchAdd)
        }
        db?.insert(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, null, values)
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

    fun updateDbDataLimitationsChet(startLimitationsChet: Int, picketStartLimitationsChet: Int, finishLimitationsChet: Int, picketFinishLimitationsChet: Int, speedLimitationsChet: Int, switchUpdate: Int, idLimitationsChet: Int, warningRoute: WarningRouteBinding? = null) {
        val selection = BaseColumns._ID + "=$idLimitationsChet"
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_CHET, startLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_CHET, picketStartLimitationsChet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_CHET, finishLimitationsChet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_CHET, picketFinishLimitationsChet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_CHET, speedLimitationsChet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_CHET, switchUpdate)
        }
        db?.update(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, values, selection, null)
    }

    fun deleteDbDataLimitationsChet(idLimitationsChet: Int){
        val selection = BaseColumns._ID + "=$idLimitationsChet"
        db?.delete(MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, selection, null)
    }

    //---------------------------------------------------------------------------------------------------//

    // Функции для ограничения скорости нечетных поездов

    fun insertToDbLimitationsNechet(startLimitationsNechet: Int, picketStartLimitationsNechet: Int, finishLimitationsNechet: Int, picketFinishLimitationsNechet: Int, speedLimitationsNechet: Int, switchAdd: Int, warningRoute: WarningRouteBinding? = null) {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_NECHET, startLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_NECHET, picketStartLimitationsNechet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_NECHET, finishLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_NECHET, picketFinishLimitationsNechet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_NECHET, speedLimitationsNechet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_NECHET, switchAdd)
        }
        db?.insert(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, null, values)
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

    fun updateDbDataLimitationsNechet(startLimitationsNechet: Int, picketStartLimitationsNechet: Int, finishLimitationsNechet: Int, picketFinishLimitationsNechet: Int, speedLimitationsNechet: Int, switchUpdate: Int, idLimitationsNechet: Int, warningRoute: WarningRouteBinding? = null) {
        val selection = BaseColumns._ID + "=$idLimitationsNechet"
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_LIMITATIONS_NECHET, startLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_LIMITATIONS_NECHET, picketStartLimitationsNechet)
            put(MyDbNameClass.COLUMN_FINISH_LIMITATIONS_NECHET, finishLimitationsNechet)
            put(MyDbNameClass.COLUMN_PICKET_FINISH_LIMITATIONS_NECHET, picketFinishLimitationsNechet)
            put(MyDbNameClass.COLUMN_SPEED_LIMITATIONS_NECHET, speedLimitationsNechet)
            put(MyDbNameClass.COLUMN_SWITCH_LIMITATIONS_NECHET, switchUpdate)
        }
        db?.update(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, values, selection, null)
    }

    fun deleteDbDataLimitationsNechet(idLimitationsNechet: Int){
        val selection = BaseColumns._ID + "=$idLimitationsNechet"
        db?.delete(MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, selection, null)
    }

    //---------------------------------------------------------------------------------------------------//



    // # Кодекс: добавляем выбранные ограничения одной транзакцией и пропускаем точные повторы.
    internal suspend fun insertDu61(
        direction: Du61Direction,
        limits: List<Du61Limit>,
        pantographs: List<Du61Point> = emptyList(),
    ): Int =
        withContext(Dispatchers.IO) {
            val table = if (direction == Du61Direction.EVEN) du61EvenTable else du61OddTable
            writeDu61 {
                val existing = query(
                    table.name, table.fields, "$WARNING_ROUTE_ID IS NULL", null, null, null, null,
                ).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) {
                            add(Du61Limit(
                                Du61Point(cursor.getInt(0), cursor.getInt(1)),
                                Du61Point(cursor.getInt(2), cursor.getInt(3)),
                                cursor.getInt(4)
                            ))
                        }
                    }.toMutableSet()
                }
                var inserted = 0
                for (limit in limits) {
                    if (!existing.add(limit)) continue
                    val values = ContentValues().apply {
                        put(table.fields[0], limit.start.km)
                        put(table.fields[1], limit.start.picket)
                        put(table.fields[2], limit.end.km)
                        put(table.fields[3], limit.end.picket)
                        put(table.fields[4], limit.speed)
                        put(table.switchColumn, 1)
                        put(MyDbNameClass.COLUMN_LIMITATION_SOURCE, MyDbNameClass.DU61_SOURCE)
                    }
                    insertOrThrow(table.name, null, values)
                    inserted++
                }
                inserted + insertDu61Pantographs(direction, pantographs)
            }
        }

    // # Кодекс: удаляем импортированные предупреждения только из таблицы выбранного направления.
    internal suspend fun deleteDu61(direction: Du61Direction): Int = withContext(Dispatchers.IO) {
        val table = if (direction == Du61Direction.EVEN) du61EvenTable else du61OddTable
        writeDu61 {
            val selection = "${MyDbNameClass.COLUMN_LIMITATION_SOURCE} = ?"
            val args = arrayOf(MyDbNameClass.DU61_SOURCE)
            delete(table.name, selection, args) + delete(
                pantographTable(direction).name, "${MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE} = ?", args,
            )
        }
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

    private fun SQLiteDatabase.insertDu61Pantographs(direction: Du61Direction, points: List<Du61Point>): Int {
        if (points.isEmpty()) return 0
        val table = pantographTable(direction)
        val existing = query(
            table.name, arrayOf(table.kilometer, table.picket), "$WARNING_ROUTE_ID IS NULL", null, null, null, null,
        ).use { cursor ->
            mutableSetOf<Du61Point>().apply {
                while (cursor.moveToNext()) add(Du61Point(cursor.getInt(0), cursor.getInt(1)))
            }
        }
        var inserted = 0
        for (point in points) {
            if (!existing.add(point)) continue
            insertOrThrow(table.name, null, ContentValues().apply {
                put(table.kilometer, point.km)
                put(table.picket, point.picket)
                put(MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE, MyDbNameClass.DU61_SOURCE)
            })
            inserted++
        }
        return inserted
    }

    private fun <T> writeDu61(block: SQLiteDatabase.() -> T): T {
        val database = myDbHelper.writableDatabase
        try {
            return database.transaction { block() }
        } finally {
            myDbHelper.close()
        }
    }

    private class Du61Table(val name: String, val fields: Array<String>, val switchColumn: String)

    private companion object {
        val du61EvenTable = Du61Table(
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
        val du61OddTable = Du61Table(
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
