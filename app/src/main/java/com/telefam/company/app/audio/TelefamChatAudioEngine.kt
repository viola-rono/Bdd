package com.telefam.company.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import com.telefam.company.app.engine.TelefamNativeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class TelefamChatAudioEngine(private val context: Context) {

    private val voiceDir: File by lazy {
        File(context.filesDir, "telefam_voice_tmp").apply { mkdirs() }
    }
    private val soundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var recorder: MediaRecorder? = null
    private var activeRecordFile: File? = null
    private var isPaused = false
    private var mediaPlayer: MediaPlayer? = null
    private var lastTypingSoundMs = 0L

    @Synchronized
    fun startRecording(messageId: String): File? {
        stopRecordingInternal(deleteFile = true)
        val outFile = File(voiceDir, "rec_${messageId.filter { it.isLetterOrDigit() || it == '-' }}.m4a")
        return runCatching {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(24_000)
            rec.setAudioEncodingBitRate(32_000)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            activeRecordFile = outFile
            isPaused = false
            outFile
        }.getOrNull()
    }

    @Synchronized
    fun pauseRecording(): Boolean {
        val rec = recorder ?: return false
        if (isPaused) return true
        return runCatching {
            rec.pause()
            isPaused = true
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun resumeRecording(): Boolean {
        val rec = recorder ?: return false
        if (!isPaused) return true
        return runCatching {
            rec.resume()
            isPaused = false
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun currentAmplitudeNormalized(): Float {
        val rec = recorder ?: return 0f
        if (isPaused) return 0f
        return runCatching {
            (rec.maxAmplitude / 32767f).coerceIn(0.05f, 1f)
        }.getOrDefault(0.05f)
    }

    @Synchronized
    fun stopRecordingForSend(): File? {
        val rec = recorder ?: return activeRecordFile?.takeIf { it.exists() && it.length() > 0L }
        val file = activeRecordFile
        runCatching { rec.stop() }
        runCatching { rec.release() }
        recorder = null
        isPaused = false
        return if (file != null && file.exists() && file.length() > 0L) file else null
    }

    @Synchronized
    fun cancelRecording() {
        stopRecordingInternal(deleteFile = true)
    }

    private fun stopRecordingInternal(deleteFile: Boolean) {
        recorder?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        recorder = null
        isPaused = false
        if (deleteFile) {
            activeRecordFile?.let { shredFile(it) }
            activeRecordFile = null
        }
    }

    @Synchronized
    fun playFile(
        file: File,
        onProgress: (Float) -> Unit,
        onComplete: () -> Unit,
        onError: () -> Unit
    ) {
        stopPlayback()
        if (!file.exists() || file.length() == 0L) {
            onError()
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    onProgress(1f)
                    stopPlayback()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onError()
                    true
                }
                start()
            }
            mediaPlayer = mp
        }.onFailure {
            stopPlayback()
            onError()
        }
    }

    @Synchronized
    fun currentPlaybackProgress(): Float {
        val mp = mediaPlayer ?: return 0f
        return runCatching {
            val dur = mp.duration.coerceAtLeast(1)
            (mp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    @Synchronized
    fun isPlaying(): Boolean = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    @Synchronized
    fun stopPlayback() {
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
    }

    fun writeTempAudioBytes(messageId: String, audioBytes: ByteArray): File? {
        if (audioBytes.isEmpty()) return null
        val safeName = messageId.filter { it.isLetterOrDigit() || it == '-' }.ifBlank { "voice" }
        val file = File(voiceDir, "play_${safeName}.m4a")
        return runCatching {
            file.writeBytes(audioBytes)
            file
        }.getOrNull()
    }

    fun shredFile(file: File?) {
        if (file == null || !file.exists()) return
        runCatching {
            val len = file.length().toInt().coerceAtMost(2 * 1024 * 1024)
            if (len > 0) {
                val zeros = ByteArray(len)
                TelefamNativeBridge.secureZeroBytes(zeros)
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(0)
                    raf.write(zeros)
                    raf.fd.sync()
                }
            }
        }
        runCatching { file.delete() }
    }

    fun shredAllTempVoiceFiles() {
        stopPlayback()
        cancelRecording()
        voiceDir.listFiles()?.forEach { shredFile(it) }
    }

    fun playTypingIndicatorSound() {
        val now = System.currentTimeMillis()
        if (now - lastTypingSoundMs < 700L) return
        lastTypingSoundMs = now
        playSynthesizedTone(freqHz = 740.0, durationMs = 36, gain = 0.14f)
    }

    fun playMessageSentSound() {
        playSynthesizedTone(freqHz = 1046.5, durationMs = 58, gain = 0.20f)
    }

    private fun playSynthesizedTone(freqHz: Double, durationMs: Int, gain: Float) {
        soundScope.launch {
            runCatching {
                val sampleRate = 22_050
                val numSamples = (sampleRate * durationMs) / 1000
                val pcm = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate.toDouble()
                    val envelope = exp(-6.0 * (i.toDouble() / numSamples.toDouble()))
                    val sample = sin(2.0 * PI * freqHz * t) * envelope * gain * Short.MAX_VALUE
                    pcm[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val track = AudioTrack(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    pcm.size * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 30L)
                track.stop()
                track.release()
            }
        }
    }
}
