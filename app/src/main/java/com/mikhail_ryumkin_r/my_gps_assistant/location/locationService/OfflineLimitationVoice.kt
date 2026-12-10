package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// # Кодекс: собираем переменные фразы из записей Богдана и воспроизводим их без системного TTS.
internal class OfflineLimitationVoice(private val context: Context) {
    private var fragments: Map<String, ByteArray>? = null
    private var pending: Playback? = null
    private var generation = 0

    private class Playback(val track: AudioTrack, val result: CompletableDeferred<Boolean>)

    suspend fun speak(text: String): Boolean {
        stop()
        val request = generation
        return try {
            val cached = fragments
            val bank = cached ?: withContext(Dispatchers.IO) { readFragments() }
            val pcm = withContext(Dispatchers.Default) { renderBogdanSpeech(text, bank) }
            if (request != generation || pcm.isEmpty()) return false
            fragments = bank
            play(pcm)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Не удалось воспроизвести подробное предупреждение голосом Богдана", e)
            false
        }
    }

    private fun readFragments(): Map<String, ByteArray> =
        ZipInputStream(context.assets.open("bogdan_navigation_pcm.zip").buffered()).use { archive ->
            buildMap {
                while (true) {
                    val entry = archive.nextEntry ?: break
                    if (!entry.isDirectory) put(entry.name, archive.readBytes())
                    archive.closeEntry()
                }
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
    }
}

private const val BOGDAN_SAMPLE_RATE = 24_000
private val spokenToken = Regex("[а-яё]+|[.,—]")
private val kilometerThousands = setOf("тысяча", "тысячи", "тысяч")
private val kilometerHundreds = setOf(
    "сто", "двухсот", "трёхсот", "четырёхсот", "пятьсот", "шестьсот", "семьсот", "восемьсот", "девятьсот"
)

// # Кодекс: длинные фрагменты приоритетнее отдельных слов, чтобы сохранять естественные связки.
internal fun renderBogdanSpeech(text: String, fragments: Map<String, ByteArray>): ByteArray {
    if (text.any(Char::isDigit)) throw IOException("Все числа в озвучке должны быть записаны словами")
    val tokens = spokenToken.findAll(text.lowercase(Locale.ROOT)).map { it.value }.toList()
    val kilometerOrdinal = (tokens.indexOf("километре") - 1).takeIf { index ->
        index >= 0 && tokens[index] != "же" && tokens[index] != "данном"
    }
    val locationStart = kilometerOrdinal?.let { tokens.subList(0, it).lastIndexOf("на") } ?: -1
    val locationEnd = if (locationStart >= 0) tokens.indexOf("пикете") else -1
    val maxWords = fragments.keys.maxOfOrNull { key -> key.count { it == ' ' } + 1 } ?: return byteArrayOf()
    val output = ByteArrayOutputStream()
    var index = 0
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
            index++
            continue
        }
        val remaining = minOf(tokens.size - index, maxWords)
        val count = (remaining downTo 1).firstOrNull {
            tokens.subList(index, index + it).joinToString(" ") in fragments
        } ?: throw IOException("Нет фрагмента озвучки: $word")
        val key = tokens.subList(index, index + count).joinToString(" ")
        val pcm = fragments.getValue(key)
        val next = index + count
        val joinsLocation = next in locationStart..locationEnd
        // # Кодекс: убираем тишину на стыках слов внутри адреса, сохраняя межфразовые паузы.
        output.writeSpeechClip(
            pcm,
            trimStart = index in locationStart..locationEnd,
            trimEnd = joinsLocation,
            soften = index == kilometerOrdinal
        )
        index += count
        if (!joinsLocation && index < tokens.size && tokens[index].first().isLetter()) {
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
