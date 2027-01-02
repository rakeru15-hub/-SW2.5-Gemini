package com.example.sw25floating.world

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.example.sw25floating.data.WorldMacroRegion
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.data.WorldRoute
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * ラクシア世界・アルフレイム大陸＆ケルディオン大陸 高解像度ハイブリッド地図キャンバス (v28)
 * - 2560×2560 高精細陰影レリーフ＋BitmapRegionDecoder非同期ビューポート部分デコード（最大8.0xズーム・4K/8Kカスタム地図対応）
 * - サブピクセル整合フラクタル海岸線・湖沼・蛇行河川・地方境界線・DataPack優先度オーバーレイ合成
 * - 4段階セマンティックLOD（拡大倍率に応じた海域・湾・山脈・河川・砂漠・森林・推奨Lvの段階表示）
 * - 現在地 ➔ 目的地の発光ルート・進行方向シェブロン・乗継リング・優先度順ラベル衝突回避・動的縮尺スケールバー
 */
class RaxiaMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val MIN_ZOOM = 1.0f
        const val MAX_ZOOM = 8.0f
        private const val WORLD_SPAN_KM = 3200f // アルフレイム大陸東西スケール目安
    }

    var regions: List<WorldRegion> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var routes: List<WorldRoute> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var macroRegions: List<WorldMacroRegion> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var currentPartyRegionId: String = "bullight_harves"
        set(value) {
            field = value
            invalidate()
        }

    var selectedRegionId: String = "bullight_harves"
        set(value) {
            field = value
            invalidate()
        }

    var highlightedMacroId: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var activeAbyssRegionIds: Set<String> = emptySet()
        set(value) {
            field = value
            invalidate()
        }

    var highlightedRouteNodeIds: List<String> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var displayPrefs: AlframeHighResAtlasEngine.MapDisplayPrefs =
        AlframeHighResAtlasEngine.MapDisplayPrefs()
        set(value) {
            field = value
            invalidate()
        }

    var onRegionSelected: ((WorldRegion) -> Unit)? = null
    var onZoomChanged: ((Float) -> Unit)? = null

    private var zoomScale = 1.35f
    private var panX = 0f
    private var panY = 0f

    val currentZoomScale: Float
        get() = zoomScale

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val viewportSession = AlframeHighResAtlasEngine.ViewportStreamSession()
    private var cachedPathWidth = -1f
    private var cachedPathHeight = -1f
    private var cachedSpecRef: AlframeHighResAtlasEngine.CartographySpec? = null
    private val landPaths = ArrayList<Pair<Boolean, Path>>()
    private val lakePaths = ArrayList<Path>()
    private val riverPaths = ArrayList<Pair<Float, Path>>()
    private val borderPaths = ArrayList<Path>()
    private val wallPath = Path()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val seaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(20, 125, 211, 252)
        style = Paint.Style.STROKE
        strokeWidth = dp(0.7f)
    }
    private val subGridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(13, 148, 163, 184)
        style = Paint.Style.STROKE
        strokeWidth = dp(0.5f)
    }
    private val gridMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(36, 125, 211, 252)
        style = Paint.Style.STROKE
        strokeWidth = dp(0.95f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val coastalGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(44, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val tacticalLandFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B2B25")
        style = Paint.Style.FILL
    }
    private val landStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 134, 179, 148)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val lakeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F3152")
        style = Paint.Style.FILL
    }
    private val lakeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(155, 125, 211, 252)
        style = Paint.Style.STROKE
    }
    private val riverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val macroBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 226, 232, 240)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val macroHighlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(24, 56, 189, 248)
        style = Paint.Style.FILL
    }
    private val macroHighlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 56, 189, 248)
        style = Paint.Style.STROKE
    }
    private val wallGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(105, 248, 113, 113)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val customOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 234, 215, 173)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val seaRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val airRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 192, 132, 252)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val activeRouteGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(105, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val activeRouteCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val activeRouteDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FEF08A")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FEF08A")
        style = Paint.Style.FILL
    }
    private val macroLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(11f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        textAlign = Paint.Align.CENTER
        setShadowLayer(dp(2.5f), 0f, dp(1f), Color.argb(180, 2, 6, 23))
    }
    private val seaLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 125, 211, 252)
        textSize = dp(9.5f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
        setShadowLayer(dp(2f), 0f, dp(1f), Color.argb(170, 2, 6, 23))
    }
    private val terrainLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(8.8f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
        setShadowLayer(dp(2.2f), 0f, dp(1f), Color.argb(210, 2, 6, 23))
    }
    private val nodeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 2, 6, 23)
        style = Paint.Style.FILL
    }
    private val nodeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val nodeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 11, 17, 32)
        style = Paint.Style.FILL
    }
    private val labelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.0f)
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = dp(10f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val hudOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val tmpPath = Path()
    private val tmpRect = RectF()
    private val visibleNormRect = RectF()
    private val placedLabelRects = ArrayList<RectF>(72)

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
                scheduleHighResViewportDecode()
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
                panX -= distanceX
                panY -= distanceY
                clampPan()
                scheduleHighResViewportDecode()
                invalidate()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val prev = zoomScale
                val next = when {
                    zoomScale < 2.1f -> 2.7f
                    zoomScale < 4.2f -> 5.0f
                    else -> 1.35f
                }
                val factor = next / prev
                panX = e.x - (e.x - panX) * factor
                panY = e.y - (e.y - panY) * factor
                zoomScale = next
                clampPan()
                onZoomChanged?.invoke(zoomScale)
                scheduleHighResViewportDecode()
                invalidate()
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val hit = findNearestNodeAtScreen(e.x, e.y)
                if (hit != null) {
                    selectedRegionId = hit.id
                    onRegionSelected?.invoke(hit)
                    invalidate()
                    return true
                }
                return false
            }
        }
    )

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        displayPrefs = AlframeHighResAtlasEngine.loadDisplayPrefs(context)
        AlframeHighResAtlasEngine.ensureOverviewLoadedAsync(context) {
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        viewportSession.cancelPending()
        super.onDetachedFromWindow()
    }

    fun reloadAtlasAssetsAndPrefs() {
        displayPrefs = AlframeHighResAtlasEngine.loadDisplayPrefs(context)
        cachedSpecRef = null
        AlframeHighResAtlasEngine.ensureOverviewLoadedAsync(context) {
            scheduleHighResViewportDecode()
            invalidate()
        }
        scheduleHighResViewportDecode()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        seaPaint.shader = LinearGradient(
            0f, 0f, w.toFloat().coerceAtLeast(1f) * 0.35f, h.toFloat().coerceAtLeast(1f),
            intArrayOf(
                Color.parseColor("#050F1E"),
                Color.parseColor("#0A1D35"),
                Color.parseColor("#0E294A")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        if (oldw == 0 && oldh == 0) {
            if (highlightedRouteNodeIds.size >= 2) {
                focusOnRoute(highlightedRouteNodeIds)
            } else {
                focusOnRegionId(selectedRegionId.ifBlank { currentPartyRegionId }, targetZoom = 1.8f)
            }
        } else {
            clampPan()
            scheduleHighResViewportDecode()
        }
    }

    fun resetOverview() {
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
        scheduleHighResViewportDecode()
        invalidate()
    }

    fun focusOnRegionId(regionId: String, targetZoom: Float = 2.0f) {
        val reg = regions.firstOrNull { it.id == regionId } ?: return
        if (width <= 0 || height <= 0) return
        zoomScale = targetZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val wx = (reg.mapX / 1000f) * width
        val wy = (reg.mapY / 1000f) * height
        panX = (width * 0.5f) - wx * zoomScale
        panY = (height * 0.5f) - wy * zoomScale
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        scheduleHighResViewportDecode()
        invalidate()
    }

    fun focusOnMacroBounds(macro: WorldMacroRegion) {
        if (width <= 0 || height <= 0) return
        val cx = ((macro.boundsX1 + macro.boundsX2) * 0.5f / 1000f) * width
        val cy = ((macro.boundsY1 + macro.boundsY2) * 0.5f / 1000f) * height
        val spanX = ((macro.boundsX2 - macro.boundsX1).coerceAtLeast(160) / 1000f) * width
        val spanY = ((macro.boundsY2 - macro.boundsY1).coerceAtLeast(160) / 1000f) * height
        val fitZoom = min(width / (spanX * 1.15f), height / (spanY * 1.15f)).coerceIn(1.15f, 3.6f)
        zoomScale = fitZoom
        panX = (width * 0.5f) - cx * zoomScale
        panY = (height * 0.5f) - cy * zoomScale
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        scheduleHighResViewportDecode()
        invalidate()
    }

    fun focusOnRoute(nodeIds: List<String>) {
        if (width <= 0 || height <= 0) return
        val regMap = regions.associateBy { it.id }
        val pts = nodeIds.mapNotNull { regMap[it] }
        if (pts.isEmpty()) return
        if (pts.size == 1) {
            focusOnRegionId(pts.first().id, 2.0f)
            return
        }
        val minX = pts.minOf { it.mapX }
        val maxX = pts.maxOf { it.mapX }
        val minY = pts.minOf { it.mapY }
        val maxY = pts.maxOf { it.mapY }
        val cx = ((minX + maxX) * 0.5f / 1000f) * width
        val cy = ((minY + maxY) * 0.5f / 1000f) * height
        val spanX = ((maxX - minX).coerceAtLeast(130) / 1000f) * width
        val spanY = ((maxY - minY).coerceAtLeast(130) / 1000f) * height
        val fitZoom = min(width / (spanX * 1.48f), height / (spanY * 1.55f)).coerceIn(1.1f, 3.8f)
        zoomScale = fitZoom
        panX = (width * 0.5f) - cx * zoomScale
        panY = (height * 0.5f) - cy * zoomScale
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        scheduleHighResViewportDecode()
        invalidate()
    }

    private fun clampPan() {
        if (width <= 0 || height <= 0) return
        val minPanX = width - width * zoomScale
        val minPanY = height - height * zoomScale
        panX = panX.coerceIn(min(0f, minPanX), max(0f, minPanX))
        panY = panY.coerceIn(min(0f, minPanY), max(0f, minPanY))
    }

    private fun computeVisibleNormRect(out: RectF) {
        if (width <= 0 || height <= 0) {
            out.set(0f, 0f, 1000f, 1000f)
            return
        }
        val left = ((-panX / zoomScale) / width * 1000f).coerceIn(0f, 1000f)
        val top = ((-panY / zoomScale) / height * 1000f).coerceIn(0f, 1000f)
        val right = (((width - panX) / zoomScale) / width * 1000f).coerceIn(0f, 1000f)
        val bottom = (((height - panY) / zoomScale) / height * 1000f).coerceIn(0f, 1000f)
        out.set(left, top, right, bottom)
    }

    private fun scheduleHighResViewportDecode() {
        if (!displayPrefs.showHighResRelief || zoomScale < 1.55f || width <= 0 || height <= 0) return
        computeVisibleNormRect(visibleNormRect)
        viewportSession.requestHighResSliceIfNeeded(
            context = context,
            visibleNormRect = visibleNormRect,
            viewWidthPx = width,
            viewHeightPx = height,
            zoomScale = zoomScale
        ) {
            invalidate()
        }
    }

    private fun worldToScreenX(normX: Float): Float = ((normX / 1000f) * width) * zoomScale + panX
    private fun worldToScreenY(normY: Float): Float = ((normY / 1000f) * height) * zoomScale + panY

    private fun findNearestNodeAtScreen(sx: Float, sy: Float): WorldRegion? {
        val maxTapDist = dp(28f)
        var best: WorldRegion? = null
        var bestDist = maxTapDist
        for (r in regions) {
            if (!r.unlocked) continue
            val nx = worldToScreenX(r.mapX.toFloat())
            val ny = worldToScreenY(r.mapY.toFloat())
            val d = hypot((sx - nx).toDouble(), (sy - ny).toDouble()).toFloat()
            if (d <= bestDist) {
                bestDist = d
                best = r
            }
        }
        return best
    }

    private fun buildPathFromFlat(pts: FloatArray, w: Float, h: Float, closed: Boolean, target: Path) {
        target.reset()
        if (pts.size < 4) return
        target.moveTo((pts[0] / 1000f) * w, (pts[1] / 1000f) * h)
        var i = 2
        while (i + 1 < pts.size) {
            target.lineTo((pts[i] / 1000f) * w, (pts[i + 1] / 1000f) * h)
            i += 2
        }
        if (closed) target.close()
    }

    private fun ensureVectorPathsBuilt(spec: AlframeHighResAtlasEngine.CartographySpec, w: Float, h: Float) {
        if (cachedSpecRef === spec && cachedPathWidth == w && cachedPathHeight == h) return
        cachedSpecRef = spec
        cachedPathWidth = w
        cachedPathHeight = h

        landPaths.clear()
        for (lm in spec.landmasses) {
            val p = Path()
            buildPathFromFlat(lm.points, w, h, closed = true, target = p)
            landPaths.add(lm.isMajor to p)
        }

        lakePaths.clear()
        for (lk in spec.lakes) {
            val p = Path()
            buildPathFromFlat(lk.points, w, h, closed = true, target = p)
            lakePaths.add(p)
        }

        riverPaths.clear()
        for (rv in spec.rivers) {
            val p = Path()
            buildPathFromFlat(rv.points, w, h, closed = false, target = p)
            riverPaths.add(rv.width to p)
        }

        borderPaths.clear()
        for (bd in spec.macroBorders) {
            val p = Path()
            buildPathFromFlat(bd.points, w, h, closed = false, target = p)
            borderPaths.add(p)
        }

        buildPathFromFlat(spec.abyssWallPoints, w, h, closed = false, target = wallPath)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val spec = AlframeHighResAtlasEngine.getMergedSpec(context)
        ensureVectorPathsBuilt(spec, w, h)

        // 1. 深海グラデーション下地
        canvas.drawRect(0f, 0f, w, h, seaPaint)

        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoomScale, zoomScale)

        val invScale = (1f / zoomScale).coerceIn(0.16f, 1.0f)

        // 2. 高解像度2.5K地形レリーフ（概要ミップマップ ＋ 高倍率BitmapRegionDecoderネイティブタイル）
        var drewReliefBitmap = false
        if (displayPrefs.showHighResRelief) {
            val overview = AlframeHighResAtlasEngine.getCachedOverviewBitmap()
            if (overview != null && !overview.isRecycled) {
                tmpRect.set(0f, 0f, w, h)
                canvas.drawBitmap(overview, null, tmpRect, bitmapPaint)
                drewReliefBitmap = true
            } else {
                AlframeHighResAtlasEngine.ensureOverviewLoadedAsync(context) { invalidate() }
            }

            if (zoomScale >= 1.55f) {
                val slice = viewportSession.currentSlice
                if (slice != null && !slice.bitmap.isRecycled) {
                    tmpRect.set(
                        (slice.normRect.left / 1000f) * w,
                        (slice.normRect.top / 1000f) * h,
                        (slice.normRect.right / 1000f) * w,
                        (slice.normRect.bottom / 1000f) * h
                    )
                    canvas.drawBitmap(slice.bitmap, null, tmpRect, bitmapPaint)
                    drewReliefBitmap = true
                } else {
                    scheduleHighResViewportDecode()
                }
            }
        }

        // 経緯線グリッド（2.4x以上では5%刻みの精密サブグリッドも表示）
        if (zoomScale >= 2.4f) {
            subGridPaint.strokeWidth = dp(0.55f) * invScale
            for (i in 1..19 step 2) {
                val gx = (i / 20f) * w
                val gy = (i / 20f) * h
                canvas.drawLine(gx, 0f, gx, h, subGridPaint)
                canvas.drawLine(0f, gy, w, gy, subGridPaint)
            }
        }
        gridPaint.strokeWidth = dp(0.75f) * invScale
        gridMajorPaint.strokeWidth = dp(0.95f) * invScale
        gridMajorPaint.pathEffect = DashPathEffect(floatArrayOf(dp(4f) * invScale, dp(4f) * invScale), 0f)
        for (i in 1..9) {
            val gx = (i / 10f) * w
            val gy = (i / 10f) * h
            val p = if (i == 5) gridMajorPaint else gridPaint
            canvas.drawLine(gx, 0f, gx, h, p)
            canvas.drawLine(0f, gy, w, gy, p)
        }

        // 3. サブピクセル・ベクター海岸線＆水系（8.0x拡大でも輪郭が一切ボケない！）
        if (!drewReliefBitmap) {
            coastalGlowPaint.strokeWidth = dp(5.5f) * invScale
            for ((isMajor, path) in landPaths) {
                if (isMajor) canvas.drawPath(path, coastalGlowPaint)
                canvas.drawPath(path, tacticalLandFillPaint)
            }
            for (lp in lakePaths) {
                canvas.drawPath(lp, lakeFillPaint)
            }
        }

        // 河川ベクターハイライト
        for ((rvW, rPath) in riverPaths) {
            riverPaint.strokeWidth = dp(rvW * 0.95f) * invScale
            riverPaint.alpha = if (drewReliefBitmap) 170 else 210
            canvas.drawPath(rPath, riverPaint)
        }

        // 湖岸エッジと海岸線シャープストローク
        lakeStrokePaint.strokeWidth = dp(0.95f) * invScale
        for (lp in lakePaths) {
            canvas.drawPath(lp, lakeStrokePaint)
        }
        landStrokePaint.strokeWidth = dp(if (drewReliefBitmap) 1.05f else 1.45f) * invScale
        landStrokePaint.alpha = if (drewReliefBitmap) 150 else 220
        for ((_, path) in landPaths) {
            canvas.drawPath(path, landStrokePaint)
        }

        // 地方境界破線
        if (displayPrefs.showMacroBordersAndGeoNames) {
            macroBorderPaint.strokeWidth = dp(1.0f) * invScale
            macroBorderPaint.pathEffect = DashPathEffect(floatArrayOf(dp(4.5f) * invScale, dp(3.5f) * invScale), 0f)
            for (bp in borderPaths) {
                canvas.drawPath(bp, macroBorderPaint)
            }
        }

        // 選択中地方のバウンディングハイライト
        if (highlightedMacroId.isNotBlank()) {
            macroRegions.firstOrNull { it.id == highlightedMacroId }?.let { macro ->
                tmpRect.set(
                    (macro.boundsX1 / 1000f) * w,
                    (macro.boundsY1 / 1000f) * h,
                    (macro.boundsX2 / 1000f) * w,
                    (macro.boundsY2 / 1000f) * h
                )
                macroHighlightStrokePaint.strokeWidth = dp(1.35f) * invScale
                macroHighlightStrokePaint.pathEffect = DashPathEffect(floatArrayOf(dp(5f) * invScale, dp(3f) * invScale), 0f)
                canvas.drawRoundRect(tmpRect, dp(10f) * invScale, dp(10f) * invScale, macroHighlightFillPaint)
                canvas.drawRoundRect(tmpRect, dp(10f) * invScale, dp(10f) * invScale, macroHighlightStrokePaint)
            }
        }

        // “奈落の壁”象徴バリアライン
        if (!wallPath.isEmpty) {
            wallGlowPaint.strokeWidth = dp(5.2f) * invScale
            wallPaint.strokeWidth = dp(2.5f) * invScale
            canvas.drawPath(wallPath, wallGlowPaint)
            canvas.drawPath(wallPath, wallPaint)
        }

        // DataPack `map_overlays` による拡張ベクター描画（今後の数十回の地域サプリ改修に自動対応）
        for (ov in spec.customOverlays) {
            if (zoomScale < ov.minZoom) continue
            if (ov.points.size >= 4) {
                buildPathFromFlat(ov.points, w, h, closed = ov.closed, target = tmpPath)
                customOverlayPaint.color = try { Color.parseColor(ov.colorHex) } catch (_: Exception) { Color.CYAN }
                customOverlayPaint.strokeWidth = dp(ov.strokeWidth) * invScale
                customOverlayPaint.style = if (ov.kind in setOf("island", "lake")) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
                canvas.drawPath(tmpPath, customOverlayPaint)
            }
        }

        // 4. 交通ネットワーク描画（全路線 / 主要幹線 / 選択経路のみ）
        val regMap = regions.associateBy { it.id }
        val hasActiveRouteHighlight = highlightedRouteNodeIds.size >= 2
        if (displayPrefs.routeDisplayMode != 2) {
            val routeDimFactor = if (hasActiveRouteHighlight) 0.50f else 0.92f
            val drawnPairs = HashSet<String>()
            val sortedRoutes = routes.sortedBy {
                when (it.transportMode) {
                    "train", "train_first" -> 0
                    "ship", "ferry" -> 1
                    "stagecoach", "wagon_charter", "sand_ship", "walk" -> 2
                    else -> 3
                }
            }
            railPaint.pathEffect = DashPathEffect(floatArrayOf(dp(5f) * invScale, dp(3f) * invScale), 0f)
            seaRoutePaint.pathEffect = DashPathEffect(floatArrayOf(dp(4f) * invScale, dp(4f) * invScale), 0f)
            airRoutePaint.pathEffect = DashPathEffect(floatArrayOf(dp(2.5f) * invScale, dp(4.5f) * invScale), 0f)

            for (rt in sortedRoutes) {
                val categoryBucket = when (rt.transportMode) {
                    "train", "train_first" -> "rail"
                    "ship", "ferry" -> "sea"
                    "airship", "airship_charter", "teleporter" -> "air"
                    else -> "land"
                }
                if (displayPrefs.routeDisplayMode == 1 && categoryBucket !in setOf("rail", "sea")) {
                    continue
                }
                val a = regMap[rt.fromRegionId] ?: continue
                val b = regMap[rt.toRegionId] ?: continue
                val pairKey = if (a.id < b.id) "${a.id}_${b.id}_$categoryBucket" else "${b.id}_${a.id}_$categoryBucket"
                if (!drawnPairs.add(pairKey)) continue

                val ax = (a.mapX / 1000f) * w
                val ay = (a.mapY / 1000f) * h
                val bx = (b.mapX / 1000f) * w
                val by = (b.mapY / 1000f) * h

                when (categoryBucket) {
                    "rail" -> {
                        railPaint.alpha = (240 * routeDimFactor).toInt()
                        railPaint.strokeWidth = dp(2.2f) * invScale
                        canvas.drawLine(ax, ay, bx, by, railPaint)
                    }
                    "sea" -> {
                        seaRoutePaint.alpha = (180 * routeDimFactor).toInt()
                        seaRoutePaint.strokeWidth = dp(1.4f) * invScale
                        canvas.drawLine(ax, ay, bx, by, seaRoutePaint)
                    }
                    "air" -> {
                        airRoutePaint.alpha = (150 * routeDimFactor).toInt()
                        airRoutePaint.strokeWidth = dp(1.2f) * invScale
                        tmpPath.reset()
                        tmpPath.moveTo(ax, ay)
                        val mx = (ax + bx) * 0.5f
                        val my = (ay + by) * 0.5f - dp(18f) * invScale
                        tmpPath.quadTo(mx, my, bx, by)
                        canvas.drawPath(tmpPath, airRoutePaint)
                    }
                    else -> {
                        roadPaint.alpha = (145 * routeDimFactor).toInt()
                        roadPaint.strokeWidth = dp(1.3f) * invScale
                        canvas.drawLine(ax, ay, bx, by, roadPaint)
                    }
                }
            }
        }

        // 4.5 アクティブルート発光ハイライト＆方向シェブロン
        if (hasActiveRouteHighlight) {
            val routeNodes = highlightedRouteNodeIds.mapNotNull { regMap[it] }
            if (routeNodes.size >= 2) {
                tmpPath.reset()
                routeNodes.forEachIndexed { idx, node ->
                    val nx = (node.mapX / 1000f) * w
                    val ny = (node.mapY / 1000f) * h
                    if (idx == 0) tmpPath.moveTo(nx, ny) else tmpPath.lineTo(nx, ny)
                }
                activeRouteGlowPaint.strokeWidth = dp(8.5f) * invScale
                activeRouteCorePaint.strokeWidth = dp(3.1f) * invScale
                activeRouteDashPaint.strokeWidth = dp(1.5f) * invScale
                activeRouteDashPaint.pathEffect = DashPathEffect(floatArrayOf(dp(4.5f) * invScale, dp(4.5f) * invScale), 0f)
                canvas.drawPath(tmpPath, activeRouteGlowPaint)
                canvas.drawPath(tmpPath, activeRouteCorePaint)
                canvas.drawPath(tmpPath, activeRouteDashPaint)

                val arrowSize = dp(5.2f) * invScale
                for (i in 0 until routeNodes.lastIndex) {
                    val a = routeNodes[i]
                    val b = routeNodes[i + 1]
                    val ax = (a.mapX / 1000f) * w
                    val ay = (a.mapY / 1000f) * h
                    val bx = (b.mapX / 1000f) * w
                    val by = (b.mapY / 1000f) * h
                    val segLen = hypot((bx - ax).toDouble(), (by - ay).toDouble()).toFloat()
                    if (segLen < dp(16f) * invScale) continue
                    val mx = (ax + bx) * 0.5f
                    val my = (ay + by) * 0.5f
                    val angle = atan2((by - ay).toDouble(), (bx - ax).toDouble()).toFloat()
                    tmpPath.reset()
                    tmpPath.moveTo(
                        mx + cos(angle.toDouble()).toFloat() * arrowSize,
                        my + sin(angle.toDouble()).toFloat() * arrowSize
                    )
                    tmpPath.lineTo(
                        mx + cos((angle + 2.45f).toDouble()).toFloat() * arrowSize,
                        my + sin((angle + 2.45f).toDouble()).toFloat() * arrowSize
                    )
                    tmpPath.lineTo(
                        mx + cos((angle - 2.45f).toDouble()).toFloat() * arrowSize,
                        my + sin((angle - 2.45f).toDouble()).toFloat() * arrowSize
                    )
                    tmpPath.close()
                    canvas.drawPath(tmpPath, arrowPaint)
                }
            }
        }

        canvas.restore()

        // 5. スクリーン座標系での多段階LOD自然地名（海・湾・地方・山脈・河川・湖・砂漠・樹海）描画
        for (sl in spec.seaLabels) {
            if (zoomScale < sl.minZoom) continue
            val sx = worldToScreenX(sl.x)
            val sy = worldToScreenY(sl.y)
            if (sx < -dp(80f) || sx > w + dp(80f) || sy < -dp(30f) || sy > h + dp(30f)) continue
            seaLabelPaint.textSize = dp(sl.sizeSp)
            canvas.drawText(sl.text, sx, sy, seaLabelPaint)
        }

        // 地方名（超拡大 > 4.5x では地域詳細が見やすいよう淡くフェード）
        val macroAlpha = when {
            zoomScale > 5.0f -> 45
            zoomScale > 3.5f -> 85
            else -> 140
        }
        macroLabelPaint.color = Color.argb(macroAlpha, 241, 245, 249)
        macroLabelPaint.textSize = dp(11f)
        for (ml in spec.macroLabels) {
            if (zoomScale < ml.minZoom) continue
            val sx = worldToScreenX(ml.x)
            val sy = worldToScreenY(ml.y)
            if (sx < -dp(90f) || sx > w + dp(90f) || sy < -dp(30f) || sy > h + dp(30f)) continue
            canvas.drawText(ml.text, sx, sy, macroLabelPaint)
        }

        if (displayPrefs.showMacroBordersAndGeoNames) {
            // 山脈名（LOD連動）
            terrainLabelPaint.color = Color.argb(175, 226, 232, 240)
            terrainLabelPaint.textSize = dp(8.8f)
            for (mt in spec.mountainChains) {
                if (mt.name.isBlank() || zoomScale < mt.minZoom) continue
                val sx = worldToScreenX(mt.labelX)
                val sy = worldToScreenY(mt.labelY)
                if (sx in -dp(60f)..(w + dp(60f)) && sy in -dp(20f)..(h + dp(20f))) {
                    canvas.drawText("▲${mt.name}", sx, sy, terrainLabelPaint)
                }
            }
            // 河川・湖沼名
            terrainLabelPaint.color = Color.argb(175, 125, 211, 252)
            terrainLabelPaint.textSize = dp(8.4f)
            for (rv in spec.rivers) {
                if (rv.name.isBlank() || zoomScale < rv.minZoom) continue
                val sx = worldToScreenX(rv.labelX)
                val sy = worldToScreenY(rv.labelY)
                if (sx in -dp(60f)..(w + dp(60f)) && sy in -dp(20f)..(h + dp(20f))) {
                    canvas.drawText(rv.name, sx, sy, terrainLabelPaint)
                }
            }
            for (lk in spec.lakes) {
                if (lk.name.isBlank() || zoomScale < lk.minZoom) continue
                val sx = worldToScreenX(lk.labelX)
                val sy = worldToScreenY(lk.labelY)
                if (sx in -dp(60f)..(w + dp(60f)) && sy in -dp(20f)..(h + dp(20f))) {
                    canvas.drawText(lk.name, sx, sy, terrainLabelPaint)
                }
            }
            // 砂漠・樹海・凍土・魔神領ラベル
            for (bm in spec.biomes) {
                if (bm.name.isBlank() || zoomScale < bm.minZoom) continue
                val sx = worldToScreenX(bm.x)
                val sy = worldToScreenY(bm.y)
                if (sx !in -dp(60f)..(w + dp(60f)) || sy !in -dp(20f)..(h + dp(20f))) continue
                terrainLabelPaint.color = when (bm.kind) {
                    "desert" -> Color.argb(170, 253, 230, 138)
                    "forest" -> Color.argb(170, 167, 243, 208)
                    "abyss" -> Color.argb(180, 240, 171, 252)
                    else -> Color.argb(165, 203, 213, 225)
                }
                canvas.drawText(bm.name, sx, sy, terrainLabelPaint)
            }
            // DataPack 追加ラベル
            for (ov in spec.customOverlays) {
                if (ov.name.isBlank() || zoomScale < ov.minZoom) continue
                val sx = worldToScreenX(ov.labelX)
                val sy = worldToScreenY(ov.labelY)
                if (sx in -dp(60f)..(w + dp(60f)) && sy in -dp(20f)..(h + dp(20f))) {
                    terrainLabelPaint.color = try { Color.parseColor(ov.colorHex) } catch (_: Exception) { Color.WHITE }
                    canvas.drawText(ov.name, sx, sy, terrainLabelPaint)
                }
            }
        }

        // 6. 拠点ピン＆スマートLODラベル描画
        val routeNodeSet = highlightedRouteNodeIds.toSet()
        val visibleRegions = regions.filter { r ->
            if (!r.unlocked) return@filter false
            val sx = worldToScreenX(r.mapX.toFloat())
            val sy = worldToScreenY(r.mapY.toFloat())
            sx >= -dp(75f) && sx <= w + dp(75f) && sy >= -dp(45f) && sy <= h + dp(45f)
        }

        for (r in visibleRegions) {
            val sx = worldToScreenX(r.mapX.toFloat())
            val sy = worldToScreenY(r.mapY.toFloat())
            val isCurrent = r.id == currentPartyRegionId
            val isSelected = r.id == selectedRegionId
            val isWaypoint = !isCurrent && !isSelected && r.id in routeNodeSet
            val isDimmed = highlightedMacroId.isNotBlank() &&
                r.macroRegionId != highlightedMacroId &&
                !isCurrent && !isSelected && !isWaypoint
            val alpha = if (isDimmed) 95 else 255

            if (r.id in activeAbyssRegionIds || r.regionType in setOf("abyss", "labyrinth")) {
                nodeFillPaint.color = Color.argb(if (isDimmed) 45 else 105, 192, 38, 211)
                canvas.drawCircle(sx, sy, dp(13.5f), nodeFillPaint)
            }

            if (isWaypoint) {
                nodeFillPaint.color = Color.argb(75, 56, 189, 248)
                canvas.drawCircle(sx, sy, dp(12.5f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#38BDF8")
                nodeStrokePaint.strokeWidth = dp(2.0f)
                canvas.drawCircle(sx, sy, dp(9.5f), nodeStrokePaint)
            }

            if (isCurrent) {
                nodeFillPaint.color = Color.argb(75, 74, 222, 128)
                canvas.drawCircle(sx, sy, dp(17.5f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#4ADE80")
                nodeStrokePaint.strokeWidth = dp(2.2f)
                canvas.drawCircle(sx, sy, dp(12.0f), nodeStrokePaint)
            }

            if (isSelected) {
                nodeFillPaint.color = Color.argb(55, 251, 191, 36)
                canvas.drawCircle(sx, sy, dp(16.0f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#FBBF24")
                nodeStrokePaint.strokeWidth = dp(2.4f)
                canvas.drawCircle(sx, sy, dp(13.8f), nodeStrokePaint)
                val tIn = dp(11.5f)
                val tOut = dp(16.5f)
                canvas.drawLine(sx - tOut, sy, sx - tIn, sy, nodeStrokePaint)
                canvas.drawLine(sx + tIn, sy, sx + tOut, sy, nodeStrokePaint)
                canvas.drawLine(sx, sy - tOut, sx, sy - tIn, nodeStrokePaint)
                canvas.drawLine(sx, sy + tIn, sx, sy + tOut, nodeStrokePaint)
            }

            val baseRadius = when {
                isCurrent || isSelected -> dp(7.0f)
                r.regionType == "capital" -> dp(6.6f)
                r.regionType in setOf("abyss", "labyrinth") -> dp(6.3f)
                r.regionType in setOf("city", "fort", "floating") -> dp(5.5f)
                else -> dp(4.7f)
            }

            canvas.drawCircle(sx, sy + dp(1.5f), baseRadius + dp(1.1f), nodeShadowPaint)

            val fillCol = when {
                isCurrent -> Color.parseColor("#22C55E")
                r.regionType == "capital" -> Color.parseColor("#FBBF24")
                r.regionType in setOf("abyss", "labyrinth") -> Color.parseColor("#E879F9")
                r.regionType == "fort" -> Color.parseColor("#93C5FD")
                r.regionType == "floating" -> Color.parseColor("#38BDF8")
                r.regionType in setOf("ruin", "wilderness", "dungeon") -> Color.parseColor("#F87171")
                r.regionType == "arena" -> Color.parseColor("#FB923C")
                else -> Color.parseColor("#E2E8F0")
            }
            nodeFillPaint.color = Color.argb(alpha, Color.red(fillCol), Color.green(fillCol), Color.blue(fillCol))
            canvas.drawCircle(sx, sy, baseRadius, nodeFillPaint)

            nodeStrokePaint.color = if (isCurrent || isSelected) Color.WHITE else Color.argb(alpha, 15, 23, 42)
            nodeStrokePaint.strokeWidth = if (isCurrent || isSelected) dp(1.8f) else dp(1.4f)
            canvas.drawCircle(sx, sy, baseRadius, nodeStrokePaint)
        }

        // 7. 優先度順ラベルピル（密度設定 ＆ 高倍率推奨Lvサブ表示対応）
        placedLabelRects.clear()
        val labelCandidates = visibleRegions.sortedBy { r ->
            when {
                r.id == currentPartyRegionId -> 0
                r.id == selectedRegionId -> 1
                r.id in routeNodeSet -> 2
                r.id in activeAbyssRegionIds -> 3
                r.regionType == "capital" -> 4
                highlightedMacroId.isNotBlank() && r.macroRegionId == highlightedMacroId -> 5
                r.regionType in setOf("city", "abyss", "floating") -> 6
                else -> 7
            }
        }

        for (r in labelCandidates) {
            val isCurrent = r.id == currentPartyRegionId
            val isSelected = r.id == selectedRegionId
            val isWaypoint = !isCurrent && !isSelected && r.id in routeNodeSet
            val alwaysForceLabel = isCurrent || isSelected

            val eligibleByMode = when (displayPrefs.labelDensityMode) {
                2 -> alwaysForceLabel || isWaypoint // ピンのみシンプルモード
                1 -> true                           // 全拠点表示モード
                else -> alwaysForceLabel || isWaypoint ||
                    zoomScale >= 1.45f ||
                    r.regionType in setOf("capital", "abyss") ||
                    (highlightedMacroId.isNotBlank() && r.macroRegionId == highlightedMacroId)
            }
            if (!eligibleByMode) continue

            val sx = worldToScreenX(r.mapX.toFloat())
            val sy = worldToScreenY(r.mapY.toFloat())
            val isDimmed = highlightedMacroId.isNotBlank() &&
                r.macroRegionId != highlightedMacroId &&
                !isCurrent && !isSelected && !isWaypoint
            val alpha = if (isDimmed) 105 else 255

            val shortName = r.name.substringBefore("（")
            val prefix = when {
                isCurrent -> "📍"
                isSelected -> "🎯"
                isWaypoint -> "🔄"
                r.regionType == "capital" -> "★"
                r.regionType == "abyss" -> "🕳"
                else -> ""
            }
            val lvSuffix = if (zoomScale >= 3.2f) " · Lv${r.recommendedLv}" else ""
            val txt = "$prefix$shortName$lvSuffix"

            labelTextPaint.textSize = when {
                isCurrent || isSelected -> dp(10.6f)
                isWaypoint -> dp(9.8f)
                else -> dp(9.2f)
            }
            val tw = labelTextPaint.measureText(txt)
            val padH = dp(5.5f)
            val boxH = dp(15.5f)
            val pinOffset = if (isCurrent || isSelected) dp(13f) else dp(8.5f)

            val topCand = RectF(sx - tw * 0.5f - padH, sy - pinOffset - boxH, sx + tw * 0.5f + padH, sy - pinOffset)
            val bottomCand = RectF(sx - tw * 0.5f - padH, sy + pinOffset, sx + tw * 0.5f + padH, sy + pinOffset + boxH)

            val chosenRect = when {
                placedLabelRects.none { RectF.intersects(it, topCand) } -> topCand
                placedLabelRects.none { RectF.intersects(it, bottomCand) } -> bottomCand
                alwaysForceLabel || displayPrefs.labelDensityMode == 1 -> topCand
                else -> null
            } ?: continue

            placedLabelRects.add(RectF(chosenRect))

            labelBgPaint.color = when {
                isCurrent -> Color.argb(235, 6, 78, 59)
                isSelected -> Color.argb(235, 69, 26, 3)
                isWaypoint -> Color.argb(225, 12, 74, 110)
                else -> Color.argb(if (isDimmed) 120 else 212, 11, 17, 32)
            }
            canvas.drawRoundRect(chosenRect, dp(5.5f), dp(5.5f), labelBgPaint)

            labelStrokePaint.color = when {
                isCurrent -> Color.parseColor("#34D399")
                isSelected -> Color.parseColor("#FBBF24")
                isWaypoint -> Color.parseColor("#38BDF8")
                else -> Color.argb(if (isDimmed) 60 else 135, 71, 85, 105)
            }
            canvas.drawRoundRect(chosenRect, dp(5.5f), dp(5.5f), labelStrokePaint)

            labelTextPaint.color = when {
                isCurrent -> Color.parseColor("#A7F3D0")
                isSelected -> Color.parseColor("#FDE68A")
                isWaypoint -> Color.parseColor("#BAE6FD")
                else -> Color.argb(alpha, 248, 250, 252)
            }
            val textBaseline = chosenRect.centerY() - (labelTextPaint.descent() + labelTextPaint.ascent()) * 0.5f
            canvas.drawText(txt, chosenRect.centerX(), textBaseline, labelTextPaint)
        }

        // 8. 左下：コンパスローズ ＆ 動的縮尺スケールバー（km）
        drawCompassAndScaleBar(canvas, w, h)
    }

    private fun drawCompassAndScaleBar(canvas: Canvas, viewW: Float, viewH: Float) {
        val cx = dp(21f)
        val cy = viewH - dp(21f)
        val r = dp(11.5f)
        hudOverlayPaint.color = Color.argb(185, 11, 17, 32)
        canvas.drawCircle(cx, cy, r + dp(3f), hudOverlayPaint)
        nodeStrokePaint.color = Color.argb(145, 148, 163, 184)
        nodeStrokePaint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, r + dp(3f), nodeStrokePaint)

        tmpPath.reset()
        tmpPath.moveTo(cx, cy - r + dp(2f))
        tmpPath.lineTo(cx - dp(3.3f), cy + dp(1f))
        tmpPath.lineTo(cx + dp(3.3f), cy + dp(1f))
        tmpPath.close()
        hudOverlayPaint.color = Color.parseColor("#FBBF24")
        canvas.drawPath(tmpPath, hudOverlayPaint)

        tmpPath.reset()
        tmpPath.moveTo(cx, cy + r - dp(2f))
        tmpPath.lineTo(cx - dp(3.3f), cy + dp(1f))
        tmpPath.lineTo(cx + dp(3.3f), cy + dp(1f))
        tmpPath.close()
        hudOverlayPaint.color = Color.parseColor("#64748B")
        canvas.drawPath(tmpPath, hudOverlayPaint)

        labelTextPaint.textSize = dp(7.2f)
        labelTextPaint.color = Color.parseColor("#FDE68A")
        canvas.drawText("N", cx, cy - r - dp(4.2f), labelTextPaint)

        // 動的縮尺バー（画面幅約58dp前後に収まるキリの良いkm数を選択）
        val pxPerKm = (viewW * zoomScale) / WORLD_SPAN_KM
        if (pxPerKm > 0.01f) {
            val targetPx = dp(58f)
            val rawKm = targetPx / pxPerKm
            val niceKm = when {
                rawKm >= 750f -> 1000
                rawKm >= 350f -> 500
                rawKm >= 160f -> 200
                rawKm >= 75f -> 100
                rawKm >= 35f -> 50
                else -> 25
            }
            val barPx = niceKm * pxPerKm
            val bx0 = cx + r + dp(10f)
            val bx1 = bx0 + barPx
            val by = viewH - dp(13f)

            tmpRect.set(bx0 - dp(5f), by - dp(14f), bx1 + dp(5f), by + dp(4f))
            hudOverlayPaint.color = Color.argb(175, 11, 17, 32)
            canvas.drawRoundRect(tmpRect, dp(4f), dp(4f), hudOverlayPaint)

            nodeStrokePaint.color = Color.parseColor("#CBD5E1")
            nodeStrokePaint.strokeWidth = dp(1.3f)
            canvas.drawLine(bx0, by, bx1, by, nodeStrokePaint)
            canvas.drawLine(bx0, by - dp(3.5f), bx0, by, nodeStrokePaint)
            canvas.drawLine(bx1, by - dp(3.5f), bx1, by, nodeStrokePaint)

            labelTextPaint.textSize = dp(8.0f)
            labelTextPaint.color = Color.parseColor("#E2E8F0")
            canvas.drawText("${niceKm} km", (bx0 + bx1) * 0.5f, by - dp(3.5f), labelTextPaint)
        }
    }
}
