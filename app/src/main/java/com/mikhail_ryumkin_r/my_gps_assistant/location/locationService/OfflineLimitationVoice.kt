package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Locale
import java.util.zip.InflaterInputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// # Кодекс: собираем переменные фразы из записей Богдана и воспроизводим их без системного TTS.
internal class OfflineLimitationVoice(private val context: Context) {
    private var fragments: BogdanPcmCache? = null
    private var pending: Playback? = null
    private var generation = 0

    private class Playback(val track: AudioTrack, val result: CompletableDeferred<Boolean>)

    suspend fun prepare() {
        try {
            withContext(Dispatchers.IO) { openFragmentArchive().close() }
        } catch (e: IOException) {
            Log.w(TAG, "Не удалось подготовить банк озвучивания", e)
        }
    }

    suspend fun speak(text: String, kilometer: Int? = null, canStart: suspend () -> Boolean = { true }): Boolean {
        stop()
        val request = generation
        return try {
            val cache = fragments ?: BogdanPcmCache().also { fragments = it }
            val continuous = if (kilometer != null && usesContinuousKilometer(kilometer)) {
                val phrase = spokenKilometer(kilometer)
                if (text.contains(phrase, ignoreCase = true)) {
                    withContext(Dispatchers.IO) {
                        context.assets.openFd("bogdan_three_digit.routepack").use { asset ->
                            asset.createInputStream().use { stream ->
                                phrase to readContinuousKilometer(stream.channel::read, asset.startOffset, kilometer)
                            }
                        }
                    }
                } else null
            } else null
            val pcm = withContext(Dispatchers.IO) {
                openFragmentArchive().use { archive -> cache.render(text, archive, continuous) }
            }
            if (request != generation || pcm.isEmpty() || !canStart() || request != generation) return false
            play(pcm)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Не удалось воспроизвести подробное предупреждение голосом Богдана", e)
            false
        }
    }

    // # Кодекс: копируем исходный ZIP на диск, чтобы читать отдельные записи по индексу.
    private suspend fun openFragmentArchive(): ZipFile = archiveLock.withLock {
        val apk = File(context.applicationInfo.sourceDir)
        val name = "bogdan-pcm-${apk.lastModified()}-${apk.length()}.zip"
        val cached = File(context.cacheDir, name)
        if (cached.isFile) {
            try {
                return@withLock ZipFile(cached)
            } catch (_: ZipException) {
                cached.delete()
            }
        }
        val staging = File.createTempFile("bogdan-pcm-", ".tmp", context.cacheDir)
        try {
            val job = currentCoroutineContext()
            context.assets.open("bogdan_navigation_pcm.zip").use { input ->
                staging.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        job.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                }
            }
            job.ensureActive()
            if (!staging.renameTo(cached)) throw IOException("Не удалось сохранить банк озвучивания")
            val archive = ZipFile(cached)
            context.cacheDir.listFiles()?.forEach { old ->
                if (old != cached && old.name.startsWith("bogdan-pcm-") && old.extension == "zip") old.delete()
            }
            archive
        } finally {
            staging.delete()
        }
    }

    private suspend fun play(pcm: ByteArray): Boolean {
        val frames = pcm.size / 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(BOGDAN_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size)
            .build()
        val playback = Playback(track, CompletableDeferred())
        pending = playback
        return try {
            if (track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING) != pcm.size) return false
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(track: AudioTrack) {
                    playback.result.complete(true)
                }

                override fun onPeriodicNotification(track: AudioTrack) = Unit
            })
            if (track.setNotificationMarkerPosition(frames) != AudioTrack.SUCCESS) return false
            track.play()
            val timeout = frames * 1000L / BOGDAN_SAMPLE_RATE + 1500L
            withTimeoutOrNull(timeout) { playback.result.await() }
                ?: (track.playbackHeadPosition >= frames)
        } finally {
            if (pending === playback) release(playback)
        }
    }

    fun stop() {
        generation++
        pending?.let(::release)
    }

    private fun release(playback: Playback) {
        pending = null
        playback.result.complete(false)
        playback.track.release()
    }

    fun close() {
        stop()
        fragments = null
    }

    private companion object {
        const val TAG = "OfflineLimitationVoice"
        val archiveLock = Mutex()
    }
}

internal fun usesContinuousKilometer(km: Int): Boolean = km in 100..999 && km % 100 != 0

// # Кодекс: загружаем одну цельную запись трёхзначного номера по смещениям в начале файла.
internal fun readContinuousKilometer(
    read: (ByteBuffer, Long) -> Int,
    startOffset: Long,
    km: Int
): ByteArray {
    require(usesContinuousKilometer(km))
    fun readBytes(count: Int, offset: Long): ByteArray {
        val buffer = ByteBuffer.allocate(count)
        while (buffer.hasRemaining()) {
            if (read(buffer, startOffset + offset + buffer.position()) <= 0) throw EOFException()
        }
        return buffer.array()
    }
    val offsets = ByteBuffer.wrap(readBytes(8, (km - 100) * 4L))
    val start = offsets.int
    val end = offsets.int
    if (start < 3604 || end <= start || end - start > 240_000) {
        throw IOException("Некорректная запись километра $km")
    }
    return InflaterInputStream(ByteArrayInputStream(readBytes(end - start, start.toLong()))).use { it.readBytes() }
}

private const val BOGDAN_SAMPLE_RATE = 24_000
private val spokenToken = Regex("[а-яё]+|[.,—]")
private val kilometerThousands = setOf("тысяча", "тысячи", "тысяч")
private val kilometerHundreds = setOf(
    "сто", "двести", "триста", "четыреста", "пятьсот", "шестьсот", "семьсот", "восемьсот", "девятьсот"
)

// # Кодекс: длинные фрагменты приоритетнее отдельных слов, чтобы сохранять естественные связки.
internal fun renderBogdanSpeech(
    text: String,
    fragments: Map<String, ByteArray>,
    continuousKilometer: Pair<String, ByteArray>? = null
): ByteArray = renderBogdanSpeech(text, fragments.keys, continuousKilometer, fragments::getValue)

internal fun renderBogdanSpeech(
    text: String,
    fragmentNames: Set<String>,
    continuousKilometer: Pair<String, ByteArray>?,
    readFragment: (String) -> ByteArray,
): ByteArray {
    if (text.any(Char::isDigit)) throw IOException("Все числа в озвучке должны быть записаны словами")
    val tokens = spokenToken.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()
    val nearbyOpeningEnd = if (tokens.take(3) == listOf("впереди", "ограничение", "скорости")) {
        tokens.indexOf("час").takeIf { it > 3 && tokens[it - 1] == "в" } ?: -1
    } else -1
    val kilometerOrdinal = (tokens.indexOf("километре") - 1).takeIf { index ->
        index >= 0 && tokens[index] != "же" && tokens[index] != "данном"
    }
    val locationStart = kilometerOrdinal?.let { tokens.subList(0, it).lastIndexOf("на") } ?: -1
    val locationEnd = if (locationStart >= 0) tokens.indexOf("пикете") else -1
    val continuousWords = continuousKilometer?.first?.split(' ').orEmpty()
    val continuousStart = tokens.indexOf("километре") + 1 - continuousWords.size
    val maxWords = fragmentNames.maxOfOrNull { key -> key.count { it == ' ' } + 1 } ?: return byteArrayOf()
    val output = ByteArrayOutputStream()
    var index = 0
    var inLength = false
    while (index < tokens.size) {
        val word = tokens[index]
        val previous = tokens.getOrNull(index - 1)
        val pause = when (word) {
            "." -> 180
            // # Кодекс: в адресе сотни отделяем меньшей паузой, чем тысячи.
            "," if index in locationStart..locationEnd -> when (previous) {
                in kilometerThousands -> 55
                in kilometerHundreds -> 22
                "километре" -> 100
                else -> 70
            }
            ",", "—" -> 70
            else -> 0
        }
        if (pause != 0) {
            if (index < tokens.lastIndex) output.write(ByteArray(BOGDAN_SAMPLE_RATE * pause / 500))
            inLength = false
            index++
            continue
        }
        // # Кодекс: не захватываем начало цельного номера более коротким фрагментом с предлогом.
        val wholeKilometer = continuousKilometer != null && index == continuousStart
        val beforeKilometer = continuousKilometer != null && index < continuousStart
        val remaining = minOf(tokens.size - index, maxWords, if (beforeKilometer) continuousStart - index else maxWords)
        val count = if (wholeKilometer) continuousWords.size else (remaining downTo 1).firstOrNull {
            tokens.subList(index, index + it).joinToString(" ") in fragmentNames
        } ?: throw IOException("Нет фрагмента озвучки: $word")
        val pcm = if (wholeKilometer) checkNotNull(continuousKilometer).second
            else readFragment(tokens.subList(index, index + count).joinToString(" "))
        val next = index + count
        val joinsLocation = next in locationStart..locationEnd
        val joinsNearbyOpening = next <= nearbyOpeningEnd
        val trimsLengthStart = inLength
        inLength = inLength || word == "длиной"
        val joinsLength = inLength && tokens.getOrNull(next)?.firstOrNull()?.isLetter() == true
        // # Кодекс: убираем тишину на стыках слов внутри адреса, сохраняя межфразовые паузы.
        output.writeSpeechClip(
            pcm,
            trimStart = index in locationStart..locationEnd || trimsLengthStart || index in 1..nearbyOpeningEnd,
            trimEnd = joinsLocation || joinsLength || joinsNearbyOpening,
            soften = index == kilometerOrdinal
        )
        index += count
        if (!joinsLocation && !joinsLength && !joinsNearbyOpening &&
            index < tokens.size && tokens[index].first().isLetter()
        ) {
            output.write(ByteArray(BOGDAN_SAMPLE_RATE * 12 / 500))
        }
    }
    return output.toByteArray()
}

private fun ByteArrayOutputStream.writeSpeechClip(
    pcm: ByteArray,
    trimStart: Boolean,
    trimEnd: Boolean,
    soften: Boolean
) {
    val trimLimit = BOGDAN_SAMPLE_RATE * 2 * 120 / 1000
    val padding = BOGDAN_SAMPLE_RATE * 2 * 3 / 1000
    var start = 0
    var end = pcm.size
    if (trimStart) {
        val limit = minOf(trimLimit, end - 2)
        while (start < limit && kotlin.math.abs(pcm.sampleAt(start)) < 90) start += 2
        start = (start - padding).coerceAtLeast(0)
    }
    if (trimEnd) {
        val limit = maxOf(start + 2, end - trimLimit)
        while (end > limit && kotlin.math.abs(pcm.sampleAt(end - 2)) < 90) end -= 2
        end = (end + padding).coerceAtMost(pcm.size)
    }
    if (soften) {
        for (offset in start until end step 2) {
            val sample = pcm.sampleAt(offset) * 84 / 100
            write(sample and 0xff)
            write((sample shr 8) and 0xff)
        }
    } else {
        write(pcm, start, end - start)
    }
}

private fun ByteArray.sampleAt(offset: Int): Int =
    (this[offset].toInt() and 0xff) or (this[offset + 1].toInt() shl 8)
