package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFilePoint
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import com.mikhail_ryumkin_r.my_gps_assistant.utils.routeGeometryDistance
import com.mikhail_ryumkin_r.my_gps_assistant.utils.trainRouteDisplay
import java.io.File
import java.io.StringReader
import java.util.zip.GZIPInputStream
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrainRouteGeometryTest {
    @get:Rule val folder = TemporaryFolder()
    private val route = listOf(
        TrackFilePoint(0.0, 0.0, 200.0),
        TrackFilePoint(0.0, 0.001, 300.0),
        TrackFilePoint(0.001, 0.001, 400.0),
        TrackFilePoint(0.001, 0.002, 500.0),
    )

    @Test
    fun followsTheBendInBothDirectionsWithEitherFileOrder() {
        for (points in listOf(route, route.reversed())) {
            val near = points.indexOf(route[2])
            val even = trainRouteDisplay(points.size, points::get, near, 0.0008, 0.001, false, 130f).points
            assertEquals(0.0008, even.first().latitude, 1e-10)
            assertEquals(route[1], even[1])
            assertEquals(130.0, lengthOf(even), 0.1)
            val odd = trainRouteDisplay(points.size, points::get, near, 0.0008, 0.001, true, 150f).points
            assertEquals(route[2], odd[1])
            assertEquals(route.last(), odd.last())
        }
    }

    @Test
    fun stopsAtTheRecordedRouteBoundaryAndHidesZeroLength() {
        val clipped = trainRouteDisplay(route.size, route::get, 1, 0.0, 0.001, false, 1500f).points
        assertEquals(route.first(), clipped.last())
        assertTrue(trainRouteDisplay(route.size, route::get, 1, 0.0, 0.001, false, 0f).points.isEmpty())
    }

    @Test
    fun cursorFacesTheNextSegmentAtASharpBendEvenWithoutATail() {
        for (points in listOf(route, route.reversed())) {
            val bend = points.indexOf(route[2])
            val even = trainRouteDisplay(points.size, points::get, bend, 0.001, 0.001, false, 0f)
            val odd = trainRouteDisplay(points.size, points::get, bend, 0.001, 0.001, true, 0f)
            assertEquals(90f, even.forwardBearing!!, 0.01f)
            assertEquals(180f, odd.forwardBearing!!, 0.01f)
        }
    }

    @Test
    fun cursorKeepsFacingForwardAtTheEndOfTrack() {
        val even = trainRouteDisplay(route.size, route::get, route.lastIndex, 0.001, 0.002, false, 50f)
        val odd = trainRouteDisplay(route.size, route::get, 0, 0.0, 0.0, true, 50f)
        assertEquals(90f, even.forwardBearing!!, 0.01f)
        assertEquals(270f, odd.forwardBearing!!, 0.01f)
    }

    @Test
    fun extractsTailAcrossIndexedBlocksWithoutChangingMatchedMileage() {
        val input = "gps_tracker#Путь#4#" +
            "0,0,500/".repeat(1023) + "0,0.001,700/0.001,0.001,900/0.002,0.001,1100/"
        val track = LongTrack.import(folder.root, StringReader(input)) {}
        val indexed = LongTrack.read(checkNotNull(LongTrack.fileFor(folder.root, track.geoPoints)))
        val gps = TrackFilePoint(0.001, 0.001, 0.0)
        val nearest = indexed.matchPosition(gps.latitude, gps.longitude, { lat, lon ->
            routeGeometryDistance(gps, TrackFilePoint(lat, lon, 0.0)).toFloat()
        }, false, 150f)!!
        assertEquals(900f, nearest.distance, 0f)
        assertEquals(700.0, nearest.train.points[1].distance, 0.0)
        assertEquals(150.0, lengthOf(nearest.train.points), 0.1)
    }

    @Test
    fun borzyaCursorAndTailKeepDirectionAcrossEveryReset() {
        for (name in listOf("Борзя-Краснокаменск", "Борзя-Приаргунск")) {
            val relative = "src/main/assets/route_catalog/$name.routepack"
            val file = File(relative).takeIf { it.isFile } ?: File("app/$relative")
            val raw = GZIPInputStream(file.inputStream()).bufferedReader().use { it.readText() }
            val track = LongTrack.import(folder.root, StringReader(raw)) {}
            val indexed = LongTrack.read(checkNotNull(LongTrack.fileFor(folder.root, track.geoPoints)))
            val distances = indexed.warningDistances {}
            val points = raw.substringAfterLast('#').splitToSequence('/').filter { it.isNotBlank() }
                .map(TrackFileFormat::parsePoint).toList()
            val resets = (1..points.lastIndex).filter { points[it].distance < points[it - 1].distance }
            assertEquals(if (name == "Борзя-Краснокаменск") 2 else 1, resets.size)
            for (reset in resets) for (index in listOf(reset - 250, reset, reset + 250)) {
                val gps = points[index]
                for (odd in listOf(false, true)) {
                    val match = indexed.matchPosition(gps.latitude, gps.longitude, { lat, lon ->
                        routeGeometryDistance(gps, TrackFilePoint(lat, lon, 0.0)).toFloat()
                    }, odd, 71 * 14f, warningDistances = distances)!!
                    val label = "$name index=$index odd=$odd"
                    assertEquals(label, gps.distance, match.distance.toDouble(), 0.0)
                    val line = match.train.points
                    assertEquals(label, 994.0, lengthOf(line), 0.1)
                    val step = if (odd) -1 else 1
                    assertTrue(label, points[index - step * 100] in line)
                    assertTrue(label, points[index + step * 100] !in line)
                    val ahead = points[index + step * 10]
                    val bearing = Math.toRadians(match.train.forwardBearing!!.toDouble())
                    val east = (ahead.longitude - gps.longitude) * cos(Math.toRadians(gps.latitude))
                    val north = ahead.latitude - gps.latitude
                    assertTrue(label, east * sin(bearing) + north * cos(bearing) > 0)
                }
            }
        }
    }

    private fun lengthOf(points: List<TrackFilePoint>) =
        points.zipWithNext().sumOf { (a, b) -> routeGeometryDistance(a, b) }
}
