package com.example.sw25floating.world

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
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
 * ラクシア世界・アルフレイム大陸＆ケルディオン大陸 3階層シームレス連携ワールドマップ画面 (v29)
 * - Tier 0 (`🌍 大陸全図`): 2560×2560 QHD+ ヒルシェード＋サブピクセルベクター大陸全図（BitmapRegionDecoder部分ストリーム）
 * - Tier 1 (`🗺 地方詳細図`): ブルライト・ドーデン・オーレルム・コルガナ・東方広域の専用高解像度詳細図（密集解消座標・域外ゲートウェイ矢印連携）
 * - Tier 2 (`🏰 街区詳細図`): グランゼール・キングスフォール・ユーシズ・ヴァイスシティ・ハーヴェス等の高精細都市建築図＋ワンタップ施設入館
 */
class WorldMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_OPEN_MAP_CANVAS = "extra_open_map_canvas"
        const val EXTRA_FOCUS_REGION_ID = "extra_focus_region_id"
        const val EXTRA_INITIAL_MAP_TIER = "extra_initial_map_tier"

        const val TIER_CONTINENT = 0
        const val TIER_REGIONAL = 1
        const val TIER_CITY = 2
    }

    private lateinit var db: Sw25Database

    private lateinit var svWorldMain: ScrollView
    private lateinit var tvCurrentLoc: TextView
    private lateinit var tvCalendar: TextView
    private lateinit var containerMacroChips: LinearLayout
    private lateinit var layoutMapCanvasCard: LinearLayout
    private lateinit var btnWorldToggleMap: Button
    private lateinit var tabTierContinent: TextView
    private lateinit var tabTierRegional: TextView
    private lateinit var tabTierCity: TextView
    private lateinit var frameMapContainer: FrameLayout
    private lateinit var mapView: RaxiaMapView
    private lateinit var inlineTownMapView: TownLocalMapView
    private lateinit var tvMapRouteOverlayBadge: TextView
    private lateinit var btnMapToggleSize: Button
    private lateinit var btnMapLayerSettings: Button
    private lateinit var btnMapTierDrill: Button
    private lateinit var layoutInlineCityBuildingBar: LinearLayout
    private lateinit var tvInlineCityBuildingMeta: TextView
    private lateinit var tvInlineCityBuildingTitle: TextView
    private lateinit var btnInlineCityBuildingEnter: Button
    private lateinit var layoutMapLegendWorld: View
    private lateinit var tvMapLegendCity: View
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
    private var activeMapTier: Int = TIER_CONTINENT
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
        activeMapTier = intent.getIntExtra(EXTRA_INITIAL_MAP_TIER, TIER_CONTINENT).coerceIn(TIER_CONTINENT, TIER_CITY)
        reloadWorldData()

        val focusTarget = intent.getStringExtra(EXTRA_FOCUS_REGION_ID).orEmpty()
        selectedRegionId = if (focusTarget.isNotBlank() && allRegions.any { it.id == focusTarget }) {
            focusTarget
        } else {
            currentPartyRegionId
        }
        if (activeMapTier == TIER_REGIONAL) {
            selectedRegion()?.macroRegionId?.let { activeMacroFilterId = it }
        }
        applyMapTierState(resetCamera = true)
        refreshAllUi()
        mapView.post {
            if (activeMapTier != TIER_CITY) {
                focusMapCameraOnSelection()
            }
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
        tabTierContinent = findViewById(R.id.tab_map_tier_continent)
        tabTierRegional = findViewById(R.id.tab_map_tier_regional)
        tabTierCity = findViewById(R.id.tab_map_tier_city)
        frameMapContainer = findViewById(R.id.frame_world_map_container)
        mapView = findViewById(R.id.raxia_map_view)
        inlineTownMapView = findViewById(R.id.world_inline_town_map_view)
        inlineTownMapView.showInternalCompassBadge = false
        inlineTownMapView.alwaysCaptureTouch = true
        tvMapRouteOverlayBadge = findViewById(R.id.tv_map_route_overlay_badge)
        btnMapToggleSize = findViewById(R.id.btn_map_toggle_size)
        btnMapLayerSettings = findViewById(R.id.btn_map_layer_settings)
        btnMapTierDrill = findViewById(R.id.btn_map_tier_drill)
        layoutInlineCityBuildingBar = findViewById(R.id.layout_inline_city_building_bar)
        tvInlineCityBuildingMeta = findViewById(R.id.tv_inline_city_building_meta)
        tvInlineCityBuildingTitle = findViewById(R.id.tv_inline_city_building_title)
        btnInlineCityBuildingEnter = findViewById(R.id.btn_inline_city_building_enter)
        layoutMapLegendWorld = findViewById(R.id.layout_map_legend_world)
        tvMapLegendCity = findViewById(R.id.tv_map_legend_city)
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

    private fun resolveTargetRegionalAtlas(): AlframeHighResAtlasEngine.RegionalAtlasSpec? {
        val sel = selectedRegion()
        if (sel != null) {
            AlframeHighResAtlasEngine.findRegionalAtlasForRegionId(this, sel.id, sel.macroRegionId)?.let { return it }
        }
        if (activeMacroFilterId.isNotBlank()) {
            AlframeHighResAtlasEngine.findRegionalAtlasForMacro(this, activeMacroFilterId)?.let { return it }
        }
        return AlframeHighResAtlasEngine.getAllRegionalAtlases(this).firstOrNull()
    }

    private fun shortRegionalTitle(atlas: AlframeHighResAtlasEngine.RegionalAtlasSpec?): String {
        val t = atlas?.title ?: "地方詳細図"
        return t.removeSuffix("詳細図").removeSuffix("広域詳細図").removeSuffix("地方").trim() + "詳細"
    }

    private fun setMapTier(newTier: Int, resetCamera: Boolean = true) {
        activeMapTier = newTier.coerceIn(TIER_CONTINENT, TIER_CITY)
        applyMapTierState(resetCamera = resetCamera)
        refreshAllUi()
        if (activeMapTier == TIER_CONTINENT && resetCamera) {
            mapView.post { focusMapCameraOnSelection() }
        }
    }

    private fun applyMapTierState(resetCamera: Boolean) {
        when (activeMapTier) {
            TIER_CONTINENT -> {
                mapView.visibility = View.VISIBLE
                inlineTownMapView.visibility = View.GONE
                mapView.setRegionalAtlasMode(null, resetCamera = resetCamera)
            }
            TIER_REGIONAL -> {
                mapView.visibility = View.VISIBLE
                inlineTownMapView.visibility = View.GONE
                val atlas = resolveTargetRegionalAtlas()
                mapView.setRegionalAtlasMode(atlas, resetCamera = resetCamera)
            }
            TIER_CITY -> {
                mapView.visibility = View.GONE
                inlineTownMapView.visibility = View.VISIBLE
                if (resetCamera) {
                    inlineTownMapView.resetZoom()
                }
            }
        }
    }

    private fun enterBuildingFromInlineCityMap(region: WorldRegion, bld: TownMapAndBuildingEngine.TownBuilding) {
        sharedTownState.enteredBuildingRegionId = region.id
        sharedTownState.enteredBuildingId = bld.id
        sharedTownState.isInsideBuilding = true
        activeTabIndex = TownHubUiHelper.SUBTAB_FACILITIES
        refreshAllUi()
        svWorldMain.post {
            svWorldMain.smoothScrollTo(0, layoutWorldTabBar.top)
        }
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
            if (activeMacroFilterId.isNotBlank() && picked.macroRegionId != activeMacroFilterId) {
                activeMacroFilterId = picked.macroRegionId
            }
            if (picked.id != currentPartyRegionId) {
                activeTabIndex = TownHubUiHelper.SUBTAB_TRAVEL
            }
            if (activeMapTier == TIER_REGIONAL) {
                applyMapTierState(resetCamera = true)
            } else if (activeMapTier == TIER_CITY) {
                inlineTownMapView.resetZoom()
            }
            refreshAllUi()
            if (isMapCanvasVisible && activeMapTier != TIER_CITY) {
                mapView.post { focusMapCameraOnSelection() }
            }
        }
    }

    private fun focusMapCameraOnSelection() {
        if (activeMapTier == TIER_CITY) return
        val pv = quickRouteMap[selectedRegionId]
        if (activeMapTier == TIER_REGIONAL) {
            mapView.resetOverview()
        } else if (selectedRegionId != currentPartyRegionId && pv != null && pv.pathNodeIds.size >= 2) {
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
            if (isMapCanvasVisible && activeMapTier != TIER_CITY) {
                mapView.post { focusMapCameraOnSelection() }
            }
        }

        // 3階層パンくずタブ切替
        tabTierContinent.setOnClickListener {
            setMapTier(TIER_CONTINENT, resetCamera = true)
        }
        tabTierRegional.setOnClickListener {
            val sel = selectedRegion()
            if (sel != null && activeMacroFilterId.isNotBlank() && sel.macroRegionId != activeMacroFilterId) {
                activeMacroFilterId = sel.macroRegionId
            }
            setMapTier(TIER_REGIONAL, resetCamera = true)
        }
        tabTierCity.setOnClickListener {
            setMapTier(TIER_CITY, resetCamera = true)
        }

        btnMapTierDrill.setOnClickListener {
            when (activeMapTier) {
                TIER_CONTINENT -> setMapTier(TIER_REGIONAL, resetCamera = true)
                TIER_REGIONAL -> setMapTier(TIER_CITY, resetCamera = true)
                else -> setMapTier(TIER_REGIONAL, resetCamera = false)
            }
        }

        findViewById<Button>(R.id.btn_map_focus_current).setOnClickListener {
            selectedRegionId = currentPartyRegionId
            val cur = currentRegion()
            if (activeMacroFilterId.isNotBlank() && cur != null && cur.macroRegionId != activeMacroFilterId) {
                activeMacroFilterId = cur.macroRegionId
            }
            when (activeMapTier) {
                TIER_CONTINENT -> {
                    refreshAllUi()
                    mapView.focusOnRegionId(currentPartyRegionId, 1.95f)
                }
                TIER_REGIONAL -> {
                    applyMapTierState(resetCamera = true)
                    refreshAllUi()
                }
                TIER_CITY -> {
                    inlineTownMapView.resetZoom()
                    refreshAllUi()
                }
            }
        }

        findViewById<Button>(R.id.btn_map_overview).setOnClickListener {
            when (activeMapTier) {
                TIER_CITY -> {
                    inlineTownMapView.resetZoom()
                    updateMapOverlayBadgeText()
                }
                TIER_REGIONAL -> {
                    mapView.resetOverview()
                    updateMapOverlayBadgeText()
                }
                else -> {
                    activeMacroFilterId = ""
                    mapView.highlightedMacroId = ""
                    mapView.resetOverview()
                    refreshAllUi()
                }
            }
        }

        btnMapLayerSettings.setOnClickListener {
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
            lp.height = dp(if (isMapExpanded) 480 else 292)
            frameMapContainer.layoutParams = lp
            btnMapToggleSize.text = if (isMapExpanded) "🔽 標準枠" else "🔍 拡大枠"
            if (activeMapTier != TIER_CITY) {
                mapView.post { focusMapCameraOnSelection() }
            } else {
                inlineTownMapView.post { inlineTownMapView.invalidate() }
            }
        }

        findViewById<Button>(R.id.btn_map_zoom_in).setOnClickListener {
            if (activeMapTier == TIER_CITY) {
                inlineTownMapView.zoomBy(1.32f)
            } else {
                mapView.zoomBy(1.32f)
            }
        }
        findViewById<Button>(R.id.btn_map_zoom_out).setOnClickListener {
            if (activeMapTier == TIER_CITY) {
                inlineTownMapView.zoomBy(1f / 1.32f)
            } else {
                mapView.zoomBy(1f / 1.32f)
            }
        }

        mapView.onRegionSelected = { reg ->
            selectedRegionId = reg.id
            // 地方詳細図で隣接地方ゲートウェイピル（例: ⛵ ➔ キングスフォール方面）をタップした場合、隣接地方の詳細図へシームレスにページ遷移！
            val curAtlas = mapView.activeRegionalAtlas
            if (activeMapTier == TIER_REGIONAL && curAtlas != null && reg.id !in curAtlas.nodePositions) {
                if (activeMacroFilterId.isNotBlank()) {
                    activeMacroFilterId = reg.macroRegionId
                }
                val nextAtlas = AlframeHighResAtlasEngine.findRegionalAtlasForRegionId(this, reg.id, reg.macroRegionId)
                if (nextAtlas != null) {
                    mapView.setRegionalAtlasMode(nextAtlas, resetCamera = true)
                }
            }
            refreshAllUi()
        }

        mapView.onDrillDownToCityMap = { reg ->
            selectedRegionId = reg.id
            if (activeMapTier == TIER_CONTINENT) {
                setMapTier(TIER_REGIONAL, resetCamera = true)
            } else {
                setMapTier(TIER_CITY, resetCamera = true)
            }
        }

        mapView.onZoomChanged = {
            updateMapOverlayBadgeText()
        }

        inlineTownMapView.onZoomChanged = {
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

        when (activeMapTier) {
            TIER_CITY -> {
                val zLabel = String.format(Locale.JAPAN, "%.1fx", inlineTownMapView.currentZoomScale)
                val shortCity = sel?.name?.substringBefore("（") ?: "街区図"
                val hasHiRes = sel != null && AlframeHighResAtlasEngine.getCityBasemapSpec(this, sel.id) != null
                val hiTag = if (hasHiRes) "✨高精細" else "街区図"
                tvMapRouteOverlayBadge.text = "🏰 $shortCity $hiTag ($zLabel)"
            }
            TIER_REGIONAL -> {
                val zLabel = String.format(Locale.JAPAN, "%.1fx", mapView.currentZoomScale)
                val regTitle = mapView.activeRegionalAtlas?.title ?: "地方詳細図"
                tvMapRouteOverlayBadge.text = if (cur != null && sel != null && sel.id != cur.id && pv != null) {
                    val hop = if (pv.isDirect) pv.modeIcon() else "乗継${pv.hopCount - 1}"
                    "🧭 ${cur.name.substringBefore("（")}➔${sel.name.substringBefore("（")} ($hop ${pv.durationShort()})"
                } else {
                    "🗺 $regTitle ($zLabel)"
                }
            }
            else -> {
                val zLabel = String.format(Locale.JAPAN, "%.1fx", mapView.currentZoomScale)
                tvMapRouteOverlayBadge.text = if (cur != null && sel != null && sel.id != cur.id && pv != null) {
                    val hop = if (pv.isDirect) pv.modeIcon() else "乗継${pv.hopCount - 1}"
                    "🧭 ${cur.name.substringBefore("（")}➔${sel.name.substringBefore("（")} ($hop ${pv.durationShort()})"
                } else {
                    "🌍 アルフレイム大陸全図 ($zLabel)"
                }
            }
        }
    }

    private fun refreshTierBarAndInlineCityMap(sel: WorldRegion?) {
        val targetAtlas = resolveTargetRegionalAtlas()
        val regShort = shortRegionalTitle(targetAtlas)
        val cityShort = (sel?.name?.substringBefore("（") ?: "拠点").take(7)
        val hasHiResCity = sel != null && AlframeHighResAtlasEngine.getCityBasemapSpec(this, sel.id) != null

        tabTierContinent.text = "🌍 大陸全図"
        tabTierRegional.text = "🗺 $regShort"
        tabTierCity.text = if (hasHiResCity) "🏰 ${cityShort}✨" else "🏰 ${cityShort}街図"

        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val tierTabs = listOf(tabTierContinent, tabTierRegional, tabTierCity)
        tierTabs.forEachIndexed { idx, tv ->
            val active = idx == activeMapTier
            tv.setBackgroundResource(if (active) R.drawable.bg_tab_active else 0)
            tv.setTextColor(if (active) Color.WHITE else colSecondary)
        }

        when (activeMapTier) {
            TIER_CONTINENT -> {
                mapView.visibility = View.VISIBLE
                inlineTownMapView.visibility = View.GONE
                btnMapLayerSettings.visibility = View.VISIBLE
                layoutInlineCityBuildingBar.visibility = View.GONE
                layoutMapLegendWorld.visibility = View.VISIBLE
                tvMapLegendCity.visibility = View.GONE
                btnMapTierDrill.text = "🗺 ${regShort}へ ▸"
            }
            TIER_REGIONAL -> {
                mapView.visibility = View.VISIBLE
                inlineTownMapView.visibility = View.GONE
                btnMapLayerSettings.visibility = View.VISIBLE
                layoutInlineCityBuildingBar.visibility = View.GONE
                layoutMapLegendWorld.visibility = View.VISIBLE
                tvMapLegendCity.visibility = View.GONE
                if (targetAtlas != null && mapView.activeRegionalAtlas?.atlasId != targetAtlas.atlasId) {
                    mapView.setRegionalAtlasMode(targetAtlas, resetCamera = true)
                }
                btnMapTierDrill.text = "🏰 ${cityShort}街図へ ▸"
            }
            TIER_CITY -> {
                mapView.visibility = View.GONE
                inlineTownMapView.visibility = View.VISIBLE
                btnMapLayerSettings.visibility = View.GONE
                layoutMapLegendWorld.visibility = View.GONE
                tvMapLegendCity.visibility = View.VISIBLE
                btnMapTierDrill.text = "▴ ${regShort}へ戻る"

                if (sel != null) {
                    val townLayout = TownMapAndBuildingEngine.buildTownLayout(db, sel)
                    val selectedBld = TownHubUiHelper.ensureValidBuildingSelection(sel, townLayout.buildings, sharedTownState)
                    inlineTownMapView.layoutSpec = townLayout
                    inlineTownMapView.selectedBuildingId = selectedBld?.id.orEmpty()
                    inlineTownMapView.onBuildingTapped = { tapped ->
                        sharedTownState.enteredBuildingRegionId = sel.id
                        sharedTownState.enteredBuildingId = tapped.id
                        refreshAllUi()
                    }
                    inlineTownMapView.onBuildingEnterRequested = { tapped ->
                        enterBuildingFromInlineCityMap(sel, tapped)
                    }

                    if (selectedBld != null) {
                        val isHere = sel.id == currentPartyRegionId
                        val vipNote = if (selectedBld.importantNpcs.isNotEmpty()) {
                            " ｜ ★重要人物${selectedBld.importantNpcs.size}名"
                        } else {
                            ""
                        }
                        tvInlineCityBuildingMeta.text = "[${selectedBld.pinNumber}] 📍${selectedBld.districtName}$vipNote"
                        tvInlineCityBuildingTitle.text = "${selectedBld.icon} ${selectedBld.simpleMenuTitle}"
                        btnInlineCityBuildingEnter.text = if (isHere) "🚪 施設へ入る ›" else "👁 施設を見る ›"
                        btnInlineCityBuildingEnter.setOnClickListener {
                            enterBuildingFromInlineCityMap(sel, selectedBld)
                        }
                        layoutInlineCityBuildingBar.visibility = View.VISIBLE
                    } else {
                        layoutInlineCityBuildingBar.visibility = View.GONE
                    }
                } else {
                    layoutInlineCityBuildingBar.visibility = View.GONE
                }
            }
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
        refreshTierBarAndInlineCityMap(sel)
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
            val selected = if (macroId.isBlank()) {
                activeMacroFilterId.isBlank() && activeMapTier == TIER_CONTINENT
            } else {
                activeMacroFilterId == macroId
            }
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
                        val curSel = selectedRegion()
                        if (curSel == null || curSel.macroRegionId != macroId) {
                            val firstInMacro =
                                allRegions.firstOrNull { it.macroRegionId == macroId && it.id == currentPartyRegionId }
                                    ?: allRegions.firstOrNull { it.macroRegionId == macroId && it.regionType == "capital" }
                                    ?: allRegions.firstOrNull { it.macroRegionId == macroId }
                            if (firstInMacro != null) {
                                selectedRegionId = firstInMacro.id
                            }
                        }
                        // 地方ピルをタップすると専用の美麗な「🗺 地方詳細図」へシームレスに切り替え！
                        activeMapTier = TIER_REGIONAL
                        applyMapTierState(resetCamera = true)
                    } else {
                        activeMapTier = TIER_CONTINENT
                        applyMapTierState(resetCamera = true)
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

        val activeAtlas = if (activeMapTier == TIER_REGIONAL) mapView.activeRegionalAtlas else null
        val visibleRegions = when {
            activeMacroFilterId.isNotBlank() -> {
                allRegions.filter { it.macroRegionId == activeMacroFilterId }.sortedWith(
                    compareBy<WorldRegion>(
                        { it.id != currentPartyRegionId },
                        { it.regionType != "capital" },
                        { quickRouteMap[it.id]?.minHours ?: 999 }
                    )
                )
            }
            activeAtlas != null -> {
                allRegions.filter { it.id in activeAtlas.nodePositions }.sortedWith(
                    compareBy<WorldRegion>(
                        { it.id != currentPartyRegionId },
                        { it.regionType != "capital" },
                        { quickRouteMap[it.id]?.minHours ?: 999 }
                    )
                )
            }
            else -> {
                allRegions.sortedWith(
                    compareBy<WorldRegion>(
                        { it.id != currentPartyRegionId },
                        { it.id != selectedRegionId },
                        { quickRouteMap[it.id]?.isDirect != true },
                        { it.regionType !in setOf("capital", "city", "floating") },
                        { quickRouteMap[it.id]?.minHours ?: 999 }
                    )
                )
            }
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
                    val wasSel = (selectedRegionId == r.id)
                    selectedRegionId = r.id
                    if (wasSel && isMapCanvasVisible && activeMapTier != TIER_CITY) {
                        setMapTier(TIER_CITY, resetCamera = true)
                    } else {
                        if (activeMapTier == TIER_REGIONAL) {
                            applyMapTierState(resetCamera = false)
                        }
                        refreshAllUi()
                        if (isMapCanvasVisible && activeMapTier == TIER_CONTINENT) {
                            focusMapCameraOnSelection()
                        }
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
                    if (activeMapTier == TIER_REGIONAL) {
                        currentRegion()?.macroRegionId?.let { activeMacroFilterId = it }
                        applyMapTierState(resetCamera = true)
                    }
                } else if (sharedTownState.resetToCurrentRequested) {
                    sharedTownState.resetToCurrentRequested = false
                    sharedTownState.remoteTravelDestId = ""
                    selectedRegionId = currentPartyRegionId
                } else if (sharedTownState.remoteTravelDestId.isNotBlank() && sharedTownState.remoteTravelDestId != selectedRegionId) {
                    selectedRegionId = sharedTownState.remoteTravelDestId
                    sharedTownState.remoteTravelDestId = ""
                }
                refreshAllUi()
                if (isMapCanvasVisible && activeMapTier == TIER_CONTINENT) {
                    mapView.post { focusMapCameraOnSelection() }
                }
            },
            onSwitchToTravelForRegion = { destReg ->
                selectedRegionId = destReg.id
                activeTabIndex = TownHubUiHelper.SUBTAB_TRAVEL
                refreshAllUi()
                if (isMapCanvasVisible && activeMapTier == TIER_CONTINENT) {
                    mapView.post { focusMapCameraOnSelection() }
                }
            },
            onFocusRegionInBrowser = { spotId ->
                if (spotId.isNotBlank() && allRegions.any { it.id == spotId }) {
                    selectedRegionId = spotId
                }
                isMapCanvasVisible = true
                refreshAllUi()
                if (activeMapTier == TIER_CONTINENT) {
                    mapView.post { focusMapCameraOnSelection() }
                }
                svWorldMain.post { svWorldMain.smoothScrollTo(0, 0) }
            },
            onOpenRegionalMap = { targetReg ->
                selectedRegionId = targetReg.id
                activeMacroFilterId = targetReg.macroRegionId
                isMapCanvasVisible = true
                setMapTier(TIER_REGIONAL, resetCamera = true)
                svWorldMain.post { svWorldMain.smoothScrollTo(0, 0) }
            }
        )
    }

    private fun performDirectArrival(destRegion: WorldRegion) {
        RaxiaWorldRepository.setPartyRegion(this, destRegion.id)
        currentPartyRegionId = destRegion.id
        selectedRegionId = destRegion.id
        if (activeMacroFilterId.isNotBlank()) {
            activeMacroFilterId = destRegion.macroRegionId
        }
        RaxiaWorldRepository.appendTravelLog(this, "【拠点到着】${destRegion.fullTitle} へ即時移動しました。")
        reloadWorldData()
        activeTabIndex = TownHubUiHelper.SUBTAB_FACILITIES
        if (activeMapTier == TIER_REGIONAL) {
            applyMapTierState(resetCamera = true)
        }
        refreshAllUi()
        if (isMapCanvasVisible && activeMapTier == TIER_CONTINENT) {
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
