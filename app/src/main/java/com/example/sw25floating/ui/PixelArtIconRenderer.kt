package com.example.sw25floating.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.combat.CombatUnit
import com.example.sw25floating.data.WorldNpc

/**
 * 軽量ドット絵（16×16 ピクセルアート）キャラクター＆魔物アイコンレンダラー
 * - PNG等の外部画像ファイルを一切同梱せず、パレットインデックス文字列から16×16 Bitmapをオンメモリ生成・キャッシュ
 * - 最近傍補間（isFilterBitmap = false）により、拡大表示時もボケのない鮮明なドット絵を描画
 */
object PixelArtIconRenderer {

    data class PixelSpriteSpec(
        val id: String,
        val label: String,
        val category: String, // "pc" | "companion" | "monster" | "npc"
        val rows: List<String>, // 16×16 (PC/魔物駒) または 36×36 (NPC高精細顔肖像)
        val paletteOverride: Map<Char, Int>? = null
    )

    // 共通カラーパレット（1文字 = ARGBカラー、'.' は完全透明）
    private val PALETTE: Map<Char, Int> = mapOf(
        'K' to Color.parseColor("#111827"), // 輪郭黒・濃紺
        'W' to Color.parseColor("#F8FAFC"), // 純白・ハイライト
        'S' to Color.parseColor("#FDBA74"), // 肌色
        's' to Color.parseColor("#EA580C"), // 肌影・赤茶
        'P' to Color.parseColor("#E2E8F0"), // 青白肌・骨・銀刃
        'G' to Color.parseColor("#94A3B8"), // 鋼鉄グレー
        'g' to Color.parseColor("#475569"), // 濃鉄・影グレー
        'Y' to Color.parseColor("#FACC15"), // 金髪・黄金装飾
        'O' to Color.parseColor("#F97316"), // 橙・炎・銅
        'R' to Color.parseColor("#EF4444"), // 鮮赤・マント・瞳
        'r' to Color.parseColor("#991B1B"), // 暗赤・重装赤
        'B' to Color.parseColor("#3B82F6"), // 鮮青・騎士鎧
        'b' to Color.parseColor("#1E3A8A"), // 濃紺・魔道衣
        'C' to Color.parseColor("#38BDF8"), // 水色・魔力光・宝石
        'E' to Color.parseColor("#22C55E"), // 翠緑・エルフ・レンジャー
        'e' to Color.parseColor("#166534"), // 深緑・森衣・ゴブリン肌
        'V' to Color.parseColor("#A855F7"), // 紫・魔術・魔神
        'v' to Color.parseColor("#581C87"), // 深紫・冥衣
        'N' to Color.parseColor("#92400E"), // 革茶・木柄・髪茶
        'T' to Color.parseColor("#D97706")  // 琥珀・黄土・毛皮
    )

    val ALL_SPRITES: List<PixelSpriteSpec> = listOf(
        // ==================== PC キャラクター用ドット絵（17種） ====================
        PixelSpriteSpec(
            id = "pc_knight",
            label = "剣士・重装ファイター",
            category = "pc",
            rows = listOf(
                "......RRRR......",
                ".....RRRRK....P.",
                "....KGGGGGK...P.",
                "...KGGGGGGGK.PP.",
                "...KGSKWKSGK.P..",
                "...KGSSSSSGKPP..",
                "....KGGGGGK.Y...",
                "..KKBBBBBBBKK...",
                ".KBBBBYBYBBBBK..",
                ".KBbBBBBBBBBK...",
                ".KYYKBBBBBBK....",
                "..KK.KBBBBK.....",
                ".....KGGGGK.....",
                "....KGG..GGK....",
                "....KNN..NNK....",
                "....KKK..KKK...."
            )
        ),
        PixelSpriteSpec(
            id = "pc_fencer",
            label = "軽戦士・フェンサー",
            category = "pc",
            rows = listOf(
                ".....KKKKK......",
                "...KKRRRRRKKW...",
                "..KRRRRRRRRKW...",
                "...KYYYYYYK.W...",
                "...KSKSSKSSKW...",
                "...KSSSSSSSKW...",
                "....KRRRRRKYYY..",
                "...KRRRRRRRK.Y..",
                "..KRRNTTTNRRK...",
                "..KRRNTTTN.KK...",
                "..KR.KTTTTK.....",
                ".....KbbbbK.....",
                "....Kbb..bbK....",
                "....KNN..NNK....",
                "...KNNK..KNNK...",
                "...KKK....KKK..."
            )
        ),
        PixelSpriteSpec(
            id = "pc_grappler",
            label = "拳闘士・グラップラー",
            category = "pc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KNNNNNNK....",
                "...KRRRRRRRRKRR.",
                "...KSKSSKSSSK.R.",
                "...KSSSSSSSSK...",
                "....KSSSSSSK....",
                "..KKKbbbbbbKKK..",
                ".KRRKbbYYbbKRRK.",
                ".KRRKbYYYYbKRRK.",
                "..KK.KbbbbK.KK..",
                ".....KRRRRK.....",
                "....KbbbbbbK....",
                "....Kbb..bbK....",
                "...KSSK..KSSK...",
                "...KWWK..KWWK...",
                "...KKK....KKK..."
            )
        ),
        PixelSpriteSpec(
            id = "pc_archer",
            label = "弓手・シューター／レンジャー",
            category = "pc",
            rows = listOf(
                ".....KKKKK..NK..",
                "....KEEEEEK.N.K.",
                "...KEEEEEEEK..W.",
                "...KEYYYYYEK..W.",
                "...KSKSSKSSK.NW.",
                "...KSSSSSSSK.N.K",
                "....KEEEEEK..NK.",
                "...KEETTTTEEK...",
                "..KEENTTTTNEK...",
                "..KEE.KYYYYK....",
                "......KEEEEK....",
                ".....KEEEEEK....",
                ".....Kbb..bbK...",
                "....KNNK..KNNK..",
                "....KNNK..KNNK..",
                "....KKK....KKK.."
            )
        ),
        PixelSpriteSpec(
            id = "pc_gunner",
            label = "魔動機師・マギテックガンナー",
            category = "pc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KTTTTTTK....",
                "...KGCCCCCCGK...",
                "...KGCKKKKCGK...",
                "...KSKSSKSSSK...",
                "...KSSSSSSSSK...",
                "....KCCCCCCK.KKK",
                "...KbbbbbbbbKGGG",
                "..KbbCbbbbbbKCCK",
                "..Kbb.KYYYYKKK..",
                ".....KbbbbbbK...",
                "....KbbbbbbbbK..",
                "....Kgg....ggK..",
                "....KGGK..KGGK..",
                "....KKKK..KKKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_mage",
            label = "魔術師・ソーサラー／コンジャラー",
            category = "pc",
            rows = listOf(
                ".......KK.......",
                "......KVVKK.....",
                ".....KVVVVVK..C.",
                "....KVVVVVVK.CCC",
                "..KKYYYYYYYYK.C.",
                "...KVVVVVVVVK.N.",
                "....KSKSSKSSK.N.",
                "....KSSSSSSSK.N.",
                "....KVVYYVVVK.N.",
                "...KVVVVVVVVKN..",
                "..KVVVYYYYVVVKN.",
                "..KVVVVVVVVVVK..",
                "...KVVVVVVVVVK..",
                "...KvvvvvvvvvK..",
                "....KNNK..KNNK..",
                "....KKK....KKK.."
            )
        ),
        PixelSpriteSpec(
            id = "pc_priest",
            label = "神官・プリースト",
            category = "pc",
            rows = listOf(
                ".....KKKKKK..Y..",
                "....KWWWWWWKYYY.",
                "...KWYYYYYYWK.Y.",
                "...KWWWWWWWWK.Y.",
                "...KSKSSKSSSK.N.",
                "...KSSSSSSSK..N.",
                "....KWWYYWWK..N.",
                "...KWWWWWWWWK.N.",
                "..KWWBBYYBBWWKN.",
                "..KWW..YY..WWKN.",
                "....KWWWWWWWWK..",
                "....KWWYYYYWWK..",
                "....KWWWWWWWWK..",
                "....KBBBBBBBBK..",
                ".....KNN..NNK...",
                ".....KKK..KKK..."
            )
        ),
        PixelSpriteSpec(
            id = "pc_fairy",
            label = "妖精使い・ドルイド",
            category = "pc",
            rows = listOf(
                "....KEK..KEK.CC.",
                "...KEEYYYEEKCCCC",
                "...KYYYYYYYYKCC.",
                "..KSYKSKSSKYSKN.",
                "..KK.KSSSSSK..N.",
                ".....KEECCEEK.N.",
                "....KEEEEEEEK.N.",
                "...KEEEYYYYEEK..",
                "...KEE.EEEE.EK..",
                "......KEEEEEK...",
                ".....KEECCCEEK..",
                ".....KEEEEEEK...",
                ".....KNN..NNK...",
                "....KEEK..KEEK..",
                "....KNNK..KNNK..",
                "....KKK....KKK.."
            )
        ),
        PixelSpriteSpec(
            id = "pc_scout",
            label = "斥候・スカウト／盗賊",
            category = "pc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KvvvvvvK....",
                "...KvvvvvvvvK...",
                "...KvSKSSKSvK...",
                "...KvKggggKvK...",
                "....KggggggK..P.",
                "...KvvvvvvvvK.P.",
                "..KvvNTTTTNvvKP.",
                ".PPK.KYYYYK.KK..",
                ".P...KggggK.....",
                "....KggggggK....",
                "....Kgg..ggK....",
                "...KggK..KggK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_bard",
            label = "吟遊詩人・バード",
            category = "pc",
            rows = listOf(
                "..RR..KKKKKK....",
                "...RRKEEEEEEK...",
                "....KEEEEEEEKK..",
                "....KYYYYYYYYK..",
                "....KSKSSKSSSK..",
                "....KSSSSSSSSK..",
                "....KRRRRRRRRK..",
                "...KRRYYYYYYRRK.",
                "..KRR.KNNNNK.RRK",
                "......KNYYNKNNN.",
                ".....KEEEEEEKNN.",
                "....KEEEEEEEKK..",
                "....KTT....TTK..",
                "....KNNK..KNNK..",
                "....KKK....KKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_warleader",
            label = "軍師・ウォーリーダー",
            category = "pc",
            rows = listOf(
                "............RRRR",
                ".....KKKKK..RYYR",
                "....KbbbbYK.RRRR",
                "...KbbbbbbYK.N..",
                "...KSKSSKSSK.N..",
                "...KSSSSSSSK.N..",
                "....KbbYYbbK.N..",
                "..KKbbbbbbbbKN..",
                ".KYYbbbbbbbbKN..",
                ".KbbKYYYYYYK.N..",
                "....KbbbbbbK.N..",
                "....KbbYYbbK.N..",
                "....Kgg..ggK....",
                "...KGGK..KGGK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_elf",
            label = "エルフの冒険者",
            category = "pc",
            rows = listOf(
                ".....KKKKKK.....",
                "....KYYYYYYK....",
                "...KYYYYYYYYK...",
                ".SSKYKSKSSKYKSS.",
                "..KKYKSSSSSKYK..",
                "....KKEEEEEK....",
                "...KEECCYCCEEK..",
                "..KEEE.EEE.EEEK.",
                "..KEE..EEE..EEK.",
                "......KYYYYK....",
                ".....KEEEEEEK...",
                ".....KEE..EEK...",
                "....KWWK..KWWK..",
                "....KEEK..KEEK..",
                "....KKK....KKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_dwarf",
            label = "ドワーフの重戦士",
            category = "pc",
            rows = listOf(
                "................",
                "....YKKKKKKY....",
                "...YYKGGGGKYY...",
                "...KKGGGGGGKKPP.",
                "....KSKSSKSSKPPP",
                "...KTTTTTTTTKPP.",
                "...KTTTTTTTTK.N.",
                "..KGGGGGGGGGGKN.",
                ".KGGGYGGGGYGGGKN",
                ".KGG.KTTTTK.GGK.",
                "....KTTTTTTK....",
                "...KGGGGGGGGK...",
                "...KGGG..GGGK...",
                "...KNNK..KNNK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_tabbit",
            label = "タビットの魔導学者",
            category = "pc",
            rows = listOf(
                "...KKK....KKK...",
                "...KWWK..KWWK...",
                "...KWRK..KRWK...",
                "...KWWKKKKWWK...",
                "...KWWWWWWWWK...",
                "..KWWKWWWWKWWK..",
                "..KWWWWSSWWWWK..",
                "...KBBBBBBBBK...",
                "..KBBYYYYYYBBKRR",
                "..KBBKBBBBKBBKRY",
                "....KBBBBBBK..RR",
                "....KBBYYBBK....",
                "....KWWWWWWK....",
                "....KWW..WWK....",
                "....KKK..KKK....",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_runefolk",
            label = "ルーンフォーク",
            category = "pc",
            rows = listOf(
                "..CC........CC..",
                "..KCK.KKKK.KCK..",
                "...KKGGGGGGKK...",
                "...KGGGGGGGGK...",
                "...KGSKCCKSGK...",
                "...KGSSSSSSGK...",
                "....KGGCCGGK....",
                "..KKGGGGGGGGKK..",
                ".KGGCCGGGGCCGGK.",
                ".KGG.KCCCCK.GGK.",
                "....KGGGGGGK....",
                "....KbbCCbbK....",
                "....KGG..GGK....",
                "...KGGK..KGGK...",
                "...KKKK..KKKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_lildraken",
            label = "リルドラケン（竜人戦士）",
            category = "pc",
            rows = listOf(
                "..YY........YY..",
                "...YKEEEEEEKY...",
                "...KEEEEEEEEK...",
                "..KEEYKSSKYEEK..",
                "..KEEEEEEEEK....",
                "OO.KYYYYYYYYK.OO",
                "OOOKGGGGGGGGKOOO",
                ".OOKGGYYYYGGKOO.",
                "...KGGGGGGEGK...",
                "....KYYYYYYK....",
                "...KEEEEEEEEK...",
                "...KEEE..EEEKE..",
                "...KEEK..KEEKEE.",
                "..KYYK....KYYK..",
                "..KKK......KKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "pc_nightmare",
            label = "ナイトメア（異貌の冒険者）",
            category = "pc",
            rows = listOf(
                "..WW........WW..",
                "..KWK.KKKK.KWK..",
                "...KKVVVVVVKK...",
                "...KVVVVVVVVK...",
                "...KPPKRRKPPK...",
                "...KPPPPPPPPK...",
                "....KvvCCvvK..C.",
                "...KvvvvvvvvKCC.",
                "..KvvRvvvvRvvKC.",
                "..Kvv.KYYK.vvK..",
                ".....KvvvvK.....",
                "....KvvvvvvK....",
                "....Kgg..ggK....",
                "...KrrK..KrrK...",
                "...KKK....KKK...",
                "................"
            )
        ),

        // ==================== 騎獣・ゴーレム・フェロー用ドット絵（3種） ====================
        PixelSpriteSpec(
            id = "comp_mount",
            label = "契約騎獣・魔動バイク",
            category = "companion",
            rows = listOf(
                "..........KK....",
                ".........KNNK...",
                "........KNNNNK..",
                ".......KNNKWNNK.",
                "......KNNNNNNNNK",
                "..KKKKNNNNTTTNNK",
                ".KNNNNNNNTTTTKK.",
                "KNNNNNNNNNNNNK..",
                "KN.KNNNNNNNNK...",
                "K..KNNK..KNNK...",
                "...KNNK..KNNK...",
                "...KNNK..KNNK...",
                "...KggK..KggK...",
                "...KKK....KKK...",
                "................",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "comp_golem",
            label = "使役ゴーレム",
            category = "companion",
            rows = listOf(
                "....KKKKKKKK....",
                "...KGGGGGGGGK...",
                "...KGGCCCCGGK...",
                "...KGGGGGGGGK...",
                ".KKKGGYYYYGGKKK.",
                "KGGGGGGGGGGGGGGK",
                "KGGgGGGGGGGGgGGK",
                "KGGGgGCCCGgGGGGK",
                "KGGG.KGGGGK.GGGK",
                ".KKK.KGGGGK.KKK.",
                "....KGGGGGGK....",
                "...KGGG..GGGK...",
                "...KGGG..GGGK...",
                "..KGGGGK.KGGGGK.",
                "..KKKKK..KKKKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "comp_fellow",
            label = "同行フェロー",
            category = "companion",
            rows = listOf(
                ".....KKKKKK.....",
                "....KYYYYYYK....",
                "...KYYYYYYYYK...",
                "...KSKSSKSSSK...",
                "...KSSSSSSSSK...",
                "....KCCCCCCK....",
                "...KCCCCCCCCK...",
                "..KCCWWWWWWCCK..",
                "..KCC.KYYK.CCK..",
                ".....KCCCCK.....",
                "....KCCCCCCK....",
                "....Kbb..bbK....",
                "...KNNK..KNNK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),

        // ==================== 魔物カテゴリ用ドット絵（8種） ====================
        PixelSpriteSpec(
            id = "mon_barbaros",
            label = "蛮族（ゴブリン・ボルグ・オーガ）",
            category = "monster",
            rows = listOf(
                "................",
                "..KK..KKKK..KK..",
                ".KeeKeeeeeeKeeK.",
                "..KeeeeeeeeeeK..",
                "...KeKRRKRRKeK..",
                "...KeeeeeeeeeK..",
                "...KeWeeeeWeK.P.",
                "..KKNNNNNNNNKKP.",
                ".KeeNNNNNNNNeeP.",
                ".Kee.KTTTTK.KK..",
                "....KNNNNNNK....",
                "....Kee..eeK....",
                "...KeeK..KeeK...",
                "...KggK..KggK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_dragon",
            label = "ドラゴン・幻獣",
            category = "monster",
            rows = listOf(
                ".YY..........YY.",
                "..YKK......KKY..",
                ".rrKRRRRRRRRKrr.",
                "rrrKRRKYYKRRKrrr",
                "rrRKRRRRRRRRKRrr",
                "rR.KRRWWWWWRK.Rr",
                "R..KRRRRYYYRK..R",
                "..KRRRRYYYYRRK..",
                ".KRRRRYYYYYYRRK.",
                "..KRRRRYYYYRRKRR",
                "...KRRRRRRRRK.RR",
                "...KRRR..RRRK...",
                "..KRRRK..KRRRK..",
                "..KYYK....KYYK..",
                "..KKK......KKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_undead",
            label = "アンデッド（スケルトン・亡霊）",
            category = "monster",
            rows = listOf(
                ".....KKKKKK.....",
                "....KPPPPPPK....",
                "...KPPPPPPPPK...",
                "...KPKRKKRKPK...",
                "...KPPPKKPPPK...",
                "....KPKKKKPK..P.",
                "..KKvvvvvvvvKKP.",
                ".KPPKPPKKPPKPPP.",
                ".KP..KPPPPK..K..",
                ".....KvvvvK.....",
                "....KvvvvvvK....",
                "....KPP..PPK....",
                "....KPP..PPK....",
                "...KPPK..KPPK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_demon",
            label = "魔神（アビスデーモン）",
            category = "monster",
            rows = listOf(
                ".RR..........RR.",
                "KRK..KKKKKK..KRK",
                ".KKKVVVVVVVVKKK.",
                "..KVVVRRRRVVVK..",
                "..KVVRKYYKRVVK..",
                "...KVVVVVVVVK...",
                ".vv.KVVWWVVK.vv.",
                "vvvKVVVVVVVVkvvv",
                "vv.KVVRRRRVVK.vv",
                "...KVVVVVVVVK...",
                "...KvvvvvvvvK...",
                "...KVVV..VVVK...",
                "..KVVVK..KVVVK..",
                "..KRRK....KRRK..",
                "..KKK......KKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_magitech",
            label = "魔動機（魔動兵器・ドローン）",
            category = "monster",
            rows = listOf(
                ".......CC.......",
                "......KCCK......",
                "....KKGGGGKK....",
                "...KGGGGGGGGK...",
                "..KGGKRRRRKGGK..",
                "..KGGKRRRRKGGK..",
                "..KGGGGGGGGGGK..",
                ".KKggCCCCCCggKK.",
                "KGGggGGGGGGggGGK",
                "KCK..KGGGGK..KCK",
                "....KGGGGGGK....",
                "...KggG..GggK...",
                "...KGGK..KGGK...",
                "..KgggK..KgggK..",
                "..KKKK....KKKK..",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_construct",
            label = "魔法生物（ガーゴイル・彫像）",
            category = "monster",
            rows = listOf(
                ".gg..........gg.",
                "KggK.KKKKKK.KggK",
                "KggKGGGGGGGGKggK",
                ".KgKGGKYYKGGKgK.",
                "..KKGGGGGGGGKK..",
                "....KGGCCGGK....",
                "..KKGGGGGGGGKK..",
                ".KGGGGGCCGGGGGk.",
                ".KGG.KGGGGK.GGK.",
                ".....KGGGGK.....",
                "....KGGGGGGK....",
                "...KGGG..GGGK...",
                "...KGGK..KGGK...",
                "...KKKK..KKKK...",
                "................",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_beast",
            label = "動物・幻獣・植物",
            category = "monster",
            rows = listOf(
                "................",
                "..KK........KK..",
                ".KTTK.KKKK.KTTK.",
                ".KTTKTTTTTTKTTK.",
                "..KTTKYKKYKTTK..",
                "..KTTTTTTTTTTK..",
                "...KTTWWWWTTK...",
                "..KNNTTTTTTTTK..",
                ".KNNTTTTTTTTTTK.",
                ".KNNTTTTTTTTTTTK",
                "..KTTTTTTTTTTK..",
                "...KTTT..TTTK...",
                "...KTTK..KTTK...",
                "...KNNK..KNNK...",
                "...KKK....KKK...",
                "................"
            )
        ),
        PixelSpriteSpec(
            id = "mon_boss",
            label = "強敵ボス・暗黒騎士",
            category = "monster",
            rows = listOf(
                ".YY..KKKKKK..YY.",
                ".KYKKrrrrrrKKYK.",
                "..KKrrrrrrrrKKP.",
                "...KrrKYYKrrK.P.",
                "...KrrrrrrrrKPP.",
                "..KKggggggggK.Y.",
                ".KrrggggggggK...",
                "KrrrggYYYYggK...",
                "Krr.KggggggK....",
                "K...KrrrrrrK....",
                "...KrrrrrrrrK...",
                "...Kggg..gggK...",
                "...KggK..KggK...",
                "..KYYK....KYYK..",
                "..KKK......KKK..",
                "................"
            )
        )
    )

    private val COMBINED_PALETTE: Map<Char, Int> by lazy {
        HashMap<Char, Int>().apply {
            putAll(PALETTE)
            putAll(NpcPixelArtCatalog.EXTENDED_PALETTE)
            // 既存PC/魔物ドット絵で使用している琥珀色 'T' も確実に維持
            PALETTE['T']?.let { put('T', it) }
        }
    }

    val COMBINED_SPRITES: List<PixelSpriteSpec> by lazy {
        ALL_SPRITES + NpcPixelArtCatalog.NPC_SPRITES
    }

    private val spriteMap: Map<String, PixelSpriteSpec> by lazy { COMBINED_SPRITES.associateBy { it.id } }
    private val bitmapCache = HashMap<String, Bitmap>()
    private val srcRect16 = Rect(0, 0, 16, 16)
    private val crispPixelPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val alphaPixelPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    /**
     * 16×16 ARGB_8888 ドット絵 Bitmap を取得（オンメモリキャッシュ）
     */
    @Synchronized
    fun getRaw16x16Bitmap(spriteId: String): Bitmap {
        val resolvedId = if (spriteMap.containsKey(spriteId)) spriteId else "pc_knight"
        bitmapCache[resolvedId]?.let { return it }

        val spec = spriteMap.getValue(resolvedId)
        val h = spec.rows.size.coerceAtLeast(16)
        val w = (spec.rows.maxOfOrNull { it.length } ?: 16).coerceAtLeast(16)
        val activePalette = spec.paletteOverride ?: COMBINED_PALETTE
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            val row = spec.rows.getOrElse(y) { "" }
            for (x in 0 until w) {
                val ch = if (x < row.length) row[x] else '.'
                val col = if (ch == '.') Color.TRANSPARENT else (activePalette[ch] ?: Color.TRANSPARENT)
                bmp.setPixel(x, y, col)
            }
        }
        bitmapCache[resolvedId] = bmp
        return bmp
    }

    /**
     * 整数倍率で最近傍拡大したボケなしドット絵 Bitmap を生成（16×16 は4倍=64px、36×36 NPC顔肖像は3倍=108px）
     */
    fun getScaledCrispBitmap(spriteId: String, pixelScale: Int = 4): Bitmap {
        val raw = getRaw16x16Bitmap(spriteId)
        val s = if (raw.width >= 32) 3 else pixelScale.coerceIn(2, 10)
        val outW = raw.width * s
        val outH = raw.height * s
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), Rect(0, 0, outW, outH), crispPixelPaint)
        return out
    }

    /**
     * Canvas の指定領域へボケなしのドット絵を直接描画（16×16 ＆ 36×36 両対応）
     */
    fun drawCrispSprite(canvas: Canvas, spriteId: String, dstRect: RectF) {
        val raw = getRaw16x16Bitmap(spriteId)
        canvas.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), dstRect, crispPixelPaint)
    }

    /**
     * 半透明アルファ付きでボケなしのドット絵を描画（移動元の残像ゴースト・移動先プレビュー用）
     */
    fun drawCrispSpriteWithAlpha(canvas: Canvas, spriteId: String, dstRect: RectF, alpha: Int) {
        val raw = getRaw16x16Bitmap(spriteId)
        alphaPixelPaint.alpha = alpha.coerceIn(20, 255)
        canvas.drawBitmap(raw, Rect(0, 0, raw.width, raw.height), dstRect, alphaPixelPaint)
    }

    fun resolveForWorldNpc(npc: WorldNpc): String =
        NpcPixelArtCatalog.resolveForWorldNpc(npc)

    fun resolveForFellow(fellow: FellowProfile): String =
        NpcPixelArtCatalog.resolveForFellow(fellow)

    fun resolveForSpeaker(speakerName: String, speakerTitle: String = ""): String =
        NpcPixelArtCatalog.resolveByNameAndTraits(speakerName, speakerTitle)

    /**
     * CharacterSheet の種族・最高技能・装備から最適なドット絵スプライトIDを自動推論
     */
    fun resolveForCharacterSheet(sheet: CharacterSheet): String {
        val explicit = sheet.pixelIconId.trim()
        if (explicit.isNotEmpty() && spriteMap.containsKey(explicit)) return explicit

        val race = sheet.race
        val topSkill = CharacterSheet.SKILL_DEFS
            .map { it.key to sheet.skillLevel(it.key) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first.orEmpty()

        // 種族特徴が際立つ種族優先（または最高技能優先）
        if (race.contains("タビット")) return "pc_tabbit"
        if (race.contains("ルーンフォーク")) return if (sheet.skillLevel("lvMag") > 0) "pc_gunner" else "pc_runefolk"
        if (race.contains("リルドラケン")) return "pc_lildraken"
        if (race.contains("ナイトメア")) return "pc_nightmare"
        if (race.contains("ドワーフ") && topSkill in setOf("lvFig", "lvPri", "")) return "pc_dwarf"
        if (race.contains("エルフ") && topSkill in setOf("lvFai", "lvSho", "lvDru", "")) return "pc_elf"

        return when (topSkill) {
            "lvFig" -> "pc_knight"
            "lvGra" -> "pc_grappler"
            "lvFen", "lvBat" -> "pc_fencer"
            "lvSho", "lvRan" -> if (sheet.skillLevel("lvMag") > 0) "pc_gunner" else "pc_archer"
            "lvMag" -> "pc_gunner"
            "lvSor", "lvCon", "lvDem", "lvAby" -> "pc_mage"
            "lvPri" -> "pc_priest"
            "lvFai", "lvDru", "lvGeo" -> "pc_fairy"
            "lvSco" -> "pc_scout"
            "lvBar" -> "pc_bard"
            "lvWar", "lvSag", "lvAlc" -> "pc_warleader"
            "lvRid" -> "pc_knight"
            else -> when {
                race.contains("エルフ") -> "pc_elf"
                race.contains("ドワーフ") -> "pc_dwarf"
                else -> "pc_knight"
            }
        }
    }

    /**
     * CombatUnit（味方PC・騎獣・ゴーレム・フェロー・各種魔物）のドット絵スプライトIDを自動決定
     */
    fun resolveForCombatUnit(unit: CombatUnit): String {
        val explicit = unit.pixelIconId.trim()
        if (explicit.isNotEmpty() && spriteMap.containsKey(explicit)) return explicit

        if (unit.isAlly) {
            when (unit.companionType) {
                "mount" -> return "comp_mount"
                "golem" -> return "comp_golem"
                "fellow" -> {
                    unit.fellowProfile?.let { return NpcPixelArtCatalog.resolveForFellow(it) }
                    return NpcPixelArtCatalog.resolveByNameAndTraits(unit.name, "", unit.race, "")
                }
            }
            val race = unit.race
            if (race.contains("タビット")) return "pc_tabbit"
            if (race.contains("ルーンフォーク")) return if (unit.skillLv("lvMag") > 0) "pc_gunner" else "pc_runefolk"
            if (race.contains("リルドラケン")) return "pc_lildraken"
            if (race.contains("ナイトメア")) return "pc_nightmare"

            val topSk = unit.skillLevels.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key.orEmpty()
            return when (topSk) {
                "lvFig" -> if (race.contains("ドワーフ")) "pc_dwarf" else "pc_knight"
                "lvGra" -> "pc_grappler"
                "lvFen", "lvBat" -> "pc_fencer"
                "lvSho", "lvRan" -> if (unit.currentWeapon().attackKind == "gun") "pc_gunner" else "pc_archer"
                "lvMag" -> "pc_gunner"
                "lvSor", "lvCon", "lvDem", "lvAby" -> "pc_mage"
                "lvPri" -> "pc_priest"
                "lvFai", "lvDru", "lvGeo" -> if (race.contains("エルフ")) "pc_elf" else "pc_fairy"
                "lvSco" -> "pc_scout"
                "lvBar" -> "pc_bard"
                "lvWar" -> "pc_warleader"
                else -> when {
                    unit.currentWeapon().attackKind == "gun" -> "pc_gunner"
                    unit.currentWeapon().attackKind == "shoot" -> "pc_archer"
                    unit.magicPower > 0 -> "pc_mage"
                    else -> "pc_knight"
                }
            }
        } else {
            val cat = unit.category
            val nm = unit.name
            // シナリオや地域で登場する固有ボス・人族NPC敵は専用NPCドット絵を優先割り当て！
            return when {
                nm.contains("ベネアス") -> "npc_vc_beneas"
                nm.contains("ナグーザーバラ") -> "npc_vc_naguzabara"
                nm.contains("ワルター") -> "npc_vc_walter"
                nm.contains("デミアン") || nm.contains("ゼガン") || nm.contains("ディアボロ") -> "npc_zegan_demonlord"
                nm.contains("ルカーシュ") || nm.contains("レブナント") -> "npc_lukasz_revenant"
                nm.contains("ホムンクルス") || nm.contains("マリア") -> "npc_homunculus_maria"
                nm.contains("売人") || nm.contains("盗賊") || nm.contains("密偵") -> "pc_scout"
                nm.contains("ドラゴン") || nm.contains("ワイバーン") || nm.contains("ドレイク") -> "mon_dragon"
                cat.contains("アンデッド") -> "mon_undead"
                cat.contains("魔神") -> "mon_demon"
                cat.contains("魔動機") -> "mon_magitech"
                cat.contains("魔法生物") -> "mon_construct"
                cat.contains("動物") || cat.contains("植物") -> "mon_beast"
                cat.contains("幻獣") -> if (unit.level >= 7) "mon_dragon" else "mon_beast"
                cat.contains("人族") || unit.swordShards > 0 || unit.treasureEnhancements.isNotEmpty() -> "mon_boss"
                else -> "mon_barbaros"
            }
        }
    }

    /**
     * パーティ画面・キャラ作成ヘッダー・会話HUD用の枠付きドット絵 ImageView を生成
     */
    fun createAvatarImageView(
        context: Context,
        spriteId: String,
        sizeDp: Int = 36,
        bgHex: String = "#0F172A",
        borderHex: String = "#38BDF8"
    ): ImageView {
        val px = dp(context, sizeDp)
        val pad = dp(context, 2)
        return ImageView(context).apply {
            val drawable = BitmapDrawable(context.resources, getScaledCrispBitmap(spriteId, 4)).apply {
                isFilterBitmap = false
                setAntiAlias(false)
            }
            setImageDrawable(drawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, 8).toFloat()
                setColor(Color.parseColor(bgHex))
                setStroke(dp(context, 1), Color.parseColor(borderHex))
            }
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(px, px)
        }
    }

    fun updateAvatarImageView(context: Context, imageView: ImageView, spriteId: String) {
        val drawable = BitmapDrawable(context.resources, getScaledCrispBitmap(spriteId, 4)).apply {
            isFilterBitmap = false
            setAntiAlias(false)
        }
        imageView.setImageDrawable(drawable)
    }

    /**
     * ドット絵キャラクターアイコン選択ダイアログ（一覧からプレビュー付きでワンタップ選択）
     */
    fun showSpritePickerDialog(
        context: Context,
        currentCustomId: String,
        autoDetectedId: String,
        onSelected: (String) -> Unit
    ) {
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 10))
        }
        outer.addView(TextView(context).apply {
            text = "🎨 ドット絵キャラクターアイコン選択"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(context, 4))
        })
        outer.addView(TextView(context).apply {
            text = "16×16軽量ドット絵スプライト（外部画像容量ゼロ）。種族・技能からの自動判定、または好みのアイコンを固定設定できます。"
            textSize = 11.2f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(context, 10))
        })

        var dlgRef: AlertDialog? = null
        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val selectable = listOf("" to "⚡ 種族・最高技能から自動判定（現在: ${spriteMap[autoDetectedId]?.label ?: "剣士"}）") +
            ALL_SPRITES.filter { it.category != "monster" }.map { it.id to it.label } +
            NpcPixelArtCatalog.NPC_SPRITES.map { it.id to "［ラクシアNPC］${it.label}" } +
            ALL_SPRITES.filter { it.category == "monster" }.map { it.id to "［エネミー風］${it.label}" }

        selectable.forEachIndexed { idx, (id, labelText) ->
            val previewId = id.ifEmpty { autoDetectedId }
            val isActive = currentCustomId == id
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                background = StyledChoiceDialog.buildSelectableCardDrawable(
                    context,
                    normalBgHex = if (isActive) "#1E3A5F" else "#172033",
                    pressedBgHex = "#253B5E",
                    strokeHex = if (isActive) "#38BDF8" else "#334155",
                    cornerDp = 10
                )
                setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { if (idx < selectable.lastIndex) bottomMargin = dp(context, 7) }
                setOnClickListener {
                    dlgRef?.dismiss()
                    onSelected(id)
                }
            }

            row.addView(
                createAvatarImageView(
                    context = context,
                    spriteId = previewId,
                    sizeDp = 38,
                    bgHex = "#0B1120",
                    borderHex = if (isActive) "#FACC15" else "#475569"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 11)
                }
            )

            row.addView(TextView(context).apply {
                text = (if (isActive) "★ " else "") + labelText
                textSize = 12.8f
                setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (isActive) "#FDE047" else "#F1F5F9"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })

            listCol.addView(row)
        }

        val screenH = context.resources.displayMetrics.heightPixels.coerceAtLeast(dp(context, 480))
        val scroll = ScrollView(context).apply {
            addView(listCol)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * 0.56f).toInt()
            )
        }
        outer.addView(scroll)

        val dlg = AlertDialog.Builder(context)
            .setView(outer)
            .setNegativeButton("閉じる", null)
            .create()
        dlgRef = dlg
        dlg.show()
    }
}
