package fr.marius.repcounter

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

enum class Phase { PREP, WORK, REST, TRANSITION }
enum class Status { IDLE, RUNNING, PAUSED, DONE }

/**
 * État du minuteur. Pendant RUNNING, la phase se termine à [phaseEndsAt] (heure murale) ;
 * pendant PAUSED, il reste [pausedRemainingMs].
 */
data class TimerState(
    val config: TimerConfig = TimerConfig(),
    val status: Status = Status.IDLE,
    val set: Int = 1,
    val phase: Phase = Phase.WORK,
    val phaseEndsAt: Long = 0,
    val pausedRemainingMs: Long = 0,
) {
    val isActive get() = status == Status.RUNNING || status == Status.PAUSED

    val phaseDurationMs: Long
        get() = 1000L * when (phase) {
            Phase.PREP -> config.prepSec
            Phase.WORK -> config.workSec
            Phase.REST -> config.restSec
            Phase.TRANSITION -> config.transitionSec
        }

    fun remainingMs(now: Long = System.currentTimeMillis()): Long = when (status) {
        Status.RUNNING -> (phaseEndsAt - now).coerceIn(0, phaseDurationMs)
        Status.PAUSED -> pausedRemainingMs
        Status.IDLE -> phaseDurationMs
        Status.DONE -> 0
    }

    /** Secondes écoulées depuis le début de la séance (barre de progression de la notification). */
    fun elapsedSec(now: Long = System.currentTimeMillis()): Int {
        val c = config
        if (status == Status.DONE) return c.totalSec
        if (status == Status.IDLE) return 0
        val before = when (phase) {
            Phase.PREP -> 0
            Phase.WORK -> c.prepSec + (set - 1) * (c.workSec + c.restSec)
            Phase.REST -> c.prepSec + (set - 1) * (c.workSec + c.restSec) + c.workSec
            Phase.TRANSITION -> c.totalSec - c.transitionSec
        }
        val inPhase = ((phaseDurationMs - remainingMs(now)) / 1000).toInt()
        return (before + inPhase).coerceIn(0, c.totalSec)
    }
}

object TimerEngine {
    private const val PREFS = "timer_v2"

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state

    /** Réglages de l'onglet Minuteur (sans preset), gardés d'une fois sur l'autre. */
    private val _quick = MutableStateFlow(TimerConfig())
    val quick: StateFlow<TimerConfig> = _quick

    private var loaded = false

    fun current(context: Context): TimerState {
        ensureLoaded(context)
        return _state.value
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _quick.value = p.getString("quick", null)?.let { runCatching { TimerConfig.fromJson(JSONObject(it)) }.getOrNull() }
            ?: TimerConfig()
        _state.value = TimerState(
            config = p.getString("config", null)?.let { runCatching { TimerConfig.fromJson(JSONObject(it)) }.getOrNull() }
                ?: _quick.value,
            status = Status.entries[p.getInt("status", 0)],
            set = p.getInt("set", 1),
            phase = Phase.entries[p.getInt("phase", 1)],
            phaseEndsAt = p.getLong("phaseEndsAt", 0),
            pausedRemainingMs = p.getLong("pausedRemainingMs", 0),
        )
        loaded = true
    }

    /** Rattrape les phases terminées pendant que l'app était en arrière-plan (sans son). */
    fun refresh(context: Context) {
        ensureLoaded(context)
        catchUp(context)
    }

    // ---- Actions ----

    fun setQuick(context: Context, config: TimerConfig) {
        ensureLoaded(context)
        // Le minuteur rapide n'a ni préparation ni temps entre exercices.
        val c = config.copy(name = "", prepSec = 0, transitionSec = 0)
        _quick.value = c
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("quick", c.toJson().toString()).apply()
    }

    fun start(context: Context, config: TimerConfig) = update(context) {
        val first = if (config.prepSec > 0) Phase.PREP else Phase.WORK
        val s = TimerState(config = config, status = Status.RUNNING, set = 1, phase = first)
        s.copy(phaseEndsAt = System.currentTimeMillis() + s.phaseDurationMs)
    }

    fun togglePause(context: Context) = update(context) {
        val now = System.currentTimeMillis()
        when (it.status) {
            Status.RUNNING -> it.copy(status = Status.PAUSED, pausedRemainingMs = it.remainingMs(now))
            Status.PAUSED -> it.copy(status = Status.RUNNING, phaseEndsAt = now + it.pausedRemainingMs)
            else -> it
        }
    }

    /** Passe directement à la phase suivante (ex. sauter le repos). */
    fun skip(context: Context) {
        ensureLoaded(context)
        if (!_state.value.isActive) return
        update(context) {
            val n = next(it, System.currentTimeMillis())
            // Passer une phase en pause relance le minuteur.
            if (n.status == Status.DONE) n else n.copy(status = Status.RUNNING)
        }
        // Même signal qu'une fin de phase normale (vibration et son selon les Réglages).
        Feedback.phaseChanged(context, _state.value)
    }

    /**
     * Revenir en arrière : après 3 s dans la phase, la recommence ; sinon revient à la
     * phase précédente (pleine durée). Garde l'état en cours ou en pause.
     */
    fun previous(context: Context) = update(context) {
        if (!it.isActive) return@update it
        val now = System.currentTimeMillis()
        val c = it.config
        val elapsedMs = it.phaseDurationMs - it.remainingMs(now)
        val target = if (elapsedMs > 3000) it else when (it.phase) {
            Phase.PREP -> it
            Phase.WORK -> when {
                it.set == 1 && c.prepSec > 0 -> it.copy(phase = Phase.PREP)
                it.set == 1 -> it
                c.restSec > 0 -> it.copy(phase = Phase.REST, set = it.set - 1)
                else -> it.copy(phase = Phase.WORK, set = it.set - 1)
            }
            Phase.REST -> it.copy(phase = Phase.WORK)
            Phase.TRANSITION -> it.copy(phase = Phase.WORK, set = c.sets)
        }
        if (it.status == Status.PAUSED) target.copy(pausedRemainingMs = target.phaseDurationMs)
        else target.copy(phaseEndsAt = now + target.phaseDurationMs)
    }

    fun stop(context: Context) = update(context) { it.copy(status = Status.IDLE, set = 1, phase = Phase.WORK) }

    /**
     * Fin de phase (service ou alarme de secours). Joue le signal seulement si la phase
     * a vraiment changé, pour ne pas doubler le bip.
     */
    fun onPhaseEnd(context: Context) {
        ensureLoaded(context)
        val before = _state.value
        catchUp(context)
        val after = _state.value
        if (after != before) Feedback.phaseChanged(context, after)
    }

    // ---- Interne ----

    private fun catchUp(context: Context) {
        var s = _state.value
        val now = System.currentTimeMillis()
        var changed = false
        // Tolérance de 150 ms : l'échéance peut être atteinte un poil en avance.
        while (s.status == Status.RUNNING && s.phaseEndsAt <= now + 150) {
            s = next(s, s.phaseEndsAt)
            changed = true
        }
        if (changed) {
            _state.value = s
            save(context, s)
            sync(context.applicationContext, s)
        }
    }

    /** Phase suivante, démarrée à l'instant [from]. */
    private fun next(s: TimerState, from: Long): TimerState {
        val c = s.config
        fun go(phase: Phase, set: Int = s.set): TimerState {
            val n = s.copy(phase = phase, set = set)
            return n.copy(phaseEndsAt = from + n.phaseDurationMs)
        }
        return when (s.phase) {
            Phase.PREP -> go(Phase.WORK)
            Phase.WORK -> when {
                s.set < c.sets && c.restSec > 0 -> go(Phase.REST)
                s.set < c.sets -> go(Phase.WORK, s.set + 1)
                c.transitionSec > 0 -> go(Phase.TRANSITION)
                else -> s.copy(status = Status.DONE)
            }
            Phase.REST -> go(Phase.WORK, s.set + 1)
            Phase.TRANSITION -> s.copy(status = Status.DONE)
        }
    }

    private inline fun update(context: Context, transform: (TimerState) -> TimerState) {
        ensureLoaded(context)
        val s = transform(_state.value)
        _state.value = s
        save(context, s)
        sync(context.applicationContext, s)
    }

    /** Propage l'état : notification live, service (bips), tuile, alarme de secours. */
    fun sync(context: Context, s: TimerState = current(context)) {
        WorkoutRunStore.onTimerState(context, s)
        LiveNotifier.update(context, s)
        if (s.isActive) TimerService.ensureRunning(context) else TimerService.stop(context)
        runCatching {
            TileService.requestListeningState(context, ComponentName(context, ChronoTileService::class.java))
        }
        scheduleAlarm(context, if (s.status == Status.RUNNING) s.phaseEndsAt else 0)
    }

    private fun save(context: Context, s: TimerState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("config", s.config.toJson().toString())
            .putInt("status", s.status.ordinal)
            .putInt("set", s.set)
            .putInt("phase", s.phase.ordinal)
            .putLong("phaseEndsAt", s.phaseEndsAt)
            .putLong("pausedRemainingMs", s.pausedRemainingMs)
            .apply()
    }

    /** Alarme exacte de secours : fait avancer la phase même si le service a été tué. */
    private fun scheduleAlarm(context: Context, at: Long) {
        val pending = alarmIntent(context, ActionReceiver.ACTION_PHASE_END, 0)
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(pending)
        if (at > 0) setExact(context, at, pending)
    }

    fun alarmIntent(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        code,
        Intent(context, ActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun setExact(context: Context, at: Long, pending: PendingIntent) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (canExact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }
}

/** Vibration + bip à chaque changement de phase (fonctionne écran verrouillé). */
object Feedback {
    fun phaseChanged(context: Context, s: TimerState) {
        val pattern = when {
            s.status == Status.DONE -> longArrayOf(0, 300, 120, 300, 120, 600)
            s.phase == Phase.WORK -> longArrayOf(0, 450)
            else -> longArrayOf(0, 200, 120, 200)
        }
        if (AppSettings.current(context).vibrate) vibrate(context, pattern)
        SoftBeep.ensureLoaded(context)
        SoftBeep.go()
    }

    private fun vibrate(context: Context, pattern: LongArray) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        val effect = VibrationEffect.createWaveform(pattern, -1)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            vibrator.vibrate(effect)
        }
    }
}

fun formatSec(totalSec: Long): String {
    val h = totalSec / 3600
    val m = totalSec % 3600 / 60
    val s = totalSec % 60
    // Au-delà d'une heure : 1:05:00 plutôt que 65:00.
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Arrondi au-dessus : un minuteur affiche 0:30 jusqu'à la dernière fraction de seconde. */
fun formatRemaining(ms: Long): String = formatSec((ms + 999) / 1000)
