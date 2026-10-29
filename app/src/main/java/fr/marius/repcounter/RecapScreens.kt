package fr.marius.repcounter

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Schéma du corps dessiné

/**
 * Tracés MuscleMap (licence MIT, assets/body.json) : face et dos. Lus une fois, gardés en
 * mémoire. Sert au récap, où tous les muscles de la séance s'allument ensemble.
 */
private object BodyPaths {
    class Shape(val group: String?, val path: Path)

    private var cache: Pair<List<Shape>, List<Shape>>? = null

    fun load(context: Context): Pair<List<Shape>, List<Shape>> = cache ?: run {
        val o = JSONObject(context.assets.open("body.json").bufferedReader().use { it.readText() })
        fun view(name: String): List<Shape> {
            val v = o.getJSONObject(name)
            val outline = v.getJSONArray("outline")
            val muscles = v.getJSONArray("muscles")
            return (0 until outline.length()).map { Shape(null, parse(outline.getString(it))) } +
                (0 until muscles.length()).map {
                    val m = muscles.getJSONObject(it)
                    Shape(m.getString("g"), parse(m.getString("d")))
                }
        }
        (view("front") to view("back")).also { cache = it }
    }

    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()
}

/** Corps de face et de dos ; les muscles de [groups] en rouge, les autres en gris. */
@Composable
fun BodyDiagram(groups: Set<String>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (front, back) = remember { BodyPaths.load(context) }
    val red = Color(0xFFFF3B30)
    val idle = Color(0xFF3A3E45)
    val line = TextPrimary
    // Cadre des deux silhouettes dans le repère MuscleMap (1024 × 1536 par vue).
    Canvas(modifier.aspectRatio(1240f / 1480f)) {
        val k = size.width / 1240f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            translate(-205f, -40f) {
                listOf(front to 0f, back to 624f).forEach { (shapes, dx) ->
                    translate(dx, 0f) {
                        shapes.forEach { s ->
                            val fill = when {
                                s.group == null -> Color(0xFF2A2D33)
                                s.group in groups -> red
                                else -> idle
                            }
                            drawPath(s.path, fill)
                            drawPath(s.path, line, style = Stroke(width = if (s.group == null) 7f else 4f, join = StrokeJoin.Round))
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Poids

/** Pastille de poids d'un exo (« 40 kg », ou « + Poids » s'il n'en a pas). */
@Composable
fun WeightChip(exerciseId: String, onClick: (() -> Unit)?) {
    val weights by WeightStore.weights.collectAsState()
    val settings by AppSettings.state.collectAsState()
    val kg = weights[exerciseId]
    Text(
        kg?.let { formatWeight(it, settings.weightUnit) } ?: "+ Poids",
        color = if (kg != null) TextPrimary else TextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        style = Tabular,
        maxLines = 1,
        modifier = Modifier
            .then(if (onClick != null) Modifier.pressable(onClick) else Modifier)
            .clip(RoundedCornerShape(50))
            .background(SurfaceHigh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/**
 * Réglage du poids d'un exo : − / + (2,5 kg ou 5 lbs, en continu si on maintient), unité
 * kg / lbs, et « Sans poids ». Enregistré tout de suite, gardé pour les prochaines fois.
 */
@Composable
fun WeightEditor(exerciseId: String) {
    val context = LocalContext.current
    val weights by WeightStore.weights.collectAsState()
    val settings by AppSettings.state.collectAsState()
    val unit = settings.weightUnit
    val kg = weights[exerciseId]

    // Les pas se font dans l'unité affichée, pour tomber sur des valeurs rondes.
    fun shift(steps: Int) {
        val factor = if (unit == WeightUnit.KG) 1.0 else 2.20462
        val step = if (unit == WeightUnit.KG) 2.5 else 5.0
        val shown = (kg ?: 0.0) * factor
        val next = ((shown / step).roundToInt() + steps) * step
        WeightStore.set(context, exerciseId, if (next <= 0.0) null else next / factor)
    }

    Text("POIDS", color = TextSecondary, fontSize = 12.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    Stepper(
        label = "Charge",
        value = kg?.let { formatWeight(it, unit) } ?: "Sans poids",
        onMinus = { if (kg != null) shift(-1) },
        onPlus = { shift(+1) },
    )
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        WeightUnit.entries.forEach { u ->
            val active = u == unit
            val bg by animateColorAsState(if (active) Work else SurfaceHigh, tween(150, easing = EaseOut), label = "unit")
            Text(
                u.label,
                color = if (active) Bg else TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .pressable { AppSettings.update(context) { it.copy(weightUnit = u) } }
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (kg != null) {
            Text(
                "Sans poids",
                color = TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.pressable { WeightStore.set(context, exerciseId, null) }.padding(10.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- Récap

private val dateFormat = SimpleDateFormat("EEEE d MMMM · HH:mm", Locale.FRENCH)
private val shortDay = SimpleDateFormat("d", Locale.FRENCH)
private val shortMonth = SimpleDateFormat("MMM", Locale.FRENCH)

fun formatDate(ms: Long): String = dateFormat.format(Date(ms)).replaceFirstChar { it.uppercase() }

/** « 1 h 05 » au-delà d'une heure, sinon « 52 min ». */
fun formatDuration(min: Int): String = if (min >= 60) "${min / 60} h %02d".format(min % 60) else "$min min"

/**
 * Récap d'une séance : chiffres clés, schéma du corps avec tous les muscles travaillés,
 * puis la liste des exos avec leur poids. Le même écran sert à la fin de séance et dans
 * l'historique.
 */
@Composable
fun RecapView(
    entry: HistoryEntry,
    justFinished: Boolean,
    onClose: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val settings by AppSettings.state.collectAsState()
    val groups = remember(entry.id) { entry.groups }
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 640.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(R.drawable.ic_close, Surface, TextPrimary, description = "Fermer", onClick = onClose)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            if (justFinished) "SÉANCE TERMINÉE" else "RÉCAP",
            color = Work,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            entry.workoutName.ifBlank { "Séance" },
            color = TextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(formatDate(entry.startedAt), color = TextSecondary, fontSize = 15.sp)

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Durée", formatDuration(entry.durationMin), Modifier.weight(1f))
            Stat("Exos", "${entry.exercises.size}", Modifier.weight(1f))
            Stat("Séries", "${entry.totalSets}", Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Surface)
                .padding(16.dp),
        ) {
            Text("MUSCLES TRAVAILLÉS", color = TextSecondary, fontSize = 12.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(12.dp))
            BodyDiagram(groups, Modifier.fillMaxWidth(0.8f).align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                groups.map { MuscleGroups.label(it) }.distinct().forEach { label ->
                    Text(
                        label,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x33FF3B30))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("EXOS", color = TextSecondary, fontSize = 12.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        entry.exercises.forEach { x ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val art = exerciseArt[x.exerciseId]
                if (art != null) {
                    Icon(painterResource(art), contentDescription = null, tint = TextPrimary, modifier = Modifier.size(44.dp))
                } else {
                    Image(painterResource(bodyFor(x.exerciseId)), contentDescription = null, modifier = Modifier.size(44.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(x.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${x.sets} × ${formatSec(x.workSec.toLong())}",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        style = Tabular,
                    )
                }
                if (x.weightKg != null) {
                    Text(
                        formatWeight(x.weightKg, settings.weightUnit),
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = Tabular,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        if (justFinished) {
            PillButton(
                text = "Terminer",
                container = Work,
                content = Bg,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                onClick = onClose,
            )
        }
        if (onDelete != null) {
            Text(
                if (confirmDelete) "Toucher encore pour supprimer" else "Supprimer de l'historique",
                color = Danger,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable { if (confirmDelete) onDelete() else confirmDelete = true }
                    .padding(12.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label.uppercase(), color = TextSecondary, fontSize = 11.sp, letterSpacing = 1.2.sp, maxLines = 1)
        Text(value, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = Tabular, maxLines = 1)
    }
}

// ---------------------------------------------------------------- Historique

/** Historique des séances, la plus récente en haut ; une séance touchée ouvre son récap. */
@Composable
fun HistoryScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val entries by HistoryStore.entries.collectAsState()
    var selected by remember { mutableStateOf<HistoryEntry?>(null) }
    BackHandler(enabled = selected != null) { selected = null }

    AnimatedContent(
        targetState = selected,
        transitionSpec = { fadeIn(tween(180, easing = EaseOut)).togetherWith(fadeOut(tween(100))) },
        label = "history",
    ) { entry ->
        if (entry != null) {
            RecapView(
                entry,
                justFinished = false,
                onClose = { selected = null },
                onDelete = {
                    HistoryStore.delete(context, entry.id)
                    selected = null
                },
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Bg)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 640.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleIconButton(R.drawable.ic_close, Surface, TextPrimary, description = "Fermer", onClick = onClose)
                }
                Spacer(Modifier.height(20.dp))
                ScreenTitle("Historique", if (entries.isEmpty()) null else "${entries.size} séance${if (entries.size > 1) "s" else ""}")
                Spacer(Modifier.height(16.dp))
                if (entries.isEmpty()) {
                    Text(
                        "Aucune séance terminée pour l'instant. À la fin d'une séance, son récap arrive ici.",
                        color = TextSecondary,
                        fontSize = 15.sp,
                    )
                }
                entries.forEach { e ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .pressable { selected = e }
                            .clip(RoundedCornerShape(22.dp))
                            .background(Surface)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Date en pavé : le jour en gros, le mois dessous.
                        Column(
                            Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(SurfaceHigh),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(shortDay.format(Date(e.startedAt)), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = Tabular)
                            Text(shortMonth.format(Date(e.startedAt)).trimEnd('.'), color = TextSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.workoutName.ifBlank { "Séance" }, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatDuration(e.durationMin)} · ${e.exercises.size} exo${if (e.exercises.size > 1) "s" else ""}",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                style = Tabular,
                            )
                        }
                        Box(Modifier.size(width = 48.dp, height = 56.dp), contentAlignment = Alignment.Center) {
                            BodyDiagram(e.groups, Modifier.height(56.dp))
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
