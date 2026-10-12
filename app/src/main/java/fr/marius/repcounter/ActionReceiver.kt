package fr.marius.repcounter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Boutons de la notification live et alarme de fin de repos. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE -> WorkoutRepository.toggleChrono(context)
            ACTION_ADD_REP -> WorkoutRepository.addRep(context)
            ACTION_FINISH_SET -> WorkoutRepository.finishSet(context)
            ACTION_SKIP_REST -> WorkoutRepository.skipRest(context)
            ACTION_ADD_REST -> WorkoutRepository.addRest(context, 30)
            ACTION_REST_DONE -> {
                val s = WorkoutRepository.current(context)
                // Ignore une alarme périmée (repos rallongé ou passé entre-temps).
                if (s.restEndsAt != 0L && s.restEndsAt <= System.currentTimeMillis() + 500) {
                    WorkoutRepository.skipRest(context)
                    LiveNotifier.notifyRestDone(context, WorkoutRepository.current(context))
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "fr.marius.repcounter.TOGGLE"
        const val ACTION_ADD_REP = "fr.marius.repcounter.ADD_REP"
        const val ACTION_FINISH_SET = "fr.marius.repcounter.FINISH_SET"
        const val ACTION_SKIP_REST = "fr.marius.repcounter.SKIP_REST"
        const val ACTION_ADD_REST = "fr.marius.repcounter.ADD_REST"
        const val ACTION_REST_DONE = "fr.marius.repcounter.REST_DONE"
    }
}
