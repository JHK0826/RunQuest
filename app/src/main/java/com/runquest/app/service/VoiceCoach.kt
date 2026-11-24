package com.runquest.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * 한국어 음성 안내(TextToSpeech).
 * 말하는 동안 음악 등 다른 소리를 잠깐 줄이고(duck), 다 말하면 원래대로 돌린다.
 * 기기에 한국어 음성이 없으면 [status] 가 UNSUPPORTED 가 되고 말하지 않는다.
 */
class VoiceCoach(context: Context) {

    enum class Status { INITIALIZING, READY, UNSUPPORTED }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    private val _status = MutableStateFlow(Status.INITIALIZING)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val pending = ArrayDeque<String>()
    private val speaking = AtomicInteger(0)
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(appContext) { result -> onInit(result) }
    }

    private fun onInit(result: Int) {
        val engine = tts
        if (result != TextToSpeech.SUCCESS || engine == null) {
            _status.value = Status.UNSUPPORTED
            return
        }
        val lang = engine.setLanguage(Locale.KOREAN)
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
            _status.value = Status.UNSUPPORTED
            return
        }
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finished()

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished()
        })
        _status.value = Status.READY
        synchronized(pending) {
            while (pending.isNotEmpty()) speakNow(pending.removeFirst())
        }
    }

    fun speak(text: String) {
        when (_status.value) {
            Status.READY -> speakNow(text)
            Status.INITIALIZING -> synchronized(pending) { pending.addLast(text) }
            Status.UNSUPPORTED -> Unit
        }
    }

    private fun speakNow(text: String) {
        val engine = tts ?: return
        if (speaking.getAndIncrement() == 0) audioManager?.requestAudioFocus(focusRequest)
        engine.speak(text, TextToSpeech.QUEUE_ADD, null, "runquest-${System.nanoTime()}")
    }

    private fun finished() {
        if (speaking.decrementAndGet() <= 0) {
            speaking.set(0)
            audioManager?.abandonAudioFocusRequest(focusRequest)
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }
}
