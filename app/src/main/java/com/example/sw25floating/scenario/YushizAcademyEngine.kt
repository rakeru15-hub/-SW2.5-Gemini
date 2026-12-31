package com.example.sw25floating.scenario

import android.content.Context
import android.widget.Toast
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository

/**
 * 『魔導の学府ユーシズ』魔法学園『七色のマナ』＆公式シナリオエンジン
 * - 全13学科（真語/操霊/妖精/魔動機術/神聖/森羅/賦術/呪歌/騎芸/練技/召異/鼓咆/相域）履修＆6年制リボン（白/赤/黄/緑/青/紫）
 * - 「授業判定」: `(達成値 - 目標値) × 10` EXP 獲得システム
 * - 「魔技戦」演習バトル、〈ボトルドール〉工房、『七色のマナ』特別魔法行使学入門連携
 * - シナリオ① `yushiz_s1_unknown_heritage`: 『知られざる天地使いの遺産』（推奨Lv 3〜5）
 * - シナリオ② `yushiz_s2_white_black_heritage`: 『白と黒の遺産』（推奨Lv 5〜8）
 */
object YushizAcademyEngine {

    const val SCENARIO_YSZ1_ID = "yushiz_s1_unknown_heritage"
    const val SCENARIO_YSZ2_ID = "yushiz_s2_white_black_heritage"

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

    val YUSHIZ_CAMPUS_SPEC = DungeonFloorSpec(
        floorId = "yushiz_campus_map",
        title = "ユーシズ魔導公国5区画＆魔法学園『七色のマナ』・コロロポッカ遺跡マップ",
        rooms = listOf(
            DungeonRoomNode("Y_ACADEMY", "学園", "魔法学園『七色のマナ』本館（全13学科）", 500, 380, "🎓"),
            DungeonRoomNode("Y_SWEEPER", "支部", "学園ギルド〈マギスイーパー〉", 300, 360, "📜"),
            DungeonRoomNode("Y_ATELIER", "人形", "〈ボトルドール〉＆試作品工房", 700, 360, "🧪"),
            DungeonRoomNode("Y_ARENA", "魔技", "魔技戦・総合演習闘技場", 500, 580, "⚔️"),
            DungeonRoomNode("Y_PALACE", "中央", "中央区・大魔導公宮殿", 250, 600, "🏛"),
            DungeonRoomNode("Y_FOREST", "北森", "“魔力の森”コロロポッカ", 500, 160, "🌲", environment = "自然"),
            DungeonRoomNode("Y_RUIN_GEO", "天地", "天地使いの隠匿研究遺跡", 240, 150, "🧭", isDarkZone = true),
            DungeonRoomNode("Y_RUIN_WB", "白黒", "白と黒の双対魔導遺産", 760, 150, "☯️", isDarkZone = true)
        ),
        edges = listOf(
            DungeonDoorEdge("y1", "Y_ACADEMY", "Y_SWEEPER", "西回廊"),
            DungeonDoorEdge("y2", "Y_ACADEMY", "Y_ATELIER", "東研究棟路"),
            DungeonDoorEdge("y3", "Y_ACADEMY", "Y_ARENA", "南演習路"),
            DungeonDoorEdge("y4", "Y_ACADEMY", "Y_PALACE", "公都大通り"),
            DungeonDoorEdge("y5", "Y_ACADEMY", "Y_FOREST", "北区森門"),
            DungeonDoorEdge("y6", "Y_FOREST", "Y_RUIN_GEO", "相域の獣道"),
            DungeonDoorEdge("y7", "Y_FOREST", "Y_RUIN_WB", "双対封印扉", DoorLockKind.MAGIC_LOCK)
        )
    )

    private fun departmentName(state: ScenarioRuntimeState): String =
        THIRTEEN_DEPARTMENTS.getOrElse(state.count("ysz_dept_idx", 0)) { "真語魔法学科" }

    private fun ribbonName(state: ScenarioRuntimeState): String {
        val grade = state.count("ysz_grade", 1).coerceIn(1, 6)
        return RIBBON_GRADES.first { it.first == grade }.second
    }

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        state.inDungeonMapMode = true
        if (state.chatHistory.isNotEmpty()) return

        state.currentRoomId = "Y_SWEEPER"
        state.visitedRooms.addAll(listOf("Y_ACADEMY", "Y_SWEEPER", "Y_ATELIER", "Y_ARENA", "Y_FOREST"))

        if (state.scenarioId == SCENARIO_YSZ1_ID) {
            state.appendGm(
                "【魔導の学府ユーシズ①：『知られざる天地使いの遺産』】\nブルライト北東の魔法大国ユーシズ。6年制リボンと全13学科を擁する魔法学園『七色のマナ』構内の冒険者ギルド支部〈マギスイーパー〉にて、君たちに新たな調査依頼が提示された。"
            )
            state.appendNpc(
                "〈マギスイーパー〉学園依頼窓口",
                "『七色のマナ』構内ギルド担当官",
                "🎓",
                "#A78BFA",
                "「“魔力の森”コロロポッカの縁で、かつて学園に在籍した天地使い（ジオマンサー）の未登録研究遺跡が見つかりました。授業履修や〈ボトルドール〉の準備を整えたら、森を抜けて遺跡の遺産を調査・回収してください！」"
            )
        } else {
            state.appendGm(
                "【魔導の学府ユーシズ②：『白と黒の遺産』】\n“大魔導公”ヴァンデルケン・マグヌスが治めるユーシズに、古代魔法文明期の『白と黒の双対遺産』活性の兆候が観測された。学園の上級生たちも騒然とする中、精鋭パーティである君たちに極秘調査が託される。"
            )
            state.appendNpc(
                "ヴァンデルケン・マグヌス",
                "“大魔導公”（ユーシズ魔導公国君主）",
                "🧙",
                "#60A5FA",
                "「白きマナと黒きマナが共鳴し、高位の魔法生物コバルトスジルやベルバルブルが目覚めつつある。『七色のマナ』の叡智と君たちの剣で、暴走の核を鎮めてきてほしい」"
            )
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val dept = departmentName(state)
        val rib = ribbonName(state)
        val credits = state.count("ysz_class_credits", 0)
        return "🎓 $dept ／ $rib ｜ 履修単位: $credits ｜ 魔技戦勝数: ${state.count("ysz_arena_wins", 0)}"
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val out = mutableListOf<ScenarioChoiceOption>()

        // 学園共通システム（学科選択・授業判定・魔技戦・ボトルドール・特別魔法行使学）
        out.add(ScenarioChoiceOption("ysz_pick_dept", "🎀", "専攻学科（全13学科）＆学年リボンを変更・確認する", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("ysz_take_class", "📖", "【授業判定】講義・実技授業を受ける（(達成値-目標値)×10 EXP獲得！）", accentStyle = "check"))
        out.add(ScenarioChoiceOption("ysz_magi_battle", "⚔️", "【魔技戦】学園演習闘技場で学徒チームと公式魔技戦を行う", accentStyle = "combat"))
        out.add(ScenarioChoiceOption("ysz_bottle_school", "🧪", "〈ボトルドール〉工房 ／『七色のマナ』特別魔法行使学を開く", accentStyle = "sub"))

        if (!state.isCompleted) {
            if (state.scenarioId == SCENARIO_YSZ1_ID) {
                if (!state.flag("ysz1_forest_done")) {
                    out.add(ScenarioChoiceOption("ysz1_forest", "🌲", "“魔力の森”コロロポッカを踏破して遺跡入口を探す（自然探索 目標値11）", accentStyle = "check"))
                } else if (!state.flag("ysz1_guard_done")) {
                    out.add(ScenarioChoiceOption("ysz1_guard", "🧭", "天地使い遺跡・前室：魔力植物スタンロアー＆スジルを排除する", accentStyle = "combat"))
                } else {
                    out.add(ScenarioChoiceOption("ysz1_boss", "⚡", "天地使い遺跡・最奥：相域装置を守護するベルブル＆ファットブロブを撃破する！", accentStyle = "combat"))
                }
            } else {
                if (!state.flag("ysz2_seal_done")) {
                    out.add(ScenarioChoiceOption("ysz2_seal", "🔮", "双対封印扉の古代魔法文明語碑文を解読する（文献/見識 目標値14）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("ysz2_boss", "☯️", "『白と黒の遺産』最深部：コバルトスジル＆ベルバルブル決戦！", accentStyle = "combat"))
                }
            }
        } else {
            out.add(ScenarioChoiceOption("ysz_reset", "🔄", "シナリオ本編を最初からプレイする", accentStyle = "sub"))
        }

        out.add(ScenarioChoiceOption("ysz_return_map", "🗺", "ラクシア世界地図（ユーシズ）へ戻る", accentStyle = "primary"))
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
        when (choice.id) {
            "ysz_return_map" -> onNavigateWorldMap()
            "ysz_reset" -> {
                ScenarioSaveRepository.resetState(context, state.scenarioId)
                onNavigateWorldMap()
            }
            "ysz_pick_dept" -> {
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🎓",
                    title = "『七色のマナ』全13学科・履修登録",
                    subtitle = "専攻する学科を選択してください（授業判定のテーマに反映されます）。",
                    items = THIRTEEN_DEPARTMENTS.toTypedArray()
                ) { dIdx ->
                    state.setCount("ysz_dept_idx", dIdx)
                    state.appendSystem("🎀 専攻学科を【${THIRTEEN_DEPARTMENTS[dIdx]}】（${ribbonName(state)}）に登録しました！")
                    onUpdated()
                }
            }
            "ysz_take_class" -> {
                state.currentRoomId = "Y_ACADEMY"
                val dept = departmentName(state)
                val grade = state.count("ysz_grade", 1).coerceIn(1, 6)
                val dc = 9 + grade
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "ysz_class_check",
                        title = "『七色のマナ』$dept・授業判定（目標値$dc）",
                        skillKind = CheckSkillKind.ADV_INT,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = dc,
                        description = "ユーシズ選択ルール「授業判定」：目標値を上回った差分 × 10 点の経験点を獲得します（+1日経過）。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    RaxiaWorldRepository.advanceWorldHours(context, 24)
                    val margin = (res.highestTotal - dc).coerceAtLeast(0)
                    val gainedExp = if (res.overallSuccess) (margin.coerceAtLeast(1) * 10) else 0
                    if (gainedExp > 0) {
                        val credits = state.addCount("ysz_class_credits", 1)
                        if (credits % 2 == 0 && grade < 6) {
                            state.setCount("ysz_grade", grade + 1)
                        }
                        ScenarioPartyHelper.awardPartyGoldAndExp(
                            context, 0, gainedExp, 2, "『七色のマナ』$dept 授業判定（差分+$margin × 10EXP）"
                        )
                        state.appendGm(
                            "📖 講義と実技演習を見事修めた！達成値${res.highestTotal}（目標$dc）により各PCが【+${gainedExp} EXP / 名誉+2点】を獲得！（現在: ${ribbonName(state)}）"
                        )
                    } else {
                        state.appendGm("講義の難問に苦戦し単位取得はならなかったが、1日の学修を終えた。")
                    }
                    onUpdated()
                }
            }
            "ysz_magi_battle" -> {
                state.currentRoomId = "Y_ARENA"
                state.appendGm("『七色のマナ』総合演習闘技場！他学科のライバル学徒チーム（魔法の徒＆援護特化の魔法射手）との公式「魔技戦」が開幕する！")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz_battle_arena",
                        title = "『七色のマナ』公式魔技戦：ライバル魔法学徒戦",
                        monsters = listOf("mon_ysz_magic_disciple" to 2, "mon_ysz_magic_archer" to 1),
                        leaderSwordShards = 2
                    )
                )
            }
            "ysz_bottle_school" -> {
                state.currentRoomId = "Y_ATELIER"
                val party = ScenarioPartyHelper.loadActiveParty(context)
                val leader = party.firstOrNull()
                if (leader == null) {
                    Toast.makeText(context, "パーティにキャラクターがいません", Toast.LENGTH_SHORT).show()
                    return
                }
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🧪",
                    title = "ユーシズ学園工房＆特別魔法行使学",
                    subtitle = "対象PCを選択して〈ボトルドール〉入手・強化、または『七色のマナ』特別魔法行使学（《バーストマジック》《リミットオーバー》）の習得を行えます。",
                    items = party.flatMap { pc ->
                        listOf(
                            "🧪 ${pc.characterName}：〈ボトルドール〉工房（${if (pc.bottleDollConfig.owned) "Lv.${pc.bottleDollConfig.level}" else "新規入手"}）",
                            "🥋 ${pc.characterName}：『七色のマナ』特別魔法行使学・流派メニュー"
                        )
                    }.toTypedArray()
                ) { idx ->
                    val targetPc = party[idx / 2]
                    if (idx % 2 == 0) {
                        MartialSchoolCatalog.showBottleDollDialog(context, targetPc) { onUpdated() }
                    } else {
                        MartialSchoolCatalog.showMartialSchoolWorkshopDialog(
                            context, Sw25Database.getInstance(context), targetPc
                        ) { onUpdated() }
                    }
                }
            }
            "ysz1_forest" -> {
                state.currentRoomId = "Y_FOREST"
                state.visitedRooms.add("Y_FOREST")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "ysz1_forest_search",
                        title = "“魔力の森”コロロポッカ・相域痕跡の探索",
                        skillKind = CheckSkillKind.SEARCH_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("ysz1_forest_done", true)
                    state.visitedRooms.add("Y_RUIN_GEO")
                    state.appendGm("濃密なマナが漂う森の奥で、天地使いのジオグラフ紋様が刻まれた地下研究遺跡の入口を発見した！")
                    onUpdated()
                }
            }
            "ysz1_guard" -> {
                state.currentRoomId = "Y_RUIN_GEO"
                state.visitedRooms.add("Y_RUIN_GEO")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz1_battle_guard",
                        title = "天地使い遺跡・前室：スタンロアー＆スジル戦",
                        monsters = listOf("mon_ysz_stun_roar" to 2, "mon_ysz_sujiru" to 1),
                        leaderSwordShards = 2
                    )
                )
            }
            "ysz1_boss" -> {
                state.currentRoomId = "Y_RUIN_GEO"
                state.appendGm("遺跡最奥の相域実験室！残留マナを吸収して活性化した魔法生物ベルブルとファットブロブが遺産結晶を守護している！")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz1_battle_boss",
                        title = "『知られざる天地使いの遺産』最奥：ベルブル＆ファットブロブ戦",
                        monsters = listOf("mon_ysz_beruburu" to 1, "mon_ysz_fat_blob" to 1),
                        leaderSwordShards = 4
                    )
                )
            }
            "ysz2_seal" -> {
                state.currentRoomId = "Y_FOREST"
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "ysz2_seal_decode",
                        title = "双対魔導遺産の封印式解読",
                        skillKind = CheckSkillKind.LITERATURE_SEARCH,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 14
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("ysz2_seal_done", true)
                    state.unlockedDoors.add("y7")
                    state.visitedRooms.add("Y_RUIN_WB")
                    state.appendGm("白と黒のマナが交差する封印扉が開かれ、最深部の双対魔導炉が姿を現した！")
                    onUpdated()
                }
            }
            "ysz2_boss" -> {
                state.currentRoomId = "Y_RUIN_WB"
                state.visitedRooms.add("Y_RUIN_WB")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "ysz2_battle_boss",
                        title = "『白と黒の遺産』決戦：コバルトスジル＆ベルバルブル戦",
                        monsters = listOf("mon_ysz_cobalt_sujiru" to 1, "mon_ysz_berubaruburu" to 1),
                        leaderSwordShards = 6
                    )
                )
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
            state.appendGm("学園の救護班に助けられ『星見の塔亭』で休息した。装備と魔法を整えて再挑戦しよう。")
            return
        }
        when (battleId) {
            "ysz_battle_arena" -> {
                val wins = state.addCount("ysz_arena_wins", 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 800, 400, 10, "『七色のマナ』公式魔技戦 勝利賞金(#$wins)")
                state.appendGm("🏆 公式魔技戦に勝利！（通算${wins}勝 ／ 各PC +800G / +400EXP / 名誉+10点）観客席の学生たちから大きな拍手が送られた！")
            }
            "ysz1_battle_guard" -> {
                state.setFlag("ysz1_guard_done", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 900, 450, 8, "天地使い遺跡・前室突破")
                state.appendGm("前室の魔物を退け、最奥の相域実験室への通路を確保した！（各PC +900G / +450EXP / 名誉+8点）")
            }
            "ysz1_battle_boss" -> {
                state.isCompleted = true
                state.clearedRooms.add("Y_RUIN_GEO")
                ScenarioPartyHelper.grantItem(
                    context, "ysz_proto_09", "七色の花", "accessory", "頭", 0, 1
                )
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2600, 1200, 28, "『知られざる天地使いの遺産』達成報酬")
                state.appendNpc(
                    "〈マギスイーパー〉学園依頼窓口",
                    "『七色のマナ』構内ギルド担当官",
                    "🎓",
                    "#A78BFA",
                    "「天地使いの遺産データと試作品〈七色の花〉の回収を確認しました！学園評議会からも高い評価が与えられています！（クリア報酬：各PC +2,600G / +1,200EXP / 名誉+28点 ＋〈七色の花〉）」"
                )
            }
            "ysz2_battle_boss" -> {
                state.isCompleted = true
                state.clearedRooms.add("Y_RUIN_WB")
                ScenarioPartyHelper.grantItem(
                    context, "ysz_proto_08", "マナリサイクリスタル", "accessory", "任意", 0, 1
                )
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 4800, 1700, 45, "『白と黒の遺産』達成報酬")
                state.appendNpc(
                    "ヴァンデルケン・マグヌス",
                    "“大魔導公”",
                    "🧙",
                    "#60A5FA",
                    "「白と黒の双対魔導遺産の暴走を見事鎮めてくれたか！公国を代表して礼を言おう。この試作結晶〈マナリサイクリスタル〉も君たちに託す！（クリア報酬：各PC +4,800G / +1,700EXP / 名誉+45点）」"
                )
            }
        }
    }
}
