package com.manuganu.runner.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Native Android AudioTrack procedural synthesizer.
 * Generates 16-bit PCM waveforms directly in memory with zero external audio assets.
 */
class SoundEffects {

    enum class Effect {
        JUMP,
        DOUBLE_JUMP,
        WALL_JUMP,
        HALT_CLICK,
        ROLL_WHOOSH,
        LAND_THUD,
        COIN_CHIME,
        STAR_FANFARE,
        CHECKPOINT,
        HAZARD_HIT,
        LEVEL_CLEAR
    }

    private val sampleRate = 22050
    private val buffers = HashMap<Effect, ShortArray>()
    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    private var released = false

    init {
        buffers[Effect.JUMP] = synth(0.14f) { t, d ->
            val p = t / d
            sin(2.0 * PI * (280f + 420f * p) * t).toFloat() * exp(-6f * p) * 0.45f
        }
        buffers[Effect.DOUBLE_JUMP] = synth(0.17f) { t, d ->
            val p = t / d
            val f = 460f + 540f * p
            (sin(2.0 * PI * f * t).toFloat() * 0.65f +
                sin(2.0 * PI * f * 1.5 * t).toFloat() * 0.35f) * exp(-6f * p) * 0.45f
        }
        buffers[Effect.WALL_JUMP] = synth(0.14f) { t, d ->
            val p = t / d
            val snap = if (t < 0.024f) (Random.nextFloat() * 2f - 1f) * 0.35f else 0f
            (sin(2.0 * PI * (330f + 350f * p) * t).toFloat() * 0.6f + snap) * exp(-7f * p) * 0.48f
        }
        buffers[Effect.HALT_CLICK] = synth(0.10f) { t, d ->
            val p = t / d
            val skid = (Random.nextFloat() * 2f - 1f) * 0.35f
            val click = sin(2.0 * PI * (170f - 85f * p) * t).toFloat() * 0.55f
            (skid + click) * exp(-11f * p) * 0.45f
        }
        buffers[Effect.ROLL_WHOOSH] = synth(0.20f) { t, d ->
            val p = t / d
            val noise = (Random.nextFloat() * 2f - 1f) * 0.30f
            val tone = sin(2.0 * PI * (240f - 110f * p) * t).toFloat() * 0.32f
            (noise + tone) * sin(PI * p).toFloat() * 0.45f
        }
        buffers[Effect.LAND_THUD] = synth(0.09f) { t, d ->
            val p = t / d
            sin(2.0 * PI * (135f - 65f * p) * t).toFloat() * exp(-14f * p) * 0.45f
        }
        buffers[Effect.COIN_CHIME] = synth(0.18f) { t, d ->
            val p = t / d
            val f = if (p < 0.38f) 987.77f else 1318.51f
            sin(2.0 * PI * f * t).toFloat() * exp(-7f * p) * 0.42f
        }
        buffers[Effect.STAR_FANFARE] = synth(0.42f) { t, d ->
            val p = t / d
            val f = when {
                p < 0.28f -> 783.99f
                p < 0.56f -> 987.77f
                else -> 1567.98f
            }
            (sin(2.0 * PI * f * t).toFloat() * 0.7f +
                sin(2.0 * PI * f * 2.0 * t).toFloat() * 0.25f) * exp(-4.2f * p) * 0.48f
        }
        buffers[Effect.CHECKPOINT] = synth(0.36f) { t, d ->
            val p = t / d
            val chord = sin(2.0 * PI * 523.25 * t).toFloat() +
                sin(2.0 * PI * 659.25 * t).toFloat() +
                sin(2.0 * PI * 783.99 * t).toFloat()
            chord * 0.26f * exp(-4.5f * p)
        }
        buffers[Effect.HAZARD_HIT] = synth(0.26f) { t, d ->
            val p = t / d
            val freq = 220f - 140f * p
            val saw = ((t * freq) % 1f) * 2f - 1f
            val grit = (Random.nextFloat() * 2f - 1f) * 0.45f
            (saw * 0.5f + grit) * exp(-6.5f * p) * 0.52f
        }
        buffers[Effect.LEVEL_CLEAR] = synth(0.62f) { t, d ->
            val p = t / d
            val f = when {
                p < 0.22f -> 523.25f
                p < 0.44f -> 659.25f
                p < 0.66f -> 783.99f
                else -> 1046.50f
            }
            (sin(2.0 * PI * f * t).toFloat() * 0.7f +
                sin(2.0 * PI * f * 1.5 * t).toFloat() * 0.25f) * exp(-3.2f * p) * 0.50f
        }
    }

    fun play(effect: Effect) {
        if (isMuted || released) return
        val pcm = buffers[effect] ?: return
        executor.execute {
            if (isMuted || released) return@execute
            try {
                val byteCount = pcm.size * 2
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
                    .setBufferSizeInBytes(byteCount)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.setNotificationMarkerPosition(pcm.size)
                track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(t: AudioTrack) {
                        try {
                            t.stop()
                            t.release()
                        } catch (_: IllegalStateException) {
                        }
                    }

                    override fun onPeriodicNotification(t: AudioTrack) {}
                })
                track.play()
            } catch (_: Throwable) {
                // Ignore transient audio device errors
            }
        }
    }

    fun release() {
        released = true
        executor.shutdownNow()
    }

    private fun synth(durationSec: Float, sampler: (t: Float, dur: Float) -> Float): ShortArray {
        val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i / sampleRate.toFloat()
            val v = sampler(t, durationSec).coerceIn(-1f, 1f)
            out[i] = (v * 32767f).toInt().toShort()
        }
        return out
    }
}
