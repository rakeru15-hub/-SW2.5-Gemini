package com.example.sw25floating.scenario

import com.example.sw25floating.character.CharacterSheet
import kotlin.math.ceil
import kotlin.random.Random

/**
 * 『ヴァイスシティ ―悪徳の贄―』第三部データ完全準拠テーブル群
 * - ヴァイスシティマップ（6列 A〜F × 9行 ア〜ケ 全35空白ブロック＋固定A/B/C）＆ ブロック決定表（p.114/125）
 * - ヴァイスシティ目標値決定表（目標値A/B/C：PC平均レベル連動 p.114）
 * - 脅威度チェッカー ＆ 全9分類の遭遇表（蛮族/動物/植物/アンデッド/魔法生物/魔動機/幻獣/魔神/人族 ＋ 魔神化◎/◎◎ p.115-116）
 * - 魔神化能力表（全18種 d66 ＋ 部位決定表 ＋ 固定値上昇表 p.117-119）
 * - 獲得物決定表 ＆ 特殊獲得物決定表（p.114）、呪い決定表（全18種 p.120）、罠決定表（全6種 p.120）
 */
object ViceCityTables {

    // 行ラベル（南→北）：ア〜ウ(脅威+0), エ〜カ(脅威+0.5), キ〜ケ(脅威+1.0)
    val ROW_KANA = listOf("ア", "イ", "ウ", "エ", "オ", "カ", "キ", "ク", "ケ")
    val COL_ALPHA = listOf("A", "B", "C", "D", "E", "F")

    // 公式マップ（PDF p.127）に存在する旧市街の35空白ブロック座標（col, row）
    val VALID_OLD_TOWN_BLOCKS: List<String> = listOf(
        "ア-B",
        "イ-A", "イ-B",
        "ウ-A", "ウ-B", "ウ-C", "ウ-D", "ウ-E",
        "エ-A", "エ-B", "エ-C", "エ-D",
        "オ-A", "オ-B", "オ-C", "オ-D",
        "カ-A", "カ-B", "カ-C", "カ-D", "カ-E", "カ-F",
        "キ-A", "キ-B", "キ-C", "キ-D", "キ-E", "キ-F",
        "ク-C", "ク-D", "ク-E", "ク-F",
        "ケ-D", "ケ-E", "ケ-F"
    )

    // 全36種のd66パラグラフ番号一覧
    val ALL_D66_CODES: List<Int> = buildList {
        for (d1 in 1..6) for (d2 in 1..6) add(d1 * 10 + d2)
    }

    data class ParagraphMeta(
        val code: Int,
        val name: String,
        val icon: String,
        val hasSleep: Boolean = false,
        val hasBuy: Boolean = false,
        val hasSell: Boolean = false,
        val hasRandomEvent: Boolean = false,
        val hasFellow: Boolean = false,
        val shortHint: String = ""
    )

    val PARAGRAPH_META: Map<Int, ParagraphMeta> = listOf(
        ParagraphMeta(11, "宿屋〈ドワーフの火祭り亭〉", "🛏", hasSleep = true, shortHint = "タイタスと少年シモンの宿・地下室イベント"),
        ParagraphMeta(12, "船乗りの家", "⚓", hasSleep = true, shortHint = "大船長マシュー・渡河許可証クエスト・地下室の秘密"),
        ParagraphMeta(13, "始祖神の大神殿跡", "🏛", hasRandomEvent = true, shortHint = "ライフォス神殿廃墟・地下室ガートランド墓碑パズル"),
        ParagraphMeta(14, "運河に架かる橋", "🌉", hasRandomEvent = true, shortHint = "増水判定・魔神化カルヴェルトウォーム戦"),
        ParagraphMeta(15, "茶会通り", "☕", hasRandomEvent = true, shortHint = "旧高級住宅街・死体発見・幽霊屋敷ロビン"),
        ParagraphMeta(16, "水没宮殿", "🌊", shortHint = "トランプの迷宮(絵札3枚)・第5階層地底湖とレナード老人・24日大祭"),
        ParagraphMeta(21, "奇怪な家", "🔭", shortHint = "シャザーレィ5体・“奈落憑き”ヨウレルヘの魔域研究"),
        ParagraphMeta(22, "倒れた巨兵", "🤖", hasRandomEvent = true, shortHint = "全長80mコロッサス内部8区画迷宮・マルカの依頼・賢神像9メダルパズル"),
        ParagraphMeta(23, "自由市場", "🎪", hasSleep = true, hasBuy = true, shortHint = "価格変動市場・食堂〈山月亭〉薬膳料理・カリン消息聞き込み"),
        ParagraphMeta(24, "処刑台公園", "⚔", hasRandomEvent = true, shortHint = "石を投げる新米少女リーリャ救出・吊るされた死体調査"),
        ParagraphMeta(25, "凱旋通り", "⛩", hasSleep = true, hasRandomEvent = true, shortHint = "“暗夜公主”ゾフィーの娼婦組合・凱旋門内部アンデッドと双子像"),
        ParagraphMeta(26, "恐ろしの森", "🌲", hasRandomEvent = true, shortHint = "丸木橋の谷川・〈金蝶花〉群生地・狂信者エドガーの小屋"),
        ParagraphMeta(31, "聖銀同盟", "⚖", hasSleep = true, shortHint = "“聖銀の盟主”イオニスの仕事仲介塔・獲得物3倍買取・呪い解除"),
        ParagraphMeta(32, "流民街", "🏚", hasSleep = true, hasRandomEvent = true, shortHint = "孤児クロードと難病の妹エミー・神官ゼシカのハルーラ神殿"),
        ParagraphMeta(33, "石の街", "🗿", shortHint = "石化毒の白霧(生命抵抗DC20)・石化した協力者トリシア救出"),
        ParagraphMeta(34, "酒場〈死にたがりの亡者亭〉", "🍺", shortHint = "店主トトニー・女給アンジェラ結婚式・依頼屋ボルドー・人族vs蛮族乱闘"),
        ParagraphMeta(35, "古戦場", "💣", hasRandomEvent = true, shortHint = "地図屋リライラ＆チャーリー・浮遊魔動機雷原(達成値累計50突破)"),
        ParagraphMeta(36, "時計塔屋敷", "🕰", hasSleep = true, shortHint = "“元雷帝”ティエラ管理アパート・マーシアのお茶・サイモン実験薬"),
        ParagraphMeta(41, "常夜紅城", "🏯", hasSleep = true, hasRandomEvent = true, shortHint = "蛮族歓楽街・地下格闘場連勝賞金・“紅霧の”ナグーザーバラ決戦"),
        ParagraphMeta(42, "奴隷商", "⛓", hasBuy = true, hasSell = true, hasFellow = true, shortHint = "“監守長”ウルドの館(要住民証)・目玉フェロー3名・死体売買"),
        ParagraphMeta(43, "オシャレ小路", "🌹", hasSleep = true, hasRandomEvent = true, shortHint = "毒茶を勧める殺人住民たちの罠"),
        ParagraphMeta(44, "鍋底", "🌋", hasSleep = true, hasBuy = true, shortHint = "蛮族の関所・低地の森・ルーンフォーク少女キーラと炎獣の洞窟"),
        ParagraphMeta(45, "紫煙漂う裏路地", "💨", hasRandomEvent = true, shortHint = "紫煙の覚醒と禁断症状・“麻薬王”ワルター＆モルデンの麻薬窟"),
        ParagraphMeta(46, "火葬場", "🔥", hasBuy = true, hasSell = true, hasRandomEvent = true, shortHint = "大穴の火葬場・死体売買プロビド商会"),
        ParagraphMeta(51, "つながれた浮遊岩", "🪨", hasRandomEvent = true, shortHint = "鎖の階段・ダルクレム神殿パンジャ＝ガジャ・旧坑道クリフ救出"),
        ParagraphMeta(52, "黒メノウ小路", "🎲", hasSleep = true, hasBuy = true, hasSell = true, shortHint = "〈魔神化血清〉薬屋・30倍d66賭博場・“傷痕の”テレサの隠れ家"),
        ParagraphMeta(53, "大運河橋", "🛶", hasRandomEvent = true, shortHint = "高さ30m石造水道橋・グリフォン2体・運河の渡し舟パスポート(500G)"),
        ParagraphMeta(54, "死者の蠢く公園", "🏇", hasRandomEvent = true, shortHint = "夜間アンデッド・池の畔の5ラウンド『デュラハン戦車レース』！"),
        ParagraphMeta(55, "迷宮小路", "🌀", shortHint = "トランプの迷宮(合計22またはAで4方角脱出)"),
        ParagraphMeta(56, "ミルタバル神殿市場", "⛪", hasSleep = true, hasBuy = true, hasSell = true, shortHint = "市場・ミルタバル神殿内の盗賊ギルド(情報収集+2)・サーカス猛獣騒動"),
        ParagraphMeta(61, "魔神窟", "🔮", shortHint = "魔方陣の守り手・地下貯水プールのケパラウラ女傑ヘリュクッカと転移装置"),
        ParagraphMeta(62, "戦士の丘", "🌳", hasRandomEvent = true, shortHint = "英雄石像群・“百年語り”ニクス・リニクスが語る5つの神話と歴史"),
        ParagraphMeta(63, "魔女の占いの店", "🔮", hasSleep = true, hasBuy = true, shortHint = "毒舌メイドのコーティ・“夜明けの魔女”レイチェンの運勢占いと特製薬草"),
        ParagraphMeta(64, "人形屋敷", "🪆", hasSleep = true, shortHint = "ホムンクルスのメイド5体・大魔法使いネイサン・レイの魔域誘引研究書斎"),
        ParagraphMeta(65, "黒鉄城", "🏰", hasRandomEvent = true, shortHint = "魔動機大扉(黒剣の鍵)・“死体収集家”ベネアス決戦・城閣マリアと26日奈落の魔域"),
        ParagraphMeta(66, "茨の館", "🥀", hasSleep = true, shortHint = "執事エドワード(Lv9拳闘士)と侍女メアリー・匿われた8歳の幼公爵ラピュサリス")
    ).associateBy { it.code }

    // ヴァイスシティブロック決定表（PDF p.116）
    private val BLOCK_PLACEMENT_ROWS: List<List<String>> = listOf(
        listOf("ア-B", "イ-B", "ウ-B", "ウ-C", "エ-A", "オ-B", "オ-D", "カ-F", "キ-C", "カ-A", "ケ-D"),
        listOf("イ-A", "ウ-D", "ウ-A", "エ-C", "エ-D", "オ-C", "カ-C", "キ-B", "キ-E", "ク-F"),
        listOf("ウ-E", "エ-B", "ウ-B", "オ-A", "カ-D", "カ-B", "キ-F", "キ-D", "ク-E", "ケ-F", "ケ-E")
    )

    fun pickBlockForRevealedParagraph(occupiedBlocks: Set<String>): String? {
        val rowIdx = when (Random.nextInt(1, 7)) {
            1, 2 -> 0
            3, 4 -> 1
            else -> 2
        }
        for (cand in BLOCK_PLACEMENT_ROWS[rowIdx]) {
            if (cand in VALID_OLD_TOWN_BLOCKS && cand !in occupiedBlocks) return cand
        }
        return VALID_OLD_TOWN_BLOCKS.firstOrNull { it !in occupiedBlocks }
    }

    /**
     * 未配置のd66パラグラフを公式スライド規則（1d: 1〜3なら小さい番号、4〜6なら大きい番号へスライド）で決定（PDF p.10-11）
     */
    fun rollUnplacedParagraphCode(alreadyPlacedCodes: Set<Int>): Int? {
        val remaining = ALL_D66_CODES.filter { it !in alreadyPlacedCodes }
        if (remaining.isEmpty()) return null
        val raw = Random.nextInt(1, 7) * 10 + Random.nextInt(1, 7)
        if (raw in remaining) return raw
        val slideDown = Random.nextInt(1, 7) <= 3
        return if (slideDown) {
            remaining.lastOrNull { it < raw } ?: remaining.first()
        } else {
            remaining.firstOrNull { it > raw } ?: remaining.last()
        }
    }

    // ヴァイスシティ目標値決定表（PDF p.116：PCの平均レベルのみを参照）
    fun targetDc(tier: String, party: List<CharacterSheet>): Int {
        val avgLv = if (party.isNotEmpty()) party.map { it.adventurerLevel() }.average() else 2.0
        val idx = when {
            avgLv <= 1.5 -> 0
            avgLv <= 2.5 -> 1
            avgLv <= 3.5 -> 2
            avgLv <= 4.5 -> 3
            avgLv <= 5.5 -> 4
            else -> 5
        }
        val tableA = intArrayOf(8, 9, 10, 11, 13, 14)
        val tableB = intArrayOf(10, 11, 12, 14, 15, 16)
        val tableC = intArrayOf(12, 13, 14, 16, 17, 18)
        return when (tier.uppercase()) {
            "A" -> tableA[idx]
            "C" -> tableC[idx]
            else -> tableB[idx]
        }
    }

    // 街の位置による脅威度の修正（PDF p.14 / p.116）
    fun blockThreatModifier(blockId: String): Double {
        val row = blockId.substringBefore("-")
        return when (row) {
            "エ", "オ", "カ" -> 0.5
            "キ", "ク", "ケ" -> 1.0
            else -> 0.0
        }
    }

    data class RolledEncounterUnit(
        val monsterId: String,
        val count: Int,
        val demonizeStage: Int = 0 // 0 | 1(◎) | 2(◎◎)
    )

    data class RolledViceEncounter(
        val tableCategory: String,
        val rankLabel: String, // "通常" | "強敵" | "ボス"
        val threatValue: Double,
        val units: List<RolledEncounterUnit>,
        val leaderSwordShards: Int,
        val totalAbyssShardsDrop: Int
    ) {
        fun toPairs(): List<Pair<String, Int>> =
            units.groupBy { it.monsterId }.map { (mid, list) -> mid to list.sumOf { it.count } }

        fun maxDemonizeStage(): Int = units.maxOfOrNull { it.demonizeStage } ?: 0
    }

    private fun threatColumn(threat: Double): Int = when {
        threat < 2.1 -> 0
        threat < 3.3 -> 1
        threat < 4.5 -> 2
        threat < 5.8 -> 3
        threat < 7.1 -> 4
        else -> 5
    }

    /**
     * 全9分類のヴァイスシティ公式遭遇表（PDF p.117-118）に基づく敵編成生成
     */
    fun rollEncounter(
        category: String, // "蛮族" | "動物" | "植物" | "アンデッド" | "魔法生物" | "魔動機" | "幻獣" | "魔神" | "人族"
        tier: String,     // "normal" | "strong" | "boss"
        party: List<CharacterSheet>,
        fellowAndEscortCount: Int,
        blockId: String
    ): RolledViceEncounter {
        val avgLv = if (party.isNotEmpty()) ceil(party.map { it.adventurerLevel() }.average() * 10.0) / 10.0 else 2.5
        val locMod = blockThreatModifier(blockId)
        val tierMod = if (tier == "strong" || tier == "boss") 1.0 else 0.0
        val effPartySize = party.size + fellowAndEscortCount * 0.5
        val rollsCount = when {
            effPartySize < 2.0 -> 1
            effPartySize < 3.5 -> 2
            effPartySize < 5.0 -> 2
            else -> 3
        }
        val secondPlusBonus = if (effPartySize in 3.5..4.99 || effPartySize >= 6.5) 0.5 else 0.0

        val units = mutableListOf<RolledEncounterUnit>()
        val baseThreatFirst = avgLv + locMod + tierMod

        for (rIdx in 0 until rollsCount) {
            val th = if (rIdx == 0) baseThreatFirst else (avgLv + locMod + secondPlusBonus)
            val col = threatColumn(th)
            val d6 = Random.nextInt(1, 7)
            units.add(lookupEncounterCell(category, col, d6))
        }

        val abyssDrop = units.sumOf { it.demonizeStage * it.count }
        val bossShards = if (tier == "boss") (avgLv.toInt() + 2).coerceIn(3, 9) else 0
        val rankJa = when (tier) {
            "boss" -> "ボス"
            "strong" -> "強敵"
            else -> "敵"
        }

        return RolledViceEncounter(
            tableCategory = category,
            rankLabel = rankJa,
            threatValue = baseThreatFirst,
            units = units,
            leaderSwordShards = bossShards,
            totalAbyssShardsDrop = abyssDrop
        )
    }

    private fun lookupEncounterCell(category: String, col: Int, d6: Int): RolledEncounterUnit {
        fun u(id: String, cnt: Int = 1, dem: Int = 0) = RolledEncounterUnit(id, cnt, dem)
        return when (category) {
            "蛮族" -> when (col) {
                0 -> when (d6) {
                    1 -> u("mon_蛮族_lv1_ダガーフッド", 2)
                    2 -> u("mon_蛮族_lv1_アローフッド", 2)
                    3 -> u("mon_蛮族_lv2_ゴブリン", 1)
                    4 -> u("mon_蛮族_lv2_サーベルフッド", 1)
                    5 -> u("mon_蛮族_lv2_フーグル", 1)
                    else -> u("mon_蛮族_lv2_グレムリン", 1)
                }
                1 -> when (d6) {
                    1 -> u("mon_蛮族_lv2_サーベルフッド", 2)
                    2 -> u("mon_蛮族_lv2_ゴブリン", 2)
                    3 -> u("mon_蛮族_lv3_シールドフッド", 1)
                    4 -> u("mon_蛮族_lv3_ボルグ", 1)
                    5 -> u("mon_蛮族_lv3_フーグルマンサー", 1)
                    else -> u("mon_蛮族_lv2_ゴブリン", 1, dem = 1)
                }
                2 -> when (d6) {
                    1 -> u("mon_蛮族_lv3_ボルグ", 2)
                    2 -> u("mon_蛮族_lv3_シールドフッド", 2)
                    3 -> u("mon_蛮族_lv4_ボルグハイランダー", 1)
                    4 -> u("mon_蛮族_lv4_レッサーオーガ", 1)
                    5 -> u("mon_蛮族_lv3_ボルグ", 1, dem = 1)
                    else -> u("mon_蛮族_lv3_フーグルマンサー", 1, dem = 1)
                }
                3 -> when (d6) {
                    1 -> u("mon_蛮族_lv4_ボルグハイランダー", 2)
                    2 -> u("mon_蛮族_lv4_レッサーオーガ", 2)
                    3 -> u("mon_蛮族_lv5_フーグルアサルター", 1)
                    4 -> u("mon_蛮族_lv5_ボルグヘビーアーム", 1)
                    5 -> u("mon_蛮族_lv4_ボルグハイランダー", 1, dem = 1)
                    else -> u("mon_蛮族_lv4_レッサーオーガ", 1, dem = 1)
                }
                4 -> when (d6) {
                    1 -> u("mon_蛮族_lv5_フーグルアサルター", 2)
                    2 -> u("mon_蛮族_lv5_ボルグヘビーアーム", 2)
                    3 -> u("mon_蛮族_lv6_トロール", 1)
                    4 -> u("mon_蛮族_lv6_ケパラウラ", 1)
                    5 -> u("mon_蛮族_lv5_ボルグヘビーアーム", 1, dem = 1)
                    else -> u("mon_蛮族_lv6_ディアボロカデット(魔人形態)", 1)
                }
                else -> when (d6) {
                    1 -> u("mon_蛮族_lv6_トロール", 2)
                    2 -> u("mon_蛮族_lv5_フーグルアサルター", 2, dem = 1)
                    3 -> u("mon_蛮族_lv6_ケパラウラ", 1, dem = 1)
                    4 -> u("mon_蛮族_lv5_ボルグヘビーアーム", 1, dem = 2)
                    5 -> u("mon_蛮族_lv6_ディアボロカデット(魔人形態)", 1, dem = 1)
                    else -> u("mon_蛮族_lv7_ドレイク(魔人形態)", 1)
                }
            }

            "動物" -> when (col) {
                0 -> if (d6 <= 2) u("mon_動物_lv1_ウルフ", 2) else if (d6 <= 4) u("mon_動物_lv2_ジャイアントリザード", 1) else u("mon_動物_lv2_パープルアント", 1)
                1 -> if (d6 <= 2) u("mon_動物_lv2_パープルアント", 2) else if (d6 <= 4) u("mon_動物_lv3_グレイリンクス", 1) else u("mon_動物_lv3_パックリーダー", 1)
                2 -> if (d6 <= 2) u("mon_動物_lv3_グレイリンクス", 2) else if (d6 <= 4) u("mon_動物_lv2_ジャイアントリザード", 2, dem = 1) else u("mon_動物_lv4_シャープネイル", 1)
                3 -> if (d6 <= 2) u("mon_動物_lv4_シャープネイル", 2) else if (d6 <= 4) u("mon_動物_lv5_サンドウォーム", 1) else u("mon_動物_lv4_ディノス", 1)
                4 -> if (d6 <= 2) u("mon_動物_lv4_ディノス", 1, dem = 1) else if (d6 <= 4) u("mon_動物_lv5_サンドウォーム", 1, dem = 1) else u("mon_動物_lv6_カルヴェルトウォーム", 1)
                else -> if (d6 <= 2) u("mon_動物_lv4_ディノス", 1, dem = 2) else if (d6 <= 4) u("mon_動物_lv6_カルヴェルトウォーム", 1) else u("mon_動物_lv6_カルヴェルトウォーム", 1, dem = 1)
            }

            "植物" -> when (col) {
                0 -> u("mon_植物_lv2_スチームポッド", 1)
                1 -> if (d6 <= 2) u("mon_植物_lv2_スチームポッド", 2) else if (d6 <= 4) u("mon_植物_lv3_ダンシングソーン", 1) else u("mon_植物_lv2_スチームポッド", 1, dem = 1)
                2 -> if (d6 <= 2) u("mon_植物_lv3_ダンシングソーン", 2) else if (d6 <= 4) u("mon_植物_lv4_コイルアイヴィー", 1) else u("mon_植物_lv3_ダンシングソーン", 1, dem = 1)
                3 -> if (d6 <= 2) u("mon_植物_lv4_コイルアイヴィー", 2) else if (d6 <= 4) u("mon_植物_lv3_ダンシングソーン", 2, dem = 1) else u("mon_植物_lv4_コイルアイヴィー", 1, dem = 1)
                4 -> if (d6 <= 2) u("mon_植物_lv5_ブラッディーペタル", 1) else if (d6 <= 4) u("mon_植物_lv4_コイルアイヴィー", 1, dem = 2) else u("mon_植物_lv6_グラデーションプラム", 1)
                else -> if (d6 <= 2) u("mon_植物_lv5_ブラッディーペタル", 1, dem = 1) else if (d6 <= 4) u("mon_植物_lv6_グラデーションプラム", 2) else u("mon_植物_lv6_グラデーションプラム", 1, dem = 1)
            }

            "アンデッド" -> when (col) {
                0 -> if (d6 <= 2) u("mon_アンデッド_lv1_スケルトン", 2) else if (d6 <= 4) u("mon_アンデッド_lv2_ゾンビ", 1) else u("mon_アンデッド_lv1_スケルトン", 1, dem = 1)
                1 -> if (d6 <= 2) u("mon_アンデッド_lv2_ゾンビ", 2) else if (d6 <= 4) u("mon_アンデッド_lv3_ドライコープス", 1) else u("mon_アンデッド_lv1_スケルトン", 1, dem = 2)
                2 -> if (d6 <= 2) u("mon_アンデッド_lv3_ドライコープス", 2) else if (d6 <= 4) u("mon_アンデッド_lv2_ゾンビ", 2, dem = 1) else u("mon_アンデッド_lv4_ボーンハウンド", 1)
                3 -> if (d6 <= 2) u("mon_アンデッド_lv4_ボーンハウンド", 1) else if (d6 <= 4) u("mon_アンデッド_lv3_ドライコープス", 2, dem = 1) else u("mon_アンデッド_lv5_ファントム", 1)
                4 -> if (d6 <= 2) u("mon_アンデッド_lv5_ファントム", 1, dem = 1) else if (d6 <= 4) u("mon_アンデッド_lv6_スケルトンヘビーアーチャー", 1) else u("mon_アンデッド_lv4_ボーンハウンド", 2, dem = 1)
                else -> if (d6 <= 2) u("mon_アンデッド_lv5_ファントム", 2, dem = 1) else if (d6 <= 4) u("mon_アンデッド_lv6_スケルトンヘビーアーチャー", 1, dem = 1) else u("mon_アンデッド_lv7_デュラハン", 1)
            }

            "魔法生物" -> when (col) {
                0 -> if (d6 <= 2) u("mon_魔法生物_lv1_ガスト", 2) else if (d6 <= 4) u("mon_魔法生物_lv2_チープストーン", 1) else u("mon_魔法生物_lv1_ガスト", 1)
                1 -> if (d6 <= 2) u("mon_魔法生物_lv2_チープストーン", 2) else if (d6 <= 4) u("mon_魔法生物_lv3_ドアイミテイター", 1) else u("mon_魔法生物_lv3_ガーゴイル", 1)
                2 -> if (d6 <= 2) u("mon_魔法生物_lv3_ガーゴイル", 2) else if (d6 <= 4) u("mon_魔法生物_lv4_ガストナイト", 1) else u("mon_魔法生物_lv3_ドアイミテイター", 1, dem = 1)
                3 -> if (d6 <= 2) u("mon_魔法生物_lv4_ガストナイト", 2) else if (d6 <= 4) u("mon_魔法生物_lv4_ガストナイト", 1, dem = 1) else u("mon_魔法生物_lv5_ホムンクルス", 1)
                4 -> if (d6 <= 2) u("mon_魔法生物_lv4_ガストナイト", 2, dem = 1) else if (d6 <= 4) u("mon_魔法生物_lv5_ホムンクルス", 1, dem = 1) else u("mon_魔法生物_lv6_シャドウレイバー", 1)
                else -> if (d6 <= 2) u("mon_魔法生物_lv6_シャドウレイバー", 1, dem = 1) else if (d6 <= 4) u("mon_魔法生物_lv5_ホムンクルス", 1, dem = 2) else u("mon_魔法生物_lv6_シャドウレイバー", 2)
            }

            "魔動機" -> when (col) {
                0 -> if (d6 <= 4) u("mon_魔動機_lv2_ドルン", 1) else u("mon_魔動機_lv2_ドルン", 2)
                1 -> if (d6 <= 2) u("mon_魔動機_lv2_ドルン", 2) else if (d6 <= 4) u("mon_魔動機_lv3_ザーレィ", 1) else u("mon_魔動機_lv2_ドルン", 1, dem = 1)
                2 -> if (d6 <= 2) u("mon_魔動機_lv3_ザーレィ", 2) else if (d6 <= 4) u("mon_魔動機_lv4_ブルドルン", 1) else u("mon_魔動機_lv3_ザーレィ", 1, dem = 1)
                3 -> if (d6 <= 2) u("mon_魔動機_lv4_ブルドルン", 1, dem = 1) else if (d6 <= 4) u("mon_魔動機_lv5_シャザーレィ", 1) else u("mon_魔動機_lv4_ブルドルン", 2)
                4 -> if (d6 <= 2) u("mon_魔動機_lv5_シャザーレィ", 1, dem = 1) else if (d6 <= 4) u("mon_魔動機_lv4_ブルドルン", 2, dem = 1) else u("mon_魔動機_lv4_ブルドルン", 1, dem = 2)
                else -> if (d6 <= 2) u("mon_魔動機_lv5_シャザーレィ", 1, dem = 2) else if (d6 <= 4) u("mon_魔動機_lv4_ブルドルン", 2, dem = 2) else u("mon_魔動機_lv5_シャザーレィ", 2)
            }

            "幻獣" -> when (col) {
                0 -> u("mon_幻獣_lv2_アクリス", 1)
                1 -> if (d6 <= 2) u("mon_幻獣_lv2_アクリス", 2) else if (d6 <= 4) u("mon_幻獣_lv3_ディーラ", 1) else u("mon_幻獣_lv2_アクリス", 1, dem = 1)
                2 -> if (d6 <= 2) u("mon_幻獣_lv3_ディーラ", 2) else if (d6 <= 4) u("mon_幻獣_lv2_アクリス", 1, dem = 2) else u("mon_幻獣_lv4_ヘルハウンド", 1)
                3 -> if (d6 <= 2) u("mon_幻獣_lv4_ヘルハウンド", 2) else if (d6 <= 4) u("mon_幻獣_lv5_ラタトゥスク", 1) else u("mon_幻獣_lv5_サンダーバード", 1)
                4 -> if (d6 <= 2) u("mon_幻獣_lv5_ラタトゥスク", 2) else if (d6 <= 4) u("mon_幻獣_lv5_ラタトゥスク", 1, dem = 1) else u("mon_幻獣_lv5_サンダーバード", 1, dem = 1)
                else -> if (d6 <= 2) u("mon_幻獣_lv5_サンダーバード", 2) else if (d6 <= 4) u("mon_幻獣_lv5_ラタトゥスク", 1, dem = 2) else u("mon_幻獣_lv7_グリフォン", 1)
            }

            "魔神" -> when (col) {
                0 -> if (d6 <= 2) u("mon_魔神_lv1_コンフューザー", 2) else u("mon_魔神_lv1_コンフューザー", 1, dem = 1)
                1 -> if (d6 <= 2) u("mon_魔神_lv1_コンフューザー", 2, dem = 1) else if (d6 <= 4) u("mon_魔神_lv1_コンフューザー", 1, dem = 2) else u("mon_魔神_lv3_エルビレア", 1)
                2 -> if (d6 <= 2) u("mon_魔神_lv3_エルビレア", 2) else if (d6 <= 4) u("mon_魔神_lv4_アザービースト", 1) else u("mon_魔神_lv3_エルビレア", 1, dem = 1)
                3 -> if (d6 <= 2) u("mon_魔神_lv3_エルビレア", 1, dem = 2) else if (d6 <= 4) u("mon_魔神_lv4_アザービースト", 1, dem = 1) else u("mon_魔神_lv5_ナズラック", 1)
                4 -> if (d6 <= 2) u("mon_魔神_lv5_ナズラック", 1, dem = 1) else if (d6 <= 4) u("mon_魔神_lv4_アザービースト", 1, dem = 2) else u("mon_魔神_lv6_ゼヌン", 1)
                else -> if (d6 <= 2) u("mon_魔神_lv5_ナズラック", 1, dem = 2) else if (d6 <= 4) u("mon_魔神_lv4_アザービースト", 2, dem = 2) else u("mon_魔神_lv6_ゼヌン", 1, dem = 1)
            }

            else -> when (col) { // "人族"
                0 -> u("mon_人族_lv2_匪賊の雑兵", 1)
                1 -> if (d6 <= 2) u("mon_人族_lv2_匪賊の雑兵", 2) else if (d6 <= 4) u("mon_人族_lv3_機転の利く軽戦士", 1) else u("mon_人族_lv2_匪賊の雑兵", 1, dem = 1)
                2 -> if (d6 <= 2) u("mon_人族_lv3_機転の利く軽戦士", 2) else if (d6 <= 4) u("mon_人族_lv2_匪賊の雑兵", 2, dem = 1) else u("mon_人族_lv4_発展途上の魔法戦士", 1)
                3 -> if (d6 <= 2) u("mon_人族_lv4_発展途上の魔法戦士", 2) else if (d6 <= 4) u("mon_人族_lv3_機転の利く軽戦士", 2, dem = 1) else u("mon_人族_lv5_腕利きの傭兵", 1)
                4 -> if (d6 <= 2) u("mon_人族_lv4_発展途上の魔法戦士", 2, dem = 1) else if (d6 <= 4) u("mon_人族_lv5_腕利きの傭兵", 1, dem = 1) else u("mon_人族_lv5_腕利きの傭兵", 2)
                else -> if (d6 <= 2) u("mon_人族_lv4_発展途上の魔法戦士", 2, dem = 2) else if (d6 <= 4) u("mon_人族_lv5_腕利きの傭兵", 1, dem = 2) else u("mon_人族_lv5_腕利きの傭兵", 2, dem = 1)
            }
        }
    }

    // 魔神化能力表（全18種 PDF p.119-121）
    data class DemonizationAbility(
        val code: String,
        val name: String,
        val influencePoints: Int,
        val summary: String,
        val sheetAtModTag: String = ""
    )

    val DEMONIZATION_ABILITIES: List<DemonizationAbility> = listOf(
        DemonizationAbility("1-2/1", "腕が生える", 1, "黒い影の第三の腕が生じ、1H用法の限定主動作が1回増加する。"),
        DemonizationAbility("1-2/2", "狂気の肉体", 1, "筋肉が肥大化し、器用度・敏捷度・筋力が+2上昇する。", "@器用+2 @敏捷+2 @筋力+2"),
        DemonizationAbility("1-2/3", "強靭な皮膚", 1, "皮膚が浅黒く金属化し、あらゆる物理・魔法クリティカルを無効化する。"),
        DemonizationAbility("1-2/4", "生気の吸収", 1, "1日1回、物理攻撃で与えた適用ダメージ分だけ自身のHPを回復する。"),
        DemonizationAbility("1-2/5", "毒を宿す", 1, "乱戦内でダメージを受けた際、攻撃者に1d点の毒属性魔法ダメージで反撃する。"),
        DemonizationAbility("1-2/6", "這いずる触手", 1, "攻撃命中時にMP3消費で追加2点の呪い属性確定ダメージを与える。", "@追加D+1"),
        DemonizationAbility("3-4/1", "羽根が生える", 2, "高さ5mまでの飛行が可能になり、近接攻撃の命中力・回避力+1。", "@命中+1 @回避+1"),
        DemonizationAbility("3-4/2", "武器の肥大化", 1, "手にした武器が巨大化し同時攻撃化（複数攻撃時は命中+1/追加D+2、隠密-2）。"),
        DemonizationAbility("3-4/3", "魔神の影", 2, "乱戦からの離脱宣言不要で通常移動離脱でき、逃亡判定+2。"),
        DemonizationAbility("3-4/4", "魔神の再生", 2, "手番終了時にHPが最大値の半分まで毎ラウンド冒険者Lv点自動再生する。"),
        DemonizationAbility("3-4/5", "魔神の囁き", 1, "1日2回（MP5）、知力/精神力基準の行為判定で出目確認後に達成値+2。"),
        DemonizationAbility("3-4/6", "魂の吸収", 1, "主動作で射程10mの1体に2d+Lv点の精神効果ダメージを与え同値MPを吸収する。"),
        DemonizationAbility("5-6/1", "炎の噴出", 1, "主動作で射程10mの1体に2d+Lv点の炎属性魔法ダメージ（生命抵抗/半減）。"),
        DemonizationAbility("5-6/2", "魔神の召喚", 2, "1日1回（MP20）、自身のLvを脅威度として魔神1体を18R召喚し使役する。"),
        DemonizationAbility("5-6/3", "瘴気の領域", 1, "1R1回（補助・MP5）、半径5mの敵の回避力を1Rの間-2する。"),
        DemonizationAbility("5-6/4", "魔神の咆哮", 1, "補助動作（MP5）で乱戦内の味方全員に1Rの間「命中+1・物理打撃+2」を付与。"),
        DemonizationAbility("5-6/5", "魔神の眼", 1, "1R1回（補助・射程10m）、精神抵抗に失敗した敵1体の宣言特技と補助動作を封じる。"),
        DemonizationAbility("5-6/6", "魔神の指先", 1, "1R1回（補助・MP半分Lv）、射程10mの1体に必中でLv点の呪い魔法ダメージ。")
    )

    private val BODY_PARTS = listOf(
        "頭頂部", "顔", "首", "右肩", "左肩", "胸",
        "背中", "腹", "右脇", "左脇", "右腕", "左腕",
        "腰", "臀部", "右太もも", "左太もも", "右足の甲", "左足の甲"
    )

    fun rollDemonization(existingNames: Set<String> = emptySet()): Pair<DemonizationAbility, String> {
        val pool = DEMONIZATION_ABILITIES.filter { it.name !in existingNames }.ifEmpty { DEMONIZATION_ABILITIES }
        return pool.random() to BODY_PARTS.random()
    }

    // 獲得物決定表（PDF p.116）
    data class RolledLootItem(
        val name: String,
        val rankJa: String,
        val traitJa: String,
        val shapeCategory: String,
        val sellPrice: Int,
        val honorPointsIfDonated: Int,
        val isHealingTrait: Boolean
    )

    fun rollStandardLoot(valueBonus: Int = 0): RolledLootItem {
        val traitRoll = Random.nextInt(1, 7)
        val extraRank = if (traitRoll == 6) 1 else 0
        val valRoll = (Random.nextInt(1, 7) + valueBonus + extraRank).coerceAtLeast(1)
        val (rankJa, mult, honorPts) = when {
            valRoll <= 3 -> Triple("劣化品", 20, 3)
            valRoll <= 5 -> Triple("普及品", 100, 6)
            valRoll == 6 -> Triple("高級品", 200, 9)
            valRoll == 7 -> Triple("珍品", 500, 12)
            else -> Triple("名品", 1000, 15)
        }
        val traitJa = when (traitRoll) {
            1 -> "薄汚れた"
            2 -> "醜い"
            3 -> "呪いの"
            4 -> "癒やしの"
            5 -> "栄光の"
            else -> "優美な"
        }
        val shapes = listOf(
            "宝石" to listOf("紅玉のブローチ", "翠玉の指輪", "琥珀の首飾り", "蒼玉の耳飾り"),
            "芸術品" to listOf("銀細工の彫刻", "古王国の絵画", "磁器の香炉", "象牙の竪琴"),
            "装飾品" to listOf("金線細工の指輪", "月銀の耳飾り", "黒曜の首飾り", "羽根飾りの仮面"),
            "道具" to listOf("魔動懐中時計", "真鍮の羅針盤", "銀の食器揃い", "刺繍のハンカチ"),
            "衣類" to listOf("ビロードの外套", "絹の礼装ドレス", "革の長手袋", "金糸のショール"),
            "書物" to listOf("古代詩集", "魔動機文明辞典", "彩色画集", "航海日誌")
        )
        val (cat, names) = shapes.random()
        val dice2d = Random.nextInt(1, 7) + Random.nextInt(1, 7)
        var price = dice2d * mult
        if (traitRoll == 1) price /= 2
        if (cat == "宝石" && Random.nextBoolean()) price *= 2

        return RolledLootItem(
            name = "${traitJa}${names.random()}（${rankJa}）",
            rankJa = rankJa,
            traitJa = traitJa,
            shapeCategory = cat,
            sellPrice = price,
            honorPointsIfDonated = if (traitRoll == 5) honorPts else 0,
            isHealingTrait = traitRoll == 4
        )
    }

    data class SpecialLootEntry(
        val itemId: String,
        val name: String,
        val kind: String,
        val subCat: String,
        val price: Int
    )

    fun rollSpecialLoot(): SpecialLootEntry {
        val sum = Random.nextInt(1, 7) + Random.nextInt(1, 7)
        return when (sum) {
            2 -> {
                val mp = Random.nextInt(1, 7) + Random.nextInt(1, 7) + 3
                SpecialLootEntry("itm_magic_crystal_$mp", "魔晶石（${mp}点）", "skill_item", "魔晶石", mp * 200)
            }
            3, 4 -> SpecialLootEntry("vc_mithril_underarmor", "ミスリルの鎧下", "accessory", "他", 7500)
            5, 6 -> SpecialLootEntry("vc_vice_mask", "ヴァイスマスク", "accessory", "顔", 20000)
            7 -> SpecialLootEntry("vc_demon_serum", "魔神化血清", "potion", "薬品", 1200)
            8, 9 -> SpecialLootEntry("vc_antidote_ring", "アンチドーテリング", "accessory", "手", 3000)
            10, 11 -> SpecialLootEntry("vc_quick_ring", "クイックリング", "accessory", "手", 5000)
            else -> SpecialLootEntry("vc_return_lamp", "帰還のランプ", "gear", "冒険道具", 2000)
        }
    }

    // 呪い決定表（全18種 d66 PDF p.122）
    val CURSE_LIST: List<String> = listOf(
        "睡眠障害（1日に3時間しか眠れない）",
        "寝付きが悪い（寝付くのに余分に1時間かかる）",
        "時間泥棒（10分の行動に20分かかる）",
        "穢れに弱い（穢れを持つ敵からの被ダメージ+2）",
        "怒れる魂（常時ファナティシズム状態・物理与ダメ-2）",
        "穢れ（穢れが一時的に+1上昇）",
        "お茶好き（お茶を飲める機会を逃せない）",
        "炎愛好家（火をつけたがる）",
        "快楽への誘惑に弱い",
        "エセ詩人（会話に時間がかかる）",
        "もったいない（発見したものをすべて拾う）",
        "泣き虫（悲しい話を聞くと1時間涙が止まらない）",
        "髪型が気になる（頭装飾品装備時に行動判定-1）",
        "顔を見せるのが恥ずかしい（顔装飾品なしだと行動判定-1）",
        "大物を呼び寄せる（次の遭遇の脅威度+1.0）",
        "不幸（貫通巻き込みダイス-1）",
        "浪費呪い（1時間に1G失わないと行動判定-1）",
        "風呂好き（入浴の機会を逃さない）"
    )

    fun rollCurse(): String = CURSE_LIST.random()
}
