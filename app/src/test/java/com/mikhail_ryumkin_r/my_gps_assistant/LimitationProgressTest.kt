package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.limitationProgressPercent
import org.junit.Assert.assertEquals
import org.junit.Test

// # Кодекс: проверяем приближение, середину и конец ограничения в обоих направлениях.
class LimitationProgressTest {
    @Test
    fun fillsFromLowerToHigherKilometerOnEvenTrack() {
        fun progress(distance: Float) = limitationProgressPercent(distance, 10, 10, 11, 1, oddDirection = false, trainClearanceMeters = 0f)

        assertEquals(0, progress(7901f))
        assertEquals(0, progress(9901f))
        assertEquals(50, progress(10000f))
        assertEquals(100, progress(10099f))
        assertEquals(100, progress(10150f))
    }

    @Test
    fun fillsFromHigherToLowerKilometerOnOddTrack() {
        fun progress(distance: Float) = limitationProgressPercent(distance, 11, 1, 10, 10, oddDirection = true, trainClearanceMeters = 0f)

        assertEquals(0, progress(12099f))
        assertEquals(0, progress(10099f))
        assertEquals(50, progress(10000f))
        assertEquals(100, progress(9901f))
        assertEquals(100, progress(9850f))
    }

    @Test
    fun overlappingLimitsAtTheSameKilometerProgressIndependently() {
        // # Кодекс: сравниваем короткий и длинный участки с общим началом при одной позиции поезда.
        assertEquals(50, limitationProgressPercent(9300f, 10, 3, 10, 4, oddDirection = false, trainClearanceMeters = 0f))
        assertEquals(16, limitationProgressPercent(9300f, 10, 3, 10, 8, oddDirection = false, trainClearanceMeters = 0f))
        assertEquals(100, limitationProgressPercent(9399f, 10, 3, 10, 4, oddDirection = false, trainClearanceMeters = 0f))
        assertEquals(33, limitationProgressPercent(9399f, 10, 3, 10, 8, oddDirection = false, trainClearanceMeters = 0f))
        assertEquals(50, limitationProgressPercent(9700f, 10, 8, 10, 7, oddDirection = true, trainClearanceMeters = 0f))
        assertEquals(16, limitationProgressPercent(9700f, 10, 8, 10, 3, oddDirection = true, trainClearanceMeters = 0f))
    }

    @Test
    fun samePicketUsesItsFullSpan() {
        assertEquals(50, limitationProgressPercent(9200f + 50f, 10, 3, 10, 3, oddDirection = false, trainClearanceMeters = 0f))
        assertEquals(50, limitationProgressPercent(9200f + 50f, 10, 3, 10, 3, oddDirection = true, trainClearanceMeters = 0f))
    }

    // # Кодекс: проверяем, что полоса заполняется до выхода хвоста, в том числе при разной длине состава.
    @Test
    fun completesOnlyAfterTailClearsInBothDirections() {
        val longTrain = 80 * 14f + 50
        val shortTrain = 40 * 14f + 50
        fun even(distance: Float, train: Float = longTrain) =
            limitationProgressPercent(distance, 10, 10, 11, 1, oddDirection = false, trainClearanceMeters = train)
        fun odd(distance: Float) =
            limitationProgressPercent(distance, 11, 1, 10, 10, oddDirection = true, trainClearanceMeters = longTrain)

        assertEquals(0, even(9901f))
        assertEquals(14, even(10099f))
        assertEquals(50, even(10585f))
        assertEquals(84, even(10585f, shortTrain))
        assertEquals(100, even(10709f, shortTrain))
        assertEquals(99, even(11268f))
        assertEquals(100, even(11269f))

        assertEquals(0, odd(10099f))
        assertEquals(14, odd(9901f))
        assertEquals(50, odd(9415f))
        assertEquals(99, odd(8732f))
        assertEquals(100, odd(8731f))
    }
}
