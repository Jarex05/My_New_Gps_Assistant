package com.mikhail_ryumkin_r.my_gps_assistant.utils

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import java.io.Reader
import java.net.URLDecoder
import java.net.URLEncoder

// # Кодекс: новый формат экранирует название; импорт также поддерживает старые файлы.
internal object TrackFileFormat {
    private const val LEGACY_HEADER = "gps_tracker"
    private const val VERSIONED_HEADER = "gps_tracker_v2"
    private const val MAX_FILE_CHARS = 16 * 1024 * 1024

    fun encode(track: TrackItemChet): String {
        validate(track)
        return (header(track) + track.geoPoints).also {
            require(it.length <= MAX_FILE_CHARS)
        }
    }

    fun header(track: TrackItemChet): String {
        val title = URLEncoder.encode(track.title, Charsets.UTF_8.name())
        return "$VERSIONED_HEADER#$title#${track.distance}#"
    }

    fun read(reader: Reader): TrackItemChet {
        // # Кодекс: читаем поток без запроса размера у файлового провайдера.
        val content = StringBuilder()
        val buffer = CharArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            require(content.length + count <= MAX_FILE_CHARS)
            content.append(buffer, 0, count)
        }
        return decode(content.toString().removePrefix("\uFEFF"))
    }

    private fun decode(content: String): TrackItemChet = readHeaderAndFirstPoint(content).also(::validate)

    fun readHeaderAndFirstPoint(content: String): TrackItemChet {
        val headerEnd = content.indexOf('#')
        require(headerEnd >= 0)
        val pointsStart = content.lastIndexOf('#')
        val distanceStart = content.lastIndexOf('#', pointsStart - 1)
        require(distanceStart > headerEnd)

        // # Кодекс: в старых файлах символ # мог быть частью названия маршрута.
        val storedTitle = content.substring(headerEnd + 1, distanceStart)
        val title = when (content.substring(0, headerEnd)) {
            LEGACY_HEADER -> storedTitle
            VERSIONED_HEADER -> URLDecoder.decode(storedTitle, Charsets.UTF_8.name())
            else -> throw IllegalArgumentException("Неизвестный формат маршрута")
        }
        val distance = content.substring(distanceStart + 1, pointsStart)
        require(title.isNotEmpty() && distance.trim().replace(',', '.').toDoubleOrNull()?.isFinite() == true)
        return TrackItemChet(
            id = null,
            title = title,
            distance = distance,
            geoPoints = content.substring(pointsStart + 1)
        )
    }

    // # Кодекс: проверяем запись до импорта, чтобы GPS-сервис мог прочитать каждую точку.
    private fun validate(track: TrackItemChet) {
        require(track.title.isNotEmpty())
        val distance = track.distance.trim().replace(',', '.').toDoubleOrNull()
        require(distance != null && distance.isFinite())

        val points = track.geoPoints.splitToSequence('/').filter { it.isNotBlank() }.iterator()
        require(points.hasNext())
        for (point in points) {
            parsePoint(point)
        }
    }

    fun parsePoint(text: String): TrackFilePoint {
        val first = text.indexOf(',')
        val second = text.indexOf(',', first + 1)
        require(first >= 0 && second > first && text.indexOf(',', second + 1) < 0)
        val lat = text.substring(0, first).trim().toDouble()
        val lon = text.substring(first + 1, second).trim().toDouble()
        val distance = text.substring(second + 1).trim().toDouble()
        require(lat in -90.0..90.0 && lon in -180.0..180.0 && distance.toFloat().isFinite())
        return TrackFilePoint(lat, lon, distance)
    }
}

internal data class TrackFilePoint(val latitude: Double, val longitude: Double, val distance: Double)
