package com.example.sw25floating.world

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
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 重なりゼロの3列×N行空間スロット配置による各街固有2DタウンマップView（v17）
 * - 建物数に応じて十分な縦幅を自動確保し、番号付きピン（①〜）と簡潔ラベルで押しやすさと視認性を両立
 */
class TownLocalMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        fun recommendedHeightDp(buildingCount: Int): Int {
            val rows = ((buildingCount.coerceAtLeast(1) + 2) / 3).coerceAtLeast(3)
            return (rows * 76 + 26).coerceIn(290, 440)
        }
    }

    var layoutSpec: TownMapAndBuildingEngine.TownLayoutSpec? = null
        set(value) {
            field = value
            invalidate()
        }

    var selectedBuildingId: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var onBuildingTapped: ((TownMapAndBuildingEngine.TownBuilding) -> Unit)? = null

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.7f)
        color = Color.parseColor("#18263C")
    }
    private val terrainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val roadOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val roadInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val districtTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pinStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val iconTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
        color = Color.parseColor("#2A3B59")
    }

    private val hitTargets = mutableListOf<Pair<RectF, TownMapAndBuildingEngine.TownBuilding>>()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 10f || h <= 10f) return

        val spec = layoutSpec
        val theme = spec?.theme ?: TownMapAndBuildingEngine.UrbanMapTheme.STEPPE_RIVER_CROSSROAD

        bgPaint.color = Color.parseColor(theme.groundHex)
        canvas.drawRoundRect(RectF(0f, 0f, w, h), dp(12f), dp(12f), bgPaint)

        val step = dp(32f)
        var gx = step
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            gx += step
        }
        var gy = step
        while (gy < h) {
            canvas.drawLine(0f, gy, w, gy, gridPaint)
            gy += step
        }

        if (spec != null) {
            drawUniqueUrbanGeography(canvas, w, h, spec)
        }

        districtTextPaint.textSize = sp(9.2f)
        districtTextPaint.color = Color.parseColor("#4D93C5FD")
        spec?.districtLabels?.forEach { dl ->
            canvas.drawText(dl.name, dl.x * w, dl.y * h, districtTextPaint)
        }

        val buildings = spec?.buildings.orEmpty()
        roadOuterPaint.color = Color.parseColor("#770F172A")
        roadOuterPaint.strokeWidth = dp(5f)
        roadInnerPaint.color = Color.parseColor(theme.accentRoadHex)
        roadInnerPaint.alpha = 135
        roadInnerPaint.strokeWidth = dp(2.2f)
        roadInnerPaint.pathEffect = if (theme == TownMapAndBuildingEngine.UrbanMapTheme.FLOATING_CONSTELLATION) {
            DashPathEffect(floatArrayOf(dp(6f), dp(4f)), 0f)
        } else null

        spec?.roadEdges?.forEach { (i, j) ->
            if (i in buildings.indices && j in buildings.indices) {
                val b1 = buildings[i]
                val b2 = buildings[j]
                canvas.drawLine(b1.mapX * w, b1.mapY * h, b2.mapX * w, b2.mapY * h, roadOuterPaint)
                canvas.drawLine(b1.mapX * w, b1.mapY * h, b2.mapX * w, b2.mapY * h, roadInnerPaint)
            }
        }

        badgeTextPaint.textSize = sp(9.5f)
        badgeTextPaint.color = Color.parseColor("#94A3B8")
        canvas.drawText("▲N", w - dp(18f), dp(15f), badgeTextPaint)

        hitTargets.clear()
        val maxPillWidth = (w / 3.15f) - dp(6f)
        val ordered = buildings.sortedBy { it.id == selectedBuildingId }
        for (bld in ordered) {
            drawBuildingNode(canvas, w, h, bld, maxPillWidth, isSelected = bld.id == selectedBuildingId)
        }

        canvas.drawRoundRect(RectF(dp(0.6f), dp(0.6f), w - dp(0.6f), h - dp(0.6f)), dp(12f), dp(12f), borderPaint)
    }

    private fun drawUniqueUrbanGeography(
        canvas: Canvas,
        w: Float,
        h: Float,
        spec: TownMapAndBuildingEngine.TownLayoutSpec
    ) {
        val seed = abs(spec.region.id.hashCode())
        val theme = spec.theme
        val waterCol = Color.parseColor(theme.waterOrTrackHex)

        when (theme) {
            TownMapAndBuildingEngine.UrbanMapTheme.RING_RAIL_METROPOLIS -> {
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(4f)
                terrainPaint.color = Color.parseColor("#2E3B4E")
                canvas.drawOval(RectF(w * 0.08f, h * 0.08f, w * 0.92f, h * 0.90f), terrainPaint)
                terrainPaint.strokeWidth = dp(2.2f)
                terrainPaint.color = waterCol
                terrainPaint.alpha = 170
                terrainPaint.pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(4f)), 0f)
                canvas.drawOval(RectF(w * 0.13f, h * 0.13f, w * 0.87f, h * 0.85f), terrainPaint)
                canvas.drawLine(0f, h * 0.50f, w, h * 0.50f, terrainPaint)
                terrainPaint.pathEffect = null
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#400284C7")
                canvas.drawRect(0f, h * 0.91f, w, h, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.LABYRINTH_GATE_CAPITAL -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#2E6D28D9")
                canvas.drawCircle(w * 0.50f, h * 0.16f, dp(36f), terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2f)
                terrainPaint.color = Color.parseColor("#77A78BFA")
                canvas.drawRoundRect(RectF(w * 0.07f, h * 0.06f, w * 0.93f, h * 0.92f), dp(22f), dp(22f), terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.RIVER_DIVIDED_VICE -> {
                val riverPath = Path().apply {
                    moveTo(w * 0.08f, 0f)
                    cubicTo(w * 0.20f, h * 0.35f, w * 0.06f, h * 0.65f, w * 0.16f, h)
                }
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(16f)
                terrainPaint.color = Color.parseColor("#4D0284C7")
                canvas.drawPath(riverPath, terrainPaint)
                terrainPaint.strokeWidth = dp(6f)
                canvas.drawLine(w * 0.14f, h * 0.48f, w, h * 0.52f, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FLOATING_CONSTELLATION -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#2238BDF8")
                spec.buildings.forEach { b ->
                    canvas.drawOval(
                        RectF(b.mapX * w - dp(32f), b.mapY * h - dp(18f), b.mapX * w + dp(32f), b.mapY * h + dp(20f)),
                        terrainPaint
                    )
                }
            }
            TownMapAndBuildingEngine.UrbanMapTheme.ACADEMY_PENTAGON -> {
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2f)
                terrainPaint.color = Color.parseColor("#4D818CF8")
                val cx = w * 0.50f
                val cy = h * 0.52f
                val r = kotlin.math.min(w, h) * 0.38f
                val poly = Path()
                for (k in 0..4) {
                    val ang = -Math.PI / 2 + k * (2 * Math.PI / 5)
                    val px = (cx + r * kotlin.math.cos(ang)).toFloat()
                    val py = (cy + r * kotlin.math.sin(ang)).toFloat()
                    if (k == 0) poly.moveTo(px, py) else poly.lineTo(px, py)
                }
                poly.close()
                canvas.drawPath(poly, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.HARBOR_CANAL_CITY -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#440284C7")
                canvas.drawRect(0f, h * 0.82f, w, h, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(6f)
                val cX = w * (0.36f + (seed % 4) * 0.07f)
                canvas.drawLine(cX, 0f, w * 0.50f, h * 0.82f, terrainPaint)
                canvas.drawLine(w * 0.10f, h * 0.48f, w * 0.90f, h * 0.48f, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.COLOSSEUM_RING -> {
                val cx = w * 0.50f
                val cy = h * 0.48f
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2.4f)
                terrainPaint.color = Color.parseColor("#66F59E0B")
                canvas.drawCircle(cx, cy, kotlin.math.min(w, h) * 0.25f, terrainPaint)
                canvas.drawCircle(cx, cy, kotlin.math.min(w, h) * 0.40f, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FORTRESS_FRONTIER_WALL -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#4D334155")
                canvas.drawRect(0f, 0f, w, h * 0.10f, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2.5f)
                terrainPaint.color = Color.parseColor("#88EF4444")
                canvas.drawLine(0f, h * 0.10f, w, h * 0.10f, terrainPaint)
            }
            else -> {
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(7f)
                terrainPaint.color = Color.parseColor("#3338BDF8")
                val yStart = h * (0.22f + (seed % 4) * 0.12f)
                val yEnd = h * (0.76f - (seed % 3) * 0.12f)
                val p = Path().apply {
                    moveTo(0f, yStart)
                    quadTo(w * 0.50f, h * 0.50f, w, yEnd)
                }
                canvas.drawPath(p, terrainPaint)
            }
        }
    }

    private fun drawBuildingNode(
        canvas: Canvas,
        w: Float,
        h: Float,
        bld: TownMapAndBuildingEngine.TownBuilding,
        maxPillWidth: Float,
        isSelected: Boolean
    ) {
        val cx = bld.mapX * w
        val cy = bld.mapY * h
        val r = if (isSelected) dp(16.5f) else dp(14.8f)

        if (isSelected) {
            pinPaint.style = Paint.Style.FILL
            pinPaint.color = Color.parseColor("#4438BDF8")
            canvas.drawCircle(cx, cy, r + dp(6f), pinPaint)
            pinStrokePaint.strokeWidth = dp(2f)
            pinStrokePaint.color = Color.parseColor("#38BDF8")
            canvas.drawCircle(cx, cy, r + dp(3.5f), pinStrokePaint)
        }

        // ピン円本体
        pinPaint.style = Paint.Style.FILL
        pinPaint.color = Color.parseColor(bld.category.pinBgHex)
        canvas.drawCircle(cx, cy, r, pinPaint)

        pinStrokePaint.strokeWidth = dp(if (isSelected) 2.2f else 1.5f)
        pinStrokePaint.color = Color.parseColor(
            when {
                isSelected -> "#FDE047"
                bld.importantNpcs.isNotEmpty() -> "#F59E0B"
                else -> bld.category.pinBorderHex
            }
        )
        canvas.drawCircle(cx, cy, r, pinStrokePaint)

        // アイコン
        iconTextPaint.textSize = sp(12f)
        iconTextPaint.color = Color.WHITE
        val iconY = cy - (iconTextPaint.descent() + iconTextPaint.ascent()) / 2f
        canvas.drawText(bld.icon, cx, iconY, iconTextPaint)

        // 左上番号バッジ（1〜N）＋ 右上★VIPドット
        val numStr = "${bld.pinNumber}"
        badgeTextPaint.textSize = sp(8.5f)
        val nr = dp(8.2f)
        val ncx = cx - r * 0.72f
        val ncy = cy - r * 0.72f
        pinPaint.color = Color.parseColor(if (isSelected) "#0284C7" else "#0F172A")
        canvas.drawCircle(ncx, ncy, nr, pinPaint)
        pinStrokePaint.strokeWidth = dp(1f)
        pinStrokePaint.color = Color.parseColor("#93C5FD")
        canvas.drawCircle(ncx, ncy, nr, pinStrokePaint)
        badgeTextPaint.color = Color.WHITE
        val nyText = ncy - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(numStr, ncx, nyText, badgeTextPaint)

        if (bld.importantNpcs.isNotEmpty()) {
            val scx = cx + r * 0.72f
            val scy = cy - r * 0.72f
            pinPaint.color = Color.parseColor("#78350F")
            canvas.drawCircle(scx, scy, dp(7.5f), pinPaint)
            pinStrokePaint.color = Color.parseColor("#FBBF24")
            canvas.drawCircle(scx, scy, dp(7.5f), pinStrokePaint)
            badgeTextPaint.color = Color.parseColor("#FEF08A")
            val syText = scy - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
            canvas.drawText("★", scx, syText, badgeTextPaint)
        }

        // 下部ラベルピル（列幅上限 maxPillWidth 内に厳密クランプして隣列との重なりを完全防止）
        labelTextPaint.textSize = sp(9.0f)
        var lbl = bld.shortMapLabel
        while (lbl.length > 3 && labelTextPaint.measureText(lbl) + dp(10f) > maxPillWidth) {
            lbl = lbl.dropLast(2) + "…"
        }
        val tw = (labelTextPaint.measureText(lbl) + dp(10f)).coerceAtMost(maxPillWidth)
        val th = dp(15.5f)
        val lx = (cx - tw / 2f).coerceIn(dp(4f), w - tw - dp(4f))
        val ly = (cy + r + dp(3f)).coerceAtMost(h - th - dp(3f))
        val lRect = RectF(lx, ly, lx + tw, ly + th)

        pinPaint.color = Color.parseColor(if (isSelected) "#F20C4A6E" else "#D90F172A")
        canvas.drawRoundRect(lRect, dp(5f), dp(5f), pinPaint)
        pinStrokePaint.strokeWidth = dp(if (isSelected) 1.3f else 0.8f)
        pinStrokePaint.color = Color.parseColor(if (isSelected) "#38BDF8" else "#334155")
        canvas.drawRoundRect(lRect, dp(5f), dp(5f), pinStrokePaint)

        labelTextPaint.color = Color.parseColor(if (isSelected) "#FEF08A" else "#F1F5F9")
        val lyText = lRect.centerY() - (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
        canvas.drawText(lbl, lRect.centerX(), lyText, labelTextPaint)

        // セル全体の広い非重複タップ領域
        val halfCellW = maxPillWidth / 2f
        val hitRect = RectF(
            cx - halfCellW,
            cy - r - dp(8f),
            cx + halfCellW,
            lRect.bottom + dp(6f)
        )
        hitTargets.add(hitRect to bld)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(false)
            return true
        }
        if (event.action == MotionEvent.ACTION_UP) {
            val tx = event.x
            val ty = event.y
            val matched = hitTargets
                .filter { it.first.contains(tx, ty) }
                .minByOrNull { (_, b) ->
                    hypot((b.mapX * width - tx).toDouble(), (b.mapY * height - ty).toDouble())
                }
            if (matched != null) {
                selectedBuildingId = matched.second.id
                onBuildingTapped?.invoke(matched.second)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()
}
