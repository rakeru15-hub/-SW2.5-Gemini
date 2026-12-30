package com.example.sw25floating.scenario

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * ダンジョン探索ビジュアルマップ（〈欠片喰らい〉地下1階〜B2F ／ 入門街区の枯れた迷宮 対応）
 * - ピンチズーム＆ドラッグスクロール、タップによる隣接部屋・扉の調査/移動に対応
 * - 「白地図（200G）」所持時は未踏部屋の配置と部屋名を破線表示、未所持時はオートマッピング（隣接部屋のみ「?」表示）
 */
class DungeonMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var floorSpec: DungeonFloorSpec? = null
        set(value) {
            field = value
            invalidate()
        }

    var currentRoomId: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var visitedRooms: Set<String> = emptySet()
    var clearedRooms: Set<String> = emptySet()
    var unlockedDoors: Set<String> = emptySet()
    var discoveredSecrets: Set<String> = emptySet()
    var hasWhiteMap: Boolean = false

    var onRoomTapped: ((DungeonRoomNode) -> Unit)? = null

    private var scaleFactor = 1.05f
    private var panX = 0f
    private var panY = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0B1120")
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#162033")
        strokeWidth = 1.5f
    }
    private val edgeVisitedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        strokeWidth = 7f
        style = Paint.Style.STROKE
    }
    private val edgeLockedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        strokeWidth = 6f
        style = Paint.Style.STROKE
    }
    private val edgeFogPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        strokeWidth = 4f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val roomFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val roomStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    private val roomDashStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.parseColor("#475569")
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val textCodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val textSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = 18f
        textAlign = Paint.Align.CENTER
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        style = Paint.Style.FILL
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FBBF24")
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val partyRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    private data class RenderedNodeHit(val node: DungeonRoomNode, val cx: Float, val cy: Float, val radius: Float)
    private val renderedHits = mutableListOf<RenderedNodeHit>()

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(0.75f, 2.8f)
            clampPan()
            invalidate()
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            panX -= distanceX
            panY -= distanceY
            clampPan()
            invalidate()
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val hit = renderedHits.minByOrNull { hypot((e.x - it.cx).toDouble(), (e.y - it.cy).toDouble()) }
            if (hit != null && hypot((e.x - hit.cx).toDouble(), (e.y - hit.cy).toDouble()) <= hit.radius * 1.35) {
                onRoomTapped?.invoke(hit.node)
                return true
            }
            return false
        }
    })

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    fun focusOnRoom(roomId: String) {
        val spec = floorSpec ?: return
        val target = spec.rooms.firstOrNull { it.id == roomId } ?: return
        if (width <= 0 || height <= 0) return
        val pad = 42f
        val availW = (width - pad * 2).coerceAtLeast(100f)
        val availH = (height - pad * 2).coerceAtLeast(100f)
        val baseX = pad + (target.xNorm / 1000f) * availW
        val baseY = pad + (target.yNorm / 1000f) * availH
        panX = (width / 2f) - baseX * scaleFactor
        panY = (height / 2f) - baseY * scaleFactor
        clampPan()
        invalidate()
    }

    fun resetOverview() {
        scaleFactor = 1.0f
        panX = 0f
        panY = 0f
        invalidate()
    }

    private fun clampPan() {
        if (width <= 0 || height <= 0) return
        val maxOffX = width * max(0.35f, scaleFactor - 0.65f)
        val maxOffY = height * max(0.35f, scaleFactor - 0.65f)
        panX = panX.coerceIn(-maxOffX, maxOffX)
        panY = panY.coerceIn(-maxOffY, maxOffY)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 背景グリッド
        val step = 48f
        var gx = 0f
        while (gx < width) {
            canvas.drawLine(gx, 0f, gx, height.toFloat(), gridPaint)
            gx += step
        }
        var gy = 0f
        while (gy < height) {
            canvas.drawLine(0f, gy, width.toFloat(), gy, gridPaint)
            gy += step
        }

        val spec = floorSpec ?: return
        renderedHits.clear()

        val pad = 42f
        val availW = (width - pad * 2).coerceAtLeast(100f)
        val availH = (height - pad * 2).coerceAtLeast(100f)

        fun toScreenX(xNorm: Int): Float = (pad + (xNorm / 1000f) * availW) * scaleFactor + panX
        fun toScreenY(yNorm: Int): Float = (pad + (yNorm / 1000f) * availH) * scaleFactor + panY

        val roomById = spec.rooms.associateBy { it.id }

        // 隣接既知判定（訪問済み部屋の隣はオートマッピングで存在が見える）
        val adjacentKnown = HashSet<String>()
        for (edge in spec.edges) {
            if (edge.isSecretEdge && edge.id !in discoveredSecrets) continue
            if (edge.fromRoomId in visitedRooms) adjacentKnown.add(edge.toRoomId)
            if (edge.toRoomId in visitedRooms) adjacentKnown.add(edge.fromRoomId)
        }

        fun isRoomVisible(room: DungeonRoomNode): Boolean {
            if (room.id == currentRoomId || room.id in visitedRooms) return true
            if (room.isSecretUntilFound && room.id !in discoveredSecrets) return false
            return hasWhiteMap || room.id in adjacentKnown
        }

        // 1. 通路・扉エッジ描画
        for (edge in spec.edges) {
            if (edge.isSecretEdge && edge.id !in discoveredSecrets) continue
            val r1 = roomById[edge.fromRoomId] ?: continue
            val r2 = roomById[edge.toRoomId] ?: continue
            if (!isRoomVisible(r1) || !isRoomVisible(r2)) continue

            val x1 = toScreenX(r1.xNorm)
            val y1 = toScreenY(r1.yNorm)
            val x2 = toScreenX(r2.xNorm)
            val y2 = toScreenY(r2.yNorm)

            val bothVisited = r1.id in visitedRooms && r2.id in visitedRooms
            val isUnlocked = edge.lockKind == DoorLockKind.NONE || edge.id in unlockedDoors
            val linePaint = when {
                !isUnlocked -> edgeLockedPaint
                bothVisited -> edgeVisitedPaint
                else -> edgeFogPaint
            }
            canvas.drawLine(x1, y1, x2, y2, linePaint)

            // 扉・罠バッジ
            val badgeTxt = when {
                edge.id in unlockedDoors && edge.lockKind != DoorLockKind.NONE && edge.lockKind != DoorLockKind.PITFALL_HAZARD -> "🔓"
                edge.lockKind != DoorLockKind.NONE -> edge.lockKind.badge
                else -> ""
            }
            if (badgeTxt.isNotEmpty()) {
                val mx = (x1 + x2) / 2f
                val my = (y1 + y2) / 2f
                val bw = max(36f, badgeTextPaint.measureText(badgeTxt) + 14f)
                val rect = RectF(mx - bw / 2f, my - 13f, mx + bw / 2f, my + 13f)
                canvas.drawRoundRect(rect, 8f, 8f, badgeBgPaint)
                badgeTextPaint.color = if (edge.id in unlockedDoors) Color.parseColor("#34D399") else Color.parseColor("#FBBF24")
                canvas.drawText(badgeTxt, mx, my + 5.5f, badgeTextPaint)
            }
        }

        // 2. 部屋ノード描画
        val boxHalfW = min(56f, max(36f, width / 17f)) * scaleFactor.coerceIn(0.85f, 1.35f)
        val boxHalfH = boxHalfW * 0.66f

        for (room in spec.rooms) {
            if (!isRoomVisible(room)) continue
            val cx = toScreenX(room.xNorm)
            val cy = toScreenY(room.yNorm)
            val visited = room.id in visitedRooms || room.id == currentRoomId
            val cleared = room.id in clearedRooms
            val isHere = room.id == currentRoomId

            val rect = RectF(cx - boxHalfW, cy - boxHalfH, cx + boxHalfW, cy + boxHalfH)
            renderedHits.add(RenderedNodeHit(room, cx, cy, max(boxHalfW, boxHalfH)))

            roomFillPaint.color = when {
                isHere -> Color.parseColor("#0C4A6E")
                cleared -> Color.parseColor("#064E3B")
                visited -> Color.parseColor("#1E293B")
                else -> Color.parseColor("#0F172A")
            }
            canvas.drawRoundRect(rect, 12f, 12f, roomFillPaint)

            if (visited) {
                roomStrokePaint.color = when {
                    isHere -> Color.parseColor("#38BDF8")
                    cleared -> Color.parseColor("#10B981")
                    else -> Color.parseColor("#94A3B8")
                }
                canvas.drawRoundRect(rect, 12f, 12f, roomStrokePaint)
            } else {
                canvas.drawRoundRect(rect, 12f, 12f, roomDashStrokePaint)
            }

            if (isHere) {
                val outer = RectF(rect.left - 5f, rect.top - 5f, rect.right + 5f, rect.bottom + 5f)
                canvas.drawRoundRect(outer, 15f, 15f, partyRingPaint)
            }

            val topLabel = when {
                isHere -> "📍${room.code}"
                visited || hasWhiteMap -> "${room.icon}${room.code}"
                else -> "？ (${room.code})"
            }
            textCodePaint.textSize = 20f * scaleFactor.coerceIn(0.85f, 1.25f)
            textCodePaint.color = if (visited) Color.WHITE else Color.parseColor("#94A3B8")
            canvas.drawText(topLabel, cx, cy - 1f, textCodePaint)

            val subName = if (visited || hasWhiteMap) room.name.take(6) else "未踏"
            textSubPaint.textSize = 14.5f * scaleFactor.coerceIn(0.85f, 1.25f)
            textSubPaint.color = if (isHere) Color.parseColor("#7DD3FC") else Color.parseColor("#94A3B8")
            canvas.drawText(subName, cx, cy + boxHalfH - 6f, textSubPaint)
        }
    }
}
