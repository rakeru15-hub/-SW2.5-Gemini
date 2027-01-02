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
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Tier 3: 各街固有2Dタウン・街区詳細マップView（v29 高精細イラスト＆3階層シームレス連携版）
 * - グランゼール（9街区・大迷宮門・〈守りの剣〉8本結界）、キングスフォール（八角城壁・環城線・高炉街・グロッソ港）、
 *   ユーシズ（五角マナ運河・『七色のマナ』学園）、ヴァイスシティ（ビスクーネ河・新旧街区分断運河）、
 *   ハーヴェス（ウォルタ運河・大灯台港）は専用の高解像度美麗ベースマップを描画。
 * - その他47拠点も13種のテーマに応じた城壁・屋根ブロック・石橋・闘技場観客席・浮遊岩島・砂漠オアシス・大樹冠を描画。
 * - ピンチズーム（1.0x〜3.0x）・ドラッグ移動・＋／－ズーム・ダブルタップ拡大／施設直入・番号バッジ＆VIP★バッジに対応。
 */
class TownLocalMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val MIN_ZOOM = 1.0f
        const val MAX_ZOOM = 3.0f

        fun recommendedHeightDp(buildingCount: Int): Int {
            val rows = ((buildingCount.coerceAtLeast(1) + 2) / 3).coerceAtLeast(3)
            return (rows * 76 + 32).coerceIn(300, 450)
        }
    }

    var layoutSpec: TownMapAndBuildingEngine.TownLayoutSpec? = null
        set(value) {
            val prevId = field?.region?.id
            field = value
            if (prevId != value?.region?.id) {
                resetZoom()
            } else {
                invalidate()
            }
        }

    var selectedBuildingId: String = ""
        set(value) {
            field = value
            invalidate()
        }

    /** WorldMapActivityの上部HUD内に埋め込む際は右上コンパスバッジを非表示にし、タッチを常時捕捉可能 */
    var showInternalCompassBadge: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var alwaysCaptureTouch: Boolean = false

    var onBuildingTapped: ((TownMapAndBuildingEngine.TownBuilding) -> Unit)? = null
    /** 選択中の建物ピンをダブルタップまたは再タップした際に即入館できるコールバック */
    var onBuildingEnterRequested: ((TownMapAndBuildingEngine.TownBuilding) -> Unit)? = null
    var onZoomChanged: ((Float) -> Unit)? = null

    private var zoomScale = 1.0f
    private var panX = 0f
    private var panY = 0f

    val currentZoomScale: Float
        get() = zoomScale

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.7f)
        color = Color.argb(42, 148, 163, 184)
    }
    private val terrainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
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
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        setShadowLayer(dp(3f), 0f, dp(1f), Color.argb(230, 2, 6, 23))
    }
    private val districtBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 11, 17, 32)
        style = Paint.Style.FILL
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
        strokeWidth = dp(1.4f)
        color = Color.parseColor("#334155")
    }
    private val tmpRect = RectF()
    private val clipPath = Path()

    private val hitTargets = mutableListOf<Pair<RectF, TownMapAndBuildingEngine.TownBuilding>>()

    fun resetZoom() {
        zoomScale = 1.0f
        panX = 0f
        panY = 0f
        onZoomChanged?.invoke(zoomScale)
        invalidate()
    }

    fun zoomBy(factor: Float) {
        if (width <= 0 || height <= 0) return
        val prev = zoomScale
        val next = (zoomScale * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val ratio = next / prev
        val cx = width * 0.5f
        val cy = height * 0.5f
        panX = cx - (cx - panX) * ratio
        panY = cy - (cy - panY) * ratio
        zoomScale = next
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        invalidate()
    }

    private fun clampPan() {
        if (width <= 0 || height <= 0) return
        val minPanX = width - width * zoomScale
        val minPanY = height - height * zoomScale
        panX = panX.coerceIn(min(0f, minPanX), max(0f, minPanX))
        panY = panY.coerceIn(min(0f, minPanY), max(0f, minPanY))
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val prev = zoomScale
                val next = (zoomScale * detector.scaleFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
                val factor = next / prev
                panX = detector.focusX - (detector.focusX - panX) * factor
                panY = detector.focusY - (detector.focusY - panY) * factor
                zoomScale = next
                clampPan()
                onZoomChanged?.invoke(zoomScale)
                invalidate()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (zoomScale > 1.02f || alwaysCaptureTouch) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    panX -= distanceX
                    panY -= distanceY
                    clampPan()
                    invalidate()
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val matched = findTappedBuilding(e.x, e.y)
                if (matched != null && onBuildingEnterRequested != null) {
                    selectedBuildingId = matched.id
                    onBuildingTapped?.invoke(matched)
                    onBuildingEnterRequested?.invoke(matched)
                    invalidate()
                    return true
                }
                val prev = zoomScale
                val next = if (zoomScale < 1.65f) 2.1f else 1.0f
                val factor = next / prev
                panX = e.x - (e.x - panX) * factor
                panY = e.y - (e.y - panY) * factor
                zoomScale = next
                clampPan()
                onZoomChanged?.invoke(zoomScale)
                invalidate()
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val matched = findTappedBuilding(e.x, e.y)
                if (matched != null) {
                    val wasSelected = (matched.id == selectedBuildingId)
                    selectedBuildingId = matched.id
                    onBuildingTapped?.invoke(matched)
                    if (wasSelected) {
                        onBuildingEnterRequested?.invoke(matched)
                    }
                    performClick()
                    invalidate()
                    return true
                }
                return false
            }
        }
    )

    private fun findTappedBuilding(tx: Float, ty: Float): TownMapAndBuildingEngine.TownBuilding? {
        return hitTargets
            .filter { it.first.contains(tx, ty) }
            .minByOrNull { (_, b) ->
                val sx = (b.mapX * width) * zoomScale + panX
                val sy = (b.mapY * height) * zoomScale + panY
                hypot((sx - tx).toDouble(), (sy - ty).toDouble())
            }?.second
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 10f || h <= 10f) return

        val spec = layoutSpec
        val theme = spec?.theme ?: TownMapAndBuildingEngine.UrbanMapTheme.STEPPE_RIVER_CROSSROAD

        // 角丸クリップ
        clipPath.reset()
        clipPath.addRoundRect(RectF(0f, 0f, w, h), dp(12f), dp(12f), Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)

        bgPaint.color = Color.parseColor(theme.groundHex)
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoomScale, zoomScale)

        val invScale = (1f / zoomScale).coerceIn(0.35f, 1.0f)

        // 1. 専用高解像度都市ベースマップ（グランゼール・キングスフォール・ユーシズ・ヴァイスシティ・ハーヴェス）またはリッチ建築プロシージャル描画
        val hiResBmp = spec?.region?.id?.let { AlframeHighResAtlasEngine.getCityBasemapBitmap(context, it) }
        if (hiResBmp != null && !hiResBmp.isRecycled) {
            tmpRect.set(0f, 0f, w, h)
            canvas.drawBitmap(hiResBmp, null, tmpRect, bmpPaint)
        } else if (spec != null) {
            drawRichProceduralUrbanGeography(canvas, w, h, spec)
        }

        // 繊細な測量グリッド
        gridPaint.strokeWidth = dp(0.65f) * invScale
        val step = dp(36f)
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

        // 施設間の街路ネットワーク
        val buildings = spec?.buildings.orEmpty()
        roadOuterPaint.color = Color.argb(140, 11, 17, 32)
        roadOuterPaint.strokeWidth = dp(5.2f) * invScale
        roadInnerPaint.color = Color.parseColor(theme.accentRoadHex)
        roadInnerPaint.alpha = if (hiResBmp != null) 120 else 160
        roadInnerPaint.strokeWidth = dp(2.1f) * invScale
        roadInnerPaint.pathEffect = if (theme == TownMapAndBuildingEngine.UrbanMapTheme.FLOATING_CONSTELLATION) {
            DashPathEffect(floatArrayOf(dp(6f) * invScale, dp(4f) * invScale), 0f)
        } else null

        spec?.roadEdges?.forEach { (i, j) ->
            if (i in buildings.indices && j in buildings.indices) {
                val b1 = buildings[i]
                val b2 = buildings[j]
                canvas.drawLine(b1.mapX * w, b1.mapY * h, b2.mapX * w, b2.mapY * h, roadOuterPaint)
                canvas.drawLine(b1.mapX * w, b1.mapY * h, b2.mapX * w, b2.mapY * h, roadInnerPaint)
            }
        }

        canvas.restore()

        // 2. スクリーン座標系でくっきり読める街区名バナー
        districtTextPaint.textSize = sp(9.4f)
        districtTextPaint.color = Color.parseColor("#BAE6FD")
        districtBgPaint.color = Color.argb(145, 11, 17, 32)
        spec?.districtLabels?.forEach { dl ->
            val sx = (dl.x * w) * zoomScale + panX
            val sy = (dl.y * h) * zoomScale + panY
            if (sx in -dp(60f)..(w + dp(60f)) && sy in -dp(20f)..(h + dp(20f))) {
                val tw = districtTextPaint.measureText(dl.name)
                tmpRect.set(sx - tw * 0.5f - dp(6f), sy - dp(10.5f), sx + tw * 0.5f + dp(6f), sy + dp(3.5f))
                canvas.drawRoundRect(tmpRect, dp(4f), dp(4f), districtBgPaint)
                canvas.drawText(dl.name, sx, sy, districtTextPaint)
            }
        }

        // 3. 建物ピンと番号バッジ描画（スクリーン座標系）
        hitTargets.clear()
        val maxPillWidth = ((w / 3.05f) * zoomScale.coerceAtMost(1.65f)) - dp(6f)
        val ordered = buildings.sortedBy { it.id == selectedBuildingId }
        for (bld in ordered) {
            drawBuildingNodeScreen(canvas, w, h, bld, maxPillWidth, isSelected = bld.id == selectedBuildingId)
        }

        // 右上コンパス＆倍率バッジ（単体街図表示時のみ）
        if (showInternalCompassBadge) {
            val zoomLbl = if (zoomScale > 1.05f) String.format(Locale.JAPAN, "▲N · %.1fx", zoomScale) else "▲N"
            badgeTextPaint.textSize = sp(9.2f)
            val zTw = badgeTextPaint.measureText(zoomLbl)
            tmpRect.set(w - zTw - dp(18f), dp(6f), w - dp(6f), dp(23f))
            districtBgPaint.color = Color.argb(195, 11, 17, 32)
            canvas.drawRoundRect(tmpRect, dp(99f), dp(99f), districtBgPaint)
            badgeTextPaint.color = Color.parseColor("#FDE68A")
            val zy = tmpRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
            canvas.drawText(zoomLbl, tmpRect.centerX(), zy, badgeTextPaint)
        }

        canvas.restore() // clipPath 解除
        canvas.drawRoundRect(RectF(dp(0.7f), dp(0.7f), w - dp(0.7f), h - dp(0.7f)), dp(12f), dp(12f), borderPaint)
    }

    private fun drawRichProceduralUrbanGeography(
        canvas: Canvas,
        w: Float,
        h: Float,
        spec: TownMapAndBuildingEngine.TownLayoutSpec
    ) {
        val seed = abs(spec.region.id.hashCode())
        val theme = spec.theme

        // 各建物の周囲に味わい深い街並み屋根ブロックを自動配置（未開野営・浮遊星以外）
        if (theme !in setOf(
                TownMapAndBuildingEngine.UrbanMapTheme.FLOATING_CONSTELLATION,
                TownMapAndBuildingEngine.UrbanMapTheme.RUIN_WILDERNESS_CAMP
            )
        ) {
            val roofColor = when (theme) {
                TownMapAndBuildingEngine.UrbanMapTheme.DESERT_OASIS_CITADEL -> Color.argb(95, 146, 108, 68)
                TownMapAndBuildingEngine.UrbanMapTheme.FOREST_CANOPY_SANCTUARY -> Color.argb(95, 22, 101, 52)
                TownMapAndBuildingEngine.UrbanMapTheme.COLOSSEUM_RING -> Color.argb(95, 136, 68, 58)
                else -> Color.argb(90, 51, 65, 85)
            }
            blockPaint.color = roofColor
            spec.buildings.forEachIndexed { idx, b ->
                val bx = b.mapX * w
                val by = b.mapY * h
                for (k in 0..3) {
                    val ang = (seed + idx * 37 + k * 90) * 0.01745
                    val ox = (cos(ang) * dp(18f)).toFloat()
                    val oy = (sin(ang) * dp(13f)).toFloat()
                    canvas.drawRoundRect(
                        RectF(bx + ox - dp(8f), by + oy - dp(5f), bx + ox + dp(8f), by + oy + dp(5f)),
                        dp(2f), dp(2f), blockPaint
                    )
                }
            }
        }

        when (theme) {
            TownMapAndBuildingEngine.UrbanMapTheme.COLOSSEUM_RING -> {
                val cx = w * 0.50f
                val cy = h * 0.48f
                val rOuter = min(w, h) * 0.41f
                val rMid = min(w, h) * 0.28f
                val rSand = min(w, h) * 0.16f
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.argb(75, 120, 53, 15)
                canvas.drawCircle(cx, cy, rOuter, terrainPaint)
                terrainPaint.color = Color.argb(95, 180, 130, 70)
                canvas.drawCircle(cx, cy, rSand, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2.4f)
                terrainPaint.color = Color.parseColor("#99F59E0B")
                canvas.drawCircle(cx, cy, rOuter, terrainPaint)
                canvas.drawCircle(cx, cy, rMid, terrainPaint)
                canvas.drawCircle(cx, cy, rSand, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FLOATING_CONSTELLATION -> {
                spec.buildings.forEach { b ->
                    val ix = b.mapX * w
                    val iy = b.mapY * h
                    terrainPaint.style = Paint.Style.FILL
                    terrainPaint.color = Color.argb(55, 56, 189, 248)
                    canvas.drawOval(RectF(ix - dp(38f), iy - dp(22f), ix + dp(38f), iy + dp(24f)), terrainPaint)
                    terrainPaint.color = Color.argb(150, 30, 41, 59)
                    canvas.drawOval(RectF(ix - dp(30f), iy - dp(16f), ix + dp(30f), iy + dp(18f)), terrainPaint)
                    terrainPaint.style = Paint.Style.STROKE
                    terrainPaint.strokeWidth = dp(1.2f)
                    terrainPaint.color = Color.parseColor("#887DD3FC")
                    canvas.drawOval(RectF(ix - dp(30f), iy - dp(16f), ix + dp(30f), iy + dp(18f)), terrainPaint)
                }
            }
            TownMapAndBuildingEngine.UrbanMapTheme.DESERT_OASIS_CITADEL -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.argb(95, 13, 148, 136)
                canvas.drawOval(RectF(w * 0.36f, h * 0.40f, w * 0.64f, h * 0.58f), terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(3.5f)
                terrainPaint.color = Color.parseColor("#99D97706")
                canvas.drawRoundRect(RectF(w * 0.07f, h * 0.08f, w * 0.93f, h * 0.91f), dp(18f), dp(18f), terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FOREST_CANOPY_SANCTUARY -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.argb(75, 16, 185, 129)
                canvas.drawCircle(w * 0.50f, h * 0.32f, min(w, h) * 0.26f, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(9f)
                terrainPaint.color = Color.argb(90, 45, 212, 191)
                val stream = Path().apply {
                    moveTo(w * 0.15f, 0f)
                    cubicTo(w * 0.35f, h * 0.35f, w * 0.65f, h * 0.65f, w * 0.82f, h)
                }
                canvas.drawPath(stream, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.HARBOR_CANAL_CITY -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#550284C7")
                canvas.drawRect(0f, h * 0.80f, w, h, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(9f)
                val cX = w * (0.38f + (seed % 4) * 0.06f)
                canvas.drawLine(cX, 0f, w * 0.50f, h * 0.80f, terrainPaint)
                canvas.drawLine(w * 0.08f, h * 0.48f, w * 0.92f, h * 0.48f, terrainPaint)
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#8892400E")
                for (px in listOf(0.28f, 0.50f, 0.72f)) {
                    canvas.drawRect(w * px - dp(6f), h * 0.78f, w * px + dp(6f), h * 0.88f, terrainPaint)
                }
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FORTRESS_FRONTIER_WALL -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#66334155")
                canvas.drawRect(0f, 0f, w, h * 0.12f, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(3.2f)
                terrainPaint.color = Color.parseColor("#AAEF4444")
                canvas.drawLine(0f, h * 0.12f, w, h * 0.12f, terrainPaint)
                terrainPaint.color = Color.parseColor("#8894A3B8")
                canvas.drawRoundRect(RectF(w * 0.08f, h * 0.14f, w * 0.92f, h * 0.90f), dp(12f), dp(12f), terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.MOUNTAIN_SNOW_THERMAL -> {
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.argb(65, 186, 230, 253)
                val ridge = Path().apply {
                    moveTo(0f, h * 0.24f)
                    lineTo(w * 0.25f, h * 0.05f)
                    lineTo(w * 0.50f, h * 0.20f)
                    lineTo(w * 0.78f, h * 0.04f)
                    lineTo(w, h * 0.22f)
                    lineTo(w, 0f)
                    lineTo(0f, 0f)
                    close()
                }
                canvas.drawPath(ridge, terrainPaint)
                terrainPaint.color = Color.argb(85, 56, 189, 248)
                canvas.drawOval(RectF(w * 0.62f, h * 0.36f, w * 0.86f, h * 0.52f), terrainPaint)
            }
            else -> {
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(11f)
                terrainPaint.color = Color.parseColor("#4438BDF8")
                val yStart = h * (0.24f + (seed % 4) * 0.10f)
                val yEnd = h * (0.76f - (seed % 3) * 0.10f)
                val p = Path().apply {
                    moveTo(0f, yStart)
                    quadTo(w * 0.50f, h * 0.50f, w, yEnd)
                }
                canvas.drawPath(p, terrainPaint)
            }
        }
    }

    private fun drawBuildingNodeScreen(
        canvas: Canvas,
        viewW: Float,
        viewH: Float,
        bld: TownMapAndBuildingEngine.TownBuilding,
        maxPillWidth: Float,
        isSelected: Boolean
    ) {
        val cx = (bld.mapX * viewW) * zoomScale + panX
        val cy = (bld.mapY * viewH) * zoomScale + panY
        if (cx < -dp(60f) || cx > viewW + dp(60f) || cy < -dp(50f) || cy > viewH + dp(50f)) return

        val r = if (isSelected) dp(16.8f) else dp(14.8f)

        if (isSelected) {
            pinPaint.style = Paint.Style.FILL
            pinPaint.color = Color.parseColor("#4D38BDF8")
            canvas.drawCircle(cx, cy, r + dp(6.5f), pinPaint)
            pinStrokePaint.strokeWidth = dp(2.1f)
            pinStrokePaint.color = Color.parseColor("#38BDF8")
            canvas.drawCircle(cx, cy, r + dp(3.5f), pinStrokePaint)
        }

        // ドロップシャドウ
        pinPaint.style = Paint.Style.FILL
        pinPaint.color = Color.argb(145, 2, 6, 23)
        canvas.drawCircle(cx, cy + dp(1.8f), r + dp(1f), pinPaint)

        // ピン本体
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

        iconTextPaint.textSize = sp(12f)
        iconTextPaint.color = Color.WHITE
        val iconY = cy - (iconTextPaint.descent() + iconTextPaint.ascent()) / 2f
        canvas.drawText(bld.icon, cx, iconY, iconTextPaint)

        // 左上番号バッジ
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

        // 右上 ★重要NPC滞在バッジ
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

        // ラベルピル（拡大時はより長い施設名も省略せず表示）
        labelTextPaint.textSize = sp(9.0f)
        var lbl = if (zoomScale >= 1.55f) bld.simpleMenuTitle else bld.shortMapLabel
        while (lbl.length > 3 && labelTextPaint.measureText(lbl) + dp(10f) > maxPillWidth) {
            lbl = lbl.dropLast(2) + "…"
        }
        val tw = (labelTextPaint.measureText(lbl) + dp(10f)).coerceAtMost(maxPillWidth)
        val th = dp(15.5f)
        val lx = (cx - tw / 2f).coerceIn(dp(4f), viewW - tw - dp(4f))
        val ly = (cy + r + dp(3f)).coerceAtMost(viewH - th - dp(3f))
        val lRect = RectF(lx, ly, lx + tw, ly + th)

        pinPaint.color = Color.parseColor(if (isSelected) "#F20C4A6E" else "#E60B1120")
        canvas.drawRoundRect(lRect, dp(5f), dp(5f), pinPaint)
        pinStrokePaint.strokeWidth = dp(if (isSelected) 1.3f else 0.9f)
        pinStrokePaint.color = Color.parseColor(if (isSelected) "#38BDF8" else "#334155")
        canvas.drawRoundRect(lRect, dp(5f), dp(5f), pinStrokePaint)

        labelTextPaint.color = Color.parseColor(if (isSelected) "#FEF08A" else "#F1F5F9")
        val lyText = lRect.centerY() - (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
        canvas.drawText(lbl, lRect.centerX(), lyText, labelTextPaint)

        val halfCellW = (maxPillWidth / 2f).coerceAtLeast(dp(26f))
        val hitRect = RectF(
            cx - halfCellW,
            cy - r - dp(8f),
            cx + halfCellW,
            lRect.bottom + dp(6f)
        )
        hitTargets.add(hitRect to bld)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (alwaysCaptureTouch || zoomScale > 1.02f || event.pointerCount > 1) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
