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
        db?.let(::addWarningRoutes)
        db?.let(::addWarningRangeEnds)
        db?.let(::addPantographSource)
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
        if (oldVersion < 7 && newVersion >= 7) addWarningRoutes(db)
        if (oldVersion < 8 && newVersion >= 8) addWarningRangeEnds(db)
        if (oldVersion < 9 && newVersion >= 9) addPantographSource(db)
        if (oldVersion < 10 && newVersion >= 10) {
            preventLimitIdReuse(db, MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, MyDbNameClass.CREATE_TABLE_LIMITATIONS_CHET)
            preventLimitIdReuse(db, MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, MyDbNameClass.CREATE_TABLE_LIMITATIONS_NECHET)
        }
    }

    private fun preventLimitIdReuse(db: SQLiteDatabase, table: String, createTableSql: String) {
        val previousTable = "${table}_before_autoincrement"
        db.execSQL("ALTER TABLE $table RENAME TO $previousTable")
        db.execSQL(createTableSql)
        // Earlier upgrades could append route columns in a different order.
        val columns = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val name = cursor.getColumnIndexOrThrow("name")
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(name))
            }.joinToString(", ")
        }
        db.execSQL("INSERT INTO $table ($columns) SELECT $columns FROM $previousTable")
        db.execSQL("DROP TABLE $previousTable")
    }

    private fun addWarningRoutes(db: SQLiteDatabase) {
        val tables = listOf(
            MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET,
            MyDbNameClass.TABLE_NAME_BRAKE_CHET, MyDbNameClass.TABLE_NAME_BRAKE_NECHET,
            MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET, MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET,
            MyDbNameClass.TABLE_NAME_CUSTOM_FIELD_CHET, MyDbNameClass.TABLE_NAME_CUSTOM_FIELD_NECHET,
        )
        for (table in tables) {
            addColumnIfMissing(db, table, WARNING_ROUTE_ID)
            addColumnIfMissing(db, table, WARNING_SECTION)
        }
    }

    private fun addPantographSource(db: SQLiteDatabase) {
        addColumnIfMissing(db, MyDbNameClass.TABLE_NAME_PANTOGRAPH_CHET, MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE)
        addColumnIfMissing(db, MyDbNameClass.TABLE_NAME_PANTOGRAPH_NECHET, MyDbNameClass.COLUMN_PANTOGRAPH_SOURCE)
    }

    private fun addWarningRangeEnds(db: SQLiteDatabase) {
        addColumnIfMissing(db, MyDbNameClass.TABLE_NAME_LIMITATIONS_CHET, WARNING_FINISH_SECTION)
        addColumnIfMissing(db, MyDbNameClass.TABLE_NAME_LIMITATIONS_NECHET, WARNING_FINISH_SECTION)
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
