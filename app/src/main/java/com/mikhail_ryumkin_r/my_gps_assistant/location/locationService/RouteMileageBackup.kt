package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import com.mikhail_ryumkin_r.my_gps_assistant.dbRoom.TrackItemChet
import com.mikhail_ryumkin_r.my_gps_assistant.utils.LongTrack
import com.mikhail_ryumkin_r.my_gps_assistant.utils.TrackFileFormat
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

internal class MileageBackupRoute(val title: String, val pointsDigest: ByteArray) {
    fun matches(other: MileageBackupRoute): Boolean =
        title == other.title && pointsDigest.contentEquals(other.pointsDigest)

    companion object {
        fun forTrack(filesDir: File, track: TrackItemChet, checkActive: () -> Unit): MileageBackupRoute {
            val digest = MessageDigest.getInstance("SHA-256")
            val file = LongTrack.fileFor(filesDir, track.geoPoints)
            if (file != null) {
                LongTrack.updatePointsDigest(file, digest, checkActive)
            } else {
                val pointBytes = ByteBuffer.allocate(3 * Double.SIZE_BYTES)
                val points = track.geoPoints.splitToSequence('/').filter { it.isNotBlank() }.iterator()
                require(points.hasNext())
                for (text in points) {
                    checkActive()
                    val point = TrackFileFormat.parsePoint(text)
                    pointBytes.clear()
                    pointBytes.putDouble(point.latitude).putDouble(point.longitude).putDouble(point.distance)
                    digest.update(pointBytes.array())
                }
            }
            return MileageBackupRoute(track.title.trim(), digest.digest())
        }
    }
}

internal data class RouteMileageBackup(val route: MileageBackupRoute, val marks: List<MileageMark>) {
    fun additionalMarks(existing: List<MileageMark>): List<MileageMark> {
        val positions = existing.mapTo(HashSet()) { it.position }
        return marks.filterNot { it.position in positions }
    }

    fun writeTo(destination: OutputStream) {
        require(marks.size <= MAX_MARKS && RouteMileageCorrections.isValid(marks))
        require(route.title.isNotBlank() && route.pointsDigest.size == DIGEST_BYTES)
        val output = DataOutputStream(destination)
        output.writeInt(MAGIC)
        output.writeInt(VERSION)
        output.writeUTF(route.title)
        output.write(route.pointsDigest)
        output.writeInt(marks.size)
        for (mark in marks) {
            output.writeInt(mark.routeMeters)
            output.writeInt(mark.referenceMeters ?: -1)
            output.writeBoolean(mark.referenceNeedsReview)
            output.writeInt(mark.section ?: -1)
        }
    }

    companion object {
        const val FILE_EXTENSION = ".relis-mileage"
        private const val MAGIC = 0x524D494C
        private const val VERSION = 2
        private const val DIGEST_BYTES = 32
        private const val MAX_MARKS = 100_000

        fun readFrom(source: InputStream): RouteMileageBackup {
            val input = DataInputStream(source)
            require(input.readInt() == MAGIC)
            val version = input.readInt()
            require(version in 1..VERSION)
            val title = input.readUTF()
            require(title.isNotBlank())
            val digest = ByteArray(DIGEST_BYTES).also(input::readFully)
            val count = input.readInt()
            require(count in 0..MAX_MARKS)
            val marks = List(count) {
                val position = input.readInt()
                val reference = input.readInt()
                val needsReview = input.readBoolean()
                val section = if (version >= 2) input.readInt().takeUnless { it == -1 } else null
                MileageMark(position, reference.takeUnless { it == -1 }, needsReview, section)
            }
            require(input.read() == -1 && RouteMileageCorrections.isValid(marks))
            return RouteMileageBackup(MileageBackupRoute(title, digest), marks)
        }
    }
}
