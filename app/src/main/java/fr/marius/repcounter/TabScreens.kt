package fr.marius.repcounter

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.unit.Dp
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Onglet Minuteur

@Composable
fun QuickScreen() {
    val context = LocalContext.current
    val config by TimerEngine.quick.collectAsState()
    fun set(c: TimerConfig) = TimerEngine.setQuick(context, c)

    val steppers: @Composable (gap: Dp) -> Unit = { gap ->
        Stepper(
            label = "Séries",
            value = "${config.sets}",
            onMinus = { set(config.copy(sets = (config.sets - 1).coerceAtLeast(1))) },
            onPlus = { set(config.copy(sets = (config.sets + 1).coerceAtMost(30))) },
        )
        Spacer(Modifier.height(gap))
        Stepper(
            label = "Travail",
            value = formatSec(config.workSec.toLong()),
            accent = Work,
            onMinus = { set(config.copy(workSec = stepDown(config.workSec, min = 5))) },
            onPlus = { set(config.copy(workSec = stepUp(config.workSec))) },
        )
        Spacer(Modifier.height(gap))
        Stepper(
            label = "Repos",
            value = formatSec(config.restSec.toLong()),
            accent = Rest,
            onMinus = { set(config.copy(restSec = stepDown(config.restSec, min = 0))) },
            onPlus = { set(config.copy(restSec = stepUp(config.restSec))) },
        )
    }
    val start: @Composable (Modifier) -> Unit = { m ->
        PillButton(
            text = "Démarrer",
            container = Work,
            content = Bg,
            modifier = m.height(64.dp),
            onClick = { TimerEngine.start(context, config) },
        )
    }

    if (isLandscape()) {
        // Paysage : titre et Démarrer à gauche (sous le pouce), réglages à droite.
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
            Column(Modifier.weight(0.42f).fillMaxHeight()) {
                ScreenTitle("Minuteur", "Total ${formatSec(config.totalSec.toLong())}")
                Spacer(Modifier.weight(1f))
                start(Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(24.dp))
            Column(
                Modifier.weight(0.58f).fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
            ) { steppers(8.dp) }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            ScreenTitle("Minuteur", "Total ${formatSec(config.totalSec.toLong())}")
            Spacer(Modifier.weight(1f))
            steppers(12.dp)
            Spacer(Modifier.weight(1f))
            start(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column {
        Text(title, color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = TextSecondary, fontSize = 16.sp, style = Tabular)
    }
}

/** Ouvre la première page de réglages qui existe sur l'appareil (jamais de plantage). */
fun openLiveSettings(context: android.content.Context, samsung: Boolean) {
    val pkg = context.packageName
    val candidates = buildList {
        if (samsung) add(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        add(
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg)
        )
        add(
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg)
        )
    }
    for (intent in candidates) {
        if (runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

// ---------------------------------------------------------------- Onglet Presets

@Composable
fun PresetsScreen(onEdit: (Preset) -> Unit) {
    val context = LocalContext.current
    val presets by PresetStore.presets.collectAsState()
    val defaultId by PresetStore.defaultId.collectAsState()

    // Une colonne en portrait, deux (ou plus) côte à côte en paysage.
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 280.dp),
        contentPadding = PaddingValues(24.dp, 16.dp, 24.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenTitle("Presets") }
                CircleIconButton(
                    icon = R.drawable.ic_add,
                    container = Surface,
                    content = TextPrimary,
                    description = "Nouveau preset",
                ) { onEdit(Preset(config = TimerConfig(name = ""))) }
            }
        }
        if (presets.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Aucun preset. Touche + pour en créer un.",
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 32.dp),
                )
            }
        }
        items(presets, key = { it.id }) { preset ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .pressable { onEdit(preset) }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface)
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    if (preset.id == defaultId) {
                        Text("DÉFAUT DES SÉANCES", color = Work, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        preset.config.name.ifBlank { "Sans nom" },
                        color = TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(preset.config.summary(), color = TextSecondary, fontSize = 14.sp, style = Tabular)
                }
                CircleIconButton(
                    icon = R.drawable.ic_play,
                    container = Work,
                    content = Bg,
                    size = 52,
                    description = "Démarrer",
                ) { TimerEngine.start(context, preset.config) }
            }
        }
    }
}

/** Création / modification d'un preset (feuille plein écran). */
@Composable
fun PresetEditor(initial: Preset, isNew: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var c by remember(initial.id) { mutableStateOf(initial.config) }
    var isDefault by remember(initial.id) { mutableStateOf(PresetStore.defaultId.value == initial.id) }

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
                        PresetStore.upsert(context, initial.copy(config = c.copy(name = c.name.trim())))
                        if (isDefault) PresetStore.setDefault(context, initial.id)
                        else if (PresetStore.defaultId.value == initial.id) PresetStore.setDefault(context, null)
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
            value = c.name,
            onValueChange = { c = c.copy(name = it.take(40)) },
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold),
            cursorBrush = SolidColor(Work),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box {
                    if (c.name.isEmpty()) {
                        Text("Nom du preset", color = TextSecondary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Total ${formatSec(c.totalSec.toLong())}", color = TextSecondary, fontSize = 16.sp, style = Tabular)
    }
    val steps: @Composable () -> Unit = {
        Stepper(
            label = "Séries",
            value = "${c.sets}",
            onMinus = { c = c.copy(sets = (c.sets - 1).coerceAtLeast(1)) },
            onPlus = { c = c.copy(sets = (c.sets + 1).coerceAtMost(30)) },
        )

        // Préparation : un petit « + » au-dessus de Travail.
        OptionalStep(
            enabled = c.prepSec > 0,
            addLabel = "Préparation",
            label = "Préparation",
            sec = c.prepSec,
            min = 5,
            onChange = { c = c.copy(prepSec = it) },
            defaultSec = 10,
        )

        Stepper(
            label = "Travail",
            value = formatSec(c.workSec.toLong()),
            accent = Work,
            onMinus = { c = c.copy(workSec = stepDown(c.workSec, min = 5)) },
            onPlus = { c = c.copy(workSec = stepUp(c.workSec)) },
        )
        Spacer(Modifier.height(12.dp))
        Stepper(
            label = "Repos",
            value = formatSec(c.restSec.toLong()),
            accent = Rest,
            onMinus = { c = c.copy(restSec = stepDown(c.restSec, min = 0)) },
            onPlus = { c = c.copy(restSec = stepUp(c.restSec)) },
        )

        // Temps avant l'exercice suivant : se lance après la dernière série.
        OptionalStep(
            enabled = c.transitionSec > 0,
            addLabel = "Temps avant l'exo suivant",
            label = "Exo suivant",
            sec = c.transitionSec,
            min = 5,
            onChange = { c = c.copy(transitionSec = it) },
            defaultSec = 60,
        )
        Spacer(Modifier.height(12.dp))
        DefaultForSessions(isDefault) { isDefault = !isDefault }
    }
    val deleteBlock: @Composable () -> Unit = {
        if (!isNew) {
            Spacer(Modifier.height(32.dp))
            Text(
                "Supprimer ce preset",
                color = Danger,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable {
                        PresetStore.delete(context, initial.id)
                        onClose()
                    }
                    .padding(12.dp),
            )
        }
    }

    if (isLandscape()) {
        // Paysage : nom et actions à gauche, réglages à droite (chaque colonne défile seule).
        Row(Modifier.fillMaxSize().background(Bg).padding(horizontal = 24.dp, vertical = 12.dp)) {
            Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                head()
                nameBlock()
                deleteBlock()
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                steps()
                Spacer(Modifier.height(12.dp))
            }
        }
    } else {
        Column(
            Modifier
                .fillMaxSize()
                .background(Bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            head()
            nameBlock()
            Spacer(Modifier.height(20.dp))
            steps()
            deleteBlock()
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Étape facultative : un petit bouton « + » qui, une fois touché, déplie un réglage
 * (avec un × pour l'enlever). Dépliage 200 ms ease-out : un changement d'état, pas une déco.
 */
@Composable
private fun OptionalStep(
    enabled: Boolean,
    addLabel: String,
    label: String,
    sec: Int,
    min: Int,
    defaultSec: Int,
    onChange: (Int) -> Unit,
) {
    AnimatedVisibility(
        visible = !enabled,
        enter = fadeIn(tween(200, easing = EaseOut)) + expandVertically(tween(200, easing = EaseOut)),
        exit = fadeOut(tween(120)) + shrinkVertically(tween(200, easing = EaseOut)),
    ) {
        Row(
            // Zone touchable de 48 dp de haut (la marge fait partie du bouton).
            Modifier
                .pressable { onChange(defaultSec) }
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(Surface)
                .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Prep),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Bg, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(addLabel, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
    AnimatedVisibility(
        visible = enabled,
        enter = fadeIn(tween(200, easing = EaseOut)) + expandVertically(tween(200, easing = EaseOut)),
        exit = fadeOut(tween(120)) + shrinkVertically(tween(200, easing = EaseOut)),
    ) {
        Column {
            Spacer(Modifier.height(12.dp))
            Stepper(
                label = label,
                value = formatSec(sec.toLong()),
                accent = Prep,
                onMinus = { onChange(stepDown(sec, min = min)) },
                onPlus = { onChange(stepUp(sec)) },
                trailing = {
                    Spacer(Modifier.width(2.dp))
                    // Rond de 22 dp dessiné, zone touchable de 36 dp autour (sans grandir le réglage).
                    Box(
                        Modifier
                            .size(36.dp)
                            .pressable { onChange(0) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape).background(SurfaceHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_close),
                                contentDescription = "Retirer",
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** « Chrono par défaut des séances » : coché, les exos sans preset choisi prennent ce chrono. */
@Composable
private fun DefaultForSessions(checked: Boolean, onToggle: () -> Unit) {
    val circle by androidx.compose.animation.animateColorAsState(
        if (checked) Work else SurfaceHigh, tween(150, easing = EaseOut), label = "default",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(onToggle)
            .clip(RoundedCornerShape(24.dp))
            .background(Surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Chrono par défaut des séances", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("Pour les exos à qui tu n'as pas choisi de preset", color = TextSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(28.dp).clip(CircleShape).background(circle), contentAlignment = Alignment.Center) {
            if (checked) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Bg, modifier = Modifier.size(18.dp))
        }
    }
}
