package fr.marius.repcounter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Preset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sets: Int,
    val reps: Int,
    val restSeconds: Int,
)

/** Presets d'exercices, stockés en JSON dans les SharedPreferences. */
object PresetStore {
    private const val PREFS = "presets"
    private const val KEY = "list"

    private val defaults = listOf(
        Preset(name = "Développé couché", sets = 4, reps = 8, restSeconds = 120),
        Preset(name = "Squat", sets = 4, reps = 6, restSeconds = 150),
        Preset(name = "Tractions", sets = 3, reps = 10, restSeconds = 90),
        Preset(name = "Curl biceps", sets = 3, reps = 12, restSeconds = 60),
        Preset(name = "Pompes", sets = 3, reps = 20, restSeconds = 60),
    )

    private val _presets = MutableStateFlow<List<Preset>>(emptyList())
    val presets: StateFlow<List<Preset>> = _presets

    fun load(context: Context) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _presets.value = if (raw == null) defaults else parse(raw)
    }

    fun upsert(context: Context, preset: Preset) {
        val list = _presets.value.toMutableList()
        val index = list.indexOfFirst { it.id == preset.id }
        if (index >= 0) list[index] = preset else list.add(preset)
        save(context, list)
    }

    fun delete(context: Context, id: String) {
        save(context, _presets.value.filterNot { it.id == id })
    }

    private fun save(context: Context, list: List<Preset>) {
        _presets.value = list
        val json = JSONArray()
        list.forEach {
            json.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("sets", it.sets)
                    .put("reps", it.reps)
                    .put("rest", it.restSeconds)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, json.toString())
            .apply()
    }

    private fun parse(raw: String): List<Preset> {
        val json = JSONArray(raw)
        return (0 until json.length()).map {
            val o = json.getJSONObject(it)
            Preset(
                id = o.getString("id"),
                name = o.getString("name"),
                sets = o.getInt("sets"),
                reps = o.getInt("reps"),
                restSeconds = o.getInt("rest"),
            )
        }
    }
}
