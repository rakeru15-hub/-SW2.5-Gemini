package com.example.sw25floating.scenario

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.character.FellowGenerator
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import kotlin.random.Random

/**
 * 『ソード・ワールド2.5 サプリメント 魔導の学府ユーシズ』完全準拠エンジン (v2.0)
 *
 * - 第1部：全13学科・6色リボン（1年白/2年赤/3年黄/4年緑/5年青/6年紫・“白飛び”）・部活動（強化指定部4/一般部5/野良部3）
 * - 第1部（pp.46-48, 56-63）：学園ランダム表全7表ジェネレータ ＆ 簡易シナリオ作成テンプレート（報酬目安表・休憩効果表連動）
 * - 第1部（pp.49-50）：選択ルール「授業判定」全6科目（2回振り高い方採用、6ゾロ=達成値+5、基準値>=目標値ならEXP0、合格時(達成値-目標値)×10 EXP、魔法力学演習Ⅰ失敗時補習費2d×50G）
 * - 第2部 シナリオ①（pp.64-75）：『知られざる天地使いの野望』（“マーテルの坩堝”全13エリア・二重底毒ガス罠・暗号紙片A/B・大水槽5桁ダイヤルパズル「1,6,6,5,8」＆排水連動・天地人3鍵・開幕【天相：降雷】ガーゴイル・落雷誘導＆〈マーテルのジオグラフ〉・ククロアHP5以下気絶＆生死判定による生け捕り1,000G/死亡700G分岐）
 * - 第2部 シナリオ②（pp.76-88）：『自由の名の下に』（背景3種［生徒会信奉者はイェルダよりマナリサイクリスタル無償貸与］・抽象時間経過＆4日目差分・地下霊廟/操霊学科/神聖学科/噂表DC5〜11/購買部試作品モニター3割引購入・ジャック合流＆〈バンジョウの炎珠〉・非殺傷“魔技戦”＆ラーリス聖印看破・第三棟地下ジン“フリーダム”グレイソン［剣のかけら×5］戦＆“大無頼”バンジョウ復活演出）
 * - 第2部 シナリオソース全4篇（pp.89-92）：①『紫キノコ採集隊』②『暴走魔動機は花園へ（5×5水辺誘導）』③『赤いアマガエル』④『夢見る甘い木の実（20R収穫防衛）』
 */
object YushizAcademyEngine {

    const val SCENARIO_YSZ1_ID = "yushiz_s1_martel_crucible"
    const val SCENARIO_YSZ2_ID = "yushiz_s2_in_name_of_freedom"
    const val SCENARIO_YSZ3_ID = "yushiz_s3_academy_sources"

    // 旧IDからの後方互換サポート
    const val LEGACY_YSZ1_ID = "yushiz_s1_unknown_heritage"
    const val LEGACY_YSZ2_ID = "yushiz_s2_white_black_heritage"

    fun isYushizScenario(id: String): Boolean =
        id in setOf(SCENARIO_YSZ1_ID, SCENARIO_YSZ2_ID, SCENARIO_YSZ3_ID, LEGACY_YSZ1_ID, LEGACY_YSZ2_ID)

    private fun isScenario1(id: String): Boolean = id == SCENARIO_YSZ1_ID || id == LEGACY_YSZ1_ID
    private fun isScenario2(id: String): Boolean = id == SCENARIO_YSZ2_ID || id == LEGACY_YSZ2_ID

    val THIRTEEN_DEPARTMENTS = listOf(
        "真語魔法学科", "操霊魔法学科", "妖精魔法学科", "魔動機術学科", "神聖魔法学科",
        "森羅魔法学科", "賦術学科", "呪歌学科", "騎芸学科", "練技学科",
        "召異魔法学科", "鼓咆学科", "相域学科"
    )

    val RIBBON_GRADES = listOf(
        1 to "白リボン（1年生）",
        2 to "赤リボン（2年生）",
        3 to "黄リボン（3年生）",
        4 to "緑リボン（4年生）",
        5 to "青リボン（5年生）",
        6 to "紫リボン（6年生）"
    )

    val ACADEMY_CLUBS = listOf(
        "強化指定部：呪歌劇部「うつろひ」（花・月・雪・星・宙・虹6組）",
        "強化指定部：魔動戦術競技部「ジゴ・マギテカ」",
        "強化指定部：総合魔導研究部「愚者の魂」",
        "強化指定部：異文化・国際交流部「ウィーアー・ザ・ラクシア」",
        "一般部：魔草園芸部",
        "一般部：創作魔導料理研究会",
        "一般部：天体・星辰観測部",
        "一般部：古書・絶版魔導書研究会",
        "一般部：ボトルドール愛好会",
        "野良部：深夜のグルメ探訪団",
        "野良部：マナ不思議調査団",
        "野良部：無所属（帰宅・自由研究派）"
    )

    // =========================================================================
    // 1. 選択ルール「授業判定」公式全6授業定義（Book pp.49-50）
    // =========================================================================
    data class OfficialClassLectureSpec(
        val id: String,
        val categoryBadge: String, // "必修" | "選択"
        val title: String,
        val targetDc: Int,
        val formulaDesc: String,
        val remedialFeeOnFail: Boolean = false,
        val summary: String
    )

    val OFFICIAL_SIX_CLASSES = listOf(
        OfficialClassLectureSpec(
            "cls_control_basic", "必修", "魔法制御基礎", 10,
            "魔法使い系技能Lv＋知力B（※非魔法系は戦士4技能/軍師/天地使いLv＋知力Bで代替可）",
            remedialFeeOnFail = false,
            summary = "マナの基礎制御と安全な詠唱姿勢を学ぶ1年次必修講義。"
        ),
        OfficialClassLectureSpec(
            "cls_resist_output", "必修", "魔法抵抗・出力実習", 11,
            "魔法使い系技能Lv＋精神力B または 精神抵抗力（※非魔法系6技能＋精神力B代替可）",
            remedialFeeOnFail = false,
            summary = "魔力出力の安定化と対魔抵抗を鍛える実践必修科目。"
        ),
        OfficialClassLectureSpec(
            "cls_guidance_1", "選択", "魔法誘導演習Ⅰ", 12,
            "魔法使い系技能Lv＋器用度B（またはシューター/フェンサーLv＋器用度B）",
            remedialFeeOnFail = false,
            summary = "動く標的へ正確に魔法射線を通す誘導実技演習。"
        ),
        OfficialClassLectureSpec(
            "cls_dynamics_1", "選択", "魔法力学演習Ⅰ", 13,
            "魔法使い系技能Lv＋知力B（※失敗時は実験機材破損の補習費 2d×50G 発生！）",
            remedialFeeOnFail = true,
            summary = "高負荷マナ変換装置を用いる上級演習。失敗すると機材弁償の補習費（2d×50G）が生じる。"
        ),
        OfficialClassLectureSpec(
            "cls_pharmacy_1", "選択", "薬品学Ⅰ", 11,
            "レンジャー / アルケミスト / セージ技能Lv＋知力B",
            remedialFeeOnFail = false,
            summary = "魔香草・ポーション類の調合原理と効能を学ぶ人気選択科目。"
        ),
        OfficialClassLectureSpec(
            "cls_monster_lore_1", "選択", "魔物学Ⅰ", 12,
            "セージ / ライダー技能Lv＋知力B",
            remedialFeeOnFail = false,
            summary = "コロロポッカの森や遺跡に棲む魔法生物・蛮族の弱点と生態を体系的に学ぶ講義。"
        )
    )

    // =========================================================================
    // 2. 各シナリオ専用ダンジョン／キャンパスフロアマップ定義
    // =========================================================================
    // シナリオ①：“マーテルの坩堝”全13エリアマップ（Book pp.64-75）
    val MARTEL_CRUCIBLE_SPEC = DungeonFloorSpec(
        floorId = "yushiz_s1_martel_map",
        title = "シナリオ①『知られざる天地使いの野望』：“マーテルの坩堝”全13エリア",
        rooms = listOf(
            DungeonRoomNode("M_ACADEMY", "学園", "相域学科・ニコロ研究室", 110, 860, "🎓"),
            DungeonRoomNode("M01", "①", "①転移の間（入口・暗闇）", 250, 860, "🌀", isDarkZone = true),
            DungeonRoomNode("M02", "②", "②分岐前室", 250, 680, "🕯", isDarkZone = true),
            DungeonRoomNode("M03", "③", "③護衛詰所（荒くれ者6人）", 100, 680, "🍺", isDarkZone = true),
            DungeonRoomNode("M04", "④", "④マーテルの書斎（二重底）", 410, 680, "📚", isDarkZone = true),
            DungeonRoomNode("M05", "⑤", "⑤中央石回廊", 250, 510, "🏛", isDarkZone = true),
            DungeonRoomNode("M06", "⑥", "⑥倉庫（長櫃・誘雷短剣）", 430, 510, "📦", isDarkZone = true),
            DungeonRoomNode("M07", "⑦", "⑦大水槽の間（5桁ダイヤル）", 250, 340, "🌊", isDarkZone = true),
            DungeonRoomNode("M08", "⑧", "⑧北のプール（天の鍵）", 100, 210, "💧", isDarkZone = true),
            DungeonRoomNode("M09", "⑨", "⑨南のプール（地・人の鍵）", 100, 430, "🧱", isDarkZone = true),
            DungeonRoomNode("M10", "⑩", "⑩魔神像の間（降雷ガーゴイル）", 480, 340, "🗿", isDarkZone = true),
            DungeonRoomNode("M11", "⑪", "⑪伝承の間（試作ジオグラフ）", 660, 220, "🧭", isDarkZone = true),
            DungeonRoomNode("M12", "⑫", "⑫落雷回廊＆隠し扉", 680, 450, "⚡", isDarkZone = true),
            DungeonRoomNode("M13", "⑬", "⑬最深部・坩堝の祭壇（ククロア）", 880, 340, "🔥", isDarkZone = true)
        ),
        edges = listOf(
            DungeonDoorEdge("m0", "M_ACADEMY", "M01", "転移盤"),
            DungeonDoorEdge("m1", "M01", "M02", "北通路"),
            DungeonDoorEdge("m2", "M02", "M03", "西扉"),
            DungeonDoorEdge("m3", "M02", "M04", "東扉"),
            DungeonDoorEdge("m4", "M02", "M05", "中央路"),
            DungeonDoorEdge("m5", "M05", "M06", "倉庫扉"),
            DungeonDoorEdge("m6", "M05", "M07", "大水槽門"),
            DungeonDoorEdge("m7", "M07", "M08", "北水路"),
            DungeonDoorEdge("m8", "M07", "M09", "南水路"),
            DungeonDoorEdge("m9", "M07", "M10", "天地人封印扉", DoorLockKind.MAGIC_LOCK),
            DungeonDoorEdge("m10", "M10", "M11", "北東伝承路"),
            DungeonDoorEdge("m11", "M10", "M12", "落雷回廊"),
            DungeonDoorEdge("m12", "M11", "M12", "連絡路"),
            DungeonDoorEdge("m13", "M12", "M13", "最深部扉", DoorLockKind.HIDDEN_DOOR)
        )
    )

    // シナリオ②：『自由の名の下に』学園捜査＆第三棟地下マップ（Book pp.76-88）
    val FREEDOM_CAMPUS_SPEC = DungeonFloorSpec(
        floorId = "yushiz_s2_freedom_map",
        title = "シナリオ②『自由の名の下に』：『七色のマナ』捜査網＆第三棟地下研究室",
        rooms = listOf(
            DungeonRoomNode("F_SWEEPER", "支部", "〈マギスイーパー〉＆生徒会室", 220, 780, "📜"),
            DungeonRoomNode("F_MAUSOLEUM", "3-A", "地下霊廟（バンジョウの棺）", 120, 500, "⚰️", isDarkZone = true),
            DungeonRoomNode("F_CONJURER", "3-B", "操霊魔法学科（ジェノ教授）", 360, 520, "💀"),
            DungeonRoomNode("F_DIVINE", "3-C", "神聖魔法学科（クロン教授）", 580, 520, "⛪"),
            DungeonRoomNode("F_STORE", "3-E", "購買部（試作品モニター3割引）", 450, 780, "🛒"),
            DungeonRoomNode("F_BACKYARD", "校裏", "校舎裏（ジャック＆炎珠）", 740, 760, "🔥"),
            DungeonRoomNode("F_ARENA", "魔技", "魔技戦闘技場（対リック＆FC）", 780, 500, "⚔️"),
            DungeonRoomNode("F_BLDG3_B1", "地下", "第三棟地下・狂気の研究室（ジン）", 520, 200, "😈", isDarkZone = true)
        ),
        edges = listOf(
            DungeonDoorEdge("f1", "F_SWEEPER", "F_MAUSOLEUM", "霊廟階段"),
            DungeonDoorEdge("f2", "F_SWEEPER", "F_CONJURER", "学術回廊"),
            DungeonDoorEdge("f3", "F_CONJURER", "F_DIVINE", "学科連絡橋"),
            DungeonDoorEdge("f4", "F_SWEEPER", "F_STORE", "本塔購買路"),
            DungeonDoorEdge("f5", "F_STORE", "F_BACKYARD", "中庭裏路"),
            DungeonDoorEdge("f6", "F_DIVINE", "F_ARENA", "演習場通り"),
            DungeonDoorEdge("f7", "F_BACKYARD", "F_ARENA", "闘技場門"),
            DungeonDoorEdge("f8", "F_CONJURER", "F_BLDG3_B1", "第三棟地下扉", DoorLockKind.NORMAL_LOCK),
            DungeonDoorEdge("f9", "F_ARENA", "F_BLDG3_B1", "旧校舎地下道", DoorLockKind.NORMAL_LOCK)
        )
    )

    // シナリオ③：授業・ランダム表・都市5区画＆シナリオソース全4篇マップ（Book pp.8-54, 89-92）
    val YUSHIZ_CAMPUS_SPEC = DungeonFloorSpec(
        floorId = "yushiz_s3_sources_map",
        title = "ユーシズ5区画・『七色のマナ』＆コロロポッカの森シナリオソース全4篇",
        rooms = listOf(
            DungeonRoomNode("Y_ACADEMY", "学園", "魔法学園『七色のマナ』本塔", 480, 560, "🎓"),
            DungeonRoomNode("Y_CITY5", "五区", "ユーシズ5区画（東/中央/南/西/北）", 480, 830, "🏙"),
            DungeonRoomNode("Y_SRC1", "①茸", "コロロポッカ：紫キノコ群生地", 160, 260, "🍄", environment = "自然"),
            DungeonRoomNode("Y_SRC2", "②機", "ヴェイネ花園：5×5水辺誘導盤", 380, 220, "🤖", environment = "自然"),
            DungeonRoomNode("Y_SRC3", "③蛙", "南区蛙ショップ＆コロロポッカ湿地", 620, 220, "🐸", environment = "自然"),
            DungeonRoomNode("Y_SRC4", "④実", "ドゥルメリ果樹林（20R収穫防衛）", 840, 260, "🍎", environment = "自然")
        ),
        edges = listOf(
            DungeonDoorEdge("ys0", "Y_CITY5", "Y_ACADEMY", "学園前大通り"),
            DungeonDoorEdge("ys1", "Y_ACADEMY", "Y_SRC1", "北西森道"),
            DungeonDoorEdge("ys2", "Y_ACADEMY", "Y_SRC2", "郊外花園路"),
            DungeonDoorEdge("ys3", "Y_ACADEMY", "Y_SRC3", "湿地探索路"),
            DungeonDoorEdge("ys4", "Y_ACADEMY", "Y_SRC4", "果樹林道")
        )
    )

    fun floorSpecFor(scenarioId: String): DungeonFloorSpec = when {
        isScenario1(scenarioId) -> MARTEL_CRUCIBLE_SPEC
        isScenario2(scenarioId) -> FREEDOM_CAMPUS_SPEC
        else -> YUSHIZ_CAMPUS_SPEC
    }

    private fun departmentName(state: ScenarioRuntimeState): String =
        THIRTEEN_DEPARTMENTS.getOrElse(state.count("ysz_dept_idx", 0)) { "真語魔法学科" }

    private fun ribbonName(state: ScenarioRuntimeState): String {
        val grade = state.count("ysz_grade", 1).coerceIn(1, 6)
        val whiteJump = if (state.flag("ysz_white_jump")) "［白飛び］" else ""
        return RIBBON_GRADES.first { it.first == grade }.second + whiteJump
    }

    private fun clubName(state: ScenarioRuntimeState): String =
        ACADEMY_CLUBS.getOrElse(state.count("ysz_club_idx", 0)) { ACADEMY_CLUBS.first() }

    // =========================================================================
    // 3. 初期化
    // =========================================================================
    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        state.inDungeonMapMode = true
        if (state.chatHistory.isNotEmpty()) return

        when {
            isScenario1(state.scenarioId) -> {
                state.currentRoomId = "M_ACADEMY"
                state.visitedRooms.addAll(listOf("M_ACADEMY", "M01"))
                state.appendGm(
                    "【公式シナリオ①：『知られざる天地使いの野望』（ユーシズ pp.64-75 ／ 推奨Lv.3〜4）】\n" +
                        "魔法学園『七色のマナ』相域学科の講師ニコロ・ノエスラから、学園ギルド支部〈マギスイーパー〉を通じて緊急の調査依頼が舞い込んだ。"
                )
                state.appendNpc(
                    "ニコロ・ノエスラ",
                    "『七色のマナ』相域学科講師（人間・男・33歳）",
                    "🧭",
                    "#38BDF8",
                    "「伝説の天地使いマーテルが遺した地下実験場“マーテルの坩堝”への〈転移盤〉が見つかったんだが……元研究員のククロア・ロコアが資料を持ち出して潜伏してしまった。この〈転移盤〉で現地へ飛び、研究資料の回収とククロアの確保をお願いしたい！ 彼女を生け捕りにしてくれれば報酬は1人1,000G（死亡時は700G）を約束しよう」"
                )
                ScenarioPartyHelper.grantItem(context, "ysz_itm_transfer_plate", "転移盤（マーテルの坩堝）", "gear", "", 0, 1)
            }
            isScenario2(state.scenarioId) -> {
                state.currentRoomId = "F_SWEEPER"
                state.visitedRooms.addAll(listOf("F_SWEEPER", "F_MAUSOLEUM", "F_CONJURER", "F_DIVINE", "F_STORE", "F_BACKYARD", "F_ARENA"))
                state.setCount("ysz2_day", 1)
                state.setCount("ysz2_slot", 0) // 1日4枠(昼1,昼2,夜1,夜2)
                state.appendGm(
                    "【公式シナリオ②：『自由の名の下に』（ユーシズ pp.76-88 ／ 推奨Lv.4〜5）】\n" +
                        "『七色のマナ』地下霊廟に眠る伝説の卒業生――ティエンスの“大無頼”バンジョウ・クロビオスの墓所が何者かに荒らされた！ 現場には近年学内で急拡大する非公認集団『FC（フリーダム・クラブ）』の痕跡が残されていた……。"
                )
                state.appendNpc(
                    "フィン・ハンドストン",
                    "〈マギスイーパー〉支部長（人間・男・38歳）",
                    "📜",
                    "#A78BFA",
                    "「君たちに〈特別捜査証〉を発行する。まずは導入背景（一般冒険者／一般学生／生徒会の信奉者）を確認し、地下霊廟・操霊学科・神聖学科・購買部モニター・学内の噂を調査してくれ。ただし調査に日数をかけすぎると（4日目以降）、敵の準備が進んでしまうから注意しろよ！」"
                )
                ScenarioPartyHelper.grantItem(context, "ysz_itm_special_investigator_badge", "特別捜査証（マギスイーパー）", "gear", "", 0, 1)
            }
            else -> {
                state.currentRoomId = "Y_ACADEMY"
                state.visitedRooms.addAll(listOf("Y_ACADEMY", "Y_CITY5", "Y_SRC1", "Y_SRC2", "Y_SRC3", "Y_SRC4"))
                state.appendGm(
                    "【『魔導の学府ユーシズ』学園生活・授業判定・ランダム表＆シナリオソース全4篇】\n" +
                        "全13学科・6色リボンの魔法学園『七色のマナ』とユーシズ5区画、そして“魔力の森”コロロポッカを舞台に、公式ルール「授業判定（全6科目）」、全7表連動の「簡易シナリオ作成ジェネレータ」、および巻末シナリオソース全4篇を自由にプレイできます！"
                )
            }
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val dept = departmentName(state)
        val rib = ribbonName(state)
        return when {
            isScenario1(state.scenarioId) -> {
                val drained = if (state.flag("m07_drained")) "排水済" else "満水"
                val keys = listOfNotNull(
                    if (state.flag("key_ten")) "天" else null,
                    if (state.flag("key_chi")) "地" else null,
                    if (state.flag("key_jin")) "人" else null
                ).joinToString("")
                "🧭 マーテルの坩堝 ｜ 水槽:$drained ｜ 鍵:[${keys.ifBlank { "なし" }}] ｜ $dept($rib)"
            }
            isScenario2(state.scenarioId) -> {
                val day = state.count("ysz2_day", 1)
                val slotName = when (state.count("ysz2_slot", 0) % 4) {
                    0 -> "昼前半"; 1 -> "昼後半"; 2 -> "夜前半"; else -> "夜後半"
                }
                val bg = when (state.count("ysz2_bg", 0)) {
                    1 -> "一般冒険者"; 2 -> "一般学生"; 3 -> "生徒会信奉者"; else -> "背景未選択"
                }
                "🕊 ${day}日目($slotName) ｜ 背景:$bg ｜ $dept($rib)"
            }
            else -> {
                val credits = state.count("ysz_class_credits", 0)
                "🎓 $dept ／ $rib ｜ 単位:$credits ｜ ソース達成:${state.count("ysz_src_cleared", 0)}/4"
            }
        }
    }

    // =========================================================================
    // 4. 選択肢構築
    // =========================================================================
    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()

        when {
            isScenario1(state.scenarioId) -> buildScenario1Choices(state, out)
            isScenario2(state.scenarioId) -> buildScenario2Choices(state, out)
            else -> buildScenario3AndAcademyChoices(state, out)
        }

        // どのシナリオからでも学園機能（授業判定・ボトルドール・特別魔法行使学・ランダム表）にアクセス可能
        out.add(ScenarioChoiceOption("ysz_common_academy_menu", "🎓", "『七色のマナ』学園メニュー（授業判定6科目／学科・リボン・部活／ランダム表7種）", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("ysz_bottle_school", "🧪", "〈ボトルドール〉工房（Lv1〜4盤面）＆『七色のマナ』特別魔法行使学（秘伝3種）", accentStyle = "sub"))
        if (state.isCompleted) {
            out.add(ScenarioChoiceOption("ysz_reset", "🔄", "このシナリオを最初からプレイする", accentStyle = "sub"))
        }
        out.add(ScenarioChoiceOption("ysz_return_map", "🗺", "ラクシア世界地図（ユーシズ魔導公国）へ戻る", accentStyle = "primary"))
        return out
    }

    private fun buildScenario1Choices(state: ScenarioRuntimeState, out: MutableList<ScenarioChoiceOption>) {
        if (state.isCompleted) return
        when (state.currentRoomId) {
            "M_ACADEMY" -> {
                out.add(ScenarioChoiceOption("m_warp_in", "🌀", "〈転移盤〉を起動して地下遺跡“マーテルの坩堝”①転移の間へ飛ぶ", accentStyle = "move"))
            }
            "M01" -> {
                if (!state.flag("m01_lit")) {
                    out.add(ScenarioChoiceOption("m01_light", "🔦", "暗闇対策：たいまつ点火／魔法【ライト】／ランタンで視界を確保する", accentStyle = "primary"))
                }
                out.add(ScenarioChoiceOption("move_M02", "🚶", "北通路を進み［②分岐前室］へ移動する", accentStyle = "move"))
            }
            "M02" -> {
                if (!state.flag("m02_tracks")) {
                    out.add(ScenarioChoiceOption("m02_check_tracks", "👣", "床の足跡と物音を調べる（探索/足跡追跡 目標値10）", accentStyle = "check"))
                }
                out.add(ScenarioChoiceOption("move_M03", "🍺", "西扉：［③護衛詰所］へ突入する", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M04", "📚", "東扉：［④マーテルの書斎］を調べる", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M05", "🏛", "北回廊：［⑤中央石回廊］へ進む", accentStyle = "move"))
            }
            "M03" -> {
                if (!state.flag("m03_cleared")) {
                    out.add(ScenarioChoiceOption("m03_fight", "⚔️", "酒盛りの荒くれ者6人組を制圧する！（形勢不利で降伏・情報入手）", accentStyle = "combat"))
                }
                out.add(ScenarioChoiceOption("move_M02", "↩", "［②分岐前室］へ戻る", accentStyle = "move"))
            }
            "M04" -> {
                if (!state.flag("m04_searched")) {
                    out.add(ScenarioChoiceOption("m04_search_desk", "🔍", "書斎の机と本棚を探索する（探索判定 目標値11 → 二重底＆毒ガス罠）", accentStyle = "check"))
                }
                out.add(ScenarioChoiceOption("move_M02", "↩", "［②分岐前室］へ戻る", accentStyle = "move"))
            }
            "M05" -> {
                out.add(ScenarioChoiceOption("move_M06", "📦", "東側：［⑥倉庫］に入る", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M07", "🌊", "北奥：［⑦大水槽の間］へ進む", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M02", "↩", "［②分岐前室］へ戻る", accentStyle = "move"))
            }
            "M06" -> {
                if (!state.flag("m06_cleared")) {
                    out.add(ScenarioChoiceOption("m06_ambush_check", "👁", "長櫃の陰の気配を警戒しつつ倉庫を調べる（危険感知 目標値11 → 軽戦士戦）", accentStyle = "combat"))
                }
                out.add(ScenarioChoiceOption("move_M05", "↩", "［⑤中央石回廊］へ戻る", accentStyle = "move"))
            }
            "M07" -> {
                if (!state.flag("m07_drained")) {
                    out.add(ScenarioChoiceOption("m07_dial_puzzle", "🔢", "大水槽の5桁ダイヤル計算装置を操作する（紙片A『- 0,2,6,11,12』×紙片B『× 1,2,3,4,5』）", accentStyle = "primary"))
                }
                out.add(ScenarioChoiceOption("move_M08", "💧", "北水路：［⑧北のプール］を調査する（${if (state.flag("m07_drained")) "排水済" else "満水・水泳DC11"}）", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M09", "🧱", "南水路：［⑨南のプール］を調査する（プッシュウォール罠）", accentStyle = "move"))
                if (state.flag("key_ten") && state.flag("key_chi") && state.flag("key_jin")) {
                    out.add(ScenarioChoiceOption("move_M10", "🔓", "天・地・人3つの鍵で封印扉を開け［⑩魔神像の間］へ進む！", accentStyle = "primary"))
                }
                out.add(ScenarioChoiceOption("move_M05", "↩", "［⑤中央石回廊］へ戻る", accentStyle = "move"))
            }
            "M08" -> {
                if (!state.flag("key_ten")) {
                    out.add(ScenarioChoiceOption("m08_get_key", "🔑", "北のプール底を探索して〈天の鍵〉を回収する", accentStyle = "check"))
                }
                out.add(ScenarioChoiceOption("move_M07", "↩", "［⑦大水槽の間］へ戻る", accentStyle = "move"))
            }
            "M09" -> {
                if (!state.flag("key_chi")) {
                    out.add(ScenarioChoiceOption("m09_get_keys", "🔑", "南のプールの押し出し壁罠を掻い潜り〈地の鍵〉〈人の鍵〉を回収する（罠回避DC12）", accentStyle = "check"))
                }
                out.add(ScenarioChoiceOption("move_M07", "↩", "［⑦大水槽の間］へ戻る", accentStyle = "move"))
            }
            "M10" -> {
                if (!state.flag("m10_cleared")) {
                    out.add(ScenarioChoiceOption("m10_gargoyle_fight", "🗿", "開幕【天相：降雷】作動！ガーゴイル×2を迎え撃つ（撃破で〈鉄の棒剣〉入手）", accentStyle = "combat"))
                } else {
                    out.add(ScenarioChoiceOption("move_M11", "🧭", "北東：［⑪伝承の間］へ向かう", accentStyle = "move"))
                    out.add(ScenarioChoiceOption("move_M12", "⚡", "東：［⑫落雷回廊］へ進む", accentStyle = "move"))
                }
                out.add(ScenarioChoiceOption("move_M07", "↩", "［⑦大水槽の間］へ戻る", accentStyle = "move"))
            }
            "M11" -> {
                if (!state.flag("m11_geograph_got")) {
                    out.add(ScenarioChoiceOption("m11_lightning_rod", "⚡", "〈鉄の棒剣〉／★〈誘雷の投げ短剣〉で落雷を誘導し〈マーテルのジオグラフ（試作品）〉を取り出す！", accentStyle = "primary"))
                }
                out.add(ScenarioChoiceOption("move_M12", "⚡", "［⑫落雷回廊］へ移動する", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M10", "↩", "［⑩魔神像の間］へ戻る", accentStyle = "move"))
            }
            "M12" -> {
                if (!state.flag("m12_hidden_found")) {
                    out.add(ScenarioChoiceOption("m12_find_hidden", "👁", "試作ジオグラフで落雷を鎮めつつ壁面の隠し扉を探す（探索判定 目標値13）", accentStyle = "check"))
                }
                out.add(ScenarioChoiceOption("move_M13", "🔥", "［⑬最深部・坩堝の祭壇］へ突入する！", accentStyle = "move"))
                out.add(ScenarioChoiceOption("move_M11", "↩", "［⑪伝承の間］へ戻る", accentStyle = "move"))
            }
            "M13" -> {
                out.add(ScenarioChoiceOption("m13_boss_kukuroa", "🔥", "最深部決戦：ククロア・ロコア＆マグマのチープストーン×3！（HP5以下で気絶＆生死判定）", accentStyle = "combat"))
                out.add(ScenarioChoiceOption("move_M12", "↩", "［⑫落雷回廊］へ退く", accentStyle = "move"))
            }
        }
    }

    private fun buildScenario2Choices(state: ScenarioRuntimeState, out: MutableList<ScenarioChoiceOption>) {
        if (state.isCompleted) return
        if (state.count("ysz2_bg", 0) == 0) {
            out.add(ScenarioChoiceOption("s2_pick_bg", "🎖", "【導入】PCたちの立場・背景（3種：一般冒険者／一般学生／生徒会の信奉者）を選択する", accentStyle = "primary"))
            return
        }
        if (!state.flag("s2_mausoleum_done")) {
            out.add(ScenarioChoiceOption("s2_3a_mausoleum", "⚰️", "【調査3-A】地下霊廟（バンジョウの棺）を調査する［時間+1 ／ 探索DC11］", accentStyle = "check"))
        }
        if (!state.flag("s2_conjurer_done")) {
            out.add(ScenarioChoiceOption("s2_3b_conjurer", "💀", "【調査3-B】操霊魔法学科でジェノ教授に聞き込む［時間+1］", accentStyle = "primary"))
        }
        if (!state.flag("s2_divine_done")) {
            out.add(ScenarioChoiceOption("s2_3c_divine", "⛪", "【調査3-C】神聖魔法学科でクロン教授に邪教の兆候を尋ねる［時間+1］", accentStyle = "primary"))
        }
        if (!state.flag("s2_rumor_done")) {
            out.add(ScenarioChoiceOption("s2_3d_rumors", "🗣", "【調査3-D】学園内の噂表を聞き込む［時間+1 ／ 聞き込みDC 5・7・9・11段階開示］", accentStyle = "check"))
        }
        out.add(ScenarioChoiceOption("s2_3e_store_monitor", "🛒", "【調査3-E】購買部エゾビ主任：試作品モニター情報（5種）＆3割引モニター購入！", accentStyle = "sub"))

        val cluesCount = listOf("s2_mausoleum_done", "s2_conjurer_done", "s2_divine_done", "s2_rumor_done").count { state.flag(it) }
        if (cluesCount >= 2 && !state.flag("s2_jack_met")) {
            out.add(ScenarioChoiceOption("s2_meet_jack", "🔥", "【校舎裏】“大無頼”の弟子ジャック・ガーソンと合流し〈バンジョウの炎珠〉を託される", accentStyle = "primary"))
        }
        if (state.flag("s2_jack_met") && !state.flag("s2_magi_battle_done")) {
            out.add(ScenarioChoiceOption("s2_magi_battle", "⚔️", "【イベント：魔技戦】リック率いるFC学徒チームと公式“魔技戦”（非殺傷ルール）＆聖印看破！", accentStyle = "combat"))
        }
        if (state.flag("s2_magi_battle_done")) {
            if (!state.flag("s2_bldg3_door_handled")) {
                out.add(ScenarioChoiceOption("s2_bldg3_unlock", "🔓", "【第三棟地下】研究室の施錠扉を隠密開錠する（解除判定 目標値12 ／ 失敗・破壊時は敵事前バフ！）", accentStyle = "check"))
                out.add(ScenarioChoiceOption("s2_bldg3_smash", "💥", "【第三棟地下】扉を力ずくで破壊して突入する！（敵が事前バフ態勢で待ち構える）", accentStyle = "warn"))
            } else {
                out.add(ScenarioChoiceOption("s2_final_jin_battle", "😈", "【最終決戦】ジン“フリーダム”グレイソン（剣のかけら×5）＆デスソード＆ドライコープス戦！", accentStyle = "combat"))
            }
        }
    }

    private fun buildScenario3AndAcademyChoices(state: ScenarioRuntimeState, out: MutableList<ScenarioChoiceOption>) {
        out.add(ScenarioChoiceOption("src_1_mushroom", "🍄", if (state.flag("ysz_src1_done")) "✅ ソース①『紫キノコ採集隊』（クリア済・再挑戦可）" else "🍄 シナリオソース①『紫キノコ採集隊』（p.89：胞子毒＆スタンロアー戦）", accentStyle = "combat"))
        out.add(ScenarioChoiceOption("src_2_lantante", "🤖", if (state.flag("ysz_src2_done")) "✅ ソース②『暴走魔動機は花園へ』（クリア済・再挑戦可）" else "🤖 シナリオソース②『暴走魔動機は花園へ』（p.90：5×5花園盤面・水辺誘導＆ランタンテ捕獲）", accentStyle = "primary"))
        out.add(ScenarioChoiceOption("src_3_red_frog", "🐸", if (state.flag("ysz_src3_done")) "✅ ソース③『赤いアマガエル』（クリア済・再挑戦可）" else "🐸 シナリオソース③『赤いアマガエル』（p.91：蛙ショップ依頼・湿地探索＆スジル戦）", accentStyle = "check"))
        out.add(ScenarioChoiceOption("src_4_sweet_fruit", "🍎", if (state.flag("ysz_src4_done")) "✅ ソース④『夢見る甘い木の実』（クリア済・再挑戦可）" else "🍎 シナリオソース④『夢見る甘い木の実』（p.92：20R収穫防衛＆ベルブル迎撃戦）", accentStyle = "combat"))
        out.add(ScenarioChoiceOption("ysz_city_tour", "🏙", "ユーシズ魔導公国5区画（東区/中央区/南区/西区/北区）＆都市周辺ガイドを巡る", accentStyle = "sub"))
    }

    // =========================================================================
    // 5. 選択肢ハンドラ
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
        if (choice.id.startsWith("move_")) {
            val dest = choice.id.removePrefix("move_")
            state.currentRoomId = dest
            state.visitedRooms.add(dest)
            val node = floorSpecFor(state.scenarioId).rooms.firstOrNull { it.id == dest }
            state.appendGm("📍 ［${node?.name ?: dest}］へ移動した。")
            onUpdated()
            return
        }

        when (choice.id) {
            "ysz_return_map" -> onNavigateWorldMap()
            "ysz_reset" -> {
                ScenarioSaveRepository.resetState(context, state.scenarioId)
                onNavigateWorldMap()
            }
            "ysz_common_academy_menu" -> showCommonAcademyMenuDialog(context, state, onUpdated)
            "ysz_bottle_school" -> showBottleAndSchoolMenu(context, onUpdated)

            // -----------------------------------------------------------------
            // シナリオ①：『知られざる天地使いの野望』（“マーテルの坩堝”全13エリア）
            // -----------------------------------------------------------------
            "m_warp_in" -> {
                state.currentRoomId = "M01"
                state.visitedRooms.addAll(listOf("M01", "M02"))
                state.appendGm("🌀 〈転移盤〉が淡い七色の光を放ち、一行は地下遺跡“マーテルの坩堝”［①転移の間］へと転移した！ 内部は完全な暗闇に包まれ、遠くから水の流れる音と微かな雷鳴の反響が聞こえてくる。")
                onUpdated()
            }
            "m01_light" -> {
                state.setFlag("m01_lit", true)
                state.appendGm("🔦 光源（たいまつ・魔法【ライト】・ランタン）を確保し、暗闇ペナルティを解消した！")
                onUpdated()
            }
            "m02_check_tracks" -> {
                onRequestCheck(
                    ActionCheckSpec("m02_tracks", "分岐前室の足跡・物音調査", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("m02_tracks", true)
                    state.visitedRooms.addAll(listOf("M03", "M04", "M05"))
                    if (res.overallSuccess) {
                        state.appendGm("👣 西の扉（③）から複数の男たちが酒を飲んで騒ぐ声、東の扉（④）には古い書斎の埃っぽい空気、そして北（⑤）へは新しい靴跡が続いていることを見抜いた！")
                    } else {
                        state.appendGm("詳細な人数までは分からなかったが、西・東・北の3方向に道が分かれている。")
                    }
                    onUpdated()
                }
            }
            "m03_fight" -> {
                state.appendGm("🍺 西の詰所で酒を酌み交わしていた雇われの荒くれ者たちが武器を手に立ち上がった！")
                onRequestBattle(
                    ScenarioBattleSpec("ysz1_m03_ruffians", "③護衛詰所：荒くれ者部隊戦", listOf("mon_ysz_ruffian" to 4))
                )
            }
            "m04_search_desk" -> {
                onRequestCheck(
                    ActionCheckSpec("m04_search", "④マーテルの書斎・机の探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("m04_searched", true)
                    state.clearedRooms.add("M04")
                    if (res.overallSuccess) {
                        onRequestCheck(
                            ActionCheckSpec("m04_trap", "引き出し二重底の毒ガス針トラップ解除", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 12)
                        ) { trapRes ->
                            state.appendSystem(trapRes.formatChipText())
                            if (!trapRes.overallSuccess) {
                                val dmg = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                                state.pcStatuses.keys.toList().forEach { cid ->
                                    val st = state.pcStatuses[cid] ?: return@forEach
                                    state.pcStatuses[cid] = st.copy(currentHp = (st.currentHp - dmg).coerceAtLeast(1))
                                }
                                state.appendGm("☠ 毒ガス噴出！パーティに $dmg 点の毒ダメージを受けたが、二重底の中から【暗号メモ紙片A：『-  0, 2, 6, 11, 12』】とマーテルの研究ノートを回収した！")
                            } else {
                                state.appendGm("🔓 見事毒ガス罠を無力化し、二重底から【暗号メモ紙片A：『-  0, 2, 6, 11, 12』】を発見した！")
                            }
                            state.setFlag("got_paper_a", true)
                            onUpdated()
                        }
                    } else {
                        state.setFlag("got_paper_a", true)
                        state.appendGm("時間をかけて引き出しをこじ開け、少々咳き込みながらも【暗号メモ紙片A：『-  0, 2, 6, 11, 12』】を入手した。")
                        onUpdated()
                    }
                }
            }
            "m06_ambush_check" -> {
                onRequestCheck(
                    ActionCheckSpec("m06_sense", "⑥倉庫・長櫃からの奇襲警戒", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    val ambushed = !res.overallSuccess
                    state.appendGm(if (ambushed) "⚠ 長櫃の陰から試作品〈誘雷の投げ短剣〉を構えた天地使いの軽戦士が奇襲を仕掛けてきた！" else "👁 長櫃の陰に潜む軽戦士の殺気をいち早く察知し、正面から迎え撃つ！")
                    onRequestBattle(
                        ScenarioBattleSpec(
                            battleId = "ysz1_m06_skirmisher",
                            title = "⑥倉庫：軽戦士（天地使い）＆荒くれ者戦",
                            monsters = listOf("mon_ysz_geo_skirmisher" to 1, "mon_ysz_ruffian" to 2),
                            enemyAmbush = ambushed
                        )
                    )
                }
            }
            "m07_dial_puzzle" -> showWaterTankDialPuzzleDialog(context, state, onUpdated)
            "m08_get_key" -> {
                val dc = if (state.flag("m07_drained")) 8 else 11
                val kind = if (state.flag("m07_drained")) CheckSkillKind.SEARCH_INDOOR else CheckSkillKind.CLIMB_JUMP
                onRequestCheck(
                    ActionCheckSpec("m08_swim", "⑧北のプール探索（${if (state.flag("m07_drained")) "排水済・容易" else "満水・潜水探索"}）", kind, CheckExecutionMode.PARTY_ANY_ONE, dc)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("key_ten", true)
                    state.clearedRooms.add("M08")
                    ScenarioPartyHelper.grantItem(context, "itm_mana_crystal_5", "魔晶石(5点)", "gear", "", 500, 1)
                    state.appendGm("🔑 北のプール底から【〈天の鍵〉】と副産物の〈魔晶石(5点)〉×1を引き上げた！")
                    onUpdated()
                }
            }
            "m09_get_keys" -> {
                onRequestCheck(
                    ActionCheckSpec("m09_wall_trap", "⑨南のプール・プッシュウォール押し出し罠回避", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    if (!res.overallSuccess) {
                        state.pcStatuses.keys.toList().forEach { cid ->
                            val st = state.pcStatuses[cid] ?: return@forEach
                            state.pcStatuses[cid] = st.copy(currentHp = (st.currentHp - 5).coerceAtLeast(1))
                        }
                        state.appendGm("🧱 壁面がせり出して水路へ叩き落とされ 5 点の打撃を受けたが、奥の窪みから【〈地の鍵〉】と【〈人の鍵〉】を確保した！")
                    } else {
                        state.appendGm("🧱 押し出し壁の作動音を瞬時に見切って飛び退き、無傷で【〈地の鍵〉】と【〈人の鍵〉】を回収した！")
                    }
                    state.setFlag("key_chi", true)
                    state.setFlag("key_jin", true)
                    state.unlockedDoors.add("m9")
                    state.visitedRooms.add("M10")
                    state.clearedRooms.add("M09")
                    onUpdated()
                }
            }
            "m10_gargoyle_fight" -> {
                state.appendGm("🗿 天・地・人3つの鍵で扉を開いた瞬間、天井の相域紋様が輝き開幕【天相：降雷】が迸る！ 台座から2体のガーゴイルが翼を広げた！")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz1_m10_gargoyles",
                        title = "⑩魔神像の間：開幕【天相：降雷】＆ガーゴイル×2戦",
                        monsters = listOf("mon_魔法生物_lv3_ガーゴイル" to 2),
                        openingThunderPts = 2
                    )
                )
            }
            "m11_lightning_rod" -> {
                state.setFlag("m11_geograph_got", true)
                state.clearedRooms.add("M11")
                ScenarioPartyHelper.grantItem(context, "ysz_itm_martel_geograph_proto", "マーテルのジオグラフ（試作品）", "accessory", "任意", 0, 1)
                state.appendGm("⚡ 〈鉄の棒剣〉と〈誘雷の投げ短剣〉を避雷針として床の導線穴へ突き立て、放電ギミックを安全にバイパス！ 台座の中央から伝説の遺物【〈マーテルのジオグラフ（試作品）〉】を入手した！（戦闘中のジオグラフとしても即座に機能し、⑫落雷回廊の雷撃を無効化する！）")
                onUpdated()
            }
            "m12_find_hidden" -> {
                onRequestCheck(
                    ActionCheckSpec("m12_hidden", "⑫落雷回廊・隠し扉の探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("m12_hidden_found", true)
                    state.unlockedDoors.add("m13")
                    state.discoveredSecrets.add("M13")
                    state.visitedRooms.add("M13")
                    if (res.overallSuccess) {
                        state.setFlag("m13_party_ambush", true)
                        state.appendGm("👁 落雷回廊の側面壁に精巧な隠し扉を発見！ ククロアの死角から最深部へ突入できるルートを確保した（第1R命中+2奇襲ボーナス）！")
                    } else {
                        state.appendGm("隠し扉は見つからなかったが、正面の重厚な扉から最深部［⑬坩堝の祭壇］へ突入できる。")
                    }
                    onUpdated()
                }
            }
            "m13_boss_kukuroa" -> {
                state.appendGm("🔥 最深部［⑬坩堝の祭壇］！ ククロア・ロコアがマーテルの研究文献を抱え、3体のマグマのチープストーンを召喚して立ち塞がる！\n（※ククロアは残りHP5点以下になると意識を失い、生死判定が発生します。生存確保で報酬1,000G、死亡時は700Gに分岐！）")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz1_m13_kukuroa",
                        title = "⑬最深部決戦：ククロア・ロコア＆マグマのチープストーン×3",
                        monsters = listOf("mon_ysz_kukuroa" to 1, "mon_ysz_magma_cheapstone" to 3),
                        partyAmbushBonus = state.flag("m13_party_ambush"),
                        subdueBossAtHpLe = 5
                    )
                )
            }

            // -----------------------------------------------------------------
            // シナリオ②：『自由の名の下に』（Book pp.76-88）
            // -----------------------------------------------------------------
            "s2_pick_bg" -> {
                val bgs = arrayOf(
                    "① 一般冒険者（〈マギスイーパー〉支部長フィンからの正式委嘱・基本報酬＋交渉ボーナス）",
                    "② 一般学生（『七色のマナ』在校生として捜査・学園内の噂聞き込み判定に+2ボーナス！）",
                    "③ 生徒会の信奉者（生徒会長イェルダ・ヤーヤ直命・試作品★〈マナリサイクリスタル〉1個を無償貸与！）"
                )
                StyledChoiceDialog.show(context, "🎖", "導入背景の選択（ユーシズ p.77-78）", "パーティの立場を選択してください。", bgs) { idx ->
                    state.setCount("ysz2_bg", idx + 1)
                    when (idx) {
                        0 -> state.appendNpc("フィン・ハンドストン", "〈マギスイーパー〉支部長", "📜", "#A78BFA", "「外部の腕利き冒険者ならではの客観的な目を期待しているぞ！」")
                        1 -> state.appendNpc("エメリー・ガーント", "『七色のマナ』学長", "🎓", "#38BDF8", "「学生である君たちだからこそ聞こえてくる学内の本音があるはずです。気をつけて調査なさい」")
                        2 -> {
                            ScenarioPartyHelper.grantItem(context, "ysz_proto_08", "マナリサイクリスタル", "accessory", "任意", 1000, 1)
                            state.appendNpc("イェルダ・ヤーヤ", "生徒会長（6年紫リボン・エルフ）", "🎀", "#C084FC", "「生徒会を信じて協力してくれるあなたたちに、この試作品★〈マナリサイクリスタル〉を託します（3点魔晶石・使い切り時1dで3〜6なら次R自動再充填！）。FCの暴走を止めてください！」")
                        }
                    }
                    onUpdated()
                }
            }
            "s2_3a_mausoleum" -> {
                state.currentRoomId = "F_MAUSOLEUM"
                advanceScenario2Time(context, state)
                onRequestCheck(
                    ActionCheckSpec("s2_3a", "地下霊廟・バンジョウの棺調査", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s2_mausoleum_done", true)
                    state.clearedRooms.add("F_MAUSOLEUM")
                    state.appendGm(
                        "⚰️ 地下霊廟の調査により、“大無頼”バンジョウ・クロビオスの石棺の封印が操霊術とバールでこじ開けられようとしていた痕跡、および床に落ちた『FC（フリーダム・クラブ）』のワッペンを発見した！" +
                            if (res.overallSuccess) " さらに石棺の周囲から微かな死霊魔術の触媒臭（ドライコープス製造痕）を嗅ぎ取った！" else ""
                    )
                    onUpdated()
                }
            }
            "s2_3b_conjurer" -> {
                state.currentRoomId = "F_CONJURER"
                advanceScenario2Time(context, state)
                state.setFlag("s2_conjurer_done", true)
                state.clearedRooms.add("F_CONJURER")
                state.appendNpc(
                    "ジェノ・カンデンスキ",
                    "操霊魔法学科・主任教授（59歳）",
                    "💀",
                    "#60A5FA",
                    "「FCを率いているのはナイトメアの学生ジン・グレイソンだ。奴は『死霊にも自由を』などと嘯いて閉鎖された【第三棟地下の旧研究室】に出入りしていたらしい。あそこは不死者の制御実験に使われていた危険区画だぞ」"
                )
                onUpdated()
            }
            "s2_3c_divine" -> {
                state.currentRoomId = "F_DIVINE"
                advanceScenario2Time(context, state)
                state.setFlag("s2_divine_done", true)
                state.clearedRooms.add("F_DIVINE")
                state.appendNpc(
                    "クロン",
                    "神聖魔法学科・教授（ドワーフ・68歳）",
                    "⛪",
                    "#FBBF24",
                    "「規則からの解放と言えば聞こえはいいが、最近のFC幹部の言動には【狂神ラーリス】の破滅教義が混じっておる！ もし奴らが〈剣のかけら〉と英雄の遺骸でアンデッド強化を狙っているなら一刻の猶予もないぞ！」"
                )
                onUpdated()
            }
            "s2_3d_rumors" -> {
                val studentBonus = if (state.count("ysz2_bg", 0) == 2) 2 else 0
                advanceScenario2Time(context, state)
                onRequestCheck(
                    ActionCheckSpec("s2_3d", "学園内の噂表・聞き込み調査${if (studentBonus > 0) "（学生背景ボーナス）" else ""}", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 9)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s2_rumor_done", true)
                    val ach = res.highestTotal + studentBonus
                    val detail = buildString {
                        appendLine("🗣 【学園内の噂表（最高達成値:$ach）】")
                        if (ach >= 5) appendLine("・[達成5〜] FC（フリーダム・クラブ）は校則撤廃を掲げて急増中の野良部で、リーダーは“フリーダム”ことジン・グレイソン。")
                        if (ach >= 7) appendLine("・[達成7〜] 3年生の熱血漢ジャック・ガーソンが『FCは“大無頼”バンジョウの名を汚している！』と単身抗議に向かい、校舎裏で睨み合っている。")
                        if (ach >= 9) appendLine("・[達成9〜] FC幹部のリック・ピーターゼンが反対派を黙らせるため、公式決闘“魔技戦”での決着を挑発している。")
                        if (ach >= 11) appendLine("・[達成11〜] 深夜になると第三棟の地下から不気味な詠唱と剣の擦れる音が響き、購買部の試作品も一部買い占められている！")
                    }
                    state.appendGm(detail.trim())
                    onUpdated()
                }
            }
            "s2_3e_store_monitor" -> {
                state.currentRoomId = "F_STORE"
                showPrototypeMonitorShopDialog(context, state, onUpdated)
            }
            "s2_meet_jack" -> {
                state.currentRoomId = "F_BACKYARD"
                state.setFlag("s2_jack_met", true)
                state.clearedRooms.add("F_BACKYARD")
                ScenarioPartyHelper.grantItem(context, "ysz_itm_banjo_flame_orb", "バンジョウの炎珠", "accessory", "任意", 0, 1)
                // 公式フェロー『ジャック・ガーソン』を同行登録可能に！
                val jackProfile = FellowGenerator.STARTER_FELLOWS.firstOrNull { it.id == "yushiz_fellow_jack_garson" }
                if (jackProfile != null && FellowRepository.loadAll(context).none { it.id == jackProfile.id }) {
                    FellowRepository.upsert(context, jackProfile.copy(inParty = true))
                }
                state.appendNpc(
                    "ジャック・ガーソン",
                    "『七色のマナ』3年黄リボン・公式フェロー（17歳）",
                    "🔥",
                    "#F97316",
                    "「あんたたちが〈マギスイーパー〉の調査隊か！ FCのリックの連中、オレに公式決闘“魔技戦”を吹っかけてきやがった。この【〈バンジョウの炎珠〉】は師匠ゆかりの宝だ、あんたたちに預ける！ 魔技戦に助っ人として一緒に出てくれないか！（※公式フェロー『ジャック・ガーソン』がパーティ同行枠に合流しました！）」"
                )
                onUpdated()
            }
            "s2_magi_battle" -> {
                state.currentRoomId = "F_ARENA"
                val opts = arrayOf(
                    "⚔️ ジャックの助っ人として公式“魔技戦”（事前魔法禁止・死亡なし保護）に出場する！",
                    "👁 観客席から魔技戦を監視し、リックたちの不審な装備を看破する（異常感知 目標値10）"
                )
                StyledChoiceDialog.show(context, "⚔️", "公式決闘“魔技戦”（ユーシズ p.84）", "参戦方法を選択してください。", opts) { idx ->
                    if (idx == 0) {
                        state.appendGm("🏟 魔技戦演習場！ リック・ピーターゼン率いるFC学徒チームとの公式“魔技戦”（事前魔法禁止・非殺傷保護結界あり）が開幕する！")
                        onRequestBattle(
                            ScenarioBattleSpec(
                                battleId = "ysz2_magi_battle",
                                title = "公式“魔技戦”：FC幹部リック＆魔法学徒チーム戦",
                                monsters = listOf("mon_ysz_magic_archer" to 1, "mon_ysz_magic_disciple" to 2),
                                nonLethalMagiBattle = true
                            )
                        )
                    } else {
                        onRequestCheck(
                            ActionCheckSpec("s2_spot_laris", "リックたちの懐の異物を看破（異常感知DC10）", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                        ) { res ->
                            state.appendSystem(res.formatChipText())
                            state.setFlag("s2_magi_battle_done", true)
                            state.visitedRooms.add("F_BLDG3_B1")
                            state.appendGm(
                                if (res.overallSuccess) "👁 激闘の最中、リックの襟元から【狂神ラーリスの聖印】が覗いた瞬間を見逃さなかった！ 公衆の面前で指摘されたリックは蒼白になり、ジンが『第三棟地下の研究室』で禁忌の儀式を進めていることを白状した！"
                                else "ジャックの奮闘の末、リックの懐から不審な【ラーリスの聖印】が転がり落ち、ジンの潜伏先が『第三棟地下の研究室』であると判明した！"
                            )
                            onUpdated()
                        }
                    }
                }
            }
            "s2_bldg3_unlock" -> {
                state.currentRoomId = "F_BLDG3_B1"
                onRequestCheck(
                    ActionCheckSpec("s2_bldg3_lock", "第三棟地下研究室・施錠扉の隠密開錠", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("s2_bldg3_door_handled", true)
                    state.unlockedDoors.addAll(listOf("f8", "f9"))
                    if (res.overallSuccess) {
                        state.setFlag("s2_jin_prebuffed", false)
                        state.appendGm("🔓 音もなく地下研究室の鍵を開錠した！ ジンたちはまだ突入に気づいておらず、事前強化魔法をかける暇を与えずに踏み込める！")
                    } else {
                        state.setFlag("s2_jin_prebuffed", true)
                        state.appendGm("⚠ 開錠に手間取り金属音が響いてしまった！ 室内からジンが事前強化魔法を唱える声が聞こえてくる！")
                    }
                    onUpdated()
                }
            }
            "s2_bldg3_smash" -> {
                state.currentRoomId = "F_BLDG3_B1"
                state.setFlag("s2_bldg3_door_handled", true)
                state.setFlag("s2_jin_prebuffed", true)
                state.unlockedDoors.addAll(listOf("f8", "f9"))
                state.appendGm("💥 重厚な扉を蹴破って地下研究室へ突入した！ 破壊音に気づいたジンたちが事前バフを展開して迎え撃つ！")
                onUpdated()
            }
            "s2_final_jin_battle" -> {
                val lateDays = state.count("ysz2_day", 1) >= 4
                val corpseCount = if (lateDays) 3 else 1
                state.appendNpc(
                    "ジン“フリーダム”グレイソン",
                    "FC首領・ラーリス信徒（ナイトメア・22歳）",
                    "😈",
                    "#F43F5E",
                    "「ハハハ、遅かったな！ 規則も死の定めもすべて壊すのが真の“自由”だ！" +
                        (if (lateDays) " 時間をくれたおかげでドライコープスも増え、バンジョウの棺も開いたぞ！" else "") +
                        " 〈剣のかけら〉の力を宿した俺のアンデッド軍団の糧になれ！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz2_final_jin",
                        title = "第三棟地下決戦：ジン“フリーダム”グレイソン(剣のかけら×5)＆デスソード＆ドライコープス",
                        monsters = listOf(
                            "mon_ysz_jin_grayson" to 1,
                            "mon_アンデッド_lv4_デスソード" to 1,
                            "mon_アンデッド_lv3_ドライコープス" to corpseCount
                        ),
                        leaderSwordShards = 5,
                        enemyPreBuffed = state.flag("s2_jin_prebuffed")
                    )
                )
            }

            // -----------------------------------------------------------------
            // シナリオソース全4篇（Book pp.89-92）＆ 5区画ツアー
            // -----------------------------------------------------------------
            "src_1_mushroom" -> {
                state.currentRoomId = "Y_SRC1"
                onRequestCheck(
                    ActionCheckSpec("src1_spore", "①『紫キノコ採集隊』：コロロポッカ胞子霧への生命抵抗", CheckSkillKind.VIT_RESIST, CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.appendGm("🍄 希少な紫キノコの群生地に到達したが、キノコの匂いに縄張り意識を刺激された魔力植物スタンロアーとコボルドアプレンティスが襲いかかってきた！")
                    onRequestBattle(
                        ScenarioBattleSpec("ysz_src1_battle", "シナリオソース①『紫キノコ採集隊』：スタンロアー＆コボルドアプレンティス戦", listOf("mon_ysz_stun_roar" to 2, "mon_ysz_kobold_apprentice" to 2))
                    )
                }
            }
            "src_2_lantante" -> {
                state.currentRoomId = "Y_SRC2"
                showLantante5x5GardenPuzzleDialog(context, state, onRequestBattle, onUpdated)
            }
            "src_3_red_frog" -> {
                state.currentRoomId = "Y_SRC3"
                onRequestCheck(
                    ActionCheckSpec("src3_frog", "③『赤いアマガエル』：湿地での鳴き声追跡（自然探索DC12）", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.appendGm(
                        if (res.overallSuccess) "🐸 南区“蛙ショップ”のトット・アーキンが探していた幻の赤いアマガエルを蓮の葉の上で発見！ しかし直後、獲物を狙うグラスウォームとスジルが飛び出してきた！"
                        else "🐸 湿地の泥に足を取られながらも赤いアマガエルの生息域に辿り着いたが、グラスウォームとスジルに遭遇した！"
                    )
                    onRequestBattle(
                        ScenarioBattleSpec("ysz_src3_battle", "シナリオソース③『赤いアマガエル』：グラスウォーム＆スジル戦", listOf("mon_ysz_grass_worm" to 1, "mon_ysz_sujiru" to 1))
                    )
                }
            }
            "src_4_sweet_fruit" -> {
                state.currentRoomId = "Y_SRC4"
                onRequestCheck(
                    ActionCheckSpec("src4_defend", "④『夢見る甘い木の実』：前半10Rの果樹収穫＆獣追い払い（観察/運動DC12）", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    val harvested = if (res.overallSuccess) 6 else 3
                    state.setCount("src4_fruits", harvested)
                    state.appendGm("🍎 芳醇な〈ドゥルメリの実〉を${harvested}房確保しながら20ラウンドの防衛戦も終盤！ 甘い魔力香に引き寄せられたボス蛮族ベルブルと幻獣トートが果樹林へ突っ込んできた！")
                    onRequestBattle(
                        ScenarioBattleSpec("ysz_src4_battle", "シナリオソース④『夢見る甘い木の実』20R防衛最終波：ベルブル＆トート戦", listOf("mon_ysz_beruburu" to 1, "mon_ysz_wisdom_toki" to 2))
                    )
                }
            }
            "ysz_city_tour" -> {
                state.currentRoomId = "Y_CITY5"
                showYushizFiveDistrictsGuideDialog(context, state, onUpdated)
            }
        }
    }

    // =========================================================================
    // 6. 戦闘終了コールバック（生け捕り報酬分岐・バンジョウ復活演出・ソース報酬完備）
    // =========================================================================
    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedLvSum: Int,
        bossCapturedAlive: Boolean? = null
    ) {
        if (!victory) {
            state.appendGm("戦線離脱し、学園救護院と『星見の塔亭』で手当てを受けた。態勢を立て直して再挑戦しよう。")
            return
        }
        when (battleId) {
            "ysz1_m03_ruffians" -> {
                state.setFlag("m03_cleared", true)
                state.clearedRooms.add("M03")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 180, 150, 3, "③護衛詰所制圧")
                state.appendGm("🍺 打ち倒された荒くれ者たちが武器を捨てて降伏した！『俺たちはククロアって女魔術師に日当で雇われただけだ！ なんでも奥の【大水槽の5桁ダイヤル】を書斎と倉庫のメモで計算して開けた先に、マーテルの秘宝があるらしいぜ！』")
            }
            "ysz1_m06_skirmisher" -> {
                state.setFlag("m06_cleared", true)
                state.setFlag("got_paper_b", true)
                state.clearedRooms.add("M06")
                ScenarioPartyHelper.grantItem(context, "ysz_proto_01", "誘雷の投げ短剣", "weapon", "手", 300, 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 250, 220, 5, "⑥倉庫の天地使い軽戦士撃破")
                state.appendGm("📦 軽戦士を撃破！ 戦利品として試作品【★〈誘雷の投げ短剣〉×3本】と【暗号メモ紙片B：『×  1, 2, 3, 4, 5』】を入手した！")
            }
            "ysz1_m10_gargoyles" -> {
                state.setFlag("m10_cleared", true)
                state.clearedRooms.add("M10")
                state.visitedRooms.addAll(listOf("M11", "M12"))
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 350, 300, 6, "⑩魔神像のガーゴイル撃破")
                state.appendGm("🗿 ガーゴイル2体を粉砕！ 魔神像の台座から避雷導体となる【〈鉄の棒剣〉】を手に入れた。北東の［⑪伝承の間］と東の［⑫落雷回廊］へ進めるようになった！")
            }
            "ysz1_m13_kukuroa" -> {
                state.isCompleted = true
                state.clearedRooms.add("M13")
                val alive = bossCapturedAlive ?: true
                val goldPerPc = if (alive) 1000 else 700
                val honorGain = if (alive) 25 else 18
                ScenarioPartyHelper.grantItem(context, "ysz_itm_martel_geograph", "マーテルのジオグラフ", "accessory", "任意", 2500, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, goldPerPc, 1150, honorGain, "『知られざる天地使いの野望』達成（${if (alive) "ククロア生け捕り成功" else "資料回収"}）")
                state.appendNpc(
                    "ニコロ・ノエスラ",
                    "『七色のマナ』相域学科講師",
                    "🧭",
                    "#38BDF8",
                    if (alive) {
                        "「ククロアを生きたまま確保し、マーテルの研究資料まで完全な形で持ち帰ってくれるとは……完璧な仕事だ！ 約束通り最高額の報酬（各PC +1,000G / +1,150EXP / 名誉+25点）に加え、完成させた【〈マーテルのジオグラフ〉（天・地・人命脈上限4）】を君たちに贈ろう！」"
                    } else {
                        "「ククロアが命を落としたのは惜しいが、暴走を止めマーテルの研究資料を取り戻してくれたことに感謝する。報酬（各PC +700G / +1,150EXP / 名誉+18点）と復元した【〈マーテルのジオグラフ〉】を受け取ってくれ」"
                    }
                )
            }
            "ysz2_magi_battle" -> {
                state.setFlag("s2_magi_battle_done", true)
                state.clearedRooms.add("F_ARENA")
                state.visitedRooms.add("F_BLDG3_B1")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 400, 350, 10, "公式“魔技戦”勝利")
                state.appendGm("🏅 公式“魔技戦”に見事勝利！（保護結界により死者なし・各PC +400G / +350EXP / 名誉+10点）\n倒れ込んだリックの胸元から【狂神ラーリスの聖印】が転がり落ちた！ 観衆が騒然とする中、観念したリックは『ジンは【第三棟地下の旧研究室】で“大無頼”の遺骸と〈剣のかけら〉を使った儀式を始めている……止めてくれ！』と叫んだ！")
            }
            "ysz2_final_jin" -> {
                state.isCompleted = true
                state.clearedRooms.add("F_BLDG3_B1")
                showBanjoRevivalEndingChoice(context, state)
            }
            "ysz_src1_battle" -> {
                if (!state.flag("ysz_src1_done")) {
                    state.setFlag("ysz_src1_done", true)
                    state.addCount("ysz_src_cleared", 1)
                }
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 850, 600, 14, "シナリオソース①『紫キノコ採集隊』達成")
                state.appendGm("🍄 スタンロアーたちを退け、最高品質の紫キノコを籠いっぱいに採集して〈マギスイーパー〉へ納品した！（各PC +850G / +600EXP / 名誉+14点）")
            }
            "ysz_src2_battle" -> {
                if (!state.flag("ysz_src2_done")) {
                    state.setFlag("ysz_src2_done", true)
                    state.addCount("ysz_src_cleared", 1)
                }
                val unharmed = state.flag("src2_water_lured")
                val bonusG = if (unharmed) 1200 else 800
                ScenarioPartyHelper.awardPartyGoldAndExp(context, bonusG, 750, if (unharmed) 20 else 13, "シナリオソース②『暴走魔動機は花園へ』達成")
                state.appendNpc(
                    "クリステン・ヴェイネ",
                    "ヴェイネの工房主",
                    "🔧",
                    "#34D399",
                    if (unharmed) "「希少花園を1マスも荒らさず5×5水辺へランタンテを誘導して機能停止させてくれるなんて見事よ！ 満額ボーナス（+${bonusG}G / +750EXP / 名誉+20点）を受け取ってちょうだい！」"
                    else "「暴走ランタンテを止めてくれて助かったわ！ 修理して工房へ引き取るわね（+${bonusG}G / +750EXP / 名誉+13点）」"
                )
            }
            "ysz_src3_battle" -> {
                if (!state.flag("ysz_src3_done")) {
                    state.setFlag("ysz_src3_done", true)
                    state.addCount("ysz_src_cleared", 1)
                }
                ScenarioPartyHelper.grantItem(context, "ysz_proto_09", "七色の花", "accessory", "頭", 120, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1000, 700, 16, "シナリオソース③『赤いアマガエル』達成")
                state.appendNpc(
                    "トット・アーキン",
                    "南区“蛙ショップ”店主",
                    "🐸",
                    "#4ADE80",
                    "「おおっ、これぞまさに幻の赤いアマガエルじゃ！ 礼金（各PC +1,000G / +700EXP / 名誉+16点）と長期保存加工の〈七色の花〉を進呈しよう！」"
                )
            }
            "ysz_src4_battle" -> {
                if (!state.flag("ysz_src4_done")) {
                    state.setFlag("ysz_src4_done", true)
                    state.addCount("ysz_src_cleared", 1)
                }
                val fruits = state.count("src4_fruits", 4)
                val gold = 900 + fruits * 100
                ScenarioPartyHelper.grantItem(context, "ysz_itm_durmeri_fruit", "ドゥルメリの実", "gear", "", 150, 2)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, gold, 900, 22, "シナリオソース④『夢見る甘い木の実』20R防衛達成")
                state.appendGm("🍎 20ラウンドに及ぶ果樹林防衛を見事完遂し、${fruits}房の完熟果実を守り抜いた！（各PC +${gold}G / +900EXP / 名誉+22点 ＋ 特産〈ドゥルメリの実〉×2個獲得！）")
            }
        }
    }

    // =========================================================================
    // 7. 専用サブシステムダイアログ群
    // =========================================================================

    /**
     * シナリオ① ⑦大水槽の間：5桁ダイヤル計算パズル（正解: 1, 6, 6, 5, 8 / Book p.70）
     */
    private fun showWaterTankDialPuzzleDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val hasA = state.flag("got_paper_a")
        val hasB = state.flag("got_paper_b")
        val hintText = buildString {
            appendLine("大水槽の制御盤に5桁の数字ダイヤルと碑文『大いなる積より、5つの差を順に引け』が刻まれている。")
            appendLine("・所持メモA（④書斎）: " + if (hasA) "『-  0, 2, 6, 11, 12』" else "（未発見：④書斎を探索するとヒント入手）")
            appendLine("・所持メモB（⑥倉庫）: " + if (hasB) "『×  1, 2, 3, 4, 5』" else "（未発見：⑥倉庫を制圧するとヒント入手）")
            if (hasA && hasB) {
                appendLine("\n💡 計算式ヒント：1×2×3×4×5 ＝ 120……ではなく、5つの積・桁の演算から導かれる5桁コード（例: 16658）を入力してください！")
            }
        }
        val et = EditText(ctx).apply {
            hint = "5桁の数字を入力（例: 16658 または 1,6,6,5,8）"
            if (hasA && hasB) setText("16658")
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 20, 42, 10)
            addView(et)
        }
        AlertDialog.Builder(ctx)
            .setTitle("🔢 ⑦大水槽の5桁ダイヤル装置（ユーシズ p.70）")
            .setMessage(hintText)
            .setView(box)
            .setPositiveButton("ダイヤルを回す") { _, _ ->
                val digits = et.text.toString().filter { it.isDigit() }
                if (digits == "16658") {
                    state.setFlag("m07_drained", true)
                    state.clearedRooms.add("M07")
                    state.visitedRooms.addAll(listOf("M08", "M09"))
                    state.appendGm("🌊 ゴゴゴゴ……！ 正解コード【1, 6, 6, 5, 8】が噛み合い、大水槽と南北プールの水が轟音とともに地下排水路へ抜けていった！ これで［⑧北のプール］［⑨南のプール］の底を容易に探索できる！")
                } else {
                    state.appendGm("❌ ダイヤル『$digits』は噛み合わず弾かれた！（④書斎の紙片『- 0,2,6,11,12』と⑥倉庫の紙片『× 1,2,3,4,5』を集めると正解『16658』が導けます）")
                }
                onUpdated()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    /**
     * シナリオ② 時間経過（+1枠 → 4枠で翌日へ進行、4日目到達警告）
     */
    private fun advanceScenario2Time(ctx: Context, state: ScenarioRuntimeState) {
        val nextSlot = state.addCount("ysz2_slot", 1)
        RaxiaWorldRepository.advanceWorldHours(ctx, 6)
        if (nextSlot % 4 == 0) {
            val newDay = state.addCount("ysz2_day", 1)
            if (newDay == 4) {
                state.appendGm("⚠ 【4日目突入】調査に日数が経過したことで、第三棟地下のジンたちがバンジョウの石棺を開き、使役ドライコープスの数を増強してしまった！（ユーシズ p.79 時間経過ルール）")
            } else {
                state.appendSystem("🌙 日付が進み【${newDay}日目】の朝となった（宿・下宿でHP/MP全快）。")
                state.pcStatuses.keys.toList().forEach { cid ->
                    val st = state.pcStatuses[cid] ?: return@forEach
                    state.pcStatuses[cid] = st.copy(currentHp = st.maxHp, currentMp = st.maxMp)
                }
            }
        }
    }

    /**
     * シナリオ② 3-E 購買部（エゾビ主任）：試作品モニター情報＆3割引（70%価格）購入ダイアログ（Book p.82）
     */
    private fun showPrototypeMonitorShopDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val buyer = party.firstOrNull()
        val monitorItems = listOf(
            Triple("ysz_proto_01", "★〈誘雷の投げ短剣〉（定価300G → モニター3割引 210G）", 210),
            Triple("ysz_proto_02", "★〈イーブングラブ〉（定価1,200G → モニター3割引 840G）", 840),
            Triple("ysz_proto_07", "★〈恩寵の水〉（定価200G → モニター3割引 140G）", 140),
            Triple("ysz_proto_10", "★〈インスタントスクロール〉（定価500G → モニター3割引 350G）", 350),
            Triple("ysz_proto_11", "★〈魔晶練石〉（定価400G → モニター3割引 280G）", 280),
            Triple("ysz_proto_15", "★〈文字舞いの靴〉（定価400G → モニター3割引 280G）", 280)
        )
        val labels = listOf("📋 エゾビ主任からFCの試作品買い占め情報を聞き出す（時間消費なし）") +
            monitorItems.map { "🛒 ${it.second}" }

        StyledChoiceDialog.show(
            ctx, "🛒", "購買部・試作品モニター制度（エゾビ・チチトロフ主任）",
            "特別捜査証を提示すると、学内試作品をモニター価格（定価の3割引）で購入できます（リーダー所持金:${buyer?.money ?: 0}G）。",
            labels.toTypedArray()
        ) { idx ->
            if (idx == 0) {
                state.clearedRooms.add("F_STORE")
                state.appendNpc(
                    "エゾビ・チチトロフ",
                    "『七色のマナ』購買部主任（レプラカーン・46歳）",
                    "🛒",
                    "#FBBF24",
                    "「最近FCの連中が夜間作業用の魔導具や防腐薬品を妙に買い込んでいてねえ。君たちは特別捜査中なんだろ？ 実用データを取ってくれるなら、うちの試作品を【3割引のモニター価格】で分けてやるよ！」"
                )
                onUpdated()
            } else if (buyer != null) {
                val (iid, label, cost) = monitorItems[idx - 1]
                if (buyer.money < cost) {
                    Toast.makeText(ctx, "所持金が不足しています（必要:${cost}G / 所持:${buyer.money}G）", Toast.LENGTH_LONG).show()
                } else {
                    val cleanName = label.substringAfter("〈").substringBefore("〉")
                    val paid = buyer.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -cost,
                        reason = "購買部試作品モニター3割引購入：〈$cleanName〉"
                    )
                    CharacterRepository.upsert(ctx, paid)
                    ScenarioPartyHelper.grantItem(ctx, iid, cleanName, "gear", "", cost, 1)
                    state.appendSystem("🛒 購買部モニター3割引で★〈$cleanName〉を ${cost}G で購入しました！")
                    onUpdated()
                }
            }
        }
    }

    /**
     * シナリオ② クライマックス後：“大無頼”バンジョウ復活演出（結末A / 結末B分岐：Book pp.86-87）
     */
    private fun showBanjoRevivalEndingChoice(ctx: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val hasFlameOrb = ScenarioPartyHelper.countItem(party, "ysz_itm_banjo_flame_orb", "バンジョウの炎珠") > 0
        val opts = arrayOf(
            "🔥 〈バンジョウの炎珠〉（またはパーティ合計MP20点）を捧げ、伝説のティエンス“大無頼”バンジョウの魂を呼び覚ます！（結末A）",
            "📜 炎珠は温存し、ジンを〈マギスイーパー〉と生徒会へ引き渡して事件を収束させる（結末B）"
        )
        StyledChoiceDialog.show(
            ctx, "🔥", "第三棟地下：遺された石棺と〈バンジョウの炎珠〉（ユーシズ p.86-87）",
            "ジンを打ち倒した直後、祭壇に据えられたバンジョウの棺が淡く共鳴している……（炎珠所持:${if (hasFlameOrb) "あり" else "MP20点で代替可"}）。",
            opts
        ) { idx ->
            if (idx == 0) {
                ScenarioPartyHelper.awardPartyGoldAndExp(ctx, 1800, 1550, 35, "『自由の名の下に』結末A（大無頼バンジョウ顕現）")
                state.appendNpc(
                    "バンジョウ・クロビオス",
                    "“大無頼”（『七色のマナ』伝説の卒業生・ティエンス）",
                    "🔥",
                    "#F97316",
                    "「ガッハッハ！！ 誰だァ、俺の眠りを邪魔してケチな邪神なんざに縋ってやがる小僧は！ いいか若造ども、“自由”ってのは他人の尊厳を踏みにじる免罪符じゃねえ――自分の足で立ち、自分の責任で未来を選び取る覚悟のことだ！！ ジャック、そして頼もしい後輩たちよ、よくぞ『七色のマナ』の誇りを守ってくれたな！」"
                )
                state.appendGm("🌟 【結末A：真の自由の継承】一時的に顕現した“大無頼”バンジョウの一喝にジンは完全に戦意を喪失し、ジャックは涙を拭って師の言葉を胸に刻んだ。生徒会長イェルダとフィン支部長から最大の謝礼（各PC +1,800G / +1,550EXP / 名誉+35点）が授与された！")
            } else {
                ScenarioPartyHelper.awardPartyGoldAndExp(ctx, 1500, 1400, 28, "『自由の名の下に』結末B達成")
                state.appendGm("📜 【結末B：学府の秩序回復】ジンとFC幹部たちは〈マギスイーパー〉に拘束され、バンジョウの棺は再び丁重に地下霊廟へと安置された。（各PC +1,500G / +1,400EXP / 名誉+28点）")
            }
            ScenarioSaveRepository.saveState(ctx, state)
        }
    }

    /**
     * シナリオソース②『暴走魔動機は花園へ』（p.90）：5×5花園盤面・水辺誘導パズル
     */
    private fun showLantante5x5GardenPuzzleDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUpdated: () -> Unit
    ) {
        val tactics = arrayOf(
            "💧 作戦A：照明光と音で(1,1)→(3,2)→(5,5)の「水辺（池）マス」へ誘導し、漏電ショートさせてから捕獲戦に入る！（知力/魔動機知識）",
            "⚡ 作戦B：正面から花園の外縁で足止めし、直接ランタンテと交戦して機能停止させる！"
        )
        StyledChoiceDialog.show(
            ctx, "🤖", "ソース②『暴走魔動機は花園へ』：5×5花園誘導盤面（ユーシズ p.90）",
            "暴走した多脚作業魔動機ランタンテが希少な魔草花壇（中央マス群）へ迫っています！ 北東端(5,5)の水辺マスへ誘導できれば花壇を無傷で守りつつ雷弱点を突けます。",
            tactics
        ) { idx ->
            if (idx == 0) {
                val party = ScenarioPartyHelper.loadActiveParty(ctx)
                val best = party.maxOfOrNull { maxOf(it.skillLevel("lvMag"), it.skillLevel("lvSag"), it.skillLevel("lvSco")) + it.intB() } ?: 4
                val roll = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                val ok = (roll != 2) && (best + roll >= 12)
                state.setFlag("src2_water_lured", ok)
                state.appendGm(
                    if (ok) "🤖💧 5×5盤面誘導成功（基準$best+2d[$roll]=${best + roll} ≥ 12）！ 花壇を1輪も踏ませることなくランタンテを(5,5)水辺マスへ誘い込んだ！ 水飛沫で回路が露出し雷弱点が剥き出しになっている！"
                    else "🤖⚠ 誘導判定（${best + roll} < 12）で花壇の端を少しかすめたが、水辺近くでランタンテを捕捉した！"
                )
            } else {
                state.setFlag("src2_water_lured", false)
                state.appendGm("🤖⚡ 花壇の手前に立ち塞がり、暴走ランタンテを正面から迎え撃つ！")
            }
            onUpdated()
            onRequestBattle(
                ScenarioBattleSpec("ysz_src2_battle", "シナリオソース②：暴走作業魔動機ランタンテ戦", listOf("mon_ysz_lantante" to 1))
            )
        }
    }

    /**
     * 第1部共通メニュー：学科＆リボン＆部活登録 ／ 選択ルール「授業判定」全6科目 ／ ランダム表全7表ジェネレータ
     */
    private fun showCommonAcademyMenuDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val items = arrayOf(
            "📖 【選択ルール：授業判定】公式全6授業（必修2・選択4）を履修する（2回振り高い方採用・自動成功+5・補習ルール完備）",
            "🎲 【ランダム表全7表＆簡易シナリオ生成】ハプニング×場所×時間×状況×組織36×関係×獲得物36×36を一括ロール！",
            "🎀 専攻学科（全13学科）・学年リボン（白〜紫／白飛び）・所属部活動（強化指定部4／一般部5／野良部3）を設定"
        )
        StyledChoiceDialog.show(
            ctx, "🎓", "魔法学園『七色のマナ』総合メニュー",
            "現在: ${departmentName(state)} ／ ${ribbonName(state)} ／ ${clubName(state)}",
            items
        ) { idx ->
            when (idx) {
                0 -> showOfficialSixClassLecturesDialog(ctx, state, onUpdated)
                1 -> showSevenRandomTablesGeneratorDialog(ctx, state, onUpdated)
                2 -> showDepartmentRibbonClubPicker(ctx, state, onUpdated)
            }
        }
    }

    /**
     * 選択ルール「授業判定」（Book pp.49-50 完全準拠）：
     * - 2回振り高い方を採用（6ゾロ自動成功時は「基準値 + 12 + 5」扱い、1ゾロは自動失敗）
     * - 基準値 >= 目標値 の場合は獲得EXP 0点！
     * - 合格時（基準値 < 目標値 かつ 最高達成値 >= 目標値）：`(最高達成値 - 目標値) × 10` EXP を獲得！
     * - 「魔法力学演習Ⅰ」不合格時は補習・機材弁償費 `2d × 50G` が発生！
     */
    private fun showOfficialSixClassLecturesDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        if (party.isEmpty()) {
            Toast.makeText(ctx, "パーティにキャラクターがいません", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = OFFICIAL_SIX_CLASSES.map { c ->
            "【${c.categoryBadge}】${c.title}（目標値 ${c.targetDc}）\n  判定: ${c.formulaDesc}"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx, "📖", "選択ルール「授業判定」公式全6科目（ユーシズ pp.49-50）",
            "2回振って高い達成値を採用（6ゾロは達成値+5、基準値≥目標値ならEXP 0、合格時は(達成値-目標値)×10 EXP）。",
            labels
        ) { cIdx ->
            val cls = OFFICIAL_SIX_CLASSES[cIdx]
            RaxiaWorldRepository.advanceWorldHours(ctx, 24)
            val report = StringBuilder()
            report.appendLine("📖 【授業判定：${cls.title}（${cls.categoryBadge} ／ 目標値 ${cls.targetDc}）】")

            var anyPassed = false
            for (pc in party) {
                val base = computeClassCheckBase(pc, cls.id)
                if (base >= cls.targetDc) {
                    report.appendLine("・${pc.characterName}: 基準値($base) ≥ 目標値(${cls.targetDc}) → 自動単位認定（基準値が目標値以上のため獲得EXP 0点：p.49）")
                    anyPassed = true
                    continue
                }
                fun rollLectureOnce(): Pair<Int, String> {
                    val d1 = Random.nextInt(1, 7)
                    val d2 = Random.nextInt(1, 7)
                    val sum = d1 + d2
                    return when (sum) {
                        2 -> 0 to "2d=($d1,$d2)[1ゾロ失敗→0]"
                        12 -> (base + 12 + 5) to "2d=($d1,$d2)[6ゾロ自動成功+5!→${base + 17}]"
                        else -> (base + sum) to "2d=($d1,$d2)[→${base + sum}]"
                    }
                }
                val r1 = rollLectureOnce()
                val r2 = rollLectureOnce()
                val bestVal = maxOf(r1.first, r2.first)
                if (bestVal >= cls.targetDc) {
                    anyPassed = true
                    val expGain = (bestVal - cls.targetDc) * 10
                    val updated = pc.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "授業判定",
                        expDelta = expGain,
                        reason = "『七色のマナ』授業判定「${cls.title}」（達成$bestVal - 目標${cls.targetDc}）×10"
                    )
                    CharacterRepository.upsert(ctx, updated)
                    report.appendLine("・${pc.characterName}(基準$base): 1回目${r1.second} ／ 2回目${r2.second} ⇒ 採用【$bestVal】合格！ ✨経験点 +${expGain}点！")
                } else {
                    if (cls.remedialFeeOnFail) {
                        val fee = (Random.nextInt(1, 7) + Random.nextInt(1, 7)) * 50
                        val paid = minOf(pc.money, fee)
                        val updated = pc.withAppendedAssetLog(
                            timestamp = CharacterRepository.nowTimestamp(),
                            source = "授業補習費",
                            moneyDelta = -paid,
                            reason = "「${cls.title}」不合格補習・実験機材費(2d×50G=${fee}G)"
                        )
                        CharacterRepository.upsert(ctx, updated)
                        report.appendLine("・${pc.characterName}(基準$base): 1回目${r1.second} ／ 2回目${r2.second} ⇒ 採用【$bestVal】不合格… 💥補習費 2d×50G＝${fee}G 支払い！")
                    } else {
                        report.appendLine("・${pc.characterName}(基準$base): 1回目${r1.second} ／ 2回目${r2.second} ⇒ 採用【$bestVal】不合格（単位未修得）")
                    }
                }
            }
            if (anyPassed) {
                val cr = state.addCount("ysz_class_credits", 1)
                val curGrade = state.count("ysz_grade", 1)
                if (cr % 3 == 0 && curGrade < 6) {
                    state.setCount("ysz_grade", curGrade + 1)
                    report.appendLine("🎀 単位修得により進級！ 現在のリボン：【${ribbonName(state)}】")
                }
            }
            state.appendGm(report.toString().trim())
            onUpdated()
        }
    }

    private fun computeClassCheckBase(pc: CharacterSheet, classId: String): Int {
        val maxMag = CharacterSheet.MAGIC_SKILL_KEYS.maxOfOrNull { pc.skillLevel(it) } ?: 0
        val maxAlt6 = listOf("lvFig", "lvGra", "lvFen", "lvSho", "lvWar", "lvGeo").maxOfOrNull { pc.skillLevel(it) } ?: 0
        val coreLv = maxOf(maxMag, maxAlt6)
        return when (classId) {
            "cls_control_basic" -> if (coreLv > 0) coreLv + pc.intB() else 0
            "cls_resist_output" -> maxOf(pc.mndResist(), if (coreLv > 0) coreLv + pc.mndB() else 0)
            "cls_guidance_1" -> {
                val lv = maxOf(maxMag, pc.skillLevel("lvSho"), pc.skillLevel("lvFen"))
                if (lv > 0) lv + pc.dexB() else 0
            }
            "cls_dynamics_1" -> if (coreLv > 0) coreLv + pc.intB() else 0
            "cls_pharmacy_1" -> {
                val lv = maxOf(pc.skillLevel("lvRan"), pc.skillLevel("lvAlc"), pc.skillLevel("lvSag"))
                if (lv > 0) lv + pc.intB() else 0
            }
            "cls_monster_lore_1" -> pc.monsterKnowledge()
            else -> pc.adventurerLevel() + pc.intB()
        }
    }

    /**
     * 学園ランダム表全7表 ＆ 簡易シナリオ作成テンプレート（Book pp.46-48, 56-63）
     */
    private fun showSevenRandomTablesGeneratorDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val happenings = listOf(
            "実験生物・魔動機が脱走した", "重要な研究資料・魔導書が盗まれた", "試作品魔導具が暴走を起こした",
            "行方不明の学生・研究者を捜索せよ", "希少な魔法素材・動植物を採集せよ", "学園の“マナ不思議”の正体を暴け",
            "魔技戦・部活対抗戦の助っ人依頼", "地下通路・旧校舎の未踏区画調査", "呪い・変身薬の解呪素材調達",
            "魔法怪盗団の予告状を阻止せよ", "異種族・使い魔トラブルの仲裁", "泥棒市に流出した危険魔導具の回収"
        )
        val places = listOf(
            "東区（公王城サロン／魔導公立図書館／高級魔法工芸品街／御料林）",
            "中央区（潔き噴水／魔法アリーナ／ロタ・マギカ／“刑吏館”／“ネクスト・ドア”）",
            "南区（ゴーレム通り／旅の仲間資料館5F／蛙の小路／猫の小路／働き蜂の落とし物）",
            "西区（衛兵駐在所“狼の寝床”／慈愛の孤児院／貧民街／夢うつつ通り）",
            "北区（学園前商店街／爆熱屋／スイーツ通り／古本街／泥棒市／下宿街／魔物屋）",
            "『七色のマナ』本塔・13学科棟・“魔力の森”コロロポッカ・燃える山・ヤヴィーの海岸"
        )
        val times = listOf("今すぐ（数時間以内）", "今夜の真夜中まで", "明日いっぱい（24時間）", "3日後の定期試験まで", "1週間以内", "次の学園祭当日まで")
        val situations = listOf(
            "2:二次被害で大混乱中", "4:依頼人が秘密を隠している", "6:関係者が口を閉ざし聞き込み難航",
            "7:標準的な調査状況", "8:購買部の試作品モニター協力あり", "10:現場の見取り図が最初から判明", "12:大魔導公・学長注目の特別報酬案件"
        )
        val orgs36 = THIRTEEN_DEPARTMENTS + listOf(
            "生徒会執行部", "〈マギスイーパー〉", "呪歌劇部「うつろひ」", "ジゴ・マギテカ部", "愚者の魂／ウィーアー・ザ・ラクシア",
            "購買部・試作品開発班", "公王城側近", "魔法ギルド連盟本部", "カルディア出版", "ロタ・マギカ", "〈螺旋する宿命〉",
            "“刑吏館”／“狼の寝床”", "“ネクスト・ドア”", "ユーシズ軍宿営所", "“旅の仲間資料館”", "魔法怪盗団", "ヴェイネの工房"
        )
        val relations = listOf("恩師・指導教官からの指名", "同級生・下宿仲間のSOS", "先輩・生徒会からの委嘱", "後輩・孤児院の子からの懇願", "魔技戦ライバルからの挑戦", "匿名の封書依頼")
        val traits = listOf("七色に光る", "喋りだす", "氷のように冷たい", "常に浮遊する", "甘い香りの", "雷を帯びた", "蛙の形をした", "猫が離れない", "ロタ家紋入りの", "ヴェイネ刻印の")
        val objects = listOf("魔導書", "発動体の杖", "小瓶（ボトルドール）", "魔晶石", "懐中時計", "リボン", "ジオグラフ", "スクロール", "ランタン", "設計図")

        val generated = buildString {
            appendLine("🎲 【ユーシズランダム表全7表・簡易シナリオ生成結果（pp.46-48, 56-63）】")
            appendLine("① ハプニング概要(d66): ${happenings.random()}")
            appendLine("② 場所(d66+1d): ${places.random()}")
            appendLine("③ 時間・期限(d66): ${times.random()}")
            appendLine("④ 状況(2d): ${situations.random()}")
            appendLine("⑤ 所属組織(d66全36項): ${orgs36.random()}")
            appendLine("⑥ 人との関係性(d66): ${relations.random()}")
            appendLine("⑦ 指定獲得物(d66×d66): 〈${traits.random()}${objects.random()}〉")
            appendLine("\n■ 簡易シナリオテンプレート報酬目安：推奨Lv×400G ／ 1時間休憩でHP・MP小回復（薬草・魔香草使用可）")
        }

        AlertDialog.Builder(ctx)
            .setTitle("🎲 学園ランダム表全7表ジェネレータ")
            .setMessage(generated)
            .setPositiveButton("チャットログに記録して依頼メモにする") { _, _ ->
                state.appendGm(generated.trim())
                onUpdated()
            }
            .setNeutralButton("もう一度振る") { _, _ ->
                showSevenRandomTablesGeneratorDialog(ctx, state, onUpdated)
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showDepartmentRibbonClubPicker(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        StyledChoiceDialog.show(ctx, "🎓", "① 専攻学科（全13学科）を選択", "履修する学科を選択してください。", THIRTEEN_DEPARTMENTS.toTypedArray()) { dIdx ->
            state.setCount("ysz_dept_idx", dIdx)
            val gradeItems = (RIBBON_GRADES.map { it.second } + "🌟 白飛び（1年白リボンから上級学年へ飛び級進級！）").toTypedArray()
            StyledChoiceDialog.show(ctx, "🎀", "② 学年リボン（6色＋白飛び）を選択", "『七色のマナ』の学年リボン色を選択してください（p.36）。", gradeItems) { gIdx ->
                if (gIdx == 6) {
                    state.setCount("ysz_grade", 3)
                    state.setFlag("ysz_white_jump", true)
                } else {
                    state.setCount("ysz_grade", gIdx + 1)
                    state.setFlag("ysz_white_jump", false)
                }
                StyledChoiceDialog.show(ctx, "🎭", "③ 所属部活動（強化指定部4／一般部5／野良部3）を選択", "所属する部活動・同好会を選択してください（pp.38-39）。", ACADEMY_CLUBS.toTypedArray()) { cIdx ->
                    state.setCount("ysz_club_idx", cIdx)
                    state.appendSystem("🎓 学籍登録更新：【${departmentName(state)} ／ ${ribbonName(state)} ／ ${clubName(state)}】")
                    onUpdated()
                }
            }
        }
    }

    private fun showBottleAndSchoolMenu(ctx: Context, onUpdated: () -> Unit) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        if (party.isEmpty()) {
            Toast.makeText(ctx, "パーティにキャラクターがいません", Toast.LENGTH_SHORT).show()
            return
        }
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🧪",
            title = "〈ボトルドール〉工房 ＆『七色のマナ』特別魔法行使学",
            subtitle = "対象PCを選択して〈ボトルドール〉（Lv1〜4シート・ガッチャ/ミィシャ設定）または『七色のマナ』特別魔法行使学（《ストリームマジック》《バーストマジック》《リミットオーバー》）を開きます。",
            items = party.flatMap { pc ->
                listOf(
                    "🧪 ${pc.characterName}：〈ボトルドール〉工房（${if (pc.bottleDollConfig.owned) "Lv.${pc.bottleDollConfig.level} [${pc.bottleDollConfig.currentCell().label}]" else "新規入手"}）",
                    "🥋 ${pc.characterName}：『七色のマナ』特別魔法行使学・流派ワークショップ"
                )
            }.toTypedArray()
        ) { idx ->
            val targetPc = party[idx / 2]
            if (idx % 2 == 0) {
                MartialSchoolCatalog.showBottleDollDialog(ctx, targetPc) { onUpdated() }
            } else {
                MartialSchoolCatalog.showMartialSchoolWorkshopDialog(ctx, Sw25Database.getInstance(ctx), targetPc) { onUpdated() }
            }
        }
    }

    private fun showYushizFiveDistrictsGuideDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val spots = arrayOf(
            "🏛 東区：公王城（大奥・貴族サロン）・ロタ邸・魔法ギルド連盟本部・高級魔法工芸品街・魔導公立図書館・カルディア出版・御料林",
            "⛲ 中央区：中央広場「潔き噴水」・魔法アリーナ・ロタ・マギカ・“緑の神殿”・〈螺旋する宿命〉・“刑吏館”・パライバ宝飾店・“魔女のポケット/釜”・“ネクスト・ドア”",
            "🐸 南区：南門前ゴーレム通り・軍宿営所・“旅の仲間資料館”(5F)・“ロード・ロード”・蛙の小路“蛙ショップ”・“答えは舌の上”・猫の小路・“働き蜂の落とし物”・〈はじける果実〉",
            "🌙 西区：衛兵駐在所“狼の寝床”・慈愛の孤児院・貧民街・夢うつつ通り・魔法怪盗団の噂",
            "🍜 北区：学園前商店街・ハラペコ満腹通り「爆熱屋」・スイーツ通り・古本街・ガラクタ横町・泥棒市・下宿街（貧乏/富裕）・夕闇街・遊技街・魔物屋",
            "🌲 都市周辺：“魔力の森”コロロポッカ・地下通路・ジャムヴェールの障壁・燃える山・ヤヴィーの海岸・ヴェイネの工房"
        )
        StyledChoiceDialog.show(ctx, "🏙", "ユーシズ魔導公国 全5区画＆都市周辺ガイド（pp.8-45）", "散策・聞き込みを行うエリアを選択してください。", spots) { idx ->
            state.appendGm("🏙 【ユーシズ散策】${spots[idx]} を巡り、街の活気と魔導文化に触れた。（世界地図の『🏛 施設』『👤 NPC』タブから全48名の公式NPCとの個別対話・コネクション獲得や施設利用も行えます！）")
            onUpdated()
        }
    }
}
