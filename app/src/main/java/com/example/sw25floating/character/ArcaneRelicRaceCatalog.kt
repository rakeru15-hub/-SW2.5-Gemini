package com.example.sw25floating.character

import kotlin.random.Random

/**
 * 『アーケインレリック ―種族と秘宝―』（AR）およびルールブックⅠ〜Ⅲ・ET・OPB 完全準拠
 * - 全21親種族 ＋ 希少種20種 ＋ ウィークリング4出自 ＋ アビスボーン3部位 ＋ ナイトメア各出生 ＋ メリア短命/長命
 * - 全種族の公式「生まれ表」およびAR「追加生まれ表」
 * - アビスボーン専用「アビスカース表（全36種・3回振り選択ルール対応）」
 */
object ArcaneRelicRaceCatalog {

    enum class RaceGroup(val label: String) {
        ALL("すべて"),
        BASIC("基本種族(Ⅰ〜Ⅲ)"),
        AR_NEW("AR新種族・復活"),
        OPB("OPB再録種族"),
        RARE("★希少種(20種)")
    }

    data class PlayableRaceVariant(
        val id: String,
        val parentRaceId: String,
        val parentRaceName: String,
        val displayName: String,
        val categoryGroup: RaceGroup,
        val isRareSpecies: Boolean,
        val sourceTag: String,
        val taint: Int,
        val lifespan: String,
        val baseTec: Int,
        val basePhy: Int,
        val baseSpi: Int,
        val diceA: String,
        val diceB: String,
        val diceC: String,
        val diceD: String,
        val diceE: String,
        val diceF: String,
        val statModA: Int = 0, // 器用度修正
        val statModB: Int = 0, // 敏捷度修正
        val statModC: Int = 0, // 筋力修正
        val statModD: Int = 0, // 生命力修正
        val statModE: Int = 0, // 知力修正
        val statModF: Int = 0, // 精神力修正
        val unselectableSkillKeys: Set<String> = emptySet(),
        val initialLanguages: List<LanguageEntry> = emptyList(),
        val traitBracketSummary: String,
        val traitDetails: List<Pair<String, String>>,
        val lv6Enhancement: String,
        val lv11Enhancement: String,
        val weaknessText: String = "",
        val roleHint: String = ""
    ) {
        fun diceFormulaSummary(): String =
            "A:$diceA / B:$diceB / C:$diceC / D:$diceD / E:$diceE / F:$diceF"

        fun statModSummary(): String {
            val parts = mutableListOf<String>()
            fun add(label: String, v: Int) {
                if (v != 0) parts.add("$label${if (v > 0) "+$v" else "$v"}")
            }
            add("器用", statModA)
            add("敏捷", statModB)
            add("筋力", statModC)
            add("生命", statModD)
            add("知力", statModE)
            add("精神", statModF)
            return if (parts.isEmpty()) "" else parts.joinToString(" / ")
        }

        fun unselectableSkillNames(): List<String> =
            unselectableSkillKeys.mapNotNull { CharacterSheet.SKILL_DEF_MAP[it]?.name }
    }

    data class RaceBirthEntry(
        val parentRaceId: String,
        val rollLabel: String,
        val birthName: String,
        val initialSkillsSpec: String, // 例: "ファイター", "ソーサラー&コンジャラー", "ファイターorグラップラー", "なし"
        val tec: Int,
        val phy: Int,
        val spi: Int,
        val remainingExp: Int, // 初期所有技能を除いた残初期経験点（総獲得はすべて3,000点）
        val isArcaneRelicAdditional: Boolean = false,
        val sourceBadge: String = ""
    ) {
        fun summaryLabel(): String {
            val tag = when {
                sourceBadge.isNotBlank() -> "[${sourceBadge}] "
                isArcaneRelicAdditional -> "[AR追加] "
                else -> ""
            }
            return "${tag}${birthName}（初期:${initialSkillsSpec} ｜ 技${tec}/体${phy}/心${spi} ｜ 残EXP:${remainingExp}）"
        }
    }

    data class AbyssCurseEntry(
        val code: String,
        val title: String,
        val timing: String, // "装備時" | "携帯時"
        val effect: String,
        val autoAtMod: String = ""
    ) {
        fun formattedTraitTag(): String {
            val atPart = if (autoAtMod.isNotBlank()) " $autoAtMod" else ""
            return "［アビスカース($code)$title］($timing)$atPart"
        }
    }

    private fun lang(name: String, speak: Boolean = true, read: Boolean = true) =
        LanguageEntry(name = name, speak = speak, read = read)

    // =========================================================================
    // 全プレイアブル種族・希少種・出自バリエーション定義（45種）
    // =========================================================================
    val ALL_VARIANTS: List<PlayableRaceVariant> = listOf(
        // 1. 人間
        PlayableRaceVariant(
            id = "human", parentRaceId = "human", parentRaceName = "人間", displayName = "人間",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 0, lifespan = "約100年", baseTec = 7, basePhy = 7, baseSpi = 7,
            diceA = "2d", diceB = "2d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("地方語")),
            traitBracketSummary = "［剣の加護／運命変転］",
            traitDetails = listOf("剣の加護／運命変転" to "1日1回、行為判定・威力/打撃点・戦利品決定の2dの出目を両方裏返せる（7-出目）。"),
            lv6Enhancement = "運命変転使用時、さらに+1の修正を加えられる。",
            lv11Enhancement = "運命変転使用時の修正が+2になる。",
            roleHint = "万能型（前衛・後衛あらゆる技能に適性）"
        ),

        // 2. エルフ ＋ 希少種2種
        PlayableRaceVariant(
            id = "elf", parentRaceId = "elf", parentRaceName = "エルフ", displayName = "エルフ",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 0, lifespan = "約500年", baseTec = 10, basePhy = 4, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("エルフ語")),
            traitBracketSummary = "［暗視］［剣の加護／優しき水］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "剣の加護／優しき水" to "水中でもペナルティなく行動でき、1時間息継ぎ不要。"
            ),
            lv6Enhancement = "水中での呼吸制限がなくなり、毒・病気属性の抵抗判定に+2。",
            lv11Enhancement = "水中にいる間、あらゆる行為判定に+1。",
            roleHint = "魔法使い・射手・軽戦士向き"
        ),
        PlayableRaceVariant(
            id = "snow_elf", parentRaceId = "elf", parentRaceName = "エルフ", displayName = "スノウエルフ",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約500年", baseTec = 10, basePhy = 4, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("エルフ語")),
            traitBracketSummary = "［暗視］［剣の加護／厳つき氷］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "剣の加護／厳つき氷" to "［優しき水］から変更。1R1回、主動作・MP1消費で射程2(30m)の対象1体に「冒険者Lv」点の水・氷属性確定ダメージ（抵抗：必中）。"
            ),
            lv6Enhancement = "補助動作でも使用可能になる（補助動作時はダメージ3点固定）。",
            lv11Enhancement = "補助動作で使用した場合のダメージが+2点（合計5点）される。",
            roleHint = "神官・魔導師向き（補助動作で確定氷ダメージ追撃）"
        ),
        PlayableRaceVariant(
            id = "mist_elf", parentRaceId = "elf", parentRaceName = "エルフ", displayName = "ミストエルフ",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約500年", baseTec = 10, basePhy = 4, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("エルフ語")),
            traitBracketSummary = "［暗視］［剣の加護／惑いの霧］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "剣の加護／惑いの霧" to "［優しき水］から変更。補助動作で1分(6R)の間、自身への「知覚：五感／機械」の敵の近接・遠隔命中判定に-1。"
            ),
            lv6Enhancement = "「知覚：魔法」の敵からの命中力判定にも-1ペナルティを与える。",
            lv11Enhancement = "使用時間の制限がなくなる（常時維持可能）。",
            roleHint = "回避盾・グラップラー・フェンサー向き"
        ),

        // 3. ドワーフ
        PlayableRaceVariant(
            id = "dwarf", parentRaceId = "dwarf", parentRaceName = "ドワーフ", displayName = "ドワーフ",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 0, lifespan = "約200年", baseTec = 7, basePhy = 10, baseSpi = 6,
            diceA = "2d+6", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "1d", diceF = "2d+6",
            initialLanguages = listOf(lang("交易共通語"), lang("ドワーフ語")),
            traitBracketSummary = "［暗視］［剣の加護／炎身］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "剣の加護／炎身" to "炎属性の物理・魔法ダメージや不利益な効果を一切受けない。"
            ),
            lv6Enhancement = "炎属性ダメージを受ける代わりにHPが3点回復するようになる。",
            lv11Enhancement = "炎属性効果を自身中心半径3m以内の味方にも無効化できる。",
            roleHint = "重戦士・神官戦士・銃手向き（高器用・高精神・高体力）"
        ),

        // 4. タビット ＋ 希少種2種
        PlayableRaceVariant(
            id = "tabbit", parentRaceId = "tabbit", parentRaceName = "タビット", displayName = "タビット",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 0, lifespan = "約50年", baseTec = 6, basePhy = 5, baseSpi = 11,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d", diceE = "2d+6", diceF = "2d",
            unselectableSkillKeys = setOf("lvPri"),
            initialLanguages = listOf(lang("交易共通語"), lang("神紀文明語", speak = false, read = true)),
            traitBracketSummary = "［第六感］",
            traitDetails = listOf("第六感" to "危険感知判定を「冒険者レベル＋知力ボーナス」で行える。※プリースト習得不可。"),
            lv6Enhancement = "危険感知・罠回避判定に+1ボーナス。",
            lv11Enhancement = "不意打ちを受けなくなり、危険感知・罠回避判定にさらに+1（計+2）。",
            roleHint = "魔法使い・学者・軍師向き（最高峰の知力）"
        ),
        PlayableRaceVariant(
            id = "paika_tabbit", parentRaceId = "tabbit", parentRaceName = "タビット", displayName = "パイカ種タビット",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約50年", baseTec = 6, basePhy = 5, baseSpi = 11,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d", diceE = "2d+6", diceF = "2d",
            statModA = 3, statModB = 3, statModC = -3, statModD = -3,
            unselectableSkillKeys = setOf("lvPri"),
            initialLanguages = listOf(
                lang("交易共通語"),
                lang("神紀文明語", speak = false, read = true),
                lang("パイカ語", speak = true, read = false)
            ),
            traitBracketSummary = "［第六感］［ホイッスル］",
            traitDetails = listOf(
                "能力値の変更" to "器用度+3、敏捷度+3、筋力-3、生命力-3（最低1）。※プリースト習得不可。",
                "第六感" to "危険感知判定を「冒険者Lv＋知力B」で行える。",
                "ホイッスル" to "「パイカ語」会話を習得し、100m先まで高音域の声で意思疎通可能（未習得者には小鳥や川の音に聞こえる）。"
            ),
            lv6Enhancement = "通常のタビットと同じく［第六感］が強化される。",
            lv11Enhancement = "通常のタビットと同じく［第六感］が強化される。",
            roleHint = "マギテック銃手・魔法使い向き（器用・敏捷上昇で銃命中が高い）"
        ),
        PlayableRaceVariant(
            id = "lipas_tabbit", parentRaceId = "tabbit", parentRaceName = "タビット", displayName = "リパス種タビット",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約50年", baseTec = 6, basePhy = 5, baseSpi = 11,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d", diceE = "2d+6", diceF = "2d",
            statModB = 3, statModC = 3, statModE = -3, statModF = -3,
            unselectableSkillKeys = setOf("lvPri"),
            initialLanguages = listOf(lang("交易共通語"), lang("神紀文明語", speak = false, read = true)),
            traitBracketSummary = "［暗視］［第六感］",
            traitDetails = listOf(
                "能力値の変更" to "敏捷度+3、筋力+3、知力-3、精神力-3（最低1）。※プリースト習得不可。",
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "第六感" to "危険感知判定を「冒険者Lv＋知力B」で行える。"
            ),
            lv6Enhancement = "通常のタビットと同じく［第六感］が強化される。",
            lv11Enhancement = "通常のタビットと同じく［第六感］が強化される。",
            roleHint = "自衛力のある魔法戦士・フェンサー兼操霊術師向き"
        ),

        // 5. ルーンフォーク ＋ 希少種2種
        PlayableRaceVariant(
            id = "runefolk", parentRaceId = "runefolk", parentRaceName = "ルーンフォーク", displayName = "ルーンフォーク",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 0, lifespan = "約300年(稼働)", baseTec = 8, basePhy = 9, baseSpi = 6,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "1d",
            unselectableSkillKeys = setOf("lvPri", "lvFai"),
            initialLanguages = listOf(lang("交易共通語"), lang("魔動機文明語")),
            traitBracketSummary = "［暗視］［HP変換］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。※プリースト・フェアリーテイマー習得不可。",
                "HP変換" to "1日1回、主動作で任意のHPを消費し同値のMPを回復できる。"
            ),
            lv6Enhancement = "［HP変換］を補助動作で行えるようになる。",
            lv11Enhancement = "［HP変換］を1日に2回まで行えるようになる。",
            roleHint = "マギテック銃手・戦士・魔動剣士向き"
        ),
        PlayableRaceVariant(
            id = "guardian_runefolk", parentRaceId = "runefolk", parentRaceName = "ルーンフォーク", displayName = "護衛型ルーンフォーク",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約300年(稼働)", baseTec = 8, basePhy = 9, baseSpi = 6,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "1d",
            unselectableSkillKeys = setOf("lvPri", "lvFai"),
            initialLanguages = listOf(lang("交易共通語"), lang("魔動機文明語")),
            traitBracketSummary = "［暗視］［仲間との絆］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。※プリースト・フェアリーテイマー習得不可。",
                "仲間との絆" to "［HP変換］から変更。1日1回、半径5m(1エリア)内の自身以外の仲間が受ける物理・魔法ダメージを3点軽減（軽減対象数×3点のMP消費、割り込み使用可）。"
            ),
            lv6Enhancement = "1体あたり消費MPを5点にすることで軽減ダメージを5点にできる。",
            lv11Enhancement = "1日に2回まで使用できるようになる。",
            roleHint = "護衛タンク・ガーディアン戦士向き"
        ),
        PlayableRaceVariant(
            id = "combat_runefolk", parentRaceId = "runefolk", parentRaceName = "ルーンフォーク", displayName = "戦闘型ルーンフォーク",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約300年(稼働)", baseTec = 8, basePhy = 9, baseSpi = 6,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "1d",
            unselectableSkillKeys = setOf("lvPri", "lvFai"),
            initialLanguages = listOf(lang("交易共通語"), lang("魔動機文明語")),
            traitBracketSummary = "［暗視］［任務遂行の意志］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。※プリースト・フェアリーテイマー習得不可。",
                "任務遂行の意志" to "［HP変換］から変更。1日1回、自身の物理・魔法ダメージで「威力表」の出目が「3以下」だったときに振り直せる（回転後は不可、《必殺攻撃》併用可）。"
            ),
            lv6Enhancement = "威力表の出目が「4以下」でも振り直せるようになる。",
            lv11Enhancement = "振り直した出目が「4以下」ならもう一度（最大2回）振り直せる。",
            roleHint = "クリティカル特化フェンサー・アタッカー向き"
        ),

        // 6. ナイトメア（4出生＋希少種2種）
        PlayableRaceVariant(
            id = "nightmare_human", parentRaceId = "nightmare", parentRaceName = "ナイトメア", displayName = "ナイトメア（人間生まれ）",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 1, lifespan = "上限なし", baseTec = 8, basePhy = 7, baseSpi = 8,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("地方語")),
            traitBracketSummary = "［異貌］［弱点（土属性+2）］",
            traitDetails = listOf(
                "異貌" to "補助動作で角と白肌の姿になり、魔法行使の発声・鎧ペナルティを無視する。",
                "弱点" to "銀の武器および土属性から受けるダメージ+2点（穢れ1）。"
            ),
            lv6Enhancement = "［異貌］への変化・解除とも補助動作で行え、異貌中HP/MP最大値+5相当や防護強化等（Ⅱ・Ⅰ準拠）。",
            lv11Enhancement = "［異貌］中さらに能力が強化される。",
            weaknessText = "銀の武器・土属性ダメージ+2点",
            roleHint = "重装魔法戦士・神官戦士向き（鎧ペナルティ無視）"
        ),
        PlayableRaceVariant(
            id = "nightmare_elf", parentRaceId = "nightmare", parentRaceName = "ナイトメア", displayName = "ナイトメア（エルフ生まれ）",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 1, lifespan = "上限なし", baseTec = 10, basePhy = 4, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("エルフ語")),
            traitBracketSummary = "［異貌］［弱点（水・氷属性+2）］",
            traitDetails = listOf(
                "異貌" to "補助動作で魔法行使の発声・鎧ペナルティを無視。",
                "弱点" to "銀の武器および水・氷属性から受けるダメージ+2点（穢れ1）。"
            ),
            lv6Enhancement = "通常ナイトメアと同様に［異貌］が強化。",
            lv11Enhancement = "通常ナイトメアと同様に［異貌］が強化。",
            weaknessText = "銀の武器・水・氷属性ダメージ+2点",
            roleHint = "魔法剣士・後衛魔導師向き"
        ),
        PlayableRaceVariant(
            id = "nightmare_dwarf", parentRaceId = "nightmare", parentRaceName = "ナイトメア", displayName = "ナイトメア（ドワーフ生まれ）",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 1, lifespan = "上限なし", baseTec = 7, basePhy = 10, baseSpi = 6,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ドワーフ語")),
            traitBracketSummary = "［異貌］［弱点（炎属性+2）］",
            traitDetails = listOf(
                "異貌" to "補助動作で魔法行使の発声・鎧ペナルティを無視。",
                "弱点" to "銀の武器および炎属性から受けるダメージ+2点（穢れ1）。"
            ),
            lv6Enhancement = "通常ナイトメアと同様に［異貌］が強化。",
            lv11Enhancement = "通常ナイトメアと同様に［異貌］が強化。",
            weaknessText = "銀の武器・炎属性ダメージ+2点",
            roleHint = "前衛重装魔法戦士向き"
        ),
        PlayableRaceVariant(
            id = "nightmare_lildraken", parentRaceId = "nightmare", parentRaceName = "ナイトメア", displayName = "ナイトメア（リルドラケン生まれ）",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅱ",
            taint = 1, lifespan = "上限なし", baseTec = 6, basePhy = 10, baseSpi = 6,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ドラゴン語", speak = true, read = false)),
            traitBracketSummary = "［異貌］［弱点（風属性+2）］",
            traitDetails = listOf(
                "異貌" to "補助動作で魔法行使の発声・鎧ペナルティを無視。",
                "弱点" to "銀の武器および風属性から受けるダメージ+2点（穢れ1）。"
            ),
            lv6Enhancement = "通常ナイトメアと同様に［異貌］が強化。",
            lv11Enhancement = "通常ナイトメアと同様に［異貌］が強化。",
            weaknessText = "銀の武器・風属性ダメージ+2点",
            roleHint = "タフな前衛魔法戦士向き"
        ),
        PlayableRaceVariant(
            id = "soleil_nightmare", parentRaceId = "nightmare", parentRaceName = "ナイトメア", displayName = "ソレイユナイトメア",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 1, lifespan = "上限なし", baseTec = 6, basePhy = 11, baseSpi = 5,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ソレイユ語", speak = true, read = false)),
            traitBracketSummary = "［異貌］［弱点（純エネルギー属性+2）］",
            traitDetails = listOf(
                "異貌" to "補助動作で魔法行使の発声・鎧ペナルティを無視。",
                "弱点の変更" to "ソレイユ生まれの希少種。銀の武器および「純エネルギー属性」から受けるダメージ+2点。"
            ),
            lv6Enhancement = "変更なく［異貌］が強化される。",
            lv11Enhancement = "変更なく［異貌］が強化される。",
            weaknessText = "銀の武器・純エネルギー属性ダメージ+2点",
            roleHint = "高体力の前衛魔法戦士向き"
        ),
        PlayableRaceVariant(
            id = "shadow_nightmare", parentRaceId = "nightmare", parentRaceName = "ナイトメア", displayName = "シャドウナイトメア",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 1, lifespan = "上限なし", baseTec = 10, basePhy = 7, baseSpi = 7,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("シャドウ語")),
            traitBracketSummary = "［異貌］［弱点（精神効果属性抵抗-1）］",
            traitDetails = listOf(
                "異貌" to "補助動作で魔法行使の発声・鎧ペナルティを無視。",
                "弱点の変更" to "シャドウ生まれの希少種。属性被ダメージ増加の代わりに「精神効果属性」に対する生命・精神抵抗力判定に-1（銀の武器弱点は継続）。"
            ),
            lv6Enhancement = "変更なく［異貌］が強化される。",
            lv11Enhancement = "変更なく［異貌］が強化される。",
            weaknessText = "銀の武器+2点／精神効果属性に対する生命・精神抵抗-1",
            roleHint = "属性弱点ダメージのない優秀な神官戦士・魔法剣士向き"
        ),

        // 7. リカント ＋ 希少種2種
        PlayableRaceVariant(
            id = "lycanthrope", parentRaceId = "lycanthrope", parentRaceName = "リカント", displayName = "リカント",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅰ",
            taint = 0, lifespan = "約100年", baseTec = 7, basePhy = 9, baseSpi = 6,
            diceA = "1d", diceB = "1d+3", diceC = "2d", diceD = "2d", diceE = "1d+6", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("リカント語")),
            traitBracketSummary = "［暗視（獣変貌）］［獣変貌］",
            traitDetails = listOf(
                "暗視（獣変貌）" to "獣変貌中のみ暗視を得る。身体的特徴［牙］を持つ。",
                "獣変貌" to "主動作で頭部を獣化し筋力ボーナス+2（発声制限によりリカント語以外不可）。"
            ),
            lv6Enhancement = "1日1回、補助動作または戦闘準備で獣変貌でき、筋力B上昇が+3になる。",
            lv11Enhancement = "いつでも補助動作で獣変貌でき、筋力B上昇が+4になる。",
            roleHint = "グラップラー・前衛アタッカー向き（高敏捷・高爆発力）"
        ),
        PlayableRaceVariant(
            id = "large_herbivore_lycanthrope", parentRaceId = "lycanthrope", parentRaceName = "リカント", displayName = "大型草食獣リカント",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約100年", baseTec = 7, basePhy = 9, baseSpi = 6,
            diceA = "1d", diceB = "1d+3", diceC = "2d", diceD = "2d", diceE = "1d+6", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("リカント語")),
            traitBracketSummary = "［暗視（獣変貌）］［獣変貌（大型草食獣）］",
            traitDetails = listOf(
                "暗視（獣変貌）" to "獣変貌中のみ暗視を得る。",
                "獣変貌（大型草食獣）" to "［獣変貌］から変更。主動作で獣化し、最大HPが現在値ごと+10上昇＆1R1回補助動作で接触対象1体に「頭突き」（2点確定ダメージ）を行える。"
            ),
            lv6Enhancement = "1日1回だけ、補助動作または戦闘準備で獣の姿に変化できる。",
            lv11Enhancement = "「頭突き」による確定ダメージが+2点（合計4点）になる。",
            roleHint = "高耐久前衛ファイター向き（HP+10＆補助確定追撃）"
        ),
        PlayableRaceVariant(
            id = "small_herbivore_lycanthrope", parentRaceId = "lycanthrope", parentRaceName = "リカント", displayName = "小型草食獣リカント",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約100年", baseTec = 7, basePhy = 9, baseSpi = 6,
            diceA = "1d", diceB = "1d+3", diceC = "2d", diceD = "2d", diceE = "1d+6", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("リカント語")),
            traitBracketSummary = "［暗視（獣変貌）］［獣変貌（小型草食獣）］",
            traitDetails = listOf(
                "暗視（獣変貌）" to "獣変貌中のみ暗視を得る。",
                "獣変貌（小型草食獣）" to "［獣変貌］から変更。主動作で獣化し、敏捷度ボーナス+1＆観察判定パッケージ+1。"
            ),
            lv6Enhancement = "1日1回だけ、補助動作または戦闘準備で獣の姿に変化できる。",
            lv11Enhancement = "獣変貌時の敏捷度ボーナスがさらに+1（合計+2）される。",
            roleHint = "高回避バトルダンサー・スカウト向き（先制・回避特化）"
        ),

        // 8. リルドラケン ＋ 希少種2種
        PlayableRaceVariant(
            id = "lildraken", parentRaceId = "lildraken", parentRaceName = "リルドラケン", displayName = "リルドラケン",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅱ",
            taint = 0, lifespan = "約300年", baseTec = 6, basePhy = 10, baseSpi = 6,
            diceA = "1d", diceB = "2d", diceC = "2d", diceD = "2d+6", diceE = "1d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ドラゴン語", speak = true, read = false)),
            traitBracketSummary = "［鱗の皮膚］［尻尾が武器］［剣の加護／風の翼］",
            traitDetails = listOf(
                "鱗の皮膚" to "常に防護点が+1点される。",
                "尻尾が武器" to "格闘武器〈尻尾〉を装備・使用できる。",
                "剣の加護／風の翼" to "1日合計1分(6R)まで飛行可能（近接命中・回避+1）。"
            ),
            lv6Enhancement = "飛行可能時間が延長され、連続飛行の使い勝手が向上。",
            lv11Enhancement = "さらに防護点や飛行能力が強化される。",
            roleHint = "重装タンク・前衛ファイター向き"
        ),
        PlayableRaceVariant(
            id = "small_wing_lildraken", parentRaceId = "lildraken", parentRaceName = "リルドラケン", displayName = "小翼種リルドラケン",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約300年", baseTec = 6, basePhy = 10, baseSpi = 6,
            diceA = "1d", diceB = "2d", diceC = "2d", diceD = "2d+6", diceE = "1d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ドラゴン語", speak = true, read = false)),
            traitBracketSummary = "［鱗の皮膚］［尻尾が武器］［剣の加護／竜の咆哮］",
            traitDetails = listOf(
                "鱗の皮膚・尻尾が武器" to "常に防護点+1、〈尻尾〉使用可能。",
                "剣の加護／竜の咆哮" to "［風の翼］から変更。1日1回、補助動作または戦闘準備で半径10m内の任意の味方に1Rの間「生命・精神抵抗+2、物理ダメージ+2点」を付与。"
            ),
            lv6Enhancement = "［剣の加護／竜の咆哮］を1日に2回まで使用可能。",
            lv11Enhancement = "生命・精神抵抗+4、物理ダメージ+4点に強化される。",
            roleHint = "前線指揮官（ファイター＋ウォーリーダー）向き"
        ),
        PlayableRaceVariant(
            id = "hairy_lildraken", parentRaceId = "lildraken", parentRaceName = "リルドラケン", displayName = "有毛種リルドラケン",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約300年", baseTec = 6, basePhy = 10, baseSpi = 6,
            diceA = "1d", diceB = "2d", diceC = "2d", diceD = "2d+6", diceE = "1d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ドラゴン語", speak = true, read = false)),
            traitBracketSummary = "［暖かき風］［剣の加護／風の翼］",
            traitDetails = listOf(
                "暖かき風" to "［尻尾が武器］［鱗の皮膚］から変更（防護+1と種族尻尾は失われる）。自身が与える風属性物理・魔法ダメージ+2点、受ける風属性ダメージ-2点。",
                "剣の加護／風の翼" to "通常の飛行能力（近接命中・回避+1）を保持。"
            ),
            lv6Enhancement = "ダメージ上昇・軽減の対象属性に「水・氷属性」が追加される。",
            lv11Enhancement = "ダメージ上昇が+3点、ダメージ軽減が-3点になる。",
            roleHint = "風属性魔動戦士・妖精戦士向き"
        ),

        // 9. グラスランナー ＋ 希少種2種
        PlayableRaceVariant(
            id = "grassrunner", parentRaceId = "grassrunner", parentRaceName = "グラスランナー", displayName = "グラスランナー",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅱ",
            taint = 0, lifespan = "約200年", baseTec = 11, basePhy = 5, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "2d+6",
            initialLanguages = listOf(lang("交易共通語"), lang("グラスランナー語")),
            traitBracketSummary = "［マナ不干渉］［虫や植物との意思疎通］",
            traitDetails = listOf(
                "マナ不干渉" to "MPを持たず（MPなし）、精神抵抗力判定に成功するとあらゆる効果を「抵抗：消滅」にする。",
                "虫や植物との意思疎通" to "虫や植物と簡単な意思疎通ができる。"
            ),
            lv6Enhancement = "精神抵抗成功時に魔法効果を跳ね返す等の強化を得る。",
            lv11Enhancement = "［マナ不干渉］がさらに強化される。",
            roleHint = "スカウト・バード・フェンサー向き（MP不要・高精神抵抗）"
        ),
        PlayableRaceVariant(
            id = "alicia_grassrunner", parentRaceId = "grassrunner", parentRaceName = "グラスランナー", displayName = "アリーシャ",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約200年", baseTec = 11, basePhy = 5, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "2d+6",
            initialLanguages = listOf(lang("交易共通語"), lang("グラスランナー語")),
            traitBracketSummary = "［マナ不干渉］［虫や植物との意思疎通］",
            traitDetails = listOf(
                "マナ不干渉（アリーシャ系統）" to "MPを持たず精神抵抗成功で「消滅」。好奇心旺盛な希少種でLv6から「魔法破り」を習得する。"
            ),
            lv6Enhancement = "1日1回、主動作・接触で「冒険者Lv+精神B」を基準値に魔法解除（魔法破り）を行える。",
            lv11Enhancement = "魔法破りが射程1(10m)/起点指定になり達成値+4（《ワードブレイク》にも適用）。",
            roleHint = "吟遊詩人（バード）・スカウト支援役向き"
        ),
        PlayableRaceVariant(
            id = "crimenos_grassrunner", parentRaceId = "grassrunner", parentRaceName = "グラスランナー", displayName = "クリメノス",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約200年", baseTec = 11, basePhy = 5, baseSpi = 9,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "2d+6",
            initialLanguages = listOf(lang("交易共通語"), lang("グラスランナー語")),
            traitBracketSummary = "［マナ不干渉］［虫や植物との意思疎通］",
            traitDetails = listOf(
                "マナ不干渉（クリメノス系統）" to "MPを持たず精神抵抗成功で「消滅」。存在感の薄い希少種でLv6から対魔法知覚ボーナスを得る。"
            ),
            lv6Enhancement = "「知覚：魔法」の相手に対する隠密・命中・回避判定に+1ボーナス。",
            lv11Enhancement = "「知覚：魔法」の相手に対する隠密・命中・回避判定が+2になる。",
            roleHint = "隠密軽戦士（フェンサー＋スカウト）向き"
        ),

        // 10. メリア（短命／長命＋希少種2種）
        PlayableRaceVariant(
            id = "melia_short", parentRaceId = "melia", parentRaceName = "メリア", displayName = "メリア（短命種）",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅱ",
            taint = 0, lifespan = "約15年(経験点優遇)", baseTec = 8, basePhy = 5, baseSpi = 9,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("妖精語", speak = true, read = false)),
            traitBracketSummary = "［繁茂する生命］",
            traitDetails = listOf(
                "繁茂する生命" to "睡眠不要。朝6時にHP2割・MP全快。短命種はセッション獲得経験点にボーナスがある。"
            ),
            lv6Enhancement = "朝のHP回復量が増加。",
            lv11Enhancement = "さらに回復能力が強化される。",
            roleHint = "早熟型の後衛魔法使い・神官向き"
        ),
        PlayableRaceVariant(
            id = "melia_long", parentRaceId = "melia", parentRaceName = "メリア", displayName = "メリア（長命種）",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅱ",
            taint = 0, lifespan = "約300年", baseTec = 8, basePhy = 5, baseSpi = 9,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("妖精語", speak = true, read = false)),
            traitBracketSummary = "［繁茂する生命］",
            traitDetails = listOf(
                "繁茂する生命" to "睡眠不要。朝6時にHP2割・MP全快。"
            ),
            lv6Enhancement = "朝のHP回復量が増加。",
            lv11Enhancement = "さらに回復能力が強化される。",
            roleHint = "堅実な後衛魔法使い・神官・ドルイド向き"
        ),
        PlayableRaceVariant(
            id = "carnivorous_melia", parentRaceId = "melia", parentRaceName = "メリア", displayName = "カーニバラスメリア",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "短命種系", baseTec = 8, basePhy = 5, baseSpi = 9,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("妖精語", speak = true, read = false)),
            traitBracketSummary = "［捕食する生命］",
            traitDetails = listOf(
                "捕食する生命" to "［繁茂する生命］から変更。徹夜ペナルティなし（HP/MP回復には睡眠必要）。1日1回、主動作攻撃・攻撃魔法で敵に与えた適用ダメージと同じ値だけ自身のHPを回復。"
            ),
            lv6Enhancement = "HP回復時、同時に自身の「生命力ボーナス」点だけMPも回復する。",
            lv11Enhancement = "1日に2回まで使用できるようになる。",
            roleHint = "攻撃魔術師・自己回復アタッカー向き"
        ),
        PlayableRaceVariant(
            id = "fungi_melia", parentRaceId = "melia", parentRaceName = "メリア", displayName = "ファンギーメリア",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "長命種系", baseTec = 8, basePhy = 5, baseSpi = 9,
            diceA = "1d", diceB = "1d", diceC = "1d", diceD = "2d+6", diceE = "1d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("妖精語", speak = true, read = false)),
            traitBracketSummary = "［胞子散布］",
            traitDetails = listOf(
                "胞子散布" to "［繁茂する生命］から変更。徹夜ペナルティなし。1日1回、補助動作で接触した対象1体に1Rの間「行動判定-2」を与える（抵抗：必中、病気属性）。"
            ),
            lv6Enhancement = "対象が「1エリア(半径6m)/20」内の任意の対象すべてに拡大。",
            lv11Enhancement = "行動判定ではなくあらゆる「行為判定-2」（抵抗・回避含む）に強化。",
            roleHint = "前線ドルイド戦士・デバッファー向き"
        ),

        // 11. ティエンス ＋ 希少種2種
        PlayableRaceVariant(
            id = "tience", parentRaceId = "tience", parentRaceName = "ティエンス", displayName = "ティエンス",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅲ",
            taint = 0, lifespan = "約150年", baseTec = 8, basePhy = 8, baseSpi = 7,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d+3", diceE = "2d", diceF = "2d+3",
            initialLanguages = listOf(lang("交易共通語"), lang("魔神語", speak = true, read = false)),
            traitBracketSummary = "［通じ合う意識］",
            traitDetails = listOf(
                "通じ合う意識" to "10m以内の生物1体と思念疎通可能。動物・幻獣騎獣に使用すると6時間に1回1分間、騎獣の命中・回避+1。"
            ),
            lv6Enhancement = "思念疎通距離が30mに延長。",
            lv11Enhancement = "騎獣への命中・回避ボーナスが+2に強化。",
            roleHint = "ライダー・戦士・神官戦士向き（高精神・バランス型）"
        ),
        PlayableRaceVariant(
            id = "machine_tience", parentRaceId = "tience", parentRaceName = "ティエンス", displayName = "ティエンス機解種",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約150年", baseTec = 8, basePhy = 8, baseSpi = 7,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d+3", diceE = "2d", diceF = "2d+3",
            initialLanguages = listOf(lang("交易共通語"), lang("魔神語", speak = true, read = false)),
            traitBracketSummary = "［無生物と通じ合う意識］",
            traitDetails = listOf(
                "無生物と通じ合う意識" to "［通じ合う意識］から変更。10m以内の魔動機・魔法生物と思念疎通可能。6時間に1回1分(6R)、魔動機騎獣または自作ゴーレムの命中・回避+1。"
            ),
            lv6Enhancement = "使用距離が30m以内に拡大。",
            lv11Enhancement = "魔動機騎獣・ゴーレムへの命中・回避ボーナスが+2に強化。",
            roleHint = "魔動バイク騎手（ライダー）・コンジャラー向き"
        ),
        PlayableRaceVariant(
            id = "demon_tience", parentRaceId = "tience", parentRaceName = "ティエンス", displayName = "ティエンス魔解種",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約150年", baseTec = 8, basePhy = 8, baseSpi = 7,
            diceA = "2d", diceB = "2d", diceC = "1d", diceD = "1d+3", diceE = "2d", diceF = "2d+3",
            initialLanguages = listOf(lang("交易共通語"), lang("魔神語", speak = true, read = false)),
            traitBracketSummary = "［魔神と通じ合う意識］",
            traitDetails = listOf(
                "魔神と通じ合う意識" to "［通じ合う意識］から変更。魔神と思念疎通可能。1日1回、自身が召喚した魔神の「魔神行動表」の対象が「無差別」になったとき結果確認後に「任意」へ変更できる。"
            ),
            lv6Enhancement = "対象変更を1日に2回まで行えるようになる。",
            lv11Enhancement = "対象変更時、さらに魔神の達成値に+2ボーナス。",
            roleHint = "デーモンルーラー（魔神使い）特化"
        ),

        // 12. レプラカーン ＋ 希少種2種
        PlayableRaceVariant(
            id = "leprechaun", parentRaceId = "leprechaun", parentRaceName = "レプラカーン", displayName = "レプラカーン",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = false, sourceTag = "Ⅲ",
            taint = 0, lifespan = "約200年", baseTec = 9, basePhy = 7, baseSpi = 8,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("魔動機文明語")),
            traitBracketSummary = "［暗視］［見えざる手］［姿なき職人］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "見えざる手" to "装飾品の「その他（他）」枠を標準で2枠装備できる。",
                "姿なき職人" to "主動作等で自身の姿を透明化して隠せる。"
            ),
            lv6Enhancement = "［見えざる手］のその他装飾品枠がさらに+1枠（計3枠）に増加。",
            lv11Enhancement = "［見えざる手］のその他装飾品枠がさらに+1枠（計4枠）に増加。",
            roleHint = "マギテック・アルケミスト・スカウト向き（装飾品枠が豊富）"
        ),
        PlayableRaceVariant(
            id = "wandering_leprechaun", parentRaceId = "leprechaun", parentRaceName = "レプラカーン", displayName = "放浪種レプラカーン",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約200年", baseTec = 9, basePhy = 7, baseSpi = 8,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("魔動機文明語")),
            traitBracketSummary = "［暗視］［見えざる手］［姿消す職人］",
            traitDetails = listOf(
                "暗視・見えざる手" to "暗視＋装飾品「他」枠が2枠（Lv6:3枠、Lv11:4枠）。",
                "姿消す職人" to "［姿なき職人］から変更。1日1回、主動作で視認できる10m以内の場所へ瞬間転移（乱戦中・接触中・通常移動後は不可）。"
            ),
            lv6Enhancement = "［見えざる手］が強化（装飾品「他」3枠）。",
            lv11Enhancement = "［見えざる手］が強化（装飾品「他」4枠）。",
            roleHint = "遺跡探索スカウト・後衛支援魔術師向き"
        ),
        PlayableRaceVariant(
            id = "explorer_leprechaun", parentRaceId = "leprechaun", parentRaceName = "レプラカーン", displayName = "探索種レプラカーン",
            categoryGroup = RaceGroup.BASIC, isRareSpecies = true, sourceTag = "AR希少種",
            taint = 0, lifespan = "約200年", baseTec = 9, basePhy = 7, baseSpi = 8,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("魔動機文明語")),
            traitBracketSummary = "［暗視］［見えざる手］［群れなす職人］",
            traitDetails = listOf(
                "暗視・見えざる手" to "暗視＋装飾品「他」枠が2枠（Lv6:3枠、Lv11:4枠）。",
                "群れなす職人" to "［姿なき職人］から変更。主動作・MP5消費で操霊魔法【リモート・ドール】と同効果（基準値:冒険者Lv+知力B、鎧制限なし）。"
            ),
            lv6Enhancement = "［見えざる手］が強化（装飾品「他」3枠）。",
            lv11Enhancement = "［見えざる手］が強化（装飾品「他」4枠）。",
            roleHint = "マギテック銃手・人形偵察スカウト向き"
        ),

        // ==================== AR新種族・SW2.0復活種族 ====================
        // 13. スプリガン
        PlayableRaceVariant(
            id = "spriggan", parentRaceId = "spriggan", parentRaceName = "スプリガン", displayName = "スプリガン",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR新種族",
            taint = 0, lifespan = "350年", baseTec = 10, basePhy = 12, baseSpi = 6,
            diceA = "1d", diceB = "2d", diceC = "1d", diceD = "1d", diceE = "2d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("魔法文明語"), lang("巨人語")),
            traitBracketSummary = "［暗視］［巨人化］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "巨人化" to "1日2回、主動作で10分(60R)巨人形態へ変身：敏捷度-6、筋力+12、生命力+12（最大HP・現在HPも+12）。巨人用の鎧・武具へ自動換装される。"
            ),
            lv6Enhancement = "1日3回まで巨人化でき、10分経過前でも主動作で元の姿に戻れる。",
            lv11Enhancement = "巨人化と解除を補助動作または戦闘準備で行えるようになる。",
            roleHint = "普段は小柄なスカウト、戦闘時は筋力+12の超重戦士！"
        ),

        // 14. アビスボーン（3部位選択）
        PlayableRaceVariant(
            id = "abyssborne_trunk", parentRaceId = "abyssborne", parentRaceName = "アビスボーン", displayName = "アビスボーン（アビストランク）",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR新種族",
            taint = 0, lifespan = "100年", baseTec = 8, basePhy = 11, baseSpi = 8,
            diceA = "2d", diceB = "1d", diceC = "1d+6", diceD = "2d", diceE = "2d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("地方語")),
            traitBracketSummary = "［奈落の落とし子／アビストランク］",
            traitDetails = listOf(
                "奈落の落とし子／アビストランク" to "胸部・腹部の皮膚が暗紫色に変化し、常に防護点が+1点される（自動反映）。",
                "アビスカース" to "作成時に「アビスカース表」を3回振り1つを選択する（奈落の魔域内では無効）。"
            ),
            lv6Enhancement = "防護点ボーナスがさらに+1（合計+2）される。",
            lv11Enhancement = "防護点ボーナスがさらに+1（合計+3）される。",
            roleHint = "高耐久タンク・魔法戦士向き"
        ),
        PlayableRaceVariant(
            id = "abyssborne_arm", parentRaceId = "abyssborne", parentRaceName = "アビスボーン", displayName = "アビスボーン（アビスアーム）",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR新種族",
            taint = 0, lifespan = "100年", baseTec = 8, basePhy = 11, baseSpi = 8,
            diceA = "2d", diceB = "1d", diceC = "1d+6", diceD = "2d", diceE = "2d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("地方語")),
            traitBracketSummary = "［奈落の落とし子／アビスアーム］",
            traitDetails = listOf(
                "奈落の落とし子／アビスアーム" to "片腕が暗紫色に変化し、近接武器（1H#/2H#除く）の追加ダメージが常に+2点される（自動反映）。",
                "アビスカース" to "作成時に「アビスカース表」を3回振り1つを選択する（奈落の魔域内では無効）。"
            ),
            lv6Enhancement = "近接攻撃の追加ダメージがさらに+1（合計+3点）される。",
            lv11Enhancement = "近接攻撃の追加ダメージがさらに+1（合計+4点）される。",
            roleHint = "前衛アタッカー・魔法剣士向き（常時近接D+2〜+4）"
        ),
        PlayableRaceVariant(
            id = "abyssborne_eye", parentRaceId = "abyssborne", parentRaceName = "アビスボーン", displayName = "アビスボーン（アビスアイ）",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR新種族",
            taint = 0, lifespan = "100年", baseTec = 8, basePhy = 11, baseSpi = 8,
            diceA = "2d", diceB = "1d", diceC = "1d+6", diceD = "2d", diceE = "2d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("地方語")),
            traitBracketSummary = "［奈落の落とし子／アビスアイ］",
            traitDetails = listOf(
                "奈落の落とし子／アビスアイ" to "片眼が暗紫色に染まり、開眼している間（1日合計6R・1R単位管理）あらゆる命中力判定に+1（閉眼時もペナルティなし）。",
                "アビスカース" to "作成時に「アビスカース表」を3回振り1つを選択する（奈落の魔域内では無効）。"
            ),
            lv6Enhancement = "開眼中の命中力ボーナスが+2になる。",
            lv11Enhancement = "開眼時間の制限がなくなり、常時命中力+2となる。",
            roleHint = "大振り武器アタッカー・射手・二刀流向き"
        ),

        // 15. ハイマン
        PlayableRaceVariant(
            id = "highman", parentRaceId = "highman", parentRaceName = "ハイマン", displayName = "ハイマン",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR復活種族",
            taint = 0, lifespan = "約30年", baseTec = 7, basePhy = 6, baseSpi = 14,
            diceA = "2d", diceB = "1d", diceC = "2d", diceD = "1d", diceE = "1d", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("魔法文明語")),
            traitBracketSummary = "［魔法の申し子］［デジャヴ］",
            traitDetails = listOf(
                "魔法の申し子" to "すべての魔力が常に+1点される（自動反映）。さらに魔法行使判定で6ゾロ（自動成功）時、消費MPが「0」になる（拡大含む）。",
                "デジャヴ" to "1日1回、事前宣言で「観察判定パッケージ」「知識判定パッケージ」の判定に+2。"
            ),
            lv6Enhancement = "魔法行使判定で1ゾロ（自動失敗）した場合も消費MPが「0」になる。",
            lv11Enhancement = "すべての魔力がさらに+1点（合計+2点）される。",
            roleHint = "あらゆる魔法使い系・複数魔法習得ビルド最強格"
        ),

        // 16. フロウライト
        PlayableRaceVariant(
            id = "flowlight", parentRaceId = "flowlight", parentRaceName = "フロウライト", displayName = "フロウライト",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR復活種族",
            taint = 0, lifespan = "約400年", baseTec = 6, basePhy = 3, baseSpi = 10,
            diceA = "2d", diceB = "2d", diceC = "2d+6", diceD = "2d", diceE = "1d", diceF = "2d+6",
            unselectableSkillKeys = setOf("lvEnh"),
            initialLanguages = listOf(lang("交易共通語")),
            traitBracketSummary = "［魂の輝き］［鉱石の生命］［晶石の身体］",
            traitDetails = listOf(
                "魂の輝き" to "補助動作で自身中心半径10mを明るく照らす（消灯も補助動作）。※エンハンサー習得不可。",
                "鉱石の生命" to "飲食・呼吸不要、毒・病気属性無効。ただし薬草・ポーション・薬品・食事の効果を受けられない。",
                "晶石の身体" to "水に浮かない。常に防護点+2、最大MP+15（自動反映）。"
            ),
            lv6Enhancement = "［晶石の身体］強化：防護点+3、最大MP+30になる。",
            lv11Enhancement = "［晶石の身体］強化：防護点+4、最大MP+45になる。",
            roleHint = "圧倒的MP量と高防護点を誇る神官・魔導師・魔法戦士向き"
        ),

        // 17. ダークドワーフ
        PlayableRaceVariant(
            id = "dark_dwarf", parentRaceId = "dark_dwarf", parentRaceName = "ダークドワーフ", displayName = "ダークドワーフ",
            categoryGroup = RaceGroup.AR_NEW, isRareSpecies = false, sourceTag = "AR復活種族",
            taint = 0, lifespan = "約200年", baseTec = 7, basePhy = 11, baseSpi = 8,
            diceA = "2d+6", diceB = "1d", diceC = "2d", diceD = "1d", diceE = "1d", diceF = "2d+6",
            initialLanguages = listOf(lang("交易共通語"), lang("ドワーフ語"), lang("汎用蛮族語")),
            traitBracketSummary = "［暗視］［黒炎の遣い手］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "黒炎の遣い手" to "1R1回・1日6Rまで、補助動作でHP3点を消費し、自身の近接・遠隔攻撃で発生する物理/魔法ダメージ1回を炎属性化し追加ダメージ+3点（［○炎無効］や［炎身］も貫通）。"
            ),
            lv6Enhancement = "消費HPを5点に変更することで追加ダメージを+5点にできる。",
            lv11Enhancement = "消費HPを10点に変更することで追加ダメージ+5点に加え、対象の防護点を1Rの間-2（最低0）する。",
            roleHint = "両手武器ファイター・マギテック銃手向き（高器用・高火力）"
        ),

        // ==================== OPB再録種族（4種族＋ウィークリング4出自） ====================
        // 18. アルヴ
        PlayableRaceVariant(
            id = "alf", parentRaceId = "alf", parentRaceName = "アルヴ", displayName = "アルヴ",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 1, lifespan = "約250年", baseTec = 9, basePhy = 5, baseSpi = 11,
            diceA = "1d", diceB = "1d+3", diceC = "2d+3", diceD = "2d", diceE = "1d+6", diceF = "1d",
            initialLanguages = listOf(lang("交易共通語"), lang("地方語")),
            traitBracketSummary = "［暗視］［吸精］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える（生来の穢れ1点）。",
                "吸精" to "1日「精神力B」回まで、主動作・接触で人族（アルヴ以外）または蛮族1体のMPに「精神力B＋穢れ」点の確定ダメージを与え同値MPを回復（1週間吸えないと衰弱ペナルティ）。"
            ),
            lv6Enhancement = "［吸精］の射程が「1(10m)/起点指定」に拡大。",
            lv11Enhancement = "MP確定ダメージ＆回復量が「精神力B＋穢れ＋2」点に増加。",
            roleHint = "《魔力撃》魔法剣士・魔術師向き（高筋力＆高知力）"
        ),

        // 19. シャドウ
        PlayableRaceVariant(
            id = "shadow", parentRaceId = "shadow", parentRaceName = "シャドウ", displayName = "シャドウ",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 0, lifespan = "約100年", baseTec = 16, basePhy = 7, baseSpi = 4,
            diceA = "1d", diceB = "1d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("シャドウ語")),
            traitBracketSummary = "［暗視］［月光の守り］",
            traitDetails = listOf(
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "月光の守り" to "常に精神抵抗力が+4点される（自動反映）。"
            ),
            lv6Enhancement = "毒・病気・呪い属性で受ける物理・魔法ダメージを常に3点軽減。",
            lv11Enhancement = "精神抵抗力ボーナスが+6になり、毒・病気・呪い軽減も6点になる。",
            roleHint = "射手・フェンサー・スカウト・対魔術師キラー向き（圧倒的器用・敏捷）"
        ),

        // 20. ソレイユ
        PlayableRaceVariant(
            id = "soleil", parentRaceId = "soleil", parentRaceName = "ソレイユ", displayName = "ソレイユ",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 0, lifespan = "約300年", baseTec = 10, basePhy = 13, baseSpi = 3,
            diceA = "1d", diceB = "2d", diceC = "1d+6", diceD = "2d", diceE = "1d", diceF = "2d",
            initialLanguages = listOf(lang("交易共通語"), lang("ソレイユ語", speak = true, read = false)),
            traitBracketSummary = "［輝く肉体］［太陽の再生］［太陽の子］",
            traitDetails = listOf(
                "輝く肉体" to "1日1回、補助動作・接触で対象1体(1部位)に1Rの間「命中・回避・魔法行使-2」（金属鎧装備中は-1、抵抗：必中）。",
                "太陽の再生" to "1日合計1時間（10分単位）日光を浴びることで10分ごとにHP10点回復（最大計60点）。",
                "太陽の子" to "朝6時〜夜6時は精神効果属性への生命・精神抵抗+4、夜間（夜6時〜朝6時）は-4。"
            ),
            lv6Enhancement = "［輝く肉体］の対象が「1エリア(半径6m)/20」内の任意の対象すべてに拡大。",
            lv11Enhancement = "［輝く肉体］を1日に2回まで使用可能。",
            roleHint = "バトルダンサー・軽装高筋力ファイター・グラップラー向き"
        ),

        // 21. ウィークリング（4出自）
        PlayableRaceVariant(
            id = "weakling_garuda", parentRaceId = "weakling", parentRaceName = "ウィークリング", displayName = "ウィークリング（ガルーダ）",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 2, lifespan = "100年", baseTec = 9, basePhy = 9, baseSpi = 5,
            diceA = "2d", diceB = "2d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            statModB = 3,
            initialLanguages = listOf(lang("交易共通語"), lang("汎用蛮族語")),
            traitBracketSummary = "［蛮族の身体（ガルーダ）］［未熟な翼］［切り裂く風］",
            traitDetails = listOf(
                "蛮族の身体（ガルーダ）" to "生来の穢れ2点。敏捷度+3。戦闘準備で弱点隠蔽判定（冒険者Lv+知力B）に失敗すると弱点「衝撃属性ダメージ+3点」が適用。",
                "未熟な翼" to "落下ダメージを20点軽減（飛行は不可）。",
                "切り裂く風" to "主動作・MP4消費、射程2(30m)の対象1体に「威力10(C10)＋冒険者Lv＋生命B」点の風属性魔法ダメージ（基準値:冒険者Lv+生命B、抵抗:半減）。"
            ),
            lv6Enhancement = "MP合計8点消費で威力を「威力30」に変更可能。",
            lv11Enhancement = "MP合計12点消費で威力を「威力50」に変更可能。",
            weaknessText = "衝撃属性ダメージ+3点",
            roleHint = "高回避グラップラー・フェンサー向き（遠隔風攻撃も内蔵）"
        ),
        PlayableRaceVariant(
            id = "weakling_tannoz", parentRaceId = "weakling", parentRaceName = "ウィークリング", displayName = "ウィークリング（タンノズ）",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 2, lifespan = "100年", baseTec = 9, basePhy = 9, baseSpi = 5,
            diceA = "2d", diceB = "2d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            statModF = 3,
            initialLanguages = listOf(lang("交易共通語"), lang("汎用蛮族語")),
            traitBracketSummary = "［蛮族の身体（タンノズ）］［水中適性］［甲殻の手］",
            traitDetails = listOf(
                "蛮族の身体（タンノズ）" to "生来の穢れ2点。精神力+3。弱点：物理ダメージ+2点。",
                "水中適性" to "水中でも地上と同様に行動可能。",
                "甲殻の手" to "右手が格闘B武器〈甲殻爪〉（1H拳/必筋0/命中+1/k10@10）となり、習熟Aで〈甲殻鋭爪〉(k15)、習熟Sで〈甲殻烈爪〉(k20)に強化（両手必要器用判定-2、1Hアイテム使用時はなし。OPB p.120）。"
            ),
            lv6Enhancement = "〈甲殻爪〉系の命中力がさらに+1（合計+2）される。",
            lv11Enhancement = "〈甲殻爪〉系の命中力がさらに+1（合計+3）される。",
            weaknessText = "物理ダメージ+2点",
            roleHint = "命中特化グラップラー・水中探索向き"
        ),
        PlayableRaceVariant(
            id = "weakling_basilisk", parentRaceId = "weakling", parentRaceName = "ウィークリング", displayName = "ウィークリング（バジリスク）",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 2, lifespan = "100年", baseTec = 7, basePhy = 8, baseSpi = 8,
            diceA = "2d", diceB = "2d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            statModE = 3,
            initialLanguages = listOf(lang("交易共通語"), lang("汎用蛮族語")),
            traitBracketSummary = "［蛮族の身体（バジリスク）］［石化の視線］［毒の血液］",
            traitDetails = listOf(
                "蛮族の身体（バジリスク）" to "生来の穢れ2点。知力+3。弱点：水・氷属性ダメージ+3点。",
                "石化の視線" to "1R1回（連続手番不可）、補助動作・MP5消費で射程2(30m)の対象1体に呪い属性「石化進行（器用or敏捷-6）」を与える（基準値:冒険者Lv+精神B、抵抗:消滅）。",
                "毒の血液" to "近接物理ダメージを受けるたび攻撃者に「1d-2（最低1）」点の毒属性魔法ダメージで自動反撃。"
            ),
            lv6Enhancement = "［毒の血液］の反撃ダメージが「1d」点になる。",
            lv11Enhancement = "［毒の血液］の反撃ダメージが「1d+2」点になる。",
            weaknessText = "水・氷属性ダメージ+3点",
            roleHint = "魔法使い・前衛魔法戦士向き（知力+3＆補助邪眼デバフ）"
        ),
        PlayableRaceVariant(
            id = "weakling_minotaur", parentRaceId = "weakling", parentRaceName = "ウィークリング", displayName = "ウィークリング（ミノタウロス）",
            categoryGroup = RaceGroup.OPB, isRareSpecies = false, sourceTag = "OPB/AR",
            taint = 2, lifespan = "100年", baseTec = 8, basePhy = 10, baseSpi = 5,
            diceA = "2d", diceB = "2d", diceC = "2d", diceD = "2d", diceE = "2d", diceF = "2d",
            statModC = 3,
            initialLanguages = listOf(lang("交易共通語"), lang("汎用蛮族語")),
            traitBracketSummary = "［蛮族の身体（ミノタウロス）］［暗視］［剛力］",
            traitDetails = listOf(
                "蛮族の身体（ミノタウロス）" to "生来の穢れ2点。筋力+3。弱点：魔法ダメージ+2点。",
                "暗視" to "暗闇でも昼間と同じようにものが見える。",
                "剛力" to "「用法：2H」の武器による近接攻撃の追加ダメージが常に+2点される（自動反映）。"
            ),
            lv6Enhancement = "［剛力］の2H近接追加ダメージが+4点になる。",
            lv11Enhancement = "［剛力］の2H近接追加ダメージが+6点になる。",
            weaknessText = "魔法ダメージ+2点",
            roleHint = "両手大斧・大剣ファイター＆バトルダンサー向き（最大追加D+6！）"
        )
    )

    // =========================================================================
    // アビスカース表（全36種：AR p.44 完全収録）
    // =========================================================================
    val ABYSS_CURSES: List<AbyssCurseEntry> = listOf(
        AbyssCurseEntry("1-1", "「自傷の」", "装備時", "クリティカルを発生させた時、自身のHPが5点減少する。"),
        AbyssCurseEntry("1-2", "「嘆きの」", "装備時", "戦闘中、射程：術者(自身)／接触以外の効果で対象を選べなくなる。"),
        AbyssCurseEntry("1-3", "「優しき」", "装備時", "敵対対象のHPが1点以上減少しているなら命中力判定・魔法行使判定に-2。"),
        AbyssCurseEntry("1-4", "「差別の」", "装備時", "ランダム決定した特定分類に対して与える物理・魔法ダメージが-2点。"),
        AbyssCurseEntry("1-5", "「脆弱な」", "装備時", "魔法ダメージを受けるたび、そのダメージが+1点される。"),
        AbyssCurseEntry("1-6", "「無謀な」", "装備時", "防護点が2点減少する（最低0）。", "@防護点-2"),
        AbyssCurseEntry("2-1", "「重い」", "装備時", "強化武具の必要筋力+2（アビスボーンは常に効果発揮扱い）。"),
        AbyssCurseEntry("2-2", "「難しい」", "装備時", "威力表使用時、出目③④欄の数値が0になる（自動失敗ではない）。"),
        AbyssCurseEntry("2-3", "「軟弱な」", "装備時", "精神抵抗力判定に-1のペナルティ修正を受ける。", "@精神抵抗-1"),
        AbyssCurseEntry("2-4", "「病弱な」", "装備時", "生命抵抗力判定に-1のペナルティ修正を受ける。", "@生命抵抗-1"),
        AbyssCurseEntry("2-5", "「過敏な」", "装備時", "ランダム決定した特定属性から受ける物理・魔法ダメージ+2点。"),
        AbyssCurseEntry("2-6", "「陽気な」", "装備時", "精神抵抗に失敗するたび次の手番終了時まで行動判定-1（累積）。"),
        AbyssCurseEntry("3-1", "「たどたどしい」", "装備時", "魔法行使判定に-1のペナルティ修正を受ける。", "@魔力-1"),
        AbyssCurseEntry("3-2", "「代弁する」", "装備時", "魔法文明語以外の言語で会話できず、妖精魔法・魔動機術を行使不可。"),
        AbyssCurseEntry("3-3", "「施しは受けない」", "装備時", "戦闘中「抵抗：任意」の効果を受け入れた場合、次手番開始時まで生命・精神抵抗-2。"),
        AbyssCurseEntry("3-4", "「死に近い」", "携帯時", "常に生死判定に「冒険者レベル」と同じ値のペナルティ修正を受ける。"),
        AbyssCurseEntry("3-5", "「おしゃれな」", "携帯時", "収入を得るたび、その1割以上を武具の装飾に費やさなければならない。"),
        AbyssCurseEntry("3-6", "「マナを吸う」", "携帯時", "魔法や練技など自身の意思でMPを消費する効果の消費MPがすべて+1点。"),
        AbyssCurseEntry("4-1", "「鈍重な」", "携帯時", "移動力が半分（端数切り上げ）になる。"),
        AbyssCurseEntry("4-2", "「定まらない」", "携帯時", "手番開始時に1dし「1」ならその手番中《ターゲッティング》と前提特技を未習得扱い。"),
        AbyssCurseEntry("4-3", "「錯乱の」", "携帯時", "手番開始時に1dし「1」なら近接・接触効果の対象が同エリア全キャラから無作為決定。"),
        AbyssCurseEntry("4-4", "「足絡みの」", "携帯時", "手番開始時に1dし「1」ならその場で転倒し手番中起き上がれない。"),
        AbyssCurseEntry("4-5", "「滑り落ちる」", "携帯時", "手番開始時に1dし「1」なら手に保持しているものをその場に落とす。"),
        AbyssCurseEntry("4-6", "「悪臭放つ」", "携帯時", "隠密判定-2、さらに冒険者ランクが1段階低いものとして扱われる。"),
        AbyssCurseEntry("5-1", "「醜悪な」", "携帯時", "武具売却時は基本取引価格の1/4になり、冒険者ランクが1段階低い扱い。"),
        AbyssCurseEntry("5-2", "「唸る」", "携帯時", "常に羽虫が飛ぶ音が響き、隠密判定・危険感知判定に-4ペナルティ。"),
        AbyssCurseEntry("5-3", "「ふやけた」", "携帯時", "追加ダメージ-1(武器)/防護点-1(鎧・盾)。病気属性への生命・精神抵抗力判定-4。"),
        AbyssCurseEntry("5-4", "「古傷の」", "携帯時", "HPを回復する効果（休息含む）を受けた場合、回復量が1点減少する。"),
        AbyssCurseEntry("5-5", "「まばゆい」", "携帯時", "強い光を反射し、視界不良による行動判定-1ペナルティを受ける。"),
        AbyssCurseEntry("5-6", "「栄光なき」", "携帯時", "1日1回だけ、行為判定で自動成功（6ゾロ）した際に自動成功とならず2dを振り直す。"),
        AbyssCurseEntry("6-1", "「正直者の」", "携帯時", "嘘がすぐばれ、真偽判定の対象となる場合-4ペナルティ。"),
        AbyssCurseEntry("6-2", "「乗り物酔いの」", "携帯時", "自身の足以外の手段で10分以上移動した後、1時間の間行動判定-1。"),
        AbyssCurseEntry("6-3", "「碧を厭う」", "携帯時", "自然環境では常に落ち着かず行動判定に-1ペナルティ。"),
        AbyssCurseEntry("6-4", "「我慢できない」", "携帯時", "1日の始まりごとに趣味や嗜好品へ「冒険者Lv×10」G出費（不可なら最大HP/MP-Lv）。"),
        AbyssCurseEntry("6-5", "「つきまとう」", "携帯時", "特定武具以外での使用時ペナルティ（アビスボーンは影響軽微）。"),
        AbyssCurseEntry("6-6", "「のろまな」", "携帯時", "戦闘開始処理の「戦闘準備」を一切行えなくなる。")
    )

    fun rollThreeAbyssCurses(): List<AbyssCurseEntry> {
        val pool = ABYSS_CURSES.shuffled(Random(System.nanoTime()))
        return pool.take(3)
    }

    // =========================================================================
    // 公式「生まれ表」＆ アーケインレリック「追加生まれ表」完全データ
    // =========================================================================
    private fun b(
        raceId: String, roll: String, name: String, skills: String,
        tec: Int, phy: Int, spi: Int, remExp: Int, arAdd: Boolean = false, badge: String = ""
    ) = RaceBirthEntry(raceId, roll, name, skills, tec, phy, spi, remExp, arAdd, badge)

    val ALL_BIRTHS: List<RaceBirthEntry> = listOf(
        // --- 人間 ---
        b("human", "2", "魔動機師", "マギテック", 8, 6, 7, 2000),
        b("human", "3-4", "軽戦士", "フェンサー", 9, 7, 5, 2500),
        b("human", "5-6", "一般人", "なし", 7, 7, 7, 3000),
        b("human", "7", "傭兵", "ファイター", 7, 10, 4, 2000),
        b("human", "8", "神官", "プリースト", 5, 7, 9, 2000),
        b("human", "9-10", "操霊術師", "コンジャラー", 7, 5, 9, 2000),
        b("human", "11", "魔術師", "ソーサラー", 6, 5, 10, 2000),
        b("human", "12", "冒険者", "なし(2d振り可)", 7, 7, 7, 3000),

        // --- エルフ（基本＋AR追加5種） ---
        b("elf", "2-4", "剣士", "フェンサー", 11, 5, 7, 2500),
        b("elf", "5-6", "射手", "シューター", 12, 4, 7, 2500),
        b("elf", "7", "妖精使い", "フェアリーテイマー", 9, 4, 10, 2000),
        b("elf", "8-9", "神官", "プリースト", 9, 5, 9, 2000),
        b("elf", "10-12", "操霊術師", "コンジャラー", 9, 4, 13, 2000),
        b("elf", "AR 2-4", "軍師", "ウォーリーダー", 10, 6, 10, 2500, true),
        b("elf", "AR 5-6", "天地使い", "ジオマンサー", 10, 5, 11, 2500, true),
        b("elf", "AR 7", "魔導師", "ソーサラー&コンジャラー", 9, 3, 14, 1000, true),
        b("elf", "AR 8-9", "森羅導師", "ドルイド", 9, 4, 13, 2000, true),
        b("elf", "AR 10-12", "魔神使い", "デーモンルーラー", 9, 5, 12, 2000, true),

        // --- ドワーフ ---
        b("dwarf", "2-4", "射手", "シューター", 8, 9, 6, 2500),
        b("dwarf", "5-6", "神官", "プリースト", 6, 10, 7, 2000),
        b("dwarf", "7", "戦士", "ファイター", 7, 11, 5, 2000),
        b("dwarf", "8-9", "拳闘士", "グラップラー", 8, 10, 5, 2000),
        b("dwarf", "10-12", "魔動機師", "マギテック", 8, 9, 6, 2000),

        // --- タビット（基本＋AR追加5種） ---
        b("tabbit", "2-4", "魔動機師", "マギテック", 8, 5, 9, 2000),
        b("tabbit", "5-6", "操霊術師", "コンジャラー", 6, 6, 10, 2000),
        b("tabbit", "7", "魔術師", "ソーサラー", 6, 5, 11, 2000),
        b("tabbit", "8-9", "学者", "セージ", 7, 5, 10, 2500),
        b("tabbit", "10-12", "妖精使い", "フェアリーテイマー", 6, 4, 12, 2000),
        b("tabbit", "AR 2-4", "軍師", "ウォーリーダー", 8, 6, 8, 2500, true),
        b("tabbit", "AR 5-6", "魔神使い", "デーモンルーラー", 6, 7, 9, 2000, true),
        b("tabbit", "AR 7", "森羅導師", "ドルイド", 7, 5, 10, 2000, true),
        b("tabbit", "AR 8-9", "錬金術師", "アルケミスト", 7, 7, 8, 2500, true),
        b("tabbit", "AR 10-12", "趣味人", "セージ&バード", 6, 8, 8, 2000, true),

        // --- ルーンフォーク（基本＋AR追加5種） ---
        b("runefolk", "2-4", "軽戦士", "フェンサー", 12, 6, 8, 2500),
        b("runefolk", "5-6", "射手", "シューター", 11, 8, 7, 2500),
        b("runefolk", "7", "魔動機師", "マギテック", 10, 8, 8, 2000),
        b("runefolk", "8-9", "戦士", "ファイター", 9, 10, 7, 2000),
        b("runefolk", "10-12", "拳闘士", "グラップラー", 10, 9, 7, 2000),
        b("runefolk", "AR 2-4", "錬金術師", "アルケミスト", 11, 7, 8, 2500, true),
        b("runefolk", "AR 5-6", "軍師", "ウォーリーダー", 11, 7, 8, 2500, true),
        b("runefolk", "AR 7", "戦舞士", "バトルダンサー", 10, 11, 5, 2000, true),
        b("runefolk", "AR 8-9", "天地使い", "ジオマンサー", 8, 11, 7, 2500, true),
        b("runefolk", "AR 10-12", "魔神使い", "デーモンルーラー", 9, 9, 8, 2000, true),

        // --- ナイトメア（基本＋AR追加5種） ---
        b("nightmare", "2-4", "神官", "プリースト", 6, 14, 10, 2000),
        b("nightmare", "5-6", "戦士", "ファイター", 8, 13, 9, 2000),
        b("nightmare", "7", "魔法戦士", "ファイター&ソーサラー", 8, 11, 11, 1000),
        b("nightmare", "8-9", "魔術師", "ソーサラー", 7, 10, 13, 2000),
        b("nightmare", "10-12", "軽戦士", "フェンサー", 11, 10, 9, 2500),
        b("nightmare", "AR 2-4", "軍師", "ウォーリーダー", 9, 12, 9, 2500, true),
        b("nightmare", "AR 5-6", "戦舞士", "バトルダンサー", 11, 11, 8, 2000, true),
        b("nightmare", "AR 7", "魔神使い", "デーモンルーラー", 11, 7, 12, 2000, true),
        b("nightmare", "AR 8-9", "森羅導師", "ドルイド", 7, 10, 13, 2000, true),
        b("nightmare", "AR 10-12", "天地使い", "ジオマンサー", 10, 10, 10, 2500, true),

        // --- リカント（基本＋AR追加5種） ---
        b("lycanthrope", "2-4", "密偵", "スカウト", 11, 8, 6, 2500),
        b("lycanthrope", "5-6", "戦士", "ファイター", 10, 9, 6, 2000),
        b("lycanthrope", "7", "拳闘士", "グラップラー", 11, 9, 5, 2000),
        b("lycanthrope", "8-9", "野伏", "レンジャー", 10, 8, 7, 2500),
        b("lycanthrope", "10-12", "軽戦士", "フェンサー", 12, 8, 5, 2500),
        b("lycanthrope", "AR 2-4", "軍師", "ウォーリーダー", 9, 9, 7, 2500, true),
        b("lycanthrope", "AR 5-6", "錬金術師", "アルケミスト", 10, 8, 7, 2500, true),
        b("lycanthrope", "AR 7", "戦舞士", "バトルダンサー", 12, 7, 6, 2000, true),
        b("lycanthrope", "AR 8-9", "魔神使い", "デーモンルーラー", 10, 7, 8, 2000, true),
        b("lycanthrope", "AR 10-12", "騎手", "ライダー", 11, 8, 6, 2500, true),

        // --- リルドラケン（基本＋AR追加5種） ---
        b("lildraken", "2-4", "商人", "セージ", 6, 11, 8, 2500),
        b("lildraken", "5-6", "神官", "プリースト", 5, 12, 8, 2000),
        b("lildraken", "7", "戦士", "ファイター", 5, 14, 6, 2000),
        b("lildraken", "8-9", "拳闘士", "グラップラー", 6, 13, 6, 2000),
        b("lildraken", "10-12", "野伏", "レンジャー", 7, 12, 6, 2500),
        b("lildraken", "AR 2-4", "錬金術師", "アルケミスト", 6, 12, 7, 2500, true),
        b("lildraken", "AR 5-6", "軍師", "ウォーリーダー", 5, 12, 8, 2500, true),
        b("lildraken", "AR 7", "戦舞士", "バトルダンサー", 7, 13, 5, 2000, true),
        b("lildraken", "AR 8-9", "森羅導師", "ドルイド", 6, 10, 9, 2000, true),
        b("lildraken", "AR 10-12", "天地使い", "ジオマンサー", 6, 11, 8, 2500, true),

        // --- グラスランナー（基本＋AR追加5種） ---
        b("grassrunner", "2-4", "盗っ人", "スカウト", 13, 0, 12, 2500),
        b("grassrunner", "5-6", "軽戦士", "フェンサー", 14, 1, 10, 2500),
        b("grassrunner", "7", "吟遊詩人", "バード", 12, 0, 13, 2500),
        b("grassrunner", "8-9", "野伏", "レンジャー", 13, 1, 11, 2500),
        b("grassrunner", "10-12", "拳闘士", "グラップラー", 14, 2, 9, 2000),
        b("grassrunner", "AR 2-4", "薬師", "セージ&レンジャー", 13, 1, 11, 2000, true),
        b("grassrunner", "AR 5-6", "軍師", "ウォーリーダー", 12, 2, 11, 2500, true),
        b("grassrunner", "AR 7", "戦舞士", "バトルダンサー", 13, 2, 10, 2000, true),
        b("grassrunner", "AR 8-9", "天地使い", "ジオマンサー", 11, 0, 14, 2500, true),
        b("grassrunner", "AR 10-12", "錬金術師", "アルケミスト", 13, 1, 11, 2500, true),

        // --- メリア（基本＋AR追加5種） ---
        b("melia", "2-4", "妖精使い", "フェアリーテイマー", 7, 6, 16, 2000),
        b("melia", "5-6", "神官", "プリースト", 7, 7, 15, 2000),
        b("melia", "7", "魔術師", "ソーサラー", 8, 6, 15, 2000),
        b("melia", "8-9", "操霊術師", "コンジャラー", 8, 7, 14, 2000),
        b("melia", "10-12", "学者", "セージ", 9, 6, 14, 2500),
        b("melia", "AR 2-4", "戦舞士", "バトルダンサー", 9, 8, 12, 2000, true),
        b("melia", "AR 5-6", "軍師", "ウォーリーダー", 7, 9, 13, 2500, true),
        b("melia", "AR 7", "森羅導師", "ドルイド", 6, 7, 16, 2000, true),
        b("melia", "AR 8-9", "天地使い", "ジオマンサー", 9, 6, 14, 2500, true),
        b("melia", "AR 10-12", "魔神使い", "デーモンルーラー", 7, 7, 15, 2000, true),

        // --- ティエンス（基本＋AR追加5種） ---
        b("tience", "2-4", "騎手", "ライダー", 10, 11, 7, 2500),
        b("tience", "5-6", "戦士", "ファイター", 9, 12, 7, 2000),
        b("tience", "7", "神官", "プリースト", 8, 10, 10, 2000),
        b("tience", "8-9", "拳闘士", "グラップラー", 10, 11, 7, 2000),
        b("tience", "10-12", "軽戦士", "フェンサー", 11, 10, 7, 2500),
        b("tience", "AR 2-4", "天地使い", "ジオマンサー", 10, 8, 10, 2500, true),
        b("tience", "AR 5-6", "軍師", "ウォーリーダー", 9, 12, 7, 2500, true),
        b("tience", "AR 7", "戦舞士", "バトルダンサー", 10, 12, 6, 2000, true),
        b("tience", "AR 8-9", "魔神使い", "デーモンルーラー", 9, 10, 9, 2000, true),
        b("tience", "AR 10-12", "森羅導師", "ドルイド", 8, 10, 10, 2000, true),

        // --- レプラカーン（基本＋AR追加5種） ---
        b("leprechaun", "2-4", "魔動機師", "マギテック", 12, 4, 7, 2000),
        b("leprechaun", "5-6", "密偵", "スカウト", 13, 4, 6, 2500),
        b("leprechaun", "7", "魔術師", "コンジャラー", 11, 3, 9, 2000),
        b("leprechaun", "8-9", "軽戦士", "フェンサー", 13, 5, 5, 2500),
        b("leprechaun", "10-12", "錬金術師", "アルケミスト", 12, 4, 7, 2500),
        b("leprechaun", "AR 2-4", "軍師", "ウォーリーダー", 13, 5, 5, 2500, true),
        b("leprechaun", "AR 5-6", "天地使い", "ジオマンサー", 12, 5, 6, 2500, true),
        b("leprechaun", "AR 7", "戦舞士", "バトルダンサー", 14, 5, 4, 2000, true),
        b("leprechaun", "AR 8-9", "森羅導師", "ドルイド", 11, 4, 8, 2000, true),
        b("leprechaun", "AR 10-12", "魔神使い", "デーモンルーラー", 12, 6, 5, 2000, true),

        // --- スプリガン（AR p.6 全10種） ---
        b("spriggan", "表1 2-4", "密偵", "スカウト", 11, 9, 8, 2500),
        b("spriggan", "表1 5-6", "軽戦士", "フェンサー", 12, 9, 7, 2500),
        b("spriggan", "表1 7", "戦士", "ファイター", 10, 12, 6, 2000),
        b("spriggan", "表1 8-9", "拳闘士", "グラップラー", 11, 12, 5, 2000),
        b("spriggan", "表1 10-12", "野伏", "レンジャー", 11, 11, 6, 2500),
        b("spriggan", "表2 2-4", "射手", "シューター", 13, 9, 6, 2500),
        b("spriggan", "表2 5-6", "騎手", "ライダー", 9, 11, 8, 2500),
        b("spriggan", "表2 7", "戦舞士", "バトルダンサー", 12, 10, 6, 2000),
        b("spriggan", "表2 8-9", "練体士", "エンハンサー", 11, 10, 7, 2500),
        b("spriggan", "表2 10-12", "神官", "プリースト", 10, 9, 9, 2000),

        // --- アビスボーン（AR p.8 全10種） ---
        b("abyssborne", "表1 2-4", "野伏", "レンジャー", 8, 10, 9, 2500),
        b("abyssborne", "表1 5-6", "密偵", "スカウト", 11, 7, 9, 2500),
        b("abyssborne", "表1 7", "傭兵", "ファイターorグラップラー", 8, 11, 8, 2000),
        b("abyssborne", "表1 8-9", "魔法使い", "ソーサラーorコンジャラー", 6, 8, 13, 2000),
        b("abyssborne", "表1 10-12", "魔動機師", "マギテック", 9, 9, 9, 2000),
        b("abyssborne", "表2 2-4", "学者", "セージ", 6, 10, 11, 2500),
        b("abyssborne", "表2 5-6", "軽戦士", "フェンサー", 11, 6, 10, 2500),
        b("abyssborne", "表2 7", "戦舞士", "バトルダンサー", 10, 8, 9, 2000),
        b("abyssborne", "表2 8-9", "森羅導師", "ドルイド", 7, 8, 12, 2000),
        b("abyssborne", "表2 10-12", "魔神使い", "デーモンルーラー", 8, 6, 13, 2000),

        // --- ハイマン（AR p.10 全10種） ---
        b("highman", "表1 2-4", "妖精使い", "フェアリーテイマー", 7, 6, 14, 2000),
        b("highman", "表1 5-6", "学者", "セージ", 7, 5, 15, 2500),
        b("highman", "表1 7", "魔術師", "ソーサラー", 6, 7, 14, 2000),
        b("highman", "表1 8-9", "操霊術師", "コンジャラー", 7, 7, 13, 2000),
        b("highman", "表1 10-12", "神官", "プリースト", 6, 8, 13, 2000),
        b("highman", "表2 2-4", "軍師", "ウォーリーダー", 9, 7, 11, 2500),
        b("highman", "表2 5-6", "天地使い", "ジオマンサー", 8, 7, 12, 2500),
        b("highman", "表2 7", "森羅導師", "ドルイド", 6, 6, 15, 2000),
        b("highman", "表2 8-9", "魔神使い", "デーモンルーラー", 8, 6, 13, 2000),
        b("highman", "表2 10-12", "吟遊詩人", "セージ&バード", 5, 7, 15, 2000),

        // --- フロウライト（AR p.12 全10種） ---
        b("flowlight", "表1 2-4", "戦士", "ファイター", 7, 3, 9, 2000),
        b("flowlight", "表1 5-6", "魔術師", "ソーサラー", 7, 0, 12, 2000),
        b("flowlight", "表1 7", "魔導師", "ソーサラー&コンジャラー", 6, 0, 13, 1000),
        b("flowlight", "表1 8-9", "操霊術師", "コンジャラー", 5, 1, 13, 2000),
        b("flowlight", "表1 10-12", "学者", "セージ", 7, 1, 11, 2500),
        b("flowlight", "表2 2-4", "魔法戦士", "ファイター&ソーサラー", 7, 2, 10, 1000),
        b("flowlight", "表2 5-6", "神官", "プリースト", 6, 3, 10, 2000),
        b("flowlight", "表2 7", "妖精使い", "フェアリーテイマー", 5, 1, 13, 2000),
        b("flowlight", "表2 8-9", "森羅導師", "ドルイド", 5, 2, 12, 2000),
        b("flowlight", "表2 10-12", "魔神使い", "デーモンルーラー", 6, 1, 12, 2000),

        // --- ダークドワーフ（AR p.14 全10種） ---
        b("dark_dwarf", "表1 2-4", "神官", "プリースト", 6, 10, 10, 2000),
        b("dark_dwarf", "表1 5-6", "拳闘士", "グラップラー", 8, 12, 6, 2000),
        b("dark_dwarf", "表1 7", "戦士", "ファイター", 7, 11, 8, 2000),
        b("dark_dwarf", "表1 8-9", "魔動機師", "マギテック", 9, 10, 8, 2000),
        b("dark_dwarf", "表1 10-12", "野伏", "レンジャー", 9, 10, 7, 2500),
        b("dark_dwarf", "表2 2-4", "騎手", "ライダー", 8, 11, 7, 2500),
        b("dark_dwarf", "表2 5-6", "錬金術師", "アルケミスト", 9, 9, 8, 2500),
        b("dark_dwarf", "表2 7", "戦舞士", "バトルダンサー", 9, 11, 6, 2000),
        b("dark_dwarf", "表2 8-9", "軍師", "ウォーリーダー", 8, 9, 9, 2500),
        b("dark_dwarf", "表2 10-12", "魔神使い", "デーモンルーラー", 8, 8, 10, 2000),

        // --- アルヴ（AR p.16 全10種） ---
        b("alf", "表1 2-4", "密偵", "スカウト", 12, 5, 8, 2500),
        b("alf", "表1 5-6", "軽戦士", "フェンサー", 12, 6, 7, 2500),
        b("alf", "表1 7", "魔法使い", "ソーサラー", 9, 5, 11, 2000),
        b("alf", "表1 8-9", "神官", "プリースト", 10, 6, 9, 2000),
        b("alf", "表1 10-12", "学者", "セージ", 10, 5, 10, 2500),
        b("alf", "表2 2-4", "射手", "シューター", 13, 4, 8, 2500),
        b("alf", "表2 5-6", "拳闘士", "グラップラー", 11, 7, 7, 2000),
        b("alf", "表2 7", "操霊術師", "コンジャラー", 9, 4, 12, 2000),
        b("alf", "表2 8-9", "魔神使い", "デーモンルーラー", 9, 6, 10, 2000),
        b("alf", "表2 10-12", "魔動機師", "マギテック", 9, 7, 9, 2000),

        // --- シャドウ（AR p.18 全10種） ---
        b("shadow", "表1 2-4", "野伏", "レンジャー", 15, 6, 6, 2500),
        b("shadow", "表1 5-6", "剣士", "フェンサー", 17, 7, 3, 2500),
        b("shadow", "表1 7", "密偵", "スカウト", 16, 7, 4, 2500),
        b("shadow", "表1 8-9", "拳闘士", "グラップラー", 14, 8, 5, 2000),
        b("shadow", "表1 10-12", "戦士", "ファイター", 15, 9, 3, 2000),
        b("shadow", "表2 2-4", "魔動機師", "マギテック", 17, 5, 5, 2000),
        b("shadow", "表2 5-6", "射手", "シューター", 18, 6, 3, 2500),
        b("shadow", "表2 7", "練体士", "エンハンサー", 16, 6, 5, 2500),
        b("shadow", "表2 8-9", "錬金術師", "アルケミスト", 14, 8, 5, 2500),
        b("shadow", "表2 10-12", "騎手", "ライダー", 13, 7, 7, 2500),

        // --- ソレイユ（AR p.20 全10種） ---
        b("soleil", "表1 2-4", "神官", "プリースト", 9, 13, 4, 2000),
        b("soleil", "表1 5-6", "軽戦士", "フェンサー", 12, 12, 2, 2500),
        b("soleil", "表1 7", "戦士", "ファイター", 10, 15, 1, 2000),
        b("soleil", "表1 8-9", "拳闘士", "グラップラー", 12, 14, 0, 2000),
        b("soleil", "表1 10-12", "野伏", "レンジャー", 10, 13, 3, 2500),
        b("soleil", "表2 2-4", "射手", "シューター", 11, 14, 1, 2500),
        b("soleil", "表2 5-6", "騎手", "ライダー", 11, 13, 2, 2500),
        b("soleil", "表2 7", "錬金術師", "アルケミスト", 10, 11, 5, 2500),
        b("soleil", "表2 8-9", "趣味人", "バード", 11, 11, 4, 2500),
        b("soleil", "表2 10-12", "斥候", "スカウト", 12, 11, 3, 2500),

        // --- ウィークリング（AR p.23 全10種） ---
        b("weakling", "表1 2-4", "斥候", "スカウト", 10, 7, 6, 2500),
        b("weakling", "表1 5-6", "軽戦士", "フェンサー", 9, 8, 6, 2500),
        b("weakling", "表1 7", "戦士", "ファイター", 8, 10, 5, 2000),
        b("weakling", "表1 8-9", "神官", "プリースト", 7, 9, 7, 2000),
        b("weakling", "表1 10-12", "魔法使い", "ソーサラー", 7, 8, 8, 2000),
        b("weakling", "表2 2-4", "練体士", "エンハンサー", 8, 8, 7, 2500),
        b("weakling", "表2 5-6", "射手", "シューター", 10, 8, 5, 2500),
        b("weakling", "表2 7", "拳闘士", "グラップラー", 9, 9, 5, 2000),
        b("weakling", "表2 8-9", "森羅導師", "ドルイド", 7, 7, 9, 2000),
        b("weakling", "表2 10-12", "魔神使い", "デーモンルーラー", 7, 8, 8, 2000),

        // --- 『アウトロープロファイルブック』p.125「キャラクタービルディングブックへの対応」タイプ別基礎能力値 ---
        b("alf", "CBB戦士系", "CBB戦士系", "なし", 10, 8, 7, 3000, false, "OPB/CBB"),
        b("alf", "CBB密偵系", "CBB密偵系", "なし", 12, 5, 8, 3000, false, "OPB/CBB"),
        b("alf", "CBB魔導師系", "CBB魔導師系", "なし", 9, 5, 11, 3000, false, "OPB/CBB"),
        b("weakling", "CBB戦士系", "CBB戦士系", "なし", 8, 10, 5, 3000, false, "OPB/CBB"),
        b("weakling", "CBB密偵系", "CBB密偵系", "なし", 10, 7, 6, 3000, false, "OPB/CBB"),
        b("weakling", "CBB魔導師系", "CBB魔導師系", "なし", 7, 8, 8, 3000, false, "OPB/CBB"),
        b("shadow", "CBB戦士系", "CBB戦士系", "なし", 15, 9, 3, 3000, false, "OPB/CBB"),
        b("shadow", "CBB密偵系", "CBB密偵系", "なし", 16, 7, 4, 3000, false, "OPB/CBB"),
        b("shadow", "CBB魔導師系", "CBB魔導師系", "なし", 14, 6, 7, 3000, false, "OPB/CBB"),
        b("soleil", "CBB戦士系", "CBB戦士系", "なし", 10, 15, 1, 3000, false, "OPB/CBB"),
        b("soleil", "CBB密偵系", "CBB密偵系", "なし", 12, 11, 3, 3000, false, "OPB/CBB"),
        b("soleil", "CBB魔導師系", "CBB魔導師系", "なし", 9, 13, 4, 3000, false, "OPB/CBB"),

        // --- 『モンストラスロア』p.8〜9「生まれ表の新要素」追加データ ---
        b("human", "ML追加", "魔神使い", "デーモンルーラー", 6, 6, 9, 2000, true, "ML追加"),
        b("human", "ML追加", "森羅導師", "ドルイド", 5, 6, 10, 2000, true, "ML追加"),
        b("human", "ML追加", "騎手", "ライダー", 8, 8, 5, 2500, true, "ML追加"),
        b("human", "ML追加", "錬金術師", "アルケミスト", 7, 6, 8, 2500, true, "ML追加"),

        b("elf", "ML追加", "魔神使い(ML)", "デーモンルーラー", 10, 4, 12, 2000, true, "ML追加"),
        b("elf", "ML追加", "森羅導師(ML)", "ドルイド", 8, 5, 13, 2000, true, "ML追加"),
        b("elf", "ML追加", "騎手", "ライダー", 12, 6, 8, 2500, true, "ML追加"),

        b("dwarf", "ML追加", "森羅導師", "ドルイド", 4, 7, 9, 2000, true, "ML追加"),
        b("dwarf", "ML追加", "騎手", "ライダー", 4, 10, 6, 2500, true, "ML追加"),
        b("dwarf", "ML追加", "錬金術師", "アルケミスト", 5, 9, 6, 2500, true, "ML追加"),

        b("tabbit", "ML追加", "魔神使い(ML)", "デーモンルーラー", 6, 6, 10, 2000, true, "ML追加"),
        b("tabbit", "ML追加", "森羅導師(ML)", "ドルイド", 5, 6, 11, 2000, true, "ML追加"),
        b("tabbit", "ML追加", "錬金術師(ML)", "アルケミスト", 6, 7, 9, 2500, true, "ML追加"),

        b("runefolk", "ML追加", "騎手", "ライダー", 10, 11, 5, 2500, true, "ML追加"),
        b("runefolk", "ML追加", "錬金術師(ML)", "アルケミスト", 10, 9, 7, 2500, true, "ML追加"),

        b("nightmare", "ML追加", "魔神使い(ML)", "デーモンルーラー", 7, 11, 12, 2000, true, "ML追加"),
        b("nightmare", "ML追加", "森羅導師(ML)", "ドルイド", 8, 10, 12, 2000, true, "ML追加"),
        b("nightmare", "ML追加", "騎手", "ライダー", 10, 13, 7, 2500, true, "ML追加"),
        b("nightmare", "ML追加", "錬金術師", "アルケミスト", 11, 9, 10, 2500, true, "ML追加"),

        b("lycanthrope", "ML追加", "森羅導師", "ドルイド", 9, 7, 9, 2000, true, "ML追加"),

        b("lildraken", "ML追加", "魔神使い", "デーモンルーラー", 5, 12, 8, 2000, true, "ML追加"),
        b("lildraken", "ML追加", "森羅導師(ML)", "ドルイド", 4, 12, 9, 2000, true, "ML追加"),
        b("lildraken", "ML追加", "騎手", "ライダー", 6, 13, 6, 2500, true, "ML追加"),
        b("lildraken", "ML追加", "錬金術師(ML)", "アルケミスト", 5, 13, 7, 2500, true, "ML追加"),

        b("grassrunner", "ML追加", "騎手", "ライダー", 13, 1, 11, 2500, true, "ML追加"),
        b("grassrunner", "ML追加", "錬金術師(ML)", "アルケミスト", 13, 0, 12, 2500, true, "ML追加"),

        b("melia", "ML追加", "騎手", "ライダー", 8, 9, 12, 2500, true, "ML追加"),
        b("melia", "ML追加", "錬金術師", "アルケミスト", 9, 7, 13, 2500, true, "ML追加"),

        b("tience", "ML追加", "魔神使い(ML)", "デーモンルーラー", 7, 12, 9, 2000, true, "ML追加"),
        b("tience", "ML追加", "錬金術師", "アルケミスト", 9, 11, 8, 2500, true, "ML追加"),

        b("leprechaun", "ML追加", "魔神使い(ML)", "デーモンルーラー", 12, 4, 7, 2000, true, "ML追加"),
        b("leprechaun", "ML追加", "騎手", "ライダー", 13, 6, 4, 2500, true, "ML追加"),

        // --- 『バトルマスタリー』p.7〜8「追加生まれ表」全16種族74行完全収録 ---
        b("human", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 3, 8, 10, 2000, true, "BM追加"),
        b("human", "BM 5", "天地使い", "ジオマンサー", 5, 9, 7, 2500, true, "BM追加"),
        b("human", "BM 6", "錬金術師(BM)", "アルケミスト", 8, 5, 8, 2500, true, "BM追加"),
        b("human", "BM 7", "踊り子", "バトルダンサー", 10, 6, 5, 2000, true, "BM追加"),
        b("human", "BM 8", "騎手(BM)", "ライダー", 6, 8, 7, 2500, true, "BM追加"),
        b("human", "BM 9", "軍師", "ウォーリーダー", 8, 6, 7, 2500, true, "BM追加"),
        b("human", "BM 10-12", "森羅導師(BM)", "ドルイド", 4, 7, 10, 2000, true, "BM追加"),

        b("elf", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 9, 4, 13, 2000, true, "BM追加"),
        b("elf", "BM 5-6", "天地使い(BM)", "ジオマンサー", 10, 4, 12, 2500, true, "BM追加"),
        b("elf", "BM 7", "踊り子", "バトルダンサー", 13, 5, 8, 2000, true, "BM追加"),
        b("elf", "BM 8-9", "軍師(BM)", "ウォーリーダー", 11, 4, 11, 2500, true, "BM追加"),
        b("elf", "BM 10-12", "森羅導師(BM)", "ドルイド", 10, 3, 13, 2000, true, "BM追加"),

        b("dwarf", "BM 2-4", "天地使い", "ジオマンサー", 6, 6, 7, 2500, true, "BM追加"),
        b("dwarf", "BM 5-6", "錬金術師(BM)", "アルケミスト", 6, 7, 7, 2500, true, "BM追加"),
        b("dwarf", "BM 7", "踊り子", "バトルダンサー", 6, 10, 4, 2000, true, "BM追加"),
        b("dwarf", "BM 8-9", "騎手(BM)", "ライダー", 5, 9, 6, 2500, true, "BM追加"),
        b("dwarf", "BM 10-12", "軍師", "ウォーリーダー", 5, 8, 7, 2500, true, "BM追加"),

        b("tabbit", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 5, 6, 11, 2000, true, "BM追加"),
        b("tabbit", "BM 5-6", "天地使い", "ジオマンサー", 5, 8, 9, 2500, true, "BM追加"),
        b("tabbit", "BM 7", "森羅導師(BM)", "ドルイド", 7, 5, 10, 2000, true, "BM追加"),
        b("tabbit", "BM 8-9", "軍師(BM)", "ウォーリーダー", 8, 6, 8, 2500, true, "BM追加"),
        b("tabbit", "BM 10-12", "錬金術師(BM)", "アルケミスト", 7, 7, 8, 2500, true, "BM追加"),

        b("runefolk", "BM 2-4", "天地使い(BM)", "ジオマンサー", 10, 10, 6, 2500, true, "BM追加"),
        b("runefolk", "BM 5-6", "錬金術師(BM)", "アルケミスト", 11, 8, 7, 2500, true, "BM追加"),
        b("runefolk", "BM 7", "踊り子", "バトルダンサー", 12, 9, 5, 2000, true, "BM追加"),
        b("runefolk", "BM 8-9", "騎手(BM)", "ライダー", 9, 9, 8, 2500, true, "BM追加"),
        b("runefolk", "BM 10-12", "軍師(BM)", "ウォーリーダー", 10, 8, 8, 2500, true, "BM追加"),

        b("nightmare", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 7, 10, 13, 2000, true, "BM追加"),
        b("nightmare", "BM 5-6", "騎手(BM)", "ライダー", 10, 12, 8, 2500, true, "BM追加"),
        b("nightmare", "BM 7", "踊り子", "バトルダンサー", 11, 12, 7, 2000, true, "BM追加"),
        b("nightmare", "BM 8-9", "軍師(BM)", "ウォーリーダー", 9, 13, 8, 2500, true, "BM追加"),
        b("nightmare", "BM 10-12", "森羅導師(BM)", "ドルイド", 8, 10, 12, 2000, true, "BM追加"),

        b("lycanthrope", "BM 2-4", "天地使い", "ジオマンサー", 10, 7, 8, 2500, true, "BM追加"),
        b("lycanthrope", "BM 5-6", "錬金術師(BM)", "アルケミスト", 12, 7, 6, 2500, true, "BM追加"),
        b("lycanthrope", "BM 7", "踊り子", "バトルダンサー", 13, 6, 6, 2000, true, "BM追加"),
        b("lycanthrope", "BM 8-9", "騎手(BM)", "ライダー", 10, 8, 7, 2500, true, "BM追加"),
        b("lycanthrope", "BM 10-12", "軍師(BM)", "ウォーリーダー", 9, 9, 7, 2500, true, "BM追加"),

        b("lildraken", "BM 2-4", "天地使い(BM)", "ジオマンサー", 4, 13, 8, 2500, true, "BM追加"),
        b("lildraken", "BM 5-6", "錬金術師(BM)", "アルケミスト", 5, 13, 7, 2500, true, "BM追加"),
        b("lildraken", "BM 7", "踊り子", "バトルダンサー", 6, 14, 5, 2000, true, "BM追加"),
        b("lildraken", "BM 8-9", "軍師(BM)", "ウォーリーダー", 5, 12, 8, 2500, true, "BM追加"),
        b("lildraken", "BM 10-12", "森羅導師(BM)", "ドルイド", 5, 11, 9, 2000, true, "BM追加"),

        b("grassrunner", "BM 2-4", "天地使い(BM)", "ジオマンサー", 11, 1, 13, 2500, true, "BM追加"),
        b("grassrunner", "BM 5-6", "錬金術師(BM)", "アルケミスト", 12, 1, 12, 2500, true, "BM追加"),
        b("grassrunner", "BM 7", "踊り子", "バトルダンサー", 13, 1, 11, 2000, true, "BM追加"),
        b("grassrunner", "BM 8-9", "騎手(BM)", "ライダー", 12, 0, 13, 2500, true, "BM追加"),
        b("grassrunner", "BM 10-12", "軍師(BM)", "ウォーリーダー", 11, 1, 13, 2500, true, "BM追加"),

        b("melia", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 7, 8, 14, 2000, true, "BM追加"),
        b("melia", "BM 5-6", "天地使い(BM)", "ジオマンサー", 8, 9, 12, 2500, true, "BM追加"),
        b("melia", "BM 7", "踊り子", "バトルダンサー", 9, 8, 12, 2000, true, "BM追加"),
        b("melia", "BM 8-9", "軍師(BM)", "ウォーリーダー", 8, 8, 13, 2500, true, "BM追加"),
        b("melia", "BM 10-12", "森羅導師(BM)", "ドルイド", 7, 7, 15, 2000, true, "BM追加"),

        b("tience", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 7, 11, 10, 2000, true, "BM追加"),
        b("tience", "BM 5-6", "天地使い(BM)", "ジオマンサー", 8, 11, 9, 2500, true, "BM追加"),
        b("tience", "BM 7", "踊り子", "バトルダンサー", 10, 13, 5, 2000, true, "BM追加"),
        b("tience", "BM 8-9", "軍師(BM)", "ウォーリーダー", 9, 11, 8, 2500, true, "BM追加"),
        b("tience", "BM 10-12", "森羅導師(BM)", "ドルイド", 6, 12, 10, 2000, true, "BM追加"),

        b("leprechaun", "BM 2-4", "魔神使い(BM)", "デーモンルーラー", 11, 3, 9, 2000, true, "BM追加"),
        b("leprechaun", "BM 5-6", "天地使い(BM)", "ジオマンサー", 10, 6, 7, 2500, true, "BM追加"),
        b("leprechaun", "BM 7", "踊り子", "バトルダンサー", 13, 5, 5, 2000, true, "BM追加"),
        b("leprechaun", "BM 8-9", "錬金術師(BM)", "アルケミスト", 14, 4, 5, 2500, true, "BM追加"),
        b("leprechaun", "BM 10-12", "森羅導師(BM)", "ドルイド", 12, 3, 8, 2000, true, "BM追加"),

        b("alf", "BM 2-5", "天地使い", "ジオマンサー", 11, 6, 8, 2500, true, "BM追加"),
        b("alf", "BM 6-8", "踊り子", "バトルダンサー", 13, 5, 7, 2000, true, "BM追加"),
        b("alf", "BM 9-12", "軍師", "ウォーリーダー", 10, 6, 9, 2500, true, "BM追加"),

        b("weakling", "BM 2-5", "天地使い", "ジオマンサー", 7, 8, 8, 2500, true, "BM追加"),
        b("weakling", "BM 6-8", "踊り子", "バトルダンサー", 10, 8, 5, 2000, true, "BM追加"),
        b("weakling", "BM 9-12", "軍師", "ウォーリーダー", 9, 7, 7, 2500, true, "BM追加"),

        b("shadow", "BM 2-5", "天地使い", "ジオマンサー", 14, 6, 7, 2500, true, "BM追加"),
        b("shadow", "BM 6-8", "踊り子", "バトルダンサー", 17, 7, 3, 2000, true, "BM追加"),
        b("shadow", "BM 9-12", "軍師", "ウォーリーダー", 15, 8, 4, 2500, true, "BM追加"),

        b("soleil", "BM 2-5", "天地使い", "ジオマンサー", 10, 12, 4, 2500, true, "BM追加"),
        b("soleil", "BM 6-8", "踊り子", "バトルダンサー", 12, 13, 1, 2000, true, "BM追加"),
        b("soleil", "BM 9-12", "軍師", "ウォーリーダー", 11, 12, 3, 2500, true, "BM追加")
    )

    fun birthsForParentRace(parentRaceId: String): List<RaceBirthEntry> =
        ALL_BIRTHS.filter { it.parentRaceId == parentRaceId }

    fun variantsForFilter(group: RaceGroup, query: String = ""): List<PlayableRaceVariant> {
        val q = query.trim().lowercase()
        return ALL_VARIANTS.filter { v ->
            val groupMatch = when (group) {
                RaceGroup.ALL -> true
                RaceGroup.RARE -> v.isRareSpecies
                else -> v.categoryGroup == group
            }
            if (!groupMatch) return@filter false
            if (q.isEmpty()) return@filter true
            v.displayName.lowercase().contains(q) ||
                v.parentRaceName.lowercase().contains(q) ||
                v.traitBracketSummary.lowercase().contains(q) ||
                v.roleHint.lowercase().contains(q)
        }
    }

    /**
     * シート上の種族名・種族特徴文字列から最も一致する PlayableRaceVariant を解決
     */
    fun findVariant(raceNameRaw: String, raceAbilityRaw: String = ""): PlayableRaceVariant? {
        val r = raceNameRaw.trim()
        if (r.isEmpty()) return null
        val normalized = r.replace("(", "（").replace(")", "）")
        ALL_VARIANTS.firstOrNull { it.displayName == normalized || it.displayName == r }?.let { return it }

        // ゆとシートⅡなどの表記揺れ吸収
        when {
            normalized.contains("パイカ") -> return ALL_VARIANTS.first { it.id == "paika_tabbit" }
            normalized.contains("リパス") -> return ALL_VARIANTS.first { it.id == "lipas_tabbit" }
            normalized.contains("スノウエルフ") -> return ALL_VARIANTS.first { it.id == "snow_elf" }
            normalized.contains("ミストエルフ") -> return ALL_VARIANTS.first { it.id == "mist_elf" }
            normalized.contains("護衛型ルーンフォーク") -> return ALL_VARIANTS.first { it.id == "guardian_runefolk" }
            normalized.contains("戦闘型ルーンフォーク") -> return ALL_VARIANTS.first { it.id == "combat_runefolk" }
            normalized.contains("ソレイユナイトメア") || (normalized.contains("ナイトメア") && normalized.contains("ソレイユ")) ->
                return ALL_VARIANTS.first { it.id == "soleil_nightmare" }
            normalized.contains("シャドウナイトメア") || (normalized.contains("ナイトメア") && normalized.contains("シャドウ")) ->
                return ALL_VARIANTS.first { it.id == "shadow_nightmare" }
            normalized.contains("大型草食獣") -> return ALL_VARIANTS.first { it.id == "large_herbivore_lycanthrope" }
            normalized.contains("小型草食獣") -> return ALL_VARIANTS.first { it.id == "small_herbivore_lycanthrope" }
            normalized.contains("小翼種") -> return ALL_VARIANTS.first { it.id == "small_wing_lildraken" }
            normalized.contains("有毛種") -> return ALL_VARIANTS.first { it.id == "hairy_lildraken" }
            normalized.contains("アリーシャ") -> return ALL_VARIANTS.first { it.id == "alicia_grassrunner" }
            normalized.contains("クリメノス") -> return ALL_VARIANTS.first { it.id == "crimenos_grassrunner" }
            normalized.contains("カーニバラス") -> return ALL_VARIANTS.first { it.id == "carnivorous_melia" }
            normalized.contains("ファンギー") -> return ALL_VARIANTS.first { it.id == "fungi_melia" }
            normalized.contains("機解種") -> return ALL_VARIANTS.first { it.id == "machine_tience" }
            normalized.contains("魔解種") -> return ALL_VARIANTS.first { it.id == "demon_tience" }
            normalized.contains("放浪種") -> return ALL_VARIANTS.first { it.id == "wandering_leprechaun" }
            normalized.contains("探索種") -> return ALL_VARIANTS.first { it.id == "explorer_leprechaun" }
            normalized.contains("スプリガン") -> return ALL_VARIANTS.first { it.id == "spriggan" }
            normalized.contains("アビスボーン") -> {
                val combined = "$normalized $raceAbilityRaw"
                return when {
                    combined.contains("アビスアーム") -> ALL_VARIANTS.first { it.id == "abyssborne_arm" }
                    combined.contains("アビスアイ") -> ALL_VARIANTS.first { it.id == "abyssborne_eye" }
                    else -> ALL_VARIANTS.first { it.id == "abyssborne_trunk" }
                }
            }
            normalized.contains("ハイマン") -> return ALL_VARIANTS.first { it.id == "highman" }
            normalized.contains("フロウライト") -> return ALL_VARIANTS.first { it.id == "flowlight" }
            normalized.contains("ダークドワーフ") -> return ALL_VARIANTS.first { it.id == "dark_dwarf" }
            normalized.contains("アルヴ") -> return ALL_VARIANTS.first { it.id == "alf" }
            normalized.contains("シャドウ") -> return ALL_VARIANTS.first { it.id == "shadow" }
            normalized.contains("ソレイユ") -> return ALL_VARIANTS.first { it.id == "soleil" }
            normalized.contains("ウィークリング") -> {
                val combined = "$normalized $raceAbilityRaw"
                return when {
                    combined.contains("タンノズ") || combined.contains("甲殻") -> ALL_VARIANTS.first { it.id == "weakling_tannoz" }
                    combined.contains("バジリスク") || combined.contains("石化") -> ALL_VARIANTS.first { it.id == "weakling_basilisk" }
                    combined.contains("ミノタウロス") || combined.contains("剛力") -> ALL_VARIANTS.first { it.id == "weakling_minotaur" }
                    else -> ALL_VARIANTS.first { it.id == "weakling_garuda" }
                }
            }
            normalized.contains("ナイトメア") -> {
                return when {
                    normalized.contains("エルフ") -> ALL_VARIANTS.first { it.id == "nightmare_elf" }
                    normalized.contains("ドワーフ") -> ALL_VARIANTS.first { it.id == "nightmare_dwarf" }
                    normalized.contains("リルドラケン") -> ALL_VARIANTS.first { it.id == "nightmare_lildraken" }
                    else -> ALL_VARIANTS.first { it.id == "nightmare_human" }
                }
            }
            normalized.contains("メリア") -> {
                return if (normalized.contains("長命")) ALL_VARIANTS.first { it.id == "melia_long" }
                else ALL_VARIANTS.first { it.id == "melia_short" }
            }
        }
        return ALL_VARIANTS.firstOrNull { normalized.contains(it.parentRaceName) }
    }

    fun unselectableSkillKeysForRace(raceName: String, raceAbility: String = ""): Set<String> =
        findVariant(raceName, raceAbility)?.unselectableSkillKeys ?: when {
            raceName.contains("タビット") -> setOf("lvPri")
            raceName.contains("ルーンフォーク") -> setOf("lvPri", "lvFai")
            raceName.contains("フロウライト") -> setOf("lvEnh")
            else -> emptySet()
        }

    fun skillKeysFromSpec(spec: String): List<List<String>> {
        if (spec.isBlank() || spec.startsWith("なし")) return emptyList()
        val nameToKey = CharacterSheet.SKILL_DEFS.associate { it.name to it.key }
        if (spec.contains("or")) {
            // 選択式（例: "ファイターorグラップラー"）→ 候補リストをそれぞれ返す
            return spec.split("or").mapNotNull { s -> nameToKey[s.trim()]?.let { listOf(it) } }
        }
        // 同時習得式（例: "ソーサラー&コンジャラー"）
        val keys = spec.split("&").mapNotNull { s -> nameToKey[s.trim()] }
        return if (keys.isEmpty()) emptyList() else listOf(keys)
    }
}
