package com.mikhail_ryumkin_r.my_gps_assistant.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.provider.BaseColumns

internal enum class PointSaveResult { SAVED, DUPLICATE, FAILED }

// Категория и направление определяют таблицу. Проверяем адрес в той же транзакции, что и запись.
internal fun SQLiteDatabase?.savePointWarning(
    table: String, km: String, pk: String, values: ContentValues, id: Int? = null,
): PointSaveResult {
    val database = this ?: return PointSaveResult.FAILED
    val route = values.getAsInteger(WARNING_ROUTE_ID)
    val section = values.getAsInteger(WARNING_SECTION)
    val address = arrayOf(values.getAsString(km), values.getAsString(pk))
    return try {
        database.beginTransaction()
        try {
            database.query(table, null, "$km = ? AND $pk = ?", address, null, null, null).use { rows ->
                val key = rows.getColumnIndexOrThrow(BaseColumns._ID)
                while (rows.moveToNext()) {
                    if (rows.getInt(key) == id) continue
                    val existing = rows.readWarningRoute()
                    // Сервис учитывает записи без привязки на всех маршрутах.
                    if (existing != null && route != null) {
                        if (existing.routeId != route) continue
                        if (existing.section != null && section != null && existing.section != section) continue
                    }
                    return PointSaveResult.DUPLICATE
                }
            }
            if (id == null) {
                database.insertOrThrow(table, null, values)
            } else if (database.update(table, values, "${BaseColumns._ID} = ?", arrayOf(id.toString())) != 1) {
                return PointSaveResult.FAILED
            }
            database.setTransactionSuccessful()
            PointSaveResult.SAVED
        } finally {
            database.endTransaction()
        }
    } catch (_: SQLiteException) {
        PointSaveResult.FAILED
    }
}
