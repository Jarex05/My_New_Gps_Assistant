package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService.ListOgrFakt1

internal class ActiveLimitations {
    private val byId = linkedMapOf<Int, ListOgrFakt1>()
    private var oddDirection: Boolean? = null

    fun selectDirection(odd: Boolean) {
        if (odd == oddDirection) return
        byId.clear()
        oddDirection = odd
    }

    fun put(limit: ListOgrFakt1) {
        byId[limit.idService] = limit
    }

    fun update(limit: ListOgrFakt1) {
        if (limit.idService in byId) put(limit)
    }

    fun remove(id: Int) {
        byId.remove(id)
    }

    fun retain(savedIds: Set<Int>) {
        byId.keys.retainAll(savedIds)
    }

    fun clear() = byId.clear()

    // # Кодекс: прогресс относится к текущей координате, поэтому рассчитываем его для снимка.
    fun snapshot(position: Float, odd: Boolean, clearance: Float): MutableList<ListOgrFakt1> {
        val order = compareBy<ListOgrFakt1>({ it.nachalo }, { it.piketNachalo })
        return byId.values.sortedWith(if (odd) order.reversed() else order)
            .mapTo(ArrayList(byId.size)) { limit ->
                limit.copy(
                    progressPercent = limitationProgressPercent(
                        position, limit.nachalo, limit.piketNachalo, limit.finish, limit.piketFinish,
                        odd, clearance
                    )
                )
            }
    }
}
