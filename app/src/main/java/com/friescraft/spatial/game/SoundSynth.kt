package com.friescraft.spatial.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundSynth {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050
    @Volatile
    var muted: Boolean = false

    enum class Wave { SINE, TRIANGLE, SAW }

    private fun beep(freq: Float, durationSec: Float, wave: Wave, volume: Float, delayMs: Long = 0L) {
        if (muted) return
        scope.launch {
            if (delayMs > 0L) delay(delayMs)
            runCatching {
                val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toFloat() / sampleRate
                    val phase = (freq * t) % 1f
                    val raw = when (wave) {
                        Wave.SINE -> sin(2.0 * PI * freq * t).toFloat()
                        Wave.TRIANGLE -> 2f * kotlin.math.abs(2f * phase - 1f) - 1f
                        Wave.SAW -> 2f * phase - 1f
                    }
                    val env = exp(-4.5f * (i.toFloat() / count))
                    samples[i] = (raw * env * volume * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                delay((durationSec * 1000).toLong() + 60L)
                track.release()
            }
        }
    }

    fun playPlace() = beep(440f, 0.06f, Wave.TRIANGLE, 0.28f)
    fun playSelect() = beep(660f, 0.045f, Wave.SINE, 0.20f)
    fun playError() = beep(180f, 0.12f, Wave.SAW, 0.22f)
    fun playWind() = beep(220f, 0.25f, Wave.SAW, 0.18f)
    fun playMilestone() {
        beep(659f, 0.10f, Wave.SINE, 0.24f, 0L)
        beep(880f, 0.11f, Wave.SINE, 0.24f, 90L)
    }
    fun playWin() {
        listOf(523f, 659f, 784f, 1047f).forEachIndexed { idx, f ->
            beep(f, 0.14f, Wave.TRIANGLE, 0.28f, idx * 110L)
        }
    }
}
