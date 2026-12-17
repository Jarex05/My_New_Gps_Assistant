package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.mikhail_ryumkin_r.my_gps_assistant.db.PointSaveResult
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.utils.showToast

internal fun Fragment.savePointFromEditor(
    address: WarningAddress,
    oddDirection: Boolean,
    destination: Int,
    previous: WarningRouteBinding? = null,
    write: (WarningRouteBinding?) -> PointSaveResult,
) {
    fun save(route: WarningRouteBinding?) {
        when (write(route)) {
            PointSaveResult.DUPLICATE -> showToast("Совпадение пикетов на одном километре")
            PointSaveResult.FAILED -> showToast("Не удалось сохранить предупреждение")
            PointSaveResult.SAVED -> {
                findNavController().navigate(destination)
                showToast("Сохранено")
            }
        }
    }
    if (saveOnMeasuredRoute(address, oddDirection, previous = previous, save = ::save)) return
    when {
        address.kilometer == 0 || address.picket == 0 -> showToast("Вы не ввели значения для сохранения!")
        address.picket !in 1..10 -> showToast("Поле 'Пикет' должно содержать число не менее '1' и не более '10'")
        else -> save(null)
    }
}
