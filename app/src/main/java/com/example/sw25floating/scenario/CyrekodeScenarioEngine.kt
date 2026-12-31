package com.example.sw25floating.scenario

import android.content.Context
import android.widget.Toast
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.EpicTreasuryCatalog
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import java.util.ArrayDeque
import kotlin.random.Random

/**
 * 『ソード・ワールド2.5 サプリメント 星座の町サイレックオード』完全準拠シナリオ＆空路エンジン（v7 Complete Edition）
 *
 * - シナリオ① [SCENARIO_CYK1_ID]: 『ガザトオリコに消える』（推奨Lv1〜2初期作成・3〜5人 / Book pp.72-87）
 *   ネルゴ師の依頼・ギルド特別融資(最大2,000G)・街道の〈セーフティメット〉売り(2,000G/未使用1,800G買取)・
 *   サイレック乗船名簿＆無料飛空船・グレートリフト・“星座の心臓”ハンスベル(似顔絵複写＆〈マギランプ〉貸与)・
 *   歴史博物館/ゴールザック大劇場/宿屋聞き込み・第137支道区万屋ガロック→第136支道区地下遺跡（全16エリア）・
 *   【② 4連スイッチパズル】完全再現・【⑫ バリス救出と⑬ビバルク保護ドーム連動】・⑭目録(500G)・⑯2d6発見物表＆剣のかけら調整。
 *
 * - シナリオ② [SCENARIO_CYK2_ID]: 『サイレックオードを飛ぶ』（推奨Lv2〜3・直後続編 / Book pp.88-103）
 *   試作「魔動エンジン」奪還3日間チェイス（初日16:00〜3日目06:00）・公式ゴンドラ時刻表1d6発車判定（待機緩和3段階）・
 *   グライドフェザー一方通行滑空＆グライドウィング/キャルモ双方向飛行＆ライダーギルド送迎契約（最短区間×50G）・
 *   ムトゥル（＝トリネスで入れ替わったレッサーオーガ）1時間刻み移動表・各星情報収集＆固有イベント・
 *   発見ポイント（累計3点で完全捕捉）＆突入時刻別3段階クライマックス決戦。
 *
 * - シナリオ③ [SCENARIO_CYK3_ID]: 『サイレックオード・シナリオソース全4篇』（推奨Lv2〜6 / Book pp.104-107）
 *   ①『氷の乙女傷害事件』（ステアラ〈朝の静寂荘〉カール＆シェイラ＆彫刻家ロヴィコ）
 *   ②『時告ぐる水晶と迷宮案内人』（カーリーヴェリ大迷宮・見習い案内人フェロー「コディ」同行）
 *   ③『逃げた実験体』（テルメアルノ「スタントン生物研究所」トンプソン・公式3真相分岐対応）
 *   ④『白銀の来訪者』（トリネス〜ステアラ高空・前後編2部構成・空遊ギルドフェロー「ロジャー」同行・ゴーストカーテン＆スカイワイバーン戦）
 */
object CyrekodeScenarioEngine {

    const val SCENARIO_CYK1_ID = "cyrekode_s1_gazatoriko"
    const val SCENARIO_CYK2_ID = "cyrekode_s2_fly_sky"
    const val SCENARIO_CYK3_ID = "cyrekode_s3_short_stories"

    // =========================================================================
    // 1. ダンジョン＆12星空路マップ定義
    // =========================================================================

    val GAZATORIKO_RUINS_SPEC = DungeonFloorSpec(
        floorId = "cyk_s1_gazatoriko_ruins",
        title = "ガザトオリコ捜査網＆第136支道区・魔動機文明地下遺跡（全16ポイント）",
        rooms = listOf(
            DungeonRoomNode("C_STREET", "街道", "サイレックオード街道", 120, 120, "🛣", environment = "自然"),
            DungeonRoomNode("C_CYREK", "地上", "地上街サイレック＆下荷受け場", 340, 120, "⚓"),
            DungeonRoomNode("C_CENTRAL", "中央", "中央区（“星座の心臓”・博物館・大劇場）", 580, 120, "⚖️"),
            DungeonRoomNode("C_B137", "137区", "第137支道区（万屋ガロック）", 820, 120, "🏪"),
            DungeonRoomNode("R01", "①入口", "第136支道区廃墟・①隠し扉", 820, 280, "🚪", isDarkZone = true),
            DungeonRoomNode("R02", "②制御", "②4連スイッチ制御室", 520, 320, "🎛", isDarkZone = true),
            DungeonRoomNode("R03_07", "③⑤⑦", "左回廊（③極冷罠・⑤魔鍵扉・⑦左赤ボタン）", 230, 450, "❄️", isDarkZone = true),
            DungeonRoomNode("R04_08", "④⑥⑧", "右回廊（④毒罠・⑥魔鍵扉・⑧右赤ボタン）", 810, 450, "☠️", isDarkZone = true),
            DungeonRoomNode("R09_10", "⑨⑩", "⑨隠し扉＆⑩書き付けの扉", 520, 520, "📜", isDarkZone = true),
            DungeonRoomNode("R11", "⑪待避", "⑪故障した待避所", 250, 680, "🏚", isDarkZone = true),
            DungeonRoomNode("R12", "⑫待避", "⑫バリスの待避所（南京錠）", 790, 680, "🔒", isDarkZone = true),
            DungeonRoomNode("R13_15", "⑬〜⑮", "⑬番人ビバルク広間・⑭飾り棚・⑮豪華扉", 520, 720, "🤖", isDarkZone = true),
            DungeonRoomNode("R16", "⑯宝物", "⑯宝物庫（発見物表＆剣のかけら）", 520, 900, "💎", isDarkZone = true)
        ),
        edges = listOf(
            DungeonDoorEdge("e_st_cy", "C_STREET", "C_CYREK", "街道到着"),
            DungeonDoorEdge("e_cy_ce", "C_CYREK", "C_CENTRAL", "飛空船＆リフト"),
            DungeonDoorEdge("e_ce_137", "C_CENTRAL", "C_B137", "グレートリフト下層"),
            DungeonDoorEdge("e_137_r1", "C_B137", "R01", "①隠し扉", DoorLockKind.HIDDEN_DOOR),
            DungeonDoorEdge("e_r1_r2", "R01", "R02", "地下階段"),
            DungeonDoorEdge("e_r2_left", "R02", "R03_07", "⑤左魔鍵扉", DoorLockKind.MAGIC_LOCK),
            DungeonDoorEdge("e_r2_right", "R02", "R04_08", "⑥右魔鍵扉", DoorLockKind.MAGIC_LOCK),
            DungeonDoorEdge("e_r2_r9", "R02", "R09_10", "⑨中央隠し扉", DoorLockKind.HIDDEN_DOOR),
            DungeonDoorEdge("e_r10_r13", "R09_10", "R13_15", "⑩書き付けの扉"),
            DungeonDoorEdge("e_r13_r11", "R13_15", "R11", "西脇道"),
            DungeonDoorEdge("e_r13_r12", "R13_15", "R12", "⑫南京錠扉", DoorLockKind.NORMAL_LOCK),
            DungeonDoorEdge("e_r15_r16", "R13_15", "R16", "⑮豪華な扉", DoorLockKind.MAGIC_LOCK)
        )
    )

    val TWELVE_STARS_FLOOR_SPEC = DungeonFloorSpec(
        floorId = "cyk_twelve_stars",
        title = "星座の町サイレックオード（ゴンドラ6路線＆飛行騎獣空路ボードマップ）",
        rooms = listOf(
            DungeonRoomNode("S_TOPOLE", "天頂", "トーポール（最高峰）", 500, 100, "🔭", environment = "自然"),
            DungeonRoomNode("S_STEARA", "白銀", "ステアラ（氷雪の星）", 760, 240, "❄️", environment = "自然"),
            DungeonRoomNode("S_RUBEL", "別荘", "ルーベル（富裕別荘星）", 260, 250, "🏡"),
            DungeonRoomNode("S_TERME", "実験", "テルメアルノ（実験と共生の星）", 790, 440, "🔬"),
            DungeonRoomNode("S_GAZATO", "中枢", "ガザトオリコ（中央ケーブル駅）", 500, 450, "🌟"),
            DungeonRoomNode("S_KALIWELI", "迷宮", "カーリーヴェリ（上下層・大迷宮）", 200, 460, "🏮"),
            DungeonRoomNode("S_GOKUMOKU", "五鋼", "ゴクモーク（五鋼鍛冶・焔風呂）", 330, 650, "🔥"),
            DungeonRoomNode("S_TRINES", "星屑", "トリネスの星屑（空遊ギルド）", 770, 660, "🪽", environment = "自然"),
            DungeonRoomNode("S_JARKROCK", "監獄", "ジャークロック（監獄星）", 560, 700, "⛓"),
            DungeonRoomNode("S_JOREN", "悪霊", "ヨーレンヘイム（濃霧危険石）", 190, 830, "🌫", isDarkZone = true, environment = "自然"),
            DungeonRoomNode("S_GENGUN", "羽公", "ゲングンテクル（蛮族空域）", 830, 860, "🦅", environment = "自然")
        ),
        edges = listOf(
            // ゴンドラ6路線（ガザトオリコ中央駅発着）
            DungeonDoorEdge("g_topole", "S_GAZATO", "S_TOPOLE", "ゴンドラ"),
            DungeonDoorEdge("g_rubel", "S_GAZATO", "S_RUBEL", "ゴンドラ"),
            DungeonDoorEdge("g_steara", "S_GAZATO", "S_STEARA", "ゴンドラ"),
            DungeonDoorEdge("g_terme", "S_GAZATO", "S_TERME", "ゴンドラ"),
            DungeonDoorEdge("g_gokumoku", "S_GAZATO", "S_GOKUMOKU", "ゴンドラ"),
            DungeonDoorEdge("g_jark", "S_GAZATO", "S_JARKROCK", "ゴンドラ"),
            // 飛行騎獣・滑空ルート（Book p.95 公式空路図準拠）
            DungeonDoorEdge("f_top_ter", "S_TOPOLE", "S_TERME", "滑空↓"),
            DungeonDoorEdge("f_top_ste", "S_TOPOLE", "S_STEARA", "滑空↓"),
            DungeonDoorEdge("f_ste_ter", "S_STEARA", "S_TERME", "滑空↓"),
            DungeonDoorEdge("f_ste_rub", "S_STEARA", "S_RUBEL", "滑空↓"),
            DungeonDoorEdge("f_ste_gok", "S_STEARA", "S_GOKUMOKU", "滑空↓"),
            DungeonDoorEdge("f_ter_tri", "S_TERME", "S_TRINES", "滑空↓"),
            DungeonDoorEdge("f_ter_jar", "S_TERME", "S_JARKROCK", "滑空↓"),
            DungeonDoorEdge("f_tri_jar", "S_TRINES", "S_JARKROCK", "滑空↓"),
            DungeonDoorEdge("f_rub_kal", "S_RUBEL", "S_KALIWELI", "滑空↓"),
            DungeonDoorEdge("f_kal_jor", "S_KALIWELI", "S_JOREN", "滑空↓"),
            DungeonDoorEdge("f_gok_jor", "S_GOKUMOKU", "S_JOREN", "滑空↓"),
            DungeonDoorEdge("f_tri_gen", "S_TRINES", "S_GENGUN", "外縁空路")
        )
    )

    fun floorSpecFor(scenarioId: String): DungeonFloorSpec = when (scenarioId) {
        SCENARIO_CYK1_ID -> GAZATORIKO_RUINS_SPEC
        else -> TWELVE_STARS_FLOOR_SPEC
    }

    // =========================================================================
    // 2. シナリオ② 空路・ゴンドラ時刻表・ムトゥル移動スケジュール定義（Book pp.91-97）
    // =========================================================================

    private val STAR_NAMES: Map<String, String> = mapOf(
        "S_GAZATO" to "ガザトオリコ",
        "S_TOPOLE" to "トーポール",
        "S_RUBEL" to "ルーベル",
        "S_STEARA" to "ステアラ",
        "S_TERME" to "テルメアルノ",
        "S_GOKUMOKU" to "ゴクモーク",
        "S_KALIWELI" to "カーリーヴェリ",
        "S_TRINES" to "トリネスの星屑",
        "S_JARKROCK" to "ジャークロック",
        "S_JOREN" to "ヨーレンヘイム",
        "S_GENGUN" to "ゲングンテクル"
    )

    // 高度順の一方通行滑空エッジ（グライドフェザーは from -> to のみ、グライドウィング＆キャルモは双方向）
    private val DIRECTED_GLIDE_EDGES: List<Pair<String, String>> = listOf(
        "S_TOPOLE" to "S_TERME",
        "S_TOPOLE" to "S_STEARA",
        "S_STEARA" to "S_TERME",
        "S_STEARA" to "S_RUBEL",
        "S_STEARA" to "S_GOKUMOKU",
        "S_TERME" to "S_TRINES",
        "S_TERME" to "S_JARKROCK",
        "S_TRINES" to "S_JARKROCK",
        "S_JARKROCK" to "S_GAZATO",
        "S_GOKUMOKU" to "S_GAZATO",
        "S_GOKUMOKU" to "S_JOREN",
        "S_RUBEL" to "S_KALIWELI",
        "S_KALIWELI" to "S_JOREN"
    )

    // ゴンドラ6路線の1d6発車最低出目（waitAttempt: 1回目 / 2回目 / 3回目=自動1）
    private data class GondolaLineSpec(
        val starId: String,
        val starName: String,
        val minRoll1st: Int,
        val minRoll2nd: Int
    )

    private val GONDOLA_LINES: List<GondolaLineSpec> = listOf(
        GondolaLineSpec("S_TOPOLE", "トーポール", 4, 2),
        GondolaLineSpec("S_RUBEL", "ルーベル", 4, 2),
        GondolaLineSpec("S_GOKUMOKU", "ゴクモーク", 5, 3),
        GondolaLineSpec("S_STEARA", "ステアラ", 6, 4),
        GondolaLineSpec("S_TERME", "テルメアルノ", 6, 4),
        GondolaLineSpec("S_JARKROCK", "ジャークロック", 6, 5)
    )

    /**
     * シナリオ②の経過時間（totalHours: 初日0:00基準。開始は初日16:00 = 16、期限は3日目06:00 = 54）
     */
    private fun getChaseAbsHour(state: ScenarioRuntimeState): Int = state.count("cyk2_abs_hour", 16)

    private fun formatChaseTime(absHour: Int): String {
        val day = (absHour / 24) + 1
        val h = absHour % 24
        return "${day}日目 %02d:00".format(h)
    }

    /**
     * Book p.97 公式ムトゥル（＝トリネスで入れ替わったレッサーオーガ）の時刻別位置
     */
    private fun mutulStarAt(absHour: Int): String = when {
        absHour <= 16 -> "S_STEARA"     // 初日16:00 テルメアルノ→ステアラ到着（16〜17時は発見Pt対象外）
        absHour == 17 -> "S_RUBEL"      // 初日17:00 ステアラ→ルーベル
        absHour in 18..29 -> "S_RUBEL"  // 初日18:00〜2日目05:00 ルーベル野宿
        absHour == 30 -> "S_KALIWELI"   // 2日目06:00 ルーベル→カーリーヴェリ(ニブルヤート)
        absHour == 31 -> "S_JOREN"      // 2日目07:00 →ヨーレンヘイム
        absHour == 32 -> "S_GOKUMOKU"   // 2日目08:00 →ゴクモーク
        absHour == 33 -> "S_JOREN"      // 2日目09:00 →ヨーレンヘイム
        absHour == 34 -> "S_KALIWELI"   // 2日目10:00 →カーリーヴェリ
        absHour == 35 -> "S_RUBEL"      // 2日目11:00 →ルーベル
        absHour == 36 -> "S_STEARA"     // 2日目12:00 →ステアラ
        absHour == 37 -> "S_TERME"      // 2日目13:00 →テルメアルノ
        absHour >= 38 -> "S_TRINES"     // 2日目14:00 トリネス到着、15:00(39)サピンガ合流、3日目06:00(54)フーグルマンサー合流
        else -> "S_TRINES"
    }

    private fun shortestFlightHops(fromStar: String, toStar: String): Int {
        if (fromStar == toStar) return 0
        val adj = HashMap<String, MutableList<String>>()
        for ((u, v) in DIRECTED_GLIDE_EDGES) {
            adj.getOrPut(u) { mutableListOf() }.add(v)
            adj.getOrPut(v) { mutableListOf() }.add(u)
        }
        val dist = HashMap<String, Int>()
        val q = ArrayDeque<String>()
        dist[fromStar] = 0
        q.add(fromStar)
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            val d = dist[cur] ?: 0
            for (nxt in adj[cur].orEmpty()) {
                if (!dist.containsKey(nxt)) {
                    dist[nxt] = d + 1
                    if (nxt == toStar) return d + 1
                    q.add(nxt)
                }
            }
        }
        return 2
    }

    private fun currentMountTag(state: ScenarioRuntimeState): String = when (state.count("cyk_mount_code", 0)) {
        1 -> "グライドフェザー(滑空専用)"
        2 -> "キャルモ(飛行)"
        3 -> "グライドウィング(双方向飛行)"
        4 -> "スカイワイバーン(飛翔)"
        else -> "未手配"
    }

    // =========================================================================
    // 3. シナリオ①『ガザトオリコに消える』②4連スイッチパズル状態計算（Book pp.81-83）
    // =========================================================================
    // スイッチ 4, 3, 2, 1（0 = 下↓［初期］, 1 = 上↑）
    private fun swBit(state: ScenarioRuntimeState, num: Int): Int = state.count("cyk1_sw_$num", 0)

    private fun formatSwitchBar(state: ScenarioRuntimeState): String {
        fun arrow(n: Int) = if (swBit(state, n) == 1) "↑" else "↓"
        return "[4:${arrow(4)}][3:${arrow(3)}][2:${arrow(2)}][1:${arrow(1)}]"
    }

    // 1 == 2 -> ③左極冷ガスON / 2 == 3 -> ④右毒ガスON / 1 == 3 -> ⑤左魔鍵罠ON / 2 == 4 -> ⑥右魔鍵罠ON
    private fun isTrap3ColdOn(state: ScenarioRuntimeState): Boolean = swBit(state, 1) == swBit(state, 2)
    private fun isTrap4PoisonOn(state: ScenarioRuntimeState): Boolean = swBit(state, 2) == swBit(state, 3)
    private fun isTrap5LeftDoorOn(state: ScenarioRuntimeState): Boolean = swBit(state, 1) == swBit(state, 3)
    private fun isTrap6RightDoorOn(state: ScenarioRuntimeState): Boolean = swBit(state, 2) == swBit(state, 4)

    // =========================================================================
    // 4. 初期化・バナー・選択肢構築
    // =========================================================================

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        state.inDungeonMapMode = true
        if (state.chatHistory.isNotEmpty()) return

        when (state.scenarioId) {
            SCENARIO_CYK1_ID -> {
                state.currentRoomId = "C_STREET"
                state.visitedRooms.add("C_STREET")
                state.setCount("cyk1_elapsed_hours", 0)
                ScenarioPartyHelper.grantItem(context, "gear_food_ration_week", "保存食（1週間分）", "gear", "食料", 50, 1)
                ScenarioPartyHelper.grantItem(context, "cyk_earring_half", "通話のピアス（片割れ・ネルゴ貸与）", "accessory", "耳", 0, 1)
                state.appendGm(
                    "【公式シナリオ①：『ガザトオリコに消える』（推奨Lv1〜2／Book pp.72-87）】\n" +
                        "ハールーン魔術研究王国で私塾を営む魔術師ネルゴ・アランゾ（人間・男・54歳）のもとへ君たちは招かれた。2週間前に浮遊都市サイレックオードへ向かった赤毛のドワーフ見習い娘バリス・ノス（55歳）からの定期連絡が途絶えたという。"
                )
                state.appendNpc(
                    "ネルゴ・アランゾ",
                    "ハールーン魔術私塾の師（人間・男・54歳）",
                    "📖",
                    "#38BDF8",
                    "「バリスを1週間（168時間）以内に無事連れ戻してくれれば、1人につき1,000G（遅れた場合は500G）を支払おう。道中の保存食1週間分と連絡用の〈通話のピアス〉片割れを渡しておく。必要なら冒険者ギルドから1人最大2,000Gの特別融資（1ヶ月以内無利子）も受けられるぞ」"
                )
            }

            SCENARIO_CYK2_ID -> {
                state.currentRoomId = "S_GAZATO"
                state.visitedRooms.addAll(STAR_NAMES.keys)
                state.setCount("cyk2_abs_hour", 16) // 初日16:00開始
                state.setCount("cyk2_discovery_pts", 0)
                state.appendGm(
                    "【公式シナリオ②：『サイレックオードを飛ぶ』（推奨Lv2〜3／Book pp.88-103）】\n" +
                        "第136支道区遺跡から回収された魔動機文明の「目録」を解読した結果、黒髭の男ムトゥルが持ち去った宝物の正体は、異常な高熱を発する試作『魔動エンジン』だと判明した！放置すれば浮遊岩の機関や街を巻き込む大事故になりかねない。"
                )
                state.appendNpc(
                    "ハンスベル・ラフィン",
                    "“心臓にして頭脳”（ギルド“星座の心臓”支部長）",
                    "⚖️",
                    "#38BDF8",
                    "「個人依頼として頼みたい。3日目の朝06:00までにムトゥルを追跡し、試作『魔動エンジン』を奪還してくれ！報酬は1人1,000G。中央ケーブル駅の記録では、奴は今日の正午頃にトーポール行きのゴンドラに乗った。現在時刻は【1日目 16:00】――ゴンドラ時刻表と飛行騎獣を駆使して奴を追い詰めるんだ！」"
                )
            }

            SCENARIO_CYK3_ID -> {
                state.currentRoomId = "S_GAZATO"
                state.visitedRooms.addAll(STAR_NAMES.keys)
                state.appendGm(
                    "【『星座の町サイレックオード』公式シナリオソース全4篇（Book pp.104-107）】\n" +
                        "12の星々に舞い込む4つの独立エピソードを自由に選んでプレイできます。\n" +
                        "・第1話『氷の乙女傷害事件』（ステアラ／推奨Lv2〜4）\n" +
                        "・第2話『時告ぐる水晶と迷宮案内人』（カーリーヴェリ大迷宮／フェロー「コディ」同行）\n" +
                        "・第3話『逃げた実験体』（テルメアルノ生物研究所／3種の真相分岐対応）\n" +
                        "・第4話『白銀の来訪者』（トリネス〜ステアラ高空・前後編／フェロー「ロジャー」同行）"
                )
            }
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val mountTag = currentMountTag(state)
        return when (state.scenarioId) {
            SCENARIO_CYK1_ID -> {
                val hrs = state.count("cyk1_elapsed_hours", 0)
                val day = hrs / 24 + 1
                val sw = if (state.visitedRooms.contains("R02")) " ｜ ②スイッチ:${formatSwitchBar(state)}" else ""
                val baris = if (state.flag("cyk1_baris_rescued")) "救出済" else "捜索中"
                "🌟 経過:${day}日目(${hrs}h/期限168h) ｜ バリス:$baris$sw"
            }
            SCENARIO_CYK2_ID -> {
                val absH = getChaseAbsHour(state)
                val pts = state.count("cyk2_discovery_pts", 0)
                val curStar = STAR_NAMES[state.currentRoomId] ?: "ガザトオリコ"
                "⏱ ${formatChaseTime(absH)}（期限:3日目06:00） ｜ 📍$curStar ｜ 🔍発見Pt:$pts/3 ｜ 🪽$mountTag"
            }
            else -> {
                val doneCnt = listOf("cyk3_ep1_clear", "cyk3_ep2_clear", "cyk3_ep3_clear", "cyk3_ep4_clear").count { state.flag(it) }
                "📘 シナリオソース達成: $doneCnt/4篇 ｜ 🪽騎獣:$mountTag"
            }
        }
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        if (state.isCompleted) {
            return listOf(
                ScenarioChoiceOption("cyk_rent_mount", "🪽", "ライダーギルドで飛行騎獣をレンタル／購入する", accentStyle = "sub"),
                ScenarioChoiceOption("cyk_roll_exp", "🎲", "サイレックオード経歴表（A／B）を振る", accentStyle = "sub"),
                ScenarioChoiceOption("cyk_return_map", "🗺", "ラクシア世界地図（サイレックオード）へ戻る", accentStyle = "primary"),
                ScenarioChoiceOption("cyk_reset", "🔄", "このシナリオを最初からプレイする", accentStyle = "sub")
            )
        }

        return when (state.scenarioId) {
            SCENARIO_CYK1_ID -> buildS1Choices(context, state)
            SCENARIO_CYK2_ID -> buildS2Choices(context, state)
            else -> buildS3Choices(context, state)
        }
    }

    // =========================================================================
    // 5. シナリオ①『ガザトオリコに消える』選択肢＆進行処理
    // =========================================================================

    private fun buildS1Choices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()
        val room = state.currentRoomId

        when (room) {
            "C_STREET" -> {
                if (!state.flag("cyk1_loan_taken")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_guild_loan", "💰", "出発前に冒険者ギルド特別融資（各PC +2,000G・1ヶ月無利子）を受ける",
                            subHint = "初期作成パーティでも〈セーフティメット〉や装備を購入可能になります",
                            accentStyle = "sub"
                        )
                    )
                }
                if (!state.flag("s1_peddler_checked")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_peddler_lore", "🪖", "街道の〈セーフティメット〉売りの口上を鑑定する［見識判定 目標7/9/11/13］",
                            subHint = "達成値13以上で「未使用なら到着後に1,800Gで買い戻せる」事実まで看破",
                            accentStyle = "check"
                        )
                    )
                }
                if (!state.flag("s1_safetymet_bought")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_buy_safetymet", "🛡", "露店から〈セーフティメット〉を2,000Gで購入する（落下物防護・未使用1,800G買取可）",
                            accentStyle = "sub"
                        )
                    )
                }
                out.add(
                    ScenarioChoiceOption(
                        "move_C_CYREK", "🚶", "サイレックオード街道を進み、“空のない街”サイレックへ到着する",
                        accentStyle = "primary"
                    )
                )
            }

            "C_CYREK" -> {
                if (state.flag("s1_safetymet_bought") && !state.flag("s1_safetymet_sold")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_sell_safetymet", "💴", "未使用の〈セーフティメット〉を専門買取所で1,800Gで売却する（実質負担200G）",
                            accentStyle = "sub"
                        )
                    )
                }
                if (!state.flag("s1_roster_checked")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_check_roster", "📋", "無料飛空船乗り場で乗船名簿を確認し、下荷受け場＆グレートリフトへ向かう（+2時間）",
                            subHint = "2週間前の名簿にバリス・ノス本人の自筆署名があるか調査",
                            accentStyle = "primary"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "move_C_CENTRAL", "🛗", "無料グレートリフト（所要2時間）で中枢星ガザトオリコ中央区へ昇る",
                            accentStyle = "move"
                        )
                    )
                }
            }

            "C_CENTRAL" -> {
                if (!state.flag("s1_hansbell_met")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_visit_hansbell", "⚖️", "ギルド支部“星座の心臓”でハンスベル支部長に捜索届を出す",
                            subHint = "バリスの似顔絵複写の手配＆遺跡探索用〈マギランプ〉1個貸与",
                            accentStyle = "primary"
                        )
                    )
                } else {
                    if (!state.flag("s1_clue_museum")) {
                        out.add(
                            ScenarioChoiceOption(
                                "s1_check_museum", "🏛", "評議会議事堂兼・歴史博物館で足取りを調べる（+2時間）",
                                subHint = "ディアル書記から古地図展示と「黒髪黒髭のドワーフ男ムトゥル」の接触情報を入手",
                                accentStyle = "primary"
                            )
                        )
                    }
                    if (!state.flag("s1_clue_theater")) {
                        out.add(
                            ScenarioChoiceOption(
                                "s1_check_theater", "🎭", "ゴールザック大劇場周辺で聞き込む（+2時間）",
                                subHint = "バリスと一緒にいた黒髭男の顔立ち（細い目・下広がりの耳）を目撃証言から洗う",
                                accentStyle = "primary"
                            )
                        )
                    }
                    if (!state.flag("s1_clue_inn")) {
                        out.add(
                            ScenarioChoiceOption(
                                "s1_check_inn", "🛏", "中央区の宿屋街でバリスの投宿先を調べる（+2時間）",
                                subHint = "今朝早く黒髭男と一緒に荷物をまとめて宿を発った事実を確認",
                                accentStyle = "primary"
                            )
                        )
                    }
                    if (state.count("cyk1_elapsed_hours", 0) >= 6 && !state.flag("s1_clue_portrait_morning")) {
                        out.add(
                            ScenarioChoiceOption(
                                "s1_revisit_hansbell", "🖼", "夕方、“星座の心臓”を再訪して似顔絵手配の目撃報告を受け取る",
                                subHint = "「今朝早朝にグレートリフト乗り場へ向かった」決定的な目撃証言！",
                                accentStyle = "primary"
                            )
                        )
                    }
                    val allThreeConds = state.flag("s1_clue_museum") &&
                        (state.flag("s1_clue_inn") || state.flag("s1_clue_portrait_morning")) &&
                        state.flag("s1_clue_theater")
                    out.add(
                        ScenarioChoiceOption(
                            "s1_lift_inquiry", "🛗",
                            if (allThreeConds) "グレートリフト係員に3つの特徴（早朝・赤毛バリス・黒髭男同行）を示して降車区画を特定する［自動成功！］"
                            else "グレートリフト乗り場で降車した支道区を聞き込む［聞き込み判定 目標16（手掛かり補正あり）］",
                            accentStyle = if (allThreeConds) "primary" else "check"
                        )
                    )
                    if (state.flag("s1_b137_unlocked")) {
                        out.add(ScenarioChoiceOption("move_C_B137", "🛗", "グレートリフトで第137支道区へ降りる", accentStyle = "move"))
                    }
                }
            }

            "C_B137" -> {
                if (!state.flag("s1_garock_talked")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_talk_garock", "🏪", "第137支道区の万屋店主ガロック・ロアに聞き込む",
                            subHint = "隣の第136支道区の廃墟へ向かった2人組の目撃証言",
                            accentStyle = "primary"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_track_b136", "👣", "第136支道区の廃墟で足跡を辿り、①隠し扉を探す［足跡追跡DC10 ＆ 探索DC8］",
                            accentStyle = "check"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("move_C_CENTRAL", "🛗", "中央区へ戻る", accentStyle = "move"))
            }

            "R01" -> {
                out.add(ScenarioChoiceOption("move_R02", "🔦", "〈マギランプ〉を灯して階段を下り、②4連スイッチ制御室へ進む", accentStyle = "primary"))
                out.add(ScenarioChoiceOption("move_C_B137", "↩️", "第137支道区へ戻る", accentStyle = "move"))
            }

            "R02" -> {
                if (!state.flag("s1_sw_appraised")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_appraise_switches", "🔍", "②4連スイッチの魔動機文明配線を解析する［見識／構造解析判定 目標10］",
                            subHint = "左から[4・3・2・1]の配線法則（1=2で③極冷罠、2=3で④毒罠、1=3で⑤左扉罠、2=4で⑥右扉罠）を看破",
                            accentStyle = "check"
                        )
                    )
                }
                out.add(
                    ScenarioChoiceOption(
                        "s1_toggle_switch_dialog", "🎛", "②4連スイッチを操作する（現在: ${formatSwitchBar(state)}）",
                        subHint = "左罠[③極冷:${if (isTrap3ColdOn(state)) "ON⚠" else "OFF✨"} / ⑤左扉:${if (isTrap5LeftDoorOn(state)) "ON⚠" else "OFF✨"}] ｜ 右罠[④毒:${if (isTrap4PoisonOn(state)) "ON⚠" else "OFF✨"} / ⑥右扉:${if (isTrap6RightDoorOn(state)) "ON⚠" else "OFF✨"}]",
                        accentStyle = "warn"
                    )
                )
                if (!state.flag("s1_btn7_pressed")) {
                    out.add(
                        ScenarioChoiceOption(
                            "move_R03_07", "⬅️", "左通路（③→⑤左扉→⑦左の赤いボタン）へ進む",
                            subHint = if (!isTrap3ColdOn(state) && !isTrap5LeftDoorOn(state)) "現在③極冷ガス＆⑤魔法罠とも解除中！" else "注意：現在罠が起動中です",
                            accentStyle = "primary"
                        )
                    )
                }
                if (!state.flag("s1_btn8_pressed")) {
                    out.add(
                        ScenarioChoiceOption(
                            "move_R04_08", "➡️", "右通路（④→⑥右扉→⑧右の赤いボタン）へ進む",
                            subHint = if (!isTrap4PoisonOn(state) && !isTrap6RightDoorOn(state)) "現在④毒ガス＆⑥魔法罠とも解除中！" else "注意：現在罠が起動中です",
                            accentStyle = "primary"
                        )
                    )
                }
                if (state.flag("s1_btn7_pressed") && state.flag("s1_btn8_pressed")) {
                    out.add(
                        ScenarioChoiceOption(
                            "move_R09_10", "🚪", "左右の赤ボタン作動で開いた⑨中央隠し扉＆⑩書き付けの扉を突破して深部へ進む！",
                            accentStyle = "primary"
                        )
                    )
                }
            }

            "R03_07" -> {
                if (!state.flag("s1_btn7_pressed")) {
                    out.add(ScenarioChoiceOption("s1_press_btn7", "🔴", "⑦左奥の赤いボタンを押し込んで②制御室へ戻る", accentStyle = "primary"))
                } else {
                    out.add(ScenarioChoiceOption("move_R02", "↩️", "②制御室へ戻る", accentStyle = "move"))
                }
            }

            "R04_08" -> {
                if (!state.flag("s1_btn8_pressed")) {
                    out.add(ScenarioChoiceOption("s1_press_btn8", "🔴", "⑧右奥の赤いボタンを押し込んで②制御室へ戻る", accentStyle = "primary"))
                } else {
                    out.add(ScenarioChoiceOption("move_R02", "↩️", "②制御室へ戻る", accentStyle = "move"))
                }
            }

            "R09_10" -> {
                out.add(ScenarioChoiceOption("move_R13_15", "⬇️", "⑩書き付けの扉（「緊急時は待避所へ」）を抜け、⑬番人広間へ進む", accentStyle = "primary"))
            }

            "R11" -> {
                out.add(ScenarioChoiceOption("move_R13_15", "↩️", "⑬番人広間へ戻る", accentStyle = "move"))
            }

            "R12" -> {
                if (!state.flag("cyk1_baris_rescued")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_rescue_baris", "🩺", "衰弱したバリス・ノス（HP5/MP0）を介抱して事情を聞く［病気知識判定 目標8］",
                            subHint = "⑫待避所内に誰かいる間は⑬の番人ビバルクが保護ドームで完全停止しています",
                            accentStyle = "check"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_leave_r12_trigger_bivalk", "⚔️", "バリスを連れて⑫待避所を全員で出る（保護ドーム解除 → ⑬番人魔動機ビバルク起動！）",
                            subHint = "パーティ人数に応じ公式〈剣のかけら〉自動調整（3人:0個 / 4人:1個 / 5人:4個）",
                            accentStyle = "combat"
                        )
                    )
                }
            }

            "R13_15" -> {
                if (!state.flag("s1_r11_checked")) {
                    out.add(ScenarioChoiceOption("s1_check_r11", "🏚", "西側の⑪故障した待避所を調べる［探索判定 目標10］", accentStyle = "check"))
                }
                if (!state.flag("cyk1_baris_rescued")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_open_r12_padlock", "🔓", "東側の⑫南京錠の掛かった待避所を開ける［解除判定 目標12 ／ 失敗時は鉄板(防8/HP10)破壊］",
                            subHint = "現在⑬中央の番人ビバルクは保護ドームに包まれて停止中（無敵状態）です",
                            accentStyle = "check"
                        )
                    )
                }
                if (state.flag("s1_bivalk_defeated")) {
                    if (!state.flag("s1_catalog_taken")) {
                        out.add(
                            ScenarioChoiceOption(
                                "s1_take_catalog", "📑", "⑭飾り棚から魔動機文明語の『宝物庫目録』（ハンスベル買取500G）を回収する",
                                accentStyle = "primary"
                            )
                        )
                    }
                    out.add(
                        ScenarioChoiceOption(
                            "move_R16", "💎", "バリスと一緒に⑮豪華な扉を開け、⑯宝物庫を調査する",
                            subHint = "PC1人ずつ2d6発見物表ロール＋残りの〈剣のかけら〉回収！",
                            accentStyle = "primary"
                        )
                    )
                }
            }

            "R16" -> {
                if (!state.flag("s1_treasury_looted")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_loot_treasury", "🎲", "⑯宝物庫でPC全員分の『2d6発見物表』を振り、〈剣のかけら〉を回収する",
                            accentStyle = "primary"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s1_complete_return", "🏆", "バリスと『目録』を携えて“星座の心臓”ハンスベルのもとへ帰還・報酬精算する！",
                            accentStyle = "primary"
                        )
                    )
                }
            }
        }

        out.add(ScenarioChoiceOption("cyk_roll_exp", "🎲", "サイレックオード経歴表（A／B）を振ってPC背景に追記", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("cyk_return_map", "🗺", "世界地図へ戻る（進行自動セーブ）", accentStyle = "sub"))
        return out
    }

    private fun advanceS1Hours(context: Context, state: ScenarioRuntimeState, hours: Int) {
        if (hours <= 0) return
        val cur = state.count("cyk1_elapsed_hours", 0)
        state.setCount("cyk1_elapsed_hours", cur + hours)
        RaxiaWorldRepository.advanceWorldHours(context, hours)
    }

    private fun showSwitchPuzzleDialog(context: Context, state: ScenarioRuntimeState, onUpdated: () -> Unit) {
        fun st(n: Int) = if (swBit(state, n) == 1) "↑(上)" else "↓(下)"
        val items = mutableListOf(
            "🎛 スイッチ【4】（一番左）を切替 ［現在: ${st(4)}］",
            "🎛 スイッチ【3】（左から2番目）を切替 ［現在: ${st(3)}］",
            "🎛 スイッチ【2】（右から2番目）を切替 ［現在: ${st(2)}］",
            "🎛 スイッチ【1】（一番右）を切替 ［現在: ${st(1)}］"
        )
        if (state.flag("s1_sw_appraised")) {
            items.add("✨ 【解析済プリセットA：左ルート安全】[4:↓ 3:↑ 2:↑ 1:↓]（③極冷ガスOFF＆⑤左扉罠OFF）")
            items.add("✨ 【解析済プリセットB：右ルート安全】[4:↑ 3:↑ 2:↓ 1:↓]（④毒ガスOFF＆⑥右扉罠OFF）")
        }
        StyledChoiceDialog.show(
            ctx = context,
            icon = "🎛",
            title = "② 4連スイッチ制御盤 ${formatSwitchBar(state)}",
            subtitle = "左罠［③極冷:${if (isTrap3ColdOn(state)) "ON" else "OFF"} / ⑤左扉:${if (isTrap5LeftDoorOn(state)) "ON" else "OFF"}］｜右罠［④毒:${if (isTrap4PoisonOn(state)) "ON" else "OFF"} / ⑥右扉:${if (isTrap6RightDoorOn(state)) "ON" else "OFF"}］",
            items = items.toTypedArray()
        ) { idx ->
            when (idx) {
                in 0..3 -> {
                    val swNum = 4 - idx
                    val next = if (swBit(state, swNum) == 0) 1 else 0
                    state.setCount("cyk1_sw_$swNum", next)
                    state.appendSystem("🎛 スイッチ【$swNum】を ${if (next == 1) "↑(上)" else "↓(下)"} に切り替えました → 現在: ${formatSwitchBar(state)}")
                }
                4 -> {
                    state.setCount("cyk1_sw_4", 0); state.setCount("cyk1_sw_3", 1); state.setCount("cyk1_sw_2", 1); state.setCount("cyk1_sw_1", 0)
                    state.appendSystem("✨ 左ルート安全配置 ${formatSwitchBar(state)} に設定！（③極冷ガス罠OFF・⑤左扉魔法罠OFF）")
                }
                5 -> {
                    state.setCount("cyk1_sw_4", 1); state.setCount("cyk1_sw_3", 1); state.setCount("cyk1_sw_2", 0); state.setCount("cyk1_sw_1", 0)
                    state.appendSystem("✨ 右ルート安全配置 ${formatSwitchBar(state)} に設定！（④毒ガス罠OFF・⑥右扉魔法罠OFF）")
                }
            }
            onUpdated()
        }
    }

    // =========================================================================
    // 6. シナリオ②『サイレックオードを飛ぶ』選択肢＆進行処理
    // =========================================================================

    private fun buildS2Choices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()
        val absH = getChaseAbsHour(state)
        val hourOfDay = absH % 24
        val curStar = state.currentRoomId
        val mutulNow = mutulStarAt(absH)
        val pts = state.count("cyk2_discovery_pts", 0)

        // 1. 決戦突入条件（発見Pt 3点到達でムトゥルと同星、または3日目06:00以降にトリネス到着）
        if ((pts >= 3 && curStar == mutulNow) || (absH >= 54 && curStar == "S_TRINES")) {
            val tierLabel = when {
                absH < 39 -> "【早期捕捉ボーナス+100EXP】レッサーオーガ（ムトゥル）単体決戦！"
                absH < 54 -> "【中期捕捉ボーナス+50EXP】レッサーオーガ＆合流サピンガ戦！"
                else -> "【最終期限決戦】レッサーオーガ＆サピンガ＆フーグルマンサー戦！"
            }
            out.add(
                ScenarioChoiceOption(
                    "s2_finale_battle", "⚔️", "試作『魔動エンジン』を背負うムトゥルを包囲して奪還戦に突入する！",
                    subHint = tierLabel,
                    accentStyle = "combat"
                )
            )
        }

        // 2. 現在星での1時間情報収集・施設利用
        val starJa = STAR_NAMES[curStar] ?: curStar
        out.add(
            ScenarioChoiceOption(
                "s2_gather_star", "🔍", "【$starJa】でムトゥルの目撃情報・熱源反応を調査する（+1時間）",
                subHint = "高熱の荷物の痕跡や通過時刻、各星固有の有益情報を聞き込みます",
                accentStyle = "check"
            )
        )

        if (curStar == "S_GOKUMOKU" && !state.flag("s2_flame_bath_used")) {
            out.add(
                ScenarioChoiceOption(
                    "s2_use_flame_bath", "♨️", "ゴクモーク名物〈焔風呂〉に入浴して全員のHP・MPを回復する（100G・+1時間）",
                    accentStyle = "sub"
                )
            )
        }
        if (curStar == "S_STEARA" && !state.flag("s2_steara_gear_bought")) {
            out.add(
                ScenarioChoiceOption(
                    "s2_buy_steara_specialty", "❄️", "ステアラ売店で〈氷結トラウトスモーク〉＆〈ポケットヒーター〉を調達する（150G）",
                    accentStyle = "sub"
                )
            )
        }

        // 3. 飛行騎獣レンタル／手配（ガザトオリコ・トリネス等で利用可）
        out.add(
            ScenarioChoiceOption(
                "cyk_rent_mount", "🪽", "ライダーギルドで飛行騎獣・〈風読みの羽〉を手配する（現在: ${currentMountTag(state)}）",
                subHint = "グライドフェザー50G(一方通行滑空) ／ キャルモ200G(要ライダー) ／ グライドウィング400G(双方向・技能不要)",
                accentStyle = "sub"
            )
        )

        // 4. ゴンドラ移動（ガザトオリコ発6路線 or 6星→ガザトオリコ復路）
        if (curStar == "S_GAZATO") {
            for (line in GONDOLA_LINES) {
                val waitCnt = if (state.getFlagString("s2_wait_target") == line.starId) state.count("s2_wait_cnt", 0) else 0
                val ruleHint = when {
                    hourOfDay !in 5..18 -> "運休中（05:00始発まで待機）"
                    hourOfDay == 5 || hourOfDay == 16 || hourOfDay == 18 || waitCnt >= 2 -> "時刻表定刻便：自動発車（所要1時間・無料）"
                    waitCnt == 1 -> "2回目待機中：1d6で【${line.minRoll2nd}〜6】が出れば発車（無料）"
                    else -> "1回目待機：1d6で【${line.minRoll1st}〜6】が出れば発車（無料）"
                }
                out.add(
                    ScenarioChoiceOption(
                        "s2_gondola_${line.starId}", "🚡", "中央駅から【${line.starName}】行きゴンドラに乗る",
                        subHint = ruleHint,
                        accentStyle = "move"
                    )
                )
            }
        } else if (GONDOLA_LINES.any { it.starId == curStar }) {
            val line = GONDOLA_LINES.first { it.starId == curStar }
            val waitCnt = if (state.getFlagString("s2_wait_target") == "S_GAZATO_FROM_$curStar") state.count("s2_wait_cnt", 0) else 0
            val ruleHint = when {
                hourOfDay !in 6..19 -> "復路運休中（06:00始発まで待機）"
                hourOfDay in setOf(6, 17, 19) || (hourOfDay == 16 && waitCnt >= 2) || waitCnt >= 2 -> "時刻表定刻復路：自動発車（所要1時間・無料）"
                waitCnt == 1 -> "2回目待機中：1d6で【${line.minRoll2nd}〜6】が出れば発車（無料）"
                else -> "1回目待機：1d6で【${line.minRoll1st}〜6】が出れば発車（無料）"
            }
            out.add(
                ScenarioChoiceOption(
                    "s2_gondola_return", "🚡", "【$starJa】駅からガザトオリコ中央駅行き復路ゴンドラに乗る",
                    subHint = ruleHint,
                    accentStyle = "move"
                )
            )
        }

        // 5. 飛行騎獣での直接空路移動（06:00〜18:00）
        val mountCode = state.count("cyk_mount_code", 0)
        if (hourOfDay in 6..18) {
            // 一方通行滑空先（グライドフェザー50Gでも移動可）
            val downTargets = DIRECTED_GLIDE_EDGES.filter { it.first == curStar }.map { it.second }
            for (dst in downTargets) {
                val dstJa = STAR_NAMES[dst] ?: dst
                val costHint = if (mountCode >= 1) "手配済騎獣で滑空（所要1時間）" else "グライドフェザー1回レンタル（50G×人数・所要1時間・技能不要）"
                out.add(
                    ScenarioChoiceOption(
                        "s2_glide_$dst", "🪂", "空路滑空で【$dstJa】へ降りる（高度順↓）",
                        subHint = costHint,
                        accentStyle = "primary"
                    )
                )
            }
            // 逆方向上昇飛行先（キャルモ2 / グライドウィング3 / スカイワイバーン4 のみ可）
            if (mountCode in setOf(2, 3, 4)) {
                val upTargets = DIRECTED_GLIDE_EDGES.filter { it.second == curStar }.map { it.first }
                for (dst in upTargets) {
                    val dstJa = STAR_NAMES[dst] ?: dst
                    out.add(
                        ScenarioChoiceOption(
                            "s2_flyup_$dst", "🪽", "【${currentMountTag(state)}】の推進飛行で【$dstJa】へ上昇移動する（所要1時間）",
                            accentStyle = "primary"
                        )
                    )
                }
            }
        }

        // 6. ライダーギルド送迎契約（05:00〜20:00、ジャークロック・ヨーレンヘイム発は不可）
        if (hourOfDay in 5..20 && curStar !in setOf("S_JARKROCK", "S_JOREN")) {
            out.add(
                ScenarioChoiceOption(
                    "s2_rider_taxi_dialog", "🦅", "ライダーギルド送迎便を契約して任意の星へ飛ぶ（最短区間数×50G×人数）",
                    subHint = "05:00〜20:00利用可・1区間につき1時間で確実に目的地へ直行",
                    accentStyle = "sub"
                )
            )
        }

        // 7. 夜間休息／1時間待機
        val waitHours = if (hourOfDay >= 20) (24 - hourOfDay + 5) else if (hourOfDay < 5) (5 - hourOfDay) else 1
        out.add(
            ScenarioChoiceOption(
                "s2_wait_time", "🌙",
                if (waitHours > 1) "翌朝05:00の始発まで休息・待機する（+${waitHours}時間・HP/MP回復）"
                else "現在星で1時間様子を見る（+1時間）",
                accentStyle = "sub"
            )
        )

        out.add(ScenarioChoiceOption("cyk_return_map", "🗺", "世界地図へ戻る（進行自動セーブ）", accentStyle = "sub"))
        return out
    }

    private fun advanceS2ChaseHours(
        context: Context,
        state: ScenarioRuntimeState,
        hours: Int,
        movedToNewStar: Boolean
    ) {
        val prevAbs = getChaseAbsHour(state)
        val prevStar = state.currentRoomId
        val nextAbs = prevAbs + hours
        state.setCount("cyk2_abs_hour", nextAbs)
        RaxiaWorldRepository.advanceWorldHours(context, hours)

        // ヨーレンヘイム1時間超滞在ペナルティ（Book p.95 公式制限：濃霧と悪霊の瘴気）
        if (prevStar == "S_JOREN" && state.currentRoomId == "S_JOREN" && hours >= 1) {
            val stay = state.count("s2_joren_stay_hrs", 0) + hours
            state.setCount("s2_joren_stay_hrs", stay)
            if (stay > 1) {
                val party = ScenarioPartyHelper.loadActiveParty(context)
                party.forEach { pc -> ScenarioPartyHelper.applyMpLossToPc(state, pc, 3) }
                state.appendSystem("🌫 警告：“悪霊の石”ヨーレンヘイムに1時間を超えて滞在したため、濃霧の瘴気で全員のMPが3点失われました！")
            }
        } else if (state.currentRoomId != "S_JOREN") {
            state.setCount("s2_joren_stay_hrs", 0)
        }

        // 移動完了時のムトゥル接触＆発見ポイント判定（Book p.98：初日16:00〜17:00は獲得不可）
        val mutulNow = mutulStarAt(nextAbs)
        if (movedToNewStar && nextAbs >= 17 && state.currentRoomId == mutulNow) {
            val newPts = (state.count("cyk2_discovery_pts", 0) + 1).coerceAtMost(3)
            state.setCount("cyk2_discovery_pts", newPts)
            val starJa = STAR_NAMES[state.currentRoomId] ?: ""
            val nextMutulStar = STAR_NAMES[mutulStarAt(nextAbs + 1)] ?: "トリネスの星屑"
            when (newPts) {
                1 -> state.appendGm(
                    "🔍 【発見ポイント 1/3 獲得！】\n" +
                        "【${formatChaseTime(nextAbs)}・$starJa】雑踏の向こうに、熱気を帯びた大荷物を背負う男（ムトゥル）の後姿を発見した！気づかれて距離を取られたが、奴が次に【$nextMutulStar】方面の空路・乗り場へ向かおうとしているのが見えた！"
                )
                2 -> state.appendGm(
                    "🔍 【発見ポイント 2/3 獲得！】\n" +
                        "【${formatChaseTime(nextAbs)}・$starJa】再びムトゥルを捕捉！近くで見ると背格好がドワーフよりも大柄で、変装が剥がれかけている（正体はレッサーオーガだ！）。奴は焦って【$nextMutulStar】方面へ逃走を図る。あと1回捕捉すれば完全に退路を断てる！"
                )
                else -> state.appendGm(
                    "🚨 【発見ポイント 3/3 到達・完全捕捉！！】\n" +
                        "【${formatChaseTime(nextAbs)}・$starJa】ついにムトゥル（変装レッサーオーガ）の退路を完全に塞いだ！背中の試作『魔動エンジン』が赤熱して唸りを上げている。今すぐ奪還戦に突入できる！"
                )
            }
        } else if (nextAbs >= 54 && !state.flag("s2_deadline_announced")) {
            state.setFlag("s2_deadline_announced", true)
            state.appendGm(
                "⏰ 【3日目 06:00 到達】約束の期限を迎えた！“星座の心臓”の緊急連絡によれば、ムトゥルは【トリネスの星屑】の外縁岩でゲングンテクルからの回収役（サピンガ＆フーグルマンサー）と合流しつつある。トリネスの星屑へ急行して決戦を挑め！"
            )
        }
    }

    // =========================================================================
    // 7. シナリオ③ シナリオソース全4篇（Book pp.104-107）選択肢
    // =========================================================================

    private fun buildS3Choices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()
        val activeEp = state.getFlagString("cyk3_active_ep")

        when (activeEp) {
            "" -> {
                out.add(
                    ScenarioChoiceOption(
                        "s3_start_ep1", "❄️",
                        (if (state.flag("cyk3_ep1_clear")) "✅ " else "") + "第1話『氷の乙女傷害事件』（ステアラ／推奨Lv2〜4・Book p.104）",
                        subHint = "保養所〈朝の静寂荘〉カール＆娘シェイラ＆彫刻家ロヴィコを巡る白銀の事件調査",
                        accentStyle = "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "s3_start_ep2", "🏮",
                        (if (state.flag("cyk3_ep2_clear")) "✅ " else "") + "第2話『時告ぐる水晶と迷宮案内人』（カーリーヴェリ／推奨Lv2〜4・Book p.105）",
                        subHint = "リカント見習い案内人フェロー「コディ」同行！色が変わる水晶で解く大迷宮探索",
                        accentStyle = "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "s3_start_ep3", "🔬",
                        (if (state.flag("cyk3_ep3_clear")) "✅ " else "") + "第3話『逃げた実験体』（テルメアルノ／推奨Lv3〜5・Book p.106）",
                        subHint = "スタントン生物研究所の助手トンプソン依頼・公式3真相分岐対応！",
                        accentStyle = "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "s3_start_ep4", "🪽",
                        (if (state.flag("cyk3_ep4_clear")) "✅ " else "") + "第4話『白銀の来訪者』（トリネス〜ステアラ高空／推奨Lv5〜7・Book p.107）",
                        subHint = "空遊ギルドの若き空遊人フェロー「ロジャー」同行！前後編2部構成の高空決戦",
                        accentStyle = "primary"
                    )
                )
            }

            "ep1" -> {
                if (!state.flag("s3_ep1_investigated")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep1_check", "🔍", "〈朝の静寂荘〉のアトリエと霜の森ピアティ境界の現場を検証する［探索／見識判定 目標11］",
                            subHint = "砕けた『氷の乙女』像の破片に混じる「本物の氷結化の呪い痕」を調べる",
                            accentStyle = "check"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep1_battle", "⚔️", "シェイラとロヴィコを狙う霜の森のコールドメデューサを討伐する！",
                            subHint = "炎属性攻撃で［○溶ける牙］を発効させれば氷結化の牙を封じられます",
                            accentStyle = "combat"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("s3_back_menu", "↩️", "シナリオソース選択メニューへ戻る", accentStyle = "sub"))
            }

            "ep2" -> {
                if (!state.flag("s3_ep2_quartz_solved")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep2_quartz_check", "💎", "コディの〈カーリーヴェリクォーツ〉の色変化と〈大迷宮灯〉を照合する［探索／見識判定 目標11］",
                            subHint = "時刻連動で開く古代隔壁のタイミングを読み切る",
                            accentStyle = "check"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep2_battle", "⚔️", "大迷宮鉱脈を占拠する番人ビバルク＆フーグル盗掘団を撃破する！（コディ同行）",
                            accentStyle = "combat"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("s3_back_menu", "↩️", "シナリオソース選択メニューへ戻る", accentStyle = "sub"))
            }

            "ep3" -> {
                if (!state.flag("s3_ep3_tracked")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep3_track", "👣", "テルメアルノの立体街路と“共生の園”周辺で脱走個体を追跡する［危険感知／探索判定 目標12］",
                            subHint = "選ばれた真相ルートの手がかりが明らかになります",
                            accentStyle = "check"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep3_battle", "⚔️", "脱走実験体事件の黒幕・暴走群を鎮圧する！",
                            accentStyle = "combat"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("s3_back_menu", "↩️", "シナリオソース選択メニューへ戻る", accentStyle = "sub"))
            }

            "ep4" -> {
                if (!state.flag("s3_ep4_part1_done")) {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep4_part1_sense", "👁", "【前編】白銀の雲間に潜む透明な飛来物を警戒する［危険感知判定 目標18（ロジャー支援+2）］",
                            subHint = "平時透明の魔法生物ゴーストカーテンの［○姿なき暗殺者］を見破り迎撃！",
                            accentStyle = "check"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "s3_ep4_part2_battle", "🦅", "【後編】ゴーストカーテンを追い立てていた白銀空域の覇者スカイワイバーン＆イラサピンガと決戦！",
                            subHint = "ロジャー＆飛行騎獣と共に挑む高空クライマックス",
                            accentStyle = "combat"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("s3_back_menu", "↩️", "シナリオソース選択メニューへ戻る", accentStyle = "sub"))
            }
        }

        out.add(ScenarioChoiceOption("cyk_rent_mount", "🪽", "ライダーギルドで飛行騎獣をレンタル／購入する", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("cyk_return_map", "🗺", "世界地図へ戻る（進行自動セーブ）", accentStyle = "sub"))
        return out
    }

    // =========================================================================
    // 8. 選択肢ハンドラ本体
    // =========================================================================

    fun handleChoice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onNavigateWorldMap: () -> Unit,
        onUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)

        when (choice.id) {
            "cyk_return_map" -> onNavigateWorldMap()
            "cyk_reset" -> {
                ScenarioPartyHelper.dismissCyrekodeCody(context)
                ScenarioPartyHelper.dismissCyrekodeRoger(context)
                ScenarioSaveRepository.resetState(context, state.scenarioId)
                onNavigateWorldMap()
            }
            "cyk_rent_mount" -> {
                showFlyingMountRentalDialog(context) { code, mountLabel ->
                    state.setCount("cyk_mount_code", code)
                    state.appendSystem("🪽 ライダーギルドで飛行騎獣【$mountLabel】を手配しました！")
                    onUpdated()
                }
            }
            "cyk_roll_exp" -> {
                val pc = party.firstOrNull()
                if (pc != null) {
                    val useB = Random.nextBoolean()
                    val msg = EpicTreasuryCatalog.rollCyrekodeExperienceForPc(context, pc, useB)
                    state.appendSystem(msg)
                    onUpdated()
                }
            }

            // -------------------- シナリオ①：導入〜街道〜サイレック --------------------
            "s1_guild_loan" -> {
                state.setFlag("cyk1_loan_taken", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(
                    context,
                    perPcGold = 2000,
                    perPcExp = 0,
                    perPcHonor = 0,
                    reason = "冒険者ギルド特別融資（最大2,000G・1ヶ月以内返済無利子／超過時200G×11回）"
                )
                state.appendSystem("💰 冒険者ギルド特別融資を受け、各PCに +2,000G が貸与されました（クリア報酬等で1ヶ月以内に返済すれば無利子）！")
                onUpdated()
            }
            "s1_peddler_lore" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s1_peddler_lore",
                        title = "街道の〈セーフティメット〉売りの見識判定",
                        skillKind = CheckSkillKind.LORE_SAGE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 7,
                        description = "達成値7/9/11/13で段階的に〈セーフティメット〉と買取制度の真偽が判明します。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s1_peddler_checked", true)
                    val best = res.highestTotal
                    val info = buildString {
                        append("【見識判定 達成値 $best】\n")
                        if (best >= 7) append("・達成7：浮遊列岩の真下にある地上街サイレックでは上空からの落下物事故があり、〈セーフティメット〉は実在する公式防具だ。\n")
                        if (best >= 9) append("・達成9：市場定価は間違いなく2,000Gで、ぼったくりではない。\n")
                        if (best >= 11) append("・達成11：無料飛空船乗り場までの屋根なし区間を通る際の保険として旅行者によく売れている。\n")
                        if (best >= 13) append("・達成13：未使用のままサイレックに着けば、専門買取所で『1,800G』（実質負担200G）で買い戻してもらえる！")
                        if (best < 7) append("商人の口上が本当かどうか確信を持てなかった。")
                    }
                    state.appendGm(info.trim())
                    onUpdated()
                }
            }
            "s1_buy_safetymet" -> {
                if (!ScenarioPartyHelper.payPartyGold(context, 2000, "街道露店で〈セーフティメット〉購入")) {
                    Toast.makeText(context, "パーティ合計所持金が2,000Gに足りません（ギルド特別融資も利用できます）", Toast.LENGTH_LONG).show()
                    return
                }
                state.setFlag("s1_safetymet_bought", true)
                ScenarioPartyHelper.grantItem(context, "accessory_head_safety_met", "セーフティメット", "accessory", "頭", 2000, 1)
                state.appendSystem("🪖 〈セーフティメット〉×1 を 2,000G で購入しました！")
                onUpdated()
            }
            "move_C_CYREK" -> {
                state.currentRoomId = "C_CYREK"
                state.visitedRooms.add("C_CYREK")
                advanceS1Hours(context, state, 4)
                state.appendGm(
                    "頭上を巨大な浮遊岩群に覆われた“空のない街”サイレックに到着した！荷役人協会が運営する無料飛空船乗り場には、乗船者全員が署名する乗船名簿が備え付けられている。"
                )
                onUpdated()
            }
            "s1_sell_safetymet" -> {
                if (ScenarioPartyHelper.consumeItem(context, "accessory_head_safety_met", "セーフティメット", 1)) {
                    state.setFlag("s1_safetymet_sold", true)
                    val perPc = 1800 / party.size.coerceAtLeast(1)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, perPc, 0, 0, "未使用〈セーフティメット〉買取（計1,800G）")
                    state.appendSystem("💴 未使用の〈セーフティメット〉を1,800G（1人あたり+${perPc}G）で買い戻してもらいました！")
                } else {
                    Toast.makeText(context, "所持品に〈セーフティメット〉が見つかりません", Toast.LENGTH_SHORT).show()
                }
                onUpdated()
            }
            "s1_check_roster" -> {
                state.setFlag("s1_roster_checked", true)
                advanceS1Hours(context, state, 2)
                state.appendGm(
                    "飛空船乗り場の乗船名簿を調べると、確かに2週間前の欄に『バリス・ノス』本人の筆跡で署名が残っていた！無料飛空船で下荷受け場へ昇り、観光案内所で大主坑を貫く無料昇降機『グレートリフト』（中央区まで2時間）の案内を受ける。"
                )
                onUpdated()
            }
            "move_C_CENTRAL" -> {
                state.currentRoomId = "C_CENTRAL"
                state.visitedRooms.add("C_CENTRAL")
                advanceS1Hours(context, state, 2)
                state.appendGm("大主坑を昇降する巨大なグレートリフトに揺られ2時間――人口3万を擁する中枢星ガザトオリコの中央区へ到着した。")
                onUpdated()
            }

            // -------------------- シナリオ①：ガザトオリコ中央区捜査 --------------------
            "s1_visit_hansbell" -> {
                state.setFlag("s1_hansbell_met", true)
                advanceS1Hours(context, state, 1)
                ScenarioPartyHelper.grantItem(context, "cyk_itm_magi_lamp", "マギランプ", "gear", "冒険道具", 1000, 1)
                state.appendNpc(
                    "ハンスベル・ラフィン",
                    "“心臓にして頭脳”（“星座の心臓”支部長）",
                    "⚖️",
                    "#38BDF8",
                    "「ネルゴ殿の弟子バリスの捜索だな。預かった似顔絵を複写して各所の衛視やリフト係員に回しておこう、夕方以降にまた顔を出してくれ。それと支道区の暗がりに入るなら、この◆〈マギランプ〉（補助動作MP2で1時間・半径10m照明）を1個貸しておこう」"
                )
                onUpdated()
            }
            "s1_check_museum" -> {
                state.setFlag("s1_clue_museum", true)
                advanceS1Hours(context, state, 2)
                state.appendNpc(
                    "ディアル・ローミス",
                    "“書き留めの”（評議会議事堂兼・歴史博物館書記）",
                    "📜",
                    "#60A5FA",
                    "「赤毛のドワーフ娘バリスさんならよく覚えていますよ！魔動機文明期の支道区古地図を熱心に書き写していて……そこへ黒髪に黒い髭を蓄えたドワーフの男『ムトゥル』が親しげに声をかけ、一緒に博物館を出ていきました」"
                )
                onUpdated()
            }
            "s1_check_theater" -> {
                state.setFlag("s1_clue_theater", true)
                advanceS1Hours(context, state, 2)
                state.appendGm(
                    "ゴールザック大劇場周辺で聞き込むと、芝居見物に来ていたバリスと黒髭の男ムトゥルの目撃証言が得られた。『あの黒髭のドワーフ男、妙に背が高くて目が細く、耳の下側がぷっくり広がっていたわ』――蛮族レッサーオーガがドワーフに化けた際の特徴に酷似している！"
                )
                onUpdated()
            }
            "s1_check_inn" -> {
                state.setFlag("s1_clue_inn", true)
                advanceS1Hours(context, state, 2)
                state.appendGm(
                    "中央区の宿屋街を回ると、バリスが泊まっていた宿が見つかった。女将によれば『バリスちゃんなら今朝の早朝、黒髪黒髭の男と一緒に探索道具を持って出かけていったよ』とのことだ！"
                )
                onUpdated()
            }
            "s1_revisit_hansbell" -> {
                state.setFlag("s1_clue_portrait_morning", true)
                advanceS1Hours(context, state, 1)
                state.appendNpc(
                    "ハンスベル・ラフィン",
                    "“星座の心臓”支部長",
                    "⚖️",
                    "#38BDF8",
                    "「いいところに来た。複写した似顔絵を見た巡回員から『今朝の早朝、グレートリフト乗り場へ向かうバリス嬢と黒髭の男を見た』と報告が入ったぞ！リフト乗り場で時間帯と同行者の特徴を伝えてみろ」"
                )
                onUpdated()
            }
            "s1_lift_inquiry" -> {
                val hasTime = state.flag("s1_clue_inn") || state.flag("s1_clue_portrait_morning")
                val hasMutul = state.flag("s1_clue_museum")
                val hasFace = state.flag("s1_clue_theater")
                if (hasTime && hasMutul && hasFace) {
                    state.setFlag("s1_b137_unlocked", true)
                    state.visitedRooms.add("C_B137")
                    state.appendGm(
                        "✨ 【3条件一致・自動成功！】\n" +
                            "『今朝早朝』『赤毛のドワーフ娘バリス』『細目で黒髪黒髭の同行男』の3点を明確に伝えると、リフト係員が即座に記録帳を指差した。『ああ、その2人組なら間違いなく下層の【第137支道区】で降りたよ！』"
                    )
                    onUpdated()
                } else {
                    val bonus = 2 + (if (hasMutul) 2 else 0) + (if (hasTime) 1 else 0)
                    onRequestCheck(
                        ActionCheckSpec(
                            checkId = "s1_lift_gather",
                            title = "グレートリフト乗り場聞き込み（手掛かりボーナス+$bonus）",
                            skillKind = CheckSkillKind.GATHER_INFO,
                            mode = CheckExecutionMode.PARTY_ANY_ONE,
                            targetDc = 16,
                            extraFlatBonus = bonus
                        )
                    ) { res ->
                        state.appendSystem(res.formatChipText())
                        advanceS1Hours(context, state, 2)
                        if (res.overallSuccess) {
                            state.setFlag("s1_b137_unlocked", true)
                            state.visitedRooms.add("C_B137")
                            state.appendGm("係員の記憶を呼び起こし、2人が下層の【第137支道区】で降りたことを突き止めた！")
                        } else {
                            state.appendGm("乗降客が多すぎて特定しきれなかった。博物館・大劇場・宿屋・夕方のハンスベル再訪で3つの手掛かりを揃えれば自動的に特定できる！")
                        }
                        onUpdated()
                    }
                }
            }
            "move_C_B137" -> {
                state.currentRoomId = "C_B137"
                state.visitedRooms.add("C_B137")
                advanceS1Hours(context, state, 1)
                state.appendGm("グレートリフトで薄暗い下層・第137支道区へ降り立った。坑道脇に『ガロック万屋』の看板が灯っている。")
                onUpdated()
            }
            "s1_talk_garock" -> {
                state.setFlag("s1_garock_talked", true)
                state.appendNpc(
                    "ガロック・ロア",
                    "第137支道区・万屋店主（人間・男）",
                    "🏪",
                    "#F59E0B",
                    "「おう、今朝方その赤毛のドワーフ娘と黒髭の男ならうちの店先を通って、すぐ隣の『第136支道区』の廃墟区画へ入っていったぜ。あそこは人気がねえから気をつけな！」"
                )
                onUpdated()
            }
            "s1_track_b136" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s1_track_ruin",
                        title = "第136支道区廃墟の足跡追跡＆①隠し扉探索",
                        skillKind = CheckSkillKind.SEARCH_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10,
                        description = "足跡追跡(目標10)と①隠し扉の発見(目標8)をまとめて行います。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    if (!res.overallSuccess) advanceS1Hours(context, state, 1)
                    state.currentRoomId = "R01"
                    state.visitedRooms.addAll(listOf("R01", "R02"))
                    state.unlockedDoors.add("e_137_r1")
                    state.discoveredSecrets.add("R01")
                    state.appendGm(
                        if (res.overallSuccess) "廃墟の埃に残された2人分の真新しい靴跡を辿り、崩れた壁の裏に巧妙に偽装された【①隠し扉】を一発で発見した！地下へと続く魔動機文明期の石階段が現れる。"
                        else "瓦礫に足跡が紛れて1時間ほど手間取ったものの、壁面の不自然な擦れ跡から【①隠し扉】を発見！地下遺跡への階段を見つけた。"
                    )
                    onUpdated()
                }
            }

            // -------------------- シナリオ①：第136支道区地下遺跡＆②4連スイッチパズル --------------------
            "move_R02" -> {
                state.currentRoomId = "R02"
                state.visitedRooms.addAll(listOf("R02", "R03_07", "R04_08"))
                state.appendGm(
                    "【② 4連スイッチ制御室】\n" +
                        "〈マギランプ〉の光が魔動機文明の金属壁を照らし出す。正面の壁には左から【4・3・2・1】と番号が刻まれた4本のレバーが並び（初期状態はすべて下↓）、左右にそれぞれ扉付きの回廊が伸びている。\n" +
                        "現在スイッチ: ${formatSwitchBar(state)}"
                )
                onUpdated()
            }
            "s1_appraise_switches" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s1_switch_lore",
                        title = "②4連スイッチの魔動機配線解析（見識／構造解析）",
                        skillKind = CheckSkillKind.LORE_SAGE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    if (res.overallSuccess) {
                        state.setFlag("s1_sw_appraised", true)
                        state.appendGm(
                            "✨ 【配線構造を完全看破！】\n" +
                                "・スイッチ[1]と[2]が同じ向き ⇒ ③左通路の極冷ガス罠が作動\n" +
                                "・スイッチ[2]と[3]が同じ向き ⇒ ④右通路の毒ガス罠が作動\n" +
                                "・スイッチ[1]と[3]が同じ向き ⇒ ⑤左扉の魔法罠が作動\n" +
                                "・スイッチ[2]と[4]が同じ向き ⇒ ⑥右扉の魔法罠が作動\n" +
                                "つまり4つすべてを同時にOFFにはできないが、『左ルート安全配置 [4:↓ 3:↑ 2:↑ 1:↓]』と『右ルート安全配置 [4:↑ 3:↑ 2:↓ 1:↓]』を順番に切り替えれば、罠を一切踏まずに左右両方の奥ボタン（⑦・⑧）を押しに行ける！（スイッチ操作画面にワンタップ安全プリセットが追加されました）"
                        )
                    } else {
                        state.appendGm("配線の全貌は読み切れなかったが、レバーの向きを互い違いに変えることで左右の罠の通電ランプが切り替わることは分かった。")
                    }
                    onUpdated()
                }
            }
            "s1_toggle_switch_dialog" -> showSwitchPuzzleDialog(context, state, onUpdated)

            "move_R03_07" -> {
                val coldOn = isTrap3ColdOn(state)
                val doorTrapOn = isTrap5LeftDoorOn(state)
                if (!coldOn && !doorTrapOn) {
                    state.currentRoomId = "R03_07"
                    state.visitedRooms.add("R03_07")
                    state.unlockedDoors.add("e_r2_left")
                    state.appendGm("✨ スイッチ配線の通り③極冷ガス噴出孔も⑤左扉の魔法罠も完全に沈黙している！安全に⑤左扉を抜けて最奥の【⑦左の赤いボタン】の前へ到達した。")
                    onUpdated()
                } else {
                    if (coldOn) {
                        onRequestCheck(
                            ActionCheckSpec(
                                checkId = "s1_trap3_cold",
                                title = "③左通路・極冷ガス罠！（生命抵抗力 目標10）",
                                skillKind = CheckSkillKind.VIT_RESIST,
                                mode = CheckExecutionMode.PARTY_INDIVIDUAL_SAVE,
                                targetDc = 10
                            )
                        ) { res ->
                            state.appendSystem(res.formatChipText())
                            res.outcomes.filter { !it.isSuccess }.forEach { o ->
                                party.firstOrNull { it.id == o.charId }?.let { pc ->
                                    val dmg = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 2
                                    ScenarioPartyHelper.applyDamageToPc(state, pc, dmg, isPhysical = false)
                                    state.appendSystem("❄️ ${pc.characterName} は極冷ガスを浴びて水・氷魔法ダメージ $dmg 点を受けた！")
                                }
                            }
                            state.currentRoomId = "R03_07"
                            state.visitedRooms.add("R03_07")
                            state.unlockedDoors.add("e_r2_left")
                            if (doorTrapOn) {
                                state.appendGm("⑤左扉の魔法放電罠（スイッチ1=3でON）の痺れを押し切って扉を開け、⑦左の赤いボタンの前へ進んだ。")
                            }
                            onUpdated()
                        }
                    } else {
                        val dc = if (state.flag("s1_door5_failed")) 12 else 10
                        onRequestCheck(
                            ActionCheckSpec(
                                checkId = "s1_trap5_disarm",
                                title = "⑤左扉の魔法罠解除（解除判定 目標$dc）",
                                skillKind = CheckSkillKind.DISARM_INDOOR,
                                mode = CheckExecutionMode.REPRESENTATIVE,
                                targetDc = dc
                            )
                        ) { res ->
                            state.appendSystem(res.formatChipText())
                            if (!res.overallSuccess) {
                                state.setFlag("s1_door5_failed", true)
                                party.firstOrNull()?.let { pc ->
                                    ScenarioPartyHelper.applyDamageToPc(state, pc, 5, isPhysical = false)
                                }
                                state.appendSystem("⚡ 魔法罠が放電！（次回目標値12へ上昇）強行突破して奥へ進む。")
                            }
                            state.currentRoomId = "R03_07"
                            state.visitedRooms.add("R03_07")
                            state.unlockedDoors.add("e_r2_left")
                            onUpdated()
                        }
                    }
                }
            }

            "s1_press_btn7" -> {
                state.setFlag("s1_btn7_pressed", true)
                state.clearedRooms.add("R03_07")
                state.currentRoomId = "R02"
                if (state.flag("s1_btn8_pressed")) {
                    state.visitedRooms.add("R09_10")
                    state.unlockedDoors.add("e_r2_r9")
                }
                state.appendGm(
                    "🔴 【⑦左の赤いボタン】を押し込むと重々しい駆動音が響いた！" +
                        if (state.flag("s1_btn8_pressed")) "左右両方のロックが外れ、②制御室正面に【⑨中央隠し扉】が開いた！"
                        else "②制御室へ戻った。次はスイッチを切り替えて右回廊の【⑧右の赤いボタン】を押しに行こう。"
                )
                onUpdated()
            }

            "move_R04_08" -> {
                val poisonOn = isTrap4PoisonOn(state)
                val doorTrapOn = isTrap6RightDoorOn(state)
                if (!poisonOn && !doorTrapOn) {
                    state.currentRoomId = "R04_08"
                    state.visitedRooms.add("R04_08")
                    state.unlockedDoors.add("e_r2_right")
                    state.appendGm("✨ スイッチ配線の通り④毒ガス噴出孔も⑥右扉の魔法罠も完全にOFFになっている！安全に⑥右扉を抜けて最奥の【⑧右の赤いボタン】へ到達した。")
                    onUpdated()
                } else {
                    if (poisonOn) {
                        onRequestCheck(
                            ActionCheckSpec(
                                checkId = "s1_trap4_poison",
                                title = "④右通路・毒ガス罠！（生命抵抗力 目標10）",
                                skillKind = CheckSkillKind.VIT_RESIST,
                                mode = CheckExecutionMode.PARTY_INDIVIDUAL_SAVE,
                                targetDc = 10
                            )
                        ) { res ->
                            state.appendSystem(res.formatChipText())
                            res.outcomes.filter { !it.isSuccess }.forEach { o ->
                                party.firstOrNull { it.id == o.charId }?.let { pc ->
                                    val dmg = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 2
                                    ScenarioPartyHelper.applyDamageToPc(state, pc, dmg, isPhysical = false)
                                    state.appendSystem("☠️ ${pc.characterName} は毒ガスを浴びて毒魔法ダメージ $dmg 点を受けた！")
                                }
                            }
                            state.currentRoomId = "R04_08"
                            state.visitedRooms.add("R04_08")
                            state.unlockedDoors.add("e_r2_right")
                            onUpdated()
                        }
                    } else {
                        val dc = if (state.flag("s1_door6_failed")) 12 else 10
                        onRequestCheck(
                            ActionCheckSpec(
                                checkId = "s1_trap6_disarm",
                                title = "⑥右扉の魔法罠解除（解除判定 目標$dc）",
                                skillKind = CheckSkillKind.DISARM_INDOOR,
                                mode = CheckExecutionMode.REPRESENTATIVE,
                                targetDc = dc
                            )
                        ) { res ->
                            state.appendSystem(res.formatChipText())
                            if (!res.overallSuccess) {
                                state.setFlag("s1_door6_failed", true)
                                party.firstOrNull()?.let { pc ->
                                    ScenarioPartyHelper.applyDamageToPc(state, pc, 5, isPhysical = false)
                                }
                                state.appendSystem("⚡ 魔法罠が放電！（次回目標値12へ上昇）強行突破して奥へ進む。")
                            }
                            state.currentRoomId = "R04_08"
                            state.visitedRooms.add("R04_08")
                            state.unlockedDoors.add("e_r2_right")
                            onUpdated()
                        }
                    }
                }
            }

            "s1_press_btn8" -> {
                state.setFlag("s1_btn8_pressed", true)
                state.clearedRooms.add("R04_08")
                state.currentRoomId = "R02"
                if (state.flag("s1_btn7_pressed")) {
                    state.visitedRooms.add("R09_10")
                    state.unlockedDoors.add("e_r2_r9")
                }
                state.appendGm(
                    "🔴 【⑧右の赤いボタン】を押し込んだ！" +
                        if (state.flag("s1_btn7_pressed")) "左右両方の赤ボタンが作動し、②制御室正面の壁がスライドして【⑨中央隠し扉】と【⑩書き付けの扉】が現れた！"
                        else "②制御室へ戻った。残る左回廊の【⑦左の赤いボタン】も押しに行こう。"
                )
                onUpdated()
            }

            "move_R09_10" -> {
                state.currentRoomId = "R09_10"
                state.visitedRooms.addAll(listOf("R09_10", "R13_15"))
                state.clearedRooms.add("R02")
                // ⑩を抜けると②のスイッチが初期状態(全↓)にリセットされる（Book p.83）
                for (i in 1..4) state.setCount("cyk1_sw_$i", 0)
                state.appendGm(
                    "【⑨隠し扉 → ⑩書き付けのある扉】\n" +
                        "隠し通路の先の扉には魔動機文明語で『警備機暴走などの緊急時は左右の待避所へ避難せよ。待避所に人がいる間、番人は保護ドームで凍結停止する』と記されている。扉を抜けると背後の②スイッチが初期位置へリセットされた。"
                )
                onUpdated()
            }

            "move_R13_15" -> {
                state.currentRoomId = "R13_15"
                state.visitedRooms.addAll(listOf("R13_15", "R11", "R12"))
                state.appendGm(
                    "【⑬ 番人の広間】\n" +
                        "広間中央に警備魔動機【ビバルク】が直立しているが、現在は半透明の保護ドームに覆われて完全に静止している！東側の【⑫待避所】の扉に真新しい南京錠が外側から掛けられているということは……中に誰かが閉じ込められているため保護ドームが作動し続けているのだ！"
                )
                onUpdated()
            }

            "s1_check_r11" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s1_r11_search",
                        title = "⑪故障した待避所の探索（目標値10）",
                        skillKind = CheckSkillKind.SEARCH_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s1_r11_checked", true)
                    state.clearedRooms.add("R11")
                    state.appendGm(
                        if (res.overallSuccess) "⑪は人感センサーが故障した旧待避所で、床にはムトゥルが最初にこちらを覗いて舌打ちしたような足跡が残っていた。本命は反対側の【⑫南京錠の待避所】だ！"
                        else "⑪の待避所は無人で作動ランプも切れている。東側の【⑫南京錠の待避所】を調べよう。"
                    )
                    onUpdated()
                }
            }

            "s1_open_r12_padlock" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s1_r12_unlock",
                        title = "⑫待避所の南京錠開錠（解除判定 目標12）",
                        skillKind = CheckSkillKind.DISARM_INDOOR,
                        mode = CheckExecutionMode.REPRESENTATIVE,
                        targetDc = 12,
                        description = "失敗した場合でも扉の鉄板（防護点8／HP10）を武器で叩き壊して開けられます。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.currentRoomId = "R12"
                    state.visitedRooms.add("R12")
                    state.unlockedDoors.add("e_r13_r12")
                    if (res.overallSuccess) {
                        state.appendGm("カチャリと南京錠を鮮やかに開錠！扉を開けると、待避所の床で赤毛のドワーフ娘【バリス・ノス】が衰弱してうずくまっていた！")
                    } else {
                        state.appendGm("南京錠は手強かったが、前衛が扉の鉄板（防護点8／HP10）を力ずくで打ち破ってこじ開けた！中には赤毛のドワーフ娘【バリス・ノス】が倒れている！")
                    }
                    onUpdated()
                }
            }

            "s1_rescue_baris" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s1_baris_med",
                        title = "バリスの容態診断（病気知識判定 目標8）",
                        skillKind = CheckSkillKind.DISEASE_LORE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 8
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("cyk1_baris_rescued", true)
                    state.clearedRooms.add("R12")
                    state.appendNpc(
                        "バリス・ノス",
                        "ネルゴ門下の見習い魔術師（ドワーフ・女・55歳 / HP5・MP0）",
                        "👧",
                        "#F87171",
                        "「うぅ……お水、ありがとうございます……！ネルゴ先生が助けを！？博物館で出会った『ムトゥル』って男に遺跡調査へ誘われたのに、私が待避所に入った途端に外から南京錠を掛けられて……！私がここに閉じ込められている間は⑬の番人魔動機が停止していたから、奴はその隙に奥の⑯宝物庫から何かを盗んで逃げたんです！」"
                    )
                    state.appendGm("💡 公式ギミック確認：今バリスと一緒に⑫待避所から全員で外へ出ると、保護ドームが消滅して⑬の番人魔動機【ビバルク】が起動する！準備を整えてから突入しよう。")
                    onUpdated()
                }
            }

            "s1_leave_r12_trigger_bivalk" -> {
                state.currentRoomId = "R13_15"
                val partySize = party.size
                val bivalkShards = when {
                    partySize <= 3 -> 0
                    partySize == 4 -> 1
                    else -> 4
                }
                state.setCount("s1_bivalk_shards_used", bivalkShards)
                state.appendGm(
                    "全員が⑫待避所から⑬広間へ足を踏み出した瞬間――シュンッ！と保護ドームが消滅し、警備魔動機【ビバルク】の単眼が紅く点灯！電撃警棒（ショックバトン）を構えて襲いかかってきた！（パーティ${partySize}人編成：〈剣のかけら〉${bivalkShards}個強化）"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "cyk1_battle_bivalk",
                        title = "第136支道区遺跡⑬：番人魔動機ビバルク戦",
                        monsters = listOf("mon_cyk_bivalk" to 1),
                        leaderSwordShards = bivalkShards
                    )
                )
            }

            "s1_take_catalog" -> {
                state.setFlag("s1_catalog_taken", true)
                ScenarioPartyHelper.grantItem(context, "cyk1_treasury_catalog", "魔動機文明の宝物庫目録（買取500G）", "gear", "貴重品", 500, 1)
                state.appendGm("⑭飾り棚から魔動機文明語で記された金属板の『宝物庫目録』を回収した！バリスによれば、ハンスベル支部長に提出すれば500Gで買い取ってもらえる上、ムトゥルが何を盗み出したかも正確に突き止められるという。")
                onUpdated()
            }

            "move_R16" -> {
                state.currentRoomId = "R16"
                state.visitedRooms.add("R16")
                state.unlockedDoors.add("e_r15_r16")
                state.appendGm(
                    "【⑯ 宝物庫】\n" +
                        "バリスが魔動機文明語の解除紋を読み上げて⑮豪華な扉を開くと、奥の宝物庫の中央台座だけぽっかり空になっていた（ムトゥルが何か大型の機関を持ち去った跡だ）。だが周囲の棚にはまだ魔動部品と〈剣のかけら〉が残されている！"
                )
                onUpdated()
            }

            "s1_loot_treasury" -> {
                state.setFlag("s1_treasury_looted", true)
                state.clearedRooms.add("R16")
                val usedShards = state.count("s1_bivalk_shards_used", 1)
                val remainShards = (4 - usedShards).coerceAtLeast(0)
                var totalLootGold = 0
                val rollLines = mutableListOf<String>()
                for (pc in party) {
                    val r = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                    val (itemName, price) = when {
                        r <= 6 -> "鉄" to 20
                        r <= 8 -> "粗悪な魔動部品" to 100
                        r <= 11 -> "魔動部品" to 300
                        else -> "希少な魔動部品" to 900
                    }
                    totalLootGold += price
                    rollLines.add("・${pc.characterName}: 2d6=[$r] ⇒ 〈$itemName〉（${price}G）")
                }
                state.setCount("s1_loot_total_gold", totalLootGold)
                if (remainShards > 0) {
                    ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "貴重品", 0, remainShards)
                }
                state.appendGm(
                    "🎲 【⑯宝物庫・公式2d6発見物表ロール結果】\n" +
                        rollLines.joinToString("\n") +
                        "\n（発見物合計: ${totalLootGold}G分 ／ 追加〈剣のかけら〉×${remainShards}個［⑬ビバルク分と合わせて計4個］を獲得！）"
                )
                onUpdated()
            }

            "s1_complete_return" -> {
                state.isCompleted = true
                val hrs = state.count("cyk1_elapsed_hours", 0)
                val onTime = hrs <= 168
                val baseRewardPerPc = if (onTime) 1000 else 500
                val catalogShare = if (state.flag("s1_catalog_taken")) (500 / party.size.coerceAtLeast(1)) else 0
                val lootShare = state.count("s1_loot_total_gold", 0) / party.size.coerceAtLeast(1)
                // ギルド特別融資を受けていた場合はここで無利子2,000G返済を自動精算可能（手元がマイナスにならない範囲で返済し残額表示）
                val totalPerPcGold = baseRewardPerPc + catalogShare + lootShare
                val honorGain = (1..4).sumOf { Random.nextInt(1, 7) } // 剣のかけら4個＝4d6名誉点
                ScenarioPartyHelper.awardPartyGoldAndExp(
                    context,
                    perPcGold = totalPerPcGold,
                    perPcExp = 1040, // 基本1,000 + ビバルクLv4×10 = 1,040 EXP
                    perPcHonor = honorGain,
                    reason = "『ガザトオリコに消える』達成報酬（依頼${baseRewardPerPc}G＋目録/発見物換金）"
                )
                state.appendNpc(
                    "ハンスベル・ラフィン",
                    "“星座の心臓”支部長",
                    "⚖️",
                    "#38BDF8",
                    "「よくぞバリス嬢を無事に連れ戻してくれた！〈通話のピアス〉でネルゴ殿にも報告し、依頼報酬（1人${baseRewardPerPc}G）は当支部が即座に立て替え払いしよう。『宝物庫目録』も500Gで買い取らせてもらう……むっ、この目録から欠けている品は、高熱を発する試作『魔動エンジン』だと！？……諸君、引き続き緊急の依頼（シナリオ②『サイレックオードを飛ぶ』）を頼めないか！」"
                )
                state.appendSystem(
                    "🏆 『ガザトオリコに消える』完全クリア！\n" +
                        "各PC獲得：+${totalPerPcGold}G ／ 経験点 +1,040点 ／ 名誉点 +${honorGain}点（剣のかけら4個＝4d6）"
                )
                onUpdated()
            }

            // -------------------- シナリオ②：『サイレックオードを飛ぶ』 --------------------
            "s2_gather_star" -> {
                val curStar = state.currentRoomId
                val starJa = STAR_NAMES[curStar] ?: curStar
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s2_gather_$curStar",
                        title = "【$starJa】でのムトゥル追跡・聞き込み判定",
                        skillKind = CheckSkillKind.GATHER_INFO,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    val clue = when (curStar) {
                        "S_GAZATO" -> "中央ケーブル駅の記録：ムトゥルは初日12:00頃に【トーポール】行きゴンドラへ乗車。その後ガザトオリコ駅へ戻った記録はない（つまり空路滑空で別の星へ降りている！）。"
                        "S_TOPOLE" -> "天頂星トーポール星長コベアの証言：『背中に熱気を帯びた大荷物を背負った黒髭男なら、13:00頃にグライドフェザーで【テルメアルノ】方面へ滑空していったぞ！』"
                        "S_TERME" -> "テルメアルノの住民証言：『初日14:00前に一度トリネス方面へ降りた後、16:00前に背格好が少し大柄になった男が同じ熱い荷物を背負って【ステアラ】方面へ飛んでいった！2日目昼過ぎ（13:00〜14:00頃）にも再びここを通ってトリネスへ抜ける算段らしい！』"
                        "S_STEARA" -> "氷雪の星ステアラの証言：『初日16:00〜17:00頃に男が通った場所だけ雪が不自然に溶けていたわ！【ルーベル】方面へ降りていったけど、2日目のお昼（12:00頃）にもう一度ステアラを通過する空路便を予約していたわよ！』"
                        "S_RUBEL" -> "別荘星ルーベルの警備員：『初日17:00から翌朝06:00まで外れで野宿した形跡（雪解け跡）がある！2日目06:00に【カーリーヴェリ】へ降り、さらに同日11:00頃にも再びルーベルを経由してステアラへ戻る往復ルートを使っているぞ！』"
                        "S_KALIWELI" -> "カーリーヴェリ案内人ギルドの証言：『下層ニブルヤートに2日目06:00頃と10:00頃に立ち寄り、濃霧の【ヨーレンヘイム】方面と行き来して追跡を撒こうとしていた！』"
                        "S_GOKUMOKU" -> "ゴクモーク五鋼鍛冶の職人：『2日目08:00頃に【ヨーレンヘイム】から飛んできてすぐ折り返していったぞ！背中の箱から魔動機エンジンの高熱が漏れていた！』"
                        "S_JOREN" -> "“悪霊の石”ヨーレンヘイムの探検家クークレ：『ヒッヒ、2日目07:00と09:00に霧の中を横切って追跡者を撒いておったわい！ただしここに1時間以上留まると瘴気でMPを削られるから早々に離れよ！』"
                        "S_TRINES" -> "トリネス「空遊ギルド」＆悪党照会ランデルの情報：『初日14:00にここで最初の潜入役から別個体の【レッサーオーガ】へ荷物が引き継がれた！奴は2日目14:00にここトリネスへ戻り、15:00にサピンガ1体、3日目06:00にフーグルマンサー1体と合流してゲングンテクルへ高飛びする計画だ！』"
                        "S_JARKROCK" -> "監獄星ジャークロックの看守：『ここには立ち寄っていないが、上空のテルメアルノ〜トリネス空路を飛ぶ影が見えたぞ。なお監獄星からはライダーギルド送迎便は呼べないのでゴンドラか自前の翼を使え。』"
                        else -> "外縁空域に飛行蛮族サピンガの哨戒影が見える。"
                    }
                    state.appendGm("📌 【$starJa 調査報告】\n$clue")
                    advanceS2ChaseHours(context, state, 1, movedToNewStar = false)
                    onUpdated()
                }
            }

            "s2_use_flame_bath" -> {
                if (!ScenarioPartyHelper.payPartyGold(context, 100, "ゴクモーク湯処〈焔風呂〉入浴")) {
                    Toast.makeText(context, "所持金が100Gに足りません", Toast.LENGTH_SHORT).show()
                    return
                }
                state.setFlag("s2_flame_bath_used", true)
                party.forEach { pc ->
                    val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                    state.pcStatuses[pc.id] = cur.copy(currentHp = cur.maxHp, currentMp = cur.maxMp)
                }
                advanceS2ChaseHours(context, state, 1, movedToNewStar = false)
                state.appendNpc(
                    "ガンザン・ファイアスプリング",
                    "湯処〈焔風呂〉主人",
                    "♨️",
                    "#F97316",
                    "「ガハハ！マナタイト鉱泉で沸かした〈焔風呂〉で芯まで温まっていけ！（パーティ全員のHP・MPが全回復！）」"
                )
                onUpdated()
            }

            "s2_buy_steara_specialty" -> {
                if (!ScenarioPartyHelper.payPartyGold(context, 150, "ステアラ特産〈氷結トラウトスモーク〉＆〈ポケットヒーター〉購入")) {
                    Toast.makeText(context, "所持金が150Gに足りません", Toast.LENGTH_SHORT).show()
                    return
                }
                state.setFlag("s2_steara_gear_bought", true)
                ScenarioPartyHelper.grantItem(context, "cyk_itm_frozen_trout_smoke", "氷結トラウトスモーク", "gear", "食事", 50, 1)
                ScenarioPartyHelper.grantItem(context, "cyk_itm_pocket_heater", "ポケットヒーター", "gear", "消耗品", 100, 1)
                state.appendSystem("❄️ 〈氷結トラウトスモーク〉×1（50G）と◆〈ポケットヒーター〉×1（100G）を入手しました！（上部🎒サポートメニューからいつでも使用可）")
                onUpdated()
            }

            "s2_gondola_return" -> {
                val curStar = state.currentRoomId
                val line = GONDOLA_LINES.firstOrNull { it.starId == curStar } ?: return
                val absH = getChaseAbsHour(state)
                val h = absH % 24
                if (h !in 6..19) {
                    Toast.makeText(context, "復路ゴンドラは20:00〜05:00の間運休中です（翌朝まで待機を選択してください）", Toast.LENGTH_SHORT).show()
                    return
                }
                val waitKey = "S_GAZATO_FROM_$curStar"
                val waitCnt = if (state.getFlagString("s2_wait_target") == waitKey) state.count("s2_wait_cnt", 0) else 0
                val autoDepart = h in setOf(6, 17, 19) || (h == 16 && waitCnt >= 2) || waitCnt >= 2
                val reqRoll = if (autoDepart) 1 else if (waitCnt == 1) line.minRoll2nd else line.minRoll1st
                val d = Random.nextInt(1, 7)
                if (d >= reqRoll) {
                    state.setFlagString("s2_wait_target", "")
                    state.setCount("s2_wait_cnt", 0)
                    state.currentRoomId = "S_GAZATO"
                    state.appendSystem(
                        if (autoDepart) "🚡 定刻復路ゴンドラが発車！ガザトオリコ中央ケーブル駅へ到着しました（+1時間）。"
                        else "🚡 復路ゴンドラ発車判定: 1d6=[$d] ≥ 目標$reqRoll → すぐ発車！ガザトオリコ中央駅へ到着（+1時間）。"
                    )
                    advanceS2ChaseHours(context, state, 1, movedToNewStar = true)
                } else {
                    state.setFlagString("s2_wait_target", waitKey)
                    state.setCount("s2_wait_cnt", waitCnt + 1)
                    state.appendSystem("⏳ 復路ゴンドラ待機判定: 1d6=[$d] < 目標$reqRoll → 便が来ず駅で1時間待機しました（次の時間の同路線は発車確率が大幅アップ、3回目は自動発車！）。")
                    advanceS2ChaseHours(context, state, 1, movedToNewStar = false)
                }
                onUpdated()
            }

            "s2_rider_taxi_dialog" -> {
                val curStar = state.currentRoomId
                val destinations = listOf("S_GAZATO", "S_TOPOLE", "S_RUBEL", "S_STEARA", "S_TERME", "S_GOKUMOKU", "S_KALIWELI", "S_TRINES", "S_JARKROCK")
                    .filter { it != curStar }
                val labels = destinations.map { dst ->
                    val hops = shortestFlightHops(curStar, dst)
                    val totalCost = hops * 50 * party.size.coerceAtLeast(1)
                    "🦅 【${STAR_NAMES[dst]}】へ送迎（最短${hops}区間・所要${hops}時間 ／ 合計 ${totalCost}G［1人${hops * 50}G］）"
                }.toTypedArray()
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🦅",
                    title = "ライダーギルド空路送迎契約（05:00〜20:00）",
                    subtitle = "現在地：${STAR_NAMES[curStar]} ｜ パーティ${party.size}名（最短区間数×50G×人数で確実に目的地へ飛行送迎）",
                    items = labels
                ) { idx ->
                    val dst = destinations[idx]
                    val hops = shortestFlightHops(curStar, dst)
                    val totalCost = hops * 50 * party.size.coerceAtLeast(1)
                    if (!ScenarioPartyHelper.payPartyGold(context, totalCost, "ライダーギルド送迎便（→${STAR_NAMES[dst]}）")) {
                        Toast.makeText(context, "パーティ所持金が不足しています（必要:${totalCost}G）", Toast.LENGTH_LONG).show()
                        return@show
                    }
                    state.setFlagString("s2_wait_target", "")
                    state.setCount("s2_wait_cnt", 0)
                    state.currentRoomId = dst
                    state.appendSystem("🦅 ライダーギルドの送迎騎獣で【${STAR_NAMES[dst]}】へ飛行移動しました！（-${totalCost}G ／ +${hops}時間）")
                    advanceS2ChaseHours(context, state, hops, movedToNewStar = true)
                    onUpdated()
                }
            }

            "s2_wait_time" -> {
                val absH = getChaseAbsHour(state)
                val h = absH % 24
                val waitHrs = if (h >= 20) (24 - h + 5) else if (h < 5) (5 - h) else 1
                if (waitHrs >= 3) {
                    party.forEach { pc ->
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        state.pcStatuses[pc.id] = cur.copy(currentHp = cur.maxHp, currentMp = cur.maxMp)
                    }
                    state.appendSystem("🌙 宿・休憩所で翌朝05:00まで仮眠を取り、全員のHP・MPが全回復しました（+${waitHrs}時間）。")
                } else {
                    state.appendSystem("⏳ 現在地で1時間待機しました。")
                }
                advanceS2ChaseHours(context, state, waitHrs, movedToNewStar = false)
                onUpdated()
            }

            "s2_finale_battle" -> {
                val absH = getChaseAbsHour(state)
                val partySize = party.size
                val shards = when {
                    partySize <= 3 -> 0
                    partySize == 4 -> 1
                    else -> 4
                }
                state.setCount("s2_finale_shards_used", shards)
                val (monsters, tierCode, desc) = when {
                    absH < 39 -> Triple(
                        listOf("mon_蛮族_lv4_レッサーオーガ" to 1),
                        1,
                        "2日目15:00より前に捕捉成功！合流前のムトゥル（正体：レッサーオーガ）単体との決戦だ！（早期捕捉ボーナス+100EXP対象）"
                    )
                    absH < 54 -> Triple(
                        listOf("mon_蛮族_lv4_レッサーオーガ" to 1, "mon_cyk_sapinga" to 1),
                        2,
                        "ムトゥルがドワーフ変装を脱ぎ捨ててレッサーオーガの正体を現し、護衛の飛行蛮族サピンガ1体と共に襲いかかる！（中期捕捉ボーナス+50EXP対象）"
                    )
                    else -> Triple(
                        listOf("mon_蛮族_lv4_レッサーオーガ" to 1, "mon_cyk_sapinga" to 1, "mon_蛮族_lv3_フーグルマンサー" to 1),
                        3,
                        "3日目06:00の回収部隊が到着！レッサーオーガ、サピンガ、フーグルマンサーの3体を相手に試作『魔動エンジン』を奪い返せ！"
                    )
                }
                state.setCount("s2_finale_tier", tierCode)
                state.appendGm("⚔️ 【クライマックス決戦】\n$desc（パーティ${partySize}人：ボス〈剣のかけら〉${shards}個強化）")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "cyk2_battle_mutul_finale",
                        title = "試作『魔動エンジン』奪還決戦！",
                        monsters = monsters,
                        leaderSwordShards = shards
                    )
                )
            }

            // -------------------- シナリオ③：シナリオソース全4篇（Book pp.104-107） --------------------
            "s3_back_menu" -> {
                ScenarioPartyHelper.dismissCyrekodeCody(context)
                ScenarioPartyHelper.dismissCyrekodeRoger(context)
                state.setFlagString("cyk3_active_ep", "")
                onUpdated()
            }

            "s3_start_ep1" -> {
                state.setFlagString("cyk3_active_ep", "ep1")
                state.setFlag("s3_ep1_investigated", false)
                state.currentRoomId = "S_STEARA"
                state.appendGm("【シナリオソース①：『氷の乙女傷害事件』（ステアラ／Book p.104）】")
                state.appendNpc(
                    "カール・デッケン",
                    "ステアラ保養所〈朝の静寂荘〉主人（人間・男・42歳）",
                    "❄️",
                    "#93C5FD",
                    "「助けてくれ冒険者さん！うちの娘シェイラ（16歳）をモデルに彫刻家のロヴィコが『氷の乙女』像を彫っていたんだが、昨夜アトリエでロヴィコが襲われて腕が凍りつき、氷像も粉々に砕かれていたんだ！犯人を突き止めて娘とロヴィコを守ってくれ！」"
                )
                onUpdated()
            }
            "s3_ep1_check" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s3_ep1_investigate",
                        title = "〈朝の静寂荘〉アトリエ＆霜の森境界の現場検証",
                        skillKind = CheckSkillKind.SEARCH_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s3_ep1_investigated", true)
                    state.appendNpc(
                        "シェイラ・デッケン",
                        "〈朝の静寂荘〉看板娘（人間・女・16歳）",
                        "❄️",
                        "#BAE6FD",
                        "「ロヴィコさんは私を庇って蛇の髪の女に噛まれたんです……！霜の森ピアティの方へ逃げていく影を見ました！」"
                    )
                    if (res.overallSuccess) {
                        ScenarioPartyHelper.grantItem(context, "cyk_itm_pocket_heater", "ポケットヒーター", "gear", "消耗品", 100, 1)
                        ScenarioPartyHelper.grantItem(context, "cyk_itm_frozen_trout_smoke", "氷結トラウトスモーク", "gear", "食事", 50, 1)
                        state.appendGm("現場の氷片からコールドメデューサの『氷結化の牙』の魔力を特定！カールから防寒対策として◆〈ポケットヒーター〉×1と〈氷結トラウトスモーク〉×1が支給された。")
                    }
                    onUpdated()
                }
            }
            "s3_ep1_battle" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "cyk3_battle_ep1",
                        title = "『氷の乙女傷害事件』：霜の森のコールドメデューサ戦",
                        monsters = listOf("mon_cyk_cold_medusa" to 1),
                        leaderSwordShards = 3
                    )
                )
            }

            "s3_start_ep2" -> {
                state.setFlagString("cyk3_active_ep", "ep2")
                state.setFlag("s3_ep2_quartz_solved", false)
                state.currentRoomId = "S_KALIWELI"
                ScenarioPartyHelper.recruitCyrekodeCody(context)
                state.appendGm("【シナリオソース②：『時告ぐる水晶と迷宮案内人』（カーリーヴェリ／Book p.105）】\n🤝 見習い迷宮案内人フェロー【コディ】（リカント・男・16歳）がパーティに同行加入しました！")
                state.appendNpc(
                    "コディ",
                    "カーリーヴェリ案内人ギルド見習い（リカント・男・16歳）",
                    "🏮",
                    "#34D399",
                    "「よろしくね！〈カーリーヴェリの大迷宮〉の未踏区画にある時限隔壁は、この〈カーリーヴェリクォーツ〉が琥珀色から群青色に変わる刻限だけロックが外れるんだ。一緒に行こう！」"
                )
                onUpdated()
            }
            "s3_ep2_quartz_check" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s3_ep2_quartz",
                        title = "〈カーリーヴェリクォーツ〉色彩照合＆時限隔壁解除（コディ支援+2）",
                        skillKind = CheckSkillKind.LORE_SAGE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11,
                        extraFlatBonus = 2
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s3_ep2_quartz_solved", true)
                    state.appendGm("クォーツが群青色に煌めいた瞬間、古代隔壁が開門！奥の水晶鉱脈で、魔動機ビバルクを再起動させてクォーツを乱獲しようとしていたフーグル盗掘団と鉢合わせた！")
                    onUpdated()
                }
            }
            "s3_ep2_battle" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "cyk3_battle_ep2",
                        title = "『時告ぐる水晶と迷宮案内人』：大迷宮鉱脈防衛戦",
                        monsters = listOf("mon_cyk_bivalk" to 1, "mon_蛮族_lv2_フーグル" to 2),
                        leaderSwordShards = 3
                    )
                )
            }

            "s3_start_ep3" -> {
                val labels = arrayOf(
                    "🎲 真相をランダムに決定する（GMおまかせ）",
                    "🅰 真相A：高空適応した『適空種』甲虫＆突進鳥の純粋な脱走事故",
                    "🅱 真相B：外縁の飛行蛮族サピンガ斥候による研究所破壊工作",
                    "🅲 真相C：研究記録（〈六花のクリップ〉綴じ）流出を恐れた隠蔽騒動と暴走個体"
                )
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🔬",
                    title = "第3話『逃げた実験体』真相ルート選択（Book p.106）",
                    subtitle = "公式シナリオソース記載の複数真相案から今回の展開を選択できます。",
                    items = labels
                ) { idx ->
                    val branch = if (idx == 0) Random.nextInt(1, 4) else idx
                    state.setCount("s3_ep3_branch", branch)
                    state.setFlagString("cyk3_active_ep", "ep3")
                    state.setFlag("s3_ep3_tracked", false)
                    state.currentRoomId = "S_TERME"
                    state.appendGm("【シナリオソース③：『逃げた実験体』（テルメアルノ／Book p.106）】")
                    state.appendNpc(
                        "トンプソン",
                        "スタントン生物研究所・助手（人間・男・17歳）",
                        "🔬",
                        "#60A5FA",
                        "「た、大変なんです！所長に内緒で観察していた高空実験体のケージが開いて、テルメアルノの立体街路へ逃げ出してしまいました！騒ぎが大きくなる前に捕獲・鎮圧を手伝ってください！」"
                    )
                    onUpdated()
                }
            }
            "s3_ep3_track" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s3_ep3_track",
                        title = "テルメアルノ立体街路での実験体追跡（目標12）",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 12
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s3_ep3_tracked", true)
                    when (state.count("s3_ep3_branch", 1)) {
                        1 -> state.appendGm("【真相判明：適空種の脱走】ケージを食い破ったのは、高空環境に適応して凶暴化したキャプチャービートルとラッシュペッカーの群れだ！岩塊を抱えて頭上から襲いかかってくる！")
                        2 -> state.appendGm("【真相判明：サピンガの工作】ケージの錠前は外側から刃物で切られていた！実験体騒ぎに乗じてレアマナタイト標本を狙う飛行蛮族サピンガ部隊が潜入している！")
                        else -> {
                            ScenarioPartyHelper.grantItem(context, "cyk_itm_rikka_clip", "六花のクリップ", "gear", "冒険道具", 100, 1)
                            state.appendGm("【真相判明：焼却隠蔽と暴走】焼け焦げた実験炉の中から、◆〈六花のクリップ〉に守られて燃え残った機密観察日誌を発見！違法飼育の露見を恐れた研究員が証拠を焼こうとして実験体キャプチャービートルを暴走させたのだ！")
                        }
                    }
                    onUpdated()
                }
            }
            "s3_ep3_battle" -> {
                val monsters = when (state.count("s3_ep3_branch", 1)) {
                    1 -> listOf("mon_cyk_capture_beetle" to 1, "mon_cyk_rush_pecker" to 2)
                    2 -> listOf("mon_cyk_irasapinga" to 1, "mon_cyk_sapinga" to 2)
                    else -> listOf("mon_cyk_capture_beetle" to 1, "mon_cyk_bivalk" to 1)
                }
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "cyk3_battle_ep3",
                        title = "『逃げた実験体』：テルメアルノ鎮圧戦",
                        monsters = monsters,
                        leaderSwordShards = 4
                    )
                )
            }

            "s3_start_ep4" -> {
                state.setFlagString("cyk3_active_ep", "ep4")
                state.setFlag("s3_ep4_part1_done", false)
                state.currentRoomId = "S_TRINES"
                ScenarioPartyHelper.recruitCyrekodeRoger(context)
                state.appendGm("【シナリオソース④：『白銀の来訪者』（トリネス〜ステアラ高空／Book p.107）】\n🤝 空遊ギルドの若き空遊人フェロー【ロジャー】（人間・男・17歳）がパーティに同行加入しました！")
                state.appendNpc(
                    "ロジャー",
                    "トリネス「空遊ギルド」構成員（人間・男・17歳）",
                    "🪽",
                    "#38BDF8",
                    "「最近ステアラとトリネスの間の白銀雲に『目に見えない何かが飛んでいて騎獣が襲われる』って警報が出てるんだ。俺のキャルモで先導するぜ、まずは雲間の正体を暴きに行こう！」"
                )
                onUpdated()
            }
            "s3_ep4_part1_sense" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "s3_ep4_ghost_sense",
                        title = "【前編】平時透明の奇襲者［○姿なき暗殺者］警戒（目標18・ロジャー気流読み+2）",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 18,
                        extraFlatBonus = 2
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    if (res.overallSuccess) {
                        state.appendGm("✨ 雲の僅かな揺らぎを見破り、完全透明化していた魔法生物【ゴーストカーテン】の不意打ちを阻止した！最初の閃光（バーストライト2d+10）に注意して撃破せよ！")
                    } else {
                        party.forEach { pc -> ScenarioPartyHelper.applyDamageToPc(state, pc, 6, isPhysical = false) }
                        state.appendGm("💥 完全に透明化した魔法生物【ゴーストカーテン】の不意打ちを受け、先制の閃光で全員が6点の衝撃を浴びた！発光して姿を現したゴーストカーテンを迎え撃て！")
                    }
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "cyk3_battle_ep4_part1",
                            title = "『白銀の来訪者・前編』：透明魔法生物ゴーストカーテン戦",
                            monsters = listOf("mon_cyk_ghost_curtain" to 1),
                            leaderSwordShards = 3
                        )
                    )
                }
            }
            "s3_ep4_part2_battle" -> {
                state.currentRoomId = "S_GENGUN"
                state.appendNpc(
                    "ロジャー",
                    "空遊ギルド構成員（同行フェロー）",
                    "🪽",
                    "#38BDF8",
                    "「雲の上から巨大な影が降りてくるぞ！ゴーストカーテンを縄張りから追い立てていた本命――青紫の飛竜【スカイワイバーン】とイラサピンガだ！衝撃のブレスに気をつけろ！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "cyk3_battle_ep4_part2",
                        title = "『白銀の来訪者・後編』：白銀空域スカイワイバーン決戦",
                        monsters = listOf("mon_cyk_sky_wyvern" to 1, "mon_cyk_irasapinga" to 1),
                        leaderSwordShards = 5
                    )
                )
            }

            // -------------------- シナリオ②の動的ID（ゴンドラ・滑空・上昇飛行） --------------------
            else -> {
                when {
                    choice.id.startsWith("s2_gondola_S_") -> {
                        val dst = choice.id.removePrefix("s2_gondola_")
                        val line = GONDOLA_LINES.firstOrNull { it.starId == dst } ?: return
                        val absH = getChaseAbsHour(state)
                        val h = absH % 24
                        if (h !in 5..18) {
                            Toast.makeText(context, "往路ゴンドラは19:00〜04:00の間運休中です（翌朝まで待機を選択してください）", Toast.LENGTH_SHORT).show()
                            return
                        }
                        val waitCnt = if (state.getFlagString("s2_wait_target") == dst) state.count("s2_wait_cnt", 0) else 0
                        val autoDepart = h in setOf(5, 16, 18) || waitCnt >= 2
                        val reqRoll = if (autoDepart) 1 else if (waitCnt == 1) line.minRoll2nd else line.minRoll1st
                        val d = Random.nextInt(1, 7)
                        if (d >= reqRoll) {
                            state.setFlagString("s2_wait_target", "")
                            state.setCount("s2_wait_cnt", 0)
                            state.currentRoomId = dst
                            state.appendSystem(
                                if (autoDepart) "🚡 定刻ゴンドラが発車！【${line.starName}】へ到着しました（+1時間・無料）。"
                                else "🚡 ゴンドラ発車判定: 1d6=[$d] ≥ 目標$reqRoll → 即時発車！【${line.starName}】へ到着（+1時間・無料）。"
                            )
                            advanceS2ChaseHours(context, state, 1, movedToNewStar = true)
                        } else {
                            state.setFlagString("s2_wait_target", dst)
                            state.setCount("s2_wait_cnt", waitCnt + 1)
                            state.appendSystem("⏳ ゴンドラ待機判定: 1d6=[$d] < 目標$reqRoll → 満員／便待ちで1時間待機しました（同路線の次回発車判定が緩和、3回目は自動発車！）。")
                            advanceS2ChaseHours(context, state, 1, movedToNewStar = false)
                        }
                        onUpdated()
                    }

                    choice.id.startsWith("s2_glide_") -> {
                        val dst = choice.id.removePrefix("s2_glide_")
                        val dstJa = STAR_NAMES[dst] ?: dst
                        val mountCode = state.count("cyk_mount_code", 0)
                        if (mountCode == 0) {
                            val totalCost = 50 * party.size.coerceAtLeast(1)
                            if (!ScenarioPartyHelper.payPartyGold(context, totalCost, "グライドフェザー1回滑空レンタル（→$dstJa）")) {
                                Toast.makeText(context, "グライドフェザー1回レンタル費用（${totalCost}G）が不足しています", Toast.LENGTH_LONG).show()
                                return
                            }
                            state.appendSystem("🪂 グライドフェザー（1回レンタル計${totalCost}G・［○初心者でも安全］）で【$dstJa】へ滑空移動しました！（+1時間）")
                        } else {
                            state.appendSystem("🪂 【${currentMountTag(state)}】で【$dstJa】へ空路滑空しました！（+1時間）")
                        }
                        state.setFlagString("s2_wait_target", "")
                        state.setCount("s2_wait_cnt", 0)
                        state.currentRoomId = dst
                        advanceS2ChaseHours(context, state, 1, movedToNewStar = true)
                        onUpdated()
                    }

                    choice.id.startsWith("s2_flyup_") -> {
                        val dst = choice.id.removePrefix("s2_flyup_")
                        val dstJa = STAR_NAMES[dst] ?: dst
                        state.setFlagString("s2_wait_target", "")
                        state.setCount("s2_wait_cnt", 0)
                        state.currentRoomId = dst
                        state.appendSystem("🪽 【${currentMountTag(state)}】の推進翼で高度差を登り、【$dstJa】へ飛行移動しました！（+1時間）")
                        advanceS2ChaseHours(context, state, 1, movedToNewStar = true)
                        onUpdated()
                    }
                }
            }
        }
    }

    // =========================================================================
    // 9. 戦闘終了コールバック
    // =========================================================================

    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedLvSum: Int
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        if (!victory) {
            state.appendGm("パーティは一時撤退し、態勢を立て直した。準備を整えてから再び挑むことができる。")
            return
        }

        when (battleId) {
            "cyk1_battle_bivalk" -> {
                state.setFlag("s1_bivalk_defeated", true)
                state.clearedRooms.add("R13_15")
                state.visitedRooms.add("R16")
                state.appendGm(
                    "⚡ 警備魔動機ビバルクは機能停止した！（ショックバトンは非致死警備兵装だったため古代施設の自爆等も起きず安全に制圧完了！）\n" +
                        "広間奥の【⑭飾り棚】に魔動機文明語の『目録』が光り、さらに奥には【⑮豪華な扉（→⑯宝物庫）】が控えている。"
                )
            }

            "cyk2_battle_mutul_finale" -> {
                state.isCompleted = true
                state.clearedRooms.add(state.currentRoomId)
                val tier = state.count("s2_finale_tier", 2)
                val bonusExp = when (tier) {
                    1 -> 100
                    2 -> 50
                    else -> 0
                }
                val monsterExp = defeatedLvSum.coerceAtLeast(4) * 10
                val totalExp = 1000 + bonusExp + monsterExp
                val usedShards = state.count("s2_finale_shards_used", 1)
                val remainShards = (4 - usedShards).coerceAtLeast(0)
                if (remainShards > 0) {
                    ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "貴重品", 0, remainShards)
                }
                val honorGain = (1..4).sumOf { Random.nextInt(1, 7) }
                ScenarioPartyHelper.awardPartyGoldAndExp(
                    context,
                    perPcGold = 1000,
                    perPcExp = totalExp,
                    perPcHonor = honorGain,
                    reason = "『サイレックオードを飛ぶ』試作魔動エンジン奪還報酬"
                )
                state.appendNpc(
                    "ハンスベル・ラフィン",
                    "“心臓にして頭脳”（“星座の心臓”支部長）",
                    "⚖️",
                    "#38BDF8",
                    "「見事だ！オーバーヒート寸前だった試作『魔動エンジン』を無傷で奪還し、ゲングンテクルへの流出も食い止めてくれた！約束の報酬（1人1,000G）を受け取ってくれ。君たちはもう立派な星座の町の英雄だ！」"
                )
                state.appendSystem(
                    "🏆 『サイレックオードを飛ぶ』完全クリア！\n" +
                        "各PC獲得：+1,000G ／ 経験点 +${totalExp}点（基本1,000＋早期捕捉ボーナス${bonusExp}＋魔物討伐${monsterExp}） ／ 名誉点 +${honorGain}点（剣のかけら計4個）"
                )
            }

            "cyk3_battle_ep1" -> {
                state.setFlag("cyk3_ep1_clear", true)
                state.setFlagString("cyk3_active_ep", "")
                state.clearedRooms.add("S_STEARA")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1500, 1060, 20, "『氷の乙女傷害事件』解決報酬")
                state.appendNpc(
                    "カール・デッケン",
                    "〈朝の静寂荘〉主人",
                    "❄️",
                    "#93C5FD",
                    "「ありがとう！コールドメデューサの呪いが解け、ロヴィコの腕もシェイラの笑顔も戻ったよ！（各PC +1,500G / +1,060EXP / 名誉+20点）」"
                )
                checkAllShortStoriesCompleted(state)
            }

            "cyk3_battle_ep2" -> {
                state.setFlag("cyk3_ep2_clear", true)
                state.setFlagString("cyk3_active_ep", "")
                state.clearedRooms.add("S_KALIWELI")
                ScenarioPartyHelper.dismissCyrekodeCody(context)
                ScenarioPartyHelper.grantItem(context, "cyk_itm_kaliweli_quartz", "カーリーヴェリクォーツ", "gear", "特産品", 100, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1600, 1080, 20, "『時告ぐる水晶と迷宮案内人』解決報酬")
                state.appendNpc(
                    "コディ",
                    "見習い迷宮案内人",
                    "🏮",
                    "#34D399",
                    "「やったあ！鉱脈を守り抜いたおかげで一人前の案内人に一歩近づけたよ！お礼に一番綺麗な〈カーリーヴェリクォーツ〉を贈るね！（各PC +1,600G / +1,080EXP / 名誉+20点）」"
                )
                checkAllShortStoriesCompleted(state)
            }

            "cyk3_battle_ep3" -> {
                state.setFlag("cyk3_ep3_clear", true)
                state.setFlagString("cyk3_active_ep", "")
                state.clearedRooms.add("S_TERME")
                ScenarioPartyHelper.grantItem(context, "cyk_itm_wind_feather", "風読みの羽", "gear", "消耗品", 100, 2)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000, 1150, 25, "『逃げた実験体』解決報酬")
                state.appendNpc(
                    "トンプソン",
                    "スタントン生物研究所・助手",
                    "🔬",
                    "#60A5FA",
                    "「助かりました……！街に被害が出る前に収めていただいたお礼に、研究所保管の◆〈風読みの羽〉×2と謝礼をお受け取りください！（各PC +2,000G / +1,150EXP / 名誉+25点）」"
                )
                checkAllShortStoriesCompleted(state)
            }

            "cyk3_battle_ep4_part1" -> {
                state.setFlag("s3_ep4_part1_done", true)
                state.appendGm("ゴーストカーテンを撃破した！透明な布が光を失って舞い落ちる……だが上空の白銀雲が激しく渦巻き、真の脅威が姿を現そうとしている！（後編へ続く）")
            }

            "cyk3_battle_ep4_part2" -> {
                state.setFlag("cyk3_ep4_clear", true)
                state.setFlagString("cyk3_active_ep", "")
                state.clearedRooms.add("S_GENGUN")
                ScenarioPartyHelper.dismissCyrekodeRoger(context)
                ScenarioPartyHelper.grantItem(context, "cyk_itm_relief_wings", "安心の翼", "accessory", "背中", 500, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 3200, 1500, 35, "『白銀の来訪者』完全解決報酬")
                state.appendNpc(
                    "ロジャー",
                    "空遊ギルド構成員",
                    "🪽",
                    "#38BDF8",
                    "「すげえや、あのスカイワイバーンを空中で仕留めちまうなんて！空遊ギルドのレイナード長も大喜びだぜ！（各PC +3,200G / +1,500EXP / 名誉+35点 ＋〈安心の翼〉×1）」"
                )
                checkAllShortStoriesCompleted(state)
            }
        }
    }

    private fun checkAllShortStoriesCompleted(state: ScenarioRuntimeState) {
        if (listOf("cyk3_ep1_clear", "cyk3_ep2_clear", "cyk3_ep3_clear", "cyk3_ep4_clear").all { state.flag(it) }) {
            state.isCompleted = true
            state.appendSystem("🏆 『星座の町サイレックオード』公式シナリオソース全4篇をすべて完全制覇しました！")
        }
    }

    // =========================================================================
    // 10. サイレックオード・ライダーギルド 飛行騎獣レンタル＆購入ダイアログ（Book p.112 公式価格完全準拠）
    // =========================================================================

    fun showFlyingMountRentalDialog(
        ctx: Context,
        onRented: ((Int, String) -> Unit)? = null
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val leader = party.firstOrNull()
        if (leader == null) {
            Toast.makeText(ctx, "パーティにキャラクターがいません", Toast.LENGTH_SHORT).show()
            return
        }

        data class FlyingMountOffer(
            val code: Int,
            val mountId: String,
            val name: String,
            val lvRange: String,
            val rentPrice: Int,
            val buyPrice: Int,
            val note: String
        )

        val offers = listOf(
            FlyingMountOffer(
                1, "mount_cyk_glide_feather", "グライドフェザー", "適正Lv0（魔動機・技能不要）", 50, 2000,
                "［○初心者でも安全］1回きり滑空レンタル50G（契約スフィア非発行・上昇不可・移動ー/15飛行）"
            ),
            FlyingMountOffer(
                2, "mount_cyk_calmo", "キャルモ", "適正Lv1〜3（動物）", 200, 3000,
                "［○飛行］騎手と騎獣の近接命中・回避+1（移動5/15飛行・爪攻撃・炎弱点+3）"
            ),
            FlyingMountOffer(
                3, "mount_cyk_glide_wing", "グライドウィング", "適正Lv0〜2（魔動機）", 400, 4000,
                "［○飛行／○初心者でも安全］双方向飛行可・非ライダーはLv0（○飛行なし）で搭乗可（移動ー/20飛行）"
            ),
            FlyingMountOffer(
                4, "mount_cyk_sky_wyvern", "スカイワイバーン", "適正Lv6〜8（幻獣・2部位）", 2500, 25000,
                "［●胴体:○飛翔／●頭部:►衝撃のブレス(2d+6衝撃＋転倒)］（移動9/30飛行・部位再生の秘薬1,000G）"
            )
        )

        val items = offers.flatMap { o ->
            listOf(
                "🎫 レンタル：【${o.name}】 ${o.rentPrice}G（${o.lvRange} ｜ ${o.note}）",
                "💰 購入所有：【${o.name}】 ${o.buyPrice}G（代表PCの契約騎獣に設定）"
            )
        }.toMutableList()
        items.add("🪶 ◆〈風読みの羽〉を100Gで購入（3時間・天候予測＆飛行騎乗判定+1）")

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🪽",
            title = "サイレックオード・ライダーギルド飛行騎獣案内（p.112）",
            subtitle = "統括長“飛べる酒樽”グノッグ・ケースン公認。代表PC（${leader.characterName}：所持金${leader.money}G / ライダーLv${leader.skillLevel("lvRid")}）に設定します。",
            items = items.toTypedArray()
        ) { pickIdx ->
            if (pickIdx == offers.size * 2) {
                if (!ScenarioPartyHelper.payPartyGold(ctx, 100, "◆〈風読みの羽〉購入")) {
                    Toast.makeText(ctx, "所持金が100Gに足りません", Toast.LENGTH_SHORT).show()
                    return@show
                }
                ScenarioPartyHelper.grantItem(ctx, "cyk_itm_wind_feather", "風読みの羽", "gear", "消耗品", 100, 1)
                Toast.makeText(ctx, "🪶 ◆〈風読みの羽〉×1 を購入しました！", Toast.LENGTH_SHORT).show()
                return@show
            }
            val offer = offers[pickIdx / 2]
            val isBuy = (pickIdx % 2 == 1)
            val cost = if (isBuy) offer.buyPrice else offer.rentPrice
            if (leader.money < cost) {
                Toast.makeText(ctx, "${leader.characterName} の所持金が不足しています（必要:${cost}G / 所持:${leader.money}G）", Toast.LENGTH_LONG).show()
                return@show
            }
            val ts = CharacterRepository.nowTimestamp()
            val updated = leader.withAppendedAssetLog(
                timestamp = ts,
                source = "自動/ショップ購入",
                moneyDelta = -cost,
                reason = "飛行騎獣【${offer.name}】${if (isBuy) "購入" else "レンタル"}",
                newMoney = leader.money - cost
            ).copy(
                mountConfig = leader.mountConfig.copy(
                    enabled = true,
                    mountId = offer.mountId,
                    customName = offer.name,
                    contractType = if (isBuy) "owned" else "rental"
                )
            )
            CharacterRepository.upsert(ctx, updated)
            PresetRepository.onCharacterSaved(ctx, updated)
            Toast.makeText(ctx, "🪽 【${offer.name}】を${if (isBuy) "購入契約" else "レンタル"}し、${leader.characterName} の騎獣に設定しました！", Toast.LENGTH_LONG).show()
            onRented?.invoke(offer.code, offer.name)
        }
    }
}
