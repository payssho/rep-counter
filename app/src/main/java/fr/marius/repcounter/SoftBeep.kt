package fr.marius.repcounter

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Bips doux générés à la volée (sinusoïde avec enveloppe), joués sur le flux média :
 * ils se mélangent à la musique dans les écouteurs sans la mettre en pause
 * (aucune demande de focus audio).
 */
object SoftBeep {
    private const val RATE = 44_100
    private const val PREFS = "settings"

    /** Volume des bips, de 0 (muet) à 1, réglable depuis l'écran du minuteur. */
    private val _volume = MutableStateFlow(0.7f)
    val volume: StateFlow<Float> = _volume
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        _volume.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("beepVolume", 0.7f)
        loaded = true
    }

    fun setVolume(context: Context, v: Float) {
        _volume.value = v.coerceIn(0f, 1f)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("beepVolume", _volume.value).apply()
    }

    private val tick by lazy { tone(freq = 880.0, ms = 110, volume = 0.7) }
    private val go by lazy { tone(freq = 1320.0, ms = 260, volume = 0.8) }

    /** Décompte : 3, 2, 1. */
    fun tick() = play(tick)

    /** Fin de phase : un peu plus aigu et plus long, reconnaissable. */
    fun go() = play(go)

    private fun play(samples: ShortArray) {
        val v = _volume.value
        if (v <= 0f) return
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            // Courbe quadratique : le curseur paraît linéaire à l'oreille.
            track.setVolume(v * v)
            track.setNotificationMarkerPosition(samples.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) = t.release()
                override fun onPeriodicNotification(t: AudioTrack) = Unit
            })
            track.play()
        }
    }

    /** Attaque de 8 ms (pas de clic) puis décroissance exponentielle : un « ding » doux. */
    private fun tone(freq: Double, ms: Int, volume: Double): ShortArray {
        val n = RATE * ms / 1000
        val attack = RATE * 8 / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            val env = min(1.0, i.toDouble() / attack) * exp(-4.0 * i / n)
            val v = sin(2 * PI * freq * t) * 0.8 + sin(2 * PI * freq * 2 * t) * 0.2
            (v * env * volume * Short.MAX_VALUE).toInt().toShort()
        }
    }
}
