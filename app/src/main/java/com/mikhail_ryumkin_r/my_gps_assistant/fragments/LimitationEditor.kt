package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.database.sqlite.SQLiteException
import androidx.fragment.app.Fragment
import com.mikhail_ryumkin_r.my_gps_assistant.R
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.LimitationSaveResult
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast

internal fun Fragment.writeManualLimitation(
    manager: MyDbManagerLimitations,
    write: () -> LimitationSaveResult,
): Long? {
    val result = try {
        manager.openDb()
        write()
    } catch (_: SQLiteException) {
        LimitationSaveResult.FAILED
    } catch (_: IllegalStateException) {
        LimitationSaveResult.FAILED
    }
    val message = when (result) {
        is LimitationSaveResult.Saved -> return result.rowId
        LimitationSaveResult.MISSING -> R.string.limitation_update_missing
        LimitationSaveResult.FAILED -> R.string.limitation_write_failed
    }
    showToast(getString(message))
    return null
}

internal fun Fragment.validateLegacyLimitationRange(
    start: WarningAddress,
    finish: WarningAddress,
    oddDirection: Boolean,
): Boolean {
    val order = compareValuesBy(start, finish, { it.kilometer }, { it.picket })
    val message = when {
        start.kilometer == 0 || finish.kilometer == 0 || start.picket == 0 || finish.picket == 0 ->
            R.string.limitation_address_required
        start.picket !in 1..10 || finish.picket !in 1..10 -> R.string.limitation_picket_range
        if (oddDirection) order < 0 else order > 0 -> R.string.limitation_address_order
        else -> return true
    }
    showToast(getString(message))
    return false
}
