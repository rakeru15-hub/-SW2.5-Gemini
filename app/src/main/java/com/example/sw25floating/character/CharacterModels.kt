package com.example.sw25floating.character

import android.content.Context
import com.example.sw25floating.data.MasterRace
import com.example.sw25floating.data.Sw25Database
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

data class SkillDef(
    val key: String,
    val name: String,
    val category: String,
    val expTable: String
)

/**
 * SW2.5 経験点表（テーブルA/B）および ETポイント割り振り（p.54）計算エンジン
 */
object Sw25Calc {
    // 累積必要経験点（Lv0〜Lv17）
    val EXP_TABLE_A = intArrayOf(
        0, 1000, 2000, 3500, 5000, 7000, 9500, 12500, 16500, 21500, 27500,
        35000, 44000, 54500, 66500, 80000, 95000, 111500
    )
    val EXP_TABLE_B = intArrayOf(
        0, 500, 1500, 2500, 4000, 5500, 7500, 10000, 13000, 17000, 22000,
        28000, 35500, 44500, 55000, 67000, 80500, 95500
    )

    fun cumulativeExp(expTable: String, level: Int): Int {
        val lv = level.coerceIn(0, 17)
        return if (expTable == "A") EXP_TABLE_A[lv] else EXP_TABLE_B[lv]
    }

    fun nextLevelDiffExp(expTable: String, currentLevel: Int): Int? {
        if (currentLevel < 0 || currentLevel >= 15) return null
        val table = if (expTable == "A") EXP_TABLE_A else EXP_TABLE_B
        return table[currentLevel + 1] - table[currentLevel]
    }

    /**
     * "2d+6" -> Pair(2, 6), "1d" -> Pair(1, 0)
     */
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

    /**
     * SW2.5 エピックトレジャリー(ET p.54) A〜F決定表のポイント算出
     * 範囲外の場合は null（ゆとシートⅡの「×」表示相当）
     */
    fun calcEtStatPoint(diceExpr: String, statDiceVal: Int): Int? {
        val (diceCount, fixedBonus) = parseDiceSpec(diceExpr)
        val raw = statDiceVal - fixedBonus
        return if (diceCount == 1) {
            when (raw) {
                1 -> -15
                2 -> -10
                3 -> -5
                4 -> 5
                5 -> 10
                6 -> 15
                else -> null
            }
        } else {
            when (raw) {
                2 -> -25
                3 -> -20
                4 -> -15
                5 -> -10
                6 -> -5
                7 -> 0
                8 -> 5
                9 -> 10
                10 -> 20
                11 -> 40
                12 -> 70
                else -> null
            }
        }
    }

    /**
     * SW2.5 ET p.54 人間（冒険者生まれ）基礎能力値 技・体・心 2d表のポイント算出
     */
    fun calcEtAdventurerBasePoint(val2d: Int): Int? = when (val2d) {
        2 -> -100
        3 -> -80
        4 -> -60
        5 -> -40
        6 -> -20
        7 -> 0
        8 -> 20
        9 -> 40
        10 -> 70
        11 -> 110
        12 -> 160
        else -> null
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

    /**
     * ETポイント割り振りの初期平均値（合計Ptが0以下になる初期値）を返す
     */
    fun defaultEtInitialValues(race: MasterRace?): List<Int> {
        val specs = race?.diceList() ?: listOf("2d", "2d", "2d", "2d", "2d", "2d")
        var toggle1dUpper = false
        return specs.map { spec ->
            val (cnt, bonus) = parseDiceSpec(spec)
            if (cnt == 1) {
                // 1dは3(-5pt)と4(+5pt)を交互に割り当てて合計0pt近くに揃える
                val raw = if (toggle1dUpper) 4 else 3
                toggle1dUpper = !toggle1dUpper
                raw + bonus
            } else {
                7 + bonus // 2dの7は 0pt
            }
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
    val weapons: List<WeaponEntry> = listOf(WeaponEntry(name = "ロングソード", usage = "1H両", reqStr = 13, k = 13, critical = 10)),
    val armors: List<ArmorEntry> = listOf(ArmorEntry(name = "ソフトレザー", category = "非金属鎧", reqStr = 1, defPoint = 2)),
    val accessories: List<AccessoryEntry> = defaultAccessories(),
    val commonSkills: List<CommonSkillEntry> = emptyList(),
    val monsterLoreAdd: Int = 0,
    val initiativeAdd: Int = 0,
    val mobilityAdd: Int = 0,
    val packTecAdd: Int = 0,
    val packAgiAdd: Int = 0,
    val packObsAdd: Int = 0,
    val packKnoAdd: Int = 0,
    val pointBuyMode: String = "et_normal"
) {
    fun dexBaseOnly(): Int = sttBaseTec + sttBaseA + sttGrowA
    fun agiBaseOnly(): Int = sttBaseTec + sttBaseB + sttGrowB
    fun strBaseOnly(): Int = sttBasePhy + sttBaseC + sttGrowC
    fun vitBaseOnly(): Int = sttBasePhy + sttBaseD + sttGrowD
    fun intBaseOnly(): Int = sttBaseSpi + sttBaseE + sttGrowE
    fun mndBaseOnly(): Int = sttBaseSpi + sttBaseF + sttGrowF

    fun dex(): Int = dexBaseOnly() + sttAddA
    fun agi(): Int = agiBaseOnly() + sttAddB
    fun str(): Int = strBaseOnly() + sttAddC
    fun vit(): Int = vitBaseOnly() + sttAddD
    fun intel(): Int = intBaseOnly() + sttAddE
    fun mnd(): Int = mndBaseOnly() + sttAddF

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

    fun remainingExp(): Int = exp - usedExp()

    // 種族パッシブ補正（SW2.5公式ルール準拠）
    fun hasNoMp(): Boolean = race.contains("グラスランナー")

    fun raceMpBonus(): Int = when {
        race.contains("フロウライト") -> when {
            adventurerLevel() >= 11 -> 45
            adventurerLevel() >= 6 -> 30
            else -> 15
        }
        else -> 0
    }

    fun raceMndResistBonus(): Int = when {
        race.contains("シャドウ") -> if (adventurerLevel() >= 11) 6 else 4
        else -> 0
    }

    fun raceMagicPowerBonus(): Int = when {
        race.contains("ハイマン") -> if (adventurerLevel() >= 11) 2 else 1
        else -> 0
    }

    fun raceDefBonus(): Int = when {
        race.contains("フロウライト") -> when {
            adventurerLevel() >= 11 -> 4
            adventurerLevel() >= 6 -> 3
            else -> 2
        }
        race.contains("リルドラケン") -> 1
        else -> 0
    }

    fun maxHp(): Int = vit() + adventurerLevel() * 3 + hpAdd

    fun maxMp(): Int {
        if (hasNoMp()) return 0
        return mnd() + magicLvSum() * 3 + raceMpBonus() + mpAdd
    }

    fun vitResist(): Int = adventurerLevel() + vitB() + vitResistAdd
    fun mndResist(): Int = adventurerLevel() + mndB() + raceMndResistBonus() + mndResistAdd

    fun monsterKnowledgeBase(): Int {
        val bestLv = maxOf(skillLevel("lvSag"), skillLevel("lvRid"))
        return if (bestLv > 0) bestLv + intB() else 0
    }

    fun monsterKnowledge(): Int = monsterKnowledgeBase() + monsterLoreAdd + packKnoAdd

    fun initiativeBase(): Int {
        val bestLv = maxOf(skillLevel("lvSco"), skillLevel("lvWar"))
        return if (bestLv > 0) bestLv + agiB() else 0
    }

    fun initiative(): Int = initiativeBase() + initiativeAdd + packAgiAdd

    fun moveSpeed(): Int = (agi() + mobilityAdd).coerceAtLeast(0)
    fun limitMove(): Int = minOf(3, moveSpeed())
    fun dashMove(): Int = moveSpeed() * 3

    fun magicPower(skillKey: String): Int {
        val lv = skillLevel(skillKey)
        return if (lv > 0) lv + intB() + raceMagicPowerBonus() else 0
    }

    fun calcWeaponHit(weapon: WeaponEntry): Int {
        val lv = skillLevel(weapon.skillKey)
        return if (lv > 0) lv + dexB() + weapon.hitMod else weapon.hitMod
    }

    fun calcWeaponDb(weapon: WeaponEntry): Int {
        val isGun = weapon.category.contains("ガン") || weapon.category.equals("Gun", ignoreCase = true)
        return if (isGun) {
            val magLv = skillLevel("lvMag")
            (if (magLv > 0) magLv + intB() + raceMagicPowerBonus() else 0) + weapon.extraDb
        } else {
            skillLevel(weapon.skillKey) + strB() + weapon.extraDb
        }
    }

    companion object {
        const val CAT_WARRIOR = "戦士系技能"
        const val CAT_MAGIC = "魔法使い系技能"
        const val CAT_OTHER = "その他系技能"

        val ACCESSORY_SLOTS = listOf("頭", "顔", "耳", "首", "背中", "右手", "左手", "腰", "足", "他")

        val MAGIC_SKILL_KEYS = listOf(
            "lvSor", "lvCon", "lvPri", "lvMag", "lvFai", "lvDru", "lvDem", "lvAby", "lvBib", "lvWit"
        )

        val SKILL_DEFS = listOf(
            // 戦士系技能 (6)
            SkillDef("lvFig", "ファイター", CAT_WARRIOR, "A"),
            SkillDef("lvGra", "グラップラー", CAT_WARRIOR, "A"),
            SkillDef("lvBat", "バトルダンサー", CAT_WARRIOR, "A"),
            SkillDef("lvVit", "ヴァイタルスミス", CAT_WARRIOR, "B"),
            SkillDef("lvFen", "フェンサー", CAT_WARRIOR, "B"),
            SkillDef("lvSho", "シューター", CAT_WARRIOR, "B"),
            // 魔法使い系技能 (10)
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
            // その他系技能 (11)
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
