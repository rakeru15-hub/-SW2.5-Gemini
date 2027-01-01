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
    const val CYK_CODY_FELLOW_ID = "cyk_fellow_cody"
    const val CYK_ROGER_FELLOW_ID = "cyk_fellow_roger"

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

    fun consumeItemIfPresent(context: Context, itemId: String, itemName: String, qty: Int = 1): Boolean {
        val party = loadActiveParty(context)
        if (countItem(party, itemId, itemName) < qty) return false
        return consumeItem(context, itemId, itemName, qty)
    }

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

    /**
     * 『星座の町サイレックオード』p.105 シナリオソース②『時告ぐる水晶と迷宮案内人』同行フェロー：コディ（リカント・男・16歳）
     */
    fun buildCyrekodeCodyFellow(): FellowProfile = FellowProfile(
        id = CYK_CODY_FELLOW_ID,
        name = "コディ",
        level = 2,
        race = "リカント",
        skillsSummary = "グラップラー2 / スカウト2（見習い迷宮案内人・報酬不要）",
        inParty = true,
        wantsReward = false,
        preferFrontline = true,
        bioNote = "カーリーヴェリ上層エンデリントの案内人ギルドに所属する16歳のリカント見習い案内人。〈カーリーヴェリクォーツ〉の色変化で時刻を読み、迷宮探索と前衛格闘でパーティを支える（公式シナリオソース p.105）。",
        rows = listOf(
            FellowActionRow(
                rollRange = "1〜2",
                assumedRoll = 7,
                options = listOf(
                    FellowActionOption(
                        title = "迷宮案内＆スカウト観察（達成値10）／援護牽制",
                        dialogue = "「クォーツの色が変わってきた！この先の通路、罠の匂いがするから気をつけて！」",
                        actionKind = "cover_ally",
                        achieveVal = 10,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "3〜4",
                assumedRoll = 8,
                options = listOf(
                    FellowActionOption(
                        title = "獣変貌の拳打で攻撃",
                        dialogue = "「案内人だって迷宮の魔物くらい叩きのめせるさ！」",
                        actionKind = "phys_melee",
                        achieveVal = 12,
                        k = 10,
                        crit = 10,
                        bonusVal = 5,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "5",
                assumedRoll = 9,
                options = listOf(
                    FellowActionOption(
                        title = "スカウト技巧判定（達成値11）／素早い連撃",
                        dialogue = "「鍵も仕掛けも任せてよ！隙ありっ！」",
                        actionKind = "phys_melee",
                        achieveVal = 13,
                        k = 10,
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
                        title = "渾身の飛び蹴り強襲",
                        dialogue = "「エンデリントの案内人の意地を見せてやるーっ！」",
                        actionKind = "phys_melee",
                        achieveVal = 14,
                        k = 15,
                        crit = 10,
                        bonusVal = 7,
                        costNote = "なし"
                    )
                )
            )
        )
    )

    /**
     * 『星座の町サイレックオード』p.107 シナリオソース④『白銀の来訪者』同行フェロー：ロジャー（人間・男・17歳）
     */
    fun buildCyrekodeRogerFellow(): FellowProfile = FellowProfile(
        id = CYK_ROGER_FELLOW_ID,
        name = "ロジャー",
        level = 3,
        race = "人間",
        skillsSummary = "ファイター3 / ライダー3 / レンジャー2（空遊ギルド構成員・報酬不要）",
        inParty = true,
        wantsReward = false,
        preferFrontline = true,
        bioNote = "トリネスの星屑「空遊ギルド」に所属する17歳の若き空遊人。飛行騎獣キャルモを自在に操り、高空の天候予測と空中機動戦でパーティを援護する（公式シナリオソース p.107）。",
        rows = listOf(
            FellowActionRow(
                rollRange = "1〜2",
                assumedRoll = 7,
                options = listOf(
                    FellowActionOption(
                        title = "気流読み＆騎乗護衛（達成値11）",
                        dialogue = "「向かい風が来るぞ、俺の翼の後ろに続け！」",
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
                        title = "騎乗スピア突撃（高所攻撃）",
                        dialogue = "「上空から一気に突き抜くぜ、いけっ相棒！」",
                        actionKind = "phys_melee",
                        achieveVal = 13,
                        k = 15,
                        crit = 10,
                        bonusVal = 7,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "5",
                assumedRoll = 9,
                options = listOf(
                    FellowActionOption(
                        title = "〈救命草〉による応急手当",
                        dialogue = "「空の上じゃ早めの手当が命綱だ、これを使え！」",
                        actionKind = "heal_hp",
                        achieveVal = 12,
                        k = 10,
                        crit = 13,
                        bonusVal = 4,
                        costNote = "救命草×1"
                    )
                )
            ),
            FellowActionRow(
                rollRange = "6",
                assumedRoll = 10,
                options = listOf(
                    FellowActionOption(
                        title = "人馬一体の急降下強撃",
                        dialogue = "「これが空遊ギルドの急降下突撃だァッ！」",
                        actionKind = "phys_melee",
                        achieveVal = 15,
                        k = 20,
                        crit = 10,
                        bonusVal = 8,
                        costNote = "なし"
                    )
                )
            )
        )
    )

    fun recruitCyrekodeCody(context: Context) {
        FellowRepository.upsert(context, buildCyrekodeCodyFellow())
    }

    fun dismissCyrekodeCody(context: Context) {
        FellowRepository.setPartyMembership(context, CYK_CODY_FELLOW_ID, false)
    }

    fun recruitCyrekodeRoger(context: Context) {
        FellowRepository.upsert(context, buildCyrekodeRogerFellow())
    }

    fun dismissCyrekodeRoger(context: Context) {
        FellowRepository.setPartyMembership(context, CYK_ROGER_FELLOW_ID, false)
    }
}
