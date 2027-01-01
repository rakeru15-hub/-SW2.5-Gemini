package com.example.sw25floating.character

import android.content.Context
import com.example.sw25floating.calc.PresetRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterFeat
import com.example.sw25floating.data.MasterRace
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.Sw25EquipSort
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
    val note: String = "",
    val isDedicated: Boolean = false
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
        put("isDedicated", isDedicated)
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
            note = obj.optString("note", ""),
            isDedicated = obj.optBoolean("isDedicated", false)
        )
    }
}

data class ArmorEntry(
    val name: String = "",
    val category: String = "非金属鎧",
    val reqStr: Int = 0,
    val evaMod: Int = 0,
    val defPoint: Int = 0,
    val note: String = "",
    val isDedicated: Boolean = false,
    val equipped: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("category", category)
        put("reqStr", reqStr)
        put("evaMod", evaMod)
        put("defPoint", defPoint)
        put("note", note)
        put("isDedicated", isDedicated)
        put("equipped", equipped)
    }

    companion object {
        fun fromJson(obj: JSONObject): ArmorEntry = ArmorEntry(
            name = obj.optString("name", ""),
            category = obj.optString("category", "非金属鎧"),
            reqStr = obj.optInt("reqStr", 0),
            evaMod = obj.optInt("evaMod", 0),
            defPoint = obj.optInt("defPoint", 0),
            note = obj.optString("note", ""),
            isDedicated = obj.optBoolean("isDedicated", false),
            equipped = obj.optBoolean("equipped", true)
        )
    }
}

data class ArmorComboEntry(
    val skillKey: String = "auto",
    val checkedIndices: List<Int> = listOf(0, 1, 2),
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("skillKey", skillKey)
        put("checkedIndices", JSONArray().apply { checkedIndices.forEach { put(it) } })
        put("note", note)
    }

    companion object {
        fun fromJson(obj: JSONObject): ArmorComboEntry {
            val arr = obj.optJSONArray("checkedIndices")
            val indices = if (arr != null) {
                (0 until arr.length()).map { arr.optInt(it, -1) }.filter { it >= 0 }
            } else {
                listOf(0, 1, 2)
            }
            return ArmorComboEntry(
                skillKey = obj.optString("skillKey", "auto").ifBlank { "auto" },
                checkedIndices = indices,
                note = obj.optString("note", "")
            )
        }
    }
}

data class AccessoryEntry(
    val slot: String = "",
    val name: String = "",
    val note: String = "",
    val isSubSlot: Boolean = false,
    val dedicatedType: String = "" // "" | "HP" | "MP"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("slot", slot)
        put("name", name)
        put("note", note)
        put("isSubSlot", isSubSlot)
        put("dedicatedType", dedicatedType)
    }

    companion object {
        fun fromJson(obj: JSONObject): AccessoryEntry = AccessoryEntry(
            slot = obj.optString("slot", ""),
            name = obj.optString("name", ""),
            note = obj.optString("note", ""),
            isSubSlot = obj.optBoolean("isSubSlot", false),
            dedicatedType = obj.optString("dedicatedType", "")
        )
    }
}

data class CommonSkillEntry(
    val name: String = "",
    val level: Int = 1
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("level", level.coerceIn(0, 15))
    }

    companion object {
        fun fromJson(obj: JSONObject): CommonSkillEntry = CommonSkillEntry(
            name = obj.optString("name", ""),
            level = obj.optInt("level", 1).coerceIn(0, 15)
        )
    }
}

data class LanguageEntry(
    val name: String = "",
    val speak: Boolean = false,
    val read: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("speak", speak)
        put("read", read)
    }

    companion object {
        fun fromJson(obj: JSONObject): LanguageEntry = LanguageEntry(
            name = obj.optString("name", ""),
            speak = obj.optBoolean("speak", false),
            read = obj.optBoolean("read", false)
        )
    }
}

data class HonorItemEntry(
    val name: String = "",
    val points: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("points", points)
    }

    companion object {
        fun fromJson(obj: JSONObject): HonorItemEntry = HonorItemEntry(
            name = obj.optString("name", ""),
            points = obj.optInt("points", 0)
        )
    }
}

/**
 * 所持金・経験点の増減履歴ログエントリ（システム自動記帳・改ざん防止の読み取り専用レコード）
 */
data class AssetLogEntry(
    val timestamp: String,
    val source: String, // "自動/戦闘" | "自動/ショップ購入" | "自動/ショップ売却" | "自動/初期作成" | "手動/経験点獲得" | "手動/所持金入出金" | "設定/初期レギュ"
    val expDelta: Int = 0,
    val expAfter: Int = 0,
    val moneyDelta: Int = 0,
    val moneyAfter: Int = 0,
    val reason: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("timestamp", timestamp)
        put("source", source)
        put("expDelta", expDelta)
        put("expAfter", expAfter)
        put("moneyDelta", moneyDelta)
        put("moneyAfter", moneyAfter)
        put("reason", reason)
    }

    companion object {
        fun fromJson(obj: JSONObject): AssetLogEntry = AssetLogEntry(
            timestamp = obj.optString("timestamp", ""),
            source = obj.optString("source", "履歴"),
            expDelta = obj.optInt("expDelta", 0),
            expAfter = obj.optInt("expAfter", 0),
            moneyDelta = obj.optInt("moneyDelta", 0),
            moneyAfter = obj.optInt("moneyAfter", 0),
            reason = obj.optString("reason", "")
        )
    }
}

/**
 * キャラクターごとの購入済み所持品・装備インベントリエントリ
 */
data class OwnedItemEntry(
    val itemId: String,
    val name: String,
    val kind: String, // "weapon" | "armor" | "shield" | "accessory" | "potion" | "ammo" | "skill_item" | "gear"
    val subCategory: String = "",
    val unitPrice: Int = 0,
    val quantity: Int = 1
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("itemId", itemId)
        put("name", name)
        put("kind", kind)
        put("subCategory", subCategory)
        put("unitPrice", unitPrice)
        put("quantity", quantity)
    }

    companion object {
        fun fromJson(obj: JSONObject): OwnedItemEntry = OwnedItemEntry(
            itemId = obj.optString("itemId", ""),
            name = obj.optString("name", ""),
            kind = obj.optString("kind", "gear"),
            subCategory = obj.optString("subCategory", ""),
            unitPrice = obj.optInt("unitPrice", 0),
            quantity = obj.optInt("quantity", 1).coerceAtLeast(1)
        )
    }
}

data class SkillDef(
    val key: String,
    val name: String,
    val category: String,
    val expTable: String
)

/**
 * 備考欄の `@項目±数値`（常時有効・増強は能力値ごとに最大値採用）および
 * `#項目±数値` / `#項目15` / `#項目+2/15` / `[巨人化]` / `〈レッサー・アームスフィア〉`（行限定）パーサー
 */
data class GlobalAtModifiers(
    val dexAdd: Int = 0,
    val agiAdd: Int = 0,
    val strAdd: Int = 0,
    val vitAdd: Int = 0,
    val intAdd: Int = 0,
    val mndAdd: Int = 0,
    val dexAugMax: Int = 0,
    val agiAugMax: Int = 0,
    val strAugMax: Int = 0,
    val vitAugMax: Int = 0,
    val intAugMax: Int = 0,
    val mndAugMax: Int = 0,
    val hpMod: Int = 0,
    val mpMod: Int = 0,
    val vitResMod: Int = 0,
    val mndResMod: Int = 0,
    val evaMod: Int = 0,
    val defMod: Int = 0,
    val hitMod: Int = 0,
    val dbMod: Int = 0,
    val moveMod: Int = 0,
    val magicPowerMod: Int = 0,
    val monsterLoreMod: Int = 0,
    val initiativeMod: Int = 0,
    val weaponReqStrLimitMod: Int = 0
) {
    val totalDexMod: Int get() = dexAdd + dexAugMax
    val totalAgiMod: Int get() = agiAdd + agiAugMax
    val totalStrMod: Int get() = strAdd + strAugMax
    val totalVitMod: Int get() = vitAdd + vitAugMax
    val totalIntMod: Int get() = intAdd + intAugMax
    val totalMndMod: Int get() = mndAdd + mndAugMax

    fun isEmpty(): Boolean =
        totalDexMod == 0 && totalAgiMod == 0 && totalStrMod == 0 &&
            totalVitMod == 0 && totalIntMod == 0 && totalMndMod == 0 &&
            hpMod == 0 && mpMod == 0 && vitResMod == 0 && mndResMod == 0 &&
            evaMod == 0 && defMod == 0 && hitMod == 0 && dbMod == 0 &&
            moveMod == 0 && magicPowerMod == 0 && monsterLoreMod == 0 &&
            initiativeMod == 0 && weaponReqStrLimitMod == 0

    fun toSummaryText(): String {
        val parts = mutableListOf<String>()
        fun addIf(label: String, v: Int) {
            if (v != 0) parts.add("$label${if (v > 0) "+$v" else "$v"}")
        }
        addIf("器用", totalDexMod)
        addIf("敏捷", totalAgiMod)
        addIf("筋力", totalStrMod)
        addIf("生命", totalVitMod)
        addIf("知力", totalIntMod)
        addIf("精神", totalMndMod)
        addIf("HP", hpMod)
        addIf("MP", mpMod)
        addIf("生命抵抗", vitResMod)
        addIf("精神抵抗", mndResMod)
        addIf("命中", hitMod)
        addIf("追加D", dbMod)
        addIf("回避", evaMod)
        addIf("防護", defMod)
        addIf("移動", moveMod)
        addIf("魔力", magicPowerMod)
        addIf("魔物知識", monsterLoreMod)
        addIf("先制", initiativeMod)
        addIf("武器必筋上限", weaponReqStrLimitMod)
        return if (parts.isEmpty()) "なし" else parts.joinToString(" / ")
    }
}

data class RowHashModifiers(
    val statDelta: Map<String, Int> = emptyMap(),
    val statFixed: Map<String, Int> = emptyMap(),
    val statFloor: Map<String, Int> = emptyMap(),
    val hitDelta: Int = 0,
    val dbDelta: Int = 0,
    val kDelta: Int = 0,
    val critDelta: Int = 0,
    val evaDelta: Int = 0,
    val defDelta: Int = 0
) {
    fun resolveStat(key: String, baseStat: Int): Int {
        val fixed = statFixed[key]
        if (fixed != null) return fixed
        val withDelta = baseStat + (statDelta[key] ?: 0)
        val floorVal = statFloor[key]
        return if (floorVal != null) maxOf(withDelta, floorVal) else withDelta
    }
}

object NoteModifierParser {
    private val AT_TOKEN_REGEX = Regex("""@([^\s@#、,，。()（）＋+\-－0-9]+)([+-])([0-9]+)""")
    private val HASH_TOKEN_REGEX = Regex("""#([^\s@#、,，。()（）＋+\-－/0-9]+)([+-]?[0-9]+)(?:/([0-9]+))?""")

    private fun normalizeFullWidth(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '＠' -> sb.append('@')
                '＃' -> sb.append('#')
                '＋' -> sb.append('+')
                '－', 'ー', '−' -> sb.append('-')
                '／' -> sb.append('/')
                in '０'..'９' -> sb.append(('0'.code + (ch.code - '０'.code)).toChar())
                'Ｈ' -> sb.append('H')
                'Ｍ' -> sb.append('M')
                'Ｐ' -> sb.append('P')
                'Ｄ' -> sb.append('D')
                'Ｃ' -> sb.append('C')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parseGlobalAt(texts: List<String>): GlobalAtModifiers {
        var dexAdd = 0; var agiAdd = 0; var strAdd = 0
        var vitAdd = 0; var intAdd = 0; var mndAdd = 0
        var dexAug = 0; var agiAug = 0; var strAug = 0
        var vitAug = 0; var intAug = 0; var mndAug = 0
        var hp = 0; var mp = 0; var vitRes = 0; var mndRes = 0
        var eva = 0; var def = 0; var hit = 0; var db = 0
        var move = 0; var mag = 0; var lore = 0; var init = 0; var reqLim = 0

        for (raw in texts) {
            if (raw.contains("[巨人化ON]")) {
                agiAdd -= 6
                strAdd += 12
                vitAdd += 12
            }
            if (raw.contains("[獣変貌:通常ON]")) {
                strAdd += 12
            }
            if (raw.contains("[獣変貌:大型草食獣ON]")) {
                hp += 10
            }
            if (raw.contains("[獣変貌:小型草食獣ON]")) {
                agiAdd += 6
            }
            if (raw.contains("[アビスアイ開眼ON]")) {
                hit += 1
            }
            if (!raw.contains('@') && !raw.contains('＠')) continue
            val norm = normalizeFullWidth(raw)
            for (m in AT_TOKEN_REGEX.findAll(norm)) {
                val target = m.groupValues[1]
                val sign = if (m.groupValues[2] == "-") -1 else 1
                val num = (m.groupValues[3].toIntOrNull() ?: 0) * sign
                when (target) {
                    "器用度増強", "器用増強" -> if (num > dexAug) dexAug = num
                    "敏捷度増強", "敏捷増強" -> if (num > agiAug) agiAug = num
                    "筋力増強" -> if (num > strAug) strAug = num
                    "生命力増強", "生命増強" -> if (num > vitAug) vitAug = num
                    "知力増強" -> if (num > intAug) intAug = num
                    "精神力増強", "精神増強" -> if (num > mndAug) mndAug = num
                    "器用度", "器用" -> dexAdd += num
                    "敏捷度", "敏捷" -> agiAdd += num
                    "筋力" -> strAdd += num
                    "生命力", "生命" -> vitAdd += num
                    "知力" -> intAdd += num
                    "精神力", "精神" -> mndAdd += num
                    "HP", "最大HP" -> hp += num
                    "MP", "最大MP" -> mp += num
                    "生命抵抗力", "生命抵抗" -> vitRes += num
                    "精神抵抗力", "精神抵抗" -> mndRes += num
                    "回避力", "回避" -> eva += num
                    "防護点", "防護" -> def += num
                    "命中力", "命中" -> hit += num
                    "追加D", "追加ダメージ", "ダメージ" -> db += num
                    "移動力", "通常移動" -> move += num
                    "魔力", "行使判定", "魔法行使" -> mag += num
                    "魔物知識" -> lore += num
                    "先制力", "先制" -> init += num
                    "武器必筋上限", "必筋上限" -> reqLim += num
                }
            }
        }
        return GlobalAtModifiers(
            dexAdd = dexAdd, agiAdd = agiAdd, strAdd = strAdd,
            vitAdd = vitAdd, intAdd = intAdd, mndAdd = mndAdd,
            dexAugMax = dexAug, agiAugMax = agiAug, strAugMax = strAug,
            vitAugMax = vitAug, intAugMax = intAug, mndAugMax = mndAug,
            hpMod = hp, mpMod = mp, vitResMod = vitRes, mndResMod = mndRes,
            evaMod = eva, defMod = def, hitMod = hit, dbMod = db,
            moveMod = move, magicPowerMod = mag, monsterLoreMod = lore,
            initiativeMod = init, weaponReqStrLimitMod = reqLim
        )
    }

    fun parseRowHash(rawNote: String): RowHashModifiers {
        if (rawNote.isBlank()) return RowHashModifiers()
        val norm = normalizeFullWidth(rawNote)
        val deltas = mutableMapOf<String, Int>()
        val fixed = mutableMapOf<String, Int>()
        val floors = mutableMapOf<String, Int>()
        var hitD = 0; var dbD = 0; var kD = 0; var critD = 0; var evaD = 0; var defD = 0

        if (norm.contains("[巨人化]") || norm.contains("［巨人化］")) {
            deltas["agi"] = (deltas["agi"] ?: 0) - 6
            deltas["str"] = (deltas["str"] ?: 0) + 12
        }
        when {
            norm.contains("グレーター・アームスフィア") -> floors["str"] = maxOf(floors["str"] ?: 0, 24)
            norm.contains("レッサー・アームスフィア") -> floors["str"] = maxOf(floors["str"] ?: 0, 16)
            norm.contains("アームスフィア") -> floors["str"] = maxOf(floors["str"] ?: 0, 20)
        }

        if (norm.contains('#')) {
            for (m in HASH_TOKEN_REGEX.findAll(norm)) {
                val target = m.groupValues[1]
                val valStr = m.groupValues[2]
                val floorStr = m.groupValues[3]
                val hasSign = valStr.startsWith("+") || valStr.startsWith("-")
                val v = valStr.toIntOrNull() ?: 0
                val fl = floorStr.toIntOrNull()

                val statKey = when (target) {
                    "器用度", "器用" -> "dex"
                    "敏捷度", "敏捷" -> "agi"
                    "筋力" -> "str"
                    "生命力", "生命" -> "vit"
                    "知力" -> "int"
                    "精神力", "精神" -> "mnd"
                    else -> null
                }

                if (statKey != null) {
                    if (hasSign) {
                        deltas[statKey] = (deltas[statKey] ?: 0) + v
                        if (fl != null) floors[statKey] = maxOf(floors[statKey] ?: 0, fl)
                    } else {
                        fixed[statKey] = v
                    }
                } else {
                    when (target) {
                        "命中力", "命中" -> hitD += v
                        "追加D", "追加ダメージ", "ダメージ" -> dbD += v
                        "威力" -> kD += v
                        "C値", "クリティカル" -> critD += v
                        "回避力", "回避" -> evaD += v
                        "防護点", "防護" -> defD += v
                    }
                }
            }
        }
        return RowHashModifiers(deltas, fixed, floors, hitD, dbD, kD, critD, evaD, defD)
    }
}

/**
 * SW2.5 経験点表（テーブルA/B）・ETポイント割り振り・特技前提条件・名誉ランク計算
 */
object Sw25Calc {
    val EXP_TABLE_A = intArrayOf(
        0, 1000, 2000, 3500, 5000, 7000, 9500, 12500, 16500, 21500, 27500,
        35000, 44000, 54500, 66500, 80000, 95000, 111500
    )
    val EXP_TABLE_B = intArrayOf(
        0, 500, 1500, 2500, 4000, 5500, 7500, 10000, 13000, 17000, 22000,
        28000, 35500, 44500, 55000, 67000, 80500, 95500
    )

    val ADVENTURER_RANKS = listOf(
        "" to 0,
        "ダガー" to 20,
        "レイピア" to 50,
        "ブロードソード" to 100,
        "グレートソード" to 200,
        "フランベルジュ" to 300,
        "センチネル" to 500,
        "ハイペリオン" to 700,
        "〈始まりの剣〉級" to 1000,
        "〈始まりの剣〉★1" to 1500,
        "〈始まりの剣〉★2" to 2000,
        "〈始まりの剣〉★3" to 2500
    )

    val BARBAROS_RANKS = listOf(
        "" to 0,
        "ブロンズ" to 20,
        "シルバー" to 50,
        "ゴールド" to 100,
        "プラチナ" to 200,
        "オリハルコン" to 350,
        "アダマンタイト" to 500
    )

    val STANDARD_LANGUAGES = listOf(
        "交易共通語", "地方語", "エルフ語", "ドワーフ語", "神紀文明語",
        "魔動機文明語", "魔法文明語", "妖精語", "魔神語", "ドラゴン語",
        "汎用蛮族語", "妖魔語", "巨人語", "ドレイク語", "バジリスク語",
        "ノスフェラトゥ語", "リカント語", "グラスランナー語", "シャドウ語",
        "ソレイユ語", "パイカ語", "ミアキス語", "ライカンスロープ語", "ケンタウロス語", "海獣語"
    )

    fun rankCost(rankName: String): Int = when (rankName.trim()) {
        "〈始まりの剣〉" -> 1000
        "★1" -> 1500
        "★2" -> 2000
        "★3" -> 2500
        else -> ADVENTURER_RANKS.firstOrNull { it.first == rankName.trim() }?.second ?: 0
    }

    fun rankFreeHonorFrame(rankName: String): Int = when (rankName.trim()) {
        "レイピア" -> 5
        "ブロードソード" -> 10
        "グレートソード" -> 20
        "フランベルジュ" -> 30
        "センチネル" -> 50
        "ハイペリオン" -> 70
        "〈始まりの剣〉級", "〈始まりの剣〉" -> 100
        "〈始まりの剣〉★1", "★1" -> 150
        "〈始まりの剣〉★2", "★2" -> 200
        "〈始まりの剣〉★3", "★3" -> 250
        else -> 0
    }

    fun rankAdvanceLoanLimit(rankName: String): Int = when (rankName.trim()) {
        "ダガー" -> 500
        "レイピア" -> 1000
        "ブロードソード" -> 2000
        "グレートソード" -> 3500
        "フランベルジュ" -> 5000
        "センチネル" -> 7500
        "ハイペリオン" -> 10000
        "〈始まりの剣〉級", "〈始まりの剣〉" -> 15000
        "〈始まりの剣〉★1", "★1" -> 20000
        "〈始まりの剣〉★2", "★2" -> 25000
        "〈始まりの剣〉★3", "★3" -> 30000
        else -> 300
    }

    fun barbarosRankCost(rankName: String): Int =
        BARBAROS_RANKS.firstOrNull { it.first == rankName }?.second ?: 0

    fun cumulativeExp(expTable: String, level: Int): Int {
        val lv = level.coerceIn(0, 17)
        return if (expTable == "A") EXP_TABLE_A[lv] else EXP_TABLE_B[lv]
    }

    fun nextLevelDiffExp(expTable: String, currentLevel: Int): Int? {
        if (currentLevel < 0 || currentLevel >= 15) return null
        val table = if (expTable == "A") EXP_TABLE_A else EXP_TABLE_B
        return table[currentLevel + 1] - table[currentLevel]
    }

    fun parseDiceSpec(expr: String): Pair<Int, Int> {
        val clean = expr.trim().lowercase()
        val parts = clean.split("+")
        val diceCount = parts[0].substringBefore("d").toIntOrNull()?.coerceIn(1, 2) ?: 2
        val bonus = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return diceCount to bonus
    }

    fun validDiceRange(expr: String): IntRange {
        val (cnt, bonus) = parseDiceSpec(expr)
        return (cnt + bonus)..(cnt * 6 + bonus)
    }

    fun calcEtStatPoint(diceExpr: String, statDiceVal: Int): Int? {
        val (diceCount, fixedBonus) = parseDiceSpec(diceExpr)
        val raw = statDiceVal - fixedBonus
        return if (diceCount == 1) {
            when (raw) {
                1 -> -15; 2 -> -10; 3 -> -5; 4 -> 5; 5 -> 10; 6 -> 20; else -> null
            }
        } else {
            when (raw) {
                2 -> -25; 3 -> -20; 4 -> -15; 5 -> -10; 6 -> -5; 7 -> 0
                8 -> 5; 9 -> 10; 10 -> 20; 11 -> 40; 12 -> 70; else -> null
            }
        }
    }

    fun calcEtAdventurerBasePoint(val2d: Int): Int? = when (val2d) {
        2 -> -100; 3 -> -80; 4 -> -60; 5 -> -40; 6 -> -20; 7 -> 0
        8 -> 20; 9 -> 40; 10 -> 70; 11 -> 110; 12 -> 160; else -> null
    }

    fun calcEtTotalAfPoints(race: MasterRace?, afValues: List<Int>): Int? {
        if (afValues.size < 6) return null
        val specs = race?.diceList() ?: listOf("2d", "2d", "2d", "2d", "2d", "2d")
        var sum = 0
        for (i in 0 until 6) {
            val pt = calcEtStatPoint(specs[i], afValues[i]) ?: return null
            sum += pt
        }
        return sum
    }

    fun calcEtTotalBasePoints(tec: Int, phy: Int, spi: Int): Int? {
        val p1 = calcEtAdventurerBasePoint(tec) ?: return null
        val p2 = calcEtAdventurerBasePoint(phy) ?: return null
        val p3 = calcEtAdventurerBasePoint(spi) ?: return null
        return p1 + p2 + p3
    }

    fun defaultEtInitialValues(race: MasterRace?): List<Int> {
        val specs = race?.diceList() ?: listOf("2d", "2d", "2d", "2d", "2d", "2d")
        var toggle1dUpper = false
        return specs.map { spec ->
            val (cnt, bonus) = parseDiceSpec(spec)
            if (cnt == 1) {
                val raw = if (toggle1dUpper) 4 else 3
                toggle1dUpper = !toggle1dUpper
                raw + bonus
            } else {
                7 + bonus
            }
        }
    }

    /**
     * 種族の初期習得言語JSON文字列（例: `["神紀文明語（読文）", "交易共通語（会話・読文）"]`）を解析
     */
    fun parseRaceInitialLanguages(languagesJson: String): List<LanguageEntry> {
        return try {
            val arr = JSONArray(languagesJson)
            (0 until arr.length()).mapNotNull { idx ->
                val raw = arr.optString(idx, "").trim()
                if (raw.isBlank()) return@mapNotNull null
                val name = raw.substringBefore("（").substringBefore("(").trim()
                val qual = raw.substringAfter("（", raw.substringAfter("(", ""))
                val hasParen = raw.contains("（") || raw.contains("(")
                val speak = if (!hasParen) true else qual.contains("会話")
                val read = if (!hasParen) true else qual.contains("読文")
                LanguageEntry(name, speak, read)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * 戦闘特技の前提条件判定（未充足なら理由テキストを返し、充足なら null）
     */
    val VAGRANT_EXCLUSIVE_FEAT_STEMS = setOf(
        "追い打ち", "抵抗強化", "カニングキャスト", "クイックキャスト",
        "シールドバッシュ", "シャドウステップ", "捨て身攻撃", "露払い",
        "乱撃", "掠め取り", "クルードテイク"
    )

    /**
     * 『バトルマスタリー』p.4, 6 バトルダンサーLv1「宣言特技枠追加」で選択可能な全11種の基礎特技
     */
    val BATTLE_DANCER_EXTRA_SLOT_STANDARD_STEMS = setOf(
        "囮攻撃", "斬り返し", "牽制攻撃", "全力攻撃", "挑発攻撃", "必殺攻撃", "魔力撃"
    )
    val BATTLE_DANCER_EXTRA_SLOT_VAGRANT_STEMS = setOf(
        "シャドウステップ", "捨て身攻撃", "露払い", "乱撃"
    )

    fun isEligibleForBattleDancerExtraSlot(feat: MasterFeat, allowVagrant: Boolean): Boolean {
        val clean = feat.name.removePrefix("△").removePrefix("●").removePrefix("《").removeSuffix("》").trim()
        // 追加枠では初期Ⅰ段階（または単段階特技）を選択し、奇数冒険者レベルで自動置き換え（全力攻撃Ⅲは不可）
        if (clean.endsWith("Ⅱ") || clean.endsWith("Ⅲ")) return false
        val stem = clean.removeSuffix("Ⅰ").trim()
        if (stem in BATTLE_DANCER_EXTRA_SLOT_STANDARD_STEMS) return true
        if (allowVagrant && stem in BATTLE_DANCER_EXTRA_SLOT_VAGRANT_STEMS) return true
        return false
    }

    /**
     * バトルダンサー追加宣言特技枠の奇数冒険者レベル自動置き換え（BM p.4, 6：※《全力攻撃Ⅲ》への置き換えは不可！）
     */
    fun upgradeBattleDancerExtraFeat(rawFeat: String, advLv: Int): String {
        val trimmed = rawFeat.trim()
        if (trimmed.isEmpty()) return ""
        val clean = trimmed.removePrefix("《").removeSuffix("》").trim()
        val stem = clean.removeSuffix("Ⅰ").removeSuffix("Ⅱ").removeSuffix("Ⅲ").trim()
        val upgraded = when (stem) {
            "囮攻撃" -> if (advLv >= 9) "囮攻撃Ⅱ" else "囮攻撃Ⅰ"
            "斬り返し" -> if (advLv >= 7) "斬り返しⅡ" else "斬り返しⅠ"
            "牽制攻撃" -> when {
                advLv >= 11 -> "牽制攻撃Ⅲ"
                advLv >= 7 -> "牽制攻撃Ⅱ"
                else -> "牽制攻撃Ⅰ"
            }
            "全力攻撃" -> if (advLv >= 9) "全力攻撃Ⅱ" else "全力攻撃Ⅰ" // 全力攻撃Ⅲはバトルダンサー不可
            "挑発攻撃" -> if (advLv >= 7) "挑発攻撃Ⅱ" else "挑発攻撃Ⅰ"
            "必殺攻撃" -> when {
                advLv >= 11 -> "必殺攻撃Ⅲ"
                advLv >= 7 -> "必殺攻撃Ⅱ"
                else -> "必殺攻撃Ⅰ"
            }
            "シャドウステップ" -> if (advLv >= 7) "シャドウステップⅡ" else "シャドウステップⅠ"
            "捨て身攻撃" -> when {
                advLv >= 15 -> "捨て身攻撃Ⅲ"
                advLv >= 7 -> "捨て身攻撃Ⅱ"
                else -> "捨て身攻撃Ⅰ"
            }
            "乱撃" -> if (advLv >= 7) "乱撃Ⅱ" else "乱撃Ⅰ"
            else -> clean
        }
        return "《$upgraded》"
    }

    fun isVagrantExclusiveFeat(feat: MasterFeat): Boolean {
        if (feat.packId == "core_opb" || feat.name.startsWith("●")) return true
        val clean = feat.name.removePrefix("△").removePrefix("●").removePrefix("《").removeSuffix("》")
            .removeSuffix("Ⅰ").removeSuffix("Ⅱ").removeSuffix("Ⅲ").trim()
        return clean in VAGRANT_EXCLUSIVE_FEAT_STEMS
    }

    fun checkFeatPrerequisiteUnmetReason(feat: MasterFeat, sheet: CharacterSheet): String? {
        if (!(sheet.allowVagrantFeats || sheet.isVagrant) && isVagrantExclusiveFeat(feat)) {
            return "ヴァグランツ専用（OPB）"
        }
        if (feat.prerequisitesJson.isBlank() || feat.prerequisitesJson == "[]") return null
        return try {
            val arr = JSONArray(feat.prerequisitesJson)
            val advLv = sheet.adventurerLevel()
            val skillByName = CharacterSheet.SKILL_DEFS.associate { it.name to sheet.skillLevel(it.key) }
            val magicMax = CharacterSheet.MAGIC_SKILL_KEYS.maxOfOrNull { sheet.skillLevel(it) } ?: 0

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                when (obj.optString("type", "")) {
                    "level" -> {
                        val valText = obj.optString("value", "")
                        val digits = valText.filter { it.isDigit() }.toIntOrNull() ?: 0
                        if (digits > 0 && advLv < digits) return "冒険者Lv${digits}以上"
                    }
                    "skill_level" -> {
                        val reqLv = obj.optInt("level", 1)
                        val skillsArr = obj.optJSONArray("skill")
                        if (skillsArr != null && skillsArr.length() > 0) {
                            val names = (0 until skillsArr.length()).map { skillsArr.optString(it, "") }
                            val ok = names.any { sName ->
                                if (sName.contains("魔法")) magicMax >= reqLv
                                else (skillByName[sName] ?: 0) >= reqLv
                            }
                            if (!ok) return "${names.joinToString("/")}Lv${reqLv}"
                        }
                    }
                    "feat" -> {
                        val reqVal = obj.optString("value", "").trim()
                        val allFeats = sheet.allFeatNamesCombined()
                        when {
                            reqVal.contains("武器習熟A") -> {
                                if (Sw25EquipRules.extractMasteredCategories(allFeats, "武器", "A").isEmpty()) {
                                    return "同カテゴリの《武器習熟A/**》"
                                }
                            }
                            reqVal.contains("武器習熟S") -> {
                                if (Sw25EquipRules.extractMasteredCategories(allFeats, "武器", "S").isEmpty()) {
                                    return "任意の《武器習熟S/**》"
                                }
                            }
                            reqVal.contains("防具習熟A") -> {
                                if (Sw25EquipRules.extractMasteredCategories(allFeats, "防具", "A").isEmpty()) {
                                    return "同カテゴリの《防具習熟A/**》"
                                }
                            }
                            reqVal.contains("防具習熟S") -> {
                                if (Sw25EquipRules.extractMasteredCategories(allFeats, "防具", "S").isEmpty()) {
                                    return "任意の《防具習熟S/**》"
                                }
                            }
                            reqVal.contains("魔法拡大/**") -> {
                                if (!allFeats.contains("魔法拡大/") && !allFeats.contains("魔法拡大／")) {
                                    return "任意の《魔法拡大/**》"
                                }
                            }
                            reqVal.isNotEmpty() -> {
                                val coreName = reqVal
                                    .removePrefix("《").removeSuffix("》")
                                    .removeSuffix("Ⅰ").removeSuffix("Ⅱ").removeSuffix("Ⅲ")
                                    .trim()
                                if (coreName.isNotEmpty() && !allFeats.contains(coreName)) {
                                    return reqVal
                                }
                            }
                        }
                    }
                    "replacement" -> {
                        val fromFeat = obj.optString("from", "").trim()
                        if (fromFeat.isNotEmpty()) {
                            val baseCore = fromFeat.removePrefix("《").removeSuffix("》").trim()
                            val allFeats = sheet.allFeatNamesCombined()
                            // 置き換え型特技は下位特技（例:《全力攻撃Ⅰ》）を既に習得しているか確認
                            val stem = baseCore.removeSuffix("Ⅰ").removeSuffix("Ⅱ")
                            if (stem.isNotEmpty() && !allFeats.contains(stem)) {
                                return "$fromFeat の習得"
                            }
                        }
                        val cond = obj.optString("condition", "")
                        val reqLv = cond.filter { it.isDigit() }.toIntOrNull() ?: 0
                        if (reqLv > 0) {
                            val matchedSkills = CharacterSheet.SKILL_DEFS.filter { cond.contains(it.name) }
                            val current = if (matchedSkills.isNotEmpty()) {
                                matchedSkills.maxOf { sheet.skillLevel(it.key) }
                            } else {
                                advLv
                            }
                            if (current < reqLv) return cond
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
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
    val weapons: List<WeaponEntry> = listOf(
        WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra")
    ),
    val armors: List<ArmorEntry> = listOf(
        ArmorEntry(name = "", category = "非金属鎧", reqStr = 0, defPoint = 0),
        ArmorEntry(name = "", category = "盾", reqStr = 0, defPoint = 0)
    ),
    val accessories: List<AccessoryEntry> = defaultAccessories(),
    val commonSkills: List<CommonSkillEntry> = emptyList(),
    val monsterLoreAdd: Int = 0,
    val initiativeAdd: Int = 0,
    val mobilityAdd: Int = 0,
    val packTecAdd: Int = 0,
    val packAgiAdd: Int = 0,
    val packObsAdd: Int = 0,
    val packKnoAdd: Int = 0,
    val pointBuyMode: String = "et_normal",
    val featSlots: Map<String, String> = emptyMap(),
    val allowVagrantFeats: Boolean = false,
    val showUnmetRequirements: Boolean = false,
    val artSlots: Map<String, List<String>> = emptyMap(),
    val languages: List<LanguageEntry> = emptyList(),
    val disableAutoRaceLang: Boolean = false,
    val armorCombos: List<ArmorComboEntry> = listOf(ArmorComboEntry(checkedIndices = listOf(0, 1))),
    val barbarosRank: String = "",
    val honorItems: List<HonorItemEntry> = emptyList(),
    val dishonorOffset: Int = 0,
    val ownedInventory: List<OwnedItemEntry> = emptyList(),
    val inventoryInitialized: Boolean = true,
    val currentRegionId: String = "bullight_harves",
    val hasPhysicalFang: Boolean = false,
    val hasPhysicalTail: Boolean = false,
    val initialExp: Int = 3000,
    val earnedExp: Int = 0,
    val fumbleExp: Int = 0,
    val assetLogs: List<AssetLogEntry> = emptyList(),
    val inParty: Boolean = true,
    val sampleOriginId: String = "",
    val mountConfig: CharacterMountConfig = CharacterMountConfig(),
    val golemConfig: CharacterGolemConfig = CharacterGolemConfig(),
    val familiarConfig: CharacterFamiliarConfig = CharacterFamiliarConfig(),
    val doorImpConfig: MonstrousLoreCatalog.CharacterDoorImpConfig = MonstrousLoreCatalog.CharacterDoorImpConfig(),
    val isVagrant: Boolean = false,
    val opbCategoryType: String = "",
    val opbEnvironment: String = "",
    val opbChildhood: String = "",
    val opbAdolescence: String = "",
    val opbYoungAdult: String = "",
    val opbHappenings: String = "",
    val opbReason: String = "",
    val opbProvenanceNote: String = "",
    val personalityCreed1: String = "",
    val personalityCreed2: String = "",
    val personalityPride: String = "",
    val neighborRelation: String = "",
    val swordGraceEnabled: Boolean = false,
    val swordGraceAvailable: Boolean = false,
    val swordGracePhrase: String = "",
    val pixelIconId: String = "",
    val bottleDollConfig: MartialSchoolCatalog.CharacterBottleDollConfig = MartialSchoolCatalog.CharacterBottleDollConfig(),
    val fairyContractPattern: String = "4系統",
    val vagrantLv5LootFeat: String = "",
    val undeadConfig: CharacterUndeadConfig = CharacterUndeadConfig(),
    val bardPets: List<String> = emptyList()
) {
    /**
     * 武器・防具・装飾品・所持品・影響表の備考欄から `@` 常時補正を集計
     */
    fun globalAtMods(): GlobalAtModifiers {
        val sources = ArrayList<String>(weapons.size + armors.size + accessories.size + 2)
        weapons.forEach { if (it.note.isNotBlank()) sources.add(it.note) }
        armors.forEach { if (it.note.isNotBlank()) sources.add(it.note) }
        accessories.forEach { if (it.note.isNotBlank()) sources.add(it.note) }
        if (statusEffectNote.isNotBlank()) sources.add(statusEffectNote)
        if (itemsText.isNotBlank()) sources.add(itemsText)
        return NoteModifierParser.parseGlobalAt(sources)
    }

    fun dexBaseOnly(): Int = sttBaseTec + sttBaseA + sttGrowA
    fun agiBaseOnly(): Int = sttBaseTec + sttBaseB + sttGrowB
    fun strBaseOnly(): Int = sttBasePhy + sttBaseC + sttGrowC
    fun vitBaseOnly(): Int = sttBasePhy + sttBaseD + sttGrowD
    fun intBaseOnly(): Int = sttBaseSpi + sttBaseE + sttGrowE
    fun mndBaseOnly(): Int = sttBaseSpi + sttBaseF + sttGrowF

    fun hasSuitArmorPenalty(): Boolean {
        val checked = armorCombos.firstOrNull()?.checkedIndices?.toSet() ?: armors.indices.toSet()
        return armors.withIndex().any { (idx, a) ->
            idx in checked && a.name == "スーツアーマー" && !a.note.contains("@器用")
        }
    }

    fun dex(): Int = (dexBaseOnly() + sttAddA + globalAtMods().totalDexMod - (if (hasSuitArmorPenalty()) 6 else 0)).coerceAtLeast(1)
    fun agi(): Int = (agiBaseOnly() + sttAddB + globalAtMods().totalAgiMod +
        (if (statusEffectNote.contains("[獣変貌:小型草食獣ON]") && adventurerLevel() >= 11) 6 else 0)).coerceAtLeast(1)
    fun brandVitBonus(): Int = EpicTreasuryCatalog.computeBrandVitAndMndBonuses(accessories).first
    fun brandMndBonus(): Int = EpicTreasuryCatalog.computeBrandVitAndMndBonuses(accessories).second

    fun str(): Int = (strBaseOnly() + sttAddC + globalAtMods().totalStrMod).coerceAtLeast(1)
    fun vit(): Int = (vitBaseOnly() + sttAddD + globalAtMods().totalVitMod + brandVitBonus()).coerceAtLeast(1)
    fun intel(): Int = (intBaseOnly() + sttAddE + globalAtMods().totalIntMod).coerceAtLeast(1)
    fun mnd(): Int = (mndBaseOnly() + sttAddF + globalAtMods().totalMndMod + brandMndBonus()).coerceAtLeast(1)

    fun dexB(): Int = dex() / 6
    fun agiB(): Int = agi() / 6
    fun strB(): Int = str() / 6
    fun vitB(): Int = vit() / 6
    fun intB(): Int = intel() / 6
    fun mndB(): Int = mnd() / 6

    fun growthTotal(): Int = sttGrowA + sttGrowB + sttGrowC + sttGrowD + sttGrowE + sttGrowF

    fun skillLevel(key: String): Int = skills[key] ?: 0
    fun adventurerLevel(): Int = skills.values.maxOrNull() ?: 0
    fun magicLvSum(): Int = MAGIC_SKILL_KEYS.sumOf { skillLevel(it) }

    fun usedExp(): Int = SKILL_DEFS.sumOf { def ->
        val lv = skillLevel(def.key)
        if (lv > 0) Sw25Calc.cumulativeExp(def.expTable, lv) else 0
    }

    fun totalExpComputed(): Int = initialExp + earnedExp + fumbleExp
    fun fumbleCount(): Int = (fumbleExp / 50).coerceAtLeast(0)
    fun remainingExp(): Int = exp - usedExp()

    fun withAppendedAssetLog(
        timestamp: String,
        source: String,
        expDelta: Int = 0,
        moneyDelta: Int = 0,
        reason: String,
        newInitialExp: Int = initialExp,
        newEarnedExp: Int = earnedExp,
        newFumbleExp: Int = fumbleExp,
        newMoney: Int = money + moneyDelta
    ): CharacterSheet {
        val newTotalExp = newInitialExp + newEarnedExp + newFumbleExp
        val entry = AssetLogEntry(
            timestamp = timestamp,
            source = source,
            expDelta = expDelta,
            expAfter = newTotalExp,
            moneyDelta = moneyDelta,
            moneyAfter = newMoney,
            reason = reason
        )
        val updatedLogs = (listOf(entry) + assetLogs).take(200)
        return copy(
            exp = newTotalExp,
            initialExp = newInitialExp,
            earnedExp = newEarnedExp,
            fumbleExp = newFumbleExp,
            money = newMoney,
            assetLogs = updatedLogs
        )
    }

    /**
     * 技能レベルから自動習得される戦闘特技リスト
     */
    fun autoAcquiredFeats(): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val fig = skillLevel("lvFig")
        val gra = skillLevel("lvGra")
        val bat = skillLevel("lvBat")
        val sco = skillLevel("lvSco")
        val ran = skillLevel("lvRan")
        val sag = skillLevel("lvSag")
        val maxMag = MAGIC_SKILL_KEYS.maxOfOrNull { skillLevel(it) } ?: 0

        if (gra >= 1) out.add("《追加攻撃》" to "グラップラーLv1")
        if (fig >= 7) out.add("《タフネス》" to "ファイターLv7 (HP+15)")
        if (gra >= 7) out.add("《カウンター》" to "グラップラーLv7")
        if (bat >= 7) out.add("《舞い流し》" to "バトルダンサーLv7")
        if (maxOf(fig, gra, bat) >= 13) out.add("《バトルマスター》" to "戦士系Lv13")
        if (maxMag >= 11) out.add("《ルーンマスター》" to "魔法系Lv11")

        // OPB p.132/135：スカウト/レンジャー/セージ各Lv5ごとに個別に《掠め取り》《クルードテイク》へ置換可能（同名重複不可）
        val usedVagLv5 = mutableSetOf<String>()
        var legacySingleUsed = false
        fun parseSkillLv5Choice(skCode: String): String {
            val raw = vagrantLv5LootFeat.trim()
            if (raw.isEmpty()) return ""
            if (!raw.contains(":")) {
                return if (!legacySingleUsed) {
                    legacySingleUsed = true
                    raw
                } else ""
            }
            for (part in raw.split(",")) {
                val kv = part.split(":")
                if (kv.size == 2 && kv[0].trim() == skCode) return kv[1].trim()
            }
            return ""
        }
        fun replaceOrAddLv5(skCode: String, defaultFeat: String, sourceLabel: String) {
            val choice = parseSkillLv5Choice(skCode)
            if (choice == "kasumetori" && "kasumetori" !in usedVagLv5) {
                out.add("●《掠め取り》" to "${sourceLabel}→OPB置換")
                usedVagLv5.add("kasumetori")
            } else if (choice == "crude_take" && "crude_take" !in usedVagLv5) {
                out.add("《クルードテイク》" to "${sourceLabel}→OPB置換")
                usedVagLv5.add("crude_take")
            } else {
                out.add(defaultFeat to sourceLabel)
            }
        }

        if (sco >= 5) replaceOrAddLv5("sco", "《トレジャーハント》", "スカウトLv5")
        if (sco >= 7) out.add("《ファストアクション》" to "スカウトLv7")
        if (sco >= 9) out.add("《影走り》" to "スカウトLv9")
        if (sco >= 12) out.add("《トレジャーマスター》" to "スカウトLv12")
        if (sco >= 15) out.add("《匠の技》" to "スカウトLv15")

        if (ran >= 5) replaceOrAddLv5("ran", "《サバイバビリティ》", "レンジャーLv5")
        if (ran >= 7) out.add("《不屈》" to "レンジャーLv7")
        if (ran >= 9) out.add("《ポーションマスター》" to "レンジャーLv9")
        if (ran >= 12) out.add("《縮地》" to "レンジャーLv12")
        if (ran >= 15) out.add("《ランアンドガン》" to "レンジャーLv15")

        if (sag >= 5) replaceOrAddLv5("sag", "《鋭い目》", "セージLv5")
        if (sag >= 7) out.add("《弱点看破》" to "セージLv7")
        if (sag >= 9) out.add("《マナセーブ》" to "セージLv9")
        if (sag >= 12) out.add("《マナ耐性》" to "セージLv12")
        if (sag >= 15) out.add("《賢人の知恵》" to "セージLv15")
        return out
    }

    /**
     * 現在の冒険者レベル・技能レベルで実際に有効な戦闘特技一覧（上限超過枠・重複を厳密に除外）
     */
    fun effectiveCombatFeats(): List<String> {
        val advLv = adventurerLevel()
        val autoList = autoAcquiredFeats().map { it.first }
        val selected = mutableListOf<String>()

        if (featSlots.isNotEmpty()) {
            for (lv in FEAT_SLOT_LEVELS) {
                if (lv <= advLv) {
                    val v = featSlots[lv.toString()]?.trim().orEmpty()
                    if (v.isNotEmpty()) selected.add(v)
                }
            }
            if (skillLevel("lvBat") >= 1) {
                val bv = featSlots["bat"]?.trim().orEmpty()
                if (bv.isNotEmpty()) selected.add(Sw25Calc.upgradeBattleDancerExtraFeat(bv, advLv))
            }
        } else if (combatFeatsText.isNotBlank()) {
            val autoSet = autoList.map { it.removePrefix("《").removeSuffix("》").trim() }.toSet()
            val maxSelectable = FEAT_SLOT_LEVELS.count { it <= advLv } + (if (skillLevel("lvBat") >= 1) 1 else 0)
            val parsed = combatFeatsText
                .split("\n", "、", ",", "／")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .filter { token ->
                    val clean = token.removePrefix("《").removeSuffix("》").removePrefix("△").removePrefix("●").trim()
                    clean.isNotEmpty() && clean !in autoSet
                }
            selected.addAll(parsed.distinct().take(maxSelectable.coerceAtLeast(if (advLv > 0) 1 else 0)))
        }

        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (f in (selected + autoList)) {
            val cleanKey = f.removePrefix("《").removeSuffix("》").trim()
            if (cleanKey.isNotEmpty() && seen.add(cleanKey)) {
                result.add(if (f.startsWith("《") || f.startsWith("△") || f.startsWith("●")) f else "《$f》")
            }
        }
        return result
    }

    fun allFeatNamesCombined(): String = effectiveCombatFeats().joinToString("\n")

    fun extraSongSlotCount(): Int {
        val f = allFeatNamesCombined()
        return when {
            f.contains("呪歌追加Ⅲ") || f.contains("呪歌追加III") -> 3
            f.contains("呪歌追加Ⅱ") || f.contains("呪歌追加II") -> 2
            f.contains("呪歌追加Ⅰ") || f.contains("呪歌追加I") || f.contains("呪歌追加") -> 1
            else -> 0
        }
    }

    fun extraWarleaderSlotCount(): Int {
        val f = allFeatNamesCombined()
        return when {
            f.contains("鼓咆陣率追加Ⅲ") || f.contains("鼓咆陣率追加III") -> 3
            f.contains("鼓咆陣率追加Ⅱ") || f.contains("鼓咆陣率追加II") -> 2
            f.contains("鼓咆陣率追加Ⅰ") || f.contains("鼓咆陣率追加I") || f.contains("鼓咆陣率追加") -> 1
            else -> 0
        }
    }

    fun artSkillKeyFor(artKey: String): String = when (artKey) {
        "練技" -> "lvEnh"
        "呪歌", "終律" -> "lvBar"
        "騎芸" -> "lvRid"
        "賦術" -> "lvAlc"
        "鼓咆", "陣率" -> "lvWar"
        "相域" -> "lvGeo"
        else -> ""
    }

    /**
     * SW2.5 メイガスアーツ準拠：技能レベルごとに1つ習得できる技の厳密な最大枠数
     * （バードは呪歌+終律合計＝バードLv＋《呪歌追加》、ウォーリーダーは鼓咆+陣率合計＝ウォーリーダーLv＋《鼓咆陣率追加》）
     */
    fun maxArtSlots(artKey: String): Int {
        val canonicalKey = when (artKey) {
            "終律" -> "呪歌"
            "陣率" -> "鼓咆"
            else -> artKey
        }
        val skLv = skillLevel(artSkillKeyFor(canonicalKey))
        if (skLv <= 0) return 0
        return when (canonicalKey) {
            "呪歌" -> skLv + extraSongSlotCount()
            "鼓咆" -> skLv + extraWarleaderSlotCount()
            else -> skLv
        }
    }

    /**
     * 各習得枠（0始まり）の習得時点技能レベル（例: Lv5エンハンサーの枠#0..#3はLv1〜4枠、枠#4のみLv5解禁枠）
     */
    fun artSlotUnlockLevel(artKey: String, slotIndex: Int): Int {
        val canonicalKey = when (artKey) {
            "終律" -> "呪歌"
            "陣率" -> "鼓咆"
            else -> artKey
        }
        val skLv = skillLevel(artSkillKeyFor(canonicalKey))
        if (skLv <= 0) return 0
        return if (slotIndex < skLv) (slotIndex + 1) else skLv
    }

    /**
     * 実際に有効な習得済み練技・呪歌/終律・騎芸・賦術・鼓咆/陣率・相域リスト（上限枠数・段階レベル・前提・重複を厳密検証）
     */
    fun effectiveLearnedArts(artKey: String, masterArtsPool: List<MasterArt>? = null): List<String> {
        val canonicalKey = when (artKey) {
            "終律" -> "呪歌"
            "陣率" -> "鼓咆"
            else -> artKey
        }
        val maxSlots = maxArtSlots(canonicalKey)
        if (maxSlots <= 0) return emptyList()

        val rawCandidates = mutableListOf<String>()
        val fromMap = artSlots[canonicalKey]
        if (!fromMap.isNullOrEmpty()) {
            rawCandidates.addAll(fromMap)
        } else if (craftsText.isNotBlank()) {
            val acceptedTags = when (canonicalKey) {
                "呪歌" -> setOf("呪歌", "終律")
                "鼓咆" -> setOf("鼓咆", "陣率")
                else -> setOf(canonicalKey)
            }
            craftsText.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("[")) {
                    val tag = trimmed.substringAfter("[", "").substringBefore("]", "").trim()
                    val body = trimmed.substringAfter("]", "").trim()
                    if (tag in acceptedTags && body.isNotEmpty()) rawCandidates.add(body)
                }
            }
        }

        val byCleanName = masterArtsPool?.associateBy { it.name.removePrefix("【").removeSuffix("】").trim() }
        val seen = LinkedHashSet<String>()
        val valid = mutableListOf<String>()

        for ((idx, raw) in rawCandidates.withIndex()) {
            if (valid.size >= maxSlots || idx >= maxSlots) break
            val clean = raw.trim().removePrefix("【").removeSuffix("】").trim()
            if (clean.isEmpty()) continue
            if (clean in seen) continue
            if (byCleanName != null) {
                val ma = byCleanName[clean]
                if (ma != null) {
                    val unlockLv = artSlotUnlockLevel(canonicalKey, idx)
                    if (ma.level > unlockLv) continue
                    val prereq = extractArtPrerequisite(ma)
                    if (prereq != null && prereq !in seen) continue
                }
            }
            seen.add(clean)
            valid.add(clean)
        }
        return valid
    }

    // パッシブ特技ボーナス
    fun passiveFeatHpBonus(): Int {
        val all = allFeatNamesCombined()
        var b = 0
        if (all.contains("タフネス")) b += 15
        if (all.contains("頑強")) b += 15 // 《頑強》で+15
        if (all.contains("超頑強")) b += 15 // 《超頑強》でさらに+15
        return b
    }

    fun passiveFeatMpBonus(): Int {
        val all = allFeatNamesCombined()
        return if (all.contains("キャパシティ")) 15 else 0
    }

    fun passiveFeatEvasionBonus(): Int {
        val all = allFeatNamesCombined()
        return when {
            all.contains("回避行動Ⅱ") || all.contains("回避行動II") -> 2
            all.contains("回避行動") -> 1
            else -> 0
        }
    }

    fun passiveFeatResistBonus(): Int {
        val all = allFeatNamesCombined()
        return when {
            all.contains("抵抗強化Ⅱ") || all.contains("抵抗強化II") -> 2
            all.contains("抵抗強化Ⅰ") || all.contains("抵抗強化I") || all.contains("抵抗強化") -> 1
            else -> 0
        }
    }

    fun weaponMasteryDbBonus(weaponCategory: String): Int {
        if (weaponCategory.isBlank()) return 0
        val feats = allFeatNamesCombined()
        val aSet = Sw25EquipRules.extractMasteredCategories(feats, "武器", "A")
        val sSet = Sw25EquipRules.extractMasteredCategories(feats, "武器", "S")
        var b = 0
        if (weaponCategory in aSet) b += 1
        if (weaponCategory in sSet) b += 2
        return b
    }

    fun armorMasteryDefBonus(categories: Collection<String>): Int {
        val feats = allFeatNamesCombined()
        val aSet = Sw25EquipRules.extractMasteredCategories(feats, "防具", "A")
        val sSet = Sw25EquipRules.extractMasteredCategories(feats, "防具", "S")
        var b = 0
        for (cat in categories.toSet()) {
            if (cat.isBlank()) continue
            if (cat in aSet) b += 1
            if (cat in sSet) b += 2
        }
        return b
    }

    // 専用装飾品ボーナス（SW2.5ルール：HP最大+2、MP最大+2、重複不可）
    fun dedicatedAccessoryHpBonus(): Int =
        if (accessories.any { it.name.isNotBlank() && it.dedicatedType == "HP" }) 2 else 0

    fun dedicatedAccessoryMpBonus(): Int =
        if (accessories.any { it.name.isNotBlank() && it.dedicatedType == "MP" }) 2 else 0

    // 種族パッシブ補正（アーケインレリック完全対応）
    fun hasNoMp(): Boolean =
        race.contains("グラスランナー") || race.contains("アリーシャ") || race.contains("クリメノス") ||
            raceAbility.contains("マナ不干渉")

    fun raceMpBonus(): Int = when {
        race.contains("フロウライト") -> when {
            adventurerLevel() >= 11 -> 45
            adventurerLevel() >= 6 -> 30
            else -> 15
        }
        else -> 0
    }

    fun raceMndResistBonus(): Int = when {
        race.contains("シャドウ") && !race.contains("ナイトメア") -> if (adventurerLevel() >= 11) 6 else 4
        else -> 0
    }

    fun raceMagicPowerBonus(): Int = when {
        race.contains("ハイマン") -> if (adventurerLevel() >= 11) 2 else 1
        else -> 0
    }

    fun raceDefBonus(): Int {
        var b = 0
        if (race.contains("フロウライト")) {
            b += when {
                adventurerLevel() >= 11 -> 4
                adventurerLevel() >= 6 -> 3
                else -> 2
            }
        }
        // 有毛種リルドラケンは［鱗の皮膚］が［暖かき風］に変更されるため防護点+1を持たない（AR p.35）
        if (race.contains("リルドラケン") && !race.contains("有毛種")) {
            b += 1
        }
        // アビスボーン［奈落の落とし子／アビストランク］（AR p.8-9）
        if (race.contains("アビストランク") || raceAbility.contains("アビストランク")) {
            b += when {
                adventurerLevel() >= 11 -> 3
                adventurerLevel() >= 6 -> 2
                else -> 1
            }
        }
        return b
    }

    fun raceWeaponHitBonus(weapon: WeaponEntry): Int {
        var b = 0
        val lv = adventurerLevel()
        // ウィークリング（タンノズ）［甲殻の手］Lv6/Lv11強化（AR p.23）
        if ((race.contains("タンノズ") || raceAbility.contains("甲殻の手")) &&
            weapon.name in setOf("甲殻爪", "甲殻鋭爪", "甲殻剛爪", "甲殻烈爪", "甲殻烈爪（甲殻剛爪）")
        ) {
            if (lv >= 11) b += 2 else if (lv >= 6) b += 1
        }
        // アビスボーン［奈落の落とし子／アビスアイ］（AR p.8-9: Lv11以上で常時+2、Lv6〜10の開眼中は合計+2）
        if (race.contains("アビスアイ") || raceAbility.contains("アビスアイ")) {
            if (lv >= 11) {
                // NoteModifierParserで既に+1されていた場合は重複しないよう調整
                b += if (statusEffectNote.contains("[アビスアイ開眼ON]")) 1 else 2
            } else if (lv >= 6 && statusEffectNote.contains("[アビスアイ開眼ON]")) {
                b += 1
            }
        }
        return b
    }

    fun raceWeaponDbBonus(weapon: WeaponEntry): Int {
        val isRangedOrThrow = weapon.category in setOf("ボウ", "クロスボウ", "ガン", "投擲") ||
            weapon.usage.contains("投")
        if (isRangedOrThrow) return 0
        var b = 0
        val lv = adventurerLevel()
        // アビスボーン［奈落の落とし子／アビスアーム］（AR p.8-9: 腕を使う近接攻撃に+2 / Lv6:+3 / Lv11:+4）
        if ((race.contains("アビスアーム") || raceAbility.contains("アビスアーム")) &&
            !weapon.usage.contains("#")
        ) {
            b += when {
                lv >= 11 -> 4
                lv >= 6 -> 3
                else -> 2
            }
        }
        // ウィークリング（ミノタウロス）［剛力］（AR p.23: 用法2Hの近接武器で追加D+2 / Lv6:+4 / Lv11:+6）
        if ((race.contains("ミノタウロス") || raceAbility.contains("剛力")) &&
            weapon.usage in setOf("2H", "振2H", "突2H")
        ) {
            b += when {
                lv >= 11 -> 6
                lv >= 6 -> 4
                else -> 2
            }
        }
        return b
    }

    fun gloryHpBonus(): Int =
        if (accessories.any { it.name == "闘技王者のベルト" && !it.note.contains("@HP") }) 5 else 0

    fun gloryMpBonus(): Int =
        if (accessories.any { it.name == "魔闘のサークレット" && !it.note.contains("@MP") }) 5 else 0

    fun gloryVitResBonus(): Int =
        if (accessories.any { it.name == "黄金の月桂冠" && !it.note.contains("@生命抵抗") }) 1 else 0

    fun gloryMndResBonus(): Int = when {
        accessories.any { it.name in setOf("黄金の月桂冠", "白銀の月桂冠") && !it.note.contains("@精神抵抗") } -> 1
        else -> 0
    }

    fun maxHp(): Int =
        vit() + adventurerLevel() * 3 + passiveFeatHpBonus() + dedicatedAccessoryHpBonus() + gloryHpBonus() + globalAtMods().hpMod + hpAdd

    fun maxMp(): Int {
        if (hasNoMp()) return 0
        return mnd() + magicLvSum() * 3 + raceMpBonus() + passiveFeatMpBonus() + dedicatedAccessoryMpBonus() + gloryMpBonus() + familiarConfig.sharedMpPool + globalAtMods().mpMod + mpAdd
    }

    fun vitResist(): Int = adventurerLevel() + vitB() + passiveFeatResistBonus() + gloryVitResBonus() + globalAtMods().vitResMod + vitResistAdd
    fun mndResist(): Int = adventurerLevel() + mndB() + raceMndResistBonus() + passiveFeatResistBonus() + gloryMndResBonus() + globalAtMods().mndResMod + mndResistAdd

    fun monsterKnowledgeBase(): Int {
        val bestLv = maxOf(skillLevel("lvSag"), skillLevel("lvRid"))
        return if (bestLv > 0) bestLv + intB() else 0
    }

    fun monsterKnowledge(): Int = monsterKnowledgeBase() + monsterLoreAdd + packKnoAdd + globalAtMods().monsterLoreMod

    fun hasEvenGloveEquipped(): Boolean =
        accessories.any { it.name.contains("イーブングラブ") } ||
            weapons.any { it.name.contains("イーブングラブ") }

    fun hasLetterDanceShoesEquipped(): Boolean =
        accessories.any { it.name.contains("文字舞いの靴") && !it.note.contains("@回避") }

    fun effectiveWarriorSkillLevel(skillKey: String): Int {
        val raw = skillLevel(skillKey)
        return if (hasEvenGloveEquipped() && skillKey in setOf("lvFig", "lvGra", "lvFen", "lvSho")) 1 else raw
    }

    fun isSentinelOrHigherRank(): Boolean =
        honor >= 1000 ||
            adventurerRank.contains("センチネル") ||
            adventurerRank.contains("ハイペリオン") ||
            adventurerRank.contains("始まりの剣")

    fun hasWarBannerEmblem(): Boolean =
        weapons.any { it.note.contains("戦旗章") } ||
            honorItems.any { it.name.contains("戦旗章") } ||
            ownedInventory.any { it.quantity > 0 && it.name.contains("戦旗章") }

    fun hasShieldEmblem(): Boolean =
        armors.any { it.note.contains("盾徽章") || it.note.contains("軍師盾") } ||
            honorItems.any { it.name.contains("盾徽章") } ||
            ownedInventory.any { it.quantity > 0 && it.name.contains("盾徽章") }

    fun hasWarleaderEmblemEquippedOrOwned(): Boolean =
        hasWarBannerEmblem() || hasShieldEmblem() ||
            accessories.any { it.name.contains("軍師徽章") } ||
            ownedInventory.any { it.quantity > 0 && it.name.contains("軍師徽章") } ||
            itemsText.contains("軍師徽章")

    fun hasTacticianInitiative(): Boolean {
        if (skillLevel("lvWar") <= 0) return false
        val kohoArts = (artSlots["鼓咆"].orEmpty() + artSlots["陣率"].orEmpty())
        return kohoArts.any { it.contains("軍師の知略") } ||
            craftsText.contains("軍師の知略") ||
            effectiveLearnedArts("鼓咆").any { it.contains("軍師の知略") }
    }

    fun isUsingTacticianInitiative(): Boolean {
        if (!hasTacticianInitiative()) return false
        val std = maxOf(skillLevel("lvSco"), skillLevel("lvWar")) + agiB()
        val tac = skillLevel("lvWar") + intB() + 1
        return tac > std
    }

    fun initiativeBase(): Int {
        val bestLv = maxOf(skillLevel("lvSco"), skillLevel("lvWar"))
        val stdBase = if (bestLv > 0) bestLv + agiB() else 0
        val tacBase = if (hasTacticianInitiative()) skillLevel("lvWar") + intB() + 1 else 0
        return maxOf(stdBase, tacBase)
    }

    /**
     * メイガスアーツ p.20 冒険者ランクと指揮範囲表（＋p.23〈戦旗章〉による指揮範囲ランク+1対応）
     */
    fun warleaderCommandRangeMeters(): Pair<String, Int> {
        val rankTiers = listOf(
            "ランクなし" to 5,
            "ダガー" to 10,
            "レイピア" to 20,
            "ブロードソード" to 30,
            "フランベルジュ" to 40,
            "センチネル" to 50,
            "ハイペリオン" to 100,
            "始まりの剣" to 200
        )
        val totalH = honor
        val rk = adventurerRank
        val baseIdx = when {
            rk.contains("始まりの剣") || totalH >= 5000 -> 7
            rk.contains("ハイペリオン") || totalH >= 2000 -> 6
            rk.contains("センチネル") || totalH >= 1000 -> 5
            rk.contains("フランベルジュ") || totalH >= 500 -> 4
            rk.contains("ブロードソード") || totalH >= 200 -> 3
            rk.contains("レイピア") || totalH >= 100 -> 2
            rk.contains("ダガー") || totalH >= 50 -> 1
            else -> 0
        }
        val starCount = Regex("★\\s*([0-9]+)").find(rk)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: rk.count { it == '★' }
        val bannerShift = if (hasWarBannerEmblem()) 1 else 0
        return if (baseIdx + bannerShift >= 7) {
            val extraStars = starCount + (if (baseIdx == 7 && bannerShift > 0) 1 else 0)
            val m = 200 + extraStars * 100
            val starLbl = if (extraStars > 0) "★$extraStars" else ""
            "始まりの剣$starLbl${if (bannerShift > 0) "(戦旗章+1)" else ""}" to m
        } else {
            val (rName, m) = rankTiers[baseIdx + bannerShift]
            "$rName${if (bannerShift > 0) "(戦旗章+1)" else ""}" to m
        }
    }

    /**
     * メイガスアーツ p.160-161 バード用ペット有効リスト（Lv3:1匹 / Lv5:2匹 / Lv7:3匹）
     */
    fun effectiveBardPets(): List<String> {
        val maxPets = BardPetRuleCatalog.maxPetSlots(skillLevel("lvBar"))
        if (maxPets <= 0) return emptyList()
        val combined = mutableListOf<String>()
        combined.addAll(bardPets.filter { it in BardPetRuleCatalog.PET_KINDS })
        for (inv in ownedInventory.filter { it.quantity > 0 }) {
            for (k in BardPetRuleCatalog.PET_KINDS) {
                if (inv.name.contains("バード用ペット（$k）") || inv.name.contains("ペット($k)")) {
                    repeat(inv.quantity.coerceAtMost(3)) {
                        if (combined.size < maxPets && k !in combined) combined.add(k)
                    }
                }
            }
        }
        for (k in BardPetRuleCatalog.PET_KINDS) {
            if (itemsText.contains("バード用ペット（$k）") && k !in combined) {
                combined.add(k)
            }
        }
        return combined.take(maxPets)
    }

    fun gloryInitiativeBonus(): Int = when {
        accessories.any { it.name == "黄金の月桂冠" && !it.note.contains("@先制") } -> 2
        accessories.any { it.name in setOf("青銅の月桂冠", "白銀の月桂冠") && !it.note.contains("@先制") } -> 1
        else -> 0
    }

    fun hasFeilastenDualPairEquipped(): Boolean =
        Sw25EquipRules.hasAmbidexterity(this) &&
            weapons.any { it.name == "ファイラステン・ロングソード" } &&
            weapons.any { it.name == "ファイラステン・ショートソード" }

    fun initiative(): Int = initiativeBase() + gloryInitiativeBonus() + initiativeAdd + packAgiAdd + globalAtMods().initiativeMod

    fun moveSpeed(): Int = (agi() + mobilityAdd + globalAtMods().moveMod).coerceAtLeast(0)
    fun limitMove(): Int = minOf(3, moveSpeed())
    fun dashMove(): Int = moveSpeed() * 3

    fun magicPower(skillKey: String): Int {
        val lv = skillLevel(skillKey)
        return if (lv > 0) lv + intB() + raceMagicPowerBonus() + globalAtMods().magicPowerMod else 0
    }

    /**
     * 武器ごとの命中力算出（専用武器の器用度+2、`@命中`、行限定 `#器用度` `#命中` を反映）
     */
    fun calcWeaponHit(weapon: WeaponEntry): Int {
        val at = globalAtMods()
        val rowHash = NoteModifierParser.parseRowHash(weapon.note)
        val effDex = rowHash.resolveStat("dex", dex()) + (if (weapon.isDedicated) 2 else 0)
        val effDexB = effDex / 6
        val isGun = weapon.category == "ガン" || weapon.category.equals("Gun", ignoreCase = true)
        val lv = if (isGun) {
            if (effectiveWarriorSkillLevel("lvSho") > 0 && skillLevel("lvMag") > 0) effectiveWarriorSkillLevel("lvSho") else 0
        } else {
            effectiveWarriorSkillLevel(weapon.skillKey)
        }
        val stableFeetBonus = if (Sw25EquipRules.isThrowWeapon(weapon.name, weapon.note) &&
            accessories.any { it.name == "ステイブルフィート" && !it.note.contains("@命中") }
        ) 1 else 0
        val feilastenHitBonus = if (hasFeilastenDualPairEquipped() &&
            weapon.name in setOf("ファイラステン・ロングソード", "ファイラステン・ショートソード")
        ) 1 else 0
        return (if (lv > 0) lv + effDexB else 0) + weapon.hitMod + stableFeetBonus + feilastenHitBonus + raceWeaponHitBonus(weapon) + at.hitMod + rowHash.hitDelta
    }

    fun calcWeaponEffectiveReqStrLimit(weapon: WeaponEntry): Int {
        val at = globalAtMods()
        val rowHash = NoteModifierParser.parseRowHash(weapon.note)
        val effStr = rowHash.resolveStat("str", str()) + at.weaponReqStrLimitMod
        return if (weapon.skillKey == "lvFen") {
            Sw25EquipRules.fencerReqStrLimit(this, effStr)
        } else {
            effStr
        }
    }

    fun calcWeaponEffectiveK(weapon: WeaponEntry): Int =
        (weapon.k + NoteModifierParser.parseRowHash(weapon.note).kDelta).coerceIn(0, 100)

    fun calcWeaponEffectiveCrit(weapon: WeaponEntry): Int {
        val rowHash = NoteModifierParser.parseRowHash(weapon.note)
        val isGun = weapon.category == "ガン" || weapon.category.equals("Gun", ignoreCase = true)
        val fencerEligible = !isGun &&
            weapon.skillKey == "lvFen" &&
            skillLevel("lvFen") > 0 &&
            weapon.reqStr <= calcWeaponEffectiveReqStrLimit(weapon)
        val fencerBonus = if (fencerEligible) -1 else 0
        return (weapon.critical + fencerBonus + rowHash.critDelta).coerceAtLeast(3)
    }

    /**
     * 武器ごとの追加ダメージ算出（`BasicCombatEngine` 互換シグネチャ維持）
     * - 〈ガン〉: 魔動機術の魔力（マギテックLv + 知力B） + 追加D + 《武器習熟/ガン》
     * - 〈クロスボウ〉: シューターLv + 追加D + 《武器習熟/クロスボウ》（筋力ボーナスを加えない！）
     * - その他: 使用技能Lv + 筋力B + 追加D + 《武器習熟》
     */
    fun calcWeaponDb(weapon: WeaponEntry): Int {
        val at = globalAtMods()
        val rowHash = NoteModifierParser.parseRowHash(weapon.note)
        val masteryBonus = weaponMasteryDbBonus(weapon.category)
        val isGun = weapon.category == "ガン" || weapon.category.equals("Gun", ignoreCase = true)
        val isCrossbow = weapon.category == "クロスボウ" || weapon.category.equals("Crossbow", ignoreCase = true)
        return when {
            isGun -> {
                val magLv = skillLevel("lvMag")
                val effIntB = rowHash.resolveStat("int", intel()) / 6
                (if (magLv > 0) magLv + effIntB + raceMagicPowerBonus() + at.magicPowerMod else 0) +
                    weapon.extraDb + masteryBonus + at.dbMod + rowHash.dbDelta
            }
            isCrossbow -> {
                val shoLv = effectiveWarriorSkillLevel(if (weapon.skillKey == "lvSho") "lvSho" else weapon.skillKey)
                shoLv + weapon.extraDb + masteryBonus + at.dbMod + rowHash.dbDelta
            }
            else -> {
                val effStrB = rowHash.resolveStat("str", str()) / 6
                val skLv = effectiveWarriorSkillLevel(weapon.skillKey)
                val scaleTailBonus = if (weapon.name == "尻尾" && armors.any { it.equipped && it.name == "スケイルガード" }) 1 else 0
                val bloodIronBonus = if (accessories.any { it.name == "血鉄の腕輪" && !it.note.contains("@追加D") }) 1 else 0
                (if (skLv > 0) skLv + effStrB else 0) + weapon.extraDb + masteryBonus + scaleTailBonus + bloodIronBonus + raceWeaponDbBonus(weapon) + at.dbMod + rowHash.dbDelta
            }
        }
    }

    /**
     * 防具チェック合算行の（回避力, 防護点）算出（フェンサー必筋半分・グラップラー/バトルダンサー防具制限・マナコート等に対応）
     */
    fun calcArmorComboEvaAndDef(combo: ArmorComboEntry): Pair<Int, Int> {
        val at = globalAtMods()
        val rowHash = NoteModifierParser.parseRowHash(combo.note)
        val selectedArmors = combo.checkedIndices.mapNotNull { idx ->
            armors.getOrNull(idx)?.takeIf { it.name.isNotBlank() || it.defPoint != 0 || it.evaMod != 0 }
        }
        val anyDedicated = selectedArmors.any { it.isDedicated }
        val effAgi = rowHash.resolveStat("agi", agi()) + (if (anyDedicated) 2 else 0)
        val effAgiB = effAgi / 6
        val effStr = rowHash.resolveStat("str", str())
        val fenLimit = Sw25EquipRules.fencerReqStrLimit(this, effStr)

        val canUseGrapOrBat = selectedArmors.none { it.category == "盾" } &&
            selectedArmors.all {
                it.name.isBlank() || Sw25EquipRules.isGrapplerCompatibleArmor(it.name, it.category, it.note)
            }
        val canUseFencer = selectedArmors.all { it.name.isBlank() || it.reqStr <= fenLimit }
        val canUseGeneral = selectedArmors.all { it.name.isBlank() || it.reqStr <= effStr }
        val hasShooterArt = allFeatNamesCombined().contains("射手の体術")

        val evaSkillLv = when (combo.skillKey) {
            "none" -> 0
            "auto" -> {
                val validLevels = mutableListOf<Int>()
                if (canUseGeneral) validLevels.add(effectiveWarriorSkillLevel("lvFig"))
                if (canUseGrapOrBat && canUseGeneral) {
                    validLevels.add(effectiveWarriorSkillLevel("lvGra"))
                    validLevels.add(skillLevel("lvBat"))
                }
                if (canUseFencer) validLevels.add(effectiveWarriorSkillLevel("lvFen"))
                if (hasShooterArt && canUseGeneral) validLevels.add(effectiveWarriorSkillLevel("lvSho"))
                validLevels.maxOrNull() ?: 0
            }
            "lvGra", "lvBat" -> if (canUseGrapOrBat && canUseGeneral) skillLevel(combo.skillKey) else 0
            "lvFen" -> if (canUseFencer) skillLevel("lvFen") else 0
            "lvSho" -> if (hasShooterArt && canUseGeneral) skillLevel("lvSho") else 0
            else -> if (canUseGeneral) skillLevel(combo.skillKey) else 0
        }

        val evaBase = if (evaSkillLv > 0) evaSkillLv + effAgiB else 0
        val armorEvaSum = selectedArmors.sumOf { it.evaMod }
        val shoesPen = if (hasLetterDanceShoesEquipped()) -1 else 0
        val bmWeaponEvaBonus = (if (weapons.any { it.name in setOf("バタフライダガー", "エルエレナ・ケープ", "エルエレナ・ダンスケープ") && !it.note.contains("@回避") }) 1 else 0) +
            (if (hasFeilastenDualPairEquipped()) 1 else 0)
        val totalEva = evaBase + armorEvaSum + shoesPen + bmWeaponEvaBonus + passiveFeatEvasionBonus() + at.evaMod + rowHash.evaDelta

        val armorDefSum = selectedArmors.sumOf { a ->
            when (a.name) {
                "マナコート" -> if (a.defPoint == 0) intB().coerceIn(0, 6) else a.defPoint
                "マナコートプラス" -> if (a.defPoint == 0) intB().coerceIn(0, 8) else a.defPoint
                else -> a.defPoint
            }
        }
        val corsetBonus = if (skillLevel("lvBat") >= 3 &&
            accessories.any { it.name == "レースアップコルセット" && !it.note.contains("@防護") }
        ) 1 else 0
        val masteryDef = armorMasteryDefBonus(selectedArmors.filter { it.name.isNotBlank() }.map { it.category })
        val staffDefBonus = if (weapons.any {
                (it.name in setOf("オークスタッフ", "アイアンバンド", "デンスオークスタッフ", "ポーラースタッフ") ||
                    (it.name == "ウォースペード" && it.usage.contains("杖"))) && !it.note.contains("@防護")
            }) 1 else 0
        val gloryBeltDef = if (accessories.any { it.name == "闘技王者のベルト" && !it.note.contains("@防護") }) 1 else 0
        val totalDef = armorDefSum + corsetBonus + gloryBeltDef + staffDefBonus + raceDefBonus() + masteryDef + at.defMod + rowHash.defDelta
        return totalEva to totalDef
    }

    fun usedHonorPoints(): Int =
        Sw25Calc.rankCost(adventurerRank) +
            Sw25Calc.barbarosRankCost(barbarosRank) +
            honorItems.sumOf { it.points } +
            dishonorOffset

    fun remainingHonorPoints(): Int = honor - usedHonorPoints()

    // ==================== 所持品・購入済み装備判定ヘルパー ====================
    fun ownedWeaponQuantity(mw: MasterWeapon): Int {
        if (mw.name in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES || (mw.price != null && mw.price == 0)) {
            return 99
        }
        return ownedInventory
            .filter { it.quantity > 0 && (it.itemId == mw.id || (it.kind == "weapon" && it.name == mw.name)) }
            .sumOf { it.quantity }
    }

    fun ownedArmorQuantity(ma: MasterArmor): Int {
        val targetKind = if (ma.displayCategory == "盾") "shield" else "armor"
        return ownedInventory
            .filter {
                it.quantity > 0 && (it.itemId == ma.id ||
                    ((it.kind == targetKind || it.kind == "armor") && it.name == ma.name))
            }
            .sumOf { it.quantity }
    }

    fun ownedAccessoryQuantity(ma: MasterAccessory): Int =
        ownedInventory
            .filter {
                it.quantity > 0 && (it.itemId == ma.id ||
                    (it.name == ma.name && it.kind in setOf("accessory", "skill_item", "gear")))
            }
            .sumOf { it.quantity }

    fun primaryDefensePair(): Pair<Int, Int> {
        val combo = armorCombos.firstOrNull() ?: ArmorComboEntry(checkedIndices = armors.indices.toList())
        return calcArmorComboEvaAndDef(combo)
    }

    fun partyRoleBadge(): String {
        val maxWar = listOf("lvFig", "lvGra", "lvBat", "lvFen").maxOfOrNull { skillLevel(it) } ?: 0
        val sho = skillLevel("lvSho")
        val maxMag = MAGIC_SKILL_KEYS.maxOfOrNull { skillLevel(it) } ?: 0
        val bar = skillLevel("lvBar")
        return when {
            maxWar > 0 && maxMag > 0 && sho == 0 -> "魔法戦士"
            sho > 0 && skillLevel("lvMag") > 0 -> "銃手"
            sho > 0 && sho >= maxWar -> "射手"
            skillLevel("lvPri") > 0 && skillLevel("lvPri") >= maxWar -> "神官・回復"
            bar > 0 && bar >= maxWar -> "吟遊詩人"
            maxMag > 0 && maxMag > maxWar -> "魔導師"
            skillLevel("lvGra") > 0 && skillLevel("lvGra") >= maxWar -> "拳闘士"
            skillLevel("lvFen") > 0 && skillLevel("lvFen") >= maxWar -> "軽戦士"
            skillLevel("lvBat") > 0 && skillLevel("lvBat") >= maxWar -> "戦舞士"
            maxWar > 0 -> "前衛戦士"
            else -> "冒険者"
        }
    }

    fun isFrontlinePreferred(): Boolean {
        val meleeLv = listOf("lvFig", "lvGra", "lvBat", "lvFen").maxOfOrNull { skillLevel(it) } ?: 0
        val rangedOrPureMage = maxOf(skillLevel("lvSho"), MAGIC_SKILL_KEYS.maxOfOrNull { skillLevel(it) } ?: 0)
        return meleeLv > 0 && meleeLv >= rangedOrPureMage
    }

    /**
     * 習得している冒険者技能（未習得時は一般技能）のうち最もレベルが高い技能名を返す
     */
    fun highestSkillLabel(includeLevel: Boolean = true): String {
        val active = SKILL_DEFS.mapNotNull { def ->
            val lv = skillLevel(def.key)
            if (lv > 0) def.name to lv else null
        }
        if (active.isNotEmpty()) {
            val maxLv = active.maxOf { it.second }
            val topNames = active.filter { it.second == maxLv }.map { it.first }
            val joined = when {
                topNames.size == 1 -> topNames[0]
                topNames.size == 2 -> "${topNames[0]}・${topNames[1]}"
                else -> "${topNames[0]}・${topNames[1]}他"
            }
            return if (includeLevel) "$joined Lv.$maxLv" else joined
        }
        val topCommon = commonSkills.filter { it.name.isNotBlank() && it.level > 0 }.maxByOrNull { it.level }
        if (topCommon != null) {
            return if (includeLevel) "${topCommon.name} Lv.${topCommon.level}" else topCommon.name
        }
        return ""
    }

    fun learnedSkillsCompactSummary(maxItems: Int = 4): String {
        val active = SKILL_DEFS.mapNotNull { def ->
            val lv = skillLevel(def.key)
            if (lv > 0) "${def.name}$lv" else null
        }
        if (active.isEmpty()) return "技能未習得"
        val head = active.take(maxItems).joinToString(" / ")
        return if (active.size > maxItems) "$head 他${active.size - maxItems}" else head
    }

    fun primaryActionSummary(): String {
        val validWeapon = weapons.firstOrNull { it.name.isNotBlank() && it.name != "パンチ" }
            ?: weapons.firstOrNull { it.name.isNotBlank() }
        val topMagicKey = MAGIC_SKILL_KEYS.filter { skillLevel(it) > 0 }.maxByOrNull { magicPower(it) }
        val parts = mutableListOf<String>()
        if (validWeapon != null && (validWeapon.name != "パンチ" || topMagicKey == null)) {
            val hit = calcWeaponHit(validWeapon)
            val k = calcWeaponEffectiveK(validWeapon)
            val c = calcWeaponEffectiveCrit(validWeapon)
            val db = calcWeaponDb(validWeapon)
            val dbStr = if (db >= 0) "+$db" else "$db"
            parts.add("⚔${validWeapon.name}(${validWeapon.usage}) 命+$hit k$k@$c$dbStr")
        }
        if (topMagicKey != null) {
            val skName = SKILL_DEF_MAP[topMagicKey]?.name ?: "魔法"
            parts.add("✦${skName}魔力${magicPower(topMagicKey)}")
        }
        val comp = companionCompactSummary()
        if (comp.isNotBlank()) {
            parts.add(comp)
        }
        return if (parts.isEmpty()) "装備・魔法未設定" else parts.joinToString(" ｜ ")
    }

    fun hasOpbProfile(): Boolean =
        opbEnvironment.isNotBlank() || opbChildhood.isNotBlank() ||
            personalityCreed1.isNotBlank() || personalityPride.isNotBlank() ||
            swordGraceEnabled || swordGracePhrase.isNotBlank()

    fun opbStandpointBadge(): String =
        if (isVagrant || allowVagrantFeats) "🦅ヴァグランツ" else "🗡冒険者"

    fun opbCompactCardSummary(leftNeighborName: String = ""): String {
        val lines = mutableListOf<String>()
        val st = opbStandpointBadge()
        val typePart = if (opbCategoryType.isNotBlank()) " ｜ $opbCategoryType" else ""
        val provPart = if (opbProvenanceNote.isNotBlank()) " $opbProvenanceNote" else ""
        lines.add("$st$typePart$provPart")
        if (opbEnvironment.isNotBlank() || opbReason.isNotBlank()) {
            val envStr = if (opbEnvironment.isNotBlank()) "環境:$opbEnvironment" else ""
            val rsnStr = if (opbReason.isNotBlank()) "理由:$opbReason" else ""
            lines.add(listOf(envStr, rsnStr).filter { it.isNotBlank() }.joinToString(" ／ "))
        }
        if (personalityCreed1.isNotBlank() || personalityPride.isNotBlank() || neighborRelation.isNotBlank()) {
            val creeds = listOf(personalityCreed1, personalityCreed2).filter { it.isNotBlank() }.joinToString("・")
            val cPart = if (creeds.isNotBlank()) "信条:$creeds" else ""
            val pPart = if (personalityPride.isNotBlank()) "矜持:$personalityPride" else ""
            val nLabel = if (leftNeighborName.isNotBlank()) "左隣($leftNeighborName)" else "左隣"
            val rPart = if (neighborRelation.isNotBlank()) "$nLabel:$neighborRelation" else ""
            lines.add(listOf(cPart, pPart, rPart).filter { it.isNotBlank() }.joinToString(" ｜ "))
        }
        if (swordGraceEnabled || swordGracePhrase.isNotBlank()) {
            val status = when {
                !swordGraceEnabled -> "剣の恩寵:OFF"
                swordGraceAvailable -> "✨剣の恩寵:使用可(+4/+2)"
                else -> "剣の恩寵:消費済"
            }
            val phrasePreview = if (swordGracePhrase.isNotBlank()) " ${swordGracePhrase}" else ""
            lines.add("$status$phrasePreview")
        }
        return lines.joinToString("\n")
    }

    fun companionCompactSummary(): String {
        val tags = mutableListOf<String>()
        if (mountConfig.enabled && mountConfig.mountId.isNotBlank()) {
            val mLabel = mountConfig.customName.ifBlank {
                mountConfig.mountId.substringAfterLast("_").replace("-", " ")
            }
            tags.add("🐎騎獣:$mLabel")
        }
        if (golemConfig.enabled && golemConfig.golemMonsterId.isNotBlank()) {
            val gInfo = GolemRuleCatalog.materialInfoFor(golemConfig.golemMonsterId)
            val gLabel = golemConfig.customName.ifBlank { gInfo?.golemName ?: "ゴーレム" }
            val enhCnt = if (golemConfig.useSuperiorMaterial) golemConfig.enhanceItems.size else 0
            val enhSuffix = if (enhCnt > 0) "(強化×$enhCnt)" else ""
            tags.add("🗿$gLabel$enhSuffix")
        }
        if (undeadConfig.enabled && undeadConfig.undeadMonsterId.isNotBlank()) {
            val uInfo = UndeadRuleCatalog.specFor(undeadConfig.undeadMonsterId)
            val uLabel = undeadConfig.customName.ifBlank { uInfo?.undeadName ?: "アンデッド" }
            tags.add("💀$uLabel")
        }
        val activePets = effectiveBardPets()
        if (activePets.isNotEmpty()) {
            tags.add("🐦ペット:${activePets.joinToString("・")}")
        }
        if (familiarConfig.enabled && familiarConfig.familiarMonsterId.isNotBlank()) {
            val fLabel = familiarConfig.customName.ifBlank {
                val tier = if (familiarConfig.isTier2) "Ⅱ" else ""
                "使い魔$tier(${familiarConfig.animalKind})"
            }
            tags.add("🐈$fLabel")
        }
        if (doorImpConfig.enabled) {
            val dLabel = doorImpConfig.customName.ifBlank { "扉の小魔(${doorImpConfig.personality})" }
            tags.add("😈${dLabel}")
        }
        if (bottleDollConfig.owned) {
            tags.add("🧪ボトルドール:${bottleDollConfig.name}(Lv${bottleDollConfig.level})")
        }
        return tags.joinToString(" ")
    }

    fun formatOwnedInventorySummary(): String {
        if (ownedInventory.isEmpty()) return ""
        return ownedInventory
            .filter { it.quantity > 0 }
            .joinToString("\n") { e ->
                if (e.quantity > 1) "${e.name} ×${e.quantity}" else e.name
            }
    }

    companion object {
        const val CAT_WARRIOR = "戦士系技能"
        const val CAT_MAGIC = "魔法使い系技能"
        const val CAT_OTHER = "その他系技能"

        val ACCESSORY_SLOTS = listOf("頭", "顔", "耳", "首", "背中", "右手", "左手", "腰", "足", "他")

        val FEAT_SLOT_LEVELS = listOf(1, 3, 5, 7, 9, 11, 13, 15, 16, 17)

        val MAGIC_SKILL_KEYS = listOf(
            "lvSor", "lvCon", "lvPri", "lvMag", "lvFai", "lvDru", "lvDem", "lvAby", "lvBib", "lvWit"
        )

        val SKILL_DEFS = listOf(
            SkillDef("lvFig", "ファイター", CAT_WARRIOR, "A"),
            SkillDef("lvGra", "グラップラー", CAT_WARRIOR, "A"),
            SkillDef("lvBat", "バトルダンサー", CAT_WARRIOR, "A"),
            SkillDef("lvVit", "ヴァイタルスミス", CAT_WARRIOR, "B"),
            SkillDef("lvFen", "フェンサー", CAT_WARRIOR, "B"),
            SkillDef("lvSho", "シューター", CAT_WARRIOR, "B"),
            SkillDef("lvSor", "ソーサラー", CAT_MAGIC, "A"),
            SkillDef("lvCon", "コンジャラー", CAT_MAGIC, "A"),
            SkillDef("lvPri", "プリースト", CAT_MAGIC, "A"),
            SkillDef("lvMag", "マギテック", CAT_MAGIC, "A"),
            SkillDef("lvFai", "フェアリーテイマー", CAT_MAGIC, "A"),
            SkillDef("lvDru", "ドルイド", CAT_MAGIC, "A"),
            SkillDef("lvDem", "デーモンルーラー", CAT_MAGIC, "A"),
            SkillDef("lvAby", "アビスゲイザー", CAT_MAGIC, "A"),
            SkillDef("lvBib", "ビブリオマンサー", CAT_MAGIC, "A"),
            SkillDef("lvWit", "ウィッチ", CAT_MAGIC, "A"),
            SkillDef("lvSco", "スカウト", CAT_OTHER, "B"),
            SkillDef("lvRan", "レンジャー", CAT_OTHER, "B"),
            SkillDef("lvSag", "セージ", CAT_OTHER, "B"),
            SkillDef("lvEnh", "エンハンサー", CAT_OTHER, "B"),
            SkillDef("lvBar", "バード", CAT_OTHER, "B"),
            SkillDef("lvRid", "ライダー", CAT_OTHER, "B"),
            SkillDef("lvAlc", "アルケミスト", CAT_OTHER, "B"),
            SkillDef("lvGeo", "ジオマンサー", CAT_OTHER, "B"),
            SkillDef("lvWar", "ウォーリーダー", CAT_OTHER, "B"),
            SkillDef("lvDar", "ダークハンター", CAT_OTHER, "B"),
            SkillDef("lvPhy", "フィジカルマスター", CAT_OTHER, "B")
        )

        val ALL_SKILL_KEYS: List<Pair<String, String>> = SKILL_DEFS.map { it.key to it.name }
        val SKILL_DEF_MAP: Map<String, SkillDef> = SKILL_DEFS.associateBy { it.key }

        fun defaultAccessories(): List<AccessoryEntry> =
            ACCESSORY_SLOTS.map { AccessoryEntry(slot = it) }

        fun extractArtPrerequisite(art: MasterArt): String? {
            if (art.extJson.isBlank() || art.extJson == "{}") return null
            return try {
                val obj = JSONObject(art.extJson)
                val ridePre = obj.optJSONObject("ride_art_info")?.optString("prerequisite", "")?.trim().orEmpty()
                val warPre = obj.optJSONObject("warleader_info")?.optString("prerequisite", "")?.trim().orEmpty()
                val raw = ridePre.ifEmpty { warPre }.removePrefix("【").removeSuffix("】").trim()
                if (raw.isEmpty() || raw == "なし" || raw == "null" || raw == "-") null else raw
            } catch (_: Exception) {
                null
            }
        }
    }
}

object CharacterRepository {
    /**
     * 旧データまたは外部ゆとシートⅡJSON読込時（`inventoryInitialized == false`）に、
     * 現在装備している武器・防具・装飾品を自動的に所持インベントリへ初期登録する
     */
    fun migrateLegacyInventoryIfNeeded(context: Context, sheet: CharacterSheet): CharacterSheet {
        if (sheet.inventoryInitialized) return sheet
        val db = Sw25Database.getInstance(context)
        val catalog = db.loadShopCatalogItems()
        val inv = sheet.ownedInventory.toMutableList()

        fun addCount(name: String, preferredKinds: Set<String>, fallbackKind: String, fallbackCat: String) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed == "武器" || trimmed in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES) return
            val matched = catalog.firstOrNull { it.name == trimmed && it.kind in preferredKinds }
                ?: catalog.firstOrNull { it.name == trimmed }
            val itemId = matched?.id ?: "legacy_${fallbackKind}_$trimmed"
            val idx = inv.indexOfFirst { it.itemId == itemId || (it.name == trimmed && it.kind == (matched?.kind ?: fallbackKind)) }
            if (idx >= 0) {
                val cur = inv[idx]
                inv[idx] = cur.copy(quantity = cur.quantity + 1)
            } else {
                inv.add(
                    OwnedItemEntry(
                        itemId = itemId,
                        name = trimmed,
                        kind = matched?.kind ?: fallbackKind,
                        subCategory = matched?.subCategoryJa ?: fallbackCat,
                        unitPrice = matched?.basePrice ?: 0,
                        quantity = 1
                    )
                )
            }
        }

        // 同一武器の複数用法(1H両/2H)で2重計上しないよう、同一名で用法が異なる場合は1本として登録
        val weaponCounts = mutableMapOf<String, MutableList<String>>()
        sheet.weapons.forEach { w ->
            if (w.name.isNotBlank() && w.name != "武器" && w.name !in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES) {
                weaponCounts.getOrPut(w.name) { mutableListOf() }.add(w.usage)
            }
        }
        weaponCounts.forEach { (wName, usages) ->
            val sameUsageMax = usages.groupingBy { it }.eachCount().values.maxOrNull() ?: 1
            repeat(sameUsageMax) {
                addCount(wName, setOf("weapon"), "weapon", "ソード")
            }
        }

        sheet.armors.forEach { a ->
            if (a.name.isNotBlank()) {
                val isShield = a.category == "盾"
                addCount(
                    a.name,
                    if (isShield) setOf("shield") else setOf("armor"),
                    if (isShield) "shield" else "armor",
                    a.category
                )
            }
        }

        sheet.accessories.forEach { acc ->
            if (acc.name.isNotBlank()) {
                addCount(acc.name, setOf("accessory", "skill_item", "gear"), "accessory", acc.slot)
            }
        }

        return sheet.copy(ownedInventory = inv, inventoryInitialized = true)
    }

    fun loadAll(context: Context): List<CharacterSheet> {
        val db = Sw25Database.getInstance(context)
        return db.loadCharacterJsons().mapNotNull { raw ->
            try {
                val parsed = YutoSheetConverter.fromJsonString(raw)
                if (!parsed.inventoryInitialized) {
                    val migrated = migrateLegacyInventoryIfNeeded(context, parsed)
                    db.upsertCharacterJson(migrated.id, migrated.characterName, YutoSheetConverter.toJson(migrated).toString())
                    migrated
                } else {
                    parsed
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    fun upsert(context: Context, sheet: CharacterSheet): List<CharacterSheet> {
        val ready = if (sheet.inventoryInitialized) sheet else migrateLegacyInventoryIfNeeded(context, sheet)
        Sw25Database.getInstance(context).upsertCharacterJson(
            id = ready.id,
            name = ready.characterName,
            json = YutoSheetConverter.toJson(ready).toString()
        )
        return loadAll(context)
    }

    fun nowTimestamp(): String =
        SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.JAPAN).format(Date())

    /**
     * 戦闘中のピンゾロ（1ゾロ）発生時に該当PCへ自動的に +50 EXP を加算し、増減ログへ記帳して永続化
     */
    fun recordCombatFumbleExp(context: Context, sheetId: String, rollContext: String): CharacterSheet? {
        if (sheetId.isBlank()) return null
        val target = loadAll(context).firstOrNull { it.id == sheetId } ?: return null
        val updated = target.withAppendedAssetLog(
            timestamp = nowTimestamp(),
            source = "自動/戦闘",
            expDelta = 50,
            moneyDelta = 0,
            reason = "ピンゾロ(1ゾロ)自動失敗ボーナス [$rollContext]",
            newFumbleExp = target.fumbleExp + 50
        )
        upsert(context, updated)
        PresetRepository.onCharacterSaved(context, updated)
        return updated
    }

    /**
     * 戦闘勝利時の報酬経験点・戦利品売却Gを該当PCへ加算し、増減ログへ記帳して永続化
     */
    fun recordBattleReward(
        context: Context,
        sheetId: String,
        addExp: Int,
        addMoney: Int,
        reason: String
    ): CharacterSheet? {
        if (sheetId.isBlank() || (addExp == 0 && addMoney == 0)) return null
        val target = loadAll(context).firstOrNull { it.id == sheetId } ?: return null
        val updated = target.withAppendedAssetLog(
            timestamp = nowTimestamp(),
            source = "自動/戦闘報酬",
            expDelta = addExp,
            moneyDelta = addMoney,
            reason = reason,
            newEarnedExp = target.earnedExp + addExp,
            newMoney = target.money + addMoney
        )
        upsert(context, updated)
        PresetRepository.onCharacterSaved(context, updated)
        return updated
    }

    fun loadPartyMembers(context: Context): List<CharacterSheet> =
        loadAll(context).filter { it.inParty }

    fun setPartyMembership(context: Context, id: String, inParty: Boolean): List<CharacterSheet> {
        val all = loadAll(context)
        val target = all.firstOrNull { it.id == id } ?: return all
        return upsert(context, target.copy(inParty = inParty))
    }

    fun setSwordGraceAvailability(context: Context, sheetId: String, available: Boolean): CharacterSheet? {
        if (sheetId.isBlank()) return null
        val target = loadAll(context).firstOrNull { it.id == sheetId } ?: return null
        val updated = target.copy(swordGraceEnabled = true, swordGraceAvailable = available)
        upsert(context, updated)
        return updated
    }

    fun delete(context: Context, id: String): List<CharacterSheet> {
        Sw25Database.getInstance(context).deleteCharacterById(id)
        return loadAll(context)
    }
}
