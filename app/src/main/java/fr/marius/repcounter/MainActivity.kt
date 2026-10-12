package fr.marius.repcounter

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Accent = Color(0xFFC6F432)
private val Bg = Color(0xFF101214)
private val CardBg = Color(0xFF1C1F23)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PresetStore.load(this)
        WorkoutRepository.ensureLoaded(this)
        LiveNotifier.createChannels(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    onPrimary = Bg,
                    background = Bg,
                    surface = CardBg,
                )
            ) {
                App()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Remet à jour la notification (ex. repos expiré pendant que l'app était fermée).
        WorkoutRepository.sync(applicationContext)
    }
}

@Composable
private fun App() {
    val context = LocalContext.current
    val state by WorkoutRepository.state.collectAsState()

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        WorkoutRepository.sync(context.applicationContext)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Horloge d'affichage pour le chrono et le repos.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(200)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .safeDrawingPadding()
    ) {
        if (state.hasExercise) {
            WorkoutScreen(state, now)
        } else {
            HomeScreen(state, now)
        }
    }
}

// ---------------------------------------------------------------- Accueil

@Composable
private fun HomeScreen(state: WorkoutState, now: Long) {
    val context = LocalContext.current
    val presets by PresetStore.presets.collectAsState()
    var editing by remember { mutableStateOf<Preset?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Rep Counter", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            item { ChronoCard(state, now) }
            item { SetupCard() }
            item {
                Text(
                    "Exercices",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(presets, key = { it.id }) { preset ->
                PresetRow(
                    preset = preset,
                    onStart = { WorkoutRepository.startExercise(context, preset) },
                    onEdit = { editing = preset },
                )
            }
        }
        FloatingActionButton(
            onClick = { editing = Preset(name = "", sets = 3, reps = 10, restSeconds = 90) },
            containerColor = Accent,
            contentColor = Bg,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Nouvel exercice")
        }
    }

    editing?.let { preset ->
        PresetDialog(
            preset = preset,
            isNew = presets.none { it.id == preset.id },
            onDismiss = { editing = null },
            onSave = {
                PresetStore.upsert(context, it)
                editing = null
            },
            onDelete = {
                PresetStore.delete(context, preset.id)
                editing = null
            },
        )
    }
}

@Composable
private fun ChronoCard(state: WorkoutState, now: Long) {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Text("Chrono de séance", color = Color.Gray, fontSize = 14.sp)
            Text(
                formatDuration(state.chronoElapsed(now)),
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = if (state.chronoRunning) Accent else Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { WorkoutRepository.toggleChrono(context) }) {
                    Text(if (state.chronoRunning) "Pause" else "Démarrer")
                }
                OutlinedButton(onClick = { WorkoutRepository.resetChrono(context) }) {
                    Text("Remettre à zéro")
                }
            }
            if (state.isActive) {
                TextButton(onClick = { WorkoutRepository.endSession(context) }) {
                    Text("Terminer la séance", color = Color(0xFFFF8A80))
                }
            }
        }
    }
}

/** Raccourcis pour la tuile du panneau rapide et l'affichage live (Now Bar). */
@Composable
private fun SetupCard() {
    val context = LocalContext.current
    var tileMessage by remember { mutableStateOf<String?>(null) }
    var promotedAllowed by remember { mutableStateOf(LiveNotifier.canPostPromoted(context)) }

    val lifecycleView = LocalView.current
    DisposableEffect(lifecycleView) {
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) promotedAllowed = LiveNotifier.canPostPromoted(context)
        }
        lifecycleView.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { lifecycleView.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }

    val showTile = Build.VERSION.SDK_INT >= 33
    val showPromoted = Build.VERSION.SDK_INT >= 36 && !promotedAllowed
    if (!showTile && !showPromoted) return

    Card(colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showTile) {
                FilledTonalButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            val sbm = context.getSystemService(StatusBarManager::class.java)
                            sbm.requestAddTileService(
                                ComponentName(context, ChronoTileService::class.java),
                                context.getString(R.string.tile_label),
                                Icon.createWithResource(context, R.drawable.ic_timer),
                                context.mainExecutor,
                            ) { result ->
                                tileMessage = when (result) {
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Tuile Chrono ajoutée ✔"
                                    else -> "Tu peux aussi l'ajouter via le crayon ✏️ du panneau rapide."
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Ajouter la tuile Chrono au panneau rapide") }
                tileMessage?.let { Text(it, color = Color.Gray, fontSize = 13.sp) }
            }
            if (showPromoted) {
                FilledTonalButton(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Autoriser l'affichage live (écran verrouillé)") }
            }
        }
    }
}

@Composable
private fun PresetRow(preset: Preset, onStart: () -> Unit, onEdit: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onStart),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(preset.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(
                    "${preset.sets} × ${preset.reps} · repos ${formatDuration(preset.restSeconds * 1000L)}",
                    color = Color.Gray,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Modifier", tint = Color.Gray)
            }
        }
    }
}

@Composable
private fun PresetDialog(
    preset: Preset,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (Preset) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(preset.name) }
    var sets by remember { mutableStateOf(preset.sets.toString()) }
    var reps by remember { mutableStateOf(preset.reps.toString()) }
    var rest by remember { mutableStateOf(preset.restSeconds.toString()) }
    val valid = name.isNotBlank() && (sets.toIntOrNull() ?: 0) > 0 && (reps.toIntOrNull() ?: 0) > 0 &&
        (rest.toIntOrNull() ?: -1) >= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Nouvel exercice" else "Modifier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true)
                NumberField("Séries", sets) { sets = it }
                NumberField("Reps par série", reps) { reps = it }
                NumberField("Repos (secondes)", rest) { rest = it }
                if (!isNew) {
                    TextButton(onClick = onDelete) { Text("Supprimer", color = Color(0xFFFF8A80)) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        preset.copy(
                            name = name.trim(),
                            sets = sets.toInt(),
                            reps = reps.toInt(),
                            restSeconds = rest.toInt(),
                        )
                    )
                },
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(4)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

// ---------------------------------------------------------------- Séance

@Composable
private fun WorkoutScreen(state: WorkoutState, now: Long) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Garde l'écran allumé pendant l'exercice.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { WorkoutRepository.endExercise(context) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { WorkoutRepository.endExercise(context) }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Changer d'exercice", tint = Color.White)
            }
            Text(
                state.exercise.orEmpty(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { WorkoutRepository.toggleChrono(context) }) {
                Text(
                    (if (state.chronoRunning) "⏸ " else "▶ ") + formatDuration(state.chronoElapsed(now)),
                    fontSize = 18.sp,
                    color = if (state.chronoRunning) Accent else Color.Gray,
                )
            }
        }

        Text(
            if (state.finished) "Toutes les séries sont faites"
            else "Série ${state.currentSet} / ${state.totalSets}",
            fontSize = 20.sp,
            color = Color.Gray,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            textAlign = TextAlign.Center,
        )

        when {
            state.isResting(now) -> RestPanel(state, now, Modifier.weight(1f))
            state.finished -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("✔", fontSize = 96.sp, color = Accent)
                    Text("${state.exercise} terminé", fontSize = 22.sp, color = Color.White)
                }
            }
            else -> {
                // Grande zone : un tap = +1 rep.
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                        .background(CardBg, RoundedCornerShape(32.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            WorkoutRepository.addRep(context)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${state.reps}",
                            fontSize = 160.sp,
                            fontWeight = FontWeight.Black,
                            color = if (state.reps >= state.targetReps) Accent else Color.White,
                        )
                        Text("objectif ${state.targetReps} reps · touche pour +1", color = Color.Gray)
                    }
                }
            }
        }

        if (state.finished) {
            Button(
                onClick = { WorkoutRepository.endExercise(context) },
                modifier = Modifier.fillMaxWidth().height(64.dp),
            ) { Text("Exercice suivant", fontSize = 20.sp) }
        } else if (!state.isResting(now)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { WorkoutRepository.addRep(context, -1) },
                    modifier = Modifier.height(64.dp),
                ) { Text("−1", fontSize = 22.sp) }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        WorkoutRepository.finishSet(context)
                    },
                    modifier = Modifier.weight(1f).height(64.dp),
                ) { Text("Série terminée", fontSize = 20.sp) }
            }
        }
    }
}

@Composable
private fun RestPanel(state: WorkoutState, now: Long, modifier: Modifier) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Repos", fontSize = 24.sp, color = Color.Gray)
        Text(
            formatDuration(state.restRemaining(now) + 999),
            fontSize = 96.sp,
            fontWeight = FontWeight.Black,
            color = Accent,
        )
        Spacer(Modifier.size(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { WorkoutRepository.addRest(context, 30) }, modifier = Modifier.height(56.dp)) {
                Text("+30 s", fontSize = 18.sp)
            }
            Button(
                onClick = { WorkoutRepository.skipRest(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Bg),
                modifier = Modifier.height(56.dp),
            ) { Text("Passer", fontSize = 18.sp) }
        }
    }
}
