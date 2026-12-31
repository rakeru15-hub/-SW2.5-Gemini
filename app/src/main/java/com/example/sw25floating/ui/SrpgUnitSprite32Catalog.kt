package com.example.sw25floating.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.example.sw25floating.combat.CombatUnit
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

/**
 * 熟練戦闘ヘクスマップ専用の 32×32 全身ドット絵ユニットカタログ（assets/srpg_units_32.bin・約4.7KB）
 * - マップ上での敵味方・兵種・武器シルエットの瞬時判別性（GBA系SRPGスタイル）を最優先した32×32全身ドット絵
 * - 4bitインデックス＋GZIP圧縮＋陣営パレット切り替え（味方ブルー／同行ティール／敵レッド／ボス深紅金）で超軽量化を実現
 */
object SrpgUnitSprite32Catalog {

    const val PAL_ALLY_BLUE = 0
    const val PAL_FELLOW_TEAL = 1
    const val PAL_ENEMY_RED = 2
    const val PAL_BOSS_CRIMSON = 3

    @Volatile
    private var isLoaded: Boolean = false
    private var palettes: Array<IntArray> = emptyArray()
    private val packedSprites = HashMap<String, ByteArray>(48)
    private val bitmapCache = HashMap<String, Bitmap>(96)
    private val haloCache = HashMap<String, Bitmap>(96)

    private val nearestPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val alphaNearestPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val srcRect32 = Rect(0, 0, 32, 32)

    private val fallback32: Bitmap by lazy {
        Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    }

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (isLoaded) return
        try {
            context.applicationContext.assets.open("srpg_units_32.bin").use { rawIn ->
                DataInputStream(BufferedInputStream(GZIPInputStream(rawIn))).use { dis ->
                    val m0 = dis.readByte().toInt().toChar()
                    val m1 = dis.readByte().toInt().toChar()
                    val m2 = dis.readByte().toInt().toChar()
                    val m3 = dis.readByte().toInt().toChar()
                    if ("$m0$m1$m2$m3" != "SU32") return

                    val version = dis.readUnsignedShort()
                    if (version != 1) return
                    val palCount = dis.readUnsignedShort()
                    val unitCount = dis.readUnsignedShort()

                    val pals = Array(palCount) { IntArray(16) }
                    for (p in 0 until palCount) {
                        for (c in 0 until 16) {
                            pals[p][c] = dis.readInt()
                        }
                    }
                    palettes = pals

                    packedSprites.clear()
                    for (u in 0 until unitCount) {
                        val idLen = dis.readUnsignedShort()
                        val idBytes = ByteArray(idLen)
                        dis.readFully(idBytes)
                        val uid = String(idBytes, Charsets.UTF_8)
                        val px4 = ByteArray(512)
                        dis.readFully(px4)
                        packedSprites[uid] = px4
                    }
                    isLoaded = true
                }
            }
        } catch (_: Exception) {
            // 万一失敗時も安全にフォールバック
        }
    }

    /**
     * CombatUnit から最適な 32×32 全身ドット絵ID と 陣営視認性パレット を決定
     */
    fun resolveForBoardUnit(unit: CombatUnit): Pair<String, Int> {
        if (unit.isAlly) {
            when (unit.companionType) {
                "mount" -> return "comp_mount" to PAL_ALLY_BLUE
                "golem" -> return "comp_golem" to PAL_FELLOW_TEAL
                "undead" -> return "mon_undead" to PAL_FELLOW_TEAL
                "fellow" -> {
                    val fSk = unit.fellowProfile?.skillsSummary.orEmpty()
                    val fSprite = when {
                        fSk.contains("グラップラー") -> "pc_grappler"
                        fSk.contains("フェンサー") -> "pc_fencer"
                        fSk.contains("マギテック") || fSk.contains("シューター") -> "pc_gunner"
                        fSk.contains("プリースト") -> "pc_priest"
                        fSk.contains("ソーサラー") || fSk.contains("コンジャラー") -> "pc_mage"
                        unit.race.contains("ドワーフ") -> "pc_dwarf"
                        unit.race.contains("エルフ") -> "pc_elf"
                        else -> "comp_fellow"
                    }
                    return fSprite to PAL_FELLOW_TEAL
                }
            }

            // カスタム指定のPC/魔物キーが32×32全身カタログに直接存在すればそれを使用
            val custom = unit.pixelIconId.trim()
            if (custom.isNotEmpty() && packedSprites.containsKey(custom)) {
                return custom to PAL_ALLY_BLUE
            }

            val race = unit.race
            if (race.contains("タビット")) return "pc_tabbit" to PAL_ALLY_BLUE
            if (race.contains("ルーンフォーク")) {
                return (if (unit.skillLv("lvMag") > 0) "pc_gunner" else "pc_runefolk") to PAL_ALLY_BLUE
            }
            if (race.contains("リルドラケン")) return "pc_lildraken" to PAL_ALLY_BLUE
            if (race.contains("ナイトメア")) return "pc_nightmare" to PAL_ALLY_BLUE

            val topSk = unit.skillLevels.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key.orEmpty()
            val key = when (topSk) {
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
                "lvWar", "lvSag", "lvAlc" -> "pc_warleader"
                "lvRid" -> "comp_mount"
                else -> when {
                    unit.currentWeapon().attackKind == "gun" -> "pc_gunner"
                    unit.currentWeapon().attackKind == "shoot" -> "pc_archer"
                    unit.magicPower > 0 -> "pc_mage"
                    race.contains("ドワーフ") -> "pc_dwarf"
                    race.contains("エルフ") -> "pc_elf"
                    else -> "pc_knight"
                }
            }
            return key to PAL_ALLY_BLUE
        } else {
            val nm = unit.name
            val cat = unit.category
            val isBossTier = unit.swordShards > 0 || unit.treasureEnhancements.isNotEmpty() || unit.parts.size > 1
            val bossPal = PAL_BOSS_CRIMSON
            val enemyPal = if (isBossTier) PAL_BOSS_CRIMSON else PAL_ENEMY_RED

            return when {
                nm.contains("ベネアス") -> "boss_assassin" to bossPal
                nm.contains("ナグーザーバラ") -> "boss_drake" to bossPal
                nm.contains("ワルター") -> "boss_kobold" to bossPal
                nm.contains("デミアン") || nm.contains("ゼガン") || nm.contains("ディアボロ") -> "boss_demonlord" to bossPal
                nm.contains("ルカーシュ") || nm.contains("ハイレブナント") -> "boss_revenant" to bossPal
                nm.contains("ホムンクルス") || nm.contains("マリア") -> "boss_homunculus" to bossPal
                nm.contains("キリアス") || nm.contains("マーティン") || nm.contains("売人") || nm.contains("盗賊") || nm.contains("密偵") -> "pc_scout" to enemyPal
                nm.contains("弓") || nm.contains("アーチャー") || nm.contains("シューター") -> "pc_archer" to enemyPal
                nm.contains("魔術") || nm.contains("シャーマン") || nm.contains("ソーサラー") -> "pc_mage" to enemyPal
                nm.contains("ドレイク") -> "boss_drake" to enemyPal
                nm.contains("ドラゴン") || nm.contains("ワイバーン") -> "mon_dragon" to enemyPal
                cat.contains("アンデッド") -> "mon_undead" to enemyPal
                cat.contains("魔神") -> "mon_demon" to enemyPal
                cat.contains("魔動機") -> "mon_magitech" to enemyPal
                cat.contains("魔法生物") -> "mon_construct" to enemyPal
                cat.contains("動物") || cat.contains("植物") -> "mon_beast" to enemyPal
                cat.contains("幻獣") -> (if (unit.level >= 7) "mon_dragon" else "mon_beast") to enemyPal
                cat.contains("人族") || isBossTier -> "mon_boss" to bossPal
                else -> "mon_barbaros" to enemyPal
            }
        }
    }

    @Synchronized
    fun getBitmap32(spriteKey: String, paletteIdx: Int): Bitmap {
        if (palettes.isEmpty()) return fallback32
        val safePal = paletteIdx.coerceIn(0, palettes.lastIndex)
        val cacheKey = "$spriteKey#$safePal"
        bitmapCache[cacheKey]?.let { return it }

        val packed = packedSprites[spriteKey] ?: packedSprites["pc_knight"] ?: return fallback32
        val pal = palettes[safePal]
        val argb = IntArray(32 * 32)
        var outIdx = 0
        for (i in 0 until 512) {
            val b = packed[i].toInt() and 0xFF
            val hi = (b ushr 4) and 0x0F
            val lo = b and 0x0F
            argb[outIdx++] = if (hi == 0) 0 else pal[hi]
            argb[outIdx++] = if (lo == 0) 0 else pal[lo]
        }
        val bmp = Bitmap.createBitmap(argb, 32, 32, Bitmap.Config.ARGB_8888)
        bitmapCache[cacheKey] = bmp
        return bmp
    }

    /**
     * 暗い森や奈落・市街地タイル上でも輪郭が埋没しないよう、1px外周コントラストハローを生成してキャッシュ
     */
    @Synchronized
    private fun getContrastHalo32(spriteKey: String, paletteIdx: Int, haloColor: Int): Bitmap {
        val cacheKey = "$spriteKey#$paletteIdx#$haloColor"
        haloCache[cacheKey]?.let { return it }
        val base = getBitmap32(spriteKey, paletteIdx)
        if (base === fallback32) return fallback32

        val src = IntArray(32 * 32)
        base.getPixels(src, 0, 32, 0, 0, 32, 32)
        val dst = IntArray(32 * 32)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                if (src[y * 32 + x] != 0) continue
                var touch = false
                if (x > 0 && src[y * 32 + (x - 1)] != 0) touch = true
                else if (x < 31 && src[y * 32 + (x + 1)] != 0) touch = true
                else if (y > 0 && src[(y - 1) * 32 + x] != 0) touch = true
                else if (y < 31 && src[(y + 1) * 32 + x] != 0) touch = true
                if (touch) dst[y * 32 + x] = haloColor
            }
        }
        val haloBmp = Bitmap.createBitmap(dst, 32, 32, Bitmap.Config.ARGB_8888)
        haloCache[cacheKey] = haloBmp
        return haloBmp
    }

    /**
     * ヘクスマップ盤面に 32×32 全身ドット絵を最近傍補間（ボケなし）＋外周コントラストハロー付きで鮮明描画
     */
    fun drawBoardUnit32(
        canvas: Canvas,
        unit: CombatUnit,
        dstRect: RectF,
        isCurrentTurn: Boolean = false,
        isSelected: Boolean = false
    ) {
        val (key, palIdx) = resolveForBoardUnit(unit)
        val haloCol = when {
            isCurrentTurn -> Color.parseColor("#CCFDE047")
            isSelected -> Color.parseColor("#CC38BDF8")
            unit.isAlly -> Color.parseColor("#88BAE6FD")
            else -> Color.parseColor("#88FECDD3")
        }
        val halo = getContrastHalo32(key, palIdx, haloCol)
        val bmp = getBitmap32(key, palIdx)
        canvas.drawBitmap(halo, srcRect32, dstRect, nearestPaint)
        canvas.drawBitmap(bmp, srcRect32, dstRect, nearestPaint)
    }

    /**
     * 移動元ゴースト残像・移動先プレビュー用に半透明で 32×32 全身ドット絵を描画
     */
    fun drawBoardUnit32WithAlpha(
        canvas: Canvas,
        unit: CombatUnit,
        dstRect: RectF,
        alpha: Int
    ) {
        val (key, palIdx) = resolveForBoardUnit(unit)
        val bmp = getBitmap32(key, palIdx)
        alphaNearestPaint.alpha = alpha.coerceIn(25, 255)
        canvas.drawBitmap(bmp, srcRect32, dstRect, alphaNearestPaint)
    }
}
