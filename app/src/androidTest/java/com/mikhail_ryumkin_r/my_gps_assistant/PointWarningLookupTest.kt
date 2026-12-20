package com.mikhail_ryumkin_r.my_gps_assistant

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.provider.BaseColumns
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbHelper
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.containsPointWarning
import com.mikhail_ryumkin_r.my_gps_assistant.db.putWarningRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MeasuredPointWarning
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningPoint
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PointWarningLookupTest {
    @Test
    fun rejectsDeletedOrChangedPointsInEveryCategoryAndDirection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = SQLiteDatabase.create(null)
        try {
            MyDbHelper(context).onCreate(database)
            val binding = WarningRouteBinding(7, 1)
            for (odd in listOf(false, true)) {
                val direction = if (odd) "nechet" else "chet"
                for ((category, kind, slots) in listOf(
                    Triple("custom_field", "Переезд", listOf(8)),
                    Triple("brake", "Проба тормозов", listOf(9, 12)),
                    Triple("pantograph", "", listOf(11, 13))
                )) {
                    val suffix = "${category}_$direction"
                    val table = "table_$suffix"
                    val address = WarningAddress(12, 3)
                    val values = ContentValues().apply {
                        put(BaseColumns._ID, 27)
                        put("start_$suffix", address.kilometer)
                        put("picket_start_$suffix", address.picket)
                        if (category == "custom_field") put("custom_field_$direction", kind)
                        if (category == "brake") put("custom_brake_$direction", kind)
                        putWarningRoute(binding)
                    }
                    database.insertOrThrow(table, null, values)
                    val source = RouteWarningPoint(27, address, binding, kind)
                    for (slot in slots) {
                        val point = MeasuredPointWarning(27, slot, 11300.0, 0, 0, source)
                        assertTrue(database.containsPointWarning(point, odd))
                        assertFalse(database.containsPointWarning(point, !odd))
                        assertFalse(database.containsPointWarning(point.copy(source = source.copy(binding = WarningRouteBinding(8, 1))), odd))
                        assertFalse(database.containsPointWarning(point.copy(source = source.copy(address = WarningAddress(12, 4))), odd))
                        if (kind.isNotEmpty()) assertFalse(database.containsPointWarning(point.copy(source = source.copy(kind = "Другое")), odd))
                    }
                    database.delete(table, "${BaseColumns._ID} = ?", arrayOf("27"))
                    for (slot in slots) {
                        assertFalse(database.containsPointWarning(MeasuredPointWarning(27, slot, 11300.0, 0, 0, source), odd))
                    }
                }
            }
        } finally {
            database.close()
        }
    }
}
