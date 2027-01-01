package com.example.sw25floating.scenario

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.HonorItemEntry
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 『ソード・ワールド2.5 サプリメント バトルマスタリー』第3部（pp.172-186）完全準拠
 * 『アルフレイムの闘技場』（ジニアスタ円形大闘技場・マカジャハット舞台興行・各地アリーナ共通）フルゲームモード
 *
 * 収録要素:
 * 1. 闘技場レベル［AL］算出（パーティ平均冒険者Lv［四捨五入］＋難易度シフト -1〜+2）
 * 2. 栄光点（累計栄光点＆交換可能栄光点）＆ 悪評点（1点〜/50点〜/100点〜の3段階ペナルティ＋栄光点1:1相殺）
 * 3. 闘技場ランク全7段階（ビギナー / ルーキー / レギュラー / ベテラン / エース / チャンピオン / レジェンド）
 * 4. 街角イベント表 D66（11〜66 全36マス完全収録・行為判定＆報酬・バフ連動）
 * 5. 闘技場交流NPC 全4名（インツォル / ドグ / ネージャ / レイチェル）第1〜第3段階イベント＆親交ボーナス常時発揮
 * 6. ボスオーダー表＆ザコオーダー表（AL 2〜15 全ランク帯対応・ボス級魔物10体＆BM新規魔物フル登場）
 * 7. 戦場レギュレーション全5種（通常 / 水たまり / 狭所 / 魔法陣 / 観客熱狂）＆ 魔物行動指針1d6（0〜6）戦闘エンジン直結
 * 8. 栄光アイテム全24種 交換ショップ（消耗品8種・装飾品10種・栄光武具6種をPC所持品へ直接授与）
 */
object BattleMasteryArenaEngine {

    const val SCENARIO_ID = "bm_alframe_arena"

    private const val CNT_TOTAL_GLORY = "bm_arena_total_glory"
    private const val CNT_UNSPENT_GLORY = "bm_arena_unspent_glory"
    private const val CNT_INFAMY = "bm_arena_infamy"
    private const val CNT_WINS = "bm_arena_wins"
    private const val CNT_STREAK = "bm_arena_streak"
    private const val CNT_AL_SHIFT = "bm_arena_al_shift" // -1..+2
    private const val CNT_PENDING_ORDER_GLORY = "bm_arena_pending_glory"
    private const val CNT_PENDING_ORDER_GOLD = "bm_arena_pending_gold"
    private const val CNT_PENDING_ORDER_HONOR = "bm_arena_pending_honor"
    private const val CNT_PENDING_REG_IDX = "bm_arena_pending_reg" // 0..4
    private const val CNT_PENDING_AI_ROLL = "bm_arena_pending_ai"  // 1..6
    private const val CNT_NEXT_MATCH_ATK_BUFF = "bm_arena_next_atk_buff"
    private const val CNT_NEXT_MATCH_DEF_BUFF = "bm_arena_next_def_buff"

    val ARENA_MAP_SPEC = DungeonFloorSpec(
        floorId = "jiniasta_arena_complex",
        title = "ジニアスタ円形大闘技場＆周辺街区マップ（BM p.88, 172-186）",
        rooms = listOf(
            DungeonRoomNode("AR_GATE", "正面", "闘技場正面広場・興行受付", 500, 820, "🏟"),
            DungeonRoomNode("AR_STREET", "街角", "観光客通り・酒場＆賭場街（D66街角）", 220, 620, "🎲"),
            DungeonRoomNode("AR_BARRACKS", "宿舎", "決闘士宿舎・控え室＆救護院", 780, 620, "⛺"),
            DungeonRoomNode("AR_DOJO", "道場", "外縁バラック街・豪砂拳ジニアスタ道場", 180, 320, "🥋", environment = "自然"),
            DungeonRoomNode("AR_GLORY", "栄光", "栄光評議室・栄光アイテム交換所", 820, 320, "🏆"),
            DungeonRoomNode("AR_RING", "決戦", "円形大闘技場メインアリーナ", 500, 420, "⚔️")
        ),
        edges = listOf(
            DungeonDoorEdge("ar1", "AR_GATE", "AR_STREET", "西観光大通り"),
            DungeonDoorEdge("ar2", "AR_GATE", "AR_BARRACKS", "東控え室通路"),
            DungeonDoorEdge("ar3", "AR_GATE", "AR_RING", "選手入場門"),
            DungeonDoorEdge("ar4", "AR_STREET", "AR_DOJO", "外縁砂風路"),
            DungeonDoorEdge("ar5", "AR_BARRACKS", "AR_GLORY", "評議階段"),
            DungeonDoorEdge("ar6", "AR_BARRACKS", "AR_RING", "東選手ゲート"),
            DungeonDoorEdge("ar7", "AR_STREET", "AR_RING", "観客席連絡口")
        )
    )

    // =========================================================================
    // 1. 闘技場ランク全7段階（BM p.175）
    // =========================================================================
    data class ArenaRankSpec(
        val tier: Int,
        val name: String,
        val requiredTotalGlory: Int,
        val goldMultiplierPct: Int,
        val summary: String
    )

    val ARENA_RANKS: List<ArenaRankSpec> = listOf(
        ArenaRankSpec(1, "ビギナー", 0, 100, "初期ランク。AL相応のザコ・ボスオーダーへ挑戦可能"),
        ArenaRankSpec(2, "ルーキー", 30, 110, "累計栄光30点〜。ファイトマネー+10%、初級栄光アイテム解禁"),
        ArenaRankSpec(3, "レギュラー", 80, 120, "累計栄光80点〜。ファイトマネー+20%、戦場レギュレーション事前公開"),
        ArenaRankSpec(4, "ベテラン", 160, 135, "累計栄光160点〜。ファイトマネー+35%、Aランク栄光武具解禁"),
        ArenaRankSpec(5, "エース", 280, 150, "累計栄光280点〜。ファイトマネー+50%、戦場レギュレーション任意指名可"),
        ArenaRankSpec(6, "チャンピオン", 450, 175, "累計栄光450点〜。ファイトマネー+75%、Sランク栄光武具・黄金月桂冠解禁"),
        ArenaRankSpec(7, "レジェンド", 700, 200, "累計栄光700点〜。ファイトマネー2倍、全栄光アイテム解禁＆伝説称号")
    )

    fun currentRank(state: ScenarioRuntimeState): ArenaRankSpec {
        val total = state.count(CNT_TOTAL_GLORY, 0)
        return ARENA_RANKS.lastOrNull { total >= it.requiredTotalGlory } ?: ARENA_RANKS.first()
    }

    fun computePartyBaseAl(party: List<CharacterSheet>): Int {
        if (party.isEmpty()) return 3
        return party.map { it.adventurerLevel().coerceAtLeast(1) }.average().roundToInt().coerceIn(2, 15)
    }

    fun computeEffectiveAl(party: List<CharacterSheet>, state: ScenarioRuntimeState): Int =
        (computePartyBaseAl(party) + state.count(CNT_AL_SHIFT, 0)).coerceIn(2, 15)

    // =========================================================================
    // 2. 戦場レギュレーション全5種 ＆ 魔物行動指針1d6（BM pp.182-183）
    // =========================================================================
    data class BattlefieldRegulationSpec(
        val index: Int,
        val code: String,
        val title: String,
        val ruleSummary: String
    )

    val REGULATIONS: List<BattlefieldRegulationSpec> = listOf(
        BattlefieldRegulationSpec(0, "normal", "①通常戦場", "標準的な砂地アリーナ。特殊な地形制限なし。"),
        BattlefieldRegulationSpec(1, "puddle", "②水たまり戦場", "浅い水が張られた戦場。水中適性・砂塵踏みの闘靴なしは回避-1＆被雷魔法D+2。戦闘中に主動作で『排水バルブ開放／水引き』が可能！"),
        BattlefieldRegulationSpec(2, "narrow", "③狭所戦場", "防護柵で狭められた決闘場。後方エリア退避人数が最大2名に制限され、乱戦が激化する。"),
        BattlefieldRegulationSpec(3, "magic_circle", "④魔法陣戦場", "床の古代魔法陣が各ラウンド終了時に1d6で暴走発動！（1:落雷 / 2:重力波 / 3:魔力奔流[魔D+2] / 4:守護光[防護+2] / 5:癒やしの風[全員HP+5] / 6:マナ活性[全員MP+2]）"),
        BattlefieldRegulationSpec(4, "audience_hype", "⑤観客熱狂戦場", "大観衆が見守る特別興行！クリティカル・秘伝発動・部位撃破ごとに『熱狂点』が上昇し、勝利時に熱狂点に応じた追加賞金＆栄光点を獲得！")
    )

    val MONSTER_AI_GUIDELINES_1D6: Map<Int, String> = mapOf(
        1 to "1：最前線集中（もっともHPが高い前衛を優先攻撃）",
        2 to "2：弱者狩り（もっとも現在HPが低い対象を優先攻撃）",
        3 to "3：術師狙い（魔法使い系技能または遠隔攻撃者を優先して狙う）",
        4 to "4：ランダム乱撃（攻撃可能な対象から無作為に目標を選ぶ）",
        5 to "5：強者挑戦（もっとも冒険者レベル・打撃力が高いPCへ挑む）",
        6 to "6：戦術連携（範囲攻撃や特殊能力・鼓咆を最優先し集中攻撃する）"
    )

    // =========================================================================
    // 3. 街角イベント表 D66 全36マス（BM pp.176-177）
    // =========================================================================
    data class StreetEventD66Spec(
        val d66: Int,
        val title: String,
        val checkKind: CheckSkillKind,
        val baseDcOffset: Int, // targetDc = AL + baseDcOffset
        val successText: String,
        val failText: String,
        val gloryDeltaOnSuccess: Int = 0,
        val goldPerPcOnSuccess: Int = 0,
        val infamyOnFail: Int = 0,
        val atkBuffOnSuccess: Int = 0,
        val defBuffOnSuccess: Int = 0
    )

    val STREET_EVENTS_36: List<StreetEventD66Spec> = listOf(
        StreetEventD66Spec(11, "絡んでくる酔漢決闘士", CheckSkillKind.PUNCH_HIT, 6, "鮮やかな当て身で酔漢をいなして観客が喝采！（栄光+3）", "騒ぎが大きくなり衛兵に睨まれた（悪評+2）", gloryDeltaOnSuccess = 3, infamyOnFail = 2),
        StreetEventD66Spec(12, "露店の掘り出し武具鑑定", CheckSkillKind.TREASURE_APPRAISAL, 6, "真贋を見抜き店主から謝礼を受け取った！（1人150G）", "偽物をつかまされそうになり時間を浪費した", goldPerPcOnSuccess = 150),
        StreetEventD66Spec(13, "闘技場賭博師の八百長勧誘", CheckSkillKind.MND_RESIST, 7, "毅然と拒絶し清廉な闘士として評判が広まった！（栄光+4）", "曖昧な態度を噂されてしまった（悪評+4）", gloryDeltaOnSuccess = 4, infamyOnFail = 4),
        StreetEventD66Spec(14, "逃げ出した興行猛獣の捕獲", CheckSkillKind.CLIMB_JUMP, 7, "暴れる猛獣を取り押さえ興行主から感謝された！（栄光+4・1人200G）", "猛獣に振り回され擦り傷を負った", gloryDeltaOnSuccess = 4, goldPerPcOnSuccess = 200),
        StreetEventD66Spec(15, "スリ少年の追跡", CheckSkillKind.LISTEN, 6, "瞬時に気配を察知して財布を取り戻し少年に説諭した（栄光+2）", "人混みに紛れられ小銭を50G失った", gloryDeltaOnSuccess = 2),
        StreetEventD66Spec(16, "外縁道場での飛び入り稽古", CheckSkillKind.VIT_RESIST, 7, "厳しい砂鉄鍛錬を耐え抜き拳と体幹が冴え渡る！（次戦物理D+1・栄光+2）", "筋肉痛で少し息が上がった", gloryDeltaOnSuccess = 2, atkBuffOnSuccess = 1),

        StreetEventD66Spec(21, "吟遊詩人の英雄譚取材", CheckSkillKind.GATHER_INFO, 6, "見事な受け答えで魅力的な二つ名が街に広まった！（栄光+4）", "言葉に詰まり平凡な紹介記事になった", gloryDeltaOnSuccess = 4),
        StreetEventD66Spec(22, "控え室の罠細工発見", CheckSkillKind.SEARCH_INDOOR, 7, "卑劣なライバルが仕掛けた睡眠香を事前発見！（栄光+3・次戦防護+1）", "少し煙を吸ってしまい悪評の噂が立った（悪評+1）", gloryDeltaOnSuccess = 3, defBuffOnSuccess = 1, infamyOnFail = 1),
        StreetEventD66Spec(23, "裏通りの薬師の試作品", CheckSkillKind.PHARMACY_LORE, 6, "安全な強壮剤を見極めて譲り受けた！（1人200G相当・次戦防護+1）", "苦いだけの栄養水だった", goldPerPcOnSuccess = 200, defBuffOnSuccess = 1),
        StreetEventD66Spec(24, "貴族パトロンの晩餐招待", CheckSkillKind.LORE_SAGE, 7, "礼儀作法と戦術談義でパトロンを感銘させた！（1人300G・栄光+3）", "作法を誤り気まずい空気に（悪評+2）", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 300, infamyOnFail = 2),
        StreetEventD66Spec(25, "次戦モンスターの搬入目撃", CheckSkillKind.LORE_SAGE, 6, "檻の魔物の癖を見抜き弱点を把握した！（次戦物理D+1・栄光+2）", "幌に覆われてよく見えなかった", gloryDeltaOnSuccess = 2, atkBuffOnSuccess = 1),
        StreetEventD66Spec(26, "満月前夜の前哨演武会", CheckSkillKind.CLIMB_JUMP, 7, "華麗な型演武で広場の大歓声を独占！（栄光+5）", "足元が滑り観客から笑いが漏れた", gloryDeltaOnSuccess = 5),

        StreetEventD66Spec(31, "古参決闘士の武具手入れ指導", CheckSkillKind.ADV_INT, 6, "刃と革紐の調整法を学び装備が万全に！（次戦物理D+1・防護+1）", "手入れが中途半端に終わった", atkBuffOnSuccess = 1, defBuffOnSuccess = 1),
        StreetEventD66Spec(32, "迷子の観光客の護衛", CheckSkillKind.SEARCH_INDOOR, 5, "スラムに迷い込んだ親子を無事案内した！（栄光+3・1人100G）", "遠回りになり日暮れまでかかった", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 100),
        StreetEventD66Spec(33, "違法賭博場の摘発協力", CheckSkillKind.STEALTH_NATURE, 7, "裏口を見張って主犯の逃走を阻止！（栄光+4・1人250G）", "足音を聞かれ取り逃がした", gloryDeltaOnSuccess = 4, goldPerPcOnSuccess = 250),
        StreetEventD66Spec(34, "闘技場図書館の古戦録調査", CheckSkillKind.LITERATURE_SEARCH, 6, "歴代王者の戦術記録から攻略の糸口を得た！（栄光+3・次戦物理D+1）", "難解な古語に手こずった", gloryDeltaOnSuccess = 3, atkBuffOnSuccess = 1),
        StreetEventD66Spec(35, "悪徳興行師の挑発", CheckSkillKind.MND_RESIST, 7, "挑発を涼しく受け流し観客の支持を得た！（栄光+4）", "売り言葉に買い言葉で乱闘騒ぎに（悪評+3）", gloryDeltaOnSuccess = 4, infamyOnFail = 3),
        StreetEventD66Spec(36, "大衆酒場の大食い・腕相撲大会", CheckSkillKind.VIT_RESIST, 7, "見事優勝して賞金と歓声を獲得！（1人250G・栄光+3）", "惜しくも準決勝敗退", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 250),

        StreetEventD66Spec(41, "負傷した若手闘士の応急処置", CheckSkillKind.DISEASE_LORE, 6, "的確な手当てで後遺症を防ぎ感謝された！（栄光+4）", "救護院へ運ぶのが精一杯だった", gloryDeltaOnSuccess = 4),
        StreetEventD66Spec(42, "武器職人の新作モニター依頼", CheckSkillKind.ADV_INT, 7, "的確な試斬レポートで報酬を獲得！（1人300G・次戦物理D+1）", "うまく使いこなせず通常の謝礼のみ", goldPerPcOnSuccess = 300, atkBuffOnSuccess = 1),
        StreetEventD66Spec(43, "夜間外縁街の野盗撃退", CheckSkillKind.DANGER_SENSE_NATURE, 7, "夜襲を事前に察知し一網打尽にした！（栄光+4・1人200G）", "不意を突かれ悪評デマを流された（悪評+2）", gloryDeltaOnSuccess = 4, goldPerPcOnSuccess = 200, infamyOnFail = 2),
        StreetEventD66Spec(44, "闘技場地下排水路の点検手伝い", CheckSkillKind.DISARM_INDOOR, 6, "錆びた水門機構を修理し施設側から表彰！（栄光+3・1人150G）", "泥水を浴びてしまった", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 150),
        StreetEventD66Spec(45, "子供たちへの剣舞披露", CheckSkillKind.CLIMB_JUMP, 5, "子供たちが大喜びし街の人気者に！（栄光+3・悪評-2）", "少し怖がられてしまった", gloryDeltaOnSuccess = 3),
        StreetEventD66Spec(46, "異国キャラバンとの情報交換", CheckSkillKind.GATHER_INFO, 6, "珍しい戦術談義と交易祝い金を得た！（1人200G・栄光+2）", "言語の訛りで話が噛み合わなかった", gloryDeltaOnSuccess = 2, goldPerPcOnSuccess = 200),

        StreetEventD66Spec(51, "変装してライバル陣営を偵察", CheckSkillKind.DISGUISE, 7, "完璧に変装して次戦の仕掛けを把握！（次戦防護+1・栄光+3）", "正体がバレて顰蹙を買った（悪評+3）", gloryDeltaOnSuccess = 3, defBuffOnSuccess = 1, infamyOnFail = 3),
        StreetEventD66Spec(52, "古代魔法陣の調整見学", CheckSkillKind.LITERATURE_SEARCH, 7, "魔導技師の議論を助け謝礼と知見を得た！（1人250G・栄光+3）", "魔力の余波で髪が逆立った", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 250),
        StreetEventD66Spec(53, "砂嵐の接近予報", CheckSkillKind.WEATHER_FORECAST, 6, "砂嵐を言い当て露店街の被害を防いだ！（栄光+4・1人150G）", "予報が外れて苦笑いされた", gloryDeltaOnSuccess = 4, goldPerPcOnSuccess = 150),
        StreetEventD66Spec(54, "施療院への寄付と奉仕", CheckSkillKind.DISEASE_LORE, 5, "献身的な働きで市民の信頼が高まった！（栄光+4・悪評-3）", "忙しさに目を回した", gloryDeltaOnSuccess = 4),
        StreetEventD66Spec(55, "大闘技場の看板選手との立ち会い", CheckSkillKind.CLIMB_JUMP, 8, "一太刀浴びせて観客を驚嘆させた！（栄光+6・次戦物理D+1）", "貫禄の差を見せつけられたが学びを得た（栄光+1）", gloryDeltaOnSuccess = 6, atkBuffOnSuccess = 1),
        StreetEventD66Spec(56, "呪われた記念品の浄化騒動", CheckSkillKind.MND_RESIST, 7, "呪기를払い除け露店主を救った！（栄光+4・1人200G）", "不気味な噂に巻き込まれた（悪評+2）", gloryDeltaOnSuccess = 4, goldPerPcOnSuccess = 200, infamyOnFail = 2),

        StreetEventD66Spec(61, "興行ポスターのモデル抜擢", CheckSkillKind.DISGUISE, 6, "堂々たる立ち姿が大評判となり前売り完売！（栄光+5・1人200G）", "緊張して硬い表情になった", gloryDeltaOnSuccess = 5, goldPerPcOnSuccess = 200),
        StreetEventD66Spec(62, "鍵の壊れた武具庫の開錠支援", CheckSkillKind.DISARM_INDOOR, 7, "鮮やかに開錠し衛士長から感謝状！（栄光+3・1人250G）", "ピッキング具を曲げてしまった", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 250),
        StreetEventD66Spec(63, "観客席崩落寸前の支柱発見", CheckSkillKind.TRAP_EVADE_INDOOR, 7, "事故を未然に防ぎ闘技場の英雄と称えられた！（栄光+6）", "補修作業で泥だらけになった", gloryDeltaOnSuccess = 6),
        StreetEventD66Spec(64, "闇ブローカーの禁制品密告", CheckSkillKind.LISTEN, 7, "密取引を聞きつけ評議会へ通報し報奨金獲得！（1人350G・栄光+3）", "気配を悟られ逃げられた", gloryDeltaOnSuccess = 3, goldPerPcOnSuccess = 350),
        StreetEventD66Spec(65, "流派師範たちとの合同演武", CheckSkillKind.ADV_INT, 8, "流派の垣根を越えた見事な太刀筋で絶賛！（栄光+6・次戦物理D+1・防護+1）", "師範たちの気迫に圧倒された", gloryDeltaOnSuccess = 6, atkBuffOnSuccess = 1, defBuffOnSuccess = 1),
        StreetEventD66Spec(66, "満月興行主からの特別推薦！", CheckSkillKind.GATHER_INFO, 6, "特別推薦枠を勝ち取りスポンサー賞金と大栄光を獲得！（栄光+8・1人500G）", "推薦枠は次回持ち越しとなった", gloryDeltaOnSuccess = 8, goldPerPcOnSuccess = 500)
    )

    // =========================================================================
    // 4. 闘技場交流NPC 全4名（3段階イベント＆親交ボーナス：BM pp.178-179）
    // =========================================================================
    data class ArenaNpcQuestSpec(
        val key: String,
        val name: String,
        val epithet: String,
        val raceRole: String,
        val checkKinds: List<CheckSkillKind>,
        val stageTitles: List<String>,
        val friendshipBonusDesc: String
    )

    val ARENA_NPCS: List<ArenaNpcQuestSpec> = listOf(
        ArenaNpcQuestSpec(
            key = "inzol",
            name = "インツォル",
            epithet = "“歴戦の老剣闘士”",
            raceRole = "リルドラケン・古参決闘士",
            checkKinds = listOf(CheckSkillKind.VIT_RESIST, CheckSkillKind.CLIMB_JUMP, CheckSkillKind.ADV_INT),
            stageTitles = listOf(
                "第1段階：老闘士の重盾稽古（生命抵抗判定）",
                "第2段階：古傷を抱えた模擬立ち会い（運動判定）",
                "第3段階：引退試合のセコンドと誇りの継承（知力戦術判定）"
            ),
            friendshipBonusDesc = "【親交ボーナス：老闘士の守り】闘技場の全試合で味方全員の防護点+1！"
        ),
        ArenaNpcQuestSpec(
            key = "dog",
            name = "ドグ",
            epithet = "“裏通りの調達屋”",
            raceRole = "ウィークリング・情報屋兼ブローカー",
            checkKinds = listOf(CheckSkillKind.GATHER_INFO, CheckSkillKind.TREASURE_APPRAISAL, CheckSkillKind.STEALTH_NATURE),
            stageTitles = listOf(
                "第1段階：控え室情報の取引（聞き込み判定）",
                "第2段階：横流し魔動部品の真贋見極め（宝物鑑定判定）",
                "第3段階：悪徳興行師の帳簿奪取（隠密判定）"
            ),
            friendshipBonusDesc = "【親交ボーナス：裏通りの耳目】試合勝利時のファイトマネー+15%＆敵行動指針事前看破！"
        ),
        ArenaNpcQuestSpec(
            key = "neja",
            name = "ネージャ",
            epithet = "“歓声の歌姫”",
            raceRole = "タビット・興行アナウンサー兼詩人",
            checkKinds = listOf(CheckSkillKind.GATHER_INFO, CheckSkillKind.LISTEN, CheckSkillKind.LITERATURE_SEARCH),
            stageTitles = listOf(
                "第1段階：選手紹介口上の打ち合わせ（聞き込み判定）",
                "第2段階：観客席の空気を読む発声練習（聞き耳判定）",
                "第3段階：満月興行の主題歌完成（文献・詩作判定）"
            ),
            friendshipBonusDesc = "【親交ボーナス：満場の喝采】試合勝利時の獲得栄光点+3点（観客熱狂戦場では初期熱狂点+2）！"
        ),
        ArenaNpcQuestSpec(
            key = "rachel",
            name = "レイチェル",
            epithet = "“控え室の救護神官”",
            raceRole = "人間・闘技場救護院治癒師",
            checkKinds = listOf(CheckSkillKind.PHARMACY_LORE, CheckSkillKind.DISEASE_LORE, CheckSkillKind.MND_RESIST),
            stageTitles = listOf(
                "第1段階：不足した薬草の調合補助（薬品学判定）",
                "第2段階：毒針傷を負った闘士の救命（病気知識判定）",
                "第3段階：強引な出場強要への毅然たる抗議（精神抵抗判定）"
            ),
            friendshipBonusDesc = "【親交ボーナス：救護院の祈り】試合終了後にHP/MP完全無料回復＆悪評獲得を常時-1軽減！"
        )
    )

    fun npcStage(state: ScenarioRuntimeState, key: String): Int = state.count("bm_arena_npc_$key", 0).coerceIn(0, 3)
    fun hasFriendshipBonus(state: ScenarioRuntimeState, key: String): Boolean = npcStage(state, key) >= 3

    // =========================================================================
    // 5. ボスオーダー表 ＆ ザコオーダー表（AL 2〜15 全帯域カバー：BM pp.180-181）
    // =========================================================================
    data class ArenaOrderSpec(
        val id: String,
        val isBossOrder: Boolean,
        val minAl: Int,
        val maxAl: Int,
        val title: String,
        val monsters: List<Pair<String, Int>>,
        val baseGoldPerPc: Int,
        val baseGlory: Int,
        val baseHonor: Int,
        val swordShards: Int
    )

    val ARENA_ORDERS: List<ArenaOrderSpec> = listOf(
        // --- ザコオーダー表 (Minion Orders) ---
        ArenaOrderSpec("min_al2_1", false, 2, 3, "【ザコ興行】コボルド銃撃隊＆大鼠掃討", listOf("mon_bm_kobold_shooter" to 2, "mon_bm_filthy_rat" to 2), 350, 8, 8, 1),
        ArenaOrderSpec("min_al2_2", false, 2, 3, "【ザコ興行】毒沼蛙と針植物の檻", listOf("mon_bm_poison_toad" to 2, "mon_bm_needle_archer" to 2), 380, 8, 8, 1),
        ArenaOrderSpec("min_al4_1", false, 4, 5, "【ザコ興行】猛獣調教師マノガリュ＆百獣ライオン", listOf("mon_bm_manogaryu" to 1, "mon_bm_lion" to 1, "mon_bm_giant_bat" to 1), 700, 12, 12, 2),
        ArenaOrderSpec("min_al4_2", false, 4, 5, "【ザコ興行】軍鼓アレイゴとタロス重歩兵隊", listOf("mon_bm_areigo" to 1, "mon_bm_talos_soldier" to 2), 750, 13, 14, 2),
        ArenaOrderSpec("min_al6_1", false, 6, 7, "【ザコ興行】上級調教師マノザリュ＆レッサーマンティコア", listOf("mon_bm_manozaryu" to 1, "mon_bm_lesser_manticore" to 1), 1300, 18, 20, 3),
        ArenaOrderSpec("min_al6_2", false, 6, 7, "【ザコ興行】タロスウォリアー＆フォモール剛腕戦", listOf("mon_bm_talos_warrior" to 1, "mon_bm_fomor" to 1), 1400, 19, 20, 3),
        ArenaOrderSpec("min_al8_1", false, 8, 9, "【ザコ興行】軍楽長アレイゴアキード＆ライガー猛襲", listOf("mon_bm_areigo_akid" to 1, "mon_bm_liger" to 2), 2300, 25, 28, 4),
        ArenaOrderSpec("min_al8_2", false, 8, 9, "【ザコ興行】守護大鰐ペトスコス＆ケンタウロス重槍騎兵", listOf("mon_bm_petosuchos" to 1, "mon_bm_centaur_heavy_knight" to 1), 2500, 26, 30, 4),
        ArenaOrderSpec("min_al10_1", false, 10, 11, "【ザコ興行】白金王獣ホワイトゴールドライガー＆旋風ブレードストーム", listOf("mon_bm_white_gold_liger" to 1, "mon_bm_blade_storm" to 1), 3800, 34, 40, 5),
        ArenaOrderSpec("min_al10_2", false, 10, 11, "【ザコ興行】タロスジャガーノート＆ドゥイフォモール重装陣", listOf("mon_bm_talos_juggernaut" to 1, "mon_bm_dui_fomor" to 1), 4000, 35, 42, 5),
        ArenaOrderSpec("min_al12_1", false, 12, 15, "【ザコ興行】覇王獅子エルダーマンティコア＆マギテック狙撃手", listOf("mon_bm_elder_manticore" to 1, "mon_bm_magitech_sniper" to 1), 6200, 48, 55, 7),
        ArenaOrderSpec("min_al12_2", false, 12, 15, "【ザコ興行】神話級・魔竜ジャバウォック＆炎帝ヴルカーン極限戦", listOf("mon_bm_jabberwock" to 1, "mon_bm_vulkan" to 1), 9500, 70, 85, 10),

        // --- ボスオーダー表 (Boss Orders — All 10 Official BM Boss-Class Monsters Featured!) ---
        ArenaOrderSpec("boss_al3_wolf", true, 2, 4, "【ボス興行】白銀の群れ頭領『ランページウルフ』討伐戦", listOf("mon_bm_boss_rampage_wolf" to 1, "mon_bm_filthy_rat" to 2), 600, 14, 15, 3),
        ArenaOrderSpec("boss_al6_scorpion", true, 5, 6, "【ボス興行】魔動車輪の改造蠍『モータルスコーピオン』決戦", listOf("mon_bm_boss_mortal_scorpion" to 1, "mon_bm_kobold_shooter" to 2), 1400, 22, 25, 4),
        ArenaOrderSpec("boss_al7_crown", true, 6, 7, "【ボス興行】黄金呪冠の暴君『ポリシュトクラウン』決戦", listOf("mon_bm_boss_polished_crown" to 1, "mon_bm_high_goblin" to 1), 1800, 26, 28, 5),
        ArenaOrderSpec("boss_al7_emp", true, 6, 8, "【ボス興行】怨念記憶の死霊『エムパミャチ』封滅戦", listOf("mon_bm_boss_empamyachi" to 1, "mon_bm_grudge_wight" to 1), 1900, 27, 30, 5),
        ArenaOrderSpec("boss_al8_phila", true, 7, 9, "【ボス興行】偽りの貴族吸血鬼『フィラデルファス』暴き戦", listOf("mon_bm_boss_philadelphus" to 1, "mon_bm_poltergeist" to 1), 2600, 32, 35, 6),
        ArenaOrderSpec("boss_al8_zarey", true, 7, 9, "【ボス興行】障壁再生防衛機『ガーディアンザーレィ』突破戦", listOf("mon_bm_boss_guardian_zarey" to 1, "mon_bm_bit" to 2), 2700, 33, 35, 6),
        ArenaOrderSpec("boss_al9_bolg", true, 8, 10, "【ボス興行】孤高の求道拳士『ボルグチャレンジャー』一騎当千戦", listOf("mon_bm_boss_bolg_challenger" to 1), 3200, 38, 42, 7),
        ArenaOrderSpec("boss_al9_kong", true, 8, 10, "【ボス興行】密林の白銀大猿王『グレートシルバーバック』決戦", listOf("mon_bm_boss_great_silverback" to 1, "mon_bm_vorpal_crow" to 1), 3300, 38, 42, 7),
        ArenaOrderSpec("boss_al10_under", true, 9, 12, "【ボス興行】怨霊鉄棺の墓守『アンダーテイカー』葬送戦", listOf("mon_bm_boss_undertaker" to 1, "mon_bm_night_ghoul" to 1), 4600, 48, 55, 8),
        ArenaOrderSpec("boss_al11_crystal", true, 10, 15, "【ボス興行】魔晶巣網の覇者『クリスタルウィーバー』頂上決戦", listOf("mon_bm_boss_crystal_weaver" to 1, "mon_bm_magic_pot" to 1), 5800, 58, 65, 9),
        ArenaOrderSpec("boss_al13_basilisk", true, 12, 15, "【満月特別王座戦】硝子魔眼『グラスバジリスク』＆覇王巨人『ジアンフォモール』", listOf("mon_bm_glass_basilisk_monster" to 1, "mon_bm_jian_fomor" to 1), 9800, 85, 100, 12)
    )

    // =========================================================================
    // 6. 栄光アイテム全24種 カタログ（BM pp.184-186）
    // =========================================================================
    data class GloryItemOffer(
        val id: String,
        val name: String,
        val kind: String, // "potion" | "gear" | "accessory" | "weapon" | "armor" | "shield"
        val subCategory: String,
        val gloryCost: Int,
        val minRankTier: Int,
        val summary: String
    )

    val GLORY_SHOP_ITEMS: List<GloryItemOffer> = listOf(
        GloryItemOffer("bm_glory_itm_cheers_potion", "歓声のポーション", "potion", "消耗品", 10, 1, "主動作でHP「2d+ランク×2」回復"),
        GloryItemOffer("bm_glory_itm_gladiator_oil", "決闘士の香油", "potion", "消耗品", 15, 1, "補助動作で1戦闘の物理D+1"),
        GloryItemOffer("bm_glory_itm_unyielding_salve", "不屈の軟膏", "potion", "消耗品", 20, 1, "試合開始前塗布で初回被ダメージ-5"),
        GloryItemOffer("bm_glory_itm_crowd_flare_stone", "喝采の閃光石", "gear", "消耗品", 20, 2, "観客熱狂戦場で補助動作使用→熱狂点+2"),
        GloryItemOffer("bm_glory_itm_mana_spark_ampoule", "闘気活性アンプル", "potion", "消耗品", 25, 2, "補助動作でMP10点回復（1戦闘1回）"),
        GloryItemOffer("bm_glory_itm_victory_banner_charm", "勝利の紅布", "gear", "消耗品", 30, 2, "勝利時に消費して獲得栄光点+5"),
        GloryItemOffer("bm_glory_itm_pardon_letter", "興行主の免罪状", "gear", "免状", 40, 2, "悪評点を即座に50点消去"),
        GloryItemOffer("bm_glory_itm_champion_elixir", "覇者の霊薬", "potion", "消耗品", 60, 3, "主動作でHP30点＆MP15点同時回復"),

        GloryItemOffer("bm_glory_acc_bronze_laurel", "青銅の月桂冠", "accessory", "頭", 50, 2, "装備中、先制判定+1"),
        GloryItemOffer("bm_glory_acc_roar_earring", "歓呼の耳飾り", "accessory", "耳", 70, 2, "1戦闘1回、命中または魔法行使判定+1"),
        GloryItemOffer("bm_glory_acc_gladiator_cape", "決闘士の緋マント", "accessory", "背中", 80, 2, "炎・氷・ブレスの被魔法ダメージ-1"),
        GloryItemOffer("bm_glory_acc_sand_step_boots", "砂塵踏みの闘靴", "accessory", "足", 90, 3, "水たまり・悪路ペナルティ無効化"),
        GloryItemOffer("bm_glory_acc_silver_laurel", "白銀の月桂冠", "accessory", "頭", 120, 3, "装備中、先制判定+1＆精神抵抗+1"),
        GloryItemOffer("bm_glory_wpn_gladius_gloria", "グラディウス・グロリア", "weapon", "ソードA", 140, 4, "1H/必筋12/命中+1/k22@10/追加D+1(魔法武器)"),
        GloryItemOffer("bm_glory_wpn_champion_cestus", "チャンピオン・セスタス", "weapon", "格闘A", 140, 4, "1H拳/必筋5/命中+1/k18@10/追加D+1(魔法武器)"),
        GloryItemOffer("bm_glory_wpn_star_shooter_bow", "スターシューター", "weapon", "ボウA", 150, 4, "2H/必筋12/命中+1/k28@10/追加D+1/射程20m"),
        GloryItemOffer("bm_glory_acc_blood_iron_bangle", "血鉄の腕輪", "accessory", "手", 150, 4, "装備中、物理攻撃の追加ダメージ+1"),
        GloryItemOffer("bm_glory_acc_arcane_circlet", "魔闘のサークレット", "accessory", "頭", 160, 4, "装備中、最大MP+5＆魔法ダメージ+1"),
        GloryItemOffer("bm_glory_arm_aegis_buckler", "グロリアス・シールド", "shield", "盾A", 160, 4, "必筋12/回避+1/防護2/被魔法D-1"),
        GloryItemOffer("bm_glory_acc_arena_champion_belt", "闘技王者のベルト", "accessory", "腰", 180, 5, "装備中、最大HP+5＆防護点+1"),
        GloryItemOffer("bm_glory_arm_arena_silk_mail", "アリーナ・シルクメイル", "armor", "非金属鎧A", 180, 5, "グラップラー・戦舞士可/必筋5/回避+1/防護4"),
        GloryItemOffer("bm_glory_acc_gold_laurel", "黄金の月桂冠", "accessory", "頭", 250, 6, "装備中、先制判定+2＆生命・精神抵抗+1"),
        GloryItemOffer("bm_glory_wpn_colosseum_greataxe", "コロッセオ・グレートアックス", "weapon", "アックスS", 260, 6, "2H/必筋20/命中0/k42@11/追加D+2(魔法武器)"),
        GloryItemOffer("bm_glory_acc_legend_medal", "不敗神話の勲章", "accessory", "首/腰/他", 300, 7, "生死判定+4＆1日1回判定振り直し")
    )

    // =========================================================================
    // 7. シナリオ画面（GmScenarioActivity）統合ライフサイクル
    // =========================================================================
    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        state.inDungeonMapMode = true
        if (state.currentRoomId.isBlank()) {
            state.currentRoomId = "AR_GATE"
            state.visitedRooms.addAll(listOf("AR_GATE", "AR_STREET", "AR_BARRACKS", "AR_DOJO", "AR_GLORY", "AR_RING"))
        }
        if (state.chatHistory.isEmpty()) {
            val al = computeEffectiveAl(party, state)
            state.appendGm(
                "🏟 『アルフレイムの闘技場』（バトルマスタリー pp.172-186）へようこそ！\n" +
                    "ハーヴェス北西の独立円形大闘技場『ジニアスタ』をはじめ、アルフレイム各地の闘技場で己の武と流派秘伝を競い、賞金・名誉点・そして『栄光点』を勝ち取る公式アリーナモードです。\n" +
                    "・現在のパーティ闘技場レベル［AL］: $al（ランク：ビギナー）\n" +
                    "・試合前に【D66街角イベント】や【交流NPC 4名の親交イベント】を1回進め、ボスオーダー／ザコオーダーと5種の戦場レギュレーションに挑みましょう！",
                "🏟 闘技場興行主"
            )
        }
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val al = computeEffectiveAl(party, state)
        val rk = currentRank(state)
        val totalG = state.count(CNT_TOTAL_GLORY, 0)
        val unspentG = state.count(CNT_UNSPENT_GLORY, 0)
        val infamy = state.count(CNT_INFAMY, 0)
        val wins = state.count(CNT_WINS, 0)
        val infWarn = when {
            infamy >= 100 -> " ⚠悪評100+[賞金半減]"
            infamy >= 50 -> " ⚠悪評50+[賞金-20%/交換+20%]"
            infamy >= 1 -> " (悪評$infamy)"
            else -> ""
        }
        return "AL:$al ｜ ランク:${rk.name} ｜ 栄光:${unspentG}点(累計${totalG}) ｜ ${wins}勝$infWarn"
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val al = computeEffectiveAl(party, state)
        val rk = currentRank(state)
        val unspent = state.count(CNT_UNSPENT_GLORY, 0)
        val infamy = state.count(CNT_INFAMY, 0)
        val out = mutableListOf<ScenarioChoiceOption>()

        out.add(
            ScenarioChoiceOption(
                id = "bm_arena_boss_match",
                categoryIcon = "👑",
                label = "【ボスオーダー興行】に挑戦する！（現在AL:$al ／ ボス級魔物決戦・高栄光点）",
                playerSpeechText = "「メインイベントのボスオーダーにエントリーだ！観客を沸かせてやる！」",
                subHint = "ボスオーダー表＋戦場レギュレーション5種＋魔物行動指針1d6で公式試合を開始",
                accentStyle = "combat"
            )
        )
        out.add(
            ScenarioChoiceOption(
                id = "bm_arena_minion_match",
                categoryIcon = "⚔️",
                label = "【ザコオーダー興行】に挑戦する！（現在AL:$al ／ 堅実に賞金＆栄光点稼ぎ）",
                playerSpeechText = "「まずは通常オーダーで連勝と栄光点を積み上げよう！」",
                subHint = "ザコオーダー表＋戦場レギュレーション5種で着実にランク昇格",
                accentStyle = "combat"
            )
        )
        out.add(
            ScenarioChoiceOption(
                id = "bm_arena_street_d66",
                categoryIcon = "🎲",
                label = "【街角イベント表 D66】を振る（全36イベント・判定成功で栄光点・資金・次戦バフ）",
                playerSpeechText = "「試合前のジニアスタの街角を歩いてみよう。思わぬ出会いがあるかもしれない」",
                subHint = "BM pp.176-177 公式D66街角イベント",
                accentStyle = "check"
            )
        )
        out.add(
            ScenarioChoiceOption(
                id = "bm_arena_npc_fellowship",
                categoryIcon = "🤝",
                label = "【闘技場交流NPC 4名】を訪ねる（インツォル／ドグ／ネージャ／レイチェル）",
                playerSpeechText = "「控え室や酒場の馴染みの顔ぶれに挨拶していこう」",
                subHint = "第3段階達成で強力な『親交ボーナス』が常時発動！",
                accentStyle = "primary"
            )
        )
        out.add(
            ScenarioChoiceOption(
                id = "bm_arena_glory_shop",
                categoryIcon = "🏆",
                label = "【栄光アイテム交換所】（所持栄光:${unspent}点 ／ 現在ランク:${rk.name} ／ 全24種）",
                playerSpeechText = "「勝ち取った栄光点を闘技場限定の栄光武具や月桂冠と交換しよう！」",
                subHint = "消耗品8種・月桂冠等装飾品10種・栄光武具6種をPCインベントリへ交換",
                accentStyle = "primary"
            )
        )
        if (infamy > 0) {
            out.add(
                ScenarioChoiceOption(
                    id = "bm_arena_payoff_infamy",
                    categoryIcon = "⚖️",
                    label = "【悪評点の清算】栄光点を1:1で消費して悪評点（現在:${infamy}点）を消去する",
                    playerSpeechText = "「正々堂々の実績を示して、悪評を払拭しておこう」",
                    subHint = "BM p.175 公式ルール：栄光点1点につき悪評点1点を消去可能",
                    accentStyle = "warn"
                )
            )
        }
        out.add(
            ScenarioChoiceOption(
                id = "bm_arena_dojo_and_al",
                categoryIcon = "🥋",
                label = "外縁道場（全18流派ワークショップ）＆ 闘技場レベル［AL］難易度調整",
                playerSpeechText = "「ジェイド師範の豪砂拳道場で技を磨くか、挑戦ランクを調整しよう」",
                subHint = "流派入門・秘伝習得・ALシフト(-1〜+2)切替",
                accentStyle = "sub"
            )
        )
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
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val al = computeEffectiveAl(party, state)

        when (choice.id) {
            "bm_arena_street_d66" -> {
                state.currentRoomId = "AR_STREET"
                val tens = Random.nextInt(1, 7)
                val ones = Random.nextInt(1, 7)
                val d66 = tens * 10 + ones
                val ev = STREET_EVENTS_36.firstOrNull { it.d66 == d66 } ?: STREET_EVENTS_36.first()
                val infamyPen = if (state.count(CNT_INFAMY, 0) >= 1) -1 else 0
                val dc = (al + ev.baseDcOffset).coerceIn(8, 24)
                state.appendGm("🎲 【街角イベント D66 = $d66】『${ev.title}』が発生！（目標値 $dc）")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "bm_street_$d66",
                        title = "街角イベント[$d66]：${ev.title}（目標値 $dc）",
                        skillKind = ev.checkKind,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = dc,
                        extraFlatBonus = infamyPen
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    if (res.overallSuccess) {
                        if (ev.gloryDeltaOnSuccess > 0) addGlory(state, ev.gloryDeltaOnSuccess)
                        if (ev.goldPerPcOnSuccess > 0) grantGoldToAllParty(context, ev.goldPerPcOnSuccess, "闘技場街角[$d66]『${ev.title}』")
                        if (ev.atkBuffOnSuccess > 0) state.addCount(CNT_NEXT_MATCH_ATK_BUFF, ev.atkBuffOnSuccess)
                        if (ev.defBuffOnSuccess > 0) state.addCount(CNT_NEXT_MATCH_DEF_BUFF, ev.defBuffOnSuccess)
                        if (d66 in setOf(45, 54) && state.count(CNT_INFAMY, 0) > 0) {
                            val red = if (d66 == 54) 3 else 2
                            state.counters[CNT_INFAMY] = (state.count(CNT_INFAMY, 0) - red).coerceAtLeast(0)
                        }
                        state.appendGm("✨ ${ev.successText}")
                    } else {
                        if (ev.infamyOnFail > 0) addInfamy(state, ev.infamyOnFail)
                        state.appendGm("💦 ${ev.failText}")
                    }
                    onUpdated()
                }
            }

            "bm_arena_npc_fellowship" -> {
                state.currentRoomId = "AR_BARRACKS"
                val items = ARENA_NPCS.map { npc ->
                    val stg = npcStage(state, npc.key)
                    val badge = if (stg >= 3) "🌟親交達成(3/3)" else "進行:$stg/3"
                    "${npc.epithet}${npc.name}（${npc.raceRole}）［$badge］\n  ${npc.friendshipBonusDesc}"
                }.toTypedArray()
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🤝",
                    title = "闘技場交流NPC（BM pp.178-179）",
                    subtitle = "3段階のイベントをクリアすると、闘技場での全試合に『親交ボーナス』が常時適用されます。",
                    items = items
                ) { idx ->
                    val npc = ARENA_NPCS.getOrNull(idx) ?: return@show
                    val stg = npcStage(state, npc.key)
                    if (stg >= 3) {
                        Toast.makeText(context, "🌟 ${npc.name}とは既に最高の親交を結んでいます！（${npc.friendshipBonusDesc}）", Toast.LENGTH_LONG).show()
                        return@show
                    }
                    val dc = (al + 6 + stg).coerceIn(9, 23)
                    val title = npc.stageTitles[stg]
                    val kind = npc.checkKinds[stg]
                    onRequestCheck(
                        ActionCheckSpec(
                            checkId = "bm_npc_${npc.key}_${stg + 1}",
                            title = "${npc.name} $title（目標値 $dc）",
                            skillKind = kind,
                            mode = CheckExecutionMode.PARTY_ANY_ONE,
                            targetDc = dc
                        )
                    ) { res ->
                        state.appendSystem(res.formatChipText())
                        if (res.overallSuccess) {
                            val nextStg = stg + 1
                            state.counters["bm_arena_npc_${npc.key}"] = nextStg
                            addGlory(state, 4)
                            val bonusMsg = if (nextStg >= 3) "\n🌟 親交第3段階達成！これより『${npc.friendshipBonusDesc}』が常時発動します！" else ""
                            state.appendGm("🤝 ${npc.epithet}${npc.name}との『$title』に成功！（栄光+4点 / 親交段階 $nextStg/3）$bonusMsg", "🗣 ${npc.name}")
                        } else {
                            state.appendGm("💦 ${npc.name}の期待にはあと一歩届かなかった。次の試合後にまた挑戦しよう。", "🗣 ${npc.name}")
                        }
                        onUpdated()
                    }
                }
            }

            "bm_arena_boss_match", "bm_arena_minion_match" -> {
                val wantBoss = (choice.id == "bm_arena_boss_match")
                showOrderAndRegulationLaunchDialog(context, state, party, al, wantBoss, onRequestBattle, onUpdated)
            }

            "bm_arena_glory_shop" -> {
                state.currentRoomId = "AR_GLORY"
                showGloryItemShopDialog(context, state, party, onUpdated)
            }

            "bm_arena_payoff_infamy" -> {
                val inf = state.count(CNT_INFAMY, 0)
                val unspent = state.count(CNT_UNSPENT_GLORY, 0)
                if (inf <= 0 || unspent <= 0) {
                    Toast.makeText(context, "消去できる悪評点または所持栄光点がありません", Toast.LENGTH_SHORT).show()
                    return
                }
                val pay = minOf(inf, unspent)
                AlertDialog.Builder(context)
                    .setTitle("⚖️ 悪評点の栄光相殺（BM p.175）")
                    .setMessage("所持栄光点 ${unspent}点 のうち ${pay}点 を消費して、悪評点 ${inf}点 → ${inf - pay}点 に清算しますか？（1:1相殺）")
                    .setPositiveButton("清算する") { _, _ ->
                        state.counters[CNT_UNSPENT_GLORY] = unspent - pay
                        state.counters[CNT_INFAMY] = inf - pay
                        state.appendGm("⚖️ 栄光点 ${pay}点 を投じて悪評を払拭しました！（残悪評:${inf - pay}点 ／ 残栄光:${unspent - pay}点）")
                        onUpdated()
                    }
                    .setNegativeButton("キャンセル", null)
                    .show()
            }

            "bm_arena_dojo_and_al" -> {
                state.currentRoomId = "AR_DOJO"
                val opts = arrayOf(
                    "🥋 流派・秘伝ワークショップを開く（全18流派＋七色のマナ入門・秘伝・フレックスグリップ）",
                    "📊 闘技場レベル［AL］挑戦シフトを下げる（-1：格下安全興行）",
                    "📊 闘技場レベル［AL］挑戦シフトを標準に戻す（±0：パーティ平均Lv）",
                    "📊 闘技場レベル［AL］挑戦シフトを上げる（+1：格上挑戦・栄光+4ボーナス）",
                    "🔥 闘技場レベル［AL］挑戦シフトを極限にする（+2：猛者挑戦・栄光+8ボーナス）",
                    "🗺 ワールドマップへ戻る"
                )
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🥋",
                    title = "外縁道場 ＆ 闘技場レベル［AL］調整",
                    subtitle = "現在ベースAL:${computePartyBaseAl(party)} ／ シフト:${state.count(CNT_AL_SHIFT, 0)} ⇒ 実効AL:$al",
                    items = opts
                ) { which ->
                    when (which) {
                        0 -> {
                            val leader = party.firstOrNull() ?: return@show
                            MartialSchoolCatalog.showMartialSchoolWorkshopDialog(context, Sw25Database.getInstance(context), leader) {
                                onUpdated()
                            }
                        }
                        1 -> { state.counters[CNT_AL_SHIFT] = -1; onUpdated() }
                        2 -> { state.counters[CNT_AL_SHIFT] = 0; onUpdated() }
                        3 -> { state.counters[CNT_AL_SHIFT] = 1; onUpdated() }
                        4 -> { state.counters[CNT_AL_SHIFT] = 2; onUpdated() }
                        5 -> onNavigateWorldMap()
                    }
                }
            }
        }
    }

    private fun showOrderAndRegulationLaunchDialog(
        context: Context,
        state: ScenarioRuntimeState,
        party: List<CharacterSheet>,
        al: Int,
        wantBoss: Boolean,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onUpdated: () -> Unit
    ) {
        val candidates = ARENA_ORDERS.filter { it.isBossOrder == wantBoss && al in (it.minAl - 1)..(it.maxAl + 1) }
            .ifEmpty { ARENA_ORDERS.filter { it.isBossOrder == wantBoss } }
        val rk = currentRank(state)
        val hasDog = hasFriendshipBonus(state, "dog")

        val labels = candidates.map { ord ->
            "${ord.title}（推奨AL:${ord.minAl}〜${ord.maxAl}）\n  基本賞金:${ord.baseGoldPerPc}G/人 ｜ 栄光+${ord.baseGlory}点 ｜ 名誉+${ord.baseHonor}点"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = context,
            icon = if (wantBoss) "👑" else "⚔️",
            title = if (wantBoss) "ボスオーダー選択（現在AL:$al）" else "ザコオーダー選択（現在AL:$al）",
            subtitle = "ランク『${rk.name}』賞金倍率:${rk.goldMultiplierPct}%" + if (hasDog) " ＋ ドグ親交ボーナス(+15%＆行動指針看破)！" else "",
            items = labels
        ) { ordIdx ->
            val pickedOrder = candidates.getOrNull(ordIdx) ?: return@show
            val roll1d = Random.nextInt(1, 7)
            val rolledRegIdx = when (roll1d) { 1, 2 -> 0; 3 -> 1; 4 -> 2; 5 -> 3; else -> 4 }
            val aiRoll = Random.nextInt(1, 7)

            fun launchWithReg(regIdx: Int) {
                val reg = REGULATIONS[regIdx.coerceIn(0, 4)]
                state.currentRoomId = "AR_RING"
                state.counters[CNT_PENDING_ORDER_GLORY] = pickedOrder.baseGlory + (state.count(CNT_AL_SHIFT, 0).coerceAtLeast(0) * 4)
                state.counters[CNT_PENDING_ORDER_GOLD] = pickedOrder.baseGoldPerPc
                state.counters[CNT_PENDING_ORDER_HONOR] = pickedOrder.baseHonor
                state.counters[CNT_PENDING_REG_IDX] = reg.index
                state.counters[CNT_PENDING_AI_ROLL] = aiRoll

                val inzolDef = if (hasFriendshipBonus(state, "inzol")) 1 else 0
                val buffAtk = state.count(CNT_NEXT_MATCH_ATK_BUFF, 0)
                val buffDef = state.count(CNT_NEXT_MATCH_DEF_BUFF, 0) + inzolDef
                if (buffAtk > 0 || buffDef > 0) {
                    party.forEach { pc ->
                        val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
                        state.pcStatuses[pc.id] = cur.copy(
                            guideWeaponBuff = cur.guideWeaponBuff || buffAtk > 0,
                            guideArmorBuff = cur.guideArmorBuff || buffDef > 0
                        )
                    }
                }
                state.counters[CNT_NEXT_MATCH_ATK_BUFF] = 0
                state.counters[CNT_NEXT_MATCH_DEF_BUFF] = 0

                val aiHint = if (hasDog || rk.tier >= 3) "\n・敵行動指針(1d6=$aiRoll): ${MONSTER_AI_GUIDELINES_1D6[aiRoll]}" else ""
                state.appendGm(
                    "⚔️ 興行決定！『${pickedOrder.title}』\n" +
                        "・戦場レギュレーション: ${reg.title}（${reg.ruleSummary}）$aiHint"
                )
                onUpdated()
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "bm_arena_match_${pickedOrder.id}",
                        title = "${pickedOrder.title}［${reg.title}］",
                        monsters = pickedOrder.monsters,
                        leaderSwordShards = pickedOrder.swordShards,
                        bmArenaRegulation = reg.code,
                        bmArenaAiRoll = aiRoll
                    )
                )
            }

            if (rk.tier >= 5) {
                val regOpts = (listOf("🎲 1d6ランダム決定（出目$roll1d → ${REGULATIONS[rolledRegIdx].title}）") +
                    REGULATIONS.map { "${it.title}：${it.ruleSummary}" }).toTypedArray()
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🏟",
                    title = "エース以上特権：戦場レギュレーション選択（BM p.175, 182）",
                    subtitle = "ランダム決定または得意な戦場レギュレーションを指名できます。",
                    items = regOpts
                ) { rPick ->
                    launchWithReg(if (rPick == 0) rolledRegIdx else (rPick - 1))
                }
            } else {
                launchWithReg(rolledRegIdx)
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
        if (victory) {
            val rk = currentRank(state)
            val wins = state.addCount(CNT_WINS, 1)
            val streak = state.addCount(CNT_STREAK, 1)
            var baseGlory = state.count(CNT_PENDING_ORDER_GLORY, 15)
            val baseGold = state.count(CNT_PENDING_ORDER_GOLD, 800)
            val baseHonor = state.count(CNT_PENDING_ORDER_HONOR, 15)
            val regIdx = state.count(CNT_PENDING_REG_IDX, 0)
            val infamy = state.count(CNT_INFAMY, 0)

            if (hasFriendshipBonus(state, "neja")) baseGlory += 3
            if (regIdx == 4) baseGlory += 5 // 観客熱狂戦場ボーナス
            if (streak >= 3) baseGlory += 2

            // 〈勝利の紅布〉自動消費チェック
            if (ScenarioPartyHelper.consumeItemIfPresent(context, "bm_glory_itm_victory_banner_charm", "勝利の紅布")) {
                baseGlory += 5
            }

            var pct = rk.goldMultiplierPct + (if (hasFriendshipBonus(state, "dog")) 15 else 0)
            if (infamy >= 100) pct /= 2 else if (infamy >= 50) pct = (pct * 80) / 100
            val finalGoldPerPc = (baseGold * pct) / 100
            val expPerPc = (defeatedLvSum.coerceAtLeast(3) * 110)

            val prevRank = rk
            addGlory(state, baseGlory)
            val newRank = currentRank(state)

            party.forEach { pc ->
                CharacterRepository.recordBattleReward(
                    context = context,
                    sheetId = pc.id,
                    addExp = expPerPc,
                    addMoney = finalGoldPerPc,
                    reason = "闘技場勝利（第${wins}勝・栄光+${baseGlory}）"
                )
                val reloaded = CharacterRepository.loadAll(context).firstOrNull { it.id == pc.id }
                if (reloaded != null) {
                    CharacterRepository.upsert(context, reloaded.copy(honor = reloaded.honor + baseHonor))
                }
            }

            if (hasFriendshipBonus(state, "rachel")) {
                val refreshed = ScenarioPartyHelper.loadActiveParty(context)
                refreshed.forEach { pc ->
                    state.pcStatuses[pc.id] = PcScenarioStatus.fromSheet(pc)
                }
            }

            val rankUpMsg = if (newRank.tier > prevRank.tier) {
                "\n🎊 【闘技場ランク昇格！】『${prevRank.name}』⇒『${newRank.name}』（${newRank.summary}）！"
            } else ""
            val rachelMsg = if (hasFriendshipBonus(state, "rachel")) "\n💚 レイチェルの親交ボーナスにより試合後のHP・MPが完全回復しました！" else ""

            state.appendGm(
                "🏆 闘技場興行に勝利！（通算${wins}勝 ／ ${streak}連勝！）\n" +
                    "・獲得ファイトマネー: 1人 ${finalGoldPerPc}G ／ 経験点 +${expPerPc}EXP ／ 名誉点 +${baseHonor}点\n" +
                    "・獲得栄光点: +${baseGlory}点（交換可能:${state.count(CNT_UNSPENT_GLORY, 0)}点 ／ 累計:${state.count(CNT_TOTAL_GLORY, 0)}点）$rankUpMsg$rachelMsg",
                "🏟 闘技場アナウンス"
            )
        } else {
            state.counters[CNT_STREAK] = 0
            addInfamy(state, 3)
            val refreshed = ScenarioPartyHelper.loadActiveParty(context)
            refreshed.forEach { pc ->
                state.pcStatuses[pc.id] = PcScenarioStatus.fromSheet(pc).copy(
                    currentHp = (pc.maxHp() / 2).coerceAtLeast(1)
                )
            }
            state.appendGm("💦 試合に敗北し救護院へ担ぎ込まれた……（連勝リセット・悪評+3点、救護処置でHP半減復帰）。態勢を整えて再挑戦しよう！")
        }
        ScenarioSaveRepository.saveState(context, state)
    }

    private fun showGloryItemShopDialog(
        context: Context,
        state: ScenarioRuntimeState,
        party: List<CharacterSheet>,
        onUpdated: () -> Unit
    ) {
        val rk = currentRank(state)
        val unspent = state.count(CNT_UNSPENT_GLORY, 0)
        val infamy = state.count(CNT_INFAMY, 0)
        val surcharge = infamy >= 50

        val labels = GLORY_SHOP_ITEMS.map { item ->
            val effCost = if (surcharge) ((item.gloryCost * 120 + 99) / 100) else item.gloryCost
            val reqRankName = ARENA_RANKS.firstOrNull { it.tier == item.minRankTier }?.name ?: "ビギナー"
            val lock = if (rk.tier < item.minRankTier) "🔒[要:$reqRankName] " else "✅ "
            "${lock}〈${item.name}〉（${effCost}栄光点 ｜ ${item.subCategory}）\n  ${item.summary}"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = context,
            icon = "🏆",
            title = "栄光アイテム交換所（全24種・BM pp.184-186）",
            subtitle = "交換可能栄光点: ${unspent}点 ｜ 現在ランク: ${rk.name}" + if (surcharge) "（※悪評50+により交換コスト+20%）" else "",
            items = labels
        ) { idx ->
            val item = GLORY_SHOP_ITEMS.getOrNull(idx) ?: return@show
            val effCost = if (surcharge) ((item.gloryCost * 120 + 99) / 100) else item.gloryCost
            if (rk.tier < item.minRankTier) {
                val reqName = ARENA_RANKS.firstOrNull { it.tier == item.minRankTier }?.name ?: ""
                Toast.makeText(context, "この栄光アイテムの交換にはランク『$reqName』以上が必要です", Toast.LENGTH_LONG).show()
                return@show
            }
            if (unspent < effCost) {
                Toast.makeText(context, "栄光点が不足しています（必要:${effCost}点 / 現在:${unspent}点）", Toast.LENGTH_LONG).show()
                return@show
            }
            if (item.id == "bm_glory_itm_pardon_letter") {
                state.counters[CNT_UNSPENT_GLORY] = unspent - effCost
                val before = state.count(CNT_INFAMY, 0)
                val after = (before - 50).coerceAtLeast(0)
                state.counters[CNT_INFAMY] = after
                state.appendGm("📜 〈興行主の免罪状〉を交換・行使し、悪評点を ${before}点 → ${after}点 に消去しました！")
                onUpdated()
                return@show
            }

            val pcNames = party.map { "${it.characterName}（${it.partyRoleBadge()}）に授与する" }.toTypedArray()
            StyledChoiceDialog.show(
                ctx = context,
                icon = "🎁",
                title = "〈${item.name}〉を受け取るPCを選択",
                subtitle = "消費栄光点: ${effCost}点",
                items = pcNames
            ) { pcIdx ->
                val targetPc = party.getOrNull(pcIdx) ?: return@show
                state.counters[CNT_UNSPENT_GLORY] = unspent - effCost
                val newInv = RaxiaWorldRepository.addInventoryItem(
                    targetPc.ownedInventory.toMutableList(),
                    item.id,
                    item.name,
                    item.kind,
                    item.subCategory,
                    0,
                    1
                )
                val updatedPc = targetPc.copy(
                    ownedInventory = newInv,
                    honorItems = targetPc.honorItems + HonorItemEntry("闘技場栄光品：〈${item.name}〉(${effCost}栄光)", 0)
                )
                CharacterRepository.upsert(context, updatedPc)
                state.appendGm("🏆 ${targetPc.characterName} が栄光点 ${effCost}点 と引き換えに栄光アイテム〈${item.name}〉を獲得しました！（残栄光:${unspent - effCost}点）")
                Toast.makeText(context, "🏆 〈${item.name}〉を ${targetPc.characterName} の所持品に追加しました！", Toast.LENGTH_LONG).show()
                onUpdated()
            }
        }
    }

    private fun addGlory(state: ScenarioRuntimeState, delta: Int) {
        if (delta <= 0) return
        state.addCount(CNT_TOTAL_GLORY, delta)
        state.addCount(CNT_UNSPENT_GLORY, delta)
    }

    private fun addInfamy(state: ScenarioRuntimeState, rawDelta: Int) {
        val red = if (hasFriendshipBonus(state, "rachel")) 1 else 0
        val eff = (rawDelta - red).coerceAtLeast(0)
        if (eff > 0) state.addCount(CNT_INFAMY, eff)
    }

    private fun grantGoldToAllParty(context: Context, goldPerPc: Int, reason: String) {
        if (goldPerPc <= 0) return
        ScenarioPartyHelper.loadActiveParty(context).forEach { pc ->
            CharacterRepository.recordBattleReward(context, pc.id, 0, goldPerPc, reason)
        }
    }
}
