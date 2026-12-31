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

/**
 * 公式ルールブック・サプリメント画像から作成した現代的 128×128 キャラクター＆NPCアイコンカタログ
 *
 * 【容量を抑える4段階の最適化設計】
 * 1. 高効率Lossy WebP圧縮（128×128・1枚平均 約2.6KB、PNG比で約92%容量削減）
 * 2. 単一バイナリパック（assets/modern_icons_128.pak）化により、個別ファイルヘッダ・ZIPアライメントオーバーヘッドを完全排除
 * 3. 共通マスターイラスト共有＋実行時ColorMatrixトーン変化（追加ディスク容量0バイトで各NPCの雰囲気・陣営カラーを個別表現）
 * 4. オンデマンド遅延デコード＋RGB_565（1枚32KB・ARGB_8888比メモリ半減）＋上限付きLruCache管理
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
    private val webpSlices = HashMap<String, ByteArray>(96)

    // 128×128 RGB_565 = 32KB/枚。最大64枚（約2MB上限）の省メモリLruCache
    private val decodedCache = object : LruCache<String, Bitmap>(64) {}

    // PC・騎獣・ゴーレム・魔物用の公式PDF切り出しマスターアイコン一覧（全28種）
    val CORE_UNIT_ICONS: List<NpcPortraitMeta> = listOf(
        NpcPortraitMeta("pc_knight", "剣士・重装ファイター", "pc_knight"),
        NpcPortraitMeta("pc_fencer", "軽戦士・フェンサー", "pc_fencer"),
        NpcPortraitMeta("pc_grappler", "拳闘士・グラップラー", "pc_grappler"),
        NpcPortraitMeta("pc_archer", "弓手・シューター／レンジャー", "pc_archer"),
        NpcPortraitMeta("pc_gunner", "魔動機師・マギテックガンナー", "pc_gunner"),
        NpcPortraitMeta("pc_mage", "魔術師・ソーサラー／コンジャラー", "pc_mage"),
        NpcPortraitMeta("pc_priest", "神官・プリースト", "pc_priest"),
        NpcPortraitMeta("pc_fairy", "妖精使い・ドルイド", "pc_fairy"),
        NpcPortraitMeta("pc_scout", "斥候・スカウト／盗賊", "pc_scout"),
        NpcPortraitMeta("pc_bard", "吟遊詩人・バード", "pc_bard"),
        NpcPortraitMeta("pc_warleader", "軍師・ウォーリーダー", "pc_warleader"),
        NpcPortraitMeta("pc_elf", "エルフの冒険者", "pc_elf"),
        NpcPortraitMeta("pc_dwarf", "ドワーフの重戦士", "pc_dwarf"),
        NpcPortraitMeta("pc_tabbit", "タビットの魔導学者", "pc_tabbit"),
        NpcPortraitMeta("pc_runefolk", "ルーンフォーク", "pc_runefolk"),
        NpcPortraitMeta("pc_lildraken", "リルドラケン（竜人戦士）", "pc_lildraken"),
        NpcPortraitMeta("pc_nightmare", "ナイトメア（異貌の冒険者）", "pc_nightmare"),

        NpcPortraitMeta("comp_mount", "契約騎獣・ウォーホース", "comp_mount"),
        NpcPortraitMeta("comp_golem", "使役ゴーレム", "comp_golem"),
        NpcPortraitMeta("comp_fellow", "同行フェロー", "comp_fellow"),

        NpcPortraitMeta("mon_barbaros", "蛮族（ゴブリン・ボルグ・オーガ）", "mon_barbaros"),
        NpcPortraitMeta("mon_dragon", "ドラゴン・上位幻獣", "mon_dragon"),
        NpcPortraitMeta("mon_undead", "アンデッド（亡霊・不死者）", "mon_undead"),
        NpcPortraitMeta("mon_demon", "魔神（アビスデーモン）", "mon_demon"),
        NpcPortraitMeta("mon_magitech", "魔動機（魔動兵器・砲台）", "mon_magitech"),
        NpcPortraitMeta("mon_construct", "魔法生物（ゴーレム・彫像）", "mon_construct"),
        NpcPortraitMeta("mon_beast", "動物・幻獣・魔獣", "mon_beast"),
        NpcPortraitMeta("mon_boss", "強敵ボス・指揮官", "mon_boss")
    )

    // 全NPC・フェロー・シナリオ固有人物カタログ（全103名）
    val NPC_PORTRAIT_META: List<NpcPortraitMeta> = listOf(
        // ==================== A. ルルブII・III 公式イラスト枠から直接切り出した有名人22名 ====================
        NpcPortraitMeta("npc_weiss_harves", "“導きの王”ヴァイス・ハーヴェス", "npc_weiss_harves"),
        NpcPortraitMeta("npc_iris_harves", "“架け橋姫”アイリス・ハーヴェス", "npc_iris_harves"),
        NpcPortraitMeta("npc_vanderken_magnus", "“大魔導公”ヴァンデルケン", "npc_vanderken_magnus"),
        NpcPortraitMeta("npc_donon_iv", "“黒鉄大砲”ドノンⅣ世", "npc_donon_iv"),
        NpcPortraitMeta("npc_yekyura", "“お手玉女王”イェキュラ", "npc_yekyura"),
        NpcPortraitMeta("npc_gautier", "“鉄鋼総裁”ゴーティエ", "npc_gautier"),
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

        // ==================== B. ルルブ本文収録有名人13名（公式種族・情景イラスト＋専用トーン） ====================
        NpcPortraitMeta("npc_lennard_highrizer", "“鞘の王”レナード・ハイライザ", "art_noble_knight", "silver"),
        NpcPortraitMeta("npc_dark_dwarf_smith", "“黒炎の秘鍛冶”ダークドワーフ", "art_dwarf_smith", "crimson"),
        NpcPortraitMeta("npc_ameed_tuban", "“馬に乗れぬ”アミード・トゥバン", "art_merchant_master", "warm"),
        NpcPortraitMeta("npc_albrecht_ashenshield", "“灰の盾”アルブレクト", "art_dwarf_paladin", "silver"),
        NpcPortraitMeta("npc_miniel", "“白磁の塔の女主人”ミィニィエル", "art_eria_noble_elf", "cool"),
        NpcPortraitMeta("npc_vii_gared", "“冠雪の牙”ヴィイ・ギャレド", "art_beast_lycant", "cool"),
        NpcPortraitMeta("npc_garnet", "“車窓描く”ガーネット", "art_tavern_dragon", "warm"),
        NpcPortraitMeta("npc_pat_pot_deroy", "“軽んじられる天才”パット・ポット", "art_grass_hat", "emerald"),
        NpcPortraitMeta("npc_heisbert_slingel", "“冷徹なる探究者”ヘイスベルト", "art_scholar_elf", "cool"),
        NpcPortraitMeta("npc_zegan", "“魔王”ゼガン", "mon_boss", "violet"),
        NpcPortraitMeta("npc_hadolka_gadgaris", "“鉄血のギルド長”ハドルカ", "pc_dwarf", "silver"),
        NpcPortraitMeta("npc_wanagiska", "“夜の目の狼”ワナギスカ", "art_beast_lycant", "none"),
        NpcPortraitMeta("npc_gyorn_drexler", "“竜提督”ギョルン・ドレクスラ", "art_dragon_admiral", "cool"),

        // ==================== C. ヴァイスシティ全20名＋公式フェロー5名 ====================
        NpcPortraitMeta("npc_vc_yuinie", "“深雪の”ユイニー（ユーニ）", "art_eria_noble_elf", "none"),
        NpcPortraitMeta("npc_vc_cesare", "“千年の”チェザーリ", "art_scholar_elf", "violet"),
        NpcPortraitMeta("npc_vc_teresa", "“傷痕の”テレサ", "art_flame_fencer", "crimson"),
        NpcPortraitMeta("npc_vc_naguzabara", "“紅霧の”ナグーザーバラ", "art_drake_lord", "crimson"),
        NpcPortraitMeta("npc_vc_lapyusaris", "モルガナンシン公爵ラピュサリス", "art_noble_boy", "cool"),
        NpcPortraitMeta("npc_vc_karin", "カリン", "art_hime_fighter", "warm"),
        NpcPortraitMeta("npc_vc_edward", "執事エドワード・ラトリッジ", "art_tiens_rider", "silver"),
        NpcPortraitMeta("npc_vc_mary", "侍女メアリー", "pc_runefolk", "warm"),
        NpcPortraitMeta("npc_vc_ionis", "“聖銀の盟主”イオニス", "art_noble_knight", "cool"),
        NpcPortraitMeta("npc_vc_uld", "“監守長”ウルド", "pc_tabbit", "silver"),
        NpcPortraitMeta("npc_vc_tiera", "“元雷帝”ティエラ・クヴァシル", "art_glamour_lady", "warm"),
        NpcPortraitMeta("npc_vc_yourelhe", "“奈落憑き”ヨウレルヘ", "art_guild_elf", "cool"),
        NpcPortraitMeta("npc_vc_raychen", "“夜明けの魔女”レイチェン", "pc_mage", "emerald"),
        NpcPortraitMeta("npc_vc_corty", "毒舌メイド・コーティ", "pc_runefolk", "cool"),
        NpcPortraitMeta("npc_vc_claude", "孤児リーダー・クロード", "art_young_boy", "warm"),
        NpcPortraitMeta("npc_vc_totony", "酒場店主トトニー", "art_merchant_master", "none"),
        NpcPortraitMeta("npc_vc_matthew", "“大船長”マシュー・オーグリッド", "npc_tajiwar_baldedard", "cool"),
        NpcPortraitMeta("npc_vc_queria", "“黒の大盾”クエリア副団長", "art_paladin_lady", "cool"),
        NpcPortraitMeta("npc_vc_beneas", "“死体収集家”ベネアス", "npc_lukasz_vanveiren", "violet"),
        NpcPortraitMeta("npc_vc_walter", "“麻薬王”ワルター", "art_kobold_boss", "violet"),
        NpcPortraitMeta("vc_fellow_task", "守護剣士タスク", "art_hero_swordsman", "none"),
        NpcPortraitMeta("vc_fellow_nail", "ライフォス神官ネイル", "art_cheerful_girl", "warm"),
        NpcPortraitMeta("vc_fellow_riane", "ミルタバル高司祭リアーネ", "pc_priest", "warm"),
        NpcPortraitMeta("npc_vc_ben_grappler", "剛拳ルーンフォーク・ベン", "art_grappler_lv10", "silver"),
        // ==================== v6: サイレックオード・ユーシズ・グリフォンロード主要NPC ====================
        NpcPortraitMeta("npc_cyk_gilles", "“押さば動く”ジルス・ゴベリアリ伯爵", "art_noble_knight", "warm"),
        NpcPortraitMeta("npc_cyk_christa", "“ふわふわ監察官”クリスタ・トウエラ", "art_guild_elf", "cool"),
        NpcPortraitMeta("npc_cyk_gnogg", "“飛べる酒樽”グノッグ・ケースン", "pc_dwarf", "warm"),
        NpcPortraitMeta("npc_cyk_muiare", "“決めさせる女”ミュイアーレ議長", "art_dwarf_paladin", "silver"),
        NpcPortraitMeta("npc_cyk_hansbell", "“心臓にして頭脳”ハンスベル支部長", "pc_nightmare", "cool"),
        NpcPortraitMeta("npc_cyk_westy", "“星姫”ウェスティ・フェムカーザ", "art_eria_noble_elf", "silver"),
        NpcPortraitMeta("npc_cyk_reynard", "“空遊人”レイナード・ズーミル", "pc_lildraken", "emerald"),
        NpcPortraitMeta("npc_cyk_vivi", "“雛姫”ヴィヴィ", "art_cheerful_girl", "warm"),
        NpcPortraitMeta("npc_cyk_drac", "“銀狼の後継者”ドラックⅢ世", "art_beast_lycant", "silver"),
        NpcPortraitMeta("npc_cyk_jigkhan", "“羽公”ジグカーン", "mon_boss", "warm"),
        NpcPortraitMeta("npc_cyk_mystic_mary", "“霧の可愛子”ミスティック・マリー", "art_hime_fighter", "violet"),
        NpcPortraitMeta("npc_cyk_nelgo", "“魔術私塾の師”ネルゴ・アランゾ", "pc_mage", "warm"),
        NpcPortraitMeta("npc_cyk_baris", "“赤毛の見習い”バリス・ノス", "art_female_dwarf", "crimson"),
        NpcPortraitMeta("npc_cyk_garock", "“第137支道の万屋”ガロック・ロア", "art_merchant_master", "warm"),
        NpcPortraitMeta("npc_cyk_mutul", "“黒髭の背負い男”ムトゥル", "pc_dwarf", "violet"),
        NpcPortraitMeta("npc_cyk_navari", "“千首落とし”ナーバリ", "art_melia_lv10", "silver"),
        NpcPortraitMeta("npc_cyk_karl_decken", "〈朝の静寂荘〉カール・デッケン", "npc_cedric_montand", "cool"),
        NpcPortraitMeta("npc_cyk_sheila_decken", "“白銀の少女”シェイラ・デッケン", "art_cheerful_girl", "cool"),
        NpcPortraitMeta("npc_cyk_rovico", "“氷像の彫刻家”ロヴィコ", "art_scholar_elf", "silver"),
        NpcPortraitMeta("npc_cyk_cody", "見習い迷宮案内人コディ", "art_beast_lycant", "emerald"),
        NpcPortraitMeta("npc_cyk_thompson", "研究所助手トンプソン", "art_young_boy", "cool"),
        NpcPortraitMeta("npc_cyk_roger", "空遊ギルドのロジャー", "art_hero_swordsman", "cool"),
        NpcPortraitMeta("npc_cyk_galata", "“知識の剣”見習いガラータ", "art_noble_boy", "warm"),
        NpcPortraitMeta("npc_cyk_zahn", "操霊の権威ザーン・プレグナー", "art_tiens_rider", "violet"),
        NpcPortraitMeta("npc_cyk_rushau", "公認ガイド・ルシャウ", "art_fox_lycant_girl", "cool"),
        NpcPortraitMeta("npc_cyk_taffy", "相棒魔術師タフィ", "pc_tabbit", "emerald"),
        NpcPortraitMeta("npc_ysz_magisweeper_desk", "〈マギスイーパー〉学園依頼窓口", "pc_mage", "violet"),
        NpcPortraitMeta("npc_gr_mauer", "さらわれた妹マウアー", "art_cheerful_girl", "none"),
        NpcPortraitMeta("npc_gr_nio", "宿敵の吸血鬼ニオ", "art_scholar_elf", "crimson"),
        NpcPortraitMeta("npc_gr_yushif", "黄金呪刻師ユシフ", "art_dwarf_smith", "warm"),
        NpcPortraitMeta("npc_gr_ulrisa", "テケルロコ神徒ウルリサ", "art_paladin_lady", "warm"),
        NpcPortraitMeta("npc_gr_sauril", "真語術徒サウリル", "pc_mage", "warm"),
        NpcPortraitMeta("npc_gr_meze_ksenaui", "筆頭長老メゼー・クセナウイ", "art_beast_lycant", "warm"),
        NpcPortraitMeta("npc_gr_shivanika", "戦闘メイド・シヴァニカ", "pc_runefolk", "silver"),
        NpcPortraitMeta("npc_gr_kadea", "探求青年カデア・オーマ", "art_hero_swordsman", "warm"),
        NpcPortraitMeta("npc_gr_yazan", "熟練戦士ヤザン", "pc_elf", "cool"),
        NpcPortraitMeta("npc_gr_fadiya", "呪刻弟子ファディヤ", "pc_elf", "warm"),
        NpcPortraitMeta("npc_gr_arnab", "少年魔術師アルナブ", "pc_tabbit", "violet"),
        NpcPortraitMeta("npc_gr_yamiademia", "“三彩の魔女”ヤミアデミア", "art_glamour_lady", "crimson"),
        NpcPortraitMeta("vc_fellow_alicia", "麗剣エルフ・アリシア", "art_melia_lv10", "crimson"),

        // ==================== D. 冒険の国グランゼール全38名 ====================
        NpcPortraitMeta("npc_grz_joel_ii", "“やり手王”ジョエルⅡ世", "npc_weiss_harves", "cool"),
        NpcPortraitMeta("npc_grz_lena", "“冒険姫”レナ・グランゼール", "art_cheerful_girl", "emerald"),
        NpcPortraitMeta("npc_grz_rosalia", "“見守り手”ローサリア", "art_paladin_lady", "none"),
        NpcPortraitMeta("npc_grz_hopt", "“裁きの耳”ホプト・ブレッセン", "pc_tabbit", "cool"),
        NpcPortraitMeta("npc_grz_zawar", "“迷宮鑑定人”ザワー", "art_dwarf_smith", "violet"),
        NpcPortraitMeta("npc_grz_graf", "“心配性”グラーフ・ボーン", "art_beast_lycant", "warm"),
        NpcPortraitMeta("npc_grz_shawn", "“アウトソーシング”ショーン隊長", "art_veteran_captain", "none"),
        NpcPortraitMeta("npc_grz_thomas", "衛士トーマス・ネイサン", "pc_knight", "silver"),
        NpcPortraitMeta("npc_grz_eunos", "“太陽の微笑み”ユーノス", "npc_joos_vanheiren", "warm"),
        NpcPortraitMeta("npc_grz_anna", "“地上の道しるべ”アンナ", "npc_nadinejeme_guinumere", "cool"),
        NpcPortraitMeta("npc_grz_yara", "“女神のごとき”ヤーラ", "art_eria_noble_elf", "warm"),
        NpcPortraitMeta("npc_grz_jacqueline", "受付嬢ジャクリーン", "art_cheerful_girl", "none"),
        NpcPortraitMeta("npc_grz_henry", "“手厚い”ヘンリー・カーネル", "npc_cedric_montand", "emerald"),
        NpcPortraitMeta("npc_grz_susan", "司書スーザン・ハミル", "art_goggle_girl", "cool"),
        NpcPortraitMeta("npc_grz_dora", "“笑う鉄塊”ドーラ", "art_female_dwarf", "crimson"),
        NpcPortraitMeta("npc_grz_orca", "“迷宮預言者”オルカ・ギーヴ", "pc_mage", "violet"),
        NpcPortraitMeta("npc_grz_garun", "“人食い”ガルン・バロア", "npc_demian", "warm"),
        NpcPortraitMeta("npc_grz_orson", "“新人の審判者”オルソン", "npc_gautier", "cool"),
        NpcPortraitMeta("npc_grz_hyde", "〈封印門〉支部長ハイド", "pc_nightmare", "silver"),
        NpcPortraitMeta("npc_grz_madison", "“迷彩する”マディソン", "art_grappler_lv10", "emerald"),
        NpcPortraitMeta("npc_grz_dr_zee", "“地図屋”ドクター・ゼー", "npc_matyas_hipsthal", "emerald"),
        NpcPortraitMeta("npc_grz_gizari", "“探道者”ギザリ・バガザリ", "pc_lildraken", "emerald"),
        NpcPortraitMeta("npc_grz_amizar", "“死攫いネズミ”アミザル", "pc_scout", "warm"),
        NpcPortraitMeta("npc_grz_cornwood", "“霊装屋”コルンウッド", "art_female_dwarf", "violet"),
        NpcPortraitMeta("npc_grz_elaior", "支配人イーライオー", "npc_gautier", "violet"),
        NpcPortraitMeta("npc_grz_daytona", "“ミセス・ブラック”デイトナ", "art_dark_sorceress", "none"),
        NpcPortraitMeta("npc_grz_kuriko", "“虚ろな書庫”クリコ", "pc_gunner", "emerald"),
        NpcPortraitMeta("npc_grz_istabreeze", "“隊商長”イスタブリーズ", "art_dwarf_paladin", "warm"),
        NpcPortraitMeta("npc_grz_nasca_nine", "〈根拠の証言者〉ナスカ＆ナイン", "art_tiens_rider", "cool"),
        NpcPortraitMeta("npc_grz_zinzabert", "“冬空の燈火”ジンザベルト", "art_veteran_captain", "warm"),
        NpcPortraitMeta("npc_grz_yunifia", "“雲居の月”ユニフィア・ルコ", "art_fox_lycant_girl", "none"),
        NpcPortraitMeta("npc_grz_cattleya", "“花街の薬屋”カトレア", "art_melia_lv10", "violet"),
        NpcPortraitMeta("npc_grz_alistair", "“金の象”アリスター", "art_merchant_master", "warm"),
        NpcPortraitMeta("npc_grz_jorg", "“鋼の象”ヨルグ・ハンマーハンド", "npc_dulgrock_sunbeard", "crimson"),
        NpcPortraitMeta("npc_grz_alice", "“機巧象の娘”アリス・カーバイド", "art_goggle_girl", "warm"),
        NpcPortraitMeta("npc_grz_fatima", "“石の象”ファティマ・ファタール", "art_glamour_lady", "violet"),
        NpcPortraitMeta("npc_grz_mugar", "“保証人”ムガル神官", "art_dwarf_smith", "cool"),
        NpcPortraitMeta("npc_grz_rubert", "“絶妙のナンバー”ルーベルト", "pc_tabbit", "warm"),

        // ==================== E. シナリオ固有人物＆初期フェロー ====================
        NpcPortraitMeta("npc_labyrinth_guide", "迷宮の案内人", "art_guild_elf", "cool"),
        NpcPortraitMeta("npc_homunculus_maria", "“灼光”のマリア／ホムンクルス", "art_dark_sorceress", "crimson"),
        NpcPortraitMeta("starter_fellow_milly", "新米魔術師ミリィ", "art_lute_milly", "none"),
        NpcPortraitMeta("starter_fellow_gard", "重装神官戦士ガルド", "art_dwarf_paladin", "none"),
        NpcPortraitMeta("npc_night_eye_dealer", "〈ナイトアイ〉密売人", "pc_warleader", "violet"),

        // ==================== F. 鉄道の都キングスフォール公式NPC＆フェロー ====================
        NpcPortraitMeta("npc_kf_alice_alicedale", "“幼き元老”アリス・アリスデール", "art_cheerful_girl", "cool"),
        NpcPortraitMeta("npc_kf_rad_hollyhock", "“シェイプシフター”ラッド", "pc_runefolk", "silver"),
        NpcPortraitMeta("npc_kf_aurocks_ironox", "“鉄牛”オーロックス", "art_dwarf_paladin", "warm"),
        NpcPortraitMeta("npc_kf_friedrich_strasford", "“神の末裔”フリードリヒ", "npc_dulgrock_sunbeard", "silver"),
        NpcPortraitMeta("npc_kf_karen_gilliam", "“アイドル機関士”カレン・ギリアム", "art_goggle_girl", "warm"),
        NpcPortraitMeta("npc_kf_noi_numeric", "“チクタクマン”ノイ・ヌメリック", "art_tiens_rider", "cool"),
        NpcPortraitMeta("npc_kf_hanna", "“クレープ屋のお姉さん”ハンナ", "art_cheerful_girl", "warm"),
        NpcPortraitMeta("npc_kf_fritz_schreiber", "“クレイジースピーディー”フリッツ", "npc_matti_hautaniemi", "crimson"),
        NpcPortraitMeta("npc_kf_duston_gransberry", "“鉄道大司祭”ダストン", "pc_priest", "silver"),
        NpcPortraitMeta("npc_kf_lillian_byron", "“学園の慈母”リリアン・バイロン", "art_eria_noble_elf", "emerald"),
        NpcPortraitMeta("npc_kf_gaius", "“笑顔の蜜穴熊”ガイウス", "pc_nightmare", "warm"),
        NpcPortraitMeta("npc_kf_vivica_farg", "“港の守護女神”ヴィヴィカ", "art_glamour_lady", "cool"),
        NpcPortraitMeta("npc_kf_beol", "“荒海の狼”ベオル船長", "art_beast_lycant", "cool"),
        NpcPortraitMeta("npc_kf_alberan_faharis", "“魚河岸のヌシ”アルベラン", "art_scholar_elf", "warm"),
        NpcPortraitMeta("npc_kf_suou", "“包丁の芸術家”スオウ", "art_tavern_dragon", "crimson"),
        NpcPortraitMeta("npc_kf_deringi_boyle", "“火と土の”デリンギ・ボイル", "art_dwarf_smith", "crimson"),
        NpcPortraitMeta("npc_kf_zalbed_isis", "“ミスタースパイス”ザルベド", "art_grass_hat", "warm"),
        NpcPortraitMeta("npc_kf_tau_cotini", "“砂を追うもの”ターウ", "art_melia_lv10", "emerald"),
        NpcPortraitMeta("npc_kf_poshpo_chikichikon", "“混乱フルスロットル”ポシュポ", "art_goggle_girl", "violet"),
        NpcPortraitMeta("npc_kf_nira_sisk", "“変わらぬ絹糸”ニラ・シスク", "art_glamour_lady", "none"),
        NpcPortraitMeta("npc_kf_permot_irad", "“水色マジック”パーモット", "art_goggle_girl", "cool"),
        NpcPortraitMeta("npc_kf_casenum", "“垂れる蜘蛛”ケースナム", "pc_scout", "violet"),
        NpcPortraitMeta("npc_kf_bam_mortane", "“平等主義者”バム・モルタネ", "art_dwarf_smith", "emerald"),
        NpcPortraitMeta("npc_kf_maria_tarl", "“日々探究”マリア・タール", "art_guild_elf", "emerald"),
        NpcPortraitMeta("npc_kf_vincent_andre", "“古泉”ビンセント・アンドレ", "art_merchant_master", "silver"),
        NpcPortraitMeta("npc_kf_ernst_kirchner", "“白炎の吸血鬼殺し”エルンスト", "art_dwarf_paladin", "crimson"),
        NpcPortraitMeta("npc_kf_hartmut_stalf", "“豹変君子”ハルトムート", "art_beast_lycant", "violet"),
        NpcPortraitMeta("npc_kf_lou_alay", "“いまだ果てなき”ルー・アレー", "art_dark_sorceress", "violet"),
        NpcPortraitMeta("npc_kf_tanto_spirianu", "“ふわふわギルド長”タント", "pc_tabbit", "warm"),
        NpcPortraitMeta("npc_kf_chiche", "“まどろむ記録係”チーチェ", "npc_falfa_fresia", "warm"),
        NpcPortraitMeta("npc_kf_ryan_nazuolta", "“青年団長”ライアン", "art_hero_swordsman", "crimson"),
        NpcPortraitMeta("npc_kf_gargandio", "“子供好かれ”ガルガンディオ", "art_grappler_lv10", "warm"),
        NpcPortraitMeta("npc_kf_dan_rusher", "〈軌上の鉄獣〉ダン・ラッシャー", "pc_dwarf", "warm"),
        NpcPortraitMeta("npc_kf_madeline", "〈智恵の鍵〉受付嬢マデリン", "art_guild_elf", "warm"),
        NpcPortraitMeta("npc_kf_sendor_prof", "学究院センドア教授", "pc_lildraken", "cool"),
        NpcPortraitMeta("npc_kf_kuya", "保線管理者クヤ", "pc_gunner", "cool"),

        // ==================== G. デモンズライン追憶の守人5名＆主要NPC ====================
        NpcPortraitMeta("npc_dl_alexandra", "“黒狼使い”アレクサンドラ", "art_paladin_lady", "cool"),
        NpcPortraitMeta("npc_dl_katia", "“英雄殺し”カティア・ロッサ", "pc_priest", "cool"),
        NpcPortraitMeta("npc_dl_zai", "“凶弾の魔手”ザイ", "pc_gunner", "violet"),
        NpcPortraitMeta("npc_dl_tautumi", "“鉄機無双”タウトゥミ", "art_beast_lycant", "silver"),
        NpcPortraitMeta("npc_dl_nanaly", "“奪命の妾姫”ナナリィ", "art_melia_lv10", "emerald"),
        NpcPortraitMeta("npc_dl_jarno", "ヤルノ・ユリマキ支部長", "art_veteran_captain", "cool"),
        NpcPortraitMeta("npc_dl_irichina", "守人部隊長イリーチナ", "art_hime_fighter", "crimson"),
        NpcPortraitMeta("npc_dl_urshuma", "隠棲の槍使いウルシュマ", "art_dragon_admiral", "warm"),
        NpcPortraitMeta("npc_dl_filwick", "森の学者フィルイック", "art_scholar_elf", "emerald"),
        NpcPortraitMeta("npc_dl_totoru", "遺品研究家トトル", "pc_tabbit", "emerald"),
        NpcPortraitMeta("npc_dl_vilma", "少女ヴィルマ・リオッサ", "art_cheerful_girl", "cool"),
        NpcPortraitMeta("npc_dl_skadi", "妖精の門番スカディ", "pc_fairy", "cool")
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
        "npc_zegan_demonlord" to "npc_zegan"
    )

    fun normalizeId(spriteId: String): String =
        LEGACY_ALIAS_MAP[spriteId] ?: spriteId

    fun hasPortrait(spriteId: String): Boolean {
        val norm = normalizeId(spriteId)
        return allMetaMap.containsKey(norm) || webpSlices.containsKey(norm)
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

    private fun buildTintMatrix(mode: String): ColorMatrix? {
        return when (mode) {
            "warm" -> ColorMatrix(
                floatArrayOf(
                    1.08f, 0.03f, 0.00f, 0f, 6f,
                    0.01f, 1.01f, 0.00f, 0f, 2f,
                    0.00f, 0.00f, 0.90f, 0f, -6f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "cool" -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0.00f, 0.02f, 0f, -5f,
                    0.00f, 1.01f, 0.03f, 0f, 2f,
                    0.00f, 0.04f, 1.10f, 0f, 9f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "crimson" -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0.02f, 0.00f, 0f, 10f,
                    0.00f, 0.92f, 0.00f, 0f, -5f,
                    0.00f, 0.00f, 0.92f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "violet" -> ColorMatrix(
                floatArrayOf(
                    1.04f, 0.00f, 0.04f, 0f, 5f,
                    0.00f, 0.92f, 0.00f, 0f, -5f,
                    0.03f, 0.00f, 1.10f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "emerald" -> ColorMatrix(
                floatArrayOf(
                    0.91f, 0.02f, 0.00f, 0f, -5f,
                    0.02f, 1.08f, 0.02f, 0f, 7f,
                    0.00f, 0.02f, 0.96f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            "silver" -> ColorMatrix().apply { setSaturation(0.25f) }
            else -> null
        }
    }

    /**
     * 指定IDの 128×128 現代的アイコン Bitmap をオンデマンド展開して返却（RGB_565省メモリ仕様）
     */
    @Synchronized
    fun decodeModernIcon(spriteId: String): Bitmap? {
        val norm = normalizeId(spriteId)
        decodedCache.get(norm)?.let { return it }

        val meta = allMetaMap[norm]
        val masterKey = meta?.masterKey ?: norm
        val bytes = webpSlices[masterKey] ?: webpSlices["pc_knight"] ?: return null

        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inScaled = false
        }
        val baseBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

        val tintMat = meta?.let { buildTintMatrix(it.tintMode) }
        val finalBmp = if (tintMat != null) {
            val tinted = Bitmap.createBitmap(baseBmp.width, baseBmp.height, Bitmap.Config.RGB_565)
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
        return resolveByNameAndTraits(npc.fullDisplayName, npc.roleTitle, npc.race, npc.gender)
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
        }
        return resolveByNameAndTraits(fellow.name, fellow.skillsSummary, fellow.race, "")
    }

    fun resolveByNameAndTraits(
        name: String,
        roleOrTitle: String = "",
        race: String = "",
        gender: String = ""
    ): String {
        val s = "$name $roleOrTitle"
        return when {
            s.contains("ハンスベル") || s.contains("星座の心臓") -> "npc_cyk_hansbell"
            s.contains("グノッグ") || s.contains("飛べる酒樽") -> "npc_cyk_gnogg"
            s.contains("ウェスティ") || s.contains("星姫") -> "npc_cyk_westy"
            s.contains("レイナード・ズーミル") || s.contains("空遊人") -> "npc_cyk_reynard"
            s.contains("ヴィヴィ") || s.contains("雛姫") -> "npc_cyk_vivi"
            s.contains("ミスティック・マリー") -> "npc_cyk_mystic_mary"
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
            s.contains("アリス・アリスデール") || s.contains("幼き元老") -> "npc_kf_alice_alicedale"
            s.contains("カレン・ギリアム") || s.contains("アイドル機関士") -> "npc_kf_karen_gilliam"
            s.contains("ルー・アレー") || s.contains("いまだ果てなき") -> "npc_kf_lou_alay"
            s.contains("クヤ") -> "npc_kf_kuya"
            s.contains("ダン・ラッシャー") -> "npc_kf_dan_rusher"
            s.contains("マデリン") -> "npc_kf_madeline"
            s.contains("センドア") -> "npc_kf_sendor_prof"
            s.contains("ジェーン・クルーク") -> "npc_kf_vivica_farg"
            s.contains("ロバート・デキャン") -> "npc_grz_dr_zee"
            s.contains("ユイニー") || s.contains("ユーニ") -> "npc_vc_yuinie"
            s.contains("クエリア") -> "npc_vc_queria"
            s.contains("チェザーリ") -> "npc_vc_cesare"
            s.contains("テレサ") -> "npc_vc_teresa"
            s.contains("ナグーザーバラ") -> "npc_vc_naguzabara"
            s.contains("ラピュサリス") -> "npc_vc_lapyusaris"
            s.contains("エドワード") -> "npc_vc_edward"
            s.contains("メアリー") -> "npc_vc_mary"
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
            s.contains("マリア") || s.contains("ホムンクルス") -> "npc_homunculus_maria"
            s.contains("ニクス") -> "npc_falfa_fresia"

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
            s.contains("ジャクリーン") || s.contains("受付嬢") || s.contains("ミニー") || s.contains("ノーラ") -> "npc_grz_jacqueline"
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
            s.contains("ゼー") -> "npc_grz_dr_zee"
            s.contains("ギザリ") -> "npc_grz_gizari"
            s.contains("アミザル") -> "npc_grz_amizar"
            s.contains("イーライオー") -> "npc_grz_elaior"
            s.contains("イスタブリーズ") || s.contains("起こし屋") -> "npc_grz_istabreeze"
            s.contains("ショーン") -> "npc_grz_shawn"
            s.contains("トーマス") || s.contains("衛士") || s.contains("衛兵") || s.contains("黒衣の騎士") -> "npc_grz_thomas"
            s.contains("迷宮の案内人") || s.contains("欠片喰らい") -> "npc_labyrinth_guide"
            s.contains("キリアス") || s.contains("マーティン") || s.contains("売人") || s.contains("ナイトアイ") -> "npc_night_eye_dealer"

            s.contains("ヴァイス・ハーヴェス") || s.contains("導きの王") -> "npc_weiss_harves"
            s.contains("アイリス") || s.contains("架け橋姫") -> "npc_iris_harves"
            s.contains("ヴァンデルケン") || s.contains("大魔導公") -> "npc_vanderken_magnus"
            s.contains("ドノン") || s.contains("黒鉄大砲") -> "npc_donon_iv"
            s.contains("イェキュラ") || s.contains("ゾフィー") -> "npc_yekyura"
            s.contains("レナード・ハイライザ") || s.contains("鞘の王") -> "npc_lennard_highrizer"
            s.contains("ゴーティエ") -> "npc_gautier"
            s.contains("キルケー") || s.contains("ルイーズ") -> "npc_circe_lancaster"
            s.contains("ドゥルグロック") -> "npc_dulgrock_sunbeard"
            s.contains("ダークドワーフ") || s.contains("黒炎") -> "npc_dark_dwarf_smith"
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

            race.contains("メリア短命") -> "npc_chenakka"
            race.contains("メリア") -> "npc_falfa_fresia"
            race.contains("ダークドワーフ") -> "npc_dark_dwarf_smith"
            race.contains("タビット") -> if (gender.contains("女")) "npc_vc_raychen" else "npc_grz_hopt"
            race.contains("ルーンフォーク") -> if (gender.contains("女")) "npc_grz_susan" else "npc_vc_ben_grappler"
            race.contains("リルドラケン") -> if (gender.contains("女")) "npc_garnet" else "npc_gyorn_drexler"
            race.contains("ナイトメア") -> if (gender.contains("女")) "npc_vc_teresa" else "npc_heisbert_slingel"
            race.contains("リカント") -> if (gender.contains("女")) "npc_grz_yunifia" else "npc_wanagiska"
            race.contains("エルフ") -> if (gender.contains("女")) "npc_grz_yara" else "npc_vc_cesare"
            race.contains("ドワーフ") -> if (gender.contains("女")) "npc_grz_dora" else "npc_hadolka_gadgaris"
            race.contains("ティエンス") -> "npc_gavril_azarov"
            race.contains("レプラカーン") -> "npc_matti_hautaniemi"
            race.contains("グラスランナー") -> "npc_pat_pot_deroy"
            race.contains("ドレイク") -> "npc_vc_naguzabara"
            race.contains("ディアボロ") -> "npc_demian"
            race.contains("ハイレブナント") -> "npc_lukasz_vanveiren"
            race.contains("コボルド") -> "npc_vc_walter"
            else -> if (gender.contains("女")) "npc_grz_jacqueline" else "npc_vc_ionis"
        }
    }
}
