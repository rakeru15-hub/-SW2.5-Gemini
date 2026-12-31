package com.example.sw25floating.scenario

import android.content.Context
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.FellowActionRow
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.world.RaxiaWorldRepository

/**
 * 『鉄道の都キングスフォール』（KF）収録 公式シナリオ完全実装エンジン
 * 1. シナリオ1『ラブソングの行方』（推奨Lv.1〜2 / KF p.48〜59）
 *    - 11月3日12:00開始〜11月5日天誅祭までの15分単位タイムテーブル＆環城線移動（15分）
 *    - 全7駅区調査、学究院センドア教授のゴーレム耐久実験、ガグホーゲン隠れ家到着時刻3分岐、天誅祭藁人形回収、3結末
 * 2. シナリオ2『地下鉄遺跡にて……』（推奨Lv.3〜4 / KF p.60〜77）
 *    - アウンガルテン地下の魔動機文明地下鉄遺跡・全20エリアダンジョンマップ
 *    - ルー・アレー邂逅、保線管理者フェロー『クヤ（Lv3）』同行、ケイトのメモ「12253144」パズル、魔動小艇水路航行、魔動炉再起動と瀑布消滅、車両基地前クライマックス決戦
 */
object KingsfallScenarioEngine {

    const val SCENARIO_KF1_ID = "kingsfall_s1_love_song"
    const val SCENARIO_KF2_ID = "kingsfall_s2_subway_ruins"
    const val KUYA_FELLOW_ID = "kf_fellow_kuya"

    /**
     * KF p.77 公式フェロー：地下鉄保線管理者『クヤ』（ルーンフォーク・女・Lv3：マギテック3／シューター3）
     */
    fun buildKuyaFellow(): FellowProfile = FellowProfile(
        id = KUYA_FELLOW_ID,
        name = "クヤ（地下鉄遺跡・保線管理者フェロー）",
        level = 3,
        race = "ルーンフォーク",
        skillsSummary = "マギテック3 / シューター3（MP20・報酬不要）",
        inParty = true,
        wantsReward = false,
        preferFrontline = false,
        bioNote = "『保線管理ユニット・クヤ、皆様の安全運行を護衛いたします』アウンガルテン地下の地下鉄遺跡で300年以上任務を続けていた女性型ルーンフォーク（KF p.77準拠）。",
        rows = listOf(
            FellowActionRow("1〜2", 7, listOf(
                FellowActionOption("魔動機術【ヒーリング・バレット】治癒射撃", "「応急修復弾、発射します」", "heal_single", 14, k = 0, crit = 13, bonusVal = 5, resistType = "none", costNote = "MP1・弾丸1")
            )),
            FellowActionRow("3〜4", 8, listOf(
                FellowActionOption("【ターゲットサイト】＋【ソリッド・バレット】", "「照準補正完了、排除します！」", "phys_ranged", 15, k = 20, crit = 10, bonusVal = 5, costNote = "MP2・弾丸1")
            )),
            FellowActionRow("5", 9, listOf(
                FellowActionOption("〈ガン〉弾丸装填＆保線警戒", "「残弾補充、周囲の安全を確認中」", "buff_party", 14, buffKey = "protection", costNote = "装填")
            )),
            FellowActionRow("6", 10, listOf(
                FellowActionOption("【ターゲットサイト】＋【クリティカル・バレット】", "「急所ロックオン――貫通射撃！」", "phys_ranged", 17, k = 20, crit = 9, bonusVal = 5, costNote = "MP3・弾丸1")
            ))
        )
    )

    // =========================================================================
    // シナリオ1『ラブソングの行方』都内駅区路線図マップ
    // =========================================================================
    val LOVE_SONG_CITY_SPEC = DungeonFloorSpec(
        floorId = "kf_ring_line_city",
        title = "首都キングスフォール 環城線＆首都東西線マップ",
        rooms = listOf(
            DungeonRoomNode("KF_GT", "①中央駅", "グランドターミナル駅＆ジェーン邸", 500, 480, "🚂"),
            DungeonRoomNode("KF_TRAINEYA", "②北東", "トライネヤ駅（歌声工房・蜘蛛の巣団）", 790, 250, "🎵"),
            DungeonRoomNode("KF_AUEN", "③北部", "アウンガルテン駅（学びの道・学究院）", 500, 140, "🏛"),
            DungeonRoomNode("KF_GROSSO", "⑤西部", "グロッソ港駅（魚河岸・月と錨亭）", 170, 480, "⚓"),
            DungeonRoomNode("KF_TWIN", "⑥南西", "双子駅（カイミット漁港・サシャ職人街）", 230, 790, "🚃"),
            DungeonRoomNode("KF_GAG", "⑧南東", "ガグホーゲン駅（グックスの隠れ家）", 800, 780, "🏚"),
            DungeonRoomNode("KF_PARK", "東西線", "中央平和公園駅（天誅祭・藁人形）", 340, 480, "🗽")
        ),
        edges = listOf(
            DungeonDoorEdge("kf_e1", "KF_GT", "KF_TRAINEYA", "環城線15分"),
            DungeonDoorEdge("kf_e2", "KF_TRAINEYA", "KF_AUEN", "環城線15分"),
            DungeonDoorEdge("kf_e3", "KF_AUEN", "KF_GROSSO", "環城線15分"),
            DungeonDoorEdge("kf_e4", "KF_GROSSO", "KF_TWIN", "環城線15分"),
            DungeonDoorEdge("kf_e5", "KF_TWIN", "KF_GAG", "環城線15分"),
            DungeonDoorEdge("kf_e6", "KF_GAG", "KF_TRAINEYA", "環城線15分"),
            DungeonDoorEdge("kf_e7", "KF_GT", "KF_GAG", "環城線15分"),
            DungeonDoorEdge("kf_e8", "KF_GT", "KF_PARK", "東西線15分"),
            DungeonDoorEdge("kf_e9", "KF_PARK", "KF_GROSSO", "東西線15分")
        )
    )

    // =========================================================================
    // シナリオ2『地下鉄遺跡にて……』全20エリアマップ（KF p.62準拠）
    // =========================================================================
    val SUBWAY_RUINS_SPEC = DungeonFloorSpec(
        floorId = "kf_subway_ruins_20",
        title = "アウンガルテン地下・魔動機文明地下鉄遺跡（全20エリア）",
        rooms = listOf(
            DungeonRoomNode("R01", "1", "南駅の東岸ホーム（入口）", 840, 860, "🚪"),
            DungeonRoomNode("R02", "2", "待避所A", 840, 680, "🔦"),
            DungeonRoomNode("R03", "3", "転移室", 940, 680, "🔮"),
            DungeonRoomNode("R04", "4", "遺跡深部（ルー・アレー）", 940, 480, "🌙"),
            DungeonRoomNode("R05", "5", "待避所B（保線管理者クヤ）", 840, 480, "🤖"),
            DungeonRoomNode("R06", "6", "北桟橋", 700, 320, "⚓"),
            DungeonRoomNode("R07", "7", "魔動小艇格納庫（12253144）", 840, 300, "🚤"),
            DungeonRoomNode("R08", "8", "地下水路の瀑布", 520, 480, "🌊", environment = "自然"),
            DungeonRoomNode("R09", "9", "南桟橋", 670, 760, "⚓"),
            DungeonRoomNode("R10", "10", "南駅の西岸ホーム", 560, 860, "🚉"),
            DungeonRoomNode("R11", "11", "待避所C", 430, 860, "🚪"),
            DungeonRoomNode("R12", "12", "警備室（赤い光線の罠）", 430, 700, "🚨"),
            DungeonRoomNode("R13", "13", "物置（魔晶石・魔符）", 300, 700, "📦"),
            DungeonRoomNode("R14", "14", "管制室", 430, 540, "🖥"),
            DungeonRoomNode("R15", "15", "魔動炉室（水門制御）", 280, 540, "⚙"),
            DungeonRoomNode("R16", "16", "鉄橋（狙撃警戒）", 430, 360, "🌉"),
            DungeonRoomNode("R17", "17", "西桟橋", 350, 260, "⚓"),
            DungeonRoomNode("R18", "18", "西駅のホーム", 220, 260, "🚉"),
            DungeonRoomNode("R19", "19", "車両基地前（決戦）", 120, 260, "⚔"),
            DungeonRoomNode("R20", "20", "車両基地（列車砲）", 120, 110, "🚂")
        ),
        edges = listOf(
            DungeonDoorEdge("sr_1_2", "R01", "R02", "線路通路"),
            DungeonDoorEdge("sr_2_3", "R02", "R03", "側扉"),
            DungeonDoorEdge("sr_3_4", "R03", "R04", "転移装置", DoorLockKind.MAGIC_LOCK),
            DungeonDoorEdge("sr_2_5", "R02", "R05", "北通路"),
            DungeonDoorEdge("sr_5_6", "R05", "R06", "階段"),
            DungeonDoorEdge("sr_6_7", "R06", "R07", "格納庫扉", DoorLockKind.PASSWORD_LOCK),
            DungeonDoorEdge("sr_6_8", "R06", "R08", "水路"),
            DungeonDoorEdge("sr_6_9", "R06", "R09", "水路(小艇)"),
            DungeonDoorEdge("sr_9_10", "R09", "R10", "西岸階段"),
            DungeonDoorEdge("sr_10_11", "R10", "R11", "連絡路"),
            DungeonDoorEdge("sr_11_12", "R11", "R12", "警備扉"),
            DungeonDoorEdge("sr_12_13", "R12", "R13", "物置扉", DoorLockKind.NORMAL_LOCK),
            DungeonDoorEdge("sr_12_14", "R12", "R14", "北廊下"),
            DungeonDoorEdge("sr_14_15", "R14", "R15", "隔壁", DoorLockKind.MAGIC_LOCK),
            DungeonDoorEdge("sr_14_16", "R14", "R16", "鉄橋路"),
            DungeonDoorEdge("sr_8_17", "R08", "R17", "水門水路"),
            DungeonDoorEdge("sr_16_18", "R16", "R18", "西連絡"),
            DungeonDoorEdge("sr_17_18", "R17", "R18", "桟橋階段"),
            DungeonDoorEdge("sr_18_19", "R18", "R19", "大軌道"),
            DungeonDoorEdge("sr_19_20", "R19", "R20", "基地大扉")
        )
    )

    // =========================================================================
    // 初期化 ＆ ステータスバナー
    // =========================================================================
    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (state.chatHistory.isNotEmpty()) return

        if (state.scenarioId == SCENARIO_KF1_ID) {
            state.inDungeonMapMode = true
            state.currentRoomId = "KF_GT"
            state.visitedRooms.add("KF_GT")
            state.setCount("kf1_min", 12 * 60) // 11月3日 12:00開始（0分=11月3日00:00）
            ScenarioPartyHelper.grantItem(context, "kf_itm_guild_free_pass", "冒険者無料鉄道パス（依頼中貸与）", "gear", "乗車券・通行証", 0, 1)
            state.appendGm(
                "11月3日正午――『天誅祭』を明後日に控えて活気づく首都キングスフォール。\n" +
                    "グランドターミナル駅2階の中堅冒険者ギルド〈軌上の鉄獣〉にて、ドワーフの支部長ダン・ラッシャーが声を潜めて君たちを応接室へ招き入れた。",
                "🚂 シナリオ1『ラブソングの行方』"
            )
            state.appendNpc(
                "ダン・ラッシャー", "〈軌上の鉄獣〉支部長（ドワーフ／143歳）", "🍺", "#F59E0B",
                "「鉄道卿クルーク家に嫁いだジェーン・クルーク夫人からの極秘依頼だ。亡き夫マテオ卿が遺した“愛の歌が録音された魔動機”を、退職したメイドのメイレンが持ち出して行方を眩ませたらしい。天誅祭の11月5日になる前に内密に取り戻せば報酬1,000G＋秘密厳守ボーナス500Gだ。依頼用の〈冒険者無料鉄道パス〉を渡しておくぞ！」"
            )
        } else {
            state.inDungeonMapMode = true
            state.currentRoomId = "R01"
            state.visitedRooms.add("R01")
            state.setCount("kf2_time", 0)
            state.setCount("kf2_keys", 6)
            state.appendGm(
                "北部アウンガルテン駅区・最大手冒険者ギルド〈智恵の鍵〉。\n" +
                    "地下遺跡群の浅層で見つかった“開かずの大扉”が突如開放され、その奥に魔動機文明時代の『地下鉄遺跡』が広がっていることが判明した！",
                "🚇 シナリオ2『地下鉄遺跡にて……』"
            )
            state.appendNpc(
                "マデリン", "〈智恵の鍵〉受付嬢（エルフ／98歳）", "🔑", "#38BDF8",
                "「皆さんには先行調査隊として地下鉄遺跡の奥を調査し、危険な魔動機や蛮族の侵入がないか確認していただきます。支給品として〈アンロックキー〉を6本お渡ししますね。基本報酬は1人1,500G、重要な発見があれば追加1,000Gをお約束します！」"
            )
        }
    }

    fun formatKf1Clock(totalMinutesFromNov3Zero: Int): String {
        val dayOffset = totalMinutesFromNov3Zero / (24 * 60)
        val dayOfMonth = 3 + dayOffset
        val rem = totalMinutesFromNov3Zero % (24 * 60)
        val hh = rem / 60
        val mm = rem % 60
        return String.format("11月%d日 %02d:%02d", dayOfMonth, hh, mm)
    }

    private fun advanceKf1Minutes(context: Context, state: ScenarioRuntimeState, addMin: Int) {
        val prev = state.count("kf1_min", 12 * 60)
        val next = prev + addMin
        state.setCount("kf1_min", next)
        val deltaHours = (next / 60) - (prev / 60)
        if (deltaHours > 0) {
            RaxiaWorldRepository.advanceWorldHours(context, deltaHours)
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        return if (state.scenarioId == SCENARIO_KF1_ID) {
            val clk = formatKf1Clock(state.count("kf1_min", 720))
            val roomName = LOVE_SONG_CITY_SPEC.rooms.firstOrNull { it.id == state.currentRoomId }?.name ?: "都内"
            val clueCnt = listOf("kf1_maid_room", "kf1_twin_done", "kf1_grosso_done", "kf1_robert_done", "kf1_gucks_cleared").count { state.flag(it) }
            "🕒 ${clk}（期限:11/4 24:00） ｜ 📍${roomName} ｜ 手がかり:${clueCnt}/5"
        } else {
            val room = SUBWAY_RUINS_SPEC.rooms.firstOrNull { it.id == state.currentRoomId }
            val keys = state.count("kf2_keys", 0)
            val tCnt = state.count("kf2_time", 0)
            val boat = if (state.flag("kf2_boat_ready")) "🚤小艇稼働" else "小艇未起動"
            val furnace = if (state.flag("kf2_furnace_on")) "⚙水門閉(滝消滅)" else "🌊瀑布あり"
            "📍[${room?.code ?: "1"}] ${room?.name ?: "地下鉄遺跡"} ｜ ⏱経過:${tCnt} ｜ 🔑鍵:${keys} ｜ ${boat}・${furnace}"
        }
    }

    // =========================================================================
    // 選択肢生成
    // =========================================================================
    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        if (state.isCompleted) {
            return listOf(
                ScenarioChoiceOption("kf_exit_world", "🗺", "キングスフォール市街（世界地図）へ戻る", "", "クリア済み", "move"),
                ScenarioChoiceOption("kf_replay_reset", "🔄", "このシナリオを最初からもう一度遊ぶ", "", "進行リセット", "warn")
            )
        }
        return if (state.scenarioId == SCENARIO_KF1_ID) {
            buildKf1Choices(state)
        } else {
            buildKf2Choices(state)
        }
    }

    private fun buildKf1Choices(state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()
        val cur = state.currentRoomId
        val curMin = state.count("kf1_min", 720)
        val hh = (curMin % 1440) / 60
        val trainRunning = hh in 6..23

        when (cur) {
            "KF_GT" -> {
                if (!state.flag("kf1_maid_room")) {
                    out.add(ScenarioChoiceOption("kf1_investigate_jane", "🔍", "ジェーン夫人邸を訪ね、メイレンの私室を調べる［探索DC10 / +45分］", "「まずはジェーン様のお屋敷でメイレンの部屋を調べさせてください」", "似顔絵と立ち寄り先の手がかりを入手", "check"))
                }
                if (state.flag("kf1_song_recovered") || curMin >= 2880) {
                    out.add(ScenarioChoiceOption("kf1_report_jane", "🏆", "ジェーン夫人とダン支部長へ結果を報告して依頼を締めくくる", "「ジェーン様、ご依頼の品をお持ちしました！」", "結末判定＆報酬・経験点精算", "primary"))
                }
            }
            "KF_TWIN" -> {
                if (!state.flag("kf1_twin_done")) {
                    out.add(ScenarioChoiceOption("kf1_ask_twin", "🗣", "カイミット漁港の実家とサシャ職人街の親友サリーに聞き込む［+60分］", "「メイレンさんの最近の様子や交際相手をご存じありませんか？」", "恋人『グックス』の人物像とグロッソ港デートの情報を入手", "primary"))
                }
            }
            "KF_GROSSO" -> {
                if (state.flag("kf1_maid_room") && !state.flag("kf1_grosso_done")) {
                    out.add(ScenarioChoiceOption("kf1_ask_grosso", "🎲", "似顔絵を手に港の飲食店街で聞き込みを行う［聞き込みDC11 / +60分］", "「この似顔絵の男女を見かけませんでしたか？」", "成功でトライネヤ歌声工房とガグホーゲン方面の足取り判明", "check"))
                }
            }
            "KF_TRAINEYA" -> {
                if ((state.flag("kf1_grosso_done") || state.flag("kf1_twin_done")) && !state.flag("kf1_robert_done")) {
                    out.add(ScenarioChoiceOption("kf1_visit_mortane", "🎵", "モルタネ工房（歌声工房）の絵師ロバートを訪ねる［真偽/聞き込みDC11 / +45分］", "「グックスという男が録音魔動機を持ち込まなかったか教えてください！」", "結婚詐欺師グックスの隠れ家と『中央平和公園』のヒント", "check"))
                }
            }
            "KF_AUEN" -> {
                if (!state.flag("kf1_sendor_done")) {
                    out.add(ScenarioChoiceOption("kf1_sendor_golem", "🗿", "“学びの道”で学究院センドア教授のゴーレム物理耐久実験に協力する", "「教授の実験相手ですね、私たちの腕で試してみましょう！」", "ストーンサーバント模擬戦 → 謝礼300G＆緊急時の教授人脈獲得！", "combat"))
                }
            }
            "KF_GAG" -> {
                if (state.flag("kf1_robert_done") && !state.flag("kf1_gucks_cleared")) {
                    out.add(ScenarioChoiceOption("kf1_raid_gucks", "⚔", "ガグホーゲン裏路地・グックスの隠れ家へ突入する！", "「メイレンさんを解放しろ！覚悟！」", "到着時刻（11/4 18:00 / 24:00）によりメイレンの安否が分岐！", "combat"))
                }
            }
            "KF_PARK" -> {
                if (state.flag("kf1_gucks_cleared") && !state.flag("kf1_song_recovered")) {
                    out.add(ScenarioChoiceOption("kf1_search_effigy", "🗽", "天誅祭の巨大ザークルセス藁人形から録音魔動機を探す［探索/マナサーチDC11 / +30分］", "「藁人形の胸のあたりに魔動機の反応があるはずだ！」", "燃やされる前にマテオ卿の愛の歌を回収！", "check"))
                }
            }
        }

        // 移動選択肢（環城線15分 または 深夜徒歩45分）
        val neighbors = LOVE_SONG_CITY_SPEC.edges
            .filter { it.fromRoomId == cur || it.toRoomId == cur }
            .map { if (it.fromRoomId == cur) it.toRoomId else it.fromRoomId }
            .distinct()
        for (nid in neighbors) {
            val node = LOVE_SONG_CITY_SPEC.rooms.firstOrNull { it.id == nid } ?: continue
            val minCost = if (trainRunning) 15 else 45
            val modeTxt = if (trainRunning) "魔動列車15分(無料パス)" else "深夜運休・徒歩45分"
            out.add(ScenarioChoiceOption("move_${nid}", "🚃", "[${node.code}] ${node.name} へ移動", "", modeTxt, "move"))
        }

        out.add(ScenarioChoiceOption("kf1_rest_morning", "🛏", "宿屋で翌朝06:00まで休息する（HP/MP全回復）", "", "時間が翌朝06:00まで経過します（期限に注意！）", "sub"))
        out.add(ScenarioChoiceOption("kf_exit_world", "🗺", "いったんキングスフォール市街（世界地図）へ戻る", "", "進行状況は自動保存されます", "sub"))
        return out
    }

    private fun buildKf2Choices(state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()
        val cur = state.currentRoomId

        when (cur) {
            "R01" -> {
                if (!state.flag("kf2_r01_checked")) {
                    out.add(ScenarioChoiceOption("kf2_check_r01", "🔍", "南駅の東岸ホームの路線図と改札機を調べる［見識/探索DC10］", "「魔動機文明時代の地下鉄路線図が残っているぞ」", "遺跡全体の構造を把握", "check"))
                }
            }
            "R03" -> {
                out.add(ScenarioChoiceOption("move_R04", "🔮", "転移装置を起動して『4:遺跡深部』へ転移する", "「魔方陣が生きている……転移してみよう！」", "学究院総長ルー・アレーとの邂逅", "primary"))
            }
            "R04" -> {
                if (!state.flag("kf2_met_lou")) {
                    out.add(ScenarioChoiceOption("kf2_talk_lou", "🌙", "ナイトメアの少女『“いまだ果てなき”ルー・アレー』と話す", "「こんな遺跡の深部に一人で……あなたが学究院の総長ですか？」", "〈管理者用魔動鍵〉＆〈魔晶石5点〉×6を入手！", "primary"))
                }
            }
            "R05" -> {
                if (!state.flag("kf2_kuya_saved")) {
                    out.add(ScenarioChoiceOption("kf2_save_kuya", "⚔", "ダークスイーパーに襲われている女性型ルーンフォークを助ける！", "「加勢するぞ、下がっていろ！」", "勝利で保線管理者フェロー『クヤ(Lv3)』が仲間に合流！", "combat"))
                }
            }
            "R06" -> {
                if (!state.flag("kf2_r07_unlocked")) {
                    out.add(ScenarioChoiceOption("kf2_solve_12253144", "🔢", "格納庫のナンバーロック（ケイトの連立方程式メモ）を解読する", "「A+B=37, A+C=43, B+C=56, B+D=69, C+D=75……数字はこれだ！」", "解読成功で『7:魔動小艇格納庫』が解錠！", "check"))
                }
                if (state.flag("kf2_boat_ready")) {
                    out.add(ScenarioChoiceOption("kf2_boat_to_R09", "🚤", "魔動小艇で地下水路を南下し『9:南桟橋』へ渡る（MP2消費）", "「小艇に魔力を供給して西岸側の南桟橋へ渡ろう！」", "東岸エリアから西岸エリアへ進出", "move"))
                    if (state.flag("kf2_furnace_on")) {
                        out.add(ScenarioChoiceOption("kf2_boat_to_R17", "🚤", "瀑布が消えた水路を魔動小艇で直進し『17:西桟橋』へ渡る（MP3消費）", "「水門が閉じて滝が止まっている！一気に西駅側へ進もう！」", "鉄橋の狙撃を回避して西駅へ上陸可能", "move"))
                    }
                }
            }
            "R07" -> {
                if (!state.flag("kf2_boat_ready")) {
                    out.add(ScenarioChoiceOption("kf2_activate_boat", "🚤", "魔動小艇を起動して北桟橋へ係留する", "「よし、魔動小艇のエンジンが生きてるぞ！」", "地下水路の航行が解禁！", "primary"))
                }
            }
            "R09" -> {
                if (state.flag("kf2_boat_ready")) {
                    out.add(ScenarioChoiceOption("kf2_boat_to_R06", "🚤", "魔動小艇で『6:北桟橋』へ戻る（MP2消費）", "", "東岸エリアへ戻る", "move"))
                }
            }
            "R12" -> {
                if (!state.flag("kf2_trap12_done")) {
                    out.add(ScenarioChoiceOption("kf2_disarm_laser", "🚨", "警備室の赤い光線センサーを解除する［解除DC11 または アンロックキー］", "「赤い光線が張り巡らされている……慎重に解除しよう」", "警報と電撃トラップを無力化", "check"))
                }
            }
            "R13" -> {
                if (!state.flag("kf2_loot13_done")) {
                    out.add(ScenarioChoiceOption("kf2_loot_storage", "📦", "物置の補給コンテナを開ける（要アンロックキー1本または解除DC12）", "「魔動機文明時代の予備魔晶石が残っているかもしれない！」", "〈魔晶石5点〉×4＆〈陽光の魔符+2〉を入手", "primary"))
                }
            }
            "R14" -> {
                if (!state.flag("kf2_r15_unlocked")) {
                    out.add(ScenarioChoiceOption("kf2_unlock_furnace_door", "🖥", "管制室のコンソールを操作し魔動炉室の隔壁を開く［見識DC11 / 管理者用魔動鍵］", "「管理者用魔動鍵を差し込んで隔壁ロックを解除するぞ！」", "『15:魔動炉室』への扉を開放", "check"))
                }
            }
            "R15" -> {
                if (!state.flag("kf2_furnace_battle_won")) {
                    out.add(ScenarioChoiceOption("kf2_battle_furnace", "⚔", "魔動炉を占拠する暴走魔動機（ブルドルン＆ザーレィ）を排除する！", "「魔動炉を壊さないよう一気に仕留めるぞ！」", "勝利で魔動炉再起動＆水門閉鎖（瀑布消滅）！", "combat"))
                }
            }
            "R16" -> {
                if (!state.flag("kf2_bridge_crossed")) {
                    out.add(ScenarioChoiceOption("kf2_cross_bridge", "🌉", "対岸からの狙撃を警戒しつつ鉄橋を突破する［危険感知DC12］", "「伏せろ、車両基地側から狙撃してくるぞ！」", "突破して『18:西駅のホーム』へ到達", "check"))
                }
            }
            "R19" -> {
                if (!state.flag("kf2_boss_won")) {
                    val bombWarn = if (state.count("kf2_time", 0) >= 5) "⚠時間経過により時限爆弾設置済み！" else "迅速な進軍により爆弾設置前に奇襲成功！"
                    out.add(ScenarioChoiceOption("kf2_final_battle", "⚔", "車両基地を占拠するアンドロスコーピオン部隊と決戦！", "「地下鉄遺跡を蛮族の拠点にはさせない！総員、突撃！」", bombWarn, "combat"))
                }
            }
            "R20" -> {
                if (state.flag("kf2_boss_won")) {
                    out.add(ScenarioChoiceOption("kf2_complete_report", "🏆", "古代列車砲〈レイルウェイカノン〉を記録し〈智恵の鍵〉へ帰還報告する", "「車両基地の安全確保完了！マデリンさんに報告しよう！」", "報酬2,500G＆経験点1,250点・名誉点25点獲得", "primary"))
                }
            }
        }

        // 隣接部屋への移動
        for (edge in SUBWAY_RUINS_SPEC.edges) {
            val nextId = when (cur) {
                edge.fromRoomId -> edge.toRoomId
                edge.toRoomId -> edge.fromRoomId
                else -> null
            } ?: continue
            if (cur == "R03" && nextId == "R04") continue
            if (nextId == "R07" && !state.flag("kf2_r07_unlocked")) continue
            if (nextId == "R15" && !state.flag("kf2_r15_unlocked")) continue
            if ((cur == "R06" && nextId == "R09") || (cur == "R09" && nextId == "R06")) continue
            if ((cur == "R08" || nextId == "R08") && !state.flag("kf2_furnace_on")) continue
            if (cur == "R16" && nextId == "R18" && !state.flag("kf2_bridge_crossed")) continue
            if (cur == "R19" && nextId == "R20" && !state.flag("kf2_boss_won")) continue

            val node = SUBWAY_RUINS_SPEC.rooms.firstOrNull { it.id == nextId } ?: continue
            out.add(ScenarioChoiceOption("move_${nextId}", "🚶", "[${node.code}] ${node.name} へ進む", "", edge.label, "move"))
        }

        out.add(ScenarioChoiceOption("kf_exit_world", "🗺", "いったんキングスフォール市街（世界地図）へ戻る", "", "進行状況は自動保存されます", "sub"))
        return out
    }

    // =========================================================================
    // 選択肢ハンドラ ＆ 戦闘終了コールバック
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
        if (choice.playerSpeechText.isNotBlank()) state.appendPlayer(choice.playerSpeechText)

        if (choice.id == "kf_exit_world") {
            onExitToWorldMap("dorden_kingsfall")
            return
        }
        if (choice.id == "kf_replay_reset") {
            val sid = state.scenarioId
            ScenarioSaveRepository.resetState(context, sid)
            state.chatHistory.clear()
            state.flags.clear()
            state.counters.clear()
            state.visitedRooms.clear()
            state.clearedRooms.clear()
            state.isCompleted = false
            ensureInitialized(context, state)
            onUiUpdated()
            return
        }

        if (state.scenarioId == SCENARIO_KF1_ID) {
            handleKf1Choice(context, state, choice, onRequestCheck, onRequestBattle, onUiUpdated)
        } else {
            handleKf2Choice(context, state, choice, onRequestCheck, onRequestBattle, onUiUpdated)
        }
    }

    private fun handleKf1Choice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        if (choice.id.startsWith("move_")) {
            val dest = choice.id.removePrefix("move_")
            val curMin = state.count("kf1_min", 720)
            val trainRunning = ((curMin % 1440) / 60) in 6..23
            val costMin = if (trainRunning) 15 else 45
            advanceKf1Minutes(context, state, costMin)
            state.currentRoomId = dest
            state.visitedRooms.add(dest)
            val node = LOVE_SONG_CITY_SPEC.rooms.firstOrNull { it.id == dest }
            state.appendSystem("🚃 ${node?.name ?: dest} へ移動しました（+${costMin}分 ／ 現在 ${formatKf1Clock(state.count("kf1_min"))}）", "都内移動")
            onUiUpdated()
            return
        }

        when (choice.id) {
            "kf1_rest_morning" -> {
                val curMin = state.count("kf1_min", 720)
                val remInDay = curMin % 1440
                val add = if (remInDay < 360) (360 - remInDay) else (1440 - remInDay + 360)
                advanceKf1Minutes(context, state, add)
                for ((cid, st) in state.pcStatuses.entries.toList()) {
                    state.pcStatuses[cid] = st.copy(currentHp = st.maxHp, currentMp = st.maxMp)
                }
                state.appendSystem("🛏 宿屋で翌朝06:00まで休息し、全員のHP・MPが全回復しました（現在 ${formatKf1Clock(state.count("kf1_min"))}）。", "宿泊休息")
                onUiUpdated()
            }
            "kf1_investigate_jane" -> {
                advanceKf1Minutes(context, state, 45)
                onRequestCheck(
                    ActionCheckSpec("kf1_chk_jane", "メイレンの私室調査", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "探索判定")
                    state.setFlag("kf1_maid_room")
                    state.clearedRooms.add("KF_GT")
                    state.appendNpc(
                        "ジェーン・クルーク", "鉄道卿クルーク家未亡人", "🌹", "#F472B6",
                        "「メイレンの机から『双子駅カイミット漁港の実家』からの手紙と、『グロッソ港』の食事メモ、そして若い男性と並んだ似顔絵が見つかりましたのね……どうかあの子が騙されていませんように」"
                    )
                }
            }
            "kf1_ask_twin" -> {
                advanceKf1Minutes(context, state, 60)
                state.setFlag("kf1_twin_done")
                state.clearedRooms.add("KF_TWIN")
                state.appendNpc(
                    "サリー", "サシャ職人街のドワーフ娘（メイレンの親友）", "🔨", "#FBBF24",
                    "「メイレンなら最近『グックス』って優男に夢中でさ！グロッソ港でデートしたり、北東トライネヤ駅の『歌声工房（モルタネ工房）』で何か高価な機械を売りたいとか相談してたよ！」"
                )
                onUiUpdated()
            }
            "kf1_ask_grosso" -> {
                advanceKf1Minutes(context, state, 60)
                onRequestCheck(
                    ActionCheckSpec("kf1_chk_grosso", "グロッソ港での似顔絵聞き込み", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き込み")
                    state.setFlag("kf1_grosso_done")
                    state.clearedRooms.add("KF_GROSSO")
                    val extra = if (res.overallSuccess) "男の正体は〈蜘蛛の巣団〉と繋がる結婚詐欺師グックス！トライネヤのモルタネ工房へ向かったことが判明した！"
                    else "少し時間がかかった(+30分)が、二人がトライネヤ駅区の歌声工房へ向かった目撃証言を掴んだ！"
                    if (!res.overallSuccess) advanceKf1Minutes(context, state, 30)
                    state.appendGm(extra, "⚓ グロッソ港の証言")
                }
            }
            "kf1_visit_mortane" -> {
                advanceKf1Minutes(context, state, 45)
                onRequestCheck(
                    ActionCheckSpec("kf1_chk_robert", "絵師ロバートへの追及", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き込み")
                    state.setFlag("kf1_robert_done")
                    state.clearedRooms.add("KF_TRAINEYA")
                    state.appendNpc(
                        "ロバート・デキャン", "モルタネ工房の絵師", "🎨", "#38BDF8",
                        "「ひぃっ、白状します！詐欺師のグックスは鉄道卿家の愛の歌で脅迫する企みがバレるのを恐れ、南東『ガグホーゲン駅区』の隠れ家にメイレンを閉じ込めました！録音魔動機本体は『中央平和公園の何か』に隠したと言っていました！」"
                    )
                }
            }
            "kf1_sendor_golem" -> {
                advanceKf1Minutes(context, state, 30)
                state.appendNpc(
                    "センドア教授", "アウンガルテン遺跡群学究院教授（リルドラケン）", "🦖", "#34D399",
                    "「おお、活きのいい冒険者諸君！我が改良ゴーレムの物理耐久データを取るため、一戦相手をしてくれたまえ！礼は弾むし、何か困り事があれば学究院の総力を挙げて助けよう！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "kf1_btl_sendor_golem",
                        title = "センドア教授のゴーレム耐久実験",
                        monsters = listOf("mon_ゴーレム_lv2_オーク" to 2)
                    )
                )
            }
            "kf1_raid_gucks" -> {
                advanceKf1Minutes(context, state, 30)
                val nowMin = state.count("kf1_min", 720)
                state.setCount("kf1_raid_arrival_min", nowMin)
                state.appendGm(
                    "ガグホーゲン駅区の裏路地にあるグックスの隠れ家へ踏み込んだ！（突入時刻：${formatKf1Clock(nowMin)}）\n" +
                        "用心棒の大男と魔法生物ガストが武器を構えて立ち塞がる！",
                    "⚔ 隠れ家突入"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "kf1_btl_gucks_hideout",
                        title = "グックスの隠れ家・用心棒戦",
                        monsters = listOf("mon_kf_gucks_axeman" to 1, "mon_魔法生物_lv1_ガスト" to 2)
                    )
                )
            }
            "kf1_search_effigy" -> {
                advanceKf1Minutes(context, state, 30)
                if (state.count("kf1_min", 720) >= 2880) {
                    state.appendGm("無情にも11月5日の天誅祭が始まり、ザークルセスの巨大藁人形は歓声と共に炎に包まれていた……録音魔動機は灰となってしまった。", "🔥 手遅れ")
                    state.setFlag("kf1_song_burned")
                    onUiUpdated()
                    return
                }
                onRequestCheck(
                    ActionCheckSpec("kf1_chk_effigy", "ザークルセス藁人形の捜索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "探索判定")
                    state.setFlag("kf1_song_recovered")
                    state.clearedRooms.add("KF_PARK")
                    ScenarioPartyHelper.grantItem(context, "kf_itm_song_recorder", "マテオ卿の録音魔動機（回収品）", "gear", "イベント重要品", 0, 1)
                    state.appendGm(
                        "中央平和公園に聳える暴虐王ザークルセスの巨大藁人形――その胸の剣が刺さった隙間に隠されていた〈録音魔動機〉を無傷で発見・回収した！",
                        "✨ 録音魔動機回収成功！"
                    )
                }
            }
            "kf1_report_jane" -> {
                val songOk = state.flag("kf1_song_recovered")
                val maylenAlive = state.flag("kf1_maylen_alive")
                val rewardGold = if (songOk) 1500 else 500
                val rewardExp = 650 + (if (maylenAlive) 250 else 0) + (if (songOk) 250 else 0)
                val rewardHonor = if (songOk && maylenAlive) 18 else 10
                ScenarioPartyHelper.awardPartyGoldAndExp(context, rewardGold, rewardExp, rewardHonor, "KFシナリオ1『ラブソングの行方』達成報酬")
                state.isCompleted = true
                val endingTitle = when {
                    songOk && maylenAlive -> "【結末1：完全解決】亡き夫の愛の歌もメイレンの命も無傷で守り抜いた！"
                    songOk -> "【結末2：歌の奪還】愛の歌の録音魔動機を天誅祭の炎から無事奪還した。"
                    else -> "【結末3：ほろ苦い幕引き】録音魔動機は焼失したが、詐欺師グックスの悪事を暴き鉄警へ突き出した。"
                }
                state.appendNpc(
                    "ジェーン・クルーク", "鉄道卿クルーク家未亡人", "🌹", "#34D399",
                    "「ありがとうございます……あの人の歌声が、誰にも汚されず私の手元に戻ってきたのですね。鉄道の都の誇りにかけて、皆さまのご恩は一生忘れません」"
                )
                state.appendSystem("🏆 ${endingTitle}\n各PCに 報酬 +${rewardGold}G ／ 経験点 +${rewardExp}点 ／ 名誉点 +${rewardHonor}点 を配布しました！", "シナリオ完結")
                onUiUpdated()
            }
        }
    }

    private fun handleKf2Choice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        if (choice.id.startsWith("move_")) {
            val dest = choice.id.removePrefix("move_")
            val firstVisit = dest !in state.visitedRooms
            state.currentRoomId = dest
            state.visitedRooms.add(dest)
            if (firstVisit) state.addCount("kf2_time", 1)
            val node = SUBWAY_RUINS_SPEC.rooms.firstOrNull { it.id == dest }
            state.appendGm("地下鉄遺跡の『[${node?.code}] ${node?.name}』へ進んだ。", "🚇 エリア移動")
            onUiUpdated()
            return
        }

        when (choice.id) {
            "kf2_check_r01" -> {
                onRequestCheck(
                    ActionCheckSpec("kf2_chk_r01", "路線案内板の解読", CheckSkillKind.LORE_SAGE, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "見識判定")
                    state.setFlag("kf2_r01_checked")
                    state.clearedRooms.add("R01")
                    state.appendGm("ここは魔動機文明時代の地下鉄道『南駅』東岸ホーム。地下水路の対岸が西岸ホームになっており、北の桟橋に保線用の魔動小艇格納庫があることがわかった！", "📋 路線図解読")
                }
            }
            "kf2_talk_lou" -> {
                state.setFlag("kf2_met_lou")
                state.clearedRooms.add("R04")
                ScenarioPartyHelper.grantItem(context, "kf_itm_admin_magic_key", "管理者用魔動鍵", "gear", "イベント重要品", 0, 1)
                ScenarioPartyHelper.grantItem(context, "gear_dx_mana_crystal_5", "魔晶石（5点）", "skill_item", "魔晶石・強化品", 500, 6)
                state.appendNpc(
                    "“いまだ果てなき”ルー・アレー", "アウンガルテン遺跡群学究院・創設総長", "🌙", "#A78BFA",
                    "「やあ、地上から来た後輩たちだね。ボクはさらに下の階層を調べているところさ。この地下鉄区画のマスターキー〈管理者用魔動鍵〉と〈魔晶石（5点）〉6個を君たちに預けよう。西の車両基地に蛮族が入り込んでいる気配があるから気をつけてね！」"
                )
                onUiUpdated()
            }
            "kf2_save_kuya" -> {
                state.appendGm("待避所Bで巨大な触手獣ダークスイーパーが女性型ルーンフォークを追い詰めている！", "⚔ クヤ救出戦")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "kf2_btl_dark_sweeper",
                        title = "待避所B・ダークスイーパー戦",
                        monsters = listOf("mon_動物_lv5_ダークスイーパー" to 1)
                    )
                )
            }
            "kf2_solve_12253144" -> {
                onRequestCheck(
                    ActionCheckSpec("kf2_chk_puzzle", "ケイトのメモ暗号解読（12253144）", CheckSkillKind.ADV_INT, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "暗号解読")
                    state.setFlag("kf2_r07_unlocked")
                    state.unlockedDoors.add("sr_6_7")
                    state.appendGm(
                        "ケイトのメモ『A+B=37, A+C=43, B+C=56, B+D=69, C+D=75』から A=12, B=25, C=31, D=44 を導き出し、8桁の解錠コード【12253144】を入力！\n重厚な電子音と共に『7:魔動小艇格納庫』の扉が開いた！",
                        "🔓 パスワード一致！"
                    )
                }
            }
            "kf2_activate_boat" -> {
                state.setFlag("kf2_boat_ready")
                state.clearedRooms.add("R07")
                state.appendGm("格納庫の『魔動小艇』を起動し、6:北桟橋へ係留した！これでMPを供給して地下水路を自在に航行できる！", "🚤 魔動小艇起動")
                onUiUpdated()
            }
            "kf2_boat_to_R09", "kf2_boat_to_R06", "kf2_boat_to_R17" -> {
                val party = ScenarioPartyHelper.loadActiveParty(context)
                val mpCost = if (choice.id == "kf2_boat_to_R17") 3 else 2
                val supplier = party.maxByOrNull { state.pcStatuses[it.id]?.currentMp ?: 0 }
                if (supplier != null) ScenarioPartyHelper.applyMpLossToPc(state, supplier, mpCost)
                val dest = choice.id.removePrefix("kf2_boat_to_")
                state.currentRoomId = dest
                state.visitedRooms.add(dest)
                val node = SUBWAY_RUINS_SPEC.rooms.firstOrNull { it.id == dest }
                state.appendSystem("🚤 魔動小艇（MP-${mpCost}）で地下水路を進み、『[${node?.code}] ${node?.name}』へ接岸しました！", "水路航行")
                onUiUpdated()
            }
            "kf2_disarm_laser" -> {
                onRequestCheck(
                    ActionCheckSpec("kf2_chk_laser", "赤い光線センサーの解除", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "罠解除")
                    state.setFlag("kf2_trap12_done")
                    state.clearedRooms.add("R12")
                    if (!res.overallSuccess) {
                        val party = ScenarioPartyHelper.loadActiveParty(context)
                        party.firstOrNull()?.let { ScenarioPartyHelper.applyDamageToPc(state, it, 6, isPhysical = false) }
                        state.appendSystem("⚡ 警報光線に触れて電撃6点を受けたが、制御盤を破壊して通路を確保した！", "電撃作動")
                    } else {
                        state.appendGm("見事な手際で赤い光線の防衛網を停止させた！", "✨ 解除成功")
                    }
                }
            }
            "kf2_loot_storage" -> {
                val keys = state.count("kf2_keys", 0)
                if (keys > 0) state.setCount("kf2_keys", keys - 1)
                state.setFlag("kf2_loot13_done")
                state.clearedRooms.add("R13")
                ScenarioPartyHelper.grantItem(context, "gear_dx_mana_crystal_5", "魔晶石（5点）", "skill_item", "魔晶石・強化品", 500, 4)
                ScenarioPartyHelper.grantItem(context, "gear_dx_talisman_sun_2", "陽光の魔符+2", "potion", "魔符", 1500, 2)
                state.appendSystem("📦 〈アンロックキー〉で物置を開錠し、〈魔晶石（5点）〉×4 と〈陽光の魔符+2〉×2 を獲得しました！", "物資獲得")
                onUiUpdated()
            }
            "kf2_unlock_furnace_door" -> {
                val hasAdminKey = state.flag("kf2_met_lou")
                if (hasAdminKey) {
                    state.setFlag("kf2_r15_unlocked")
                    state.unlockedDoors.add("sr_14_15")
                    state.clearedRooms.add("R14")
                    state.appendGm("ルー・アレーから託された〈管理者用魔動鍵〉をかざすと、管制コンソールが緑色に点灯し『15:魔動炉室』の重隔壁が開いた！", "🔑 管理者認証完了")
                    onUiUpdated()
                } else {
                    onRequestCheck(
                        ActionCheckSpec("kf2_chk_console", "管制コンソールの手動解除", CheckSkillKind.LORE_SAGE, CheckExecutionMode.PARTY_ANY_ONE, 12)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "管制操作")
                        state.setFlag("kf2_r15_unlocked")
                        state.unlockedDoors.add("sr_14_15")
                        state.clearedRooms.add("R14")
                    }
                }
            }
            "kf2_battle_furnace" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "kf2_btl_furnace",
                        title = "魔動炉室・ブルドルン＆ザーレィ戦",
                        monsters = listOf("mon_魔動機_lv4_ブルドルン" to 1, "mon_魔動機_lv3_ザーレィ" to 2)
                    )
                )
            }
            "kf2_cross_bridge" -> {
                onRequestCheck(
                    ActionCheckSpec("kf2_chk_bridge", "鉄橋の狙撃警戒突破", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "狙撃警戒")
                    if (!res.overallSuccess) {
                        val party = ScenarioPartyHelper.loadActiveParty(context)
                        party.firstOrNull()?.let { ScenarioPartyHelper.applyDamageToPc(state, it, 8, isPhysical = true) }
                        state.appendSystem("💥 対岸からの魔動銃狙撃で先頭が被弾したが、強行突破して西駅側へ渡り切った！", "狙撃被弾")
                    }
                    state.setFlag("kf2_bridge_crossed")
                    state.clearedRooms.add("R16")
                    state.currentRoomId = "R18"
                    state.visitedRooms.add("R18")
                }
            }
            "kf2_final_battle" -> {
                val slow = state.count("kf2_time", 0) >= 5
                if (slow) {
                    val party = ScenarioPartyHelper.loadActiveParty(context)
                    party.forEach { ScenarioPartyHelper.applyDamageToPc(state, it, 5, isPhysical = false) }
                    state.appendSystem("💥 到着までに時間が経過していたため、蛮族が仕掛けた時限ボムが起爆！（全員に爆風5点ダメージ）", "時限ボム起爆")
                }
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "kf2_btl_depot_boss",
                        title = "車両基地前・強化アンドロスコーピオン決戦",
                        monsters = listOf(
                            "mon_蛮族_lv5_アンドロスコーピオン" to 1,
                            "mon_蛮族_lv3_ボルグ" to 1,
                            "mon_魔動機_lv3_カーグナー" to 1,
                            "mon_魔動機_lv3_カッティングトーチ" to 1
                        ),
                        leaderSwordShards = 5
                    )
                )
            }
            "kf2_complete_report" -> {
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2500, 1250, 25, "KFシナリオ2『地下鉄遺跡にて……』完全踏破報酬")
                state.isCompleted = true
                state.clearedRooms.add("R20")
                state.appendNpc(
                    "マリア・タール＆マデリン", "冒険者ギルド〈智恵の鍵〉", "🏛", "#34D399",
                    "「車両基地の蛮族掃討、そして魔動機文明時代の列車砲〈レイルウェイカノン〉と保線管理者クヤさんの発見……歴史的快挙です！約束の基本報酬1,500Gに特別ボーナス1,000Gを添えてお支払いします！」"
                )
                state.appendSystem("🏆 『地下鉄遺跡にて……』完全クリア！\n各PCに 報酬 +2,500G ／ 経験点 +1,250点 ／ 名誉点 +25点 を配布しました！（フェロー『クヤ』も引き続き同行可能です）", "シナリオ完結")
                onUiUpdated()
            }
        }
    }

    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedLvSum: Int
    ) {
        if (!victory) {
            state.appendSystem("⚠ 戦闘から撤退しました。態勢を立て直して再挑戦できます。", "撤退")
            return
        }
        when (battleId) {
            "kf1_btl_sendor_golem" -> {
                state.setFlag("kf1_sendor_done")
                state.clearedRooms.add("KF_AUEN")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 300, 100, 3, "センドア教授のゴーレム耐久実験協力")
                state.appendNpc(
                    "センドア教授", "アウンガルテン遺跡群学究院教授", "🦖", "#34D399",
                    "「素晴らしい打撃データだ！謝礼として1人300Gを渡そう。もし君たちの調査で命に関わる事態が起きたら、いつでも私を頼りたまえ！」"
                )
            }
            "kf1_btl_gucks_hideout" -> {
                state.setFlag("kf1_gucks_cleared")
                state.clearedRooms.add("KF_GAG")
                val arrMin = state.count("kf1_raid_arrival_min", state.count("kf1_min", 720))
                // 11月4日18:00 = 24*60 + 18*60 = 2520分、11月4日24:00 = 2880分
                when {
                    arrMin <= 2520 -> {
                        state.setFlag("kf1_maylen_alive")
                        state.appendGm(
                            "11月4日18:00までに突入したことで、縛られていたメイドのメイレンを無傷で救出することに成功した！\n" +
                                "観念した詐欺師グックスは『録音魔動機は中央平和公園のザークルセス藁人形の胸に隠した！』と白状し、鉄道警察へ引き渡された！",
                            "✨ メイレン生存救出！"
                        )
                    }
                    arrMin <= 2880 && state.flag("kf1_sendor_done") -> {
                        state.setFlag("kf1_maylen_alive")
                        state.appendGm(
                            "隠れ家に辿り着いた時メイレンは凶刃に倒れた直後だったが、知己を得ていた学究院センドア教授の緊急手配により神殿での蘇生が間に合った！\n" +
                                "グックスの供述から、録音魔動機の隠し場所は『中央平和公園のザークルセス藁人形』と判明した！",
                            "⛪ センドア教授人脈で緊急蘇生成功！"
                        )
                    }
                    else -> {
                        state.appendGm(
                            "到着が遅れたため、メイレンはすでに口封じの犠牲となっていた……グックスを捕縛し、録音魔動機が『中央平和公園のザークルセス藁人形』にあることを吐かせた！",
                            "⚠ 隠れ家制圧"
                        )
                    }
                }
            }
            "kf2_btl_dark_sweeper" -> {
                state.setFlag("kf2_kuya_saved")
                state.clearedRooms.add("R05")
                val kuya = buildKuyaFellow()
                FellowRepository.upsert(context, kuya)
                state.appendNpc(
                    "クヤ", "地下鉄遺跡・保線管理者（ルーンフォーク／Lv3フェロー）", "🤖", "#38BDF8",
                    "「助太刀に感謝いたします。私は当地下鉄区画の保線管理者クヤ。北桟橋の魔動小艇格納庫と、西岸の魔動炉水門まで皆さまを護衛・案内いたします！」"
                )
                state.appendSystem("🤝 保線管理者『クヤ（Lv.3 マギテック3／シューター3）』がパーティの同行フェローに加わりました！", "フェロー合流")
            }
            "kf2_btl_furnace" -> {
                state.setFlag("kf2_furnace_battle_won")
                state.setFlag("kf2_furnace_on")
                state.clearedRooms.add("R15")
                state.clearedRooms.add("R08")
                state.appendGm(
                    "暴走魔動機を撃破し、魔動炉を再起動させた！\n" +
                        "轟音と共に上流の水門が閉鎖され、『8:地下水路の瀑布』が消滅！北桟橋から魔動小艇で『17:西桟橋』へ直接渡れるようになった！",
                    "⚙ 魔動炉再起動・瀑布消滅！"
                )
            }
            "kf2_btl_depot_boss" -> {
                state.setFlag("kf2_boss_won")
                state.clearedRooms.add("R19")
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "貴重品", 200, 5)
                state.appendGm(
                    "〈剣のかけら〉で強化されていたアンドロスコーピオン部隊を撃破し、〈剣のかけら〉×5を回収した！\n" +
                        "奥の『20:車両基地』への大扉が開かれ、魔動機文明時代の巨大列車砲〈レイルウェイカノン〉が姿を現す！",
                    "🏆 車両基地前制圧！"
                )
            }
        }
    }
}
