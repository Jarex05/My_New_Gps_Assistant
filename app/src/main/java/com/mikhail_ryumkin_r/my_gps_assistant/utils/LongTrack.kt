package com.mikhail_ryumkin_r.my_gps_assistant.utils

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteWarningDistance
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.io.Reader
import java.io.Writer
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos

/** # Кодекс: В базе хранится ссылка, а во внутреннем файле — точки и границы каждого блока. */
internal class LongTrack private constructor(
    private val file: File,
    private val pointCount: Int,
    private val blocks: List<Bounds>,
) {
    fun nearestDistance(
        latitude: Double,
        longitude: Double,
        distanceTo: (Double, Double) -> Float,
    ): Float? = matchPosition(latitude, longitude, distanceTo, false, 0f)?.distance

    fun matchPosition(
        latitude: Double,
        longitude: Double,
        distanceTo: (Double, Double) -> Float,
        oddDirection: Boolean,
        trainLengthMeters: Float,
        warningDistances: RouteWarningDistance? = null,
    ): RoutePosition? {
        // # Кодекс: Берём границы с запасом, чтобы искать точки в том же радиусе 2 км, что и у обычных маршрутов.
        val latitudeRadius = 0.02
        val extremeLatitude = (abs(latitude) + latitudeRadius).coerceAtMost(90.0)
        val longitudeRadius = (latitudeRadius / cos(Math.toRadians(extremeLatitude))).coerceAtMost(180.0)
        var best = 2000f
        var distance = 0f
        var nearestIndex = -1
        RandomAccessFile(file, "r").use { input ->
            val bytes = ByteArray(BLOCK_POINTS * POINT_BYTES)
            blocks.forEachIndexed { index, bounds ->
                if (!bounds.intersects(latitude, longitude, latitudeRadius, longitudeRadius)) return@forEachIndexed
                val count = minOf(BLOCK_POINTS, pointCount - index * BLOCK_POINTS)
                input.seek(offset(index.toLong() * BLOCK_POINTS))
                input.readFully(bytes, 0, count * POINT_BYTES)
                val buffer = ByteBuffer.wrap(bytes)
                repeat(count) { pointInBlock ->
                    val lat = buffer.double
                    val lon = buffer.double
                    val meter = buffer.double
                    val metersAway = distanceTo(lat, lon)
                    if (metersAway < best) {
                        best = metersAway
                        distance = meter.toFloat()
                        nearestIndex = index * BLOCK_POINTS + pointInBlock
                    }
                }
            }
            if (nearestIndex < 0) return null
            // # Кодекс: читаем только блоки вокруг состава, не раскрывая весь файл маршрута.
            var loadedBlock = -1
            val pointAt: (Int) -> TrackFilePoint = { index ->
                val block = index / BLOCK_POINTS
                if (block != loadedBlock) {
                    val start = block * BLOCK_POINTS
                    input.seek(offset(start.toLong()))
                    input.readFully(bytes, 0, minOf(BLOCK_POINTS, pointCount - start) * POINT_BYTES)
                    loadedBlock = block
                }
                val point = ByteBuffer.wrap(bytes, (index % BLOCK_POINTS) * POINT_BYTES, POINT_BYTES)
                TrackFilePoint(point.double, point.double, point.double)
            }
            return RoutePosition(
                distance,
                trainRouteDisplay(
                    pointCount, pointAt, nearestIndex, latitude, longitude, oddDirection, trainLengthMeters,
                    reverseInFile = warningDistances?.reverseFor(oddDirection),
                ),
                nearestIndex,
            )
        }
    }

    fun warningDistances(checkActive: () -> Unit): RouteWarningDistance =
        DataInputStream(file.inputStream().buffered()).use { input ->
            require(input.readInt() == MAGIC && input.readInt() == pointCount)
            RouteWarningDistance.read(pointCount) {
                checkActive()
                TrackFilePoint(input.readDouble(), input.readDouble(), input.readDouble())
            }
        }

    fun mileageRange(): IntRange = RandomAccessFile(file, "r").use { input ->
        input.seek(offset(0) + 2 * Double.SIZE_BYTES)
        val first = input.readDouble().toInt()
        input.seek(offset(pointCount.toLong() - 1) + 2 * Double.SIZE_BYTES)
        val last = input.readDouble().toInt()
        minOf(first, last)..maxOf(first, last)
    }

    fun mapLines(
        south: Double,
        north: Double,
        west: Double,
        east: Double,
        toleranceDegrees: Double,
        checkActive: () -> Unit,
    ): List<List<TrackFilePoint>> {
        val lines = mutableListOf<List<TrackFilePoint>>()
        var line = mutableListOf<TrackFilePoint>()
        var last: TrackFilePoint? = null
        val longitudeScale = cos(Math.toRadians((south + north) / 2))
        val toleranceSquared = toleranceDegrees * toleranceDegrees

        fun add(point: TrackFilePoint) {
            last = point
            val retained = line.lastOrNull()
            if (retained == null) {
                line.add(point)
                return
            }
            val latitude = point.latitude - retained.latitude
            val longitude = Math.IEEEremainder(point.longitude - retained.longitude, 360.0) * longitudeScale
            if (latitude * latitude + longitude * longitude > toleranceSquared) line.add(point)
        }

        fun finish() {
            last?.let { if (line.lastOrNull() != it) line.add(it) }
            if (line.size >= 2) lines.add(line)
            line = mutableListOf()
            last = null
        }

        RandomAccessFile(file, "r").use { input ->
            val bytes = ByteArray(BLOCK_POINTS * POINT_BYTES)
            fun pointAt(index: Long): TrackFilePoint {
                input.seek(offset(index))
                return TrackFilePoint(input.readDouble(), input.readDouble(), input.readDouble())
            }
            blocks.forEachIndexed { index, bounds ->
                checkActive()
                val start = index.toLong() * BLOCK_POINTS
                if (!bounds.intersectsMap(south, north, west, east)) {
                    if (last != null) {
                        add(pointAt(start))
                        finish()
                    }
                    return@forEachIndexed
                }
                if (last == null && index != 0) add(pointAt(start - 1))
                val count = minOf(BLOCK_POINTS, pointCount - index * BLOCK_POINTS)
                input.seek(offset(start))
                input.readFully(bytes, 0, count * POINT_BYTES)
                val data = ByteBuffer.wrap(bytes)
                repeat(count) { add(TrackFilePoint(data.double, data.double, data.double)) }
            }
            finish()
        }
        return lines
    }

    fun write(track: TrackItemChet, output: Writer, checkActive: () -> Unit) {
        output.write(TrackFileFormat.header(track))
        DataInputStream(file.inputStream().buffered()).use { input ->
            require(input.readInt() == MAGIC && input.readInt() == pointCount)
            repeat(pointCount) { index ->
                if (index % BLOCK_POINTS == 0) checkActive()
                val lat = input.readDouble()
                val lon = input.readDouble()
                val distance = input.readDouble()
                output.write("$lat, $lon, $distance / ")
            }
        }
    }

    private data class Bounds(
        var minLat: Double = Double.POSITIVE_INFINITY,
        var maxLat: Double = Double.NEGATIVE_INFINITY,
        var minLon: Double = Double.POSITIVE_INFINITY,
        var maxLon: Double = Double.NEGATIVE_INFINITY,
    ) {
        fun include(point: TrackFilePoint) {
            minLat = minOf(minLat, point.latitude)
            maxLat = maxOf(maxLat, point.latitude)
            minLon = minOf(minLon, point.longitude)
            maxLon = maxOf(maxLon, point.longitude)
        }

        fun intersects(lat: Double, lon: Double, latRadius: Double, lonRadius: Double): Boolean =
            minLat <= lat + latRadius && maxLat >= lat - latRadius &&
                (lonRadius >= 180.0 || overlapsLongitude(lon, lonRadius) ||
                    overlapsLongitude(lon - 360, lonRadius) || overlapsLongitude(lon + 360, lonRadius))

        private fun overlapsLongitude(lon: Double, radius: Double) =
            minLon <= lon + radius && maxLon >= lon - radius

        fun intersectsMap(south: Double, north: Double, west: Double, east: Double): Boolean =
            minLat <= north && maxLat >= south &&
                if (west <= east) minLon <= east && maxLon >= west else maxLon >= west || minLon <= east
    }

    companion object {
        private const val PREFIX = "long-track:"
        private const val MAGIC = 0x4C545231
        private const val HEADER_BYTES = 8
        private const val POINT_BYTES = 24
        private const val BLOCK_POINTS = 1024
        private const val BOUNDS_BYTES = 32
        private val reference = Regex("long-track:([0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12})")

        private fun offset(point: Long) = HEADER_BYTES + point * POINT_BYTES

        fun updatePointsDigest(file: File, digest: MessageDigest, checkActive: () -> Unit) {
            RandomAccessFile(file, "r").use { input ->
                require(input.readInt() == MAGIC)
                val count = input.readInt()
                require(count > 0)
                val blockCount = (count.toLong() + BLOCK_POINTS - 1) / BLOCK_POINTS
                require(input.length() == offset(count.toLong()) + blockCount * BOUNDS_BYTES)
                val buffer = ByteArray(64 * 1024)
                var remaining = count.toLong() * POINT_BYTES
                while (remaining > 0) {
                    checkActive()
                    val size = minOf(remaining, buffer.size.toLong()).toInt()
                    input.readFully(buffer, 0, size)
                    digest.update(buffer, 0, size)
                    remaining -= size
                }
            }
        }

        fun fileFor(filesDir: File, value: String): File? {
            val id = reference.matchEntire(value)?.groupValues?.get(1) ?: return null
            return File(File(filesDir, "long-tracks"), "$id.bin")
        }

        fun read(file: File): LongTrack = RandomAccessFile(file, "r").use { input ->
            require(input.readInt() == MAGIC)
            val count = input.readInt()
            require(count > 0)
            val blockCount = ((count.toLong() + BLOCK_POINTS - 1) / BLOCK_POINTS).toInt()
            val footer = offset(count.toLong())
            require(input.length() == footer + blockCount.toLong() * BOUNDS_BYTES)
            input.seek(footer)
            val bounds = List(blockCount) {
                Bounds(input.readDouble(), input.readDouble(), input.readDouble(), input.readDouble())
            }
            LongTrack(file, count, bounds)
        }

        fun import(filesDir: File, reader: Reader, checkActive: () -> Unit): TrackItemChet {
            val key = PREFIX + UUID.randomUUID()
            val file = checkNotNull(fileFor(filesDir, key))
            val directory = checkNotNull(file.parentFile)
            check(directory.mkdirs() || directory.isDirectory)
            var completed = false
            try {
                var track: TrackItemChet? = null
                val bounds = mutableListOf<Bounds>()
                var count = 0
                DataOutputStream(file.outputStream().buffered()).use { output ->
                    output.writeInt(MAGIC)
                    output.writeInt(0)
                    forEachToken(reader, checkActive) { token ->
                        val pointText = if (track == null) {
                            track = TrackFileFormat.readHeaderAndFirstPoint(token.removePrefix("\uFEFF"))
                            checkNotNull(track).geoPoints
                        } else token
                        if (pointText.isNotBlank()) {
                            val point = TrackFileFormat.parsePoint(pointText)
                            if (count % BLOCK_POINTS == 0) bounds.add(Bounds())
                            bounds.last().include(point)
                            output.writeDouble(point.latitude)
                            output.writeDouble(point.longitude)
                            output.writeDouble(point.distance)
                            count++
                        }
                    }
                    require(count > 0)
                    for (block in bounds) {
                        output.writeDouble(block.minLat)
                        output.writeDouble(block.maxLat)
                        output.writeDouble(block.minLon)
                        output.writeDouble(block.maxLon)
                    }
                }
                RandomAccessFile(file, "rw").use { output ->
                    output.seek(4)
                    output.writeInt(count)
                }
                completed = true
                return checkNotNull(track).copy(geoPoints = key)
            } finally {
                if (!completed) file.delete()
            }
        }

        private fun forEachToken(reader: Reader, checkActive: () -> Unit, consume: (String) -> Unit) {
            val buffer = CharArray(DEFAULT_BUFFER_SIZE)
            val token = StringBuilder()
            var first = true
            var headerSeparators = 0
            while (true) {
                checkActive()
                val size = reader.read(buffer)
                if (size < 0) break
                for (i in 0 until size) {
                    val character = buffer[i]
                    if (character == '/' && (!first || (headerSeparators >= 3 && hasHeader(token)))) {
                        consume(token.toString())
                        token.setLength(0)
                        first = false
                    } else {
                        require(token.length < (if (first) 65536 else 512))
                        token.append(character)
                        if (first && character == '#') headerSeparators++
                    }
                }
            }
            if (token.isNotBlank()) consume(token.toString())
        }

        private fun hasHeader(token: StringBuilder): Boolean =
            runCatching { TrackFileFormat.readHeaderAndFirstPoint(token.toString().removePrefix("\uFEFF")) }.isSuccess
    }
}
