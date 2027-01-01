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
 * 各街固有の地形・街路・河川・城壁・環状線・浮遊島・聖樹と建物ピンを描画するインタラクティブ2DタウンマップView（v16）
 * - 建物ピンをタップするとその建物へ入館（施設サービス＆内部にいる重要NPC・住民との会話が解禁）
 */
class TownLocalMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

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

        // 1. ベース地面と微細グリッド
        bgPaint.color = Color.parseColor(theme.groundHex)
        val fullRect = RectF(0f, 0f, w, h)
        canvas.drawRoundRect(fullRect, dp(12f), dp(12f), bgPaint)

        val step = dp(28f)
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

        // 2. 街固有の地形・都市構造（河川・港湾・環状鉄道・城壁・大迷宮門・浮遊群星・円形闘技場・聖樹等）
        if (spec != null) {
            drawUniqueUrbanGeography(canvas, w, h, spec)
        }

        // 3. 街区名ウォーターマーク
        districtTextPaint.textSize = sp(9.5f)
        districtTextPaint.color = Color.parseColor("#6693C5FD")
        spec?.districtLabels?.forEach { dl ->
            canvas.drawText(dl.name, dl.x * w, dl.y * h, districtTextPaint)
        }

        // 4. 建物間を結ぶ街路・空路・水路橋ネットワーク
        val buildings = spec?.buildings.orEmpty()
        roadOuterPaint.color = Color.parseColor("#660F172A")
        roadOuterPaint.strokeWidth = dp(5.5f)
        roadInnerPaint.color = Color.parseColor(theme.accentRoadHex)
        roadInnerPaint.alpha = 145
        roadInnerPaint.strokeWidth = dp(2.4f)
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

        // 5. 方位マーク（右上 N）
        badgeTextPaint.textSize = sp(9.5f)
        badgeTextPaint.color = Color.parseColor("#94A3B8")
        canvas.drawText("▲N", w - dp(18f), dp(16f), badgeTextPaint)

        // 6. 建物ピン＆人数バッジ描画（選択中の建物は最前面に発光リング表示）
        hitTargets.clear()
        val ordered = buildings.sortedBy { it.id == selectedBuildingId }
        for (bld in ordered) {
            drawBuildingNode(canvas, w, h, bld, isSelected = bld.id == selectedBuildingId)
        }

        // 外枠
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
                // キングスフォール：八角城壁＋環城線ループ軌道＋東西貫通本線
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(4f)
                terrainPaint.color = Color.parseColor("#2E3B4E")
                canvas.drawOval(RectF(w * 0.11f, h * 0.13f, w * 0.89f, h * 0.87f), terrainPaint)

                terrainPaint.strokeWidth = dp(2.2f)
                terrainPaint.color = waterCol
                terrainPaint.alpha = 180
                terrainPaint.pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(4f)), 0f)
                canvas.drawOval(RectF(w * 0.15f, h * 0.17f, w * 0.85f, h * 0.83f), terrainPaint)
                canvas.drawLine(0f, h * 0.52f, w, h * 0.52f, terrainPaint)
                terrainPaint.pathEffect = null

                // 南部グロッソ港海面
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#440284C7")
                canvas.drawRect(0f, h * 0.89f, w, h, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.LABYRINTH_GATE_CAPITAL -> {
                // グランゼール：北中央の大迷宮クレーター陣＆城壁＋東西港湾
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#336D28D9")
                canvas.drawCircle(w * 0.50f, h * 0.22f, dp(34f), terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2f)
                terrainPaint.color = Color.parseColor("#88A78BFA")
                canvas.drawCircle(w * 0.50f, h * 0.22f, dp(34f), terrainPaint)
                canvas.drawRoundRect(RectF(w * 0.10f, h * 0.10f, w * 0.90f, h * 0.88f), dp(22f), dp(22f), terrainPaint)

                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#380284C7")
                canvas.drawOval(RectF(-w * 0.08f, h * 0.55f, w * 0.18f, h * 0.95f), terrainPaint)
                canvas.drawOval(RectF(w * 0.84f, h * 0.25f, w * 1.08f, h * 0.70f), terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.RIVER_DIVIDED_VICE -> {
                // ヴァイスシティ：西岸ビスクーネ大河＋新旧市街を分かつ運河水路
                val riverPath = Path().apply {
                    moveTo(w * 0.08f, 0f)
                    cubicTo(w * 0.22f, h * 0.35f, w * 0.06f, h * 0.65f, w * 0.18f, h)
                }
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(18f)
                terrainPaint.color = Color.parseColor("#550284C7")
                canvas.drawPath(riverPath, terrainPaint)

                val canalPath = Path().apply {
                    moveTo(w * 0.14f, h * 0.45f)
                    quadTo(w * 0.55f, h * 0.38f, w, h * 0.54f)
                }
                terrainPaint.strokeWidth = dp(7f)
                canvas.drawPath(canalPath, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FLOATING_CONSTELLATION -> {
                // サイレックオード等：各建物の足元に浮遊岩盤シルエット＋下層地上雲海
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#2638BDF8")
                spec.buildings.forEach { b ->
                    val rx = dp(28f)
                    val ry = dp(17f)
                    canvas.drawOval(RectF(b.mapX * w - rx, b.mapY * h - ry, b.mapX * w + rx, b.mapY * h + ry), terrainPaint)
                }
                terrainPaint.color = Color.parseColor("#331E293B")
                canvas.drawRect(0f, h * 0.80f, w, h, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.ACADEMY_PENTAGON -> {
                // ユーシズ／ハールーン：五角魔導陣環状大通り＋北の学園キャンパス苑地
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2.2f)
                terrainPaint.color = Color.parseColor("#55818CF8")
                val cx = w * 0.50f
                val cy = h * 0.53f
                val r = kotlin.math.min(w, h) * 0.35f
                val poly = Path()
                for (k in 0..4) {
                    val ang = -Math.PI / 2 + k * (2 * Math.PI / 5)
                    val px = (cx + r * kotlin.math.cos(ang)).toFloat()
                    val py = (cy + r * kotlin.math.sin(ang)).toFloat()
                    if (k == 0) poly.moveTo(px, py) else poly.lineTo(px, py)
                }
                poly.close()
                canvas.drawPath(poly, terrainPaint)
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#226366F1")
                canvas.drawOval(RectF(w * 0.24f, h * 0.08f, w * 0.76f, h * 0.32f), terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.HARBOR_CANAL_CITY -> {
                // ハーヴェス・港町：南部湾岸海面＋桟橋＋市街を縦横に走る運河
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#4D0284C7")
                val bayPath = Path().apply {
                    moveTo(0f, h * 0.77f)
                    quadTo(w * 0.50f, h * 0.69f, w, h * 0.79f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                canvas.drawPath(bayPath, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(7f)
                val cX = w * (0.35f + (seed % 5) * 0.06f)
                canvas.drawLine(cX, 0f, w * 0.48f, h * 0.76f, terrainPaint)
                canvas.drawLine(w * 0.12f, h * 0.46f, w * 0.88f, h * 0.46f, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.COLOSSEUM_RING -> {
                // ジニアスタ／マカジャハット：同心円コロッセオ外輪と中央アリーナ砂地
                val cx = w * 0.50f
                val cy = h * 0.47f
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#2E9F1239")
                canvas.drawCircle(cx, cy, kotlin.math.min(w, h) * 0.26f, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2.5f)
                terrainPaint.color = Color.parseColor("#77F59E0B")
                canvas.drawCircle(cx, cy, kotlin.math.min(w, h) * 0.26f, terrainPaint)
                canvas.drawCircle(cx, cy, kotlin.math.min(w, h) * 0.39f, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.DESERT_OASIS_CITADEL -> {
                // 砂漠城塞・隊商宿営：オアシス泉＋城塞壁／天幕環
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#4414B8A6")
                val ox = w * (0.38f + (seed % 4) * 0.07f)
                canvas.drawOval(RectF(ox - dp(32f), h * 0.44f, ox + dp(32f), h * 0.62f), terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(2.5f)
                terrainPaint.color = Color.parseColor("#66D97706")
                canvas.drawRoundRect(RectF(w * 0.09f, h * 0.11f, w * 0.91f, h * 0.88f), dp(18f), dp(18f), terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FOREST_CANOPY_SANCTUARY -> {
                // 聖樹・森林都市：複数の大樹樹冠サークルと清流
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#2B22C55E")
                canvas.drawCircle(w * 0.50f, h * 0.24f, dp(42f), terrainPaint)
                canvas.drawCircle(w * 0.24f, h * 0.56f, dp(30f), terrainPaint)
                canvas.drawCircle(w * 0.77f, h * 0.58f, dp(32f), terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(5f)
                terrainPaint.color = Color.parseColor("#442DD4BF")
                canvas.drawLine(w * 0.15f, h * 0.18f, w * 0.85f, h * 0.86f, terrainPaint)
            }
            TownMapAndBuildingEngine.UrbanMapTheme.FORTRESS_FRONTIER_WALL -> {
                // 北壁要塞・城塞：北端の重厚な防衛城壁＋稜堡
                terrainPaint.style = Paint.Style.FILL
                terrainPaint.color = Color.parseColor("#55334155")
                canvas.drawRect(0f, 0f, w, h * 0.14f, terrainPaint)
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(3f)
                terrainPaint.color = Color.parseColor("#99EF4444")
                canvas.drawLine(0f, h * 0.14f, w, h * 0.14f, terrainPaint)
            }
            else -> {
                // 固有シードによる河川／湖／雪嶺稜線＋中央広場サークル
                terrainPaint.style = Paint.Style.STROKE
                terrainPaint.strokeWidth = dp(8f)
                terrainPaint.color = Color.parseColor("#3D38BDF8")
                val yStart = h * (0.20f + (seed % 5) * 0.11f)
                val yEnd = h * (0.75f - (seed % 4) * 0.10f)
                val p = Path().apply {
                    moveTo(0f, yStart)
                    quadTo(w * 0.52f, h * 0.50f, w, yEnd)
                }
                canvas.drawPath(p, terrainPaint)
                terrainPaint.strokeWidth = dp(1.8f)
                terrainPaint.color = Color.parseColor("#4494A3B8")
                canvas.drawCircle(w * 0.50f, h * 0.50f, dp(34f), terrainPaint)
            }
        }
    }

    private fun drawBuildingNode(
        canvas: Canvas,
        w: Float,
        h: Float,
        bld: TownMapAndBuildingEngine.TownBuilding,
        isSelected: Boolean
    ) {
        val cx = bld.mapX * w
        val cy = bld.mapY * h
        val r = if (isSelected) dp(16.5f) else dp(13.8f)

        if (isSelected) {
            pinPaint.style = Paint.Style.FILL
            pinPaint.color = Color.parseColor("#4438BDF8")
            canvas.drawCircle(cx, cy, r + dp(6.5f), pinPaint)
            pinStrokePaint.strokeWidth = dp(2.2f)
            pinStrokePaint.color = Color.parseColor("#38BDF8")
            canvas.drawCircle(cx, cy, r + dp(4f), pinStrokePaint)
        }

        // ピン本体
        pinPaint.style = Paint.Style.FILL
        pinPaint.color = Color.parseColor(bld.category.pinBgHex)
        canvas.drawCircle(cx, cy, r, pinPaint)

        pinStrokePaint.strokeWidth = dp(if (isSelected) 2.2f else 1.4f)
        pinStrokePaint.color = Color.parseColor(
            when {
                isSelected -> "#FDE047"
                bld.importantNpcs.isNotEmpty() -> "#F59E0B"
                else -> bld.category.pinBorderHex
            }
        )
        canvas.drawCircle(cx, cy, r, pinStrokePaint)

        // 建物絵文字
        iconTextPaint.textSize = sp(if (isSelected) 12.5f else 11f)
        iconTextPaint.color = Color.WHITE
        val iconY = cy - (iconTextPaint.descent() + iconTextPaint.ascent()) / 2f
        canvas.drawText(bld.icon, cx, iconY, iconTextPaint)

        // 右上の滞在人数バッジ（重要NPCがいる場合は金色★付き）
        val totalPeople = bld.importantNpcs.size + bld.residents.size
        if (totalPeople > 0) {
            val hasVip = bld.importantNpcs.isNotEmpty()
            val badgeStr = if (hasVip) "★$totalPeople" else "$totalPeople"
            badgeTextPaint.textSize = sp(8.2f)
            val bw = badgeTextPaint.measureText(badgeStr) + dp(7f)
            val bh = dp(13f)
            val bx = cx + r * 0.55f
            val by = cy - r - dp(2f)
            val bRect = RectF(bx, by, bx + bw, by + bh)
            pinPaint.color = Color.parseColor(if (hasVip) "#78350F" else "#1E293B")
            canvas.drawRoundRect(bRect, dp(6f), dp(6f), pinPaint)
            pinStrokePaint.strokeWidth = dp(0.9f)
            pinStrokePaint.color = Color.parseColor(if (hasVip) "#FBBF24" else "#64748B")
            canvas.drawRoundRect(bRect, dp(6f), dp(6f), pinStrokePaint)
            badgeTextPaint.color = Color.parseColor(if (hasVip) "#FEF08A" else "#E2E8F0")
            val byText = bRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
            canvas.drawText(badgeStr, bRect.centerX(), byText, badgeTextPaint)
        }

        // 下部建物ラベルピル
        labelTextPaint.textSize = sp(if (isSelected) 9.6f else 8.8f)
        val lbl = if (isSelected) "🚪${bld.shortMapLabel}" else bld.shortMapLabel
        val tw = labelTextPaint.measureText(lbl) + dp(9f)
        val th = dp(14.5f)
        val lx = (cx - tw / 2f).coerceIn(dp(3f), w - tw - dp(3f))
        val ly = (cy + r + dp(2.5f)).coerceAtMost(h - th - dp(3f))
        val lRect = RectF(lx, ly, lx + tw, ly + th)

        pinPaint.color = Color.parseColor(if (isSelected) "#E60C4A6E" else "#CC0F172A")
        canvas.drawRoundRect(lRect, dp(5f), dp(5f), pinPaint)
        if (isSelected) {
            pinStrokePaint.strokeWidth = dp(1f)
            pinStrokePaint.color = Color.parseColor("#38BDF8")
            canvas.drawRoundRect(lRect, dp(5f), dp(5f), pinStrokePaint)
        }
        labelTextPaint.color = Color.parseColor(if (isSelected) "#FEF08A" else "#F1F5F9")
        val lyText = lRect.centerY() - (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
        canvas.drawText(lbl, lRect.centerX(), lyText, labelTextPaint)

        // タップ判定領域（ピン＋ラベル全体）
        val hitRect = RectF(
            minOf(cx - r - dp(8f), lRect.left),
            cy - r - dp(8f),
            maxOf(cx + r + dp(12f), lRect.right),
            lRect.bottom + dp(4f)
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
            // ピン中心との距離が最も近いタップ対象を優先選択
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

    override fun performClick(): Boolean {
        return super.performClick()
    }
}
