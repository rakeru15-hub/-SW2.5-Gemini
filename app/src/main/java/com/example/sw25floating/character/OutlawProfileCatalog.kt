package com.example.sw25floating.character

import com.example.sw25floating.data.Sw25Database
import org.json.JSONObject
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 『アウトロープロファイルブック（OPB）』経歴・パーソナリティ・剣の恩寵・ランダム名前表・タイプ別装備カタログ
 * および OPB未掲載種族（アーケインレリック新種族・復活種族・希少種）向けのバランス補完カタログ。
 *
 * 【重要：出典・生成元の明記ポリシー】
 * 将来の公式サプリメントで未掲載種族の幼少期表・環境表・名前表が追加された際に公式データと衝突・混同しないよう、
 * 公式OPB掲載データには `【公式:OPB】`、Geminiが種族ダイス期待値と世界観からバランス設計した補完データには
 * `【※Gemini独自補完（公式OPB未掲載種族用）】` をすべてのデータ構造・UI表示・保存メモに明記する。
 */
object OutlawProfileCatalog {

    const val BADGE_OFFICIAL_OPB = "【公式:OPB】"
    const val BADGE_GEMINI_SUPP = "【※Gemini独自補完（公式OPB未掲載種族用）】"

    val OFFICIAL_OPB_PARENT_RACE_IDS: Set<String> = setOf(
        "human", "elf", "dwarf", "tabbit", "runefolk", "nightmare",
        "lycanthrope", "lildraken", "grassrunner", "melia", "tience",
        "leprechaun", "alf", "weakling", "shadow", "soleil"
    )

    fun isOfficialOpbStandardVariant(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant): Boolean =
        variant.parentRaceId in OFFICIAL_OPB_PARENT_RACE_IDS && !variant.isRareSpecies

    fun provenanceBadge(isGeminiSupplement: Boolean): String =
        if (isGeminiSupplement) BADGE_GEMINI_SUPP else BADGE_OFFICIAL_OPB

    // =========================================================================
    // 1. OPB 4カテゴリ・全タイプ定義（初期Lv.2 ＆ OPB 4レベル作成対応）
    // =========================================================================
    enum class OpbCategory(val label: String) {
        WARRIOR("戦士系"),
        SCOUT("密偵系"),
        SUPPORT("遠隔支援系"),
        MAGIC_WARRIOR("魔法戦士系")
    }

    data class OpbBuildType(
        val id: String,
        val name: String,
        val category: OpbCategory,
        val summary: String,
        val initialSkills: Map<String, Int>,
        val remainingExpLv2: Int,
        val fixedArtsLv2: Map<String, List<String>> = emptyMap(),
        val lv4TargetSkills: Map<String, Int>,
        val primaryStatPriority: List<Int>, // 0=A(器),1=B(敏),2=C(筋),3=D(生),4=E(知),5=F(精)
        val isOpbOfficialType: Boolean = true
    ) {
        fun displayLabel(): String = "[${category.label}] $name（$summary）"
    }

    val ALL_BUILD_TYPES: List<OpbBuildType> = listOf(
        // --- 戦士系 ---
        OpbBuildType(
            id = "ranger_warrior", name = "野伏", category = OpbCategory.WARRIOR,
            summary = "ファイター2 / レンジャー1（残EXP 500）",
            initialSkills = mapOf("lvFig" to 2, "lvRan" to 1),
            remainingExpLv2 = 500,
            lv4TargetSkills = mapOf("lvFig" to 4, "lvRan" to 2, "lvEnh" to 1),
            primaryStatPriority = listOf(2, 0, 3, 1, 5, 4)
        ),
        OpbBuildType(
            id = "alchemist_warrior", name = "錬金戦士", category = OpbCategory.WARRIOR,
            summary = "ファイター2 / アルケミスト1［ヴォーパルウェポン］（残EXP 500）",
            initialSkills = mapOf("lvFig" to 2, "lvAlc" to 1),
            remainingExpLv2 = 500,
            fixedArtsLv2 = mapOf("賦術" to listOf("ヴォーパルウェポン")),
            lv4TargetSkills = mapOf("lvFig" to 4, "lvAlc" to 2, "lvSco" to 1),
            primaryStatPriority = listOf(2, 0, 3, 1, 4, 5)
        ),
        OpbBuildType(
            id = "cavalry_fig", name = "騎兵（ファイター）", category = OpbCategory.WARRIOR,
            summary = "ファイター2 / ライダー1［騎獣強化］（残EXP 500）",
            initialSkills = mapOf("lvFig" to 2, "lvRid" to 1),
            remainingExpLv2 = 500,
            fixedArtsLv2 = mapOf("騎芸" to listOf("騎獣強化")),
            lv4TargetSkills = mapOf("lvFig" to 4, "lvRid" to 2, "lvEnh" to 1),
            primaryStatPriority = listOf(2, 0, 3, 1, 4, 5)
        ),
        OpbBuildType(
            id = "cavalry_fen", name = "騎兵（フェンサー）", category = OpbCategory.WARRIOR,
            summary = "フェンサー2 / ライダー1［騎獣強化］（残EXP 1,000）",
            initialSkills = mapOf("lvFen" to 2, "lvRid" to 1),
            remainingExpLv2 = 1000,
            fixedArtsLv2 = mapOf("騎芸" to listOf("騎獣強化")),
            lv4TargetSkills = mapOf("lvFen" to 4, "lvRid" to 3, "lvSco" to 2),
            primaryStatPriority = listOf(1, 0, 2, 3, 4, 5)
        ),
        // --- 密偵系 ---
        OpbBuildType(
            id = "assault_fig", name = "強襲兵（ファイター）", category = OpbCategory.SCOUT,
            summary = "スカウト2 / ファイター1（残EXP 500）",
            initialSkills = mapOf("lvSco" to 2, "lvFig" to 1),
            remainingExpLv2 = 500,
            lv4TargetSkills = mapOf("lvFig" to 4, "lvSco" to 3),
            primaryStatPriority = listOf(0, 2, 1, 3, 4, 5)
        ),
        OpbBuildType(
            id = "assault_gra", name = "強襲兵（グラップラー）", category = OpbCategory.SCOUT,
            summary = "スカウト2 / グラップラー1（残EXP 500）",
            initialSkills = mapOf("lvSco" to 2, "lvGra" to 1),
            remainingExpLv2 = 500,
            lv4TargetSkills = mapOf("lvGra" to 4, "lvSco" to 3),
            primaryStatPriority = listOf(0, 1, 2, 3, 5, 4)
        ),
        OpbBuildType(
            id = "recon_fen", name = "偵察兵", category = OpbCategory.SCOUT,
            summary = "フェンサー2 / スカウト2（残EXP 0）",
            initialSkills = mapOf("lvFen" to 2, "lvSco" to 2),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvFen" to 4, "lvSco" to 3, "lvEnh" to 1),
            primaryStatPriority = listOf(1, 0, 2, 4, 3, 5)
        ),
        OpbBuildType(
            id = "sniper_sho", name = "狙撃兵", category = OpbCategory.SCOUT,
            summary = "シューター2 / スカウト2（残EXP 0）",
            initialSkills = mapOf("lvSho" to 2, "lvSco" to 2),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvSho" to 4, "lvSco" to 3, "lvEnh" to 1),
            primaryStatPriority = listOf(0, 2, 1, 4, 3, 5)
        ),
        // --- 遠隔支援系 ---
        OpbBuildType(
            id = "mage", name = "魔導師", category = OpbCategory.SUPPORT,
            summary = "コンジャラー2 / ソーサラー1（残EXP 0）",
            initialSkills = mapOf("lvCon" to 2, "lvSor" to 1),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvSor" to 4, "lvCon" to 2, "lvSag" to 1),
            primaryStatPriority = listOf(4, 5, 3, 1, 0, 2)
        ),
        OpbBuildType(
            id = "fairy_priest", name = "妖精神官", category = OpbCategory.SUPPORT,
            summary = "プリースト2 / フェアリーテイマー1（残EXP 0）",
            initialSkills = mapOf("lvPri" to 2, "lvFai" to 1),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvPri" to 4, "lvFai" to 2, "lvSag" to 1),
            primaryStatPriority = listOf(4, 5, 3, 1, 0, 2)
        ),
        OpbBuildType(
            id = "druid_caster", name = "森羅導師", category = OpbCategory.SUPPORT,
            summary = "ドルイド2（残EXP 1,000）",
            initialSkills = mapOf("lvDru" to 2),
            remainingExpLv2 = 1000,
            lv4TargetSkills = mapOf("lvDru" to 4, "lvSag" to 2, "lvRan" to 1),
            primaryStatPriority = listOf(4, 5, 3, 1, 0, 2)
        ),
        OpbBuildType(
            id = "demon_caller", name = "魔神使い", category = OpbCategory.SUPPORT,
            summary = "デーモンルーラー2（残EXP 1,000）",
            initialSkills = mapOf("lvDem" to 2),
            remainingExpLv2 = 1000,
            lv4TargetSkills = mapOf("lvDem" to 4, "lvSag" to 2, "lvCon" to 1),
            primaryStatPriority = listOf(4, 5, 3, 1, 0, 2)
        ),
        OpbBuildType(
            id = "alchemist_sup", name = "錬金術師", category = OpbCategory.SUPPORT,
            summary = "アルケミスト2［バークメイル・パラライズミスト］（残EXP 1,500）",
            initialSkills = mapOf("lvAlc" to 2),
            remainingExpLv2 = 1500,
            fixedArtsLv2 = mapOf("賦術" to listOf("バークメイル", "パラライズミスト")),
            lv4TargetSkills = mapOf("lvAlc" to 4, "lvSho" to 3, "lvSco" to 2),
            primaryStatPriority = listOf(4, 0, 1, 3, 5, 2)
        ),
        OpbBuildType(
            id = "beast_tamer", name = "獣使い", category = OpbCategory.SUPPORT,
            summary = "ライダー2［遠隔指示・騎獣強化］（残EXP 1,500）",
            initialSkills = mapOf("lvRid" to 2),
            remainingExpLv2 = 1500,
            fixedArtsLv2 = mapOf("騎芸" to listOf("遠隔指示", "騎獣強化")),
            lv4TargetSkills = mapOf("lvRid" to 4, "lvSho" to 3, "lvSag" to 2),
            primaryStatPriority = listOf(4, 0, 1, 3, 5, 2)
        ),
        // --- 魔法戦士系 ---
        OpbBuildType(
            id = "magic_brawler", name = "魔法拳士", category = OpbCategory.MAGIC_WARRIOR,
            summary = "グラップラー1 / 任意の魔法技能2（残EXP 0）",
            initialSkills = mapOf("lvGra" to 1, "lvSor" to 2),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvGra" to 4, "lvSor" to 2),
            primaryStatPriority = listOf(0, 4, 1, 2, 5, 3)
        ),
        OpbBuildType(
            id = "nature_warrior", name = "森羅戦士", category = OpbCategory.MAGIC_WARRIOR,
            summary = "ファイター2 / ドルイド1（残EXP 0）",
            initialSkills = mapOf("lvFig" to 2, "lvDru" to 1),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvFig" to 4, "lvDru" to 2),
            primaryStatPriority = listOf(2, 4, 0, 3, 5, 1)
        ),
        OpbBuildType(
            id = "demon_warrior", name = "召異戦士", category = OpbCategory.MAGIC_WARRIOR,
            summary = "ファイター2 / デーモンルーラー1（残EXP 0）",
            initialSkills = mapOf("lvFig" to 2, "lvDem" to 1),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvFig" to 4, "lvDem" to 2),
            primaryStatPriority = listOf(2, 4, 0, 3, 5, 1)
        ),
        OpbBuildType(
            id = "nature_fencer", name = "森羅剣士", category = OpbCategory.MAGIC_WARRIOR,
            summary = "フェンサー2 / ドルイド1（残EXP 500）",
            initialSkills = mapOf("lvFen" to 2, "lvDru" to 1),
            remainingExpLv2 = 500,
            lv4TargetSkills = mapOf("lvFen" to 4, "lvDru" to 2, "lvSco" to 1),
            primaryStatPriority = listOf(0, 4, 1, 2, 5, 3)
        ),
        OpbBuildType(
            id = "demon_fencer", name = "魔神剣士", category = OpbCategory.MAGIC_WARRIOR,
            summary = "デーモンルーラー2 / フェンサー1（残EXP 500）",
            initialSkills = mapOf("lvDem" to 2, "lvFen" to 1),
            remainingExpLv2 = 500,
            lv4TargetSkills = mapOf("lvDem" to 3, "lvFen" to 4, "lvSco" to 1),
            primaryStatPriority = listOf(4, 0, 1, 5, 2, 3)
        ),
        // --- 他サプリ連動の定番補完タイプ ---
        OpbBuildType(
            id = "magitech_gunner", name = "魔動機銃士（マギテック）", category = OpbCategory.SCOUT,
            summary = "マギテック2 / シューター1（残EXP 500）※基本/AR補完",
            initialSkills = mapOf("lvMag" to 2, "lvSho" to 1),
            remainingExpLv2 = 500,
            lv4TargetSkills = mapOf("lvMag" to 3, "lvSho" to 4, "lvSco" to 1),
            primaryStatPriority = listOf(0, 4, 1, 5, 3, 2),
            isOpbOfficialType = false
        ),
        OpbBuildType(
            id = "battle_dancer", name = "戦舞士（バトルダンサー）", category = OpbCategory.WARRIOR,
            summary = "バトルダンサー2 / スカウト1（残EXP 0）※BM/AR補完",
            initialSkills = mapOf("lvBat" to 2, "lvSco" to 1),
            remainingExpLv2 = 0,
            lv4TargetSkills = mapOf("lvBat" to 4, "lvSco" to 2),
            primaryStatPriority = listOf(1, 0, 2, 3, 5, 4),
            isOpbOfficialType = false
        )
    )

    fun compatibleBuildTypesFor(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant): List<OpbBuildType> {
        val noMp = variant.parentRaceId == "grassrunner"
        return ALL_BUILD_TYPES.filter { t ->
            if (t.initialSkills.keys.any { it in variant.unselectableSkillKeys }) return@filter false
            if (noMp && t.initialSkills.keys.any { it in CharacterSheet.MAGIC_SKILL_KEYS }) return@filter false
            true
        }.ifEmpty { listOf(ALL_BUILD_TYPES.first()) }
    }

    // =========================================================================
    // 2. OPB 生まれた環境・派生サブ表（公式OPB p.67 ＆ 4Lv活躍表 p.109）
    // =========================================================================
    val NOBLE_ADVENTURE_REASONS: List<Pair<String, String>> = listOf(
        "1" to "修行（貴族としての責務を全うするため、知識と経験を深めるために、孤高の旅へと出た）",
        "2" to "克己（家系と血筋に守られるのではなく、自らの力で生き方を見つけるために）",
        "3" to "義務（恵まれた家系に生まれた以上、恵まれない者のために尽くすのは当然の義務だ）",
        "4" to "勘当（貴族の生き方は性に合わなかった。とても家にはいられなかった）",
        "5" to "没落（生まれこそは貴族だったが、いまは違う）",
        "6" to "追放（跡目争いに敗れたか、単なる悪意によるものか。きみは家を追われた）"
    )

    val FREEDOM_REASONS: List<Pair<String, String>> = listOf(
        "1" to "脱走した（誰もきみを縛れはしなかった）",
        "2" to "優しい家人（自由を求めるきみの心の声を、聞き届けてくれる人がいた）",
        "3" to "追放（ひとりで生きられると判断されたとき、きみは家を追い出された。喜びの日だった）",
        "4" to "ゆるい幽閉（奥まった部屋などに隠されていたが、出ていくのは自由だった。だから自由にした）",
        "5" to "自由を望んだ（親や家人に頼み、自由を得た。言葉を尽くすことの大切さを知った）",
        "6" to "どさくさに逃亡（戦災や自然災害の混乱の中、逃げ出す。もう帰ることはない）"
    )

    val LYCANTHROPE_HEAD_SHAPES: List<Pair<String, String>> = listOf(
        "11-12" to "イヌ（犬）",
        "13-14" to "オオカミ（狼）",
        "15-16" to "キツネ（狐）",
        "21-22" to "タヌキ／アライグマ",
        "23-24" to "ネコ（猫）",
        "25-26" to "トラ（虎）",
        "31-32" to "ライオン（獅子）",
        "33-34" to "ヒョウ／チーター（豹）",
        "35-36" to "クマ（熊）",
        "41-42" to "イノシシ（猪）",
        "43-44" to "ウサギ（兎）",
        "45-46" to "ネズミ／リス（鼠・栗鼠）",
        "51-52" to "イタチ／カワウソ（鼬・獺）",
        "53-54" to "ウマ（馬）",
        "55-56" to "ウシ／スイギュウ（牛）",
        "61-62" to "ヒツジ／ヤギ（羊・山羊）",
        "63-64" to "シカ（鹿）",
        "65-66" to "サル（猿）／任意の獣"
    )

    val LILDRAKEN_SCALE_COLORS: List<Pair<String, String>> = listOf(
        "1" to "赤／緋色",
        "2" to "青／蒼色",
        "3" to "緑／翠色",
        "4" to "白／銀色",
        "5" to "黒／鉄色",
        "6" to "黄／金色"
    )

    val LV4_ACHIEVEMENTS_TABLE: List<Pair<String, String>> = listOf(
        "11-12" to "死地からの生還：全滅寸前の危機を乗り越え、仲間と共に生還して確かな実力を身につけた",
        "13-14" to "蛮族の拠点を壊滅：村や街道を脅かしていた蛮族の小拠点を討伐し、地域で名を知られた",
        "15-16" to "魔域（シャロウアビス）の踏破：発生した奈落の魔域へ突入し、アビスコアを破壊して帰還した",
        "21-22" to "古代遺跡の未踏区画を発見：遺跡の仕掛けを解き明かし、貴重な遺物を持ち帰った",
        "23-24" to "隊商・街道の護衛完遂：幾度もの魔物襲撃を退けて商隊を守り抜き、厚い信頼を勝ち取った",
        "25-26" to "要人・恩人の救出：さらわれた人々や依頼人を敵の手から救い出し、深い感謝と名誉を得た",
        "31-32" to "因縁の敵との決着：かつて苦杯をなめさせられた魔物や悪党を打ち破り、過去を乗り越えた",
        "33-34" to "熟練者との共闘：高名な冒険者やヴァグランツと肩を並べて戦い、実戦の極意を学び取った",
        "35-36" to "地下迷宮の探索行：危険な迷宮の深層へ挑み、数々の罠と魔物を潜り抜けて財宝を手にした",
        "41-42" to "街の事件を解決：都市の裏で暗躍していた犯罪組織やカルトの陰謀を暴き、治安を守った",
        "43-44" to "危険な討伐依頼の達成：懸賞金のかかった凶暴な魔獣や幻獣を討ち取り、ギルドで評判となった",
        "45-46" to "辺境開拓の護衛：未開の森や山岳への調査・開拓団を護衛し、新たな道を切り拓いた",
        "51-52" to "海・水路での激闘：船上や水辺での魔物襲撃を迎え撃ち、航路と乗客を守り抜いた",
        "53-54" to "アンデッドの群れを鎮魂：墓地や廃村に溢れたアンデッドの群れを浄化し、安らぎを取り戻した",
        "55-56" to "魔神の跳梁を阻止：召喚され暴走した魔神を封じ込め、大惨事を未然に防いだ",
        "61-62" to "過酷な単独行・放浪の旅：各地を渡り歩きながら数々の修羅場をくぐり抜け、逞しく成長した",
        "63-64" to "かけがえのない仲間との出会い：旅の中で信頼できる相棒やパーティと巡り会い、連携を磨いた",
        "65-66" to "奇跡の大金星：格上の強敵を知略と勇気で打ち倒し、酒場の吟遊詩人に歌われる活躍を見せた"
    )

    // =========================================================================
    // 3. OPB未掲載種族用「生まれた環境」表（D66 各18項目）
    //    ※すべて【※Gemini独自補完（公式OPB未掲載種族用）】を明記
    // =========================================================================
    data class BirthEnvironmentItem(
        val rollKey: String,
        val environment: String,
        val description: String,
        val isGeminiSupplement: Boolean
    )

    val GEMINI_BIRTH_ENVIRONMENTS: Map<String, List<BirthEnvironmentItem>> = mapOf(
        "spriggan" to listOf(
            BirthEnvironmentItem("11-12", "古妖精郷の伝承集落", "巨人族と妖精の古い伝承を守る辺境の里で育った。誇り高き武勇の物語が子守唄だった。", true),
            BirthEnvironmentItem("13-14", "巨石遺跡の番人一族", "古代の巨石遺跡を守護するスプリガンの一族に生まれた。巨人化は聖なる務めとして教えられた。", true),
            BirthEnvironmentItem("15-16", "義賊団のアジト", "悪徳領主や強欲な商人を挫く義賊の中で育った。小柄な姿と巨人化の使い分けは実戦で磨かれた。", true),
            BirthEnvironmentItem("21-22", "山岳の狩人集落", "険しい峰々で大型獣を狩る一族に育った。己より何倍も大きな獲物に挑む度胸が身についた。", true),
            BirthEnvironmentItem("23-24", "人間の城下町の片隅", "人間の都市で素性を隠して暮らしていた。普段は小柄な隣人として振る舞う処世術を学んだ。", true),
            BirthEnvironmentItem("25-26", "放浪の傭兵一家", "戦場を旅するスプリガンの傭兵家族に生まれた。切り札としての巨人化の重みを幼い頃から知っていた。", true),
            BirthEnvironmentItem("31-32", "深い森の隠れ里", "エルフやメリアと交流のある森の隠れ里で育った。自然の摂理と静かな忍耐を学んだ。", true),
            BirthEnvironmentItem("33-34", "鉱山町の力仕事一家", "ドワーフの多い鉱山町で育った。いざという時の怪力は仲間たちから大いに頼りにされた。", true),
            BirthEnvironmentItem("35-36", "魔法文明期の古城跡", "かつて魔法文明の領主に仕えた騎士団の末裔。朽ちた古城跡で古い礼節と武芸を叩き込まれた。", true),
            BirthEnvironmentItem("41-42", "港町の荷揚げ人足仲間", "活気ある港町で荒くれ者たちに揉まれて育った。豪快な笑い声と喧嘩の呼吸を覚えた。", true),
            BirthEnvironmentItem("43-44", "孤児院の年長者", "長命ゆえに多くの弟妹分を見送りながら孤児院を守ってきた。弱い者を守る責任感が強い。", true),
            BirthEnvironmentItem("45-46", "遺跡発掘隊のキャンプ", "古代語と遺跡に通じた発掘隊の中で育った。魔法文明語や巨人語の碑文は身近な教材だった。", true),
            BirthEnvironmentItem("51-52", "闘技場の見世物小屋", "巨人化の力を珍しがられ闘技場に身を置いていた。自由を得た今、その力は自分のために使う。", true),
            BirthEnvironmentItem("53-54", "街道の宿場町", "多くの冒険者やヴァグランツが行き交う宿場町育ち。旅人たちの武勇伝に胸を躍らせていた。", true),
            BirthEnvironmentItem("55-56", "蛮族領域との境界砦", "常に蛮族の脅威に晒される最前線の砦で育った。生き残るための実戦技術が骨身に染みている。", true),
            BirthEnvironmentItem("61-62", "旅芸人・曲芸団の一座", "身軽さと怪力のギャップを活かした旅の一座で育った。観客を沸かせる華やかさがある。", true),
            BirthEnvironmentItem("63-64", "賢者の書斎の護衛役", "隠棲する魔術師や賢者のもとで護衛兼助手として育った。知識と武芸の両方に触れる機会があった。", true),
            BirthEnvironmentItem("65-66", "ただ一人の生き残り", "故郷の集落はすでに失われた。一族の誇りと巨人語の響きを胸に、広い世界へと歩き出した。", true)
        ),
        "abyssborne" to listOf(
            BirthEnvironmentItem("11-12", "魔域の消滅跡地", "シャロウアビスが破壊された直後の地で生を受けた。身に宿るアビスカースは誕生の証そのものだ。", true),
            BirthEnvironmentItem("13-14", "理解ある辺境の村", "魔域に近い辺境ゆえ、アビスボーンを忌避せず受け入れる村で家族の愛情を受けて育った。", true),
            BirthEnvironmentItem("15-16", "忌み子として隠されて", "人目を憚り、屋敷の奥や離れで異形の部位を布で隠して育てられた。外の世界への渇望は人一倍強い。", true),
            BirthEnvironmentItem("21-22", "ヴァグランツの養い子", "捨てられていたところを放浪者（ヴァグランツ）に拾われた。呪いすら武器に変える生き様を教わった。", true),
            BirthEnvironmentItem("23-24", "奈落研究者の施設", "魔域やアビスボーンを研究する魔術師のもとで育った。自らの肉体の特性を冷静に把握している。", true),
            BirthEnvironmentItem("25-26", "神殿の保護下", "慈悲深い神官たちに保護されて神殿で育った。奈落の因子を持ちながらも人族として生きる信念を得た。", true),
            BirthEnvironmentItem("31-32", "大都市の下町・裏路地", "雑多な種族が暮らす大都市の裏路地育ち。ナイトメアやウィークリングの友人たちと肩を寄せ合って生きた。", true),
            BirthEnvironmentItem("33-34", "魔域討伐を生業とする一族", "代々シャロウアビスに挑む冒険者の家系に生まれた。その身に宿った力も宿命として受け止めている。", true),
            BirthEnvironmentItem("35-36", "アビス強化職人の工房", "アビスシャードを扱う武具職人のもとで育った。呪いと恩恵が表裏一体であることをよく知っている。", true),
            BirthEnvironmentItem("41-42", "偏見の強い農村", "無理解な周囲から恐れられ、孤独な幼少期を過ごした。己の価値を証明するため故郷を後にした。", true),
            BirthEnvironmentItem("43-44", "傭兵団の野営地", "実力主義の傭兵団で育った。アビストランクやアビスアーム、アビスアイの異能はむしろ重宝された。", true),
            BirthEnvironmentItem("45-46", "貴族家の秘匿された庶子", "名家に生まれながら奈落の徴ゆえに表舞台から遠ざけられた。誇りと反骨心が同居している。", true),
            BirthEnvironmentItem("51-52", "崩落した魔域からの生還児", "幼い頃に魔域へ迷い込み、生還した際に変質を遂げたという稀有な過去を持つ。", true),
            BirthEnvironmentItem("53-54", "灯台や関所の番人家庭", "人里離れた静かな関所で家族と暮らした。穏やかな日々を守りたいという思いが根底にある。", true),
            BirthEnvironmentItem("55-56", "同じ境遇の仲間たちと", "アビスボーンやナイトメアが集まる互助の共同体で育った。仲間への情が厚い。", true),
            BirthEnvironmentItem("61-62", "旅の薬師・医師の弟子", "諸国を巡る医師に連れられて育った。傷ついた人々を救う手立てと旅の知恵を身につけた。", true),
            BirthEnvironmentItem("63-64", "地下闘技場の闘士", "異形の力を買われて闘技場で戦わされていた。自らの意志で鎖を断ち切り、外の世界へ出た。", true),
            BirthEnvironmentItem("65-66", "記憶なき目覚め", "アビスシャードの輝きと共に目覚めた時、過去の記憶は曖昧だった。自分が何者かを探す旅が始まる。", true)
        ),
        "highman" to listOf(
            BirthEnvironmentItem("11-12", "古代魔法学派の末裔", "魔法文明期から続く誇り高き魔術師の家系に生まれた。短い生涯で最大の成果を残すべく英才教育を受けた。", true),
            BirthEnvironmentItem("13-14", "魔導都市の学院寮", "幼少より魔術学院の寄宿寮で学友と切磋琢磨して育った。魔法文明語の文献は日常の友だった。", true),
            BirthEnvironmentItem("15-16", "ハイマンの隠れコミュニティ", "同族たちが静かに暮らす小さな共同体で育った。限られた命の時間を尊ぶ気風が根付いている。", true),
            BirthEnvironmentItem("21-22", "人間の養父母のもとで", "人間の家庭に引き取られて育った。周囲より早く成長し早く老いる自身の宿命に早くから気づいていた。", true),
            BirthEnvironmentItem("23-24", "遺跡調査団の拠点", "魔法文明の遺産を発掘・研究する調査団の中で育った。失われた魔導への憧憬が胸に息づいている。", true),
            BirthEnvironmentItem("25-26", "魔術ギルドの書庫番見習い", "膨大な魔道書に囲まれたギルド書庫で育った。理論だけでなく実地で魔法を試したいという熱意が芽生えた。", true),
            BirthEnvironmentItem("31-32", "没落した魔導貴族の家", "かつては栄華を誇った魔導名家の末裔。家名再興か、あるいは古い因習からの脱却を志している。", true),
            BirthEnvironmentItem("33-34", "エルフの師匠の庵", "長命なエルフの魔術師に弟子入りして育った。師との時間感覚の違いが、今を全力で生きる原動力となった。", true),
            BirthEnvironmentItem("35-36", "辺境の診療所・薬草院", "魔法の才を人々の治療や暮らしのために使う師のもとで育った。実用的で優しい魔術を尊ぶ。", true),
            BirthEnvironmentItem("41-42", "ルーンフォークの従者と共に", "先祖代々家に仕えるルーンフォークに傅かれて育った。種族を超えた深い信頼を知っている。", true),
            BirthEnvironmentItem("43-44", "マナ異常地帯の観測所", "濃密なマナが渦巻く観測拠点で生まれた。天性の［魔法の申し子］の才がひときわ強く開花した。", true),
            BirthEnvironmentItem("45-46", "自由気ままな放浪魔術師の弟子", "定住せず世界を旅するヴァグランツ魔術師に連れられて育った。机上の空論より現場の閃きを信じる。", true),
            BirthEnvironmentItem("51-52", "神殿の聖歌・祈祷院", "神々の奇蹟と魔術の双方を重んじる神殿で育った。敬虔さと知的好奇心を併せ持つ。", true),
            BirthEnvironmentItem("53-54", "過保護な屋敷からの出奔", "短命で虚弱な身を案じる家族に閉じ込められるように育ったが、自分の足で世界を見るため飛び出した。", true),
            BirthEnvironmentItem("55-56", "魔剣・魔道具工房の鑑定助手", "魔法の武具や秘宝を鑑定する工房で育った。マナの流れを見極める審美眼が養われた。", true),
            BirthEnvironmentItem("61-62", "戦災孤児からの奨学生", "故郷を失った後、魔法の才能を見出されて奨学生となった。力を貸してくれた人々への恩義を忘れない。", true),
            BirthEnvironmentItem("63-64", "双子・兄弟姉妹との競い合い", "同じハイマンの兄弟姉妹と競い合うように学んで育った。互いの輝きが最大の刺激だった。", true),
            BirthEnvironmentItem("65-66", "古代コールドスリープからの覚醒", "魔法文明末期の遺跡装置から現代に目覚めた稀有な個体。変わり果てた時代を自らの目で確かめようとしている。", true)
        ),
        "flowlight" to listOf(
            BirthEnvironmentItem("11-12", "地下大晶洞の揺り籠", "幾星霜もの歳月をかけてマナが結晶化する大晶洞で目覚めた。地脈の鼓動が最初の記憶だ。", true),
            BirthEnvironmentItem("13-14", "ドワーフの鉱山での邂逅", "鉱脈を掘り進めたドワーフたちに発見され、良き隣人として迎え入れられた。鍛冶場の熱と笑い声を知っている。", true),
            BirthEnvironmentItem("15-16", "古代神殿の守護像の傍ら", "神紀文明や魔法文明の古い神殿跡で覚醒した。祈りの残響と豊かなマナがその身に宿っている。", true),
            BirthEnvironmentItem("21-22", "フロウライトの静寂の里", "少数の同族が集う地下の結晶集落で過ごした。言葉少なでも互いの輝きで意思を通わせていた。", true),
            BirthEnvironmentItem("23-24", "宝石商・貴族の館での保護", "美しい鉱物生命体として館に招かれて暮らしていた。やがて飾られるだけでなく自らの意志で歩み出した。", true),
            BirthEnvironmentItem("25-26", "海底洞窟・水脈の結晶層", "清らかな地下水脈に洗われる洞窟で生まれた。澄み切った水と光の屈折を何より愛している。", true),
            BirthEnvironmentItem("31-32", "火山帯の黒曜・紅玉鉱床", "灼熱の地熱とマグマの近くで結晶化した。内なる魂の輝きは情熱的で力強い。", true),
            BirthEnvironmentItem("33-34", "魔術師の研究塔の客人", "マナを豊富に蓄える体質に興味を持った魔術師と友人になり、知識と礼儀を学んだ。", true),
            BirthEnvironmentItem("35-36", "森に埋もれた露天鉱脈", "樹木の根が絡みつく地表近くの鉱脈で目覚めた。太陽の光と風の心地よさを誰よりも知っている。", true),
            BirthEnvironmentItem("41-42", "盗掘者からの脱出", "希少な結晶体として狙われたが、自らの力で撃退して自由を得た。悪意ある者への警戒心を備えている。", true),
            BirthEnvironmentItem("43-44", "辺境村の守り石と呼ばれて", "長年、村の祠の「御神体」のように親しまれていた。村の危機をきっかけに立ち上がり旅に出た。", true),
            BirthEnvironmentItem("45-46", "旅の吟遊詩人との出会い", "洞窟を訪れた詩人の歌に心を揺さぶられ、歌われるような物語を自ら体験したくなった。", true),
            BirthEnvironmentItem("51-52", "氷河の奥の氷晶洞", "極寒の氷河の奥で長い眠りから覚めた。静謐で揺るぎない精神力を持っている。", true),
            BirthEnvironmentItem("53-54", "大崩落からの地上露出", "大地震や魔域の影響で地層が隆起し、突如として地上の青空の下へ放り出された。", true),
            BirthEnvironmentItem("55-56", "レプラカーンの工房仲間", "地下遺跡で暮らすレプラカーンたちと仲良くなり、道具の扱いや外の世界の面白さを教わった。", true),
            BirthEnvironmentItem("61-62", "戦場跡のマナ結晶地", "かつての大戦のマナが大地に沈殿した場所で生まれた。戦う力と守る意志を本能的に理解している。", true),
            BirthEnvironmentItem("63-64", "星降る高原の隕石孔", "空から落ちた星石と大地のマナが交わるクレーターで目覚めた。夜空を見上げるのが習慣だ。", true),
            BirthEnvironmentItem("65-66", "悠久の記憶の断片", "数百年前に一度目覚め、再び眠りについていたらしい断片的な記憶がある。失われた縁を辿っている。", true)
        ),
        "dark_dwarf" to listOf(
            BirthEnvironmentItem("11-12", "深層地下都市の黒鉄炉", "地表の光が届かぬ地下深層の鍛冶都市で生まれた。槌音と溶鉱炉の炎が日常のすべてだった。", true),
            BirthEnvironmentItem("13-14", "蛮族との地下最前線", "地下迷宮から湧き出る蛮族や魔物と日夜戦う防衛坑道で育った。汎用蛮族語は敵を知るために覚えた。", true),
            BirthEnvironmentItem("15-16", "地上との交易中継砦", "深層と地上を結ぶ限られた交易拠点で育った。他種族の文化にも柔軟な視野を持っている。", true),
            BirthEnvironmentItem("21-22", "伝統ある武具匠の一門", "名高きダークドワーフの鍛冶一門に生まれた。己が振るう武器と鎧へのこだわりは誰にも負けない。", true),
            BirthEnvironmentItem("23-24", "一族の掟への反発", "閉鎖的で厳格な氏族の掟に息苦しさを覚え、自分の生き方を試すため地上へと足を踏み出した。", true),
            BirthEnvironmentItem("25-26", "崩落坑道からの生還者", "大規模な落盤事故や魔物襲撃を生き延びた。暗闇の中でも決して諦めない不屈の胆力がある。", true),
            BirthEnvironmentItem("31-32", "地上ドワーフとの混住街", "地上のドワーフたちと技術交流を行う鉱山街で育った。双方の流儀と誇りを理解している。", true),
            BirthEnvironmentItem("33-34", "古代地下鉄道・魔動機遺構", "魔法文明や魔動機文明の地下遺構に隣接する集落育ち。機械仕掛けや魔導技術にも馴染み深い。", true),
            BirthEnvironmentItem("35-36", "黒曜石の聖堂の守り手", "炎と鍛冶の神を独自の形で祀る地下聖堂の近くで育った。寡黙だが揺るがぬ信仰や信念を持つ。", true),
            BirthEnvironmentItem("41-42", "地下傭兵団の古参家庭", "迷宮探索や坑道警備を請け負う傭兵家庭で育った。実戦での連携と盾の重要性を叩き込まれた。", true),
            BirthEnvironmentItem("43-44", "希少鉱脈の探索一家", "未踏の地底湖や魔域周辺で希少金属を探す山師の一家に育った。危険を嗅ぎ分ける勘が鋭い。", true),
            BirthEnvironmentItem("45-46", "追放された氏族の末裔", "かつて政争や不祥事で深層都市を追われた一族の子。自らの武勲で誇りを取り戻そうとしている。", true),
            BirthEnvironmentItem("51-52", "蛮族捕虜からの奪還児", "幼い頃に蛮族の地下砦へ囚われたが、味方の突撃あるいは自力で脱出した。蛮族への敵愾心は強い。", true),
            BirthEnvironmentItem("53-54", "地底茸と醸造の職人家", "地下ならではの菌類栽培や強い蒸留酒を造る家で育った。過酷な環境を楽しむ余裕を知っている。", true),
            BirthEnvironmentItem("55-56", "ヴァグランツの坑道案内人", "地下迷宮に挑む放浪者たちの案内役を手伝って育った。外の冒険者たちの自由な気風に憧れた。", true),
            BirthEnvironmentItem("61-62", "魔神封じの玄室番", "古に封じられた魔神や奈落の裂け目を監視する一族に生まれた。禁忌の力への備えを怠らない。", true),
            BirthEnvironmentItem("63-64", "大都市の地下街育ち", "人間の大都市の地下区画に移り住んだ家庭で育った。表と裏の両方の社会に通じている。", true),
            BirthEnvironmentItem("65-66", "まだ見ぬ青空への憧れ", "天井のない空と海を一度自分の目で見てみたい――その純粋な好奇心が一族の門を出る理由だった。", true)
        )
    )

    // =========================================================================
    // 4. 幼少期の経験表（公式OPB 16種族 ＋ 未掲載種族・希少種バランス補完）
    // =========================================================================
    data class ChildhoodExperienceEntry(
        val roll: Int,
        val rollLabel: String = roll.toString(),
        val category: OpbCategory,
        val title: String,
        val tendency: String, // 青年期の経験表と直結する傾向キー
        val description: String,
        val baseTec: Int,
        val basePhy: Int,
        val baseSpi: Int,
        val sttA: Int,
        val sttB: Int,
        val sttC: Int,
        val sttD: Int,
        val sttE: Int,
        val sttF: Int,
        val isGeminiSupplement: Boolean
    ) {
        fun previewStats(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant): String {
            val dex = baseTec + sttA + variant.statModA
            val agi = baseTec + sttB + variant.statModB
            val str = basePhy + sttC + variant.statModC
            val vit = basePhy + sttD + variant.statModD
            val intV = baseSpi + sttE + variant.statModE
            val mnd = baseSpi + sttF + variant.statModF
            return "器$dex / 敏$agi / 筋$str / 生$vit / 知$intV / 精$mnd"
        }
    }

    data class ChildhoodLoreTemplate(
        val roll: Int,
        val tendency: String,
        val title: String,
        val description: String,
        val offsets: IntArray, // A..F relative offsets before dice-bound clamping & sum normalization
        val priorityOrder: IntArray // stat indices 0..5 to absorb remainder
    )

    private val WARRIOR_TEMPLATES = listOf(
        ChildhoodLoreTemplate(1, "命中重視", "武術の基礎を徹底的に叩き込まれた", "正確な一撃こそ勝利の鍵だと教わり、反復鍛練を欠かさなかった。", intArrayOf(+3, 0, +1, 0, -2, -2), intArrayOf(0, 2, 1, 3, 5, 4)),
        ChildhoodLoreTemplate(2, "回避重視", "身軽さと反射神経で誰にも負けなかった", "相手の動きを見切ってかわす天性の身のこなしを磨いて育った。", intArrayOf(+1, +3, -1, -1, -1, -1), intArrayOf(1, 0, 2, 3, 5, 4)),
        ChildhoodLoreTemplate(3, "打点重視", "過酷な力仕事や荒波に揉まれて育った", "重い荷や得物を振り回す日々が、圧倒的な膂力と破壊力を育てた。", intArrayOf(0, -1, +3, +1, -2, -1), intArrayOf(2, 3, 0, 1, 5, 4)),
        ChildhoodLoreTemplate(4, "バランス", "実戦さながらの喧嘩や模擬戦に明け暮れた", "攻守に偏りなく鍛え上げ、どんな戦況でも崩れない基礎を築いた。", intArrayOf(+1, +1, +1, +1, -2, -2), intArrayOf(2, 0, 3, 1, 5, 4)),
        ChildhoodLoreTemplate(5, "耐久重視", "誰よりもタフで倒れないのが誇りだった", "厳しい自然や稽古に耐え抜き、強靭な肉体と不屈の生命力を得た。", intArrayOf(-1, -1, +1, +3, -1, -1), intArrayOf(3, 2, 5, 0, 1, 4)),
        ChildhoodLoreTemplate(6, "汎用探索", "野山や街角を駆け回り機転を磨いた", "戦うだけでなく周囲を観察し素早く動く知恵と俊敏さを身につけた。", intArrayOf(+1, +2, 0, -1, +1, -3), intArrayOf(1, 0, 4, 2, 3, 5))
    )

    private val SCOUT_TEMPLATES = listOf(
        ChildhoodLoreTemplate(1, "戦闘重視", "急所を突く手練手管を磨いた", "手先の器用さと一瞬の踏み込みで敵を仕留める技を体得した。", intArrayOf(+3, +1, +1, -1, -2, -2), intArrayOf(0, 1, 2, 3, 4, 5)),
        ChildhoodLoreTemplate(2, "戦闘重視", "疾風のように駆け抜ける脚力を得た", "誰にも捕まらない俊足と体捌きで、戦場を自在に翻弄した。", intArrayOf(+1, +3, +1, -1, -2, -2), intArrayOf(1, 0, 2, 3, 4, 5)),
        ChildhoodLoreTemplate(3, "汎用", "あらゆる雑務と裏仕事を器用にこなした", "目端が利き、探索にも戦闘にもそつなく対応できる総合力を養った。", intArrayOf(+1, +1, 0, 0, +1, -3), intArrayOf(0, 1, 4, 2, 3, 5)),
        ChildhoodLoreTemplate(4, "探索重視", "気配を消して潜むかくれんぼの達人だった", "物音ひとつ立てずに忍び寄り、誰より早く異変を察知できた。", intArrayOf(+1, +3, -2, -1, +1, -2), intArrayOf(1, 4, 0, 3, 5, 2)),
        ChildhoodLoreTemplate(5, "探索重視", "錠前や仕掛けの構造を解き明かすのに夢中だった", "鋭い観察眼と繊細な指先で、隠された罠や秘密を見抜いてきた。", intArrayOf(+2, +1, -2, -2, +3, -2), intArrayOf(4, 0, 1, 5, 3, 2)),
        ChildhoodLoreTemplate(6, "戦闘重視", "狩りや実戦で一撃必中の狙いを鍛えた", "弓や刃に力を乗せ、確実に獲物を射抜く実戦感覚を培った。", intArrayOf(+2, +1, +2, -1, -2, -2), intArrayOf(0, 2, 1, 3, 4, 5))
    )

    private val SUPPORT_TEMPLATES = listOf(
        ChildhoodLoreTemplate(1, "純粋魔法使い", "寝食を忘れて魔導や世界の理に没頭した", "並外れた知性と探究心で、誰よりも深い知識と魔力を開花させた。", intArrayOf(-2, -1, -2, 0, +4, +1), intArrayOf(4, 5, 3, 1, 0, 2)),
        ChildhoodLoreTemplate(2, "汎用魔法使い", "師のもとで理論と実技をバランスよく修めた", "高い知力を軸に、旅にも耐えうる安定した基礎能力を身につけた。", intArrayOf(-1, 0, -2, 0, +3, 0), intArrayOf(4, 5, 1, 3, 0, 2)),
        ChildhoodLoreTemplate(3, "精神重視", "祈りや瞑想を通じて揺るぎない精神を養った", "豊富なマナと強い精神抵抗力を備え、長期戦でも仲間を支え抜く。", intArrayOf(-2, -1, -2, +1, +1, +3), intArrayOf(5, 4, 3, 1, 0, 2)),
        ChildhoodLoreTemplate(4, "耐久重視", "野外での採集や長旅にも負けない体力を培った", "後衛であっても簡単には倒れない生命力と確かな知性を兼ね備える。", intArrayOf(-2, -1, -1, +2, +2, 0), intArrayOf(4, 3, 5, 1, 0, 2)),
        ChildhoodLoreTemplate(5, "汎用探索", "書斎だけでなく遺跡や街を巡り見聞を広めた", "知識に加えて観察や身のこなしにも優れ、探索面でも頼りになる。", intArrayOf(+1, +1, -2, -1, +2, -1), intArrayOf(4, 0, 1, 5, 3, 2)),
        ChildhoodLoreTemplate(6, "バランス", "仲間や地域の人々を助けながら幅広く学んだ", "極端な弱点がなく、支援・知識・護身を堅実にこなせる素養を得た。", intArrayOf(0, 0, -1, 0, +2, -1), intArrayOf(4, 5, 0, 1, 3, 2))
    )

    private val MAGIC_WARRIOR_TEMPLATES = listOf(
        ChildhoodLoreTemplate(1, "命中+魔力", "剣技と魔導の双方を同時に研鑽した", "正確な武器さばきと鋭い魔力を両立させ、魔力撃や複合戦術に秀でる。", intArrayOf(+2, -1, 0, -1, +3, -3), intArrayOf(4, 0, 2, 5, 3, 1)),
        ChildhoodLoreTemplate(2, "バランス", "文武両道を旨とする師や環境で鍛えられた", "前衛としての武勇と魔法使いとしての知性を無理なく兼ね備えている。", intArrayOf(+1, 0, +1, 0, +1, -3), intArrayOf(4, 2, 0, 3, 5, 1)),
        ChildhoodLoreTemplate(3, "耐久重視", "前線で魔法を唱え抜くための頑健さを鍛えた", "敵の猛攻を受け止めながら戦線を維持する生命力と知力を備える。", intArrayOf(0, -2, +1, +2, +1, -2), intArrayOf(3, 4, 2, 5, 0, 1)),
        ChildhoodLoreTemplate(4, "命中+魔力", "魔力の流れを刃や拳に乗せる感覚を掴んだ", "高い知力を武器に、魔法と近接攻撃を自在に織り交ぜて戦える。", intArrayOf(+1, -1, 0, -1, +3, -2), intArrayOf(4, 0, 5, 2, 3, 1)),
        ChildhoodLoreTemplate(5, "バランス", "重い武具と魔導具の両方を扱う修練を積んだ", "確かな筋力と魔力を併せ持ち、攻守ともに頼れる魔法戦士となった。", intArrayOf(0, -2, +2, 0, +2, -2), intArrayOf(2, 4, 3, 0, 5, 1)),
        ChildhoodLoreTemplate(6, "耐久重視", "過酷な試練を精神力と体力の双方で乗り越えた", "潤沢なMPと粘り強いHPを両立し、継戦能力に優れている。", intArrayOf(-1, -2, 0, +1, +1, +1), intArrayOf(5, 4, 3, 2, 0, 1))
    )

    // 未掲載種族固有のフレーバー接頭辞（Gemini補完であることを明示しつつ種族らしさを表現）
    private fun raceSpecificChildhoodFlavor(parentRaceId: String, category: OpbCategory, roll: Int, baseTitle: String): String {
        return when (parentRaceId) {
            "spriggan" -> when (category) {
                OpbCategory.WARRIOR -> listOf("巨人化の制御稽古：", "古妖精の武芸伝承：", "怪力と小兵の切り替え：", "義賊流の実戦剣術：", "巨岩担ぎの鍛練：", "山野を駆ける斥候武術：")[roll - 1] + baseTitle
                OpbCategory.SCOUT -> listOf("小柄な体躯を活かした奇襲：", "屋根伝いの疾走：", "裏路地と遺跡の渡り歩き：", "気配断ちの隠密術：", "古代遺構の罠外し：", "大物狩りの狙撃修練：")[roll - 1] + baseTitle
                OpbCategory.SUPPORT -> listOf("魔法文明語と巨人語の解読：", "古妖精の伝承研究：", "巨人の魂を鎮める瞑想：", "薬草と鉱石の採集旅：", "遺跡碑文のフィールド調査：", "一族の知恵袋としての学び：")[roll - 1] + baseTitle
                OpbCategory.MAGIC_WARRIOR -> listOf("巨人の剛腕と魔力の融合：", "古騎士団の魔導武術：", "魔力を纏う不屈の守り：", "秘宝と魔剣の扱い：", "巨人化と補助魔法の連携：", "古妖精の加護と鍛練：")[roll - 1] + baseTitle
            }
            "abyssborne" -> when (category) {
                OpbCategory.WARRIOR -> listOf("アビスの異能を御する武芸：", "呪いを力に変える体捌き：", "異形の剛力を活かす鍛練：", "生き残るための実戦闘争：", "奈落の侵蝕に耐える肉体：", "魔域周辺の警戒巡回：")[roll - 1] + baseTitle
                OpbCategory.SCOUT -> listOf("闇夜に紛れる急所突き：", "追手を振り切る疾走：", "裏社会での処世と機転：", "異形を隠す隠密歩法：", "魔域の罠と魔力感知：", "アビスの眼差しによる狙撃：")[roll - 1] + baseTitle
                OpbCategory.SUPPORT -> listOf("奈落とマナの構造研究：", "魔域対策の実践魔術：", "アビスカースを抑える精神修養：", "過酷な旅に耐える養生法：", "アビスシャードの探索知識：", "同じ境遇の者を癒やす学び：")[roll - 1] + baseTitle
                OpbCategory.MAGIC_WARRIOR -> listOf("奈落因子と魔力の共鳴撃：", "魔剣と呪術の複合修練：", "魔域最前線の重装防衛：", "異形の部位に魔力を宿す技：", "剛力と魔導の二刀流：", "呪いに屈せぬ心身の鍛練：")[roll - 1] + baseTitle
            }
            "highman" -> when (category) {
                OpbCategory.WARRIOR -> listOf("魔法文明式・理論剣術：", "短命を補う高速体術：", "魔導具併用を前提とした筋力鍛練：", "学院武闘科の総合教練：", "虚弱を克服する徹底養生：", "遺跡踏破のための実地訓練：")[roll - 1] + baseTitle
                OpbCategory.SCOUT -> listOf("精密な急所解剖学の応用：", "風を切る軽業の修練：", "調査団仕込みの万能技術：", "マナの流れを読む隠密術：", "古代魔導錠の解錠研究：", "弾道計算に基づく精密射撃：")[roll - 1] + baseTitle
                OpbCategory.SUPPORT -> listOf("［魔法の申し子］の英才研鑽：", "魔術学院の首席カリキュラム：", "膨大なマナを統御する瞑想：", "フィールドワーク重視の魔導学：", "古代文献と遺跡の現地調査：", "人々の暮らしを支える実用魔術：")[roll - 1] + baseTitle
                OpbCategory.MAGIC_WARRIOR -> listOf("魔力撃の理論と実践極致：", "魔法文明の魔導騎士教練：", "障壁魔術と前衛戦闘の両立：", "詠唱と斬撃の同時制御：", "魔導武具を振るう体幹強化：", "マナ循環による持久戦術：")[roll - 1] + baseTitle
            }
            "flowlight" -> when (category) {
                OpbCategory.WARRIOR -> listOf("硬質結晶の精密打撃：", "光の屈折を纏う体捌き：", "鉱物肉体の質量を乗せた剛撃：", "攻防一体の結晶武術：", "ダイヤモンド級の硬度鍛練：", "地脈と洞窟を巡る踏破術：")[roll - 1] + baseTitle
                OpbCategory.SCOUT -> listOf("鋭利な結晶刃の精密操作：", "滑空するような静音移動：", "地下迷宮での多芸な適応：", "鉱脈と同化する擬態潜伏：", "微細な振動を読む罠解除：", "光線を射抜くような狙撃：")[roll - 1] + baseTitle
                OpbCategory.SUPPORT -> listOf("結晶核に宿る純粋魔導：", "地脈マナの穏やかな循環：", "［魂の輝き］を澄ます悠久の瞑想：", "風化を知らぬ鉱物の持久力：", "地質・鉱物・遺跡の深い見識：", "仲間を照らす慈愛の光彩：")[roll - 1] + baseTitle
                OpbCategory.MAGIC_WARRIOR -> listOf("豊富な内包MPを叩き込む魔力撃：", "鉱物装甲と魔法の攻防一体：", "前線に聳え立つ結晶の要塞：", "プリズムの如き魔力収束斬：", "重厚な一撃と支援魔術の両立：", "尽きせぬマナと硬度の持久戦：")[roll - 1] + baseTitle
            }
            "dark_dwarf" -> when (category) {
                OpbCategory.WARRIOR -> listOf("黒鉄槌の精密鍛冶打ち：", "坑道戦の巧みな足運び：", "溶鉱炉で鍛えた鋼の豪腕：", "深層防衛隊の正統武芸：", "落盤にも耐える不沈の肉体：", "暗闇の地下迷宮での斥候戦：")[roll - 1] + baseTitle
                OpbCategory.SCOUT -> listOf("鍛冶師の目利きによる急所狙い：", "地下坑道を駆ける軽快な歩法：", "開拓と防衛の万能職人技：", "闇に溶け込む深層の潜伏術：", "古代地下遺構の機構解析：", "弩と投擲による坑道迎撃：")[roll - 1] + baseTitle
                OpbCategory.SUPPORT -> listOf("深層に眠る古代知識の探究：", "ルーンと魔導の実践鍛練：", "炎と黒鉄への揺るがぬ祈り：", "過酷な地底行軍を耐える体力：", "鉱脈・魔物・蛮族語の調査学：", "氏族を支える堅実な支援術：")[roll - 1] + baseTitle
                OpbCategory.MAGIC_WARRIOR -> listOf("鍛え上げた武器に宿す魔力撃：", "重装と魔術を兼ねる深層衛士：", "鋼の守りと不屈の精神抵抗：", "炎と魔力を纏う一撃：", "黒鉄の武具と召喚・森羅の融合：", "長き地下戦を戦い抜く心身：")[roll - 1] + baseTitle
            }
            else -> baseTitle
        }
    }

    private fun pickCategoryBaseStats(
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        category: OpbCategory
    ): Triple<Int, Int, Int> {
        val births = ArcaneRelicRaceCatalog.birthsForParentRace(variant.parentRaceId)
        // 希少種で親種族と基礎技体心が異なる場合は希少種自身の baseTec/basePhy/baseSpi を基準にカテゴリ補正を反映
        val stdParent = ArcaneRelicRaceCatalog.ALL_VARIANTS.firstOrNull {
            it.parentRaceId == variant.parentRaceId && !it.isRareSpecies
        }
        val hasCustomRareBase = variant.isRareSpecies && stdParent != null &&
            (variant.baseTec != stdParent.baseTec || variant.basePhy != stdParent.basePhy || variant.baseSpi != stdParent.baseSpi)

        if (hasCustomRareBase || births.isEmpty()) {
            return when (category) {
                OpbCategory.WARRIOR -> Triple(variant.baseTec, variant.basePhy + 1, (variant.baseSpi - 1).coerceAtLeast(1))
                OpbCategory.SCOUT -> Triple(variant.baseTec + 1, variant.basePhy, (variant.baseSpi - 1).coerceAtLeast(1))
                OpbCategory.SUPPORT -> Triple((variant.baseTec - 1).coerceAtLeast(1), (variant.basePhy - 1).coerceAtLeast(1), variant.baseSpi + 2)
                OpbCategory.MAGIC_WARRIOR -> Triple(variant.baseTec, variant.basePhy, variant.baseSpi)
            }
        }

        val preferredSpecs = when (category) {
            OpbCategory.WARRIOR -> listOf("ファイター", "グラップラー", "フェンサー")
            OpbCategory.SCOUT -> listOf("スカウト", "シューター", "フェンサー")
            OpbCategory.SUPPORT -> listOf("ソーサラー", "コンジャラー", "プリースト", "ドルイド", "デーモンルーラー", "フェアリーテイマー", "アルケミスト", "ライダー")
            OpbCategory.MAGIC_WARRIOR -> listOf("ファイター", "フェンサー", "ソーサラー", "ドルイド", "デーモンルーラー")
        }
        val matched = births.firstOrNull { b -> preferredSpecs.any { b.initialSkillsSpec.contains(it) } }
            ?: births.first()
        return Triple(matched.tec, matched.phy, matched.spi)
    }

    /**
     * 種族・希少種のダイス式（`2d`, `1d`, `2d+6`, `1d+6` 等）の最小値・最大値・期待値合計を厳密に守りながら、
     * カテゴリ×傾向（1〜6）ごとの能力値 A〜F を算出する。
     */
    private fun officialRaceNameJa(parentRaceId: String): String? = when (parentRaceId) {
        "human" -> "人間"
        "elf" -> "エルフ"
        "dwarf" -> "ドワーフ"
        "tabbit" -> "タビット"
        "runefolk" -> "ルーンフォーク"
        "nightmare" -> "ナイトメア"
        "lycanthrope" -> "リカント"
        "lildraken" -> "リルドラケン"
        "grassrunner" -> "グラスランナー"
        "melia" -> "メリア"
        "tience" -> "ティエンス"
        "leprechaun" -> "レプラカーン"
        "alf" -> "アルヴ"
        "weakling" -> "ウィークリング"
        "shadow" -> "シャドウ"
        "soleil" -> "ソレイユ"
        else -> null
    }

    fun getChildhoodTableFor(
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        category: OpbCategory,
        db: Sw25Database? = null
    ): List<ChildhoodExperienceEntry> {
        val isGemini = !isOfficialOpbStandardVariant(variant)
        val (bTec, bPhy, bSpi) = pickCategoryBaseStats(variant, category)
        // 公式OPB掲載16種族は sw25_master.db の公式D66『幼少期の経験』表（OPB pp.70-89）を最優先でロード！
        val raceJa = officialRaceNameJa(variant.parentRaceId)
        if (db != null && raceJa != null && !variant.isRareSpecies) {
            val dbRows = db.loadCreationRows("childhood_experience", "$raceJa:${category.label}")
            if (dbRows.isNotEmpty()) {
                val parsed = dbRows.mapIndexedNotNull { idx, r ->
                    try {
                        val o = JSONObject(r.entryJson)
                        val rawExp = o.optString("experience", "").trim()
                        val openIdx = rawExp.lastIndexOf('(').takeIf { it >= 0 } ?: rawExp.lastIndexOf('（')
                        val closeIdx = rawExp.lastIndexOf(')').takeIf { it >= 0 } ?: rawExp.lastIndexOf('）')
                        val extractedTendency = if (openIdx >= 0 && closeIdx > openIdx + 1) {
                            rawExp.substring(openIdx + 1, closeIdx).trim()
                        } else {
                            when (category) {
                                OpbCategory.WARRIOR -> "バランス"
                                OpbCategory.SCOUT -> "汎用"
                                OpbCategory.SUPPORT -> "汎用魔法使い"
                                OpbCategory.MAGIC_WARRIOR -> "バランス"
                            }
                        }
                        val cleanTitle = if (openIdx > 0) rawExp.substring(0, openIdx).trim() else rawExp
                        val mods = o.optJSONObject("ability_modification") ?: return@mapIndexedNotNull null
                        val nonRec = o.optString("non_recommended_type", "").takeIf { it.isNotBlank() && it != "null" }
                        val descBase = o.optString("description", "")
                        val fullDesc = if (nonRec != null) "$descBase（※非推奨タイプ:$nonRec）" else descBase
                        ChildhoodExperienceEntry(
                            roll = idx + 1,
                            rollLabel = o.optString("dice_roll", r.rollKey),
                            category = category,
                            title = cleanTitle.ifBlank { rawExp },
                            tendency = extractedTendency,
                            description = fullDesc,
                            baseTec = bTec,
                            basePhy = bPhy,
                            baseSpi = bSpi,
                            sttA = mods.optInt("A", 7),
                            sttB = mods.optInt("B", 7),
                            sttC = mods.optInt("C", 7),
                            sttD = mods.optInt("D", 7),
                            sttE = mods.optInt("E", 7),
                            sttF = mods.optInt("F", 7),
                            isGeminiSupplement = false
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                if (parsed.isNotEmpty()) return parsed
            }
        }
        val diceSpecs = listOf(variant.diceA, variant.diceB, variant.diceC, variant.diceD, variant.diceE, variant.diceF)
        val mins = IntArray(6)
        val maxs = IntArray(6)
        val avgs = DoubleArray(6)
        for (i in 0..5) {
            val (cnt, bonus) = Sw25Calc.parseDiceSpec(diceSpecs[i])
            val c = cnt.coerceAtLeast(1)
            mins[i] = c * 1 + bonus
            maxs[i] = c * 6 + bonus
            avgs[i] = c * 3.5 + bonus
        }
        val targetSum = avgs.sum().roundToInt()

        val templates = when (category) {
            OpbCategory.WARRIOR -> WARRIOR_TEMPLATES
            OpbCategory.SCOUT -> SCOUT_TEMPLATES
            OpbCategory.SUPPORT -> SUPPORT_TEMPLATES
            OpbCategory.MAGIC_WARRIOR -> MAGIC_WARRIOR_TEMPLATES
        }

        return templates.map { tpl ->
            val vals = IntArray(6) { idx ->
                // 1d の項目では振れ幅を約半分に抑えて極端な張り付きを防ぐ
                val rangeSpan = maxs[idx] - mins[idx]
                val scaledOffset = if (rangeSpan <= 5) {
                    (tpl.offsets[idx] * 0.6).roundToInt()
                } else {
                    tpl.offsets[idx]
                }
                (avgs[idx].roundToInt() + scaledOffset).coerceIn(mins[idx], maxs[idx])
            }
            var diff = targetSum - vals.sum()
            var guard = 0
            while (diff != 0 && guard < 24) {
                guard++
                if (diff > 0) {
                    for (pIdx in tpl.priorityOrder) {
                        if (diff == 0) break
                        if (vals[pIdx] < maxs[pIdx]) {
                            vals[pIdx] += 1
                            diff -= 1
                        }
                    }
                } else {
                    for (pIdx in tpl.priorityOrder.reversed()) {
                        if (diff == 0) break
                        if (vals[pIdx] > mins[pIdx]) {
                            vals[pIdx] -= 1
                            diff += 1
                        }
                    }
                }
            }
            val title = if (isGemini) {
                raceSpecificChildhoodFlavor(variant.parentRaceId, category, tpl.roll, tpl.title)
            } else {
                tpl.title
            }
            val desc = if (isGemini) {
                "${tpl.description}（※${variant.displayName}のダイス期待値合計${targetSum}に合わせてバランス調整済）"
            } else {
                tpl.description
            }
            ChildhoodExperienceEntry(
                roll = tpl.roll,
                category = category,
                title = title,
                tendency = tpl.tendency,
                description = desc,
                baseTec = bTec,
                basePhy = bPhy,
                baseSpi = bSpi,
                sttA = vals[0],
                sttB = vals[1],
                sttC = vals[2],
                sttD = vals[3],
                sttE = vals[4],
                sttF = vals[5],
                isGeminiSupplement = isGemini
            )
        }
    }

    // =========================================================================
    // 5. 種族別の成人年齢・加齢係数（OPB p.68, p.98 準拠 ＋ 未掲載種族補完）
    // =========================================================================
    data class RaceAgingProfile(
        val adultAge: Double,
        val ageMultiplier: Double,
        val unitLabel: String = "歳",
        val prefixLabel: String = "",
        val isGeminiSupplement: Boolean = false
    )

    fun agingProfileFor(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant): RaceAgingProfile {
        return when {
            variant.id == "melia_short" || variant.id == "fungi_melia" ->
                RaceAgingProfile(0.5, 0.15, "歳", "", variant.isRareSpecies)
            variant.id == "melia_long" || variant.id == "carnivorous_melia" ->
                RaceAgingProfile(20.0, 3.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "runefolk" ->
                RaceAgingProfile(1.0, 0.5, "年", "稼働", variant.isRareSpecies)
            variant.parentRaceId == "elf" || variant.id == "nightmare_elf" ->
                RaceAgingProfile(75.0, 5.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "dwarf" || variant.id == "nightmare_dwarf" ->
                RaceAgingProfile(30.0, 2.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "tabbit" ->
                RaceAgingProfile(10.0, 0.5, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "lycanthrope" ->
                RaceAgingProfile(15.0, 1.5, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "lildraken" || variant.id == "nightmare_lildraken" ->
                RaceAgingProfile(30.0, 3.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "grassrunner" ->
                RaceAgingProfile(30.0, 2.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "tience" ->
                RaceAgingProfile(12.0, 0.5, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "leprechaun" ->
                RaceAgingProfile(30.0, 2.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "alf" ->
                RaceAgingProfile(35.0, 2.5, "歳", "", false)
            variant.parentRaceId == "soleil" || variant.id == "soleil_nightmare" ->
                RaceAgingProfile(45.0, 3.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "shadow" || variant.id == "shadow_nightmare" ->
                RaceAgingProfile(15.0, 1.0, "歳", "", variant.isRareSpecies)
            variant.parentRaceId == "weakling" ->
                RaceAgingProfile(15.0, 1.0, "歳", "", false)
            // --- OPB未掲載種族（AR寿命データに基づくGeminiバランス補完） ---
            variant.parentRaceId == "spriggan" -> // 寿命350年
                RaceAgingProfile(45.0, 3.0, "歳", "", true)
            variant.parentRaceId == "abyssborne" -> // 寿命100年
                RaceAgingProfile(15.0, 1.0, "歳", "", true)
            variant.parentRaceId == "highman" -> // 寿命約30年（早熟・短命）
                RaceAgingProfile(10.0, 0.4, "歳", "", true)
            variant.parentRaceId == "flowlight" -> // 寿命約400年（結晶生命）
                RaceAgingProfile(50.0, 4.0, "年", "覚醒", true)
            variant.parentRaceId == "dark_dwarf" -> // 寿命約200年
                RaceAgingProfile(30.0, 2.0, "歳", "", true)
            else ->
                RaceAgingProfile(15.0, 1.0, "歳", "", false)
        }
    }

    fun calculateFormattedAge(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant, happeningExtraHumanYears: Int): String {
        val prof = agingProfileFor(variant)
        val rawYears = prof.adultAge + happeningExtraHumanYears * prof.ageMultiplier
        return if (rawYears < 2.0 && prof.unitLabel == "歳") {
            val months = (rawYears * 12.0).roundToInt().coerceAtLeast(6)
            "${months}ヶ月"
        } else {
            val rounded = rawYears.roundToInt().coerceAtLeast(1)
            "${prof.prefixLabel}${rounded}${prof.unitLabel}"
        }
    }

    // =========================================================================
    // 6. OPB未掲載種族用「ランダム名前決定表」（D66 各36行：男性名・女性名・姓/二つ名）
    //    ※すべて【※Gemini独自補完（公式OPB未掲載種族用）】を明記
    // =========================================================================
    data class D66NameRow(
        val d66: String,
        val maleName: String,
        val femaleName: String,
        val surname: String
    )

    data class SupplementNameTable(
        val tableId: String,
        val title: String,
        val applicableParentRaceIds: Set<String>,
        val defaultSingleNameOnly: Boolean = false,
        val rows: List<D66NameRow>
    )

    private val D66_KEYS: List<String> = buildList {
        for (a in 1..6) for (b in 1..6) add("$a$b")
    }

    private fun buildD66Rows(
        males: List<String>,
        females: List<String>,
        surnames: List<String>
    ): List<D66NameRow> = D66_KEYS.mapIndexed { idx, key ->
        D66NameRow(
            d66 = key,
            maleName = males[idx % males.size],
            femaleName = females[idx % females.size],
            surname = surnames[idx % surnames.size]
        )
    }

    val GEMINI_SUPPLEMENT_NAME_TABLES: List<SupplementNameTable> = listOf(
        // 1. スプリガン（古妖精郷・ケルト／ゲール伝承風の響き）
        SupplementNameTable(
            tableId = "gemini_spriggan",
            title = "スプリガンに見られる姓名 $BADGE_GEMINI_SUPP",
            applicableParentRaceIds = setOf("spriggan"),
            rows = buildD66Rows(
                males = listOf(
                    "ガウェイン", "フィンガル", "ブレンダン", "コルム", "ディアミド", "エイダン",
                    "リアム", "キアラン", "コンラッド", "オーエン", "タリエシン", "ロナン",
                    "ファーガス", "マードック", "ダグラス", "ケラン", "ローカン", "シェイマス",
                    "ニアル", "ブライアン", "カハル", "ドナル", "エムリス", "グリフィス",
                    "イオアン", "ケンドリック", "マ독ック".replace("독", "ド"), "オスカー", "パドリック", "クインラン",
                    "ルアリ", "スレイン", "トリスタン", "ウルスター", "ヴォーガン", "イェイツ"
                ),
                females = listOf(
                    "アイリーン", "ブリージッド", "キアラ", "ディアドラ", "エリン", "フィオナ",
                    "グウェン", "イゾルデ", "キーラ", "リアノン", "メイヴ", "ニーヴ",
                    "オーラ", "ローナ", "シヴォーン", "タラ", "ウーナ", "ヴィヴィアン",
                    "アリアンロッド", "ブロンウェン", "カトリーナ", "デメルザ", "エロウエン", "フェイ",
                    "グレース", "ヘイゼル", "アイラ", "ジェナ", "ケイトリン", "リネット",
                    "モイラ", "ネッサ", "オウェナ", "プリムローズ", "ロвена".replace("вена", "ウェナ"), "セレナ"
                ),
                surnames = listOf(
                    "マクダウェル", "オコナー", "フィッツロイ", "キルケニー", "グレゴール", "ダンモア",
                    "ケアーン", "ブラックソーン", "オークシールド", "ストラスモア", "ペンハリガン", "トレヴェリアン",
                    "マクラウド", "ギャラガー", "キンロス", "ロックハート", "モントローズ", "ネヴィン",
                    "オサリヴァン", "ペン دراゴン".replace(" درا", "ドラ"), "クインシー", "レッドメイン", "シンクレア", "タムワース",
                    "アバクロンビー", "バルフォア", "キャラハン", "ドラモンド", "エルフィン", "フォーサイス",
                    "グレンフェル", "ハリデイ", "インヴァネス", "ケルトハート", "ラングデイル", "マッキントッシュ"
                )
            )
        ),
        // 2. アビスボーン（奈落の魔域の影響を帯びたゴシック・古語風の響き）
        SupplementNameTable(
            tableId = "gemini_abyssborne",
            title = "アビスボーンに見られる姓名 $BADGE_GEMINI_SUPP",
            applicableParentRaceIds = setOf("abyssborne"),
            rows = buildD66Rows(
                males = listOf(
                    "アシュレイ", "ヴァルター", "カイン", "ダミアン", "エドガー", "ファウスト",
                    "ギデオン", "ハーヴェイ", "イグナシオ", "ジュリアン", "クロウ", "ルシアン",
                    "マリウス", "ノクティス", "オルフェ", "パーシヴァル", "クエンティン", "レイヴン",
                    "セヴェルス", "テオバルト", "ウリエル", "ヴィクター", "ウォルター", "ゼノン",
                    "アルカディ", "バスティアン", "コルネリウス", "ドリアン", "エゼキエル", "フェリクス",
                    "ガブリエル", "ヘクトル", "アイザック", "ジェレマイア", "カスパー", "ラザロ"
                ),
                females = listOf(
                    "アビゲイル", "ベアトリーチェ", "カミラ", "ダリア", "エレノア", "フランチェスカ",
                    "ジゼル", "ヘ카テー".replace("카", "カ"), "イリス", "ジュリエット", "クラリッサ", "リリス",
                    "モルガナ", "ノエリア", "オフィーリア", "ペルセフォネ", "レジーナ", "サロメ",
                    "テレジア", "ウルリカ", "ヴァイオレット", "ウィロー", "ゼノビア", "イヴェット",
                    "アナスタシア", "ブランシュ", "セシリア", "ドロテア", "エヴァンジェリン", "フローレンス",
                    "グロリア", "ヘレナ", "イゾルデ", "コーデリア", "ルクレツィア", "ミリアム"
                ),
                surnames = listOf(
                    "アッシュフィールド", "ブラックウッド", "クロウリー", "ダークウォーター", "エヴァーモア", "フロストボーン",
                    "グリムショー", "ホロウベイル", "アイアンソーン", "ナイトシェイド", "ロックウッド", "モーンスター",
                    "ネザーフィールド", "オブシディアン", "ペンドルトン", "レイヴンズクロフト", "シャドウブルック", "ソーンヒル",
                    "アンバーベイル", "ヴェイルモント", "ウィザースプーン", "アビスウォーカー", "ブラッドウェル", "クレストフォール",
                    "ダスクミア", "エクリプス", "フォーセイクン", "グレイヴス", "ホーソーン", "インクウェル",
                    "キルバーン", "ラングレー", "メルローズ", "ノクターン", "オーヴァーブルック", "スターリング"
                )
            )
        ),
        // 3. ハイマン（魔法文明期・古代ラテン学派風の格調高い姓名）
        SupplementNameTable(
            tableId = "gemini_highman",
            title = "ハイマンに見られる姓名 $BADGE_GEMINI_SUPP",
            applicableParentRaceIds = setOf("highman"),
            rows = buildD66Rows(
                males = listOf(
                    "アウレリウス", "カッシウス", "ドミナント", "エ밀リウス".replace("밀", "ミ"), "フラヴィウス", "ガイウス",
                    "ホラティウス", "ユリウス", "クラウディウス", "ルキウス", "マルクス", "ネロ",
                    "オクタヴィウス", "プブリウス", "クィントゥス", "レグルス", "セネカ", "ティベリウス",
                    "ウァレリウス", "ウェルギリウス", "ゼフィリヌス", "アルベルトゥス", "ベネディクト", "キプリアヌス",
                    "デメトリウス", "エラスムス", "ファ비아ヌス".replace("비아", "ビア"), "グレゴリウス", "ヒエロニムス", "イシドロス",
                    "レオナルドゥス", "マクシミリアン", "ニコラウス", "オリゲネス", "プロメテウス", "シルウェステル"
                ),
                females = listOf(
                    "アウレリア", "コルネリア", "ドミティラ", "エミリア", "フラヴィア", "グラティア",
                    "ホノリア", "ユリア", "クラウディア", "ルキア", "マルケラ", "ノヴァ",
                    "オクタヴィア", "プリスキラ", "クィンティア", "レギーナ", "サビーナ", "タティアナ",
                    "ウァレリア", "ウェスタ", "ゼフィラ", "アルマ", "ベアトリクス", "カエシリア",
                    "ディアナ", "エウゲニア", "フェリキタス", "グロリア", "ヘレナ", "イレーネ",
                    "ラヴィニア", "ミネルヴァ", "ナタリア", "オリヴィア", "パウラ", "シルヴィア"
                ),
                surnames = listOf(
                    "アルカナム", "カリマクス", "カ엘レスティス".replace("엘", "エ"), "ドクトリナ", "エレメンタ", "フォルナクス",
                    "グロリアス", "ヘルメティカ", "イ루미ナ".replace("루미", "ルミ"), "ユスティティア", "クロニカ", "ルミナリア",
                    "マギステル", "ノビリタス", "オプス・マグナ", "プリマ・マテリア", "クィンテッセンス", "ルナ・ステラ",
                    "サピエンティア", "テ오리아".replace("오리아", "オリア"), "ウニヴェルサ", "ウェリタス", "ア스트ラリス".replace("스트", "スト"), "ベラトリクス",
                    "カノニクス", "ディヴィナ", "エテルナ", "フォンス", "グラヴィタス", "ヒストリア",
                    "インペリウム", "レクトール", "メモリア", "ネクサス", "オルビス", "スクリプトール"
                )
            )
        ),
        // 4. フロウライト（鉱物・宝石・結晶・光彩に由来する名前）
        SupplementNameTable(
            tableId = "gemini_flowlight",
            title = "フロウライトに見られる結晶名・輝称 $BADGE_GEMINI_SUPP",
            applicableParentRaceIds = setOf("flowlight"),
            defaultSingleNameOnly = true,
            rows = buildD66Rows(
                males = listOf(
                    "クォーツ", "オニキス", "ベリル", "トパーズ", "ジルコン", "スピネル",
                    "ガーネット", "アゲート", "ジャスパー", "ラピス", "オブシダン", "パイライト",
                    "カルサイト", "セレナイト", "マラカイト", "ソーダライト", "ロードナイト", "カイヤナイト",
                    "トルマリン", "ダイオプサイド", "ヘマタイト", "フローライト", "アダマント", "コランダム",
                    "クリソベリル", "ペリドット", "タンザナイト", "アレキサンド", "モリオン", "シトリン",
                    "アズライト", "サンストーン", "ホークアイ", "ルチル", "スフェーン", "ユークレース"
                ),
                females = listOf(
                    "アメジスト", "サファイア", "エメラルド", "ルビー", "オパール", "セレステ",
                    "アクアマリン", "ムーンストーン", "アイオライト", "モルガナイト", "クンツァイト", "ラリマー",
                    "パール", "アンバー", "コーラル", "ジェイド", "カルセドニー", "クリソプレーズ",
                    "インカローズ", "アメトリン", "セレスタイト", "エンジェライト", "チャロアイト", "スギライト",
                    "プレナイト", "レピドライト", "フローラ", "ルミナ", "プリズマ", "クラリティ",
                    "ステラライト", "オーロラ", "シルフィード", "ディアマンテ", "ヴェール", "アイリス"
                ),
                surnames = listOf(
                    "クリアヴェイン", "ディープストラータ", "プリズムハート", "スターファセット", "サイレントグロウ", "クリスタルコア",
                    "アースパルス", "ムーンリフレクト", "サンシャード", "フロストエッジ", "マグマヴェイン", "ピュアラスター",
                    "エターナルグリーム", "ペイルスパーク", "アジュールベイン", "ゴールデンレイ", "シルバーミスト", "ヴァイオレットハロー",
                    "クリムゾンフレア", "エメラルドデュー", "ホワイトクォーツ", "ダークオニキス", "ブライトスピネル", "カームジオード",
                    "レゾナンス", "ブリリアンス", "トランスペアレント", "イリデッセンス", "ホライゾン", "モノリス",
                    "スターライト", "ディープケイヴ", "スプリングウォーター", "エンシェントロック", "マナクラスター", "ソウルジェム"
                )
            )
        ),
        // 5. ダークドワーフ（深層地下・黒鉄鍛冶氏族の重厚な姓名）
        SupplementNameTable(
            tableId = "gemini_dark_dwarf",
            title = "ダークドワーフに見られる姓名 $BADGE_GEMINI_SUPP",
            applicableParentRaceIds = setOf("dark_dwarf"),
            rows = buildD66Rows(
                males = listOf(
                    "バルグリム", "ドルガン", "スルト", "グラム", "ハルヴァル", "ブロkk".replace("kk", "ック"),
                    "エイトリ", "ファフニール", "グンロズ", "ヘルギ", "イヴァル", "ヨルムン",
                    "カルド", "ロキアン", "モディ", "ニーズホッグ", "オッタル", "ラグナル",
                    "シンドリ", "トールグリム", "ウルヴ", "ヴォルンド", "ザルगोर".replace("गोर", "ゴール"), "アルヴィス",
                    "브란".replace("브란", "ブラン"), "ダイン", "エギル", "フィヨルム", "ガルム", "ハーコン",
                    "イングヴァル", "コルベイン", "マグニ", "ナルヴィ", "オルム", "ステイン"
                ),
                females = listOf(
                    "ブリュンヒルデ", "ダグニー", "エイル", "フレイヤ", "グズルーン", "ヘルガ",
                    "イングリッド", "ヨルン", "カーラ", "リーヴ", "マグナ", "ナンナ",
                    "オルン", "ラグンヒルド", "シグルーン", "ソーラ", "ウルズ", "ヴァルディス",
                    "アストリッド", "ベルタ", "ディス", "エムブラ", "フリッグ", "ゲルズ",
                    "ヒルド", "イドゥン", "カトラ", "ロヴィサ", "ミスト", "ノット",
                    "runa".replace("runa", "ルナ"), "シヴ", "スルーズ", "ティラ", "イルヴァ", "ソルヴェイグ"
                ),
                surnames = listOf(
                    "ブラックアンヴィル", "ディープフォージ", "アイアンブラッド", "ダークハンマー", "オブシディアンヘルム", "スラグハート",
                    "コールベイン", "マグマタン", "スチールビアード", "シャドウピック", "グラナイトフィスト", "アッシュシールド",
                    "ブラスファウンドリ", "コッパーヴェイン", "ドレッドアックス", "エンバークラン", "フリントロック", "グリムストーン",
                    "ヘヴィーモール", "アイアンサイズ", "キルンマスター", "ラヴァウォーカー", "メタルバインダー", "ナイトフォージ",
                    "オアブレイカー", "ピットロード", "クォーリーボーン", "ルーンハンマー", "スートクローク", "サンダーアンヴィル",
                    "アンダーマウンテン", "ヴォルトキーパー", "ウォーフォージ", "ゼニスマイナー", "ブロンズバック", "クロムフィスト"
                )
            )
        )
    )

    fun findSupplementNameTable(parentRaceId: String): SupplementNameTable? =
        GEMINI_SUPPLEMENT_NAME_TABLES.firstOrNull { parentRaceId in it.applicableParentRaceIds }

    // =========================================================================
    // 7. OPB 4レベル用 追加装備品パック（1,000G / 2,000G / 3,000G 相当の定番セット）
    // =========================================================================
    data class OpbExtraEquipPack(
        val id: String,
        val title: String,
        val targetRoleLabel: String,
        val itemsWithQty: List<Pair<String, Int>>, // DB正式アイテム名 to 個数
        val description: String
    )

    val OPB_EXTRA_EQUIP_PACKS: List<OpbExtraEquipPack> = listOf(
        OpbExtraEquipPack(
            id = "pack_front_rings",
            title = "【1,000G】前衛強化パック（巧み＆剛力の指輪＋救命草×5）",
            targetRoleLabel = "1,000G枠：戦士系・密偵系向け（1,150G）",
            itemsWithQty = listOf("巧みの指輪" to 1, "剛力の指輪" to 1, "救命草" to 5),
            description = "命中・打点ラインを補強し、緊急時に割れる能力増強指輪2種と救命草5個の1,000G帯セット（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_caster_1000",
            title = "【1,000G】後衛知性＆魔晶石パック（知性の指輪＋魔晶石5点＋魔香草×2）",
            targetRoleLabel = "1,000G枠：遠隔支援・魔法戦士向け（1,200G）",
            itemsWithQty = listOf("知性の指輪" to 1, "魔晶石（5点）" to 1, "魔香草" to 2),
            description = "知力補強とMP運用を1,000G帯でまとめる後衛基本パック（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_agi_scout",
            title = "【2,000G】軽戦士・斥候パック（疾風の腕輪＋宗匠の腕輪）",
            targetRoleLabel = "2,000G枠：フェンサー・グラップラー・スカウト向け（2,000G）",
            itemsWithQty = listOf("疾風の腕輪" to 1, "宗匠の腕輪" to 1),
            description = "先制・回避を高める〈疾風の腕輪〉(@敏捷度増強+2)と命中・技巧を高める〈宗匠の腕輪〉(@器用度増強+2)の2,000Gセット（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_heavy_str",
            title = "【2,000G】重戦士剛力パック（怪力の腕輪＋巧みの指輪＋魔晶石3点＋救命草×5）",
            targetRoleLabel = "2,000G枠：ファイター・シューター向け（1,950G）",
            itemsWithQty = listOf("怪力の腕輪" to 1, "巧みの指輪" to 1, "魔晶石（3点）" to 1, "救命草" to 5),
            description = "装備必筋と追加Dを伸ばす〈怪力の腕輪〉(@筋力増強+2)と〈巧みの指輪〉、練技用魔晶石の2,000Gセット（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_caster_int",
            title = "【2,000G】魔導師・神官パック（叡智の腕輪＋魔晶石5点＋魔香草×5）",
            targetRoleLabel = "2,000G枠：遠隔支援系・魔法戦士系向け（2,000G）",
            itemsWithQty = listOf("叡智の腕輪" to 1, "魔晶石（5点）" to 1, "魔香草" to 5),
            description = "魔力を高める〈叡智の腕輪〉(@知力増強+2)と継戦能力を大幅に引き上げる2,000Gパック（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_front_3000",
            title = "【3,000G】フル強化前衛パック（怪力の腕輪＋宗匠の腕輪＋巧み＆剛力の指輪）",
            targetRoleLabel = "3,000G枠：前衛アタッカー向け（3,000G）",
            itemsWithQty = listOf("怪力の腕輪" to 1, "宗匠の腕輪" to 1, "巧みの指輪" to 1, "剛力の指輪" to 1),
            description = "筋力+2・器用+2の腕輪2種と予備指輪を揃える3,000Gフル強化セット（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_caster_3000",
            title = "【3,000G】フル強化魔導パック（叡智の腕輪＋知性の指輪×2＋魔晶石5点×2）",
            targetRoleLabel = "3,000G枠：魔法使い特化向け（3,000G）",
            itemsWithQty = listOf("叡智の腕輪" to 1, "知性の指輪" to 2, "魔晶石（5点）" to 2),
            description = "知力腕輪＋割れる知性の指輪2個＋5点魔晶石2個の3,000G魔導師セット（OPB p.115）。"
        ),
        OpbExtraEquipPack(
            id = "pack_demon_offering_lv4",
            title = "【魔神供物】4Lvデーモンルーラー召喚供物パック（計470G）",
            targetRoleLabel = "デーモンルーラーLv3〜4向け（470G）",
            itemsWithQty = listOf("コウモリの羽" to 2, "動物の心臓（供物用）" to 2, "黒曜石の欠片（供物用）" to 1),
            description = "インプ・グレムリン・Lv4上位魔神の召喚に対応した供物パック（OPB p.115）。"
        )
    )

    // =========================================================================
    // 8. 剣の恩寵「名乗りゼリフ／冒険の宣誓」自動生成テンプレート
    // =========================================================================
    fun generateSwordGracePhrase(
        name: String,
        raceDisplay: String,
        isVagrant: Boolean,
        creed1: String,
        creed2: String,
        pride: String,
        reason: String
    ): String {
        val cleanName = name.takeIf { it.isNotBlank() && it != "名称未入力" } ?: "名もなき旅人"
        val roleWord = if (isVagrant) "自由なる放浪者（ヴァグランツ）" else "冒険者"
        val c1 = creed1.ifBlank { "自由［肯定］" }
        val c2 = creed2.ifBlank { "束縛［否定］" }
        val pr = pride.ifBlank { "己の信念を曲げない" }
        val rs = reason.ifBlank { if (isVagrant) "自由に生きるため" else "まだ見ぬ世界へ挑むため" }

        val c1Word = c1.substringBefore("［").trim()
        val c1Affirm = !c1.contains("否定")
        val c2Word = c2.substringBefore("［").trim()
        val c2Affirm = !c2.contains("否定")

        val creedClause = when {
            c1Affirm && !c2Affirm -> "「$c1Word」を尊び、「$c2Word」には決して屈しない"
            c1Affirm && c2Affirm -> "「$c1Word」と「$c2Word」を胸に掲げる"
            !c1Affirm && c2Affirm -> "「$c1Word」を斥け、「$c2Word」を選び取る"
            else -> "偽りの「$c1Word」も「$c2Word」も切り捨てる"
        }

        val templates = listOf(
            "「我が名は${cleanName}！ ${creedClause}${roleWord}――『${pr}』の誓いにかけて、${rs}、この剣で道を拓く！」",
            "「聞け、我こそは${raceDisplay}の${cleanName}！ ${creedClause}者なり。『${pr}』――その矜持と共に勝利を掴む！」",
            "「${cleanName}、推参！ ${rs}旅立つ${roleWord}として、${creedClause}。『${pr}』、いざ尋常に勝負！」",
            "「ここに立つは${cleanName}！ たとえ如何なる逆境であろうと『${pr}』。${creedClause}魂の輝き、見せてやろう！」"
        )
        return templates[Random.nextInt(templates.size)]
    }
}
