package com.chinamahjong.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.chinamahjong.app.model.ActionType
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SoundManager(context: Context) {

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    private val selectPcm: ShortArray by lazy { generateClick(1150.0, 22) }
    private val drawPcm: ShortArray by lazy { generateClick(820.0, 28) }
    private val discardPcm: ShortArray by lazy { generateMahjongClack() }
    private val chiPongPcm: ShortArray by lazy { generateChord(doubleArrayOf(523.25, 659.25, 783.99), 180) }
    private val kongPcm: ShortArray by lazy { generateChord(doubleArrayOf(392.0, 587.33, 783.99, 987.77), 240) }
    private val tingPcm: ShortArray by lazy { generateChord(doubleArrayOf(880.0, 1318.51), 210) }
    private val huPcm: ShortArray by lazy { generatePentatonicFanfare() }
    private val shufflePcm: ShortArray by lazy { generateShuffleRattle() }

    fun playSelect() {
        playBuffer(selectPcm)
        vibrate(10L)
    }

    fun playDraw() {
        playBuffer(drawPcm)
    }

    fun playDiscard() {
        playBuffer(discardPcm)
        vibrate(18L)
    }

    fun playShuffle() {
        playBuffer(shufflePcm)
    }

    fun playAction(type: ActionType) {
        when (type) {
            ActionType.CHI, ActionType.PONG -> {
                playBuffer(chiPongPcm)
                vibrate(25L)
            }
            ActionType.EXPOSED_KONG, ActionType.CONCEALED_KONG, ActionType.ADDED_KONG -> {
                playBuffer(kongPcm)
                vibrate(35L)
            }
            ActionType.TING -> {
                playBuffer(tingPcm)
                vibrate(30L)
            }
            ActionType.HU -> {
                playBuffer(huPcm)
                vibrate(60L)
            }
            ActionType.PASS -> {}
        }
    }

    fun playHuFanfare() {
        playBuffer(huPcm)
        vibrate(65L)
    }

    private fun playBuffer(pcm: ShortArray) {
        if (!soundEnabled) return
        executor.execute {
            var track: AudioTrack? = null
            try {
                val byteLen = pcm.size * 2
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(byteLen)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size * 1000L) / sampleRate + 25L
                Thread.sleep(durationMs)
            } catch (_: Throwable) {
                // Ignore audio hardware failures (e.g. headless emulators)
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun vibrate(ms: Long) {
        if (!hapticsEnabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(ms)
            }
        } catch (_: Throwable) {
        }
    }

    private fun generateClick(freq: Double, durationMs: Int): ShortArray {
        val count = sampleRate * durationMs / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 140.0)
            val wave = sin(2.0 * PI * freq * t) * 0.6 + sin(2.0 * PI * freq * 2.1 * t) * 0.4
            (wave * env * 9000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun generateMahjongClack(): ShortArray {
        val count = sampleRate * 65 / 1000
        val rng = Random(7)
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 68.0)
            val body = sin(2.0 * PI * 620.0 * t) * 0.45 +
                sin(2.0 * PI * 1480.0 * t) * 0.35 +
                sin(2.0 * PI * 2760.0 * t) * 0.20
            val transient = if (i < 110) (rng.nextDouble() * 2 - 1) * 0.35 else 0.0
            ((body + transient) * env * 14000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun generateChord(freqs: DoubleArray, durationMs: Int): ShortArray {
        val count = sampleRate * durationMs / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 12.0) * minOf(1.0, i / 120.0)
            var sum = 0.0
            for (f in freqs) {
                sum += sin(2.0 * PI * f * t)
            }
            ((sum / freqs.size) * env * 13000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun generatePentatonicFanfare(): ShortArray {
        // C5, D5, E5, G5, C6
        val notes = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 1046.50)
        val stepMs = 75
        val tailMs = 240
        val totalMs = notes.size * stepMs + tailMs
        val count = sampleRate * totalMs / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            var sample = 0.0
            for (n in notes.indices) {
                val startT = n * stepMs / 1000.0
                if (t >= startT) {
                    val dt = t - startT
                    val decay = if (n == notes.lastIndex) 5.5 else 14.0
                    val env = exp(-dt * decay) * minOf(1.0, dt * 80.0)
                    sample += (sin(2.0 * PI * notes[n] * dt) * 0.75 +
                        sin(2.0 * PI * notes[n] * 2.0 * dt) * 0.25) * env
                }
            }
            (sample * 7500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun generateShuffleRattle(): ShortArray {
        val count = sampleRate * 220 / 1000
        val rng = Random(29)
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val burst = ((i % 420) < 120)
            val env = if (burst) exp(-(i % 420).toDouble() / 65.0) else 0.1
            val wave = sin(2.0 * PI * 980.0 * t) * 0.5 + (rng.nextDouble() * 2 - 1) * 0.5
            (wave * env * 8500.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    fun release() {
        executor.shutdownNow()
    }
}
