package com.example.sw25floating.character

import android.content.Context
import com.example.sw25floating.data.Sw25Database
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WeaponEntry(
    val name: String = "",
    val usage: String = "1H",
    val reqStr: Int = 0,
    val hitMod: Int = 0,
    val k: Int = 10,
    val critical: Int = 10,
    val extraDb: Int = 0,
    val category: String = "ソード",
    val skillKey: String = "lvFig",
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("usage", usage)
        put("reqStr", reqStr)
        put("hitMod", hitMod)
        put("k", k)
        put("critical", critical)
        put("extraDb", extraDb)
        put("category", category)
        put("skillKey", skillKey)
        put("note", note)
    }

    companion object {
        fun fromJson(obj: JSONObject): WeaponEntry = WeaponEntry(
            name = obj.optString("name", ""),
            usage = obj.optString("usage", "1H"),
            reqStr = obj.optInt("reqStr", 0),
            hitMod = obj.optInt("hitMod", 0),
            k = obj.optInt("k", 10).coerceIn(0, 100),
            critical = obj.optInt("critical", 10).coerceAtLeast(3),
            extraDb = obj.optInt("extraDb", 0),
            category = obj.optString("category", "ソード"),
            skillKey = obj.optString("skillKey", "lvFig"),
            note = obj.optString("note", "")
        )
    }
}

data class ArmorEntry(
    val name: String = "",
    val category: String = "非金属鎧",
    val reqStr: Int = 0,
    val evaMod: Int = 0,
    val defPoint: Int = 0,
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("category", category)
        put("reqStr", reqStr)
        put("evaMod", evaMod)
        put("defPoint", defPoint)
        put("note", note)
    }

    companion object {
        fun fromJson(obj: JSONObject): ArmorEntry = ArmorEntry(
            name = obj.optString("name", ""),
            category = obj.optString("category", "非金属鎧"),
            reqStr = obj.optInt("reqStr", 0),
            evaMod = obj.optInt("evaMod", 0),
            defPoint = obj.optInt("defPoint", 0),
            note = obj.optString("note", "")
        )
    }
}

data class AccessoryEntry(
    val slot: String = "",
    val name: String = "",
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("slot", slot)
        put("name", name)
        put("note", note)
    }

    companion object {
        fun fromJson(obj: JSONObject): AccessoryEntry = AccessoryEntry(
            slot = obj.optString("slot", ""),
            name = obj.optString("name", ""),
            note = obj.optString("note", "")
        )
    }
}

data class CharacterSheet(
    val id: String = UUID.randomUUID().toString(),
    val group: String = "pc",
    val tags: String = "",
    val characterName: String = "名称未入力",
    val aka: String = "",
    val akaRuby: String = "",
    val playerName: String = "",
    val exp: Int = 3000,
    val money: Int = 1200,
    val deposit: Int = 0,
    val debt: Int = 0,
    val honor: Int = 0,
    val dishonor: Int = 0,
    val adventurerRank: String = "",
    val regulationNote: String = "",
    val race: String = "人間",
    val raceAbility: String = "",
    val age: String = "",
    val gender: String = "",
    val sin: Int = 0,
    val birth: String = "",
    val faith: String = "",
    val sttBaseTec: Int = 7,
    val sttBasePhy: Int = 7,
    val sttBaseSpi: Int = 7,
    val sttBaseA: Int = 7,
    val sttBaseB: Int = 7,
    val sttBaseC: Int = 7,
    val sttBaseD: Int = 7,
    val sttBaseE: Int = 7,
    val sttBaseF: Int = 7,
    val sttGrowA: Int = 0,
    val sttGrowB: Int = 0,
    val sttGrowC: Int = 0,
    val sttGrowD: Int = 0,
    val sttGrowE: Int = 0,
    val sttGrowF: Int = 0,
    val sttAddA: Int = 0,
    val sttAddB: Int = 0,
    val sttAddC: Int = 0,
    val sttAddD: Int = 0,
    val sttAddE: Int = 0,
    val sttAddF: Int = 0,
    val vitResistAdd: Int = 0,
    val mndResistAdd: Int = 0,
    val hpAdd: Int = 0,
    val mpAdd: Int = 0,
    val skills: Map<String, Int> = emptyMap(),
    val commonClassesText: String = "",
    val combatFeatsText: String = "",
    val mysticArtsText: String = "",
    val craftsText: String = "",
    val languagesText: String = "",
    val statusEffectNote: String = "",
    val itemsText: String = "",
    val honorItemsText: String = "",
    val appearanceMemo: String = "",
    val sessionHistoryText: String = "",
    val weapons: List<WeaponEntry> = listOf(WeaponEntry(name = "ロングソード", usage = "1H両", reqStr = 13, k = 13, critical = 10)),
    val armors: List<ArmorEntry> = listOf(ArmorEntry(name = "ソフトレザー", category = "非金属鎧", reqStr = 1, defPoint = 2)),
    val accessories: List<AccessoryEntry> = defaultAccessories()
) {
    fun dex(): Int = sttBaseTec + sttBaseA + sttGrowA + sttAddA
    fun agi(): Int = sttBaseTec + sttBaseB + sttGrowB + sttAddB
    fun str(): Int = sttBasePhy + sttBaseC + sttGrowC + sttAddC
    fun vit(): Int = sttBasePhy + sttBaseD + sttGrowD + sttAddD
    fun intel(): Int = sttBaseSpi + sttBaseE + sttGrowE + sttAddE
    fun mnd(): Int = sttBaseSpi + sttBaseF + sttGrowF + sttAddF

    fun dexB(): Int = dex() / 6
    fun agiB(): Int = agi() / 6
    fun strB(): Int = str() / 6
    fun vitB(): Int = vit() / 6
    fun intB(): Int = intel() / 6
    fun mndB(): Int = mnd() / 6

    fun skillLevel(key: String): Int = skills[key] ?: 0
    fun adventurerLevel(): Int = skills.values.maxOrNull() ?: 0

    fun maxHp(): Int = vit() + adventurerLevel() * 3 + hpAdd
    fun maxMp(): Int {
        val magicLvSum = MAGIC_SKILL_KEYS.sumOf { skillLevel(it) }
        return mnd() + magicLvSum * 3 + mpAdd
    }

    fun vitResist(): Int = adventurerLevel() + vitB() + vitResistAdd
    fun mndResist(): Int = adventurerLevel() + mndB() + mndResistAdd

    fun monsterKnowledge(): Int = skillLevel("lvSag") + intB()
    fun initiative(): Int = skillLevel("lvSco") + agiB()
    fun moveSpeed(): Int = agi()
    fun limitMove(): Int = 3
    fun dashMove(): Int = agi() * 3

    fun calcWeaponDb(weapon: WeaponEntry): Int =
        skillLevel(weapon.skillKey) + strB() + weapon.extraDb

    companion object {
        val ACCESSORY_SLOTS = listOf("頭", "顔", "耳", "首", "背中", "右手", "左手", "腰", "足", "他")

        val MAGIC_SKILL_KEYS = listOf(
            "lvSor", "lvCon", "lvPri", "lvMag", "lvFai", "lvDru", "lvDem", "lvAby", "lvBib", "lvWit"
        )

        val ALL_SKILL_KEYS = listOf(
            "lvFig" to "ファイター", "lvGra" to "グラップラー", "lvBat" to "バトルダンサー",
            "lvVit" to "ヴァイタルスミス", "lvFen" to "フェンサー", "lvSho" to "シューター",
            "lvSor" to "ソーサラー", "lvCon" to "コンジャラー", "lvPri" to "プリースト",
            "lvMag" to "マギテック", "lvFai" to "フェアリーテイマー", "lvDru" to "ドルイド",
            "lvDem" to "デーモンルーラー", "lvAby" to "アビスゲイザー", "lvBib" to "ビブリオマンサー",
            "lvWit" to "ウィッチ",
            "lvSco" to "スカウト", "lvRan" to "レンジャー", "lvSag" to "セージ",
            "lvEnh" to "エンハンサー", "lvBar" to "バード", "lvRid" to "ライダー",
            "lvAlc" to "アルケミスト", "lvGeo" to "ジオマンサー", "lvWar" to "ウォーリーダー",
            "lvDar" to "ダークハンター", "lvPhy" to "フィジカルマスター"
        )

        fun defaultAccessories(): List<AccessoryEntry> =
            ACCESSORY_SLOTS.map { AccessoryEntry(slot = it) }
    }
}

object CharacterRepository {
    fun loadAll(context: Context): List<CharacterSheet> =
        Sw25Database.getInstance(context).loadCharacterJsons().mapNotNull { raw ->
            try { YutoSheetConverter.fromJsonString(raw) } catch (_: Exception) { null }
        }

    fun upsert(context: Context, sheet: CharacterSheet): List<CharacterSheet> {
        Sw25Database.getInstance(context).upsertCharacterJson(
            id = sheet.id,
            name = sheet.characterName,
            json = YutoSheetConverter.toJson(sheet).toString()
        )
        return loadAll(context)
    }

    fun delete(context: Context, id: String): List<CharacterSheet> {
        Sw25Database.getInstance(context).deleteCharacterById(id)
        return loadAll(context)
    }
}
