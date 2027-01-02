package com.example.sw25floating.character

import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25EquipSort

/**
 * SW2.5 装備制限・習熟・必要筋力・技能／種族／身体的特徴・両手盾排他・魔法鎧ペナルティ統合ルールエンジン
 * （ルールブックⅠ〜Ⅲ、エピックトレジャリー、キャラクタービルディングブック、バトルマスタリー準拠）
 */
object Sw25EquipRules {

    val HAND_2H_USAGES = setOf("2H", "振2H", "突2H", "2H投")
    val HAND_1H_USAGES = setOf("1H", "1H両", "1H拳", "1H投", "1H騎")

    val SPECIAL_INSTRUMENT_WEAPON_NAMES = setOf(
        "バラスマラカ", "フィスタロッサム", "パーカッションフレイル", "ストリングボウ"
    )
    val SPECIAL_INSTRUMENT_SHIELD_NAMES = setOf("シンバルシールド")

    val GRAPPLER_COMPATIBLE_ARMOR_NAMES = setOf(
        "クロースアーマー",
        "ポイントガード",
        "アラミドコート",
        "ミモレの布鎧",
        "ミモレの上質布鎧",
        "ミモレの極上布鎧",
        "コンバットメイド／バトラースーツ",
        "リュンクスベスト",
        "フェニックスクローク",
        "ミラージュパッド",
        "ミラージュコート",
        "ミラージュドレス／スーツ",
        "スケイルガード",
        "リトルウィング",
        "ダンサーズクロス",
        "ポイントガード＋1",
        "アリーナ・シルクメイル"
    )

    val GRAPPLER_EXCLUSIVE_ARMOR_NAMES = setOf(
        "ポイントガード",
        "リュンクスベスト",
        "フェニックスクローク"
    )

    val AMMO_HOLDER_NAMES = setOf(
        "矢筒", "えびら", "ガンベルト", "バレットスリンガー", "バレットポーチ"
    )

    private val METAL_ARMOR_PENALTY_MAGICS = listOf(
        "lvSor" to "ソーサラー",
        "lvCon" to "コンジャラー",
        "lvFai" to "フェアリーテイマー",
        "lvDru" to "ドルイド",
        "lvDem" to "デーモンルーラー",
        "lvAby" to "アビスゲイザー",
        "lvWit" to "ウィッチ"
    )

    private val HEAVY_NONMETAL_PENALTY_MAGICS = listOf(
        "lvSor" to "ソーサラー",
        "lvCon" to "コンジャラー",
        "lvWit" to "ウィッチ"
    )

    private fun normalizeFeatText(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                'Ａ' -> sb.append('A')
                'Ｓ' -> sb.append('S')
                'Ｂ' -> sb.append('B')
                '／', '(', '（', ':', '：' -> sb.append('/')
                ')', '）', '》', '】', ']', '］', '\n', '\r', '、', ',', ' ' -> sb.append('|')
                '《', '【', '[', '［' -> sb.append('|')
                else -> sb.append(ch)
            }
        }
        return "|$sb|"
    }

    private fun normalizeArmorCategoryToken(token: String): String = when (token.trim()) {
        "非金属", "非金属鎧" -> "非金属鎧"
        "金属", "金属鎧" -> "金属鎧"
        "盾" -> "盾"
        else -> token.trim()
    }

    /**
     * 習得済み戦闘特技文字列から、指定種別("武器" or "防具")・ランク("A" or "S")の習熟カテゴリ集合を厳密抽出
     * 例: `《武器習熟A/ソード》` や `武器習熟A(ソード)` → `setOf("ソード")`（他カテゴリや部分一致の誤爆を完全防止）
     */
    fun extractMasteredCategories(featText: String, kind: String, tier: String): Set<String> {
        val norm = normalizeFeatText(featText)
        val regex = Regex("""\|${Regex.escape(kind)}習熟${Regex.escape(tier)}/([^|/]+)\|""")
        val out = LinkedHashSet<String>()
        for (m in regex.findAll(norm)) {
            val rawCat = m.groupValues[1].trim()
            if (rawCat.isBlank() || rawCat.contains("*")) continue
            val canon = if (kind == "防具") normalizeArmorCategoryToken(rawCat) else rawCat
            out.add(canon)
        }
        return out
    }

    fun hasWeaponMasteryA(sheet: CharacterSheet, categoryJa: String): Boolean {
        if (categoryJa.isBlank()) return false
        val feats = sheet.allFeatNamesCombined()
        if (hasWeaponMaster(sheet)) return true
        val aSet = extractMasteredCategories(feats, "武器", "A")
        val sSet = extractMasteredCategories(feats, "武器", "S")
        return categoryJa in aSet || categoryJa in sSet
    }

    fun hasWeaponMasteryS(sheet: CharacterSheet, categoryJa: String): Boolean {
        if (categoryJa.isBlank()) return false
        val feats = sheet.allFeatNamesCombined()
        if (hasWeaponMaster(sheet)) return true
        val sSet = extractMasteredCategories(feats, "武器", "S")
        return categoryJa in sSet
    }

    fun hasWeaponMaster(sheet: CharacterSheet): Boolean =
        sheet.allFeatNamesCombined().contains("武器の達人")

    fun hasArmorMasteryA(sheet: CharacterSheet, categoryJa: String): Boolean {
        val canon = normalizeArmorCategoryToken(categoryJa)
        if (canon.isBlank()) return false
        val feats = sheet.allFeatNamesCombined()
        if (hasArmorMaster(sheet)) return true
        val aSet = extractMasteredCategories(feats, "防具", "A")
        val sSet = extractMasteredCategories(feats, "防具", "S")
        return canon in aSet || canon in sSet
    }

    fun hasArmorMasteryS(sheet: CharacterSheet, categoryJa: String): Boolean {
        val canon = normalizeArmorCategoryToken(categoryJa)
        if (canon.isBlank()) return false
        val feats = sheet.allFeatNamesCombined()
        if (hasArmorMaster(sheet)) return true
        val sSet = extractMasteredCategories(feats, "防具", "S")
        return canon in sSet
    }

    fun hasArmorMaster(sheet: CharacterSheet): Boolean =
        sheet.allFeatNamesCombined().contains("防具の達人")

    fun hasSpecialInstrumentMastery(sheet: CharacterSheet): Boolean =
        sheet.allFeatNamesCombined().contains("特殊楽器習熟")

    fun hasAmbidexterity(sheet: CharacterSheet): Boolean {
        val feats = sheet.allFeatNamesCombined()
        return feats.contains("両手利き") || feats.contains("二刀流") || feats.contains("二刀無双")
    }

    fun hasDualWieldMastery(sheet: CharacterSheet): Boolean =
        sheet.allFeatNamesCombined().contains("二刀流")

    fun hasDualWieldUnmatched(sheet: CharacterSheet): Boolean =
        sheet.allFeatNamesCombined().contains("二刀無双")

    /**
     * 身体的特徴［牙］を持つか判定（リカント・獣変貌・シェイプアニマル・手動チェック等）
     */
    fun effectiveHasFang(sheet: CharacterSheet): Boolean {
        if (sheet.hasPhysicalFang) return true
        if (sheet.race.contains("リカント")) return true
        val combinedNotes = "${sheet.raceAbility}\n${sheet.statusEffectNote}\n${sheet.appearanceMemo}"
        if (combinedNotes.contains("牙") || combinedNotes.contains("獣変貌") ||
            combinedNotes.contains("ガルーダ") || combinedNotes.contains("バジリスク") ||
            combinedNotes.contains("ミノタウロス")
        ) return true
        val allArts = (sheet.artSlots.values.flatten() + listOf(sheet.craftsText)).joinToString("\n")
        return allArts.contains("シェイプアニマル")
    }

    /**
     * 身体的特徴［尻尾］を持つか判定（リルドラケン・練技【ドラゴンテイル】・手動チェック等）
     */
    fun effectiveHasTail(sheet: CharacterSheet): Boolean {
        if (sheet.hasPhysicalTail) return true
        if (sheet.race.contains("リルドラケン") && !sheet.race.contains("有毛種")) return true
        val allArts = (sheet.artSlots.values.flatten() + listOf(sheet.craftsText)).joinToString("\n")
        if (allArts.contains("ドラゴンテイル")) return true
        val combinedNotes = "${sheet.raceAbility}\n${sheet.statusEffectNote}\n${sheet.appearanceMemo}"
        return combinedNotes.contains("尻尾")
    }

    fun isSpecialInstrumentWeapon(name: String, description: String): Boolean =
        name in SPECIAL_INSTRUMENT_WEAPON_NAMES || description.contains("特殊楽器")

    fun isSpecialInstrumentShield(name: String, description: String): Boolean =
        name in SPECIAL_INSTRUMENT_SHIELD_NAMES || description.contains("特殊楽器")

    fun isThrowWeapon(name: String, description: String): Boolean =
        name == "投げ" || name == "イージーグリップ" || name == "ワールキャッチャー" || description.contains("投げを強化")

    fun isKickWeapon(name: String, description: String): Boolean =
        name == "キック" || description.contains("キックを強化")

    fun isGrapplerExclusiveWeapon(categoryJa: String, name: String, description: String): Boolean {
        if (isThrowWeapon(name, description)) return true
        if (description.contains("グラップラー専用")) return true
        if (name in setOf("エルエレナ・ケープ", "エルエレナ・ダンスケープ", "チャンピオン・セスタス")) return false
        if (categoryJa == "格闘" && name !in setOf("パンチ", "キック", "尻尾", "牙", "甲殻爪", "甲殻鋭爪", "甲殻烈爪", "甲殻剛爪", "甲殻烈爪（甲殻剛爪）") && name.isNotBlank()) {
            return true
        }
        return false
    }

    fun isGrapplerExclusiveArmor(name: String, description: String): Boolean =
        name in GRAPPLER_EXCLUSIVE_ARMOR_NAMES || description.contains("グラップラー専用")

    fun isGrapplerCompatibleArmor(name: String, categoryJa: String, description: String): Boolean {
        if (categoryJa != "非金属鎧") return false
        return name in GRAPPLER_COMPATIBLE_ARMOR_NAMES ||
            description.contains("グラップラー専用") ||
            description.contains("グラップラー装備可能")
    }

    /**
     * フェンサー技能使用時の必要筋力上限（公式ルール：筋力の半分［端数切り上げ］＝ (str + 1) / 2）
     */
    fun fencerReqStrLimit(sheet: CharacterSheet, effectiveStr: Int = sheet.str()): Int =
        (effectiveStr.coerceAtLeast(0) + 1) / 2

    /**
     * 武器ランク習熟チェック（装備不可なら理由文字列、装備可能なら null）
     */
    fun checkWeaponRankMastery(
        sheet: CharacterSheet,
        categoryJa: String,
        rank: String,
        isSpecialInstrument: Boolean = false
    ): String? {
        return when (rank.trim().uppercase()) {
            "", "-", "B" -> null
            "A" -> {
                if (hasWeaponMasteryA(sheet, categoryJa)) null
                else if (isSpecialInstrument && hasSpecialInstrumentMastery(sheet)) null
                else if (isSpecialInstrument) "要《武器習熟A/$categoryJa》または《特殊楽器習熟》"
                else "要《武器習熟A/$categoryJa》（他カテゴリの習熟では装備不可）"
            }
            "S" -> {
                if (hasWeaponMasteryS(sheet, categoryJa)) null
                else "要《武器習熟S/$categoryJa》または《武器の達人》"
            }
            "SS" -> {
                if (hasWeaponMaster(sheet)) null
                else "SSランク武器の装備には《武器の達人》が必要です"
            }
            else -> null
        }
    }

    /**
     * 防具・盾ランク習熟チェック（装備不可なら理由文字列、装備可能なら null）
     */
    fun checkArmorRankMastery(
        sheet: CharacterSheet,
        categoryJa: String,
        rank: String,
        isSpecialInstrument: Boolean = false
    ): String? {
        val canonCat = normalizeArmorCategoryToken(categoryJa)
        return when (rank.trim().uppercase()) {
            "", "-", "B" -> null
            "A" -> {
                if (hasArmorMasteryA(sheet, canonCat)) null
                else if (isSpecialInstrument && hasSpecialInstrumentMastery(sheet)) null
                else if (isSpecialInstrument) "要《防具習熟A/$canonCat》または《特殊楽器習熟》"
                else "要《防具習熟A/$canonCat》（他カテゴリの防具習熟では装備不可）"
            }
            "S" -> {
                if (hasArmorMasteryS(sheet, canonCat)) null
                else "要《防具習熟S/$canonCat》または《防具の達人》"
            }
            "SS" -> {
                if (hasArmorMaster(sheet)) null
                else "SSランク防具の装備には《防具の達人》が必要です"
            }
            else -> null
        }
    }

    /**
     * 指定した使用技能 (`skillKey`) でその武器を適法に扱えるか検証（不可なら理由文字列、可なら null）
     */
    fun checkSkillCanUseWeapon(
        sheet: CharacterSheet,
        skillKey: String,
        categoryJa: String,
        usage: String,
        name: String,
        description: String,
        reqStr: Int,
        rowNote: String = ""
    ): String? {
        val at = sheet.globalAtMods()
        val rowHash = NoteModifierParser.parseRowHash(rowNote)
        val effStr = rowHash.resolveStat("str", sheet.str()) + at.weaponReqStrLimitMod
        val fenLim = fencerReqStrLimit(sheet, effStr)

        val isThrow = isThrowWeapon(name, description)
        val isGrapEx = isGrapplerExclusiveWeapon(categoryJa, name, description)
        val isThrownMode = categoryJa == "投擲" || usage.contains("投")

        if (categoryJa == "ガン") {
            val hasQuickBulletOrCarcassGun = sheet.ownedInventory.any {
                it.quantity > 0 && (it.name.contains("即応弾") || it.name.contains("自在弾"))
            } || sheet.honorItems.any { it.name.contains("死骸銃遊戯") } ||
                name.contains("ブラッドリボルバー") || name.contains("デスリボルバー")
            if (sheet.skillLevel("lvSho") <= 0 || (sheet.skillLevel("lvMag") <= 0 && !hasQuickBulletOrCarcassGun)) {
                return "〈ガン〉にはシューター技能とマギテック技能（またはブルライト特産〈即応弾〉／〈自在弾〉）が必要です"
            }
            if (skillKey != "lvSho" && skillKey != "lvMag") {
                return "〈ガン〉の使用技能はシューター（＋マギテック魔力）のみ有効です"
            }
            if (reqStr > effStr) {
                return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
            }
            return null
        }

        if (categoryJa == "ボウ" || categoryJa == "クロスボウ") {
            if (sheet.skillLevel("lvSho") <= 0) {
                return "射撃武器（〈$categoryJa〉）にはシューター技能が必要です"
            }
            if (skillKey != "lvSho") {
                return "〈$categoryJa〉はシューター技能でのみ使用できます"
            }
            if (reqStr > effStr) {
                return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
            }
            return null
        }

        if (isThrow) {
            if (sheet.skillLevel("lvGra") <= 0) {
                return "〈投げ〉系武器にはグラップラー技能が必要です"
            }
            if (skillKey != "lvGra") {
                return "〈投げ〉系武器はグラップラー技能でのみ使用できます"
            }
            if (reqStr > effStr) {
                return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
            }
            return null
        }

        val hasAnyMeleeSkill = listOf("lvFig", "lvGra", "lvBat", "lvFen").any { sheet.skillLevel(it) > 0 }
        if (name == "パンチ" && !hasAnyMeleeSkill && reqStr <= effStr) {
            return null
        }

        return when (skillKey) {
            "lvGra" -> {
                if (sheet.skillLevel("lvGra") <= 0) return "グラップラー技能を習得していません"
                if (categoryJa != "格闘") return "グラップラー技能では〈格闘〉カテゴリの武器しか扱えません"
                if (reqStr > effStr) return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
                null
            }
            "lvFen" -> {
                if (sheet.skillLevel("lvFen") <= 0) return "フェンサー技能を習得していません"
                if (isGrapEx) return "グラップラー専用武器はフェンサー技能では扱えません"
                if (reqStr > fenLim) {
                    return "フェンサー技能の必要筋力上限（${fenLim}＝筋力${effStr}の半分［切上げ］）を超えています（必筋:${reqStr}）"
                }
                null
            }
            "lvBat" -> {
                if (sheet.skillLevel("lvBat") <= 0) return "バトルダンサー技能を習得していません"
                if (reqStr > effStr) return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
                null
            }
            "lvSho" -> {
                if (sheet.skillLevel("lvSho") <= 0) return "シューター技能を習得していません"
                if (!isThrownMode) return "シューター技能では射撃武器または投擲用法の武器のみ扱えます"
                if (isGrapEx) return "グラップラー専用武器はシューター技能では扱えません"
                if (reqStr > effStr) return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
                null
            }
            "lvFig" -> {
                if (isGrapEx) return "グラップラー専用武器はファイター技能では扱えません（要グラップラー／バトルダンサー）"
                val anyCombatSkill = listOf("lvFig", "lvGra", "lvBat", "lvFen", "lvSho").any { sheet.skillLevel(it) > 0 }
                if (anyCombatSkill && sheet.skillLevel("lvFig") <= 0) {
                    return "ファイター技能を習得していません"
                }
                if (reqStr > effStr) return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
                null
            }
            else -> {
                if (isGrapEx) return "グラップラー専用武器です"
                if (reqStr > effStr) return "必要筋力(${reqStr})が現在の筋力上限(${effStr})を超えています"
                null
            }
        }
    }

    /**
     * 現在有効な〈盾〉（メイン防具コンボでチェックされている盾）を取得
     */
    fun activeEquippedShield(sheet: CharacterSheet): ArmorEntry? {
        val checked = sheet.armorCombos.firstOrNull()?.checkedIndices?.toSet() ?: sheet.armors.indices.toSet()
        return sheet.armors.withIndex().firstOrNull { (idx, a) ->
            idx in checked && a.category == "盾" && a.name.isNotBlank()
        }?.value
    }

    /**
     * このキャラクターがマスタ武器 (`mw`) を装備可能か総合判定し、
     * 装備可能な場合は最適な `skillKey` を返し、装備不可の場合はその理由を返す。
     */
    data class WeaponCheckResult(
        val canEquip: Boolean,
        val recommendedSkillKey: String,
        val reason: String? = null
    )

    fun evaluateWeaponEligibility(
        sheet: CharacterSheet,
        mw: MasterWeapon,
        weaponSlotIndex: Int = 0,
        preferredSkillKey: String = ""
    ): WeaponCheckResult {
        val cat = mw.displayCategory
        val specInst = isSpecialInstrumentWeapon(mw.name, mw.description)

        // 1. カテゴリ別ランク・武器習熟チェック
        checkWeaponRankMastery(sheet, cat, mw.rank, specInst)?.let {
            return WeaponCheckResult(false, preferredSkillKey.ifBlank { "lvFig" }, it)
        }

        // 2. 身体的特徴（牙・尻尾）・流派秘伝・装飾品干渉チェック
        if (mw.name == "牙" || mw.description.contains("牙が必要")) {
            if (!effectiveHasFang(sheet)) {
                return WeaponCheckResult(
                    false,
                    "lvGra",
                    "身体的特徴［牙］が必要です（リカント等、または装備タブの［牙］特徴チェック）"
                )
            }
        }
        if (mw.name in setOf("甲殻爪", "甲殻鋭爪", "甲殻烈爪", "甲殻剛爪", "甲殻烈爪（甲殻剛爪）")) {
            val isTannoz = sheet.race.contains("タンノズ") || sheet.raceAbility.contains("甲殻の手")
            if (!isTannoz) {
                return WeaponCheckResult(false, "lvGra", "タンノズのウィークリング種族特徴［甲殻の手］専用武器です")
            }
        }
        if (mw.name == "尻尾" || mw.description.contains("尻尾が必要")) {
            if (!effectiveHasTail(sheet)) {
                return WeaponCheckResult(
                    false,
                    "lvGra",
                    "身体的特徴［尻尾］が必要です（リルドラケン・練技【ドラゴンテイル】・または［尻尾］特徴チェック）"
                )
            }
        }
        if (mw.name in setOf("鉄砂拳", "鉄砂鋼拳", "鉄砂金剛拳") &&
            !sheet.allFeatNamesCombined().contains("鉄拳鈍輝") &&
            !MartialSchoolCatalog.hasSecret(sheet, "鉄拳鈍輝")
        ) {
            return WeaponCheckResult(false, "lvGra", "流派秘伝《鉄拳鈍輝》の習得が必要です")
        }
        if (isKickWeapon(mw.name, mw.description) &&
            sheet.accessories.any { it.name == "ステイブルフィート" }
        ) {
            return WeaponCheckResult(false, "lvGra", "装飾品〈ステイブルフィート〉装備中は〈キック〉系武器を使用できません")
        }

        // 3. 格闘専用（投げ＝要グラップラー、その他グラップラー専用＝要グラップラーorバトルダンサー）
        if (isThrowWeapon(mw.name, mw.description) && sheet.skillLevel("lvGra") <= 0) {
            return WeaponCheckResult(false, "lvGra", "〈投げ〉系武器にはグラップラー技能が必要です")
        }
        if (isGrapplerExclusiveWeapon(cat, mw.name, mw.description) &&
            sheet.skillLevel("lvGra") <= 0 && sheet.skillLevel("lvBat") <= 0
        ) {
            return WeaponCheckResult(false, "lvGra", "グラップラー専用武器のため、グラップラーまたはバトルダンサー技能が必要です")
        }

        // 4. グラップラー専業キャラクターは〈格闘〉以外の武器を装備不可
        val fig = sheet.skillLevel("lvFig")
        val gra = sheet.skillLevel("lvGra")
        val bat = sheet.skillLevel("lvBat")
        val fen = sheet.skillLevel("lvFen")
        val sho = sheet.skillLevel("lvSho")
        if (gra > 0 && fig == 0 && bat == 0 && fen == 0 && sho == 0 && cat != "格闘") {
            return WeaponCheckResult(false, "lvGra", "グラップラー技能のみのキャラクターは〈格闘〉武器しか装備できません")
        }

        // 5. 両手用法（2H）と装備中の〈盾〉の排他チェック（メイン武器枠または全枠共通）
        val shield = activeEquippedShield(sheet)
        if (shield != null && mw.usage in HAND_2H_USAGES && !isThrowWeapon(mw.name, mw.description)) {
            return WeaponCheckResult(
                false,
                preferredSkillKey.ifBlank { "lvFig" },
                "〈盾〉「${shield.name}」を装備中は両手(${mw.usage})武器を同時装備できません（先に盾を外すか1H用法を選択）"
            )
        }

        // 6. 習得技能と必要筋力（フェンサー筋力半分ルール含む）の適合判定
        if (cat == "ガン") {
            val err = checkSkillCanUseWeapon(sheet, "lvSho", cat, mw.usage, mw.name, mw.description, mw.reqStr)
            return if (err == null) WeaponCheckResult(true, "lvSho", null)
            else WeaponCheckResult(false, "lvSho", err)
        }
        if (cat == "ボウ" || cat == "クロスボウ") {
            val err = checkSkillCanUseWeapon(sheet, "lvSho", cat, mw.usage, mw.name, mw.description, mw.reqStr)
            return if (err == null) WeaponCheckResult(true, "lvSho", null)
            else WeaponCheckResult(false, "lvSho", err)
        }
        if (isThrowWeapon(mw.name, mw.description)) {
            val err = checkSkillCanUseWeapon(sheet, "lvGra", cat, mw.usage, mw.name, mw.description, mw.reqStr)
            return if (err == null) WeaponCheckResult(true, "lvGra", null)
            else WeaponCheckResult(false, "lvGra", err)
        }

        val learnedCandidates = listOf("lvFig", "lvBat", "lvGra", "lvFen", "lvSho")
            .filter { sheet.skillLevel(it) > 0 }
            .sortedByDescending { sheet.skillLevel(it) }

        if (learnedCandidates.isEmpty()) {
            // 戦士・射撃系技能を一切持たない純魔法使い等（メイジスタッフやナイフ等の保持）
            val err = checkSkillCanUseWeapon(sheet, "lvFig", cat, mw.usage, mw.name, mw.description, mw.reqStr)
            return if (err == null) WeaponCheckResult(true, "lvFig", null)
            else WeaponCheckResult(false, "lvFig", err)
        }

        // 優先指定された技能が習得済みかつ適法ならそれを維持
        if (preferredSkillKey in learnedCandidates) {
            val prefErr = checkSkillCanUseWeapon(sheet, preferredSkillKey, cat, mw.usage, mw.name, mw.description, mw.reqStr)
            if (prefErr == null) {
                return WeaponCheckResult(true, preferredSkillKey, null)
            }
        }

        // 習得済み技能の中に1つでも適法に扱える技能があれば採用
        var firstError: String? = null
        for (sk in learnedCandidates) {
            val err = checkSkillCanUseWeapon(sheet, sk, cat, mw.usage, mw.name, mw.description, mw.reqStr)
            if (err == null) {
                return WeaponCheckResult(true, sk, null)
            }
            if (firstError == null) firstError = err
        }

        return WeaponCheckResult(
            false,
            learnedCandidates.first(),
            firstError ?: "習得している技能または必要筋力の条件を満たしていません"
        )
    }

    /**
     * 防具・盾 (`ma`) を装備可能か総合判定（装備不可なら理由文字列、可能なら null）
     */
    fun checkArmorEligibility(
        sheet: CharacterSheet,
        ma: MasterArmor
    ): String? {
        val cat = ma.displayCategory
        val isShield = cat == "盾"
        val specInst = isSpecialInstrumentShield(ma.name, ma.description)

        // 1. カテゴリ別ランク・防具習熟チェック（非金属鎧 / 金属鎧 / 盾 は完全に独立）
        checkArmorRankMastery(sheet, cat, ma.rank, specInst)?.let { return it }

        val fig = sheet.skillLevel("lvFig")
        val gra = sheet.skillLevel("lvGra")
        val bat = sheet.skillLevel("lvBat")
        val fen = sheet.skillLevel("lvFen")

        // 2. 「グラップラー専用」防具（ポイントガード・リュンクスベスト・フェニックスクローク）の逆方向制限
        if (isGrapplerExclusiveArmor(ma.name, ma.description) && gra <= 0 && bat <= 0) {
            return "「グラップラー専用」防具のため、グラップラーまたはバトルダンサー技能が必要です"
        }

        // 3. グラップラー／バトルダンサーの防具・盾制限（ファイター・フェンサー非兼業時）
        if ((gra > 0 || bat > 0) && fig == 0 && fen == 0) {
            if (isShield) {
                return "グラップラー／バトルダンサーは〈盾〉を装備できません"
            }
            if (!isGrapplerCompatibleArmor(ma.name, cat, ma.description)) {
                return "グラップラー／バトルダンサーは「グラップラー専用・装備可能」の非金属鎧しか装備できません"
            }
        }

        // 4. 必要筋力チェック（ファイター非兼業のフェンサーは鎧・盾も筋力の半分まで！）
        val curStr = sheet.str()
        if (fen > 0 && fig == 0) {
            val fenLim = fencerReqStrLimit(sheet, curStr)
            if (ma.reqStr > fenLim) {
                return "フェンサー技能の必要筋力上限（${fenLim}＝筋力${curStr}の半分［切上げ］）を超えています（必筋:${ma.reqStr}）"
            }
        } else if (ma.reqStr > curStr) {
            return "必要筋力(${ma.reqStr})が現在の筋力(${curStr})を超えています"
        }

        // 5. 両手(2H)武器と〈盾〉の同時装備制限
        if (isShield) {
            val main2h = sheet.weapons.firstOrNull {
                it.name.isNotBlank() &&
                    it.name !in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES &&
                    it.usage in HAND_2H_USAGES
            }
            if (main2h != null) {
                return "両手用法の武器「${main2h.name}(${main2h.usage})」を装備中は〈盾〉を同時装備できません（先に武器を1Hに変更または解除してください）"
            }
        }

        return null
    }

    /**
     * 装飾品の装備可能部位マッチ判定（マルチ部位 `"右手/左手/腰/他"` 等に対応）
     */
    fun doesAccessoryFitSlot(rawSlotPart: String, targetUiSlot: String, allowAnyInOther: Boolean = false): Boolean {
        val trimmed = rawSlotPart.trim()
        if (trimmed.isBlank() || trimmed == "任意") return true

        val parts = trimmed.split("/", "／", "・", ",").map { it.trim() }.filter { it.isNotEmpty() }
        if ("任意" in parts) return true

        if (targetUiSlot == "他" && allowAnyInOther) {
            // ヴァルツガントレット等は「部位：その他」装着不可（BM p.84）
            if (parts.none { it == "他" || it == "その他" } && parts.all { it == "右手" || it == "左手" } && parts.size == 2) {
                return false
            }
            return true
        }

        return when (targetUiSlot) {
            "右手" -> "右手" in parts || "手" in parts
            "左手" -> "左手" in parts || "手" in parts
            "他" -> "他" in parts || "その他" in parts
            else -> targetUiSlot in parts
        }
    }

    /**
     * 装飾品・技能用アイテム (`ma`) を指定部位に装備可能か判定（不可なら理由文字列、可能なら null）
     */
    fun checkAccessoryEligibility(
        sheet: CharacterSheet,
        ma: MasterAccessory,
        targetUiSlot: String,
        currentAccessoryIndex: Int,
        allowAnyInOther: Boolean = false
    ): String? {
        // メイガスアーツ p.12-13: 高位ジオグラフのジオマンサー技能レベル制限
        if (ma.name in setOf("熟達のジオグラフ", "天壊のジオグラフ", "地壊のジオグラフ", "人壊のジオグラフ") && sheet.skillLevel("lvGeo") < 5) {
            return "〈${ma.name}〉の使用にはジオマンサー技能レベル5以上が必要です（現在Lv.${sheet.skillLevel("lvGeo")}）"
        }
        if (ma.name == "太極のジオグラフ" && sheet.skillLevel("lvGeo") < 10) {
            return "〈太極のジオグラフ〉の使用にはジオマンサー技能レベル10以上が必要です（現在Lv.${sheet.skillLevel("lvGeo")}）"
        }
        if (ma.name == "ヴァルツガントレット" && targetUiSlot == "他") {
            return "〈ヴァルツガントレット〉は部位「他」には装備できません（右手／左手のみ）"
        }
        if (!doesAccessoryFitSlot(ma.slotPart, targetUiSlot, allowAnyInOther)) {
            return "部位［$targetUiSlot］には装備できません（対応部位: ${ma.slotPart.ifBlank { "任意" }}）"
        }

        // 1. 武器習熟が必要な収納具（CBB p.149）
        if (ma.name == "えびら") {
            if (!hasWeaponMasteryA(sheet, "ボウ") && !hasWeaponMasteryA(sheet, "クロスボウ")) {
                return "〈えびら〉の装備には《武器習熟A/ボウ》または《武器習熟A/クロスボウ》が必要です"
            }
        }
        if (ma.name == "バレットポーチ") {
            if (!hasWeaponMasteryA(sheet, "ガン")) {
                return "〈バレットポーチ〉の装備には《武器習熟A/ガン》が必要です"
            }
        }

        // 2. 矢筒・えびら・ガンベルト・バレットスリンガー・バレットポーチは合計2個まで（CBB p.149 ※1）
        if (ma.name in AMMO_HOLDER_NAMES) {
            val otherHolders = sheet.accessories.withIndex().count { (idx, acc) ->
                idx != currentAccessoryIndex && acc.name in AMMO_HOLDER_NAMES
            }
            if (otherHolders >= 2) {
                return "矢弾収納具（矢筒・えびら・ガンベルト等）はすべて合わせて同時に2つまでしか装備できません"
            }
        }

        // 3. 〈ステイブルフィート〉と〈キック〉系武器の競合（BM p.84）
        if (ma.name == "ステイブルフィート") {
            val kickW = sheet.weapons.firstOrNull { isKickWeapon(it.name, it.note) || it.name in setOf("キック", "スパイクブーツ", "ソリッドヒール", "シンガード", "シンプレート", "スタンパー", "パワーアンクル", "ハードキッカー") }
            if (kickW != null) {
                return "〈キック〉系武器「${kickW.name}」を装備中は〈ステイブルフィート〉を装備できません"
            }
        }

        return null
    }

    /**
     * 鎧による魔法行使ペナルティの警告文算出（CBB p.60: 金属鎧=-4、必筋10以上の非金属鎧=-2）
     */
    fun calcArmorMagicPenaltyNote(sheet: CharacterSheet, armorsToCheck: List<ArmorEntry>): String? {
        val hasMetal = armorsToCheck.any { it.name.isNotBlank() && it.category == "金属鎧" }
        val hasHeavyNonMetal = armorsToCheck.any { it.name.isNotBlank() && it.category == "非金属鎧" && it.reqStr >= 10 }
        if (!hasMetal && !hasHeavyNonMetal) return null

        val notes = mutableListOf<String>()
        if (hasMetal) {
            val affected = METAL_ARMOR_PENALTY_MAGICS
                .filter { (k, _) -> sheet.skillLevel(k) > 0 }
                .map { it.second }
            if (affected.isNotEmpty()) {
                notes.add("金属鎧により${affected.joinToString("・")}の魔法行使判定-4")
            }
        }
        if (hasHeavyNonMetal) {
            val affected = HEAVY_NONMETAL_PENALTY_MAGICS
                .filter { (k, _) -> sheet.skillLevel(k) > 0 }
                .map { it.second }
            if (affected.isNotEmpty() && !hasMetal) {
                notes.add("必筋10以上の非金属鎧により${affected.joinToString("・")}の魔法行使判定-2")
            }
        }
        if (notes.isEmpty()) return null
        val nightmareSuffix = if (sheet.race.contains("ナイトメア")) "（※［異貌］中はペナルティ無効）" else ""
        return notes.joinToString(" / ") + nightmareSuffix
    }

    /**
     * 現在装備中の全スロット（武器・鎧・盾・装飾品・二刀流・魔法鎧ペナルティ）のルール適合監査レポート
     */
    fun auditCharacterEquipment(
        sheet: CharacterSheet,
        masterWeapons: List<MasterWeapon>,
        masterArmors: List<MasterArmor>
    ): List<String> {
        val issues = mutableListOf<String>()

        // 1. 各装備武器の検証
        sheet.weapons.forEachIndexed { idx, w ->
            if (w.name.isBlank()) return@forEachIndexed
            val mw = masterWeapons.firstOrNull { it.name == w.name && it.usage == w.usage }
                ?: masterWeapons.firstOrNull { it.name == w.name }
            val rank = mw?.rank ?: ""
            val desc = mw?.description ?: ""
            val specInst = isSpecialInstrumentWeapon(w.name, desc)

            checkWeaponRankMastery(sheet, w.category, rank, specInst)?.let {
                issues.add("⛔ 武器${idx + 1}「${w.name}」: $it")
            }
            if ((w.name == "牙" || desc.contains("牙が必要")) && !effectiveHasFang(sheet)) {
                issues.add("⛔ 武器${idx + 1}「${w.name}」: 身体的特徴［牙］がありません")
            }
            if ((w.name == "尻尾" || desc.contains("尻尾が必要")) && !effectiveHasTail(sheet)) {
                issues.add("⛔ 武器${idx + 1}「${w.name}」: 身体的特徴［尻尾］がありません")
            }
            if (isKickWeapon(w.name, desc) && sheet.accessories.any { it.name == "ステイブルフィート" }) {
                issues.add("⛔ 武器${idx + 1}「${w.name}」: 〈ステイブルフィート〉装備中は〈キック〉不可")
            }
            checkSkillCanUseWeapon(sheet, w.skillKey, w.category, w.usage, w.name, desc, w.reqStr, w.note)?.let {
                issues.add("⛔ 武器${idx + 1}「${w.name}」: $it")
            }
        }

        // 2. アクティブ防具・盾の検証
        val primaryCombo = sheet.armorCombos.firstOrNull()
        val checkedIndices = primaryCombo?.checkedIndices?.toSet() ?: sheet.armors.indices.toSet()
        val activeArmors = sheet.armors.filterIndexed { idx, a -> idx in checkedIndices && a.name.isNotBlank() }

        activeArmors.forEach { a ->
            val ma = masterArmors.firstOrNull { it.name == a.name } ?: MasterArmor(
                id = "", name = a.name, categoryEn = "", categoryJa = a.category,
                rank = "", reqStr = a.reqStr, eva = a.evaMod, def = a.defPoint, price = null
            )
            checkArmorEligibility(sheet, ma)?.let {
                issues.add("⛔ 防具「${a.name}」: $it")
            }
            if (a.name == "スーツアーマー") {
                issues.add("⚠ 〈スーツアーマー〉装備中: 器用度-6（自動反映済）・全力移動不可")
            }
        }

        // 3. 両手武器と盾の同時装備監査
        val shield = activeEquippedShield(sheet)
        if (shield != null) {
            sheet.weapons.filter {
                it.name.isNotBlank() &&
                    it.name !in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES &&
                    it.usage in HAND_2H_USAGES &&
                    !isThrowWeapon(it.name, "")
            }.forEach { w ->
                issues.add("⛔ 「${w.name}(${w.usage})」と盾「${shield.name}」は両手が塞がるため同時装備できません")
            }
        }

        // 4. 《両手利き》・《二刀流》・《二刀無双》監査
        val hand1hWeapons = sheet.weapons.filter {
            it.name.isNotBlank() &&
                it.name != "パンチ" &&
                it.usage in setOf("1H", "1H両", "1H拳", "1H投")
        }
        // 同一武器の1H両/2H別モード登録は除外
        val distinctHand1hCount = hand1hWeapons.size
        if (distinctHand1hCount >= 2) {
            if (hasAmbidexterity(sheet)) {
                if (!hasDualWieldUnmatched(sheet)) {
                    val over20 = hand1hWeapons.filter { it.reqStr > 20 }
                    if (over20.isNotEmpty()) {
                        issues.add("⚠ 《両手利き》は必要筋力20以下の1H武器のみ同時使用可（超過: ${over20.joinToString { it.name }}／要《二刀無双》）")
                    }
                }
                if (shield != null) {
                    issues.add("ℹ 《両手利き》で2本の片手武器を同時使用する手番は盾「${shield.name}」を構えられません")
                } else if (!hasDualWieldMastery(sheet)) {
                    issues.add("ℹ 《両手利き》二刀攻撃時は両方の命中力判定に -2（《二刀流》習得で解消）")
                }
            } else {
                issues.add("ℹ 片手武器を複数登録中（《両手利き》未習得のため同一手番での二刀同時攻撃は不可）")
            }
        }

        // 5. 魔法使い系技能の鎧ペナルティ監査
        calcArmorMagicPenaltyNote(sheet, activeArmors)?.let {
            issues.add("⚠ $it")
        }

        // 6. 装飾品の習熟・個数・条件監査
        val holderCount = sheet.accessories.count { it.name in AMMO_HOLDER_NAMES }
        if (holderCount > 2) {
            issues.add("⛔ 矢弾収納具（矢筒・えびら・ガンベルト等）が${holderCount}個装備されています（上限2個）")
        }
        if (sheet.accessories.any { it.name == "えびら" } &&
            !hasWeaponMasteryA(sheet, "ボウ") && !hasWeaponMasteryA(sheet, "クロスボウ")
        ) {
            issues.add("⛔ 〈えびら〉には《武器習熟A/ボウ》または《武器習熟A/クロスボウ》が必要です")
        }
        if (sheet.accessories.any { it.name == "バレットポーチ" } && !hasWeaponMasteryA(sheet, "ガン")) {
            issues.add("⛔ 〈バレットポーチ〉には《武器習熟A/ガン》が必要です")
        }
        if (sheet.accessories.any { it.name == "レースアップコルセット" } && sheet.skillLevel("lvBat") < 3) {
            issues.add("ℹ 〈レースアップコルセット〉の防護点+1にはバトルダンサーLv3以上が必要です")
        }

        return issues.distinct()
    }

    /**
     * 現在の特技習熟カテゴリ・身体的特徴・フェンサー必筋上限の簡易ステータス文字列を生成
     */
    fun buildActiveRuleProfileSummary(sheet: CharacterSheet): String {
        val parts = mutableListOf<String>()
        val feats = sheet.allFeatNamesCombined()

        if (hasWeaponMaster(sheet)) {
            parts.add("武器の達人(全SS可)")
        } else {
            val wa = extractMasteredCategories(feats, "武器", "A")
            val ws = extractMasteredCategories(feats, "武器", "S")
            if (ws.isNotEmpty()) parts.add("武器習熟S:${ws.joinToString("・")}")
            val onlyA = wa - ws
            if (onlyA.isNotEmpty()) parts.add("武器習熟A:${onlyA.joinToString("・")}")
        }

        if (hasArmorMaster(sheet)) {
            parts.add("防具の達人(全SS可)")
        } else {
            val aa = extractMasteredCategories(feats, "防具", "A")
            val asSet = extractMasteredCategories(feats, "防具", "S")
            if (asSet.isNotEmpty()) parts.add("防具習熟S:${asSet.joinToString("・")}")
            val onlyAa = aa - asSet
            if (onlyAa.isNotEmpty()) parts.add("防具習熟A:${onlyAa.joinToString("・")}")
        }

        if (hasSpecialInstrumentMastery(sheet)) {
            parts.add("特殊楽器習熟")
        }

        if (sheet.skillLevel("lvFen") > 0) {
            val lim = fencerReqStrLimit(sheet)
            parts.add("フェンサー必筋上限:$lim(切上げ)")
        }

        val traits = mutableListOf<String>()
        if (effectiveHasFang(sheet)) traits.add("牙")
        if (effectiveHasTail(sheet)) traits.add("尻尾")
        if (traits.isNotEmpty()) {
            parts.add("身体特徴:${traits.joinToString("・")}")
        }

        return if (parts.isEmpty()) "習熟なし（Bランク装備のみ可）" else parts.joinToString(" ／ ")
    }
}
