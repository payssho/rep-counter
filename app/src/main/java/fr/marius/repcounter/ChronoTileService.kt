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
 * Tuile "Chrono" du panneau de réglages rapides.
 * Appui : démarre / met en pause le chrono. Appui long : ouvre l'app.
 * Tant que le panneau est ouvert, le temps est rafraîchi chaque seconde.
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
                delay(1000)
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
        WorkoutRepository.toggleChrono(applicationContext)
        render()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render() {
        val tile = qsTile ?: return
        val s = WorkoutRepository.current(applicationContext)
        val now = System.currentTimeMillis()
        val resting = s.isResting(now)

        tile.icon = Icon.createWithResource(this, R.drawable.ic_timer)
        tile.state = if (s.chronoRunning || resting) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val time = if (resting) formatDuration(s.restRemaining(now) + 999) else formatDuration(s.chronoElapsed(now))
        val label = when {
            resting -> "Repos"
            s.hasExercise && !s.finished -> "Série ${s.currentSet}/${s.totalSets}"
            else -> getString(R.string.tile_label)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = label
            tile.subtitle = time
        } else {
            tile.label = "$label $time"
        }
        tile.updateTile()
    }
}
