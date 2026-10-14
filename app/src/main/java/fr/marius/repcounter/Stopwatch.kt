package fr.marius.repcounter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Chronomètre basique : démarrer / pause / remise à zéro. Survit à la fermeture de l'app. */
data class StopwatchState(
    val running: Boolean = false,
    val accumMs: Long = 0,
    val startedAt: Long = 0,
) {
    fun elapsed(now: Long = System.currentTimeMillis()) = accumMs + if (running) now - startedAt else 0
}

object Stopwatch {
    private const val PREFS = "stopwatch"
    private val _state = MutableStateFlow(StopwatchState())
    val state: StateFlow<StopwatchState> = _state
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = StopwatchState(
            running = p.getBoolean("running", false),
            accumMs = p.getLong("accumMs", 0),
            startedAt = p.getLong("startedAt", 0),
        )
        loaded = true
    }

    fun toggle(context: Context) = update(context) {
        val now = System.currentTimeMillis()
        if (it.running) it.copy(running = false, accumMs = it.elapsed(now))
        else it.copy(running = true, startedAt = now)
    }

    fun reset(context: Context) = update(context) { StopwatchState() }

    private inline fun update(context: Context, transform: (StopwatchState) -> StopwatchState) {
        ensureLoaded(context)
        val s = transform(_state.value)
        _state.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("running", s.running)
            .putLong("accumMs", s.accumMs)
            .putLong("startedAt", s.startedAt)
            .apply()
    }
}

/** 1:23.45 — minutes, secondes, centièmes. */
fun formatStopwatch(ms: Long): String {
    val cs = (ms / 10) % 100
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%02d:%02d.%02d".format(m, s, cs)
}
