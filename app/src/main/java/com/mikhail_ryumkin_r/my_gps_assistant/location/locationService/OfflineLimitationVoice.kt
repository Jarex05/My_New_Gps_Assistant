package com.mikhail_ryumkin_r.my_gps_assistant.location.locationService

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

// Codex: выбираем установленный русский голос, которому не требуется интернет.
internal class OfflineLimitationVoice(context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var nextId = 0
    private data class PendingSpeech(
        val id: String,
        val result: CompletableDeferred<Boolean>,
        val onStarted: () -> Unit
    )

    private var pending: PendingSpeech? = null

    init {
        try {
            engine = TextToSpeech(context) { status -> main.post { configure(status) } }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Движок озвучки недоступен", e)
        }
    }

    private fun configure(status: Int) {
        val tts = engine ?: return
        if (status != TextToSpeech.SUCCESS) return
        try {
            val voice = tts.voices.orEmpty().asSequence()
                .filter { it.locale.language == "ru" && !it.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                .maxWithOrNull(compareBy<Voice>({ it.locale.country == "RU" }, { it.quality }, { -it.latency }))
                ?: return
            if (tts.setVoice(voice) != TextToSpeech.SUCCESS) return
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            ready = tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) {
                    // Codex: резервную запись можно использовать только до начала речи.
                    main.post { pending?.takeIf { it.id == utteranceId }?.onStarted?.invoke() }
                }
                override fun onDone(utteranceId: String) = complete(utteranceId, true)
                @Deprecated("Используется движками, которые возвращают ошибку без кода.")
                override fun onError(utteranceId: String) = complete(utteranceId, false)
                override fun onError(utteranceId: String, errorCode: Int) = complete(utteranceId, false)
                override fun onStop(utteranceId: String, interrupted: Boolean) = complete(utteranceId, false)
            }) == TextToSpeech.SUCCESS
        } catch (e: RuntimeException) {
            Log.w(TAG, "Не удалось настроить русский офлайн-голос", e)
        }
    }

    suspend fun speak(text: String, onStarted: () -> Unit): Boolean {
        val tts = engine ?: return false
        if (!ready) return false
        val id = "advance-${nextId++}"
        val result = CompletableDeferred<Boolean>()
        pending = PendingSpeech(id, result, onStarted)
        return try {
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) false
            else withTimeoutOrNull(25_000) { result.await() } ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            Log.w(TAG, "Офлайн-озвучка прервана", e)
            false
        } finally {
            if (pending?.id == id) stop()
        }
    }

    private fun complete(id: String, success: Boolean) {
        main.post {
            val current = pending
            if (current?.id == id) {
                pending = null
                current.result.complete(success)
            }
        }
    }

    fun stop() {
        val current = pending ?: return
        pending = null
        engine?.stop()
        current.result.complete(false)
    }

    fun close() {
        stop()
        val tts = engine
        engine = null
        ready = false
        tts?.shutdown()
    }

    companion object {
        private const val TAG = "OfflineLimitationVoice"
    }
}
