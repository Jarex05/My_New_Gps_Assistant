package com.mikhail_ryumkin_r.my_gps_assistant

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.MainDb
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageBackupRoute
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import com.mikhail_ryumkin_r.my_gps_assistant.utils.RouteCatalog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.RouteImportResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RouteReimportTest {
    @Test
    fun onlyExactBundledCatalogTitlesAreReservedForRecordedTracks() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val routes = RouteCatalog.read(assets)
        assertTrue(routes.isNotEmpty())
        for (route in routes) {
            assertTrue(RouteCatalog.containsTitle(assets, route.title))
            assertFalse(RouteCatalog.containsTitle(assets, "${route.title} — моя запись"))
        }
        assertFalse(RouteCatalog.containsTitle(assets, "Москва - Владивосток"))
    }

    @Test
    fun catalogImportBlocksConcurrentDuplicatesAndRestoresIdAfterRemoval() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MainDb::class.java).build()
        try {
            val dao = db.getDao()
            val custom = TrackItemChet(null, "Москва — Владивосток", "1",
                "50.0, 120.0, 1.0 / 50.1, 120.1, 1000.0 / ")
            val catalog = custom.copy(fromCatalog = true)
            val digest = MileageBackupRoute.forTrack(context.filesDir, catalog) {}.pointsDigest
            dao.insertTrack(custom)
            assertFalse(dao.hasCatalogRoute(catalog.title))
            assertTrue(dao.observeCatalogTitles().first().isEmpty())

            val outcomes = List(2) { async { dao.importCatalogTrack(catalog, digest) } }.awaitAll()
            assertEquals(1, outcomes.count { it == RouteImportResult.ADDED })
            assertEquals(1, outcomes.count { it == RouteImportResult.ALREADY_ADDED })
            val routes = dao.getAllTracks().first()
            assertEquals(2, routes.size)
            val saved = routes.single { it.fromCatalog }
            assertEquals(listOf(catalog.title), dao.observeCatalogTitles().first())

            dao.removeTrack(saved, digest)
            assertFalse(dao.hasCatalogRoute(catalog.title))
            assertTrue(dao.observeCatalogTitles().first().isEmpty())
            assertEquals(RouteImportResult.RESTORED, dao.importCatalogTrack(catalog, digest))
            assertEquals(saved.id, dao.getAllTracks().first().single { it.fromCatalog }.id)
            assertEquals(RouteImportResult.ALREADY_ADDED, dao.importCatalogTrack(catalog, digest))
            assertEquals(2, dao.getAllTracks().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun onlyTheSameMapAndOriginRestoreTheRemovedRouteId() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = File(context.cacheDir, "route-reimport-${UUID.randomUUID()}")
        val db = Room.inMemoryDatabaseBuilder(context, MainDb::class.java).build()
        try {
            val dao = db.getDao()
            val recorded = TrackItemChet(null, "Сковородино — Нерюнгри", "1",
                "50.0, 120.0, 1.0 / 50.1, 120.1, 1000.0 / ")
            fun pack(track: TrackItemChet) = LongTrack.import(files, TrackFileFormat.encode(track).reader()) {}
                .copy(fromCatalog = track.fromCatalog)
            fun digest(track: TrackItemChet) = MileageBackupRoute.forTrack(files, track) {}.pointsDigest

            val original = pack(recorded.copy(fromCatalog = true))
            dao.insertTrack(original)
            val saved = dao.getAllTracks().first().single()
            val id = checkNotNull(saved.id)
            dao.removeTrack(saved, digest(saved))
            assertNull(dao.getTrack(id))
            assertEquals(saved.title, dao.removedRouteTitle(id))

            val differentMap = pack(recorded.copy(fromCatalog = true,
                geoPoints = recorded.geoPoints.replace("1000.0", "999.0")))
            assertFalse(dao.importTrack(differentMap, digest(differentMap)))
            assertTrue(checkNotNull(dao.getAllTracks().first().single().id) > id)
            assertFalse(dao.importTrack(recorded, digest(recorded)))
            assertNull(dao.getTrack(id))

            val restored = pack(recorded.copy(fromCatalog = true))
            assertTrue(dao.importTrack(restored, digest(restored)))
            assertEquals(restored.copy(id = id), dao.getTrack(id))
            assertNull(dao.removedRouteTitle(id))

            val savedCustom = dao.getAllTracks().first().single { !it.fromCatalog }
            val customId = checkNotNull(savedCustom.id)
            dao.removeTrack(savedCustom, digest(savedCustom))
            val importedCustom = pack(recorded)
            assertTrue(dao.importTrack(importedCustom, digest(importedCustom)))
            assertEquals(importedCustom.copy(id = customId), dao.getTrack(customId))
        } finally {
            db.close()
            files.deleteRecursively()
        }
    }
}
