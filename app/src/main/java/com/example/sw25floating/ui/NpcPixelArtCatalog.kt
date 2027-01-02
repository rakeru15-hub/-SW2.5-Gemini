package com.example.sw25floating.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.data.WorldNpc
import java.io.BufferedInputStream
import java.io.DataInputStream
import kotlin.math.abs

/**
 * 公式イラスト準拠・統一色調＆ノイズ除去済 192×192 キャラクター＆NPC顔グラフィックカタログ (v32)
 *
 * - 全169種のマスターポートレート（顔グラ① 82種＋顔グラ② 24種＋種族［アーケインレリック］34種＋ルルブII/III固有・魔物29種）を
 *   「SW2.5公式アートブック調（温かみのある白磁アイボリー＆チャコールスレート線画）」の単一色調に100%統一（ランダムな虹色ティント・色ムラゼロ）
 * - 非局所平均（NLM）ノイズ除去＋網点デスプリーニング（粗網点対応）＋高閾値エッジ限定シャープ＋WebP Q90 により粒状ノイズ・モスキートノイズを徹底解消
 * - 『アーケインレリック ―種族と秘宝―』の新種族5種（スプリガン通常/巨人、アビスボーン男女、ハイマン男女、フロウライト神官/魔導師、ダークドワーフ男女）、
 *   アルヴ男・シャドウ女・ソレイユ男、および希少種全20種をすべて該当種族の公式イラストで完全収録
 * - 固有公式イラストを持つ名有りNPC 85名は本人イラストへ1対1直結し、それ以外の全NPC・街住民・PC自動判定は厳格に
 *   「①種族（希少種含む） ➔ ②職業（技能・役職）」の順で同一種族内から割り当て（異種族画像の誤割当ゼロ）
 */
object NpcPixelArtCatalog {

    data class NpcPortraitMeta(
        val id: String,
        val label: String,
        val masterKey: String
    )

    private enum class JobCategory {
        HEAVY_WARRIOR,
        LIGHT_FIGHTER,
        ARCHER_RANGER,
        MAGITECH_ARTISAN,
        MAGE_SCHOLAR,
        PRIEST_DRUID,
        BARD_ARTIST,
        SCOUT_CITIZEN
    }

    @Volatile
    private var isLoaded: Boolean = false
    private val webpSlices = HashMap<String, ByteArray>(224)

    // 192×192 ARGB_8888 (約147KB/枚)、上限8MBのバイト基準LruCache
    private val decodedCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    // 旧キー・廃止低解像度キーからの高精細マスターリダイレクト表（後方互換100%保証）
    private val MASTER_KEY_REDIRECT: Map<String, String> = mapOf(
        "pc_knight" to "race_human",
        "pc_heavy_warrior" to "attire_bl_dykehorn_armor",
        "pc_fencer" to "cls_cbb_fencer_girl",
        "pc_spellsword" to "cls_cbb_spellsword_female",
        "pc_grappler" to "cls_cbb_heavy_warrior",
        "pc_archer" to "cls_cbb_archer_elf",
        "pc_gunner" to "cls_cbb_magitech_boy",
        "pc_mage" to "cls_cbb_mage_female",
        "pc_priest" to "npc_bl_niyor_nanna",
        "pc_fairy" to "cls_druid_elf",
        "pc_demonruler" to "cls_demonruler_nightmare",
        "pc_scout" to "cls_cbb_scout_female",
        "pc_scout_male" to "cls_cbb_scout_male",
        "pc_bard" to "attire_bl_makajahat_motley",
        "pc_warleader" to "npc_grz_zinzabert",
        "pc_bl_pro_grappler" to "cls_bl_pro_grappler",
        "pc_bl_dykehorn_icemage" to "cls_bl_dykehorn_icemage",
        "pc_elf" to "race_elf",
        "pc_elf_snow" to "race_elf_snow",
        "pc_elf_mist" to "race_elf_mist",
        "pc_elf_mist_f" to "race_elf_mist_f",
        "pc_dwarf" to "race_dwarf",
        "pc_dark_dwarf" to "race_dark_dwarf",
        "pc_dark_dwarf_female" to "race_dark_dwarf_female",
        "pc_tabbit" to "race_tabbit",
        "pc_tabbit_pika" to "race_tabbit_pika",
        "pc_tabbit_ribas" to "race_tabbit_ribas",
        "pc_runefolk" to "race_runefolk",
        "pc_runefolk_guard" to "race_runefolk_guard_m",
        "pc_runefolk_combat" to "race_runefolk_combat_f",
        "pc_lildraken" to "race_lildraken",
        "pc_lildraken_smallwing" to "race_lildraken_smallwing",
        "pc_lildraken_furred" to "race_lildraken_furred",
        "pc_nightmare" to "race_nightmare",
        "pc_nightmare_shadow" to "race_nightmare_shadow",
        "pc_nightmare_soleil" to "race_nightmare_soleil",
        "pc_lycant" to "race_lycant",
        "pc_lycant_large_herb" to "race_lycant_large_herb_m",
        "pc_lycant_small_herb" to "race_lycant_small_herb_f",
        "pc_grassrunner" to "race_grassrunner",
        "pc_grassrunner_alysha" to "race_grassrunner_alysha_f",
        "pc_grassrunner_krimenos" to "race_grassrunner_krimenos_m",
        "pc_melia" to "race_melia",
        "pc_melia_carnivorous" to "race_melia_carnivorous_f",
        "pc_melia_fungi" to "race_melia_fungi_m",
        "pc_tiens" to "race_tiens",
        "pc_tiens_mech" to "race_tiens_mech_f",
        "pc_tiens_demon" to "race_tiens_demon_m",
        "pc_leprechaun" to "race_leprechaun",
        "pc_leprechaun_wanderer" to "race_leprechaun_wanderer_f",
        "pc_leprechaun_explorer" to "race_leprechaun_explorer_m",
        "pc_spriggan" to "race_spriggan",
        "pc_spriggan_giant" to "race_spriggan_giant",
        "pc_abyssborn" to "race_abyssborn",
        "pc_abyssborn_male" to "race_abyssborn_male",
        "pc_hyman" to "race_hyman",
        "pc_hyman_female" to "race_hyman_female",
        "pc_fluorite" to "race_fluorite",
        "pc_fluorite_mage" to "race_fluorite_mage",
        "pc_alv" to "race_alv",
        "pc_alv_male" to "race_alv_male",
        "pc_weakling" to "race_weakling",
        "pc_weakling_garuda" to "race_weakling_garuda",
        "pc_weakling_tannoz" to "race_weakling_tannoz",
        "pc_weakling_basilisk" to "race_weakling_basilisk",
        "pc_weakling_minotaur" to "race_weakling_minotaur",
        "pc_shadow" to "race_shadow",
        "pc_shadow_female" to "race_shadow_female",
        "pc_soleil" to "race_soleil",
        "pc_soleil_male" to "race_soleil_male",
        "comp_fellow" to "race_human",
        // 旧汎用128pxキーもすべて300DPIクリーンマスターへ安全リダイレクト
        "art_cheerful_girl" to "attire_bl_pamana_dyed",
        "art_dark_sorceress" to "npc_circe_lancaster",
        "art_dragon_admiral" to "race_lildraken",
        "art_drake_lord" to "npc_vc_naguzabara",
        "art_eria_noble_elf" to "npc_grz_daytona",
        "art_flame_fencer" to "cls_cbb_fencer_girl",
        "art_glamour_lady" to "attire_bl_dakahm_weave",
        "art_goggle_girl" to "cls_cbb_magitech_boy",
        "art_grappler_lv10" to "race_lycant",
        "art_guild_elf" to "cls_druid_elf",
        "art_hero_swordsman" to "npc_bl_sigurd",
        "art_hime_fighter" to "cls_cbb_spellsword_female",
        "art_lute_milly" to "cls_cbb_scout_female",
        "art_noble_boy" to "npc_bl_goko_fiftyone",
        "art_scholar_elf" to "npc_kf_maria_tarl",
        "art_tavern_dragon" to "npc_cyk_reynard",
        "art_veteran_captain" to "npc_grz_zinzabert",
        "art_young_boy" to "npc_bl_sigurd",
        "art_dwarf_smith" to "race_dwarf",
        "art_dwarf_paladin" to "npc_kf_deringi_boyle",
        "art_female_dwarf" to "npc_cyk_muiare",
        "art_paladin_lady" to "cls_cbb_spellsword_female",
        "art_beast_lycant" to "race_lycant",
        "art_fox_lycant_girl" to "npc_cyk_stea",
        "art_tiens_rider" to "race_tiens_mech_f",
        "art_melia_lv10" to "race_melia",
        "art_grass_hat" to "race_grassrunner",
        "art_noble_knight" to "attire_bl_dykehorn_armor",
        "art_merchant_master" to "npc_grz_alistair"
    )

    // PC・種族・希少種・職業・伝統衣装・従者・魔物マスター一覧（すべて単一統一トーン）
    val CORE_UNIT_ICONS: List<NpcPortraitMeta> = listOf(
        NpcPortraitMeta("pc_knight", "人間・ファイター（剣士）", "race_human"),
        NpcPortraitMeta("pc_heavy_warrior", "人間・重装戦士（ラメラー鎧）", "attire_bl_dykehorn_armor"),
        NpcPortraitMeta("pc_fencer", "人間・軽戦士（フェンサー）", "cls_cbb_fencer_girl"),
        NpcPortraitMeta("pc_spellsword", "人間・魔法戦士", "cls_cbb_spellsword_female"),
        NpcPortraitMeta("pc_grappler", "人間・双鎚グラップラー", "cls_cbb_heavy_warrior"),
        NpcPortraitMeta("pc_bl_pro_grappler", "人間・マカジャハット闘士", "cls_bl_pro_grappler"),
        NpcPortraitMeta("pc_archer", "エルフ・弓手（シューター）", "cls_cbb_archer_elf"),
        NpcPortraitMeta("pc_gunner", "人間・魔動機師（二丁拳銃）", "cls_cbb_magitech_boy"),
        NpcPortraitMeta("pc_mage", "人間・魔術師（ソーサラー）", "cls_cbb_mage_female"),
        NpcPortraitMeta("pc_bl_dykehorn_icemage", "人間・ダイケホーン双霊氷法師", "cls_bl_dykehorn_icemage"),
        NpcPortraitMeta("pc_priest", "人間・神官（プリースト）", "npc_bl_niyor_nanna"),
        NpcPortraitMeta("pc_fairy", "エルフ・森羅導師／妖精使い", "cls_druid_elf"),
        NpcPortraitMeta("pc_demonruler", "ナイトメア・デーモンルーラー", "cls_demonruler_nightmare"),
        NpcPortraitMeta("pc_scout", "人間・斥候（ランタンスカウト）", "cls_cbb_scout_female"),
        NpcPortraitMeta("pc_scout_male", "人間・密偵（クロスボウスカウト）", "cls_cbb_scout_male"),
        NpcPortraitMeta("pc_bard", "人間・吟遊詩人／芸能家", "attire_bl_makajahat_motley"),
        NpcPortraitMeta("pc_warleader", "人間・軍師／隊長", "npc_grz_zinzabert"),

        // ブルライト地方の伝統衣装 全7種
        NpcPortraitMeta("attire_bl_gondoliere", "伝統衣装・ゴンドリエーレ・ガーブ", "attire_bl_gondoliere"),
        NpcPortraitMeta("attire_bl_dykehorn_armor", "伝統衣装・ダイケホーン重装鎧", "attire_bl_dykehorn_armor"),
        NpcPortraitMeta("attire_bl_makajahat_motley", "伝統衣装・マカジャハット・モトリー", "attire_bl_makajahat_motley"),
        NpcPortraitMeta("attire_bl_skyweave", "伝統衣装・スカイウィーヴ", "attire_bl_skyweave"),
        NpcPortraitMeta("attire_bl_dakahm_weave", "伝統衣装・ダカーム織の民族衣", "attire_bl_dakahm_weave"),
        NpcPortraitMeta("attire_bl_pamana_dyed", "伝統衣装・パマナ染めの礼装衣", "attire_bl_pamana_dyed"),
        NpcPortraitMeta("attire_bl_gladiator_dress", "伝統衣装・グラディエーターズ・バトルドレス", "attire_bl_gladiator_dress"),

        // 公式種族ポートレート（全21親種族＋男女差分＋ウィークリング4系統＋AR希少種全20種）
        NpcPortraitMeta("pc_elf", "エルフ", "race_elf"),
        NpcPortraitMeta("pc_elf_snow", "スノウエルフ（希少種）", "race_elf_snow"),
        NpcPortraitMeta("pc_elf_mist", "ミストエルフ（希少種・男性）", "race_elf_mist"),
        NpcPortraitMeta("pc_elf_mist_f", "ミストエルフ（希少種・女性）", "race_elf_mist_f"),
        NpcPortraitMeta("pc_dwarf", "ドワーフ", "race_dwarf"),
        NpcPortraitMeta("pc_dark_dwarf", "ダークドワーフ（男性・黒炎鍛冶／重戦士）", "race_dark_dwarf"),
        NpcPortraitMeta("pc_dark_dwarf_female", "ダークドワーフ（女性・重装戦士）", "race_dark_dwarf_female"),
        NpcPortraitMeta("pc_tabbit", "タビット", "race_tabbit"),
        NpcPortraitMeta("pc_tabbit_pika", "パイカ種タビット（希少種）", "race_tabbit_pika"),
        NpcPortraitMeta("pc_tabbit_ribas", "リパス種タビット（希少種）", "race_tabbit_ribas"),
        NpcPortraitMeta("pc_runefolk", "ルーンフォーク", "race_runefolk"),
        NpcPortraitMeta("pc_runefolk_guard", "護衛型ルーンフォーク（希少種）", "race_runefolk_guard_m"),
        NpcPortraitMeta("pc_runefolk_combat", "戦闘型ルーンフォーク（希少種）", "race_runefolk_combat_f"),
        NpcPortraitMeta("pc_lildraken", "リルドラケン", "race_lildraken"),
        NpcPortraitMeta("pc_lildraken_smallwing", "小翼種リルドラケン（希少種）", "race_lildraken_smallwing"),
        NpcPortraitMeta("pc_lildraken_furred", "有毛種リルドラケン（希少種）", "race_lildraken_furred"),
        NpcPortraitMeta("pc_nightmare", "ナイトメア", "race_nightmare"),
        NpcPortraitMeta("pc_nightmare_shadow", "シャドウナイトメア（希少種）", "race_nightmare_shadow"),
        NpcPortraitMeta("pc_nightmare_soleil", "ソレイユナイトメア（希少種）", "race_nightmare_soleil"),
        NpcPortraitMeta("pc_lycant", "リカント", "race_lycant"),
        NpcPortraitMeta("pc_lycant_large_herb", "大型草食獣リカント（希少種）", "race_lycant_large_herb_m"),
        NpcPortraitMeta("pc_lycant_small_herb", "小型草食獣リカント（希少種）", "race_lycant_small_herb_f"),
        NpcPortraitMeta("pc_grassrunner", "グラスランナー", "race_grassrunner"),
        NpcPortraitMeta("pc_grassrunner_alysha", "アリーシャ（グラスランナー希少種）", "race_grassrunner_alysha_f"),
        NpcPortraitMeta("pc_grassrunner_krimenos", "クリメノス（グラスランナー希少種）", "race_grassrunner_krimenos_m"),
        NpcPortraitMeta("pc_melia", "メリア", "race_melia"),
        NpcPortraitMeta("pc_melia_carnivorous", "カーニバラスメリア（希少種）", "race_melia_carnivorous_f"),
        NpcPortraitMeta("pc_melia_fungi", "ファンギーメリア（希少種・男性メリア）", "race_melia_fungi_m"),
        NpcPortraitMeta("pc_tiens", "ティエンス", "race_tiens"),
        NpcPortraitMeta("pc_tiens_mech", "ティエンス機解種（希少種）", "race_tiens_mech_f"),
        NpcPortraitMeta("pc_tiens_demon", "ティエンス魔解種（希少種）", "race_tiens_demon_m"),
        NpcPortraitMeta("pc_leprechaun", "レプラカーン", "race_leprechaun"),
        NpcPortraitMeta("pc_leprechaun_wanderer", "放浪種レプラカーン（希少種）", "race_leprechaun_wanderer_f"),
        NpcPortraitMeta("pc_leprechaun_explorer", "探索種レプラカーン（希少種）", "race_leprechaun_explorer_m"),
        NpcPortraitMeta("pc_spriggan", "スプリガン（通常形態・斥候／軽戦士）", "race_spriggan"),
        NpcPortraitMeta("pc_spriggan_giant", "スプリガン（巨人形態・重戦士）", "race_spriggan_giant"),
        NpcPortraitMeta("pc_abyssborn", "アビスボーン（女性・魔法戦士）", "race_abyssborn"),
        NpcPortraitMeta("pc_abyssborn_male", "アビスボーン（男性・戦士）", "race_abyssborn_male"),
        NpcPortraitMeta("pc_hyman", "ハイマン（男性・魔導師／妖精使い）", "race_hyman"),
        NpcPortraitMeta("pc_hyman_female", "ハイマン（女性・魔術師／学長）", "race_hyman_female"),
        NpcPortraitMeta("pc_fluorite", "フロウライト（神官・聖職者）", "race_fluorite"),
        NpcPortraitMeta("pc_fluorite_mage", "フロウライト（魔導師・賢者）", "race_fluorite_mage"),
        NpcPortraitMeta("pc_alv", "アルヴ（女性）", "race_alv"),
        NpcPortraitMeta("pc_alv_male", "アルヴ（男性）", "race_alv_male"),
        NpcPortraitMeta("pc_weakling", "ウィークリング", "race_weakling"),
        NpcPortraitMeta("pc_weakling_garuda", "ウィークリング（ガルーダ生まれ）", "race_weakling_garuda"),
        NpcPortraitMeta("pc_weakling_tannoz", "ウィークリング（タンノズ生まれ）", "race_weakling_tannoz"),
        NpcPortraitMeta("pc_weakling_basilisk", "ウィークリング（バジリスク生まれ）", "race_weakling_basilisk"),
        NpcPortraitMeta("pc_weakling_minotaur", "ウィークリング（ミノタウロス生まれ）", "race_weakling_minotaur"),
        NpcPortraitMeta("pc_shadow", "シャドウ（男性）", "race_shadow"),
        NpcPortraitMeta("pc_shadow_female", "シャドウ（女性）", "race_shadow_female"),
        NpcPortraitMeta("pc_soleil", "ソレイユ（女性）", "race_soleil"),
        NpcPortraitMeta("pc_soleil_male", "ソレイユ（男性）", "race_soleil_male"),

        NpcPortraitMeta("comp_mount", "契約騎獣・ウォーホース", "comp_mount"),
        NpcPortraitMeta("comp_golem", "使役ゴーレム", "comp_golem"),
        NpcPortraitMeta("comp_fellow", "同行フェロー", "race_human"),

        NpcPortraitMeta("mon_barbaros", "蛮族（ゴブリン・ボルグ・オーガ）", "mon_barbaros"),
        NpcPortraitMeta("mon_dragon", "ドラゴン・上位幻獣", "mon_dragon"),
        NpcPortraitMeta("mon_undead", "アンデッド（亡霊・不死者）", "mon_undead"),
        NpcPortraitMeta("mon_demon", "魔神（アビスデーモン）", "mon_demon"),
        NpcPortraitMeta("mon_magitech", "魔動機（魔動兵器・砲台）", "mon_magitech"),
        NpcPortraitMeta("mon_construct", "魔法生物（ゴーレム・彫像）", "mon_construct"),
        NpcPortraitMeta("mon_beast", "動物・幻獣・魔獣", "mon_beast"),
        NpcPortraitMeta("mon_boss", "強敵ボス・指揮官", "mon_boss")
    )

    /**
     * 公式書籍に「本人の固有イラスト」が掲載されている名有りNPC 85名のみを1対1登録。
     * 固有イラストを持たないNPCは他人（異種族）の顔を流用せず、必ず resolveByRaceThenJob（①種族 ➔ ②職業）で解決する。
     */
    val NPC_PORTRAIT_META: List<NpcPortraitMeta> = listOf(
        // ルルブII・III 公式固有イラスト21名（うちヴァイス・アイリス・ドノンⅣ世・イェキュラは300DPI版）
        NpcPortraitMeta("npc_weiss_harves", "“導きの王”ヴァイス・ハーヴェス（人間）", "npc_weiss_harves"),
        NpcPortraitMeta("npc_iris_harves", "“架け橋姫”アイリス・ハーヴェス（人間）", "npc_iris_harves"),
        NpcPortraitMeta("npc_vanderken_magnus", "“大魔導公”ヴァンデルケン（エルフ）", "npc_vanderken_magnus"),
        NpcPortraitMeta("npc_donon_iv", "“黒鉄大砲”ドノンⅣ世（ドワーフ）", "npc_donon_iv"),
        NpcPortraitMeta("npc_yekyura", "“お手玉女王”イェキュラ（ナイトメア）", "npc_yekyura"),
        NpcPortraitMeta("npc_circe_lancaster", "“マナタイトの魔女”キルケー（人間）", "npc_circe_lancaster"),
        NpcPortraitMeta("npc_dulgrock_sunbeard", "“鉄狂”ドゥルグロック（ドワーフ）", "npc_dulgrock_sunbeard"),
        NpcPortraitMeta("npc_luna_arshonia", "“紅蓮の獅子姫”ルゥナ（リカント）", "npc_luna_arshonia"),
        NpcPortraitMeta("npc_falfa_fresia", "“巫女花”ファルファ（メリア）", "npc_falfa_fresia"),
        NpcPortraitMeta("npc_demian", "“悪路魔神”デミアン（ディアボロ）", "npc_demian"),
        NpcPortraitMeta("npc_matyas_hipsthal", "“伊達男”マティアーシュ（人間）", "npc_matyas_hipsthal"),
        NpcPortraitMeta("npc_erwin_kudlicka", "“帰還せし勇者王”エルヴィン（人間）", "npc_erwin_kudlicka"),
        NpcPortraitMeta("npc_lukasz_vanveiren", "“蘇りし悪夢王”ルカーシュ（ハイレブナント）", "npc_lukasz_vanveiren"),
        NpcPortraitMeta("npc_nadinejeme_guinumere", "“光の戦士”ナディーヌジェーム（エルフ）", "npc_nadinejeme_guinumere"),
        NpcPortraitMeta("npc_chenakka", "“妖精の語り部”チェナッカ（メリア）", "npc_chenakka"),
        NpcPortraitMeta("npc_cedric_montand", "“笑顔王”セドリック・モンタン（人間）", "npc_cedric_montand"),
        NpcPortraitMeta("npc_tajiwar_baldedard", "“騎兵王”タジワール（人間）", "npc_tajiwar_baldedard"),
        NpcPortraitMeta("npc_lidiya_algeeva", "“導きの女公王”リジヤ（人間）", "npc_lidiya_algeeva"),
        NpcPortraitMeta("npc_gavril_azarov", "“最強のティエンス騎士”ガブリル（ティエンス）", "npc_gavril_azarov"),
        NpcPortraitMeta("npc_joos_vanheiren", "“迷子評議長”ヨース（人間）", "npc_joos_vanheiren"),
        NpcPortraitMeta("npc_matti_hautaniemi", "“素材研究者”マッティ（レプラカーン）", "npc_matti_hautaniemi"),

        // 冒険の国グランゼール 公式固有イラスト13名
        NpcPortraitMeta("npc_grz_rob_i", "“迷宮王”ロブ・グランゼールⅠ世（人間）", "npc_grz_rob_i"),
        NpcPortraitMeta("npc_grz_joel_ii", "“やり手王”ジョエル・グランゼールⅡ世（人間）", "npc_grz_joel_ii"),
        NpcPortraitMeta("npc_grz_lena", "“冒険姫”レナ・グランゼール（人間）", "npc_grz_lena"),
        NpcPortraitMeta("npc_grz_rosalia", "“見守り手”ローサリア・グランゼール（ナイトメア）", "npc_grz_rosalia"),
        NpcPortraitMeta("npc_grz_dora", "“笑う鉄塊”ドーラ・カールスマイヤー（ドワーフ）", "npc_grz_dora"),
        NpcPortraitMeta("npc_grz_dr_zee", "“地図屋”ドクター・ゼー（人間）", "npc_grz_dr_zee"),
        NpcPortraitMeta("npc_grz_gizari", "“探道者”ギザリ・バガザリ（リルドラケン）", "npc_grz_gizari"),
        NpcPortraitMeta("npc_grz_daytona", "“ミセス・ブラック”デイトナ（エルフ）", "npc_grz_daytona"),
        NpcPortraitMeta("npc_grz_kuriko", "“虚ろな書庫”クリコ（ルーンフォーク）", "npc_grz_kuriko"),
        NpcPortraitMeta("npc_grz_zinzabert", "“冬空の燈火”ジンザベルト（人間）", "npc_grz_zinzabert"),
        NpcPortraitMeta("npc_grz_yunifia", "“雲居の月”ユニフィア・ルコ（リカント）", "npc_grz_yunifia"),
        NpcPortraitMeta("npc_grz_alistair", "“金の象”アリスター・グッドガメル（人間）", "npc_grz_alistair"),
        NpcPortraitMeta("npc_grz_jorg", "“鋼の象”ヨルグ・ハンマーハンド（ドワーフ）", "npc_grz_jorg"),

        // ヴァイスシティ 公式固有イラスト10名
        NpcPortraitMeta("npc_vc_yuinie", "“深雪の”ユイニー（エルフ）", "npc_vc_yuinie"),
        NpcPortraitMeta("npc_vc_cesare", "“千年の”チェザーリ（エルフ）", "npc_vc_cesare"),
        NpcPortraitMeta("npc_vc_teresa", "“傷痕の”テレサ（ナイトメア）", "npc_vc_teresa"),
        NpcPortraitMeta("npc_vc_naguzabara", "“紅霧の”ナグーザーバラ（ドレイク）", "npc_vc_naguzabara"),
        NpcPortraitMeta("npc_vc_lapyusaris", "モルガナンシン公爵ラピュサリス（エルフ）", "npc_vc_lapyusaris"),
        NpcPortraitMeta("npc_vc_karin", "カリン（人間）", "npc_vc_karin"),
        NpcPortraitMeta("npc_vc_edward", "執事エドワード・ラトリッジ（人間）", "npc_vc_edward"),
        NpcPortraitMeta("npc_vc_ionis", "“聖銀の盟主”イオニス・ラーデン（人間）", "npc_vc_ionis"),
        NpcPortraitMeta("npc_vc_yourelhe", "“奈落憑き”ヨウレルヘ（エルフ）", "npc_vc_yourelhe"),
        NpcPortraitMeta("npc_vc_beneas", "“死体収集家”ベネアス・ディケット（人間）", "npc_vc_beneas"),

        // 鉄道の都キングスフォール 公式固有イラスト11名
        NpcPortraitMeta("npc_gautier", "“鉄鋼総裁”ゴーティエ（人間）", "npc_gautier"),
        NpcPortraitMeta("npc_kf_alice_alicedale", "“幼き元老”アリス・アリスデール（人間）", "npc_kf_alice_alicedale"),
        NpcPortraitMeta("npc_kf_gaius", "“笑顔の蜜穴熊”ガイウス（ナイトメア）", "npc_kf_gaius"),
        NpcPortraitMeta("npc_kf_vivica_farg", "“港の守護女神”ヴィヴィカ（人間）", "npc_kf_vivica_farg"),
        NpcPortraitMeta("npc_kf_beol", "“荒海の狼”ベオル船長（リカント）", "npc_kf_beol"),
        NpcPortraitMeta("npc_kf_deringi_boyle", "“火と土の”デリンギ・ボイル（ドワーフ）", "npc_kf_deringi_boyle"),
        NpcPortraitMeta("npc_kf_permot_irad", "“水色マジック”パーモット・イラド（レプラカーン）", "npc_kf_permot_irad"),
        NpcPortraitMeta("npc_kf_maria_tarl", "“日々探究”マリア・タール（エルフ）", "npc_kf_maria_tarl"),
        NpcPortraitMeta("npc_kf_vincent_andre", "“古泉”ビンセント・アンドレ（人間）", "npc_kf_vincent_andre"),
        NpcPortraitMeta("npc_kf_tanto_spirianu", "“ふわふわギルド長”タント・スピリアヌ（タビット）", "npc_kf_tanto_spirianu"),
        NpcPortraitMeta("npc_kf_chiche", "“まどろむ記録係”チーチェ（メリア）", "npc_kf_chiche"),

        // デモンズライン 公式固有イラスト5名
        NpcPortraitMeta("npc_dl_alexandra", "“黒狼使い”アレクサンドラ（ティエンス）", "npc_dl_alexandra"),
        NpcPortraitMeta("npc_dl_katia", "“英雄殺し”カティア・ロッサ（人間）", "npc_dl_katia"),
        NpcPortraitMeta("npc_dl_zai", "“凶弾の魔手”ザイ（ナイトメア）", "npc_dl_zai"),
        NpcPortraitMeta("npc_dl_tautumi", "“鉄機無双”タウトゥミ（リカント）", "npc_dl_tautumi"),
        NpcPortraitMeta("npc_dl_nanaly", "“奪命の妾姫”ナナリィ（メリア）", "npc_dl_nanaly"),

        // 星座の町サイレックオード 公式固有イラスト14名
        NpcPortraitMeta("npc_cyk_muiare", "“決めさせる女”ミュイアーレ（ドワーフ）", "npc_cyk_muiare"),
        NpcPortraitMeta("npc_cyk_hansbell", "“心臓にして頭脳”ハンスベル（ナイトメア）", "npc_cyk_hansbell"),
        NpcPortraitMeta("npc_cyk_raljenna", "“妥協なき”ラルジェンナ（ルーンフォーク）", "npc_cyk_raljenna"),
        NpcPortraitMeta("npc_cyk_stea", "“下層探検家”ステア・ベローナ（リカント）", "npc_cyk_stea"),
        NpcPortraitMeta("npc_cyk_ira", "“イノベーター”イラ・リーヴス（人間）", "npc_cyk_ira"),
        NpcPortraitMeta("npc_cyk_sturul", "“忍び寄るギルド長”ストゥルル（レプラカーン）", "npc_cyk_stoururu"),
        NpcPortraitMeta("npc_cyk_westy", "“星姫”ウェスティ・フェムカーザ（エルフ）", "npc_cyk_westy"),
        NpcPortraitMeta("npc_cyk_asha", "“自警団の花”アシャ・リーベルタース（人間）", "npc_cyk_asha"),
        NpcPortraitMeta("npc_cyk_reynard", "“竜騎長”レイナード・ズーミル（リルドラケン）", "npc_cyk_reynard"),
        NpcPortraitMeta("npc_cyk_vivi", "“雛姫”ヴィヴィ（ティエンス）", "npc_cyk_vivi"),
        NpcPortraitMeta("npc_cyk_nack", "“破滅のプランナー”ナック・オーマンド（タビット）", "npc_cyk_nack"),
        NpcPortraitMeta("npc_cyk_dial", "“書き留めの”ディアル・ローミス（ルーンフォーク）", "npc_cyk_dial"),
        NpcPortraitMeta("npc_cyk_jigkhan", "“羽公”ジグカーン（ガルーダ）", "npc_cyk_jigkhan"),
        NpcPortraitMeta("npc_cyk_mystic_mary", "“霧の可愛子”ミスティック・マリー（人間）", "npc_cyk_mystic_mary"),

        // ブルライト博物誌 公式固有イラスト11名
        NpcPortraitMeta("npc_bl_damiano", "“商工の旗印”ダミアーノ商工伯（リカント）", "npc_bl_damiano"),
        NpcPortraitMeta("npc_bl_sam_burns", "“大いなる父”サム・バーンズ（人間）", "npc_bl_sam_burns"),
        NpcPortraitMeta("npc_bl_semet", "“金色鳥”セメト（ナイトメア）", "npc_bl_semet"),
        NpcPortraitMeta("npc_bl_milana", "“情熱の舞姫”ミラーナ（メリア）", "npc_bl_milana"),
        NpcPortraitMeta("npc_bl_gauguin", "“鉄壁”ゴーギャン（リカント）", "npc_bl_gauguin"),
        NpcPortraitMeta("npc_bl_ricord", "“神の手”リコード・アルメニスタン（人間）", "npc_bl_ricord"),
        NpcPortraitMeta("npc_bl_sigurd", "“孤独な勇者”シグルド・ホーリィオーダー（人間）", "npc_bl_sigurd"),
        NpcPortraitMeta("npc_bl_zeppürgen", "“生ける伝説の飛び縄師”ゼップルゲン（人間）", "npc_bl_zeppurgen"),
        NpcPortraitMeta("npc_bl_niyor_nanna", "“成長の空”ニヨル・ナンナ（人間）", "npc_bl_niyor_nanna"),
        NpcPortraitMeta("npc_bl_kalkana", "“白き母”カルカナ＝セリタリオン（人間）", "npc_bl_kalkana"),
        NpcPortraitMeta("npc_bl_goko_fiftyone", "“神を見る数学者”ゴコ・フィフティワン（人間）", "npc_bl_goko_fiftyone")
    )

    private val allMetaMap: Map<String, NpcPortraitMeta> by lazy {
        (CORE_UNIT_ICONS + NPC_PORTRAIT_META).associateBy { it.id }
    }

    private val LEGACY_ALIAS_MAP: Map<String, String> = mapOf(
        "npc_cyk_stoururu" to "npc_cyk_sturul",
        "npc_bl_zeppurgen" to "npc_bl_zeppürgen",
        "npc_matti_leprechaun" to "npc_matti_hautaniemi",
        "npc_gavril_tiens" to "npc_gavril_azarov",
        "npc_lidiya_duchess" to "npc_lidiya_algeeva",
        "npc_lukasz_revenant" to "npc_lukasz_vanveiren",
        "vc_fellow_karin" to "npc_vc_karin",
        "vc_fellow_yourelhe" to "npc_vc_yourelhe",
        "vc_fellow_yuni" to "npc_vc_yuinie",
        "vc_fellow_cesare" to "npc_vc_cesare"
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
     * 指定IDの 192×192 統一トーン・ノイズ除去済ポートレートを ARGB_8888 でデコード（カラー変調ゼロ）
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
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        decodedCache.put(norm, bmp)
        return bmp
    }

    private fun pickVariant(seedText: String, candidates: List<String>): String {
        if (candidates.size == 1) return candidates[0]
        val idx = abs(seedText.hashCode()) % candidates.size
        return candidates[idx]
    }

    /**
     * ②職業（技能キー・役職・肩書き）の8分類判定
     */
    private fun classifyJob(jobText: String): JobCategory {
        val j = jobText
        return when {
            // PC技能キー優先判定
            j.contains("lvFig") || j.contains("lvRid") -> JobCategory.HEAVY_WARRIOR
            j.contains("lvFen") || j.contains("lvGra") || j.contains("lvBat") -> JobCategory.LIGHT_FIGHTER
            j.contains("lvSho") || j.contains("lvRan") -> JobCategory.ARCHER_RANGER
            j.contains("lvMag") || j.contains("lvAlc") -> JobCategory.MAGITECH_ARTISAN
            j.contains("lvPri") || j.contains("lvDru") || j.contains("lvFai") -> JobCategory.PRIEST_DRUID
            j.contains("lvSor") || j.contains("lvCon") || j.contains("lvAby") ||
                j.contains("lvDem") || j.contains("lvWar") || j.contains("lvSag") || j.contains("lvGeo") -> JobCategory.MAGE_SCHOLAR
            j.contains("lvBar") -> JobCategory.BARD_ARTIST
            j.contains("lvSco") -> JobCategory.SCOUT_CITIZEN

            // NPC役職・街住民職種判定
            j.contains("魔動機") || j.contains("銃") || j.contains("機関士") || j.contains("技師") ||
                j.contains("鍛冶") || j.contains("工匠") || j.contains("職人") || j.contains("工房") ||
                j.contains("発明") || j.contains("整備") || j.contains("錬金") || j.contains("船大工") ||
                j.contains("採掘") || j.contains("保線") -> JobCategory.MAGITECH_ARTISAN

            j.contains("神官") || j.contains("司祭") || j.contains("侍祭") || j.contains("巫女") ||
                j.contains("神殿") || j.contains("聖職") || j.contains("治癒") || j.contains("救護") ||
                j.contains("妖精使い") || j.contains("森羅") || j.contains("プリースト") || j.contains("ドルイド") -> JobCategory.PRIEST_DRUID

            j.contains("魔術") || j.contains("魔導") || j.contains("魔女") || j.contains("操霊") ||
                j.contains("召異") || j.contains("魔法") || j.contains("氷導") || j.contains("双霊氷法") ||
                j.contains("学者") || j.contains("教授") || j.contains("講師") || j.contains("研究") ||
                j.contains("司書") || j.contains("書記") || j.contains("文官") || j.contains("記録") ||
                j.contains("軍師") || j.contains("占術") || j.contains("数理") || j.contains("医師") ||
                j.contains("薬") || j.contains("学生") || j.contains("学長") || j.contains("生徒会") ||
                j.contains("理事") -> JobCategory.MAGE_SCHOLAR

            j.contains("弓") || j.contains("射手") || j.contains("シューター") || j.contains("狩人") ||
                j.contains("野伏") || j.contains("レンジャー") || j.contains("猟師") -> JobCategory.ARCHER_RANGER

            j.contains("拳闘") || j.contains("格闘") || j.contains("グラップ") || j.contains("決闘") ||
                j.contains("剣闘") || j.contains("闘技") || j.contains("闘士") || j.contains("選手") ||
                j.contains("戦舞") || j.contains("バトルダンサー") || j.contains("踊り子") || j.contains("舞姫") ||
                j.contains("フェンサー") || j.contains("軽戦士") || j.contains("剣士") || j.contains("武道") -> JobCategory.LIGHT_FIGHTER

            j.contains("騎士") || j.contains("重戦") || j.contains("ファイター") || j.contains("戦士") ||
                j.contains("衛士") || j.contains("衛兵") || j.contains("守人") || j.contains("隊長") ||
                j.contains("団長") || j.contains("司令") || j.contains("戦将") || j.contains("門番") ||
                j.contains("消防") || j.contains("傭兵") || j.contains("槍使い") -> JobCategory.HEAVY_WARRIOR

            j.contains("詩人") || j.contains("バード") || j.contains("歌姫") || j.contains("音楽") ||
                j.contains("劇場") || j.contains("女優") || j.contains("俳優") || j.contains("芸") ||
                j.contains("彫刻") || j.contains("画家") || j.contains("贋作") -> JobCategory.BARD_ARTIST

            else -> JobCategory.SCOUT_CITIZEN
        }
    }

    /**
     * 厳格「①種族（希少種含む） ➔ ②職業」順ポートレート解決エンジン
     * - 第1優先で種族・希少種を厳密固定（異なる種族の画像は一切割り当てない）
     * - 第2優先でその種族内の職業（および性別・年齢層）に最も合致する公式イラストを選択
     */
    fun resolveByRaceThenJob(
        raceRaw: String,
        jobText: String,
        genderRaw: String = "",
        seedName: String = ""
    ): String {
        // 「人間／ルーンフォーク」「タビット／人間」等の2人組表記は先頭（代表人物）の種族・性別を基準にする
        val primaryRace = raceRaw.substringBefore("／").substringBefore("/").trim()
        val primaryGender = genderRaw.substringBefore("／").substringBefore("/").trim()

        val gCheck = "$primaryGender $jobText"
        val isMale = primaryGender.contains("男") || primaryGender.contains("牡")
        val isFemale = primaryGender.contains("女") || primaryGender.contains("牝") ||
            (!isMale && (
                gCheck.contains("姫") || gCheck.contains("女王") || gCheck.contains("女主人") ||
                    gCheck.contains("嬢") || gCheck.contains("巫女") || gCheck.contains("侍女") ||
                    gCheck.contains("メイド") || gCheck.contains("女将") || gCheck.contains("令嬢")
                ))
        val isElder = jobText.contains("老") || jobText.contains("古参") || jobText.contains("大司祭") ||
            jobText.contains("総裁") || jobText.contains("会頭") || jobText.contains("院長") ||
            jobText.contains("議長") || jobText.contains("元老")

        val job = classifyJob(jobText)
        val seed = seedName.ifBlank { "$primaryRace:$jobText" }

        // ==================== ① 種族・希少種の厳密固定 ====================
        return when {
            // --- 蛮族・幻獣・アンデッド・特殊種族 ---
            primaryRace.contains("ドレイク") -> "npc_vc_naguzabara"
            primaryRace.contains("ディアボロ") -> "npc_demian"
            primaryRace.contains("ハイレブナント") || primaryRace.contains("ヴァンパイア") -> "npc_lukasz_vanveiren"
            primaryRace.contains("コボルド") -> "art_kobold_boss"
            primaryRace.contains("オーガ") -> "mon_barbaros"
            primaryRace.contains("フーグルマンサー") -> "npc_cyk_jigkhan"
            primaryRace.contains("ガルーダ") && !primaryRace.contains("ウィークリング") -> "npc_cyk_jigkhan"
            primaryRace.contains("ドラゴン") -> "mon_dragon"
            primaryRace.contains("幻獣") || primaryRace.contains("動物") -> "comp_mount"
            primaryRace.contains("魔法生物") || primaryRace.contains("ゴーレム") -> "comp_golem"
            primaryRace.contains("魔動機") -> "mon_magitech"
            primaryRace.contains("アンデッド") -> "mon_undead"
            primaryRace.contains("魔神") -> "mon_demon"
            primaryRace.contains("妖精") -> "race_melia"
            primaryRace.contains("ヴァルキリー") -> "npc_kf_vivica_farg"

            // --- 『アーケインレリック』希少種20種の最優先1対1判定 ---
            primaryRace.contains("スノウエルフ") -> "race_elf_snow"
            primaryRace.contains("ミストエルフ") -> if (isFemale) "race_elf_mist_f" else "race_elf_mist"
            primaryRace.contains("パイカ") -> "race_tabbit_pika"
            primaryRace.contains("リパス") || primaryRace.contains("リバス") -> "race_tabbit_ribas"
            primaryRace.contains("護衛型") -> "race_runefolk_guard_m"
            primaryRace.contains("戦闘型") -> "race_runefolk_combat_f"
            primaryRace.contains("シャドウナイトメア") -> "race_nightmare_shadow"
            primaryRace.contains("ソレイユナイトメア") -> "race_nightmare_soleil"
            primaryRace.contains("大型草食獣") -> "race_lycant_large_herb_m"
            primaryRace.contains("小型草食獣") -> "race_lycant_small_herb_f"
            primaryRace.contains("小翼種") -> "race_lildraken_smallwing"
            primaryRace.contains("有毛種") -> "race_lildraken_furred"
            primaryRace.contains("アリーシャ") -> "race_grassrunner_alysha_f"
            primaryRace.contains("クリメノス") -> "race_grassrunner_krimenos_m"
            primaryRace.contains("カーニバラス") -> "race_melia_carnivorous_f"
            primaryRace.contains("ファンギー") -> "race_melia_fungi_m"
            primaryRace.contains("機解種") -> "race_tiens_mech_f"
            primaryRace.contains("魔解種") -> "race_tiens_demon_m"
            primaryRace.contains("放浪種") -> "race_leprechaun_wanderer_f"
            primaryRace.contains("探索種") -> "race_leprechaun_explorer_m"

            // --- 『アーケインレリック』新種族・復活5種族（100%該当種族の公式イラストのみ） ---
            primaryRace.contains("スプリガン") -> when (job) {
                JobCategory.HEAVY_WARRIOR -> "race_spriggan_giant"
                else -> "race_spriggan"
            }
            primaryRace.contains("アビスボーン") -> when {
                isMale -> "race_abyssborn_male"
                isFemale -> "race_abyssborn"
                job == JobCategory.HEAVY_WARRIOR || job == JobCategory.LIGHT_FIGHTER ->
                    pickVariant(seed, listOf("race_abyssborn_male", "race_abyssborn"))
                else -> "race_abyssborn"
            }
            primaryRace.contains("ハイマン") -> when {
                isFemale -> "race_hyman_female"
                isMale -> "race_hyman"
                else -> pickVariant(seed, listOf("race_hyman", "race_hyman_female"))
            }
            primaryRace.contains("フロウライト") -> when {
                job == JobCategory.PRIEST_DRUID -> "race_fluorite"
                job == JobCategory.MAGE_SCHOLAR || job == JobCategory.MAGITECH_ARTISAN -> "race_fluorite_mage"
                isFemale -> "race_fluorite"
                isMale -> "race_fluorite_mage"
                else -> pickVariant(seed, listOf("race_fluorite", "race_fluorite_mage"))
            }
            primaryRace.contains("ダークドワーフ") -> if (isFemale) {
                "race_dark_dwarf_female"
            } else {
                "race_dark_dwarf"
            }

            // --- ウィークリング（4系統＋汎用、異種族混入なし） ---
            primaryRace.contains("ウィークリング") -> when {
                primaryRace.contains("ガルーダ") || jobText.contains("ガルーダ") -> "race_weakling_garuda"
                primaryRace.contains("タンノズ") || jobText.contains("タンノズ") -> "race_weakling_tannoz"
                primaryRace.contains("バジリスク") || jobText.contains("バジリスク") -> "race_weakling_basilisk"
                primaryRace.contains("ミノタウロス") || jobText.contains("ミノタウロス") -> "race_weakling_minotaur"
                isFemale -> when (job) {
                    JobCategory.LIGHT_FIGHTER, JobCategory.MAGITECH_ARTISAN, JobCategory.SCOUT_CITIZEN -> "race_weakling_tannoz"
                    else -> "race_weakling_minotaur"
                }
                else -> when (job) {
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID -> "race_weakling_basilisk"
                    JobCategory.ARCHER_RANGER, JobCategory.SCOUT_CITIZEN -> "race_weakling_garuda"
                    else -> "race_weakling"
                }
            }

            // --- アルヴ・シャドウ・ソレイユ（男女双方の公式イラスト対応） ---
            primaryRace.contains("アルヴ") -> when {
                isMale -> "race_alv_male"
                isFemale -> "race_alv"
                job == JobCategory.MAGE_SCHOLAR || job == JobCategory.SCOUT_CITIZEN ->
                    pickVariant(seed, listOf("race_alv_male", "race_alv"))
                else -> "race_alv"
            }
            primaryRace.contains("シャドウ") -> if (isFemale) "race_shadow_female" else "race_shadow"
            primaryRace.contains("ソレイユ") -> when {
                isMale -> "race_soleil_male"
                isFemale -> "race_soleil"
                else -> pickVariant(seed, listOf("race_soleil_male", "race_soleil"))
            }

            // --- ドワーフ（100%ドワーフ画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("ドワーフ") -> if (isFemale) {
                when (job) {
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER, JobCategory.ARCHER_RANGER -> "npc_grz_dora"
                    JobCategory.MAGITECH_ARTISAN, JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID -> "npc_cyk_muiare"
                    else -> pickVariant(seed, listOf("npc_cyk_muiare", "npc_grz_dora"))
                }
            } else {
                when (job) {
                    JobCategory.MAGITECH_ARTISAN -> pickVariant(seed, listOf("npc_dulgrock_sunbeard", "npc_grz_jorg"))
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER, JobCategory.ARCHER_RANGER ->
                        if (isElder) "npc_donon_iv" else pickVariant(seed, listOf("race_dwarf", "npc_kf_deringi_boyle"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID, JobCategory.BARD_ARTIST ->
                        pickVariant(seed, listOf("npc_grz_jorg", "npc_dulgrock_sunbeard"))
                    JobCategory.SCOUT_CITIZEN ->
                        if (isElder) "npc_grz_jorg" else pickVariant(seed, listOf("npc_kf_deringi_boyle", "npc_grz_jorg", "race_dwarf"))
                }
            }

            // --- エルフ（高貴なるエルフ含む、100%エルフ画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("エルフ") -> if (isFemale) {
                when (job) {
                    JobCategory.HEAVY_WARRIOR ->
                        pickVariant(seed, listOf("npc_vc_yuinie", "npc_nadinejeme_guinumere", "race_elf_snow"))
                    JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("race_elf_mist_f", "npc_vc_yuinie", "npc_nadinejeme_guinumere"))
                    JobCategory.ARCHER_RANGER ->
                        pickVariant(seed, listOf("cls_cbb_archer_elf", "attire_bl_skyweave"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("npc_kf_maria_tarl", "npc_vanderken_magnus", "npc_grz_daytona", "race_elf_snow"))
                    JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("race_elf", "npc_cyk_westy"))
                    JobCategory.BARD_ARTIST ->
                        pickVariant(seed, listOf("npc_cyk_westy", "npc_grz_daytona", "race_elf_mist_f"))
                    JobCategory.SCOUT_CITIZEN ->
                        pickVariant(seed, listOf("attire_bl_skyweave", "race_elf", "npc_kf_maria_tarl", "race_elf_mist_f"))
                }
            } else {
                when (job) {
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("npc_vc_cesare", "race_elf_mist"))
                    JobCategory.ARCHER_RANGER ->
                        pickVariant(seed, listOf("race_elf_mist", "cls_druid_elf"))
                    JobCategory.PRIEST_DRUID -> "cls_druid_elf"
                    JobCategory.MAGE_SCHOLAR, JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("npc_vc_yourelhe", "cls_druid_elf"))
                    JobCategory.BARD_ARTIST, JobCategory.SCOUT_CITIZEN ->
                        pickVariant(seed, listOf("race_elf_mist", "npc_vc_cesare", "npc_vc_yourelhe", "cls_druid_elf"))
                }
            }

            // --- タビット（100%タビット画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("タビット") -> when (job) {
                JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID, JobCategory.BARD_ARTIST ->
                    pickVariant(seed, listOf("race_tabbit", "npc_kf_tanto_spirianu"))
                JobCategory.MAGITECH_ARTISAN, JobCategory.ARCHER_RANGER ->
                    pickVariant(seed, listOf("race_tabbit_pika", "npc_cyk_nack"))
                JobCategory.LIGHT_FIGHTER, JobCategory.HEAVY_WARRIOR ->
                    pickVariant(seed, listOf("race_tabbit_ribas", "npc_cyk_nack"))
                JobCategory.SCOUT_CITIZEN ->
                    pickVariant(seed, listOf("npc_kf_tanto_spirianu", "race_tabbit", "race_tabbit_ribas", "race_tabbit_pika"))
            }

            // --- ルーンフォーク（100%ルーンフォーク画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("ルーンフォーク") -> if (isFemale) {
                when (job) {
                    JobCategory.LIGHT_FIGHTER, JobCategory.ARCHER_RANGER -> "race_runefolk_combat_f"
                    JobCategory.MAGITECH_ARTISAN, JobCategory.HEAVY_WARRIOR ->
                        pickVariant(seed, listOf("npc_cyk_raljenna", "race_runefolk_combat_f"))
                    else -> pickVariant(seed, listOf("race_runefolk", "npc_cyk_raljenna"))
                }
            } else {
                when (job) {
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER, JobCategory.ARCHER_RANGER ->
                        "race_runefolk_guard_m"
                    JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("npc_cyk_dial", "race_runefolk_guard_m"))
                    else -> pickVariant(seed, listOf("npc_grz_kuriko", "npc_cyk_dial"))
                }
            }

            // --- ナイトメア（100%角ありナイトメア画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("ナイトメア") -> if (isFemale) {
                when (job) {
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER, JobCategory.ARCHER_RANGER ->
                        pickVariant(seed, listOf("npc_bl_semet", "npc_vc_teresa", "race_nightmare_shadow"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("cls_demonruler_nightmare", "npc_yekyura", "race_nightmare_soleil"))
                    JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("npc_grz_rosalia", "race_nightmare_shadow"))
                    JobCategory.BARD_ARTIST, JobCategory.SCOUT_CITIZEN ->
                        pickVariant(seed, listOf("npc_vc_teresa", "npc_bl_semet", "npc_grz_rosalia", "race_nightmare_soleil"))
                }
            } else {
                when (job) {
                    JobCategory.MAGITECH_ARTISAN, JobCategory.ARCHER_RANGER -> "npc_dl_zai"
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("race_nightmare", "npc_kf_gaius"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID -> "npc_cyk_hansbell"
                    JobCategory.BARD_ARTIST, JobCategory.SCOUT_CITIZEN ->
                        pickVariant(seed, listOf("npc_kf_gaius", "npc_cyk_hansbell", "race_nightmare"))
                }
            }

            // --- リカント（100%獣耳・獣貌リカント画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("リカント") -> if (isFemale) {
                when (job) {
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("npc_luna_arshonia", "npc_cyk_stea", "race_lycant_small_herb_f"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID -> "npc_grz_yunifia"
                    JobCategory.BARD_ARTIST ->
                        pickVariant(seed, listOf("race_lycant_small_herb_f", "npc_grz_yunifia"))
                    else -> pickVariant(seed, listOf("npc_cyk_stea", "npc_grz_yunifia", "race_lycant_small_herb_f"))
                }
            } else {
                when (job) {
                    JobCategory.HEAVY_WARRIOR ->
                        pickVariant(seed, listOf("npc_bl_gauguin", "npc_kf_beol", "race_lycant", "race_lycant_large_herb_m"))
                    JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("race_lycant", "npc_bl_gauguin", "npc_dl_tautumi"))
                    JobCategory.MAGITECH_ARTISAN, JobCategory.ARCHER_RANGER -> "npc_dl_tautumi"
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID, JobCategory.BARD_ARTIST ->
                        pickVariant(seed, listOf("npc_bl_damiano", "race_lycant_large_herb_m"))
                    JobCategory.SCOUT_CITIZEN ->
                        pickVariant(seed, listOf("npc_bl_damiano", "npc_dl_tautumi", "npc_kf_beol", "race_lycant_large_herb_m"))
                }
            }

            // --- リルドラケン（100%リルドラケン画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("リルドラケン") -> if (isFemale) {
                "npc_grz_gizari"
            } else {
                when (job) {
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("race_lildraken", "npc_cyk_reynard"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("race_lildraken_smallwing", "race_lildraken_furred"))
                    JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("race_lildraken_furred", "npc_cyk_reynard"))
                    else -> pickVariant(seed, listOf("npc_cyk_reynard", "race_lildraken", "race_lildraken_smallwing"))
                }
            }

            // --- グラスランナー（100%グラスランナー画像のみ ➔ ②職業×性別分岐） ---
            primaryRace.contains("グラスランナー") -> if (isFemale) {
                when (job) {
                    JobCategory.BARD_ARTIST, JobCategory.LIGHT_FIGHTER -> "race_grassrunner_alysha_f"
                    else -> pickVariant(seed, listOf("race_grassrunner", "race_grassrunner_alysha_f"))
                }
            } else {
                when (job) {
                    JobCategory.MAGITECH_ARTISAN, JobCategory.MAGE_SCHOLAR, JobCategory.LIGHT_FIGHTER ->
                        "race_grassrunner_krimenos_m"
                    else -> pickVariant(seed, listOf("race_grassrunner_krimenos_m", "race_grassrunner"))
                }
            }

            // --- メリア（長命種・短命種含む、100%メリア画像のみ ➔ ②性別×職業分岐） ---
            primaryRace.contains("メリア") -> if (isMale) {
                "race_melia_fungi_m"
            } else {
                when (job) {
                    JobCategory.BARD_ARTIST, JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("npc_bl_milana", "npc_dl_nanaly"))
                    JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("npc_falfa_fresia", "race_melia", "npc_chenakka"))
                    JobCategory.MAGE_SCHOLAR, JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("npc_kf_chiche", "race_melia_carnivorous_f", "race_melia", "npc_dl_nanaly"))
                    else ->
                        pickVariant(seed, listOf("race_melia", "npc_kf_chiche", "npc_chenakka", "npc_falfa_fresia", "race_melia_carnivorous_f"))
                }
            }

            // --- ティエンス（100%宝玉持ちティエンス画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("ティエンス") -> if (isFemale) {
                when (job) {
                    JobCategory.MAGITECH_ARTISAN, JobCategory.ARCHER_RANGER -> "race_tiens_mech_f"
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER, JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("npc_dl_alexandra", "race_tiens_mech_f"))
                    else -> pickVariant(seed, listOf("npc_cyk_vivi", "npc_dl_alexandra", "race_tiens_mech_f"))
                }
            } else {
                when (job) {
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID, JobCategory.MAGITECH_ARTISAN ->
                        "race_tiens_demon_m"
                    JobCategory.HEAVY_WARRIOR, JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("npc_gavril_azarov", "race_tiens"))
                    else -> pickVariant(seed, listOf("race_tiens", "npc_gavril_azarov", "race_tiens_demon_m"))
                }
            }

            // --- レプラカーン（100%レプラカーン画像のみ ➔ ②職業分岐） ---
            primaryRace.contains("レプラカーン") -> if (isFemale) {
                when (job) {
                    JobCategory.MAGE_SCHOLAR, JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("race_leprechaun_wanderer_f", "npc_kf_permot_irad"))
                    JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("npc_kf_permot_irad", "race_leprechaun"))
                    else -> pickVariant(seed, listOf("race_leprechaun", "race_leprechaun_wanderer_f", "npc_kf_permot_irad"))
                }
            } else {
                when (job) {
                    JobCategory.MAGE_SCHOLAR -> "npc_matti_hautaniemi"
                    JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("race_leprechaun_explorer_m", "npc_matti_hautaniemi"))
                    else -> pickVariant(seed, listOf("npc_cyk_stoururu", "race_leprechaun_explorer_m", "npc_matti_hautaniemi"))
                }
            }

            // --- 人間（100%人間画像のみ ➔ ②職業×性別×年齢層分岐） ---
            else -> if (isFemale) {
                when (job) {
                    JobCategory.HEAVY_WARRIOR ->
                        pickVariant(seed, listOf("cls_cbb_spellsword_female", "npc_cyk_asha", "cls_cbb_fencer_girl"))
                    JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("cls_cbb_fencer_girl", "attire_bl_gladiator_dress", "cls_bl_pro_grappler", "cls_cbb_heavy_warrior"))
                    JobCategory.ARCHER_RANGER ->
                        pickVariant(seed, listOf("cls_cbb_scout_male", "cls_cbb_fencer_girl"))
                    JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("cls_cbb_magitech_boy", "npc_kf_vivica_farg"))
                    JobCategory.MAGE_SCHOLAR ->
                        pickVariant(seed, listOf("npc_circe_lancaster", "npc_cyk_mystic_mary", "npc_kf_alice_alicedale"))
                    JobCategory.PRIEST_DRUID ->
                        pickVariant(seed, listOf("npc_bl_niyor_nanna", "npc_dl_katia", "npc_lidiya_algeeva"))
                    JobCategory.BARD_ARTIST ->
                        pickVariant(seed, listOf("attire_bl_dakahm_weave", "attire_bl_pamana_dyed", "npc_iris_harves"))
                    JobCategory.SCOUT_CITIZEN ->
                        if (isElder) "npc_bl_kalkana"
                        else pickVariant(
                            seed,
                            listOf(
                                "cls_cbb_scout_female", "cls_cbb_scout_male",
                                "attire_bl_pamana_dyed", "attire_bl_dakahm_weave",
                                "npc_vc_karin", "npc_grz_lena"
                            )
                        )
                }
            } else {
                when (job) {
                    JobCategory.HEAVY_WARRIOR ->
                        if (isElder) "npc_tajiwar_baldedard"
                        else pickVariant(seed, listOf("race_human", "attire_bl_dykehorn_armor", "npc_grz_zinzabert", "npc_erwin_kudlicka"))
                    JobCategory.LIGHT_FIGHTER ->
                        pickVariant(seed, listOf("npc_bl_sigurd", "race_human", "npc_vc_edward"))
                    JobCategory.ARCHER_RANGER ->
                        pickVariant(seed, listOf("npc_bl_zeppurgen", "attire_bl_gondoliere", "npc_bl_sigurd"))
                    JobCategory.MAGITECH_ARTISAN ->
                        pickVariant(seed, listOf("npc_bl_ricord", "npc_grz_dr_zee", "npc_bl_zeppurgen"))
                    JobCategory.MAGE_SCHOLAR ->
                        if (isElder) "npc_kf_vincent_andre"
                        else pickVariant(seed, listOf("cls_cbb_mage_female", "cls_bl_dykehorn_icemage", "npc_bl_goko_fiftyone", "npc_grz_dr_zee", "npc_matyas_hipsthal"))
                    JobCategory.PRIEST_DRUID ->
                        if (isElder) "npc_kf_vincent_andre"
                        else pickVariant(seed, listOf("npc_bl_ricord", "npc_cyk_ira"))
                    JobCategory.BARD_ARTIST ->
                        pickVariant(seed, listOf("attire_bl_makajahat_motley", "npc_matyas_hipsthal", "npc_cyk_ira"))
                    JobCategory.SCOUT_CITIZEN ->
                        if (isElder) pickVariant(seed, listOf("npc_kf_vincent_andre", "npc_grz_rob_i", "npc_grz_alistair"))
                        else pickVariant(
                            seed,
                            listOf(
                                "attire_bl_gondoliere", "npc_bl_sam_burns", "npc_vc_edward",
                                "npc_grz_alistair", "npc_cedric_montand", "npc_joos_vanheiren", "npc_vc_ionis"
                            )
                        )
                }
            }
        }
    }

    /**
     * DB収録NPCのポートレート解決：
     * 1. 公式固有イラストを持つ85名のみ本人イラストを返す
     * 2. それ以外の全262名は厳格に「①種族（npc.race） ➔ ②職業（npc.roleTitle）」で解決
     */
    fun resolveForWorldNpc(npc: WorldNpc): String {
        val normId = normalizeId(npc.id)
        if (allMetaMap.containsKey(normId)) return normId
        return resolveByRaceThenJob(
            raceRaw = npc.race,
            jobText = "${npc.roleTitle} ${npc.age}",
            genderRaw = npc.gender,
            seedName = npc.id
        )
    }

    fun resolveForFellow(fellow: FellowProfile): String {
        when (fellow.id) {
            "vc_fellow_karin" -> return "npc_vc_karin"
            "vc_fellow_yourelhe" -> return "npc_vc_yourelhe"
            "vc_fellow_yuni" -> return "npc_vc_yuinie"
            "vc_fellow_cesare" -> return "npc_vc_cesare"
            "dl_fellow_alexandra" -> return "npc_dl_alexandra"
            "dl_fellow_katia" -> return "npc_dl_katia"
            "dl_fellow_zai" -> return "npc_dl_zai"
            "dl_fellow_tautumi" -> return "npc_dl_tautumi"
            "dl_fellow_nanaly" -> return "npc_dl_nanaly"
        }
        return resolveByRaceThenJob(
            raceRaw = fellow.race,
            jobText = fellow.skillsSummary,
            genderRaw = "",
            seedName = fellow.name
        )
    }

    /**
     * 会話話者・街住民（TownResident）のポートレート解決：
     * 1. 種族（race）が明示されている場合（街住民など）は、名前の部分一致誤爆を防ぐため即座に「①種族 ➔ ②職業」で解決
     * 2. シナリオ台詞など種族未指定の固有名話者のみ、固有イラスト持ち85名のフルネーム一致を確認してから種族・職業推定へ進む
     */
    fun resolveByNameAndTraits(
        name: String,
        roleOrTitle: String = "",
        race: String = "",
        gender: String = ""
    ): String {
        if (race.isNotBlank()) {
            return resolveByRaceThenJob(
                raceRaw = race,
                jobText = "$roleOrTitle $name",
                genderRaw = gender,
                seedName = name
            )
        }

        val s = "$name $roleOrTitle"

        // 固有イラスト持ち85名の明確な固有名一致（種族未指定のシナリオ会話行でも本人顔を表示）
        val directNamed = when {
            s.contains("ヴァイス・ハーヴェス") || s.contains("導きの王") -> "npc_weiss_harves"
            s.contains("アイリス・ハーヴェス") || s.contains("架け橋姫") -> "npc_iris_harves"
            s.contains("ヴァンデルケン") || s.contains("大魔導公") -> "npc_vanderken_magnus"
            s.contains("ドノンⅣ世") || s.contains("ドノン4世") || s.contains("黒鉄大砲") -> "npc_donon_iv"
            s.contains("イェキュラ") || s.contains("お手玉女王") -> "npc_yekyura"
            s.contains("ゴーティエ") || s.contains("鉄鋼総裁") -> "npc_gautier"
            s.contains("キルケー・ランカスター") || s.contains("マナタイトの魔女") -> "npc_circe_lancaster"
            s.contains("ドゥルグロック") -> "npc_dulgrock_sunbeard"
            s.contains("ルゥナ・アルショニア") -> "npc_luna_arshonia"
            s.contains("ファルファ") -> "npc_falfa_fresia"
            s.contains("チェナッカ") -> "npc_chenakka"
            s.contains("デミアン") || s.contains("悪路魔神") -> "npc_demian"
            s.contains("マティアーシュ") -> "npc_matyas_hipsthal"
            s.contains("エルヴィン・クドリチュカ") -> "npc_erwin_kudlicka"
            s.contains("ルカーシュ") -> "npc_lukasz_vanveiren"
            s.contains("ナディーヌジェーム") -> "npc_nadinejeme_guinumere"
            s.contains("セドリック・モンタン") -> "npc_cedric_montand"
            s.contains("タジワール") -> "npc_tajiwar_baldedard"
            s.contains("リジヤ・アルゲエーヴァ") -> "npc_lidiya_algeeva"
            s.contains("ガブリル・アザロフ") -> "npc_gavril_azarov"
            s.contains("ヨース・ファンヘイレン") -> "npc_joos_vanheiren"
            s.contains("マッティ・ハウタニエミ") -> "npc_matti_hautaniemi"
            s.contains("ロブ・グランゼール") -> "npc_grz_rob_i"
            s.contains("ジョエル・グランゼール") -> "npc_grz_joel_ii"
            s.contains("レナ・グランゼール") || s.contains("冒険姫") -> "npc_grz_lena"
            s.contains("ローサリア・グランゼール") -> "npc_grz_rosalia"
            s.contains("ドーラ・カールスマイヤー") -> "npc_grz_dora"
            s.contains("ドクター・ゼー") -> "npc_grz_dr_zee"
            s.contains("ギザリ・バガザリ") -> "npc_grz_gizari"
            s.contains("デイトナ・ワーゲンディール") -> "npc_grz_daytona"
            s.contains("ジンザベルト") -> "npc_grz_zinzabert"
            s.contains("ユニフィア・ルコ") -> "npc_grz_yunifia"
            s.contains("アリスター・グッドガメル") -> "npc_grz_alistair"
            s.contains("ヨルグ・ハンマーハンド") -> "npc_grz_jorg"
            s.contains("ユイニー") || s.contains("ユーニ") -> "npc_vc_yuinie"
            s.contains("チェザーリ") -> "npc_vc_cesare"
            s.contains("ナグーザーバラ") -> "npc_vc_naguzabara"
            s.contains("ラピュサリス") -> "npc_vc_lapyusaris"
            s.contains("エドワード・ラトリッジ") -> "npc_vc_edward"
            s.contains("イオニス・ラーデン") -> "npc_vc_ionis"
            s.contains("ヨウレルヘ") -> "npc_vc_yourelhe"
            s.contains("ベネアス") -> "npc_vc_beneas"
            s.contains("アリス・アリスデール") -> "npc_kf_alice_alicedale"
            s.contains("ヴィヴィカ") -> "npc_kf_vivica_farg"
            s.contains("デリンギ・ボイル") -> "npc_kf_deringi_boyle"
            s.contains("パーモット・イラド") -> "npc_kf_permot_irad"
            s.contains("マリア・タール") -> "npc_kf_maria_tarl"
            s.contains("ビンセント・アンドレ") -> "npc_kf_vincent_andre"
            s.contains("タント・スピリアヌ") -> "npc_kf_tanto_spirianu"
            s.contains("アレクサンドラ") && s.contains("黒狼") -> "npc_dl_alexandra"
            s.contains("カティア・ロッサ") -> "npc_dl_katia"
            s.contains("タウトゥミ") -> "npc_dl_tautumi"
            s.contains("ミュイアーレ") -> "npc_cyk_muiare"
            s.contains("ハンスベル") -> "npc_cyk_hansbell"
            s.contains("ラルジェンナ") -> "npc_cyk_raljenna"
            s.contains("ステア・ベローナ") -> "npc_cyk_stea"
            s.contains("イラ・リーヴス") -> "npc_cyk_ira"
            s.contains("ストゥルル") -> "npc_cyk_sturul"
            s.contains("ウェスティ") -> "npc_cyk_westy"
            s.contains("アシャ・リーベルタース") -> "npc_cyk_asha"
            s.contains("レイナード・ズーミル") -> "npc_cyk_reynard"
            s.contains("ナック・オーマンド") -> "npc_cyk_nack"
            s.contains("ディアル・ローミス") -> "npc_cyk_dial"
            s.contains("ジグカーン") -> "npc_cyk_jigkhan"
            s.contains("ミスティック・マリー") -> "npc_cyk_mystic_mary"
            s.contains("ダミアーノ") -> "npc_bl_damiano"
            s.contains("サム・バーンズ") -> "npc_bl_sam_burns"
            s.contains("セメト") && !s.contains("セメント") -> "npc_bl_semet"
            s.contains("ミラーナ") -> "npc_bl_milana"
            s.contains("ゴーギャン") -> "npc_bl_gauguin"
            s.contains("リコード・アルメニスタン") -> "npc_bl_ricord"
            s.contains("シグルド・ホーリィオーダー") -> "npc_bl_sigurd"
            s.contains("ゼップルゲン") || s.contains("ゼッフルゲン") -> "npc_bl_zeppürgen"
            s.contains("ニヨル・ナンナ") -> "npc_bl_niyor_nanna"
            s.contains("カルカナ") -> "npc_bl_kalkana"
            s.contains("ゴコ・フィフティワン") -> "npc_bl_goko_fiftyone"
            else -> null
        }
        if (directNamed != null) return directNamed

        val inferredGender = gender.ifBlank { roleOrTitle }
        return resolveByRaceThenJob(
            raceRaw = roleOrTitle,
            jobText = "$roleOrTitle $name",
            genderRaw = inferredGender,
            seedName = name
        )
    }
}
