package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Direction
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Glyph
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Limit
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Parser
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Point
import com.mikhail_ryumkin_r.my_gps_assistant.du61.Du61Row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

// # Кодекс: проверяем варианты отметок, направления, границы выборки и полноту таблицы.
class Du61ParserTest {
    @Test
    fun keepsIdenticalRowsUntilTheirRouteSectionsAreChosen() {
        val row = Du61Row(1, "9 ПК 1 ПТ.1,2", "40", conditions = "ОПУСТИТЬ ТОКОПРИЕМНИК")
        for (direction in Du61Direction.entries) {
            val selection = Du61Parser.select(listOf(row, row, row), direction, 9..9, 40..40)
            assertEquals(listOf(1, 2, 3), selection.matches.map { it.rowNumber })
            assertEquals(listOf(1, 2, 3), selection.pantographs.map { it.rowNumber })
            assertEquals(listOf(40, 40, 40), selection.matches.map { it.limit.speed })
            assertEquals(List(3) { Du61Point(9, 1) }, selection.pantographs.map { it.point })
        }
    }

    @Test
    fun parsesFullShortAndSinglePickets() {
        val limits = Du61Parser.select(
            listOf(
                row("6941ПК10–6942ПК7 ПТ.2", "60"),
                row("7015ПК1–3 ПТ.2", "60"),
                row("7013ПК3 ПТ.2", "60")
            ),
            Du61Direction.EVEN, 6900..7200, 60..60
        ).matches.map { it.limit }
        assertEquals(
            listOf(
                Du61Limit(Du61Point(6941, 10), Du61Point(6942, 7), 60),
                Du61Limit(Du61Point(7015, 1), Du61Point(7015, 3), 60),
                Du61Limit(Du61Point(7013, 3), Du61Point(7013, 3), 60)
            ), limits
        )
    }

    @Test
    fun filtersTracksCrossoversAndFreightSpeeds() {
        val input = listOf(
            row("6910ПК4 ПТ.2 СЪЕЗД", "40"),
            row("6911ПК4 ПТ.2 С-ЕЗД", "40"),
            row("6912ПК4 ПТ.4", "40"),
            row("6913ПК4 ПТ.20", "40"),
            row("6914ПК4 ПТ.2", "25ПАСС"),
            row("6915ПК4 ПТ.2", "25БОК"),
            row("6916ПК4 ПТ.2", "25ПАСС 40ГР"),
            row("6917ПК4-6 ПТ.1,2", "55"),
            row("6918ПК4-9 ПТ.1", "60"),
            row("6919ПК4-9 ПТ.2", "45")
        )
        val even = Du61Parser.select(input, Du61Direction.EVEN, 6900..7000, 1..55)
        assertEquals(listOf(40, 55), even.matches.map { it.limit.speed })
        assertEquals(1, even.unsupportedSpeeds)

        val odd = Du61Parser.select(input, Du61Direction.ODD, 6900..7000, 55..60)
        assertEquals(listOf(60, 55), odd.matches.map { it.limit.speed })
        assertEquals(Du61Point(6917, 6), odd.matches[1].limit.start)
    }

    // # Кодекс: проверяем ввод границ и порядок точек при движении по нечётному пути.
    @Test
    fun oddKilometerFilterAndLimitsFollowDirectionOfTravel() {
        val direction = Du61Direction.ODD
        val kilometers = checkNotNull(direction.kilometerRange(7209, 7110))
        assertEquals(7110..7209, kilometers)
        assertEquals(7110..7110, direction.kilometerRange(7110, 7110))
        assertEquals(null, direction.kilometerRange(7110, 7209))
        assertEquals(null, Du61Direction.EVEN.kilometerRange(7209, 7110))

        val limits = Du61Parser.select(
            listOf(
                row("7110ПК2 ПТ.1", "60"),
                row("7209ПК1-3 ПТ.1", "60"),
                row("7180ПК1-7209ПК8 ПТ.1", "60"),
                row("7109ПК10 ПТ.1", "60"),
                row("7210ПК1 ПТ.1", "60")
            ),
            direction, kilometers, 60..60
        ).matches.map { it.limit }
        assertEquals(
            listOf(
                Du61Limit(Du61Point(7209, 8), Du61Point(7180, 1), 60),
                Du61Limit(Du61Point(7209, 3), Du61Point(7209, 1), 60),
                Du61Limit(Du61Point(7110, 2), Du61Point(7110, 2), 60)
            ), limits
        )
    }

    @Test
    fun kilometerFilterIncludesIntersectingRangeAndKeepsOriginalEnds() {
        val warning = row("6907ПК10-6908ПК3 ПТ.2", "55")
        val selected = Du61Parser.select(listOf(warning, warning), Du61Direction.EVEN, 6908..7209, 1..55)
        assertEquals(listOf(1, 2), selected.matches.map { it.rowNumber })
        assertTrue(selected.matches.all { it.limit.start == Du61Point(6907, 10) })
        assertTrue(Du61Parser.select(listOf(warning), Du61Direction.EVEN, 6909..7209, 1..55).matches.isEmpty())
    }

    @Test
    fun readsMultilineCellsIgnoringTimeAndChecksFooterCount() {
        fun line(
            y: Float, first: String?, time: String, speed: String, signalSpeed: String = "", conditions: String = "",
        ): List<Du61Glyph> {
            fun cell(x: Float, value: String) = value.mapIndexed { i, ch -> Du61Glyph(x + i * 6f, y, ch.toString()) }
            return cell(38f, first?.let { ":$it" } ?: " СЪЕЗД") +
                cell(209.6f, ":$time") + cell(295.4f, ":$speed") + cell(348.2f, ":$signalSpeed") +
                cell(401f, ":$conditions")
        }
        fun footer(total: Int) = "ВСЕГО ПРЕДУПРЕЖДЕНИЙ: $total(3)".mapIndexed { i, ch ->
            Du61Glyph(36f + i * 6f, 740f, ch.toString())
        }

        val body = line(160f, "6908ПК1 ПТ.2", "23-6", "25ПАСС") +
            line(171f, null, "", "25ГР") + line(186f, "6909ПК3 ПТ.2", "ДО ОТМ", "", "60", "ОПУСТИТЬ ТОКОПР.")
        val rows = Du61Parser.readRows(listOf(body + footer(2)))
        assertEquals("25ПАСС 25ГР", rows[0].speed)
        assertEquals("", rows[1].speed)
        assertEquals("60", rows[1].signalSpeed)
        assertEquals("ОПУСТИТЬ ТОКОПР.", rows[1].conditions)
        assertEquals(listOf(60), Du61Parser.select(rows, Du61Direction.EVEN, 6908..6909, 1..60).matches.map { it.limit.speed })
        assertThrows(IllegalArgumentException::class.java) { Du61Parser.readRows(listOf(body + footer(3))) }
    }

    @Test
    fun selectsOnlyLowerPantographInTheConditionsColumnWithoutMatchingSpeed() {
        val odd = Du61Row(7, "6942ПК2 ПТ.1 1 ПУТЬ ОП №343 ОПУСТ.ТОКО ПР.", "", conditions = "ОПУСТИТЬ ТОКОПР.")
        val even = Du61Row(7, "6942ПК3 ПТ.2", "", conditions = "опустить токоприёмник")
        val rows = listOf(
            odd.copy(place = "6942ПК6 ПТ.1", conditions = "ПРИГОТ.ОПУСТ.ТОКОПР."),
            odd,
            odd,
            odd.copy(place = "6941ПК7 ПТ.1", conditions = "ПОДНЯТЬ ТОКОПР."),
            odd.copy(place = "6942ПК9 ПТ.1 ОПУСТИТЬ ТОКОПР.", conditions = ""),
            even,
        )
        val selectedOdd = Du61Parser.select(rows, Du61Direction.ODD, 6941..6942, 25..25)
        assertTrue(selectedOdd.matches.isEmpty())
        assertEquals(List(2) { Du61Point(6942, 2) }, selectedOdd.pantographs.map { it.point })
        assertTrue(selectedOdd.pantographs.all { it.source.page == 7 })
        val selectedEven = Du61Parser.select(rows, Du61Direction.EVEN, 6942..6942, 40..40)
        assertEquals(listOf(Du61Point(6942, 3)), selectedEven.pantographs.map { it.point })
        assertTrue(Du61Parser.select(rows, Du61Direction.ODD, 6941..6941, 25..25).pantographs.isEmpty())
    }

    // # Кодекс: проверяем числовую скорость из графы сигнала для обоих направлений и текстовую отметку УСТ.
    @Test
    fun selectsSignalColumnSpeedUsingTrackAndKilometerFilters() {
        val rows = listOf(
            Du61Row(1, "6941ПК10-6942ПК7 ПТ.1,2", "", "55"),
            Du61Row(1, "6942ПК1 ПТ.2", "", "УСТ"),
            Du61Row(1, "6942ПК2 ПТ.2 СЪЕЗД", "", "55"),
            Du61Row(1, "6942ПК3 ПТ.2", "60", "55"),
            Du61Row(1, "6943ПК1 ПТ.2", "", "55")
        )
        val even = Du61Parser.select(rows, Du61Direction.EVEN, 6942..6942, 55..60)
        assertEquals(
            listOf(
                Du61Limit(Du61Point(6941, 10), Du61Point(6942, 7), 55),
                Du61Limit(Du61Point(6942, 3), Du61Point(6942, 3), 60),
                Du61Limit(Du61Point(6942, 3), Du61Point(6942, 3), 55)
            ),
            even.matches.map { it.limit }
        )
        assertEquals(listOf(true, false, true), even.matches.map { it.speedFromSignalColumn })

        val odd = Du61Parser.select(rows, Du61Direction.ODD, 6942..6942, 55..55)
        assertEquals(Du61Limit(Du61Point(6942, 7), Du61Point(6941, 10), 55), odd.matches.single().limit)
    }

    @Test
    fun rejectsUnsupportedSpeedsInBothColumnsAndDirections() {
        val rows = listOf(
            Du61Row(1, "6942ПК1 ПТ.1,2", "20", "27"),
            Du61Row(1, "6942ПК2 ПТ.1,2", "27", "27"),
            Du61Row(1, "6942ПК3 ПТ.1,2", "40", "20")
        )
        for (direction in Du61Direction.values()) {
            val result = Du61Parser.select(rows, direction, 6942..6942, 15..75)
            assertEquals(4, result.unsupportedSpeeds)
            assertEquals(40, result.matches.single().limit.speed)
        }
    }

    @Test
    fun acceptsAllAnnouncedSpeedsInEitherColumnAndDirection() {
        for (direction in Du61Direction.values()) {
            for (speed in listOf(15, 25, 40, 50, 55, 60, 65, 70, 75)) {
                val rows = listOf(
                    Du61Row(1, "6942ПК1 ПТ.1,2", speed.toString(), ""),
                    Du61Row(1, "6942ПК2 ПТ.1,2", "", speed.toString())
                )
                val result = Du61Parser.select(rows, direction, 6942..6942, 15..75)
                assertEquals(0, result.unsupportedSpeeds)
                assertEquals(listOf(speed, speed), result.matches.map { it.limit.speed })
            }
        }
    }

    @Test
    fun keepsOneSignalWarningWhenBothColumnsHaveTheSameSpeed() {
        val row = Du61Row(1, "6942ПК1 ПТ.2", "25", "25")
        val selected = Du61Parser.select(listOf(row), Du61Direction.EVEN, 6942..6942, 25..25)
        assertEquals(25, selected.matches.single().limit.speed)
        assertTrue(selected.matches.single().speedFromSignalColumn)
    }

    // # Кодекс: учитываем порядок строк PDF, включая отметки без скорости.
    @Test
    fun detectsDirectionFromFirstDistinctKilometers() {
        val rows = listOf(
            row("МОГОЧА ПТ.96", ""),
            row("6901ПК1-6909ПК3 ПТ.1,2", ""),
            row("6903ПК6-9 ПТ.213,215", ""),
            row("6903ПК7-9 ПТ.213", ""),
            row("6906ПК3 ПТ.24", ""),
            row("6902ПК1 ПТ.2", "55")
        )
        assertEquals(Du61Direction.EVEN, Du61Parser.detectDirection(rows))
        assertEquals(Du61Direction.ODD, Du61Parser.detectDirection(rows.take(5).reversed()))
    }

    @Test
    fun leavesDirectionUndeterminedForMixedOrRepeatedKilometers() {
        val first = row("7209ПК1 ПТ.1", "60")
        val second = row("7110ПК2 ПТ.1", "60")
        val third = row("7180ПК1 ПТ.1", "60")
        assertNull(Du61Parser.detectDirection(listOf(first, second, third)))
        assertNull(Du61Parser.detectDirection(listOf(first, row("7209ПК2 ПТ.1", "60"))))
    }

    private fun row(place: String, speed: String) = Du61Row(1, place, speed)
}
