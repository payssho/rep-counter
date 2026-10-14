package fr.marius.repcounter

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TimerScreen(s: TimerState) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Horloge d'affichage : ne sert qu'à redessiner à chaque frame. Le temps restant est
    // toujours recalculé avec l'heure réelle, sinon à la reprise après une pause l'anneau
    // affichait une frame avec l'ancienne heure (le saut vers le haut).
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(s.status) {
        while (s.status == Status.RUNNING) {
            frame++
            delay(16)
        }
    }
    @Suppress("UNUSED_EXPRESSION") frame
    val now = System.currentTimeMillis()

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { TimerEngine.stop(context) }

    val done = s.status == Status.DONE
    val accent = if (done) TextPrimary else phaseColor(s.phase)
    val accentAnimated by animateColorAsState(accent, tween(300, easing = EaseOut), label = "accent")
    val remaining = s.remainingMs(now)
    val fraction = if (done) 1f else (remaining.toFloat() / s.phaseDurationMs.coerceAtLeast(1)).coerceIn(0f, 1f)

    // Mini animation de changement de phase : l'anneau se remplit en 450 ms au lieu de
    // sauter de vide à plein (état qui change → ease-out, pas de rebond).
    val phaseKey = Triple(s.phase, s.set, done)
    val refill = remember { Animatable(1f) }
    LaunchedEffect(phaseKey) {
        if (refill.value == 1f && s.status != Status.IDLE) {
            refill.snapTo(0f)
            refill.animateTo(1f, tween(450, easing = EaseOut))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Header(s, accentAnimated)

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Ring(fraction * refill.value, accentAnimated)
            AnimatedContent(
                targetState = phaseKey,
                transitionSpec = {
                    (fadeIn(tween(250, easing = EaseOut)) + scaleIn(tween(250, easing = EaseOut), initialScale = 0.92f))
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "phase",
            ) { (phase, _, isDone) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (isDone) "BRAVO" else LiveNotifier.phaseLabel(phase).uppercase(),
                        color = if (isDone) TextPrimary else phaseColor(phase),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp,
                    )
                    Text(
                        if (isDone) formatSec(s.config.totalSec.toLong()) else formatRemaining(remaining),
                        color = TextPrimary,
                        fontSize = 88.sp,
                        fontWeight = FontWeight.Light,
                        style = Tabular,
                    )
                    Text(
                        if (s.status == Status.PAUSED) "En pause" else " ",
                        color = TextSecondary,
                        fontSize = 16.sp,
                    )
                }
            }
        }

        if (done) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(
                    text = if (s.status == Status.PAUSED) "Reprendre" else "Pause",
                    container = Surface,
                    content = TextPrimary,
                    modifier = Modifier.weight(1f).height(64.dp),
                    onClick = { TimerEngine.togglePause(context) },
                )
                PillButton(
                    text = if (s.phase == Phase.REST) "Passer le repos" else "Passer",
                    container = accent,
                    content = Bg,
                    modifier = Modifier.weight(1f).height(64.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        TimerEngine.skip(context)
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            HoldToStop(Modifier.fillMaxWidth().height(52.dp)) { TimerEngine.stop(context) }
        }
    }
}

/** En-tête : nom du preset, « Série 2 / 4 » et une pastille par série. */
@Composable
private fun Header(s: TimerState, accent: Color) {
    val c = s.config
    val done = s.status == Status.DONE
    Column(Modifier.fillMaxWidth()) {
        Text(
            c.name.ifBlank { "Minuteur" }.uppercase(),
            color = TextSecondary,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp,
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
        Spacer(Modifier.height(10.dp))
        // Une pastille par série : faite = pleine, en cours = couleur de phase, à venir = sombre.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

/** Anneau : se vide au rythme du temps restant (mouvement constant → linéaire, image par image). */
@Composable
private fun Ring(fraction: Float, color: Color) {
    Canvas(Modifier.fillMaxWidth(0.86f).aspectRatio(1f)) {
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

/**
 * « Maintenir pour arrêter » : une jauge rouge remplit le bouton tant qu'on appuie
 * (900 ms, linéaire : c'est une progression). Relâché trop tôt, elle se vide vite (200 ms).
 */
@Composable
private fun HoldToStop(modifier: Modifier, onConfirm: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120, easing = EaseOut), label = "press")

    Box(
        modifier
            .scale(scale)
            .clip(RoundedCornerShape(50))
            .background(Surface)
            .drawBehind {
                drawRect(Danger.copy(alpha = 0.9f), size = Size(size.width * progress.value, size.height))
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    val fill = scope.launch {
                        val left = ((1f - progress.value) * 900).toInt().coerceAtLeast(1)
                        progress.animateTo(1f, tween(left, easing = LinearEasing))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm()
                        progress.snapTo(0f)
                    }
                    tryAwaitRelease()
                    pressed = false
                    if (fill.isActive) {
                        fill.cancel()
                        scope.launch { progress.animateTo(0f, tween(200, easing = EaseOut)) }
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (progress.value > 0f) "Continue d'appuyer…" else "Maintenir pour arrêter",
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
