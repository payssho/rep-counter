package fr.marius.repcounter

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Sons proposés dans les Réglages. */
enum class BeepSound(val label: String) { SOFT("Doux"), DIGITAL("Bip"), BELL("Cloche"), WOOD("Bois") }

/**
 * Bips du décompte 3-2-1 et du changement de phase, générés à la volée.
 *
 * Pour qu'on les entende par-dessus la musique sans la couper : ils sont normalisés au
 * maximum et, si le réglage est actif, l'app demande un focus audio « transitoire avec
 * atténuation » (comme un GPS). La musique baisse un court instant puis remonte, elle
 * n'est jamais mise en pause.
 */
object SoftBeep {
    private const val RATE = 44_100
    private const val PREFS = "settings"

    /** Volume des bips, de 0 (muet) à 1. */
    private val _volume = MutableStateFlow(0.85f)
    val volume: StateFlow<Float> = _volume
    private var loaded = false
    private var app: Context? = null

    fun ensureLoaded(context: Context) {
        if (loaded) return
        app = context.applicationContext
        _volume.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("beepVolume", 0.85f)
        loaded = true
    }

    fun setVolume(context: Context, v: Float) {
        _volume.value = v.coerceIn(0f, 1f)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("beepVolume", _volume.value).apply()
    }

    private val cache = HashMap<Pair<BeepSound, Boolean>, ShortArray>()

    /** Décompte : 3, 2, 1. */
    fun tick() = play(isGo = false)

    /** Fin de phase : plus aigu et plus long, reconnaissable. */
    fun go() = play(isGo = true)

    private fun play(isGo: Boolean) {
        val context = app ?: return
        val v = _volume.value
        if (v <= 0f) return
        val settings = AppSettings.current(context)
        val samples = cache.getOrPut(settings.sound to isGo) { synth(settings.sound, isGo) }
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (settings.duckMusic) duck(context, attributes)
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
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
            // Courbe douce : 50 % du curseur reste bien audible.
            track.setVolume(min(1f, v * (2f - v)))
            track.setNotificationMarkerPosition(samples.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) = t.release()
                override fun onPeriodicNotification(t: AudioTrack) = Unit
            })
            track.play()
        }
    }

    // ---- Atténuation de la musique pendant les bips ----

    private val handler = Handler(Looper.getMainLooper())
    private var focus: AudioFocusRequest? = null
    private val release = Runnable {
        val c = app ?: return@Runnable
        focus?.let { c.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    /** Garde le focus pendant toute la série 3-2-1, puis le rend peu après le dernier son. */
    private fun duck(context: Context, attributes: AudioAttributes) {
        handler.removeCallbacks(release)
        if (focus == null) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener { }
                .build()
            runCatching { context.getSystemService(AudioManager::class.java).requestAudioFocus(request) }
            focus = request
        }
        handler.postDelayed(release, 1700)
    }

    // ---- Synthèse ----

    private fun synth(sound: BeepSound, isGo: Boolean): ShortArray {
        val raw = when (sound) {
            // Ding sinusoïdal doux, attaque sans clic.
            BeepSound.SOFT -> if (isGo) render(300) { t, i, n ->
                env(i, n, 4.0) * (sin(2 * PI * 1320 * t) * 0.8 + sin(2 * PI * 2640 * t) * 0.2)
            } else render(150) { t, i, n ->
                env(i, n, 4.0) * (sin(2 * PI * 880 * t) * 0.8 + sin(2 * PI * 1760 * t) * 0.2)
            }
            // Bip numérique : presque carré (saturation douce), net et perçant.
            BeepSound.DIGITAL -> if (isGo) render(320) { t, i, n ->
                flat(i, n) * tanh(3 * sin(2 * PI * 1500 * t))
            } else render(120) { t, i, n ->
                flat(i, n) * tanh(3 * sin(2 * PI * 1000 * t))
            }
            // Cloche : partiels inharmoniques qui s'éteignent à des vitesses différentes.
            BeepSound.BELL -> {
                val f = if (isGo) 1046.0 else 784.0
                render(if (isGo) 900 else 500) { t, i, _ ->
                    val a = min(1.0, i / (RATE * 0.004))
                    a * (sin(2 * PI * f * t) * exp(-t * 4) +
                        sin(2 * PI * f * 2.76 * t) * 0.5 * exp(-t * 9) +
                        sin(2 * PI * f * 5.4 * t) * 0.25 * exp(-t * 16))
                }
            }
            // Bloc de bois : coup très court ; le signal de phase en tape deux.
            BeepSound.WOOD -> {
                val knock = { t: Double ->
                    if (t < 0) 0.0 else exp(-t * 60) * (sin(2 * PI * 1250 * t) + sin(2 * PI * 2600 * t) * 0.4)
                }
                if (isGo) render(320) { t, _, _ -> knock(t) + knock(t - 0.16) } else render(110) { t, _, _ -> knock(t) }
            }
        }
        return normalize(raw)
    }

    private fun render(ms: Int, f: (t: Double, i: Int, n: Int) -> Double): DoubleArray {
        val n = RATE * ms / 1000
        return DoubleArray(n) { i -> f(i.toDouble() / RATE, i, n) }
    }

    /** Attaque de 8 ms puis décroissance exponentielle. */
    private fun env(i: Int, n: Int, decay: Double) = min(1.0, i / (RATE * 0.008)) * exp(-decay * i / n)

    /** Fondu de 5 ms aux deux bouts, plein au milieu. */
    private fun flat(i: Int, n: Int): Double {
        val edge = RATE * 0.005
        return min(1.0, min(i / edge, (n - i) / edge))
    }

    /** Pic à 98 % de la pleine échelle : le plus fort possible sans saturer. */
    private fun normalize(x: DoubleArray): ShortArray {
        val peak = x.maxOf { abs(it) }.coerceAtLeast(1e-6)
        return ShortArray(x.size) { (x[it] / peak * 0.98 * Short.MAX_VALUE).toInt().toShort() }
    }
}
