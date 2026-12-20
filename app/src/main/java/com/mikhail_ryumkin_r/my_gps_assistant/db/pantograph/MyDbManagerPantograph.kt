package com.mikhail_ryumkin_r.my_gps_assistant.db.pantograph

import android.annotation.SuppressLint
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointSaveResult
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointWarningChanges
import com.mikhail_ryumkin_r.my_gps_assistant.db.savePointWarning
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.provider.BaseColumns
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.putWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.db.readWarningRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MyDbManagerPantograph(context: Context) {

    private val myDbHelper = MyDbHelper(context)
    var db: SQLiteDatabase? = null

    fun openDb(){
        db = myDbHelper.writableDatabase
    }

    // Функции для опускания токоприемников четных поездов

    internal fun insertToDbPantographChet(startPantographChet: Int, picketStartPantographChet: Int, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_PANTOGRAPH_CHET, startPantographChet)
            put(MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_CHET, picketStartPantographChet)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET,
            MyDbNameClass.COLUMN_START_PANTOGRAPH_CHET, MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_CHET,
            values,
        )
    }

    @SuppressLint("Range")
    suspend fun readDbDataPantographChet() : ArrayList<ListItemPantographChet> = withContext(Dispatchers.IO) {
        val dataListPantographChet = ArrayList<ListItemPantographChet>()

        val cursor = db?.query(MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET, null,null,null,null,null,null)

        while (cursor?.moveToNext()!!){
            val dataStartPantographChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_START_PANTOGRAPH_CHET))
            val dataPicketStartPantographChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_CHET))
            val dataIdPantographChet = cursor.getInt(cursor.getColumnIndex(BaseColumns._ID))
            val itemPantographChet = ListItemPantographChet()
            itemPantographChet.warningRoute = cursor.readWarningRoute()
            itemPantographChet.importedFromDu61 =
                cursor.getString(cursor.getColumnIndexOrThrow(MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE)) == MyDbNameClass.DU61_SOURCE
            itemPantographChet.startChet = dataStartPantographChet
            itemPantographChet.picketStartChet = dataPicketStartPantographChet
            itemPantographChet.idChet = dataIdPantographChet
            dataListPantographChet.add(itemPantographChet)
        }
        cursor.close()

        return@withContext dataListPantographChet
    }

    internal fun updateDbDataPantographChet(startPantographChet: Int, picketStartPantographChet: Int, idPantographChet: Int, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_PANTOGRAPH_CHET, startPantographChet)
            put(MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_CHET, picketStartPantographChet)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET,
            MyDbNameClass.COLUMN_START_PANTOGRAPH_CHET, MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_CHET,
            values, idPantographChet,
        )
    }

    fun deleteDbDataPantographChet(idPantographChet: Int){
        val selection = BaseColumns._ID + "=$idPantographChet"
        if ((db?.delete(MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET, selection, null) ?: 0) > 0) PointWarningChanges.changed()
    }

    //---------------------------------------------------------------------------------------------------//

    // Функции для опускания токоприемников нечетных поездов

    internal fun insertToDbPantographNechet(startPantographNechet: Int, picketStartPantographNechet: Int, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_PANTOGRAPH_NECHET, startPantographNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_NECHET, picketStartPantographNechet)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET,
            MyDbNameClass.COLUMN_START_PANTOGRAPH_NECHET, MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_NECHET,
            values,
        )
    }

    @SuppressLint("Range")
    suspend fun readDbDataPantographNechet() : ArrayList<ListItemPantographNechet> = withContext(Dispatchers.IO) {
        val dataListPantographNechet = ArrayList<ListItemPantographNechet>()

        val cursor = db?.query(MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET, null,null,null,null,null,null)

        while (cursor?.moveToNext()!!){
            val dataStartPantographNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_START_PANTOGRAPH_NECHET))
            val dataPicketStartPantographNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_NECHET))
            val dataIdPantographNechet = cursor.getInt(cursor.getColumnIndex(BaseColumns._ID))
            val itemPantographNechet = ListItemPantographNechet()
            itemPantographNechet.warningRoute = cursor.readWarningRoute()
            itemPantographNechet.importedFromDu61 =
                cursor.getString(cursor.getColumnIndexOrThrow(MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE)) == MyDbNameClass.DU61_SOURCE
            itemPantographNechet.startNechet = dataStartPantographNechet
            itemPantographNechet.picketStartNechet = dataPicketStartPantographNechet
            itemPantographNechet.idNechet = dataIdPantographNechet
            dataListPantographNechet.add(itemPantographNechet)
        }
        cursor.close()

        return@withContext dataListPantographNechet
    }

    internal fun updateDbDataPantographNechet(startPantographNechet: Int, picketStartPantographNechet: Int, idPantographNechet: Int, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_PANTOGRAPH_NECHET, startPantographNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_NECHET, picketStartPantographNechet)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET,
            MyDbNameClass.COLUMN_START_PANTOGRAPH_NECHET, MyDbNameClass.COLUMN_PICKET_START_PANTOGRAPH_NECHET,
            values, idPantographNechet,
        )
    }

    fun deleteDbDataPantographNechet(idPantographNechet: Int){
        val selection = BaseColumns._ID + "=$idPantographNechet"
        if ((db?.delete(MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET, selection, null) ?: 0) > 0) PointWarningChanges.changed()
    }

    //---------------------------------------------------------------------------------------------------//



    fun  closeDb(){
        myDbHelper.close()
    }
}
