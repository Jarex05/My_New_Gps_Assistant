package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.fragments.redacktorValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedacktorValidationTest {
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
