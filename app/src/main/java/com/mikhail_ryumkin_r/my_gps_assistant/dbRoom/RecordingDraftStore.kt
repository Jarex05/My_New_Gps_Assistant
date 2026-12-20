package com.mikhail_ryumkin_r.my_gps_assistant.dbRoom

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal class RecordingDraftStore(private val dao: DaoInterface) {
    private val writes = Channel<Write>(64)
    @Volatile private var writeFailed = false
    data class Status(val lastMeters: Float?, val incomplete: Boolean, val gaps: List<RecordingDraftGap>)

    private sealed interface Write {
        data class Point(val point: RecordingDraftPoint) : Write
        data class Gap(val gap: RecordingDraftGap) : Write
        data class Barrier(val reached: CompletableDeferred<Unit>) : Write
    }

    init {
        // Keep writes alive while a service or screen is closing, and persist the points in GPS order.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (write in writes) {
                try {
                    when (write) {
                        is Write.Barrier -> write.reached.complete(Unit)
                        is Write.Point -> if (!writeFailed) dao.appendRecordingDraftPoint(write.point)
                        is Write.Gap -> if (!writeFailed) dao.appendRecordingDraftGap(write.gap)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    writeFailed = true
                    Log.w("RecordingDraftStore", "Не удалось обновить черновик маршрута", e)
                }
            }
        }
    }

    fun append(point: RecordingDraftPoint): Boolean =
        !writeFailed && writes.trySend(Write.Point(point)).isSuccess

    fun appendGap(gap: RecordingDraftGap): Boolean =
        !writeFailed && writes.trySend(Write.Gap(gap)).isSuccess

    suspend fun status(): Status {
        awaitWrites()
        val meters = dao.lastRecordingDraftMeters()
        val status = Status(meters, writeFailed, if (meters == null) emptyList() else dao.recordingDraftGaps())
        if (meters == null) writeFailed = false
        return status
    }

    suspend fun save(title: String) {
        awaitWrites()
        dao.saveRecordingDraft(title)
        writeFailed = false
    }

    suspend fun discard() {
        awaitWrites()
        dao.discardRecordingDraft()
        writeFailed = false
    }

    private suspend fun awaitWrites() {
        val reached = CompletableDeferred<Unit>()
        writes.send(Write.Barrier(reached))
        reached.await()
    }
}
