package com.umbraix.agent.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Clean on-device TTS helper for optional spoken Jarvis replies.
 * Uses USAGE_ASSISTANT audio attributes, transient ducking audio focus,
 * Locale.forLanguageTag fallback, sync-init-safe lifecycle, and clean Markdown/HTML stripping.
 */
class UmbraixTtsEngine(context: Context) {

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val lock = Any()
    private val utteranceSeq = AtomicLong(0L)

    @Volatile
    private var ready = false

    @Volatile
    private var isShutdown = false

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var activeUtteranceId: String? = null

    private var focusRequest: AudioFocusRequest? = null

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        runCatching {
            var pendingInitStatus: Int? = null
            val engine = TextToSpeech(context.applicationContext) { status ->
                synchronized(lock) {
                    val instance = tts
                    if (isShutdown) {
                        runCatching { instance?.shutdown() }
                        return@synchronized
                    }
                    if (instance == null) {
                        pendingInitStatus = status
                    } else {
                        configureEngineLocked(instance, status)
                    }
                }
            }
            synchronized(lock) {
                if (isShutdown) {
                    runCatching { engine.shutdown() }
                } else {
                    tts = engine
                    pendingInitStatus?.let { configureEngineLocked(engine, it) }
                }
            }
        }
    }

    private fun configureEngineLocked(instance: TextToSpeech, status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        runCatching {
            instance.setAudioAttributes(speechAttributes)
            instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    abandonFocusIfMatching(utteranceId)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    abandonFocusIfMatching(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    abandonFocusIfMatching(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    abandonFocusIfMatching(utteranceId)
                }
            })
            val candidates = listOf(Locale.getDefault(), Locale.forLanguageTag("en-IN"), Locale.US)
            val supported = candidates.any { loc ->
                val res = instance.setLanguage(loc)
                res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (supported) {
                instance.setSpeechRate(1.06f)
                ready = true
            }
        }
    }

    fun speak(markdownText: String) {
        if (!ready || isShutdown) return
        val clean = sanitizeForSpeech(markdownText)
        if (clean.isEmpty()) return

        synchronized(lock) {
            val instance = tts ?: return
            if (isShutdown || !ready) return
            val uttId = "umbraix_reply_${utteranceSeq.incrementAndGet()}"
            activeUtteranceId = uttId
            requestDuckingFocusLocked()
            val queued = runCatching {
                instance.speak(clean, TextToSpeech.QUEUE_FLUSH, null, uttId)
            }.getOrDefault(TextToSpeech.ERROR)
            if (queued != TextToSpeech.SUCCESS) {
                activeUtteranceId = null
                abandonFocusLocked()
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            activeUtteranceId = null
            runCatching { tts?.stop() }
            abandonFocusLocked()
        }
    }

    fun shutdown() {
        val engine: TextToSpeech?
        synchronized(lock) {
            isShutdown = true
            ready = false
            activeUtteranceId = null
            engine = tts
            tts = null
            abandonFocusLocked()
        }
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
    }

    private fun requestDuckingFocusLocked() {
        val am = audioManager ?: return
        runCatching {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        stop()
                    }
                }
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        }
    }

    private fun abandonFocusIfMatching(utteranceId: String?) {
        synchronized(lock) {
            if (utteranceId == null || utteranceId == activeUtteranceId) {
                activeUtteranceId = null
                abandonFocusLocked()
            }
        }
    }

    private fun abandonFocusLocked() {
        val req = focusRequest ?: return
        focusRequest = null
        runCatching { audioManager?.abandonAudioFocusRequest(req) }
    }

    internal fun sanitizeForSpeech(markdownText: String, maxChars: Int = 1500): String {
        val stripped = markdownText
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("(?m)^\\s*\\|[-:| ]+\\|\\s*$"), " ")
            .replace(Regex("(?m)^\\s*[-*+•]\\s+"), "")
            .replace(Regex("(?m)^\\s*\\d+\\.\\s+"), "")
            .replace(Regex("[|#*_`>~]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (stripped.length <= maxChars) return stripped
        val truncated = stripped.substring(0, maxChars)
        val lastBoundary = truncated.lastIndexOfAny(charArrayOf('.', '!', '?', ' '))
        return if (lastBoundary > maxChars / 2) {
            truncated.substring(0, lastBoundary).trimEnd()
        } else {
            truncated.trimEnd()
        }
    }
}
