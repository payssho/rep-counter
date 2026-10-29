package fr.marius.repcounter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Boutons de la notification live, alarme de fin de phase et relance du service. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE -> TimerEngine.togglePause(context)
            ACTION_SKIP -> TimerEngine.skip(context)
            ACTION_PREV -> TimerEngine.previous(context)
            ACTION_STOP -> TimerEngine.stop(context)
            ACTION_END_RUN -> WorkoutRunStore.end(context)
            ACTION_PHASE_END -> TimerEngine.onPhaseEnd(context)
            ACTION_ENSURE_SERVICE ->
                if (TimerEngine.current(context).isActive) TimerService.startDirect(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "fr.marius.repcounter.TOGGLE"
        const val ACTION_SKIP = "fr.marius.repcounter.SKIP"
        const val ACTION_PREV = "fr.marius.repcounter.PREV"
        const val ACTION_STOP = "fr.marius.repcounter.STOP"
        const val ACTION_END_RUN = "fr.marius.repcounter.END_RUN"
        const val ACTION_PHASE_END = "fr.marius.repcounter.PHASE_END"
        const val ACTION_ENSURE_SERVICE = "fr.marius.repcounter.ENSURE_SERVICE"
    }
}
