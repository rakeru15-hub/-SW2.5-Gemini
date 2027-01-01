package com.example.sw25floating.world

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.data.DataPackImporter
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldFacility
import com.example.sw25floating.data.WorldMacroRegion
import com.example.sw25floating.data.WorldNpc
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.data.WorldRoute
import com.example.sw25floating.scenario.GmScenarioActivity
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.scenario.CyrekodeScenarioEngine
import com.example.sw25floating.scenario.DemonsLineCampaignEngine
import com.example.sw25floating.scenario.GriffonRoadCampaignEngine
import com.example.sw25floating.scenario.KingsfallScenarioEngine
import com.example.sw25floating.scenario.ViceCityCampaignEngine
import com.example.sw25floating.scenario.YushizAcademyEngine
import org.json.JSONObject
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.StyledChoiceDialog
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * ラクシア世界・アルフレイム大陸＆ケルディオン大陸 ワールドマップ統合画面
 * - 街・風土・神聖魔法勢力圏・店舗（地域特産）・宿屋・ギルド・神殿・鍛冶工房・闘技場
 * - 多様な移動手段（徒歩・乗合馬車・荷馬車チャーター・騎獣・魔動列車・魔船艇・渡し舟・砂上船・飛空船・テレポーター）＆自動乗継案内
 * - 各地方の有名人NPC全35名＋拡張NPC閲覧＆名誉点コネクション取得
 * - 北方“奈落”遠征 ＆ 各地の“奈落の魔域”（シャロウアビス）血盤判別・守護魔神戦・〈奈落の核〉破壊・アビス強化工房
 * - 今後の地域サプリメントJSONデータ（priority優先上書き・拡張）のワンタップ取込・雛形出力
 */
class WorldMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_OPEN_MAP_CANVAS = "extra_open_map_canvas"
        const val EXTRA_FOCUS_REGION_ID = "extra_focus_region_id"
    }

    private lateinit var db: Sw25Database

    private lateinit var tvCurrentLoc: TextView
    private lateinit var tvCalendar: TextView
    private lateinit var containerMacroChips: LinearLayout
    private lateinit var layoutMapCanvasCard: LinearLayout
    private lateinit var btnWorldToggleMap: Button
    private lateinit var frameMapContainer: FrameLayout
    private lateinit var mapView: RaxiaMapView
    private lateinit var btnMapToggleSize: Button
    private lateinit var containerRegionQuickChips: LinearLayout
    private lateinit var tvSelectedTitle: TextView
    private lateinit var tvSelectedBadge: TextView
    private lateinit var tvSelectedMeta: TextView
    private lateinit var layoutRemoteQuickActions: LinearLayout
    private lateinit var tabs: List<TextView>
    private lateinit var containerTabContent: LinearLayout

    private var macroRegions: List<WorldMacroRegion> = emptyList()
    private var allRegions: List<WorldRegion> = emptyList()
    private var allRoutes: List<WorldRoute> = emptyList()

    private var currentPartyRegionId: String = "bullight_harves"
    private var selectedRegionId: String = "bullight_harves"
    private var activeMacroFilterId: String = "" // "" = 全域
    private var activeTabIndex: Int = 0          // 0:街・施設, 1:移動, 2:NPC, 3:アビス
    private var npcScopeMode: Int = 0            // 0:この街, 1:この地方全域, 2:大陸全NPC
    private var isMapCanvasVisible: Boolean = false
    private var isMapExpanded: Boolean = false
    private val sharedTownState = TownHubUiHelper.State()
    private var isTravelLogExpanded: Boolean = false
    private var pendingArrivalScenarioRegionId: String = ""

    private val importSupplementLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val summary = DataPackImporter.importJsonPack(db, raw)
                        reloadWorldData()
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
        setupTopControls()

        activeTabIndex = intent.getIntExtra(EXTRA_INITIAL_TAB, 0).coerceIn(0, 3)
        isMapCanvasVisible = intent.getBooleanExtra(EXTRA_OPEN_MAP_CANVAS, false)
        reloadWorldData()

        val focusTarget = intent.getStringExtra(EXTRA_FOCUS_REGION_ID).orEmpty()
        if (focusTarget.isNotBlank() && allRegions.any { it.id == focusTarget }) {
            selectedRegionId = focusTarget
        } else {
            selectedRegionId = currentPartyRegionId
        }
        mapView.selectedRegionId = selectedRegionId
        mapView.post { mapView.focusOnRegionId(selectedRegionId, 1.75f) }
        refreshAllUi()
        if (pendingArrivalScenarioRegionId.isNotBlank()) {
            val destId = pendingArrivalScenarioRegionId
            pendingArrivalScenarioRegionId = ""
            allRegions.firstOrNull { it.id == destId }?.let { destReg ->
                onPartyArrivedAtRegion(destReg)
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
                    activeTabIndex = 3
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

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun bindViews() {
        tvCurrentLoc = findViewById(R.id.tv_world_current_loc)
        tvCalendar = findViewById(R.id.tv_world_calendar)
        containerMacroChips = findViewById(R.id.container_macro_chips)
        layoutMapCanvasCard = findViewById(R.id.layout_world_map_canvas_card)
        btnWorldToggleMap = findViewById(R.id.btn_world_toggle_map)
        frameMapContainer = findViewById(R.id.frame_world_map_container)
        mapView = findViewById(R.id.raxia_map_view)
        btnMapToggleSize = findViewById(R.id.btn_map_toggle_size)
        containerRegionQuickChips = findViewById(R.id.container_region_quick_chips)
        tvSelectedTitle = findViewById(R.id.tv_selected_region_title)
        tvSelectedBadge = findViewById(R.id.tv_selected_region_badge)
        tvSelectedMeta = findViewById(R.id.tv_selected_region_meta)
        layoutRemoteQuickActions = findViewById(R.id.layout_remote_quick_actions)
        tabs = listOf(
            findViewById(R.id.tab_world_town),
            findViewById(R.id.tab_world_travel),
            findViewById(R.id.tab_world_npcs),
            findViewById(R.id.tab_world_abyss)
        )
        containerTabContent = findViewById(R.id.container_world_tab_content)
    }

    private fun setupTopControls() {
        findViewById<Button>(R.id.btn_world_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_world_mod_pack).setOnClickListener { showRegionalPackManagerDialog() }
        btnWorldToggleMap.setOnClickListener {
            isMapCanvasVisible = !isMapCanvasVisible
            refreshAllUi()
            if (isMapCanvasVisible) {
                mapView.post { mapView.focusOnRegionId(selectedRegionId, 1.75f) }
            }
        }

        findViewById<Button>(R.id.btn_map_focus_current).setOnClickListener {
            selectedRegionId = currentPartyRegionId
            mapView.selectedRegionId = selectedRegionId
            mapView.focusOnRegionId(currentPartyRegionId, 1.95f)
            refreshAllUi()
        }
        findViewById<Button>(R.id.btn_map_overview).setOnClickListener {
            activeMacroFilterId = ""
            mapView.highlightedMacroId = ""
            mapView.resetOverview()
            refreshAllUi()
        }
        btnMapToggleSize.setOnClickListener {
            isMapExpanded = !isMapExpanded
            val lp = frameMapContainer.layoutParams
            lp.height = dp(if (isMapExpanded) 380 else 225)
            frameMapContainer.layoutParams = lp
            btnMapToggleSize.text = if (isMapExpanded) "🔽 標準" else "🔍 拡大"
        }

        mapView.onRegionSelected = { reg ->
            selectedRegionId = reg.id
            refreshAllUi()
        }

        findViewById<Button>(R.id.btn_go_travel_tab).setOnClickListener {
            activeTabIndex = 1
            refreshAllUi()
        }
        findViewById<Button>(R.id.btn_gm_instant_jump).setOnClickListener {
            val target = selectedRegion() ?: return@setOnClickListener
            if (checkViscuneRiverExitLock(target, allowGmForceOverride = true) {
                    performDirectArrival(target)
                }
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

    private fun refreshAllUi() {
        val cur = currentRegion()
        val sel = selectedRegion()
        val cal = RaxiaWorldRepository.loadCalendar(this)

        layoutMapCanvasCard.visibility = if (isMapCanvasVisible) View.VISIBLE else View.GONE
        btnWorldToggleMap.text = if (isMapCanvasVisible) "🗺 地図隠す" else "🗺 地図表示"
        tvCurrentLoc.text = "📍 現在地: ${cur?.fullTitle ?: "未設定"}" 
        tvCalendar.text = cal.formatDisplay()

        mapView.currentPartyRegionId = currentPartyRegionId
        mapView.selectedRegionId = selectedRegionId
        mapView.highlightedMacroId = activeMacroFilterId
        mapView.invalidate()

        renderMacroChips()
        renderQuickRegionChips()

        if (sel != null) {
            val macroName = macroRegions.firstOrNull { it.id == sel.macroRegionId }?.name ?: sel.macroRegionId
            tvSelectedTitle.text = sel.fullTitle
            val isHere = sel.id == currentPartyRegionId
            tvSelectedBadge.text = if (isHere) "📍 現在地" else "🎯 選択中"
            tvSelectedBadge.setTextColor(
                ContextCompat.getColor(this, if (isHere) R.color.accent_green else R.color.accent_amber)
            )
            tvSelectedMeta.text = "$macroName ｜ 推奨Lv.${sel.recommendedLv} ｜ ${sel.defenseSwordLabel()}"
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
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)

        fun addChip(macroId: String, label: String, macroObj: WorldMacroRegion?) {
            val selected = activeMacroFilterId == macroId
            containerMacroChips.addView(TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (selected) Color.WHITE else colSecondary)
                setBackgroundResource(if (selected) R.drawable.bg_tab_active else R.drawable.bg_tab_inactive)
                if (selected) setBackgroundColor(colBlue)
                setPadding(dp(10), dp(5), dp(10), dp(5))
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
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)

        val visibleRegions = if (activeMacroFilterId.isBlank()) {
            allRegions
        } else {
            allRegions.filter { it.macroRegionId == activeMacroFilterId }
        }

        for (r in visibleRegions) {
            val isSel = r.id == selectedRegionId
            val isCur = r.id == currentPartyRegionId
            val short = r.name.substringBefore("（")
            val prefix = when {
                isCur -> "📍"
                r.regionType == "capital" -> "★"
                r.regionType == "abyss" -> "🕳"
                else -> ""
            }
            containerRegionQuickChips.addView(TextView(this).apply {
                text = "$prefix$short"
                textSize = 10.5f
                setTypeface(null, if (isSel || isCur) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(
                    when {
                        isCur -> colGreen
                        isSel -> colAmber
                        else -> colSecondary
                    }
                )
                setBackgroundResource(if (isSel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(4) }
                setOnClickListener {
                    selectedRegionId = r.id
                    mapView.selectedRegionId = r.id
                    mapView.focusOnRegionId(r.id, 2.0f)
                    refreshAllUi()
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
            showDestinationPickerInTravel = (sel.id == cur.id),
            onRefresh = {
                npcScopeMode = sharedTownState.npcScopeMode
                isTravelLogExpanded = sharedTownState.isTravelLogExpanded
                val prevPartyReg = currentPartyRegionId
                reloadWorldData()
                if (currentPartyRegionId != prevPartyReg) {
                    selectedRegionId = currentPartyRegionId
                    activeTabIndex = 0
                }
                if (sharedTownState.remoteTravelDestId.isNotBlank() && sharedTownState.remoteTravelDestId != selectedRegionId) {
                    selectedRegionId = sharedTownState.remoteTravelDestId
                    sharedTownState.remoteTravelDestId = ""
                }
                refreshAllUi()
            },
            onSwitchToTravelForRegion = { destReg ->
                selectedRegionId = destReg.id
                activeTabIndex = 1
                refreshAllUi()
            },
            onFocusRegionInBrowser = { spotId ->
                selectedRegionId = spotId
                mapView.selectedRegionId = spotId
                if (isMapCanvasVisible) mapView.focusOnRegionId(spotId, 2.0f)
                refreshAllUi()
            }
        )
    }

    // =========================================================================
    // TAB 0: 🏛 街・風土・神聖魔法勢力圏・施設一覧
    // =========================================================================
    private fun renderTownAndFacilitiesTab(region: WorldRegion) {
        val colPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colRed = ContextCompat.getColor(this, R.color.accent_red)

        val macro = macroRegions.firstOrNull { it.id == region.macroRegionId }

        // 1. 風土・統治・特徴カード
        val loreCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        loreCard.addView(TextView(this).apply {
            text = "🌍 風土・統治・地域特性"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colPrimary)
        })
        val govMeta = listOfNotNull(
            region.population.takeIf { it.isNotBlank() }?.let { "人口: $it" },
            region.ruler.takeIf { it.isNotBlank() }?.let { "統治: $it" },
            region.government.takeIf { it.isNotBlank() }?.let { "政体: $it" }
        ).joinToString(" ／ ")
        if (govMeta.isNotEmpty()) {
            loreCard.addView(TextView(this).apply {
                text = govMeta
                textSize = 11f
                setTextColor(colBlue)
                setPadding(0, dp(3), 0, 0)
            })
        }
        if (region.tags.isNotEmpty()) {
            loreCard.addView(TextView(this).apply {
                text = region.tags.joinToString("  ") { "＃$it" }
                textSize = 10.5f
                setTextColor(colAmber)
                setPadding(0, dp(3), 0, 0)
            })
        }
        loreCard.addView(TextView(this).apply {
            val wind = if (region.climateCulture.isNotBlank()) "【風土】${region.climateCulture}\n\n" else ""
            val packBadge = if (region.priority >= 100) "\n［出典優先: サプリメント(${region.packId})］" else if (region.priority > 10) "\n［出典: MOD拡張(${region.packId})］" else ""
            text = "$wind${region.description}$packBadge"
            textSize = 11.5f
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(colSecondary)
            setPadding(0, dp(5), 0, 0)
        })
        containerTabContent.addView(loreCard)

        // 1.5 グランゼール9街区ガイド ＆ 公式シナリオ・迷宮探索（GM進行）カード
        renderRegionScenarioAndDistrictSection(region)

        // 2. 神聖魔法・勢力圏ステータス（プリースト同行時）
        val spheres = RaxiaWorldRepository.evaluatePartyDivineSpheres(this, region, macro)
        if (spheres.isNotEmpty()) {
            val spCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(11), dp(8), dp(11), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            }
            val anyPenalty = spheres.any { it.effectiveExtraMp > 0 }
            spCard.addView(TextView(this).apply {
                text = if (anyPenalty) "⚠ 神聖魔法の勢力圏チェック（圏外MP増加あり）" else "✨ 神聖魔法の勢力圏チェック（全員MP増加なし）"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (anyPenalty) colAmber else colGreen)
            })
            spheres.forEach { s ->
                spCard.addView(TextView(this).apply {
                    text = "・${s.pcName}［${s.godName}(${s.godRank})］: ${s.explanation}"
                    textSize = 11f
                    setTextColor(if (s.effectiveExtraMp > 0) colAmber else colSecondary)
                    setPadding(0, dp(2), 0, 0)
                })
            }
            containerTabContent.addView(spCard)
        }

        // 3. 施設・店舗カード一覧
        val facilities = db.loadWorldFacilities(regionId = region.id)
        val isHere = region.id == currentPartyRegionId

        containerTabContent.addView(TextView(this).apply {
            text = "🏛 ${region.name.substringBefore("（")} の施設・店舗（${facilities.size}件）"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colPrimary)
            setPadding(dp(2), dp(2), dp(2), dp(6))
        })

        if (facilities.isEmpty()) {
            containerTabContent.addView(TextView(this).apply {
                text = "この地域には常設の都市施設がありません（「🕳 アビス」タブからの魔域探索や、「📦 地域拡張」からのMOD施設追加に対応しています）。"
                textSize = 11.5f
                setTextColor(colSecondary)
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            })
            return
        }

        for (fac in facilities) {
            val (icon, typeLabel, btnColor) = when (fac.facilityType) {
                "shop" -> Triple("🛒", "店舗・地域特産", colGreen)
                "inn" -> Triple("🛏", "宿屋・酒場", colBlue)
                "guild" -> Triple("⚔", "冒険者ギルド", colAmber)
                "temple" -> Triple("⛪", "神殿・聖堂", colBlue)
                "forge", "abyss_forge" -> Triple("🔨", if (fac.facilityType == "abyss_forge") "アビス強化工房" else "鍛冶・武具工房", colAmber)
                "arena" -> Triple("🏟", "闘技場", colRed)
                else -> Triple("🏛", fac.facilityType, colBlue)
            }

            val fCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_result_panel)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
            }

            fCard.addView(TextView(this).apply {
                text = "$icon [$typeLabel] ${fac.name}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colPrimary)
            })

            val subMeta = if (fac.facilityType == "shop") {
                val buyPct = (fac.priceRate * 100).roundToInt()
                val sellPct = (fac.sellRate * 100).roundToInt()
                val specCnt = fac.specialItemIds.size
                val specTxt = if (specCnt > 0) " ／ 🌟地域特産・限定品 ${specCnt}種" else ""
                val bargainTxt = if (fac.supportsBargainAbyss) " ／ 🕳掘り出し物アビス武具あり" else ""
                "販売:${buyPct}%・買取:${sellPct}%・上限:${fac.maxRank}ランク$specTxt$bargainTxt\n${fac.description}"
            } else {
                fac.description
            }

            fCard.addView(TextView(this).apply {
                text = subMeta
                textSize = 11f
                setTextColor(colSecondary)
                setPadding(0, dp(3), 0, dp(7))
            })

            val actionLabel = when (fac.facilityType) {
                "shop" -> if (isHere) "🛒 ショップを開く（地域特産・購入/売却）" else "🛒 店頭ラインナップを見る"
                "inn" -> "🛏 宿泊・名物食事・聞き込み判定"
                "guild" -> "⚔ 依頼ボード・かけら奉納・ランク昇格"
                "temple" -> "⛪ 勢力圏確認・ほこら建立"
                "forge", "abyss_forge" -> "🔨 武具加工・アビス強化を行う"
                "arena" -> "🏟 闘技場ランク試合に挑戦"
                else -> "利用する"
            }

            fCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = actionLabel
                textSize = 11.5f
                setTextColor(if (btnColor == colAmber) Color.BLACK else Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(btnColor)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setOnClickListener {
                    handleFacilityAction(region, fac, isHere)
                }
            })

            containerTabContent.addView(fCard)
        }
    }

    private fun renderRegionScenarioAndDistrictSection(region: WorldRegion) {
        val colPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)

        val regionalScenarios = ScenarioSaveRepository.listScenariosForRegion(db, region.id)
        if (regionalScenarios.isEmpty()) return

        val isHere = region.id == currentPartyRegionId
        val isGranzale = region.id == "bullight_granzale"
        val isViceCity = region.id == "kolgana_vice_city"
        val isKingsfall = region.id == "dorden_kingsfall"
        val isDemonsLine = region.id in setOf("kolgana_kurzholm", "kolgana_tuulhidar", "kolgana_oksushilda")
        val isCyrekode = region.id == "ursila_cyrekode"
        val isYushiz = region.id == "bullight_yushiz"
        val isGriffonRoad = region.id in GriffonRoadCampaignEngine.AURELM_REGIONS

        val scCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        scCard.addView(TextView(this).apply {
            text = when {
                isCyrekode -> "🌟 星座の町サイレックオード・浮遊12星＆飛行騎獣空路シナリオ"
                isYushiz -> "🎓 魔導の学府ユーシズ・魔法学園『七色のマナ』（全13学科・ボトルドール）"
                isGriffonRoad -> "🦅 グリフォンロード ―黄金のキャラバン―（オーレルム大平原キャンペーン）"
                isKingsfall -> "🚂 鉄道の都キングスフォール・都内魔動列車＆公式シナリオ"
                isDemonsLine -> "🐺 デモンズライン ―追憶の守人―（北西8都市＆8エリア探索キャンペーン）"
                isViceCity -> "🏙 悪徳の都ヴァイスシティ ―悪徳の贄―（オープンワールド街区探索）"
                isGranzale -> "🎭 冒険の国グランゼール・地域イベント＆迷宮探索"
                else -> "🎭 この地域で発生する物語（アプリGM進行）"
            }
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colAmber)
        })

        fun statusBadge(id: String): String {
            if (!ScenarioSaveRepository.hasSavedProgress(this, id)) return "［未発生］"
            return if (ScenarioSaveRepository.loadState(this, id).isCompleted) "［🏆完結済］" else "［▶進行中］"
        }

        if (isHere) {
            val subInfo = when {
                isViceCity && ScenarioSaveRepository.hasSavedProgress(this, ViceCityCampaignEngine.SCENARIO_ID) -> {
                    val vcSt = ScenarioSaveRepository.loadState(this, ViceCityCampaignEngine.SCENARIO_ID)
                    "現在状況: ${ViceCityCampaignEngine.buildStatusSummaryBanner(this, vcSt)}\n重要NPCへの会話または下のボタンから街区探索を進行できます。"
                }
                isDemonsLine && ScenarioSaveRepository.hasSavedProgress(this, DemonsLineCampaignEngine.SCENARIO_ID) -> {
                    val dlSt = ScenarioSaveRepository.loadState(this, DemonsLineCampaignEngine.SCENARIO_ID)
                    "現在状況: ${DemonsLineCampaignEngine.buildStatusSummaryBanner(this, dlSt)}\n守人フェローや重要NPCへの会話、または下のボタンから北西探索を再開できます。"
                }
                isGriffonRoad && ScenarioSaveRepository.hasSavedProgress(this, GriffonRoadCampaignEngine.SCENARIO_ID) -> {
                    val grSt = ScenarioSaveRepository.loadState(this, GriffonRoadCampaignEngine.SCENARIO_ID)
                    "現在状況: ${GriffonRoadCampaignEngine.buildStatusSummaryBanner(this, grSt)}\nプラトーン編成（全20種＆専用装備36種）や黄金呪刻鍛冶（〈紅金〉強化・呪刻点修理）、OP〜第12話〜マルチEDを進行できます。"
                }
                else -> "現在この地域に滞在中です！重要NPC（👤 NPCタブ）に話しかけるか、下の地域イベントからすぐ冒険を進行できます。"
            }
            scCard.addView(TextView(this).apply {
                text = subInfo
                textSize = 11f
                setTextColor(colSecondary)
                setPadding(0, dp(3), 0, dp(7))
            })

            regionalScenarios.forEachIndexed { idx, entry ->
                val tintHex = when {
                    entry.scenarioId == ViceCityCampaignEngine.SCENARIO_ID -> "#7C3AED"
                    idx == 0 -> "#0284C7"
                    else -> "#4F46E5"
                }
                scCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                    text = "🎭 ${statusBadge(entry.scenarioId)} 『${entry.title}』(推奨Lv.${entry.recommendedLv})"
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor(tintHex))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
                    setOnClickListener {
                        startActivity(
                            Intent(this@WorldMapActivity, GmScenarioActivity::class.java)
                                .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, entry.scenarioId)
                        )
                    }
                })
            }
        } else {
            // オープンワールド方式：遠隔地を閲覧中は現地へ移動して到着した段階で自動移行！
            val previewLines = regionalScenarios.joinToString("\n") { e ->
                "・${statusBadge(e.scenarioId)} 『${e.title}』（推奨Lv.${e.recommendedLv}）\n  ${e.summary}"
            }
            scCard.addView(TextView(this).apply {
                text = "📍 この地域に到着する、または現地の重要NPCに話しかけるとシナリオへ移行します：\n$previewLines"
                textSize = 11f
                setLineSpacing(dp(2).toFloat(), 1f)
                setTextColor(colSecondary)
                setPadding(0, dp(4), 0, dp(8))
            })
            scCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = "🧭 移動タブを開いて「${region.name.substringBefore("（")}」へ向かう（到着時に発生）"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(colBlue)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setOnClickListener {
                    activeTabIndex = 1
                    refreshAllUi()
                }
            })
        }

        if (isHere && isKingsfall) {
            scCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = "🚃 城壁環状線（環城線）＆首都東西線・乗車案内／1日パス購入"
                textSize = 11f
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
                setOnClickListener {
                    WorldFacilityDialogs.showKingsfallTransitDialog(this@WorldMapActivity) {
                        reloadWorldData()
                        refreshAllUi()
                    }
                }
            })
        }
        if (isHere && isCyrekode) {
            scCard.addView(Button(this).apply {
                minHeight = dp(42); minimumHeight = dp(42); isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = "🪽 ライダーギルド＆空遊ギルド：飛行騎獣レンタル／契約（グライドフェザー〜スカイワイバーン）"
                textSize = 11f; setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
                setOnClickListener {
                    CyrekodeScenarioEngine.showFlyingMountRentalDialog(this@WorldMapActivity) { _, _ -> refreshAllUi() }
                }
            })
        }
        if (isHere && isYushiz) {
            scCard.addView(Button(this).apply {
                minHeight = dp(42); minimumHeight = dp(42); isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = "🧪 『七色のマナ』〈ボトルドール〉工房 ＆ 特別魔法行使学入門"
                textSize = 11f; setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7C3AED"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
                setOnClickListener {
                    val leader = activeParty().firstOrNull()
                    if (leader != null) {
                        MartialSchoolCatalog.showMaAndOpbAdvancedRulesDialog(this@WorldMapActivity, leader) { refreshAllUi() }
                    }
                }
            })
        }
        if (isHere && isGriffonRoad) {
            scCard.addView(Button(this).apply {
                minHeight = dp(42); minimumHeight = dp(42); isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = "🦅 プラトーン編成・専用装備 ＆ ユシフの黄金呪刻鍛冶屋"
                textSize = 11f; setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D97706"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
                setOnClickListener {
                    val st = ScenarioSaveRepository.loadState(this@WorldMapActivity, GriffonRoadCampaignEngine.SCENARIO_ID)
                    StyledChoiceDialog.show(
                        ctx = this@WorldMapActivity,
                        icon = "🦅",
                        title = "黄金のキャラバン＆黄金呪刻メニュー",
                        items = arrayOf(
                            "🦅 プラトーン編成・人材雇用・専用装備（全36種）・修復メニュー",
                            "✨ 黄金呪刻鍛冶工房（新規呪刻・〈紅金〉強化・呪刻点修理）",
                            "📘 バトルギミック全25種図鑑（グリフォンロード pp.126-131）"
                        )
                    ) { pick ->
                        when (pick) {
                            0 -> GriffonRoadCampaignEngine.showPlatoonManagerDialog(this@WorldMapActivity, GriffonRoadCampaignEngine.currentEpisode(st).coerceAtLeast(1)) { refreshAllUi() }
                            1 -> GriffonRoadCampaignEngine.showGoldEnchantmentForgeDialog(this@WorldMapActivity) { refreshAllUi() }
                            else -> GriffonRoadCampaignEngine.showBattleGimmickCodexDialog(this@WorldMapActivity)
                        }
                    }
                }
            })
        }

        // 地域固有ロア・アコーディオン（キングスフォール全駅区 ／ デモンズライン北西概況 ／ グランゼール9街区 ／ ヴァイスシティ4人の実力者）
        try {
            val extObj = JSONObject(region.extJson)
            val arr = extObj.optJSONArray(if (isViceCity) "factions" else "districts")
            if (arr != null && arr.length() > 0) {
                val closedLbl = when {
                    isCyrekode -> "▶ サイレックオード全12星・〈守りの剣〉14本・地上街詳細を表示"
                    isYushiz -> "▶ ユーシズ5区画・魔法学園『七色のマナ』全13学科＆リボン制を表示"
                    isGriffonRoad -> "▶ オーレルム地方・“黄金のキャラバン”巡回拠点＆カビ部族概況を表示"
                    isKingsfall -> "▶ キングスフォール全駅区・環城線・〈守りの剣〉8本＋1本の詳細を表示"
                    isDemonsLine -> "▶ デモンズライン北西8都市・8探索エリア・5人の守人概況を表示"
                    isViceCity -> "▶ ヴァイスシティを牛耳る『4人の実力者』と渡河制限を表示"
                    else -> "▶ グランゼール全9街区・〈守りの剣〉8本の保護範囲を表示"
                }
                val openLbl = when {
                    isCyrekode -> "▼ サイレックオード全12星・〈守りの剣〉14本詳細を隠す"
                    isYushiz -> "▼ ユーシズ5区画・魔法学園『七色のマナ』詳細を隠す"
                    isGriffonRoad -> "▼ オーレルム地方・“黄金のキャラバン”概況を隠す"
                    isKingsfall -> "▼ キングスフォール全駅区・環城線・〈守りの剣〉詳細を隠す"
                    isDemonsLine -> "▼ デモンズライン北西8都市・8探索エリア・5人の守人概況を隠す"
                    isViceCity -> "▼ ヴァイスシティを牛耳る『4人の実力者』と渡河制限を隠す"
                    else -> "▼ グランゼール全9街区・〈守りの剣〉8本の保護範囲を隠す"
                }
                val bodyTv = TextView(this).apply {
                    val sb = StringBuilder()
                    for (i in 0 until arr.length()) {
                        sb.append("・").append(arr.optString(i)).append("\n")
                    }
                    if (isViceCity) {
                        sb.append("・【ビスクーネ河の掟】一度北岸のヴァイスシティへ渡ると、〈ビスクーネ渡河許可証〉を入手するか【61:魔神窟】地下の古代転移装置を起動するまで南岸へ戻る舟には乗れません。")
                    }
                    text = sb.toString().trimEnd()
                    textSize = 10.8f
                    setLineSpacing(dp(2).toFloat(), 1f)
                    setTextColor(colPrimary)
                    setPadding(dp(4), dp(6), dp(4), dp(2))
                    visibility = View.GONE
                }
                val toggleTv = TextView(this).apply {
                    text = closedLbl
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colGreen)
                    setPadding(dp(2), dp(6), dp(2), dp(2))
                    setOnClickListener {
                        val show = bodyTv.visibility != View.VISIBLE
                        bodyTv.visibility = if (show) View.VISIBLE else View.GONE
                        text = if (show) openLbl else closedLbl
                    }
                }
                scCard.addView(toggleTv)
                scCard.addView(bodyTv)
            }
        } catch (_: Exception) {
        }

        containerTabContent.addView(scCard)
    }

    private fun handleFacilityAction(region: WorldRegion, fac: WorldFacility, isHere: Boolean) {
        if (fac.facilityType == "shop") {
            val partyFirst = activeParty().firstOrNull()?.id ?: ""
            startActivity(
                Intent(this, ShopActivity::class.java)
                    .putExtra(ShopActivity.EXTRA_CHAR_ID, partyFirst)
                    .putExtra(ShopActivity.EXTRA_REGION_ID, region.id)
                    .putExtra(ShopActivity.EXTRA_FACILITY_ID, fac.id)
            )
            return
        }

        if (!isHere) {
            AlertDialog.Builder(this)
                .setTitle("現在地から離れています")
                .setMessage("現在パーティは「${currentRegion()?.name}」にいます。\n「${region.name}」の施設を利用するには、移動タブから旅をするか、GM裁量で現在地を切り替えて利用してください。")
                .setPositiveButton("🚂 移動タブを開く") { _, _ ->
                    activeTabIndex = 1
                    refreshAllUi()
                }
                .setNeutralButton("⚡ 即時移動して利用") { _, _ ->
                    if (checkViscuneRiverExitLock(region, allowGmForceOverride = true) {
                            RaxiaWorldRepository.setPartyRegion(this, region.id)
                            currentPartyRegionId = region.id
                            reloadWorldData()
                            refreshAllUi()
                            openLocalFacilityDialog(region, fac)
                        }
                    ) {
                        return@setNeutralButton
                    }
                    RaxiaWorldRepository.setPartyRegion(this, region.id)
                    currentPartyRegionId = region.id
                    reloadWorldData()
                    refreshAllUi()
                    openLocalFacilityDialog(region, fac)
                }
                .setNegativeButton("キャンセル", null)
                .show()
            return
        }
        openLocalFacilityDialog(region, fac)
    }

    private fun openLocalFacilityDialog(region: WorldRegion, fac: WorldFacility) {
        when (fac.facilityType) {
            "inn" -> WorldFacilityDialogs.showInnDialog(this, region, fac) {
                reloadWorldData(); refreshAllUi()
            }
            "guild" -> WorldFacilityDialogs.showGuildDialog(this, region, fac) {
                reloadWorldData(); refreshAllUi()
            }
            "temple" -> WorldFacilityDialogs.showTempleDialog(this, region, fac) {
                reloadWorldData(); refreshAllUi()
            }
            "forge", "abyss_forge" -> WorldFacilityDialogs.showForgeAndAbyssWorkshopDialog(
                this, region, fac, abyssFocusOnly = fac.facilityType == "abyss_forge"
            ) {
                reloadWorldData(); refreshAllUi()
            }
            "arena" -> WorldFacilityDialogs.showArenaDialog(this, region, fac)
        }
    }

    // =========================================================================
    // TAB 1: 🚂 街間の多様な移動手段 ＆ 自動乗継ルートプランナー
    // =========================================================================
    private fun renderTravelTab(targetRegion: WorldRegion) {
        val colPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colSurface = ContextCompat.getColor(this, R.color.surface_input)

        val cur = currentRegion() ?: return
        val party = activeParty()
        val pSize = party.size.coerceAtLeast(1)
        val totalGold = party.sumOf { it.money }
        val splitMode = RaxiaWorldRepository.isSplitFareEnabled(this)

        val rationDays = RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1d", "保存食（1日分）") +
            RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1w", "保存食（1週間分）") * 7
        val capsules = RaxiaWorldRepository.countPartyItem(party, "gear_dx_nutrition_capsule", "栄養カプセル")

        // 1. 旅費精算方式 ＆ 携行食料ステータスバー
        val statusBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        statusBox.addView(TextView(this).apply {
            text = "💰 パーティ資金計: ${fmtNum(totalGold)} G（${pSize}名）\n🍖 携行保存食: 延べ${rationDays}日分 ／ ルーンフォーク栄養カプセル: ${capsules}粒"
            textSize = 11.5f
            setTextColor(colPrimary)
        })
        val ctrlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(7) }
        }
        ctrlRow.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
            text = if (splitMode) "💳 精算: パーティ割り勘" else "💳 精算: 代表PC一括払い"
            textSize = 10.5f
            setTextColor(colAmber)
            backgroundTintList = ColorStateList.valueOf(colSurface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f).apply { marginEnd = dp(5) }
            setOnClickListener {
                RaxiaWorldRepository.setSplitFareEnabled(this@WorldMapActivity, !splitMode)
                renderActiveTabContent()
            }
        })
        ctrlRow.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
            text = "🍖 保存食1週分購入(50G×人数)"
            textSize = 10f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(colGreen)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                quickBuyPartyRations(party)
            }
        })
        statusBox.addView(ctrlRow)
        containerTabContent.addView(statusBox)

        if (targetRegion.id == cur.id) {
            // 現在地を選択中の場合：現在地から発着している全直通路線を一覧表示！
            containerTabContent.addView(TextView(this).apply {
                text = "🧭 現在地「${cur.name.substringBefore("（")}」からの直通出発ルート"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colPrimary)
                setPadding(dp(2), dp(2), dp(2), dp(6))
            })

            val regMap = allRegions.associateBy { it.id }
            val outgoing = allRoutes.mapNotNull { rt ->
                when {
                    rt.fromRegionId == cur.id -> regMap[rt.toRegionId]?.let { it to rt }
                    rt.bidirectional && rt.toRegionId == cur.id -> regMap[rt.fromRegionId]?.let { it to rt }
                    else -> null
                }
            }.sortedWith(compareBy({ it.first.macroRegionId != cur.macroRegionId }, { it.second.hours }))

            for ((destReg, rt) in outgoing) {
                containerTabContent.addView(buildDirectRouteCard(cur, destReg, rt, pSize))
            }
        } else {
            // 目的地を選択中の場合：現在地 → 目的地の多様な移動手段を表示
            containerTabContent.addView(TextView(this).apply {
                text = "🚩 ${cur.name.substringBefore("（")} ➔ ${targetRegion.name.substringBefore("（")}"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colAmber)
                setPadding(dp(2), dp(2), dp(2), dp(6))
            })

            val directOptions = RaxiaWorldRepository.findDirectRouteOptions(db, cur.id, targetRegion.id, party)
            val nonCharterDirect = directOptions.filter { it.transportMode != "airship_charter" }

            if (nonCharterDirect.isNotEmpty()) {
                nonCharterDirect.forEach { rt ->
                    containerTabContent.addView(buildDirectRouteCard(cur, targetRegion, rt, pSize))
                }
            }

            // 2ホップ以上離れた都市なら自動乗継ルート（最短・最安・最安全）を提案
            if (nonCharterDirect.isEmpty()) {
                val plans = RaxiaWorldRepository.planMultiHopItineraries(db, cur.id, targetRegion.id, pSize)
                if (plans.isNotEmpty()) {
                    containerTabContent.addView(TextView(this).apply {
                        text = "🗺 乗り継ぎ推奨ルート（${plans.size}パターン自動算出）"
                        textSize = 12.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(colBlue)
                        setPadding(dp(2), dp(4), dp(2), dp(5))
                    })
                    for (plan in plans) {
                        containerTabContent.addView(buildMultiHopPlanCard(cur, targetRegion, plan))
                    }
                }
            }

            // 小型飛空船チャーター直行便
            directOptions.filter { it.transportMode == "airship_charter" }.forEach { charterRt ->
                containerTabContent.addView(buildDirectRouteCard(cur, targetRegion, charterRt, pSize))
            }
        }

        // 旅の履歴ログ（アコーディオン）
        val logs = RaxiaWorldRepository.loadTravelLogs(this)
        if (logs.isNotEmpty()) {
            containerTabContent.addView(TextView(this).apply {
                text = if (isTravelLogExpanded) "▼ 旅と冒険の記録（${logs.size}件）を隠す" else "▶ 旅と冒険の記録（直近${logs.size}件）を表示"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colSecondary)
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
                setOnClickListener {
                    isTravelLogExpanded = !isTravelLogExpanded
                    renderActiveTabContent()
                }
            })
            if (isTravelLogExpanded) {
                containerTabContent.addView(TextView(this).apply {
                    text = logs.joinToString("\n")
                    textSize = 10.5f
                    setTextColor(colSecondary)
                    setBackgroundResource(R.drawable.bg_result_panel)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                })
            }
        }
    }

    private fun quickBuyPartyRations(party: List<CharacterSheet>) {
        if (party.isEmpty()) return
        var totalCost = 0
        for (pc in party) {
            totalCost += if (pc.race.contains("ルーンフォーク")) 100 else 50
        }
        val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
            context = this,
            totalGoldCost = totalCost,
            reason = "旅の保存食／栄養カプセル（1週間分）一括補充",
            sourceTag = "自動/旅装補給",
            splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(this)
        )
        if (!ok) {
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            return
        }
        val freshParty = activeParty()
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
            CharacterRepository.upsert(this, pc.copy(ownedInventory = inv))
        }
        renderActiveTabContent()
        Toast.makeText(this, "パーティ全員に1週間分の携行食（ルーンフォークは栄養カプセル）を補充しました！", Toast.LENGTH_SHORT).show()
    }

    private fun buildDirectRouteCard(
        fromReg: WorldRegion,
        toReg: WorldRegion,
        route: WorldRoute,
        partySize: Int
    ): View {
        val colPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colRed = ContextCompat.getColor(this, R.color.accent_red)

        val totalCost = RaxiaWorldRepository.calcRoutePartyCost(route, partySize)
        val costDetail = when {
            totalCost == 0 -> "運賃 0 G（無料）"
            route.charterCostGroup > 0 && route.costPerPerson > 0 ->
                "計 ${fmtNum(totalCost)} G（貸切${fmtNum(route.charterCostGroup)}G＋${route.costPerPerson}G×${partySize}名）"
            route.charterCostGroup > 0 ->
                "貸切計 ${fmtNum(totalCost)} G（1人あたり約${fmtNum((totalCost + partySize - 1) / partySize)}G）"
            else ->
                "計 ${fmtNum(totalCost)} G（${fmtNum(route.costPerPerson)}G × ${partySize}名）"
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
        }

        card.addView(TextView(this).apply {
            text = "${route.transportIcon()} [${route.transportLabel()}] → ${toReg.name.substringBefore("（")}"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colPrimary)
        })
        card.addView(TextView(this).apply {
            val reqPart = if (route.reqNote.isNotBlank()) "\n※${route.reqNote}" else ""
            text = "路線: ${route.routeName}\n所要: ${route.durationLabel()} ｜ $costDetail ｜ 遭遇危険度:${route.dangerRate}%\n${route.description}$reqPart"
            textSize = 11f
            setTextColor(colSecondary)
            setPadding(0, dp(3), 0, dp(7))
        })

        val btnCol = when {
            route.dangerRate >= 45 -> colRed
            route.transportMode in setOf("train", "train_first", "teleporter", "airship") -> colBlue
            else -> colGreen
        }
        card.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
            text = "${route.transportIcon()} 「${toReg.name.substringBefore("（")}」へ出発（${route.durationLabel()}）"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(btnCol)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                executeTravel(
                    destRegion = toReg,
                    routeTitle = "${route.routeName}［${route.transportLabel()}］",
                    totalHours = route.hours,
                    totalPartyCost = totalCost,
                    dangerRate = route.dangerRate,
                    encounterTags = route.encounterTags,
                    needsRations = route.transportMode in setOf("walk", "mount", "sand_ship") && route.hours >= 24
                )
            }
        })
        return card
    }

    private fun buildMultiHopPlanCard(
        fromReg: WorldRegion,
        toReg: WorldRegion,
        plan: PlannedItinerary
    ): View {
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
        }
        card.addView(TextView(this).apply {
            text = "${plan.title}（${plan.legs.size}区間乗継）"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colAmber)
        })
        card.addView(TextView(this).apply {
            text = "${plan.stepsSummary()}\n総所要: ${plan.durationSummary()} ｜ パーティ計 ${fmtNum(plan.totalCostForParty)} G（1人約${fmtNum(plan.perPersonApprox)}G） ｜ 最大危険度:${plan.maxDangerRate}%"
            textSize = 11f
            setTextColor(colSecondary)
            setPadding(0, dp(3), 0, dp(7))
        })
        card.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
            text = "🧭 この乗継ルートで「${toReg.name.substringBefore("（")}」へ移動"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(colBlue)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                val combinedTags = plan.legs.flatMap { it.route.encounterTags }.distinct()
                executeTravel(
                    destRegion = toReg,
                    routeTitle = "${fromReg.name.substringBefore("（")}→${toReg.name.substringBefore("（")}（${plan.legs.size}区間乗継）",
                    totalHours = plan.totalHours,
                    totalPartyCost = plan.totalCostForParty,
                    dangerRate = plan.maxDangerRate,
                    encounterTags = combinedTags,
                    needsRations = plan.totalHours >= 36
                )
            }
        })
        return card
    }

    private fun performDirectArrival(destRegion: WorldRegion) {
        RaxiaWorldRepository.setPartyRegion(this, destRegion.id)
        currentPartyRegionId = destRegion.id
        selectedRegionId = destRegion.id
        RaxiaWorldRepository.appendTravelLog(this, "【拠点到着】${destRegion.fullTitle} へ到着しました。")
        reloadWorldData()
        mapView.focusOnRegionId(destRegion.id, 1.9f)
        activeTabIndex = 0
        refreshAllUi()
        if (!onPartyArrivedAtRegion(destRegion)) {
            Toast.makeText(this, "現在地を「${destRegion.fullTitle}」に移動しました", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * ヴァイスシティ（モルガナンシン公国）からの出国制限（〈ビスクーネ渡河許可証〉未所持時は南岸行きの舟に乗れない！）
     */
    private fun checkViscuneRiverExitLock(
        destRegion: WorldRegion,
        allowGmForceOverride: Boolean = false,
        onGmForced: (() -> Unit)? = null
    ): Boolean {
        if (currentPartyRegionId != "kolgana_vice_city" || destRegion.id == "kolgana_vice_city") return false
        val vcState = ScenarioSaveRepository.loadState(this, ViceCityCampaignEngine.SCENARIO_ID)
        if (vcState.isCompleted || ViceCityCampaignEngine.hasViscuneRiverPermit(this, vcState)) return false

        val builder = AlertDialog.Builder(this)
            .setTitle("💂 ビスクーネ河・船着き場の渡河検問")
            .setMessage(
                "衛兵「待て！“千年の”チェザーリ様とナグーザーバラの掟により、〈ビスクーネ渡河許可証〉を持たぬ者は南岸（サンリオン方面）へ渡るゴンドラには一切乗せん！」\n\n" +
                    "【脱出方法】\n" +
                    "① 新市街地〈黄金の盾〉で住民証＋かけら15個を納めて許可証を得る\n" +
                    "② 西街区チェザーリ邸で住民証＋3,000Gを支払って許可証を買う\n" +
                    "③ 旧市街【12:船乗りの家】マシューの依頼を達成して許可証を得る\n" +
                    "④ 旧市街【61:魔神窟】地下の古代転移装置からグランゼールへ転移脱出する"
            )
            .setPositiveButton("🏙 ヴァイスシティ街区探索へ戻る") { _, _ ->
                startActivity(
                    Intent(this, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ViceCityCampaignEngine.SCENARIO_ID)
                )
            }
            .setNegativeButton("とどまる", null)
        if (allowGmForceOverride && onGmForced != null) {
            builder.setNeutralButton("⚡ GM特権で強制移動") { _, _ -> onGmForced() }
        }
        builder.show()
        return true
    }

    /**
     * オープンワールド地域到着トリガー：シナリオ発生地域に到着した段階で自動的にGMシナリオ画面へ移行！
     */
    private fun onPartyArrivedAtRegion(destRegion: WorldRegion): Boolean {
        val entry = ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, destRegion.id) ?: return false
        RaxiaWorldRepository.appendTravelLog(
            this,
            "【物語発生】「${destRegion.fullTitle}」到着に伴い『${entry.title}』へ移行！"
        )
        Toast.makeText(
            this,
            "🎭 ${destRegion.name.substringBefore("（")}に到着 — 『${entry.title}』へ移行します！",
            Toast.LENGTH_LONG
        ).show()
        startActivity(
            Intent(this, GmScenarioActivity::class.java)
                .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, entry.scenarioId)
        )
        return true
    }

    private fun executeTravel(
        destRegion: WorldRegion,
        routeTitle: String,
        totalHours: Int,
        totalPartyCost: Int,
        dangerRate: Int,
        encounterTags: List<String>,
        needsRations: Boolean
    ) {
        if (checkViscuneRiverExitLock(destRegion)) return

        val (paidOk, payMsg) = RaxiaWorldRepository.settlePartyExpense(
            context = this,
            totalGoldCost = totalPartyCost,
            reason = "移動: $routeTitle",
            sourceTag = "自動/移動交通費",
            splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(this)
        )
        if (!paidOk) {
            Toast.makeText(this, payMsg, Toast.LENGTH_LONG).show()
            return
        }

        // 野営を伴う長距離移動では保存食（1日分）があれば自動消費
        var rationNote = ""
        if (needsRations) {
            val days = (totalHours / 24).coerceAtLeast(1)
            val consumed1d = RaxiaWorldRepository.consumePartyItem(this, "gear_dx_rations_1d", "保存食（1日分）", days)
            rationNote = if (consumed1d) "\n（野営中に携行していた保存食 ${days}日分を消費しました）" else ""
        }

        val newCal = RaxiaWorldRepository.advanceWorldHours(this, totalHours)
        RaxiaWorldRepository.setPartyRegion(this, destRegion.id)
        currentPartyRegionId = destRegion.id
        selectedRegionId = destRegion.id
        RaxiaWorldRepository.appendTravelLog(
            this,
            "【移動】$routeTitle にて「${destRegion.fullTitle}」へ到着（${totalHours}時間 / 計${totalPartyCost}G）。"
        )

        reloadWorldData()
        mapView.focusOnRegionId(destRegion.id, 1.9f)
        activeTabIndex = 0
        refreshAllUi()

        // 道中イベント判定 → 到着完了時に地域シナリオがあればオープンワールド自動移行！
        val roll100 = Random.nextInt(1, 101)
        if (dangerRate > 0 && roll100 <= dangerRate) {
            showTravelAmbushEventDialog(destRegion, routeTitle, encounterTags, payMsg + rationNote)
        } else if (roll100 in 88..95 && ScenarioSaveRepository.resolveArrivalScenarioForRegion(this, db, destRegion.id) == null) {
            // オーロラ／シャロウアビス前兆目撃イベント
            val ab = RaxiaWorldRepository.spawnNewShallowAbyss(this, destRegion)
            reloadWorldData()
            refreshAllUi()
            AlertDialog.Builder(this)
                .setTitle("🌌 旅路の空にオーロラを目撃！")
                .setMessage("「${destRegion.fullTitle}」へ無事到着しました！（${newCal.formatDisplay()}）\n$payMsg$rationNote\n\n到着直前、空に“奈落の魔域”の前兆である妖しい光が揺らめくのを目撃しました。「🕳 アビス」タブから調査できます（${ab.title}）。")
                .setPositiveButton("街の様子を見る", null)
                .setNeutralButton("🕳 アビス調査へ") { _, _ ->
                    activeTabIndex = 3
                    refreshAllUi()
                }
                .show()
        } else {
            if (!onPartyArrivedAtRegion(destRegion)) {
                Toast.makeText(
                    this,
                    "「${destRegion.fullTitle}」へ到着しました！（${newCal.formatDisplay()} / $payMsg）",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showTravelAmbushEventDialog(
        destRegion: WorldRegion,
        routeTitle: String,
        tags: List<String>,
        arrivalSummary: String
    ) {
        val party = activeParty()
        val avgLv = if (party.isNotEmpty()) party.map { it.adventurerLevel() }.average().roundToInt().coerceIn(2, 14) else 3
        val cat = tags.randomOrNull() ?: "蛮族"
        val foes = db.searchMonsters(category = cat, minLv = (avgLv - 1).coerceAtLeast(1), maxLv = (avgLv + 1).coerceAtMost(16))
            .ifEmpty { db.searchMonsters(minLv = 1, maxLv = 10) }
        val foe = foes.random()
        val cnt = if (foe.parts.size <= 1 && foe.level <= avgLv) 2 else 1

        val bestScout = party.maxByOrNull { maxOf(it.skillLevel("lvSco"), it.skillLevel("lvRan")) + it.agiB() }
        val scoutBonus = if (bestScout != null) maxOf(bestScout.skillLevel("lvSco"), bestScout.skillLevel("lvRan")) + bestScout.agiB() else 4
        val targetDc = (foe.level + 7).coerceIn(9, 20)

        AlertDialog.Builder(this)
            .setTitle("⚠ 旅路での遭遇イベント！（$routeTitle）")
            .setMessage("$arrivalSummary\n\n移動中、${cat}「${foe.name}」（Lv.${foe.level}）×${cnt}体 が行く手を阻みました！\n迎撃して戦利品を狙うか、危機回避判定（目標値 $targetDc）で切り抜けるか選択してください。")
            .setPositiveButton("⚔ 戦闘画面で迎撃する") { _, _ ->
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
                pendingArrivalScenarioRegionId = destRegion.id
                startActivity(
                    Intent(this, CombatActivity::class.java)
                        .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                )
            }
            .setNeutralButton("🎲 スカウト/レンジャー回避(+$scoutBonus)") { _, _ ->
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val ach = scoutBonus + d1 + d2
                if (ach >= targetDc && !(d1 == 1 && d2 == 1)) {
                    Toast.makeText(this, "🎲 回避成功！（達成値 $ach >= $targetDc）巧みに迂回して無事「${destRegion.name}」へ到着！", Toast.LENGTH_LONG).show()
                } else {
                    RaxiaWorldRepository.advanceWorldHours(this, 3)
                    refreshAllUi()
                    Toast.makeText(this, "🎲 回避失敗（達成値 $ach < $targetDc）…強行突破で3時間余計にかかりましたが「${destRegion.name}」へ到着しました。", Toast.LENGTH_LONG).show()
                }
                onPartyArrivedAtRegion(destRegion)
            }
            .setCancelable(false)
            .show()
    }

    // =========================================================================
    // TAB 2: 👤 各地域の有名人NPC ＆ 名誉点コネクション取得
    // =========================================================================
    private fun renderNpcsTab(region: WorldRegion) {
        val colPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colRed = ContextCompat.getColor(this, R.color.accent_red)
        val colSurface = ContextCompat.getColor(this, R.color.surface_input)

        val scopeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val scopeLabels = listOf(
            "📍 この街のNPC",
            "🗺 この地方全域",
            "🌍 大陸全有名人"
        )
        scopeLabels.forEachIndexed { idx, lbl ->
            val sel = npcScopeMode == idx
            scopeRow.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = lbl
                textSize = 10.5f
                setTextColor(if (sel) Color.WHITE else colSecondary)
                backgroundTintList = ColorStateList.valueOf(if (sel) colBlue else colSurface)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx < 2) marginEnd = dp(4) }
                setOnClickListener {
                    npcScopeMode = idx
                    renderActiveTabContent()
                }
            })
        }
        containerTabContent.addView(scopeRow)

        val npcs: List<WorldNpc> = when (npcScopeMode) {
            0 -> db.loadWorldNpcs(regionId = region.id)
            1 -> db.loadWorldNpcs(macroRegionId = region.macroRegionId)
            else -> db.loadWorldNpcs()
        }

        val regNameMap = allRegions.associateBy({ it.id }, { it.name.substringBefore("（") })
        val party = activeParty()

        if (npcs.isEmpty()) {
            containerTabContent.addView(TextView(this).apply {
                text = "この拠点固有の有名人NPCは登録されていません（「🗺 この地方全域」に切り替えるか、「📦 地域拡張」で追加できます）。"
                textSize = 11.5f
                setTextColor(colSecondary)
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(12), dp(10), dp(12), dp(10))
            })
            return
        }

        for (npc in npcs) {
            val extObj = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
            val scenarioTriggerId = extObj.optString("scenario_trigger_id", "")
            val altScenarioId = extObj.optString("alt_scenario_id", "")
            val viceFocusTarget = extObj.optString("vice_focus_target", "")
            val isKeyNpc = scenarioTriggerId.isNotBlank()

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_result_panel)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            }

            val isHostile = npc.alignment == "hostile"
            val locName = regNameMap[npc.regionId] ?: npc.regionId
            val demo = listOf(npc.roleTitle, npc.race, npc.gender, npc.age).filter { it.isNotBlank() }.joinToString(" ／ ")

            val headRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(5))
            }
            val npcBorderHex = when {
                isHostile -> "#FB7185"
                isKeyNpc -> "#C084FC"
                else -> "#FBBF24"
            }
            val resolvedNpcSpriteId = PixelArtIconRenderer.resolveForWorldNpc(npc)
            headRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = this,
                    spriteId = resolvedNpcSpriteId,
                    sizeDp = 58,
                    bgHex = "#0B1120",
                    borderHex = npcBorderHex
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(10)
                    setOnClickListener {
                        PixelArtIconRenderer.showPortraitPreviewDialog(
                            this@WorldMapActivity,
                            resolvedNpcSpriteId,
                            npc.fullDisplayName,
                            demo
                        )
                    }
                }
            )
            val titleCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            titleCol.addView(TextView(this).apply {
                val badge = when {
                    isHostile && isKeyNpc -> "☠🌟 [重要敵対NPC] "
                    isKeyNpc -> "🌟 [重要NPC] "
                    isHostile -> "☠ [敵対] "
                    else -> ""
                }
                text = "$badge${npc.fullDisplayName}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isHostile) colRed else if (isKeyNpc) Color.parseColor("#C084FC") else colAmber)
            })
            titleCol.addView(TextView(this).apply {
                text = "拠点: $locName ｜ $demo"
                textSize = 10.8f
                setTextColor(colBlue)
                setPadding(0, dp(2), 0, 0)
            })
            headRow.addView(titleCol)
            card.addView(headRow)

            card.addView(TextView(this).apply {
                val ben = if (npc.specialtyBenefit.isNotBlank()) "\n★人脈恩恵: ${npc.specialtyBenefit}" else ""
                text = "${npc.description}$ben"
                textSize = 11.5f
                setTextColor(colSecondary)
            })

            // オープンワールド会話＆重要NPCシナリオ移行ボタン
            val isAtNpcRegion = currentPartyRegionId == npc.regionId
            val talkBtnText = when {
                isKeyNpc && isAtNpcRegion -> "💬 ${npc.name}に話しかける（重要NPC・シナリオへ移行）"
                isKeyNpc -> "🧭 ${locName}へ赴き『${npc.name}』に会う（重要NPC・シナリオ発生）"
                isAtNpcRegion -> "💬 ${npc.name}に話しかける（会話・情報収集）"
                else -> "🧭 ${locName}へ移動して『${npc.name}』と話す"
            }
            val (talkHead, talkSub) = StyledChoiceDialog.splitChoiceHeadlineAndSub(talkBtnText)
            val talkBgHex = if (isKeyNpc) "#4338CA" else "#0284C7"
            val talkPressedHex = if (isKeyNpc) "#3730A3" else "#0369A1"
            val talkBorderHex = if (isKeyNpc) "#A5B4FC" else "#7DD3FC"
            card.addView(
                StyledChoiceDialog.makeActionCardButton(
                    context = this,
                    title = talkHead,
                    subtitle = talkSub,
                    bgHex = talkBgHex,
                    pressedHex = talkPressedHex,
                    borderHex = talkBorderHex,
                    minHeightDp = 48
                ) {
                    handleTalkToWorldNpc(npc, locName, scenarioTriggerId, altScenarioId, viceFocusTarget)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(9) }
                }
            )

            if (npc.isConnectable) {
                val existingHolders = party.mapNotNull { pc ->
                    pc.honorItems.firstOrNull { it.name.startsWith("コネクション：${npc.name}") }?.let { "${pc.characterName}[${it.name.substringAfter("（").substringBefore("）")}]" }
                }
                if (existingHolders.isNotEmpty()) {
                    card.addView(TextView(this).apply {
                        text = "✅ 取得済: ${existingHolders.joinToString("、")}"
                        textSize = 11.2f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(colGreen)
                        setPadding(0, dp(6), 0, 0)
                    })
                }

                card.addView(TextView(this).apply {
                    text = "🤝 名誉点コネクション取得（タップで取得PC選択）"
                    textSize = 10.5f
                    setTextColor(colAmber)
                    setPadding(0, dp(7), 0, dp(4))
                })

                val tierRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val tiers = listOfNotNull(
                    npc.honorAcquaintance?.let { "顔見知り" to it },
                    npc.honorFriend?.let { "友人" to it },
                    npc.honorCloseFriend?.let { "貴重な友人" to it }
                )
                tiers.forEachIndexed { tIdx, (tName, cost) ->
                    val tierCard = StyledChoiceDialog.makeTwoLineTierCard(
                        context = this,
                        topLabel = tName,
                        bottomBadge = "名誉 ${cost}点",
                        bgHex = "#172033",
                        borderHex = "#F59E0B",
                        topColorHex = "#F8FAFC",
                        bottomColorHex = "#FBBF24"
                    ) {
                        promptAcquireConnectionForPartyMember(npc, tName, cost)
                    }.apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply { if (tIdx < tiers.lastIndex) marginEnd = dp(6) }
                    }
                    tierRow.addView(tierCard)
                }
                card.addView(tierRow)
            }
            containerTabContent.addView(card)
        }
    }

    private fun handleTalkToWorldNpc(
        npc: WorldNpc,
        locName: String,
        scenarioTriggerId: String,
        altScenarioId: String,
        viceFocusTarget: String
    ) {
        if (currentPartyRegionId != npc.regionId) {
            val targetReg = allRegions.firstOrNull { it.id == npc.regionId }
            AlertDialog.Builder(this)
                .setTitle("🧭 『${npc.fullDisplayName}』のいる街へ移動")
                .setMessage("現在パーティは「${currentRegion()?.name ?: ""}」にいます。\n『${npc.fullDisplayName}』が滞在する「$locName」へ移動して接触しますか？")
                .setPositiveButton("🚂 移動ルートを選んで向かう") { _, _ ->
                    if (targetReg != null) {
                        selectedRegionId = targetReg.id
                        mapView.selectedRegionId = targetReg.id
                        mapView.focusOnRegionId(targetReg.id, 1.9f)
                    }
                    activeTabIndex = 1
                    refreshAllUi()
                }
                .setNeutralButton("⚡ 現地へ直行して話しかける") { _, _ ->
                    if (targetReg != null) {
                        if (checkViscuneRiverExitLock(targetReg, allowGmForceOverride = true) {
                                RaxiaWorldRepository.setPartyRegion(this, targetReg.id)
                                currentPartyRegionId = targetReg.id
                                selectedRegionId = targetReg.id
                                reloadWorldData()
                                refreshAllUi()
                                launchNpcConversationOrScenario(npc, scenarioTriggerId, altScenarioId, viceFocusTarget)
                            }
                        ) {
                            return@setNeutralButton
                        }
                        RaxiaWorldRepository.setPartyRegion(this, targetReg.id)
                        currentPartyRegionId = targetReg.id
                        selectedRegionId = targetReg.id
                        reloadWorldData()
                        refreshAllUi()
                        launchNpcConversationOrScenario(npc, scenarioTriggerId, altScenarioId, viceFocusTarget)
                    }
                }
                .setNegativeButton("キャンセル", null)
                .show()
            return
        }
        launchNpcConversationOrScenario(npc, scenarioTriggerId, altScenarioId, viceFocusTarget)
    }

    private fun launchNpcConversationOrScenario(
        npc: WorldNpc,
        scenarioTriggerId: String,
        altScenarioId: String,
        viceFocusTarget: String
    ) {
        if (scenarioTriggerId.isNotBlank()) {
            if (altScenarioId.isNotBlank()) {
                // ジャクリーンのように複数シナリオに関与する重要NPCは状況に応じた話題選択が可能
                val s1Done = ScenarioSaveRepository.hasSavedProgress(this, scenarioTriggerId) &&
                    ScenarioSaveRepository.loadState(this, scenarioTriggerId).isCompleted
                if (!ScenarioSaveRepository.hasSavedProgress(this, scenarioTriggerId) &&
                    !ScenarioSaveRepository.hasSavedProgress(this, altScenarioId)
                ) {
                    startActivity(
                        Intent(this, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, scenarioTriggerId)
                            .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, npc.fullDisplayName)
                    )
                    return
                }
                val opts = arrayOf(
                    "⚔ 『魔剣の迷宮〈欠片喰らい〉の冒険』の依頼について話す" + (if (s1Done) "［クリア済］" else ""),
                    "🌙 『夜の目を追え』（違法魔香草事件）について話す"
                )
                StyledChoiceDialog.Builder(this)
                    .setTitle("💬 ${npc.fullDisplayName}との会話")
                    .setItems(opts) { _, which ->
                        val chosen = if (which == 0) scenarioTriggerId else altScenarioId
                        startActivity(
                            Intent(this, GmScenarioActivity::class.java)
                                .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, chosen)
                                .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, npc.fullDisplayName)
                        )
                    }
                    .setNegativeButton("キャンセル", null)
                    .show()
                return
            }

            startActivity(
                Intent(this, GmScenarioActivity::class.java)
                    .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, scenarioTriggerId)
                    .putExtra(GmScenarioActivity.EXTRA_FOCUS_NPC_TARGET, viceFocusTarget)
                    .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, npc.fullDisplayName)
            )
        } else {
            startActivity(
                Intent(this, GmScenarioActivity::class.java)
                    .putExtra(GmScenarioActivity.EXTRA_FREE_TALK_NPC_ID, npc.id)
            )
        }
    }

    private fun promptAcquireConnectionForPartyMember(npc: WorldNpc, tierLabel: String, honorCost: Int) {
        val party = activeParty()
        if (party.isEmpty()) return
        val labels = party.map { pc ->
            "${pc.characterName}（残名誉点: ${pc.remainingHonorPoints()}点 / 総名誉:${pc.honor}点）"
        }.toTypedArray()

        StyledChoiceDialog.Builder(this)
            .setTitle("🤝 ${npc.name}［$tierLabel: ${honorCost}点］を取得するPC")
            .setItems(labels) { _, idx ->
                val (ok, msg) = RaxiaWorldRepository.acquireNpcConnection(this, party[idx], npc, tierLabel, honorCost)
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                if (ok) renderActiveTabContent()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // TAB 3: 🕳 北方“奈落”遠征 ＆ “奈落の魔域”（シャロウアビス）探索・血盤・アビス強化
    // =========================================================================
    private fun renderAbyssTab(region: WorldRegion) {
        val colPrimary = ContextCompat.getColor(this, R.color.text_primary)
        val colSecondary = ContextCompat.getColor(this, R.color.text_secondary)
        val colGreen = ContextCompat.getColor(this, R.color.accent_green)
        val colBlue = ContextCompat.getColor(this, R.color.accent_blue)
        val colAmber = ContextCompat.getColor(this, R.color.accent_amber)
        val colRed = ContextCompat.getColor(this, R.color.accent_red)
        val colSurface = ContextCompat.getColor(this, R.color.surface_input)
        val colPurple = Color.parseColor("#9333EA")

        val party = activeParty()
        val abyssShards = RaxiaWorldRepository.countPartyItem(party, "gear_dx_abyss_shard", "アビスシャード")
        val disc1 = RaxiaWorldRepository.countPartyItem(party, "gear_dx_blood_disc", "悪魔の血盤")
        val disc2 = RaxiaWorldRepository.countPartyItem(party, "gear_adventuring_gear_demons_blood_scryer", "悪魔の血晶盤")
        val disc3 = RaxiaWorldRepository.countPartyItem(party, "gear_dx_archdemon_blood_crystal_disc", "大悪魔の血晶盤")

        // 1. 所持アビスシャード＆血盤ステータス＋アビス強化工房ショートカット
        val headerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        headerCard.addView(TextView(this).apply {
            val suhbarNote = if (currentPartyRegionId == "ursila_suhbar") "\n⛓ 現在地スフバール聖鉄鎖公国：特別秘法によりアビスカース2択軽減が適用されます！" else ""
            text = "💎 所持〈アビスシャード〉: ${abyssShards}個\n🩸 血盤所持数: 悪魔の血盤(≦8)×$disc1 ／ 悪魔の血晶盤(≦13)×$disc2 ／ 大悪魔の血晶盤(≦25)×$disc3$suhbarNote"
            textSize = 11.5f
            setTextColor(colPrimary)
        })
        headerCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
            text = "🕳 武具のアビス強化を行う（1回目シャード×3 / 2回目×6）"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(colPurple)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(7) }
            setOnClickListener {
                val curReg = currentRegion() ?: region
                val localForge = db.loadWorldFacilities(curReg.id).firstOrNull { it.facilityType in setOf("abyss_forge", "forge") }
                WorldFacilityDialogs.showForgeAndAbyssWorkshopDialog(this@WorldMapActivity, curReg, localForge, abyssFocusOnly = true) {
                    reloadWorldData(); refreshAllUi()
                }
            }
        })
        containerTabContent.addView(headerCard)

        // 2. この地域の“奈落の魔域”（シャロウアビス）または大魔域・“奈落”深奥探索カード
        val abyss = RaxiaWorldRepository.getOrSpawnShallowAbyssForRegion(this, region)
        val abCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        abCard.addView(TextView(this).apply {
            text = "🟣 ${abyss.title} ［${abyss.displayThreatLabel()}］"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E879F9"))
        })

        val stageDesc = when (abyss.stage) {
            0 -> "状態: 【未進入】外縁の歪みを観測中。血盤で脅威度を判別するか、内部へ突入できます。"
            1 -> "状態: 【最奥・〈奈落の核〉到達！】核を守護する「${abyss.guardianMonsterName}」（×${abyss.guardianCount}）が立ち塞がっています！"
            2 -> "状態: 【守護魔神撃破！】無防備になった〈奈落の核〉を破壊してアビスシャードを回収できます！"
            else -> "状態: 【消滅済】〈奈落の核〉は破壊されました。"
        }
        abCard.addView(TextView(this).apply {
            val envLine = if (abyss.stage >= 1 || abyss.isAppraised) "\n魔域環境: ${abyss.warpEnvironment}" else ""
            text = "$stageDesc$envLine\n予想獲得〈アビスシャード〉: 約${abyss.estimatedAbyssShards(party.size)}個"
            textSize = 11.5f
            setTextColor(colSecondary)
            setPadding(0, dp(4), 0, dp(8))
        })

        // 血盤による脅威度判別ボタン（未判別時）
        if (!abyss.isAppraised && abyss.stage < 2) {
            abCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                text = "🩸 血盤／血晶盤を使用して脅威度を判別する"
                textSize = 11f
                setTextColor(colAmber)
                backgroundTintList = ColorStateList.valueOf(colSurface)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
                setOnClickListener {
                    showBloodDiscSelectDialog(abyss, disc1, disc2, disc3)
                }
            })
        }

        when (abyss.stage) {
            0 -> {
                abCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                    text = "🚪 魔域内部へ突入する（外縁突破判定）"
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(colBlue)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    setOnClickListener {
                        if (region.id != currentPartyRegionId) {
                            Toast.makeText(this@WorldMapActivity, "先にこの地域（${region.name}）へ移動してから突入してください", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        val best = party.maxByOrNull { maxOf(it.skillLevel("lvSco"), it.skillLevel("lvRan"), it.skillLevel("lvSag")) + it.intB() }
                        val bonus = if (best != null) maxOf(best.skillLevel("lvSco"), best.skillLevel("lvRan"), best.skillLevel("lvSag")) + best.intB() else 4
                        val roll = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                        val dc = (abyss.threatLevel + 6).coerceIn(9, 22)
                        RaxiaWorldRepository.advanceWorldHours(this@WorldMapActivity, 2)
                        val map = RaxiaWorldRepository.loadActiveShallowAbysses(this@WorldMapActivity)
                        map[region.id] = abyss.copy(stage = 1)
                        RaxiaWorldRepository.saveActiveShallowAbysses(this@WorldMapActivity, map)
                        reloadWorldData()
                        refreshAllUi()
                        val msg = if (bonus + roll >= dc) {
                            "探索判定成功（達成値 ${bonus + roll} >= $dc）！空間の歪みを見抜き、最短経路で最奥の〈奈落の核〉へ到達しました！"
                        } else {
                            "魔域の歪みに翻弄されながらも（達成値 ${bonus + roll} < $dc）、最奥の〈奈落の核〉へ辿り着きました！"
                        }
                        Toast.makeText(this@WorldMapActivity, msg, Toast.LENGTH_LONG).show()
                    }
                })
            }
            1 -> {
                abCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                    text = "⚔ 守護魔神「${abyss.guardianMonsterName}」と決戦！（戦闘画面へ）"
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(colRed)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    setOnClickListener {
                        val payload = WorldCombatPayload(
                            sourceKind = if (region.id == "kolgana_the_abyss") "northern_abyss" else "abyss_guardian",
                            referenceId = abyss.id,
                            title = "【魔域決戦】${abyss.title}（脅威度${abyss.threatLevel}）",
                            regionId = region.id,
                            monsterIds = listOf(abyss.guardianMonsterId to abyss.guardianCount),
                            swordShardsOnLeader = abyss.swordShardCount,
                            suggestedGoldPerPc = abyss.threatLevel * 300,
                            suggestedExpPerPc = abyss.threatLevel * 150 + 100,
                            suggestedHonor = abyss.threatLevel * 5
                        )
                        startActivity(
                            Intent(this@WorldMapActivity, CombatActivity::class.java)
                                .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                        )
                    }
                })
                abCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                    text = "⚡ テーブルセッション用：勝利済として〈奈落の核〉露出へ進める"
                    textSize = 10.5f
                    setTextColor(colGreen)
                    backgroundTintList = ColorStateList.valueOf(colSurface)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5) }
                    setOnClickListener {
                        val map = RaxiaWorldRepository.loadActiveShallowAbysses(this@WorldMapActivity)
                        map[region.id] = abyss.copy(stage = 2, isAppraised = true)
                        RaxiaWorldRepository.saveActiveShallowAbysses(this@WorldMapActivity, map)
                        reloadWorldData()
                        refreshAllUi()
                    }
                })
            }
            2 -> {
                abCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                    text = "💥 〈奈落の核〉を破壊してアビスシャード回収！"
                    textSize = 12.5f
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(colGreen)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    setOnClickListener {
                        val resultMsg = RaxiaWorldRepository.destroyAbyssCoreAndClaimShards(this@WorldMapActivity, abyss)
                        reloadWorldData()
                        refreshAllUi()
                        AlertDialog.Builder(this@WorldMapActivity)
                            .setTitle("💥 〈奈落の核〉破壊・魔域消滅！")
                            .setMessage(resultMsg)
                            .setPositiveButton("OK", null)
                            .show()
                    }
                })
            }
        }

        abCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
            text = "🔄 新たな“奈落の魔域”を探索・再発生させる"
            textSize = 10.5f
            setTextColor(colSecondary)
            backgroundTintList = ColorStateList.valueOf(colSurface)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            setOnClickListener {
                RaxiaWorldRepository.spawnNewShallowAbyss(this@WorldMapActivity, region)
                reloadWorldData()
                refreshAllUi()
                Toast.makeText(this@WorldMapActivity, "新たな“奈落の魔域”の反応を捕捉しました！", Toast.LENGTH_SHORT).show()
            }
        })
        containerTabContent.addView(abCard)

        // 3. 大陸各地の特筆アビス・巨大魔域スポットへのクイックフォーカス
        val famousAbyssSpots = listOf(
            "kolgana_abyss_wall" to "🧱 “奈落の壁”（高さ100m超・コルガナ北限）",
            "kolgana_the_abyss" to "🕳 北方“奈落”（魔神の源泉・深奥領域）",
            "zamsaska_rusea" to "👑 旧王都ルセア（ザムサスカ“魔王”ゼガン領）",
            "bullight_chikatro" to "🔔 “箱庭迷宮”チカトロ（ブルライト巨大魔域）",
            "randorl_skull_castle" to "💀 髑髏城（ランドール“悪夢王”居城）",
            "ursila_suhbar" to "⛓ スフバール聖鉄鎖公国（特別アビス強化秘法）"
        )
        val jumpCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        jumpCard.addView(TextView(this).apply {
            text = "🧭 大陸主要アビス・対魔神拠点へ地図フォーカス"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colPrimary)
            setPadding(0, 0, 0, dp(6))
        })
        for ((spotId, label) in famousAbyssSpots) {
            if (allRegions.any { it.id == spotId }) {
                jumpCard.addView(Button(this).apply {
                minHeight = dp(42)
                minimumHeight = dp(42)
                isAllCaps = false
                setPadding(dp(10), dp(8), dp(10), dp(8))
                    text = label
                    textSize = 11f
                    setTextColor(colPrimary)
                    backgroundTintList = ColorStateList.valueOf(colSurface)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) }
                    setOnClickListener {
                        selectedRegionId = spotId
                        mapView.selectedRegionId = spotId
                        mapView.focusOnRegionId(spotId, 2.0f)
                        refreshAllUi()
                    }
                })
            }
        }
        containerTabContent.addView(jumpCard)
    }

    private fun showBloodDiscSelectDialog(
        abyss: ShallowAbyssInstance,
        disc1: Int,
        disc2: Int,
        disc3: Int
    ) {
        val items = arrayOf(
            "悪魔の血盤（脅威度8以下判別 / 400G）［所持:$disc1］",
            "悪魔の血晶盤（脅威度13以下判別 / 3,200G）［所持:$disc2］",
            "大悪魔の血晶盤（脅威度25以下判別 / 6,400G）［所持:$disc3］"
        )
        val ids = arrayOf(
            "gear_dx_blood_disc",
            "gear_adventuring_gear_demons_blood_scryer",
            "gear_dx_archdemon_blood_crystal_disc"
        )
        StyledChoiceDialog.Builder(this)
            .setTitle("🩸 使用する血盤を選択（使用時に砕け散ります）")
            .setItems(items) { _, which ->
                val (_, msg) = RaxiaWorldRepository.appraiseAbyssWithBloodDisc(this, abyss, ids[which])
                reloadWorldData()
                refreshAllUi()
                AlertDialog.Builder(this)
                    .setTitle("🩸 血盤による脅威度判別結果")
                    .setMessage(msg)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 地域サプリメント・MOD拡張データパック管理ダイアログ
    // =========================================================================
    private fun showRegionalPackManagerDialog() {
        val packs = db.listDataPacks()
        val lines = packs.map { p ->
            val badge = when {
                p.isMaster && p.priority >= 20 -> "[公式サプリ基盤]"
                p.isMaster -> "[基本ルルブDX]"
                p.priority >= 100 -> "[★追加サプリ優先]"
                else -> "[MOD拡張]"
            }
            "$badge ${p.name} (優先度:${p.priority})"
        }
        val msg = lines.joinToString("\n") +
            "\n\n※今後お渡しいただく各地域の詳細データやオリジナル地域JSONを読み込むと、基本ルルブDX（優先度10）より高い優先度（公式サプリ=100 / MOD=50）で街・風土・地域特産品・移動路・NPCを衝突なく上書き・拡張できます。"

        AlertDialog.Builder(this)
            .setTitle("📦 ラクシア地域拡張・サプリデータ管理")
            .setMessage(msg)
            .setPositiveButton("JSONパックを追加") { _, _ ->
                importSupplementLauncher.launch(arrayOf("application/json", "text/*"))
            }
            .setNeutralButton("地域拡張雛形JSON出力") { _, _ ->
                exportTemplateLauncher.launch("sw25_raxia_region_template.json")
            }
            .setNegativeButton("追加パック削除 / 閉じる") { _, _ ->
                val custom = packs.filter { !it.isMaster }
                if (custom.isNotEmpty()) {
                    StyledChoiceDialog.Builder(this)
                        .setTitle("削除する追加データパックを選択")
                        .setItems(custom.map { "${it.name} (${it.packId})" }.toTypedArray()) { _, idx ->
                            DataPackImporter.deletePack(db, custom[idx].packId)
                            reloadWorldData()
                            refreshAllUi()
                            Toast.makeText(this, "「${custom[idx].name}」を削除しました", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("キャンセル", null)
                        .show()
                }
            }
            .show()
    }
}
