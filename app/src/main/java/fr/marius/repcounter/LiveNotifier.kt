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
 * Notification "live" du chrono.
 *
 * - Android 16+ : demande la promotion en Live Update (chip dans la barre d'état,
 *   affichage en haut de l'écran verrouillé). One UI 8 s'appuie sur ce mécanisme
 *   pour la Now Bar.
 * - Samsung One UI 7+ : ajoute les extras "ongoingActivityNoti" lus par les
 *   Live notifications / Now Bar. Ces clés ne sont pas documentées publiquement ;
 *   elles sont ignorées sans erreur si le système ne les connaît pas.
 */
object LiveNotifier {
    const val CHANNEL_LIVE = "live_chrono"
    const val CHANNEL_REST_DONE = "rest_done"
    private const val ID_LIVE = 1
    private const val ID_REST_DONE = 2

    // Valeur de Notification.EXTRA_REQUEST_PROMOTED_ONGOING (Android 16).
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    private val accent = Color.parseColor("#C6F432")

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        // Importance par défaut (les Live Updates refusent IMPORTANCE_MIN), mais silencieuse.
        val live = NotificationChannel(CHANNEL_LIVE, "Chrono en cours", NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val restDone = NotificationChannel(CHANNEL_REST_DONE, "Fin du repos", NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannels(listOf(live, restDone))
    }

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
    }

    fun update(context: Context, s: WorkoutState) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!s.isActive) {
            nm.cancel(ID_LIVE)
            return
        }
        createChannels(context)
        nm.notify(ID_LIVE, build(context, s))
    }

    fun notifyRestDone(context: Context, s: WorkoutState) {
        createChannels(context)
        val text = if (s.hasExercise && !s.finished) "Série ${s.currentSet}/${s.totalSets} · ${s.exercise}" else "C'est reparti !"
        val n = Notification.Builder(context, CHANNEL_REST_DONE)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Repos terminé 💪")
            .setContentText(text)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(15_000)
            .setContentIntent(openAppIntent(context))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID_REST_DONE, n)
    }

    private fun build(context: Context, s: WorkoutState): Notification {
        val now = System.currentTimeMillis()
        val resting = s.isResting(now)
        val exercise = s.exercise ?: "Séance"

        val title: String
        val text: String
        val chip: String
        when {
            resting -> {
                title = "Repos · $exercise"
                text = "Prochaine série : ${s.currentSet}/${s.totalSets}"
                chip = "Repos"
            }
            s.finished -> {
                title = "$exercise terminé ✔"
                text = "${s.totalSets} séries faites"
                chip = "Fini"
            }
            s.hasExercise -> {
                title = exercise
                text = "Série ${s.currentSet}/${s.totalSets} · ${s.reps}/${s.targetReps} reps"
                chip = "${s.reps} reps"
            }
            else -> {
                title = "Chrono"
                text = if (s.chronoRunning) "Séance en cours" else "En pause · ${formatDuration(s.chronoElapsed(now))}"
                chip = formatDuration(s.chronoElapsed(now))
            }
        }

        val b = Notification.Builder(context, CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setColor(accent)
            .setContentIntent(openAppIntent(context))

        // Le temps affiché (chip, écran verrouillé, Now Bar) est un chronomètre
        // dessiné par le système : pas besoin de rafraîchir la notification chaque seconde.
        when {
            resting -> b.setShowWhen(true).setUsesChronometer(true)
                .setChronometerCountDown(true).setWhen(s.restEndsAt)
            s.chronoRunning -> b.setShowWhen(true).setUsesChronometer(true)
                .setWhen(now - s.chronoElapsed(now))
            else -> b.setShowWhen(false)
        }

        if (Build.VERSION.SDK_INT >= 36) {
            // Sans texte court, le chip de la barre d'état affiche le chronomètre.
            if (!resting && !s.chronoRunning) b.setShortCriticalText(chip)
        }

        // Actions (visibles dans la notification et la Now Bar).
        if (resting) {
            b.addAction(action(context, ActionReceiver.ACTION_ADD_REST, "+30 s"))
            b.addAction(action(context, ActionReceiver.ACTION_SKIP_REST, "Passer"))
        } else if (s.hasExercise && !s.finished) {
            b.addAction(action(context, ActionReceiver.ACTION_ADD_REP, "+1 rep"))
            b.addAction(action(context, ActionReceiver.ACTION_FINISH_SET, "Série finie"))
        }
        b.addAction(action(context, ActionReceiver.ACTION_TOGGLE, if (s.chronoRunning) "Pause" else "Reprendre"))

        b.addExtras(Bundle().apply {
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
            putAll(samsungExtras(context, title, text, chip))
        })
        return b.build()
    }

    /** Extras des "Live notifications" Samsung (One UI 7+), meilleure compatibilité possible. */
    private fun samsungExtras(context: Context, title: String, text: String, chip: String) = Bundle().apply {
        putInt("android.ongoingActivityNoti.style", 1)
        putString("android.ongoingActivityNoti.primaryInfo", title)
        putString("android.ongoingActivityNoti.secondaryInfo", text)
        putString("android.ongoingActivityNoti.nowbarPrimaryInfo", title)
        putString("android.ongoingActivityNoti.nowbarSecondaryInfo", text)
        putString("android.ongoingActivityNoti.chipExpandedText", chip)
        putParcelable("android.ongoingActivityNoti.chipIcon", Icon.createWithResource(context, R.drawable.ic_timer))
        putInt("android.ongoingActivityNoti.chipBgColor", accent)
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
