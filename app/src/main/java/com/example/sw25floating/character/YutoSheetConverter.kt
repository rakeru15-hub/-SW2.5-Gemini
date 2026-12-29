package com.example.sw25floating.character

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * ゆとシートⅡ for SW2.5 互換JSON ⇔ CharacterSheet 相互変換
 */
object YutoSheetConverter {

    private val SKILL_NAME_TO_KEY: Map<String, String> =
        CharacterSheet.ALL_SKILL_KEYS.associate { (k, v) -> v to k }

    private val SKILL_KEY_TO_NAME: Map<String, String> =
        CharacterSheet.ALL_SKILL_KEYS.toMap()

    fun toJson(s: CharacterSheet): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("group", s.group)
        put("tags", s.tags)
        put("characterName", s.characterName)
        put("aka", s.aka)
        put("akaRuby", s.akaRuby)
        put("playerName", s.playerName)
        put("history0Exp", s.exp)
        put("expTotal", s.exp)
        put("expRest", s.remainingExp())
        put("level", s.adventurerLevel())
        put("history0Money", s.money)
        put("money", s.money)
        put("deposit", s.deposit)
        put("debt", s.debt)
        put("history0Honor", s.honor)
        put("honor", s.honor)
        put("dishonor", s.dishonor)
        put("adventurerRank", s.adventurerRank)
        put("history0Note", s.regulationNote)

        put("race", s.race)
        put("raceAbility", s.raceAbility)
        put("age", s.age)
        put("gender", s.gender)
        put("sin", s.sin)
        put("birth", s.birth)
        put("faith", s.faith)

        put("sttBaseTec", s.sttBaseTec)
        put("sttBasePhy", s.sttBasePhy)
        put("sttBaseSpi", s.sttBaseSpi)
        put("sttBaseA", s.sttBaseA)
        put("sttBaseB", s.sttBaseB)
        put("sttBaseC", s.sttBaseC)
        put("sttBaseD", s.sttBaseD)
        put("sttBaseE", s.sttBaseE)
        put("sttBaseF", s.sttBaseF)
        put("sttPreGrowA", s.sttGrowA)
        put("sttPreGrowB", s.sttGrowB)
        put("sttPreGrowC", s.sttGrowC)
        put("sttPreGrowD", s.sttGrowD)
        put("sttPreGrowE", s.sttGrowE)
        put("sttPreGrowF", s.sttGrowF)
        put("sttAddA", s.sttAddA)
        put("sttAddB", s.sttAddB)
        put("sttAddC", s.sttAddC)
        put("sttAddD", s.sttAddD)
        put("sttAddE", s.sttAddE)
        put("sttAddF", s.sttAddF)

        put("vitResistAdd", s.vitResistAdd)
        put("mndResistAdd", s.mndResistAdd)
        put("hpAdd", s.hpAdd)
        put("mpAdd", s.mpAdd)

        put("monsterLoreAdd", s.monsterLoreAdd)
        put("initiativeAdd", s.initiativeAdd)
        put("mobilityAdd", s.mobilityAdd)
        put("packTecAdd", s.packTecAdd)
        put("packAgiAdd", s.packAgiAdd)
        put("packObsAdd", s.packObsAdd)
        put("packKnoAdd", s.packKnoAdd)
        put("pointBuyMode", s.pointBuyMode)

        s.skills.forEach { (k, v) -> if (v > 0) put(k, v) }

        val validCommon = s.commonSkills.filter { it.name.isNotBlank() }
        put("commonSkills", JSONArray().apply { validCommon.forEach { put(it.toJson()) } })
        put("commonClassNum", validCommon.size)
        validCommon.forEachIndexed { idx, entry ->
            val n = idx + 1
            put("commonClass$n", entry.name)
            put("lvCommon$n", entry.level)
        }
        val syncedCommonText = if (validCommon.isNotEmpty()) {
            validCommon.joinToString(" / ") { "${it.name} ${it.level}" }
        } else {
            s.commonClassesText
        }
        put("commonClassesText", syncedCommonText)

        put("combatFeatsText", s.combatFeatsText)
        put("mysticArtsText", s.mysticArtsText)
        put("craftsText", s.craftsText)
        put("languagesText", s.languagesText)
        put("statusEffectNote", s.statusEffectNote)
        put("items", s.itemsText)
        put("honorItemsText", s.honorItemsText)
        put("freeNote", s.appearanceMemo)
        put("sessionHistoryText", s.sessionHistoryText)

        put("weapons", JSONArray().apply { s.weapons.forEach { put(it.toJson()) } })
        put("armors", JSONArray().apply { s.armors.forEach { put(it.toJson()) } })
        put("accessories", JSONArray().apply { s.accessories.forEach { put(it.toJson()) } })

        // ゆとシートⅡフラットキー互換出力
        put("weaponNum", s.weapons.size)
        s.weapons.forEachIndexed { i, w ->
            val n = i + 1
            put("weapon${n}Name", w.name)
            put("weapon${n}Usage", w.usage)
            put("weapon${n}Reqd", w.reqStr)
            put("weapon${n}Acc", w.hitMod)
            put("weapon${n}Rate", w.k)
            put("weapon${n}Crit", w.critical)
            put("weapon${n}Dmg", w.extraDb)
            put("weapon${n}Category", w.category)
            put("weapon${n}Class", SKILL_KEY_TO_NAME[w.skillKey] ?: "ファイター")
            put("weapon${n}Note", w.note)
        }
        put("armourNum", s.armors.size)
        s.armors.forEachIndexed { i, a ->
            val n = i + 1
            put("armour${n}Name", a.name)
            put("armour${n}Category", a.category)
            put("armour${n}Reqd", a.reqStr)
            put("armour${n}Eva", a.evaMod)
            put("armour${n}Def", a.defPoint)
            put("armour${n}Note", a.note)
        }
    }

    fun fromJsonString(raw: String): CharacterSheet = fromJson(JSONObject(raw))

    fun fromJson(obj: JSONObject): CharacterSheet {
        fun intVal(vararg keys: String): Int {
            for (k in keys) {
                if (obj.has(k) && !obj.isNull(k)) {
                    val s = obj.optString(k, "").trim()
                    s.toIntOrNull()?.let { return it }
                    return obj.optInt(k, 0)
                }
            }
            return 0
        }

        val skillMap = mutableMapOf<String, Int>()
        CharacterSheet.ALL_SKILL_KEYS.forEach { (key, _) ->
            val lv = intVal(key)
            if (lv > 0) skillMap[key] = lv
        }

        // 一般技能の復元（配列 -> ゆとシートⅡフラットキー -> 旧テキスト の順でフォールバック）
        val commonList = mutableListOf<CommonSkillEntry>()
        val commonArr = obj.optJSONArray("commonSkills")
        if (commonArr != null && commonArr.length() > 0) {
            for (i in 0 until commonArr.length()) {
                commonArr.optJSONObject(i)?.let {
                    val e = CommonSkillEntry.fromJson(it)
                    if (e.name.isNotBlank()) commonList.add(e)
                }
            }
        }
        if (commonList.isEmpty()) {
            val maxCommon = intVal("commonClassNum").coerceIn(10, 20)
            for (n in 1..maxCommon) {
                val cName = obj.optString("commonClass$n", "").trim()
                if (cName.isNotBlank()) {
                    val cLv = intVal("lvCommon$n").let { if (it <= 0) 1 else it }
                    commonList.add(CommonSkillEntry(cName, cLv))
                }
            }
        }
        val legacyCommonText = obj.optString("commonClassesText", "").trim()
        if (commonList.isEmpty() && legacyCommonText.isNotBlank()) {
            legacyCommonText.split("/", "／", "\n", "、", ",").forEach { token ->
                val t = token.trim()
                if (t.isNotBlank()) {
                    val trailingDigits = t.takeLastWhile { it.isDigit() }
                    val lv = trailingDigits.toIntOrNull() ?: 1
                    val namePart = t.removeSuffix(trailingDigits).removeSuffix("Lv").removeSuffix("lv").removeSuffix(":").trim()
                    if (namePart.isNotBlank()) {
                        commonList.add(CommonSkillEntry(namePart, lv.coerceIn(1, 15)))
                    }
                }
            }
        }

        val defaultMainSkill = listOf("lvFig", "lvGra", "lvBat", "lvFen", "lvSho", "lvMag")
            .maxByOrNull { skillMap[it] ?: 0 } ?: "lvFig"

        val weaponList = mutableListOf<WeaponEntry>()
        val weaponsArr = obj.optJSONArray("weapons")
        if (weaponsArr != null && weaponsArr.length() > 0) {
            for (i in 0 until weaponsArr.length()) {
                weaponsArr.optJSONObject(i)?.let { weaponList.add(WeaponEntry.fromJson(it)) }
            }
        } else {
            val maxW = intVal("weaponNum").coerceIn(6, 12)
            for (n in 1..maxW) {
                val name = obj.optString("weapon${n}Name", "")
                if (name.isNotBlank()) {
                    val clsName = obj.optString("weapon${n}Class", "").trim()
                    val mappedSkill = SKILL_NAME_TO_KEY[clsName] ?: defaultMainSkill
                    weaponList.add(
                        WeaponEntry(
                            name = name,
                            usage = obj.optString("weapon${n}Usage", "1H"),
                            reqStr = intVal("weapon${n}Reqd"),
                            hitMod = intVal("weapon${n}Acc"),
                            k = intVal("weapon${n}Rate").let { if (it == 0) 10 else it }.coerceIn(0, 100),
                            critical = intVal("weapon${n}Crit").let { if (it == 0) 10 else it }.coerceAtLeast(3),
                            extraDb = intVal("weapon${n}Dmg", "weapon${n}Damage"),
                            category = obj.optString("weapon${n}Category", "ソード"),
                            skillKey = mappedSkill,
                            note = obj.optString("weapon${n}Note", "")
                        )
                    )
                }
            }
        }
        if (weaponList.isEmpty()) {
            weaponList.add(WeaponEntry(name = "ロングソード", usage = "1H両", reqStr = 13, k = 13, critical = 10))
        }

        val armorList = mutableListOf<ArmorEntry>()
        val armorsArr = obj.optJSONArray("armors")
        if (armorsArr != null && armorsArr.length() > 0) {
            for (i in 0 until armorsArr.length()) {
                armorsArr.optJSONObject(i)?.let { armorList.add(ArmorEntry.fromJson(it)) }
            }
        } else {
            val maxA = intVal("armourNum").coerceIn(3, 8)
            for (n in 1..maxA) {
                val name = obj.optString("armour${n}Name", "")
                if (name.isNotBlank()) {
                    armorList.add(
                        ArmorEntry(
                            name = name,
                            category = obj.optString("armour${n}Category", "非金属鎧"),
                            reqStr = intVal("armour${n}Reqd"),
                            evaMod = intVal("armour${n}Eva"),
                            defPoint = intVal("armour${n}Def"),
                            note = obj.optString("armour${n}Note", "")
                        )
                    )
                }
            }
        }
        if (armorList.isEmpty()) {
            armorList.add(ArmorEntry(name = "ソフトレザー", category = "非金属鎧", defPoint = 2))
        }

        val accList = mutableListOf<AccessoryEntry>()
        val accArr = obj.optJSONArray("accessories")
        if (accArr != null && accArr.length() > 0) {
            for (i in 0 until accArr.length()) {
                accArr.optJSONObject(i)?.let { accList.add(AccessoryEntry.fromJson(it)) }
            }
        }
        if (accList.isEmpty()) accList.addAll(CharacterSheet.defaultAccessories())

        // ゆとシートⅡの combatFeatsLv1..Lv17 からの自動補完
        var combatFeatsText = obj.optString("combatFeatsText", "")
        if (combatFeatsText.isBlank()) {
            val extracted = listOf(1, 3, 5, 7, 9, 11, 13, 15, 16, 17)
                .mapNotNull { lv -> obj.optString("combatFeatsLv$lv", "").takeIf { it.isNotBlank() } }
            if (extracted.isNotEmpty()) combatFeatsText = extracted.joinToString("\n")
        }

        val hasExpKey = obj.has("history0Exp") || obj.has("expTotal")
        val parsedExp = if (hasExpKey) intVal("history0Exp", "expTotal") else 3000

        return CharacterSheet(
            id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
            group = obj.optString("group", "pc"),
            tags = obj.optString("tags", ""),
            characterName = obj.optString("characterName", "名称未入力").ifBlank { "名称未入力" },
            aka = obj.optString("aka", ""),
            akaRuby = obj.optString("akaRuby", ""),
            playerName = obj.optString("playerName", ""),
            exp = parsedExp,
            money = intVal("history0Money", "money"),
            deposit = intVal("deposit"),
            debt = intVal("debt"),
            honor = intVal("history0Honor", "honor"),
            dishonor = intVal("dishonor"),
            adventurerRank = obj.optString("adventurerRank", ""),
            regulationNote = obj.optString("history0Note", ""),
            race = obj.optString("race", "人間").ifBlank { "人間" },
            raceAbility = obj.optString("raceAbility", ""),
            age = obj.optString("age", ""),
            gender = obj.optString("gender", ""),
            sin = intVal("sin"),
            birth = obj.optString("birth", ""),
            faith = obj.optString("faith", ""),
            sttBaseTec = intVal("sttBaseTec").let { if (!obj.has("sttBaseTec")) 7 else it },
            sttBasePhy = intVal("sttBasePhy").let { if (!obj.has("sttBasePhy")) 7 else it },
            sttBaseSpi = intVal("sttBaseSpi").let { if (!obj.has("sttBaseSpi")) 7 else it },
            sttBaseA = intVal("sttBaseA"),
            sttBaseB = intVal("sttBaseB"),
            sttBaseC = intVal("sttBaseC"),
            sttBaseD = intVal("sttBaseD"),
            sttBaseE = intVal("sttBaseE"),
            sttBaseF = intVal("sttBaseF"),
            sttGrowA = intVal("sttPreGrowA", "sttGrowA", "sttHistGrowA"),
            sttGrowB = intVal("sttPreGrowB", "sttGrowB", "sttHistGrowB"),
            sttGrowC = intVal("sttPreGrowC", "sttGrowC", "sttHistGrowC"),
            sttGrowD = intVal("sttPreGrowD", "sttGrowD", "sttHistGrowD"),
            sttGrowE = intVal("sttPreGrowE", "sttGrowE", "sttHistGrowE"),
            sttGrowF = intVal("sttPreGrowF", "sttGrowF", "sttHistGrowF"),
            sttAddA = intVal("sttAddA"),
            sttAddB = intVal("sttAddB"),
            sttAddC = intVal("sttAddC"),
            sttAddD = intVal("sttAddD"),
            sttAddE = intVal("sttAddE"),
            sttAddF = intVal("sttAddF"),
            vitResistAdd = intVal("vitResistAdd"),
            mndResistAdd = intVal("mndResistAdd"),
            hpAdd = intVal("hpAdd"),
            mpAdd = intVal("mpAdd"),
            skills = skillMap,
            commonClassesText = if (commonList.isNotEmpty()) {
                commonList.joinToString(" / ") { "${it.name} ${it.level}" }
            } else {
                legacyCommonText
            },
            combatFeatsText = combatFeatsText,
            mysticArtsText = obj.optString("mysticArtsText", ""),
            craftsText = obj.optString("craftsText", ""),
            languagesText = obj.optString("languagesText", ""),
            statusEffectNote = obj.optString("statusEffectNote", ""),
            itemsText = obj.optString("items", ""),
            honorItemsText = obj.optString("honorItemsText", ""),
            appearanceMemo = obj.optString("freeNote", ""),
            sessionHistoryText = obj.optString("sessionHistoryText", ""),
            weapons = weaponList,
            armors = armorList,
            accessories = accList,
            commonSkills = commonList,
            monsterLoreAdd = intVal("monsterLoreAdd"),
            initiativeAdd = intVal("initiativeAdd"),
            mobilityAdd = intVal("mobilityAdd"),
            packTecAdd = intVal("packTecAdd"),
            packAgiAdd = intVal("packAgiAdd"),
            packObsAdd = intVal("packObsAdd"),
            packKnoAdd = intVal("packKnoAdd"),
            pointBuyMode = obj.optString("pointBuyMode", "et_normal").ifBlank { "et_normal" }
        )
    }
}
