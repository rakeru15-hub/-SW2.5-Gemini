package com.example.sw25floating.ui

import android.graphics.Color
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.data.WorldNpc

/**
 * ラクシア世界・各サプリメント（ルールブックDX / 冒険の国グランゼール / ヴァイスシティ）の
 * 公式NPCイラスト・外見特徴に基づいた 16×16 専用ドット絵カタログ（外部PNG容量ゼロ）
 */
object NpcPixelArtCatalog {

    // 拡張34色パレット（肌色・獣毛・鱗・髪色・衣装色を網羅、'.' は透明）
    val EXTENDED_PALETTE: Map<Char, Int> = mapOf(
        'K' to Color.parseColor("#111827"), // 輪郭黒・漆黒
        'k' to Color.parseColor("#1F2937"), // 黒衣・黒鉄鎧・執事燕尾
        'W' to Color.parseColor("#F8FAFC"), // 純白・銀白髪・エプロン
        'w' to Color.parseColor("#CBD5E1"), // 白銀・灰白髪・白髭
        'S' to Color.parseColor("#FED7AA"), // 明るい肌色
        's' to Color.parseColor("#FDBA74"), // 標準肌色
        't' to Color.parseColor("#D97706"), // 褐色肌・琥珀・獣毛
        'D' to Color.parseColor("#374151"), // ダークドワーフ黒灰肌
        'P' to Color.parseColor("#E2E8F0"), // 青白肌・骨・銀刃
        'G' to Color.parseColor("#94A3B8"), // 鋼鉄グレー
        'g' to Color.parseColor("#475569"), // 濃鉄・スレート
        'Y' to Color.parseColor("#FACC15"), // 金髪・王冠ゴールド
        'y' to Color.parseColor("#CA8A04"), // 真鍮・重厚ゴールド
        'O' to Color.parseColor("#F97316"), // 橙髪・炎・狐毛
        'R' to Color.parseColor("#EF4444"), // 鮮赤・赤毛・紅衣
        'r' to Color.parseColor("#991B1B"), // 深紅・ワインレッド
        'M' to Color.parseColor("#F472B6"), // 桜色・桃髪・花弁
        'm' to Color.parseColor("#BE185D"), // 薔薇紅・マゼンタ
        'B' to Color.parseColor("#3B82F6"), // 鮮青・青衣・騎士装
        'b' to Color.parseColor("#1E3A8A"), // 濃紺・衛士鎧・法服
        'C' to Color.parseColor("#38BDF8"), // 水色・青髪・マナタイト光
        'c' to Color.parseColor("#0284C7"), // 深水色・海蒼
        'E' to Color.parseColor("#4ADE80"), // 若草色・メリア葉・薄緑毛
        'e' to Color.parseColor("#166534"), // 深緑・森衣
        'L' to Color.parseColor("#2DD4BF"), // 翡翠鱗・ティール
        'V' to Color.parseColor("#A855F7"), // 紫・魔術衣・紫煙
        'v' to Color.parseColor("#581C87"), // 深紫・貴族外套
        'N' to Color.parseColor("#92400E"), // 栗茶髪・革茶
        'n' to Color.parseColor("#5C2D0C"), // 濃茶・熊毛・木柄
        'A' to Color.parseColor("#A16207")  // 黄土・砂漠衣
    )

    val NPC_SPRITES: List<PixelArtIconRenderer.PixelSpriteSpec> = listOf(
        // =====================================================================
        // 1. 『ヴァイスシティ ―悪徳の贄―』主要NPC＆フェロー（イラスト準拠）
        // =====================================================================
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_yuinie",
            label = "“深雪の”ユイニー（銀白髪エルフ・黒剣騎士団長）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KWWWWWWK..P.",
                "...KWWWWWWWWK.P.",
                ".SSKWKCKKWKWK.P.",
                "..KKWKSSSSKWK.P.",
                "...KWKkkkkKWKPP.",
                "...KWkkkkkkWK.Y.",
                "..KKkkkkkkkkKK..",
                ".KrrkWkkkkWkrK..",
                ".KrrkGkkkkGkrK..",
                ".Kr.KGGGGGGK.K..",
                "....KkkkkkkK....",
                "....Kkk..kkK....",
                "...KGGK..KGGK...",
                "...KkkK..KkkK...",
                "...KKK....KKK..."
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_cesare",
            label = "“千年の”チェザーリ（金髪長髪エルフ貴族）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KYYYYYYK....",
                "...KYYYYYYYYK...",
                ".SSKYKVKKSKYKSS.",
                "..KKYKSSSSSKYK..",
                "...KYKvvvvKYK...",
                "..KKvvvvvvvvKK..",
                ".KvvYvvvvvvYvvK.",
                ".KvvYWvvvvWYvvK.",
                ".Kvv.KYYYYK.vvK.",
                "....KvvvvvvK....",
                "...KvvvvvvvvK...",
                "...KvvY..YvvK...",
                "...KkkK..KkkK...",
                "...KkkK..KkkK...",
                "...KKK....KKK..."
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_teresa",
            label = "“傷痕の”テレサ（赤毛・角・オッドアイのナイトメア女傑）",
            category = "npc",
            rows = listOf(
                "..WW..KKKK..WW..",
                "..KWKKRRRRKKWK..",
                "...KRRRRRRRRK...",
                "...KRKCKSRKRK...",
                "...KRKSssSKRK...",
                "..KRRKkkkkKRRK..",
                "..KRkkkkkkkkRK..",
                ".KkkkkkkkkkkkkK.",
                ".KkkYrrrrrrYkkK.",
                ".Kkk.KYYYYK.kkK.",
                "....KkkkkkkK....",
                "...KkkrrrrkkK...",
                "...Kkk....kkK...",
                "...KrrK..KrrK...",
                "...KkkK..KkkK...",
                "...KKK....KKK..."
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_naguzabara",
            label = "“紅霧の”ナグーザーバラ（真紅角の高位ドレイク頭領）",
            category = "npc",
            rows = listOf(
                ".RR..........RR.",
                ".KRK.KKKKKK.KRK.",
                "..KKwwwwwwwwKK..",
                "...KwwRRRRwwK...",
                "...KwPRKssRPwK..",
                "rr..KPPPPPPK..rr",
                "rrrKKkkkkkkKKrrr",
                ".rrKkkRRRRkkKrr.",
                "..KkkkRYYRkkkK..",
                "..KkkKYYYYKkkK..",
                "....KkkkkkkK....",
                "...KkkRRRRkkK...",
                "...Kkk....kkK...",
                "...KggK..KggK...",
                "...KkkK..KkkK...",
                "...KKK....KKK..."
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_lapyusaris",
            label = "幼公爵ラピュサリス（8歳の金髪エルフ少年公爵）",
            category = "npc",
            rows = listOf(
                "................",
                ".....KYYYYK.....",
                "....KYYYYYYK....",
                "..SSKYKCKCKYKSS.",
                "...KKKSSSSSKKK..",
                ".....KWWWWK.....",
                "....KBBBBBBK....",
                "...KBBWYYWBBK...",
                "...KBB.WW.BBK...",
                "....KKYYYYKK....",
                "....KBBBBBBK....",
                "....KWW..WWK....",
                "....KWW..WWK....",
                "....Kbb..bbK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_edward",
            label = "エドワード・ラトリッジ（黒燕尾服・白手袋の拳闘執事）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KggggggK....",
                "...KggggggggK...",
                "...KSKSSKSSSK...",
                "...KSSSSSSSSK...",
                "....KWWkkWWK....",
                "..KKkkWWWWkkKK..",
                ".KkkkkWkkWkkkkK.",
                ".KWWkkWWWWkkWWK.",
                "..KK.KkkkkK.KK..",
                "....KkkkkkkK....",
                "....Kkk..kkK....",
                "....Kkk..kkK....",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_mary",
            label = "侍女メアリー（メイドカチューシャ＆鉄甲の武闘派侍女）",
            category = "npc",
            rows = listOf(
                "....KWWWWWWK....",
                "...KWNNNNNNWK...",
                "..KNNNNNNNNNNK..",
                "..KNKSKSSKSKNK..",
                "..KNKSSSSSSKNK..",
                "...KkkWWWWkkK...",
                "..KkkkWWWWkkkK..",
                ".KGGkkWWWWkkGGK.",
                ".KGGkWWWWWWkGGK.",
                "..KKKWWWWWWKKK..",
                "...KkkWWWWkkK...",
                "..KkkkWWWWkkkK..",
                "....KWW..WWK....",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_karin",
            label = "カリン（導入1の幼なじみ・細剣フリッサの密偵少女）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK...P.",
                "....KNNMMNNK..P.",
                "...KNNNMMNNNK.P.",
                "...KNKSKSSKNK.P.",
                "...KNKSSSSSKKPP.",
                "....KmmWWmmK..Y.",
                "...KkkkkkkkkK...",
                "..KkkmmWWmmkkK..",
                "..Kkk.KYYK.kkK..",
                ".....KkkkkK.....",
                "....KkkkkkkK....",
                "....Kgg..ggK....",
                "...KNNK..KNNK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_beneas",
            label = "“死体収集家”ベネアス（美貌の狂気殺人鬼・魔動回転鋸）",
            category = "npc",
            rows = listOf(
                "....KKKKKKKK.PPP",
                "...KvvvvvvvvKPRP",
                "..KvvvvvvvvvvKPP",
                "..KvvPKRRKPvvKG.",
                "..KvvPPPPPPvvKG.",
                "..KvvKrrrrKvvKG.",
                "..KKkrrrrrrkKKG.",
                ".KkkkrrWWrrkkkK.",
                ".KkkkrRRRRrkkkK.",
                "..KK.KggggK.KK..",
                "....KkkkkkkK....",
                "...KkkrrrrkkK...",
                "...Kkk....kkK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_raychen",
            label = "“夜明けの魔女”レイチェン（若草色タビットの占い薬師）",
            category = "npc",
            rows = listOf(
                "...KKK....KKK...",
                "...KEEK..KEEK...",
                "...KEmK..KmEK...",
                "..KVVVVKKKKVVK..",
                ".KVVVVVVVVVVVVK.",
                "..KVEKEEEEKEVK..",
                "..KVEEESSEEEVK..",
                "...KeeeeeeeeK.CC",
                "..KeeYYYYYYeeKCC",
                "..KeeKeeeeKeeK..",
                "....KeeeeeeK....",
                "...KeeYYYYeeK...",
                "....KEEEEEEK....",
                "....KEE..EEK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_corty",
            label = "毒舌メイド・コーティ（青髪ルーンフォークのメイド少女）",
            category = "npc",
            rows = listOf(
                "..YY.KWWWWK.YY..",
                "..KYKCCCCCCKYK..",
                "...KCCCCCCCCK...",
                "...KCKSKSSKCK...",
                "...KCKSSSSSCK...",
                "....KkkWWkkK....",
                "...KkkkWWkkkK...",
                "..KkkWWWWWWkkK..",
                "..KkkWWWWWWkkK..",
                "...KKWWWWWWKK...",
                "...KkkWWWWkkK...",
                "..KkkkWWWWkkkK..",
                "....KWW..WWK....",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_uld",
            label = "“監守長”ウルド（シルクハット＆執事服の白タビット奴隷商）",
            category = "npc",
            rows = listOf(
                "..KK..KKKK..KK..",
                "..KWKKkkkkKKWK..",
                "..KWKkkkkkkKWK..",
                "..KWWKKKKKKWWK..",
                "...KWWWWWWWWK...",
                "..KWWKRRRRKWWK..",
                "..KWWWWSSWWWWK..",
                "...KkkWWWWkkK...",
                "..KkkkWrrWkkkK..",
                "..KkkKYYYYKkkK..",
                "....KkkkkkkK....",
                "....Kkk..kkK....",
                "....KWW..WWK....",
                "....Kkk..kkK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_yourelhe",
            label = "“奈落憑き”ヨウレルヘ（ゴーグル＆魔動銃テンペストのエルフ）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KwwwwwwK....",
                "...KyCCCCCCyK...",
                ".SSKwCKKKKCwKSS.",
                "..KK.KSSSSSK.KK.",
                "....KbbbbbbK.KKK",
                "...KbbWWWWbbKGGG",
                "..KbbbWWWWbbbKCC",
                "..Kbb.KyyK.bbKK.",
                ".....KbbbbK.....",
                "....KbbbbbbK....",
                "....Kgg..ggK....",
                "...KNNK..KNNK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_tiera",
            label = "“元雷帝”ティエラ（角と管理人エプロンの元伝説冒険者）",
            category = "npc",
            rows = listOf(
                "..WW..KKKK..WW..",
                "..KWKKYYYYKKWK..",
                "...KYYYYYYYYK...",
                "...KYKCKSCKYK...",
                "...KYKSSSSSKYK..",
                "....KbbWWbbK....",
                "...KbbWWWWbbK...",
                "..KbbWWWWWWbbK..",
                "..KbbWWWWWWbbK..",
                "...KKWWWWWWKK...",
                "....KbbWWbbK....",
                "...KbbbWWbbbK...",
                "....Kgg..ggK....",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_ionis",
            label = "“聖銀の盟主”イオニス（銀髪コートの聖銀同盟代表）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KwwwwwwK....",
                "...KwwwwwwwwK...",
                "...KwKSKSSKwK...",
                "...K.KSSSSSK.K..",
                "....KggWWggK....",
                "..KKgggYYgggKK..",
                ".KggggWYYWggggK.",
                ".Kgg.KGGGGK.ggK.",
                "....KggggggK....",
                "...KggggggggK...",
                "...Kgg....ggK...",
                "...KkkK..KkkK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_claude",
            label = "クロード（獣耳の流民街リカント少年リーダー）",
            category = "npc",
            rows = listOf(
                "..KKK......KKK..",
                "..KttK.KK.KttK..",
                "...KttttttttK...",
                "...KtKSKSSKtK...",
                "....KSSSSSSK....",
                "....KAAAAAAK....",
                "...KAANNNNAAK...",
                "...KAAeAAeAAK...",
                "....KNNNNNNK....",
                "....KggggggK....",
                "....Kgg..ggK....",
                "....Kss..ssK....",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_walter",
            label = "“麻薬王”ワルター（紫煙パイプと豪奢コートのコボルド首領）",
            category = "npc",
            rows = listOf(
                "................",
                "..KKK......KKK..",
                ".KnnnKKKKKKnnnK.",
                ".KnKttttttttKnK.",
                "..KttKttKttttKVV",
                "..KttttKKttttK.V",
                "...KtttKKtttKVV.",
                "..KKvvvvvvvvKK..",
                ".KvvYvvvvvvYvvK.",
                ".Kvv.KYYYYK.vvK.",
                "....KvvvvvvK....",
                "....Kkk..kkK....",
                "...KttK..KttK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_matthew",
            label = "“大船長”マシュー（船長帽と白髭の96歳長老）",
            category = "npc",
            rows = listOf(
                "....KKKKKKKK....",
                "...KbbbbbbbbK...",
                "..KbbYYYYYYbbK..",
                "...KwwwwwwwwK...",
                "...KSKSSKSSSK...",
                "...KwwwwwwwwK...",
                "....KwwwwwwK....",
                "..KKbbbbbbbbKK..",
                ".KbbYbbbbbbYbbK.",
                ".Kbb.KYYYYK.bbK.",
                "....KbbbbbbK....",
                "....Kbb..bbK....",
                "...KggK..KggK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vc_totony",
            label = "店主トトニー（酒場〈死にたがりの亡者亭〉主人）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KrrrrrrK....",
                "...KNNNNNNNNK...",
                "...KSKSSKSSSK...",
                "...KSSnnnnSSK...",
                "....KNNNNNNK..YY",
                "...KAAWWWWAAK.YW",
                "..KAAWWWWWWAAKYY",
                "..KAAWWWWWWAAK..",
                "...KKWWWWWWKK...",
                "....KNNNNNNK....",
                "....Kgg..ggK....",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "vc_fellow_task",
            label = "タスク（ヴァイスシティ16歳守護剣士フェロー）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK...P.",
                "....KNNNNNNK..P.",
                "...KNNNNNNNNK.P.",
                "...KNKSKSSKNK.P.",
                "....KSSSSSSK.PP.",
                "...KKBBBBBBKK.Y.",
                ".GGKBBBBBBBBK...",
                "GGYKBBYYYYBBK...",
                "GGGKBBBBBBBBK...",
                ".GG.KNNNNNNK....",
                "....KbbbbbbK....",
                "....Kbb..bbK....",
                "...KNNK..KNNK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "vc_fellow_nail",
            label = "ネイル（ヴァイスシティ16歳ライフォス少女神官）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK..Y..",
                "....KWWWWWWKYYY.",
                "...KWYYYYYYWK.Y.",
                "...KYKSKSSKYK.N.",
                "...KYKSSSSSKYK.N",
                "....KWWYYWWK..N.",
                "...KWWWWWWWWK.N.",
                "..KWWCCYYCCWWKN.",
                "..KWW..YY..WWK..",
                "....KWWWWWWWWK..",
                "...KWWYYYYYYWWK.",
                "...KWWWWWWWWWWK.",
                "....KCC....CCK..",
                "....KNNK..KNNK..",
                "....KKK....KKK..",
                "................"
            )
        ),

        // =====================================================================
        // 2. 『冒険の国グランゼール』主要NPC＆シナリオ登場人物（イラスト準拠）
        // =====================================================================
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_joel_ii",
            label = "“やり手王”ジョエルⅡ世（金冠と青金礼装の若き国王）",
            category = "npc",
            rows = listOf(
                "....KYK..KYK....",
                "...KYYYYYYYYK...",
                "...KNNNNNNNNK...",
                "...KSKSSKSSSK...",
                "...KSSSSSSSSK...",
                "..KKBBBBBBBBKK..",
                ".KrrBBYYYYBBrrK.",
                ".KrrBBYWWYBBrrK.",
                ".Krr.KYYYYK.rrK.",
                "....KBBBBBBK....",
                "...KBBYYYYBBK...",
                "...KWW....WWK...",
                "...KbbK..KbbK...",
                "...KyyK..KyyK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_lena",
            label = "“冒険姫”レナ（ティアラと冒険マントの活発な王妹）",
            category = "npc",
            rows = listOf(
                ".....KYYYYK.....",
                "....KNNNNNNK....",
                "...KNNNNNNNNK...",
                "..KNKSKSSKSKNK..",
                "..KNKSSSSSSKNK..",
                "...KRRWWWWWRRK..",
                "..KRRMMMMMMRRK..",
                "..KRMYYYYYYMRK..",
                "...KKMMMMMMKK...",
                "...KMMMMMMMMK...",
                "..KMMWWWWWWMMK..",
                "....KWW..WWK....",
                "...KNNK..KNNK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_rosalia",
            label = "“見守り手”ローサリア（白角・星紋鎧のナイトメア英雄）",
            category = "npc",
            rows = listOf(
                "..YY..KKKK..YY..",
                "..KYKKWWWWKKYK..",
                "...KWWWWWWWWK...",
                "...KWKCKSCKWK...",
                "...KWKSSSSSKWK..",
                "..KKGGGGGGGGKK..",
                ".KbbGGYYYYGGbbK.",
                ".KbbGGYCCYGGbbK.",
                ".Kbb.KYYYYK.bbK.",
                "....KGGGGGGK....",
                "...KGGWWWWGGK...",
                "....KGG..GGK....",
                "...KGGK..KGGK...",
                "...KbbK..KbbK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_hopt",
            label = "“裁きの耳”ホプト（黒法服のタビット最高裁判官）",
            category = "npc",
            rows = listOf(
                "...KKK....KKK...",
                "...KWWK..KWWK...",
                "...KWMK..KMWK...",
                "...KWWKKKKWWK...",
                "...KWWWWWWWWK...",
                "..KWWKkkkkKWWK..",
                "..KWWWWSSWWWWK..",
                "...KkkWWWWkkK...",
                "..KkkkWYYWkkkK..",
                "..KkkkWWWWkkkK..",
                "...KkkkkkkkkK...",
                "...KkkYYYYkkK...",
                "....KWWWWWWK....",
                "....Kkk..kkK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_zawar",
            label = "“迷宮鑑定人”ザワー（モノクルと白金髭の老ドワーフ出納長）",
            category = "npc",
            rows = listOf(
                "................",
                "....KKKKKKKK....",
                "...KvvvvvvvvK...",
                "...KwwwwwwwwK...",
                "...KSKSSYCYK....",
                "...KwwwwwwwwK...",
                "..KKwwwwwwwwKK..",
                ".KvvwwYYYYwwvvK.",
                ".KvvYvvvvvvYvvK.",
                ".Kvv.KYYYYK.vvK.",
                "....KvvvvvvK....",
                "...KvvYYYYvvK...",
                "...Kgg....ggK...",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_alistair",
            label = "“金の象”アリスター（黄金ガウンの大商会会頭）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KNNNNNNK....",
                "...KNNNNNNNNK...",
                "...KSKSSKSSSK...",
                "...KSSNNNNSSK...",
                "..KKYYYYYYYYKK..",
                ".KrrYYWWWWYYrrK.",
                ".KrrYYWCCWYYrrK.",
                ".KrrYYYYYYYYrrK.",
                "..KKyyyyyyyyKK..",
                "...KyyyyyyyyK...",
                "...Krr....rrK...",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_jorg",
            label = "“鋼の象”ヨルグ（ゴーグルと赤銅髭の伝説ドワーフ鍛冶長）",
            category = "npc",
            rows = listOf(
                "................",
                "....KKKKKKKK.GGG",
                "...KyCCCCCCyKGGG",
                "...KOOOOOOOOK.N.",
                "...KSKSSKSSSK.N.",
                "...KOOOOOOOOK.N.",
                "..KKOOOOOOOOK.N.",
                ".KssNNNNNNNNssKN",
                ".KssNNNNNNNNssK.",
                "..KK.KyyyyK.KK..",
                "....KNNNNNNK....",
                "...KggggggggK...",
                "...Kgg....ggK...",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_fatima",
            label = "“石の象”ファティマ（黒紫ヴェールと白角の遺跡ギルド長）",
            category = "npc",
            rows = listOf(
                "..WW..KKKK..WW..",
                "..KWKKvvvvKKWK..",
                "...KvvYYYYvvK...",
                "..KvvPKRRKPvvK..",
                "..KvvPPPPPPvvK..",
                "...KvvYYYYvvK...",
                "..KKvvvvvvvvKK..",
                ".KvvYkkkkkkYvvK.",
                ".Kvv.KYYYYK.vvK.",
                "....KkkkkkkK....",
                "...KvvvvvvvvK...",
                "...KvvY..YvvK...",
                "....Kkk..kkK....",
                "...KvvK..KvvK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_alice",
            label = "“機巧象の娘”アリス（真鍮ゴーグル＆ツインテ白衣の14歳天才少女）",
            category = "npc",
            rows = listOf(
                "..OO.KKKKKK.OO..",
                ".KOOKyCCCCyKOOK.",
                ".KOKOOOOOOOOKOK.",
                "..K.KSKSSKSK.K..",
                "....KSSSSSSK..GG",
                "....KWWBBWWK..G.",
                "...KWWBBBBWWK.G.",
                "..KWWWBBBBWWWKG.",
                "..KWW.KYYK.WWK..",
                "....KWWWWWWK....",
                "...KWWBBBBWWK...",
                "....Kss..ssK....",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_jacqueline",
            label = "ジャクリーン・シールズ（〈女神の微笑み亭〉青リボン受付嬢）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KNNNNNNK....",
                "...KNNNNNNNNK...",
                "..KNKSKSSKSKNK..",
                "..KNKSSSSSSKNK..",
                "....KWWMMWWK....",
                "...KBBWWWWBBK...",
                "..KBBBWWWWBBBK..",
                "..KBB.KYYK.BBK..",
                "....KBBBBBBK....",
                "...KBBWWWWBBK...",
                "...KBBBBBBBBK...",
                "....KSS..SSK....",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_yara",
            label = "“女神のごとき”ヤーラ（〈女神の微笑み亭〉エルフ総支部長）",
            category = "npc",
            rows = listOf(
                ".....KYYYYK.....",
                "....KYYYYYYK....",
                "...KYYYYYYYYK...",
                ".SSKYKEKKSKYKSS.",
                "..KKYKSSSSSKYK..",
                "...KYKWWWWKYK...",
                "...KWWEEEEWWK...",
                "..KWWEYYYYEEWK..",
                "..KWWEEWWEEWWK..",
                "....KYYYYYYK....",
                "...KWWEEEEWWK...",
                "..KWWWWEEWWWWK..",
                "....KWW..WWK....",
                "...KEEK..KEEK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_anna",
            label = "“地上の道しるべ”アンナ（星冠のハルーラ神殿エルフ神官長）",
            category = "npc",
            rows = listOf(
                ".....KYYYYK..C..",
                "....KWCCCCWKCCC.",
                "...KYYYYYYYYK.C.",
                ".SSKYKCKKSKYK.N.",
                "..KKYKSSSSSKYK.N",
                "....KWWCCWWK..N.",
                "...KWWWWWWWWK.N.",
                "..KWWCCYYCCWWKN.",
                "..KWW..YY..WWK..",
                "....KWWWWWWWWK..",
                "...KWWCCCCCCWWK.",
                "...KWWWWWWWWWWK.",
                "....KCC....CCK..",
                "....KWWK..KWWK..",
                "....KKK....KKK..",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_dora",
            label = "“笑う鉄塊”ドーラ（重鎧で豪快に笑うドワーフ女支部長）",
            category = "npc",
            rows = listOf(
                "................",
                "....KKKKKKKK....",
                "...KRRRRRRRRK...",
                "..KRRGGGGGGGRRK.",
                "..KRKSKSSKSSKRK.",
                "...KKSSSSSSKK...",
                "..KKGGGGGGGGKK..",
                ".KGGGGYYYYGGGGK.",
                ".KGGG.GGGG.GGGK.",
                "..KK.KyyyyK.KK..",
                "...KGGGGGGGGK...",
                "...KGGG..GGGK...",
                "...KggK..KggK...",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_graf",
            label = "“心配性”グラーフ（熊系リカントの王城近衛騎士団長）",
            category = "npc",
            rows = listOf(
                "..KKK......KKK..",
                ".KnnnKKKKKKnnnK.",
                ".KnnnnnnnnnnnnK.",
                "..KnnKnnKnnnnK..",
                "..KnnnnKKnnnnK..",
                "...KnnnSSnnnK...",
                "..KKGGGGGGGGKK..",
                ".KbbGGYYYYGGbbK.",
                ".KbbGGGGGGGGbbK.",
                "..KK.KYYYYK.KK..",
                "...KGGGGGGGGK...",
                "...KGGG..GGGK...",
                "...KggK..KggK...",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_yunifia",
            label = "“雲居の月”ユニフィア（狐耳リカント・桜衣の女主人）",
            category = "npc",
            rows = listOf(
                "..KK........KK..",
                ".KOOK.KKKK.KOOK.",
                ".KOWKOOOOOOKWOK.",
                "..KOOOOOOOOOOK..",
                "..KOKSKSSKSKOK..",
                "...KSSSSSSSSK...",
                "...KMMWWWWMMK...",
                "..KMMMMWWMMMMK..",
                ".KMMmmRRRRmmMMK.",
                "..KKKRRRRRRKKK..",
                "...KMMMMMMMMK...",
                "...KMMm..mMMK...",
                "....KWW..WWK....",
                "...KrrK..KrrK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_daytona",
            label = "“ミセス・ブラック”デイトナ（漆黒ドレスの高級ギルド女主人）",
            category = "npc",
            rows = listOf(
                "...KKKKKKKKKK...",
                "..KkkkkkkkkkkK..",
                "...KYYYYYYYYK...",
                ".SSKYKVKKSKYKSS.",
                "..KKYKSSSSSKYK..",
                "....KkkYYkkK....",
                "...KkkkkkkkkK...",
                "..KkkkYYYYkkkK..",
                "..Kkk.KkkK.kkK..",
                "....KkkkkkkK....",
                "...KkkkkkkkkK...",
                "..KkkkkrrkkkkK..",
                "...KkkkkkkkkK...",
                "....Kkk..kkK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_susan",
            label = "スーザン・ハミル（眼鏡と魔道書のルーンフォーク図書館司書）",
            category = "npc",
            rows = listOf(
                "..CC.KKKKKK.CC..",
                "..KCKwwwwwwKCK..",
                "...KwwwwwwwwK...",
                "...KwGCKKCGwK...",
                "...KwKSSSSSKwK..",
                "....KbbWWbbK....",
                "...KbbbWWbbbKRR.",
                "..KbbbbYYbbbbKRY",
                "..Kbb.KbbK.bbKRR",
                "....KbbbbbbK....",
                "...KbbbbbbbbK...",
                "....KWW..WWK....",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_grz_guard",
            label = "トーマス／ショーン（グランゼール中央衛士隊）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KBBBBBBK..P.",
                "...KGGGGGGGGK.P.",
                "...KGSKSSKSGK.P.",
                "...KGSSSSSSGKPP.",
                "....KGGGGGGK..Y.",
                "..KKbbbbbbbbKK..",
                ".KbbGGYYYYGGbbK.",
                ".KbbGGGGGGGGbbK.",
                "..KK.KyyyyK.KK..",
                "....KbbbbbbK....",
                "....Kgg..ggK....",
                "...KGGK..KGGK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),

        // =====================================================================
        // 3. 『ルールブックDX』アルフレイム大陸全土の各国王・重鎮・宿敵NPC
        // =====================================================================
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_donon_iv",
            label = "“黒鉄大砲”ドノンⅣ世（ラージャハ帝国の黒鉄鎧ドワーフ皇帝）",
            category = "npc",
            rows = listOf(
                "................",
                "...KYK.YY.KYK...",
                "...KkkkkkkkkK...",
                "...KkkGGGGkkK...",
                "...KtKttKtttK...",
                "..KnnnnnnnnnnK..",
                "..KnnnnnnnnnnK..",
                ".KKkkkkkkkkkkKK.",
                "KrrkkYYYYYYkkrrK",
                "KrrkKYYYYYYKkrrK",
                ".KK.KkkkkkkK.KK.",
                "...KkkkkkkkkK...",
                "...Kkkk..kkkK...",
                "...KggK..KggK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_vanderken_magnus",
            label = "“大魔導公”ヴァンデルケン（ユーシズ魔導公国のエルフ女君主）",
            category = "npc",
            rows = listOf(
                "....KYKCCKYK....",
                "...KYYYYYYYYK.C.",
                "...KwwwwwwwwKCCC",
                ".SSKwKCKKSKwK.C.",
                "..KKwKSSSSSKwKN.",
                "...KbbbbbbbbK.N.",
                "..KbbCCYYCCbbKN.",
                ".KbbbCbbbbCbbbKN",
                ".Kbb.KYYYYK.bbK.",
                "....KbbbbbbK....",
                "...KbbCCCCbbK...",
                "..KbbbbbbbbbbK..",
                "...KbbbbbbbbK...",
                "....Kbb..bbK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_yekyura",
            label = "“お手玉女王”イェキュラ（マカジャハット王国のナイトメア女王）",
            category = "npc",
            rows = listOf(
                "..WW.KYMMYK.WW..",
                "..KWKYYYYYYKWK..",
                "...KvvvvvvvvK...",
                "..KvKSMKKSMSvK..",
                "..KvKSSSSSSKvK..",
                "...KmmYYYYmmK...",
                "..KmmmmmmmmmmK..",
                ".KmmYYmmmmYYmmK.",
                ".Kmm.KYYYYK.mmK.",
                "....KmmmmmmK....",
                "...KmmYYYYmmK...",
                "..KmmmmmmmmmmK..",
                "...Kvv....vvK...",
                "...KmmK..KmmK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_weiss_harves",
            label = "“導きの王”ヴァイス・ハーヴェス（港湾王国の若き開明王）",
            category = "npc",
            rows = listOf(
                "....KYK..KYK....",
                "...KYYYYYYYYK...",
                "...KttttttttK...",
                "...KSKSSKSSSK...",
                "...KSSSSSSSSK...",
                "..KKccccccccKK..",
                ".KWWccYYYYccWWK.",
                ".KWWccWWWWccWWK.",
                ".KWW.KYYYYK.WWK.",
                "....KccccccK....",
                "...KccWWWWccK...",
                "....KWW..WWK....",
                "...KbbK..KbbK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_gautier",
            label = "“鉄鋼総裁”ゴーティエ（キングスレイ鉄鋼共和国総裁）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KwwwwwwK....",
                "...KggggggggK...",
                "...KSKSSKSSSK...",
                "...KSSwwwwSSK...",
                "....KWWrrWWK....",
                "..KKkkkWWkkkKK..",
                ".KkkkkWyyWkkkkK.",
                ".Kkk.KyyyyK.kkK.",
                "....KkkkkkkK....",
                "...KkkkkkkkkK...",
                "....Kgg..ggK....",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_dark_dwarf_smith",
            label = "“黒炎の秘鍛冶”ダークドワーフの鍛冶師（黒肌・白髭・イグニダイト炎）",
            category = "npc",
            rows = listOf(
                "................",
                "....KKKKKKKK.OO.",
                "...KwwwwwwwwKORO",
                "...KDDDDDDDDKOO.",
                "...KDRKDDKRDK.N.",
                "..KwwwwwwwwwwKN.",
                "..KwwwwwwwwwwKN.",
                ".KKkkkkkkkkkkKK.",
                ".KDDkkOOOOkkDDK.",
                "..KK.KRRRRK.KK..",
                "...KkkkkkkkkK...",
                "...Krrr..rrrK...",
                "...KggK..KggK...",
                "...KKKK..KKKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_falfa_fresia",
            label = "“巫女花”ファルファ／チェナッカ（花冠のメリア巫女・語り部）",
            category = "npc",
            rows = listOf(
                "...MM.KYYK.MM...",
                "..KMMMEEEEMMMK..",
                "..KEEEEEEEEEEK..",
                "..KEKSEKKSEKEK..",
                "...KSSSSSSSSK...",
                "....KWWEEWWK....",
                "...KWWEEEEWWK...",
                "..KWWEMMMMEWWK..",
                "..KWW.EEEE.WWK..",
                "....KEEEEEEK....",
                "...KWWEWWEEWWK..",
                "...KEEEEEEEEK...",
                "....KEE..EEK....",
                "...KEEK..KEEK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_luna_arshonia",
            label = "“紅の獅子姫”ルゥナ（獅子耳リカント・真紅甲冑の姫騎士）",
            category = "npc",
            rows = listOf(
                "..KKK......KKK..",
                ".KYYK.KKKK.KYYK.",
                ".KYYYYYYYYYYYYK.",
                "..KYYKSKSSKYYK..",
                "..KYYKSSSSSKYYK.",
                "...KKRRRRRRKK.P.",
                "..KRRRRRRRRRRKP.",
                ".KRRYYRRRRYYRRKP",
                ".KRR.KYYYYK.RRK.",
                "....KRRRRRRK....",
                "...KRRYYYYRRK...",
                "....KGG..GGK....",
                "...KRRK..KRRK...",
                "...KyyK..KyyK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_garnet_lildraken",
            label = "“車窓描く”ガーネット／ギザリ（リルドラケンの女画家・案内人）",
            category = "npc",
            rows = listOf(
                "..YY.KKKKKK.YY..",
                "..KYKrrrrrrKYK..",
                "...KLLLLLLLLK...",
                "..KLLYKSSKYLLK..",
                "...KLLLLLLLLK...",
                ".OO.KWWBBWWK.OO.",
                "OOOKBBBBBBBBKOOO",
                ".OOKBBYYYYBBKOO.",
                "...KBB.KK.BBK...",
                "....KLLLLLLK....",
                "...KLLBBBBLLK...",
                "...KLLL..LLLK...",
                "...KLLK..KLLK...",
                "..KYYK....KYYK..",
                "..KKK......KKK..",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_gyorn_drexler",
            label = "“竜提督”ギョルン（海軍提督帽の蒼鱗リルドラケン司令官）",
            category = "npc",
            rows = listOf(
                "..YY.KKKKKK.YY..",
                "..KYKWWWWWWKYK..",
                "...KbbYYYYbbK...",
                "..KccYKSSKYccK..",
                "..KccccccccccK..",
                "bb.KWWYYYYWWK.bb",
                "bbbKbbbbbbbbKbbb",
                ".bbKbbYYYYbbKbb.",
                "...KbbbbbbbbK...",
                "....KYYYYYYK....",
                "...KbbbbbbbbK...",
                "...Kccc..cccK...",
                "...KbbK..KbbK...",
                "..KkkK....KkkK..",
                "..KKK......KKK..",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_hadolka_gadgaris",
            label = "“鉄血のギルド長”ハドルカ（歴戦の老ドワーフ冒険者ギルド総長）",
            category = "npc",
            rows = listOf(
                "................",
                "....KKKKKKKK....",
                "...KwwwwwwwwK...",
                "...KwKKKKsswK...",
                "...KSKSSKSSSK...",
                "..KwwwwwwwwwwK..",
                "..KwwwwwwwwwwK..",
                ".KKbbbbbbbbbbKK.",
                "KrrbbYYYYYYbbrrK",
                "Krr.KYYYYYYK.rrK",
                "....KGGGGGGK....",
                "...KGGGGGGGGK...",
                "...KGGG..GGGK...",
                "...KkkK..KkkK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_wanagiska",
            label = "“夜の目の狼”ワナギスカ（金瞳の灰狼リカント・奈落の壁守人頭）",
            category = "npc",
            rows = listOf(
                "..KK........KK..",
                ".KggK.KKKK.KggK.",
                ".KggggggggggggK.",
                "..KggYggYggggK..",
                "..KggggKKggggK..",
                "...KgggwwgggK...",
                "..KKkkkkkkkkKK..",
                ".KggkkGGGGkkggK.",
                ".KggkGGGGGGkggK.",
                "..KK.KyyyyK.KK..",
                "....KkkkkkkK....",
                "....Kgg..ggK....",
                "...KggK..KggK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_matyas_hipsthal",
            label = "“伊達男”マティアーシュ（羽根帽子と洒落た商協服の評議員）",
            category = "npc",
            rows = listOf(
                "..RR.KKKKKK.....",
                "...RRKvvvvvvK...",
                "..KKKKKKKKKKKK..",
                "....KNNNNNNK....",
                "....KSKSSKSSK...",
                "....KSSSSSSSK...",
                "...KvvWWWWvvK...",
                "..KvvvWYYWvvvK..",
                "..Kvv.KYYK.vvK..",
                "....KvvvvvvK....",
                "...KvvYYYYvvK...",
                "....KWW..WWK....",
                "...KNNK..KNNK...",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_matti_leprechaun",
            label = "“素材研究者”マッティ（拡大ゴーグルと錬金薬瓶のレプラカーン）",
            category = "npc",
            rows = listOf(
                "................",
                ".....KKKKKK.....",
                "....KNNNNNNK....",
                "...KyCCCCCCyK...",
                "...KSCKKKCSK..E.",
                "....KSSSSSSK.EEE",
                "....KeeeeeeK.EE.",
                "...KeeWWWWeeK...",
                "...KeeWYYWeeK...",
                "....KNNNNNNK....",
                "....KeeeeeeK....",
                "....Kgg..ggK....",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_gavril_tiens",
            label = "“最強のティエンス騎士”ガブリル（額の宝玉と白銀鎧の守護騎士）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK...P.",
                "....KbbbbbbK..P.",
                "...KbbbCCbbbK.P.",
                "...KSKSSKSSSK.P.",
                "...KSSSSSSSSKPP.",
                "..KKGGGGGGGGKKY.",
                ".KWWGGCCCCGGWWK.",
                ".KWWGGGGGGGGWWK.",
                "..KK.KYYYYK.KK..",
                "....KGGGGGGK....",
                "...KGGWWWWGGK...",
                "....KGG..GGK....",
                "...KGGK..KGGK...",
                "...KbbK..KbbK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_lidiya_duchess",
            label = "“導きの女公王”リジヤ（白毛皮マントと聖鉄冠の少女公王）",
            category = "npc",
            rows = listOf(
                ".....KGGGGK.....",
                "....KYYYYYYK....",
                "...KYYYYYYYYK...",
                "..KYKCKSSKCKYK..",
                "..KYKSSSSSSKYK..",
                "..KWWWWWWWWWWK..",
                ".KWWBBBBBBBBWWK.",
                ".KWWBBYYYYBBWWK.",
                "..KKBBBBBBBBKK..",
                "...KBBBBBBBBK...",
                "..KBBWWWWWWBBK..",
                "....KWW..WWK....",
                "...KbbK..KbbK...",
                "...KWWK..KWWK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_lukasz_revenant",
            label = "“蘇りし悪夢王”ルカーシュ（髑髏城のハイレブナント王）",
            category = "npc",
            rows = listOf(
                "...KYK.YY.KYK...",
                "...KYYYYYYYYK...",
                "...KwwwwwwwwK...",
                "...KPKRRKRRPK...",
                "...KPPPPPPPPK...",
                "..KKrrrrrrrrKK..",
                ".KrrkkkkkkkkrrK.",
                ".KrrkkRRRRkkrrK.",
                ".Krr.KGGGGK.rrK.",
                "....KkkkkkkK....",
                "...KkkrrrrkkK...",
                "...KkkkkkkkkK...",
                "....Kgg..ggK....",
                "...KkkK..KkkK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_zegan_demonlord",
            label = "“魔王”ゼガン／ディアボロ黒幕（漆黒冠と魔神外套の宿敵）",
            category = "npc",
            rows = listOf(
                ".RR..KYvvYK..RR.",
                ".KRKKvvvvvvKKRK.",
                "..KKkkkkkkkkKK..",
                "...KskRRKRRksK..",
                "...KssssssssK...",
                "..KKvvvvvvvvKK..",
                ".KrrkkkkkkkkrrK.",
                ".KrrkkVVVVkkrrK.",
                ".Krr.KYYYYK.rrK.",
                "....KkkkkkkK....",
                "...KkkvvvvkkK...",
                "..KkkkkkkkkkkK..",
                "....Kkk..kkK....",
                "...KrrK..KrrK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_labyrinth_guide",
            label = "迷宮の案内人（魔剣〈欠片喰らい〉の黄金化身）",
            category = "npc",
            rows = listOf(
                ".......YY.......",
                "......KYYK......",
                ".....KYCCYK.....",
                "....KYYYYYYK....",
                "...KYKCCCCKYK...",
                "...KCCCCCCCCK...",
                "..KKYYYYYYYYKK..",
                ".KYYCCCCCCCCYYK.",
                ".KYYCCYYYYCCYYK.",
                "..KK.KYYYYK.KK..",
                ".....KCCCCK.....",
                "....KYYYYYYK....",
                ".....KCCCCK.....",
                "......KYYK......",
                ".......KK.......",
                "................"
            )
        ),
        PixelArtIconRenderer.PixelSpriteSpec(
            id = "npc_homunculus_maria",
            label = "“灼光”のマリア／迷宮ホムンクルス（赤髪の人造守護者）",
            category = "npc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KRRRRRRK....",
                "...KRRRRRRRRK...",
                "..KRKPKYYKPKRK..",
                "..KRKPPPPPPKRK..",
                "....KWWCCWWK....",
                "...KWWCCCCWWK...",
                "..KWWCYYYYCWWK..",
                "..KWW.KYYK.WWK..",
                "....KWWWWWWK....",
                "...KWWCCCCWWK...",
                "....KPP..PPK....",
                "...KWWK..KWWK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        )
    )

    // DB内の全93名 WorldNpc ID → 専用または最適合ドット絵ID の完全マッピング
    private val DIRECT_NPC_ID_MAP: Map<String, String> = mapOf(
        // ヴァイスシティ全19名
        "npc_vc_yuinie" to "npc_vc_yuinie",
        "npc_vc_cesare" to "npc_vc_cesare",
        "npc_vc_teresa" to "npc_vc_teresa",
        "npc_vc_naguzabara" to "npc_vc_naguzabara",
        "npc_vc_lapyusaris" to "npc_vc_lapyusaris",
        "npc_vc_edward" to "npc_vc_edward",
        "npc_vc_mary" to "npc_vc_mary",
        "npc_vc_karin" to "npc_vc_karin",
        "npc_vc_beneas" to "npc_vc_beneas",
        "npc_vc_raychen" to "npc_vc_raychen",
        "npc_vc_corty" to "npc_vc_corty",
        "npc_vc_uld" to "npc_vc_uld",
        "npc_vc_yourelhe" to "npc_vc_yourelhe",
        "npc_vc_tiera" to "npc_vc_tiera",
        "npc_vc_ionis" to "npc_vc_ionis",
        "npc_vc_claude" to "npc_vc_claude",
        "npc_vc_walter" to "npc_vc_walter",
        "npc_vc_matthew" to "npc_vc_matthew",
        "npc_vc_totony" to "npc_vc_totony",

        // 冒険の国グランゼール全39名
        "npc_grz_joel_ii" to "npc_grz_joel_ii",
        "npc_grz_lena" to "npc_grz_lena",
        "npc_grz_rosalia" to "npc_grz_rosalia",
        "npc_grz_hopt" to "npc_grz_hopt",
        "npc_grz_zawar" to "npc_grz_zawar",
        "npc_grz_alistair" to "npc_grz_alistair",
        "npc_grz_jorg" to "npc_grz_jorg",
        "npc_grz_fatima" to "npc_grz_fatima",
        "npc_grz_alice" to "npc_grz_alice",
        "npc_grz_jacqueline" to "npc_grz_jacqueline",
        "npc_grz_yara" to "npc_grz_yara",
        "npc_grz_anna" to "npc_grz_anna",
        "npc_grz_dora" to "npc_grz_dora",
        "npc_grz_graf" to "npc_grz_graf",
        "npc_grz_yunifia" to "npc_grz_yunifia",
        "npc_grz_daytona" to "npc_grz_daytona",
        "npc_grz_susan" to "npc_grz_susan",
        "npc_grz_thomas" to "npc_grz_guard",
        "npc_grz_shawn" to "npc_grz_guard",
        "npc_grz_eunos" to "pc_priest",
        "npc_grz_orson" to "pc_priest",
        "npc_grz_mugar" to "npc_grz_zawar",
        "npc_grz_henry" to "npc_vc_ionis",
        "npc_grz_zinzabert" to "vc_fellow_task",
        "npc_grz_cattleya" to "npc_grz_yara",
        "npc_grz_cornwood" to "npc_grz_dora",
        "npc_grz_dr_zee" to "npc_matyas_hipsthal",
        "npc_grz_elaior" to "npc_gautier",
        "npc_grz_garun" to "npc_vc_naguzabara",
        "npc_grz_gizari" to "npc_garnet_lildraken",
        "npc_grz_hyde" to "pc_nightmare",
        "npc_grz_istabreeze" to "npc_hadolka_gadgaris",
        "npc_grz_kuriko" to "pc_runefolk",
        "npc_grz_madison" to "npc_vc_claude",
        "npc_grz_nasca_nine" to "npc_grz_susan",
        "npc_grz_orca" to "npc_vc_raychen",
        "npc_grz_rubert" to "npc_grz_hopt",
        "npc_grz_amizar" to "pc_scout",

        // ルールブックDX アルフレイム大陸全35名
        "npc_donon_iv" to "npc_donon_iv",
        "npc_vanderken_magnus" to "npc_vanderken_magnus",
        "npc_yekyura" to "npc_yekyura",
        "npc_weiss_harves" to "npc_weiss_harves",
        "npc_iris_harves" to "npc_grz_lena",
        "npc_lennard_highrizer" to "pc_warleader",
        "npc_gautier" to "npc_gautier",
        "npc_circe_lancaster" to "pc_mage",
        "npc_dulgrock_sunbeard" to "npc_grz_jorg",
        "npc_dark_dwarf_smith" to "npc_dark_dwarf_smith",
        "npc_falfa_fresia" to "npc_falfa_fresia",
        "npc_chenakka" to "npc_falfa_fresia",
        "npc_luna_arshonia" to "npc_luna_arshonia",
        "npc_miniel" to "npc_grz_yara",
        "npc_garnet" to "npc_garnet_lildraken",
        "npc_ameed_tuban" to "npc_grz_alistair",
        "npc_demian" to "npc_zegan_demonlord",
        "npc_albrecht_ashenshield" to "npc_hadolka_gadgaris",
        "npc_vii_gared" to "npc_wanagiska",
        "npc_matyas_hipsthal" to "npc_matyas_hipsthal",
        "npc_erwin_kudlicka" to "npc_weiss_harves",
        "npc_lukasz_vanveiren" to "npc_lukasz_revenant",
        "npc_hadolka_gadgaris" to "npc_hadolka_gadgaris",
        "npc_wanagiska" to "npc_wanagiska",
        "npc_gyorn_drexler" to "npc_gyorn_drexler",
        "npc_heisbert_slingel" to "pc_nightmare",
        "npc_matti_hautaniemi" to "npc_matti_leprechaun",
        "npc_nadinejeme_guinumere" to "npc_grz_anna",
        "npc_cedric_montand" to "npc_grz_joel_ii",
        "npc_tajiwar_baldedard" to "npc_vc_matthew",
        "npc_pat_pot_deroy" to "npc_matti_leprechaun",
        "npc_joos_vanheiren" to "npc_matyas_hipsthal",
        "npc_lidiya_algeeva" to "npc_lidiya_duchess",
        "npc_gavril_azarov" to "npc_gavril_tiens",
        "npc_zegan" to "npc_zegan_demonlord"
    )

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
            "vc_fellow_riane" -> return "vc_fellow_nail"
            "vc_fellow_ben" -> return "pc_runefolk"
            "vc_fellow_alicia" -> return "npc_grz_yara"
            "starter_fellow_milly" -> return "npc_vc_corty"
            "starter_fellow_gard" -> return "pc_dwarf"
        }
        return resolveByNameAndTraits(fellow.name, fellow.skillsSummary, fellow.race, "")
    }

    /**
     * シナリオ会話バブル・ボス戦エネミー名などから該当するNPC専用ドット絵を解決
     */
    fun resolveByNameAndTraits(
        name: String,
        roleOrTitle: String = "",
        race: String = "",
        gender: String = ""
    ): String {
        val s = "$name $roleOrTitle"
        return when {
            s.contains("ユイニー") || s.contains("ユーニ") -> "npc_vc_yuinie"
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
            s.contains("タスク") -> "vc_fellow_task"
            s.contains("ネイル") || s.contains("リアーネ") || s.contains("ゼシカ") -> "vc_fellow_nail"
            s.contains("マリア") || s.contains("ホムンクルス") -> "npc_homunculus_maria"
            s.contains("ゾフィー") || s.contains("イェキュラ") -> "npc_yekyura"
            s.contains("ニクス") -> "npc_falfa_fresia"

            s.contains("ジョエル") -> "npc_grz_joel_ii"
            s.contains("レナ・グランゼール") || s.contains("冒険姫") || s.contains("アイリス") || s.contains("リーリャ") -> "npc_grz_lena"
            s.contains("ローサリア") -> "npc_grz_rosalia"
            s.contains("ホプト") || s.contains("ルーベルト") -> "npc_grz_hopt"
            s.contains("ザワー") || s.contains("ムガル") -> "npc_grz_zawar"
            s.contains("アリスター") || s.contains("アミード") -> "npc_grz_alistair"
            s.contains("ヨルグ") || s.contains("ドゥルグロック") -> "npc_grz_jorg"
            s.contains("ファティマ") -> "npc_grz_fatima"
            s.contains("アリス・カーバイド") || s.contains("機巧象") -> "npc_grz_alice"
            s.contains("ジャクリーン") || s.contains("受付嬢") || s.contains("ミニー") || s.contains("ノーラ") -> "npc_grz_jacqueline"
            s.contains("ヤーラ") || s.contains("ミィニィエル") || s.contains("アリシア") || s.contains("アマリア") -> "npc_grz_yara"
            s.contains("アンナ") || s.contains("ナディーヌ") -> "npc_grz_anna"
            s.contains("ドーラ") || s.contains("コルンウッド") -> "npc_grz_dora"
            s.contains("グラーフ") -> "npc_grz_graf"
            s.contains("ユニフィア") -> "npc_grz_yunifia"
            s.contains("デイトナ") -> "npc_grz_daytona"
            s.contains("スーザン") || s.contains("ナイン") -> "npc_grz_susan"
            s.contains("トーマス") || s.contains("ショーン") || s.contains("衛士") || s.contains("衛兵") || s.contains("黒衣の騎士") -> "npc_grz_guard"
            s.contains("迷宮の案内人") || s.contains("欠片喰らい") -> "npc_labyrinth_guide"
            s.contains("ジョージ・ハボック") -> "pc_knight"
            s.contains("ルイーズ") || s.contains("キリアス") -> "pc_mage"
            s.contains("売人") || s.contains("マーティン") -> "pc_scout"
            s.contains("ディアボロ") || s.contains("デミアン") || s.contains("ゼガン") -> "npc_zegan_demonlord"
            s.contains("レッサーオーガ") || s.contains("ガルン") -> "mon_barbaros"

            s.contains("ドノン") -> "npc_donon_iv"
            s.contains("ヴァンデルケン") -> "npc_vanderken_magnus"
            s.contains("ヴァイス・ハーヴェス") || s.contains("エルヴィン") || s.contains("セドリック") -> "npc_weiss_harves"
            s.contains("ゴーティエ") || s.contains("イーライオー") -> "npc_gautier"
            s.contains("ダークドワーフ") || s.contains("黒炎") -> "npc_dark_dwarf_smith"
            s.contains("ファルファ") || s.contains("チェナッカ") -> "npc_falfa_fresia"
            s.contains("ルゥナ") -> "npc_luna_arshonia"
            s.contains("ガーネット") || s.contains("ギザリ") -> "npc_garnet_lildraken"
            s.contains("ギョルン") -> "npc_gyorn_drexler"
            s.contains("ハドルカ") || s.contains("アルブレクト") || s.contains("イスタブリーズ") -> "npc_hadolka_gadgaris"
            s.contains("ワナギスカ") || s.contains("ヴィイ") -> "npc_wanagiska"
            s.contains("マティアーシュ") || s.contains("ヨース") || s.contains("ゼー") -> "npc_matyas_hipsthal"
            s.contains("マッティ") || s.contains("パット・ポット") -> "npc_matti_leprechaun"
            s.contains("ガブリル") -> "npc_gavril_tiens"
            s.contains("リジヤ") -> "npc_lidiya_duchess"
            s.contains("ルカーシュ") -> "npc_lukasz_revenant"

            race.contains("メリア") -> "npc_falfa_fresia"
            race.contains("ダークドワーフ") -> "npc_dark_dwarf_smith"
            race.contains("タビット") -> if (gender.contains("女")) "npc_vc_raychen" else "npc_grz_hopt"
            race.contains("ルーンフォーク") -> if (gender.contains("女")) "npc_grz_susan" else "pc_runefolk"
            race.contains("リルドラケン") -> if (gender.contains("女")) "npc_garnet_lildraken" else "npc_gyorn_drexler"
            race.contains("ナイトメア") -> if (gender.contains("女")) "npc_vc_teresa" else "pc_nightmare"
            race.contains("リカント") -> if (gender.contains("女")) "npc_grz_yunifia" else "npc_wanagiska"
            race.contains("エルフ") -> if (gender.contains("女")) "npc_grz_yara" else "npc_vc_cesare"
            race.contains("ドワーフ") -> if (gender.contains("女")) "npc_grz_dora" else "npc_hadolka_gadgaris"
            race.contains("ティエンス") -> "npc_gavril_tiens"
            race.contains("レプラカーン") || race.contains("グラスランナー") -> "npc_matti_leprechaun"
            race.contains("ドレイク") -> "npc_vc_naguzabara"
            race.contains("ディアボロ") -> "npc_zegan_demonlord"
            race.contains("ハイレブナント") -> "npc_lukasz_revenant"
            race.contains("コボルド") -> "npc_vc_walter"
            else -> if (gender.contains("女")) "npc_grz_jacqueline" else "npc_vc_ionis"
        }
    }
}
