package app.songline.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

/** Tiny synthesized UI sounds (no asset files). */
class SoundFx {
    @Volatile
    var enabled: Boolean = true

    private val sampleRate = 22050

    private fun tone(freq: Double, ms: Int, vol: Double = 0.35): ShortArray {
        val n = sampleRate * ms / 1000
        return ShortArray(n) { i ->
            val env = minOf(1.0, i / (sampleRate * 0.01)) * minOf(1.0, (n - i) / (sampleRate * 0.04))
            (sin(2 * PI * freq * i / sampleRate) * env * vol * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun play(vararg notes: Pair<Double, Int>) {
        if (!enabled) return
        thread(name = "songline-sfx", isDaemon = true) {
            try {
                val parts = notes.map { tone(it.first, it.second) }
                val data = ShortArray(parts.sumOf { it.size })
                var o = 0
                parts.forEach { p ->
                    p.copyInto(data, o)
                    o += p.size
                }
                val track = AudioTrack(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    data.size * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE,
                )
                track.write(data, 0, data.size)
                track.play()
                Thread.sleep((data.size * 1000L / sampleRate) + 150)
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    fun tap() = play(880.0 to 35)
    fun scan() = play(660.0 to 60, 990.0 to 80)
    fun correct() = play(523.25 to 90, 659.25 to 90, 783.99 to 160)
    fun wrong() = play(220.0 to 160, 164.8 to 260)
    fun win() = play(523.25 to 110, 659.25 to 110, 783.99 to 110, 1046.5 to 300)
}
