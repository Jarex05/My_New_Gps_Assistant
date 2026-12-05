package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.AdvanceLimitation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Codex: проверяем склонение и длину участка с учётом обоих граничных пикетов в обоих направлениях.
class AdvanceLimitationTest {
    @Test
    fun spellsCompositeKilometerAndLength() {
        val limit = AdvanceLimitation(40, 7625, 5, 7626, 6, oddDirection = false)
        assertTrue(limit.isValid())
        val speech = limit.speechParts()
        assertEquals("Впереди ограничение скорости сорок километров в час.", speech.speed)
        assertEquals(
            "На семь тысяч шестьсот двадцать пятом километре, " +
                "на пятом пикете. Ограничение действует один километр двести метров.",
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

    // Codex: проверяем учёт конечного пикета внутри километра и на границе километров.
    @Test
    fun countsBothBoundaryPicketsWithinAndAcrossKilometers() {
        val two = AdvanceLimitation(40, 6915, 2, 6915, 3, oddDirection = false)
        val three = two.copy(endPicket = 4)
        val threeOdd = three.copy(startPicket = 4, endPicket = 2, oddDirection = true)
        val across = two.copy(startPicket = 3, endKm = 6916)
        assertTrue(two.speechParts().section.endsWith("Ограничение действует двести метров."))
        assertTrue(three.speechParts().section.endsWith("Ограничение действует триста метров."))
        assertTrue(threeOdd.speechParts().section.endsWith("Ограничение действует триста метров."))
        assertTrue(across.speechParts().section.endsWith("Ограничение действует один километр сто метров."))
    }

    @Test
    fun spellsRoundKilometersAndSinglePickets() {
        val limit = AdvanceLimitation(25, 7000, 10, 7000, 10, oddDirection = true)
        assertTrue(limit.speechParts().section.contains("На семитысячном километре, на десятом пикете"))
        assertTrue(limit.speechParts().section.endsWith("сто метров."))
        assertTrue(limit.copy(startKm = 7620, endKm = 7620).speechParts().section.contains("На семь тысяч шестьсот двадцатом"))
        assertTrue(limit.copy(startKm = 10000, endKm = 10000).speechParts().section.contains("На десятитысячном"))
    }
}
