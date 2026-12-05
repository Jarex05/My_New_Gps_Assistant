package com.mikhail_ryumkin_r.my_gps_assistant.utils

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import java.io.Reader
import java.net.URLDecoder
import java.net.URLEncoder

// Codex: новый формат экранирует название; импорт также поддерживает старые файлы.
internal object TrackFileFormat {
    private const val LEGACY_HEADER = "gps_tracker"
    private const val VERSIONED_HEADER = "gps_tracker_v2"
    private const val MAX_FILE_CHARS = 16 * 1024 * 1024

    fun encode(track: TrackItemChet): String {
        validate(track)
        val title = URLEncoder.encode(track.title, Charsets.UTF_8.name())
        return "$VERSIONED_HEADER#$title#${track.distance}#${track.geoPoints}".also {
            require(it.length <= MAX_FILE_CHARS)
        }
    }

    fun read(reader: Reader): TrackItemChet {
        // Codex: читаем поток без запроса размера у файлового провайдера.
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

    private fun decode(content: String): TrackItemChet {
        val headerEnd = content.indexOf('#')
        require(headerEnd >= 0)
        val pointsStart = content.lastIndexOf('#')
        val distanceStart = content.lastIndexOf('#', pointsStart - 1)
        require(distanceStart > headerEnd)

        // Codex: в старых файлах символ # мог быть частью названия маршрута.
        val storedTitle = content.substring(headerEnd + 1, distanceStart)
        val title = when (content.substring(0, headerEnd)) {
            LEGACY_HEADER -> storedTitle
            VERSIONED_HEADER -> URLDecoder.decode(storedTitle, Charsets.UTF_8.name())
            else -> throw IllegalArgumentException("Неизвестный формат маршрута")
        }
        return TrackItemChet(
            id = null,
            title = title,
            distance = content.substring(distanceStart + 1, pointsStart),
            geoPoints = content.substring(pointsStart + 1)
        ).also(::validate)
    }

    // Codex: проверяем запись до импорта, чтобы GPS-сервис мог прочитать каждую точку.
    private fun validate(track: TrackItemChet) {
        require(track.title.isNotEmpty())
        val distance = track.distance.trim().replace(',', '.').toDoubleOrNull()
        require(distance != null && distance.isFinite())

        val points = track.geoPoints.splitToSequence('/').filter { it.isNotBlank() }.iterator()
        require(points.hasNext())
        for (point in points) {
            val fields = point.split(',')
            require(fields.size == 3)
            val lat = fields[0].trim().toDoubleOrNull()
            val lon = fields[1].trim().toDoubleOrNull()
            val pointDistance = fields[2].trim().toFloatOrNull()
            require(lat != null && lat in -90.0..90.0)
            require(lon != null && lon in -180.0..180.0)
            require(pointDistance != null && pointDistance.isFinite())
        }
    }
}
