package com.example.sw25floating.scenario

import com.example.sw25floating.ui.StyledChoiceDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.world.RaxiaWorldRepository
import kotlin.math.ceil
import kotlin.random.Random

/**
 * 『ヴァイスシティ ―悪徳の贄―』オープンワールド街区探索＆キャンペーンGMエンジン
 * - ビスクーネ河を渡ってヴァイスシティに到着（または市内重要NPCと会話）した瞬間からシームレスに開始
 * - 固定A(新市街地)・固定B(西街区)・固定C(封鎖街区) ＋ 旧市街35空白ブロックへのd66パラグラフ(11〜66)動的配置マップ
 * - 導入1(人捜し:カリン) / 導入2(復讐:ベネアス) / 導入3(手紙:エドワード) ＋ 経歴表 ＋ 30日×24時間時計 ＋ ★成長清算
 * - 情報収集(50G単位経費ボーナス+2d)、脅威度連動9種遭遇表＆魔神化(◎/◎◎)、トランプの迷宮4種、デュラハンレース、
 *   4人の実力者(ユイニー/チェザーリ/テレサ/ナグーザーバラ)ミッション、全3エンディング（エンディング2ではグランゼールへ実際に転移！）
 */
object ViceCityCampaignEngine {

    const val SCENARIO_ID = "vice_city_openworld_campaign"

    // ブロックID -> マップ正規化座標 (xNorm, yNorm)
    private fun blockCoords(blockId: String): Pair<Int, Int> {
        return when (blockId) {
            "FIXED_A" -> 640 to 855
            "A4_CASTLE" -> 770 to 505
            "FIXED_C" -> 190 to 875
            "FIXED_B" -> 68 to 825
            else -> {
                val rowStr = blockId.substringBefore("-")
                val colStr = blockId.substringAfter("-")
                val rIdx = ViceCityTables.ROW_KANA.indexOf(rowStr).coerceAtLeast(0)
                val cIdx = ViceCityTables.COL_ALPHA.indexOf(colStr).coerceAtLeast(0)
                val x = 190 + cIdx * 145
                val y = 875 - rIdx * 100
                x to y
            }
        }
    }

    /**
     * 現在までに配置されたパラグラフを反映した 6×9 ヴァイスシティ街区ビジュアルマップを動的構築
     */
    fun buildDynamicFloorSpec(state: ScenarioRuntimeState): DungeonFloorSpec {
        val rooms = mutableListOf<DungeonRoomNode>()
        val edges = mutableListOf<DungeonDoorEdge>()

        rooms.add(DungeonRoomNode("FIXED_A", "新市街", "新市街地(黄金の盾)", 640, 855, "🏰"))
        rooms.add(DungeonRoomNode("A4_CASTLE", "白亜城", "モルガナンシン城", 770, 505, "🛡"))
        rooms.add(DungeonRoomNode("FIXED_C", "封鎖区", if (state.flag("liberated_fixed_c")) "封鎖街区(解放済)" else "封鎖街区(魔神占拠)", 190, 875, "⚔"))
        rooms.add(DungeonRoomNode("FIXED_B", "西街区", "西街区(チェザーリ邸)", 68, 825, "⚓"))

        for (blk in ViceCityTables.VALID_OLD_TOWN_BLOCKS) {
            val (x, y) = blockCoords(blk)
            val code = getBlockParagraph(state, blk)
            if (code > 0) {
                val meta = ViceCityTables.PARAGRAPH_META[code]
                rooms.add(
                    DungeonRoomNode(
                        id = blk,
                        code = "${code}",
                        name = meta?.name ?: "街区$code",
                        xNorm = x,
                        yNorm = y,
                        icon = meta?.icon ?: "🏙"
                    )
                )
            } else {
                rooms.add(
                    DungeonRoomNode(
                        id = blk,
                        code = blk,
                        name = "未探索街区",
                        xNorm = x,
                        yNorm = y,
                        icon = ""
                    )
                )
            }
        }

        // 固定街区の接続エッジ
        edges.add(DungeonDoorEdge("vc_a_castle", "FIXED_A", "A4_CASTLE", "城内連絡路", DoorLockKind.NONE))
        edges.add(DungeonDoorEdge("vc_west_gate", "FIXED_A", "イ-B", "西門", DoorLockKind.NONE))
        edges.add(DungeonDoorEdge("vc_central_gate", "FIXED_A", "ウ-E", "中央門", DoorLockKind.NONE))
        edges.add(
            DungeonDoorEdge(
                "vc_north_gate", "A4_CASTLE", "カ-F", "北門(要通行証)",
                if (state.flag("has_castle_pass")) DoorLockKind.NONE else DoorLockKind.NORMAL_LOCK
            )
        )
        edges.add(DungeonDoorEdge("vc_ferry_ab", "FIXED_A", "FIXED_B", "河港渡し舟(200G)", DoorLockKind.NONE))
        edges.add(
            DungeonDoorEdge(
                "vc_b_c_gate", "FIXED_C", "FIXED_B", "西街区の門",
                if (state.flag("liberated_fixed_c")) DoorLockKind.NONE else DoorLockKind.NORMAL_LOCK
            )
        )
        edges.add(DungeonDoorEdge("vc_c_ab", "FIXED_C", "ア-B", "東路", DoorLockKind.NONE))
        edges.add(DungeonDoorEdge("vc_c_ia", "FIXED_C", "イ-A", "北路", DoorLockKind.NONE))

        // 旧市街ブロック間の十字隣接エッジ
        val validSet = ViceCityTables.VALID_OLD_TOWN_BLOCKS.toSet()
        for (rIdx in ViceCityTables.ROW_KANA.indices) {
            for (cIdx in ViceCityTables.COL_ALPHA.indices) {
                val cur = "${ViceCityTables.ROW_KANA[rIdx]}-${ViceCityTables.COL_ALPHA[cIdx]}"
                if (cur !in validSet) continue
                if (cIdx + 1 < ViceCityTables.COL_ALPHA.size) {
                    val east = "${ViceCityTables.ROW_KANA[rIdx]}-${ViceCityTables.COL_ALPHA[cIdx + 1]}"
                    if (east in validSet) {
                        edges.add(DungeonDoorEdge("e_${cur}_$east", cur, east, "", DoorLockKind.NONE))
                    }
                }
                if (rIdx + 1 < ViceCityTables.ROW_KANA.size) {
                    val north = "${ViceCityTables.ROW_KANA[rIdx + 1]}-${ViceCityTables.COL_ALPHA[cIdx]}"
                    if (north in validSet) {
                        edges.add(DungeonDoorEdge("e_${cur}_$north", cur, north, "", DoorLockKind.NONE))
                    }
                }
            }
        }

        return DungeonFloorSpec(
            floorId = "vice_city_grid",
            title = "“悪徳の都”ヴァイスシティ全域マップ（A〜F × ア〜ケ）",
            rooms = rooms,
            edges = edges
        )
    }

    fun getBlockParagraph(state: ScenarioRuntimeState, blockId: String): Int =
        state.count("blk_$blockId", 0)

    private fun setBlockParagraph(state: ScenarioRuntimeState, blockId: String, code: Int) {
        state.setCount("blk_$blockId", code)
        state.setCount("code_placed_$code", 1)
    }

    fun findBlockForParagraph(state: ScenarioRuntimeState, code: Int): String? =
        ViceCityTables.VALID_OLD_TOWN_BLOCKS.firstOrNull { getBlockParagraph(state, it) == code }

    private fun allPlacedCodes(state: ScenarioRuntimeState): Set<Int> =
        ViceCityTables.VALID_OLD_TOWN_BLOCKS.mapNotNull { blk ->
            getBlockParagraph(state, blk).takeIf { it > 0 }
        }.toSet()

    private fun allOccupiedBlocks(state: ScenarioRuntimeState): Set<String> =
        ViceCityTables.VALID_OLD_TOWN_BLOCKS.filter { getBlockParagraph(state, it) > 0 }.toSet()

    /**
     * 情報・ミッションで判明した未配置パラグラフを「ヴァイスシティブロック決定表」に従って即座にマップへ配置（PDF p.11/116）
     */
    fun placeSpecificParagraphIfNeeded(state: ScenarioRuntimeState, code: Int): String? {
        findBlockForParagraph(state, code)?.let { return it }
        val targetBlock = ViceCityTables.pickBlockForRevealedParagraph(allOccupiedBlocks(state)) ?: return null
        setBlockParagraph(state, targetBlock, code)
        state.visitedRooms.add(targetBlock)
        val meta = ViceCityTables.PARAGRAPH_META[code]
        state.appendSystem(
            "🗺 マップ更新：ブロック【${targetBlock}】に『${code}：${meta?.name ?: ""}』が配置されました！",
            "新施設判明"
        )
        return targetBlock
    }

    // 時間・日数管理（1日=6:00始まり、30日カレンダー PDF p.12/129）
    fun vcDay(state: ScenarioRuntimeState): Int = state.count("vc_day", 1).coerceAtLeast(1)
    fun vcHour(state: ScenarioRuntimeState): Int = state.count("vc_hour", 12).coerceIn(0, 23)
    fun isDaytime(state: ScenarioRuntimeState): Boolean = vcHour(state) in 6..17

    fun advanceViceHours(context: Context, state: ScenarioRuntimeState, hours: Int) {
        if (hours <= 0) return
        var d = vcDay(state)
        var h = vcHour(state)
        repeat(hours) {
            h = (h + 1) % 24
            if (h == 6) {
                d += 1
                // 翌朝6時の空腹チェックリセット
                if (!state.flag("ate_meal_today")) {
                    state.addCount("hunger_penalty", 1)
                    state.appendSystem("⚠ 昨日6時以降に食事を摂れなかったため、空腹ペナルティ（行為判定-1・食事で解消）が発生しました。", "空腹")
                }
                state.setFlag("ate_meal_today", false)
            }
        }
        state.setCount("vc_day", d)
        state.setCount("vc_hour", h)
        state.addCount("hours_awake", hours)
        try {
            RaxiaWorldRepository.advanceWorldHours(context, hours)
        } catch (_: Exception) {
        }

        // 26日6時の「奈落の魔域」黒鉄城上空出現イベント（PDF p.32/78）
        if (d >= 26 && !state.flag("day26_abyss_spawned")) {
            state.setFlag("day26_abyss_spawned", true)
            val blk65 = placeSpecificParagraphIfNeeded(state, 65) ?: "旧市街北部"
            state.appendGm(
                "⚡【26日 朝6時の異変！】ヴァイスシティの空に虹色の不気味なオーロラが輝き、【65：黒鉄城】（$blk65）の城閣を取り込むように巨大な“奈落の魔域”が浮遊出現しました！黒鉄城の最上階から魔域内部へ突入できます！",
                "🌌 26日の大異変"
            )
        }
    }

    fun hasViscuneRiverPermit(context: Context, state: ScenarioRuntimeState): Boolean {
        if (state.flag("has_viscune_permit")) return true
        val party = ScenarioPartyHelper.loadActiveParty(context)
        return ScenarioPartyHelper.countItem(party, "vc_viscune_permit", "ビスクーネ渡河許可証") > 0
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val day = vcDay(state)
        val hh = String.format("%02d:00", vcHour(state))
        val dn = if (isDaytime(state)) "☀昼" else "🌙夜"
        val stars = state.count("vc_stars", 0)
        val knights = state.count("knight_contrib", 0)
        val permit = if (hasViscuneRiverPermit(context, state)) "渡河証:有" else "渡河証:無"
        val introTag = when (state.count("intro_type", 0)) {
            1 -> "目的:カリン捜索"
            2 -> "目的:ベネアス復讐"
            3 -> "目的:師匠の手紙"
            else -> "導入選択中"
        }
        return "${day}日目 $hh($dn) ｜ ★:${stars}(5個で成長) ｜ 騎士貢献:${knights} ｜ $permit ｜ $introTag"
    }

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState, focusNpcTarget: String = "") {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (state.chatHistory.isEmpty()) {
            state.sceneId = "arrival_gondola"
            state.currentRoomId = "FIXED_A"
            state.inDungeonMapMode = false
            state.setCount("vc_day", 1)
            state.setCount("vc_hour", 12)
            state.setFlag("ate_meal_today", true)
            state.visitedRooms.add("FIXED_A")
            state.visitedRooms.add("A4_CASTLE")
            state.unlockedDoors.add("vc_a_castle")
            state.unlockedDoors.add("vc_west_gate")
            state.unlockedDoors.add("vc_central_gate")
            state.unlockedDoors.add("vc_ferry_ab")

            state.appendGm(
                "10人乗りの大型ゴンドラが、悠然と流れるビスクーネ河を横切って北岸の城砦都市――“悪徳の都”ヴァイスシティの新市街地『A-1：船着き場』へと接岸しました。\n" +
                    "桟橋では厳めしい顔つきの衛兵が人と言わず荷物と言わず厳しく取り締まっています。",
                "📖 ヴァイスシティへの第一歩（1日目 12:00）"
            )
            state.appendNpc(
                "船着き場の衛兵", "新市街地・渡河検問官", "💂", "#94A3B8",
                "「おいあんたたち、〈ビスクーネ渡河許可証〉は持っているか？……持っていないなら忠告しておくぞ。\n" +
                    "5年前に街の支配者“千年の”チェザーリ様と“紅霧の”ナグーザーバラが定めた掟により、一度この桟橋から街へ足を踏み入れたら、〈ビスクーネ渡河許可証〉を手に入れるまで二度と南岸へ帰る舟には乗れん！\n" +
                    "それでも行くなら、まずは新市街地の冒険者ギルド〈黄金の盾〉を訪ねるんだな。さあ、お前たちは何の目的でこの悪徳の街へ来た？」"
            )
        } else if (focusNpcTarget.isNotBlank() && state.count("intro_type", 0) > 0) {
            handleExternalNpcFocusTrigger(state, focusNpcTarget)
        }
    }

    private fun handleExternalNpcFocusTrigger(state: ScenarioRuntimeState, target: String) {
        when (target) {
            "FIXED_A" -> {
                state.currentRoomId = "FIXED_A"
                state.sceneId = "city_explore"
                state.inDungeonMapMode = true
                state.appendGm("新市街地の冒険者ギルド〈黄金の盾〉周辺へ移動しました。", "📍 新市街地")
            }
            "intro1_karin" -> {
                state.sceneId = "city_explore"
                state.inDungeonMapMode = true
                when {
                    state.flag("karin_rescued") -> {
                        state.appendNpc("カリン", "救出された幼なじみ", "🌸", "#F472B6", "「ここまで迎えに来てくれて本当にありがとう！あとは〈ビスクーネ渡河許可証〉か地下の転移装置で、一緒にこの街を抜け出そうね！」")
                    }
                    state.flag("karin_at_cesare_known") -> {
                        state.currentRoomId = "FIXED_B"
                        state.visitedRooms.add("FIXED_B")
                        state.appendGm("カリンの身柄が移された西街区の『チェザーリ邸』へ向かいました。", "📍 西街区・チェザーリ邸")
                    }
                    else -> {
                        val blk = findBlockForParagraph(state, 23) ?: "FIXED_A"
                        state.currentRoomId = blk
                        state.appendGm("幼なじみ『カリン』の手掛かりを追って街区へ足を向けました（【23:自由市場】→【34:死にたがりの亡者亭】→【42:奴隷商】→西街区チェザーリ邸の順に足取りを追えます）。", "🌸 カリン捜索")
                    }
                }
            }
            "A4_castle" -> {
                state.currentRoomId = "A4_CASTLE"
                state.sceneId = "city_explore"
                state.inDungeonMapMode = true
                state.appendGm("モルガナンシン城・黒剣騎士団詰め所へ向かいました。", "📍 モルガナンシン城")
            }
            "B2_cesare" -> {
                state.currentRoomId = "FIXED_B"
                state.visitedRooms.add("FIXED_B")
                state.sceneId = "city_explore"
                state.inDungeonMapMode = true
                state.appendGm("西街区の丘の上に建つチェザーリ邸の前へやってきました。", "📍 西街区・チェザーリ邸")
            }
            else -> {
                val pCode = target.removePrefix("P").substringBefore("_").toIntOrNull()
                if (pCode != null) {
                    val blk = findBlockForParagraph(state, pCode)
                    if (blk != null) {
                        state.currentRoomId = blk
                        state.sceneId = "city_explore"
                        state.inDungeonMapMode = true
                        val meta = ViceCityTables.PARAGRAPH_META[pCode]
                        state.appendGm("発見済みの街区【$blk】『${pCode}：${meta?.name ?: ""}』を訪れました。", "📍 ${meta?.name ?: ""}")
                    } else {
                        val meta = ViceCityTables.PARAGRAPH_META[pCode]
                        state.appendGm("『${meta?.name ?: "該当人物の拠点"}』は旧市街のどこかにあると噂されています。旧市街のブロックを探索するか、酒場やギルドで情報収集を進めて場所を突き止めましょう！")
                    }
                }
            }
        }
    }

    // =========================================================================
    // 選択肢ビルド
    // =========================================================================
    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val out = mutableListOf<ScenarioChoiceOption>()

        when (state.sceneId) {
            "arrival_gondola" -> {
                out.add(
                    ScenarioChoiceOption(
                        "choose_intro_1", "🌸", "【導入1：人捜し（難易度:簡単）】故郷に残した幼なじみ『カリン』を捜し出し連れ出す",
                        "「10年前にこの街に残してきた幼なじみのカリンを迎えに来たんだ」",
                        "〈黄金の盾〉に預金20,000G所持＋【23:自由市場】配置＋ミッション01開始", "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "choose_intro_2", "⚔", "【導入2：復讐（難易度:普通）】愛する者を殺した殺人鬼『“死体収集家”ベネアス』を抹殺する",
                        "「〈竜牙の割り符〉に誓って、“死体収集家”ベネアスをこの手で討つ！」",
                        "懸賞金20,000G＋【34:死にたがりの亡者亭】配置＋ミッション02開始", "combat"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "choose_intro_3", "✉️", "【導入3：手紙（難易度:困難）】亡き師匠宛ての手紙を差出人『エドワード・ラトリッジ』へ届ける",
                        "「亡き師匠の友、エドワード・ラトリッジ殿を探して恩返しを果たす！」",
                        "〈エドワードの手紙〉所持＋【56:ミルタバル神殿市場】配置＋ミッション03開始", "check"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "roll_intro_random", "🎲", "1d6を振って導入（ヴァイスシティへ来た目的）をランダム決定する",
                        "", "1〜2:人捜し ／ 3〜4:復讐 ／ 5〜6:手紙（本書p.19準拠）", "sub"
                    )
                )
            }

            "card_labyrinth" -> {
                buildCardLabyrinthChoices(state, out)
            }

            "dullahan_race" -> {
                buildDullahanRaceChoices(state, out)
            }

            "completed" -> {
                out.add(
                    ScenarioChoiceOption(
                        "return_to_world_map", "🗺", "ラクシア世界地図（オープンワールド）へ戻る",
                        "", "現在のパーティ成長・獲得アイテム・現在地を引き継いで旅を続ける", "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "reenter_vice_city", "🏙", "再びヴァイスシティの街区探索を続ける",
                        "「まだこの悪徳の都やり残した仕事がある。街へ戻ろう！」",
                        "現在のマップ配置を引き継いで自由探索", "move"
                    )
                )
            }

            else -> { // "city_explore"
                if (!state.flag("rolled_vc_background")) {
                    out.add(
                        ScenarioChoiceOption(
                            "roll_vc_background", "🎲", "『ヴァイスシティでの経歴表（1d6）』を振る（出身者特典・任意）",
                            "「かつてこの街で暮らしていた頃の縁を辿ってみよう」",
                            "人脈ボーナス・時計塔契約・形見の〈黒い剣〉・魔神化能力など", "sub"
                        )
                    )
                }
                buildCurrentLocationActionChoices(context, party, state, out)
                buildAdjacentMovementChoices(context, state, out)
            }
        }
        return out
    }

    private fun buildCurrentLocationActionChoices(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        out: MutableList<ScenarioChoiceOption>
    ) {
        when (state.currentRoomId) {
            "FIXED_A" -> {
                out.add(
                    ScenarioChoiceOption(
                        "fa_golden_shield", "🛡", "[A-3] 冒険者ギルド〈黄金の盾〉（登録・宿・預金・住民証/渡河証・依頼・★成長）",
                        "", "24時間利用可・オリジナルフェロー『タスク』『ネイル』同行もここ", "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "fa_main_street_shop", "🛒", "[A-2] 大通りの武装商店群（買い物・売却・アビス武具掘り出し物）",
                        "", "夜間も営業するヴァイスシティ総合ショップを開く", "check"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "fa_pier_ferry", "⛵", "[A-1] 船着き場（西街区への舟200G ／ 南岸サンリオンへの脱出舟500G）",
                        "", if (hasViscuneRiverPermit(context, state)) "🌟〈ビスクーネ渡河許可証〉所持：南岸へ帰還＆エンディング可能！" else "南岸帰還には〈ビスクーネ渡河許可証〉が必要",
                        if (hasViscuneRiverPermit(context, state)) "warn" else "sub"
                    )
                )
            }

            "A4_CASTLE" -> {
                out.add(
                    ScenarioChoiceOption(
                        "a4_black_knights", "⚔", "黒剣騎士団詰め所（“黒の大盾”クエリア・貢献度クエスト・通行証/黒剣の鍵）",
                        "「黒剣騎士団詰め所を訪ねよう」",
                        "現在貢献度: ${state.count("knight_contrib", 0)}点（要:〈ヴァイスシティ住民証〉）", "primary"
                    )
                )
                if (state.count("knight_contrib", 0) >= 10 || state.flag("yuinie_audience_unlocked")) {
                    out.add(
                        ScenarioChoiceOption(
                            "a4_meet_yuinie", "❄️", "4人の実力者“深雪の”ユイニー団長と謁見する（ミッション14:黒鉄城救援）",
                            "「“深雪の”ユイニー団長にお目通り願いたい」",
                            "報酬1人10,000Gの大規模防衛ミッション＆茨の館への紹介状", "primary"
                        )
                    )
                }
            }

            "FIXED_C" -> {
                if (!state.flag("liberated_fixed_c")) {
                    out.add(
                        ScenarioChoiceOption(
                            "fc_liberate_battle", "⚔", "封鎖街区を占拠する魔神群『アザービースト＆エルビレア』を討伐する！",
                            "「封鎖街区の魔神どもを掃討して西街区の門を解放するぞ！」",
                            "勝利で★×2＋[◆5]獲得＋西街区の門開通＆チェザーリ面会解禁！", "combat"
                        )
                    )
                }
            }

            "FIXED_B" -> {
                out.add(
                    ScenarioChoiceOption(
                        "fb_cesare_manor", "🏛", "[B-2] チェザーリ邸（“千年の”チェザーリ面会・渡河許可証3,000G・カリン身請け）",
                        "「西街区を支配する“千年の”チェザーリの館を訪ねよう」",
                        "渡河許可証発行(住民証+3,000G)／封鎖街区解放報奨5,000G／カリン交渉", "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "fb_harbor_inn_shop", "🛏", "[B-1] 西街区・河港の宿屋（1泊30G/人）で睡眠・食事をとる",
                        "", "HP/MP回復＆空腹・睡眠不足解消", "sub"
                    )
                )
            }

            else -> {
                val pCode = getBlockParagraph(state, state.currentRoomId)
                if (pCode > 0) {
                    buildParagraphActionChoices(party, state, pCode, out)
                }
            }
        }
    }

    private fun buildParagraphActionChoices(
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        code: Int,
        out: MutableList<ScenarioChoiceOption>
    ) {
        val meta = ViceCityTables.PARAGRAPH_META[code] ?: return
        when (code) {
            11 -> { // 宿屋〈ドワーフの火祭り亭〉
                out.add(ScenarioChoiceOption("p11_stay_safe", "🛏", "〈ドワーフの火祭り亭〉4人部屋に宿泊＆食事（計100G/室）", "", "安全な睡眠と食事", "primary"))
                if (!state.flag("p11_basement_cleared")) {
                    out.add(ScenarioChoiceOption("p11_stay_basement", "⚔", "格安の地下室（10G）に泊まって宿の秘密を探る！", "「妙に安い地下室だな……警戒しながら泊まってみよう」", "危険感知(目標B)＋ボルグハイランダー襲撃イベント（★×2）", "combat"))
                }
            }
            12 -> { // 船乗りの家
                out.add(ScenarioChoiceOption("p12_talk_matthew", "⚓", "“大船長”マシュー・オーグリッドと話す（渡河許可証クエスト＆ビスクーネ伝説）", "「大船長マシュー殿、ビスクーネ河の渡し舟について相談がある」", "封鎖街区＋カルヴェルトウォーム討伐で渡河許可証無料発行！", "primary"))
                if (!isDaytime(state) && !state.flag("p12_secret_seen")) {
                    out.add(ScenarioChoiceOption("p12_night_basement", "🎲", "夜間に明かりが漏れる地下室の秘密を探る［解除(目標C)＋精神抵抗］", "", "ビスクーネ教団の儀式を目撃", "check"))
                }
            }
            13 -> { // 始祖神の大神殿跡
                out.add(ScenarioChoiceOption("p13_explore_temple", "⚔", "亡者が徘徊する大神殿地下室へ挑み、英雄ガートランドの墓碑の謎を解く！", "「始祖神の大神殿の地下へ降りてみよう！」", "ブルドルン＆ザーレィ戦→謎解き正解で〈始祖神殿の首飾り〉＆魔晶石！", "combat"))
            }
            14 -> { // 運河に架かる橋
                if (!state.flag("p14_worm_defeated")) {
                    out.add(ScenarioChoiceOption("p14_fight_worm", "⚔", "運河の大食らい『2段階魔神化カルヴェルトウォーム』を討伐する！", "「橋を塞ぐ暗渠大蟲カルヴェルトウォームを退治するぞ！」", "勝利で★×3＋[◆27]（船乗りの家報酬5,000G対象）＋アビスシャード×2！", "combat"))
                }
            }
            15 -> { // 茶会通り
                out.add(ScenarioChoiceOption("p15_explore_teastreet", "🎲", "茶会通りの廃屋敷を探索する［探索(目標B/C)］", "「かつての高級住宅街だ。遺留品や隠し部屋を探してみよう」", "獲得物入手＋目標C達成で『幽霊屋敷（テレサの弟ロビン）』発見！", "check"))
            }
            16 -> { // 水没宮殿
                out.add(ScenarioChoiceOption("p16_enter_card_maze", "🃏", "第3〜第4階層《トランプの迷宮》に挑み、第5階層の地底湖を目指す！", "「トランプの迷宮を踏破して水没宮殿の最深部へ降りよう！」", "絵札(J/Q/K)を3枚集めて脱出→レナード司祭＆24日ビスクーネ大祭", "primary"))
            }
            21 -> { // 奇怪な家
                if (!state.flag("p21_met_yourelhe")) {
                    out.add(ScenarioChoiceOption("p21_ring_bell", "🔭", "魔動機械の呼び鈴を鳴らし、“奈落憑き”ヨウレルヘと面会する", "「魔域研究家のヨウレルヘ殿はいらっしゃいますか！」", "観測地点巡回ミッション（1人2,500G＋ヨウレルヘ同行）＆魔域予測", "primary"))
                    out.add(ScenarioChoiceOption("p21_force_yard", "⚔", "無断で庭に踏み込み、番機『シャザーレィ×5体』と戦う", "", "強行突破ルート", "combat"))
                } else {
                    out.add(ScenarioChoiceOption("p21_yourelhe_hub", "🔭", "“奈落憑き”ヨウレルヘの研究室（観測巡回・研究資料・魔域観測機・宿泊）", "", "奈落の魔域攻略クエスト報酬 最大30,000G＋★×7！", "primary"))
                }
            }
            22 -> { // 倒れた巨兵（コロッサス）
                out.add(ScenarioChoiceOption("p22_colossus_explore", "🤖", "全長80m『コロッサスの迷宮（全8部位）』探索＆賢神像9メダルパズル！", "「聖銀同盟のマルカの依頼通り、巨兵コロッサスの内部を調査しよう！」", "メダル収集→賢神像パズル正解で頭部《秘密の書庫》〈魔神図鑑〉入手！", "primary"))
            }
            23 -> { // 自由市場
                out.add(ScenarioChoiceOption("p23_market_hub", "🎪", "自由市場を巡る（カリンの消息聞き込み・食堂〈山月亭〉薬膳料理・価格変動市）", "「活気ある自由市場だ。カリンの消息や掘り出し物を探そう！」", "導入1ミッション01進行・MP回復薬膳料理(10G)", "primary"))
            }
            24 -> { // 処刑台公園
                if (!state.flag("p24_lilya_resolved")) {
                    out.add(ScenarioChoiceOption("p24_rescue_lilya", "⚔", "蛮族の処刑人に石を投げた新米少女『リーリャ』を救出する！", "「待て蛮族ども、その少女に手を出すな！」", "救出成功でミッション07（新市街地までの護衛 1人800G＋★×2）", "combat"))
                }
                out.add(ScenarioChoiceOption("p24_search_corpses", "🎲", "処刑台公園で遺留品・重要人物の遺体を捜索する［探索(目標B)］", "", "ミッション10（エルフ死体）やクロードの遺体捜索", "check"))
            }
            25 -> { // 凱旋通り
                out.add(ScenarioChoiceOption("p25_triumph_arch", "⛩", "四つ辻の巨大『凱旋門』内部を調査する［解除(目標A)→アンデッド戦］", "「ティダンとシーンの合祀神殿があったという凱旋門の内部を調べよう！」", "勝利で★×2＋“太陽と月の双子”サイサリアとアイアロス像発見！", "combat"))
                out.add(ScenarioChoiceOption("p25_talk_sophie", "💬", "娼婦組合の元締め“暗夜公主”ゾフィーと話す（宿300G／ミッション11ミニー脱退）", "", "迷惑客レッサーオーガ退治でミニーを亡者亭女給に迎えられる！", "primary"))
            }
            26 -> { // 恐ろしの森
                out.add(ScenarioChoiceOption("p26_harvest_flowers", "🌼", "森の奥の野原で薬草〈金蝶花〉を採集する［自然観察(目標B)］", "「エミーの治療やギルド納品に必要な〈金蝶花〉を探そう！」", "成功で〈金蝶花〉2d個獲得（1日1回）", "check"))
                if (!state.flag("p26_edgar_defeated")) {
                    out.add(ScenarioChoiceOption("p26_edgar_cabin", "🏠", "森に埋もれた小屋の老人『エドガー』を訪ねる", "「森の奥に小屋があるぞ。行方不明のハルーラ女司祭の手掛かりがあるかも」", "毒茶の危険感知→エドガー討伐で〈金蝶花〉×5＆ロクサーヌの形見発見！", "combat"))
                }
            }
            31 -> { // 聖銀同盟
                out.add(ScenarioChoiceOption("p31_silver_alliance", "⚖", "“聖銀の盟主”イオニス・ラーデンと交渉（高額討伐クエスト・宿30G・呪い解除）", "「聖銀同盟のイオニス殿、割のいい仕事を紹介してくれ」", "グリフォン討伐(20,000G)・パンジャ＝ガジャ討伐(10,000G)・ヘリュクッカ討伐(10,000G)", "primary"))
            }
            32 -> { // 流民街
                out.add(ScenarioChoiceOption("p32_slum_emmy", "🏥", "孤児クロードとハルーラ神官ゼシカを訪ね、難病の少女『エミー』を助ける", "「エミーちゃんの具合はどうだ？力を貸すよ！」", "〈金蝶花〉10個（または達成21キュア・ディジーズ）で完治→孤児の口笛(情報収集常時+2)獲得！", "primary"))
            }
            33 -> { // 石の街
                out.add(ScenarioChoiceOption("p33_stone_city", "🗿", "石化毒の白霧が漂う『石の街』最深部へ進み、協力者トリシアを捜索する！", "「石化対策を固めて、石の街の奥に囚われたトリシアを助け出すぞ！」", "〈始祖神殿の首飾り〉または〈アンチドーテリング〉所持で石化霧(DC20)無効！", "check"))
            }
            34 -> { // 酒場〈死にたがりの亡者亭〉
                out.add(ScenarioChoiceOption("p34_tavern_enter", "🍺", "酒場〈死にたがりの亡者亭〉に入る（店主トトニー・女給募集・依頼屋ボルドー）", "「〈死にたがりの亡者亭〉で一杯やりながら情報を集めよう！」", "カリン＆トリシアの行方・共通ミッション受注", "primary"))
            }
            35 -> { // 古戦場（機雷原）
                out.add(ScenarioChoiceOption("p35_minefield", "💣", "地図屋リライラ＆チャーリーから地図を買い、浮遊魔動機雷原を突破する！", "「当日の機雷原地図を手に入れて、慎重に機雷原を抜けよう！」", "詳細地図(500G)/簡易地図(250G)→探索累計50で突破", "check"))
            }
            36 -> { // 時計塔屋敷
                out.add(ScenarioChoiceOption("p36_clocktower_hub", "🕰", "時計塔屋敷（管理人“元雷帝”ティエラ・マーシアのお茶・サイモン実験薬・空き部屋）", "「管理人のティエラさん、時計塔屋敷を訪ねに来たよ」", "通り魔退治(1,500G/人)・マーシアのお使い(アンチドーテリング)・実験薬試験", "primary"))
            }
            41 -> { // 常夜紅城
                out.add(ScenarioChoiceOption("p41_arena_challenge", "🏟", "常夜紅城『地下格闘場』に参戦する！（連勝で“紅霧の”ナグーザーバラ決戦！）", "「地下格闘場にエントリーだ！勝ち抜いてナグーザーバラを引きずり出す！」", "勝利ごとに賞金＆3勝ごとに★×1、連勝でドレイク頭領ナグーザーバラ戦！", "combat"))
            }
            42 -> { // 奴隷商
                out.add(ScenarioChoiceOption("p42_uld_slaver", "⛓", "“監守長”ウルドの館を訪ねる（カリンの行方・目玉フェロー3名契約・護衛依頼）", "「住民証を見せよう。“監守長”ウルドと取引したい」", "ミッション10/15（カリンの居場所判明）＆リアーネ/ベン/アリシア契約", "primary"))
            }
            43 -> { // オシャレ小路
                out.add(ScenarioChoiceOption("p43_stylish_alley", "🌹", "花壇のある閑静な小路の住民と接触する［危険感知(目標C)］", "", "毒茶を勧める殺人住民の正体を暴いて制圧（★×3）", "combat"))
            }
            44 -> { // 鍋底
                out.add(ScenarioChoiceOption("p44_cauldron_bottom", "🌋", "鍋底のルーンフォーク集落を訪ね、少女キーラと《炎獣の洞窟》に挑む！", "「外の自由な世界に憧れるキーラを護衛して、炎獣の洞窟を抜けよう！」", "トランプの迷宮《炎獣の洞窟》突破で〈少年の円形メダル〉＆金蝶花×10！", "primary"))
            }
            45 -> { // 紫煙漂う裏路地
                if (!state.flag("walter_killed")) {
                    out.add(ScenarioChoiceOption("p45_raid_walter", "⚔", "麻薬窟へ踏み込み、“麻薬王”ワルターと番頭ディアボロカデットを討つ！", "「ヴァイスシティを蝕む“麻薬王”ワルターの麻薬窟を壊滅させるぞ！」", "撃破で[♣20]達成（黒剣騎士団貢献度+15＆ティエラ報酬10,000G対象！）", "combat"))
                }
            }
            46 -> { // 火葬場
                out.add(ScenarioChoiceOption("p46_crematorium", "🔥", "火葬場のプロビド商会を訪ねる（死体捜索巡回ミッション受注）", "", "共通ミッション24受注可能", "sub"))
            }
            51 -> { // つながれた浮遊岩
                out.add(ScenarioChoiceOption("p51_floating_rock", "🪨", "鎖の階段を登り、ダルクレム神殿の“知略の司祭”パンジャ＝ガジャ＆旧坑道へ！", "「浮遊岩の上のダルクレム神殿と地下の旧坑道を攻略するぞ！」", "トロール神官長討伐(★×3)＆旧坑道の奴隷リーダー『クリフ』脱出作戦(20点魔晶石)！", "combat"))
            }
            52 -> { // 黒メノウ小路
                out.add(ScenarioChoiceOption("p52_black_agate_hub", "🎲", "黒メノウ小路（〈魔神化血清〉薬屋・30倍d66賭博場・“傷痕の”テレサの隠れ家）", "「旧市街一番の繁華街、黒メノウ小路を回ろう」", "〈ビスクーネの護符〉所持で4大実力者テレサの隠れ家へ！", "primary"))
            }
            53 -> { // 大運河橋
                out.add(ScenarioChoiceOption("p53_canal_bridge", "🛶", "大運河橋の上部へ登る（グリフォン2体討伐＆〈運河の渡し舟パスポート〉500G購入）", "「高さ30mの大運河橋へ登ってみよう！」", "パスポート入手で運河対角線ブロックへの1時間高速移動が開通！", "primary"))
            }
            54 -> { // 死者の蠢く公園
                out.add(ScenarioChoiceOption("p54_dullahan_park", "🏇", "夜の池の畔で5体のデュラハンが興じる『5ラウンド・デュラハン戦車レース』に参戦！", "「面白い、デュラハンの戦車に同乗してレースで1位を取ってやろう！」", "優勝で特殊獲得物1個＋獲得物2個！（夜間18時〜5時開催・昼は夜まで待機可）", "primary"))
            }
            55 -> { // 迷宮小路
                out.add(ScenarioChoiceOption("p55_enter_alley_maze", "🌀", "入り組んだ《トランプの迷宮：迷宮小路》を踏破して4方角の出口を開く！", "「迷宮小路の地図を完成させて盗賊ギルドのクエストも達成しよう！」", "合計22以上またはA獲得で脱出（4方角制覇で盗賊ギルド5,000G＋★×2）", "check"))
            }
            56 -> { // ミルタバル神殿市場
                out.add(ScenarioChoiceOption("p56_miltabal_hub", "⛪", "ミルタバル神殿市場（逃げたサーカス猛獣退治・盗賊ギルド入会［情報収集+2］・宿）", "「三角形の聖堂、ミルタバル神殿の盗賊ギルドを訪ねよう！」", "トリシアやエドワード（茨の館）の居場所を300Gで特定可能！", "primary"))
            }
            61 -> { // 魔神窟
                out.add(ScenarioChoiceOption("p61_demon_den", "🔮", "魔神窟の地下貯水プールを調査する（“闇から囁くもの”ヘリュクッカ＆古代転移装置！）", "「魔神窟の地下にあるという魔動機文明の遺跡を確かめよう！」", "街外（グランゼール迷宮）へ通じる古代転移装置の発見＆ヘリュクッカ対決！", "primary"))
            }
            62 -> { // 戦士の丘
                out.add(ScenarioChoiceOption("p62_bards_tales", "🌳", "大樹と一体化したエルフ“百年語り”ニクス・リニクスから古の神話と歴史を聞く", "「“百年語り”のニクス殿、この街に伝わる昔の物語を聞かせてくれ」", "日付に応じた5つの物語（聞くだけで★×1〜★×2獲得！）", "primary"))
            }
            63 -> { // 魔女の占いの店
                out.add(ScenarioChoiceOption("p63_witch_shop", "🔮", "魔女の占いの店（毒舌メイドのコーティ・レイチェン捜索依頼・運勢占い＆特製薬草）", "「宿り木の看板の占いの店を訪ねてみよう」", "特製救命草(威力20/60G)・特製魔香草(威力10/200G)・1日1回占い", "primary"))
            }
            64 -> { // 人形屋敷
                out.add(ScenarioChoiceOption("p64_doll_mansion", "🪆", "小高い丘の『人形屋敷』を調査する（メイド姿のホムンクルス＆大魔法使いネイサンの書斎）", "「この屋敷の主人ネイサン・レイが遺した“奈落の魔域”研究資料を探そう！」", "雑草刈りで無料宿泊、または2階・書斎調査で〈研究資料〉＆〈ネイサンの日記〉獲得！", "primary"))
            }
            65 -> { // 黒鉄城
                out.add(ScenarioChoiceOption("p65_black_iron_castle", "🏰", "廃城『黒鉄城』へ突入！（〈黒剣の鍵〉大扉・“死体収集家”ベネアス決戦・城閣マリア）", "「いざ黒鉄城の深部へ踏み込むぞ！」", if (vcDay(state) >= 26) "🌌 上空に『奈落の魔域』出現中！城閣から魔域へ突入可能！" else "ベネアス討伐（魔動回転ノコギリ）＆魔域観測機設置", "combat"))
            }
            66 -> { // 茨の館
                out.add(ScenarioChoiceOption("p66_thorn_manor", "🥀", "白い薔薇の生け垣『茨の館』を訪ねる（執事エドワード・侍女メアリー・幼公爵ラピュサリス）", "「ここが茨の館か……執事のエドワード殿に声をかけよう」", "〈エドワードの手紙〉または〈ユイニーの手紙〉で信頼獲得→サンリオン護衛＆街外脱出へ！", "primary"))
            }
        }

        if (meta.hasSleep && code !in setOf(11, 23, 31, 36, 56, 63)) {
            out.add(ScenarioChoiceOption("generic_sleep_here", "🛏", "この街区の宿・休息所で睡眠と食事をとる（40G/人・6時間）", "", "HP/MP全快＆空腹・睡眠不足解消", "sub"))
        }
    }

    private fun buildAdjacentMovementChoices(
        context: Context,
        state: ScenarioRuntimeState,
        out: MutableList<ScenarioChoiceOption>
    ) {
        val spec = buildDynamicFloorSpec(state)
        val cur = state.currentRoomId
        val connected = mutableListOf<Pair<DungeonRoomNode, DungeonDoorEdge>>()
        val roomMap = spec.rooms.associateBy { it.id }

        for (e in spec.edges) {
            val otherId = when {
                e.fromRoomId == cur -> e.toRoomId
                e.toRoomId == cur -> e.fromRoomId
                else -> null
            } ?: continue
            val node = roomMap[otherId] ?: continue
            connected.add(node to e)
        }

        for ((targetNode, edge) in connected) {
            if (edge.id == "vc_north_gate" && !state.flag("has_castle_pass")) continue
            if (edge.id == "vc_b_c_gate" && !state.flag("liberated_fixed_c")) continue

            val pCode = getBlockParagraph(state, targetNode.id)
            val title = when (targetNode.id) {
                "FIXED_A" -> "新市街地（船着き場・大通り・黄金の盾）へ移動［1時間］"
                "A4_CASTLE" -> "モルガナンシン城（黒剣騎士団詰め所）へ移動"
                "FIXED_C" -> "固定C：封鎖街区（ア-A）へ踏み込む［1時間］"
                "FIXED_B" -> if (cur == "FIXED_A") "渡し舟（200G/人）で西街区へ渡る［1時間］" else "西街区（河港・チェザーリ邸）へ移動［1時間］"
                else -> if (pCode > 0) {
                    val m = ViceCityTables.PARAGRAPH_META[pCode]
                    "【${targetNode.id}】『${pCode}：${m?.name ?: ""}』へ移動［1時間］"
                } else {
                    "【${targetNode.id}】未探索ブロックへ進み d66 で街区を発見する［1時間］"
                }
            }
            out.add(
                ScenarioChoiceOption(
                    id = "vc_move_${targetNode.id}",
                    categoryIcon = "🚶",
                    label = title,
                    subHint = edge.label,
                    accentStyle = "move"
                )
            )
        }

        // 〈運河の渡し舟パスポート〉所持時は発見済み街区へ1時間高速移動メニューを追加
        if (state.flag("has_canal_passport") && state.count("intro_type", 0) > 0) {
            out.add(
                ScenarioChoiceOption(
                    "vc_canal_fast_travel", "🛶", "〈運河の渡し舟パスポート〉で発見済み街区へ1時間高速移動する",
                    "", "魔動機ゴンドラで指定ブロックへ直行", "sub"
                )
            )
        }
    }

    // =========================================================================
    // 選択肢ハンドラ
    // =========================================================================
    fun handleChoice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit,
        onExitToWorldMap: (String) -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (choice.playerSpeechText.isNotBlank()) {
            state.appendPlayer(choice.playerSpeechText)
        }

        // ブロック移動処理
        if (choice.id.startsWith("vc_move_")) {
            val destId = choice.id.removePrefix("vc_move_")
            moveToBlock(context, party, state, destId, onRequestCheck, onRequestBattle, onUiUpdated)
            return
        }

        when (choice.id) {
            // 1. 導入選択
            "roll_intro_random" -> {
                val d = Random.nextInt(1, 7)
                val pick = when (d) { 1, 2 -> 1; 3, 4 -> 2; else -> 3 }
                state.appendSystem("🎲 導入決定表 1d6 ⇒ 出目【$d】！", "導入決定")
                applyIntroSelection(state, pick)
                onUiUpdated()
            }
            "choose_intro_1" -> { applyIntroSelection(state, 1); onUiUpdated() }
            "choose_intro_2" -> { applyIntroSelection(state, 2); onUiUpdated() }
            "choose_intro_3" -> { applyIntroSelection(state, 3); onUiUpdated() }

            "roll_vc_background" -> {
                state.setFlag("rolled_vc_background", true)
                val d = Random.nextInt(1, 7)
                when (d) {
                    1 -> {
                        state.setFlag("viscune_cult_member", true)
                        state.appendSystem("🎲 経歴表【1】：幼い頃に親の手で“水底に微睡む神”ビスクーネ教団に入信させられていた（[♠9]取得・船乗りの家や黒メノウ小路で特別分岐）！", "経歴決定")
                    }
                    2 -> {
                        state.setFlag("clocktower_room6_rented", true)
                        val blk = placeSpecificParagraphIfNeeded(state, 36)
                        state.appendSystem("🎲 経歴表【2】：かつて暮らしていた【36：時計塔屋敷】（$blk）6号室の契約が30日分残っており、いつでも無料で安全に宿泊できる（[♥3]取得）！", "経歴決定")
                    }
                    3 -> {
                        state.setFlag("bg_many_friends", true)
                        state.appendSystem("🎲 経歴表【3】：この街にたくさんの親しい友人がいる！以後すべての『情報収集判定』に常時【+2】ボーナスを得る！", "経歴決定")
                    }
                    4 -> {
                        applyPcDemonization(context, state, party.first(), "過去の〈魔神化血清〉投与経歴")
                    }
                    5 -> {
                        val sp = ViceCityTables.rollSpecialLoot()
                        val holder = ScenarioPartyHelper.grantItem(context, sp.itemId, sp.name, sp.kind, sp.subCat, sp.price, 1)
                        state.appendSystem("🎲 経歴表【5】：冒険者だった家族の遺品として特殊獲得物〈${sp.name}〉（${sp.price}G相当）を最初から所持していた（${holder}へ追加）！", "経歴決定")
                    }
                    else -> {
                        state.setFlag("has_heirloom_black_sword", true)
                        state.addCount("knight_contrib", 10)
                        state.appendSystem("🎲 経歴表【6】：黒剣騎士団で戦死した父の形見〈黒い剣〉を受け継いでいる（[♥20]取得・モルガナンシン城で黒剣騎士団への貢献度+10点を最初から獲得）！", "経歴決定")
                    }
                }
                onUiUpdated()
            }

            // 2. 固定A：新市街地（黄金の盾・大通り・船着き場）
            "fa_golden_shield" -> showGoldenShieldGuildMenu(context, party, state, onRequestBattle, onUiUpdated)
            "fa_main_street_shop" -> {
                val firstId = party.firstOrNull()?.id ?: ""
                context.startActivity(
                    Intent(context, ShopActivity::class.java)
                        .putExtra(ShopActivity.EXTRA_CHAR_ID, firstId)
                        .putExtra(ShopActivity.EXTRA_REGION_ID, "kolgana_vice_city")
                        .putExtra(ShopActivity.EXTRA_FACILITY_ID, "fac_vice_city_blackmarket")
                )
            }
            "fa_pier_ferry" -> showPierFerryDialog(context, party, state, onRequestBattle, onUiUpdated, onExitToWorldMap)

            // 3. A-4：モルガナンシン城（黒剣騎士団＆ユイニー）
            "a4_black_knights" -> showBlackSwordKnightsMenu(context, party, state, onUiUpdated)
            "a4_meet_yuinie" -> showYuinieAudienceDialog(context, party, state, onRequestBattle, onUiUpdated)

            // 4. 固定C：封鎖街区 ＆ 固定B：西街区（チェザーリ邸）
            "fc_liberate_battle" -> {
                val elvCnt = ceil(party.size / 2.0).toInt().coerceAtLeast(1)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_fixed_c",
                        title = "【固定C：封鎖街区】占拠魔神アザービースト＆エルビレア戦",
                        monsters = listOf(
                            "mon_魔神_lv4_アザービースト" to 1,
                            "mon_魔神_lv3_エルビレア" to elvCnt
                        ),
                        leaderSwordShards = 4
                    )
                )
            }
            "fb_cesare_manor" -> showCesareManorMenu(context, party, state, onRequestBattle, onUiUpdated)
            "fb_harbor_inn_shop", "generic_sleep_here", "p11_stay_safe" -> {
                val cost = if (choice.id == "p11_stay_safe") 100 else party.size * 40
                if (ScenarioPartyHelper.payPartyGold(context, cost, "ヴァイスシティ宿代・食事代")) {
                    restAndFeedParty(context, party, state, 6)
                    state.appendSystem("🛏 ${cost}Gを支払い、清潔な寝台で6時間の睡眠と温かい食事をとりました（全員HP/MP全快・6時間経過）。", "宿泊完了")
                } else {
                    state.appendSystem("⚠ 宿代（${cost}G）が足りません。〈黄金の盾〉の預金引き出し等を確認してください。", "資金不足")
                }
                onUiUpdated()
            }

            "vc_canal_fast_travel" -> {
                val visitedBlocks = ViceCityTables.VALID_OLD_TOWN_BLOCKS.filter { getBlockParagraph(state, it) > 0 }
                if (visitedBlocks.isEmpty()) {
                    state.appendSystem("まだ配置済みの旧市街ブロックがありません。", "運河移動")
                    onUiUpdated()
                    return
                }
                val labels = visitedBlocks.map { blk ->
                    val c = getBlockParagraph(state, blk)
                    val m = ViceCityTables.PARAGRAPH_META[c]
                    "🛶 【$blk】${c}：${m?.name ?: ""}"
                }.toTypedArray()
                StyledChoiceDialog.Builder(context)
                    .setTitle("🛶 運河の渡し舟（1時間で指定街区へ高速移動）")
                    .setItems(labels) { _, idx ->
                        val target = visitedBlocks[idx]
                        advanceViceHours(context, state, 1)
                        state.currentRoomId = target
                        state.visitedRooms.add(target)
                        val c = getBlockParagraph(state, target)
                        state.appendGm("魔動機ゴンドラで運河を滑り、【$target】『${c}：${ViceCityTables.PARAGRAPH_META[c]?.name ?: ""}』へ1時間で到着しました！", "🛶 運河高速移動")
                        onUiUpdated()
                    }
                    .setNegativeButton("やめる", null)
                    .show()
            }

            // 5. 各パラグラフ固有イベント処理 (11〜66)
            else -> handleParagraphSpecificAction(
                context, party, state, choice, onRequestCheck, onRequestBattle, onUiUpdated, onExitToWorldMap
            )
        }
    }

    private fun applyIntroSelection(state: ScenarioRuntimeState, introType: Int) {
        state.setCount("intro_type", introType)
        state.sceneId = "city_explore"
        state.inDungeonMapMode = true

        when (introType) {
            1 -> {
                state.setCount("guild_bank_deposit", 20000)
                val blk23 = placeSpecificParagraphIfNeeded(state, 23)
                state.appendGm(
                    "【導入1：人捜し】あなたはこのヴァイスシティの出身者だ。10年前の魔神襲来で家族を喪い街を離れたが、故郷に残してきた幼なじみの少女『カリン（18歳）』を連れ出すために戻ってきた。\n" +
                        "カリンとの新生活資金として冒険者ギルド〈黄金の盾〉に【20,000ガメルの預金】がある。まずは昔カリンが暮らしていた【23：自由市場】（$blk23）へ向かい、彼女の消息を辿ろう！",
                    "🌸 ミッション01：カリンの消息"
                )
            }
            2 -> {
                state.setFlag("has_dragon_fang_tally", true)
                val blk34 = placeSpecificParagraphIfNeeded(state, 34)
                state.appendGm(
                    "【導入2：復讐】あなたの大切な家族（あるいは恋人）を惨殺し、頭部を持ち去った連続殺人鬼『“死体収集家”ベネアス・ディケット（懸賞金20,000G）』がヴァイスシティに潜伏している！\n" +
                        "ギルド受付嬢から託された〈竜牙の割り符〉の片割れを手に、協力者トリシアが働く【34：酒場〈死にたがりの亡者亭〉】（$blk34）を訪ねよう！",
                    "⚔ ミッション02：トリシアを訪ねて"
                )
            }
            else -> {
                state.setFlag("has_edward_letter", true)
                val blk56 = placeSpecificParagraphIfNeeded(state, 56)
                state.appendGm(
                    "【導入3：手紙】先日亡くなった恩師の家に、ヴァイスシティに住む旧友『エドワード・ラトリッジ』から助けを求める手紙が届いた。手紙を運んだ冒険者によれば、仲介元は【56：ミルタバル神殿市場】（$blk56）にある『盗賊ギルド』だという。\n" +
                        "師匠への恩返しのため、エドワードを探し出して彼の窮状を救おう！",
                    "✉️ ミッション03：ミルタバル神殿の盗賊ギルド"
                )
            }
        }
    }

    private fun moveToBlock(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        destId: String,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        if (state.currentRoomId == "FIXED_A" && destId == "FIXED_B") {
            if (!isDaytime(state)) {
                state.appendSystem("⚠ 西街区への渡し舟は昼間（6:00〜17:00）のみ運航しています。宿で朝まで休むか封鎖街区ルートを開拓してください。", "夜間運休")
                onUiUpdated()
                return
            }
            val fare = party.size * 200
            if (!ScenarioPartyHelper.payPartyGold(context, fare, "新市街地〜西街区の渡し舟乗船料")) {
                state.appendSystem("⚠ 西街区への渡し舟賃（200G×${party.size}名＝${fare}G）が足りません。", "資金不足")
                onUiUpdated()
                return
            }
        }

        if (destId != "A4_CASTLE") {
            advanceViceHours(context, state, 1)
        }
        state.currentRoomId = destId
        state.visitedRooms.add(destId)

        when (destId) {
            "FIXED_A" -> {
                state.appendGm("城壁に守られた新市街地（船着き場・大通り・冒険者ギルド〈黄金の盾〉）へ戻りました。", "📍 固定A：新市街地")
                onUiUpdated()
            }
            "A4_CASTLE" -> {
                state.appendGm("新市街地の北端に聳える白亜の城塞『モルガナンシン城』に到着しました。城門脇には黒剣騎士団の詰め所があります。", "📍 A-4：モルガナンシン城")
                onUiUpdated()
            }
            "FIXED_C" -> {
                if (!state.flag("liberated_fixed_c")) {
                    state.appendGm("倒壊した建物の瓦礫が散乱する『固定C：封鎖街区』に足を踏み入れました！無気味な静寂を破り、街区を占拠していた魔神アザービーストとエルビレアの群れが襲いかかってきます！", "📍 固定C：封鎖街区")
                } else {
                    state.appendGm("魔神を掃討して解放された封鎖街区です。西街区の門が開かれています。", "📍 固定C：封鎖街区(解放済)")
                }
                onUiUpdated()
            }
            "FIXED_B" -> {
                state.appendGm("ビスクーネ河を望む『固定B：西街区』に到着しました。岸壁の河港には商店と宿屋が並び、北の丘の上には“千年の”チェザーリの古風な館が聳えています。", "📍 固定B：西街区")
                onUiUpdated()
            }
            else -> {
                // 旧市街ブロック：未配置なら d66 でパラグラフを新規配置！
                var code = getBlockParagraph(state, destId)
                val newlyPlaced = if (code == 0) {
                    val rolled = ViceCityTables.rollUnplacedParagraphCode(allPlacedCodes(state)) ?: 15
                    setBlockParagraph(state, destId, rolled)
                    code = rolled
                    true
                } else false

                val meta = ViceCityTables.PARAGRAPH_META[code]
                val title = "📍 【$destId】${code}：${meta?.name ?: ""}"
                if (newlyPlaced) {
                    state.appendSystem("🎲 パラグラフ配置 d66 ⇒ 【$destId】に『${code}：${meta?.name ?: ""}』が出現しました！", "街区発見")
                }
                state.appendGm("${meta?.name ?: ""}（${meta?.shortHint ?: ""}）に到着しました。", title)

                // 🎲アイコン付き街区のランダムイベント判定（1dで1〜4なら発生 PDF p.11/101）
                if (meta?.hasRandomEvent == true && Random.nextInt(1, 7) <= 4) {
                    triggerSequentialRandomEvent(context, party, state, destId, onRequestCheck, onRequestBattle)
                }
                onUiUpdated()
            }
        }
    }

    private fun triggerSequentialRandomEvent(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        blockId: String,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit
    ) {
        val step = Random.nextInt(1, 5)
        val nextEv = state.addCount("random_event_cursor", step)
        if (nextEv >= 30) {
            state.setCount("random_event_cursor", 0)
            state.appendSystem("⚡ ランダムイベント30番『魔神の大群の襲撃』が街を通り過ぎ、ランダムイベント表がリセットされました！（間一髪で物陰に退避、1時間経過）", "大襲撃警報")
            advanceViceHours(context, state, 1)
            return
        }
        when (nextEv % 6) {
            1 -> {
                party.forEach { pc -> CharacterRepository.upsert(context, pc.copy(honor = pc.honor + 1)) }
                state.appendSystem("🎲 ランダムイベント(#$nextEv)：重い荷物を運ぶ老婆を手伝い、全員が名誉点 +1点 を獲得しました！", "街角の善行")
            }
            2 -> {
                // 雪のような少女（ユーニ）との出会い（PDF p.45/118）
                if (!state.flag("met_yuni_street")) {
                    state.setFlag("met_yuni_street", true)
                    state.addCount("vc_stars", 2)
                    state.appendNpc(
                        "ユーニ（雪のような肌の少女）", "黒剣騎士団の追手をかわすエルフ少女", "❄️", "#38BDF8",
                        "「お願い、ちょっと隠れさせて！……ふう、助かったわ。私の名前はユ……ユーニよ。お礼はきっとするから、またモルガナンシン城か街角で会いましょう！」"
                    )
                    state.appendSystem("🌟 ランダムイベント『雪のような少女との出会い』達成！★×2 と [♣14] を獲得しました！（実は彼女こそ黒剣騎士団長“深雪の”ユイニーです！）", "重要出会い！")
                }
            }
            3 -> {
                // 黒剣騎士団への加勢（貢献度+3 & ★×1）
                state.addCount("knight_contrib", 3)
                state.addCount("vc_stars", 1)
                state.appendSystem("⚔ ランダムイベント(#$nextEv)：魔神の斥候と戦う黒剣騎士団の小隊を援護し、★×1 と『黒剣騎士団への貢献度 +3点』を獲得しました！", "騎士団援護")
            }
            4 -> {
                // ガラクタ探索で獲得物ゲット
                val loot = ViceCityTables.rollStandardLoot()
                val perPc = loot.sellPrice / party.size.coerceAtLeast(1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, perPc, 0, loot.honorPointsIfDonated, "旧市街で発見した${loot.name}換金")
                state.appendSystem("💎 ランダムイベント(#$nextEv)：廃墟の瓦礫から『${loot.name}』（価値 ${loot.sellPrice}G）を発見し、換金分配しました！", "拾得物")
            }
            5 -> {
                // メイド少女（メアリー）の受難（PDF p.61）
                if (!state.flag("rescued_maid_mary")) {
                    state.setFlag("rescued_maid_mary", true)
                    state.setFlag("mary_trust", true)
                    state.addCount("vc_stars", 3)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 1000 / party.size.coerceAtLeast(1), 0, 0, "メイド少女メアリー救出謝礼(1,000G)")
                    state.appendNpc(
                        "メアリー＆ユーニ", "茨の館の侍女とエルフ少女", "🧹", "#34D399",
                        "「助けてくださって感謝いたします！私は茨の館で侍女をしているメアリーと申します。館にお越しの際はいつでも歓迎いたします！」"
                    )
                    state.appendSystem("🌟 ランダムイベント『メイド少女の受難』解決！謝礼1,000G、★×3、そしてメアリーの信頼[♥14]を獲得しました！", "重要救出！")
                }
            }
            else -> {
                // 旧市街の遭遇戦チャンス
                val enc = ViceCityTables.rollEncounter("蛮族", "normal", party, 0, blockId)
                state.appendGm("旧市街の路地裏から蛮族の斥候（脅威度${String.format("%.1f", enc.threatValue)}）が飛び出してきました！")
            }
        }
    }

    // =========================================================================
    // 情報収集判定（50G単位で最大500G=+10ボーナス＋2d6 PDF p.12）
    // =========================================================================
    private fun promptInformationGathering(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        topicTitle: String,
        targetTier: String, // "A" | "B" | "C"
        onResult: (Boolean, Int) -> Unit
    ) {
        val dc = ViceCityTables.targetDc(targetTier, party)
        val extraBonus = (if (state.flag("bg_many_friends")) 2 else 0) +
            (if (state.flag("thieves_guild_member")) 2 else 0) +
            (if (state.flag("orphan_whistle")) 2 else 0)

        val spendTiers = listOf(0, 50, 100, 200, 300, 500)
        val labels = spendTiers.map { g ->
            val b = (g / 50) + extraBonus
            "💰 経費 ${g}G 支払う（達成値 = 2d6 + ${b} vs 目標値${dc}[目標${targetTier}]）"
        }.toTypedArray()

        StyledChoiceDialog.Builder(context)
            .setTitle("🗣 情報収集：$topicTitle")
            .setItems(labels) { _, idx ->
                val spend = spendTiers[idx]
                if (spend > 0 && !ScenarioPartyHelper.payPartyGold(context, spend, "情報収集経費($topicTitle)")) {
                    state.appendSystem("⚠ 情報収集の経費（${spend}G）が不足しています。", "資金不足")
                    onResult(false, 0)
                    return@setItems
                }
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val bonus = (spend / 50) + extraBonus
                val is1Zoro = d1 == 1 && d2 == 1
                val is6Zoro = d1 == 6 && d2 == 6
                val total = if (is1Zoro) 0 else d1 + d2 + bonus
                val ok = !is1Zoro && (is6Zoro || total >= dc)
                if (is1Zoro) {
                    CharacterRepository.recordCombatFumbleExp(context, party.first().id, "情報収集:$topicTitle")
                }
                advanceViceHours(context, state, 1)
                state.appendSystem(
                    "🎲 情報収集『$topicTitle』（経費${spend}G → ボーナス+${bonus}）+ [$d1,$d2] ⇒ 達成値【$total】 vs 目標${dc} → " +
                        (if (ok) "✨【成功！】" else "❌【失敗（1時間経過）】"),
                    "情報収集判定"
                )
                onResult(ok, total)
            }
            .setNegativeButton("やめる", null)
            .show()
    }

    // =========================================================================
    // [A-3] 冒険者ギルド〈黄金の盾〉統合メニュー（PDF p.24-26）
    // =========================================================================
    private fun showGoldenShieldGuildMenu(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        if (!state.flag("registered_golden_shield")) {
            state.setFlag("registered_golden_shield", true)
            val blk36 = placeSpecificParagraphIfNeeded(state, 36)
            state.appendNpc(
                "〈黄金の盾〉受付嬢", "新市街地の冒険者ギルド", "💁‍♀️", "#FBBF24",
                "「ようこそ冒険者ギルド〈黄金の盾〉へ！冒険者登録（無料）を完了しました！\n" +
                    "ちょうど今、【36：時計塔屋敷】（$blk36）の管理人ティエラさんから夜間の通り魔退治の依頼（報酬1人1,500G）が届いていますよ！」"
            )
        }

        val stars = state.count("vc_stars", 0)
        val bank = state.count("guild_bank_deposit", 0)
        val debt = state.count("guild_debt", 0)
        val flowers = ScenarioPartyHelper.countItem(party, "vc_golden_butterfly_flower", "金蝶花")
        val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら") +
            ScenarioPartyHelper.countItem(party, "gear_dx_abyss_shard", "アビスシャード")

        val items = mutableListOf<Pair<String, () -> Unit>>()

        if (stars >= 5) {
            val monLv = state.count("defeated_monster_lv_sum", 0)
            val previewExp = stars * 200 + monLv * 10
            items.add("🌟 【★の清算・成長】★${stars}個を清算して全員 +${previewExp} EXP を獲得する！" to {
                state.setCount("vc_stars", 0)
                state.setCount("defeated_monster_lv_sum", 0)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 0, previewExp, 0, "ヴァイスシティ★清算(★${stars}×200+魔物Lv計${monLv}×10)")
                state.appendSystem("🌟 ★${stars}個を清算し、パーティ全員が【+${previewExp} EXP】を獲得しました！探索メニューの「キャラクター管理」から技能レベルを成長させられます！", "★成長達成！")
                onUiUpdated()
            })
        }

        items.add("🛏 宿泊＆酒場で食事（1人40G・6時間睡眠でHP/MP全快）" to {
            val cost = party.size * 40
            if (ScenarioPartyHelper.payPartyGold(context, cost, "〈黄金の盾〉宿泊＆食事")) {
                restAndFeedParty(context, party, state, 6)
                state.appendSystem("🛏 〈黄金の盾〉で安全に睡眠と食事をとりました（全員HP/MP全快）。", "休養完了")
            } else {
                state.appendSystem("⚠ 宿代（${cost}G）が足りません。", "資金不足")
            }
            onUiUpdated()
        })

        if (!state.flag("has_resident_card")) {
            items.add("📜 〈ヴァイスシティ住民証〉を発行してもらう（1人500G＝計${party.size * 500}G）" to {
                val cost = party.size * 500
                if (ScenarioPartyHelper.payPartyGold(context, cost, "〈ヴァイスシティ住民証〉発行手数料")) {
                    state.setFlag("has_resident_card", true)
                    ScenarioPartyHelper.grantItem(context, "vc_resident_card", "ヴァイスシティ住民証", "gear", "通行証", 0, 1)
                    state.appendSystem("📜 〈ヴァイスシティ住民証〉[♥1] が発行されました！黒剣騎士団詰め所・奴隷商ウルド・ミルタバル盗賊ギルド・渡河許可証発行が解禁されました！", "住民証取得")
                } else {
                    state.appendSystem("⚠ 住民証発行手数料（${cost}G）が不足しています。", "資金不足")
                }
                onUiUpdated()
            })
        }

        if (state.flag("has_resident_card") && !hasViscuneRiverPermit(context, state)) {
            items.add("🛂 〈ビスクーネ渡河許可証〉を発行（剣のかけら/アビスシャード計15個納品・現在:${shards}個）" to {
                if (shards < 15) {
                    state.appendSystem("⚠ 〈剣のかけら〉と〈アビスシャード〉の合計が15個必要です（現在:${shards}個）。ボスや魔神化魔物を討伐するか、チェザーリ邸(3,000G)や船乗りの家クエストでも取得できます。", "かけら不足")
                } else {
                    consumeCombinedShards(context, 15)
                    state.setFlag("has_viscune_permit", true)
                    ScenarioPartyHelper.grantItem(context, "vc_viscune_permit", "ビスクーネ渡河許可証", "gear", "通行証", 0, 1)
                    state.appendSystem("🛂 かけら15個を納品し、念願の〈ビスクーネ渡河許可証〉[♠5] を入手しました！いつでも船着き場から南岸へ脱出・帰還できます！", "渡河許可証獲得！")
                }
                onUiUpdated()
            })
        }

        if (!state.flag("has_adventurer_insurance")) {
            items.add("🛡 『冒険者保険』に加入する（1人500G＝計${party.size * 500}G・全滅時に黄金の盾で安全蘇生）" to {
                val cost = party.size * 500
                if (ScenarioPartyHelper.payPartyGold(context, cost, "〈黄金の盾〉冒険者保険加入")) {
                    state.setFlag("has_adventurer_insurance", true)
                    state.appendSystem("🛡 『冒険者保険』[♣1] に加入しました！万一全滅しても所持品を失わず〈黄金の盾〉で安全に蘇生されます。", "保険加入")
                } else state.appendSystem("⚠ 保険料（${cost}G）が足りません。", "資金不足")
                onUiUpdated()
            })
        } else if (!state.flag("has_demon_serum_rider")) {
            items.add("💉 『〈魔神化血清〉特約』を追加契約する（1人1,000G・蘇生借金1万G不要の代わりに1段階魔神化）" to {
                val cost = party.size * 1000
                if (ScenarioPartyHelper.payPartyGold(context, cost, "〈魔神化血清〉特約追加")) {
                    state.setFlag("has_demon_serum_rider", true)
                    state.appendSystem("💉 『〈魔神化血清〉特約』[♣2] を契約しました！", "特約契約")
                }
                onUiUpdated()
            })
        }

        items.add("🏦 ギルド預金庫（現在預金: ${bank}G ／ 借金: ${debt}G）入出金" to {
            showGuildBankDialog(context, party, state, onUiUpdated)
        })

        items.add("🤝 オリジナルフェロー『タスク（守護剣士）』『ネイル（ライフォス神官）』と同行契約" to {
            val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(2)
            StyledChoiceDialog.Builder(context)
                .setTitle("🤝 同行させるオリジナルフェローを選択（Lv.${avgLv}成長版）")
                .setItems(arrayOf(
                    "⚔ タスク（Lv.$avgLv ファイター/スカウト：《かばう》＆バスタードソード）",
                    "✨ ネイル（Lv.$avgLv プリースト/セージ：範囲HP回復＆フィールド・プロテクション）"
                )) { _, idx ->
                    val f = if (idx == 0) ViceCityFellowsCatalog.buildTask(avgLv) else ViceCityFellowsCatalog.buildNail(avgLv)
                    ViceCityFellowsCatalog.recruitFellow(context, f)
                    state.appendSystem("🤝 ${f.name} がパーティに同行しました！（戦闘画面で1d6フェロー行動表を使用可能）", "フェロー同行")
                    onUiUpdated()
                }
                .show()
        })

        if (flowers >= 10) {
            items.add("🌼 繰り返しクエスト①：〈金蝶花〉10個を納品する（報酬 500G ＋ ★×1）" to {
                if (ScenarioPartyHelper.consumeItem(context, "vc_golden_butterfly_flower", "金蝶花", 10)) {
                    state.addCount("vc_stars", 1)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 500 / party.size.coerceAtLeast(1), 0, 0, "〈黄金の盾〉金蝶花10個納品")
                    state.appendSystem("🌼 〈金蝶花〉10個を納品し、500G と ★×1 を獲得しました！（現在★:${state.count("vc_stars", 0)}）", "クエスト達成")
                    onUiUpdated()
                }
            })
        }

        items.add("📜 共通ミッション（北部遠征・治安活動討伐）を受注して即実行する（★×3＋Lv×500G/人）" to {
            val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(2)
            val enc = ViceCityTables.rollEncounter(listOf("魔神", "蛮族", "アンデッド").random(), "strong", party, 0, "キ-C")
            state.setCount("pending_common_mission_reward", avgLv * 500)
            state.setCount("pending_abyss_shards", enc.totalAbyssShardsDrop)
            onRequestBattle(
                ScenarioBattleSpec(
                    battleId = "vc_battle_common_mission",
                    title = "【共通ミッション：旧市街北部遠征】${enc.tableCategory}強敵討伐",
                    monsters = enc.toPairs(),
                    leaderSwordShards = enc.leaderSwordShards
                )
            )
        })

        if (state.count("intro_type", 0) == 2 && ScenarioPartyHelper.countItem(party, "wpn_vc_rotary_saw", "魔動回転ノコギリ") > 0 && !state.flag("beneas_bounty_claimed")) {
            items.add("🏆 【導入2達成報告】ベネアスの〈魔動回転ノコギリ〉を提示して懸賞金20,000Gを受け取る！" to {
                state.setFlag("beneas_bounty_claimed", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 20000 / party.size.coerceAtLeast(1), 0, 25, "“死体収集家”ベネアス抹殺懸賞金(20,000G)")
                state.appendSystem("🏆 ベネアス討伐の証拠を確認！懸賞金【20,000G】（各PCへ分配）と名誉+25点を獲得しました！", "宿敵抹殺認定！")
                onUiUpdated()
            })
        }

        StyledChoiceDialog.Builder(context)
            .setTitle("🛡 冒険者ギルド〈黄金の盾〉（★:${stars}個 / 預金:${bank}G）")
            .setItems(items.map { it.first }.toTypedArray()) { _, idx -> items[idx].second.invoke() }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showGuildBankDialog(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onUiUpdated: () -> Unit
    ) {
        val bank = state.count("guild_bank_deposit", 0)
        val partyGold = ScenarioPartyHelper.totalPartyGold(party)
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        if (bank >= 2000) {
            opts.add("💸 預金から 2,000G を引き出してパーティへ分配（残預金:${bank}G）" to {
                state.addCount("guild_bank_deposit", -2000)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000 / party.size.coerceAtLeast(1), 0, 0, "〈黄金の盾〉預金引出(2,000G)")
                state.appendSystem("🏦 預金から 2,000G を引き出しました（残り預金: ${state.count("guild_bank_deposit", 0)}G）。", "預金引出")
                onUiUpdated()
            })
        }
        if (bank > 0) {
            opts.add("💸 預金全額（${bank}G）を引き出す（カリンの身請け20,000G等に使用可！）" to {
                state.setCount("guild_bank_deposit", 0)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, bank / party.size.coerceAtLeast(1), 0, 0, "〈黄金の盾〉預金全額引出(${bank}G)")
                state.appendSystem("🏦 預金 ${bank}G を全額引き出しました！", "預金全額引出")
                onUiUpdated()
            })
        }
        if (partyGold >= 2000) {
            opts.add("💰 手持ち資金から 2,000G を安全なギルド預金に預ける" to {
                if (ScenarioPartyHelper.payPartyGold(context, 2000, "〈黄金の盾〉への預け入れ")) {
                    val after = state.addCount("guild_bank_deposit", 2000)
                    state.appendSystem("🏦 2,000G を預け入れました（現在預金: ${after}G ※全滅しても奪われません）。", "預金預入")
                    onUiUpdated()
                }
            })
        }
        if (opts.isEmpty()) {
            Toast.makeText(context, "現在預金: ${bank}G（手持ち計: ${partyGold}G）", Toast.LENGTH_SHORT).show()
            return
        }
        StyledChoiceDialog.Builder(context)
            .setTitle("🏦 〈黄金の盾〉預金窓口（残高: ${bank}G）")
            .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
            .setNegativeButton("閉じる", null)
            .show()
    }

    // =========================================================================
    // [A-1] 船着き場 ＆ エンディング1・3（ビスクーネ河南岸帰還）
    // =========================================================================
    private fun showPierFerryDialog(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit,
        onExitToWorldMap: (String) -> Unit
    ) {
        val hasPermit = hasViscuneRiverPermit(context, state)
        val southFare = party.size * 500
        val opts = mutableListOf<Pair<String, () -> Unit>>()

        opts.add("⛵ 西街区[B-1:河港]行きの舟に乗る（1人200G＝計${party.size * 200}G・昼間6〜17時のみ）" to {
            moveToBlock(context, party, state, "FIXED_B", { _, _ -> }, onRequestBattle, onUiUpdated)
        })

        if (hasPermit) {
            opts.add("🌟 〈ビスクーネ渡河許可証〉を提示して南岸へ渡り、ヴァイスシティを脱出する！（1人500G）" to {
                if (!isDaytime(state)) {
                    state.appendSystem("⚠ 渡し舟は6時〜17時の昼間のみ運航しています。宿で朝まで休んでから乗船してください。", "夜間運休")
                    onUiUpdated()
                    return@to
                }
                if (!ScenarioPartyHelper.payPartyGold(context, southFare, "ビスクーネ河南岸への帰還渡し舟")) {
                    state.appendSystem("⚠ 南岸への乗船料（${southFare}G）が足りません。", "資金不足")
                    onUiUpdated()
                    return@to
                }
                if (state.flag("lapyusaris_with_party")) {
                    // エンディング3：古の支配者（チェザーリの追手との決戦分岐 PDF p.85）
                    AlertDialog.Builder(context)
                        .setTitle("👑 エンディング3：古の支配者（南岸の待ち伏せ）")
                        .setMessage("南岸の船着き場に降り立った瞬間、“千年の”チェザーリが差し向けた精鋭部隊が立ち塞がり、『30,000ガメルと引き換えに幼公爵ラピュサリスを引き渡せ』と要求してきました！")
                        .setPositiveButton("⚔ 引き渡しを拒否し、追手を撃破してラピュサリスの自由を守る！（★×5＋30,000G）") { _, _ ->
                            val enc = ViceCityTables.rollEncounter("人族", "strong", party, 1, "キ-A")
                            onRequestBattle(
                                ScenarioBattleSpec(
                                    battleId = "vc_battle_ending3_guards",
                                    title = "【エンディング3決戦】チェザーリ配下の追撃部隊",
                                    monsters = enc.toPairs()
                                )
                            )
                        }
                        .setNeutralButton("💰 30,000Gを受け取ってラピュサリスを引き渡す（モルガナンシン王家戴冠ルート）") { _, _ ->
                            ScenarioPartyHelper.awardPartyGoldAndExp(context, 30000 / party.size.coerceAtLeast(1), 1000, 10, "ラピュサリス引渡報酬(30,000G)")
                            finishViceCityEnding(
                                context, state,
                                title = "エンディング3：古の支配者（ラピュサリス戴冠）",
                                epilogue = "チェザーリはラピュサリスを王として迎え入れ、古き高貴なるエルフの王家『モルガナンシン』が復活しました。30,000Gの報酬を手に、あなたたちは新たな時代の火種が燻る北の地を後にし、南岸サンリオンへと歩み出しました。",
                                destWorldRegionId = "kolgana_sanrion",
                                onUiUpdated = onUiUpdated,
                                onExitToWorldMap = onExitToWorldMap
                            )
                        }
                        .setCancelable(false)
                        .show()
                } else {
                    // エンディング1：さらば、悪徳の都（PDF p.84）
                    val intro = state.count("intro_type", 1)
                    val epilogue = when (intro) {
                        1 -> if (state.flag("karin_redeemed")) {
                            "小高い丘の上でビスクーネ河の向こうに霞む悪徳の都を振り返る。隣では救い出した幼なじみのカリンが穏やかな笑顔であなたの手を握っていた――『ずっと待っていたわ。さあ、私たちの新しい街へ行きましょう！』【導入1：完全達成！】"
                        } else {
                            "ビスクーネ河を渡り悪徳の都から生還を果たした。いつか必ずカリンを連れ戻すことを胸に誓い、まずは南岸サンリオンで傷を癒やすことにした。"
                        }
                        2 -> if (state.flag("beneas_killed")) {
                            "愛する者の仇“死体収集家”ベネアスを討ち果たし、〈魔動回転ノコギリ〉を手に復讐を遂げたあなたは、静かな安らぎとともにビスクーネ河を渡り帰路についた。【導入2：完全達成！】"
                        } else {
                            "まずは生きてビスクーネ河を渡り切った。ベネアスへの復讐を果たすため、力を蓄えていつでもこの街へ戻ることができる。"
                        }
                        else -> "恩師の遺志を継いで悪徳の都を駆け抜けたあなたは、悠然と流れるビスクーネ河を越えて南岸サンリオンの大地を踏みしめた。"
                    }
                    finishViceCityEnding(
                        context, state,
                        title = "エンディング1：さらば、悪徳の都",
                        epilogue = epilogue,
                        destWorldRegionId = "kolgana_sanrion",
                        onUiUpdated = onUiUpdated,
                        onExitToWorldMap = onExitToWorldMap
                    )
                }
            })
        }

        StyledChoiceDialog.Builder(context)
            .setTitle("⛵ 新市街地[A-1] 船着き場")
            .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
            .setNegativeButton("閉じる", null)
            .show()
    }

    // =========================================================================
    // [A-4] モルガナンシン城・黒剣騎士団 ＆ “深雪の”ユイニー
    // =========================================================================
    private fun showBlackSwordKnightsMenu(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onUiUpdated: () -> Unit
    ) {
        if (!state.flag("has_resident_card")) {
            state.appendNpc("城門の黒衣の騎士", "黒剣騎士団", "🛡", "#94A3B8", "「〈ヴァイスシティ住民証〉を持たぬ余所者は詰め所へ通せん。まずは〈黄金の盾〉で住民証を発行してもらえ。」")
            onUiUpdated()
            return
        }
        val contrib = state.count("knight_contrib", 0)
        val flowers = ScenarioPartyHelper.countItem(party, "vc_golden_butterfly_flower", "金蝶花")
        val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")

        val opts = mutableListOf<Pair<String, () -> Unit>>()
        if (flowers >= 10) {
            opts.add("🌼 クエスト①：〈金蝶花〉10個を納品（貢献度+1点 ＆ ★×1）" to {
                if (ScenarioPartyHelper.consumeItem(context, "vc_golden_butterfly_flower", "金蝶花", 10)) {
                    val c = state.addCount("knight_contrib", 1)
                    state.addCount("vc_stars", 1)
                    state.appendSystem("🌼 黒剣騎士団へ〈金蝶花〉10個を納品！貢献度 +1（計${c}点）＆ ★×1 を獲得！", "騎士団貢献")
                    onUiUpdated()
                }
            })
        }
        if (shards >= 10) {
            opts.add("✨ クエスト②：〈剣のかけら〉10個を納品（貢献度+2点 ＆ ★×1）" to {
                if (ScenarioPartyHelper.consumeItem(context, "gear_dx_sword_shard", "剣のかけら", 10)) {
                    val c = state.addCount("knight_contrib", 2)
                    state.addCount("vc_stars", 1)
                    state.appendSystem("✨ 〈剣のかけら〉10個を納品！貢献度 +2（計${c}点）＆ ★×1 を獲得！", "騎士団貢献")
                    onUiUpdated()
                }
            })
        }
        opts.add("💰 クエスト③：活動資金 5,000G を献納する（貢献度+3点 ＆ ★×1）" to {
            if (ScenarioPartyHelper.payPartyGold(context, 5000, "黒剣騎士団への活動資金献納")) {
                val c = state.addCount("knight_contrib", 3)
                state.addCount("vc_stars", 1)
                state.appendSystem("💰 5,000Gを献納し、黒剣騎士団貢献度 +3（計${c}点）＆ ★×1 を獲得！", "騎士団貢献")
                onUiUpdated()
            } else state.appendSystem("⚠ 5,000Gが不足しています。", "資金不足")
        })
        if (state.flag("walter_killed") && !state.flag("walter_reported_knights")) {
            opts.add("🏆 クエスト④：“麻薬王”ワルター抹殺を報告（貢献度+15点 ＆ ★×4）" to {
                state.setFlag("walter_reported_knights", true)
                val c = state.addCount("knight_contrib", 15)
                state.addCount("vc_stars", 4)
                state.appendSystem("🏆 ワルター抹殺の功績により貢献度 +15（計${c}点）＆ ★×4 を獲得！", "大功績")
                onUiUpdated()
            })
        }
        if (state.flag("naguzabara_defeated") && !state.flag("naguzabara_reported_knights")) {
            opts.add("🏆 クエスト⑤：“紅霧の”ナグーザーバラ討伐を報告（貢献度+20点 ＆ ★×5）" to {
                state.setFlag("naguzabara_reported_knights", true)
                val c = state.addCount("knight_contrib", 20)
                state.addCount("vc_stars", 5)
                state.appendSystem("🏆 ナグーザーバラ討伐により貢献度 +20（計${c}点）＆ ★×5 を獲得！", "最大功績")
                onUiUpdated()
            })
        }

        // 報奨交換（各10点）
        if (contrib >= 10 && !state.flag("has_castle_pass")) {
            opts.add("🗝 報奨①（貢献10点消費）：〈モルガナンシン城の通行証〉取得（北門からカ-Fへ直通！）" to {
                state.addCount("knight_contrib", -10)
                state.setFlag("has_castle_pass", true)
                state.unlockedDoors.add("vc_north_gate")
                ScenarioPartyHelper.grantItem(context, "vc_castle_pass", "モルガナンシン城の通行証", "gear", "通行証", 0, 1)
                state.appendSystem("🗝 〈モルガナンシン城の通行証〉[◆4] を授与され、北門（カ-F直通ルート）が開通しました！", "北門開通")
                onUiUpdated()
            })
        }
        if (contrib >= 10 && !state.flag("has_black_sword_key")) {
            opts.add("🔑 報奨②（貢献10点消費）：〈黒剣の鍵〉取得（【65:黒鉄城】の魔動機大扉を自動解錠！）" to {
                state.addCount("knight_contrib", -10)
                state.setFlag("has_black_sword_key", true)
                ScenarioPartyHelper.grantItem(context, "vc_black_sword_key", "黒剣の鍵", "gear", "鍵", 0, 1)
                state.appendSystem("🔑 〈黒剣の鍵〉[♣24] を授与されました！【65:黒鉄城】のベネアスが潜む大広間へ無条件で突入できます！", "黒剣の鍵入手")
                onUiUpdated()
            })
        }
        if (contrib >= 10 && !state.flag("yuinie_audience_unlocked")) {
            opts.add("❄️ 報奨③（貢献10点消費）：“深雪の”ユイニー団長との謁見許可を得る" to {
                state.addCount("knight_contrib", -10)
                state.setFlag("yuinie_audience_unlocked", true)
                state.appendSystem("❄️ “深雪の”ユイニー団長との謁見が許可されました！", "謁見解禁")
                onUiUpdated()
            })
        }

        StyledChoiceDialog.Builder(context)
            .setTitle("⚔ 黒剣騎士団詰め所（副団長クエリア ／ 現在貢献度:${contrib}点）")
            .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showYuinieAudienceDialog(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        if (!state.flag("mission14_cleared")) {
            val blk65 = placeSpecificParagraphIfNeeded(state, 65)
            state.appendNpc(
                "“深雪の”ユイニー", "黒剣騎士団長・4人の実力者（エルフ女・117歳）", "❄️", "#38BDF8",
                "「よくぞ参られました" + (if (state.flag("met_yuni_street")) "……街角では『ユーニ』として助けられましたね、ふふ" else "") +
                    "。実は今、我が騎士団の一部隊が【65：黒鉄城】（$blk65）で魔神の大群に包囲され孤立しています！本隊を率いて救援へ向かうまでの間、先行して魔神の総攻撃を食い止めていただけませんか？報酬は【1人10,000ガメル】をお約束します！」"
            )
            AlertDialog.Builder(context)
                .setTitle("❄️ ミッション14：黒鉄城の救援（報酬 10,000G/人 ＋ ★×4）")
                .setMessage("ユイニー団長の要請を受け、直ちに【65：黒鉄城】へ急行して包囲魔神群の総攻撃を迎え撃ちますか？")
                .setPositiveButton("⚔ 引き受けて黒鉄城救援戦に出撃する！") { _, _ ->
                    val enc = ViceCityTables.rollEncounter("魔神", "boss", party, 0, "キ-E")
                    state.setCount("pending_abyss_shards", enc.totalAbyssShardsDrop)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_mission14_rescue",
                            title = "【ミッション14：黒鉄城救援】包囲魔神ボス総攻撃",
                            monsters = enc.toPairs(),
                            leaderSwordShards = enc.leaderSwordShards
                        )
                    )
                }
                .setNegativeButton("準備してから向かう", null)
                .show()
        } else {
            val blk66 = placeSpecificParagraphIfNeeded(state, 66)
            state.setFlag("has_yuinie_letter", true)
            ViceCityFellowsCatalog.recruitFellow(context, ViceCityFellowsCatalog.EVENT_FELLOWS.first { it.id == "vc_fellow_yuni" })
            state.appendNpc(
                "“深雪の”ユイニー", "黒剣騎士団長", "❄️", "#38BDF8",
                "「多くの騎士を救ってくださったあなたたちに、もう一つだけ極秘のお願いがあります……。\n" +
                    "【66：茨の館】（$blk66）にいる執事エドワード・ラトリッジにこの〈ユイニーの手紙〉を渡し、彼が匿っている『さる御方（幼公爵ラピュサリス）』を街の外へ逃がす手助けをしていただきたいのです！」"
            )
            state.appendSystem("✉️ 〈ユイニーの手紙〉[♥11] を受け取り、さらに『ユーニ（Lv.6 魔神化神官剣士フェロー）』が同行協力してくれるようになりました！", "極秘依頼＆同行")
        }
        onUiUpdated()
    }

    // =========================================================================
    // [B-2] 西街区・チェザーリ邸（PDF p.28-29）
    // =========================================================================
    private fun showCesareManorMenu(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        val opts = mutableListOf<Pair<String, () -> Unit>>()

        if (state.flag("has_resident_card") && !hasViscuneRiverPermit(context, state)) {
            opts.add("🛂 衛兵窓口で〈ビスクーネ渡河許可証〉を購入発行する（手数料 3,000G）" to {
                if (ScenarioPartyHelper.payPartyGold(context, 3000, "チェザーリ邸での〈ビスクーネ渡河許可証〉発行手数料")) {
                    state.setFlag("has_viscune_permit", true)
                    ScenarioPartyHelper.grantItem(context, "vc_viscune_permit", "ビスクーネ渡河許可証", "gear", "通行証", 0, 1)
                    state.appendSystem("🛂 3,000Gを支払い、〈ビスクーネ渡河許可証〉[♠5] を入手しました！", "渡河許可証入手")
                } else state.appendSystem("⚠ 3,000Gが足りません。", "資金不足")
                onUiUpdated()
            })
        }

        if (state.flag("liberated_fixed_c") || state.flag("knows_karin_at_cesare")) {
            opts.add("🍷 “千年の”チェザーリと面会する（封鎖街区報奨・カリン身請け・王家復興ミッション）" to {
                if (state.flag("liberated_fixed_c") && !state.flag("cesare_paid_liberation")) {
                    state.setFlag("cesare_paid_liberation", true)
                    state.addCount("vc_stars", 1)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 5000 / party.size.coerceAtLeast(1), 0, 0, "チェザーリからの封鎖街区解放報奨(5,000G)")
                    state.appendSystem("💰 封鎖街区解放の報奨としてチェザーリから 5,000G と ★×1 を受け取りました！", "報奨獲得")
                }
                state.appendNpc(
                    "“千年の”チェザーリ", "西街区河港の支配者・4人の実力者（エルフ男）", "🍷", "#A78BFA",
                    "「ふむ、見どころのある冒険者だ。" +
                        (if (state.count("intro_type", 0) == 1) "お前が捜しているカリンなら私の館で密偵として働いているぞ。20,000ガメル支払えば身請けを認めよう。" else "") +
                        "私の配下として働けば、常夜紅城への使者（1人2,000G）や水没宮殿大祭の護衛（1人15,000G）を任せよう。」"
                )
                onUiUpdated()
            })
        } else {
            state.appendGm("門前の武装兵に『何の功績も紹介状もない者はチェザーリ様にお通しできん。まずは【固定C：封鎖街区】の魔神を討伐して実力を示せ』と告げられました。")
        }

        if (state.count("intro_type", 0) == 1 && !state.flag("karin_redeemed")) {
            opts.add("🌸 チェザーリに 20,000G を支払い、幼なじみ『カリン』を身請けして解放する！" to {
                if (ScenarioPartyHelper.payPartyGold(context, 20000, "チェザーリ邸でカリンの身請け金支払い")) {
                    state.setFlag("karin_redeemed", true)
                    ViceCityFellowsCatalog.recruitFellow(context, ViceCityFellowsCatalog.EVENT_FELLOWS.first { it.id == "vc_fellow_karin" })
                    state.appendNpc(
                        "カリン", "再会した幼なじみ（フェンサーLv5）", "🌸", "#F472B6",
                        "「……本当に私を迎えに来てくれたのね。ありがとう……！これからは私も剣を執ってあなたと一緒に戦うわ。〈ビスクーネ渡河許可証〉を手に入れて、一緒にこの街を出ましょう！」"
                    )
                    state.appendSystem("🌸 カリンの身請け[♣2]完了！『カリン（Lv.5 フェンサー/スカウト）』がイベントフェローとして同行加入しました！渡河許可証または転移装置で街を出れば導入1完全クリアです！", "カリン合流！")
                } else {
                    state.appendSystem("⚠ 手持ち資金が 20,000G に足りません（導入1開始時の〈黄金の盾〉預金20,000Gを引き出すか、ミッション報酬を貯めてください）！", "資金不足")
                }
                onUiUpdated()
            })
        }

        if (!state.flag("mission19_cleared") && (state.flag("liberated_fixed_c") || state.flag("knows_karin_at_cesare"))) {
            opts.add("📜 ミッション19『チェザーリの使い』（カリン同行で常夜紅城の闘技場ボス戦・報酬2,000G/人＋★×3）" to {
                val blk41 = placeSpecificParagraphIfNeeded(state, 41)
                ViceCityFellowsCatalog.recruitFellow(context, ViceCityFellowsCatalog.EVENT_FELLOWS.first { it.id == "vc_fellow_karin" })
                val enc = ViceCityTables.rollEncounter("幻獣", "boss", party, 1, blk41 ?: "オ-B")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_mission19_envoy",
                        title = "【ミッション19：常夜紅城地下格闘場】カリン同行・余興幻獣ボス戦",
                        monsters = enc.toPairs(),
                        leaderSwordShards = party.maxOfOrNull { it.adventurerLevel() } ?: 4
                    )
                )
            })
        }

        if (opts.isNotEmpty()) {
            StyledChoiceDialog.Builder(context)
                .setTitle("🏛 西街区[B-2] チェザーリ邸")
                .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                .setNegativeButton("閉じる", null)
                .show()
        } else {
            onUiUpdated()
        }
    }

    // =========================================================================
    // 旧市街 36パラグラフ（11〜66）個別アクション処理
    // =========================================================================
    private fun handleParagraphSpecificAction(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit,
        onExitToWorldMap: (String) -> Unit
    ) {
        val dcA = ViceCityTables.targetDc("A", party)
        val dcB = ViceCityTables.targetDc("B", party)
        val dcC = ViceCityTables.targetDc("C", party)

        when (choice.id) {
            "p11_stay_basement" -> {
                onRequestCheck(ActionCheckSpec("p11_danger", "地下室就寝中の危険感知", CheckSkillKind.DANGER_SENSE_NATURE, CheckExecutionMode.PARTY_ANY_ONE, dcB)) { res ->
                    state.appendSystem(res.formatChipText(), "危険感知")
                    val enc = ViceCityTables.rollEncounter("蛮族", "normal", party, 0, state.currentRoomId)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_p11_basement",
                            title = "【11:ドワーフの火祭り亭地下室】ボルグハイランダー襲撃",
                            monsters = listOf("mon_蛮族_lv4_ボルグハイランダー" to 1) + enc.toPairs(),
                            leaderSwordShards = 4,
                            enemyAmbush = !res.overallSuccess
                        )
                    )
                }
            }

            "p12_talk_matthew" -> {
                state.appendNpc(
                    "“大船長”マシュー・オーグリッド", "ビスクーネ船乗り組合長老（96歳）", "⚓", "#38BDF8",
                    "「わしらが管理する渡し舟の許可証が欲しいのかい？なら【固定C：封鎖街区の魔神討伐】と【14：運河に架かる橋のカルヴェルトウォーム討伐】の2つを片付けてくれ。組合員と認めて〈ビスクーネ渡河許可証〉を無料で発行してやろう！」"
                )
                placeSpecificParagraphIfNeeded(state, 14)
                if (state.flag("liberated_fixed_c") && state.flag("p14_worm_defeated") && !state.flag("matthew_permit_issued")) {
                    state.setFlag("matthew_permit_issued", true)
                    state.setFlag("has_viscune_permit", true)
                    state.addCount("vc_stars", 6)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 7500 / party.size.coerceAtLeast(1), 0, 0, "船乗りの家2大クエスト達成報酬(7,500G)")
                    ScenarioPartyHelper.grantItem(context, "vc_viscune_permit", "ビスクーネ渡河許可証", "gear", "通行証", 0, 1)
                    state.appendSystem("🛂 2大討伐達成によりマシューから報酬 7,500G、★×6、そして〈ビスクーネ渡河許可証〉[♠5] が授与されました！", "組合公認許可証！")
                }
                onUiUpdated()
            }

            "p12_night_basement" -> {
                onRequestCheck(ActionCheckSpec("p12_lock", "船乗りの家・夜間玄関解錠", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, dcC)) { res ->
                    state.appendSystem(res.formatChipText(), "解除判定")
                    if (res.overallSuccess) {
                        state.setFlag("p12_secret_seen", true)
                        state.setFlag("viscune_cult_member", true)
                        state.addCount("vc_stars", 2)
                        placeSpecificParagraphIfNeeded(state, 16)
                        placeSpecificParagraphIfNeeded(state, 52)
                        state.appendGm("地下室で老船乗りたちが“水底に微睡む神”ビスクーネへ祈る秘密儀式を目撃しました！マシューから〈ビスクーネの護符〉[♠9] を託され、【52：黒メノウ小路】にいる4大実力者“傷痕の”テレサの隠れ家と【16：水没宮殿】の聖地への道が開かれました！（★×2）")
                    }
                    onUiUpdated()
                }
            }

            "p13_explore_temple" -> {
                val zareyCnt = (party.size - 1).coerceAtLeast(1)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p13_temple",
                        title = "【13:始祖神の大神殿地下室】守護魔動機ブルドルン＆ザーレィ戦",
                        monsters = listOf("mon_魔動機_lv4_ブルドルン" to 1, "mon_魔動機_lv3_ザーレィ" to zareyCnt),
                        leaderSwordShards = 4
                    )
                )
            }

            "p14_fight_worm" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p14_worm",
                        title = "【14:運河に架かる橋】2段階魔神化カルヴェルトウォーム戦",
                        monsters = listOf("mon_動物_lv6_カルヴェルトウォーム" to 1),
                        leaderSwordShards = 6
                    )
                )
            }

            "p15_explore_teastreet" -> {
                advanceViceHours(context, state, 1)
                onRequestCheck(ActionCheckSpec("p15_search", "茶会通りの探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, dcB)) { res ->
                    state.appendSystem(res.formatChipText(), "探索判定")
                    if (res.overallSuccess) {
                        val loot = ViceCityTables.rollStandardLoot()
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, loot.sellPrice / party.size.coerceAtLeast(1), 0, 0, "茶会通り獲得物(${loot.name})")
                        state.appendSystem("💎 『${loot.name}』（${loot.sellPrice}G相当）を入手しました！", "獲得物")
                        if (res.highestTotal >= dcC && !state.flag("found_robin_ghost")) {
                            state.setFlag("found_robin_ghost", true)
                            state.setFlag("has_robin_gift", true)
                            state.addCount("vc_stars", 2)
                            val sp = ViceCityTables.rollSpecialLoot()
                            ScenarioPartyHelper.grantItem(context, sp.itemId, sp.name, sp.kind, sp.subCat, sp.price, 1)
                            state.appendGm("【目標値C突破：幽霊屋敷を発見！】無傷の隠し部屋で8歳の少年ロビンの幽霊と出会い、オッドアイの姉“傷痕の”テレサへの誕生日プレゼント〈ロビンからの贈り物〉[♣30] と特殊獲得物〈${sp.name}〉を託されました！（★×2、テレサに渡せば謝礼10,000G！）")
                        }
                    }
                    onUiUpdated()
                }
            }

            // 《トランプの迷宮》突入（16:水没宮殿 / 55:迷宮小路）
            "p16_enter_card_maze" -> {
                startCardLabyrinth(state, "sunken_palace", "【16:水没宮殿】第3〜第4階層《トランプの迷宮》（絵札J/Q/Kを3枚集めて脱出）")
                onUiUpdated()
            }
            "p55_enter_alley_maze" -> {
                startCardLabyrinth(state, "labyrinth_alley", "【55:迷宮小路】《トランプの迷宮》（手札合計22以上またはAで脱出）")
                onUiUpdated()
            }

            "p21_ring_bell", "p21_yourelhe_hub" -> {
                state.setFlag("p21_met_yourelhe", true)
                placeSpecificParagraphIfNeeded(state, 53)
                placeSpecificParagraphIfNeeded(state, 61)
                placeSpecificParagraphIfNeeded(state, 62)
                placeSpecificParagraphIfNeeded(state, 64)
                placeSpecificParagraphIfNeeded(state, 65)
                state.appendNpc(
                    "“奈落憑き”ヨウレルヘ", "“奈落の魔域”研究家（エルフ男・150歳）", "🔭", "#38BDF8",
                    "「魔域の出現予測に協力してくれるのかい？ありがたい！僕も銃（テンペスト）を持ってフェローとして同行しよう。\n" +
                        "【64：人形屋敷】にあるネイサン・レイの〈魔域研究資料〉を持ち帰り、【65：黒鉄城】の城閣に〈魔域観測機〉を設置してくれれば、26日朝6時に出現する“奈落の魔域”を攻略できる（達成報酬30,000G＋★×7）！」"
                )
                if (!state.flag("yourelhe_joined")) {
                    state.setFlag("yourelhe_joined", true)
                    state.setFlag("has_abyss_detector", true)
                    ScenarioPartyHelper.grantItem(context, "vc_abyss_detector", "魔域観測機", "gear", "魔動機", 0, 1)
                    ViceCityFellowsCatalog.recruitFellow(context, ViceCityFellowsCatalog.EVENT_FELLOWS.first { it.id == "vc_fellow_yourelhe" })
                    state.appendSystem("🤝 『“奈落憑き”ヨウレルヘ（Lv.6 マギテック銃士フェロー）』が同行加入し、〈魔域観測機〉[◆15] を受け取りました！", "フェロー加入")
                }
                onUiUpdated()
            }
            "p21_force_yard" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p21_shazarey",
                        title = "【21:奇怪な家の庭】警備魔動機シャザーレィ×5体戦",
                        monsters = listOf("mon_魔動機_lv5_シャザーレィ" to 5)
                    )
                )
            }

            "p22_colossus_explore" -> {
                placeSpecificParagraphIfNeeded(state, 31)
                placeSpecificParagraphIfNeeded(state, 44)
                onRequestCheck(ActionCheckSpec("p22_colossus_search", "巨兵コロッサス8部位探索＆賢神像9メダルパズル", CheckSkillKind.LITERATURE_SEARCH, CheckExecutionMode.PARTY_ANY_ONE, dcB)) { res ->
                    advanceViceHours(context, state, 2)
                    state.appendSystem(res.formatChipText(), "コロッサス探索")
                    if (res.overallSuccess && !state.flag("colossus_cleared")) {
                        state.setFlag("colossus_cleared", true)
                        state.addCount("vc_stars", 5)
                        ScenarioPartyHelper.grantItem(context, "vc_encyclopedia_demons", "エンサイクロペディア・オブ・デモンズ", "skill_item", "書物", 7000, 1)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, (3000 + party.size * 1000) / party.size.coerceAtLeast(1), 0, 0, "コロッサス地図作製＆マルカ依頼達成")
                        state.appendGm("【賢神像のパズル解明（○:乙女・騎士・少年 ／ ◇:炎・剣・稲妻 ／ △:槍・風・杖）！】水槽の滝が干上がって第8部位《頭部：秘密の書庫》へ到達し、魔神生態図鑑〈エンサイクロペディア・オブ・デモンズ〉（7,000G相当）と〈魔域研究資料〉[◆10]、そして地図報酬＆★×5を獲得しました！")
                    } else {
                        state.appendGm("コロッサス内部の構造を記録しました（再調査で頭部書庫のパズルに挑めます）。")
                    }
                    onUiUpdated()
                }
            }

            "p23_market_hub" -> {
                val opts = arrayOf(
                    "🗣 カリンの消息を聞き込む（導入1・ミッション01進行）",
                    "🍲 食堂〈山月亭〉で名物『魚の薬膳料理』（1人10G）を食べる（食事済＋MP 1d半分回復）",
                    "🎪 自由市場の価格変動露店（2d価格判定）で買い物をする"
                )
                StyledChoiceDialog.Builder(context)
                    .setTitle("🎪 【23：自由市場】")
                    .setItems(opts) { _, idx ->
                        when (idx) {
                            0 -> promptInformationGathering(context, party, state, "自由市場でのカリンの消息", "B") { ok, _ ->
                                if (ok) {
                                    val blk34 = placeSpecificParagraphIfNeeded(state, 34)
                                    state.appendNpc("近所の住民ノーラ", "自由市場の女性", "👩", "#38BDF8", "「カリンちゃんなら以前【34：酒場〈死にたがりの亡者亭〉】（$blk34）で働いていたわ！店主のトトニーさんに聞いてみて！」")
                                }
                                onUiUpdated()
                            }
                            1 -> {
                                val cost = party.size * 10
                                if (ScenarioPartyHelper.payPartyGold(context, cost, "食堂〈山月亭〉魚の薬膳料理")) {
                                    advanceViceHours(context, state, 1)
                                    state.setFlag("ate_meal_today", true)
                                    state.setCount("hunger_penalty", 0)
                                    val mpHeal = (Random.nextInt(1, 7) + 1) / 2
                                    party.forEach { pc ->
                                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                                        state.pcStatuses[pc.id] = cur.copy(currentMp = (cur.currentMp + mpHeal).coerceAtMost(cur.maxMp))
                                    }
                                    state.appendSystem("🍲 店主アイザック自慢の『魚の薬膳料理』を食べ、空腹が癒えて全員のMPが +${mpHeal}点 回復しました！", "山月亭")
                                }
                                onUiUpdated()
                            }
                            else -> {
                                val firstId = party.firstOrNull()?.id ?: ""
                                context.startActivity(
                                    Intent(context, ShopActivity::class.java)
                                        .putExtra(ShopActivity.EXTRA_CHAR_ID, firstId)
                                        .putExtra(ShopActivity.EXTRA_REGION_ID, "kolgana_vice_city")
                                )
                            }
                        }
                    }.show()
            }

            "p24_rescue_lilya" -> {
                val enc = ViceCityTables.rollEncounter("蛮族", "strong", party, 1, state.currentRoomId)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p24_lilya",
                        title = "【24:処刑台公園】新米少女リーリャ救出戦",
                        monsters = enc.toPairs()
                    )
                )
            }
            "p24_search_corpses" -> {
                onRequestCheck(ActionCheckSpec("p24_corpse", "処刑台公園の調査", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, dcB)) { res ->
                    state.appendSystem(res.formatChipText(), "探索判定")
                    if (res.overallSuccess) {
                        state.setFlag("found_elf_corpse_m10", true)
                        state.appendGm("処刑台から無傷に近いエルフ冒険者の遺体を発見しました！（奴隷商ウルドのミッション10達成報告で1人3,000G＆カリンの行方開放！）")
                    }
                    onUiUpdated()
                }
            }

            "p25_triumph_arch" -> {
                onRequestCheck(ActionCheckSpec("p25_lock", "凱旋門柱の金属扉解錠", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, dcA)) { res ->
                    state.appendSystem(res.formatChipText(), "解除判定")
                    if (res.overallSuccess) {
                        val enc = ViceCityTables.rollEncounter("アンデッド", "normal", party, 0, state.currentRoomId)
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "vc_battle_p25_arch",
                                title = "【25:凱旋門上層神殿跡】徘徊アンデッド掃討戦",
                                monsters = enc.toPairs()
                            )
                        )
                    }
                    onUiUpdated()
                }
            }
            "p25_talk_sophie" -> {
                state.appendNpc(
                    "“暗夜公主”ゾフィー", "凱旋通り・娼婦組合長（エルフ女・167歳）", "🦋", "#C084FC",
                    "「時計塔屋敷のミニーを〈死にたがりの亡者亭〉の女給に抜きたいんだって？いいよ、代わりに夜に暴れる迷惑客のレッサーオーガを片付けておくれ！」"
                )
                val enc = ViceCityTables.rollEncounter("蛮族", "normal", party, 0, state.currentRoomId)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p25_minnie",
                        title = "【ミッション11：凱旋通り】迷惑客レッサーオーガ戦",
                        monsters = listOf("mon_蛮族_lv4_レッサーオーガ" to 1) + enc.toPairs(),
                        leaderSwordShards = 4
                    )
                )
            }

            "p26_harvest_flowers" -> {
                advanceViceHours(context, state, 1)
                onRequestCheck(ActionCheckSpec("p26_flower", "金蝶花の野原での採集", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, dcB)) { res ->
                    state.appendSystem(res.formatChipText(), "自然観察")
                    val qty = if (res.overallSuccess) (Random.nextInt(1, 7) + Random.nextInt(1, 7)) else 3
                    ScenarioPartyHelper.grantItem(context, "vc_golden_butterfly_flower", "金蝶花", "potion", "薬草", 100, qty)
                    val tot = ScenarioPartyHelper.countItem(ScenarioPartyHelper.loadActiveParty(context), "vc_golden_butterfly_flower", "金蝶花")
                    state.appendSystem("🌼 〈金蝶花〉×${qty}個 を採集しました！（現在合計: ${tot}個）", "薬草採集")
                    onUiUpdated()
                }
            }
            "p26_edgar_cabin" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p26_edgar",
                        title = "【26:恐ろしの森の小屋】狂信者エドガー戦",
                        monsters = listOf("mon_人族_lv5_腕利きの傭兵" to 1)
                    )
                )
            }

            "p31_silver_alliance" -> {
                state.appendNpc(
                    "“聖銀の盟主”イオニス・ラーデン", "仕事仲介組織・聖銀同盟代表（39歳）", "⚖", "#94A3B8",
                    "「届け物から蛮族幹部の討伐まで、達成すればキャッシュと★を弾むぜ！」"
                )
                var paid = 0
                if (state.flag("arch_undead_cleared") && !state.flag("ionis_q3")) { state.setFlag("ionis_q3", true); paid += 5000; state.addCount("vc_stars", 2) }
                if (state.flag("panjagaja_killed") && !state.flag("ionis_q4")) { state.setFlag("ionis_q4", true); paid += 10000; state.addCount("vc_stars", 3) }
                if (state.flag("helyukukka_killed") && !state.flag("ionis_q5")) { state.setFlag("ionis_q5", true); paid += 10000; state.addCount("vc_stars", 3) }
                if (state.flag("griffon_bridge_killed") && !state.flag("ionis_q6")) { state.setFlag("ionis_q6", true); paid += 20000; state.addCount("vc_stars", 4) }
                if (paid > 0) {
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, paid / party.size.coerceAtLeast(1), 0, 0, "聖銀同盟討伐クエスト報酬精算(${paid}G)")
                    state.appendSystem("💰 イオニスから達成済み討伐クエスト報酬【計 ${paid}G】を受け取りました！", "聖銀同盟精算")
                } else {
                    placeSpecificParagraphIfNeeded(state, 22)
                    placeSpecificParagraphIfNeeded(state, 25)
                    placeSpecificParagraphIfNeeded(state, 51)
                    placeSpecificParagraphIfNeeded(state, 53)
                    placeSpecificParagraphIfNeeded(state, 61)
                    state.appendSystem("📜 聖銀同盟の討伐目標（【25:凱旋通り】【51:浮遊岩】【53:大運河橋】【61:魔神窟】）がマップに記されました！達成後に報告すると計45,000Gを獲得できます！", "標的開示")
                }
                onUiUpdated()
            }

            "p32_slum_emmy" -> {
                placeSpecificParagraphIfNeeded(state, 26)
                val flowers = ScenarioPartyHelper.countItem(party, "vc_golden_butterfly_flower", "金蝶花")
                if (flowers >= 10 && !state.flag("emmy_cured")) {
                    ScenarioPartyHelper.consumeItem(context, "vc_golden_butterfly_flower", "金蝶花", 10)
                    state.setFlag("emmy_cured", true)
                    state.setFlag("orphan_whistle", true)
                    state.addCount("vc_stars", 3)
                    state.appendNpc(
                        "クロード＆神官ゼシカ", "流民街の孤児リーダーとハルーラ神官", "🙏", "#34D399",
                        "「ありがとう……！〈金蝶花〉の薬でエミーの熱が下がったぞ！礼に俺たち孤児仲間の『連絡口笛』を教えるぜ。街中で情報を集めるときに吹けば必ず力になる！」"
                    )
                    state.appendSystem("🌟 ミッション09『エミーを救え』達成！★×3 と 孤児の口笛［情報収集判定に常時+2］を獲得しました！", "人命救助達成")
                } else if (!state.flag("emmy_cured")) {
                    state.appendNpc("クロード", "流民街の孤児リーダー（リカント・13歳）", "🐾", "#F59E0B", "「妹のエミーを助けるには【26：恐ろしの森】に咲く〈金蝶花〉が10個必要なんだ（現在所持:${flowers}個）。頼む、13日目までに力を貸してくれ！」")
                }
                onUiUpdated()
            }

            "p33_stone_city" -> {
                val immune = party.all { pc ->
                    pc.accessories.any { it.name.contains("始祖神殿の首飾り") || it.name.contains("アンチドーテリング") } ||
                        pc.ownedInventory.any { it.quantity > 0 && (it.itemId in setOf("vc_ancestral_necklace", "vc_antidote_ring")) }
                }
                val anyProtect = party.any { pc ->
                    pc.ownedInventory.any { it.quantity > 0 && (it.itemId in setOf("vc_ancestral_necklace", "vc_antidote_ring")) }
                }
                if (!immune && !anyProtect) {
                    state.appendSystem("⚠ 石の街の白霧は目標値20の猛烈な石化毒です！【13:始祖神の大神殿跡】の〈始祖神殿の首飾り〉または【36:時計塔屋敷】ティエラのお使い報酬〈アンチドーテリング〉を手に入れてから最深部へ進むと安全です。", "石化毒警告")
                }
                onRequestCheck(ActionCheckSpec("p33_tricia", "石の街最深部・トリシアの石像捜索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, dcB)) { res ->
                    advanceViceHours(context, state, 2)
                    state.appendSystem(res.formatChipText(), "トリシア捜索")
                    if (res.overallSuccess) {
                        state.setFlag("tricia_rescued", true)
                        state.addCount("vc_stars", 4)
                        placeSpecificParagraphIfNeeded(state, 65)
                        state.appendNpc(
                            "トリシア", "石化から回復したリカントの協力者（19歳）", "🐺", "#34D399",
                            "「助かったわ、その〈竜牙の割り符〉……間違いなく味方ね！“死体収集家”ベネアス・ディケットは【65：黒鉄城】の大広間に潜んでいるわ。ただし奥の大扉を開けるにはモルガナンシン城の黒剣騎士団が持つ〈黒剣の鍵〉が必要よ！」"
                        )
                        state.appendSystem("🌟 ミッション12『トリシアの救出』達成（★×4）！宿敵ベネアスの潜伏先【65：黒鉄城】と〈黒剣の鍵〉の手掛かりが判明しました！", "重要手掛かり！")
                    }
                    onUiUpdated()
                }
            }

            "p34_tavern_enter" -> {
                if (!state.flag("p34_brawl_resolved")) {
                    state.setFlag("p34_brawl_resolved", true)
                    val enc = ViceCityTables.rollEncounter("蛮族", "strong", party, 0, state.currentRoomId)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_p34_brawl",
                            title = "【34:死にたがりの亡者亭】店内乱闘・蛮族撃退戦",
                            monsters = enc.toPairs()
                        )
                    )
                } else {
                    placeSpecificParagraphIfNeeded(state, 36)
                    placeSpecificParagraphIfNeeded(state, 56)
                    if (state.flag("minnie_became_waitress")) {
                        placeSpecificParagraphIfNeeded(state, 42)
                        state.setFlag("knows_karin_at_uld", true)
                        state.appendNpc(
                            "店主トトニー", "〈死にたがりの亡者亭〉主人", "🍺", "#F59E0B",
                            "「ミニーを新しい女給に連れてきてくれて本当に助かったぜ！約束通り教えよう――カリンは親の借金のカタに【42：奴隷商】の“監守長”ウルドに売られたんだ。ウルドに会うには〈黄金の盾〉で〈ヴァイスシティ住民証〉を作っていくんだぞ！」"
                        )
                    } else {
                        state.appendNpc(
                            "店主トトニー", "〈死にたがりの亡者亭〉主人", "🍺", "#F59E0B",
                            "「女給のアンジェラが結婚退職しちまうんだ。誰かいい女給候補（【36：時計塔屋敷】のミニーや【44：鍋底】のキーラ）を紹介してくれたら1人1,000G払うし、カリンやトリシアのことも洗いざらい話すぜ！」"
                        )
                    }
                    onUiUpdated()
                }
            }

            "p35_minefield" -> {
                if (ScenarioPartyHelper.payPartyGold(context, 250, "古戦場・機雷原の簡易地図購入")) {
                    advanceViceHours(context, state, 1)
                    state.addCount("vc_stars", 1)
                    state.appendSystem("💣 地図屋リライラ＆チャーリーから当日の安全ルート地図（250G）を購入し、浮遊魔動機雷原を無傷で突破しました！（★×1）", "機雷原突破")
                } else {
                    state.appendSystem("⚠ 地図代250Gが足りません。", "資金不足")
                }
                onUiUpdated()
            }

            "p36_clocktower_hub" -> {
                val opts = arrayOf(
                    "⚡ 管理人“元雷帝”ティエラの依頼：夜間の通り魔（ボルグ＆グレムリン）討伐（1,500G/人＋★×3）",
                    "💍 ティエラのお使い：1号室マーシアの手紙を【63:魔女の占いの店】へ届けて〈アンチドーテリング〉獲得",
                    "🍵 1号室エルフのマーシアのお茶菓子で休憩（1日1回 HP1割・MP2割回復）",
                    "🧪 3号室タビットのサイモンから実験薬（19号全快薬など）を受け取って試す（報酬2,000G＋★×1）",
                    "👩 2号室ミニーを〈死にたがりの亡者亭〉の新女給にスカウトする（【25:凱旋通り】へ）"
                )
                StyledChoiceDialog.Builder(context)
                    .setTitle("🕰 【36：時計塔屋敷】")
                    .setItems(opts) { _, idx ->
                        when (idx) {
                            0 -> {
                                val gobCnt = ceil(party.size / 2.0).toInt().coerceAtLeast(1)
                                onRequestBattle(
                                    ScenarioBattleSpec(
                                        battleId = "vc_battle_p36_slasher",
                                        title = "【ミッション04：時計塔屋敷】夜間の通り魔討伐",
                                        monsters = listOf("mon_蛮族_lv3_ボルグ" to 1, "mon_蛮族_lv2_グレムリン" to 1, "mon_蛮族_lv2_ゴブリン" to gobCnt),
                                        leaderSwordShards = 3
                                    )
                                )
                            }
                            1 -> {
                                placeSpecificParagraphIfNeeded(state, 63)
                                if (!state.flag("got_antidote_ring_tiera")) {
                                    state.setFlag("got_antidote_ring_tiera", true)
                                    state.addCount("vc_stars", 1)
                                    val holder = ScenarioPartyHelper.grantItem(context, "vc_antidote_ring", "アンチドーテリング", "accessory", "手", 3000, 1)
                                    state.appendSystem("💍 マーシアとコーティのお使いを達成し、ティエラから毒・石化完全耐性の指輪〈アンチドーテリング〉（3,000G相当・${holder}が所持）と ★×1 を受け取りました！", "貴重装飾品獲得！")
                                } else state.appendGm("マーシアのお使いは達成済みです。")
                                onUiUpdated()
                            }
                            2 -> {
                                advanceViceHours(context, state, 1)
                                party.forEach { pc ->
                                    val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                                    val hAdd = ceil(cur.maxHp * 0.1).toInt()
                                    val mAdd = ceil(cur.maxMp * 0.2).toInt()
                                    state.pcStatuses[pc.id] = cur.copy(
                                        currentHp = (cur.currentHp + hAdd).coerceAtMost(cur.maxHp),
                                        currentMp = (cur.currentMp + mAdd).coerceAtMost(cur.maxMp)
                                    )
                                }
                                state.appendSystem("🍵 マーシアの楽しい長話とお茶菓子で全員のHP1割・MP2割が回復しました！", "お茶会")
                                onUiUpdated()
                            }
                            3 -> {
                                ScenarioPartyHelper.grantItem(context, "vc_exp_potion_19", "実験薬19号（全快）", "potion", "薬品", 0, 2)
                                state.addCount("vc_stars", 1)
                                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000 / party.size.coerceAtLeast(1), 0, 0, "サイモンの実験薬試験協力")
                                state.appendSystem("🧪 サイモンから〈実験薬19号（HP/MP即全快）〉×2 と試験報酬 2,000G ＋ ★×1 を受け取りました！", "実験薬入手")
                                onUiUpdated()
                            }
                            else -> {
                                val blk25 = placeSpecificParagraphIfNeeded(state, 25)
                                state.appendNpc("ミニー", "時計塔屋敷2号室の住人（24歳）", "👩", "#F472B6", "「亡者亭の女給のお仕事、ぜひやりたいです！【25：凱旋通り】（$blk25）のゾフィーさんに話を通してきていただけますか？」")
                                onUiUpdated()
                            }
                        }
                    }.show()
            }

            "p41_arena_challenge" -> {
                val wins = state.count("arena_wins", 0)
                val roll = Random.nextInt(1, 7) + Random.nextInt(1, 7) - wins
                if (roll <= 0 && !state.flag("naguzabara_defeated")) {
                    state.appendNpc(
                        "“紅霧の”ナグーザーバラ", "4人の実力者・ドレイクの蛮族頭領", "🐉", "#EF4444",
                        "「ククク……我が地下格闘場でここまで勝ち続けるとはな！よかろう、力こそ己を認めさせる唯一の法――このナグーザーバラ自らが相手をしてやる、剣を抜けッ！」"
                    )
                    val enc = ViceCityTables.rollEncounter("蛮族", "strong", party, 0, state.currentRoomId)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_naguzabara",
                            title = "【41:常夜紅城・地下格闘場頂上決戦】“紅霧の”ナグーザーバラ戦",
                            monsters = listOf("mon_蛮族_lv7_ドレイク(魔人形態)" to 1) + enc.toPairs(),
                            leaderSwordShards = 7
                        )
                    )
                } else {
                    val cat = listOf("人族", "動物", "魔神", "蛮族", "幻獣").random()
                    val enc = ViceCityTables.rollEncounter(cat, "strong", party, 0, state.currentRoomId)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_arena_match",
                            title = "【41:常夜紅城・地下格闘場】第${wins + 1}戦（${cat}闘士）",
                            monsters = enc.toPairs()
                        )
                    )
                }
            }

            "p42_uld_slaver" -> {
                if (!state.flag("has_resident_card")) {
                    state.appendNpc("“監守長”ウルド", "タビットの奴隷商（19歳）", "🎩", "#94A3B8", "「身元不明の方とはお取引いたしません。〈黄金の盾〉で〈ヴァイスシティ住民証〉を取得してからお越しください。」")
                    onUiUpdated()
                    return
                }
                val opts = mutableListOf<Pair<String, () -> Unit>>()
                opts.add("🗣 ウルドの依頼（ミッション10/15）を達成し、カリンの現在の居場所を聞き出す！" to {
                    state.setFlag("knows_karin_at_cesare", true)
                    state.addCount("vc_stars", 3)
                    val reward = if (state.flag("found_elf_corpse_m10")) 2500 else 1500
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, reward, 0, 0, "“監守長”ウルド護衛・配達ミッション報酬")
                    state.appendNpc(
                        "“監守長”ウルド", "タビットの奴隷商", "🎩", "#FBBF24",
                        "「確かな腕前ですね、報酬をお受け取りください。お尋ねのカリン嬢ですが……3年前に西街区を支配する4人の実力者の1人、“千年の”チェザーリ様が買い取られました。この紹介状をお持ちになれば【固定B：西街区】のチェザーリ邸で面会できますよ。」"
                    )
                    state.appendSystem("✉️ ウルドの紹介状[♣12]を入手！西街区のチェザーリ邸でカリンと再会・身請け交渉ができるようになりました！（＋1人${reward}G ＆ ★×3）", "カリン所在判明！")
                    onUiUpdated()
                })
                opts.add("🤝 今月の目玉冒険者フェローを購入・解放して同行させる（リアーネ25,000G / ベン28,000G / アリシア30,000G）" to {
                    val fellows = listOf(
                        Triple("リアーネ（Lv6 ミルタバル神官/セージ）", 25000, "vc_fellow_riane"),
                        Triple("ベン（Lv6 ルーンフォーク剛拳グラップラー）", 28000, "vc_fellow_ben"),
                        Triple("アリシア（Lv6 エルフ凄腕フェンサー）", 30000, "vc_fellow_alicia")
                    )
                    StyledChoiceDialog.Builder(context)
                        .setTitle("今月の目玉冒険者フェロー契約")
                        .setItems(fellows.map { "${it.first} — ${it.second}G" }.toTypedArray()) { _, fIdx ->
                            val (label, cost, fid) = fellows[fIdx]
                            if (ScenarioPartyHelper.payPartyGold(context, cost, "目玉フェロー『$label』身請け契約")) {
                                val prof = ViceCityFellowsCatalog.EVENT_FELLOWS.first { it.id == fid }
                                ViceCityFellowsCatalog.recruitFellow(context, prof)
                                state.appendSystem("🤝 $label を解放し、心強いイベントフェロー（報酬不要）としてパーティに加わりました！", "目玉フェロー加入")
                            } else state.appendSystem("⚠ 資金（${cost}G）が足りません。", "資金不足")
                            onUiUpdated()
                        }.show()
                })
                StyledChoiceDialog.Builder(context)
                    .setTitle("⛓ 【42：奴隷商】“監守長”ウルドの館")
                    .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                    .setNegativeButton("閉じる", null)
                    .show()
            }

            "p43_stylish_alley" -> {
                val enc = ViceCityTables.rollEncounter("人族", "boss", party, 0, state.currentRoomId)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p43_killers",
                        title = "【43:オシャレ小路】毒茶の殺人住民一味",
                        monsters = enc.toPairs(),
                        leaderSwordShards = enc.leaderSwordShards
                    )
                )
            }

            "p44_cauldron_bottom" -> {
                startCardLabyrinth(state, "flame_beast_cave", "【44:鍋底・炎獣の洞窟】キーラ護衛《トランプの迷宮》（手札合計22以上で脱出）")
                onUiUpdated()
            }

            "p45_raid_walter" -> {
                val guardEnc = ViceCityTables.rollEncounter("人族", "strong", party, 0, state.currentRoomId)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p45_walter",
                        title = "【45:紫煙漂う裏路地】“麻薬王”ワルター＆番頭モルデン戦",
                        monsters = listOf(
                            "mon_蛮族_lv6_ディアボロカデット(魔人形態)" to 1,
                            "mon_vc_boss_walter" to 1
                        ) + guardEnc.toPairs(),
                        leaderSwordShards = 5
                    )
                )
            }

            "p46_crematorium" -> {
                val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(2)
                advanceViceHours(context, state, 2)
                state.addCount("vc_stars", 3)
                val bonus = 2000
                ScenarioPartyHelper.awardPartyGoldAndExp(context, avgLv * 300 + bonus / party.size.coerceAtLeast(1), 0, 0, "プロビド商会・遺体収容巡回ミッション")
                state.appendSystem("🔥 プロビド商会の巡回収容ミッションを達成し、報酬と ★×3 を獲得しました！", "ミッション達成")
                onUiUpdated()
            }

            "p51_floating_rock" -> {
                val bossEnc = ViceCityTables.rollEncounter("蛮族", "boss", party, 0, state.currentRoomId)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "vc_battle_p51_panjagaja",
                        title = "【51:つながれた浮遊岩・ダルクレム神殿】“知略の司祭”パンジャ＝ガジャ戦",
                        monsters = listOf("mon_蛮族_lv6_トロール" to 1) + bossEnc.toPairs(),
                        leaderSwordShards = 6
                    )
                )
            }

            "p52_black_agate_hub" -> {
                val opts = mutableListOf<Pair<String, () -> Unit>>()
                opts.add("💉 薬屋で〈魔神化血清〉（1,200G）を購入し、任意のPCを1段階『魔神化』させる！" to {
                    if (ScenarioPartyHelper.payPartyGold(context, 1200, "黒メノウ小路で〈魔神化血清〉購入")) {
                        val names = party.map { "${it.characterName}（現在影響点:${state.count("demon_pts_${it.id}", 0)}/5）" }.toTypedArray()
                        StyledChoiceDialog.Builder(context)
                            .setTitle("〈魔神化血清〉を投与するPCを選択（影響点5で魔神化ロスト注意）")
                            .setItems(names) { _, pIdx ->
                                applyPcDemonization(context, state, party[pIdx], "〈魔神化血清〉投与")
                                onUiUpdated()
                            }.show()
                    } else {
                        state.appendSystem("⚠ 1,200Gが不足しています。", "資金不足")
                        onUiUpdated()
                    }
                })
                opts.add("🎰 30倍配当の『d66賭博場』で運試しをする（1口 500G 賭け）" to {
                    if (!ScenarioPartyHelper.payPartyGold(context, 500, "黒メノウ小路・賭博場掛け金")) {
                        state.appendSystem("⚠ 賭け金500Gが足りません。", "資金不足")
                        onUiUpdated()
                        return@to
                    }
                    advanceViceHours(context, state, 1)
                    val targetNum = ViceCityTables.ALL_D66_CODES.random()
                    val rolledNum = ViceCityTables.ALL_D66_CODES.random()
                    if (targetNum == rolledNum) {
                        val payout = 500 * 30
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, payout / party.size.coerceAtLeast(1), 0, 0, "黒メノウ小路d66賭博30倍大当たり！")
                        state.appendSystem("🎰 宣言【$targetNum】⇒ 出目【$rolledNum】！！30倍大当たりで【15,000G】を獲得しました！！", "大当たり！")
                    } else {
                        state.appendSystem("🎲 宣言【$targetNum】⇒ 出目【$rolledNum】……惜しくもハズレでした（500G消費）。", "賭博場")
                    }
                    onUiUpdated()
                })
                if (state.flag("viscune_cult_member") || state.flag("has_robin_gift")) {
                    opts.add("🦇 薬屋の隠し階段から4人の実力者“傷痕の”テレサの隠れ家を訪ねる" to {
                        state.appendNpc(
                            "“傷痕の”テレサ", "旧市街商業の支配者・4人の実力者（ナイトメア女・133歳）", "🦇", "#F43F5E",
                            "「魔神を憎み戦う者なら歓迎するわ。〈アビスシャード〉5個ごとに2,000Gと★×1で買い取るし、ナグーザーバラを討伐してくれれば20,000Gを支払いましょう！」"
                        )
                        if (state.flag("has_robin_gift") && !state.flag("teresa_gift_given")) {
                            state.setFlag("teresa_gift_given", true)
                            state.addCount("vc_stars", 2)
                            ScenarioPartyHelper.awardPartyGoldAndExp(context, 10000 / party.size.coerceAtLeast(1), 0, 0, "テレサへ亡き弟ロビンの贈り物を届けた謝礼")
                            state.appendNpc("“傷痕の”テレサ", "4人の実力者", "🦇", "#F43F5E", "「これは……あの日亡くなった弟ロビンが私の誕生日のために……ありがとう、心から礼を言うわ（10,000G＋★×2獲得）！」")
                        }
                        if (state.flag("naguzabara_defeated") && !state.flag("naguzabara_reported_teresa")) {
                            state.setFlag("naguzabara_reported_teresa", true)
                            state.addCount("vc_stars", 3)
                            ScenarioPartyHelper.awardPartyGoldAndExp(context, 20000 / party.size.coerceAtLeast(1), 0, 0, "テレサからのナグーザーバラ討伐報奨")
                            state.appendSystem("💰 テレサからナグーザーバラ討伐の報奨 20,000G と ★×3 を受け取りました！", "大報奨")
                        }
                        onUiUpdated()
                    })
                }
                StyledChoiceDialog.Builder(context)
                    .setTitle("🎲 【52：黒メノウ小路】")
                    .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                    .setNegativeButton("閉じる", null)
                    .show()
            }

            "p53_canal_bridge" -> {
                if (!state.flag("griffon_bridge_killed")) {
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_p53_griffons",
                            title = "【53:大運河橋】縄張りグリフォン×2体戦",
                            monsters = listOf("mon_幻獣_lv7_グリフォン" to 2),
                            leaderSwordShards = 7
                        )
                    )
                } else if (!state.flag("has_canal_passport")) {
                    if (ScenarioPartyHelper.payPartyGold(context, 500, "魔動機械で〈運河の渡し舟パスポート〉購入")) {
                        state.setFlag("has_canal_passport", true)
                        ScenarioPartyHelper.grantItem(context, "vc_canal_passport", "運河の渡し舟パスポート", "gear", "通行証", 0, 1)
                        state.appendSystem("🛶 500Gを投じて〈運河の渡し舟パスポート〉[◆25] を入手しました！移動メニューから発見済み街区へ1時間で高速移動できます！", "運河高速移動解禁")
                    }
                    onUiUpdated()
                }
            }

            "p54_dullahan_park" -> {
                if (isDaytime(state)) {
                    advanceViceHours(context, state, (18 - vcHour(state)).coerceAtLeast(1))
                    state.appendGm("デュラハンたちが現れる夜18時まで公園の陰で待機しました……霧の向こうから5台の首なし騎士の戦車が姿を現します！")
                }
                startDullahanRace(state)
                onUiUpdated()
            }

            "p56_miltabal_hub" -> {
                if (!state.flag("p56_circus_cleared")) {
                    val enc = ViceCityTables.rollEncounter("動物", "boss", party, 0, state.currentRoomId)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_p56_circus",
                            title = "【ミッション03：ミルタバル神殿市場】脱走サーカス猛獣ボス戦",
                            monsters = enc.toPairs(),
                            leaderSwordShards = enc.leaderSwordShards
                        )
                    )
                } else {
                    val opts = mutableListOf<Pair<String, () -> Unit>>()
                    if (state.flag("has_resident_card") && !state.flag("thieves_guild_member")) {
                        opts.add("🗝 ミルタバル神殿の『盗賊ギルド』に入会する（1人500G・以後すべての情報収集判定に常時+2！）" to {
                            if (ScenarioPartyHelper.payPartyGold(context, party.size * 500, "ミルタバル盗賊ギルド年会費")) {
                                state.setFlag("thieves_guild_member", true)
                                state.appendSystem("🗝 盗賊ギルド[♠14]に入会しました！以後すべての情報収集判定に常時+2ボーナスを得ます！", "盗賊ギルド入会")
                            }
                            onUiUpdated()
                        })
                    }
                    opts.add("🔍 盗賊ギルドに300G払い『トリシア（石の街）』と『エドワード（茨の館）』の居場所を特定する！" to {
                        if (ScenarioPartyHelper.payPartyGold(context, 300, "盗賊ギルド情報料")) {
                            val blk33 = placeSpecificParagraphIfNeeded(state, 33)
                            val blk66 = placeSpecificParagraphIfNeeded(state, 66)
                            state.appendNpc(
                                "盗賊ギルド受付嬢", "ミルタバル神殿内", "🕵️‍♀️", "#38BDF8",
                                "「トリシアはナグーザーバラ配下に捕らえられて石化呪いの街【33：石の街】（$blk33）に閉じ込められているわ。そしてお尋ねのエドワード・ラトリッジは【66：茨の館】（$blk66）で執事をしているそうよ！」"
                            )
                        }
                        onUiUpdated()
                    })
                    if (state.flag("colossus_cleared") && state.count("knight_contrib", 0) >= 20 && !state.flag("thieves_q5_done")) {
                        opts.add("💰 盗賊ギルドクエスト報告（黒鉄城隠し通路等・報酬10,000G＋★×4）" to {
                            state.setFlag("thieves_q5_done", true)
                            state.addCount("vc_stars", 4)
                            ScenarioPartyHelper.awardPartyGoldAndExp(context, 10000 / party.size.coerceAtLeast(1), 0, 0, "ミルタバル盗賊ギルドクエスト報酬")
                            state.appendSystem("💰 盗賊ギルドから 10,000G と ★×4 を獲得しました！", "クエスト達成")
                            onUiUpdated()
                        })
                    }
                    StyledChoiceDialog.Builder(context)
                        .setTitle("⛪ 【56：ミルタバル神殿市場・盗賊ギルド】")
                        .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                        .setNegativeButton("閉じる", null)
                        .show()
                }
            }

            "p61_demon_den" -> {
                val opts = mutableListOf<Pair<String, () -> Unit>>()
                if (!state.flag("helyukukka_killed")) {
                    opts.add("⚔ 地下の支配者“闇から囁くもの”ヘリュクッカ（ケパラウラ）を討伐し〈黒手帳〉を押収する！" to {
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "vc_battle_p61_helyukukka",
                                title = "【61:魔神窟地下】“闇から囁くもの”ヘリュクッカ戦",
                                monsters = listOf("mon_蛮族_lv6_ケパラウラ" to 1, "mon_魔神_lv4_アザービースト" to 2),
                                leaderSwordShards = 6
                            )
                        )
                    })
                }
                opts.add("🔮 地下貯水プールの『魔動機文明の転移装置』を調査・起動する！" to {
                    state.setFlag("found_vice_teleporter", true)
                    val sp = ViceCityTables.rollSpecialLoot()
                    ScenarioPartyHelper.grantItem(context, sp.itemId, sp.name, sp.kind, sp.subCat, sp.price, 1)
                    state.appendGm("【重大発見！】地下貯水プールの奥で、最大10人を街の外へ瞬間転移させる『魔動機文明の転移装置』[♠6] と特殊獲得物〈${sp.name}〉を発見しました！（茨の館のメアリーに報告すればラピュサリス脱出ミッション17が発生し、今すぐ起動してヴァイスシティから『エンディング2：冒険の国グランゼール』へ脱出することも可能です！）")
                    AlertDialog.Builder(context)
                        .setTitle("🔮 魔動機文明の転移装置を起動しますか？")
                        .setMessage("起動すると渡河許可証なしでヴァイスシティを脱出し、転移先の地下迷宮（“迷宮王国”グランゼールの魔剣の迷宮）へ瞬間移動して『エンディング2：冒険の国へ』に到達します！" +
                            (if (state.flag("lapyusaris_with_party")) "\n（🌟同行中の幼公爵ラピュサリスも一緒に救出脱出できます！）" else ""))
                        .setPositiveButton("✨ 転移装置を起動して街を脱出する！（エンディング2）") { _, _ ->
                            val shazCnt = ceil(party.size / 2.0).toInt().coerceAtLeast(1)
                            onRequestBattle(
                                ScenarioBattleSpec(
                                    battleId = "vc_battle_ending2_teleporter",
                                    title = "【転移先の地下迷宮】待ち構えていた魔動機シャザーレィ戦",
                                    monsters = listOf("mon_魔動機_lv5_シャザーレィ" to shazCnt),
                                    leaderSwordShards = 5
                                )
                            )
                        }
                        .setNegativeButton("まだ街に残る（茨の館への報告等を優先）", null)
                        .show()
                    onUiUpdated()
                })
                StyledChoiceDialog.Builder(context)
                    .setTitle("🔮 【61：魔神窟】")
                    .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                    .setNegativeButton("閉じる", null)
                    .show()
            }

            "p62_bards_tales" -> {
                val idx = vcDay(state) % 5
                val key = "nix_tale_$idx"
                advanceViceHours(context, state, 1)
                val (starsAdd, taleText) = when (idx) {
                    1 -> 1 to "『語り部の物語その1』：かつてこの地を治めた高貴なるエルフ“太陽の姫”サイサリアと“月の公子”アイアロスの双子姉弟と、不死の秘術によりビスクーネ河の水底へ沈んだ悲劇の伝承を聞きました。"
                    2 -> 1 to "『語り部の物語その2』：アイアロス王子が姉の呪われた魂を鎮めるために【16：水没宮殿】を築いた歴史を聞きました。"
                    3 -> 2 to "『語り部の物語その3』：姉サイサリアが弟を許し、年に一度24日の夜に水底から姿を現す“水底に微睡む神”ビスクーネとなった真実を聞きました。"
                    4 -> 2 to "『語り部の物語その4』：双子の紋章（水平線の上の太陽と下の月）を継ぐ最後の王族と、王家に仕えてきたチェザーリ家・ユイニー家の宿命を聞きました。"
                    else -> 2 to "『語り部の物語その5』：魔動機文明時代の英雄ガートランドと親友の大魔法使いネイサン・レイ（【64：人形屋敷】の主）が“奈落の魔域”消滅研究に捧げた生涯を聞きました。"
                }
                state.appendNpc("“百年語り”ニクス・リニクス", "大樹と一体化したエルフの語り部（333歳）", "🌳", "#34D399", "「……耳を傾ける旅人よ、今日はこの古き都の記憶を語って聞かせよう……。」\n$taleText")
                if (!state.flag(key)) {
                    state.setFlag(key, true)
                    state.addCount("vc_stars", starsAdd)
                    state.appendSystem("🌟 ニクスの物語を聞き、★×${starsAdd} を獲得しました！（別の日付に訪れると他の物語も聞けます）", "伝承傾聴")
                }
                onUiUpdated()
            }

            "p63_witch_shop" -> {
                val opts = mutableListOf<Pair<String, () -> Unit>>()
                if (!state.flag("raychen_returned")) {
                    opts.add("🔍 メイドのコーティから『ミッション08：レイチェンを呼んできて』を受ける（報酬1,500G/人＋★×3）" to {
                        placeSpecificParagraphIfNeeded(state, 44)
                        val enc = ViceCityTables.rollEncounter("幻獣", "boss", party, 1, "オ-A")
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "vc_battle_p63_raychen",
                                title = "【ミッション08：鍋底・低地の森】レイチェン救出・幻獣ボス戦",
                                monsters = enc.toPairs(),
                                leaderSwordShards = enc.leaderSwordShards
                            )
                        )
                    })
                } else {
                    opts.add("🌿 〈レイチェン特製救命草〉（威力20回復・60G）×3個 ＆ 〈特製魔香草〉（威力10回復・200G）×2個を購入（計580G）" to {
                        if (ScenarioPartyHelper.payPartyGold(context, 580, "レイチェン特製救命草＆特製魔香草購入")) {
                            ScenarioPartyHelper.grantItem(context, "vc_raychen_herb", "レイチェン特製救命草", "potion", "薬草", 60, 3)
                            ScenarioPartyHelper.grantItem(context, "vc_raychen_mana_herb", "レイチェン特製魔香草", "potion", "薬草", 200, 2)
                            state.appendSystem("🌿 レイチェン手製の〈特製救命草〉×3 と 〈特製魔香草〉×2 を購入しました！", "特製薬草")
                        }
                        onUiUpdated()
                    })
                    opts.add("🔮 “夜明けの魔女”レイチェンの運勢占いを受ける（1人100G）" to {
                        if (ScenarioPartyHelper.payPartyGold(context, party.size * 100, "レイチェンの占い料金")) {
                            val loot = ViceCityTables.rollStandardLoot(valueBonus = 1)
                            ScenarioPartyHelper.awardPartyGoldAndExp(context, loot.sellPrice / party.size.coerceAtLeast(1), 0, 0, "レイチェンの幸運占いで見つけた掘り出し物")
                            state.appendNpc("“夜明けの魔女”レイチェン", "タビットの占い師（40歳）", "🔮", "#34D399", "「待ってても幸運は来ないよ！ほら、次の角に素敵な掘り出し物の気配が出てるわ！」")
                            state.appendSystem("✨ 占いのお告げ通り『${loot.name}』（${loot.sellPrice}G相当）を発見しました！", "大吉占い")
                        }
                        onUiUpdated()
                    })
                }
                StyledChoiceDialog.Builder(context)
                    .setTitle("🔮 【63：魔女の占いの店】")
                    .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                    .setNegativeButton("閉じる", null)
                    .show()
            }

            "p64_doll_mansion" -> {
                if (!state.flag("doll_mansion_cleared")) {
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "vc_battle_p64_maids",
                            title = "【64:人形屋敷】書斎を守るメイド型ホムンクルス×5体戦",
                            monsters = listOf("mon_魔法生物_lv5_ホムンクルス" to 5)
                        )
                    )
                } else {
                    state.appendGm("ネイサン・レイの書斎から、26日朝に【65：黒鉄城】へ“奈落の魔域”を誘引して消滅させる計画書を確認済みです。")
                    onUiUpdated()
                }
            }

            "p65_black_iron_castle" -> {
                val opts = mutableListOf<Pair<String, () -> Unit>>()
                if (!state.flag("beneas_killed")) {
                    val hasKey = state.flag("has_black_sword_key") ||
                        ScenarioPartyHelper.countItem(party, "vc_black_sword_key", "黒剣の鍵") > 0
                    opts.add(
                        (if (hasKey) "🔑 〈黒剣の鍵〉で大扉を開き、死体人形の間で宿敵“死体収集家”ベネアスを討つ！"
                        else "🎲 魔動機の大扉（解除DC23）に挑んで“死体収集家”ベネアスの大広間へ踏み込む！") to {
                            if (hasKey) {
                                launchBeneasBossBattle(onRequestBattle)
                            } else {
                                onRequestCheck(ActionCheckSpec("p65_door23", "黒鉄城の大扉解錠（〈黒剣の鍵〉があれば自動解錠）", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 23)) { res ->
                                    state.appendSystem(res.formatChipText(), "解除判定(DC23)")
                                    if (res.overallSuccess) launchBeneasBossBattle(onRequestBattle)
                                    else state.appendGm("魔動機仕掛けの錠前（目標値23）がびくともしません！モルガナンシン城の黒剣騎士団で貢献度10点を貯めて〈黒剣の鍵〉を授かりましょう。")
                                    onUiUpdated()
                                }
                            }
                        }
                    )
                }
                if (state.flag("has_abyss_detector") && !state.flag("detector_installed")) {
                    opts.add("🔭 最上階の城閣にヨウレルヘの〈魔域観測機〉を設置する！" to {
                        state.setFlag("detector_installed", true)
                        state.addCount("vc_stars", 3)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, 5000 / party.size.coerceAtLeast(1), 0, 0, "ヨウレルヘの魔域観測機設置報酬")
                        state.appendNpc(
                            "“灼光”のマリア", "城閣で魔方陣を描く赤い髪のホムンクルス（240歳）", "🕯", "#F87171",
                            "「私は亡き主ネイサン・レイ様のご命令で、どこに出るか分からない“奈落の魔域”をこの無人城閣へ誘引する実験を続けています。26日の朝6時、ここへ魔域が出現します。もし攻略してくださるなら、私も同行してお手伝いいたします。」"
                        )
                        state.appendSystem("🔭 〈魔域観測機〉設置完了（報酬5,000G＋★×3）！26日6時以降にここを訪れる（または時間を進める）と『奈落の魔域』へ突入できます！", "観測機設置")
                        onUiUpdated()
                    })
                }
                if (!state.flag("abyss_domain_conquered")) {
                    opts.add("🌌 城閣上空の『“奈落の魔域”（《トランプの迷宮》最終決戦）』へ突入する！（26日朝まで待機して突入可）" to {
                        if (vcDay(state) < 26) {
                            state.setCount("vc_day", 26)
                            state.setCount("vc_hour", 6)
                            state.setFlag("day26_abyss_spawned", true)
                        }
                        startCardLabyrinth(state, "shallow_abyss", "【黒鉄城上空：“奈落の魔域”】《トランプの迷宮》（手札合計22で〈奈落の核〉最終決戦！）")
                        onUiUpdated()
                    })
                }
                StyledChoiceDialog.Builder(context)
                    .setTitle("🏰 【65：黒鉄城】")
                    .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                    .setNegativeButton("閉じる", null)
                    .show()
            }

            "p66_thorn_manor" -> {
                val trusted = state.flag("has_edward_letter") || state.flag("has_yuinie_letter") || state.flag("mary_trust")
                if (!trusted && !state.flag("edward_trusted")) {
                    AlertDialog.Builder(context)
                        .setTitle("🥀 茨の館・執事エドワードの制止")
                        .setMessage("執事エドワード・ラトリッジ（Lv9 神速の拳闘士）が立ち塞がり、無関係者の立ち入りを固く断っています。どうしますか？")
                        .setPositiveButton("一旦引き下がる（ユイニーの手紙や導入3手紙があれば入れる）", null)
                        .setNeutralButton("⚔ 力づくでエドワード（Lv9＋かけら9個）に挑む！") { _, _ ->
                            onRequestBattle(
                                ScenarioBattleSpec(
                                    battleId = "vc_battle_p66_edward",
                                    title = "【66:茨の館】執事エドワード・ラトリッジ（神速の拳闘士）戦",
                                    monsters = listOf("mon_人族_lv9_神速の拳闘士" to 1),
                                    leaderSwordShards = 9
                                )
                            )
                        }
                        .show()
                    return
                }
                state.setFlag("edward_trusted", true)
                ViceCityFellowsCatalog.recruitFellow(context, ViceCityFellowsCatalog.EVENT_FELLOWS.first { it.id == "vc_fellow_mary" })
                placeSpecificParagraphIfNeeded(state, 61)

                val opts = mutableListOf<Pair<String, () -> Unit>>()
                if (!state.flag("mission16_cleared")) {
                    opts.add("🛡 エドワードの試練『ミッション16：侍女メアリーのサンリオン護衛』（報酬3,000G/人＋★×4）" to {
                        val enc = ViceCityTables.rollEncounter("魔神", "boss", party, 1, "ア-B")
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "vc_battle_mission16_sanrion",
                                title = "【ミッション16：サンリオン帰路】船着き場を襲う魔神ボス戦",
                                monsters = enc.toPairs(),
                                leaderSwordShards = enc.leaderSwordShards
                            )
                        )
                    })
                }
                if (state.flag("found_vice_teleporter") && !state.flag("lapyusaris_with_party")) {
                    opts.add("👑 『ミッション17：ラピュサリスとともに』（前金50,000Gを受け取り、幼公爵を連れて魔神窟の転移装置または渡河舟で脱出する！）" to {
                        state.setFlag("lapyusaris_with_party", true)
                        state.addCount("vc_stars", 4)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, (50000 + 20000) / party.size.coerceAtLeast(1), 0, 0, "メアリー＆エドワードからの幼公爵ラピュサリス脱出託宣金(70,000G)")
                        state.appendNpc(
                            "ラピュサリス＆エドワード", "8歳のモルガナンシン幼公爵と執事", "👑", "#FBBF24",
                            "エドワード：「私たち2人は陽動としてチェザーリ邸へ乗り込みます……ラピュサリス様の未来を、あなたたちに託しました！」\n" +
                                "ラピュサリス：「ありがとう。みんながいてくれて、それだけで幸せだから……一緒に行こう！」"
                        )
                        state.appendSystem("👑 幼公爵『ラピュサリス』が同行し、支度金計 70,000G を託されました！【61：魔神窟】の転移装置（エンディング2）または船着き場の渡し舟（エンディング3）からヴァイスシティを脱出しましょう！", "クライマックス脱出開始！")
                        onUiUpdated()
                    })
                }
                opts.add("🛏 侍女メアリーの案内で茨の館の客室に無料宿泊する（6時間睡眠・食事付）" to {
                    restAndFeedParty(context, party, state, 6)
                    state.appendSystem("🥀 茨の館でメアリーの手料理と清潔な寝台で休息し、全員のHP・MPが全快しました！", "茨の館休息")
                    onUiUpdated()
                })
                StyledChoiceDialog.Builder(context)
                    .setTitle("🥀 【66：茨の館】（エドワード・メアリー・ラピュサリス）")
                    .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
                    .setNegativeButton("閉じる", null)
                    .show()
            }
        }
    }

    private fun launchBeneasBossBattle(onRequestBattle: (ScenarioBattleSpec) -> Unit) {
        onRequestBattle(
            ScenarioBattleSpec(
                battleId = "vc_battle_p65_beneas",
                title = "【65:黒鉄城・死体人形の間】宿敵“死体収集家”ベネアス・ディケット決戦",
                monsters = listOf("mon_vc_boss_beneas" to 1, "mon_アンデッド_lv3_ドライコープス" to 2),
                leaderSwordShards = 5
            )
        )
    }

    // =========================================================================
    // 《トランプの迷宮》エンジン（54枚デッキ・山札オープン＆解決・4迷宮共通 PDF p.80）
    // =========================================================================
    private fun startCardLabyrinth(state: ScenarioRuntimeState, kind: String, title: String) {
        state.sceneId = "card_labyrinth"
        state.inDungeonMapMode = false
        state.setFlag("maze_kind_$kind", true)
        state.flags.removeAll { it.startsWith("maze_kind_") && it != "maze_kind_$kind" }
        state.setCount("maze_hand_sum", 0)
        state.setCount("maze_face_cards", 0)
        state.setCount("maze_cards_drawn", 0)
        state.setCount("maze_piles", 2)
        state.appendGm("$title に突入しました！トランプ山札を探索してカードを引き、脱出条件を満たしましょう！", "🃏 《トランプの迷宮》開始")
    }

    private fun currentMazeKind(state: ScenarioRuntimeState): String =
        state.flags.firstOrNull { it.startsWith("maze_kind_") }?.removePrefix("maze_kind_") ?: "sunken_palace"

    private fun buildCardLabyrinthChoices(state: ScenarioRuntimeState, out: MutableList<ScenarioChoiceOption>) {
        val kind = currentMazeKind(state)
        val sum = state.count("maze_hand_sum", 0)
        val faces = state.count("maze_face_cards", 0)
        val drawn = state.count("maze_cards_drawn", 0)
        val piles = state.count("maze_piles", 2)
        val progress = if (kind == "sunken_palace") "獲得絵札(J/Q/K): ${faces}/3枚" else "手札合計値: ${sum}/22"

        val canExit = (kind == "sunken_palace" && faces >= 3) || (kind != "sunken_palace" && sum >= 22)
        if (canExit) {
            out.add(
                ScenarioChoiceOption(
                    "maze_complete_exit", "🌟", "脱出条件達成！（$progress）最奥へ到達して迷宮をクリアする！",
                    "「よし、道が繋がったぞ！最深部へ抜けよう！」",
                    "経過時間: ${ceil(drawn / 6.0).toInt().coerceAtLeast(1)}時間", "primary"
                )
            )
        } else {
            out.add(
                ScenarioChoiceOption(
                    "maze_draw_card", "🃏", "山札（現在${piles}山）からカードを1枚引いてイベントを解決する（$progress）",
                    "", "数字札(2〜10):危険感知or魔物 ／ 絵札(J/Q/K):罠or報酬 ／ A・ジョーカー:特別効果", "primary"
                )
            )
            out.add(
                ScenarioChoiceOption(
                    "maze_retreat", "🚪", "迷宮探索を中断して入口へ引き返す",
                    "", "経過時間ぶんだけ時間を進めて街区へ戻る", "sub"
                )
            )
        }
    }

    // =========================================================================
    // 『デュラハンレース』（5ラウンド戦車レース PDF p.67-68）
    // =========================================================================
    private fun startDullahanRace(state: ScenarioRuntimeState) {
        state.sceneId = "dullahan_race"
        state.inDungeonMapMode = false
        state.setCount("race_round", 1)
        state.setCount("race_rank", Random.nextInt(2, 5)) // 初期順位 2〜4位
        state.appendGm("5体のデュラハン戦車が夜の池の周回コースに並びました！全5ラウンド、追い抜き（2d対決）や魔法援護で【1位（優勝）】を目指しましょう！（ 현재 1R目 / 初期順位: ${state.count("race_rank", 3)}位 ）", "🏇 デュラハン戦車レース")
    }

    private fun buildDullahanRaceChoices(state: ScenarioRuntimeState, out: MutableList<ScenarioChoiceOption>) {
        val r = state.count("race_round", 1)
        val rank = state.count("race_rank", 3)
        out.add(
            ScenarioChoiceOption(
                "race_overtake", "🏇", "【第${r}/5ラウンド・現在${rank}位】前方のデュラハン戦車に『追い抜き』を仕掛ける！（2d対決）",
                "「手綱を絞れ、インから一気に2台ごぼう抜きだッ！」",
                "勝利で順位が最大2つ上昇！", "primary"
            )
        )
        out.add(
            ScenarioChoiceOption(
                "race_attack_rival", "⚡", "【第${r}/5ラウンド・現在${rank}位】並走するライバル戦車を攻撃・魔法で妨害して順位を守る！",
                "「横の戦車の車輪を叩いて減速させるぞ！」",
                "安定した順位維持＆押し上げ", "check"
            )
        )
    }

    /**
     * トランプの迷宮・デュラハンレースの専用ボタンが押された際のサブルーチン（GmScenarioActivityから共通呼び出し）
     */
    fun handleSubGameChoiceIfApplicable(
        context: Context,
        state: ScenarioRuntimeState,
        choiceId: String,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ): Boolean {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val dcB = ViceCityTables.targetDc("B", party)

        when (choiceId) {
            "maze_retreat" -> {
                val hrs = ceil(state.count("maze_cards_drawn", 1) / 6.0).toInt().coerceAtLeast(1)
                advanceViceHours(context, state, hrs)
                state.sceneId = "city_explore"
                state.inDungeonMapMode = true
                state.appendGm("迷宮から地上街区へ引き返しました（${hrs}時間経過）。")
                onUiUpdated()
                return true
            }
            "maze_draw_card" -> {
                val kind = currentMazeKind(state)
                val drawn = state.addCount("maze_cards_drawn", 1)
                val piles = state.count("maze_piles", 2)
                if (piles < 5) state.setCount("maze_piles", piles + 1)

                val suits = listOf("♠", "♥", "♦", "♣")
                val suit = suits.random()
                val rank = Random.nextInt(1, 15) // 1=A, 2..10, 11=J, 12=Q, 13=K, 14=Joker
                val cardName = if (rank == 14) "🃏ジョーカー" else "$suit${when (rank) { 1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$rank" }}"

                when {
                    rank in 2..10 -> {
                        state.addCount("maze_hand_sum", rank)
                        onRequestCheck(ActionCheckSpec("maze_danger_$drawn", "カード【$cardName】魔物接近の危険感知", CheckSkillKind.DANGER_SENSE_NATURE, CheckExecutionMode.PARTY_ANY_ONE, rank + 7)) { res ->
                            if (res.overallSuccess) {
                                state.appendSystem("🃏 引いたカード【$cardName】（危険感知成功）⇒ 魔物をやり過ごしてカードを回収！（現在合計:${state.count("maze_hand_sum", 0)}）", "カード獲得")
                                onUiUpdated()
                            } else {
                                val cat = when (suit) { "♠" -> "魔神"; "♥" -> "魔法生物"; "♦" -> "魔動機"; else -> "アンデッド" }
                                val tier = if (rank == 10) "boss" else if (rank >= 7) "strong" else "normal"
                                val enc = ViceCityTables.rollEncounter(cat, tier, party, 0, state.currentRoomId)
                                onRequestBattle(
                                    ScenarioBattleSpec(
                                        battleId = "vc_battle_maze_card",
                                        title = "《トランプの迷宮》カード【$cardName】遭遇戦",
                                        monsters = enc.toPairs(),
                                        leaderSwordShards = enc.leaderSwordShards
                                    )
                                )
                            }
                        }
                    }
                    rank in 11..13 -> {
                        state.addCount("maze_hand_sum", 10)
                        val faces = state.addCount("maze_face_cards", 1)
                        val loot = ViceCityTables.rollStandardLoot()
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, loot.sellPrice / party.size.coerceAtLeast(1), 0, 0, "迷宮内で発見した${loot.name}")
                        state.appendSystem("🃏 絵札【$cardName】を獲得！（絵札計:${faces}枚 ／ 数字計:${state.count("maze_hand_sum", 0)}）さらに『${loot.name}』（${loot.sellPrice}G）を入手！", "絵札獲得！")
                        onUiUpdated()
                    }
                    rank == 1 -> {
                        state.addCount("maze_hand_sum", if (kind == "labyrinth_alley") 22 else 6)
                        state.appendSystem("🃏 エース【$cardName】を獲得！神々の導き（隠し通路発見）により大きく前進しました！", "エース獲得！")
                        onUiUpdated()
                    }
                    else -> {
                        val sp = ViceCityTables.rollSpecialLoot()
                        ScenarioPartyHelper.grantItem(context, sp.itemId, sp.name, sp.kind, sp.subCat, sp.price, 1)
                        state.appendSystem("🃏 ジョーカーを獲得！隠し小部屋から特殊獲得物〈${sp.name}〉を発見しました！", "ジョーカー幸運")
                        onUiUpdated()
                    }
                }
                return true
            }
            "maze_complete_exit" -> {
                val kind = currentMazeKind(state)
                val hrs = ceil(state.count("maze_cards_drawn", 3) / 6.0).toInt().coerceAtLeast(1)
                advanceViceHours(context, state, hrs)
                state.sceneId = "city_explore"
                state.inDungeonMapMode = true

                when (kind) {
                    "sunken_palace" -> {
                        state.addCount("vc_stars", 4)
                        state.setFlag("viscune_festival_date_known", true)
                        state.appendNpc(
                            "レナード・オーグリッド", "水没宮殿第5階層・地底湖の司祭（99歳）", "🌊", "#38BDF8",
                            "「おお、迷宮を抜けてここまで来るとは……。わしは船乗りの家におるマシューの兄レナードじゃ。この地底湖こそ“水底に微睡む神”ビスクーネ（いにしえの王女サイサリア）の聖地であり、24日の夜には大祭が行われるのじゃよ。」"
                        )
                        state.appendSystem("🌟 【16：水没宮殿】第5階層到達！★×4 とビスクーネ大祭の秘密[♣21]を獲得しました！", "迷宮踏破！")
                    }
                    "flame_beast_cave" -> {
                        state.addCount("vc_stars", 4)
                        state.setFlag("minnie_became_waitress", true)
                        ScenarioPartyHelper.grantItem(context, "vc_golden_butterfly_flower", "金蝶花", "potion", "薬草", 100, 10)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000 / party.size.coerceAtLeast(1), 0, 0, "トトニーからの新女給キーラ紹介礼金")
                        state.appendNpc(
                            "キーラ", "外の世界へ出たルーンフォークの少女", "🌼", "#34D399",
                            "「やった……炎獣の洞窟を抜けて街へ出られました！お礼に〈少年の円形メダル〉と森で摘んだ〈金蝶花〉10個をお渡しします！これからは〈死にたがりの亡者亭〉の女給として頑張りますね！」"
                        )
                        state.appendSystem("🌟 ミッション13『炎獣の洞窟を抜けて』完全達成！〈金蝶花〉×10、紹介料2,000G、★×4を獲得し、亡者亭トトニーからカリンの情報も聞けるようになりました！", "洞窟踏破！")
                    }
                    "labyrinth_alley" -> {
                        state.addCount("vc_stars", 2)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, 5000 / party.size.coerceAtLeast(1), 0, 0, "盗賊ギルド・迷宮小路の地図作製報酬")
                        state.appendSystem("🌟 【55：迷宮小路】全方角出口を踏破！盗賊ギルド報酬 5,000G と ★×2 を獲得しました！", "迷宮小路踏破")
                    }
                    "shallow_abyss" -> {
                        val enc = ViceCityTables.rollEncounter("魔神", "boss", party, 0, "キ-E")
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "vc_battle_abyss_core",
                                title = "【黒鉄城上空：“奈落の魔域”最深部】〈奈落の核〉守護魔神決戦",
                                monsters = enc.toPairs(),
                                leaderSwordShards = enc.leaderSwordShards
                            )
                        )
                    }
                }
                onUiUpdated()
                return true
            }

            // デュラハンレース進行
            "race_overtake", "race_attack_rival" -> {
                val r = state.count("race_round", 1)
                var rank = state.count("race_rank", 3)
                val myRoll = Random.nextInt(1, 7) + Random.nextInt(1, 7) + (if (choiceId == "race_attack_rival") 1 else 0)
                val foeRoll = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                if (myRoll > foeRoll) {
                    val gain = if (choiceId == "race_overtake") 2 else 1
                    rank = (rank - gain).coerceAtLeast(1)
                    state.appendSystem("🏇 第${r}R：出目対決【$myRoll vs $foeRoll】で追い抜き成功！現在【${rank}位】に浮上！", "レース好調")
                } else if (myRoll < foeRoll - 2) {
                    rank = (rank + 1).coerceAtMost(5)
                    state.appendSystem("🏇 第${r}R：ライバル戦車のライトニング妨害を受け【${rank}位】へ後退！", "混戦")
                } else {
                    state.appendSystem("🏇 第${r}R：激しい並走の末、【${rank}位】をキープ！", "デッドヒート")
                }
                state.setCount("race_rank", rank)

                if (r >= 5) {
                    advanceViceHours(context, state, 1)
                    state.sceneId = "city_explore"
                    state.inDungeonMapMode = true
                    if (rank == 1) {
                        val sp = ViceCityTables.rollSpecialLoot()
                        val l1 = ViceCityTables.rollStandardLoot(1)
                        val l2 = ViceCityTables.rollStandardLoot(1)
                        ScenarioPartyHelper.grantItem(context, sp.itemId, sp.name, sp.kind, sp.subCat, sp.price, 1)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, (l1.sellPrice + l2.sellPrice) / party.size.coerceAtLeast(1), 0, 0, "デュラハンレース優勝賞品換金")
                        state.addCount("vc_stars", 2)
                        state.appendSystem("🏆 デュラハン戦車レース堂々の【1位優勝】！！賞品として特殊獲得物〈${sp.name}〉と財宝2点（計${l1.sellPrice + l2.sellPrice}G）、★×2を獲得しました！", "レース優勝！")
                    } else if (rank in 2..4) {
                        val cnt = 5 - rank
                        var g = 0
                        repeat(cnt) { g += ViceCityTables.rollStandardLoot().sellPrice }
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, g / party.size.coerceAtLeast(1), 0, 0, "デュラハンレース${rank}位賞品")
                        state.appendSystem("🏇 デュラハン戦車レースは【${rank}位】でフィニッシュ！賞品換金 ${g}G を獲得しました！", "レース完走")
                    } else {
                        state.appendSystem("💀 最下位5位となりデュラハンから『1年後に死ぬ呪い』を宣告されました（〈黄金の盾〉や神殿で解除可能）！", "最下位罰ゲーム")
                    }
                } else {
                    state.setCount("race_round", r + 1)
                }
                onUiUpdated()
                return true
            }
        }
        return false
    }

    // =========================================================================
    // 戦闘終了コールバック（勝利報酬・アビスシャード・全滅時のヴァイスシティ蘇生処理！）
    // =========================================================================
    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedMonsterLvSum: Int,
        onExitToWorldMap: ((String) -> Unit)? = null
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        if (!victory) {
            handleViceCityDefeatAndResurrection(context, party, state)
            return
        }

        state.addCount("defeated_monster_lv_sum", defeatedMonsterLvSum)
        val pendingShards = state.count("pending_abyss_shards", 0)
        if (pendingShards > 0) {
            state.setCount("pending_abyss_shards", 0)
            ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "強化素材", 200, pendingShards)
            state.appendSystem("🕳 魔神化した魔物から追加戦利品〈アビスシャード〉×${pendingShards}個 を回収しました！", "魔神化戦利品")
        }

        when (battleId) {
            "vc_battle_fixed_c" -> {
                state.setFlag("liberated_fixed_c", true)
                state.unlockedDoors.add("vc_b_c_gate")
                state.addCount("vc_stars", 2)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 4)
                state.appendSystem("🏆 【固定C：封鎖街区】解放完了！★×2、〈剣のかけら〉×4、[◆5]を獲得し、西街区への門が開かれました！（チェザーリ邸や船乗りの家で報奨を受け取れます！）", "封鎖街区解放！")
            }
            "vc_battle_common_mission" -> {
                val r = state.count("pending_common_mission_reward", 1500)
                state.setCount("pending_common_mission_reward", 0)
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, r, 0, 0, "〈黄金の盾〉共通ミッション達成報酬")
                state.appendSystem("🏆 共通ミッション達成！各PCに +${r}G と ★×3 が授与されました！", "ミッション達成")
            }
            "vc_battle_mission14_rescue" -> {
                state.setFlag("mission14_cleared", true)
                state.addCount("vc_stars", 4)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 10000, 0, 15, "ミッション14：黒鉄城救援報酬(10,000G/人)")
                state.appendNpc("“深雪の”ユイニー", "黒剣騎士団長", "❄️", "#38BDF8", "「本隊が間に合いました――あなたたちのおかげで騎士たちの命が救われました！約束の報酬（1人10,000G）をお受け取りください！」")
                state.appendSystem("🏆 ミッション14『救援』達成！各PCに +10,000G、名誉+15点、★×4 を獲得！再度ユイニーと謁見すると極秘依頼を受けられます！", "大勝利！")
            }
            "vc_battle_mission19_envoy" -> {
                state.setFlag("mission19_cleared", true)
                state.addCount("vc_stars", 3)
                val sh = party.maxOfOrNull { it.adventurerLevel() } ?: 4
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, sh)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000, 0, 0, "ミッション19：チェザーリの使い報酬")
                state.appendNpc("カリン", "チェザーリの密偵・幼なじみ", "🌸", "#F472B6", "「地下格闘場で私の代わりに戦ってくれた時、嬉しかったわ……もしあなたが私を買い戻してくれるなら、一緒にこの街を出るわ！」")
                state.appendSystem("🏆 ミッション19達成！1人2,000G、★×3、〈剣のかけら〉×${sh} を獲得！", "使者達成")
            }
            "vc_battle_p11_basement" -> {
                state.setFlag("p11_basement_cleared", true)
                state.addCount("vc_stars", 2)
                state.appendGm("脅迫されていた店主タイタスを救いました！以後〈ドワーフの火祭り亭〉に格安（70G）で安全に泊まれるようになりました（★×2）！")
            }
            "vc_battle_p13_temple" -> {
                state.addCount("vc_stars", 2)
                ScenarioPartyHelper.grantItem(context, "vc_ancestral_necklace", "始祖神殿の首飾り", "accessory", "首", 14000, 1)
                ScenarioPartyHelper.grantItem(context, "itm_magic_crystal_3", "魔晶石（3点）", "skill_item", "魔晶石", 300, 10)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1000 / party.size.coerceAtLeast(1), 0, 0, "大神殿跡の謎解き報告報酬")
                state.appendSystem("🏛 英雄ガートランドの墓碑に『剣・酒瓶・銀貨・女性・花』のすべてを捧げて祭壇が開かれ、石化完全無効の秘宝〈始祖神殿の首飾り〉（14,000G相当）と魔晶石群、★×2を獲得しました！", "秘宝入手！")
            }
            "vc_battle_p14_worm" -> {
                state.setFlag("p14_worm_defeated", true)
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "強化素材", 200, 2)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 6)
                state.appendSystem("🌉 運河の大食らいカルヴェルトウォームを撃破！★×3、〈アビスシャード〉×2、〈剣のかけら〉×6、[◆27]を獲得！（【12:船乗りの家】で渡河許可証を受け取れます！）", "大蟲討伐！")
            }
            "vc_battle_p21_shazarey" -> {
                state.setFlag("p21_met_yourelhe", true)
                val bonus = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 1000
                ScenarioPartyHelper.awardPartyGoldAndExp(context, bonus / party.size.coerceAtLeast(1), 0, 0, "奇怪な家の調度品回収")
                state.appendSystem("🤖 シャザーレィ5体を撃破し、屋敷から ${bonus}G 相当の品を入手しました。", "勝利")
            }
            "vc_battle_p24_lilya" -> {
                state.setFlag("p24_lilya_resolved", true)
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 800, 0, 0, "ミッション07：新米少女リーリャの護衛報酬")
                state.appendNpc("リーリャ", "救出された15歳の新米冒険者", "👧", "#34D399", "「ひぐっ……ありがとうございました！新市街地まで送り届けてくださったお礼、預金から1人800Gずつお支払いします！」")
            }
            "vc_battle_p25_arch" -> {
                state.setFlag("arch_undead_cleared", true)
                state.addCount("vc_stars", 3)
                state.appendGm("凱旋門上層のアンデッドを殲滅し、“太陽の姫”サイサリアと“月の公子”アイアロスの双子エルフ石像を発見しました！（★×3、聖銀同盟で5,000G報告可！）")
            }
            "vc_battle_p25_minnie" -> {
                state.setFlag("minnie_became_waitress", true)
                state.addCount("vc_stars", 4)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1000, 0, 0, "ミッション11：女給募集達成報酬")
                state.appendSystem("🍺 迷惑客を撃退し、ミニーが〈死にたがりの亡者亭〉の新女給になりました！1人1,000G＋★×4獲得！（亡者亭トトニーからカリンの売却先【42:奴隷商】を聞けます！）", "ミッション11達成")
            }
            "vc_battle_p26_edgar" -> {
                state.setFlag("p26_edgar_defeated", true)
                state.addCount("vc_stars", 4)
                ScenarioPartyHelper.grantItem(context, "vc_golden_butterfly_flower", "金蝶花", "potion", "薬草", 100, 5)
                state.appendSystem("🌼 狂信者エドガーを倒し、行方不明だったドワーフ女司祭ロクサーヌの籠から〈金蝶花〉×5 と形見[♠13]、★×4 を回収しました！", "エドガー撃破")
            }
            "vc_battle_p34_brawl" -> {
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 3)
                state.addCount("vc_stars", 4)
                state.appendSystem("🍺 店内で暴れていた蛮族を叩き出し、客たちから喝采を浴びて〈剣のかけら〉×3 と ★×4 を獲得しました！もう一度酒場を調べるとトトニーとじっくり話せます！", "乱闘鎮圧")
            }
            "vc_battle_p36_slasher" -> {
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1500, 0, 0, "ミッション04：ティエラの通り魔退治報酬")
                state.appendSystem("⚡ 時計塔屋敷の通り魔を一掃し、ギルドから1人 1,500G と ★×3 を受け取りました！", "ミッション04達成")
            }
            "vc_battle_arena_match" -> {
                val w = state.addCount("arena_wins", 1)
                val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(2)
                val prize = avgLv * 450
                if (w % 3 == 0) state.addCount("vc_stars", 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, prize, 0, 0, "常夜紅城・地下格闘場第${w}勝賞金")
                state.appendSystem("🏟 地下格闘場【${w}勝目】達成！賞金 1人+${prize}G を獲得！（連勝するほど“紅霧の”ナグーザーバラ本人が登場しやすくなります！）", "格闘場勝利")
            }
            "vc_battle_naguzabara" -> {
                state.setFlag("naguzabara_defeated", true)
                state.addCount("vc_stars", 4)
                val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(4)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 7)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, avgLv * 2000, 0, 20, "常夜紅城・“紅霧の”ナグーザーバラ撃破賞金")
                state.appendSystem("🐉 “紅霧の”ナグーザーバラ（影武者ドレイク）を撃破！！賞金 1人+${avgLv * 2000}G、〈剣のかけら〉×7、★×4、[♥12]を獲得！（黒剣騎士団とテレサ双方に報告して莫大な報奨を得られます！）", "4大実力者撃破！")
            }
            "vc_battle_p43_killers" -> {
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 10000 / party.size.coerceAtLeast(1), 0, 0, "オシャレ小路制圧戦利品")
                state.appendSystem("🌹 毒茶の殺人住民一味を制圧し、10,000G（分配）と ★×3 を獲得しました！", "制圧完了")
            }
            "vc_battle_p45_walter" -> {
                state.setFlag("walter_killed", true)
                state.addCount("vc_stars", 4)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 5)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 10000 / party.size.coerceAtLeast(1), 0, 10, "“麻薬王”ワルター抹殺＆ティエラ報奨")
                state.appendSystem("🔥 “麻薬王”ワルターと番頭モルデンを撃破し麻薬窟を壊滅させました！[♣20]達成・10,000G＋★×4獲得！（モルガナンシン城の黒剣騎士団に報告すれば貢献度+15点！）", "麻薬王抹殺！")
            }
            "vc_battle_p51_panjagaja" -> {
                state.setFlag("panjagaja_killed", true)
                state.addCount("vc_stars", 6)
                val gold = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 500
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 6)
                ScenarioPartyHelper.grantItem(context, "itm_magic_crystal_20", "魔晶石（20点）", "skill_item", "魔晶石", 4000, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, gold / party.size.coerceAtLeast(1), 0, 0, "ダルクレム神殿制圧財宝")
                state.appendSystem("🪨 “知略の司祭”パンジャ＝ガジャを討ち果たし、旧坑道の奴隷リーダー『クリフ』たちを無事解放！お礼の〈魔晶石（20点）〉、財宝${gold}G、★×6を獲得しました！（聖銀同盟やヘリュクッカへの報告報酬対象！）", "浮遊岩解放！")
            }
            "vc_battle_p53_griffons" -> {
                state.setFlag("griffon_bridge_killed", true)
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 7)
                state.appendSystem("🦅 大運河橋のグリフォンつがいを撃破！★×3 と 〈剣のかけら〉×7 を獲得！（聖銀同盟イオニスに報告すれば20,000G、さらに橋の上で〈運河の渡し舟パスポート〉を購入できます！）", "大運河橋制圧")
            }
            "vc_battle_p56_circus" -> {
                state.setFlag("p56_circus_cleared", true)
                state.addCount("vc_stars", 4)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1000, 0, 0, "ミッション03：ミルタバル神殿サーカス猛獣退治")
                state.appendSystem("⛪ 脱走した猛獣を鎮圧し、神殿から1人 1,000G と ★×4 を受け取りました！ミルタバル神殿奥の『盗賊ギルド』窓口が利用可能になりました！", "ミッション03達成")
            }
            "vc_battle_p61_helyukukka" -> {
                state.setFlag("helyukukka_killed", true)
                state.addCount("vc_stars", 4)
                val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(4)
                placeSpecificParagraphIfNeeded(state, 66)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, avgLv * 500, 0, 0, "ヘリュクッカ討伐戦利品")
                state.appendSystem("📓 “闇から囁くもの”ヘリュクッカを撃破！戦利品に加えて〈ヘリュクッカの黒手帳〉[♠10] を発見し、ユイニーが匿いチェザーリが狙う幼公爵の居場所【66：茨の館】がマップに配置されました！（聖銀同盟でさらに10,000G報告可！）", "黒手帳入手！")
            }
            "vc_battle_p63_raychen" -> {
                state.setFlag("raychen_returned", true)
                state.addCount("vc_stars", 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1500, 0, 0, "ミッション08：レイチェン捜索報酬")
                state.appendNpc("“夜明けの魔女”レイチェン", "無事帰還したタビットの店主", "🔮", "#34D399", "「あはは、薬草採集に夢中で幻獣に追いかけられちゃった！助けてくれてありがとね、お店で特製薬草と占いをいつでも利用して！」")
            }
            "vc_battle_p64_maids" -> {
                state.setFlag("doll_mansion_cleared", true)
                state.addCount("vc_stars", 4)
                placeSpecificParagraphIfNeeded(state, 65)
                val bookGold = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 500
                ScenarioPartyHelper.awardPartyGoldAndExp(context, bookGold / party.size.coerceAtLeast(1), 0, 0, "人形屋敷書斎の古書回収")
                state.appendGm("ホムンクルスのメイド5体を機能停止させ、書斎と2階主寝室から大魔法使いネイサン・レイの〈“奈落の魔域”研究資料〉[◆10] と 〈ネイサン・レイの日記〉[♥27] を発見しました！（★×4、黄金の盾で15,000G／ヨウレルヘで5,000G報告可！）")
            }
            "vc_battle_p65_beneas" -> {
                state.setFlag("beneas_killed", true)
                state.addCount("vc_stars", 4)
                val sawHolder = ScenarioPartyHelper.grantItem(context, "wpn_vc_rotary_saw", "魔動回転ノコギリ", "weapon", "アックス", 4400, 1)
                val sp = ViceCityTables.rollSpecialLoot()
                ScenarioPartyHelper.grantItem(context, sp.itemId, sp.name, sp.kind, sp.subCat, sp.price, 1)
                state.appendGm("ついに“死体収集家”ベネアス・ディケットを討ち果たしました！！証拠の魔斧〈魔動回転ノコギリ〉（${sawHolder}へ追加）と特殊獲得物〈${sp.name}〉、★×4、そして城外への隠し通路[◆29]を発見！（〈黄金の盾〉へ報告すれば懸賞金20,000G！さらに導入2で奪われた大切な人の頭部を取り戻すなら城閣上空の『奈落の魔域』へ向かいましょう！）")
            }
            "vc_battle_p66_edward" -> {
                state.setFlag("edward_trusted", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 50000 / party.size.coerceAtLeast(1), 0, 0, "茨の館の軍資金発見")
                state.appendSystem("⚔ 執事エドワードを打ち破り、館の奥の秘密と軍資金 50,000G を手中に収めました！", "茨の館制圧")
            }
            "vc_battle_mission16_sanrion" -> {
                state.setFlag("mission16_cleared", true)
                state.setFlag("mary_trust", true)
                state.addCount("vc_stars", 4)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 3000, 0, 0, "ミッション16：侍女メアリーのサンリオン護衛報酬")
                state.appendNpc("メアリー", "茨の館の侍女", "🧹", "#34D399", "「あなたたちの強さと誠実さ、心から信頼いたしました……実は館におられますのはモルガナンシン公爵家の最後の末裔、8歳のラピュサリス様なのです。【61：魔神窟】の地下にあるという転移装置を見つけて、ラピュサリス様を街から逃がしていただけませんか！」")
                placeSpecificParagraphIfNeeded(state, 61)
            }
            "vc_battle_abyss_core" -> {
                state.setFlag("abyss_domain_conquered", true)
                val maxLv = party.maxOfOrNull { it.adventurerLevel() } ?: 4
                val shardQty = maxLv + 1
                state.addCount("vc_stars", 11) // 魔域攻略★4 + ヨウレルヘ報告★7
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "強化素材", 200, shardQty)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 30000 / party.size.coerceAtLeast(1), 0, 10, "“奈落の魔域”完全攻略＆ヨウレルヘ研究達成報酬(30,000G)")
                val intro2Note = if (state.count("intro_type", 0) == 2) "\nそして魔域に吸い込まれていた『大切な人の遺体』をついに取り戻し、安らかに弔うことができました（[◆26]達成）！" else ""
                state.appendSystem("💥 〈奈落の核〉を粉砕し、黒鉄城上空の“奈落の魔域”を完全消滅させました！！〈アビスシャード〉×${shardQty}、ヨウレルヘ研究報酬 30,000G、名誉+10点、★×11 を獲得！$intro2Note", "奈落の魔域完全攻略！")
            }
            "vc_battle_ending2_teleporter" -> {
                finishViceCityEnding(
                    context = context,
                    state = state,
                    title = "エンディング2：冒険の国へ（グランゼール魔剣の迷宮へ転移！）",
                    epilogue = "転移先の地下室で待ち構えていた魔動機シャザーレィを打ち砕き、薄暗い石造りの通路を進んだあなたたちは、探索中の冒険者の一団と遭遇した。\n" +
                        "驚くべきことに、転移装置が繋がっていた先は遥か南のブルライト地方――“迷宮王国”グランゼールの『魔剣の迷宮』の地下だったのだ！" +
                        (if (state.flag("lapyusaris_with_party")) "\n隣では救い出した少年公爵ラピュサリス（やカリン）が眩しそうに地上の太陽を見上げている。追手の届かぬこの冒険の国グランゼールから、あなたたちの新たな物語が始まる――！" else "\n悪徳の都ヴァイスシティを生き抜いたあなたたちの前に、冒険の国グランゼールの大迷宮門が広がっている！"),
                    destWorldRegionId = "bullight_granzale",
                    onUiUpdated = {},
                    onExitToWorldMap = onExitToWorldMap ?: {}
                )
            }
            "vc_battle_ending3_guards" -> {
                state.addCount("vc_stars", 5)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 30000 / party.size.coerceAtLeast(1), 0, 20, "チェザーリ追撃部隊からの戦利品(30,000G)")
                finishViceCityEnding(
                    context = context,
                    state = state,
                    title = "エンディング3：古の支配者（ラピュサリス自由への旅立ち）",
                    epilogue = "チェザーリが差し向けた追撃部隊を撃破し、彼らが携えていた30,000ガメルを押収した！\n" +
                        "あなたたちは少年ラピュサリスの小さな手を引き、チェザーリの支配の届かない南の大地（サンリオン街道）へと軽やかに駆け出していった――！【導入3・ラピュサリス救出完全達成！】",
                    destWorldRegionId = "kolgana_sanrion",
                    onUiUpdated = {},
                    onExitToWorldMap = onExitToWorldMap ?: {}
                )
            }
        }
        state.syncPartySheets(party)
    }

    private fun finishViceCityEnding(
        context: Context,
        state: ScenarioRuntimeState,
        title: String,
        epilogue: String,
        destWorldRegionId: String,
        onUiUpdated: () -> Unit,
        onExitToWorldMap: (String) -> Unit
    ) {
        val stars = state.count("vc_stars", 0)
        val monLv = state.count("defeated_monster_lv_sum", 0)
        val finalExp = stars * 200 + monLv * 10 + 1000
        state.setCount("vc_stars", 0)
        state.setCount("defeated_monster_lv_sum", 0)
        ScenarioPartyHelper.awardPartyGoldAndExp(context, 0, finalExp, 15, "『ヴァイスシティ ―悪徳の贄―』エンディング到達精算")

        // オープンワールドの現在地を脱出先（サンリオン または グランゼール！）へ実際に移動！
        RaxiaWorldRepository.setPartyRegion(context, destWorldRegionId)
        RaxiaWorldRepository.appendTravelLog(context, "【ヴァイスシティ完結】$title により現在地が移動しました！")

        state.isCompleted = true
        state.sceneId = "completed"
        state.inDungeonMapMode = false
        state.appendGm(epilogue, "🏆 $title")
        state.appendSystem(
            "🏆 『ヴァイスシティ ―悪徳の贄―』エンディング到達！\n" +
                "・最終★清算＆クリアボーナス経験点: 各PC +${finalExp} EXP ／ 名誉 +15点\n" +
                "・オープンワールド現在地更新: ${if (destWorldRegionId == "bullight_granzale") "“迷宮王国”グランゼール（転移到着！）" else "サンリオン（ビスクーネ河南岸）"}",
            "キャンペーン完結"
        )
        onUiUpdated()
    }

    /**
     * 全滅と死亡、蘇生（PDF p.16-17）：〈帰還のランプ〉／冒険者保険／全滅表1d6＋魔神化に対応
     */
    private fun handleViceCityDefeatAndResurrection(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState
    ) {
        val hasLamp = ScenarioPartyHelper.consumeItem(context, "vc_return_lamp", "帰還のランプ", 1)
        val hasInsurance = state.flag("has_adventurer_insurance")
        val hasSerumRider = state.flag("has_demon_serum_rider")
        val daysLost = (Random.nextInt(1, 7) + 1) / 2
        advanceViceHours(context, state, daysLost * 24)
        restAndFeedParty(context, party, state, 0)

        when {
            hasLamp -> {
                state.currentRoomId = "FIXED_A"
                state.addCount("guild_debt", 10000)
                state.appendSystem("🕯 〈帰還のランプ〉が輝き、所持品を一切失うことなく新市街地へ死体が転移して安全に蘇生されました！（${daysLost}日経過・蘇生借金+10,000G）", "帰還のランプ蘇生")
            }
            hasInsurance -> {
                state.currentRoomId = "FIXED_A"
                state.setFlag("has_adventurer_insurance", false)
                if (hasSerumRider) {
                    state.setFlag("has_demon_serum_rider", false)
                    applyPcDemonization(context, state, party.first(), "〈魔神化血清〉特約による蘇生")
                    state.appendSystem("💉 冒険者保険＋〈魔神化血清〉特約により、借金なしで〈黄金の盾〉にて蘇生しました！（保険失効・代表者が1段階魔神化）", "血清特約蘇生")
                } else {
                    state.addCount("guild_debt", party.size * 10000)
                    state.appendSystem("🛡 『冒険者保険』により所持品を失うことなく〈黄金の盾〉で回収・蘇生されました！（${daysLost}日経過・保険失効）", "冒険者保険蘇生")
                }
            }
            else -> {
                val roll = Random.nextInt(1, 7)
                if (roll == 1) {
                    val blk = placeSpecificParagraphIfNeeded(state, 24) ?: "FIXED_A"
                    state.currentRoomId = blk
                    applyPcDemonization(context, state, party.first(), "全滅表[1]処刑台公園での謎の蘇生")
                } else {
                    state.currentRoomId = "FIXED_A"
                    state.addCount("guild_debt", 10000)
                    state.appendSystem("💀 全滅しましたが冒険者に拾われ、〈黄金の盾〉で蘇生されました（全滅表出目[$roll]・${daysLost}日経過・借金+10,000G）。〈黄金の盾〉で『冒険者保険』に入っておくと安心です！", "蘇生完了")
                }
            }
        }
        state.sceneId = "city_explore"
        state.inDungeonMapMode = true
    }

    private fun applyPcDemonization(
        context: Context,
        state: ScenarioRuntimeState,
        pc: CharacterSheet,
        cause: String
    ) {
        val (ab, part) = ViceCityTables.rollDemonization()
        val totalPts = state.addCount("demon_pts_${pc.id}", ab.influencePoints)
        val noteAppend = " [魔神化:${ab.name}($part/影響$totalPts)]" + (if (ab.sheetAtModTag.isNotBlank()) " ${ab.sheetAtModTag}" else "")
        val latest = CharacterRepository.loadAll(context).firstOrNull { it.id == pc.id } ?: pc
        if (!latest.statusEffectNote.contains(ab.name)) {
            CharacterRepository.upsert(context, latest.copy(statusEffectNote = (latest.statusEffectNote + noteAppend).trim()))
        }
        val warn = if (totalPts >= 5) "\n⚠【警告】魔神化影響点が5点に達し、肉体と精神が魔神へと変貌しようとしています！" else "（現在魔神化影響点: ${totalPts}/5点）"
        state.appendSystem(
            "😈 【魔神化発生（$cause）】${pc.characterName} の『$part』が変異し、魔神化能力【${ab.name}】（${ab.summary}）を獲得しました！$warn",
            "魔神化！"
        )
    }

    private fun restAndFeedParty(
        context: Context,
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        hours: Int
    ) {
        if (hours > 0) advanceViceHours(context, state, hours)
        state.setCount("hours_awake", 0)
        state.setCount("hunger_penalty", 0)
        state.setFlag("ate_meal_today", true)
        party.forEach { pc ->
            val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            state.pcStatuses[pc.id] = cur.copy(currentHp = pc.maxHp(), currentMp = pc.maxMp())
        }
    }

    private fun consumeCombinedShards(context: Context, totalNeeded: Int) {
        var rem = totalNeeded
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val sw = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")
        if (sw > 0) {
            val take = minOf(sw, rem)
            ScenarioPartyHelper.consumeItem(context, "gear_dx_sword_shard", "剣のかけら", take)
            rem -= take
        }
        if (rem > 0) {
            ScenarioPartyHelper.consumeItem(context, "gear_dx_abyss_shard", "アビスシャード", rem)
        }
    }
}
