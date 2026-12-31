package com.example.sw25floating.combat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.SrpgUnitSprite32Catalog
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * エピックトレジャリー p.68〜81『熟練戦闘』用 ラクシア地形対応ヘクスマップ（1ヘクス ＝ 1m）2D SRPG 盤面ビュー
 * - ラクシア各地の風土・市街地建物・運河と石橋・迷宮石柱・魔動鉄道・魔域結晶を描画
 * - 建物・水路を自動迂回するBFS移動可能範囲（水色＝制限1〜3m / 翠緑＝通常4〜移動力m / 赤枠＝移動妨害圏）
 * - 初期配置ゾーン（味方配置圏・敵配置圏・遭遇距離ルーラー・初期位置アンカー）を明快に可視化
 * - 「どこからどこへ動いたか」が直感的に分かる【元位置ゴースト残像 ＋ 太矢印ベクトル ＋ ステップ番号】（敵AI移動も含めラウンド中保持）
 * - 移動先タップ時は到達ヘクスに半透明ゴースト駒＋矢印をプレビュー表示
 */
class ExpertSrpgBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var engine: BasicCombatEngine? = null
    var selectedUnitId: String? = null
    var overlayPreview: ExpertBoardOverlayPreview? = null
    var showInterceptionZones: Boolean = true
    var showRoundMovementTrails: Boolean = true

    var onUnitTapped: ((CombatUnit) -> Unit)? = null
    var onGridCoordinateTapped: ((Double, Double) -> Unit)? = null

    private val sqrt3F = sqrt(3f)

    private var camMx: Double = 0.0
    private var camMy: Double = 8.0
    private var hexRadiusPx: Float = dpF(18f)
    private var hasAutoFittedOnce: Boolean = false

    private val reusableHexPath = Path()
    private val motifPath = Path()
    private val arrowHeadPath = Path()
    private val spriteDstRect = RectF()
    private val badgeRect = RectF()
    private val motifRect = RectF()

    private fun dpF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun spF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val hexSpacingPx: Float
        get() = sqrt3F * hexRadiusPx

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#080F1C")
        style = Paint.Style.FILL
    }
    init {
        PixelArtIconRenderer.ensureInitialized(context)
        SrpgUnitSprite32Catalog.ensureLoaded(context)
    }

    private val hexBaseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val hexGridStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.0f)
    }
    private val motifFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val motifStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.2f)
        strokeCap = Paint.Cap.ROUND
    }
    private val hexHighlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val hexHighlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.8f)
    }
    private val startHexStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.8f)
        pathEffect = DashPathEffect(floatArrayOf(dpF(4f), dpF(3f)), 0f)
    }
    private val pathOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC020617")
        style = Paint.Style.STROKE
        strokeWidth = dpF(4.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pathLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(2.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arrowHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val hexMeterHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7DD3FC")
        textSize = spF(8.2f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }
    private val stepNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = spF(9.2f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val stepCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pieceBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pieceRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val nameTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = spF(9.3f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1f)
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = spF(9.3f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val hudBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F172A")
        style = Paint.Style.FILL
    }
    private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        textSize = spF(9.8f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            hexRadiusPx = (hexRadiusPx * detector.scaleFactor).coerceIn(dpF(9f), dpF(38f))
            invalidate()
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (!scaleDetector.isInProgress) {
                val sp = hexSpacingPx.coerceAtLeast(1f)
                camMx += distanceX / sp
                camMy -= distanceY / sp
                invalidate()
            }
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val eng = engine ?: return true
            val tappedHex = screenToHex(e.x, e.y)

            val unitOnHex = eng.units.firstOrNull {
                it.isActiveOnField() && it.companionType != "fellow" &&
                    it.displayHexQ == tappedHex.q && it.displayHexR == tappedHex.r
            }
            if (unitOnHex != null) {
                selectedUnitId = unitOnHex.id
                onUnitTapped?.invoke(unitOnHex)
                invalidate()
                return true
            }

            onGridCoordinateTapped?.invoke(tappedHex.q.toDouble(), tappedHex.r.toDouble())
            invalidate()
            return true
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    private fun hexToScreen(q: Int, r: Int): Pair<Float, Float> {
        val (mx, my) = HexCoord(q, r).toMeterCartesian()
        val sp = hexSpacingPx
        val sx = (width / 2f) + ((mx - camMx) * sp).toFloat()
        val sy = (height / 2f) - ((my - camMy) * sp).toFloat()
        return sx to sy
    }

    private fun screenToHex(sx: Float, sy: Float): HexCoord {
        val sp = hexSpacingPx.coerceAtLeast(1f)
        val mx = camMx + (sx - width / 2f) / sp
        val my = camMy - (sy - height / 2f) / sp
        return HexCoord.fromMeterCartesian(mx, my)
    }

    private fun buildHexPolygonPath(cx: Float, cy: Float, radius: Float): Path {
        reusableHexPath.reset()
        for (i in 0 until 6) {
            val angleRad = Math.toRadians(60.0 * i - 30.0)
            val vx = cx + (radius * cos(angleRad)).toFloat()
            val vy = cy + (radius * sin(angleRad)).toFloat()
            if (i == 0) reusableHexPath.moveTo(vx, vy) else reusableHexPath.lineTo(vx, vy)
        }
        reusableHexPath.close()
        return reusableHexPath
    }

    fun fitAllUnits() {
        val eng = engine ?: return
        ExpertCombatRules.assignSnappedDisplayHexes(eng.units, eng.expertSkirmishAreas, eng.terrainMap)
        val active = eng.units.filter { it.isActiveOnField() && it.companionType != "fellow" }
        if (active.isEmpty()) {
            camMx = 0.0
            camMy = eng.expertEncounterDistanceM * 0.43
            hexRadiusPx = dpF(16f)
            invalidate()
            return
        }
        val pts = active.map { HexCoord(it.displayHexQ, it.displayHexR).toMeterCartesian() }
        val minMx = pts.minOf { it.first } - 4.2
        val maxMx = pts.maxOf { it.first } + 4.2
        val minMy = pts.minOf { it.second } - 3.8
        val maxMy = pts.maxOf { it.second } + 3.8
        camMx = (minMx + maxMx) / 2.0
        camMy = (minMy + maxMy) / 2.0

        if (width > 20 && height > 20) {
            val spanX = (maxMx - minMx).coerceAtLeast(10.0).toFloat()
            val spanY = (maxMy - minMy).coerceAtLeast(10.0).toFloat()
            val targetSpacing = min((width * 0.88f) / spanX, (height * 0.78f) / spanY)
            hexRadiusPx = (targetSpacing / sqrt3F).coerceIn(dpF(9.5f), dpF(28f))
            hasAutoFittedOnce = true
        }
        invalidate()
    }

    fun focusOnUnit(u: CombatUnit) {
        val (mx, my) = HexCoord(u.displayHexQ, u.displayHexR).toMeterCartesian()
        camMx = mx
        camMy = my
        selectedUnitId = u.id
        invalidate()
    }

    fun focusOnActiveUnit() {
        val u = engine?.activeUnit() ?: return
        focusOnUnit(u)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!hasAutoFittedOnce && w > 0 && h > 0) {
            fitAllUnits()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val eng = engine ?: return
        if (!hasAutoFittedOnce && width > 0 && height > 0) {
            fitAllUnits()
        }
        ExpertCombatRules.assignSnappedDisplayHexes(eng.units, eng.expertSkirmishAreas, eng.terrainMap)

        val visibleHexes = collectVisibleHexes()
        drawRaxiaTerrainHexGrid(canvas, eng, visibleHexes)
        drawInitialDeploymentZonesAndAnchors(canvas, eng, visibleHexes)
        drawReachableAndInterceptionHexes(canvas, eng, visibleHexes)
        drawSkirmishHexClusters(canvas, eng, visibleHexes)
        drawRoundMovementVectors(canvas, eng)
        drawOverlayPreviewOnHexes(canvas, eng, visibleHexes)
        drawPixelArtPiecesOnHexes(canvas, eng)
        drawTopLegendBar(canvas, eng)
    }

    private fun collectVisibleHexes(): List<HexCoord> {
        val sp = hexSpacingPx.coerceAtLeast(1f)
        val minMx = camMx - (width / 2f) / sp - 1.5
        val maxMx = camMx + (width / 2f) / sp + 1.5
        val minMy = camMy - (height / 2f) / sp - 1.5
        val maxMy = camMy + (height / 2f) / sp + 1.5

        val rMin = floor(minMy / (HexCoord.SQRT3 / 2.0)).toInt() - 1
        val rMax = ceil(maxMy / (HexCoord.SQRT3 / 2.0)).toInt() + 1
        val out = ArrayList<HexCoord>((rMax - rMin + 1) * 24)
        for (r in rMin..rMax) {
            val qMin = floor(minMx - 0.5 * r).toInt() - 1
            val qMax = ceil(maxMx - 0.5 * r).toInt() + 1
            for (q in qMin..qMax) {
                out.add(HexCoord(q, r))
            }
        }
        return out
    }

    // =========================================================================
    // 1. ラクシア世界の風土・建物・水路・石橋・樹木・鉄道タイル描画
    // =========================================================================
    private fun drawRaxiaTerrainHexGrid(
        canvas: Canvas,
        eng: BasicCombatEngine,
        visibleHexes: List<HexCoord>
    ) {
        val tMap = eng.terrainMap
        val innerR = hexRadiusPx - dpF(0.6f)
        val drawDetailMotifs = hexRadiusPx >= dpF(11.5f)

        for (h in visibleHexes) {
            val (sx, sy) = hexToScreen(h.q, h.r)
            val tile = tMap.tileAt(h)
            val band5m = ((h.r % 5) + 5) % 5 == 0 || ((h.q % 5) + 5) % 5 == 0
            hexBaseFillPaint.color = Color.parseColor(if (band5m) tile.fillHexA else tile.fillHexB)
            hexGridStrokePaint.color = Color.parseColor(tile.strokeHex)
            hexGridStrokePaint.strokeWidth = dpF(if (!tile.passableGround) 1.5f else 0.9f)

            val poly = buildHexPolygonPath(sx, sy, innerR)
            canvas.drawPath(poly, hexBaseFillPaint)
            canvas.drawPath(poly, hexGridStrokePaint)

            if (drawDetailMotifs && tile.motif != "none") {
                drawTileMotif(canvas, sx, sy, innerR, tile.motif)
            }
        }
    }

    private fun drawTileMotif(canvas: Canvas, cx: Float, cy: Float, r: Float, motif: String) {
        when (motif) {
            "building" -> {
                // 市街地の石造家屋：石壁＋三角赤瓦屋根＋明かり窓
                val w = r * 0.54f
                val wallTop = cy - r * 0.06f
                val wallBot = cy + r * 0.48f
                motifFillPaint.color = Color.parseColor("#475569")
                canvas.drawRect(cx - w, wallTop, cx + w, wallBot, motifFillPaint)

                motifPath.reset()
                motifPath.moveTo(cx, cy - r * 0.56f)
                motifPath.lineTo(cx + w * 1.18f, wallTop + dpF(1f))
                motifPath.lineTo(cx - w * 1.18f, wallTop + dpF(1f))
                motifPath.close()
                motifFillPaint.color = Color.parseColor("#991B1B")
                canvas.drawPath(motifPath, motifFillPaint)

                // 窓の明かり
                motifFillPaint.color = Color.parseColor("#FDE047")
                val win = (r * 0.14f).coerceAtLeast(dpF(1.8f))
                canvas.drawRect(cx - w * 0.55f, wallTop + r * 0.12f, cx - w * 0.55f + win, wallTop + r * 0.12f + win, motifFillPaint)
                canvas.drawRect(cx + w * 0.22f, wallTop + r * 0.12f, cx + w * 0.22f + win, wallTop + r * 0.12f + win, motifFillPaint)
            }

            "stall" -> {
                // 市場の露店・木箱バリケード
                val w = r * 0.46f
                motifFillPaint.color = Color.parseColor("#92400E")
                canvas.drawRect(cx - w, cy - r * 0.15f, cx + w, cy + r * 0.42f, motifFillPaint)
                motifFillPaint.color = Color.parseColor("#F59E0B")
                canvas.drawRect(cx - w * 1.05f, cy - r * 0.36f, cx + w * 1.05f, cy - r * 0.12f, motifFillPaint)
            }

            "water" -> {
                // 運河・水路の波紋
                motifStrokePaint.color = Color.parseColor("#38BDF8")
                val w = r * 0.42f
                canvas.drawLine(cx - w, cy - r * 0.16f, cx + w * 0.5f, cy - r * 0.16f, motifStrokePaint)
                canvas.drawLine(cx - w * 0.5f, cy + r * 0.18f, cx + w, cy + r * 0.18f, motifStrokePaint)
            }

            "bridge" -> {
                // 石橋・木桟橋の橋板と欄干
                val w = r * 0.52f
                motifFillPaint.color = Color.parseColor("#78350F")
                canvas.drawRect(cx - w, cy - r * 0.48f, cx + w, cy + r * 0.48f, motifFillPaint)
                motifStrokePaint.color = Color.parseColor("#FBBF24")
                canvas.drawLine(cx - w, cy - r * 0.48f, cx - w, cy + r * 0.48f, motifStrokePaint)
                canvas.drawLine(cx + w, cy - r * 0.48f, cx + w, cy + r * 0.48f, motifStrokePaint)
            }

            "tree" -> {
                // 森林の巨木（幹＋二段樹冠）
                motifFillPaint.color = Color.parseColor("#78350F")
                canvas.drawRect(cx - r * 0.13f, cy + r * 0.08f, cx + r * 0.13f, cy + r * 0.50f, motifFillPaint)
                motifFillPaint.color = Color.parseColor("#15803D")
                canvas.drawCircle(cx, cy - r * 0.06f, r * 0.42f, motifFillPaint)
                motifFillPaint.color = Color.parseColor("#22C55E")
                canvas.drawCircle(cx - r * 0.06f, cy - r * 0.18f, r * 0.28f, motifFillPaint)
            }

            "thicket" -> {
                motifStrokePaint.color = Color.parseColor("#4ADE80")
                canvas.drawLine(cx - r * 0.22f, cy + r * 0.18f, cx - r * 0.32f, cy - r * 0.06f, motifStrokePaint)
                canvas.drawLine(cx, cy + r * 0.18f, cx, cy - r * 0.12f, motifStrokePaint)
                canvas.drawLine(cx + r * 0.22f, cy + r * 0.18f, cx + r * 0.32f, cy - r * 0.06f, motifStrokePaint)
            }

            "wall", "pillar" -> {
                // 城塞壁・迷宮石柱
                val colBody = if (motif == "wall") "#92400E" else "#64748B"
                val colTop = if (motif == "wall") "#D97706" else "#CBD5E1"
                val w = r * 0.46f
                motifFillPaint.color = Color.parseColor(colBody)
                motifRect.set(cx - w, cy - w, cx + w, cy + w)
                canvas.drawRoundRect(motifRect, dpF(3f), dpF(3f), motifFillPaint)
                motifStrokePaint.color = Color.parseColor(colTop)
                canvas.drawRoundRect(motifRect, dpF(3f), dpF(3f), motifStrokePaint)
            }

            "rail" -> {
                // ドーデン横断鉄道レール＆枕木
                val w = r * 0.36f
                motifStrokePaint.color = Color.parseColor("#78350F")
                canvas.drawLine(cx - w * 1.15f, cy - r * 0.22f, cx + w * 1.15f, cy - r * 0.22f, motifStrokePaint)
                canvas.drawLine(cx - w * 1.15f, cy + r * 0.22f, cx + w * 1.15f, cy + r * 0.22f, motifStrokePaint)
                motifStrokePaint.color = Color.parseColor("#CBD5E1")
                canvas.drawLine(cx - w * 0.65f, cy - r * 0.52f, cx - w * 0.65f, cy + r * 0.52f, motifStrokePaint)
                canvas.drawLine(cx + w * 0.65f, cy - r * 0.52f, cx + w * 0.65f, cy + r * 0.52f, motifStrokePaint)
            }

            "scrap" -> {
                // 魔動機残骸＆マナタイトコア
                motifFillPaint.color = Color.parseColor("#475569")
                canvas.drawCircle(cx, cy, r * 0.44f, motifFillPaint)
                motifFillPaint.color = Color.parseColor("#38BDF8")
                canvas.drawCircle(cx, cy, r * 0.18f, motifFillPaint)
            }

            "crystal" -> {
                // 奈落の歪み結晶柱
                motifPath.reset()
                motifPath.moveTo(cx, cy - r * 0.56f)
                motifPath.lineTo(cx + r * 0.34f, cy + r * 0.08f)
                motifPath.lineTo(cx, cy + r * 0.48f)
                motifPath.lineTo(cx - r * 0.34f, cy + r * 0.08f)
                motifPath.close()
                motifFillPaint.color = Color.parseColor("#C026D3")
                canvas.drawPath(motifPath, motifFillPaint)
                motifStrokePaint.color = Color.parseColor("#F5D0FE")
                canvas.drawPath(motifPath, motifStrokePaint)
            }
        }
    }

    // =========================================================================
    // 2. 初期配置ゾーン（味方配置圏・敵配置圏・遭遇距離ルーラー・初期位置ピン）
    // =========================================================================
    private fun drawInitialDeploymentZonesAndAnchors(
        canvas: Canvas,
        eng: BasicCombatEngine,
        visibleHexes: List<HexCoord>
    ) {
        val isDeployOrPrepPhase = eng.phase in setOf(
            CombatPhase.SETUP,
            CombatPhase.PREP,
            CombatPhase.CHECK_KNOWLEDGE_INIT,
            CombatPhase.DEPLOY_FIRST,
            CombatPhase.DEPLOY_SECOND,
            CombatPhase.SECOND_PREP
        )
        val innerR = hexRadiusPx - dpF(1.4f)

        if (isDeployOrPrepPhase) {
            val foes = eng.enemies().filter { it.isActiveOnField() }
            val minDist = eng.expertEncounterDistanceM

            // 初期配置フェイズ中は「味方を配置可能なヘクス（青枠）」と「敵初期陣地（赤枠）」を視覚化
            for (h in visibleHexes) {
                if (!eng.terrainMap.isPassable(h.q, h.r, false)) continue
                if (h.r in -4..1) {
                    val legalForAlly = foes.all { e -> HexCoord.distance(h.q, h.r, e.hexQ, e.hexR) >= minDist }
                    if (legalForAlly) {
                        val (sx, sy) = hexToScreen(h.q, h.r)
                        val poly = buildHexPolygonPath(sx, sy, innerR)
                        hexHighlightFillPaint.color = Color.parseColor("#240284C7")
                        hexHighlightStrokePaint.color = Color.parseColor("#6638BDF8")
                        canvas.drawPath(poly, hexHighlightFillPaint)
                        if (h.r == 0 || h.r == 1) {
                            canvas.drawPath(poly, hexHighlightStrokePaint)
                        }
                    }
                } else if (h.r in (minDist - 1)..(minDist + 3)) {
                    val (sx, sy) = hexToScreen(h.q, h.r)
                    val poly = buildHexPolygonPath(sx, sy, innerR)
                    hexHighlightFillPaint.color = Color.parseColor("#22E11D48")
                    canvas.drawPath(poly, hexHighlightFillPaint)
                }
            }

            // 味方前線と敵前線の中間に「遭遇距離 D m」ルーラーピルを表示
            val midR = minDist / 2
            val midQ = -(midR / 2)
            val (mx, my) = hexToScreen(midQ, midR)
            val (allyFrontX, allyFrontY) = hexToScreen(0, 0)
            val (enemyFrontX, enemyFrontY) = hexToScreen(-(minDist / 2), minDist)

            startHexStrokePaint.color = Color.parseColor("#8838BDF8")
            canvas.drawLine(allyFrontX, allyFrontY - hexRadiusPx, enemyFrontX, enemyFrontY + hexRadiusPx, startHexStrokePaint)
            drawFloatingPill(
                canvas,
                mx,
                my,
                "↕ 初期遭遇距離 ${minDist}m（${minDist}ヘクス）｜ 青マスをタップして味方配置変更",
                "#0F172A",
                "#38BDF8"
            )
        } else if (showRoundMovementTrails && eng.round == 1) {
            // 第1ラウンド中は「初期配置だった元のヘクス（🚩初期）」を控えめにピン表示し、開幕からどこへ展開したか一目で分かるようにする！
            for (u in eng.units) {
                if (!u.isActiveOnField() || u.companionType == "fellow") continue
                val movedFromInit = u.displayHexQ != u.initialDeployHexQ || u.displayHexR != u.initialDeployHexR
                if (!movedFromInit) continue
                // 直近移動の元位置ゴーストと同じ座標ならそちらがより詳しく描画するため重複省略
                if (u.lastMoveRound == eng.round && u.lastMovedHexPath.isNotEmpty() &&
                    u.lastMovedHexPath.first().q == u.initialDeployHexQ &&
                    u.lastMovedHexPath.first().r == u.initialDeployHexR
                ) continue

                val (ix, iy) = hexToScreen(u.initialDeployHexQ, u.initialDeployHexR)
                startHexStrokePaint.color = Color.parseColor(if (u.isAlly) "#7738BDF8" else "#77FB7185")
                val poly = buildHexPolygonPath(ix, iy, hexRadiusPx - dpF(2.5f))
                canvas.drawPath(poly, startHexStrokePaint)
                if (hexRadiusPx >= dpF(13f)) {
                    hexMeterHintPaint.color = Color.parseColor(if (u.isAlly) "#93C5FD" else "#FDA4AF")
                    canvas.drawText("初期", ix, iy + dpF(3f), hexMeterHintPaint)
                }
            }
        }
    }

    // =========================================================================
    // 3. 障害物迂回BFSによる移動可能ヘクス＆移動妨害圏ハイライト
    // =========================================================================
    private fun drawReachableAndInterceptionHexes(
        canvas: Canvas,
        eng: BasicCombatEngine,
        visibleHexes: List<HexCoord>
    ) {
        val u = eng.activeUnit() ?: return
        if (!u.isAlly || u.companionType == "fellow") return
        if (eng.phase !in setOf(CombatPhase.TURN_FIRST, CombatPhase.TURN_SECOND)) return
        if (u.movedThisTurn != MoveType.NONE) return

        val limCap = min(3, u.moveSpeedMeters)
        val normCap = if (u.geographDeployed) limCap else u.moveSpeedMeters
        val canFly = u.flightBonus > 0
        val showMeterNumbers = hexRadiusPx >= dpF(15f)
        val innerR = hexRadiusPx - dpF(1.3f)

        // 建物・水路を迂回した実歩行距離マップ（1ステップ=1m）
        val bfsDistMap = eng.terrainMap.computeReachableDistanceMap(u.hexQ, u.hexR, normCap, canFly)

        val interceptSet = HashSet<HexCoord>()
        if (showInterceptionZones && !u.hasFeat("影走り")) {
            for (e in eng.activeEnemies()) {
                if (e.skirmishAreaId != null || e.isActionLocked() || e.attackKind != "melee") continue
                val reach = if (e.hasFeat("足さばき") || e.rawAbilities.any { a -> a.name.contains("足さばき") }) {
                    e.moveSpeedMeters
                } else {
                    min(3, e.moveSpeedMeters)
                }
                val eFly = e.flightBonus > 0
                for ((ih, ed) in eng.terrainMap.computeReachableDistanceMap(e.hexQ, e.hexR, reach, eFly)) {
                    if (ed <= reach) interceptSet.add(ih)
                }
            }
        }

        for (h in visibleHexes) {
            val d = bfsDistMap[h]
            val isIntercept = h in interceptSet && eng.terrainMap.isPassable(h.q, h.r, canFly)
            if (d != null && d in 1..normCap) {
                val (sx, sy) = hexToScreen(h.q, h.r)
                val poly = buildHexPolygonPath(sx, sy, innerR)
                if (d <= limCap) {
                    hexHighlightFillPaint.color = Color.parseColor("#3D06B6D4")
                    hexHighlightStrokePaint.color = Color.parseColor("#9922D3EE")
                } else {
                    hexHighlightFillPaint.color = Color.parseColor("#2E10B981")
                    hexHighlightStrokePaint.color = Color.parseColor("#7734D399")
                }
                canvas.drawPath(poly, hexHighlightFillPaint)
                canvas.drawPath(poly, hexHighlightStrokePaint)

                if (isIntercept) {
                    hexHighlightStrokePaint.color = Color.parseColor("#DDEF4444")
                    canvas.drawPath(poly, hexHighlightStrokePaint)
                }

                if (showMeterNumbers) {
                    hexMeterHintPaint.color = Color.parseColor(
                        when {
                            isIntercept -> "#FCA5A5"
                            d <= limCap -> "#A5F3FC"
                            else -> "#A7F3D0"
                        }
                    )
                    canvas.drawText("${d}m", sx, sy + innerR * 0.58f, hexMeterHintPaint)
                }
            } else if (isIntercept) {
                val (sx, sy) = hexToScreen(h.q, h.r)
                val poly = buildHexPolygonPath(sx, sy, innerR)
                hexHighlightFillPaint.color = Color.parseColor("#20EF4444")
                hexHighlightStrokePaint.color = Color.parseColor("#55EF4444")
                canvas.drawPath(poly, hexHighlightFillPaint)
                canvas.drawPath(poly, hexHighlightStrokePaint)
            }
        }
    }

    // =========================================================================
    // 4. 乱戦エリア（半径3〜6ヘクス圏）描画
    // =========================================================================
    private fun drawSkirmishHexClusters(
        canvas: Canvas,
        eng: BasicCombatEngine,
        visibleHexes: List<HexCoord>
    ) {
        if (eng.expertSkirmishAreas.isEmpty()) return
        val visSet = visibleHexes.toHashSet()
        val innerR = hexRadiusPx - dpF(1.0f)

        for (sk in eng.expertSkirmishAreas) {
            val rad = sk.radiusMeters(eng.units)
            val over = sk.isOverCapacity(eng.units)
            val parts = sk.totalSkirmishParts(eng.units)
            hexHighlightFillPaint.color = Color.parseColor(if (over) "#3BE11D48" else "#30F59E0B")
            hexHighlightStrokePaint.color = Color.parseColor(if (over) "#FB7185" else "#F59E0B")

            for (h in HexCoord.hexesInRange(sk.centerQ, sk.centerR, rad)) {
                if (h !in visSet) continue
                val (sx, sy) = hexToScreen(h.q, h.r)
                val poly = buildHexPolygonPath(sx, sy, innerR)
                canvas.drawPath(poly, hexHighlightFillPaint)
                if (HexCoord.distance(sk.centerQ, sk.centerR, h.q, h.r) == rad) {
                    canvas.drawPath(poly, hexHighlightStrokePaint)
                }
            }

            val (topSx, topSy) = hexToScreen(sk.centerQ - (rad / 2), sk.centerR + rad)
            val tag = if (over) "⚠超過乱戦(半径${rad}m/${parts}部位)" else "⚔乱戦エリア(半径${rad}m/${parts}部位)"
            drawFloatingPill(
                canvas, topSx, topSy - hexRadiusPx * 0.9f, tag,
                if (over) "#881337" else "#78350F",
                if (over) "#FB7185" else "#FBBF24"
            )
        }
    }

    // =========================================================================
    // 5. 「どこからどこへ動いたか」直感可視化（元位置ゴースト残像 ＋ 方向矢印ベクトル）
    //    - 味方も敵AIも、当該ラウンド中に移動した全ユニットの出発位置と矢印を保持！
    //    - 現在手番またはタップ選択中のユニットはステップ番号（1, 2, ...）と元位置ゴーストを強調表示！
    // =========================================================================
    private fun drawRoundMovementVectors(canvas: Canvas, eng: BasicCombatEngine) {
        if (!showRoundMovementTrails) return
        if (eng.round <= 0) return

        val activeId = eng.activeUnitId
        val movedUnits = eng.units.filter {
            it.isActiveOnField() && it.companionType != "fellow" &&
                it.lastMoveRound == eng.round && it.lastMovedHexPath.size >= 2
        }
        if (movedUnits.isEmpty()) return

        val ghostHalf = (hexRadiusPx * 0.50f).coerceIn(dpF(6f), dpF(17f))

        // 非選択ユニットを先に、現在手番/選択中ユニットを最前面に描画
        val sorted = movedUnits.sortedBy { if (it.id == activeId || it.id == selectedUnitId) 1 else 0 }
        for (u in sorted) {
            val isFocused = (u.id == activeId || u.id == selectedUnitId)
            val rawPath = u.lastMovedHexPath
            // 終点を現在のスナップ表示ヘクスに合わせて矢印の先端が必ず駒を指すようにする
            val path = rawPath.toMutableList().apply {
                val curDisp = HexCoord(u.displayHexQ, u.displayHexR)
                if (last() != curDisp) {
                    set(lastIndex, curDisp)
                }
            }
            val startHex = path.first()
            val endHex = path.last()
            if (startHex == endHex) continue

            val (stX, stY) = hexToScreen(startHex.q, startHex.r)
            val arrowColor = when {
                isFocused && u.isAlly -> Color.parseColor("#22D3EE")
                isFocused && !u.isAlly -> Color.parseColor("#FB923C")
                u.isAlly -> Color.parseColor("#AA38BDF8")
                else -> Color.parseColor("#AAF87171")
            }

            // 1. 出発ヘクス（元位置）の点線枠 ＋ キャラクター半透明ゴースト残像！
            startHexStrokePaint.color = arrowColor
            val polyStart = buildHexPolygonPath(stX, stY, hexRadiusPx - dpF(2.2f))
            canvas.drawPath(polyStart, startHexStrokePaint)

            val gHalf = (hexRadiusPx * 0.78f).coerceIn(dpF(11f), dpF(26f))
            spriteDstRect.set(stX - gHalf, stY - gHalf * 1.18f, stX + gHalf, stY + gHalf * 0.82f)
            SrpgUnitSprite32Catalog.drawBoardUnit32WithAlpha(
                canvas,
                u,
                spriteDstRect,
                alpha = if (isFocused) 130 else 90
            )
            if (hexRadiusPx >= dpF(13f)) {
                hexMeterHintPaint.color = Color.parseColor(if (u.isAlly) "#BAE6FD" else "#FECDD3")
                canvas.drawText("元位置", stX, stY + ghostHalf + dpF(7.5f), hexMeterHintPaint)
            }

            // 2. 踏破ステップを結ぶ縁取り付き方向ライン
            pathOutlinePaint.strokeWidth = dpF(if (isFocused) 5.0f else 3.6f)
            pathLinePaint.strokeWidth = dpF(if (isFocused) 2.8f else 2.0f)
            pathLinePaint.color = arrowColor

            for (i in 1 until path.size) {
                val (x0, y0) = hexToScreen(path[i - 1].q, path[i - 1].r)
                val (x1, y1) = hexToScreen(path[i].q, path[i].r)
                canvas.drawLine(x0, y0, x1, y1, pathOutlinePaint)
                canvas.drawLine(x0, y0, x1, y1, pathLinePaint)
            }

            // 3. フォーカス中ユニットは途中の 1m ステップ番号（1, 2, ...）も描画
            if (isFocused && path.size >= 3) {
                for (i in 1 until path.lastIndex) {
                    val (hx, hy) = hexToScreen(path[i].q, path[i].r)
                    stepCirclePaint.color = Color.parseColor(if (u.isAlly) "#CC0284C7" else "#CCC2410C")
                    canvas.drawCircle(hx, hy, dpF(8f), stepCirclePaint)
                    canvas.drawText("$i", hx, hy + dpF(3.1f), stepNumberPaint)
                }
            }

            // 4. 到達ヘクスの手前エッジにくっきりした方向矢印ヘッド（▶）を描画！
            val prev = path[path.lastIndex - 1]
            val (px, py) = hexToScreen(prev.q, prev.r)
            val (ex, ey) = hexToScreen(endHex.q, endHex.r)
            drawDirectionalArrowHead(
                canvas = canvas,
                fromX = px,
                fromY = py,
                toX = ex,
                toY = ey,
                pullBackPx = (hexRadiusPx * 0.72f).coerceAtLeast(dpF(9f)),
                headSizePx = dpF(if (isFocused) 8.5f else 6.8f),
                fillColor = arrowColor
            )
        }
    }

    private fun drawDirectionalArrowHead(
        canvas: Canvas,
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        pullBackPx: Float,
        headSizePx: Float,
        fillColor: Int
    ) {
        val angle = atan2((toY - fromY).toDouble(), (toX - fromX).toDouble())
        val tipX = toX - (pullBackPx * cos(angle)).toFloat()
        val tipY = toY - (pullBackPx * sin(angle)).toFloat()
        val wingAngle = Math.toRadians(28.0)
        val bx1 = tipX - (headSizePx * 1.45f * cos(angle - wingAngle)).toFloat()
        val by1 = tipY - (headSizePx * 1.45f * sin(angle - wingAngle)).toFloat()
        val bx2 = tipX - (headSizePx * 1.45f * cos(angle + wingAngle)).toFloat()
        val by2 = tipY - (headSizePx * 1.45f * sin(angle + wingAngle)).toFloat()

        arrowHeadPath.reset()
        arrowHeadPath.moveTo(tipX, tipY)
        arrowHeadPath.lineTo(bx1, by1)
        arrowHeadPath.lineTo(bx2, by2)
        arrowHeadPath.close()

        arrowHeadPaint.color = Color.parseColor("#CC020617")
        canvas.drawPath(arrowHeadPath, pathOutlinePaint)
        arrowHeadPaint.color = fillColor
        canvas.drawPath(arrowHeadPath, arrowHeadPaint)
    }

    // =========================================================================
    // 6. 移動先タッププレビュー（半透明ゴースト駒＋黄金矢印）＆ 射程・範囲オーバーレイ
    // =========================================================================
    private fun drawOverlayPreviewOnHexes(
        canvas: Canvas,
        eng: BasicCombatEngine,
        visibleHexes: List<HexCoord>
    ) {
        val ov = overlayPreview ?: return
        val visSet = visibleHexes.toHashSet()
        val innerR = hexRadiusPx - dpF(1.3f)
        val isBlocked = ov.blockedReason != null

        if (ov.shapeKind == "move") {
            val steps = ov.stepPath
            for (i in 1 until steps.size) {
                val h = steps[i]
                if (h in visSet) {
                    val (sx, sy) = hexToScreen(h.q, h.r)
                    val poly = buildHexPolygonPath(sx, sy, innerR)
                    hexHighlightFillPaint.color = Color.parseColor(if (isBlocked) "#44EF4444" else "#48FACC15")
                    hexHighlightStrokePaint.color = Color.parseColor(if (isBlocked) "#EF4444" else "#FDE047")
                    canvas.drawPath(poly, hexHighlightFillPaint)
                    canvas.drawPath(poly, hexHighlightStrokePaint)
                }
            }
            val lineCol = Color.parseColor(if (isBlocked) "#EF4444" else "#FACC15")
            pathLinePaint.color = lineCol
            for (i in 1 until steps.size) {
                val (x0, y0) = hexToScreen(steps[i - 1].q, steps[i - 1].r)
                val (x1, y1) = hexToScreen(steps[i].q, steps[i].r)
                canvas.drawLine(x0, y0, x1, y1, pathOutlinePaint)
                canvas.drawLine(x0, y0, x1, y1, pathLinePaint)
            }

            // 移動先ヘクスに手番キャラクターの半透明プレビューゴースト＋矢印を描画！
            val activeUnit = eng.activeUnit()
            val (tx, ty) = hexToScreen(ov.targetQ, ov.targetR)
            if (!isBlocked && activeUnit != null && steps.size >= 2) {
                val spHalf = (hexRadiusPx * 0.86f).coerceIn(dpF(13f), dpF(29f))
                spriteDstRect.set(tx - spHalf, ty - spHalf * 1.22f, tx + spHalf, ty + spHalf * 0.78f)
                SrpgUnitSprite32Catalog.drawBoardUnit32WithAlpha(canvas, activeUnit, spriteDstRect, 185)

                val prev = steps[steps.lastIndex - 1]
                val (px, py) = hexToScreen(prev.q, prev.r)
                drawDirectionalArrowHead(canvas, px, py, tx, ty, hexRadiusPx * 0.55f, dpF(8.5f), lineCol)
            }

            for (i in 1 until steps.size) {
                val (hx, hy) = hexToScreen(steps[i].q, steps[i].r)
                if (i == steps.lastIndex && !isBlocked) {
                    // 最終マスはゴースト駒の足元に距離バッジを表示
                    drawFloatingPill(canvas, hx, hy + hexRadiusPx * 0.65f, "${i}m地点", "#14532D", "#4ADE80")
                } else {
                    stepCirclePaint.color = Color.parseColor(if (isBlocked) "#DC2626" else "#D97706")
                    canvas.drawCircle(hx, hy, dpF(8.2f), stepCirclePaint)
                    canvas.drawText("$i", hx, hy + dpF(3.1f), stepNumberPaint)
                }
            }

            if (ov.label.isNotBlank()) {
                drawFloatingPill(
                    canvas, tx, ty - hexRadiusPx - dpF(11f),
                    ov.label,
                    if (isBlocked) "#7F1D1D" else "#064E3B",
                    if (isBlocked) "#FCA5A5" else "#34D399"
                )
            }
            return
        }

        if (ov.shapeKind == "pierce" || ov.shapeKind == "breakthrough") {
            val corridor = ExpertCombatRules.collectPiercingCorridorHexes(ov.originQ, ov.originR, ov.targetQ, ov.targetR)
            hexHighlightFillPaint.color = Color.parseColor("#42A855F7")
            hexHighlightStrokePaint.color = Color.parseColor("#C084FC")
            for (h in corridor) {
                if (h !in visSet) continue
                val (sx, sy) = hexToScreen(h.q, h.r)
                val poly = buildHexPolygonPath(sx, sy, innerR)
                canvas.drawPath(poly, hexHighlightFillPaint)
                canvas.drawPath(poly, hexHighlightStrokePaint)
            }
        }

        if (ov.aoeRadiusMeters > 0) {
            hexHighlightFillPaint.color = Color.parseColor(if (isBlocked) "#38EF4444" else "#3A38BDF8")
            hexHighlightStrokePaint.color = Color.parseColor(if (isBlocked) "#EF4444" else "#38BDF8")
            for (h in HexCoord.hexesInRange(ov.targetQ, ov.targetR, ov.aoeRadiusMeters)) {
                if (h !in visSet) continue
                val (sx, sy) = hexToScreen(h.q, h.r)
                val poly = buildHexPolygonPath(sx, sy, innerR)
                canvas.drawPath(poly, hexHighlightFillPaint)
                canvas.drawPath(poly, hexHighlightStrokePaint)
            }
        }

        val (ox, oy) = hexToScreen(ov.originQ, ov.originR)
        val (tx, ty) = hexToScreen(ov.targetQ, ov.targetR)
        val lineCol = Color.parseColor(
            when {
                isBlocked -> "#EF4444"
                ov.strayShotWarning -> "#F59E0B"
                else -> "#38BDF8"
            }
        )
        pathLinePaint.color = lineCol
        canvas.drawLine(ox, oy, tx, ty, pathOutlinePaint)
        canvas.drawLine(ox, oy, tx, ty, pathLinePaint)
        drawDirectionalArrowHead(canvas, ox, oy, tx, ty, hexRadiusPx * 0.72f, dpF(7.5f), lineCol)

        if (ov.label.isNotBlank()) {
            drawFloatingPill(
                canvas, tx, ty - hexRadiusPx - dpF(10f),
                ov.label,
                if (isBlocked) "#7F1D1D" else "#0C4A6E",
                if (isBlocked) "#FCA5A5" else "#7DD3FC"
            )
        }
    }

    // =========================================================================
    // 7. 各キャラクター・魔物・ボスNPCの16×16ドット絵駒描画（HPバー＆防護バッジ付き）
    // =========================================================================
    private fun drawPixelArtPiecesOnHexes(canvas: Canvas, eng: BasicCombatEngine) {
        // 画面Y座標順（奥→手前）にソートして2.5D立ち姿の重なりを自然に描画（同行フェロー等も盤面参加時は表示可能）
        val visibleUnits = eng.units
            .filter { it.isActiveOnField() && it.companionType != "fellow" }
            .sortedBy { hexToScreen(it.displayHexQ, it.displayHexR).second }
        val activeId = eng.activeUnitId

        val pieceHexRadius = (hexRadiusPx * 0.86f).coerceIn(dpF(11f), dpF(30f))
        // 32×32 全身ドット絵がヘクス上でくっきり映える大型立ち姿サイズ！
        val spriteHalf = (hexRadiusPx * 0.90f).coerceIn(dpF(13.5f), dpF(32f))

        for (u in visibleUnits) {
            val (sx, sy) = hexToScreen(u.displayHexQ, u.displayHexR)
            val isCurrentTurn = u.id == activeId
            val isSelected = u.id == selectedUnitId

            // 手番・選択・乱戦中ユニットは地形が透けて見える半透明ヘクスオーラを敷く
            if (isCurrentTurn || isSelected || u.skirmishAreaId != null) {
                val baseHex = buildHexPolygonPath(sx, sy, pieceHexRadius)
                pieceBasePaint.color = Color.parseColor(
                    when {
                        isCurrentTurn -> "#44FACC15"
                        isSelected -> "#3838BDF8"
                        else -> "#30F59E0B"
                    }
                )
                canvas.drawPath(baseHex, pieceBasePaint)
            }

            // 足元の高コントラスト楕円シャドウ台座＋陣営ネオンリング（どんな地形タイル上でも敵味方と足元ヘクスが一目瞭然！）
            val pedRx = (hexRadiusPx * 0.64f).coerceIn(dpF(9f), dpF(23f))
            val pedRy = (pedRx * 0.42f).coerceAtLeast(dpF(4f))
            val pedCy = sy + hexRadiusPx * 0.28f
            spriteDstRect.set(sx - pedRx, pedCy - pedRy, sx + pedRx, pedCy + pedRy)
            pieceBasePaint.color = Color.parseColor(if (u.isAlly) "#CC081426" else "#CC1F0910")
            canvas.drawOval(spriteDstRect, pieceBasePaint)

            pieceRingPaint.strokeWidth = dpF(if (isCurrentTurn || isSelected) 2.5f else 1.8f)
            pieceRingPaint.color = Color.parseColor(
                when {
                    isCurrentTurn -> "#FACC15"
                    isSelected -> "#38BDF8"
                    u.skirmishAreaId != null -> "#F59E0B"
                    u.isAlly -> "#60A5FA"
                    u.treasureEnhancements.isNotEmpty() || u.swordShards > 0 -> "#FB7185"
                    else -> "#F87171"
                }
            )
            canvas.drawOval(spriteDstRect, pieceRingPaint)

            // 32×32 全身ドット絵（y=29の足元が楕円リング中央に着地する2.5D立ち姿＋1px外周ハロー！）
            val spTop = pedCy - spriteHalf * 1.72f
            val spBot = pedCy + spriteHalf * 0.28f
            spriteDstRect.set(sx - spriteHalf, spTop, sx + spriteHalf, spBot)
            SrpgUnitSprite32Catalog.drawBoardUnit32(
                canvas = canvas,
                unit = u,
                dstRect = spriteDstRect,
                isCurrentTurn = isCurrentTurn,
                isSelected = isSelected
            )

            // 防護点ミニシールド or 多部位バッジ（ズーム時）
            val core = u.primaryPart()
            val effDef = (core.defPoint + u.totalDefMod()).coerceAtLeast(0)
            val liveParts = u.parts.count { !it.isDefeated }
            if (liveParts > 1 || u.treasureEnhancements.isNotEmpty()) {
                val bText = if (u.treasureEnhancements.isNotEmpty()) "💎$liveParts" else "${liveParts}部"
                nameTagPaint.color = Color.parseColor("#FDE047")
                canvas.drawText(bText, sx + pieceHexRadius * 0.72f, sy - pieceHexRadius * 0.55f, nameTagPaint)
            } else if (hexRadiusPx >= dpF(15.5f)) {
                nameTagPaint.color = Color.parseColor("#FDE68A")
                canvas.drawText("🛡$effDef", sx + pieceHexRadius * 0.70f, sy - pieceHexRadius * 0.52f, nameTagPaint)
            }

            // 下部HPバー＆MPミニバー
            val hpRatio = (core.currentHp.toFloat() / core.maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            val barW = (pieceHexRadius * 1.48f).coerceAtLeast(dpF(20f))
            val barH = dpF(3.2f)
            val barLeft = sx - barW / 2f
            val barTop = sy + hexRadiusPx * 0.48f
            pieceBasePaint.color = Color.parseColor("#EE020617")
            canvas.drawRect(barLeft - dpF(1f), barTop - dpF(1f), barLeft + barW + dpF(1f), barTop + barH + dpF(1f), pieceBasePaint)
            pieceBasePaint.color = Color.parseColor("#334155")
            canvas.drawRect(barLeft, barTop, barLeft + barW, barTop + barH, pieceBasePaint)
            pieceBasePaint.color = Color.parseColor(
                when {
                    hpRatio > 0.5f -> "#22C55E"
                    hpRatio > 0.25f -> "#F59E0B"
                    else -> "#EF4444"
                }
            )
            canvas.drawRect(barLeft, barTop, barLeft + barW * hpRatio, barTop + barH, pieceBasePaint)

            if (core.maxMp > 0) {
                val mpRatio = (core.currentMp.toFloat() / core.maxMp.toFloat()).coerceIn(0f, 1f)
                val mpTop = barTop + barH + dpF(1f)
                val mpH = dpF(2.0f)
                pieceBasePaint.color = Color.parseColor("#1E293B")
                canvas.drawRect(barLeft, mpTop, barLeft + barW, mpTop + mpH, pieceBasePaint)
                pieceBasePaint.color = Color.parseColor("#38BDF8")
                canvas.drawRect(barLeft, mpTop, barLeft + barW * mpRatio, mpTop + mpH, pieceBasePaint)
            }

            nameTagPaint.color = Color.parseColor(if (u.isAlly) "#E0F2FE" else "#FFE4E6")
            val compactName = if (u.name.length > 6) u.name.take(6) + "…" else u.name
            canvas.drawText(compactName, sx, barTop + barH + dpF(11.5f), nameTagPaint)

            // このラウンドに移動した距離ピル（手番中または選択中または直近移動時に明示）
            if (u.lastMoveRound == eng.round && u.lastMovedMeters > 0 && (isCurrentTurn || isSelected || !u.isAlly)) {
                val mvText = "👣${u.lastMovedMeters}m"
                drawFloatingPill(
                    canvas,
                    sx,
                    sy - pieceHexRadius - dpF(6.5f),
                    mvText,
                    if (u.isAlly) "#065F46" else "#7C2D12",
                    if (u.isAlly) "#34D399" else "#FB923C"
                )
            }
        }
    }

    private fun drawFloatingPill(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        text: String,
        bgHex: String,
        borderHex: String
    ) {
        val tw = pillTextPaint.measureText(text)
        val padH = dpF(6f)
        val halfH = dpF(8.5f)
        val clampedCx = cx.coerceIn(tw / 2f + padH + dpF(4f), (width - tw / 2f - padH - dpF(4f)).coerceAtLeast(tw / 2f + padH + dpF(4f)))
        badgeRect.set(clampedCx - tw / 2f - padH, cy - halfH, clampedCx + tw / 2f + padH, cy + halfH)
        pillBgPaint.color = Color.parseColor(bgHex)
        pillStrokePaint.color = Color.parseColor(borderHex)
        canvas.drawRoundRect(badgeRect, dpF(6f), dpF(6f), pillBgPaint)
        canvas.drawRoundRect(badgeRect, dpF(6f), dpF(6f), pillStrokePaint)
        canvas.drawText(text, clampedCx, cy + dpF(3.3f), pillTextPaint)
    }

    private fun drawTopLegendBar(canvas: Canvas, eng: BasicCombatEngine) {
        val active = eng.activeUnit()
        val sel = eng.units.firstOrNull { it.id == selectedUnitId }
        val themeName = eng.terrainMap.theme.shortName
        val distInfo = if (active != null && sel != null && active.id != sel.id) {
            val d = ExpertCombatRules.unitDistanceCeil(active, sel, eng.expertSkirmishAreas)
            val tileLbl = eng.terrainMap.tileAt(sel.displayHexQ, sel.displayHexR).label.substringBefore("（")
            " ｜ 『${sel.name}』まで ${d}m [$tileLbl]"
        } else if (active != null && active.movedThisTurn != MoveType.NONE) {
            " ｜ 移動済: ${active.actualMovedMetersThisTurn}m (${active.movedThisTurn.label})"
        } else ""
        val text = "⬢ [$themeName] 1マス=1m (R${eng.round.coerceAtLeast(1)} / 遭遇${eng.expertEncounterDistanceM}m)$distInfo"
        val padH = dpF(8f)
        val rect = RectF(
            dpF(6f),
            dpF(6f),
            (hudTextPaint.measureText(text) + padH * 2 + dpF(6f)).coerceAtMost(width - dpF(6f)),
            dpF(27f)
        )
        canvas.drawRoundRect(rect, dpF(6f), dpF(6f), hudBannerPaint)
        canvas.drawText(text, rect.left + padH, rect.top + dpF(14.5f), hudTextPaint)
    }
}
