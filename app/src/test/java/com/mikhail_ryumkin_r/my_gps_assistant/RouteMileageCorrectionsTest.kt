package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.KlubMileage
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.EvenRoutePicket
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageCorrections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMileageCorrectionsTest {
    @Test
    fun klubMileageUsesSameMetersAsRouteButDifferentKilometerNumberFromPicketAddress() {
        val cases = listOf(
            Triple(6_911_970, KlubMileage(6911, 970), EvenRoutePicket(6912, 10)),
            Triple(6_912_053, KlubMileage(6912, 53), EvenRoutePicket(6913, 1)),
        )
        for ((routeMeters, klub, picket) in cases) {
            assertEquals(klub, KlubMileage.at(routeMeters))
            assertEquals(routeMeters, klub.routeMeters)
            assertEquals(picket, EvenRoutePicket.at(routeMeters.toFloat()))
        }
    }

    @Test
    fun oldReferenceStaysAvailableForReviewWithoutApplyingItsOffset() {
        val old = MileageMark(6_911_970, 6_910_970, referenceNeedsReview = true)
        assertEquals(6_911_970, old.enteredReferenceMeters)
        val corrections = RouteMileageCorrections(listOf(old))
        assertFalse(corrections.isEnabled)
        assertEquals(6_911_970.0, corrections.correctedMeters(6_911_970.0), 0.0001)
    }

    @Test
    fun sixMarksInterpolateInEitherDirection() {
        val marks = listOf(
            MileageMark(10_000, 10_050),
            MileageMark(12_000, 12_100),
            MileageMark(14_000, 14_000),
            MileageMark(20_000, 19_980),
            MileageMark(24_000, 23_880),
            MileageMark(30_000, 30_050),
        )
        val corrections = RouteMileageCorrections(marks.reversed())
        assertTrue(RouteMileageCorrections.isValid(marks))
        val samples = listOf(
            10_000.0 to 10_050.0,
            11_000.0 to 11_075.0,
            13_000.0 to 13_050.0,
            14_000.0 to 14_000.0,
            17_000.0 to 16_990.0,
            22_000.0 to 21_930.0,
            27_000.0 to 26_965.0,
            30_000.0 to 30_050.0,
        )
        for ((raw, expected) in samples + samples.reversed()) {
            assertEquals(expected, corrections.correctedMeters(raw), 0.0001)
        }
    }

    @Test
    fun draftsAreIgnoredAndCorrectionTapersOutsideAnchors() {
        val corrections = RouteMileageCorrections(
            listOf(MileageMark(9_000), MileageMark(10_000, 10_200), MileageMark(11_000))
        )
        assertEquals(9_000.0, corrections.correctedMeters(9_000.0), 0.0001)
        assertEquals(9_600.0, corrections.correctedMeters(9_500.0), 0.0001)
        assertEquals(10_200.0, corrections.correctedMeters(10_000.0), 0.0001)
        assertEquals(10_600.0, corrections.correctedMeters(10_500.0), 0.0001)
        assertEquals(11_000.0, corrections.correctedMeters(11_000.0), 0.0001)
    }

    @Test
    fun editsApplyWhenNewCorrectionsAreLoaded() {
        val storedMarks = mutableListOf(MileageMark(10_000, 10_050))
        val currentRun = RouteMileageCorrections(storedMarks)
        storedMarks[0] = MileageMark(10_000, 10_200)
        val nextRun = RouteMileageCorrections(storedMarks)
        assertEquals(10_050.0, currentRun.correctedMeters(10_000.0), 0.0001)
        assertEquals(10_200.0, nextRun.correctedMeters(10_000.0), 0.0001)
    }

    @Test
    fun conflictingMarksCannotReverseMileage() {
        assertFalse(RouteMileageCorrections.isValid(
            listOf(MileageMark(10_000, 10_500), MileageMark(10_400, 10_300))
        ))
        assertFalse(RouteMileageCorrections.isValid(
            listOf(MileageMark(10_000, 10_500), MileageMark(10_100, 10_500))
        ))
    }
}
