package fr.marius.repcounter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Boutons de la notification live et alarme de fin de phase. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE -> TimerEngine.togglePause(context)
            ACTION_SKIP -> TimerEngine.skip(context)
            ACTION_STOP -> TimerEngine.stop(context)
            ACTION_PHASE_END -> TimerEngine.onPhaseAlarm(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "fr.marius.repcounter.TOGGLE"
        const val ACTION_SKIP = "fr.marius.repcounter.SKIP"
        const val ACTION_STOP = "fr.marius.repcounter.STOP"
        const val ACTION_PHASE_END = "fr.marius.repcounter.PHASE_END"
    }
}
