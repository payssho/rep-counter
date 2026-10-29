package fr.marius.repcounter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// ---------------------------------------------------------------- Exercices

enum class Muscle(val label: String) {
    PECS("Pecs"), DOS("Dos"), EPAULES("Épaules"), BICEPS("Biceps"), TRICEPS("Triceps"),
    JAMBES("Jambes"), ABDOS("Abdos"), CARDIO("Cardio");

    companion object {
        /** « BRAS » (première V2) est devenu Biceps. */
        fun parse(name: String?): Muscle =
            if (name == "BRAS") BICEPS else entries.firstOrNull { it.name == name } ?: PECS
    }
}

/**
 * Un exercice de la bibliothèque : un nom et un muscle (son logo), sans temps. Le chrono vient
 * des presets (le chrono par défaut des séances, ou un autre choisi dans la séance).
 * [alternatives] : remplaçants proposés quand la machine est prise.
 */
data class Exercise(
    val id: String,
    val name: String,
    val muscle: Muscle,
    val alternatives: List<String> = emptyList(),
    val custom: Boolean = false,
)

/** Exercices et machines qu'on trouve dans une salle classique (Basic-Fit, Fitness Park…). */
object ExerciseLibrary {
    private fun ex(id: String, name: String, m: Muscle, vararg alt: String) =
        Exercise(id, name, m, alt.toList())

    val builtIn: List<Exercise> = listOf(
        // Pecs
        ex("dc_barre", "Développé couché barre", Muscle.PECS, "dc_machine", "dc_halteres", "pompes"),
        ex("dc_machine", "Développé couché machine", Muscle.PECS, "dc_barre", "dc_halteres", "pompes"),
        ex("dc_halteres", "Développé couché haltères", Muscle.PECS, "dc_barre", "dc_machine"),
        ex("di_halteres", "Développé incliné haltères", Muscle.PECS, "di_machine", "dc_halteres"),
        ex("di_machine", "Développé incliné machine", Muscle.PECS, "di_halteres", "dc_machine"),
        ex("pec_deck", "Pec deck (butterfly)", Muscle.PECS, "ecarte_poulie", "ecarte_halteres"),
        ex("ecarte_poulie", "Écarté à la poulie", Muscle.PECS, "pec_deck", "ecarte_halteres"),
        ex("ecarte_halteres", "Écarté haltères", Muscle.PECS, "pec_deck", "ecarte_poulie"),
        ex("pompes", "Pompes", Muscle.PECS, "dc_machine", "dips"),
        ex("dips", "Dips", Muscle.PECS, "pompes", "ext_triceps_poulie"),
        // Dos
        ex("tirage_vertical", "Tirage vertical (lat pulldown)", Muscle.DOS, "tractions", "tirage_vertical_machine"),
        ex("tirage_vertical_machine", "Tirage vertical machine", Muscle.DOS, "tirage_vertical", "tractions"),
        ex("tractions", "Tractions (ou assistées)", Muscle.DOS, "tirage_vertical", "tirage_vertical_machine"),
        ex("tirage_horizontal", "Tirage horizontal (rowing assis)", Muscle.DOS, "rowing_machine", "rowing_haltere"),
        ex("rowing_machine", "Rowing machine", Muscle.DOS, "tirage_horizontal", "rowing_haltere"),
        ex("rowing_haltere", "Rowing haltère", Muscle.DOS, "tirage_horizontal", "rowing_machine"),
        ex("souleve_terre", "Soulevé de terre", Muscle.DOS, "lombaires", "rowing_haltere"),
        ex("lombaires", "Extensions lombaires", Muscle.DOS, "souleve_terre"),
        // Épaules
        ex("dev_epaules_machine", "Développé épaules machine", Muscle.EPAULES, "dev_militaire", "dev_epaules_halteres"),
        ex("dev_militaire", "Développé militaire barre", Muscle.EPAULES, "dev_epaules_machine", "dev_epaules_halteres"),
        ex("dev_epaules_halteres", "Développé épaules haltères", Muscle.EPAULES, "dev_epaules_machine", "dev_militaire"),
        ex("elev_laterales", "Élévations latérales", Muscle.EPAULES, "elev_laterales_poulie", "elev_laterales_machine"),
        ex("elev_laterales_poulie", "Élévations latérales poulie", Muscle.EPAULES, "elev_laterales", "elev_laterales_machine"),
        ex("elev_laterales_machine", "Élévations latérales machine", Muscle.EPAULES, "elev_laterales", "elev_laterales_poulie"),
        ex("oiseau", "Oiseau (reverse pec deck)", Muscle.EPAULES, "face_pull"),
        ex("face_pull", "Face pull poulie", Muscle.EPAULES, "oiseau"),
        // Bras
        ex("curl_halteres", "Curl haltères", Muscle.BICEPS, "curl_barre", "curl_poulie", "curl_machine"),
        ex("curl_barre", "Curl barre", Muscle.BICEPS, "curl_halteres", "curl_poulie"),
        ex("curl_poulie", "Curl poulie", Muscle.BICEPS, "curl_halteres", "curl_machine"),
        ex("curl_machine", "Curl pupitre machine", Muscle.BICEPS, "curl_halteres", "curl_poulie"),
        ex("ext_triceps_poulie", "Extension triceps poulie", Muscle.TRICEPS, "barre_front", "ext_triceps_machine", "dips"),
        ex("barre_front", "Barre au front", Muscle.TRICEPS, "ext_triceps_poulie", "ext_triceps_machine"),
        ex("ext_triceps_machine", "Extension triceps machine", Muscle.TRICEPS, "ext_triceps_poulie", "barre_front"),
        // Jambes
        ex("squat", "Squat barre", Muscle.JAMBES, "squat_smith", "presse", "hack_squat"),
        ex("squat_smith", "Squat smith machine", Muscle.JAMBES, "squat", "presse", "hack_squat"),
        ex("presse", "Presse à cuisses", Muscle.JAMBES, "hack_squat", "squat_smith", "squat"),
        ex("hack_squat", "Hack squat", Muscle.JAMBES, "presse", "squat_smith"),
        ex("leg_extension", "Leg extension", Muscle.JAMBES, "fentes"),
        ex("leg_curl", "Leg curl", Muscle.JAMBES, "leg_curl_assis", "souleve_jambes_tendues"),
        ex("leg_curl_assis", "Leg curl assis", Muscle.JAMBES, "leg_curl", "souleve_jambes_tendues"),
        ex("souleve_jambes_tendues", "Soulevé jambes tendues", Muscle.JAMBES, "leg_curl", "leg_curl_assis"),
        ex("fentes", "Fentes haltères", Muscle.JAMBES, "leg_extension", "presse"),
        ex("hip_thrust", "Hip thrust", Muscle.JAMBES, "abducteurs", "fentes"),
        ex("abducteurs", "Abducteurs machine", Muscle.JAMBES, "hip_thrust"),
        ex("adducteurs", "Adducteurs machine", Muscle.JAMBES, "fentes"),
        ex("mollets", "Mollets machine", Muscle.JAMBES, "mollets_presse"),
        ex("mollets_presse", "Mollets à la presse", Muscle.JAMBES, "mollets"),
        // Abdos
        ex("crunch_machine", "Crunch machine", Muscle.ABDOS, "crunch_sol", "crunch_poulie"),
        ex("crunch_poulie", "Crunch à la poulie", Muscle.ABDOS, "crunch_machine", "crunch_sol"),
        ex("crunch_sol", "Crunch au sol", Muscle.ABDOS, "crunch_machine", "releve_jambes"),
        ex("releve_jambes", "Relevé de jambes", Muscle.ABDOS, "crunch_sol", "gainage"),
        ex("gainage", "Gainage (planche)", Muscle.ABDOS, "gainage_lateral", "releve_jambes"),
        ex("gainage_lateral", "Gainage latéral", Muscle.ABDOS, "gainage"),
        // Cardio
        ex("tapis", "Tapis de course", Muscle.CARDIO, "velo", "elliptique", "rameur"),
        ex("velo", "Vélo", Muscle.CARDIO, "tapis", "elliptique", "rameur"),
        ex("elliptique", "Vélo elliptique", Muscle.CARDIO, "tapis", "velo", "rameur"),
        ex("rameur", "Rameur", Muscle.CARDIO, "tapis", "velo", "elliptique"),
        ex("escalier", "Stairmaster (escalier)", Muscle.CARDIO, "tapis", "elliptique"),
    )

    /** Séances toutes prêtes, copiées dans la liste de l'utilisateur au premier lancement. */
    fun defaultWorkouts(): List<Workout> = listOf(
        Workout(name = "Pecs · Triceps", logo = Muscle.PECS, items = items("dc_barre", "di_halteres", "pec_deck", "dips", "ext_triceps_poulie")),
        Workout(name = "Dos · Biceps", logo = Muscle.DOS, items = items("tirage_vertical", "tirage_horizontal", "rowing_haltere", "curl_halteres", "curl_poulie")),
        Workout(name = "Jambes", logo = Muscle.JAMBES, items = items("squat", "presse", "leg_extension", "leg_curl", "mollets")),
        Workout(name = "Épaules · Abdos", logo = Muscle.EPAULES, items = items("dev_epaules_machine", "elev_laterales", "oiseau", "crunch_machine", "gainage")),
        Workout(name = "Full body", items = items("presse", "dc_machine", "tirage_vertical", "dev_epaules_machine", "gainage", "velo")),
    )

    private fun items(vararg ids: String) = ids.map { WorkoutItem(it) }
}

// ---------------------------------------------------------------- Séances

/** Un exercice dans une séance, avec le preset de chrono choisi (null = chrono par défaut de l'exo). */
data class WorkoutItem(
    val exerciseId: String,
    val presetId: String? = null,
)

/** [logo] : muscle affiché sur la carte de la séance ; null = corps entier. */
data class Workout(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val logo: Muscle? = null,
    val items: List<WorkoutItem> = emptyList(),
)

object WorkoutStore {
    private const val PREFS = "workouts_v1"

    private val _workouts = MutableStateFlow<List<Workout>>(emptyList())
    val workouts: StateFlow<List<Workout>> = _workouts

    private val _customExercises = MutableStateFlow<List<Exercise>>(emptyList())
    val customExercises: StateFlow<List<Exercise>> = _customExercises

    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _customExercises.value = p.getString("exercises", null)
            ?.let { runCatching { parseExercises(it) }.getOrNull() }
            ?: emptyList()
        _workouts.value = p.getString("workouts", null)
            ?.let { runCatching { parseWorkouts(it) }.getOrNull() }
            ?: ExerciseLibrary.defaultWorkouts()
        loaded = true
    }

    fun allExercises(): List<Exercise> = ExerciseLibrary.builtIn + _customExercises.value

    fun exercise(id: String): Exercise? =
        ExerciseLibrary.builtIn.firstOrNull { it.id == id } ?: _customExercises.value.firstOrNull { it.id == id }

    /**
     * Remplaçants d'un exercice : d'abord ceux de la bibliothèque, puis les autres exos du
     * même groupe musculaire (dont les exos perso).
     */
    fun alternatives(id: String): List<Exercise> {
        val e = exercise(id) ?: return emptyList()
        val curated = e.alternatives.mapNotNull { exercise(it) }
        val sameMuscle = allExercises().filter { it.muscle == e.muscle && it.id != e.id && it !in curated }
        return curated + sameMuscle
    }

    /** Chrono d'un exo dans une séance : son preset s'il en a un, sinon le chrono par défaut des séances. */
    fun configFor(item: WorkoutItem): TimerConfig {
        val e = exercise(item.exerciseId)
        val preset = item.presetId?.let { id -> PresetStore.presets.value.firstOrNull { it.id == id } }
        val base = preset?.config ?: PresetStore.sessionDefault()
        return base.copy(name = e?.name ?: base.name)
    }

    fun upsert(context: Context, workout: Workout) {
        ensureLoaded(context)
        val list = _workouts.value.toMutableList()
        val i = list.indexOfFirst { it.id == workout.id }
        if (i >= 0) list[i] = workout else list.add(workout)
        _workouts.value = list
        save(context)
    }

    fun delete(context: Context, id: String) {
        ensureLoaded(context)
        _workouts.value = _workouts.value.filterNot { it.id == id }
        save(context)
    }

    fun addCustomExercise(context: Context, name: String, muscle: Muscle): Exercise {
        ensureLoaded(context)
        val e = Exercise(
            id = "custom_" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            muscle = muscle,
            custom = true,
        )
        _customExercises.value = _customExercises.value + e
        save(context)
        return e
    }

    private fun save(context: Context) {
        val workouts = JSONArray()
        _workouts.value.forEach { w ->
            val items = JSONArray()
            w.items.forEach { items.put(JSONObject().put("ex", it.exerciseId).put("preset", it.presetId ?: "")) }
            workouts.put(JSONObject().put("id", w.id).put("name", w.name).put("logo", w.logo?.name ?: "").put("items", items))
        }
        val exercises = JSONArray()
        _customExercises.value.forEach { e ->
            exercises.put(
                JSONObject().put("id", e.id).put("name", e.name).put("muscle", e.muscle.name)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("workouts", workouts.toString())
            .putString("exercises", exercises.toString())
            .apply()
    }

    private fun parseWorkouts(raw: String): List<Workout> {
        val a = JSONArray(raw)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val items = o.getJSONArray("items")
            Workout(
                id = o.getString("id"),
                name = o.optString("name"),
                items = (0 until items.length()).map { j ->
                    val it = items.getJSONObject(j)
                    WorkoutItem(it.getString("ex"), it.optString("preset").ifBlank { null })
                },
            ).let { w ->
                // Séances enregistrées avant les logos : celui du muscle le plus présent.
                if (o.has("logo")) w.copy(logo = o.optString("logo").ifBlank { null }?.let { Muscle.parse(it) })
                else w.copy(logo = guessLogo(w.items))
            }
        }
    }

    private fun guessLogo(items: List<WorkoutItem>): Muscle? {
        val counts = items.mapNotNull { exercise(it.exerciseId)?.muscle }.groupingBy { it }.eachCount()
        val top = counts.maxByOrNull { it.value } ?: return null
        return if (top.value >= 2) top.key else null
    }

    private fun parseExercises(raw: String): List<Exercise> {
        val a = JSONArray(raw)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Exercise(
                id = o.getString("id"),
                name = o.getString("name"),
                muscle = Muscle.parse(o.optString("muscle")),
                custom = true,
            )
        }
    }
}

// ---------------------------------------------------------------- Séance en cours

/**
 * Séance lancée : les exos restants (dans l'ordre suggéré, mais on choisit librement),
 * ceux déjà faits, et celui en cours sur le minuteur.
 */
data class WorkoutRun(
    val workoutId: String,
    val name: String,
    val remaining: List<WorkoutItem>,
    val done: List<WorkoutItem> = emptyList(),
    val current: WorkoutItem? = null,
    val startedAt: Long = System.currentTimeMillis(),
) {
    val total get() = remaining.size + done.size + (if (current != null) 1 else 0)
}

object WorkoutRunStore {
    private const val PREFS = "workout_run"
    private const val STALE_MS = 4 * 60 * 60 * 1000L

    private val _run = MutableStateFlow<WorkoutRun?>(null)
    val run: StateFlow<WorkoutRun?> = _run
    private var loaded = false

    fun current(context: Context): WorkoutRun? {
        ensureLoaded(context)
        return _run.value
    }

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _run.value = p.getString("run", null)?.let { runCatching { parse(it) }.getOrNull() }
        loaded = true
        // Séance oubliée (rien touché depuis 4 h) : on la clôt, sa notification avec.
        val updatedAt = p.getLong("updatedAt", 0)
        if (_run.value != null && _run.value?.current == null &&
            System.currentTimeMillis() - updatedAt > STALE_MS
        ) {
            end(context, endedAt = updatedAt)
        }
    }

    fun start(context: Context, workout: Workout) =
        set(context, WorkoutRun(workout.id, workout.name, remaining = workout.items))

    /** Lance un exo de la séance (éventuellement remplacé par [replacementId], machine prise). */
    fun startExercise(context: Context, item: WorkoutItem, replacementId: String? = null) {
        val run = current(context) ?: return
        PresetStore.ensureLoaded(context)
        WorkoutStore.ensureLoaded(context)
        val chosen = if (replacementId != null) item.copy(exerciseId = replacementId) else item
        // Minuteur d'abord, séance ensuite : sinon l'état « arrêté » remettrait l'exo dans la liste.
        TimerEngine.start(context, WorkoutStore.configFor(chosen))
        val back = listOfNotNull(run.current)
        // Un seul exemplaire retiré : le même exo peut figurer deux fois dans une séance.
        set(context, run.copy(remaining = back + run.remaining.toMutableList().apply { remove(item) }, current = chosen))
    }

    /** « Refaire » sur l'écran de fin : le dernier exo fait repart. */
    fun redoLast(context: Context) {
        val last = current(context)?.done?.lastOrNull() ?: return
        redo(context, last)
    }

    /** Refaire un exo déjà fait (touché dans « Faits » ou « Refaire cet exo »). */
    fun redo(context: Context, item: WorkoutItem) {
        val run = current(context) ?: return
        val i = run.done.lastIndexOf(item)
        if (i < 0) return
        TimerEngine.start(context, WorkoutStore.configFor(item))
        set(context, run.copy(done = run.done.toMutableList().apply { removeAt(i) }, current = item))
    }

    /**
     * Appelé à chaque changement du minuteur (TimerEngine.sync) : chrono fini → l'exo passe
     * dans « faits » ; chrono arrêté avant la fin (app, notification) → il revient en tête
     * des exos restants.
     */
    fun onTimerState(context: Context, s: TimerState) {
        val run = current(context) ?: return
        val cur = run.current ?: return
        when (s.status) {
            Status.DONE -> set(context, run.copy(done = run.done + cur, current = null), sync = false)
            Status.IDLE -> set(context, run.copy(remaining = listOf(cur) + run.remaining, current = null), sync = false)
            else -> Unit
        }
    }

    /** Fin de séance : elle part dans l'historique (si au moins un exo a été fait) avec son récap. */
    fun end(context: Context, endedAt: Long = System.currentTimeMillis()) {
        current(context)?.let { HistoryStore.record(context, it, endedAt) }
        set(context, null)
    }

    private fun set(context: Context, run: WorkoutRun?, sync: Boolean = true) {
        _run.value = run
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (run == null) p.remove("run") else p.putString("run", toJson(run).toString())
        p.putLong("updatedAt", System.currentTimeMillis())
        p.apply()
        // Notification « choisis ton prochain exo » entre deux exos.
        if (sync) TimerEngine.sync(context.applicationContext)
    }

    private fun items(list: List<WorkoutItem>) = JSONArray().apply {
        list.forEach { put(JSONObject().put("ex", it.exerciseId).put("preset", it.presetId ?: "")) }
    }

    private fun toJson(r: WorkoutRun) = JSONObject()
        .put("workout", r.workoutId)
        .put("name", r.name)
        .put("remaining", items(r.remaining))
        .put("done", items(r.done))
        .put("current", r.current?.let { JSONObject().put("ex", it.exerciseId).put("preset", it.presetId ?: "") })
        .put("startedAt", r.startedAt)

    private fun parseItems(a: JSONArray) = (0 until a.length()).map {
        val o = a.getJSONObject(it)
        WorkoutItem(o.getString("ex"), o.optString("preset").ifBlank { null })
    }

    private fun parse(raw: String): WorkoutRun {
        val o = JSONObject(raw)
        return WorkoutRun(
            workoutId = o.getString("workout"),
            name = o.optString("name"),
            remaining = parseItems(o.getJSONArray("remaining")),
            done = parseItems(o.getJSONArray("done")),
            current = o.optJSONObject("current")?.let { WorkoutItem(it.getString("ex"), it.optString("preset").ifBlank { null }) },
            startedAt = o.optLong("startedAt", System.currentTimeMillis()),
        )
    }
}
