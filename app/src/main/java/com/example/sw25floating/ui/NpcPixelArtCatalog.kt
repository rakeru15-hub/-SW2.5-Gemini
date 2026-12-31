package com.example.sw25floating.ui

import android.content.Context
import android.graphics.Bitmap
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.data.WorldNpc
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

/**
 * ラクシア世界 全NPC・フェロー・シナリオ重要人物の 128×128 顔ドット絵カタログ
 * - ルールブックI〜III・DX・冒険の国グランゼール・ヴァイスシティの公式イラスト＆設定に準拠した全103体の専用 128×128 顔ドット絵
 * - ファイルサイズ肥大化とDEX定数プール膨張を防ぐため、パレットインデックス形式＋GZIP高圧縮パック（assets/npc_portraits_128.bin）から高速デコード
 */
object NpcPixelArtCatalog {

    data class NpcPortraitMeta(
        val id: String,
        val label: String
    )

    private class RawIndexedPortrait(
        val width: Int,
        val height: Int,
        val pixels: ByteArray
    )

    @Volatile
    private var isLoaded: Boolean = false
    private var paletteArgb: IntArray = IntArray(0)
    private val rawPortraits = HashMap<String, RawIndexedPortrait>(128)

    val NPC_PORTRAIT_META: List<NpcPortraitMeta> = listOf(
        // ルールブックI〜III・DX アルフレイム大陸有名人 全35名
        NpcPortraitMeta("npc_weiss_harves", "“導きの王”ヴァイス・ハーヴェス"),
        NpcPortraitMeta("npc_iris_harves", "“架け橋姫”アイリス・ハーヴェス"),
        NpcPortraitMeta("npc_vanderken_magnus", "“大魔導公”ヴァンデルケン"),
        NpcPortraitMeta("npc_donon_iv", "“黒鉄大砲”ドノンⅣ世"),
        NpcPortraitMeta("npc_yekyura", "“お手玉女王”イェキュラ"),
        NpcPortraitMeta("npc_lennard_highrizer", "“鞘の王”レナード・ハイライザ"),
        NpcPortraitMeta("npc_gautier", "“鉄鋼総裁”ゴーティエ"),
        NpcPortraitMeta("npc_circe_lancaster", "“マナタイトの魔女”キルケー"),
        NpcPortraitMeta("npc_dulgrock_sunbeard", "“鉄狂”ドゥルグロック"),
        NpcPortraitMeta("npc_dark_dwarf_smith", "“黒炎の秘鍛冶”ダークドワーフ"),
        NpcPortraitMeta("npc_luna_arshonia", "“紅蓮の獅子姫”ルゥナ"),
        NpcPortraitMeta("npc_falfa_fresia", "“巫女花”ファルファ"),
        NpcPortraitMeta("npc_demian", "“悪路魔神”デミアン"),
        NpcPortraitMeta("npc_ameed_tuban", "“馬に乗れぬ”アミード・トゥバン"),
        NpcPortraitMeta("npc_albrecht_ashenshield", "“灰の盾”アルブレクト"),
        NpcPortraitMeta("npc_miniel", "“白磁の塔の女主人”ミィニィエル"),
        NpcPortraitMeta("npc_vii_gared", "“冠雪の牙”ヴィイ・ギャレド"),
        NpcPortraitMeta("npc_garnet", "“車窓描く”ガーネット"),
        NpcPortraitMeta("npc_matyas_hipsthal", "“伊達男”マティアーシュ"),
        NpcPortraitMeta("npc_erwin_kudlicka", "“帰還せし勇者王”エルヴィン"),
        NpcPortraitMeta("npc_lukasz_vanveiren", "“蘇りし悪夢王”ルカーシュ"),
        NpcPortraitMeta("npc_nadinejeme_guinumere", "“光の戦士”ナディーヌジェーム"),
        NpcPortraitMeta("npc_chenakka", "“妖精の語り部”チェナッカ"),
        NpcPortraitMeta("npc_cedric_montand", "“笑顔王”セドリック・モンタン"),
        NpcPortraitMeta("npc_tajiwar_baldedard", "“騎兵王”タジワール"),
        NpcPortraitMeta("npc_lidiya_algeeva", "“導きの女公王”リジヤ"),
        NpcPortraitMeta("npc_gavril_azarov", "“最強のティエンス騎士”ガブリル"),
        NpcPortraitMeta("npc_joos_vanheiren", "“迷子評議長”ヨース"),
        NpcPortraitMeta("npc_matti_hautaniemi", "“素材研究者”マッティ"),
        NpcPortraitMeta("npc_pat_pot_deroy", "“軽んじられる天才”パット・ポット"),
        NpcPortraitMeta("npc_heisbert_slingel", "“冷徹なる探究者”ヘイスベルト"),
        NpcPortraitMeta("npc_zegan", "“魔王”ゼガン"),
        NpcPortraitMeta("npc_hadolka_gadgaris", "“鉄血のギルド長”ハドルカ"),
        NpcPortraitMeta("npc_wanagiska", "“夜の目の狼”ワナギスカ"),
        NpcPortraitMeta("npc_gyorn_drexler", "“竜提督”ギョルン・ドレクスラ"),

        // ヴァイスシティ 全20名＋公式フェロー5名
        NpcPortraitMeta("npc_vc_yuinie", "“深雪の”ユイニー（ユーニ）"),
        NpcPortraitMeta("npc_vc_cesare", "“千年の”チェザーリ"),
        NpcPortraitMeta("npc_vc_teresa", "“傷痕の”テレサ"),
        NpcPortraitMeta("npc_vc_naguzabara", "“紅霧の”ナグーザーバラ"),
        NpcPortraitMeta("npc_vc_lapyusaris", "モルガナンシン公爵ラピュサリス"),
        NpcPortraitMeta("npc_vc_karin", "カリン"),
        NpcPortraitMeta("npc_vc_edward", "執事エドワード・ラトリッジ"),
        NpcPortraitMeta("npc_vc_mary", "侍女メアリー"),
        NpcPortraitMeta("npc_vc_ionis", "“聖銀の盟主”イオニス"),
        NpcPortraitMeta("npc_vc_uld", "“監守長”ウルド"),
        NpcPortraitMeta("npc_vc_tiera", "“元雷帝”ティエラ・クヴァシル"),
        NpcPortraitMeta("npc_vc_yourelhe", "“奈落憑き”ヨウレルヘ"),
        NpcPortraitMeta("npc_vc_raychen", "“夜明けの魔女”レイチェン"),
        NpcPortraitMeta("npc_vc_corty", "毒舌メイド・コーティ"),
        NpcPortraitMeta("npc_vc_claude", "孤児リーダー・クロード"),
        NpcPortraitMeta("npc_vc_totony", "酒場店主トトニー"),
        NpcPortraitMeta("npc_vc_matthew", "“大船長”マシュー・オーグリッド"),
        NpcPortraitMeta("npc_vc_queria", "“黒の大盾”クエリア副団長"),
        NpcPortraitMeta("npc_vc_beneas", "“死体収集家”ベネアス"),
        NpcPortraitMeta("npc_vc_walter", "“麻薬王”ワルター"),
        NpcPortraitMeta("vc_fellow_task", "守護剣士タスク"),
        NpcPortraitMeta("vc_fellow_nail", "ライフォス神官ネイル"),
        NpcPortraitMeta("vc_fellow_riane", "ミルタバル高司祭リアーネ"),
        NpcPortraitMeta("npc_vc_ben_grappler", "剛拳ルーンフォーク・ベン"),
        NpcPortraitMeta("vc_fellow_alicia", "麗剣エルフ・アリシア"),

        // 冒険の国グランゼール 全38名
        NpcPortraitMeta("npc_grz_joel_ii", "“やり手王”ジョエルⅡ世"),
        NpcPortraitMeta("npc_grz_lena", "“冒険姫”レナ・グランゼール"),
        NpcPortraitMeta("npc_grz_rosalia", "“見守り手”ローサリア"),
        NpcPortraitMeta("npc_grz_hopt", "“裁きの耳”ホプト・ブレッセン"),
        NpcPortraitMeta("npc_grz_zawar", "“迷宮鑑定人”ザワー"),
        NpcPortraitMeta("npc_grz_graf", "“心配性”グラーフ・ボーン"),
        NpcPortraitMeta("npc_grz_shawn", "“アウトソーシング”ショーン隊長"),
        NpcPortraitMeta("npc_grz_thomas", "衛士トーマス・ネイサン"),
        NpcPortraitMeta("npc_grz_eunos", "“太陽の微笑み”ユーノス"),
        NpcPortraitMeta("npc_grz_anna", "“地上の道しるべ”アンナ"),
        NpcPortraitMeta("npc_grz_yara", "“女神のごとき”ヤーラ"),
        NpcPortraitMeta("npc_grz_jacqueline", "受付嬢ジャクリーン"),
        NpcPortraitMeta("npc_grz_henry", "“手厚い”ヘンリー・カーネル"),
        NpcPortraitMeta("npc_grz_susan", "司書スーザン・ハミル"),
        NpcPortraitMeta("npc_grz_dora", "“笑う鉄塊”ドーラ"),
        NpcPortraitMeta("npc_grz_orca", "“迷宮預言者”オルカ・ギーヴ"),
        NpcPortraitMeta("npc_grz_garun", "“人食い”ガルン・バロア"),
        NpcPortraitMeta("npc_grz_orson", "“新人の審判者”オルソン"),
        NpcPortraitMeta("npc_grz_hyde", "〈封印門〉支部長ハイド"),
        NpcPortraitMeta("npc_grz_madison", "“迷彩する”マディソン"),
        NpcPortraitMeta("npc_grz_dr_zee", "“地図屋”ドクター・ゼー"),
        NpcPortraitMeta("npc_grz_gizari", "“探道者”ギザリ・バガザリ"),
        NpcPortraitMeta("npc_grz_amizar", "“死攫いネズミ”アミザル"),
        NpcPortraitMeta("npc_grz_cornwood", "“霊装屋”コルンウッド"),
        NpcPortraitMeta("npc_grz_elaior", "支配人イーライオー"),
        NpcPortraitMeta("npc_grz_daytona", "“ミセス・ブラック”デイトナ"),
        NpcPortraitMeta("npc_grz_kuriko", "“虚ろな書庫”クリコ"),
        NpcPortraitMeta("npc_grz_istabreeze", "“隊商長”イスタブリーズ"),
        NpcPortraitMeta("npc_grz_nasca_nine", "〈根拠の証言者〉ナスカ＆ナイン"),
        NpcPortraitMeta("npc_grz_zinzabert", "“冬空の燈火”ジンザベルト"),
        NpcPortraitMeta("npc_grz_yunifia", "“雲居の月”ユニフィア・ルコ"),
        NpcPortraitMeta("npc_grz_cattleya", "“花街の薬屋”カトレア"),
        NpcPortraitMeta("npc_grz_alistair", "“金の象”アリスター"),
        NpcPortraitMeta("npc_grz_jorg", "“鋼の象”ヨルグ・ハンマーハンド"),
        NpcPortraitMeta("npc_grz_alice", "“機巧象の娘”アリス・カーバイド"),
        NpcPortraitMeta("npc_grz_fatima", "“石の象”ファティマ・ファタール"),
        NpcPortraitMeta("npc_grz_mugar", "“保証人”ムガル神官"),
        NpcPortraitMeta("npc_grz_rubert", "“絶妙のナンバー”ルーベルト"),

        // シナリオ固有キャラクター＆初期同行フェロー
        NpcPortraitMeta("npc_labyrinth_guide", "迷宮の案内人"),
        NpcPortraitMeta("npc_homunculus_maria", "“灼光”のマリア／ホムンクルス"),
        NpcPortraitMeta("starter_fellow_milly", "新米魔術師ミリィ"),
        NpcPortraitMeta("starter_fellow_gard", "重装神官戦士ガルド"),
        NpcPortraitMeta("npc_night_eye_dealer", "〈ナイトアイ〉密売人")
    )

    private val metaMap: Map<String, NpcPortraitMeta> by lazy {
        NPC_PORTRAIT_META.associateBy { it.id }
    }

    // 旧ID互換エイリアス（過去のセーブデータでカスタム選択されていた場合も確実に128×128へ解決）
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
        return metaMap.containsKey(norm) || rawPortraits.containsKey(norm)
    }

    fun getLabel(spriteId: String): String? =
        metaMap[normalizeId(spriteId)]?.label

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (isLoaded) return
        try {
            context.applicationContext.assets.open("npc_portraits_128.bin").use { rawIn ->
                DataInputStream(BufferedInputStream(GZIPInputStream(rawIn))).use { dis ->
                    val m0 = dis.readByte().toInt().toChar()
                    val m1 = dis.readByte().toInt().toChar()
                    val m2 = dis.readByte().toInt().toChar()
                    val m3 = dis.readByte().toInt().toChar()
                    if ("$m0$m1$m2$m3" != "NP12") return

                    val version = dis.readUnsignedShort()
                    if (version != 1) return
                    val palCount = dis.readUnsignedShort()
                    val spriteCount = dis.readUnsignedShort()

                    val pal = IntArray(palCount)
                    for (i in 0 until palCount) {
                        pal[i] = dis.readInt()
                    }
                    paletteArgb = pal

                    rawPortraits.clear()
                    for (i in 0 until spriteCount) {
                        val idLen = dis.readUnsignedShort()
                        val idBytes = ByteArray(idLen)
                        dis.readFully(idBytes)
                        val sid = String(idBytes, Charsets.UTF_8)

                        val lbLen = dis.readUnsignedShort()
                        val lbBytes = ByteArray(lbLen)
                        dis.readFully(lbBytes)

                        val w = dis.readUnsignedShort()
                        val h = dis.readUnsignedShort()
                        val pxBytes = ByteArray(w * h)
                        dis.readFully(pxBytes)
                        rawPortraits[sid] = RawIndexedPortrait(w, h, pxBytes)
                    }
                    isLoaded = true
                }
            }
        } catch (_: Exception) {
            // 万一読み込み失敗時はフォールバック可能にする
        }
    }

    /**
     * 指定されたNPCポートレートIDの 128×128 ARGB_8888 Bitmap を高速生成して返す
     */
    @Synchronized
    fun decode128Bitmap(spriteId: String): Bitmap? {
        val norm = normalizeId(spriteId)
        val entry = rawPortraits[norm] ?: return null
        val pal = paletteArgb
        if (pal.isEmpty()) return null
        val total = entry.width * entry.height
        val argb = IntArray(total)
        val src = entry.pixels
        val palSize = pal.size
        for (i in 0 until total) {
            val idx = src[i].toInt() and 0xFF
            argb[i] = if (idx in 1 until palSize) pal[idx] else 0
        }
        return Bitmap.createBitmap(argb, entry.width, entry.height, Bitmap.Config.ARGB_8888)
    }

    // DB登録済み world_npcs 全93名がすべて1対1で固有の128×128ポートレートを持つ
    private val DIRECT_NPC_ID_MAP: Map<String, String> by lazy {
        metaMap.keys.associateWith { it }
    }

    fun resolveForWorldNpc(npc: WorldNpc): String {
        DIRECT_NPC_ID_MAP[npc.id]?.let { return it }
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
            // ヴァイスシティ＆同行フェロー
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

            // 冒険の国グランゼール全38名＆シナリオ1・2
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

            // ルールブックI〜III・DX アルフレイム大陸有名人全35名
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

            // 種族・性別フォールバック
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
