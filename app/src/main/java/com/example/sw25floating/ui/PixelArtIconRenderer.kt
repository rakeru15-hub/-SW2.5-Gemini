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
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.combat.CombatUnit
import com.example.sw25floating.data.WorldNpc
import kotlin.math.min

/**
 * 公式イラスト準拠・現代的キャラクター＆NPCアイコンレンダラー
 * - ドット絵を廃止し、ルールブックPDF画像から作成した 128×128 現代的アバター＆円形メダリオン駒をアンチエイリアス描画
 * - assets/modern_icons_128.pak（高圧縮WebPバイナリパック＋RGB_565オンデマンドLruCache）で容量とメモリ消費を最小化
 */
object PixelArtIconRenderer {

    data class ModernIconSpec(
        val id: String,
        val label: String,
        val category: String // "pc" | "companion" | "monster"
    )

    val ALL_SPRITES: List<ModernIconSpec> = listOf(
        ModernIconSpec("pc_knight", "剣士・重装ファイター", "pc"),
        ModernIconSpec("pc_fencer", "軽戦士・フェンサー", "pc"),
        ModernIconSpec("pc_grappler", "拳闘士・グラップラー", "pc"),
        ModernIconSpec("pc_archer", "弓手・シューター／レンジャー", "pc"),
        ModernIconSpec("pc_gunner", "魔動機師・マギテックガンナー", "pc"),
        ModernIconSpec("pc_mage", "魔術師・ソーサラー／コンジャラー", "pc"),
        ModernIconSpec("pc_priest", "神官・プリースト", "pc"),
        ModernIconSpec("pc_fairy", "妖精使い・ドルイド", "pc"),
        ModernIconSpec("pc_scout", "斥候・スカウト／盗賊", "pc"),
        ModernIconSpec("pc_bard", "吟遊詩人・バード", "pc"),
        ModernIconSpec("pc_warleader", "軍師・ウォーリーダー", "pc"),
        ModernIconSpec("pc_elf", "エルフの冒険者", "pc"),
        ModernIconSpec("pc_dwarf", "ドワーフの重戦士", "pc"),
        ModernIconSpec("pc_tabbit", "タビットの魔導学者", "pc"),
        ModernIconSpec("pc_runefolk", "ルーンフォーク", "pc"),
        ModernIconSpec("pc_lildraken", "リルドラケン（竜人戦士）", "pc"),
        ModernIconSpec("pc_nightmare", "ナイトメア（異貌の冒険者）", "pc"),

        ModernIconSpec("comp_mount", "契約騎獣・ウォーホース", "companion"),
        ModernIconSpec("comp_golem", "使役ゴーレム", "companion"),
        ModernIconSpec("comp_fellow", "同行フェロー", "companion"),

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
        Bitmap.createBitmap(128, 128, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.parseColor("#1E293B"))
        }
    }

    private val smoothPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isDither = true
    }
    private val smoothAlphaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isDither = true
    }
    private val medallionSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = Color.parseColor("#55E2E8F0")
    }
    private val clipPath = Path()
    private val srcRect = Rect()

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun ensureInitialized(context: Context) {
        NpcPixelArtCatalog.ensureLoaded(context)
    }

    fun hasValidSprite(spriteId: String): Boolean {
        val norm = NpcPixelArtCatalog.normalizeId(spriteId)
        return spriteMap.containsKey(norm) || NpcPixelArtCatalog.hasPortrait(norm)
    }

    fun getSpriteLabel(spriteId: String): String =
        spriteMap[spriteId]?.label ?: NpcPixelArtCatalog.getLabel(spriteId) ?: "剣士・重装ファイター"

    /**
     * 128×128 現代的キャラクターアイコン Bitmap を取得（互換メソッド名維持）
     */
    fun getRaw16x16Bitmap(spriteId: String): Bitmap {
        return NpcPixelArtCatalog.decodeModernIcon(spriteId) ?: fallbackBitmap
    }

    fun getScaledCrispBitmap(spriteId: String, pixelScale: Int = 1): Bitmap {
        return getRaw16x16Bitmap(spriteId)
    }

    /**
     * ヘクスマップ盤面の指定領域へ、アンチエイリアス円形メダリオン駒として現代的イラストを描画
     */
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

        medallionSheenPaint.alpha = 95
        canvas.drawCircle(cx, cy, radius, medallionSheenPaint)
    }

    /**
     * 半透明アルファ付きで円形メダリオン駒を描画（移動元の残像ゴースト・移動先プレビュー用）
     */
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

    fun resolveForSpeaker(speakerName: String, speakerTitle: String = ""): String =
        NpcPixelArtCatalog.resolveByNameAndTraits(speakerName, speakerTitle)

    fun resolveForCharacterSheet(sheet: CharacterSheet): String {
        val explicit = NpcPixelArtCatalog.normalizeId(sheet.pixelIconId.trim())
        if (explicit.isNotEmpty() && hasValidSprite(explicit)) return explicit

        val race = sheet.race
        val topSkill = CharacterSheet.SKILL_DEFS
            .map { it.key to sheet.skillLevel(it.key) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first.orEmpty()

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
            return when {
                nm.contains("ベネアス") -> "npc_vc_beneas"
                nm.contains("ナグーザーバラ") -> "npc_vc_naguzabara"
                nm.contains("ワルター") -> "npc_vc_walter"
                nm.contains("デミアン") -> "npc_demian"
                nm.contains("ゼガン") || nm.contains("ディアボロ") -> "npc_zegan"
                nm.contains("ルカーシュ") || nm.contains("レブナント") -> "npc_lukasz_vanveiren"
                nm.contains("ホムンクルス") || nm.contains("マリア") -> "npc_homunculus_maria"
                nm.contains("ガルン") || nm.contains("レッサーオーガ") -> "npc_grz_garun"
                nm.contains("キリアス") || nm.contains("マーティン") || nm.contains("売人") -> "npc_night_eye_dealer"
                nm.contains("盗賊") || nm.contains("密偵") -> "pc_scout"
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
     * 現代的スクワークル角丸クリッピング＆グラスボーダー枠付きのキャラクターアイコン ImageView を生成
     */
    fun createAvatarImageView(
        context: Context,
        spriteId: String,
        sizeDp: Int = 44,
        bgHex: String = "#131C31",
        borderHex: String = "#38BDF8"
    ): ImageView {
        ensureInitialized(context)
        val px = dp(context, sizeDp)
        val strokePx = dp(context, if (sizeDp >= 50) 2 else 1).coerceAtLeast(1)
        val cornerPx = (px * 0.24f)

        return ImageView(context).apply {
            val bmp = getRaw16x16Bitmap(spriteId)
            val drawable = BitmapDrawable(context.resources, bmp).apply {
                isFilterBitmap = true
                setAntiAlias(true)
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
        }
        imageView.setImageDrawable(drawable)
    }

    /**
     * 公式イラストアイコンの高精細拡大プレビューダイアログ
     */
    fun showPortraitPreviewDialog(
        context: Context,
        spriteId: String,
        titleText: String,
        subtitleText: String = ""
    ) {
        ensureInitialized(context)
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(context, 22), dp(context, 20), dp(context, 22), dp(context, 14))
        }
        outer.addView(
            createAvatarImageView(
                context = context,
                spriteId = spriteId,
                sizeDp = 148,
                bgHex = "#0B1120",
                borderHex = "#38BDF8"
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(context, 12)
            }
        )
        outer.addView(TextView(context).apply {
            text = titleText
            textSize = 15.2f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        if (subtitleText.isNotBlank()) {
            outer.addView(TextView(context).apply {
                text = subtitleText
                textSize = 11.8f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(context, 4), 0, 0)
            })
        }
        AlertDialog.Builder(context)
            .setView(outer)
            .setPositiveButton("閉じる", null)
            .show()
    }

    /**
     * 現代的キャラクターアイコン選択ダイアログ
     */
    fun showSpritePickerDialog(
        context: Context,
        currentCustomId: String,
        autoDetectedId: String,
        onSelected: (String) -> Unit
    ) {
        ensureInitialized(context)
        val normCurrent = NpcPixelArtCatalog.normalizeId(currentCustomId)
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 10))
        }
        outer.addView(TextView(context).apply {
            text = "🖼 キャラクターアイコン選択"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(context, 4))
        })
        outer.addView(TextView(context).apply {
            text = "公式ルルブイラストから作成した現代的アイコン（高圧縮WebPパック）から選択・固定できます。"
            textSize = 11.2f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(context, 10))
        })

        var dlgRef: AlertDialog? = null
        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val selectable = listOf("" to "⚡ 種族・最高技能から自動判定（現在: ${getSpriteLabel(autoDetectedId)}）") +
            ALL_SPRITES.filter { it.category != "monster" }.map { it.id to it.label } +
            NpcPixelArtCatalog.NPC_PORTRAIT_META.map { it.id to "［ラクシア人物］${it.label}" } +
            ALL_SPRITES.filter { it.category == "monster" }.map { it.id to "［魔物・エネミー］${it.label}" }

        selectable.forEachIndexed { idx, (id, labelText) ->
            val previewId = id.ifEmpty { autoDetectedId }
            val isActive = normCurrent == id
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
                    cornerDp = 12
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
                    sizeDp = 46,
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
                (screenH * 0.58f).toInt()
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
