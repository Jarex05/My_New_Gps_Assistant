package com.mikhail_ryumkin_r.my_gps_assistant.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MyDbHelper(context: Context) : SQLiteOpenHelper(context, MyDbNameClass.DATABASE_NAME,
    null, MyDbNameClass.DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase?) {
        db?.execSQL(MyDbNameClass.CREATE_TABLE_REDACKTOR_CHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_REDACKTOR_NECHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_LIMITATIONS_CHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_LIMITATIONS_NECHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_PANTOGRAPH_CHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_PANTOGRAPH_NECHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_BRAKE_CHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_BRAKE_NECHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_CUSTOM_FIELD_CHET)
        db?.execSQL(MyDbNameClass.CREATE_TABLE_CUSTOM_FIELD_NECHET)
    }

    // # Кодекс: обновляем схему без удаления сохранённых маршрутных отметок.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 5 && newVersion >= 5) {
            onCreate(db)
            migrateBrakeType(
                db,
                MyDbNameClass.TABLE_NAME_BRAKE_CHET,
                "switch_brake_chet",
                MyDbNameClass.COLUMN_CUSTOM_BRAKE_CHET
            )
            migrateBrakeType(
                db,
                MyDbNameClass.TABLE_NAME_BRAKE_NECHET,
                "switch_brake_nechet",
                MyDbNameClass.COLUMN_CUSTOM_BRAKE_NECHET
            )
        }
        if (oldVersion < 6 && newVersion >= 6) {
            // # Кодекс: ручные записи сохраняются; источник добавляется как необязательная графа.
            addColumnIfMissing(db, MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, MyDbNameClass.COLUMN_LIMITATION_SOURCE)
            addColumnIfMissing(db, MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, MyDbNameClass.COLUMN_LIMITATION_SOURCE)
        }
    }

    private fun migrateBrakeType(db: SQLiteDatabase, table: String, oldColumn: String, newColumn: String) {
        if (!addColumnIfMissing(db, table, newColumn)) return

        // # Кодекс: переносим старый переключатель в текстовый тип торможения.
        db.execSQL(
            "UPDATE $table SET $newColumn = CASE WHEN CAST($oldColumn AS INTEGER) <> 0 THEN ? ELSE ? END",
            arrayOf("Оживление тормозов", "Проба тормозов")
        )
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String): Boolean {
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) return false
            }
        }
        db.execSQL("ALTER TABLE $table ADD COLUMN $column TEXT")
        return true
    }
}