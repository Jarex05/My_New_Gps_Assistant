package com.mikhail_ryumkin_r.my_gps_assistant

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.Du61ImportFragment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class Du61RouteChooserTest {
    @Test
    fun multipleRoutesShowAChoiceBeforeOpeningThePdfPicker(): Unit = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val titles = List(2) { "ДУ-61 контрольный маршрут ${UUID.randomUUID()}" }
        val created = mutableListOf<TrackItemChet>()
        try {
            for (title in titles) {
                dao.insertTrack(TrackItemChet(null, title, "0", ""))
                created += dao.getAllTracks().first().single { it.title == title }
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.beginTransaction()
                        .replace(R.id.frame_layout, Du61ImportFragment()).commitNow()
                }
                onView(withId(R.id.selectPdf)).perform(click())
                awaitDisplayed(R.string.du61_choose_import_route)
                titles.forEach { onView(withText(it)).check(matches(isDisplayed())) }
                onView(withText(android.R.string.cancel)).perform(click())
                onView(withId(R.id.selectPdf)).check(matches(isDisplayed()))
            }
        } finally {
            for (track in created) dao.deleteTrack(track)
        }
    }

    private fun awaitDisplayed(text: Int) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (true) {
            try {
                onView(withText(text)).check(matches(isDisplayed()))
                return
            } catch (e: androidx.test.espresso.NoMatchingViewException) {
                if (SystemClock.uptimeMillis() >= deadline) throw e
                SystemClock.sleep(50)
            }
        }
    }
}
