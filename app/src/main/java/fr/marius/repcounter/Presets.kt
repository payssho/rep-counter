package fr.marius.repcounter

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Réglages d'une séance : [prepSec] de préparation (0 = aucune), puis [sets] séries de
 * [workSec] secondes séparées de [restSec] de repos, puis [transitionSec] avant l'exercice
 * suivant (0 = aucun). Préparation et transition ne sont proposées que dans les presets.
 */
data class TimerConfig(
    val name: String = "",
    val sets: Int = 4,
    val workSec: Int = 30,
    val restSec: Int = 150,
    val prepSec: Int = 0,
    val transitionSec: Int = 0,
) {
    val totalSec get() = prepSec + sets * workSec + (sets - 1) * restSec + transitionSec

    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("sets", sets)
        .put("work", workSec)
        .put("rest", restSec)
        .put("prep", prepSec)
        .put("transition", transitionSec)

    companion object {
        fun fromJson(o: JSONObject) = TimerConfig(
            name = o.optString("name", ""),
            sets = o.optInt("sets", 4),
            workSec = o.optInt("work", 30),
            restSec = o.optInt("rest", 150),
            prepSec = o.optInt("prep", 0),
            transitionSec = o.optInt("transition", 0),
        )
    }
}

data class Preset(
    val id: String = UUID.randomUUID().toString(),
    val config: TimerConfig,
)

object PresetStore {
    private const val PREFS = "presets_v2"
    private const val KEY = "list"

    private val defaults = listOf(
        Preset(config = TimerConfig(name = "Gainage", sets = 3, workSec = 45, restSec = 60, prepSec = 10, transitionSec = 60)),
    )

    private val _presets = MutableStateFlow<List<Preset>>(emptyList())
    val presets: StateFlow<List<Preset>> = _presets

    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _presets.value = if (raw == null) defaults else runCatching { parse(raw) }.getOrDefault(defaults)
        loaded = true
    }

    fun upsert(context: Context, preset: Preset) {
        ensureLoaded(context)
        val list = _presets.value.toMutableList()
        val index = list.indexOfFirst { it.id == preset.id }
        if (index >= 0) list[index] = preset else list.add(preset)
        save(context, list)
    }

    fun delete(context: Context, id: String) {
        ensureLoaded(context)
        save(context, _presets.value.filterNot { it.id == id })
    }

    private fun save(context: Context, list: List<Preset>) {
        _presets.value = list
        val json = JSONArray()
        list.forEach { json.put(it.config.toJson().put("id", it.id)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, json.toString())
            .apply()
    }

    private fun parse(raw: String): List<Preset> {
        val json = JSONArray(raw)
        return (0 until json.length()).map {
            val o = json.getJSONObject(it)
            Preset(id = o.getString("id"), config = TimerConfig.fromJson(o))
        }
    }
}
