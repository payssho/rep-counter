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
 * - Samsung One UI 7 : extras "ongoingActivityNoti" des Live notifications (non documentés,
 *   ignorés sans erreur ailleurs).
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

    fun build(context: Context, s: TimerState): Notification {
        val now = System.currentTimeMillis()
        val c = s.config
        val paused = s.status == Status.PAUSED
        val color = phaseColor(s.phase)
        val phaseLabel = phaseLabel(s.phase)

        // Infos en direct : le temps restant est réécrit à chaque seconde par TimerService.
        val remaining = formatRemaining(s.remainingMs(now))
        val step = when (s.phase) {
            Phase.PREP -> "Préparation"
            Phase.TRANSITION -> "Exo suivant"
            else -> "Série ${s.set}/${c.sets}"
        }
        val title = when {
            paused -> "$step · en pause"
            s.phase == Phase.WORK || s.phase == Phase.REST -> "$step · $phaseLabel"
            else -> step
        }
        val text = buildString {
            append(if (paused) "⏸ $remaining" else "$remaining restantes")
            if (c.name.isNotBlank()) append(" · ${c.name}")
        }

        val b = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(color)
            .setContentIntent(openAppIntent(context))

        if (paused) {
            b.setShowWhen(false)
        } else {
            // Compte à rebours dessiné par le système jusqu'à la fin de la phase :
            // il descend tout seul, même écran verrouillé.
            b.setShowWhen(true)
                .setWhen(s.phaseEndsAt)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        }

        if (Build.VERSION.SDK_INT >= 36) {
            // Sans texte court, le chip de la barre d'état affiche le compte à rebours.
            if (paused) b.setShortCriticalText("Pause")
            b.setStyle(progressStyle(s, now))
        }

        // Trois boutons au maximum dans une notification : en pause, « Passer » devient « Arrêter ».
        b.addAction(action(context, ActionReceiver.ACTION_PREV, "⏮ Retour"))
        b.addAction(action(context, ActionReceiver.ACTION_TOGGLE, if (paused) "▶ Reprendre" else "⏸ Pause"))
        if (paused) b.addAction(action(context, ActionReceiver.ACTION_STOP, "■ Arrêter"))
        else b.addAction(action(context, ActionReceiver.ACTION_SKIP, "Passer ⏭"))

        b.addExtras(Bundle().apply {
            putAll(samsungExtras(context, step, if (paused) "En pause · $remaining" else phaseLabel, color))
        })
        requestPromotion(b)
        return b.build()
    }

    /** Barre de progression : un segment par phase, vert pour le travail, bleu pour le repos. */
    private fun progressStyle(s: TimerState, now: Long): Notification.ProgressStyle {
        val c = s.config
        val style = Notification.ProgressStyle()
        if (c.prepSec > 0) style.addProgressSegment(Notification.ProgressStyle.Segment(c.prepSec).setColor(PREP_COLOR))
        for (i in 1..c.sets) {
            style.addProgressSegment(Notification.ProgressStyle.Segment(c.workSec).setColor(WORK_COLOR))
            if (i < c.sets && c.restSec > 0) {
                style.addProgressSegment(Notification.ProgressStyle.Segment(c.restSec).setColor(REST_COLOR))
            }
        }
        if (c.transitionSec > 0) {
            style.addProgressSegment(Notification.ProgressStyle.Segment(c.transitionSec).setColor(PREP_COLOR))
        }
        return style.setProgress(s.elapsedSec(now))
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

    /** Extras des "Live notifications" Samsung (One UI 7+), au mieux. */
    private fun samsungExtras(context: Context, title: String, text: String, color: Int) = Bundle().apply {
        putInt("android.ongoingActivityNoti.style", 1)
        putString("android.ongoingActivityNoti.primaryInfo", title)
        putString("android.ongoingActivityNoti.secondaryInfo", text)
        putString("android.ongoingActivityNoti.nowbarPrimaryInfo", title)
        putString("android.ongoingActivityNoti.nowbarSecondaryInfo", text)
        putString("android.ongoingActivityNoti.chipExpandedText", title)
        putParcelable("android.ongoingActivityNoti.chipIcon", Icon.createWithResource(context, R.drawable.ic_timer))
        putInt("android.ongoingActivityNoti.chipBgColor", color)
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
