package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import java.io.FilterReader
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

// # Кодекс: проверяем совместимость старых файлов и экспорт названий с разделителями.
class TrackFileFormatTest {
    private val track = TrackItemChet(null, "Кольцо #1 + 100%", "-12,345", "55.75, 37.61, -12345.0 /")

    @Test
    fun roundTripWithReservedCharactersAndShortReads() {
        val reader = object : FilterReader(StringReader(TrackFileFormat.encode(track))) {
            override fun read(buffer: CharArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, minOf(length, 3))
        }

        reader.use { assertEquals(track, TrackFileFormat.read(it)) }
    }

    @Test
    fun readsLegacyFileWithBomAndHashInTitle() {
        val file = "\uFEFFgps_tracker#${track.title}#${track.distance}#${track.geoPoints}"

        assertEquals(track, read(file))
    }

    @Test
    fun rejectsInvalidAndUnsupportedFiles() {
        val invalidFiles = listOf(
            "gps_tracker#Только заголовок",
            "gps_tracker_v3#Маршрут#1.0#${track.geoPoints}",
            "gps_tracker_v2#%GG#1.0#${track.geoPoints}",
            "gps_tracker#Маршрут#NaN#${track.geoPoints}",
            "gps_tracker#Маршрут#1.0#",
            "gps_tracker#Маршрут#1.0#12,45/",
            "gps_tracker#Маршрут#1.0#95,45,10/",
            "gps_tracker#Маршрут#1.0#12,45,Infinity/"
        )

        for (file in invalidFiles) {
            assertThrows(file, IllegalArgumentException::class.java) { read(file) }
        }
    }

    private fun read(content: String): TrackItemChet = StringReader(content).use(TrackFileFormat::read)
}
