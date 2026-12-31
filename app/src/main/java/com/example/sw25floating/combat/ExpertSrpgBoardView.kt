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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * エピックトレジャリー p.68〜81『熟練戦闘』用 インタラクティブ 2D SRPG タクティカル盤面ビュー
 * - 1m / 5m メートルグリッド、1本指パン・2本指ピンチズーム
 * - 円形「乱戦エリア」（半径3m〜6m / 超過乱戦ハイライト）のリアルタイム可視化
 * - 手番ユニットの移動圏リング（制限3m / 通常移動m / 全力移動3×m）＆ 敵の移動妨害圏（3m）表示
 * - 武器・魔法の射程リング、視線（遮蔽判定レイ）、円形範囲（半径Xm）、幅2m貫通・突破コリドー表示
 * - 同一乱戦中心にいる複数ユニットが重なって潰れないオービタル展開トークン＋個別タップ選択＆空マス移動タップ対応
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

    // カメラ状態（ワールド座標(m)の中心と 1m あたりのピクセル倍率）
    private var camCenterX: Double = 0.0
    private var camCenterY: Double = 10.0
    private var pixelsPerMeter: Float = dpF(16f)
    private var hasAutoFittedOnce: Boolean = false

    private data class RenderedTokenHit(
        val unit: CombatUnit,
        val screenX: Float,
        val screenY: Float,
        val radiusPx: Float
    )

    private val renderedTokens = mutableListOf<RenderedTokenHit>()

    private fun dpF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun spF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#09101D")
        style = Paint.Style.FILL
    }
    private val subGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#132036")
        strokeWidth = dpF(0.8f)
    }
    private val majorGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#23385A")
        strokeWidth = dpF(1.3f)
    }
    private val axisLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = spF(9f)
        typeface = Typeface.MONOSPACE
    }
    private val skirmishFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val skirmishStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(2f)
    }
    private val ringLimitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8838BDF8")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.4f)
        pathEffect = DashPathEffect(floatArrayOf(dpF(5f), dpF(4f)), 0f)
    }
    private val ringNormalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BB10B981")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.8f)
    }
    private val ringFullPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66F59E0B")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.3f)
        pathEffect = DashPathEffect(floatArrayOf(dpF(7f), dpF(5f)), 0f)
    }
    private val interceptZonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#24EF4444")
        style = Paint.Style.FILL
    }
    private val interceptStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#66EF4444")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1f)
        pathEffect = DashPathEffect(floatArrayOf(dpF(3f), dpF(3f)), 0f)
    }
    private val previewFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val previewStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(2.2f)
    }
    private val tokenFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tokenStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val leaderLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.1f)
        pathEffect = DashPathEffect(floatArrayOf(dpF(3f), dpF(2f)), 0f)
    }
    private val tokenTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = spF(10f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val nameTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F1F5F9")
        textSize = spF(9.5f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val hudBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D90F172A")
        style = Paint.Style.FILL
    }
    private val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        textSize = spF(10f)
        typeface = Typeface.DEFAULT_BOLD
    }

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            pixelsPerMeter = (pixelsPerMeter * detector.scaleFactor).coerceIn(dpF(6f), dpF(44f))
            invalidate()
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (!scaleDetector.isInProgress) {
                camCenterX += distanceX / pixelsPerMeter
                camCenterY -= distanceY / pixelsPerMeter
                invalidate()
            }
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val tapX = e.x
            val tapY = e.y
            // 1. ユニットトークンのタップ判定（最前面から優先）
            val hitToken = renderedTokens.asReversed().firstOrNull {
                hypot(tapX - it.screenX, tapY - it.screenY) <= it.radiusPx + dpF(7f)
            }
            if (hitToken != null) {
                selectedUnitId = hitToken.unit.id
                onUnitTapped?.invoke(hitToken.unit)
                invalidate()
                return true
            }
            // 2. 空グリッド座標のタップ（1m単位にスナップ）
            val (wx, wy) = screenToWorld(tapX, tapY)
            val snappedX = wx.roundToInt().toDouble()
            val snappedY = wy.roundToInt().toDouble()
            onGridCoordinateTapped?.invoke(snappedX, snappedY)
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

    fun fitAllUnits() {
        val eng = engine ?: return
        val active = eng.units.filter { it.isActiveOnField() && it.companionType != "fellow" }
        if (active.isEmpty()) {
            camCenterX = 0.0
            camCenterY = eng.expertEncounterDistanceM / 2.0
            pixelsPerMeter = dpF(14f)
            invalidate()
            return
        }
        val minX = active.minOf { it.expertX } - 6.0
        val maxX = active.maxOf { it.expertX } + 6.0
        val minY = active.minOf { it.expertY } - 6.0
        val maxY = active.maxOf { it.expertY } + 6.0
        camCenterX = (minX + maxX) / 2.0
        camCenterY = (minY + maxY) / 2.0
        if (width > 20 && height > 20) {
            val spanX = (maxX - minX).coerceAtLeast(14.0)
            val spanY = (maxY - minY).coerceAtLeast(14.0)
            val ppmX = (width * 0.86f) / spanX.toFloat()
            val ppmY = (height * 0.80f) / spanY.toFloat()
            pixelsPerMeter = min(ppmX, ppmY).coerceIn(dpF(7.5f), dpF(28f))
            hasAutoFittedOnce = true
        }
        invalidate()
    }

    fun focusOnActiveUnit() {
        val u = engine?.activeUnit() ?: return
        camCenterX = u.expertX
        camCenterY = u.expertY
        invalidate()
    }

    private fun worldToScreen(wx: Double, wy: Double): Pair<Float, Float> {
        val sx = (width / 2f) + ((wx - camCenterX) * pixelsPerMeter).toFloat()
        // Y軸は上方向が敵陣（+Y m）、下方向が味方陣（0m / -Y m）になる直感的なSRPG見下ろし配置
        val sy = (height / 2f) - ((wy - camCenterY) * pixelsPerMeter).toFloat()
        return sx to sy
    }

    private fun screenToWorld(sx: Float, sy: Float): Pair<Double, Double> {
        val wx = camCenterX + (sx - width / 2f) / pixelsPerMeter
        val wy = camCenterY - (sy - height / 2f) / pixelsPerMeter
        return wx to wy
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

        drawMeterGrid(canvas)
        drawInterceptionAuras(canvas, eng)
        drawSkirmishAreas(canvas, eng)
        drawActiveUnitMovementRings(canvas, eng)
        drawTacticalOverlayPreview(canvas)
        drawUnitsAndTokens(canvas, eng)
        drawTopStatusLegend(canvas, eng)
    }

    private fun drawMeterGrid(canvas: Canvas) {
        val (leftW, topW) = screenToWorld(0f, 0f)
        val (rightW, bottomW) = screenToWorld(width.toFloat(), height.toFloat())
        val minX = kotlin.math.floor(leftW).toInt() - 1
        val maxX = kotlin.math.ceil(rightW).toInt() + 1
        val minY = kotlin.math.floor(bottomW).toInt() - 1
        val maxY = kotlin.math.ceil(topW).toInt() + 1

        val drawSubGrid = pixelsPerMeter >= dpF(11f)
        for (gx in minX..maxX) {
            val isMajor = gx % 5 == 0
            if (!isMajor && !drawSubGrid) continue
            val (sx, _) = worldToScreen(gx.toDouble(), 0.0)
            canvas.drawLine(sx, 0f, sx, height.toFloat(), if (isMajor) majorGridPaint else subGridPaint)
            if (isMajor) {
                canvas.drawText("${gx}m", sx + dpF(2f), height - dpF(5f), axisLabelPaint)
            }
        }
        for (gy in minY..maxY) {
            val isMajor = gy % 5 == 0
            if (!isMajor && !drawSubGrid) continue
            val (_, sy) = worldToScreen(0.0, gy.toDouble())
            canvas.drawLine(0f, sy, width.toFloat(), sy, if (isMajor) majorGridPaint else subGridPaint)
            if (isMajor) {
                canvas.drawText("${gy}m", dpF(4f), sy - dpF(3f), axisLabelPaint)
            }
        }
    }

    private fun drawInterceptionAuras(canvas: Canvas, eng: BasicCombatEngine) {
        if (!showInterceptionZones) return
        val active = eng.activeUnit() ?: return
        if (!active.isAlly || active.movedThisTurn != MoveType.NONE) return
        if (active.hasFeat("影走り")) return

        val freeEnemies = eng.activeEnemies().filter { it.skirmishAreaId == null && !it.isActionLocked() && it.attackKind == "melee" }
        for (e in freeEnemies) {
            val reach = if (e.hasFeat("足さばき") || e.rawAbilities.any { a -> a.name.contains("足さばき") }) {
                e.moveSpeedMeters
            } else {
                min(3, e.moveSpeedMeters)
            }
            if (reach <= 0) continue
            val (sx, sy) = worldToScreen(e.expertX, e.expertY)
            val rPx = reach * pixelsPerMeter
            canvas.drawCircle(sx, sy, rPx, interceptZonePaint)
            canvas.drawCircle(sx, sy, rPx, interceptStrokePaint)
        }
    }

    private fun drawSkirmishAreas(canvas: Canvas, eng: BasicCombatEngine) {
        for (sk in eng.expertSkirmishAreas) {
            val radM = sk.radiusMeters(eng.units)
            val parts = sk.totalSkirmishParts(eng.units)
            val over = sk.isOverCapacity(eng.units)
            val (cx, cy) = worldToScreen(sk.centerX, sk.centerY)
            val rPx = radM * pixelsPerMeter

            skirmishFillPaint.color = Color.parseColor(if (over) "#3AE11D48" else "#2EF59E0B")
            skirmishStrokePaint.color = Color.parseColor(if (over) "#FB7185" else "#F59E0B")
            canvas.drawCircle(cx, cy, rPx, skirmishFillPaint)
            canvas.drawCircle(cx, cy, rPx, skirmishStrokePaint)

            val tag = if (over) "⚠超過乱戦(半径${radM}m/${parts}部位)" else "⚔乱戦(半径${radM}m/${parts}部位)"
            nameTagPaint.color = Color.parseColor(if (over) "#FDA4AF" else "#FDE68A")
            canvas.drawText(tag, cx, cy - rPx - dpF(4f), nameTagPaint)
        }
    }

    private fun drawActiveUnitMovementRings(canvas: Canvas, eng: BasicCombatEngine) {
        val u = eng.activeUnit() ?: return
        if (!u.isAlly || u.companionType == "fellow") return
        if (eng.phase !in setOf(CombatPhase.TURN_FIRST, CombatPhase.TURN_SECOND)) return
        if (u.movedThisTurn != MoveType.NONE) return

        val (sx, sy) = worldToScreen(u.expertX, u.expertY)
        val lim = min(3, u.moveSpeedMeters) * pixelsPerMeter
        val norm = u.moveSpeedMeters * pixelsPerMeter
        val full = (u.moveSpeedMeters * 3) * pixelsPerMeter

        if (lim > 0) canvas.drawCircle(sx, sy, lim, ringLimitPaint)
        if (norm > 0) canvas.drawCircle(sx, sy, norm, ringNormalPaint)
        if (full > 0 && !u.enhancerUsedThisTurn && !u.alchemyUsedThisTurn && !u.geographDeployed) {
            canvas.drawCircle(sx, sy, full, ringFullPaint)
        }
    }

    private fun drawTacticalOverlayPreview(canvas: Canvas) {
        val ov = overlayPreview ?: return
        val (ox, oy) = worldToScreen(ov.originX, ov.originY)
        val (tx, ty) = worldToScreen(ov.targetX, ov.targetY)

        // 最大射程リング
        if (ov.maxRangeMeters in 1..120) {
            previewStrokePaint.color = Color.parseColor("#6638BDF8")
            previewStrokePaint.pathEffect = DashPathEffect(floatArrayOf(dpF(6f), dpF(4f)), 0f)
            canvas.drawCircle(ox, oy, ov.maxRangeMeters * pixelsPerMeter, previewStrokePaint)
            previewStrokePaint.pathEffect = null
        }

        val isBlocked = ov.blockedReason != null
        val mainStrokeHex = when {
            isBlocked -> "#EF4444"
            ov.strayShotWarning -> "#F59E0B"
            ov.shapeKind == "pierce" || ov.shapeKind == "breakthrough" -> "#C084FC"
            ov.shapeKind == "move" -> "#34D399"
            else -> "#38BDF8"
        }

        // 幅2m（左右1m）貫通・突破長方形コリドー描画
        if (ov.shapeKind == "pierce" || ov.shapeKind == "breakthrough") {
            val angle = atan2((ty - oy).toDouble(), (tx - ox).toDouble())
            val halfWidthPx = 1.0f * pixelsPerMeter
            val nx = (-sin(angle) * halfWidthPx).toFloat()
            val ny = (cos(angle) * halfWidthPx).toFloat()
            val corridor = Path().apply {
                moveTo(ox + nx, oy + ny)
                lineTo(tx + nx, ty + ny)
                lineTo(tx - nx, ty - ny)
                lineTo(ox - nx, oy - ny)
                close()
            }
            previewFillPaint.color = Color.parseColor("#33A855F7")
            previewStrokePaint.color = Color.parseColor(mainStrokeHex)
            canvas.drawPath(corridor, previewFillPaint)
            canvas.drawPath(corridor, previewStrokePaint)
        } else {
            // 射線・移動ライン
            previewStrokePaint.color = Color.parseColor(mainStrokeHex)
            canvas.drawLine(ox, oy, tx, ty, previewStrokePaint)
        }

        // 円形AoEプレビュー（半径Xm）
        if (ov.aoeRadiusMeters > 0) {
            val rPx = ov.aoeRadiusMeters * pixelsPerMeter
            previewFillPaint.color = Color.parseColor(if (isBlocked) "#28EF4444" else "#3038BDF8")
            previewStrokePaint.color = Color.parseColor(mainStrokeHex)
            canvas.drawCircle(tx, ty, rPx, previewFillPaint)
            canvas.drawCircle(tx, ty, rPx, previewStrokePaint)
        }

        if (ov.label.isNotBlank()) {
            nameTagPaint.color = Color.parseColor(if (isBlocked) "#FCA5A5" else "#BAE6FD")
            canvas.drawText(ov.label, tx, ty - dpF(18f), nameTagPaint)
        }
    }

    private fun drawUnitsAndTokens(canvas: Canvas, eng: BasicCombatEngine) {
        renderedTokens.clear()
        val visibleUnits = eng.units.filter { it.isActiveOnField() && it.companionType != "fellow" }
        val activeId = eng.activeUnitId

        // 同一座標（乱戦中心など）にいるユニット同士を視覚的に見分け・個別タップできるよう円周オフセットで配置
        val grouped = visibleUnits.groupBy {
            "${(it.expertX * 2).roundToInt()}_${(it.expertY * 2).roundToInt()}"
        }

        val tokenRadius = dpF(13.5f)
        for ((_, cluster) in grouped) {
            cluster.forEachIndexed { idx, u ->
                val (baseSx, baseSy) = worldToScreen(u.expertX, u.expertY)
                val (sx, sy) = if (cluster.size == 1) {
                    baseSx to baseSy
                } else {
                    val orbitR = dpF(19f) + (cluster.size - 2).coerceAtLeast(0) * dpF(3.5f)
                    val angle = -Math.PI / 2.0 + (2.0 * Math.PI * idx) / cluster.size
                    val ox = baseSx + (cos(angle) * orbitR).toFloat()
                    val oy = baseSy + (sin(angle) * orbitR).toFloat()
                    canvas.drawLine(baseSx, baseSy, ox, oy, leaderLinePaint)
                    ox to oy
                }

                val isCurrentTurn = u.id == activeId
                val isSelected = u.id == selectedUnitId

                // 外周ハイライト（手番ユニットはゴールド、選択ターゲットはシアン）
                if (isCurrentTurn || isSelected) {
                    tokenStrokePaint.strokeWidth = dpF(3f)
                    tokenStrokePaint.color = Color.parseColor(if (isCurrentTurn) "#FACC15" else "#38BDF8")
                    canvas.drawCircle(sx, sy, tokenRadius + dpF(3.5f), tokenStrokePaint)
                }

                // 本体トークン
                val fillHex = when {
                    u.isAlly && u.companionType == "mount" -> "#0D9488"
                    u.isAlly && u.companionType == "golem" -> "#4F46E5"
                    u.isAlly -> "#0284C7"
                    u.treasureEnhancements.isNotEmpty() -> "#9F1239"
                    else -> "#DC2626"
                }
                tokenFillPaint.color = Color.parseColor(fillHex)
                canvas.drawCircle(sx, sy, tokenRadius, tokenFillPaint)

                tokenStrokePaint.strokeWidth = dpF(1.6f)
                tokenStrokePaint.color = Color.parseColor(if (u.skirmishAreaId != null) "#FBBF24" else "#E2E8F0")
                canvas.drawCircle(sx, sy, tokenRadius, tokenStrokePaint)

                // トークン内短縮2文字ラベル
                val shortLabel = u.name.replace("“", "").replace("”", "").take(2)
                tokenTextPaint.color = Color.WHITE
                canvas.drawText(shortLabel, sx, sy + dpF(3.5f), tokenTextPaint)

                // 多部位バッジ／トレジャー強化バッジ
                val liveParts = u.parts.count { !it.isDefeated }
                if (liveParts > 1 || u.treasureEnhancements.isNotEmpty()) {
                    val bText = if (u.treasureEnhancements.isNotEmpty()) "💎$liveParts" else "${liveParts}部"
                    nameTagPaint.color = Color.parseColor("#FDE047")
                    canvas.drawText(bText, sx + tokenRadius, sy - tokenRadius + dpF(3f), nameTagPaint)
                }

                // 下部ミニHPバー＋名前＋座標
                val core = u.primaryPart()
                val hpRatio = (core.currentHp.toFloat() / core.maxHp.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val barW = dpF(28f)
                val barH = dpF(3.5f)
                val barLeft = sx - barW / 2f
                val barTop = sy + tokenRadius + dpF(2.5f)
                tokenFillPaint.color = Color.parseColor("#334155")
                canvas.drawRect(barLeft, barTop, barLeft + barW, barTop + barH, tokenFillPaint)
                tokenFillPaint.color = Color.parseColor(
                    when {
                        hpRatio > 0.5f -> "#22C55E"
                        hpRatio > 0.25f -> "#F59E0B"
                        else -> "#EF4444"
                    }
                )
                canvas.drawRect(barLeft, barTop, barLeft + barW * hpRatio, barTop + barH, tokenFillPaint)

                val stateMark = if (u.skirmishAreaId != null) "⚔" else ""
                nameTagPaint.color = Color.parseColor(if (u.isAlly) "#BAE6FD" else "#FECDD3")
                val compactName = if (u.name.length > 6) u.name.take(6) + "…" else u.name
                canvas.drawText("$stateMark$compactName", sx, barTop + barH + dpF(10f), nameTagPaint)

                renderedTokens.add(RenderedTokenHit(u, sx, sy, tokenRadius))
            }
        }
    }

    private fun drawTopStatusLegend(canvas: Canvas, eng: BasicCombatEngine) {
        val active = eng.activeUnit()
        val sel = eng.units.firstOrNull { it.id == selectedUnitId }
        val distInfo = if (active != null && sel != null && active.id != sel.id) {
            val d = ExpertCombatRules.unitDistanceCeil(active, sel, eng.expertSkirmishAreas)
            " ｜ 選択対象『${sel.name}』まで ${d}m"
        } else ""
        val text = "🗺 熟練戦闘2D盤面 [遭遇${eng.expertEncounterDistanceM}m / 乱戦${eng.expertSkirmishAreas.size}箇所]$distInfo"
        val padH = dpF(8f)
        val rect = RectF(dpF(6f), dpF(6f), (hudTextPaint.measureText(text) + padH * 2 + dpF(6f)).coerceAtMost(width - dpF(6f)), dpF(28f))
        canvas.drawRoundRect(rect, dpF(6f), dpF(6f), hudBannerPaint)
        canvas.drawText(text, rect.left + padH, rect.top + dpF(15f), hudTextPaint)
    }
}
