package com.example.sw25floating.calc

import android.content.Context
import android.content.Intent
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.data.MasterMagic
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
    val isEmpty: Boolean = true,
    val characterId: String = "",
    val sourceType: String = "", // "weapon" | "magic" | "manual" | ""
    val weaponIndex: Int = -1,
    val magicId: String = "",
    val skillKey: String = "",
    val hitScore: Int = 0,
    val isCustomNamed: Boolean = false
) {
    fun effectiveK(): Int =
        (baseK + modifiers.filter { it.enabled && it.target == "k" }.sumOf { it.delta }).coerceIn(0, 100)

    fun effectiveCritical(): Int =
        (baseCritical + modifiers.filter { it.enabled && it.target == "crit" }.sumOf { it.delta }).coerceIn(3, 13)

    fun effectiveDb(): Int =
        baseDb + modifiers.filter { it.enabled && it.target == "db" }.sumOf { it.delta }

    fun effectiveHit(): Int =
        hitScore + modifiers.filter { it.enabled && it.target == "hit" }.sumOf { it.delta }

    fun isCharacterLinked(): Boolean =
        !isEmpty && characterId.isNotBlank() && (sourceType == "weapon" || sourceType == "magic")

    fun hitLabel(): String = when (sourceType) {
        "magic" -> "行使"
        "weapon" -> "命中"
        else -> "命中"
    }

    fun displayTitle(): String = if (name.isBlank()) "枠${slot + 1}" else name

    fun toJsonObj(): JSONObject = JSONObject().apply {
        put("slot", slot)
        put("name", name)
        put("baseK", baseK)
        put("baseCritical", baseCritical)
        put("baseDb", baseDb)
        put("isEmpty", isEmpty)
        put("characterId", characterId)
        put("sourceType", sourceType)
        put("weaponIndex", weaponIndex)
        put("magicId", magicId)
        put("skillKey", skillKey)
        put("hitScore", hitScore)
        put("isCustomNamed", isCustomNamed)
        val arr = JSONArray()
        modifiers.forEach { arr.put(it.toJson()) }
        put("modifiers", arr)
    }

    fun toJson(): String = toJsonObj().toString()

    companion object {
        fun fromJsonObj(slot: Int, o: JSONObject): CalcPreset {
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
                isEmpty = o.optBoolean("isEmpty", false),
                characterId = o.optString("characterId", ""),
                sourceType = o.optString("sourceType", ""),
                weaponIndex = o.optInt("weaponIndex", -1),
                magicId = o.optString("magicId", ""),
                skillKey = o.optString("skillKey", ""),
                hitScore = o.optInt("hitScore", 0),
                isCustomNamed = o.optBoolean("isCustomNamed", false)
            )
        }

        fun fromJson(slot: Int, raw: String): CalcPreset =
            fromJsonObj(slot, JSONObject(raw))
    }
}

/**
 * キャラクターデータから生成される攻撃・威力魔法の割当候補
 */
data class CharacterAttackOption(
    val sourceType: String, // "weapon" | "magic"
    val title: String,
    val detailLabel: String,
    val baseK: Int,
    val baseCritical: Int,
    val baseDb: Int,
    val hitScore: Int,
    val weaponIndex: Int = -1,
    val magicId: String = "",
    val skillKey: String = ""
)

object PresetRepository {
    const val SLOT_COUNT = 6
    const val ACTION_PRESETS_CHANGED = "com.example.sw25floating.ACTION_PRESETS_CHANGED"

    private const val KEY_ACTIVE_SLOT = "calc_active_slot"
    private const val KEY_LINKED_CHAR_ID = "calc_linked_char_id"
    private const val PREFIX_CHAR_PROFILE = "calc_char_profile_"

    const val KEY_LAST_K = "calc_last_k"
    const val KEY_LAST_C = "calc_last_c"
    const val KEY_LAST_DB = "calc_last_db"

    private fun profileKvKey(charId: String): String = "$PREFIX_CHAR_PROFILE$charId"

    fun notifyPresetsChanged(context: Context) {
        val intent = Intent(ACTION_PRESETS_CHANGED).setPackage(context.packageName)
        context.sendBroadcast(intent)
    }

    fun getLinkedCharacterId(context: Context): String =
        Sw25Database.getInstance(context).getKv(KEY_LINKED_CHAR_ID, "")

    fun getLinkedCharacter(context: Context): CharacterSheet? {
        val chars = CharacterRepository.loadAll(context)
        if (chars.isEmpty()) return null
        val curId = getLinkedCharacterId(context)
        return chars.firstOrNull { it.id == curId } ?: chars.first()
    }

    /**
     * キャラクターが存在するのにまだ未連動（旧テスト計算の残骸状態など）の場合、先頭キャラと自動連動して初期化する
     */
    fun ensureCharacterLinked(context: Context): List<CalcPreset> {
        val chars = CharacterRepository.loadAll(context)
        if (chars.isEmpty()) return loadRawSlots(context)

        val curId = getLinkedCharacterId(context)
        val matched = chars.firstOrNull { it.id == curId }
        if (matched == null) {
            return switchLinkedCharacter(context, chars.first().id)
        }

        // 連動キャラの枠がすべて空または未連動のみなら装備から初期生成
        val raw = loadRawSlots(context)
        val hasAnyForChar = raw.any { !it.isEmpty && (it.characterId == matched.id || it.sourceType == "manual") }
        if (!hasAnyForChar) {
            return syncAllSlotsFromCharacter(context, matched, notify = false)
        }
        return loadAll(context)
    }

    private fun loadRawSlots(context: Context): List<CalcPreset> {
        val map = Sw25Database.getInstance(context).loadPresetJsonMap()
        return (0 until SLOT_COUNT).map { slot ->
            val raw = map[slot]
            if (raw != null) {
                try {
                    CalcPreset.fromJson(slot, raw)
                } catch (_: Exception) {
                    CalcPreset(slot = slot)
                }
            } else {
                CalcPreset(slot = slot)
            }
        }
    }

    /**
     * 全6枠をロードし、キャラクター連動枠は最新のキャラクターデータ（能力値・技能Lv・習熟・専用・@/#補正）でリアルタイム再計算して返す
     */
    fun loadAll(context: Context): List<CalcPreset> {
        val db = Sw25Database.getInstance(context)
        val charsById = CharacterRepository.loadAll(context).associateBy { it.id }
        val magicsCache by lazy { db.searchMagics(onlyWithPower = true).associateBy { it.id } }

        val rawList = loadRawSlots(context)
        return rawList.map { p ->
            if (p.isEmpty || p.characterId.isBlank()) return@map p
            val sheet = charsById[p.characterId] ?: return@map p
            resolvePresetAgainstSheet(p, sheet, magicsCache)
        }
    }

    private fun resolvePresetAgainstSheet(
        preset: CalcPreset,
        sheet: CharacterSheet,
        magicsById: Map<String, MasterMagic>
    ): CalcPreset {
        return when (preset.sourceType) {
            "weapon" -> {
                val w = sheet.weapons.getOrNull(preset.weaponIndex)
                    ?: sheet.weapons.firstOrNull { it.name.isNotBlank() && preset.name.contains(it.name) }
                    ?: return preset
                val effK = sheet.calcWeaponEffectiveK(w)
                val effC = sheet.calcWeaponEffectiveCrit(w)
                val effDb = sheet.calcWeaponDb(w)
                val hit = sheet.calcWeaponHit(w)
                val autoName = formatWeaponSlotTitle(sheet, w)
                preset.copy(
                    name = if (preset.isCustomNamed && preset.name.isNotBlank()) preset.name else autoName,
                    baseK = effK,
                    baseCritical = effC,
                    baseDb = effDb,
                    hitScore = hit,
                    skillKey = w.skillKey
                )
            }
            "magic" -> {
                val m = magicsById[preset.magicId] ?: return preset
                val calc = computeMagicStatsForSheet(sheet, m, preset.skillKey)
                val autoName = cleanMagicDisplayName(m.name)
                preset.copy(
                    name = if (preset.isCustomNamed && preset.name.isNotBlank()) preset.name else autoName,
                    baseK = calc.first,
                    baseCritical = calc.second,
                    baseDb = calc.third,
                    hitScore = calc.fourth
                )
            }
            else -> preset
        }
    }

    private data class Quad(val first: Int, val second: Int, val third: Int, val fourth: Int)

    private fun cleanMagicDisplayName(raw: String): String =
        raw.replace("†", "").trim()

    private fun formatWeaponSlotTitle(sheet: CharacterSheet, w: WeaponEntry): String {
        val baseName = w.name.ifBlank { "武器" }
        val dupCount = sheet.weapons.count { it.name == w.name && it.name.isNotBlank() }
        return if (dupCount > 1 && w.usage.isNotBlank()) "$baseName(${w.usage})" else baseName
    }

    private fun computeMagicStatsForSheet(
        sheet: CharacterSheet,
        m: MasterMagic,
        explicitSkillKey: String = ""
    ): Quad {
        val skKey = explicitSkillKey.ifBlank { inferSkillKeyForMagicCategory(m.skillCategory, sheet) }
        val equippedGun = sheet.weapons.firstOrNull { it.category == "ガン" }
        val gunCrit = equippedGun?.let { sheet.calcWeaponEffectiveCrit(it) } ?: 10
        val gunExtraDb = equippedGun?.extraDb ?: 0

        val deityTier = when {
            listOf("ライフォス", "ティダン", "アステリア", "グレンダール", "ガメル", "キルヒア", "ダルクレム").any { sheet.faith.contains(it) } -> "古代神"
            listOf("フルシル", "ストラスフォード", "サドゥール", "メイガル").any { sheet.faith.contains(it) } -> "小神"
            else -> "大神"
        }
        val baseK = when {
            m.name.contains("ゴッド・フィスト") -> when (deityTier) { "古代神" -> 40; "小神" -> 20; else -> 30 }
            m.name.contains("スリーショット・ライトニング") -> 30
            else -> (m.k ?: 0).coerceIn(0, 100)
        }
        val baseC = when {
            m.name.contains("ゴッド・フィスト") -> when (deityTier) { "古代神" -> 10; "小神" -> 12; else -> 11 }
            m.c != null && m.c < 0 -> (gunCrit + m.c).coerceIn(3, 13)
            m.c != null -> m.c.coerceIn(3, 13)
            m.summary.contains("回復") || m.summary.contains("癒す") -> 13
            else -> 10
        }

        val magPower = if (skKey == "wizard") {
            // メイガスアーツ p.86: 深智魔法の使用可能Lvは低い方、魔力は高い方の技能Lv＋知力B
            val canUse = sheet.skillLevel("lvSor") >= 1 && sheet.skillLevel("lvCon") >= 1
            val highLv = maxOf(sheet.skillLevel("lvSor"), sheet.skillLevel("lvCon"))
            if (!canUse || highLv <= 0) 0 else highLv + sheet.intB() + sheet.raceMagicPowerBonus() + sheet.globalAtMods().magicPowerMod
        } else {
            sheet.magicPower(skKey)
        }

        val isBulletMagic = m.skillCategory == "魔動機術" && m.summary.contains("弾")
        val effDb = if (isBulletMagic && equippedGun != null && !m.summary.contains("回復")) {
            magPower + gunExtraDb
        } else {
            magPower
        }
        val hitOrCast = if (isBulletMagic && equippedGun != null && sheet.skillLevel("lvSho") > 0) {
            sheet.calcWeaponHit(equippedGun)
        } else {
            magPower
        }
        return Quad(baseK, baseC, effDb, hitOrCast)
    }

    private fun inferSkillKeyForMagicCategory(cat: String, sheet: CharacterSheet): String = when {
        cat == "真語魔法" -> "lvSor"
        cat == "操霊魔法" -> "lvCon"
        cat == "深智魔法" -> if (sheet.skillLevel("lvSor") > 0 && sheet.skillLevel("lvCon") > 0) "wizard" else "lvSor"
        cat.contains("神聖魔法") -> "lvPri"
        cat == "魔動機術" -> "lvMag"
        cat.contains("妖精魔法") -> "lvFai"
        cat == "森羅魔法" -> "lvDru"
        cat == "召異魔法" -> "lvDem"
        else -> "lvSor"
    }

    /**
     * 指定キャラクターの武器＋習得済み威力魔法からプリセット割当候補一覧を構築
     */
    fun buildAttackOptionsForCharacter(context: Context, sheet: CharacterSheet): List<CharacterAttackOption> {
        val options = mutableListOf<CharacterAttackOption>()

        // 1. 武器一覧
        sheet.weapons.forEachIndexed { idx, w ->
            if (w.name.isBlank() && sheet.weapons.size > 1) return@forEachIndexed
            val effK = sheet.calcWeaponEffectiveK(w)
            val effC = sheet.calcWeaponEffectiveCrit(w)
            val effDb = sheet.calcWeaponDb(w)
            val hit = sheet.calcWeaponHit(w)
            val skName = CharacterSheet.SKILL_DEF_MAP[w.skillKey]?.name ?: "武器"
            val title = formatWeaponSlotTitle(sheet, w)
            val dbSign = if (effDb >= 0) "+$effDb" else "$effDb"
            val detail = "⚔ 武器#${idx + 1}: ${w.name.ifBlank { "武器" }} (${w.usage} / $skName)\n" +
                "  命中: +$hit  |  k$effK @$effC  |  追加D: $dbSign"
            options.add(
                CharacterAttackOption(
                    sourceType = "weapon",
                    title = title,
                    detailLabel = detail,
                    baseK = effK,
                    baseCritical = effC,
                    baseDb = effDb,
                    hitScore = hit,
                    weaponIndex = idx,
                    skillKey = w.skillKey
                )
            )
        }

        // 2. 習得済みの威力付き魔法一覧
        val allPowerMagics = Sw25Database.getInstance(context).searchMagics(onlyWithPower = true)
        val sorLv = sheet.skillLevel("lvSor")
        val conLv = sheet.skillLevel("lvCon")
        val wizLv = minOf(sorLv, conLv)
        val priLv = sheet.skillLevel("lvPri")
        val magLv = sheet.skillLevel("lvMag")
        val faiLv = sheet.skillLevel("lvFai")
        val druLv = sheet.skillLevel("lvDru")
        val demLv = sheet.skillLevel("lvDem")

        allPowerMagics.forEach { m ->
            val (allowedLv, skKey) = when {
                m.skillCategory == "真語魔法" -> sorLv to "lvSor"
                m.skillCategory == "操霊魔法" -> conLv to "lvCon"
                m.skillCategory == "深智魔法" -> wizLv to "wizard"
                m.skillCategory == "基本神聖魔法" -> priLv to "lvPri"
                m.skillCategory == "特殊神聖魔法" -> {
                    val faithMatched = m.faith.isNotBlank() && sheet.faith.contains(m.faith)
                    (if (faithMatched) priLv else 0) to "lvPri"
                }
                m.skillCategory == "魔動機術" -> magLv to "lvMag"
                m.skillCategory.contains("妖精魔法") -> faiLv to "lvFai"
                m.skillCategory == "森羅魔法" -> druLv to "lvDru"
                m.skillCategory == "召異魔法" -> demLv to "lvDem"
                else -> 0 to ""
            }
            if (allowedLv <= 0 || m.level > allowedLv || m.k == null) return@forEach

            val (effK, effC, effDb, castScore) = computeMagicStatsForSheet(sheet, m, skKey)
            val cleanName = cleanMagicDisplayName(m.name)
            val cLabel = if (effC >= 13) "なし" else "@$effC"
            val mpStr = m.mpCost?.let { "MP$it" } ?: ""
            val dbSign = if (effDb >= 0) "+$effDb" else "$effDb"
            val detail = "✦ ${m.skillCategory} Lv.${m.level}: $cleanName ($mpStr)\n" +
                "  行使/命中: +$castScore  |  k$effK $cLabel  |  魔力D: $dbSign"
            options.add(
                CharacterAttackOption(
                    sourceType = "magic",
                    title = cleanName,
                    detailLabel = detail,
                    baseK = effK,
                    baseCritical = effC,
                    baseDb = effDb,
                    hitScore = castScore,
                    magicId = m.id,
                    skillKey = skKey
                )
            )
        }

        return options
    }

    private fun writeActiveSlotsAndProfile(
        context: Context,
        slots: List<CalcPreset>,
        profileCharId: String,
        notify: Boolean = true
    ): List<CalcPreset> {
        val db = Sw25Database.getInstance(context)
        for (i in 0 until SLOT_COUNT) {
            val p = slots.getOrNull(i)?.copy(slot = i) ?: CalcPreset(slot = i)
            if (p.isEmpty) {
                db.deletePresetSlot(i)
            } else {
                db.savePresetJson(i, p.toJson())
            }
        }
        if (profileCharId.isNotBlank()) {
            saveProfileSlots(db, profileCharId, slots)
        }
        if (notify) notifyPresetsChanged(context)
        return loadAll(context)
    }

    private fun saveProfileSlots(db: Sw25Database, charId: String, slots: List<CalcPreset>) {
        val arr = JSONArray()
        for (i in 0 until SLOT_COUNT) {
            val p = slots.getOrNull(i)?.copy(slot = i) ?: CalcPreset(slot = i)
            arr.put(p.toJsonObj())
        }
        db.setKv(profileKvKey(charId), arr.toString())
    }

    private fun loadProfileSlots(db: Sw25Database, charId: String): List<CalcPreset>? {
        val raw = db.getKv(profileKvKey(charId), "")
        if (raw.isBlank()) return null
        return try {
            val arr = JSONArray(raw)
            (0 until SLOT_COUNT).map { idx ->
                val obj = arr.optJSONObject(idx)
                if (obj != null) CalcPreset.fromJsonObj(idx, obj) else CalcPreset(slot = idx)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 連動するキャラクターを切り替える（各キャラごとの6枠構成を保持・自動復元）
     */
    fun switchLinkedCharacter(context: Context, charId: String): List<CalcPreset> {
        val db = Sw25Database.getInstance(context)
        val prevId = getLinkedCharacterId(context)
        if (prevId.isNotBlank() && prevId != charId) {
            val currentSlots = loadRawSlots(context)
            if (currentSlots.any { !it.isEmpty && (it.characterId == prevId || it.sourceType == "manual") }) {
                saveProfileSlots(db, prevId, currentSlots)
            }
        }

        val targetSheet = CharacterRepository.loadAll(context).firstOrNull { it.id == charId }
        if (targetSheet == null) {
            db.setKv(KEY_LINKED_CHAR_ID, "")
            return loadAll(context)
        }

        db.setKv(KEY_LINKED_CHAR_ID, targetSheet.id)
        val savedProfile = loadProfileSlots(db, targetSheet.id)
        return if (savedProfile != null && savedProfile.any { !it.isEmpty }) {
            val firstFilled = savedProfile.indexOfFirst { !it.isEmpty }.takeIf { it >= 0 } ?: 0
            setActiveSlot(context, firstFilled)
            val resolved = writeActiveSlotsAndProfile(context, savedProfile, targetSheet.id, notify = true)
            mirrorActiveSlotToLastInputs(context, resolved)
            resolved
        } else {
            syncAllSlotsFromCharacter(context, targetSheet, notify = true)
        }
    }

    /**
     * 指定キャラクターの現在の武器・習得威力魔法から6枠を一括同期
     */
    fun syncAllSlotsFromCharacter(
        context: Context,
        sheet: CharacterSheet,
        notify: Boolean = true
    ): List<CalcPreset> {
        val db = Sw25Database.getInstance(context)
        db.setKv(KEY_LINKED_CHAR_ID, sheet.id)
        val existing = loadProfileSlots(db, sheet.id) ?: loadRawSlots(context)
        val options = buildAttackOptionsForCharacter(context, sheet).take(SLOT_COUNT)

        val newSlots = (0 until SLOT_COUNT).map { idx ->
            val opt = options.getOrNull(idx)
            if (opt == null) {
                CalcPreset(slot = idx, isEmpty = true)
            } else {
                // 同一武器・魔法が既にあった場合はバフ補正を引き継ぐ
                val prevMatch = existing.firstOrNull {
                    !it.isEmpty && it.characterId == sheet.id && it.sourceType == opt.sourceType &&
                        ((opt.sourceType == "weapon" && it.weaponIndex == opt.weaponIndex) ||
                            (opt.sourceType == "magic" && it.magicId == opt.magicId))
                }
                CalcPreset(
                    slot = idx,
                    name = opt.title,
                    baseK = opt.baseK,
                    baseCritical = opt.baseCritical,
                    baseDb = opt.baseDb,
                    modifiers = prevMatch?.modifiers ?: emptyList(),
                    isEmpty = false,
                    characterId = sheet.id,
                    sourceType = opt.sourceType,
                    weaponIndex = opt.weaponIndex,
                    magicId = opt.magicId,
                    skillKey = opt.skillKey,
                    hitScore = opt.hitScore,
                    isCustomNamed = false
                )
            }
        }

        val curActive = getActiveSlot(context)
        if (newSlots.getOrNull(curActive)?.isEmpty != false) {
            val firstFilled = newSlots.indexOfFirst { !it.isEmpty }.takeIf { it >= 0 } ?: 0
            setActiveSlot(context, firstFilled)
        }

        val resolved = writeActiveSlotsAndProfile(context, newSlots, sheet.id, notify = notify)
        mirrorActiveSlotToLastInputs(context, resolved)
        return resolved
    }

    /**
     * 特定の枠にキャラクターの武器または威力魔法を割り当てる
     */
    fun assignAttackOptionToSlot(
        context: Context,
        slot: Int,
        sheet: CharacterSheet,
        option: CharacterAttackOption
    ): List<CalcPreset> {
        val db = Sw25Database.getInstance(context)
        db.setKv(KEY_LINKED_CHAR_ID, sheet.id)
        val current = loadRawSlots(context).toMutableList()
        val prevMods = current.getOrNull(slot)?.modifiers ?: emptyList()

        current[slot] = CalcPreset(
            slot = slot,
            name = option.title,
            baseK = option.baseK,
            baseCritical = option.baseCritical,
            baseDb = option.baseDb,
            modifiers = prevMods,
            isEmpty = false,
            characterId = sheet.id,
            sourceType = option.sourceType,
            weaponIndex = option.weaponIndex,
            magicId = option.magicId,
            skillKey = option.skillKey,
            hitScore = option.hitScore,
            isCustomNamed = false
        )
        setActiveSlot(context, slot)
        val resolved = writeActiveSlotsAndProfile(context, current, sheet.id, notify = true)
        mirrorActiveSlotToLastInputs(context, resolved)
        return resolved
    }

    /**
     * キャラクター作成画面の武器カードから指定枠へ連動登録
     */
    fun assignWeaponToSlot(
        context: Context,
        slot: Int,
        sheet: CharacterSheet,
        weapon: WeaponEntry,
        weaponIndex: Int
    ): List<CalcPreset> {
        val opt = CharacterAttackOption(
            sourceType = "weapon",
            title = formatWeaponSlotTitle(sheet, weapon),
            detailLabel = weapon.name,
            baseK = sheet.calcWeaponEffectiveK(weapon),
            baseCritical = sheet.calcWeaponEffectiveCrit(weapon),
            baseDb = sheet.calcWeaponDb(weapon),
            hitScore = sheet.calcWeaponHit(weapon),
            weaponIndex = weaponIndex,
            skillKey = weapon.skillKey
        )
        return assignAttackOptionToSlot(context, slot, sheet, opt)
    }

    /**
     * キャラクターシート保存・JSON読込時の自動同期フック
     */
    fun onCharacterSaved(context: Context, sheet: CharacterSheet) {
        val db = Sw25Database.getInstance(context)
        val curLinkedId = getLinkedCharacterId(context)
        val isActiveChar = curLinkedId.isBlank() || curLinkedId == sheet.id

        val magicsCache by lazy { db.searchMagics(onlyWithPower = true).associateBy { it.id } }
        val existingProfile = loadProfileSlots(db, sheet.id)

        val updatedSlots: List<CalcPreset> = if (existingProfile == null || existingProfile.all { it.isEmpty }) {
            val opts = buildAttackOptionsForCharacter(context, sheet).take(SLOT_COUNT)
            (0 until SLOT_COUNT).map { idx ->
                val opt = opts.getOrNull(idx)
                if (opt == null) {
                    CalcPreset(slot = idx, isEmpty = true)
                } else {
                    CalcPreset(
                        slot = idx,
                        name = opt.title,
                        baseK = opt.baseK,
                        baseCritical = opt.baseCritical,
                        baseDb = opt.baseDb,
                        isEmpty = false,
                        characterId = sheet.id,
                        sourceType = opt.sourceType,
                        weaponIndex = opt.weaponIndex,
                        magicId = opt.magicId,
                        skillKey = opt.skillKey,
                        hitScore = opt.hitScore
                    )
                }
            }
        } else {
            val refreshed = existingProfile.map { p ->
                if (p.isEmpty) {
                    p
                } else if (p.sourceType == "weapon" && p.weaponIndex >= sheet.weapons.size) {
                    // 削除された武器枠はクリア
                    CalcPreset(slot = p.slot, isEmpty = true)
                } else if (p.characterId == sheet.id) {
                    resolvePresetAgainstSheet(p, sheet, magicsCache)
                } else {
                    p
                }
            }.toMutableList()

            // 新規追加された武器があれば空き枠へ自動セット
            sheet.weapons.forEachIndexed { wIdx, w ->
                if (w.name.isBlank()) return@forEachIndexed
                val alreadyAssigned = refreshed.any {
                    !it.isEmpty && it.sourceType == "weapon" && it.weaponIndex == wIdx
                }
                if (!alreadyAssigned) {
                    val emptyIdx = refreshed.indexOfFirst { it.isEmpty }
                    if (emptyIdx >= 0) {
                        refreshed[emptyIdx] = CalcPreset(
                            slot = emptyIdx,
                            name = formatWeaponSlotTitle(sheet, w),
                            baseK = sheet.calcWeaponEffectiveK(w),
                            baseCritical = sheet.calcWeaponEffectiveCrit(w),
                            baseDb = sheet.calcWeaponDb(w),
                            isEmpty = false,
                            characterId = sheet.id,
                            sourceType = "weapon",
                            weaponIndex = wIdx,
                            skillKey = w.skillKey,
                            hitScore = sheet.calcWeaponHit(w)
                        )
                    }
                }
            }
            refreshed
        }

        saveProfileSlots(db, sheet.id, updatedSlots)
        if (isActiveChar) {
            db.setKv(KEY_LINKED_CHAR_ID, sheet.id)
            val resolved = writeActiveSlotsAndProfile(context, updatedSlots, sheet.id, notify = true)
            mirrorActiveSlotToLastInputs(context, resolved)
        }
    }

    fun onCharacterDeleted(context: Context, deletedCharId: String) {
        val db = Sw25Database.getInstance(context)
        db.setKv(profileKvKey(deletedCharId), "")
        if (getLinkedCharacterId(context) == deletedCharId) {
            val remaining = CharacterRepository.loadAll(context)
            if (remaining.isNotEmpty()) {
                switchLinkedCharacter(context, remaining.first().id)
            } else {
                db.setKv(KEY_LINKED_CHAR_ID, "")
                val cleared = (0 until SLOT_COUNT).map { CalcPreset(slot = it, isEmpty = true) }
                writeActiveSlotsAndProfile(context, cleared, "", notify = true)
            }
        }
    }

    private fun mirrorActiveSlotToLastInputs(context: Context, presets: List<CalcPreset>) {
        val active = presets.getOrNull(getActiveSlot(context)) ?: return
        if (!active.isEmpty) {
            val db = Sw25Database.getInstance(context)
            db.setKv(KEY_LAST_K, active.effectiveK().toString())
            db.setKv(KEY_LAST_C, active.effectiveCritical().toString())
            db.setKv(KEY_LAST_DB, active.effectiveDb().toString())
        }
    }

    /**
     * 手動保存・バフ更新用（既存の連動メタデータを保持したまま保存）
     */
    fun saveSlot(
        context: Context,
        slot: Int,
        name: String,
        baseK: Int,
        baseCritical: Int,
        baseDb: Int,
        modifiers: List<StatModifier> = emptyList(),
        preserveCharacterLink: Boolean = false
    ): List<CalcPreset> {
        val linkedId = getLinkedCharacterId(context)
        val prev = loadRawSlots(context).getOrNull(slot)
        val preset = if (preserveCharacterLink && prev != null && prev.isCharacterLinked()) {
            prev.copy(
                slot = slot,
                name = name.trim(),
                baseK = baseK.coerceIn(0, 100),
                baseCritical = baseCritical.coerceIn(3, 13),
                baseDb = baseDb,
                modifiers = modifiers,
                isEmpty = false
            )
        } else {
            CalcPreset(
                slot = slot,
                name = name.trim(),
                baseK = baseK.coerceIn(0, 100),
                baseCritical = baseCritical.coerceIn(3, 13),
                baseDb = baseDb,
                modifiers = modifiers,
                isEmpty = false,
                characterId = linkedId,
                sourceType = "manual",
                isCustomNamed = true
            )
        }
        val current = loadRawSlots(context).toMutableList()
        current[slot] = preset
        return writeActiveSlotsAndProfile(context, current, linkedId, notify = true)
    }

    fun updateSlotModifiers(context: Context, slot: Int, modifiers: List<StatModifier>): List<CalcPreset> {
        val linkedId = getLinkedCharacterId(context)
        val current = loadRawSlots(context).toMutableList()
        val target = current.getOrNull(slot) ?: return loadAll(context)
        if (target.isEmpty) return loadAll(context)
        current[slot] = target.copy(modifiers = modifiers)
        val resolved = writeActiveSlotsAndProfile(context, current, linkedId, notify = true)
        mirrorActiveSlotToLastInputs(context, resolved)
        return resolved
    }

    fun renameSlot(context: Context, slot: Int, newName: String): List<CalcPreset> {
        val linkedId = getLinkedCharacterId(context)
        val current = loadRawSlots(context).toMutableList()
        val target = current[slot]
        val trimmed = newName.trim()
        current[slot] = target.copy(
            name = trimmed,
            isEmpty = false,
            isCustomNamed = trimmed.isNotEmpty()
        )
        return writeActiveSlotsAndProfile(context, current, linkedId, notify = true)
    }

    fun deleteSlot(context: Context, slot: Int): List<CalcPreset> {
        val linkedId = getLinkedCharacterId(context)
        val current = loadRawSlots(context).toMutableList()
        current[slot] = CalcPreset(slot = slot, isEmpty = true)
        return writeActiveSlotsAndProfile(context, current, linkedId, notify = true)
    }

    fun getActiveSlot(context: Context): Int =
        Sw25Database.getInstance(context).getKv(KEY_ACTIVE_SLOT, "0").toIntOrNull()?.coerceIn(0, SLOT_COUNT - 1) ?: 0

    fun setActiveSlot(context: Context, slot: Int) {
        Sw25Database.getInstance(context).setKv(KEY_ACTIVE_SLOT, slot.coerceIn(0, SLOT_COUNT - 1).toString())
    }
}
