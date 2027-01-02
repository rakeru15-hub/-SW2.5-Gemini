package com.example.sw25floating.scenario

import android.content.Context
import android.widget.Toast
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.FellowActionRow
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.world.RaxiaWorldRepository

/**
 * 『ソード・ワールド2.5 サプリメント ブルライト博物誌』第五部（pp.128-141）
 * 公式シティアドベンチャー『マカジャハットの闇』＆公式フェロー『アナベル・リトレ』完全進行エンジン
 * - 適正レベル：5レベル（3〜5人） ／ 舞台：“大舞台”マカジャハット王国
 * - 全8日間 × 1日4タイムスロット（朝・昼・夕・夜）の時間管理と全10ロケーション都市捜査マップ
 * - 3日目夜：港湾倉庫街での水棲蛮族ゼアネモ強襲戦
 * - 5日目夜：国立劇場・貴賓席での“情熱の舞姫”ミラーナ特別公演＆黒幕クラウラの密談盗聴イベント
 * - 7日目：マカジャハット沖・洋上迎撃決戦（ゼアネモライダー率いる精鋭部隊）＆エピローグ清算
 */
object MakajahatDarknessScenarioEngine {

    const val SCENARIO_ID = "burlight_makajahat_darkness"

    private const val CNT_DAY = "mk_day"         // 1..8
    private const val CNT_SLOT = "mk_slot"       // 0:朝, 1:昼, 2:夕, 3:夜
    private const val CNT_CLUES = "mk_clues"     // 証拠ポイント

    private val SLOT_LABELS = listOf("🌅 朝", "☀️ 昼", "🌇 夕方", "🌙 夜")

    val CITY_MAP_SPEC: DungeonFloorSpec by lazy {
        DungeonFloorSpec(
            floorId = "makajahat_city_darkness",
            title = "マカジャハット王都・捜査街区マップ（『マカジャハットの闇』）",
            rooms = listOf(
                DungeonRoomNode("MK_GUILD", "①", "ギルド〈夕焼けのダンサー〉", 220, 480, "💃"),
                DungeonRoomNode("MK_INTEL", "②", "マカジャハット軍情報部", 450, 260, "🛡"),
                DungeonRoomNode("MK_INN", "③", "宿酒場〈朝焼けのさざ波亭〉", 220, 700, "🍺"),
                DungeonRoomNode("MK_EMB_RAJAHA", "④", "ラージャハ帝国大使館", 650, 300, "🦅"),
                DungeonRoomNode("MK_EMB_MIRAGE", "⑤", "ミラージュ連邦大使館", 780, 470, "🌈"),
                DungeonRoomNode("MK_EMB_HARVES", "⑥", "ハーヴェス王国大使館", 640, 680, "⚓"),
                DungeonRoomNode("MK_THEATER", "⑦", "マカジャハット国立劇場", 480, 500, "🎭"),
                DungeonRoomNode("MK_HARBOR", "⑧", "港湾倉庫街（第4埠頭）", 260, 880, "📦"),
                DungeonRoomNode("MK_COUNCIL", "⑨", "十三議会街・議員邸", 760, 180, "🏛"),
                DungeonRoomNode("MK_SEA", "⑩", "マカジャハット沖・迎撃海域", 480, 920, "🌊", environment = "自然")
            ),
            edges = listOf(
                DungeonDoorEdge("e1", "MK_GUILD", "MK_INN", "歓楽通り"),
                DungeonDoorEdge("e2", "MK_GUILD", "MK_THEATER", "劇場大通り"),
                DungeonDoorEdge("e3", "MK_GUILD", "MK_INTEL", "王城参道"),
                DungeonDoorEdge("e4", "MK_INTEL", "MK_EMB_RAJAHA", "外交官街"),
                DungeonDoorEdge("e5", "MK_INTEL", "MK_COUNCIL", "議会坂"),
                DungeonDoorEdge("e6", "MK_THEATER", "MK_EMB_RAJAHA", "北広場"),
                DungeonDoorEdge("e7", "MK_THEATER", "MK_EMB_MIRAGE", "東回廊"),
                DungeonDoorEdge("e8", "MK_THEATER", "MK_EMB_HARVES", "南運河"),
                DungeonDoorEdge("e9", "MK_INN", "MK_HARBOR", "港湾路"),
                DungeonDoorEdge("e10", "MK_EMB_HARVES", "MK_HARBOR", "海岸通り"),
                DungeonDoorEdge("e11", "MK_HARBOR", "MK_SEA", "出港航路")
            )
        )
    }

    /**
     * 『ブルライト博物誌』p.141 公式フェロー『アナベル・リトレ』（エルフ／女／32歳・Lv5）完全データ
     */
    fun buildAnnabelleFellow(): FellowProfile = FellowProfile(
        id = "burlight_fellow_annabelle",
        name = "アナベル・リトレ（ブルライト公式フェロー）",
        level = 5,
        race = "エルフ",
        skillsSummary = "フェンサー5 / フェアリーテイマー5 / スカウト4（MP35・報酬要求なし）",
        wantsReward = false,
        preferFrontline = true,
        bioNote = "『ブルライト博物誌』p.141収録（32歳女性エルフ）。ラージャハ帝国精鋭「砂鷲団」のエージェント。妖精魔法と軽剣〈フリッサ〉のマルチアクションで戦う頼れる同行フェロー。",
        rows = listOf(
            FellowActionRow(
                "1〜2", 7, listOf(
                    FellowActionOption(
                        title = "妖精魔法【プライマリィヒーリング】（射程10m）",
                        dialogue = "「大丈夫か!? 妖精の癒やしを！」",
                        actionKind = "heal_single",
                        achieveVal = 16,
                        fixedVal = 13,
                        resistType = "none",
                        costNote = "MP5"
                    )
                )
            ),
            FellowActionRow(
                "3〜4", 8, listOf(
                    FellowActionOption(
                        title = "妖精魔法【フレイムアロー】（炎射撃）",
                        dialogue = "「炎の妖精よ！ 灰燼と帰せ！」",
                        actionKind = "mag_attack_single",
                        achieveVal = 17,
                        k = 20,
                        crit = 10,
                        bonusVal = 9,
                        element = "炎",
                        resistType = "mnd_half",
                        costNote = "MP6"
                    )
                )
            ),
            FellowActionRow(
                "5", 9, listOf(
                    FellowActionOption(
                        title = "〈フリッサ〉で近接攻撃",
                        dialogue = "「逃がさん！ 砂鷲の刃を受けろ！」",
                        actionKind = "phys_melee",
                        achieveVal = 17,
                        k = 15,
                        crit = 9,
                        bonusVal = 7,
                        costNote = "なし"
                    )
                )
            ),
            FellowActionRow(
                "6", 10, listOf(
                    FellowActionOption(
                        title = "《マルチアクション》〈フリッサ〉＋【フレイムアロー】",
                        dialogue = "「とどめを刺す！ 閃け、剣と炎よ！」",
                        actionKind = "mag_attack_single",
                        achieveVal = 19,
                        k = 20,
                        crit = 9,
                        bonusVal = 16,
                        element = "炎",
                        resistType = "mnd_half",
                        costNote = "MP6/次手番休み"
                    )
                )
            )
        )
    )

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        state.inDungeonMapMode = true
        if (state.currentRoomId.isBlank()) state.currentRoomId = "MK_GUILD"
        state.visitedRooms.add(state.currentRoomId)
        if (state.count(CNT_DAY, 0) <= 0) state.setCount(CNT_DAY, 1)

        if (state.chatHistory.isEmpty()) {
            state.sceneId = "mk_intro"
            state.appendGm(
                "極彩色の衣装マカジャハット・モトリーが舞い、歌劇の旋律が潮風に乗る“大舞台”マカジャハット王国。\n" +
                    "冒険者ギルド支部〈夕焼けのダンサー〉を訪れたあなたたちは、元一流バトルダンサーでもある支部長エルモライ・レズニンから奥の個室へ招き入れられました。",
                "🎭 シティアドベンチャー『マカジャハットの闇』（適正Lv.5）"
            )
            state.appendNpc(
                "エルモライ・レズニン",
                "〈夕焼けのダンサー〉支部長・人間男34歳",
                "💃",
                "#F59E0B",
                "「よく来てくれたな。実は今日、マカジャハット王国軍の情報部長ヤロスラフ殿から、腕が立ち口も堅い外来の冒険者を極秘に紹介してほしいと頼まれていてね。まずは情報部で詳しい話を聞いてみてくれ」"
            )
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val day = state.count(CNT_DAY, 1)
        val slot = SLOT_LABELS.getOrElse(state.count(CNT_SLOT, 0).coerceIn(0, 3)) { "🌅 朝" }
        val clues = state.count(CNT_CLUES, 0)
        val roomName = CITY_MAP_SPEC.rooms.firstOrNull { it.id == state.currentRoomId }?.name ?: "王都街区"
        val fellowTag = if (state.flag("mk_annabelle_joined")) " ｜ 🤝アナベル同行" else ""
        val doneTag = if (state.isCompleted) " ｜ 🏆事件解決済" else ""
        return "第${day}日目（全8日）$slot ｜ 📍$roomName ｜ 🔍証拠:${clues}件$fellowTag$doneTag"
    }

    private fun advanceTimeSlot(context: Context, state: ScenarioRuntimeState, slots: Int = 1) {
        repeat(slots) {
            var day = state.count(CNT_DAY, 1)
            var slot = state.count(CNT_SLOT, 0) + 1
            if (slot >= 4) {
                slot = 0
                day = (day + 1).coerceAtMost(8)
                // 日付跨ぎで宿休養相当のHP/MP回復＆世界暦進行
                RaxiaWorldRepository.advanceWorldHours(context, 6)
                for ((cid, st) in state.pcStatuses.entries.toList()) {
                    state.pcStatuses[cid] = st.copy(currentHp = st.maxHp, currentMp = st.maxMp)
                }
                state.appendSystem("🌙 夜が明け、第${day}日目の朝を迎えました（パーティ全員のHP・MPが全快）。", "日付進行")
            } else {
                RaxiaWorldRepository.advanceWorldHours(context, 4)
            }
            state.setCount(CNT_DAY, day)
            state.setCount(CNT_SLOT, slot)
        }

        val curDay = state.count(CNT_DAY, 1)
        val curSlot = state.count(CNT_SLOT, 0)

        // 3日目夜イベント：港湾倉庫街の急襲告知
        if (curDay >= 3 && curSlot == 3 && !state.flag("mk_day3_battle_done") && !state.flag("mk_day3_alerted")) {
            state.setFlag("mk_day3_alerted", true)
            state.appendGm(
                "第3日目の夜――〈朝焼けのさざ波亭〉のカル・ブランドから緊急の伝令が飛び込んできました！\n" +
                    "「大変だ！ 港湾倉庫街の第4埠頭に、怪しい密輸船と武装した影が集まっている。ラージャハ大使館の紋章を偽装した木箱を運び込んでいるぞ！」",
                "🚨 緊急イベント発生（港湾倉庫街）"
            )
        }
        // 5日目夕〜夜イベント：国立劇場特別公演と貴賓席密談
        if (curDay >= 5 && curSlot >= 2 && state.flag("mk_day3_battle_done") && !state.flag("mk_day5_theater_done") && !state.flag("mk_day5_alerted")) {
            state.setFlag("mk_day5_alerted", true)
            state.appendGm(
                "第5日目の宵――今夜はマカジャハット国立劇場にて“情熱の舞姫”ミラーナの特別公演が開かれ、各国大使と十三議会の有力者が一堂に会します！\n" +
                    "反女王派の黒幕が貴賓席の裏で密談を行う絶好の機会です。『⑦ マカジャハット国立劇場』へ向かいましょう！",
                "🎭 重要イベント発生（国立劇場）"
            )
        }
        // 7日目イベント：洋上迎撃決戦解禁
        if (curDay >= 7 && state.flag("mk_day5_theater_done") && !state.flag("mk_day7_battle_done") && !state.flag("mk_day7_alerted")) {
            state.setFlag("mk_day7_alerted", true)
            state.appendNpc(
                "ヤロスラフ・ゴリエフ",
                "マカジャハット軍情報部長",
                "🛡",
                "#38BDF8",
                "「諸君が集めてくれた決定的証拠により、反女王派の首謀者クラウラ・リューキンが今夜、マカジャハット沖で水棲蛮族ゼアネモライダーの襲撃部隊を手引きする計画が判明した！ 迎撃船の用意は整っている。『⑩ マカジャハット沖・迎撃海域』から出撃してくれ！」"
            )
        }
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()
        if (state.isCompleted) {
            out.add(ScenarioChoiceOption("mk_replay_reset", "🔄", "『マカジャハットの闇』を最初から再プレイする", "", "進行リセット", "sub"))
            out.add(ScenarioChoiceOption("mk_back_world", "🗺", "マカジャハット王国の街へ戻る", "", "", "move"))
            return out
        }

        val room = state.currentRoomId.ifBlank { "MK_GUILD" }
        val day = state.count(CNT_DAY, 1)

        // 依頼正式受注前
        if (!state.flag("mk_accepted_mission")) {
            out.add(
                ScenarioChoiceOption(
                    "mk_accept_briefing", "🛡", "軍情報部長ヤロスラフから極秘依頼を受ける",
                    "「情報部長ヤロスラフ殿にお会いし、詳しい事情を伺いましょう」",
                    "情報部へ移動・捜査開始", "primary"
                )
            )
            out.add(ScenarioChoiceOption("mk_back_world", "🗺", "いったん街へ戻る", "", "", "move"))
            return out
        }

        // 緊急・重要フェーズ優先アクション
        if ((state.flag("mk_day3_alerted") || (day >= 3 && room == "MK_HARBOR")) && !state.flag("mk_day3_battle_done")) {
            out.add(
                ScenarioChoiceOption(
                    "mk_trigger_day3_warehouse", "⚔", "【3日目夜・緊急】港湾倉庫街の第4埠頭へ突入する！",
                    "「偽装工作の現場を押さえるぞ！ 第4埠頭の倉庫を包囲しろ！」",
                    "水棲蛮族ゼアネモ部隊との戦闘", "combat"
                )
            )
        }
        if ((state.flag("mk_day5_alerted") || (day >= 5 && state.flag("mk_day3_battle_done"))) && !state.flag("mk_day5_theater_done")) {
            out.add(
                ScenarioChoiceOption(
                    "mk_trigger_day5_theater", "🎭", "【5日目夜・重要】国立劇場・貴賓席裏の密談を盗聴・追跡する",
                    "「ミラーナの舞台に観客が釘付けになっている隙に、貴賓席回廊の黒幕を突き止めよう！」",
                    "隠密＆聞き耳判定", "check"
                )
            )
        }
        if (state.flag("mk_day5_theater_done") && !state.flag("mk_day7_battle_done")) {
            out.add(
                ScenarioChoiceOption(
                    "mk_trigger_day7_seabattle", "🌊", "【最終決戦】迎撃船で出港し、ゼアネモライダー強襲部隊＆黒幕クラウラを討つ！",
                    "「マカジャハットの舞台は蛮族にも陰謀にも渡さない――迎撃船、出港だ！」",
                    "Lv7ゼアネモライダー部隊との洋上決戦", "combat"
                )
            )
        }
        if (state.flag("mk_day7_battle_done") && !state.isCompleted) {
            out.add(
                ScenarioChoiceOption(
                    "mk_epilogue_settle", "👑", "女王イェキュラ＆情報部長ヤロスラフへ勝利報告し報酬を受け取る",
                    "「これにてマカジャハットを覆っていた闇は晴れました！」",
                    "報酬・経験点・名誉点精算", "primary"
                )
            )
            return out
        }

        // 現在地ごとの都市捜査アクション（1アクション＝1タイムスロット経過）
        when (room) {
            "MK_GUILD" -> {
                if (!state.flag("mk_clue_guild")) {
                    out.add(ScenarioChoiceOption("mk_inv_guild", "🎲", "支部長エルモライに反女王派と最近の不審な依頼を聞き込む", "「エルモライ支部長、最近街で妙な動きや荒事の噂はありませんか？」", "聞き込み判定(目標13)・1枠経過", "check"))
                }
            }
            "MK_INTEL" -> {
                if (!state.flag("mk_clue_intel")) {
                    out.add(ScenarioChoiceOption("mk_inv_intel", "🎲", "情報部の押収資料・外交暗号記録を調査する", "「情報部の記録から、反女王派と外部勢力の資金の流れを洗わせてください」", "文献判定(目標14)・1枠経過", "check"))
                }
            }
            "MK_INN" -> {
                if (!state.flag("mk_clue_inn")) {
                    out.add(ScenarioChoiceOption("mk_inv_inn", "🎲", "〈朝焼けのさざ波亭〉でカル・ブランドと船乗りたちに聞き込む", "「カル、港の船乗りたちの間で最近見慣れない船の噂は出ていないかい？」", "聞き込み判定(目標12)・1枠経過", "check"))
                }
            }
            "MK_EMB_RAJAHA" -> {
                if (!state.flag("mk_annabelle_joined")) {
                    out.add(ScenarioChoiceOption("mk_join_annabelle", "🤝", "ラージャハ大使ナセラ＆砂鷲団『アナベル・リトレ』と面会し共闘を結ぶ", "「ラージャハに濡れ衣を着せようとする陰謀を追っています。力を合わせましょう！」", "公式フェロー『アナベル(Lv5)』同行加入！", "primary"))
                }
                if (!state.flag("mk_clue_rajaha")) {
                    out.add(ScenarioChoiceOption("mk_inv_rajaha", "🎲", "盗まれたラージャハ外交封印木箱の経路を調べる", "「大使館から紛失したという木箱の搬出経路を調べさせてください」", "探索判定(目標13)・1枠経過", "check"))
                }
            }
            "MK_EMB_MIRAGE" -> {
                if (!state.flag("mk_clue_mirage")) {
                    out.add(ScenarioChoiceOption("mk_inv_mirage", "🎲", "ミラージュ大使ヴァレリアンから社交界の噂と魔域観測情報を聞く", "「ヴァレリアン大使、貴賓席に出入りする議員派閥の動向をご存じですか？」", "見識判定(目標13)・1枠経過", "check"))
                }
            }
            "MK_EMB_HARVES" -> {
                if (!state.flag("mk_clue_harves")) {
                    out.add(ScenarioChoiceOption("mk_inv_harves", "🎲", "ハーヴェス大使ダントンに南岸の水棲蛮族ゼアネモ動向を確認し海軍協力を要請", "「ダントン大使、マカジャハット近海に水棲蛮族ゼアネモが潜んでいる可能性があります！」", "聞き込み判定(目標14)→洋上決戦支援", "check"))
                }
            }
            "MK_THEATER" -> {
                if (!state.flag("mk_clue_theater")) {
                    out.add(ScenarioChoiceOption("mk_inv_theater", "🎲", "国立劇場の楽屋で“情熱の舞姫”ミラーナと舞台裏の警備導線を調査する", "「ミラーナさん、特別公演当日の貴賓席周りの構造を確かめさせてください」", "探索判定(目標13)→5日目盗聴+2ボーナス", "check"))
                }
            }
            "MK_HARBOR" -> {
                if (!state.flag("mk_clue_harbor")) {
                    out.add(ScenarioChoiceOption("mk_inv_harbor", "🎲", "第4埠頭の潮溜まりと荷揚げ痕跡を調べる", "「この海水と粘液の跡……ただの密輸商人じゃないぞ」", "危険感知/探索判定(目標13)・1枠経過", "check"))
                }
            }
            "MK_COUNCIL" -> {
                if (!state.flag("mk_clue_council")) {
                    out.add(ScenarioChoiceOption("mk_inv_council", "🎲", "十三議会街で議員令嬢ケイトリンと接触し反女王派の急先鋒を探る", "「ケイトリン様、議会の陰で過激な手段を主張している人物に心当たりは？」", "聞き込み判定(目標14)→黒幕クラウラ浮上", "check"))
                }
            }
        }

        // 街区移動メニュー（マップタップでも移動可）
        val destinations = listOf(
            "MK_GUILD" to "① ギルド〈夕焼けのダンサー〉",
            "MK_INTEL" to "② マカジャハット軍情報部",
            "MK_INN" to "③ 宿酒場〈朝焼けのさざ波亭〉",
            "MK_EMB_RAJAHA" to "④ ラージャハ帝国大使館（アナベル）",
            "MK_EMB_HARVES" to "⑥ ハーヴェス王国大使館",
            "MK_EMB_MIRAGE" to "⑤ ミラージュ連邦大使館",
            "MK_THEATER" to "⑦ マカジャハット国立劇場（ミラーナ）",
            "MK_HARBOR" to "⑧ 港湾倉庫街（第4埠頭）",
            "MK_COUNCIL" to "⑨ 十三議会街・ジャンドナート邸"
        ).filter { it.first != room }

        for ((destId, label) in destinations) {
            out.add(ScenarioChoiceOption("move_$destId", "🚶", "$label へ移動", "", "街区移動（時間消費なし）", "move"))
        }

        out.add(ScenarioChoiceOption("mk_wait_slot", "⏳", "1タイムスロット進めて次の時間帯を待つ", "", "朝→昼→夕→夜", "sub"))
        out.add(ScenarioChoiceOption("mk_back_world", "🗺", "マカジャハット王国の街画面へ戻る", "", "進行状態は自動保存", "sub"))
        return out
    }

    fun handleChoice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onNavigateWorldMap: () -> Unit,
        onUpdated: () -> Unit
    ) {
        if (choice.playerSpeechText.isNotBlank()) {
            state.appendPlayer(choice.playerSpeechText)
        }

        when {
            choice.id == "mk_back_world" -> {
                ScenarioSaveRepository.saveState(context, state)
                onNavigateWorldMap()
            }
            choice.id == "mk_replay_reset" -> {
                ScenarioSaveRepository.resetState(context, SCENARIO_ID)
                state.chatHistory.clear()
                state.flags.clear()
                state.counters.clear()
                state.isCompleted = false
                state.currentRoomId = "MK_GUILD"
                ensureInitialized(context, state)
                onUpdated()
            }
            choice.id == "mk_accept_briefing" -> {
                state.setFlag("mk_accepted_mission", true)
                state.currentRoomId = "MK_INTEL"
                state.visitedRooms.add("MK_INTEL")
                state.appendGm("マカジャハット王国軍・情報部庁舎の一室。鋭い眼差しの情報部長ヤロスラフ・ゴリエフが地図を広げて一行を迎えました。", "🛡 軍情報部ブリーフィング")
                state.appendNpc(
                    "ヤロスラフ・ゴリエフ",
                    "マカジャハット軍情報部長・人間男39歳",
                    "🛡",
                    "#38BDF8",
                    "「単刀直入に言おう。“お手玉女王”イェキュラ陛下の開明路線に反発する過激派が、数日後の国立劇場・外交特別公演を狙って騒乱を企てている。しかも連中はラージャハ帝国大使ナセラ殿に罪を着せ、両国を戦争へ導こうとしている節があるのだ。8日以内に黒幕と実行部隊を突き止め、陰謀を粉砕してほしい。前金として1人500Gを支給しよう！」"
                )
                val party = ScenarioPartyHelper.loadActiveParty(context)
                for (pc in party) {
                    CharacterRepository.recordBattleReward(context, pc.id, 0, 500, "『マカジャハットの闇』捜査前金")
                }
                state.appendSystem("💰 軍情報部から捜査活動費として各PCに +500 G が支給されました！（まずは④ラージャハ大使館や③さざ波亭、⑧港湾倉庫街などを巡って証拠を集めましょう）", "依頼受注")
                onUpdated()
            }
            choice.id.startsWith("move_") -> {
                val dest = choice.id.removePrefix("move_")
                state.currentRoomId = dest
                state.visitedRooms.add(dest)
                val node = CITY_MAP_SPEC.rooms.firstOrNull { it.id == dest }
                state.appendGm("『${node?.name ?: dest}』へ足を運びました。", "📍 ${node?.name ?: dest}")
                onUpdated()
            }
            choice.id == "mk_wait_slot" -> {
                advanceTimeSlot(context, state, 1)
                onUpdated()
            }
            choice.id == "mk_join_annabelle" -> {
                state.setFlag("mk_annabelle_joined", true)
                val fellow = buildAnnabelleFellow().copy(inParty = true)
                val existing = FellowRepository.loadAll(context).filterNot { it.id == fellow.id }
                FellowRepository.saveAll(context, existing + fellow)
                state.appendNpc(
                    "ナセラ・ホルブ",
                    "駐マカジャハット・ラージャハ帝国大使（タンノズ系ウィークリング男44歳）",
                    "🦅",
                    "#F59E0B",
                    "「おお、ヤロスラフ殿が遣わした冒険者の方々ですか！ 私の公印が押された木箱が何者かに盗まれ、身に覚えのない密輸の嫌疑をかけられ困り果てていたのです……」"
                )
                state.appendNpc(
                    "アナベル・リトレ",
                    "ラージャハ「砂鷲団」エージェント・エルフ女32歳（公式Lv5フェロー）",
                    "🗡",
                    "#34D399",
                    "「私は砂鷲団のアナベル・リトレ。皇帝陛下の命でナセラ大使の護衛と真相究明にあたっている。これより私も剣と妖精魔法で諸君に同行しよう！」"
                )
                state.appendSystem("🤝 公式フェロー『アナベル・リトレ』（Lv.5 エルフ：フェンサー5／フェアリーテイマー5／スカウト4）がパーティのフェロー枠に加入しました！", "公式フェロー加入")
                onUpdated()
            }
            choice.id == "mk_inv_guild" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_guild", "〈夕焼けのダンサー〉での裏情報聞き込み", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き込み")
                    state.setFlag("mk_clue_guild", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.appendNpc("エルモライ・レズニン", "〈夕焼けのダンサー〉支部長", "💃", "#F59E0B", "「そういえば最近、素性を隠した貴族風の女が荒くれ者の水夫たちを大金で雇おうとして断られていたな。第4埠頭の空き倉庫を借り上げているらしいぞ」")
                    } else {
                        state.appendNpc("エルモライ・レズニン", "〈夕焼けのダンサー〉支部長", "💃", "#94A3B8", "「港の方で少し不穏な金回りの噂があるな。〈朝焼けのさざ波亭〉のカルにも聞いてみるといい」")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_intel" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_intel", "情報部の税関・暗号記録照合", CheckSkillKind.LITERATURE_SEARCH, CheckExecutionMode.PARTY_ANY_ONE, 14)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "文献調査")
                    state.setFlag("mk_clue_intel", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.appendGm("税関帳簿の改竄跡を発見！ ラージャハ大使館宛ての正規荷物の番号を写し取った偽造通関証が、旧貴族リューキン家の関連商会から発行されていました！（証拠+1）", "📄 証拠獲得")
                    } else {
                        state.appendGm("膨大な帳簿に苦戦しましたが、港湾倉庫街の通関記録に不自然な空白があることは掴めました。", "📄 調査")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_inn" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_inn", "〈朝焼けのさざ波亭〉での船乗り聞き込み", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き込み")
                    state.setFlag("mk_clue_inn", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.appendNpc("カル・ブランド", "〈朝焼けのさざ波亭〉冒険者・ナイトメア男23歳", "🍺", "#38BDF8", "「沖の暗礁地帯で、夜な夜な青い発光信号と巨大な海蜥蜴の影を見た漁師がいるぜ。水棲蛮族ゼアネモの連中が誰かと連絡を取ってるに違いねえ！」")
                    } else {
                        state.appendNpc("カル・ブランド", "〈朝焼けのさざ波亭〉冒険者", "🍺", "#94A3B8", "「最近第4埠頭の夜警が妙に手薄だ。3日目の夜あたり私が張り込んで異変があれば知らせてやるよ！」")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_rajaha" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_rajaha", "ラージャハ大使館搬出路の痕跡調査", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "探索")
                    state.setFlag("mk_clue_rajaha", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.appendGm("裏門の荷車轍から、港湾第4埠頭特有の赤錆砂と海藻片を検出しました！ 木箱は第4埠頭へ運ばれています。（証拠+1）", "🔍 証拠獲得")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_mirage" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_mirage", "ミラージュ大使ヴァレリアンとの外交情勢分析", CheckSkillKind.LORE_SAGE, CheckExecutionMode.PARTY_ANY_ONE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "見識")
                    state.setFlag("mk_clue_mirage", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.appendNpc("ヴァレリアン・アルシェ", "ミラージュ連邦大使・人間男27歳", "🌈", "#A78BFA", "「女王陛下に反発する旧特権派の中でも、没落しかけたリューキン家の令嬢クラウラが最近急に羽振りが良くなっているのが気になりますね。5日目の国立劇場公演にも貴賓席を予約しているそうですよ」")
                    } else {
                        state.appendNpc("ヴァレリアン・アルシェ", "ミラージュ連邦大使", "🌈", "#94A3B8", "「5日目の国立劇場特別公演には全大使が出席します。そこが山場になるでしょう」")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_harves" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_harves", "ハーヴェス大使ダントンへの海防協力要請", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 14)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "外交交渉")
                    state.setFlag("mk_clue_harves", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.setFlag("mk_harves_navy_support", true)
                        state.appendNpc("ダントン・ジウジアーニ", "ハーヴェス王国大使・人間男53歳", "⚓", "#34D399", "「なんと、水棲蛮族ゼアネモを王都に引き入れる愚か者がいるとは！ よろしい、いざ洋上迎撃となれば我がハーヴェス護衛艦の銛打ち部隊に側面援護を命じておこう！」")
                    } else {
                        state.appendNpc("ダントン・ジウジアーニ", "ハーヴェス王国大使", "⚓", "#94A3B8", "「ゼアネモの毒触手と海蜥蜴は厄介だぞ。確たる証拠が揃えば護衛艇を出そう」")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_theater" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_theater", "国立劇場バックステージ＆貴賓席回廊の下見", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "探索")
                    state.setFlag("mk_clue_theater", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.setFlag("mk_theater_scout_bonus", true)
                        state.appendNpc("ミラーナ", "“情熱の舞姫”・メリア短命種女9歳", "🎭", "#F472B6", "「私の舞台を血で汚させたりしないわ！ 2階貴賓ボックス席の天井裏に通気回廊があるの。当日は私が最高の演舞で客席の視線をすべて引きつけてあげる！」")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_harbor" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_harbor", "港湾倉庫街・第4埠頭の痕跡調査", CheckSkillKind.SEARCH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "探索")
                    state.setFlag("mk_clue_harbor", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.setFlag("mk_warehouse_ambush_bonus", true)
                        state.appendGm("倉庫裏の桟橋にゼアネモ特有の吸盤跡と奇海の粘液を発見！ 突入時の先制・奇襲ルートを完全に把握しました！（証拠+1）", "📦 証拠獲得")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_inv_council" -> {
                onRequestCheck(
                    ActionCheckSpec("mk_c_council", "十三議会街・ケイトリン令嬢からの聞き込み", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, 14)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き込み")
                    state.setFlag("mk_clue_council", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 1)
                        state.appendNpc("ケイトリン・ジャンドナート", "十三議会議員令嬢・人間女18歳", "🏛", "#FBBF24", "「お父様も心配していましたわ……クラウラ・リューキン様が『じきに海の盟友がイェキュラ女王の舞台を沈めてくれる』と酔って口走っていたそうですの！」")
                    } else {
                        state.appendNpc("ケイトリン・ジャンドナート", "十三議会議員令嬢", "🏛", "#94A3B8", "「反女王派の会合は5日目の国立劇場の夜に開かれると噂されていますわ」")
                    }
                    advanceTimeSlot(context, state, 1)
                    onUpdated()
                }
            }
            choice.id == "mk_trigger_day3_warehouse" -> {
                state.currentRoomId = "MK_HARBOR"
                state.visitedRooms.add("MK_HARBOR")
                state.appendGm(
                    "夜の帳が降りた港湾倉庫街・第4埠頭！\n" +
                        "ラージャハ大使館の盗難木箱に蛮族の武器を詰め替えていた水棲蛮族『ゼアネモアタッカー』と『ゼアネモシャーマン』が、あなたたちの姿を見て毒触手を逆立てました！",
                    "⚔ 第3日目イベント戦闘：第4埠頭倉庫"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "battle_mk_day3_warehouse",
                        title = "【マカジャハットの闇】第4埠頭・ゼアネモ工作部隊戦",
                        monsters = listOf(
                            "mon_bl_zeanemo_attacker" to 2,
                            "mon_bl_zeanemo_shaman" to 1
                        ),
                        leaderSwordShards = 3,
                        partyAmbushBonus = state.flag("mk_warehouse_ambush_bonus")
                    )
                )
            }
            choice.id == "mk_trigger_day5_theater" -> {
                state.currentRoomId = "MK_THEATER"
                state.visitedRooms.add("MK_THEATER")
                val bonus = if (state.flag("mk_theater_scout_bonus")) 2 else 0
                state.appendGm(
                    "満員の観客で埋め尽くされたマカジャハット国立劇場！\n" +
                        "舞台上で“情熱の舞姫”ミラーナが炎のような演舞を披露する中、あなたたちは貴賓席上部の回廊へ忍び寄り、黒幕の密談に耳を澄ませます！",
                    "🎭 第5日目夜：国立劇場・貴賓席潜入"
                )
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "mk_c_day5_wiretap",
                        title = "国立劇場・貴賓席裏の密談盗聴（聞き耳／隠密）",
                        skillKind = CheckSkillKind.LISTEN,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 14,
                        extraFlatBonus = bonus
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText(), "密談盗聴")
                    state.setFlag("mk_day5_theater_done", true)
                    if (res.overallSuccess) {
                        state.addCount(CNT_CLUES, 2)
                        state.setFlag("mk_wiretap_perfect", true)
                        state.appendNpc(
                            "クラウラ・リューキン",
                            "反イェキュラ派首謀者・人間女25歳",
                            "🌑",
                            "#FB7185",
                            "「……ええ、7日目の夜、沖合の暗礁でゼアネモライダーの本隊と合流します。ラージャハの偽装旗を掲げて港と劇場を焼き払えば、イェキュラ女王の治世もこれまでよ……！」"
                        )
                        state.appendGm("決定的な証言と沖合の合流座標を完全に掴みました！（証拠+2・洋上決戦での先制＆弱点看破ボーナス獲得！）", "🌟 盗聴大成功")
                    } else {
                        state.addCount(CNT_CLUES, 1)
                        state.appendGm("護衛の気配に阻まれ一部しか聞き取れませんでしたが、黒幕クラウラが7日目に沖合から水棲蛮族ゼアネモ本隊を引き入れる計画であることは判明しました！", "🎭 密談把握")
                    }
                    state.setCount(CNT_DAY, maxOf(state.count(CNT_DAY, 5), 7))
                    state.setCount(CNT_SLOT, 2)
                    state.setFlag("mk_day7_alerted", true)
                    onUpdated()
                }
            }
            choice.id == "mk_trigger_day7_seabattle" -> {
                state.currentRoomId = "MK_SEA"
                state.visitedRooms.add("MK_SEA")
                val navyThunder = if (state.flag("mk_harves_navy_support")) 8 else 0
                state.appendGm(
                    "月明かりが波頭を照らすマカジャハット沖！\n" +
                        "甲板で指揮を執る黒幕クラウラ・リューキンの船を護衛し、巨大な海棲大蜥蜴に跨った精鋭『ゼアネモライダー』が毒触手と三叉槍を構えて迎撃船へ乗り込んできました！" +
                        if (navyThunder > 0) "\n⚓ さらにハーヴェス大使館の要請を受けた護衛艦の支援射撃が敵陣に炸裂します！（開戦支援ダメージ8点！）" else "",
                    "🌊 クライマックス：マカジャハット沖・洋上決戦"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "battle_mk_day7_seabattle",
                        title = "【マカジャハットの闇・最終決戦】ゼアネモライダー強襲船団",
                        monsters = listOf(
                            "mon_bl_zeanemo_rider" to 1,
                            "mon_bl_zeanemo_attacker" to 2,
                            "mon_bl_zeanemo_shaman" to 1
                        ),
                        leaderSwordShards = 5,
                        partyAmbushBonus = state.flag("mk_wiretap_perfect"),
                        phantomWeaknessKnown = state.flag("mk_wiretap_perfect"),
                        openingThunderPts = navyThunder
                    )
                )
            }
            choice.id == "mk_epilogue_settle" -> {
                settleScenarioCompletion(context, state)
                onUpdated()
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
        when (battleId) {
            "battle_mk_day3_warehouse" -> {
                if (victory) {
                    state.setFlag("mk_day3_battle_done", true)
                    state.addCount(CNT_CLUES, 2)
                    state.addCount("mk_defeated_lv_sum", defeatedLvSum.coerceAtLeast(14))
                    state.appendGm(
                        "第4埠頭のゼアネモ工作部隊を撃破！\n" +
                            "倉庫内から盗まれたラージャハ大使館の木箱と、5日目の国立劇場特別公演で貴賓席に集まる首謀者へ宛てた暗号書簡を押収しました！（証拠+2）",
                        "✨ 第4埠頭制圧！"
                    )
                    if (state.count(CNT_DAY, 3) < 5) {
                        state.setCount(CNT_DAY, 5)
                        state.setCount(CNT_SLOT, 2)
                        state.setFlag("mk_day5_alerted", true)
                    }
                } else {
                    state.appendGm("ゼアネモ工作員の毒触手に阻まれ一時撤退しました。態勢を立て直して再び第4埠頭へ突入しましょう。", "⚠ 一時撤退")
                }
            }
            "battle_mk_day7_seabattle" -> {
                if (victory) {
                    state.setFlag("mk_day7_battle_done", true)
                    state.addCount("mk_defeated_lv_sum", defeatedLvSum.coerceAtLeast(21))
                    state.appendGm(
                        "海棲大蜥蜴を駆るゼアネモライダー部隊は海に沈み、退路を断たれた首謀者クラウラ・リューキンは軍情報部によって現行犯逮捕されました！\n" +
                            "朝焼けに染まるマカジャハット港へ凱旋し、女王イェキュラとヤロスラフ部長へ勝利報告を行いましょう！",
                        "🏆 洋上決戦勝利・黒幕捕縛！"
                    )
                } else {
                    state.appendGm("荒波の上の激戦で苦戦し一度船を退きました。HP・MPを整えて再出撃してください。", "⚠ 再戦準備")
                }
            }
        }
    }

    private fun settleScenarioCompletion(context: Context, state: ScenarioRuntimeState) {
        if (state.isCompleted) return
        state.isCompleted = true
        state.currentRoomId = "MK_THEATER"

        val clues = state.count(CNT_CLUES, 0)
        val clueBonusGold = (clues.coerceAtMost(6)) * 250 // 最大+1,500G
        val rewardGoldPerPc = 3500 + clueBonusGold
        val lvSum = state.count("mk_defeated_lv_sum", 35)
        val rewardExpPerPc = 1500 + lvSum * 10
        val rewardHonor = 35 + (clues.coerceAtMost(5) * 3) // 最大50名誉点

        val party = ScenarioPartyHelper.loadActiveParty(context)
        for (pc in party) {
            val updated = CharacterRepository.recordBattleReward(
                context = context,
                sheetId = pc.id,
                addExp = rewardExpPerPc,
                addMoney = rewardGoldPerPc,
                reason = "『マカジャハットの闇』クリア報酬（証拠${clues}件ボーナス込）"
            ) ?: pc
            CharacterRepository.upsert(context, updated.copy(honor = updated.honor + rewardHonor))
        }
        if (party.isNotEmpty()) {
            val leader = CharacterRepository.loadAll(context).first { it.id == party.first().id }
            val inv = RaxiaWorldRepository.addInventoryItem(
                leader.ownedInventory.toMutableList(),
                "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 400, 8
            )
            CharacterRepository.upsert(context, leader.copy(ownedInventory = inv))
        }

        state.appendNpc(
            "イェキュラ",
            "“お手玉女王”・マカジャハット王国女王（ナイトメア女23歳）",
            "👑",
            "#F472B6",
            "「見事な幕引きだったわ、旅の主役たち！ 我が国の舞台を血と陰謀から守り、ラージャハとの友情も繋ぎ止めてくれたこと、女王として心より礼を言うわ！」"
        )
        state.appendNpc(
            "アナベル・リトレ",
            "ラージャハ「砂鷲団」エージェント",
            "🗡",
            "#34D399",
            "「君たちと肩を並べて戦えたことを誇りに思う。これからもブルライトの旅路で力が必要なら、いつでもフェローとして声をかけてくれ！」"
        )
        state.appendSystem(
            "🎉 シナリオ『マカジャハットの闇』完全クリア！\n" +
                "・各PC報酬: +${rewardGoldPerPc} G（基本3,500G＋捜査証拠${clues}件ボーナス${clueBonusGold}G）\n" +
                "・各PC経験点: +${rewardExpPerPc} EXP ／ 名誉点: +${rewardHonor} 点 ／ 〈剣のかけら〉×8個獲得！",
            "シナリオ完結"
        )
        RaxiaWorldRepository.appendTravelLog(
            context,
            "【シナリオ踏破】『マカジャハットの闇』を解決！反女王派クラウラとゼアネモ襲撃団を撃破した（各PC +${rewardGoldPerPc}G / EXP+${rewardExpPerPc} / 名誉+${rewardHonor}）。"
        )
        Toast.makeText(context, "🎉 『マカジャハットの闇』クリア報酬を精算しました！", Toast.LENGTH_LONG).show()
    }
}
