package fr.marius.repcounter

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.painterResource
import kotlin.math.roundToInt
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

    var showVolume by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Header(
            s, accentAnimated,
            volumeOpen = showVolume,
            onVolume = { showVolume = !showVolume },
            onStop = { TimerEngine.stop(context) },
        )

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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(
                    icon = R.drawable.ic_skip_prev,
                    container = Surface,
                    content = TextPrimary,
                    size = 64,
                    description = "Revenir en arrière",
                    onClick = { TimerEngine.previous(context) },
                )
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
            NowBarDiagnostic(s)
        }
    }

    // Réglage du volume : sort du bouton haut-parleur (origine en haut à droite).
    AnimatedVisibility(
        visible = showVolume,
        enter = fadeIn(tween(180, easing = EaseOut)) +
            scaleIn(tween(180, easing = EaseOut), initialScale = 0.95f, transformOrigin = TransformOrigin(1f, 0f)),
        exit = fadeOut(tween(120)) +
            scaleOut(tween(120), targetScale = 0.95f, transformOrigin = TransformOrigin(1f, 0f)),
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 72.dp, start = 24.dp, end = 24.dp),
    ) {
        VolumePanel(accent)
    }
    }
}

/** En-tête : nom du preset, « Série 2 / 4 » et une pastille par série. */
@Composable
private fun Header(
    s: TimerState,
    accent: Color,
    volumeOpen: Boolean,
    onVolume: () -> Unit,
    onStop: () -> Unit,
) {
    val c = s.config
    val done = s.status == Status.DONE
    val volume by SoftBeep.volume.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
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
        }
        if (!done) {
            CircleIconButton(
                icon = if (volume <= 0f) R.drawable.ic_volume_off else R.drawable.ic_volume,
                container = if (volumeOpen) SurfaceHigh else Surface,
                content = TextPrimary,
                size = 44,
                description = "Volume des bips",
                onClick = onVolume,
            )
            Spacer(Modifier.width(8.dp))
            StopButton(onStop)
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
 * Arrêter en deux touches : un petit bouton carré rouge ; la première touche l'ouvre vers
 * la gauche en « Arrêter ? », la seconde confirme. Sans seconde touche, il se referme (3 s).
 */
@Composable
private fun StopButton(onConfirm: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(armed) {
        if (armed) {
            delay(3000)
            armed = false
        }
    }
    val bg by animateColorAsState(if (armed) Danger else Danger.copy(alpha = 0.16f), tween(200, easing = EaseOut), label = "stopBg")
    val fg by animateColorAsState(if (armed) TextPrimary else Danger, tween(200, easing = EaseOut), label = "stopFg")
    Row(
        Modifier
            .height(44.dp)
            .pressable {
                if (armed) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    armed = false
                    onConfirm()
                } else {
                    armed = true
                }
            }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .animateContentSize(tween(200, easing = EaseOut))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_stop), contentDescription = "Arrêter", tint = fg, modifier = Modifier.size(20.dp))
        if (armed) {
            Text(
                "Arrêter ?",
                color = fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, end = 4.dp),
            )
        }
    }
}

/** Volume des bips 3-2-1 : le curseur suit le doigt, un bip d'essai au relâchement. */
@Composable
private fun VolumePanel(accent: Color) {
    val context = LocalContext.current
    val volume by SoftBeep.volume.collectAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(SurfaceHigh)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Bips", color = TextSecondary, fontSize = 13.sp, letterSpacing = 1.sp)
        Slider(
            value = volume,
            onValueChange = { SoftBeep.setVolume(context, it) },
            onValueChangeFinished = { SoftBeep.tick() },
            colors = SliderDefaults.colors(
                thumbColor = TextPrimary,
                activeTrackColor = accent,
                inactiveTrackColor = Surface,
            ),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        Text(
            if (volume <= 0f) "Muet" else "${(volume * 100).roundToInt()} %",
            color = TextPrimary,
            fontSize = 14.sp,
            style = Tabular,
            modifier = Modifier.width(48.dp),
        )
    }
}

/**
 * Diagnostic temporaire de la Now Bar (Android 16) : n'apparaît que si la notification
 * n'est pas promue en Live Update, pour savoir quel maillon bloque.
 */
@Composable
private fun NowBarDiagnostic(s: TimerState) {
    if (android.os.Build.VERSION.SDK_INT < 36) return
    val context = LocalContext.current
    var diag by remember { mutableStateOf<LiveNotifier.LiveDiag?>(null) }
    LaunchedEffect(s.status, s.phase, s.set) {
        delay(1500)
        diag = LiveNotifier.diagnose(context, s)
    }
    val d = diag ?: return
    if (d.promoted == true) return
    fun mark(b: Boolean?) = when (b) { true -> "oui"; false -> "non"; null -> "?" }
    Text(
        "Now Bar · autorisée ${mark(d.allowed)} · éligible ${mark(d.eligible)} · promue ${mark(d.promoted)}",
        color = TextSecondary.copy(alpha = 0.7f),
        fontSize = 11.sp,
        style = Tabular,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}
