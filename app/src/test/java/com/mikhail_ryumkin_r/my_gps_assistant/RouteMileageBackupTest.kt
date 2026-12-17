package com.mikhail_ryumkin_r.my_gps_assistant

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageBackupRoute
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.MileageMark
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageBackup
import com.mikhail_ryumkin_r.my_gps_assistant.location.locationService.RouteMileageCorrections
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RouteMileageBackupTest {
    @get:Rule val folder = TemporaryFolder()
    private val vladivostok = TrackItemChet(
        1, "Москва — Владивосток", "30",
        "52.0,113.0,10000/52.1,113.1,20000/52.2,113.2,30000/",
    )

    @Test
    fun backupRestoresAfterReimportWithDifferentLocalIdsAndFiles() {
        val sourceDirectory = folder.newFolder()
        val source = LongTrack.import(sourceDirectory, TrackFileFormat.encode(vladivostok).reader()) {}
        val copied = LongTrack.import(folder.root, TrackFileFormat.encode(vladivostok).reader()) {}
        val backup = RouteMileageBackup(
            MileageBackupRoute.forTrack(sourceDirectory, source.copy(id = 1)) {},
            listOf(MileageMark(10000), MileageMark(20000, 20120), MileageMark(30000, 30100, true)),
        )
        val restored = RouteMileageBackup.readFrom(encode(backup).inputStream())

        assertEquals(backup.marks, restored.marks)
        assertFalse(source.geoPoints == copied.geoPoints)
        assertTrue(restored.route.matches(MileageBackupRoute.forTrack(folder.root, copied.copy(id = 9)) {}))
        assertTrue(restored.route.matches(MileageBackupRoute.forTrack(folder.root, vladivostok) {}))
    }

    @Test
    fun differentRoutesCannotUseBackupEvenWithSharedSectionOrTitle() {
        val zabaykalsk = vladivostok.copy(
            id = 2,
            title = "Москва — Забайкальск",
            geoPoints = "52.0,113.0,10000/52.1,113.1,20000/51.9,113.2,30000/",
        )
        val source = MileageBackupRoute.forTrack(folder.root, vladivostok) {}
        assertFalse(source.matches(MileageBackupRoute.forTrack(folder.root, zabaykalsk) {}))
        assertFalse(source.matches(MileageBackupRoute.forTrack(folder.root, zabaykalsk.copy(title = vladivostok.title)) {}))
        assertFalse(source.matches(MileageBackupRoute.forTrack(folder.root, vladivostok.copy(title = zabaykalsk.title)) {}))
    }

    @Test
    fun mergeKeepsExistingMarksWithPriorityOverConflictingImports() {
        val backup = RouteMileageBackup(
            MileageBackupRoute.forTrack(folder.root, vladivostok) {},
            listOf(MileageMark(10000, 10020), MileageMark(10010, 10030)),
        )
        val existing = listOf(MileageMark(10000, 10040))
        val additions = backup.additionalMarks(existing)
        assertEquals(listOf(MileageMark(10010, 10030)), additions)
        val merged = additions + existing
        assertTrue(RouteMileageCorrections.isValid(merged))
        assertEquals(merged, RouteMileageBackup.readFrom(encode(backup.copy(marks = merged)).inputStream()).marks)
        val corrections = RouteMileageCorrections(merged)
        assertTrue(corrections.uses(existing.single()))
        assertFalse(corrections.uses(additions.single()))
    }

    @Test
    fun incompleteOrInvalidFilesCannotBeImported() {
        val backup = RouteMileageBackup(
            MileageBackupRoute.forTrack(folder.root, vladivostok) {},
            listOf(MileageMark(10000, 10010)),
        )
        val file = encode(backup)
        assertThrows(EOFException::class.java) {
            RouteMileageBackup.readFrom(file.copyOf(file.size - 1).inputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            RouteMileageBackup.readFrom((file + 0.toByte()).inputStream())
        }
    }

    @Test
    fun backupPreservesTwoSectionsAndReadsOldUnassignedMarks() {
        val route = MileageBackupRoute.forTrack(folder.root, vladivostok) {}
        val legacyBytes = ByteArrayOutputStream().apply {
            DataOutputStream(this).use { output ->
                output.writeInt(0x524D494C)
                output.writeInt(1)
                output.writeUTF(route.title)
                output.write(route.pointsDigest)
                output.writeInt(1)
                output.writeInt(8001)
                output.writeInt(8121)
                output.writeBoolean(false)
            }
        }.toByteArray()
        val legacy = RouteMileageBackup.readFrom(legacyBytes.inputStream()).marks.single()
        assertEquals(MileageMark(8001, 8121), legacy)
        val common = legacy.copy(section = 0)
        val branch = MileageMark(8001, 7951, section = 1)
        val backup = RouteMileageBackup(route, listOf(common, branch))
        val restored = RouteMileageBackup.readFrom(encode(backup).inputStream())
        assertEquals(listOf(common, branch), restored.marks)
        assertEquals(listOf(branch), restored.additionalMarks(listOf(common)))
    }

    private fun encode(backup: RouteMileageBackup): ByteArray =
        ByteArrayOutputStream().apply { backup.writeTo(this) }.toByteArray()
}
