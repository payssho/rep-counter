package fr.marius.repcounter

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Service au premier plan pendant toute la séance (pause comprise) : il joue les bips 3-2-1 à la
 * seconde près et enchaîne les phases à l'heure exacte, même écran éteint.
 * L'alarme exacte de TimerEngine reste en secours si le système tue le service.
 */
class TimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var refresher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        SoftBeep.ensureLoaded(this)
        val s = TimerEngine.current(this)
        if (!s.isActive) {
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        lastStartId = startId
        val notification = LiveNotifier.build(this, s)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(LiveNotifier.ID_LIVE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(LiveNotifier.ID_LIVE, notification)
        }
        acquireWakeLock(s)
        if (loop?.isActive != true) loop = scope.launch { run() }
        if (refresher?.isActive != true) refresher = scope.launch { refreshNotification() }
        return START_NOT_STICKY
    }

    private suspend fun run() {
        // Bips déjà joués, pour ne jamais rejouer le même (clé : fin de phase + seconde).
        val played = HashSet<Long>()
        while (scope.isActive) {
            val s = TimerEngine.current(this)
            if (!s.isActive) break
            // En pause, le service reste au premier plan (la notification ne doit pas
            // disparaître) et attend la reprise.
            if (s.status == Status.PAUSED) {
                delay(250)
                continue
            }
            val now = System.currentTimeMillis()
            val end = s.phaseEndsAt

            // Prochain événement : un bip à -3 s, -2 s, -1 s, ou la fin de la phase.
            val nextTick = (3 downTo 1)
                .map { end - it * 1000L }
                .firstOrNull { it > now - 50 && (it * 10 + 1) !in played && it >= end - s.phaseDurationMs + 300 }
            val target = nextTick ?: end
            // Attente par petits morceaux : une pause ou un « passer » change l'échéance.
            if (target - now > 300) {
                delay(250)
                continue
            }
            delay((target - now).coerceAtLeast(0))

            // L'état a pu changer pendant l'attente (pause, passer).
            val after = TimerEngine.current(this)
            if (after.status != Status.RUNNING || after.phaseEndsAt != end) continue
            if (nextTick != null) {
                played += nextTick * 10 + 1
                SoftBeep.tick()
            } else {
                TimerEngine.onPhaseEnd(applicationContext)
            }
        }
        // Ne s'arrête pas si un nouveau démarrage est arrivé entre-temps.
        running = false
        if (!stopSelfResult(lastStartId) && TimerEngine.current(this).isActive) {
            running = true
            loop = scope.launch { run() }
            if (refresher?.isActive != true) refresher = scope.launch { refreshNotification() }
        }
    }

    /**
     * Réécrit la notification juste après chaque seconde du compte à rebours : le temps
     * restant et la barre de progression restent à jour dans le volet et sur l'écran verrouillé.
     */
    private suspend fun refreshNotification() {
        while (scope.isActive) {
            val s = TimerEngine.current(this)
            if (!s.isActive) break
            if (s.status == Status.PAUSED) {
                delay(250)
                continue
            }
            LiveNotifier.update(applicationContext, s)
            val now = System.currentTimeMillis()
            val untilNextSecond = Math.floorMod(s.phaseEndsAt - now, 1000L)
            delay(untilNextSecond + 30)
        }
    }

    private fun acquireWakeLock(s: TimerState) {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "repcounter:timer").apply {
            setReferenceCounted(false)
            // Garde-fou : jamais plus que la durée de la séance + 5 min.
            acquire((s.config.totalSec + 300) * 1000L)
        }
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        runCatching { wakeLock?.release() }
        // En pause, la notification reste affichée ; sinon elle disparaît avec le service.
        if (TimerEngine.current(this).isActive) {
            stopForeground(STOP_FOREGROUND_DETACH)
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java).cancel(LiveNotifier.ID_LIVE)
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var running = false

        fun ensureRunning(context: Context) {
            // Déjà lancé : la boucle relit l'état à chaque événement.
            if (running) return
            if (!startDirect(context)) {
                // Démarrage refusé depuis l'arrière-plan (ex. tuile, bouton de notification) :
                // une alarme exacte quasi immédiate a le droit de le lancer.
                TimerEngine.setExact(
                    context,
                    System.currentTimeMillis() + 100,
                    TimerEngine.alarmIntent(context, ActionReceiver.ACTION_ENSURE_SERVICE, 1),
                )
            }
        }

        /** Lancement direct, sans repli (utilisé par l'alarme de secours). */
        fun startDirect(context: Context): Boolean = runCatching {
            context.startForegroundService(Intent(context, TimerService::class.java))
        }.isSuccess

        fun stop(context: Context) {
            context.stopService(Intent(context, TimerService::class.java))
        }
    }
}
