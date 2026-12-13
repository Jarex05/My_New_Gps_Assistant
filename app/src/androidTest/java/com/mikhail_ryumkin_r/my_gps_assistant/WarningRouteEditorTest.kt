package com.mikhail_ryumkin_r.my_gps_assistant

import android.os.SystemClock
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
            for (file in listOf("Харанор-Краснокаменск", "moscow-st-petersburg", "Сковородино-Нерюнги")) {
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
                assertBindings(app, krasnokamensk, 9 to 1)

                enterLimit(kilometer = 17)
                awaitDisplayed(R.id.fb_add_limitations_chet)
                onView(withText(R.string.warning_choose_section)).check(doesNotExist())
                assertBindings(app, krasnokamensk, 9 to 1, 17 to 0)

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

    private fun selectRoute(scenario: ActivityScenario<MainActivity>, app: MainApp, route: TrackItemChet) {
        scenario.onActivity { activity ->
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.frame_layout, LimitationsChetFragment.newInstance())
                .commitNow()
            ViewModelProvider(activity, MainViewModel.ViewModelFactory(app.database))[MainViewModel::class.java]
                .currentTrack.value = route
        }
        awaitDisplayed(R.id.fb_add_limitations_chet)
    }

    private fun enterLimit(kilometer: Int) {
        onView(withId(R.id.fb_add_limitations_chet)).perform(click())
        val fields = mapOf(
            R.id.ed_start_limitations_chet to kilometer.toString(),
            R.id.ed_pk_start_limitations_chet to "1",
            R.id.ed_finish_limitations_chet to kilometer.toString(),
            R.id.ed_pk_finish_limitations_chet to "1",
            R.id.ed_speed_limitations_chet to "25",
        )
        for ((id, text) in fields) onView(withId(id)).perform(replaceText(text), closeSoftKeyboard())
        onView(withId(R.id.fb_save_limitations_chet)).perform(click())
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
