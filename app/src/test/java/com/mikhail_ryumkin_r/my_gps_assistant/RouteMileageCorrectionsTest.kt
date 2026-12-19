package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageSnapshot
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.KlubMileage
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.LiveMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.EvenRoutePicket
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageCorrections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMileageCorrectionsTest {
    @Test
    fun repeatedStepsUseTheDisplayedReadingButKeepTheOriginalPosition() {
        val first = MileageSnapshot(6911235f, null, null)
        assertEquals(6911235, first.displayedMeters)
        val old = first.mark.copy(referenceMeters = first.displayedMeters + 100)
        val second = MileageSnapshot(6917464f, null, 6917564.0)
        val entered = KlubMileage.at(second.displayedMeters).shiftedBy(10)!!
        assertEquals(KlubMileage(6917, 574), entered)
        val mark = second.mark.copy(referenceMeters = entered.routeMeters)
        assertEquals(6917464, mark.routeMeters)
        val saved = RouteMileageCorrections(listOf(old, mark))
        assertEquals(6922574.0, saved.correctedMeters(6922464.0), 0.001)
        val partial = MileageSnapshot(6917464f, 1, 6917514.7)
        assertEquals(6917515, partial.displayedMeters)
        assertEquals(1, partial.mark.section)
    }

    @Test
    fun quickStepsCarryAndBorrowAcrossKilometersAndStopAtFieldLimits() {
        val start = KlubMileage(6917, 964)
        val next = start.shiftedBy(50)!!
        assertEquals(KlubMileage(6918, 14), next)
        assertEquals(KlubMileage(6918, 64), next.shiftedBy(50))
        assertEquals(KlubMileage(6917, 904), start.shiftedBy(-50)!!.shiftedBy(-10))
        assertEquals(start, next.shiftedBy(-20)!!.shiftedBy(-30))
        assertEquals(null, KlubMileage(0, 9).shiftedBy(-10))
        assertEquals(null, KlubMileage(9999, 990).shiftedBy(10))
    }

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
    fun draftsAreIgnoredAndOuterCorrectionHoldsOverLongDistances() {
        val corrections = RouteMileageCorrections(
            listOf(MileageMark(9_000), MileageMark(10_000, 10_200), MileageMark(11_000))
        )
        assertEquals(9_200.0, corrections.correctedMeters(9_000.0), 0.0001)
        assertEquals(9_700.0, corrections.correctedMeters(9_500.0), 0.0001)
        assertEquals(10_200.0, corrections.correctedMeters(10_000.0), 0.0001)
        assertEquals(10_700.0, corrections.correctedMeters(10_500.0), 0.0001)
        assertEquals(310_200.0, corrections.correctedMeters(310_000.0), 0.0001)
    }

    @Test
    fun savedEditsBlendIntoTheSameTripInEitherDirection() {
        val saved = RouteMileageCorrections(listOf(MileageMark(10_000, 10_150)))
        for (direction in listOf(1, -1)) {
            val live = LiveMileageCorrections()
            assertEquals(10_000.0, live.read(10_000.0, null), 0.0001)
            live.update(saved, 10_000.0, null)
            assertEquals(10_000.0, live.read(10_000.0, null), 0.0001)
            val middle = 10_000.0 + direction * 250
            assertEquals(middle + 75, live.read(middle, null), 0.0001)
            val end = 10_000.0 + direction * 500
            assertEquals(end + 150, live.read(end, null), 0.0001)
            assertEquals(end + 150, LiveMileageCorrections(saved).read(end, null), 0.0001)
        }
    }

    @Test
    fun newMarksFitBetweenOlderMarksAndStopAtSectionBoundaries() {
        val marks = listOf(
            MileageMark(5_000, 5_150, section = 0),
            MileageMark(10_000, 10_150, section = 0),
            MileageMark(9_000, 9_130, section = 0),
            MileageMark(4_000, 4_090, section = 0),
        )
        val corrections = RouteMileageCorrections(marks, listOf(0..12_000, 0..12_000))
        assertEquals(4_620.0, corrections.correctedMeters(4_500.0, 0), 0.0001)
        assertEquals(9_640.0, corrections.correctedMeters(9_500.0, 0), 0.0001)
        assertEquals(9_500.0, corrections.correctedMeters(9_500.0, 1), 0.0001)
    }

    @Test
    fun newestKlubReadingTakesPrecedenceWithoutRemovingOlderMarks() {
        val older = MileageMark(6_913_540, 6_913_550)
        val newest = MileageMark(6_913_562, 6_913_500)
        val later = MileageMark(6_915_000, 6_915_030)
        val marks = listOf(older, later, newest)
        assertTrue(RouteMileageCorrections.isValid(marks))
        val corrections = RouteMileageCorrections(marks)
        assertFalse(corrections.uses(older))
        assertTrue(corrections.uses(newest))
        assertTrue(corrections.uses(later))
        assertEquals(6_913_500.0, corrections.correctedMeters(6_913_562.0), 0.0)
        assertEquals(6_913_562.0, corrections.originalMeters(6_913_500.0), 0.0)
        assertTrue(RouteMileageCorrections(marks - newest).uses(older))

        val equalReading = newest.copy(referenceMeters = older.referenceMeters)
        assertTrue(RouteMileageCorrections.isValid(listOf(older, equalReading)))
        assertFalse(RouteMileageCorrections(listOf(older, equalReading)).uses(older))
    }
}
