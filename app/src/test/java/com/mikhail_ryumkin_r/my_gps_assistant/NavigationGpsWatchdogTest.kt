package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.NavigationGpsStatus
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.NavigationGpsWatchdog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// # Кодекс: проверяем точный порог, повторы GPS и восстановление после отключения.
class NavigationGpsWatchdogTest {
    @Test
    fun lostSignalAfterFifteenSecondsAndRecoversOnNewFix() {
        val watchdog = NavigationGpsWatchdog(ns(100))
        assertEquals(NavigationGpsStatus.WAITING, watchdog.status(ns(114), true, true))
        assertEquals(NavigationGpsStatus.SIGNAL_LOST, watchdog.status(ns(115), true, true))
        assertFalse(watchdog.acceptFix(ns(100), ns(115)))
        assertTrue(watchdog.acceptFix(ns(116), ns(116)))
        assertFalse(watchdog.acceptFix(ns(116), ns(119)))
        assertFalse(watchdog.acceptFix(ns(115), ns(119)))
        assertFalse(watchdog.acceptFix(ns(120), ns(119)))
        assertEquals(NavigationGpsStatus.AVAILABLE, watchdog.status(ns(130), true, true))
        assertEquals(NavigationGpsStatus.SIGNAL_LOST, watchdog.status(ns(131), true, true))
    }

    @Test
    fun requiresANewFixAfterGpsWasDisabled() {
        val watchdog = NavigationGpsWatchdog(ns(100))
        assertTrue(watchdog.acceptFix(ns(101), ns(101)))
        assertEquals(NavigationGpsStatus.DISABLED, watchdog.status(ns(102), true, false))
        assertEquals(NavigationGpsStatus.NO_PERMISSION, watchdog.status(ns(103), false, true))
        assertFalse(watchdog.acceptFix(ns(101), ns(104)))
        assertEquals(NavigationGpsStatus.WAITING, watchdog.status(ns(104), true, true))
        assertTrue(watchdog.acceptFix(ns(105), ns(105)))
        assertEquals(NavigationGpsStatus.AVAILABLE, watchdog.status(ns(105), true, true))
    }

    private fun ns(seconds: Long): Long = seconds * 1_000_000_000L
}
