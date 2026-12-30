package com.umbraix.agent.live

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Full-duplex Android audio engine for Gemini Live API with echo suppression:
 * - Captures 16 kHz 16-bit mono PCM via VOICE_COMMUNICATION + hardware AEC & NoiseSuppressor.
 * - Avoids LoudnessEnhancer & AGC on loudspeaker so hardware AEC does not distort or amplify echo.
 * - Excludes A2DP speakers from headset detection so BT speakers still engage the echo gate.
 * - Uses non-blocking AudioTrack writes outside trackLock to eliminate ANRs on interrupt/stop.
 * - Enforces serialized start()/stop() with bounded job joins before releasing native audio handles.
 * - Handles AudioFocus loss/ducking and dynamic headset plug/unplug via AudioDeviceCallback.
 */
class LiveAudioEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerphone: Boolean = false
    private var focusRequest: AudioFocusRequest? = null

    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null
    private var audioTrack: AudioTrack? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private val lifecycleLock = Any()
    private val trackLock = Any()
    private val playbackGeneration = AtomicLong(0L)
    private val lastPlaybackWriteMs = AtomicLong(0L)
    private val isPlayingAudio = AtomicBoolean(false)

    @Volatile
    private var usingHeadset: Boolean = false

    @Volatile
    private var isHardwareAecActive: Boolean = false

    @Volatile
    private var isMuted: Boolean = false

    @Volatile
    private var focusPausedMute: Boolean = false

    @Volatile
    private var isRunning: Boolean = false

    @Volatile
    private var deviceCallbackRegistered: Boolean = false

    @Volatile
    private var activeOnError: ((String) -> Unit)? = null

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var playbackChannel: Channel<Pair<Long, ByteArray>>? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioRouting()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioRouting()
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (isRunning) {
                    focusPausedMute = true
                    interruptPlayback()
                    val cb = activeOnError
                    scope.launch(Dispatchers.IO) {
                        if (cb != null) {
                            cb("Audio focus lost")
                        } else {
                            stop()
                        }
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                focusPausedMute = true
                interruptPlayback()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                focusPausedMute = false
            }
        }
    }

    fun isAecActive(): Boolean = isHardwareAecActive

    fun isHeadsetActive(): Boolean = usingHeadset

    @SuppressLint("MissingPermission")
    fun start(
        onPcmChunk: (ByteArray) -> Unit,
        onInputLevel: (Float) -> Unit,
        onError: (String) -> Unit = {}
    ): Boolean = synchronized(lifecycleLock) {
        if (isRunning) return true

        val inMinBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (inMinBuf <= 0) return false

        val outMinBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (outMinBuf <= 0) return false

        previousAudioMode = audioManager.mode
        @Suppress("DEPRECATION")
        previousSpeakerphone = audioManager.isSpeakerphoneOn

        focusPausedMute = false
        requestVoiceFocus()
        usingHeadset = detectHeadsetConnected()

        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            routeCommunicationDevice(usingHeadset)
        }

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(inMinBuf * 2, CHUNK_BYTES * 2)
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            restoreAudioMode()
            abandonVoiceFocus()
            return false
        }

        val sessionId = recorder.audioSessionId
        isHardwareAecActive = false
        if (AcousticEchoCanceler.isAvailable()) {
            runCatching {
                AcousticEchoCanceler.create(sessionId)?.let {
                    it.enabled = true
                    isHardwareAecActive = it.enabled
                    aec = it
                }
            }
        }
        if (NoiseSuppressor.isAvailable()) {
            runCatching {
                NoiseSuppressor.create(sessionId)?.let {
                    it.enabled = true
                    ns = it
                }
            }
        }
        // Only enable AGC when using a headset; on loudspeaker it amplifies residual echo between syllables
        if (AutomaticGainControl.isAvailable()) {
            runCatching {
                AutomaticGainControl.create(sessionId)?.let {
                    it.enabled = usingHeadset
                    agc = it
                }
            }
        }

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                // ~160ms buffer (at 24kHz 16-bit mono = 48,000 B/s) keeps echo within hardware AEC tail window
                .setBufferSizeInBytes(maxOf(outMinBuf * 2, 7680))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track?.release() }
            runCatching { recorder.release() }
            releaseEffects()
            restoreAudioMode()
            abandonVoiceFocus()
            return false
        }

        // Only apply gentle loudness boost on headsets; loudspeaker boost breaks AEC convergence
        runCatching {
            LoudnessEnhancer(track.audioSessionId).apply {
                setTargetGain(300) // +3 dB gentle headset boost
                enabled = usingHeadset
                loudnessEnhancer = this
            }
        }

        audioRecord = recorder
        audioTrack = track
        activeOnError = onError
        playbackGeneration.set(0L)
        lastPlaybackWriteMs.set(0L)
        isPlayingAudio.set(false)

        val queue = Channel<Pair<Long, ByteArray>>(capacity = 128, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        playbackChannel = queue
        isRunning = true

        val startedOk = runCatching {
            recorder.startRecording()
        }.isSuccess
        if (!startedOk || recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            stopLocked()
            return false
        }

        runCatching {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
            deviceCallbackRegistered = true
        }

        playbackJob = scope.launch(Dispatchers.IO) {
            for ((gen, pcm) in queue) {
                if (!isActive || !isRunning) break
                if (gen != playbackGeneration.get() || focusPausedMute) continue

                val readyToPlay = synchronized(trackLock) {
                    if (!isRunning || gen != playbackGeneration.get() || focusPausedMute) {
                        false
                    } else {
                        runCatching {
                            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                track.play()
                            }
                            true
                        }.getOrDefault(false)
                    }
                }
                if (!readyToPlay) continue

                isPlayingAudio.set(true)
                var offset = 0
                var writeError = 0
                while (offset < pcm.size && isActive && isRunning && gen == playbackGeneration.get() && !focusPausedMute) {
                    val remaining = pcm.size - offset
                    val written = runCatching {
                        track.write(pcm, offset, remaining, AudioTrack.WRITE_NON_BLOCKING)
                    }.getOrElse { AudioTrack.ERROR }
                    if (written > 0) {
                        offset += written
                        lastPlaybackWriteMs.set(SystemClock.elapsedRealtime())
                    } else if (written == 0) {
                        delay(5L)
                    } else {
                        writeError = written
                        break
                    }
                }
                if (writeError < 0 && isRunning && isActive) {
                    val cb = activeOnError
                    scope.launch(Dispatchers.IO) {
                        cb?.invoke("Audio playback failed (code $writeError)")
                    }
                    break
                }
                if (queue.isEmpty) {
                    isPlayingAudio.set(false)
                }
            }
            isPlayingAudio.set(false)
        }

        captureJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(CHUNK_BYTES)
            val silence = ByteArray(CHUNK_BYTES)
            var doubleTalkStreak = 0

            while (isActive && isRunning) {
                val read = runCatching { recorder.read(buffer, 0, buffer.size) }.getOrElse { -1 }
                if (read < 0) {
                    if (isRunning && isActive) {
                        val cb = activeOnError
                        scope.launch(Dispatchers.IO) {
                            cb?.invoke("Microphone read failed (code $read)")
                        }
                    }
                    break
                }
                if (read == 0) continue

                if (isMuted || focusPausedMute) {
                    doubleTalkStreak = 0
                    onInputLevel(0f)
                    continue
                }

                val chunk = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)
                val rms = computeRmsNormalized(chunk)

                if (usingHeadset) {
                    // Headsets have negligible acoustic feedback: allow full-duplex pass-through
                    doubleTalkStreak = 0
                    onInputLevel(rms)
                    onPcmChunk(chunk)
                } else {
                    // Loudspeaker echo guard: gate playback + 350ms room-reverb hangover unless sustained double-talk
                    val now = SystemClock.elapsedRealtime()
                    val inEchoWindow = isPlayingAudio.get() ||
                        (now - lastPlaybackWriteMs.get()) < ECHO_HANGOVER_MS

                    if (inEchoWindow) {
                        if (rms >= DOUBLE_TALK_RMS_THRESHOLD) {
                            doubleTalkStreak++
                        } else {
                            doubleTalkStreak = 0
                        }
                        if (doubleTalkStreak >= DOUBLE_TALK_CHUNKS_REQUIRED) {
                            onInputLevel(rms)
                            onPcmChunk(chunk)
                        } else {
                            // Send silence so server VAD stream stays continuous without hearing speaker echo
                            onInputLevel(0f)
                            onPcmChunk(if (chunk.size == silence.size) silence else ByteArray(chunk.size))
                        }
                    } else {
                        doubleTalkStreak = 0
                        if (rms >= NOISE_FLOOR_THRESHOLD) {
                            onInputLevel(rms)
                            onPcmChunk(chunk)
                        } else {
                            onInputLevel(rms * 0.3f)
                            onPcmChunk(if (chunk.size == silence.size) silence else ByteArray(chunk.size))
                        }
                    }
                }
            }
        }
        return true
    }

    private fun refreshAudioRouting() {
        if (!isRunning) return
        val hasHeadset = detectHeadsetConnected()
        if (hasHeadset != usingHeadset) {
            usingHeadset = hasHeadset
            runCatching {
                routeCommunicationDevice(hasHeadset)
                agc?.enabled = hasHeadset
                loudnessEnhancer?.enabled = hasHeadset
            }
        }
    }

    private fun detectHeadsetConnected(): Boolean {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrDefault(emptyArray())
        return outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }

    private fun routeCommunicationDevice(hasHeadset: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
            val preferred = if (hasHeadset) {
                devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                    ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                    ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                    ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                    ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
            } else {
                devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            }
            if (preferred != null) {
                val ok = runCatching { audioManager.setCommunicationDevice(preferred) }.getOrDefault(false)
                if (ok) return
            }
        }
        if (!hasHeadset) {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true
        }
    }

    private fun requestVoiceFocus() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        }
    }

    private fun abandonVoiceFocus() {
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        if (!isRunning || focusPausedMute || pcmBytes.isEmpty()) return
        val gen = playbackGeneration.get()
        playbackChannel?.trySend(gen to pcmBytes)
    }

    /**
     * Immediately drains queued AI audio and flushes AudioTrack when the user barges in.
     * Non-blocking: trackLock is never held across AudioTrack.write.
     */
    fun interruptPlayback() {
        playbackGeneration.incrementAndGet()
        isPlayingAudio.set(false)
        val queue = playbackChannel
        if (queue != null) {
            while (queue.tryReceive().isSuccess) {
                // Drain stale chunks immediately
            }
        }
        synchronized(trackLock) {
            val track = audioTrack ?: return
            runCatching {
                track.pause()
                track.flush()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    fun stop(): Unit = synchronized(lifecycleLock) {
        stopLocked()
    }

    private fun stopLocked() {
        isRunning = false
        focusPausedMute = false
        activeOnError = null
        playbackGeneration.incrementAndGet()
        isPlayingAudio.set(false)

        if (deviceCallbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
            deviceCallbackRegistered = false
        }

        val cJob = captureJob
        captureJob = null
        val pJob = playbackJob
        playbackJob = null

        cJob?.cancel()
        pJob?.cancel()
        playbackChannel?.close()
        playbackChannel = null

        val rec = audioRecord
        runCatching { rec?.stop() }

        synchronized(trackLock) {
            val trk = audioTrack
            runCatching {
                trk?.pause()
                trk?.flush()
            }
        }

        joinJobWithTimeout(cJob, 600L)
        joinJobWithTimeout(pJob, 600L)

        releaseEffects()

        runCatching { rec?.release() }
        audioRecord = null

        synchronized(trackLock) {
            runCatching {
                audioTrack?.stop()
                audioTrack?.release()
            }
            audioTrack = null
        }

        restoreAudioMode()
        abandonVoiceFocus()
    }

    private fun joinJobWithTimeout(job: Job?, timeoutMs: Long) {
        if (job == null || job.isCompleted) return
        val latch = CountDownLatch(1)
        val handle = job.invokeOnCompletion { latch.countDown() }
        try {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            handle.dispose()
        }
    }

    private fun releaseEffects() {
        runCatching { aec?.release() }
        aec = null
        isHardwareAecActive = false
        runCatching { ns?.release() }
        ns = null
        runCatching { agc?.release() }
        agc = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    private fun restoreAudioMode() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = previousSpeakerphone
            }
            audioManager.mode = previousAudioMode
        }
    }

    private fun computeRmsNormalized(pcm16Le: ByteArray): Float {
        if (pcm16Le.size < 2) return 0f
        var sumSq = 0.0
        val samples = pcm16Le.size / 2
        var i = 0
        while (i + 1 < pcm16Le.size) {
            val lo = pcm16Le[i].toInt() and 0xFF
            val hi = pcm16Le[i + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += (sample.toDouble() * sample.toDouble())
            i += 2
        }
        val rms = sqrt(sumSq / samples.coerceAtLeast(1))
        return (abs(rms) / 8500.0).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
        // 80 ms of 16 kHz 16-bit mono PCM = 2560 bytes
        private const val CHUNK_BYTES = 2560
        // Tail hangover after speaker audio stops to block room reverb
        private const val ECHO_HANGOVER_MS = 350L
        // Higher RMS threshold required for loudspeaker double-talk barge-in
        private const val DOUBLE_TALK_RMS_THRESHOLD = 0.28f
        private const val DOUBLE_TALK_CHUNKS_REQUIRED = 2
        private const val NOISE_FLOOR_THRESHOLD = 0.025f
    }
}
