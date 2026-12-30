package com.example.sw25floating.scenario

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.world.RaxiaWorldRepository
import kotlin.random.Random

/**
 * 公式シナリオ②『夜の目を追え』（『冒険の国グランゼール』p.66〜76 完全準拠）
 * - 推奨Lv.4 ／ シティアドベンチャー＋ミニダンジョン探索ハイブリッドシナリオ
 * - 時間帯システム（朝→午前→午後→夕方→夜→深夜：街区移動ごとに1段階経過）＆ ★警戒値メーター搭載
 * - 衛士隊トーマスからの特命（前渡し金100G/人＋〈ナイトアイ〉試供品）、ライフォス施療院の中毒患者マーティン、
 *   冒険道具街区の闇市捜索3ルート（通行人/酒場/遺跡ギルド“石の象”ファティマの背徳取引提案）、
 *   売人の合言葉「目はあるか？」＆素手捕縛判定、魔術師ギルド図書館（スーザン司書）＆失踪学生キリアスの下宿、
 *   『入門街区の枯れた迷宮』（全6部屋マップ：逆棘落とし穴・合言葉「眠れない夜」取引現場・秘密扉「コロス・クスリ」Lv8ロックゴーレム）、
 *   下町『〈ナイトアイ〉秘密製造所』3ルート潜入（裏口＆キリアス救出／上水路エルフ・蛙使い魔潜入／表口強行）＆
 *   衛士隊通報（1,500G/人）か黒幕ディアボロカデット突入撃破（2,500G/人＋★警戒値連動増援）のクライマックス分岐に完全対応！
 */
object Scenario2ChaseNightEyeEngine {

    private val TIME_SLOTS = listOf("朝", "午前", "午後", "夕方", "夜", "深夜")

    val DRIED_LABYRINTH_SPEC: DungeonFloorSpec = DungeonFloorSpec(
        floorId = "dried_labyrinth_gateway",
        title = "入門街区・枯れた迷宮（全6エリア）",
        rooms = listOf(
            DungeonRoomNode("DL1", "①", "迷宮の入口", 180, 780, "🚪", environment = "屋内"),
            DungeonRoomNode("DL2", "②", "なにもない部屋", 440, 780, "🧱", environment = "屋内"),
            DungeonRoomNode("DL3", "③", "罠の部屋(逆棘穴)", 440, 480, "🕳", environment = "屋内"),
            DungeonRoomNode("DL4", "④", "取引部屋", 740, 780, "💼", environment = "屋内"),
            DungeonRoomNode("DL5", "⑤", "秘密の石室", 740, 420, "🗿", isSecretUntilFound = true, environment = "屋内"),
            DungeonRoomNode("DL6", "⑥", "反対側の出入口", 180, 420, "🚪", environment = "屋内")
        ),
        edges = listOf(
            DungeonDoorEdge("dl_1_2", "DL1", "DL2", "右手壁沿い通路", DoorLockKind.NONE),
            DungeonDoorEdge("dl_1_6", "DL1", "DL6", "西側連絡通路", DoorLockKind.NONE),
            DungeonDoorEdge("dl_2_3", "DL2", "DL3", "北通路(逆棘の罠)", DoorLockKind.PITFALL_HAZARD),
            DungeonDoorEdge("dl_3_6", "DL3", "DL6", "北西通路", DoorLockKind.NONE),
            DungeonDoorEdge("dl_2_4", "DL2", "DL4", "④硬鎖の扉(合言葉)", DoorLockKind.PASSWORD_LOCK),
            DungeonDoorEdge("dl_4_5", "DL4", "DL5", "⑤秘密扉(コロス・クスリ)", DoorLockKind.HIDDEN_DOOR, isSecretEdge = true)
        )
    )

    fun currentTimeSlotLabel(state: ScenarioRuntimeState): String {
        val idx = state.count("time_slot", 0)
        val day = (idx / TIME_SLOTS.size) + 1
        val slot = TIME_SLOTS[idx % TIME_SLOTS.size]
        return "${day}日目・${slot}"
    }

    fun currentSlotRaw(state: ScenarioRuntimeState): String =
        TIME_SLOTS[state.count("time_slot", 0) % TIME_SLOTS.size]

    private fun advanceTimeSlot(context: Context, state: ScenarioRuntimeState, steps: Int = 1) {
        if (steps <= 0) return
        state.addCount("time_slot", steps)
        try {
            RaxiaWorldRepository.advanceWorldHours(context, steps * 3)
        } catch (_: Exception) {
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val alert = state.count("alert_level", 0)
        val district = currentDistrictLabel(state)
        val clues = listOfNotNull(
            if (state.flag("clue_password_eye")) "合言葉" else null,
            if (state.flag("clue_dried_labyrinth")) "枯迷宮取引" else null,
            if (state.flag("clue_clean_water")) "清浄水源" else null,
            if (state.flag("clue_factory_located")) "製造所特定!" else null
        ).joinToString("・").ifBlank { "捜査開始" }
        return "🕒 ${currentTimeSlotLabel(state)} ｜ 📍${district} ｜ ★警戒値:${alert} ｜ 手掛かり:[${clues}]"
    }

    private fun currentDistrictLabel(state: ScenarioRuntimeState): String = when (state.sceneId) {
        "guild_intro", "guard_briefing", "city_central", "library", "kirias_lodging" -> "中央迷宮街区"
        "city_downtown", "clinic", "factory_outside", "factory_inside" -> "下町"
        "city_gear", "black_market", "ruins_guild" -> "冒険道具街区"
        "city_gateway", "dried_labyrinth" -> "入門街区"
        "city_slums" -> "貧民街区"
        "completed" -> "捜査完結"
        else -> "グランゼール市内"
    }

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (state.chatHistory.isNotEmpty()) return

        state.sceneId = "guild_intro"
        state.inDungeonMapMode = false
        state.setCount("time_slot", 0) // 1日目・朝
        state.setCount("alert_level", 0)

        state.appendGm(
            "朝の光が差し込む迷宮王国グランゼール。中央迷宮街区〈女神の微笑み亭〉女神前広場支部を訪れたあなたたちに、受付嬢ジャクリーンが声を潜めて手招きしました。",
            "📖 導入：朝の〈女神の微笑み亭〉"
        )
        state.appendNpc(
            "ジャクリーン・シールズ",
            "〈女神の微笑み亭〉受付嬢",
            "💁‍♀️",
            "#38BDF8",
            "「皆さん、ちょうどよかった！実は中央衛士隊から、腕が立って口の堅い中堅パーティへ『至急の内密依頼』が届いているんです。\n" +
                "最近グランゼールの裏通りで出回っている違法魔薬〈ナイトアイ〉の製造元を突き止めてほしいとのこと。衛士隊詰め所で担当のトーマス・ネイサンさんが待っています！」"
        )
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val out = mutableListOf<ScenarioChoiceOption>()

        when (state.sceneId) {
            "guild_intro" -> {
                out.add(
                    ScenarioChoiceOption(
                        "go_guard_post", "🏛", "中央迷宮街区『衛士隊詰め所』へ向かいトーマスから依頼を受ける",
                        "「違法薬物の捜査か、放っておけないな。すぐ衛士隊詰め所へ向かおう！」",
                        "木の割符と捜査経費（1人100G）を受領", "primary"
                    )
                )
            }

            "guard_briefing" -> {
                if (!state.flag("examined_sample")) {
                    out.add(
                        ScenarioChoiceOption(
                            "analyze_sample", "🎲", "試供品の丸薬〈ナイトアイ〉を鑑定する［見識/薬品学 DC16 / 全員］",
                            "「これが〈ナイトアイ〉の現物か……成分を調べてみよう」",
                            "高難度鑑定：効果（暗視付与）と中毒・穢れの危険を分析", "check"
                        )
                    )
                }
                if (!state.flag("asked_thomas_leads")) {
                    out.add(
                        ScenarioChoiceOption(
                            "ask_thomas_leads", "💬", "現在判明している手掛かりと捜査方針を聞く",
                            "「どこから調べるのが良さそうだ、トーマス？」",
                            "①下町ライフォス施療院の患者／②冒険道具街区の闇市／③魔術師ギルド図書館", "primary"
                        )
                    )
                }
                appendCityDistrictMoveChoices(state, out)
            }

            "city_central" -> {
                out.add(
                    ScenarioChoiceOption(
                        "visit_library", "📚", "魔術師ギルド『図書館』で〈ナイトアイ〉の製法文献を調べる（30G/人）",
                        "「魔術師ギルドの図書館で、暗視を与える魔薬の文献を当たってみよう！」",
                        "文献判定DC12＋司書スーザンとの会話", "check"
                    )
                )
                if (state.flag("clue_kirias_address") && !state.flag("kirias_room_searched")) {
                    out.add(
                        ScenarioChoiceOption(
                            "visit_kirias_lodging", "🏠", "失踪した魔術師学生『キリアス・ノートンの下宿』を調査する",
                            "「司書から聞いたキリアスの下宿へ行ってみよう！」",
                            "施錠扉（解除DC11 or アンロック）＋室内探索DC11", "primary"
                        )
                    )
                }
                if (state.flag("clue_dealer_schedule") && currentSlotRaw(state) == "朝" && !state.flag("dealer_captured")) {
                    out.add(
                        ScenarioChoiceOption(
                            "stakeout_dealer_here", "👁", "朝の街角で『黒フードに黄色マフラーの売人』を張り込む！",
                            "「マーティンの証言通りなら、朝はここ中央迷宮街区に売人が現れるはずだ！」",
                            "観察判定DC10 または Lv+知力B DC14", "check"
                        )
                    )
                }
                appendCityDistrictMoveChoices(state, out)
            }

            "library" -> {
                if (!state.flag("library_searched")) {
                    out.add(
                        ScenarioChoiceOption(
                            "do_literature_check", "🎲", "薬学・死霊術の書架を調査する［文献判定 DC12 / パーティ全体］",
                            "「手分けして暗視薬に関する古い術式書を探そう！」",
                            "製造に不可欠な環境条件を特定", "check"
                        )
                    )
                }
                if (!state.flag("clue_kirias_address")) {
                    out.add(
                        ScenarioChoiceOption(
                            "talk_librarian_susan", "💬", "司書スーザン・ハミル（ルーンフォーク）に閲覧履歴を尋ねる",
                            "「最近、この死霊術と薬学の文献を借り出した人物に心当たりはあるかい？」",
                            "衛士隊の木の割符を見せれば協力してくれる", "primary"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("back_central", "🚪", "中央迷宮街区の大通りへ戻る", "", "", "move"))
            }

            "kirias_lodging" -> {
                if (!state.flag("kirias_door_open")) {
                    out.add(
                        ScenarioChoiceOption(
                            "unlock_kirias_door", "🎲", "キリアスの下宿の鍵を開けて中を確認する［解除DC11 or アンロック］",
                            "「衛士隊の特命捜査だ、鍵を開けて室内を確かめよう！」",
                            "代表者解除判定DC11 または 魔法【アンロック】", "check"
                        )
                    )
                } else if (!state.flag("kirias_room_searched")) {
                    out.add(
                        ScenarioChoiceOption(
                            "search_kirias_room", "🎲", "荒らされた下宿の机とメモを探索する［屋内探索 DC11 / 全員］",
                            "「誰かに連れ去られた形跡があるぞ……研究メモが残っていないか探そう！」",
                            "製造所の場所を示す決定的な手掛かり！", "check"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("back_central", "🚪", "中央迷宮街区の大通りへ戻る", "", "", "move"))
            }

            "city_downtown" -> {
                out.add(
                    ScenarioChoiceOption(
                        "visit_clinic", "🏥", "下町『ライフォス神殿の施療院』で中毒患者から話を聞く",
                        "「施療院に収容された〈ナイトアイ〉中毒の患者から売人の特徴を聞き出そう」",
                        "患者マーティン・コーネフ（23歳）との面会", "primary"
                    )
                )
                if (state.flag("clue_dealer_schedule") && currentSlotRaw(state) == "午前" && !state.flag("dealer_captured")) {
                    out.add(
                        ScenarioChoiceOption(
                            "stakeout_dealer_here", "👁", "午前の下町路地で『黒フードに黄色マフラーの売人』を探す！",
                            "「午前中は下町に売人が出没する時間だ。見つけ出すぞ！」",
                            "観察判定DC10 または Lv+知力B DC14", "check"
                        )
                    )
                }
                val canLocateFactory = state.flag("clue_factory_located") ||
                    (state.flag("clue_clean_water") && state.flag("clue_kirias_memo"))
                if (canLocateFactory) {
                    out.add(
                        ScenarioChoiceOption(
                            "approach_secret_factory", "🏭", "『泉の迷宮』上水路沿いの廃屋――〈ナイトアイ〉秘密製造所へ向かう！",
                            "「大量の清浄な水が得られる下町の上水路……あの廃屋が〈ナイトアイ〉の秘密製造所だ！」",
                            "クライマックス潜入フェイズへ！", "combat"
                        )
                    )
                }
                appendCityDistrictMoveChoices(state, out)
            }

            "clinic" -> {
                if (!state.flag("talked_martin")) {
                    out.add(
                        ScenarioChoiceOption(
                            "interview_martin", "💬", "患者マーティンに売人の服装・合言葉・出没場所を尋ねる",
                            "「衛士隊の依頼で調べている。あんたに薬を売った男の特徴と合言葉を教えてくれ」",
                            "売人特定の最重要証言を入手", "primary"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("back_downtown", "🚪", "下町の通りへ戻る", "", "", "move"))
            }

            "city_gear" -> {
                if (!state.flag("found_black_market")) {
                    out.add(
                        ScenarioChoiceOption(
                            "gear_ask_passersby", "🎲", "① 道行く通行人に闇市の場所を尋ね回る［Lv+知力B DC12 / ★警戒値+2］",
                            "「すみません、この辺りに裏の市があると聞いたんですが……」",
                            "費用0Gだが噂が広まり★警戒値+2", "warn"
                        )
                    )
                    val retry = state.flag("tavern_tried_once")
                    out.add(
                        ScenarioChoiceOption(
                            "gear_tavern_gather", "🍺",
                            if (!retry) "② 酒場で10G奢って聞き込みする［聞き込み DC10 / 失敗で★警戒+1］"
                            else "② 酒場で30G弾んで再聞き込みする［聞き込み DC8 / 失敗で★警戒+1］",
                            "「一杯奢るよ、この街区の闇市への入り方をこっそり教えてくれないか」",
                            "手堅い聞き込みルート", "check"
                        )
                    )
                    out.add(
                        ScenarioChoiceOption(
                            "gear_visit_ruins_guild", "🏛", "③ 四つの象『遺跡ギルド』を訪ね、情報料100Gで闇市情報を買う",
                            "「裏の流通にも通じる遺跡ギルドなら、警戒されずに闇市の場所を買えるはずだ！」",
                            "スカウトがいれば自動到着（いない場合はLv+知力B DC10）・★警戒値上昇なし！", "primary"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "enter_black_market", "🕶", "路地奥の『闇市』へ足を踏み入れる",
                            "「ここが闇市の入口か。目立たないよう中へ入ろう」",
                            "売人は時間帯を問わず闇市にも出没", "primary"
                        )
                    )
                    out.add(
                        ScenarioChoiceOption(
                            "gear_visit_ruins_guild", "🏛", "『遺跡ギルド』の“石の象”ファティマを訪ねる",
                            "", "情報確認・交渉", "sub"
                        )
                    )
                }
                appendCityDistrictMoveChoices(state, out)
            }

            "ruins_guild" -> {
                if (!state.flag("bought_fatima_info")) {
                    out.add(
                        ScenarioChoiceOption(
                            "pay_fatima_100g", "💰", "情報料100Gを払い、闇市の場所と売人の居場所を教えてもらう",
                            "「100G払うよ。“石の象”の確かな情報網を貸してくれ」",
                            "★警戒値を一切上げずに闇市＋『タバコ屋近く』まで完全判明！", "primary"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("back_gear", "🚪", "冒険道具街区の大通りへ戻る", "", "", "move"))
            }

            "black_market" -> {
                if (!state.flag("dealer_captured")) {
                    val autoKnows = state.flag("knows_tobacco_spot")
                    out.add(
                        ScenarioChoiceOption(
                            "spot_dealer_in_bm", if (autoKnows) "🎯" else "🎲",
                            if (autoKnows) "『タバコ屋の近く』へ向かい、黄色マフラーの売人を捕捉する！（自動成功）"
                            else "雑踏の中から売人を探し出す［観察DC10 or Lv+知力B DC14］",
                            "「いたぞ……黒いフードに黄色いマフラーの男だ！」",
                            if (autoKnows) "事前情報により判定なしで発見！" else "売人の姿を探す",
                            "primary"
                        )
                    )
                }
                out.add(ScenarioChoiceOption("back_gear", "🚪", "闇市を出て冒険道具街区へ戻る", "", "", "move"))
            }

            "dealer_encounter" -> {
                if (!state.flag("dealer_approached")) {
                    if (state.flag("clue_password_eye")) {
                        out.add(
                            ScenarioChoiceOption(
                                "say_password_eye", "💬", "合言葉『目はあるか？』と声をかけて油断させる",
                                "「……『目はあるか？』」",
                                "客を装って至近距離まで接近！", "primary"
                            )
                        )
                    }
                    out.add(
                        ScenarioChoiceOption(
                            "grab_dealer_direct", "🎲", "即座に飛びかかって売人を素手で捕縛する！［素手命中 DC13 / 代表者］",
                            "「衛士隊の捜査だ、大人しくしろ！」",
                            "外すたびに売人が騒いで★警戒値+1", "check"
                        )
                    )
                } else {
                    out.add(
                        ScenarioChoiceOption(
                            "punch_capture_dealer", "🎲", "逃げようとする売人を素手で取り押さえる！［パンチ命中 DC13 / 代表者］",
                            "「逃がすか――そこだっ！」",
                            "目標値13成功で捕縛完了（失敗ごとに★警戒値+1して再挑戦）", "check"
                        )
                    )
                }
            }

            "city_gateway" -> {
                if (state.flag("clue_dried_labyrinth")) {
                    out.add(
                        ScenarioChoiceOption(
                            "enter_dried_labyrinth", "🗺", "『入門街区の枯れた迷宮』へ突入し、取引相手を待ち伏せる！",
                            "「売人が白状した取引場所『枯れた迷宮』だ。右手壁沿い2つ目の部屋へ向かおう！」",
                            "ダンジョン探索モード（全6部屋）へ切替！", "primary"
                        )
                    )
                }
                if (state.flag("clue_dealer_schedule") && currentSlotRaw(state) == "午後" && !state.flag("dealer_captured")) {
                    out.add(
                        ScenarioChoiceOption(
                            "stakeout_dealer_here", "👁", "午後の入門街区で『黒フードに黄色マフラーの売人』を探す！",
                            "「午後は入門街区に売人が現れるはずだ！」",
                            "観察DC10", "check"
                        )
                    )
                }
                appendCityDistrictMoveChoices(state, out)
            }

            "city_slums" -> {
                if (state.flag("clue_dealer_schedule") && currentSlotRaw(state) == "夜" && !state.flag("dealer_captured")) {
                    out.add(
                        ScenarioChoiceOption(
                            "stakeout_dealer_here", "👁", "夜の貧民街区で『黒フードに黄色マフラーの売人』を探す！",
                            "「夜の貧民街区……〈守りの剣〉の届かない暗がりに売人がいるはずだ！」",
                            "観察DC10", "check"
                        )
                    )
                }
                appendCityDistrictMoveChoices(state, out)
            }

            // 4) 入門街区の枯れた迷宮（6部屋ダンジョン）
            "dried_labyrinth" -> {
                buildDriedLabyrinthChoices(state, out)
            }

            // 5) & 6) 下町〈ナイトアイ〉秘密製造所 ＆ 黒幕戦
            "factory_outside" -> {
                val hasSmallKey = ScenarioPartyHelper.countItem(party, "grz_small_key", "小さな鍵（秘密製造所裏口）") > 0
                val hasLargeKey = ScenarioPartyHelper.countItem(party, "grz_large_key", "大きな鍵（秘密製造所表口）") > 0
                val hasAqueductScout = party.any {
                    it.race.contains("エルフ") || it.raceAbility.contains("優しき水") ||
                        (it.familiarConfig.enabled && (it.familiarConfig.familiarMonsterId.contains("蛙") || it.familiarConfig.familiarMonsterId.contains("カエル")))
                }

                if (hasAqueductScout && !state.flag("factory_aqueduct_scouted")) {
                    out.add(
                        ScenarioChoiceOption(
                            "factory_scout_aqueduct", "💧", "『泉の迷宮』上水路から水中潜入して内部を完全偵察する（エルフ/蛙使い魔）",
                            "「水路から音もなく潜り込んで、中の配置と捕虜の有無を確かめてくる！」",
                            "★警戒値上昇ゼロで内部構造・見張り・黒幕の位置を完全把握！", "check"
                        )
                    )
                }
                out.add(
                    ScenarioChoiceOption(
                        "factory_enter_back", "🚪",
                        if (hasSmallKey) "① 裏口から〈小さな鍵〉を使って静かに潜入する！（推奨）"
                        else "① 裏口の錠前をピッキングして静かに潜入する［解除 DC12 / 代表者］",
                        "「裏口から静かに潜入して、まずは見張りを片付けよう！」",
                        "隠密成功で見張りを奇襲＆囚われの学生キリアスを救出可能！", "primary"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "factory_enter_front", "⚔",
                        if (hasLargeKey) "② 表口を〈大きな鍵〉で開けて正面突入する！"
                        else "② 表口をこじ開けて正面突破する［解除 DC13 / 全員警報状態］",
                        "「正面から一気に踏み込むぞ！」",
                        "警報が鳴り★警戒値+2されるが最短で奥へ進める", "warn"
                    )
                )
                out.add(
                    ScenarioChoiceOption(
                        "report_guards_immediately", "🏛", "突入せず今すぐ『衛士隊』へ製造所の場所を通報して包囲を任せる",
                        "「場所は特定した！衛士隊のトーマスたちを呼んで包囲してもらおう！」",
                        "安全クリア（基本報酬1,500G/人確定 ※黒幕は逃亡するため討伐ボーナス1,000G/人はなし）", "sub"
                    )
                )
            }

            "factory_inside" -> {
                if (!state.flag("factory_guards_cleared")) {
                    out.add(
                        ScenarioChoiceOption(
                            "factory_fight_lookouts", "⚔", "裏部屋の見張り『ダガーフッド＆アローフッド』を排除して学生キリアスを救出！",
                            "「見張りを一気に無力化して、縛られているキリアスを助け出すぞ！」",
                            "ダガーフッド＆アローフッド前哨戦", "combat"
                        )
                    )
                } else {
                    if (!state.flag("factory_listened_boss")) {
                        out.add(
                            ScenarioChoiceOption(
                                "factory_listen_boss_door", "🎲", "奥の醸造室の扉に聞き耳を立てる［聞き耳 DC10 / パーティ全体］",
                                "「奥の部屋から話し声がする……耳を澄ましてみよう」",
                                "黒幕の正体と撤収計画を盗み聞く", "check"
                            )
                        )
                    }
                    out.add(
                        ScenarioChoiceOption(
                            "factory_raid_mastermind", "⚔", "🔥 奥の醸造室へ突入し、黒幕『ディアボロカデット』一味を一網打尽にする！",
                            "「明日には拠点を捨てる気だ――今ここで黒幕ごと叩き潰すぞ、突撃ッ！！」",
                            "完全解決ルート：達成報酬 2,500G/人（基本1,500G＋黒幕撃破1,000G）＋剣のかけら×6！", "combat"
                        )
                    )
                    out.add(
                        ScenarioChoiceOption(
                            "report_guards_immediately", "🏛", "キリアスを連れて脱出し、衛士隊へ製造所を通報する（安全撤退クリア）",
                            "「キリアスは救出した！無理せず衛士隊の本隊に突入を任せよう」",
                            "基本報酬 1,500G/人（黒幕は逃走）", "sub"
                        )
                    )
                }
            }

            "completed" -> {
                out.add(
                    ScenarioChoiceOption(
                        "replay_reset", "🔄", "シナリオ『夜の目を追え』を最初からもう一度遊ぶ",
                        "", "進行状況をリセットして別ルートで再挑戦", "sub"
                    )
                )
            }
        }
        return out
    }

    private fun appendCityDistrictMoveChoices(
        state: ScenarioRuntimeState,
        out: MutableList<ScenarioChoiceOption>
    ) {
        val cur = state.sceneId
        if (cur !in setOf("city_central", "library", "kirias_lodging")) {
            out.add(ScenarioChoiceOption("goto_central", "🚶", "移動：中央迷宮街区へ（魔術師ギルド図書館・キリアス下宿）［時間+1］", "", "時間帯が1段階進む", "move"))
        }
        if (cur !in setOf("city_downtown", "clinic")) {
            out.add(ScenarioChoiceOption("goto_downtown", "🚶", "移動：下町へ（ライフォス施療院・泉の迷宮上水路）［時間+1］", "", "時間帯が1段階進む", "move"))
        }
        if (cur !in setOf("city_gear", "black_market", "ruins_guild")) {
            out.add(ScenarioChoiceOption("goto_gear", "🚶", "移動：冒険道具街区へ（闇市捜索・遺跡ギルド）［時間+1］", "", "時間帯が1段階進む", "move"))
        }
        if (cur != "city_gateway") {
            val hint = if (state.flag("clue_dried_labyrinth")) "★取引場所『枯れた迷宮』あり！" else "午後張り込み・枯れた迷宮"
            out.add(ScenarioChoiceOption("goto_gateway", "🚶", "移動：入門街区へ（$hint）［時間+1］", "", "時間帯が1段階進む", "move"))
        }
        if (cur != "city_slums" && state.flag("clue_dealer_schedule")) {
            out.add(ScenarioChoiceOption("goto_slums", "🚶", "移動：貧民街区へ（夜の売人張り込み）［時間+1］", "", "〈守りの剣〉保護外エリア", "move"))
        }
    }

    private fun buildDriedLabyrinthChoices(
        state: ScenarioRuntimeState,
        out: MutableList<ScenarioChoiceOption>
    ) {
        when (state.currentRoomId) {
            "DL1" -> {
                out.add(ScenarioChoiceOption("dl_move_2", "🚪", "東（右手壁沿い）：②『なにもない部屋』へ進む", "", "売人が証言した右手壁沿いルート", "move"))
                out.add(ScenarioChoiceOption("dl_move_6", "🚪", "北：⑥『反対側の出入口』へ進む", "", "", "move"))
                out.add(ScenarioChoiceOption("dl_exit_city", "🏙", "迷宮を出て『入門街区』へ戻る", "", "", "sub"))
            }
            "DL2" -> {
                if ("dl_2_4" !in state.unlockedDoors) {
                    if (state.flag("clue_password_sleepless")) {
                        out.add(
                            ScenarioChoiceOption(
                                "dl_speak_sleepless", "🗣", "東の硬鎖扉に合言葉『眠れない夜』と告げて開ける！",
                                "「……『眠れない夜』。」",
                                "売人から聞き出した取引部屋の合言葉", "primary"
                            )
                        )
                    } else {
                        out.add(
                            ScenarioChoiceOption(
                                "dl_inspect_hardlock", "🔒", "東の扉を調べる（魔法【ハード・ロック】達成値20で施錠）",
                                "「強力な魔法錠が掛かっている……売人から合言葉を聞き出す必要がありそうだ」",
                                "合言葉があれば開錠可能", "check"
                            )
                        )
                    }
                } else {
                    out.add(ScenarioChoiceOption("dl_move_4", "⚔", "東：④『取引部屋』へ踏み込む！", "", "仲買人（蛮族）たちが待機中！", "combat"))
                }
                out.add(ScenarioChoiceOption("dl_move_3", "🚪", "北：③『北側の通路・小部屋』へ進む", "", "未調査の北ルート", "move"))
                out.add(ScenarioChoiceOption("dl_move_1", "🚪", "西：①『迷宮の入口』へ戻る", "", "", "move"))
            }
            "DL3" -> {
                out.add(ScenarioChoiceOption("dl_move_6", "🚪", "西：⑥『反対側の出入口』へ抜ける", "", "", "move"))
                out.add(ScenarioChoiceOption("dl_move_2", "🚪", "南：②『なにもない部屋』へ戻る", "", "", "move"))
            }
            "DL4" -> {
                if ("DL4" !in state.clearedRooms) {
                    if (!state.flag("dl4_disguise_tried")) {
                        out.add(
                            ScenarioChoiceOption(
                                "dl4_try_disguise", "🎭", "売人に変装して取引相手（蛮族）から製造所の場所を聞き出す［変装 DC13］",
                                "「フードを目深にかぶって売人のふりをしてみよう……『ブツの補充に来た』」",
                                "成功すれば戦う前に製造所の場所と鍵の情報を引き出せる！", "check"
                            )
                        )
                    }
                    out.add(
                        ScenarioChoiceOption(
                            "dl4_fight_brokers", "⚔", "〈ナイトアイ〉仲買人の蛮族部隊『レッサーオーガ＆ボルグ』と戦闘！",
                            "「やはり蛮族が糸を引いていたか！全員ここで討ち取るぞ！」",
                            "レッサーオーガ×1＋ボルグハイランダー×1＋ボルグ", "combat"
                        )
                    )
                } else {
                    if ("dl_4_5" !in state.discoveredSecrets) {
                        out.add(
                            ScenarioChoiceOption(
                                "dl4_search_secret", "🎲", "取引部屋の北壁を探索する［屋内探索 DC12 / パーティ全体］",
                                "「部屋の奥にまだ隠し扉がないか調べておこう」",
                                "⑤閉じられた秘密の扉を発見", "check"
                            )
                        )
                    } else if ("DL5" !in state.clearedRooms) {
                        out.add(
                            ScenarioChoiceOption(
                                "dl5_challenge_golem", "🗿", "【危険・任意】秘密扉（合言葉『コロス・クスリ』）を開け Lv.8 ロックゴーレムに挑む！",
                                "「古代から残る守護ゴーレムか……腕試しに打ち破ってみせる！」",
                                "※推奨Lv4パーティには超強敵（Lv8ロックゴーレム）です！無視して製造所へ向かうのが安全です", "warn"
                            )
                        )
                    }
                    out.add(
                        ScenarioChoiceOption(
                            "dl_go_downtown_factory", "🏭", "入手した鍵と地図を手に、下町の『〈ナイトアイ〉秘密製造所』へ急行する！",
                            "「製造所の場所と裏口の鍵は手に入れた！下町の『泉の迷宮』上水路へ急ごう！」",
                            "クライマックス潜入フェイズへ直行！", "primary"
                        )
                    )
                    out.add(ScenarioChoiceOption("dl_move_2", "🚪", "西：②『なにもない部屋』へ戻る", "", "", "move"))
                }
            }
            "DL6" -> {
                out.add(ScenarioChoiceOption("dl_move_1", "🚪", "南：①『迷宮の入口』へ戻る", "", "", "move"))
                out.add(ScenarioChoiceOption("dl_exit_city", "🏙", "反対側の出口から『入門街区』へ出る", "", "", "sub"))
            }
        }
    }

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
            "go_guard_post" -> {
                state.sceneId = "guard_briefing"
                val advanceTotal = party.size * 100
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 100, 0, 0, "衛士隊捜査経費前渡し(100G/人)")
                ScenarioPartyHelper.grantItem(context, "grz_night_eye", "ナイトアイ", "potion", "薬品", 0, 1)
                state.appendGm("中央迷宮街区の衛士隊詰め所へ入ると、実直そうなベテラン衛士トーマス・ネイサンが奥の面談室へ案内してくれました。", "📍 中央迷宮街区・衛士隊詰め所")
                state.appendNpc(
                    "トーマス・ネイサン", "中央迷宮街区・衛士隊員（41歳）", "👮", "#60A5FA",
                    "「来てくれたか、助かる！今グランゼールでは〈ナイトアイ〉と呼ばれる黒い丸薬が密売され、中毒者が続出している。衛士が動くと連中はすぐ尻尾を隠すんでな、冒険者の君たちに製造所を突き止めてほしいんだ。\n" +
                        "これが捜査協力証の『木の割符』、前渡し経費の【1人100G】、そして押収した〈ナイトアイ〉1粒だ。\n" +
                        "報酬は【製造所の場所を突き止めて衛士隊に通報すれば1人1,500G】、もし【黒幕をその場で討伐・捕縛してくれれば1人+1,000G（計2,500G）】を上乗せする！」"
                )
                state.appendSystem("💰 各PCの所持金に捜査経費 +100G が支給され、証拠品〈ナイトアイ〉×1 を預かりました！", "特命受注")
                onUiUpdated()
            }

            "analyze_sample" -> {
                state.setFlag("examined_sample", true)
                onRequestCheck(
                    ActionCheckSpec("s2_sample_lore", "試供品〈ナイトアイ〉の薬品学鑑定", CheckSkillKind.PHARMACY_LORE, CheckExecutionMode.PARTY_ANY_ONE, 16)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "薬品学/見識(DC16)")
                    if (res.overallSuccess) {
                        state.appendGm("【見事看破！】〈ナイトアイ〉は服用者を3時間昏睡させた後、3時間だけ［暗視］能力を与える違法魔薬ですが、その触媒にはアンデッドの魔力と禁忌の術式が使われており、反復使用で依存症と『穢れ』の増大を引き起こす危険物だと判明しました！")
                    } else {
                        state.appendGm("特殊な魔術処理が施された未知の丸薬で、現場での簡易鑑定だけでは製法まで見抜けませんでした。魔術師ギルドの図書館なら文献があるかもしれません。")
                    }
                    onUiUpdated()
                }
            }

            "ask_thomas_leads" -> {
                state.setFlag("asked_thomas_leads", true)
                state.appendNpc(
                    "トーマス・ネイサン", "衛士隊員", "👮", "#60A5FA",
                    "「今のところ有望な調査先は3つある。\n" +
                        "1つ目は『下町のライフォス施療院』。昨晩保護された中毒患者マーティンが意識を取り戻したから、売人の特徴や合言葉を聞けるはずだ。\n" +
                        "2つ目は『冒険道具街区の闇市』。売人が出入りしている可能性が高いが、闇雲に聞き回ると連中の★警戒値が上がって製造所の守りが固くなるから注意してくれ。\n" +
                        "3つ目はここ中央迷宮街区の『魔術師ギルド図書館』（閲覧料1人30G）。薬の原料から製造場所を絞れるかもしれん。健闘を祈る！」"
                )
                onUiUpdated()
            }

            // District Moves (each advances 1 time slot)
            "goto_central" -> {
                advanceTimeSlot(context, state, 1)
                state.sceneId = "city_central"
                state.inDungeonMapMode = false
                state.appendGm("中央迷宮街区へ移動しました（現在: ${currentTimeSlotLabel(state)}）。女神の巨像の足元に王城や三神殿、魔術師ギルド図書館が並んでいます。", "📍 中央迷宮街区")
                onUiUpdated()
            }
            "goto_downtown" -> {
                advanceTimeSlot(context, state, 1)
                state.sceneId = "city_downtown"
                state.inDungeonMapMode = false
                state.appendGm("下町へ移動しました（現在: ${currentTimeSlotLabel(state)}）。『泉の迷宮』から引かれた清冽な上水路が街を潤し、北部にはライフォス神殿の施療院、〈守りの剣〉の届かない南部には雑多な裏路地や廃屋が広がっています。", "📍 下町")
                onUiUpdated()
            }
            "goto_gear" -> {
                advanceTimeSlot(context, state, 1)
                state.sceneId = "city_gear"
                state.inDungeonMapMode = false
                state.appendGm("冒険道具街区へ移動しました（現在: ${currentTimeSlotLabel(state)}）。大露店通りが賑わい、四大組織『四つの象』（グランゼール商会・職人ギルド・マギテック協会・遺跡ギルド）の本館が軒を連ねています。", "📍 冒険道具街区")
                onUiUpdated()
            }
            "goto_gateway" -> {
                advanceTimeSlot(context, state, 1)
                state.sceneId = "city_gateway"
                state.inDungeonMapMode = false
                state.appendGm("入門街区へ移動しました（現在: ${currentTimeSlotLabel(state)}）。英雄候補生学校や新米向け訓練所の裏手に、かつて魔剣が抜かれて役目を終えた『枯れた迷宮』の古い入口がひっそりと口を開けています。", "📍 入門街区")
                onUiUpdated()
            }
            "goto_slums" -> {
                advanceTimeSlot(context, state, 1)
                state.sceneId = "city_slums"
                state.inDungeonMapMode = false
                state.appendGm("貧民街区へ足を踏み入れました（現在: ${currentTimeSlotLabel(state)}）。ここは〈守りの剣〉の保護範囲外であり、鋭い視線が暗がりから向けられています。", "📍 貧民街区［守りの剣保護外］")
                onUiUpdated()
            }

            "back_central" -> { state.sceneId = "city_central"; onUiUpdated() }
            "back_downtown" -> { state.sceneId = "city_downtown"; onUiUpdated() }
            "back_gear" -> { state.sceneId = "city_gear"; onUiUpdated() }

            // 2-B Downtown Lyphos Clinic
            "visit_clinic" -> {
                state.sceneId = "clinic"
                state.appendGm("下町のライフォス施療院を訪れ、衛士隊の木の割符を見せると、神官が奥の病床で震えている青年マーティン・コーネフ（23歳・穢れ4点）に引き合わせてくれました。", "🏥 ライフォス施療院")
                onUiUpdated()
            }

            "interview_martin" -> {
                state.setFlag("talked_martin", true)
                state.setFlag("clue_password_eye", true)
                state.setFlag("clue_dealer_schedule", true)
                state.appendNpc(
                    "マーティン・コーネフ", "〈ナイトアイ〉中毒の元駆け出し冒険者（23歳）", "🤒", "#94A3B8",
                    "「う、うう……暗闇でも見えるようになるって勧められて、気づいたら薬なしじゃ眠れなくなっちまったんだ……！\n" +
                        "売人は【黒いフードを目深にかぶり、首に黄色いマフラーを巻いた男】だ。近づいて合言葉『目はあるか？』って囁くと売ってくれる……。\n" +
                        "奴は【冒険道具街区の闇市】にはいつ行っても仲間がいるし、街中を回る時間帯も決まっていて、【朝は中央迷宮街区、午前は下町、午後は入門街区、夜は貧民街区】に現れるんだ……！」"
                )
                state.appendSystem("💡 重要証言入手！売人の目印『黒フード＋黄色マフラー』、合言葉『目はあるか？』、および時間帯別の出没街区（＆常時闇市）が判明しました！", "証言獲得")
                onUiUpdated()
            }

            // 2-C Adventuring Gear District & Black Market
            "gear_ask_passersby" -> {
                val nextAlert = state.addCount("alert_level", 2)
                onRequestCheck(
                    ActionCheckSpec("s2_passersby", "通行人への闇市聞き回り", CheckSkillKind.ADV_INT, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText() + "\n⚠ 街頭で公然と尋ね回ったため ★警戒値 +2（現在:${nextAlert}）", "聞き回り")
                    if (res.overallSuccess) {
                        state.setFlag("found_black_market", true)
                        state.appendGm("事情通の露店商から、裏通りの廃倉庫を抜けた先にある『闇市』の場所を聞き出しました！")
                    } else {
                        state.appendGm("通行人たちに警戒されて口を閉ざされてしまいました……。酒場か遺跡ギルドを頼るのが良さそうです。")
                    }
                    onUiUpdated()
                }
            }

            "gear_tavern_gather" -> {
                val retry = state.flag("tavern_tried_once")
                val cost = if (retry) 30 else 10
                val dc = if (retry) 8 else 10
                if (!ScenarioPartyHelper.payPartyGold(context, cost, "冒険道具街区の酒場で聞き込み代(${cost}G)")) {
                    state.appendSystem("⚠ 酒場での聞き込み代（${cost}G）が不足しています。", "資金不足")
                    onUiUpdated()
                    return
                }
                state.setFlag("tavern_tried_once", true)
                onRequestCheck(
                    ActionCheckSpec("s2_tavern_info", "酒場での闇市聞き込み(${cost}G)", CheckSkillKind.GATHER_INFO, CheckExecutionMode.PARTY_ANY_ONE, dc)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き込み判定")
                    if (res.overallSuccess) {
                        state.setFlag("found_black_market", true)
                        state.appendGm("酒場の常連客から『闇市』への裏口ルートを聞き出しました！")
                        AlertDialog.Builder(context)
                            .setTitle("さらに売人の正確な居場所も尋ねますか？")
                            .setMessage("追加で売人の立ち位置まで聞き出すと闇市で自動発見できますが、噂が伝わって ★警戒値 が +1 上昇します。")
                            .setPositiveButton("売人の居場所まで聞く（★警戒値+1）") { _, _ ->
                                val al = state.addCount("alert_level", 1)
                                state.setFlag("knows_tobacco_spot", true)
                                state.appendSystem("💡 売人は『闇市のタバコ屋の近く』に立っていることが判明！（★警戒値+1 → 現在:${al}）", "詳細位置判明")
                                onUiUpdated()
                            }
                            .setNegativeButton("闇市の場所だけで十分（警戒値維持）") { _, _ -> onUiUpdated() }
                            .show()
                    } else {
                        val al = state.addCount("alert_level", 1)
                        state.appendSystem("❌ 聞き込みに失敗し、不審な探り屋がいると噂になって ★警戒値 +1（現在:${al}）。", "警戒上昇")
                    }
                    onUiUpdated()
                }
            }

            "gear_visit_ruins_guild" -> {
                val hasScout = party.any { it.skillLevel("lvSco") > 0 }
                if (hasScout || state.flag("found_ruins_guild")) {
                    state.setFlag("found_ruins_guild", true)
                    enterRuinsGuildScene(state)
                    onUiUpdated()
                } else {
                    onRequestCheck(
                        ActionCheckSpec("s2_find_ruins", "入り組んだ遺跡ギルド窓口の探索", CheckSkillKind.ADV_INT, CheckExecutionMode.PARTY_ANY_ONE, 10)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "情報窓口探索")
                        state.setFlag("found_ruins_guild", true)
                        enterRuinsGuildScene(state)
                        onUiUpdated()
                    }
                }
            }

            "pay_fatima_100g" -> {
                if (!ScenarioPartyHelper.payPartyGold(context, 100, "遺跡ギルド“石の象”ファティマへの闇市情報料")) {
                    state.appendSystem("⚠ 情報料100Gが足りません。", "資金不足")
                    onUiUpdated()
                    return
                }
                state.setFlag("bought_fatima_info", true)
                state.setFlag("found_black_market", true)
                state.setFlag("knows_tobacco_spot", true)
                state.setFlag("clue_dealer_schedule", true)
                state.setFlag("fatima_recipe_offer", true)
                state.appendNpc(
                    "“石の象”ファティマ・ファタール", "遺跡ギルド長（四つの象・ナイトメア）", "🦇", "#C084FC",
                    "「ふふ、話が早いわね。闇市への抜け道は裏通りの古い石門からよ。お目当ての〈ナイトアイ〉の売人は、闇市に入ってすぐの『タバコ屋の近く』にいつも立っているわ。これなら連中に一切感づかれずに接触できるはずよ。\n" +
                        "……それと、ひとつ私と個人的な取引をしない？もし製造所で〈ナイトアイ〉の『製造レシピ』を見つけたら、燃やさずにこっそり私へ持ってきて頂戴。【1人あたり2,000G】で買い取ってあげるわ……ふふ、どうするかはあなたたち次第よ。」"
                )
                state.appendSystem("✨ ★警戒値を一切上げずに『闇市の場所』＋『タバコ屋近くの売人位置』が完全判明！（＋ファティマからの裏取引提案が発生）", "完璧な情報入手")
                onUiUpdated()
            }

            "enter_black_market" -> {
                state.sceneId = "black_market"
                state.appendGm("薄暗い天幕と怪しげな露店がひしめく『闇市』へ潜り込みました。非合法の品を求める客たちが小声で取引を交わしています。", "🕶 冒険道具街区・闇市")
                onUiUpdated()
            }

            "spot_dealer_in_bm", "stakeout_dealer_here" -> {
                if (choice.id == "spot_dealer_in_bm" && state.flag("knows_tobacco_spot")) {
                    state.sceneId = "dealer_encounter"
                    state.appendGm("ファティマ（または酒場）の情報通り、闇市のタバコ屋の陰に【黒いフードと黄色いマフラーを巻いた男】が立っているのを即座に発見しました！", "🎯 売人発見！")
                    onUiUpdated()
                } else {
                    onRequestCheck(
                        ActionCheckSpec("s2_spot_dealer", "雑踏から売人を発見する", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 10)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "観察判定(DC10)")
                        if (res.overallSuccess) {
                            state.sceneId = "dealer_encounter"
                            state.appendGm("人混みの陰で周囲を窺う【黒いフードに黄色いマフラーの売人】を見つけ出しました！", "🎯 売人発見！")
                        } else {
                            val al = state.addCount("alert_level", 1)
                            state.appendSystem("売人を取り逃がし、視線に気づかれて ★警戒値 +1（現在:${al}）。", "発見失敗")
                        }
                        onUiUpdated()
                    }
                }
            }

            // 3) Dealer Capture & Interrogation
            "say_password_eye" -> {
                state.setFlag("dealer_approached", true)
                state.appendNpc(
                    "〈ナイトアイ〉の売人", "黒フードと黄色マフラーの男", "🧥", "#F59E0B",
                    "「……へへっ、お前らも夜の目が欲しい口か。1粒300Gだ……って、待て、その腰の得物と目つき……衛士隊の犬かッ！？」"
                )
                state.appendGm("売人が懐の薬袋を押さえて路地裏へ駆け出そうとします！殺さず生け捕りにするため、至近距離から素手（パンチ）で取り押さえましょう！")
                onUiUpdated()
            }

            "grab_dealer_direct", "punch_capture_dealer" -> {
                onRequestCheck(
                    ActionCheckSpec("s2_capture_punch", "逃げる売人の素手捕縛（パンチ命中）", CheckSkillKind.PUNCH_HIT, CheckExecutionMode.REPRESENTATIVE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "素手捕縛判定(DC13)")
                    if (res.overallSuccess) {
                        state.setFlag("dealer_captured", true)
                        state.setFlag("clue_dried_labyrinth", true)
                        state.setFlag("clue_password_sleepless", true)
                        ScenarioPartyHelper.grantItem(context, "grz_night_eye", "ナイトアイ", "potion", "薬品", 0, 3)
                        state.appendNpc(
                            "〈ナイトアイ〉の売人", "捕縛された密売人", "🧥", "#F59E0B",
                            "「ぐあっ！わ、分かった、全部吐くから命だけは助けてくれ！！\n" +
                                "俺も製造所の場所までは知らされてねえんだ！だが今夜、商品の仕入れ取引が『入門街区の枯れた迷宮』である！\n" +
                                "迷宮に入って【右手の壁沿いに進んで2つ目の部屋（④）】だ！硬く閉ざされた扉の前で合言葉『眠れない夜』と言えば、製造所から来た仲買人が扉を開ける手筈になってる！！」"
                        )
                        state.appendSystem(
                            "🎯 売人を捕縛して衛士隊へ引き渡し、証拠品〈ナイトアイ〉×3 を押収！\n" +
                                "💡 決定的な手掛かり『入門街区の枯れた迷宮（右手壁沿い2つ目の部屋・合言葉「眠れない夜」）』を入手しました！",
                            "売人捕縛成功！"
                        )
                        state.sceneId = "city_gear"
                    } else {
                        val al = state.addCount("alert_level", 1)
                        state.setFlag("dealer_approached", true)
                        state.appendSystem("💨 売人が身をかわして木箱を倒しながら逃走を図る！（★警戒値 +1 → 現在:${al}）すぐにもう一度飛びかかって捕縛できます！", "捕縛ミス")
                    }
                    onUiUpdated()
                }
            }

            // 2-D Magician's Guild Library & 2-D' Kirias's Boarding House
            "visit_library" -> {
                val fee = party.size * 30
                if (!state.flag("paid_library_fee")) {
                    if (!ScenarioPartyHelper.payPartyGold(context, fee, "魔術師ギルド図書館閲覧料(30G×${party.size}名)")) {
                        state.appendSystem("⚠ 図書館の閲覧料（計${fee}G）が不足しています。", "資金不足")
                        onUiUpdated()
                        return
                    }
                    state.setFlag("paid_library_fee", true)
                    state.appendSystem("📚 閲覧料 ${fee}G（1人30G）を支払い、魔術師ギルド図書館へ入館しました。", "図書館入館")
                }
                state.sceneId = "library"
                state.appendGm("天井まで書架が聳える静謐な大図書館です。受付ではルーンフォークの女性司書スーザン・ハミル（18歳）が整然と貸出帳簿を整理しています。", "📚 魔術師ギルド図書館")
                onUiUpdated()
            }

            "do_literature_check" -> {
                state.setFlag("library_searched", true)
                onRequestCheck(
                    ActionCheckSpec("s2_lib_search", "暗視魔薬と死霊術触媒の文献調査", CheckSkillKind.LITERATURE_SEARCH, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "文献判定(DC12)")
                    if (res.overallSuccess) {
                        state.setFlag("clue_clean_water", true)
                        state.appendGm("【重要文献発見！】アンデッドの視覚器官を触媒に暗視丸薬を精製する古文書を発見しました！その調合工程には『絶えず流れる大量の清浄な水』が不可欠であると記されています！（グランゼールで大量の清浄な水が湧く場所といえば、下町の『泉の迷宮』水系です！）")
                    } else {
                        state.setFlag("library_searched", false)
                        state.appendGm("蔵書が膨大でまだ該当箇所を見つけられていません。司書スーザンに話を聞くか、再度調べられます。")
                    }
                    onUiUpdated()
                }
            }

            "talk_librarian_susan" -> {
                state.setFlag("clue_kirias_address", true)
                state.appendNpc(
                    "スーザン・ハミル", "魔術師ギルド図書館・司書（ルーンフォーク女・18歳）", "👓", "#38BDF8",
                    "「衛士隊の割符を確認いたしました。……はい、該当する死霊術薬学の文献を先週立て続けに閲覧していたのは、魔術師ギルドの見習い学生『キリアス・ノートン（16歳・人間男性）』です。\n" +
                        "実はキリアス様は3日前から講義に姿を見せておらず、返却期限も過ぎております。中央迷宮街区東端にある彼の下宿の住所をお教えしますので、安否を確認していただけますか？」"
                )
                state.appendSystem("💡 失踪した魔術師見習い『キリアス・ノートンの下宿』の場所が判明しました！", "下宿先判明")
                onUiUpdated()
            }

            "visit_kirias_lodging" -> {
                state.sceneId = "kirias_lodging"
                state.appendGm("キリアスの下宿の部屋の前に着きました。扉は施錠されていますが、呼びかけても中から返事はありません。", "🏠 キリアスの下宿")
                onUiUpdated()
            }

            "unlock_kirias_door" -> {
                val caster = party.firstOrNull {
                    (it.skillLevel("lvSor") >= 2 || it.skillLevel("lvMag") >= 2) &&
                        (state.pcStatuses[it.id]?.currentMp ?: it.maxMp()) >= 2
                }
                if (caster != null) {
                    ScenarioPartyHelper.applyMpLossToPc(state, caster, 2)
                    state.setFlag("kirias_door_open", true)
                    state.appendSystem("✨ ${caster.characterName} の【アンロック】（MP-2）で下宿の扉を解錠しました！", "魔法解錠")
                    onUiUpdated()
                } else {
                    onRequestCheck(
                        ActionCheckSpec("s2_kirias_lock", "キリアスの下宿扉の解錠", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 11)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "解除判定(DC11)")
                        if (res.overallSuccess) {
                            state.setFlag("kirias_door_open", true)
                            state.appendGm("カチリと錠前が開き、下宿の室内へ入りました。")
                        } else {
                            state.appendGm("鍵が固く手こずっています（もう一度挑戦可能）。")
                        }
                        onUiUpdated()
                    }
                }
            }

            "search_kirias_room" -> {
                onRequestCheck(
                    ActionCheckSpec("s2_kirias_search", "キリアスの下宿の室内探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 11)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "屋内探索(DC11)")
                    if (res.overallSuccess) {
                        state.setFlag("kirias_room_searched", true)
                        state.setFlag("clue_kirias_memo", true)
                        state.setFlag("clue_clean_water", true)
                        state.setFlag("clue_factory_located", true)
                        state.appendGm(
                            "【決定的証拠を発見！】争ったように乱れた机の裏から、キリアスが書き残した研究ノートと地図の切れ端を発見しました！\n" +
                                "『高報酬の薬品調合アルバイトと聞いて引き受けたが、依頼主は人間に化けた蛮族かもしれない……！作業場所は下町南部（〈守りの剣〉保護外）、〈泉の迷宮〉から引かれた上水路沿いの古い醸造廃屋だ』\n" +
                                "――これで『枯れた迷宮』の仲買人を経由せずとも、直接下町の〈ナイトアイ〉秘密製造所へ乗り込むことも可能になりました！（もちろん枯れた迷宮で仲買人を叩いて製造所の鍵を奪ってから向かえばさらに有利になります！）"
                        )
                        state.appendSystem("🎯 下町南部『〈ナイトアイ〉秘密製造所』の所在地を特定しました！", "製造所特定！")
                    } else {
                        state.appendGm("散乱した書類が多く、まだ肝心のメモを見つけられていません（再探索可）。")
                    }
                    onUiUpdated()
                }
            }

            // 4) Dried Labyrinth in Gateway District (6 rooms)
            "enter_dried_labyrinth" -> {
                state.sceneId = "dried_labyrinth"
                state.inDungeonMapMode = true
                state.currentRoomId = "DL1"
                state.visitedRooms.add("DL1")
                state.appendGm(
                    "入門街区の片隅にある『枯れた迷宮』へ足を踏み入れました。魔剣が失われて久しい小さな石造迷宮ですが、売人の証言通りなら【右手の壁沿いに進んで2つ目の部屋（①→②→④）】で仲買人との取引が行われます！",
                    "🗺 ① 枯れた迷宮・入口"
                )
                onUiUpdated()
            }

            "dl_exit_city", "dl_go_downtown_factory" -> {
                state.inDungeonMapMode = false
                if (choice.id == "dl_go_downtown_factory") {
                    advanceTimeSlot(context, state, 1)
                    state.sceneId = "factory_outside"
                    state.appendGm("枯れた迷宮で奪取した〈小さな鍵〉〈大きな鍵〉と地図を手に、夜陰に紛れて下町南部・『泉の迷宮』上水路沿いの〈ナイトアイ〉秘密製造所へ到着しました！", "🏭 下町・秘密製造所前")
                } else {
                    state.sceneId = "city_gateway"
                    state.appendGm("枯れた迷宮から入門街区の地上へ戻りました。", "📍 入門街区")
                }
                onUiUpdated()
            }

            "dl_move_1" -> {
                state.currentRoomId = "DL1"; state.visitedRooms.add("DL1")
                state.appendGm("① 迷宮の入口へ戻りました。", "📍 ① 入口")
                onUiUpdated()
            }
            "dl_move_2" -> {
                state.currentRoomId = "DL2"; state.visitedRooms.add("DL2")
                state.appendGm("右手の壁沿いに進むと、ガランとした『② なにもない部屋』に出ました。東側には重厚な扉（④取引部屋）があり、北側にも暗い通路（③）が伸びています。", "📍 ② なにもない部屋")
                onUiUpdated()
            }
            "dl_move_3" -> {
                if ("dl_2_3" !in state.disarmedTraps) {
                    onRequestCheck(
                        ActionCheckSpec("dl3_pit_search", "北通路の床の罠探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 13)
                    ) { sRes ->
                        state.appendSystem(sRes.formatChipText(), "屋内探索(DC13)")
                        if (sRes.overallSuccess) {
                            state.disarmedTraps.add("dl_2_3")
                            state.unlockedDoors.add("dl_2_3")
                            state.currentRoomId = "DL3"; state.visitedRooms.add("DL3")
                            state.appendGm("【罠発見！】③の部屋の中央に深さ6m・逆棘付きの凶悪な落とし穴が仕掛けられているのを事前に見抜き、壁際の梁を伝って無傷で通過しました！", "📍 ③ 罠の部屋(回避済)")
                            onUiUpdated()
                        } else {
                            onRequestCheck(
                                ActionCheckSpec("dl3_pit_evade", "③ 逆棘の落とし穴・緊急罠回避", CheckSkillKind.TRAP_EVADE_INDOOR, CheckExecutionMode.VANGUARD_TWO, 17)
                            ) { eRes ->
                                state.disarmedTraps.add("dl_2_3")
                                state.unlockedDoors.add("dl_2_3")
                                state.appendSystem(eRes.formatChipText(), "罠回避(DC17)")
                                for (o in eRes.outcomes.filter { !it.isSuccess }) {
                                    val pc = party.firstOrNull { it.id == o.charId } ?: continue
                                    val raw = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 18
                                    val reduced = if (pc.skillLevel("lvSco") >= 3 || pc.skillLevel("lvRan") >= 3) raw - 6 else raw
                                    val dealt = ScenarioPartyHelper.applyDamageToPc(state, pc, reduced, isPhysical = true)
                                    state.appendSystem("🕳 ${pc.characterName} が深さ6mの逆棘落とし穴に落下し、【${dealt}点】の痛烈なダメージを受けました！ロープで引き上げます。", "逆棘落とし穴")
                                }
                                state.currentRoomId = "DL3"; state.visitedRooms.add("DL3")
                                onUiUpdated()
                            }
                        }
                    }
                } else {
                    state.currentRoomId = "DL3"; state.visitedRooms.add("DL3")
                    state.appendGm("逆棘の落とし穴の脇を通って ③ 罠の部屋へ移動しました。", "📍 ③ 罠の部屋")
                    onUiUpdated()
                }
            }
            "dl_move_6" -> {
                state.currentRoomId = "DL6"; state.visitedRooms.add("DL6")
                state.appendGm("⑥ 反対側の出入口に出ました。ここから入門街区の地上へ抜けることもできます。", "📍 ⑥ 反対側の出入口")
                onUiUpdated()
            }

            "dl_inspect_hardlock" -> {
                state.appendGm("扉には達成値20の【ハード・ロック】が掛けられており、通常の鍵開けでは歯が立ちません。下町の施療院や闇市で売人を捕まえ、取引の合言葉を吐かせましょう！")
                onUiUpdated()
            }

            "dl_speak_sleepless" -> {
                state.unlockedDoors.add("dl_2_4")
                state.appendGm("扉に向かって合言葉『眠れない夜』と低く告げると、内側からガチャリと魔法錠が外されました！東の『④ 取引部屋』へ踏み込めます！")
                onUiUpdated()
            }

            "dl_move_4" -> {
                state.currentRoomId = "DL4"; state.visitedRooms.add("DL4")
                if ("DL4" !in state.clearedRooms) {
                    state.appendGm("扉の奥の『④ 取引部屋』では、人間に化けていた『レッサーオーガ』と護衛の『ボルグハイランダー』『ボルグ』たちが〈ナイトアイ〉の詰まった木箱を前に待ち構えていました！", "📍 ④ 取引部屋")
                } else {
                    state.appendGm("仲買人たちを制圧した ④ 取引部屋です。", "📍 ④ 取引部屋")
                }
                onUiUpdated()
            }

            "dl4_try_disguise" -> {
                state.setFlag("dl4_disguise_tried", true)
                onRequestCheck(
                    ActionCheckSpec("dl4_disguise", "売人になりすまして仲買人から情報を引き出す", CheckSkillKind.DISGUISE, CheckExecutionMode.REPRESENTATIVE, 13)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "変装判定(DC13)")
                    if (res.overallSuccess) {
                        state.setFlag("clue_factory_located", true)
                        state.appendNpc(
                            "レッサーオーガの仲買人", "闇取引の責任者", "👹", "#EF4444",
                            "「おう、遅かったじゃねえか！下町の『泉の迷宮』上水路沿いの製造所から今夜分の10粒を持ってきたぞ……ん？待て、貴様いつもの売人じゃねえなッ！？」"
                        )
                        state.appendGm("正体が露見する直前に製造所の場所を完全に引き出しました！そのまま仲買人部隊との戦闘に突入します！")
                    } else {
                        val al = state.addCount("alert_level", 1)
                        state.appendGm("扉を開けた瞬間に変装を見破られました！（★警戒値+1 → 現在:${al}）武器を構えて戦闘開始です！")
                    }
                    onUiUpdated()
                }
            }

            "dl4_fight_brokers" -> {
                val bolgCnt = (party.size - 2).coerceAtLeast(1)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "s2_battle_brokers",
                        title = "【枯れた迷宮④取引部屋】レッサーオーガ＆ボルグ仲買人部隊",
                        monsters = listOf(
                            "mon_蛮族_lv4_レッサーオーガ" to 1,
                            "mon_蛮族_lv4_ボルグハイランダー" to 1,
                            "mon_蛮族_lv3_ボルグ" to bolgCnt
                        )
                    )
                )
            }

            "dl4_search_secret" -> {
                onRequestCheck(
                    ActionCheckSpec("dl4_secret_search", "取引部屋北壁の探索", CheckSkillKind.SEARCH_INDOOR, CheckExecutionMode.PARTY_ANY_ONE, 12)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "屋内探索(DC12)")
                    if (res.overallSuccess) {
                        state.discoveredSecrets.add("dl_4_5")
                        state.discoveredSecrets.add("DL5")
                        state.appendGm("【隠し扉発見！】北壁に蛮族語で『コロス・クスリ』と刻まれた秘密扉（⑤）を発見しました！ただし扉の奥からは、蛮族たちすら手を出さず封印していた魔法文明時代の超重量級守護者『Lv.8 ロックゴーレム』の凄まじい魔力圧を感じます……！")
                    } else {
                        state.appendGm("壁面に変わった仕掛けは見つかりませんでした。")
                    }
                    onUiUpdated()
                }
            }

            "dl5_challenge_golem" -> {
                state.visitedRooms.add("DL5")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "s2_battle_rock_golem",
                        title = "【枯れた迷宮⑤秘密の石室】古代の守護者 Lv.8 ロックゴーレム",
                        monsters = listOf("mon_ゴーレム_lv8_ロックゴーレム" to 1)
                    )
                )
            }

            // 5) & 6) Secret Factory Infiltration & Boss Raid
            "approach_secret_factory" -> {
                state.sceneId = "factory_outside"
                state.inDungeonMapMode = false
                state.appendGm(
                    "下町南部（〈守りの剣〉の保護範囲外）、『泉の迷宮』から伸びる石造りの上水路に面した古い醸造廃屋の前に辿り着きました。\n" +
                        "窓は板で打ち付けられていますが、内部から薬品を煮詰める異臭と微かな魔力の光が漏れています。表口・裏口・上水路の3箇所からアプローチを選べます！",
                    "🏭 下町・〈ナイトアイ〉秘密製造所"
                )
                onUiUpdated()
            }

            "factory_scout_aqueduct" -> {
                state.setFlag("factory_aqueduct_scouted", true)
                state.appendGm(
                    "【上水路からの完璧な水中偵察！】清冽な水路を音もなく潜り抜けて内部構造を完全に把握しました！\n" +
                        "・裏口すぐの小部屋には見張りの蛮族（ダガーフッドたち）がおり、失踪していた魔術師見習い『キリアス・ノートン』が縛られて調合を強制されています！\n" +
                        "・さらに奥の大醸造室には、人間に化けて裏社会を操っていた黒幕魔人『ディアボロカデット』と護衛のレッサーオーガ、フーグル部隊が陣取っています！"
                )
                onUiUpdated()
            }

            "factory_enter_back" -> {
                val hasSmallKey = ScenarioPartyHelper.countItem(party, "grz_small_key", "小さな鍵（秘密製造所裏口）") > 0
                if (hasSmallKey) {
                    state.appendSystem("🔑 仲買人から奪った〈小さな鍵〉を使い、音もなく裏口の錠前を開けました！", "裏口解錠")
                    proceedBackDoorStealth(state, onRequestCheck, onUiUpdated)
                } else {
                    onRequestCheck(
                        ActionCheckSpec("s2_back_lock", "製造所裏口のピッキング解錠", CheckSkillKind.DISARM_INDOOR, CheckExecutionMode.REPRESENTATIVE, 12)
                    ) { res ->
                        state.appendSystem(res.formatChipText(), "解除判定(DC12)")
                        if (res.overallSuccess) {
                            proceedBackDoorStealth(state, onRequestCheck, onUiUpdated)
                        } else {
                            val al = state.addCount("alert_level", 1)
                            state.appendSystem("ピッキングの金属音が響き ★警戒値 +1（現在:${al}）。もう一度解錠を試みるか表口から突入できます。", "解錠失敗")
                            onUiUpdated()
                        }
                    }
                }
            }

            "factory_enter_front" -> {
                val hasLargeKey = ScenarioPartyHelper.countItem(party, "grz_large_key", "大きな鍵（秘密製造所表口）") > 0
                val al = state.addCount("alert_level", 2)
                state.sceneId = "factory_inside"
                state.appendSystem(
                    (if (hasLargeKey) "🔑 〈大きな鍵〉で表扉を開け放って正面突入！" else "💥 表扉を蹴破って正面突入！") +
                        " 警報の鐘が鳴り ★警戒値 +2（現在:${al}）！まずは手前の見張り部隊と激突します！",
                    "正面突入"
                )
                onUiUpdated()
            }

            "factory_fight_lookouts" -> {
                val hoodCnt = (party.size - 2).coerceAtLeast(1)
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "s2_battle_lookouts",
                        title = "【秘密製造所・前室】見張りダガーフッド＆アローフッド戦",
                        monsters = listOf(
                            "mon_蛮族_lv1_ダガーフッド" to hoodCnt,
                            "mon_蛮族_lv1_アローフッド" to 1
                        ),
                        partyAmbushBonus = state.flag("backdoor_stealth_ok")
                    )
                )
            }

            "factory_listen_boss_door" -> {
                state.setFlag("factory_listened_boss", true)
                onRequestCheck(
                    ActionCheckSpec("s2_boss_listen", "奥の大醸造室への聞き耳", CheckSkillKind.LISTEN, CheckExecutionMode.PARTY_ANY_ONE, 10)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "聞き耳判定(DC10)")
                    if (res.overallSuccess) {
                        state.appendNpc(
                            "黒幕（ディアボロカデット）の声", "奥の醸造室からの会話", "😈", "#EF4444",
                            "「……街で衛士の嗅ぎ回りが増えている。今夜分の精製が終わり次第、明日の朝にはこの製造所を焼き払って証拠ごと撤収するぞ。衛士どもが踏み込む頃にはもぬけの殻というわけだ、ククク……！」"
                        )
                        state.appendGm("【重大事実判明！】今ここで衛士隊を呼びに戻れば、本隊が到着する前に黒幕ディアボロカデットは逃亡してしまいます（依頼自体は達成で1,500G/人）。黒幕ごと完全に壊滅させて特別ボーナス（計2,500G/人＋剣のかけら6個）を得るなら、今すぐ突入するしかありません！")
                    } else {
                        state.appendGm("水音に遮られて会話の詳細までは聞き取れませんでした。")
                    }
                    onUiUpdated()
                }
            }

            "factory_raid_mastermind" -> {
                val alert = state.count("alert_level", 0)
                val enemies = mutableListOf(
                    "mon_蛮族_lv6_ディアボロカデット(魔人形態)" to 1,
                    "mon_蛮族_lv4_レッサーオーガ" to 1,
                    "mon_蛮族_lv5_フーグルアサルター" to 1,
                    "mon_蛮族_lv3_フーグルマンサー" to 1
                )
                val reinfNote = when {
                    alert >= 11 -> {
                        enemies.add("mon_蛮族_lv4_レッサーオーガ" to 1)
                        "★警戒値${alert}(11以上)：増援レッサーオーガ×1追加！"
                    }
                    alert >= 7 -> {
                        enemies.add("mon_蛮族_lv5_フーグルアサルター" to 1)
                        "★警戒値${alert}(7〜10)：増援フーグルアサルター×1追加！"
                    }
                    alert >= 4 -> {
                        enemies.add("mon_蛮族_lv3_フーグルマンサー" to 1)
                        "★警戒値${alert}(4〜6)：増援フーグルマンサー×1追加！"
                    }
                    else -> "★警戒値${alert}(3以下)：迅速な隠密捜査により敵の増援なし！"
                }
                state.appendSystem("⚔ 黒幕決戦突入！（$reinfNote）", "最終決戦")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "s2_battle_mastermind",
                        title = "【最終決戦】黒幕ディアボロカデット＆製造所護衛部隊",
                        monsters = enemies,
                        leaderSwordShards = 6
                    )
                )
            }

            "report_guards_immediately" -> {
                settleScenario2(context, state, defeatedMastermind = false, soldRecipeToFatima = false)
                onUiUpdated()
            }

            "replay_reset" -> {
                ScenarioSaveRepository.resetState(context, ScenarioSaveRepository.SCENARIO_2_ID)
                val fresh = ScenarioRuntimeState(ScenarioSaveRepository.SCENARIO_2_ID)
                ensureInitialized(context, fresh)
                copyStateInto(fresh, state)
                onUiUpdated()
            }
        }
    }

    private fun enterRuinsGuildScene(state: ScenarioRuntimeState) {
        state.sceneId = "ruins_guild"
        state.appendGm("冒険道具街区『四つの象』の一角、古代遺物が並ぶ遺跡ギルドの応接室へ通されると、艶やかな黒髪のナイトメア女性――ギルド長“石の象”ファティマ・ファタールが微笑んで迎えました。", "🏛 四つの象・遺跡ギルド")
        if (!state.flag("bought_fatima_info")) {
            state.appendNpc(
                "“石の象”ファティマ・ファタール", "遺跡ギルド長", "🦇", "#C084FC",
                "「あら、衛士隊から頼まれた〈ナイトアイ〉の件ね？街中で騒ぎを立てずに闇市と売人の居場所を知りたいなら、情報料【100G】でお教えするわよ。」"
            )
        }
    }

    private fun proceedBackDoorStealth(
        state: ScenarioRuntimeState,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onUiUpdated: () -> Unit
    ) {
        state.sceneId = "factory_inside"
        onRequestCheck(
            ActionCheckSpec("s2_back_stealth", "裏口からの隠密侵入", CheckSkillKind.STEALTH_NATURE, CheckExecutionMode.PARTY_ANY_ONE, 8)
        ) { res ->
            state.appendSystem(res.formatChipText(), "隠密判定(DC8)")
            if (res.overallSuccess) {
                state.setFlag("backdoor_stealth_ok", true)
                state.appendGm("見張りのダガーフッドたちに一切気づかれず背後に回り込みました！部屋の隅には失踪していた魔術師学生キリアスが縛られています。奇襲をかけて見張りを一気に片付けましょう！")
            } else {
                val al = state.addCount("alert_level", 1)
                state.appendGm("床板が軋んで見張りのダガーフッドが振り返りました！（★警戒値+1 → 現在:${al}）大声を出される前に倒しましょう！")
            }
            onUiUpdated()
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
            val al = state.addCount("alert_level", 2)
            state.appendSystem("⚠ 戦闘から一時撤退しました（★警戒値 +2 → 現在:${al}）。体勢を立て直して再突入するか、衛士隊への通報に切り替えられます。", "一時撤退")
            return
        }
        state.addCount("defeated_monster_lv_sum", defeatedMonsterLvSum)

        when (battleId) {
            "s2_battle_brokers" -> {
                state.clearedRooms.add("DL4")
                state.setFlag("clue_factory_located", true)
                ScenarioPartyHelper.grantItem(context, "grz_night_eye", "ナイトアイ", "potion", "薬品", 0, 10)
                ScenarioPartyHelper.grantItem(context, "grz_large_key", "大きな鍵（秘密製造所表口）", "gear", "冒険道具", 0, 1)
                ScenarioPartyHelper.grantItem(context, "grz_small_key", "小さな鍵（秘密製造所裏口）", "gear", "冒険道具", 0, 1)
                state.appendGm(
                    "仲買人のレッサーオーガとボルグ部隊を制圧しました！\n" +
                        "彼らの懐から取引品の〈ナイトアイ〉×10粒、下町『泉の迷宮』上水路沿いの製造所を示す略図、そして製造所の〈大きな鍵（表口用）〉と〈小さな鍵（裏口用）〉を発見しました！"
                )
                state.appendSystem("🔑 〈小さな鍵（裏口用）〉〈大きな鍵（表口用）〉＋証拠品〈ナイトアイ〉×10 を押収！下町の秘密製造所へ乗り込めます！", "仲買人撃破！")
            }

            "s2_battle_rock_golem" -> {
                state.clearedRooms.add("DL5")
                val bonusGold = 4000
                ScenarioPartyHelper.awardPartyGoldAndExp(context, bonusGold / party.size.coerceAtLeast(1), 0, 10, "枯れた迷宮のロックゴーレム撃破戦利品(${bonusGold}G分配)")
                state.appendSystem("🗿 脅威の Lv.8 ロックゴーレムを見事撃破！核となっていた希少な魔晶石・宝玉（計4,000G相当＋名誉+10点）を獲得しました！", "超強敵撃破！")
            }

            "s2_battle_lookouts" -> {
                state.setFlag("factory_guards_cleared", true)
                state.setFlag("kirias_rescued", true)
                state.appendNpc(
                    "キリアス・ノートン", "救出された魔術師ギルドの学生（16歳）", "🧑‍🎓", "#38BDF8",
                    "「た、助かった……ありがとうございます！連中は人間に化けた蛮族の一団で、僕を攫って無理やり〈ナイトアイ〉の触媒抽出を手伝わせていたんです！\n" +
                        "この机にあるのが〈ナイトアイ〉の『製造レシピ原本』です。奥の醸造室には黒幕の魔人（ディアボロカデット）がいます……気をつけてください！」"
                )
                state.appendSystem("✨ 魔術師学生キリアスを無事救出し、『〈ナイトアイ〉製造レシピ原本』を押収しました！", "人質救出成功")
            }

            "s2_battle_mastermind" -> {
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 200, 6)
                state.appendNpc(
                    "ディアボロカデット", "撃破された〈ナイトアイ〉事件の黒幕", "😈", "#EF4444",
                    "「ぐおぉぉっ……！〈守りの剣〉の死角を突いて人間どもを内側から腐らせる計画が、たかが冒険者ごときに潰されるとは……！」"
                )
                if (state.flag("fatima_recipe_offer") && state.flag("kirias_rescued")) {
                    AlertDialog.Builder(context)
                        .setTitle("📜 押収した『〈ナイトアイ〉製造レシピ』の扱い")
                        .setMessage(
                            "遺跡ギルドの“石の象”ファティマから『レシピを密かに渡せば1人2,000Gで買い取る』と持ちかけられていました。どうしますか？"
                        )
                        .setPositiveButton("衛士隊へすべての証拠を提出して焼却処分（正道・名誉+20）") { _, _ ->
                            settleScenario2(context, state, defeatedMastermind = true, soldRecipeToFatima = false)
                        }
                        .setNeutralButton("レシピの写しを密かにファティマへ売る（+2,000G/人・名誉なし）") { _, _ ->
                            settleScenario2(context, state, defeatedMastermind = true, soldRecipeToFatima = true)
                        }
                        .setCancelable(false)
                        .show()
                } else {
                    settleScenario2(context, state, defeatedMastermind = true, soldRecipeToFatima = false)
                }
            }
        }
        state.syncPartySheets(party)
    }

    private fun settleScenario2(
        context: Context,
        state: ScenarioRuntimeState,
        defeatedMastermind: Boolean,
        soldRecipeToFatima: Boolean
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        // 押収した違法薬物ナイトアイをすべて衛士隊へ提出
        val nightEyes = ScenarioPartyHelper.countItem(party, "grz_night_eye", "ナイトアイ")
        if (nightEyes > 0) {
            ScenarioPartyHelper.consumeItem(context, "grz_night_eye", "ナイトアイ", nightEyes)
        }

        val baseRewardPerPc = 1500
        val bossBonusPerPc = if (defeatedMastermind) 1000 else 0
        val fatimaSecretPerPc = if (soldRecipeToFatima) 2000 else 0
        val totalGoldPerPc = baseRewardPerPc + bossBonusPerPc + fatimaSecretPerPc

        // 公式経験点：1,000点 ＋ 倒した魔物のレベル合計×10点（＋1ゾロは自動加算済）
        val monLvSum = state.count("defeated_monster_lv_sum", 0)
        val totalExpPerPc = 1000 + monLvSum * 10
        val honorPerPc = when {
            soldRecipeToFatima -> 5
            defeatedMastermind -> 25
            else -> 15
        }

        ScenarioPartyHelper.awardPartyGoldAndExp(
            context = context,
            perPcGold = totalGoldPerPc,
            perPcExp = totalExpPerPc,
            perPcHonor = honorPerPc,
            reason = if (defeatedMastermind) "シナリオ『夜の目を追え』黒幕討伐・完全解決報酬" else "シナリオ『夜の目を追え』製造所通報達成報酬"
        )

        state.isCompleted = true
        state.sceneId = "completed"
        state.inDungeonMapMode = false

        val thomasSpeech = if (defeatedMastermind) {
            "「なんという働きだ……！〈ナイトアイ〉の秘密製造所を突き止めたばかりか、裏で糸を引いていた魔人ディアボロカデットの一味まで一網打尽にし、魔術師ギルドの学生まで救出してくれるとは！\n" +
                "衛士隊長ショーンも大喜びだ。約束通り基本報酬1,500Gに黒幕討伐ボーナス1,000Gを加えた【1人2,500G】を支払おう。君たちはグランゼールの誇りだ！」"
        } else {
            "「通報ありがとう！直ちに衛士隊で製造所を包囲・制圧して〈ナイトアイ〉の流通を断ち切ったぞ。黒幕の幹部は水路から逃走したようだが、製造設備は完全に破壊できた。\n" +
                "約束通り【1人1,500G】の報酬を受け取ってくれ。本当に助かった！」"
        }
        state.appendNpc("トーマス・ネイサン", "中央衛士隊員", "👮", "#60A5FA", thomasSpeech)

        if (soldRecipeToFatima) {
            state.appendNpc(
                "“石の象”ファティマ・ファタール", "遺跡ギルド長（密談）", "🦇", "#C084FC",
                "「ふふ……確かにレシピを受け取ったわ。約束の【1人2,000G】よ。これで私たちだけの秘密ができたわね……また面白い仕事があったら声をかけるわ。」"
            )
        }

        state.appendSystem(
            "🏆 シナリオ『夜の目を追え』完結！\n" +
                "・最終経過時間: ${currentTimeSlotLabel(state)} ／ 最終★警戒値: ${state.count("alert_level", 0)}\n" +
                "・解決ランク: " + (if (defeatedMastermind) "🌟 黒幕ディアボロカデット完全壊滅！" else "✅ 衛士隊通報による製造所制圧") + "\n" +
                (if (soldRecipeToFatima) "・裏取引: 遺跡ギルドへレシピ売却 (+2,000G/人)\n" else "") +
                "━━━━━━━━━━━━━━\n" +
                "💰 各PC獲得報酬: +${totalGoldPerPc} G\n" +
                "⭐ 各PC獲得経験点: +${totalExpPerPc} EXP（基本1,000 + 撃破魔物Lv計${monLvSum}×10 ※1ゾロEXP別途自動反映済）\n" +
                "🎖 各PC獲得名誉点: +${honorPerPc} 点" +
                (if (defeatedMastermind) "（＋〈剣のかけら〉×6 獲得済！）" else ""),
            "事件解決！"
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
