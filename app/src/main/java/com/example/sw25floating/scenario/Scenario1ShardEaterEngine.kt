package com.example.sw25floating.scenario

import com.example.sw25floating.ui.StyledChoiceDialog
import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterSheet
import kotlin.math.ceil
import kotlin.random.Random

/**
 * 公式シナリオ①『魔剣の迷宮〈欠片喰らい〉の冒険』（『冒険の国グランゼール』p.44〜65 完全準拠）
 * - 推奨Lv.2〜3 ／ 迷宮探索シナリオ（全18エリア A〜P2＋地下2階門番の間・全18ギミック）
 * - 5つのギルド依頼＋トレイズ遺品ボーナス、白地図(200G)、入迷料500G/人(前払い/後払い)、
 *   星の真鍮鍵パズル(★・★★・★★★を組み合わせて★★★/★★★★/★★★★★を解錠＆回収再利用)、
 *   迷宮の案内人(剣のかけら1個で6種の恩恵)、ジョージ救出フェロー加入、ルイーズ生存(1回目)/餓死(2回目以降)に完全対応
 */
object Scenario1ShardEaterEngine {

    val FLOOR_SPEC: DungeonFloorSpec = DungeonFloorSpec(
        floorId = "shard_eater_b1",
        title = "魔剣の迷宮〈欠片喰らい〉地下1階〜B2F門番の間",
        rooms = listOf(
            DungeonRoomNode("A", "A", "迷宮の玄関", 300, 880, "🚪", environment = "屋内"),
            DungeonRoomNode("B", "B", "粘菌の広間", 300, 720, "🍄", environment = "自然"),
            DungeonRoomNode("C", "C", "炎の通路", 500, 880, "🔥", environment = "屋内"),
            DungeonRoomNode("D", "D", "魔剣の間", 180, 560, "⚔", environment = "屋内"),
            DungeonRoomNode("E1", "E1", "西の牢獄", 60, 480, "⛓", environment = "屋内"),
            DungeonRoomNode("E2", "E2", "東の牢獄", 60, 610, "📦", environment = "屋内"),
            DungeonRoomNode("F", "F", "茨の庭園", 60, 760, "🌹", environment = "自然"),
            DungeonRoomNode("G", "G", "危険なT字路", 500, 660, "🏹", environment = "屋内"),
            DungeonRoomNode("H", "H", "迷宮の通路", 500, 775, "🏕", environment = "屋内"),
            DungeonRoomNode("I", "I", "木箱のT字路", 690, 880, "📦", environment = "屋内"),
            DungeonRoomNode("J", "J", "拝廊", 835, 880, "👻", environment = "屋内"),
            DungeonRoomNode("K", "K", "ライフォス礼拝堂", 940, 740, "🕯", environment = "屋内"),
            DungeonRoomNode("L", "L", "地下水道岸辺", 200, 380, "💧", environment = "自然"),
            DungeonRoomNode("M", "M", "粘菌の地下水道", 380, 300, "🍄", environment = "自然"),
            DungeonRoomNode("N", "N", "骨散乱の水道", 570, 300, "🦴", environment = "自然"),
            DungeonRoomNode("O", "O", "巨獣の巣", 760, 340, "🦖", environment = "自然"),
            DungeonRoomNode("P1", "P1", "袋小路(ハルーラ像)", 720, 660, "🗽", environment = "屋内"),
            DungeonRoomNode("P2", "P2", "隠し通路(イーヴ像)", 780, 500, "🛡", isSecretUntilFound = true, isDarkZone = true, environment = "屋内"),
            DungeonRoomNode("B2F", "B2F", "地下2階・門番の間", 940, 500, "👑", isSecretUntilFound = true, environment = "屋内")
        ),
        edges = listOf(
            DungeonDoorEdge("#1", "A", "B", "#1 北側の扉（鉄塊の罠）", DoorLockKind.NONE),
            DungeonDoorEdge("e_ac", "A", "C", "東回廊", DoorLockKind.NONE),
            DungeonDoorEdge("#2", "B", "D", "#2 西の施錠扉", DoorLockKind.NORMAL_LOCK),
            DungeonDoorEdge("#3", "B", "G", "#3 東の施錠扉", DoorLockKind.NORMAL_LOCK),
            DungeonDoorEdge("e_ci", "C", "I", "炎の壁の先", DoorLockKind.NONE),
            DungeonDoorEdge("#4", "D", "E1", "#4 牢獄通路の扉", DoorLockKind.NONE),
            DungeonDoorEdge("e_e1_e2", "E1", "E2", "牢獄前廊下", DoorLockKind.NONE),
            DungeonDoorEdge("e_e2_f", "E2", "F", "南の庭園口", DoorLockKind.NONE),
            DungeonDoorEdge("#5", "D", "L", "#5 北の大理石扉(★★★)", DoorLockKind.MARBLE_STAR_3, requiredStars = 3),
            DungeonDoorEdge("e_gh", "G", "H", "南通路", DoorLockKind.NONE),
            DungeonDoorEdge("e_hi", "H", "I", "南突き当たりT字路", DoorLockKind.NONE),
            DungeonDoorEdge("#11", "G", "P1", "#11 東通路（落とし穴）", DoorLockKind.PITFALL_HAZARD),
            DungeonDoorEdge("e_ij", "I", "J", "東の拝廊へ", DoorLockKind.NONE),
            DungeonDoorEdge("#13", "J", "K", "#13 両開きの大扉(★★★★)", DoorLockKind.MARBLE_STAR_4, requiredStars = 4),
            DungeonDoorEdge("e_lm", "L", "M", "地下水路東へ", DoorLockKind.NONE),
            DungeonDoorEdge("e_mn", "M", "N", "地下水路奥へ", DoorLockKind.NONE),
            DungeonDoorEdge("e_no", "N", "O", "巨獣の巣穴へ", DoorLockKind.NONE),
            DungeonDoorEdge("#14", "O", "P2", "#14 南壁の隠し扉", DoorLockKind.HIDDEN_DOOR, isSecretEdge = true),
            DungeonDoorEdge("#15_warp", "P1", "P2", "#15/#16 神像転移", DoorLockKind.HIDDEN_DOOR, isSecretEdge = true),
            DungeonDoorEdge("#17", "P2", "B2F", "#17 大理石の扉(★★★★★)", DoorLockKind.MARBLE_STAR_5, requiredStars = 5, isSecretEdge = true)
        )
    )

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (state.chatHistory.isNotEmpty()) return

        state.sceneId = "guild_intro"
        state.inDungeonMapMode = false
        state.appendGm(
            "ここはアルフレイム大陸ブルライト地方、ディガッド山脈の麓に栄える“迷宮王国”グランゼール。\n" +
                "全長200mの「女神の巨像」が見下ろす中央迷宮街区――大迷宮門のすぐ向かいにある冒険者ギルド〈女神の微笑み亭〉女神前広場支部の扉を、あなたたちは開けました。",
            "📖 導入：迷宮王国グランゼール"
        )
        state.appendNpc(
            name = "ジャクリーン・シールズ",
            title = "〈女神の微笑み亭〉女神前広場支部・受付嬢",
            emoji = "💁‍♀️",
            colorHex = "#38BDF8",
            speech = "「ようこそ〈女神の微笑み亭〉女神前広場支部へ！私、受付担当のジャクリーン・シールズです。\n" +
                "今日はちょうど、皆さんの実力にぴったりの魔剣の迷宮――『〈欠片喰らい〉』に関する依頼が5件も届いているんですよ！」"
        )

        val hasLicense = ScenarioPartyHelper.countItem(party, "grz_adventurer_license", "グランゼール冒険者証") > 0
        if (!hasLicense) {
            val holder = ScenarioPartyHelper.grantItem(
                context,
                "grz_adventurer_license",
                "グランゼール冒険者証",
                "gear",
                "冒険道具",
                0,
                party.size
            )
            state.appendSystem(
                "📜 初回登録無料！パーティ全員分の〈グランゼール冒険者証〉×${party.size} が発行されました（代表所持: ${holder}）。",
                "冒険者証発行"
            )
        }
    }

    fun hasWhiteMap(party: List<CharacterSheet>, state: ScenarioRuntimeState): Boolean =
        state.flag("bought_white_map") ||
            ScenarioPartyHelper.countItem(party, "grz_white_map_b1", "迷宮〈欠片喰らい〉地下1階の白地図") > 0

    /**
     * 現在手元（どの扉にも挿しっぱなしにしていない）にある星の鍵一覧を返す (例: [1, 2, 2, 3])
     */
    fun availableLooseStarKeys(party: List<CharacterSheet>, state: ScenarioRuntimeState): List<Int> {
        val total1 = ScenarioPartyHelper.countItem(party, "grz_star_key_1", "★の鍵")
        val total2 = ScenarioPartyHelper.countItem(party, "grz_star_key_2", "★★の鍵")
        val total3 = ScenarioPartyHelper.countItem(party, "grz_star_key_3", "★★★の鍵")
        val used = state.insertedStarKeys.values.flatten()
        val rem1 = (total1 - used.count { it == 1 }).coerceAtLeast(0)
        val rem2 = (total2 - used.count { it == 2 }).coerceAtLeast(0)
        val rem3 = (total3 - used.count { it == 3 }).coerceAtLeast(0)
        val out = mutableListOf<Int>()
        repeat(rem1) { out.add(1) }
        repeat(rem2) { out.add(2) }
        repeat(rem3) { out.add(3) }
        return out
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")
        val mush = ScenarioPartyHelper.countItem(party, "grz_medicinal_mushroom", "薬用キノコ")
        val meat = ScenarioPartyHelper.countItem(party, "grz_aged_meat", "熟成肉の塊")
        val looseKeys = availableLooseStarKeys(party, state).joinToString("") {
            when (it) { 1 -> "[★]"; 2 -> "[★★]"; else -> "[★★★]" }
        }.ifBlank { "なし" }
        val qDone = completedQuestCount(party, state)
        return "探索${state.diveCount}回目 ｜ 達成依頼:${qDone}/5 ｜ 鍵:${looseKeys} ｜ 🍄キノコ:${mush} ｜ 🍖肉:${meat} ｜ ✨かけら:${shards}"
    }

    fun completedQuestCount(party: List<CharacterSheet>, state: ScenarioRuntimeState): Int {
        var c = 0
        val mush = ScenarioPartyHelper.countItem(party, "grz_medicinal_mushroom", "薬用キノコ")
        if (mush >= 5 || state.flag("quest1_reported")) c++
        if (ScenarioPartyHelper.countItem(party, "grz_floral_jezail", "花柄のジェザイル") > 0 || state.flag("quest2_reported")) c++
        if (state.flag("louise_rescued_alive") || state.flag("louise_corpse_recovered") || state.flag("quest3_reported")) c++
        if (ScenarioPartyHelper.countItem(party, "grz_holy_silver_candlestick", "聖銀の燭台") > 0 || state.flag("quest4_reported")) c++
        if (ScenarioPartyHelper.countItem(party, "grz_ancient_pebble", "古代文字の小石") > 0 || state.flag("quest5_reported")) c++
        return c
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val choices = mutableListOf<ScenarioChoiceOption>()

        when (state.sceneId) {
            "guild_intro" -> {
                if (!state.flag("heard_5_quests")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "ask_quests", "💬", "5件の依頼内容と報酬を詳しく聞く",
                            "「〈欠片喰らい〉の5件の依頼、詳しく教えてくれ！」",
                            "薬用キノコ・ジェザイル・ルイーズ捜索・ファントム・古代文字の小石", "primary"
                        )
                    )
                }
                if (!state.flag("heard_labyrinth_rules")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "ask_rules", "💬", "〈欠片喰らい〉の入迷料と魔剣の掟について聞く",
                            "「大迷宮門の探索料や、〈欠片喰らい〉の特徴を知っておきたい」",
                            "入迷料1人500G（前払い/後払い）・迷宮の案内人について", "sub"
                        )
                    )
                }
                if (!hasWhiteMap(party, state)) {
                    choices.add(
                        ScenarioChoiceOption(
                            "buy_white_map", "🗺", "『地下1階の白地図』（200G）を購入する",
                            "「先に『地下1階の白地図』を200Gで買っておこう」",
                            "パーティ資金計 ${ScenarioPartyHelper.totalPartyGold(party)}G → マップ全域の部屋配置が判明！", "check"
                        )
                    )
                }
                val entryCost = party.size * 500
                choices.add(
                    ScenarioChoiceOption(
                        "enter_prepay", "🚪", "入迷料（計${entryCost}G）を前払いして迷宮へ出発！",
                        "「入迷料${entryCost}Gを前払いするよ。いざ〈欠片喰らい〉へ出発だ！」",
                        "1人500G×${party.size}名（帰還時の支払い不要）", "primary"
                    )
                )
                choices.add(
                    ScenarioChoiceOption(
                        "enter_postpay", "🚪", "入迷料を「帰還後の後払い」にして迷宮へ出発！",
                        "「冒険者証を提示して、入迷料は帰還後に報酬から精算しよう！」",
                        "手持ち資金を温存して突入可能（帰還時に計${entryCost}G精算）", "move"
                    )
                )
            }

            "guild_intermission" -> {
                choices.add(
                    ScenarioChoiceOption(
                        "reenter_postpay", "🚪", "準備完了！再び〈欠片喰らい〉へ再突入する（${state.diveCount}回目）",
                        "「装備と体調を整えた。もう一度〈欠片喰らい〉へ挑もう！」",
                        "入迷料500G/人（後払い可）・残りの未達成依頼を攻略", "primary"
                    )
                )
                if (!hasWhiteMap(party, state)) {
                    choices.add(
                        ScenarioChoiceOption(
                            "buy_white_map", "🗺", "『地下1階の白地図』（200G）を購入する",
                            "「次は迷わないよう白地図（200G）を買っておこう」",
                            "地下1階の構造をマップに表示", "check"
                        )
                    )
                }
                choices.add(
                    ScenarioChoiceOption(
                        "finish_campaign", "🏆", "今回の冒険をここで完了し、最終報酬を受け取る",
                        "「ここまでの成果で正式に依頼完了としよう。精算をお願いするよ、ジャクリーン！」",
                        "達成依頼報酬・経験点・名誉点を最終確定", "warn"
                    )
                )
            }

            "completed" -> {
                choices.add(
                    ScenarioChoiceOption(
                        "replay_reset", "🔄", "シナリオを最初からもう一度遊ぶ（周回プレイ）",
                        "", "進行状況をリセットして再挑戦（現在のPC成長は維持）", "sub"
                    )
                )
            }

            "dungeon" -> {
                buildDungeonRoomChoices(party, state, choices)
            }
        }
        return choices
    }

    private fun buildDungeonRoomChoices(
        party: List<CharacterSheet>,
        state: ScenarioRuntimeState,
        choices: MutableList<ScenarioChoiceOption>
    ) {
        when (state.currentRoomId) {
            "A" -> {
                if ("#1" !in state.disarmedTraps && !state.flag("door1_opened")) {
                    if (!state.flag("door1_trap_found")) {
                        choices.add(
                            ScenarioChoiceOption(
                                "a_search_door1", "🎲", "#1 北の扉を調べる［探索判定 DC9 / パーティ全体］",
                                "「まずは北の扉に罠がないか慎重に調べてみよう」",
                                "屋内探索：誰か1人が目標値9以上で罠発見", "check"
                            )
                        )
                    } else {
                        choices.add(
                            ScenarioChoiceOption(
                                "a_disarm_door1", "🎲", "#1 鉄塊の罠を解除する［解除判定 DC8 / 代表者1名］",
                                "「天井の鉄塊ワイヤーを外すぞ。手元を照らしてくれ！」",
                                "解除成功で安全通過＋鉄塊(50G相当)回収", "check"
                            )
                        )
                    }
                    choices.add(
                        ScenarioChoiceOption(
                            "a_open_door1_raw", "🚪", "#1 北の扉をそのまま開けて B:粘菌の広間 へ進む",
                            "「北の扉を押し開けて広間へ進もう！」",
                            "未解除の罠がある場合は作動に注意", "move"
                        )
                    )
                } else {
                    choices.add(ScenarioChoiceOption("move_B", "🚪", "北：B『粘菌の広間』へ進む", "", "解錠・安全確保済", "move"))
                }
                choices.add(ScenarioChoiceOption("move_C", "🚪", "東：C『炎の通路』へ進む", "", "東側回廊ルート", "move"))
                choices.add(
                    ScenarioChoiceOption(
                        "exit_to_guild", "🏛", "大迷宮門から地上へ帰還し、〈女神の微笑み亭〉へ戻る",
                        "「いったん大迷宮門から地上へ引き揚げてギルドへ報告しよう！」",
                        "達成済み依頼の報告・中間成長・完全回復が可能", "warn"
                    )
                )
            }

            "B" -> {
                if (!state.flag("b_lore_checked")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "b_lore_check", "🎲", "広間の粘菌の正体を探る［見識DC10 or 病気知識DC9 / 全員］",
                            "「この湿った胞子……ただのカビじゃないぞ、調べてみよう」",
                            "腐肺病の性質と薬用キノコの効果を看破", "check"
                        )
                    )
                }
                val harvestedB = state.count("mushrooms_b", 0)
                if (harvestedB < 9) {
                    choices.add(
                        ScenarioChoiceOption(
                            "b_harvest_mushrooms", "🍄", "粘菌の中から〈薬用キノコ〉を探す［自然探索 / 全員］",
                            "「胞子に気をつけながら薬用キノコを採取しよう！」",
                            "残り最大${9 - harvestedB}個（10分滞在につき全員に腐肺病の生命抵抗DC9発生）", "check"
                        )
                    )
                }
                // #2 West door to D
                if ("#2" !in state.unlockedDoors) {
                    choices.add(
                        ScenarioChoiceOption(
                            "unlock_door_2", "🎲", "#2 西の扉を解錠する［解除DC9(代表者) or 魔法アンロック］",
                            "「西の扉に鍵がかかっている。開けてみよう」",
                            "D:魔剣の間へ続く扉", "check"
                        )
                    )
                } else {
                    choices.add(ScenarioChoiceOption("move_D", "🚪", "西：D『魔剣の間』へ進む", "", "#2 解錠済", "move"))
                }
                // #3 East door to G
                if ("#3" !in state.unlockedDoors) {
                    choices.add(
                        ScenarioChoiceOption(
                            "unlock_door_3", "🎲", "#3 東の扉を解錠する［解除DC9(代表者) or 魔法アンロック］",
                            "「東側の扉の鍵を開けるぞ」",
                            "G:危険なT字路へ続く扉", "check"
                        )
                    )
                } else {
                    choices.add(ScenarioChoiceOption("move_G", "🚪", "東：G『危険なT字路』へ進む", "", "#3 解錠済", "move"))
                }
                choices.add(ScenarioChoiceOption("move_A", "🚪", "南：A『迷宮の玄関』へ戻る", "", "", "move"))
            }

            "C" -> {
                if (!state.flag("c_fire_checked")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "c_resist_fire", "🎲", "燃え盛る炎の壁を見極める［精神抵抗 DC10 / パーティ個別］",
                            "「通路を塞ぐ炎から熱気を感じない……幻影かもしれない、集中しろ！」",
                            "見破った仲間が助言すれば再挑戦+2／ドワーフ［炎身］は無傷", "check"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_I", "🚪", "東：炎の壁を越えて I『木箱のT字路』へ進む", "", "未看破メンバーは2d+8炎魔法D(ドワーフ無効)", "move"))
                choices.add(ScenarioChoiceOption("move_A", "🚪", "西：A『迷宮の玄関』へ戻る", "", "", "move"))
            }

            "D" -> {
                val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")
                choices.add(
                    ScenarioChoiceOption(
                        "d_talk_guide", "💬", "台座の魔剣『迷宮の案内人』と対話する（所持かけら:${shards}個）",
                        "「あんたがこの迷宮の魔剣〈欠片喰らい〉の案内人かい？」",
                        "〈剣のかけら〉1個につきHP/MP全快・武器強化・解錠など6種の恩恵", "primary"
                    )
                )
                if (!state.flag("d_listened_door4")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "d_listen_door4", "🎲", "#4 西の扉に聞き耳を立てる［聞き耳 DC9 / パーティ全体］",
                            "「西の扉の向こうから何か音がしないか？」",
                            "扉の先の気配を探る", "check"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_E1", "🚪", "西：#4 扉を開けて E1『西の牢獄』へ進む", "", "", "move"))
                if ("#5" in state.unlockedDoors) {
                    choices.add(ScenarioChoiceOption("move_L", "🚪", "北：#5 大理石扉(★★★)の先 L『地下水道岸辺』へ", "", "解錠済", "move"))
                    choices.add(ScenarioChoiceOption("reclaim_key_5", "🔑", "#5 大理石扉から星の鍵を引き抜いて回収する", "", "他の大理石扉へ使い回せます", "sub"))
                } else {
                    choices.add(ScenarioChoiceOption("star_door_5", "🔑", "#5 北の大理石扉（★★★）に星の鍵を差し込む", "", "合計★3になるよう鍵を組み合わせ", "check"))
                }
                choices.add(ScenarioChoiceOption("move_B", "🚪", "東：B『粘菌の広間』へ戻る", "", "", "move"))
            }

            "E1" -> {
                if ("#6" !in state.unlockedDoors) {
                    choices.add(
                        ScenarioChoiceOption(
                            "e1_talk_george", "💬", "鉄格子の奥で眠る男（ジョージ）に声をかける",
                            "「おい、こんな牢屋の中で何をしてるんだ！？」",
                            "茨の庭園の罠で捕らわれた戦士ジョージ・ハボック", "primary"
                        )
                    )
                    choices.add(
                        ScenarioChoiceOption(
                            "unlock_door_6", "🎲", "#6 西の牢の魔法鍵を解錠する［アンロック魔法 or キー消費解除DC10］",
                            "「待っていろ、今その魔法錠を開けてやる！」",
                            "救出してE2の装備を返せばフェローとして同行＋剣のかけら×4！", "check"
                        )
                    )
                } else if (!state.flag("george_rewarded")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "e1_give_george_gear", "🤝", "ジョージに装備を返してフェロー同行を頼む",
                            "「東の牢からあんたの装備を取り戻したぞ、ジョージ！」",
                            "E2解錠済みなら〈剣のかけら〉×4獲得＆Lv3戦士フェロー加入！", "primary"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_E2", "🚪", "南：E2『東の牢獄』の前へ移動", "", "", "move"))
                choices.add(ScenarioChoiceOption("move_D", "🚪", "東：D『魔剣の間』へ戻る", "", "", "move"))
            }

            "E2" -> {
                if ("#7" !in state.unlockedDoors) {
                    choices.add(
                        ScenarioChoiceOption(
                            "unlock_door_7", "🎲", "#7 東の牢（装備保管牢）の魔法鍵を解錠する［DC10 / アンロック］",
                            "「こっちの牢に装備一式が転移させられているな。開けよう！」",
                            "ジョージの装備一式（または自分たちが転移された際の装備）を回収", "check"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_F", "🚪", "南：F『茨の庭園』へ進む", "", "自然環境エリア", "move"))
                choices.add(ScenarioChoiceOption("move_E1", "🚪", "北：E1『西の牢獄』の前へ戻る", "", "", "move"))
            }

            "F" -> {
                if ("F" !in state.clearedRooms) {
                    choices.add(
                        ScenarioChoiceOption(
                            "f_battle_thorns", "⚔", "襲いかかるダンシングソーンを迎撃する！",
                            "「茨が動き出したぞ、武器を構えろ！」",
                            "危険感知［自然DC10］後に戦闘画面へ突入", "combat"
                        )
                    )
                } else {
                    val fMush = state.count("mushrooms_f", 0)
                    if (fMush < 6) {
                        choices.add(
                            ScenarioChoiceOption(
                                "f_harvest_mushrooms", "🍄", "庭園の株元から〈薬用キノコ〉を探す［自然探索 / 全員］",
                                "「粘菌のない安全な庭園だ。薬用キノコを採っていこう！」",
                                "残り最大${6 - fMush}個（腐肺病リスクなし！）", "check"
                            )
                        )
                    }
                    choices.add(
                        ScenarioChoiceOption(
                            "f_inspect_statue", "🎲", "#8 黄金の彫像を鑑定・調査する［宝物鑑定DC8 / 罠感知DC14］",
                            "「見事な黄金像だ……だが妙に無防備すぎないか？」",
                            "不用意に触れると転移罠の危険あり", "check"
                        )
                    )
                    choices.add(
                        ScenarioChoiceOption(
                            "f_drink_spring", "💧", "#9 妖精の泉の水を一口飲む［代表者1名］",
                            "「澄んだ妖精の泉だ。一口飲んでみよう」",
                            "1回目:生命B+1/精神B-1、2回目:精神B元通り、3回目:全て元通り", "sub"
                        )
                    )
                    choices.add(ScenarioChoiceOption("move_E2", "🚪", "北：E2『東の牢獄』へ戻る", "", "", "move"))
                }
            }

            "G" -> {
                if ("G" !in state.clearedRooms) {
                    choices.add(
                        ScenarioChoiceOption(
                            "g_fight_archers", "⚔", "#10 木人形の射手を破壊して突破する！",
                            "「通路の奥から自動ボウガンが狙っている！一気に踏み込んで壊すぞ！」",
                            "木人形の射手×${ceil(party.size / 2.0).toInt()}体（常に先制射撃）", "combat"
                        )
                    )
                    choices.add(ScenarioChoiceOption("move_B", "🚪", "西：射程外へ退いて B『粘菌の広間』へ戻る", "", "", "move"))
                } else {
                    if (!state.flag("g_pit_bridged")) {
                        val hasLadder = ScenarioPartyHelper.countItem(party, "grz_metal_ladder", "金属製のハシゴ") > 0
                        if (hasLadder) {
                            choices.add(
                                ScenarioChoiceOption(
                                    "g_bridge_ladder", "🪜", "#11 東通路の落とし穴に〈金属製のハシゴ〉を架ける",
                                    "「拝廊で見つけた金属製のハシゴを渡せば安全に通れるぞ！」",
                                    "以後P1へ無傷・判定なしで往復可能！", "primary"
                                )
                            )
                        }
                        if (!state.flag("g_pit_found")) {
                            choices.add(
                                ScenarioChoiceOption(
                                    "g_search_pit", "🎲", "東の通路の床を慎重に調べる［屋内探索 DC10 / 全員］",
                                    "「木人形の先の床が怪しい。足元を調べながら進もう」",
                                    "#11 落とし穴の有無を確認", "check"
                                )
                            )
                        } else if (!state.flag("g_pit_bottom_looted")) {
                            choices.add(
                                ScenarioChoiceOption(
                                    "g_explore_pit_bottom", "🎲", "ロープを使って落とし穴の底（深さ5m）を探索する［自然探索 DC10］",
                                    "「ロープを垂らして穴の底に何か落ちていないか調べてみよう！」",
                                    "重要な鍵やキノコが眠っている可能性＋腐肺病抵抗DC9", "check"
                                )
                            )
                        }
                        choices.add(
                            ScenarioChoiceOption(
                                "move_P1_via_pit", "🚪", "東：落とし穴を越えて P1『袋小路(ハルーラ像)』へ進む",
                                "「気をつけて東の袋小路へ渡ろう！」",
                                if (state.flag("g_pit_found")) "発見済：ロープ/跳躍判定で横断" else "未確認のまま前進（先頭2名罠回避DC14）",
                                "move"
                            )
                        )
                    } else {
                        if (!state.flag("g_pit_bottom_looted")) {
                            choices.add(
                                ScenarioChoiceOption(
                                    "g_explore_pit_bottom", "🎲", "ハシゴの下（落とし穴の底）を降りて調べる［自然探索 DC10］",
                                    "「念のため落とし穴の底も調べておこう！」",
                                    "〈★★★の鍵〉＋〈薬用キノコ〉×2の発見チャンス", "check"
                                )
                            )
                        }
                        choices.add(ScenarioChoiceOption("move_P1", "🚪", "東：ハシゴを渡って P1『袋小路(ハルーラ像)』へ", "", "ハシゴ架橋済・安全", "move"))
                    }
                    choices.add(ScenarioChoiceOption("move_H", "🚪", "南：H『迷宮の通路（冒険者ミック＆アマリア）』へ", "", "", "move"))
                    choices.add(ScenarioChoiceOption("move_B", "🚪", "西：B『粘菌の広間』へ戻る", "", "", "move"))
                }
            }

            "H" -> {
                choices.add(
                    ScenarioChoiceOption(
                        "h_talk_free", "💬", "先輩冒険者ミック＆アマリアと情報交換する（無料ヒント）",
                        "「やあ、先に入っていたのかい？迷宮の様子を教えてくれ！」",
                        "神像の転移・拝廊の亡霊・巨獣ディノスの噂", "primary"
                    )
                )
                choices.add(
                    ScenarioChoiceOption(
                        "h_buy_tips", "💰", "詳しい攻略情報を買い取る（1件50G）",
                        "「50G払うよ。とっておきの攻略情報を頼む！」",
                        "全4件の詳細ヒントを選択購入", "sub"
                    )
                )
                val soldMeat = state.count("meat_bought_h", 0)
                if (soldMeat < 5) {
                    choices.add(
                        ScenarioChoiceOption(
                            "h_buy_meat", "🍖", "〈熟成肉の塊〉を200Gで譲ってもらう（残り${5 - soldMeat}個）",
                            "「その旨そうな熟成肉、200Gで1つ分けてくれ！」",
                            "巨獣ディノスを1R無力化できる特効アイテム", "check"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_G", "🚪", "北：G『危険なT字路』へ進む", "", "", "move"))
                choices.add(ScenarioChoiceOption("move_I", "🚪", "南：I『木箱があるT字路』へ進む", "", "", "move"))
            }

            "I" -> {
                if (!state.flag("i_box_looted")) {
                    if (!state.flag("i_box_searched")) {
                        choices.add(
                            ScenarioChoiceOption(
                                "i_search_box", "🎲", "#12 木製の箱に罠がないか調べる［屋内探索 DC10 / 全員］",
                                "「通路の真ん中に置かれた木箱……怪しいな、罠を調べよう」",
                                "毒ガス罠の有無を確認", "check"
                            )
                        )
                    } else if ("#12" !in state.disarmedTraps) {
                        choices.add(
                            ScenarioChoiceOption(
                                "i_disarm_box", "🎲", "#12 木箱の毒ガス罠を解除して開ける［解除 DC10 / 代表者1名］",
                                "「毒ガス噴出管を慎重に外してから蓋を開けるぞ！」",
                                "失敗時はパーティ全員に毒ガス生命抵抗DC10", "check"
                            )
                        )
                    }
                    choices.add(
                        ScenarioChoiceOption(
                            "i_open_box_direct", "📦", "#12 木製の箱を開けて中身を回収する",
                            "「よし、木箱を開けて中身を確かめよう！」",
                            "〈★の鍵〉と金貨が眠る木箱", "primary"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_H", "🚪", "北：H『迷宮の通路』へ進む", "", "", "move"))
                choices.add(ScenarioChoiceOption("move_J", "🚪", "東：J『拝廊』へ進む", "", "", "move"))
                choices.add(ScenarioChoiceOption("move_C", "🚪", "西：C『炎の通路』へ進む", "", "", "move"))
            }

            "J" -> {
                if (!state.flag("j_searched_ladder")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "j_search_room", "🎲", "拝廊の柱の陰を探索する［屋内探索 DC9 / パーティ全体］",
                            "「礼拝堂の手前の拝廊だ。使える物がないか探してみよう」",
                            "〈金属製のハシゴ〉発見チャンス", "check"
                        )
                    )
                }
                if ("#13" in state.unlockedDoors) {
                    choices.add(ScenarioChoiceOption("move_K", "⚔", "北：#13 大扉(★★★★)の先 K『ライフォス礼拝堂』へ突入！", "", "ファントム＆ドライコープス決戦の間", "combat"))
                    choices.add(ScenarioChoiceOption("reclaim_key_13", "🔑", "#13 両開きの大扉から星の鍵を引き抜いて回収する", "", "他の扉へ再利用可能", "sub"))
                } else {
                    choices.add(ScenarioChoiceOption("star_door_13", "🔑", "#13 両開きの大扉（★★★★）に星の鍵を差し込む", "", "★+★★★ または ★★+★★ で解錠", "check"))
                }
                choices.add(ScenarioChoiceOption("move_I", "🚪", "西：I『木箱のT字路』へ戻る", "", "", "move"))
            }

            "K" -> {
                if ("K" !in state.clearedRooms) {
                    choices.add(
                        ScenarioChoiceOption(
                            "k_fight_phantom", "⚔", "礼拝堂の主『ファントム＆ドライコープス』と戦闘開始！",
                            "「始祖神の礼拝堂を穢す不死者ども、ここで浄化してやる！」",
                            "ファントム(剣のかけら5個強化)＋ドライコープス×${ceil(party.size / 2.0).toInt()}", "combat"
                        )
                    )
                } else {
                    if (!state.flag("k_searched_altar")) {
                        choices.add(
                            ScenarioChoiceOption(
                                "k_search_altar", "🎲", "浄化した祭壇の奥を探索する［屋内探索 DC10 / 全員］",
                                "「燭台は回収したぞ！祭壇の隠し引き出しも調べてみよう」",
                                "2d×500G＋〈★★の鍵〉発見チャンス！", "check"
                            )
                        )
                    }
                    choices.add(ScenarioChoiceOption("move_J", "🚪", "南：J『拝廊』へ戻る", "", "", "move"))
                }
            }

            "L" -> {
                if (!state.flag("l_corpse_checked")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "l_inspect_corpse", "🎲", "水辺に倒れた冒険者の遺骸を調べ、周囲を探索する［自然探索 DC12］",
                            "「誰か倒れている……黙祷を捧げて、身元を示す証を探そう」",
                            "〈トレイズの冒険者証〉(遺族謝礼2,000G)＋〈消魔の守護石(5点)〉", "check"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_M", "🚪", "北東：M『粘菌がはびこる地下水道』へ進む", "", "MP吸収粘菌エリア", "move"))
                choices.add(ScenarioChoiceOption("move_D", "🚪", "南：#5 大理石扉を通り D『魔剣の間』へ戻る", "", "", "move"))
            }

            "M" -> {
                if (!state.flag("m_lore_checked")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "m_lore_slime", "🎲", "青白く光る水路の粘菌を調べる［見識 DC10 / 全員］",
                            "「さっきの広間とは色が違う粘菌だ。性質を見極めよう」",
                            "マナを吸って薬用キノコを育てる特殊粘菌の知識", "check"
                        )
                    )
                }
                val drained = state.count("drained_mp_m", 0)
                val maxYield = (drained / 10).coerceAtMost(10)
                val alreadyGot = state.count("mushrooms_m_got", 0)
                if (maxYield > alreadyGot) {
                    choices.add(
                        ScenarioChoiceOption(
                            "m_harvest_mp_mushrooms", "🍄", "マナを吸って育った〈薬用キノコ〉を採取する［自然探索 DC9］",
                            "「吸われたMPのぶん薬用キノコが育っているはずだ、回収しよう！」",
                            "現在採取可能: ${maxYield - alreadyGot}個（累積吸収MP:${drained}点）", "check"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_N", "🚪", "東：水路を進んで N『骨が散乱する地下水道』へ", "", "通過時に精神抵抗DC10(失敗で1d MP吸収)", "move"))
                choices.add(ScenarioChoiceOption("move_L", "🚪", "西：L『地下水道の岸辺』へ戻る", "", "", "move"))
            }

            "N" -> {
                if (!state.flag("n_bones_searched")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "n_search_bones", "🎲", "散乱する骨と遺留品を探索する［自然探索 DC10 / 全員］",
                            "「大型獣に襲われた跡だ……依頼品の銃が落ちていないか静かに探そう！」",
                            "依頼②〈花柄のジェザイル〉＋金貨の発見チャンス！", "check"
                        )
                    )
                }
                choices.add(
                    ScenarioChoiceOption(
                        "n_stealth_to_O", "🎲", "音を立てずに東の巣穴 O『巨獣の巣』へ忍び寄る［全員隠密 DC9］",
                        "「この先に巨獣がいる……全員、足音を殺して進むぞ！」",
                        "【全員成功必須】1人でも失敗するとディノスに気づかれる！", "check"
                    )
                )
                choices.add(ScenarioChoiceOption("move_M", "🚪", "西：M『粘菌がはびこる地下水道』へ戻る", "", "", "move"))
            }

            "O" -> {
                if ("O" !in state.clearedRooms) {
                    val hasMeat = ScenarioPartyHelper.countItem(party, "grz_aged_meat", "熟成肉の塊") > 0
                    if (hasMeat) {
                        choices.add(
                            ScenarioChoiceOption(
                                "o_fight_dinos_with_meat", "🍖", "〈熟成肉の塊〉を投げ込んでディノス3体と戦闘開始！",
                                "「熟成肉を投げ込むぞ！奴らが肉に気を取られた隙に叩く！」",
                                "ディノス3体が精神抵抗(2d+5 vs 14)失敗で1R行動不能！", "combat"
                            )
                        )
                    }
                    choices.add(
                        ScenarioChoiceOption(
                            "o_fight_dinos", "⚔", "巨獣『ディノス×3（1体かけら4個強化）』と正面決戦！",
                            "「来るぞ、ディノス3頭だ！前衛は壁になれ！」",
                            "ディノス×3（リーダー頭部に剣のかけら4個）", "combat"
                        )
                    )
                } else {
                    if (!state.flag("o_nest_looted")) {
                        choices.add(
                            ScenarioChoiceOption(
                                "o_search_nest", "🎲", "巨獣の巣を探索する［自然探索 DC8 / 全員］",
                                "「巣の奥に魔晶石や足跡が残っていないか調べよう！」",
                                "魔晶石(3点)×3・魔晶石(8点)×1・2d×50G＋南壁の足跡", "check"
                            )
                        )
                    }
                    if ("#14" !in state.discoveredSecrets) {
                        choices.add(
                            ScenarioChoiceOption(
                                "o_search_south_wall", "🎲", "南側の岩壁の違和感を調べる［自然探索 DC9 / 全員］",
                                "「人の足跡が南の壁で途切れている……隠し扉があるはずだ！」",
                                "#14 隠し通路(P2)への扉を発見", "check"
                            )
                        )
                    } else {
                        choices.add(ScenarioChoiceOption("move_P2_from_O", "🚪", "南：岩で#14隠し扉をつっかえ棒固定して P2『隠し通路』へ", "", "暗闇エリア（光源/暗視確認）", "move"))
                    }
                    choices.add(ScenarioChoiceOption("move_N", "🚪", "西：N『骨が散乱する地下水道』へ戻る", "", "", "move"))
                }
            }

            "P1" -> {
                choices.add(
                    ScenarioChoiceOption(
                        "p1_read_scroll", "📜", "#15 ハルーラ神像の巻物を読み、無抵抗で祈りを捧げる",
                        "「『いかなることがあろうと抵抗してはならぬ』……心を委ねて祈ろう」",
                        "精神抵抗を放棄した者に「ハルーラに許されし者」の印＋〈★★の鍵〉取得＆イーヴ像と相互転移！", "primary"
                    )
                )
                if (!state.flag("p1_key2_taken")) {
                    choices.add(
                        ScenarioChoiceOption(
                            "p1_take_key2", "🔑", "ハルーラ像が掲げる〈★★の鍵〉を手に取る",
                            "「許しを得た今なら、神像の〈★★の鍵〉を受け取れるはずだ」",
                            "無許可で触れると気絶するため必ず祈ってから取得！", "check"
                        )
                    )
                }
                if (party.any { state.pcStatuses[it.id]?.let { s -> s.haruhraPermitted && s.evePermitted } == true }) {
                    choices.add(ScenarioChoiceOption("warp_to_P2", "✨", "ハルーラ像に触れて P2『隠し通路(イーヴ像)』へ転移する", "", "両神の許しによる瞬間転移", "move"))
                }
                choices.add(ScenarioChoiceOption("move_G", "🚪", "西：G『危険なT字路』へ戻る", "", "", "move"))
            }

            "P2" -> {
                choices.add(
                    ScenarioChoiceOption(
                        "p2_pray_eve", "🛡", "#16 盾神イーヴの神像に無抵抗で祈りを捧げる",
                        "「盾神イーヴよ、迷宮を行く我らに導きを……！」",
                        "「イーヴに許されし者」の印を得て P1(ハルーラ像) への瞬間転移が開通！", "primary"
                    )
                )
                if (!state.flag("p2_louise_handled")) {
                    val alive = state.diveCount == 1
                    choices.add(
                        ScenarioChoiceOption(
                            "p2_check_louise", "💬",
                            if (alive) "倒れている少女魔術師『ルイーズ』を介抱して保護する！" else "壁際に横たわる少女『ルイーズ』を調べる……",
                            if (alive) "「しっかりしろ、ルイーズ！〈女神の微笑み亭〉から助けに来たぞ！」" else "「まさか……ルイーズなのか……？」",
                            if (alive) "1回目の探索：生存救出（報酬3,200G＋彼女が持つ〈★★★の鍵〉を託される！）" else "2回目以降の探索：渇きにより手遅れ（遺骸回収1,200G＋〈★★★の鍵〉＋メイジスタッフ）",
                            "primary"
                        )
                    )
                }
                if ("#17" in state.unlockedDoors) {
                    choices.add(ScenarioChoiceOption("move_B2F", "⚔", "東：#17 大理石扉(★★★★★)の先『地下2階・門番の間』へ進む！", "", "依頼⑤ ホムンクルス＆チープストーン決戦！", "combat"))
                    choices.add(ScenarioChoiceOption("reclaim_key_17", "🔑", "#17 大理石扉から星の鍵を引き抜いて回収する", "", "", "sub"))
                } else {
                    choices.add(ScenarioChoiceOption("star_door_17", "🔑", "#17 東の大理石扉（★★★★★）に星の鍵を差し込む", "", "★★＋★★★（計★5）で解錠！", "check"))
                }
                choices.add(ScenarioChoiceOption("warp_to_P1", "✨", "イーヴ像に触れて P1『袋小路(ハルーラ像)』へ転移する", "", "落とし穴を飛び越えた東側へ帰還", "move"))
                if ("#14" in state.discoveredSecrets) {
                    choices.add(ScenarioChoiceOption("move_O", "🚪", "北：#14 隠し扉から O『巨獣の巣』へ戻る", "", "", "move"))
                }
            }

            "B2F" -> {
                if ("B2F" !in state.clearedRooms) {
                    choices.add(
                        ScenarioChoiceOption(
                            "b2f_fight_gatekeeper", "⚔", "地下2階の門番『ホムンクルス＆チープストーン×3』と最終決戦！",
                            "「地下2階を守る門番ホムンクルスだ！〈古代文字の小石〉を譲ってもらうぞ！」",
                            "ホムンクルス(剣のかけら5個強化)＋チープストーン×3", "combat"
                        )
                    )
                }
                choices.add(ScenarioChoiceOption("move_P2", "🚪", "階段を上って P2『隠し通路』へ戻る", "", "", "move"))
                if ("B2F" in state.clearedRooms) {
                    choices.add(
                        ScenarioChoiceOption(
                            "fast_return_guild", "🏛", "大迷宮門まで引き返し、〈女神の微笑み亭〉へ凱旋帰還する！",
                            "「門番も打ち破った！地上へ帰還してジャクリーンに達成報告だ！」",
                            "帰還して依頼報酬・経験点・名誉点を精算", "primary"
                        )
                    )
                }
            }
        }
    }

    /**
     * プレイヤーの選択肢タップを処理し、必要なら判定スペックまたは戦闘スペックを返す
     */
    fun handleChoice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (choice.playerSpeechText.isNotBlank()) {
            state.appendPlayer(choice.playerSpeechText)
        }

        when (choice.id) {
            "ask_quests" -> {
                state.setFlag("heard_5_quests", true)
                state.appendNpc(
                    "ジャクリーン・シールズ", "〈女神の微笑み亭〉受付嬢", "💁‍♀️", "#38BDF8",
                    "「はい！現在〈欠片喰らい〉地下1階に出ている公募依頼は次の5件です（いずれもパーティ全体への報酬額です）。\n\n" +
                        "①【薬用キノコ5個の採取】報酬 1,000G（6個目以降は1個150Gで追加買取！5個未満だと未達成で1個100G買取）\n" +
                        "②【愛用品〈花柄のジェザイル〉の回収】報酬 2,000G（地下水道で落とした長銃の捜索）\n" +
                        "③【新米魔術師ルイーズ（17歳人間女性）の捜索】生存救出なら 3,200G（遺骸回収は 1,200G。急がないと危険です！）\n" +
                        "④【礼拝堂のファントム討伐（証拠品〈聖銀の燭台〉回収）】報酬 4,000G\n" +
                        "⑤【地下2階門番が持つ〈古代文字の小石〉の入手】報酬 5,000G\n\n" +
                        "どれか1件だけでも達成して戻ってきて構いませんし、すべて制覇すれば大金星ですよ！」"
                )
                onUiUpdated()
            }

            "ask_rules" -> {
                state.setFlag("heard_labyrinth_rules", true)
                state.appendNpc(
                    "ジャクリーン・シールズ", "〈女神の微笑み亭〉受付嬢", "💁‍♀️", "#38BDF8",
                    "「グランゼールの魔剣の迷宮へ入るには大迷宮門で木札と合言葉を受け取り、探索料を納めます。〈欠片喰らい〉の入迷料は【1人500G】で、入口での前払いか、帰還時に報酬から差し引く後払いを選べますよ。\n" +
                        "また、その名の通り〈欠片喰らい〉の『魔剣の間』にいる案内人は〈剣のかけら〉1個と引き換えに傷を癒やしたり鍵を開けたりしてくれる不思議な存在なんです！」"
                )
                onUiUpdated()
            }

            "buy_white_map" -> {
                if (ScenarioPartyHelper.payPartyGold(context, 200, "迷宮〈欠片喰らい〉地下1階の白地図購入")) {
                    state.setFlag("bought_white_map", true)
                    ScenarioPartyHelper.grantItem(context, "grz_white_map_b1", "迷宮〈欠片喰らい〉地下1階の白地図", "gear", "冒険道具", 200, 1)
                    state.appendSystem("🗺 200Gを支払い『迷宮〈欠片喰らい〉地下1階の白地図』を入手！ダンジョンマップで未踏部屋の構造が見えるようになりました！", "白地図入手")
                } else {
                    state.appendSystem("⚠ パーティの所持金が200Gに足りません（現在計 ${ScenarioPartyHelper.totalPartyGold(party)}G）。入迷料を後払いにして迷宮内の財宝を集めてから購入することも可能です。", "資金不足")
                }
                onUiUpdated()
            }

            "enter_prepay", "enter_postpay", "reenter_postpay" -> {
                val entryFee = party.size * 500
                if (choice.id == "enter_prepay") {
                    if (!ScenarioPartyHelper.payPartyGold(context, entryFee, "〈欠片喰らい〉入迷料前払い(${party.size}名)")) {
                        state.appendSystem("⚠ 前払い分の所持金（${entryFee}G）が不足しています。「帰還後の後払い」を選んで出発してください！", "資金不足")
                        onUiUpdated()
                        return
                    }
                    state.setFlag("entry_fee_paid_current_dive", true)
                    state.appendSystem("💰 大迷宮門で入迷料 ${entryFee}G（500G×${party.size}名）を前払いし、通行木札を受け取りました。", "入迷料前払い")
                } else {
                    state.setFlag("entry_fee_paid_current_dive", false)
                    state.appendSystem("📜 〈グランゼール冒険者証〉を提示し、入迷料 ${entryFee}G を「帰還後の後払い」で登録しました。", "入迷料後払い")
                }
                enterRoom(context, state, "A")
                onUiUpdated()
            }

            // Room A
            "a_search_door1" -> {
                onRequestCheck(
                    ActionCheckSpec("a_door1_search", "#1 北の扉の罠探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "探索判定")
                    if (res.overallSuccess) {
                        state.setFlag("door1_trap_found", true)
                        state.appendGm("扉の上枠に細いワイヤーが張られ、天井から鉄塊が落ちてくる罠が仕掛けられているのを発見しました！代表者1名で解除（目標値8）を試みられます。")
                    } else {
                        state.appendGm("特に怪しい仕掛けは見当たりませんでした……。")
                    }
                    onUiUpdated()
                }
            }

            "a_disarm_door1" -> {
                onRequestCheck(
                    ActionCheckSpec("a_door1_disarm", "#1 鉄塊の罠の解除", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 8)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "解除判定")
                    if (res.overallSuccess) {
                        state.disarmedTraps.add("#1")
                        state.setFlag("door1_opened", true)
                        state.addCount("bonus_salvage_gold", 50)
                        state.appendGm("見事ワイヤーを固定し、天井から鉄塊（帰還時50Gで換金可）を安全に取り外しました！北の『B:粘菌の広間』への道が開かれました。")
                    } else {
                        triggerIronBlockTrap(state, party.firstOrNull { it.id == res.outcomes.firstOrNull()?.charId } ?: party.first())
                    }
                    onUiUpdated()
                }
            }

            "a_open_door1_raw" -> {
                if ("#1" !in state.disarmedTraps) {
                    onRequestCheck(
                        ActionCheckSpec("a_door1_evade", "#1 鉄塊の罠・緊急罠回避", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.REPRESENTATIVE, 13)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "罠回避判定")
                        val opener = party.firstOrNull { it.id == res.outcomes.firstOrNull()?.charId } ?: party.first()
                        if (res.overallSuccess) {
                            state.disarmedTraps.add("#1")
                            state.setFlag("door1_opened", true)
                            state.appendGm("${opener.characterName} は扉を開けた瞬間の金属音に反応し、落ちてきた鉄塊を紙一重で飛び退いて回避しました！")
                        } else {
                            triggerIronBlockTrap(state, opener)
                        }
                        enterRoom(context, state, "B")
                        onUiUpdated()
                    }
                } else {
                    enterRoom(context, state, "B")
                    onUiUpdated()
                }
            }

            // Room B
            "b_lore_check" -> {
                state.setFlag("b_lore_checked", true)
                onRequestCheck(
                    ActionCheckSpec("b_slime_lore", "広間の粘菌の知識判定", CheckSkillKind.DISEASE_LORE, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "病気知識/見識")
                    if (res.overallSuccess) {
                        state.appendGm(
                            "【看破！】この粘菌胞子を10分以上吸い込むと『腐肺病』（生命抵抗DC9、発症中は発声・魔法行使判定-2、毎朝6時に進行判定）に罹患する危険があります。\n" +
                                "ただし、この粘菌床には特効薬となる〈薬用キノコ〉（最大9個、探索達成値8〜10で1個／11〜13で2個／14以上で3個）が群生しています！"
                        )
                    } else {
                        state.appendGm("粘菌の詳しい生態までは分かりませんでしたが、長居すると喉や肺に悪そうです。")
                    }
                    onUiUpdated()
                }
            }

            "b_harvest_mushrooms" -> {
                onRequestCheck(
                    ActionCheckSpec("b_mush_search", "粘菌床の〈薬用キノコ〉採取（10分）", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 8)
                ) { searchRes ->
                    state.appendSystem(searchRes.formatChipText(), "自然探索")
                    val prev = state.count("mushrooms_b", 0)
                    val found = when {
                        searchRes.highestTotal >= 14 -> 3
                        searchRes.highestTotal >= 11 -> 2
                        searchRes.highestTotal >= 8 -> 1
                        else -> 0
                    }.coerceAtMost(9 - prev)

                    if (found > 0) {
                        state.addCount("mushrooms_b", found)
                        ScenarioPartyHelper.grantItem(context, "grz_medicinal_mushroom", "薬用キノコ", "potion", "薬品・ポーション", 300, found)
                        val totalNow = ScenarioPartyHelper.countItem(ScenarioPartyHelper.loadActiveParty(context), "grz_medicinal_mushroom", "薬用キノコ")
                        state.appendSystem("🍄 〈薬用キノコ〉×${found}個 を採取しました！（現在パーティ合計: ${totalNow}個 ／ 依頼①目標: 5個）", "採取成功")
                    } else {
                        state.appendGm("粘菌をかき分けましたが、今回は良質な薬用キノコを見つけられませんでした。")
                    }

                    // 10分滞在による全員個別生命抵抗DC9（腐肺病）
                    runRotLungCheck(context, state, party, onRequestCheck, onUiUpdated)
                }
            }

            "unlock_door_2", "unlock_door_3" -> {
                val doorId = if (choice.id == "unlock_door_2") "#2" else "#3"
                val destRoom = if (doorId == "#2") "D" else "G"
                promptNormalOrMagicDoorUnlock(context, state, party, doorId, dc = 9, isMagicLock = false, onRequestCheck = onRequestCheck) {
                    enterRoom(context, state, destRoom)
                    onUiUpdated()
                }
            }

            // Room C
            "c_resist_fire" -> {
                val bonus = if (state.flag("c_someone_saw_through")) 2 else 0
                onRequestCheck(
                    ActionCheckSpec("c_fire_mnd", "炎の壁の幻影看破", CheckSkillKind.MND_RESIST, CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, 10, extraFlatBonus = bonus)
                ) { res ->
                    state.setFlag("c_fire_checked", true)
                    state.appendSystem(res.formatChipText(), "精神抵抗(個別)")
                    val passedNames = res.outcomes.filter { it.isSuccess }.map { it.charName }
                    res.outcomes.filter { it.isSuccess }.forEach { state.setFlag("c_saw_${it.charId}", true) }
                    if (passedNames.isNotEmpty()) {
                        state.setFlag("c_someone_saw_through", true)
                        state.appendGm("${passedNames.joinToString("・")} は炎が精巧な幻影であることを見破りました！見破った仲間から助言を受ければ、残るメンバーも通過時の精神抵抗に+2ボーナスを得ます。")
                    } else {
                        state.appendGm("全員、燃え盛る炎が本物の猛火に見えています……！（ドワーフは［炎身］によりそのまま無傷で突破可能）")
                    }
                    onUiUpdated()
                }
            }

            // Room D: Labyrinth Guide & Star Door #5
            "d_talk_guide" -> {
                showLabyrinthGuideDialog(context, state, onUiUpdated)
            }

            "d_listen_door4" -> {
                state.setFlag("d_listened_door4", true)
                onRequestCheck(
                    ActionCheckSpec("d_listen_4", "#4 西扉の聞き耳", CheckSkillKind.LISTEN, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き耳判定")
                    if (res.overallSuccess) {
                        state.appendGm("扉の向こうから「グォー……グォー……」という人間の豪快ないびきが聞こえてきます！危険な魔物ではなさそうです。")
                    } else {
                        state.appendGm("扉が厚く、向こう側の物音ははっきり聞き取れませんでした。")
                    }
                    onUiUpdated()
                }
            }

            "star_door_5" -> showStarDoorKeyDialog(context, state, "#5", 3, "L『地下水道の岸辺』", onUiUpdated)
            "star_door_13" -> showStarDoorKeyDialog(context, state, "#13", 4, "K『ライフォスの礼拝堂』", onUiUpdated)
            "star_door_17" -> showStarDoorKeyDialog(context, state, "#17", 5, "B2F『地下2階・門番の間』", onUiUpdated)

            "reclaim_key_5", "reclaim_key_13", "reclaim_key_17" -> {
                val doorId = when (choice.id) {
                    "reclaim_key_5" -> "#5"
                    "reclaim_key_13" -> "#13"
                    else -> "#17"
                }
                val removed = state.insertedStarKeys.remove(doorId).orEmpty()
                state.unlockedDoors.remove(doorId)
                val label = removed.joinToString("+") { "★".repeat(it) }
                state.appendSystem("🔑 ${doorId} 大理石扉から真鍮の鍵（${label}）を引き抜いて手元へ回収しました（扉は再び施錠されました）。", "星の鍵回収")
                onUiUpdated()
            }

            // Room E1 & E2: George Havoc
            "e1_talk_george" -> {
                state.setFlag("talked_george", true)
                state.appendNpc(
                    "ジョージ・ハボック", "捕らわれの人間戦士（Lv3 ファイター/スカウト）", "🧔", "#F59E0B",
                    "「うおっ、人の声か！？助かったぜ！俺はジョージ・ハボック、この先の『茨の庭園』にあった黄金の彫像にうっかり触っちまったら、丸腰でここの牢屋に転移させられちまったんだ！\n" +
                        "頼む、この魔法錠（目標値10）を開けて、隣の東の牢にある俺の装備一式も取り出してくれ！礼に〈剣のかけら〉4個を渡すし、迷宮を出るまで前衛として力を貸すぜ！（※報酬の山分けは頼むがな！）」"
                )
                onUiUpdated()
            }

            "unlock_door_6" -> {
                promptNormalOrMagicDoorUnlock(context, state, party, "#6", dc = 10, isMagicLock = true, onRequestCheck = onRequestCheck) {
                    state.appendNpc(
                        "ジョージ・ハボック", "救出された冒険者", "🧔", "#F59E0B",
                        "「おおっ、開いた！恩に着るぜ！あとは南隣の東の牢（E2）に俺の剣と鎧が入っているんだ、そいつも開けてくれ！」"
                    )
                    onUiUpdated()
                }
            }

            "unlock_door_7" -> {
                promptNormalOrMagicDoorUnlock(context, state, party, "#7", dc = 10, isMagicLock = true, onRequestCheck = onRequestCheck) {
                    state.setFlag("e2_gear_unlocked", true)
                    if ("#6" in state.unlockedDoors) {
                        state.appendGm("東の牢からジョージのバスタードソードやラメラーアーマー、背負い袋を取り出しました！E1のジョージに渡せば同行フェローになってくれます。")
                    } else {
                        AlertDialog.Builder(context)
                            .setTitle("東の牢（E2）の装備一式を発見")
                            .setMessage("西の牢で眠っている男（ジョージ）の装備一式と760G、ヒーリングポーション×2、〈剣のかけら〉×4が置かれています。どうしますか？")
                            .setPositiveButton("起こして返す準備をする（正道）") { _, _ ->
                                state.appendGm("装備一式を確保しました。西の牢（E1）の男を救出して返してあげましょう。")
                                onUiUpdated()
                            }
                            .setNeutralButton("眠っている隙に戦利品として頂戴する") { _, _ ->
                                state.setFlag("george_loot_stolen", true)
                                state.setFlag("george_rewarded", true)
                                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 4)
                                ScenarioPartyHelper.grantItem(context, "itm_healing_potion", "ヒーリングポーション", "potion", "薬品・ポーション", 100, 2)
                                state.addCount("bonus_salvage_gold", 760)
                                state.appendSystem("💰 装備袋から 760G（帰還時分配）、〈ヒーリングポーション〉×2、〈剣のかけら〉×4 を入手しました（ジョージは同行しません）。", "戦利品確保")
                                onUiUpdated()
                            }
                            .show()
                    }
                    onUiUpdated()
                }
            }

            "e1_give_george_gear" -> {
                if (!state.flag("e2_gear_unlocked")) {
                    state.appendNpc("ジョージ・ハボック", "冒険者", "🧔", "#F59E0B", "「俺の装備は南隣の『E2:東の牢獄』の中だ。そっちの魔法錠も開けてくれ！」")
                } else if (!state.flag("george_loot_stolen")) {
                    state.setFlag("george_rewarded", true)
                    state.setFlag("george_joined_fellow", true)
                    ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 4)
                    ScenarioPartyHelper.recruitGeorgeHavocToParty(context)
                    state.appendNpc(
                        "ジョージ・ハボック", "同行フェロー（Lv3 ファイター3/スカウト2）", "🧔", "#10B981",
                        "「サンキュー、相棒！約束通りこの〈剣のかけら〉4個はあんたたちに渡すぜ！さあ、俺のバスタードソードで前衛を切り拓いてやるよ！」"
                    )
                    state.appendSystem(
                        "🤝 『ジョージ・ハボック（Lv.3 フェロー）』が同行メンバーに加入し、〈剣のかけら〉×4 を獲得しました！（戦闘画面で1d6フェロー行動表を使用可能／最終依頼報酬は人数＋1で分配）",
                        "フェロー加入"
                    )
                }
                onUiUpdated()
            }

            // Room F: Thorn Garden
            "f_battle_thorns" -> {
                onRequestCheck(
                    ActionCheckSpec("f_danger", "茨の庭園・奇襲察知", CheckSkillKind.DANGER_SENSE_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "危険感知")
                    val cnt = ceil(party.size / 2.0).toInt().coerceAtLeast(1)
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "battle_f_thorns",
                            title = "【F:茨の庭園】ダンシングソーン戦",
                            monsters = listOf("mon_植物_lv3_ダンシングソーン" to cnt),
                            enemyAmbush = !res.overallSuccess
                        )
                    )
                }
            }

            "f_harvest_mushrooms" -> {
                onRequestCheck(
                    ActionCheckSpec("f_mush_search", "茨の庭園の〈薬用キノコ〉採取", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 8)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    val prev = state.count("mushrooms_f", 0)
                    val found = when {
                        res.highestTotal >= 14 -> 3
                        res.highestTotal >= 11 -> 2
                        res.highestTotal >= 8 -> 1
                        else -> 0
                    }.coerceAtMost(6 - prev)
                    if (found > 0) {
                        state.addCount("mushrooms_f", found)
                        ScenarioPartyHelper.grantItem(context, "grz_medicinal_mushroom", "薬用キノコ", "potion", "薬品・ポーション", 300, found)
                        val totalNow = ScenarioPartyHelper.countItem(ScenarioPartyHelper.loadActiveParty(context), "grz_medicinal_mushroom", "薬用キノコ")
                        state.appendSystem("🍄 安全な庭園で〈薬用キノコ〉×${found}個 を採取！（現在合計: ${totalNow}個）", "採取成功")
                    } else {
                        state.appendGm("これ以上めぼしいキノコは見つかりませんでした。")
                    }
                    onUiUpdated()
                }
            }

            "f_inspect_statue" -> {
                onRequestCheck(
                    ActionCheckSpec("f_statue_trap", "#8 黄金の彫像の調査", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.REPRESENTATIVE, 14)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "罠感知(DC14)")
                    if (res.overallSuccess) {
                        state.appendGm("【看破！】価値50,000Gはあろうかという純金像ですが、台座と一体化した解除不能の強力な『転移の魔法罠』が施されており、素手で触れた者を眠らせて丸腰でE1の牢獄へ飛ばす仕掛けだと見抜きました！触らないのが賢明です。")
                    } else {
                        state.appendGm("見事な黄金の彫像（推定50,000G相当！）に見えます。手を触れて持ち上げてみますか？")
                        AlertDialog.Builder(context)
                            .setTitle("#8 黄金の彫像に触れますか？")
                            .setMessage("持ち帰れば大金になりそうですが、ジョージの話していた罠かもしれません。")
                            .setPositiveButton("警戒して手を触れない") { _, _ ->
                                state.appendGm("嫌な予感を覚えて手を引っ込めました。賢明な判断です。")
                                onUiUpdated()
                            }
                            .setNegativeButton("触れて持ち上げようとする！") { _, _ ->
                                val victim = party.first()
                                state.unlockedDoors.remove("#6")
                                state.unlockedDoors.remove("#7")
                                state.currentRoomId = "E1"
                                state.visitedRooms.add("E1")
                                state.appendSystem("⚡ 黄金像に触れた瞬間、閃光が走り ${victim.characterName} はE1『西の牢獄』の中へ、装備はE2『東の牢獄』へ転移させられました！（外にいる仲間から再度#6/#7を解錠する必要があります）", "転移罠発動")
                                onUiUpdated()
                            }
                            .show()
                    }
                    onUiUpdated()
                }
            }

            "f_drink_spring" -> {
                val names = party.map { pc ->
                    val sips = state.pcStatuses[pc.id]?.fairySpringSips ?: 0
                    "${pc.characterName}（現在飲んだ回数: ${sips}回）"
                }.toTypedArray()
                StyledChoiceDialog.Builder(context)
                    .setTitle("💧 #9 妖精の泉を飲むメンバーを選択")
                    .setItems(names) { _, idx ->
                        val pc = party[idx]
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val nextSips = (cur.fairySpringSips + 1).coerceAtMost(3)
                        state.pcStatuses[pc.id] = cur.copy(fairySpringSips = nextSips)
                        val msg = when (nextSips) {
                            1 -> "${pc.characterName} が泉の水を一口飲むと身体が熱くなり、迷宮を出るまで【生命力ボーナス+1 ／ 精神力ボーナス-1】となりました！"
                            2 -> "${pc.characterName} が二口目を飲むと頭が冴え渡り、精神力ペナルティが消えて【生命力ボーナス+1】のみが残りました！"
                            else -> "${pc.characterName} が三口目を飲むと不思議な魔力が中和され、能力値ボーナスがすべて元に戻りました。"
                        }
                        state.appendSystem("💧 $msg", "妖精の泉")
                        onUiUpdated()
                    }
                    .setNegativeButton("やめる", null)
                    .show()
            }

            // Room G: Wooden Archers & Pitfall #11
            "g_fight_archers" -> {
                val cnt = ceil(party.size / 2.0).toInt().coerceAtLeast(1)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "battle_g_archers",
                        title = "【G:危険なT字路】#10 木人形の射手戦",
                        monsters = listOf("mon_granzale_wooden_archer" to cnt),
                        enemyAmbush = true
                    )
                )
            }

            "g_search_pit" -> {
                onRequestCheck(
                    ActionCheckSpec("g_pit_search", "#11 東通路の床の探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "屋内探索")
                    if (res.overallSuccess) {
                        state.setFlag("g_pit_found", true)
                        state.appendGm("T字路から東へ進んだ床が精巧な偽装板になっており、幅3m・深さ5mの『#11 落とし穴』があるのを発見しました！ロープや跳躍で渡るか、拝廊にある〈金属製のハシゴ〉を架ければ安全に横断でき、穴の底も探索できます。")
                    } else {
                        state.appendGm("薄暗い通路の先まで見通しましたが、一見すると普通の石畳に見えます。")
                    }
                    onUiUpdated()
                }
            }

            "g_bridge_ladder" -> {
                if (ScenarioPartyHelper.consumeItem(context, "grz_metal_ladder", "金属製のハシゴ", 1)) {
                    state.setFlag("g_pit_bridged", true)
                    state.setFlag("g_pit_found", true)
                    state.unlockedDoors.add("#11")
                    state.appendSystem("🪜 幅3mの落とし穴に〈金属製のハシゴ〉を渡し、誰でも安全に P1『袋小路』へ往復できるようになりました！", "架橋完了")
                }
                onUiUpdated()
            }

            "g_explore_pit_bottom" -> {
                onRequestCheck(
                    ActionCheckSpec("g_pit_bottom_search", "落とし穴の底（粘菌床）の探索", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    if (res.overallSuccess && !state.flag("g_pit_bottom_looted")) {
                        state.setFlag("g_pit_bottom_looted", true)
                        ScenarioPartyHelper.grantItem(context, "grz_star_key_3", "★★★の鍵", "gear", "冒険道具", 0, 1)
                        ScenarioPartyHelper.grantItem(context, "grz_medicinal_mushroom", "薬用キノコ", "potion", "薬品・ポーション", 300, 2)
                        state.appendSystem("🔑 穴の底の粘菌の中から真鍮の〈★★★の鍵〉×1 と 〈薬用キノコ〉×2 を発見しました！", "重要アイテム発見")
                    } else {
                        state.appendGm("穴の底を調べましたが、めぼしい物を見つけられませんでした。")
                    }
                    runRotLungCheck(context, state, party.take(1), onRequestCheck, onUiUpdated)
                }
            }

            "move_P1_via_pit" -> {
                if (state.flag("g_pit_found")) {
                    onRequestCheck(
                        ActionCheckSpec("g_pit_jump", "#11 落とし穴の跳躍・ロープ横断", CheckSkillKind.CLIMB_JUMP, CheckExecutionMode.VANGUARD_TWO, 10)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "運動判定(先頭2名)")
                        for (o in res.outcomes.filter { !it.isSuccess }) {
                            val pc = party.firstOrNull { it.id == o.charId } ?: continue
                            val dmg = ScenarioPartyHelper.applyDamageToPc(state, pc, 9, isPhysical = false)
                            state.appendSystem("💥 ${pc.characterName} が足を滑らせて落下し ${dmg}点の落下ダメージを受けましたが、ロープで引き上げられました！", "落下ダメージ")
                        }
                        enterRoom(context, state, "P1")
                        onUiUpdated()
                    }
                } else {
                    state.setFlag("g_pit_found", true)
                    onRequestCheck(
                        ActionCheckSpec("g_pit_evade", "#11 落とし穴・緊急罠回避", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.VANGUARD_TWO, 14)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "罠回避(先頭2名)")
                        val fallen = res.outcomes.filter { !it.isSuccess }
                        if (fallen.isEmpty()) {
                            state.appendGm("先頭の2名は床が抜ける瞬間に後方へ飛び退き、落とし穴への転落を免れました！")
                        } else {
                            val fallenPcs = mutableListOf<CharacterSheet>()
                            for (o in fallen) {
                                val pc = party.firstOrNull { it.id == o.charId } ?: continue
                                fallenPcs.add(pc)
                                val dmg = ScenarioPartyHelper.applyDamageToPc(state, pc, 15, isPhysical = false)
                                state.appendSystem("🕳 ${pc.characterName} が深さ5mの落とし穴へ転落し、【${dmg}点】の落下ダメージを受けました！ロープで引き上げて東側へ渡ります。", "落とし穴作動")
                            }
                            runRotLungCheck(context, state, fallenPcs, onRequestCheck) {
                                enterRoom(context, state, "P1")
                                onUiUpdated()
                            }
                            return@onRequestCheck
                        }
                        enterRoom(context, state, "P1")
                        onUiUpdated()
                    }
                }
            }

            // Room H: Adventurers Mick & Amalia
            "h_talk_free" -> {
                state.setFlag("h_talked_mick", true)
                state.appendNpc(
                    "ミック＆アマリア", "休息中の先輩冒険者コンビ", "🧝‍♀️", "#10B981",
                    "「よお、あんたたちも〈欠片喰らい〉の依頼かい？ただで教えてやるよ。\n" +
                        "・東の袋小路にある『ハルーラの神像』と隠し通路の『イーヴの神像』は対になっていて、正しい作法で祈れば瞬間転移できるらしい。\n" +
                        "・南東の拝廊（J）では死人の声が聞こえ、その奥の礼拝堂（K）には強力なアンデッドが棲みついている。\n" +
                        "・北の地下水道の最奥（O）には凶暴な二足竜ディノスが3頭も巣を作ってるぜ。もっと詳しい攻略法が必要なら1件50G、ディノス対策の〈熟成肉の塊〉なら1個200Gで譲るよ！」"
                )
                onUiUpdated()
            }

            "h_buy_tips" -> {
                val tipOptions = arrayOf(
                    "① 大理石扉の星の鍵の仕組み（50G）",
                    "② 神像の正しい祈り方と無抵抗の秘訣（50G）",
                    "③ 礼拝堂のファントム対策（50G）",
                    "④ ディノス3頭の巣と隠し扉の噂（50G）"
                )
                StyledChoiceDialog.Builder(context)
                    .setTitle("💰 ミック＆アマリアから攻略情報を購入（各50G）")
                    .setItems(tipOptions) { _, idx ->
                        if (!ScenarioPartyHelper.payPartyGold(context, 50, "迷宮内でミック＆アマリアから情報購入")) {
                            state.appendSystem("⚠ 所持金が50Gに足りません。", "資金不足")
                            onUiUpdated()
                            return@setItems
                        }
                        val speech = when (idx) {
                            0 -> "「大理石の扉には★3〜★5の星が刻まれてる。迷宮内の木箱や礼拝堂、落とし穴や神像にある真鍮の鍵（★・★★・★★★）を合計数が合うように差し込めば開くし、用が済んだら鍵を引き抜いて別の扉に使い回せるんだ！」"
                            1 -> "「ハルーラ像やイーヴ像に祈るときは、絶対に精神抵抗しちゃダメだ！心を無にして『無抵抗』で祈りを受け入れれば神の許しが得られて、神像の鍵も安全に取れるし転移も使えるようになるぜ！」"
                            2 -> "「礼拝堂のファントムは物理攻撃が効きにくい霊体だ！魔法攻撃や、魔剣の間の『迷宮の案内人』に剣のかけらを1個渡して武器を魔法の武器にしてもらうのが鉄則だぞ！」"
                            else -> "「ディノスは匂いに敏感だ。俺たちの〈熟成肉の塊〉を投げ込めば1ラウンド食い気に走って動きが止まる。それにディノスの巣の南壁には、地下2階へ続く隠し通路があると睨んでるぜ！」"
                        }
                        state.appendNpc("ミック＆アマリア", "先輩冒険者", "🧝‍♀️", "#10B981", speech)
                        onUiUpdated()
                    }
                    .setNegativeButton("閉じる", null)
                    .show()
            }

            "h_buy_meat" -> {
                if (ScenarioPartyHelper.payPartyGold(context, 200, "迷宮内で〈熟成肉の塊〉購入")) {
                    state.addCount("meat_bought_h", 1)
                    ScenarioPartyHelper.grantItem(context, "grz_aged_meat", "熟成肉の塊", "gear", "冒険道具", 200, 1)
                    state.appendSystem("🍖 200Gを支払い〈熟成肉の塊〉×1 を入手しました！（ディノス戦で自動使用選択可能）", "アイテム購入")
                } else {
                    state.appendSystem("⚠ 200Gが足りません。", "資金不足")
                }
                onUiUpdated()
            }

            // Room I: Wooden Box #12
            "i_search_box" -> {
                onRequestCheck(
                    ActionCheckSpec("i_box_search", "#12 木製の箱の罠探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.setFlag("i_box_searched", true)
                    state.appendSystem(res.formatChipText(), "屋内探索")
                    if (res.overallSuccess) {
                        state.appendGm("箱の留め具の裏に『毒ガス噴出器』が仕込まれているのを発見しました！解除判定（目標値10）で安全に取り外せます。")
                    } else {
                        state.appendGm("箱の表面には特に罠らしきものは見つかりませんでした。")
                    }
                    onUiUpdated()
                }
            }

            "i_disarm_box" -> {
                onRequestCheck(
                    ActionCheckSpec("i_box_disarm", "#12 木箱の毒ガス罠解除", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "解除判定")
                    if (res.overallSuccess) {
                        state.disarmedTraps.add("#12")
                        state.appendGm("毒ガス管を完璧に封鎖しました！……ところが蓋を開けた瞬間、箱の中に潜んでいた毒蛇が飛びかかってきました！（毒ガスが噴出していれば死んでいた蛇です）")
                        val opener = party.firstOrNull { it.id == res.outcomes.firstOrNull()?.charId } ?: party.first()
                        onRequestCheck(
                            ActionCheckSpec("i_viper_evade", "箱の中の毒蛇の噛みつき回避", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.REPRESENTATIVE, 11)
                        ) { vRes ->
                            state.appendSystem(vRes.formatChipText(), "毒蛇回避")
                            if (!vRes.overallSuccess) {
                                val dmg = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 5
                                val dealt = ScenarioPartyHelper.applyDamageToPc(state, opener, dmg, isPhysical = false)
                                state.appendSystem("🐍 毒蛇に噛まれ、${opener.characterName} は ${dealt}点の毒属性魔法ダメージを受けました！蛇を振り払って中身を回収します。", "毒蛇被害")
                            } else {
                                state.appendGm("素早く毒蛇を叩き落として無傷で退治しました！")
                            }
                            grantBox12Loot(context, state)
                            onUiUpdated()
                        }
                    } else {
                        triggerPoisonGasTrap(context, state, party, onRequestCheck) {
                            grantBox12Loot(context, state)
                            onUiUpdated()
                        }
                    }
                }
            }

            "i_open_box_direct" -> {
                if ("#12" in state.disarmedTraps) {
                    grantBox12Loot(context, state)
                    onUiUpdated()
                } else {
                    triggerPoisonGasTrap(context, state, party, onRequestCheck) {
                        grantBox12Loot(context, state)
                        onUiUpdated()
                    }
                }
            }

            // Room J: Narthex
            "j_search_room" -> {
                state.setFlag("j_searched_ladder", true)
                onRequestCheck(
                    ActionCheckSpec("j_ladder_search", "拝廊の探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "屋内探索")
                    if (res.overallSuccess) {
                        ScenarioPartyHelper.grantItem(context, "grz_metal_ladder", "金属製のハシゴ", "gear", "冒険道具", 120, 1)
                        state.appendSystem("🪜 柱の陰から頑丈な〈金属製のハシゴ〉（長さ4m）を発見しました！G『危険なT字路』の落とし穴に橋として渡せます！", "発見！")
                    } else {
                        state.setFlag("j_searched_ladder", false)
                        state.appendGm("薄暗い柱の陰を探しましたが、すぐには見つけられませんでした（再探索可能）。")
                    }
                    onUiUpdated()
                }
            }

            // Room K: Lyphos Chapel Boss
            "k_fight_phantom" -> {
                val corpseCnt = ceil(party.size / 2.0).toInt().coerceAtLeast(1)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "battle_k_phantom",
                        title = "【K:ライフォスの礼拝堂】ファントム＆ドライコープス戦",
                        monsters = listOf(
                            "mon_アンデッド_lv5_ファントム" to 1,
                            "mon_アンデッド_lv3_ドライコープス" to corpseCnt
                        ),
                        leaderSwordShards = 5,
                        phantomWeaknessKnown = state.flag("phantom_weakness_hint")
                    )
                )
            }

            "k_search_altar" -> {
                state.setFlag("k_searched_altar", true)
                onRequestCheck(
                    ActionCheckSpec("k_altar_search", "礼拝堂祭壇の探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "屋内探索")
                    if (res.overallSuccess) {
                        val gold = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 500
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, gold / party.size.coerceAtLeast(1), 0, 0, "ライフォス礼拝堂の隠し財宝(${gold}G分配)")
                        ScenarioPartyHelper.grantItem(context, "grz_star_key_2", "★★の鍵", "gear", "冒険道具", 0, 1)
                        state.appendSystem("💰 祭壇の隠し扉から財宝【${gold}G】（各PCへ分配記帳済）と真鍮の〈★★の鍵〉×1 を発見しました！", "大財宝＆鍵発見")
                    } else {
                        state.setFlag("k_searched_altar", false)
                        state.appendGm("祭壇の周囲を調べましたが、仕掛けを見つけられませんでした（再挑戦可）。")
                    }
                    onUiUpdated()
                }
            }

            // Waterway L, M, N, O
            "l_inspect_corpse" -> {
                state.setFlag("l_corpse_checked", true)
                ScenarioPartyHelper.grantItem(context, "grz_treize_license", "トレイズの冒険者証", "gear", "冒険道具", 0, 1)
                state.appendSystem("📜 水辺で息絶えていた冒険者の胸元から〈トレイズの冒険者証〉を回収しました（帰還時に遺族から謝礼2,000Gが贈られます）。", "遺品回収")
                onRequestCheck(
                    ActionCheckSpec("l_search_stone", "水辺の遺留品探索", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    if (res.overallSuccess) {
                        ScenarioPartyHelper.grantItem(context, "grz_warding_stone_5", "消魔の守護石（5点）", "skill_item", "装飾品・石", 2500, 1)
                        state.appendSystem("💎 水底の小石の間から魔力を宿した〈消魔の守護石（5点）〉を発見しました！", "魔法の品発見")
                    }
                    onUiUpdated()
                }
            }

            "m_lore_slime" -> {
                state.setFlag("m_lore_checked", true)
                onRequestCheck(
                    ActionCheckSpec("m_slime_lore", "水路の発光粘菌の見識判定", CheckSkillKind.LORE_SAGE, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "見識判定")
                    if (res.overallSuccess) {
                        state.appendGm("【看破！】この発光粘菌は通過する生物のマナ（MP）を吸い取る性質（精神抵抗DC10、失敗で1d6 MP減少）があり、合計10点のMPを吸うごとに〈薬用キノコ〉を1個急成長させます！")
                    } else {
                        state.appendGm("魔力に反応して淡く光っていることだけは分かります。")
                    }
                    onUiUpdated()
                }
            }

            "m_harvest_mp_mushrooms" -> {
                onRequestCheck(
                    ActionCheckSpec("m_mush_search", "水路粘菌からの〈薬用キノコ〉採取", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    val drained = state.count("drained_mp_m", 0)
                    val maxYield = (drained / 10).coerceAtMost(10)
                    val got = state.count("mushrooms_m_got", 0)
                    val avail = (maxYield - got).coerceAtLeast(0)
                    if (res.overallSuccess && avail > 0) {
                        state.setCount("mushrooms_m_got", maxYield)
                        ScenarioPartyHelper.grantItem(context, "grz_medicinal_mushroom", "薬用キノコ", "potion", "薬品・ポーション", 300, avail)
                        state.appendSystem("🍄 マナを吸って育った〈薬用キノコ〉×${avail}個 を採取しました！", "採取成功")
                    } else {
                        state.appendGm("うまく採取できませんでした。")
                    }
                    onUiUpdated()
                }
            }

            "n_search_bones" -> {
                state.setFlag("n_bones_searched", true)
                onRequestCheck(
                    ActionCheckSpec("n_bones_search", "骨散乱地帯の探索", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    if (res.overallSuccess) {
                        val gold = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 50
                        ScenarioPartyHelper.grantItem(context, "grz_floral_jezail", "花柄のジェザイル", "gear", "冒険道具", 0, 1)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, gold / party.size.coerceAtLeast(1), 0, 0, "地下水道の遺留金貨(${gold}G分配)")
                        state.appendSystem("🔫 依頼②の目標品〈花柄のジェザイル〉と金貨【${gold}G】を発見しました！（依頼②達成条件クリア！）", "依頼品回収！")
                    } else {
                        state.setFlag("n_bones_searched", false)
                        state.appendGm("骨の山が多く、まだ目当ての品を見つけられていません（再探索可能）。")
                    }
                    onUiUpdated()
                }
            }

            "n_stealth_to_O" -> {
                onRequestCheck(
                    ActionCheckSpec("n_stealth_all", "巨獣の巣への集団隠密接近", CheckSkillKind.STEALTH_NATURE, CheckExecutionMode.PARTY_ALL_REQUIRED, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "全員隠密判定")
                    state.setFlag("o_stealth_succeeded", res.overallSuccess)
                    if (res.overallSuccess) {
                        state.appendGm("✨ パーティ全員、水音に紛れて気配を完全に消し去りました！ディノスたちに気づかれず有利な態勢で O『巨獣の巣』へ到達します！")
                    } else {
                        state.appendGm("⚠ 水しぶきや装備の擦れる音が響き、奥の巨獣ディノスたちが一斉にこちらへ首を向けました！")
                    }
                    enterRoom(context, state, "O")
                    onUiUpdated()
                }
            }

            "o_fight_dinos_with_meat", "o_fight_dinos" -> {
                val useMeat = choice.id == "o_fight_dinos_with_meat" &&
                    ScenarioPartyHelper.consumeItem(context, "grz_aged_meat", "熟成肉の塊", 1)
                if (useMeat) {
                    state.appendSystem("🍖 〈熟成肉の塊〉を1個投げ込みました！戦闘開始時にディノスたちの食欲誘引判定が行われます！", "熟成肉使用")
                }
                if (!state.flag("o_stealth_succeeded")) {
                    onRequestCheck(
                        ActionCheckSpec("o_dinos_danger", "ディノスの突撃に対する危険感知", CheckSkillKind.DANGER_SENSE_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 11)
                    ) { dRes ->
                        state.appendSystem(dRes.formatChipText(), "危険感知")
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "battle_o_dinos",
                                title = "【O:巨獣の巣】ディノス×3戦",
                                monsters = listOf("mon_動物_lv4_ディノス" to 3),
                                leaderSwordShards = 4,
                                useAgedMeatLure = useMeat,
                                enemyAmbush = !dRes.overallSuccess && !useMeat
                            )
                        )
                    }
                } else {
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "battle_o_dinos",
                            title = "【O:巨獣の巣】ディノス×3戦（隠密奇襲成功）",
                            monsters = listOf("mon_動物_lv4_ディノス" to 3),
                            leaderSwordShards = 4,
                            useAgedMeatLure = useMeat,
                            partyAmbushBonus = true
                        )
                    )
                }
            }

            "o_search_nest" -> {
                state.setFlag("o_nest_looted", true)
                onRequestCheck(
                    ActionCheckSpec("o_nest_search", "巨獣の巣の財宝探索", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 8)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    if (res.overallSuccess) {
                        val gold = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 50
                        ScenarioPartyHelper.grantItem(context, "itm_magic_crystal_3", "魔晶石（3点）", "skill_item", "魔晶石", 300, 3)
                        ScenarioPartyHelper.grantItem(context, "itm_magic_crystal_8", "魔晶石（8点）", "skill_item", "魔晶石", 1600, 1)
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, gold / party.size.coerceAtLeast(1), 0, 0, "巨獣の巣の財宝(${gold}G分配)")
                        state.appendSystem("💎 巣の中から〈魔晶石（3点）〉×3、〈魔晶石（8点）〉×1、金貨【${gold}G】を発見！さらに南の岩壁へ向かう人間の足跡を見つけました！", "魔晶石＆足跡発見")
                    } else {
                        state.setFlag("o_nest_looted", false)
                    }
                    onUiUpdated()
                }
            }

            "o_search_south_wall" -> {
                onRequestCheck(
                    ActionCheckSpec("o_wall_search", "南壁の隠し扉探索", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "自然探索")
                    if (res.overallSuccess) {
                        state.discoveredSecrets.add("#14")
                        state.discoveredSecrets.add("P2")
                        state.discoveredSecrets.add("#17")
                        state.discoveredSecrets.add("B2F")
                        state.unlockedDoors.add("#14")
                        state.appendGm("【隠し扉発見！】南の岩壁の一部が内側へ押し開く『#14 隠し扉』になっているのを見つけました！内側から閉まらないよう手近な大岩をつっかえ棒にして固定すれば、南の『P2:隠し通路』へ進めます。")
                    } else {
                        state.appendGm("岩壁の継ぎ目をまだ見つけられませんでした（再挑戦可）。")
                    }
                    onUiUpdated()
                }
            }

            // Room P1 & P2 Statues & Louise
            "p1_read_scroll" -> {
                state.appendGm(
                    "導きの星神ハルーラの神像の足元に古い羊皮紙があり、交易共通語でこう記されています。\n" +
                        "『鍵を必要とする者は、ハルーラに祈りを捧げよ。いかなることがあろうと、抵抗してはならぬ。』\n" +
                        "パーティ全員、精神抵抗を放棄（無抵抗）してハルーラ像に祈りを捧げます！"
                )
                party.forEach { pc ->
                    val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                    state.pcStatuses[pc.id] = cur.copy(haruhraPermitted = true)
                }
                state.discoveredSecrets.add("#15_warp")
                state.appendSystem("🌟 パーティ全員が温かい星の光に包まれ、『ハルーラに許されし者』となりました！神像の〈★★の鍵〉を安全に受け取れるようになりました。", "神像の許し")
                onUiUpdated()
            }

            "p1_take_key2" -> {
                val permitted = party.any { state.pcStatuses[it.id]?.haruhraPermitted == true }
                if (permitted) {
                    state.setFlag("p1_key2_taken", true)
                    ScenarioPartyHelper.grantItem(context, "grz_star_key_2", "★★の鍵", "gear", "冒険道具", 0, 1)
                    state.appendSystem("🔑 ハルーラ神像の手から真鍮の〈★★の鍵〉×1 を恭しく受け取りました！", "星の鍵入手")
                } else {
                    state.appendSystem("⚡ 祈りの許しを得ずに鍵へ触れた瞬間、強烈な眩暈に襲われて弾き返されました！先に巻物の作法通り『無抵抗で祈り』を捧げてください！", "神像の拒絶")
                }
                onUiUpdated()
            }

            "p2_pray_eve" -> {
                party.forEach { pc ->
                    val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                    state.pcStatuses[pc.id] = cur.copy(evePermitted = true)
                }
                state.discoveredSecrets.add("#15_warp")
                state.discoveredSecrets.add("P1")
                state.appendSystem("🛡 盾神イーヴの神像に無抵抗で祈りを捧げ、全員が『イーヴに許されし者』となりました！P1（ハルーラ像）との瞬間転移が開通しました！", "イーヴの許し")
                onUiUpdated()
            }

            "p2_check_louise" -> {
                state.setFlag("p2_louise_handled", true)
                state.discoveredSecrets.add("#17")
                state.discoveredSecrets.add("B2F")
                ScenarioPartyHelper.grantItem(context, "grz_star_key_3", "★★★の鍵", "gear", "冒険道具", 0, 1)
                val staffHolder = ScenarioPartyHelper.grantMageStaffWeapon(context)
                if (state.diveCount == 1) {
                    state.setFlag("louise_rescued_alive", true)
                    state.appendNpc(
                        "ルイーズ", "遭難していた17歳の少女魔術師（ソーサラーLv2）", "🧙‍♀️", "#A78BFA",
                        "「う、うう……お水……あっ、〈女神の微笑み亭〉の冒険者さん！？よかったぁ……！\n" +
                            "巨獣の巣から隠し扉へ逃げ込んだら内側から開かなくなって、閉じ込められていたんです……。私が拾ったこの〈★★★の鍵〉と予備の〈メイジスタッフ〉を使ってください！東の5つ星の大理石扉（#17）の奥に地下2階への階段があります！」"
                    )
                    state.appendSystem("✨ 依頼③『冒険者ルイーズの生存救出（報酬3,200G）』達成確定！さらに〈★★★の鍵〉×1 と 〈メイジスタッフ〉（${staffHolder}が所持）を受け取りました！", "生存救出成功！")
                } else {
                    state.setFlag("louise_corpse_recovered", true)
                    state.appendGm(
                        "……壁にもたれていた少女魔術師ルイーズは、一度目の探索から時間が経過したことで渇きにより既に息絶えていました……。\n" +
                            "彼女が握りしめていた〈★★★の鍵〉と〈メイジスタッフ〉（${staffHolder}へ追加）、そして彼女の遺骸を丁重に収容しました（依頼③遺骸回収報酬 1,200G）。"
                    )
                    state.appendSystem("🔑 〈★★★の鍵〉×1 と 〈メイジスタッフ〉を入手し、ルイーズの遺骸を収容しました。", "遺骸収容")
                }
                onUiUpdated()
            }

            "warp_to_P1" -> {
                val bothOk = party.any { state.pcStatuses[it.id]?.evePermitted == true }
                if (bothOk) {
                    state.appendSystem("✨ イーヴ神像に触れると白銀の光に包まれ、一瞬で P1『袋小路（ハルーラ神像の前）』へ転移しました！", "神像転移")
                    enterRoom(context, state, "P1")
                } else {
                    state.appendGm("まだイーヴ神像への祈りを捧げていないため転移が起動しません。")
                }
                onUiUpdated()
            }

            "warp_to_P2" -> {
                state.discoveredSecrets.add("P2")
                state.discoveredSecrets.add("#17")
                state.discoveredSecrets.add("B2F")
                state.appendSystem("✨ ハルーラ神像に触れると星光に包まれ、P2『隠し通路（イーヴ神像の前）』へ瞬間転移しました！", "神像転移")
                enterRoom(context, state, "P2")
                onUiUpdated()
            }

            // B2F Gatekeeper Boss
            "b2f_fight_gatekeeper" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "battle_b2f_homunculus",
                        title = "【地下2階への階段・門番の間】ホムンクルス＆チープストーン×3戦",
                        monsters = listOf(
                            "mon_魔法生物_lv5_ホムンクルス" to 1,
                            "mon_魔法生物_lv2_チープストーン" to 3
                        ),
                        leaderSwordShards = 5
                    )
                )
            }

            // Generic room moves
            "move_A" -> { enterRoom(context, state, "A"); onUiUpdated() }
            "move_B" -> { enterRoom(context, state, "B"); onUiUpdated() }
            "move_C" -> { enterRoom(context, state, "C"); onUiUpdated() }
            "move_D" -> { enterRoom(context, state, "D"); onUiUpdated() }
            "move_E1" -> { enterRoom(context, state, "E1"); onUiUpdated() }
            "move_E2" -> { enterRoom(context, state, "E2"); onUiUpdated() }
            "move_F" -> { enterRoom(context, state, "F"); onUiUpdated() }
            "move_G" -> { enterRoom(context, state, "G"); onUiUpdated() }
            "move_H" -> { enterRoom(context, state, "H"); onUiUpdated() }
            "move_I" -> {
                if (state.currentRoomId == "C") {
                    // Cの炎の壁を通過：未看破メンバーに2d+8炎魔法ダメージ（ドワーフは0点）
                    for (pc in party) {
                        val isDwarf = pc.race.contains("ドワーフ") && !pc.race.contains("ダークドワーフ")
                        if (isDwarf) {
                            state.appendSystem("🔥 ${pc.characterName}（ドワーフ）は種族特徴［炎身］により炎の通路を無傷（0点）で突破！", "炎身無効")
                        } else if (!state.flag("c_saw_${pc.id}")) {
                            val bonus = if (state.flag("c_someone_saw_through")) 2 else 0
                            val singleRes = ActionCheckResolver.rollForTargets(
                                context,
                                ActionCheckSpec("c_cross_${pc.id}", "炎の壁通過・精神抵抗", CheckSkillKind.MND_RESIST, CheckExecutionMode.REPRESENTATIVE, 10, extraFlatBonus = bonus),
                                listOf(pc),
                                state
                            )
                            if (singleRes.overallSuccess) {
                                state.setFlag("c_saw_${pc.id}", true)
                                state.setFlag("c_someone_saw_through", true)
                                state.appendSystem("✨ ${pc.characterName} は精神抵抗に成功（達成${singleRes.highestTotal}）し、幻影の炎を無傷で駆け抜けました！", "幻影看破")
                            } else {
                                val fireDmg = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 8
                                val taken = ScenarioPartyHelper.applyDamageToPc(state, pc, fireDmg, isPhysical = false)
                                state.appendSystem("🔥 ${pc.characterName} は幻影の熱に焼かれ、【${taken}点】の炎属性魔法ダメージを受けました！", "炎の壁")
                            }
                        }
                    }
                }
                enterRoom(context, state, "I")
                onUiUpdated()
            }
            "move_J" -> {
                enterRoom(context, state, "J")
                if (!state.flag("j_wraith_resolved")) {
                    state.setFlag("j_wraith_resolved", true)
                    onRequestCheck(
                        ActionCheckSpec("j_wraith_mnd", "拝廊に響く死人の囁き・精神抵抗", CheckSkillKind.MND_RESIST, CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, 12)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "精神抵抗(個別)")
                        var anyPass = false
                        for (o in res.outcomes) {
                            if (o.isSuccess) {
                                anyPass = true
                            } else {
                                val cur = state.pcStatuses[o.charId]
                                if (cur != null) state.pcStatuses[o.charId] = cur.copy(hasWraithCurse = true)
                            }
                        }
                        if (anyPass) {
                            state.setFlag("phantom_weakness_hint", true)
                            state.appendGm("精神抵抗に成功したメンバーは亡霊の嘆きから『礼拝堂のファントムは物理の刃を通さず、魔法や魔剣の力に弱い（魔物知識判定+2）』という真実を聞き取りました！（失敗したメンバーは迷宮を出るか【リムーブ・カース】を受けるまで行為判定-1の呪いを受けます）")
                        } else {
                            state.appendGm("怨嗟の囁きに心を蝕まれ、全員が迷宮を出るまで行為判定-1の呪いを受けてしまいました……！（魔剣の間の『迷宮の案内人』や【リムーブ・カース】で解除可能）")
                        }
                        onUiUpdated()
                    }
                    return
                }
                onUiUpdated()
            }
            "move_K" -> { enterRoom(context, state, "K"); onUiUpdated() }
            "move_L" -> { enterRoom(context, state, "L"); onUiUpdated() }
            "move_M" -> {
                enterRoom(context, state, "M")
                runWaterwayMpDrainCheck(context, state, party, onRequestCheck, onUiUpdated)
            }
            "move_N" -> {
                if (state.currentRoomId == "M") {
                    runWaterwayMpDrainCheck(context, state, party, onRequestCheck) {
                        enterRoom(context, state, "N")
                        onUiUpdated()
                    }
                } else {
                    enterRoom(context, state, "N")
                    onUiUpdated()
                }
            }
            "move_O" -> { enterRoom(context, state, "O"); onUiUpdated() }
            "move_P1" -> { enterRoom(context, state, "P1"); onUiUpdated() }
            "move_P2", "move_P2_from_O" -> { enterRoom(context, state, "P2"); onUiUpdated() }
            "move_B2F" -> { enterRoom(context, state, "B2F"); onUiUpdated() }

            // Return to Guild (Mid-run or Final)
            "exit_to_guild", "fast_return_guild" -> {
                handleReturnToGuild(context, state, forceFinalize = choice.id == "fast_return_guild")
                onUiUpdated()
            }

            "finish_campaign" -> {
                finalizeScenarioSettlement(context, state)
                onUiUpdated()
            }

            "replay_reset" -> {
                ScenarioSaveRepository.resetState(context, ScenarioSaveRepository.SCENARIO_1_ID)
                val fresh = ScenarioRuntimeState(ScenarioSaveRepository.SCENARIO_1_ID)
                ensureInitialized(context, fresh)
                copyStateInto(fresh, state)
                onUiUpdated()
            }
        }
    }

    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedMonsterLvSum: Int
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        if (!victory) {
            state.appendSystem("⚠ 戦闘から撤退しました。態勢を立て直して再挑戦するか、一度大迷宮門から地上へ帰還できます。", "撤退")
            return
        }
        state.addCount("defeated_monster_lv_sum", defeatedMonsterLvSum)

        when (battleId) {
            "battle_f_thorns" -> {
                state.clearedRooms.add("F")
                state.appendGm("茨の怪物ダンシングソーンを撃破しました！静まり返った『F:茨の庭園』には、#8 黄金の彫像、#9 妖精の泉、そして安全な〈薬用キノコ〉の群生が見えます。")
            }
            "battle_g_archers" -> {
                state.clearedRooms.add("G")
                state.appendGm("#10 木人形の射手をすべて粉砕しました！T字路から南（H:迷宮の通路）および東（#11 通路奥・P1方面）へ安全に進めるようになりました。")
            }
            "battle_k_phantom" -> {
                state.clearedRooms.add("K")
                ScenarioPartyHelper.grantItem(context, "grz_holy_silver_candlestick", "聖銀の燭台", "gear", "冒険道具", 0, 1)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 5)
                state.appendGm("礼拝堂を支配していたファントムとドライコープスを浄化しました！祭壇から依頼④の証拠品〈聖銀の燭台〉と〈剣のかけら〉×5 を回収しました！（さらに祭壇を探索することも可能です）")
                state.appendSystem("🕯 依頼④『ファントムの討伐（〈聖銀の燭台〉回収／報酬4,000G）』達成条件クリア！＋〈剣のかけら〉×5 入手！", "ボス討伐達成")
            }
            "battle_o_dinos" -> {
                state.clearedRooms.add("O")
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 4)
                state.appendGm("3頭の巨獣ディノスを打ち倒しました！強化個体から〈剣のかけら〉×4 を回収しました。巣の奥や南側の岩壁をじっくり調査できます！")
                state.appendSystem("🦖 ディノス討伐完了！〈剣のかけら〉×4 を入手しました。", "強敵撃破")
            }
            "battle_b2f_homunculus" -> {
                state.clearedRooms.add("B2F")
                ScenarioPartyHelper.grantItem(context, "grz_ancient_pebble", "古代文字の小石", "gear", "冒険道具", 0, 1)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 5)
                state.appendNpc(
                    "ホムンクルス（地下2階の門番）", "魔剣の迷宮の守護者", "🤖", "#FBBF24",
                    "「……見事ナ実力デス、冒険者タチヨ。第一層ノ試練ノ証〈古代文字の小石〉ヲ授ケマショウ……更ナル深層ハ、マタノ日ニ……」"
                )
                state.appendSystem(
                    "👑 依頼⑤『〈古代文字の小石〉の入手（報酬5,000G）』達成条件クリア！＋〈剣のかけら〉×5 を獲得しました！（残りの部屋を回るか、ギルドへ凱旋帰還できます）",
                    "最奥門番撃破！"
                )
            }
        }
        state.syncPartySheets(party)
    }

    private fun enterRoom(context: Context, state: ScenarioRuntimeState, roomId: String) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.sceneId = "dungeon"
        state.inDungeonMapMode = true
        val firstVisit = state.visitedRooms.add(roomId)
        state.currentRoomId = roomId
        val node = FLOOR_SPEC.rooms.firstOrNull { it.id == roomId }
        val header = "📍 [${node?.code ?: roomId}] ${node?.name ?: roomId}"

        if (!firstVisit && roomId != "P2") {
            state.appendGm("${node?.name ?: roomId} へ移動しました。", header)
            return
        }

        val desc = when (roomId) {
            "A" -> "大迷宮門の階段を下りると、石造りの『迷宮の玄関』に出ました。正面（北）には鉄鋲の打たれた扉（#1）、右手（東）には赤く揺らめく光が漏れる回廊（C）が伸びています。"
            "B" -> "扉の先は湿った胞子が舞う『粘菌の広間』です。床一面に灰白色の粘菌が広がり、その中に傘の赤い〈薬用キノコ〉が点々と生えています。西（#2）と東（#3）にそれぞれ扉があります。"
            "C" -> "東回廊の中央で、天井まで届く激しい『炎の壁』がゴウゴウと通路を塞いでいます！しかしよく観察すると、煙も煤も出ていないことに気づくかもしれません……。"
            "D" -> "厳かな石室の中央に一振りの大剣が突き立てられており、刀身から人の形をした光の化身――『迷宮の案内人』が現れました。北には3つの星が刻まれた白亜の大理石扉（#5 ★★★）、西には鉄扉（#4）があります。"
            "E1" -> "薄暗い牢獄通路の西側に、魔法の錠前（#6）が掛かった鉄格子があります。中では下着姿の屈強な男（ジョージ）が大いびきをかいて眠り込んでいます。"
            "E2" -> "南側の東面にも同じ魔法錠（#7）の掛かった牢があり、中にはバスタードソードや鎧、背負い袋が一式積まれています。さらに南には草木の匂いがする庭園（F）が見えます。"
            "F" -> if ("F" in state.clearedRooms) "静かになった茨の庭園には黄金の彫像（#8）と澄んだ妖精の泉（#9）があります。" else "天井から擬似太陽の光が差し込む地下庭園ですが、足を踏み入れた途端、鋭い棘を持つ植物魔物『ダンシングソーン』が蔓をしならせて襲いかかってきました！"
            "G" -> if ("G" in state.clearedRooms) "破壊された木人形の残骸が転がるT字路です。南は通路（H）、東は長い廊下（#11）の先に袋小路（P1）が見えます。" else "東の扉を開けた先はT字路になっており、30m先の突き当たりに設置された『#10 木人形の射手』が機械仕掛けのボウガンを一斉にこちらへ向けました！"
            "H" -> "通路の脇の安全な窪みで、エルフと人間の先輩冒険者コンビ『ミック』と『アマリア』が携帯食料を広げながら休憩しています。こちらに気づいて気さくに手を振ってきました。"
            "I" -> "南側のT字路の中央に、古びた『#12 木製の箱』がぽつんと置かれています。北はミックたちの通路（H）、西は炎の通路（C）、東は荘厳な拝廊（J）へ続いています。"
            "J" -> "古びた列柱が並ぶ礼拝堂前の『拝廊』です。足を踏み入れた瞬間、どこからともなく無数の死人の囁き声が脳裏に響き渡ります……！北の正面には4つの星が刻まれた両開きの大理石扉（#13 ★★★★）が聳えています。"
            "K" -> if ("K" in state.clearedRooms) "浄化されたライフォスの礼拝堂は静寂を取り戻しています。" else "両開きの大扉を開けると、そこは“始祖神”ライフォスの古い礼拝堂でした。祭壇の上で〈聖銀の燭台〉が青白く揺らめき、霊体の魔物『ファントム』と朽ちた亡者『ドライコープス』が立ち塞がります！"
            "L" -> "★3つの大理石扉を抜けると、冷たい地下水が流れる『地下水道の岸辺』に出ました。東の水際には、力尽きた1人の冒険者の遺骸が横たわっています。"
            "M" -> "水路の両岸と水面に、青白く発光する不気味な粘菌がびっしりとはびこっています。足を踏み入れると、体内のマナ（MP）が吸い寄せられるような感覚が走ります！"
            "N" -> "水路の浅瀬に動物の骨や壊れた武具が散乱しています。さらに東の洞窟（O）からは、大型肉食獣の低く唸る息遣いが微かに響いています……！"
            "O" -> if ("O" in state.clearedRooms) "ディノスを討伐した広い巣穴です。奥には溜め込まれた光る石や、南壁へ続く奇妙な痕跡があります。" else "水路の最奥に開けた広い岩窟――そこに3頭の凶暴な二足歩行竜『ディノス』が縄張りを構えていました！"
            "P1" -> "東通路の突き当たりは静かな袋小路になっており、“導きの星神”ハルーラの美しい神像（#15）が佇んでいます。神像の手には真鍮の〈★★の鍵〉が掲げられ、足元に巻物が置かれています。"
            "P2" -> {
                val darkOk = ActionCheckResolver.hasDarkvisionOrLight(party)
                val darkNote = if (darkOk) "（暗視または光源により視界確保済）" else "（※完全な暗闇のため手探り状態です）"
                val louiseNote = if (!state.flag("p2_louise_handled")) {
                    if (state.diveCount == 1) "\nそして壁際には、探していた17歳の少女魔術師『ルイーズ』が衰弱しながらも息をして倒れています！"
                    else "\nそして壁際には、少女魔術師『ルイーズ』が動かない姿で横たわっています……。"
                } else ""
                "一切の明かりがない秘密の『隠し通路』です${darkNote}。北側には“盾神”イーヴの神像（#16）、東側には5つの星が刻まれた巨大な大理石扉（#17 ★★★★★）があります。$louiseNote"
            }
            "B2F" -> "5つ星の大理石扉を抜けて地下2階への階段を下りると、精緻な魔法陣が刻まれた『門番の間』に出ました。小型の人造人間『ホムンクルス』が3体の『チープストーン』を従え、〈古代文字の小石〉を胸に掲げて待ち構えています！"
            else -> ""
        }
        if (desc.isNotBlank()) state.appendGm(desc, header)
    }

    private fun triggerIronBlockTrap(state: ScenarioRuntimeState, victim: CharacterSheet) {
        state.disarmedTraps.add("#1")
        state.setFlag("door1_opened", true)
        state.addCount("bonus_salvage_gold", 50)
        val raw = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 5
        val dealt = ScenarioPartyHelper.applyDamageToPc(state, victim, raw, isPhysical = true)
        state.appendSystem("💥 天井から鉄塊が落下！${victim.characterName} に物理ダメージ ${raw}点（防護点軽減後【${dealt}点】）！（落下した鉄塊は50G相当として回収）", "罠作動")
    }

    private fun runRotLungCheck(
        context: Context,
        state: ScenarioRuntimeState,
        targets: List<CharacterSheet>,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onDone: () -> Unit
    ) {
        val uninfected = targets.filter { state.pcStatuses[it.id]?.hasRotLungDisease != true }
        if (uninfected.isEmpty()) {
            onDone()
            return
        }
        onRequestCheck(
            ActionCheckSpec("rot_lung_save", "粘菌胞子への抵抗（腐肺病チェック）", CheckSkillKind.VIT_RESIST, CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, 9)
        ) { res ->
            state.appendSystem(res.formatChipText(), "生命抵抗(腐肺病)")
            val newlySick = mutableListOf<String>()
            for (o in res.outcomes) {
                if (!o.isSuccess && state.pcStatuses[o.charId]?.hasRotLungDisease != true) {
                    val cur = state.pcStatuses[o.charId] ?: continue
                    state.pcStatuses[o.charId] = cur.copy(hasRotLungDisease = true)
                    newlySick.add(o.charName)
                }
            }
            if (newlySick.isNotEmpty()) {
                state.appendSystem("🍄 ${newlySick.joinToString("・")} が『腐肺病』（発声・魔法行使-2）に罹患しました！（神聖魔法【キュア・ディジーズ】または迷宮の案内人で治療可能）", "腐肺病発症")
            }
            onDone()
        }
    }

    private fun runWaterwayMpDrainCheck(
        context: Context,
        state: ScenarioRuntimeState,
        party: List<CharacterSheet>,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onDone: () -> Unit
    ) {
        onRequestCheck(
            ActionCheckSpec("m_mp_drain", "発光粘菌のMP吸収に対する精神抵抗", CheckSkillKind.MND_RESIST, CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, 10)
        ) { res ->
            state.appendSystem(res.formatChipText(), "精神抵抗(MP吸収)")
            var totalDrainedNow = 0
            val details = mutableListOf<String>()
            for (o in res.outcomes.filter { !it.isSuccess }) {
                val pc = party.firstOrNull { it.id == o.charId } ?: continue
                val roll = Random.nextInt(1, 7)
                val lost = ScenarioPartyHelper.applyMpLossToPc(state, pc, roll)
                totalDrainedNow += lost
                details.add("${pc.characterName} -${lost}MP")
            }
            if (totalDrainedNow > 0) {
                val cum = state.addCount("drained_mp_m", totalDrainedNow)
                state.appendSystem("💧 発光粘菌にマナを吸われました（${details.joinToString(" / ")} ｜ 累積吸収MP:${cum}点 → 10点ごとに薬用キノコ1個成長！）", "MP吸収")
            }
            onDone()
        }
    }

    private fun triggerPoisonGasTrap(
        context: Context,
        state: ScenarioRuntimeState,
        party: List<CharacterSheet>,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onDone: () -> Unit
    ) {
        state.disarmedTraps.add("#12")
        onRequestCheck(
            ActionCheckSpec("i_poison_gas", "#12 木箱の毒ガス噴出・全員生命抵抗", CheckSkillKind.VIT_RESIST, CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, 10)
        ) { res ->
            state.appendSystem(res.formatChipText(), "生命抵抗(毒ガス)")
            val baseDmg = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 3
            val notes = mutableListOf<String>()
            for (o in res.outcomes) {
                val pc = party.firstOrNull { it.id == o.charId } ?: continue
                val dmg = if (o.isSuccess) (baseDmg + 1) / 2 else baseDmg
                ScenarioPartyHelper.applyDamageToPc(state, pc, dmg, isPhysical = false)
                if (!o.isSuccess) {
                    state.pcStatuses[pc.id]?.let { cur -> state.pcStatuses[pc.id] = cur.copy(hasPoisonDebuff = true) }
                    notes.add("${pc.characterName}:${dmg}点+毒(-1)")
                } else {
                    notes.add("${pc.characterName}:半減${dmg}点")
                }
            }
            state.appendSystem("☠ 木箱から紫色の毒ガスが噴出！（${notes.joinToString(" ／ ")}）", "毒ガス罠")
            onDone()
        }
    }

    private fun grantBox12Loot(context: Context, state: ScenarioRuntimeState) {
        if (state.flag("i_box_looted")) return
        state.setFlag("i_box_looted", true)
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val gold = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 100
        ScenarioPartyHelper.grantItem(context, "grz_star_key_1", "★の鍵", "gear", "冒険道具", 0, 1)
        ScenarioPartyHelper.awardPartyGoldAndExp(context, gold / party.size.coerceAtLeast(1), 0, 0, "木箱(#12)から金貨回収(${gold}G分配)")
        state.appendSystem("🔑 木箱の底から真鍮の〈★の鍵〉×1 と 金貨【${gold}G】（各PCへ分配記帳済）を入手しました！", "鍵＆財宝獲得")
    }

    private fun promptNormalOrMagicDoorUnlock(
        context: Context,
        state: ScenarioRuntimeState,
        party: List<CharacterSheet>,
        doorId: String,
        dc: Int,
        isMagicLock: Boolean,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onUnlocked: () -> Unit
    ) {
        val unlockCasters = party.filter { pc ->
            (pc.skillLevel("lvSor") >= 2 || pc.skillLevel("lvMag") >= 2) &&
                (state.pcStatuses[pc.id]?.currentMp ?: pc.maxMp()) >= 2
        }
        val unlockKeys = ScenarioPartyHelper.countItem(party, "grz_unlock_key", "アンロックキー") +
            ScenarioPartyHelper.countItem(party, "itm_unlock_key", "アンロックキー")
        val shardCount = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")

        val opts = mutableListOf<Pair<String, () -> Unit>>()
        if (!isMagicLock || unlockKeys > 0) {
            val keyNote = if (isMagicLock) "（〈アンロックキー〉1個消費・所持:${unlockKeys}）" else ""
            opts.add("🔧 スカウト解除判定（目標値${dc} / 代表者1名）$keyNote" to {
                if (isMagicLock) {
                    if (!ScenarioPartyHelper.consumeItem(context, "grz_unlock_key", "アンロックキー", 1)) {
                        ScenarioPartyHelper.consumeItem(context, "itm_unlock_key", "アンロックキー", 1)
                    }
                }
                onRequestCheck(
                    ActionCheckSpec("unlock_$doorId", "${doorId} 扉の鍵開け", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, dc)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "解除判定")
                    if (res.overallSuccess) {
                        state.unlockedDoors.add(doorId)
                        state.appendSystem("🔓 ${doorId} の解錠に成功しました！", "解錠成功")
                        onUnlocked()
                    } else {
                        state.appendGm("鍵が固く、一度では開きませんでした（別手段または再挑戦が可能）。")
                    }
                }
            })
        }
        for (caster in unlockCasters) {
            opts.add("✨ ${caster.characterName} が魔法【アンロック】（消費MP2）を行使する" to {
                ScenarioPartyHelper.applyMpLossToPc(state, caster, 2)
                if (!isMagicLock) {
                    state.unlockedDoors.add(doorId)
                    state.appendSystem("✨ ${caster.characterName} の【アンロック】（MP-2）により ${doorId} の通常の鍵が自動解錠されました！", "魔法解錠")
                    onUnlocked()
                } else {
                    val magKey = if (caster.skillLevel("lvSor") >= 2) "lvSor" else "lvMag"
                    val pwr = caster.magicPower(magKey) - (if (state.pcStatuses[caster.id]?.hasRotLungDisease == true) 2 else 0)
                    val d1 = Random.nextInt(1, 7)
                    val d2 = Random.nextInt(1, 7)
                    val total = if (d1 == 1 && d2 == 1) 0 else pwr + d1 + d2
                    if (total >= dc) {
                        state.unlockedDoors.add(doorId)
                        state.appendSystem("✨ ${caster.characterName} の【アンロック】（達成値${total} vs ${dc}）で魔法の鍵が開きました！", "魔法解錠")
                        onUnlocked()
                    } else {
                        state.appendSystem("❌ 【アンロック】の達成値（${total}）が魔法錠の目標値${dc}に届きませんでした。", "解錠失敗")
                    }
                }
            })
        }
        if (shardCount > 0 && "D" in state.visitedRooms) {
            opts.add("⚔ 『迷宮の案内人』を呼んで解錠してもらう（〈剣のかけら〉×1消費）" to {
                if (ScenarioPartyHelper.consumeItem(context, "gear_dx_sword_shard", "剣のかけら", 1)) {
                    state.unlockedDoors.add(doorId)
                    state.appendNpc("迷宮の案内人", "魔剣〈欠片喰らい〉の化身", "⚔", "#FBBF24", "「〈剣のかけら〉確かに頂戴した。その錠前、我が権限にて開け放とう。」")
                    state.appendSystem("🔓 〈剣のかけら〉1個と引き換えに ${doorId} が解錠されました！", "案内人解錠")
                    onUnlocked()
                }
            })
        }

        if (opts.isEmpty()) {
            state.appendSystem("⚠ この魔法の鍵（${doorId}）を開けるには、〈アンロックキー〉（ショップで100G）、真語/魔動機術Lv2【アンロック】、または『迷宮の案内人』（〈剣のかけら〉1個）が必要です！", "解錠手段不足")
            return
        }

        StyledChoiceDialog.Builder(context)
            .setTitle("🔒 ${doorId} の解錠方法を選択")
            .setItems(opts.map { it.first }.toTypedArray()) { _, idx -> opts[idx].second.invoke() }
            .setNegativeButton("やめる", null)
            .show()
    }

    fun showStarDoorKeyDialog(
        context: Context,
        state: ScenarioRuntimeState,
        doorId: String,
        requiredStars: Int,
        destTitle: String,
        onUiUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val loose = availableLooseStarKeys(party, state)
        if (loose.sum() < requiredStars) {
            val insertedInfo = if (state.insertedStarKeys.isNotEmpty()) {
                "\n（※現在他の大理石扉に挿さっている鍵: ${state.insertedStarKeys.entries.joinToString { "${it.key}=${it.value}" }} → その扉の前で回収して使い回せます！）"
            } else ""
            AlertDialog.Builder(context)
                .setTitle("🔑 ${doorId} 大理石の扉（必要星数: ★×${requiredStars}）")
                .setMessage(
                    "現在手元にある星の鍵の合計は ★×${loose.sum()} です（所持: ${loose.joinToString(", ") { "★".repeat(it) }.ifBlank { "なし" }}）。\n" +
                        "大理石の封印扉は『迷宮の案内人』でも開けられず、迷宮内の真鍮の鍵（★・★★・★★★）を合計 ★×${requiredStars} になるよう差し込む必要があります。$insertedInfo"
                )
                .setPositiveButton("OK", null)
                .show()
            return
        }

        // 有効な組み合わせを列挙
        val combos = mutableSetOf<List<Int>>()
        val n = loose.size
        for (mask in 1 until (1 shl n)) {
            val picked = mutableListOf<Int>()
            for (bit in 0 until n) {
                if ((mask and (1 shl bit)) != 0) picked.add(loose[bit])
            }
            if (picked.sum() == requiredStars) {
                combos.add(picked.sorted())
            }
        }

        if (combos.isEmpty()) {
            AlertDialog.Builder(context)
                .setTitle("🔑 組み合わせが合いません")
                .setMessage("手元の鍵（${loose.joinToString("・") { "★".repeat(it) }}）ではちょうど合計 ★×${requiredStars} になりません。他の鍵を探すか、別の扉に挿した鍵を回収して組み替えてください。")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val comboList = combos.toList()
        val labels = comboList.map { c ->
            "🔑 " + c.joinToString(" ＋ ") { "〈${"★".repeat(it)}の鍵〉" } + " を差し込んで開ける（計★${requiredStars}）"
        }.toTypedArray()

        StyledChoiceDialog.Builder(context)
            .setTitle("🔑 ${doorId} 大理石の扉（${"★".repeat(requiredStars)}）解錠")
            .setItems(labels) { _, idx ->
                val chosen = comboList[idx]
                state.insertedStarKeys[doorId] = chosen
                state.unlockedDoors.add(doorId)
                state.appendSystem(
                    "🔓 ${doorId} に ${chosen.joinToString("＋") { "〈${"★".repeat(it)}の鍵〉" }} を差し込むと重厚な大理石扉が音もなく開きました！（先: ${destTitle}）",
                    "大理石扉解錠！"
                )
                onUiUpdated()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    /**
     * 『迷宮の案内人』（D:魔剣の間、および一度出会った後は迷宮内どこからでも呼出可能！Book p.56）
     */
    fun showLabyrinthGuideDialog(
        context: Context,
        state: ScenarioRuntimeState,
        onUiUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val shards = ScenarioPartyHelper.countItem(party, "gear_dx_sword_shard", "剣のかけら")
        state.setFlag("met_labyrinth_guide", true)

        val options = arrayOf(
            "① 1人のHPとMPを最大値まで完全回復（かけら×1）",
            "② 1人の武器を『魔法の武器＋命中+1・物理D+1』強化（かけら×1）",
            "③ 1人の受ける物理・魔法ダメージを『-1点』軽減（かけら×1）",
            "④ 1人の生命・精神抵抗力判定に『+1』ボーナス（かけら×1）",
            "⑤ 1人の毒・腐肺病・呪いをすべて解除（かけら×1）",
            "⑥ 現在地の通常錠/魔法錠/罠を1つ自動解除（※大理石扉は不可・かけら×1）"
        )

        StyledChoiceDialog.Builder(context)
            .setTitle("⚔ 迷宮の案内人（所持〈剣のかけら〉: ${shards}個）")
            .setItems(options) { _, which ->
                if (shards <= 0) {
                    state.appendNpc(
                        "迷宮の案内人", "魔剣〈欠片喰らい〉の化身", "⚔", "#FBBF24",
                        "「我が主たる魔剣〈欠片喰らい〉は〈剣のかけら〉を糧とする。かけらを手に入れたらまた呼ぶがいい（ジョージ救出・ファントム討伐・ディノス討伐・門番討伐や街での魔域討伐で入手可能）。」"
                    )
                    onUiUpdated()
                    return@setItems
                }
                if (which == 5) {
                    val unlockableHere = when (state.currentRoomId) {
                        "A" -> listOf("#1").filter { it !in state.disarmedTraps }
                        "B" -> listOf("#2", "#3").filter { it !in state.unlockedDoors }
                        "E1" -> listOf("#6").filter { it !in state.unlockedDoors }
                        "E2" -> listOf("#7").filter { it !in state.unlockedDoors }
                        "I" -> listOf("#12").filter { it !in state.disarmedTraps }
                        else -> emptyList()
                    }
                    if (unlockableHere.isEmpty()) {
                        state.appendNpc("迷宮の案内人", "魔剣の化身", "⚔", "#FBBF24", "「この部屋には我が力で開けられる錠前や罠はないぞ（星の鍵の大理石扉は我が権限外だ）。」")
                        onUiUpdated()
                        return@setItems
                    }
                    if (ScenarioPartyHelper.consumeItem(context, "gear_dx_sword_shard", "剣のかけら", 1)) {
                        val targetId = unlockableHere.first()
                        state.unlockedDoors.add(targetId)
                        state.disarmedTraps.add(targetId)
                        if (targetId == "#1") state.setFlag("door1_opened", true)
                        if (targetId == "#7") state.setFlag("e2_gear_unlocked", true)
                        state.appendSystem("⚔ 〈剣のかけら〉1個を捧げ、迷宮の案内人が ${targetId} を完全に解除・解錠しました！", "案内人の恩恵")
                        onUiUpdated()
                    }
                    return@setItems
                }

                // 対象PCを1名選択
                val pcNames = party.map { pc ->
                    val st = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                    val tags = st.statusTags().joinToString(" ")
                    "${pc.characterName}（HP ${st.currentHp}/${st.maxHp}・MP ${st.currentMp}/${st.maxMp}）$tags"
                }.toTypedArray()

                StyledChoiceDialog.Builder(context)
                    .setTitle("恩恵を受けるキャラクターを1名選択")
                    .setItems(pcNames) { _, pIdx ->
                        if (!ScenarioPartyHelper.consumeItem(context, "gear_dx_sword_shard", "剣のかけら", 1)) return@setItems
                        val pc = party[pIdx]
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        val updated = when (which) {
                            0 -> cur.copy(currentHp = cur.maxHp, currentMp = cur.maxMp)
                            1 -> cur.copy(guideWeaponBuff = true)
                            2 -> cur.copy(guideArmorBuff = true)
                            3 -> cur.copy(guideResistBuff = true)
                            else -> cur.copy(hasRotLungDisease = false, hasPoisonDebuff = false, hasWraithCurse = false)
                        }
                        state.pcStatuses[pc.id] = updated
                        val effectDesc = when (which) {
                            0 -> "HPとMPが最大値まで完全回復"
                            1 -> "迷宮を出るまで武器が『魔法の武器』化し、命中力+1・物理ダメージ+1（ファントムにも有効！）"
                            2 -> "迷宮を出るまで受けるあらゆるダメージ-1点"
                            3 -> "迷宮を出るまで生命・精神抵抗力+1"
                            else -> "毒・腐肺病・呪いがすべて浄化解除"
                        }
                        state.appendNpc("迷宮の案内人", "魔剣〈欠片喰らい〉の化身", "⚔", "#FBBF24", "「うむ、良き〈剣のかけら〉だ。${pc.characterName} に魔剣の加護を授けよう！」")
                        state.appendSystem("✨ ${pc.characterName}：${effectDesc}！", "魔剣の加護")
                        onUiUpdated()
                    }
                    .show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun handleReturnToGuild(context: Context, state: ScenarioRuntimeState, forceFinalize: Boolean) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val entryFee = party.size * 500
        if (!state.flag("entry_fee_paid_current_dive")) {
            state.addCount("unpaid_entry_fees", entryFee)
        }
        state.setFlag("entry_fee_paid_current_dive", false)

        // 迷宮退出時に一時的な迷宮内バフ・呪い・泉効果をリセットし、宿休養でHP/MP全快
        party.forEach { pc ->
            state.pcStatuses[pc.id] = PcScenarioStatus.fromSheet(pc)
        }
        RaxiaWorldRepositoryCompat.advanceHoursSafe(context, 8)

        val qCount = completedQuestCount(party, state)
        if (forceFinalize || qCount >= 5) {
            finalizeScenarioSettlement(context, state)
        } else {
            state.sceneId = "guild_intermission"
            state.inDungeonMapMode = false
            state.diveCount += 1
            state.appendGm(
                "大迷宮門から地上へ帰還し、〈女神の微笑み亭〉女神前広場支部へ戻りました（休息により全員のHP・MPが全快しました）。\n" +
                    "現在、5件中【${qCount}件】の依頼達成条件を満たしています。キャラクター画面での成長（1回）や地域ショップでの買い物を行ってから再突入するか、ここで最終精算を行えます！",
                "🏛 一時帰還・中間報告"
            )
            state.appendNpc(
                "ジャクリーン・シールズ", "〈女神の微笑み亭〉受付嬢", "💁‍♀️", "#38BDF8",
                "「お帰りなさいませ！無事で何よりです！装備を整えてもう一度〈欠片喰らい〉へ潜りますか？それともここまでの成果で報酬を精算しますか？」"
            )
        }
    }

    private fun finalizeScenarioSettlement(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val lines = mutableListOf<String>()
        var totalPartyGold = state.count("bonus_salvage_gold", 0)
        if (totalPartyGold > 0) {
            lines.add("・迷宮回収品（鉄塊等）換金: +${totalPartyGold}G")
        }
        var clearedQuests = 0

        // 依頼① 薬用キノコ5個
        val mushCnt = ScenarioPartyHelper.countItem(party, "grz_medicinal_mushroom", "薬用キノコ")
        if (mushCnt >= 5) {
            clearedQuests++
            ScenarioPartyHelper.consumeItem(context, "grz_medicinal_mushroom", "薬用キノコ", mushCnt)
            val extraMushGold = (mushCnt - 5) * 150
            totalPartyGold += 1000 + extraMushGold
            lines.add("・依頼①【薬用キノコ採取(${mushCnt}個納品)】達成: +1,000G" + (if (extraMushGold > 0) "（余剰${mushCnt - 5}個買取 +${extraMushGold}G）" else ""))
        } else if (mushCnt > 0) {
            ScenarioPartyHelper.consumeItem(context, "grz_medicinal_mushroom", "薬用キノコ", mushCnt)
            val subGold = mushCnt * 100
            totalPartyGold += subGold
            lines.add("・依頼①【薬用キノコ(${mushCnt}個＜5個)】未達成買取: +${subGold}G")
        }

        // 依頼② 花柄のジェザイル
        if (ScenarioPartyHelper.consumeItem(context, "grz_floral_jezail", "花柄のジェザイル", 1)) {
            clearedQuests++
            totalPartyGold += 2000
            lines.add("・依頼②【愛用品〈花柄のジェザイル〉回収】達成: +2,000G")
        }

        // 依頼③ ルイーズ捜索
        if (state.flag("louise_rescued_alive")) {
            clearedQuests++
            totalPartyGold += 3200
            lines.add("・依頼③【冒険者ルイーズの生存救出】達成: +3,200G")
        } else if (state.flag("louise_corpse_recovered")) {
            clearedQuests++
            totalPartyGold += 1200
            lines.add("・依頼③【冒険者ルイーズの遺骸収容】達成: +1,200G")
        }

        // 依頼④ ファントム討伐（聖銀の燭台）
        if (ScenarioPartyHelper.consumeItem(context, "grz_holy_silver_candlestick", "聖銀の燭台", 1)) {
            clearedQuests++
            totalPartyGold += 4000
            lines.add("・依頼④【礼拝堂のファントム討伐】達成: +4,000G")
        }

        // 依頼⑤ 古代文字の小石
        if (ScenarioPartyHelper.consumeItem(context, "grz_ancient_pebble", "古代文字の小石", 1)) {
            clearedQuests++
            totalPartyGold += 5000
            lines.add("・依頼⑤【地下2階門番〈古代文字の小石〉入手】達成: +5,000G")
        }

        // トレイズの冒険者証（遺族からの謝礼 2,000G）
        if (ScenarioPartyHelper.consumeItem(context, "grz_treize_license", "トレイズの冒険者証", 1)) {
            totalPartyGold += 2000
            lines.add("・特別謝礼【トレイズの冒険者証・遺骸帰還】: +2,000G")
        }

        // 未払い入迷料の差し引き
        val unpaidFee = state.count("unpaid_entry_fees", 0) +
            (if (state.sceneId == "dungeon" && !state.flag("entry_fee_paid_current_dive")) party.size * 500 else 0)
        if (unpaidFee > 0) {
            totalPartyGold -= unpaidFee
            lines.add("・大迷宮門 入迷料後払い精算: -${unpaidFee}G")
        }

        // ジョージ・ハボックがフェロー同行している場合は報酬山分け（人数+1）
        val georgeShare = state.flag("george_joined_fellow")
        val shareDivisor = party.size.coerceAtLeast(1) + (if (georgeShare) 1 else 0)
        val perPcGold = (totalPartyGold / shareDivisor).coerceAtLeast(0)
        if (georgeShare) {
            lines.add("・同行フェロー『ジョージ・ハボック』報酬山分け（1/${shareDivisor}）適用")
            ScenarioPartyHelper.dismissGeorgeHavocFromParty(context)
        }

        // 公式経験点計算：達成依頼数 × 500 ＋ 無力化した魔物レベル合計 × 10（＋1ゾロは自動加算済）
        val monLvSum = state.count("defeated_monster_lv_sum", 0)
        val perPcExp = clearedQuests * 500 + monLvSum * 10
        val bonusHonor = clearedQuests * 5

        ScenarioPartyHelper.awardPartyGoldAndExp(
            context = context,
            perPcGold = perPcGold,
            perPcExp = perPcExp,
            perPcHonor = bonusHonor,
            reason = "シナリオ『魔剣の迷宮〈欠片喰らい〉の冒険』達成報酬(${clearedQuests}件達成)"
        )

        state.isCompleted = true
        state.sceneId = "completed"
        state.inDungeonMapMode = false

        state.appendNpc(
            "ジャクリーン・シールズ", "〈女神の微笑み亭〉受付嬢", "💁‍♀️", "#38BDF8",
            "「お見事です皆さん！〈欠片喰らい〉の依頼を【${clearedQuests}件】も達成されるなんて、グランゼール中の話題になりますよ！\n" +
                "こちらが今回の正式な報酬と経験点の精算書です。またいつでも〈女神の微笑み亭〉へ顔を出してくださいね！」"
        )
        state.appendSystem(
            "🏆 『魔剣の迷宮〈欠片喰らい〉の冒険』クリア精算完了！\n" +
                lines.joinToString("\n") + "\n" +
                "━━━━━━━━━━━━━━\n" +
                "💰 各PC獲得報酬: +${perPcGold} G\n" +
                "⭐ 各PC獲得経験点: +${perPcExp} EXP（達成${clearedQuests}件×500 + 撃破魔物Lv計${monLvSum}×10 ※1ゾロEXP別途自動反映済）\n" +
                "🎖 各PC獲得名誉点: +${bonusHonor} 点（〈剣のかけら〉はギルド窓口でさらに名誉点奉納可能！）",
            "シナリオ完結"
        )
    }

    private fun copyStateInto(src: ScenarioRuntimeState, dst: ScenarioRuntimeState) {
        dst.sceneId = src.sceneId
        dst.currentRoomId = src.currentRoomId
        dst.inDungeonMapMode = src.inDungeonMapMode
        dst.diveCount = src.diveCount
        dst.isCompleted = src.isCompleted
        dst.pendingBattleId = src.pendingBattleId
        dst.visitedRooms.clear(); dst.visitedRooms.addAll(src.visitedRooms)
        dst.clearedRooms.clear(); dst.clearedRooms.addAll(src.clearedRooms)
        dst.unlockedDoors.clear(); dst.unlockedDoors.addAll(src.unlockedDoors)
        dst.disarmedTraps.clear(); dst.disarmedTraps.addAll(src.disarmedTraps)
        dst.discoveredSecrets.clear(); dst.discoveredSecrets.addAll(src.discoveredSecrets)
        dst.insertedStarKeys.clear(); dst.insertedStarKeys.putAll(src.insertedStarKeys)
        dst.flags.clear(); dst.flags.addAll(src.flags)
        dst.counters.clear(); dst.counters.putAll(src.counters)
        dst.pcStatuses.clear(); dst.pcStatuses.putAll(src.pcStatuses)
        dst.chatHistory.clear(); dst.chatHistory.addAll(src.chatHistory)
    }
}

private object RaxiaWorldRepositoryCompat {
    fun advanceHoursSafe(context: Context, hours: Int) {
        try {
            com.example.sw25floating.world.RaxiaWorldRepository.advanceWorldHours(context, hours)
        } catch (_: Exception) {
        }
    }
}
