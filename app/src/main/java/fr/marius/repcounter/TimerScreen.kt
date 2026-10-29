package fr.marius.repcounter

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TimerScreen(s: TimerState) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Horloge d'affichage : ne sert qu'à redessiner à chaque frame. Le temps restant est
    // toujours recalculé avec l'heure réelle, sinon à la reprise après une pause l'anneau
    // affichait une frame avec l'ancienne heure (le saut vers le haut).
    // withFrameMillis suit l'horloge d'affichage : rien ne tourne quand l'écran est éteint
    // ou l'app en arrière-plan.
    var frame by remember { mutableLongStateOf(0L) }
    val running = s.status == Status.RUNNING
    LaunchedEffect(running) {
        while (running) withFrameMillis { frame = it }
    }
    @Suppress("UNUSED_EXPRESSION") frame
    val now = System.currentTimeMillis()

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val done = s.status == Status.DONE
    val paused = s.status == Status.PAUSED
    // Exo de la séance en cours affiché par ce chrono (pas un minuteur lancé à côté) :
    // celui en cours, ou celui qui vient de se terminer.
    val runState = WorkoutRunStore.run.collectAsState().value
    val runExercise = runState?.let { r -> (r.current ?: r.done.lastOrNull())?.let { WorkoutStore.exercise(it.exerciseId) } }
        ?.takeIf { it.name == s.config.name }
    val run = runState?.takeIf { done && runExercise != null && it.current == null }
    val accent = if (done) TextPrimary else phaseColor(s.phase)
    val accentAnimated by animateColorAsState(accent, tween(300, easing = EaseOut), label = "accent")
    val remaining = s.remainingMs(now)
    val fraction = if (done) 1f else (remaining.toFloat() / s.phaseDurationMs.coerceAtLeast(1)).coerceIn(0f, 1f)

    // Mini animation de changement de phase : l'anneau se remplit en 450 ms au lieu de
    // sauter de vide à plein (état qui change → ease-out, pas de rebond).
    val phaseKey = Triple(s.phase, s.set, done)
    val refill = remember { Animatable(1f) }
    // Bug corrigé : si deux changements de phase arrivaient pendant que l'animation
    // attendait (écran éteint, poche), elle était annulée à 0 et ne repartait plus :
    // l'anneau restait invisible (souvent remarqué au repos). On repart toujours de 0.
    LaunchedEffect(phaseKey) {
        // Phase commencée depuis un moment (on rallume l'écran au milieu du repos) :
        // pas d'animation, l'anneau est directement à sa place.
        val elapsed = s.phaseDurationMs - s.remainingMs(System.currentTimeMillis())
        if (s.status == Status.RUNNING && elapsed > 600) {
            refill.snapTo(1f)
        } else {
            refill.snapTo(0f)
            refill.animateTo(1f, tween(450, easing = EaseOut))
        }
    }

    // Le curseur de volume se referme dès qu'on touche ailleurs. On observe les touches
    // en passe Initial sans les consommer : le bouton touché (pause, passer…) agit quand même.
    var volumeOpen by remember { mutableStateOf(false) }
    var volumeBounds by remember { mutableStateOf(Rect.Zero) }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }

    val touchWatcher = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOffset = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val down = e.changes.firstOrNull { it.changedToDown() } ?: continue
                        if (volumeOpen && !volumeBounds.contains(down.position + rootOffset)) volumeOpen = false
                    }
                }
            }

    val landscape = isLandscape()
    val header: @Composable () -> Unit = {
        Header(
            s, accentAnimated,
            // En séance, la carte de l'exo porte son nom : l'en-tête rappelle la séance.
            title = if (runExercise != null && runState != null) runState.name else s.config.name,
            volumeOpen = volumeOpen,
            onVolumeToggle = { volumeOpen = !volumeOpen },
            onVolumeBounds = { volumeBounds = it },
            onStop = { TimerEngine.stop(context) },
            stopProgress = stopProgress,
        )

    }
    // Pendant une séance : l'exo a sa propre carte, hors de l'anneau (dessin, nom, muscles).
    // L'anneau ne garde que la phase et le temps, lisibles d'un coup d'œil.
    var weightOpen by remember { mutableStateOf(false) }
    // Progression du maintien sur « arrêter » : le doigt cache le bouton, donc elle se lit
    // ailleurs (titre de l'en-tête, voile rouge sur tout l'écran).
    val stopProgress = remember { Animatable(0f) }
    val exerciseCard: @Composable () -> Unit = {
        if (runExercise != null) {
            Spacer(Modifier.height(12.dp))
            ExerciseStrip(runExercise, compact = landscape) { weightOpen = true }
        }
    }
    val dialView: @Composable (Modifier) -> Unit = { m ->
        Box(m, contentAlignment = Alignment.Center) {
            Ring(fraction * refill.value, accentAnimated, landscape)
            // Seul le libellé de phase change en fondu ; le temps reste un seul texte
            // (avant, l'ancien et le nouveau chiffre se superposaient 120 ms).
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(
                    targetState = phaseKey,
                    transitionSpec = {
                        (fadeIn(tween(250, easing = EaseOut)) + scaleIn(tween(250, easing = EaseOut), initialScale = 0.92f))
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "phase",
                ) { (phase, _, isDone) ->
                    Text(
                        if (isDone) "BRAVO" else LiveNotifier.phaseLabel(phase).uppercase(),
                        color = if (isDone) TextPrimary else phaseColor(phase),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp,
                    )
                }
                val big = if (done) "${s.config.sets} × ${formatSec(s.config.workSec.toLong())}" else formatRemaining(remaining)
                // Taille adaptée à la longueur : « 1:05:00 » ou « 12 × 0:45 » tiennent dans l'anneau.
                val base = if (landscape) 76 else 88
                val fontSize = when {
                    big.length <= 5 -> base
                    big.length <= 7 -> base * 3 / 4
                    else -> base * 3 / 5
                }
                Text(
                    big,
                    color = TextPrimary,
                    fontSize = fontSize.sp,
                    fontWeight = FontWeight.Light,
                    style = Tabular,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    if (paused) "En pause" else " ",
                    color = TextSecondary,
                    fontSize = 16.sp,
                )
            }
        }

    }
    val controls: @Composable () -> Unit = {
        if (done && run != null) {
            // Fin d'un exo de la séance : retour au choix du prochain exo.
            // Dernier exo fini : le bouton clôt la séance (plus de notification qui traîne).
            val last = run.remaining.isEmpty()
            PillButton(
                text = if (last) "Terminer la séance" else "Exo suivant",
                container = Work,
                content = Bg,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                onClick = {
                    TimerEngine.stop(context)
                    if (last) WorkoutRunStore.end(context)
                },
            )
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = "Refaire cet exo",
                container = Surface,
                content = TextPrimary,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                onClick = { WorkoutRunStore.redoLast(context) },
            )
        } else if (done) {
            PillButton(
                text = "Recommencer",
                container = Work,
                content = Bg,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                onClick = { TimerEngine.start(context, s.config) },
            )
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = "Terminer",
                container = Surface,
                content = TextPrimary,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                onClick = { TimerEngine.stop(context) },
            )
        } else {
            // Trois commandes en icônes, façon lecteur : retour, pause au centre (couleur de
            // la phase, la plus grosse), passer.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    icon = R.drawable.ic_skip_prev,
                    container = Surface,
                    content = TextPrimary,
                    size = 64,
                    description = "Revenir en arrière",
                    onClick = { TimerEngine.previous(context) },
                )
                PlayPauseButton(paused, accentAnimated) { TimerEngine.togglePause(context) }
                CircleIconButton(
                    icon = R.drawable.ic_skip_next,
                    container = Surface,
                    content = TextPrimary,
                    size = 64,
                    description = if (s.phase == Phase.REST) "Passer le repos" else "Passer",
                    // Le signal (vibration, son) vient de Feedback, comme un vrai changement de phase.
                    onClick = { TimerEngine.skip(context) },
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (landscape) {
            // Paysage : le cadran occupe la moitié gauche, toute la hauteur ; en-tête et
            // commandes à droite, les boutons en bas sous le pouce.
            Row(touchWatcher.padding(horizontal = 24.dp, vertical = 12.dp)) {
                dialView(Modifier.weight(1f).fillMaxHeight())
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    header()
                    exerciseCard()
                    Spacer(Modifier.weight(1f))
                    controls()
                }
            }
        } else {
            Column(touchWatcher.padding(horizontal = 24.dp, vertical = 16.dp)) {
                header()
                exerciseCard()
                dialView(Modifier.weight(1f).fillMaxWidth())
                controls()
            }
        }

        // Voile rouge qui monte avec le maintien sur « arrêter » (visible malgré le doigt).
        if (stopProgress.value > 0f) {
            Box(Modifier.fillMaxSize().background(Danger.copy(alpha = 0.22f * stopProgress.value)))
        }

        // Poids de l'exo, réglable sans quitter le chrono.
        Sheet(visible = weightOpen && runExercise != null, onClose = { weightOpen = false }) {
            runExercise?.let { e ->
                Text(e.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                WeightEditor(e.id)
            }
        }
    }
}

/** Gros bouton central : l'icône pause ↔ lecture se croisent en fondu + léger zoom. */
@Composable
private fun PlayPauseButton(paused: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(88.dp)
            .pressable(onClick)
            .clip(CircleShape)
            .background(accent),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = paused,
            transitionSpec = {
                (fadeIn(tween(160, easing = EaseOut)) + scaleIn(tween(160, easing = EaseOut), initialScale = 0.8f))
                    .togetherWith(fadeOut(tween(100)))
            },
            label = "playPause",
        ) { isPaused ->
            Icon(
                painterResource(if (isPaused) R.drawable.ic_play else R.drawable.ic_pause),
                contentDescription = if (isPaused) "Reprendre" else "Pause",
                tint = Bg,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/**
 * En-tête : nom du preset, « Série 2 / 4 », une pastille par série. À droite, le volume
 * des bips (le bouton s'étire vers la gauche en curseur) et le bouton arrêter.
 */
@Composable
private fun Header(
    s: TimerState,
    accent: Color,
    title: String,
    volumeOpen: Boolean,
    onVolumeToggle: () -> Unit,
    onVolumeBounds: (Rect) -> Unit,
    onStop: () -> Unit,
    stopProgress: Animatable<Float, AnimationVector1D>,
) {
    val c = s.config
    val done = s.status == Status.DONE
    val p = stopProgress.value

    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
            val volumeWidth = maxWidth - 52.dp
            val titleAlpha by animateFloatAsState(if (volumeOpen) 0f else 1f, tween(150, easing = EaseOut), label = "title")
            Column(
                Modifier
                    .align(Alignment.CenterStart)
                    // Le titre ne passe jamais sous les boutons volume / arrêter.
                    .padding(end = if (done) 0.dp else 108.dp)
                    .alpha(titleAlpha * (1f - (p * 4f).coerceAtMost(1f)))
            ) {
                Text(
                    title.ifBlank { "Minuteur" }.uppercase(),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        when {
                            done -> "Terminé"
                            s.phase == Phase.PREP -> "Prêt ?"
                            s.phase == Phase.TRANSITION -> "Exo suivant"
                            else -> "Série ${s.set}"
                        },
                        color = TextPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        style = Tabular,
                    )
                    if (!done && (s.phase == Phase.WORK || s.phase == Phase.REST)) {
                        Text(
                            " / ${c.sets}",
                            color = TextSecondary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            style = Tabular,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }
            // Maintien sur « arrêter » : le titre laisse place à « Arrêt… » et à une jauge rouge
            // qui se remplit vers le bouton. Placés à gauche, hors du doigt.
            if (p > 0f) {
                Column(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(maxWidth - 108.dp)
                        .alpha((p * 4f).coerceAtMost(1f))
                ) {
                    Text("Arrêt…", color = Danger, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Surface)) {
                        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(50)).background(Danger))
                    }
                }
            }
            if (!done) {
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                    VolumeControl(
                        open = volumeOpen,
                        openWidth = volumeWidth,
                        accent = accent,
                        onToggle = onVolumeToggle,
                        modifier = Modifier.onGloballyPositioned { onVolumeBounds(it.boundsInRoot()) },
                    )
                    // Place réservée au bouton arrêter.
                    Spacer(Modifier.width(52.dp))
                }
                StopControl(Modifier.align(Alignment.CenterEnd), stopProgress, onConfirm = onStop)
            }
        }
        Spacer(Modifier.height(10.dp))
        // Une pastille par série : faite = pleine, en cours = couleur de phase, à venir = sombre.
        // Beaucoup de séries : écart réduit pour que les pastilles restent des traits.
        Row(horizontalArrangement = Arrangement.spacedBy(if (c.sets > 12) 2.dp else 6.dp)) {
            for (i in 1..c.sets) {
                val finished = done || i < s.set || (i == s.set && s.phase in listOf(Phase.REST, Phase.TRANSITION))
                val current = !done && i == s.set && s.phase == Phase.WORK
                val color = when {
                    current -> accent
                    finished -> TextPrimary.copy(alpha = 0.55f)
                    else -> Surface
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(color)
                )
            }
        }
    }
}

/**
 * Volume des bips : le bouton haut-parleur s'étire vers la gauche et devient le curseur,
 * sans fenêtre qui apparaît par-dessus. Le curseur suit le doigt ; bip d'essai au relâchement.
 * Se referme tout seul après 4 s sans toucher.
 */
@Composable
private fun VolumeControl(
    open: Boolean,
    openWidth: Dp,
    accent: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val volume by SoftBeep.volume.collectAsState()
    var lastTouch by remember { mutableLongStateOf(0L) }
    LaunchedEffect(open, lastTouch) {
        if (open) {
            delay(4000)
            onToggle()
        }
    }
    val width by animateDpAsState(if (open) openWidth else 44.dp, tween(220, easing = EaseOut), label = "volW")
    val bg by animateColorAsState(if (open) SurfaceHigh else Surface, tween(200, easing = EaseOut), label = "volBg")

    Row(
        modifier
            .width(width)
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).pressable(onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (volume <= 0f) R.drawable.ic_volume_off else R.drawable.ic_volume),
                contentDescription = "Volume des bips",
                tint = TextPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(150, delayMillis = 90, easing = EaseOut)),
            exit = fadeOut(tween(80)),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = volume,
                    onValueChange = {
                        lastTouch = System.currentTimeMillis()
                        SoftBeep.setVolume(context, it)
                    },
                    onValueChangeFinished = { SoftBeep.tick() },
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = accent,
                        inactiveTrackColor = Surface,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (volume <= 0f) "Muet" else "${(volume * 100).roundToInt()}%",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    style = Tabular,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(48.dp).padding(end = 14.dp),
                )
            }
        }
    }
}

/**
 * Arrêter (recettes « hold to confirm » et « tooltip » des skills animate / emil-design-eng) :
 * - simple touche : une petite bulle « Maintiens pour arrêter » sort du bouton
 *   (origine à droite, 0.95 → 1 + fondu, 150 ms ease-out) et repart seule après 1,4 s ;
 * - maintien : le doigt cache le bouton, donc la progression se lit ailleurs : « Arrêt… » et
 *   une jauge rouge à la place du titre, un voile rouge qui monte sur l'écran, et un petit
 *   tic de vibration à chaque quart. 1 s, linéaire (c'est une progression) ;
 * - relâché trop tôt : retour en 200 ms ease-out. Lent quand on décide, rapide quand
 *   le système répond.
 */
@Composable
private fun StopControl(modifier: Modifier = Modifier, progress: Animatable<Float, AnimationVector1D>, onConfirm: () -> Unit) {
    var hint by remember { mutableStateOf(0) }
    LaunchedEffect(hint) {
        if (hint > 0) {
            delay(1400)
            hint = 0
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = hint > 0,
            enter = fadeIn(tween(150, easing = EaseOut)) +
                scaleIn(tween(150, easing = EaseOut), initialScale = 0.95f, transformOrigin = TransformOrigin(1f, 0.5f)),
            exit = fadeOut(tween(150, easing = EaseOut)),
        ) {
            Text(
                "Maintiens pour arrêter",
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceHigh)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        HoldToStopButton(progress, onTap = { hint++ }, onConfirm = onConfirm)
    }
}

@Composable
private fun HoldToStopButton(progress: Animatable<Float, AnimationVector1D>, onTap: () -> Unit, onConfirm: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120, easing = EaseOut), label = "press")
    val scale = press

    Box(
        Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    val start = System.currentTimeMillis()
                    val fill = scope.launch {
                        // Petit délai : une simple touche ne fait pas bouger le bouton.
                        delay(120)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        var ticks = (progress.value * 4).toInt()
                        progress.animateTo(1f, tween(((1f - progress.value) * 1000).toInt().coerceAtLeast(1), easing = LinearEasing)) {
                            // Un tic à 25 %, 50 %, 75 % : on sent que ça avance sans regarder.
                            val q = (value * 4).toInt()
                            if (q > ticks && q < 4) {
                                ticks = q
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm()
                    }
                    tryAwaitRelease()
                    pressed = false
                    if (fill.isActive) {
                        fill.cancel()
                        scope.launch { progress.animateTo(0f, tween(200, easing = EaseOut)) }
                        if (System.currentTimeMillis() - start < 250) onTap()
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Danger.copy(alpha = 0.16f + 0.84f * progress.value))
        }
        Icon(
            painterResource(R.drawable.ic_stop),
            contentDescription = "Maintenir pour arrêter",
            tint = if (progress.value > 0.4f) TextPrimary else Danger,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Anneau : se vide au rythme du temps restant (mouvement constant → linéaire, image par image). */
@Composable
private fun Ring(fraction: Float, color: Color, landscape: Boolean) {
    // Le plus grand cercle qui tient dans la place restante (largeur ou hauteur) : toujours
    // rond, même quand la carte de l'exo prend de la hauteur au-dessus.
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth * (if (landscape) 0.94f else 0.86f), maxHeight * 0.94f)
        Canvas(Modifier.size(side)) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Surface, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(
                color, -90f, 360f * fraction, false, Offset(inset, inset), arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Carte de l'exo en cours, sous l'en-tête : dessin sur la machine, nom en clair, schéma des
 * muscles travaillés. Une seule ligne, rien ne se superpose au cadran.
 */
@Composable
private fun ExerciseStrip(e: Exercise, compact: Boolean, onWeight: () -> Unit) {
    val art = exerciseArt[e.id]
    val h = if (compact) 56.dp else 72.dp
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art != null) {
            Icon(painterResource(art), contentDescription = null, tint = TextPrimary, modifier = Modifier.size(h))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                e.name,
                color = TextPrimary,
                fontSize = if (compact) 15.sp else 17.sp,
                lineHeight = if (compact) 18.sp else 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            // Le poids se règle d'ici, en plein chrono.
            WeightChip(e.id, onWeight)
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.foundation.Image(
            painterResource(bodyFor(e.id)),
            contentDescription = "Muscles travaillés",
            modifier = Modifier.height(h),
        )
    }
}
