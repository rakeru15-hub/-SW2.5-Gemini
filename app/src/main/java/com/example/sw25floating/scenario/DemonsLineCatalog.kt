package com.example.sw25floating.scenario

import android.content.Context
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.FellowActionRow
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository

/**
 * 『デモンズライン ―追憶の守人―』（DL）公式データカタログ
 * - 6つの冒険の目的（DL p.22〜23）
 * - 5人の「追憶の守人」フェロー（アレクサンドラ・カティア・ザイ・タウトゥミ・ナナリィ）の[AL]連動成長＆遺品解放拡張行動（DL p.110〜114）
 * - 守人の遺品 全20種マスタ（DL p.19, 104〜106, 127）
 * - コルガナ北西部 8都市（A〜H）＋8探索エリア（1〜8）統合マップ定義
 */
object DemonsLineCatalog {

    data class AdventurePurposeSpec(
        val code: Int,
        val title: String,
        val summary: String,
        val passiveBonusNote: String
    )

    val ADVENTURE_PURPOSES_6: List<AdventurePurposeSpec> = listOf(
        AdventurePurposeSpec(1, "① 帰郷（エルヤビビへの帰還）", "故郷である火山麓の温泉郷『F:エルヤビビ』へ無事に辿り着き、家族や知人の安否を確かめる。", "北西地域での情報収集・聞き込み判定+2"),
        AdventurePurposeSpec(2, "② 依頼（60日以内の鉄道4区間魔域攻略）", "鉄道ギルド支部長ヤルノの依頼を受け、60日目までに『平原・山岳・湿地・荒野』の魔域を攻略して路線を再開させる（達成報酬30,000G）。", "鉄道移動運賃割引＆達成時30,000G"),
        AdventurePurposeSpec(3, "③ 傭兵（オクスシルダ魔神殲滅作戦）", "前金契約10,000Gを受け取り、71〜77日目に要塞都市『H:オクスシルダ』で発令される魔神殲滅作戦に参戦して勝利する（追加報酬20,000G）。", "開始時契約金＋作戦勝利で20,000G"),
        AdventurePurposeSpec(4, "④ 人捜し（ヴィルマ・リオッサの救出）", "大侵蝕で行方不明となった少女ヴィルマを『6:峡湾』で捜し出し、最北の港街『G:ボスンハムン』へ送り届ける。", "救出報告で特別報酬＆名誉点+20"),
        AdventurePurposeSpec(5, "⑤ 仇討ち（“暗き底の主”の討伐）", "かつて仲間や故郷を奪った宿敵『“暗き底の主”』を『5:荒野』の中央域6【暗き底からの帰還】で討ち果たす。", "魔神の［おぞましい姿］に対する精神抵抗+4"),
        AdventurePurposeSpec(6, "⑥ 研究（守人の遺品12個以上の収集）", "ボスンハムンの学者トトルと共に5人の守人の遺品を12個以上収集する（2d×5,000G／全20種完全収集で名誉30点＆称号『守人研究の第一人者』）。", "遺品探索ヒント＆収集数に応じた高額研究費")
    )

    data class GuardianRelicSpec(
        val id: String,
        val name: String,
        val ownerKey: String, // "alexandra" | "katia" | "zai" | "tautumi" | "nanaly"
        val ownerLabel: String,
        val itemKind: String, // "accessory" | "weapon" | "shield" | "gear"
        val locationHint: String,
        val effectSummary: String
    )

    // 全20種の守人の遺品（各守人4種×5名 = 20種）
    val ALL_20_RELICS: List<GuardianRelicSpec> = listOf(
        // 1. アレクサンドラ（4種）
        GuardianRelicSpec("dl_rel_lapis_amulet", "ラピスラズリのお守り", "alexandra", "“黒狼使い”アレクサンドラ", "accessory", "導入（初期託宣）", "HP半分以下で回避/生命/精神抵抗+2＆緊急魔域脱出『奈落の扉』解放"),
        GuardianRelicSpec("dl_rel_guard_mantle", "護衛騎士のマント", "alexandra", "“黒狼使い”アレクサンドラ", "accessory", "エリア1:平原（聖堂跡）", "《かばう》被D-2＆アレクサンドラの鉄壁護衛を解放"),
        GuardianRelicSpec("dl_rel_blacksilver_whistle", "黒銀の指笛", "alexandra", "“黒狼使い”アレクサンドラ", "accessory", "エリア5:荒野（谷間の橋）", "騎獣命中+1＆黒狼との連携二連撃を解放"),
        GuardianRelicSpec("dl_wpn_myurakka", "ミュラッカ", "alexandra", "“黒狼使い”アレクサンドラ", "weapon", "都市E:リイネス（ウルシュマ）", "スピアA(k32@10+1)／MP10で貫通水・氷魔法槍撃(k30+8)を解放"),

        // 2. カティア・ロッサ（4種）
        GuardianRelicSpec("dl_rel_kujata_gem", "クジャタの宝石", "katia", "“英雄殺し”カティア", "accessory", "エリア3:山岳（ヌス鉱山）", "攻撃魔法D+1＆カティアの神聖攻撃魔法を解放"),
        GuardianRelicSpec("dl_rel_nomari_turban", "古ノマリのターバン", "katia", "“英雄殺し”カティア", "accessory", "エリア4:湿地（湿地の村）", "精神抵抗+1＆全体防護祈祷を解放"),
        GuardianRelicSpec("dl_rel_nomari_sash", "古ノマリの腰帯", "katia", "“英雄殺し”カティア", "accessory", "エリア6:峡湾（ガラス天蓋の遺跡）", "最大MP+5＆拡大【キュア・ハート】全体治癒を解放"),
        GuardianRelicSpec("dl_wpn_polar_staff", "ポーラースタッフ", "katia", "“英雄殺し”カティア", "weapon", "都市D:トゥルヒダール（ハルーラ神殿）", "スタッフA(防護+1)／対魔神弱点看破2倍＆全体共有を解放"),

        // 3. ザイ（4種）
        GuardianRelicSpec("dl_rel_magitech_belt", "マギテックベルト", "zai", "“凶弾の魔手”ザイ", "accessory", "エリア1:平原（廃線跡）", "マギスフィア小内蔵＆弾丸12発収納／高速装填射撃を解放"),
        GuardianRelicSpec("dl_rel_blessed_bouquet", "祝福のブーケ", "zai", "“凶弾の魔手”ザイ", "accessory", "エリア8:凍原（コロッサスの墓場）", "1日1回射撃命中+2＆必中級精密射撃を解放"),
        GuardianRelicSpec("dl_rel_avenger_mask", "復讐者の仮面", "zai", "“凶弾の魔手”ザイ", "accessory", "エリア5:荒野（邪教団遺跡）", "対魔神D+1＆クリティカル・バレット狙撃を解放"),
        GuardianRelicSpec("dl_wpn_ikuis_skarmos", "イクイススカーモス", "zai", "“凶弾の魔手”ザイ", "weapon", "エリア8:凍原（中央域9【失われた結婚式】）", "ガンA(装填3/射程40m)／MP3連続《狙撃》超火力を解放"),

        // 4. タウトゥミ（4種）
        GuardianRelicSpec("dl_rel_family_locket", "家族写真のロケット", "tautumi", "“鉄機無双”タウトゥミ", "accessory", "エリア4:湿地（棄てられた集落）", "生死判定+2・精神効果抵抗+1＆不屈連撃を解放"),
        GuardianRelicSpec("dl_rel_air_shoes", "エアシューズ", "tautumi", "“鉄機無双”タウトゥミ", "accessory", "エリア6:峡湾（物見櫓）", "逃走判定+2＆高速撹乱牽制を解放"),
        GuardianRelicSpec("dl_wpn_ukonyrkki", "ウコニュルッキ", "tautumi", "“鉄機無双”タウトゥミ", "weapon", "エリア3:山岳（ドーム遺跡4223）", "格闘A(k13@10+1)／雷属性魔法拳連打を解放"),
        GuardianRelicSpec("dl_rel_tyutal_coffin", "テュータルの棺", "tautumi", "“鉄機無双”タウトゥミ", "gear", "都市F:エルヤビビ（レウラの館）", "ツィオネイの古代魔動機核／奥義・雷轟機砕拳を解放"),

        // 5. ナナリィ（4種）
        GuardianRelicSpec("dl_rel_fairy_glass", "フェアリーグラス", "nanaly", "“奪命の妾姫”ナナリィ", "accessory", "エリア2:森林（風と水の塔）", "不可視妖精視認・妖精語聴取＆妖精魔法支援を解放"),
        GuardianRelicSpec("dl_rel_jasmine_harp", "ジャスミンの竪琴", "nanaly", "“奪命の妾姫”ナナリィ", "accessory", "エリア2:森林（皇国の聖域）", "演奏判定+1＆呪歌【モラル】・癒やしの終律を解放"),
        GuardianRelicSpec("dl_rel_angraecum_ring", "アングレカムの指輪", "nanaly", "“奪命の妾姫”ナナリィ", "accessory", "エリア7:雪森（古戦場）", "妖精魔法魔力+1＆高位妖精攻撃魔法を解放"),
        GuardianRelicSpec("dl_arm_sacred_tree_shield", "大聖樹の盾", "nanaly", "“奪命の妾姫”ナナリィ", "shield", "エリア7:雪森（中央域8【雪に埋もれた祈り】）", "盾A(回避+1/防護+1/宝石ケース)／4属性被D軽減結界を解放")
    )

    // =========================================================================
    // 5人の「追憶の守人」フェロー生成（パーティ平均Lv[AL]＆収集済み遺品連動！）
    // =========================================================================
    fun buildAlexandra(al: Int = 5, relics: Set<String> = setOf("dl_rel_lapis_amulet")): FellowProfile {
        val lv = al.coerceIn(3, 12)
        val hasMantle = "dl_rel_guard_mantle" in relics
        val hasWhistle = "dl_rel_blacksilver_whistle" in relics
        val hasMyurakka = "dl_wpn_myurakka" in relics
        val relicCnt = ALL_20_RELICS.count { it.ownerKey == "alexandra" && it.id in relics }
        return FellowProfile(
            id = "dl_fellow_alexandra",
            name = "“黒狼使い”アレクサンドラ（守人フェロー）",
            level = lv,
            race = "ティエンス",
            skillsSummary = "ファイター${lv} / プリースト(イーヴ)${(lv - 1).coerceAtLeast(2)} / ライダー${lv}［遺品:${relicCnt}/4］",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『私の槍と黒狼が、あなたたちの退路と明日を切り拓く！』〈ラピスラズリのお守り〉に宿る追憶の守人（DL p.110準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption(
                        if (hasMantle) "〈護衛騎士のマント〉鉄壁《かばう》" else "《かばう》前衛護衛",
                        "「私の後ろへ！この盾は砕けません！」", "cover_ally", lv + 10
                    ),
                    FellowActionOption("神聖魔法【フィールド・プロテクション】", "「盾神イーヴの御加護を！」", "buff_party", lv + 10, buffKey = "field_protection", costNote = "MP2")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption(
                        if (hasWhistle) "黒狼連携＆長槍二連突撃" else "魔槍突撃",
                        "「駆けろ黒狼――遅れは取りません！」", "phys_melee", lv + 12, k = if (hasMyurakka) 32 else 25, crit = 10, bonusVal = lv + (if (hasWhistle) 7 else 4)
                    )
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("イーヴ神聖魔法【キュア・ハート】", "「まだ倒れる時ではありません！」", "heal_single", lv + 12, k = 30, crit = 13, bonusVal = lv + 3, resistType = "none", costNote = "MP5")
                )),
                FellowActionRow("6", 10, listOf(
                    if (hasMyurakka) {
                        FellowActionOption("遺品魔槍〈ミュラッカ〉貫通氷槍波", "「穿て〈ミュラッカ〉――凍てつく奔流よ！」", "mag_attack_area", lv + 14, k = 30, crit = 10, bonusVal = lv + 8, element = "水・氷", resistType = "mnd_half", costNote = "MP10")
                    } else {
                        FellowActionOption("渾身の騎乗槍強撃", "「一撃で貫きます！」", "phys_melee", lv + 14, k = 27, crit = 10, bonusVal = lv + 7)
                    }
                ))
            )
        )
    }

    fun buildKatia(al: Int = 5, relics: Set<String> = emptySet()): FellowProfile {
        val lv = al.coerceIn(3, 12)
        val hasGem = "dl_rel_kujata_gem" in relics
        val hasTurban = "dl_rel_nomari_turban" in relics
        val hasSash = "dl_rel_nomari_sash" in relics
        val hasPolar = "dl_wpn_polar_staff" in relics
        val relicCnt = ALL_20_RELICS.count { it.ownerKey == "katia" && it.id in relics }
        return FellowProfile(
            id = "dl_fellow_katia",
            name = "“英雄殺し”カティア・ロッサ（守人フェロー）",
            level = lv,
            race = "人間",
            skillsSummary = "プリースト(ハルーラ)${lv} / コンジャラー${(lv - 1).coerceAtLeast(2)} / セージ${lv}［遺品:${relicCnt}/4］",
            wantsReward = false,
            preferFrontline = false,
            bioNote = "『星神ハルーラよ、傷つきし者たちに導きの光を……』魔神の弱点を暴き味方を癒やす少女守人（DL p.111準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption(
                        if (hasTurban) "ノマリ秘祈祷【セイクリッド・ウェポン】" else "【フィールド・プロテクション】",
                        "「星の導きが皆さんを護ります」", "buff_party", lv + 11, buffKey = if (hasTurban) "sacred_weapon" else "field_protection", costNote = "MP3"
                    )
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption(
                        if (hasSash) "《魔法拡大》全体【キュア・ハート】" else "神聖魔法【キュア・ハート】",
                        "「どうか痛みが消えますように！」", if (hasSash) "heal_area" else "heal_single", lv + 12, k = 30, crit = 13, bonusVal = lv + 5, resistType = "none", costNote = "MP5"
                    )
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption(
                        if (hasGem) "〈クジャタの宝石〉強化【フォース】" else "神聖魔法【フォース】",
                        "「退きなさい、星の輝きよ！」", "mag_attack_single", lv + 13, k = if (hasGem) 20 else 10, crit = 10, bonusVal = lv + (if (hasGem) 7 else 4), element = "純エネルギー", resistType = "mnd_half", costNote = "MP4"
                    )
                )),
                FellowActionRow("6", 10, listOf(
                    if (hasPolar) {
                        FellowActionOption("〈ポーラースタッフ〉対魔神弱点暴露＆全体祝福", "「魔神の核が見えました――今です、皆さん！」", "buff_party", lv + 15, buffKey = "fanaticism", costNote = "MP4")
                    } else {
                        FellowActionOption("操霊魔法【ファナティシズム】援護", "「勇気を奮い起こして！」", "buff_party", lv + 14, buffKey = "fanaticism", costNote = "MP3")
                    }
                ))
            )
        )
    }

    fun buildZai(al: Int = 5, relics: Set<String> = emptySet()): FellowProfile {
        val lv = al.coerceIn(3, 12)
        val hasBelt = "dl_rel_magitech_belt" in relics
        val hasBouquet = "dl_rel_blessed_bouquet" in relics
        val hasMask = "dl_rel_avenger_mask" in relics
        val hasGun = "dl_wpn_ikuis_skarmos" in relics
        val relicCnt = ALL_20_RELICS.count { it.ownerKey == "zai" && it.id in relics }
        return FellowProfile(
            id = "dl_fellow_zai",
            name = "“凶弾の魔手”ザイ（守人フェロー）",
            level = lv,
            race = "ナイトメア",
            skillsSummary = "シューター${lv} / マギテック${lv} / セージ${(lv - 1).coerceAtLeast(2)}［遺品:${relicCnt}/4］",
            wantsReward = false,
            preferFrontline = false,
            bioNote = "『弾道は読めた。一発で眉間を撃ち抜く』長銃〈イクイススカーモス〉を操る凄腕の魔動機銃士守人（DL p.112準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption(
                        if (hasBelt) "〈マギテックベルト〉即応【ソリッド・バレット】" else "弾丸装填＆牽制射撃",
                        "「装填完了、いつでも撃てる」", "phys_ranged", lv + 11, k = 20, crit = 10, bonusVal = lv + 4, costNote = "MP1"
                    )
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption(
                        if (hasBouquet) "〈祝福のブーケ〉精密【バースト・ショット】" else "【ターゲットサイト】＋弾丸射撃",
                        "「逃げ場はないぞ」", "phys_ranged", lv + (if (hasBouquet) 14 else 12), k = 30, crit = 10, bonusVal = lv + 5, costNote = "MP3"
                    )
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption(
                        if (hasMask) "〈復讐者の仮面〉対魔神【クリティカル・バレット】" else "【クリティカル・バレット】急所撃ち",
                        "「奈落へ還れ、魔神ども……！」", "phys_ranged", lv + 13, k = 25, crit = 9, bonusVal = lv + (if (hasMask) 7 else 5), costNote = "MP2"
                    )
                )),
                FellowActionRow("6", 10, listOf(
                    if (hasGun) {
                        FellowActionOption("遺品長銃〈イクイススカーモス〉連続《狙撃》", "「これが俺の全力狙撃だ――撃ち抜く！」", "phys_ranged", lv + 16, k = 40, crit = 9, bonusVal = lv + 9, costNote = "MP3")
                    } else {
                        FellowActionOption("魔動機術【グレネード】範囲爆撃", "「吹き飛べ！」", "mag_attack_area", lv + 14, k = 30, crit = 10, bonusVal = lv + 5, element = "炎", resistType = "mnd_half", costNote = "MP6")
                    }
                ))
            )
        )
    }

    fun buildTautumi(al: Int = 5, relics: Set<String> = emptySet()): FellowProfile {
        val lv = al.coerceIn(3, 12)
        val hasLocket = "dl_rel_family_locket" in relics
        val hasShoes = "dl_rel_air_shoes" in relics
        val hasFist = "dl_wpn_ukonyrkki" in relics
        val hasCoffin = "dl_rel_tyutal_coffin" in relics
        val relicCnt = ALL_20_RELICS.count { it.ownerKey == "tautumi" && it.id in relics }
        return FellowProfile(
            id = "dl_fellow_tautumi",
            name = "“鉄機無双”タウトゥミ（守人フェロー）",
            level = lv,
            race = "リカント",
            skillsSummary = "グラップラー${lv} / スカウト${lv} / エンハンサー${(lv - 1).coerceAtLeast(2)}［遺品:${relicCnt}/4］",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『鋼鉄だろうが魔神だろうが、オレの拳でぶち抜くぜ！』雷撃手甲〈ウコニュルッキ〉で疾駆する雪豹リカントの守人（DL p.113準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption(
                        if (hasShoes) "〈エアシューズ〉高速撹乱（敵回避-2）" else "軽快な牽制蹴り",
                        "「遅ぇよ、こっちだ！」", if (hasShoes) "debuff_enemy" else "phys_melee", lv + 11, k = 15, crit = 10, bonusVal = lv + 4, resistType = if (hasShoes) "vit_neg" else "eva"
                    )
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption(
                        if (hasLocket) "不屈の《追加攻撃》正拳二連打" else "正拳＆回し蹴り連撃",
                        "「まだまだ止まらねぇぞ！」", "phys_melee", lv + 12, k = 20, crit = 10, bonusVal = lv + (if (hasLocket) 7 else 5)
                    )
                )),
                FellowActionRow("5", 9, listOf(
                    if (hasFist) {
                        FellowActionOption("遺品〈ウコニュルッキ〉雷属性魔法拳", "「雷鳴ごと叩き込む――唸れウコニュルッキ！」", "mag_attack_single", lv + 13, k = 25, crit = 10, bonusVal = lv + 7, element = "雷", resistType = "eva")
                    } else {
                        FellowActionOption("獣変貌＋渾身連撃", "「ガルルッ……砕けろ！」", "phys_melee", lv + 13, k = 22, crit = 10, bonusVal = lv + 6)
                    }
                )),
                FellowActionRow("6", 10, listOf(
                    if (hasCoffin) {
                        FellowActionOption("〈テュータルの棺〉共振・雷轟機砕拳", "「守人の誇り、この一撃に全部乗せるぜェッ！！」", "mag_attack_single", lv + 15, k = 40, crit = 9, bonusVal = lv + 10, element = "雷", resistType = "mnd_half")
                    } else {
                        FellowActionOption("鎧貫きの閃光蹴り", "「装甲ごとぶち抜く！」", "phys_melee", lv + 14, k = 28, crit = 9, bonusVal = lv + 8)
                    }
                ))
            )
        )
    }

    fun buildNanaly(al: Int = 5, relics: Set<String> = emptySet()): FellowProfile {
        val lv = al.coerceIn(3, 12)
        val hasGlass = "dl_rel_fairy_glass" in relics
        val hasHarp = "dl_rel_jasmine_harp" in relics
        val hasRing = "dl_rel_angraecum_ring" in relics
        val hasShield = "dl_arm_sacred_tree_shield" in relics
        val relicCnt = ALL_20_RELICS.count { it.ownerKey == "nanaly" && it.id in relics }
        return FellowProfile(
            id = "dl_fellow_nanaly",
            name = "“奪命の妾姫”ナナリィ（守人フェロー）",
            level = lv,
            race = "メリア",
            skillsSummary = "フェアリーテイマー${lv} / バード${lv} / レンジャー${(lv - 1).coerceAtLeast(2)}［遺品:${relicCnt}/4］",
            wantsReward = false,
            preferFrontline = false,
            bioNote = "『ジャスミンの香りと妖精たちの歌が、あなたの傷を包みますように』森の都パルアケを護ったメリアの守人（DL p.114準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption(
                        if (hasHarp) "〈ジャスミンの竪琴〉呪歌【モラル】演奏" else "妖精の風による援護",
                        "「優しい花の旋律よ、響き渡って♪」", "buff_party", lv + 11, buffKey = "morale"
                    )
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption(
                        if (hasGlass) "妖精魔法【ウィスパーヒール】全体治癒" else "妖精の癒やし露",
                        "「森の精霊たち、みんなの傷を癒やして」", "heal_area", lv + 12, fixedVal = lv * 3 + 10, resistType = "none", costNote = "MP4"
                    )
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption(
                        if (hasRing) "〈アングレカムの指輪〉高位妖精魔法【カオス・ショット】" else "妖精魔法【ファイアボルト／ウィンドカッター】",
                        "「荒ぶる精霊の光よ、魔を祓え！」", "mag_attack_single", lv + (if (hasRing) 14 else 12), k = if (hasRing) 30 else 20, crit = 10, bonusVal = lv + (if (hasRing) 7 else 4), element = "純エネルギー", resistType = "mnd_half", costNote = "MP6"
                    )
                )),
                FellowActionRow("6", 10, listOf(
                    if (hasShield) {
                        FellowActionOption("遺品〈大聖樹の盾〉四属性守護結界＆全体鼓舞", "「大聖樹の枝葉よ、あらゆる災厄の炎と氷を防ぎなさい！」", "buff_party", lv + 15, buffKey = "field_protection", costNote = "MP5")
                    } else {
                        FellowActionOption("終律【春の強風】範囲攻撃", "「吹き荒れなさい、春嵐の調べ！」", "mag_attack_area", lv + 14, k = 25, crit = 10, bonusVal = lv + 5, element = "風", resistType = "mnd_half")
                    }
                ))
            )
        )
    }

    fun allDefaultGuardianFellows(targetLv: Int = 5): List<FellowProfile> {
        val allRelicSet = ALL_20_RELICS.map { it.id }.toSet()
        return listOf(
            buildAlexandra(targetLv, allRelicSet),
            buildKatia(targetLv, allRelicSet),
            buildZai(targetLv, allRelicSet),
            buildTautumi(targetLv, allRelicSet),
            buildNanaly(targetLv, allRelicSet)
        )
    }

    fun recruitGuardianFellow(context: Context, guardianKey: String, al: Int, unlockedRelics: Set<String>): FellowProfile {
        val profile = when (guardianKey) {
            "katia" -> buildKatia(al, unlockedRelics)
            "zai" -> buildZai(al, unlockedRelics)
            "tautumi" -> buildTautumi(al, unlockedRelics)
            "nanaly" -> buildNanaly(al, unlockedRelics)
            else -> buildAlexandra(al, unlockedRelics)
        }
        FellowRepository.upsert(context, profile)
        return profile
    }

    // =========================================================================
    // コルガナ地方北西部 8都市（A〜H）＋8探索エリア（1〜8）マップ
    // =========================================================================
    val DEMONS_LINE_MAP_SPEC = DungeonFloorSpec(
        floorId = "dl_northwest_kolgana",
        title = "デモンズライン：コルガナ北西部8都市＆8探索エリア路線図",
        rooms = listOf(
            // 8都市 (DLA〜DLH)
            DungeonRoomNode("DLA", "都市A", "クルツホルム（開始拠点・鉄道ギルド）", 200, 860, "🚂"),
            DungeonRoomNode("DLB", "都市B", "イーサミエ（港湾都市・到達★2）", 120, 560, "⚓"),
            DungeonRoomNode("DLC", "都市C", "パルアケ（ジャスミンの森都・到達★2）", 480, 820, "🌳"),
            DungeonRoomNode("DLD", "都市D", "トゥルヒダール（鍛冶鉱都・到達★5）", 760, 620, "🔨"),
            DungeonRoomNode("DLE", "都市E", "リイネス（鉄道中継都市・到達★3）", 480, 560, "🚉"),
            DungeonRoomNode("DLF", "都市F", "エルヤビビ（火山温泉郷・到達★5）", 900, 460, "♨"),
            DungeonRoomNode("DLG", "都市G", "ボスンハムン（最北港街・到達★3）", 180, 160, "⛵"),
            DungeonRoomNode("DLH", "都市H", "オクスシルダ（“奈落の壁”要塞・到達★3）", 620, 140, "🏰"),

            // 8探索エリア (DL1〜DL8)
            DungeonRoomNode("DL1", "エリア1", "平原（主:ペトロヴァイパー / 中央域2）", 330, 700, "🌾", environment = "自然"),
            DungeonRoomNode("DL2", "エリア2", "森林（主:スカーレットスタンプ / 中央域3）", 340, 860, "🌲", environment = "自然"),
            DungeonRoomNode("DL3", "エリア3", "山岳（主:アラクルーデルハンター / 中央域4）", 630, 680, "⛰", environment = "自然"),
            DungeonRoomNode("DL4", "エリア4", "湿地（主:グリーンセメタリー / 中央域5）", 300, 520, "🌫", environment = "自然"),
            DungeonRoomNode("DL5", "エリア5", "荒野（主:キマイラ / 中央域6“暗き底の主”）", 630, 480, "🏜", environment = "自然"),
            DungeonRoomNode("DL6", "エリア6", "峡湾（主:ラグナカング / 白竜・ヴィルマ）", 260, 320, "❄", environment = "自然"),
            DungeonRoomNode("DL7", "エリア7", "雪森（主:レッドヘルム / 妖精の門）", 540, 320, "🌨", environment = "自然"),
            DungeonRoomNode("DL8", "エリア8", "凍原（主:コロッサス / 氷結砦・妖精姫）", 420, 170, "🧊", environment = "自然")
        ),
        edges = listOf(
            DungeonDoorEdge("dl_a_1", "DLA", "DL1", "北東幹線"),
            DungeonDoorEdge("dl_a_2", "DLA", "DL2", "東森路"),
            DungeonDoorEdge("dl_2_c", "DL2", "DLC", "森都進入"),
            DungeonDoorEdge("dl_1_e", "DL1", "DLE", "平原鉄道"),
            DungeonDoorEdge("dl_a_4", "DLA", "DL4", "西岸路"),
            DungeonDoorEdge("dl_b_4", "DLB", "DL4", "港街道"),
            DungeonDoorEdge("dl_4_e", "DL4", "DLE", "湿地軌道"),
            DungeonDoorEdge("dl_c_3", "DLC", "DL3", "山岳登山"),
            DungeonDoorEdge("dl_e_3", "DLE", "DL3", "鉱山線"),
            DungeonDoorEdge("dl_3_d", "DL3", "DLD", "鉱都到着"),
            DungeonDoorEdge("dl_e_5", "DLE", "DL5", "荒野幹線"),
            DungeonDoorEdge("dl_5_d", "DL5", "DLD", "東荒野路"),
            DungeonDoorEdge("dl_d_f", "DLD", "DLF", "ロープウェイ"),
            DungeonDoorEdge("dl_b_6", "DLB", "DL6", "北沿岸路"),
            DungeonDoorEdge("dl_6_g", "DL6", "DLG", "峡湾港路"),
            DungeonDoorEdge("dl_e_7", "DLE", "DL7", "北方軌道"),
            DungeonDoorEdge("dl_5_7", "DL5", "DL7", "北上路"),
            DungeonDoorEdge("dl_7_h", "DL7", "DLH", "要塞街道"),
            DungeonDoorEdge("dl_g_8", "DLG", "DL8", "凍原西路"),
            DungeonDoorEdge("dl_7_8", "DL7", "DL8", "凍原南路"),
            DungeonDoorEdge("dl_8_h", "DL8", "DLH", "要塞西門")
        )
    )
}
