package com.example.sw25floating.scenario

import android.content.Context
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.random.Random

/**
 * 『ソード・ワールド2.5 サプリメント グリフォンロード ―黄金のキャラバン―』完全準拠キャンペーン＆ルールエンジン
 *
 * - 第1部 追加ルール完全実装（pp.3-16）:
 *   1. ソロプレイ（1PC）開始ボーナス（冒険者Lv3未満時、ファイター1Lv相当＝+1,000EXP付与）
 *   2. チャレンジ＆ボーナスチャレンジ（★複数参加可・物理/魔法ダメージ・疲労/金銭代償・報酬頭割り）
 *   3. 疲労点（最大HP・最大MPを疲労点と同値減少［0で即死警告］、3h睡眠ごとに冒険者Lv点回復［1日最大6h］、
 *      〈ヴィゴラスハーブ〉-2点［10分・1日1回］＆〈ヴィゴラスタブレット〉-4点［主動作・1日1回・併用で計6点/日］）
 *   4. バトルギミック全25種（pp.126-131）＆戦闘中インタラクティブ発動連動
 *   5. プラトーン完全版（ベース：攻2/防4/生=AdvLv/精=AdvLv/HP20/MP10 ＋ ユニーク10名＆成長後4種＋汎用6種＝全20データ、
 *      前衛最大3・後衛最大3・後衛<=前衛、前衛は全6能力加算／後衛は攻・防を除き加算＋後衛専用能力解放、
 *      全9兵種36種プラトーン装備［同名装備重複非累積］、戦後10分全快、退却修復＝現在話数×200G）
 * - 第2部 ストーリーキャンペーン完全収録（pp.17-120）:
 *   オープニング『月無き夜の旅立ち』＋ 第1話〜第12話全話 ＋ エンディング（真黒幕3設問・ワリム最終決戦・End A / End B / 完全救済True END＋ニオ贖罪エピローグ）
 * - 第3部 データ完全実装（pp.121-143）:
 *   黄金呪刻術（Bランク必筋1〜10:呪刻点2/500G/修理250G、必筋11〜20:呪刻点3/1,500G/修理500G、〈紅金〉必筋個数強化で最大呪刻点+1＆減少表1d+1、
 *   呪刻点1以上で魔法の武器扱い、【瞬撃の呪刻】【萌芽の呪刻】【強者喰いの呪刻】＆呪刻点減少表1d6）
 */
object GriffonRoadCampaignEngine {

    const val SCENARIO_ID = "griffon_road_caravan_campaign"
    const val KV_PLATOON_STATE = "sw25_griffon_platoon_v2"
    const val KV_LEGACY_PLATOON_STATE = "sw25_griffon_platoon_v1"
    const val KV_CUSTOM_GOLD_ENCHANTS = "sw25_griffon_gold_enchants_v1"

    val AURELM_REGIONS = setOf(
        "aurelm_zelgafort",
        "aurelm_dadoami",
        "aurelm_caravan_camp",
        "aurelm_ailia_aliia",
        "aurelm_ruduk",
        "aurelm_martias",
        "aurelm_nazalea",
        "aurelm_goldran_peak"
    )

    val AURELM_CARAVAN_MAP_SPEC = DungeonFloorSpec(
        floorId = "aurelm_caravan_trail_full",
        title = "オーレルム地方・“黄金のキャラバン”全18拠点キャンペーンルート",
        rooms = listOf(
            DungeonRoomNode("GR_MAKAB", "OP/ED", "隠されたオアシス「マカブ」（無貌の女神の神殿）", 65, 520, "🏜", environment = "自然"),
            DungeonRoomNode("GR_ZELGA", "Ep1", "砦町ゼルガフォート（地下水路）", 175, 520, "🏰"),
            DungeonRoomNode("GR_BALSAGO", "Ep2", "市場町バルサゴ（ユシフ黄金呪刻工房）", 260, 630, "🔨"),
            DungeonRoomNode("GR_ABASHIRA", "Ep3A", "アバシーラの村", 335, 450, "🌾", environment = "自然"),
            DungeonRoomNode("GR_DADOAMI", "Ep3B", "時計塔の街ダドワミ（魔域5区画）", 410, 520, "🕰"),
            DungeonRoomNode("GR_CAMP", "本隊", "“黄金のキャラバン”野営地", 495, 630, "🦅", environment = "自然"),
            DungeonRoomNode("GR_HUMA", "Ep4A", "無法都市ヒューマ（ヘキマ邸）", 470, 340, "🎲"),
            DungeonRoomNode("GR_NUI", "Ep4B", "ヌイ高弟の遺跡", 560, 340, "🏛", isDarkZone = true),
            DungeonRoomNode("GR_AILIA", "Ep5A", "双子河港アイリア＆アリイア", 615, 520, "⛵", environment = "自然"),
            DungeonRoomNode("GR_NEJD", "Ep5B", "プレジピオ＆ネジュドナジュ（サヤリの家）", 665, 660, "🌙"),
            DungeonRoomNode("GR_SUNSHINE", "Ep6", "サンシャイン駅（廃坑道Lv1〜4・魔動炉）", 715, 390, "🚂", isDarkZone = true),
            DungeonRoomNode("GR_RUDUK", "Ep7", "ルードゥーク（グリフォン営巣地）", 745, 565, "🪺", environment = "自然"),
            DungeonRoomNode("GR_3RUINS", "Ep8A", "近郊3遺跡（マシャリキ・クッシーニ・マグハリ）", 810, 340, "📜", isDarkZone = true),
            DungeonRoomNode("GR_MARTIAS", "Ep8B", "“太陽王国”マーティアス大聖堂", 835, 470, "☀️"),
            DungeonRoomNode("GR_QUAHERI", "Ep9", "塩の町クワヘリ（バイソン狩猟祭・下町アジト）", 855, 650, "🦬"),
            DungeonRoomNode("GR_TRIFA", "Ep11A", "河辺の町トリファ（名工ノルハン工房）", 915, 575, "⚒"),
            DungeonRoomNode("GR_NAZALEA", "Ep11B", "“流水の都”ナザレア大灯台＆星域の荒野", 945, 430, "✨", isDarkZone = true),
            DungeonRoomNode("GR_SNOWPEAK", "Ep12", "“黄金竜の縄張り”雪峰＆山小屋", 145, 330, "🐉", environment = "自然")
        ),
        edges = listOf(
            DungeonDoorEdge("g1", "GR_MAKAB", "GR_ZELGA", "ゼルガ砂漠7日路"),
            DungeonDoorEdge("g2", "GR_ZELGA", "GR_BALSAGO", "近郊街道"),
            DungeonDoorEdge("g3", "GR_BALSAGO", "GR_ABASHIRA", "平原街道"),
            DungeonDoorEdge("g4", "GR_ABASHIRA", "GR_DADOAMI", "時計塔街道"),
            DungeonDoorEdge("g5", "GR_DADOAMI", "GR_CAMP", "キャラバン合流"),
            DungeonDoorEdge("g6", "GR_CAMP", "GR_HUMA", "ディクシャ護衛路"),
            DungeonDoorEdge("g7", "GR_CAMP", "GR_NUI", "ルドラ調査路"),
            DungeonDoorEdge("g8", "GR_CAMP", "GR_AILIA", "東平原路"),
            DungeonDoorEdge("g9", "GR_AILIA", "GR_NEJD", "ゴード大河渡河・馬車20G"),
            DungeonDoorEdge("g10", "GR_NEJD", "GR_SUNSHINE", "鉄道連絡路"),
            DungeonDoorEdge("g11", "GR_SUNSHINE", "GR_RUDUK", "山麓街道"),
            DungeonDoorEdge("g12", "GR_RUDUK", "GR_3RUINS", "3遺跡調査路"),
            DungeonDoorEdge("g13", "GR_3RUINS", "GR_MARTIAS", "地下鉄道坑"),
            DungeonDoorEdge("g14", "GR_RUDUK", "GR_MARTIAS", "王都本線"),
            DungeonDoorEdge("g15", "GR_MARTIAS", "GR_QUAHERI", "南東塩湖路"),
            DungeonDoorEdge("g16", "GR_QUAHERI", "GR_TRIFA", "河岸街道"),
            DungeonDoorEdge("g17", "GR_TRIFA", "GR_NAZALEA", "水上運河"),
            DungeonDoorEdge("g18", "GR_NAZALEA", "GR_SNOWPEAK", "グリフォン遠征路"),
            DungeonDoorEdge("g19", "GR_SNOWPEAK", "GR_MAKAB", "故郷帰還路")
        )
    )

    // =========================================================================
    // 1. プラトーン装備 全9兵種36種カタログ（Book p.134 完全準拠）
    // =========================================================================
    data class PlatoonGearSpec(
        val id: String,
        val name: String,
        val role: String,
        val price: Int,
        val summary: String,
        val frontOnly: Boolean = false,
        val backOnly: Boolean = false,
        val atkMod: Int = 0,
        val defMod: Int = 0,
        val vitResMod: Int = 0,
        val mndResMod: Int = 0,
        val hpMod: Int = 0,
        val mpMod: Int = 0,
        val healBonus: Int = 0,
        val magicDmgBonus: Int = 0,
        val rangedDmgBonus: Int = 0,
        val mpCostReduce: Int = 0,
        val monsterLoreFixed: Int = 0,
        val monsterLoreWeakness: Boolean = false,
        val sageCheckBonus: Int = 0,
        val scoutCheckBonus: Int = 0,
        val stealthCheckBonus: Int = 0,
        val herbHealBonus: Int = 0,
        val openingAoeDmg: Int = 0,
        val fieldEnchantHalfCost: Boolean = false,
        val fieldEnchantExtraDmg: Int = 0
    )

    val ALL_PLATOON_GEARS: List<PlatoonGearSpec> = listOf(
        // 戦兵 (4)
        PlatoonGearSpec("gr_plt_warrior_sword", "戦兵の剣", "戦兵", 300, "攻撃力+1", atkMod = 1),
        PlatoonGearSpec("gr_plt_warrior_shield", "戦兵の盾", "戦兵", 300, "防護点+1", defMod = 1),
        PlatoonGearSpec("gr_plt_warrior_armor", "戦兵の大鎧", "戦兵", 1000, "前衛時：最大HP+5・防護点+1", frontOnly = true, hpMod = 5, defMod = 1),
        PlatoonGearSpec("gr_plt_warrior_greatsword", "戦兵の大剣", "戦兵", 2000, "前衛時：攻撃力+3・防護点-1", frontOnly = true, atkMod = 3, defMod = -1),
        // 神徒 (4)
        PlatoonGearSpec("gr_plt_acolyte_symbol", "神徒の聖印", "神徒", 500, "最大MP+3", mpMod = 3),
        PlatoonGearSpec("gr_plt_acolyte_robe", "神徒の法衣", "神徒", 800, "精神抵抗+1", mndResMod = 1),
        PlatoonGearSpec("gr_plt_acolyte_staff", "神徒の錫杖", "神徒", 1500, "HP回復能力の回復量+2", healBonus = 2),
        PlatoonGearSpec("gr_plt_acolyte_ring", "神徒の指輪", "神徒", 2400, "MP消費能力の消費MP-1（最低1）", mpCostReduce = 1),
        // 術徒 (4)
        PlatoonGearSpec("gr_plt_mage_wand", "術徒の杖", "術徒", 500, "魔法ダメージ能力+1", magicDmgBonus = 1),
        PlatoonGearSpec("gr_plt_mage_hat", "術徒の帽子", "術徒", 1000, "魔物知識判定2d+6（弱点不可）", monsterLoreFixed = 6, monsterLoreWeakness = false),
        PlatoonGearSpec("gr_plt_mage_robe", "術徒の法衣", "術徒", 2000, "最大MP+5・魔法ダメージ能力+2", mpMod = 5, magicDmgBonus = 2),
        PlatoonGearSpec("gr_plt_mage_ring", "術徒の指輪", "術徒", 2400, "MP消費能力の消費MP-1（最低1）", mpCostReduce = 1),
        // 銃手 (4)
        PlatoonGearSpec("gr_plt_gunner_cloak", "銃手のマント", "銃手", 500, "後衛時：最大HP+5", backOnly = true, hpMod = 5),
        PlatoonGearSpec("gr_plt_gunner_bandolier", "銃手の弾帯", "銃手", 800, "最大MP+4", mpMod = 4),
        PlatoonGearSpec("gr_plt_gunner_bayonet", "銃手の銃剣", "銃手", 800, "前衛時：攻撃力+1・防護点+1", frontOnly = true, atkMod = 1, defMod = 1),
        PlatoonGearSpec("gr_plt_gunner_rifle", "銃手の銃", "銃手", 1800, "後衛時：遠隔物理ダメージ+2", backOnly = true, rangedDmgBonus = 2),
        // 学徒 (4)
        PlatoonGearSpec("gr_plt_scholar_glasses", "学徒の眼鏡", "学徒", 300, "チャレンジ中セージ判定+1", sageCheckBonus = 1),
        PlatoonGearSpec("gr_plt_scholar_bag", "学徒の鞄", "学徒", 600, "薬草回復量+3＆3分に短縮", herbHealBonus = 3),
        PlatoonGearSpec("gr_plt_scholar_book", "学徒の本", "学徒", 1000, "魔物知識判定2d+7（弱点可）", monsterLoreFixed = 7, monsterLoreWeakness = true),
        PlatoonGearSpec("gr_plt_scholar_hat", "学徒の帽子", "学徒", 1500, "生命・精神抵抗+1", vitResMod = 1, mndResMod = 1),
        // 隠密 (5)
        PlatoonGearSpec("gr_plt_stealth_cloak", "隠密の外套", "隠密", 300, "防護点+1", defMod = 1),
        PlatoonGearSpec("gr_plt_stealth_dagger", "隠密の短剣", "隠密", 300, "攻撃力+1", atkMod = 1),
        PlatoonGearSpec("gr_plt_stealth_tools", "隠密の道具袋", "隠密", 500, "チャレンジ中スカウト判定+1", scoutCheckBonus = 1),
        PlatoonGearSpec("gr_plt_stealth_mask", "隠密の覆面", "隠密", 800, "チャレンジ中隠密判定+2", stealthCheckBonus = 2),
        PlatoonGearSpec("gr_plt_stealth_garb", "隠密の忍び装束", "隠密", 1800, "攻撃力+1・防護点+1・最大HP+3", atkMod = 1, defMod = 1, hpMod = 3),
        // 狩人 (4)
        PlatoonGearSpec("gr_plt_hunter_bow", "狩人の弓", "狩人", 300, "攻撃力+1", atkMod = 1),
        PlatoonGearSpec("gr_plt_hunter_cloak", "狩人の外套", "狩人", 600, "生命抵抗+1", vitResMod = 1),
        PlatoonGearSpec("gr_plt_hunter_quiver", "狩人の矢筒", "狩人", 1200, "1日の最初の戦闘開始時に敵全体へ2点確定D", openingAoeDmg = 2),
        PlatoonGearSpec("gr_plt_hunter_greatbow", "狩人の大弓", "狩人", 1800, "攻撃力+2", atkMod = 2),
        // 従騎 (4)
        PlatoonGearSpec("gr_plt_squire_chain", "従騎の鎖帷子", "従騎", 500, "防護点+1", defMod = 1),
        PlatoonGearSpec("gr_plt_squire_claw", "従騎の鋼爪", "従騎", 500, "攻撃力+1", atkMod = 1),
        PlatoonGearSpec("gr_plt_squire_saddle", "従騎の鞍", "従騎", 1200, "最大HP+8", hpMod = 8),
        PlatoonGearSpec("gr_plt_squire_barding", "従騎の装甲", "従騎", 2000, "防護点+2・最大HP+5", defMod = 2, hpMod = 5),
        // 黄金呪刻師 (3)
        PlatoonGearSpec("gr_plt_enchanter_apron", "呪刻師の前掛け", "黄金呪刻師", 600, "防護点+1・精神抵抗+1", defMod = 1, mndResMod = 1),
        PlatoonGearSpec("gr_plt_enchanter_gloves", "呪刻師の手袋", "黄金呪刻師", 1200, "戦場呪刻の消費金額半減（50G/100G）", fieldEnchantHalfCost = true),
        PlatoonGearSpec("gr_plt_enchanter_mallet", "呪刻師の小槌", "黄金呪刻師", 2400, "戦場呪刻の物理Dさらに+1", fieldEnchantExtraDmg = 1)
    )

    fun findPlatoonGear(id: String): PlatoonGearSpec? = ALL_PLATOON_GEARS.firstOrNull { it.id == id }

    // =========================================================================
    // 2. プラトーンメンバー全20データ（ユニーク10名＋成長後4種＋汎用6種：pp.122-125）
    // =========================================================================
    data class PlatoonMemberSpec(
        val id: String,
        val baseName: String,
        val roles: List<String>,      // 例: listOf("戦兵", "神徒")
        val defaultLine: String,      // "front" | "back"
        val hireCostG: Int,           // 0 = シナリオ加入専用
        val episodeWageG: Int,        // 0 = 無償同行
        val atkMod: Int,
        val defMod: Int,
        val vitMod: Int,
        val mndMod: Int,
        val hpMod: Int,
        val mpMod: Int,
        val grownAtkMod: Int = atkMod,
        val grownDefMod: Int = defMod,
        val grownVitMod: Int = vitMod,
        val grownMndMod: Int = mndMod,
        val grownHpMod: Int = hpMod,
        val grownMpMod: Int = mpMod,
        val joinEpisode: Int,
        val abilityLabel: String,
        val grownAbilityLabel: String = abilityLabel,
        val summary: String,
        var unlocked: Boolean = false,
        var freeContract: Boolean = false,
        var awakened: Boolean = false,
        var activeLine: String = "none", // "front" | "back" | "none"
        var equippedGearId: String = "",
        var isDown: Boolean = false
    ) {
        val displayName: String
            get() = if (awakened) "${baseName}（成長後）" else baseName

        val roleLabel: String
            get() = roles.joinToString("・")

        fun curAtk(depressedZero: Boolean = false): Int = if (depressedZero) 0 else if (awakened) grownAtkMod else atkMod
        fun curDef(depressedZero: Boolean = false): Int = if (depressedZero) 0 else if (awakened) grownDefMod else defMod
        fun curVit(depressedZero: Boolean = false): Int = if (depressedZero) 0 else if (awakened) grownVitMod else vitMod
        fun curMnd(depressedZero: Boolean = false): Int = if (depressedZero) 0 else if (awakened) grownMndMod else mndMod
        fun curHp(depressedZero: Boolean = false): Int = if (depressedZero) 0 else if (awakened) grownHpMod else hpMod
        fun curMp(depressedZero: Boolean = false): Int = if (depressedZero) 0 else if (awakened) grownMpMod else mpMod
        fun curAbility(): String = if (awakened) grownAbilityLabel else abilityLabel

        fun gearDisplayName(): String {
            val g = findPlatoonGear(equippedGearId) ?: return "装備なし"
            return "〈${g.name}〉(${g.summary})"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("unlocked", unlocked)
            put("freeContract", freeContract)
            put("awakened", awakened)
            put("activeLine", activeLine)
            put("equippedGearId", equippedGearId)
            put("isDown", isDown)
        }
    }

    data class PlatoonAggregateStats(
        val activeMembers: List<PlatoonMemberSpec>,
        val frontCount: Int,
        val backCount: Int,
        val totalAtk: Int,
        val totalDef: Int,
        val totalVitRes: Int,
        val totalMndRes: Int,
        val maxHp: Int,
        val maxMp: Int,
        val healPerAction: Int,
        val healMpCost: Int,
        val healAllCapable: Boolean,
        val magicBlastDmg: Int,
        val magicBlastMpCost: Int,
        val magicBlastElem: String,
        val sniperBackActive: Boolean,
        val sniperDmg: Int,
        val whirlwindSplitActive: Boolean,
        val fieldEnchantTier: Int,       // 0=なし, 1=戦場呪刻(+2/100G), 2=戦場呪刻・極(+4/200G)
        val fieldEnchantCostG: Int,
        val fieldEnchantDmgBonus: Int,
        val hasArnabSupport: Boolean,
        val hasGriffonCover: Boolean,
        val griffonCoverMaxCount: Int,
        val hasHarisProvoke: Boolean,
        val sayariEndTurnRegen: Int,
        val openingQuiverAoeDmg: Int,
        val monsterLoreFixed: Int,
        val monsterLoreCanWeak: Boolean,
        val scoutFixedCheck: Int,
        val sageFixedCheck: Int,
        val mpCostReduction: Int
    ) {
        fun memberSummaryNames(): String =
            activeMembers.joinToString("・") { "${it.displayName}[${if (it.activeLine == "front") "前" else "後"}]" }
    }

    private fun defaultPlatoonRoster(griffonName: String): List<PlatoonMemberSpec> = listOf(
        // ユニーク10名（うち4名は成長後データを内包：pp.122-124）
        PlatoonMemberSpec(
            id = "plt_ulrisa",
            baseName = "ウルリサ",
            roles = listOf("戦兵", "神徒"),
            defaultLine = "front",
            hireCostG = 0, episodeWageG = 0,
            atkMod = 1, defMod = 2, vitMod = 0, mndMod = 1, hpMod = 7, mpMod = 3,
            grownAtkMod = 1, grownDefMod = 3, grownVitMod = 1, grownMndMod = 2, grownHpMod = 14, grownMpMod = 6,
            joinEpisode = 2,
            abilityLabel = "▶【癒し】MP3：味方1体のHPを「5+冒険者Lv」回復",
            grownAbilityLabel = "▶【慈愛】MP5（倍加で任意数）：射程30m・HPを「12+冒険者Lv」回復",
            summary = "テケルロコを信じる双子の妹戦士（第9話バイソン狩猟祭を経て『成長後』へ覚醒）"
        ),
        PlatoonMemberSpec(
            id = "plt_sauril",
            baseName = "サウリル",
            roles = listOf("術徒", "隠密"),
            defaultLine = "back",
            hireCostG = 0, episodeWageG = 0,
            atkMod = 1, defMod = 0, vitMod = 0, mndMod = 1, hpMod = 5, mpMod = 7,
            grownAtkMod = 1, grownDefMod = 1, grownVitMod = 0, grownMndMod = 2, grownHpMod = 8, grownMpMod = 14,
            joinEpisode = 2,
            abilityLabel = "▶【断空魔法】MP7：敵1体に「6+冒険者Lv」点の断空魔法ダメージ",
            grownAbilityLabel = "▶【超断空魔法】MP6：敵1体に「9+冒険者Lv」点の断空魔法ダメージ",
            summary = "真語魔法と隠密術を操る双子の姉（第9話バイソン狩猟祭を経て『成長後』へ覚醒）"
        ),
        PlatoonMemberSpec(
            id = "plt_griffon_cub",
            baseName = "ゴールデングリフォンの子供「$griffonName」",
            roles = listOf("従騎"),
            defaultLine = "front",
            hireCostG = 0, episodeWageG = 0,
            atkMod = 2, defMod = 2, vitMod = 1, mndMod = 0, hpMod = 10, mpMod = 0,
            grownAtkMod = 3, grownDefMod = 3, grownVitMod = 2, grownMndMod = 1, grownHpMod = 20, grownMpMod = 0,
            joinEpisode = 2,
            abilityLabel = "≫△【鷲獅子の献身】味方1人を《かばうⅠ》（1R1回）",
            grownAbilityLabel = "≫△【鷲獅子の守護】味方3人まで1R最大3回《かばうⅠ》",
            summary = "「翼の友」の絆で結ばれた黄金の仔グリフォン（第8話冒頭で『成長後』へ覚醒）"
        ),
        PlatoonMemberSpec(
            id = "plt_shivanika",
            baseName = "シヴァニカ",
            roles = listOf("銃手"),
            defaultLine = "back",
            hireCostG = 1200, episodeWageG = 240,
            atkMod = 2, defMod = -1, vitMod = 0, mndMod = 1, hpMod = 5, mpMod = 5,
            joinEpisode = 4,
            abilityLabel = "○【狙撃手】後衛配置時、MP1消費で射程30m射撃（シヴァニカの攻撃力+2を加算）",
            summary = "ヒューマの豪商ヘキマ・オーマに仕えるルーンフォーク銃手メイド（第4話ヒューマ護衛で無償派遣）"
        ),
        PlatoonMemberSpec(
            id = "plt_kadea",
            baseName = "カデア・オーマ",
            roles = listOf("隠密", "狩人"),
            defaultLine = "front",
            hireCostG = 1200, episodeWageG = 240,
            atkMod = 1, defMod = 1, vitMod = 1, mndMod = 0, hpMod = 5, mpMod = 2,
            joinEpisode = 4,
            abilityLabel = "○【遺跡荒らしの勘】チャレンジのスカウト技巧/運動/観察判定を「2d+7」で代行可",
            summary = "遺跡探求に情熱を燃やすオーマ家の青年（第4話ヌイ遺跡探索で本人志願により無償加入）"
        ),
        PlatoonMemberSpec(
            id = "plt_yazan",
            baseName = "ヤザン",
            roles = listOf("戦兵", "狩人"),
            defaultLine = "front",
            hireCostG = 1500, episodeWageG = 300,
            atkMod = 2, defMod = 2, vitMod = 1, mndMod = 0, hpMod = 10, mpMod = 3,
            joinEpisode = 5,
            abilityLabel = "○【旋風陣】後衛配置時、プラトーン通常攻撃の確定ダメージを敵最大3体へ任意割振可",
            summary = "サヤリを知るエルフの熟練戦士（第5話ネジュドナジュ防衛で合流、第6話は必須同行）"
        ),
        PlatoonMemberSpec(
            id = "plt_haris",
            baseName = "ハリス・レイハーン",
            roles = listOf("神徒", "戦兵"),
            defaultLine = "front",
            hireCostG = 0, episodeWageG = 0,
            atkMod = 1, defMod = 3, vitMod = 1, mndMod = 1, hpMod = 15, mpMod = 6,
            joinEpisode = 6,
            abilityLabel = "≫【挑発】1R1回、敵1体の攻撃対象をプラトーンへ誘導する",
            summary = "サンシャイン駅の誠実なメリア神殿騎士（第6話・第8話で共闘同行）"
        ),
        PlatoonMemberSpec(
            id = "plt_fadiya",
            baseName = "ファディヤ",
            roles = listOf("黄金呪刻師"),
            defaultLine = "front",
            hireCostG = 0, episodeWageG = 0,
            atkMod = 0, defMod = 1, vitMod = 0, mndMod = 2, hpMod = 3, mpMod = 3,
            grownAtkMod = 0, grownDefMod = 2, grownVitMod = 1, grownMndMod = 2, grownHpMod = 6, grownMpMod = 6,
            joinEpisode = 7,
            abilityLabel = "≫【戦場呪刻】前衛時100G消費：味方武器を魔法の武器化＆物理D+2（1R3回）",
            grownAbilityLabel = "≫【戦場呪刻・極】前衛時200G消費：味方武器を魔法の武器化＆物理D+4（1R3回）",
            summary = "黄金呪刻の才を持つエルフ少女（第6話救出・第7話加入、第11話ノルハン入門を経て第12話『成長後』へ覚醒）"
        ),
        PlatoonMemberSpec(
            id = "plt_arnab",
            baseName = "アルナブ",
            roles = listOf("術徒", "学徒"),
            defaultLine = "back",
            hireCostG = 2000, episodeWageG = 400,
            atkMod = -1, defMod = -1, vitMod = 0, mndMod = 2, hpMod = 3, mpMod = 9,
            joinEpisode = 7,
            abilityLabel = "▶【抗魔の援護】MP1／▶【勇猛の援護】MP3／▶【炎武器の援護】MP4（味方1体に補助魔法付与）",
            summary = "ルードゥーク滞在中の11歳タビット魔術師（第7話で合流）"
        ),
        PlatoonMemberSpec(
            id = "plt_sayari",
            baseName = "サヤリ",
            roles = listOf("神徒", "黄金呪刻師"),
            defaultLine = "back",
            hireCostG = 0, episodeWageG = 0,
            atkMod = 1, defMod = 1, vitMod = 2, mndMod = 2, hpMod = 0, mpMod = 0,
            joinEpisode = 9,
            abilityLabel = "○【月神の抱擁】手番終了時プラトーンHP5回復（ウルリサorサウリル同時編成時は10回復）",
            summary = "ウルリサとサウリルの母にして熟練の黄金呪刻師（第8話救出・第9話加入、第10話終盤〜第12話まで離脱）"
        ),
        // 汎用プラトーン6種（各雇用1,000G／1話報酬200G、第4話キャラバン合流以降雇用可能：p.125）
        PlatoonMemberSpec(
            id = "plt_gen_mercenary",
            baseName = "キャラバンの傭兵",
            roles = listOf("戦兵"),
            defaultLine = "front",
            hireCostG = 1000, episodeWageG = 200,
            atkMod = 2, defMod = 2, vitMod = 1, mndMod = 1, hpMod = 10, mpMod = 0,
            joinEpisode = 4,
            abilityLabel = "常時：高い攻撃力(+2)・防護点(+2)・HP(+10)で前衛を支える",
            summary = "黄金のキャラバンと行動を共にする屈強な汎用前衛戦兵（雇用1,000G）"
        ),
        PlatoonMemberSpec(
            id = "plt_gen_priest",
            baseName = "キャラバンの司祭",
            roles = listOf("神徒"),
            defaultLine = "back",
            hireCostG = 1000, episodeWageG = 200,
            atkMod = 0, defMod = 1, vitMod = 1, mndMod = 1, hpMod = 3, mpMod = 3,
            joinEpisode = 4,
            abilityLabel = "▶【回復魔法】MP3：味方1体のHPを「4+冒険者Lv」点回復する",
            summary = "キャラバンの移動祭壇に連なる汎用神徒（雇用1,000G）"
        ),
        PlatoonMemberSpec(
            id = "plt_gen_spy",
            baseName = "キャラバンの密偵",
            roles = listOf("隠密"),
            defaultLine = "front",
            hireCostG = 1000, episodeWageG = 200,
            atkMod = 1, defMod = 1, vitMod = 0, mndMod = 0, hpMod = 5, mpMod = 0,
            joinEpisode = 4,
            abilityLabel = "○【仕事人】チャレンジ中のスカウト判定を「2d+5」で代行可",
            summary = "斥候・罠調べを得意とする汎用隠密メンバー（雇用1,000G）"
        ),
        PlatoonMemberSpec(
            id = "plt_gen_scholar",
            baseName = "キャラバンの学士",
            roles = listOf("学徒"),
            defaultLine = "back",
            hireCostG = 1000, episodeWageG = 200,
            atkMod = 0, defMod = 0, vitMod = 0, mndMod = 0, hpMod = 0, mpMod = 5,
            joinEpisode = 4,
            abilityLabel = "○【知の司】セージ知識判定「2d+5」（前衛時+2）＆ ○【解読者】古代語解読補助",
            summary = "古文書や遺跡知識に通じた汎用学徒メンバー（雇用1,000G）"
        ),
        PlatoonMemberSpec(
            id = "plt_gen_mage",
            baseName = "キャラバンの魔法士",
            roles = listOf("術徒"),
            defaultLine = "back",
            hireCostG = 1000, episodeWageG = 200,
            atkMod = 0, defMod = 0, vitMod = 0, mndMod = 1, hpMod = 0, mpMod = 6,
            joinEpisode = 4,
            abilityLabel = "▶【光の矢】MP5：敵1体に「5+冒険者Lv」点の純エネルギー魔法ダメージ",
            summary = "純エネルギー属性の攻撃魔法を放つ汎用術徒メンバー（雇用1,000G）"
        ),
        PlatoonMemberSpec(
            id = "plt_gen_herbalist",
            baseName = "キャラバンの薬師",
            roles = listOf("狩人"),
            defaultLine = "back",
            hireCostG = 1000, episodeWageG = 200,
            atkMod = 1, defMod = 0, vitMod = 1, mndMod = 1, hpMod = 3, mpMod = 3,
            joinEpisode = 4,
            abilityLabel = "○【薬の司】プラトーンが薬草・ポーションを使用する際の回復量+5点",
            summary = "野草と応急手当に長けた汎用狩人メンバー（雇用1,000G）"
        )
    )

    fun loadPlatoonRoster(context: Context, state: ScenarioRuntimeState? = null): List<PlatoonMemberSpec> =
        loadPlatoonRosterFromDb(Sw25Database.getInstance(context))

    fun loadPlatoonRosterFromDb(db: Sw25Database): List<PlatoonMemberSpec> {
        val gName = db.getKv("sw25_griffon_wing_friend_name", "グハーフラ")
        val base = defaultPlatoonRoster(gName)
        val rawV2 = db.getKv(KV_PLATOON_STATE, "")
        val raw = if (rawV2.isNotBlank()) rawV2 else db.getKv(KV_LEGACY_PLATOON_STATE, "{}")
        try {
            val mapObj = JSONObject(raw)
            for (m in base) {
                val saved = mapObj.optJSONObject(m.id) ?: continue
                m.unlocked = saved.optBoolean("unlocked", m.unlocked)
                m.freeContract = saved.optBoolean("freeContract", m.freeContract)
                m.awakened = saved.optBoolean("awakened", m.awakened)
                m.activeLine = saved.optString("activeLine", m.activeLine)
                m.equippedGearId = saved.optString("equippedGearId", "")
                m.isDown = saved.optBoolean("isDown", false)
            }
        } catch (_: Exception) {
        }
        return base
    }

    fun savePlatoonRoster(context: Context, roster: List<PlatoonMemberSpec>) {
        savePlatoonRosterToDb(Sw25Database.getInstance(context), roster)
    }

    fun savePlatoonRosterToDb(db: Sw25Database, roster: List<PlatoonMemberSpec>) {
        val obj = JSONObject()
        roster.forEach { obj.put(it.id, it.toJson()) }
        db.setKv(KV_PLATOON_STATE, obj.toString())
    }

    fun unlockPlatoonMembers(context: Context, ids: List<String>, freeContract: Boolean = true) {
        val roster = loadPlatoonRoster(context)
        var frontCnt = roster.count { it.activeLine == "front" }
        var backCnt = roster.count { it.activeLine == "back" }
        for (m in roster) {
            if (m.id in ids) {
                val firstUnlock = !m.unlocked
                m.unlocked = true
                if (freeContract) m.freeContract = true
                if (firstUnlock) {
                    if (m.defaultLine == "front" && frontCnt < 3 && (frontCnt + backCnt) < 6) {
                        m.activeLine = "front"
                        frontCnt++
                    } else if (m.defaultLine == "back" && backCnt < 3 && backCnt < frontCnt && (frontCnt + backCnt) < 6) {
                        m.activeLine = "back"
                        backCnt++
                    } else if (frontCnt < 3 && (frontCnt + backCnt) < 6) {
                        m.activeLine = "front"
                        frontCnt++
                    }
                }
            }
        }
        savePlatoonRoster(context, roster)
    }

    fun awakenPlatoonMembers(context: Context, ids: List<String>) {
        val roster = loadPlatoonRoster(context)
        roster.filter { it.id in ids }.forEach {
            it.unlocked = true
            it.awakened = true
        }
        savePlatoonRoster(context, roster)
    }

    fun computePlatoonAggregateFromDb(
        db: Sw25Database,
        advLv: Int = 4,
        ep9UlrisaDepressed: Boolean = false
    ): PlatoonAggregateStats {
        val active = loadPlatoonRosterFromDb(db).filter {
            it.unlocked && !it.isDown && it.activeLine in setOf("front", "back")
        }
        if (active.isEmpty()) {
            return PlatoonAggregateStats(
                activeMembers = emptyList(), frontCount = 0, backCount = 0,
                totalAtk = 0, totalDef = 0, totalVitRes = advLv, totalMndRes = advLv,
                maxHp = 20, maxMp = 10, healPerAction = 0, healMpCost = 0, healAllCapable = false,
                magicBlastDmg = 0, magicBlastMpCost = 0, magicBlastElem = "",
                sniperBackActive = false, sniperDmg = 0, whirlwindSplitActive = false,
                fieldEnchantTier = 0, fieldEnchantCostG = 0, fieldEnchantDmgBonus = 0,
                hasArnabSupport = false, hasGriffonCover = false, griffonCoverMaxCount = 0,
                hasHarisProvoke = false, sayariEndTurnRegen = 0, openingQuiverAoeDmg = 0,
                monsterLoreFixed = 0, monsterLoreCanWeak = false, scoutFixedCheck = 0, sageFixedCheck = 0,
                mpCostReduction = 0
            )
        }
        // プラトーンベース（Book p.122: 攻2 / 防4 / 生=冒険者Lv / 精=冒険者Lv / HP20 / MP10）
        var atk = 2
        var def = 4
        var vit = advLv.coerceAtLeast(1)
        var mnd = advLv.coerceAtLeast(1)
        var hp = 20
        var mp = 10

        val front = active.filter { it.activeLine == "front" }
        val back = active.filter { it.activeLine == "back" }

        for (m in front) {
            val dep = ep9UlrisaDepressed && m.id == "plt_ulrisa"
            atk += m.curAtk(dep)
            def += m.curDef(dep)
            vit += m.curVit(dep)
            mnd += m.curMnd(dep)
            hp += m.curHp(dep)
            mp += m.curMp(dep)
        }
        for (m in back) {
            val dep = ep9UlrisaDepressed && m.id == "plt_ulrisa"
            // 後衛は攻撃力・防護点を加算しない（Book p.13）
            vit += m.curVit(dep)
            mnd += m.curMnd(dep)
            hp += m.curHp(dep)
            mp += m.curMp(dep)
        }

        // プラトーン装備加算（Book p.134: 同名装備は複数人が装備しても累積しない！）
        val appliedGearIds = HashSet<String>()
        var healBonus = 0
        var magicDmgBonus = 0
        var rangedDmgBonus = 0
        var mpCostReduce = 0
        var loreFixed = 0
        var loreWeak = false
        var sageGearBonus = 0
        var scoutGearBonus = 0
        var openingQuiver = 0
        var halfEnchantCost = false
        var extraEnchantDmg = 0

        for (m in active) {
            val g = findPlatoonGear(m.equippedGearId) ?: continue
            if (g.role !in m.roles) continue
            if (g.frontOnly && m.activeLine != "front") continue
            if (g.backOnly && m.activeLine != "back") continue
            if (!appliedGearIds.add(g.id)) continue // 同名装備非累積

            atk += g.atkMod
            def += g.defMod
            vit += g.vitResMod
            mnd += g.mndResMod
            hp += g.hpMod
            mp += g.mpMod
            healBonus += g.healBonus
            magicDmgBonus += g.magicDmgBonus
            rangedDmgBonus += g.rangedDmgBonus
            mpCostReduce += g.mpCostReduce
            if (g.monsterLoreFixed > loreFixed || (g.monsterLoreFixed == loreFixed && g.monsterLoreWeakness)) {
                loreFixed = g.monsterLoreFixed
                loreWeak = loreWeak || g.monsterLoreWeakness
            }
            sageGearBonus += g.sageCheckBonus
            scoutGearBonus += g.scoutCheckBonus + g.stealthCheckBonus
            openingQuiver += g.openingAoeDmg
            if (g.fieldEnchantHalfCost) halfEnchantCost = true
            extraEnchantDmg += g.fieldEnchantExtraDmg
        }

        val ulrisa = active.firstOrNull { it.id == "plt_ulrisa" && !(ep9UlrisaDepressed) }
        val genPriest = active.firstOrNull { it.id == "plt_gen_priest" }
        val (healAmt, healMp, healAll) = when {
            ulrisa != null && ulrisa.awakened -> Triple(12 + advLv + healBonus, (5 - mpCostReduce).coerceAtLeast(1), true)
            ulrisa != null -> Triple(5 + advLv + healBonus, (3 - mpCostReduce).coerceAtLeast(1), false)
            genPriest != null -> Triple(4 + advLv + healBonus, (3 - mpCostReduce).coerceAtLeast(1), false)
            else -> Triple(0, 0, false)
        }

        val sauril = active.firstOrNull { it.id == "plt_sauril" }
        val genMage = active.firstOrNull { it.id == "plt_gen_mage" }
        val (blastDmg, blastMp, blastElem) = when {
            sauril != null && sauril.awakened -> Triple(9 + advLv + magicDmgBonus, (6 - mpCostReduce).coerceAtLeast(1), "断空")
            sauril != null -> Triple(6 + advLv + magicDmgBonus, (7 - mpCostReduce).coerceAtLeast(1), "断空")
            genMage != null -> Triple(5 + advLv + magicDmgBonus, (5 - mpCostReduce).coerceAtLeast(1), "純エネルギー")
            else -> Triple(0, 0, "")
        }

        val shivanikaBack = back.any { it.id == "plt_shivanika" }
        val sniperDmg = if (shivanikaBack) (atk.coerceAtLeast(1) + 2 + rangedDmgBonus) else 0
        val yazanBack = back.any { it.id == "plt_yazan" }

        val fadiyaFront = front.firstOrNull { it.id == "plt_fadiya" }
        val fTier = if (fadiyaFront == null) 0 else if (fadiyaFront.awakened) 2 else 1
        val fBaseCost = if (fTier == 2) 200 else if (fTier == 1) 100 else 0
        val fCost = if (halfEnchantCost) fBaseCost / 2 else fBaseCost
        val fDmg = (if (fTier == 2) 4 else if (fTier == 1) 2 else 0) + (if (fTier > 0) extraEnchantDmg else 0)

        val cub = active.firstOrNull { it.id == "plt_griffon_cub" }
        val hasSayari = active.any { it.id == "plt_sayari" }
        val hasDaughterWithSayari = hasSayari && active.any { it.id in setOf("plt_ulrisa", "plt_sauril") }
        val sayariRegen = if (!hasSayari) 0 else if (hasDaughterWithSayari) 10 else 5

        val kadea = active.any { it.id == "plt_kadea" }
        val genSpy = active.any { it.id == "plt_gen_spy" }
        val scoutFixed = when {
            kadea -> 7 + scoutGearBonus
            genSpy -> 5 + scoutGearBonus
            else -> 0
        }
        val scholar = active.firstOrNull { it.id == "plt_gen_scholar" }
        val sageFixed = if (scholar != null) (5 + (if (scholar.activeLine == "front") 2 else 0) + sageGearBonus) else 0

        return PlatoonAggregateStats(
            activeMembers = active,
            frontCount = front.size,
            backCount = back.size,
            totalAtk = atk.coerceAtLeast(0),
            totalDef = def.coerceAtLeast(0),
            totalVitRes = vit.coerceAtLeast(1),
            totalMndRes = mnd.coerceAtLeast(1),
            maxHp = hp.coerceAtLeast(1),
            maxMp = mp.coerceAtLeast(0),
            healPerAction = healAmt,
            healMpCost = healMp,
            healAllCapable = healAll,
            magicBlastDmg = blastDmg,
            magicBlastMpCost = blastMp,
            magicBlastElem = blastElem,
            sniperBackActive = shivanikaBack,
            sniperDmg = sniperDmg,
            whirlwindSplitActive = yazanBack,
            fieldEnchantTier = fTier,
            fieldEnchantCostG = fCost,
            fieldEnchantDmgBonus = fDmg,
            hasArnabSupport = active.any { it.id == "plt_arnab" },
            hasGriffonCover = cub != null,
            griffonCoverMaxCount = if (cub == null) 0 else if (cub.awakened) 3 else 1,
            hasHarisProvoke = active.any { it.id == "plt_haris" },
            sayariEndTurnRegen = sayariRegen,
            openingQuiverAoeDmg = openingQuiver,
            monsterLoreFixed = loreFixed,
            monsterLoreCanWeak = loreWeak,
            scoutFixedCheck = scoutFixed,
            sageFixedCheck = sageFixed,
            mpCostReduction = mpCostReduce
        )
    }

    fun computeActivePlatoonCombatAssist(context: Context): Triple<Int, Int, String> =
        computeActivePlatoonCombatAssistFromDb(Sw25Database.getInstance(context))

    fun computeActivePlatoonCombatAssistFromDb(db: Sw25Database): Triple<Int, Int, String> {
        val agg = computePlatoonAggregateFromDb(db, advLv = 4)
        if (agg.activeMembers.isEmpty()) return Triple(0, 0, "")
        val effAtk = if (agg.sniperBackActive) maxOf(agg.totalAtk, agg.sniperDmg) else agg.totalAtk
        return Triple(effAtk, agg.healPerAction, agg.memberSummaryNames())
    }

    // =========================================================================
    // 3. 疲労点（Fatigue Points）管理（Book pp.7-8, 132）
    //    - 最大HP・最大MPが疲労点ぶん減少（最大HP0で生死判定不要の即死危険）
    //    - 3時間睡眠ごとに冒険者Lv点回復（1日最大6時間＝2枠）
    //    - 〈ヴィゴラスハーブ〉(-2点・10分・1日1回) ＆ 〈ヴィゴラスタブレット〉(-4点・主動作・1日1回・併用で計6点/日)
    // =========================================================================
    fun getFatiguePoints(state: ScenarioRuntimeState, charId: String): Int =
        state.count("gr_fatigue_$charId", 0).coerceAtLeast(0)

    fun setFatiguePoints(state: ScenarioRuntimeState, charId: String, value: Int) {
        state.setCount("gr_fatigue_$charId", value.coerceAtLeast(0))
    }

    fun syncPcFatigueCaps(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        for (pc in party) {
            val fat = getFatiguePoints(state, pc.id)
            val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            val rawMaxHp = pc.maxHp()
            val effMaxHp = (rawMaxHp - fat).coerceAtLeast(0)
            val effMaxMp = (pc.maxMp() - fat).coerceAtLeast(0)
            state.pcStatuses[pc.id] = cur.copy(
                maxHp = effMaxHp.coerceAtLeast(1),
                maxMp = effMaxMp,
                currentHp = cur.currentHp.coerceAtMost(effMaxHp.coerceAtLeast(1)),
                currentMp = cur.currentMp.coerceAtMost(effMaxMp)
            )
            if (effMaxHp <= 0) {
                state.appendSystem("⚠ 【疲労限界警告】${pc.characterName} の疲労点($fat)が本来の最大HP($rawMaxHp)以上に達しました！（公式ルールでは最大HP0で命を落とす危険状態のため、直ちに休息または〈ヴィゴラスハーブ／タブレット〉を使用してください！）")
            }
        }
    }

    fun addPartyFatigue(context: Context, state: ScenarioRuntimeState, delta: Int) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        for (pc in party) {
            val next = (getFatiguePoints(state, pc.id) + delta).coerceAtLeast(0)
            setFatiguePoints(state, pc.id, next)
        }
        syncPcFatigueCaps(context, state)
    }

    fun recoverPartyFatigueBySleep(context: Context, state: ScenarioRuntimeState, sleepBlocks3h: Int): String {
        val curDay = RaxiaWorldRepository.loadCalendar(context).let { it.year * 10000 + it.month * 100 + it.day }
        val usedBlocksToday = if (state.count("gr_sleep_day", -1) == curDay) state.count("gr_sleep_blocks_used", 0) else 0
        val availBlocks = (2 - usedBlocksToday).coerceAtLeast(0)
        if (availBlocks <= 0) {
            return "⚠ 本日は既に上限の6時間（3時間×2回）睡眠による疲労回復を行っています（次の日に再度睡眠回復できます）。"
        }
        val blocks = sleepBlocks3h.coerceIn(1, availBlocks)
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.setCount("gr_sleep_day", curDay)
        state.setCount("gr_sleep_blocks_used", usedBlocksToday + blocks)
        RaxiaWorldRepository.advanceWorldHours(context, blocks * 3, RaxiaWorldRepository.LivingExpenseMode.TRAVELING)
        val details = mutableListOf<String>()
        for (pc in party) {
            val heal = pc.adventurerLevel().coerceAtLeast(1) * blocks
            val prev = getFatiguePoints(state, pc.id)
            val next = (prev - heal).coerceAtLeast(0)
            setFatiguePoints(state, pc.id, next)
            val effMaxHp = (pc.maxHp() - next).coerceAtLeast(1)
            val effMaxMp = (pc.maxMp() - next).coerceAtLeast(0)
            state.pcStatuses[pc.id] = PcScenarioStatus(
                charId = pc.id,
                currentHp = effMaxHp,
                maxHp = effMaxHp,
                currentMp = effMaxMp,
                maxMp = effMaxMp
            )
            details.add("${pc.characterName}:疲労$prev→$next")
        }
        val roster = loadPlatoonRoster(context)
        roster.forEach { it.isDown = false }
        savePlatoonRoster(context, roster)
        return "⛺ ${blocks * 3}時間の睡眠をとり、各PCの疲労点が「冒険者Lv×$blocks」点回復しました！（本日睡眠枠:${usedBlocksToday + blocks}/2 ｜ ${details.joinToString(" / ")}）"
    }

    // =========================================================================
    // 4. 黄金呪刻術（Book pp.132-133 完全準拠：呪刻点・呪刻点減少表1d6・〈紅金〉強化・修理）
    // =========================================================================
    data class GoldEnchantSpec(
        val id: String,
        val name: String,
        val baseCostGold: Int,
        val combatTag: String,
        val summary: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("base_cost_gold", baseCostGold)
            put("combat_tag", combatTag)
            put("summary", summary)
        }

        companion object {
            fun fromJson(o: JSONObject): GoldEnchantSpec = GoldEnchantSpec(
                id = o.optString("id", "gold_enc_${o.optString("name").hashCode()}"),
                name = o.optString("name", "黄金呪刻"),
                baseCostGold = o.optInt("base_cost_gold", 500),
                combatTag = o.optString("combat_tag", "[黄金呪刻]"),
                summary = o.optString("summary", "")
            )
        }
    }

    data class ParsedWeaponGoldEnchant(
        val kind: String,        // "瞬撃" | "萌芽" | "強者喰い"
        val currentPts: Int,
        val maxPts: Int,
        val kuganeBoosted: Boolean
    )

    data class GoldEnchantDecayOutcome(
        val newPts: Int,
        val selfTrueDamage: Int,
        val rollRaw: Int,
        val rollModified: Int,
        val summaryLog: String
    )

    fun parseWeaponGoldEnchant(note: String): ParsedWeaponGoldEnchant? {
        if (!note.contains("黄金呪刻:")) return null
        val kind = when {
            note.contains("瞬撃") -> "瞬撃"
            note.contains("萌芽") -> "萌芽"
            note.contains("強者喰い") -> "強者喰い"
            else -> "瞬撃"
        }
        val ptsMatch = Regex("呪刻点:([0-9]+)/([0-9]+)").find(note)
        val cur = ptsMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 2
        val max = ptsMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: cur.coerceAtLeast(2)
        val kugane = note.contains("紅金強化")
        return ParsedWeaponGoldEnchant(kind, cur, max, kugane)
    }

    fun formatWeaponNoteWithGoldEnchant(
        oldNote: String,
        enchantName: String,
        curPts: Int,
        maxPts: Int,
        kuganeBoosted: Boolean
    ): String {
        val cleaned = oldNote
            .replace(Regex("\\[黄金呪刻:[^\\]]+\\]"), "")
            .trim()
        if (curPts <= 0) return cleaned
        val shortName = enchantName.removePrefix("【").removeSuffix("】")
        val kTag = if (kuganeBoosted) " 紅金強化" else ""
        val tag = "[黄金呪刻:$shortName 呪刻点:$curPts/$maxPts$kTag]"
        return listOf(cleaned, tag).filter { it.isNotBlank() }.joinToString(" ")
    }

    /**
     * 黄金加工表（Book p.132）:
     * - 必筋1〜10 : 呪刻点2 / 加工費用500G / 修理費用250G(1点あたり)
     * - 必筋11〜20: 呪刻点3 / 加工費用1,500G / 修理費用500G(1点あたり)
     * - 必筋21以上(サヤリの手帳/ノルハン工房解放): 呪刻点4 / 加工費用3,000G / 修理費用750G
     */
    fun goldProcessingTier(reqStr: Int): Triple<Int, Int, Int> = when {
        reqStr <= 10 -> Triple(2, 500, 250)
        reqStr <= 20 -> Triple(3, 1500, 500)
        else -> Triple(4, 3000, 750)
    }

    /**
     * 呪刻点減少表（1d6、〈紅金〉強化時は1d6+1［最大6］：Book p.133）
     */
    fun rollGoldEnchantDecay(
        currentPts: Int,
        kuganeBoosted: Boolean,
        preferDamageOn4: Boolean = false,
        rng: Random = Random.Default
    ): GoldEnchantDecayOutcome {
        if (currentPts <= 0) {
            return GoldEnchantDecayOutcome(0, 0, 6, 6, "呪刻点0（通常武器）")
        }
        val raw = rng.nextInt(1, 7)
        val mod = if (kuganeBoosted) (raw + 1).coerceAtMost(6) else raw
        val rollTag = if (kuganeBoosted) "1d6=[$raw]+1(紅金)=$mod" else "1d6=[$raw]"
        return when (mod) {
            1 -> {
                val next = (currentPts - 2).coerceAtLeast(0)
                GoldEnchantDecayOutcome(
                    next, currentPts, raw, mod,
                    "呪刻点減少表($rollTag)⇒【1】使用者に確定ダメージ${currentPts}点 ＆ 呪刻点-2（$currentPts→$next${if (next == 0) "：呪刻消滅！" else ""}）"
                )
            }
            2 -> {
                val next = (currentPts - 1).coerceAtLeast(0)
                GoldEnchantDecayOutcome(
                    next, currentPts, raw, mod,
                    "呪刻点減少表($rollTag)⇒【2】使用者に確定ダメージ${currentPts}点 ＆ 呪刻点-1（$currentPts→$next${if (next == 0) "：呪刻消滅！" else ""}）"
                )
            }
            3 -> {
                val next = (currentPts - 1).coerceAtLeast(0)
                GoldEnchantDecayOutcome(
                    next, 0, raw, mod,
                    "呪刻点減少表($rollTag)⇒【3】呪刻点-1（$currentPts→$next${if (next == 0) "：呪刻消滅！" else ""}）"
                )
            }
            4 -> {
                if (preferDamageOn4 && currentPts <= 3) {
                    GoldEnchantDecayOutcome(
                        currentPts, currentPts, raw, mod,
                        "呪刻点減少表($rollTag)⇒【4：選択】確定ダメージ${currentPts}点を受け、呪刻点($currentPts)を維持！"
                    )
                } else {
                    val next = (currentPts - 1).coerceAtLeast(0)
                    GoldEnchantDecayOutcome(
                        next, 0, raw, mod,
                        "呪刻点減少表($rollTag)⇒【4：選択】呪刻点-1を選択（$currentPts→$next${if (next == 0) "：呪刻消滅！" else ""}）"
                    )
                }
            }
            else -> {
                GoldEnchantDecayOutcome(
                    currentPts, 0, raw, mod,
                    "呪刻点減少表($rollTag)⇒【$mod】消耗なし！（呪刻点$currentPts 維持）"
                )
            }
        }
    }

    fun loadGoldEnchantSpecs(db: Sw25Database): List<GoldEnchantSpec> {
        val defaults = listOf(
            GoldEnchantSpec(
                "ge_flash_strike",
                "【瞬撃の呪刻】",
                500,
                "[黄金呪刻:瞬撃の呪刻]",
                "武器命中・威力算出後に宣言：物理ダメージ「+現在の呪刻点」、直後に呪刻点減少表(1d6)を振る（呪刻点1以上で魔法の武器扱い・p.133）。"
            ),
            GoldEnchantSpec(
                "ge_sprout",
                "【萌芽の呪刻】",
                500,
                "[黄金呪刻:萌芽の呪刻]",
                "装備中に効果時間「一瞬」のHP回復魔法・練技等を使用時に宣言：HP回復量「+現在の呪刻点」、直後に呪刻点減少表(1d6)を振る（p.133）。"
            ),
            GoldEnchantSpec(
                "ge_giant_slayer",
                "【強者喰いの呪刻】",
                500,
                "[黄金呪刻:強者喰いの呪刻]",
                "命中し1点以上適用Dを与えると対象に呪いを「+呪刻点」蓄積し、対象の魔物Lvの倍数到達ごとに18R防護点-2累積。戦闘終了時に呪刻点減少表(1d6)を振る（p.133）。"
            )
        )
        val byId = LinkedHashMap<String, GoldEnchantSpec>()
        defaults.forEach { byId[it.id] = it }
        try {
            val arr = JSONArray(db.getKv(KV_CUSTOM_GOLD_ENCHANTS, "[]"))
            for (i in 0 until arr.length()) {
                val spec = arr.optJSONObject(i)?.let(GoldEnchantSpec::fromJson) ?: continue
                byId[spec.id] = spec
            }
        } catch (_: Exception) {
        }
        return byId.values.toList()
    }

    fun upsertCustomGoldEnchants(db: Sw25Database, specs: List<GoldEnchantSpec>) {
        val current = loadGoldEnchantSpecs(db).associateBy { it.id }.toMutableMap()
        specs.forEach { current[it.id] = it }
        db.setKv(KV_CUSTOM_GOLD_ENCHANTS, JSONArray().apply { current.values.forEach { put(it.toJson()) } }.toString())
    }

    fun showGoldEnchantmentForgeDialog(
        ctx: Context,
        onApplied: (() -> Unit)? = null
    ) {
        val db = Sw25Database.getInstance(ctx)
        val st = ScenarioSaveRepository.loadState(ctx, SCENARIO_ID)
        val applause = st.count("gr_applause", 0)
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        if (party.isEmpty()) return
        val hasSayariBook = ScenarioPartyHelper.countItem(party, "gr_itm_sayari_notebook", "サヤリの手帳") > 0 ||
            st.count("gr_episode", 1) >= 11
        val hasFlameHammer = ScenarioPartyHelper.countItem(party, "gr_itm_flame_scorpion_hammer", "焔蠍の鍛槌") > 0
        val kuganeCount = ScenarioPartyHelper.countItem(party, "gr_itm_kugane", "紅金")
        val discountRate = if (applause >= 2) 0.8 else 1.0

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "✨",
            title = "黄金呪刻鍛冶工房（喝采:$applause${if (applause >= 2) "→20%割引" else ""} ｜ 所持〈紅金〉:${kuganeCount}個）",
            subtitle = "公式黄金加工表（p.132）：Bランク非魔法武器対象。必筋1〜10＝呪刻点2(500G/修理250G)、必筋11〜20＝呪刻点3(1,500G/修理500G)。呪刻点1以上で「魔法の武器」扱い！",
            items = arrayOf(
                "✨ 新規の黄金加工＆黄金呪刻を刻む（〈紅金〉強化対応）",
                "🔧 消耗した「呪刻点」を修理・充填する${if (hasFlameHammer) "（〈焔蠍の鍛槌〉所持で修理半額！）" else ""}"
            )
        ) { topMode ->
            if (topMode == 1) {
                showGoldEnchantRepairDialog(ctx, party, discountRate, hasFlameHammer, onApplied)
                return@show
            }
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🗡",
                title = "黄金呪刻を施すPCを選択",
                items = party.map { "${it.characterName}（所持金: ${it.money}G ／ 武器${it.weapons.size}種）" }.toTypedArray()
            ) { pIdx ->
                val pc = party[pIdx]
                val eligibleWeapons = pc.weapons.withIndex().filter { (_, w) ->
                    w.name.isNotBlank() && w.name != "パンチ" && !w.name.contains("+1") && !w.note.contains("黄金呪刻:")
                }
                if (eligibleWeapons.isEmpty()) {
                    Toast.makeText(ctx, "未呪刻の非魔法武器がありません（1武器1呪刻・魔法の武器は対象外）", Toast.LENGTH_LONG).show()
                    return@show
                }
                StyledChoiceDialog.show(
                    ctx = ctx,
                    icon = "🗡",
                    title = "${pc.characterName} の対象武器を選択",
                    subtitle = "Bランク以下（〈サヤリの手帳〉またはノルハン工房解放後はAランク・必筋21以上も施術可）",
                    items = eligibleWeapons.map { (_, w) ->
                        val rnk = RaxiaWorldRepository.resolveWeaponRank(db, w.name)
                        val (pts, baseCost, _) = goldProcessingTier(w.reqStr)
                        val cost = (baseCost * discountRate).toInt()
                        "[$rnk] ${w.name}（必筋${w.reqStr} → 呪刻点$pts / 加工費:${cost}G）"
                    }.toTypedArray()
                ) { wPick ->
                    val (origIdx, targetW) = eligibleWeapons[wPick]
                    val rnk = RaxiaWorldRepository.resolveWeaponRank(db, targetW.name)
                    if (!hasSayariBook && ((rnk != "B" && rnk != "-") || targetW.reqStr > 20)) {
                        Toast.makeText(ctx, "ユシフの初期工房ではBランクかつ必要筋力20以下の武器のみ施術可能です（第5話〈サヤリの手帳〉入手で上位解放）", Toast.LENGTH_LONG).show()
                        return@show
                    }
                    val (basePts, tierCost, _) = goldProcessingTier(targetW.reqStr)
                    val finalCost = (tierCost * discountRate).toInt()
                    val specs = loadGoldEnchantSpecs(db)
                    StyledChoiceDialog.show(
                        ctx = ctx,
                        icon = "✨",
                        title = "刻む黄金呪刻を選択（${targetW.name} ／ 費用:${finalCost}G）",
                        items = specs.map { "${it.name} — ${it.summary}" }.toTypedArray()
                    ) { sIdx ->
                        val chosen = specs[sIdx]
                        if (pc.money < finalCost) {
                            Toast.makeText(ctx, "所持金が不足しています（必要:${finalCost}G / 所持:${pc.money}G）", Toast.LENGTH_LONG).show()
                            return@show
                        }
                        val needKugane = targetW.reqStr.coerceAtLeast(1)
                        val canKugane = kuganeCount >= needKugane
                        val applyFn: (Boolean) -> Unit = { useKugane ->
                            if (useKugane && !ScenarioPartyHelper.consumeItem(ctx, "gr_itm_kugane", "紅金", needKugane)) {
                                Toast.makeText(ctx, "〈紅金〉が不足しています", Toast.LENGTH_SHORT).show()
                            } else {
                                val maxPts = basePts + (if (useKugane) 1 else 0)
                                val newNote = formatWeaponNoteWithGoldEnchant(targetW.note, chosen.name, maxPts, maxPts, useKugane)
                                val refreshedPc = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
                                val newWeapons = refreshedPc.weapons.toMutableList()
                                newWeapons[origIdx] = targetW.copy(note = newNote)
                                val updated = refreshedPc.withAppendedAssetLog(
                                    timestamp = CharacterRepository.nowTimestamp(),
                                    source = "黄金呪刻工房",
                                    moneyDelta = -finalCost,
                                    reason = "黄金呪刻術${chosen.name}(呪刻点$maxPts${if (useKugane) "・紅金強化" else ""})付与（${targetW.name}）"
                                ).copy(weapons = newWeapons)
                                CharacterRepository.upsert(ctx, updated)
                                val craftDays = if (useKugane) 2 else 1
                                val newCal = RaxiaWorldRepository.advanceWorldHours(ctx, craftDays * 24)
                                val livingNote = RaxiaWorldRepository.lastLivingExpenseSettlement?.let { "\n${it.summaryLine}" }.orEmpty()
                                RaxiaWorldRepository.appendTravelLog(ctx, "【鍛冶加工】「${targetW.name}」に黄金呪刻術${chosen.name}を施工（所要${craftDays}日 / -${finalCost}G）。")
                                Toast.makeText(ctx, "✨ ${craftDays}日間かけて「${targetW.name}」に ${chosen.name}（呪刻点:$maxPts/$maxPts）を刻みました！（${newCal.formatDisplay()}）$livingNote", Toast.LENGTH_LONG).show()
                                onApplied?.invoke()
                            }
                        }
                        if (canKugane) {
                            StyledChoiceDialog.show(
                                ctx = ctx,
                                icon = "💎",
                                title = "〈紅金〉追加加工を行いますか？（所持:${kuganeCount}個）",
                                subtitle = "必要筋力と同数（${needKugane}個）の〈紅金〉を追加すると、最大呪刻点+1（${basePts}→${basePts + 1}）＆呪刻点減少表1d6+1ボーナスを得ます！（第12話の2個目の〈時の卵〉用に24個温存したい場合は通常加工を選択）",
                                items = arrayOf(
                                    "🔨 通常の黄金加工で刻む（費用:${finalCost}G ／ 呪刻点:$basePts ／ 〈紅金〉温存）",
                                    "💎 〈紅金〉×${needKugane}個を追加して強化呪刻する（費用:${finalCost}G ／ 呪刻点:${basePts + 1}・減少表+1）"
                                )
                            ) { kPick -> applyFn(kPick == 1) }
                        } else {
                            applyFn(false)
                        }
                    }
                }
            }
        }
    }

    private fun showGoldEnchantRepairDialog(
        ctx: Context,
        party: List<CharacterSheet>,
        discountRate: Double,
        hasFlameHammer: Boolean,
        onApplied: (() -> Unit)?
    ) {
        val candidates = mutableListOf<Triple<CharacterSheet, Int, ParsedWeaponGoldEnchant>>()
        for (pc in party) {
            pc.weapons.forEachIndexed { idx, w ->
                val parsed = parseWeaponGoldEnchant(w.note)
                if (parsed != null && parsed.currentPts < parsed.maxPts) {
                    candidates.add(Triple(pc, idx, parsed))
                }
            }
        }
        if (candidates.isEmpty()) {
            Toast.makeText(ctx, "呪刻点が減少している黄金呪刻武器はありません", Toast.LENGTH_LONG).show()
            return
        }
        val labels = candidates.map { (pc, idx, p) ->
            val w = pc.weapons[idx]
            val (_, _, repPerPt) = goldProcessingTier(w.reqStr)
            val missing = p.maxPts - p.currentPts
            val unitCost = (repPerPt * discountRate * (if (hasFlameHammer) 0.5 else 1.0)).toInt().coerceAtLeast(50)
            "${pc.characterName}：${w.name}［${p.kind}の呪刻 呪刻点:${p.currentPts}/${p.maxPts}］→ 全回復修理 ${unitCost * missing}G"
        }.toTypedArray()
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🔧",
            title = "黄金呪刻点の修理",
            items = labels
        ) { pick ->
            val (pc, wIdx, parsed) = candidates[pick]
            val w = pc.weapons[wIdx]
            val (_, _, repPerPt) = goldProcessingTier(w.reqStr)
            val missing = parsed.maxPts - parsed.currentPts
            val totalCost = ((repPerPt * discountRate * (if (hasFlameHammer) 0.5 else 1.0)).toInt().coerceAtLeast(50)) * missing
            if (pc.money < totalCost) {
                Toast.makeText(ctx, "${pc.characterName} の所持金が不足しています（必要:${totalCost}G）", Toast.LENGTH_LONG).show()
                return@show
            }
            val newNote = formatWeaponNoteWithGoldEnchant(w.note, "【${parsed.kind}の呪刻】", parsed.maxPts, parsed.maxPts, parsed.kuganeBoosted)
            val wList = pc.weapons.toMutableList()
            wList[wIdx] = w.copy(note = newNote)
            val updated = pc.withAppendedAssetLog(
                timestamp = CharacterRepository.nowTimestamp(),
                source = "黄金呪刻修理",
                moneyDelta = -totalCost,
                reason = "黄金呪刻点修理（${w.name} ${parsed.currentPts}→${parsed.maxPts}）"
            ).copy(weapons = wList)
            CharacterRepository.upsert(ctx, updated)
            Toast.makeText(ctx, "🔧 「${w.name}」の呪刻点を ${parsed.maxPts}/${parsed.maxPts} に修理しました！", Toast.LENGTH_SHORT).show()
            onApplied?.invoke()
        }
    }

    // =========================================================================
    // 5. プラトーン編成・汎用雇用・全36種専用装備購入＆装着・修復ダイアログ
    // =========================================================================
    fun showPlatoonManagerDialog(
        ctx: Context,
        currentEpisode: Int,
        onUpdated: (() -> Unit)? = null
    ) {
        val db = Sw25Database.getInstance(ctx)
        val st = ScenarioSaveRepository.loadState(ctx, SCENARIO_ID)
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val avgLv = party.map { it.adventurerLevel() }.average().toInt().coerceAtLeast(1)
        val ep9Depressed = currentEpisode == 9 && !st.flag("gr_ep9_bison_cleared")
        val roster = loadPlatoonRoster(ctx)
        val unlocked = roster.filter { it.unlocked }

        if (unlocked.isEmpty() && currentEpisode < 2) {
            Toast.makeText(ctx, "プラトーンは第2話『バルサゴの市にて』（ウルリサ・サウリル・仔グリフォン加入）から編成可能になります！", Toast.LENGTH_LONG).show()
            return
        }

        val agg = computePlatoonAggregateFromDb(db, advLv = avgLv, ep9UlrisaDepressed = ep9Depressed)
        val topOptions = mutableListOf<Pair<String, () -> Unit>>()

        for (m in unlocked) {
            val dep = ep9Depressed && m.id == "plt_ulrisa"
            val posBadge = when {
                m.isDown -> "💀離脱中(修復:${currentEpisode.coerceAtLeast(1) * 200}G)"
                m.activeLine == "front" -> "🛡【前衛】"
                m.activeLine == "back" -> "🏹【後衛】"
                else -> "⛺待機"
            }
            val statStr = "攻${fmtSigned(m.curAtk(dep))}/防${fmtSigned(m.curDef(dep))}/HP+${m.curHp(dep)}/MP+${m.curMp(dep)}"
            topOptions.add("$posBadge ${m.displayName}［${m.roleLabel}］($statStr) ｜ ${m.gearDisplayName()}" to {
                showSinglePlatoonMemberDialog(ctx, roster, m, currentEpisode, onUpdated)
            })
        }

        if (currentEpisode >= 4) {
            val hireables = roster.filter { !it.unlocked && it.hireCostG > 0 }
            if (hireables.isNotEmpty()) {
                topOptions.add("🤝 キャラバン人材を新規雇用する（汎用6兵種1,000G〜／未加入ユニーク）" to {
                    showPlatoonHireDialog(ctx, roster, hireables, onUpdated)
                })
            }
        }
        if (currentEpisode >= 3) {
            val discountRate = if (currentEpisode == 3) 0.9 else 1.0
            topOptions.add("🛒 プラトーン専用装備（全9兵種36種）を購入する${if (currentEpisode == 3) "［デミル1割引！］" else ""}" to {
                showPlatoonGearShopDialog(ctx, discountRate, onUpdated)
            })
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🦅",
            title = "プラトーン編成（前衛:${agg.frontCount}/3・後衛:${agg.backCount}/3）",
            subtitle = "合算能力 ⇒ 確定攻:${agg.totalAtk} / 防護:${agg.totalDef} / 生抵:${agg.totalVitRes} / 精抵:${agg.totalMndRes} / HP:${agg.maxHp} / MP:${agg.maxMp}（後衛は攻・防非加算、同名装備重複不可）",
            items = topOptions.map { it.first }.toTypedArray()
        ) { pick ->
            topOptions.getOrNull(pick)?.second?.invoke()
        }
    }

    private fun fmtSigned(v: Int): String = if (v >= 0) "+$v" else "$v"

    private fun showSinglePlatoonMemberDialog(
        ctx: Context,
        roster: List<PlatoonMemberSpec>,
        member: PlatoonMemberSpec,
        currentEpisode: Int,
        onUpdated: (() -> Unit)?
    ) {
        val unlocked = roster.filter { it.unlocked }
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val subOpts = mutableListOf<Pair<String, () -> Unit>>()

        if (member.isDown) {
            val revCost = currentEpisode.coerceAtLeast(1) * 200
            subOpts.add("✨ 退却修復・戦線復帰させる（費用: 第${currentEpisode}話 × 200G ＝ ${revCost}G）" to {
                if (ScenarioPartyHelper.payPartyGold(ctx, revCost, "プラトーン「${member.displayName}」復帰費")) {
                    member.isDown = false
                    savePlatoonRoster(ctx, roster)
                    Toast.makeText(ctx, "${member.displayName} が戦線に復帰しました！", Toast.LENGTH_SHORT).show()
                    onUpdated?.invoke()
                } else {
                    Toast.makeText(ctx, "パーティ所持金が不足しています（必要:${revCost}G）", Toast.LENGTH_LONG).show()
                }
            })
        } else {
            subOpts.add("🛡 【前衛】に配置する（全6ステータス加算・最大3名）" to {
                val otherFront = unlocked.count { it.id != member.id && it.activeLine == "front" }
                val totalOther = unlocked.count { it.id != member.id && it.activeLine != "none" }
                if (otherFront >= 3 || totalOther >= 6) {
                    Toast.makeText(ctx, "前衛枠（最大3名）または総枠（6名）が上限です", Toast.LENGTH_SHORT).show()
                } else {
                    member.activeLine = "front"
                    savePlatoonRoster(ctx, roster)
                    onUpdated?.invoke()
                }
            })
            subOpts.add("🏹 【後衛】に配置する（攻・防を除き加算＋後衛能力解放・前衛人数以下のみ）" to {
                val curFront = unlocked.count { it.id != member.id && it.activeLine == "front" }
                val otherBack = unlocked.count { it.id != member.id && it.activeLine == "back" }
                if (otherBack + 1 > curFront || otherBack >= 3) {
                    Toast.makeText(ctx, "公式ルールにより、後衛人数は前衛人数（現在${curFront}名）を超えられません", Toast.LENGTH_LONG).show()
                } else {
                    member.activeLine = "back"
                    savePlatoonRoster(ctx, roster)
                    onUpdated?.invoke()
                }
            })
            subOpts.add("⛺ 控え（待機）に下げる" to {
                if (currentEpisode == 6 && member.id == "plt_yazan") {
                    Toast.makeText(ctx, "第6話『腐った太陽』ではヤザンは必須編成メンバーです！", Toast.LENGTH_LONG).show()
                    return@to
                }
                val nextFront = unlocked.count { it.id != member.id && it.activeLine == "front" }
                val curBack = unlocked.count { it.id != member.id && it.activeLine == "back" }
                if (member.activeLine == "front" && curBack > nextFront) {
                    Toast.makeText(ctx, "前衛を減らすと後衛人数が前衛を超えてしまいます。先に後衛を下げてください。", Toast.LENGTH_LONG).show()
                } else {
                    member.activeLine = "none"
                    savePlatoonRoster(ctx, roster)
                    onUpdated?.invoke()
                }
            })
        }

        val compatibleGears = ALL_PLATOON_GEARS.filter { g ->
            g.role in member.roles && ScenarioPartyHelper.countItem(party, g.id, g.name) > 0
        }
        for (g in compatibleGears) {
            val dupWarn = if (unlocked.any { it.id != member.id && it.equippedGearId == g.id }) " ※他メンバー装備中(重複非累積)" else ""
            subOpts.add("💍 〈${g.name}〉［${g.role}］を装備（${g.summary}）$dupWarn" to {
                member.equippedGearId = g.id
                savePlatoonRoster(ctx, roster)
                Toast.makeText(ctx, "${member.displayName} に〈${g.name}〉を装備しました！", Toast.LENGTH_SHORT).show()
                onUpdated?.invoke()
            })
        }
        if (member.equippedGearId.isNotBlank()) {
            subOpts.add("❌ プラトーン装備を外す" to {
                member.equippedGearId = ""
                savePlatoonRoster(ctx, roster)
                onUpdated?.invoke()
            })
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🦅",
            title = "${member.displayName}［${member.roleLabel}］",
            subtitle = "${member.curAbility()}\n${member.summary}",
            items = subOpts.map { it.first }.toTypedArray()
        ) { pick ->
            subOpts.getOrNull(pick)?.second?.invoke()
        }
    }

    private fun showPlatoonHireDialog(
        ctx: Context,
        roster: List<PlatoonMemberSpec>,
        hireables: List<PlatoonMemberSpec>,
        onUpdated: (() -> Unit)?
    ) {
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🤝",
            title = "プラトーンメンバー雇用（黄金のキャラバン）",
            subtitle = "雇用費を支払うとキャンペーン中いつでも編成可能になります。",
            items = hireables.map { m ->
                "${m.baseName}［${m.roleLabel}］（雇用費:${m.hireCostG}G / 1話維持:${m.episodeWageG}G）\n  ${m.abilityLabel}"
            }.toTypedArray()
        ) { idx ->
            val target = hireables[idx]
            if (ScenarioPartyHelper.payPartyGold(ctx, target.hireCostG, "プラトーン「${target.baseName}」雇用費")) {
                target.unlocked = true
                savePlatoonRoster(ctx, roster)
                Toast.makeText(ctx, "🤝 ${target.baseName} をプラトーンに迎え入れました！", Toast.LENGTH_LONG).show()
                onUpdated?.invoke()
            } else {
                Toast.makeText(ctx, "パーティ所持金が不足しています（必要:${target.hireCostG}G）", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun showPlatoonGearShopDialog(
        ctx: Context,
        discountRate: Double = 1.0,
        onUpdated: (() -> Unit)? = null
    ) {
        val roles = listOf("戦兵", "神徒", "術徒", "銃手", "学徒", "隠密", "狩人", "従騎", "黄金呪刻師")
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🛒",
            title = "プラトーン専用装備購買（全9兵種36種・p.134）",
            subtitle = if (discountRate < 1.0) "行商人デミル特別価格（10%OFF）適用中！" else "キャラバン移動購買（基本価格）：兵種を選択してください。",
            items = roles.map { r ->
                val cnt = ALL_PLATOON_GEARS.count { it.role == r }
                "🛡 【$r】用プラトーン装備（${cnt}種）"
            }.toTypedArray()
        ) { rIdx ->
            val role = roles[rIdx]
            val gears = ALL_PLATOON_GEARS.filter { it.role == role }
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "💍",
                title = "【$role】専用装備を購入",
                items = gears.map { g ->
                    val cost = (g.price * discountRate).toInt()
                    "〈${g.name}〉（${cost}G）— ${g.summary}"
                }.toTypedArray()
            ) { gIdx ->
                val g = gears[gIdx]
                val cost = (g.price * discountRate).toInt()
                if (ScenarioPartyHelper.payPartyGold(ctx, cost, "プラトーン装備〈${g.name}〉購入")) {
                    ScenarioPartyHelper.grantItem(ctx, g.id, g.name, "accessory", "プラトーン装備(${g.role})", g.price, 1)
                    Toast.makeText(ctx, "💍 〈${g.name}〉を購入しました！（プラトーン編成から装着できます）", Toast.LENGTH_LONG).show()
                    onUpdated?.invoke()
                } else {
                    Toast.makeText(ctx, "パーティ所持金が不足しています（必要:${cost}G）", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // =========================================================================
    // 6. バトルギミック全25種カタログ（Book pp.126-131 完全収録）
    // =========================================================================
    data class BattleGimmickSpec(
        val id: String,
        val name: String,
        val episodes: String,
        val ruleSummary: String
    )

    val ALL_BATTLE_GIMMICKS: List<BattleGimmickSpec> = listOf(
        BattleGimmickSpec("bg_cliff", "① 崖っぷち", "第1話・第12話", "転倒や押し出し時に目標値12の軽業/生命抵抗に失敗すると崖下へ落下し物理ダメージ＆移動制限を受ける。"),
        BattleGimmickSpec("bg_rock", "② 岩", "第1話・第5話・第11話・第12話", "戦場の遮蔽物（防護8/HP25）。陰に隠れると遠隔攻撃に対する回避力+2。"),
        BattleGimmickSpec("bg_catcher", "③ 捕獲士", "第2話前半", "ハンマーヘッドの［部位：胴体］のHPを0以下にすると捕獲士がロープで生け捕り成功（報酬満額2,400G／頭部撃破時は半額1,200G）。"),
        BattleGimmickSpec("bg_reins", "④ ハンマーヘッドの手綱", "第2話後半", "密猟者が操る手綱を切断するとハンマーヘッドが制御を離れて戦場から離脱する。"),
        BattleGimmickSpec("bg_shadow_hand", "⑤ 影の手", "第3話", "魔域〈黄昏仔猫亭〉の床から伸びる影の手が足止め（回避-1）。西区神殿で得た月神・太陽神の加護で無力化！"),
        BattleGimmickSpec("bg_table", "⑥ テーブル", "第3話・第5話", "屋内戦の木製テーブル（耐久10）。ひっくり返して遮蔽にでき射撃回避+2。"),
        BattleGimmickSpec("bg_barrel", "⑦ 酒樽", "第3話", "補助/主動作で蹴り倒すか破壊すると敵に酒を浴びせ、炎属性ダメージ+3＆転倒を誘発する。"),
        BattleGimmickSpec("bg_bandit_archers", "⑧ 盗賊の弓兵", "第4話ヒューマ", "高所から毎ラウンド矢の援護射撃を行う。射撃または遠隔魔法で排除可能。"),
        BattleGimmickSpec("bg_silver_circle", "⑨ 銀色の魔方陣", "第4話ヌイ遺跡", "陣の上に立つ者の武器を銀製・魔法の武器として扱い物理ダメージ+2。"),
        BattleGimmickSpec("bg_copper_circle", "⑩ 銅色の魔方陣", "第4話ヌイ遺跡", "陣の上に立つ者の防護点+2・受ける魔法ダメージ-2。"),
        BattleGimmickSpec("bg_wagons", "⑪ 馬車", "第4話帰途戦", "護衛対象の荷馬車（台数＝7-PC数）。防衛成功した馬車1台につき+600Gの追加報酬！"),
        BattleGimmickSpec("bg_riverweed", "⑫ 川藻の繁殖域", "第5話水中戦", "水草が絡みつき移動・回避-2。〈川藻のマント〉（100G）装備者は完全無効！"),
        BattleGimmickSpec("bg_building", "⑬ 建物・扉・窓", "第5話・エンディング", "屋内と屋外を隔てる扉・窓ギミック。施錠や窓越しの射撃で敵の侵入を制御できる。"),
        BattleGimmickSpec("bg_hologram", "⑭ 幻影投影装置", "第6話保管庫", "3基の魔動投影機。稼働中は敵魔動機の回避+2、破壊または解除で無効化。"),
        BattleGimmickSpec("bg_captive_kids", "⑮ 囚われた子供たち", "第6話ラウダ戦", "戦場奥に囚われたファディヤとヒルドたち。範囲攻撃の巻き込みから守り抜く対象。"),
        BattleGimmickSpec("bg_scrap_ore", "⑯ 屑鉱石の山", "第6話ラウダ戦", "足元から投擲武器〈屑鉱石〉（1H投・威力10・射程10m）を拾って投擲可能。"),
        BattleGimmickSpec("bg_grand_stairs", "⑰ 大階段／プラットホーム（舞台）", "第6話・第8話", "高低差のある舞台地形。高所側は命中力+1の優位を得る。"),
        BattleGimmickSpec("bg_hollow", "⑱ 窪地（穴）", "第7話・第10話", "身を伏せると遠隔攻撃・ブレスに対する回避力・抵抗力+2。"),
        BattleGimmickSpec("bg_off_field", "⑲ 戦場外からの攻撃／支援", "第7話・第10話・第12話・最終話", "戦場外からの敵狙撃または黄金のキャラバン／ゴールデングリフォン隊による味方支援（命中・打撃+1）！"),
        BattleGimmickSpec("bg_magitech_repair", "⑳ 魔動機修復装置・マナ供給装置・非常扉", "第8話クッシーニ遺跡", "インサイドバルバを毎R修復・強化する装置群。スイッチ操作または破壊で停止可能。"),
        BattleGimmickSpec("bg_six_verses", "㉑ 6つの聖句", "第8話大聖堂地下", "6基の聖句台座。古オーレルム語逆さ読みの真の名『ニミア・キィフラ』を宣言するとホローンダーヤの憑依が解け聖堂騎士が味方に加勢！"),
        BattleGimmickSpec("bg_bison_fest", "㉒ バイソン狩猟祭＆馬防柵", "第9話前半", "最大10体のオーレルムバイソンを狩る部族祭と突撃を止める馬防柵×2。討伐数に応じて1,000〜7,800G＆双子覚醒！"),
        BattleGimmickSpec("bg_curtain_mirror", "㉓ カーテン＆大鏡", "第9話後半", "視線を遮るカーテンと死角を映す大鏡。破壊するとガラス片が飛散する。"),
        BattleGimmickSpec("bg_turbulence", "㉔ 乱気流（6風向決定表）", "第10話", "毎ラウンド1d6で6種の風向き（向かい風/追い風/上昇気流/下降気流/突風/凪）が変化し射撃と飛行に影響！"),
        BattleGimmickSpec("bg_crimson_circle", "㉕ 希望の力・炎の渦・隕石・雪原・真紅の魔方陣", "第11話・第12話・最終話", "第11話『希望の力(1d6)』＆『隕石』、第12話『雪原（雪崩判定）』、最終話ワリム戦の『真紅の魔方陣（奈落の魔紋＆MP吸収源・破壊可能）』！")
    )

    // =========================================================================
    // 7. ストーリーキャンペーン全話進行（OP ＋ 第1話〜第12話 ＋ マルチエンディング）
    // =========================================================================
    fun currentEpisode(state: ScenarioRuntimeState): Int =
        state.count("gr_episode", 0).coerceIn(0, 14)

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        syncPcFatigueCaps(context, state)
        state.inDungeonMapMode = true
        if (state.chatHistory.isNotEmpty()) return

        state.setCount("gr_episode", 0)
        state.currentRoomId = "GR_MAKAB"
        state.visitedRooms.add("GR_MAKAB")
        RaxiaWorldRepository.setPartyRegion(context, "aurelm_goldran_peak")

        state.appendGm(
            "【グリフォンロード ―黄金のキャラバン―】\nオープニング『月無き夜の旅立ち』（Book pp.22-27）\nゼルガ砂漠の奥深くに隠されたオアシスの里「マカブ」。無貌の女神の神殿に見守られた平穏な故郷は、「月無き夜の儀式」の晩、赤黒い妖霧と惨劇に包まれた――！"
        )
        state.appendNpc(
            "ニオ",
            "幼馴染のエルフの親友",
            "🦇",
            "#EF4444",
            "「……すまない。僕はもう後戻りできないんだ。この里の真実も、僕の運命も……すべて終わらせるために！」"
        )
        state.appendGm(
            "不完全な吸血鬼と化した親友ニオによって村人たちは妖霧と『黒蓮の印』で深い眠りに落とされ、君の3歳年下の妹マウアーは血の契りを受け、古老ワリムが維持する氷の棺に封じられた。残された猶予は【1年】――！"
        )
        state.appendNpc(
            "ワリム",
            "マカブの古老（余命1年）",
            "🏜",
            "#F59E0B",
            "「わしの命で氷棺を保てるのは1年が限界じゃ。オーレルム大平原を巡る『黄金のキャラバン』を追い、時間を巻き戻す秘宝〈時の卵〉を見つけ出してマウアーと里を救っておくれ。行商人バセルの隊商に同行し、まずは砂漠を越えた砦町ゼルガフォートへ向かうのじゃ！」"
        )
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val ep = currentEpisode(state)
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val maxFat = party.maxOfOrNull { getFatiguePoints(state, it.id) } ?: 0
        val kugane = ScenarioPartyHelper.countItem(party, "gr_itm_kugane", "紅金")
        val eggs = ScenarioPartyHelper.countItem(party, "gr_itm_egg_of_time", "時の卵")
        val (pDmg, pHeal, _) = computeActivePlatoonCombatAssist(context)
        val epTitle = when (ep) {
            0 -> "OP『月無き夜の旅立ち』(Lv1〜2)"
            1 -> "第1話『陰謀の幕開け』(Lv1〜2)"
            2 -> "第2話『バルサゴの市にて』(Lv2〜3)"
            3 -> "第3話『黄金のキャラバンへ』(Lv2〜3)"
            4 -> "第4話『キャラバンの仕事』(Lv3〜4)"
            5 -> "第5話『過去からの呼び声』(Lv3〜4)"
            6 -> "第6話『腐った太陽』(Lv3〜4)"
            7 -> "第7話『密猟者たちの狂想曲』(Lv4〜5)"
            8 -> "第8話『大聖堂の闇の底にて』(Lv5〜6)"
            9 -> "第9話『母と娘』(Lv5〜6)"
            10 -> "第10話『嵐とともに』(Lv5〜6)"
            11 -> "第11話『古よりきたれり』(Lv5〜6)"
            12 -> "第12話『紅雪の花のごとく』(Lv6〜7)"
            13 -> "最終章『故郷マカブ・黄金の路の果てに』(Lv7)"
            else -> "🏆 全12話＆エンディング完結（オーレルム自由巡回）"
        }
        val extraTag = buildString {
            if (kugane > 0) append(" ｜ 紅金:$kugane")
            if (eggs > 0) append(" ｜ 時の卵:$eggs")
        }
        return "🦅 $epTitle ｜ 最大疲労:$maxFat ｜ 喝采:${state.count("gr_applause", 0)} ｜ プラトーン:攻+$pDmg/癒+$pHeal$extraTag"
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val ep = currentEpisode(state)
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val out = mutableListOf<ScenarioChoiceOption>()

        // ソロプレイ（1PC）ボーナス（Book p.4: オープニング時点で1PCかつ冒険者Lv3未満なら+1,000EXP付与可能）
        if (ep <= 1 && party.size == 1 && !state.flag("gr_solo_bonus_applied") && party.first().adventurerLevel() < 3) {
            out.add(
                ScenarioChoiceOption(
                    "gr_solo_play_bonus",
                    "🌟",
                    "【1人プレイ特別ルール（p.4）】オープニング前ボーナス（ファイター1Lv習得相当：+1,000EXP獲得）を適用",
                    accentStyle = "primary"
                )
            )
        }

        when (ep) {
            0 -> {
                out.add(
                    ScenarioChoiceOption(
                        "gr_op_depart_desert",
                        "🐪",
                        "【オープニング】行商人バセル・ドゥワリと共に7日間のゼルガ砂漠を越え、砦町ゼルガフォートへ旅立つ",
                        accentStyle = "primary"
                    )
                )
            }
            1 -> {
                if (!state.flag("gr_ep1_scene_checked")) {
                    out.add(ScenarioChoiceOption("gr_ep1_crime_scene", "🔍", "【第1話導入】職人アシム殺害現場を調べ〈古びた手槌〉を回収して追手から逃走（探索 目標値9）", accentStyle = "check"))
                } else if (!state.flag("gr_ep1_city_investigated")) {
                    out.add(ScenarioChoiceOption("gr_ep1_city_trace", "🕵️", "【第1話市内追跡】時間経過（+n）を管理して情報収集＆ウルリサと出会う（「ウルリサの決意」フラグ）", accentStyle = "check"))
                } else if (!state.flag("gr_ep1_sewer_checked")) {
                    out.add(ScenarioChoiceOption("gr_ep1_sewer_right", "💀", "【地下水路・右ルート】アンデッド徘徊路をチャレンジ突破（目標値10）", accentStyle = "check"))
                    out.add(ScenarioChoiceOption("gr_ep1_sewer_left", "🌊", "【地下水路・左ルート】汚濁激流を生命抵抗判定（目標値12）で強行突破", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep1_battle", "⚔️", "【第1話決戦】地下水路出口：見習い暗殺者［かけら］＋匪賊の雑兵＋堕ちた魔法使い戦（ギミック：崖っぷち・岩）", accentStyle = "combat"))
                }
            }
            2 -> {
                if (!state.flag("gr_ep2_applause_done")) {
                    out.add(ScenarioChoiceOption("gr_ep2_applause", "🎭", "【第2話前半】旅芸人ベルファナの公演チャレンジで【喝采】を集める（喝采×420G・ユシフ＆カジム2割引解放）", accentStyle = "check"))
                } else if (!state.flag("gr_ep2_night_capture_done")) {
                    out.add(ScenarioChoiceOption("gr_ep2_night_capture", "🦬", "【第2話夜戦】暴走ハンマーヘッド捕獲戦！（胴体HP0で「捕獲士」生け捕り2,400G／ウルリサ初共闘）", accentStyle = "combat"))
                } else if (!state.flag("gr_ep2_cub_found")) {
                    out.add(ScenarioChoiceOption("gr_ep2_search_cub", "🦅", "【第2話後半】双子姉サウリルと合流し、攫われた仔グリフォンと密猟者を捜索チャレンジ（目標値11）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep2_poacher_boss", "⚔️", "【第2話決戦】密猟者（武装商人→レッサーオーガ変身！）＆ハンマーヘッド戦（クリアで双子＆仔GG加入）", accentStyle = "combat"))
                }
            }
            3 -> {
                if (!state.flag("gr_ep3_watch_done")) {
                    out.add(ScenarioChoiceOption("gr_ep3_night_watch", "🔥", "【第3話道中】餞別1,200G受領・デミル1割引購買＆〈金色の蜂蜜酒〉求婚依頼・夜間見張り3交代チャレンジ", accentStyle = "check"))
                } else if (!state.flag("gr_ep3_dadoami_ready")) {
                    out.add(ScenarioChoiceOption("gr_ep3_abashira_quest", "🌾", "【分岐①】アバシーラの村の魔神退治依頼（報酬2,400G）をこなしてからダドワミへ向かう", accentStyle = "check"))
                    out.add(ScenarioChoiceOption("gr_ep3_dadoami_puzzle", "🕰", "【分岐②】“奈落の魔域”ダドワミ5区画パズル（東区時計塔ティダン像→西区シーン神殿献納で両神の加護獲得！）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep3_boss", "⚔️", "【第3話決戦】北区〈黄昏仔猫亭〉（「トレミ」宣言）：アザービースト＋インプ＋ヌズマル戦（影の手・酒樽）", accentStyle = "combat"))
                }
            }
            4 -> {
                if (!state.flag("gr_ep4_work_done")) {
                    out.add(ScenarioChoiceOption("gr_ep4_caravan_work", "🦅", "【第4話導入】メゼー合流＆仕事チャレンジ「金鷲獅子の世話」（DC12成功で仔グリフォン自由命名＆『翼の友』！）", accentStyle = "check"))
                } else if (!state.flag("gr_ep4_branch_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep4_huma_branch", "🛡", "【依頼分岐A：カビ・ディクシャ】無法都市ヒューマ隊商護衛＆盗賊アジト戦（ヘキマ伝承＆「シヴァニカ」無償加入！）", accentStyle = "combat"))
                    out.add(ScenarioChoiceOption("gr_ep4_nui_branch", "🏛", "【依頼分岐B：カビ・ルドラ】ヌイ高弟の遺跡探索＆ガストナイト＋ダンジョンキーパー戦（「カデア」無償加入！）", accentStyle = "combat"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep4_return_battle", "⚔️", "【第4話決戦】キャラバン帰途合流戦：腕利きの傭兵＋ボルグ＋堕ちた魔法使い（馬車防衛1台につき+600G！）", accentStyle = "combat"))
                }
            }
            5 -> {
                if (!state.flag("gr_ep5_crossed_river")) {
                    out.add(ScenarioChoiceOption("gr_ep5_river_crab", "🦀", "【渡河ルート①】魔物の間引き水中戦：アイスジャイアントクラブ＋ジャイアントクラブ討伐（報酬2,400G）", accentStyle = "combat"))
                    out.add(ScenarioChoiceOption("gr_ep5_river_dappaf", "⛵", "【渡河ルート②】河港プレジピオの渡し守ダッパーフから孫娘ヒルド捜索を引き受け無料で渡河する", accentStyle = "primary"))
                } else if (!state.flag("gr_ep5_road_speed_done")) {
                    out.add(ScenarioChoiceOption("gr_ep5_road_speed", "🐎", "【第5話後半】アリイアから馬車（20G）＆道中急行チャレンジ（【移動速度】3以上で敵の吸血狂い事前強化を阻止！）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep5_nejd_battle", "🌙", "【第5話決戦】ネジュドナジュ夜襲：ヴァンパイアハウンド＋ゾンビ＋ブラッドリング戦（ヤザン加入＆〈サヤリの手帳〉）", accentStyle = "combat"))
                }
            }
            6 -> {
                if (!state.flag("gr_ep6_station_done")) {
                    out.add(ScenarioChoiceOption("gr_ep6_station_info", "🚂", "【第6話導入】前金3,000G＆ヤザン同行・サンシャイン駅調査（情報屋ティフル／ティダン司祭リーム＆騎士ハリス合流）", accentStyle = "check"))
                } else if (!state.flag("gr_ep6_storage_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep6_storage_battle", "⚙️", "【廃坑道保管庫】シャザーレィ＋ザーレィ＋ブルドルン戦（幻影投影装置×3・勝利で3点魔晶石×36個＝108MP回収！）", accentStyle = "combat"))
                } else if (!state.flag("gr_ep6_reactor_booted")) {
                    out.add(ScenarioChoiceOption("gr_ep6_boot_reactor", "🔋", "【廃坑道Lv1〜4探索】回収魔晶石（90MP以上）で魔動炉を起動し、Lv2〈魔動式扉鍵〉でLv3電撃扉を解錠して最深部へ", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep6_rauda_boss", "🔥", "【第6話決戦】奴隷売買現場：神殿騎士団長ラウダ・シラージュ＋黒衣の射手＋匪賊の首領戦（ファディヤ＆ヒルド救出！）", accentStyle = "combat"))
                }
            }
            7 -> {
                if (!state.flag("gr_ep7_jake_caught")) {
                    out.add(ScenarioChoiceOption("gr_ep7_patrol_jake", "🪺", "【第7話前半】前金2,400G＆ファディヤ加入・営巣地巡回チャレンジで密猟者ジェイク捕縛＆タビット魔術師アルナブ加入", accentStyle = "check"))
                } else if (!state.flag("gr_ep7_ambush_picked")) {
                    out.add(ScenarioChoiceOption("gr_ep7_pick_camp", "🦅", "【待ち伏せ推理：本命】敵の真の狙いは『黄金のキャラバンの野営地』だと見抜いて防衛網を張る！（急行疲労回避）", accentStyle = "primary"))
                    out.add(ScenarioChoiceOption("gr_ep7_pick_nest", "⛰", "【待ち伏せ推理：営巣地】グリフォン営巣地の岩場に張る（外れた場合は野営地へ急行し疲労点+2）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep7_troll_boss", "⚔️", "【第7話決戦】野営地防衛戦：アビスタトゥートロール＋堕ちた魔法使い＋ボルグハイランダー＋黒衣の射手戦", accentStyle = "combat"))
                }
            }
            8 -> {
                if (!state.flag("gr_ep8_archive_done")) {
                    out.add(ScenarioChoiceOption("gr_ep8_archive", "📚", "【第8話導入】仔グリフォン『成長後』覚醒！前金2,700G＆リームの資料調査チャレンジ＋別働プラトーン派遣", accentStyle = "check"))
                } else if (!state.flag("gr_ep8_kussini_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep8_mashariki_maghari", "📜", "【遺跡①＆③調査】マシャリキ遺跡で〈マシャリキの古文書〉＆マグハリ村で地下鉄道パスコード・〈聖堂騎士の遺品〉入手", accentStyle = "check"))
                    if (state.flag("gr_ep8_side_ruins_done")) {
                        out.add(ScenarioChoiceOption("gr_ep8_kussini_battle", "🤖", "【遺跡②クッシーニ丘】インサイドバルバ戦（修復装置ギミック・勝利で〈古オーレルム地方語の辞書〉［逆さ読み＝悪意］＆遺品入手！）", accentStyle = "combat"))
                    }
                } else {
                    out.add(ScenarioChoiceOption("gr_ep8_cathedral_boss", "⛪", "【第8話決戦】マーティアス大聖堂地下：6つの聖句＆真の名『ニミア・キィフラ』で魔神ホローンダーヤを祓いサヤリを救出！", accentStyle = "combat"))
                }
            }
            9 -> {
                if (!state.flag("gr_ep9_hammer_awakened")) {
                    out.add(ScenarioChoiceOption("gr_ep9_truth_hammer", "🔨", "【第9話導入】10年前の真相とサヤリの潔白証明！〈古びた手槌〉が伝説の〈焔蠍の鍛槌〉へ覚醒＆サヤリ加入", accentStyle = "primary"))
                } else if (!state.flag("gr_ep9_bison_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep9_bison_festival", "🦬", "【第9話前半】塞ぎ込むウルリサと挑む『バイソン狩猟祭』（オーレルムバイソン群＆馬防柵・勝利で双子『成長後』覚醒！）", accentStyle = "combat"))
                } else if (!state.flag("gr_ep9_quaheri_traced")) {
                    out.add(ScenarioChoiceOption("gr_ep9_quaheri_investigate", "🕵️", "【第9話後半】塩の町クワヘリ調査：薬師ダワー証言でアーティアの矛盾を暴き下町アジトを尾行特定（DC15）", accentStyle = "check"))
                } else {
                    val mercy = state.flag("gr_ep9_hand_mercy")
                    out.add(ScenarioChoiceOption("gr_ep9_toggle_mercy", "🤝", "【手心宣言切替】現在：${if (mercy) "ON（アーティアを生け捕りにして第10話で30年前の黒幕証言を得る！）" else "OFF（通常討伐・タップで手心宣言ONへ切替）"}", accentStyle = "sub"))
                    out.add(ScenarioChoiceOption("gr_ep9_artia_boss", "⚔️", "【第9話決戦】クワヘリ下町アジト：手練の暗殺者アーティア＋長弓兵＋腕利きの傭兵戦（ギミック：カーテン・大鏡）", accentStyle = "combat"))
                }
            }
            10 -> {
                if (!state.flag("gr_ep10_crystal_received")) {
                    out.add(ScenarioChoiceOption("gr_ep10_bwana_pesa", "🦅", "【第10話前半】アーティアの告白（30年前の神官ワリムの扇動）＆“金色のグリフォン”ブワナ・ペサ謁見（〈螺旋水晶〉授与！）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep10_yamiademia_boss", "🌪", "【第10話決戦】嵐の救援戦：“三彩の魔女”ヤミアデミア（人間形態→魔人形態変身！）＋アラクルーデル＋アンドロスコーピオン戦", accentStyle = "combat"))
                }
            }
            11 -> {
                if (!state.flag("gr_ep11_palace_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep11_trifa_star", "🌟", "【第11話前半】トリファ名工ノルハン入門→ナザレア大灯台地下から『星域の荒野』4星座パズル＆炎の宮殿戦へ", accentStyle = "combat"))
                } else if (!state.flag("gr_ep11_beast_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep11_beast_boss", "🔥", "【第11話決戦】無貌の神の神殿：守護巨獣『獣の分身』（3部位）戦！（ギミック：隕石・岩）", accentStyle = "combat"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep11_boon_treasure", "💎", "【魔剣の恩恵③：宝（True END推奨）】〈紅金〉×24個を授かる（第12話で2個目の〈時の卵〉を鍛造可能！）", accentStyle = "primary"))
                    out.add(ScenarioChoiceOption("gr_ep11_boon_power", "⚔️", "【魔剣の恩恵①：力】パーティ全員が経験点 +2,400 EXP を授かる", accentStyle = "sub"))
                    out.add(ScenarioChoiceOption("gr_ep11_boon_wealth", "💰", "【魔剣の恩恵②：財】金貨 +24,000G（頭割り分配）を授かる", accentStyle = "sub"))
                }
            }
            12 -> {
                if (!state.flag("gr_ep12_barbaroi_cleared")) {
                    out.add(ScenarioChoiceOption("gr_ep12_dragon_audience", "🐉", "【第12話前半】ファディヤ『成長後』覚醒・山小屋でのサヤリ＆ルシア＆ニオ遭遇・黄金竜謁見と雪原蛮族討伐戦！", accentStyle = "combat"))
                } else if (!state.flag("gr_ep12_egg_forged")) {
                    val kugane = ScenarioPartyHelper.countItem(party, "gr_itm_kugane", "紅金")
                    val eggCnt = 1 + (kugane / 24)
                    out.add(ScenarioChoiceOption("gr_ep12_forge_eggs", "🥚", "【黄金竜の息吹】ゼンドリファーエンの極高温ブレスと〈焔蠍の鍛槌〉で〈時の卵〉×${eggCnt}個を鍛造し帰還宴（+12,000G）を開く！", accentStyle = "primary"))
                } else if (!state.flag("gr_ep12_nio_duel_done")) {
                    out.add(ScenarioChoiceOption("gr_ep12_nio_duel", "❄️", "【第12話決戦】雪夜の決闘：“不完全な吸血鬼”ニオ＋ガストビショップ戦（キャラバン支援+1・通常武器無効注意！）", accentStyle = "combat"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep12_spare_nio", "🤝", "【運命の選択A】親友ニオの命を救い生かす（「ニオが生存」→真黒幕のヒント＆エピローグ『贖罪』解放！）", accentStyle = "primary"))
                    out.add(ScenarioChoiceOption("gr_ep12_slay_nio", "🗡", "【運命の選択B】親友としてのけじめをつけ、ニオに引導を渡す", accentStyle = "warn"))
                }
            }
            13 -> {
                if (!state.flag("gr_end_questions_answered")) {
                    out.add(ScenarioChoiceOption("gr_end_quiz", "⚖️", "【最終章：故郷マカブ帰還】すべての真相を暴く『問1（黒幕10択）＆問2（目的）』に解答する", accentStyle = "primary"))
                } else if (!state.flag("gr_end_walim_defeated")) {
                    val chainNote = if (state.flag("gr_end_wrong_mastermind")) "［漆黒の鎖-2状態］" else "［黒幕看破・万全状態！］"
                    out.add(ScenarioChoiceOption("gr_end_walim_boss", "🔥", "【最終決戦】無貌の女神の神殿：“邪神の使徒”古老ワリム＋ワフーシュ群＋ザルバード戦！$chainNote", accentStyle = "combat"))
                } else {
                    val eggs = ScenarioPartyHelper.countItem(party, "gr_itm_egg_of_time", "時の卵")
                    if (eggs >= 2) {
                        out.add(ScenarioChoiceOption("gr_end_true_both", "🌟", "【問3：2個の〈時の卵〉を使用（完全救済 True END！）】妹マウアーを人に戻し、かつ生贄の魔方陣と黒蓮の印も完全消滅させる！", accentStyle = "primary"))
                    }
                    out.add(ScenarioChoiceOption("gr_end_choice_mauer", "❄️", "【問3：End A】〈時の卵〉で氷棺の妹マウアーの血の契りを解き、人間に戻す", accentStyle = "sub"))
                    out.add(ScenarioChoiceOption("gr_end_choice_makab", "🏜", "【問3：End B】〈時の卵〉で生贄の魔方陣を消し去り、マカブの村人たちと自身の黒蓮の印を救う", accentStyle = "sub"))
                }
            }
            else -> {
                out.add(ScenarioChoiceOption("gr_postgame_review", "📖", "キャンペーン回顧録＆全25種バトルギミック図鑑を閲覧する", accentStyle = "primary"))
            }
        }

        // 共通キャラバンメニュー
        out.add(ScenarioChoiceOption("gr_platoon_menu", "🦅", "プラトーン編成・人材雇用・全36種専用装備・修復メニュー", accentStyle = "sub"))
        if (ep >= 2) {
            out.add(ScenarioChoiceOption("gr_gold_forge", "✨", "黄金呪刻鍛冶工房（新規呪刻・〈紅金〉強化・呪刻点修理）", accentStyle = "sub"))
        }
        out.add(ScenarioChoiceOption("gr_rest_recover", "⛺", "野営睡眠（3h／6h）または〈ヴィゴラスハーブ／タブレット〉で疲労点を回復", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("gr_gimmick_codex", "📘", "『グリフォンロード』バトルギミック全25種＆ルール早見表", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("gr_return_map", "🗺", "オーレルム世界地図へ戻る（自動セーブ）", accentStyle = "sub"))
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
        val ep = currentEpisode(state)
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val pcCount = party.size.coerceAtLeast(1)

        when (choice.id) {
            "gr_return_map" -> onNavigateWorldMap()
            "gr_platoon_menu" -> showPlatoonManagerDialog(context, ep.coerceAtLeast(1)) { onUpdated() }
            "gr_gold_forge" -> showGoldEnchantmentForgeDialog(context) { onUpdated() }
            "gr_rest_recover" -> showFatigueRecoveryDialog(context, state, onUpdated)
            "gr_gimmick_codex", "gr_postgame_review" -> showBattleGimmickCodexDialog(context)

            "gr_solo_play_bonus" -> {
                state.setFlag("gr_solo_bonus_applied", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 0, 1000, 0, "グリフォンロード1人プレイ開始ボーナス（p.4）")
                state.appendSystem("🌟 1人プレイ特別ルール（Book p.4）を適用し、+1,000 EXP を獲得しました！（キャラクター画面でファイター1Lvまたは冒険者Lv2への成長を行えます）")
                onUpdated()
            }

            // -------------------- OP --------------------
            "gr_op_depart_desert" -> {
                RaxiaWorldRepository.advanceWorldHours(context, 24 * 7)
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_zelgafort")
                state.setCount("gr_episode", 1)
                state.currentRoomId = "GR_ZELGA"
                state.visitedRooms.add("GR_ZELGA")
                state.appendNpc(
                    "バセル・ドゥワリ",
                    "砂漠を渡る行商人",
                    "🐪",
                    "#F59E0B",
                    "「7日間のゼルガ砂漠越え、よく耐え抜いたな！あれが魔動列車の西の終着駅にして砦町ゼルガフォートだ。俺は宿酒場〈石竜のねぐら亭〉にいるから、困ったらいつでも顔を出せ。まずはワリム殿に紹介された職人アシム・マハードを訪ねてみな！」"
                )
                onUpdated()
            }

            // -------------------- EPISODE 1 --------------------
            "gr_ep1_crime_scene" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep1_escape",
                        title = "第1話：アシム殺害現場の調査＆警備網からの緊急離脱（p.29）",
                        skillKind = CheckSkillKind.SEARCH_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 9
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep1_scene_checked", true)
                    ScenarioPartyHelper.grantItem(context, "gr_itm_old_hand_hammer", "古びた手槌", "gear", "キャンペーン重要品", 0, 1)
                    val addTime = if (res.overallSuccess) 2 else 4
                    state.setCount("gr_ep1_time", addTime)
                    state.appendGm("アシムの工房は何者かに襲撃されていた！事切れたアシムが守り抜いた隠し床から謎の鍛冶槌〈古びた手槌〉を入手し、濡れ衣を着せようとする追手から路地裏へ脱出した！（現在経過時間値: +$addTime）")
                    onUpdated()
                }
            }
            "gr_ep1_city_trace" -> {
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "🕵️",
                    title = "第1話：ゼルガフォート脱出ルート＆聞き込み（経過時間管理）",
                    subtitle = "経過時間が7以下なら疲労点+1、8〜10なら疲労点+2、11以上なら疲労点+4で地下水路へ突入します（p.30）。",
                    items = arrayOf(
                        "🍺 〈石竜のねぐら亭〉のバセル＆テケルロコ信徒ウルリサと話し地下水路の入口を聞く（+3時間・『ウルリサの決意』獲得！）",
                        "🗝 遺跡ギルドの逃がし屋に500G支払って最短で地下水路へ案内してもらう（+1時間・『ウルリサの決意』も回収）",
                        "🏰 城門・空き家をくまなく回って自力で地下水路を突き止める（+6時間・『ウルリサの決意』獲得）"
                    )
                ) { pick ->
                    when (pick) {
                        1 -> {
                            if (ScenarioPartyHelper.payPartyGold(context, 500, "ゼルガフォート逃がし屋案内料")) {
                                state.addCount("gr_ep1_time", 1)
                            } else {
                                Toast.makeText(context, "500G不足のためバセルの伝手を頼りました", Toast.LENGTH_SHORT).show()
                                state.addCount("gr_ep1_time", 3)
                            }
                        }
                        2 -> state.addCount("gr_ep1_time", 6)
                        else -> state.addCount("gr_ep1_time", 3)
                    }
                    state.setFlag("gr_ulrisa_resolve", true)
                    state.setFlag("gr_ep1_city_investigated", true)
                    val t = state.count("gr_ep1_time", 5)
                    val fat = when {
                        t <= 7 -> 1
                        t <= 10 -> 2
                        else -> 4
                    }
                    addPartyFatigue(context, state, fat)
                    state.appendNpc(
                        "ウルリサ",
                        "“英雄を導く神”テケルロコの神官戦士",
                        "✨",
                        "#38BDF8",
                        "「あなたたちも試練に立ち向かう旅人なのですね！私は双子の姉サウリルと一緒にバルサゴの市へ向かうところです。どんな過酷な運命でも自分の足で乗り越えてみせます！（フラグ『ウルリサの決意』記録 ／ 経過時間:$t → 疲労点+$fat）」"
                    )
                    onUpdated()
                }
            }
            "gr_ep1_sewer_right" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep1_sewer_r",
                        title = "第1話地下水路（右ルート）：アンデッド撃退チャレンジ（p.31）",
                        skillKind = CheckSkillKind.SEARCH_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep1_sewer_checked", true)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendGm("地下水路のアンデッド群を退けて出口の崖っぷちへ到達！そこには暗殺者の追手部隊が待ち構えていた！")
                    onUpdated()
                }
            }
            "gr_ep1_sewer_left" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep1_sewer_l",
                        title = "第1話地下水路（左ルート）：汚濁激流・生命抵抗力判定（p.31）",
                        skillKind = CheckSkillKind.VIT_RESIST,
                        mode = CheckExecutionMode.PARTY_INDIVIDUAL_SAVE,
                        targetDc = 12
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep1_sewer_checked", true)
                    if (res.successCount < party.size) addPartyFatigue(context, state, 1)
                    state.appendGm("激流の水路を抜け、出口の崖っぷちへ到達！暗殺者部隊との決戦が始まる！")
                    onUpdated()
                }
            }
            "gr_ep1_battle" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep1",
                        title = "第1話『陰謀の幕開け』：見習い暗殺者＋匪賊の雑兵＋堕ちた魔法使い戦",
                        monsters = listOf(
                            "mon_gr_apprentice_assassin" to 1,
                            "mon_人族_lv2_匪賊の雑兵" to 1,
                            "mon_gr_fallen_mage" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(3),
                        griffonGimmickTag = "ep1_cliff_rock"
                    )
                )
            }

            // -------------------- EPISODE 2 --------------------
            "gr_ep2_applause" -> {
                state.currentRoomId = "GR_BALSAGO"
                state.visitedRooms.add("GR_BALSAGO")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep2_belfana",
                        title = "第2話チャレンジ：旅芸人ベルファナの大道芸公演【喝采】獲得（p.34）",
                        skillKind = CheckSkillKind.CLIMB_JUMP,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep2_applause_done", true)
                    val applause = if (res.overallSuccess) ((res.highestTotal - 8).coerceIn(2, 5)) else 1
                    state.setCount("gr_applause", applause)
                    val showPayTotal = maxOf(240, applause * 420)
                    val perPcPay = (showPayTotal / pcCount).coerceAtLeast(60)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, perPcPay, 0, 5, "ベルファナ公演ギャラ（喝采$applause：計${showPayTotal}G分配）")
                    state.appendNpc(
                        "ユシフ＆ベルファナ",
                        "黄金呪刻師＆旅芸人一座",
                        "🎭",
                        "#F59E0B",
                        "「大盛況だ！（獲得【喝采】:$applause → 出演料計${showPayTotal}G！）${if (applause >= 2) "ユシフの黄金呪刻工房が2割引き" else ""}${if (applause >= 3) "、さらにカジムの武具屋も2割引き" else ""}で利用できるぞ！」"
                    )
                    onUpdated()
                }
            }
            "gr_ep2_night_capture" -> {
                state.appendNpc(
                    "ウルリサ",
                    "テケルロコの神官戦士",
                    "🛡",
                    "#38BDF8",
                    "「夜市の柵を破って野生のハンマーヘッドが暴れています！［部位：胴体］のHPを0にすれば捕獲士さんたちが傷つけずに生け捕り（報酬満額2,400G）にできます！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep2_capture",
                        title = "第2話前半：夜のハンマーヘッド捕獲戦（ギミック：捕獲士）",
                        monsters = listOf("mon_gr_hammerhead" to 1),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep2_capture"
                    )
                )
            }
            "gr_ep2_search_cub" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep2_cub_trace",
                        title = "第2話後半チャレンジ：双子姉サウリルと追う仔グリフォン捜索（p.37）",
                        skillKind = CheckSkillKind.SEARCH_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep2_cub_found", true)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendNpc(
                        "サウリル",
                        "双子の姉・真語魔術師",
                        "🔮",
                        "#A78BFA",
                        "「見つけたわ！あの武装商人……ただの密猟者じゃない、蛮族の気配がする！黄金の仔グリフォンを取り戻しましょう！」"
                    )
                    onUpdated()
                }
            }
            "gr_ep2_poacher_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep2_boss",
                        title = "第2話決戦：密猟者（武装商人→レッサーオーガ変身！）＆ハンマーヘッド戦",
                        monsters = listOf("mon_gr_armed_merchant" to 1, "mon_gr_hammerhead" to 1),
                        leaderSwordShards = pcCount.coerceAtMost(4),
                        griffonGimmickTag = "ep2_poacher"
                    )
                )
            }

            // -------------------- EPISODE 3 --------------------
            "gr_ep3_night_watch" -> {
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1200 / pcCount, 0, 0, "第3話バルサゴからの餞別（計1,200G）")
                ScenarioPartyHelper.grantItem(context, "gr_itm_golden_mead", "金色の蜂蜜酒", "gear", "ポーション類", 50, 2)
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep3_watch",
                        title = "第3話チャレンジ：野営見張り3交代＆夜襲魔神迎撃（p.41）",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep3_watch_done", true)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendNpc(
                        "デミル",
                        "キャラバン出入りの行商人",
                        "🍯",
                        "#F59E0B",
                        "「助かったよ！餞別の1,200Gに加えて、俺の荷からプラトーン装備も1割引きで譲るぜ。それと……ダドワミの宿酒場〈黄昏仔猫亭〉の看板娘にこの〈金色の蜂蜜酒〉でプロポーズしたいんだが、街が奇妙な霧に包まれていてな……！」"
                    )
                    onUpdated()
                }
            }
            "gr_ep3_abashira_quest" -> {
                state.currentRoomId = "GR_ABASHIRA"
                state.visitedRooms.add("GR_ABASHIRA")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_dadoami")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep3_abashira_chk",
                        title = "第3話アバシーラ村救援チャレンジ（報酬計2,400G・p.42）",
                        skillKind = CheckSkillKind.SEARCH_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 2400 / pcCount, 0, 5, "アバシーラの村救援報酬（計2,400G）")
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendGm("アバシーラの村を脅かしていた小魔神を掃討し謝礼2,400Gを受け取った！続けて時計塔の街ダドワミの魔域（脅威度4）調査へ向かおう。")
                    onUpdated()
                }
            }
            "gr_ep3_dadoami_puzzle" -> {
                state.currentRoomId = "GR_DADOAMI"
                state.visitedRooms.add("GR_DADOAMI")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_dadoami")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep3_dadoami_5dist",
                        title = "第3話：“奈落の魔域”ダドワミ5区画調査（中央区精神抵抗DC11・東区時計塔ティダン像回収→西区シーン神殿献納・pp.43-45）",
                        skillKind = CheckSkillKind.MND_RESIST,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep3_dadoami_ready", true)
                    if (res.overallSuccess) {
                        state.setFlag("gr_ep3_moon_sun_blessing", true)
                        state.appendGm("✨ 27年前の記憶を再現する魔域の謎を解明！東区時計塔の炸裂罠をかいくぐって〈太陽神ティダン像〉を回収し、西区シーン神殿へ献納したことで【月神の加護＆太陽神の加護】を獲得！さらに店員の名が『トレミ』であることを突き止めた！")
                    } else {
                        addPartyFatigue(context, state, 1)
                        state.appendGm("幻影の祭事に惑わされ疲労点+1を受けたものの、時計塔と神殿の記録から北区〈黄昏仔猫亭〉の店員の名が『トレミ』であることを突き止め、魔域の核へ突入する！")
                    }
                    onUpdated()
                }
            }
            "gr_ep3_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep3",
                        title = "第3話『黄金のキャラバンへ』：〈黄昏仔猫亭〉アザービースト＋インプ＋ヌズマル戦",
                        monsters = listOf(
                            "mon_魔神_lv4_アザービースト" to 1,
                            "mon_魔神_lv2_インプ" to 1,
                            "mon_魔神_lv3_ヌズマル" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(4),
                        partyAmbushBonus = state.flag("gr_ep3_moon_sun_blessing"),
                        griffonGimmickTag = "ep3_tavern"
                    )
                )
            }

            // -------------------- EPISODE 4 --------------------
            "gr_ep4_caravan_work" -> {
                state.currentRoomId = "GR_CAMP"
                state.visitedRooms.add("GR_CAMP")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_caravan_camp")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep4_griffon_care",
                        title = "第4話仕事チャレンジ：「金鷲獅子の世話」＆情報収集3件（目標値12・pp.49-50）",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 12
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep4_work_done", true)
                    state.visitedRooms.addAll(listOf("GR_HUMA", "GR_NUI"))
                    val finishIntro: (String) -> Unit = { gName ->
                        Sw25Database.getInstance(context).setKv("sw25_griffon_wing_friend_name", gName)
                        state.appendNpc(
                            "メゼー・クセナウイ",
                            "“黄金のキャラバン”カビ筆頭長老",
                            "🦅",
                            "#F59E0B",
                            "「ようこそ黄金のキャラバンへ！仔グリフォン『$gName』もお前たちを『翼の友』と認めたようだ。情報によれば〈時の卵〉の手がかりは無法都市ヒューマの豪商ヘキマ、〈古びた手槌〉に関わる希少金属〈紅金〉はヌイ高弟の遺跡にある。カビ・ディクシャかカビ・ルドラ、どちらの依頼を受けるか選ぶがよい！」"
                        )
                        onUpdated()
                    }
                    if (res.overallSuccess) {
                        val et = EditText(context).apply {
                            setText(Sw25Database.getInstance(context).getKv("sw25_griffon_wing_friend_name", "グハーフラ"))
                            hint = "仔グリフォンの名前（未入力時：グハーフラ）"
                        }
                        AlertDialog.Builder(context)
                            .setTitle("🦅 「金鷲獅子の世話」成功！仔グリフォン自由命名")
                            .setMessage("目標値12成功により、黄金の仔グリフォンに好きな名前を授け『翼の友』の称号を得られます（Book p.49）。")
                            .setView(et)
                            .setPositiveButton("命名する") { _, _ ->
                                finishIntro(et.text.toString().trim().ifBlank { "グハーフラ" })
                            }
                            .setCancelable(false)
                            .show()
                    } else {
                        finishIntro("グハーフラ")
                    }
                }
            }
            "gr_ep4_huma_branch" -> {
                state.currentRoomId = "GR_HUMA"
                state.setFlagString("gr_ep4_branch", "huma")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep4_huma",
                        title = "第4話分岐A（ヒューマ）：盗賊アジト戦（ギミック：盗賊の弓兵・囚われた人々救出）",
                        monsters = listOf(
                            "mon_人族_lv4_匪賊の首領" to 1,
                            "mon_gr_black_clad_archer" to 1,
                            "mon_人族_lv2_匪賊の雑兵" to 2
                        ),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep4_huma_archers"
                    )
                )
            }
            "gr_ep4_nui_branch" -> {
                state.currentRoomId = "GR_NUI"
                state.setFlagString("gr_ep4_branch", "nui")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep4_nui",
                        title = "第4話分岐B（ヌイ遺跡）：ガストナイト＋ダンジョンキーパー＋ガーゴイル戦（銀・銅の魔方陣）",
                        monsters = listOf(
                            "mon_魔法生物_lv4_ガストナイト" to 1,
                            "mon_gr_dungeon_keeper" to 1,
                            "mon_魔法生物_lv3_ガーゴイル" to 1
                        ),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep4_nui_circles"
                    )
                )
            }
            "gr_ep4_return_battle" -> {
                state.currentRoomId = "GR_CAMP"
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep4_return",
                        title = "第4話決戦：キャラバン帰途合流戦（腕利きの傭兵＋ボルグ＋堕ちた魔法使い・馬車防衛）",
                        monsters = listOf(
                            "mon_人族_lv5_腕利きの傭兵" to 1,
                            "mon_蛮族_lv3_ボルグ" to 2,
                            "mon_gr_fallen_mage" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(5),
                        griffonGimmickTag = "ep4_wagons"
                    )
                )
            }

            // -------------------- EPISODE 5 --------------------
            "gr_ep5_river_crab" -> {
                state.currentRoomId = "GR_AILIA"
                state.visitedRooms.addAll(listOf("GR_AILIA", "GR_NEJD"))
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ailia_aliia")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep5_crab",
                        title = "第5話渡河①：ゴード大河水中戦（アイスジャイアントクラブ＋ジャイアントクラブ・川藻の繁殖域）",
                        monsters = listOf(
                            "mon_gr_ice_giant_crab" to 1,
                            "mon_動物_lv4_ジャイアントクラブ" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(4),
                        griffonGimmickTag = "ep5_riverweed"
                    )
                )
            }
            "gr_ep5_river_dappaf" -> {
                state.currentRoomId = "GR_AILIA"
                state.visitedRooms.addAll(listOf("GR_AILIA", "GR_NEJD"))
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ailia_aliia")
                state.setFlag("gr_ep5_crossed_river", true)
                state.setFlag("gr_ep5_hild_quest", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2700 / pcCount, 0, 0, "第5話キャラバン前金（計2,700G）")
                state.appendNpc(
                    "ダッパーフ",
                    "河港プレジピオの老渡し守",
                    "⛵",
                    "#38BDF8",
                    "「『水迎えの儀式』で定期船は止まっておるが、サンシャイン駅方面で行方不明になった孫娘ヒルドを探してくれるなら、わしの小舟でただで対岸アリイアへ渡してやろう！」"
                )
                onUpdated()
            }
            "gr_ep5_road_speed" -> {
                state.currentRoomId = "GR_NEJD"
                ScenarioPartyHelper.payPartyGold(context, 20 * pcCount, "アリイア〜ネジュドナジュ乗合馬車運賃(1人20G)")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep5_speed",
                        title = "第5話道中チャレンジ：ネジュドナジュ急行【移動速度】獲得（目標値12・p.61）",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 12
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep5_road_speed_done", true)
                    val speed = if (res.overallSuccess) 3 else 2
                    state.setCount("gr_ep5_speed_score", speed)
                    if (speed >= 3) {
                        state.appendGm("✨ 【移動速度:$speed】迅速な行軍でネジュドナジュ到着！村人が襲われる前に駆けつけ、ヴァンパイアハウンドの事前『吸血狂い』強化を阻止した！")
                    } else {
                        state.appendGm("⚠ 【移動速度:$speed（2以下）】到着がわずかに遅れ、既に血を啜ったヴァンパイアハウンドが『吸血狂い』強化状態で襲いかかってくる！")
                    }
                    onUpdated()
                }
            }
            "gr_ep5_nejd_battle" -> {
                val slow = state.count("gr_ep5_speed_score", 3) <= 2
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep5_hound",
                        title = "第5話決戦：ネジュドナジュ夜襲（ヴァンパイアハウンド＋ゾンビ＋ブラッドリング）",
                        monsters = listOf(
                            "mon_gr_vampire_hound" to 1,
                            "mon_アンデッド_lv2_ゾンビ" to 2,
                            "mon_アンデッド_lv3_ブラッドリング" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(5),
                        enemyPreBuffed = slow,
                        griffonGimmickTag = "ep5_indoors"
                    )
                )
            }

            // -------------------- EPISODE 6 --------------------
            "gr_ep6_station_info" -> {
                state.currentRoomId = "GR_SUNSHINE"
                state.visitedRooms.add("GR_SUNSHINE")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ruduk")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 3000 / pcCount, 0, 0, "第6話メゼー・シュルカ前金（計3,000G）")
                unlockPlatoonMembers(context, listOf("plt_yazan", "plt_haris"))
                val roster = loadPlatoonRoster(context)
                roster.firstOrNull { it.id == "plt_yazan" }?.let {
                    if (it.activeLine == "none") it.activeLine = "front"
                }
                savePlatoonRoster(context, roster)
                val kadeaBonus = if (roster.any { it.id == "plt_kadea" && it.unlocked }) 2 else 0
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep6_info",
                        title = "第6話サンシャイン駅調査＆仕事チャレンジ（カデアボーナス+$kadeaBonus・pp.65-66）",
                        skillKind = CheckSkillKind.GATHER_INFO,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 13,
                        extraFlatBonus = kadeaBonus
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep6_station_done", true)
                    state.appendNpc(
                        "リーム・ルアウダ＆ハリス",
                        "ティダン司祭＆メリアの神殿騎士",
                        "☀️",
                        "#F59E0B",
                        "「情報屋ティフルの証言通り、閉鎖された廃坑道に神殿騎士団の一部が出入りしています！騎士ハリスもプラトーンとして同行します。魔動昇降機を動かすには保管庫の魔晶石で魔動炉（90MP以上）を起動しなければなりません！」"
                    )
                    onUpdated()
                }
            }
            "gr_ep6_storage_battle" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep6_storage",
                        title = "第6話廃坑道保管庫：シャザーレィ＋ザーレィ＋ブルドルン戦（幻影投影装置×3）",
                        monsters = listOf(
                            "mon_魔動機_lv5_シャザーレィ" to 1,
                            "mon_魔動機_lv3_ザーレィ" to 1,
                            "mon_魔動機_lv4_ブルドルン" to 1
                        ),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep6_hologram"
                    )
                )
            }
            "gr_ep6_boot_reactor" -> {
                ScenarioPartyHelper.grantItem(context, "gr_itm_magitech_door_key", "魔動式扉鍵", "gear", "キャンペーン重要品", 0, 1)
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep6_mine_explore",
                        title = "第6話廃坑道Lv1〜4：魔動炉起動（108MP中90MP投入）＆Lv2落盤〈魔動式扉鍵〉回収・Lv3電撃扉解錠（pp.68-69）",
                        skillKind = CheckSkillKind.DISARM_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 12
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep6_reactor_booted", true)
                    // 余剰の3点魔晶石6個(=18MP分)をパーティに付与！
                    ScenarioPartyHelper.grantItem(context, "itm_mana_crystal_3", "魔晶石（3点）", "skill_item", "魔晶石", 300, 6)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendGm("🔋 保管庫の3点魔晶石36個（計108MP）のうち30個（90MP）を魔動炉へ投入して昇降機を完全起動！（残り〈魔晶石（3点）〉×6個を獲得！）Lv2落盤から回収した〈魔動式扉鍵〉でLv3電撃扉を開き、子供たちが囚われた大階段ホールへ突入する！")
                    onUpdated()
                }
            }
            "gr_ep6_rauda_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep6_boss",
                        title = "第6話『腐った太陽』決戦：神殿騎士団長ラウダ・シラージュ＋黒衣の射手＋匪賊の首領戦",
                        monsters = listOf(
                            "mon_gr_boss_rauda" to 1,
                            "mon_gr_black_clad_archer" to 2,
                            "mon_人族_lv4_匪賊の首領" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(5),
                        griffonGimmickTag = "ep6_scrap_stairs"
                    )
                )
            }

            // -------------------- EPISODE 7 --------------------
            "gr_ep7_patrol_jake" -> {
                state.currentRoomId = "GR_RUDUK"
                state.visitedRooms.add("GR_RUDUK")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2400 / pcCount, 0, 0, "第7話前金（計2,400G）")
                unlockPlatoonMembers(context, listOf("plt_fadiya", "plt_arnab"))
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep7_jake",
                        title = "第7話チャレンジ：営巣地巡回＆密猟者ジェイク捕縛・ならず者襲撃撃退（pp.73-75）",
                        skillKind = CheckSkillKind.STEALTH_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 13
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep7_jake_caught", true)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendNpc(
                        "ファディヤ＆アルナブ",
                        "黄金呪刻師見習い＆タビット魔術師",
                        "🐰",
                        "#A78BFA",
                        "「捕まえた密猟者ジェイクの証言で、麻薬〈アビススナッフ〉で強化されたトロール部隊が今夜動くことが分かったよ！営巣地の4区画は陽動かもしれない……どこで待ち伏せする？」"
                    )
                    onUpdated()
                }
            }
            "gr_ep7_pick_camp" -> {
                state.setFlag("gr_ep7_ambush_picked", true)
                state.setFlag("gr_ep7_camp_ambush_hit", true)
                state.appendGm("🎯 名推理的中！営巣地への動きは陽動であり、本命の標的は『黄金のキャラバンの野営地』だった！疲労ゼロかつ万全の待ち伏せ態勢でトロール強襲部隊を迎え撃つ！")
                onUpdated()
            }
            "gr_ep7_pick_nest" -> {
                state.setFlag("gr_ep7_ambush_picked", true)
                addPartyFatigue(context, state, 2)
                state.appendGm("⚠ 営巣地に張っていたが敵の本隊は『黄金のキャラバンの野営地』を急襲していた！夜間急行により全員に【疲労点+2】が蓄積した状態で野営地防衛戦へ突入する！")
                onUpdated()
            }
            "gr_ep7_troll_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep7",
                        title = "第7話『密猟者たちの狂想曲』：アビスタトゥートロール＋堕ちた魔法使い＋ボルグハイランダー＋黒衣の射手戦",
                        monsters = listOf(
                            "mon_gr_abyss_tattoo_troll" to 1,
                            "mon_gr_fallen_mage" to 1,
                            "mon_蛮族_lv4_ボルグハイランダー" to 1,
                            "mon_gr_black_clad_archer" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(6),
                        partyAmbushBonus = state.flag("gr_ep7_camp_ambush_hit"),
                        griffonGimmickTag = "ep7_hollow_offfield"
                    )
                )
            }

            // -------------------- EPISODE 8 --------------------
            "gr_ep8_archive" -> {
                awakenPlatoonMembers(context, listOf("plt_griffon_cub"))
                state.currentRoomId = "GR_3RUINS"
                state.visitedRooms.addAll(listOf("GR_3RUINS", "GR_MARTIAS"))
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_martias")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2700 / pcCount, 0, 0, "第8話前金（計2,700G）")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep8_reem_research",
                        title = "第8話導入チャレンジ：リームの資料調査＆別働プラトーン派遣（目標値13・pp.79-80）",
                        skillKind = CheckSkillKind.LITERATURE_SEARCH,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 13
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep8_archive_done", true)
                    val gName = Sw25Database.getInstance(context).getKv("sw25_griffon_wing_friend_name", "グハーフラ")
                    state.appendGm("🦅✨ 旅を経て黄金の仔グリフォン『$gName』が逞しく成長し、プラトーン【ゴールデングリフォンの子供（成長後）】（攻+3/防+3/HP+20・3体守護）へ覚醒した！マーティアス大聖堂の異変とサヤリ幽閉を解くため、近郊3遺跡（マシャリキ・クッシーニ・マグハリ）を調査しよう！")
                    onUpdated()
                }
            }
            "gr_ep8_mashariki_maghari" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep8_two_ruins",
                        title = "第8話：マシャリキ廃墟遺跡＆マグハリ村郊外遺跡調査チャレンジ（pp.80-82）",
                        skillKind = CheckSkillKind.LORE_SAGE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 13
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep8_side_ruins_done", true)
                    ScenarioPartyHelper.grantItem(context, "gr_itm_mashariki_codex", "マシャリキの古文書", "gear", "キャンペーン重要品", 0, 1)
                    ScenarioPartyHelper.grantItem(context, "gr_itm_broken_marionette", "壊れたマリオネット", "gear", "キャンペーン重要品", 0, 1)
                    ScenarioPartyHelper.grantItem(context, "gr_itm_cathedral_knight_keepsake", "聖堂騎士の遺品", "gear", "キャンペーン重要品", 0, 1)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendGm("📜 マシャリキ遺跡で〈マシャリキの古文書〉（英雄＝ドゥヒア／賢者＝アディティ／友＝ラフィキ／信頼＝アミニ）を、マグハリ村で『地下鉄道共通パスコード』・〈壊れたマリオネット〉・〈聖堂騎士の遺品〉（謝礼2,100G対象）を入手した！残るクッシーニ丘の遺跡へ進もう。")
                    onUpdated()
                }
            }
            "gr_ep8_kussini_battle" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep8_barba",
                        title = "第8話クッシーニ丘の遺跡：インサイドバルバ戦（魔動機修復装置＆マナ供給装置）",
                        monsters = listOf("mon_gr_inside_barba" to 2),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep8_barba_devices"
                    )
                )
            }
            "gr_ep8_cathedral_boss" -> {
                state.currentRoomId = "GR_MARTIAS"
                state.appendGm("⛪ 地下鉄道坑を抜けてマーティアス大聖堂地下へ突入！6つの聖句台座の前で、魔神に憑依された大司祭ヒアナ・シェリアと聖堂騎士が立ち塞がる！\n💡 古文書と辞書の謎：『信頼＝アミニ』の逆さ読み＝『裏切り＝ニミア』、『友＝ラフィキ』の逆さ読み＝『敵＝キィフラ』。戦闘中のバトルギミックコマンドから真の名【ニミア・キィフラ】を詠唱せよ！")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep8_boss",
                        title = "第8話『大聖堂の闇の底にて』：魔神ホローンダーヤ＆聖堂騎士戦（ギミック：6つの聖句・真の名）",
                        monsters = listOf(
                            "mon_gr_holondaya" to 1,
                            "mon_gr_evil_knight" to 2
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(6),
                        griffonGimmickTag = "ep8_true_name"
                    )
                )
            }

            // -------------------- EPISODE 9 --------------------
            "gr_ep9_truth_hammer" -> {
                state.setFlag("gr_ep9_hammer_awakened", true)
                ScenarioPartyHelper.consumeItem(context, "gr_itm_old_hand_hammer", "古びた手槌", 1)
                ScenarioPartyHelper.grantItem(context, "gr_itm_flame_scorpion_hammer", "焔蠍の鍛槌", "gear", "キャンペーン重要品", 0, 1)
                unlockPlatoonMembers(context, listOf("plt_sayari"))
                state.appendNpc(
                    "サヤリ",
                    "双子の母・熟練の黄金呪刻師",
                    "🌙",
                    "#38BDF8",
                    "「10年前、吸血鬼と化した夫ジューアを私の手で討ったことを隠していたため、ウルリサとサウリルに辛い思いをさせてしまいました……。リーム新大司祭の【ディテクト・フェイス】でようやく潔白を証明でき、あなたたちが運んでくれた〈古びた手槌〉も真の姿――伝説の〈焔蠍の鍛槌〉へと目覚めました！」"
                )
                state.appendGm("しかし突然の重い真実に衝撃を受けたウルリサは塞ぎ込んでしまい（プラトーン修正値一時0）、母娘の絆を取り戻すためカビ部族の伝統行事『バイソン狩猟祭』へ挑むことになる！")
                onUpdated()
            }
            "gr_ep9_bison_festival" -> {
                state.currentRoomId = "GR_QUAHERI"
                state.visitedRooms.add("GR_QUAHERI")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_nazalea")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep9_bison",
                        title = "第9話前半『バイソン狩猟祭』：オーレルムバイソン群迎撃戦（ギミック：馬防柵×2）",
                        monsters = listOf("mon_gr_aurelm_bison" to 4),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep9_bison_fest"
                    )
                )
            }
            "gr_ep9_quaheri_investigate" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep9_quaheri_tail",
                        title = "第9話後半：クワヘリ闇カルテル調査（薬師ダワー証言→アーティア矛盾追及＆尾行 目標値15・pp.89-90）",
                        skillKind = CheckSkillKind.STEALTH_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 15
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep9_quaheri_traced", true)
                    state.setFlag("gr_ep9_hand_mercy", true) // デフォルトで手心宣言ON推奨
                    if (!res.overallSuccess) addPartyFatigue(context, state, 1)
                    state.appendGm("🕵️ 交易所・“草原の火”・薬師ダワーの証言を突き合わせ、女商人アーティアの証言の矛盾を看破！捕虜ジェイクの案内も得て下町の隠しアジトを特定した！（「手心宣言」ONで生け捕りにすれば背後の黒幕を吐かせることができる！）")
                    onUpdated()
                }
            }
            "gr_ep9_toggle_mercy" -> {
                val next = !state.flag("gr_ep9_hand_mercy")
                state.setFlag("gr_ep9_hand_mercy", next)
                Toast.makeText(context, "手心宣言を ${if (next) "ON（生け捕り）" else "OFF（討伐）"} に切り替えました", Toast.LENGTH_SHORT).show()
                onUpdated()
            }
            "gr_ep9_artia_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep9_artia",
                        title = "第9話『母と娘』決戦：手練の暗殺者アーティア＋長弓兵＋腕利きの傭兵戦",
                        monsters = listOf(
                            "mon_gr_boss_artia" to 1,
                            "mon_gr_longbowman" to 1,
                            "mon_人族_lv5_腕利きの傭兵" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(7),
                        subdueBossAtHpLe = if (state.flag("gr_ep9_hand_mercy")) 5 else 0,
                        griffonGimmickTag = "ep9_curtain_mirror"
                    )
                )
            }

            // -------------------- EPISODE 10 --------------------
            "gr_ep10_bwana_pesa" -> {
                state.currentRoomId = "GR_CAMP"
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_caravan_camp")
                val artiaAlive = state.flag("gr_artia_captured_alive")
                if (artiaAlive) {
                    state.appendNpc(
                        "アーティア",
                        "メゼー・ルドラの娘",
                        "🗡",
                        "#F59E0B",
                        "「……観念したわ。30年前、私にカビ・ルドラの宝〈焔蠍の鍛槌〉を盗み出すよう唆したのは、旅のライフォス神官と名乗っていた男――『ワリム』よ！あいつは最初から〈時の卵〉を狙っていたのよ！」"
                    )
                }
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 4200 / pcCount, 0, 10, "第10話カビ部族特別依頼報酬（計4,200G）")
                ScenarioPartyHelper.grantItem(context, "gr_itm_spiral_crystal", "螺旋水晶", "gear", "キャンペーン重要品", 0, 1)
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep10_rush",
                        title = "第10話：カビ・シュルカ救援急行チャレンジ（ディクシャの警告ボーナス+4適用・p.96）",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 15,
                        extraFlatBonus = 4
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep10_crystal_received", true)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 2)
                    state.appendGm("🦅✨ 伝説の“金色のグリフォン（ブワナ・ペサ）”との謁見を果たし、〈時の卵〉の鍛造法と〈紅金〉の秘密が封じられた〈螺旋水晶〉を授かった！直後、嵐の中でカビ・シュルカを強襲した“三彩の魔女”ヤミアデミアとの決戦へ駆けつける！")
                    onUpdated()
                }
            }
            "gr_ep10_yamiademia_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep10",
                        title = "第10話『嵐とともに』：“三彩の魔女”ヤミアデミア（人間形態→魔人形態）＋アラクルーデル＋アンドロスコーピオン戦",
                        monsters = listOf(
                            "mon_gr_yamiademia_human" to 1,
                            "mon_蛮族_lv5_アラクルーデル" to 1,
                            "mon_蛮族_lv5_アンドロスコーピオン" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(7),
                        griffonGimmickTag = "ep10_turbulence"
                    )
                )
            }

            // -------------------- EPISODE 11 --------------------
            "gr_ep11_trifa_star" -> {
                state.currentRoomId = "GR_TRIFA"
                state.visitedRooms.addAll(listOf("GR_TRIFA", "GR_NAZALEA"))
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_nazalea")
                // サヤリは第10話終盤にニオに連れ去られたため一時離脱
                val roster = loadPlatoonRoster(context)
                roster.firstOrNull { it.id == "plt_sayari" }?.let {
                    it.activeLine = "none"
                    it.unlocked = false
                }
                savePlatoonRoster(context, roster)
                ScenarioPartyHelper.grantItem(context, "gr_itm_star_palace_key", "宮殿の鍵", "gear", "キャンペーン重要品", 0, 1)
                state.currentRoomId = "GR_NAZALEA"
                state.appendGm("🌟 河辺の町トリファでファディヤを名工ノルハン・ダヤリに入門させた後、“流水の都”ナザレア大灯台の地下魔方陣から異界『星域の荒野』へ転移！蟹座・蠍座・烏座・熊座の4星座の導きに従い、墓地の葬儀チャレンジで〈宮殿の鍵〉を、疫病集落で『希望の欠片』を手に入れ、〈治療薬〉が眠る炎の宮殿へ挑む！")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep11_palace",
                        title = "第11話前半『星域の荒野・炎の宮殿』：ワーリングアッシュ＋ファントム＋ランタンヘッド戦（希望の力）",
                        monsters = listOf(
                            "mon_アンデッド_lv7_ワーリングアッシュ" to 1,
                            "mon_アンデッド_lv5_ファントム" to 1,
                            "mon_アンデッド_lv6_ランタンヘッド" to 1
                        ),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep11_hope_power"
                    )
                )
            }
            "gr_ep11_beast_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep11_beast",
                        title = "第11話『古よりきたれり』決戦：無貌の神の神殿・守護巨獣『獣の分身』（3部位）戦",
                        monsters = listOf("mon_gr_avatar_of_beast" to 1),
                        leaderSwordShards = pcCount.coerceAtMost(7),
                        partyAmbushBonus = true,
                        griffonGimmickTag = "ep11_meteor"
                    )
                )
            }
            "gr_ep11_boon_treasure", "gr_ep11_boon_power", "gr_ep11_boon_wealth" -> {
                when (choice.id) {
                    "gr_ep11_boon_treasure" -> {
                        ScenarioPartyHelper.grantItem(context, "gr_itm_kugane", "紅金", "gear", "希少素材", 1000, 24)
                        state.appendGm("💎 魔剣の恩恵『宝』を選択し、希少金属〈紅金〉×24個を授かった！（これで第12話で〈時の卵〉を【2個】作製し、妹マウアーと故郷マカブの両方を完全救済できる！）")
                    }
                    "gr_ep11_boon_power" -> {
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, 0, 2400, 0, "第11話・魔剣の恩恵『力』")
                        state.appendGm("⚔️ 魔剣の恩恵『力』を選択し、各PCが経験点 +2,400 EXP を授かった！")
                    }
                    else -> {
                        ScenarioPartyHelper.awardPartyGoldAndExp(context, 24000 / pcCount, 0, 0, "第11話・魔剣の恩恵『財』（計24,000G）")
                        state.appendGm("💰 魔剣の恩恵『財』を選択し、金貨24,000G（頭割り分配）を授かった！")
                    }
                }
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 6000 / pcCount, 1000, 35, "第11話『古よりきたれり』達成報酬")
                state.clearedRooms.add("GR_NAZALEA")
                state.setCount("gr_episode", 12)
                state.currentRoomId = "GR_SNOWPEAK"
                state.visitedRooms.add("GR_SNOWPEAK")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_goldran_peak")
                awakenPlatoonMembers(context, listOf("plt_fadiya"))
                ScenarioPartyHelper.grantItem(context, "gr_itm_snow_climbing_gear", "雪山登山道具", "gear", "キャンペーン重要品", 0, 1)
                ScenarioPartyHelper.grantItem(context, "gr_itm_snow_parka", "雪山用防寒服", "gear", "キャンペーン重要品", 0, 1)
                state.appendGm("🎉 第11話クリア！（+6,000G分配 / +1,000EXP）トリファでの修業を終えたファディヤが【ファディヤ（成長後）】（≫戦場呪刻・極：魔法武器化＆物理D+4）へ覚醒し、〈螺旋水晶〉の製法を解読！〈雪山登山道具〉と〈雪山用防寒服〉を携え、第12話の舞台“黄金竜の縄張り”雪峰へ登頂する！")
                onUpdated()
            }

            // -------------------- EPISODE 12 --------------------
            "gr_ep12_dragon_audience" -> {
                unlockPlatoonMembers(context, listOf("plt_sayari"))
                state.appendNpc(
                    "黄金竜ゼンドリファーエン",
                    "白銀峰を統べる古の黄金竜",
                    "🐉",
                    "#F59E0B",
                    "「人の子と黄金の鷲獅子の友よ。山小屋でサヤリと幼女ルシアを保護しておいたぞ。我が縄張りの雪原を荒らす蛮族どもを討ち払うならば、その〈焔蠍の鍛槌〉と〈紅金〉に我が極高温の黄金の息吹を吹き込み、〈時の卵〉を鍛えさせてやろう！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep12_barbaroi",
                        title = "第12話前半：黄金竜の雪原蛮族討伐戦（オーガ＋ハイランドフーグル＋ケパラウラ・雪崩注意）",
                        monsters = listOf(
                            "mon_蛮族_lv7_オーガ" to 1,
                            "mon_gr_highland_hoogle" to 2,
                            "mon_蛮族_lv6_ケパラウラ" to 1
                        ),
                        leaderSwordShards = 0,
                        griffonGimmickTag = "ep12_snowfield"
                    )
                )
            }
            "gr_ep12_forge_eggs" -> {
                val curKugane = ScenarioPartyHelper.countItem(party, "gr_itm_kugane", "紅金")
                val extraEggs = curKugane / 24
                if (extraEggs > 0) {
                    ScenarioPartyHelper.consumeItem(context, "gr_itm_kugane", "紅金", extraEggs * 24)
                }
                val totalEggs = 1 + extraEggs
                ScenarioPartyHelper.grantItem(context, "gr_itm_egg_of_time", "時の卵", "gear", "キャンペーン重要品", 0, totalEggs)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 12000 / pcCount, 0, 20, "第12話・黄金のキャラバン祝勝宴報酬（計12,000G）")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep12_sober",
                        title = "第12話祝勝宴：酔い覚まし生命抵抗力判定（目標値16・失敗時は疲労点+1・p.112）",
                        skillKind = CheckSkillKind.VIT_RESIST,
                        mode = CheckExecutionMode.PARTY_INDIVIDUAL_SAVE,
                        targetDc = 16
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep12_egg_forged", true)
                    if (res.successCount < party.size) addPartyFatigue(context, state, 1)
                    state.appendGm("🔥🥚 黄金竜ゼンドリファーエンの眩い黄金の息吹を受け、ファディヤとサヤリが〈焔蠍の鍛槌〉を振るい、ついに秘宝〈時の卵〉×【${totalEggs}個】が完成した！そして祝勝の宴の夜、白銀の雪原に親友ニオが姿を現す――！")
                    onUpdated()
                }
            }
            "gr_ep12_nio_duel" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep12_nio",
                        title = "第12話『紅雪の花のごとく』決戦：“不完全な吸血鬼”ニオ＋ガストビショップ戦",
                        monsters = listOf(
                            "mon_gr_boss_nio" to 1,
                            "mon_魔法生物_lv7_ガストビショップ" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(8),
                        griffonGimmickTag = "ep12_nio_support"
                    )
                )
            }
            "gr_ep12_spare_nio", "gr_ep12_slay_nio" -> {
                val spared = choice.id == "gr_ep12_spare_nio"
                state.setFlag("gr_nio_alive", spared)
                if (spared) {
                    state.appendNpc(
                        "ニオ",
                        "雪原に膝をつく親友",
                        "❄️",
                        "#38BDF8",
                        "「……ありがとう、僕を止めてくれて。聞いてくれ……僕に邪神テケルロコの儀式書を渡し、マカブで『月無き夜の儀式』を行うよう仕向けたのは……里で一番信じられていた人物なんだ。気をつけろ、奴は君たちが〈時の卵〉を持ち帰るのを待っている……！」"
                    )
                } else {
                    state.appendGm("紅雪の花が舞う雪原で、親友ニオは静かに微笑んで灰へと還った。その懐には、マカブの神殿に隠された邪神降臨の儀式書が遺されていた――。")
                }
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 0, 1000, 30, "第12話『紅雪の花のごとく』達成経験点")
                state.clearedRooms.add("GR_SNOWPEAK")
                state.setCount("gr_episode", 13)
                state.currentRoomId = "GR_MAKAB"
                state.appendGm("🦅 最終章『黄金の路の果てに』（Book pp.116-120）\n〈時の卵〉を手にした君たちは、故郷オアシス「マカブ」の無貌の女神の神殿へと帰還した。最終決戦の前に、これまでの旅の全てを結ぶ『問1＆問2』に答えよ！")
                onUpdated()
            }

            // -------------------- ENDING --------------------
            "gr_end_quiz" -> {
                val suspects = arrayOf(
                    "① ニオ（幼馴染のエルフ）",
                    "② バセル・ドゥワリ（砂漠の行商人）",
                    "③ ワリム（マカブ集落の古老・元旅のライフォス神官）",
                    "④ ユシフ（バルサゴの黄金呪刻師）",
                    "⑤ メゼー・クセナウイ（黄金のキャラバン筆頭長老）",
                    "⑥ ヘキマ・オーマ（無法都市ヒューマの豪商）",
                    "⑦ サヤリ（双子の母・黄金呪刻師）",
                    "⑧ リーム・ルアウダ（マーティアス新大司祭）",
                    "⑨ ノルハン・ダヤリ（トリファの名工）",
                    "⑩ 黄金竜ゼンドリファーエン"
                )
                StyledChoiceDialog.show(
                    ctx = context,
                    icon = "⚖️",
                    title = "【エンディング設問・問1】すべての事件の真の黒幕は誰か？（p.116）",
                    subtitle = "※不正解の場合、不意を突かれて最終決戦で『漆黒の鎖（全行動判定-2）』ペナルティを受けます！",
                    items = suspects
                ) { q1Pick ->
                    val q1Correct = (q1Pick == 2) // ③ワリム
                    state.setFlag("gr_end_wrong_mastermind", !q1Correct)
                    StyledChoiceDialog.show(
                        ctx = context,
                        icon = "⚖️",
                        title = "【エンディング設問・問2】黒幕の真の目的は何か？（p.117）",
                        items = arrayOf(
                            "①＆② 自身の病と老いを癒やし若返るとともに、無貌の神の神殿の本来の機能を取り戻し邪神テケルロコを降臨させること",
                            "③ 黄金のキャラバンの交易路を独占してオーレルムの王になること",
                            "④ 黄金竜ゼンドリファーエンを討伐して竜の財宝を奪うこと"
                        )
                    ) { q2Pick ->
                        state.setFlag("gr_end_questions_answered", true)
                        if (q1Correct && q2Pick == 0) {
                            state.appendGm("✨ 【問1・問2 完全正解！】30年前にアーティアを唆して〈焔蠍の鍛槌〉を奪わせ、ニオを絶望させて儀式を行わせ、君たちに〈時の卵〉を鍛造させて持ち帰らせた真の黒幕――それは余命1年と偽り氷棺の傍らで待ち受けていた古老『ワリム』だった！策略を完全に見破った君たちは『漆黒の鎖』を免れ、正面からワリムと対峙する！")
                        } else {
                            state.appendGm("💥 真実の盲点を突かれ、神殿の床から放たれた『漆黒の鎖』（最終決戦中、全行動判定-2）が君たちの身体を縛りつける！杖を掲げて哄笑したのは、マカブの古老『ワリム』だった！")
                        }
                        state.appendNpc(
                            "“邪神の使徒”ワリム",
                            "マカブの古老にしてテケルロコの狂信徒",
                            "👁",
                            "#EF4444",
                            "「よくぞ〈時の卵〉を完成させて持ち帰ってくれた！その秘宝でわしは老いと病を巻き戻し、この無貌の神殿に偉大なる邪神テケルロコ様を降臨させるのじゃ！！」"
                        )
                        state.appendGm("その時――空を裂く誇り高き咆哮とともに、“金色のグリフォン”ブワナ・ペサたちの背に乗ったプラトーンの仲間たちが神殿へ舞い降り、最終決戦の火蓋が切られた！")
                        onUpdated()
                    }
                }
            }
            "gr_end_walim_boss" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_final_walim",
                        title = "最終決戦：“邪神の使徒”古老ワリム＋ワフーシュ群＋ザルバード戦（真紅の魔方陣＆グリフォン支援）",
                        monsters = listOf(
                            "mon_gr_boss_walim" to 1,
                            "mon_gr_wahush" to (pcCount + 1).coerceAtMost(5),
                            "mon_魔神_lv6_ザルバード" to 1
                        ),
                        leaderSwordShards = pcCount.coerceAtMost(8),
                        griffonGimmickTag = if (state.flag("gr_end_wrong_mastermind")) "final_walim_chained" else "final_walim_clean"
                    )
                )
            }
            "gr_end_true_both", "gr_end_choice_mauer", "gr_end_choice_makab" -> {
                val nioEpilogue = if (state.flag("gr_nio_alive")) {
                    "\n\n【エピローグ『贖罪』（p.105）】\n一命を取り留めた親友ニオは、自らが犯した過ちを償うため、夜の帳の向こうからマカブとオーレルムの旅人たちを密かに守り続ける誓いを立てた。いつか再び陽の下で語り合える日を信じて――。"
                } else ""

                when (choice.id) {
                    "gr_end_true_both" -> {
                        ScenarioPartyHelper.consumeItem(context, "gr_itm_egg_of_time", "時の卵", 2)
                        state.appendGm(
                            "🌟🏆 【完全救済 True END：黄金の路の果てに（pp.119-120）】\n2つの〈時の卵〉が眩い黄金の輝きを放つ！1つ目の光が氷棺を溶かして妹マウアーの血の契りを完全に消し去り、2つ目の光が無貌の神殿の生贄の魔方陣と村人・君たちの『黒蓮の印』を根源から浄化した！\n目を覚ましたマウアーとマカブの人々の歓声がオアシスに響き渡る。そして青空の上からは“翼の友”ゴールデングリフォンと黄金のキャラバンの仲間たちが君たちを呼んでいる――君たちの新たな旅路は、黄金の風とともにどこまでも続いていく！$nioEpilogue"
                        )
                    }
                    "gr_end_choice_mauer" -> {
                        ScenarioPartyHelper.consumeItem(context, "gr_itm_egg_of_time", "時の卵", 1)
                        state.appendGm(
                            "❄️ 【エンディングA：妹マウアーの帰還（p.119）】\n〈時の卵〉の温かな光が氷棺を包み込み、妹マウアーは血の契りから解き放たれて君の胸へと飛び込んだ。残る黒蓮の印を完全に解く手がかりを求め、君たちはマウアーと共に黄金のキャラバンの仲間たちと新たな旅へと踏み出す！$nioEpilogue"
                        )
                    }
                    else -> {
                        ScenarioPartyHelper.consumeItem(context, "gr_itm_egg_of_time", "時の卵", 1)
                        state.appendGm(
                            "🏜 【エンディングB：故郷マカブの夜明け（p.120）】\n〈時の卵〉の輝きが生贄の魔方陣を砕き、マカブの村人たちと君たちの身体から『黒蓮の印』が完全に消え去った。氷棺の中で静かに眠る妹マウアーを必ず救い出すため、君たちは再び黄金のキャラバンの旗の下へと旅立つ！$nioEpilogue"
                        )
                    }
                }
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 10000 / pcCount, 2000, 80, "『グリフォンロード ―黄金のキャラバン―』完全走破報酬")
                state.clearedRooms.add("GR_MAKAB")
                state.isCompleted = true
                state.setCount("gr_episode", 14)
                onUpdated()
            }
        }
    }

    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedLvSum: Int,
        bossCapturedAlive: Boolean? = null
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val pcCount = party.size.coerceAtLeast(1)

        if (!victory) {
            addPartyFatigue(context, state, 2)
            state.appendGm("激戦の末に一時退却し、各PCに【疲労点+2】が蓄積した。野営睡眠や〈ヴィゴラスハーブ／タブレット〉で体勢を立て直して再挑戦しよう。")
            return
        }

        // プラトーンは戦闘終了10分後にHP/MP全快
        RaxiaWorldRepository.advanceWorldHours(context, 1)

        when (battleId) {
            "gr_battle_ep1" -> {
                state.clearedRooms.add("GR_ZELGA")
                state.setCount("gr_episode", 2)
                state.currentRoomId = "GR_BALSAGO"
                state.visitedRooms.add("GR_BALSAGO")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000, 1000, 15, "第1話『陰謀の幕開け』達成報酬")
                state.appendGm("🎉 第1話『陰謀の幕開け』クリア！（各PC +2,000G / +1,000EXP）暗殺者の包囲を突破し、市場町バルサゴへと到達した！")
            }
            "gr_battle_ep2_capture" -> {
                state.setFlag("gr_ep2_night_capture_done", true)
                val fullCapture = bossCapturedAlive != false
                val bountyTotal = if (fullCapture) 2400 else 1200
                ScenarioPartyHelper.awardPartyGoldAndExp(context, bountyTotal / pcCount, 0, 10, "第2話ハンマーヘッド捕獲報酬（計${bountyTotal}G）")
                state.appendGm("🦬 ハンマーヘッド制圧完了！（${if (fullCapture) "胴体無力化により生け捕り大成功：満額2,400G" else "頭部撃破による討伐：半額1,200G"}を頭割り獲得！）バルサゴの市でユシフの黄金呪刻工房やラティアの薬屋が利用可能になった。")
            }
            "gr_battle_ep2_boss" -> {
                state.clearedRooms.add("GR_BALSAGO")
                state.setCount("gr_episode", 3)
                unlockPlatoonMembers(context, listOf("plt_ulrisa", "plt_sauril", "plt_griffon_cub"))
                ScenarioPartyHelper.grantItem(context, "gr_itm_barbarous_order", "蛮族の命令書", "gear", "キャンペーン重要品", 0, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 3000, 1000, 20, "第2話『バルサゴの市にて』達成報酬")
                state.appendGm("🎉 第2話『バルサゴの市にて』クリア！（各PC +3,000G / +1,000EXP）正体を現したレッサーオーガから〈蛮族の命令書〉を押収し、双子のウルリサ・サウリルとゴールデングリフォンの子供がプラトーンに加入した！")
            }
            "gr_battle_ep3" -> {
                state.clearedRooms.add("GR_DADOAMI")
                state.setCount("gr_episode", 4)
                state.currentRoomId = "GR_CAMP"
                state.visitedRooms.add("GR_CAMP")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_caravan_camp")
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "魔晶石・強化品", 400, 4)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 3600, 1000, 25, "第3話『黄金のキャラバンへ』達成報酬（トレミからの謝礼）")
                state.appendGm("🎉 第3話『黄金のキャラバンへ』クリア！（各PC +3,600G / +1,000EXP / 〈アビスシャード〉×4）27年前の記憶の魔域から解放された現在の女主人トレミから厚い謝礼を受け、デミルの〈金色の蜂蜜酒〉求婚も成就！ついに“黄金のキャラバン”本隊へ合流した！")
            }
            "gr_battle_ep4_huma" -> {
                state.clearedRooms.add("GR_HUMA")
                state.setFlag("gr_ep4_branch_cleared", true)
                unlockPlatoonMembers(context, listOf("plt_shivanika"), freeContract = true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1200 / pcCount, 0, 10, "第4話ヒューマ囚われた人々救出謝礼（計1,200G）")
                state.appendNpc(
                    "ヘキマ・オーマ＆シヴァニカ",
                    "ヒューマの豪商＆ルーンフォーク銃手メイド",
                    "🔫",
                    "#38BDF8",
                    "「隊商と人質を救ってくれた礼に、黄金神鳥と〈時の卵〉の伝承を伝えよう。そして我が屋敷の銃手メイド『シヴァニカ』を無償で君たちのプラトーンへ派遣する！」"
                )
            }
            "gr_battle_ep4_nui" -> {
                state.clearedRooms.add("GR_NUI")
                state.setFlag("gr_ep4_branch_cleared", true)
                unlockPlatoonMembers(context, listOf("plt_kadea"), freeContract = true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 1200 / pcCount, 0, 10, "第4話ヌイ遺跡・密儀の間財宝（計1,200G）")
                state.appendNpc(
                    "カデア・オーマ",
                    "遺跡探求家の青年",
                    "🏛",
                    "#38BDF8",
                    "「ヌイ高弟の碑文から、〈古びた手槌〉と希少金属〈紅金〉の繋がりが見えてきたぞ！俺も無償でプラトーン［隠密・狩人］に志願する、一緒に帰途のキャラバンへ合流しよう！」"
                )
            }
            "gr_battle_ep4_return" -> {
                state.clearedRooms.add("GR_CAMP")
                state.setCount("gr_episode", 5)
                state.currentRoomId = "GR_AILIA"
                state.visitedRooms.add("GR_AILIA")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ailia_aliia")
                val wagons = (7 - pcCount).coerceIn(2, 6)
                val wagonBonusTotal = wagons * 600
                val perPcTotal = 3000 + (wagonBonusTotal / pcCount)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, perPcTotal, 1000, 25, "第4話『キャラバンの仕事』達成報酬＋馬車${wagons}台防衛ボーナス")
                state.appendGm("🎉 第4話『キャラバンの仕事』クリア！（馬車${wagons}台完全防衛ボーナス計${wagonBonusTotal}G込み：各PC +${perPcTotal}G / +1,000EXP）キャラバンはゴード大河の双子河港アイリア＆アリイアへ進んだ！")
            }
            "gr_battle_ep5_crab" -> {
                state.setFlag("gr_ep5_crossed_river", true)
                val advanceAndBounty = (2700 + 2400) / pcCount
                ScenarioPartyHelper.awardPartyGoldAndExp(context, advanceAndBounty, 0, 10, "第5話前金2,700G＋大河魔物間引き報酬2,400G")
                state.appendGm("🦀 アイスジャイアントクラブを討ち取り、前金2,700G＋討伐報酬2,400Gを獲得して対岸アリイアへ渡河成功！")
            }
            "gr_battle_ep5_hound" -> {
                state.clearedRooms.addAll(listOf("GR_AILIA", "GR_NEJD"))
                state.setCount("gr_episode", 6)
                state.currentRoomId = "GR_SUNSHINE"
                state.visitedRooms.add("GR_SUNSHINE")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ruduk")
                unlockPlatoonMembers(context, listOf("plt_yazan"), freeContract = true)
                ScenarioPartyHelper.grantItem(context, "gr_itm_sayari_notebook", "サヤリの手帳", "gear", "キャンペーン重要品", 0, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2100, 1000, 25, "第5話『過去からの呼び声』達成報酬")
                state.appendGm("🎉 第5話『過去からの呼び声』クリア！（各PC +2,100G / +1,000EXP）エルフ戦士「ヤザン」がプラトーンに加入し、郊外のサヤリの家で〈焔蠍の鍛槌〉と〈時の卵〉が記された〈サヤリの手帳〉を発見した！")
            }
            "gr_battle_ep6_storage" -> {
                state.setFlag("gr_ep6_storage_cleared", true)
                state.appendGm("⚙️ 保管庫の警備魔動機群を撃破し、箱一杯の【3点魔晶石×36個（合計108MP分）】を発見した！これで90MP必要な魔動炉を起動できる！")
            }
            "gr_battle_ep6_boss" -> {
                state.clearedRooms.add("GR_SUNSHINE")
                state.setCount("gr_episode", 7)
                state.currentRoomId = "GR_RUDUK"
                state.visitedRooms.add("GR_RUDUK")
                unlockPlatoonMembers(context, listOf("plt_fadiya", "plt_haris"), freeContract = true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 9000 / pcCount, 1000, 35, "第6話『腐った太陽』達成報酬（リーム6,000G＋シュルカ残金3,000G）")
                state.appendGm("🎉 第6話『腐った太陽』クリア！（計9,000G分配 / +1,000EXP）腐敗した騎士団長ラウダを打倒し、黄金呪刻の才を持つ少女「ファディヤ」と渡し守の孫娘「ヒルド」を無事救出した！")
            }
            "gr_battle_ep7" -> {
                state.clearedRooms.add("GR_RUDUK")
                state.setCount("gr_episode", 8)
                state.currentRoomId = "GR_3RUINS"
                state.visitedRooms.addAll(listOf("GR_3RUINS", "GR_MARTIAS"))
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_martias")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 4800 / pcCount, 1000, 35, "第7話『密猟者たちの狂想曲』達成報酬")
                state.appendGm("🎉 第7話『密猟者たちの狂想曲』クリア！（計4,800G分配 / +1,000EXP）奈落の魔紋を刻んだトロール部隊から野営地を守り抜き、一行はいよいよ“太陽王国”マーティアスへと乗り込む！")
            }
            "gr_battle_ep8_barba" -> {
                state.setFlag("gr_ep8_kussini_cleared", true)
                ScenarioPartyHelper.grantItem(context, "gr_itm_old_aurelm_dict", "古オーレルム地方語の辞書", "gear", "キャンペーン重要品", 0, 1)
                ScenarioPartyHelper.grantItem(context, "gr_itm_temple_knight_keepsake", "神殿騎士の遺品", "gear", "キャンペーン重要品", 0, 1)
                state.appendGm("🤖 クッシーニ丘のインサイドバルバを撃破し、決定的な手がかり〈古オーレルム地方語の辞書〉（単語の逆さ読み＝悪意：信頼アミニ→裏切り『ニミア』、友ラフィキ→敵『キィフラ』）と〈神殿騎士の遺品〉（謝礼2,100G対象）を入手した！")
            }
            "gr_battle_ep8_boss" -> {
                state.clearedRooms.addAll(listOf("GR_3RUINS", "GR_MARTIAS"))
                state.setCount("gr_episode", 9)
                val keepsakeReward = 4200 // 神殿騎士の遺品2,100G + 聖堂騎士の遺品2,100G
                val totalG = (3300 + keepsakeReward) / pcCount
                ScenarioPartyHelper.awardPartyGoldAndExp(context, totalG, 1000, 40, "第8話『大聖堂の闇の底にて』報酬3,300G＋騎士遺品謝礼4,200G")
                state.appendGm("🎉 第8話『大聖堂の闇の底にて』クリア！（計7,500G分配 / +1,000EXP）真の名『ニミア・キィフラ』によって憑依魔神ホローンダーヤを祓い、大司祭ヒアナと神罰房に幽閉されていた双子の母「サヤリ」を救出した！")
            }
            "gr_battle_ep9_bison" -> {
                state.setFlag("gr_ep9_bison_cleared", true)
                awakenPlatoonMembers(context, listOf("plt_ulrisa", "plt_sauril"))
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 7800 / pcCount, 0, 20, "第9話バイソン狩猟祭・最高討伐報奨金（計7,800G）")
                state.appendGm("🦬✨ バイソン狩猟祭で最高戦果を達成！（報奨金計7,800G分配！）母サヤリと共に戦場を駆け抜けたことで迷いを吹っ切った双子が【ウルリサ（成長後）】（▶慈愛：12+Lv範囲回復）＆【サウリル（成長後）】（▶超断空魔法：9+Lv断空D）へと劇的覚醒を果たした！")
            }
            "gr_battle_ep9_artia" -> {
                state.clearedRooms.add("GR_QUAHERI")
                state.setCount("gr_episode", 10)
                val captured = state.flag("gr_ep9_hand_mercy") || bossCapturedAlive == true
                state.setFlag("gr_artia_captured_alive", captured)
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "魔晶石・強化品", 400, pcCount * 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 9000 / pcCount, 1000, 40, "第9話『母と娘』達成報酬")
                state.appendGm("🎉 第9話『母と娘』クリア！（計9,000G分配 / 〈アビスシャード〉×${pcCount * 3}個 / +1,000EXP）クワヘリの闇カルテルを壊滅させ、暗殺者アーティアを${if (captured) "「手心宣言」で生け捕りにした！（第10話で30年前の真相を証言！）" else "討ち取った！"}")
            }
            "gr_battle_ep10" -> {
                state.setCount("gr_episode", 11)
                state.currentRoomId = "GR_TRIFA"
                state.visitedRooms.addAll(listOf("GR_TRIFA", "GR_NAZALEA"))
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_nazalea")
                ScenarioPartyHelper.grantItem(context, "gr_itm_distortion_mask", "歪みの仮面", "accessory", "顔", 2400, 1)
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "魔晶石・強化品", 400, 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 6000 / pcCount, 1000, 45, "第10話『嵐とともに』達成報酬")
                state.appendGm("🎉 第10話『嵐とともに』クリア！（計6,000G分配 / +1,000EXP / 戦利品〈歪みの仮面〉獲得！）魔人化した“三彩の魔女”ヤミアデミアを討ち滅ぼした直後、嵐の空から親友ニオが飛来し、『無貌の神の神殿を調べろ』と言い残してサヤリを連れ去った！")
            }
            "gr_battle_ep11_palace" -> {
                state.setFlag("gr_ep11_palace_cleared", true)
                ScenarioPartyHelper.grantItem(context, "gr_itm_star_remedy", "星域の治療薬", "gear", "キャンペーン重要品", 0, 1)
                state.appendGm("🔥 炎の宮殿のアンデッド群を打ち破り〈星域の治療薬〉を入手！疫病の集落の人々を救済し、星域の最奥に聳える『無貌の神の神殿』への道が開かれた！")
            }
            "gr_battle_ep11_beast" -> {
                state.setFlag("gr_ep11_beast_cleared", true)
                state.appendGm("✨ 守護巨獣『獣の分身』を撃破！神殿の碑文から衝撃の真実が明かされる――オーレルムで“英雄を導く神”と呼ばれていたテケルロコの正体は、魔法王ファルーメが名と顔を奪って封じた『第2の剣の邪神』だった！${if (state.flag("gr_ulrisa_resolve")) "\nしかし『ウルリサの決意』を胸に秘めたウルリサは絶望に屈せず、『神が偽りでも、私たちが歩んできた絆と旅路は本物です！』と顔を上げた！" else ""}\n祭壇の魔剣が君たちを認め、3つの恩恵（『宝：〈紅金〉×24個』『力：+2,400EXP』『財：+24,000G』）のうち1つを授けようとしている！")
            }
            "gr_battle_ep12_barbaroi" -> {
                state.setFlag("gr_ep12_barbaroi_cleared", true)
                state.appendGm("🐉 雪原を荒らしていた蛮族部隊を完全撃破！約束通り、黄金竜ゼンドリファーエンが天を焦がす極高温の黄金の息吹を吐き出す準備を整えた！")
            }
            "gr_battle_ep12_nio" -> {
                state.setFlag("gr_ep12_nio_duel_done", true)
                state.appendGm("❄️ 激闘の末、親友ニオの刃を打ち破り雪原に膝をつかせた！彼の命を生かすか、ここで引導を渡すか――最後の決断を下そう。")
            }
            "gr_battle_final_walim" -> {
                state.setFlag("gr_end_walim_defeated", true)
                state.appendGm("🔥🦅 “邪神の使徒”古老ワリムと猟魔ワフーシュの軍勢を完全に打ち破り、邪神テケルロコ降臨の野望を粉砕した！神殿の奥には氷棺の中で眠る妹マウアーと、村人たちを縛る生贄の魔方陣が残されている。手元の〈時の卵〉の使い道（問3）を選択しよう！")
            }
        }
    }

    private fun showFatigueRecoveryDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val curDay = RaxiaWorldRepository.loadCalendar(ctx).let { it.year * 10000 + it.month * 100 + it.day }
        val herbs = ScenarioPartyHelper.countItem(party, "gr_itm_vigorous_herb", "ヴィゴラスハーブ")
        val tablets = ScenarioPartyHelper.countItem(party, "gr_itm_vigorous_tablet", "ヴィゴラスタブレット")
        val opts = mutableListOf<Pair<String, () -> Unit>>()

        opts.add("⛺ 3時間睡眠をとる（+3時間経過 → 各PCの疲労点が「冒険者Lv」点回復・1日最大6h）" to {
            val msg = recoverPartyFatigueBySleep(ctx, state, 1)
            state.appendSystem(msg)
            onUpdated()
        })
        opts.add("🌙 6時間しっかり眠る（+6時間経過 → 各PCの疲労点が「冒険者Lv×2」点回復・HP/MP全快）" to {
            val msg = recoverPartyFatigueBySleep(ctx, state, 2)
            state.appendSystem(msg)
            onUpdated()
        })
        if (herbs > 0) {
            opts.add("🌿 〈ヴィゴラスハーブ〉を煎じて飲む（10分経過・所持:${herbs}個 → 選択PCの疲労点-2［1人1日1回］）" to {
                promptPcForVigorousItem(ctx, state, party, curDay, isTablet = false, onUpdated = onUpdated)
            })
        }
        if (tablets > 0) {
            opts.add("💊 〈ヴィゴラスタブレット〉を服用する（主動作・所持:${tablets}個 → 選択PCの疲労点-4［1人1日1回・ハーブと併用で計-6/日］）" to {
                promptPcForVigorousItem(ctx, state, party, curDay, isTablet = true, onUpdated = onUpdated)
            })
        }

        val summary = party.joinToString(" / ") { "${it.characterName}:疲労${getFatiguePoints(state, it.id)}" }
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "⛺",
            title = "疲労点回復・野営（$summary）",
            subtitle = "公式ルール（pp.7-8, 132）：疲労点1点ごとに最大HP・最大MPが1点減少。睡眠は1日最大6時間（3h×2枠）、ハーブ(-2)とタブレット(-4)は各1日1回ずつ併用可。",
            items = opts.map { it.first }.toTypedArray()
        ) { idx ->
            opts.getOrNull(idx)?.second?.invoke()
        }
    }

    private fun promptPcForVigorousItem(
        ctx: Context,
        state: ScenarioRuntimeState,
        party: List<CharacterSheet>,
        curDay: Int,
        isTablet: Boolean,
        onUpdated: () -> Unit
    ) {
        val itemId = if (isTablet) "gr_itm_vigorous_tablet" else "gr_itm_vigorous_herb"
        val itemName = if (isTablet) "ヴィゴラスタブレット" else "ヴィゴラスハーブ"
        val healAmt = if (isTablet) 4 else 2
        val dayKeyPrefix = if (isTablet) "gr_tablet_day_" else "gr_herb_day_"

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = if (isTablet) "💊" else "🌿",
            title = "〈$itemName〉を服用するPCを選択（疲労点-$healAmt・1日1回）",
            items = party.map { pc ->
                val usedToday = state.count("$dayKeyPrefix${pc.id}", -1) == curDay
                "${pc.characterName}（現在疲労点:${getFatiguePoints(state, pc.id)}${if (usedToday) " ※本日服用済" else ""}）"
            }.toTypedArray()
        ) { idx ->
            val pc = party[idx]
            if (state.count("$dayKeyPrefix${pc.id}", -1) == curDay) {
                Toast.makeText(ctx, "公式ルールにより〈$itemName〉の効果を得られるのは1人1日1回までです", Toast.LENGTH_LONG).show()
                return@show
            }
            if (ScenarioPartyHelper.consumeItem(ctx, itemId, itemName, 1)) {
                state.setCount("$dayKeyPrefix${pc.id}", curDay)
                val prev = getFatiguePoints(state, pc.id)
                val next = (prev - healAmt).coerceAtLeast(0)
                setFatiguePoints(state, pc.id, next)
                syncPcFatigueCaps(ctx, state)
                state.appendSystem("${if (isTablet) "💊" else "🌿"} ${pc.characterName} が〈$itemName〉を服用し、疲労点が $prev → $next に回復しました！")
                onUpdated()
            }
        }
    }

    fun showBattleGimmickCodexDialog(ctx: Context) {
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "📘",
            title = "『グリフォンロード』バトルギミック全25種図鑑（pp.126-131）",
            subtitle = "各エピソード戦闘では戦闘画面の「習得技・補助」メニューから該当バトルギミック＆プラトーン能力を直接発動できます！",
            items = ALL_BATTLE_GIMMICKS.map { "${it.name}［${it.episodes}］\n  ${it.ruleSummary}" }.toTypedArray()
        ) { _ -> }
    }
}
