package fr.marius.repcounter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TimerEngine.ensureLoaded(this)
        PresetStore.ensureLoaded(this)
        AppSettings.ensureLoaded(this)
        WorkoutStore.ensureLoaded(this)
        WeightStore.ensureLoaded(this)
        HistoryStore.ensureLoaded(this)
        WorkoutRunStore.ensureLoaded(this)
        SoftBeep.ensureLoaded(this)
        LiveNotifier.createChannels(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Surface)) {
                App()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        TimerEngine.refresh(applicationContext)
        TimerEngine.sync(applicationContext)
    }
}

private enum class Tab(val label: String, val icon: Int) {
    TIMER("Minuteur", R.drawable.ic_tab_timer),
    WORKOUTS("Séances", R.drawable.ic_tab_workout),
    PRESETS("Presets", R.drawable.ic_tab_list),
    SETTINGS("Réglages", R.drawable.ic_tab_settings),
}

@Composable
private fun App() {
    val context = LocalContext.current
    val state by TimerEngine.state.collectAsState()
    val presets by PresetStore.presets.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Preset?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    val workouts by WorkoutStore.workouts.collectAsState()
    val run by WorkoutRunStore.run.collectAsState()
    var editingWorkout by remember { mutableStateOf<Workout?>(null) }
    var editingWorkoutIsNew by remember { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val recap by HistoryStore.pendingRecap.collectAsState()

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        TimerEngine.sync(context.applicationContext)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Démarrer un preset referme l'éditeur.
    val timerVisible = state.status != Status.IDLE
    LaunchedEffect(timerVisible) {
        if (timerVisible) {
            editing = null
            editingWorkout = null
        }
    }
    // Séance lancée, ou retour du minuteur pendant une séance : on revient sur son déroulé.
    val runActive = run != null
    LaunchedEffect(timerVisible, runActive) {
        if (!timerVisible && runActive) tab = Tab.WORKOUTS.ordinal
    }

    // Fond teinté selon la phase, en fondu (changement d'état, pas de mouvement).
    val tint by animateColorAsState(
        targetValue = when {
            !timerVisible -> Bg
            state.status == Status.DONE -> Color(0xFF14160F)
            state.phase == Phase.REST -> Color(0xFF0C1620)
            state.phase == Phase.PREP || state.phase == Phase.TRANSITION -> Color(0xFF1A140A)
            else -> Color(0xFF131806)
        },
        animationSpec = tween(400, easing = EaseOut),
        label = "bg",
    )

    // Dernier état « en séance » : l'écran du minuteur qui s'efface après Arrêter / Terminer
    // garde son contenu au lieu de flasher « Série 1 · Travail 0:30 ».
    val lastActive = remember { mutableStateOf(state) }
    if (state.status != Status.IDLE) lastActive.value = state

    Box(Modifier.fillMaxSize().background(tint).safeDrawingPadding()) {
        AnimatedContent(
            targetState = timerVisible,
            transitionSpec = {
                (fadeIn(tween(220, easing = EaseOut)) + scaleIn(tween(220, easing = EaseOut), initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(150)))
            },
            label = "screen",
        ) { running ->
            if (running) {
                TimerScreen(lastActive.value)
            } else {
                val content: @Composable () -> Unit = {
                    // Changement d'onglet : fondu court, le contenu ne glisse pas.
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn(tween(180, easing = EaseOut)).togetherWith(fadeOut(tween(100))) },
                        label = "tab",
                    ) { t ->
                        when (Tab.entries[t]) {
                            Tab.TIMER -> QuickScreen()
                            Tab.WORKOUTS -> WorkoutsScreen(
                                onEdit = { w ->
                                    editingWorkoutIsNew = workouts.none { it.id == w.id }
                                    editingWorkout = w
                                },
                                onHistory = { showHistory = true },
                            )
                            Tab.PRESETS -> PresetsScreen(onEdit = { p ->
                                editingIsNew = presets.none { it.id == p.id }
                                editing = p
                            })
                            Tab.SETTINGS -> SettingsScreen()
                        }
                    }
                }
                if (isLandscape()) {
                    // Paysage : la barre d'onglets passe sur le côté, sous le pouce gauche,
                    // et rend toute la hauteur au contenu.
                    Row(Modifier.fillMaxSize()) {
                        SideRail(tab) { tab = it }
                        Box(Modifier.weight(1f).fillMaxHeight()) { content() }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                        BottomBar(tab) { tab = it }
                    }
                }
            }
        }

        // Éditeur de preset : feuille qui monte du bas et redescend par le même chemin.
        // On garde le dernier preset affiché pendant l'animation de sortie.
        // Preset affiché et « nouveau ? » figés à l'ouverture : pendant l'animation de
        // fermeture après Enregistrer, « Supprimer ce preset » n'apparaît plus.
        val shown = remember { mutableStateOf<Preset?>(null) }
        editing?.let { shown.value = it }
        AnimatedVisibility(
            visible = editing != null && !timerVisible,
            enter = slideInVertically(tween(300, easing = EaseDrawer)) { it },
            exit = slideOutVertically(tween(220, easing = EaseDrawer)) { it },
        ) {
            shown.value?.let { preset ->
                BackHandler(enabled = editing != null) { editing = null }
                Box(Modifier.fillMaxSize().background(Bg)) {
                    PresetEditor(
                        initial = preset,
                        isNew = editingIsNew,
                        onClose = { editing = null },
                    )
                }
            }
        }

        // Historique des séances : feuille plein écran, même trajet que les éditeurs.
        AnimatedVisibility(
            visible = showHistory && !timerVisible,
            enter = slideInVertically(tween(300, easing = EaseDrawer)) { it },
            exit = slideOutVertically(tween(220, easing = EaseDrawer)) { it },
        ) {
            BackHandler(enabled = showHistory) { showHistory = false }
            HistoryScreen(onClose = { showHistory = false })
        }

        // Récap de fin de séance : monte dès que la séance est terminée.
        val shownRecap = remember { mutableStateOf<HistoryEntry?>(null) }
        recap?.let { shownRecap.value = it }
        AnimatedVisibility(
            visible = recap != null && !timerVisible,
            enter = slideInVertically(tween(300, easing = EaseDrawer)) { it },
            exit = slideOutVertically(tween(220, easing = EaseDrawer)) { it },
        ) {
            shownRecap.value?.let { entry ->
                BackHandler(enabled = recap != null) { HistoryStore.dismissRecap(context) }
                RecapView(entry, justFinished = true, onClose = { HistoryStore.dismissRecap(context) })
            }
        }

        // Éditeur de séance : même feuille, même trajet.
        val shownWorkout = remember { mutableStateOf<Workout?>(null) }
        editingWorkout?.let { shownWorkout.value = it }
        AnimatedVisibility(
            visible = editingWorkout != null && !timerVisible,
            enter = slideInVertically(tween(300, easing = EaseDrawer)) { it },
            exit = slideOutVertically(tween(220, easing = EaseDrawer)) { it },
        ) {
            shownWorkout.value?.let { w ->
                BackHandler(enabled = editingWorkout != null) { editingWorkout = null }
                WorkoutEditor(
                    initial = w,
                    isNew = editingWorkoutIsNew,
                    onClose = { editingWorkout = null },
                )
            }
        }
    }
}

/** Barre du bas : l'indicateur glisse d'un onglet à l'autre (ease-in-out, 250 ms). */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Surface)
            .padding(6.dp)
    ) {
        val itemWidth = maxWidth / Tab.entries.size
        val indicatorX by animateDpAsState(itemWidth * selected, tween(250, easing = EaseInOut), label = "indicator")
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(itemWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(26.dp))
                .background(SurfaceHigh)
        )
        Row(Modifier.fillMaxSize()) {
            Tab.entries.forEachIndexed { i, t ->
                val active = i == selected
                val color by animateColorAsState(
                    if (active) TextPrimary else TextSecondary,
                    tween(200, easing = EaseOut),
                    label = "tabColor",
                )
                // Quatre onglets : icône au-dessus du libellé, pour que tout tienne sur une ligne.
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(painterResource(t.icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                    Text(
                        t.label,
                        color = color,
                        fontSize = 12.sp,
                        maxLines = 1,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** Paysage : barre verticale à gauche ; l'indicateur glisse de haut en bas (ease-in-out, 250 ms). */
@Composable
private fun SideRail(selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier
            .fillMaxHeight()
            .padding(start = 8.dp, top = 12.dp, bottom = 12.dp)
            .width(76.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Surface)
            .padding(6.dp)
    ) {
        val itemHeight = maxHeight / Tab.entries.size
        val indicatorY by animateDpAsState(itemHeight * selected, tween(250, easing = EaseInOut), label = "railIndicator")
        Box(
            Modifier
                .offset(y = indicatorY)
                .height(itemHeight)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(SurfaceHigh)
        )
        Column(Modifier.fillMaxSize()) {
            Tab.entries.forEachIndexed { i, t ->
                val active = i == selected
                val color by animateColorAsState(
                    if (active) TextPrimary else TextSecondary,
                    tween(200, easing = EaseOut),
                    label = "railColor",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pressable { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(painterResource(t.icon), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    Text(
                        t.label,
                        color = color,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
