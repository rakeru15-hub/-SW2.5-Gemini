package com.example.sw25floating.world

import android.content.Context
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldNpc
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.scenario.ActionCheckSpec
import com.example.sw25floating.scenario.ActionCheckResult
import com.example.sw25floating.scenario.BattleMasteryArenaEngine
import com.example.sw25floating.scenario.CheckExecutionMode
import com.example.sw25floating.scenario.CheckSkillKind
import com.example.sw25floating.scenario.ScenarioChoiceOption
import com.example.sw25floating.scenario.ScenarioRuntimeState
import com.example.sw25floating.scenario.ScenarioSaveRepository
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

/**
 * 重要NPC・地域人物の「状況別会話可否判定」＆「情報充足度分岐つき性格・立場・特性対話エンジン」（v15）
 *
 * 1. 冒険者の状況（名誉点・コネクション・仲介人脈・冒険者Lv・所持金・パーティ種族/技能/信仰・時間帯・季節月・シナリオ進行）から、
 *    「いま直接会話できる相手か」を厳密に判定：
 *    - 王・王妃・女王・皇帝・大魔導公・公王・高官などの謁見制限（衛兵・侍従官による門前取次ぎ応対）
 *    - ダークドワーフ等の他種族と顔を合わせることを嫌う種族気質（鉄扉閉鎖／同族・ドワーフへの小窓応対／信頼後の炉前招き入れ）
 *    - 敵対勢力・蛮族王・犯罪組織幹部・殺人鬼（安易な日常会話を排除し、手配・警戒ブリーフィングへ切替）
 *    - 裏社会・暗殺者・会員制サロン（夜間再訪・スカウト技能・所持金条件）
 *    - 特殊状態（氷棺封印・地下霊廟の故人・仮死休眠期間・遺跡最深部単身探索・非言語幻獣グリフォン等）
 *
 * 2. 違和感の完全排除（情報充足度による2系統の会話生成処理切替）：
 *    - [ProfileSufficiency.SUFFICIENT_VERIFIED]（十分な性格・立場・口調設定がある重要NPC）：
 *      検証済みの一人称・語調・仕草・立場別の視点・パーティ編成への反応・複数話題ローテーションを展開。
 *    - [ProfileSufficiency.INSUFFICIENT_GROUNDED]（記述が簡潔な街NPC・複数人組・窓口・正体不明人物）：
 *      根拠のない一人称・口癖・性格の捏造を行わず、GM三人称情景描写と役職に即した控えめな実務応答で統一。
 */
object NpcConversationEngine {

    enum class ConnectionTier(val label: String, val rank: Int) {
        NONE("面識なし", 0),
        ACQUAINTANCE("顔見知り", 1),
        FRIEND("友人", 2),
        CLOSE_FRIEND("貴重な友人", 3)
    }

    enum class NpcAccessStatus(
        val isConversable: Boolean,
        val defaultBadgeText: String,
        val badgeBgHex: String,
        val badgeFgHex: String
    ) {
        CONVERSABLE_DIRECT(true, "🟢 会話可能", "#064E3B", "#A7F3D0"),
        CONVERSABLE_INDIRECT(true, "🪟 条件付応対", "#1E3A5F", "#BAE6FD"),
        BLOCKED_ROYAL_AUDIENCE(false, "🔒 謁見制限", "#3B2506", "#FDE68A"),
        BLOCKED_RECLUSIVE_RACE(false, "🚪 面会拒絶（気質）", "#2E1065", "#DDD6FE"),
        BLOCKED_VIP_WEALTH(false, "💎 会員・財力制限", "#3B2506", "#FCD34D"),
        BLOCKED_UNDERWORLD_TIME(false, "🌑 裏社会・警戒中", "#1E293B", "#CBD5E1"),
        BLOCKED_HOSTILE_FACTION(false, "🚫 敵対・通常会話不可", "#4C0519", "#FECDD3"),
        BLOCKED_SPECIAL_STATE(false, "❄️ 直接対話不可", "#172554", "#BFDBFE")
    }

    enum class ProfileSufficiency(
        val badgeLabel: String,
        val badgeBgHex: String,
        val badgeFgHex: String
    ) {
        SUFFICIENT_VERIFIED("🎭 個別性格・立場対話", "#1E1B4B", "#C7D2FE"),
        INSUFFICIENT_GROUNDED("📖 記録準拠・実務応対", "#0F172A", "#CBD5E1")
    }

    enum class RoleArchetype {
        MONARCH_SOVEREIGN,   // 国王・女王・皇帝・大魔導公・女公王
        NOBLE_STATESMAN,     // 領主・総裁・元老・代議員・評議長・侍従長・補佐官
        KNIGHT_COMMANDER,    // 騎士団長・将軍・提督・衛士隊長・壁の守人
        GUILD_LEADER,        // 冒険者ギルド長・受付嬢・案内人・起こし屋
        SCHOLAR_ARCHMAGE,    // 学長・教授・研究家・図書館長・魔術高官
        CLERIC_ORACLE,       // 大司祭・神官長・巫女・占術師・救護神官
        ARTISAN_SMITH,       // 鍛冶師・魔動技師・呪刻師・工房主
        MERCHANT_ENTERTAINER,// 商会長・店主・料理長・カジノ主・歌姫・舞台スター
        MARTIAL_ARENA,       // 流派師範・開祖・決闘士・プログラップラー
        UNDERWORLD_BROKER,   // 情報屋・裏顔役・暗殺請負・密偵
        NON_HUMAN_MYTHIC,    // 黄金竜・ゴールデングリフォン・上位妖精
        CITIZEN_YOUTH        // 学生・市民・少年少女・協力者
    }

    data class PartySituationSnapshot(
        val party: List<CharacterSheet>,
        val leaderName: String,
        val maxLevel: Int,
        val avgLevel: Double,
        val maxTotalHonor: Int,
        val maxUnspentHonor: Int,
        val totalGold: Int,
        val calendar: RaxiaCalendarState,
        val isNight: Boolean,
        val currentRegionId: String,
        val partyRaces: Set<String>,
        val maxSkills: Map<String, Int>,
        val partyDeities: Set<String>,
        val enrolledSchoolIds: Set<String>,
        val enrolledSchoolNames: Set<String>,
        val directConnectionTier: ConnectionTier,
        val directConnectionHolder: String,
        val localIntermediaryNames: List<String>,
        val completedScenarios: Set<String>,
        val startedScenarios: Set<String>,
        val arenaFriendshipStages: Map<String, Int>,
        val arenaTotalGlory: Int
    ) {
        fun hasRace(keyword: String): Boolean = partyRaces.any { it.contains(keyword) }
        fun skill(key: String): Int = maxSkills[key] ?: 0
        fun highestMagicLevel(): Int = listOf("lvSor", "lvCon", "lvPri", "lvFai", "lvMag", "lvDru", "lvDem").maxOf { skill(it) }
        fun highestVanguardLevel(): Int = listOf("lvFig", "lvGra", "lvFen", "lvBdn").maxOf { skill(it) }
        fun hasLawfulOrderPriest(): Boolean =
            skill("lvPri") > 0 && partyDeities.any { d ->
                listOf("ライフォス", "ティダン", "キルヒア", "ミリッツァ", "ダルクレム").any { d.contains(it) }
            }
    }

    data class NpcAccessEvaluation(
        val status: NpcAccessStatus,
        val sufficiency: ProfileSufficiency,
        val archetype: RoleArchetype,
        val badgeLabel: String,
        val statusSummary: String,
        val actionButtonTitle: String,
        val actionButtonSubtitle: String,
        val buttonBgHex: String,
        val buttonPressedHex: String,
        val buttonBorderHex: String,
        val gatekeeperName: String = "",
        val gatekeeperTitle: String = "",
        val gatekeeperSpeech: String = "",
        val gatekeeperNarration: String = "",
        val unlockConditionHint: String = "",
        val canUnlockByWaitingNight: Boolean = false,
        val canUnlockByStreetCheck: Boolean = false,
        val immediateHonorUnlockCost: Int? = null
    )

    private data class VoiceSpec(
        val firstPerson: String,
        val secondPerson: String,
        val styleKey: String, // "royal_noble" | "royal_warm" | "veteran_stern" | "artisan_gruff" | "dark_dwarf" | "scholar_calm" | "cheerful_youth" | "gentle_polite" | "cool_shadow" | "shrewd_broker" | "maid_sharp" | "meria_camellia" | "griffon_beast" | "elder_dragon" | "hostile_drake" | "stage_hero" | "stage_heel_kind" | "runefolk_precise"
        val gestureHint: String = "",
        val customGreeting: String = "",
        val customPhilosophy: List<String> = emptyList()
    )

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    fun resolveScenarioTitle(scenarioId: String): String = when (scenarioId) {
        ScenarioSaveRepository.SCENARIO_1_ID -> "魔剣の迷宮〈欠片喰らい〉の冒険"
        ScenarioSaveRepository.SCENARIO_2_ID -> "夜の目を追え（違法魔香草捜査）"
        ScenarioSaveRepository.VICE_CITY_SCENARIO_ID -> "ヴァイスシティ ―悪徳都市の7日間―"
        ScenarioSaveRepository.KINGSFALL_S1_ID -> "ラブソングの行方（キングスフォール①）"
        ScenarioSaveRepository.KINGSFALL_S2_ID -> "地下鉄遺跡の冒険（キングスフォール②）"
        ScenarioSaveRepository.DEMONS_LINE_SCENARIO_ID -> "デモンズライン ―北壁と追憶の守人―"
        ScenarioSaveRepository.CYREKODE_S1_ID -> "星降る夜のガザトオリコ（サイレックオード①）"
        ScenarioSaveRepository.CYREKODE_S2_ID -> "大空を翔けろ！（サイレックオード②）"
        ScenarioSaveRepository.CYREKODE_S3_ID -> "星座の町シナリオソース集（短編4篇）"
        ScenarioSaveRepository.YUSHIZ_S1_ID, "yushiz_scenario_1" -> "知られざる天地使いの野望（ユーシズ①）"
        ScenarioSaveRepository.YUSHIZ_S2_ID, "yushiz_scenario_2" -> "自由の名の下に（ユーシズ②）"
        ScenarioSaveRepository.YUSHIZ_S3_ID -> "魔導の学府シナリオソース集（短編4篇）"
        ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID -> "グリフォンロード ―黄金のキャラバン―"
        BattleMasteryArenaEngine.SCENARIO_ID -> "アルフレイムの闘技場（公式興行）"
        ScenarioSaveRepository.BURLIGHT_MAKAJAHAT_DARKNESS_ID -> "マカジャハットの闇（ブルライト博物誌）"
        else -> scenarioId
    }

    // =========================================================================
    // 1. パーティ状況スナップショットの構築
    // =========================================================================
    fun capturePartySituation(
        ctx: Context,
        db: Sw25Database,
        npc: WorldNpc,
        party: List<CharacterSheet>,
        regionalNpcs: List<WorldNpc>? = null
    ): PartySituationSnapshot {
        val cal = RaxiaWorldRepository.loadCalendar(ctx)
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        val maxLv = party.maxOfOrNull { it.adventurerLevel() } ?: 0
        val avgLv = if (party.isEmpty()) 0.0 else party.map { it.adventurerLevel() }.average()
        val maxHon = party.maxOfOrNull { it.honor } ?: 0
        val maxRemHon = party.maxOfOrNull { it.remainingHonorPoints() } ?: 0
        val totalG = party.sumOf { pc -> val g: Int = pc.money; g }
        val races = party.map { it.race.trim() }.filter { it.isNotBlank() }.toSet()
        val deities = party.map { it.faith.trim() }.filter { it.isNotBlank() }.toSet()

        val skillKeys = listOf(
            "lvFig", "lvGra", "lvFen", "lvSho", "lvSor", "lvCon", "lvPri", "lvFai",
            "lvMag", "lvDru", "lvDem", "lvSco", "lvRan", "lvSag", "lvEnh", "lvBar",
            "lvRid", "lvAlc", "lvWar", "lvGeo", "lvBdn"
        )
        val maxSkills = skillKeys.associateWith { k -> party.maxOfOrNull { it.skillLevel(k) } ?: 0 }

        val allSchools = try { MartialSchoolCatalog.loadAllSchools(db) } catch (_: Exception) { emptyList() }
        val schoolIds = mutableSetOf<String>()
        val schoolNames = mutableSetOf<String>()
        for (pc in party) {
            for (sc in allSchools) {
                if (MartialSchoolCatalog.isEnrolledInSchool(pc, sc)) {
                    schoolIds.add(sc.id)
                    schoolNames.add(sc.name)
                }
            }
        }

        // 対象NPCとの直接コネクション段階
        var bestTier = ConnectionTier.NONE
        var holderName = ""
        val prefix = "コネクション：${npc.name}"
        for (pc in party) {
            val hit = pc.honorItems.firstOrNull { it.name.startsWith(prefix) } ?: continue
            val t = when {
                hit.name.contains("貴重な友人") -> ConnectionTier.CLOSE_FRIEND
                hit.name.contains("友人") -> ConnectionTier.FRIEND
                else -> ConnectionTier.ACQUAINTANCE
            }
            if (t.rank > bestTier.rank) {
                bestTier = t
                holderName = pc.characterName
            }
        }

        // 同地域・同地方の他NPCとの仲介人脈（側近・騎士団長・ギルド長などからの紹介状効果）
        val sameAreaNpcs = regionalNpcs ?: db.loadWorldNpcs(macroRegionId = npc.macroRegionId)
        val intermediaries = mutableListOf<String>()
        for (other in sameAreaNpcs) {
            if (other.id == npc.id) continue
            val sameCity = other.regionId == npc.regionId
            val highMacroVip = other.macroRegionId == npc.macroRegionId && (other.honorAcquaintance ?: 0) >= 25
            if (!sameCity && !highMacroVip) continue
            val pfx = "コネクション：${other.name}"
            if (party.any { pc -> pc.honorItems.any { h -> h.name.startsWith(pfx) } }) {
                intermediaries.add(other.name)
            }
        }

        // シナリオ進行・クリア状況
        val knownScenarios = listOf(
            ScenarioSaveRepository.SCENARIO_1_ID,
            ScenarioSaveRepository.SCENARIO_2_ID,
            ScenarioSaveRepository.VICE_CITY_SCENARIO_ID,
            ScenarioSaveRepository.KINGSFALL_S1_ID,
            ScenarioSaveRepository.KINGSFALL_S2_ID,
            ScenarioSaveRepository.DEMONS_LINE_SCENARIO_ID,
            ScenarioSaveRepository.CYREKODE_S1_ID,
            ScenarioSaveRepository.CYREKODE_S2_ID,
            ScenarioSaveRepository.CYREKODE_S3_ID,
            ScenarioSaveRepository.YUSHIZ_S1_ID,
            ScenarioSaveRepository.YUSHIZ_S2_ID,
            ScenarioSaveRepository.YUSHIZ_S3_ID,
            ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID,
            BattleMasteryArenaEngine.SCENARIO_ID
        )
        val completed = mutableSetOf<String>()
        val started = mutableSetOf<String>()
        for (sid in knownScenarios) {
            if (ScenarioSaveRepository.hasSavedProgress(ctx, sid)) {
                started.add(sid)
                val st = ScenarioSaveRepository.loadState(ctx, sid)
                if (st.isCompleted) completed.add(sid)
            }
        }

        val arenaStages = mutableMapOf<String, Int>()
        var arenaGlory = 0
        if (ScenarioSaveRepository.hasSavedProgress(ctx, BattleMasteryArenaEngine.SCENARIO_ID)) {
            val ast = ScenarioSaveRepository.loadState(ctx, BattleMasteryArenaEngine.SCENARIO_ID)
            for (k in listOf("inzol", "dog", "neja", "rachel")) {
                arenaStages[k] = ast.count("arena_npc_stage_$k", 0)
            }
            arenaGlory = ast.count("arena_total_glory", 0)
        }

        return PartySituationSnapshot(
            party = party,
            leaderName = party.firstOrNull()?.characterName?.ifBlank { "冒険者" } ?: "冒険者",
            maxLevel = maxLv,
            avgLevel = avgLv,
            maxTotalHonor = maxHon,
            maxUnspentHonor = maxRemHon,
            totalGold = totalG,
            calendar = cal,
            isNight = cal.hour >= 18 || cal.hour < 6,
            currentRegionId = curRegId,
            partyRaces = races,
            maxSkills = maxSkills,
            partyDeities = deities,
            enrolledSchoolIds = schoolIds,
            enrolledSchoolNames = schoolNames,
            directConnectionTier = bestTier,
            directConnectionHolder = holderName,
            localIntermediaryNames = intermediaries.distinct(),
            completedScenarios = completed,
            startedScenarios = started,
            arenaFriendshipStages = arenaStages,
            arenaTotalGlory = arenaGlory
        )
    }

    // =========================================================================
    // 2. 役職アーキタイプ ＆ 情報充足度（十分情報 vs 情報不足）の判定
    // =========================================================================
    fun classifyArchetype(npc: WorldNpc): RoleArchetype {
        val rt = npc.roleTitle
        val ep = npc.epithet
        val rc = npc.race
        if (npc.id in setOf("npc_gr_bwana_pesa", "npc_gr_zendorifaen", "npc_dl_skadi") ||
            rc.contains("ドラゴン") || rc.contains("幻獣") || rc.contains("妖精")
        ) {
            return RoleArchetype.NON_HUMAN_MYTHIC
        }
        return when {
            npc.id in SUPREME_MONARCH_IDS ||
                rt.contains("国王") || rt.contains("女王") || rt.contains("王妃") || rt.contains("王后") ||
                rt.contains("皇妃") || rt.contains("公妃") || rt.contains("皇帝") ||
                rt.contains("女公王") || rt.contains("大公") || rt.contains("魔導公国君主") ->
                RoleArchetype.MONARCH_SOVEREIGN
            rt.contains("総裁") || rt.contains("議長") || rt.contains("評議長") ||
                rt.contains("元老") || rt.contains("代議員") || rt.contains("領主") ||
                rt.contains("伯爵") || rt.contains("当主") || rt.contains("公爵") ||
                rt.contains("侍従長") || rt.contains("補佐官") || rt.contains("出納長") ||
                rt.contains("最高裁判官") || rt.contains("弁護人") ->
                RoleArchetype.NOBLE_STATESMAN
            rt.contains("騎士") || rt.contains("将軍") || rt.contains("司令官") ||
                rt.contains("提督") || rt.contains("衛士") || rt.contains("衛兵") ||
                rt.contains("壁の守人") || rt.contains("消防隊") || rt.contains("自警団") ->
                RoleArchetype.KNIGHT_COMMANDER
            rt.contains("流派") || rt.contains("師範") || rt.contains("開祖") ||
                rt.contains("道場") || rt.contains("教官") || rt.contains("決闘士") ||
                rt.contains("グラップリング") || ep.contains("戦舞士") ->
                RoleArchetype.MARTIAL_ARENA
            rt.contains("学長") || rt.contains("理事長") || rt.contains("教授") ||
                rt.contains("講師") || rt.contains("研究") || rt.contains("学者") ||
                rt.contains("図書館") || rt.contains("司書") || rt.contains("資料館") ||
                rt.contains("魔術院") || rt.contains("魔術師ギルド") ->
                RoleArchetype.SCHOLAR_ARCHMAGE
            rt.contains("大司祭") || rt.contains("神官") || rt.contains("司祭") ||
                rt.contains("巫女") || rt.contains("語り部") || rt.contains("占") ||
                rt.contains("治癒師") ->
                RoleArchetype.CLERIC_ORACLE
            rt.contains("鍛冶") || rt.contains("名匠") || rt.contains("工匠") ||
                rt.contains("工房") || rt.contains("技師") || rt.contains("呪刻") ||
                rt.contains("細工") || rt.contains("職人") || rt.contains("彫刻") ||
                rt.contains("発明") ->
                RoleArchetype.ARTISAN_SMITH
            rt.contains("情報屋") || rt.contains("暗殺") || rt.contains("復讐") ||
                rt.contains("暗躍") || rt.contains("奴隷商") || rt.contains("聖銀同盟") ||
                rt.contains("顔役") || rt.contains("密偵") || rt.contains("刑吏館") ||
                rt.contains("遺品回収") ->
                RoleArchetype.UNDERWORLD_BROKER
            rt.contains("ギルド") || rt.contains("支部長") || rt.contains("受付") ||
                rt.contains("案内人") || rt.contains("ガイド") || rt.contains("起こし屋") ||
                rt.contains("長老") ->
                RoleArchetype.GUILD_LEADER
            rt.contains("商会") || rt.contains("商人") || rt.contains("店主") ||
                rt.contains("女将") || rt.contains("女主人") || rt.contains("カジノ") ||
                rt.contains("料理") || rt.contains("シェフ") || rt.contains("劇場") ||
                rt.contains("歌姫") || rt.contains("踊り子") || rt.contains("モデル") ||
                rt.contains("編集長") || rt.contains("船長") || rt.contains("機関士") ||
                rt.contains("牧場主") ->
                RoleArchetype.MERCHANT_ENTERTAINER
            else -> RoleArchetype.CITIZEN_YOUTH
        }
    }

    private fun isMultiOrDeskEntry(npc: WorldNpc): Boolean =
        npc.name.contains("／") || npc.name.contains("＆") ||
            npc.name.contains("窓口") || npc.roleTitle.contains("総合窓口")

    /**
     * 違和感排除のための情報充足度判定：
     * - 個別キュレーション登録済み、または明確な性格記述＋単一人物＋十分な背景文量（48文字以上）がある場合は SUFFICIENT_VERIFIED
     * - 短い名鑑データ・複数人組・窓口・正体不明（種族「？」かつ個別定義なし）は INSUFFICIENT_GROUNDED に切り替え、
     *   根拠のない口調や一人称の創作を行わない
     */
    fun evaluateProfileSufficiency(npc: WorldNpc): ProfileSufficiency {
        if (CURATED_VOICES.containsKey(npc.id)) {
            return ProfileSufficiency.SUFFICIENT_VERIFIED
        }
        if (isMultiOrDeskEntry(npc)) {
            return ProfileSufficiency.INSUFFICIENT_GROUNDED
        }
        if (npc.race.contains("？")) {
            return ProfileSufficiency.INSUFFICIENT_GROUNDED
        }
        val combined = "${npc.alignment} ${npc.epithet} ${npc.description}"
        val verifiedPersonalityKeywords = listOf(
            "気さく", "温厚", "豪快", "豪胆", "豪放", "厳格", "高潔", "冷徹", "冷静", "沈着",
            "老獪", "寡黙", "実直", "快活", "明朗", "朗らか", "熱血", "誠実", "献身的", "心配性",
            "お転婆", "活発", "毒舌", "紳士的", "マイペース", "いたずら好き", "面倒見", "慈愛",
            "慈母", "求道者", "武骨", "抜け目ない", "義理堅い", "妖艶", "高雅", "聡明", "純真"
        )
        val hasExplicitPersonality = npc.alignment !in setOf("friendly", "neutral", "hostile", "善", "中立", "混沌") ||
            verifiedPersonalityKeywords.any { combined.contains(it) }
        val hasDemographicClarity = npc.gender in setOf("男", "女", "雄", "雌") && npc.roleTitle.isNotBlank()
        return if (hasExplicitPersonality && hasDemographicClarity && npc.description.length >= 48) {
            ProfileSufficiency.SUFFICIENT_VERIFIED
        } else {
            ProfileSufficiency.INSUFFICIENT_GROUNDED
        }
    }

    // =========================================================================
    // 3. 冒険者の状況に基づく「今会話できる対象か」の厳密判定
    // =========================================================================
    private val SUPREME_MONARCH_IDS = setOf(
        "npc_donon_iv", "npc_weiss_harves", "npc_cedric_montand", "npc_yekyura",
        "npc_tajiwar_baldedard", "npc_lidiya_algeeva", "npc_lennard_highrizer",
        "npc_erwin_kudlicka", "npc_falfa_fresia", "npc_chenakka",
        "npc_vanderken_magnus", "npc_grz_joel_ii"
    )

    private val HIGH_COURT_VIP_IDS = setOf(
        "npc_heisbert_slingel", "npc_ameed_tuban", "npc_matyas_hipsthal",
        "npc_miniel", "npc_nadinejeme_guinumere", "npc_albrecht_ashenshield",
        "npc_gavril_azarov", "npc_hadolka_gadgaris", "npc_gyorn_drexler",
        "npc_joos_vanheiren", "npc_ysz_emery_garnt", "npc_ysz_alphas_rota",
        "npc_kf_alice_alicedale", "npc_kf_friedrich_strasford", "npc_kf_vivica_farg",
        "npc_circe_lancaster", "npc_cyk_gilles", "npc_cyk_henrika", "npc_grz_lena"
    )

    private val COVERT_UNDERWORLD_IDS = setOf(
        "npc_cyk_kutia", "npc_cyk_sturul", "npc_cyk_randel",
        "npc_grz_garun", "npc_vc_uld", "npc_vc_ionis", "npc_gr_artia",
        "npc_bl_gaston", "npc_bl_chandra"
    )

    private val GUARDIAN_SPIRIT_FELLOW_IDS = setOf(
        "npc_dl_alexandra", "npc_dl_katia", "npc_dl_nanaly", "npc_dl_tautumi", "npc_dl_zai"
    )

    fun evaluateAccess(
        ctx: Context,
        db: Sw25Database,
        npc: WorldNpc,
        party: List<CharacterSheet>,
        regionalNpcs: List<WorldNpc>? = null
    ): NpcAccessEvaluation {
        val snap = capturePartySituation(ctx, db, npc, party, regionalNpcs)
        val sufficiency = evaluateProfileSufficiency(npc)
        val archetype = classifyArchetype(npc)
        val tier = snap.directConnectionTier
        val extObj = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
        val hasScenario = extObj.optString("scenario_trigger_id", "").isNotBlank()

        // ---------------------------------------------------------------------
        // A. 物理的・物語的な特殊状態（氷棺・故人霊廟・行方不明・憑依中・仮死休眠・古竜威圧等）
        // ---------------------------------------------------------------------
        when (npc.id) {
            "npc_ysz_banjo_krobios" -> {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🕯 地下霊廟の英霊",
                    statusSummary = "故人（魔法学園『七色のマナ』地下霊廟に眠る伝説の卒業生のため直接会話は不可・墓前参拝のみ）",
                    actionButtonTitle = "🕯 バンジョウの地下霊廟を参拝する",
                    actionButtonSubtitle = "『大無頼』の碑文と学園に遺された伝承を確認",
                    buttonBgHex = "#1E293B",
                    buttonPressedHex = "#0F172A",
                    buttonBorderHex = "#94A3B8",
                    gatekeeperNarration = "魔法学園『七色のマナ』地下霊廟――静謐な魔力灯の下に、かつて学園に自由闊達な気風を刻んだ英雄“大無頼”バンジョウ・クロビオスの石棺が安置されています。生者と言葉を交わすことはできませんが、碑前に立つと彼を慕う学徒たちの献花が供えられていました。",
                    unlockConditionHint = "故人のため直接会話はできません（公式フェロー『ジャック・ガーソン』やシナリオ『自由の名の下に』でその遺志に触れられます）。"
                )
            }
            "npc_gr_mauer" -> {
                val grDone = ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID in snap.completedScenarios
                if (!grDone) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "❄️ 氷棺封印中",
                        statusSummary = "現在対話不可: 「月無き夜の儀式」の進行を止めるため氷の棺に封じられ眠りについている",
                        actionButtonTitle = "❄️ 氷の棺に眠るマウアーの様子を見る",
                        actionButtonSubtitle = "〈時の卵〉による救出（グリフォンロード完走）まで会話不可",
                        buttonBgHex = "#172554",
                        buttonPressedHex = "#1E3A8A",
                        buttonBorderHex = "#93C5FD",
                        gatekeeperNarration = "故郷マカブの冷たい氷の棺の中で、妹マウアーは静かに目を閉じて眠っています。血の契りの浸食を食い止める氷壁越しには、どんな呼びかけもまだ届きません。",
                        unlockConditionHint = "キャンペーン『グリフォンロード ―黄金のキャラバン―』を完走し〈時の卵〉で血の契りを解除すると再会対話が可能になります。"
                    )
                }
            }
            "npc_gr_hiana" -> {
                val grDone = ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID in snap.completedScenarios
                if (!grDone && tier == ConnectionTier.NONE) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "⚠️ 大聖堂面会謝絶",
                        statusSummary = "現在面会不可: マーティアス大聖堂奥に籠もり一般参拝者や冒険者との面会を一切絶っている",
                        actionButtonTitle = "⛪ マーティアス大聖堂の取次ぎを確認",
                        actionButtonSubtitle = "大聖堂神官による面会謝絶（キャンペーン進行で真相解明）",
                        buttonBgHex = "#3B1219",
                        buttonPressedHex = "#4C0519",
                        buttonBorderHex = "#FDA4AF",
                        gatekeeperName = "マーティアス大聖堂の衛僧",
                        gatekeeperTitle = "太陽神ティダン神殿",
                        gatekeeperNarration = "太陽神の大聖堂の奥扉は固く閉ざされ、張り詰めた表情の衛僧たちが立ち塞がっています。",
                        gatekeeperSpeech = "「ヒアナ大司祭猊下は現在、神罰房の審問と祈祷のため何人たりとも面会を許しておられません。たとえ旅の冒険者であってもお引き取りください」",
                        unlockConditionHint = "『グリフォンロード』第8話の解放イベントを達成するか、事前に特別な人脈を得ている場合のみ対話できます。"
                    )
                }
            }
            "npc_gr_hild", "npc_dl_vilma" -> {
                val rescued = (npc.id == "npc_gr_hild" && ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID in snap.completedScenarios) ||
                    (npc.id == "npc_dl_vilma" && ScenarioSaveRepository.DEMONS_LINE_SCENARIO_ID in snap.completedScenarios)
                if (!rescued && tier == ConnectionTier.NONE) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "🔍 行方不明・捜索対象",
                        statusSummary = "現在会話不可: 事件・大侵蝕により行方不明となっており街中では接触できない",
                        actionButtonTitle = "🔍 行方不明情報・捜索状況を確認する",
                        actionButtonSubtitle = "救出達成後に会話解禁",
                        buttonBgHex = "#1E293B",
                        buttonPressedHex = "#0F172A",
                        buttonBorderHex = "#93C5FD",
                        gatekeeperNarration = "街の掲示板や関係者の証言によれば、『${npc.name}』は現在も行方が掴めておらず、救出を待つ身となっています。この場で直接会話を交わすことはできません。",
                        unlockConditionHint = "該当キャンペーンを進めて救出を果たすと、直接会話できるようになります。"
                    )
                }
            }
            "npc_kf_lou_alay" -> {
                val kf2Done = ScenarioSaveRepository.KINGSFALL_S2_ID in snap.completedScenarios
                if (!kf2Done && tier == ConnectionTier.NONE) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "🧭 地下遺跡深部・不在",
                        statusSummary = "現在不在: アウンガルテン地下遺跡の最深部を単身探索中のため地上学究院では面会不可",
                        actionButtonTitle = "🏛 学究院でルー・アレー総長の所在を尋ねる",
                        actionButtonSubtitle = "総長代理ハルトムートの研究室受付（地下鉄遺跡クリアで邂逅）",
                        buttonBgHex = "#1E293B",
                        buttonPressedHex = "#0F172A",
                        buttonBorderHex = "#A5B4FC",
                        gatekeeperName = "学究院の研究書記",
                        gatekeeperTitle = "アウンガルテン遺跡群学究院",
                        gatekeeperNarration = "アウンガルテン遺跡群学究院の総長室には『地下深層調査中につき不在』の札が掲げられています。",
                        gatekeeperSpeech = "「創設者ルー・アレー総長は単身で地下遺跡の最深部へ潜られたまま戻っておられません。学究院へのご用向きでしたら総長代理のハルトムート先生をお訪ねください」",
                        unlockConditionHint = "シナリオ『地下鉄遺跡の冒険（キングスフォール②）』で邂逅・クリアするか、総長とのコネクションを取得すると対話可能になります。"
                    )
                }
            }
            "bm_npc_portozar" -> {
                val isInstructionMonth = snap.calendar.month in setOf(4, 10)
                val enrolledSuhorten = "suhorten_mounted_combat" in snap.enrolledSchoolIds ||
                    snap.enrolledSchoolNames.any { it.contains("スホルテン") }
                if (!isInstructionMonth && !enrolledSuhorten && tier == ConnectionTier.NONE) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "💤 仮死休眠期間中",
                        statusSummary = "現在休眠中: 年2ヶ月（4月・10月）の指導期間以外は秘術で仮死休眠に入り技を後世へ保存している",
                        actionButtonTitle = "💤 休眠石室の門弟に指導時期を尋ねる",
                        actionButtonSubtitle = "現在${snap.calendar.month}月（4月・10月の指導月 または スホルテン入門者のみ覚醒面談）",
                        buttonBgHex = "#1E293B",
                        buttonPressedHex = "#0F172A",
                        buttonBorderHex = "#93C5FD",
                        gatekeeperName = "スホルテン流の門番騎兵",
                        gatekeeperTitle = "ヒューマ近郊・騎乗戦技修練所",
                        gatekeeperNarration = "修練所の奥の石室は静まり返り、金髪のティエンス師範ポルトザールは秘術による仮死休眠に入っています。",
                        gatekeeperSpeech = "「ポルトザール師範は流派の技を未来へ伝えるため、年2ヶ月（春4月・秋10月）の定期指導期間以外は仮死の眠りについておられる。入門済の門下生か、指導月の到来を待って訪ねられよ」",
                        unlockConditionHint = "ワールド暦が4月または10月の間、あるいは【スホルテン騎乗戦技】入門済・コネクション保持時に対話可能です。"
                    )
                }
            }
            "npc_gr_zendorifaen" -> {
                val grActiveOrDone = ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID in snap.startedScenarios ||
                    ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID in snap.completedScenarios
                if (tier == ConnectionTier.NONE && snap.maxLevel < 7 && snap.maxTotalHonor < 80 && !grActiveOrDone) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "🐉 霊峰の古竜・威圧",
                        statusSummary = "現在接近不可: エルダードラゴン級の咆哮と吹雪の威圧により未熟な冒険者は白銀峰の頂へ踏み込めない",
                        actionButtonTitle = "🐉 白銀峰の麓から黄金竜の気配を窺う",
                        actionButtonSubtitle = "要: 冒険者Lv7以上 または 名誉80点以上 または グリフォンロード進行",
                        buttonBgHex = "#3B2506",
                        buttonPressedHex = "#451A03",
                        buttonBorderHex = "#FBBF24",
                        gatekeeperNarration = "白銀峰の雲間から黄金の燐光と天地を震わせる古竜の気配が降り注ぎ、大気そのものが未熟な者の立ち入りを拒んでいます。並の冒険者では頂の縄張りに近づくことさえ叶いません。",
                        unlockConditionHint = "パーティ最高Lv7以上、最高名誉点80点以上、または『グリフォンロード』の進行によって黄金竜との拝謁が可能になります。"
                    )
                }
            }
            "npc_cyk_mystic_mary" -> {
                if (!snap.isNight && snap.currentRegionId != npc.regionId) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "🌫 濃霧の怪異",
                        statusSummary = "白昼の街中では姿を見せない（現地かつ夜間・濃霧の時間帯のみ目撃される謎の少女）",
                        actionButtonTitle = "🌫 “悪霊の石”の霧にまつわる噂を調べる",
                        actionButtonSubtitle = "夜間（18:00〜05:00）に現地で接触可能",
                        buttonBgHex = "#1E293B",
                        buttonPressedHex = "#0F172A",
                        buttonBorderHex = "#94A3B8",
                        gatekeeperNarration = "“悪霊の石”ヨーレンヘイムを覆う霧は昼間は遠く棚引くばかりで、“霧の可愛子”と呼ばれる少女の影はどこにも見当たりません。",
                        unlockConditionHint = "現地で夜間（18:00〜05:00）に訪れると霧の中に姿を現します。",
                        canUnlockByWaitingNight = true
                    )
                }
            }
        }

        if (npc.id in GUARDIAN_SPIRIT_FELLOW_IDS) {
            val dlActive = ScenarioSaveRepository.DEMONS_LINE_SCENARIO_ID in snap.startedScenarios ||
                ScenarioSaveRepository.DEMONS_LINE_SCENARIO_ID in snap.completedScenarios
            if (!dlActive && tier == ConnectionTier.NONE) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.BLOCKED_SPECIAL_STATE,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "💠 追憶の守人（未顕現）",
                    statusSummary = "街の住人ではなく〈守人の遺品〉を媒介に顕現する追憶のフェロー（デモンズライン開始または人脈取得で交信可）",
                    actionButtonTitle = "💠 『${npc.name}』の守人伝承を確認する",
                    actionButtonSubtitle = "『デモンズライン』進行またはコネクション保持で顕現対話",
                    buttonBgHex = "#1E1B4B",
                    buttonPressedHex = "#312E81",
                    buttonBorderHex = "#A5B4FC",
                    gatekeeperNarration = "『${npc.fullDisplayName}』はかつてコルガナ地方で人々を護った5人の「守人」のひとりであり、現在は遺品を通じてのみ追憶のフェローとして顕現する存在です。遺品の共鳴なしに直接言葉を交わすことはできません。",
                    unlockConditionHint = "キャンペーン『デモンズライン』を開始して遺品と共鳴するか、名誉点でコネクションを結ぶと追憶との対話が可能になります。"
                )
            }
        }

        // ---------------------------------------------------------------------
        // B. 敵対勢力・蛮族・指名手配犯・裏切り黒幕の会話制限
        // ---------------------------------------------------------------------
        if (npc.alignment == "hostile" || npc.id == "npc_gr_nio") {
            // 特例1: ヴァイスシティ旧市街を協定支配するドレイク頭領ナグーザーバラ（実力者には常夜紅城で引見）
            if (npc.id == "npc_vc_naguzabara") {
                val vcActive = ScenarioSaveRepository.VICE_CITY_SCENARIO_ID in snap.startedScenarios
                if (tier != ConnectionTier.NONE || snap.maxLevel >= 5 || snap.maxTotalHonor >= 50 || vcActive) {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.CONVERSABLE_INDIRECT,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "⚔ 常夜紅城・緊迫の引見",
                        statusSummary = "敵対蛮族頭領だが10年前の協定とパーティの実力（Lv${snap.maxLevel}/名誉${snap.maxTotalHonor}）により緊迫した対面が可能",
                        actionButtonTitle = "⚔ 常夜紅城で『${npc.name}』と対峙・会話する",
                        actionButtonSubtitle = "旧市街協定下の危険な引見（友好的な雑談は不可）",
                        buttonBgHex = "#7F1D1D",
                        buttonPressedHex = "#450A0A",
                        buttonBorderHex = "#FCA5A5"
                    )
                } else {
                    return NpcAccessEvaluation(
                        status = NpcAccessStatus.BLOCKED_HOSTILE_FACTION,
                        sufficiency = sufficiency,
                        archetype = archetype,
                        badgeLabel = "🚫 常夜紅城・門前払い",
                        statusSummary = "現在対面不可: 旧市街を支配する高位ドレイク頭領。無名の弱者（Lv5未満かつ名誉50未満）は蛮族衛兵に追い返される",
                        actionButtonTitle = "🚫 常夜紅城の警戒状況を確認する",
                        actionButtonSubtitle = "要: 冒険者Lv5以上 または 名誉50点以上 または ヴァイスシティ進行",
                        buttonBgHex = "#4C0519",
                        buttonPressedHex = "#3B0712",
                        buttonBorderHex = "#FB7185",
                        gatekeeperName = "常夜紅城の蛮族門番",
                        gatekeeperTitle = "ナグーザーバラ配下",
                        gatekeeperNarration = "赤黒い霧が漂う常夜紅城の門前で、武装した蛮族の門番たちが値踏みするような視線で一行の行く手を塞ぎました。",
                        gatekeeperSpeech = "「ケッ、まだ名も知れねえひよっこが“紅霧”の頭領に会おうなんざ百年早え！ 地下格闘場で連勝できるだけの腕か名を上げてから出直しな！」",
                        unlockConditionHint = "パーティ最高Lv5以上、最高名誉点50点以上、コネクション取得、または『ヴァイスシティ』本編進行で引見可能です。"
                    )
                }
            }

            // 特例2: グリフォンロード完結後の親友ニオ
            if (npc.id == "npc_gr_nio" && ScenarioSaveRepository.GRIFFON_ROAD_SCENARIO_ID in snap.completedScenarios) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.CONVERSABLE_INDIRECT,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "❄️ 贖罪の対話",
                    statusSummary = "雪夜の決着を経て、かつての親友として静かに言葉を交わすことが可能",
                    actionButtonTitle = "💬 ニオと静かに言葉を交わす",
                    actionButtonSubtitle = "決着後の追憶と贖罪の対話",
                    buttonBgHex = "#1E3A8A",
                    buttonPressedHex = "#172554",
                    buttonBorderHex = "#93C5FD"
                )
            }

            // 一般の敵対勢力・蛮族王・犯罪組織幹部・殺人鬼・討伐ボスは日常会話不可！
            return NpcAccessEvaluation(
                status = NpcAccessStatus.BLOCKED_HOSTILE_FACTION,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "🚫 敵対勢力（会話不可）",
                statusSummary = "敵対・討伐警戒対象のため街中での日常会話は不可（手配情報・動向の聞き込み調査のみ可能）",
                actionButtonTitle = if (hasScenario) "🚨 警戒手配ブリーフィング ／ シナリオ確認" else "🚨 討伐・警戒対象ブリーフィングを開く",
                actionButtonSubtitle = "敵対勢力のため世間話は発生せず、ギルド手配情報・動向調査を表示",
                buttonBgHex = "#4C0519",
                buttonPressedHex = "#3B0712",
                buttonBorderHex = "#FB7185",
                gatekeeperNarration = "『${npc.fullDisplayName}』（${npc.roleTitle}）は人族社会や冒険者にとって明確な敵対・警戒対象です。街角で気軽に呼び止めて世間話を交わせる相手ではなく、冒険者ギルドおよび衛兵隊から警戒手配が出されています。",
                unlockConditionHint = "敵対勢力のため通常の友好会話や名誉点コネクションは結べません。動向の聞き込み判定や該当シナリオでの対決を通じて関与します。"
            )
        }

        // ---------------------------------------------------------------------
        // C. ダークドワーフ等の「人と会うことを嫌う種族・孤高気質」の反映
        // ---------------------------------------------------------------------
        if (npc.race.contains("バーバヤガー") && tier == ConnectionTier.NONE && snap.highestMagicLevel() < 4 && !snap.hasRace("バーバヤガー")) {
            val reqHonor = npc.honorAcquaintance ?: 50
            return NpcAccessEvaluation(
                status = NpcAccessStatus.BLOCKED_RECLUSIVE_RACE,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "🌲 森奥隠棲（人嫌い気質）",
                statusSummary = "人里の喧騒を嫌うバーバヤガーの気質により、魔術の素養（Lv4以上）や人脈なき訪問者を遠ざけている",
                actionButtonTitle = "🌲 隠れ家の結界越しに声をかける",
                actionButtonSubtitle = "要: 魔法系技能Lv4以上 または 名誉${reqHonor}点での『顔見知り』取得",
                buttonBgHex = "#312E81",
                buttonPressedHex = "#1E1B4B",
                buttonBorderHex = "#C4B5FD",
                gatekeeperNarration = "森の奥の隠れ家は奇妙な魔力の茨に閉ざされており、人嫌いのバーバヤガーは素知らぬ顔で扉を開けようとしません。",
                unlockConditionHint = "魔法系技能Lv4以上の術者を編成するか、名誉点${reqHonor}点で『顔見知り』コネクションを結ぶと招き入れられます。",
                immediateHonorUnlockCost = if (snap.maxUnspentHonor >= reqHonor) reqHonor else null
            )
        }
        if (npc.race.contains("ラルヴァ") && !snap.isNight && tier == ConnectionTier.NONE && !snap.hasRace("ラルヴァ")) {
            return NpcAccessEvaluation(
                status = NpcAccessStatus.BLOCKED_UNDERWORLD_TIME,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "🦇 夜行性種族（日中不在）",
                statusSummary = "強い陽光を嫌うラルヴァの種族特性により、日中は遮光された室内に籠もっており面会不可",
                actionButtonTitle = "🌙 夜を待って訪ねる（日中面会謝絶）",
                actionButtonSubtitle = "夜間（18:00〜05:00）再訪 または コネクション保持で面会可能",
                buttonBgHex = "#1E293B",
                buttonPressedHex = "#0F172A",
                buttonBorderHex = "#94A3B8",
                gatekeeperNarration = "陽光の強い昼下がり、遮光幕が幾重にも引かれた扉には『日没後に来訪されたし』と記された札が下がっています。",
                unlockConditionHint = "夜間に再訪するか、事前にコネクションを結んでおくと面会できます。",
                canUnlockByWaitingNight = true,
                immediateHonorUnlockCost = npc.honorAcquaintance?.takeIf { snap.maxUnspentHonor >= it }
            )
        }
        if (npc.race.contains("ダークドワーフ")) {
            val reqHonor = npc.honorAcquaintance ?: 100
            if (tier != ConnectionTier.NONE) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.CONVERSABLE_DIRECT,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🔥 秘鍛冶炉・対面許可",
                    statusSummary = "ダークドワーフは本来他種族との対面を嫌うが、【${tier.label}】の信頼により裏口から炉前への立ち入りが許されている",
                    actionButtonTitle = "🔥 『${npc.name}』の秘鍛冶炉を訪ねて話す",
                    actionButtonSubtitle = "信頼関係（${snap.directConnectionHolder}）により直接対面・イグニダイト相談が可能",
                    buttonBgHex = "#065F46",
                    buttonPressedHex = "#064E3B",
                    buttonBorderHex = "#6EE7B7"
                )
            }
            if (snap.hasRace("ダークドワーフ")) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.CONVERSABLE_INDIRECT,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🔥 同族の誼・応対可",
                    statusSummary = "他種族嫌いのダークドワーフだが、パーティに同族（ダークドワーフ）がいるため扉越しに口を開く",
                    actionButtonTitle = "🪟 同族の誼で『${npc.name}』に声をかける",
                    actionButtonSubtitle = "ダークドワーフ同行ボーナスにより特別応対",
                    buttonBgHex = "#1E3A5F",
                    buttonPressedHex = "#172554",
                    buttonBorderHex = "#7DD3FC"
                )
            }
            if (snap.hasRace("ドワーフ") && (snap.maxTotalHonor >= 50 || snap.maxLevel >= 5)) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.CONVERSABLE_INDIRECT,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🪟 鉄扉の小窓越し応対",
                    statusSummary = "人と顔を合わせるのを嫌うダークドワーフ気質だが、腕の立つドワーフ同行に免じて鉄扉の小窓越しに応対",
                    actionButtonTitle = "🪟 鉄扉の小窓越しに『${npc.name}』と話す",
                    actionButtonSubtitle = "直接姿は見せないが鍛冶・技術の会話が可能（名誉${reqHonor}点の顔見知りで炉内解禁）",
                    buttonBgHex = "#1E3A5F",
                    buttonPressedHex = "#172554",
                    buttonBorderHex = "#93C5FD"
                )
            }
            return NpcAccessEvaluation(
                status = NpcAccessStatus.BLOCKED_RECLUSIVE_RACE,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "🚪 面会拒絶（ダークドワーフ）",
                statusSummary = "現在会話不可: 他種族と顔を合わせることを極端に嫌うダークドワーフの気質により、見知らぬ余所者は鉄扉越しに拒絶される",
                actionButtonTitle = "🚪 高炉の鉄扉を叩いて反応を確かめる",
                actionButtonSubtitle = "要: 名誉${reqHonor}点で『顔見知り』取得 または ダークドワーフ／熟練ドワーフ同行",
                buttonBgHex = "#312E81",
                buttonPressedHex = "#1E1B4B",
                buttonBorderHex = "#C4B5FD",
                gatekeeperName = "${npc.name}（鉄扉の奥からの声）",
                gatekeeperTitle = "遮蔽された高炉工房",
                gatekeeperNarration = "黒炎の熱気が漏れる高炉工房の重厚な鉄扉は内側から固くかんぬきが掛けられています。人と直接顔を合わせることを極端に嫌うダークドワーフの気質そのままに、覗き窓すら閉ざされたまま低く不機嫌な声だけが伝声管から響きました。",
                gatekeeperSpeech = "「……どこの馬の骨か知らねえが、余所者に晒すツラも無駄話に付き合う暇もねえ。確かな武勲（名誉点${reqHonor}点での『顔見知り』紹介）か同族の証もなしに、二度と俺の炉の扉を叩くな」",
                unlockConditionHint = "名誉点${reqHonor}点で『顔見知り』コネクションを結ぶか、パーティにダークドワーフ（またはLv5/名誉50以上のドワーフ）を編成すると応対してくれます。",
                immediateHonorUnlockCost = if (snap.maxUnspentHonor >= reqHonor) reqHonor else null
            )
        }

        // カスロット砂漠に隠棲する豪砂拳開祖バタス
        if (npc.id == "bm_npc_batas") {
            val hasIronSand = "kaslot_iron_sand_fist" in snap.enrolledSchoolIds ||
                snap.enrolledSchoolNames.any { it.contains("豪砂拳") }
            val knowsJade = "ジェイド" in snap.localIntermediaryNames
            val highFist = snap.skill("lvGra") >= 5 || snap.skill("lvBdn") >= 5
            if (tier == ConnectionTier.NONE && !hasIronSand && !knowsJade && !highFist) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.BLOCKED_RECLUSIVE_RACE,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🏜 砂漠隠棲（求道者制限）",
                    statusSummary = "現在対面不可: カスロット砂漠の奥地で奥義を継ぐに足る拳士のみを待つ孤高の開祖",
                    actionButtonTitle = "🏜 砂漠の開祖『バタス』の足取りを探る",
                    actionButtonSubtitle = "要: 【カスロット豪砂拳】入門 または グラップラー/バトルダンサーLv5以上 または ジェイド師範の人脈",
                    buttonBgHex = "#312E81",
                    buttonPressedHex = "#1E1B4B",
                    buttonBorderHex = "#C4B5FD",
                    gatekeeperNarration = "灼熱の砂嵐が舞うカスロット砂漠の外縁――開祖バタスは俗世の雑踏を離れ、真の拳の道を歩む者の前にしか姿を現しません。今のパーティにはまだその足跡を追う資格が足りないようです。",
                    unlockConditionHint = "【カスロット豪砂拳・バタス派】への入門、ジニアスタ道場主ジェイドとのコネクション、またはグラップラー／バトルダンサーLv5以上で対面可能になります。",
                    immediateHonorUnlockCost = npc.honorAcquaintance?.takeIf { snap.maxUnspentHonor >= it }
                )
            }
        }

        // ---------------------------------------------------------------------
        // D. 王・王妃・女王・皇帝・大魔導公・高位重鎮の謁見資格判定
        // ---------------------------------------------------------------------
        // 特例: 茨の館に匿われている少年公爵ラピュサリス
        if (npc.id == "npc_vc_lapyusaris") {
            val protectors = setOf("ユイニー（ユーニ）", "エドワード・ラトリッジ", "メアリー", "クエリア・アギヨン")
            val hasProtectorConn = snap.localIntermediaryNames.any { it in protectors }
            val vcStarted = ScenarioSaveRepository.VICE_CITY_SCENARIO_ID in snap.startedScenarios
            if (tier == ConnectionTier.NONE && !hasProtectorConn && !vcStarted) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.BLOCKED_ROYAL_AUDIENCE,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🔒 秘匿護衛下（面会制限）",
                    statusSummary = "モルガナンシン王家最後の末裔として茨の館に極秘保護されており、黒剣騎士団・執事の許しなく面会不可",
                    actionButtonTitle = "🔒 茨の館の護衛取次ぎを確認する",
                    actionButtonSubtitle = "要: ユイニー／エドワード／メアリーの人脈 または 『ヴァイスシティ』進行",
                    buttonBgHex = "#3B2506",
                    buttonPressedHex = "#451A03",
                    buttonBorderHex = "#FCD34D",
                    gatekeeperName = "茨の館の護衛執事",
                    gatekeeperTitle = "モルガナンシン公爵家護衛",
                    gatekeeperNarration = "深い茨に囲まれた館の門前で、警戒を崩さない護衛が静かに立ち塞がりました。",
                    gatekeeperSpeech = "「ここは部外者が立ち寄る場所ではありません。幼き公爵様の御身を狙う勢力が蠢く街ゆえ、黒剣騎士団または当館の信用なき方をお通しするわけには参りません」",
                    unlockConditionHint = "ユイニー・エドワード・メアリーのいずれかとコネクションを結ぶか、シナリオ『ヴァイスシティ』を進めると面会できます。"
                )
            }
        }

        val isMonarch = archetype == RoleArchetype.MONARCH_SOVEREIGN
        val isHighCourtVip = npc.id in HIGH_COURT_VIP_IDS || (!isMonarch && (npc.honorAcquaintance ?: 0) >= 80)
        if ((isMonarch || isHighCourtVip) && tier == ConnectionTier.NONE) {
            // 原作設定で「市井に気さくに現れる／お忍びで城を抜け出す」人物の緩和判定
            val baseAcq = npc.honorAcquaintance ?: if (isMonarch) 150 else 60
            val hasIntermediary = snap.localIntermediaryNames.isNotEmpty()
            var requiredHonor = when {
                npc.id == "npc_grz_lena" && !snap.isNight -> 0 // “冒険姫”レナは昼間お忍びで城下に現れる
                npc.id == "npc_gautier" && !snap.isNight -> 15 // 鉄鋼総裁ゴーティエは駅区視察で気さくに握手
                npc.id == "npc_iris_harves" && !snap.isNight -> 30 // 架け橋姫アイリスは市井と気さくに交流
                npc.id == "npc_luna_arshonia" && snap.highestVanguardLevel() >= 5 -> 40 // 武勇ある戦士を好む姫騎士
                npc.id == "npc_tajiwar_baldedard" && snap.skill("lvRid") >= 6 -> (baseAcq * 45) / 100 // 騎兵王の騎手優遇
                npc.id == "npc_ysz_emery_garnt" && (snap.highestMagicLevel() >= 5 || ScenarioSaveRepository.YUSHIZ_S2_ID in snap.startedScenarios) -> 20
                npc.id == "npc_vanderken_magnus" && (ScenarioSaveRepository.YUSHIZ_S1_ID in snap.completedScenarios || ScenarioSaveRepository.YUSHIZ_S2_ID in snap.completedScenarios) -> 30
                npc.id == "npc_cyk_gilles" && ScenarioSaveRepository.CYREKODE_S1_ID in snap.startedScenarios -> 10
                else -> baseAcq
            }
            if (hasIntermediary) {
                requiredHonor = (requiredHonor * 55) / 100
            }

            if (snap.maxTotalHonor < requiredHonor) {
                val courtLabel = if (isMonarch) "王宮・公邸謁見制限" else "高位重鎮・面会制限"
                val guardTitle = when {
                    npc.roleTitle.contains("魔導") || npc.roleTitle.contains("学") -> "秘書魔術師・受付官"
                    npc.roleTitle.contains("神") || npc.roleTitle.contains("巫女") -> "神殿侍祭・護衛官"
                    npc.roleTitle.contains("鉄道") || npc.roleTitle.contains("総裁") || npc.roleTitle.contains("元老") -> "公邸秘書官・警備衛士"
                    else -> "王城近衛衛兵・侍従官"
                }
                val introNote = if (hasIntermediary) {
                    "（${snap.localIntermediaryNames.take(2).joinToString("・")}の紹介により必要名誉点が${requiredHonor}点へ緩和中）"
                } else {
                    "（同都市の側近・ギルド長とのコネクションがあれば必要名誉点が約4割緩和されます）"
                }
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.BLOCKED_ROYAL_AUDIENCE,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = if (isMonarch) "👑 謁見制限（要名誉${requiredHonor}）" else "🔒 面会制限（要名誉${requiredHonor}）",
                    statusSummary = "現在$courtLabel: 『${npc.roleTitle}』の地位にあるため、実績なき冒険者（現在最高名誉${snap.maxTotalHonor}点 / 必要${requiredHonor}点）は直接拝謁不可",
                    actionButtonTitle = if (isMonarch) "👑 城門・取次ぎ窓口で謁見条件を確認" else "🔒 執務室の取次ぎ・面会条件を確認",
                    actionButtonSubtitle = "要: パーティ最高名誉${requiredHonor}点以上 または 『顔見知り』コネクション取得",
                    buttonBgHex = "#3B2506",
                    buttonPressedHex = "#451A03",
                    buttonBorderHex = "#FBBF24",
                    gatekeeperName = "${npc.roleTitle.substringBefore("・")}の取次ぎ官",
                    gatekeeperTitle = guardTitle,
                    gatekeeperNarration = "『${npc.fullDisplayName}』（${npc.roleTitle}）の居城・公邸の門前にて、礼装の取次ぎ官と護衛が一行の足を止め、冒険者証と名声の記録を検めました。",
                    gatekeeperSpeech = if (isMonarch) {
                        "「お待ちください、旅の冒険者殿。『${npc.name}』様は一国を統べる御方にございます。紹介状も相応の武勲（名誉点${requiredHonor}点以上）も持たぬ方を、いきなり御前へお通しすることは叶いません」"
                    } else {
                        "「恐れ入りますが、『${npc.name}』殿は現在公務多忙につき、予約または一定以上の名声（名誉点${requiredHonor}点以上）をお持ちでない冒険者の方の直接面会はお断りしております」"
                    },
                    unlockConditionHint = "パーティいずれかの総名誉点を${requiredHonor}点以上に高めるか、名誉点${baseAcq}点を消費して『顔見知り』コネクションを結ぶと正式面会が許されます。$introNote",
                    immediateHonorUnlockCost = if (snap.maxUnspentHonor >= baseAcq) baseAcq else null
                )
            }
        }

        // ---------------------------------------------------------------------
        // E. 会員制高級サロン・大富豪VIPフロアの財力制限
        // ---------------------------------------------------------------------
        if (npc.id == "npc_grz_daytona" && tier == ConnectionTier.NONE && snap.totalGold < 5000 && snap.maxTotalHonor < 50) {
            return NpcAccessEvaluation(
                status = NpcAccessStatus.BLOCKED_VIP_WEALTH,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "💎 黒カード会員限定",
                statusSummary = "高級ギルド〈純粋なる黒亭〉は入会金5,000Gの会員制。所持金不足（現在${fmtNum(snap.totalGold)}G）のため入店制限中",
                actionButtonTitle = "💎 〈純粋なる黒亭〉ドアマンの応対を見る",
                actionButtonSubtitle = "要: パーティ総所持金5,000G以上 または 名誉50点以上 または コネクション",
                buttonBgHex = "#3B2506",
                buttonPressedHex = "#451A03",
                buttonBorderHex = "#FCD34D",
                gatekeeperName = "〈純粋なる黒亭〉の黒服ドアマン",
                gatekeeperTitle = "成功者街・会員制サロン受付",
                gatekeeperNarration = "磨き抜かれた黒曜石の扉の前で、燕尾服のドアマンが一礼しつつ銀の鎖で進路を遮りました。",
                gatekeeperSpeech = "「ようこそ〈純粋なる黒亭〉へ。恐れながら当亭は入会金5,000ガメルの黒カード会員様、および相応の名士の方のみをお迎えしております。ミセス・ブラックとのご面談は資格を整えてからお越しくださいませ」",
                unlockConditionHint = "パーティ総所持金5,000G以上、最高名誉点50点以上、または名誉点25点での『顔見知り』取得で入店・会話が可能になります。",
                immediateHonorUnlockCost = npc.honorAcquaintance?.takeIf { snap.maxUnspentHonor >= it }
            )
        }
        if (npc.id == "npc_grz_elaior" && tier == ConnectionTier.NONE && snap.totalGold < 10000 && snap.maxTotalHonor < 60) {
            return NpcAccessEvaluation(
                status = NpcAccessStatus.BLOCKED_VIP_WEALTH,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "💎 1万G地下VIP限定",
                statusSummary = "カジノ地下VIPフロアの支配人室は10,000G以上の資金保持者のみ入場可（現在${fmtNum(snap.totalGold)}G）",
                actionButtonTitle = "💎 カジノVIP階段の案内人を確認する",
                actionButtonSubtitle = "要: パーティ総所持金10,000G以上 または 名誉60点以上 または コネクション",
                buttonBgHex = "#3B2506",
                buttonPressedHex = "#451A03",
                buttonBorderHex = "#FCD34D",
                gatekeeperName = "カジノ地下VIPフロアの支配人補佐",
                gatekeeperTitle = "「カジノ・イーライオー」保安係",
                gatekeeperNarration = "華やかな一般賭博場の奥、地下VIPルームへ続く赤い絨毯の階段で屈強な黒服に呼び止められました。",
                gatekeeperSpeech = "「お客様、この先および支配人イーライオーとの直接面談は、金貨10,000ガメル以上の種銭をお示しいただける大口のお客様に限らせていただいております」",
                unlockConditionHint = "パーティ総所持金10,000G以上、最高名誉点60点以上、または『顔見知り』コネクション取得で面談可能になります。",
                immediateHonorUnlockCost = npc.honorAcquaintance?.takeIf { snap.maxUnspentHonor >= it }
            )
        }

        // ---------------------------------------------------------------------
        // F. 裏社会・暗殺請負・暗躍ブローカーの時間帯＆警戒判定
        // ---------------------------------------------------------------------
        if (npc.id in COVERT_UNDERWORLD_IDS && tier == ConnectionTier.NONE) {
            val hasStreetCover = snap.skill("lvSco") >= 3 || snap.maxTotalHonor >= 45
            val daylightBlocked = !snap.isNight && (!hasStreetCover || (snap.hasLawfulOrderPriest() && npc.id in setOf("npc_cyk_kutia", "npc_vc_uld")))
            if (daylightBlocked) {
                return NpcAccessEvaluation(
                    status = NpcAccessStatus.BLOCKED_UNDERWORLD_TIME,
                    sufficiency = sufficiency,
                    archetype = archetype,
                    badgeLabel = "🌑 裏社会（夜間・裏筋限定）",
                    statusSummary = "白昼の表通りや無警戒な接近（特に神殿関係者の同行やスカウト技能不足）では姿を隠しており接触不可",
                    actionButtonTitle = "🌑 裏通りの窓口を探る（夜間待機／聞き込み）",
                    actionButtonSubtitle = "夜間（18:00〜05:00）再訪 または スカウトLv3以上／聞き込み判定で接触可",
                    buttonBgHex = "#1E293B",
                    buttonPressedHex = "#0F172A",
                    buttonBorderHex = "#94A3B8",
                    gatekeeperName = "路地裏の見張り番",
                    gatekeeperTitle = "裏通りの連絡網",
                    gatekeeperNarration = "陽光の差す昼間の路地裏は鎧戸が下ろされ、物陰からの鋭い視線だけが一行を値踏みしています。" +
                        if (snap.hasLawfulOrderPriest()) "とりわけ同行者の神聖な聖印を見て、裏通りの住人たちは固く口を閉ざしてしまいました。" else "",
                    gatekeeperSpeech = "「……昼日中からそんな大所帯で何を嗅ぎ回ってる？ 『${npc.name}』に話を通したいなら、日が落ちてから裏の作法を弁えて出直しな」",
                    unlockConditionHint = "会話画面内のボタンで『夜（20:00）まで待って再訪』するか、『聞き込み判定』で裏の取次ぎを通す、またはスカウトLv3以上／コネクション取得で会話できます。",
                    canUnlockByWaitingNight = true,
                    canUnlockByStreetCheck = true,
                    immediateHonorUnlockCost = npc.honorAcquaintance?.takeIf { snap.maxUnspentHonor >= it }
                )
            }
            return NpcAccessEvaluation(
                status = NpcAccessStatus.CONVERSABLE_INDIRECT,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = "🌙 裏通り密談可",
                statusSummary = if (snap.isNight) "夜間の裏通りにつき密談に応じる態勢" else "スカウトの目利き・名声により裏窓口からの接触が可能",
                actionButtonTitle = "🌙 裏通りで『${npc.name}』と密談する",
                actionButtonSubtitle = "裏社会の流儀に沿った慎重な交渉・情報交換",
                buttonBgHex = "#334155",
                buttonPressedHex = "#1E293B",
                buttonBorderHex = "#94A3B8"
            )
        }

        // ---------------------------------------------------------------------
        // G. 金色のグリフォン等の非言語幻獣との意思疎通
        // ---------------------------------------------------------------------
        if (npc.id == "npc_gr_bwana_pesa") {
            val canUnderstandDeeply = snap.skill("lvRid") >= 2 || snap.hasRace("ティエンス") || snap.skill("lvDru") >= 2 || snap.skill("lvFai") >= 2
            return NpcAccessEvaluation(
                status = NpcAccessStatus.CONVERSABLE_INDIRECT,
                sufficiency = sufficiency,
                archetype = archetype,
                badgeLabel = if (canUnderstandDeeply) "🦅 騎獣・通心対話" else "🦅 幻獣との触れ合い",
                statusSummary = if (canUnderstandDeeply) {
                    "人語は話さない幻獣だが、パーティのライダー／ティエンス／自然系技能により鳴き声と仕草の真意を深く読み取れる"
                } else {
                    "人語は話さない誇り高き幻獣。鳴き声と黄金の翼の仕草を通じて意思を伝えてくれる"
                },
                actionButtonTitle = "🦅 『ブワナ・ペサ』に歩み寄って意思を通わせる",
                actionButtonSubtitle = "人語ではなく鷲獅子の鳴き声・仕草・通心による交流",
                buttonBgHex = "#0369A1",
                buttonPressedHex = "#075985",
                buttonBorderHex = "#7DD3FC"
            )
        }

        // ---------------------------------------------------------------------
        // H. 通常会話・正式謁見・親交対話が可能（CONVERSABLE_DIRECT）
        // ---------------------------------------------------------------------
        val badge = when {
            tier == ConnectionTier.CLOSE_FRIEND -> "💎 貴重な友人"
            tier == ConnectionTier.FRIEND -> "🤝 友人・面識あり"
            tier == ConnectionTier.ACQUAINTANCE -> "🟢 顔見知り"
            isMonarch -> "👑 正式謁見可"
            isHighCourtVip -> "🏛 面談許可"
            else -> "🟢 会話可能"
        }
        val summary = when {
            tier != ConnectionTier.NONE ->
                "✓ ${snap.directConnectionHolder}が【${tier.label}】の人脈を保持しており、打ち解けた対話が可能"
            isMonarch ->
                "✓ 冒険者としての名声（最高名誉${snap.maxTotalHonor}点）や人脈が認められ、正式な拝謁・対話が可能"
            npc.id == "npc_grz_lena" ->
                "✓ 城を抜け出しお忍びで街を歩いているため、冒険者として気さくに会話可能"
            npc.id == "npc_gautier" && snap.maxTotalHonor < 50 ->
                "✓ 駅区を視察中につき、元鉄道員らしい気さくさで市民・冒険者の声に耳を傾けてくれる"
            sufficiency == ProfileSufficiency.SUFFICIENT_VERIFIED ->
                "✓ 現在接触可能（性格・立場・パーティ編成に応じた固有バリエーション対話）"
            else ->
                "✓ 現在接触可能（記録事実準拠・違和感防止モードで実務応対）"
        }
        val btnTitle = when {
            isMonarch -> "👑 『${npc.name}』に拝謁して会話する"
            tier.rank >= 2 -> "🤝 旧知の『${npc.name}』と語らう"
            else -> "💬 『${npc.name}』と会話する"
        }
        val btnSub = when {
            sufficiency == ProfileSufficiency.SUFFICIENT_VERIFIED ->
                "性格・立場・パーティ状況に応じた対話 ／ 専門相談・聞き込み" + if (hasScenario) "・関連シナリオ" else ""
            else ->
                "役職と地域記録に準拠した実務応対・聞き込み判定" + if (hasScenario) "・関連シナリオ" else ""
        }
        return NpcAccessEvaluation(
            status = NpcAccessStatus.CONVERSABLE_DIRECT,
            sufficiency = sufficiency,
            archetype = archetype,
            badgeLabel = badge,
            statusSummary = summary,
            actionButtonTitle = btnTitle,
            actionButtonSubtitle = btnSub,
            buttonBgHex = if (isMonarch || hasScenario) "#4338CA" else "#0284C7",
            buttonPressedHex = if (isMonarch || hasScenario) "#3730A3" else "#0369A1",
            buttonBorderHex = if (isMonarch || hasScenario) "#A5B4FC" else "#7DD3FC"
        )
    }

    // =========================================================================
    // 4. 個別キュレーション済み重要NPCの口調・一人称・信条カタログ（原作完全準拠）
    // =========================================================================
    private val CURATED_VOICES: Map<String, VoiceSpec> = mapOf(
        // --- 各国元首・王族・最高指導者 ---
        "npc_weiss_harves" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "royal_warm",
            gestureHint = "若き国王はリカントの母から受け継いだ鋭くも温かな眼差しで一行を見渡す。",
            customGreeting = "「よくハーヴェスの王城へ足を運んでくれた。私は国王ヴァイス・ハーヴェス。種族や出自の垣根を越え、海と鉄路で世界を繋ぐのが我が国の掲げる道だ」",
            customPhilosophy = listOf(
                "「私の母はリカントだ。幼い頃から異なる種族が互いの強みを尊び合う姿を間近で見てきたからこそ、ハーヴェスを誰にでも開かれた水路の都にしたいと考えている」",
                "「ドーデンからの国際魔動列車と外洋魔船艇が直結すれば、アルフレイム大陸全体の物流と対魔域防衛は劇的に変わる。その最前線を切り拓くのは君たち冒険者の力だ」"
            )
        ),
        "npc_iris_harves" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "“架け橋姫”と慕われる若き王妹は、気取りのない柔らかな微笑みを浮かべて歩み寄る。",
            customGreeting = "「まあ、旅の冒険者の方々ですね！ ハーヴェスへようこそ。兄王ヴァイスの政務の助けになればと、こうして街の声や旅のお話を伺って回っているのです」",
            customPhilosophy = listOf(
                "「お城の書類だけでは、港で働く船乗りさんや冒険者の方々が何に困っているのか分かりませんもの。私にできることがあれば遠慮なく仰ってくださいね」",
                "「兄上はいつも外洋航路と鉄道の図面ばかり睨んでおりますから、たまには街の美味しい焼き菓子の話でも届けてあげたいのです」"
            )
        ),
        "npc_grz_joel_ii" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "royal_warm",
            gestureHint = "“やり手王”ジョエルⅡ世は入迷統計と都市財政の羊皮紙を脇に置き、実務家らしい俊敏な動作で向き直る。",
            customGreeting = "「よく来たな、冒険者諸君。グランゼール国王ジョエルⅡ世だ。父王ロブⅠ世が遺したこの迷宮都市を、ただの野営地ではなく誰もが安心して挑める国家として回すのが私の責務だ」",
            customPhilosophy = listOf(
                "「入迷料制度も冒険者保険も、無謀な全滅を減らし帰還者が正当に報われる仕組みを作るために整えた。迷宮は我が国の心臓だが、命あってこその富だからな」",
                "「『四つの象』のギルド長たちとは時に利害もぶつかるが、現場の冒険者の生の声こそが一番の判断材料になる。気づいた歪みがあれば直言してほしい」"
            )
        ),
        "npc_grz_lena" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "cheerful_youth",
            gestureHint = "外套のフードを浅く被った王妹レナは、近衛騎士団に見つからないか周囲をキョロキョロと窺いながら目を輝かせる。",
            customGreeting = "「しーっ、大きな声で『姫様』なんて呼ばないでね、グラーフ団長に見つかったら城へ連れ戻されちゃうから！ ねえねえ、あなたたち本物の迷宮探索者でしょう？」",
            customPhilosophy = listOf(
                "「兄上はいつも城で書類仕事ばかりだけど、初代父王様は剣一本で迷宮を切り拓いたのよ？ 私だってこの目で大迷宮門の向こうを見てみたいわ！」",
                "「グラーフ団長ったら心配性すぎて、私がちょっと広場へ出るだけで50騎の近衛を動かそうとするんだから……本当に胃が痛いのはこっちよ！」"
            )
        ),
        "npc_donon_iv" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お主ら", styleKey = "veteran_stern",
            gestureHint = "“黒鉄大砲”の異名を持つラージャハ皇帝ドノンⅣ世は、鍛え抜かれた巨躯を玉座に預け豪快に髭を撫でる。",
            customGreeting = "「ガハハ！ 砂漠の熱風を越えてわしの御前まで登ってくるとは骨のある連中じゃ！ わしがラージャハ皇帝ドノンⅣ世。ここでは血筋よりも己の腕と胆力こそが物を言うぞ！」",
            customPhilosophy = listOf(
                "「角が生えていようが元が荒くれであろうが、帝国と民のために盾となり剣を振るうなら『名誉人族』として遇するのがわしの流儀じゃ」",
                "「カスロットの砂海と魔域を相手に綺麗事だけで国が守れるか！ 強き者を正当に評価し、黒鉄の大砲のごとく正面から困難を撃ち砕くのみよ」"
            )
        ),
        "npc_bl_semet" to VoiceSpec(
            firstPerson = "あたし", secondPerson = "あんたたち", styleKey = "cheerful_youth",
            gestureHint = "戦鎚〈ベク・ド・コルバン〉を軽々と肩に担いだ16歳のナイトメア“金色烏”セメトが、不敵な笑みを浮かべる。",
            customGreeting = "「あたしは砂鷲団のセメト！ 砂漠で鍛えたこの〈ベク・ド・コルバン〉についてこれる腕があるか、試してやろうじゃない！」"
        ),
        "npc_bl_milana" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "stage_hero",
            gestureHint = "“情熱の舞姫”ミラーナは鮮やかな花弁のような衣装を翻し、短い命の情熱を瞳に宿して微笑む。",
            customGreeting = "「ようこそ国立劇場へ！ メリア短命種の私にとって、一夜の舞台は一生そのもの。今夜も魂が燃え尽きるほど踊ってみせるわ！」"
        ),
        "npc_bl_gauguin" to VoiceSpec(
            firstPerson = "俺", secondPerson = "あんた", styleKey = "veteran_stern",
            gestureHint = "16歳にしてジニアスタ頂点に立つリカントの現王者“鉄壁”ゴーギャンが、静かな闘気を纏って腕を組む。",
            customGreeting = "「……俺がジニアスタ現王者のゴーギャンだ。年齢なんざ闘技場の砂の上じゃ関係ねえ。俺の“鉄壁”を崩せる自信があるなら、満月の舞台で待ってるぜ」"
        ),
        "npc_bl_kalkana" to VoiceSpec(
            firstPerson = "私", secondPerson = "あんたたち", styleKey = "royal_warm",
            gestureHint = "13人の子を育て上げたダイケホーンの長“白き母”カルカナが、吹雪を吹き飛ばすような包容力で迎え入れる。",
            customGreeting = "「よくこの雪山まで登ってきたね！ 凍える前に炉のそばへ寄っておいき。ダイケホーンに来たからには、あんたたちも私の家族同然だよ」"
        ),
        "npc_bl_heidelgen" to VoiceSpec(
            firstPerson = "ワシ", secondPerson = "君たち", styleKey = "scholar_calm",
            gestureHint = "護衛魔動機シールンザーレィ「ベンリアック」を従えたDr.ハイデルゲンが、眼鏡を光らせて魔動部品を覗き込む。",
            customGreeting = "「おおっ、冒険者諸君！ もしや死骸区か海底遺跡から珍しい魔動部品を拾ってきたのかね！？ ワシとベンリアックにぜひ見せてくれたまえ！」"
        ),
        "npc_bl_ermolai" to VoiceSpec(
            firstPerson = "俺", secondPerson = "あんたたち", styleKey = "stage_hero",
            gestureHint = "〈夕焼けのダンサー〉支部長エルモライが、バトルダンサー特有の軽やかな足取りでカウンターから歩み寄る。",
            customGreeting = "「ようこそ〈夕焼けのダンサー〉へ！ 華やかな舞台の裏に潜むマカジャハットの闇を払うには、あんたたちみたいな信頼できる主役が必要なんだ」"
        ),
        "npc_bl_yaroslav" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "cool_shadow",
            gestureHint = "マカジャハット軍情報部長ヤロスラフ・ゴリエフは周囲の防音結界を確かめ、低く落ち着いた声で切り出す。",
            customGreeting = "「軍情報部のヤロスラフだ。女王陛下の舞台を陰で支えるのが私の務め……諸君の調査力と剣に期待している」"
        ),
        "npc_bl_annabelle" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "gentle_polite",
            gestureHint = "砂鷲団のエルフ特務員アナベル・リトレが、愛剣〈フリッサ〉の柄に手を添えて凛と一礼する。",
            customGreeting = "「砂鷲団のアナベル・リトレだ。ラージャハとマカジャハットの誇りを汚す陰謀は決して許さない。私の剣と妖精の力、いつでも頼ってくれ」"
        ),
        "npc_yekyura" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "shrewd_broker",
            gestureHint = "艶やかな衣を纏った若きナイトメアの女王イェキュラは、扇の陰で全てを見透かすような微笑を浮かべる。",
            customGreeting = "「ふふ、マカジャハットの宮廷へようこそ。歓楽と芸術、そして駆け引きの都は気に入って？ 退屈な儀礼は抜きにして、面白い話があるなら聞かせてちょうだい」",
            customPhilosophy = listOf(
                "「かつて歓楽街の底からこの玉座まで登る間に学んだことがあるわ。剣や軍勢だけでなく、人の欲望と誇りを掌の上で踊らせることこそ最高の外交なのよ」",
                "「劇場もプロ・グラップリングの興行も、民の熱狂を束ねる大切な国力よ。あなたたちも舞台に立つ気があるなら大歓迎するわ」"
            )
        ),
        "npc_cedric_montand" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "royal_warm",
            gestureHint = "“笑顔王”セドリックは穏やかな微笑を絶やさず、柔らかな礼で一行を迎え入れる。",
            customGreeting = "「ようこそウル・ヴァ・ドゥールへ。険しい顔をしていては森の風も妖精の声も遠ざかってしまいますよ。まずは肩の力を抜いて話しましょう」"
        ),
        "npc_tajiwar_baldedard" to VoiceSpec(
            firstPerson = "わし", secondPerson = "貴公ら", styleKey = "veteran_stern",
            gestureHint = "78歳にして鋼の背筋を保つ“騎兵王”タジワールは、槍ダコの刻まれた掌で肘掛けを叩く。",
            customGreeting = "「よく参った、若き旅人よ！ わしはエユトルゴ国王タジワール。玉座に座るより鞍の上にいる方が性分に合う老骨だが、武勇ある者の話はいつでも歓迎するぞ」"
        ),
        "npc_lidiya_algeeva" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "royal_noble",
            gestureHint = "対魔神最前線を背負う15歳の女公王リジヤは、幼さを微塵も見せぬ凛とした姿勢で正面を見据える。",
            customGreeting = "「スフバール聖鉄鎖公国へよく来てくださった。私は女公王リジヤ・アルゲエーヴァ。北方の魔神群を食い止め、いつの日か旧宗主国ルセアを奪還するため、力ある冒険者の協力を心強く思います」"
        ),
        "npc_lennard_highrizer" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "scholar_calm",
            gestureHint = "腰の剣を鞘に収めたまま、“鞘の王”レナード議長は静かな威厳を湛えて頷く。",
            customGreeting = "「ミラージュ共和連邦へようこそ。13の自治国それぞれの主張を束ねるのは容易ではないが、刃を抜かずに落とし所を見出すのが議長たる私の役目だ」"
        ),
        "npc_erwin_kudlicka" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "royal_noble",
            gestureHint = "死地より帰還した英雄王エルヴィンは、どこか遠い影を宿した静かな瞳で一行を見つめる。",
            customGreeting = "「鮮血海の孤島ギギナールまでよく渡ってきたな。アンデッドと蛮族の脅威が絶えぬこの海域では、生者の勇気こそが唯一の灯火だ」"
        ),
        "npc_falfa_fresia" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "旅の方", styleKey = "gentle_polite",
            gestureHint = "花冠の香りが微かに漂う中、“巫女花”ファルファは長老樹の葉音に耳を澄ませるように微笑む。",
            customGreeting = "「フレジアの森があなた方の足音を歓迎しています。わたしは長老樹の声を聴く巫女ファルファ……森の息吹に耳を傾けてくださるなら、どうぞお話ししましょう」"
        ),
        "npc_chenakka" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "旅のお方", styleKey = "gentle_polite",
            gestureHint = "短命種メリアの少女チェナッカは、数年の命に宿した幾世代もの記憶を紡ぐように澄んだ声で語る。",
            customGreeting = "「ようこそアヴァルフへ。わたしの花開く季節は短くとも、この胸には妖精諸王国の幾千の伝承が受け継がれています。どの時代の物語をお求めですか？」"
        ),
        "npc_vanderken_magnus" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "royal_noble",
            gestureHint = "330年を生きるエルフの“大魔導公”ヴァンデルケンは、公王城の書架を背に深遠な魔力の気配を纏って佇む。",
            customGreeting = "「東区の公王城へよく参られた。私がユーシズ魔導公国を預かるヴァンデルケン・マグヌスだ。魔導の探究と公国の秩序、その双方に関わる話であれば耳を傾けよう」",
            customPhilosophy = listOf(
                "「ユーシズの君主は血統ではなく魔導と統治の器量によって任じられる。『七色のマナ』に集う若い才能が道を誤らぬよう、影から見守るのも私の務めだ」",
                "「自由な研究には必ず相応の責任が伴う。禁じられた領域や『マーテルの坩堝』の異変に対処する上で、しがらみのない外部冒険者の働きは実に頼もしい」"
            )
        ),
        "npc_gautier" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "royal_warm",
            gestureHint = "“鉄鋼総裁”ゴーティエは元鉄道員らしい分厚い手で気さくに握手を求め、快活に笑う。",
            customGreeting = "「おお、現場で活躍する冒険者諸君か！ キングスレイ鉄鋼共和国総裁のゴーティエだ。遠慮はいらん、私も昔は油まみれでレールを点検していた鉄道員だからな！」",
            customPhilosophy = listOf(
                "「鉄路は共和国の血管だ。時刻通りに安全な列車が走り、駅前にクレープの甘い匂いと市民の笑い声がある――それを守るのが総裁の仕事だよ」",
                "「『鋼の元老』や『鉄の代議』との調整は骨が折れるがね、現場の声を忘れた政治に未来はない。線路沿いの魔域や不審な動きがあればいつでも知らせてくれ！」"
            )
        ),
        "npc_kf_alice_alicedale" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "royal_noble",
            gestureHint = "11歳にして終身元老と鉄道卿を務める少女アリスは、大人顔負けの凛とした礼儀と聡明な瞳で背筋を伸ばす。",
            customGreeting = "「ご機嫌よう、冒険者の皆様。『鋼の元老』議員にしてアリスデール家当主、アリス・アリスデールです。年齢で侮らず実務の話をしてくださる方は歓迎いたしますわ」",
            customPhilosophy = listOf(
                "「先代が急逝した日から、アリスデールの鉄路と従業員の暮らしはこの肩にかかっています。街のファンクラブとやらは少々気恥ずかしいですけれど……支持を裏切らぬ働きでお応えするつもりです」"
            )
        ),

        // --- ダークドワーフ・名匠・研究者・特徴的種族 ---
        "npc_dl_tuulhidar_dark_dwarf" to VoiceSpec(
            firstPerson = "俺", secondPerson = "お前ら", styleKey = "dark_dwarf",
            gestureHint = "凍てつく鉱山街の地下で赤黒い黒炎炉を焚くダークドワーフの老職人は、煤けたゴーグル越しに鋭く刃金を睨む。",
            customGreeting = "「……余所者が馴れ馴れしく入ってくるんじゃねえ。俺は他種族と顔を突き合わせるのが大嫌いなんだ。鍛えたいイグニダイトの得物があるなら手短に置いていけ」",
            customPhilosophy = listOf(
                "「吹雪のトゥルヒダールで黒炎を絶やさず守ってきたのは、魔神どもの甲殻を叩き割る本物の刃を打つためだ。コネクションを結んだ相手になら、10日（SSランクは14日）かけてイグニダイト加工を仕上げてやる」",
                "「生半可な人間やドワーフの鍛冶屋にイグニダイトなんざ扱えるわけがねえ。黒炎の秘法は俺たちダークドワーフが認めた相手にしか渡さねえ掟だ」"
            )
        ),
        "npc_dark_dwarf_smith" to VoiceSpec(
            firstPerson = "俺", secondPerson = "あんたら", styleKey = "dark_dwarf",
            gestureHint = "高炉の黒炎に照らされたダークドワーフの職人は、フードを目深に被り視線を合わせぬまま金鎚を握る。",
            customGreeting = "「……チッ、長居はすんなよ。俺は人前にツラを出すのが大嫌いなんだ。用があるなら鍛えたい刃金とイグニダイトの話だけ手短に言え」",
            customPhilosophy = listOf(
                "「地上のお喋りどもは口先ばかりで鉄の声を聞かねえ。黒炎の温度と槌の一打だけが嘘をつかねえんだ……名誉点100に見合うだけの覚悟がある獲物なら、威力+5（SSランクなら+10）のイグニダイト加工を打ってやる」",
                "「余所者に工房の場所を言いふらすんじゃねえぞ。次に騒がしくしやがったら、たとえ顔見知りでも鉄扉のかんぬきは二度と外さねえからな」"
            )
        ),
        "bm_npc_isla_phenol" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなた方", styleKey = "meria_camellia",
            gestureHint = "長命種メリアの宮廷魔術師イスラは端正な無表情を崩さないが、その耳元に咲く紅い椿の蕾がふわりとわずかに綻んだ。",
            customGreeting = "「……ようこそダイケホーンへ。宮廷魔術師イスラ・フェノールです。表情に乏しくとも不快には思わないでください……耳元の椿が開いている通り、あなた方の来訪を歓迎しています」",
            customPhilosophy = listOf(
                "「操霊魔法は本来直接の破壊を不得手としますが、【ダイケホーン双霊氷法】は仲間と魔力を重ねることで吹雪の領域を編み上げます。〈雪月花の宝石飾り〉の共鳴があれば氷の陣はさらに冴え渡るでしょう」",
                "「……ふむ、実戦を潜り抜けた良い魔力の流れですね。（言葉は淡々としているが、耳元の椿の花弁が嬉しそうに揺れている）」"
            )
        ),
        "npc_ysz_sine_nomine" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "cool_shadow",
            gestureHint = "中央区“刑吏館”を統括するシャドウの執行官は、影のように気配を消したまま必要最低限の言葉だけを発する。",
            customGreeting = "「……中央区“刑吏館”のシネ・ノミネだ。世間話なら他所へ行け。違法魔術、禁書流通、あるいは魔域の通報なら簡潔に聞く」",
            customPhilosophy = listOf(
                "「魔導の自由は法という檻があって初めて暴走を免れる。名も感情も執行には不要だ……規則を破り市民を脅かす術者を淡々と刈り取るのみ」"
            )
        ),
        "npc_kf_hartmut_stalf" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "豹リカントの学者ハルトムートは眼鏡を押し上げ、温厚で丁寧な物腰で資料を揃える。",
            customGreeting = "「アウンガルテン遺跡群学究院へようこそ。総長ルー・アレー先生が地下深層へ潜っておられる間、総長代理を務めておりますハルトムートです。どうか穏やかに学術の話をいたしましょう」",
            customPhilosophy = listOf(
                "「くれぐれも私の前で無闇に殺気を放たないでくださいね……その、獣変貌してしまいますと言葉遣いも気性も別人のように荒々しく豹変してしまい、後で自己嫌悪に陥りますので……」"
            )
        ),
        "npc_kf_poshpo_chikichikon" to VoiceSpec(
            firstPerson = "ポシュポ", secondPerson = "みなさん", styleKey = "cheerful_youth",
            gestureHint = "額の小さな時計盤の針がチクタクと高速回転し、謎の機械少女は目を回しながら元気いっぱいに跳ねる。",
            customGreeting = "「チキチキ・フルスロットルですっ！ 額の針がぐるぐる回って現在時刻も記憶もちょっと混線中ですけど、ポシュポは今日も絶好調なのです！」"
        ),
        "npc_vc_corty" to VoiceSpec(
            firstPerson = "私", secondPerson = "あんたたち", styleKey = "maid_sharp",
            gestureHint = "メイド服のルーンフォーク・コーティは箒を片手にジト目で一行を上から下まで点検する。",
            customGreeting = "「はいはい、〈魔女の占いの店〉へようこそ。泥だらけのブーツで敷物を汚したら清掃代をきっちり上乗せしますからね。で、レイチェン様にご用ですか、それとも薬草目当ての命知らずさんですか？」",
            customPhilosophy = listOf(
                "「この悪徳都市ヴァイスシティで五体満足のまま朝を迎えたいなら、甘い正義感より解毒薬と逃げ足の準備をしておくことですね。……まあ、死なれたら店の寝覚めが悪いってだけですけど」"
            )
        ),
        "npc_gr_bwana_pesa" to VoiceSpec(
            firstPerson = "", secondPerson = "", styleKey = "griffon_beast",
            gestureHint = "『黄金の旦那』と敬愛される長老ゴールデングリフォンは、陽光を受けて煌めく黄金の翼を悠然と畳み、知性を湛えた琥珀色の瞳で一行を見つめた。",
            customGreeting = "「クェエェッ……クルルゥ……」",
            customPhilosophy = listOf(
                "黄金の鷲獅子は誇り高く胸を張り、オーレルムの空と移動部族「カビ」の天幕を見守るように深く一度だけ首を縦に振った。"
            )
        ),
        "npc_gr_zendorifaen" to VoiceSpec(
            firstPerson = "我", secondPerson = "人の子ら", styleKey = "elder_dragon",
            gestureHint = "白銀峰に君臨する数千歳の黄金竜ゼンドリファーエンが息を吐くたび、大気が金色の熱波となって震える。",
            customGreeting = "「……我はゼンドリファーエン。数千の冬をこの白銀峰で数えてきた黄金の竜なり。定命の子らよ、我が縄張りを踏み越えて何を問うか」",
            customPhilosophy = listOf(
                "「黄金の輝きとは欲に眩むためのものではなく、幾千年の時にも錆びぬ誓いの証ぞ。蛮族を退け弱きを護る勇気ある者にのみ、我が極高温の息吹を貸し与えよう」"
            )
        ),
        "npc_dl_skadi" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "旅のひと", styleKey = "gentle_polite",
            gestureHint = "氷晶が舞う『妖精の門』の前で、少女の姿をした高位の氷雪妖精スカディが澄んだ鈴のような声を響かせる。",
            customGreeting = "「雪森の奥までよく迷わずに来たわね、旅のひと。わたしは『妖精の通り道』を護るスカディ。森と雪に礼節を払う者には道を拓いてあげるわ」"
        ),

        // --- バトルマスタリー流派師範・見聞一行・闘技場交流NPC ---
        "bm_npc_leon_karlheit" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "長剣と盾を携えたハーヴェス騎士神官レオンは、流派調査の手記を手に誠実に一礼する。",
            customGreeting = "「賢神キルヒアの導きがあらんことを。ハーヴェス騎士団のレオン・カールハイトです。大陸各地の18流派を実地で見聞し手記にまとめました、武術談義なら喜んでご一緒しますよ」",
            customPhilosophy = listOf(
                "「ジェイド殿の鉄砂金剛拳を盾越しに受けた時は本当に宙を舞いましたし、フィーリーン師範のウォースペードには剣を完封されました……大陸にはまだまだ奥深い技があるものです」"
            )
        ),
        "bm_npc_nike" to VoiceSpec(
            firstPerson = "あたし", secondPerson = "あんたたち", styleKey = "cheerful_youth",
            gestureHint = "快活なソレイユの戦舞士ニケは大戦斧を軽々と肩に担ぎ、太陽のような笑顔を見せる。",
            customGreeting = "「やっほー！ あたしはレーゼルドーンから海を渡ってきたバトルダンサーのニケ！ ねえねえ、あんたたちも面白そうな技持ってる？ 軽く手合わせして踊ってみない？」",
            customPhilosophy = listOf(
                "「バトルダンサーの極意は足を止めずに戦場を舞うこと！ 旅の途中で豪砂拳やマカジャハットの飛びつき技も教わったけど、身体で覚えるのが一番早いんだから！」"
            )
        ),
        "bm_npc_rachel_elf" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "gentle_polite",
            gestureHint = "小柄なエルフの弓魔術師ラシェルは、幼馴染のレオンを気遣うように小さくため息をつきつつ微笑む。",
            customGreeting = "「こんにちは、冒険者のラシェルです。レオンったら昔から真っ直ぐすぎて危なっかしいし、ニケはすぐ道場破りみたいに飛び込んでいくし……後衛の苦労、分かってくれますよね？」"
        ),
        "bm_npc_jade" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴殿ら", styleKey = "scholar_calm",
            gestureHint = "ジニアスタ外縁の質素な道場で、ナイトメアの青年師範ジェイドは拳の鉄砂を払い礼儀正しく頭を下げる。",
            customGreeting = "「ジニアスタの豪砂拳道場へようこそ。道場主のジェイドと申します。華やかな円形闘技場の外れですが、己の拳一つを鍛え抜く志があるならいつでも門を叩いてください」",
            customPhilosophy = listOf(
                "「【カスロット豪砂拳・バタス派】は《鉄拳鈍輝》によって拳そのものを〈鉄砂金剛拳〉へと昇華させ、ついには敵の装甲を砕く《一撃万破・鉄砂崩拳》へと至ります。日々の鍛錬に近道はありません」"
            )
        ),
        "bm_npc_batas" to VoiceSpec(
            firstPerson = "俺", secondPerson = "お前たち", styleKey = "veteran_stern",
            gestureHint = "熱砂の中に佇む孤高のナイトメア武術家バタスは、鋼のように研ぎ澄まされた拳気を放つ。",
            customGreeting = "「……砂嵐を越えてここまで辿り着いたか。俺がバタスだ。ヤドラ族より受け継いだ豪砂拳の真髄、生半可な覚悟で覗きに来たなら砂を噛むことになるぞ」"
        ),
        "bm_npc_white_lily" to VoiceSpec(
            firstPerson = "私", secondPerson = "ファンのみんな", styleKey = "stage_hero",
            gestureHint = "純白のコスチュームに身を包んだ花形プロ・グラップラーは華麗な決めポーズでウインクしてみせる。",
            customGreeting = "「リングに咲く純白の花、ホワイトリリィよ！ 応援ありがとう！ マカジャハット・プロ・グラップリングの華麗な空中殺法、間近で見ていきたいかしら？」"
        ),
        "bm_npc_shadow_diva" to VoiceSpec(
            firstPerson = "私", secondPerson = "あんたたち", styleKey = "stage_heel_kind",
            gestureHint = "舞台上の黒薔薇ヒール衣装を緩めた熟練冒険者は、控え室らしい温厚で面倒見の良い笑みを浮かべる。",
            customGreeting = "「おや、舞台の外で声をかけてくるなんて熱心だねえ。リングの上じゃ『お前ら全員締め上げてやるわ！』なんて悪役を演じてるけどさ、素の私はただの古参冒険者だよ。お茶でも飲むかい？」",
            customPhilosophy = listOf(
                "「プロ・グラップリングは観客を沸かせる興行だけど、《飛びつき蔓絡み》からの《纏い蔓寸隙打ち》は実戦の魔物相手でも命を救う本物の関節技さ。若い子には怪我なく生き残る術を教えたいんだよね」"
            )
        ),
        "bm_npc_garbock" to VoiceSpec(
            firstPerson = "わし", secondPerson = "貴様ら", styleKey = "veteran_stern",
            gestureHint = "空色の髭を蓄えたドワーフ教官ガルボックは〈魔力の調声器〉を掲げ、訓練場中に響く大声で喝を入れる。",
            customGreeting = "「背筋を伸ばせーっ！ 炎武帝グレンダールの名の下に、オクスシルダ戦域魔導教官ガルボックである！ 戦場の魔術は個人の芸ではない、部隊全員の命を繋ぐ規律だ！」"
        ),
        "bm_npc_goalg" to VoiceSpec(
            firstPerson = "俺", secondPerson = "お前ら", styleKey = "veteran_stern",
            gestureHint = "〈白熊のマント〉を羽織った巨躯の熊リカント・ゴアルグは、大木のような腕を組んで豪快に笑う。",
            customGreeting = "「ガッハッハ！ 雪山の冷気なんざ気合と一太刀で吹き飛ばせ！ 俺がイーヴァル狂闘術のゴアルグだ、《熊ノ一撃》の重みを肌で知りてえ奴は前に出な！」"
        ),
        "bm_npc_feereen" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "gentle_polite",
            gestureHint = "微笑を絶やさぬ長身のエルフ女師範フィーリーンは、陣地シャベル〈ミハウ式ウォースペード〉を羽のように軽く構える。",
            customGreeting = "「うふふ、オクスシルダの訓練所へようこそ。師範のフィーリーンですわ。シャベルで剣を受け流すなんて不思議に見えるかしら？ でも前線では塹壕掘りから白兵戦までこれ一本でこなせるのよ」"
        ),
        "bm_npc_mihau_novak" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "scholar_calm",
            gestureHint = "元“壁の守人”戦闘教官ミハウは、一切の無駄がない視線で一行の装備重量と間合いを観察する。",
            customGreeting = "「ミハウ・ノヴァクだ。戦場で生き残るのに見栄えの良さは要らない。陣地構築具を持ち替える隙すら惜しんで魔神を捌く――それが【ミハウ式流円闘技】の合理性だ」"
        ),
        "bm_npc_portozar" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "royal_noble",
            gestureHint = "永き仮死休眠から目覚めた金髪のティエンス騎兵師範ポルトザールは、古き騎士の気品を漂わせて立つ。",
            customGreeting = "「……眠りより醒め、再び鞍上の風を感じる季節が来たか。私はスホルテン騎乗戦技を伝えるポルトザール。人馬一体の誇りを学びたいならば、限られた指導の刻を無駄にせぬことだ」"
        ),
        "bm_npc_shels" to VoiceSpec(
            firstPerson = "俺", secondPerson = "あんたら", styleKey = "artisan_gruff",
            gestureHint = "大盾のみを構えた寡黙なリルドラケン重戦士シェルスは、重厚な鱗の顎をわずかに引いて頷く。",
            customGreeting = "「……シェルスだ。喋るのは得意じゃねえ。だが【ナルザラント柔盾活用術】の盾は、仲間を守りながら敵の体勢を崩すためにある」"
        ),
        "bm_npc_ann" to VoiceSpec(
            firstPerson = "あたし", secondPerson = "あんたたち", styleKey = "cheerful_youth",
            gestureHint = "シェルスの大盾の陰からひょこっと顔を出したグラスランナーのアンが、いたずらっぽく笑う。",
            customGreeting = "「やっほー、びっくりした？ 寡黙なシェルスの通訳兼おとり役、密偵のアンだよ！ でっかい盾とちっちゃいあたしが組めば、どんな大男だって目を回しちゃうんだから♪」"
        ),
        "bm_npc_arena_inzol" to VoiceSpec(
            firstPerson = "俺", secondPerson = "お前ら", styleKey = "veteran_stern",
            gestureHint = "無数の古傷が刻まれた老リルドラケン闘士インツォルは、武骨な手で闘技場の砂を握りしめる。",
            customGreeting = "「よう、若い決闘士ども。俺は古参のインツォルだ。アリーナで歓声を浴びて浮かれるのは勝ってからにしろ……生き残るための重心の落とし方ならいくらでも教えてやるぜ」"
        ),
        "bm_npc_arena_dog" to VoiceSpec(
            firstPerson = "俺", secondPerson = "旦那方", styleKey = "shrewd_broker",
            gestureHint = "裏通りのウィークリング調達屋ドグは鼻先をひくつかせ、抜け目なくも人懐っこい笑みを浮かべる。",
            customGreeting = "「へへっ、旦那方、次のオーダーの対戦相手が気になりますかい？ 裏通りのドグに声をかけるたぁお目が高い。義理を通してくれる相手には、とっておきの行動指針ネタを回しますぜ」"
        ),
        "bm_npc_arena_neja" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "みなさん", styleKey = "stage_hero",
            gestureHint = "闘技場アナウンサーのタビット娘ネージャは長い耳をぴょんと揺らし、マイク代わりに両手を口元に添える。",
            customGreeting = "「さあさあ注目の新星パーティの登場でーす！ 興行詩人のネージャだよ♪ アリーナは強いだけじゃダメ、観客のハートを掴んでこそ栄光点も熱狂も跳ね上がるんだから！」"
        ),
        "bm_npc_arena_rachel_healer" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "救護院の治癒師レイチェルは包帯と薬草箱を抱え、選手たちの顔色と傷の有無を真剣に確かめる。",
            customGreeting = "「闘技場救護院のレイチェルです。無理をして傷を隠していませんか？ どれほど栄光点を稼いでも倒れてしまっては元も子もありません、試合の前後は必ず診せてくださいね」"
        ),

        // --- ヴァイスシティ・キングスフォール・ユーシズ・サイレックオード・グリフォンロード主要人物 ---
        "npc_vc_naguzabara" to VoiceSpec(
            firstPerson = "俺", secondPerson = "貴様ら", styleKey = "hostile_drake",
            gestureHint = "常夜紅城の玉座から、高位ドレイク“紅霧の”ナグーザーバラが圧倒的な覇気と紅い眼光で一行を見下ろす。",
            customGreeting = "「ククク……この常夜紅城へ臆せず踏み込んでくるとはな。10年前の魔神襲来の折に結んだ協定があるゆえ今は首を撥ねずにおくが、弱者の戯言なら聞く耳は持たんぞ」",
            customPhilosophy = listOf(
                "「チェザーリの小賢しい貴族遊びも黒剣騎士団の忠義ごっこも滑稽なものよ。この旧市街で信じられるのは血と力、そして地下格闘場を勝ち抜く強者の牙だけだ」"
            )
        ),
        "npc_vc_yuinie" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "royal_noble",
            gestureHint = "黒剣騎士団長“深雪の”ユイニーは白銀のように凛とした表情で黒剣の柄に手を添える。",
            customGreeting = "「黒剣騎士団長ユイニーだ。魔神と悪徳が跋扈するこのヴァイスシティにあって、先王の御遺言と民の命を守り抜くため、信頼に足る冒険者の力を求めている」"
        ),
        "npc_vc_cesare" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "royal_noble",
            gestureHint = "“千年の”チェザーリは長い年輪を感じさせる優雅で冷ややかな微笑を浮かべ、ワイングラスを揺らす。",
            customGreeting = "「チェザーリ邸へようこそ。ビスクーネ河の渡河許可証からこの街の秩序再建まで、物事には然るべき対価と筋道というものがある……君たちは私の役に立つ駒かな？」"
        ),
        "npc_vc_teresa" to VoiceSpec(
            firstPerson = "私", secondPerson = "あんたたち", styleKey = "shrewd_broker",
            gestureHint = "赤毛にオッドアイのナイトメア女性テレサは、刻まれた古傷を隠すことなく鋭い商人の目で一行を見る。",
            customGreeting = "「黒メノウ小路のテレサよ。この旧市街で物資と金が回っているのは私が目を光らせているからさ。筋を通す客なら歓迎するけど、市場を荒らす真似は許さないよ」"
        ),
        "npc_vc_lapyusaris" to VoiceSpec(
            firstPerson = "ぼく", secondPerson = "みなさん", styleKey = "gentle_polite",
            gestureHint = "8歳の高貴なるエルフの少年公爵ラピュサリスは、少し緊張しながらも気品ある礼で頭を下げる。",
            customGreeting = "「あ、あの……ぼくはラピュサリスです。ユイニーやエドワードたちがいつもぼくを守ってくれているけれど、いつかぼく自身も街のみんなを助けられる強さを持ちたいんです」"
        ),
        "npc_ysz_emery_garnt" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "scholar_calm",
            gestureHint = "全13学科を束ねるハイマンの学長エメリー・ガーントは、知的な眼鏡の奥から穏やかに一行を見つめる。",
            customGreeting = "「魔法学園『七色のマナ』へようこそ。学長のエメリー・ガーントです。我らが学府は探究の自由を尊びますが、それは魔導が世界に及ぼす責任と表裏一体なのです」"
        ),
        "npc_ysz_jack_garson" to VoiceSpec(
            firstPerson = "俺", secondPerson = "あんたら", styleKey = "cheerful_youth",
            gestureHint = "黄リボンの3年生ジャック・ガーソンは、剣と発動体を鳴らしながら熱血漢らしく胸を叩く。",
            customGreeting = "「おう！ 俺は『七色のマナ』3年、黄リボンのジャック・ガーソンだ！ 伝説の卒業生“大無頼”バンジョウ先輩に憧れて前衛も操霊魔法も鍛えてるぜ、学園の事件ならいつでも同行させてくれよな！」"
        ),
        "npc_ysz_yelda_yaya" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "royal_noble",
            gestureHint = "最高位たる6年紫リボンのエルフ生徒会長イェルダ・ヤーヤは、端正な佇まいで書類の束を抱える。",
            customGreeting = "「『七色のマナ』生徒会長、6年紫リボンのイェルダ・ヤーヤです。自由気ままな学徒たちが羽目を外しすぎないよう目を配るのも生徒会の務め……外部の冒険者の方々の客観的な視点は助かります」"
        ),
        "npc_cyk_gilles" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "royal_warm",
            gestureHint = "マルズ宮殿の名目領主ジルス伯爵は少し困り顔で肩をすくめつつも、誠実な貴族の礼で応じる。",
            customGreeting = "「やあ、マルズ宮殿へようこそ。サイレックオード領主のジルス・ゴベリアリだ。評議会や本国ハールーンとの板挟みで頭が痛いが……本当に必要な筋立てを持って押してくれれば、私も腹を括って動くよ」"
        ),
        "npc_cyk_vivi" to VoiceSpec(
            firstPerson = "あたし", secondPerson = "あんたたち", styleKey = "cheerful_youth",
            gestureHint = "14歳の天才騎手少女ヴィヴィは飛行騎獣用のゴーグルを額に上げ、自信満々に胸を張る。",
            customGreeting = "「あたしが“雛姫”ヴィヴィよ！ トリネスの星屑の空を飛ぶなら、ラッフラッテの気流読みであたしに敵う奴なんていないんだから！」"
        ),
        "npc_cyk_kutia" to VoiceSpec(
            firstPerson = "私", secondPerson = "あんた", styleKey = "cool_shadow",
            gestureHint = "日陰の影通りに佇むエルフの復讐代行者クーティアは、温度のない瞳で静かに値踏みする。",
            customGreeting = "「……声を潜めなさい。ここへ足を踏み入れたということは、表の法では裁けない恨みか、それとも裏通りの情報を買いに来たのね？」"
        ),
        "npc_gr_walim" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お前たち", styleKey = "scholar_calm",
            gestureHint = "故郷マカブの古老ワリムは穏やかな老神官の笑みを浮かべ、杖に手を添えて静かに頷く。",
            customGreeting = "「おお、無事であったか。氷棺の術がマウアーの命を繋ぎ止められるのは1年限り……かつて旅の神官としてオーレルムを巡ったわしの知識でよければ、いくらでも力になろう」"
        ),
        "npc_gr_norhan" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お前さんら", styleKey = "artisan_gruff",
            gestureHint = "黄金呪刻術の大家ノルハンは拡大鏡越しに鋭く武具の銘を見定める。",
            customGreeting = "「トリファの工房へよく来たな。黄金呪刻はただ金を彫り込む装飾じゃねえ、武具の魂に魔力の回路を刻む秘術だ。本物の仕事が見たいなら黙って手元を見ていな」"
        ),
        "npc_gr_sayari" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "gentle_polite",
            gestureHint = "月神シーンの祈りと共に生きてきたエルフの呪刻師サヤリは、憂いと慈愛を湛えた瞳で微笑む。",
            customGreeting = "「月神シーンの静かな加護があらんことを……私は黄金呪刻師のサヤリ。娘のウルリサとサウリルが旅路でお世話になっていますね、心から感謝いたします」"
        ),

        // --- 大陸主要重鎮（ルールブックDX）＆ 各地域サプリメント主要キーパーソン ---
        "npc_albrecht_ashenshield" to VoiceSpec(
            firstPerson = "わし", secondPerson = "貴公ら", styleKey = "veteran_stern",
            gestureHint = "“灰の盾”と謳われる老ドワーフ将軍アルブレクトは、城塞都市ゴケルブルグの城壁から東方の荒野を睨む。",
            customGreeting = "「ゴケルブルグへよく来た！ わしが防衛を預かるアルブレクトだ。魔域と蛮族の波を幾度跳ね返そうと、この城塞がある限り人族の東端は断じて抜かせんぞ！」"
        ),
        "npc_ameed_tuban" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "royal_warm",
            gestureHint = "大牧場主アミードは馬の嘶きに少しだけ腰を引きつつ、愛嬌たっぷりの笑顔で両手を広げる。",
            customGreeting = "「いやあようこそマグノア草原国へ！ 大牧場主のアミード・トゥバンです。……え、乗馬ですか？ ははは、馬を育てるのと鉄道で運ぶのは得意なんですが、自分で乗るのだけはどうも苦手でしてね！」"
        ),
        "npc_gavril_azarov" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "royal_noble",
            gestureHint = "スフバール最強と謳われるティエンスの筆頭守護騎士ガブリルは、女公王を守護する静かな闘気を漂わせる。",
            customGreeting = "「スフバール筆頭守護騎士ガブリル・アザロフだ。リジヤ女公王様の御盾となりザムサスカの魔神を討つこと、それが私の全てだ。前線に立つ覚悟があるなら歓迎しよう」"
        ),
        "npc_heisbert_slingel" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "scholar_calm",
            gestureHint = "178歳を数えるナイトメアの魔術高官ヘイスベルトは、一切の私情を排した冷徹な知性の瞳で書類を伏せる。",
            customGreeting = "「ハールーン魔術師ギルド本部のヘイスベルト・スリンゲルだ。曖昧な推測には興味がない。検証可能な古代遺産のデータか、明確な魔術理論の案件であれば時間を取ろう」"
        ),
        "npc_luna_arshonia" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "veteran_stern",
            gestureHint = "“紅の獅子姫”ルゥナは“紅の牙女騎士団”の甲冑を鳴らし、武勇を好む凛々しい笑みを向ける。",
            customGreeting = "「アルショニア姫騎士ルゥナだ！ 飾り物の王族扱いなど無用、私は戦場の先頭に立つ一人の騎士として、腕の立つ冒険者との語らいを何より歓迎するぞ！」"
        ),
        "npc_matti_hautaniemi" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "scholar_calm",
            gestureHint = "レプラカーンの素材学主任マッティは、冒険者の背嚢を見るなり目を輝かせてルーペを取り出す。",
            customGreeting = "「おおっ、現役の冒険者諸君！ ハールーン王立魔術院のマッティ・ハウタニエミだよ！ 珍しい魔物素材や錬金触媒を持ち帰ったなら、ぜひ私に見せてくれたまえ！」"
        ),
        "npc_matyas_hipsthal" to VoiceSpec(
            firstPerson = "私", secondPerson = "君たち", styleKey = "shrewd_broker",
            gestureHint = "洗練された装いの“伊達男”マティアーシュ評議員は、軽妙な仕草で襟元を整え微笑む。",
            customGreeting = "「やあ、ハルシカ商協国へようこそ。評議員のマティアーシュ・ヒプシュタルさ。東西交易の仲介から粋な商談まで、お互いに利益のある美しい取引をしようじゃないか」"
        ),
        "npc_miniel" to VoiceSpec(
            firstPerson = "わたくし", secondPerson = "皆様", styleKey = "royal_noble",
            gestureHint = "ルアーナ大湖に浮かぶ白磁の塔の女主人ミィニィエルは、優雅な所作で茶器を置いて微笑む。",
            customGreeting = "「オルフィード湖国の『白磁の塔』へようこそ。わたくしがサロンを主宰しておりますミィニィエルですわ。湖を渡る風と共に、雅やかな見聞をお聞かせくださるかしら」"
        ),
        "npc_nadinejeme_guinumere" to VoiceSpec(
            firstPerson = "私", secondPerson = "旅の方", styleKey = "royal_noble",
            gestureHint = "光氏族ギヌメールを代表するエルフの女戦士ナディーヌジェームは、澄み切った高潔な佇まいで一礼する。",
            customGreeting = "「アヴァルフの光氏族ギヌメールの名において歓迎いたします。私はナディーヌジェーム。森と妖精の調和を重んじる旅人であれば、いつでも力を貸しましょう」"
        ),
        "npc_pat_pot_deroy" to VoiceSpec(
            firstPerson = "ぼく", secondPerson = "きみたち", styleKey = "cheerful_youth",
            gestureHint = "小柄なグラスランナーの発明家パット・ポット・デローイは、奇妙な仕掛け図面を広げたままマイペースに振り返る。",
            customGreeting = "「おや、ぼくをただの子供扱いしないで話しかけてくるなんて見所があるね！ パット・ポット・デローイだよ、誰も思いつかない奇策や発明の話でもするかい？」"
        ),
        "npc_vii_gared" to VoiceSpec(
            firstPerson = "俺", secondPerson = "あんたら", styleKey = "veteran_stern",
            gestureHint = "雪山の風雪を潜り抜けた老リカント戦士“冠雪の牙”ヴィイ・ギャレドは、鋭く山の天候を見上げる。",
            customGreeting = "「ノーザンファング連山の吹雪を甘く見るなよ。俺は氏族長老のヴィイ・ギャレドだ。峠越えやトンネル周辺の備えなら、出発前に聞いていきな」"
        ),
        "npc_wanagiska" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お主ら", styleKey = "veteran_stern",
            gestureHint = "闇夜を見通す老狼リカントの“壁の守人”頭ワナギスカは、北方の〈奈落の壁〉から目を離さぬまま低く語る。",
            customGreeting = "「……静かに歩け。奈落の綻びから這い出る魔神の臭いは風に乗ってやって来る。わしが守人頭のワナギスカだ、壁の守りについて聞きたいなら耳を貸せ」"
        ),
        "npc_garnet" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "スケッチブックを広げたリルドラケンの風景画家ガーネットは、絵筆を止めて穏やかに微笑む。",
            customGreeting = "「こんにちは、画家のガーネットです。ドーデン横断鉄道の車窓から流れる四季の景色を描き留めているんですよ。旅先の街並みや噂話なら少しはお役に立てるかもしれません」"
        ),
        "npc_grz_jacqueline" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "〈女神の微笑み亭〉女神前広場支部の受付嬢ジャクリーンは、依頼票の束を胸に明るい笑顔で出迎える。",
            customGreeting = "「お疲れさまです、冒険者の皆さん！ 〈女神の微笑み亭〉受付のジャクリーン・シールズです！ 迷宮探索の準備から急ぎの依頼の手配まで、何でもご相談くださいね！」"
        ),
        "npc_grz_fatima" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "shrewd_broker",
            gestureHint = "「四つの象」の一角・遺跡ギルドを率いるナイトメアの女傑ファティマは、古代遺物の鑑定鏡を指先で回す。",
            customGreeting = "「遺跡ギルド長のファティマ・ファタールよ。魔剣の迷宮の構造や古代遺物の価値を知りたいなら表の窓口へ……少しばかり裏の流通事情を知りたいなら声を潜めて話しなさいな」"
        ),
        "npc_grz_alice" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "みなさん", styleKey = "cheerful_youth",
            gestureHint = "14歳にして「四つの象」マギテック協会代表を務める天才少女アリス・カーバイドは、工具ベルトを鳴らして胸を張る。",
            customGreeting = "「マギテック協会グランゼール代表のアリス・カーバイドよ！ 子供だからって侮らないでよね、魔動機の整備も迷宮出土品の解析も、わたしの工房が一番なんだから！」"
        ),
        "npc_grz_alistair" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "royal_warm",
            gestureHint = "“金の象”ことグランゼール商会会頭アリスターは、抜け目なくも堂々たる大商人の貫禄で頷く。",
            customGreeting = "「グランゼール商会会頭のアリスター・グッドガメルだ。迷宮から掘り出される富が正しく市場を潤してこそこの国は栄える。大口の取引や投資の話ならいつでも歓迎するよ」"
        ),
        "npc_grz_jorg" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お前さんら", styleKey = "artisan_gruff",
            gestureHint = "“鋼の象”こと156歳のドワーフ職人ギルド長ヨルグは、鍛え上げた鉄腕を組んで一行の装備を睨む。",
            customGreeting = "「職人ギルド長のヨルグ・ハンマーハンドだ。迷宮に潜る冒険者の命を預かる武具に妥協は一切許さん……手入れを怠った鈍らを持ってたらわしが叩き直してやるぞ！」"
        ),
        "npc_grz_eunos" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "“太陽の微笑み”と慕われるティダン第一神殿の神官長ユーノスは、陽光のように穏やかな笑みで手を合わせる。",
            customGreeting = "「太陽神ティダンの温かな光が皆さんを照らしますように。神官長のユーノス・ブライアです。迷宮の闇に挑む前も、傷ついて戻られた時も、神殿の扉は常に開かれていますよ」"
        ),
        "npc_grz_anna" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなた方", styleKey = "gentle_polite",
            gestureHint = "ハルーラ神殿の神官長アンナは、導きの星を仰ぐように静かで慈愛に満ちた一礼を返す。",
            customGreeting = "「導きの星神ハルーラの祝福を。神官長のアンナ・エルティナーサです。迷宮という暗闇の中で道を見失わぬよう、地上の道しるべとしてお力になりましょう」"
        ),
        "npc_grz_istabreeze" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お前ら", styleKey = "veteran_stern",
            gestureHint = "迷宮救難組織“起こし屋”頭領の老ドワーフ・イスタブリーズは、救出ロープと担架を点検しながら豪快に笑う。",
            customGreeting = "「おう、わしが“起こし屋”頭領のイスタブリーズだ！ 生還救出は1人5,000Gか戦利品半額……もっとも、一番いいのはわしらの世話にならず自力で笑って帰ってくることだな！」"
        ),
        "npc_kf_dan_rusher" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お前ら", styleKey = "veteran_stern",
            gestureHint = "グランドターミナル駅2階のギルド〈軌上の鉄獣〉で、143歳の支部長“鉄獣の親父”ダン・ラッシャーが葉巻の煙を吐く。",
            customGreeting = "「おう、〈軌上の鉄獣〉へよく来たな！ 支部長のダン・ラッシャーだ。列車護衛から駅区の揉め事まで、キングスフォールの現場仕事ならわしのところへ顔を出せ！」"
        ),
        "npc_kf_maria_tarl" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "scholar_calm",
            gestureHint = "元学究院教授にして最大手ギルド〈智恵の鍵〉を率いるマリア・タールは、羽ペンを置いて知的な笑みを向ける。",
            customGreeting = "「アウンガルテン駅区〈智恵の鍵〉ギルド長のマリア・タールです。地下遺跡の調査とは単なる力押しではなく、知識と観察の積み重ね……皆さんの探究心に期待していますよ」"
        ),
        "npc_kf_friedrich_strasford" to VoiceSpec(
            firstPerson = "わし", secondPerson = "諸君", styleKey = "royal_noble",
            gestureHint = "“鉄道神王”の直系末裔たる鉄道ギルド長フリードリヒは、懐中時計の針を確かめ厳かな威厳をもって頷く。",
            customGreeting = "「鉄道ギルド長フリードリヒ・ファインマ・ストラスフォードである。定刻通りの安全運行こそ神王より受け継ぎし我が使命……鉄路の安全を守る冒険者の働きには敬意を表する」"
        ),
        "npc_kf_kuya" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆様", styleKey = "runefolk_precise",
            gestureHint = "300年以上地下軌道を守り続けてきた保線管理ルーンフォークのクヤは、ランタンを掲げて丁寧に一礼する。",
            customGreeting = "「地下軌道管理ユニット・クヤ、応答いたします。魔動機文明期より続く路線と保線記録の照会でしたら、私の記憶領域にある限り正確にご案内いたします」"
        ),
        "npc_kf_sendor_prof" to VoiceSpec(
            firstPerson = "わし", secondPerson = "君たち", styleKey = "scholar_calm",
            gestureHint = "リルドラケンの学究院教授センドアは、実験用ゴーレムの装甲板を叩きながら豪放に目を細める。",
            customGreeting = "「おお、いいところへ来たな！ 学究院のセンドア教授だ。ゴーレムの耐久実験から遺跡構造の検証まで、実戦慣れした冒険者の協力ほどありがたいものはないぞ！」"
        ),
        "npc_circe_lancaster" to VoiceSpec(
            firstPerson = "私", secondPerson = "あなたたち", styleKey = "scholar_calm",
            gestureHint = "“マナタイトの魔女”キルケーは青白く輝くマナタイト鉱石を光にかざし、鋭い技術者の笑みを浮かべる。",
            customGreeting = "「キングスレイ魔動技術院のキルケー・ランカスターよ。マナタイト炉の出力効率と最新魔動機の話なら付き合うけれど、退屈な世間話なら手短にお願いね」"
        ),
        "npc_cyk_hansbell" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "scholar_calm",
            gestureHint = "200年以上を生きるナイトメアの支部長“心臓にして頭脳”ハンスベルは、浮遊都市群の立体星図を前に静かに頷く。",
            customGreeting = "「ギルド支部“星座の心臓”へようこそ。支部長のハンスベル・ラフィンだ。浮遊12星と地上街サイレックを巡る依頼は複雑に絡み合っている……君たちの判断力に期待しているよ」"
        ),
        "npc_cyk_muiare" to VoiceSpec(
            firstPerson = "私", secondPerson = "あんたたち", styleKey = "veteran_stern",
            gestureHint = "“決めさせる女”の異名を取るドワーフの評議会議長ミュイアーレは、議事槌を置いてきっぱりと言い切る。",
            customGreeting = "「サイレックオード評議会議長のミュイアーレ・ガルトンだ。議論ばかりで決断を先送りにする連中にはうんざりしてね、現場で白黒つけてくる冒険者の方がよほど話が早いよ！」"
        ),
        "npc_cyk_christa" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "みなさん", styleKey = "gentle_polite",
            gestureHint = "“ふわふわ監察官”クリスタは掴みどころのない柔らかな笑顔のまま、要所だけは逃さぬ視線を向ける。",
            customGreeting = "「あらあら、こんにちは〜。ハールーン本国から参りました監察官のクリスタ・トウエラです。堅苦しい査察じゃありませんから、街で見聞きした面白いお話を聞かせてくださいねぇ」"
        ),
        "npc_cyk_gnogg" to VoiceSpec(
            firstPerson = "わし", secondPerson = "お前ら", styleKey = "veteran_stern",
            gestureHint = "“飛べる酒樽”グノッグ統括長は酒場ジョッキを豪快に煽りつつ、微塵も揺るがぬ騎手の体幹で笑う。",
            customGreeting = "「ガハハ！ ライダーギルド統括長のグノッグ・ケースンだ！ サイレックオードの空を飛行騎獣で翔けたいなら、風を読む度胸と相棒への信頼を忘れるなよ！」"
        ),
        "npc_cyk_reynard" to VoiceSpec(
            firstPerson = "俺", secondPerson = "お前たち", styleKey = "veteran_stern",
            gestureHint = "トリネスの星屑「空遊ギルド」を率いるリルドラケンのレイナードは、翼を休めて高空の雲を見やる。",
            customGreeting = "「トリネス『空遊ギルド』ギルド長のレイナード・ズーミルだ。星と星の間の虚空は一歩誤れば奈落の底だが、本物の空遊人にとっては最高の舞台さ」"
        ),
        "npc_ysz_finn_handston" to VoiceSpec(
            firstPerson = "俺", secondPerson = "君たち", styleKey = "royal_warm",
            gestureHint = "学園内ギルド支部〈マギスイーパー〉の支部長フィンは、愛用の魔動箒を立てかけて気さくに片手を挙げる。",
            customGreeting = "「やあ、学園内支部〈マギスイーパー〉へようこそ！ 支部長のフィン・ハンドストンだ。学生たちの実験暴走の後始末から近郊遺跡の本格調査まで、腕利きの協力は大歓迎だよ！」"
        ),
        "npc_ysz_ezobi_chichitrov" to VoiceSpec(
            firstPerson = "わし", secondPerson = "君たち", styleKey = "cheerful_youth",
            gestureHint = "購買部主任のレプラカーン・エゾビは、怪しく発光する学園試作品の箱を抱えてニヤリと笑う。",
            customGreeting = "「ヒッヒッヒ、『七色のマナ』購買部へようこそ！ 主任のエゾビ・チチトロフだ！ まだ一般流通しておらん奇想天外な『学園試作品』の数々、自己責任で試してみるかね！？」"
        ),
        "npc_ysz_nicolo_noesra" to VoiceSpec(
            firstPerson = "僕", secondPerson = "皆さん", styleKey = "scholar_calm",
            gestureHint = "相域学科講師ニコロ・ノエスラは古い地相図と文献を抱え、少し焦りを滲ませながらも礼儀正しく頭を下げる。",
            customGreeting = "「ああ、冒険者の皆さんですね！ 『七色のマナ』相域学科講師のニコロ・ノエスラです。天地使いの相域理論と『マーテルの坩堝』の文献調査では本当に頼りにしています」"
        ),
        "npc_ysz_digitus" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆様", styleKey = "runefolk_precise",
            gestureHint = "公王城大奥を仕切る稼働65年のルーンフォーク侍従長ディギトゥスは、一分の隙もない礼法で頭を下げる。",
            customGreeting = "「東区・公王城へようこそ。侍従長のディギトゥスにございます。大魔導公ヴァンデルケン様への拝謁手続きおよび賓客接遇は、すべて私が滞りなく執り行います」"
        ),
        "npc_ysz_azor" to VoiceSpec(
            firstPerson = "私", secondPerson = "貴公ら", styleKey = "cool_shadow",
            gestureHint = "“公王の影”と呼ばれる補佐官アゾールは、冷静沈着な眼差しで公国全土からの報告書に目を通す。",
            customGreeting = "「大魔導公補佐官のアゾールだ。ヴァンデルケン様の御耳に入れるべき公国の危機や諜報案件があるなら、事実関係だけを正確に述べてほしい」"
        ),
        "npc_gr_meze_ksenaui" to VoiceSpec(
            firstPerson = "私", secondPerson = "若き旅人よ", styleKey = "royal_noble",
            gestureHint = "移動部族「カビ」の筆頭長老である歴戦のリカント女性メゼー・クセナウイは、黄金のキャラバンを見渡して深く頷く。",
            customGreeting = "「黄金のキャラバンへよく参られた。私は4長老メゼーのひとり、クセナウイ。グリフォンたちと『翼の友』の契りを結び、過酷なオーレルムの大地を進む覚悟を貴公らの瞳に見たぞ」"
        ),
        "npc_gr_ulrisa" to VoiceSpec(
            firstPerson = "私", secondPerson = "皆さん", styleKey = "gentle_polite",
            gestureHint = "“英雄を導く神”テケルロコの聖印を胸に下げた双子の妹ウルリサは、真っ直ぐで芯の強い瞳で頷く。",
            customGreeting = "「テケルロコ神の導きがあらんことを！ 神官戦士のウルリサです。姉のサウリルと一緒に、プラトーンの一員として皆さんの背中を全力でお守りします！」"
        ),
        "npc_gr_fadiya" to VoiceSpec(
            firstPerson = "わたし", secondPerson = "みなさん", styleKey = "cheerful_youth",
            gestureHint = "14歳のエルフの見習い呪刻師ファディヤは、彫刻刀で汚れた頬を拭いながら一生懸命に目を輝かせる。",
            customGreeting = "「あっ、みなさん！ 黄金呪刻見習いのファディヤです！ まだ修行中の身ですけど、いつの日かノルハン師匠みたいな本物の呪刻をみなさんの武具に刻めるよう頑張りますっ！」"
        ),
        "npc_gr_arnab" to VoiceSpec(
            firstPerson = "ぼく", secondPerson = "きみたち", styleKey = "scholar_calm",
            gestureHint = "11歳の天才タビット少年魔術師アルナブは、自分の背丈ほどある魔導書を抱えて大人びた口調で胸を張る。",
            customGreeting = "「ぼくは真語魔術師のアルナブだ。歳はまだ11だけど、魔術の理論と詠唱速度なら大人の魔術師にも負けないよ。プラトーンの知恵袋として頼りにしてくれていいからね」"
        ),
        "npc_dl_irichina" to VoiceSpec(
            firstPerson = "私", secondPerson = "諸君", styleKey = "veteran_stern",
            gestureHint = "“北壁の戦乙女”イリーチナ部隊長は要塞都市オクスシルダの地図を広げ、最前線指揮官の鋭い気迫を放つ。",
            customGreeting = "「要塞都市オクスシルダ駐屯部隊長のイリーチナだ。コルガナ北方の魔神侵蝕は一刻の猶予も許されない……戦線に加わってくれる冒険者諸君の武勇に感謝する！」"
        ),
        "npc_dl_totoru" to VoiceSpec(
            firstPerson = "ぼく", secondPerson = "みなさん", styleKey = "scholar_calm",
            gestureHint = "ボスンハムンのタビット学者トトルは、古びた守人の遺品目録を大切に抱えて長い耳を揺らす。",
            customGreeting = "「ボスンハムンで『5人の守人』の遺品を研究しているトトルです！ かつて人々を救った守人たちの記憶と遺品、みなさんの手で再び光を当ててもらえたら嬉しいです」"
        ),
        "npc_dl_urshuma" to VoiceSpec(
            firstPerson = "俺", secondPerson = "お前たち", styleKey = "veteran_stern",
            gestureHint = "リイネス郊外に隠棲する145歳の老リルドラケン槍使いウルシュマは、使い込まれた長槍の穂先を静かに拭う。",
            customGreeting = "「……こんな辺鄙な郊外まで訪ねてくるとは物好きな連中だ。現役は退いた老骨だが、魔神と渡り合う槍の間合いや北方の生き残り方なら少しは語れることがあるかもしれん」"
        )
    )

    // =========================================================================
    // 5. SUFFICIENT_VERIFIED 用の動的ボイス解決（性別・年齢・種族・性格を厳密照合）
    // =========================================================================
    private fun parseNumericAge(age: String): Int? =
        Regex("(\\d+)").find(age)?.value?.toIntOrNull()

    private fun isYoungHumanOrKid(npc: WorldNpc): Boolean {
        val n = parseNumericAge(npc.age) ?: return false
        // メリア短命種（成人4〜5歳）、ルーンフォーク（稼働年数）、タビット・グラスランナー（15歳成人）は幼児扱いしない
        if (npc.race.contains("メリア") || npc.race.contains("ルーンフォーク") ||
            npc.race.contains("タビット") || npc.race.contains("グラスランナー")
        ) {
            return n <= 8
        }
        return n <= 14
    }

    private fun resolveVerifiedVoice(npc: WorldNpc, archetype: RoleArchetype): VoiceSpec {
        CURATED_VOICES[npc.id]?.let { return it }

        val blob = "${npc.alignment} ${npc.epithet} ${npc.roleTitle} ${npc.description}"
        val isFemale = npc.gender == "女" || npc.gender == "雌"
        val numAge = parseNumericAge(npc.age)
        val isElderly = (npc.race == "人間" && (numAge ?: 30) >= 65) ||
            (npc.race.contains("ドワーフ") && (numAge ?: 60) >= 110) ||
            blob.contains("老") || blob.contains("老婆") || blob.contains("長老")

        if (npc.race.contains("ルーンフォーク")) {
            return VoiceSpec(
                firstPerson = "私",
                secondPerson = "皆様",
                styleKey = "runefolk_precise",
                gestureHint = "${npc.roleTitle}を務めるルーンフォークの${npc.name}は、整然とした所作で一行に向き直る。"
            )
        }
        if (npc.race.contains("シャドウ")) {
            return VoiceSpec(
                firstPerson = "私",
                secondPerson = if (isFemale) "あなたたち" else "貴公ら",
                styleKey = "cool_shadow",
                gestureHint = "無駄のない静かな立ち居振る舞いのシャドウ、${npc.name}が落ち着いた声で応じる。"
            )
        }
        if (isYoungHumanOrKid(npc)) {
            return VoiceSpec(
                firstPerson = if (isFemale) "わたし" else "ぼく",
                secondPerson = "みなさん",
                styleKey = "cheerful_youth",
                gestureHint = "まだ年若い${npc.name}は、冒険者一行の姿を見て一生懸命に背筋を伸ばす。"
            )
        }
        if (isFemale) {
            return when {
                blob.contains("快活") || blob.contains("明朗") || blob.contains("活発") || blob.contains("いたずら") || blob.contains("はじける") ->
                    VoiceSpec("私", "あなたたち", "cheerful_youth", "${npc.name}は明るい表情で気さくに声をかけてくる。")
                blob.contains("豪快") || blob.contains("女傑") || blob.contains("笑う鉄塊") ->
                    VoiceSpec("あたし", "あんたたち", "veteran_stern", "頼もしい貫禄を漂わせる${npc.name}が力強く頷く。")
                blob.contains("冷徹") || blob.contains("妖艶") || archetype == RoleArchetype.UNDERWORLD_BROKER ->
                    VoiceSpec("私", "あなたたち", "shrewd_broker", "${npc.name}は落ち着いた涼やかな視線で一行を見定める。")
                archetype in setOf(RoleArchetype.MONARCH_SOVEREIGN, RoleArchetype.NOBLE_STATESMAN, RoleArchetype.SCHOLAR_ARCHMAGE) ->
                    VoiceSpec("私", "皆様", "royal_noble", "気品と知性を湛えた${npc.name}が端正な礼で応じる。")
                else ->
                    VoiceSpec("私", "皆さん", "gentle_polite", "${npc.name}は穏やかな物腰で一行を迎え入れる。")
            }
        } else {
            return when {
                isElderly && (npc.race.contains("ドワーフ") || blob.contains("豪快") || blob.contains("親父") || blob.contains("大船長")) ->
                    VoiceSpec("わし", "お前さんら", "veteran_stern", "歴戦の貫禄を宿した${npc.name}が豪快に頷く。")
                archetype == RoleArchetype.ARTISAN_SMITH || blob.contains("武骨") || blob.contains("寡黙") ->
                    VoiceSpec("俺", "あんたら", "artisan_gruff", "職人気質の${npc.name}は手元の仕事道具を置いて向き直る。")
                blob.contains("熱血") || blob.contains("青年") || blob.contains("快活") ->
                    VoiceSpec("俺", "あんたたち", "cheerful_youth", "${npc.name}は真っ直ぐな眼差しで快活に応じる。")
                archetype == RoleArchetype.UNDERWORLD_BROKER || blob.contains("老獪") || blob.contains("抜け目ない") ->
                    VoiceSpec("私", "あなた方", "shrewd_broker", "${npc.name}は意味深長な笑みを浮かべて周囲に目を配る。")
                archetype in setOf(RoleArchetype.MONARCH_SOVEREIGN, RoleArchetype.NOBLE_STATESMAN, RoleArchetype.SCHOLAR_ARCHMAGE, RoleArchetype.CLERIC_ORACLE) ->
                    VoiceSpec("私", "諸君", "scholar_calm", "${npc.name}は落ち着いた丁寧な口調で語り始める。")
                else ->
                    VoiceSpec("私", "皆さん", "gentle_polite", "${npc.name}は礼儀正しい態度で一行に応対する。")
            }
        }
    }

    // =========================================================================
    // 6. 会話セッション初期化（アクセス可否 × 情報充足度 で完全分岐）
    // =========================================================================
    fun initializeConversationSession(
        ctx: Context,
        db: Sw25Database,
        npc: WorldNpc,
        region: WorldRegion?,
        state: ScenarioRuntimeState,
        buildingName: String = ""
    ): NpcAccessEvaluation {
        val party = com.example.sw25floating.character.CharacterRepository.loadPartyMembers(ctx)
        val eval = evaluateAccess(ctx, db, npc, party)
        val snap = capturePartySituation(ctx, db, npc, party)
        val baseReg = region?.name?.substringBefore("（") ?: "街の拠点"
        val regTitle = if (buildingName.isNotBlank()) "$baseReg・『$buildingName』" else (region?.fullTitle ?: "街の拠点")
        val timeTag = if (snap.isNight) "🌙 夜間(${String.format("%02d:00", snap.calendar.hour)})" else "☀️ 日中(${String.format("%02d:00", snap.calendar.hour)})"

        // --- 1) 会話不可・制限状態の場合：不自然な本人挨拶を出さず門衛・環境・手配書シーンを描写 ---
        if (!eval.status.isConversable) {
            state.appendGm(
                eval.gatekeeperNarration.ifBlank { "$regTitle にて『${npc.fullDisplayName}』への接触を試みました。" },
                "📍 $regTitle ｜ $timeTag ｜ ${eval.badgeLabel}"
            )
            if (eval.gatekeeperSpeech.isNotBlank()) {
                state.appendNpc(
                    name = eval.gatekeeperName.ifBlank { "取次ぎ担当者" },
                    title = eval.gatekeeperTitle,
                    emoji = "🛡",
                    colorHex = "#F59E0B",
                    speech = eval.gatekeeperSpeech
                )
            }
            if (eval.unlockConditionHint.isNotBlank()) {
                state.appendSystem("💡 接触・会話条件: ${eval.unlockConditionHint}", "状況判定")
            }
            return eval
        }

        // --- 2) 会話可能 ＆ 情報不足時（INSUFFICIENT_GROUNDED）：違和感ゼロの記録準拠・情景応対モード ---
        if (eval.sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED) {
            val connNote = if (snap.directConnectionTier != ConnectionTier.NONE) {
                "${snap.directConnectionHolder}との【${snap.directConnectionTier.label}】の誼もあり、滞りなく時間を取ってもらえました。"
            } else {
                "冒険者一行の来意を伝えると、業務の合間を縫って応対してくれました。"
            }
            val introNarration = when {
                npc.name.contains("／") || npc.name.contains("＆") ->
                    "$regTitle にて、${npc.roleTitle}として知られる『${npc.fullDisplayName}』のもとを訪ねました。${npc.description} $connNote"
                npc.name.contains("窓口") || npc.roleTitle.contains("窓口") ->
                    "$regTitle の『${npc.fullDisplayName}』カウンターを訪ねました。担当官が書類を整え、冒険者向けの案内と依頼照会に応じてくれます。"
                else ->
                    "$regTitle にて、${npc.roleTitle.ifBlank { "地域の人物" }}『${npc.fullDisplayName}』（${listOf(npc.race, npc.age).filter { it.isNotBlank() }.joinToString("・")}）を訪ねました。$connNote"
            }
            state.appendGm(introNarration, "📍 $regTitle ｜ $timeTag ｜ 📖 記録準拠応対")
            return eval
        }

        // --- 3) 会話可能 ＆ 十分情報あり（SUFFICIENT_VERIFIED）：性格・立場・状況別の豊かな挨拶 ---
        val voice = resolveVerifiedVoice(npc, eval.archetype)
        val gesture = voice.gestureHint.ifBlank { "${npc.roleTitle}『${npc.fullDisplayName}』が一行と向き合う。" }
        val indirectNote = when {
            eval.status == NpcAccessStatus.CONVERSABLE_INDIRECT && npc.race.contains("ダークドワーフ") ->
                "（※高炉の鉄扉は閉じられたままだが、同族の気配を認めて覗き小窓だけが細く開かれた）"
            eval.status == NpcAccessStatus.CONVERSABLE_INDIRECT && npc.id in COVERT_UNDERWORLD_IDS ->
                "（※人目を避けた裏通りの物陰にて、声を潜めての密談となる）"
            else -> ""
        }
        state.appendGm(
            "$regTitle にて、$gesture$indirectNote",
            "📍 $regTitle ｜ $timeTag ｜ ${eval.badgeLabel}"
        )

        val greeting = buildVerifiedGreeting(npc, voice, snap)
        val (emoji, colorHex) = when {
            npc.id == "npc_vc_naguzabara" -> "🐉" to "#F43F5E"
            npc.id == "npc_gr_bwana_pesa" -> "🦅" to "#FBBF24"
            npc.id == "npc_gr_zendorifaen" -> "🐉" to "#FBBF24"
            eval.archetype == RoleArchetype.MONARCH_SOVEREIGN -> "👑" to "#FBBF24"
            snap.directConnectionTier.rank >= 2 -> "🤝" to "#34D399"
            else -> "🗣" to "#38BDF8"
        }
        state.appendNpc(
            name = npc.fullDisplayName,
            title = listOf(npc.roleTitle, npc.race, npc.age).filter { it.isNotBlank() }.joinToString("・"),
            emoji = emoji,
            colorHex = colorHex,
            speech = greeting
        )
        return eval
    }

    private fun buildVerifiedGreeting(
        npc: WorldNpc,
        voice: VoiceSpec,
        snap: PartySituationSnapshot
    ): String {
        val tier = snap.directConnectionTier
        // 既に友人・貴重な友人の場合は親密度を反映した挨拶を優先付加
        if (tier.rank >= 2 && voice.styleKey != "griffon_beast") {
            val friendPrefix = when (voice.styleKey) {
                "dark_dwarf" -> "「……なんだ、${snap.directConnectionHolder}たちか。お前らなら裏口のかんぬきは外してある、さっさと入れ。"
                "royal_noble", "elder_dragon" -> "「よく参られた、我が信愛なる友${snap.directConnectionHolder}よ。其方らの働きは常に耳に届いておる。"
                "royal_warm" -> "「おお、${snap.directConnectionHolder}ではないか！ 頼れる友の来訪ほど嬉しいものはないな。"
                "veteran_stern", "artisan_gruff" -> "「おう、${snap.directConnectionHolder}か！ いい面構えになってきたじゃねえか。"
                "cheerful_youth", "stage_hero" -> "「あっ、${snap.directConnectionHolder}！ 来てくれたんだね、待ってたよ！"
                "meria_camellia" -> "「……${snap.directConnectionHolder}ですね。（耳元の椿が大きく華やかに花開く）あなたが来ると場の魔力まで澄むようです。"
                "cool_shadow", "shrewd_broker" -> "「……${snap.directConnectionHolder}か。信頼できる相手と話すのは悪くない。"
                else -> "「ああ、${snap.directConnectionHolder}さん！ いつも心強いご活躍ですね。"
            }
            return "$friendPrefix 今日はどのような話をしに来たのかな？」"
        }

        if (voice.customGreeting.isNotBlank()) {
            return voice.customGreeting
        }

        return when (voice.styleKey) {
            "royal_noble" ->
                "「ようこそ参られた、${voice.secondPerson}。${voice.firstPerson}は${npc.roleTitle}を務める${npc.name}だ。用件を聞かせてもらおう」"
            "royal_warm" ->
                "「よく来てくれたな、${voice.secondPerson}。${voice.firstPerson}は${npc.name}（${npc.roleTitle}）だ。現場を歩く冒険者の話はいつでも歓迎するよ」"
            "veteran_stern" ->
                "「おう、旅の冒険者か。${voice.firstPerson}が${npc.roleTitle}の${npc.name}だ。骨のある話ならじっくり聞いてやるぞ」"
            "artisan_gruff" ->
                "「……ああ？ 冒険者か。${voice.firstPerson}は${npc.roleTitle}の${npc.name}だ。仕事や道具の話なら手短に言ってみな」"
            "scholar_calm" ->
                "「おや、冒険者の${voice.secondPerson}ですね。${voice.firstPerson}は${npc.roleTitle}の${npc.name}です。調査や知見の共有でしたら力になりましょう」"
            "cheerful_youth" ->
                "「こんにちは！ ${voice.firstPerson}は${npc.name}（${npc.roleTitle}）だよ。冒険者の${voice.secondPerson}と話せるなんて嬉しいな！」"
            "cool_shadow" ->
                "「……${npc.roleTitle}の${npc.name}だ。用向きがあるなら要点だけを話せ」"
            "shrewd_broker" ->
                "「ふふ、${voice.secondPerson}のような冒険者が訪ねてくるとはね。${voice.firstPerson}は${npc.name}。互いに実のある話にしましょうか」"
            "runefolk_precise" ->
                "「ご来訪を確認いたしました。${voice.firstPerson}は${npc.roleTitle}を担当する${npc.name}です。ご用件をお申し付けください」"
            else ->
                "「こんにちは、冒険者の${voice.secondPerson}。${voice.firstPerson}は${npc.roleTitle}の${npc.name}です。何かお力になれることはありますか？」"
        }
    }

    // =========================================================================
    // 7. 状況＆情報充足度に応じた選択肢リスト生成
    // =========================================================================
    fun buildChoicesForNpc(
        ctx: Context,
        db: Sw25Database,
        npc: WorldNpc,
        region: WorldRegion?,
        state: ScenarioRuntimeState
    ): List<ScenarioChoiceOption> {
        val party = com.example.sw25floating.character.CharacterRepository.loadPartyMembers(ctx)
        val eval = evaluateAccess(ctx, db, npc, party)
        val snap = capturePartySituation(ctx, db, npc, party)
        val out = mutableListOf<ScenarioChoiceOption>()
        val extObj = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
        val trig1 = extObj.optString("scenario_trigger_id", "")
        val trig2 = extObj.optString("alt_scenario_id", "")

        // --- A) 会話不可・制限状態の専用選択肢 ---
        if (!eval.status.isConversable) {
            out.add(
                ScenarioChoiceOption(
                    "ft_blocked_detail", "📋", "面会・解禁条件を確認する",
                    "", "現在のパーティ状況（Lv${snap.maxLevel} / 最高名誉${snap.maxTotalHonor}点）との照合", "primary"
                )
            )
            if (eval.immediateHonorUnlockCost != null) {
                val cost = eval.immediateHonorUnlockCost
                out.add(
                    ScenarioChoiceOption(
                        "ft_make_connection", "🎖", "武勲（名誉${cost}点）で取次ぎを得る",
                        "「これまでの冒険の証と名声をお確かめください。正式な面会をお願いいたします！」",
                        "その場でコネクション取得 ＆ 即座に直接対話を解禁！", "warn"
                    )
                )
            }
            if (eval.canUnlockByWaitingNight) {
                out.add(
                    ScenarioChoiceOption(
                        "ft_wait_until_night", "🌙", "夜（20:00）まで待って再訪する",
                        "（日が落ちるのを待ってから、人目を避けて再び足を運ぼう……）",
                        "ワールド時刻を夜間へ進めて密談条件を満たす", "sub"
                    )
                )
            }
            if (eval.canUnlockByStreetCheck) {
                out.add(
                    ScenarioChoiceOption(
                        "ft_street_pass_check", "🎲", "裏通りの取次ぎを探る",
                        "「この界隈の流儀に詳しい仲介人から、話を通す筋を探ってみよう」",
                        "成功で昼間でも裏窓口との接触を解禁", "check"
                    )
                )
            }
            if (eval.status == NpcAccessStatus.BLOCKED_HOSTILE_FACTION) {
                out.add(
                    ScenarioChoiceOption(
                        "ft_hostile_rumor_check", "🎲", "動向と周辺の異変を聞き込む",
                        "「衛兵や情報屋から、奴の最近の動きと近隣の魔域情報を集めよう」",
                        "接触せずに手配情報と近隣シャロウアビスを調査", "check"
                    )
                )
            }
            if (trig1.isNotBlank()) {
                val tTitle = resolveScenarioTitle(trig1)
                out.add(
                    ScenarioChoiceOption(
                        "ft_goto_scenario_1", "⚔", "関連シナリオ『$tTitle』へ進む",
                        "", "公式シナリオ本編を開始・再開", "warn"
                    )
                )
            }
            if (trig2.isNotBlank()) {
                val tTitle2 = resolveScenarioTitle(trig2)
                out.add(
                    ScenarioChoiceOption(
                        "ft_goto_scenario_2", "⚔", "関連シナリオ『$tTitle2』へ進む",
                        "", "別ルート・続編シナリオを開始・再開", "sub"
                    )
                )
            }
            out.add(
                ScenarioChoiceOption("ft_leave", "🗺", "この場を離れる", "", "", "move")
            )
            return out
        }

        // --- B) 情報不足時（INSUFFICIENT_GROUNDED）：違和感ゼロの記録準拠メニュー ---
        if (eval.sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED) {
            out.add(
                ScenarioChoiceOption(
                    "ft_grounded_profile", "📖", "立場・仕事と評判を聞く",
                    "「こちらの業務や、街での関わりについて伺えますか？」",
                    npc.roleTitle.ifBlank { "記録された人物背景を確認" }, "primary"
                )
            )
            out.add(
                ScenarioChoiceOption(
                    "ft_ask_region", "🏛", "街の情勢・治安を聞く",
                    "「この街の最近の情勢や旅人向けの注意点を教えてください」",
                    region?.defenseSwordLabel() ?: "", "sub"
                )
            )
            if (npc.specialtyBenefit.isNotBlank()) {
                out.add(
                    ScenarioChoiceOption(
                        "ft_ask_specialty", "✨", "頼れる専門分野を聞く",
                        "「冒険者として力を借りられる分野について伺いたいです」",
                        npc.specialtyBenefit, "sub"
                    )
                )
            }
            out.add(
                ScenarioChoiceOption(
                    "ft_ask_abyss_rumor", "🎲", "魔域と事件の噂を聞き込む",
                    "「この周辺で“奈落の魔域”や人手の要る噂はありませんか？」",
                    "シャロウアビス鑑定 ＆ 地域情報収集", "check"
                )
            )
        } else {
            // --- C) 十分情報あり（SUFFICIENT_VERIFIED）：性格・立場・編成反応つき多角的バリエーション ---
            val topicTurn = state.count("ft_philosophy_turn_${npc.id}", 0)
            val regionLabel = when (eval.archetype) {
                RoleArchetype.MONARCH_SOVEREIGN, RoleArchetype.NOBLE_STATESMAN ->
                    "国政・統治の展望を伺う"
                RoleArchetype.KNIGHT_COMMANDER ->
                    "防衛戦線と治安を聞く"
                RoleArchetype.SCHOLAR_ARCHMAGE ->
                    "歴史・魔導研究を聞く"
                RoleArchetype.UNDERWORLD_BROKER ->
                    "街の裏情勢を探る"
                RoleArchetype.NON_HUMAN_MYTHIC ->
                    if (npc.id == "npc_gr_bwana_pesa") "大空とキャラバンの風向きを感じ取る" else "悠久の視点から見たこの大地の姿を問う"
                else ->
                    "街の暮らし・情勢を聞く"
            }
            out.add(
                ScenarioChoiceOption(
                    "ft_ask_region", "🏛", regionLabel,
                    if (npc.id == "npc_gr_bwana_pesa") "（静かに手を差し出し、周囲の風と大地の気配について問いかける）"
                    else "「あなたの立場から見て、今のこの街や地域の情勢はいかがですか？」",
                    "立場（${npc.roleTitle}）固有の視点で回答", "primary"
                )
            )

            val philTitle = when {
                npc.id == "npc_gr_bwana_pesa" -> "黄金の翼に触れ、長老鷲獅子との絆を確かめる（変化 ${topicTurn + 1}）"
                else -> "自身の信条・近況を聞く（話題${topicTurn + 1}）"
            }
            out.add(
                ScenarioChoiceOption(
                    "ft_ask_philosophy", "💭", philTitle,
                    if (npc.id == "npc_gr_bwana_pesa") "（敬意を込めて頭を下げ、黄金の羽毛と瞳を見つめる）"
                    else "「${npc.epithet.ifBlank { npc.roleTitle }}と呼ばれるあなたご自身の信条や、普段考えておられることを聞かせてください」",
                    "押すたびに異なるエピソードや親交段階別の本音が展開", "primary"
                )
            )

            out.add(
                ScenarioChoiceOption(
                    "ft_ask_party_impression", "👥", "パーティの印象を聞く",
                    if (npc.id == "npc_gr_bwana_pesa") "（同行する仲間たちを順番に紹介し、ブワナ・ペサの反応を見る）"
                    else "「今の私たちの顔ぶれや鍛え方を見て、率直にどう思われますか？」",
                    "パーティの種族・技能・信仰・流派・名誉点に応じた個別反応", "sub"
                )
            )

            if (npc.specialtyBenefit.isNotBlank() || npc.description.isNotBlank()) {
                out.add(
                    ScenarioChoiceOption(
                        "ft_ask_specialty", "✨", "専門分野の相談をする",
                        if (npc.id == "npc_gr_bwana_pesa") "（〈時の卵〉と黄金のキャラバンの導きについて問いかける）"
                        else "「あなたの専門分野や、私たちが今後頼れる事柄について助言をいただけますか？」",
                        npc.specialtyBenefit.ifBlank { npc.roleTitle }, "sub"
                    )
                )
            }

            val (checkIcon, checkTitle, checkKindDesc) = when (eval.archetype) {
                RoleArchetype.SCHOLAR_ARCHMAGE ->
                    Triple("📚", "学術討議と魔域解析", "セージ／アルケミスト等の知識で魔域を解析")
                RoleArchetype.KNIGHT_COMMANDER, RoleArchetype.MARTIAL_ARENA ->
                    Triple("⚔", "戦術議論と魔域脅威分析", "実戦経験と知略で脅威度を見抜く")
                RoleArchetype.NON_HUMAN_MYTHIC ->
                    Triple("🌿", "自然の歪みと魔域察知", "レンジャー／スカウト等の感覚で魔域を察知")
                else ->
                    Triple("🎲", "魔域と街の噂を聞き込む", "代表者またはパーティ全体で情報収集")
            }
            out.add(
                ScenarioChoiceOption(
                    "ft_ask_abyss_rumor", checkIcon, checkTitle,
                    if (npc.id == "npc_gr_bwana_pesa") "（鋭い鷲の視線が向く方角から、大地の歪みの気配を読み取ろうとする）"
                    else "「最近この周辺で“奈落の魔域”の兆候や、腕の要る厄介事はありませんか？」",
                    checkKindDesc, "check"
                )
            )
        }

        // --- 共通：関連シナリオへの遷移 ＆ 名誉点コネクション締結 ＆ 街へ戻る ---
        if (trig1.isNotBlank()) {
            val tTitle = resolveScenarioTitle(trig1)
            out.add(
                ScenarioChoiceOption(
                    "ft_goto_scenario_1", "⚔", "本題：シナリオ『$tTitle』の依頼・進行へ移る",
                    "「折り入って、例の件（『$tTitle』）について話を進めましょう！」",
                    "公式シナリオ本編へシームレスに移行", "warn"
                )
            )
        }
        if (trig2.isNotBlank()) {
            val tTitle2 = resolveScenarioTitle(trig2)
            out.add(
                ScenarioChoiceOption(
                    "ft_goto_scenario_2", "⚔", "別件：シナリオ『$tTitle2』について切り出す",
                    "「もう一つの件（『$tTitle2』）についても伺いたいです！」",
                    "別シナリオ本編へ移行", "sub"
                )
            )
        }

        // コネクション締結済みダークドワーフ鍛冶師なら、会話画面から直接「黒炎の秘鍛冶工房（イグニダイト加工）」を呼び出し可能
        if (npc.race.contains("ダークドワーフ") &&
            (npc.roleTitle.contains("鍛冶") || npc.specialtyBenefit.contains("イグニダイト")) &&
            snap.directConnectionTier != ConnectionTier.NONE &&
            RaxiaWorldRepository.getCurrentPartyRegionId(ctx) == npc.regionId
        ) {
            out.add(
                ScenarioChoiceOption(
                    "ft_open_dark_dwarf_forge", "🔨", "黒炎の秘鍛冶（イグニダイト加工・武具加工）を依頼する",
                    "「あんたの黒炎を見込んで頼みたい。この得物を鍛え上げてくれ！」",
                    "コネクション締結済：イグニダイト加工(10〜14日)・マナタイト追加装甲等を直接依頼", "main"
                )
            )
        }

        if (npc.isConnectable) {
            val costInfo = listOfNotNull(
                npc.honorAcquaintance?.let { "顔見知り:${it}点" },
                npc.honorFriend?.let { "友人:${it}点" },
                npc.honorCloseFriend?.let { "貴重な友人:${it}点" }
            ).joinToString(" / ")
            val curLabel = if (snap.directConnectionTier != ConnectionTier.NONE) "［現在:${snap.directConnectionTier.label}］" else ""
            out.add(
                ScenarioChoiceOption(
                    "ft_make_connection", "🤝", "コネクションを結ぶ$curLabel",
                    if (npc.id == "npc_gr_bwana_pesa") "（黄金の鷲獅子に誓いの礼を捧げ、確かな絆を結ぶ）"
                    else "「今後とも末永く良き誼（よしみ）を結ばせてください！」",
                    costInfo, "warn"
                )
            )
        }

        out.add(
            ScenarioChoiceOption(
                "ft_leave", "🗺", "会話を終える",
                if (npc.id == "npc_gr_bwana_pesa") "（ブワナ・ペサに一礼し、その場を後にする）"
                else "「貴重なお時間をありがとうございました。それではまた！」",
                "", "move"
            )
        )
        return out
    }

    // =========================================================================
    // 8. 選択肢実行ハンドラ（十分情報モード vs 情報不足モード ＆ 制限解除アクション）
    // =========================================================================
    fun handleConversationChoice(
        ctx: Context,
        db: Sw25Database,
        npc: WorldNpc,
        region: WorldRegion?,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onOpenScenario: (scenarioId: String, focusTarget: String) -> Unit,
        onOpenConnectionDialog: () -> Unit,
        onFinishLeave: () -> Unit,
        onRefreshAll: () -> Unit
    ) {
        if (choice.playerSpeechText.isNotBlank()) {
            state.appendPlayer(choice.playerSpeechText)
        }
        val party = com.example.sw25floating.character.CharacterRepository.loadPartyMembers(ctx)
        val eval = evaluateAccess(ctx, db, npc, party)
        val snap = capturePartySituation(ctx, db, npc, party)
        val extObj = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
        val trig1 = extObj.optString("scenario_trigger_id", "")
        val trig2 = extObj.optString("alt_scenario_id", "")
        val viceFocus = extObj.optString("vice_focus_target", "")

        when (choice.id) {
            "ft_leave" -> onFinishLeave()
            "ft_goto_scenario_1" -> if (trig1.isNotBlank()) onOpenScenario(trig1, viceFocus)
            "ft_goto_scenario_2" -> if (trig2.isNotBlank()) onOpenScenario(trig2, viceFocus)
            "ft_make_connection" -> onOpenConnectionDialog()
            "ft_open_dark_dwarf_forge" -> {
                val resolvedReg = region ?: db.loadWorldRegions().firstOrNull { it.id == npc.regionId }
                if (resolvedReg != null) {
                    val localForge = db.loadWorldFacilities(resolvedReg.id).firstOrNull { it.facilityType == "forge" }
                    state.appendNpc(
                        npc.name, npc.roleTitle, "🔨", "#F59E0B",
                        "「……いいだろう、コネクションを結んだお前らの頼みだ。鍛えたい得物を炉の前に出してみな。所要日数の分だけ腰を据えて最高の一振りに仕上げてやる」"
                    )
                    onRefreshAll()
                    WorldFacilityDialogs.showForgeAndAbyssWorkshopDialog(ctx, resolvedReg, localForge, abyssFocusOnly = false) {
                        onRefreshAll()
                    }
                }
            }

            // --- 制限状態の詳細確認 ---
            "ft_blocked_detail" -> {
                val sameCityFriends = db.loadWorldNpcs(regionId = npc.regionId)
                    .filter { it.id != npc.id && it.isConnectable }
                    .sortedBy { it.honorAcquaintance ?: 999 }
                    .take(4)
                    .joinToString("、") { "${it.name}(名誉${it.honorAcquaintance}点)" }
                val mediatorLine = if (eval.status == NpcAccessStatus.BLOCKED_ROYAL_AUDIENCE && sameCityFriends.isNotBlank()) {
                    "\n・この街で仲介紹介となり得る有力者例: $sameCityFriends"
                } else ""
                state.appendGm(
                    "【接触可否の判定詳細】\n" +
                        "・対象人物: ${npc.fullDisplayName}（${npc.roleTitle} ／ 種族:${npc.race.ifBlank { "不明" }}）\n" +
                        "・判定結果: ${eval.badgeLabel} — ${eval.statusSummary}\n" +
                        "・現在のパーティ状況: 最高Lv.${snap.maxLevel} ／ 最高総名誉:${snap.maxTotalHonor}点（未使用最大:${snap.maxUnspentHonor}点） ／ 総所持金:${fmtNum(snap.totalGold)}G\n" +
                        "・解禁の目安: ${eval.unlockConditionHint}$mediatorLine",
                    "🔍 状況照合レポート"
                )
                onRefreshAll()
            }

            // --- 夜間まで待機して裏社会NPCと接触解禁 ---
            "ft_wait_until_night" -> {
                val curHour = snap.calendar.hour
                val delta = when {
                    curHour < 20 -> 20 - curHour
                    else -> 1
                }
                val newCal = RaxiaWorldRepository.advanceWorldHours(ctx, delta)
                state.appendSystem("🌙 時間を進めて ${newCal.formatDisplay()} になりました。裏通りの灯りがともり始めます。", "時間経過")
                initializeConversationSession(ctx, db, npc, region, state)
                onRefreshAll()
            }

            // --- 昼間の裏通り合言葉聞き込み突破 ---
            "ft_street_pass_check" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "ft_street_unlock_${npc.id}",
                        title = "裏通りの取次ぎルート探索（聞き込み判定）",
                        skillKind = CheckSkillKind.GATHER_INFO,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11,
                        description = "裏社会に通じる合言葉と仲介ルートを聞き出し、『${npc.name}』との接触を取り付けます。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText(), "裏通り聞き込み")
                    if (res.overallSuccess) {
                        val newCal = RaxiaWorldRepository.advanceWorldHours(ctx, if (snap.isNight) 1 else (19 - snap.calendar.hour).coerceAtLeast(1))
                        state.appendGm("裏通りの情報網から確かな取次ぎを取り付け、夕闇に紛れて（${newCal.formatDisplay()}）奥の窓口へ案内されました！", "🌙 接触成功")
                        initializeConversationSession(ctx, db, npc, region, state)
                    } else {
                        state.appendGm("警戒心の強い見張り番に言葉を濁されてしまいました。日が落ちてから（夜間待機）改めて訪れるか、スカウト技能や名誉点を高めて再挑戦しましょう。", "⚠️ 取次ぎ失敗")
                    }
                    onRefreshAll()
                }
            }

            // --- 敵対勢力の動向調査（本人と世間話せずギルド・街での情報収集） ---
            "ft_hostile_rumor_check" -> {
                val baseLv = Regex("\\d+").find(region?.recommendedLv.orEmpty())?.value?.toIntOrNull() ?: 4
                val dc = (baseLv + 7).coerceIn(10, 17)
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "ft_hostile_intel_${npc.id}",
                        title = "警戒対象『${npc.name}』の動向調査（聞き込み判定）",
                        skillKind = CheckSkillKind.GATHER_INFO,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = dc,
                        description = "衛兵隊の手配書や酒場の目撃談から、敵対人物の背景と近隣の魔域情報を調査します。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText(), "警戒対象調査")
                    val abyssLine = if (region != null && res.overallSuccess) {
                        val abyss = RaxiaWorldRepository.getOrSpawnShallowAbyssForRegion(ctx, region)
                        val map = RaxiaWorldRepository.loadActiveShallowAbysses(ctx)
                        map[region.id] = abyss.copy(isAppraised = true)
                        RaxiaWorldRepository.saveActiveShallowAbysses(ctx, map)
                        "\nさらに周辺の警戒網から、近郊の魔域『${abyss.title}』（脅威度 Lv.${abyss.threatLevel}前後 ／ 環境:${abyss.warpEnvironment}）の観測記録も入手しました！"
                    } else ""
                    state.appendGm(
                        "【ギルド警戒記録：${npc.fullDisplayName}】\n" +
                            "・種族／立場: ${listOf(npc.race, npc.roleTitle).filter { it.isNotBlank() }.joinToString(" ／ ")}\n" +
                            "・判明している情報: ${npc.description}$abyssLine",
                        "🚨 調査報告"
                    )
                    onRefreshAll()
                }
            }

            // --- INSUFFICIENT_GROUNDED 専用：違和感ゼロの人物背景・評判確認 ---
            "ft_grounded_profile" -> {
                val demo = listOf(npc.roleTitle, npc.race, npc.gender, npc.age).filter { it.isNotBlank() }.joinToString(" ／ ")
                val benLine = if (npc.specialtyBenefit.isNotBlank()) " 冒険者の間では「${npc.specialtyBenefit}」に関して頼りになる存在として知られています。" else ""
                state.appendGm(
                    "『${npc.fullDisplayName}』（$demo）は落ち着いて頷き、自身の携わる職務について端的に説明してくれました。\n" +
                        "――${npc.description}$benLine",
                    "📖 人物記録・実務応対"
                )
                onRefreshAll()
            }

            // --- 地域情勢の質問（情報不足モード vs 十分情報モード） ---
            "ft_ask_region" -> {
                if (eval.sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED) {
                    val regDesc = if (region != null) {
                        "『${region.fullTitle}』（統治:${region.ruler.ifBlank { "現地統治機関" }} ／ ${region.defenseSwordLabel()}）の現況について、『${npc.name}』は実務者の目線から要点を教えてくれました。\n" +
                            "「${region.climateCulture.ifBlank { region.description }}」とのことです。"
                    } else {
                        "『${npc.name}』はこの周辺の治安や往来の注意点について、知り得る範囲の事実を丁寧に共有してくれました。"
                    }
                    state.appendGm(regDesc, "🏛 地域の情勢")
                } else {
                    val voice = resolveVerifiedVoice(npc, eval.archetype)
                    val msg = buildVerifiedRegionSpeech(npc, region, voice)
                    appendVerifiedSpeechOrBeastAction(state, npc, voice, msg)
                }
                onRefreshAll()
            }

            // --- SUFFICIENT_VERIFIED 専用：信条・経歴・本音のローテーション対話 ---
            "ft_ask_philosophy" -> {
                val voice = resolveVerifiedVoice(npc, eval.archetype)
                val turnKey = "ft_philosophy_turn_${npc.id}"
                val idx = state.count(turnKey, 0)
                state.setCount(turnKey, idx + 1)
                val msg = buildVerifiedPhilosophySpeech(npc, voice, eval.archetype, snap, idx)
                appendVerifiedSpeechOrBeastAction(state, npc, voice, msg)
                onRefreshAll()
            }

            // --- SUFFICIENT_VERIFIED 専用：パーティ編成・種族・技能・信仰への個別リアクション ---
            "ft_ask_party_impression" -> {
                val voice = resolveVerifiedVoice(npc, eval.archetype)
                val msg = buildPartyImpressionSpeech(npc, voice, eval.archetype, snap)
                appendVerifiedSpeechOrBeastAction(state, npc, voice, msg)
                onRefreshAll()
            }

            // --- 専門職能・人脈恩恵の相談 ---
            "ft_ask_specialty" -> {
                if (eval.sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED) {
                    val ben = npc.specialtyBenefit.ifBlank { "${npc.roleTitle}としての実務協力" }
                    state.appendGm(
                        "『${npc.fullDisplayName}』に冒険者として協力を仰げる事柄を尋ねると、【$ben】に関する手配や助言が可能であると確認できました。" +
                            if (npc.isConnectable && snap.directConnectionTier == ConnectionTier.NONE) {
                                "（名誉点${npc.honorAcquaintance}点以上でコネクションを結んでおくと、いざという時に一層話が通りやすくなります）"
                            } else "",
                        "✨ 専門分野・人脈"
                    )
                } else {
                    val voice = resolveVerifiedVoice(npc, eval.archetype)
                    val msg = buildVerifiedSpecialtySpeech(npc, voice, snap)
                    appendVerifiedSpeechOrBeastAction(state, npc, voice, msg)
                }
                onRefreshAll()
            }

            // --- 立場別行為判定による魔域・噂収集 ---
            "ft_ask_abyss_rumor" -> {
                val baseLv = Regex("\\d+").find(region?.recommendedLv.orEmpty())?.value?.toIntOrNull() ?: 3
                val dc = (baseLv + 7).coerceIn(9, 17)
                val skillKind = if (eval.sufficiency == ProfileSufficiency.SUFFICIENT_VERIFIED) {
                    when (eval.archetype) {
                        RoleArchetype.SCHOLAR_ARCHMAGE -> CheckSkillKind.LORE_SAGE
                        RoleArchetype.KNIGHT_COMMANDER, RoleArchetype.MARTIAL_ARENA -> CheckSkillKind.ADV_INT
                        RoleArchetype.NON_HUMAN_MYTHIC -> CheckSkillKind.DANGER_SENSE_NATURE
                        else -> CheckSkillKind.GATHER_INFO
                    }
                } else {
                    CheckSkillKind.GATHER_INFO
                }
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "ft_rumor_${npc.id}",
                        title = "${npc.name}との情報照会（${skillKind.displayName}）",
                        skillKind = skillKind,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = dc,
                        description = "近隣の“奈落の魔域”（シャロウアビス）の脅威度や内部環境に関する情報を引き出します。"
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText(), skillKind.displayName)
                    if (region != null) {
                        val abyss = RaxiaWorldRepository.getOrSpawnShallowAbyssForRegion(ctx, region)
                        if (res.overallSuccess) {
                            val map = RaxiaWorldRepository.loadActiveShallowAbysses(ctx)
                            map[region.id] = abyss.copy(isAppraised = true)
                            RaxiaWorldRepository.saveActiveShallowAbysses(ctx, map)
                            if (eval.sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED || npc.id == "npc_gr_bwana_pesa") {
                                state.appendGm(
                                    "的確なやり取りにより、近郊に出現している魔域『${abyss.title}』の詳細（脅威度【Lv.${abyss.threatLevel}】前後 ／ 内部環境:『${abyss.warpEnvironment}』）を把握しました！ タウン画面の『🕳 魔域』タブからいつでも攻略へ向かえます。",
                                    "✨ 魔域情報の特定成功"
                                )
                            } else {
                                val voice = resolveVerifiedVoice(npc, eval.archetype)
                                val line = buildAbyssSuccessSpeech(voice, abyss)
                                state.appendNpc(npc.fullDisplayName, npc.roleTitle, "✨", "#34D399", line)
                            }
                        } else {
                            if (eval.sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED || npc.id == "npc_gr_bwana_pesa") {
                                state.appendGm(
                                    "近郊で『${abyss.title}』と呼ばれる空間の歪みが噂されていることは分かりましたが、正確な脅威度までは特定できませんでした。現地で〈悪魔の血盤〉を用いて鑑定するのが安全です。",
                                    "📋 断片的な噂"
                                )
                            } else {
                                val voice = resolveVerifiedVoice(npc, eval.archetype)
                                val line = buildAbyssFailSpeech(voice, abyss)
                                state.appendNpc(npc.fullDisplayName, npc.roleTitle, "🗣", "#94A3B8", line)
                            }
                        }
                    }
                    onRefreshAll()
                }
            }
        }
    }

    private fun appendVerifiedSpeechOrBeastAction(
        state: ScenarioRuntimeState,
        npc: WorldNpc,
        voice: VoiceSpec,
        msg: String
    ) {
        if (voice.styleKey == "griffon_beast") {
            state.appendGm(msg, "🦅 ${npc.name}")
        } else {
            val col = when (voice.styleKey) {
                "hostile_drake" -> "#F43F5E"
                "royal_noble", "royal_warm", "elder_dragon" -> "#FBBF24"
                "meria_camellia" -> "#F472B6"
                else -> "#38BDF8"
            }
            state.appendNpc(npc.fullDisplayName, npc.roleTitle, "🗣", col, msg)
        }
    }

    // =========================================================================
    // 9. SUFFICIENT_VERIFIED モード専用：立場・性格・編成に応じた台詞生成器
    // =========================================================================
    private fun buildVerifiedRegionSpeech(
        npc: WorldNpc,
        region: WorldRegion?,
        voice: VoiceSpec
    ): String {
        if (voice.styleKey == "griffon_beast") {
            return "ブワナ・ペサは大きく翼を広げて風上を見据え、「クェエェッ！」と澄んだ鳴き声を上げた。オーレルムの乾いた風と交易路の気流が今どの方向へ流れているかを、その誇り高い眼差しで示しているようだ。"
        }
        val rName = region?.fullTitle ?: "この地"
        val sword = region?.defenseSwordLabel() ?: "守りの剣の加護下"
        val culture = region?.climateCulture?.ifBlank { region.description } ?: npc.description

        return when (voice.styleKey) {
            "dark_dwarf" ->
                "「……外の街並みがどうだろうと知ったことか。ここ『$rName』の炉の火と地脈さえ安定してりゃ俺には十分だ。ちなみに街自体は（$sword）って話だ、余計な騒ぎは起こすなよ」"
            "hostile_drake" ->
                "「フン、『$rName』は表向き（$sword）などと称しておるが、真に街の夜を動かしているのは力と利権の均衡よ。$culture ……喰われる側になりたくなければせいぜい牙を研いでいろ」"
            "elder_dragon" ->
                "「定命の子らが『$rName』と呼ぶこの領域よ。$culture ……時の流れの中で幾度人が入れ替わろうとも、この峰の風と大地の理は変わらぬ」"
            "meria_camellia" ->
                "「ここ『$rName』は（$sword）にあります。$culture ……気候とマナの巡りが落ち着いている日は、私の椿もよく馴染むのです」"
            "royal_noble" ->
                "「ここ『$rName』の秩序（$sword）を揺るぎなく保つのが統治に携わる者の責務だ。$culture ……旅の冒険者にとっても活動の拠点として不足はあるまい」"
            "royal_warm" ->
                "「『$rName』の現状は（$sword）といったところだな。$culture ……街の施設や交通網も大いに活用して、良い冒険をしてきてほしい」"
            "veteran_stern" ->
                "「ここ『$rName』は（$sword）にあるがな、油断は禁物だぞ。$culture ……出立の前には武具と保存食の手入れを怠るなよ！」"
            "artisan_gruff" ->
                "「『$rName』の暮らし向きか？ （$sword）のおかげで工房の火は落とさずに済んでるな。$culture ……腕のいい職人と取引したいなら筋だけは通すことだ」"
            "scholar_calm" ->
                "「文献と観測記録から申し上げると、『$rName』は（$sword）の環境にあります。$culture ……歴史的な背景を知って歩くと街の見え方も変わりますよ」"
            "cheerful_youth", "stage_hero" ->
                "「ここ『$rName』のこと？ えっとね、（$sword）でね、$culture ……とっても活気があるから、街の施設もいろいろ覗いてみてね！」"
            "maid_sharp" ->
                "「『$rName』の案内まで私にさせます？ （$sword）とはいえ、$culture ……懐と命の管理くらいは自分でしっかりやりなさいよね」"
            "cool_shadow" ->
                "「……『$rName』は（$sword）。$culture ……面倒事に首を突っ込むなら相応の備えをしておけ」"
            "shrewd_broker" ->
                "「ふふ、『$rName』の表の顔は（$sword）といったところね。$culture ……もっとも、光が濃い場所ほど影にも面白い儲け話が転がっているものよ」"
            "runefolk_precise" ->
                "「地域データをご案内します。『$rName』は現在（$sword）に分類されます。$culture ……補給および施設利用はタウン内の各窓口をご活用ください」"
            else ->
                "「ここ『$rName』は（$sword）の街です。$culture ……旅の拠点として困ったことがあれば遠慮なく相談してくださいね」"
        }
    }

    private fun buildVerifiedPhilosophySpeech(
        npc: WorldNpc,
        voice: VoiceSpec,
        archetype: RoleArchetype,
        snap: PartySituationSnapshot,
        turnIdx: Int
    ): String {
        if (voice.styleKey == "griffon_beast") {
            return when (turnIdx % 2) {
                0 -> "ブワナ・ペサは黄金の翼をゆるやかに広げ、一行の額に自身の額をそっと近づけた。『黄金の旦那』と呼ばれる長老鷲獅子の温かな息遣いから、空を翔ける仲間を何よりも重んじる誇りが伝わってくる。"
                else -> "長老鷲獅子は遥かゴルドランの高峰を見上げ、「クルルゥ……」と低く威厳ある声を響かせた。移動部族カビと共に歩んできた長い歳月の記憶がその瞳に宿っている。"
            }
        }

        // 闘技場交流NPC 4名は実際の闘技場親交段階（0〜3）や栄光点も反映！
        val arenaKey = when (npc.id) {
            "bm_npc_arena_inzol" -> "inzol"
            "bm_npc_arena_dog" -> "dog"
            "bm_npc_arena_neja" -> "neja"
            "bm_npc_arena_rachel_healer" -> "rachel"
            else -> ""
        }
        if (arenaKey.isNotBlank() && turnIdx % 2 == 1) {
            val stg = snap.arenaFriendshipStages[arenaKey] ?: 0
            return when (arenaKey) {
                "inzol" -> if (stg >= 3) "「お前らとはもう『3/3』の固い絆だ。アリーナに立つ時はいつでも俺の守りの呼吸を思い出せ、味方全員の防護点+1で背中を支えてやるぞ！」"
                else "「アリーナでの俺との親交はまだ『$stg/3』段階だな。試合の合間に顔を出して稽古を重ねれば、実戦で使える老闘士の守りを叩き込んでやるぜ」"
                "dog" -> if (stg >= 3) "「へへっ、旦那方とは親交MAX（3/3）の仲ですぜ！ 試合のファイトマネー+15%上乗せも敵の行動指針看破も、このドグに全部任せてくだせえ！」"
                else "「闘技場でのあっしとの親交は今『$stg/3』ってところですね。3段階まで誼を深めてくれりゃ、ファイトマネー割り増しと敵の手の内看破を常時回しますぜ！」"
                "neja" -> if (stg >= 3) "「あなたたちとのコンビネーションは完璧（親交3/3）！ わたしのアナウンスで毎試合の獲得栄光点+3点、熱狂戦場なら最初から大歓声にしてみせるよ♪」"
                else "「闘技場でのわたしとの親交イベントは今『$stg/3』だよ！ 3段階まで仲良くなったら、特別コールで毎試合の栄光点を+3点アップさせてあげるからね！」"
                else -> if (stg >= 3) "「皆さんとの信頼関係（親交3/3）は私の誇りです。闘技場の試合後はいつでも無料でHP・MPを完全回復しますし、悪評の誤解も私がしっかり弁護しますからね！」"
                else "「闘技場救護院での親交進行は現在『$stg/3』ですね。3段階まで交流を重ねてくだされば、毎試合後の無料全快ケアと悪評軽減で全力サポートいたします！」"
            }
        }

        val pool = mutableListOf<String>()
        pool.addAll(voice.customPhilosophy)

        // 役職と原作設定から違和感のない固有バリエーションを構築
        when (archetype) {
            RoleArchetype.MONARCH_SOVEREIGN, RoleArchetype.NOBLE_STATESMAN -> {
                pool.add("「${npc.description} ……上に立つ者の判断一つで多くの民や冒険者の命運が変わるからこそ、現場の実情からは目を逸らさぬようにしている」")
            }
            RoleArchetype.MARTIAL_ARENA, RoleArchetype.KNIGHT_COMMANDER -> {
                pool.add("「${npc.description} ……技や武具は飾りではない、極限の戦場で仲間と共に生きて帰るために磨くものだ」")
            }
            RoleArchetype.SCHOLAR_ARCHMAGE -> {
                pool.add("「${npc.description} ……未知の遺物や魔術の謎を一つ解き明かすたび、先人たちの知恵の深さに背筋が伸びる思いですよ」")
            }
            RoleArchetype.ARTISAN_SMITH -> {
                pool.add("「${npc.description} ……良い仕事というのはな、使い手が命を預けた瞬間に初めて真価が分かるもんだ」")
            }
            else -> {
                pool.add("「${npc.description} ……この街で${npc.roleTitle}を続けていると、本当にいろいろな旅人や事件に出会うものだよ」")
            }
        }

        // 親交段階が「友人」以上の時に解禁される信頼ボイス
        if (snap.directConnectionTier.rank >= 2) {
            pool.add(
                when (voice.styleKey) {
                    "dark_dwarf" -> "「……誰にも言うんじゃねえぞ。俺が余所者を嫌うのは昔、中途半端な仕事で仲間の命を散らした連中を見たからだ。……だが${snap.directConnectionHolder}、お前らの獲物なら最後まで責任持って打ってやる」"
                    "meria_camellia" -> "「……友であるあなた方には隠せませんね。（耳元の椿が満開に揺れる）静かな研究室も好きですが、あなた方が持ち帰る外の風の話を聞く時間を密かに楽しみにしているのです」"
                    "stage_heel_kind" -> "「ここだけの話だけどね、ホワイトリリィみたいな若いスターが眩しく輝けるように、憎まれ役の壁になってやるのが私の一番の誇りなんだよ」"
                    else -> "「【${snap.directConnectionTier.label}】となった${voice.secondPerson}だから打ち明けるが、${npc.roleTitle}という立場も外から見えるほど楽ではなくてな……頼れる冒険者の友がいるのは本当に心強い」"
                }
            )
        }

        return pool[turnIdx % pool.size]
    }

    private fun buildPartyImpressionSpeech(
        npc: WorldNpc,
        voice: VoiceSpec,
        archetype: RoleArchetype,
        snap: PartySituationSnapshot
    ): String {
        if (snap.party.isEmpty()) {
            return if (voice.styleKey == "griffon_beast") "ブワナ・ペサは首を傾げ、同行する仲間の姿を探している。"
            else "「おや、今は出撃パーティの編成が見当たらないようだ。仲間を揃えてからまた顔を見せてくれ」"
        }

        if (voice.styleKey == "griffon_beast") {
            return if (snap.skill("lvRid") > 0 || snap.hasRace("ティエンス")) {
                "ブワナ・ペサはパーティの中の騎手・通心者の匂いと立ち居振る舞いを認め、親愛を示すように黄金の羽先でそっと肩に触れた（「クルルゥ♪」と心地よさそうに喉を鳴らしている）。"
            } else {
                "ブワナ・ペサは${snap.leaderName}たち${snap.party.size}人の装備と足取りをじっと見定め、悪くない旅人たちだと認めるように一度だけ短く鳴いた。"
            }
        }

        val npcBaseRace = npc.race.substringBefore("（").substringBefore("／").removeSuffix("？").trim()
        val sameRacePc = snap.party.firstOrNull { npcBaseRace.isNotBlank() && it.race.contains(npcBaseRace) }

        val observations = mutableListOf<String>()
        if (sameRacePc != null) {
            observations.add("同族の${sameRacePc.characterName}（${sameRacePc.race}）がいるのは親近感が湧くな")
        }
        when {
            archetype == RoleArchetype.SCHOLAR_ARCHMAGE && (snap.highestMagicLevel() >= 4 || snap.skill("lvSag") >= 4) ->
                observations.add("魔術と識見をしっかりと修めた術者が揃っていて頼もしい")
            archetype == RoleArchetype.ARTISAN_SMITH && (snap.skill("lvMag") >= 3 || snap.hasRace("ドワーフ") || snap.hasRace("レプラカーン")) ->
                observations.add("武具や魔動機の扱いを分かっている顔ぶれが揃っているじゃないか")
            archetype == RoleArchetype.MARTIAL_ARENA && (snap.enrolledSchoolNames.isNotEmpty() || snap.highestVanguardLevel() >= 5) -> {
                val scNote = snap.enrolledSchoolNames.firstOrNull()?.let { "【$it】の門下生もいるし、" } ?: ""
                observations.add("${scNote}前衛の足腰と間合いの鍛錬が実にいい")
            }
            archetype == RoleArchetype.CLERIC_ORACLE && snap.skill("lvPri") > 0 -> {
                val faithStr = snap.partyDeities.firstOrNull()?.let { "（$it の信仰）" } ?: ""
                observations.add("敬虔な神官の祈り$faithStr が一行を支えているのが伝わってくる")
            }
            snap.skill("lvBdn") > 0 && npc.id == "bm_npc_nike" ->
                observations.add("おおっ、バトルダンサー仲間がいるじゃん！ 最高のリズムだね！")
            snap.skill("lvRid") >= 3 && (npc.id in setOf("npc_tajiwar_baldedard", "bm_npc_portozar", "npc_cyk_gnogg", "npc_cyk_reynard", "npc_cyk_vivi")) ->
                observations.add("鞍上の呼吸を心得たライダーがいるとは見事だ")
        }
        if (observations.isEmpty()) {
            observations.add(
                when {
                    snap.maxLevel >= 9 -> "最高Lv.${snap.maxLevel}・名誉${snap.maxTotalHonor}点とは、大陸でも指折りの歴戦パーティだな"
                    snap.maxLevel >= 5 -> "最高Lv.${snap.maxLevel}まで着実に実戦を積み重ねた、バランスの良い${snap.party.size}人組だ"
                    else -> "まだ伸び盛りの新鋭パーティ（最高Lv.${snap.maxLevel}）だが、目の輝きは悪くない"
                }
            )
        }
        val coreObs = observations.joinToString("。また、")

        return when (voice.styleKey) {
            "dark_dwarf" -> "「……チッ、人定めなんざ趣味じゃねえが、$coreObs。少なくとも自分の得物を錆びつかせるような素人じゃなさそうだな」"
            "hostile_drake" -> "「ほう……$coreObs。常夜紅城の闘技場に放り込んでも、そこそこ見応えのある血飛沫を見せてくれそうだ」"
            "elder_dragon" -> "「ふむ……${snap.leaderName}と${snap.party.size}人の群れよ。$coreObs。その結束を失わねば険しき峰も越えられよう」"
            "meria_camellia" -> "「拝見したところ、$coreObs。（耳元の椿が静かに揺れる）互いの役割を補い合う美しい連携の芽が見えます」"
            "cheerful_youth", "stage_hero" -> "「えへへ、見せて見せて！ なるほどー、$coreObs！ ${snap.leaderName}たちのチーム、すごく息が合ってるね！」"
            "maid_sharp" -> "「どれどれ……まあ、$coreObs。思っていたよりはちゃんとした編成じゃないですか。油断して足を引っ張り合わないことですけどね」"
            "cool_shadow" -> "「……${snap.party.size}名編成、最高Lv.${snap.maxLevel}か。$coreObs。悪くない布陣だ」"
            "veteran_stern", "artisan_gruff" -> "「どれ、面構えを見てやるか……ふむ、$coreObs！ これからも背中を預け合う仲間を大事にしろよ」"
            else -> "「皆さんの編成を拝見すると、$coreObs。${snap.leaderName}さんを中心に、これからの活躍がますます楽しみな一行ですね」"
        }
    }

    private fun buildVerifiedSpecialtySpeech(
        npc: WorldNpc,
        voice: VoiceSpec,
        snap: PartySituationSnapshot
    ): String {
        if (voice.styleKey == "griffon_beast") {
            return "ブワナ・ペサは黄金の翼を鳴らし、旅路の空を導く長老としての威厳を示した（★恩恵: ${npc.specialtyBenefit.ifBlank { "黄金のキャラバンの導き" }}）。"
        }
        val ben = npc.specialtyBenefit.ifBlank { "${npc.roleTitle}としての助言・支援" }
        val connHint = if (npc.isConnectable && snap.directConnectionTier == ConnectionTier.NONE) {
            "正式にコネクション（名誉${npc.honorAcquaintance}点〜）を結んでおけば、さらに踏み込んだ便宜も図れるぞ"
        } else if (snap.directConnectionTier != ConnectionTier.NONE) {
            "既に【${snap.directConnectionTier.label}】の誼があるからな、遠慮なく頼ってくれ"
        } else ""

        return when (voice.styleKey) {
            "dark_dwarf" -> "「俺が請け負うのは【$ben】だ。ショップの鍛冶工房からイグニダイトを持ってくりゃ、黒炎で最高の刃に打ち直してやる。$connHint」"
            "meria_camellia" -> "「私がお力になれるのは【$ben】の分野です。流派道場や魔術の研鑽を望まれるなら、いつでも手ほどきいたしましょう。$connHint」"
            "maid_sharp" -> "「うちで頼れることといえば【$ben】ですね。必要な時はちゃんと段取りを踏んで声をかけなさいよ。$connHint」"
            "cheerful_youth", "stage_hero" -> "「任せてよ！ 【$ben】のことなら力になれるからね！ $connHint」"
            "cool_shadow" -> "「……私が扱えるのは【$ben】だ。必要なら手順通りに使え。$connHint」"
            else -> "「${voice.firstPerson}が力になれる専門分野は【$ben】だ。${npc.description} $connHint」"
        }
    }

    private fun buildAbyssSuccessSpeech(
        voice: VoiceSpec,
        abyss: ShallowAbyssInstance
    ): String = when (voice.styleKey) {
        "dark_dwarf" ->
            "「……耳のいい連中だな。近郊に出やがった『${abyss.title}』は脅威度【Lv.${abyss.threatLevel}】前後、中は『${abyss.warpEnvironment}』だとよ。アビスシャードを掘り出したら工房にも顔を出せ」"
        "cool_shadow" ->
            "「……報告を照合した。近郊の『${abyss.title}』、推定脅威度は【Lv.${abyss.threatLevel}】、内部環境は『${abyss.warpEnvironment}』だ。『🕳 魔域』タブから速やかに処理しろ」"
        "cheerful_youth", "stage_hero" ->
            "「すごい、よく気づいたね！ 実は近くに『${abyss.title}』っていう魔域が見つかってて、脅威度は【Lv.${abyss.threatLevel}】くらい、中は『${abyss.warpEnvironment}』なんだって！ 『🕳 魔域』タブから挑めるよ！」"
        else ->
            "「さすが確かな見識だな。近郊で確認された『${abyss.title}』は脅威度【Lv.${abyss.threatLevel}】前後、内部環境は『${abyss.warpEnvironment}』と報告されている。『🕳 魔域』タブからいつでも討伐へ向かえるぞ」"
    }

    private fun buildAbyssFailSpeech(
        voice: VoiceSpec,
        abyss: ShallowAbyssInstance
    ): String = when (voice.styleKey) {
        "dark_dwarf" ->
            "「……チッ、『${abyss.title}』って歪みの噂はあるが、中の脅威度までは俺の耳にも入っちゃいねえ。〈悪魔の血盤〉を持って自分で確かめな」"
        "cool_shadow" ->
            "「……『${abyss.title}』の発生報告はあるが、詳細な脅威度は未確認だ。〈悪魔の血盤〉を携行して現地鑑定を行え」"
        else ->
            "「近郊で『${abyss.title}』の歪みが観測されているのだが、正確な脅威度まではまだ掴めていない。〈悪魔の血盤〉を用意して『🕳 魔域』タブから現地調査してみてくれ」"
    }

    fun buildConnectionAcquiredSpeech(npc: WorldNpc, pcName: String, tierLabel: String): String {
        val sufficiency = evaluateProfileSufficiency(npc)
        if (sufficiency == ProfileSufficiency.INSUFFICIENT_GROUNDED) {
            return "" // 情報不足モードではGMナレーションで違和感なく処理
        }
        val voice = resolveVerifiedVoice(npc, classifyArchetype(npc))
        return when (voice.styleKey) {
            "griffon_beast" -> ""
            "dark_dwarf" -> "「……フン、$pcName とやら、お前の名は覚えた。これからは裏口から入ってよし、黒炎の炉に恥じねえイグニダイト仕事を約束してやる」"
            "meria_camellia" -> "「……ありがとうございます、$pcName さん。（耳元の椿が鮮やかに咲き誇る）【$tierLabel】として、これからも良き縁を育んでまいりましょう」"
            "hostile_drake" -> "「ククク、面白い。$pcName よ、貴様をこのナグーザーバラの【$tierLabel】と認めてやろう。常夜紅城でいつでも骨のある戦いを見せろ」"
            "elder_dragon" -> "「よかろう、定命の勇者 $pcName よ。汝の名を我が黄金の記憶に刻み、【$tierLabel】の契りを結ぼうぞ」"
            "maid_sharp" -> "「ふうん、$pcName がそこまで筋を通すなら【$tierLabel】として覚えておいてあげます。変なトラブルを持ち込んだら承知しませんからね」"
            "cheerful_youth", "stage_hero" -> "「やったぁ、$pcName と【$tierLabel】だね！ 困った時はいつでも声をかけてよ！」"
            "cool_shadow" -> "「……了解した、$pcName。【$tierLabel】として記録しておく。必要な時は私の名を使え」"
            else -> "「よろしく頼むよ、$pcName。【$tierLabel】となったからには、困った時はいつでも${voice.firstPerson}の名を出すといい！」"
        }
    }
}
