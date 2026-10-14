package fr.marius.repcounter

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Réglages du minuteur : X séries de [workSec] secondes, [restSec] secondes de repos entre chaque. */
data class TimerConfig(
    val sets: Int = 4,
    val workSec: Int = 30,
    val restSec: Int = 150,
) {
    val totalSec get() = sets * workSec + (sets - 1) * restSec
}

enum class Phase { WORK, REST }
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
        get() = 1000L * if (phase == Phase.WORK) config.workSec else config.restSec

    fun remainingMs(now: Long = System.currentTimeMillis()): Long = when (status) {
        Status.RUNNING -> (phaseEndsAt - now).coerceAtLeast(0)
        Status.PAUSED -> pausedRemainingMs
        Status.IDLE -> 1000L * config.workSec
        Status.DONE -> 0
    }

    /** Secondes écoulées depuis le début de la séance (pour la barre de progression). */
    fun elapsedSec(now: Long = System.currentTimeMillis()): Int {
        val c = config
        val before = (set - 1) * (c.workSec + c.restSec) + if (phase == Phase.REST) c.workSec else 0
        val inPhase = ((phaseDurationMs - remainingMs(now)) / 1000).toInt()
        return when (status) {
            Status.DONE -> c.totalSec
            Status.IDLE -> 0
            else -> (before + inPhase).coerceIn(0, c.totalSec)
        }
    }
}

object TimerEngine {
    private const val PREFS = "timer"

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state

    private var loaded = false

    fun current(context: Context): TimerState {
        ensureLoaded(context)
        return _state.value
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = TimerState(
            config = TimerConfig(
                sets = p.getInt("sets", 4),
                workSec = p.getInt("workSec", 30),
                restSec = p.getInt("restSec", 150),
            ),
            status = Status.entries[p.getInt("status", 0)],
            set = p.getInt("set", 1),
            phase = Phase.entries[p.getInt("phase", 0)],
            phaseEndsAt = p.getLong("phaseEndsAt", 0),
            pausedRemainingMs = p.getLong("pausedRemainingMs", 0),
        )
        loaded = true
    }

    /** Rattrape les phases terminées pendant que l'app était en arrière-plan. */
    fun refresh(context: Context) {
        ensureLoaded(context)
        catchUp(context)
    }

    // ---- Actions ----

    fun setConfig(context: Context, config: TimerConfig) = update(context) {
        if (it.isActive) it else it.copy(config = config, status = Status.IDLE)
    }

    fun start(context: Context) = update(context) {
        it.copy(
            status = Status.RUNNING,
            set = 1,
            phase = Phase.WORK,
            phaseEndsAt = System.currentTimeMillis() + 1000L * it.config.workSec,
        )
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
    fun skip(context: Context) = update(context) {
        if (it.isActive) next(it, System.currentTimeMillis()) else it
    }

    fun stop(context: Context) = update(context) { it.copy(status = Status.IDLE, set = 1, phase = Phase.WORK) }

    /** Appelé par l'alarme de fin de phase. */
    fun onPhaseAlarm(context: Context) {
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
        // Tolérance de 300 ms : l'alarme peut arriver un poil avant l'échéance.
        while (s.status == Status.RUNNING && s.phaseEndsAt <= now + 300) {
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
        val wasPaused = s.status == Status.PAUSED
        val n = when {
            s.phase == Phase.WORK && s.set >= c.sets -> return s.copy(status = Status.DONE)
            s.phase == Phase.WORK && c.restSec > 0 ->
                s.copy(phase = Phase.REST, phaseEndsAt = from + 1000L * c.restSec)
            else -> s.copy(phase = Phase.WORK, set = s.set + 1, phaseEndsAt = from + 1000L * c.workSec)
        }
        // Passer une phase en pause relance le minuteur.
        return if (wasPaused) n.copy(status = Status.RUNNING) else n
    }

    private inline fun update(context: Context, transform: (TimerState) -> TimerState) {
        ensureLoaded(context)
        val s = transform(_state.value)
        _state.value = s
        save(context, s)
        sync(context.applicationContext, s)
    }

    /** Propage l'état : notification live, tuile, alarme de fin de phase. */
    fun sync(context: Context, s: TimerState = current(context)) {
        LiveNotifier.update(context, s)
        runCatching {
            TileService.requestListeningState(context, ComponentName(context, ChronoTileService::class.java))
        }
        scheduleAlarm(context, if (s.status == Status.RUNNING) s.phaseEndsAt else 0)
    }

    private fun save(context: Context, s: TimerState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("sets", s.config.sets)
            .putInt("workSec", s.config.workSec)
            .putInt("restSec", s.config.restSec)
            .putInt("status", s.status.ordinal)
            .putInt("set", s.set)
            .putInt("phase", s.phase.ordinal)
            .putLong("phaseEndsAt", s.phaseEndsAt)
            .putLong("pausedRemainingMs", s.pausedRemainingMs)
            .apply()
    }

    private fun scheduleAlarm(context: Context, at: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_PHASE_END),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(pending)
        if (at <= 0) return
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
        vibrate(context, pattern)
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_ALARM, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 400)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 600)
        }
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
    val m = totalSec / 60
    val s = totalSec % 60
    return "%d:%02d".format(m, s)
}

/** Arrondi au-dessus : un minuteur affiche 0:30 jusqu'à la dernière fraction de seconde. */
fun formatRemaining(ms: Long): String = formatSec((ms + 999) / 1000)
