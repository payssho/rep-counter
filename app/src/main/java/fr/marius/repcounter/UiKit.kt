package fr.marius.repcounter

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Tokens

val Bg = Color(0xFF0B0C0E)
val Surface = Color(0xFF17191C)
val SurfaceHigh = Color(0xFF22252A)
val TextPrimary = Color(0xFFF4F5F6)
val TextSecondary = Color(0xFF8B9096)
val Work = Color(LiveNotifier.WORK_COLOR)
val Rest = Color(LiveNotifier.REST_COLOR)
val Prep = Color(LiveNotifier.PREP_COLOR)
val Danger = Color(0xFFFF4D4D)

fun phaseColor(phase: Phase) = Color(LiveNotifier.phaseColor(phase))

/**
 * Courbes de la maison (skills design) :
 * - EaseOut : entrées, retours d'appui — réponse immédiate, arrivée douce.
 * - EaseInOut : ce qui se déplace à l'écran (indicateur d'onglet).
 * - EaseDrawer : feuilles qui montent du bas.
 * Les durées restent sous 300 ms pour l'interface. Compose applique automatiquement
 * l'échelle d'animation du système (animations réduites / désactivées).
 */
val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
val EaseDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Chiffres à chasse fixe : le temps ne « danse » pas quand il défile. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

// ---------------------------------------------------------------- Interactions

/** Retour d'appui : 0.97 dès le contact, 120 ms ease-out, sans ripple. */
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120, easing = EaseOut), label = "press")
    return this
        .scale(scale)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

/**
 * Appui avec répétition : un pas au contact, puis en continu si on maintient
 * (400 ms d'attente, puis toutes les 70 ms) — pratique pour aller de 0:30 à 2:30.
 */
@Composable
fun Modifier.repeatingPress(onStep: () -> Unit): Modifier {
    val step by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(120, easing = EaseOut), label = "press")
    return this
        .scale(scale)
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                pressed = true
                step()
                val job = scope.launch {
                    delay(400)
                    while (true) {
                        step()
                        delay(70)
                    }
                }
                tryAwaitRelease()
                job.cancel()
                pressed = false
            })
        }
}

// ---------------------------------------------------------------- Composants

@Composable
fun PillButton(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .pressable(onClick)
            .clip(RoundedCornerShape(50))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = content, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CircleIconButton(
    icon: Int,
    container: Color,
    content: Color,
    size: Int = 48,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size.dp)
            .pressable(onClick)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = content, modifier = Modifier.size((size / 2).dp))
    }
}

/** Ligne de réglage : − valeur +, avec répétition quand on maintient. */
@Composable
fun Stepper(
    label: String,
    value: String,
    accent: Color = TextPrimary,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    // En paysage la hauteur manque : même réglage, en plus compact (boutons ≥ 48 dp).
    val compact = isLandscape()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 24.dp else 28.dp))
            .background(Surface)
            .padding(if (compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", if (compact) 48 else 56, onMinus)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label.uppercase(),
                    color = TextSecondary,
                    fontSize = if (compact) 11.sp else 12.sp,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                trailing?.invoke()
            }
            Text(value, color = accent, fontSize = if (compact) 28.sp else 38.sp, fontWeight = FontWeight.SemiBold, style = Tabular)
        }
        StepButton("+", if (compact) 48 else 56, onPlus)
    }
}

/** Téléphone tenu en paysage (plus large que haut). */
@Composable
fun isLandscape(): Boolean {
    val c = LocalConfiguration.current
    return c.screenWidthDp > c.screenHeightDp
}

@Composable
private fun StepButton(symbol: String, size: Int, onStep: () -> Unit) {
    Box(
        Modifier
            .size(size.dp)
            .repeatingPress(onStep)
            .clip(CircleShape)
            .background(SurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Medium)
    }
}

/** Pas de 5 s sous la minute, 15 s au-delà. */
fun stepUp(sec: Int) = (sec + if (sec < 60) 5 else 15).coerceAtMost(60 * 60)
fun stepDown(sec: Int, min: Int) = (sec - if (sec <= 60) 5 else 15).coerceAtLeast(min)

/** « Prépa 0:10 · 3 × 0:45 · repos 1:00 · suivant 1:00 » */
fun TimerConfig.summary(): String = buildList {
    if (prepSec > 0) add("prépa ${formatSec(prepSec.toLong())}")
    add("$sets × ${formatSec(workSec.toLong())}")
    if (restSec > 0) add("repos ${formatSec(restSec.toLong())}")
    if (transitionSec > 0) add("suivant ${formatSec(transitionSec.toLong())}")
}.joinToString(" · ").replaceFirstChar { it.uppercase() }
