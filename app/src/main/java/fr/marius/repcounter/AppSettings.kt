package fr.marius.repcounter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Réglages de l'onglet Réglages : ce que l'app affiche pendant une séance. */
data class Settings(
    /** Affichage live Android 16 : pastille de la barre d'état et Now Bar. */
    val liveUpdate: Boolean = true,
    /** Jauge circulaire qui se vide dans la pastille, à côté du temps. */
    val chipGauge: Boolean = true,
    /** Boutons retour / pause / passer dans la notification (sans eux, elle est plus petite). */
    val notifButtons: Boolean = true,
    /** Vibration à chaque changement de phase. */
    val vibrate: Boolean = true,
    /** Son des bips 3-2-1 et du changement de phase. */
    val sound: BeepSound = BeepSound.SOFT,
    /** Baisser la musique un court instant pendant les bips (sans la couper). */
    val duckMusic: Boolean = true,
    /** Unité des poids affichés (ils sont gardés en kg). */
    val weightUnit: WeightUnit = WeightUnit.KG,
)

object AppSettings {
    private const val PREFS = "settings"

    private val _state = MutableStateFlow(Settings())
    val state: StateFlow<Settings> = _state
    private var loaded = false

    fun current(context: Context): Settings {
        ensureLoaded(context)
        return _state.value
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = Settings(
            liveUpdate = p.getBoolean("liveUpdate", true),
            chipGauge = p.getBoolean("chipGauge", true),
            notifButtons = p.getBoolean("notifButtons", true),
            vibrate = p.getBoolean("vibrate", true),
            sound = BeepSound.entries.getOrElse(p.getInt("sound", 0)) { BeepSound.SOFT },
            duckMusic = p.getBoolean("duckMusic", true),
            weightUnit = WeightUnit.entries.getOrElse(p.getInt("weightUnit", 0)) { WeightUnit.KG },
        )
        loaded = true
    }

    fun update(context: Context, transform: (Settings) -> Settings) {
        ensureLoaded(context)
        val s = transform(_state.value)
        _state.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("liveUpdate", s.liveUpdate)
            .putBoolean("chipGauge", s.chipGauge)
            .putBoolean("notifButtons", s.notifButtons)
            .putBoolean("vibrate", s.vibrate)
            .putInt("sound", s.sound.ordinal)
            .putBoolean("duckMusic", s.duckMusic)
            .putInt("weightUnit", s.weightUnit.ordinal)
            .apply()
        // La notification en cours prend le changement tout de suite.
        TimerEngine.sync(context.applicationContext)
    }
}
