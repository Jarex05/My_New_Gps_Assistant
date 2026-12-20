package com.mikhail_ryumkin_r.my_gps_assistant

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.OrientationHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.NoMatchingViewException
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.db.WarningRouteBinding
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.Du61LimitImport
import com.mikhail_ryumkin_r.my_gps_assistant.db.limitation.MyDbManagerLimitations
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Limit
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.chet.limitation.LimitationsChetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.nechet.limitation.LimitationsNechetFragment
import com.mikhail_ryumkin_r.my_gps_assistant.fragments.warningRouteLabel
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.WarningAddress
import com.mikhail_ryumkin_r.my_gps_assistant.mainViewModels.MainViewModel
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.hamcrest.Matchers.allOf
import org.junit.Test
import org.junit.runner.RunWith
import java.util.zip.GZIPInputStream

@RunWith(AndroidJUnit4::class)
class WarningRouteEditorTest {
    @Test
    fun changingToCustomRouteWithCatalogLikeTitleKeepsEnteredAddressAndSaves() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val firstTitle = "Тест маршрута А"
        val secondTitle = "СКОВОРОДИНО — НЕРЮНГИ"
        dao.insertTrack(TrackItemChet(null, firstTitle, "0", ""))
        dao.insertTrack(TrackItemChet(null, secondTitle, "0", ""))
        val tracks = dao.getAllTracks().first()
        val first = tracks.single { it.title == firstTitle }
        val second = tracks.single { it.title == secondTitle }
        val ids = setOf(first.id, second.id)
        val manager = MyDbManagerLimitations(app)
        try {
            manager.openDb()
            try {
                val route = WarningRouteBinding(checkNotNull(first.id), null)
                for (km in 1..17) {
                    manager.insertToDbLimitationsChet(km, 1, km, 2, 40, 0, route)
                }
            } finally {
                manager.closeDb()
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                awaitDisplayed(R.id.fStartStop)
                selectRoute(scenario, app, first)
                onView(withId(addButton(odd = false))).perform(click())
                val fields = listOf(
                    R.id.ed_start_limitations_chet to "9",
                    R.id.ed_pk_start_limitations_chet to "1",
                    R.id.ed_finish_limitations_chet to "9",
                    R.id.ed_pk_finish_limitations_chet to "2",
                    R.id.ed_speed_limitations_chet to "40",
                )
                for ((id, value) in fields) {
                    onView(withId(id)).perform(replaceText(value), closeSoftKeyboard())
                }
                val selector = onView(withId(R.id.warning_editor_route_button))
                awaitDisplayed { selector.check(matches(isEnabled())) }
                selector.perform(click())
                onView(withText(secondTitle)).perform(click())
                for ((id, value) in fields) onView(withId(id)).check(matches(withText(value)))
                onView(withId(R.id.fb_save_limitations_chet)).perform(click())
                awaitDisplayed(addButton(odd = false))
                awaitDisplayed {
                    selector.check(matches(withText(app.getString(R.string.warning_editor_current_route, secondTitle))))
                }
                val card = onView(allOf(withId(R.id.id_item_layout_limitations_Chet),
                    hasDescendant(allOf(withId(R.id.warning_route_label), withText(secondTitle)))))
                fun checkCentered() = awaitDisplayed {
                    card.check { view, missing ->
                        if (missing != null) throw missing
                        val item = checkNotNull(view)
                        val parent = item.parent as RecyclerView
                        val bounds = OrientationHelper.createVerticalHelper(checkNotNull(parent.layoutManager))
                        val viewportCenter = (bounds.startAfterPadding + bounds.endAfterPadding) / 2
                        val cardCenter = (bounds.getDecoratedStart(item) + bounds.getDecoratedEnd(item)) / 2
                        assertTrue(kotlin.math.abs(viewportCenter - cardCenter) <= 8)
                    }
                }
                checkCentered()
                card.perform(click())
                onView(withId(R.id.ed_update_speed_limitations_chet)).perform(replaceText("25"), closeSoftKeyboard())
                onView(withId(R.id.fb_update_save_limitations_chet)).perform(click())
                checkCentered()
                manager.openDb()
                try {
                    val saved = manager.readDbDataLimitationsChet().single { it.warningRoute?.routeId == second.id }
                    assertEquals(WarningRouteBinding(checkNotNull(second.id), null), saved.warningRoute)
                    assertEquals(9, saved.startChet)
                    assertEquals(2, saved.picketFinishChet)
                    assertEquals(25, saved.speedChet)
                } finally {
                    manager.closeDb()
                }
            }
        } finally {
            manager.openDb()
            try {
                manager.readDbDataLimitationsChet().filter { it.warningRoute?.routeId in ids }
                    .forEach { manager.deleteDbDataLimitationsChet(it.idChet) }
            } finally {
                manager.closeDb()
            }
            dao.deleteTrack(first)
            dao.deleteTrack(second)
        }
    }

    @Test
    fun labelsDistinguishTheSameAddressOnDifferentLinesAndSections() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val firstLine = "Борзя — Краснокаменск"
        val secondLine = "Борзя — Приаргунск"
        assertEquals("$firstLine\nХаранор — Урулюнгуй",
            context.warningRouteLabel(WarningRouteBinding(7, 1), firstLine))
        assertEquals("$firstLine\nУрулюнгуй — Краснокаменск",
            context.warningRouteLabel(WarningRouteBinding(7, 2), firstLine))
        assertEquals("$secondLine\nХаранор — Приаргунск",
            context.warningRouteLabel(WarningRouteBinding(8, 1), secondLine))
        assertEquals("$firstLine\nНачало — Харанор — Урулюнгуй\nКонец — Урулюнгуй — Краснокаменск",
            context.warningRouteLabel(WarningRouteBinding(7, 1, 2), firstLine))
        assertEquals(context.getString(R.string.warning_list_no_route), context.warningRouteLabel(null, null))
        assertEquals(context.getString(R.string.warning_list_missing_route, 7),
            context.warningRouteLabel(WarningRouteBinding(7, null), null))
        val routeOnly = WarningRouteBinding(7, null)
        assertEquals("Ожидание загрузки маршрута\n$firstLine", context.warningRouteLabel(routeOnly, null, firstLine))
        assertEquals(firstLine, context.warningRouteLabel(routeOnly, firstLine))
    }

    @Test
    fun editingImportedBoundariesAsksForSectionAndChangingSpeedKeepsIt() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as MainApp
        val dao = app.database.getDao()
        val track = GZIPInputStream(app.assets.open("route_catalog/Борзя-Краснокаменск.routepack"))
            .bufferedReader().use { LongTrack.import(app.filesDir, it) {} }
        dao.insertTrack(track.copy(fromCatalog = true))
        val saved = dao.getAllTracks().first().single { it.geoPoints == track.geoPoints }
        val routeId = checkNotNull(saved.id)
        val manager = MyDbManagerLimitations(app)
        try {
            val point = Du61Point(19, 1)
            for (direction in Du61Direction.entries) {
                manager.insertDu61(direction, listOf(Du61LimitImport(Du61Limit(point, point, 40))), routeId = routeId)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                awaitDisplayed(R.id.fStartStop)
                for (odd in listOf(false, true)) {
                    selectRoute(scenario, app, saved, odd)
                    val startItem = if (odd) R.id.km_start_item_limitations_Nechet else R.id.km_start_item_limitations_Chet
                    val start = if (odd) R.id.ed_update_start_limitations_nechet else R.id.ed_update_start_limitations_chet
                    val finish = if (odd) R.id.ed_update_finish_limitations_nechet else R.id.ed_update_finish_limitations_chet
                    val speed = if (odd) R.id.ed_update_speed_limitations_nechet else R.id.ed_update_speed_limitations_chet
                    val save = if (odd) R.id.fb_update_save_limitations_nechet else R.id.fb_update_save_limitations_chet
                    awaitDisplayed { onView(allOf(withId(startItem), withText("19"))).check(matches(isDisplayed())) }
                    awaitDisplayed {
                        onView(allOf(withId(R.id.warning_route_label), withText(saved.title))).check(matches(isDisplayed()))
                    }
                    onView(allOf(withId(startItem), withText("19"))).perform(click())
                    onView(withId(start)).perform(replaceText("1"), closeSoftKeyboard())
                    onView(withId(finish)).perform(replaceText("1"), closeSoftKeyboard())
                    onView(withId(save)).perform(click())
                    awaitDisplayed("Урулюнгуй — Краснокаменск")
                    onView(withText("Харанор — Урулюнгуй")).check(matches(isDisplayed()))
                    val selectedSection = if (odd) 1 else 2
                    onView(withText(if (odd) "Харанор — Урулюнгуй" else "Урулюнгуй — Краснокаменск")).perform(click())
                    awaitDisplayed(addButton(odd))
                    awaitDisplayed { onView(allOf(withId(startItem), withText("1"))).check(matches(isDisplayed())) }
                    onView(allOf(withId(startItem), withText("1"))).perform(click())
                    onView(withId(speed)).perform(replaceText("50"), closeSoftKeyboard())
                    onView(withId(save)).perform(click())
                    awaitDisplayed(addButton(odd))
                    onView(withText(R.string.warning_choose_section)).check(doesNotExist())
                    manager.openDb()
                    try {
                        val actual = if (odd) {
                            val row = manager.readDbDataLimitationsNechet().single { it.warningRoute?.routeId == routeId }
                            Triple(row.startNechet, row.speedNechet, row.warningRoute)
                        } else {
                            val row = manager.readDbDataLimitationsChet().single { it.warningRoute?.routeId == routeId }
                            Triple(row.startChet, row.speedChet, row.warningRoute)
                        }
                        assertEquals(Triple(1, 50, WarningRouteBinding(routeId, selectedSection, selectedSection)), actual)
                    } finally {
                        manager.closeDb()
                    }
                }
            }
        } finally {
            manager.openDb()
            try {
                manager.readDbDataLimitationsChet().filter { it.warningRoute?.routeId == routeId }
                    .forEach { manager.deleteDbDataLimitationsChet(it.idChet) }
                manager.readDbDataLimitationsNechet().filter { it.warningRoute?.routeId == routeId }
                    .forEach { manager.deleteDbDataLimitationsNechet(it.idNechet) }
            } finally {
                manager.closeDb()
            }
            dao.deleteTrack(saved)
            LongTrack.fileFor(app.filesDir, saved.geoPoints)?.delete()
        }
    }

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
        val selector = onView(withId(R.id.warning_editor_route_button))
        awaitDisplayed { selector.check(matches(isEnabled())) }
        val expected = app.getString(R.string.warning_editor_current_route, route.title)
        try {
            selector.check(matches(withText(expected)))
        } catch (_: AssertionError) {
            selector.perform(click())
            onView(withText(route.title)).perform(click())
            selector.check(matches(withText(expected)))
        }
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
