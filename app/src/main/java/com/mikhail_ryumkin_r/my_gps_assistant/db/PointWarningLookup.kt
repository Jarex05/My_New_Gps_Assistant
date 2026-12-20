package com.mikhail_ryumkin_r.my_gps_assistant.db

import android.database.sqlite.SQLiteDatabase
import android.provider.BaseColumns
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredPointWarning
import java.util.concurrent.atomic.AtomicLong

internal object PointWarningChanges {
    private val changes = AtomicLong()
    val version: Long get() = changes.get()
    fun changed() { changes.incrementAndGet() }
}

internal fun SQLiteDatabase.containsPointWarning(point: MeasuredPointWarning, odd: Boolean): Boolean {
    val source = point.source ?: return false
    val direction = if (odd) "nechet" else "chet"
    val category = when (point.slot) {
        in 1..8 -> "custom_field"
        9, 10, 12 -> "brake"
        11, 13 -> "pantograph"
        else -> return false
    }
    val suffix = "${category}_$direction"
    val kindColumn = when (category) {
        "brake" -> "custom_brake_$direction"
        "custom_field" -> "custom_field_$direction"
        else -> null
    }
    return query("table_$suffix", null, "${BaseColumns._ID} = ?", arrayOf(source.id.toString()),
        null, null, null).use { row ->
        row.moveToFirst() &&
            row.getInt(row.getColumnIndexOrThrow("start_$suffix")) == source.address.kilometer &&
            row.getInt(row.getColumnIndexOrThrow("picket_start_$suffix")) == source.address.picket &&
            row.readWarningRoute() == source.binding &&
            (kindColumn == null || row.getString(row.getColumnIndexOrThrow(kindColumn)) == source.kind)
    }
}
