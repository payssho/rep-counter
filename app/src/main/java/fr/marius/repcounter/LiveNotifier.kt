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

/**
 * Notification "live" du minuteur : « Série 1/4 » + compte à rebours.
 *
 * - Android 16 : demandée en Live Update (chip dans la barre d'état, Now Bar sur One UI 8),
 *   avec une barre de progression segmentée (une couleur par phase).
 * - Samsung : surtout pas les extras privés "android.ongoingActivityNoti.*" ni la meta-data
 *   ongoing_activity. Ils envoient la notification dans la voie réservée aux partenaires
 *   Samsung (carte sans boutons ni chrono, jamais dans la Now Bar). En Live Update
 *   standard, l'option développeur « Live notifications for all apps » suffit.
 */
object LiveNotifier {
    const val CHANNEL_LIVE = "live_timer"
    const val ID_LIVE = 1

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
        // Ancien canal de la première version.
        nm.deleteNotificationChannel("live_chrono")
        nm.deleteNotificationChannel("rest_done")
    }

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
    }

    /**
     * Diagnostic Now Bar (Android 16) : autorisé par le système, notification éligible,
     * notification réellement promue. null = inconnu.
     */
    data class LiveDiag(val allowed: Boolean, val eligible: Boolean?, val promoted: Boolean?)

    fun diagnose(context: Context, s: TimerState): LiveDiag? {
        if (Build.VERSION.SDK_INT < 36) return null
        val eligible = runCatching {
            Notification::class.java.getMethod("hasPromotableCharacteristics").invoke(build(context, s)) as Boolean
        }.getOrNull()
        return LiveDiag(canPostPromoted(context), eligible, isPromoted(context))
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
            return
        }
        createChannels(context)
        nm.notify(ID_LIVE, build(context, s))
    }

    /**
     * Notification volontairement sobre : le temps restant en titre (le plus gros texte de
     * la notification et de la Now Bar), une seule ligne courte dessous, la phase dite par
     * la couleur (vert travail, bleu repos, orange préparation) et des boutons symboles.
     * Le temps est réécrit chaque seconde par TimerService.
     */
    fun build(context: Context, s: TimerState): Notification {
        val now = System.currentTimeMillis()
        val c = s.config
        val paused = s.status == Status.PAUSED
        val color = phaseColor(s.phase)
        val remaining = formatRemaining(s.remainingMs(now))

        val step = when (s.phase) {
            Phase.PREP -> "Préparation"
            Phase.TRANSITION -> "Exo suivant"
            else -> "Série ${s.set}/${c.sets}"
        }
        val text = if (paused) "En pause · $step" else step

        val b = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_timer)
            .setLargeIcon(phaseDot(context, color, paused))
            .setContentTitle(remaining)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(color)
            .setContentIntent(openAppIntent(context))

        if (Build.VERSION.SDK_INT >= 36) {
            // Texte court du chip et de la Now Bar : le temps restant seul.
            b.setShortCriticalText(remaining)
        }

        // Symboles seuls, en présentation texte (\uFE0E) pour éviter les émojis colorés.
        // Trois boutons au maximum : en pause, « passer » laisse la place à « arrêter ».
        b.addAction(action(context, ActionReceiver.ACTION_PREV, "⏮\uFE0E"))
        b.addAction(action(context, ActionReceiver.ACTION_TOGGLE, if (paused) "▶\uFE0E" else "⏸\uFE0E"))
        if (paused) b.addAction(action(context, ActionReceiver.ACTION_STOP, "■"))
        else b.addAction(action(context, ActionReceiver.ACTION_SKIP, "⏭\uFE0E"))

        requestPromotion(b)
        return b.build()
    }

    /** Pastille ronde de la couleur de la phase, avec l'icône du minuteur (ou pause) dedans. */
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
