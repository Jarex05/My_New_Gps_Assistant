package com.mikhail_ryumkin_r.my_gps_assistant.db.brake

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

class MyDbManagerBrake(context: Context) {

    private val myDbHelper = MyDbHelper(context)
    var db: SQLiteDatabase? = null

    fun openDb(){
        db = myDbHelper.writableDatabase
    }

    // Функции для торможения четных поездов

    internal fun insertToDbBrakeChet(startBrakeChet: Int, picketStartBrakeChet: Int, customField: String, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_CHET, startBrakeChet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET, picketStartBrakeChet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_CHET, customField)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_BRAKE_CHET,
            MyDbNameClass.COLUMN_START_BRAKE_CHET, MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET,
            values,
        )
    }

    @SuppressLint("Range")
    suspend fun readDbDataBrakeChet() : ArrayList<ListItemBrakeChet> = withContext(Dispatchers.IO) {
        val dataListBrakeChet = ArrayList<ListItemBrakeChet>()

        val cursor = db?.query(MyDbNameClass.TABLE_NAME_BRAKE_CHET, null,null,null,null,null,null)

        while (cursor?.moveToNext()!!){
            val dataStartBrakeChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_START_BRAKE_CHET))
            val dataPicketStartBrakeChet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET))
            val dataCustomFieldChet: String = cursor.getString(cursor.getColumnIndex(MyDbNameClass.COLUMN_CUSTOM_BRAKE_CHET))
            val dataIdBrakeChet = cursor.getInt(cursor.getColumnIndex(BaseColumns._ID))
            val itemBrakeChet = ListItemBrakeChet()
            itemBrakeChet.warningRoute = cursor.readWarningRoute()
            itemBrakeChet.startChet = dataStartBrakeChet
            itemBrakeChet.picketStartChet = dataPicketStartBrakeChet
            itemBrakeChet.fieldChetCustom = dataCustomFieldChet
            itemBrakeChet.idChet = dataIdBrakeChet
            dataListBrakeChet.add(itemBrakeChet)
        }
        cursor.close()

        return@withContext dataListBrakeChet
    }

    internal fun updateDbDataBrakeChet(startBrakeChet: Int, picketStartBrakeChet: Int, customFieldUpdate: String, idBrakeChet: Int, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_CHET, startBrakeChet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET, picketStartBrakeChet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_CHET, customFieldUpdate)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_BRAKE_CHET,
            MyDbNameClass.COLUMN_START_BRAKE_CHET, MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET,
            values, idBrakeChet,
        )
    }

    fun deleteDbDataBrakeChet(idBrakeChet: Int){
        val selection = BaseColumns._ID + "=$idBrakeChet"
        if ((db?.delete(MyDbNameClass.TABLE_NAME_BRAKE_CHET, selection, null) ?: 0) > 0) PointWarningChanges.changed()
    }

    //---------------------------------------------------------------------------------------------------//

    // Функции для торможения нечетных поездов

    internal fun insertToDbBrakeNechet(startBrakeNechet: Int, picketStartBrakeNechet: Int, customField: String, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_NECHET, startBrakeNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET, picketStartBrakeNechet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_NECHET, customField)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_BRAKE_NECHET,
            MyDbNameClass.COLUMN_START_BRAKE_NECHET, MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET,
            values,
        )
    }

    @SuppressLint("Range")
    suspend fun readDbDataBrakeNechet() : ArrayList<ListItemBrakeNechet> = withContext(Dispatchers.IO) {
        val dataListBrakeNechet = ArrayList<ListItemBrakeNechet>()

        val cursor = db?.query(MyDbNameClass.TABLE_NAME_BRAKE_NECHET, null,null,null,null,null,null)

        while (cursor?.moveToNext()!!){
            val dataStartBrakeNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_START_BRAKE_NECHET))
            val dataPicketStartBrakeNechet: Int = cursor.getInt(cursor.getColumnIndex(MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET))
            val dataCustomFieldNechet: String = cursor.getString(cursor.getColumnIndex(MyDbNameClass.COLUMN_CUSTOM_BRAKE_NECHET))
            val dataIdBrakeNechet = cursor.getInt(cursor.getColumnIndex(BaseColumns._ID))
            val itemBrakeNechet = ListItemBrakeNechet()
            itemBrakeNechet.warningRoute = cursor.readWarningRoute()
            itemBrakeNechet.startNechet = dataStartBrakeNechet
            itemBrakeNechet.picketStartNechet = dataPicketStartBrakeNechet
            itemBrakeNechet.fieldNechetCustom = dataCustomFieldNechet
            itemBrakeNechet.idNechet = dataIdBrakeNechet
            dataListBrakeNechet.add(itemBrakeNechet)
        }
        cursor.close()

        return@withContext dataListBrakeNechet
    }

    internal fun updateDbDataBrakeNechet(startBrakeNechet: Int, picketStartBrakeNechet: Int, customFieldUpdate: String, idBrakeNechet: Int, warningRoute: WarningRouteBinding? = null): PointSaveResult {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_NECHET, startBrakeNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET, picketStartBrakeNechet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_NECHET, customFieldUpdate)
        }
        return db.savePointWarning(
            MyDbNameClass.TABLE_NAME_BRAKE_NECHET,
            MyDbNameClass.COLUMN_START_BRAKE_NECHET, MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET,
            values, idBrakeNechet,
        )
    }

    fun deleteDbDataBrakeNechet(idBrakeNechet: Int){
        val selection = BaseColumns._ID + "=$idBrakeNechet"
        if ((db?.delete(MyDbNameClass.TABLE_NAME_BRAKE_NECHET, selection, null) ?: 0) > 0) PointWarningChanges.changed()
    }

    //---------------------------------------------------------------------------------------------------//

    fun  closeDb(){
        myDbHelper.close()
    }
}