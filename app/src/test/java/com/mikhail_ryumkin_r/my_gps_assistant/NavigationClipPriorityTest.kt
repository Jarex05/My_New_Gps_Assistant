package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.NavigationClipPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationClipPriorityTest {
    @Test
    fun pendingClipsKeepTheOrderOfTheRouteBlocksAroundAdvanceWarnings() {
        val unorderedSlots = listOf(33, 13, 12, 23, 22, 11, 10, 9, 8, 1, 14)
        val eventsByPriority = unorderedSlots.groupBy { NavigationClipPriority.forSlot(it) }
        val beforeAdvance = NavigationClipPriority.beforeAdvance.flatMap { eventsByPriority[it].orEmpty() }
        val afterAdvance = NavigationClipPriority.afterAdvance.flatMap { eventsByPriority[it].orEmpty() }

        assertEquals(listOf(8, 1, 10, 9, 11, 22, 14, 23), beforeAdvance)
        assertEquals(listOf(12, 13, 33), afterAdvance)
    }
}
