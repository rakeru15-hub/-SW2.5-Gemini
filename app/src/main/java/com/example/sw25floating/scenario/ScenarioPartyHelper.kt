package com.example.sw25floating.scenario

import android.content.Context
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.FellowActionRow
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.character.SampleCharacterCatalog
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.world.RaxiaWorldRepository

/**
 * シナリオ進行とパーティの CharacterSheet（所持金・経験点・所持品・フェロー・資産ログ）を双方向同期するヘルパー
 */
object ScenarioPartyHelper {

    const val GEORGE_FELLOW_ID = "granzale_fellow_george_havoc"

    fun loadActiveParty(context: Context): List<CharacterSheet> {
        val all = CharacterRepository.loadAll(context)
        val inParty = all.filter { it.inParty }
        if (inParty.isNotEmpty()) return inParty
        if (all.isNotEmpty()) return all.take(4)
        // 未作成時は公式王道パーティ4名を自動編成してすぐ遊べるようにする
        SampleCharacterCatalog.RECOMMENDED_CORE_PARTY_IDS.forEach { sid ->
            SampleCharacterCatalog.ALL_SAMPLES.firstOrNull { it.sampleId == sid }?.let { tpl ->
                SampleCharacterCatalog.instantiateToParty(context, tpl)
            }
        }
        return CharacterRepository.loadPartyMembers(context)
    }

    fun totalPartyGold(party: List<CharacterSheet>): Int = party.sumOf { it.money }

    fun countItem(party: List<CharacterSheet>, itemId: String, itemName: String): Int =
        RaxiaWorldRepository.countPartyItem(party, itemId, itemName)

    fun consumeItem(context: Context, itemId: String, itemName: String, qty: Int = 1): Boolean =
        RaxiaWorldRepository.consumePartyItem(context, itemId, itemName, qty)

    fun grantItem(
        context: Context,
        itemId: String,
        itemName: String,
        kind: String = "gear",
        subCat: String = "冒険道具",
        unitPrice: Int = 0,
        qty: Int = 1,
        preferCharId: String = ""
    ): String {
        if (qty <= 0) return ""
        val party = loadActiveParty(context)
        if (party.isEmpty()) return ""
        val target = party.firstOrNull { it.id == preferCharId } ?: party.first()
        val updatedInv = RaxiaWorldRepository.addInventoryItem(
            target.ownedInventory.toMutableList(),
            itemId,
            itemName,
            kind,
            subCat,
            unitPrice,
            qty
        )
        CharacterRepository.upsert(context, target.copy(ownedInventory = updatedInv))
        return target.characterName
    }

    fun grantMageStaffWeapon(context: Context): String {
        val party = loadActiveParty(context)
        if (party.isEmpty()) return ""
        val target = party.maxByOrNull {
            maxOf(it.skillLevel("lvSor"), it.skillLevel("lvCon"), it.skillLevel("lvPri"), it.skillLevel("lvDru"))
        } ?: party.first()
        val updatedInv = RaxiaWorldRepository.addInventoryItem(
            target.ownedInventory.toMutableList(),
            "wpn_staff_mage_staff",
            "メイジスタッフ",
            "weapon",
            "スタッフ",
            110,
            1
        )
        val hasAlready = target.weapons.any { it.name == "メイジスタッフ" }
        val newWeapons = if (hasAlready) {
            target.weapons
        } else {
            target.weapons + WeaponEntry(
                name = "メイジスタッフ",
                usage = "2H",
                reqStr = 1,
                hitMod = 1,
                k = 11,
                critical = 12,
                category = "スタッフ",
                skillKey = if (target.skillLevel("lvFig") > 0) "lvFig" else "lvFen",
                note = "@防護+1 魔法の発動体"
            )
        }
        CharacterRepository.upsert(context, target.copy(ownedInventory = updatedInv, weapons = newWeapons))
        return target.characterName
    }

    /**
     * パーティ全体で費用を支払う（割り勘優先＋不足分は所持金の多いメンバーが立て替え、資産ログに自動記帳）
     */
    fun payPartyGold(context: Context, totalCost: Int, reason: String): Boolean {
        if (totalCost <= 0) return true
        val party = loadActiveParty(context)
        if (party.isEmpty() || totalPartyGold(party) < totalCost) return false

        val n = party.size
        val baseShare = totalCost / n
        val deductions = LinkedHashMap<String, Int>()
        var remaining = totalCost

        for (pc in party) {
            val pay = minOf(pc.money, baseShare)
            deductions[pc.id] = pay
            remaining -= pay
        }
        if (remaining > 0) {
            for (pc in party.sortedByDescending { it.money - (deductions[it.id] ?: 0) }) {
                if (remaining <= 0) break
                val avail = pc.money - (deductions[pc.id] ?: 0)
                if (avail > 0) {
                    val add = minOf(avail, remaining)
                    deductions[pc.id] = (deductions[pc.id] ?: 0) + add
                    remaining -= add
                }
            }
        }
        if (remaining > 0) return false

        val ts = CharacterRepository.nowTimestamp()
        for (pc in party) {
            val paid = deductions[pc.id] ?: 0
            if (paid > 0) {
                val updated = pc.withAppendedAssetLog(
                    timestamp = ts,
                    source = "自動/シナリオGM",
                    expDelta = 0,
                    moneyDelta = -paid,
                    reason = reason,
                    newMoney = pc.money - paid
                )
                CharacterRepository.upsert(context, updated)
                PresetRepository.onCharacterSaved(context, updated)
            }
        }
        return true
    }

    /**
     * シナリオ報酬G（個人配分またはパーティ総額分配）・経験点・名誉点を全パーティPCへ配布し、資産ログへ記帳
     */
    fun awardPartyGoldAndExp(
        context: Context,
        perPcGold: Int,
        perPcExp: Int,
        perPcHonor: Int = 0,
        reason: String
    ) {
        val party = loadActiveParty(context)
        if (party.isEmpty()) return
        val ts = CharacterRepository.nowTimestamp()
        for (pc in party) {
            val logged = if (perPcGold != 0 || perPcExp != 0) {
                pc.withAppendedAssetLog(
                    timestamp = ts,
                    source = "自動/シナリオGM",
                    expDelta = perPcExp,
                    moneyDelta = perPcGold,
                    reason = reason,
                    newEarnedExp = pc.earnedExp + perPcExp,
                    newMoney = (pc.money + perPcGold).coerceAtLeast(0)
                )
            } else {
                pc
            }
            val finalSheet = if (perPcHonor > 0) logged.copy(honor = logged.honor + perPcHonor) else logged
            CharacterRepository.upsert(context, finalSheet)
            PresetRepository.onCharacterSaved(context, finalSheet)
        }
    }

    fun applyDamageToPc(state: ScenarioRuntimeState, sheet: CharacterSheet, rawDamage: Int, isPhysical: Boolean = false): Int {
        val cur = state.pcStatuses[sheet.id] ?: PcScenarioStatus.fromSheet(sheet)
        val armorRed = if (isPhysical) {
            val combo = sheet.armorCombos.firstOrNull()
            val def = if (combo != null) sheet.calcArmorComboEvaAndDef(combo).second else 0
            def + sheet.raceDefBonus()
        } else 0
        val guideRed = if (cur.guideArmorBuff) 1 else 0
        val finalDmg = (rawDamage - armorRed - guideRed).coerceAtLeast(0)
        val nextHp = (cur.currentHp - finalDmg).coerceAtLeast(0)
        state.pcStatuses[sheet.id] = cur.copy(currentHp = nextHp)
        return finalDmg
    }

    fun applyMpLossToPc(state: ScenarioRuntimeState, sheet: CharacterSheet, mpLoss: Int): Int {
        val cur = state.pcStatuses[sheet.id] ?: PcScenarioStatus.fromSheet(sheet)
        val actual = minOf(cur.currentMp, mpLoss.coerceAtLeast(0))
        state.pcStatuses[sheet.id] = cur.copy(currentMp = cur.currentMp - actual)
        return actual
    }

    /**
     * 『冒険の国グランゼール』p.57 公式フェローデータ：ジョージ・ハボック（人間・男・27歳 / Lv.3 ファイター3・スカウト2）
     */
    fun buildGeorgeHavocFellow(): FellowProfile = FellowProfile(
        id = GEORGE_FELLOW_ID,
        name = "ジョージ・ハボック",
        level = 3,
        race = "人間",
        skillsSummary = "ファイター3 / スカウト2（報酬要求あり）",
        inParty = true,
        wantsReward = true,
        preferFrontline = true,
        bioNote = "『魔剣の迷宮〈欠片喰らい〉』茨の庭園の黄金像転移罠にかかって牢獄E1に閉じ込められていた27歳の人間戦士。救出して装備を返すと頼もしい前衛フェローとして同行する（公式データ p.57準拠）。",
        rows = listOf(
            FellowActionRow(
                rollRange = "1〜2",
                assumedRoll = 7,
                options = listOf(
                    FellowActionOption(
                        title = "スカウト運動判定（達成値11）／牽制防御",
                        dialogue = "「足場は任せろ、ここは慎重に行くぞ！」",
                        actionKind = "cover_ally",
                        achieveVal = 11,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "3〜4",
                assumedRoll = 8,
                options = listOf(
                    FellowActionOption(
                        title = "〈バスタードソード〉で攻撃",
                        dialogue = "「礼代わりに露払いは引き受けた！斬り込むぞ！」",
                        actionKind = "phys_melee",
                        achieveVal = 13,
                        k = 15,
                        crit = 10,
                        bonusVal = 6,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "5",
                assumedRoll = 9,
                options = listOf(
                    FellowActionOption(
                        title = "スカウト観察判定（達成値13）／急所狙い斬撃",
                        dialogue = "「見えた、そこの隙間が急所だ！」",
                        actionKind = "phys_melee",
                        achieveVal = 13,
                        k = 15,
                        crit = 10,
                        bonusVal = 6,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "6",
                assumedRoll = 10,
                options = listOf(
                    FellowActionOption(
                        title = "《全力攻撃Ⅰ》バスタードソード強撃",
                        dialogue = "「こいつで決めるぜ――全力の一太刀だァッ！」",
                        actionKind = "phys_melee",
                        achieveVal = 15,
                        k = 15,
                        crit = 10,
                        bonusVal = 10,
                        costNote = "次R回避-2"
                    )
                )
            )
        )
    )

    fun recruitGeorgeHavocToParty(context: Context) {
        FellowRepository.upsert(context, buildGeorgeHavocFellow())
    }

    fun dismissGeorgeHavocFromParty(context: Context) {
        FellowRepository.setPartyMembership(context, GEORGE_FELLOW_ID, false)
    }
}
