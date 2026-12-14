package com.mikhail_ryumkin_r.my_gps_assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.View
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.RecordingARouteFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.brake.BrakingChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.customField.CustomFieldChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.LimitationsChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.pantograph.LoweringChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.redacktor.RedacktorFragmentChet
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.brake.BrakingNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.customField.CustomFieldNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.LimitationsNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.pantograph.LoweringNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.redacktor.RedacktorFragmentNechet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationServiceRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LifecycleRegressionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun ActivityScenario<MainActivity>.await(check: (MainActivity) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        do {
            var ready = false
            onActivity { ready = check(it) }
            if (ready) return
            SystemClock.sleep(40)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Timed out waiting for screen or service")
    }

    private fun ActivityScenario<MainActivity>.tapTwice(id: Int) {
        await { it.findViewById<View>(id)?.isShown == true }
        onActivity {
            val button = it.findViewById<View>(id)
            repeat(2) { assertTrue(button.performClick()) }
        }
        instrumentation.waitForIdleSync()
    }

    @Test
    fun editorDoubleTapsDoNotStackScreensOrReadClosedDatabase() {
        val editors = listOf(
            Triple(BrakingChetFragment(), R.id.fb_add_brake_chet, R.id.fb_cancel_brake_chet),
            Triple(LimitationsChetFragment(), R.id.fb_add_limitations_chet, R.id.fb_cancel_limitations_chet),
            Triple(CustomFieldChetFragment(), R.id.fb_add_custom_field_chet, R.id.fb_cancel_custom_field_chet),
            Triple(LoweringChetFragment(), R.id.fb_add_pantograph_chet, R.id.fb_cancel_pantograph_chet),
            Triple(RedacktorFragmentChet(), R.id.fb_add_redacktor_chet, R.id.fb_cancel_redacktor_chet),
            Triple(BrakingNechetFragment(), R.id.fb_add_brake_nechet, R.id.fb_cancel_brake_nechet),
            Triple(LimitationsNechetFragment(), R.id.fb_add_limitations_nechet, R.id.fb_cancel_limitations_nechet),
            Triple(CustomFieldNechetFragment(), R.id.fb_add_custom_field_nechet, R.id.fb_cancel_custom_field_nechet),
            Triple(LoweringNechetFragment(), R.id.fb_add_pantograph_nechet, R.id.fb_cancel_pantograph_nechet),
            Triple(RedacktorFragmentNechet(), R.id.fb_add_redacktor_nechet, R.id.fb_cancel_redacktor_nechet),
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.await { it.findViewById<View>(R.id.fStartStop) != null }
            for ((editor, add, cancel) in editors) {
                scenario.onActivity {
                    it.supportFragmentManager.beginTransaction().replace(R.id.frame_layout, editor).commitNow()
                }
                repeat(2) {
                    scenario.tapTwice(add)
                    scenario.tapTwice(cancel)
                    scenario.await { it.findViewById<View>(add)?.isShown == true }
                    scenario.onActivity {
                        val host = editor.childFragmentManager.fragments.filterIsInstance<NavHostFragment>().single()
                        assertEquals(0, host.childFragmentManager.backStackEntryCount)
                    }
                }
            }
            repeat(5) {
                scenario.onActivity {
                    val manager = it.supportFragmentManager
                    manager.beginTransaction().replace(R.id.frame_layout, LimitationsChetFragment()).commitNow()
                    manager.beginTransaction().replace(R.id.frame_layout, Fragment()).commitNow()
                }
                instrumentation.waitForIdleSync()
            }
        }
    }

    @Test
    fun immediateStopAndRestartDuringForegroundLaunch() {
        val app = instrumentation.targetContext
        assumeTrue(app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
        assumeTrue(!MyLocationService.isRunning && !MyLocationServiceRecording.isRunningRecording)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.tapTwice(R.id.fStartStop)
                scenario.await { !MyLocationService.launcher.pendingStart && !MyLocationService.isRunning }
                scenario.onActivity { activity ->
                    val button = activity.findViewById<View>(R.id.fStartStop)
                    repeat(3) { button.performClick() }
                }
                scenario.await { MyLocationService.isRunning }
                scenario.recreate()
                scenario.await { it.findViewById<View>(R.id.fStartStop)?.isShown == true }
                scenario.onActivity { it.findViewById<View>(R.id.fStartStop).performClick() }
                scenario.await { !MyLocationService.isRunning }
                scenario.onActivity {
                    it.supportFragmentManager.beginTransaction()
                        .replace(R.id.frame_layout, RecordingARouteFragment()).commitNow()
                }
                scenario.await { it.findViewById<View>(R.id.fStartStopRecording)?.isEnabled == true }
                scenario.tapTwice(R.id.fStartStopRecording)
                scenario.await { !MyLocationServiceRecording.launcher.pendingStart && !MyLocationServiceRecording.isRunningRecording }
            } finally {
                scenario.onActivity {
                    MyLocationService.stopNavigation(it)
                    MyLocationServiceRecording.launcher.stop(it)
                }
            }
        }
    }
}
