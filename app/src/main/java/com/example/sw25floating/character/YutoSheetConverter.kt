package com.example.sw25floating.character

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * ゆとシートⅡ for SW2.5 互換JSON ⇔ CharacterSheet 双方向完全変換
 */
object YutoSheetConverter {

    private val SKILL_NAME_TO_KEY: Map<String, String> =
        CharacterSheet.ALL_SKILL_KEYS.associate { (k, v) -> v to k }

    private val SKILL_KEY_TO_NAME: Map<String, String> =
        CharacterSheet.ALL_SKILL_KEYS.toMap()

    private val YUTO_ACC_SLOT_MAP = listOf(
        "頭" to "Head",
        "顔" to "Face",
        "耳" to "Ear",
        "首" to "Neck",
        "背中" to "Back",
        "右手" to "HandR",
        "左手" to "HandL",
        "腰" to "Waist",
        "足" to "Leg",
        "他" to "Other"
    )

    private val ART_YUTO_PREFIX = listOf(
        "練技" to "craftEnhance",
        "呪歌" to "craftSong",
        "終律" to "craftFinal",
        "騎芸" to "craftRiding",
        "賦術" to "craftAlchemy",
        "鼓咆" to "craftCommand",
        "陣率" to "craftSetup",
        "相域" to "craftGeomancy"
    )

    fun toJson(s: CharacterSheet): JSONObject = JSONObject().apply {
        put("system", "sw2.5")
        put("id", s.id)
        put("group", s.group)
        put("tags", s.tags)
        put("characterName", s.characterName)
        put("aka", s.aka)
        put("akaRuby", s.akaRuby)
        put("playerName", s.playerName)
        val authoritativeExp = s.initialExp + s.earnedExp + s.fumbleExp
        val finalExp = if (s.initialExp == 3000 && s.earnedExp == 0 && s.fumbleExp == 0 && s.exp != 3000) s.exp else authoritativeExp
        put("history0Exp", s.initialExp)
        put("expTotal", finalExp)
        put("expRest", finalExp - s.usedExp())
        put("sw25InitialExp", s.initialExp)
        put("sw25EarnedExp", s.earnedExp)
        put("sw25FumbleExp", s.fumbleExp)
        put("history1Exp", s.earnedExp + s.fumbleExp)
        put("historyNum", if (s.earnedExp + s.fumbleExp != 0) 1 else 0)
        put("sw25AssetLogs", JSONArray().apply { s.assetLogs.take(200).forEach { put(it.toJson()) } })
        put("level", s.adventurerLevel())
        put("history0Money", s.money)
        put("money", s.money)
        put("deposit", s.deposit)
        put("debt", s.debt)
        put("history0Honor", s.honor)
        put("honor", s.honor)
        put("dishonor", s.dishonor)
        put("honorOffset", s.dishonorOffset)
        put("adventurerRank", s.adventurerRank)
        put("rank", s.adventurerRank)
        put("rankBarbaros", s.barbarosRank)
        put("barbarosRank", s.barbarosRank)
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
        put("allowVagrantFeats", s.allowVagrantFeats)
        put("showUnmetRequirements", s.showUnmetRequirements)
        put("disableAutoRaceLang", s.disableAutoRaceLang)
        if (s.disableAutoRaceLang) put("languageAutoOff", 1)

        s.skills.forEach { (k, v) -> if (v > 0) put(k, v) }

        // 一般技能
        val validCommon = s.commonSkills.filter { it.name.isNotBlank() }
        put("commonSkills", JSONArray().apply { validCommon.forEach { put(it.toJson()) } })
        put("commonClassNum", validCommon.size)
        validCommon.forEachIndexed { idx, entry ->
            val n = idx + 1
            put("commonClass$n", entry.name)
            put("lvCommon$n", entry.level)
        }
        put(
            "commonClassesText",
            if (validCommon.isNotEmpty()) validCommon.joinToString(" / ") { "${it.name} ${it.level}" }
            else s.commonClassesText
        )

        // 戦闘特技枠 + ゆとシートⅡ combatFeatsLv* キー
        val featObj = JSONObject()
        s.featSlots.forEach { (slotKey, featName) ->
            if (featName.isNotBlank()) {
                featObj.put(slotKey, featName)
                val cleanYutoFeat = featName.removePrefix("《").removeSuffix("》")
                if (slotKey == "bat") {
                    put("combatFeatsLv1bat", cleanYutoFeat)
                } else {
                    put("combatFeatsLv$slotKey", cleanYutoFeat)
                }
            }
        }
        put("featSlots", featObj)

        val combinedFeatsLines = (
            s.featSlots.entries
                .sortedBy { if (it.key == "bat") 2 else (it.key.toIntOrNull() ?: 99) * 10 }
                .mapNotNull { it.value.takeIf { v -> v.isNotBlank() } } +
                s.autoAcquiredFeats().map { it.first }
            ).distinct()
        put(
            "combatFeatsText",
            if (combinedFeatsLines.isNotEmpty()) combinedFeatsLines.joinToString("\n") else s.combatFeatsText
        )

        // 練技・呪歌・騎芸・賦術・鼓咆・相域 枠
        val artsObj = JSONObject()
        s.artSlots.forEach { (artType, list) ->
            val cleanList = list.filter { it.isNotBlank() }
            if (cleanList.isNotEmpty()) {
                artsObj.put(artType, JSONArray().apply { cleanList.forEach { put(it) } })
            }
        }
        put("artSlots", artsObj)
        ART_YUTO_PREFIX.forEach { (artType, prefix) ->
            s.artSlots[artType]?.forEachIndexed { idx, name ->
                if (name.isNotBlank()) {
                    put("$prefix${idx + 1}", name.removePrefix("【").removeSuffix("】"))
                }
            }
        }
        val combinedCrafts = s.artSlots.entries.flatMap { (t, list) ->
            list.filter { it.isNotBlank() }.map { "[$t] $it" }
        }
        put("craftsText", if (combinedCrafts.isNotEmpty()) combinedCrafts.joinToString("\n") else s.craftsText)
        put("mysticArtsText", s.mysticArtsText)

        // 言語リスト + ゆとシートⅡ language1..N
        val validLangs = s.languages.filter { it.name.isNotBlank() }
        put("languages", JSONArray().apply { validLangs.forEach { put(it.toJson()) } })
        put("languageNum", validLangs.size)
        validLangs.forEachIndexed { idx, lang ->
            val n = idx + 1
            put("language$n", lang.name)
            if (lang.speak) put("language${n}Talk", "on")
            if (lang.read) put("language${n}Read", "on")
        }
        put(
            "languagesText",
            if (validLangs.isNotEmpty()) {
                validLangs.joinToString(" / ") { l ->
                    val mode = listOfNotNull(if (l.speak) "会話" else null, if (l.read) "読文" else null).joinToString("・")
                    if (mode.isNotEmpty()) "${l.name}（$mode）" else l.name
                }
            } else {
                s.languagesText
            }
        )

        put("statusEffectNote", s.statusEffectNote)
        put("items", s.itemsText)
        put("ownedInventory", JSONArray().apply { s.ownedInventory.filter { it.quantity > 0 }.forEach { put(it.toJson()) } })
        put("inventoryInitialized", s.inventoryInitialized)
        put("currentRegionId", s.currentRegionId)
        put("sw25HasPhysicalFang", s.hasPhysicalFang)
        put("sw25HasPhysicalTail", s.hasPhysicalTail)
        put("sw25InParty", s.inParty)
        put("sw25SampleOriginId", s.sampleOriginId)
        put("sw25MountConfig", s.mountConfig.toJson())
        put("sw25GolemConfig", s.golemConfig.toJson())
        put("sw25FamiliarConfig", s.familiarConfig.toJson())
        put("sw25DoorImpConfig", s.doorImpConfig.toJson())
        if (s.mountConfig.enabled) {
            put("horseName", s.mountConfig.customName.ifBlank { s.mountConfig.mountId })
        }
        put("freeNote", s.appearanceMemo)
        put("sessionHistoryText", s.sessionHistoryText)

        // 名誉アイテム + ゆとシートⅡ honorItems1..N
        val validHonors = s.honorItems.filter { it.name.isNotBlank() || it.points != 0 }
        put("honorItems", JSONArray().apply { validHonors.forEach { put(it.toJson()) } })
        put("honorItemsNum", validHonors.size)
        validHonors.forEachIndexed { idx, h ->
            val n = idx + 1
            put("honorItems$n", h.name)
            put("honorItems${n}Pt", h.points)
        }
        put(
            "honorItemsText",
            if (validHonors.isNotEmpty()) validHonors.joinToString("\n") { "${it.name} (${it.points}点)" }
            else s.honorItemsText
        )

        // 武器・防具・合算行・装飾品
        // BasicCombatEngine互換のため、合算1行目でチェックされた防具の equipped フラグを同期して保存
        val primaryChecked = s.armorCombos.firstOrNull()?.checkedIndices?.toSet()
        val syncedArmors = s.armors.mapIndexed { idx, ar ->
            if (primaryChecked != null) ar.copy(equipped = idx in primaryChecked) else ar
        }

        put("weapons", JSONArray().apply { s.weapons.forEach { put(it.toJson()) } })
        put("armors", JSONArray().apply { syncedArmors.forEach { put(it.toJson()) } })
        put("armorCombos", JSONArray().apply { s.armorCombos.forEach { put(it.toJson()) } })
        put("accessories", JSONArray().apply { s.accessories.forEach { put(it.toJson()) } })

        // ゆとシートⅡフラットキー互換出力（武器・防具・防具合算・装飾品）
        put("weaponNum", s.weapons.size)
        s.weapons.forEachIndexed { i, w ->
            val n = i + 1
            put("weapon${n}Name", w.name)
            put("weapon${n}Usage", w.usage)
            put("weapon${n}Reqd", w.reqStr)
            put("weapon${n}Acc", w.hitMod)
            put("weapon${n}AccTotal", s.calcWeaponHit(w))
            put("weapon${n}Rate", w.k)
            put("weapon${n}Crit", w.critical)
            put("weapon${n}Dmg", w.extraDb)
            put("weapon${n}DmgTotal", s.calcWeaponDb(w))
            put("weapon${n}Category", w.category)
            put("weapon${n}Class", SKILL_KEY_TO_NAME[w.skillKey] ?: "ファイター")
            if (w.isDedicated) put("weapon${n}Own", 1)
            put("weapon${n}Note", w.note)
        }

        put("armourNum", syncedArmors.size)
        syncedArmors.forEachIndexed { i, a ->
            val n = i + 1
            put("armour${n}Name", a.name)
            put("armour${n}Category", a.category)
            put("armour${n}Reqd", a.reqStr)
            put("armour${n}Eva", a.evaMod)
            put("armour${n}Def", a.defPoint)
            if (a.isDedicated) put("armour${n}Own", 1)
            put("armour${n}Note", a.note)
        }

        put("defenseNum", s.armorCombos.size)
        s.armorCombos.forEachIndexed { i, combo ->
            val n = i + 1
            val (eva, def) = s.calcArmorComboEvaAndDef(combo)
            put("evasionClass$n", SKILL_KEY_TO_NAME[combo.skillKey] ?: "")
            put("defenseTotal${n}Eva", eva)
            put("defenseTotal${n}Def", def)
            put("defenseTotal${n}Note", combo.note)
            combo.checkedIndices.forEach { arIdx ->
                put("defTotal${n}CheckArmour${arIdx + 1}", 1)
            }
        }

        YUTO_ACC_SLOT_MAP.forEach { (jpSlot, yutoKey) ->
            val matching = s.accessories.filter { it.slot == jpSlot }
            val primary = matching.firstOrNull { !it.isSubSlot } ?: matching.firstOrNull()
            val subs = matching.filter { it !== primary }
            if (primary != null) {
                put("accessory${yutoKey}Name", primary.name)
                if (primary.dedicatedType.isNotBlank()) put("accessory${yutoKey}Own", primary.dedicatedType)
                put("accessory${yutoKey}Note", primary.note)
            }
            if (subs.isNotEmpty()) {
                val sub = subs.first()
                put("accessory${yutoKey}Add", 1)
                put("accessory${yutoKey}_Name", sub.name)
                if (sub.dedicatedType.isNotBlank()) put("accessory${yutoKey}_Own", sub.dedicatedType)
                put("accessory${yutoKey}_Note", sub.note)
            }
        }

        // OPB経歴・パーソナリティ・剣の恩寵 永続化フィールド
        put("sw25IsVagrant", s.isVagrant)
        put("sw25OpbCategoryType", s.opbCategoryType)
        put("sw25OpbEnvironment", s.opbEnvironment)
        put("sw25OpbChildhood", s.opbChildhood)
        put("sw25OpbAdolescence", s.opbAdolescence)
        put("sw25OpbYoungAdult", s.opbYoungAdult)
        put("sw25OpbHappenings", s.opbHappenings)
        put("sw25OpbReason", s.opbReason)
        put("sw25OpbProvenanceNote", s.opbProvenanceNote)
        put("sw25PersonalityCreed1", s.personalityCreed1)
        put("sw25PersonalityCreed2", s.personalityCreed2)
        put("sw25PersonalityPride", s.personalityPride)
        put("sw25NeighborRelation", s.neighborRelation)
        put("sw25SwordGraceEnabled", s.swordGraceEnabled)
        put("sw25SwordGraceAvailable", s.swordGraceAvailable)
        put("sw25SwordGracePhrase", s.swordGracePhrase)
        put("sw25PixelIconId", s.pixelIconId)
        put("sw25BottleDollConfig", s.bottleDollConfig.toJson())
        put("sw25FairyContractPattern", s.fairyContractPattern)
        put("sw25VagrantLv5LootFeat", s.vagrantLv5LootFeat)
        put("sw25UndeadConfig", s.undeadConfig.toJson())
        put("sw25BardPets", JSONArray(s.bardPets))
    }

    fun fromJsonString(raw: String): CharacterSheet = fromJson(JSONObject(raw))

    fun fromJson(obj: JSONObject): CharacterSheet {
        fun intVal(vararg keys: String): Int {
            for (k in keys) {
                if (obj.has(k) && !obj.isNull(k)) {
                    val s = obj.optString(k, "")
                        .replace(",", "")
                        .replace("G", "")
                        .replace("点", "")
                        .trim()
                        .removePrefix("+")
                    s.toIntOrNull()?.let { return it }
                    return obj.optInt(k, 0)
                }
            }
            return 0
        }

        fun truthy(key: String): Boolean {
            if (!obj.has(key) || obj.isNull(key)) return false
            val v = obj.optString(key, "").trim().lowercase()
            return v == "1" || v == "true" || v == "on" || obj.optBoolean(key, false)
        }

        val skillMap = mutableMapOf<String, Int>()
        CharacterSheet.ALL_SKILL_KEYS.forEach { (key, jpName) ->
            val altKey = "level" + key.removePrefix("lv")
            val lv = if (key == "lvGeo") intVal(key, "lvMys", altKey, jpName) else intVal(key, altKey, jpName)
            if (lv > 0) skillMap[key] = lv
        }

        // 一般技能の復元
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

        // 武器復元
        val weaponList = mutableListOf<WeaponEntry>()
        val weaponsArr = obj.optJSONArray("weapons")
        if (weaponsArr != null && weaponsArr.length() > 0) {
            for (i in 0 until weaponsArr.length()) {
                weaponsArr.optJSONObject(i)?.let { weaponList.add(WeaponEntry.fromJson(it)) }
            }
        } else {
            val maxW = intVal("weaponNum").coerceIn(6, 16)
            for (n in 1..maxW) {
                val name = obj.optString("weapon${n}Name", "")
                val note = obj.optString("weapon${n}Note", "")
                if (name.isNotBlank() || note.isNotBlank()) {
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
                            category = obj.optString("weapon${n}Category", "ソード").ifBlank { "ソード" },
                            skillKey = mappedSkill,
                            note = note,
                            isDedicated = truthy("weapon${n}Own")
                        )
                    )
                }
            }
        }
        if (weaponList.isEmpty()) {
            weaponList.add(WeaponEntry(name = "ロングソード", usage = "1H両", reqStr = 13, k = 13, critical = 10))
        }

        // 防具復元
        val armorList = mutableListOf<ArmorEntry>()
        val armorsArr = obj.optJSONArray("armors")
        if (armorsArr != null && armorsArr.length() > 0) {
            for (i in 0 until armorsArr.length()) {
                armorsArr.optJSONObject(i)?.let { armorList.add(ArmorEntry.fromJson(it)) }
            }
        } else {
            val maxA = intVal("armourNum", "armorNum").coerceIn(4, 12)
            for (n in 1..maxA) {
                val name = obj.optString("armour${n}Name", obj.optString("armor${n}Name", ""))
                val note = obj.optString("armour${n}Note", obj.optString("armor${n}Note", ""))
                val defVal = intVal("armour${n}Def", "armor${n}Def")
                val evaVal = intVal("armour${n}Eva", "armor${n}Eva")
                if (name.isNotBlank() || note.isNotBlank() || defVal != 0 || evaVal != 0) {
                    armorList.add(
                        ArmorEntry(
                            name = name,
                            category = obj.optString("armour${n}Category", obj.optString("armor${n}Category", "非金属鎧")).ifBlank { "非金属鎧" },
                            reqStr = intVal("armour${n}Reqd", "armor${n}Reqd"),
                            evaMod = evaVal,
                            defPoint = defVal,
                            note = note,
                            isDedicated = truthy("armour${n}Own") || truthy("armor${n}Own")
                        )
                    )
                }
            }
            // 旧ゆとシートⅡ固定キー（shield1Name / other1Name）からのフォールバック読込
            val legacyShieldName = obj.optString("shield1Name", obj.optString("shieldName", "")).trim()
            if (legacyShieldName.isNotBlank() && armorList.none { it.name == legacyShieldName }) {
                armorList.add(
                    ArmorEntry(
                        name = legacyShieldName,
                        category = "盾",
                        reqStr = intVal("shield1Reqd", "shieldReqd"),
                        evaMod = intVal("shield1Eva", "shieldEva"),
                        defPoint = intVal("shield1Def", "shieldDef"),
                        note = obj.optString("shield1Note", obj.optString("shieldNote", "")),
                        isDedicated = truthy("shield1Own")
                    )
                )
            }
        }
        if (armorList.isEmpty()) {
            armorList.add(ArmorEntry(name = "ソフトレザー", category = "非金属鎧", reqStr = 1, defPoint = 2))
            armorList.add(ArmorEntry(name = "", category = "盾", reqStr = 0, defPoint = 0))
            armorList.add(ArmorEntry(name = "", category = "その他", reqStr = 0, defPoint = 0))
        }

        // 防具合算行の復元
        val comboList = mutableListOf<ArmorComboEntry>()
        val combosArr = obj.optJSONArray("armorCombos")
        if (combosArr != null && combosArr.length() > 0) {
            for (i in 0 until combosArr.length()) {
                combosArr.optJSONObject(i)?.let { comboList.add(ArmorComboEntry.fromJson(it)) }
            }
        } else {
            val defNum = intVal("defenseNum").coerceIn(1, 5)
            for (n in 1..defNum) {
                val checked = mutableListOf<Int>()
                var anyKeyFound = false
                for (aIdx in armorList.indices) {
                    val ckKey = "defTotal${n}CheckArmour${aIdx + 1}"
                    if (obj.has(ckKey)) {
                        anyKeyFound = true
                        if (truthy(ckKey)) checked.add(aIdx)
                    }
                }
                if (anyKeyFound || obj.has("defenseTotal${n}Note")) {
                    val evaCls = obj.optString("evasionClass$n", "").trim()
                    val sk = SKILL_NAME_TO_KEY[evaCls] ?: "auto"
                    comboList.add(
                        ArmorComboEntry(
                            skillKey = sk,
                            checkedIndices = if (anyKeyFound) checked else armorList.indices.toList(),
                            note = obj.optString("defenseTotal${n}Note", "")
                        )
                    )
                }
            }
        }
        if (comboList.isEmpty()) {
            comboList.add(ArmorComboEntry(skillKey = "auto", checkedIndices = armorList.indices.toList()))
        }

        // 装飾品の復元
        val accList = mutableListOf<AccessoryEntry>()
        val accArr = obj.optJSONArray("accessories")
        if (accArr != null && accArr.length() > 0) {
            for (i in 0 until accArr.length()) {
                accArr.optJSONObject(i)?.let { accList.add(AccessoryEntry.fromJson(it)) }
            }
        } else {
            YUTO_ACC_SLOT_MAP.forEach { (jpSlot, yutoKey) ->
                val pName = obj.optString("accessory${yutoKey}Name", "")
                val pOwn = obj.optString("accessory${yutoKey}Own", "").uppercase().let {
                    if (it.contains("HP")) "HP" else if (it.contains("MP")) "MP" else ""
                }
                val pNote = obj.optString("accessory${yutoKey}Note", "")
                accList.add(AccessoryEntry(slot = jpSlot, name = pName, note = pNote, isSubSlot = false, dedicatedType = pOwn))

                val hasSub = truthy("accessory${yutoKey}Add") ||
                    obj.optString("accessory${yutoKey}_Name", "").isNotBlank() ||
                    obj.optString("accessory${yutoKey}_Note", "").isNotBlank()
                if (hasSub) {
                    val sOwn = obj.optString("accessory${yutoKey}_Own", "").uppercase().let {
                        if (it.contains("HP")) "HP" else if (it.contains("MP")) "MP" else ""
                    }
                    accList.add(
                        AccessoryEntry(
                            slot = jpSlot,
                            name = obj.optString("accessory${yutoKey}_Name", ""),
                            note = obj.optString("accessory${yutoKey}_Note", ""),
                            isSubSlot = true,
                            dedicatedType = sOwn
                        )
                    )
                }
            }
            for (extraIdx in 2..4) {
                val oName = obj.optString("accessoryOther${extraIdx}Name", "")
                val oNote = obj.optString("accessoryOther${extraIdx}Note", "")
                if (oName.isNotBlank() || oNote.isNotBlank()) {
                    val oOwn = obj.optString("accessoryOther${extraIdx}Own", "").uppercase().let {
                        if (it.contains("HP")) "HP" else if (it.contains("MP")) "MP" else ""
                    }
                    accList.add(AccessoryEntry(slot = "他", name = oName, note = oNote, isSubSlot = true, dedicatedType = oOwn))
                }
            }
        }
        if (accList.isEmpty()) accList.addAll(CharacterSheet.defaultAccessories())

        // 戦闘特技枠の復元
        val featSlotMap = mutableMapOf<String, String>()
        val featSlotsObj = obj.optJSONObject("featSlots")
        if (featSlotsObj != null) {
            featSlotsObj.keys().forEach { k ->
                val v = featSlotsObj.optString(k, "").trim()
                if (v.isNotBlank()) featSlotMap[k] = v
            }
        }
        if (featSlotMap.isEmpty()) {
            CharacterSheet.FEAT_SLOT_LEVELS.forEach { lv ->
                val raw = obj.optString("combatFeatsLv$lv", "").trim()
                if (raw.isNotBlank()) {
                    featSlotMap[lv.toString()] = if (raw.startsWith("《")) raw else "《$raw》"
                }
            }
            val batRaw = obj.optString("combatFeatsLv1bat", "").trim()
            if (batRaw.isNotBlank()) {
                featSlotMap["bat"] = if (batRaw.startsWith("《")) batRaw else "《$batRaw》"
            }
        }
        var combatFeatsText = obj.optString("combatFeatsText", "")
        if (featSlotMap.isEmpty() && combatFeatsText.isNotBlank()) {
            val lines = combatFeatsText.lines().map { it.trim() }.filter { it.isNotBlank() }
            lines.forEachIndexed { idx, line ->
                val lvKey = CharacterSheet.FEAT_SLOT_LEVELS.getOrNull(idx)?.toString()
                if (lvKey != null) featSlotMap[lvKey] = line
            }
        }
        if (combatFeatsText.isBlank() && featSlotMap.isNotEmpty()) {
            combatFeatsText = featSlotMap.values.joinToString("\n")
        }

        // 練技・呪歌・騎芸・賦術・鼓咆・相域 枠の復元
        val artSlotsMap = mutableMapOf<String, List<String>>()
        val artSlotsObj = obj.optJSONObject("artSlots")
        if (artSlotsObj != null) {
            artSlotsObj.keys().forEach { k ->
                val arr = artSlotsObj.optJSONArray(k)
                if (arr != null) {
                    val items = (0 until arr.length()).map { arr.optString(it, "").trim() }.filter { it.isNotBlank() }
                    if (items.isNotEmpty()) artSlotsMap[k] = items
                }
            }
        }
        if (artSlotsMap.isEmpty()) {
            ART_YUTO_PREFIX.forEach { (artType, prefix) ->
                val found = mutableListOf<String>()
                for (n in 1..20) {
                    val v = obj.optString("$prefix$n", "").trim()
                    if (v.isNotBlank()) {
                        found.add(if (v.startsWith("【")) v else "【$v】")
                    }
                }
                if (found.isNotEmpty()) artSlotsMap[artType] = found
            }
        }
        val legacyCraftsText = obj.optString("craftsText", "")
        if (artSlotsMap.isEmpty() && legacyCraftsText.isNotBlank()) {
            val grouped = mutableMapOf<String, MutableList<String>>()
            legacyCraftsText.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
                if (line.startsWith("[") && line.contains("]")) {
                    val t = line.substringAfter("[").substringBefore("]").trim()
                    val name = line.substringAfter("]").trim()
                    if (t.isNotBlank() && name.isNotBlank()) {
                        grouped.getOrPut(t) { mutableListOf() }.add(name)
                    }
                }
            }
            grouped.forEach { (k, v) -> artSlotsMap[k] = v }
        }

        // 言語の復元
        val langList = mutableListOf<LanguageEntry>()
        val langArr = obj.optJSONArray("languages")
        if (langArr != null && langArr.length() > 0) {
            for (i in 0 until langArr.length()) {
                langArr.optJSONObject(i)?.let {
                    val l = LanguageEntry.fromJson(it)
                    if (l.name.isNotBlank()) langList.add(l)
                }
            }
        }
        if (langList.isEmpty()) {
            val maxL = intVal("languageNum").coerceIn(10, 25)
            for (n in 1..maxL) {
                val lName = obj.optString("language$n", "").trim()
                if (lName.isNotBlank()) {
                    langList.add(
                        LanguageEntry(
                            name = lName,
                            speak = truthy("language${n}Talk"),
                            read = truthy("language${n}Read")
                        )
                    )
                }
            }
        }

        // 名誉アイテムの復元
        val honorList = mutableListOf<HonorItemEntry>()
        val honorArr = obj.optJSONArray("honorItems")
        if (honorArr != null && honorArr.length() > 0) {
            for (i in 0 until honorArr.length()) {
                honorArr.optJSONObject(i)?.let { honorList.add(HonorItemEntry.fromJson(it)) }
            }
        }
        if (honorList.isEmpty()) {
            val maxH = intVal("honorItemsNum").coerceIn(10, 30)
            for (n in 1..maxH) {
                val hName = obj.optString("honorItems$n", "").trim()
                val hPt = intVal("honorItems${n}Pt")
                if (hName.isNotBlank() || hPt != 0) {
                    honorList.add(HonorItemEntry(hName, hPt))
                }
            }
        }
        val legacyHonorText = obj.optString("honorItemsText", "")
        if (honorList.isEmpty() && legacyHonorText.isNotBlank()) {
            legacyHonorText.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
                val digits = line.substringAfterLast("(", "").removeSuffix("点)").removeSuffix(")").trim().toIntOrNull() ?: 0
                val nPart = if (line.contains("(")) line.substringBeforeLast("(").trim() else line
                honorList.add(HonorItemEntry(nPart, digits))
            }
        }

        // 所持インベントリの復元
        val ownedList = mutableListOf<OwnedItemEntry>()
        val ownedArr = obj.optJSONArray("ownedInventory")
        if (ownedArr != null) {
            for (i in 0 until ownedArr.length()) {
                ownedArr.optJSONObject(i)?.let {
                    val entry = OwnedItemEntry.fromJson(it)
                    if (entry.name.isNotBlank() && entry.quantity > 0) ownedList.add(entry)
                }
            }
        }
        val invInit = if (obj.has("inventoryInitialized")) {
            obj.optBoolean("inventoryInitialized", true)
        } else {
            false
        }
        val regionId = obj.optString("currentRegionId", "bullight_harves").ifBlank { "bullight_harves" }

        val hasBreakdown = obj.has("sw25InitialExp") || obj.has("sw25EarnedExp") || obj.has("sw25FumbleExp")
        val parsedTotalExp = when {
            obj.has("expTotal") -> intVal("expTotal")
            obj.has("history0Exp") -> {
                var sum = intVal("history0Exp")
                val hNum = intVal("historyNum").coerceIn(0, 50)
                for (i in 1..hNum) sum += intVal("history${i}Exp")
                sum + intVal("historyGrowAuto") * 50
            }
            else -> 3000
        }
        val parsedInitialExp = if (hasBreakdown) {
            obj.optInt("sw25InitialExp", 3000)
        } else {
            if (obj.has("history0Exp") && obj.has("expTotal") && intVal("expTotal") >= intVal("history0Exp")) {
                intVal("history0Exp").let { if (it > 0) it else 3000 }
            } else if (parsedTotalExp >= 3000) 3000 else parsedTotalExp
        }
        val parsedFumbleExp = if (hasBreakdown) {
            obj.optInt("sw25FumbleExp", 0)
        } else {
            intVal("historyGrowAuto") * 50
        }
        val parsedEarnedExp = if (hasBreakdown) {
            obj.optInt("sw25EarnedExp", 0)
        } else {
            (parsedTotalExp - parsedInitialExp - parsedFumbleExp).coerceAtLeast(0)
        }
        val parsedExp = parsedInitialExp + parsedEarnedExp + parsedFumbleExp

        val assetLogsList = mutableListOf<AssetLogEntry>()
        obj.optJSONArray("sw25AssetLogs")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { assetLogsList.add(AssetLogEntry.fromJson(it)) }
            }
        }

        val hasMoneyKey = obj.has("money") || obj.has("history0Money")
        val parsedMoney = if (obj.has("money")) intVal("money") else if (hasMoneyKey) intVal("history0Money") else 1200

        return CharacterSheet(
            id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
            group = obj.optString("group", "pc"),
            tags = obj.optString("tags", ""),
            characterName = obj.optString("characterName", "名称未入力").ifBlank { "名称未入力" },
            aka = obj.optString("aka", ""),
            akaRuby = obj.optString("akaRuby", ""),
            playerName = obj.optString("playerName", ""),
            exp = parsedExp,
            money = parsedMoney,
            deposit = intVal("deposit"),
            debt = intVal("debt"),
            honor = intVal("history0Honor", "honor"),
            dishonor = intVal("dishonor"),
            adventurerRank = obj.optString("adventurerRank", obj.optString("rank", "")),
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
            craftsText = legacyCraftsText,
            languagesText = obj.optString("languagesText", ""),
            statusEffectNote = obj.optString("statusEffectNote", ""),
            itemsText = obj.optString("items", ""),
            honorItemsText = legacyHonorText,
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
            pointBuyMode = obj.optString("pointBuyMode", "et_normal").ifBlank { "et_normal" },
            featSlots = featSlotMap,
            allowVagrantFeats = obj.optBoolean("allowVagrantFeats", false),
            showUnmetRequirements = obj.optBoolean("showUnmetRequirements", false),
            artSlots = artSlotsMap,
            languages = langList,
            disableAutoRaceLang = obj.optBoolean("disableAutoRaceLang", false) || truthy("languageAutoOff"),
            armorCombos = comboList,
            barbarosRank = obj.optString("barbarosRank", obj.optString("rankBarbaros", "")),
            honorItems = honorList,
            dishonorOffset = intVal("honorOffset", "dishonorOffset"),
            ownedInventory = ownedList,
            inventoryInitialized = invInit,
            currentRegionId = regionId,
            hasPhysicalFang = obj.optBoolean("sw25HasPhysicalFang", false),
            hasPhysicalTail = obj.optBoolean("sw25HasPhysicalTail", false),
            initialExp = parsedInitialExp,
            earnedExp = parsedEarnedExp,
            fumbleExp = parsedFumbleExp,
            assetLogs = assetLogsList,
            inParty = if (obj.has("sw25InParty")) obj.optBoolean("sw25InParty", true) else true,
            sampleOriginId = obj.optString("sw25SampleOriginId", ""),
            mountConfig = CharacterMountConfig.fromJson(obj.optJSONObject("sw25MountConfig")),
            golemConfig = CharacterGolemConfig.fromJson(obj.optJSONObject("sw25GolemConfig")),
            familiarConfig = CharacterFamiliarConfig.fromJson(obj.optJSONObject("sw25FamiliarConfig")),
            doorImpConfig = MonstrousLoreCatalog.CharacterDoorImpConfig.fromJson(obj.optJSONObject("sw25DoorImpConfig")),
            isVagrant = obj.optBoolean("sw25IsVagrant", obj.optBoolean("allowVagrantFeats", false)),
            opbCategoryType = obj.optString("sw25OpbCategoryType", ""),
            opbEnvironment = obj.optString("sw25OpbEnvironment", ""),
            opbChildhood = obj.optString("sw25OpbChildhood", ""),
            opbAdolescence = obj.optString("sw25OpbAdolescence", ""),
            opbYoungAdult = obj.optString("sw25OpbYoungAdult", ""),
            opbHappenings = obj.optString("sw25OpbHappenings", ""),
            opbReason = obj.optString("sw25OpbReason", ""),
            opbProvenanceNote = obj.optString("sw25OpbProvenanceNote", ""),
            personalityCreed1 = obj.optString("sw25PersonalityCreed1", ""),
            personalityCreed2 = obj.optString("sw25PersonalityCreed2", ""),
            personalityPride = obj.optString("sw25PersonalityPride", ""),
            neighborRelation = obj.optString("sw25NeighborRelation", ""),
            swordGraceEnabled = obj.optBoolean("sw25SwordGraceEnabled", false),
            swordGraceAvailable = obj.optBoolean("sw25SwordGraceAvailable", false),
            swordGracePhrase = obj.optString("sw25SwordGracePhrase", ""),
            pixelIconId = obj.optString("sw25PixelIconId", ""),
            bottleDollConfig = MartialSchoolCatalog.CharacterBottleDollConfig.fromJson(obj.optJSONObject("sw25BottleDollConfig")),
            fairyContractPattern = obj.optString("sw25FairyContractPattern", "4系統").ifBlank { "4系統" },
            vagrantLv5LootFeat = obj.optString("sw25VagrantLv5LootFeat", ""),
            undeadConfig = CharacterUndeadConfig.fromJson(obj.optJSONObject("sw25UndeadConfig")),
            bardPets = buildList {
                val arr = obj.optJSONArray("sw25BardPets")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
        )
    }
}
