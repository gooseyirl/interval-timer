package com.gooseco.intervaltimer

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Beeps and buzzes. The beeps are sine tones made here as small WAV files in
 * the cache folder and played with SoundPool (low delay, no bundled audio).
 * They play on the media volume, so they mix over music and go to
 * headphones when they're plugged in.
 */
class Feedback(context: Context) {

    private val app = context.applicationContext

    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    // Each sound is a list of (frequency Hz, length ms); frequency 0 is silence.
    private val count = load("count", listOf(660 to 150))
    private val go = load("go", listOf(990 to 450))
    private val setEnd = load("set_end", listOf(880 to 600))
    private val triple = load("triple", listOf(990 to 250, 0 to 150, 990 to 250, 0 to 150, 990 to 500))

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Vibrator::class.java)
        }

    fun countdown() { play(count); buzz(longArrayOf(0, 120)) }

    fun go() { play(go); buzz(longArrayOf(0, 350)) }

    fun setEnded() { play(setEnd); buzz(longArrayOf(0, 600)) }

    fun finished() {
        play(triple)
        // Three buzzes in time with the three beeps.
        buzz(longArrayOf(0, 250, 150, 250, 150, 500))
    }

    fun release() {
        pool.release()
        vibrator?.cancel()
    }

    private fun play(id: Int) {
        if (id != 0) pool.play(id, 1f, 1f, 1, 0, 1f)
    }

    /** [pattern] is off, on, off, on... in ms, as in [VibrationEffect.createWaveform]. */
    private fun buzz(pattern: LongArray) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            val effect = VibrationEffect.createWaveform(pattern, -1)
            // Alarm usage, so it still buzzes when touch vibration is turned off.
            if (Build.VERSION.SDK_INT >= 33) {
                v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(
                    effect,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
                )
            }
        } catch (e: RuntimeException) {
            // A vibrator that refuses shouldn't stop the timer.
        }
    }

    private fun load(name: String, parts: List<Pair<Int, Int>>): Int = try {
        val file = File(app.cacheDir, "beep_$name.wav")
        file.writeBytes(wav(parts))
        pool.load(file.path, 1)
    } catch (e: Exception) {
        0
    }

    companion object {
        private const val RATE = 44_100

        /** A mono 16-bit WAV of the given tones, each faded in and out so it doesn't click. */
        fun wav(parts: List<Pair<Int, Int>>): ByteArray {
            val samples = ArrayList<Short>()
            for ((freq, ms) in parts) {
                val n = RATE * ms / 1000
                val fade = min(RATE * 8 / 1000, n / 2)
                for (i in 0 until n) {
                    val env = when {
                        freq == 0 -> 0.0
                        i < fade -> i.toDouble() / fade
                        i > n - fade -> (n - i).toDouble() / fade
                        else -> 1.0
                    }
                    val s = sin(2 * PI * freq * i / RATE) * env * 0.8
                    samples += (s * Short.MAX_VALUE).toInt().toShort()
                }
            }
            val data = samples.size * 2
            val buf = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
            buf.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
                .putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            buf.put("data".toByteArray()).putInt(data)
            samples.forEach { buf.putShort(it) }
            return buf.array()
        }
    }
}
