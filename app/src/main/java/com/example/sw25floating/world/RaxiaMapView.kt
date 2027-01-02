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
 * ラクシア世界 3階層連携インタラクティブ地図キャンバス (v29)
 * - Tier 1 (`activeRegionalAtlas == null`): 2560×2560 アルフレイム＆ケルディオン大陸全図（BitmapRegionDecoder部分ストリーム＋ベクターハイブリッド）
 * - Tier 2 (`activeRegionalAtlas != null`): ブルライト・ドーデン・オーレルム・コルガナ・東方広域の専用高解像度「地方詳細図」（広々とした専用座標投影・域外方面ゲートウェイ矢印付き）
 * - 選択済み都市ピンの再タップ等で Tier 3（街区詳細図 `TownLocalMapView`）へシームレスにドリルダウン連携
 */
class RaxiaMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val MIN_ZOOM = 1.0f
        const val MAX_ZOOM = 8.0f
        private const val WORLD_SPAN_KM = 3200f
        private const val REGIONAL_SPAN_KM = 850f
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

    var activeRegionalAtlas: AlframeHighResAtlasEngine.RegionalAtlasSpec? = null
        private set

    var displayPrefs: AlframeHighResAtlasEngine.MapDisplayPrefs =
        AlframeHighResAtlasEngine.MapDisplayPrefs()
        set(value) {
            field = value
            invalidate()
        }

    var onRegionSelected: ((WorldRegion) -> Unit)? = null
    /** 選択中の拠点をもう一度タップした際に「🏰 街区詳細図」へスムーズにドリルダウンするコールバック */
    var onDrillDownToCityMap: ((WorldRegion) -> Unit)? = null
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
    private val gatewayHitTargets = ArrayList<Pair<RectF, WorldRegion>>()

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
        color = Color.argb(155, 234, 215, 173)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val seaRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val airRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 192, 132, 252)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val gatewayStubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(165, 148, 163, 184)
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
        color = Color.argb(155, 125, 211, 252)
        textSize = dp(9.5f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
        setShadowLayer(dp(2.2f), 0f, dp(1f), Color.argb(190, 2, 6, 23))
    }
    private val terrainLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(8.8f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
        setShadowLayer(dp(2.4f), 0f, dp(1f), Color.argb(220, 2, 6, 23))
    }
    private val nodeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 2, 6, 23)
        style = Paint.Style.FILL
    }
    private val nodeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val nodeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(222, 11, 17, 32)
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

    private fun maxAllowedZoom(): Float = if (activeRegionalAtlas != null) 4.8f else MAX_ZOOM

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val prev = zoomScale
                val next = (zoomScale * detector.scaleFactor).coerceIn(MIN_ZOOM, maxAllowedZoom())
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
                val hit = findNearestNodeAtScreen(e.x, e.y)
                if (hit != null && onDrillDownToCityMap != null) {
                    selectedRegionId = hit.id
                    onRegionSelected?.invoke(hit)
                    onDrillDownToCityMap?.invoke(hit)
                    invalidate()
                    return true
                }
                val prev = zoomScale
                val next = if (activeRegionalAtlas != null) {
                    if (zoomScale < 1.8f) 2.3f else 1.0f
                } else {
                    when {
                        zoomScale < 2.1f -> 2.7f
                        zoomScale < 4.2f -> 5.0f
                        else -> 1.35f
                    }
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
                    val wasAlreadySelected = (hit.id == selectedRegionId)
                    selectedRegionId = hit.id
                    onRegionSelected?.invoke(hit)
                    if (wasAlreadySelected) {
                        onDrillDownToCityMap?.invoke(hit)
                    }
                    invalidate()
                    return true
                }
                val gwHit = gatewayHitTargets.firstOrNull { it.first.contains(e.x, e.y) }
                if (gwHit != null) {
                    selectedRegionId = gwHit.second.id
                    onRegionSelected?.invoke(gwHit.second)
                    invalidate()
                    return true
                }
                return false
            }
        }
    )

    fun setRegionalAtlasMode(atlas: AlframeHighResAtlasEngine.RegionalAtlasSpec?, resetCamera: Boolean = true) {
        val changed = activeRegionalAtlas?.atlasId != atlas?.atlasId
        activeRegionalAtlas = atlas
        if (resetCamera || changed) {
            zoomScale = if (atlas != null) 1.0f else 1.35f
            panX = 0f
            panY = 0f
            clampPan()
            onZoomChanged?.invoke(zoomScale)
        }
        if (atlas == null) {
            scheduleHighResViewportDecode()
        }
        invalidate()
    }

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
            if (activeRegionalAtlas != null) {
                zoomScale = 1.0f
                panX = 0f
                panY = 0f
            } else if (highlightedRouteNodeIds.size >= 2) {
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
        val next = (zoomScale * factor).coerceIn(MIN_ZOOM, maxAllowedZoom())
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

    private fun resolveActiveCoord(region: WorldRegion): Pair<Float, Float>? {
        val regAtlas = activeRegionalAtlas
        return if (regAtlas == null) {
            region.mapX.toFloat() to region.mapY.toFloat()
        } else {
            regAtlas.nodePositions[region.id]?.let { it.first.toFloat() to it.second.toFloat() }
        }
    }

    fun focusOnRegionId(regionId: String, targetZoom: Float = 2.0f) {
        val reg = regions.firstOrNull { it.id == regionId } ?: return
        if (width <= 0 || height <= 0) return
        val (nx, ny) = resolveActiveCoord(reg) ?: return
        val effectiveZoom = if (activeRegionalAtlas != null && targetZoom <= 2.0f) 1.0f else targetZoom
        zoomScale = effectiveZoom.coerceIn(MIN_ZOOM, maxAllowedZoom())
        val wx = (nx / 1000f) * width
        val wy = (ny / 1000f) * height
        panX = (width * 0.5f) - wx * zoomScale
        panY = (height * 0.5f) - wy * zoomScale
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        scheduleHighResViewportDecode()
        invalidate()
    }

    fun focusOnMacroBounds(macro: WorldMacroRegion) {
        if (width <= 0 || height <= 0) return
        if (activeRegionalAtlas != null) {
            resetOverview()
            return
        }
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
        if (activeRegionalAtlas != null) {
            // 地方詳細図モードでは全域（1.0x）でその地方の全拠点が見渡せるため全域フィットを基本とする
            resetOverview()
            return
        }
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
        if (activeRegionalAtlas != null) return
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
            val (nxNorm, nyNorm) = resolveActiveCoord(r) ?: continue
            val nx = worldToScreenX(nxNorm)
            val ny = worldToScreenY(nyNorm)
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

        gatewayHitTargets.clear()
        val regAtlas = activeRegionalAtlas
        if (regAtlas != null) {
            drawRegionalDetailAtlas(canvas, w, h, regAtlas)
            return
        }

        val spec = AlframeHighResAtlasEngine.getMergedSpec(context)
        ensureVectorPathsBuilt(spec, w, h)

        canvas.drawRect(0f, 0f, w, h, seaPaint)

        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoomScale, zoomScale)

        val invScale = (1f / zoomScale).coerceIn(0.16f, 1.0f)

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

        drawGraticuleGrid(canvas, w, h, invScale)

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

        for ((rvW, rPath) in riverPaths) {
            riverPaint.strokeWidth = dp(rvW * 0.95f) * invScale
            riverPaint.alpha = if (drewReliefBitmap) 170 else 210
            canvas.drawPath(rPath, riverPaint)
        }
        lakeStrokePaint.strokeWidth = dp(0.95f) * invScale
        for (lp in lakePaths) {
            canvas.drawPath(lp, lakeStrokePaint)
        }
        landStrokePaint.strokeWidth = dp(if (drewReliefBitmap) 1.05f else 1.45f) * invScale
        landStrokePaint.alpha = if (drewReliefBitmap) 150 else 220
        for ((_, path) in landPaths) {
            canvas.drawPath(path, landStrokePaint)
        }

        if (displayPrefs.showMacroBordersAndGeoNames) {
            macroBorderPaint.strokeWidth = dp(1.0f) * invScale
            macroBorderPaint.pathEffect = DashPathEffect(floatArrayOf(dp(4.5f) * invScale, dp(3.5f) * invScale), 0f)
            for (bp in borderPaths) {
                canvas.drawPath(bp, macroBorderPaint)
            }
        }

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

        if (!wallPath.isEmpty) {
            wallGlowPaint.strokeWidth = dp(5.2f) * invScale
            wallPaint.strokeWidth = dp(2.5f) * invScale
            canvas.drawPath(wallPath, wallGlowPaint)
            canvas.drawPath(wallPath, wallPaint)
        }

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

        val regMap = regions.associateBy { it.id }
        drawRoutesAndActiveHighlight(canvas, w, h, invScale, regMap, externalGatewaysOut = null)

        canvas.restore()

        // 大陸地名LOD描画
        for (sl in spec.seaLabels) {
            if (zoomScale < sl.minZoom) continue
            val sx = worldToScreenX(sl.x)
            val sy = worldToScreenY(sl.y)
            if (sx in -dp(80f)..(w + dp(80f)) && sy in -dp(30f)..(h + dp(30f))) {
                seaLabelPaint.textSize = dp(sl.sizeSp)
                canvas.drawText(sl.text, sx, sy, seaLabelPaint)
            }
        }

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
            if (sx in -dp(90f)..(w + dp(90f)) && sy in -dp(30f)..(h + dp(30f))) {
                canvas.drawText(ml.text, sx, sy, macroLabelPaint)
            }
        }

        if (displayPrefs.showMacroBordersAndGeoNames) {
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

        drawPinsAndSmartLabels(canvas, w, h, forceShowAllInRegional = false, externalGateways = emptyList())
        drawCompassAndScaleBar(canvas, w, h, spanKm = WORLD_SPAN_KM)
    }

    // =========================================================================
    // Tier 2: 地方詳細図モード描画（ブルライト・ドーデン・オーレルム・コルガナ・東方広域）
    // =========================================================================
    private data class ExternalGatewayPin(
        val normEndX: Float,
        val normEndY: Float,
        val targetRegion: WorldRegion,
        val modeIcon: String
    )

    private fun drawRegionalDetailAtlas(
        canvas: Canvas,
        w: Float,
        h: Float,
        regAtlas: AlframeHighResAtlasEngine.RegionalAtlasSpec
    ) {
        canvas.drawRect(0f, 0f, w, h, seaPaint)

        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoomScale, zoomScale)

        val invScale = (1f / zoomScale).coerceIn(0.22f, 1.0f)
        val regBmp = if (displayPrefs.showHighResRelief) {
            AlframeHighResAtlasEngine.getRegionalBitmap(context, regAtlas.assetPath)
        } else null
        if (regBmp != null && !regBmp.isRecycled) {
            tmpRect.set(0f, 0f, w, h)
            canvas.drawBitmap(regBmp, null, tmpRect, bitmapPaint)
        }

        drawGraticuleGrid(canvas, w, h, invScale)

        val regMap = regions.associateBy { it.id }
        val gateways = ArrayList<ExternalGatewayPin>()
        drawRoutesAndActiveHighlight(canvas, w, h, invScale, regMap, externalGatewaysOut = gateways)

        canvas.restore()

        // 地方詳細図の海名・地形名描画
        seaLabelPaint.textSize = dp(9.6f)
        for ((txt, pos) in regAtlas.seaLabels) {
            val sx = worldToScreenX(pos.first)
            val sy = worldToScreenY(pos.second)
            if (sx in -dp(80f)..(w + dp(80f)) && sy in -dp(25f)..(h + dp(25f))) {
                canvas.drawText(txt, sx, sy, seaLabelPaint)
            }
        }

        if (displayPrefs.showMacroBordersAndGeoNames) {
            terrainLabelPaint.textSize = dp(8.8f)
            for (tl in regAtlas.terrainLabels) {
                val sx = worldToScreenX(tl.x)
                val sy = worldToScreenY(tl.y)
                if (sx !in -dp(80f)..(w + dp(80f)) || sy !in -dp(25f)..(h + dp(25f))) continue
                terrainLabelPaint.color = when (tl.kind) {
                    "desert" -> Color.argb(195, 253, 230, 138)
                    "forest", "flower" -> Color.argb(195, 167, 243, 208)
                    "river", "lake" -> Color.argb(195, 125, 211, 252)
                    "abyss" -> Color.argb(205, 240, 171, 252)
                    "trench" -> Color.argb(215, 254, 202, 202)
                    else -> Color.argb(195, 226, 232, 240)
                }
                canvas.drawText(tl.text, sx, sy, terrainLabelPaint)
            }
        }

        drawPinsAndSmartLabels(canvas, w, h, forceShowAllInRegional = true, externalGateways = gateways)
        drawCompassAndScaleBar(canvas, w, h, spanKm = REGIONAL_SPAN_KM)
    }

    private fun drawGraticuleGrid(canvas: Canvas, w: Float, h: Float, invScale: Float) {
        if (zoomScale >= 2.2f) {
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
    }

    private fun drawRoutesAndActiveHighlight(
        canvas: Canvas,
        w: Float,
        h: Float,
        invScale: Float,
        regMap: Map<String, WorldRegion>,
        externalGatewaysOut: MutableList<ExternalGatewayPin>?
    ) {
        val hasActiveRouteHighlight = highlightedRouteNodeIds.size >= 2
        if (displayPrefs.routeDisplayMode != 2) {
            val routeDimFactor = if (hasActiveRouteHighlight) 0.52f else 0.94f
            val drawnPairs = HashSet<String>()
            val drawnExternalTargets = HashSet<String>()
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
            gatewayStubPaint.pathEffect = DashPathEffect(floatArrayOf(dp(3.5f) * invScale, dp(3.5f) * invScale), 0f)

            for (rt in sortedRoutes) {
                val categoryBucket = when (rt.transportMode) {
                    "train", "train_first" -> "rail"
                    "ship", "ferry" -> "sea"
                    "airship", "airship_charter", "teleporter" -> "air"
                    else -> "land"
                }
                if (displayPrefs.routeDisplayMode == 1 && categoryBucket !in setOf("rail", "sea")) continue

                val a = regMap[rt.fromRegionId] ?: continue
                val b = regMap[rt.toRegionId] ?: continue
                val coordA = resolveActiveCoord(a)
                val coordB = resolveActiveCoord(b)

                if (coordA != null && coordB != null) {
                    val pairKey = if (a.id < b.id) "${a.id}_${b.id}_$categoryBucket" else "${b.id}_${a.id}_$categoryBucket"
                    if (!drawnPairs.add(pairKey)) continue

                    val ax = (coordA.first / 1000f) * w
                    val ay = (coordA.second / 1000f) * h
                    val bx = (coordB.first / 1000f) * w
                    val by = (coordB.second / 1000f) * h

                    when (categoryBucket) {
                        "rail" -> {
                            railPaint.alpha = (242 * routeDimFactor).toInt()
                            railPaint.strokeWidth = dp(2.3f) * invScale
                            canvas.drawLine(ax, ay, bx, by, railPaint)
                        }
                        "sea" -> {
                            seaRoutePaint.alpha = (185 * routeDimFactor).toInt()
                            seaRoutePaint.strokeWidth = dp(1.5f) * invScale
                            canvas.drawLine(ax, ay, bx, by, seaRoutePaint)
                        }
                        "air" -> {
                            airRoutePaint.alpha = (155 * routeDimFactor).toInt()
                            airRoutePaint.strokeWidth = dp(1.25f) * invScale
                            tmpPath.reset()
                            tmpPath.moveTo(ax, ay)
                            val mx = (ax + bx) * 0.5f
                            val my = (ay + by) * 0.5f - dp(18f) * invScale
                            tmpPath.quadTo(mx, my, bx, by)
                            canvas.drawPath(tmpPath, airRoutePaint)
                        }
                        else -> {
                            roadPaint.alpha = (155 * routeDimFactor).toInt()
                            roadPaint.strokeWidth = dp(1.35f) * invScale
                            canvas.drawLine(ax, ay, bx, by, roadPaint)
                        }
                    }
                } else if (externalGatewaysOut != null && (coordA != null || coordB != null) && rt.transportMode != "airship_charter") {
                    // 地方詳細図から隣接他地方へ伸びる方面ゲートウェイ線
                    val insideReg = if (coordA != null) a else b
                    val outsideReg = if (coordA != null) b else a
                    val insideCoord = coordA ?: coordB ?: continue
                    if (!drawnExternalTargets.add("${insideReg.id}_${outsideReg.id}")) continue

                    val dx = (outsideReg.mapX - insideReg.mapX).toFloat()
                    val dy = (outsideReg.mapY - insideReg.mapY).toFloat()
                    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                    val stubNormLen = 115f
                    val endNormX = (insideCoord.first + (dx / len) * stubNormLen).coerceIn(38f, 962f)
                    val endNormY = (insideCoord.second + (dy / len) * stubNormLen).coerceIn(48f, 952f)

                    gatewayStubPaint.strokeWidth = dp(1.35f) * invScale
                    canvas.drawLine(
                        (insideCoord.first / 1000f) * w,
                        (insideCoord.second / 1000f) * h,
                        (endNormX / 1000f) * w,
                        (endNormY / 1000f) * h,
                        gatewayStubPaint
                    )
                    if (externalGatewaysOut.none { it.targetRegion.id == outsideReg.id }) {
                        externalGatewaysOut.add(ExternalGatewayPin(endNormX, endNormY, outsideReg, rt.transportIcon()))
                    }
                }
            }
        }

        // アクティブルート発光ライン（地方詳細図では域外ノードも境界方向へ投影して途切れなく表示！）
        if (hasActiveRouteHighlight) {
            val routeRegs = highlightedRouteNodeIds.mapNotNull { regMap[it] }
            if (routeRegs.size >= 2) {
                val projectedPts = ArrayList<Pair<Float, Float>>()
                for (i in routeRegs.indices) {
                    val curReg = routeRegs[i]
                    val c = resolveActiveCoord(curReg)
                    if (c != null) {
                        projectedPts.add(((c.first / 1000f) * w) to ((c.second / 1000f) * h))
                    } else {
                        // 前後に域内ノードがあれば、その方位の境界端へ投影
                        val neighbor = routeRegs.getOrNull(i - 1)?.takeIf { resolveActiveCoord(it) != null }
                            ?: routeRegs.getOrNull(i + 1)?.takeIf { resolveActiveCoord(it) != null }
                        val nc = neighbor?.let { resolveActiveCoord(it) }
                        if (neighbor != null && nc != null) {
                            val dx = (curReg.mapX - neighbor.mapX).toFloat()
                            val dy = (curReg.mapY - neighbor.mapY).toFloat()
                            val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                            val ex = (nc.first + (dx / len) * 140f).coerceIn(24f, 976f)
                            val ey = (nc.second + (dy / len) * 140f).coerceIn(24f, 976f)
                            projectedPts.add(((ex / 1000f) * w) to ((ey / 1000f) * h))
                        }
                    }
                }
                if (projectedPts.size >= 2) {
                    tmpPath.reset()
                    projectedPts.forEachIndexed { idx, (px, py) ->
                        if (idx == 0) tmpPath.moveTo(px, py) else tmpPath.lineTo(px, py)
                    }
                    activeRouteGlowPaint.strokeWidth = dp(8.5f) * invScale
                    activeRouteCorePaint.strokeWidth = dp(3.1f) * invScale
                    activeRouteDashPaint.strokeWidth = dp(1.5f) * invScale
                    activeRouteDashPaint.pathEffect = DashPathEffect(floatArrayOf(dp(4.5f) * invScale, dp(4.5f) * invScale), 0f)
                    canvas.drawPath(tmpPath, activeRouteGlowPaint)
                    canvas.drawPath(tmpPath, activeRouteCorePaint)
                    canvas.drawPath(tmpPath, activeRouteDashPaint)

                    val arrowSize = dp(5.2f) * invScale
                    for (i in 0 until projectedPts.lastIndex) {
                        val (ax, ay) = projectedPts[i]
                        val (bx, by) = projectedPts[i + 1]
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
        }
    }

    private fun drawPinsAndSmartLabels(
        canvas: Canvas,
        w: Float,
        h: Float,
        forceShowAllInRegional: Boolean,
        externalGateways: List<ExternalGatewayPin>
    ) {
        val routeNodeSet = highlightedRouteNodeIds.toSet()
        val visibleRegions = ArrayList<Pair<WorldRegion, Pair<Float, Float>>>()
        for (r in regions) {
            if (!r.unlocked) continue
            val coord = resolveActiveCoord(r) ?: continue
            val sx = worldToScreenX(coord.first)
            val sy = worldToScreenY(coord.second)
            if (sx >= -dp(75f) && sx <= w + dp(75f) && sy >= -dp(45f) && sy <= h + dp(45f)) {
                visibleRegions.add(r to (sx to sy))
            }
        }

        for ((r, screenPt) in visibleRegions) {
            val (sx, sy) = screenPt
            val isCurrent = r.id == currentPartyRegionId
            val isSelected = r.id == selectedRegionId
            val isWaypoint = !isCurrent && !isSelected && r.id in routeNodeSet
            val isDimmed = activeRegionalAtlas == null &&
                highlightedMacroId.isNotBlank() &&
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
                isCurrent || isSelected -> dp(7.4f)
                forceShowAllInRegional && r.regionType == "capital" -> dp(7.0f)
                r.regionType == "capital" -> dp(6.6f)
                r.regionType in setOf("abyss", "labyrinth") -> dp(6.3f)
                r.regionType in setOf("city", "fort", "floating") -> dp(5.7f)
                else -> dp(4.9f)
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

        placedLabelRects.clear()
        val labelCandidates = visibleRegions.sortedBy { (r, _) ->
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

        for ((r, screenPt) in labelCandidates) {
            val (sx, sy) = screenPt
            val isCurrent = r.id == currentPartyRegionId
            val isSelected = r.id == selectedRegionId
            val isWaypoint = !isCurrent && !isSelected && r.id in routeNodeSet
            val alwaysForceLabel = isCurrent || isSelected

            val eligibleByMode = when (displayPrefs.labelDensityMode) {
                2 -> alwaysForceLabel || isWaypoint
                1 -> true
                else -> forceShowAllInRegional || alwaysForceLabel || isWaypoint ||
                    zoomScale >= 1.45f ||
                    r.regionType in setOf("capital", "abyss") ||
                    (highlightedMacroId.isNotBlank() && r.macroRegionId == highlightedMacroId)
            }
            if (!eligibleByMode) continue

            val isDimmed = activeRegionalAtlas == null &&
                highlightedMacroId.isNotBlank() &&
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
            val showLv = (forceShowAllInRegional && zoomScale >= 1.45f) || zoomScale >= 3.2f
            val lvSuffix = if (showLv) " · Lv${r.recommendedLv}" else ""
            val txt = "$prefix$shortName$lvSuffix"

            labelTextPaint.textSize = when {
                isCurrent || isSelected -> dp(10.6f)
                forceShowAllInRegional -> dp(9.7f)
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
                else -> Color.argb(if (isDimmed) 120 else 216, 11, 17, 32)
            }
            canvas.drawRoundRect(chosenRect, dp(5.5f), dp(5.5f), labelBgPaint)

            labelStrokePaint.color = when {
                isCurrent -> Color.parseColor("#34D399")
                isSelected -> Color.parseColor("#FBBF24")
                isWaypoint -> Color.parseColor("#38BDF8")
                else -> Color.argb(if (isDimmed) 60 else 145, 71, 85, 105)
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

        // 地方詳細図での隣接地方ゲートウェイピル描画（タップでその域外都市へジャンプ選択可能！）
        for (gw in externalGateways) {
            val sx = worldToScreenX(gw.normEndX)
            val sy = worldToScreenY(gw.normEndY)
            if (sx !in dp(10f)..(w - dp(10f)) || sy !in dp(18f)..(h - dp(18f))) continue
            val shortTarget = gw.targetRegion.name.substringBefore("（")
            val txt = "${gw.modeIcon} ➔ ${shortTarget}方面"
            labelTextPaint.textSize = dp(8.5f)
            val tw = labelTextPaint.measureText(txt)
            val rect = RectF(sx - tw * 0.5f - dp(5f), sy - dp(7.5f), sx + tw * 0.5f + dp(5f), sy + dp(7.5f))
            if (placedLabelRects.any { RectF.intersects(it, rect) }) continue
            placedLabelRects.add(rect)
            gatewayHitTargets.add(rect to gw.targetRegion)

            labelBgPaint.color = Color.argb(215, 15, 23, 42)
            canvas.drawRoundRect(rect, dp(99f), dp(99f), labelBgPaint)
            labelStrokePaint.color = Color.parseColor("#38BDF8")
            canvas.drawRoundRect(rect, dp(99f), dp(99f), labelStrokePaint)
            labelTextPaint.color = Color.parseColor("#93C5FD")
            val ty = rect.centerY() - (labelTextPaint.descent() + labelTextPaint.ascent()) * 0.5f
            canvas.drawText(txt, rect.centerX(), ty, labelTextPaint)
        }
    }

    private fun drawCompassAndScaleBar(canvas: Canvas, viewW: Float, viewH: Float, spanKm: Float) {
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

        val pxPerKm = (viewW * zoomScale) / spanKm
        if (pxPerKm > 0.01f) {
            val targetPx = dp(58f)
            val rawKm = targetPx / pxPerKm
            val niceKm = when {
                rawKm >= 750f -> 1000
                rawKm >= 350f -> 500
                rawKm >= 160f -> 200
                rawKm >= 75f -> 100
                rawKm >= 35f -> 50
                rawKm >= 16f -> 20
                else -> 10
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
