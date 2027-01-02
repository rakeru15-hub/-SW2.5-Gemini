package com.example.sw25floating.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.combat.CombatUnit
import com.example.sw25floating.data.WorldNpc
import kotlin.math.min

/**
 * 公式フルカラー原画＋統一アートブック調 192×192 キャラクター＆NPCポートレートレンダラー (v33)
 * - ARGB_8888 フルカラー展開＋バイリニア・アンチエイリアス高品質スケーリング（ディザノイズなし）
 * - タップ時に 224dp 大判コレクターズ・ポートレートを表示するモダン BottomSheet プレビュー
 * - カテゴリチップ付きモダンキャラクターアイコン選択 BottomSheet（公式フルカラー全種族・希少種20種・蛮族14種・職業・ラクシア人物対応）
 */
object PixelArtIconRenderer {

    data class ModernIconSpec(
        val id: String,
        val label: String,
        val category: String // "pc" | "race" | "barbaros" | "companion" | "monster"
    )

    val ALL_SPRITES: List<ModernIconSpec> = listOf(
        // 職業・戦闘スタイル（カラー原画優先）
        ModernIconSpec("pc_knight", "人間・ファイター（カラー剣士）", "pc"),
        ModernIconSpec("pc_knight_paladin", "人間・重装騎士（カラー白金鎧）", "pc"),
        ModernIconSpec("pc_heavy_warrior", "重装戦士・ガーディアン", "pc"),
        ModernIconSpec("pc_fencer", "軽戦士・フェンサー／バトルダンサー", "pc"),
        ModernIconSpec("pc_spellsword", "魔法戦士・魔導騎士", "pc"),
        ModernIconSpec("pc_grappler", "拳闘士・グラップラー", "pc"),
        ModernIconSpec("pc_archer", "エルフ・弓手（カラー白銀射手）", "pc"),
        ModernIconSpec("pc_archer_cbb", "エルフ・弓手（シューター）", "pc"),
        ModernIconSpec("pc_gunner", "人間・魔動機師（カラー銃手）", "pc"),
        ModernIconSpec("pc_gunner_cbb", "魔動機師・二丁拳銃", "pc"),
        ModernIconSpec("pc_mage", "魔術師・ソーサラー／コンジャラー", "pc"),
        ModernIconSpec("pc_priest", "神官・プリースト", "pc"),
        ModernIconSpec("pc_fairy", "森羅導師・妖精使い（ドルイド）", "pc"),
        ModernIconSpec("pc_demonruler", "召異術師・デーモンルーラー", "pc"),
        ModernIconSpec("pc_scout", "斥候・スカウト（軽装）", "pc"),
        ModernIconSpec("pc_scout_male", "密偵・スカウト（クロスボウ）", "pc"),
        ModernIconSpec("pc_bard", "吟遊詩人・バード", "pc"),
        ModernIconSpec("pc_warleader", "軍師・ウォーリーダー", "pc"),
        ModernIconSpec("pc_bl_pro_grappler", "マカジャハット闘士（グラップラー）", "pc"),
        ModernIconSpec("pc_bl_dykehorn_icemage", "ダイケホーン双霊氷法師", "pc"),
        ModernIconSpec("attire_bl_gondoliere", "［伝統衣装］ゴンドリエーレ・ガーブ", "pc"),
        ModernIconSpec("attire_bl_dykehorn_armor", "［伝統衣装］ダイケホーン重装鎧", "pc"),
        ModernIconSpec("attire_bl_makajahat_motley", "［伝統衣装］マカジャハット・モトリー", "pc"),
        ModernIconSpec("attire_bl_skyweave", "［伝統衣装］スカイウィーヴ", "pc"),
        ModernIconSpec("attire_bl_dakahm_weave", "［伝統衣装］ダカーム織の民族衣", "pc"),
        ModernIconSpec("attire_bl_pamana_dyed", "［伝統衣装］パマナ染めの礼装衣", "pc"),
        ModernIconSpec("attire_bl_gladiator_dress", "［伝統衣装］グラディエーターズ・バトルドレス", "pc"),

        // 全種族（公式フルカラー原画）＆『アーケインレリック』新種族・希少種20種
        ModernIconSpec("pc_elf", "エルフ（カラー神官剣士）", "race"),
        ModernIconSpec("pc_elf_f2", "エルフ（カラー魔導師）", "race"),
        ModernIconSpec("pc_elf_snow", "スノウエルフ（希少種）", "race"),
        ModernIconSpec("pc_elf_mist", "ミストエルフ（希少種・男性）", "race"),
        ModernIconSpec("pc_elf_mist_f", "ミストエルフ（希少種・女性）", "race"),
        ModernIconSpec("pc_dwarf", "ドワーフ（カラー男性神官戦士）", "race"),
        ModernIconSpec("pc_dwarf_female", "ドワーフ（カラー女性神官戦士）", "race"),
        ModernIconSpec("pc_dwarf_veteran", "ドワーフ（カラー熟練工匠）", "race"),
        ModernIconSpec("pc_dark_dwarf_female", "ダークドワーフ（カラー女性黒炎鍛冶師）", "race"),
        ModernIconSpec("pc_dark_dwarf", "ダークドワーフ（男性・黒炎重戦士）", "race"),
        ModernIconSpec("pc_tabbit", "タビット（カラー魔導師）", "race"),
        ModernIconSpec("pc_tabbit_white", "タビット（カラー白毛学者）", "race"),
        ModernIconSpec("pc_tabbit_pika", "パイカ種タビット（希少種）", "race"),
        ModernIconSpec("pc_tabbit_ribas", "リパス種タビット（希少種）", "race"),
        ModernIconSpec("pc_runefolk", "ルーンフォーク（カラー銃手）", "race"),
        ModernIconSpec("pc_runefolk_f2", "ルーンフォーク（カラー魔動機師）", "race"),
        ModernIconSpec("pc_runefolk_guard", "護衛型ルーンフォーク（希少種）", "race"),
        ModernIconSpec("pc_runefolk_combat", "戦闘型ルーンフォーク（希少種）", "race"),
        ModernIconSpec("pc_lildraken", "リルドラケン（カラー重戦士）", "race"),
        ModernIconSpec("pc_lildraken_blue", "リルドラケン（カラー蒼鱗商人）", "race"),
        ModernIconSpec("pc_lildraken_furred", "有毛種リルドラケン（カラー希少種）", "race"),
        ModernIconSpec("pc_lildraken_smallwing", "小翼種リルドラケン（希少種）", "race"),
        ModernIconSpec("pc_nightmare", "ナイトメア（カラー男性魔法戦士）", "race"),
        ModernIconSpec("pc_nightmare_f_color", "ナイトメア（カラー銀髪魔導騎士）", "race"),
        ModernIconSpec("pc_nightmare_shadow", "シャドウナイトメア（希少種）", "race"),
        ModernIconSpec("pc_nightmare_soleil", "ソレイユナイトメア（希少種）", "race"),
        ModernIconSpec("pc_lycant", "リカント（カラー拳闘士）", "race"),
        ModernIconSpec("pc_lycant_m2", "リカント（カラー金毛軽戦士）", "race"),
        ModernIconSpec("pc_lycant_beast", "リカント（カラー獣変貌・拳闘士）", "race"),
        ModernIconSpec("pc_lycant_large_herb", "大型草食獣リカント（カラー希少種）", "race"),
        ModernIconSpec("pc_lycant_small_herb", "小型草食獣リカント（希少種）", "race"),
        ModernIconSpec("pc_grassrunner", "グラスランナー（カラー吟遊詩人）", "race"),
        ModernIconSpec("pc_grassrunner_f2", "グラスランナー（カラー竪琴奏者）", "race"),
        ModernIconSpec("pc_grassrunner_alysha", "アリーシャ（グラスランナー希少種）", "race"),
        ModernIconSpec("pc_grassrunner_krimenos", "クリメノス（グラスランナー希少種）", "race"),
        ModernIconSpec("pc_melia", "メリア（カラー女性妖精使い）", "race"),
        ModernIconSpec("pc_melia_male", "メリア（カラー男性）", "race"),
        ModernIconSpec("pc_melia_pink", "メリア（カラー薔薇花）", "race"),
        ModernIconSpec("pc_melia_fungi_f", "ファンギーメリア（カラー希少種・女性）", "race"),
        ModernIconSpec("pc_melia_fungi", "ファンギーメリア（希少種・男性）", "race"),
        ModernIconSpec("pc_melia_carnivorous", "カーニバラスメリア（希少種）", "race"),
        ModernIconSpec("pc_tiens", "ティエンス（カラー騎手）", "race"),
        ModernIconSpec("pc_tiens_m2", "ティエンス（カラー重戦士）", "race"),
        ModernIconSpec("pc_tiens_mech", "ティエンス機解種（希少種）", "race"),
        ModernIconSpec("pc_tiens_demon", "ティエンス魔解種（希少種）", "race"),
        ModernIconSpec("pc_leprechaun", "レプラカーン（カラー錬金術師）", "race"),
        ModernIconSpec("pc_leprechaun_f2", "レプラカーン（カラー細工師）", "race"),
        ModernIconSpec("pc_leprechaun_wanderer", "放浪種レプラカーン（希少種）", "race"),
        ModernIconSpec("pc_leprechaun_explorer", "探索種レプラカーン（希少種）", "race"),
        ModernIconSpec("pc_spriggan", "スプリガン（カラー通常形態・斥候）", "race"),
        ModernIconSpec("pc_spriggan_boy", "スプリガン（カラー通常形態・拳士）", "race"),
        ModernIconSpec("pc_spriggan_giant", "スプリガン（カラー巨人形態・重戦士）", "race"),
        ModernIconSpec("pc_spriggan_giant_m2", "スプリガン（カラー巨人形態・剛腕）", "race"),
        ModernIconSpec("pc_abyssborn", "アビスボーン（カラー女性魔法戦士）", "race"),
        ModernIconSpec("pc_abyssborn_male", "アビスボーン（カラー男性戦士）", "race"),
        ModernIconSpec("pc_hyman", "ハイマン（カラー男性妖精使い）", "race"),
        ModernIconSpec("pc_hyman_female", "ハイマン（カラー女性魔導師）", "race"),
        ModernIconSpec("pc_fluorite", "フロウライト（カラー神官）", "race"),
        ModernIconSpec("pc_fluorite_mage", "フロウライト（カラー結晶魔導師）", "race"),
        ModernIconSpec("pc_alv", "アルヴ（カラー女性魔法剣士）", "race"),
        ModernIconSpec("pc_alv_pink", "アルヴ（カラー女性魔術師）", "race"),
        ModernIconSpec("pc_alv_male", "アルヴ（男性）", "race"),
        ModernIconSpec("pc_weakling_garuda", "ウィークリング（カラー・ガルーダ拳闘士）", "race"),
        ModernIconSpec("pc_weakling_garuda_m2", "ウィークリング（カラー・ガルーダ翠翼）", "race"),
        ModernIconSpec("pc_weakling_tannoz", "ウィークリング（カラー・タンノズ男性）", "race"),
        ModernIconSpec("pc_weakling_tannoz_f", "ウィークリング（カラー・タンノズ女性）", "race"),
        ModernIconSpec("pc_weakling_basilisk", "ウィークリング（カラー・バジリスク男性）", "race"),
        ModernIconSpec("pc_weakling_basilisk_f", "ウィークリング（カラー・バジリスク女性）", "race"),
        ModernIconSpec("pc_weakling_minotaur", "ウィークリング（カラー・ミノタウロス女性騎手）", "race"),
        ModernIconSpec("pc_weakling_minotaur_m", "ウィークリング（カラー・ミノタウロス男性重戦士）", "race"),
        ModernIconSpec("pc_shadow", "シャドウ（カラー男性射手）", "race"),
        ModernIconSpec("pc_shadow_female", "シャドウ（カラー女性密偵・踊り子）", "race"),
        ModernIconSpec("pc_soleil", "ソレイユ（カラー女性戦舞士）", "race"),
        ModernIconSpec("pc_soleil_male", "ソレイユ（カラー男性戦士）", "race"),

        // 公式フルカラー蛮族種族 全14種
        ModernIconSpec("barb_diabolo", "ディアボロ（カラー蛮族・戦士）", "barbaros"),
        ModernIconSpec("barb_drake", "ドレイク（カラー蛮族・操霊拳闘士）", "barbaros"),
        ModernIconSpec("barb_drake_broken", "ドレイクブロークン（カラー蛮族・神官戦士）", "barbaros"),
        ModernIconSpec("barb_drake_dragon", "ドレイク（カラー竜化形態）", "barbaros"),
        ModernIconSpec("barb_basilisk", "バジリスク（カラー蛮族・魔術師）", "barbaros"),
        ModernIconSpec("barb_darktroll", "ダークトロール（カラー蛮族・神官戦士）", "barbaros"),
        ModernIconSpec("barb_albol", "アルボル（カラー蛮族・妖精使い）", "barbaros"),
        ModernIconSpec("barb_babayaga", "バーバヤガー（カラー蛮族・神官魔女）", "barbaros"),
        ModernIconSpec("barb_centaur", "ケンタウロス（カラー蛮族・戦士）", "barbaros"),
        ModernIconSpec("barb_scissorscorpion", "シザースコーピオン（カラー蛮族・魔動機師）", "barbaros"),
        ModernIconSpec("barb_dawn", "ドーン（カラー蛮族・暗殺者）", "barbaros"),
        ModernIconSpec("barb_kobold", "コボルド（カラー蛮族・斥候／料理人）", "barbaros"),
        ModernIconSpec("barb_lamia", "ラミア（カラー蛮族・魔術師）", "barbaros"),
        ModernIconSpec("barb_larva", "ラルヴァ（カラー蛮族・魔剣士）", "barbaros"),

        // 従者・騎獣
        ModernIconSpec("comp_mount", "契約騎獣・ウォーホース（カラー）", "companion"),
        ModernIconSpec("comp_golem", "使役ゴーレム", "companion"),
        ModernIconSpec("comp_fellow", "同行フェロー（カラー）", "companion"),

        // 魔物
        ModernIconSpec("mon_barbaros", "蛮族（ゴブリン・ボルグ・オーガ）", "monster"),
        ModernIconSpec("mon_dragon", "ドラゴン・上位幻獣", "monster"),
        ModernIconSpec("mon_undead", "アンデッド（亡霊・不死者）", "monster"),
        ModernIconSpec("mon_demon", "魔神（アビスデーモン）", "monster"),
        ModernIconSpec("mon_magitech", "魔動機（魔動兵器・砲台）", "monster"),
        ModernIconSpec("mon_construct", "魔法生物（ゴーレム・彫像）", "monster"),
        ModernIconSpec("mon_beast", "動物・幻獣・魔獣", "monster"),
        ModernIconSpec("mon_boss", "強敵ボス・指揮官", "monster")
    )

    private val spriteMap: Map<String, ModernIconSpec> by lazy { ALL_SPRITES.associateBy { it.id } }

    private val fallbackBitmap: Bitmap by lazy {
        Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.parseColor("#1E293B"))
        }
    }

    private val smoothPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isDither = false
    }
    private val smoothAlphaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isDither = false
    }
    private val medallionSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = Color.parseColor("#66E2E8F0")
    }
    private val clipPath = Path()
    private val srcRect = Rect()

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpF(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun ensureInitialized(context: Context) {
        NpcPixelArtCatalog.ensureLoaded(context)
    }

    fun hasValidSprite(spriteId: String): Boolean {
        val norm = NpcPixelArtCatalog.normalizeId(spriteId)
        return spriteMap.containsKey(norm) || NpcPixelArtCatalog.hasPortrait(norm)
    }

    fun getSpriteLabel(spriteId: String): String =
        spriteMap[spriteId]?.label ?: NpcPixelArtCatalog.getLabel(spriteId) ?: "人間・ファイター（カラー剣士）"

    fun getRaw16x16Bitmap(spriteId: String): Bitmap {
        return NpcPixelArtCatalog.decodeModernIcon(spriteId) ?: fallbackBitmap
    }

    @Suppress("UNUSED_PARAMETER")
    fun getScaledCrispBitmap(spriteId: String, pixelScale: Int = 1): Bitmap {
        return getRaw16x16Bitmap(spriteId)
    }

    fun drawCrispSprite(canvas: Canvas, spriteId: String, dstRect: RectF) {
        val bmp = getRaw16x16Bitmap(spriteId)
        srcRect.set(0, 0, bmp.width, bmp.height)
        val cx = dstRect.centerX()
        val cy = dstRect.centerY()
        val radius = min(dstRect.width(), dstRect.height()) * 0.49f

        val saveCount = canvas.save()
        clipPath.reset()
        clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bmp, srcRect, dstRect, smoothPaint)
        canvas.restoreToCount(saveCount)

        medallionSheenPaint.alpha = 110
        canvas.drawCircle(cx, cy, radius, medallionSheenPaint)
    }

    fun drawCrispSpriteWithAlpha(canvas: Canvas, spriteId: String, dstRect: RectF, alpha: Int) {
        val bmp = getRaw16x16Bitmap(spriteId)
        srcRect.set(0, 0, bmp.width, bmp.height)
        val clamped = alpha.coerceIn(20, 255)
        smoothAlphaPaint.alpha = clamped
        val cx = dstRect.centerX()
        val cy = dstRect.centerY()
        val radius = min(dstRect.width(), dstRect.height()) * 0.49f

        val saveCount = canvas.save()
        clipPath.reset()
        clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bmp, srcRect, dstRect, smoothAlphaPaint)
        canvas.restoreToCount(saveCount)

        medallionSheenPaint.alpha = (clamped * 0.4f).toInt()
        canvas.drawCircle(cx, cy, radius, medallionSheenPaint)
    }

    fun resolveForWorldNpc(npc: WorldNpc): String =
        NpcPixelArtCatalog.resolveForWorldNpc(npc)

    fun resolveForFellow(fellow: FellowProfile): String =
        NpcPixelArtCatalog.resolveForFellow(fellow)

    fun resolveForSpeaker(
        speakerName: String,
        speakerTitle: String = "",
        race: String = "",
        gender: String = ""
    ): String = NpcPixelArtCatalog.resolveByNameAndTraits(speakerName, speakerTitle, race, gender)

    fun resolveForCharacterSheet(sheet: CharacterSheet): String {
        val explicit = NpcPixelArtCatalog.normalizeId(sheet.pixelIconId.trim())
        if (explicit.isNotEmpty() && hasValidSprite(explicit)) return explicit

        val topSkill = CharacterSheet.SKILL_DEFS
            .map { it.key to sheet.skillLevel(it.key) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first.orEmpty()
        val effectiveJob = if ((topSkill == "lvSho" || topSkill == "lvRan") && sheet.skillLevel("lvMag") > 0) {
            "lvMag"
        } else {
            topSkill
        }

        return NpcPixelArtCatalog.resolveByRaceThenJob(
            raceRaw = sheet.race,
            jobText = effectiveJob,
            genderRaw = sheet.gender,
            seedName = sheet.characterName
        )
    }

    fun resolveForCombatUnit(unit: CombatUnit): String {
        val explicit = NpcPixelArtCatalog.normalizeId(unit.pixelIconId.trim())
        if (explicit.isNotEmpty() && hasValidSprite(explicit)) return explicit

        if (unit.isAlly) {
            when (unit.companionType) {
                "mount" -> return "comp_mount"
                "golem" -> return "comp_golem"
                "undead" -> return "mon_undead"
                "fellow" -> {
                    unit.fellowProfile?.let { return NpcPixelArtCatalog.resolveForFellow(it) }
                    return NpcPixelArtCatalog.resolveByNameAndTraits(unit.name, "", unit.race, "")
                }
            }
            val topSk = unit.skillLevels.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key.orEmpty()
            val effectiveJob = when {
                (topSk == "lvSho" || topSk == "lvRan") && unit.currentWeapon().attackKind == "gun" -> "lvMag"
                topSk.isNotEmpty() -> topSk
                unit.currentWeapon().attackKind == "gun" -> "lvMag"
                unit.currentWeapon().attackKind == "shoot" -> "lvSho"
                unit.magicPower > 0 -> "lvSor"
                else -> "lvFig"
            }
            return NpcPixelArtCatalog.resolveByRaceThenJob(
                raceRaw = unit.race,
                jobText = effectiveJob,
                genderRaw = "",
                seedName = unit.name
            )
        } else {
            val cat = unit.category
            val nm = unit.name
            return when {
                nm.contains("ベネアス") -> "npc_vc_beneas"
                nm.contains("ナグーザーバラ") -> "npc_vc_naguzabara"
                nm.contains("ワルター") || nm.contains("コボルド") -> "art_kobold_boss"
                nm.contains("デミアン") -> "npc_demian"
                nm.contains("ゼガン") || nm.contains("ディアボロ") -> "race_barbaros_diabolo"
                nm.contains("ドレイクブロークン") -> "race_barbaros_drake_broken"
                nm.contains("ドレイク") -> if (nm.contains("竜") || unit.parts.size >= 3) "race_barbaros_drake_dragon" else "race_barbaros_drake"
                nm.contains("バジリスク") -> "race_barbaros_basilisk"
                nm.contains("ダークトロール") || nm.contains("トロール") -> "race_barbaros_darktroll"
                nm.contains("アルボル") -> "race_barbaros_albol"
                nm.contains("バーバヤガー") -> "race_barbaros_babayaga"
                nm.contains("ケンタウロス") -> "race_barbaros_centaur"
                nm.contains("スコーピオン") -> "race_barbaros_scissorscorpion"
                nm.contains("ドーン") -> "race_barbaros_dawn"
                nm.contains("ラミア") -> "race_barbaros_lamia"
                nm.contains("ラルヴァ") || nm.contains("ヴァンパイア") || nm.contains("ノスフェラトゥ") -> "race_barbaros_larva"
                nm.contains("ルカーシュ") || nm.contains("レブナント") -> "npc_lukasz_vanveiren"
                nm.contains("ホムンクルス") -> "race_alv"
                nm.contains("ガルン") || nm.contains("レッサーオーガ") -> "mon_barbaros"
                nm.contains("ジグカーン") || nm.contains("ガルーダ") -> "npc_cyk_jigkhan"
                nm.contains("キリアス") || nm.contains("マーティン") || nm.contains("売人") -> "race_shadow"
                nm.contains("盗賊") || nm.contains("密偵") -> "pc_scout_male"
                nm.contains("ドラゴン") || nm.contains("ワイバーン") -> "mon_dragon"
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

    fun createAvatarImageView(
        context: Context,
        spriteId: String,
        sizeDp: Int = 46,
        bgHex: String = "#131C31",
        borderHex: String = "#38BDF8"
    ): ImageView {
        ensureInitialized(context)
        val px = dp(context, sizeDp)
        val strokePx = dp(context, if (sizeDp >= 52) 2 else 1).coerceAtLeast(1)
        val cornerPx = px * 0.22f

        return ImageView(context).apply {
            val bmp = getRaw16x16Bitmap(spriteId)
            val drawable = BitmapDrawable(context.resources, bmp).apply {
                isFilterBitmap = true
                setAntiAlias(true)
                setDither(false)
            }
            setImageDrawable(drawable)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#1E293B"), Color.parseColor(bgHex))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = cornerPx
                setStroke(strokePx, Color.parseColor(borderHex))
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                }
            }
            clipToOutline = true
            setPadding(strokePx, strokePx, strokePx, strokePx)
            layoutParams = LinearLayout.LayoutParams(px, px)
        }
    }

    fun updateAvatarImageView(context: Context, imageView: ImageView, spriteId: String) {
        ensureInitialized(context)
        val bmp = getRaw16x16Bitmap(spriteId)
        val drawable = BitmapDrawable(context.resources, bmp).apply {
            isFilterBitmap = true
            setAntiAlias(true)
            setDither(false)
        }
        imageView.setImageDrawable(drawable)
    }

    fun showPortraitPreviewDialog(
        context: Context,
        spriteId: String,
        titleText: String,
        subtitleText: String = ""
    ) {
        ensureInitialized(context)
        val sheet = BottomSheetDialog(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#111C33"), Color.parseColor("#090F1D"))
            ).apply {
                cornerRadii = floatArrayOf(
                    dpF(context, 22f), dpF(context, 22f),
                    dpF(context, 22f), dpF(context, 22f),
                    0f, 0f, 0f, 0f
                )
                setStroke(dp(context, 1), Color.parseColor("#2A3F66"))
            }
            setPadding(dp(context, 22), dp(context, 12), dp(context, 22), dp(context, 22))
        }

        root.addView(View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 99f)
                setColor(Color.parseColor("#475569"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(context, 42), dp(context, 4)).apply {
                bottomMargin = dp(context, 16)
            }
        })

        val frameOuter = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#1E3A5F"), Color.parseColor("#0F172A"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 26f)
                setStroke(dp(context, 2), Color.parseColor("#FBBF24"))
            }
            setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 14) }
        }
        frameOuter.addView(
            createAvatarImageView(
                context = context,
                spriteId = spriteId,
                sizeDp = 224,
                bgHex = "#0B1120",
                borderHex = "#7DD3FC"
            )
        )
        root.addView(frameOuter)

        root.addView(TextView(context).apply {
            text = titleText
            textSize = 16.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })

        if (subtitleText.isNotBlank()) {
            root.addView(TextView(context).apply {
                text = subtitleText
                textSize = 12.0f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#BAE6FD"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(context, 99f)
                    setColor(Color.parseColor("#13233D"))
                    setStroke(dp(context, 1), Color.parseColor("#27446E"))
                }
                setPadding(dp(context, 14), dp(context, 5), dp(context, 14), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(context, 8) }
            })
        }

        root.addView(TextView(context).apply {
            text = "閉じる"
            textSize = 13.0f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            background = StyledChoiceDialog.buildSelectableCardDrawable(
                context,
                normalBgHex = "#1E293B",
                pressedBgHex = "#334155",
                strokeHex = "#475569",
                cornerDp = 99
            )
            setPadding(dp(context, 32), dp(context, 10), dp(context, 32), dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 16) }
            setOnClickListener { sheet.dismiss() }
        })

        sheet.setContentView(root)
        sheet.setOnShowListener {
            val bottomSheet = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundColor(Color.TRANSPARENT)
            if (bottomSheet != null) {
                BottomSheetBehavior.from(bottomSheet).state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        sheet.show()
    }

    fun showSpritePickerDialog(
        context: Context,
        currentCustomId: String,
        autoDetectedId: String,
        onSelected: (String) -> Unit
    ) {
        ensureInitialized(context)
        val normCurrent = NpcPixelArtCatalog.normalizeId(currentCustomId)
        val sheet = BottomSheetDialog(context)

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#111C33"), Color.parseColor("#0B1120"))
            ).apply {
                cornerRadii = floatArrayOf(
                    dpF(context, 20f), dpF(context, 20f),
                    dpF(context, 20f), dpF(context, 20f),
                    0f, 0f, 0f, 0f
                )
            }
            setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 14))
        }

        val headRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(context).apply {
            text = "🖼 高精細キャラクター顔グラフィック選択"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(context).apply {
            text = "✕ 閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            setOnClickListener { sheet.dismiss() }
        })
        outer.addView(headRow)

        outer.addView(TextView(context).apply {
            text = "①種族➔②職業からの自動判定（公式フルカラー優先）、またはお好みの高精細ポートレートに固定できます。"
            textSize = 11.0f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(context, 3), 0, dp(context, 8))
        })

        var activeFilter = "all" // "all" | "race" | "pc" | "barbaros" | "npc" | "other"
        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
        outer.addView(chipScroll)

        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun rebuildListAndChips() {
            chipRow.removeAllViews()
            val filters = listOf(
                "all" to "✨ すべて",
                "race" to "🎨 全種族・希少種",
                "pc" to "⚔ 技能・衣装",
                "barbaros" to "😈 蛮族14種",
                "npc" to "👑 ラクシア人物",
                "other" to "🐉 従者・魔物"
            )
            for ((fKey, fLabel) in filters) {
                val sel = activeFilter == fKey
                chipRow.addView(TextView(context).apply {
                    text = fLabel
                    textSize = 11.2f
                    setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(context, 99f)
                        setColor(Color.parseColor(if (sel) "#0284C7" else "#162238"))
                        setStroke(dp(context, 1), Color.parseColor(if (sel) "#38BDF8" else "#283A5A"))
                    }
                    setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(context, 6) }
                    setOnClickListener {
                        activeFilter = fKey
                        rebuildListAndChips()
                    }
                })
            }

            listCol.removeAllViews()
            val items = mutableListOf<Pair<String, String>>()
            if (activeFilter == "all" || activeFilter == "pc" || activeFilter == "race") {
                items.add("" to "⚡ ①種族➔②職業から自動判定（現在: ${getSpriteLabel(autoDetectedId)}）")
            }
            if (activeFilter == "all" || activeFilter == "race") {
                items.addAll(ALL_SPRITES.filter { it.category == "race" }.map { it.id to "［種族］${it.label}" })
            }
            if (activeFilter == "all" || activeFilter == "pc") {
                items.addAll(ALL_SPRITES.filter { it.category == "pc" }.map { it.id to it.label })
            }
            if (activeFilter == "all" || activeFilter == "barbaros") {
                items.addAll(ALL_SPRITES.filter { it.category == "barbaros" }.map { it.id to "［蛮族］${it.label}" })
            }
            if (activeFilter == "all" || activeFilter == "npc") {
                items.addAll(NpcPixelArtCatalog.NPC_PORTRAIT_META.map { it.id to "［人物］${it.label}" })
            }
            if (activeFilter == "all" || activeFilter == "other") {
                items.addAll(
                    ALL_SPRITES.filter { it.category in setOf("companion", "monster") }
                        .map { it.id to "［${if (it.category == "companion") "従者" else "魔物"}］${it.label}" }
                )
            }

            items.forEachIndexed { idx, (id, labelText) ->
                val previewId = id.ifEmpty { autoDetectedId }
                val isActive = normCurrent == id
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    background = StyledChoiceDialog.buildSelectableCardDrawable(
                        context,
                        normalBgHex = if (isActive) "#1E3A5F" else "#151F33",
                        pressedBgHex = "#253B5E",
                        strokeHex = if (isActive) "#38BDF8" else "#2B3D5C",
                        cornerDp = 12
                    )
                    setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { if (idx < items.lastIndex) bottomMargin = dp(context, 7) }
                    setOnClickListener {
                        sheet.dismiss()
                        onSelected(id)
                    }
                }

                row.addView(
                    createAvatarImageView(
                        context = context,
                        spriteId = previewId,
                        sizeDp = 50,
                        bgHex = "#0B1120",
                        borderHex = if (isActive) "#FACC15" else "#475569"
                    ).apply {
                        (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 11)
                    }
                )

                row.addView(TextView(context).apply {
                    text = (if (isActive) "★ " else "") + labelText
                    textSize = 12.8f
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (isActive) "#FDE047" else "#F1F5F9"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })

                listCol.addView(row)
            }
        }

        rebuildListAndChips()

        val screenH = context.resources.displayMetrics.heightPixels.coerceAtLeast(dp(context, 520))
        val scroll = ScrollView(context).apply {
            addView(listCol)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * 0.62f).toInt()
            )
        }
        outer.addView(scroll)

        sheet.setContentView(outer)
        sheet.setOnShowListener {
            val bottomSheet = sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundColor(Color.TRANSPARENT)
            if (bottomSheet != null) {
                BottomSheetBehavior.from(bottomSheet).state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        sheet.show()
    }
}
