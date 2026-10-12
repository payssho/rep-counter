package fr.marius.repcounter

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * État courant : l'exercice en cours, le compteur de reps, le chrono de séance
 * et le minuteur de repos. Tous les temps sont en heure murale (currentTimeMillis)
 * pour pouvoir être passés tels quels à la notification (setWhen).
 */
data class WorkoutState(
    val exercise: String? = null,
    val totalSets: Int = 0,
    val targetReps: Int = 0,
    val restSeconds: Int = 0,
    val currentSet: Int = 1,
    val reps: Int = 0,
    val chronoRunning: Boolean = false,
    val chronoAccumMs: Long = 0,
    val chronoStartedAt: Long = 0,
    val restEndsAt: Long = 0,
) {
    val hasExercise get() = exercise != null
    val finished get() = hasExercise && currentSet > totalSets

    fun chronoElapsed(now: Long = System.currentTimeMillis()): Long =
        chronoAccumMs + if (chronoRunning) now - chronoStartedAt else 0

    fun restRemaining(now: Long = System.currentTimeMillis()): Long =
        if (restEndsAt > now) restEndsAt - now else 0

    fun isResting(now: Long = System.currentTimeMillis()) = restEndsAt > now

    /** Faut-il afficher la notification live ? */
    val isActive get() = hasExercise || chronoRunning || chronoAccumMs > 0 || restEndsAt > 0
}

object WorkoutRepository {
    private const val PREFS = "workout"

    private val _state = MutableStateFlow(WorkoutState())
    val state: StateFlow<WorkoutState> = _state

    private var loaded = false

    fun current(context: Context): WorkoutState {
        ensureLoaded(context)
        return _state.value
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = WorkoutState(
            exercise = p.getString("exercise", null),
            totalSets = p.getInt("totalSets", 0),
            targetReps = p.getInt("targetReps", 0),
            restSeconds = p.getInt("restSeconds", 0),
            currentSet = p.getInt("currentSet", 1),
            reps = p.getInt("reps", 0),
            chronoRunning = p.getBoolean("chronoRunning", false),
            chronoAccumMs = p.getLong("chronoAccumMs", 0),
            chronoStartedAt = p.getLong("chronoStartedAt", 0),
            restEndsAt = p.getLong("restEndsAt", 0),
        )
        loaded = true
    }

    // ---- Actions ----

    fun startExercise(context: Context, preset: Preset) = update(context) {
        val now = System.currentTimeMillis()
        it.copy(
            exercise = preset.name,
            totalSets = preset.sets,
            targetReps = preset.reps,
            restSeconds = preset.restSeconds,
            currentSet = 1,
            reps = 0,
            restEndsAt = 0,
            // Le chrono de séance démarre (ou continue) automatiquement.
            chronoRunning = true,
            chronoStartedAt = if (it.chronoRunning) it.chronoStartedAt else now,
        )
    }

    fun addRep(context: Context, delta: Int = 1) = update(context) {
        it.copy(reps = (it.reps + delta).coerceAtLeast(0))
    }

    fun finishSet(context: Context) = update(context) {
        if (!it.hasExercise || it.finished) return@update it
        val next = it.currentSet + 1
        val rest = if (next <= it.totalSets && it.restSeconds > 0) {
            System.currentTimeMillis() + it.restSeconds * 1000L
        } else 0L
        it.copy(currentSet = next, reps = 0, restEndsAt = rest)
    }

    fun skipRest(context: Context) = update(context) { it.copy(restEndsAt = 0) }

    fun addRest(context: Context, seconds: Int) = update(context) {
        val now = System.currentTimeMillis()
        val base = if (it.restEndsAt > now) it.restEndsAt else now
        it.copy(restEndsAt = base + seconds * 1000L)
    }

    fun toggleChrono(context: Context) = update(context) {
        val now = System.currentTimeMillis()
        if (it.chronoRunning) {
            it.copy(chronoRunning = false, chronoAccumMs = it.chronoAccumMs + now - it.chronoStartedAt)
        } else {
            it.copy(chronoRunning = true, chronoStartedAt = now)
        }
    }

    fun resetChrono(context: Context) = update(context) {
        it.copy(chronoRunning = false, chronoAccumMs = 0, chronoStartedAt = 0)
    }

    /** Termine l'exercice en cours (le chrono de séance continue). */
    fun endExercise(context: Context) = update(context) {
        it.copy(exercise = null, totalSets = 0, targetReps = 0, restSeconds = 0, currentSet = 1, reps = 0, restEndsAt = 0)
    }

    /** Fin de séance : tout est remis à zéro et la notification disparaît. */
    fun endSession(context: Context) = update(context) { WorkoutState() }

    // ---- Synchronisation ----

    private inline fun update(context: Context, transform: (WorkoutState) -> WorkoutState) {
        ensureLoaded(context)
        val newState = transform(_state.value)
        _state.value = newState
        save(context, newState)
        sync(context.applicationContext, newState)
    }

    /** Propage l'état : notification live, tuile du panneau rapide, alarme de fin de repos. */
    fun sync(context: Context, s: WorkoutState = current(context)) {
        LiveNotifier.update(context, s)
        runCatching {
            TileService.requestListeningState(context, ComponentName(context, ChronoTileService::class.java))
        }
        scheduleRestAlarm(context, s.restEndsAt)
    }

    private fun save(context: Context, s: WorkoutState) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("exercise", s.exercise)
            .putInt("totalSets", s.totalSets)
            .putInt("targetReps", s.targetReps)
            .putInt("restSeconds", s.restSeconds)
            .putInt("currentSet", s.currentSet)
            .putInt("reps", s.reps)
            .putBoolean("chronoRunning", s.chronoRunning)
            .putLong("chronoAccumMs", s.chronoAccumMs)
            .putLong("chronoStartedAt", s.chronoStartedAt)
            .putLong("restEndsAt", s.restEndsAt)
            .apply()
    }

    private fun scheduleRestAlarm(context: Context, endsAt: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_REST_DONE,
            Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_REST_DONE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(pending)
        if (endsAt <= System.currentTimeMillis()) return
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (canExact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pending)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, pending)
        }
    }

    private const val REQUEST_REST_DONE = 100
}

fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
