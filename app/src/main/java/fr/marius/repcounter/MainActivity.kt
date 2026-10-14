package fr.marius.repcounter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Design tokens

private val Bg = Color(0xFF0B0C0E)
private val Surface = Color(0xFF17191C)
private val SurfacePressed = Color(0xFF202327)
private val TextPrimary = Color(0xFFF4F5F6)
private val TextSecondary = Color(0xFF8B9096)
private val Work = Color(LiveNotifier.WORK_COLOR)
private val Rest = Color(LiveNotifier.REST_COLOR)

/** Ease-out appuyé (cubic-bezier(0.23, 1, 0.32, 1)) : réponse immédiate, arrivée douce. */
private val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Chiffres à chasse fixe : le temps ne « danse » pas quand il défile. */
private val Tabular = TextStyle(fontFeatureSettings = "tnum")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TimerEngine.ensureLoaded(this)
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

@Composable
private fun App() {
    val context = LocalContext.current
    val state by TimerEngine.state.collectAsState()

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

    // Fond teinté selon la phase, en fondu (changement d'état, pas de mouvement).
    val tint by animateColorAsState(
        targetValue = when {
            state.status == Status.IDLE -> Bg
            state.status == Status.DONE -> Color(0xFF14160F)
            state.phase == Phase.REST -> Color(0xFF0C1620)
            else -> Color(0xFF131806)
        },
        animationSpec = tween(400, easing = EaseOut),
        label = "bg",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(tint)
            .safeDrawingPadding()
    ) {
        AnimatedContent(
            targetState = state.status == Status.IDLE,
            transitionSpec = {
                (fadeIn(tween(220, easing = EaseOut)) + scaleIn(tween(220, easing = EaseOut), initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(150)))
            },
            label = "screen",
        ) { idle ->
            if (idle) SetupScreen(state.config) else TimerScreen(state)
        }
    }
}

// ---------------------------------------------------------------- Réglages

@Composable
private fun SetupScreen(config: TimerConfig) {
    val context = LocalContext.current
    fun set(c: TimerConfig) = TimerEngine.setConfig(context, c)

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text("Minuteur", color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text(
            "Total ${formatSec(config.totalSec.toLong())}",
            color = TextSecondary,
            fontSize = 16.sp,
            style = Tabular,
        )

        Spacer(Modifier.weight(1f))

        Stepper(
            label = "Séries",
            value = "${config.sets}",
            onMinus = { set(config.copy(sets = (config.sets - 1).coerceAtLeast(1))) },
            onPlus = { set(config.copy(sets = (config.sets + 1).coerceAtMost(30))) },
        )
        Spacer(Modifier.height(12.dp))
        Stepper(
            label = "Travail",
            value = formatSec(config.workSec.toLong()),
            accent = Work,
            onMinus = { set(config.copy(workSec = stepDown(config.workSec, min = 5))) },
            onPlus = { set(config.copy(workSec = stepUp(config.workSec))) },
        )
        Spacer(Modifier.height(12.dp))
        Stepper(
            label = "Repos",
            value = formatSec(config.restSec.toLong()),
            accent = Rest,
            onMinus = { set(config.copy(restSec = stepDown(config.restSec, min = 0))) },
            onPlus = { set(config.copy(restSec = stepUp(config.restSec))) },
        )

        Spacer(Modifier.weight(1f))

        NowBarHint()
        PillButton(
            text = "Démarrer",
            container = Work,
            content = Bg,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            onClick = { TimerEngine.start(context) },
        )
    }
}

/** Pas de 5 s sous la minute, 15 s au-delà. */
private fun stepUp(sec: Int) = (sec + if (sec < 60) 5 else 15).coerceAtMost(60 * 60)
private fun stepDown(sec: Int, min: Int) = (sec - if (sec <= 60) 5 else 15).coerceAtLeast(min)

@Composable
private fun Stepper(
    label: String,
    value: String,
    accent: Color = TextPrimary,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Surface)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton("−", onClick = onMinus)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label.uppercase(), color = TextSecondary, fontSize = 12.sp, letterSpacing = 1.5.sp)
            Text(value, color = accent, fontSize = 40.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
        }
        RoundButton("+", onClick = onPlus)
    }
}

/** Petit rappel quand Android bloque l'affichage live (Now Bar / chip). */
@Composable
private fun NowBarHint() {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < 36 || LiveNotifier.canPostPromoted(context)) return
    Text(
        "Affichage live désactivé · Activer",
        color = TextSecondary,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .pressable {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            },
    )
}

// ---------------------------------------------------------------- Minuteur

@Composable
private fun TimerScreen(s: TimerState) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Horloge d'affichage, calée sur les frames pour un anneau fluide.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.status) {
        while (s.status == Status.RUNNING) {
            now = System.currentTimeMillis()
            delay(16)
        }
        now = System.currentTimeMillis()
    }

    // Garde l'écran allumé pendant la séance.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { TimerEngine.stop(context) }

    val done = s.status == Status.DONE
    val accent = when {
        done -> TextPrimary
        s.phase == Phase.REST -> Rest
        else -> Work
    }
    val accentAnimated by animateColorAsState(accent, tween(400, easing = EaseOut), label = "accent")
    val remaining = s.remainingMs(now)
    val fraction = if (done) 1f else (remaining.toFloat() / s.phaseDurationMs).coerceIn(0f, 1f)

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (done) "Terminé" else "Série ${s.set} / ${s.config.sets}",
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                style = Tabular,
                modifier = Modifier.weight(1f),
            )
            // Maintenir pour arrêter : évite un arrêt accidentel en pleine série.
            Text(
                "Maintenir pour arrêter",
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Surface)
                    .pressable(onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        TimerEngine.stop(context)
                    }) {}
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        Box(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Ring(fraction, accentAnimated)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        done -> "BRAVO"
                        s.phase == Phase.REST -> "REPOS"
                        else -> "TRAVAIL"
                    },
                    color = accentAnimated,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                )
                Text(
                    if (done) formatSec(s.config.totalSec.toLong()) else formatRemaining(remaining),
                    color = TextPrimary,
                    fontSize = 88.sp,
                    fontWeight = FontWeight.Light,
                    style = Tabular,
                )
                if (s.status == Status.PAUSED) {
                    Text("En pause", color = TextSecondary, fontSize = 16.sp)
                }
            }
        }

        if (done) {
            PillButton(
                text = "Recommencer",
                container = Work,
                content = Bg,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                onClick = { TimerEngine.start(context) },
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
        }
    }
}

/** Anneau de progression : se vide au rythme du temps restant (mouvement constant → linéaire). */
@Composable
private fun BoxScope.Ring(fraction: Float, color: Color) {
    Canvas(
        Modifier
            .fillMaxWidth(0.86f)
            .aspectRatio(1f)
            .align(Alignment.Center)
    ) {
        val stroke = 10.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = Surface,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(stroke),
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * fraction,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

// ---------------------------------------------------------------- Composants

@Composable
private fun PillButton(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = content, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RoundButton(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .pressable(onClick = onClick)
            .clip(CircleShape)
            .background(SurfacePressed),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Retour d'appui : léger rétrécissement (0.96) dès le contact, 120 ms ease-out,
 * sans ripple. Le bouton « répond » sous le doigt.
 */
@Composable
private fun Modifier.pressable(onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(120, easing = EaseOut),
        label = "press",
    )
    return this
        .scale(scale)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            onLongClick = onLongClick,
            onClick = onClick,
        )
}
