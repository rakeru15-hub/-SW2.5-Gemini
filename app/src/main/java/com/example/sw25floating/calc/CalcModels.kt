package com.example.sw25floating.calc

import android.content.Context
import com.example.sw25floating.data.StatModifier
import com.example.sw25floating.data.Sw25Database
import org.json.JSONArray
import org.json.JSONObject

data class CalcPreset(
    val slot: Int,
    val name: String = "",
    val baseK: Int = 20,
    val baseCritical: Int = 10,
    val baseDb: Int = 0,
    val modifiers: List<StatModifier> = emptyList(),
    val isEmpty: Boolean = true
) {
    fun effectiveK(): Int =
        (baseK + modifiers.filter { it.enabled && it.target == "k" }.sumOf { it.delta }).coerceIn(0, 100)

    fun effectiveCritical(): Int =
        (baseCritical + modifiers.filter { it.enabled && it.target == "crit" }.sumOf { it.delta }).coerceIn(3, 13)

    fun effectiveDb(): Int =
        baseDb + modifiers.filter { it.enabled && it.target == "db" }.sumOf { it.delta }

    fun displayTitle(): String = if (name.isBlank()) "枠${slot + 1}" else name

    fun toJson(): String = JSONObject().apply {
        put("slot", slot)
        put("name", name)
        put("baseK", baseK)
        put("baseCritical", baseCritical)
        put("baseDb", baseDb)
        put("isEmpty", isEmpty)
        val arr = JSONArray()
        modifiers.forEach { arr.put(it.toJson()) }
        put("modifiers", arr)
    }.toString()

    companion object {
        fun fromJson(slot: Int, raw: String): CalcPreset {
            val o = JSONObject(raw)
            val mods = mutableListOf<StatModifier>()
            o.optJSONArray("modifiers")?.let { arr ->
                for (i in 0 until arr.length()) {
                    mods.add(StatModifier.fromJson(arr.getJSONObject(i)))
                }
            }
            return CalcPreset(
                slot = slot,
                name = o.optString("name", ""),
                baseK = o.optInt("baseK", 20),
                baseCritical = o.optInt("baseCritical", 10),
                baseDb = o.optInt("baseDb", 0),
                modifiers = mods,
                isEmpty = o.optBoolean("isEmpty", false)
            )
        }
    }
}

object PresetRepository {
    const val SLOT_COUNT = 6
    private const val KEY_ACTIVE_SLOT = "calc_active_slot"
    const val KEY_LAST_K = "calc_last_k"
    const val KEY_LAST_C = "calc_last_c"
    const val KEY_LAST_DB = "calc_last_db"

    fun loadAll(context: Context): List<CalcPreset> {
        val map = Sw25Database.getInstance(context).loadPresetJsonMap()
        return (0 until SLOT_COUNT).map { slot ->
            val raw = map[slot]
            if (raw != null) {
                try { CalcPreset.fromJson(slot, raw) } catch (_: Exception) { CalcPreset(slot = slot) }
            } else {
                CalcPreset(slot = slot)
            }
        }
    }

    fun saveSlot(
        context: Context,
        slot: Int,
        name: String,
        baseK: Int,
        baseCritical: Int,
        baseDb: Int,
        modifiers: List<StatModifier> = emptyList()
    ): List<CalcPreset> {
        val preset = CalcPreset(
            slot = slot,
            name = name.trim(),
            baseK = baseK.coerceIn(0, 100),
            baseCritical = baseCritical.coerceIn(3, 13),
            baseDb = baseDb,
            modifiers = modifiers,
            isEmpty = false
        )
        Sw25Database.getInstance(context).savePresetJson(slot, preset.toJson())
        return loadAll(context)
    }

    fun renameSlot(context: Context, slot: Int, newName: String): List<CalcPreset> {
        val current = loadAll(context)[slot]
        val updated = current.copy(name = newName.trim(), isEmpty = false)
        Sw25Database.getInstance(context).savePresetJson(slot, updated.toJson())
        return loadAll(context)
    }

    fun deleteSlot(context: Context, slot: Int): List<CalcPreset> {
        Sw25Database.getInstance(context).deletePresetSlot(slot)
        return loadAll(context)
    }

    fun getActiveSlot(context: Context): Int =
        Sw25Database.getInstance(context).getKv(KEY_ACTIVE_SLOT, "0").toIntOrNull()?.coerceIn(0, SLOT_COUNT - 1) ?: 0

    fun setActiveSlot(context: Context, slot: Int) {
        Sw25Database.getInstance(context).setKv(KEY_ACTIVE_SLOT, slot.coerceIn(0, SLOT_COUNT - 1).toString())
    }
}
