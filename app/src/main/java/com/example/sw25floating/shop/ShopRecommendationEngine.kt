package com.example.sw25floating.shop

import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.Sw25EquipRules
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterShopItem
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25EquipSort

/**
 * キャラクターデータ（習得技能・特技習熟・能力値ボーナス境界・現在装備・所持インベントリ・所持金）を多角的に解析し、
 * ショップ店頭で「何をおすすめすべきか」と「その理由」を自動判断する推薦エンジン
 */
object ShopRecommendationEngine {

    enum class NeedBucket(val label: String, val maxSlotsAll: Int, val maxSlotsFiltered: Int) {
        ESSENTIAL_TOOL("必需品・触媒", 3, 3),
        AMMO("矢弾・収納", 2, 2),
        WEAPON_UPGRADE("武器強化", 2, 3),
        ARMOR_UPGRADE("防具・盾強化", 2, 3),
        STAT_BREAKPOINT("能力B突破・装飾", 2, 3),
        CONSUMABLE("回復・魔晶石", 2, 2)
    }

    data class ItemRecommendation(
        val item: MasterShopItem,
        val buyPrice: Int,
        val score: Int,
        val bucket: NeedBucket,
        val badge: String,
        val reason: String,
        val affordable: Boolean
    )

    data class CharacterDiagnosis(
        val roleHeadline: String,
        val detectedNeeds: List<String>,
        val recommendations: List<ItemRecommendation>
    )

    private fun countOwnedByName(sheet: CharacterSheet, vararg names: String): Int {
        val targetSet = names.toSet()
        val invSum = sheet.ownedInventory.filter { it.name in targetSet }.sumOf { it.quantity }
        val eqAcc = if (invSum == 0) sheet.accessories.count { it.name in targetSet } else 0
        val eqWep = if (invSum == 0) sheet.weapons.count { it.name in targetSet } else 0
        val eqArm = if (invSum == 0) sheet.armors.count { it.name in targetSet } else 0
        return maxOf(invSum, eqAcc + eqWep + eqArm)
    }

    private fun countOwnedContaining(sheet: CharacterSheet, keyword: String): Int {
        val invSum = sheet.ownedInventory.filter { it.name.contains(keyword) }.sumOf { it.quantity }
        val eqAcc = sheet.accessories.count { it.name.contains(keyword) }
        return maxOf(invSum, eqAcc)
    }

    private fun weaponOffenseMetric(sheet: CharacterSheet, mw: MasterWeapon, skillKey: String): Double {
        val tempEntry = WeaponEntry(
            name = mw.name,
            usage = mw.usage,
            reqStr = mw.reqStr,
            hitMod = mw.hit,
            k = mw.k,
            critical = mw.c,
            extraDb = mw.db,
            category = mw.displayCategory,
            skillKey = skillKey
        )
        val hit = sheet.calcWeaponHit(tempEntry)
        val effK = sheet.calcWeaponEffectiveK(tempEntry)
        val effC = sheet.calcWeaponEffectiveCrit(tempEntry)
        val db = sheet.calcWeaponDb(tempEntry)
        val hasHissatsu = sheet.allFeatNamesCombined().contains("必殺攻撃")
        val critWeight = if (skillKey == "lvFen" || hasHissatsu) 2.6 else 1.3
        val critScore = (12 - effC).coerceAtLeast(0) * critWeight
        return effK * 0.55 + db * 1.65 + hit * 1.9 + critScore
    }

    private fun currentWeaponBaseline(sheet: CharacterSheet): Pair<WeaponEntry?, Double> {
        val realWeapons = sheet.weapons.filter {
            it.name.isNotBlank() && it.name != "パンチ" && it.name != "武器"
        }
        if (realWeapons.isEmpty()) return null to 0.0
        var bestW: WeaponEntry? = null
        var bestScore = -999.0
        for (w in realWeapons) {
            val hit = sheet.calcWeaponHit(w)
            val effK = sheet.calcWeaponEffectiveK(w)
            val effC = sheet.calcWeaponEffectiveCrit(w)
            val db = sheet.calcWeaponDb(w)
            val hasHissatsu = sheet.allFeatNamesCombined().contains("必殺攻撃")
            val critWeight = if (w.skillKey == "lvFen" || hasHissatsu) 2.6 else 1.3
            val sc = effK * 0.55 + db * 1.65 + hit * 1.9 + (12 - effC).coerceAtLeast(0) * critWeight
            if (sc > bestScore) {
                bestScore = sc
                bestW = w
            }
        }
        return bestW to bestScore
    }

    /**
     * 現在のキャラクターシートと店頭商品一覧から、おすすめ診断レポートと推薦アイテムリストを生成
     */
    fun diagnoseAndRecommend(
        sheet: CharacterSheet,
        shelfItems: List<MasterShopItem>,
        priceCalc: (MasterShopItem) -> Int,
        allWeapons: List<MasterWeapon>,
        allArmors: List<MasterArmor>,
        allAccessories: List<MasterAccessory>,
        isFilteredCategory: Boolean
    ): CharacterDiagnosis {
        val fig = sheet.skillLevel("lvFig")
        val gra = sheet.skillLevel("lvGra")
        val bat = sheet.skillLevel("lvBat")
        val fen = sheet.skillLevel("lvFen")
        val sho = sheet.skillLevel("lvSho")
        val mag = sheet.skillLevel("lvMag")
        val pri = sheet.skillLevel("lvPri")
        val sor = sheet.skillLevel("lvSor")
        val con = sheet.skillLevel("lvCon")
        val wit = sheet.skillLevel("lvWit")
        val fai = sheet.skillLevel("lvFai")
        val dru = sheet.skillLevel("lvDru")
        val dem = sheet.skillLevel("lvDem")
        val aby = sheet.skillLevel("lvAby")
        val sco = sheet.skillLevel("lvSco")
        val ran = sheet.skillLevel("lvRan")
        val sag = sheet.skillLevel("lvSag")
        val enh = sheet.skillLevel("lvEnh")
        val bar = sheet.skillLevel("lvBar")
        val rid = sheet.skillLevel("lvRid")
        val alc = sheet.skillLevel("lvAlc")
        val geo = sheet.skillLevel("lvGeo")
        val war = sheet.skillLevel("lvWar")

        val isGunner = sho > 0 && mag > 0
        val hasAnyWarrior = fig > 0 || gra > 0 || bat > 0 || fen > 0 || sho > 0
        val totalMagicLv = sheet.magicLvSum()
        val feats = sheet.allFeatNamesCombined()
        val masteredWeaponA = Sw25EquipRules.extractMasteredCategories(feats, "武器", "A")
        val masteredWeaponS = Sw25EquipRules.extractMasteredCategories(feats, "武器", "S")
        val masteredWeaponAll = masteredWeaponA + masteredWeaponS
        val masteredArmorAll = Sw25EquipRules.extractMasteredCategories(feats, "防具", "A") +
            Sw25EquipRules.extractMasteredCategories(feats, "防具", "S")

        val primaryRole = when {
            isGunner -> "魔動機射手（マギテックLv$mag / シューターLv$sho）"
            sho > 0 && sho >= maxOf(fig, gra, bat, fen) -> "射手（シューターLv$sho）"
            gra > 0 && gra >= maxOf(fig, bat, fen) -> "拳闘士（グラップラーLv$gra）"
            bat > 0 && bat >= maxOf(fig, gra, fen) -> "戦舞士（バトルダンサーLv$bat）"
            fen > 0 && fen >= fig -> "軽戦士（フェンサーLv$fen / 必筋上限${Sw25EquipRules.fencerReqStrLimit(sheet)}）"
            fig > 0 -> "前衛戦士（ファイターLv$fig）"
            totalMagicLv > 0 -> "魔法使い系（最高魔力Lv.${CharacterSheet.MAGIC_SKILL_KEYS.maxOfOrNull { sheet.skillLevel(it) } ?: 0}）"
            else -> "冒険者（Lv.${sheet.adventurerLevel()}）"
        }

        val needsNotes = mutableListOf<String>()
        val (curBestW, curBestWScore) = currentWeaponBaseline(sheet)

        val primaryCombo = sheet.armorCombos.firstOrNull()
        val checkedArmors = primaryCombo?.checkedIndices?.toSet() ?: sheet.armors.indices.toSet()
        val activeBodyArmor = sheet.armors.withIndex().firstOrNull { (idx, a) ->
            idx in checkedArmors && a.category != "盾" && a.category != "その他" && a.name.isNotBlank()
        }?.value
        val activeShield = Sw25EquipRules.activeEquippedShield(sheet)
        val has2HWeaponEquipped = sheet.weapons.any {
            it.name.isNotBlank() &&
                it.name !in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES &&
                it.usage in Sw25EquipRules.HAND_2H_USAGES
        }
        val canUseShieldRole = !(gra > 0 && fig == 0 && fen == 0) &&
            !(bat > 0 && fig == 0 && fen == 0) &&
            !has2HWeaponEquipped &&
            (hasAnyWarrior || pri > 0 || totalMagicLv > 0)

        // 診断メモ構築
        if (countOwnedByName(sheet, "冒険者セット") == 0) {
            needsNotes.add("・基本装備〈冒険者セット〉が未所持です")
        }
        if (pri > 0 && countOwnedByName(sheet, "聖印", "浄化の聖印") == 0) {
            needsNotes.add("・プリースト技能の神聖魔法行使に〈聖印〉が必要です")
        }
        if (mag > 0 && countOwnedContaining(sheet, "マギスフィア") == 0) {
            needsNotes.add("・マギテック技能の魔動機術行使に〈マギスフィア〉が必要です")
        }
        if ((sor > 0 || con > 0 || wit > 0) &&
            countOwnedByName(sheet, "魔法の発動体", "メイジスタッフ", "マナスタッフ") == 0
        ) {
            needsNotes.add("・真語／操霊／深智魔法の行使に〈魔法の発動体〉または〈メイジスタッフ〉が必要です")
        }
        if (fai > 0 && countOwnedByName(sheet, "妖精使いの宝石", "妖精契約の宝石") == 0) {
            needsNotes.add("・フェアリーテイマーの妖精魔法行使に〈妖精使いの宝石〉が必要です")
        }
        if (alc > 0 && countOwnedByName(sheet, "アルケミーキット") == 0) {
            needsNotes.add("・アルケミストの賦術使用に〈アルケミーキット〉が必要です")
        }
        if (geo > 0 && countOwnedContaining(sheet, "ジオグラフ") == 0) {
            needsNotes.add("・ジオマンサーの相域展開に〈ジオグラフ〉が必要です")
        }
        if (war > 0 && !sheet.hasWarleaderEmblemEquippedOrOwned()) {
            needsNotes.add("・ウォーリーダーの鼓咆・陣率使用に〈軍師徽章〉が必要です")
        }
        if (bar > 0 && countOwnedContaining(sheet, "楽器") == 0 && countOwnedContaining(sheet, "フルート") == 0 &&
            sheet.weapons.none { Sw25EquipRules.isSpecialInstrumentWeapon(it.name, it.note) } &&
            sheet.armors.none { Sw25EquipRules.isSpecialInstrumentShield(it.name, it.note) }
        ) {
            needsNotes.add("・バードの呪歌演奏に〈楽器〉が必要です")
        }
        if (sco > 0 && countOwnedByName(sheet, "スカウト用ツール", "精密ツールセット") == 0) {
            needsNotes.add("・スカウト技巧判定のペナルティ(-4)回避に〈スカウト用ツール〉が必要です")
        }
        if (curBestW == null && hasAnyWarrior) {
            needsNotes.add("・メイン武器が未装備（素手）です")
        }
        if (activeBodyArmor == null) {
            needsNotes.add("・鎧が未装備です")
        }
        if (masteredWeaponAll.isNotEmpty()) {
            needsNotes.add("・習得済み武器習熟カテゴリ: ${masteredWeaponAll.joinToString("・")}")
        }
        if (masteredArmorAll.isNotEmpty()) {
            needsNotes.add("・習得済み防具習熟カテゴリ: ${masteredArmorAll.joinToString("・")}")
        }

        // 能力値ボーナス境界（あと+1 / +2で6の倍数に到達する能力値）
        val dexRem = 6 - (sheet.dex() % 6)
        val agiRem = 6 - (sheet.agi() % 6)
        val strRem = 6 - (sheet.str() % 6)
        val intRem = 6 - (sheet.intel() % 6)
        if (dexRem in 1..2 && (hasAnyWarrior || sco > 0 || ran > 0)) {
            needsNotes.add("・器用度 ${sheet.dex()}（あと+$dexRem で器用Bが +${sheet.dexB() + 1} に上昇！）")
        }
        if (agiRem in 1..2 && (fen > 0 || gra > 0 || bat > 0 || sco > 0)) {
            needsNotes.add("・敏捷度 ${sheet.agi()}（あと+$agiRem で敏捷Bが +${sheet.agiB() + 1} に上昇！）")
        }
        if (strRem in 1..2 && (fig > 0 || gra > 0 || bat > 0 || fen > 0)) {
            needsNotes.add("・筋力 ${sheet.str()}（あと+$strRem で筋力Bが +${sheet.strB() + 1}＆装備可能必筋が上昇！）")
        }
        if (intRem in 1..2 && (totalMagicLv > 0 || sag > 0 || alc > 0 || sco > 0)) {
            needsNotes.add("・知力 ${sheet.intel()}（あと+$intRem で知力Bが +${sheet.intB() + 1} に上昇！）")
        }

        val equippedBow = sheet.weapons.any { it.category == "ボウ" } || (sho > 0 && !isGunner && curBestW == null)
        val equippedCrossbow = sheet.weapons.any { it.category == "クロスボウ" }
        val equippedGun = sheet.weapons.any { it.category == "ガン" } || (isGunner && curBestW == null)

        val hasDualWield = Sw25EquipRules.hasAmbidexterity(sheet)
        val equipped1hCount = sheet.weapons.count {
            it.name.isNotBlank() && it.name != "パンチ" && it.usage in Sw25EquipRules.HAND_1H_USAGES
        }

        val openAccSlots = sheet.accessories.filter { it.name.isBlank() }.map { it.slot }.toSet()
        val totalHealingOwned = countOwnedByName(sheet, "救命草", "救難草", "ヒーリングポーション", "ヒーリングポーション+1", "トリートポーション")
        val totalMpHerbOwned = countOwnedByName(sheet, "魔香草", "魔海草", "魔香水")
        val totalMagicStoneOwned = countOwnedContaining(sheet, "魔晶石")

        val weaponsById = allWeapons.groupBy { it.id }
        val weaponsByName = allWeapons.groupBy { it.name }
        val armorsById = allArmors.associateBy { it.id }
        val armorsByName = allArmors.associateBy { it.name }
        val accById = allAccessories.associateBy { it.id }
        val accByName = allAccessories.associateBy { it.name }

        val candidates = mutableListOf<ItemRecommendation>()

        for (item in shelfItems) {
            val buyPrice = priceCalc(item)
            val affordable = buyPrice <= sheet.money
            // 所持金から極端にかけ離れた高額品はおすすめ対象外（買える品、または所持金の1.5倍＋300G以内の次期目標まで）
            val maxGoalBudget = maxOf((sheet.money * 3) / 2 + 300, 500)
            if (!affordable && buyPrice > maxGoalBudget) continue

            val ownedQty = sheet.ownedInventory
                .filter { it.itemId == item.id || (it.name == item.name && it.kind == item.kind) }
                .sumOf { it.quantity }

            var score = 0
            var bucket = NeedBucket.CONSUMABLE
            var badge = ""
            var reason = ""

            when (item.kind) {
                "weapon" -> {
                    val modes = weaponsById[item.id] ?: weaponsByName[item.name] ?: emptyList()
                    if (modes.isEmpty()) continue
                    val validModePairs = modes.mapNotNull { m ->
                        val ev = Sw25EquipRules.evaluateWeaponEligibility(sheet, m)
                        if (ev.canEquip) m to ev else null
                    }
                    if (validModePairs.isEmpty()) continue

                    val (bestMode, bestEv) = validModePairs.maxByOrNull { (m, ev) ->
                        weaponOffenseMetric(sheet, m, ev.recommendedSkillKey)
                    } ?: continue

                    // 二刀流の2本目ニーズでない限り、既に所持済みの武器は除外
                    val isSecondForDualWield = hasDualWield &&
                        equipped1hCount < 2 &&
                        ownedQty == 1 &&
                        bestMode.usage in Sw25EquipRules.HAND_1H_USAGES &&
                        (Sw25EquipRules.hasDualWieldUnmatched(sheet) || bestMode.reqStr <= 20)
                    if (ownedQty > 0 && !isSecondForDualWield) continue

                    // 純魔法使いには〈メイジスタッフ〉等の防護点・発動体杖のみ推薦
                    if (!hasAnyWarrior) {
                        if ((sor > 0 || con > 0 || wit > 0 || pri > 0 || fai > 0 || dru > 0) &&
                            (item.name == "メイジスタッフ" || item.name == "マナスタッフ" || item.name == "クォータースタッフ") &&
                            countOwnedByName(sheet, "メイジスタッフ", "マナスタッフ", "クォータースタッフ") == 0
                        ) {
                            score = 84
                            bucket = NeedBucket.WEAPON_UPGRADE
                            badge = "術師杖"
                            reason = "防護点+1＆魔法の発動体になる後衛術師の定番杖"
                        }
                    } else {
                        // キャラクターの主力技能に合致しているかチェック
                        val recSk = bestEv.recommendedSkillKey
                        val primarySkillLv = listOf("lvFig", "lvGra", "lvBat", "lvFen", "lvSho").maxOfOrNull { sheet.skillLevel(it) } ?: 0
                        if (sheet.skillLevel(recSk) < primarySkillLv && !(isGunner && bestMode.displayCategory == "ガン")) {
                            continue
                        }
                        if (isGunner && bestMode.displayCategory != "ガン") continue

                        val newMetric = weaponOffenseMetric(sheet, bestMode, recSk)
                        val skLabel = if (bestMode.displayCategory == "ガン") "マギテック+シューター"
                        else (CharacterSheet.SKILL_DEF_MAP[recSk]?.name ?: "主力技能")
                        val inMasteredCat = bestMode.displayCategory in masteredWeaponAll

                        if (isSecondForDualWield) {
                            score = 80
                            bucket = NeedBucket.WEAPON_UPGRADE
                            badge = "二刀流用"
                            reason = "《両手利き》二刀流のもう片手用（2本目・必筋${bestMode.reqStr}）"
                        } else if (curBestW == null) {
                            score = 88 + (newMetric * 0.35).toInt().coerceIn(0, 12) + (if (inMasteredCat) 6 else 0)
                            bucket = NeedBucket.WEAPON_UPGRADE
                            badge = if (inMasteredCat) "習熟一致" else "主力武器"
                            reason = "武器未装備：$skLabel で即装備可（威力k${bestMode.k}@${bestMode.c}）"
                        } else if (newMetric > curBestWScore + 0.8 || (inMasteredCat && curBestW.category !in masteredWeaponAll)) {
                            val diffK = bestMode.k - curBestW.k
                            val kNote = if (diffK > 0) "威力k${curBestW.k}→k${bestMode.k}" else "命中/C値優位"
                            val masteryPrefix = if (inMasteredCat) "《武器習熟/${bestMode.displayCategory}》対象・" else ""
                            score = 74 + ((newMetric - curBestWScore) * 1.4).toInt().coerceIn(1, 16) + (if (inMasteredCat) 6 else 0)
                            bucket = NeedBucket.WEAPON_UPGRADE
                            badge = if (inMasteredCat) "習熟強化" else "武器更新"
                            reason = "${masteryPrefix}現在の「${curBestW.name}」より高性能（$kNote）"
                        }
                    }
                }

                "armor" -> {
                    if (ownedQty > 0) continue
                    val ma = armorsById[item.id] ?: armorsByName[item.name] ?: continue
                    if (Sw25EquipRules.checkArmorEligibility(sheet, ma) != null) continue
                    val tmpEntry = ArmorEntry(name = ma.name, category = ma.displayCategory, reqStr = ma.reqStr, evaMod = ma.eva, defPoint = ma.def)
                    val magPen = Sw25EquipRules.calcArmorMagicPenaltyNote(sheet, listOf(tmpEntry))
                    // ナイトメア［異貌］以外の魔法使いに魔法行使ペナルティ鎧は推薦しない
                    if (magPen != null && !sheet.race.contains("ナイトメア")) continue
                    if (ma.name == "スーツアーマー") continue

                    val evasionFocused = fen > 0 || gra > 0 || bat > 0
                    val evaWeight = if (evasionFocused) 3.2 else 2.0
                    val effDef = when (ma.name) {
                        "マナコート" -> sheet.intB().coerceIn(0, 6)
                        "マナコートプラス" -> sheet.intB().coerceIn(0, 8)
                        else -> ma.def
                    }
                    val newScore = effDef * 2.4 + ma.eva * evaWeight
                    val curScore = if (activeBodyArmor == null) -10.0 else {
                        activeBodyArmor.defPoint * 2.4 + activeBodyArmor.evaMod * evaWeight
                    }
                    val inMastered = ma.displayCategory in masteredArmorAll

                    if (activeBodyArmor == null) {
                        score = 86 + (newScore * 0.5).toInt().coerceIn(0, 10) + (if (inMastered) 5 else 0)
                        bucket = NeedBucket.ARMOR_UPGRADE
                        badge = "初期防具"
                        reason = "鎧未装備：ペナルティなしで防護点+$effDef" + (if (ma.eva != 0) "（回避${if (ma.eva > 0) "+${ma.eva}" else "${ma.eva}"}）" else "")
                    } else if (newScore > curScore + 0.5) {
                        val defDiff = effDef - activeBodyArmor.defPoint
                        val evaDiff = ma.eva - activeBodyArmor.evaMod
                        val detail = buildList {
                            if (defDiff > 0) add("防護点+${defDiff}")
                            if (evaDiff > 0) add("回避+${evaDiff}")
                        }.joinToString("・").ifEmpty { "性能向上" }
                        val masteryNote = if (inMastered) "《防具習熟/${ma.displayCategory}》対象・" else ""
                        score = 73 + ((newScore - curScore) * 1.5).toInt().coerceIn(1, 15) + (if (inMastered) 5 else 0)
                        bucket = NeedBucket.ARMOR_UPGRADE
                        badge = if (inMastered) "習熟防具" else "鎧強化"
                        reason = "${masteryNote}「${activeBodyArmor.name}」から$detail"
                    }
                }

                "shield" -> {
                    if (ownedQty > 0 || !canUseShieldRole) continue
                    val ma = armorsById[item.id] ?: armorsByName[item.name] ?: continue
                    if (Sw25EquipRules.checkArmorEligibility(sheet, ma) != null) continue
                    val isSpecShield = Sw25EquipRules.isSpecialInstrumentShield(ma.name, ma.description)
                    val inMastered = "盾" in masteredArmorAll
                    val newScore = ma.def * 2.5 + ma.eva * 2.8 + (if (bar > 0 && isSpecShield) 6.0 else 0.0)
                    val curScore = if (activeShield == null) -5.0 else (activeShield.defPoint * 2.5 + activeShield.evaMod * 2.8)

                    if (activeShield == null) {
                        score = 81 + newScore.toInt().coerceIn(0, 10) + (if (inMastered) 5 else 0)
                        bucket = NeedBucket.ARMOR_UPGRADE
                        badge = "片手盾"
                        val statsTxt = buildList {
                            if (ma.def > 0) add("防護点+${ma.def}")
                            if (ma.eva > 0) add("回避+${ma.eva}")
                        }.joinToString("・").ifEmpty { "盾装備" }
                        reason = "片手が空いています：盾の追加で$statsTxt"
                    } else if (newScore > curScore + 0.5) {
                        score = 72 + ((newScore - curScore) * 1.5).toInt().coerceIn(1, 14) + (if (inMastered) 5 else 0)
                        bucket = NeedBucket.ARMOR_UPGRADE
                        badge = if (inMastered) "習熟盾" else "盾強化"
                        reason = "現在の盾「${activeShield.name}」より防御・回避性能が向上（防${ma.def}/回+${ma.eva}）"
                    }
                }

                "accessory" -> {
                    if (ownedQty > 0) continue
                    val ma = accById[item.id] ?: accByName[item.name] ?: continue
                    val fitsAnySlot = CharacterSheet.ACCESSORY_SLOTS.any { slot ->
                        Sw25EquipRules.checkAccessoryEligibility(sheet, ma, slot, -1, allowAnyInOther = false) == null
                    }
                    if (!fitsAnySlot) continue
                    val fitsOpenSlot = openAccSlots.any { slot ->
                        Sw25EquipRules.checkAccessoryEligibility(sheet, ma, slot, -1, allowAnyInOther = false) == null
                    }

                    when {
                        item.name == "巧みの指輪" && (hasAnyWarrior || sco > 0 || ran > 0) -> {
                            if (dexRem == 1) {
                                score = 87
                                bucket = NeedBucket.STAT_BREAKPOINT
                                badge = "器用B+1突破"
                                reason = "器用度${sheet.dex()}→+1で器用Bが+${sheet.dexB() + 1}に上昇（命中・技巧+1／緊急時+2破壊可）"
                            } else if (fitsOpenSlot && hasAnyWarrior) {
                                score = 69
                                bucket = NeedBucket.STAT_BREAKPOINT
                                badge = "命中保険"
                                reason = "器用度+1＆割れば器用+13（命中判定のファンブル外し・達成値底上げに定番）"
                            }
                        }
                        item.name == "宗匠の腕輪" && (hasAnyWarrior || sco > 0 || ran > 0) && dexRem in 1..2 -> {
                            score = 86
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "器用B+1突破"
                            reason = "器用度${sheet.dex()}→+2で器用Bが+${sheet.dexB() + 1}に常時上昇（命中・技巧+1）"
                        }
                        item.name == "俊足の指輪" && (fen > 0 || gra > 0 || bat > 0 || sco > 0) -> {
                            if (agiRem == 1) {
                                score = 86
                                bucket = NeedBucket.STAT_BREAKPOINT
                                badge = "敏捷B+1突破"
                                reason = "敏捷度${sheet.agi()}→+1で敏捷Bが+${sheet.agiB() + 1}に上昇（回避・先制・運動+1）"
                            } else if (fitsOpenSlot && sco > 0) {
                                score = 67
                                bucket = NeedBucket.STAT_BREAKPOINT
                                badge = "先制強化"
                                reason = "敏捷度+1＆割れば敏捷+13（先制判定の勝負所に有効）"
                            }
                        }
                        item.name == "疾風の腕輪" && (fen > 0 || gra > 0 || bat > 0 || sco > 0) && agiRem in 1..2 -> {
                            score = 85
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "敏捷B+1突破"
                            reason = "敏捷度${sheet.agi()}→+2で敏捷Bが+${sheet.agiB() + 1}に常時上昇（回避・先制+1）"
                        }
                        item.name == "剛力の指輪" && (fig > 0 || gra > 0 || bat > 0 || fen > 0) && strRem == 1 -> {
                            score = 86
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "筋力B+1突破"
                            reason = "筋力${sheet.str()}→+1で筋力Bが+${sheet.strB() + 1}に上昇（追加D+1＆装備可能必筋拡大）"
                        }
                        item.name == "怪力の腕輪" && (fig > 0 || gra > 0 || bat > 0 || fen > 0) && strRem in 1..2 -> {
                            score = 85
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "筋力B+1突破"
                            reason = "筋力${sheet.str()}→+2で筋力Bが+${sheet.strB() + 1}に常時上昇（追加D+1＆上位武具解禁）"
                        }
                        item.name == "知性の指輪" && (totalMagicLv > 0 || sag > 0 || alc > 0) -> {
                            if (intRem == 1) {
                                score = 87
                                bucket = NeedBucket.STAT_BREAKPOINT
                                badge = "知力B+1突破"
                                reason = "知力${sheet.intel()}→+1で知力Bが+${sheet.intB() + 1}に上昇（魔力・魔物知識+1）"
                            } else if (fitsOpenSlot && totalMagicLv > 0) {
                                score = 70
                                bucket = NeedBucket.STAT_BREAKPOINT
                                badge = "魔力保険"
                                reason = "知力+1＆割れば知力+13（魔法行使・抵抗突破の切り札）"
                            }
                        }
                        item.name == "叡智の腕輪" && (totalMagicLv > 0 || sag > 0 || alc > 0) && intRem in 1..2 -> {
                            score = 86
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "知力B+1突破"
                            reason = "知力${sheet.intel()}→+2で知力Bが+${sheet.intB() + 1}に常時上昇（魔力・魔物知識+1）"
                        }
                        (item.name == "とんがり帽子" || item.name == "叡智のとんがり帽子") && (sag > 0 || rid > 0) && "頭" in openAccSlots -> {
                            score = if (item.name == "叡智のとんがり帽子") 78 else 75
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "魔物知識"
                            reason = "頭枠が空いています：セージ／ライダーの魔物知識判定を常時強化"
                        }
                        item.name == "ブラックベルト" && (fig > 0 || gra > 0 || bat > 0 || fen > 0) && "腰" in openAccSlots -> {
                            score = 77
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "防護点+1"
                            reason = "腰枠が空いています：前衛の防護点を常時+1強化"
                        }
                        item.name == "レースアップコルセット" && bat >= 3 && "腰" in openAccSlots -> {
                            score = 80
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "舞闘防護+1"
                            reason = "バトルダンサーLv3以上条件達成：腰装備で防護点+1"
                        }
                        item.name == "ステイブルフィート" && gra > 0 && "足" in openAccSlots &&
                            sheet.weapons.any { Sw25EquipRules.isThrowWeapon(it.name, it.note) } -> {
                            score = 76
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "投げ命中+1"
                            reason = "グラップラーの〈投げ〉命中力判定+1（足枠空き）"
                        }
                        item.name == "アイソアーマスク" && (fig > 0 || gra > 0 || bat > 0) && "顔" in openAccSlots -> {
                            score = 74
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "防護点+1"
                            reason = "顔枠が空いています：防護点を常時+1強化"
                        }
                    }
                }

                "ammo" -> {
                    when {
                        item.name == "矢（12本）" && equippedBow && ownedQty < 2 -> {
                            score = if (ownedQty == 0) 94 else 72
                            bucket = NeedBucket.AMMO
                            badge = "矢補充"
                            reason = if (ownedQty == 0) "〈ボウ〉用の矢が未所持です（射撃に必須）" else "〈ボウ〉用の予備矢（現在1束のみ）"
                        }
                        item.name == "太矢（12本）" && equippedCrossbow && ownedQty < 2 -> {
                            score = if (ownedQty == 0) 94 else 72
                            bucket = NeedBucket.AMMO
                            badge = "太矢補充"
                            reason = if (ownedQty == 0) "〈クロスボウ〉用の太矢が未所持です（射撃に必須）" else "〈クロスボウ〉用の予備太矢"
                        }
                        item.name == "弾丸（12個）" && equippedGun && ownedQty < 2 -> {
                            score = if (ownedQty == 0) 95 else 74
                            bucket = NeedBucket.AMMO
                            badge = "弾丸補充"
                            reason = if (ownedQty == 0) "〈ガン〉用の弾丸が未所持です（射撃に必須）" else "〈ガン〉用の予備弾丸（装填用に推奨）"
                        }
                        item.name == "活性弾（12個）" && equippedGun && mag >= 2 && ownedQty == 0 -> {
                            score = 71
                            bucket = NeedBucket.AMMO
                            badge = "回復銃弾"
                            reason = "マギテック銃士が遠距離HP回復を行える特殊弾丸"
                        }
                    }
                }

                "skill_item" -> {
                    when {
                        item.name == "聖印" && pri > 0 && countOwnedByName(sheet, "聖印", "浄化の聖印") == 0 -> {
                            score = 98
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "神官必須"
                            reason = "プリーストLv$pri の神聖魔法行使に必須（未所持）"
                        }
                        item.name == "マギスフィア（小）" && mag > 0 && countOwnedContaining(sheet, "マギスフィア") == 0 -> {
                            score = 98
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "魔動機必須"
                            reason = "マギテックLv$mag の魔動機術行使に必須（未所持）"
                        }
                        item.name == "マギスフィア（中）" && mag >= 3 && countOwnedByName(sheet, "マギスフィア（中）", "マギスフィア（大）") == 0 -> {
                            score = 81
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "中位魔動機"
                            reason = "マギテック中位魔動機術の行使に必要な中型スフィア"
                        }
                        item.name == "魔法の発動体" && (sor > 0 || con > 0 || wit > 0) &&
                            countOwnedByName(sheet, "魔法の発動体", "メイジスタッフ", "マナスタッフ") == 0 -> {
                            score = 96
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "魔法必須"
                            reason = "真語・操霊・深智魔法の行使に必須の発動体（未所持）"
                        }
                        item.name == "妖精使いの宝石" && fai > 0 && countOwnedByName(sheet, "妖精使いの宝石", "妖精契約の宝石") == 0 -> {
                            score = 97
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "妖精必須"
                            reason = "フェアリーテイマーLv$fai の妖精魔法行使に必須（未所持）"
                        }
                        item.name == "宝石ケース" && fai > 0 && countOwnedByName(sheet, "宝石ケース") == 0 -> {
                            score = 78
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "妖精装備"
                            reason = "妖精使いの宝石を装飾品枠に安全収納できる専用ケース"
                        }
                        item.name == "初心のジオグラフ" && geo > 0 && countOwnedContaining(sheet, "ジオグラフ") == 0 -> {
                            score = 97
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "相域必須"
                            reason = "ジオマンサーLv$geo の相域展開に必須（命脈点上限 天2/地2/人2）"
                        }
                        item.name == "熟達のジオグラフ" && geo >= 5 && countOwnedByName(sheet, "熟達のジオグラフ", "太極のジオグラフ") == 0 -> {
                            score = 84
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "上位相域"
                            reason = "ジオマンサーLv5解禁！全エリア対象＆命脈点上限3/3/3に強化"
                        }
                        item.name == "軍師徽章" && war > 0 && !sheet.hasWarleaderEmblemEquippedOrOwned() -> {
                            score = 97
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "軍師必須"
                            reason = "ウォーリーダーLv$war の鼓咆・陣率使用に必須のバッジ"
                        }
                        item.name == "太極のジオグラフ" && geo >= 10 && countOwnedByName(sheet, "太極のジオグラフ") == 0 -> {
                            score = 92
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "最高位相域"
                            reason = "ジオマンサーLv10解禁！半径50m＆命脈点上限4/4/4の最上位ジオグラフ"
                        }
                        item.name.startsWith("瞬脈の念珠") && geo > 0 -> {
                            score = 76
                            bucket = NeedBucket.CONSUMABLE
                            badge = "即座に命脈+"
                            reason = "補助動作で砕いて即座に命脈点を得る天地使いの切り札（MA p.13）"
                        }
                        item.name == "相克の念珠" && geo > 0 -> {
                            score = 74
                            bucket = NeedBucket.CONSUMABLE
                            badge = "相域再抽選"
                            reason = "相域の無作為対象が不利だった際に1度だけ選び直せる念珠（MA p.13）"
                        }
                        item.name == "名声の軍師徽章" && war >= 3 && countOwnedByName(sheet, "名声の軍師徽章", "栄誉の軍師徽章") == 0 -> {
                            score = 81
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "別系統維持"
                            reason = "戦闘中1回、別系統の鼓咆へ切り替えても前Rと同ランクを維持可能（要50名誉）"
                        }
                        item.name == "栄誉の軍師徽章" && war >= 10 && countOwnedByName(sheet, "栄誉の軍師徽章") == 0 -> {
                            score = 88
                            bucket = NeedBucket.STAT_BREAKPOINT
                            badge = "5ランク陣気+2"
                            reason = "5ランク鼓咆が味方2体以上に適用中、戦闘中1回補助動作で陣気+2（要100名誉）"
                        }
                        item.name.startsWith("バード用ペット") && bar >= 3 && sheet.effectiveBardPets().size < com.example.sw25floating.character.BardPetRuleCatalog.maxPetSlots(bar) -> {
                            score = 80
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "呪歌継続＆減衰防"
                            reason = "バードLv$bar 対応呪歌を最大3分継続歌唱し、楽素の自然減少-1を防ぐ（MA p.160）"
                        }
                        item.name == "華美なる宝石飾り" && fai >= 3 && sheet.fairyContractPattern == "全系統" && countOwnedByName(sheet, "華美なる宝石飾り") == 0 -> {
                            score = 93
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "全6属性収納"
                            reason = "全6属性契約に必要な6個の〈妖精使いの宝石〉を1部位にまとめられる装飾品（MA p.127）"
                        }
                        item.name == "アルケミーキット" && alc > 0 && countOwnedByName(sheet, "アルケミーキット") == 0 -> {
                            score = 97
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "賦術必須"
                            reason = "アルケミストLv$alc の賦術使用に必須（未所持）"
                        }
                        item.name == "マテリアルカード（Bランク）" && alc > 0 && countOwnedContaining(sheet, "マテリアルカード") < 5 -> {
                            score = 85
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "賦術触媒"
                            reason = "アルケミストの賦術で毎回消費するBランクカード"
                        }
                        item.name == "マテリアルカード（Aランク）" && alc >= 3 && countOwnedByName(sheet, "マテリアルカード（Aランク）") < 3 -> {
                            score = 79
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "上位賦術"
                            reason = "アルケミストLv$alc のAランク賦術用カード"
                        }
                        item.name == "楽器" && bar > 0 && countOwnedContaining(sheet, "楽器") == 0 && countOwnedContaining(sheet, "フルート") == 0 -> {
                            score = 96
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "呪歌必須"
                            reason = "バードLv$bar の呪歌・終律の演奏に必須（未所持）"
                        }
                        item.name == "明音のフルート" && bar >= 2 && countOwnedByName(sheet, "明音のフルート") == 0 -> {
                            score = 82
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "演奏強化"
                            reason = "バードの呪歌演奏判定にボーナスを得る高品質楽器"
                        }
                        item.name == "スカウト用ツール" && sco > 0 && countOwnedByName(sheet, "スカウト用ツール", "精密ツールセット") == 0 -> {
                            score = 95
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "斥候必須"
                            reason = "スカウトLv$sco の解除・罠設置判定ペナルティ(-4)を回避（未所持）"
                        }
                        item.name == "えびら" && (equippedBow || equippedCrossbow) &&
                            (Sw25EquipRules.hasWeaponMasteryA(sheet, "ボウ") || Sw25EquipRules.hasWeaponMasteryA(sheet, "クロスボウ")) &&
                            countOwnedByName(sheet, "えびら") == 0 -> {
                            score = 83
                            bucket = NeedBucket.AMMO
                            badge = "習熟矢筒"
                            reason = "武器習熟A対応：矢・太矢を24本収納できる大容量えびら"
                        }
                        item.name == "矢筒" && (equippedBow || equippedCrossbow) &&
                            countOwnedByName(sheet, "矢筒", "えびら") == 0 -> {
                            score = 89
                            bucket = NeedBucket.AMMO
                            badge = "射撃収納"
                            reason = "装備中のボウ／クロスボウの矢弾収納に必須（未所持）"
                        }
                        item.name == "バレットポーチ" && equippedGun &&
                            Sw25EquipRules.hasWeaponMasteryA(sheet, "ガン") &&
                            countOwnedByName(sheet, "バレットポーチ") == 0 -> {
                            score = 84
                            bucket = NeedBucket.AMMO
                            badge = "習熟弾袋"
                            reason = "《武器習熟A/ガン》対応：弾丸24発を収納できる大容量ポーチ"
                        }
                        item.name == "ガンベルト" && equippedGun &&
                            countOwnedByName(sheet, "ガンベルト", "バレットスリンガー", "バレットポーチ") == 0 -> {
                            score = 90
                            bucket = NeedBucket.AMMO
                            badge = "銃弾収納"
                            reason = "〈ガン〉の弾丸携行・装填用の収納ベルト（未所持）"
                        }
                        item.name == "魔晶石（3点）" && (totalMagicLv > 0 || enh >= 2) && totalMagicStoneOwned == 0 -> {
                            score = 73
                            bucket = NeedBucket.CONSUMABLE
                            badge = "MP予備"
                            reason = "魔法行使・拡大や練技のMP温存に使える定番3点魔晶石"
                        }
                        item.name == "魔晶石（5点）" && totalMagicLv >= 3 && countOwnedByName(sheet, "魔晶石（5点）") == 0 -> {
                            score = 75
                            bucket = NeedBucket.CONSUMABLE
                            badge = "MP予備"
                            reason = "中位魔法・魔法拡大のMP消費を肩代わりできる5点魔晶石"
                        }
                        con >= 3 && item.subCategoryJa == "ゴーレム素材・強化品" && ownedQty == 0 -> {
                            val sizeWant = when { con >= 9 -> "（大）"; con >= 5 -> "（中）"; else -> "（小）" }
                            when {
                                item.name.contains("魔化された樫の枝（上級）") && con in 3..4 && !sheet.golemConfig.enabled -> {
                                    score = 90
                                    bucket = NeedBucket.ESSENTIAL_TOOL
                                    badge = "ゴーレム素材"
                                    reason = "コンジャラーLv$con：【クリエイト・ゴーレム】で強化枠2個のオークを作成できる基本素材"
                                }
                                item.name.contains("魔化された粘土（上級）") && con in 3..4 -> {
                                    score = 86
                                    bucket = NeedBucket.ESSENTIAL_TOOL
                                    badge = "ゴーレム素材"
                                    reason = "コンジャラーLv$con：高HP・高打撃のロームパペット(Lv3)を作成できる上級素材"
                                }
                                item.name.contains("魔化された石（上級）") && con in 5..8 -> {
                                    score = 91
                                    bucket = NeedBucket.ESSENTIAL_TOOL
                                    badge = "主力ゴーレム"
                                    reason = "コンジャラーLv$con：刃クリティカル無効のストーンサーバント(Lv5・強化3枠)用上級素材"
                                }
                                item.name == "黒曜石の盾$sizeWant" -> {
                                    score = 88
                                    bucket = NeedBucket.STAT_BREAKPOINT
                                    badge = "ゴーレム盾役化"
                                    reason = "使役ゴーレムに《かばう》を習得させ、術者や前衛を護らせる最優先強化アイテム"
                                }
                                item.name == "猫目石の鋲$sizeWant" || item.name == "琥珀の目$sizeWant" -> {
                                    score = 81
                                    bucket = NeedBucket.STAT_BREAKPOINT
                                    badge = "ゴーレム命中"
                                    reason = "使役ゴーレムの命中力判定を引き上げる再利用可能な強化アイテム"
                                }
                                item.name == "柘榴石の活力$sizeWant" -> {
                                    score = 80
                                    bucket = NeedBucket.STAT_BREAKPOINT
                                    badge = "ゴーレム耐久"
                                    reason = "使役ゴーレムの最大HPを底上げし壁役性能を高める強化アイテム"
                                }
                            }
                        }
                    }
                }

                "potion" -> {
                    when {
                        item.name == "救命草" && ((ran > 0 && ownedQty < 3) || totalHealingOwned == 0) -> {
                            score = if (totalHealingOwned == 0) 83 else 74
                            bucket = NeedBucket.CONSUMABLE
                            badge = if (ran > 0) "レンジャー薬草" else "HP回復草"
                            reason = if (ran > 0) {
                                "レンジャーLv$ran（回復量:k10+${ran + sheet.dexB()}）の主力HP回復草（所持:${ownedQty}）"
                            } else {
                                "回復アイテム未所持：戦闘後のHP回復用に常備推奨"
                            }
                        }
                        item.name == "魔香草" && ((ran > 0 && totalMpHerbOwned < 2) || (totalMagicLv > 0 && totalMpHerbOwned == 0)) -> {
                            score = if (ran > 0) 79 else 71
                            bucket = NeedBucket.CONSUMABLE
                            badge = "MP回復草"
                            reason = if (ran > 0) {
                                "レンジャーLv$ran（回復量:k0+${ran + sheet.dexB()}）で効率よくMP回復（所持:${ownedQty}）"
                            } else {
                                "魔法使いのMP枯渇対策に常備したいMP回復草"
                            }
                        }
                        item.name == "ヒーリングポーション" && totalHealingOwned == 0 && ran == 0 -> {
                            score = 73
                            bucket = NeedBucket.CONSUMABLE
                            badge = "緊急回復"
                            reason = "レンジャーなしでも戦闘中・戦闘後に安定して使えるHP回復薬"
                        }
                        item.name == "アウェイクポーション" && (pri > 0 || fig > 0 || sco > 0) && ownedQty == 0 && sheet.money >= 400 -> {
                            score = 64
                            bucket = NeedBucket.CONSUMABLE
                            badge = "気絶蘇生"
                            reason = "味方の気絶（HP0以下）を遠隔・即座に復帰させる保険ポーション"
                        }
                    }
                }

                "gear" -> {
                    when {
                        item.name == "冒険者セット" && ownedQty == 0 -> {
                            score = 99
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "冒険必需品"
                            reason = "背負い袋・水袋・毛布・たいまつ等が入った全冒険者の基本必需品（未所持）"
                        }
                        rid > 0 && !sheet.mountConfig.enabled && item.id == "mount_rent_mount_animal_horse" && rid in 1..3 -> {
                            score = 95
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "推奨騎獣"
                            reason = "ライダーLv$rid（騎獣未契約）：手頃な250Gで即戦力になる定番レンタル騎獣（ホース）"
                        }
                        rid > 0 && !sheet.mountConfig.enabled && item.id == "mount_rent_mount_magitech_magic_minibike" && rid in 1..2 -> {
                            score = 93
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "魔動騎獣"
                            reason = "ライダーLv$rid：自律行動（○騎乗者不要）も可能な200Gレンタル魔動ミニバイク"
                        }
                        rid >= 4 && item.id == "mount_rent_mount_animal_warhorse" && sheet.mountConfig.mountId != "mount_animal_warhorse" -> {
                            score = 92
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "上位騎獣"
                            reason = "ライダーLv$rid：高HP・高防護の前衛向け主力レンタル騎獣（ウォーホース）"
                        }
                        rid >= 4 && item.id == "mount_rent_mount_mythical_dragon_infant" && sheet.mountConfig.mountId != "mount_mythical_dragon_infant" -> {
                            score = 90
                            bucket = NeedBucket.ESSENTIAL_TOOL
                            badge = "飛行＆炎ブレス"
                            reason = "ライダーLv$rid：飛行能力と炎のブレス（特殊能力解放）を備える幻獣騎獣"
                        }
                        rid > 0 && sheet.mountConfig.enabled && sheet.mountConfig.armorItemName.isBlank() && item.name == "騎獣用の鎧（レザー）" && ownedQty == 0 -> {
                            score = 82
                            bucket = NeedBucket.ARMOR_UPGRADE
                            badge = "騎獣防護+2"
                            reason = "契約中の騎獣の防護点を+2点底上げする専用革鎧"
                        }
                    }
                }
            }

            if (score > 0) {
                val finalReason = if (affordable) reason else "【目標:あと${buyPrice - sheet.money}G】$reason"
                val finalScore = if (affordable) score + 30 else score
                candidates.add(
                    ItemRecommendation(
                        item = item,
                        buyPrice = buyPrice,
                        score = finalScore,
                        bucket = bucket,
                        badge = if (affordable) badge else "目標:$badge",
                        reason = finalReason,
                        affordable = affordable
                    )
                )
            }
        }

        // 買えるおすすめ品が1つ以上ある場合は「今すぐ買える品」に絞り、0件のときのみ次期目標品を最大3件提示
        val hasAffordableRecs = candidates.any { it.affordable }
        val pool = if (hasAffordableRecs) {
            candidates.filter { it.affordable }
        } else {
            candidates
        }

        val sortedCandidates = pool.sortedWith(
            Comparator<ItemRecommendation> { a, b ->
                val sc = b.score.compareTo(a.score)
                if (sc != 0) return@Comparator sc
                val pc = a.buyPrice.compareTo(b.buyPrice)
                if (pc != 0) return@Comparator pc
                Sw25EquipSort.compareNames(a.item.name, b.item.name)
            }
        )

        val bucketCounts = mutableMapOf<NeedBucket, Int>()
        val totalCap = if (isFilteredCategory) 4 else 8
        val selected = mutableListOf<ItemRecommendation>()

        for (rec in sortedCandidates) {
            if (selected.size >= totalCap) break
            val capForBucket = if (isFilteredCategory) rec.bucket.maxSlotsFiltered else rec.bucket.maxSlotsAll
            val used = bucketCounts[rec.bucket] ?: 0
            if (used < capForBucket) {
                selected.add(rec)
                bucketCounts[rec.bucket] = used + 1
            }
        }

        if (needsNotes.isEmpty()) {
            needsNotes.add("・必須ツールや初期装備は一通り揃っています（上位装備・消耗品の拡充を検討できます）")
        }

        return CharacterDiagnosis(
            roleHeadline = primaryRole,
            detectedNeeds = needsNotes,
            recommendations = selected
        )
    }
}
