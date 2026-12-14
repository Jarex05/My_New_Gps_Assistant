package com.mikhail_ryumkin_r.my_gps_assistant

import android.location.Location
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.SystemClock
import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.lifecycle.ViewModelProvider
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Tasks
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MyLocationService
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.SharedPref
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFilePoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream

@RunWith(AndroidJUnit4::class)
class BorzyaNavigationTest {
    @Test
    fun emulatorShowsLimitAcrossKharanorUntilTailClearsInBothVoiceModes() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val gps = LocationServices.getFusedLocationProviderClient(app)
        val audio = app.getSystemService(AudioManager::class.java)
        val detailedStarts = AtomicInteger()
        val shortStarts = AtomicInteger()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun soundsStarted(slot: Int): Int =
            ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand("logcat -d -s MyLocationService:D"),
            ).bufferedReader().useLines { lines ->
                lines.count { "Measured navigation sound: slot=$slot, started=true" in it }
            }
        val callback = object : AudioManager.AudioPlaybackCallback() {
            private var active = emptySet<Int>()
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                val usages = configs.mapTo(mutableSetOf()) { it.audioAttributes.usage }
                for (usage in usages - active) when (usage) {
                    AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE -> detailedStarts.incrementAndGet()
                    AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_UNKNOWN -> shortStarts.incrementAndGet()
                }
                active = usages
            }
        }
        audio.registerAudioPlaybackCallback(callback, null)
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        val detailedKey = "detailed_advance_warning"
        val previousDetailed = prefs.getBoolean(detailedKey, true)
        val previousLength = SharedPref.getValueUsl(app)
        val previousDirection = SharedPref.getValue(app)
        try {
            Tasks.await(gps.setMockMode(true), 15, TimeUnit.SECONDS)
            SharedPref.setValueUsl(app, "71")
            SharedPref.setValue(app, 0)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                for ((file, detailed) in listOf("Борзя-Краснокаменск" to true, "Борзя-Приаргунск" to false)) {
                    prefs.edit().putBoolean(detailedKey, detailed).commit()
                    val raw = app.assets.open("route_catalog/$file.routepack").use {
                        GZIPInputStream(it).bufferedReader().readText()
                    }
                    val track = LongTrack.import(app.filesDir, raw.reader()) {}
                    dao.insertTrack(track.copy(fromCatalog = true))
                    val saved = dao.getAllTracks().first().single { it.geoPoints == track.geoPoints }
                    val routeId = checkNotNull(saved.id)
                    val points = raw.substringAfterLast('#').splitToSequence('/').filter { it.isNotBlank() }
                        .take(43_000).map(TrackFileFormat::parsePoint).toList()
                    val route = LongTrack.read(checkNotNull(LongTrack.fileFor(app.filesDir, saved.geoPoints)))
                        .warningDistances {}
                    val branchStart = points.indexOfFirst { it.distance == 0.0 }
                    check(branchStart > 0)
                    val start = checkNotNull(route.resolve(WarningAddress(6583, 6), 0, false))
                    val end = checkNotNull(route.resolve(WarningAddress(1, 1), 1, false, end = true))
                    fun pointAt(distance: Double): TrackFilePoint {
                        val index = points.indices.toList().binarySearchBy(distance) { route.atPoint(it) }
                        return points[if (index >= 0) index else -index - 1]
                    }
                    fun send(point: TrackFilePoint) {
                        val fix = Location("gps").apply {
                            latitude = point.latitude
                            longitude = point.longitude
                            accuracy = 2f
                            speed = 5f
                            time = System.currentTimeMillis()
                            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                        }
                        Tasks.await(gps.setMockLocation(fix), 10, TimeUnit.SECONDS)
                    }
                    fun waitAt(distance: Double, label: String, condition: (MainActivity) -> Boolean) {
                        val point = pointAt(distance)
                        val until = SystemClock.elapsedRealtime() + 28_000
                        do {
                            send(point)
                            SystemClock.sleep(900)
                            var done = false
                            scenario.onActivity { done = condition(it) }
                            if (done) {
                                Log.i("BorzyaNavigationTest", "$file: $label")
                                return
                            }
                        } while (SystemClock.elapsedRealtime() < until)
                        error("$file: $label timed out")
                    }
                    val manager = MyDbManagerLimitations(app)
                    manager.openDb()
                    try {
                        manager.insertToDbLimitationsChet(6583, 6, 1, 1, 25, 0, WarningRouteBinding(routeId, 0, 1))
                        scenario.onActivity { activity ->
                            ViewModelProvider(activity, MainViewModel.ViewModelFactory(app.database))[MainViewModel::class.java]
                                .currentTrack.value = saved
                        }
                        waitAt(start - 2300, "Home visible") { it.findViewById<View>(R.id.fStartStop)?.isShown == true }
                        scenario.onActivity { activity ->
                            assertTrue(activity.findViewById<View>(R.id.fStartStop).performClick())
                        }
                        waitAt(start - 2300, "GPS before the warning threshold") { activity ->
                            val model = ViewModelProvider(activity, MainViewModel.ViewModelFactory(app.database))[MainViewModel::class.java]
                            model.locationUpdates.value?.mileageReading?.routeId == routeId &&
                                activity.findViewById<RecyclerView>(R.id.activeLimitations)?.isShown == false
                        }
                        val voice = if (detailed) detailedStarts else shortStarts
                        val priorVoice = voice.get()
                        waitAt(start - 1950, "Restriction displayed and Android started advance audio") { activity ->
                            val section = activity.findViewById<TextView>(R.id.limitationSection)?.text?.toString()
                            section == activity.getString(R.string.home_limitation_section, 6583, 6, 1, 1) &&
                                voice.get() > priorVoice
                        }
                        waitAt(route.atPoint(branchStart) + 35, "Restriction displayed beyond zero") { activity ->
                            val progress = activity.findViewById<ProgressBar>(R.id.limitationProgress)?.progress
                            progress != null && progress in 1..30
                        }
                        val clearance = 71 * 14 + 50
                        waitAt(end + clearance - 35, "Restriction displayed while the tail still occupies it") { activity ->
                            val progress = activity.findViewById<ProgressBar>(R.id.limitationProgress)?.progress
                            progress != null && progress in 90..99
                        }
                        val priorEffects = soundsStarted(33)
                        waitAt(end + clearance + 20, "Restriction removed after the tail cleared") { activity ->
                            val list = activity.findViewById<RecyclerView>(R.id.activeLimitations)
                            list != null && !list.isShown && list.adapter?.itemCount == 0
                        }
                        val audioDeadline = SystemClock.elapsedRealtime() + 16_000
                        do {
                            send(pointAt(end + clearance + 20))
                            if (soundsStarted(33) > priorEffects) break
                            SystemClock.sleep(900)
                        } while (SystemClock.elapsedRealtime() < audioDeadline)
                        assertTrue("$file: Android did not start tail-clearance sound", soundsStarted(33) > priorEffects)
                        Log.i("BorzyaNavigationTest", "$file: Android started tail-clearance sound")
                    } finally {
                        scenario.onActivity { activity ->
                            if (MyLocationService.isRunning || MyLocationService.launcher.starting) {
                                activity.findViewById<View>(R.id.fStartStop).performClick()
                            }
                            MyLocationService.stopNavigation(activity)
                        }
                        manager.readDbDataLimitationsChet().filter { it.warningRoute?.routeId == routeId }
                            .forEach { manager.deleteDbDataLimitationsChet(it.idChet) }
                        manager.closeDb()
                        dao.deleteTrack(saved)
                        LongTrack.fileFor(app.filesDir, saved.geoPoints)?.delete()
                    }
                    SystemClock.sleep(1000)
                }
            }
        } finally {
            Tasks.await(gps.setMockMode(false), 15, TimeUnit.SECONDS)
            audio.unregisterAudioPlaybackCallback(callback)
            SharedPref.setValueUsl(app, previousLength)
            SharedPref.setValue(app, previousDirection)
            prefs.edit().putBoolean(detailedKey, previousDetailed).commit()
        }
        assertEquals(1, detailedStarts.get())
        assertEquals(1, shortStarts.get())
    }
}
