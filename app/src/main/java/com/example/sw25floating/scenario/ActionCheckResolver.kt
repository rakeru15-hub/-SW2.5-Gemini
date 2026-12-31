package com.example.sw25floating.scenario

import com.example.sw25floating.ui.StyledChoiceDialog
import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import kotlin.random.Random

/**
 * シナリオ中の状況別・行為判定リゾルバ（SW2.5 ルールブックⅠ〜Ⅲ・グランゼール完全準拠）
 * - 代表者1名 / パーティ全体（誰か1人成功・全員成功必須・個別抵抗） / 先頭2名 に対応
 * - 屋内/自然環境ごとのレンジャー適用可否、スカウト用ツール未所持(-4)、金属鎧の隠密ペナルティ(-4)、
 *   腐肺病(-2)、死人の呪い(-1)、毒(-1)、妖精の泉、迷宮の案内人の祝福を自動計算
 * - 1ゾロ（自動失敗）発生時は該当PCの CharacterSheet へ +50 EXP を自動反映＆資産ログ記帳！
 */
object ActionCheckResolver {

    data class ComputedModifier(
        val totalMod: Int,
        val breakdownLabel: String
    )

    fun hasScoutTool(sheet: CharacterSheet): Boolean =
        sheet.accessories.any { it.name.contains("スカウト用ツール") } ||
            sheet.ownedInventory.any { it.quantity > 0 && it.name.contains("スカウト用ツール") } ||
            sheet.itemsText.contains("スカウト用ツール")

    fun wearsMetalArmor(sheet: CharacterSheet): Boolean {
        val checked = sheet.armorCombos.firstOrNull()?.checkedIndices?.toSet() ?: sheet.armors.indices.toSet()
        return sheet.armors.withIndex().any { (idx, a) ->
            idx in checked && a.name.isNotBlank() && a.category == "金属鎧"
        }
    }

    fun hasDarkvisionOrLight(party: List<CharacterSheet>): Boolean {
        val darkvisionRaces = listOf(
            "ドワーフ", "ナイトメア", "タビット", "シャドウ", "ヴァルキリー",
            "リルドラケン", "レプラカーン", "ティエンス", "アルヴ", "ダークドワーフ",
            "アビスボーン", "バーバヤガー", "ディアボロ", "ドレイク", "バジリスク", "ダークトロール", "ラルヴァ"
        )
        if (party.any { pc ->
                darkvisionRaces.any { r -> pc.race.contains(r) } ||
                    pc.raceAbility.contains("暗視") ||
                    pc.race.contains("リカント") // 獣変貌の暗視も可
            }
        ) return true
        if (party.any { pc ->
                pc.ownedInventory.any {
                    it.quantity > 0 && (
                        it.name.contains("たいまつ") || it.name.contains("ランタン") ||
                            it.name.contains("冒険者セット") || it.name.contains("太陽の石")
                        )
                } || pc.skillLevel("lvSor") >= 1 || pc.skillLevel("lvPri") >= 2 || pc.skillLevel("lvMag") >= 1
            }
        ) return true
        return false
    }

    fun computeModifier(
        sheet: CharacterSheet,
        status: PcScenarioStatus?,
        kind: CheckSkillKind,
        extraFlatBonus: Int = 0
    ): ComputedModifier {
        val sco = sheet.skillLevel("lvSco")
        val ran = sheet.skillLevel("lvRan")
        val sag = sheet.skillLevel("lvSag")
        val rid = sheet.skillLevel("lvRid")
        val alc = sheet.skillLevel("lvAlc")
        val bar = sheet.skillLevel("lvBar")
        val geo = sheet.skillLevel("lvGeo")
        val advLv = sheet.adventurerLevel()

        val vitB = (sheet.vitB() + (status?.vitBonusDelta() ?: 0)).coerceAtLeast(0)
        val mndB = (sheet.mndB() + (status?.mndBonusDelta() ?: 0)).coerceAtLeast(0)
        val dexB = sheet.dexB()
        val agiB = sheet.agiB()
        val strB = sheet.strB()
        val intB = sheet.intB()

        val sharpEyeBonus = if (sheet.allFeatNamesCombined().contains("鋭い目") &&
            kind in setOf(CheckSkillKind.SEARCH_INDOOR, CheckSkillKind.SEARCH_NATURE, CheckSkillKind.TREASURE_APPRAISAL) &&
            sag >= 5
        ) 2 else 0
        val treasureHuntBonus = if (sheet.allFeatNamesCombined().contains("トレジャーハント") &&
            kind in setOf(CheckSkillKind.SEARCH_INDOOR, CheckSkillKind.SEARCH_NATURE) &&
            sco >= 5
        ) 1 else 0

        var baseVal: Int
        var label: String

        when (kind) {
            CheckSkillKind.SEARCH_INDOOR -> {
                val scoVal = if (sco > 0) sco + intB + sheet.packObsAdd + treasureHuntBonus else -1
                val geoVal = if (geo > 0) geo + intB + sheet.packObsAdd else -1
                when {
                    scoVal >= geoVal && scoVal >= 0 -> {
                        baseVal = scoVal + sharpEyeBonus
                        label = "スカウト観察(${sco}+知B${intB})"
                    }
                    geoVal >= 0 -> {
                        baseVal = geoVal + sharpEyeBonus
                        label = "ジオマンサー観察(${geo}+知B${intB})"
                    }
                    else -> {
                        baseVal = 0
                        label = "平目"
                    }
                }
            }
            CheckSkillKind.SEARCH_NATURE -> {
                val candidates = listOf(
                    Triple("スカウト", sco, if (sco > 0) sco + intB + sheet.packObsAdd + treasureHuntBonus else -1),
                    Triple("レンジャー", ran, if (ran > 0) ran + intB + sheet.packObsAdd else -1),
                    Triple("ジオマンサー", geo, if (geo > 0) geo + intB + sheet.packObsAdd else -1)
                )
                val best = candidates.maxByOrNull { it.third }!!
                if (best.third >= 0) {
                    baseVal = best.third + sharpEyeBonus
                    label = "${best.first}観察(${best.second}+知B${intB})"
                } else {
                    baseVal = 0
                    label = "平目"
                }
            }
            CheckSkillKind.LISTEN -> {
                val scoVal = if (sco > 0) sco + intB + sheet.packObsAdd else -1
                val ranVal = if (ran > 0) ran + intB + sheet.packObsAdd else -1
                when {
                    scoVal >= ranVal && scoVal >= 0 -> {
                        baseVal = scoVal
                        label = "スカウト観察(${sco}+知B${intB})"
                    }
                    ranVal >= 0 -> {
                        baseVal = ranVal
                        label = "レンジャー観察(${ran}+知B${intB})"
                    }
                    else -> {
                        baseVal = 0
                        label = "平目"
                    }
                }
            }
            CheckSkillKind.DISARM_INDOOR -> {
                if (sco > 0) {
                    val hasTool = hasScoutTool(sheet)
                    val toolPen = if (hasTool) 0 else -4
                    baseVal = sco + dexB + sheet.packTecAdd + toolPen
                    label = if (hasTool) "スカウト技巧(${sco}+器B${dexB})" else "スカウト技巧(ツール無-4)"
                } else {
                    baseVal = 0
                    label = "平目(スカウト未習得)"
                }
            }
            CheckSkillKind.TRAP_EVADE_INDOOR -> {
                val scoVal = if (sco > 0) sco + intB + sheet.packObsAdd else -1
                val ridVal = if (rid > 0) rid + intB + sheet.packObsAdd else -1
                when {
                    scoVal >= ridVal && scoVal >= 0 -> {
                        baseVal = scoVal
                        label = "スカウト観察(${sco}+知B${intB})"
                    }
                    ridVal >= 0 -> {
                        baseVal = ridVal
                        label = "ライダー観察(${rid}+知B${intB})"
                    }
                    else -> {
                        baseVal = 0
                        label = "平目"
                    }
                }
            }
            CheckSkillKind.DANGER_SENSE_NATURE -> {
                val candidates = listOf(
                    Triple("スカウト", sco, if (sco > 0) sco + intB + sheet.packObsAdd else -1),
                    Triple("レンジャー", ran, if (ran > 0) ran + intB + sheet.packObsAdd else -1),
                    Triple("ライダー", rid, if (rid > 0) rid + intB + sheet.packObsAdd else -1)
                )
                val best = candidates.maxByOrNull { it.third }!!
                if (best.third >= 0) {
                    baseVal = best.third
                    label = "${best.first}観察(${best.second}+知B${intB})"
                } else {
                    baseVal = 0
                    label = "平目"
                }
            }
            CheckSkillKind.STEALTH_NATURE -> {
                val armorPen = if (wearsMetalArmor(sheet)) -4 else 0
                val scoVal = if (sco > 0) sco + agiB + sheet.packAgiAdd else -1
                val ranVal = if (ran > 0) ran + agiB + sheet.packAgiAdd else -1
                val penTag = if (armorPen < 0) "/金属鎧-4" else ""
                when {
                    scoVal >= ranVal && scoVal >= 0 -> {
                        baseVal = scoVal + armorPen
                        label = "スカウト隠密(${sco}+敏B${agiB}${penTag})"
                    }
                    ranVal >= 0 -> {
                        baseVal = ranVal + armorPen
                        label = "レンジャー隠密(${ran}+敏B${agiB}${penTag})"
                    }
                    else -> {
                        baseVal = armorPen
                        label = "平目隠密${penTag}"
                    }
                }
            }
            CheckSkillKind.CLIMB_JUMP -> {
                val bestMoveLv = maxOf(sco, ran)
                if (bestMoveLv > 0) {
                    val skName = if (sco >= ran) "スカウト運動" else "レンジャー運動"
                    baseVal = bestMoveLv + maxOf(agiB, strB) + sheet.packAgiAdd
                    label = "${skName}(${bestMoveLv}+能力B${maxOf(agiB, strB)})"
                } else {
                    baseVal = advLv + maxOf(agiB, strB)
                    label = "運動(Lv${advLv}+能力B${maxOf(agiB, strB)})"
                }
            }
            CheckSkillKind.LORE_SAGE, CheckSkillKind.LITERATURE_SEARCH, CheckSkillKind.TREASURE_APPRAISAL -> {
                if (sag > 0) {
                    baseVal = sag + intB + sheet.packKnoAdd + (if (kind == CheckSkillKind.TREASURE_APPRAISAL) sharpEyeBonus else 0)
                    label = "セージ知識(${sag}+知B${intB})"
                } else {
                    baseVal = 0
                    label = "平目"
                }
            }
            CheckSkillKind.DISEASE_LORE -> {
                val sagVal = if (sag > 0) sag + intB + sheet.packKnoAdd else -1
                val ranVal = if (ran > 0) ran + intB + sheet.packKnoAdd else -1
                when {
                    sagVal >= ranVal && sagVal >= 0 -> {
                        baseVal = sagVal
                        label = "セージ知識(${sag}+知B${intB})"
                    }
                    ranVal >= 0 -> {
                        baseVal = ranVal
                        label = "レンジャー知識(${ran}+知B${intB})"
                    }
                    else -> {
                        baseVal = 0
                        label = "平目"
                    }
                }
            }
            CheckSkillKind.PHARMACY_LORE -> {
                val candidates = listOf(
                    Triple("セージ", sag, if (sag > 0) sag + intB + sheet.packKnoAdd else -1),
                    Triple("レンジャー", ran, if (ran > 0) ran + intB + sheet.packKnoAdd else -1),
                    Triple("アルケミスト", alc, if (alc > 0) alc + intB + sheet.packKnoAdd else -1)
                )
                val best = candidates.maxByOrNull { it.third }!!
                if (best.third >= 0) {
                    baseVal = best.third
                    label = "${best.first}薬品学(${best.second}+知B${intB})"
                } else {
                    baseVal = 0
                    label = "平目"
                }
            }
            CheckSkillKind.GATHER_INFO -> {
                val candidates = listOf(
                    Triple("スカウト", sco, if (sco > 0) sco + intB else -1),
                    Triple("ライダー", rid, if (rid > 0) rid + intB else -1),
                    Triple("バード", bar, if (bar > 0) bar + mndB else -1),
                    Triple("セージ", sag, if (sag > 0) sag + intB else -1)
                )
                val best = candidates.maxByOrNull { it.third }!!
                if (best.third >= 0) {
                    baseVal = best.third
                    label = "${best.first}聞き込み"
                } else {
                    baseVal = 0
                    label = "平目聞き込み"
                }
            }
            CheckSkillKind.DISGUISE -> {
                if (sco > 0) {
                    baseVal = sco + intB + sheet.packTecAdd
                    label = "スカウト変装(${sco}+知B${intB})"
                } else {
                    baseVal = 0
                    label = "平目変装"
                }
            }
            CheckSkillKind.ADV_INT -> {
                baseVal = advLv + intB
                label = "冒険者Lv${advLv}+知B${intB}"
            }
            CheckSkillKind.VIT_RESIST -> {
                val guideB = if (status?.guideResistBuff == true) 1 else 0
                val mushB = if (status?.ateMushroomToday == true && extraFlatBonus == 0) 0 else 0
                baseVal = sheet.vitResist() + (status?.vitBonusDelta() ?: 0) + guideB + mushB
                label = "生命抵抗"
            }
            CheckSkillKind.MND_RESIST -> {
                val guideB = if (status?.guideResistBuff == true) 1 else 0
                baseVal = sheet.mndResist() + (status?.mndBonusDelta() ?: 0) + guideB
                label = "精神抵抗"
            }
            CheckSkillKind.PUNCH_HIT -> {
                val bestWar = maxOf(sheet.skillLevel("lvGra"), sheet.skillLevel("lvFig"), sheet.skillLevel("lvFen"), sheet.skillLevel("lvBat"))
                val guideW = if (status?.guideWeaponBuff == true) 1 else 0
                val poisonPen = if (status?.hasPoisonDebuff == true) -1 else 0
                if (bestWar > 0) {
                    baseVal = bestWar + dexB + guideW + poisonPen
                    label = "素手命中(技能${bestWar}+器B${dexB})"
                } else {
                    baseVal = guideW + poisonPen
                    label = "平目素手"
                }
            }
            CheckSkillKind.WEATHER_FORECAST -> {
                val ranVal = if (ran > 0) ran + intB + sheet.packObsAdd else -1
                val geoVal = if (geo > 0) geo + intB + sheet.packObsAdd else -1
                val wfSpell = if (sheet.statusEffectNote.contains("ウェザー・フォーキャスト")) 4 else 0
                when {
                    geoVal >= ranVal && geoVal >= 0 -> {
                        baseVal = geoVal + wfSpell
                        label = "ジオマンサー天候予測(${geo}+知B${intB})"
                    }
                    ranVal >= 0 -> {
                        baseVal = ranVal + wfSpell
                        label = "レンジャー天候予測(${ran}+知B${intB})"
                    }
                    else -> {
                        baseVal = wfSpell
                        label = "平目天候予測"
                    }
                }
            }
        }

        // シナリオ状態異常ペナルティ
        var condDelta = extraFlatBonus
        val condNotes = mutableListOf<String>()
        if (status?.hasWraithCurse == true) {
            condDelta -= 1
            condNotes.add("呪-1")
        }
        if (status?.hasRotLungDisease == true && kind.isVerbalOrMagic) {
            condDelta -= 2
            condNotes.add("腐肺-2")
        }
        if (extraFlatBonus != 0) {
            condNotes.add(if (extraFlatBonus > 0) "状況+${extraFlatBonus}" else "状況${extraFlatBonus}")
        }
        val fullLabel = if (condNotes.isEmpty()) label else "$label[${condNotes.joinToString("/")}]"
        return ComputedModifier(baseVal + condDelta, fullLabel)
    }

    /**
     * 状況別モード（代表者1名 / 先頭2名 / パーティ全員）に応じて必要なら選択ダイアログを出し、2d6判定を実行する
     */
    fun promptAndExecuteCheck(
        context: Context,
        spec: ActionCheckSpec,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onCompleted: (ActionCheckResult) -> Unit
    ) {
        if (party.isEmpty()) return
        when (spec.mode) {
            CheckExecutionMode.REPRESENTATIVE -> {
                if (party.size == 1) {
                    onCompleted(rollForTargets(context, spec, party, state))
                    return
                }
                val computed = party.map { pc ->
                    pc to computeModifier(pc, state.pcStatuses[pc.id], spec.skillKind, spec.extraFlatBonus)
                }
                val bestIdx = computed.indices.maxByOrNull { computed[it].second.totalMod } ?: 0
                val items = computed.mapIndexed { idx, (pc, mod) ->
                    val star = if (idx == bestIdx) "🌟推奨 " else ""
                    val sign = if (mod.totalMod >= 0) "+${mod.totalMod}" else "${mod.totalMod}"
                    "${star}${pc.characterName}（Lv.${pc.adventurerLevel()} ${pc.race}）｜ 基準値 ${sign} [${mod.breakdownLabel}]"
                }.toTypedArray()

                StyledChoiceDialog.Builder(context)
                    .setTitle("🎲 ${spec.title}［代表者1名を選択］")
                    .setItems(items) { _, which ->
                        val chosen = listOf(computed[which].first)
                        onCompleted(rollForTargets(context, spec, chosen, state))
                    }
                    .setPositiveButton("🌟 最適メンバー(${computed[bestIdx].first.characterName})で振る") { _, _ ->
                        onCompleted(rollForTargets(context, spec, listOf(computed[bestIdx].first), state))
                    }
                    .setCancelable(false)
                    .show()
            }

            CheckExecutionMode.VANGUARD_TWO -> {
                if (party.size <= 2) {
                    onCompleted(rollForTargets(context, spec, party, state))
                    return
                }
                val defaultChecked = BooleanArray(party.size) { idx -> idx < 2 }
                val labels = party.map { pc ->
                    val mod = computeModifier(pc, state.pcStatuses[pc.id], spec.skillKind, spec.extraFlatBonus)
                    val sign = if (mod.totalMod >= 0) "+${mod.totalMod}" else "${mod.totalMod}"
                    "${pc.characterName}（基準値 ${sign} / HP ${state.pcStatuses[pc.id]?.currentHp ?: pc.maxHp()}）"
                }.toTypedArray()

                AlertDialog.Builder(context)
                    .setTitle("🎲 ${spec.title}［先頭を歩く2名を確認］")
                    .setMultiChoiceItems(labels, defaultChecked) { _, which, isChecked ->
                        defaultChecked[which] = isChecked
                    }
                    .setPositiveButton("先頭メンバーで判定実行") { _, _ ->
                        val picked = party.filterIndexed { idx, _ -> defaultChecked[idx] }.take(2)
                            .ifEmpty { party.take(2) }
                        onCompleted(rollForTargets(context, spec, picked, state))
                    }
                    .setCancelable(false)
                    .show()
            }

            CheckExecutionMode.PARTY_ANY_ONE,
            CheckExecutionMode.PARTY_ALL_REQUIRED,
            CheckExecutionMode.PARTY_INDIVIDUAL_SAVE -> {
                onCompleted(rollForTargets(context, spec, party, state))
            }
        }
    }

    fun rollForTargets(
        context: Context,
        spec: ActionCheckSpec,
        targets: List<CharacterSheet>,
        state: ScenarioRuntimeState
    ): ActionCheckResult {
        val outcomes = targets.map { pc ->
            val mod = computeModifier(pc, state.pcStatuses[pc.id], spec.skillKind, spec.extraFlatBonus)
            val d1 = Random.nextInt(1, 7)
            val d2 = Random.nextInt(1, 7)
            val is1Zoro = d1 == 1 && d2 == 1
            val is6Zoro = d1 == 6 && d2 == 6
            val total = if (is1Zoro) 0 else mod.totalMod + d1 + d2
            val ok = when {
                is1Zoro -> false
                is6Zoro -> true
                else -> total >= spec.targetDc
            }
            var fumbleSaved = false
            if (is1Zoro) {
                val updated = CharacterRepository.recordCombatFumbleExp(
                    context = context,
                    sheetId = pc.id,
                    rollContext = "シナリオ判定:${spec.title}"
                )
                fumbleSaved = updated != null
            }
            IndividualRollOutcome(
                charId = pc.id,
                charName = pc.characterName,
                skillBreakdown = mod.breakdownLabel,
                baseModifier = mod.totalMod,
                d1 = d1,
                d2 = d2,
                isFumble1Zoro = is1Zoro,
                isCritical6Zoro = is6Zoro,
                totalValue = total,
                isSuccess = ok,
                fumbleExpAwarded = fumbleSaved
            )
        }

        val successCnt = outcomes.count { it.isSuccess }
        val highest = outcomes.maxOfOrNull { it.totalValue } ?: 0
        val overall = when (spec.mode) {
            CheckExecutionMode.REPRESENTATIVE -> outcomes.firstOrNull()?.isSuccess == true
            CheckExecutionMode.PARTY_ANY_ONE -> outcomes.any { it.isSuccess }
            CheckExecutionMode.PARTY_ALL_REQUIRED -> outcomes.isNotEmpty() && outcomes.all { it.isSuccess }
            CheckExecutionMode.PARTY_INDIVIDUAL_SAVE,
            CheckExecutionMode.VANGUARD_TWO -> outcomes.all { it.isSuccess }
        }

        return ActionCheckResult(
            spec = spec,
            outcomes = outcomes,
            overallSuccess = overall,
            highestTotal = highest,
            successCount = successCnt
        )
    }
}
