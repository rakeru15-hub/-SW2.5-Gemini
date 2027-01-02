package com.example.sw25floating.world

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.data.DataPackInfo
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldMacroRegion
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.data.WorldRoute
import com.example.sw25floating.scenario.GmScenarioActivity
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.scenario.ViceCityCampaignEngine
import com.example.sw25floating.ui.ModernLogAndDailyLifeUiHelper
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.NumberFormat
import java.util.Locale
import java.util.PriorityQueue
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * ワールドマップ＆都市間移動 現代的トランジットナビゲーター＆BottomSheet統合UIヘルパー (v27)
 * - 全52拠点リアルタイム検索・フィルタ・所要時間/運賃比較つき「目的地エクスプローラー」BottomSheet
 * - RaxiaMapView の発光ルート描画と連動するインメモリ最短経路ソルバー
 * - 到着予定日時・午前06:00跨ぎ移動中生活費プレビュー・視覚的乗継タイムライン付きルートチケットカード
 * - 出発前チケット確認・ビスクーネ河検問・道中遭遇戦・オーロラ前兆・到着シナリオ・拡張パック管理のモダンBottomSheet群
 */
object WorldTravelUiHelper {

    data class QuickRoutePreview(
        val destinationId: String,
        val isCurrentLocation: Boolean,
        val reachable: Boolean,
        val isDirect: Boolean,
        val hopCount: Int,
        val minHours: Int,
        val minPartyCost: Int,
        val primaryMode: String,
        val pathNodeIds: List<String>
    ) {
        fun modeIcon(): String = WorldRoute.modeIcon(primaryMode)
        fun modeLabel(): String = WorldRoute.modeLabel(primaryMode)

        fun durationShort(): String {
            return if (minHours < 24) {
                "${minHours}時間"
            } else {
                val d = minHours / 24
                val r = minHours % 24
                if (r == 0) "${d}日" else "${d}日${r}時間"
            }
        }

        fun summaryBadge(fmtNum: (Int) -> String): String {
            if (isCurrentLocation) return "📍 現在滞在中の拠点"
            if (!reachable) return "🛩 飛空船チャーター等で到達可"
            val hopLabel = if (isDirect) "⚡ 直通 ${modeIcon()}" else "🧭 ${hopCount - 1}回乗継"
            val costLabel = if (minPartyCost <= 0) "0G" else "計${fmtNum(minPartyCost)}G〜"
            return "$hopLabel 最短${durationShort()} ／ $costLabel"
        }
    }

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpF(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun roundedBg(
        ctx: Context,
        fillHex: String,
        strokeHex: String? = null,
        radiusDp: Int = 14,
        strokeDp: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpF(ctx, radiusDp.toFloat())
        setColor(Color.parseColor(fillHex))
        if (!strokeHex.isNullOrBlank() && strokeDp > 0) {
            setStroke(dp(ctx, strokeDp), Color.parseColor(strokeHex))
        }
    }

    private fun makePill(
        ctx: Context,
        textVal: String,
        bgHex: String,
        fgHex: String,
        strokeHex: String? = null,
        marginEndDp: Int = 5,
        textSizeSp: Float = 10f
    ): TextView = TextView(ctx).apply {
        text = textVal
        textSize = textSizeSp
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor(fgHex))
        background = roundedBg(ctx, bgHex, strokeHex, radiusDp = 999, strokeDp = if (strokeHex != null) 1 else 0)
        setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { if (marginEndDp > 0) marginEnd = dp(ctx, marginEndDp) }
    }

    private fun makeMetricTile(
        ctx: Context,
        label: String,
        value: String,
        valueHex: String,
        subCaption: String = "",
        marginEndDp: Int = 6
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBg(ctx, "#0F172A", "#1E293B", radiusDp = 10, strokeDp = 1)
        setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (marginEndDp > 0) marginEnd = dp(ctx, marginEndDp)
        }
        addView(TextView(ctx).apply {
            text = label
            textSize = 9.5f
            setTextColor(Color.parseColor("#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        addView(TextView(ctx).apply {
            text = value
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(valueHex))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(ctx, 1), 0, 0)
        })
        if (subCaption.isNotBlank()) {
            addView(TextView(ctx).apply {
                text = subCaption
                textSize = 9.2f
                setTextColor(Color.parseColor("#64748B"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
    }

    private fun createModernBottomSheet(
        ctx: Context,
        scrollable: Boolean = true
    ): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 20, strokeDp = 1)
            setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 22))
        }
        // ドラッグハンドル
        root.addView(View(ctx).apply {
            background = roundedBg(ctx, "#475569", null, radiusDp = 999, strokeDp = 0)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 12)
            }
        })

        val contentView: View = if (scrollable) {
            ScrollView(ctx).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isFillViewport = true
                addView(root)
            }
        } else {
            root
        }

        dialog.setContentView(contentView)
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT)
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog to root
    }

    fun regionTypeBadgeInfo(regionType: String): Triple<String, String, String> = when (regionType) {
        "capital" -> Triple("👑 首都", "#422006", "#FDE68A")
        "city" -> Triple("🏙 大都市", "#172554", "#93C5FD")
        "fort" -> Triple("🏰 城塞・砦", "#1E293B", "#CBD5E1")
        "floating" -> Triple("🌟 浮遊都市", "#083344", "#67E8F9")
        "abyss" -> Triple("🕳 奈落・魔域", "#3B0764", "#F0ABFC")
        "labyrinth" -> Triple("🏛 迷宮", "#3B0764", "#E9D5FF")
        "ruin", "wilderness" -> Triple("⛺ 遺跡・辺境", "#450A0A", "#FCA5A5")
        "arena" -> Triple("🏟 闘技都市", "#431407", "#FDBA74")
        else -> Triple("🏘 街・拠点", "#0F172A", "#E2E8F0")
    }

    fun parseMinRecommendedLv(lvStr: String): Int {
        val m = Regex("""\d+""").find(lvStr)
        return m?.value?.toIntOrNull() ?: 1
    }

    // =========================================================================
    // 1. 高速インメモリ最短経路＆直通/乗継サマリー算出（マップ発光ライン＆目的地比較共用）
    // =========================================================================
    fun computeQuickRouteMap(
        allRegions: List<WorldRegion>,
        allRoutes: List<WorldRoute>,
        fromRegionId: String,
        partySize: Int
    ): Map<String, QuickRoutePreview> {
        val pSize = partySize.coerceAtLeast(1)
        val adj = HashMap<String, MutableList<Pair<String, WorldRoute>>>()
        val directByTarget = HashMap<String, MutableList<WorldRoute>>()

        for (rt in allRoutes) {
            if (rt.transportMode == "airship_charter") continue
            adj.getOrPut(rt.fromRegionId) { mutableListOf() }.add(rt.toRegionId to rt)
            if (rt.fromRegionId == fromRegionId) {
                directByTarget.getOrPut(rt.toRegionId) { mutableListOf() }.add(rt)
            }
            if (rt.bidirectional) {
                adj.getOrPut(rt.toRegionId) { mutableListOf() }.add(rt.fromRegionId to rt)
                if (rt.toRegionId == fromRegionId) {
                    directByTarget.getOrPut(rt.fromRegionId) { mutableListOf() }.add(rt)
                }
            }
        }

        val distWeight = HashMap<String, Long>()
        val prevNode = HashMap<String, String>()
        val prevEdge = HashMap<String, WorldRoute>()
        val pq = PriorityQueue<Pair<String, Long>>(compareBy { it.second })

        distWeight[fromRegionId] = 0L
        pq.add(fromRegionId to 0L)

        while (pq.isNotEmpty()) {
            val (u, w) = pq.poll() ?: break
            if (w > (distWeight[u] ?: Long.MAX_VALUE)) continue
            for ((v, rt) in adj[u].orEmpty()) {
                val cost = RaxiaWorldRepository.calcRoutePartyCost(rt, pSize)
                val edgeW = rt.hours.toLong() * 100L + (cost / 50).toLong() + 5L
                val nw = w + edgeW.coerceAtLeast(1L)
                if (nw < (distWeight[v] ?: Long.MAX_VALUE)) {
                    distWeight[v] = nw
                    prevNode[v] = u
                    prevEdge[v] = rt
                    pq.add(v to nw)
                }
            }
        }

        val out = HashMap<String, QuickRoutePreview>(allRegions.size)
        for (reg in allRegions) {
            if (reg.id == fromRegionId) {
                out[reg.id] = QuickRoutePreview(
                    destinationId = reg.id,
                    isCurrentLocation = true,
                    reachable = true,
                    isDirect = true,
                    hopCount = 0,
                    minHours = 0,
                    minPartyCost = 0,
                    primaryMode = "walk",
                    pathNodeIds = listOf(fromRegionId)
                )
                continue
            }

            val directs = directByTarget[reg.id].orEmpty()
            if (directs.isNotEmpty()) {
                val fastestDirect = directs.minByOrNull { it.hours } ?: directs.first()
                val cheapestCost = directs.minOf { RaxiaWorldRepository.calcRoutePartyCost(it, pSize) }
                out[reg.id] = QuickRoutePreview(
                    destinationId = reg.id,
                    isCurrentLocation = false,
                    reachable = true,
                    isDirect = true,
                    hopCount = 1,
                    minHours = fastestDirect.hours,
                    minPartyCost = cheapestCost,
                    primaryMode = fastestDirect.transportMode,
                    pathNodeIds = listOf(fromRegionId, reg.id)
                )
                continue
            }

            if (reg.id in prevNode) {
                val nodes = ArrayList<String>()
                var totalH = 0
                var totalCost = 0
                var firstMode = "stagecoach"
                var cur = reg.id
                var guard = 0
                while (cur != fromRegionId && guard < 32) {
                    nodes.add(cur)
                    val edge = prevEdge[cur] ?: break
                    val p = prevNode[cur] ?: break
                    totalH += edge.hours
                    totalCost += RaxiaWorldRepository.calcRoutePartyCost(edge, pSize)
                    firstMode = edge.transportMode
                    cur = p
                    guard++
                }
                nodes.add(fromRegionId)
                nodes.reverse()
                out[reg.id] = QuickRoutePreview(
                    destinationId = reg.id,
                    isCurrentLocation = false,
                    reachable = true,
                    isDirect = nodes.size <= 2,
                    hopCount = (nodes.size - 1).coerceAtLeast(1),
                    minHours = totalH,
                    minPartyCost = totalCost,
                    primaryMode = firstMode,
                    pathNodeIds = nodes
                )
            } else {
                out[reg.id] = QuickRoutePreview(
                    destinationId = reg.id,
                    isCurrentLocation = false,
                    reachable = false,
                    isDirect = false,
                    hopCount = 0,
                    minHours = 999,
                    minPartyCost = 20000,
                    primaryMode = "airship_charter",
                    pathNodeIds = listOf(fromRegionId, reg.id)
                )
            }
        }
        return out
    }

    // =========================================================================
    // 2. 検索・フィルタ・比較対応「目的地エクスプローラー」BottomSheet
    // =========================================================================
    fun showDestinationExplorerBottomSheet(
        ctx: Context,
        db: Sw25Database,
        currentPartyRegion: WorldRegion,
        selectedRegionId: String,
        allRegions: List<WorldRegion>,
        macroRegions: List<WorldMacroRegion>,
        allRoutes: List<WorldRoute>,
        initialMacroFilterId: String = "",
        onRegionPicked: (WorldRegion) -> Unit
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx)
        val pSize = party.size.coerceAtLeast(1)
        val routePreviews = computeQuickRouteMap(allRegions, allRoutes, currentPartyRegion.id, pSize)
        val macroNameMap = macroRegions.associateBy({ it.id }, { it.name })
        val activeAbyssIds = RaxiaWorldRepository.loadActiveShallowAbysses(ctx)
            .values.filter { it.stage < 3 }.map { it.regionId }.toSet()
        val schoolsByRegion = allRegions.associate { r ->
            r.id to MartialSchoolCatalog.schoolsAvailableInRegion(db, r.id)
        }
        val scenariosByRegion = allRegions.associate { r ->
            r.id to ScenarioSaveRepository.listScenariosForRegion(db, r.id)
        }

        val (dialog, root) = createModernBottomSheet(ctx, scrollable = false)
        val screenH = ctx.resources.displayMetrics.heightPixels
        root.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (screenH * 0.86f).toInt()
        )

        // ヘッダー行
        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(ctx).apply {
            text = "🧭 目的地エクスプローラー"
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(ctx).apply {
            text = "現在地: ${currentPartyRegion.name.substringBefore("（")} ｜ 全${allRegions.size}拠点の所要時間・運賃を比較"
            textSize = 10.8f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 2), 0, 0)
        })
        headerRow.addView(titleCol)
        headerRow.addView(TextView(ctx).apply {
            text = "閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = roundedBg(ctx, "#1E293B", "#334155", radiusDp = 999, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headerRow)

        // 検索バー
        var searchQuery = ""
        var scopeMode = "all" // "all" | "direct" | "school" | "scenario" | "abyss"
        var macroFilter = initialMacroFilterId
        var sortMode = 0 // 0:所要時間順, 1:運賃順, 2:推奨Lv順

        val searchBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(ctx, "#131C31", "#334155", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 10) }
        }
        searchBox.addView(TextView(ctx).apply {
            text = "🔍"
            textSize = 13f
            setPadding(0, 0, dp(ctx, 8), 0)
        })
        val etSearch = EditText(ctx).apply {
            hint = "都市名・地方・流派・特産タグで検索..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 12.5f
            background = null
            isSingleLine = true
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnClearSearch = TextView(ctx).apply {
            text = "✕"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4))
            visibility = View.GONE
            setOnClickListener { etSearch.setText("") }
        }
        searchBox.addView(etSearch)
        searchBox.addView(btnClearSearch)
        root.addView(searchBox)

        // スコープ＆地方ピルコンテナ
        val scopeScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        }
        val scopeRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        scopeScroll.addView(scopeRow)
        root.addView(scopeScroll)

        val macroScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
        }
        val macroRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        macroScroll.addView(macroRow)
        root.addView(macroScroll)

        // 件数＆並び替えバー
        val sortBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(ctx, 8)
                bottomMargin = dp(ctx, 6)
            }
        }
        val tvResultCount = TextView(ctx).apply {
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sortChipsBox = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        sortBar.addView(tvResultCount)
        sortBar.addView(sortChipsBox)
        root.addView(sortBar)

        // リストスクロール領域
        val listScroll = ScrollView(ctx).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val listContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(ctx, 16))
        }
        listScroll.addView(listContainer)
        root.addView(listScroll)

        fun rebuildFilterAndList() {
            // 1. スコープピル再構築
            scopeRow.removeAllViews()
            val scopes = listOf(
                "all" to "🌍 すべて",
                "direct" to "⚡ 直通便あり",
                "school" to "🥋 流派拠点",
                "scenario" to "🎭 物語舞台",
                "abyss" to "🟣 魔域・奈落"
            )
            for ((key, label) in scopes) {
                val active = scopeMode == key
                scopeRow.addView(TextView(ctx).apply {
                    text = label
                    textSize = 10.8f
                    setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#94A3B8"))
                    background = roundedBg(
                        ctx,
                        if (active) "#0284C7" else "#131C31",
                        if (active) "#38BDF8" else "#26334D",
                        radiusDp = 999,
                        strokeDp = 1
                    )
                    setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(ctx, 5) }
                    setOnClickListener {
                        scopeMode = key
                        rebuildFilterAndList()
                    }
                })
            }

            // 2. 地方ピル再構築
            macroRow.removeAllViews()
            val macroItems = listOf("" to "全地方") + macroRegions.map { m ->
                m.id to m.name.removeSuffix("地方").removePrefix("“帰らずの大地”")
            }
            for ((mId, label) in macroItems) {
                val active = macroFilter == mId
                macroRow.addView(TextView(ctx).apply {
                    text = label
                    textSize = 10.5f
                    setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (active) "#FDE68A" else "#94A3B8"))
                    background = roundedBg(
                        ctx,
                        if (active) "#1E3A8A" else "#0F172A",
                        if (active) "#60A5FA" else "#1E293B",
                        radiusDp = 999,
                        strokeDp = 1
                    )
                    setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(ctx, 5) }
                    setOnClickListener {
                        macroFilter = mId
                        rebuildFilterAndList()
                    }
                })
            }

            // 3. ソートチップ再構築
            sortChipsBox.removeAllViews()
            val sorts = listOf("⏱ 時間順", "💰 運賃順", "⚔ Lv順")
            sorts.forEachIndexed { idx, sLbl ->
                val active = sortMode == idx
                sortChipsBox.addView(TextView(ctx).apply {
                    text = sLbl
                    textSize = 10f
                    setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (active) "#38BDF8" else "#64748B"))
                    background = roundedBg(
                        ctx,
                        if (active) "#0C4A6E" else "#0F172A",
                        if (active) "#0284C7" else "#1E293B",
                        radiusDp = 8,
                        strokeDp = 1
                    )
                    setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { if (idx < sorts.lastIndex) marginEnd = dp(ctx, 4) }
                    setOnClickListener {
                        sortMode = idx
                        rebuildFilterAndList()
                    }
                })
            }

            // 4. フィルタリング＆ソート
            val q = searchQuery.trim().lowercase(Locale.JAPAN)
            val filtered = allRegions.filter { r ->
                if (macroFilter.isNotBlank() && r.macroRegionId != macroFilter) return@filter false
                val pv = routePreviews[r.id]
                val schools = schoolsByRegion[r.id].orEmpty()
                val scenarios = scenariosByRegion[r.id].orEmpty()
                when (scopeMode) {
                    "direct" -> if (pv == null || !pv.isDirect || pv.isCurrentLocation) return@filter false
                    "school" -> if (schools.isEmpty()) return@filter false
                    "scenario" -> if (scenarios.isEmpty()) return@filter false
                    "abyss" -> if (r.id !in activeAbyssIds && r.regionType !in setOf("abyss", "labyrinth")) return@filter false
                }
                if (q.isNotEmpty()) {
                    val mName = macroNameMap[r.macroRegionId].orEmpty()
                    val schoolNames = schools.joinToString(" ") { it.name }
                    val scenNames = scenarios.joinToString(" ") { it.title }
                    val blob = "${r.fullTitle} ${r.name} $mName ${r.recommendedLv} ${r.tags.joinToString(" ")} $schoolNames $scenNames ${r.description}".lowercase(Locale.JAPAN)
                    if (!blob.contains(q)) return@filter false
                }
                true
            }.sortedWith(
                Comparator { a, b ->
                    // 現在地は常に最上段
                    if (a.id == currentPartyRegion.id && b.id != currentPartyRegion.id) return@Comparator -1
                    if (b.id == currentPartyRegion.id && a.id != currentPartyRegion.id) return@Comparator 1
                    when (sortMode) {
                        1 -> compareValuesBy(
                            a,
                            b,
                            { routePreviews[it.id]?.minPartyCost ?: Int.MAX_VALUE },
                            { routePreviews[it.id]?.minHours ?: Int.MAX_VALUE }
                        )
                        2 -> compareValuesBy(
                            a,
                            b,
                            { parseMinRecommendedLv(it.recommendedLv) },
                            { routePreviews[it.id]?.minHours ?: Int.MAX_VALUE }
                        )
                        else -> compareValuesBy(
                            a,
                            b,
                            { if (routePreviews[it.id]?.isDirect == true) 0 else 1 },
                            { routePreviews[it.id]?.minHours ?: Int.MAX_VALUE }
                        )
                    }
                }
            )

            tvResultCount.text = "候補 ${filtered.size} 拠点"
            listContainer.removeAllViews()

            if (filtered.isEmpty()) {
                listContainer.addView(TextView(ctx).apply {
                    text = "条件に一致する拠点が見つかりませんでした。検索語や地方フィルタを解除してお試しください。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    background = roundedBg(ctx, "#131C31", "#1E293B", radiusDp = 12, strokeDp = 1)
                    setPadding(dp(ctx, 14), dp(ctx, 14), dp(ctx, 14), dp(ctx, 14))
                })
                return
            }

            for (reg in filtered) {
                val isCur = reg.id == currentPartyRegion.id
                val isSel = reg.id == selectedRegionId
                val pv = routePreviews[reg.id]
                val schools = schoolsByRegion[reg.id].orEmpty()
                val scenarios = scenariosByRegion[reg.id].orEmpty()
                val hasAbyss = reg.id in activeAbyssIds || reg.regionType == "abyss"
                val (typeLabel, typeBg, typeFg) = regionTypeBadgeInfo(reg.regionType)
                val macroShort = (macroNameMap[reg.macroRegionId] ?: reg.macroRegionId)
                    .removeSuffix("地方").removePrefix("“帰らずの大地”")

                val cardStroke = when {
                    isCur -> "#10B981"
                    isSel -> "#F59E0B"
                    pv?.isDirect == true -> "#0284C7"
                    else -> "#1E293B"
                }
                val cardFill = when {
                    isCur -> "#08221D"
                    isSel -> "#1E1B12"
                    else -> "#131C31"
                }

                val itemCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundedBg(ctx, cardFill, cardStroke, radiusDp = 13, strokeDp = if (isCur || isSel) 2 else 1)
                    setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(ctx, 7) }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dialog.dismiss()
                        onRegionPicked(reg)
                    }
                }

                val topBadgeRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topBadgeRow.addView(makePill(ctx, typeLabel, typeBg, typeFg))
                topBadgeRow.addView(makePill(ctx, macroShort, "#1E293B", "#CBD5E1"))
                topBadgeRow.addView(makePill(ctx, "推奨Lv.${reg.recommendedLv}", "#172554", "#BAE6FD"))
                topBadgeRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                if (isCur) {
                    topBadgeRow.addView(makePill(ctx, "📍 現在地", "#064E3B", "#6EE7B7", "#10B981", marginEndDp = 0))
                } else if (pv != null) {
                    val hopTxt = when {
                        pv.isDirect -> "⚡ 直通"
                        pv.reachable -> "🧭 ${pv.hopCount - 1}回乗継"
                        else -> "🛩 空路貸切"
                    }
                    val hopBg = if (pv.isDirect) "#0C4A6E" else "#1E293B"
                    val hopFg = if (pv.isDirect) "#7DD3FC" else "#FDE68A"
                    topBadgeRow.addView(makePill(ctx, hopTxt, hopBg, hopFg, marginEndDp = 0))
                }
                itemCard.addView(topBadgeRow)

                itemCard.addView(TextView(ctx).apply {
                    text = reg.fullTitle
                    textSize = 14.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(0, dp(ctx, 5), 0, dp(ctx, 3))
                })

                // 特徴バッジ（流派・シナリオ・魔域・守りの剣）
                val featureRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val swordBadge = when (reg.hasDefenseSword) {
                    1 -> Triple("🛡 守りの剣", "#064E3B", "#A7F3D0")
                    2 -> Triple("⚠ 一部圏外", "#422006", "#FDE68A")
                    else -> Triple("☠ 剣圏外", "#450A0A", "#FCA5A5")
                }
                featureRow.addView(makePill(ctx, swordBadge.first, swordBadge.second, swordBadge.third, textSizeSp = 9.5f))
                if (schools.isNotEmpty()) {
                    featureRow.addView(makePill(ctx, "🥋 流派 ${schools.size}", "#3B0764", "#E9D5FF", textSizeSp = 9.5f))
                }
                if (scenarios.isNotEmpty()) {
                    featureRow.addView(makePill(ctx, "🎭 物語 ${scenarios.size}", "#312E81", "#C7D2FE", textSizeSp = 9.5f))
                }
                if (hasAbyss) {
                    featureRow.addView(makePill(ctx, "🟣 魔域反応", "#4A044E", "#F5D0FE", marginEndDp = 0, textSizeSp = 9.5f))
                }
                itemCard.addView(featureRow)

                // 下段：所要時間・運賃プレビューバー
                val bottomBar = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 8, strokeDp = 1)
                    setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 6) }
                }
                bottomBar.addView(TextView(ctx).apply {
                    text = pv?.summaryBadge(::fmtNum) ?: ""
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (isCur) "#6EE7B7" else "#BAE6FD"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                bottomBar.addView(TextView(ctx).apply {
                    text = if (isCur) "滞在中" else "ルートを見る ➔"
                    textSize = 10.8f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (isCur) "#94A3B8" else "#38BDF8"))
                })
                itemCard.addView(bottomBar)

                listContainer.addView(itemCard)
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString().orEmpty()
                btnClearSearch.visibility = if (searchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                rebuildFilterAndList()
            }
        })

        rebuildFilterAndList()
        dialog.show()
    }

    // =========================================================================
    // 3. 現代的「🚂 移動」セクション描画（MainActivity 現在地タブ ＆ WorldMapActivity 共通）
    // =========================================================================
    fun renderModernTravelSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        targetRegion: WorldRegion,
        currentPartyRegion: WorldRegion,
        allRegions: List<WorldRegion>,
        macroRegions: List<WorldMacroRegion>,
        allRoutes: List<WorldRoute>,
        state: TownHubUiHelper.State,
        onRefresh: () -> Unit,
        onOpenOrFocusMap: ((String) -> Unit)? = null
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx)
        val pSize = party.size.coerceAtLeast(1)
        val totalGold = party.sumOf { it.money }
        val splitMode = RaxiaWorldRepository.isSplitFareEnabled(ctx)
        val currentCal = RaxiaWorldRepository.loadCalendar(ctx)
        val rationDays = RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1d", "保存食（1日分）") +
            RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1w", "保存食（1週間分）") * 7
        val capsules = RaxiaWorldRepository.countPartyItem(party, "gear_dx_nutrition_capsule", "栄養カプセル")
        val hasActiveMount = party.any { it.mountConfig.enabled && it.mountConfig.mountId.isNotBlank() }
        val isTargetingRemote = targetRegion.id != currentPartyRegion.id
        val macroNameMap = macroRegions.associateBy({ it.id }, { it.name })

        // ---------------------------------------------------------------------
        // Card 1: 出発地 ➔ 目的地 トランジット・ナビゲーター・ヒーローカード
        // ---------------------------------------------------------------------
        val navCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#111A2E", "#1E3A8A", radiusDp = 16, strokeDp = 1)
            setPadding(dp(ctx, 13), dp(ctx, 12), dp(ctx, 13), dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }

        val topStatusRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topStatusRow.addView(makePill(ctx, "🧭 ラクシア広域移動プランナー", "#172554", "#7DD3FC", "#0284C7"))
        topStatusRow.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        topStatusRow.addView(TextView(ctx).apply {
            text = currentCal.formatDisplay()
            textSize = 10.2f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        navCard.addView(topStatusRow)

        // 出発 ➔ 到着 ルートボックス
        val routeEndpointsBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        }

        val depRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        depRow.addView(makePill(ctx, "出発", "#064E3B", "#6EE7B7", "#10B981"))
        depRow.addView(TextView(ctx).apply {
            text = currentPartyRegion.fullTitle
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        routeEndpointsBox.addView(depRow)

        routeEndpointsBox.addView(TextView(ctx).apply {
            text = "  ⬇"
            textSize = 10.5f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, dp(ctx, 2), 0, dp(ctx, 2))
        })

        val arrRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        arrRow.addView(
            makePill(
                ctx,
                if (isTargetingRemote) "到着" else "表示",
                if (isTargetingRemote) "#422006" else "#1E293B",
                if (isTargetingRemote) "#FDE68A" else "#94A3B8",
                if (isTargetingRemote) "#F59E0B" else null
            )
        )
        arrRow.addView(TextView(ctx).apply {
            text = if (isTargetingRemote) {
                targetRegion.fullTitle
            } else {
                "現在地からの直通ネットワーク一覧"
            }
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (isTargetingRemote) "#FDE68A" else "#CBD5E1"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (isTargetingRemote) {
            arrRow.addView(TextView(ctx).apply {
                text = "✕ 解除"
                textSize = 10.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                background = roundedBg(ctx, "#1E293B", "#334155", radiusDp = 999, strokeDp = 1)
                setPadding(dp(ctx, 9), dp(ctx, 3), dp(ctx, 9), dp(ctx, 3))
                setOnClickListener {
                    state.remoteTravelDestId = ""
                    state.resetToCurrentRequested = true
                    onRefresh()
                }
            })
        }
        routeEndpointsBox.addView(arrRow)

        if (isTargetingRemote) {
            val destMacro = macroNameMap[targetRegion.macroRegionId] ?: targetRegion.macroRegionId
            routeEndpointsBox.addView(TextView(ctx).apply {
                text = "$destMacro ｜ 推奨Lv.${targetRegion.recommendedLv} ｜ ${targetRegion.defenseSwordLabel()}"
                textSize = 10.5f
                setTextColor(Color.parseColor("#93C5FD"))
                setPadding(0, dp(ctx, 5), 0, 0)
            })
        }
        navCard.addView(routeEndpointsBox)

        // 目的地検索ボタン ＋ 地図フォーカスボタン
        val navActionsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        }
        navActionsRow.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = if (isTargetingRemote) {
                "🔍 別の目的地を検索・比較（全${allRegions.size}拠点）"
            } else {
                "🔍 遠方・全大陸から目的地を検索（乗継自動計算）"
            }
            textSize = 11.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (onOpenOrFocusMap != null) marginEnd = dp(ctx, 6)
            }
            setOnClickListener {
                showDestinationExplorerBottomSheet(
                    ctx = ctx,
                    db = db,
                    currentPartyRegion = currentPartyRegion,
                    selectedRegionId = targetRegion.id,
                    allRegions = allRegions,
                    macroRegions = macroRegions,
                    allRoutes = allRoutes
                ) { picked ->
                    if (picked.id == currentPartyRegion.id) {
                        state.remoteTravelDestId = ""
                        state.resetToCurrentRequested = true
                    } else {
                        state.remoteTravelDestId = picked.id
                        state.resetToCurrentRequested = false
                    }
                    onRefresh()
                }
            }
        })
        if (onOpenOrFocusMap != null) {
            navActionsRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                text = "🗺 地図確認"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#BAE6FD"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    onOpenOrFocusMap(targetRegion.id)
                }
            })
        }
        navCard.addView(navActionsRow)

        // 隣接直通拠点へのワンタップ・クイックピルストリップ
        val regMap = allRegions.associateBy { it.id }
        val neighborBestRoutes = LinkedHashMap<String, Pair<WorldRegion, WorldRoute>>()
        allRoutes.filter { rt ->
            rt.transportMode != "airship_charter" &&
                (rt.fromRegionId == currentPartyRegion.id || (rt.bidirectional && rt.toRegionId == currentPartyRegion.id))
        }.sortedBy { it.hours }.forEach { rt ->
            val destId = if (rt.fromRegionId == currentPartyRegion.id) rt.toRegionId else rt.fromRegionId
            val dReg = regMap[destId] ?: return@forEach
            if (destId !in neighborBestRoutes) {
                neighborBestRoutes[destId] = dReg to rt
            }
        }

        if (neighborBestRoutes.isNotEmpty()) {
            navCard.addView(TextView(ctx).apply {
                text = "⚡ 隣接拠点へクイック切替（${neighborBestRoutes.size}都市）"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 4))
            })
            val nbScroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
            }
            val nbRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            // 先頭に「一覧（すべて）」ピル
            val allActive = !isTargetingRemote
            nbRow.addView(TextView(ctx).apply {
                text = "📋 直通すべて"
                textSize = 10.5f
                setTypeface(null, if (allActive) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (allActive) "#FFFFFF" else "#94A3B8"))
                background = roundedBg(
                    ctx,
                    if (allActive) "#0369A1" else "#0B1120",
                    if (allActive) "#38BDF8" else "#1E293B",
                    radiusDp = 999,
                    strokeDp = 1
                )
                setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener {
                    state.remoteTravelDestId = ""
                    state.resetToCurrentRequested = true
                    onRefresh()
                }
            })

            for ((nId, pair) in neighborBestRoutes) {
                val (nReg, bestRt) = pair
                val active = targetRegion.id == nId
                val hText = if (bestRt.hours < 24) "${bestRt.hours}h" else "${bestRt.hours / 24}d"
                nbRow.addView(TextView(ctx).apply {
                    text = "${bestRt.transportIcon()} ${nReg.name.substringBefore("（")} ($hText)"
                    textSize = 10.5f
                    setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (active) "#FDE68A" else "#CBD5E1"))
                    background = roundedBg(
                        ctx,
                        if (active) "#422006" else "#0B1120",
                        if (active) "#F59E0B" else "#1E293B",
                        radiusDp = 999,
                        strokeDp = 1
                    )
                    setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(ctx, 5) }
                    setOnClickListener {
                        state.remoteTravelDestId = nReg.id
                        state.resetToCurrentRequested = false
                        onRefresh()
                    }
                })
            }
            nbScroll.addView(nbRow)
            navCard.addView(nbScroll)
        }
        container.addView(navCard)

        // ---------------------------------------------------------------------
        // Card 2: パーティ旅装・精算方針・工房預かりステータスカード
        // ---------------------------------------------------------------------
        val readinessCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }

        val metricsRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        metricsRow.addView(makeMetricTile(ctx, "💰 パーティ資金", "${fmtNum(totalGold)} G", "#FBBF24", "出撃 ${pSize}名"))
        metricsRow.addView(makeMetricTile(ctx, "🍖 保存食残量", "延べ ${rationDays}日分", "#4ADE80", "一般PC野営食"))
        metricsRow.addView(makeMetricTile(ctx, "💊 栄養カプセル", "${capsules}粒", "#38BDF8", "ルーンフォーク用", marginEndDp = 0))
        readinessCard.addView(metricsRow)

        // 精算方式トグルピル ＋ 携行食ワンタップ補充
        val policyRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        }

        val splitToggleBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedBg(ctx, "#0B1120", "#26334D", radiusDp = 10, strokeDp = 1)
            setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f).apply {
                marginEnd = dp(ctx, 6)
            }
        }
        listOf(true to "👥 割り勘", false to "👤 代表払い").forEach { (isSplitOpt, lbl) ->
            val sel = splitMode == isSplitOpt
            splitToggleBox.addView(TextView(ctx).apply {
                text = lbl
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                background = if (sel) roundedBg(ctx, "#2563EB", "#60A5FA", radiusDp = 8, strokeDp = 1) else null
                setPadding(dp(ctx, 6), dp(ctx, 6), dp(ctx, 6), dp(ctx, 6))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    if (splitMode != isSplitOpt) {
                        RaxiaWorldRepository.setSplitFareEnabled(ctx, isSplitOpt)
                        onRefresh()
                    }
                }
            })
        }
        policyRow.addView(splitToggleBox)

        policyRow.addView(Button(ctx).apply {
            minHeight = dp(ctx, 36)
            minimumHeight = dp(ctx, 36)
            isAllCaps = false
            text = "🍖 携行食1週補充"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                quickBuyPartyRations(ctx, party, onRefresh)
            }
        })
        readinessCard.addView(policyRow)

        val extraNotes = buildString {
            append(RaxiaWorldRepository.estimatePartyDailyLivingSummary(ctx, currentPartyRegion))
            if (hasActiveMount) {
                append("\n🐎 契約騎獣・魔動バイク同行中（陸路の高速機動巡航 0G ルート利用可能）")
            }
        }
        readinessCard.addView(TextView(ctx).apply {
            text = extraNotes
            textSize = 10.2f
            setLineSpacing(dpF(ctx, 2f), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = roundedBg(ctx, "#0F172A", "#1E293B", radiusDp = 8, strokeDp = 1)
            setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
        })

        // 現在地の鍛冶工房に未受領の加工依頼品がある場合の安心通知バナー
        val localPendingOrders = RaxiaWorldRepository.loadPendingCraftOrders(ctx)
            .filter { it.regionId == currentPartyRegion.id }
        if (localPendingOrders.isNotEmpty()) {
            readinessCard.addView(TextView(ctx).apply {
                text = "🔨 この街の工房に加工依頼中の品が ${localPendingOrders.size}件 あります。他都市へ移動しても、完成日以降にこの街を再訪した際に自動受領できます（タップで確認）。"
                textSize = 10.5f
                setTextColor(Color.parseColor("#FDE68A"))
                background = roundedBg(ctx, "#2E1A05", "#D97706", radiusDp = 8, strokeDp = 1)
                setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 6) }
                setOnClickListener {
                    RaxiaWorldRepository.showPendingCraftOrdersDialog(ctx, onRefresh)
                }
            })
        }
        container.addView(readinessCard)

        // ---------------------------------------------------------------------
        // Section 3: 出発ルートチケット ＆ 自動乗継プラン一覧
        // ---------------------------------------------------------------------
        if (!isTargetingRemote) {
            val outgoingAll = allRoutes.mapNotNull { rt ->
                when {
                    rt.fromRegionId == currentPartyRegion.id -> regMap[rt.toRegionId]?.let { it to rt }
                    rt.bidirectional && rt.toRegionId == currentPartyRegion.id -> regMap[rt.fromRegionId]?.let { it to rt }
                    else -> null
                }
            }.sortedWith(compareBy({ it.first.macroRegionId != currentPartyRegion.macroRegionId }, { it.second.hours }))

            // 交通手段カテゴリフィルタバー
            if (outgoingAll.size >= 4) {
                val filterScroll = HorizontalScrollView(ctx).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(ctx, 7) }
                }
                val filterRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                val modeFilters = listOf(
                    "all" to "すべて (${outgoingAll.size})",
                    "rail" to "🚂 鉄道",
                    "land" to "🐴 街道・騎獣",
                    "sea" to "⛵ 海路・舟",
                    "air" to "🛩 空路・転移"
                )
                for ((fKey, fLbl) in modeFilters) {
                    val active = state.travelModeFilter == fKey
                    filterRow.addView(TextView(ctx).apply {
                        text = fLbl
                        textSize = 10.5f
                        setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                        setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#94A3B8"))
                        background = roundedBg(
                            ctx,
                            if (active) "#2563EB" else "#131C31",
                            if (active) "#60A5FA" else "#26334D",
                            radiusDp = 999,
                            strokeDp = 1
                        )
                        setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(ctx, 5) }
                        setOnClickListener {
                            state.travelModeFilter = fKey
                            onRefresh()
                        }
                    })
                }
                filterScroll.addView(filterRow)
                container.addView(filterScroll)
            }

            val outgoing = outgoingAll.filter { (_, rt) ->
                when (state.travelModeFilter) {
                    "rail" -> rt.transportMode in setOf("train", "train_first")
                    "land" -> rt.transportMode in setOf("walk", "stagecoach", "wagon_charter", "mount", "sand_ship")
                    "sea" -> rt.transportMode in setOf("ship", "ferry")
                    "air" -> rt.transportMode in setOf("airship", "airship_charter", "teleporter")
                    else -> true
                }
            }

            container.addView(TextView(ctx).apply {
                text = "🎫 「${currentPartyRegion.name.substringBefore("（")}」発の直通便（${outgoing.size}路線）"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 6))
            })

            if (outgoing.isEmpty()) {
                container.addView(TextView(ctx).apply {
                    text = if (outgoingAll.isEmpty()) {
                        "この拠点からの一般直通ルートはありません。「🔍 遠方・全大陸から目的地を検索」から飛空船チャーター等を手配できます。"
                    } else {
                        "選択中の交通手段フィルタに該当する直通便はありません（「すべて」に戻すと全${outgoingAll.size}路線を表示します）。"
                    }
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setBackgroundResource(R.drawable.bg_rpg_tile_card)
                    setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
                })
            } else {
                for ((destReg, rt) in outgoing) {
                    container.addView(
                        buildModernRouteTicketCard(
                            ctx = ctx,
                            db = db,
                            fromReg = currentPartyRegion,
                            toReg = destReg,
                            route = rt,
                            party = party,
                            currentCal = currentCal,
                            state = state,
                            onRefresh = onRefresh
                        )
                    )
                }
            }
        } else {
            val directOptions = RaxiaWorldRepository.findDirectRouteOptions(db, currentPartyRegion.id, targetRegion.id, party)
            val nonCharterDirect = directOptions.filter { it.transportMode != "airship_charter" }
            val charterDirect = directOptions.filter { it.transportMode == "airship_charter" }

            if (nonCharterDirect.isNotEmpty()) {
                container.addView(TextView(ctx).apply {
                    text = "⚡ 直通ルート（${nonCharterDirect.size}手段）"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#6EE7B7"))
                    setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 6))
                })
                nonCharterDirect.forEach { rt ->
                    container.addView(
                        buildModernRouteTicketCard(
                            ctx = ctx,
                            db = db,
                            fromReg = currentPartyRegion,
                            toReg = targetRegion,
                            route = rt,
                            party = party,
                            currentCal = currentCal,
                            state = state,
                            onRefresh = onRefresh
                        )
                    )
                }
            }

            // マルチホップ自動乗継ルート提案（直通がない場合に加え、2区間以上の別経由ルートがある場合も比較提示）
            val multiHopPlans = RaxiaWorldRepository.planMultiHopItineraries(
                db = db,
                fromRegionId = currentPartyRegion.id,
                toRegionId = targetRegion.id,
                partySize = pSize
            ).filter { plan ->
                nonCharterDirect.isEmpty() || plan.legs.size >= 2
            }

            if (multiHopPlans.isNotEmpty()) {
                container.addView(TextView(ctx).apply {
                    text = if (nonCharterDirect.isEmpty()) {
                        "🧭 自動乗継ルート提案（最速・節約・安全比較 ${multiHopPlans.size}プラン）"
                    } else {
                        "🔄 経由・乗継比較プラン（${multiHopPlans.size}プラン）"
                    }
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#7DD3FC"))
                    setPadding(dp(ctx, 2), dp(ctx, 4), dp(ctx, 2), dp(ctx, 6))
                })
                multiHopPlans.forEach { plan ->
                    container.addView(
                        buildModernMultiHopTicketCard(
                            ctx = ctx,
                            db = db,
                            fromReg = currentPartyRegion,
                            toReg = targetRegion,
                            plan = plan,
                            party = party,
                            currentCal = currentCal,
                            state = state,
                            onRefresh = onRefresh
                        )
                    )
                }
            }

            if (charterDirect.isNotEmpty()) {
                container.addView(TextView(ctx).apply {
                    text = "🛩 特別貸切チャーター直行便"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#C084FC"))
                    setPadding(dp(ctx, 2), dp(ctx, 4), dp(ctx, 2), dp(ctx, 6))
                })
                charterDirect.forEach { charterRt ->
                    container.addView(
                        buildModernRouteTicketCard(
                            ctx = ctx,
                            db = db,
                            fromReg = currentPartyRegion,
                            toReg = targetRegion,
                            route = charterRt,
                            party = party,
                            currentCal = currentCal,
                            state = state,
                            onRefresh = onRefresh
                        )
                    )
                }
            }
        }

        // ---------------------------------------------------------------------
        // Section 4: 旅と移動の履歴アコーディオン
        // ---------------------------------------------------------------------
        val logs = RaxiaWorldRepository.loadTravelLogs(ctx)
        if (logs.isNotEmpty()) {
            container.addView(TextView(ctx).apply {
                text = if (state.isTravelLogExpanded) {
                    "▲ 旅と移動の記録（${logs.size}件）を閉じる"
                } else {
                    "▼ 旅と移動の記録（直近${logs.size}件）を見る"
                }
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 6) }
                setOnClickListener {
                    state.isTravelLogExpanded = !state.isTravelLogExpanded
                    onRefresh()
                }
            })
            if (state.isTravelLogExpanded) {
                val modernLogBox = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 6) }
                }
                ModernLogAndDailyLifeUiHelper.renderCompactLogPreviewInto(
                    ctx = ctx,
                    container = modernLogBox,
                    maxItems = 6,
                    onOpenFullLog = {
                        ModernLogAndDailyLifeUiHelper.showModernAdventureLogBottomSheet(ctx) { onRefresh() }
                    }
                )
                container.addView(modernLogBox)
            }
        }
    }

    // =========================================================================
    // 4. モダン・トランジットチケットカード（直通 ＆ マルチホップ乗継）
    // =========================================================================
    private fun estimateTravelLivingExpensePreview(
        party: List<CharacterSheet>,
        crossedMornings: Int
    ): Pair<Int, String> {
        if (crossedMornings <= 0 || party.isEmpty()) {
            return 0 to "✨ 日帰り到着（道中06:00跨ぎなし・移動生活費 0G）"
        }
        val rationDays = RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1d", "保存食（1日分）") +
            RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1w", "保存食（1週間分）") * 7
        val capsules = RaxiaWorldRepository.countPartyItem(party, "gear_dx_nutrition_capsule", "栄養カプセル")
        val rfCount = party.count { it.race.contains("ルーンフォーク") }
        val nonRfCount = (party.size - rfCount).coerceAtLeast(0)

        var remRations = rationDays
        var remCapsules = capsules
        var estGold = 0
        var usedR = 0
        var usedC = 0
        for (d in 1..crossedMornings) {
            for (i in 0 until nonRfCount) {
                if (remRations > 0) {
                    remRations--
                    usedR++
                    estGold += 3
                } else {
                    estGold += 10
                }
            }
            for (i in 0 until rfCount) {
                if (remCapsules > 0) {
                    remCapsules--
                    usedC++
                    estGold += 2
                } else {
                    estGold += 10
                }
            }
        }
        val provParts = mutableListOf<String>()
        if (usedR > 0) provParts.add("保存食${usedR}")
        if (usedC > 0) provParts.add("カプセル${usedC}")
        val provTxt = if (provParts.isNotEmpty()) "＋${provParts.joinToString("/")}" else "（携行食なし現地調達）"
        return estGold to "🌅 午前06:00跨ぎ ${crossedMornings}回 ｜ 道中生活費見込: 約${fmtNum(estGold)}G$provTxt"
    }

    private fun dangerRatingBadge(dangerRate: Int): Triple<String, String, String> = when {
        dangerRate <= 8 -> Triple("${dangerRate}% [安全]", "#6EE7B7", "#064E3B")
        dangerRate <= 22 -> Triple("${dangerRate}% [通常]", "#BAE6FD", "#0C4A6E")
        dangerRate <= 38 -> Triple("${dangerRate}% [警戒]", "#FDE68A", "#422006")
        else -> Triple("${dangerRate}% [危険]", "#FCA5A5", "#450A0A")
    }

    private fun modeAccentHex(mode: String): String = when (mode) {
        "train", "train_first" -> "#F59E0B"
        "ship", "ferry" -> "#0284C7"
        "airship", "airship_charter", "teleporter" -> "#9333EA"
        "mount" -> "#10B981"
        else -> "#059669"
    }

    private fun buildModernRouteTicketCard(
        ctx: Context,
        db: Sw25Database,
        fromReg: WorldRegion,
        toReg: WorldRegion,
        route: WorldRoute,
        party: List<CharacterSheet>,
        currentCal: RaxiaCalendarState,
        state: TownHubUiHelper.State,
        onRefresh: () -> Unit
    ): View {
        val pSize = party.size.coerceAtLeast(1)
        val totalCost = RaxiaWorldRepository.calcRoutePartyCost(route, pSize)
        val perPerson = (totalCost + pSize - 1) / pSize
        val costMain = if (totalCost == 0) "無料 (0 G)" else "計 ${fmtNum(totalCost)} G"
        val costSub = when {
            totalCost == 0 -> "運賃不要"
            route.charterCostGroup > 0 && route.costPerPerson == 0 -> "パーティ貸切"
            else -> "1人あたり ${fmtNum(perPerson)} G"
        }
        val (dangerTxt, dangerFg, _) = dangerRatingBadge(route.dangerRate)
        val accentHex = modeAccentHex(route.transportMode)
        val arrivalCal = currentCal.advanceHours(route.hours)
        val crossedMornings = currentCal.countMorning6AmBoundariesCrossedTo(arrivalCal)
        val (_, livingPreviewLine) = estimateTravelLivingExpensePreview(party, crossedMornings)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#131C31", "#26334D", radiusDp = 14, strokeDp = 1)
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 9) }
        }

        // 上段：交通アイコンタイル ＋ 手段ピル・行先名・路線名
        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = route.transportIcon()
            textSize = 18f
            gravity = Gravity.CENTER
            background = roundedBg(ctx, "#0B1120", accentHex, radiusDp = 12, strokeDp = 1)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)).apply {
                marginEnd = dp(ctx, 10)
            }
        })

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val badgeRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        badgeRow.addView(makePill(ctx, route.transportLabel(), "#1E3A8A", "#BAE6FD"))
        badgeRow.addView(makePill(ctx, "推奨Lv.${toReg.recommendedLv}", "#1E293B", "#FDE68A", marginEndDp = 0))
        titleCol.addView(badgeRow)

        titleCol.addView(TextView(ctx).apply {
            text = "${fromReg.name.substringBefore("（")} ➔ ${toReg.name.substringBefore("（")}"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 2), 0, 0)
        })
        titleCol.addView(TextView(ctx).apply {
            text = route.routeName
            textSize = 10.8f
            setTextColor(Color.parseColor("#7DD3FC"))
        })
        headRow.addView(titleCol)
        card.addView(headRow)

        // 到着時刻 ＆ 道中生活費プレビューバー
        val arrivalClockStr = String.format(Locale.JAPAN, "%d月%d日(%s) %02d:00", arrivalCal.month, arrivalCal.day, arrivalCal.seasonLabel(), arrivalCal.hour)
        card.addView(TextView(ctx).apply {
            text = "🕒 到着予定: $arrivalClockStr\n$livingPreviewLine"
            textSize = 10.3f
            setLineSpacing(dpF(ctx, 2f), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 8, strokeDp = 1)
            setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        })

        // 3列メトリクス（所要時間 ／ 運賃 ／ 遭遇危険度）
        val metrics = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
        }
        metrics.addView(makeMetricTile(ctx, "⏱ 所要時間", route.durationLabel(), "#F8FAFC", "直通 1区間"))
        metrics.addView(makeMetricTile(ctx, "💰 交通運賃", costMain, "#FBBF24", costSub))
        metrics.addView(makeMetricTile(ctx, "🛡 遭遇危険度", dangerTxt, dangerFg, route.encounterTags.take(2).joinToString("・").ifBlank { "街道警備" }, marginEndDp = 0))
        card.addView(metrics)

        val descText = buildString {
            if (route.description.isNotBlank()) append(route.description)
            if (route.reqNote.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append("※").append(route.reqNote)
            }
        }
        if (descText.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = descText
                textSize = 10.8f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 2))
            })
        }

        val btnHex = if (route.dangerRate >= 45) "#E11D48" else accentHex
        card.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "${route.transportIcon()} 「${toReg.name.substringBefore("（")}」への出発確認を開く"
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (btnHex == "#F59E0B") Color.parseColor("#0B1120") else Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor(btnHex))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
            setOnClickListener {
                showDepartureConfirmationBottomSheet(
                    ctx = ctx,
                    db = db,
                    fromRegion = fromReg,
                    destRegion = toReg,
                    routeTitle = "${route.routeName}［${route.transportLabel()}］",
                    legsPreview = listOf("${fromReg.name.substringBefore("（")} ──[${route.transportIcon()} ${route.transportLabel()}・${route.durationLabel()}]──▶ ${toReg.name.substringBefore("（")}"),
                    totalHours = route.hours,
                    totalPartyCost = totalCost,
                    dangerRate = route.dangerRate,
                    encounterTags = route.encounterTags,
                    state = state,
                    onRefresh = onRefresh
                )
            }
        })

        return card
    }

    private fun buildModernMultiHopTicketCard(
        ctx: Context,
        db: Sw25Database,
        fromReg: WorldRegion,
        toReg: WorldRegion,
        plan: PlannedItinerary,
        party: List<CharacterSheet>,
        currentCal: RaxiaCalendarState,
        state: TownHubUiHelper.State,
        onRefresh: () -> Unit
    ): View {
        val arrivalCal = currentCal.advanceHours(plan.totalHours)
        val crossedMornings = currentCal.countMorning6AmBoundariesCrossedTo(arrivalCal)
        val (_, livingPreviewLine) = estimateTravelLivingExpensePreview(party, crossedMornings)
        val (dangerTxt, dangerFg, _) = dangerRatingBadge(plan.maxDangerRate)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#131C31", "#0284C7", radiusDp = 14, strokeDp = 1)
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 9) }
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(makePill(ctx, "🧭 ${plan.legs.size}区間乗継", "#0C4A6E", "#7DD3FC", "#0284C7"))
        topRow.addView(makePill(ctx, "到着先 推奨Lv.${toReg.recommendedLv}", "#1E293B", "#FDE68A", marginEndDp = 0))
        card.addView(topRow)

        card.addView(TextView(ctx).apply {
            text = "${plan.title}（${fromReg.name.substringBefore("（")} ➔ ${toReg.name.substringBefore("（")}）"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
        })

        // 視覚的ステップ・バイ・ステップ乗継タイムラインボックス
        val timelineBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 10, strokeDp = 1)
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
        }
        val pSize = party.size.coerceAtLeast(1)
        plan.legs.forEachIndexed { idx, leg ->
            val legCost = RaxiaWorldRepository.calcRoutePartyCost(leg.route, pSize)
            if (idx == 0) {
                timelineBox.addView(TextView(ctx).apply {
                    text = "🟢 出発: ${leg.fromRegionName.substringBefore("（")}"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#6EE7B7"))
                })
            }
            timelineBox.addView(TextView(ctx).apply {
                val cTxt = if (legCost == 0) "0G" else "${fmtNum(legCost)}G"
                text = "   ┃ ${leg.route.transportIcon()} ${leg.route.transportLabel()}（${leg.route.durationLabel()} ／ $cTxt）"
                textSize = 10.4f
                setTextColor(Color.parseColor("#93C5FD"))
                setPadding(0, dp(ctx, 1), 0, dp(ctx, 1))
            })
            val isLast = idx == plan.legs.lastIndex
            timelineBox.addView(TextView(ctx).apply {
                text = if (isLast) {
                    "🎯 到着: ${leg.toRegionName.substringBefore("（")}"
                } else {
                    "🔄 乗継${idx + 1}: ${leg.toRegionName.substringBefore("（")}"
                }
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (isLast) "#FDE68A" else "#E2E8F0"))
            })
        }
        card.addView(timelineBox)

        val arrivalClockStr = String.format(Locale.JAPAN, "%d月%d日(%s) %02d:00", arrivalCal.month, arrivalCal.day, arrivalCal.seasonLabel(), arrivalCal.hour)
        card.addView(TextView(ctx).apply {
            text = "🕒 到着予定: $arrivalClockStr\n$livingPreviewLine"
            textSize = 10.3f
            setLineSpacing(dpF(ctx, 2f), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(ctx, 2), dp(ctx, 6), dp(ctx, 2), dp(ctx, 2))
        })

        val metrics = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
        }
        metrics.addView(makeMetricTile(ctx, "⏱ 総所要時間", plan.durationSummary(), "#F8FAFC", "${plan.legs.size}区間合計"))
        metrics.addView(makeMetricTile(ctx, "💰 総運賃合計", "計 ${fmtNum(plan.totalCostForParty)} G", "#FBBF24", "1人約 ${fmtNum(plan.perPersonApprox)} G"))
        metrics.addView(makeMetricTile(ctx, "🛡 最大危険度", dangerTxt, dangerFg, "区間最大値", marginEndDp = 0))
        card.addView(metrics)

        card.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "🧭 この乗継ルートで出発確認を開く"
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
            setOnClickListener {
                val combinedTags = plan.legs.flatMap { it.route.encounterTags }.distinct()
                val legLines = plan.legs.mapIndexed { idx, leg ->
                    val legCost = RaxiaWorldRepository.calcRoutePartyCost(leg.route, pSize)
                    "区間${idx + 1}: ${leg.fromRegionName.substringBefore("（")} ➔ ${leg.toRegionName.substringBefore("（")}［${leg.route.transportIcon()}${leg.route.transportLabel()} / ${leg.route.durationLabel()} / ${fmtNum(legCost)}G］"
                }
                showDepartureConfirmationBottomSheet(
                    ctx = ctx,
                    db = db,
                    fromRegion = fromReg,
                    destRegion = toReg,
                    routeTitle = "${fromReg.name.substringBefore("（")}→${toReg.name.substringBefore("（")}（${plan.legs.size}区間乗継）",
                    legsPreview = legLines,
                    totalHours = plan.totalHours,
                    totalPartyCost = plan.totalCostForParty,
                    dangerRate = plan.maxDangerRate,
                    encounterTags = combinedTags,
                    state = state,
                    onRefresh = onRefresh
                )
            }
        })

        return card
    }

    // =========================================================================
    // 5. 出発前チケット確認 ＆ 移動実行 BottomSheet
    // =========================================================================
    fun showDepartureConfirmationBottomSheet(
        ctx: Context,
        db: Sw25Database,
        fromRegion: WorldRegion,
        destRegion: WorldRegion,
        routeTitle: String,
        legsPreview: List<String>,
        totalHours: Int,
        totalPartyCost: Int,
        dangerRate: Int,
        encounterTags: List<String>,
        state: TownHubUiHelper.State,
        onRefresh: () -> Unit
    ) {
        if (checkViscuneRiverExitLock(ctx, fromRegion.id, destRegion)) return

        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)

        fun renderSheetContent() {
            // ドラッグハンドル（index 0）以外を再構築
            while (root.childCount > 1) {
                root.removeViewAt(1)
            }

            val party = CharacterRepository.loadPartyMembers(ctx)
            val pSize = party.size.coerceAtLeast(1)
            val totalGold = party.sumOf { it.money }
            val leader = party.firstOrNull()
            val splitMode = RaxiaWorldRepository.isSplitFareEnabled(ctx)
            val calBefore = RaxiaWorldRepository.loadCalendar(ctx)
            val calAfter = calBefore.advanceHours(totalHours)
            val crossedMornings = calBefore.countMorning6AmBoundariesCrossedTo(calAfter)
            val (estLivingGold, livingDetail) = estimateTravelLivingExpensePreview(party, crossedMornings)
            val estTotalOutflow = totalPartyCost + estLivingGold
            val canAffordFare = if (splitMode || pSize <= 1) {
                if (splitMode) totalGold >= totalPartyCost else (leader?.money ?: 0) >= totalPartyCost
            } else {
                (leader?.money ?: 0) >= totalPartyCost
            }

            root.addView(TextView(ctx).apply {
                text = "🎫 出発チケット最終確認"
                textSize = 16.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            root.addView(TextView(ctx).apply {
                text = routeTitle
                textSize = 11.5f
                setTextColor(Color.parseColor("#7DD3FC"))
                setPadding(0, dp(ctx, 2), 0, dp(ctx, 10))
            })

            // 行程サマリーボックス
            val itineraryBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#131C31", "#26334D", radiusDp = 13, strokeDp = 1)
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            }
            itineraryBox.addView(TextView(ctx).apply {
                text = "📍 ${fromRegion.fullTitle}\n   ⬇  （所要 ${if (totalHours < 24) "${totalHours}時間" else "${totalHours / 24}日${if (totalHours % 24 > 0) "${totalHours % 24}時間" else ""}"} ／ 遭遇危険度 ${dangerRate}%）\n🎯 ${destRegion.fullTitle}"
                textSize = 12.2f
                setTypeface(null, Typeface.BOLD)
                setLineSpacing(dpF(ctx, 3f), 1f)
                setTextColor(Color.WHITE)
            })
            legsPreview.forEach { legLine ->
                itineraryBox.addView(TextView(ctx).apply {
                    text = "・$legLine"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#93C5FD"))
                    setPadding(0, dp(ctx, 4), 0, 0)
                })
            }
            itineraryBox.addView(TextView(ctx).apply {
                text = "🕒 出発: ${calBefore.formatDisplay()}\n🕒 到着: ${calAfter.formatDisplay()}"
                textSize = 10.8f
                setLineSpacing(dpF(ctx, 2f), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, dp(ctx, 7), 0, 0)
            })
            root.addView(itineraryBox)

            // 費用＆精算方式カード
            val costBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#131C31", "#26334D", radiusDp = 13, strokeDp = 1)
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 9) }
            }
            costBox.addView(TextView(ctx).apply {
                text = "💰 旅費・道中生活費の内訳"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
            })
            costBox.addView(TextView(ctx).apply {
                val perPc = (totalPartyCost + pSize - 1) / pSize
                val fareLine = if (totalPartyCost == 0) "・交通運賃: 0 G（無料）" else "・交通運賃: 計 ${fmtNum(totalPartyCost)} G（1人約 ${fmtNum(perPc)} G）"
                val remainGold = (totalGold - estTotalOutflow).coerceAtLeast(0)
                text = "$fareLine\n・$livingDetail\n・精算後のパーティ残資金見込: ${fmtNum(totalGold)} G ➔ 約 ${fmtNum(remainGold)} G"
                textSize = 11f
                setLineSpacing(dpF(ctx, 2.5f), 1f)
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(0, dp(ctx, 5), 0, dp(ctx, 7))
            })

            // シート内ワンタップ精算切替
            val toggleRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 9, strokeDp = 1)
                setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
            }
            listOf(true, false).forEach { optSplit ->
                val sel = splitMode == optSplit
                toggleRow.addView(TextView(ctx).apply {
                    text = if (optSplit) "👥 パーティ割り勘" else "👤 代表者一括（${leader?.money?.let(::fmtNum) ?: "0"}G）"
                    textSize = 10.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                    background = if (sel) roundedBg(ctx, "#2563EB", "#60A5FA", radiusDp = 7, strokeDp = 1) else null
                    setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        if (splitMode != optSplit) {
                            RaxiaWorldRepository.setSplitFareEnabled(ctx, optSplit)
                            renderSheetContent()
                            onRefresh()
                        }
                    }
                })
            }
            costBox.addView(toggleRow)

            if (!canAffordFare) {
                costBox.addView(TextView(ctx).apply {
                    text = if (!splitMode && totalGold >= totalPartyCost) {
                        "⚠ 代表者の所持金が不足しています。「👥 パーティ割り勘」に切り替えると出発できます！"
                    } else {
                        "⚠ 運賃の支払いに必要な所持金が不足しています（必要: ${fmtNum(totalPartyCost)} G）。"
                    }
                    textSize = 10.8f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FCA5A5"))
                    setPadding(0, dp(ctx, 6), 0, 0)
                })
            }
            root.addView(costBox)

            // 工房加工預かり品がある場合の安心リマインダー
            val pendingHere = RaxiaWorldRepository.loadPendingCraftOrders(ctx)
                .filter { it.regionId == fromRegion.id }
            if (pendingHere.isNotEmpty()) {
                root.addView(TextView(ctx).apply {
                    text = "🔨 現在地の工房に加工預かり品（${pendingHere.size}件）があります。出発してもキャンセルされず、完成日以降に「${fromRegion.name.substringBefore("（")}」へ戻った際に自動受領されます。"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#FDE68A"))
                    background = roundedBg(ctx, "#2E1A05", "#D97706", radiusDp = 10, strokeDp = 1)
                    setPadding(dp(ctx, 11), dp(ctx, 8), dp(ctx, 11), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 8) }
                })
            }

            // アクションボタン列
            val btnRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 12) }
            }
            btnRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 46)
                minimumHeight = dp(ctx, 46)
                isAllCaps = false
                text = "キャンセル"
                textSize = 12f
                setTextColor(Color.parseColor("#CBD5E1"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f).apply {
                    marginEnd = dp(ctx, 8)
                }
                setOnClickListener { dialog.dismiss() }
            })
            btnRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 46)
                minimumHeight = dp(ctx, 46)
                isAllCaps = false
                isEnabled = canAffordFare
                alpha = if (canAffordFare) 1.0f else 0.45f
                text = "🚀 このルートで出発する！"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.5f)
                setOnClickListener {
                    dialog.dismiss()
                    executeConfirmedTravel(
                        ctx = ctx,
                        db = db,
                        fromRegionId = fromRegion.id,
                        destRegion = destRegion,
                        routeTitle = routeTitle,
                        totalHours = totalHours,
                        totalPartyCost = totalPartyCost,
                        dangerRate = dangerRate,
                        encounterTags = encounterTags,
                        state = state,
                        onRefresh = onRefresh
                    )
                }
            })
            root.addView(btnRow)
        }

        renderSheetContent()
        dialog.show()
    }

    private fun executeConfirmedTravel(
        ctx: Context,
        db: Sw25Database,
        fromRegionId: String,
        destRegion: WorldRegion,
        routeTitle: String,
        totalHours: Int,
        totalPartyCost: Int,
        dangerRate: Int,
        encounterTags: List<String>,
        state: TownHubUiHelper.State,
        onRefresh: () -> Unit
    ) {
        if (checkViscuneRiverExitLock(ctx, fromRegionId, destRegion)) return

        val (paidOk, payMsg) = RaxiaWorldRepository.settlePartyExpense(
            context = ctx,
            totalGoldCost = totalPartyCost,
            reason = "移動: $routeTitle",
            sourceTag = "自動/移動交通費",
            splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(ctx)
        )
        if (!paidOk) {
            Toast.makeText(ctx, payMsg, Toast.LENGTH_LONG).show()
            return
        }

        val newCal = RaxiaWorldRepository.advanceWorldHours(
            ctx,
            totalHours,
            RaxiaWorldRepository.LivingExpenseMode.TRAVELING
        )
        val livingSettlement = RaxiaWorldRepository.lastLivingExpenseSettlement
        val rationNote = livingSettlement?.let { "\n" + it.summaryLine }.orEmpty()

        RaxiaWorldRepository.setPartyRegion(ctx, destRegion.id)
        RaxiaWorldRepository.appendTravelLog(
            ctx,
            "【移動】$routeTitle にて「${destRegion.fullTitle}」へ到着（${totalHours}時間 / 運賃計${totalPartyCost}G）。"
        )

        // 到着後は遠方ターゲットをリセットし新しい街の「🏛 施設」タブへ遷移
        state.remoteTravelDestId = ""
        state.resetToCurrentRequested = true
        state.subTabIndex = TownHubUiHelper.SUBTAB_FACILITIES
        onRefresh()

        val roll100 = Random.nextInt(1, 101)
        if (dangerRate > 0 && roll100 <= dangerRate) {
            showModernTravelAmbushBottomSheet(
                ctx = ctx,
                db = db,
                destRegion = destRegion,
                routeTitle = routeTitle,
                encounterTags = encounterTags,
                arrivalSummary = "$payMsg$rationNote\n到着時刻: ${newCal.formatDisplay()}",
                onRefresh = onRefresh
            )
            return
        }

        val arrivalScenario = ScenarioSaveRepository.resolveArrivalScenarioForRegion(ctx, db, destRegion.id)
        if (arrivalScenario != null) {
            RaxiaWorldRepository.appendTravelLog(
                ctx,
                "【物語発生】「${destRegion.fullTitle}」到着に伴い『${arrivalScenario.title}』が発生！"
            )
            showModernArrivalScenarioBottomSheet(
                ctx = ctx,
                destRegion = destRegion,
                scenarioId = arrivalScenario.scenarioId,
                scenarioTitle = arrivalScenario.title,
                recommendedLv = arrivalScenario.recommendedLv,
                summaryText = "$payMsg$rationNote\n現在時刻: ${newCal.formatDisplay()}"
            )
            return
        }

        if (roll100 in 89..95) {
            val ab = RaxiaWorldRepository.spawnNewShallowAbyss(ctx, destRegion)
            onRefresh()
            showModernAuroraSightingBottomSheet(
                ctx = ctx,
                destRegion = destRegion,
                abyssTitle = ab.title,
                summaryText = "$payMsg$rationNote\n現在時刻: ${newCal.formatDisplay()}"
            ) {
                state.subTabIndex = TownHubUiHelper.SUBTAB_ABYSS
                onRefresh()
            }
            return
        }

        val livingToastSuffix = livingSettlement?.let { " / ${it.summaryLine}" }.orEmpty()
        Toast.makeText(
            ctx,
            "📍 「${destRegion.fullTitle}」に到着！（${newCal.formatDisplay()}$livingToastSuffix）",
            Toast.LENGTH_LONG
        ).show()
    }

    // =========================================================================
    // 6. ビスクーネ河渡河検問・遭遇戦・オーロラ目撃・到着物語・拡張管理 モダンBottomSheet群
    // =========================================================================
    fun checkViscuneRiverExitLock(
        ctx: Context,
        currentPartyRegionId: String,
        destRegion: WorldRegion,
        allowGmForceOverride: Boolean = false,
        onGmForced: (() -> Unit)? = null
    ): Boolean {
        if (currentPartyRegionId != "kolgana_vice_city" || destRegion.id == "kolgana_vice_city") return false
        val vcState = ScenarioSaveRepository.loadState(ctx, ViceCityCampaignEngine.SCENARIO_ID)
        if (vcState.isCompleted || ViceCityCampaignEngine.hasViscuneRiverPermit(ctx, vcState)) return false

        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)
        root.addView(makePill(ctx, "💂 出国・渡河検問ロック中", "#450A0A", "#FCA5A5", "#EF4444"))
        root.addView(TextView(ctx).apply {
            text = "ビスクーネ河・船着き場の渡河検問"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
        })
        root.addView(TextView(ctx).apply {
            text = "衛兵「待て！“千年の”チェザーリ様とナグーザーバラの掟により、〈ビスクーネ渡河許可証〉を持たぬ者は南岸へ渡るゴンドラには一切乗せん！」"
            textSize = 11.5f
            setLineSpacing(dpF(ctx, 2.5f), 1f)
            setTextColor(Color.parseColor("#FDE68A"))
            background = roundedBg(ctx, "#1E1610", "#B45309", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        })

        val waysBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#131C31", "#26334D", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 9) }
        }
        waysBox.addView(TextView(ctx).apply {
            text = "🔑 渡河・脱出の4ルート\n" +
                "① 新市街地〈黄金の盾〉で住民証＋剣のかけら15個を納める\n" +
                "② 西街区チェザーリ邸で住民証＋3,000Gを支払う\n" +
                "③ 旧市街【12:船乗りの家】マシューの依頼を達成する\n" +
                "④ 旧市街【61:魔神窟】地下の古代転移装置を起動する"
            textSize = 11f
            setLineSpacing(dpF(ctx, 3f), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
        })
        root.addView(waysBox)

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 44)
            minimumHeight = dp(ctx, 44)
            isAllCaps = false
            text = "🏙 ヴァイスシティ街区探索へ進む"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7C3AED"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
            setOnClickListener {
                dialog.dismiss()
                ctx.startActivity(
                    Intent(ctx, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ViceCityCampaignEngine.SCENARIO_ID)
                )
            }
        })

        if (allowGmForceOverride && onGmForced != null) {
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 40)
                minimumHeight = dp(ctx, 40)
                isAllCaps = false
                text = "⚡ GM特権で検問をスキップして移動"
                textSize = 11f
                setTextColor(Color.parseColor("#6EE7B7"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#131C31"))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 6) }
                setOnClickListener {
                    dialog.dismiss()
                    onGmForced()
                }
            })
        }

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 40)
            minimumHeight = dp(ctx, 40)
            isAllCaps = false
            text = "街にとどまる"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
            setOnClickListener { dialog.dismiss() }
        })

        dialog.show()
        return true
    }

    private fun showModernTravelAmbushBottomSheet(
        ctx: Context,
        db: Sw25Database,
        destRegion: WorldRegion,
        routeTitle: String,
        encounterTags: List<String>,
        arrivalSummary: String,
        onRefresh: () -> Unit
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx)
        val avgLv = party.map { it.adventurerLevel() }.average().takeIf { !it.isNaN() }?.roundToInt() ?: 3
        val cat = when {
            encounterTags.any { it.contains("魔神") } -> "魔神"
            encounterTags.any { it.contains("アンデッド") } -> "アンデッド"
            encounterTags.any { it.contains("動物") || it.contains("幻獣") } -> "幻獣"
            else -> encounterTags.randomOrNull() ?: "蛮族"
        }
        val pool = db.searchMonsters(
            category = cat,
            minLv = (avgLv - 1).coerceAtLeast(1),
            maxLv = (avgLv + 2).coerceAtMost(15)
        ).ifEmpty { db.searchMonsters(minLv = 1, maxLv = 8) }
        val foe = pool.randomOrNull() ?: return
        val cnt = if (foe.parts.size <= 1 && foe.level <= avgLv) 2 else 1
        val bestScoutPc = party.maxByOrNull { maxOf(it.skillLevel("lvSco"), it.skillLevel("lvRan")) + it.agiB() }
        val bestScout = bestScoutPc?.let { maxOf(it.skillLevel("lvSco"), it.skillLevel("lvRan")) + it.agiB() } ?: 4
        val targetDc = (foe.level + 8).coerceIn(10, 20)

        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)
        dialog.setCancelable(false)

        root.addView(makePill(ctx, "⚠ 道中エンカウント発生", "#450A0A", "#FCA5A5", "#EF4444"))
        root.addView(TextView(ctx).apply {
            text = "旅路での遭遇戦！（$routeTitle）"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
        })

        val foeCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#1E1320", "#E11D48", radiusDp = 13, strokeDp = 1)
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
        }
        foeCard.addView(TextView(ctx).apply {
            text = "👾 [${foe.category} / Lv.${foe.level}] ${foe.name} × ${cnt}体"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDA4AF"))
        })
        foeCard.addView(TextView(ctx).apply {
            val scoutName = bestScoutPc?.characterName ?: "代表PC"
            text = "迎撃して戦利品＆名誉点を獲得するか、$scoutName のスカウト／レンジャー危機回避判定（基準値 +$bestScout vs 目標値 $targetDc）で迂回を試みます。"
            textSize = 11f
            setLineSpacing(dpF(ctx, 2.2f), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, dp(ctx, 5), 0, 0)
        })
        root.addView(foeCard)

        root.addView(TextView(ctx).apply {
            text = arrivalSummary
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
        })

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 45)
            minimumHeight = dp(ctx, 45)
            isAllCaps = false
            text = "⚔ 戦闘画面で迎撃する（報酬目安 ${foe.level * 150}G / EXP ${foe.level * 90}）"
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E11D48"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                dialog.dismiss()
                val payload = WorldCombatPayload(
                    sourceKind = "travel_ambush",
                    referenceId = "ambush_${destRegion.id}",
                    title = "【道中遭遇戦】$routeTitle vs ${foe.name}",
                    regionId = destRegion.id,
                    monsterIds = listOf(foe.id to cnt),
                    swordShardsOnLeader = 0,
                    suggestedGoldPerPc = foe.level * 150,
                    suggestedExpPerPc = foe.level * 90,
                    suggestedHonor = 5
                )
                ctx.startActivity(
                    Intent(ctx, CombatActivity::class.java)
                        .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                )
            }
        })

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 44)
            minimumHeight = dp(ctx, 44)
            isAllCaps = false
            text = "🎲 スカウト／レンジャー危機回避判定（2d6 + $bestScout >= $targetDc）"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
            setOnClickListener {
                dialog.dismiss()
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val ach = bestScout + d1 + d2
                if (ach >= targetDc && !(d1 == 1 && d2 == 1)) {
                    Toast.makeText(
                        ctx,
                        "🎲 回避成功！（2d6=[$d1,$d2]+$bestScout=$ach >= $targetDc）無事「${destRegion.name.substringBefore("（")}」へ到着！",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    RaxiaWorldRepository.advanceWorldHours(ctx, 3, RaxiaWorldRepository.LivingExpenseMode.TRAVELING)
                    onRefresh()
                    Toast.makeText(
                        ctx,
                        "🎲 回避失敗（2d6=[$d1,$d2]+$bestScout=$ach < $targetDc）…3時間迂回して「${destRegion.name.substringBefore("（")}」へ到着しました。",
                        Toast.LENGTH_LONG
                    ).show()
                }
                val arrivalScenario = ScenarioSaveRepository.resolveArrivalScenarioForRegion(ctx, db, destRegion.id)
                if (arrivalScenario != null) {
                    showModernArrivalScenarioBottomSheet(
                        ctx = ctx,
                        destRegion = destRegion,
                        scenarioId = arrivalScenario.scenarioId,
                        scenarioTitle = arrivalScenario.title,
                        recommendedLv = arrivalScenario.recommendedLv,
                        summaryText = "現在地: ${destRegion.fullTitle}"
                    )
                }
            }
        })

        dialog.show()
    }

    fun showModernArrivalScenarioBottomSheet(
        ctx: Context,
        destRegion: WorldRegion,
        scenarioId: String,
        scenarioTitle: String,
        recommendedLv: String,
        summaryText: String
    ) {
        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)
        root.addView(makePill(ctx, "📍 拠点到着 ＆ 物語イベント", "#312E81", "#C7D2FE", "#6366F1"))
        root.addView(TextView(ctx).apply {
            text = "「${destRegion.fullTitle}」に到着！"
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 4))
        })
        root.addView(TextView(ctx).apply {
            text = summaryText
            textSize = 10.8f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(ctx, 9))
        })
        root.addView(TextView(ctx).apply {
            text = "🎭 地域シナリオ『$scenarioTitle』（推奨Lv.$recommendedLv）\nこの地域で進行可能な物語があります。すぐに物語パートへ進むか、先に街の施設や準備を整えるか選べます。"
            textSize = 11.5f
            setLineSpacing(dpF(ctx, 2.5f), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
            background = roundedBg(ctx, "#131C31", "#4F46E5", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        })

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 45)
            minimumHeight = dp(ctx, 45)
            isAllCaps = false
            text = "🎭 『$scenarioTitle』へ進む"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F46E5"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
            setOnClickListener {
                dialog.dismiss()
                ctx.startActivity(
                    Intent(ctx, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, scenarioId)
                )
            }
        })
        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "🏛 先に街の施設・ショップを見る"
            textSize = 11.2f
            setTextColor(Color.parseColor("#CBD5E1"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
            setOnClickListener { dialog.dismiss() }
        })
        dialog.show()
    }

    private fun showModernAuroraSightingBottomSheet(
        ctx: Context,
        destRegion: WorldRegion,
        abyssTitle: String,
        summaryText: String,
        onInspectAbyss: () -> Unit
    ) {
        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)
        root.addView(makePill(ctx, "🌌 シャロウアビス前兆観測", "#4A044E", "#F5D0FE", "#C026D3"))
        root.addView(TextView(ctx).apply {
            text = "旅路の空に赤紫のオーロラを目撃！"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 4))
        })
        root.addView(TextView(ctx).apply {
            text = "「${destRegion.fullTitle}」へ無事到着しました。\n$summaryText\n\n到着直前、近郊の空に“奈落の魔域”（$abyssTitle）の前兆となる妖しい極光が揺らめくのを確認しました！"
            textSize = 11.2f
            setLineSpacing(dpF(ctx, 2.4f), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
            background = roundedBg(ctx, "#1E1028", "#9333EA", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        })

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 44)
            minimumHeight = dp(ctx, 44)
            isAllCaps = false
            text = "🕳 魔域タブを開いて調査する"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#9333EA"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
            setOnClickListener {
                dialog.dismiss()
                onInspectAbyss()
            }
        })
        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "街の様子を見る"
            textSize = 11.2f
            setTextColor(Color.parseColor("#CBD5E1"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
            setOnClickListener { dialog.dismiss() }
        })
        dialog.show()
    }

    fun showRemoteRegionTravelPromptBottomSheet(
        ctx: Context,
        targetRegion: WorldRegion,
        targetActionLabel: String,
        onOpenTravelPlan: () -> Unit,
        onGmInstantJumpAndOpen: () -> Unit
    ) {
        val db = Sw25Database.getInstance(ctx)
        val curId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        val allRegs = db.loadWorldRegions().filter { it.unlocked }
        val allRts = db.loadWorldRoutes()
        val curReg = allRegs.firstOrNull { it.id == curId }
        val pSize = CharacterRepository.loadPartyMembers(ctx).size.coerceAtLeast(1)
        val pv = computeQuickRouteMap(allRegs, allRts, curId, pSize)[targetRegion.id]

        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)
        root.addView(makePill(ctx, "🔭 遠隔地プレビュー中", "#172554", "#93C5FD", "#2563EB"))
        root.addView(TextView(ctx).apply {
            text = "「${targetRegion.name.substringBefore("（")}」は現在地から離れています"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 5))
        })
        root.addView(TextView(ctx).apply {
            val curName = curReg?.fullTitle ?: "現在地"
            val routeLine = pv?.let { "\n\n🧭 最短経路目安: ${it.summaryBadge(::fmtNum)}" }.orEmpty()
            text = "現在パーティは「$curName」に滞在しています。\n現地施設（$targetActionLabel）を利用するには、移動プランを選んで旅をするか、GM裁量で現在地を切り替えてください。$routeLine"
            textSize = 11.2f
            setLineSpacing(dpF(ctx, 2.4f), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = roundedBg(ctx, "#131C31", "#26334D", radiusDp = 12, strokeDp = 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        })

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 44)
            minimumHeight = dp(ctx, 44)
            isAllCaps = false
            text = "🧭 「${targetRegion.name.substringBefore("（")}」への移動プランを開く"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
            setOnClickListener {
                dialog.dismiss()
                onOpenTravelPlan()
            }
        })
        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 40)
            minimumHeight = dp(ctx, 40)
            isAllCaps = false
            text = "⚡ GM即時滞在に切り替えて利用"
            textSize = 11f
            setTextColor(Color.parseColor("#6EE7B7"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#131C31"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
            setOnClickListener {
                dialog.dismiss()
                onGmInstantJumpAndOpen()
            }
        })
        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 40)
            minimumHeight = dp(ctx, 40)
            isAllCaps = false
            text = "キャンセル"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
            setOnClickListener { dialog.dismiss() }
        })
        dialog.show()
    }

    fun showMapLayerSettingsBottomSheet(
        ctx: Context,
        onPrefsChanged: () -> Unit,
        onPickCustomHighResImage: () -> Unit,
        onResetCustomHighResImage: () -> Unit
    ) {
        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)

        fun render() {
            while (root.childCount > 1) {
                root.removeViewAt(1)
            }
            val prefs = AlframeHighResAtlasEngine.loadDisplayPrefs(ctx)
            val hasCustom = AlframeHighResAtlasEngine.hasCustomBaseMap(ctx)

            root.addView(makePill(ctx, "🏔 高解像度ハイブリッドアトラス設定", "#0C4A6E", "#7DD3FC", "#0284C7"))
            root.addView(TextView(ctx).apply {
                text = "ワールドマップ画質・表示レイヤー設定"
                textSize = 16.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 3))
            })
            root.addView(TextView(ctx).apply {
                text = "現在のベース地図: ${AlframeHighResAtlasEngine.baseMapStatusLabel(ctx)}\n最大 8.0x ズーム時はビューポート部分デコードにより省メモリで高精細描画されます。"
                textSize = 10.6f
                setLineSpacing(dpF(ctx, 2.2f), 1f)
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, 0, 0, dp(ctx, 10))
            })

            fun addSegmentedRow(title: String, options: List<String>, activeIndex: Int, onSelect: (Int) -> Unit) {
                val box = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundedBg(ctx, "#131C31", "#26334D", radiusDp = 12, strokeDp = 1)
                    setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(ctx, 8) }
                }
                box.addView(TextView(ctx).apply {
                    text = title
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setPadding(0, 0, 0, dp(ctx, 6))
                })
                val seg = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    background = roundedBg(ctx, "#0B1120", "#1E293B", radiusDp = 9, strokeDp = 1)
                    setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
                }
                options.forEachIndexed { idx, lbl ->
                    val sel = idx == activeIndex
                    seg.addView(TextView(ctx).apply {
                        text = lbl
                        textSize = 10.5f
                        gravity = Gravity.CENTER
                        setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                        setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                        background = if (sel) roundedBg(ctx, "#0284C7", "#38BDF8", radiusDp = 7, strokeDp = 1) else null
                        setPadding(dp(ctx, 6), dp(ctx, 6), dp(ctx, 6), dp(ctx, 6))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener {
                            onSelect(idx)
                            render()
                            onPrefsChanged()
                        }
                    })
                }
                box.addView(seg)
                root.addView(box)
            }

            addSegmentedRow(
                title = "🏔 地形描画スタイル",
                options = listOf("2.5K高精細レリーフ", "タクティカル暗色図"),
                activeIndex = if (prefs.showHighResRelief) 0 else 1
            ) { idx ->
                AlframeHighResAtlasEngine.saveDisplayPrefs(ctx, prefs.copy(showHighResRelief = idx == 0))
            }

            addSegmentedRow(
                title = "🗺 地方境界線・山脈／河川／砂漠名レイヤー",
                options = listOf("表示する（拡大連動）", "非表示"),
                activeIndex = if (prefs.showMacroBordersAndGeoNames) 0 else 1
            ) { idx ->
                AlframeHighResAtlasEngine.saveDisplayPrefs(ctx, prefs.copy(showMacroBordersAndGeoNames = idx == 0))
            }

            addSegmentedRow(
                title = "🚂 交通路線ネットワーク表示",
                options = listOf("全路線", "幹線(鉄道・海路)", "選択経路のみ"),
                activeIndex = prefs.routeDisplayMode
            ) { idx ->
                AlframeHighResAtlasEngine.saveDisplayPrefs(ctx, prefs.copy(routeDisplayMode = idx))
            }

            addSegmentedRow(
                title = "🏷 拠点名ラベル表示密度",
                options = listOf("自動LOD(重複回避)", "全拠点表示", "ピンのみ"),
                activeIndex = prefs.labelDensityMode
            ) { idx ->
                AlframeHighResAtlasEngine.saveDisplayPrefs(ctx, prefs.copy(labelDensityMode = idx))
            }

            // カスタム高解像度地図画像差し替えセクション（将来の改修・独自4K/8K地図適用に対応）
            val customCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(ctx, "#131C31", "#334155", radiusDp = 12, strokeDp = 1)
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
            }
            customCard.addView(TextView(ctx).apply {
                text = "🖼 カスタム高解像度ベース地図（2K / 4K / 8K 画像対応）"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
            })
            customCard.addView(TextView(ctx).apply {
                text = "お手持ちの高解像度大陸地図（PNG / WebP / JPEG）を読み込んでベース地図として適用できます。領域部分デコーダにより大容量画像でもメモリ負荷なく動作します。"
                textSize = 10.3f
                setLineSpacing(dpF(ctx, 2f), 1f)
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 3), 0, dp(ctx, 7))
            })

            val cBtnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            cBtnRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 40)
                minimumHeight = dp(ctx, 40)
                isAllCaps = false
                text = "📂 高解像度地図画像を選択"
                textSize = 10.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                    if (hasCustom) marginEnd = dp(ctx, 6)
                }
                setOnClickListener {
                    dialog.dismiss()
                    onPickCustomHighResImage()
                }
            })
            if (hasCustom) {
                cBtnRow.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 40)
                    minimumHeight = dp(ctx, 40)
                    isAllCaps = false
                    text = "標準に戻す"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#FCA5A5"))
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#450A0A"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f)
                    setOnClickListener {
                        dialog.dismiss()
                        onResetCustomHighResImage()
                    }
                })
            }
            customCard.addView(cBtnRow)
            root.addView(customCard)

            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                text = "閉じる"
                textSize = 11.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener { dialog.dismiss() }
            })
        }

        render()
        dialog.show()
    }

    fun showModernRegionalPackManagerBottomSheet(
        ctx: Context,
        packs: List<DataPackInfo>,
        onImportJson: () -> Unit,
        onExportTemplate: () -> Unit,
        onDeleteCustomPack: (DataPackInfo) -> Unit
    ) {
        val (dialog, root) = createModernBottomSheet(ctx, scrollable = true)
        root.addView(makePill(ctx, "📦 データパック ＆ MOD優先度管理", "#172554", "#93C5FD", "#2563EB"))
        root.addView(TextView(ctx).apply {
            text = "ラクシア地域拡張・サプリメント管理"
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 4))
        })
        root.addView(TextView(ctx).apply {
            text = "導入済みデータパック（計 ${packs.size} パック）。地域サプリメント（優先度100）やオリジナル地域JSON（優先度50）は基本ルルブDX（優先度10）の街・特産・移動路・NPCを衝突なく拡張・上書きします。"
            textSize = 10.8f
            setLineSpacing(dpF(ctx, 2.2f), 1f)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(ctx, 10))
        })

        // アクションボタン2列
        val actionRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }
        actionRow.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "📥 JSONパック追加"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(ctx, 6)
            }
            setOnClickListener {
                dialog.dismiss()
                onImportJson()
            }
        })
        actionRow.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "📤 雛形JSON出力"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                dialog.dismiss()
                onExportTemplate()
            }
        })
        root.addView(actionRow)

        for (p in packs) {
            val (badgeTxt, badgeBg, badgeFg) = when {
                p.priority >= 100 -> Triple("★サプリ優先 (${p.priority})", "#422006", "#FDE68A")
                p.isMaster && p.priority >= 20 -> Triple("公式拡張 (${p.priority})", "#172554", "#93C5FD")
                p.isMaster -> Triple("基本基盤 (${p.priority})", "#0F172A", "#CBD5E1")
                else -> Triple("MOD拡張 (${p.priority})", "#064E3B", "#6EE7B7")
            }
            val pRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(ctx, "#131C31", "#1E293B", radiusDp = 10, strokeDp = 1)
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 5) }
            }
            pRow.addView(makePill(ctx, badgeTxt, badgeBg, badgeFg))
            pRow.addView(TextView(ctx).apply {
                text = p.name
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (!p.isMaster) {
                pRow.addView(TextView(ctx).apply {
                    text = "削除"
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FCA5A5"))
                    background = roundedBg(ctx, "#450A0A", "#EF4444", radiusDp = 8, strokeDp = 1)
                    setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
                    setOnClickListener {
                        dialog.dismiss()
                        onDeleteCustomPack(p)
                    }
                })
            }
            root.addView(pRow)
        }

        root.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "閉じる"
            textSize = 11.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
            setOnClickListener { dialog.dismiss() }
        })
        dialog.show()
    }

    private fun quickBuyPartyRations(
        ctx: Context,
        party: List<CharacterSheet>,
        onRefresh: () -> Unit
    ) {
        if (party.isEmpty()) {
            Toast.makeText(ctx, "出撃パーティに冒険者が編成されていません", Toast.LENGTH_SHORT).show()
            return
        }
        val totalCost: Int = party.sumOf { pc -> val c: Int = if (pc.race.contains("ルーンフォーク")) 100 else 50; c }
        val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
            context = ctx,
            totalGoldCost = totalCost,
            reason = "旅の保存食／栄養カプセル（1週間分）一括補充",
            sourceTag = "自動/旅装補給",
            splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(ctx)
        )
        if (!ok) {
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            return
        }
        val freshParty = CharacterRepository.loadPartyMembers(ctx)
        for (pc in freshParty) {
            val isRf = pc.race.contains("ルーンフォーク")
            val inv = RaxiaWorldRepository.addInventoryItem(
                pc.ownedInventory.toMutableList(),
                if (isRf) "gear_dx_nutrition_capsule" else "gear_dx_rations_1w",
                if (isRf) "栄養カプセル" else "保存食（1週間分）",
                "gear",
                "野営・生活道具",
                if (isRf) 100 else 50,
                1
            )
            CharacterRepository.upsert(ctx, pc.copy(ownedInventory = inv))
        }
        onRefresh()
        Toast.makeText(ctx, "パーティ全員に1週間分の携行食を補充しました！", Toast.LENGTH_SHORT).show()
    }
}
