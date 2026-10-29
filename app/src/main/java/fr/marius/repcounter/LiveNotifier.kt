package fr.marius.repcounter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import kotlin.math.roundToInt

/**
 * Notification « live » du minuteur, en Live Update Android 16 (pastille de la barre
 * d'état et Now Bar sur One UI). Voir build() pour le contenu.
 */
object LiveNotifier {
    const val CHANNEL_LIVE = "live_timer"
    const val ID_LIVE = 1
    const val CHANNEL_RUN = "workout_run"
    const val ID_BETWEEN = 2

    val WORK_COLOR = Color.parseColor("#C6F432")
    val REST_COLOR = Color.parseColor("#7CC8FF")
    val PREP_COLOR = Color.parseColor("#FFB547")

    fun phaseColor(phase: Phase) = when (phase) {
        Phase.WORK -> WORK_COLOR
        Phase.REST -> REST_COLOR
        Phase.PREP, Phase.TRANSITION -> PREP_COLOR
    }

    fun phaseLabel(phase: Phase) = when (phase) {
        Phase.PREP -> "Préparation"
        Phase.WORK -> "Travail"
        Phase.REST -> "Repos"
        Phase.TRANSITION -> "Exo suivant"
    }

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        // Live Updates refusées en IMPORTANCE_MIN : importance par défaut, mais silencieuse
        // (le bip et la vibration de changement de phase sont gérés par Feedback).
        val live = NotificationChannel(CHANNEL_LIVE, "Minuteur en cours", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(live)
        // Entre deux exos d'une séance : discrète, sans son ni pop-up.
        val run = NotificationChannel(CHANNEL_RUN, "Séance en cours", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(run)
        // Ancien canal de la première version.
        nm.deleteNotificationChannel("live_chrono")
        nm.deleteNotificationChannel("rest_done")
    }

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
    }

    /** La notification affichée a-t-elle réellement été promue en Live Update par le système ? */
    fun isPromoted(context: Context): Boolean? {
        if (Build.VERSION.SDK_INT < 36) return null
        val n = context.getSystemService(NotificationManager::class.java)
            .activeNotifications.firstOrNull { it.id == ID_LIVE } ?: return null
        return n.notification.flags and Notification.FLAG_PROMOTED_ONGOING != 0
    }

    fun update(context: Context, s: TimerState) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!s.isActive) {
            nm.cancel(ID_LIVE)
            updateBetween(context)
            return
        }
        nm.cancel(ID_BETWEEN)
        createChannels(context)
        nm.notify(ID_LIVE, build(context, s))
    }

    /**
     * Séance lancée mais aucun chrono en cours : une petite notification fixe rappelle où on
     * en est et rouvre l'app sur le choix du prochain exo. Pas de Live Update : rien ne défile.
     */
    private fun updateBetween(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val run = WorkoutRunStore.current(context)
        // Plus de séance, ou tous les exos faits : rien à choisir, la notification s'en va.
        if (run == null || (run.remaining.isEmpty() && run.current == null)) {
            nm.cancel(ID_BETWEEN)
            return
        }
        createChannels(context)
        val n = Notification.Builder(context, CHANNEL_RUN)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Choisis ton prochain exo")
            .setContentText("${run.name} · ${run.done.size}/${run.total} faits")
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setColor(WORK_COLOR)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent(context))
            // Séance finie plus tôt que prévu : on la clôt d'ici, sans ouvrir l'app.
            .addAction(action(context, ActionReceiver.ACTION_END_RUN, "Terminer la séance"))
            .build()
        nm.notify(ID_BETWEEN, n)
    }

    /**
     * Notification volontairement sobre :
     * - titre = où on en est (« Série 2/4 »), la Now Bar l'affiche en haut ;
     * - texte court = temps restant, la Now Bar et la pastille l'affichent en gros ;
     * - phase dite par la couleur (pastille de la barre d'état, rond à gauche) ;
     * - petite icône = jauge circulaire qui se vide (dans la pastille de la barre d'état).
     * Le temps est réécrit chaque seconde par TimerService.
     */
    fun build(context: Context, s: TimerState): Notification {
        val now = System.currentTimeMillis()
        val c = s.config
        val settings = AppSettings.current(context)
        val paused = s.status == Status.PAUSED
        val color = phaseColor(s.phase)
        val remainingMs = s.remainingMs(now)
        val remaining = formatRemaining(remainingMs)

        val step = when (s.phase) {
            Phase.PREP -> "Préparation"
            Phase.TRANSITION -> "Exo suivant"
            else -> "Série ${s.set}/${c.sets}"
        }

        val smallIcon = if (settings.liveUpdate && settings.chipGauge) {
            gauge(remainingMs.toFloat() / s.phaseDurationMs.coerceAtLeast(1))
        } else {
            Icon.createWithResource(context, R.drawable.ic_timer)
        }

        val b = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(smallIcon)
            .setLargeIcon(phaseDot(context, color, paused))
            .setContentTitle(step)
            .setContentText(if (paused) "En pause · $remaining" else remaining)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(color)
            .setContentIntent(openAppIntent(context))

        // Pendant une séance : le nom de l'exo en petit, en tête de la notification.
        if (WorkoutRunStore.current(context)?.current != null && c.name.isNotBlank()) b.setSubText(c.name)

        if (settings.notifButtons) {
            // Libellés en symboles typographiques (pas d'émoji) : Samsung n'affiche pas les
            // icônes des boutons, seulement leur texte. ❚❚ plutôt que ⏸, rendu en émoji.
            b.addAction(action(context, ActionReceiver.ACTION_PREV, "⏮\uFE0E"))
            b.addAction(action(context, ActionReceiver.ACTION_TOGGLE, if (paused) "▶\uFE0E" else "❚❚"))
            if (paused) b.addAction(action(context, ActionReceiver.ACTION_STOP, "■"))
            else b.addAction(action(context, ActionReceiver.ACTION_SKIP, "⏭\uFE0E"))
        }

        if (settings.liveUpdate) {
            if (Build.VERSION.SDK_INT >= 36) b.setShortCriticalText(if (paused) "❚❚ $remaining" else remaining)
            requestPromotion(b)
        }
        return b.build()
    }

    /**
     * Jauge de la pastille : un disque qui se vide dans le sens des aiguilles d'une montre,
     * entouré d'un anneau fin (repère du plein). Icône monochrome : seule l'opacité compte.
     * 60 crans, mis en cache.
     */
    private val gauges = HashMap<Int, Icon>()

    private fun gauge(fraction: Float): Icon {
        val step = (fraction.coerceIn(0f, 1f) * 60).roundToInt()
        return gauges.getOrPut(step) {
            val size = 96
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val ring = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 8f
            }
            canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6f, ring)
            val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
            val inset = 18f
            val sweep = 360f * step / 60f
            // Le reste du temps : part de midi, sens horaire, se rétrécit vers midi.
            canvas.drawArc(inset, inset, size - inset, size - inset, -90f + (360f - sweep), sweep, true, fill)
            Icon.createWithBitmap(bmp)
        }
    }

    private val dots = HashMap<Pair<Int, Boolean>, Icon>()

    private fun phaseDot(context: Context, color: Int, paused: Boolean): Icon =
        dots.getOrPut(color to paused) { drawDot(context, color, paused) }

    private fun drawDot(context: Context, color: Int, paused: Boolean): Icon {
        val size = 192
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = if (paused) Color.parseColor("#3A3D42") else color
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        context.getDrawable(if (paused) R.drawable.ic_pause else R.drawable.ic_timer)?.let { d ->
            d.setTint(if (paused) Color.WHITE else Color.parseColor("#0B0C0E"))
            val inset = size / 4
            d.setBounds(inset, inset, size - inset, size - inset)
            d.draw(canvas)
        }
        return Icon.createWithBitmap(bmp)
    }

    /**
     * Demande la promotion en Live Update. `setRequestPromotedOngoing` n'existe qu'à partir
     * d'Android 16 QPR2 (API 36.1) : appel par réflexion, plus l'extra équivalent pour 36.0.
     */
    private fun requestPromotion(b: Notification.Builder) {
        if (Build.VERSION.SDK_INT < 36) return
        runCatching {
            Notification.Builder::class.java
                .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                .invoke(b, true)
        }
        val key = runCatching {
            Notification::class.java.getField("EXTRA_REQUEST_PROMOTED_ONGOING").get(null) as String
        }.getOrDefault("android.requestPromotedOngoing")
        b.addExtras(Bundle().apply { putBoolean(key, true) })
    }

    private fun action(context: Context, intentAction: String, label: String): Notification.Action {
        val pi = PendingIntent.getBroadcast(
            context,
            intentAction.hashCode(),
            Intent(context, ActionReceiver::class.java).setAction(intentAction),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_timer), label, pi).build()
    }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
