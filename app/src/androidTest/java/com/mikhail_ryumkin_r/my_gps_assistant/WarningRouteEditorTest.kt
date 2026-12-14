package com.mikhail_ryumkin_r.my_gps_assistant

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.NoMatchingViewException
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.LimitationsChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.LimitationsNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.zip.GZIPInputStream

@RunWith(AndroidJUnit4::class)
class WarningRouteEditorTest {
    @Test
    fun savesSingleAddressDirectlyAndAsksOnlyAboutRepeatedPickets() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val imported = mutableListOf<TrackItemChet>()
        try {
            for (file in listOf("Борзя-Краснокаменск", "moscow-st-petersburg", "Сковородино-Нерюнги")) {
                val track = GZIPInputStream(app.assets.open("route_catalog/$file.routepack"))
                    .bufferedReader().use { LongTrack.import(app.filesDir, it) {} }
                dao.insertTrack(track.copy(fromCatalog = true))
                imported.add(dao.getAllTracks().first().single { it.geoPoints == track.geoPoints })
            }
            val (krasnokamensk, petersburg, neryungri) = imported
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                awaitDisplayed(R.id.fStartStop)

                selectRoute(scenario, app, krasnokamensk)
                enterLimit(kilometer = 9)
                awaitDisplayed("Урулюнгуй — Краснокаменск")
                onView(withText("Харанор — Урулюнгуй")).check(matches(isDisplayed()))
                onView(withText("Урулюнгуй — Краснокаменск")).perform(click())
                awaitDisplayed(R.id.fb_add_limitations_chet)
                assertBindings(app, krasnokamensk, 9 to 2)

                enterLimit(kilometer = 17)
                awaitDisplayed(R.id.fb_add_limitations_chet)
                onView(withText(R.string.warning_choose_section)).check(doesNotExist())
                assertBindings(app, krasnokamensk, 9 to 2, 17 to 1)

                selectRoute(scenario, app, petersburg)
                enterLimit(kilometer = 211)
                awaitDisplayed(R.id.fb_add_limitations_chet)
                onView(withText(R.string.warning_choose_section)).check(doesNotExist())
                assertBindings(app, petersburg, 211 to 1)

                selectRoute(scenario, app, neryungri)
                enterLimit(kilometer = 17)
                awaitDisplayed(R.id.fb_add_limitations_chet)
                onView(withText(R.string.warning_choose_section)).check(doesNotExist())
                assertBindings(app, neryungri, 17 to 1)
            }
        } finally {
            val limits = MyDbManagerLimitations(app)
            limits.openDb()
            try {
                val ids = imported.mapNotNull { it.id }.toSet()
                limits.readDbDataLimitationsChet()
                    .filter { it.warningRoute?.routeId in ids }
                    .forEach { limits.deleteDbDataLimitationsChet(it.idChet) }
            } finally {
                limits.closeDb()
            }
            for (track in imported) {
                dao.deleteTrack(track)
                LongTrack.fileFor(app.filesDir, track.geoPoints)?.delete()
            }
        }
    }

    @Test
    fun savesLimitsEnteredInTheFormAcrossMileageDiscontinuities() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val imported = mutableListOf<TrackItemChet>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                awaitDisplayed(R.id.fStartStop)
                data class Crossing(
                    val file: String, val from: Pair<Int, Int>, val to: Pair<Int, Int>,
                    val odd: Boolean, val fromSection: Int = 0,
                )
                for ((file, main, branch, towardBranchIsOdd, fromSection) in listOf(
                    Crossing("Борзя-Краснокаменск", 127 to 2, 1 to 1, false, 1),
                    Crossing("Борзя-Приаргунск", 6583 to 6, 1 to 1, false),
                    Crossing("Сковородино-Нерюнги", 7278 to 3, 1 to 1, true),
                    Crossing("moscow-st-petersburg", 205 to 1, 210 to 10, false),
                )) {
                    val track = GZIPInputStream(app.assets.open("route_catalog/$file.routepack"))
                        .bufferedReader().use { LongTrack.import(app.filesDir, it) {} }
                    dao.insertTrack(track.copy(fromCatalog = true))
                    val savedTrack = dao.getAllTracks().first().single { it.geoPoints == track.geoPoints }
                    imported.add(savedTrack)
                    val routeFile = checkNotNull(LongTrack.fileFor(app.filesDir, savedTrack.geoPoints))
                    val distances = LongTrack.read(routeFile).warningDistances {}
                    for (towardBranch in listOf(true, false)) {
                        val odd = if (towardBranch) towardBranchIsOdd else !towardBranchIsOdd
                        val start = if (towardBranch) main else branch
                        val finish = if (towardBranch) branch else main
                        val section = if (towardBranch) fromSection else fromSection + 1
                        val endSection = if (towardBranch) fromSection + 1 else fromSection
                        val case = "${savedTrack.title}, ${if (odd) "нечётное" else "чётное"}: $start → $finish"
                        val options = distances.rangeSections(
                            WarningAddress(start.first, start.second),
                            WarningAddress(finish.first, finish.second),
                            distances.reverseFor(odd),
                        )
                        assertEquals(case, listOf(section to endSection), options.map { it.start to it.finish })
                        Log.i("WarningRouteEditorTest", "Entering $case")
                        selectRoute(scenario, app, savedTrack, odd)
                        enterLimit(start.first, start.second, finish.first, finish.second, odd)
                        awaitDisplayed(addButton(odd))
                        onView(withText(R.string.warning_choose_section)).check(doesNotExist())
                        val manager = MyDbManagerLimitations(app)
                        manager.openDb()
                        try {
                            val routeId = checkNotNull(savedTrack.id)
                            val expected = WarningRouteBinding(routeId, section, endSection)
                            if (odd) {
                                val limit = manager.readDbDataLimitationsNechet().single { it.warningRoute?.routeId == routeId }
                                assertEquals(start, limit.startNechet to limit.picketStartNechet)
                                assertEquals(finish, limit.finishNechet to limit.picketFinishNechet)
                                assertEquals(25, limit.speedNechet)
                                assertEquals(expected, limit.warningRoute)
                            } else {
                                val limit = manager.readDbDataLimitationsChet().single { it.warningRoute?.routeId == routeId }
                                assertEquals(start, limit.startChet to limit.picketStartChet)
                                assertEquals(finish, limit.finishChet to limit.picketFinishChet)
                                assertEquals(25, limit.speedChet)
                                assertEquals(expected, limit.warningRoute)
                            }
                        } finally {
                            manager.closeDb()
                        }
                        Log.i("WarningRouteEditorTest", "Saved $case")
                    }
                }
            }
        } finally {
            val ids = imported.mapNotNull { it.id }.toSet()
            val limits = MyDbManagerLimitations(app)
            limits.openDb()
            try {
                limits.readDbDataLimitationsChet().filter { it.warningRoute?.routeId in ids }
                    .forEach { limits.deleteDbDataLimitationsChet(it.idChet) }
                limits.readDbDataLimitationsNechet().filter { it.warningRoute?.routeId in ids }
                    .forEach { limits.deleteDbDataLimitationsNechet(it.idNechet) }
            } finally {
                limits.closeDb()
            }
            for (track in imported) {
                dao.deleteTrack(track)
                LongTrack.fileFor(app.filesDir, track.geoPoints)?.delete()
            }
        }
    }

    private fun addButton(odd: Boolean) =
        if (odd) R.id.fb_add_limitations_nechet else R.id.fb_add_limitations_chet

    private fun selectRoute(
        scenario: ActivityScenario<MainActivity>,
        app: MainApp,
        route: TrackItemChet,
        odd: Boolean = false,
    ) {
        scenario.onActivity { activity ->
            val editor = if (odd) LimitationsNechetFragment.newInstance() else LimitationsChetFragment.newInstance()
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.frame_layout, editor)
                .commitNow()
            ViewModelProvider(activity, MainViewModel.ViewModelFactory(app.database))[MainViewModel::class.java]
                .currentTrack.value = route
        }
        awaitDisplayed(addButton(odd))
    }

    private fun enterLimit(
        kilometer: Int,
        picket: Int = 1,
        finishKilometer: Int = kilometer,
        finishPicket: Int = picket,
        odd: Boolean = false,
    ) {
        onView(withId(addButton(odd))).perform(click())
        val ids = if (odd) listOf(
            R.id.ed_start_limitations_nechet, R.id.ed_pk_start_limitations_nechet,
            R.id.ed_finish_limitations_nechet, R.id.ed_pk_finish_limitations_nechet,
            R.id.ed_speed_limitations_nechet,
        ) else listOf(
            R.id.ed_start_limitations_chet, R.id.ed_pk_start_limitations_chet,
            R.id.ed_finish_limitations_chet, R.id.ed_pk_finish_limitations_chet,
            R.id.ed_speed_limitations_chet,
        )
        val values = listOf(kilometer, picket, finishKilometer, finishPicket, 25)
        for ((id, value) in ids.zip(values)) {
            onView(withId(id)).perform(replaceText(value.toString()), closeSoftKeyboard())
        }
        val save = if (odd) R.id.fb_save_limitations_nechet else R.id.fb_save_limitations_chet
        onView(withId(save)).perform(click())
    }

    private suspend fun assertBindings(app: MainApp, track: TrackItemChet, vararg expected: Pair<Int, Int>) {
        val manager = MyDbManagerLimitations(app)
        manager.openDb()
        try {
            val actual = manager.readDbDataLimitationsChet()
                .filter { it.warningRoute?.routeId == track.id }
                .map { it.startChet to it.warningRoute?.section }
            assertEquals(expected.toSet(), actual.toSet())
        } finally {
            manager.closeDb()
        }
    }

    private fun awaitDisplayed(id: Int) = awaitDisplayed { onView(withId(id)).check(matches(isDisplayed())) }

    private fun awaitDisplayed(text: String) = awaitDisplayed { onView(withText(text)).check(matches(isDisplayed())) }

    private fun awaitDisplayed(check: () -> Unit) {
        val deadline = SystemClock.uptimeMillis() + 20_000
        while (true) {
            try {
                check()
                return
            } catch (e: NoMatchingViewException) {
                if (SystemClock.uptimeMillis() >= deadline) throw e
            } catch (e: AssertionError) {
                if (SystemClock.uptimeMillis() >= deadline) throw e
            }
            SystemClock.sleep(100)
        }
    }
}
