package com.mikhail_ryumkin_r.my_gps_assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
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
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.RouteImporter
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.io.StringReader
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun routeImportContinuesAcrossTabsAndRejectsAnotherImport() = runBlocking {
        val app = instrumentation.targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val title = "Тест импорта ${UUID.randomUUID()}"
        val encoded = "gps_tracker#$title#1#50.0, 120.0, 1.0 / 50.1, 120.1, 1000.0 / ".toByteArray()
        val opened = CountDownLatch(1)
        val continueReading = CountDownLatch(1)
        val openedSecond = AtomicBoolean(false)
        fun MainActivity.model() = ViewModelProvider(this, MainViewModel.ViewModelFactory(app.database))[MainViewModel::class.java]
        fun MainActivity.tab(id: Int) {
            findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = id
        }

        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.await { it.isStartupReady }
                scenario.onActivity { it.tab(R.id.bottom_route) }
                scenario.await { it.findViewById<View>(R.id.route_import_progress) != null }
                scenario.onActivity {
                    it.model().routeImporter.start(app, catalogTitle = null) { checkActive ->
                        opened.countDown()
                        check(continueReading.await(15, TimeUnit.SECONDS))
                        checkActive()
                        RouteImporter.Source(encoded.inputStream(), encoded.size.toLong())
                    }
                }
                assertTrue(opened.await(5, TimeUnit.SECONDS))
                scenario.onActivity { it.tab(R.id.bottom_home) }
                scenario.await { it.findViewById<View>(R.id.route_import_progress) == null }
                scenario.onActivity {
                    val importer = it.model().routeImporter
                    assertTrue(importer.progress.value is RouteImporter.Progress.Opening)
                    importer.start(app, catalogTitle = null) {
                        openedSecond.set(true)
                        error("A second import must not open its source")
                    }
                    it.tab(R.id.bottom_route)
                }
                scenario.await { it.findViewById<View>(R.id.route_import_progress)?.isShown == true }
                scenario.onActivity { it.tab(R.id.bottom_home) }
                scenario.await { it.findViewById<View>(R.id.route_import_progress) == null }
                continueReading.countDown()
                withTimeout(10_000) { dao.getAllTracks().first { rows -> rows.any { it.title == title } } }
                scenario.await { it.model().routeImporter.progress.value == null }
                assertFalse(openedSecond.get())
                scenario.onActivity { it.tab(R.id.bottom_route) }
                scenario.await { it.findViewById<View>(R.id.route_import_progress)?.visibility == View.GONE }
            }
        } finally {
            continueReading.countDown()
            dao.getAllTracks().first().filter { it.title == title }.forEach { track ->
                dao.deleteTrack(track)
                LongTrack.fileFor(app.filesDir, track.geoPoints)?.delete()
            }
        }
    }

    @Test
    fun unreadableRouteStopsNavigationAndAllowsRetry() = runBlocking {
        val app = instrumentation.targetContext.applicationContext as MainApp
        assumeTrue(app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
        assumeTrue(!MyLocationService.hasActiveNavigation && !MyLocationService.isRunning)
        val dao = app.database.getDao()
        val route = LongTrack.import(app.filesDir, StringReader(
            "gps_tracker#Проверка чтения#1#55.0,37.0,100/55.001,37.0,200/",
        )) {}
        val file = checkNotNull(LongTrack.fileFor(app.filesDir, route.geoPoints))
        val original = file.readBytes()
        dao.insertTrack(route)
        val selected = dao.getAllTracks().first().single { it.geoPoints == route.geoPoints }
        try {
            file.writeBytes(byteArrayOf(0))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                try {
                    scenario.await { it.findViewById<View>(R.id.fStartStop)?.isShown == true }
                    scenario.onActivity { activity ->
                        ViewModelProvider(activity, MainViewModel.ViewModelFactory(app.database))[MainViewModel::class.java]
                            .currentTrack.value = selected
                        assertTrue(activity.findViewById<View>(R.id.fStartStop).performClick())
                    }
                    scenario.await { activity ->
                        !MyLocationService.hasActiveNavigation && !MyLocationService.isRunning &&
                            activity.findViewById<View>(R.id.switch1)?.isShown == true
                    }
                    file.writeBytes(original)
                    scenario.onActivity {
                        assertTrue(it.findViewById<View>(R.id.fStartStop).performClick())
                    }
                    scenario.await { activity ->
                        MyLocationService.isRunning && activity.findViewById<View>(R.id.switch1)?.isShown == false
                    }
                } finally {
                    scenario.onActivity { MyLocationService.stopNavigation(it) }
                    scenario.await { !MyLocationService.isRunning }
                }
            }
        } finally {
            dao.deleteTrack(selected)
            file.delete()
        }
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
