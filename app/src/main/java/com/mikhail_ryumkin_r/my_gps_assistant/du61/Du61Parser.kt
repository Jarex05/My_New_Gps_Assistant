package com.mikhail_ryumkin_r.my_gps_assistant.du61

import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class Du61Direction(val mainTrack: Int) {
    EVEN(2), ODD(1);

    // # Кодекс: проверяем порядок ввода по направлению и возвращаем диапазон для поиска.
    fun kilometerRange(from: Int?, to: Int?): IntRange? {
        if (from == null || to == null || from !in 1..9999 || to !in 1..9999) return null
        return when (this) {
            EVEN -> (from..to).takeUnless { it.isEmpty() }
            ODD -> (to..from).takeUnless { it.isEmpty() }
        }
    }
}

internal data class Du61Point(val km: Int, val picket: Int) : Comparable<Du61Point> {
    override fun compareTo(other: Du61Point): Int =
        compareValuesBy(this, other, Du61Point::km, Du61Point::picket)
}

internal data class Du61Limit(val start: Du61Point, val end: Du61Point, val speed: Int)

internal data class Du61Glyph(val x: Float, val y: Float, val text: String)

// # Кодекс: сохраняем текст двух граф скорости отдельно, чтобы различать их в предпросмотре.
internal data class Du61Row(
    val page: Int,
    val place: String,
    val speed: String,
    val signalSpeed: String = "",
    val conditions: String = "",
)

internal data class Du61Match(val limit: Du61Limit, val source: Du61Row, val speedFromSignalColumn: Boolean)

internal data class Du61Pantograph(val point: Du61Point, val source: Du61Row)

internal data class Du61Selection(
    val matches: List<Du61Match>,
    val unsupportedSpeeds: Int,
    val pantographs: List<Du61Pantograph> = emptyList(),
)

// # Кодекс: разбираем текстовую таблицу ДУ-61 по координатам символов.
internal object Du61Parser {
    private val columns = floatArrayOf(38f, 209.6f, 295.4f, 348.2f, 401f)
    private val totalPattern = Regex("""ВСЕГО\s+ПРЕДУПРЕЖДЕНИЙ\s*:\s*(\d+)""")
    private val trackPattern = Regex("""(?<![\p{L}\d])ПТ\s*\.?\s*(\d{1,2}(?:\s*[,/]\s*\d{1,2})*)(?!\d)""")
    private val crossoverPattern = Regex("""(?<!\p{L})С\s*(?:[ЪЬ]|-)?\s*[ЕЁ]ЗД""")
    private val pointPattern = Regex(
        """(?<!\d)([1-9]\d{0,4})\s*ПК\s*(\d{1,2})(?!\d)(?:\s*-\s*(?:([1-9]\d{0,4})\s*ПК\s*)?(\d{1,2})(?!\d))?"""
    )
    private val freightSpeed = Regex("""(?<!\d)(\d{1,3})\s*ГР(?!\p{L})""")
    private val lowerPantograph = Regex("""ОПУСТИТЬ\s+ТОКОПР(?:И[ЕЁ]МНИК)?\s*[.!]?""")

    fun readRows(pages: List<List<Du61Glyph>>): List<Du61Row> {
        val rows = mutableListOf<Du61Row>()
        var printedTotal: Int? = null
        for ((pageIndex, glyphs) in pages.withIndex()) {
            val lines = glyphs.groupBy { it.y.roundToInt() }.toSortedMap().values
                .map { line -> line.sortedBy { it.x } }
            var places: MutableList<String>? = null
            val speeds = mutableListOf<String>()
            val signalSpeeds = mutableListOf<String>()
            val conditions = mutableListOf<String>()

            fun finishRow() {
                val place = places?.joinToString(" ").orEmpty()
                if (place.isNotBlank()) {
                    rows.add(Du61Row(
                        pageIndex + 1, place, speeds.joinToString(" "), signalSpeeds.joinToString(" "),
                        conditions.joinToString(" "),
                    ))
                }
            }

            for (line in lines) {
                val printable = line.joinToString("") { it.text }
                totalPattern.find(printable)?.groupValues?.get(1)?.toIntOrNull()?.let { printedTotal = it }
                val separators = columns.map { x -> line.firstOrNull { it.text == ":" && abs(it.x - x) < 1f } }
                if (separators.drop(1).any { it == null }) continue
                if (separators.first() != null) {
                    finishRow()
                    places = mutableListOf()
                    speeds.clear()
                    signalSpeeds.clear()
                    conditions.clear()
                }
                // # Кодекс: читаем скорость из двух граф отдельно от времени и особых условий.
                val place = readCell(line, separators, 0)
                val speed = readCell(line, separators, 2)
                val signalSpeed = readCell(line, separators, 3)
                val condition = readCell(line, separators, 4)
                if (place.isNotBlank()) places?.add(place)
                if (speed.isNotBlank()) speeds.add(speed)
                if (signalSpeed.isNotBlank()) signalSpeeds.add(signalSpeed)
                if (condition.isNotBlank()) conditions.add(condition)
            }
            finishRow()
        }
        // # Кодекс: не предлагаем частично распознанный документ для записи в базу.
        require(rows.isNotEmpty() && printedTotal == rows.size)
        return rows
    }

    private fun readCell(line: List<Du61Glyph>, separators: List<Du61Glyph?>, index: Int): String =
        line.filter { glyph ->
            glyph.x >= columns[index] - 0.8f &&
                glyph.x < (columns.getOrNull(index + 1)?.minus(0.8f) ?: Float.POSITIVE_INFINITY) &&
                glyph !== separators[index]
        }.joinToString("") { it.text }.trim()

    // # Кодекс: определяем направление по начальным километрам первых разных отметок в порядке PDF.
    fun detectDirection(rows: List<Du61Row>): Du61Direction? {
        val kilometers = rows.asSequence()
            .mapNotNull { readRange(normalize(it.place))?.first?.km }
            .distinct()
            .take(3)
            .toList()
        if (kilometers.size < 2) return null

        val steps = kilometers.zipWithNext()
        return when {
            steps.all { (from, to) -> from < to } -> Du61Direction.EVEN
            steps.all { (from, to) -> from > to } -> Du61Direction.ODD
            else -> null
        }
    }

    fun select(
        rows: List<Du61Row>,
        direction: Du61Direction,
        kilometers: IntRange,
        speeds: IntRange
    ): Du61Selection {
        val matches = mutableListOf<Du61Match>()
        val pantographs = mutableListOf<Du61Pantograph>()
        var unsupportedSpeeds = 0

        for (row in rows) {
            val place = normalize(row.place)
            if (crossoverPattern.containsMatchIn(place)) continue
            val tracks = trackPattern.findAll(place)
                .flatMap { it.groupValues[1].split(',', '/').asSequence() }
                .mapNotNull { it.trim().toIntOrNull() }
            if (direction.mainTrack !in tracks) continue

            val range = readRange(place) ?: continue
            val low = minOf(range.first, range.second)
            val high = maxOf(range.first, range.second)
            if (low.km > kilometers.last || high.km < kilometers.first) continue

            // # Кодекс: проверяем числовые скорости из обеих граф; отметка УСТ скорости не задаёт.
            val regularSpeed = readSpeed(row.speed)
            val signalSpeed = readSpeed(row.signalSpeed)
            val (start, end) = if (direction == Du61Direction.EVEN) low to high else high to low
            if (start.km in kilometers && lowerPantograph.matches(normalize(row.conditions).trim())) {
                pantographs.add(Du61Pantograph(start, row))
            }
            if (regularSpeed != null && regularSpeed != signalSpeed && regularSpeed in speeds) {
                if (regularSpeed in MyDbNameClass.ANNOUNCED_LIMITATION_SPEEDS) {
                    matches.add(Du61Match(Du61Limit(start, end, regularSpeed), row, speedFromSignalColumn = false))
                } else {
                    unsupportedSpeeds++
                }
            }
            if (signalSpeed != null && signalSpeed in speeds) {
                matches.add(Du61Match(Du61Limit(start, end, signalSpeed), row, speedFromSignalColumn = true))
            }
        }

        val uniqueMatches = matches.distinctBy { it.limit }
        // # Кодекс: нечётную выборку показываем и добавляем в порядке движения.
        val orderedMatches = if (direction == Du61Direction.ODD)
            uniqueMatches.sortedWith(compareByDescending<Du61Match> { it.limit.start }.thenByDescending { it.limit.end })
        else uniqueMatches
        val uniquePantographs = pantographs.distinctBy { it.point }
        val orderedPantographs = if (direction == Du61Direction.ODD)
            uniquePantographs.sortedByDescending { it.point } else uniquePantographs.sortedBy { it.point }
        return Du61Selection(orderedMatches, unsupportedSpeeds, orderedPantographs)
    }

    private fun readRange(place: String): Pair<Du61Point, Du61Point>? {
        val match = pointPattern.find(place) ?: return null
        if (place.substring(match.range.last + 1).trimStart().startsWith("-")) return null
        val (kmStart, picketStart, kmEnd, picketEnd) = match.destructured
        val start = Du61Point(kmStart.toInt(), picketStart.toInt())
        val end = Du61Point(kmEnd.toIntOrNull() ?: start.km, picketEnd.toIntOrNull() ?: start.picket)
        if (start.picket !in 1..10 || end.picket !in 1..10 || start.km !in 1..9999 || end.km !in 1..9999) return null
        return start to end
    }

    private fun readSpeed(text: String): Int? {
        val normalized = normalize(text).trim()
        return normalized.toIntOrNull()
            ?: freightSpeed.findAll(normalized).map { it.groupValues[1].toInt() }.distinct().toList().singleOrNull()
    }

    private fun normalize(text: String): String =
        text.uppercase(Locale.ROOT).replace('–', '-').replace('—', '-').replace('\u00A0', ' ')
}
