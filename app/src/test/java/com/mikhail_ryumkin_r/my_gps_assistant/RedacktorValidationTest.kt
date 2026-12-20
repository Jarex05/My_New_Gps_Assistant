package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.fragments.redacktorValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedacktorValidationTest {
    @Test
    fun acceptsAtMostThreeDigitsInEitherCorrectionField() {
        for (value in listOf("0", "7", "50", "300", "900", "999")) {
            assertNull(redacktorValidationError(6999, 10, value, ""))
            assertNull(redacktorValidationError(6999, 10, "", value))
        }
        for (value in listOf("1000", "0999", "9999999999", "-1", "1.5")) {
            assertEquals(R.string.redacktor_correction_digits, redacktorValidationError(6999, 10, value, ""))
            assertEquals(R.string.redacktor_correction_digits, redacktorValidationError(6999, 10, "", value))
        }
    }

    @Test
    fun acceptsEitherCorrectionWithoutWarning() {
        assertNull(redacktorValidationError(6999, 10, "200", ""))
        assertNull(redacktorValidationError(6999, 10, "", "200"))
    }

    @Test
    fun rejectsBothCorrectionsOrNeither() {
        assertEquals(
            R.string.redacktor_single_correction,
            redacktorValidationError(6999, 10, "200", "200")
        )
        assertEquals(
            R.string.redacktor_correction_required,
            redacktorValidationError(6999, 10, "", "")
        )
    }

    @Test
    fun rejectsMissingCoordinatesAndOutOfRangePicket() {
        assertEquals(
            R.string.redacktor_coordinates_required,
            redacktorValidationError(0, 10, "200", "")
        )
        assertEquals(
            R.string.redacktor_picket_range,
            redacktorValidationError(6999, 11, "", "200")
        )
    }
}
