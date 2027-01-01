package com.example.sw25floating.scenario

import android.content.Context
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.world.RaxiaWorldRepository
import kotlin.random.Random

/**
 * 『デモンズライン ―追憶の守人―』（DL）オープンワールドサバイバルキャンペーン完全実装エンジン
 * - 導入【中央域1：王都からの脱出】＆ 6つの冒険の目的
 * - 全8都市（A〜H）＋全8探索エリア（1〜8）の移動・昼夜12h経過・野営判定・疲労度（0〜5）管理
 * - 到達度★獲得と冒険者ギルドでの★清算成長（★ >= [AL]+2 で ★×200経験点）
 * - 5人の「追憶の守人」フェロー切り替え＆全20種「守人の遺品」収集連動強化
 * - エリアの「主」（剣のかけら強化）・後半「新たなる脅威」（フォルゴーン/ヴァンギガ/ラグアドログ）・浅き奈落中央域2〜9
 * - 71〜77日目オクスシルダ「魔神殲滅作戦」（イベント戦闘）／78日目失陥分岐／最終決戦【中央域10：大侵蝕迎撃戦】
 */
object DemonsLineCampaignEngine {

    const val SCENARIO_ID = "demons_line_openworld_campaign"

    private data class AreaExplorationDef(
        val roomId: String,
        val areaNum: Int,
        val areaName: String,
        val lordMonsterIds: List<Pair<String, Int>>,
        val lordShards: Int,
        val lordStars: Int,
        val lordTitle: String,
        val newThreatMonsterId: String,
        val newThreatTitle: String,
        val centralDomainTitle: String,
        val centralBossIds: List<Pair<String, Int>>,
        val centralShards: Int,
        val relic1Id: String,
        val relic2Id: String,
        val specialLandmarkLabel: String
    )

    private val AREA_DEFS: Map<String, AreaExplorationDef> = listOf(
        AreaExplorationDef(
            "DL1", 1, "平原",
            listOf("mon_動物_lv6_ペトロヴァイパー" to 1), 6, 1, "平原の主：(剣)ペトロヴァイパー",
            "mon_魔神_lv13_フォルゴーン", "新たなる脅威：(剣)フォルゴーン",
            "中央域2【裏切りの雪谷】", listOf("mon_魔神_lv5_アガル" to 2), 5,
            "dl_rel_guard_mantle", "dl_rel_magitech_belt", "崩れた聖堂と廃線跡を調査"
        ),
        AreaExplorationDef(
            "DL2", 2, "森林",
            listOf("mon_魔法生物_lv7_スカーレットスタンプ" to 1), 7, 1, "森林の主：(剣)スカーレットスタンプ",
            "mon_魔神_lv13_フォルゴーン", "新たなる脅威：(剣)フォルゴーン",
            "中央域3【血染めの式典】", listOf("mon_魔神_lv6_ダブラブルグ" to 1, "mon_魔神_lv4_アビスミニオンズ" to 2), 6,
            "dl_rel_fairy_glass", "dl_rel_jasmine_harp", "学者フィルイックと『風と水の塔』『皇国の聖域』を調査"
        ),
        AreaExplorationDef(
            "DL3", 3, "山岳",
            listOf("mon_蛮族_lv8_アラクルーデルハンター" to 1), 8, 1, "山岳の主：(剣)アラクルーデルハンター",
            "mon_魔神_lv13_フォルゴーン", "新たなる脅威：(剣)フォルゴーン",
            "中央域4【雷の贈り物】", listOf("mon_魔神_lv7_グルネル" to 1, "mon_魔動機_lv4_ブルドルン" to 1), 7,
            "dl_wpn_ukonyrkki", "dl_rel_kujata_gem", "ドーム遺跡（暗号4223）とヌス鉱山を調査"
        ),
        AreaExplorationDef(
            "DL4", 4, "湿地",
            listOf("mon_植物_lv9_グリーンセメタリー" to 1, "mon_ゴーレム_lv8_ロックゴーレム" to 1), 9, 1, "湿地の主：(剣)グリーンセメタリー＆ロックゴーレム",
            "mon_魔神_lv14_ヴァンギガ", "新たなる脅威：(剣)ヴァンギガ",
            "中央域5【魔動列車襲撃】", listOf("mon_魔神_lv7_ジヌゥネ" to 2), 7,
            "dl_rel_nomari_turban", "dl_rel_family_locket", "濃霧の湿地村と棄てられた集落を調査［危険感知DC14］"
        ),
        AreaExplorationDef(
            "DL5", 5, "荒野",
            listOf("mon_幻獣_lv9_キマイラ" to 1), 9, 1, "荒野の主：(剣)キマイラ",
            "mon_魔神_lv14_ヴァンギガ", "新たなる脅威：(剣)ヴァンギガ",
            "中央域6【暗き底からの帰還】", listOf("mon_dl_dark_bottom_lord" to 1), 9,
            "dl_rel_blacksilver_whistle", "dl_rel_avenger_mask", "ラーリス邪教団遺跡（ミュレーナ救出）と谷間の橋を調査"
        ),
        AreaExplorationDef(
            "DL6", 6, "峡湾",
            listOf("mon_魔神_lv9_ラグナカング" to 1), 9, 1, "峡湾の主：(剣)ラグナカング",
            "mon_魔神_lv16_ラグアドログ", "新たなる脅威：(剣)ラグアドログ",
            "中央域7【テュータルの胎動】", listOf("mon_魔神_lv9_ゴードベル" to 1), 9,
            "dl_rel_nomari_sash", "dl_rel_air_shoes", "雪竜の子“白竜”と迷い子ヴィルマの保護＆ガラス天蓋の遺跡"
        ),
        AreaExplorationDef(
            "DL7", 7, "雪森",
            listOf("mon_動物_lv10_レッドヘルム" to 1), 10, 1, "雪森の主：(剣)レッドヘルム",
            "mon_魔神_lv16_ラグアドログ", "新たなる脅威：(剣)ラグアドログ",
            "中央域8【雪に埋もれた祈り】", listOf("mon_魔神_lv10_セラッサルーイ" to 1), 10,
            "dl_rel_angraecum_ring", "dl_arm_sacred_tree_shield", "妖精の門スカディ（六花のブローチ）＆スプリングフルーツ採集"
        ),
        AreaExplorationDef(
            "DL8", 8, "凍原",
            listOf("mon_魔動機_lv13_コロッサス:ポーン" to 1), 13, 2, "凍原の主：(剣)コロッサス：ポーン",
            "mon_魔神_lv16_ラグアドログ", "新たなる脅威：(剣)ラグアドログ",
            "中央域9【失われた結婚式】", listOf("mon_魔神_lv12_ルンゼマーゼ" to 1), 12,
            "dl_rel_blessed_bouquet", "dl_wpn_ikuis_skarmos", "監視哨〈コロッサスジャマー〉＆氷結砦地下ムーンライトプリンセス解放"
        )
    ).associateBy { it.roomId }

    private val CITY_ARRIVAL_STARS = mapOf(
        "DLB" to 2, "DLC" to 2, "DLD" to 5, "DLE" to 3, "DLF" to 5, "DLG" to 3, "DLH" to 3
    )

    // =========================================================================
    // 状態ヘルパー（平均Lv[AL]・日数・昼夜・疲労度・★・遺品）
    // =========================================================================
    fun partyAverageLevel(party: List<CharacterSheet>): Int {
        if (party.isEmpty()) return 5
        val sum = party.sumOf { it.adventurerLevel().coerceAtLeast(1) }
        return ((sum + party.size / 2) / party.size).coerceAtLeast(1)
    }

    fun getFatigue(state: ScenarioRuntimeState, charId: String): Int =
        state.count("dl_fatigue_${charId}", 0).coerceIn(0, 5)

    fun fatiguePenaltyFor(fatigue: Int): Int = when {
        fatigue >= 3 -> -2
        fatigue == 2 -> -1
        else -> 0
    }

    fun adjustPartyFatigue(state: ScenarioRuntimeState, party: List<CharacterSheet>, delta: Int, isMorningMeliaTick: Boolean = false) {
        for (pc in party) {
            var next = (getFatigue(state, pc.id) + delta).coerceIn(0, 5)
            if (isMorningMeliaTick && pc.race.contains("メリア")) {
                next = (next - 1).coerceAtLeast(0)
            }
            state.setCount("dl_fatigue_${pc.id}", next)
        }
    }

    fun unlockedRelicSet(state: ScenarioRuntimeState): Set<String> =
        DemonsLineCatalog.ALL_20_RELICS.map { it.id }.filter { state.flag("relic_${it}") }.toSet()

    private fun obtainRelic(context: Context, state: ScenarioRuntimeState, relicId: String) {
        if (state.flag("relic_${relicId}")) return
        val spec = DemonsLineCatalog.ALL_20_RELICS.firstOrNull { it.id == relicId } ?: return
        state.setFlag("relic_${relicId}")
        ScenarioPartyHelper.grantItem(
            context = context,
            itemId = spec.id,
            itemName = spec.name,
            kind = spec.itemKind,
            subCat = "守人の遺品",
            unitPrice = 0,
            qty = 1
        )
        // 現在同行中の守人フェローがいれば遺品解放状態を即座に再構築
        val activeKey = activeGuardianKey(state)
        if (activeKey.isNotBlank()) {
            val party = ScenarioPartyHelper.loadActiveParty(context)
            DemonsLineCatalog.recruitGuardianFellow(context, activeKey, partyAverageLevel(party), unlockedRelicSet(state))
        }
        val totalCnt = unlockedRelicSet(state).size
        state.appendSystem(
            "💠 守人の遺品〈${spec.name}〉（${spec.ownerLabel}）を入手しました！［収集数: ${totalCnt}/20］\n効果: ${spec.effectSummary}",
            "遺品獲得"
        )
    }

    private fun activeGuardianKey(state: ScenarioRuntimeState): String =
        listOf("alexandra", "katia", "zai", "tautumi", "nanaly")
            .firstOrNull { state.flag("dl_active_guardian_${it}") } ?: "alexandra"

    private fun setActiveGuardian(context: Context, state: ScenarioRuntimeState, key: String) {
        listOf("alexandra", "katia", "zai", "tautumi", "nanaly").forEach {
            state.setFlag("dl_active_guardian_${it}", it == key)
        }
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val prof = DemonsLineCatalog.recruitGuardianFellow(context, key, partyAverageLevel(party), unlockedRelicSet(state))
        state.appendSystem("🤝 追憶の守人『${prof.name} (Lv.${prof.level})』が同行フェローとして顕現しました！", "守人同行")
    }

    private fun advanceHalfDay(context: Context, state: ScenarioRuntimeState, halfDays: Int = 1) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        repeat(halfDays) {
            val wasNight = state.flag("dl_is_night")
            if (!wasNight) {
                state.setFlag("dl_is_night", true)
            } else {
                state.setFlag("dl_is_night", false)
                val newDay = state.addCount("dl_day", 1)
                // メリアは毎朝自動的に疲労度-1（DL公式ルール）
                adjustPartyFatigue(state, party, delta = 0, isMorningMeliaTick = true)
                if (newDay == 71 && !state.flag("dl_op_announced")) {
                    state.setFlag("dl_op_announced")
                    state.appendSystem("📯 【緊急伝令：71日目】要塞都市『H:オクスシルダ』にて大規模な「魔神殲滅作戦」（71〜77日目期限）が発令されました！", "作戦発令")
                }
                if (newDay >= 78 && !state.flag("dl_oksushilda_op_cleared") && !state.flag("dl_oksushilda_fallen")) {
                    state.setFlag("dl_oksushilda_fallen")
                    state.appendGm(
                        "【78日目昼：オクスシルダの失陥】\n77日目までに魔神殲滅作戦へ参戦しなかったため、北西の要塞都市オクスシルダは魔神の大軍に蹂躙され陥落してしまった……！だが残存部隊を結集しての最終決戦はまだ残されている！",
                        "🔥 オクスシルダの失陥"
                    )
                }
            }
            RaxiaWorldRepository.advanceWorldHours(context, 12, RaxiaWorldRepository.LivingExpenseMode.TRAVELING)
        }
    }

    // =========================================================================
    // 初期化 ＆ ステータスバナー
    // =========================================================================
    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        if (state.chatHistory.isNotEmpty()) return

        state.inDungeonMapMode = true
        state.currentRoomId = "DLA"
        state.visitedRooms.add("DLA")
        state.setCount("dl_day", 1)
        state.setCount("dl_stars", 0)
        state.setFlag("dl_is_night", false)
        obtainRelic(context, state, "dl_rel_lapis_amulet")
        setActiveGuardian(context, state, "alexandra")

        state.appendGm(
            "コルガナ地方北西部――2ヶ月前に発生した〈奈落の大侵蝕〉により全8エリアに“奈落の魔域”が出現し、都市を結ぶ魔動列車網は寸断された。\n" +
                "導入【中央域1：王都からの脱出】で魔神モヴキラの追撃を振り切り、紺碧の遺品〈ラピスラズリのお守り〉を託された君たちは、南端の鉄道拠点『A:クルツホルム』へと降り立つ！",
            "🐺 デモンズライン ―追憶の守人―"
        )
        state.appendNpc(
            "“黒狼使い”アレクサンドラ", "追憶の守人（ティエンス／女）", "🐺", "#38BDF8",
            "「私の記憶と力がこのお守りに宿っています。まずはあなたたちがこの北西の地へ足を踏み入れた『冒険の目的』を定め、かつて共に戦った5人の守人の遺品と寸断された鉄路を取り戻しましょう！」"
        )
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val al = partyAverageLevel(party)
        val day = state.count("dl_day", 1)
        val tod = if (state.flag("dl_is_night")) "🌙夜" else "☀昼"
        val stars = state.count("dl_stars", 0)
        val needStars = al + 2
        val maxFatigue = party.maxOfOrNull { getFatigue(state, it.id) } ?: 0
        val relicCnt = unlockedRelicSet(state).size
        val node = DemonsLineCatalog.DEMONS_LINE_MAP_SPEC.rooms.firstOrNull { it.id == state.currentRoomId }
        return "${tod}${day}日目 ｜ 📍${node?.code ?: "都市A"} ｜ ★${stars}/${needStars}(AL${al}) ｜ 最大疲労:${maxFatigue} ｜ 遺品:${relicCnt}/20"
    }

    // =========================================================================
    // 選択肢生成
    // =========================================================================
    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        if (state.isCompleted) {
            return listOf(
                ScenarioChoiceOption("dl_exit_world", "🗺", "コルガナ地方（世界地図）へ戻る", "", "キャンペーン完結済", "move"),
                ScenarioChoiceOption("dl_reset_campaign", "🔄", "キャンペーンを最初から新しく始める", "", "進行データ初期化", "warn")
            )
        }

        // 最初に6つの冒険の目的を選択（および導入ボス戦オプション）
        if (state.count("dl_purpose", 0) == 0) {
            return DemonsLineCatalog.ADVENTURE_PURPOSES_6.map { p ->
                ScenarioChoiceOption(
                    id = "dl_pick_purpose_${p.code}",
                    categoryIcon = "🎯",
                    label = "冒険の目的を選択：${p.title}",
                    playerSpeechText = "「私たちの目的は『${p.title}』だ！」",
                    subHint = "${p.summary}（特典: ${p.passiveBonusNote}）",
                    accentStyle = "primary"
                )
            }
        }

        val out = mutableListOf<ScenarioChoiceOption>()
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val al = partyAverageLevel(party)
        val cur = state.currentRoomId
        val day = state.count("dl_day", 1)
        val stars = state.count("dl_stars", 0)
        val relics = unlockedRelicSet(state)

        // 導入：中央域1【王都からの脱出】回想戦（未クリアならクルツホルムから挑戦可）
        if (cur == "DLA" && !state.flag("dl_intro_boss_won")) {
            out.add(ScenarioChoiceOption("dl_battle_intro_movkira", "⚔", "導入戦：中央域1【王都からの脱出】（(剣)モヴキラ戦・★+1）", "「追ってきた魔神モヴキラを迎え撃つ！」", "勝利で★+1＆〈ノマリの疲労回復薬〉×3支給", "combat"))
        }

        // 都市滞在中のメニュー（DLA〜DLH）
        if (cur in setOf("DLA", "DLB", "DLC", "DLD", "DLE", "DLF", "DLG", "DLH")) {
            // ★成長清算（★ >= [AL]+2）
            if (stars >= al + 2) {
                val gainExp = stars * 200
                out.add(ScenarioChoiceOption("dl_settle_stars", "🌟", "冒険者ギルドで到達度★を清算して成長する（★${stars}個 ➔ +${gainExp} EXP！）", "「これまでの踏破記録をギルドへ報告して清算しよう！」", "公式ルール：★ >= [AL(${al})]+2 達成！全員に ${gainExp} 経験点＋資金ボーナス", "primary"))
            }

            // 宿屋休息＆大浴場（疲労回復）
            out.add(ScenarioChoiceOption("dl_city_rest_bath", "🛏", "都市の宿屋＆大浴場で休息する（全員50G ／ HP・MP全快＆疲労度-2・半日経過）", "", "安全な街で疲労を癒やします", "sub"))

            // 5人の追憶の守人フェロー切り替え
            out.add(ScenarioChoiceOption("dl_switch_guardian", "🐺", "同行する『追憶の守人』フェローを切り替える（全5名・遺品${relics.size}/20連動）", "", "現在同行中: ${activeGuardianKey(state).uppercase()}（AL.${al}連動）", "sub"))

            // 各都市固有イベント
            when (cur) {
                "DLA" -> {
                    val fourCleared = listOf("DL1", "DL3", "DL4", "DL5").all { state.flag("dl_central_${it}") }
                    if (fourCleared && !state.flag("dl_rail_restored")) {
                        out.add(ScenarioChoiceOption("dl_report_jarno_rail", "🚂", "鉄道ギルド支部長ヤルノへ4区間（平原/山岳/湿地/荒野）魔域制圧を報告！", "「ヤルノ支部長、幹線ルート上の魔域をすべて掃討しました！」", if (day <= 60) "60日以内達成！報酬総額30,000G＆ダークドワーフ鍛冶解禁！" else "路線再開達成！（報酬15,000G＆鍛冶解禁）", "primary"))
                    }
                }
                "DLB" -> {
                    out.add(ScenarioChoiceOption("dl_ship_to_bosnhamn", "⛵", "港湾ギルドの定期船で『G:ボスンハムン』へ航行する（1人300G ／ 2日経過）", "「海路で一気に最北の港ボスンハムンへ向かおう！」", "陸路の雪原を回避して安全に北上", "move"))
                }
                "DLC" -> {
                    if (!state.flag("dl_paruake_tree_blessed")) {
                        out.add(ScenarioChoiceOption("dl_pray_nanaly_tree", "🌳", "街の中央に聳える『ナナリィのジャスミン大樹』に祈りを捧げる", "「これが森の都を救った守人ナナリィの大樹……」", "★+1＆〈ドライアードの若枝〉と疲労全快の祝福を獲得", "primary"))
                    }
                }
                "DLD" -> {
                    if ("dl_wpn_polar_staff" !in relics) {
                        out.add(ScenarioChoiceOption("dl_claim_polar_staff", "⛪", "トゥルヒダールのハルーラ神殿で遺品〈ポーラースタッフ〉を拝領する", "「守人カティアの遺志を継ぎ、魔神討伐に使わせてください！」", "カティアの遺品〈ポーラースタッフ〉＆〈祝福されしハルーラの聖印〉入手", "primary"))
                    }
                    out.add(ScenarioChoiceOption("dl_ropeway_to_elyabibi", "🚡", "山岳ロープウェイで『F:エルヤビビ温泉郷』へ登る（貸切1,000G ／ 2日経過）", "", "険しい火山の麓へ直行", "move"))
                }
                "DLE" -> {
                    if ("dl_wpn_myurakka" !in relics) {
                        out.add(ScenarioChoiceOption("dl_urshuma_cockatrice", "⚔", "元冒険者ウルシュマの試練：近隣のコカトリスを討伐して〈ミュラッカ〉を譲り受ける", "「ウルシュマ殿、私たちの実力を示して魔槍〈ミュラッカ〉を受け継ぎます！」", "Lv10コカトリス討伐（または30,000G支払い）で遺品〈ミュラッカ〉獲得", "combat"))
                        if (ScenarioPartyHelper.totalPartyGold(party) >= 30000) {
                            out.add(ScenarioChoiceOption("dl_urshuma_buy", "💰", "ウルシュマに30,000Gを支払って遺品魔槍〈ミュラッカ〉を譲り受ける", "", "戦闘なしで即座に〈ミュラッカ〉を獲得", "warn"))
                        }
                    }
                }
                "DLF" -> {
                    out.add(ScenarioChoiceOption("dl_elyabibi_onsen", "♨", "エルヤビビの名湯・火山温泉に浸かる（1人50G ／ 疲労度0まで全快＆HP/MP全回復！）", "「ふぅ〜っ、極寒の疲れが一気に吹き飛ぶいい湯だ！」", "目的①『帰郷』の場合はここで目的達成ボーナスも獲得！", "primary"))
                    if ("dl_rel_tyutal_coffin" !in relics) {
                        out.add(ScenarioChoiceOption("dl_leura_coffin", "⚙", "ツィオネイの末裔レウラを訪ね、遺品〈テュータルの棺〉を受け取る", "「タウトゥミが護り抜いたツィオネイの遺産、確かに預かります！」", "タウトゥミの最終遺品〈テュータルの棺〉入手", "primary"))
                    }
                }
                "DLG" -> {
                    out.add(ScenarioChoiceOption("dl_ship_to_isamia", "⛵", "定期船で南の『B:イーサミエ』へ戻る（1人300G ／ 2日経過）", "", "北スィーク海航路", "move"))
                    if (state.flag("dl_vilma_rescued") && !state.flag("dl_vilma_delivered")) {
                        out.add(ScenarioChoiceOption("dl_deliver_vilma", "👧", "救出した少女ヴィルマ・リオッサをボスンハムンの家族へ送り届ける", "「ヴィルマちゃん、もう安心だよ！」", "★+2＆目的④『人捜し』達成報酬！", "primary"))
                    }
                    if (relics.size >= 12 && !state.flag("dl_totoru_rewarded")) {
                        out.add(ScenarioChoiceOption("dl_report_totoru", "📚", "学者トトルへ収集した『守人の遺品（${relics.size}/20個）』の研究成果を報告する", "「トトル先生、各地で見つけた守人たちの遺品をご覧ください！」", if (relics.size >= 20) "全20種コンプリート！2d×5,000G＋名誉30点＋称号『守人研究の第一人者』！" else "12個以上達成！研究報酬 2d×5,000G を獲得！", "primary"))
                    }
                }
                "DLH" -> {
                    if (day in 71..77 && !state.flag("dl_oksushilda_op_cleared")) {
                        out.add(ScenarioChoiceOption("dl_oksushilda_operation", "📯", "【71〜77日目限定】部隊長イリーチナと共に『オクスシルダ魔神殲滅作戦』へ出撃！（イベント戦闘）", "「イリーチナ隊長、壁の守人と共に魔神の大軍を押し返します！」", "戦力HPイベント戦闘＋指揮官戦！勝利で★+3＆オクスシルダ防衛成功（傭兵目的+20,000G）", "combat"))
                    }
                    val centralClearedCount = AREA_DEFS.keys.count { state.flag("dl_central_${it}") }
                    if (centralClearedCount >= 3 || day >= 71 || relics.size >= 10) {
                        out.add(ScenarioChoiceOption("dl_final_assault", "🔥", "最終決戦：中央域10【大侵蝕迎撃戦】（(剣)エゼルヴ＆シャバライ戦）へ挑む！", "「5人の守人の追憶と共に――北西の大地を〈奈落の大侵蝕〉から奪還する！」", "イリーチナ＆全守人の援護を受けて大侵蝕の元凶を討つ最終決戦！", "combat"))
                    }
                }
            }
        }

        // 探索エリア滞在中のメニュー（DL1〜DL8）
        val areaDef = AREA_DEFS[cur]
        if (areaDef != null) {
            // 1. ランドマーク探索＆遺品回収
            if (!state.flag("dl_landmark_${cur}")) {
                out.add(ScenarioChoiceOption("dl_explore_landmark_${cur}", "🔍", "エリア探索：${areaDef.specialLandmarkLabel}［探索/危険感知判定］", "「周囲の警戒を怠らず、守人の痕跡を調べよう！」", "遺品2種や重要イベント（白竜・スカディ・妖精姫など）を発見", "check"))
            }
            // 2. エリアの「主」討伐（剣のかけら強化）
            if (!state.flag("dl_lord_${cur}")) {
                out.add(ScenarioChoiceOption("dl_battle_lord_${cur}", "⚔", "${areaDef.lordTitle} に挑む（剣のかけら×${areaDef.lordShards} ／ ★+${areaDef.lordStars}）", "「この一帯を縄張りにする『主』を討ち倒す！」", if (cur == "DL8" && state.flag("dl_has_colossus_jammer")) "⚡〈コロッサスジャマー〉稼働中：主の特殊能力を弱体化して戦闘！" else "撃破でエリア安全化＆到達度★+${areaDef.lordStars}", "combat"))
            }
            // 3. 浅き奈落・中央域攻略
            if (!state.flag("dl_central_${cur}")) {
                out.add(ScenarioChoiceOption("dl_battle_central_${cur}", "🕳", "浅き奈落を突破し『${areaDef.centralDomainTitle}』の奈落の核を破壊する！（★+2）", "「魔域の中央域へ突入し、〈奈落の核〉を砕くぞ！」", "外縁突破＋中央域ボス戦！勝利で路線復旧条件進行＆★+2", "combat"))
            }
            // 4. 後半「新たなる脅威」（AL>=9 または 日数>=40）
            if ((al >= 9 || day >= 40) && !state.flag("dl_threat_${cur}")) {
                out.add(ScenarioChoiceOption("dl_battle_threat_${cur}", "💀", "${areaDef.newThreatTitle} を迎撃する！（高難度・★+3）", "「深奥から現れた上位魔神……ここで食い止める！」", "撃破で★+3＆大量の剣のかけら獲得", "combat"))
            }
            // 5. 野外での野営（夜間または疲労回復準備）
            out.add(ScenarioChoiceOption("dl_wilderness_camp", "⛺", "野外で野営を行う［レンジャー/スカウト野営判定・半日経過］", "", "雪山用テントやスプリングフルーツ所持で+2ボーナス", "sub"))
        }

        // 妖精の通り道ショートカット（〈六花のブローチ〉所持時：雪森DL7 ↔ 森都パルアケDLC）
        if (state.flag("dl_has_rokka_brooch") && (cur == "DL7" || cur == "DLC")) {
            val dest = if (cur == "DL7") "DLC" else "DL7"
            val destName = if (dest == "DLC") "都市C:パルアケ" else "エリア7:雪森"
            out.add(ScenarioChoiceOption("dl_move_${dest.removePrefix("DL")}", "❄", "〈六花のブローチ〉で『妖精の通り道』を通り ${destName} へ瞬時移動", "", "疲労増加なしでショートカット移動！", "move"))
        }

        // 隣接ノードへの移動
        val neighbors = DemonsLineCatalog.DEMONS_LINE_MAP_SPEC.edges
            .filter { it.fromRoomId == cur || it.toRoomId == cur }
            .map { if (it.fromRoomId == cur) it.toRoomId else it.fromRoomId }
            .distinct()
        for (nid in neighbors) {
            if ((cur == "DLD" && nid == "DLF") || (cur == "DLF" && nid == "DLD")) {
                // ロープウェイ区間
            }
            val node = DemonsLineCatalog.DEMONS_LINE_MAP_SPEC.rooms.firstOrNull { it.id == nid } ?: continue
            val shortKey = nid.removePrefix("DL")
            val railFast = state.flag("dl_rail_restored") && nid in setOf("DLA", "DL1", "DLE", "DL3", "DL4", "DL5", "DLD")
            val hint = if (railFast) "🚂復旧魔動列車（疲労なし・半日）" else "徒歩/踏破移動（半日経過・夜間は野営判定）"
            out.add(ScenarioChoiceOption("dl_move_${shortKey}", "🧭", "[${node.code}] ${node.name} へ移動", "", hint, "move"))
        }

        out.add(ScenarioChoiceOption("dl_exit_world", "🗺", "いったんコルガナ地方（世界地図）へ戻る", "", "進行状況・疲労・遺品は自動保存されます", "sub"))
        return out
    }

    // =========================================================================
    // 選択肢ハンドラ ＆ イベント戦闘・通常戦闘連携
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
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val al = partyAverageLevel(party)

        if (choice.id == "dl_exit_world") {
            val worldReg = when (state.currentRoomId) {
                "DLD", "DLF", "DL3", "DL5" -> "kolgana_tuulhidar"
                "DLG", "DLH", "DL6", "DL7", "DL8" -> "kolgana_oksushilda"
                else -> "kolgana_kurzholm"
            }
            RaxiaWorldRepository.setPartyRegion(context, worldReg)
            onExitToWorldMap(worldReg)
            return
        }
        if (choice.id == "dl_reset_campaign") {
            ScenarioSaveRepository.resetState(context, SCENARIO_ID)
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

        // 冒険の目的選択（1〜6）
        if (choice.id.startsWith("dl_pick_purpose_")) {
            val code = choice.id.removePrefix("dl_pick_purpose_").toIntOrNull() ?: 1
            state.setCount("dl_purpose", code)
            val p = DemonsLineCatalog.ADVENTURE_PURPOSES_6.first { it.code == code }
            if (code == 3) {
                val perPc = 10000 / party.size.coerceAtLeast(1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, perPc, 0, 0, "DL目的③『傭兵』前金契約金（総額10,000G）")
                state.appendSystem("💰 傭兵契約の前金としてパーティ総額 10,000G（1人 +${perPc}G）を受け取りました！71〜77日目にH:オクスシルダへ参戦しましょう！", "傭兵前金")
            }
            state.appendGm("冒険の目的『${p.title}』を設定しました！\n（常時特典：${p.passiveBonusNote}）", "🎯 目的決定")
            onUiUpdated()
            return
        }

        // マップ移動（dl_move_*）
        if (choice.id.startsWith("dl_move_")) {
            val suffix = choice.id.removePrefix("dl_move_")
            val destId = "DL${suffix}"
            val node = DemonsLineCatalog.DEMONS_LINE_MAP_SPEC.rooms.firstOrNull { it.id == destId } ?: return
            val firstVisit = destId !in state.visitedRooms
            val viaFairyPath = state.flag("dl_has_rokka_brooch") &&
                ((state.currentRoomId == "DL7" && destId == "DLC") || (state.currentRoomId == "DLC" && destId == "DL7"))
            val railFast = state.flag("dl_rail_restored") && destId in setOf("DLA", "DL1", "DLE", "DL3", "DL4", "DL5", "DLD")

            state.currentRoomId = destId
            state.visitedRooms.add(destId)

            if (!viaFairyPath) {
                val movingAtNight = state.flag("dl_is_night")
                advanceHalfDay(context, state, 1)
                if (!railFast && (movingAtNight || destId in setOf("DL6", "DL7", "DL8"))) {
                    adjustPartyFatigue(state, party, delta = 1)
                    state.appendSystem("❄ 険しい北西路の強行移動により疲労度が +1 上昇しました（宿屋・温泉・野営・ノマリの疲労回復薬で回復可能）。", "疲労蓄積")
                }
            } else {
                state.appendSystem("❄ 〈六花のブローチ〉が輝き、『妖精の通り道』を抜けて疲労なしで『${node.name}』へ移動しました！", "妖精の通り道")
            }

            // 都市初到達ボーナス★
            val cityStar = CITY_ARRIVAL_STARS[destId]
            if (firstVisit && cityStar != null && !state.flag("dl_arrived_${destId}")) {
                state.setFlag("dl_arrived_${destId}")
                val totalStars = state.addCount("dl_stars", cityStar)
                state.clearedRooms.add(destId)
                state.appendSystem("🌟 新たな拠点『${node.name}』へ初到達！到達度 ★+${cityStar}（現在 ★${totalStars}個）を獲得しました！", "都市到達★")
            } else {
                state.appendGm("『[${node.code}] ${node.name}』へ到着した。", "📍 移動完了")
            }
            onUiUpdated()
            return
        }

        // エリアランドマーク探索（dl_explore_landmark_DL1..DL8）
        if (choice.id.startsWith("dl_explore_landmark_")) {
            val areaId = choice.id.removePrefix("dl_explore_landmark_")
            val def = AREA_DEFS[areaId] ?: return
            val maxFat = party.maxOfOrNull { getFatigue(state, it.id) } ?: 0
            val fatPen = fatiguePenaltyFor(maxFat)
            val purposeBonus = if (state.count("dl_purpose", 0) == 1) 2 else 0
            val dc = (10 + def.areaNum / 2).coerceIn(10, 15)
            onRequestCheck(
                ActionCheckSpec(
                    checkId = "dl_chk_${areaId}",
                    title = "${def.areaName}の探索（疲労修正${fatPen}）",
                    skillKind = if (areaId == "DL4") CheckSkillKind.DANGER_SENSE_NATURE else CheckSkillKind.SEARCH_NATURE,
                    mode = CheckExecutionMode.PARTY_ANY_ONE,
                    targetDc = dc,
                    extraFlatBonus = fatPen + purposeBonus
                )
            ) { res ->
                state.appendSystem(res.formatChipText(), "エリア探索")
                state.setFlag("dl_landmark_${areaId}")
                obtainRelic(context, state, def.relic1Id)
                obtainRelic(context, state, def.relic2Id)
                when (areaId) {
                    "DL2" -> state.appendNpc("フィルイック", "風と水の塔を調査するエルフ学者", "📖", "#34D399", "「おお、冒険者諸君！塔と聖域の碑文から、守人ナナリィの遺品が見つかったぞ！」")
                    "DL3" -> state.appendGm("山岳ドーム遺跡の端末に暗号【4223】を入力して隔壁を開放！タウトゥミとカティアの遺品を回収した！", "🔓 ドーム遺跡4223")
                    "DL4" -> if (!res.overallSuccess) {
                        adjustPartyFatigue(state, party, 1)
                        state.appendSystem("🌫 湿地の濃霧に巻かれて道に迷い、全員の疲労度が +1 上昇しました。", "濃霧")
                    }
                    "DL5" -> {
                        state.addCount("dl_stars", 1)
                        state.appendGm("ラーリス邪教団の遺跡から捕らわれていたミュレーナを救出し（★+1）、谷間の橋で守人の遺品を発見した！", "✨ 救出成功")
                    }
                    "DL6" -> {
                        state.setFlag("dl_vilma_rescued")
                        ScenarioPartyHelper.grantItem(context, "dl_itm_dragon_whistle", "竜の呼び子", "gear", "イベント重要品", 0, 1)
                        val dragonKind = if (state.count("dl_day", 1) >= 50) "立派に成長したレッサードラゴン" else "愛らしいドラゴネット"
                        state.appendGm("吹雪の峡湾で雪竜の子“白竜”（${dragonKind}）に守られていた少女『ヴィルマ・リオッサ』を無事保護し、〈竜の呼び子〉を託された！（G:ボスンハムンへ送り届けよう）", "🐉 白竜とヴィルマ")
                    }
                    "DL7" -> {
                        state.setFlag("dl_has_rokka_brooch")
                        ScenarioPartyHelper.grantItem(context, "dl_itm_rokka_brooch", "六花のブローチ", "accessory", "守人の遺品", 0, 1)
                        ScenarioPartyHelper.grantItem(context, "dl_itm_spring_fruit", "スプリングフルーツ", "potion", "食料・薬草", 100, 3)
                        state.appendNpc("スカディ", "雪森『妖精の門』の守護妖精", "❄", "#7DD3FC", "「礼節を知る旅人よ、〈六花のブローチ〉を授けましょう。これで雪森とパルアケを結ぶ『妖精の通り道』をいつでも渡れますよ」")
                    }
                    "DL8" -> {
                        state.setFlag("dl_has_colossus_jammer")
                        ScenarioPartyHelper.grantItem(context, "dl_itm_colossus_jammer", "コロッサスジャマー", "gear", "イベント重要品", 0, 1)
                        ScenarioPartyHelper.grantItem(context, "dl_itm_fairy_princess_gem", "妖精姫の宝石", "potion", "マジックアイテム", 0, 1)
                        state.appendNpc("ムーンライトプリンセス", "氷結砦地下の古代種妖精姫（DL p.109）", "🌙", "#C4B5FD", "「3色の魔方陣を解いて氷球から私を解き放ってくださり感謝します。私の祝福の結晶〈妖精姫の宝石〉を受け取ってください！」")
                    }
                }
                advanceHalfDay(context, state, 1)
            }
            return
        }

        // エリアの「主」戦闘（dl_battle_lord_DL1..DL8）
        if (choice.id.startsWith("dl_battle_lord_")) {
            val areaId = choice.id.removePrefix("dl_battle_lord_")
            val def = AREA_DEFS[areaId] ?: return
            val jammerActive = areaId == "DL8" && state.flag("dl_has_colossus_jammer")
            val effShards = if (jammerActive) 4 else def.lordShards
            if (jammerActive) {
                state.appendSystem("⚡ 〈コロッサスジャマー〉起動！凍原の主『コロッサス：ポーン』の出力と剣のかけら強化を大幅に弱体化させました！", "ジャマー作動")
            }
            onRequestBattle(
                ScenarioBattleSpec(
                    battleId = "dl_btl_lord_${areaId}",
                    title = def.lordTitle,
                    monsters = def.lordMonsterIds,
                    leaderSwordShards = effShards
                )
            )
            return
        }

        // 浅き奈落・中央域戦闘（dl_battle_central_DL1..DL8）
        if (choice.id.startsWith("dl_battle_central_")) {
            val areaId = choice.id.removePrefix("dl_battle_central_")
            val def = AREA_DEFS[areaId] ?: return
            state.appendGm("“奈落の魔域”の外縁を突破し、『${def.centralDomainTitle}』の最深部へ到達した！（※危険な場合はアレクサンドラの〈ラピスラズリのお守り〉による『奈落の扉』で撤退も可能）", "🕳 浅き奈落・中央域")
            onRequestBattle(
                ScenarioBattleSpec(
                    battleId = "dl_btl_central_${areaId}",
                    title = def.centralDomainTitle,
                    monsters = def.centralBossIds,
                    leaderSwordShards = def.centralShards
                )
            )
            return
        }

        // 後半「新たなる脅威」戦闘（dl_battle_threat_DL1..DL8）
        if (choice.id.startsWith("dl_battle_threat_")) {
            val areaId = choice.id.removePrefix("dl_battle_threat_")
            val def = AREA_DEFS[areaId] ?: return
            onRequestBattle(
                ScenarioBattleSpec(
                    battleId = "dl_btl_threat_${areaId}",
                    title = "${def.areaName}・${def.newThreatTitle}",
                    monsters = listOf(def.newThreatMonsterId to 1),
                    leaderSwordShards = 10
                )
            )
            return
        }

        when (choice.id) {
            "dl_battle_intro_movkira" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "dl_btl_intro_movkira",
                        title = "中央域1【王都からの脱出】・(剣)モヴキラ戦",
                        monsters = listOf("mon_魔神_lv5_モヴキラ" to 1),
                        leaderSwordShards = 5
                    )
                )
            }
            "dl_settle_stars" -> {
                val stars = state.count("dl_stars", 0)
                val expGain = stars * 200
                val goldSupport = stars * 300
                state.setCount("dl_stars", 0)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, goldSupport, expGain, stars * 2, "デモンズライン到達度★(${stars}個)ギルド清算成長")
                state.appendSystem("🌟 ギルドで ★${stars}個 を清算！各PCが 経験点 +${expGain}点 ／ 活動支援金 +${goldSupport}G ／ 名誉点 +${stars * 2}点 を獲得しました！（キャラシートから技能Lvを成長させると守人フェローの[AL]も連動上昇します）", "★成長清算完了")
                onUiUpdated()
            }
            "dl_city_rest_bath" -> {
                ScenarioPartyHelper.payPartyGold(context, 50, "北西都市の宿屋＆大浴場休息")
                adjustPartyFatigue(state, party, delta = -2)
                for ((cid, st) in state.pcStatuses.entries.toList()) {
                    state.pcStatuses[cid] = st.copy(currentHp = st.maxHp, currentMp = st.maxMp)
                }
                advanceHalfDay(context, state, 1)
                state.appendSystem("🛏 宿屋と大浴場でゆっくり休息し、全員のHP・MPが全快、疲労度が 2 段階回復しました！", "宿屋・大浴場")
                onUiUpdated()
            }
            "dl_switch_guardian" -> {
                val keys = listOf(
                    "alexandra" to "🐺 “黒狼使い”アレクサンドラ（前衛護衛・騎乗槍・イーヴ神聖魔法）",
                    "katia" to "⛪ “英雄殺し”カティア・ロッサ（ハルーラ全体治癒・対魔神弱点暴露）",
                    "zai" to "🔫 “凶弾の魔手”ザイ（長距離連続《狙撃》・魔動機銃術）",
                    "tautumi" to "⚡ “鉄機無双”タウトゥミ（雷属性格闘連撃・高速撹乱）",
                    "nanaly" to "🌳 “奪命の妾姫”ナナリィ（4属性守護結界・妖精魔法＆呪歌）"
                )
                com.example.sw25floating.ui.StyledChoiceDialog.show(
                    context = context,
                    title = "🤝 同行する『追憶の守人』フェローを選択（現在AL.${al} ／ 遺品${unlockedRelicSet(state).size}/20）",
                    options = keys.map { it.second }
                ) { idx ->
                    setActiveGuardian(context, state, keys[idx].first)
                    onUiUpdated()
                }
            }
            "dl_wilderness_camp" -> {
                val hasTent = ScenarioPartyHelper.countItem(party, "dl_itm_snow_tent_4", "雪山用テント") > 0 ||
                    ScenarioPartyHelper.countItem(party, "dl_itm_snow_tent_5", "雪山用テント") > 0 ||
                    ScenarioPartyHelper.countItem(party, "dl_itm_snow_tent_6", "雪山用テント") > 0
                val hasFruit = ScenarioPartyHelper.countItem(party, "dl_itm_spring_fruit", "スプリングフルーツ") > 0
                val campBonus = (if (hasTent) 2 else 0) + (if (hasFruit) 2 else 0)
                onRequestCheck(
                    ActionCheckSpec("dl_chk_camp", "寒冷地での野営判定（テント/果実補正+${campBonus}）", CheckSkillKind.DANGER_SENSE_NATURE, CheckExecutionMode.REPRESENTATIVE, 11, extraFlatBonus = campBonus)
                ) { res ->
                    state.appendSystem(res.formatChipText(), "野営判定")
                    advanceHalfDay(context, state, 1)
                    if (res.overallSuccess) {
                        adjustPartyFatigue(state, party, delta = -1)
                        for ((cid, st) in state.pcStatuses.entries.toList()) {
                            state.pcStatuses[cid] = st.copy(
                                currentHp = (st.currentHp + st.maxHp / 2).coerceAtMost(st.maxHp),
                                currentMp = (st.currentMp + st.maxMp / 2).coerceAtMost(st.maxMp)
                            )
                        }
                        state.appendSystem("⛺ 快適な野営に成功！HP・MPが半数回復し、疲労度も 1 段階回復しました。", "野営成功")
                    } else {
                        adjustPartyFatigue(state, party, delta = 1)
                        state.appendSystem("🥶 厳しい吹雪と夜気に晒され、疲労度が +1 上昇してしまいました……。", "野営難航")
                    }
                }
            }
            "dl_report_jarno_rail" -> {
                state.setFlag("dl_rail_restored")
                val inTime = state.count("dl_day", 1) <= 60
                val totalGold = if (inTime) 30000 else 15000
                val perPc = totalGold / party.size.coerceAtLeast(1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, perPc, 500, 15, "デモンズライン幹線4区間魔域攻略・路線再開報酬")
                // トゥルヒダールのダークドワーフ秘鍛冶職人『バルド・黒鉄炉』とのコネクションを正式締結（現地工房でイグニダイト加工が可能に）
                val freshLeader = ScenarioPartyHelper.loadActiveParty(context).firstOrNull()
                if (freshLeader != null && freshLeader.honorItems.none { it.name.startsWith("コネクション：バルド・黒鉄炉") }) {
                    com.example.sw25floating.character.CharacterRepository.upsert(
                        context,
                        freshLeader.copy(
                            honorItems = freshLeader.honorItems + com.example.sw25floating.character.HonorItemEntry("コネクション：バルド・黒鉄炉（顔見知り・幹線再開恩義）", 0)
                        )
                    )
                }
                state.appendNpc(
                    "ヤルノ・ユリマキ", "クルツホルム鉄道ギルド支部長", "🚂", "#34D399",
                    "「やったぞ、クルツホルムからリイネス、トゥルヒダールまでの魔動列車が再開通した！約束の報酬 ${totalGold}G（1人+${perPc}G）だ！トゥルヒダールのダークドワーフ鍛冶職人『バルド・黒鉄炉』も君たちとコネクションを結び、現地でイグニダイト加工を引き受けると言っていたぞ！」"
                )
                onUiUpdated()
            }
            "dl_ship_to_bosnhamn", "dl_ship_to_isamia" -> {
                val cost = 300 * party.size.coerceAtLeast(1)
                if (!ScenarioPartyHelper.payPartyGold(context, cost, "北スィーク海定期船運賃")) {
                    state.appendSystem("⚠ 船賃（${cost}G）が不足しています。", "資金不足")
                    onUiUpdated()
                    return
                }
                val dest = if (choice.id == "dl_ship_to_bosnhamn") "DLG" else "DLB"
                val firstVisit = dest !in state.visitedRooms
                state.currentRoomId = dest
                state.visitedRooms.add(dest)
                advanceHalfDay(context, state, 4) // 2日
                if (firstVisit && dest == "DLG" && !state.flag("dl_arrived_DLG")) {
                    state.setFlag("dl_arrived_DLG")
                    state.addCount("dl_stars", 3)
                    state.appendSystem("⛵ 海路で最北の港街『G:ボスンハムン』へ初到達！（★+3獲得）", "航海到着")
                } else {
                    state.appendSystem("⛵ 定期船で2日間の航海を終え、港へ到着しました。", "航海到着")
                }
                onUiUpdated()
            }
            "dl_pray_nanaly_tree" -> {
                state.setFlag("dl_paruake_tree_blessed")
                state.addCount("dl_stars", 1)
                adjustPartyFatigue(state, party, delta = -5)
                ScenarioPartyHelper.grantItem(context, "dl_wpn_dryad_branch", "ドライアードの若枝", "weapon", "スタッフ", 9000, 1)
                state.appendGm("ジャスミンの大樹が優しく風に揺れ、一行の疲労が完全に消え去った！根元から妖精の贈り物〈ドライアードの若枝〉と到達度★+1を授かった！", "🌳 大樹の祝福")
                onUiUpdated()
            }
            "dl_claim_polar_staff" -> {
                obtainRelic(context, state, "dl_wpn_polar_staff")
                ScenarioPartyHelper.grantItem(context, "dl_itm_blessed_halula_symbol", "祝福されしハルーラの聖印", "accessory", "技能用アイテム", 8000, 1)
                state.appendGm("トゥルヒダールのハルーラ神殿にて、守人カティアの遺品〈ポーラースタッフ〉と〈祝福されしハルーラの聖印〉を授かった！", "⛪ 星神の授与")
                onUiUpdated()
            }
            "dl_ropeway_to_elyabibi" -> {
                if (!ScenarioPartyHelper.payPartyGold(context, 1000, "エルヤビビ行き山岳ロープウェイ")) {
                    state.appendSystem("⚠ ロープウェイ運賃（1,000G）が不足しています。", "資金不足")
                    onUiUpdated()
                    return
                }
                val first = "DLF" !in state.visitedRooms
                state.currentRoomId = "DLF"
                state.visitedRooms.add("DLF")
                advanceHalfDay(context, state, 4)
                if (first && !state.flag("dl_arrived_DLF")) {
                    state.setFlag("dl_arrived_DLF")
                    state.addCount("dl_stars", 5)
                    state.appendSystem("🚡 ロープウェイで火山麓の温泉郷『F:エルヤビビ』へ初到達！（★+5獲得）", "温泉郷到達")
                }
                onUiUpdated()
            }
            "dl_urshuma_cockatrice" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "dl_btl_urshuma_cockatrice",
                        title = "リイネス郊外・コカトリス討伐試練",
                        monsters = listOf("mon_幻獣_lv10_コカトリス" to 1)
                    )
                )
            }
            "dl_urshuma_buy" -> {
                if (ScenarioPartyHelper.payPartyGold(context, 30000, "ウルシュマから遺品〈ミュラッカ〉譲受")) {
                    obtainRelic(context, state, "dl_wpn_myurakka")
                    state.appendNpc("ウルシュマ", "リイネス郊外の元冒険者", "🐉", "#FBBF24", "「見事な覚悟と財力だ。アレクサンドラの愛槍〈ミュラッカ〉、お前たちに託そう！」")
                }
                onUiUpdated()
            }
            "dl_elyabibi_onsen" -> {
                val cost = 50 * party.size.coerceAtLeast(1)
                ScenarioPartyHelper.payPartyGold(context, cost, "エルヤビビ火山温泉入浴")
                adjustPartyFatigue(state, party, delta = -5)
                for ((cid, st) in state.pcStatuses.entries.toList()) {
                    state.pcStatuses[cid] = st.copy(currentHp = st.maxHp, currentMp = st.maxMp)
                }
                if (state.count("dl_purpose", 0) == 1 && !state.flag("dl_homecoming_done")) {
                    state.setFlag("dl_homecoming_done")
                    state.addCount("dl_stars", 2)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 1500, 400, 15, "冒険の目的①『帰郷（エルヤビビ帰還）』達成")
                    state.appendSystem("🎉 冒険の目的①『帰郷』達成！故郷エルヤビビの人々と再会し、★+2・経験点+400・祝儀1,500Gを獲得しました！", "目的達成")
                } else {
                    state.appendSystem("♨ エルヤビビの秘湯で心身ともにリフレッシュし、全員の疲労度が 0（完治）・HP/MPが全回復しました！", "火山温泉")
                }
                advanceHalfDay(context, state, 1)
                onUiUpdated()
            }
            "dl_leura_coffin" -> {
                obtainRelic(context, state, "dl_rel_tyutal_coffin")
                state.appendGm("ツィオネイの末裔レウラから、タウトゥミが命懸けで護った古代遺産〈テュータルの棺〉を託された！", "⚙ テュータルの棺")
                onUiUpdated()
            }
            "dl_deliver_vilma" -> {
                state.setFlag("dl_vilma_delivered")
                state.addCount("dl_stars", 2)
                val isPurpose4 = state.count("dl_purpose", 0) == 4
                ScenarioPartyHelper.awardPartyGoldAndExp(context, if (isPurpose4) 4000 else 1500, 500, 20, "少女ヴィルマ・リオッサ救出帰還")
                state.appendNpc("ヴィルマ・リオッサ", "救出された少女", "👧", "#34D399", "「ありがとう、冒険者のお兄さんお姉さん！白竜ちゃんもきっと喜んでるよ！」")
                onUiUpdated()
            }
            "dl_report_totoru" -> {
                state.setFlag("dl_totoru_rewarded")
                val cnt = unlockedRelicSet(state).size
                val dice = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                val totalGold = dice * 5000
                val perPc = totalGold / party.size.coerceAtLeast(1)
                val honor = if (cnt >= 20) 30 else 15
                ScenarioPartyHelper.awardPartyGoldAndExp(context, perPc, 600, honor, "学者トトルへの守人遺品(${cnt}種)研究報告")
                val titleNote = if (cnt >= 20) "\n🏅 全20種完全収集達成！名誉称号『守人研究の第一人者』（名誉点+30）を獲得しました！" else ""
                state.appendNpc("トトル", "ボスンハムンの守人遺品研究者（タビット）", "📚", "#38BDF8", "「なんという歴史的発見ですか！5人の守人たちの記憶が一つの線に繋がりました！研究報酬 ${totalGold}G（2d=[${dice}]×5,000G）をお受け取りください！」")
                state.appendSystem("💰 各PCに +${perPc}G ／ 経験点 +600点 ／ 名誉点 +${honor}点 を配布しました！${titleNote}", "研究報告完了")
                onUiUpdated()
            }
            "dl_oksushilda_operation" -> {
                // DL固有システム：イベント戦闘（戦力HP制シミュレーション）＋指揮官決戦！
                val relicBonus = unlockedRelicSet(state).size / 3
                val roll = Random.nextInt(1, 7) + Random.nextInt(1, 7) + al + relicBonus
                state.appendGm(
                    "📯 【イベント戦闘：オクスシルダ防衛戦線】\n" +
                        "守人部隊長イリーチナの号令のもと、城壁へ押し寄せる魔神軍団と激突！（部隊戦力ロール: 2d+AL${al}+遺品支援${relicBonus} = 【${roll}】）\n" +
                        "味方戦線が敵前衛を押し返し、敵陣中央の指揮官魔神を引きずり出した！",
                    "⚔ イベント戦闘突破"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "dl_btl_oksushilda_op",
                        title = "オクスシルダ魔神殲滅作戦・敵指揮官戦",
                        monsters = listOf("mon_魔神_lv10_マハティガ" to 1, "mon_魔神_lv9_シャバライ" to 1),
                        leaderSwordShards = 8
                    )
                )
            }
            "dl_final_assault" -> {
                val relicCnt = unlockedRelicSet(state).size
                state.appendNpc(
                    "イリーチナ＆5人の追憶の守人たち", "北西防衛軍＆追憶の守人", "🔥", "#F59E0B",
                    "「集めた遺品（${relicCnt}/20個）が共鳴し、アレクサンドラ、カティア、ザイ、タウトゥミ、ナナリィの5人全員の追憶が戦場を照らす！行くぞ、〈奈落の大侵蝕〉の核たる上位魔神エゼルヴを討ち滅ぼせ！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "dl_btl_final_eclipse",
                        title = "中央域10【大侵蝕迎撃戦】・(剣)エゼルヴ＆シャバライ決戦",
                        monsters = listOf("mon_魔神_lv11_エゼルヴ" to 1, "mon_魔神_lv9_シャバライ" to 2),
                        leaderSwordShards = 11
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
        val party = ScenarioPartyHelper.loadActiveParty(context)
        if (!victory) {
            state.appendSystem("💠 アレクサンドラの遺品〈ラピスラズリのお守り〉の拡張能力『奈落の扉』が発動！魔域から安全に緊急脱出し、最寄り拠点へ帰還しました。", "奈落の扉・緊急脱出")
            return
        }

        when {
            battleId == "dl_btl_intro_movkira" -> {
                state.setFlag("dl_intro_boss_won")
                state.addCount("dl_stars", 1)
                ScenarioPartyHelper.grantItem(context, "dl_itm_nomari_fatigue", "ノマリの疲労回復薬", "potion", "薬草・薬品", 100, 3)
                state.appendSystem("🏆 中央域1【王都からの脱出】勝利！到達度 ★+1 と〈ノマリの疲労回復薬〉×3を獲得しました！", "導入戦勝利")
            }
            battleId.startsWith("dl_btl_lord_") -> {
                val areaId = battleId.removePrefix("dl_btl_lord_")
                val def = AREA_DEFS[areaId] ?: return
                state.setFlag("dl_lord_${areaId}")
                val total = state.addCount("dl_stars", def.lordStars)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "貴重品", 200, def.lordShards)
                state.appendSystem("🏆 ${def.lordTitle} を撃破！〈剣のかけら〉×${def.lordShards} と到達度 ★+${def.lordStars}（計★${total}）を獲得しました！", "エリアの主討伐")
            }
            battleId.startsWith("dl_btl_central_") -> {
                val areaId = battleId.removePrefix("dl_btl_central_")
                val def = AREA_DEFS[areaId] ?: return
                state.setFlag("dl_central_${areaId}")
                state.clearedRooms.add(areaId)
                val total = state.addCount("dl_stars", 2)
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_fragment", "奈落のかけら", "gear", "貴重品", 1200, 1)
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "魔晶石・強化品", 200, 3)
                if (areaId == "DL5" && state.count("dl_purpose", 0) == 5 && !state.flag("dl_revenge_done")) {
                    state.setFlag("dl_revenge_done")
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 3000, 600, 20, "冒険の目的⑤『仇討ち（“暗き底の主”討伐）』達成")
                    state.appendSystem("🔥 宿敵『“暗き底の主”』を討ち果たし、冒険の目的⑤『仇討ち』を達成しました！（各PC +3,000G / +600EXP / 名誉+20）", "宿敵討伐")
                }
                state.appendSystem("🕳 『${def.centralDomainTitle}』の〈奈落の核〉を破壊し魔域を消滅させました！（★+2［計★${total}］／アビスシャード×3獲得）", "魔域消滅")
            }
            battleId.startsWith("dl_btl_threat_") -> {
                val areaId = battleId.removePrefix("dl_btl_threat_")
                state.setFlag("dl_threat_${areaId}")
                val total = state.addCount("dl_stars", 3)
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "貴重品", 200, 10)
                state.appendSystem("💀 新たなる脅威の上位魔神を撃破！到達度 ★+3（計★${total}）と〈剣のかけら〉×10を獲得しました！", "上位魔神撃破")
            }
            battleId == "dl_btl_urshuma_cockatrice" -> {
                obtainRelic(context, state, "dl_wpn_myurakka")
                state.appendNpc("ウルシュマ", "リイネス郊外の元冒険者", "🐉", "#34D399", "「見事な戦いぶりだ！アレクサンドラが振るった魔槍〈ミュラッカ〉、今度こそ真の後継者に渡せる！」")
            }
            battleId == "dl_btl_oksushilda_op" -> {
                state.setFlag("dl_oksushilda_op_cleared")
                state.addCount("dl_stars", 3)
                val isMerc = state.count("dl_purpose", 0) == 3
                val extraPerPc = if (isMerc) (20000 / party.size.coerceAtLeast(1)) else 2500
                ScenarioPartyHelper.awardPartyGoldAndExp(context, extraPerPc, 800, 25, "オクスシルダ魔神殲滅作戦・防衛勝利")
                state.appendNpc("イリーチナ", "オクスシルダ“壁の守人”部隊長", "🏰", "#34D399", "「勝ったぞ、オクスシルダの城壁は護り抜かれた！あとは〈奈落の大侵蝕〉の中心核を叩くのみだ！」")
            }
            battleId == "dl_btl_final_eclipse" -> {
                state.isCompleted = true
                val relicCnt = unlockedRelicSet(state).size
                val fallen = state.flag("dl_oksushilda_fallen")
                val rewardG = 8000 + relicCnt * 300
                val rewardExp = 2000 + relicCnt * 50
                val rewardHonor = 50 + relicCnt * 2
                ScenarioPartyHelper.awardPartyGoldAndExp(context, rewardG, rewardExp, rewardHonor, "『デモンズライン ―追憶の守人―』大侵蝕迎撃戦完全勝利")
                val epilogue = if (!fallen && relicCnt >= 15) {
                    "【最高結末：追憶を継ぐ新たな守人】\n要塞オクスシルダも全8都市の鉄路も護り抜かれ、5人の守人たちの追憶は安らかな光となって北西の空へ還っていった。再開通したデモンズラインの汽笛が、英雄となった君たちの名を讃えて響き渡る！"
                } else {
                    "【結末：大侵蝕の終焉と復興の汽笛】\n激しい戦いの末に上位魔神エゼルヴは倒れ、コルガナ北西部を覆っていた〈奈落の大侵蝕〉はついに終息した。傷ついた街と鉄路に、確かな復興の朝が訪れる！"
                }
                state.appendGm(epilogue, "🏆 キャンペーン完結！")
                state.appendSystem("🏆 『デモンズライン ―追憶の守人―』クリア！\n各PCに 報酬 +${rewardG}G ／ 経験点 +${rewardExp}点 ／ 名誉点 +${rewardHonor}点 を配布しました！（5人の守人フェローと遺品は今後も自由に使用できます）", "完全制覇")
            }
        }
    }
}
