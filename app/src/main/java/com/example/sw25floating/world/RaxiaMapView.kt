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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * ラクシア世界・アルフレイム大陸＆ケルディオン大陸 インタラクティブ地図キャンバス
 * - ピンチズーム（1.0x〜4.2x）・ドラッグ移動・ダブルタップ拡大・タップで都市選択
 * - 魔動列車路線・海路・飛空船/テレポーター航路・街道・“奈落の壁”・シャロウアビス極光・現在地ピンを描画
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

    var onRegionSelected: ((WorldRegion) -> Unit)? = null

    private var zoomScale = 1.15f
    private var panX = 0f
    private var panY = 0f

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val seaPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(26, 147, 197, 253)
        style = Paint.Style.STROKE
        strokeWidth = dp(0.8f)
    }
    private val landFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#233329")
        style = Paint.Style.FILL
    }
    private val landStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6E8B74")
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val desertPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(135, 194, 154, 88)
        style = Paint.Style.FILL
    }
    private val forestPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 22, 82, 48)
        style = Paint.Style.FILL
    }
    private val snowNorthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(135, 148, 163, 184)
        style = Paint.Style.FILL
    }
    private val abyssMiasmaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(165, 88, 28, 135)
        style = Paint.Style.FILL
    }
    private val lakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#11283F")
        style = Paint.Style.FILL
    }
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        style = Paint.Style.STROKE
        strokeWidth = dp(3.2f)
    }
    private val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(135, 214, 193, 151)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.STROKE
        strokeWidth = dp(2.4f)
        pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(3f)), 0f)
    }
    private val seaRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 56, 189, 248)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val airRoutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 192, 132, 252)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
        pathEffect = DashPathEffect(floatArrayOf(dp(2.5f), dp(4.5f)), 0f)
    }
    private val macroLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(130, 226, 232, 240)
        textSize = dp(11.5f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
        textAlign = Paint.Align.CENTER
    }
    private val seaLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 125, 211, 252)
        textSize = dp(9.5f)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
    }
    private val nodeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val nodeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 15, 23, 42)
        style = Paint.Style.FILL
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = dp(10f)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    private val alframeMainPath = Path()
    private val alshoniIslandPath = Path()
    private val giginarIslandPath = Path()
    private val kerdionPath = Path()
    private val tmpPath = Path()
    private val tmpRect = RectF()

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val prev = zoomScale
                val next = (zoomScale * detector.scaleFactor).coerceIn(1.0f, 4.2f)
                val factor = next / prev
                panX = detector.focusX - (detector.focusX - panX) * factor
                panY = detector.focusY - (detector.focusY - panY) * factor
                zoomScale = next
                clampPan()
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
                val next = if (zoomScale < 2.2f) 2.5f else 1.15f
                val factor = next / prev
                panX = e.x - (e.x - panX) * factor
                panY = e.y - (e.y - panY) * factor
                zoomScale = next
                clampPan()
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
            0f, 0f, 0f, h.toFloat().coerceAtLeast(1f),
            Color.parseColor("#0B192C"),
            Color.parseColor("#112A46"),
            Shader.TileMode.CLAMP
        )
        if (oldw == 0 && oldh == 0) {
            focusOnRegionId(currentPartyRegionId, targetZoom = 1.65f)
        } else {
            clampPan()
        }
    }

    fun resetOverview() {
        zoomScale = 1.0f
        panX = 0f
        panY = 0f
        invalidate()
    }

    fun focusOnRegionId(regionId: String, targetZoom: Float = 1.9f) {
        val reg = regions.firstOrNull { it.id == regionId } ?: return
        if (width <= 0 || height <= 0) return
        zoomScale = targetZoom.coerceIn(1.0f, 4.0f)
        val wx = (reg.mapX / 1000f) * width
        val wy = (reg.mapY / 1000f) * height
        panX = (width * 0.5f) - wx * zoomScale
        panY = (height * 0.5f) - wy * zoomScale
        clampPan()
        invalidate()
    }

    fun focusOnMacroBounds(macro: WorldMacroRegion) {
        if (width <= 0 || height <= 0) return
        val cx = ((macro.boundsX1 + macro.boundsX2) * 0.5f / 1000f) * width
        val cy = ((macro.boundsY1 + macro.boundsY2) * 0.5f / 1000f) * height
        val spanX = ((macro.boundsX2 - macro.boundsX1).coerceAtLeast(180) / 1000f) * width
        val spanY = ((macro.boundsY2 - macro.boundsY1).coerceAtLeast(180) / 1000f) * height
        val fitZoom = min(width / (spanX * 1.15f), height / (spanY * 1.15f)).coerceIn(1.15f, 2.8f)
        zoomScale = fitZoom
        panX = (width * 0.5f) - cx * zoomScale
        panY = (height * 0.5f) - cy * zoomScale
        clampPan()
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
        val maxTapDist = dp(26f)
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

    private fun buildContinentPaths(w: Float, h: Float) {
        fun px(nx: Float) = (nx / 1000f) * w
        fun py(ny: Float) = (ny / 1000f) * h

        // アルフレイム大陸本島（中央北にアビス海が湾入し、中央南に鮮血海が切れ込む特徴的シルエット）
        alframeMainPath.reset()
        alframeMainPath.moveTo(px(190f), py(270f)) // ドーデン北西岸
        alframeMainPath.lineTo(px(250f), py(155f)) // コルガナ西岸
        alframeMainPath.lineTo(px(360f), py(70f))  // コルガナ北西
        alframeMainPath.lineTo(px(520f), py(55f))  // 奈落北縁
        alframeMainPath.lineTo(px(535f), py(165f)) // アビス海西岸
        alframeMainPath.lineTo(px(555f), py(295f)) // アビス海最奥湾
        alframeMainPath.lineTo(px(615f), py(235f)) // アビス海東岸
        alframeMainPath.lineTo(px(745f), py(110f)) // スフバール北岸
        alframeMainPath.lineTo(px(890f), py(95f))  // ザムサスカ北東端
        alframeMainPath.lineTo(px(925f), py(245f)) // 東岸北部
        alframeMainPath.lineTo(px(910f), py(475f)) // エユトルゴ東岸
        alframeMainPath.lineTo(px(845f), py(660f)) // ハールーン南東岸
        alframeMainPath.lineTo(px(690f), py(630f)) // ウルシラ南西岸
        alframeMainPath.lineTo(px(600f), py(565f)) // 鮮血海東岸
        alframeMainPath.lineTo(px(520f), py(555f)) // ランドール回廊南岸（フラドー河口）
        alframeMainPath.lineTo(px(462f), py(625f)) // 鮮血海西岸
        alframeMainPath.lineTo(px(490f), py(690f)) // オーレルム北岸
        alframeMainPath.lineTo(px(655f), py(715f)) // オーレルム東岸（ゴード大河・マーティアス）
        alframeMainPath.lineTo(px(665f), py(845f)) // オーレルム南東端
        alframeMainPath.lineTo(px(510f), py(868f)) // オーレルム南岸（ゼルガ砂漠南縁）
        alframeMainPath.lineTo(px(455f), py(815f)) // 死骸区南東岬
        alframeMainPath.lineTo(px(345f), py(845f)) // ブルライト南岸
        alframeMainPath.lineTo(px(250f), py(855f)) // ハーヴェス湾
        alframeMainPath.lineTo(px(160f), py(810f)) // マカジャハット南西岬
        alframeMainPath.lineTo(px(95f), py(680f))  // ラージャハ西砂漠岸
        alframeMainPath.lineTo(px(98f), py(540f))  // ミラージュ北西岸
        alframeMainPath.lineTo(px(185f), py(455f)) // スィーク海湾入
        alframeMainPath.close()

        // アルショニ島（ドーデン北西沖）
        alshoniIslandPath.reset()
        alshoniIslandPath.moveTo(px(95f), py(325f))
        alshoniIslandPath.lineTo(px(155f), py(295f))
        alshoniIslandPath.lineTo(px(172f), py(362f))
        alshoniIslandPath.lineTo(px(115f), py(388f))
        alshoniIslandPath.close()

        // ギギナール島（鮮血海）
        giginarIslandPath.reset()
        giginarIslandPath.addOval(RectF(px(522f), py(615f), px(578f), py(668f)), Path.Direction.CW)

        // “帰らずの大地”ケルディオン大陸（南東・混沌海の彼方）
        kerdionPath.reset()
        kerdionPath.moveTo(px(745f), py(825f))
        kerdionPath.lineTo(px(855f), py(790f))
        kerdionPath.lineTo(px(965f), py(815f))
        kerdionPath.lineTo(px(975f), py(955f))
        kerdionPath.lineTo(px(770f), py(965f))
        kerdionPath.close()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. 海洋グラデーション背景
        canvas.drawRect(0f, 0f, w, h, seaPaint)

        canvas.save()
        canvas.translate(panX, panY)
        canvas.scale(zoomScale, zoomScale)

        // 経緯線グリッド
        for (i in 1..9) {
            val gx = (i / 10f) * w
            val gy = (i / 10f) * h
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
            canvas.drawLine(0f, gy, w, gy, gridPaint)
        }

        // 2. 大陸＆島嶼ポリゴン描画
        buildContinentPaths(w, h)
        canvas.drawPath(alframeMainPath, landFillPaint)
        canvas.drawPath(alshoniIslandPath, landFillPaint)
        canvas.drawPath(giginarIslandPath, landFillPaint)
        canvas.drawPath(kerdionPath, landFillPaint)

        // バイオーム陰影（カスロット砂漠・セブレイ大樹海・フレジア森・コルガナ雪原・奈落瘴気・ルアーナ大湖）
        canvas.drawOval(RectF(w * 0.10f, h * 0.56f, w * 0.24f, h * 0.76f), desertPaint)
        canvas.drawOval(RectF(w * 0.47f, h * 0.71f, w * 0.65f, h * 0.85f), desertPaint)
        canvas.drawOval(RectF(w * 0.60f, h * 0.31f, w * 0.78f, h * 0.56f), forestPaint)
        canvas.drawOval(RectF(w * 0.34f, h * 0.27f, w * 0.44f, h * 0.36f), forestPaint)
        canvas.drawOval(RectF(w * 0.24f, h * 0.08f, w * 0.53f, h * 0.22f), snowNorthPaint)
        canvas.drawOval(RectF(w * 0.37f, h * 0.02f, w * 0.55f, h * 0.11f), abyssMiasmaPaint)
        canvas.drawOval(RectF(w * 0.77f, h * 0.08f, w * 0.92f, h * 0.21f), abyssMiasmaPaint)
        // ルアーナ大湖
        canvas.drawOval(RectF(w * 0.265f, h * 0.455f, w * 0.33f, h * 0.505f), lakePaint)

        canvas.drawPath(alframeMainPath, landStrokePaint)
        canvas.drawPath(alshoniIslandPath, landStrokePaint)
        canvas.drawPath(giginarIslandPath, landStrokePaint)
        canvas.drawPath(kerdionPath, landStrokePaint)

        // “奈落の壁”（ウォール・オブ・ジアビス）象徴ライン
        canvas.drawLine(w * 0.355f, h * 0.112f, w * 0.525f, h * 0.112f, wallPaint)

        // 海域名・地方名ウォーターマーク
        val invTextScale = (1f / zoomScale).coerceIn(0.45f, 1.0f)
        seaLabelPaint.textSize = dp(9.5f) * invTextScale
        canvas.drawText("オーランドレック海", w * 0.27f, h * 0.91f, seaLabelPaint)
        canvas.drawText("スィーク海", w * 0.10f, h * 0.24f, seaLabelPaint)
        canvas.drawText("アビス海", w * 0.56f, h * 0.17f, seaLabelPaint)
        canvas.drawText("鮮血海(ブラッドシー)", w * 0.56f, h * 0.60f, seaLabelPaint)
        canvas.drawText("混沌海", w * 0.68f, h * 0.79f, seaLabelPaint)

        macroLabelPaint.textSize = dp(11f) * invTextScale
        canvas.drawText("ブルライト地方", w * 0.30f, h * 0.63f, macroLabelPaint)
        canvas.drawText("オーレルム地方", w * 0.56f, h * 0.73f, macroLabelPaint)
        canvas.drawText("ドーデン地方", w * 0.31f, h * 0.36f, macroLabelPaint)
        canvas.drawText("ランドール地方", w * 0.53f, h * 0.45f, macroLabelPaint)
        canvas.drawText("ウルシラ地方", w * 0.77f, h * 0.39f, macroLabelPaint)
        canvas.drawText("ザムサスカ", w * 0.84f, h * 0.11f, macroLabelPaint)
        canvas.drawText("コルガナ・奈落", w * 0.41f, h * 0.04f, macroLabelPaint)
        canvas.drawText("ケルディオン大陸", w * 0.86f, h * 0.92f, macroLabelPaint)

        // 3. 移動ルート線の描画（鉄道・航路・空路/転送・街道）
        val regMap = regions.associateBy { it.id }
        val drawnPairs = HashSet<String>()
        // 優先度: 鉄道 > 海路 > 街道 > 空路 の順で1ペア最大2系統まですっきり描画
        val sortedRoutes = routes.sortedBy {
            when (it.transportMode) {
                "train", "train_first" -> 0
                "ship", "ferry" -> 1
                "stagecoach", "wagon_charter", "sand_ship", "walk" -> 2
                else -> 3
            }
        }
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
                    railPaint.strokeWidth = dp(2.3f) * invTextScale
                    canvas.drawLine(ax, ay, bx, by, railPaint)
                }
                "sea" -> {
                    seaRoutePaint.strokeWidth = dp(1.4f) * invTextScale
                    canvas.drawLine(ax, ay, bx, by, seaRoutePaint)
                }
                "air" -> {
                    airRoutePaint.strokeWidth = dp(1.2f) * invTextScale
                    tmpPath.reset()
                    tmpPath.moveTo(ax, ay)
                    val mx = (ax + bx) * 0.5f
                    val my = (ay + by) * 0.5f - dp(18f)
                    tmpPath.quadTo(mx, my, bx, by)
                    canvas.drawPath(tmpPath, airRoutePaint)
                }
                else -> {
                    roadPaint.strokeWidth = dp(1.4f) * invTextScale
                    canvas.drawLine(ax, ay, bx, by, roadPaint)
                }
            }
        }

        canvas.restore()

        // 4. 都市・拠点ノードとラベルはスクリーン座標系でくっきり描画（拡大しても文字が潰れず滲まない！）
        for (r in regions) {
            if (!r.unlocked) continue
            val sx = worldToScreenX(r.mapX)
            val sy = worldToScreenY(r.mapY)
            if (sx < -dp(60f) || sx > w + dp(60f) || sy < -dp(40f) || sy > h + dp(40f)) continue

            val isCurrent = r.id == currentPartyRegionId
            val isSelected = r.id == selectedRegionId
            val isDimmed = highlightedMacroId.isNotBlank() && r.macroRegionId != highlightedMacroId && !isCurrent && !isSelected
            val alpha = if (isDimmed) 100 else 255

            // シャロウアビス発生中または奈落領域のオーロラハロー
            if (r.id in activeAbyssRegionIds || r.regionType in setOf("abyss", "labyrinth")) {
                nodeFillPaint.color = Color.argb(if (isDimmed) 45 else 95, 192, 38, 211)
                canvas.drawCircle(sx, sy, dp(13f), nodeFillPaint)
            }

            // 選択リング ＆ 現在地リング
            if (isCurrent) {
                nodeFillPaint.color = Color.argb(85, 74, 222, 128)
                canvas.drawCircle(sx, sy, dp(16f), nodeFillPaint)
                nodeStrokePaint.color = Color.parseColor("#4ADE80")
                nodeStrokePaint.strokeWidth = dp(2.2f)
                canvas.drawCircle(sx, sy, dp(11.5f), nodeStrokePaint)
            }
            if (isSelected) {
                nodeStrokePaint.color = Color.parseColor("#FBBF24")
                nodeStrokePaint.strokeWidth = dp(2.4f)
                canvas.drawCircle(sx, sy, dp(14f), nodeStrokePaint)
            }

            val baseRadius = when (r.regionType) {
                "capital" -> dp(6.8f)
                "abyss", "labyrinth" -> dp(6.5f)
                "city", "fort" -> dp(5.6f)
                else -> dp(4.8f)
            }
            val fillCol = when (r.regionType) {
                "capital" -> Color.parseColor("#FBBF24")
                "abyss", "labyrinth" -> Color.parseColor("#E879F9")
                "fort" -> Color.parseColor("#93C5FD")
                "floating" -> Color.parseColor("#38BDF8")
                "ruin", "wilderness" -> Color.parseColor("#F87171")
                "arena" -> Color.parseColor("#FB923C")
                else -> Color.parseColor("#E2E8F0")
            }
            nodeFillPaint.color = Color.argb(alpha, Color.red(fillCol), Color.green(fillCol), Color.blue(fillCol))
            canvas.drawCircle(sx, sy, baseRadius, nodeFillPaint)

            nodeStrokePaint.color = Color.argb(alpha, 15, 23, 42)
            nodeStrokePaint.strokeWidth = dp(1.4f)
            canvas.drawCircle(sx, sy, baseRadius, nodeStrokePaint)

            // 都市名ラベル（ズーム1.4x以上、または主要首都・現在地・選択中ノードは常時表示）
            val showLabel = isCurrent || isSelected || zoomScale >= 1.45f ||
                r.regionType in setOf("capital", "abyss") || r.macroRegionId == highlightedMacroId
            if (showLabel) {
                val shortName = r.name.substringBefore("（")
                val prefix = when {
                    isCurrent -> "📍"
                    r.regionType == "capital" -> "★"
                    r.regionType == "abyss" -> "🕳"
                    else -> ""
                }
                val txt = "$prefix$shortName"
                labelTextPaint.textSize = if (isCurrent || isSelected) dp(10.5f) else dp(9.5f)
                labelTextPaint.color = when {
                    isCurrent -> Color.parseColor("#4ADE80")
                    isSelected -> Color.parseColor("#FBBF24")
                    else -> Color.argb(alpha, 248, 250, 252)
                }
                val tw = labelTextPaint.measureText(txt)
                val ly = sy - baseRadius - dp(5f)
                tmpRect.set(sx - tw * 0.5f - dp(4f), ly - dp(11f), sx + tw * 0.5f + dp(4f), ly + dp(3f))
                labelBgPaint.alpha = if (isDimmed) 100 else 195
                canvas.drawRoundRect(tmpRect, dp(4f), dp(4f), labelBgPaint)
                canvas.drawText(txt, sx, ly - dp(1f), labelTextPaint)
            }
        }
    }
}
