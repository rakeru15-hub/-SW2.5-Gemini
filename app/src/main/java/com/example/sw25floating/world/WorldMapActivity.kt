package com.example.sw25floating.world

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.data.DataPackImporter
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldMacroRegion
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.data.WorldRoute
import com.example.sw25floating.scenario.ScenarioSaveRepository
import java.text.NumberFormat
import java.util.Locale

/**
 * ラクシア世界・アルフレイム大陸＆ケルディオン大陸 ワールドマップ統合画面 (v27 モダン刷新版)
 * - インタラクティブ大陸アトラス（沿岸浅海グロー・山脈河川・現在地➔目的地ルート発光ハイライト・スマートラベル衝突回避）
 * - 検索・フィルタ・所要時間/運賃比較つき「目的地エクスプローラー」BottomSheet
 * - TownHubUiHelper / WorldTravelUiHelper と完全統合された5機能タブ（施設 / 街図 / 移動 / 名鑑 / 魔域）
 * - 地域サプリメント＆MOD拡張データパック（priority優先上書き）のモダンBottomSheet管理
 */
class WorldMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_OPEN_MAP_CANVAS = "extra_open_map_canvas"
        const val EXTRA_FOCUS_REGION_ID = "extra_focus_region_id"
    }

    private lateinit var db: Sw25Database

    private lateinit var svWorldMain: ScrollView
    private lateinit var tvCurrentLoc: TextView
    private lateinit var tvCalendar: TextView
    private lateinit var containerMacroChips: LinearLayout
    private lateinit var layoutMapCanvasCard: LinearLayout
    private lateinit var btnWorldToggleMap: Button
    private lateinit var frameMapContainer: FrameLayout
    private lateinit var mapView: RaxiaMapView
    private lateinit var tvMapRouteOverlayBadge: TextView
    private lateinit var btnMapToggleSize: Button
    private lateinit var containerRegionQuickChips: LinearLayout
    private lateinit var tvSelectedTitle: TextView
    private lateinit var tvSelectedBadge: TextView
    private lateinit var tvSelectedMeta: TextView
    private lateinit var tvSelectedRoutePreview: TextView
    private lateinit var layoutRemoteQuickActions: LinearLayout
    private lateinit var layoutWorldTabBar: View
    private lateinit var tabs: List<TextView>
    private lateinit var containerTabContent: LinearLayout

    private var macroRegions: List<WorldMacroRegion> = emptyList()
    private var allRegions: List<WorldRegion> = emptyList()
    private var allRoutes: List<WorldRoute> = emptyList()
    private var quickRouteMap: Map<String, WorldTravelUiHelper.QuickRoutePreview> = emptyMap()

    private var currentPartyRegionId: String = "bullight_harves"
    private var selectedRegionId: String = "bullight_harves"
    private var activeMacroFilterId: String = "" // "" = 全域
    private var activeTabIndex: Int = 0          // 0:施設, 1:街図, 2:移動, 3:名鑑, 4:魔域
    private var npcScopeMode: Int = 0            // 0:この街, 1:この地方全域, 2:大陸全NPC
    private var isMapCanvasVisible: Boolean = true
    private var isMapExpanded: Boolean = false
    private val sharedTownState = TownHubUiHelper.State()
    private var isTravelLogExpanded: Boolean = false

    private val importCustomMapLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                val (ok, msg) = AlframeHighResAtlasEngine.importCustomBaseMap(this, uri)
                mapView.reloadAtlasAssetsAndPrefs()
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                if (ok) refreshAllUi()
            }
        }

    private val importSupplementLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val summary = DataPackImporter.importJsonPack(db, raw)
                        mapView.reloadAtlasAssetsAndPrefs()
                        reloadWorldData()
                        refreshAllUi()
                        Toast.makeText(this, summary.toDisplayMessage(), Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "データパック読込失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

    private val exportTemplateLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
            if (uri != null) {
                try {
                    val sample = DataPackImporter.buildSampleModTemplateJson()
                    contentResolver.openOutputStream(uri)?.use { it.write(sample.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "地域拡張JSONテンプレートを書き出しました！", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "書き出し失敗: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_world_map)

        db = Sw25Database.getInstance(this)
        bindViews()
        setupTopAndMapControls()

        activeTabIndex = intent.getIntExtra(EXTRA_INITIAL_TAB, 0).coerceIn(0, 4)
        isMapCanvasVisible = intent.getBooleanExtra(EXTRA_OPEN_MAP_CANVAS, true)
        reloadWorldData()

        val focusTarget = intent.getStringExtra(EXTRA_FOCUS_REGION_ID).orEmpty()
        if (focusTarget.isNotBlank() && allRegions.any { it.id == focusTarget }) {
            selectedRegionId = focusTarget
        } else {
            selectedRegionId = currentPartyRegionId
        }
        refreshAllUi()
        mapView.post {
            focusMapCameraOnSelection()
        }
    }

    override fun onResume() {
        super.onResume()
        val victory = RaxiaWorldRepository.consumePendingCombatVictory(this)
        reloadWorldData()
        if (victory != null) {
            when (victory.sourceKind) {
                "abyss_guardian", "northern_abyss" -> {
                    activeTabIndex = TownHubUiHelper.SUBTAB_ABYSS
                    selectedRegionId = victory.regionId.ifBlank { currentPartyRegionId }
                    Toast.makeText(this, "🏆 守護魔神を撃破！〈奈落の核〉を破壊してアビスシャードを回収できます！", Toast.LENGTH_LONG).show()
                }
                "guild_quest" -> {
                    Toast.makeText(this, "🏆 依頼標的を討伐！冒険者ギルドで達成報告を行えます！", Toast.LENGTH_LONG).show()
                }
            }
        }
        refreshAllUi()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun dpF(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun pillBg(fillHex: String, strokeHex: String? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(999f)
            setColor(Color.parseColor(fillHex))
            if (!strokeHex.isNullOrBlank()) {
                setStroke(dp(1), Color.parseColor(strokeHex))
            }
        }

    private fun bindViews() {
        svWorldMain = findViewById(R.id.sv_world_main)
        tvCurrentLoc = findViewById(R.id.tv_world_current_loc)
        tvCalendar = findViewById(R.id.tv_world_calendar)
        containerMacroChips = findViewById(R.id.container_macro_chips)
        layoutMapCanvasCard = findViewById(R.id.layout_world_map_canvas_card)
        btnWorldToggleMap = findViewById(R.id.btn_world_toggle_map)
        frameMapContainer = findViewById(R.id.frame_world_map_container)
        mapView = findViewById(R.id.raxia_map_view)
        tvMapRouteOverlayBadge = findViewById(R.id.tv_map_route_overlay_badge)
        btnMapToggleSize = findViewById(R.id.btn_map_toggle_size)
        containerRegionQuickChips = findViewById(R.id.container_region_quick_chips)
        tvSelectedTitle = findViewById(R.id.tv_selected_region_title)
        tvSelectedBadge = findViewById(R.id.tv_selected_region_badge)
        tvSelectedMeta = findViewById(R.id.tv_selected_region_meta)
        tvSelectedRoutePreview = findViewById(R.id.tv_selected_route_preview)
        layoutRemoteQuickActions = findViewById(R.id.layout_remote_quick_actions)
        layoutWorldTabBar = findViewById(R.id.layout_world_tab_bar)
        tabs = listOf(
            findViewById(R.id.tab_world_town),
            findViewById(R.id.tab_world_town_map),
            findViewById(R.id.tab_world_travel),
            findViewById(R.id.tab_world_npcs),
            findViewById(R.id.tab_world_abyss)
        )
        containerTabContent = findViewById(R.id.container_world_tab_content)
    }

    private fun openDestinationSearchSheet() {
        val cur = currentRegion() ?: return
        WorldTravelUiHelper.showDestinationExplorerBottomSheet(
            ctx = this,
            db = db,
            currentPartyRegion = cur,
            selectedRegionId = selectedRegionId,
            allRegions = allRegions,
            macroRegions = macroRegions,
            allRoutes = allRoutes,
            initialMacroFilterId = activeMacroFilterId
        ) { picked ->
            selectedRegionId = picked.id
            if (picked.id != currentPartyRegionId) {
                activeTabIndex = TownHubUiHelper.SUBTAB_TRAVEL
            }
            refreshAllUi()
            if (isMapCanvasVisible) {
                mapView.post { focusMapCameraOnSelection() }
            }
        }
    }

    private fun focusMapCameraOnSelection() {
        val pv = quickRouteMap[selectedRegionId]
        if (selectedRegionId != currentPartyRegionId && pv != null && pv.pathNodeIds.size >= 2) {
            mapView.focusOnRoute(pv.pathNodeIds)
        } else {
            mapView.focusOnRegionId(selectedRegionId, 1.85f)
        }
    }

    private fun setupTopAndMapControls() {
        findViewById<Button>(R.id.btn_world_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_world_search_dest).setOnClickListener { openDestinationSearchSheet() }
        findViewById<Button>(R.id.btn_world_mod_pack).setOnClickListener { showModernPackManagerSheet() }

        btnWorldToggleMap.setOnClickListener {
            isMapCanvasVisible = !isMapCanvasVisible
            refreshAllUi()
            if (isMapCanvasVisible) {
                mapView.post { focusMapCameraOnSelection() }
            }
        }

        findViewById<Button>(R.id.btn_map_focus_current).setOnClickListener {
            selectedRegionId = currentPartyRegionId
            refreshAllUi()
            mapView.focusOnRegionId(currentPartyRegionId, 1.95f)
        }
        findViewById<Button>(R.id.btn_map_overview).setOnClickListener {
            activeMacroFilterId = ""
            mapView.highlightedMacroId = ""
            mapView.resetOverview()
            refreshAllUi()
        }
        findViewById<Button>(R.id.btn_map_layer_settings).setOnClickListener {
            WorldTravelUiHelper.showMapLayerSettingsBottomSheet(
                ctx = this,
                onPrefsChanged = {
                    mapView.reloadAtlasAssetsAndPrefs()
                    updateMapOverlayBadgeText()
                },
                onPickCustomHighResImage = {
                    importCustomMapLauncher.launch(arrayOf("image/*"))
                },
                onResetCustomHighResImage = {
                    AlframeHighResAtlasEngine.resetCustomBaseMap(this)
                    mapView.reloadAtlasAssetsAndPrefs()
                    Toast.makeText(this, "標準2.5K高精細アトラス地図に戻しました", Toast.LENGTH_SHORT).show()
                }
            )
        }
        btnMapToggleSize.setOnClickListener {
            isMapExpanded = !isMapExpanded
            val lp = frameMapContainer.layoutParams
            lp.height = dp(if (isMapExpanded) 470 else 270)
            frameMapContainer.layoutParams = lp
            btnMapToggleSize.text = if (isMapExpanded) "🔽 標準枠" else "🔍 拡大枠"
            mapView.post { focusMapCameraOnSelection() }
        }
        findViewById<Button>(R.id.btn_map_zoom_in).setOnClickListener {
            mapView.zoomBy(1.32f)
        }
        findViewById<Button>(R.id.btn_map_zoom_out).setOnClickListener {
            mapView.zoomBy(1f / 1.32f)
        }

        mapView.onRegionSelected = { reg ->
            selectedRegionId = reg.id
            refreshAllUi()
        }
        mapView.onZoomChanged = {
            updateMapOverlayBadgeText()
        }

        findViewById<Button>(R.id.btn_go_travel_tab).setOnClickListener {
            activeTabIndex = TownHubUiHelper.SUBTAB_TRAVEL
            refreshAllUi()
            svWorldMain.post {
                svWorldMain.smoothScrollTo(0, layoutWorldTabBar.top)
            }
        }
        findViewById<Button>(R.id.btn_gm_instant_jump).setOnClickListener {
            val target = selectedRegion() ?: return@setOnClickListener
            if (WorldTravelUiHelper.checkViscuneRiverExitLock(
                    ctx = this,
                    currentPartyRegionId = currentPartyRegionId,
                    destRegion = target,
                    allowGmForceOverride = true,
                    onGmForced = { performDirectArrival(target) }
                )
            ) {
                return@setOnClickListener
            }
            performDirectArrival(target)
        }

        tabs.forEachIndexed { idx, tv ->
            tv.setOnClickListener {
                activeTabIndex = idx
                refreshTabBarVisuals()
                renderActiveTabContent()
            }
        }
    }

    private fun reloadWorldData() {
        macroRegions = db.loadWorldMacroRegions()
        allRegions = db.loadWorldRegions().filter { it.unlocked }
        allRoutes = db.loadWorldRoutes()
        currentPartyRegionId = RaxiaWorldRepository.getCurrentPartyRegionId(this)
        if (allRegions.none { it.id == selectedRegionId }) {
            selectedRegionId = currentPartyRegionId
        }
        val partySize = activeParty().size.coerceAtLeast(1)
        quickRouteMap = WorldTravelUiHelper.computeQuickRouteMap(
            allRegions = allRegions,
            allRoutes = allRoutes,
            fromRegionId = currentPartyRegionId,
            partySize = partySize
        )

        val activeAbysses = RaxiaWorldRepository.loadActiveShallowAbysses(this)
            .values.filter { it.stage < 3 }.map { it.regionId }.toSet()

        mapView.macroRegions = macroRegions
        mapView.regions = allRegions
        mapView.routes = allRoutes
        mapView.currentPartyRegionId = currentPartyRegionId
        mapView.selectedRegionId = selectedRegionId
        mapView.highlightedMacroId = activeMacroFilterId
        mapView.activeAbyssRegionIds = activeAbysses
    }

    private fun currentRegion(): WorldRegion? =
        allRegions.firstOrNull { it.id == currentPartyRegionId } ?: allRegions.firstOrNull()

    private fun selectedRegion(): WorldRegion? =
        allRegions.firstOrNull { it.id == selectedRegionId } ?: currentRegion()

    private fun activeParty(): List<CharacterSheet> {
        val all = CharacterRepository.loadAll(this)
        return all.filter { it.inParty }.ifEmpty { all.take(1) }
    }

    private fun updateMapOverlayBadgeText() {
        val cur = currentRegion()
        val sel = selectedRegion()
        val pv = quickRouteMap[selectedRegionId]
        val zLabel = String.format(Locale.JAPAN, "%.1fx", mapView.currentZoomScale)
        tvMapRouteOverlayBadge.text = if (cur != null && sel != null && sel.id != cur.id && pv != null) {
            val hop = if (pv.isDirect) pv.modeIcon() else "乗継${pv.hopCount - 1}"
            "🧭 ${cur.name.substringBefore("（")}➔${sel.name.substringBefore("（")} ($hop ${pv.durationShort()})"
        } else if (activeMacroFilterId.isNotBlank()) {
            val mName = macroRegions.firstOrNull { it.id == activeMacroFilterId }?.name ?: "地方図"
            "🗺 $mName ($zLabel)"
        } else {
            "🌍 ラクシア大陸全図 ($zLabel)"
        }
    }

    private fun refreshAllUi() {
        val cur = currentRegion()
        val sel = selectedRegion()
        val cal = RaxiaWorldRepository.loadCalendar(this)

        layoutMapCanvasCard.visibility = if (isMapCanvasVisible) View.VISIBLE else View.GONE
        btnWorldToggleMap.text = if (isMapCanvasVisible) "🗺 隠す" else "🗺 地図"
        tvCurrentLoc.text = "📍 ${cur?.fullTitle ?: "未設定"}"
        tvCalendar.text = cal.formatDisplay()

        val activeRoutePreview = quickRouteMap[selectedRegionId]
        val routePath = if (selectedRegionId != currentPartyRegionId && activeRoutePreview != null) {
            activeRoutePreview.pathNodeIds
        } else {
            emptyList()
        }

        mapView.currentPartyRegionId = currentPartyRegionId
        mapView.selectedRegionId = selectedRegionId
        mapView.highlightedMacroId = activeMacroFilterId
        mapView.highlightedRouteNodeIds = routePath
        mapView.invalidate()
        updateMapOverlayBadgeText()

        renderMacroChips()
        renderQuickRegionChips()

        if (sel != null) {
            val macroName = macroRegions.firstOrNull { it.id == sel.macroRegionId }?.name ?: sel.macroRegionId
            val (typeLabel, _, _) = WorldTravelUiHelper.regionTypeBadgeInfo(sel.regionType)
            tvSelectedTitle.text = sel.fullTitle
            val isHere = sel.id == currentPartyRegionId
            tvSelectedBadge.text = if (isHere) "📍 現在地" else "🎯 目的地候補"
            tvSelectedBadge.setTextColor(
                ContextCompat.getColor(this, if (isHere) R.color.accent_green else R.color.accent_amber)
            )
            tvSelectedMeta.text = "$typeLabel ｜ $macroName ｜ 推奨Lv.${sel.recommendedLv} ｜ ${sel.defenseSwordLabel()}"

            if (!isHere && activeRoutePreview != null) {
                val regById = allRegions.associateBy { it.id }
                val viaNames = if (activeRoutePreview.pathNodeIds.size >= 3) {
                    val mids = activeRoutePreview.pathNodeIds.subList(1, activeRoutePreview.pathNodeIds.lastIndex)
                        .mapNotNull { regById[it]?.name?.substringBefore("（") }
                    if (mids.isNotEmpty()) "（経由: ${mids.joinToString(" ➔ ")}）" else ""
                } else {
                    ""
                }
                tvSelectedRoutePreview.text = "🧭 現在地から: ${activeRoutePreview.summaryBadge(::fmtNum)}$viaNames"
                tvSelectedRoutePreview.visibility = View.VISIBLE
            } else {
                tvSelectedRoutePreview.visibility = View.GONE
            }
            layoutRemoteQuickActions.visibility = if (isHere) View.GONE else View.VISIBLE
        }

        refreshTabBarVisuals()
        renderActiveTabContent()
    }

    private fun refreshTabBarVisuals() {
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        tabs.forEachIndexed { idx, tv ->
            val active = idx == activeTabIndex
            tv.setBackgroundResource(if (active) R.drawable.bg_tab_active else 0)
            tv.setTextColor(if (active) Color.WHITE else colSecondary)
        }
    }

    private fun renderMacroChips() {
        containerMacroChips.removeAllViews()

        fun addChip(macroId: String, label: String, macroObj: WorldMacroRegion?) {
            val selected = activeMacroFilterId == macroId
            containerMacroChips.addView(TextView(this).apply {
                text = label
                textSize = 10.8f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (selected) "#FFFFFF" else "#94A3B8"))
                background = pillBg(
                    fillHex = if (selected) "#0284C7" else "#131C31",
                    strokeHex = if (selected) "#38BDF8" else "#26334D"
                )
                setPadding(dp(11), dp(5), dp(11), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(5) }
                setOnClickListener {
                    activeMacroFilterId = macroId
                    mapView.highlightedMacroId = macroId
                    if (macroObj != null) {
                        mapView.focusOnMacroBounds(macroObj)
                        val firstInMacro = allRegions.firstOrNull { it.macroRegionId == macroId && it.id == currentPartyRegionId }
                            ?: allRegions.firstOrNull { it.macroRegionId == macroId }
                        if (firstInMacro != null) {
                            selectedRegionId = firstInMacro.id
                        }
                    } else {
                        mapView.resetOverview()
                    }
                    refreshAllUi()
                }
            })
        }

        addChip("", "🌍 全大陸 (${allRegions.size})", null)
        for (m in macroRegions) {
            val cnt = allRegions.count { it.macroRegionId == m.id }
            val shortName = m.name.removeSuffix("地方").removePrefix("“帰らずの大地”")
            addChip(m.id, "$shortName ($cnt)", m)
        }
    }

    private fun renderQuickRegionChips() {
        containerRegionQuickChips.removeAllViews()

        // 先頭にワンタップ検索ピルを配置
        containerRegionQuickChips.addView(TextView(this).apply {
            text = "🔍 一覧・検索"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = pillBg("#0C4A6E", "#0284C7")
            setPadding(dp(10), dp(5), dp(10), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(5) }
            setOnClickListener { openDestinationSearchSheet() }
        })

        // 全大陸表示時は「現在地 ➔ 選択中 ➔ 直通隣接都市 ➔ 首都・主要都市 ➔ その他」の優先順で並べ、即座にアクセス可能にする
        val visibleRegions = if (activeMacroFilterId.isBlank()) {
            allRegions.sortedWith(
                compareBy<WorldRegion>(
                    { it.id != currentPartyRegionId },
                    { it.id != selectedRegionId },
                    { quickRouteMap[it.id]?.isDirect != true },
                    { it.regionType !in setOf("capital", "city", "floating") },
                    { quickRouteMap[it.id]?.minHours ?: 999 }
                )
            )
        } else {
            allRegions.filter { it.macroRegionId == activeMacroFilterId }.sortedWith(
                compareBy<WorldRegion>(
                    { it.id != currentPartyRegionId },
                    { it.regionType != "capital" },
                    { quickRouteMap[it.id]?.minHours ?: 999 }
                )
            )
        }

        for (r in visibleRegions) {
            val isSel = r.id == selectedRegionId
            val isCur = r.id == currentPartyRegionId
            val pv = quickRouteMap[r.id]
            val short = r.name.substringBefore("（")
            val prefix = when {
                isCur -> "📍"
                isSel -> "🎯"
                pv?.isDirect == true -> "⚡"
                r.regionType == "capital" -> "★"
                r.regionType == "abyss" -> "🕳"
                else -> ""
            }
            val fillHex = when {
                isSel && isCur -> "#065F46"
                isSel -> "#422006"
                isCur -> "#082F26"
                else -> "#131C31"
            }
            val strokeHex = when {
                isSel && isCur -> "#34D399"
                isSel -> "#F59E0B"
                isCur -> "#10B981"
                pv?.isDirect == true -> "#0369A1"
                else -> "#1E293B"
            }
            val textHex = when {
                isCur -> "#6EE7B7"
                isSel -> "#FDE68A"
                pv?.isDirect == true -> "#BAE6FD"
                else -> "#94A3B8"
            }

            containerRegionQuickChips.addView(TextView(this).apply {
                text = "$prefix$short"
                textSize = 10.5f
                setTypeface(null, if (isSel || isCur) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(textHex))
                background = pillBg(fillHex, strokeHex)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(4) }
                setOnClickListener {
                    selectedRegionId = r.id
                    refreshAllUi()
                    if (isMapCanvasVisible) {
                        focusMapCameraOnSelection()
                    }
                }
            })
        }
    }

    private fun renderActiveTabContent() {
        containerTabContent.removeAllViews()
        val sel = selectedRegion() ?: return
        val cur = currentRegion() ?: sel
        sharedTownState.subTabIndex = activeTabIndex
        sharedTownState.npcScopeMode = npcScopeMode
        sharedTownState.isTravelLogExpanded = isTravelLogExpanded
        TownHubUiHelper.renderActiveSubTabInto(
            ctx = this,
            db = db,
            container = containerTabContent,
            viewedRegion = sel,
            currentPartyRegion = cur,
            allRegions = allRegions,
            macroRegions = macroRegions,
            allRoutes = allRoutes,
            state = sharedTownState,
            showDestinationPickerInTravel = true,
            onRefresh = {
                activeTabIndex = sharedTownState.subTabIndex
                npcScopeMode = sharedTownState.npcScopeMode
                isTravelLogExpanded = sharedTownState.isTravelLogExpanded
                val prevPartyReg = currentPartyRegionId
                reloadWorldData()
                if (currentPartyRegionId != prevPartyReg) {
                    selectedRegionId = currentPartyRegionId
                    activeTabIndex = TownHubUiHelper.SUBTAB_FACILITIES
                    sharedTownState.remoteTravelDestId = ""
                    sharedTownState.resetToCurrentRequested = false
                } else if (sharedTownState.resetToCurrentRequested) {
                    sharedTownState.resetToCurrentRequested = false
                    sharedTownState.remoteTravelDestId = ""
                    selectedRegionId = currentPartyRegionId
                } else if (sharedTownState.remoteTravelDestId.isNotBlank() && sharedTownState.remoteTravelDestId != selectedRegionId) {
                    selectedRegionId = sharedTownState.remoteTravelDestId
                    sharedTownState.remoteTravelDestId = ""
                }
                refreshAllUi()
                if (isMapCanvasVisible) {
                    mapView.post { focusMapCameraOnSelection() }
                }
            },
            onSwitchToTravelForRegion = { destReg ->
                selectedRegionId = destReg.id
                activeTabIndex = TownHubUiHelper.SUBTAB_TRAVEL
                refreshAllUi()
                if (isMapCanvasVisible) {
                    mapView.post { focusMapCameraOnSelection() }
                }
            },
            onFocusRegionInBrowser = { spotId ->
                if (spotId.isNotBlank() && allRegions.any { it.id == spotId }) {
                    selectedRegionId = spotId
                }
                isMapCanvasVisible = true
                refreshAllUi()
                mapView.post { focusMapCameraOnSelection() }
                svWorldMain.post { svWorldMain.smoothScrollTo(0, 0) }
            }
        )
    }

    private fun performDirectArrival(destRegion: WorldRegion) {
        RaxiaWorldRepository.setPartyRegion(this, destRegion.id)
        currentPartyRegionId = destRegion.id
        selectedRegionId = destRegion.id
        RaxiaWorldRepository.appendTravelLog(this, "【拠点到着】${destRegion.fullTitle} へ即時移動しました。")
        reloadWorldData()
        activeTabIndex = TownHubUiHelper.SUBTAB_FACILITIES
        refreshAllUi()
        if (isMapCanvasVisible) {
            mapView.focusOnRegionId(destRegion.id, 1.9f)
        }
        val entry = ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, destRegion.id)
        if (entry != null) {
            RaxiaWorldRepository.appendTravelLog(
                this,
                "【物語発生】「${destRegion.fullTitle}」到着に伴い『${entry.title}』が発生！"
            )
            WorldTravelUiHelper.showModernArrivalScenarioBottomSheet(
                ctx = this,
                destRegion = destRegion,
                scenarioId = entry.scenarioId,
                scenarioTitle = entry.title,
                recommendedLv = entry.recommendedLv,
                summaryText = "GM即時移動により「${destRegion.fullTitle}」へ到着しました。"
            )
        } else {
            Toast.makeText(this, "📍 現在地を「${destRegion.fullTitle}」に移動しました", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showModernPackManagerSheet() {
        val packs = db.listDataPacks()
        WorldTravelUiHelper.showModernRegionalPackManagerBottomSheet(
            ctx = this,
            packs = packs,
            onImportJson = {
                importSupplementLauncher.launch(arrayOf("application/json", "text/*"))
            },
            onExportTemplate = {
                exportTemplateLauncher.launch("sw25_raxia_region_template.json")
            },
            onDeleteCustomPack = { target ->
                DataPackImporter.deletePack(db, target.packId)
                mapView.reloadAtlasAssetsAndPrefs()
                reloadWorldData()
                refreshAllUi()
                Toast.makeText(this, "「${target.name}」を削除しました", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
