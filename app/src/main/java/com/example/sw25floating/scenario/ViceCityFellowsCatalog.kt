package com.example.sw25floating.scenario

import android.content.Context
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.FellowActionRow
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository

/**
 * 『ヴァイスシティ ―悪徳の贄―』p.106〜110 公式フェロー全10名カタログ
 * - オリジナルフェロー2名（タスク・ネイル：〈黄金の盾〉でいつでも同行・PC平均Lvに合わせて自動成長！）
 * - イベントフェロー8名（カリン・“奈落憑き”ヨウレルヘ・ユーニ・メアリー・“千年の”チェザーリ・リアーネ・ベン・アリシア）
 */
object ViceCityFellowsCatalog {

    fun buildTask(targetLv: Int = 2): FellowProfile {
        val lv = targetLv.coerceIn(2, 8)
        val defVal = if (lv >= 6) 9 else if (lv >= 3) 6 else 5
        val magRed = if (lv >= 6) 7 else if (lv >= 3) 6 else 5
        return FellowProfile(
            id = "vc_fellow_task",
            name = "タスク（ヴァイスシティ守護戦士フェロー）",
            level = lv,
            race = "人間",
            skillsSummary = "ファイター$lv / スカウト${(lv - 1).coerceAtLeast(1)}（報酬要求あり）",
            wantsReward = true,
            preferFrontline = true,
            bioNote = "『キミのことはボクが守るよ。ここで生き抜こう』〈黄金の盾〉で出会える16歳の少年剣士オリジナルフェロー（VC p.106準拠・PC平均Lv連動成長）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("《かばうⅠ》（防護$defVal/魔D-${magRed}）", "「キミはボクが守る！」", "cover_ally", lv + 10, costNote = "なし")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("〈バスタードソード〉片手斬り", "「こいつさえいなくなれば……！」", "phys_melee", lv + 11, k = 20, crit = 10, bonusVal = lv + 3)
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("〈バスタードソード〉強斬り", "「攻撃は最大の防御だ！」", "phys_melee", lv + 12, k = 20, crit = 10, bonusVal = lv + 3)
                )),
                FellowActionRow("6", 10, listOf(
                    if (lv >= 4) {
                        FellowActionOption("《全力攻撃Ⅰ》両手強撃", "「ここから、いなくなれぇ！」", "phys_melee", lv + 13, k = 30, crit = 10, bonusVal = lv + 7, costNote = "次R休み")
                    } else {
                        FellowActionOption("スカウト運動判定／前衛援護", "「これなら追いつけないはずだ！」", "cover_ally", lv + 12)
                    }
                ))
            )
        )
    }

    fun buildNail(targetLv: Int = 2): FellowProfile {
        val lv = targetLv.coerceIn(2, 8)
        val healK = if (lv >= 5) 30 else 10
        val healTitle = if (lv >= 5) "拡大【キュア・ハート】" else "拡大【キュア・ウーンズ】"
        return FellowProfile(
            id = "vc_fellow_nail",
            name = "ネイル（ヴァイスシティ神官フェロー）",
            level = lv,
            race = "人間",
            skillsSummary = "プリースト(ライフォス)$lv / セージ${(lv - 1).coerceAtLeast(1)}（報酬要求あり）",
            wantsReward = true,
            preferFrontline = false,
            bioNote = "『放っておけないから、ついてきちゃった』〈黄金の盾〉で出会える16歳の少女神官オリジナルフェロー（VC p.107準拠・PC平均Lv連動成長）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption(healTitle, "「これで、痛くないよね？」", "heal_area", lv + 10, k = healK, crit = 13, bonusVal = lv + 3, resistType = "none", costNote = "MP3")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("【フィールド・プロテクション】", "「始祖神のお導きです」", "buff_party", lv + 11, buffKey = "field_protection", costNote = "MP2"),
                    if (lv >= 3) FellowActionOption("拡大【フォース】衝撃波", "「吹っ飛んじゃえ！」", "mag_attack_area", lv + 11, k = 10, crit = 10, bonusVal = lv + 3, resistType = "mnd_half", costNote = "MP4")
                    else FellowActionOption("単体【キュア・ウーンズ】", "「すぐ手当てします！」", "heal_single", lv + 11, k = 10, crit = 13, bonusVal = lv + 3, resistType = "none", costNote = "MP3")
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption(healTitle, "「はい、待望の回復ですよ〜」", "heal_area", lv + 12, k = healK, crit = 13, bonusVal = lv + 3, resistType = "none", costNote = "MP3")
                )),
                FellowActionRow("6", 10, listOf(
                    if (lv >= 6) FellowActionOption("拡大【セイクリッド・ウェポン】", "「始祖神のご加護を！」", "buff_party", lv + 13, buffKey = "sacred_weapon", costNote = "MP2")
                    else FellowActionOption("セージ知識判定／祝福祈祷", "「あぁ、思い出しましたよ！」", "buff_party", lv + 13, buffKey = "protection", costNote = "なし")
                ))
            )
        )
    }

    val EVENT_FELLOWS: List<FellowProfile> = listOf(
        FellowProfile(
            id = "vc_fellow_karin",
            name = "カリン（導入1ヒロイン・密偵フェンサー）",
            level = 5,
            race = "人間",
            skillsSummary = "フェンサー5 / スカウト5（報酬不要）",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『新しいご主人様？次は誰を殺せばいいの？』導入1の幼なじみにしてチェザーリの密偵（VC p.108準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("スカウト観察（達成15）／牽制", "「待って。気になるわ」", "phys_melee", 15, k = 15, crit = 9, bonusVal = 8)
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("〈フリッサ〉高速斬突", "「うるさいわ」", "phys_melee", 16, k = 15, crit = 9, bonusVal = 8)
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("スカウト運動（達成16）／斬撃", "「まずは先手」", "phys_melee", 16, k = 15, crit = 9, bonusVal = 8)
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("《必殺攻撃Ⅰ》フリッサ急所突き", "「いい子。伏せ」", "phys_melee", 18, k = 15, crit = 8, bonusVal = 10, costNote = "次R休み")
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_yourelhe",
            name = "“奈落憑き”ヨウレルヘ（魔域研究家フェロー）",
            level = 6,
            race = "エルフ",
            skillsSummary = "マギテック6 / シューター5（報酬不要）",
            wantsReward = false,
            preferFrontline = false,
            bioNote = "『“奈落の魔域”を研究しているんだ。手伝ってもらえるかな？』〈テンペスト〉を操る魔動機銃士（VC p.108準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("〈テンペスト〉弾丸装填＆援護射", "「あ……ごめん。弾切れ」", "phys_ranged", 17, k = 20, crit = 10, bonusVal = 8, costNote = "装填")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("〈テンペスト〉【バースト・ショット】", "「当たってくれるといいんだけどな」", "phys_ranged", 19, k = 30, crit = 10, bonusVal = 8, costNote = "MP3")
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("魔動機術【グレネード】範囲爆撃", "「危ないので気をつけてくださいね」", "mag_attack_area", 17, k = 30, crit = 10, bonusVal = 8, element = "炎", resistType = "mnd_half", costNote = "MP6")
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("精密【バースト・ショット】狙撃", "「計算が正しければ当たる……はずなんだけど」", "phys_ranged", 21, k = 30, crit = 10, bonusVal = 8, costNote = "MP3")
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_yuni",
            name = "ユーニ（“深雪の”ユイニー・黒剣騎士団長）",
            level = 6,
            race = "エルフ",
            skillsSummary = "ファイター6 / プリースト(イーヴ)5［魔神化2段階］",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『神の栄光は我らと共に』街を微行視察する黒剣騎士団長ユイニー（VC p.109準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("拡大【キュア・ハート】全体治癒", "「神よ、汝が僕に救いの手を」", "heal_area", 15, k = 30, crit = 13, bonusVal = 9, resistType = "none", costNote = "MP4")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("拡大【セイクリッド・ウェポン】", "「神の栄光は我らと共に」", "buff_party", 17, buffKey = "sacred_weapon", costNote = "MP2")
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("魔神化能力【魂の吸収】", "「あなたの魂は私が使ってあげます」", "mag_attack_single", 17, k = 20, crit = 13, bonusVal = 6, element = "精神", resistType = "mnd_half", costNote = "MP吸収")
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("《全力攻撃Ⅰ》〈エストック〉閃突", "「ごめんなさい。首をいただきますね」", "phys_melee", 20, k = 20, crit = 10, bonusVal = 12, costNote = "次R休み")
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_mary",
            name = "メアリー（茨の館の侍女フェロー）",
            level = 4,
            race = "人間",
            skillsSummary = "スカウト4 / レンジャー4 / グラップラー2（報酬不要）",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『これが一番わかりやすい解決手段です』幼公爵ラピュサリスに仕える武闘派侍女（VC p.109準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("ポーション投擲手当て", "「起きて、ちゃんと働いてください」", "heal_single", 13, k = 20, crit = 13, bonusVal = 6, resistType = "none")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("スカウト観察＆牽制拳", "「あら、お気づきになりませんか？」", "phys_melee", 14, k = 10, crit = 11, bonusVal = 4)
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("《鎧貫き》アイアンボックス連打", "「これが一番わかりやすい解決手段です」", "phys_melee", 14, k = 20, crit = 11, bonusVal = 7)
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("迅速ステップ＆連撃", "「敵より先に動く。基本ですね」", "phys_melee", 16, k = 20, crit = 11, bonusVal = 7)
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_cesare",
            name = "“千年の”チェザーリ（西街区の支配者）",
            level = 6,
            race = "エルフ",
            skillsSummary = "ソーサラー6 / セージ6［魔神化2段階］",
            wantsReward = false,
            preferFrontline = false,
            bioNote = "『役に立ってくれよ。でなければ、飼ってやる甲斐がない』4人の実力者の1人（VC p.109準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("拡大【エネルギー・ボルト】斉射", "「邪魔をされるのは不愉快なものだな」", "mag_attack_area", 18, k = 10, crit = 10, bonusVal = 11, element = "純エネルギー", resistType = "mnd_half", costNote = "MP4")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("セージ博識看破＆魔力障壁", "「知らないということは罪だな」", "buff_party", 19, buffKey = "protection")
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("拡大【ブラント・ウェポン】敵弱体", "「仕方がない。少し助けてあげよう」", "debuff_enemy", 20, resistType = "mnd_neg", costNote = "MP1")
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("拡大【パラライズ】敵回避低下", "「調子に乗るなよ、ウジ虫」", "debuff_enemy", 21, resistType = "mnd_neg", costNote = "MP2")
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_riane",
            name = "リアーネ（ミルタバル高司祭・目玉奴隷フェロー）",
            level = 6,
            race = "人間",
            skillsSummary = "プリースト(ミルタバル)6 / セージ5（報酬不要）",
            wantsReward = false,
            preferFrontline = false,
            bioNote = "『きゃああ！す、すぐ治しますぅっ！』奴隷商ウルドの目玉商品として売られていた高司祭（VC p.110準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("拡大【キュア・ハート】全体回復", "「きゃああ！す、すぐ治しますぅっ！」", "heal_area", 16, k = 30, crit = 13, bonusVal = 9, resistType = "none", costNote = "MP4")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("【アウェイクン】＆防護祝福", "「ひいいい！起きてくださぁ〜い！」", "buff_party", 17, buffKey = "field_protection", costNote = "MP4")
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("拡大【ブレス】能力強化", "「え、えーと……がんばってくださいぃ！」", "buff_party", 18, buffKey = "bless", costNote = "MP4")
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("セージ知識（達成18）＆聖光回復", "「あ、あの……もしかしてなんですけど」", "heal_single", 18, k = 30, crit = 13, bonusVal = 9, resistType = "none")
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_ben",
            name = "ベン（剛拳ルーンフォーク・目玉奴隷フェロー）",
            level = 6,
            race = "ルーンフォーク",
            skillsSummary = "グラップラー6 / レンジャー5（報酬不要）",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『鎧が守ってくれると本気で思っているのか？』ウルドの目玉商品・超火力グラップラー（VC p.110準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("レンジャー薬品手当て", "「あまり得意ではないが……ないよりマシだろう」", "heal_single", 13, k = 20, crit = 13, bonusVal = 7, resistType = "none")
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("《鎧貫き》チェインスティック2連撃", "「鎧が守ってくれると本気で思っているのか？」", "phys_melee", 19, k = 25, crit = 11, bonusVal = 13)
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("《鎧貫き》ハードキッカー連蹴", "「まさか一撃で終わりなどとは言わんだろうな？」", "phys_melee", 18, k = 35, crit = 11, bonusVal = 14)
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("《鎧貫き》必殺ハードキッカー2連撃", "「死ぬ覚悟はできているか？」", "phys_melee", 19, k = 40, crit = 11, bonusVal = 15)
                ))
            )
        ),
        FellowProfile(
            id = "vc_fellow_alicia",
            name = "アリシア（麗剣エルフ・目玉奴隷フェロー）",
            level = 6,
            race = "エルフ",
            skillsSummary = "フェンサー6 / スカウト6（報酬不要）",
            wantsReward = false,
            preferFrontline = true,
            bioNote = "『あたしにしておきなさい。お買い得よ。うふふ』ウルドの目玉商品にして来訪目的②の手配対象でもある凄腕女剣士（VC p.110準拠）。",
            rows = listOf(
                FellowActionRow("1〜2", 7, listOf(
                    FellowActionOption("スカウト観察（達成16）＆牽制斬", "「あらあら、うふふ」", "phys_melee", 16, k = 15, crit = 10, bonusVal = 10)
                )),
                FellowActionRow("3〜4", 8, listOf(
                    FellowActionOption("《牽制攻撃Ⅰ》スキアヴォーナ斬", "「うふふ。少しお遊びしましょうか」", "phys_melee", 18, k = 15, crit = 10, bonusVal = 10)
                )),
                FellowActionRow("5", 9, listOf(
                    FellowActionOption("華麗なるステップ斬撃（達成18）", "「あらあら、スカートが翻ってしまったかしら」", "phys_melee", 18, k = 15, crit = 10, bonusVal = 10)
                )),
                FellowActionRow("6", 10, listOf(
                    FellowActionOption("《囮攻撃Ⅰ》スキアヴォーナ強襲", "「女の隙を窺うなんて、躾が必要ね」", "phys_melee", 17, k = 15, crit = 9, bonusVal = 12)
                ))
            )
        )
    )

    fun allStarterAndEventFellows(): List<FellowProfile> =
        listOf(buildTask(2), buildNail(2)) + EVENT_FELLOWS

    fun recruitFellow(context: Context, fellow: FellowProfile) {
        FellowRepository.upsert(context, fellow.copy(inParty = true))
    }
}
