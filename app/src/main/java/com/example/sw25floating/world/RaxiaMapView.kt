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
 * ラクシア世界・アルフレイム大陸＆ケルディオン大陸 現代的インタラクティブ地図キャンバス (v27)
 * - ピンチズーム（1.0x〜4.5x）・ドラッグ移動・ダブルタップ拡大・＋/－ボタンズーム・ルート全体フィット表示
 * - 沿岸浅海グロー・山脈レリーフ・主要河川・バイオーム陰影・方位磁針（コンパスローズ）
 * - 現在地 ➔ 選択目的地のアクティブ移動ルート発光ハイライト（方向シェブロン＆乗継中継リング付き）
 * - 優先度順スマートラベル衝突回避（縮小時は重なりを自動抑制し、拡大に応じて全拠点を鮮明表示）
 */
class RaxiaMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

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

    /** 現在地から選択中の目的地までの最短・推奨ルート上の地域ID列（2要素以上で発光ルートを描画） */
    var highlightedRouteNodeIds: List<String> = emptyList()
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

    private val seaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(22, 125, 211, 252)
        style = Paint.Style.STROKE
        strokeWidth = dp(0.75f)
    }
    private val gridMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(38, 125, 211, 252)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.0f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val coastalGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(6.5f)
    }
    private val coastalInnerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(65, 125, 211, 252)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2.8f)
    }
    private val landFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D2E27")
        style = Paint.Style.FILL
    }
    private val landStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7CA186")
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(1.5f)
    }
    private val desertPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(125, 202, 158, 86)
        style = Paint.Style.FILL
    }
    private val forestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(135, 21, 94, 56)
        style = Paint.Style.FILL
    }
    private val highlandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 100, 116, 139)
        style = Paint.Style.FILL
    }
    private val snowNorthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(130, 186, 204, 224)
        style = Paint.Style.FILL
    }
    private val abyssMiasmaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(160, 107, 33, 168)
        style = Paint.Style.FILL
    }
    private val lakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F2D4A")
        style = Paint.Style.FILL
    }
    private val riverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(1.3f)
    }
    private val mountainRidgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 148, 163, 184)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(1.2f)
    }
    private val macroHighlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(26, 56, 189, 248)
        style = Paint.Style.FILL
    }
    private val macroHighlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.3f)
        pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(3f)), 0f)
    }
    private val wallGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 248, 113, 113)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(5.5f)
    }
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F1F5F9")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2.8f)
    }
    private val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(128, 226, 206, 165)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val seaRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(155, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val airRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(135, 192, 132, 252)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val activeRouteGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(95, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(8.5f)
    }
    private val activeRouteCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(3.0f)
    }
    private val activeRouteDashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FEF08A")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(1.6f)
        pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(5f)), 0f)
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FEF08A")
        style = Paint.Style.FILL
    }
    private val macroLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(128, 226, 232, 240)
        textSize = dp(11f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        textAlign = Paint.Align.CENTER
    }
    private val seaLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 125, 211, 252)
        textSize = dp(9.2f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
    }
    private val nodeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(130, 2, 6, 23)
        style = Paint.Style.FILL
    }
    private val nodeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val nodeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 11, 17, 32)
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
    private val compassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val alframeMainPath = Path()
    private val alshoniIslandPath = Path()
    private val giginarIslandPath = Path()
    private val kerdionPath = Path()
    private val riverPath = Path()
    private val mountainPath = Path()
    private val tmpPath = Path()
    private val tmpRect = RectF()
    private val placedLabelRects = ArrayList<RectF>(64)

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val prev = zoomScale
                val next = (zoomScale * detector.scaleFactor).coerceIn(1.0f, 4.5f)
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
                panX -= distanceX
                panY -= distanceY
                clampPan()
                invalidate()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val prev = zoomScale
                val next = if (zoomScale < 2.25f) 2.6f else 1.2f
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
                Color.parseColor("#061121"),
                Color.parseColor("#0B1F38"),
                Color.parseColor("#0F2B4C")
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        if (oldw == 0 && oldh == 0) {
            if (highlightedRouteNodeIds.size >= 2) {
                focusOnRoute(highlightedRouteNodeIds)
            } else {
                focusOnRegionId(selectedRegionId.ifBlank { currentPartyRegionId }, targetZoom = 1.75f)
            }
        } else {
            clampPan()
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
        val next = (zoomScale * factor).coerceIn(1.0f, 4.5f)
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

    fun focusOnRegionId(regionId: String, targetZoom: Float = 1.9f) {
        val reg = regions.firstOrNull { it.id == regionId } ?: return
        if (width <= 0 || height <= 0) return
        zoomScale = targetZoom.coerceIn(1.0f, 4.2f)
        val wx = (reg.mapX / 1000f) * width
        val wy = (reg.mapY / 1000f) * height
        panX = (width * 0.5f) - wx * zoomScale
        panY = (height * 0.5f) - wy * zoomScale
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        invalidate()
    }

    fun focusOnMacroBounds(macro: WorldMacroRegion) {
        if (width <= 0 || height <= 0) return
        val cx = ((macro.boundsX1 + macro.boundsX2) * 0.5f / 1000f) * width
        val cy = ((macro.boundsY1 + macro.boundsY2) * 0.5f / 1000f) * height
        val spanX = ((macro.boundsX2 - macro.boundsX1).coerceAtLeast(180) / 1000f) * width
        val spanY = ((macro.boundsY2 - macro.boundsY1).coerceAtLeast(180) / 1000f) * height
        val fitZoom = min(width / (spanX * 1.18f), height / (spanY * 1.18f)).coerceIn(1.15f, 2.9f)
        zoomScale = fitZoom
        panX = (width * 0.5f) - cx * zoomScale
        panY = (height * 0.5f) - cy * zoomScale
        clampPan()
        onZoomChanged?.invoke(zoomScale)
        invalidate()
    }

    fun focusOnRoute(nodeIds: List<String>) {
        if (width <= 0 || height <= 0) return
        val regMap = regions.associateBy { it.id }
        val pts = nodeIds.mapNotNull { regMap[it] }
        if (pts.isEmpty()) return
        if (pts.size == 1) {
            focusOnRegionId(pts.first().id, 1.9f)
            return
        }
        val minX = pts.minOf { it.mapX }
        val maxX = pts.maxOf { it.mapX }
        val minY = pts.minOf { it.mapY }
        val maxY = pts.maxOf { it.mapY }
        val cx = ((minX + maxX) * 0.5f / 1000f) * width
        val cy = ((minY + maxY) * 0.5f / 1000f) * height
        val spanX = ((maxX - minX).coerceAtLeast(160) / 1000f) * width
        val spanY = ((maxY - minY).coerceAtLeast(160) / 1000f) * height
        val fitZoom = min(width / (spanX * 1.48f), height / (spanY * 1.55f)).coerceIn(1.1f, 2.85f)
        zoomScale = fitZoom
        panX = (width * 0.5f) - cx * zoomScale
        panY = (height * 0.5f) - cy * zoomScale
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

    private fun worldToScreenX(normX: Int): Float = ((normX / 1000f) * width) * zoomScale + panX
    private fun worldToScreenY(normY: Int): Float = ((normY / 1000f) * height) * zoomScale + panY

    private fun findNearestNodeAtScreen(sx: Float, sy: Float): WorldRegion? {
        val maxTapDist = dp(28f)
        var best: WorldRegion? = null
        var bestDist = maxTapDist
        for (r in regions) {
            if (!r.unlocked) continue
            val nx = worldToScreenX(r.mapX)
            val ny = worldToScreenY(r.mapY)
            val d = hypot((sx - nx).toDouble(), (sy - ny).toDouble()).toFloat()
            if (d <= bestDist) {
                bestDist = d
                best = r
            }
        }
        return best
    }

    private fun buildContinentAndTerrainPaths(w: Float, h: Float) {
        fun px(nx: Float) = (nx / 1000f) * w
        fun py(ny: Float) = (ny / 1000f) * h

        // アルフレイム大陸本島（滑らかな海岸線シルエット）
        alframeMainPath.reset()
        alframeMainPath.moveTo(px(190f), py(270f))
        alframeMainPath.lineTo(px(222f), py(205f))
        alframeMainPath.lineTo(px(250f), py(155f))
        alframeMainPath.lineTo(px(308f), py(104f))
        alframeMainPath.lineTo(px(360f), py(70f))
        alframeMainPath.lineTo(px(445f), py(58f))
        alframeMainPath.lineTo(px(520f), py(55f))
        alframeMainPath.lineTo(px(535f), py(165f))
        alframeMainPath.lineTo(px(546f), py(242f))
        alframeMainPath.lineTo(px(555f), py(295f))
        alframeMainPath.lineTo(px(588f), py(270f))
        alframeMainPath.lineTo(px(615f), py(235f))
        alframeMainPath.lineTo(px(685f), py(158f))
        alframeMainPath.lineTo(px(745f), py(110f))
        alframeMainPath.lineTo(px(825f), py(98f))
        alframeMainPath.lineTo(px(890f), py(95f))
        alframeMainPath.lineTo(px(925f), py(245f))
        alframeMainPath.lineTo(px(918f), py(362f))
        alframeMainPath.lineTo(px(910f), py(475f))
        alframeMainPath.lineTo(px(882f), py(582f))
        alframeMainPath.lineTo(px(845f), py(660f))
        alframeMainPath.lineTo(px(755f), py(648f))
        alframeMainPath.lineTo(px(690f), py(630f))
        alframeMainPath.lineTo(px(600f), py(565f))
        alframeMainPath.lineTo(px(520f), py(555f))
        alframeMainPath.lineTo(px(462f), py(625f))
        alframeMainPath.lineTo(px(490f), py(690f))
        alframeMainPath.lineTo(px(575f), py(704f))
        alframeMainPath.lineTo(px(655f), py(715f))
        alframeMainPath.lineTo(px(668f), py(785f))
        alframeMainPath.lineTo(px(665f), py(845f))
        alframeMainPath.lineTo(px(590f), py(862f))
        alframeMainPath.lineTo(px(510f), py(868f))
        alframeMainPath.lineTo(px(455f), py(815f))
        alframeMainPath.lineTo(px(395f), py(835f))
        alframeMainPath.lineTo(px(345f), py(845f))
        alframeMainPath.lineTo(px(292f), py(852f))
        alframeMainPath.lineTo(px(250f), py(855f))
        alframeMainPath.lineTo(px(202f), py(836f))
        alframeMainPath.lineTo(px(160f), py(810f))
        alframeMainPath.lineTo(px(120f), py(750f))
        alframeMainPath.lineTo(px(95f), py(680f))
        alframeMainPath.lineTo(px(98f), py(540f))
        alframeMainPath.lineTo(px(142f), py(490f))
        alframeMainPath.lineTo(px(185f), py(455f))
        alframeMainPath.lineTo(px(188f), py(365f))
        alframeMainPath.close()

        // アルショニ島
        alshoniIslandPath.reset()
        alshoniIslandPath.moveTo(px(95f), py(325f))
        alshoniIslandPath.lineTo(px(155f), py(295f))
        alshoniIslandPath.lineTo(px(172f), py(362f))
        alshoniIslandPath.lineTo(px(115f), py(388f))
        alshoniIslandPath.close()

        // ギギナール島
        giginarIslandPath.reset()
        giginarIslandPath.addOval(RectF(px(522f), py(615f), px(578f), py(668f)), Path.Direction.CW)

        // ケルディオン大陸
        kerdionPath.reset()
        kerdionPath.moveTo(px(745f), py(825f))
        kerdionPath.lineTo(px(855f), py(790f))
        kerdionPath.lineTo(px(965f), py(815f))
        kerdionPath.lineTo(px(975f), py(955f))
        kerdionPath.lineTo(px(770f), py(965f))
        kerdionPath.close()

        // 主要河川（ウォルタ川・ゴード大河・ビスクーネ河・フラドー川）
        riverPath.reset()
        // ウォルタ川（ディルフラム山麓〜ハーヴェス湾）
        riverPath.moveTo(px(305f), py(555f))
        riverPath.quadTo(px(278f), py(695f), px(252f), py(850f))
        // ビスクーネ河（コルガナ地方）
        riverPath.moveTo(px(290f), py(195f))
        riverPath.quadTo(px(395f), py(212f), px(530f), py(190f))
        // フラー／フラドー川（ランドール）
        riverPath.moveTo(px(475f), py(385f))
        riverPath.quadTo(px(505f), py(470f), px(520f), py(555f))
        // ゴード大河（オーレルム地方）
        riverPath.moveTo(px(525f), py(725f))
        riverPath.quadTo(px(590f), py(720f), px(655f), py(718f))

        // 主要山脈レリーフ（ディルフラム山脈・カルゾラル高原・コルガナ山嶺）
        mountainPath.reset()
        val peaks = listOf(
            385f to 545f, 405f to 575f, 422f to 608f, 435f to 645f, // ディルフラム〜死骸区境
            445f to 315f, 468f to 332f, 490f to 350f,               // 中央山岳帯
            325f to 145f, 352f to 138f, 380f to 146f                // コルガナ山系
        )
        for ((mx, my) in peaks) {
            val cx = px(mx)
            val cy = py(my)
            mountainPath.moveTo(cx - px(12f), cy + py(8f))
            mountainPath.lineTo(cx, cy - py(9f))
            mountainPath.lineTo(cx + px(12f), cy + py(8f))
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. 深海〜外洋グラデーション背景
        canvas.drawRect(0f, 0f, w, h, seaPaint)

        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoomScale, zoomScale)

        val invScale = (1f / zoomScale).coerceIn(0.38f, 1.0f)

        // 経緯線グリッド
        for (i in 1..9) {
            val gx = (i / 10f) * w
            val gy = (i / 10f) * h
            val p = if (i == 5) gridMajorPaint else gridPaint
            canvas.drawLine(gx, 0f, gx, h, p)
            canvas.drawLine(0f, gy, w, gy, p)
        }

        // 2. 大陸浅海グロー ＆ 大陸シルエット描画
        buildContinentAndTerrainPaths(w, h)
        val landPaths = listOf(alframeMainPath, alshoniIslandPath, giginarIslandPath, kerdionPath)
        coastalGlowPaint.strokeWidth = dp(6.5f) * invScale
        coastalInnerGlowPaint.strokeWidth = dp(2.6f) * invScale
        for (p in landPaths) {
            canvas.drawPath(p, coastalGlowPaint)
            canvas.drawPath(p, coastalInnerGlowPaint)
            canvas.drawPath(p, landFillPaint)
        }

        // バイオーム＆地形陰影
        canvas.drawOval(RectF(w * 0.10f, h * 0.56f, w * 0.24f, h * 0.76f), desertPaint)
        canvas.drawOval(RectF(w * 0.47f, h * 0.71f, w * 0.65f, h * 0.85f), desertPaint)
        canvas.drawOval(RectF(w * 0.60f, h * 0.31f, w * 0.78f, h * 0.56f), forestPaint)
        canvas.drawOval(RectF(w * 0.33f, h * 0.27f, w * 0.44f, h * 0.37f), forestPaint)
        canvas.drawOval(RectF(w * 0.36f, h * 0.51f, w * 0.46f, h * 0.68f), highlandPaint)
        canvas.drawOval(RectF(w * 0.24f, h * 0.08f, w * 0.53f, h * 0.22f), snowNorthPaint)
        canvas.drawOval(RectF(w * 0.37f, h * 0.02f, w * 0.55f, h * 0.11f), abyssMiasmaPaint)
        canvas.drawOval(RectF(w * 0.77f, h * 0.08f, w * 0.92f, h * 0.21f), abyssMiasmaPaint)
        canvas.drawOval(RectF(w * 0.265f, h * 0.455f, w * 0.33f, h * 0.505f), lakePaint)

        riverPaint.strokeWidth = dp(1.3f) * invScale
        canvas.drawPath(riverPath, riverPaint)
        mountainRidgePaint.strokeWidth = dp(1.25f) * invScale
        canvas.drawPath(mountainPath, mountainRidgePaint)

        landStrokePaint.strokeWidth = dp(1.5f) * invScale
        for (p in landPaths) {
            canvas.drawPath(p, landStrokePaint)
        }

        // 選択中の地方バウンディングハイライト
        if (highlightedMacroId.isNotBlank()) {
            macroRegions.firstOrNull { it.id == highlightedMacroId }?.let { macro ->
                tmpRect.set(
                    (macro.boundsX1 / 1000f) * w,
                    (macro.boundsY1 / 1000f) * h,
                    (macro.boundsX2 / 1000f) * w,
                    (macro.boundsY2 / 1000f) * h
                )
                macroHighlightStrokePaint.strokeWidth = dp(1.3f) * invScale
                canvas.drawRoundRect(tmpRect, dp(10f) * invScale, dp(10f) * invScale, macroHighlightFillPaint)
                canvas.drawRoundRect(tmpRect, dp(10f) * invScale, dp(10f) * invScale, macroHighlightStrokePaint)
            }
        }

        // “奈落の壁”
        wallGlowPaint.strokeWidth = dp(5.5f) * invScale
        wallPaint.strokeWidth = dp(2.7f) * invScale
        canvas.drawLine(w * 0.355f, h * 0.112f, w * 0.525f, h * 0.112f, wallGlowPaint)
        canvas.drawLine(w * 0.355f, h * 0.112f, w * 0.525f, h * 0.112f, wallPaint)

        // 海域名・地方名ウォーターマーク
        seaLabelPaint.textSize = dp(9.2f) * invScale
        canvas.drawText("オーランドレック海", w * 0.27f, h * 0.91f, seaLabelPaint)
        canvas.drawText("スィーク海", w * 0.10f, h * 0.24f, seaLabelPaint)
        canvas.drawText("アビス海", w * 0.56f, h * 0.17f, seaLabelPaint)
        canvas.drawText("鮮血海", w * 0.56f, h * 0.60f, seaLabelPaint)
        canvas.drawText("混沌海", w * 0.68f, h * 0.79f, seaLabelPaint)

        macroLabelPaint.textSize = dp(10.8f) * invScale
        canvas.drawText("ブルライト地方", w * 0.30f, h * 0.63f, macroLabelPaint)
        canvas.drawText("オーレルム地方", w * 0.56f, h * 0.73f, macroLabelPaint)
        canvas.drawText("ドーデン地方", w * 0.31f, h * 0.36f, macroLabelPaint)
        canvas.drawText("ランドール地方", w * 0.53f, h * 0.45f, macroLabelPaint)
        canvas.drawText("ウルシラ地方", w * 0.77f, h * 0.39f, macroLabelPaint)
        canvas.drawText("ザムサスカ", w * 0.84f, h * 0.11f, macroLabelPaint)
        canvas.drawText("コルガナ・奈落", w * 0.41f, h * 0.04f, macroLabelPaint)
        canvas.drawText("ケルディオン大陸", w * 0.86f, h * 0.92f, macroLabelPaint)

        // 3. 背景交通ネットワーク線の描画
        val regMap = regions.associateBy { it.id }
        val hasActiveRouteHighlight = highlightedRouteNodeIds.size >= 2
        val routeDimFactor = if (hasActiveRouteHighlight) 0.52f else 1.0f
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
            val a = regMap[rt.fromRegionId] ?: continue
            val b = regMap[rt.toRegionId] ?: continue
            val categoryBucket = when (rt.transportMode) {
                "train", "train_first" -> "rail"
                "ship", "ferry" -> "sea"
                "airship", "airship_charter", "teleporter" -> "air"
                else -> "land"
            }
            val pairKey = if (a.id < b.id) "${a.id}_${b.id}_$categoryBucket" else "${b.id}_${a.id}_$categoryBucket"
            if (!drawnPairs.add(pairKey)) continue

            val ax = (a.mapX / 1000f) * w
            val ay = (a.mapY / 1000f) * h
            val bx = (b.mapX / 1000f) * w
            val by = (b.mapY / 1000f) * h

            when (categoryBucket) {
                "rail" -> {
                    railPaint.alpha = (235 * routeDimFactor).toInt()
                    railPaint.strokeWidth = dp(2.2f) * invScale
                    canvas.drawLine(ax, ay, bx, by, railPaint)
                }
                "sea" -> {
                    seaRoutePaint.alpha = (165 * routeDimFactor).toInt()
                    seaRoutePaint.strokeWidth = dp(1.4f) * invScale
                    canvas.drawLine(ax, ay, bx, by, seaRoutePaint)
                }
                "air" -> {
                    airRoutePaint.alpha = (140 * routeDimFactor).toInt()
                    airRoutePaint.strokeWidth = dp(1.2f) * invScale
                    tmpPath.reset()
                    tmpPath.moveTo(ax, ay)
                    val mx = (ax + bx) * 0.5f
                    val my = (ay + by) * 0.5f - dp(18f) * invScale
                    tmpPath.quadTo(mx, my, bx, by)
                    canvas.drawPath(tmpPath, airRoutePaint)
                }
                else -> {
                    roadPaint.alpha = (135 * routeDimFactor).toInt()
                    roadPaint.strokeWidth = dp(1.35f) * invScale
                    canvas.drawLine(ax, ay, bx, by, roadPaint)
                }
            }
        }

        // 3.5 現在地 ➔ 目的地 アクティブルート発光ライン＆方向シェブロン描画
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

                // 各区間の中央に進行方向矢印（シェブロン）を描画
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

        // 4. 拠点ピン描画（スクリーン座標系）
        val routeNodeSet = highlightedRouteNodeIds.toSet()
        val visibleRegions = regions.filter { r ->
            if (!r.unlocked) return@filter false
            val sx = worldToScreenX(r.mapX)
            val sy = worldToScreenY(r.mapY)
            sx >= -dp(70f) && sx <= w + dp(70f) && sy >= -dp(45f) && sy <= h + dp(45f)
        }

        for (r in visibleRegions) {
            val sx = worldToScreenX(r.mapX)
            val sy = worldToScreenY(r.mapY)
            val isCurrent = r.id == currentPartyRegionId
            val isSelected = r.id == selectedRegionId
            val isWaypoint = !isCurrent && !isSelected && r.id in routeNodeSet
            val isDimmed = highlightedMacroId.isNotBlank() &&
                r.macroRegionId != highlightedMacroId &&
                !isCurrent && !isSelected && !isWaypoint
            val alpha = if (isDimmed) 95 else 255

            // シャロウアビス／奈落オーロラハロー
            if (r.id in activeAbyssRegionIds || r.regionType in setOf("abyss", "labyrinth")) {
                nodeFillPaint.color = Color.argb(if (isDimmed) 45 else 100, 192, 38, 211)
                canvas.drawCircle(sx, sy, dp(13.5f), nodeFillPaint)
            }

            // 中継地点リング
            if (isWaypoint) {
                nodeFillPaint.color = Color.argb(75, 56, 189, 248)
                canvas.drawCircle(sx, sy, dp(12.5f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#38BDF8")
                nodeStrokePaint.strokeWidth = dp(2.0f)
                canvas.drawCircle(sx, sy, dp(9.5f), nodeStrokePaint)
            }

            // 現在地エメラルドダブルハロー
            if (isCurrent) {
                nodeFillPaint.color = Color.argb(70, 74, 222, 128)
                canvas.drawCircle(sx, sy, dp(17.5f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#4ADE80")
                nodeStrokePaint.strokeWidth = dp(2.2f)
                canvas.drawCircle(sx, sy, dp(12.0f), nodeStrokePaint)
            }

            // 選択ターゲット・アンバー照準リング
            if (isSelected) {
                nodeFillPaint.color = Color.argb(55, 251, 191, 36)
                canvas.drawCircle(sx, sy, dp(16.0f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#FBBF24")
                nodeStrokePaint.strokeWidth = dp(2.4f)
                canvas.drawCircle(sx, sy, dp(13.8f), nodeStrokePaint)
                // 照準ティック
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

            // ドロップシャドウ
            canvas.drawCircle(sx, sy + dp(1.5f), baseRadius + dp(1.0f), nodeShadowPaint)

            val fillCol = when {
                isCurrent -> Color.parseColor("#22C55E")
                r.regionType == "capital" -> Color.parseColor("#FBBF24")
                r.regionType in setOf("abyss", "labyrinth") -> Color.parseColor("#E879F9")
                r.regionType == "fort" -> Color.parseColor("#93C5FD")
                r.regionType == "floating" -> Color.parseColor("#38BDF8")
                r.regionType in setOf("ruin", "wilderness") -> Color.parseColor("#F87171")
                r.regionType == "arena" -> Color.parseColor("#FB923C")
                else -> Color.parseColor("#E2E8F0")
            }
            nodeFillPaint.color = Color.argb(alpha, Color.red(fillCol), Color.green(fillCol), Color.blue(fillCol))
            canvas.drawCircle(sx, sy, baseRadius, nodeFillPaint)

            nodeStrokePaint.color = if (isCurrent || isSelected) {
                Color.WHITE
            } else {
                Color.argb(alpha, 15, 23, 42)
            }
            nodeStrokePaint.strokeWidth = if (isCurrent || isSelected) dp(1.8f) else dp(1.4f)
            canvas.drawCircle(sx, sy, baseRadius, nodeStrokePaint)
        }

        // 5. 優先度順スマートラベルピル描画（重なり自動回避）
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
            val eligibleAtZoom = alwaysForceLabel || isWaypoint ||
                zoomScale >= 1.45f ||
                r.regionType in setOf("capital", "abyss") ||
                (highlightedMacroId.isNotBlank() && r.macroRegionId == highlightedMacroId)
            if (!eligibleAtZoom) continue

            val sx = worldToScreenX(r.mapX)
            val sy = worldToScreenY(r.mapY)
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
            val txt = "$prefix$shortName"
            labelTextPaint.textSize = when {
                isCurrent || isSelected -> dp(10.6f)
                isWaypoint -> dp(9.8f)
                else -> dp(9.2f)
            }
            val tw = labelTextPaint.measureText(txt)
            val padH = dp(5.5f)
            val boxH = dp(15.5f)
            val pinOffset = if (isCurrent || isSelected) dp(13f) else dp(8.5f)

            // 上側配置を基本とし、重なる場合は下側配置も試行
            val topCand = RectF(
                sx - tw * 0.5f - padH,
                sy - pinOffset - boxH,
                sx + tw * 0.5f + padH,
                sy - pinOffset
            )
            val bottomCand = RectF(
                sx - tw * 0.5f - padH,
                sy + pinOffset,
                sx + tw * 0.5f + padH,
                sy + pinOffset + boxH
            )

            val chosenRect = when {
                placedLabelRects.none { RectF.intersects(it, topCand) } -> topCand
                placedLabelRects.none { RectF.intersects(it, bottomCand) } -> bottomCand
                alwaysForceLabel -> topCand
                else -> null
            } ?: continue

            placedLabelRects.add(RectF(chosenRect))

            labelBgPaint.color = when {
                isCurrent -> Color.argb(235, 6, 78, 59)
                isSelected -> Color.argb(235, 69, 26, 3)
                isWaypoint -> Color.argb(225, 12, 74, 110)
                else -> Color.argb(if (isDimmed) 120 else 210, 11, 17, 32)
            }
            canvas.drawRoundRect(chosenRect, dp(5.5f), dp(5.5f), labelBgPaint)

            labelStrokePaint.color = when {
                isCurrent -> Color.parseColor("#34D399")
                isSelected -> Color.parseColor("#FBBF24")
                isWaypoint -> Color.parseColor("#38BDF8")
                else -> Color.argb(if (isDimmed) 60 else 130, 71, 85, 105)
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

        // 6. 左下ミニ・コンパスローズ（方位記号）
        drawCompassRose(canvas, dp(22f), h - dp(22f))
    }

    private fun drawCompassRose(canvas: Canvas, cx: Float, cy: Float) {
        val r = dp(12f)
        compassPaint.color = Color.argb(175, 11, 17, 32)
        canvas.drawCircle(cx, cy, r + dp(3f), compassPaint)
        nodeStrokePaint.color = Color.argb(140, 148, 163, 184)
        nodeStrokePaint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, r + dp(3f), nodeStrokePaint)

        // 北針
        tmpPath.reset()
        tmpPath.moveTo(cx, cy - r + dp(2f))
        tmpPath.lineTo(cx - dp(3.5f), cy + dp(1f))
        tmpPath.lineTo(cx + dp(3.5f), cy + dp(1f))
        tmpPath.close()
        compassPaint.color = Color.parseColor("#FBBF24")
        canvas.drawPath(tmpPath, compassPaint)

        // 南針
        tmpPath.reset()
        tmpPath.moveTo(cx, cy + r - dp(2f))
        tmpPath.lineTo(cx - dp(3.5f), cy + dp(1f))
        tmpPath.lineTo(cx + dp(3.5f), cy + dp(1f))
        tmpPath.close()
        compassPaint.color = Color.parseColor("#64748B")
        canvas.drawPath(tmpPath, compassPaint)

        labelTextPaint.textSize = dp(7.5f)
        labelTextPaint.color = Color.parseColor("#FDE68A")
        canvas.drawText("N", cx, cy - r - dp(4.5f), labelTextPaint)
    }
}
