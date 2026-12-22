package com.voicechanger.app

import android.content.Context
import android.media.*
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

class AudioEngine(private val context: Context) {
    private val sampleRate = 44100
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null
    private var recorder: AudioRecord? = null
    private var player: AudioTrack? = null
    @Volatile private var pitchFactor = 1f
    @Volatile private var volume = 1f
    @Volatile private var echoAmount = 0f
    private var recording = false
    private val recorded = ArrayList<Short>()
    private var echoBuffer = ShortArray(4096)
    private var echoIndex = 0

    fun update(pitch: Float, gain: Float, echo: Float) {
        pitchFactor = pitch.coerceIn(0.5f, 1.8f)
        volume = gain.coerceIn(0f, 2f)
        echoAmount = echo.coerceIn(0f, 1f)
    }

    fun start() {
        if (running.get()) return
        val minIn = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val minOut = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minIn, 4096) * 2)
        player = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(max(minOut, 4096) * 2)
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        running.set(true)
        recorder?.startRecording()
        player?.play()
        thread = Thread {
            val input = ShortArray(2048)
            val output = ShortArray(2048)
            while (running.get()) {
                val n = recorder?.read(input, 0, input.size) ?: 0
                if (n > 0) {
                    for (i in 0 until n) {
                        val sourceIndex = (i * pitchFactor).toInt().coerceIn(0, n - 1)
                        val dry = input[sourceIndex].toFloat() * volume
                        val delayed = echoBuffer[echoIndex].toFloat()
                        val mixed = (dry * (1f - echoAmount * 0.35f) + delayed * echoAmount * 0.45f).toInt()
                        val clipped = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        output[i] = clipped
                        echoBuffer[echoIndex] = clipped
                        echoIndex = (echoIndex + 1) % echoBuffer.size
                        synchronized(recorded) { if (recording) recorded.add(clipped) }
                    }
                    player?.write(output, 0, n)
                }
            }
        }.apply { name = "VoiceChangerAudio"; start() }
    }

    fun stop() {
        running.set(false)
        try { thread?.join(500) } catch (_: Exception) {}
        try { recorder?.stop() } catch (_: Exception) {}
        try { player?.stop() } catch (_: Exception) {}
        recorder?.release(); player?.release()
        recorder = null; player = null; thread = null
    }

    fun startRecording() {
        synchronized(recorded) { recorded.clear(); recording = true }
    }
    fun isRecording() = synchronized(recorded) { recording }
    fun stopRecording(): String {
        val samples = synchronized(recorded) { recording = false; recorded.toShortArray() }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val file = File(dir, "VoiceChanger_${System.currentTimeMillis()}.wav")
        writeWav(file, samples)
        return file.absolutePath
    }

    private fun writeWav(file: File, samples: ShortArray) {
        val dataSize = samples.size * 2
        FileOutputStream(file).use { out ->
            fun le(value: Int) { out.write(value and 255); out.write((value shr 8) and 255); out.write((value shr 16) and 255); out.write((value shr 24) and 255) }
            out.write("RIFF".toByteArray()); le(36 + dataSize); out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray()); le(16)
            out.write(byteArrayOf(1, 0, 1, 0)); le(sampleRate); le(sampleRate * 2)
            out.write(byteArrayOf(2, 0, 16, 0))
            out.write("data".toByteArray()); le(dataSize)
            for (s in samples) { out.write(s.toInt() and 255); out.write((s.toInt() shr 8) and 255) }
        }
    }
}
