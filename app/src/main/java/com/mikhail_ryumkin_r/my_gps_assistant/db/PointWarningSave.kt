package com.mikhail_ryumkin_r.my_gps_assistant.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.provider.BaseColumns

internal sealed interface PointSaveResult {
    data class Saved(val rowId: Long) : PointSaveResult
    data object DUPLICATE : PointSaveResult
    data object FAILED : PointSaveResult
}

// Категория и направление определяют таблицу. Проверяем адрес в той же транзакции, что и запись.
internal fun SQLiteDatabase?.savePointWarning(
    table: String, km: String, pk: String, values: ContentValues, id: Int? = null,
): PointSaveResult {
    val database = this ?: return PointSaveResult.FAILED
    val route = values.getAsInteger(WARNING_ROUTE_ID)
    val section = values.getAsInteger(WARNING_SECTION)
    val scope = route?.let { WarningRouteBinding(it, section) }
    val address = arrayOf(values.getAsString(km), values.getAsString(pk))
    return try {
        database.beginTransaction()
        try {
            database.query(table, null, "$km = ? AND $pk = ?", address, null, null, null).use { rows ->
                val key = rows.getColumnIndexOrThrow(BaseColumns._ID)
                while (rows.moveToNext()) {
                    if (rows.getInt(key) == id) continue
                    if (rows.readWarningRoute().overlapsPointScope(scope)) return PointSaveResult.DUPLICATE
                }
            }
            val rowId = if (id == null) {
                database.insertOrThrow(table, null, values)
            } else {
                if (database.update(table, values, "${BaseColumns._ID} = ?", arrayOf(id.toString())) != 1) {
                    return PointSaveResult.FAILED
                }
                id.toLong()
            }
            if (rowId <= 0) return PointSaveResult.FAILED
            database.setTransactionSuccessful()
            PointSaveResult.Saved(rowId)
        } finally {
            database.endTransaction()
        }
    } catch (_: SQLiteException) {
        PointSaveResult.FAILED
    }.also { if (it is PointSaveResult.Saved) PointWarningChanges.changed() }
}
