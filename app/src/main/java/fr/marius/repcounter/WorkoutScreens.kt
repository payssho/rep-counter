package fr.marius.repcounter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Onglet Séances

/** Liste des séances, ou la séance en cours quand il y en a une. */
@Composable
fun WorkoutsScreen(onEdit: (Workout) -> Unit) {
    val run by WorkoutRunStore.run.collectAsState()
    AnimatedContent(
        targetState = run != null,
        transitionSpec = { fadeIn(tween(180, easing = EaseOut)).togetherWith(fadeOut(tween(100))) },
        label = "workouts",
    ) { active ->
        if (active) RunScreen() else WorkoutList(onEdit)
    }
}

@Composable
private fun WorkoutList(onEdit: (Workout) -> Unit) {
    val context = LocalContext.current
    val workouts by WorkoutStore.workouts.collectAsState()
    // Recalcule les résumés si un preset associé change.
    @Suppress("UNUSED_VARIABLE") val presets by PresetStore.presets.collectAsState()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 280.dp),
        contentPadding = PaddingValues(24.dp, 16.dp, 24.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenTitle("Séances") }
                CircleIconButton(
                    icon = R.drawable.ic_add,
                    container = Surface,
                    content = TextPrimary,
                    description = "Nouvelle séance",
                ) { onEdit(Workout()) }
            }
        }
        if (workouts.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Aucune séance. Touche + pour en créer une.",
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 32.dp),
                )
            }
        }
        items(workouts, key = { it.id }) { w ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable { onEdit(w) }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface)
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        w.name.ifBlank { "Sans nom" },
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        workoutSummary(w),
                        color = TextSecondary,
                        fontSize = 14.sp,
                        style = Tabular,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (w.items.isNotEmpty()) {
                    CircleIconButton(
                        icon = R.drawable.ic_play,
                        container = Work,
                        content = Bg,
                        size = 52,
                        description = "Lancer la séance",
                    ) { WorkoutRunStore.start(context, w) }
                }
            }
        }
    }
}

/** « 5 exos · 38 min · Pecs, Bras » */
private fun workoutSummary(w: Workout): String {
    val n = w.items.size
    if (n == 0) return "Aucun exo"
    val minutes = (w.items.sumOf { WorkoutStore.configFor(it).totalSec } + 30) / 60
    val muscles = w.items.mapNotNull { WorkoutStore.exercise(it.exerciseId)?.muscle }.distinct().joinToString(", ") { it.label }
    return listOf("$n exo${if (n > 1) "s" else ""}", "$minutes min", muscles).filter { it.isNotBlank() }.joinToString(" · ")
}

/** Nom du chrono d'un exo : le preset choisi, ou « Par défaut ». */
private fun chronoLabel(item: WorkoutItem, presets: List<Preset>): String {
    val preset = item.presetId?.let { id -> presets.firstOrNull { it.id == id } }
    val name = preset?.config?.name?.ifBlank { "Sans nom" } ?: "Par défaut"
    return "$name · ${WorkoutStore.configFor(item).summary()}"
}

// ---------------------------------------------------------------- Éditeur de séance

/** Création / modification d'une séance (feuille plein écran, comme l'éditeur de preset). */
@Composable
fun WorkoutEditor(initial: Workout, isNew: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val presets by PresetStore.presets.collectAsState()
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    val items = remember(initial.id) { mutableStateListOf<WorkoutItem>().apply { addAll(initial.items) } }
    var open by remember(initial.id) { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf(false) }

    val draft = Workout(id = initial.id, name = name, items = items.toList())

    val head: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(R.drawable.ic_close, Surface, TextPrimary, description = "Fermer", onClick = onClose)
            Spacer(Modifier.weight(1f))
            Text(
                "Enregistrer",
                color = Bg,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .pressable {
                        WorkoutStore.upsert(context, draft.copy(name = name.trim().ifBlank { "Ma séance" }))
                        onClose()
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Work)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
    val nameBlock: @Composable () -> Unit = {
        Spacer(Modifier.height(20.dp))
        BasicTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold),
            cursorBrush = SolidColor(Work),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box {
                    if (name.isEmpty()) Text("Nom de la séance", color = TextSecondary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(workoutSummary(draft), color = TextSecondary, fontSize = 16.sp, style = Tabular, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val hint: @Composable () -> Unit = {
        Text(
            "Pendant la séance, tu choisis l'exo suivant dans l'ordre que tu veux, et tu peux le remplacer si la machine est prise. Touche un exo pour changer son chrono.",
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp),
        )
    }
    val list: @Composable () -> Unit = {
        items.forEachIndexed { i, item ->
            EditorItemRow(
                index = i,
                item = item,
                presets = presets,
                open = open == i,
                onToggle = { open = if (open == i) null else i },
                onPreset = { items[i] = item.copy(presetId = it) },
                onRemove = {
                    open = null
                    items.removeAt(i)
                },
            )
            Spacer(Modifier.height(8.dp))
        }
        AddChip("Ajouter des exos") { picking = true }
    }
    val deleteBlock: @Composable () -> Unit = {
        if (!isNew) {
            Spacer(Modifier.height(32.dp))
            Text(
                "Supprimer cette séance",
                color = Danger,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable {
                        WorkoutStore.delete(context, initial.id)
                        onClose()
                    }
                    .padding(12.dp),
            )
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        if (isLandscape()) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
                Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    head()
                    nameBlock()
                    hint()
                    deleteBlock()
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    list()
                    Spacer(Modifier.height(12.dp))
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                head()
                nameBlock()
                Spacer(Modifier.height(20.dp))
                list()
                hint()
                deleteBlock()
                Spacer(Modifier.height(24.dp))
            }
        }

        // Bibliothèque d'exos : deuxième feuille, par-dessus l'éditeur.
        AnimatedVisibility(
            visible = picking,
            enter = slideInVertically(tween(300, easing = EaseDrawer)) { it },
            exit = slideOutVertically(tween(220, easing = EaseDrawer)) { it },
        ) {
            BackHandler(enabled = picking) { picking = false }
            ExercisePicker(
                onClose = { picking = false },
                onAdd = { ids ->
                    items.addAll(ids.map { WorkoutItem(it) })
                    picking = false
                },
            )
        }
    }
}

/** Un exo dans l'éditeur ; touché, il déplie le choix du chrono. */
@Composable
private fun EditorItemRow(
    index: Int,
    item: WorkoutItem,
    presets: List<Preset>,
    open: Boolean,
    onToggle: () -> Unit,
    onPreset: (String?) -> Unit,
    onRemove: () -> Unit,
) {
    val exercise = WorkoutStore.exercise(item.exerciseId)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressable(onToggle)
                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${index + 1}",
                color = TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                style = Tabular,
                modifier = Modifier.width(24.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    exercise?.name ?: "Exo supprimé",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    chronoLabel(item, presets),
                    color = if (item.presetId != null) Work else TextSecondary,
                    fontSize = 13.sp,
                    style = Tabular,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SmallClose("Retirer", onRemove)
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(200, easing = EaseOut)) + expandVertically(tween(200, easing = EaseOut)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180, easing = EaseOut)),
        ) {
            Column(Modifier.padding(bottom = 12.dp)) {
                Text(
                    "CHRONO",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChoiceChip("Par défaut", item.presetId == null) { onPreset(null) }
                    presets.forEach { p ->
                        ChoiceChip(p.config.name.ifBlank { "Sans nom" }, item.presetId == p.id) { onPreset(p.id) }
                    }
                }
                if (presets.isEmpty()) {
                    Text(
                        "Crée des presets dans l'onglet Presets pour les associer ici.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Bibliothèque d'exos

/** Bibliothèque : filtre par muscle, sélection multiple, création d'un exo perso. */
@Composable
private fun ExercisePicker(onClose: () -> Unit, onAdd: (List<String>) -> Unit) {
    val context = LocalContext.current
    val custom by WorkoutStore.customExercises.collectAsState()
    var filter by remember { mutableStateOf<Muscle?>(null) }
    val selected = remember { mutableStateListOf<String>() }
    val all = remember(custom) { WorkoutStore.allExercises() }
    val shown = all.filter { filter == null || it.muscle == filter }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(top = 16.dp),
    ) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(R.drawable.ic_close, Surface, TextPrimary, description = "Fermer", onClick = onClose)
            Spacer(Modifier.weight(1f))
            // Le bouton sort de lui-même (origine à droite) dès le premier exo coché.
            AnimatedVisibility(
                visible = selected.isNotEmpty(),
                enter = fadeIn(tween(150, easing = EaseOut)) +
                    scaleIn(tween(150, easing = EaseOut), initialScale = 0.95f, transformOrigin = TransformOrigin(1f, 0.5f)),
                exit = fadeOut(tween(120)),
            ) {
                Text(
                    "Ajouter (${selected.size})",
                    color = Bg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = Tabular,
                    modifier = Modifier
                        .pressable { onAdd(selected.toList()) }
                        .clip(RoundedCornerShape(50))
                        .background(Work)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Ajouter des exos",
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoiceChip("Tous", filter == null) { filter = null }
            Muscle.entries.forEach { m -> ChoiceChip(m.label, filter == m) { filter = m } }
        }
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 280.dp),
            contentPadding = PaddingValues(24.dp, 4.dp, 24.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(shown, key = { it.id }) { e ->
                PickRow(e, showMuscle = filter == null, checked = e.id in selected) {
                    if (e.id in selected) selected.remove(e.id) else selected.add(e.id)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                CreateExercise(defaultMuscle = filter ?: Muscle.PECS) { n, m ->
                    val e = WorkoutStore.addCustomExercise(context, n, m)
                    selected.add(e.id)
                    filter = m
                }
            }
        }
    }
}

@Composable
private fun PickRow(e: Exercise, showMuscle: Boolean, checked: Boolean, onToggle: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val circle by animateColorAsState(if (checked) Work else SurfaceHigh, tween(150, easing = EaseOut), label = "pick")
    val bg by animateColorAsState(if (checked) SurfaceHigh else Surface, tween(150, easing = EaseOut), label = "pickBg")
    Row(
        Modifier
            .fillMaxWidth()
            .pressable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(e.name, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (showMuscle) e.muscle.label + " · " else "") + e.defaultConfig.summary() + (if (e.custom) " · perso" else ""),
                color = TextSecondary,
                fontSize = 13.sp,
                style = Tabular,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(28.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = checked,
                transitionSpec = {
                    (fadeIn(tween(150, easing = EaseOut)) + scaleIn(tween(150, easing = EaseOut), initialScale = 0.6f))
                        .togetherWith(fadeOut(tween(80)))
                },
                label = "pickIcon",
            ) { c ->
                Icon(
                    painterResource(if (c) R.drawable.ic_check else R.drawable.ic_add),
                    contentDescription = if (c) "Sélectionné" else "Sélectionner",
                    tint = if (c) Bg else TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** « Créer un exo perso » : un champ, et le choix du muscle qui apparaît quand on écrit. */
@Composable
private fun CreateExercise(defaultMuscle: Muscle, onCreate: (String, Muscle) -> Unit) {
    var text by remember { mutableStateOf("") }
    var muscle by remember(defaultMuscle) { mutableStateOf(defaultMuscle) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Surface)
            .padding(16.dp),
    ) {
        Text("EXO PERSO", color = TextSecondary, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(40) },
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(Work),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("Une machine qui manque ? Écris son nom", color = TextSecondary, fontSize = 17.sp)
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        AnimatedVisibility(
            visible = text.isNotBlank(),
            enter = fadeIn(tween(200, easing = EaseOut)) + expandVertically(tween(200, easing = EaseOut)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180, easing = EaseOut)),
        ) {
            Column {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Muscle.entries.forEach { m -> ChoiceChip(m.label, muscle == m) { muscle = m } }
                }
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Créer et sélectionner",
                    container = Work,
                    content = Bg,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    onCreate(text, muscle)
                    text = ""
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Séance en cours

/**
 * Séance lancée : on choisit librement le prochain exo, ou un remplaçant si la machine est
 * prise. Les exos faits restent visibles, grisés.
 */
@Composable
private fun RunScreen() {
    val context = LocalContext.current
    val run = WorkoutRunStore.run.collectAsState().value ?: return
    @Suppress("UNUSED_VARIABLE") val presets by PresetStore.presets.collectAsState()
    var openAlt by remember { mutableStateOf<Int?>(null) }
    var confirmEnd by remember { mutableStateOf(false) }
    LaunchedEffect(confirmEnd) {
        if (confirmEnd) {
            delay(2500)
            confirmEnd = false
        }
    }
    val allDone = run.remaining.isEmpty() && run.current == null

    val header: @Composable () -> Unit = {
        Text("SÉANCE EN COURS", color = TextSecondary, fontSize = 12.sp, letterSpacing = 1.5.sp)
        Text(
            run.name,
            color = TextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (allDone) "Tous les exos sont faits" else "${run.done.size} / ${run.total} exos faits",
            color = TextSecondary,
            fontSize = 16.sp,
            style = Tabular,
        )
        Spacer(Modifier.height(10.dp))
        // Une pastille par exo, comme les séries du minuteur.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(run.total) { i ->
                val c by animateColorAsState(
                    if (i < run.done.size) Work else Surface,
                    tween(300, easing = EaseOut),
                    label = "runPill",
                )
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(c))
            }
        }
    }
    val endButton: @Composable () -> Unit = {
        // Terminer en plein milieu : deux touches, pour ne pas perdre sa séance par erreur.
        val container by animateColorAsState(
            when {
                allDone -> Work
                confirmEnd -> Danger
                else -> Surface
            },
            tween(150, easing = EaseOut),
            label = "end",
        )
        PillButton(
            text = when {
                allDone -> "Terminer la séance"
                confirmEnd -> "Toucher encore pour terminer"
                else -> "Terminer la séance"
            },
            container = container,
            content = if (allDone) Bg else TextPrimary,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (allDone || confirmEnd) WorkoutRunStore.end(context) else confirmEnd = true
        }
    }
    val list: @Composable () -> Unit = {
        if (allDone) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface)
                    .padding(20.dp),
            ) {
                Text("Bravo", color = Work, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Séance terminée", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            RunLabel("Choisis ton prochain exo")
            run.remaining.forEachIndexed { i, item ->
                RunItemRow(
                    item = item,
                    open = openAlt == i,
                    onToggleAlt = { openAlt = if (openAlt == i) null else i },
                    onStart = { WorkoutRunStore.startExercise(context, item) },
                    onReplace = { WorkoutRunStore.startExercise(context, item, it) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        if (run.done.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RunLabel("Faits")
            run.done.forEach { DoneRow(it) }
        }
    }

    if (isLandscape()) {
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Column(Modifier.weight(0.42f).fillMaxHeight()) {
                header()
                Spacer(Modifier.weight(1f))
                endButton()
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                list()
                Spacer(Modifier.height(12.dp))
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            header()
            Spacer(Modifier.height(20.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                list()
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
            endButton()
        }
    }
}

/**
 * Exo restant : ▶ pour le lancer. « Machine prise ? » déplie, sous l'exo, ses remplaçants
 * (dépliage 200 ms ease-out depuis la ligne touchée, pas une fenêtre à part).
 */
@Composable
private fun RunItemRow(
    item: WorkoutItem,
    open: Boolean,
    onToggleAlt: () -> Unit,
    onStart: () -> Unit,
    onReplace: (String) -> Unit,
) {
    val exercise = WorkoutStore.exercise(item.exerciseId)
    var showAll by remember(item, open) { mutableStateOf(false) }
    val swapColor by animateColorAsState(if (open) Prep else TextSecondary, tween(150, easing = EaseOut), label = "swap")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    exercise?.name ?: "Exo supprimé",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    WorkoutStore.configFor(item).summary(),
                    color = TextSecondary,
                    fontSize = 13.sp,
                    style = Tabular,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CircleIconButton(R.drawable.ic_play, Work, Bg, size = 48, description = "Lancer", onClick = onStart)
        }
        Row(
            Modifier
                .pressable(onToggleAlt)
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_swap), contentDescription = null, tint = swapColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (open) "Choisis un remplaçant" else "Machine prise ?",
                color = swapColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(200, easing = EaseOut)) + expandVertically(tween(200, easing = EaseOut)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180, easing = EaseOut)),
        ) {
            val alternatives = WorkoutStore.alternatives(item.exerciseId)
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                val visible = if (showAll) alternatives else alternatives.take(4)
                visible.forEach { alt ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pressable { onReplace(alt.id) }
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceHigh)
                            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(alt.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                WorkoutStore.configFor(item.copy(exerciseId = alt.id)).summary(),
                                color = TextSecondary,
                                fontSize = 12.sp,
                                style = Tabular,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(painterResource(R.drawable.ic_play), contentDescription = "Lancer", tint = Work, modifier = Modifier.size(20.dp))
                    }
                }
                if (!showAll && alternatives.size > 4) {
                    Text(
                        "Voir les ${alternatives.size - 4} autres",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().pressable { showAll = true }.padding(10.dp),
                    )
                }
                if (alternatives.isEmpty()) {
                    Text("Aucun remplaçant pour cet exo.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DoneRow(item: WorkoutItem) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(0.55f)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Work), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = "Fait", tint = Bg, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            WorkoutStore.exercise(item.exerciseId)?.name ?: "Exo",
            color = TextPrimary,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------- Petits composants

@Composable
private fun RunLabel(text: String) {
    Text(
        text.uppercase(),
        color = TextSecondary,
        fontSize = 12.sp,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

/** Pastille de choix : la sélection passe au vert en 150 ms (changement d'état, pas de mouvement). */
@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Work else SurfaceHigh, tween(150, easing = EaseOut), label = "chip")
    val fg by animateColorAsState(if (selected) Bg else TextPrimary, tween(150, easing = EaseOut), label = "chipText")
    Text(
        text,
        color = fg,
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .pressable(onClick)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** Petit « + » vert et son libellé (même bouton que les étapes facultatives des presets). */
@Composable
private fun AddChip(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .pressable(onClick)
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(Surface)
            .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Work), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Bg, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** Rond × de 22 dp dessiné, zone touchable de 48 dp. */
@Composable
private fun SmallClose(description: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).pressable(onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(SurfaceHigh), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = description, tint = TextSecondary, modifier = Modifier.size(14.dp))
        }
    }
}
