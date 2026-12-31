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
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * エピックトレジャリー p.68〜81『熟練戦闘』用 ヘクスマップ（1ヘクス ＝ 1m）2D SRPG タクティカル盤面ビュー
 * - 尖頭（Pointy-Top）正六角形ヘクスグリッド（隣接6方向すべて 1ヘクス ＝ 1m）
 * - すべての駒がヘクス中心へ100%吸着（乱戦中も乱戦ヘクス領域内の個別ヘクスへ重ならず整列吸着）
 * - 移動可能ヘクスの色分けハイライト（水色＝制限3m / 翠青＝通常移動力m / 赤枠＝敵移動妨害圏）＋各ヘクス距離表示
 * - 1ヘクス(1m)刻みのステップ経路（START → 1 → 2 → … → Nm）＆ 移動後の残像軌跡・移動メートルバッジ表示
 * - 16×16 軽量ドット絵スプライト（最近傍拡大でボケなし）によるキャラクター＆魔物駒描画
 */
class ExpertSrpgBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var engine: BasicCombatEngine? = null
    var selectedUnitId: String? = null
    var overlayPreview: ExpertBoardOverlayPreview? = null
    var showInterceptionZones: Boolean = true

    var onUnitTapped: ((CombatUnit) -> Unit)? = null
    var onGridCoordinateTapped: ((Double, Double) -> Unit)? = null

    private val sqrt3F = sqrt(3f)

    // カメラ中心（実メートル直交座標 camMx, camMy）および 1ヘクス外接円半径 hexRadiusPx
    // ※ 隣接ヘクス中心間距離（＝1m）は hexSpacingPx = √3 * hexRadiusPx
    private var camMx: Double = 0.0
    private var camMy: Double = 8.0
    private var hexRadiusPx: Float = dpF(18f)
    private var hasAutoFittedOnce: Boolean = false

    private val reusableHexPath = Path()
    private val spriteDstRect = RectF()
    private val badgeRect = RectF()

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
    private val hexBaseFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val hexGridStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E3250")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.0f)
    }
    private val hexHighlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val hexHighlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.8f)
    }
    private val startHexStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.8f)
        pathEffect = DashPathEffect(floatArrayOf(dpF(4f), dpF(3f)), 0f)
    }
    private val pathLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(2.6f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val hexMeterHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7DD3FC")
        textSize = spF(8.2f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }
    private val stepNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = spF(9.5f)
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
        textSize = spF(9.5f)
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
        textSize = spF(9.5f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val hudBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E00F172A")
        style = Paint.Style.FILL
    }
    private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        textSize = spF(10f)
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

            // 1. タップしたヘクスに吸着しているキャラクター駒がいればその駒を選択！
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

            // 2. 空きヘクスをタップした場合は厳密な整数ヘクス座標 (q, r) を通知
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
        ExpertCombatRules.assignSnappedDisplayHexes(eng.units, eng.expertSkirmishAreas)
        val active = eng.units.filter { it.isActiveOnField() && it.companionType != "fellow" }
        if (active.isEmpty()) {
            camMx = 0.0
            camMy = eng.expertEncounterDistanceM * 0.43
            hexRadiusPx = dpF(16f)
            invalidate()
            return
        }
        val pts = active.map { HexCoord(it.displayHexQ, it.displayHexR).toMeterCartesian() }
        val minMx = pts.minOf { it.first } - 4.0
        val maxMx = pts.maxOf { it.first } + 4.0
        val minMy = pts.minOf { it.second } - 4.0
        val maxMy = pts.maxOf { it.second } + 4.0
        camMx = (minMx + maxMx) / 2.0
        camMy = (minMy + maxMy) / 2.0

        if (width > 20 && height > 20) {
            val spanX = (maxMx - minMx).coerceAtLeast(10.0).toFloat()
            val spanY = (maxMy - minMy).coerceAtLeast(10.0).toFloat()
            val targetSpacing = min((width * 0.86f) / spanX, (height * 0.78f) / spanY)
            hexRadiusPx = (targetSpacing / sqrt3F).coerceIn(dpF(9.5f), dpF(28f))
            hasAutoFittedOnce = true
        }
        invalidate()
    }

    fun focusOnActiveUnit() {
        val u = engine?.activeUnit() ?: return
        val (mx, my) = HexCoord(u.displayHexQ, u.displayHexR).toMeterCartesian()
        camMx = mx
        camMy = my
        invalidate()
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
        ExpertCombatRules.assignSnappedDisplayHexes(eng.units, eng.expertSkirmishAreas)

        val visibleHexes = collectVisibleHexes()
        drawBaseHexGrid(canvas, visibleHexes)
        drawReachableAndInterceptionHexes(canvas, eng, visibleHexes)
        drawSkirmishHexClusters(canvas, eng, visibleHexes)
        drawTurnMovedBreadcrumbTrail(canvas, eng)
        drawOverlayPreviewOnHexes(canvas, visibleHexes)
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

    private fun drawBaseHexGrid(canvas: Canvas, visibleHexes: List<HexCoord>) {
        val innerR = hexRadiusPx - dpF(0.6f)
        for (h in visibleHexes) {
            val (sx, sy) = hexToScreen(h.q, h.r)
            // 5ヘクス（5m）周期の緩やかなチェッカー陰影で距離感が直感的に掴めるようにする
            val band = ((h.r % 5) + 5) % 5 == 0 || ((h.q % 5) + 5) % 5 == 0
            hexBaseFillPaint.color = Color.parseColor(if (band) "#0F1B2E" else "#0B1424")
            val poly = buildHexPolygonPath(sx, sy, innerR)
            canvas.drawPath(poly, hexBaseFillPaint)
            canvas.drawPath(poly, hexGridStrokePaint)
        }
    }

    /**
     * 手番中の未移動味方ユニットの「移動可能ヘクス（1ヘクス＝1m）」および敵の「移動妨害ヘクス」を色分け描画！
     * - 水色ヘクス: 制限移動圏（1〜3m：魔法・射撃・呪歌OK）
     * - 翠青ヘクス: 通常移動圏（4〜移動力m：近接攻撃・練技・賦術OK）
     * - 赤点線枠ヘクス: 敵の移動妨害圏（進入すると移動妨害が発生する危険マス）
     */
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
        val originQ = u.hexQ
        val originR = u.hexR
        val showMeterNumbers = hexRadiusPx >= dpF(15.5f)
        val innerR = hexRadiusPx - dpF(1.2f)

        // 敵の移動妨害ヘクス集合を事前計算
        val interceptSet = HashSet<HexCoord>()
        if (showInterceptionZones && !u.hasFeat("影走り")) {
            for (e in eng.activeEnemies()) {
                if (e.skirmishAreaId != null || e.isActionLocked() || e.attackKind != "melee") continue
                val reach = if (e.hasFeat("足さばき") || e.rawAbilities.any { a -> a.name.contains("足さばき") }) {
                    e.moveSpeedMeters
                } else {
                    min(3, e.moveSpeedMeters)
                }
                for (ih in HexCoord.hexesInRange(e.hexQ, e.hexR, reach)) {
                    interceptSet.add(ih)
                }
            }
        }

        for (h in visibleHexes) {
            val d = HexCoord.distance(originQ, originR, h.q, h.r)
            val isIntercept = h in interceptSet
            if (d in 1..normCap) {
                val (sx, sy) = hexToScreen(h.q, h.r)
                val poly = buildHexPolygonPath(sx, sy, innerR)
                if (d <= limCap) {
                    hexHighlightFillPaint.color = Color.parseColor("#3806B6D4")
                    hexHighlightStrokePaint.color = Color.parseColor("#8822D3EE")
                } else {
                    hexHighlightFillPaint.color = Color.parseColor("#2A10B981")
                    hexHighlightStrokePaint.color = Color.parseColor("#6634D399")
                }
                canvas.drawPath(poly, hexHighlightFillPaint)
                canvas.drawPath(poly, hexHighlightStrokePaint)

                if (isIntercept) {
                    hexHighlightStrokePaint.color = Color.parseColor("#CCEF4444")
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
                hexHighlightFillPaint.color = Color.parseColor("#1CEF4444")
                hexHighlightStrokePaint.color = Color.parseColor("#55EF4444")
                canvas.drawPath(poly, hexHighlightFillPaint)
                canvas.drawPath(poly, hexHighlightStrokePaint)
            }
        }
    }

    /**
     * 乱戦エリア（半径3〜6ヘクス圏）をヘクス単位でくっきり描画
     */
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
                // 外周リングのヘクスのみ太枠を描いて乱戦領域の境界を際立たせる
                if (HexCoord.distance(sk.centerQ, sk.centerR, h.q, h.r) == rad) {
                    canvas.drawPath(poly, hexHighlightStrokePaint)
                }
            }

            // 乱戦エリア上端ラベル
            val (topSx, topSy) = hexToScreen(sk.centerQ - (rad / 2), sk.centerR + rad)
            val tag = if (over) "⚠超過乱戦(半径${rad}m/${parts}部位)" else "⚔乱戦エリア(半径${rad}m/${parts}部位)"
            drawFloatingPill(canvas, topSx, topSy - hexRadiusPx * 0.9f, tag, if (over) "#881337" else "#78350F", if (over) "#FB7185" else "#FBBF24")
        }
    }

    /**
     * 現在手番のユニットが移動した後の「START残像ヘクス ＋ 1m刻みの踏破ステップ軌跡（1 → 2 → … → Nm）」を常時表示！
     * これにより「どこから何m移動して現在位置に来たか」が視覚的に一目瞭然になる。
     */
    private fun drawTurnMovedBreadcrumbTrail(canvas: Canvas, eng: BasicCombatEngine) {
        val u = eng.activeUnit() ?: return
        val path = u.turnMovedHexPath
        if (u.movedThisTurn == MoveType.NONE || path.isEmpty()) return

        val startHex = path.first()
        val (stX, stY) = hexToScreen(startHex.q, startHex.r)
        val polyStart = buildHexPolygonPath(stX, stY, hexRadiusPx - dpF(2f))
        canvas.drawPath(polyStart, startHexStrokePaint)
        if (path.size >= 2) {
            hexMeterHintPaint.color = Color.parseColor("#CBD5E1")
            canvas.drawText("START", stX, stY + dpF(3f), hexMeterHintPaint)
        }

        if (path.size >= 2) {
            pathLinePaint.color = Color.parseColor("#BB22D3EE")
            for (i in 1 until path.size) {
                val (px0, py0) = hexToScreen(path[i - 1].q, path[i - 1].r)
                val (px1, py1) = hexToScreen(path[i].q, path[i].r)
                canvas.drawLine(px0, py0, px1, py1, pathLinePaint)
            }
            for (i in 1 until path.size) {
                val (hx, hy) = hexToScreen(path[i].q, path[i].r)
                // 最終マスは駒が乗るので途中のステップマスに「1」「2」「3」…番号を描画
                if (i < path.lastIndex) {
                    stepCirclePaint.color = Color.parseColor("#CC0284C7")
                    canvas.drawCircle(hx, hy, dpF(8.5f), stepCirclePaint)
                    canvas.drawText("$i", hx, hy + dpF(3.2f), stepNumberPaint)
                }
            }
        }
    }

    /**
     * タップ時の移動ステッププレビュー（1 → 2 → … → Nm）および魔法・射撃の射程／円形ヘクス範囲／幅2m貫通ヘクス帯を描画
     */
    private fun drawOverlayPreviewOnHexes(canvas: Canvas, visibleHexes: List<HexCoord>) {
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
            pathLinePaint.color = Color.parseColor(if (isBlocked) "#EF4444" else "#FACC15")
            for (i in 1 until steps.size) {
                val (x0, y0) = hexToScreen(steps[i - 1].q, steps[i - 1].r)
                val (x1, y1) = hexToScreen(steps[i].q, steps[i].r)
                canvas.drawLine(x0, y0, x1, y1, pathLinePaint)
            }
            for (i in 1 until steps.size) {
                val (hx, hy) = hexToScreen(steps[i].q, steps[i].r)
                stepCirclePaint.color = Color.parseColor(if (isBlocked) "#DC2626" else if (i == steps.lastIndex) "#16A34A" else "#D97706")
                val rBadge = if (i == steps.lastIndex) dpF(11f) else dpF(8.5f)
                canvas.drawCircle(hx, hy, rBadge, stepCirclePaint)
                val lbl = if (i == steps.lastIndex) "${i}m" else "$i"
                canvas.drawText(lbl, hx, hy + dpF(3.3f), stepNumberPaint)
            }
            if (ov.label.isNotBlank()) {
                val (tx, ty) = hexToScreen(ov.targetQ, ov.targetR)
                drawFloatingPill(
                    canvas, tx, ty - hexRadiusPx - dpF(10f),
                    ov.label,
                    if (isBlocked) "#7F1D1D" else "#064E3B",
                    if (isBlocked) "#FCA5A5" else "#34D399"
                )
            }
            return
        }

        // 貫通・突破の幅2mヘクス帯ハイライト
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

        // 円形範囲（半径Rヘクス＝Rm）ハイライト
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

        // 射線ライン
        val (ox, oy) = hexToScreen(ov.originQ, ov.originR)
        val (tx, ty) = hexToScreen(ov.targetQ, ov.targetR)
        pathLinePaint.color = Color.parseColor(
            when {
                isBlocked -> "#EF4444"
                ov.strayShotWarning -> "#F59E0B"
                else -> "#38BDF8"
            }
        )
        canvas.drawLine(ox, oy, tx, ty, pathLinePaint)

        if (ov.label.isNotBlank()) {
            drawFloatingPill(
                canvas, tx, ty - hexRadiusPx - dpF(10f),
                ov.label,
                if (isBlocked) "#7F1D1D" else "#0C4A6E",
                if (isBlocked) "#FCA5A5" else "#7DD3FC"
            )
        }
    }

    /**
     * 各キャラクター＆魔物の駒を「吸着したヘクスのど真ん中」に 16×16 ドット絵スプライトで描画！
     */
    private fun drawPixelArtPiecesOnHexes(canvas: Canvas, eng: BasicCombatEngine) {
        val visibleUnits = eng.units.filter { it.isActiveOnField() && it.companionType != "fellow" }
        val activeId = eng.activeUnitId

        val pieceHexRadius = (hexRadiusPx * 0.84f).coerceIn(dpF(10f), dpF(28f))
        val spriteHalf = (hexRadiusPx * 0.62f).coerceIn(dpF(7.5f), dpF(21f))

        for (u in visibleUnits) {
            val (sx, sy) = hexToScreen(u.displayHexQ, u.displayHexR)
            val isCurrentTurn = u.id == activeId
            val isSelected = u.id == selectedUnitId

            // 1. ヘクス吸着台座プレート（正六角形）
            val baseHex = buildHexPolygonPath(sx, sy, pieceHexRadius)
            pieceBasePaint.color = Color.parseColor(
                when {
                    isCurrentTurn -> "#1E3A8A"
                    u.isAlly -> "#0F2942"
                    u.treasureEnhancements.isNotEmpty() -> "#4C0519"
                    else -> "#3B0D14"
                }
            )
            canvas.drawPath(baseHex, pieceBasePaint)

            pieceRingPaint.strokeWidth = dpF(if (isCurrentTurn || isSelected) 2.6f else 1.5f)
            pieceRingPaint.color = Color.parseColor(
                when {
                    isCurrentTurn -> "#FACC15"
                    isSelected -> "#38BDF8"
                    u.skirmishAreaId != null -> "#F59E0B"
                    u.isAlly -> "#60A5FA"
                    else -> "#F87171"
                }
            )
            canvas.drawPath(baseHex, pieceRingPaint)

            // 2. 16×16 ドット絵スプライト（最近傍補間でシャープに描画）
            val spriteId = PixelArtIconRenderer.resolveForCombatUnit(u)
            spriteDstRect.set(sx - spriteHalf, sy - spriteHalf - dpF(1f), sx + spriteHalf, sy + spriteHalf - dpF(1f))
            PixelArtIconRenderer.drawCrispSprite(canvas, spriteId, spriteDstRect)

            // 3. 多部位／トレジャー強化ミニバッジ
            val liveParts = u.parts.count { !it.isDefeated }
            if (liveParts > 1 || u.treasureEnhancements.isNotEmpty()) {
                val bText = if (u.treasureEnhancements.isNotEmpty()) "💎$liveParts" else "${liveParts}部"
                nameTagPaint.color = Color.parseColor("#FDE047")
                canvas.drawText(bText, sx + pieceHexRadius * 0.72f, sy - pieceHexRadius * 0.55f, nameTagPaint)
            }

            // 4. 下部ミニHPバー＋キャラ名
            val core = u.primaryPart()
            val hpRatio = (core.currentHp.toFloat() / core.maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            val barW = (pieceHexRadius * 1.45f).coerceAtLeast(dpF(20f))
            val barH = dpF(3.2f)
            val barLeft = sx - barW / 2f
            val barTop = sy + spriteHalf + dpF(0.5f)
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

            nameTagPaint.color = Color.parseColor(if (u.isAlly) "#E0F2FE" else "#FFE4E6")
            val compactName = if (u.name.length > 6) u.name.take(6) + "…" else u.name
            canvas.drawText(compactName, sx, barTop + barH + dpF(9.5f), nameTagPaint)

            // 5. この手番に何メートル移動したかの明快なピルバッジ！
            if (isCurrentTurn && u.movedThisTurn != MoveType.NONE) {
                val mvText = "👣${u.actualMovedMetersThisTurn}m(${u.movedThisTurn.label.take(2)})"
                drawFloatingPill(canvas, sx, sy - pieceHexRadius - dpF(7f), mvText, "#065F46", "#34D399")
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
        badgeRect.set(cx - tw / 2f - padH, cy - halfH, cx + tw / 2f + padH, cy + halfH)
        pillBgPaint.color = Color.parseColor(bgHex)
        pillStrokePaint.color = Color.parseColor(borderHex)
        canvas.drawRoundRect(badgeRect, dpF(6f), dpF(6f), pillBgPaint)
        canvas.drawRoundRect(badgeRect, dpF(6f), dpF(6f), pillStrokePaint)
        canvas.drawText(text, cx, cy + dpF(3.3f), pillTextPaint)
    }

    private fun drawTopLegendBar(canvas: Canvas, eng: BasicCombatEngine) {
        val active = eng.activeUnit()
        val sel = eng.units.firstOrNull { it.id == selectedUnitId }
        val distInfo = if (active != null && sel != null && active.id != sel.id) {
            val d = ExpertCombatRules.unitDistanceCeil(active, sel, eng.expertSkirmishAreas)
            " ｜ 『${sel.name}』まで ${d}ヘクス＝${d}m"
        } else if (active != null && active.movedThisTurn != MoveType.NONE) {
            " ｜ 今手番の移動: ${active.actualMovedMetersThisTurn}m (${active.movedThisTurn.label})"
        } else ""
        val text = "⬢ ヘクスマップ(1マス=1m) [遭遇${eng.expertEncounterDistanceM}m / 乱戦${eng.expertSkirmishAreas.size}]$distInfo"
        val padH = dpF(8f)
        val rect = RectF(
            dpF(6f),
            dpF(6f),
            (hudTextPaint.measureText(text) + padH * 2 + dpF(6f)).coerceAtMost(width - dpF(6f)),
            dpF(28f)
        )
        canvas.drawRoundRect(rect, dpF(6f), dpF(6f), hudBannerPaint)
        canvas.drawText(text, rect.left + padH, rect.top + dpF(15f), hudTextPaint)
    }
}
