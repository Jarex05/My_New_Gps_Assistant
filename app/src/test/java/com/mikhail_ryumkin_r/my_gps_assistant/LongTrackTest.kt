package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import java.io.StringReader
import java.io.StringWriter
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LongTrackTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun keepsIrregularMileageAndExportsExistingFormat() {
        val input = "\uFEFFgps_tracker#Путь #1 / #2#9.500#55.0,37.0,5/55.1,37.0,16/55.2,37.0,25"
        val track = LongTrack.import(folder.root, StringReader(input)) {}
        val indexed = LongTrack.read(checkNotNull(LongTrack.fileFor(folder.root, track.geoPoints)))
        assertEquals("Путь #1 / #2", track.title)
        assertEquals(listOf(5.0, 16.0, 25.0), indexed.mapLines(54.0, 56.0, 36.0, 38.0, 0.0) {}
            .single().map { it.distance })
        val export = StringWriter()
        indexed.write(track, export) {}
        val restored = TrackFileFormat.read(StringReader(export.toString()))
        assertEquals(track.title, restored.title)
        assertEquals(track.distance, restored.distance)
        assertEquals("55.0, 37.0, 5.0 / 55.1, 37.0, 16.0 / 55.2, 37.0, 25.0 / ", restored.geoPoints)
    }

    @Test
    fun scansOnlyNearbyBlocksIncludingAcrossAntimeridian() {
        val input = "gps_tracker#Длинный#4#" +
            "55.1,40.0,5/".repeat(1024) + "0.0,179.999,75/"
        val track = LongTrack.import(folder.root, StringReader(input)) {}
        val indexed = LongTrack.read(checkNotNull(LongTrack.fileFor(folder.root, track.geoPoints)))
        val distance = indexed.nearestDistance(0.0, -179.999) { lat, lon ->
            assertEquals(0.0, lat, 0.0)
            assertEquals(179.999, lon, 0.0)
            225f
        }
        assertEquals(75f, distance)
        assertNull(indexed.nearestDistance(0.0, 0.0) { _, _ -> error("Distant block was scanned") })
    }

    @Test
    fun rematchesTheRouteAfterAnOffRouteGpsFix() {
        val source = "gps_tracker#Путь#1#55.0,37.0,100/55.001,37.0,200/55.002,37.0,300/"
        val track = LongTrack.import(folder.root, StringReader(source)) {}
        val indexed = LongTrack.read(checkNotNull(LongTrack.fileFor(folder.root, track.geoPoints)))
        fun fix(latitude: Double) = indexed.matchPosition(
            latitude, 37.0, { lat, _ -> (kotlin.math.abs(latitude - lat) * 111_000).toFloat() },
            oddDirection = false, trainLengthMeters = 0f,
        )
        assertEquals(100f, fix(55.0)?.distance)
        assertNull(fix(55.05))
        assertEquals(300f, fix(55.002)?.distance)
    }

    @Test
    fun keepsVisibleBendsAndDoesNotJoinSeparatedPieces() {
        val input = "gps_tracker#Путь#4#" +
            "55.1,37.0,1/55.12,37.025,2/" + "55.11,37.03,3/".repeat(1022) +
            "56.0,39.0,4/".repeat(1024) + "55.14,37.02,5/55.16,37.05,6/"
        val track = LongTrack.import(folder.root, StringReader(input)) {}
        val indexed = LongTrack.read(checkNotNull(LongTrack.fileFor(folder.root, track.geoPoints)))
        val lines = indexed.mapLines(55.0, 55.2, 36.95, 37.08, 0.00005) {}
        assertEquals(2, lines.size)
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), lines[0].map { it.distance })
        assertEquals(listOf(4.0, 5.0, 6.0), lines[1].map { it.distance })
    }

    @Test
    fun removesIncompleteFiles() {
        val bad = "gps_tracker#Путь#4#55.0,37.0,5/91.0,37.0,25/"
        assertThrows(IllegalArgumentException::class.java) {
            LongTrack.import(folder.root, StringReader(bad)) {}
        }
        assertThrows(CancellationException::class.java) {
            LongTrack.import(folder.root, StringReader("gps_tracker#Путь#4#55.0,37.0,5/")) {
                throw CancellationException()
            }
        }
        assertTrue(folder.root.resolve("long-tracks").listFiles().orEmpty().isEmpty())
    }
}
