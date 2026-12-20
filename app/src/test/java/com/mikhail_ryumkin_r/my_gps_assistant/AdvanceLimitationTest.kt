package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.db.MyDbNameClass
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.AdvanceLimitation
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.AdvanceNotice
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.releaseUnfinishedAdvanceAnnouncements
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.BogdanPcmCache
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.TEMPORARY_LIMITS_COMPLETION_PHRASE
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.readContinuousKilometer
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.renderBogdanSpeech
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.spokenKilometer
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.useTwoKilometerOpening
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.usesContinuousKilometer
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// # Кодекс: проверяем склонение и длину участка с учётом обоих граничных пикетов в обоих направлениях.
class AdvanceLimitationTest {
    @Test
    fun gpsInterruptionReleasesTheUnfinishedPhraseButKeepsCompletedAnnouncements() {
        for (odd in listOf(false, true)) {
            val saved = AdvanceLimitation(40, 6917, 5, 6917, 5, odd, measuredStart = 2_000.0)
            val completed = saved.copy(speed = 25)
            val queued = saved.copy(measuredStart = 2_100.0)
            val replaced = saved.copy(speed = 50)
            val announced = mutableMapOf(
                (odd to 1) to completed,
                (odd to 2) to saved,
                (odd to 3) to queued,
                (odd to 4) to replaced,
                (!odd to 2) to saved.copy(oddDirection = !odd),
            )
            releaseUnfinishedAdvanceAnnouncements(
                announced,
                listOf(AdvanceNotice(3, queued, 7), AdvanceNotice(4, saved, 7)),
                AdvanceNotice(2, saved, 7),
            )
            assertEquals(setOf(odd to 1, odd to 4, !odd to 2), announced.keys)
            assertTrue(saved.metersAhead(0f, measuredPosition = 1_700.0) in 1f..2_000f)
            assertFalse(saved.metersAhead(0f, measuredPosition = 2_001.0) in 1f..2_000f)
        }
    }

    @Test
    fun recalibratingAnAnnouncedLimitDoesNotRearmIt() {
        val spoken = AdvanceLimitation(25, 6908, 10, 6908, 10, false, measuredStart = 2000.0, measuredLength = 100)
        val firstCorrection = spoken.copy(measuredStart = 1651.0, measuredLength = 200)
        val secondCorrection = spoken.copy(measuredStart = 2200.0)
        assertTrue(firstCorrection.keepsAnnouncement(spoken, 1651f))
        assertTrue(secondCorrection.keepsAnnouncement(spoken, 2200f))
        assertFalse(firstCorrection.copy(speed = 40).keepsAnnouncement(spoken, 1651f))
        assertFalse(spoken.keepsAnnouncement(spoken, 2200f))
    }

    @Test
    fun temporaryLimitsCompletionPlaysOneCompleteBogdanRecording() {
        ZipFile(File("src/main/assets/bogdan_navigation_pcm.zip")).use { archive ->
            val name = TEMPORARY_LIMITS_COMPLETION_PHRASE.lowercase().removeSuffix(".")
            val entry = checkNotNull(archive.getEntry(name))
            val recording = archive.getInputStream(entry).use { it.readBytes() }
            assertTrue(recording.size > 48_000)
            assertTrue(BogdanPcmCache().render(TEMPORARY_LIMITS_COMPLETION_PHRASE, archive).contentEquals(recording))
        }
    }

    @Test
    fun nearbyWarningJoinsTheSpeedWithoutAnInsertedPause() {
        val prefix = ByteArray(1000) { 1 }
        val speed = ByteArray(1000) { 1 }
        val fragments = mapOf(
            "впереди ограничение скорости" to (prefix + ByteArray(480)),
            "сорок километров в час" to (ByteArray(480) + speed),
        )
        val phrase = AdvanceLimitation(40, 7625, 5, 7625, 9, oddDirection = false).nearbyWarning()
        val audio = renderBogdanSpeech(phrase, fragments)
        // Keep only the three-millisecond padding on either side of the join.
        assertTrue(audio.contentEquals(prefix + ByteArray(288) + speed))
    }

    @Test
    fun usesTheDistanceAtPlaybackForBothKindsOfRoute() {
        val standard = AdvanceLimitation(40, 7625, 5, 7625, 9, oddDirection = false)
        val measured = standard.copy(measuredStart = 50_000.0)
        for (limit in listOf(standard, measured)) {
            val start = if (limit.measuredStart != null) 50_000.0 else 7_624_401.0
            fun openingAt(remaining: Int): String {
                val position = start - remaining
                val metersAhead = limit.metersAhead(position.toFloat(), position)
                return limit.speechParts(nearTwoKilometers = useTwoKilometerOpening(metersAhead)).speed
            }
            assertTrue(openingAt(2000).startsWith("Через два километра"))
            assertTrue(openingAt(1901).startsWith("Через два километра"))
            for (late in listOf(1900, 1700, 1100, 900, 200)) {
                assertEquals(limit.nearbyWarning(), openingAt(late))
            }
        }
    }

    @Test
    fun spellsCompositeKilometerAndLength() {
        val limit = AdvanceLimitation(40, 7625, 5, 7626, 6, oddDirection = false)
        assertTrue(limit.isValid())
        val speech = limit.speechParts()
        // # Кодекс: скорость и единицы измерения передаются голосу словами.
        assertEquals("Через два километра, ограничение скорости сорок километров в час.", speech.speed)
        assertEquals(
            "Через два километра, ограничение скорости двадцать пять километров в час.",
            limit.copy(speed = 25).speechParts().speed
        )
        assertEquals(
            "На семь тысяч, шестьсот, двадцать пятом километре, " +
                "пятом пикете. Длиной один километр двести метров.",
            speech.section
        )
    }

    @Test
    fun usesTheSameLengthInOppositeDirections() {
        val even = AdvanceLimitation(40, 7625, 5, 7625, 9, oddDirection = false)
        val odd = AdvanceLimitation(40, 7625, 9, 7625, 5, oddDirection = true)
        assertTrue(even.speechParts().section.endsWith("пятьсот метров."))
        assertTrue(odd.speechParts().section.endsWith("пятьсот метров."))
        assertEquals(2000f, even.metersAhead(7_622_401f), 0f)
        assertEquals(2000f, odd.metersAhead(7_626_899f), 0f)
        assertFalse(odd.copy(oddDirection = false).isValid())
    }

    // # Кодекс: проверяем учёт конечного пикета внутри километра и на границе километров.
    @Test
    fun countsBothBoundaryPicketsWithinAndAcrossKilometers() {
        val two = AdvanceLimitation(40, 6915, 2, 6915, 3, oddDirection = false)
        val three = two.copy(endPicket = 4)
        val threeOdd = three.copy(startPicket = 4, endPicket = 2, oddDirection = true)
        val across = two.copy(startPicket = 3, endKm = 6916)
        assertTrue(two.speechParts().section.endsWith("Длиной двести метров."))
        assertTrue(three.speechParts().section.endsWith("Длиной триста метров."))
        assertTrue(threeOdd.speechParts().section.endsWith("Длиной триста метров."))
        assertTrue(across.speechParts().section.endsWith("Длиной один километр сто метров."))
    }

    // # Кодекс: проверяем связки отдельно от базовой фразы.
    @Test
    fun usesContextOnlyForTheSameDirectionAndAdjacentLocations() {
        val first = AdvanceLimitation(40, 7125, 5, 7125, 9, oddDirection = false)
        val samePoint = first.copy(speed = 25)
        assertTrue(samePoint.speechParts(first).speed.startsWith("На этом же километре и пикете"))
        assertEquals("Через два километра, ограничение скорости двадцать пять километров в час.", samePoint.speechParts().speed)
        assertTrue(first.copy(startPicket = 6).speechParts(first).speed.startsWith(
            "И также на данном километре, но только шестом пикете"
        ))
        assertTrue(first.copy(startKm = 7126, endKm = 7126).speechParts(first).speed.startsWith(
            "А на следующем, семь тысяч, сто, двадцать шестом километре, пятом пикете"
        ))
        assertTrue(first.copy(oddDirection = true).speechParts(first).speed.startsWith("Через два километра"))
        val odd = first.copy(oddDirection = true, endPicket = 1)
        assertTrue(odd.copy(startKm = 7124, endKm = 7124).speechParts(odd).speed.startsWith(
            "А на следующем, семь тысяч, сто, двадцать четвёртом километре"
        ))
    }

    @Test
    fun phrasesForTwoWarningsAtTheSamePointAndAnotherPicket() {
        val first = AdvanceLimitation(40, 6915, 2, 6915, 3, oddDirection = false)
        val samePoint = first.copy(speed = 15)
        val nextPicket = first.copy(speed = 75, startPicket = 3)
        val opening = first.speechParts(startsSharedPoint = true)
        assertEquals("Через два километра, ограничение скорости сорок километров в час.", opening.speed)
        assertEquals(
            "На шесть тысяч, девятьсот пятнадцатом километре, втором пикете ограничение действует двести метров.",
            opening.section
        )
        assertEquals(
            "На этом же километре и пикете также имеется ограничение скорости пятнадцать километров в час,",
            samePoint.speechParts(first).speed
        )
        assertEquals("Длиной двести метров.", samePoint.speechParts(first).section)
        assertEquals(
            "И также на данном километре, но только третьем пикете " +
                "действует ограничение скорости семьдесят пять километров в час,",
            nextPicket.speechParts(samePoint).speed
        )
        assertEquals("Данное ограничение имеет расстояние сто метров.", nextPicket.speechParts(samePoint).section)
    }

    @Test
    fun variesEightWarningsAndDeclinesPicketsInBothDirections() {
        val first = AdvanceLimitation(40, 6915, 2, 6915, 3, oddDirection = false)
        val starts = listOf(2, 2, 3, 4, 4, 6, 8, 10)
        val prefixes = listOf(
            "Через два километра", "На этом же километре и пикете", "На третьем пикете этого километра",
            "Далее на четвёртом пикете", "С этого же пикета", "На шестом пикете того же километра",
            "С восьмого пикета", "А на десятом пикете"
        )
        var previous: AdvanceLimitation? = null
        for ((index, picket) in starts.withIndex()) {
            val limit = first.copy(startPicket = picket, endPicket = picket)
            assertTrue(limit.speechParts(previous, continuationIndex = index - 1).speed.startsWith(prefixes[index]))
            previous = limit
        }
        val odd = first.copy(startPicket = 10, endPicket = 9, oddDirection = true)
        val fifth = odd.copy(startPicket = 5, endPicket = 5)
        assertTrue(fifth.speechParts(odd, continuationIndex = 5).speed.startsWith("С пятого пикета"))
        assertEquals(first.speechParts(), first.speechParts(continuationIndex = 5))
    }

    // # Кодекс: проверяем, что реальные фрагменты покрывают границы километров и варианты связок.
    @Test
    fun rendersDetailedWarningsUsingPackagedBogdanClips() {
        val relativePath = "src/main/assets/bogdan_navigation_pcm.zip"
        val file = File(relativePath).takeIf { it.isFile } ?: File("app", relativePath)
        val fragments = ZipFile(file).use { archive ->
            archive.entries().asSequence().associate { entry ->
                entry.name to archive.getInputStream(entry).use { it.readBytes() }
            }
        }
        val first = AdvanceLimitation(40, 7625, 5, 7626, 6, oddDirection = false)
        val cases = listOf(
            first.speechParts(),
            first.copy(speed = 25).speechParts(first),
            first.copy(startPicket = 10, speed = 75).speechParts(first),
            first.copy(startKm = 7626, startPicket = 1).speechParts(first),
            AdvanceLimitation(15, 726, 1, 726, 1, oddDirection = false).speechParts(
                AdvanceLimitation(40, 725, 10, 726, 7, oddDirection = false)
            ),
            first.copy(startKm = 1, startPicket = 1, endKm = 10000, endPicket = 10, speed = 999).speechParts(),
            first.copy(startKm = 10000, endKm = 1, endPicket = 1, oddDirection = true).speechParts()
        )
        val next = cases[4]
        val cache = BogdanPcmCache()
        ZipFile(file).use { archive ->
            for (parts in cases) {
                for (text in listOf(parts.speed, parts.section, parts.openingWithLocation())) {
                    assertTrue(renderBogdanSpeech(text, fragments).contentEquals(cache.render(text, archive)))
                    assertTrue(cache.cachedBytes <= 4 * 1024 * 1024)
                }
            }
            val km = 265
            val limit = AdvanceLimitation(40, km, 5, km, 7, oddDirection = false)
            val text = limit.speechParts().openingWithLocation()
            val clip = FileInputStream(File(file.parentFile, "bogdan_three_digit.routepack")).use { stream ->
                spokenKilometer(km) to readContinuousKilometer(stream.channel::read, 0, km)
            }
            assertTrue(renderBogdanSpeech(text, fragments, clip).contentEquals(cache.render(text, archive, clip)))
        }
        assertEquals(
            "А на следующем, семьсот двадцать шестом километре, первом пикете " +
                "действует ограничение скорости пятнадцать километров в час.",
            next.speed
        )
        assertEquals("Длиной сто метров.", next.section)
        assertTrue(
            renderBogdanSpeech(next.section, fragments)
                .contentEquals(fragments.getValue("длиной сто метров"))
        )
        val oneAndHalf = AdvanceLimitation(55, 1235, 3, 1236, 7, oddDirection = false)
        assertTrue(
            renderBogdanSpeech("Длиной один километр пятьсот метров.", fragments)
                .contentEquals(fragments.getValue("длиной один километр пятьсот метров"))
        )
        assertTrue(oneAndHalf.speechParts().section.endsWith("Длиной один километр пятьсот метров."))
        for (km in listOf(10, 21, 100, 999, 1000, 2001, 9999, 10000)) {
            val longSection = AdvanceLimitation(40, 1, 1, km, 10, oddDirection = false)
                .speechParts().section
            assertTrue(longSection.substringAfterLast(". ").startsWith("Длиной "))
            assertTrue(renderBogdanSpeech(longSection, fragments).isNotEmpty())
        }
        for ((lastPicket, lastKm, expected) in listOf(
            Triple(10, 11, "длиной одиннадцать километров"),
            Triple(1, 12, "длиной одиннадцать километров сто метров")
        )) {
            val limit = AdvanceLimitation(40, 1, 1, lastKm, lastPicket, oddDirection = false)
            val section = limit.speechParts().section.substringAfterLast(". ")
            assertEquals(expected.replaceFirstChar { it.uppercase() } + ".", section)
            assertTrue(renderBogdanSpeech(section, fragments).contentEquals(fragments.getValue(expected)))
        }
        val shared = AdvanceLimitation(40, 6915, 2, 6915, 3, oddDirection = false)
        val samePoint = shared.copy(speed = 15)
        val nextPicket = shared.copy(speed = 75, startPicket = 3)
        val together = listOf(
            shared.speechParts(startsSharedPoint = true),
            samePoint.speechParts(shared),
            nextPicket.speechParts(samePoint)
        )
        val expectedSamePointClip = "на этом же километре и пикете также имеется " +
            "ограничение скорости пятнадцать километров в час"
        assertTrue(renderBogdanSpeech(together[1].speed, fragments).contentEquals(fragments.getValue(expectedSamePointClip)))
        val expectedNextPicketClip = "и также на данном километре , но только третьем пикете " +
            "действует ограничение скорости семьдесят пять километров в час"
        assertTrue(
            renderBogdanSpeech(together[2].speed, fragments).contentEquals(fragments.getValue(expectedNextPicketClip))
        )
        val speedWords = mapOf(
            15 to "пятнадцать", 25 to "двадцать пять", 40 to "сорок", 50 to "пятьдесят",
            55 to "пятьдесят пять", 60 to "шестьдесят", 65 to "шестьдесят пять", 70 to "семьдесят",
            75 to "семьдесят пять"
        )
        assertEquals(MyDbNameClass.ANNOUNCED_LIMITATION_SPEEDS, speedWords.keys)
        for ((speed, words) in speedWords) {
            val spokenSpeed = "$words километров в час"
            val opening = shared.copy(speed = speed).speechParts().speed
            val continuousOpening = fragments.getValue("через два километра , ограничение скорости $spokenSpeed")
            assertTrue(renderBogdanSpeech(opening, fragments).contentEquals(continuousOpening))
            val nearby = "Впереди ограничение скорости $spokenSpeed."
            assertEquals(nearby, shared.copy(speed = speed).speechParts(nearTwoKilometers = false).speed)
            val nearbyKey = "впереди ограничение скорости $spokenSpeed"
            val continuousNearby = fragments.getValue(nearbyKey)
            val endingBytes = 24_000 * Short.SIZE_BYTES
            val nearbyEnding = continuousNearby.copyOfRange(continuousNearby.size - endingBytes, continuousNearby.size)
            val originalEnding = continuousOpening.copyOfRange(continuousOpening.size - endingBytes, continuousOpening.size)
            assertTrue("The recorded ending must match for $speed km/h", nearbyEnding.contentEquals(originalEnding))
            assertTrue(renderBogdanSpeech(nearby, fragments).contentEquals(continuousNearby))
            val detailedNearby = shared.copy(speed = speed).speechParts(nearTwoKilometers = false)
            val usedClips = mutableListOf<String>()
            renderBogdanSpeech(detailedNearby.openingWithLocation(), fragments.keys, null) { clip ->
                usedClips.add(clip)
                fragments.getValue(clip)
            }
            assertEquals(nearbyKey, usedClips.first())
            val continuousLimit = fragments.getValue("действует ограничение скорости $spokenSpeed")
            val laterPicket = shared.copy(speed = speed, startPicket = 3)
            val audio = renderBogdanSpeech(laterPicket.speechParts(shared).speed, fragments)
            if (speed != 75) {
                val prefix = fragments.getValue("и также на данном километре , но только третьем пикете")
                assertTrue(audio.contentEquals(prefix + ByteArray(576) + continuousLimit))
            }
            val nextKm = laterPicket.copy(startKm = 6916, endKm = 6916)
            val nextKmAudio = renderBogdanSpeech(nextKm.speechParts(shared).speed, fragments)
            val nextKmLimit = nextKmAudio.copyOfRange(nextKmAudio.size - continuousLimit.size, nextKmAudio.size)
            assertTrue(nextKmLimit.contentEquals(continuousLimit))
            for (variant in 1..6) {
                val variations = listOf(laterPicket, shared.copy(speed = speed)).map { limit ->
                    limit.speechParts(shared, continuationIndex = variant)
                }
                for (parts in variations) {
                    assertTrue(renderBogdanSpeech(parts.speed, fragments).isNotEmpty())
                    assertTrue(renderBogdanSpeech(parts.section, fragments).isNotEmpty())
                }
            }
        }
        for (speech in cases + together) {
            assertTrue(renderBogdanSpeech(speech.speed, fragments).isNotEmpty())
            assertTrue(renderBogdanSpeech(speech.section, fragments).isNotEmpty())
        }

        val example = shared.copy(startKm = 6908, startPicket = 10, endKm = 6908, endPicket = 9, oddDirection = true)
        val opening = example.speechParts(startsSharedPoint = true)
        assertTrue(opening.joinLocation)
        assertTrue(opening.openingWithLocation().contains(
            "сорок километров в час на шесть тысяч, девятьсот восьмом километре, десятом пикете"
        ))
        assertTrue(fragments.getValue("на шесть тысяч , девятьсот восьмом километре , десятом пикете").isNotEmpty())
        assertTrue(renderBogdanSpeech(opening.openingWithLocation(), fragments).isNotEmpty())
    }

    @Test
    fun spellsRoundKilometersAndSinglePickets() {
        val limit = AdvanceLimitation(25, 7000, 10, 7000, 10, oddDirection = true)
        assertTrue(limit.speechParts().section.contains("На семитысячном километре, десятом пикете"))
        assertTrue(limit.speechParts().section.endsWith("сто метров."))
        assertTrue(limit.copy(startKm = 7620, endKm = 7620).speechParts().section.contains("На семь тысяч, шестьсот, двадцатом"))
        assertTrue(limit.copy(startKm = 10000, endKm = 10000).speechParts().section.contains("На десятитысячном"))
    }

    @Test
    fun spellsThousandsInFullAndKeepsTheGrammaticalEnding() {
        val examples = mapOf(
            6908 to "шесть тысяч, девятьсот восьмом",
            7200 to "семь тысяч, двухсотом",
            7201 to "семь тысяч, двести первом",
            7008 to "семь тысяч, восьмом",
            7288 to "семь тысяч, двести, восемьдесят восьмом",
            9802 to "девять тысяч, восемьсот втором",
            121 to "сто двадцать первом",
            235 to "двести тридцать пятом",
            265 to "двести шестьдесят пятом",
            317 to "триста семнадцатом",
            455 to "четыреста пятьдесят пятом",
            938 to "девятьсот тридцать восьмом",
            4317 to "четыре тысячи, триста семнадцатом",
            9440 to "девять тысяч, четыреста, сороковом"
        )
        for ((km, spoken) in examples) {
            val limit = AdvanceLimitation(40, km, 10, km, 9, oddDirection = true)
            assertTrue(limit.speechParts().section.startsWith("На $spoken километре, десятом пикете"))
        }
    }

    @Test
    fun allPartsOfALengthRunTogetherWithoutInsertedSilence() {
        val prefix = byteArrayOf(100, 4)
        val number = byteArrayOf(110, 4)
        val unit = byteArrayOf(120, 4)
        val remainder = byteArrayOf(125, 4)
        val bank = mapOf(
            "длиной двадцать" to prefix, "один" to number, "километр" to unit, "сто метров" to remainder
        )
        assertTrue(
            renderBogdanSpeech("Длиной двадцать один километр сто метров.", bank)
                .contentEquals(prefix + number + unit + remainder)
        )
    }

    @Test
    fun rendersEveryKilometerUsingPackagedFragmentKeys() {
        val fragments = ZipFile(File("src/main/assets/bogdan_navigation_pcm.zip")).use { archive ->
            archive.entries().asSequence().filterNot { it.isDirectory }
                .associate { it.name to byteArrayOf(100, 0) }
        }
        for (km in 1..9999) {
            val picket = (km - 1) % 10 + 1
            val limit = AdvanceLimitation(40, km, picket, km, picket, oddDirection = false)
            assertTrue("Километр $km", renderBogdanSpeech(limit.speechParts().openingWithLocation(), fragments).isNotEmpty())
        }
    }

    @Test
    fun playsEachCompoundThreeDigitKilometerAsOneClip() {
        val fragments = ZipFile(File("src/main/assets/bogdan_navigation_pcm.zip")).use { archive ->
            archive.entries().asSequence().filterNot { it.isDirectory }
                .associate { it.name to byteArrayOf(100, 0) }
        }
        FileInputStream("src/main/assets/bogdan_three_digit.routepack").use { stream ->
            for (km in (100..999).filter(::usesContinuousKilometer)) {
                val pcm = readContinuousKilometer(stream.channel::read, 0, km)
                assertTrue("Километр $km", pcm.size > 18_000 && pcm.size % 2 == 0)
                val limit = AdvanceLimitation(40, km, 10, km, 10, oddDirection = false)
                val phrase = limit.speechParts().openingWithLocation()
                val clip = spokenKilometer(km) to pcm
                assertTrue("Километр $km", renderBogdanSpeech(phrase, fragments, clip).size > 18_000)
                val previous = limit.copy(startKm = km - 1, endKm = km - 1)
                assertTrue("Переход на $km", renderBogdanSpeech(
                    limit.speechParts(previous).speed, fragments, clip
                ).size > 18_000)
            }
        }
    }
}
