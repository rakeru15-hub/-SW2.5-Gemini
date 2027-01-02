package com.example.sw25floating.character

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.data.Sw25Database
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * 『ソード・ワールド2.5 サプリメント ブルライト博物誌』統合カタログ＆UIエンジン
 * - 第三部：ブルライトの衣装（全7種・選択ルール効果＆ダイケホーン防寒重装鎧加工）
 * - 第三部：ブルライト地方経験表（全11地域表＋派生6サブ表・サンドキア「空の体格」選択ルール対応）
 * - 第一部：希少特産品（戦利品納品＋費用による7種交換・加工）
 * - 第一部：【対奈落教会議・奈落反転神術】《封呪反転攻術》（基本神聖魔法Lv1〜5永久封印＆【ターンバック・グレイスⅠ〜Ⅴ】解禁）
 * - 第一部：〈奈落教のマント〉侵食段階（第1〜第5段階）＆〈紅血の契約石〉HP注入プール管理
 */
object BurlightCultureCatalog {

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    // =========================================================================
    // 1. 《封呪反転攻術》＆〈奈落教のマント〉＆〈紅血の契約石〉状態パーサー・ヘルパー
    // =========================================================================
    data class SealedDivineSpellSpec(
        val level: Int,
        val spellName: String,
        val baseMp: Int
    )

    private val SEAL_TAG_REGEX = Regex("""\[封呪Lv([1-5]):([^(\]]+)\(MP(\d+)\)\]""")
    private val MANTLE_STAGE_REGEX = Regex("""\[奈落教マント段階:([1-5])\]""")
    private val PACT_STONE_REGEX = Regex("""\[紅血契約石HP:(\d+)/(\d+)\]""")

    fun parseSealedDivineSpells(sheet: CharacterSheet): Map<Int, SealedDivineSpellSpec> {
        val combined = "${sheet.mysticArtsText}\n${sheet.statusEffectNote}"
        val out = LinkedHashMap<Int, SealedDivineSpellSpec>()
        for (m in SEAL_TAG_REGEX.findAll(combined)) {
            val lv = m.groupValues[1].toIntOrNull() ?: continue
            val name = m.groupValues[2].trim()
            val mp = m.groupValues[3].toIntOrNull() ?: continue
            out[lv] = SealedDivineSpellSpec(lv, name, mp)
        }
        return out
    }

    fun isBasicDivineSpellSealed(sheet: CharacterSheet, cleanSpellName: String): Boolean =
        parseSealedDivineSpells(sheet).values.any { it.spellName == cleanSpellName }

    fun sealedBaseMpForTurnbackLevel(sheet: CharacterSheet, level: Int): Int? =
        parseSealedDivineSpells(sheet)[level]?.baseMp

    fun isWearingAbyssChurchMantle(sheet: CharacterSheet): Boolean =
        sheet.accessories.any { it.name.contains("奈落教のマント") } ||
            sheet.ownedInventory.any { it.name.contains("奈落教のマント") && sheet.accessories.any { a -> a.name.contains("奈落教") } }

    fun getAbyssMantleStage(sheet: CharacterSheet): Int {
        val combined = "${sheet.statusEffectNote}\n${sheet.mysticArtsText}"
        return MANTLE_STAGE_REGEX.find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 5) ?: 1
    }

    fun withAbyssMantleStage(sheet: CharacterSheet, nextStage: Int): CharacterSheet {
        val st = nextStage.coerceIn(1, 5)
        val cleaned = sheet.statusEffectNote.replace(MANTLE_STAGE_REGEX, "").trim()
        val updatedNote = if (cleaned.isEmpty()) "[奈落教マント段階:$st]" else "$cleaned [奈落教マント段階:$st]"
        return sheet.copy(statusEffectNote = updatedNote)
    }

    /**
     * 〈奈落教のマント〉段階別に解禁される狂神ラーリス特殊神聖魔法名セット（BL p.38）
     */
    fun unlockedRhalisSpellsByMantle(sheet: CharacterSheet): Set<String> {
        if (!isWearingAbyssChurchMantle(sheet)) return emptySet()
        val stage = getAbyssMantleStage(sheet)
        if (stage >= 5) return emptySet()
        val out = LinkedHashSet<String>()
        if (stage >= 1) out.add("マナ・シンク")
        if (stage >= 2) out.add("デフネス")
        if (stage >= 3) out.add("サモン・アザービースト")
        if (stage >= 4) out.add("サモン・インセクト")
        return out
    }

    /**
     * 〈奈落教のマント〉段階別の6ゾロ自動成功変換対象2d出目上限（段階1:出目2 / 段階2:2..4 / 段階3:2..5 / 段階4:2..6）
     */
    fun abyssMantleAutoSixZoroMaxRoll(stage: Int): Int = when (stage) {
        1 -> 2
        2 -> 4
        3 -> 5
        4 -> 6
        else -> 0
    }

    fun getCrimsonPactStonePool(sheet: CharacterSheet): Pair<Int, Int> {
        val hasStone = sheet.ownedInventory.any { it.name.contains("紅血の契約石") } ||
            sheet.accessories.any { it.name.contains("紅血の契約石") } ||
            sheet.itemsText.contains("紅血の契約石")
        if (!hasStone) return 0 to 0
        val combined = "${sheet.statusEffectNote}\n${sheet.mysticArtsText}"
        val m = PACT_STONE_REGEX.find(combined)
        if (m != null) {
            val cur = m.groupValues[1].toIntOrNull() ?: 0
            val cap = (m.groupValues[2].toIntOrNull() ?: 5).coerceIn(1, 10)
            return cur.coerceIn(0, cap) to cap
        }
        return 5 to 5
    }

    fun withCrimsonPactStonePool(sheet: CharacterSheet, storedHp: Int, maxCap: Int = 5): CharacterSheet {
        val cap = maxCap.coerceIn(1, 10)
        val cur = storedHp.coerceIn(0, cap)
        val cleaned = sheet.statusEffectNote.replace(PACT_STONE_REGEX, "").trim()
        val tag = "[紅血契約石HP:$cur/$cap]"
        val updatedNote = if (cleaned.isEmpty()) tag else "$cleaned $tag"
        return sheet.copy(statusEffectNote = updatedNote)
    }

    /**
     * 《封呪反転攻術》儀式ダイアログ（基本神聖魔法Lv1〜5を各Lv1種封印し、【ターンバック・グレイスⅠ〜Ⅴ】を習得）
     */
    fun showSealCurseInversionDialog(
        ctx: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        if (!MartialSchoolCatalog.hasSecret(sheet, "封呪反転攻術")) {
            Toast.makeText(ctx, "先に【対奈落教会議・奈落反転神術】の秘伝《封呪反転攻術》を習得してください", Toast.LENGTH_LONG).show()
            return
        }
        val priLv = sheet.skillLevel("lvPri")
        if (priLv < 1) {
            Toast.makeText(ctx, "プリースト技能Lv1以上が必要です", Toast.LENGTH_SHORT).show()
            return
        }
        val sealedMap = parseSealedDivineSpells(sheet)
        val roman = listOf("Ⅰ", "Ⅱ", "Ⅲ", "Ⅳ", "Ⅴ")
        val allBasicDivine = db.searchMagics("")
            .filter {
                it.skillCategory == "基本神聖魔法" &&
                    it.level in 1..5 &&
                    !it.name.contains("ターンバック・グレイス") &&
                    !it.name.contains("トランスファー")
            }

        val items = (1..5).map { lv ->
            val cur = sealedMap[lv]
            when {
                cur != null -> "✅ Lv.$lv 封印済：【${cur.spellName}】(基本MP${cur.baseMp}) ⇒ 【ターンバック・グレイス${roman[lv - 1]}】(威力${lv * 5}/MP1+HP${cur.baseMp}) 使用可"
                priLv < lv -> "🔒 Lv.$lv 封印枠（要プリーストLv.$lv / 現在Lv.$priLv）"
                else -> "🕯 Lv.$lv 基本神聖魔法を1時間儀式で永久封印し【ターンバック・グレイス${roman[lv - 1]}】を解禁する"
            }
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🕯",
            title = "《封呪反転攻術》神聖魔法封印儀式（BL p.27）",
            subtitle = "各レベル（Lv1〜5）の基本神聖魔法を最大1つ永久封印すると、対応レベルの攻撃神術【ターンバック・グレイスⅠ〜Ⅴ】（純エネルギー＆呪い属性）を行使できます。",
            items = items
        ) { idx ->
            val lv = idx + 1
            val existing = sealedMap[lv]
            if (existing != null) {
                Toast.makeText(ctx, "Lv.$lv は既に【${existing.spellName}】を永久封印済みです（【ターンバック・グレイス${roman[lv - 1]}】が魔法タブと戦闘で使用可能）", Toast.LENGTH_LONG).show()
                return@show
            }
            if (priLv < lv) {
                Toast.makeText(ctx, "プリースト技能Lv.$lv 以上になると封印儀式を行えます", Toast.LENGTH_SHORT).show()
                return@show
            }
            val cands = allBasicDivine.filter { it.level == lv }
            if (cands.isEmpty()) return@show
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🕯",
                title = "Lv.$lv で永久封印する基本神聖魔法を選択",
                subtitle = "※一度封印した神聖魔法は二度と行使できなくなり、【ターンバック・グレイス${roman[lv - 1]}】のHP消費量は選んだ魔法の基本消費MPと同値になります。",
                items = cands.map { m ->
                    val clean = m.name.removePrefix("【").removeSuffix("】")
                    "【$clean】（基本消費MP:${m.mpCost ?: 1}）→ ターンバック・グレイス${roman[lv - 1]} 消費: MP1＋HP${m.mpCost ?: 1}"
                }.toTypedArray()
            ) { cIdx ->
                val picked = cands[cIdx]
                val clean = picked.name.removePrefix("【").removeSuffix("】").trim()
                val baseMp = (picked.mpCost ?: 1).coerceAtLeast(1)
                val tag = "[封呪Lv$lv:$clean(MP$baseMp)]"
                val nextMystic = listOf(sheet.mysticArtsText.trim(), tag).filter { it.isNotEmpty() }.joinToString(" ")
                val updated = sheet.copy(mysticArtsText = nextMystic)
                CharacterRepository.upsert(ctx, updated)
                RaxiaWorldRepository.advanceWorldHours(ctx, 1)
                onSheetUpdated(updated)
                Toast.makeText(
                    ctx,
                    "🕯 1時間の儀式で【$clean】を封印し、【ターンバック・グレイス${roman[lv - 1]}】（威力${lv * 5} / MP1+HP$baseMp）を習得しました！",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /**
     * 〈奈落教のマント〉侵食段階 ＆ 〈紅血の契約石〉HPチャージ管理ダイアログ
     */
    fun showAbyssMantleAndPactStoneDialog(
        ctx: Context,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val curStage = getAbyssMantleStage(sheet)
        val (curPactHp, maxPactCap) = getCrimsonPactStonePool(sheet)
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        actions.add("🩸 〈紅血の契約石〉容量＆HP注入管理（現在: ${curPactHp}/${maxPactCap}点 蓄積中 ｜ BL p.36）" to {
            val opts = listOf(
                "💧 HPを最大容量（${maxPactCap.coerceAtLeast(5)}点）まで満タン注入する",
                "💎 契約石の最大容量（1〜10点：1点200G相当）を変更する",
                "🔄 蓄積HPを 0点 にリセットする"
            ).toTypedArray()
            StyledChoiceDialog.show(ctx, "🩸", "〈紅血の契約石〉HP蓄積管理", "《ブラッド・デポジット》《ブラッド・インダクション》のHP確定ダメージを肩代わりします。", opts) { pick ->
                when (pick) {
                    0 -> {
                        val cap = maxPactCap.coerceAtLeast(5)
                        val updated = withCrimsonPactStonePool(sheet, cap, cap)
                        CharacterRepository.upsert(ctx, updated)
                        onSheetUpdated(updated)
                        Toast.makeText(ctx, "🩸 〈紅血の契約石〉にHPを $cap/$cap 点充填しました！", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        val capChoices = (1..10).map { pt -> "容量 ${pt}点（市場価格 ${fmtNum(pt * 200)}G）" }.toTypedArray()
                        StyledChoiceDialog.show(ctx, "💎", "契約石の容量を選択", "1〜10点まで設定できます。", capChoices) { ci ->
                            val newCap = ci + 1
                            val updated = withCrimsonPactStonePool(sheet, newCap, newCap)
                            CharacterRepository.upsert(ctx, updated)
                            onSheetUpdated(updated)
                            Toast.makeText(ctx, "💎 〈紅血の契約石〉を容量 ${newCap}点（充填 ${newCap}/${newCap}）に設定しました", Toast.LENGTH_SHORT).show()
                        }
                    }
                    2 -> {
                        val cap = maxPactCap.coerceAtLeast(5)
                        val updated = withCrimsonPactStonePool(sheet, 0, cap)
                        CharacterRepository.upsert(ctx, updated)
                        onSheetUpdated(updated)
                        Toast.makeText(ctx, "〈紅血の契約石〉の蓄積HPを0にしました", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })

        actions.add("🧥 〈奈落教のマント〉侵食段階を確認・調整（現在: 第${curStage}段階 ｜ BL p.38）" to {
            val stageLabels = arrayOf(
                "第1段階：【マナ・シンク】解禁 ／ 行使2d出目「2」が6ゾロ化→第2段階へ",
                "第2段階：＋【デフネス】解禁 ／ 行使2d出目「2〜4」が6ゾロ化→第3段階へ",
                "第3段階：＋【サモン・アザービースト】解禁 ／ 行使2d出目「2〜5」が6ゾロ化→第4段階へ",
                "第4段階：＋【サモン・インセクト】解禁 ／ 行使2d出目「2〜6」が6ゾロ化→第5段階へ",
                "第5段階（警告）：狂神ラーリスの狂信者化段階（マントの恩恵消失・NPC化警告）"
            )
            StyledChoiceDialog.show(
                ctx, "🧥", "〈奈落教のマント〉侵食段階（現在: 第${curStage}段階）",
                "神聖魔法行使時に該当出目が出ると自動で6ゾロに変換され段階が1つ進行します。",
                stageLabels
            ) { sIdx ->
                val updated = withAbyssMantleStage(sheet, sIdx + 1)
                CharacterRepository.upsert(ctx, updated)
                onSheetUpdated(updated)
                Toast.makeText(ctx, "〈奈落教のマント〉を第${sIdx + 1}段階に設定しました", Toast.LENGTH_SHORT).show()
            }
        })

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🩸",
            title = "ブルライト特殊流派装具（契約石・奈落教マント）",
            subtitle = "『ブルライト博物誌』p.26-29, 36, 38 のHP蓄積と侵食段階を管理します。",
            items = actions.map { it.first }.toTypedArray()
        ) { idx ->
            actions.getOrNull(idx)?.second?.invoke()
        }
    }

    // =========================================================================
    // 2. ブルライト希少特産品（戦利品納品＋費用）交換・加工ダイアログ（BL pp.37-38）
    // =========================================================================
    data class RareSpecialtyRecipe(
        val itemId: String,
        val itemName: String,
        val goldCost: Int,
        val requiredSpoilName: String,
        val requiredSpoilCount: Int,
        val allowedRegionIds: Set<String>,
        val effectSummary: String
    )

    val RARE_SPECIALTY_RECIPES: List<RareSpecialtyRecipe> = listOf(
        RareSpecialtyRecipe(
            "bl_itm_self_harm_circuit_1", "自傷命令回路Ⅰ", 200, "信号回路", 2,
            setOf("bullight_carcass", "bullight_yushiz", "bullight_harves"),
            "主動作・20m：Lv4以下の非騎乗魔動機1体に抵抗必中で自身の部位を近接自傷させる（消耗品）"
        ),
        RareSpecialtyRecipe(
            "bl_itm_self_harm_circuit_2", "自傷命令回路Ⅱ", 800, "中級信号回路", 2,
            setOf("bullight_carcass", "bullight_yushiz", "bullight_harves"),
            "主動作・20m：Lv7以下の非騎乗魔動機1体に抵抗必中で自身の部位を近接自傷させる（消耗品）"
        ),
        RareSpecialtyRecipe(
            "bl_itm_self_harm_circuit_3", "自傷命令回路Ⅲ", 1600, "上級信号回路", 2,
            setOf("bullight_carcass", "bullight_yushiz", "bullight_harves"),
            "主動作・20m：Lv10以下の非騎乗魔動機1体に抵抗必中で自身の部位を近接自傷させる（消耗品）"
        ),
        RareSpecialtyRecipe(
            "bl_itm_sand_armor_1", "サンドアーマーⅠ", 500, "再生核", 2,
            setOf("bullight_rajaha", "bullight_mirage"),
            "補助動作・1日1回18R：鎧非着用時（盾は可）に防護点+3の魔法砂装甲を展開"
        ),
        RareSpecialtyRecipe(
            "bl_itm_sand_armor_2", "サンドアーマーⅡ", 5000, "凝集した再生核", 2,
            setOf("bullight_rajaha", "bullight_mirage"),
            "補助動作・1日1回18R：鎧非着用時（盾は可）に防護点+5の上位魔法砂装甲を展開"
        ),
        RareSpecialtyRecipe(
            "bl_itm_thunder_feather", "サンダーフェザー", 400, "帯電の羽根", 2,
            setOf("bullight_sandkia", "bullight_dikehorn"),
            "補助動作（消耗品）：自身に雷確定6点を受け、18R自身の武器を雷魔法武器化＆物魔D+2"
        ),
        RareSpecialtyRecipe(
            "bl_itm_luring_magic_bait", "誘引の魔餌", 1800, "補水された魔骸", 2,
            setOf("bullight_rajaha", "bullight_kyupie_devilshare", "bullight_harves"),
            "主動作投擲（消耗品）：1Rの間、知能低い動物/植物/幻獣を精神抵抗(目標17)失敗で引き寄せ主動作奪取"
        )
    )

    private fun matchesSpoilItemName(ownedName: String, targetSpoil: String): Boolean {
        val clean = ownedName.substringBefore("（").substringBefore("(").trim()
        return clean == targetSpoil
    }

    fun countPartySpoil(party: List<CharacterSheet>, targetSpoil: String): Int =
        party.sumOf { pc ->
            pc.ownedInventory.filter { matchesSpoilItemName(it.name, targetSpoil) }.sumOf { it.quantity }
        }

    fun consumePartySpoil(ctx: Context, targetSpoil: String, needed: Int): Boolean {
        if (needed <= 0) return true
        val allChars = CharacterRepository.loadAll(ctx)
        val party = allChars.filter { it.inParty }.ifEmpty { allChars.take(1) }
        if (countPartySpoil(party, targetSpoil) < needed) return false

        var rem = needed
        for (pc in party) {
            if (rem <= 0) break
            var changed = false
            val nextInv = mutableListOf<OwnedItemEntry>()
            for (entry in pc.ownedInventory) {
                if (rem > 0 && matchesSpoilItemName(entry.name, targetSpoil)) {
                    val take = minOf(rem, entry.quantity)
                    rem -= take
                    changed = true
                    if (entry.quantity - take > 0) {
                        nextInv.add(entry.copy(quantity = entry.quantity - take))
                    }
                } else {
                    nextInv.add(entry)
                }
            }
            if (changed) {
                CharacterRepository.upsert(ctx, pc.copy(ownedInventory = nextInv))
            }
        }
        return rem == 0
    }

    fun showRareSpecialtyExchangeDialog(
        ctx: Context,
        db: Sw25Database,
        regionId: String,
        onStateChanged: () -> Unit
    ) {
        val cleanReg = db.resolveCanonicalRegionId(regionId)
        val party = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
        if (party.isEmpty()) return
        val regMap = db.loadWorldRegions().associateBy { it.id }

        val sorted = RARE_SPECIALTY_RECIPES.sortedByDescending { cleanReg in it.allowedRegionIds }
        val labels = sorted.map { rec ->
            val here = cleanReg in rec.allowedRegionIds
            val ownedSpoil = countPartySpoil(party, rec.requiredSpoilName)
            val areaNames = rec.allowedRegionIds.joinToString("・") { regMap[it]?.name?.substringBefore("（") ?: it }
            val statusIcon = when {
                !here -> "🔒[現地:$areaNames]"
                ownedSpoil >= rec.requiredSpoilCount -> "🏆[納品可!]"
                else -> "📦[素材不足]"
            }
            "$statusIcon 〈${rec.itemName}〉 — ${fmtNum(rec.goldCost)}G ＋〈${rec.requiredSpoilName}〉×${rec.requiredSpoilCount}（所持:${ownedSpoil}個）\n  ${rec.effectSummary}"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🏆",
            title = "ブルライト希少特産品・戦利品納品交換（BL pp.37-38）",
            subtitle = "特定の魔物戦利品をギルド・特産工房へ納品し、加工費を支払うことで入手できるブルライト地方の希少マジックアイテムです。",
            items = labels
        ) { idx ->
            val rec = sorted.getOrNull(idx) ?: return@show
            val areaNames = rec.allowedRegionIds.joinToString("・") { regMap[it]?.name?.substringBefore("（") ?: it }
            if (cleanReg !in rec.allowedRegionIds) {
                Toast.makeText(ctx, "〈${rec.itemName}〉の納品加工は『$areaNames』滞在時のみ受け付けています", Toast.LENGTH_LONG).show()
                return@show
            }
            val freshParty = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
            val ownedSpoil = countPartySpoil(freshParty, rec.requiredSpoilName)
            if (ownedSpoil < rec.requiredSpoilCount) {
                Toast.makeText(
                    ctx,
                    "納品素材〈${rec.requiredSpoilName}〉が不足しています（必要:${rec.requiredSpoilCount}個 / パーティ所持:${ownedSpoil}個）",
                    Toast.LENGTH_LONG
                ).show()
                return@show
            }
            val pcLabels = freshParty.map { "${it.characterName}（所持金: ${fmtNum(it.money)} G）" }.toTypedArray()
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🎒",
                title = "〈${rec.itemName}〉を受け取るPCを選択",
                subtitle = "費用 ${fmtNum(rec.goldCost)}G とパーティの〈${rec.requiredSpoilName}〉×${rec.requiredSpoilCount} を納品します。",
                items = pcLabels
            ) { pIdx ->
                val buyer = freshParty[pIdx]
                if (buyer.money < rec.goldCost) {
                    Toast.makeText(ctx, "${buyer.characterName} の所持金が不足しています（必要:${fmtNum(rec.goldCost)}G）", Toast.LENGTH_LONG).show()
                    return@show
                }
                if (!consumePartySpoil(ctx, rec.requiredSpoilName, rec.requiredSpoilCount)) {
                    Toast.makeText(ctx, "納品素材の消費に失敗しました", Toast.LENGTH_SHORT).show()
                    return@show
                }
                val reloadedBuyer = CharacterRepository.loadAll(ctx).first { it.id == buyer.id }
                val nextInv = RaxiaWorldRepository.addInventoryItem(
                    reloadedBuyer.ownedInventory.toMutableList(),
                    rec.itemId,
                    rec.itemName,
                    "gear",
                    "希少特産品",
                    rec.goldCost,
                    1
                )
                val saved = reloadedBuyer.withAppendedAssetLog(
                    timestamp = CharacterRepository.nowTimestamp(),
                    source = "自動/希少特産納品",
                    moneyDelta = -rec.goldCost,
                    reason = "希少特産品〈${rec.itemName}〉交換（〈${rec.requiredSpoilName}〉×${rec.requiredSpoilCount}納品）"
                ).copy(ownedInventory = nextInv)
                CharacterRepository.upsert(ctx, saved)
                RaxiaWorldRepository.appendTravelLog(ctx, "【希少特産】〈${rec.requiredSpoilName}〉×${rec.requiredSpoilCount}を納品し、〈${rec.itemName}〉を入手した！")
                onStateChanged()
                Toast.makeText(ctx, "🏆 希少特産品〈${rec.itemName}〉を入手しました！", Toast.LENGTH_LONG).show()
            }
        }
    }

    // =========================================================================
    // 3. 第三部：ブルライトの衣装 全7種（BL pp.92-98）
    // =========================================================================
    data class CostumeDef(
        val itemId: String,
        val name: String,
        val regionId: String,
        val regionLabel: String,
        val priceGold: Int,
        val isArmorItem: Boolean,
        val summary: String,
        val portraitSpriteId: String
    )

    val BURLIGHT_COSTUMES: List<CostumeDef> = listOf(
        CostumeDef("bl_costume_gondoliere_garb", "ゴンドリエーレ・ガーブ", "bullight_harves", "ハーヴェス王国", 120, false, "水路の渡し屋衣装。選択ルール：操船・水路移動判定+1、港湾・運河での聞き込み有利（p.93）", "attire_bl_gondoliere"),
        CostumeDef("bl_arm_daikehorn_heavy_mail", "ダイケホーン重装鎧（防寒スプリント）", "bullight_dikehorn", "ダイケホーン", 720, true, "防寒毛皮裏地を縫い込んだ金属鎧（必筋15/回避-1/防護5）。極寒ペナルティ無効＆水・氷属性被ダメージ-2（p.94）", "attire_bl_dykehorn_armor"),
        CostumeDef("bl_costume_makajahat_motley", "マカジャハット・モトリー", "bullight_makajahat", "マカジャハット王国", 180, false, "鮮烈な左右非対称の芸術衣装。選択ルール：芸能判定および芸術家・マカジャハット住民との交渉+1（p.95）", "attire_bl_makajahat_motley"),
        CostumeDef("bl_costume_skyweave", "スカイウィーヴ", "bullight_sandkia", "サンドキア", 350, false, "滑空翼布を備えた天空衣装（非金属鎧時のみ有効）。高所から1分間滑空可能＆落下ダメージ-10（p.96）", "attire_bl_skyweave"),
        CostumeDef("bl_costume_dakahm_weave", "ダカーム織の民族衣", "bullight_rajaha", "ラージャハ帝国", 150, false, "カスロット砂漠の遮熱民族衣。砂漠の猛暑消耗を軽減し、砂漠の民・名誉人族との交流+1（p.97）", "attire_bl_dakahm_weave"),
        CostumeDef("bl_costume_pamana_dyed", "パマナ染めの礼装衣", "bullight_farbelt_funbari", "ファーベルト平原／ハーヴェス／グランゼール", 280, false, "黄金色のパマナ花染め衣装。貴族・大商人との社交および平原遊牧民との交渉+1（p.98）", "attire_bl_pamana_dyed"),
        CostumeDef("bl_costume_gladiator_battledress", "グラディエーターズ・バトルドレス", "bullight_jiniasta", "ジニアスタ闘技場", 300, false, "決闘士の戦装束。選択ルール：「精神効果（弱）」に対する精神抵抗+1＆決闘士との交渉有利（p.99）", "attire_bl_gladiator_dress")
    )

    private fun dpCostume(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpFCostume(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun showBurlightCostumesDialog(
        ctx: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val curReg = db.resolveCanonicalRegionId(RaxiaWorldRepository.getCurrentPartyRegionId(ctx))
        val dialog = BottomSheetDialog(ctx)

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#111C33"), Color.parseColor("#090F1D"))
            ).apply {
                val r = dpFCostume(ctx, 20f)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(dpCostume(ctx, 16), dpCostume(ctx, 14), dpCostume(ctx, 16), dpCostume(ctx, 16))
        }

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = "👗 ブルライトの伝統衣装 全7種"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "✕ 閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dpCostume(ctx, 10), dpCostume(ctx, 5), dpCostume(ctx, 10), dpCostume(ctx, 5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        root.addView(TextView(ctx).apply {
            text = "各地域の風土と文化を象徴する衣装と選択ルール効果です（アイコンタップでイラスト拡大・産地滞在時はその場で仕立て購入可）。"
            textSize = 11.0f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dpCostume(ctx, 4), 0, dpCostume(ctx, 10))
        })

        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        for (c in BURLIGHT_COSTUMES) {
            val canBuyHere = curReg == c.regionId ||
                (c.itemId == "bl_costume_pamana_dyed" && curReg in setOf("bullight_farbelt_funbari", "bullight_harves", "bullight_granzale"))
            val owned = sheet.ownedInventory.any { it.itemId == c.itemId || it.name == c.name } ||
                sheet.accessories.any { it.name == c.name } ||
                sheet.armors.any { it.name == c.name }

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                background = StyledChoiceDialog.buildSelectableCardDrawable(
                    ctx,
                    normalBgHex = if (owned) "#162A45" else if (canBuyHere) "#15233B" else "#101829",
                    pressedBgHex = "#22395E",
                    strokeHex = if (owned) "#38BDF8" else if (canBuyHere) "#F59E0B" else "#26354F",
                    cornerDp = 13
                )
                setPadding(dpCostume(ctx, 10), dpCostume(ctx, 9), dpCostume(ctx, 10), dpCostume(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dpCostume(ctx, 8) }
                setOnClickListener {
                    if (!canBuyHere) {
                        Toast.makeText(ctx, "〈${c.name}〉は産地『${c.regionLabel}』のショップまたは現地滞在中に仕立て購入できます", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (sheet.money < c.priceGold) {
                        Toast.makeText(ctx, "所持金が不足しています（必要:${fmtNum(c.priceGold)}G / 所持:${fmtNum(sheet.money)}G）", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val nextInv = RaxiaWorldRepository.addInventoryItem(
                        sheet.ownedInventory.toMutableList(),
                        c.itemId,
                        c.name,
                        if (c.isArmorItem) "armor" else "accessory",
                        "ブルライト伝統衣装",
                        c.priceGold,
                        1
                    )
                    var updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/衣装仕立て",
                        moneyDelta = -c.priceGold,
                        reason = "ブルライト伝統衣装〈${c.name}〉購入"
                    ).copy(ownedInventory = nextInv)

                    if (c.isArmorItem && updated.armors.none { it.name == c.name }) {
                        val nextArmors = updated.armors.toMutableList()
                        val emptyArmorIdx = nextArmors.indexOfFirst { it.name.isBlank() && it.category != "盾" }
                        val entry = ArmorEntry(c.name, "金属鎧", 15, -1, 5, "[防寒・水氷被D-2]", equipped = emptyArmorIdx >= 0)
                        if (emptyArmorIdx >= 0) nextArmors[emptyArmorIdx] = entry else nextArmors.add(entry)
                        updated = updated.copy(armors = nextArmors)
                    }
                    CharacterRepository.upsert(ctx, updated)
                    dialog.dismiss()
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "👗 伝統衣装〈${c.name}〉を仕立てて入手しました！", Toast.LENGTH_LONG).show()
                }
            }

            card.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = ctx,
                    spriteId = c.portraitSpriteId,
                    sizeDp = 58,
                    bgHex = "#0B1120",
                    borderHex = if (owned) "#38BDF8" else if (canBuyHere) "#FBBF24" else "#475569"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dpCostume(ctx, 11)
                    setOnClickListener {
                        PixelArtIconRenderer.showPortraitPreviewDialog(
                            ctx,
                            c.portraitSpriteId,
                            c.name,
                            "産地: ${c.regionLabel} ｜ ${fmtNum(c.priceGold)} G"
                        )
                    }
                }
            )

            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tagText = when {
                owned -> "✅ 所持済"
                canBuyHere -> "👗 現地仕立て可"
                else -> "🔒 産地:${c.regionLabel}"
            }
            val tagColor = when {
                owned -> "#7DD3FC"
                canBuyHere -> "#FDE68A"
                else -> "#94A3B8"
            }
            col.addView(TextView(ctx).apply {
                text = "$tagText ｜ ${fmtNum(c.priceGold)} G"
                textSize = 10.4f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(tagColor))
            })
            col.addView(TextView(ctx).apply {
                text = c.name
                textSize = 13.6f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dpCostume(ctx, 1), 0, dpCostume(ctx, 2))
            })
            col.addView(TextView(ctx).apply {
                text = c.summary
                textSize = 10.6f
                setTextColor(Color.parseColor("#CBD5E1"))
            })
            card.addView(col)
            listCol.addView(card)
        }

        val screenH = ctx.resources.displayMetrics.heightPixels.coerceAtLeast(dpCostume(ctx, 520))
        root.addView(ScrollView(ctx).apply {
            addView(listCol)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * 0.66f).toInt()
            )
        })

        dialog.setContentView(root)
        dialog.setOnShowListener {
            val bs = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bs?.setBackgroundColor(Color.TRANSPARENT)
            if (bs != null) BottomSheetBehavior.from(bs).state = BottomSheetBehavior.STATE_EXPANDED
        }
        dialog.show()
    }

    // =========================================================================
    // 4. 第三部：ブルライト地方経験表 全11表＋サブ表6表（BL pp.100-105）
    // =========================================================================
    private fun defaultExpTableForRegion(regionId: String): String = when (regionId) {
        "bullight_harves" -> "①ハーヴェス周辺"
        "bullight_rajaha" -> "③ラージャハ周辺"
        "bullight_makajahat", "bullight_jiniasta" -> "④マカジャハット周辺"
        "bullight_carcass" -> "⑤魔動死骸区周辺"
        "bullight_sandkia" -> "⑥サンドキア周辺"
        "bullight_dikehorn" -> "⑦ダイケホーン周辺"
        "bullight_mirage" -> "⑧ミラージ周辺"
        "bullight_yushiz", "bullight_kororopokka" -> "⑨ユーシズ周辺"
        "bullight_abyss_church" -> "⑩奈落教大教会関連"
        else -> "⑪その他（D66広域表）"
    }

    private fun linkedSubTableFor(tableName: String, entryTitle: String): String? = when {
        tableName.startsWith("③") && (entryTitle.contains("死者") || entryTitle.contains("友")) -> "特徴的なルーツ表（1d6）"
        tableName.startsWith("④") && (entryTitle.contains("踊") || entryTitle.contains("画") || entryTitle.contains("俳優") || entryTitle.contains("歌")) -> "好きな芸術表（1d6）"
        tableName.startsWith("⑤") && (entryTitle.contains("墓") || entryTitle.contains("窃盗") || entryTitle.contains("賭博")) -> "追っている者表（D66）"
        tableName.startsWith("⑦") && (entryTitle.contains("戦闘民族") || entryTitle.contains("友") || entryTitle.contains("教訓")) -> "ダイケホーンの教訓表（1d6）"
        tableName.startsWith("⑧") && (entryTitle.contains("オーロラ") || entryTitle.contains("友") || entryTitle.contains("仮想")) -> "虹の性格占い表（D66）"
        tableName.startsWith("⑨") && (entryTitle.contains("学園") || entryTitle.contains("難解") || entryTitle.contains("脳")) -> "好きな本表（D66）"
        else -> null
    }

    fun showBurlightExperienceDialog(
        ctx: Context,
        db: Sw25Database,
        sheet: CharacterSheet?,
        onSheetUpdated: ((CharacterSheet) -> Unit)? = null
    ) {
        val rows = db.loadCreationRows("burlight_experience")
        val subRows = db.loadCreationRows("burlight_experience_sub")
        if (rows.isEmpty()) {
            Toast.makeText(ctx, "ブルライト地方経験表データが見つかりません", Toast.LENGTH_SHORT).show()
            return
        }
        val curReg = db.resolveCanonicalRegionId(RaxiaWorldRepository.getCurrentPartyRegionId(ctx))
        val recTable = defaultExpTableForRegion(curReg)
        val tableNames = rows.map { it.tableName }.distinct()

        val menuItems = mutableListOf<String>()
        menuItems.add("🎲 現在地おすすめ『$recTable』を今すぐ振る！")
        menuItems.add("🌊 『②海全般』と地域表を合わせた3回一括ロール（キャラクター背景生成）")
        tableNames.forEach { tn ->
            val mark = if (tn == recTable) "★" else "📜"
            menuItems.add("$mark $tn から振る／一覧を見る")
        }
        val subTableNames = subRows.map { it.tableName }.distinct()
        subTableNames.forEach { stn ->
            menuItems.add("✨ サブ表：$stn を振る")
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "📜",
            title = "ブルライト地方経験表（BL pp.100-105）",
            subtitle = if (sheet != null) {
                "対象PC: ${sheet.characterName} ｜ 出目の経歴をメモ・プロフィールへ追記できます（⑥サンドキア『空の体格』能力値調整にも対応）。"
            } else {
                "全11地域表＋6サブ表をダイスロール・閲覧できます。"
            },
            items = menuItems.toTypedArray()
        ) { pick ->
            when {
                pick == 0 -> rollSingleExperienceTable(ctx, db, recTable, rows, subRows, sheet, onSheetUpdated)
                pick == 1 -> rollThreeBurlightExperiences(ctx, recTable, rows, subRows, sheet, onSheetUpdated)
                pick - 2 < tableNames.size -> {
                    val tn = tableNames[pick - 2]
                    rollSingleExperienceTable(ctx, db, tn, rows, subRows, sheet, onSheetUpdated)
                }
                else -> {
                    val stn = subTableNames.getOrNull(pick - 2 - tableNames.size) ?: return@show
                    rollSubTableOnly(ctx, stn, subRows, sheet, onSheetUpdated)
                }
            }
        }
    }

    private fun rollFromRows(tableRows: List<com.example.sw25floating.data.MasterCreationRow>): Triple<String, String, String> {
        val isD66 = tableRows.any { it.rollKey.contains("-") && it.rollKey.first().digitToIntOrNull() in 1..6 && it.rollKey.length >= 5 }
        return if (isD66) {
            val tens = Random.nextInt(1, 7)
            val ones = Random.nextInt(1, 7)
            val code = tens * 10 + ones
            val matched = tableRows.firstOrNull { r ->
                val parts = r.rollKey.split("-")
                val lo = parts.getOrNull(0)?.toIntOrNull() ?: 0
                val hi = parts.getOrNull(1)?.toIntOrNull() ?: lo
                code in lo..hi
            } ?: tableRows.random()
            val o = JSONObject(matched.entryJson)
            Triple("D66=$code", o.optString("title"), o.optString("description"))
        } else if (tableRows.size <= 6) {
            val d = Random.nextInt(1, tableRows.size + 1)
            val matched = tableRows.firstOrNull { it.rollKey == d.toString() } ?: tableRows[d - 1]
            val o = JSONObject(matched.entryJson)
            Triple("1d=$d", o.optString("title"), o.optString("description"))
        } else {
            val d1 = Random.nextInt(1, 7)
            val d2 = Random.nextInt(1, 7)
            val sum = d1 + d2
            val matched = tableRows.firstOrNull { it.rollKey == sum.toString() } ?: tableRows.random()
            val o = JSONObject(matched.entryJson)
            Triple("2d=[$d1,$d2]=$sum", o.optString("title"), o.optString("description"))
        }
    }

    private fun rollSingleExperienceTable(
        ctx: Context,
        db: Sw25Database,
        tableName: String,
        allRows: List<com.example.sw25floating.data.MasterCreationRow>,
        allSubRows: List<com.example.sw25floating.data.MasterCreationRow>,
        sheet: CharacterSheet?,
        onSheetUpdated: ((CharacterSheet) -> Unit)?
    ) {
        val tRows = allRows.filter { it.tableName == tableName }
        if (tRows.isEmpty()) return
        val (diceStr, title, desc) = rollFromRows(tRows)
        val subName = linkedSubTableFor(tableName, title)
        var subResultLine = ""
        if (subName != null) {
            val sRows = allSubRows.filter { it.tableName == subName }
            if (sRows.isNotEmpty()) {
                val (sd, st, sdesc) = rollFromRows(sRows)
                subResultLine = "\n\n✨ 連動サブ表『$subName』($sd)：\n【$st】$sdesc"
            }
        }
        val isSkyPhysique = tableName.startsWith("⑥") && title.contains("空の体格")
        val msg = "📜 $tableName（$diceStr）\n\n【$title】\n$desc$subResultLine"

        val b = AlertDialog.Builder(ctx)
            .setTitle("🎲 ブルライト地方経験ロール結果")
            .setMessage(msg)
            .setNegativeButton("閉じる", null)
            .setNeutralButton("もう一度振る") { _, _ ->
                rollSingleExperienceTable(ctx, db, tableName, allRows, allSubRows, sheet, onSheetUpdated)
            }

        if (sheet != null && onSheetUpdated != null) {
            b.setPositiveButton("📝 ${sheet.characterName} の経歴に記録") { _, _ ->
                val line = "【ブルライト経歴/$tableName($diceStr)】$title：$desc" +
                    if (subResultLine.isNotEmpty()) " " + subResultLine.replace("\n", " ").trim() else ""
                val nextMemo = listOf(sheet.appearanceMemo.trim(), line).filter { it.isNotEmpty() }.joinToString("\n")
                var updated = sheet.copy(appearanceMemo = nextMemo)
                CharacterRepository.upsert(ctx, updated)
                onSheetUpdated(updated)
                if (isSkyPhysique && !updated.appearanceMemo.contains("[空の体格適用済]")) {
                    promptSkyPhysiqueOptionalRule(ctx, updated, onSheetUpdated)
                } else {
                    Toast.makeText(ctx, "経歴メモに『$title』を記録しました！", Toast.LENGTH_SHORT).show()
                }
            }
        }
        b.show()
    }

    private fun promptSkyPhysiqueOptionalRule(
        ctx: Context,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🪽",
            title = "サンドキア選択ルール『空の体格』（BL p.102）",
            subtitle = "高空適応の軽やかな体格により、任意で「生命力-1」する代わりに「筋力+1」または「器用度+1」を選択できます。",
            items = arrayOf(
                "💪 生命力-1 ／ 筋力+1 を適用する",
                "🎯 生命力-1 ／ 器用度+1 を適用する",
                "そのまま（能力値は変更しない）"
            )
        ) { pick ->
            when (pick) {
                0 -> {
                    val up = sheet.copy(
                        sttAddD = sheet.sttAddD - 1,
                        sttAddC = sheet.sttAddC + 1,
                        appearanceMemo = "${sheet.appearanceMemo}\n[空の体格適用済:生命-1/筋力+1]".trim()
                    )
                    CharacterRepository.upsert(ctx, up)
                    onSheetUpdated(up)
                    Toast.makeText(ctx, "🪽 『空の体格』（生命力-1／筋力+1）を適用しました！", Toast.LENGTH_LONG).show()
                }
                1 -> {
                    val up = sheet.copy(
                        sttAddD = sheet.sttAddD - 1,
                        sttAddA = sheet.sttAddA + 1,
                        appearanceMemo = "${sheet.appearanceMemo}\n[空の体格適用済:生命-1/器用+1]".trim()
                    )
                    CharacterRepository.upsert(ctx, up)
                    onSheetUpdated(up)
                    Toast.makeText(ctx, "🪽 『空の体格』（生命力-1／器用度+1）を適用しました！", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun rollThreeBurlightExperiences(
        ctx: Context,
        primaryTable: String,
        allRows: List<com.example.sw25floating.data.MasterCreationRow>,
        allSubRows: List<com.example.sw25floating.data.MasterCreationRow>,
        sheet: CharacterSheet?,
        onSheetUpdated: ((CharacterSheet) -> Unit)?
    ) {
        val tablesToRoll = listOf(primaryTable, primaryTable, "⑪その他（D66広域表）")
        val lines = mutableListOf<String>()
        for ((i, tn) in tablesToRoll.withIndex()) {
            val tRows = allRows.filter { it.tableName == tn }.ifEmpty { allRows }
            val (dStr, title, desc) = rollFromRows(tRows)
            var entry = "${i + 1}. [$tn / $dStr] 【$title】$desc"
            linkedSubTableFor(tn, title)?.let { stName ->
                val sRows = allSubRows.filter { it.tableName == stName }
                if (sRows.isNotEmpty()) {
                    val (sd, st, sdesc) = rollFromRows(sRows)
                    entry += "\n   └ ✨$stName($sd): 【$st】$sdesc"
                }
            }
            lines.add(entry)
        }
        val body = lines.joinToString("\n\n")
        val b = AlertDialog.Builder(ctx)
            .setTitle("🎲 ブルライト地方経験 3連一括ロール")
            .setMessage(body)
            .setNegativeButton("閉じる", null)
        if (sheet != null && onSheetUpdated != null) {
            b.setPositiveButton("📝 ${sheet.characterName} の経歴に一括記録") { _, _ ->
                val nextMemo = listOf(sheet.appearanceMemo.trim(), "【ブルライト地方経験】\n$body").filter { it.isNotEmpty() }.joinToString("\n")
                val updated = sheet.copy(appearanceMemo = nextMemo)
                CharacterRepository.upsert(ctx, updated)
                onSheetUpdated(updated)
                Toast.makeText(ctx, "3件のブルライト経歴を記録しました！", Toast.LENGTH_SHORT).show()
            }
        }
        b.show()
    }

    private fun rollSubTableOnly(
        ctx: Context,
        subTableName: String,
        allSubRows: List<com.example.sw25floating.data.MasterCreationRow>,
        sheet: CharacterSheet?,
        onSheetUpdated: ((CharacterSheet) -> Unit)?
    ) {
        val sRows = allSubRows.filter { it.tableName == subTableName }
        if (sRows.isEmpty()) return
        val (dStr, title, desc) = rollFromRows(sRows)
        val b = AlertDialog.Builder(ctx)
            .setTitle("✨ $subTableName（$dStr）")
            .setMessage("【$title】\n$desc")
            .setNegativeButton("閉じる", null)
        if (sheet != null && onSheetUpdated != null) {
            b.setPositiveButton("📝 記録する") { _, _ ->
                val line = "【$subTableName($dStr)】$title：$desc"
                val nextMemo = listOf(sheet.appearanceMemo.trim(), line).filter { it.isNotEmpty() }.joinToString("\n")
                val updated = sheet.copy(appearanceMemo = nextMemo)
                CharacterRepository.upsert(ctx, updated)
                onSheetUpdated(updated)
                Toast.makeText(ctx, "『$title』を記録しました", Toast.LENGTH_SHORT).show()
            }
        }
        b.show()
    }
}
