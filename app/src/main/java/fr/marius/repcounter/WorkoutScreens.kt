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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch

/** Une couleur par muscle, comme sur les planches d'anatomie : on reconnaît le groupe d'un coup d'œil. */
fun muscleColor(m: Muscle?): Color = when (m) {
    Muscle.PECS -> Color(0xFFC6F432)
    Muscle.DOS -> Color(0xFF7CC8FF)
    Muscle.EPAULES -> Color(0xFFFFB547)
    Muscle.BICEPS -> Color(0xFFFF7AB6)
    Muscle.TRICEPS -> Color(0xFFB79CFF)
    Muscle.JAMBES -> Color(0xFF4FE3C1)
    Muscle.ABDOS -> Color(0xFFFFE066)
    Muscle.CARDIO -> Color(0xFFFF6B6B)
    null -> Color(0xFFC6F432)
}

/** Logo d'un muscle (null = corps entier). Silhouette en transparence, le muscle en plein. */
fun muscleIcon(m: Muscle?): Int = when (m) {
    Muscle.PECS -> R.drawable.ic_m_pecs
    Muscle.DOS -> R.drawable.ic_m_dos
    Muscle.EPAULES -> R.drawable.ic_m_epaules
    Muscle.BICEPS -> R.drawable.ic_m_biceps
    Muscle.TRICEPS -> R.drawable.ic_m_triceps
    Muscle.JAMBES -> R.drawable.ic_m_jambes
    Muscle.ABDOS -> R.drawable.ic_m_abdos
    Muscle.CARDIO -> R.drawable.ic_m_cardio
    null -> R.drawable.ic_m_full
}

// ---------------------------------------------------------------- Onglet Séances

/** Liste des séances, ou la séance en cours quand il y en a une. */
@Composable
fun WorkoutsScreen(onEdit: (Workout) -> Unit, onHistory: () -> Unit) {
    val run by WorkoutRunStore.run.collectAsState()
    AnimatedContent(
        targetState = run != null,
        transitionSpec = { fadeIn(tween(180, easing = EaseOut)).togetherWith(fadeOut(tween(100))) },
        label = "workouts",
    ) { active ->
        if (active) RunScreen() else WorkoutList(onEdit, onHistory)
    }
}

/**
 * Séances en grandes cartes carrées avec leur logo : rien à voir avec la liste des presets
 * (lignes de texte et de temps), on ne les confond plus.
 */
@Composable
private fun WorkoutList(onEdit: (Workout) -> Unit, onHistory: () -> Unit) {
    val context = LocalContext.current
    val workouts by WorkoutStore.workouts.collectAsState()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        contentPadding = PaddingValues(24.dp, 16.dp, 24.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenTitle("Séances") }
                // Historique : icône seule, discrète, à côté du +.
                CircleIconButton(
                    icon = R.drawable.ic_history,
                    container = Surface,
                    content = TextPrimary,
                    description = "Historique des séances",
                    onClick = onHistory,
                )
                Spacer(Modifier.width(8.dp))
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
            // Trois étages qui ne se chevauchent jamais : en haut le schéma de la séance et ▶,
            // au milieu le dessin du premier exo, en bas le nom.
            val art = w.items.firstNotNullOfOrNull { exerciseArt[it.exerciseId] }
            Column(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .pressable { onEdit(w) }
                    .clip(RoundedCornerShape(28.dp))
                    .background(Surface)
                    .padding(14.dp),
            ) {
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(muscleBody(w.logo)),
                        contentDescription = w.logo?.label ?: "Corps entier",
                        modifier = Modifier.height(48.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    if (w.items.isNotEmpty()) {
                        CircleIconButton(
                            icon = R.drawable.ic_play,
                            container = Work,
                            content = Bg,
                            size = 44,
                            description = "Lancer la séance",
                        ) { WorkoutRunStore.start(context, w) }
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    if (art != null) {
                        Icon(painterResource(art), contentDescription = null, tint = TextPrimary, modifier = Modifier.fillMaxSize())
                    }
                }
                Text(
                    w.name.ifBlank { "Sans nom" },
                    color = TextPrimary,
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (w.items.size == 1) "1 exo" else "${w.items.size} exos",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    style = Tabular,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Éditeur de séance

/** Création / modification d'une séance (feuille plein écran, comme l'éditeur de preset). */
@Composable
fun WorkoutEditor(initial: Workout, isNew: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val presets by PresetStore.presets.collectAsState()
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var logo by remember(initial.id) { mutableStateOf(initial.logo) }
    val items = remember(initial.id) { mutableStateListOf<WorkoutItem>().apply { addAll(initial.items) } }
    var picking by remember { mutableStateOf(false) }
    // Exo dont on règle le chrono (feuille du bas) ; le dernier reste affiché pendant la fermeture.
    var chronoFor by remember { mutableStateOf<Int?>(null) }
    val lastChrono = remember { mutableStateOf(0) }
    val lastChronoItem = remember { mutableStateOf<WorkoutItem?>(null) }
    chronoFor?.let { i ->
        lastChrono.value = i
        items.getOrNull(i)?.let { lastChronoItem.value = it }
    }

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
                        WorkoutStore.upsert(
                            context,
                            Workout(id = initial.id, name = name.trim().ifBlank { "Ma séance" }, logo = logo, items = items.toList()),
                        )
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
        Spacer(Modifier.height(16.dp))
        Label("Logo")
        LogoPicker(logo) { logo = it }
    }
    val hint: @Composable () -> Unit = {
        Text(
            "Chaque exo prend le chrono par défaut des séances (onglet Presets). Touche un exo pour lui donner un autre preset.",
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp),
        )
    }
    val list: @Composable () -> Unit = {
        Label(if (items.size == 1) "1 exo" else "${items.size} exos")
        TileGrid(
            items = items.toList(),
            extra = { m -> AddTile(m) { picking = true } },
        ) { i, item, m ->
            val e = WorkoutStore.exercise(item.exerciseId)
            val preset = item.presetId?.let { id -> presets.firstOrNull { it.id == id } }
            ExerciseTile(
                name = e?.name ?: "Exo supprimé",
                muscle = e?.muscle,
                art = exerciseArt[item.exerciseId],
                body = bodyFor(item.exerciseId),
                modifier = m,
                footer = preset?.config?.name?.ifBlank { "Sans nom" },
                onClick = { chronoFor = i },
                weight = { WeightChip(item.exerciseId) { chronoFor = i } },
            )
        }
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

        // Chrono d'un exo : petite feuille qui monte du bas.
        Sheet(visible = chronoFor != null, onClose = { chronoFor = null }) {
            // Exo figé à l'ouverture : après « Retirer », la feuille qui se ferme ne montre pas le suivant.
            val i = lastChrono.value
            lastChronoItem.value?.let { item ->
                ChronoChooser(
                    item = item,
                    presets = presets,
                    onPick = {
                        if (i < items.size) items[i] = item.copy(presetId = it)
                        chronoFor = null
                    },
                    onRemove = {
                        chronoFor = null
                        if (i < items.size) items.removeAt(i)
                    },
                )
            }
        }

        // Bibliothèque d'exos : deuxième feuille, plein écran, par-dessus l'éditeur.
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

/** Choix du logo de la séance : schémas du corps en rangée, le choisi prend un bord vert. */
@Composable
private fun LogoPicker(selected: Muscle?, onSelect: (Muscle?) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf<Muscle?>(null) + Muscle.entries).forEach { m ->
            val active = m == selected
            val bg by animateColorAsState(if (active) SurfaceHigh else Surface, tween(150, easing = EaseOut), label = "logoBg")
            val ring by animateColorAsState(if (active) Work else Color.Transparent, tween(150, easing = EaseOut), label = "logoRing")
            Box(
                Modifier
                    .size(width = 76.dp, height = 68.dp)
                    .pressable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(m)
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .border(2.dp, ring, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(muscleBody(m)), contentDescription = m?.label ?: "Corps entier", modifier = Modifier.height(56.dp))
            }
        }
    }
}

/** Chrono d'un exo : par défaut ou un preset, avec les temps (c'est le seul endroit où ils apparaissent). */
@Composable
private fun ChronoChooser(
    item: WorkoutItem,
    presets: List<Preset>,
    onPick: (String?) -> Unit,
    onRemove: () -> Unit,
) {
    val e = WorkoutStore.exercise(item.exerciseId)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(bodyFor(item.exerciseId)), contentDescription = null, modifier = Modifier.height(56.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            e?.name ?: "Exo",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(Modifier.height(16.dp))
    WeightEditor(item.exerciseId)
    Spacer(Modifier.height(20.dp))
    Label("Chrono")
    ChronoOption("Par défaut des séances", PresetStore.sessionDefault().summary(), item.presetId == null) { onPick(null) }
    presets.filter { it.id != PresetStore.defaultId.value }.forEach { p ->
        ChronoOption(p.config.name.ifBlank { "Sans nom" }, p.config.summary(), item.presetId == p.id) { onPick(p.id) }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        "Retirer de la séance",
        color = Danger,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().pressable(onRemove).padding(12.dp),
    )
}

@Composable
private fun ChronoOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val circle by animateColorAsState(if (selected) Work else SurfaceHigh, tween(150, easing = EaseOut), label = "opt")
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onClick)
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) SurfaceHigh else Bg)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextSecondary, fontSize = 13.sp, style = Tabular, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(24.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Bg, modifier = Modifier.size(16.dp))
        }
    }
}

// ---------------------------------------------------------------- Bibliothèque d'exos

/** Bibliothèque : tuiles avec juste le nom et le logo, filtre par muscle, sélection multiple. */
@Composable
private fun ExercisePicker(onClose: () -> Unit, onAdd: (List<String>) -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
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
            columns = GridCells.Adaptive(minSize = 100.dp),
            contentPadding = PaddingValues(24.dp, 4.dp, 24.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(shown, key = { it.id }) { e ->
                val checked = e.id in selected
                ExerciseTile(
                    name = e.name,
                    muscle = e.muscle,
                    art = exerciseArt[e.id],
                    body = bodyFor(e.id),
                    modifier = Modifier.fillMaxWidth(),
                    selected = checked,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (checked) selected.remove(e.id) else selected.add(e.id)
                    },
                    corner = {
                        AnimatedVisibility(
                            visible = checked,
                            enter = fadeIn(tween(150, easing = EaseOut)) + scaleIn(tween(150, easing = EaseOut), initialScale = 0.6f),
                            exit = fadeOut(tween(100)),
                        ) {
                            Box(
                                Modifier.padding(8.dp).size(24.dp).clip(CircleShape).background(Work),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = "Sélectionné", tint = Bg, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                )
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

/** « Exo perso » : un champ, et le choix du muscle qui apparaît quand on écrit. */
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
                LogoPicker(muscle) { if (it != null) muscle = it }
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
 * Séance lancée : les exos restants en tuiles, on touche celui qu'on veut faire. Le petit
 * bouton ⇄ de chaque tuile propose un remplaçant si la machine est prise.
 */
@Composable
private fun RunScreen() {
    val context = LocalContext.current
    val run = WorkoutRunStore.run.collectAsState().value ?: return
    var altFor by remember { mutableStateOf<WorkoutItem?>(null) }
    // Exo dont on règle le poids (feuille du bas), figé pendant la fermeture.
    var weightFor by remember { mutableStateOf<String?>(null) }
    val lastWeight = remember { mutableStateOf<String?>(null) }
    weightFor?.let { lastWeight.value = it }
    val lastAlt = remember { mutableStateOf<WorkoutItem?>(null) }
    altFor?.let { lastAlt.value = it }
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
            text = if (confirmEnd && !allDone) "Toucher encore pour terminer" else "Terminer la séance",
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
                Text("BRAVO", color = Work, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Séance terminée", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Label("Choisis ton prochain exo")
            TileGrid(run.remaining) { _, item, m ->
                val e = WorkoutStore.exercise(item.exerciseId)
                ExerciseTile(
                    name = e?.name ?: "Exo supprimé",
                    muscle = e?.muscle,
                    art = exerciseArt[item.exerciseId],
                    body = bodyFor(item.exerciseId),
                    modifier = m,
                    onClick = { WorkoutRunStore.startExercise(context, item) },
                    corner = { SwapButton { altFor = item } },
                    weight = { WeightChip(item.exerciseId) { weightFor = item.exerciseId } },
                )
            }
        }
        if (run.done.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Label("Faits")
            TileGrid(run.done) { _, item, m ->
                val e = WorkoutStore.exercise(item.exerciseId)
                ExerciseTile(
                    name = e?.name ?: "Exo",
                    muscle = e?.muscle,
                    art = exerciseArt[item.exerciseId],
                    body = bodyFor(item.exerciseId),
                    modifier = m,
                    dimmed = true,
                    // Un exo déjà fait se refait d'une touche (il repasse en cours).
                    onClick = { WorkoutRunStore.redo(context, item) },
                    corner = {
                        Box(
                            Modifier.padding(8.dp).size(24.dp).clip(CircleShape).background(Work),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.ic_check), contentDescription = "Fait", tint = Bg, modifier = Modifier.size(16.dp))
                        }
                    },
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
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

        Sheet(visible = weightFor != null, onClose = { weightFor = null }) {
            lastWeight.value?.let { id ->
                Text(
                    WorkoutStore.exercise(id)?.name ?: "Exo",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(16.dp))
                WeightEditor(id)
            }
        }

        // Machine prise : les remplaçants en tuiles, on touche celui qu'on fait à la place.
        Sheet(visible = altFor != null, onClose = { altFor = null }) {
            lastAlt.value?.let { item ->
                val e = WorkoutStore.exercise(item.exerciseId)
                Text("MACHINE PRISE ?", color = Prep, fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "À la place de ${e?.name ?: "cet exo"}",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(14.dp))
                val alternatives = WorkoutStore.alternatives(item.exerciseId)
                if (alternatives.isEmpty()) {
                    Text("Aucun remplaçant pour cet exo.", color = TextSecondary, fontSize = 14.sp)
                } else {
                    TileGrid(alternatives, minTile = 96.dp) { _, alt, m ->
                        ExerciseTile(
                            name = alt.name,
                            muscle = alt.muscle,
                            art = exerciseArt[alt.id],
                            body = bodyFor(alt.id),
                            modifier = m,
                            weight = { WeightChip(alt.id, null) },
                            onClick = {
                                altFor = null
                                WorkoutRunStore.startExercise(context, item, alt.id)
                            },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Tuiles

/**
 * Tuile d'exo, plus haute que large (comme un immeuble) : le logo en gros, le nom en bas,
 * et rien d'autre. Sélectionnée : fond plus clair et bord vert.
 */
@Composable
private fun ExerciseTile(
    name: String,
    muscle: Muscle?,
    art: Int?,
    body: Int,
    modifier: Modifier,
    selected: Boolean = false,
    dimmed: Boolean = false,
    footer: String? = null,
    onClick: (() -> Unit)?,
    corner: (@Composable () -> Unit)? = null,
    weight: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    val bg by animateColorAsState(if (selected) SurfaceHigh else Surface, tween(150, easing = EaseOut), label = "tileBg")
    val border by animateColorAsState(if (selected) Work else Color.Transparent, tween(150, easing = EaseOut), label = "tileBorder")
    Column(
        modifier
            .aspectRatio(0.64f)
            .alpha(if (dimmed) 0.45f else 1f)
            .then(if (onClick != null) Modifier.pressable(onClick) else Modifier)
            .clip(shape)
            .background(bg)
            .border(2.dp, border, shape)
            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 12.dp),
    ) {
        // Bandeau du haut : petit schéma des muscles à gauche, bouton (⇄ ou ✓) à droite.
        // Rien n'est posé par-dessus le dessin.
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            if (art != null) {
                Image(painterResource(body), contentDescription = muscle?.label, modifier = Modifier.height(36.dp))
            }
            Spacer(Modifier.weight(1f))
            corner?.invoke()
        }
        // Le dessin de l'exo sur sa machine ; sans dessin, le schéma du corps en grand.
        Box(Modifier.fillMaxWidth().weight(1f).padding(end = 4.dp), contentAlignment = Alignment.Center) {
            if (art != null) {
                Icon(painterResource(art), contentDescription = null, tint = TextPrimary, modifier = Modifier.fillMaxSize())
            } else {
                Image(painterResource(body), contentDescription = muscle?.label, modifier = Modifier.fillMaxSize(0.92f))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            color = TextPrimary,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            minLines = 2,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, end = 4.dp),
        )
        if (footer != null) {
            Text(
                footer,
                color = Work,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 2.dp, end = 4.dp),
            )
        }
        if (weight != null) {
            Spacer(Modifier.height(6.dp))
            weight()
        }
    }
}

/** Dernière tuile de l'éditeur : un « + » pour ouvrir la bibliothèque. */
@Composable
private fun AddTile(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .aspectRatio(0.64f)
            .pressable(onClick)
            .clip(shape)
            .border(2.dp, SurfaceHigh, shape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Work), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Bg, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("Ajouter", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Petit ⇄ en haut de la tuile : rond de 28 dp, zone touchable de 40 dp. */
@Composable
private fun SwapButton(onClick: () -> Unit) {
    Box(Modifier.size(40.dp).pressable(onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(SurfaceHigh), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_swap), contentDescription = "Machine prise, remplacer", tint = Prep, modifier = Modifier.size(16.dp))
        }
    }
}

/** Grille simple (non paresseuse) qui peut vivre dans une colonne qui défile. */
@Composable
private fun <T> TileGrid(
    items: List<T>,
    minTile: Dp = 100.dp,
    gap: Dp = 8.dp,
    extra: (@Composable (Modifier) -> Unit)? = null,
    tile: @Composable (index: Int, item: T, modifier: Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = ((maxWidth + gap) / (minTile + gap)).toInt().coerceAtLeast(2)
        val cells = ArrayList<@Composable (Modifier) -> Unit>()
        items.forEachIndexed { i, t -> cells.add { m -> tile(i, t, m) } }
        if (extra != null) cells.add(extra)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            cells.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { cell -> cell(Modifier.weight(1f)) }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Petits composants

/**
 * Feuille du bas, facile à fermer de quatre façons :
 * - le bouton × en haut à droite ;
 * - glisser le haut de la feuille vers le bas (elle suit le doigt, se ferme au-delà de
 *   96 dp ou sur un geste rapide, sinon revient en 200 ms ease-out) ;
 * - toucher le voile autour ;
 * - le bouton retour du téléphone.
 * Entrée EaseDrawer 300 ms, sortie plus rapide (220 ms).
 */
@Composable
fun Sheet(visible: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(visible) { if (visible) drag.snapTo(0f) }

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(tween(200, easing = EaseOut)), exit = fadeOut(tween(150))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .pointerInput(Unit) { detectTapGestures { close() } }
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(300, easing = EaseDrawer)) { it },
            exit = slideOutVertically(tween(220, easing = EaseDrawer)) { it },
        ) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .graphicsLayer { translationY = drag.value }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Surface)
                    // Les touches dans le panneau ne ferment pas la feuille.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                // Haut de la feuille : poignée et ×. Toute la bande (56 dp) se glisse vers le bas.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                            },
                            onDragStopped = { velocity ->
                                if (drag.value > with(density) { 96.dp.toPx() } || velocity > 1500f) close()
                                else drag.animateTo(0f, tween(200, easing = EaseOut))
                            },
                        ),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(width = 44.dp, height = 5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(TextSecondary.copy(alpha = 0.5f))
                    )
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)) {
                        CircleIconButton(R.drawable.ic_close, SurfaceHigh, TextPrimary, size = 40, description = "Fermer") { close() }
                    }
                }
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                ) { content() }
            }
        }
    }
    if (visible) BackHandler { close() }
}

@Composable
private fun Label(text: String) {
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
