package com.mikhail_ryumkin_r.my_gps_assistant.db.brake

import android.annotation.SuppressLint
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

    fun insertToDbBrakeChet(startBrakeChet: Int, picketStartBrakeChet: Int, customField: String, warningRoute: WarningRouteBinding? = null) {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_CHET, startBrakeChet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET, picketStartBrakeChet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_CHET, customField)
        }
        db?.insert(MyDbNameClass.TABLE_NAME_BRAKE_CHET, null, values)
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

    fun updateDbDataBrakeChet(startBrakeChet: Int, picketStartBrakeChet: Int, customFieldUpdate: String, idBrakeChet: Int, warningRoute: WarningRouteBinding? = null) {
        val selection = BaseColumns._ID + "=$idBrakeChet"
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_CHET, startBrakeChet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_CHET, picketStartBrakeChet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_CHET, customFieldUpdate)
        }
        db?.update(MyDbNameClass.TABLE_NAME_BRAKE_CHET, values, selection, null)
    }

    fun deleteDbDataBrakeChet(idBrakeChet: Int){
        val selection = BaseColumns._ID + "=$idBrakeChet"
        db?.delete(MyDbNameClass.TABLE_NAME_BRAKE_CHET, selection, null)
    }

    //---------------------------------------------------------------------------------------------------//

    // Функции для торможения нечетных поездов

    fun insertToDbBrakeNechet(startBrakeNechet: Int, picketStartBrakeNechet: Int, customField: String, warningRoute: WarningRouteBinding? = null) {
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_NECHET, startBrakeNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET, picketStartBrakeNechet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_NECHET, customField)
        }
        db?.insert(MyDbNameClass.TABLE_NAME_BRAKE_NECHET, null, values)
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

    fun updateDbDataBrakeNechet(startBrakeNechet: Int, picketStartBrakeNechet: Int, customFieldUpdate: String, idBrakeNechet: Int, warningRoute: WarningRouteBinding? = null) {
        val selection = BaseColumns._ID + "=$idBrakeNechet"
        val values = ContentValues().apply {
            putWarningRoute(warningRoute)
            put(MyDbNameClass.COLUMN_START_BRAKE_NECHET, startBrakeNechet)
            put(MyDbNameClass.COLUMN_PICKET_START_BRAKE_NECHET, picketStartBrakeNechet)
            put(MyDbNameClass.COLUMN_CUSTOM_BRAKE_NECHET, customFieldUpdate)
        }
        db?.update(MyDbNameClass.TABLE_NAME_BRAKE_NECHET, values, selection, null)
    }

    fun deleteDbDataBrakeNechet(idBrakeNechet: Int){
        val selection = BaseColumns._ID + "=$idBrakeNechet"
        db?.delete(MyDbNameClass.TABLE_NAME_BRAKE_NECHET, selection, null)
    }

    //---------------------------------------------------------------------------------------------------//

    fun  closeDb(){
        myDbHelper.close()
    }
}