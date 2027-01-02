package com.example.sw25floating.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.LruCache
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.data.WorldNpc
import java.io.BufferedInputStream
import java.io.DataInputStream
import kotlin.math.abs

/**
 * 公式イラスト準拠・高精細 192×192 キャラクター＆NPC顔グラフィックカタログ (v30 美麗化刷新版)
 *
 * - ルールブック・地域サプリメント公式イラスト全135種を 300DPI ソースから精密顔フレーミング＆線画復元
 * - 肌色ハイライトを白磁・温色アイボリーに保護するアトリエ式4段階マルチゾーン彩色＋パステルスタジオ背景分離
 * - ARGB_8888 フルカラー展開（16bitバンディング完全解消）＋8MBバイト上限LruCacheによる高速・省メモリ描画
 * - 固有イラスト持ち公式NPC全75名の1対1直結に加え、全347名のDB収録NPC・全18種族（希少種・ウィークリング4系統含む）・街住民30職種を多様に解決
 */
object NpcPixelArtCatalog {

    data class NpcPortraitMeta(
        val id: String,
        val label: String,
        val masterKey: String,
        val tintMode: String = "none" // "none" | "warm" | "cool" | "crimson" | "violet" | "emerald" | "silver"
    )

    @Volatile
    private var isLoaded: Boolean = false
    private val webpSlices = HashMap<String, ByteArray>(160)

    // 192×192 ARGB_8888 = 約147KB/枚。最大8MB（約55枚同時キャッシュ）のバイト基準LruCache
    private val decodedCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    // 旧キー直接指定時の高精細マスターリダイレクト表（後方互換100%保証）
    private val MASTER_KEY_REDIRECT: Map<String, String> = mapOf(
        "pc_knight" to "race_human",
        "pc_fencer" to "cls_cbb_fencer_girl",
        "pc_archer" to "cls_cbb_archer_elf",
        "pc_gunner" to "cls_cbb_magitech_boy",
        "pc_mage" to "cls_cbb_mage_female",
        "pc_fairy" to "cls_druid_elf",
        "pc_scout" to "cls_cbb_scout_female",
        "pc_bard" to "race_grassrunner",
        "pc_warleader" to "cls_cbb_heavy_warrior",
        "pc_elf" to "race_elf",
        "pc_dwarf" to "race_dwarf",
        "pc_tabbit" to "race_tabbit",
        "pc_runefolk" to "race_runefolk",
        "pc_lildraken" to "race_lildraken",
        "pc_nightmare" to "race_nightmare",
        "comp_fellow" to "cls_cbb_scout_male",
        "art_dwarf_smith" to "race_dwarf",
        "art_dwarf_paladin" to "npc_kf_deringi_boyle",
        "art_female_dwarf" to "npc_cyk_muiare",
        "art_paladin_lady" to "cls_cbb_spellsword_female",
        "art_beast_lycant" to "race_lycant",
        "art_fox_lycant_girl" to "npc_cyk_stea",
        "art_tiens_rider" to "race_tiens",
        "art_melia_lv10" to "race_melia",
        "art_grass_hat" to "race_grassrunner",
        "art_noble_knight" to "cls_cbb_heavy_warrior",
        "art_merchant_master" to "npc_grz_alistair"
    )

    // PC・全種族・職業・騎獣・ゴーレム・魔物用の高精細マスターアイコン一覧
    val CORE_UNIT_ICONS: List<NpcPortraitMeta> = listOf(
        NpcPortraitMeta("pc_knight", "人間・王道ファイター", "race_human"),
        NpcPortraitMeta("pc_heavy_warrior", "重装戦士・ガーディアン", "cls_cbb_heavy_warrior"),
        NpcPortraitMeta("pc_fencer", "軽戦士・フェンサー／バトルダンサー", "cls_cbb_fencer_girl"),
        NpcPortraitMeta("pc_spellsword", "魔法戦士・魔導騎士", "cls_cbb_spellsword_female"),
        NpcPortraitMeta("pc_grappler", "拳闘士・グラップラー", "pc_grappler"),
        NpcPortraitMeta("pc_archer", "弓手・シューター／レンジャー", "cls_cbb_archer_elf"),
        NpcPortraitMeta("pc_gunner", "魔動機師・マギテックガンナー", "cls_cbb_magitech_boy"),
        NpcPortraitMeta("pc_mage", "魔術師・ソーサラー／コンジャラー", "cls_cbb_mage_female"),
        NpcPortraitMeta("pc_priest", "神官・プリースト", "pc_priest"),
        NpcPortraitMeta("pc_fairy", "森羅導師・妖精使い（ドルイド）", "cls_druid_elf"),
        NpcPortraitMeta("pc_demonruler", "召異術師・デーモンルーラー", "cls_demonruler_nightmare"),
        NpcPortraitMeta("pc_scout", "斥候・スカウト（軽装少女）", "cls_cbb_scout_female"),
        NpcPortraitMeta("pc_scout_male", "密偵・スカウト（黒外套青年）", "cls_cbb_scout_male"),
        NpcPortraitMeta("pc_bard", "吟遊詩人・バード", "race_grassrunner"),
        NpcPortraitMeta("pc_warleader", "軍師・ウォーリーダー", "cls_cbb_heavy_warrior", "cool"),
        NpcPortraitMeta("pc_bl_pro_grappler", "流派・マカジャハットプロ闘士", "cls_bl_pro_grappler"),
        NpcPortraitMeta("pc_bl_dykehorn_icemage", "流派・ダイケホーン双霊氷法師", "cls_bl_dykehorn_icemage"),

        // ブルライト地方の伝統衣装公式ポートレート全7種（BL pp.92-99）
        NpcPortraitMeta("attire_bl_gondoliere", "伝統衣装・ゴンドリエーレ・ガーブ", "attire_bl_gondoliere"),
        NpcPortraitMeta("attire_bl_dykehorn_armor", "伝統衣装・ダイケホーン重装鎧", "attire_bl_dykehorn_armor"),
        NpcPortraitMeta("attire_bl_makajahat_motley", "伝統衣装・マカジャハット・モトリー", "attire_bl_makajahat_motley"),
        NpcPortraitMeta("attire_bl_skyweave", "伝統衣装・スカイウィーヴ", "attire_bl_skyweave"),
        NpcPortraitMeta("attire_bl_dakahm_weave", "伝統衣装・ダカーム織の民族衣", "attire_bl_dakahm_weave"),
        NpcPortraitMeta("attire_bl_pamana_dyed", "伝統衣装・パマナ染めの礼装衣", "attire_bl_pamana_dyed"),
        NpcPortraitMeta("attire_bl_gladiator_dress", "伝統衣装・グラディエーターズ・バトルドレス", "attire_bl_gladiator_dress"),

        // 公式種族ポートレート（基本10種族＋OPB新種族＆ウィークリング4系統）
        NpcPortraitMeta("pc_elf", "エルフ", "race_elf"),
        NpcPortraitMeta("pc_dwarf", "ドワーフ", "race_dwarf"),
        NpcPortraitMeta("pc_tabbit", "タビット", "race_tabbit"),
        NpcPortraitMeta("pc_runefolk", "ルーンフォーク", "race_runefolk"),
        NpcPortraitMeta("pc_lildraken", "リルドラケン", "race_lildraken"),
        NpcPortraitMeta("pc_nightmare", "ナイトメア", "race_nightmare"),
        NpcPortraitMeta("pc_lycant", "リカント", "race_lycant"),
        NpcPortraitMeta("pc_grassrunner", "グラスランナー", "race_grassrunner"),
        NpcPortraitMeta("pc_melia", "メリア", "race_melia"),
        NpcPortraitMeta("pc_tiens", "ティエンス", "race_tiens"),
        NpcPortraitMeta("pc_leprechaun", "レプラカーン", "race_leprechaun"),
        NpcPortraitMeta("pc_alv", "アルヴ", "race_alv"),
        NpcPortraitMeta("pc_weakling", "ウィークリング", "race_weakling"),
        NpcPortraitMeta("pc_weakling_garuda", "ウィークリング（ガルーダ生まれ）", "race_weakling_garuda"),
        NpcPortraitMeta("pc_weakling_tannoz", "ウィークリング（タンノズ生まれ）", "race_weakling_tannoz"),
        NpcPortraitMeta("pc_weakling_basilisk", "ウィークリング（バジリスク生まれ）", "race_weakling_basilisk"),
        NpcPortraitMeta("pc_weakling_minotaur", "ウィークリング（ミノタウロス生まれ）", "race_weakling_minotaur"),
        NpcPortraitMeta("pc_shadow", "シャドウ", "race_shadow"),
        NpcPortraitMeta("pc_soleil", "ソレイユ", "race_soleil"),

        NpcPortraitMeta("comp_mount", "契約騎獣・ウォーホース", "comp_mount"),
        NpcPortraitMeta("comp_golem", "使役ゴーレム", "comp_golem"),
        NpcPortraitMeta("comp_fellow", "同行フェロー", "cls_cbb_scout_male"),

        NpcPortraitMeta("mon_barbaros", "蛮族（ゴブリン・ボルグ・オーガ）", "mon_barbaros"),
        NpcPortraitMeta("mon_dragon", "ドラゴン・上位幻獣", "mon_dragon"),
        NpcPortraitMeta("mon_undead", "アンデッド（亡霊・不死者）", "mon_undead"),
        NpcPortraitMeta("mon_demon", "魔神（アビスデーモン）", "mon_demon"),
        NpcPortraitMeta("mon_magitech", "魔動機（魔動兵器・砲台）", "mon_magitech"),
        NpcPortraitMeta("mon_construct", "魔法生物（ゴーレム・彫像）", "mon_construct"),
        NpcPortraitMeta("mon_beast", "動物・幻獣・魔獣", "mon_beast"),
        NpcPortraitMeta("mon_boss", "強敵ボス・指揮官", "mon_boss")
    )

    // 全NPC・フェロー・シナリオ固有人物カタログ（公式固有イラスト75名1対1直結＋主要人物網羅）
    val NPC_PORTRAIT_META: List<NpcPortraitMeta> = listOf(
        // ==================== A. ルルブII・III 公式イラスト有名人22名 ====================
        NpcPortraitMeta("npc_weiss_harves", "“導きの王”ヴァイス・ハーヴェス", "npc_weiss_harves"),
        NpcPortraitMeta("npc_iris_harves", "“架け橋姫”アイリス・ハーヴェス", "npc_iris_harves"),
        NpcPortraitMeta("npc_vanderken_magnus", "“大魔導公”ヴァンデルケン", "npc_vanderken_magnus"),
        NpcPortraitMeta("npc_donon_iv", "“黒鉄大砲”ドノンⅣ世", "npc_donon_iv"),
        NpcPortraitMeta("npc_yekyura", "“お手玉女王”イェキュラ", "npc_yekyura"),
        NpcPortraitMeta("npc_gautier", "“鉄鋼総裁”ゴーティエ・ジルベール・フィエ", "npc_gautier"),
        NpcPortraitMeta("npc_circe_lancaster", "“マナタイトの魔女”キルケー", "npc_circe_lancaster"),
        NpcPortraitMeta("npc_dulgrock_sunbeard", "“鉄狂”ドゥルグロック", "npc_dulgrock_sunbeard"),
        NpcPortraitMeta("npc_luna_arshonia", "“紅蓮の獅子姫”ルゥナ", "npc_luna_arshonia"),
        NpcPortraitMeta("npc_falfa_fresia", "“巫女花”ファルファ", "npc_falfa_fresia"),
        NpcPortraitMeta("npc_demian", "“悪路魔神”デミアン", "npc_demian"),
        NpcPortraitMeta("npc_matyas_hipsthal", "“伊達男”マティアーシュ", "npc_matyas_hipsthal"),
        NpcPortraitMeta("npc_erwin_kudlicka", "“帰還せし勇者王”エルヴィン", "npc_erwin_kudlicka"),
        NpcPortraitMeta("npc_lukasz_vanveiren", "“蘇りし悪夢王”ルカーシュ", "npc_lukasz_vanveiren"),
        NpcPortraitMeta("npc_nadinejeme_guinumere", "“光の戦士”ナディーヌジェーム", "npc_nadinejeme_guinumere"),
        NpcPortraitMeta("npc_chenakka", "“妖精の語り部”チェナッカ", "npc_chenakka"),
        NpcPortraitMeta("npc_cedric_montand", "“笑顔王”セドリック・モンタン", "npc_cedric_montand"),
        NpcPortraitMeta("npc_tajiwar_baldedard", "“騎兵王”タジワール", "npc_tajiwar_baldedard"),
        NpcPortraitMeta("npc_lidiya_algeeva", "“導きの女公王”リジヤ", "npc_lidiya_algeeva"),
        NpcPortraitMeta("npc_gavril_azarov", "“最強のティエンス騎士”ガブリル", "npc_gavril_azarov"),
        NpcPortraitMeta("npc_joos_vanheiren", "“迷子評議長”ヨース", "npc_joos_vanheiren"),
        NpcPortraitMeta("npc_matti_hautaniemi", "“素材研究者”マッティ", "npc_matti_hautaniemi"),

        // ==================== B. ルルブ本文収録有名人 ====================
        NpcPortraitMeta("npc_lennard_highrizer", "“鞘の王”レナード・ハイライザ", "npc_grz_zinzabert", "silver"),
        NpcPortraitMeta("npc_dark_dwarf_smith", "“黒炎の秘鍛冶”ダークドワーフ", "race_dwarf", "crimson"),
        NpcPortraitMeta("npc_ameed_tuban", "“馬に乗れぬ”アミード・トゥバン", "npc_grz_alistair", "warm"),
        NpcPortraitMeta("npc_albrecht_ashenshield", "“灰の盾”アルブレクト", "npc_kf_deringi_boyle", "silver"),
        NpcPortraitMeta("npc_miniel", "“白磁の塔の女主人”ミィニィエル", "art_eria_noble_elf", "cool"),
        NpcPortraitMeta("npc_vii_gared", "“冠雪の牙”ヴィイ・ギャレド", "race_lycant", "cool"),
        NpcPortraitMeta("npc_garnet", "“車窓描く”ガーネット", "npc_grz_gizari", "warm"),
        NpcPortraitMeta("npc_pat_pot_deroy", "“軽んじられる天才”パット・ポット", "race_grassrunner", "emerald"),
        NpcPortraitMeta("npc_heisbert_slingel", "“冷徹なる探究者”ヘイスベルト", "npc_cyk_hansbell", "cool"),
        NpcPortraitMeta("npc_zegan", "“魔王”ゼガン", "mon_boss", "violet"),
        NpcPortraitMeta("npc_hadolka_gadgaris", "“鉄血のギルド長”ハドルカ", "race_dwarf", "silver"),
        NpcPortraitMeta("npc_wanagiska", "“夜の目の狼”ワナギスカ", "npc_kf_beol", "cool"),
        NpcPortraitMeta("npc_gyorn_drexler", "“竜提督”ギョルン・ドレクスラ", "art_dragon_admiral", "cool"),

        // ==================== C. ヴァイスシティ全20名＋公式フェロー（公式固有顔10名完全反映！） ====================
        NpcPortraitMeta("npc_vc_yuinie", "“深雪の”ユイニー（ユーニ）", "npc_vc_yuinie"),
        NpcPortraitMeta("npc_vc_cesare", "“千年の”チェザーリ", "npc_vc_cesare"),
        NpcPortraitMeta("npc_vc_teresa", "“傷痕の”テレサ", "npc_vc_teresa"),
        NpcPortraitMeta("npc_vc_naguzabara", "“紅霧の”ナグーザーバラ", "npc_vc_naguzabara"),
        NpcPortraitMeta("npc_vc_lapyusaris", "モルガナンシン公爵ラピュサリス", "npc_vc_lapyusaris"),
        NpcPortraitMeta("npc_vc_karin", "カリン", "npc_vc_karin"),
        NpcPortraitMeta("npc_vc_edward", "執事エドワード・ラトリッジ", "npc_vc_edward"),
        NpcPortraitMeta("npc_vc_ionis", "“聖銀の盟主”イオニス・ラーデン", "npc_vc_ionis"),
        NpcPortraitMeta("npc_vc_yourelhe", "“奈落憑き”ヨウレルヘ", "npc_vc_yourelhe"),
        NpcPortraitMeta("npc_vc_beneas", "“死体収集家”ベネアス・ディケット", "npc_vc_beneas"),
        NpcPortraitMeta("npc_vc_mary", "侍女メアリー", "cls_cbb_scout_female", "warm"),
        NpcPortraitMeta("npc_vc_uld", "“監守長”ウルド", "npc_cyk_nack", "silver"),
        NpcPortraitMeta("npc_vc_tiera", "“元雷帝”ティエラ・クヴァシル", "cls_demonruler_nightmare", "warm"),
        NpcPortraitMeta("npc_vc_raychen", "“夜明けの魔女”レイチェン", "race_tabbit", "emerald"),
        NpcPortraitMeta("npc_vc_corty", "毒舌メイド・コーティ", "race_runefolk", "cool"),
        NpcPortraitMeta("npc_vc_claude", "孤児リーダー・クロード", "race_lycant", "warm"),
        NpcPortraitMeta("npc_vc_totony", "酒場店主トトニー", "npc_grz_alistair", "cool"),
        NpcPortraitMeta("npc_vc_matthew", "“大船長”マシュー・オーグリッド", "npc_tajiwar_baldedard", "cool"),
        NpcPortraitMeta("npc_vc_queria", "“黒の大盾”クエリア副団長", "cls_cbb_spellsword_female", "cool"),
        NpcPortraitMeta("npc_vc_walter", "“麻薬王”ワルター", "art_kobold_boss", "violet"),
        NpcPortraitMeta("vc_fellow_task", "守護剣士タスク", "race_human", "none"),
        NpcPortraitMeta("vc_fellow_nail", "ライフォス神官ネイル", "art_cheerful_girl", "warm"),
        NpcPortraitMeta("vc_fellow_riane", "ミルタバル高司祭リアーネ", "pc_priest", "warm"),
        NpcPortraitMeta("npc_vc_ben_grappler", "剛拳ルーンフォーク・ベン", "art_grappler_lv10", "silver"),
        NpcPortraitMeta("vc_fellow_alicia", "麗剣エルフ・アリシア", "race_elf", "crimson"),

        // ==================== D. 冒険の国グランゼール全38名＋初代王（公式固有顔14名完全反映！） ====================
        NpcPortraitMeta("npc_grz_rob_i", "“迷宮王”ロブ・グランゼールⅠ世", "npc_grz_rob_i"),
        NpcPortraitMeta("npc_grz_joel_ii", "“やり手王”ジョエル・グランゼールⅡ世", "npc_grz_joel_ii"),
        NpcPortraitMeta("npc_grz_lena", "“冒険姫”レナ・グランゼール", "npc_grz_lena"),
        NpcPortraitMeta("npc_grz_rosalia", "“見守り手”ローサリア・グランゼール", "npc_grz_rosalia"),
        NpcPortraitMeta("npc_grz_dora", "“笑う鉄塊”ドーラ・カールスマイヤー", "npc_grz_dora"),
        NpcPortraitMeta("npc_grz_dr_zee", "“地図屋”ドクター・ゼー", "npc_grz_dr_zee"),
        NpcPortraitMeta("npc_grz_gizari", "“探道者”ギザリ・バガザリ", "npc_grz_gizari"),
        NpcPortraitMeta("npc_grz_daytona", "“ミセス・ブラック”デイトナ・ワーゲンディール", "npc_grz_daytona"),
        NpcPortraitMeta("npc_grz_kuriko", "“虚ろな書庫”クリコ", "npc_grz_kuriko"),
        NpcPortraitMeta("npc_grz_zinzabert", "“冬空の燈火”ジンザベルト・レシェク", "npc_grz_zinzabert"),
        NpcPortraitMeta("npc_grz_yunifia", "“雲居の月”ユニフィア・ルコ", "npc_grz_yunifia"),
        NpcPortraitMeta("npc_grz_alistair", "“金の象”アリスター・グッドガメル", "npc_grz_alistair"),
        NpcPortraitMeta("npc_grz_jorg", "“鋼の象”ヨルグ・ハンマーハンド", "npc_grz_jorg"),
        NpcPortraitMeta("npc_grz_hopt", "“裁きの耳”ホプト・ブレッセン", "npc_kf_tanto_spirianu", "cool"),
        NpcPortraitMeta("npc_grz_zawar", "“迷宮鑑定人”ザワー・ボーグナイン", "npc_cyk_stoururu", "violet"),
        NpcPortraitMeta("npc_grz_graf", "“心配性”グラーフ・ボーン", "npc_kf_beol", "warm"),
        NpcPortraitMeta("npc_grz_shawn", "“アウトソーシング”ショーン隊長", "art_veteran_captain", "none"),
        NpcPortraitMeta("npc_grz_thomas", "衛士トーマス・ネイサン", "cls_cbb_heavy_warrior", "silver"),
        NpcPortraitMeta("npc_grz_eunos", "“太陽の微笑み”ユーノス・ブライア", "npc_cyk_ira", "warm"),
        NpcPortraitMeta("npc_grz_anna", "“地上の道しるべ”アンナ", "race_elf", "cool"),
        NpcPortraitMeta("npc_grz_yara", "“女神のごとき”ヤーラ", "art_eria_noble_elf", "warm"),
        NpcPortraitMeta("npc_grz_jacqueline", "受付嬢ジャクリーン", "cls_cbb_scout_female", "none"),
        NpcPortraitMeta("npc_grz_henry", "“手厚い”ヘンリー・カーネル", "npc_cedric_montand", "emerald"),
        NpcPortraitMeta("npc_grz_susan", "司書スーザン・ハミル", "race_runefolk", "cool"),
        NpcPortraitMeta("npc_grz_orca", "“迷宮預言者”オルカ・ギーヴ", "race_tabbit", "violet"),
        NpcPortraitMeta("npc_grz_garun", "“人食い”ガルン・バロア", "npc_kf_beol", "crimson"),
        NpcPortraitMeta("npc_grz_orson", "“新人の審判者”オルソン・インガルス", "npc_grz_zinzabert", "cool"),
        NpcPortraitMeta("npc_grz_hyde", "〈封印門〉支部長ハイド", "race_nightmare", "silver"),
        NpcPortraitMeta("npc_grz_madison", "“迷彩する”マディソン", "art_grappler_lv10", "emerald"),
        NpcPortraitMeta("npc_grz_amizar", "“死攫いネズミ”アミザル", "race_grassrunner", "warm"),
        NpcPortraitMeta("npc_grz_cornwood", "“霊装屋”コルンウッド", "npc_cyk_muiare", "violet"),
        NpcPortraitMeta("npc_grz_elaior", "支配人イーライオー", "npc_kf_vincent_andre", "violet"),
        NpcPortraitMeta("npc_grz_istabreeze", "“隊商長”イスタブリーズ", "npc_kf_deringi_boyle", "warm"),
        NpcPortraitMeta("npc_grz_nasca_nine", "〈根拠の証言者〉ナスカ＆ナイン", "race_tiens", "cool"),
        NpcPortraitMeta("npc_grz_cattleya", "“花街の薬屋”カトレア", "npc_kf_maria_tarl", "violet"),
        NpcPortraitMeta("npc_grz_alice", "“機巧象の娘”アリス・カーバイド", "cls_cbb_magitech_boy", "warm"),
        NpcPortraitMeta("npc_grz_fatima", "“石の象”ファティマ・ファタール", "cls_demonruler_nightmare", "violet"),
        NpcPortraitMeta("npc_grz_mugar", "“保証人”ムガル神官", "race_dwarf", "cool"),
        NpcPortraitMeta("npc_grz_rubert", "“絶妙のナンバー”ルーベルト", "race_tabbit", "warm"),

        // ==================== E. シナリオ固有人物＆初期フェロー ====================
        NpcPortraitMeta("npc_labyrinth_guide", "迷宮の案内人", "cls_druid_elf", "cool"),
        NpcPortraitMeta("npc_homunculus_maria", "“灼光”のマリア／ホムンクルス", "race_alv", "crimson"),
        NpcPortraitMeta("starter_fellow_milly", "新米魔術師ミリィ", "art_lute_milly", "none"),
        NpcPortraitMeta("starter_fellow_gard", "重装神官戦士ガルド", "race_dwarf", "none"),
        NpcPortraitMeta("npc_night_eye_dealer", "〈ナイトアイ〉密売人", "race_shadow", "violet"),

        // ==================== F. 鉄道の都キングスフォール公式NPC（公式固有顔11名完全反映！） ====================
        NpcPortraitMeta("npc_kf_alice_alicedale", "“幼き元老”アリス・アリスデール", "npc_kf_alice_alicedale"),
        NpcPortraitMeta("npc_kf_gaius", "“笑顔の蜜穴熊”ガイウス", "npc_kf_gaius"),
        NpcPortraitMeta("npc_kf_vivica_farg", "“港の守護女神”ヴィヴィカ・ヴィン・ファーグ", "npc_kf_vivica_farg"),
        NpcPortraitMeta("npc_kf_beol", "“荒海の狼”ベオル船長", "npc_kf_beol"),
        NpcPortraitMeta("npc_kf_deringi_boyle", "“火と土の”デリンギ・ボイル", "npc_kf_deringi_boyle"),
        NpcPortraitMeta("npc_kf_permot_irad", "“水色マジック”パーモット・イラド", "npc_kf_permot_irad"),
        NpcPortraitMeta("npc_kf_maria_tarl", "“日々探究”マリア・タール", "npc_kf_maria_tarl"),
        NpcPortraitMeta("npc_kf_vincent_andre", "“古泉”ビンセント・アンドレ", "npc_kf_vincent_andre"),
        NpcPortraitMeta("npc_kf_tanto_spirianu", "“ふわふわギルド長”タント・スピリアヌ", "npc_kf_tanto_spirianu"),
        NpcPortraitMeta("npc_kf_chiche", "“まどろむ記録係”チーチェ", "npc_kf_chiche"),
        NpcPortraitMeta("npc_kf_rad_hollyhock", "“シェイプシフター”ラッド・ホリホック", "npc_cyk_dial", "silver"),
        NpcPortraitMeta("npc_kf_aurocks_ironox", "“鉄牛”オーロックス・アイアンオックス", "race_dwarf", "warm"),
        NpcPortraitMeta("npc_kf_friedrich_strasford", "“神の末裔”フリードリヒ", "npc_dulgrock_sunbeard", "silver"),
        NpcPortraitMeta("npc_kf_karen_gilliam", "“アイドル機関士”カレン・ギリアム", "art_goggle_girl", "warm"),
        NpcPortraitMeta("npc_kf_noi_numeric", "“チクタクマン”ノイ・ヌメリック", "npc_grz_kuriko", "cool"),
        NpcPortraitMeta("npc_kf_hanna", "“クレープ屋のお姉さん”ハンナ", "art_cheerful_girl", "warm"),
        NpcPortraitMeta("npc_kf_fritz_schreiber", "“クレイジースピーディー”フリッツ", "npc_matti_hautaniemi", "crimson"),
        NpcPortraitMeta("npc_kf_duston_gransberry", "“鉄道大司祭”ダストン・グランズベリー", "npc_kf_vincent_andre", "warm"),
        NpcPortraitMeta("npc_kf_lillian_byron", "“学園の慈母”リリアン・バイロン", "race_elf", "emerald"),
        NpcPortraitMeta("npc_kf_alberan_faharis", "“魚河岸のヌシ”アルベラン", "cls_druid_elf", "warm"),
        NpcPortraitMeta("npc_kf_suou", "“包丁の芸術家”スオウ", "race_lildraken", "crimson"),
        NpcPortraitMeta("npc_kf_zalbed_isis", "“ミスタースパイス”ザルベド・イシス", "race_grassrunner", "warm"),
        NpcPortraitMeta("npc_kf_tau_cotini", "“砂を追うもの”ターウ・コティーニ", "race_melia", "emerald"),
        NpcPortraitMeta("npc_kf_poshpo_chikichikon", "“混乱フルスロットル”ポシュポ", "race_runefolk", "violet"),
        NpcPortraitMeta("npc_kf_nira_sisk", "“変わらぬ絹糸”ニラ・シスク", "npc_cyk_raljenna", "warm"),
        NpcPortraitMeta("npc_kf_casenum", "“垂れる蜘蛛”ケースナム", "cls_cbb_scout_male", "violet"),
        NpcPortraitMeta("npc_kf_bam_mortane", "“平等主義者”バム・モルタネ", "npc_vc_ionis", "warm"),
        NpcPortraitMeta("npc_kf_ernst_kirchner", "“白炎の吸血鬼殺し”エルンスト", "npc_grz_jorg", "silver"),
        NpcPortraitMeta("npc_kf_hartmut_stalf", "“豹変君子”ハルトムート", "race_lycant", "violet"),
        NpcPortraitMeta("npc_kf_lou_alay", "“いまだ果てなき”ルー・アレー", "cls_cbb_mage_female", "violet"),
        NpcPortraitMeta("npc_kf_ryan_nazuolta", "“青年団長”ライアン・ナズオルタ", "race_human", "crimson"),
        NpcPortraitMeta("npc_kf_gargandio", "“子供好かれ”ガルガンディオ", "race_lycant", "warm"),
        NpcPortraitMeta("npc_kf_dan_rusher", "〈軌上の鉄獣〉ダン・ラッシャー", "race_dwarf", "warm"),
        NpcPortraitMeta("npc_kf_madeline", "〈智恵の鍵〉受付嬢マデリン", "race_elf", "warm"),
        NpcPortraitMeta("npc_kf_sendor_prof", "学究院センドア教授", "npc_cyk_reynard", "cool"),
        NpcPortraitMeta("npc_kf_kuya", "保線管理者クヤ", "cls_cbb_magitech_boy", "cool"),

        // ==================== G. デモンズライン追憶の守人5名＆主要NPC（公式固有顔5名完全反映！） ====================
        NpcPortraitMeta("npc_dl_alexandra", "“黒狼使い”アレクサンドラ", "npc_dl_alexandra"),
        NpcPortraitMeta("npc_dl_katia", "“英雄殺し”カティア・ロッサ", "npc_dl_katia"),
        NpcPortraitMeta("npc_dl_zai", "“凶弾の魔手”ザイ", "npc_dl_zai"),
        NpcPortraitMeta("npc_dl_tautumi", "“鉄機無双”タウトゥミ", "npc_dl_tautumi"),
        NpcPortraitMeta("npc_dl_nanaly", "“奪命の妾姫”ナナリィ", "npc_dl_nanaly"),
        NpcPortraitMeta("npc_dl_jarno", "ヤルノ・ユリマキ支部長", "npc_grz_zinzabert", "cool"),
        NpcPortraitMeta("npc_dl_irichina", "守人部隊長イリーチナ", "cls_cbb_spellsword_female", "crimson"),
        NpcPortraitMeta("npc_dl_urshuma", "隠棲の槍使いウルシュマ", "race_lildraken", "warm"),
        NpcPortraitMeta("npc_dl_filwick", "森の学者フィルイック", "cls_druid_elf", "emerald"),
        NpcPortraitMeta("npc_dl_totoru", "遺品研究家トトル", "race_tabbit", "emerald"),
        NpcPortraitMeta("npc_dl_vilma", "少女ヴィルマ・リオッサ", "cls_cbb_scout_female", "cool"),
        NpcPortraitMeta("npc_dl_skadi", "妖精の門番スカディ", "race_melia", "cool"),
        NpcPortraitMeta("npc_dl_tuulhidar_dark_dwarf", "“凍鉄の秘鍛冶”バルド・黒鉄炉", "race_dwarf", "crimson"),

        // ==================== H. 星座の町サイレックオード公式NPC（公式固有顔14名完全反映！） ====================
        NpcPortraitMeta("npc_cyk_muiare", "“決めさせる女”ミュイアーレ・ガルトン", "npc_cyk_muiare"),
        NpcPortraitMeta("npc_cyk_hansbell", "“心臓にして頭脳”ハンスベル・ラフィン", "npc_cyk_hansbell"),
        NpcPortraitMeta("npc_cyk_raljenna", "“妥協なき”ラルジェンナ・セグラス", "npc_cyk_raljenna"),
        NpcPortraitMeta("npc_cyk_stea", "“下層探検家”ステア・ベローナ", "npc_cyk_stea"),
        NpcPortraitMeta("npc_cyk_ira", "“イノベーター”イラ・リーヴス", "npc_cyk_ira"),
        NpcPortraitMeta("npc_cyk_stoururu", "“忍び寄るギルド長”ストゥルル・ランキン", "npc_cyk_stoururu"),
        NpcPortraitMeta("npc_cyk_westy", "“星姫”ウェスティ・フェムカーザ", "npc_cyk_westy"),
        NpcPortraitMeta("npc_cyk_asha", "“自警団の花”アシャ・リーベルタース", "npc_cyk_asha"),
        NpcPortraitMeta("npc_cyk_reynard", "“竜騎長”レイナード・ズーミル", "npc_cyk_reynard"),
        NpcPortraitMeta("npc_cyk_vivi", "“雛姫”ヴィヴィ", "npc_cyk_vivi"),
        NpcPortraitMeta("npc_cyk_nack", "“破滅のプランナー”ナック・オーマンド", "npc_cyk_nack"),
        NpcPortraitMeta("npc_cyk_dial", "“書き留めの”ディアル・ローミス", "npc_cyk_dial"),
        NpcPortraitMeta("npc_cyk_jigkhan", "“羽公”ジグカーン", "npc_cyk_jigkhan"),
        NpcPortraitMeta("npc_cyk_mystic_mary", "“霧の可愛子”ミスティック・マリー", "npc_cyk_mystic_mary"),
        NpcPortraitMeta("npc_cyk_gilles", "“押さば動く”ジルス・ゴベリアリ伯爵", "npc_grz_alistair", "cool"),
        NpcPortraitMeta("npc_cyk_christa", "“ふわふわ監察官”クリスタ・トウエラ", "race_elf", "cool"),
        NpcPortraitMeta("npc_cyk_gnogg", "“飛べる酒樽”グノッグ・ケースン", "race_dwarf", "warm"),
        NpcPortraitMeta("npc_cyk_drac", "“銀狼の後継者”ドラックⅢ世", "race_lycant", "silver"),
        NpcPortraitMeta("npc_cyk_nelgo", "“魔術私塾の師”ネルゴ・アランゾ", "cls_cbb_mage_female", "warm"),
        NpcPortraitMeta("npc_cyk_baris", "“赤毛の見習い”バリス・ノス", "npc_grz_dora", "crimson"),
        NpcPortraitMeta("npc_cyk_garock", "“第137支道の万屋”ガロック・ロア", "npc_vc_edward", "warm"),
        NpcPortraitMeta("npc_cyk_mutul", "“黒髭の背負い男”ムトゥル", "race_dwarf", "violet"),
        NpcPortraitMeta("npc_cyk_navari", "“千首落とし”ナーバリ", "race_melia", "silver"),
        NpcPortraitMeta("npc_cyk_karl_decken", "〈朝の静寂荘〉カール・デッケン", "npc_cedric_montand", "cool"),
        NpcPortraitMeta("npc_cyk_sheila_decken", "“白銀の少女”シェイラ・デッケン", "npc_cyk_westy", "cool"),
        NpcPortraitMeta("npc_cyk_rovico", "“氷像の彫刻家”ロヴィコ", "npc_vc_yourelhe", "silver"),
        NpcPortraitMeta("npc_cyk_cody", "見習い迷宮案内人コディ", "race_lycant", "emerald"),
        NpcPortraitMeta("npc_cyk_thompson", "研究所助手トンプソン", "cls_cbb_scout_male", "cool"),
        NpcPortraitMeta("npc_cyk_roger", "空遊ギルドのロジャー", "race_human", "cool"),
        NpcPortraitMeta("npc_cyk_galata", "“知識の剣”見習いガラータ", "cls_cbb_magitech_boy", "warm"),
        NpcPortraitMeta("npc_cyk_zahn", "操霊の権威ザーン・プレグナー", "npc_grz_dr_zee", "violet"),
        NpcPortraitMeta("npc_cyk_rushau", "公認ガイド・ルシャウ", "npc_cyk_stea", "cool"),
        NpcPortraitMeta("npc_cyk_taffy", "相棒魔術師タフィ", "race_tabbit", "emerald"),
        NpcPortraitMeta("npc_cyk_amarie", "“瑠璃の女王”アマリエ・ラビス", "npc_dl_alexandra", "cool"),
        NpcPortraitMeta("npc_cyk_arthur", "“当代一の色男”アーサー・ベルモント", "npc_matyas_hipsthal", "warm"),
        NpcPortraitMeta("npc_cyk_bazbuk", "“まんまる毛むくじゃら”バズブック", "npc_dulgrock_sunbeard", "crimson"),
        NpcPortraitMeta("npc_cyk_cliff", "“静かなる片付け魔”クリフ・ヴィッペル", "race_leprechaun", "cool"),
        NpcPortraitMeta("npc_cyk_dirty_heroes", "“ダーティーヒーローズ”", "art_kobold_boss", "warm"),
        NpcPortraitMeta("npc_cyk_ganzan", "“燃える湯処”ガンザン", "npc_kf_deringi_boyle", "crimson"),
        NpcPortraitMeta("npc_cyk_holfuck", "“マジシャン”ホルフック", "race_tiens", "warm"),
        NpcPortraitMeta("npc_cyk_lereil", "“呪われた乙女”レレイル", "npc_kf_alice_alicedale", "warm"),
        NpcPortraitMeta("npc_cyk_reelw", "“魔鋼鍛ちの”リールゥ", "cls_cbb_spellsword_female", "warm"),
        NpcPortraitMeta("npc_cyk_ronka", "“邪神渡り”ロンカ・ティル・フィエ", "race_grassrunner", "violet"),
        NpcPortraitMeta("npc_cyk_tomatoma", "“風渡りの”トマトマ", "race_dwarf", "warm"),
        NpcPortraitMeta("npc_cyk_viktor", "“ニブルヤート最後の勇者”ビクトール", "race_lildraken", "silver"),
        NpcPortraitMeta("npc_cyk_winde", "“歩く生態学”ワインデ", "race_melia", "warm"),

        // ==================== I. ブルライト博物誌・ユーシズ・グリフォンロード・バトルマスタリー公式NPC ====================
        // ブルライト博物誌 公式固有イラスト11名（＋ヴァイス・アイリス・ドノンⅣ世・イェキュラも300DPI刷新済）
        NpcPortraitMeta("npc_bl_damiano", "“商工の旗印”ダミアーノ商工伯", "npc_bl_damiano"),
        NpcPortraitMeta("npc_bl_sam_burns", "“大いなる父”サム・バーンズ", "npc_bl_sam_burns"),
        NpcPortraitMeta("npc_bl_semet", "“金色鳥”セメト", "npc_bl_semet"),
        NpcPortraitMeta("npc_bl_milana", "“情熱の舞姫”ミラーナ", "npc_bl_milana"),
        NpcPortraitMeta("npc_bl_gauguin", "“鉄壁”ゴーギャン", "npc_bl_gauguin"),
        NpcPortraitMeta("npc_bl_ricord", "“神の手”リコード・アルメニスタン", "npc_bl_ricord"),
        NpcPortraitMeta("npc_bl_sigurd", "“孤独な勇者”シグルド・ホーリィオーダー", "npc_bl_sigurd"),
        NpcPortraitMeta("npc_bl_zeppürgen", "“生ける伝説の飛び縄師”ゼップルゲン", "npc_bl_zeppurgen"),
        NpcPortraitMeta("npc_bl_niyor_nanna", "“成長の空”ニヨル・ナンナ", "npc_bl_niyor_nanna"),
        NpcPortraitMeta("npc_bl_kalkana", "“白き母”カルカナ＝セリタリオン", "npc_bl_kalkana"),
        NpcPortraitMeta("npc_bl_goko_fiftyone", "“神を見る数学者”ゴコ・フィフティワン", "npc_bl_goko_fiftyone"),
        // ブルライト博物誌 各国主要人物＆『マカジャハットの闇』登場NPC
        NpcPortraitMeta("npc_bl_himmel", "“黄金の道標”ヒンメル侯爵", "npc_grz_alistair", "silver"),
        NpcPortraitMeta("npc_bl_heidelgen", "“変人魔動機大好きじいさん”Dr.ハイデルゲン", "npc_kf_vincent_andre", "cool"),
        NpcPortraitMeta("npc_bl_bolton_parkman", "〈ドラゴンファイア〉支部長ボルトン", "attire_bl_dykehorn_armor", "warm"),
        NpcPortraitMeta("npc_bl_lina_parkman", "〈ドラゴンファイア〉受付嬢リーナ", "attire_bl_pamana_dyed", "warm"),
        NpcPortraitMeta("npc_bl_mutrabi", "“砂漠の善意”ムトラビ", "race_weakling_basilisk", "emerald"),
        NpcPortraitMeta("npc_bl_chandra", "“稀代の贋作師”チャンドラ・ハンドゥーン", "npc_grz_jorg", "silver"),
        NpcPortraitMeta("npc_bl_kajibara", "“黒花王子”カジバラ・アグシャプタ", "attire_bl_makajahat_motley", "warm"),
        NpcPortraitMeta("npc_bl_hama_mondan", "“三輪車”ハマ・モンダン", "npc_kf_tanto_spirianu", "cool"),
        NpcPortraitMeta("npc_bl_premodern", "旧式ルーンフォーク・プレモダン", "npc_cyk_raljenna", "silver"),
        NpcPortraitMeta("npc_bl_scars", "死骸区深部銃士スカーズ", "npc_dl_alexandra", "crimson"),
        NpcPortraitMeta("npc_bl_gaston", "死骸区仲買人ガストン", "cls_cbb_scout_male", "warm"),
        NpcPortraitMeta("npc_bl_leolf", "サルベージ隊長レオルフ", "attire_bl_gondoliere", "silver"),
        NpcPortraitMeta("npc_bl_capeiro", "“地上への翼”カペイロ・コルトミス", "race_lildraken", "cool"),
        NpcPortraitMeta("npc_bl_colt_skolur", "浮遊島観測士コルト・スコルゥル", "race_tiens", "cool"),
        NpcPortraitMeta("npc_bl_jiu_leniani", "空中大神殿高位司祭ジウ・レニアニ", "attire_bl_skyweave", "warm"),
        NpcPortraitMeta("npc_bl_mistr_van", "風妖精使いミストル・ヴァン", "cls_druid_elf", "cool"),
        NpcPortraitMeta("npc_bl_nachuna_minen", "『空の書』探求少女ナチュナ・ミネン", "attire_bl_pamana_dyed", "cool"),
        NpcPortraitMeta("npc_bl_jido_baris", "“剛健な監督官”ジド＝バリス", "race_soleil", "cool"),
        NpcPortraitMeta("npc_bl_castor_ilx", "“戦将の片割れ”カストル＝イルクス", "cls_bl_dykehorn_icemage"),
        NpcPortraitMeta("npc_bl_buti_gaudi", "“拳のアニキ”ブティ・ガウディ", "race_lycant", "warm"),
        NpcPortraitMeta("npc_bl_annabelle", "“砂鷲の翠風”アナベル・リトレ", "attire_bl_skyweave", "emerald"),
        NpcPortraitMeta("npc_bl_caitlin", "議員令嬢ケイトリン・ジャンドナート", "attire_bl_dakahm_weave", "cool"),
        NpcPortraitMeta("npc_bl_klaura", "反女王派首謀者クラウラ・リューキン", "attire_bl_dakahm_weave", "crimson"),
        NpcPortraitMeta("npc_bl_nasera_holb", "ラージャハ大使ナセラ・ホルブ", "race_weakling_tannoz", "warm"),
        NpcPortraitMeta("npc_bl_ermolai", "〈夕焼けのダンサー〉支部長エルモライ", "attire_bl_makajahat_motley", "crimson"),
        NpcPortraitMeta("npc_bl_danton", "ハーヴェス大使ダントン", "npc_bl_sam_burns", "silver"),
        NpcPortraitMeta("npc_bl_valerian", "ミラージュ大使ヴァレリアン", "npc_bl_ricord", "cool"),
        NpcPortraitMeta("npc_bl_yaroslav", "情報部長ヤロスラフ・ゴリエフ", "npc_grz_zinzabert", "violet"),
        NpcPortraitMeta("npc_bl_kal_brand", "常連冒険者カル・ブランド", "npc_cyk_hansbell", "warm"),
        // ユーシズ・バトルマスタリー
        NpcPortraitMeta("npc_ysz_magisweeper_desk", "〈マギスイーパー〉学園依頼窓口", "cls_cbb_mage_female", "violet"),
        NpcPortraitMeta("npc_ysz_jack_garson", "公式フェロー『ジャック・ガーソン』", "race_human", "warm"),
        NpcPortraitMeta("bm_npc_arena_dog", "“裏通りの調達屋”ドグ", "race_weakling", "warm"),
        NpcPortraitMeta("bm_npc_arena_inzol", "“歴戦の老剣闘士”インツォル", "race_lildraken", "warm"),
        NpcPortraitMeta("bm_npc_arena_neja", "“歓声の歌姫”ネージャ", "race_tabbit", "warm"),
        NpcPortraitMeta("bm_npc_arena_rachel_healer", "“控え室の救護神官”レイチェル", "pc_priest", "warm"),
        NpcPortraitMeta("bm_npc_nike", "“渡海の戦舞士”ニケ", "race_soleil", "warm"),
        NpcPortraitMeta("bm_npc_isla_phenol", "“椿飾りの氷導師”イスラ・フェノール", "npc_kf_chiche", "cool"),
        NpcPortraitMeta("bm_npc_white_lily", "人気闘士ホワイトリリィ", "cls_bl_pro_grappler", "cool"),
        NpcPortraitMeta("bm_npc_shadow_diva", "悪役闘士シャドウディーヴァー", "attire_bl_gladiator_dress", "violet"),
        NpcPortraitMeta("bm_npc_leon_karlheit", "ハーヴェス騎士レオン・カールハイト", "race_human", "cool"),
        NpcPortraitMeta("bm_npc_rachel_elf", "魔術弓手ラシェル", "cls_cbb_archer_elf", "warm"),
        NpcPortraitMeta("bm_npc_jade", "豪砂拳ジニアスタ道場主ジェイド", "npc_dl_zai", "warm"),
        NpcPortraitMeta("bm_npc_batas", "豪砂拳開祖バタス", "race_nightmare", "warm"),
        NpcPortraitMeta("npc_gr_mauer", "さらわれた妹マウアー", "art_cheerful_girl", "none"),
        NpcPortraitMeta("npc_gr_nio", "宿敵の吸血鬼ニオ", "race_alv", "crimson"),
        NpcPortraitMeta("npc_gr_yushif", "黄金呪刻師ユシフ", "race_dwarf", "warm"),
        NpcPortraitMeta("npc_gr_ulrisa", "テケルロコ神徒ウルリサ", "cls_cbb_spellsword_female", "warm"),
        NpcPortraitMeta("npc_gr_sauril", "真語術徒サウリル", "cls_cbb_mage_female", "warm"),
        NpcPortraitMeta("npc_gr_meze_ksenaui", "筆頭長老メゼー・クセナウイ", "race_lycant", "warm"),
        NpcPortraitMeta("npc_gr_shivanika", "戦闘メイド・シヴァニカ", "race_runefolk", "silver"),
        NpcPortraitMeta("npc_gr_kadea", "探求青年カデア・オーマ", "race_human", "warm"),
        NpcPortraitMeta("npc_gr_yazan", "熟練戦士ヤザン", "cls_druid_elf", "cool"),
        NpcPortraitMeta("npc_gr_fadiya", "呪刻弟子ファディヤ", "race_elf", "warm"),
        NpcPortraitMeta("npc_gr_arnab", "少年魔術師アルナブ", "npc_kf_tanto_spirianu", "violet"),
        NpcPortraitMeta("npc_gr_yamiademia", "“三彩の魔女”ヤミアデミア", "npc_grz_daytona", "crimson"),
        NpcPortraitMeta("npc_gr_belfana", "“バルサゴの踊り子”ベルファナ", "race_shadow", "warm")
    )

    private val allMetaMap: Map<String, NpcPortraitMeta> by lazy {
        (CORE_UNIT_ICONS + NPC_PORTRAIT_META).associateBy { it.id }
    }

    private val LEGACY_ALIAS_MAP: Map<String, String> = mapOf(
        "npc_grz_guard" to "npc_grz_thomas",
        "npc_grz_orca_tabbit" to "npc_grz_orca",
        "npc_garnet_lildraken" to "npc_garnet",
        "npc_matti_leprechaun" to "npc_matti_hautaniemi",
        "npc_gavril_tiens" to "npc_gavril_azarov",
        "npc_lidiya_duchess" to "npc_lidiya_algeeva",
        "npc_lukasz_revenant" to "npc_lukasz_vanveiren",
        "npc_zegan_demonlord" to "npc_zegan",
        "vc_fellow_karin" to "npc_vc_karin",
        "vc_fellow_yourelhe" to "npc_vc_yourelhe",
        "vc_fellow_yuni" to "npc_vc_yuinie",
        "vc_fellow_mary" to "npc_vc_mary",
        "vc_fellow_cesare" to "npc_vc_cesare",
        "vc_fellow_ben" to "npc_vc_ben_grappler",
        "npc_bl_zeppurgen" to "npc_bl_zeppürgen"
    )

    fun normalizeId(spriteId: String): String =
        LEGACY_ALIAS_MAP[spriteId] ?: spriteId

    fun hasPortrait(spriteId: String): Boolean {
        val norm = normalizeId(spriteId)
        return allMetaMap.containsKey(norm) ||
            MASTER_KEY_REDIRECT.containsKey(norm) ||
            webpSlices.containsKey(norm)
    }

    fun getLabel(spriteId: String): String? =
        allMetaMap[normalizeId(spriteId)]?.label

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (isLoaded) return
        try {
            context.applicationContext.assets.open("modern_icons_128.pak").use { rawIn ->
                DataInputStream(BufferedInputStream(rawIn)).use { dis ->
                    val m0 = dis.readByte().toInt().toChar()
                    val m1 = dis.readByte().toInt().toChar()
                    val m2 = dis.readByte().toInt().toChar()
                    val m3 = dis.readByte().toInt().toChar()
                    if ("$m0$m1$m2$m3" != "MI12") return

                    val version = dis.readUnsignedShort()
                    if (version != 1) return
                    val count = dis.readUnsignedShort()

                    data class DirEntry(val key: String, val offset: Int, val length: Int)
                    val dir = ArrayList<DirEntry>(count)
                    var totalPayload = 0
                    for (i in 0 until count) {
                        val kLen = dis.readUnsignedShort()
                        val kBytes = ByteArray(kLen)
                        dis.readFully(kBytes)
                        val off = dis.readInt()
                        val len = dis.readInt()
                        dir.add(DirEntry(String(kBytes, Charsets.UTF_8), off, len))
                        if (off + len > totalPayload) totalPayload = off + len
                    }

                    val payload = ByteArray(totalPayload)
                    dis.readFully(payload)
                    webpSlices.clear()
                    for (e in dir) {
                        if (e.offset >= 0 && e.offset + e.length <= payload.size) {
                            webpSlices[e.key] = payload.copyOfRange(e.offset, e.offset + e.length)
                        }
                    }
                    isLoaded = true
                }
            }
        } catch (_: Exception) {
            // 読み込み失敗時も安全にフォールバック
        }
    }

    /**
     * 肌色ハイライトの自然さを損なわない繊細なトーン変化マトリクス
     */
    private fun buildTintMatrix(mode: String): ColorMatrix? {
        return when (mode) {
            "warm" -> ColorMatrix(
                floatArrayOf(
                    1.04f, 0.02f, 0.00f, 0f, 3f,
                    0.01f, 1.00f, 0.00f, 0f, 1f,
                    0.00f, 0.00f, 0.94f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "cool" -> ColorMatrix(
                floatArrayOf(
                    0.95f, 0.00f, 0.01f, 0f, -3f,
                    0.00f, 1.00f, 0.02f, 0f, 1f,
                    0.00f, 0.02f, 1.05f, 0f, 5f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "crimson" -> ColorMatrix(
                floatArrayOf(
                    1.06f, 0.01f, 0.00f, 0f, 5f,
                    0.00f, 0.96f, 0.00f, 0f, -2f,
                    0.00f, 0.00f, 0.96f, 0f, -2f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "violet" -> ColorMatrix(
                floatArrayOf(
                    1.02f, 0.00f, 0.02f, 0f, 3f,
                    0.00f, 0.96f, 0.00f, 0f, -2f,
                    0.02f, 0.00f, 1.05f, 0f, 5f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "emerald" -> ColorMatrix(
                floatArrayOf(
                    0.95f, 0.01f, 0.00f, 0f, -3f,
                    0.01f, 1.04f, 0.01f, 0f, 4f,
                    0.00f, 0.01f, 0.98f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "silver" -> ColorMatrix().apply { setSaturation(0.55f) }
            else -> null
        }
    }

    /**
     * 指定IDの 192×192 高精細アイコン Bitmap を ARGB_8888 フルカラー展開して返却
     */
    @Synchronized
    fun decodeModernIcon(spriteId: String): Bitmap? {
        val norm = normalizeId(spriteId)
        decodedCache.get(norm)?.let { return it }

        val meta = allMetaMap[norm]
        val rawMaster = meta?.masterKey ?: norm
        val masterKey = MASTER_KEY_REDIRECT[rawMaster] ?: rawMaster
        val bytes = webpSlices[masterKey] ?: webpSlices["race_human"] ?: return null

        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val baseBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

        val tintMat = meta?.let { buildTintMatrix(it.tintMode) }
        val finalBmp = if (tintMat != null) {
            val tinted = Bitmap.createBitmap(baseBmp.width, baseBmp.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(tinted)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(tintMat)
            }
            c.drawBitmap(baseBmp, 0f, 0f, p)
            tinted
        } else {
            baseBmp
        }

        decodedCache.put(norm, finalBmp)
        return finalBmp
    }

    fun resolveForWorldNpc(npc: WorldNpc): String {
        if (allMetaMap.containsKey(npc.id)) return npc.id
        return resolveByNameAndTraits(
            name = npc.fullDisplayName,
            roleOrTitle = "${npc.roleTitle} ${npc.age}",
            race = npc.race,
            gender = npc.gender
        )
    }

    fun resolveForFellow(fellow: FellowProfile): String {
        when (fellow.id) {
            "vc_fellow_task" -> return "vc_fellow_task"
            "vc_fellow_nail" -> return "vc_fellow_nail"
            "vc_fellow_karin" -> return "npc_vc_karin"
            "vc_fellow_yourelhe" -> return "npc_vc_yourelhe"
            "vc_fellow_yuni" -> return "npc_vc_yuinie"
            "vc_fellow_mary" -> return "npc_vc_mary"
            "vc_fellow_cesare" -> return "npc_vc_cesare"
            "vc_fellow_riane" -> return "vc_fellow_riane"
            "vc_fellow_ben" -> return "npc_vc_ben_grappler"
            "vc_fellow_alicia" -> return "vc_fellow_alicia"
            "starter_fellow_milly" -> return "starter_fellow_milly"
            "starter_fellow_gard" -> return "starter_fellow_gard"
            "kf_fellow_kuya" -> return "npc_kf_kuya"
            "dl_fellow_alexandra" -> return "npc_dl_alexandra"
            "dl_fellow_katia" -> return "npc_dl_katia"
            "dl_fellow_zai" -> return "npc_dl_zai"
            "dl_fellow_tautumi" -> return "npc_dl_tautumi"
            "dl_fellow_nanaly" -> return "npc_dl_nanaly"
            "cyk_fellow_cody" -> return "npc_cyk_cody"
            "cyk_fellow_roger" -> return "npc_cyk_roger"
            "ysz_fellow_jack", "fellow_jack_garson" -> return "npc_ysz_jack_garson"
            "bl_fellow_annabelle", "fellow_annabelle" -> return "npc_bl_annabelle"
        }
        return resolveByNameAndTraits(fellow.name, fellow.skillsSummary, fellow.race, "")
    }

    private fun pickVariant(seedText: String, candidates: List<String>): String {
        if (candidates.size == 1) return candidates[0]
        val idx = abs(seedText.hashCode()) % candidates.size
        return candidates[idx]
    }

    fun resolveByNameAndTraits(
        name: String,
        roleOrTitle: String = "",
        race: String = "",
        gender: String = ""
    ): String {
        val s = "$name $roleOrTitle"
        val raceText = if (race.isNotBlank()) race else roleOrTitle
        val genderText = if (gender.isNotBlank()) gender else roleOrTitle
        val isFemale = genderText.contains("女") || genderText.contains("牝") ||
            s.contains("姫") || s.contains("女王") || s.contains("女主人") ||
            s.contains("嬢") || s.contains("巫女") || s.contains("侍女") || s.contains("メイド")
        val isElder = s.contains("老") || s.contains("長老") || s.contains("古参") ||
            s.contains("大司祭") || s.contains("総裁") || s.contains("会長")

        return when {
            // サイレックオード固有人物
            s.contains("ミュイアーレ") -> "npc_cyk_muiare"
            s.contains("ハンスベル") || s.contains("星座の心臓") -> "npc_cyk_hansbell"
            s.contains("ラルジェンナ") -> "npc_cyk_raljenna"
            s.contains("ステア・ベローナ") || s.contains("下層探検家") -> "npc_cyk_stea"
            s.contains("イラ・リーヴス") || s.contains("イノベーター") -> "npc_cyk_ira"
            s.contains("ストゥルル") || s.contains("忍び寄るギルド長") -> "npc_cyk_stoururu"
            s.contains("ウェスティ") || s.contains("星姫") -> "npc_cyk_westy"
            s.contains("アシャ・リーベルタース") || s.contains("自警団の花") -> "npc_cyk_asha"
            s.contains("レイナード・ズーミル") || s.contains("竜騎長") || s.contains("空遊人") -> "npc_cyk_reynard"
            s.contains("ヴィヴィ") && !s.contains("ヴィヴィカ") -> "npc_cyk_vivi"
            s.contains("雛姫") -> "npc_cyk_vivi"
            s.contains("ナック・オーマンド") || s.contains("破滅のプランナー") -> "npc_cyk_nack"
            s.contains("ディアル・ローミス") || s.contains("書き留めの") -> "npc_cyk_dial"
            s.contains("ジグカーン") || s.contains("羽公") -> "npc_cyk_jigkhan"
            s.contains("ミスティック・マリー") -> "npc_cyk_mystic_mary"
            s.contains("グノッグ") || s.contains("飛べる酒樽") -> "npc_cyk_gnogg"
            s.contains("アマリエ") || s.contains("瑠璃の女王") -> "npc_cyk_amarie"
            s.contains("アーサー・ベルモント") -> "npc_cyk_arthur"
            s.contains("バズブック") -> "npc_cyk_bazbuk"
            s.contains("ホルフック") -> "npc_cyk_holfuck"
            s.contains("レレイル") -> "npc_cyk_lereil"
            s.contains("ワインデ") -> "npc_cyk_winde"
            s.contains("ネルゴ") -> "npc_cyk_nelgo"
            s.contains("バリス") -> "npc_cyk_baris"
            s.contains("ガロック") -> "npc_cyk_garock"
            s.contains("ムトゥル") -> "npc_cyk_mutul"
            s.contains("ナーバリ") || s.contains("千首落とし") -> "npc_cyk_navari"
            s.contains("カール・デッケン") -> "npc_cyk_karl_decken"
            s.contains("シェイラ") -> "npc_cyk_sheila_decken"
            s.contains("ロヴィコ") -> "npc_cyk_rovico"
            s.contains("コディ") -> "npc_cyk_cody"
            s.contains("トンプソン") -> "npc_cyk_thompson"
            s.contains("ロジャー") -> "npc_cyk_roger"
            s.contains("ガラータ") -> "npc_cyk_galata"
            s.contains("ザーン") -> "npc_cyk_zahn"
            s.contains("ルシャウ") -> "npc_cyk_rushau"
            s.contains("タフィ") -> "npc_cyk_taffy"

            // ブルライト博物誌・ユーシズ・グリフォンロード・バトルマスタリー
            s.contains("ダミアーノ") || s.contains("商工の旗印") -> "npc_bl_damiano"
            s.contains("サム・バーンズ") || s.contains("大いなる父") -> "npc_bl_sam_burns"
            s.contains("ヒンメル") || s.contains("黄金の道標") -> "npc_bl_himmel"
            s.contains("ハイデルゲン") || s.contains("魔動機大好き") -> "npc_bl_heidelgen"
            s.contains("セメト") || s.contains("金色鳥") -> "npc_bl_semet"
            s.contains("ムトラビ") || s.contains("砂漠の善意") -> "npc_bl_mutrabi"
            s.contains("ミラーナ") || s.contains("情熱の舞姫") -> "npc_bl_milana"
            s.contains("ゴーギャン") -> "npc_bl_gauguin"
            s.contains("チャンドラ") || s.contains("稀代の贋作師") -> "npc_bl_chandra"
            s.contains("カジバラ") || s.contains("黒花王子") -> "npc_bl_kajibara"
            s.contains("リコード・アルメニスタン") || s.contains("神の手") -> "npc_bl_ricord"
            s.contains("シグルド・ホーリィオーダー") || s.contains("孤独な勇者") -> "npc_bl_sigurd"
            s.contains("ハマ・モンダン") -> "npc_bl_hama_mondan"
            s.contains("ゼップルゲン") || s.contains("ゼッフルゲン") || s.contains("飛び縄師") -> "npc_bl_zeppürgen"
            s.contains("ニヨル・ナンナ") || s.contains("成長の空") -> "npc_bl_niyor_nanna"
            s.contains("カペイロ") || s.contains("地上への翼") -> "npc_bl_capeiro"
            s.contains("カルカナ") || s.contains("白き母") -> "npc_bl_kalkana"
            s.contains("ジド＝バリス") || s.contains("剛健な監督官") -> "npc_bl_jido_baris"
            s.contains("カストル＝イルクス") || s.contains("戦将の片割れ") -> "npc_bl_castor_ilx"
            s.contains("ゴコ・フィフティワン") || s.contains("神を見る数学者") -> "npc_bl_goko_fiftyone"
            s.contains("ブティ・ガウディ") || s.contains("拳のアニキ") -> "npc_bl_buti_gaudi"
            s.contains("ケイトリン・ジャンドナート") -> "npc_bl_caitlin"
            s.contains("クラウラ・リューキン") -> "npc_bl_klaura"
            s.contains("ナセラ・ホルブ") -> "npc_bl_nasera_holb"
            s.contains("ホワイトリリィ") -> "bm_npc_white_lily"
            s.contains("シャドウディーヴァー") -> "bm_npc_shadow_diva"
            s.contains("アナベル・リトレ") || s.contains("砂鷲の翠風") -> "npc_bl_annabelle"
            s.contains("ジャック・ガーソン") -> "npc_ysz_jack_garson"
            s.contains("マギスイーパー") -> "npc_ysz_magisweeper_desk"
            s.contains("ユシフ") || s.contains("黄金呪刻") -> "npc_gr_yushif"
            s.contains("ウルリサ") -> "npc_gr_ulrisa"
            s.contains("サウリル") -> "npc_gr_sauril"
            s.contains("クセナウイ") || s.contains("メゼー") -> "npc_gr_meze_ksenaui"
            s.contains("シヴァニカ") -> "npc_gr_shivanika"
            s.contains("カデア") -> "npc_gr_kadea"
            s.contains("ヤザン") -> "npc_gr_yazan"
            s.contains("ファディヤ") -> "npc_gr_fadiya"
            s.contains("アルナブ") -> "npc_gr_arnab"
            s.contains("ヤミアデミア") || s.contains("三彩の魔女") -> "npc_gr_yamiademia"
            s.contains("イスラ・フェノール") -> "bm_npc_isla_phenol"

            // デモンズライン
            s.contains("アレクサンドラ") || s.contains("黒狼使い") -> "npc_dl_alexandra"
            s.contains("カティア") || s.contains("英雄殺し") -> "npc_dl_katia"
            s.contains("ザイ") || s.contains("凶弾の魔手") -> "npc_dl_zai"
            s.contains("タウトゥミ") || s.contains("鉄機無双") -> "npc_dl_tautumi"
            s.contains("ナナリィ") || s.contains("奪命の妾姫") -> "npc_dl_nanaly"
            s.contains("ヤルノ") -> "npc_dl_jarno"
            s.contains("イリーチナ") -> "npc_dl_irichina"
            s.contains("ウルシュマ") -> "npc_dl_urshuma"
            s.contains("フィルイック") -> "npc_dl_filwick"
            s.contains("トトル") -> "npc_dl_totoru"
            s.contains("ヴィルマ") -> "npc_dl_vilma"
            s.contains("スカディ") || s.contains("ムーンライトプリンセス") -> "npc_dl_skadi"

            // キングスフォール
            s.contains("ゴーティエ") || s.contains("鉄鋼総裁") -> "npc_gautier"
            s.contains("アリス・アリスデール") || s.contains("幼き元老") -> "npc_kf_alice_alicedale"
            s.contains("ガイウス") || s.contains("笑顔の蜜穴熊") -> "npc_kf_gaius"
            s.contains("ヴィヴィカ") || s.contains("港の守護女神") || s.contains("ジェーン・クルーク") -> "npc_kf_vivica_farg"
            s.contains("ベオル") || s.contains("荒海の狼") -> "npc_kf_beol"
            s.contains("デリンギ") || s.contains("火と土の") -> "npc_kf_deringi_boyle"
            s.contains("パーモット") || s.contains("水色マジック") -> "npc_kf_permot_irad"
            s.contains("マリア・タール") || s.contains("日々探究") -> "npc_kf_maria_tarl"
            s.contains("ビンセント・アンドレ") || s.contains("古泉") -> "npc_kf_vincent_andre"
            s.contains("タント・スピリアヌ") || s.contains("ふわふわギルド長") -> "npc_kf_tanto_spirianu"
            s.contains("チーチェ") || s.contains("まどろむ記録係") -> "npc_kf_chiche"
            s.contains("カレン・ギリアム") || s.contains("アイドル機関士") -> "npc_kf_karen_gilliam"
            s.contains("ルー・アレー") || s.contains("いまだ果てなき") -> "npc_kf_lou_alay"
            s.contains("クヤ") -> "npc_kf_kuya"
            s.contains("ダン・ラッシャー") -> "npc_kf_dan_rusher"
            s.contains("マデリン") -> "npc_kf_madeline"
            s.contains("センドア") -> "npc_kf_sendor_prof"

            // ヴァイスシティ
            s.contains("ユイニー") || s.contains("ユーニ") -> "npc_vc_yuinie"
            s.contains("クエリア") -> "npc_vc_queria"
            s.contains("チェザーリ") -> "npc_vc_cesare"
            s.contains("テレサ") -> "npc_vc_teresa"
            s.contains("ナグーザーバラ") -> "npc_vc_naguzabara"
            s.contains("ラピュサリス") -> "npc_vc_lapyusaris"
            s.contains("エドワード") -> "npc_vc_edward"
            s.contains("メアリー") && !s.contains("ミスティック") -> "npc_vc_mary"
            s.contains("カリン") -> "npc_vc_karin"
            s.contains("ベネアス") -> "npc_vc_beneas"
            s.contains("レイチェン") -> "npc_vc_raychen"
            s.contains("コーティ") || s.contains("キーラ") -> "npc_vc_corty"
            s.contains("ウルド") -> "npc_vc_uld"
            s.contains("ヨウレルヘ") -> "npc_vc_yourelhe"
            s.contains("ティエラ") -> "npc_vc_tiera"
            s.contains("イオニス") -> "npc_vc_ionis"
            s.contains("クロード") || s.contains("トリシア") -> "npc_vc_claude"
            s.contains("ワルター") -> "npc_vc_walter"
            s.contains("マシュー") || s.contains("レナード・オーグリッド") -> "npc_vc_matthew"
            s.contains("トトニー") -> "npc_vc_totony"
            s.contains("タスク") || s.contains("ジョージ・ハボック") -> "vc_fellow_task"
            s.contains("ネイル") || s.contains("ゼシカ") -> "vc_fellow_nail"
            s.contains("リアーネ") -> "vc_fellow_riane"
            s.contains("ベン") -> "npc_vc_ben_grappler"
            s.contains("アリシア") -> "vc_fellow_alicia"
            s.contains("ミリィ") -> "starter_fellow_milly"
            s.contains("ガルド") -> "starter_fellow_gard"
            s.contains("ホムンクルス") -> "npc_homunculus_maria"
            s.contains("ニクス") -> "npc_falfa_fresia"

            // グランゼール
            s.contains("ロブ・グランゼール") || s.contains("迷宮王") -> "npc_grz_rob_i"
            s.contains("ジョエル") -> "npc_grz_joel_ii"
            s.contains("レナ・グランゼール") || s.contains("冒険姫") || s.contains("リーリャ") -> "npc_grz_lena"
            s.contains("ローサリア") -> "npc_grz_rosalia"
            s.contains("ホプト") -> "npc_grz_hopt"
            s.contains("ルーベルト") -> "npc_grz_rubert"
            s.contains("ザワー") -> "npc_grz_zawar"
            s.contains("ムガル") -> "npc_grz_mugar"
            s.contains("アリスター") -> "npc_grz_alistair"
            s.contains("ヨルグ") -> "npc_grz_jorg"
            s.contains("ファティマ") -> "npc_grz_fatima"
            s.contains("アリス・カーバイド") || s.contains("機巧象") -> "npc_grz_alice"
            s.contains("ジャクリーン") || s.contains("ミニー") || s.contains("ノーラ") -> "npc_grz_jacqueline"
            s.contains("ヤーラ") || s.contains("アマリア") -> "npc_grz_yara"
            s.contains("アンナ") -> "npc_grz_anna"
            s.contains("カトレア") -> "npc_grz_cattleya"
            s.contains("ユーノス") -> "npc_grz_eunos"
            s.contains("オルソン") -> "npc_grz_orson"
            s.contains("ヘンリー") -> "npc_grz_henry"
            s.contains("ジンザベルト") -> "npc_grz_zinzabert"
            s.contains("ドーラ") -> "npc_grz_dora"
            s.contains("コルンウッド") -> "npc_grz_cornwood"
            s.contains("グラーフ") -> "npc_grz_graf"
            s.contains("ユニフィア") -> "npc_grz_yunifia"
            s.contains("デイトナ") -> "npc_grz_daytona"
            s.contains("スーザン") || s.contains("ナイン") -> "npc_grz_susan"
            s.contains("ナスカ") -> "npc_grz_nasca_nine"
            s.contains("クリコ") -> "npc_grz_kuriko"
            s.contains("オルカ") -> "npc_grz_orca"
            s.contains("ガルン") || s.contains("レッサーオーガ") -> "npc_grz_garun"
            s.contains("ハイド") -> "npc_grz_hyde"
            s.contains("マディソン") -> "npc_grz_madison"
            s.contains("ドクター・ゼー") || s.contains("ロバート・デキャン") -> "npc_grz_dr_zee"
            s.contains("ギザリ") -> "npc_grz_gizari"
            s.contains("アミザル") -> "npc_grz_amizar"
            s.contains("イーライオー") -> "npc_grz_elaior"
            s.contains("イスタブリーズ") || s.contains("起こし屋") -> "npc_grz_istabreeze"
            s.contains("ショーン") -> "npc_grz_shawn"
            s.contains("トーマス") || s.contains("黒衣の騎士") -> "npc_grz_thomas"
            s.contains("迷宮の案内人") || s.contains("欠片喰らい") -> "npc_labyrinth_guide"
            s.contains("キリアス") || s.contains("マーティン") || s.contains("売人") || s.contains("ナイトアイ") -> "npc_night_eye_dealer"

            // ルルブII・III 大陸有名人
            s.contains("ヴァイス・ハーヴェス") || s.contains("導きの王") -> "npc_weiss_harves"
            s.contains("アイリス") || s.contains("架け橋姫") -> "npc_iris_harves"
            s.contains("ヴァンデルケン") || s.contains("大魔導公") -> "npc_vanderken_magnus"
            s.contains("ドノン") || s.contains("黒鉄大砲") -> "npc_donon_iv"
            s.contains("イェキュラ") || s.contains("ゾフィー") -> "npc_yekyura"
            s.contains("レナード・ハイライザ") || s.contains("鞘の王") -> "npc_lennard_highrizer"
            s.contains("キルケー") || s.contains("ルイーズ") -> "npc_circe_lancaster"
            s.contains("ドゥルグロック") -> "npc_dulgrock_sunbeard"
            s.contains("ダークドワーフ") || s.contains("黒炎") || s.contains("黒鉄炉") -> "npc_dark_dwarf_smith"
            s.contains("ルゥナ") -> "npc_luna_arshonia"
            s.contains("ファルファ") -> "npc_falfa_fresia"
            s.contains("チェナッカ") -> "npc_chenakka"
            s.contains("デミアン") || s.contains("悪路魔神") -> "npc_demian"
            s.contains("アミード") -> "npc_ameed_tuban"
            s.contains("アルブレクト") -> "npc_albrecht_ashenshield"
            s.contains("ミィニィエル") -> "npc_miniel"
            s.contains("ヴィイ") -> "npc_vii_gared"
            s.contains("ガーネット") -> "npc_garnet"
            s.contains("マティアーシュ") -> "npc_matyas_hipsthal"
            s.contains("エルヴィン") -> "npc_erwin_kudlicka"
            s.contains("ルカーシュ") -> "npc_lukasz_vanveiren"
            s.contains("ナディーヌ") -> "npc_nadinejeme_guinumere"
            s.contains("セドリック") -> "npc_cedric_montand"
            s.contains("タジワール") -> "npc_tajiwar_baldedard"
            s.contains("リジヤ") -> "npc_lidiya_algeeva"
            s.contains("ガブリル") -> "npc_gavril_azarov"
            s.contains("ヨース") -> "npc_joos_vanheiren"
            s.contains("マッティ") -> "npc_matti_hautaniemi"
            s.contains("パット・ポット") -> "npc_pat_pot_deroy"
            s.contains("ヘイスベルト") -> "npc_heisbert_slingel"
            s.contains("ゼガン") || s.contains("ディアボロ") -> "npc_zegan"
            s.contains("ハドルカ") -> "npc_hadolka_gadgaris"
            s.contains("ワナギスカ") -> "npc_wanagiska"
            s.contains("ギョルン") -> "npc_gyorn_drexler"

            // 種族×性別×役職・年齢の多様解決（新種族・希少種・全住民職種も高精細イラストへ！）
            raceText.contains("アルヴ") -> "pc_alv"
            raceText.contains("シャドウ") -> "pc_shadow"
            raceText.contains("ソレイユ") -> "pc_soleil"
            raceText.contains("ウィークリング") -> when {
                raceText.contains("ガルーダ") || s.contains("ガルーダ") -> "pc_weakling_garuda"
                raceText.contains("タンノズ") || s.contains("タンノズ") -> "pc_weakling_tannoz"
                raceText.contains("バジリスク") || s.contains("バジリスク") -> "pc_weakling_basilisk"
                raceText.contains("ミノタウロス") || s.contains("ミノタウロス") -> "pc_weakling_minotaur"
                isFemale -> "pc_weakling_minotaur"
                else -> "pc_weakling"
            }
            raceText.contains("ガルーダ") -> "npc_cyk_jigkhan"
            raceText.contains("メリア短命") -> pickVariant(name, listOf("pc_melia", "npc_chenakka"))
            raceText.contains("メリア") -> if (isFemale) {
                pickVariant(name, listOf("pc_melia", "npc_kf_chiche", "npc_falfa_fresia", "npc_dl_nanaly"))
            } else {
                "pc_melia"
            }
            raceText.contains("ダークドワーフ") -> "npc_dark_dwarf_smith"
            raceText.contains("タビット") -> if (isFemale) {
                pickVariant(name, listOf("pc_tabbit", "npc_vc_raychen"))
            } else {
                pickVariant(name, listOf("pc_tabbit", "npc_kf_tanto_spirianu", "npc_cyk_nack"))
            }
            raceText.contains("ルーンフォーク") -> if (isFemale) {
                pickVariant(name, listOf("pc_runefolk", "npc_cyk_raljenna"))
            } else {
                pickVariant(name, listOf("npc_grz_kuriko", "npc_cyk_dial"))
            }
            raceText.contains("リルドラケン") -> if (isFemale) {
                "npc_grz_gizari"
            } else {
                pickVariant(name, listOf("pc_lildraken", "npc_cyk_reynard"))
            }
            raceText.contains("ナイトメア") -> if (isFemale) {
                pickVariant(name, listOf("pc_demonruler", "npc_vc_teresa", "npc_grz_rosalia"))
            } else {
                pickVariant(name, listOf("pc_nightmare", "npc_cyk_hansbell", "npc_kf_gaius", "npc_dl_zai"))
            }
            raceText.contains("リカント") -> if (isFemale) {
                pickVariant(name, listOf("npc_cyk_stea", "npc_grz_yunifia", "npc_luna_arshonia"))
            } else {
                pickVariant(name, listOf("pc_lycant", "npc_dl_tautumi", "npc_kf_beol"))
            }
            raceText.contains("ティエンス") -> if (isFemale) {
                pickVariant(name, listOf("npc_dl_alexandra", "npc_cyk_vivi"))
            } else {
                pickVariant(name, listOf("pc_tiens", "npc_gavril_azarov"))
            }
            raceText.contains("レプラカーン") -> if (isFemale) {
                pickVariant(name, listOf("pc_leprechaun", "npc_kf_permot_irad"))
            } else if (isElder) {
                pickVariant(name, listOf("npc_cyk_stoururu", "npc_matti_hautaniemi"))
            } else {
                "pc_gunner"
            }
            raceText.contains("グラスランナー") -> "pc_grassrunner"
            raceText.contains("エルフ") || raceText.contains("ハイマン") -> if (isFemale) {
                pickVariant(name, listOf("pc_elf", "pc_archer", "npc_kf_maria_tarl", "npc_cyk_westy", "npc_vc_yuinie"))
            } else {
                pickVariant(name, listOf("pc_fairy", "npc_vc_yourelhe", "npc_vc_cesare"))
            }
            raceText.contains("ドワーフ") -> if (isFemale) {
                pickVariant(name, listOf("npc_cyk_muiare", "npc_grz_dora"))
            } else if (isElder || s.contains("鍛冶")) {
                pickVariant(name, listOf("npc_grz_jorg", "pc_dwarf", "npc_dulgrock_sunbeard"))
            } else {
                pickVariant(name, listOf("pc_dwarf", "npc_kf_deringi_boyle"))
            }
            raceText.contains("フロウライト") -> if (isFemale) "pc_priest" else "npc_cyk_ira"
            raceText.contains("ドレイク") -> "npc_vc_naguzabara"
            raceText.contains("ディアボロ") -> "npc_demian"
            raceText.contains("ハイレブナント") || raceText.contains("ヴァンパイア") -> "npc_lukasz_vanveiren"
            raceText.contains("コボルド") -> "npc_vc_walter"
            raceText.contains("幻獣") || raceText.contains("動物") -> "comp_mount"
            raceText.contains("ドラゴン") -> "mon_dragon"
            raceText.contains("妖精") -> "pc_melia"
            else -> if (isFemale) {
                when {
                    s.contains("神官") || s.contains("司祭") || s.contains("侍祭") || s.contains("薬") ->
                        pickVariant(name, listOf("pc_priest", "npc_dl_katia"))
                    s.contains("魔術") || s.contains("学") || s.contains("教授") || s.contains("書") ->
                        pickVariant(name, listOf("pc_mage", "npc_circe_lancaster", "npc_cyk_mystic_mary"))
                    s.contains("決闘") || s.contains("闘技") || s.contains("剣闘") ->
                        pickVariant(name, listOf("attire_bl_gladiator_dress", "pc_bl_pro_grappler"))
                    s.contains("騎士") || s.contains("衛") || s.contains("戦") || s.contains("鍛冶") ->
                        pickVariant(name, listOf("pc_fencer", "pc_spellsword", "npc_cyk_asha", "attire_bl_gladiator_dress"))
                    else ->
                        pickVariant(name, listOf("pc_scout", "attire_bl_pamana_dyed", "attire_bl_dakahm_weave", "npc_grz_lena", "npc_vc_karin", "npc_cyk_asha"))
                }
            } else {
                when {
                    isElder ->
                        pickVariant(name, listOf("npc_kf_vincent_andre", "npc_grz_rob_i", "npc_tajiwar_baldedard"))
                    s.contains("船") || s.contains("ゴンドラ") || s.contains("港") || s.contains("漁") ->
                        pickVariant(name, listOf("attire_bl_gondoliere", "npc_bl_sam_burns", "npc_kf_beol"))
                    s.contains("芸") || s.contains("劇場") || s.contains("詩") || s.contains("酒") ->
                        pickVariant(name, listOf("attire_bl_makajahat_motley", "npc_bl_sam_burns", "npc_cedric_montand"))
                    s.contains("商") || s.contains("店主") || s.contains("料理") || s.contains("宿") ->
                        pickVariant(name, listOf("npc_grz_alistair", "npc_bl_sam_burns", "npc_cedric_montand", "npc_cyk_ira"))
                    s.contains("学") || s.contains("魔") || s.contains("書記") || s.contains("文官") || s.contains("医師") ->
                        pickVariant(name, listOf("npc_grz_dr_zee", "npc_bl_goko_fiftyone", "pc_bl_dykehorn_icemage", "npc_bl_ricord"))
                    s.contains("騎士") || s.contains("隊長") || s.contains("衛") || s.contains("神官") ->
                        pickVariant(name, listOf("npc_grz_zinzabert", "attire_bl_dykehorn_armor", "pc_heavy_warrior", "npc_bl_ricord", "pc_knight"))
                    else ->
                        pickVariant(name, listOf("pc_knight", "pc_scout_male", "attire_bl_gondoliere", "npc_bl_sigurd", "npc_vc_edward", "npc_joos_vanheiren"))
                }
            }
        }
    }
}
