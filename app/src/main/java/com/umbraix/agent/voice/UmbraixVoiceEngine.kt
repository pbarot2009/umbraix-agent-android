package com.umbraix.agent.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Native in-app voice capture engine (zero Google Voice popup).
 * Captures 16 kHz 16-bit mono PCM via AudioRecord with serialized lifecycle,
 * explicit recorder.stop() + job join, and release-once guarantees.
 */
class UmbraixVoiceEngine(private val scope: CoroutineScope) {

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _waveformBars = MutableStateFlow(List(24) { 0.08f })
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0)
    val elapsedSeconds: StateFlow<Int> = _elapsedSeconds.asStateFlow()

    private val lifecycleLock = Any()
    private val startingOrRunning = AtomicBoolean(false)

    @Volatile
    private var activeRecorder: AudioRecord? = null

    @Volatile
    private var activeReleasedFlag: AtomicBoolean? = null

    @Volatile
    private var recordJob: Job? = null

    private val pcmBuffer = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    fun startRecording(): Boolean = synchronized(lifecycleLock) {
        if (!startingOrRunning.compareAndSet(false, true)) return false

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            startingOrRunning.set(false)
            return false
        }

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            startingOrRunning.set(false)
            return false
        }

        val released = AtomicBoolean(false)
        val started = runCatching {
            recorder.startRecording()
            true
        }.getOrDefault(false)
        if (!started || recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            releaseRecorderOnce(recorder, released, shouldStop = started)
            startingOrRunning.set(false)
            return false
        }

        activeRecorder = recorder
        activeReleasedFlag = released
        synchronized(pcmBuffer) { pcmBuffer.reset() }
        _isRecording.value = true
        _elapsedSeconds.value = 0
        _amplitude.value = 0.05f
        _waveformBars.value = List(24) { 0.08f }

        recordJob = scope.launch(Dispatchers.IO) {
            val chunk = ShortArray(512)
            val byteChunk = ByteArray(chunk.size * 2)
            val startMs = SystemClock.elapsedRealtime()
            val bars = FloatArray(24) { 0.08f }

            try {
                while (isActive && _isRecording.value) {
                    val read = try {
                        recorder.read(chunk, 0, chunk.size)
                    } catch (_: Throwable) {
                        break
                    }
                    if (read < 0) break
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = chunk[i].toDouble()
                            sumSq += s * s
                            byteChunk[i * 2] = (chunk[i].toInt() and 0xFF).toByte()
                            byteChunk[i * 2 + 1] = ((chunk[i].toInt() shr 8) and 0xFF).toByte()
                        }
                        val reachedCap = synchronized(pcmBuffer) {
                            if (pcmBuffer.size() + read * 2 > MAX_PCM_BYTES) {
                                true
                            } else {
                                pcmBuffer.write(byteChunk, 0, read * 2)
                                false
                            }
                        }
                        if (reachedCap) break

                        val rms = sqrt(sumSq / read) / 14000.0
                        val level = rms.toFloat().coerceIn(0.05f, 1f)
                        val smoothed = _amplitude.value * 0.55f + level * 0.45f
                        _amplitude.value = smoothed

                        for (i in 0 until bars.lastIndex) {
                            bars[i] = bars[i + 1]
                        }
                        bars[bars.lastIndex] = smoothed
                        _waveformBars.value = bars.toList()

                        val secs = ((SystemClock.elapsedRealtime() - startMs) / 1000L).toInt()
                        if (secs != _elapsedSeconds.value) {
                            _elapsedSeconds.value = secs
                        }
                    }
                }
            } finally {
                _isRecording.value = false
                _amplitude.value = 0f
                releaseRecorderOnce(recorder, released, shouldStop = true)
                if (activeRecorder === recorder) {
                    activeRecorder = null
                    activeReleasedFlag = null
                }
                startingOrRunning.set(false)
            }
        }
        return true
    }

    /**
     * Stops recording and returns encoded WAV audio bytes (or null if too short).
     */
    fun stopAndBuildWav(): ByteArray? = synchronized(lifecycleLock) {
        if (!_isRecording.value && !startingOrRunning.get()) return null
        shutdownRecorderLocked()

        val rawPcm = synchronized(pcmBuffer) {
            val data = pcmBuffer.toByteArray()
            pcmBuffer.reset()
            data
        }
        if (rawPcm.size < 3200) return null // < 0.1s
        return wrapPcmAsWav(rawPcm, SAMPLE_RATE, 1, 16)
    }

    fun cancelRecording(): Unit = synchronized(lifecycleLock) {
        shutdownRecorderLocked()
        _elapsedSeconds.value = 0
        synchronized(pcmBuffer) { pcmBuffer.reset() }
    }

    private fun shutdownRecorderLocked() {
        _isRecording.value = false
        val rec = activeRecorder
        val released = activeReleasedFlag
        val job = recordJob
        recordJob = null

        runCatching { rec?.stop() }
        job?.cancel()
        joinJobWithTimeout(job, 600L)

        if (rec != null && released != null) {
            releaseRecorderOnce(rec, released, shouldStop = false)
        }
        activeRecorder = null
        activeReleasedFlag = null
        _amplitude.value = 0f
        startingOrRunning.set(false)
    }

    private fun releaseRecorderOnce(
        recorder: AudioRecord,
        released: AtomicBoolean,
        shouldStop: Boolean
    ) {
        if (!released.compareAndSet(false, true)) return
        if (shouldStop) {
            runCatching { recorder.stop() }
        }
        runCatching { recorder.release() }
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

    private fun wrapPcmAsWav(
        pcmData: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        return header + pcmData
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val MAX_RECORD_SECONDS = 90
        private const val MAX_PCM_BYTES = SAMPLE_RATE * 2 * MAX_RECORD_SECONDS
    }
}
