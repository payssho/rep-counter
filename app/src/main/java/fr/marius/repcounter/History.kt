package fr.marius.repcounter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Poids

enum class WeightUnit(val label: String) { KG("kg"), LBS("lbs") }

private const val LBS_PER_KG = 2.20462

/** Pas d'un appui sur − / + : 2,5 kg (les petits disques), 5 lbs. */
fun weightStepKg(unit: WeightUnit): Double = if (unit == WeightUnit.KG) 2.5 else 5 / LBS_PER_KG

/** « 42,5 kg » ou « 95 lbs ». Gardé en kg, affiché dans l'unité choisie. */
fun formatWeight(kg: Double, unit: WeightUnit): String = when (unit) {
    WeightUnit.KG -> {
        val v = (kg * 2).roundToInt() / 2.0
        (if (v % 1.0 == 0.0) "${v.toInt()}" else "%.1f".format(v).replace('.', ',')) + " kg"
    }
    WeightUnit.LBS -> "${(kg * LBS_PER_KG).roundToInt()} lbs"
}

/** Poids de chaque exo (le dernier utilisé), en kg. Modifiable à tout moment. */
object WeightStore {
    private const val PREFS = "weights_v1"

    private val _weights = MutableStateFlow<Map<String, Double>>(emptyMap())
    val weights: StateFlow<Map<String, Double>> = _weights
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("weights", null)
        _weights.value = raw?.let {
            runCatching {
                val o = JSONObject(it)
                o.keys().asSequence().associateWith { k -> o.getDouble(k) }
            }.getOrNull()
        } ?: emptyMap()
        loaded = true
    }

    fun get(exerciseId: String): Double? = _weights.value[exerciseId]

    /** [kg] null = sans poids (poids du corps). */
    fun set(context: Context, exerciseId: String, kg: Double?) {
        ensureLoaded(context)
        val m = _weights.value.toMutableMap()
        if (kg == null || kg <= 0.0) m.remove(exerciseId) else m[exerciseId] = kg.coerceAtMost(500.0)
        _weights.value = m
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("weights", o.toString()).apply()
    }
}

// ---------------------------------------------------------------- Historique

data class HistoryExercise(
    val exerciseId: String,
    val name: String,
    val sets: Int,
    val workSec: Int,
    val weightKg: Double?,
)

/** Une séance faite : quand, combien de temps, quels exos et avec quel poids. */
data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val workoutName: String,
    val startedAt: Long,
    val endedAt: Long,
    val exercises: List<HistoryExercise>,
) {
    val durationMin get() = ((endedAt - startedAt) / 60_000).toInt().coerceAtLeast(1)
    val totalSets get() = exercises.sumOf { it.sets }
    /** Tous les muscles travaillés (groupes MuscleMap), pour le schéma et les pastilles. */
    val groups: Set<String> get() = exercises.flatMap { MuscleGroups.forExercise(it.exerciseId) }.toSet()
}

object HistoryStore {
    private const val PREFS = "history_v1"

    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    /** Plus récentes en premier. */
    val entries: StateFlow<List<HistoryEntry>> = _entries

    /** Récap à afficher en fin de séance (null quand il a été fermé). */
    private val _pendingRecap = MutableStateFlow<HistoryEntry?>(null)
    val pendingRecap: StateFlow<HistoryEntry?> = _pendingRecap

    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _entries.value = p.getString("entries", null)?.let { runCatching { parse(it) }.getOrNull() } ?: emptyList()
        val pending = p.getString("pending", null)
        _pendingRecap.value = _entries.value.firstOrNull { it.id == pending }
        loaded = true
    }

    /** Fin de séance : enregistre ce qui a été fait et prépare le récap. Rien si aucun exo fait. */
    fun record(context: Context, run: WorkoutRun, endedAt: Long) {
        ensureLoaded(context)
        WeightStore.ensureLoaded(context)
        PresetStore.ensureLoaded(context)
        WorkoutStore.ensureLoaded(context)
        if (run.done.isEmpty()) return
        val entry = HistoryEntry(
            workoutName = run.name,
            startedAt = run.startedAt,
            endedAt = endedAt.coerceAtLeast(run.startedAt),
            exercises = run.done.map { item ->
                val cfg = WorkoutStore.configFor(item)
                HistoryExercise(
                    exerciseId = item.exerciseId,
                    name = WorkoutStore.exercise(item.exerciseId)?.name ?: cfg.name,
                    sets = cfg.sets,
                    workSec = cfg.workSec,
                    weightKg = WeightStore.get(item.exerciseId),
                )
            },
        )
        _entries.value = listOf(entry) + _entries.value
        _pendingRecap.value = entry
        save(context)
    }

    fun dismissRecap(context: Context) {
        _pendingRecap.value = null
        save(context)
    }

    fun delete(context: Context, id: String) {
        ensureLoaded(context)
        _entries.value = _entries.value.filterNot { it.id == id }
        if (_pendingRecap.value?.id == id) _pendingRecap.value = null
        save(context)
    }

    private fun save(context: Context) {
        val a = JSONArray()
        _entries.value.forEach { e ->
            val ex = JSONArray()
            e.exercises.forEach {
                ex.put(
                    JSONObject().put("ex", it.exerciseId).put("name", it.name).put("sets", it.sets)
                        .put("work", it.workSec).put("kg", it.weightKg ?: -1.0)
                )
            }
            a.put(
                JSONObject().put("id", e.id).put("name", e.workoutName)
                    .put("start", e.startedAt).put("end", e.endedAt).put("exercises", ex)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("entries", a.toString())
            .putString("pending", _pendingRecap.value?.id)
            .apply()
    }

    private fun parse(raw: String): List<HistoryEntry> {
        val a = JSONArray(raw)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val ex = o.getJSONArray("exercises")
            HistoryEntry(
                id = o.getString("id"),
                workoutName = o.optString("name"),
                startedAt = o.getLong("start"),
                endedAt = o.getLong("end"),
                exercises = (0 until ex.length()).map { j ->
                    val x = ex.getJSONObject(j)
                    HistoryExercise(
                        exerciseId = x.getString("ex"),
                        name = x.optString("name"),
                        sets = x.optInt("sets"),
                        workSec = x.optInt("work"),
                        weightKg = x.optDouble("kg", -1.0).takeIf { it > 0 },
                    )
                },
            )
        }
    }
}
