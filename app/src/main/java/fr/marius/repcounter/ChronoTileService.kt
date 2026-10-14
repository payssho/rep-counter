package fr.marius.repcounter

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Tuile du panneau rapide : « Série 1/4 » et le temps restant qui descend.
 * Appui : démarre, met en pause ou reprend. Appui long : ouvre l'app.
 */
class ChronoTileService : TileService() {
    private val scope = MainScope()
    private var ticker: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                render()
                // Se cale sur le changement de seconde pour un décompte régulier.
                delay(1000 - System.currentTimeMillis() % 1000 + 20)
            }
        }
    }

    override fun onStopListening() {
        ticker?.cancel()
        ticker = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val s = TimerEngine.current(applicationContext)
        when (s.status) {
            Status.RUNNING, Status.PAUSED -> TimerEngine.togglePause(applicationContext)
            // Terminé : relance la même séance ; au repos : le minuteur rapide.
            Status.DONE -> TimerEngine.start(applicationContext, s.config)
            Status.IDLE -> TimerEngine.start(applicationContext, TimerEngine.quick.value)
        }
        render()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render() {
        val tile = qsTile ?: return
        val s = TimerEngine.current(applicationContext)
        val c = s.config

        val label: String
        val subtitle: String
        when (s.status) {
            Status.RUNNING, Status.PAUSED -> {
                label = when (s.phase) {
                    Phase.PREP -> "Préparation"
                    Phase.TRANSITION -> "Exo suivant"
                    else -> "Série ${s.set}/${c.sets}"
                }
                val time = formatRemaining(s.remainingMs())
                subtitle = when {
                    s.status == Status.PAUSED -> "⏸ $time"
                    s.phase == Phase.REST -> "Repos $time"
                    else -> time
                }
            }
            Status.DONE -> {
                label = "Terminé"
                subtitle = "Toucher pour relancer"
            }
            Status.IDLE -> {
                val q = TimerEngine.quick.value
                label = getString(R.string.tile_label)
                subtitle = "${q.sets} × ${formatSec(q.workSec.toLong())}"
            }
        }

        tile.icon = Icon.createWithResource(this, R.drawable.ic_timer)
        tile.state = if (s.status == Status.RUNNING) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = label
            tile.subtitle = subtitle
        } else {
            tile.label = "$label $subtitle"
        }
        tile.updateTile()
    }
}
