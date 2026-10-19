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
            .apply()
        // La notification en cours prend le changement tout de suite.
        TimerEngine.sync(context.applicationContext)
    }
}
