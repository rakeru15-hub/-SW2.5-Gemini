package com.example.sw25floating.world

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldFacility
import com.example.sw25floating.data.WorldMacroRegion
import com.example.sw25floating.data.WorldNpc
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.data.WorldRoute
import com.example.sw25floating.scenario.CyrekodeScenarioEngine
import com.example.sw25floating.scenario.DemonsLineCampaignEngine
import com.example.sw25floating.scenario.GmScenarioActivity
import com.example.sw25floating.scenario.GriffonRoadCampaignEngine
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.scenario.ViceCityCampaignEngine
import com.example.sw25floating.shop.ShopActivity
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.ui.ModernLogAndDailyLifeUiHelper
import com.example.sw25floating.ui.StyledChoiceDialog
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 縦画面スマホRPGスタイル「現在地（タウンハブ）」＆「地域施設・移動チケット・NPC会話・魔域」共通UIビルダー
 * - ホーム画面下部の『📍 現在地』タブと『WorldMapActivity』の双方で統一された現代的カードレイアウトを提供
 * - 地図を常時表示せず、街の施設・タウン内移動タブ・NPC会話カード・シャロウアビスを広い縦空間で快適に操作可能
 */
object TownHubUiHelper {

    const val SUBTAB_FACILITIES = 0
    const val SUBTAB_TOWN_MAP = 1
    const val SUBTAB_TRAVEL = 2
    const val SUBTAB_DIRECTORY = 3
    const val SUBTAB_ABYSS = 4

    class State {
        var subTabIndex: Int = SUBTAB_FACILITIES // 0:施設, 1:街図(初期格納), 2:移動, 3:名鑑, 4:魔域
        var npcScopeMode: Int = 0 // 0:この街, 1:地方全域, 2:大陸全有名人
        var npcAccessFilter: Int = 0 // 0:全員, 1:いま会話可, 2:要資格/条件, 3:敵対/特殊
        var isLoreExpanded: Boolean = false
        var isTravelLogExpanded: Boolean = false
        var remoteTravelDestId: String = ""
        var travelModeFilter: String = "all"
        var resetToCurrentRequested: Boolean = false
        var isTownMapExpanded: Boolean = false
        var isInsideBuilding: Boolean = false
        var enteredBuildingRegionId: String = ""
        var enteredBuildingId: String = ""
    }

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpF(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun makePillBadge(
        ctx: Context,
        textVal: String,
        bgHex: String,
        fgHex: String,
        strokeHex: String? = null,
        marginEndDp: Int = 5
    ): TextView {
        return TextView(ctx).apply {
            text = textVal
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(fgHex))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 99f)
                setColor(Color.parseColor(bgHex))
                if (strokeHex != null) setStroke(dp(ctx, 1), Color.parseColor(strokeHex))
            }
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (marginEndDp > 0) marginEnd = dp(ctx, marginEndDp) }
        }
    }

    private fun makeMetricCell(
        ctx: Context,
        label: String,
        value: String,
        valueHex: String,
        marginEndDp: Int = 5
    ): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_stat_cell)
            setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (marginEndDp > 0) marginEnd = dp(ctx, marginEndDp)
            }
            addView(TextView(ctx).apply {
                text = label
                textSize = 9.5f
                setTextColor(Color.parseColor("#94A3B8"))
                maxLines = 1
            })
            addView(TextView(ctx).apply {
                text = value
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(valueHex))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
    }

    /**
     * ホーム画面『📍 現在地』タブ全体のレンダリング（街ヘッダー ＋ タウン内4サブタブ［施設 / 移動 / NPC・会話 / 魔域］）
     */
    fun renderHomeCurrentTownTab(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        state: State,
        onStateChanged: () -> Unit,
        onOpenFullWorldMap: (openMapCanvas: Boolean) -> Unit
    ) {
        container.removeAllViews()
        val allRegions = db.loadWorldRegions()
        val macroRegions = db.loadWorldMacroRegions()
        val allRoutes = db.loadWorldRoutes()
        val curId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        val curRegion = allRegions.firstOrNull { it.id == curId } ?: allRegions.firstOrNull() ?: return
        val curMacro = macroRegions.firstOrNull { it.id == curRegion.macroRegionId }

        // 1. 現在地タウンヒーローヘッダー（常時マップ非表示・ワンタップで大陸地図起動可）
        container.addView(
            buildTownHeroCard(
                ctx = ctx,
                region = curRegion,
                macro = curMacro,
                isCurrentLocation = true,
                state = state,
                mapActionLabel = "🗺 ワールドマップ",
                onMapAction = { onOpenFullWorldMap(true) },
                onToggleLore = {
                    state.isLoreExpanded = !state.isLoreExpanded
                    onStateChanged()
                }
            )
        )

        // 2. タウン内5サブタブ（🏛 施設 ｜ 🗺 街図［初期格納］ ｜ 🚂 移動 ｜ 👤 名鑑 ｜ 🕳 魔域）
        val tabBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_result_panel)
            setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(ctx, 10)
                bottomMargin = dp(ctx, 10)
            }
        }
        val tabSpecs = listOf(
            "🏛 施設",
            "🗺 街図",
            "🚂 移動",
            "👤 名鑑",
            "🕳 魔域"
        )
        tabSpecs.forEachIndexed { idx, title ->
            val sel = state.subTabIndex == idx
            tabBar.addView(TextView(ctx).apply {
                text = title
                textSize = 11.0f
                gravity = Gravity.CENTER
                isSingleLine = true
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                setBackgroundResource(if (sel) R.drawable.bg_tab_active else 0)
                setPadding(dp(ctx, 2), dp(ctx, 9), dp(ctx, 2), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    state.subTabIndex = idx
                    onStateChanged()
                }
            })
        }
        RaxiaWorldRepository.tryAutoDeliverReadyCraftOrders(ctx, showToast = true)
        container.addView(tabBar)

        RaxiaWorldRepository.formatPendingCraftBannerText(ctx)?.let { craftText ->
            container.addView(TextView(ctx).apply {
                text = craftText
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 6) }
                setOnClickListener {
                    RaxiaWorldRepository.showPendingCraftOrdersDialog(ctx, onStateChanged)
                }
            })
        }

        // 3. アクティブサブタブの内容を描画
        val bodyBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(bodyBox)

        if (state.resetToCurrentRequested) {
            state.resetToCurrentRequested = false
            state.remoteTravelDestId = ""
        }
        val targetTravelRegion = state.remoteTravelDestId
            .takeIf { it.isNotBlank() && it != curRegion.id }
            ?.let { tid -> allRegions.firstOrNull { it.id == tid } }
            ?: curRegion

        renderActiveSubTabInto(
            ctx = ctx,
            db = db,
            container = bodyBox,
            viewedRegion = if (state.subTabIndex == SUBTAB_TRAVEL) targetTravelRegion else curRegion,
            currentPartyRegion = curRegion,
            allRegions = allRegions,
            macroRegions = macroRegions,
            allRoutes = allRoutes,
            state = state,
            showDestinationPickerInTravel = true,
            onRefresh = onStateChanged,
            onSwitchToTravelForRegion = { destReg ->
                state.remoteTravelDestId = destReg.id
                state.subTabIndex = SUBTAB_TRAVEL
                onStateChanged()
            },
            onFocusRegionInBrowser = { focusId ->
                ctx.startActivity(
                    Intent(ctx, WorldMapActivity::class.java)
                        .putExtra(WorldMapActivity.EXTRA_OPEN_MAP_CANVAS, true)
                        .putExtra(WorldMapActivity.EXTRA_FOCUS_REGION_ID, focusId)
                        .putExtra(WorldMapActivity.EXTRA_INITIAL_TAB, SUBTAB_TRAVEL)
                )
            },
            onOpenRegionalMap = { reg ->
                ctx.startActivity(
                    Intent(ctx, WorldMapActivity::class.java)
                        .putExtra(WorldMapActivity.EXTRA_OPEN_MAP_CANVAS, true)
                        .putExtra(WorldMapActivity.EXTRA_FOCUS_REGION_ID, reg.id)
                        .putExtra(WorldMapActivity.EXTRA_INITIAL_MAP_TIER, WorldMapActivity.TIER_REGIONAL)
                )
            }
        )
    }

    /**
     * WorldMapActivity などの地域ブラウザとも共有する4タブ中身レンダラー
     */
    fun renderActiveSubTabInto(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        viewedRegion: WorldRegion,
        currentPartyRegion: WorldRegion,
        allRegions: List<WorldRegion>,
        macroRegions: List<WorldMacroRegion>,
        allRoutes: List<WorldRoute>,
        state: State,
        showDestinationPickerInTravel: Boolean,
        onRefresh: () -> Unit,
        onSwitchToTravelForRegion: (WorldRegion) -> Unit,
        onFocusRegionInBrowser: ((String) -> Unit)?,
        onOpenRegionalMap: ((WorldRegion) -> Unit)? = null
    ) {
        when (state.subTabIndex) {
            SUBTAB_FACILITIES -> renderFacilitiesSection(
                ctx = ctx,
                db = db,
                container = container,
                region = viewedRegion,
                currentPartyRegion = currentPartyRegion,
                macro = macroRegions.firstOrNull { it.id == viewedRegion.macroRegionId },
                state = state,
                onRefresh = onRefresh,
                onSwitchToTravel = { onSwitchToTravelForRegion(viewedRegion) }
            )
            SUBTAB_TOWN_MAP -> renderTownMapSection(
                ctx = ctx,
                db = db,
                container = container,
                region = viewedRegion,
                currentPartyRegion = currentPartyRegion,
                state = state,
                onRefresh = onRefresh,
                onSwitchToTravel = { onSwitchToTravelForRegion(viewedRegion) },
                onOpenRegionalMap = onOpenRegionalMap
            )
            SUBTAB_TRAVEL -> renderTravelSection(
                ctx = ctx,
                db = db,
                container = container,
                targetRegion = viewedRegion,
                currentPartyRegion = currentPartyRegion,
                allRegions = allRegions,
                macroRegions = macroRegions,
                allRoutes = allRoutes,
                state = state,
                showDestinationPicker = showDestinationPickerInTravel,
                onRefresh = onRefresh
            )
            SUBTAB_DIRECTORY -> renderNpcsSection(
                ctx = ctx,
                db = db,
                container = container,
                region = viewedRegion,
                currentPartyRegion = currentPartyRegion,
                allRegions = allRegions,
                state = state,
                onRefresh = onRefresh,
                onSwitchToTravelForRegion = onSwitchToTravelForRegion
            )
            SUBTAB_ABYSS -> renderAbyssSection(
                ctx = ctx,
                db = db,
                container = container,
                region = viewedRegion,
                currentPartyRegion = currentPartyRegion,
                allRegions = allRegions,
                onRefresh = onRefresh,
                onFocusRegionInBrowser = onFocusRegionInBrowser
            )
        }
    }

    fun buildTownHeroCard(
        ctx: Context,
        region: WorldRegion,
        macro: WorldMacroRegion?,
        isCurrentLocation: Boolean,
        state: State,
        mapActionLabel: String?,
        onMapAction: (() -> Unit)?,
        onToggleLore: () -> Unit
    ): View {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_hero_stage)
            setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // 上段ピル＆地図ボタン
        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(
            makePillBadge(
                ctx,
                if (isCurrentLocation) "📍 現在地" else "🔭 地域プレビュー",
                bgHex = if (isCurrentLocation) "#064E3B" else "#1E293B",
                fgHex = if (isCurrentLocation) "#6EE7B7" else "#93C5FD",
                strokeHex = if (isCurrentLocation) "#10B981" else "#475569"
            )
        )
        if (macro != null) {
            topRow.addView(
                makePillBadge(
                    ctx,
                    macro.name,
                    bgHex = "#172554",
                    fgHex = "#BAE6FD"
                )
            )
        }
        topRow.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        if (mapActionLabel != null && onMapAction != null) {
            topRow.addView(TextView(ctx).apply {
                text = mapActionLabel
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                setBackgroundResource(R.drawable.bg_rpg_resource_pill)
                setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
                setOnClickListener { onMapAction() }
            })
        }
        card.addView(topRow)

        // 街タイトル
        card.addView(TextView(ctx).apply {
            text = region.fullTitle
            textSize = 17.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 4))
        })

        // メタバッジ列（守りの剣・推奨Lv・危険度）
        val metaRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val hasSword = region.hasDefenseSword > 0
        metaRow.addView(
            makePillBadge(
                ctx,
                region.defenseSwordLabel(),
                bgHex = if (hasSword) "#1E3A8A" else "#450A0A",
                fgHex = if (hasSword) "#BFDBFE" else "#FECACA"
            )
        )
        metaRow.addView(
            makePillBadge(
                ctx,
                "推奨Lv.${region.recommendedLv}",
                bgHex = "#1E293B",
                fgHex = "#FDE68A"
            )
        )
        metaRow.addView(
            makePillBadge(
                ctx,
                "危険度 ★${region.dangerLevel}",
                bgHex = "#1E293B",
                fgHex = if (region.dangerLevel >= 4) "#FCA5A5" else "#CBD5E1",
                marginEndDp = 0
            )
        )
        card.addView(metaRow)

        // 1行概要＋開閉トグル
        val shortDesc = region.climateCulture.ifBlank { region.description }
        if (shortDesc.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = shortDesc
                textSize = 11.3f
                maxLines = if (state.isLoreExpanded) 20 else 2
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(dpF(ctx, 2f), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, dp(ctx, 7), 0, dp(ctx, 2))
            })
        }

        if (state.isLoreExpanded) {
            val govMeta = listOfNotNull(
                region.population.takeIf { it.isNotBlank() }?.let { "人口: $it" },
                region.ruler.takeIf { it.isNotBlank() }?.let { "統治: $it" },
                region.government.takeIf { it.isNotBlank() }?.let { "政体: $it" }
            ).joinToString(" ／ ")
            val detailSb = StringBuilder()
            if (govMeta.isNotEmpty()) detailSb.append(govMeta).append("\n")
            if (region.tags.isNotEmpty()) detailSb.append(region.tags.joinToString("  ") { "＃$it" }).append("\n")
            if (region.climateCulture.isNotBlank() && region.description.isNotBlank()) {
                detailSb.append("\n").append(region.description)
            }
            try {
                val extObj = JSONObject(region.extJson)
                val arr = extObj.optJSONArray(if (region.id == "kolgana_vice_city") "factions" else "districts")
                if (arr != null && arr.length() > 0) {
                    detailSb.append("\n\n【街区・地域詳細】")
                    for (i in 0 until arr.length()) {
                        detailSb.append("\n・").append(arr.optString(i))
                    }
                }
            } catch (_: Exception) {
            }
            if (detailSb.isNotBlank()) {
                card.addView(TextView(ctx).apply {
                    text = detailSb.toString().trim()
                    textSize = 11f
                    setLineSpacing(dpF(ctx, 2f), 1f)
                    setTextColor(Color.parseColor("#93C5FD"))
                    setBackgroundResource(R.drawable.bg_rpg_speech_bubble)
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 6) }
                })
            }
        }

        card.addView(TextView(ctx).apply {
            text = if (state.isLoreExpanded) "▲ 風土・統治・街区ガイドを閉じる" else "▼ 風土・統治・街区ガイドを詳しく見る"
            textSize = 10.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, dp(ctx, 6), 0, 0)
            setOnClickListener { onToggleLore() }
        })

        return card
    }

    fun ensureValidBuildingSelection(
        region: WorldRegion,
        buildings: List<TownMapAndBuildingEngine.TownBuilding>,
        state: State
    ): TownMapAndBuildingEngine.TownBuilding? {
        if (state.enteredBuildingRegionId != region.id) {
            state.enteredBuildingRegionId = region.id
            state.isInsideBuilding = false
            state.enteredBuildingId = (
                buildings.firstOrNull { it.category == TownMapAndBuildingEngine.BuildingCategory.GUILD }
                    ?: buildings.firstOrNull { it.category == TownMapAndBuildingEngine.BuildingCategory.INN }
                    ?: buildings.firstOrNull()
                )?.id.orEmpty()
        } else if (buildings.none { it.id == state.enteredBuildingId }) {
            state.enteredBuildingId = buildings.firstOrNull()?.id.orEmpty()
            state.isInsideBuilding = false
        }
        return buildings.firstOrNull { it.id == state.enteredBuildingId } ?: buildings.firstOrNull()
    }

    private fun buildSimpleMenuRow(
        ctx: Context,
        icon: String,
        iconBgHex: String,
        iconBorderHex: String,
        title: String,
        rightBadgeText: String = "",
        rightBadgeBgHex: String = "#1E293B",
        rightBadgeFgHex: String = "#CBD5E1",
        rowBgHex: String = "#111C2E",
        rowPressedHex: String = "#1A2C47",
        rowBorderHex: String = "#273B59",
        minHeightDp: Int = 52,
        bottomMarginDp: Int = 7,
        onClick: () -> Unit
    ): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(ctx, minHeightDp)
            background = StyledChoiceDialog.buildSelectableCardDrawable(
                ctx,
                rowBgHex,
                rowPressedHex,
                rowBorderHex,
                cornerDp = 12,
                strokeWidthDp = 1
            )
            setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (bottomMarginDp > 0) bottomMargin = dp(ctx, bottomMarginDp)
            }
            setOnClickListener { onClick() }
        }

        val badgeSize = dp(ctx, 34)
        row.addView(TextView(ctx).apply {
            text = icon
            textSize = 15f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 9f)
                setColor(Color.parseColor(iconBgHex))
                setStroke(dp(ctx, 1), Color.parseColor(iconBorderHex))
            }
            layoutParams = LinearLayout.LayoutParams(badgeSize, badgeSize).apply {
                marginEnd = dp(ctx, 11)
            }
        })

        row.addView(TextView(ctx).apply {
            text = title
            textSize = 13.8f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        if (rightBadgeText.isNotBlank()) {
            row.addView(TextView(ctx).apply {
                text = rightBadgeText
                textSize = 10.2f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(rightBadgeFgHex))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(ctx, 99f)
                    setColor(Color.parseColor(rightBadgeBgHex))
                }
                setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(ctx, 8) }
            })
        }

        row.addView(TextView(ctx).apply {
            text = "›"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
            setPadding(dp(ctx, 7), 0, dp(ctx, 1), 0)
        })

        return row
    }

    // =========================================================================
    // SUB-TAB 0: 🏛 施設（2ステップのシンプルな場所選択メニュー ⇔ 施設内シンプルメニュー）
    // =========================================================================
    private fun renderFacilitiesSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        region: WorldRegion,
        currentPartyRegion: WorldRegion,
        macro: WorldMacroRegion?,
        state: State,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit
    ) {
        val isHere = region.id == currentPartyRegion.id
        val party = CharacterRepository.loadPartyMembers(ctx)
        val townLayout = TownMapAndBuildingEngine.buildTownLayout(db, region)
        val buildings = townLayout.buildings
        val activeBuilding = ensureValidBuildingSelection(region, buildings, state)

        // ステップ2：施設に入館している時はその建物内のシンプルな機能・会話メニューだけを表示
        if (state.isInsideBuilding && activeBuilding != null) {
            container.addView(
                buildActiveBuildingInteriorPanel(
                    ctx = ctx,
                    db = db,
                    region = region,
                    building = activeBuilding,
                    isHere = isHere,
                    party = party,
                    state = state,
                    onRefresh = onRefresh,
                    onSwitchToTravel = onSwitchToTravel
                )
            )
            return
        }

        // ステップ1：街の場所・施設シンプルリスト（世界樹の迷宮風の明快な1行メニューをスマホ縦画面向けに最適化）
        val spheres = RaxiaWorldRepository.evaluatePartyDivineSpheres(ctx, region, macro)
        if (spheres.isNotEmpty()) {
            val anyPenalty = spheres.any { it.effectiveExtraMp > 0 }
            val summary = spheres.joinToString(" / ") { "${it.pcName}:${if (it.effectiveExtraMp > 0) "+${it.effectiveExtraMp}MP" else "通常"}" }
            container.addView(TextView(ctx).apply {
                text = "⛪ 神聖魔法勢力圏: $summary"
                textSize = 10.6f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (anyPenalty) "#FDE68A" else "#86EFAC"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 11), dp(ctx, 7), dp(ctx, 11), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
            })
        }

        if (isHere && (region.macroRegionId == "bullight" || region.id.startsWith("bullight_"))) {
            container.addView(Button(ctx).apply {
                minHeight = dp(ctx, 40)
                minimumHeight = dp(ctx, 40)
                isAllCaps = false
                text = "📘 ブルライト博物誌メニュー（伝統衣装7種・地方経験表11種・希少特産納品）"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E0F2FE"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E3A5F"))
                setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    val leadPc = party.firstOrNull() ?: CharacterRepository.loadAll(ctx).firstOrNull()
                    StyledChoiceDialog.show(
                        ctx = ctx,
                        icon = "📘",
                        title = "『ブルライト博物誌』地域文化＆特産メニュー",
                        subtitle = "現在地：${region.name}",
                        items = arrayOf(
                            "👗 ブルライトの伝統衣装 全7種（選択ルール効果・現地仕立て）",
                            "📜 ブルライト地方経験表（全11地域＋6サブ表ロール＆経歴記録）",
                            "🏆 ブルライト希少特産品・戦利品納品交換（自傷命令回路・サンドアーマー等）"
                        )
                    ) { pick ->
                        when (pick) {
                            0 -> if (leadPc != null) {
                                com.example.sw25floating.character.BurlightCultureCatalog.showBurlightCostumesDialog(ctx, db, leadPc) { onRefresh() }
                            }
                            1 -> com.example.sw25floating.character.BurlightCultureCatalog.showBurlightExperienceDialog(ctx, db, leadPc) { onRefresh() }
                            2 -> com.example.sw25floating.character.BurlightCultureCatalog.showRareSpecialtyExchangeDialog(ctx, db, region.id, onRefresh)
                        }
                    }
                }
            })
        }

        // 見出し行 ＋ 隣の『🗺 街図』タブへのワンタップ導線
        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        headerRow.addView(TextView(ctx).apply {
            text = if (isHere) "🏛 訪れる場所・施設を選択" else "🔭 ${region.name.substringBefore("（")} の施設一覧"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(TextView(ctx).apply {
            text = "🗺 街図で見る ›"
            textSize = 11.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
            setOnClickListener {
                state.subTabIndex = SUBTAB_TOWN_MAP
                onRefresh()
            }
        })
        container.addView(headerRow)

        // 各場所・施設のシンプルな1行選択ボタン（52dp高・余計な多段説明を排して一目で選べるデザイン）
        for (bld in buildings) {
            val hasVip = bld.importantNpcs.isNotEmpty()
            val badgeText = if (hasVip) "★${bld.importantNpcs.size}名" else bld.category.label
            val badgeBg = if (hasVip) "#422006" else "#1E293B"
            val badgeFg = if (hasVip) "#FDE047" else "#94A3B8"
            container.addView(
                buildSimpleMenuRow(
                    ctx = ctx,
                    icon = bld.icon,
                    iconBgHex = bld.category.pinBgHex,
                    iconBorderHex = bld.category.pinBorderHex,
                    title = bld.simpleMenuTitle,
                    rightBadgeText = badgeText,
                    rightBadgeBgHex = badgeBg,
                    rightBadgeFgHex = badgeFg,
                    minHeightDp = 52,
                    bottomMarginDp = 7
                ) {
                    state.enteredBuildingRegionId = region.id
                    state.enteredBuildingId = bld.id
                    state.isInsideBuilding = true
                    onRefresh()
                }
            )
        }

        // この街で進行可能な公式シナリオがある場合はシンプルな1行エントリとして下部に配置
        val regionalScenarios = ScenarioSaveRepository.listScenariosForRegion(db, region.id)
        if (regionalScenarios.isNotEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "🎭 この街の物語・キャンペーン"
                textSize = 11.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(dp(ctx, 2), dp(ctx, 6), dp(ctx, 2), dp(ctx, 6))
            })
            for (entry in regionalScenarios) {
                val stBadge = when {
                    !ScenarioSaveRepository.hasSavedProgress(ctx, entry.scenarioId) -> "未開始"
                    ScenarioSaveRepository.loadState(ctx, entry.scenarioId).isCompleted -> "完結"
                    else -> "進行中"
                }
                container.addView(
                    buildSimpleMenuRow(
                        ctx = ctx,
                        icon = "🎭",
                        iconBgHex = "#78350F",
                        iconBorderHex = "#F59E0B",
                        title = entry.title,
                        rightBadgeText = if (isHere) stBadge else "要移動",
                        rightBadgeBgHex = "#451A03",
                        rightBadgeFgHex = "#FDE68A",
                        rowBgHex = "#1C160C",
                        rowPressedHex = "#2E2310",
                        rowBorderHex = "#B45309",
                        minHeightDp = 50,
                        bottomMarginDp = 7
                    ) {
                        if (isHere) {
                            ctx.startActivity(
                                Intent(ctx, GmScenarioActivity::class.java)
                                    .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, entry.scenarioId)
                            )
                        } else {
                            onSwitchToTravel()
                        }
                    }
                )
            }
        }

        if (!isHere) {
            container.addView(
                buildSimpleMenuRow(
                    ctx = ctx,
                    icon = "🚂",
                    iconBgHex = "#075985",
                    iconBorderHex = "#38BDF8",
                    title = "この街への移動ルートを選ぶ",
                    rightBadgeText = "移動タブ",
                    rightBadgeBgHex = "#0C4A6E",
                    rightBadgeFgHex = "#BAE6FD",
                    rowBgHex = "#0F2942",
                    rowPressedHex = "#163B5E",
                    rowBorderHex = "#38BDF8",
                    minHeightDp = 50,
                    bottomMarginDp = 4
                ) {
                    onSwitchToTravel()
                }
            )
        }
    }

    // =========================================================================
    // SUB-TAB 1: 🗺 街図（普段は格納・開くと全幅の重ならない街区マップ＋番号順クイック入館）
    // =========================================================================
    private fun renderTownMapSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        region: WorldRegion,
        currentPartyRegion: WorldRegion,
        state: State,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit,
        onOpenRegionalMap: ((WorldRegion) -> Unit)? = null
    ) {
        val isHere = region.id == currentPartyRegion.id
        val townLayout = TownMapAndBuildingEngine.buildTownLayout(db, region)
        val buildings = townLayout.buildings
        val selectedBuilding = ensureValidBuildingSelection(region, buildings, state)
        val hiResCity = AlframeHighResAtlasEngine.getCityBasemapSpec(ctx, region.id)
        val regAtlas = AlframeHighResAtlasEngine.findRegionalAtlasForRegionId(ctx, region.id, region.macroRegionId)

        val mapCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 11), dp(ctx, 10), dp(ctx, 11), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(ctx, 6)
            }
        }
        titleCol.addView(TextView(ctx).apply {
            val hiPrefix = if (hiResCity != null) "✨ " else "🗺 "
            text = "${hiPrefix}${region.name.substringBefore("（")} 街区詳細図（全${buildings.size}施設）"
            textSize = 13.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(ctx).apply {
            val hiSub = if (hiResCity != null) "専用高精細イラスト街図 ｜ " else ""
            text = "${hiSub}${townLayout.mapSubtitle}"
            textSize = 10.1f
            setTextColor(Color.parseColor(if (hiResCity != null) "#FDE68A" else "#93C5FD"))
        })
        headRow.addView(titleCol)

        if (onOpenRegionalMap != null) {
            val shortReg = (regAtlas?.title ?: "地方図")
                .removeSuffix("詳細図").removeSuffix("広域詳細図").removeSuffix("地方").trim()
            headRow.addView(TextView(ctx).apply {
                text = "🗺 ${shortReg}図へ"
                textSize = 10.0f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E0F2FE"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(ctx, 99f)
                    setColor(Color.parseColor("#0C4A6E"))
                    setStroke(dp(ctx, 1), Color.parseColor("#38BDF8"))
                }
                setPadding(dp(ctx, 9), dp(ctx, 5), dp(ctx, 9), dp(ctx, 5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(ctx, 5) }
                setOnClickListener {
                    onOpenRegionalMap(region)
                }
            })
        }

        headRow.addView(TextView(ctx).apply {
            text = if (state.isTownMapExpanded) "🔽 標準" else "🔍 拡大枠"
            textSize = 10.0f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(ctx, 9), dp(ctx, 5), dp(ctx, 9), dp(ctx, 5))
            setOnClickListener {
                state.isTownMapExpanded = !state.isTownMapExpanded
                onRefresh()
            }
        })
        mapCard.addView(headRow)

        val baseHeightDp = TownLocalMapView.recommendedHeightDp(buildings.size)
        val mapHeightPx = dp(ctx, baseHeightDp + if (state.isTownMapExpanded) 84 else 0)
        val townMapView = TownLocalMapView(ctx).apply {
            layoutSpec = townLayout
            selectedBuildingId = selectedBuilding?.id.orEmpty()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, mapHeightPx).apply {
                topMargin = dp(ctx, 8)
            }
            onBuildingTapped = { tapped ->
                state.enteredBuildingRegionId = region.id
                state.enteredBuildingId = tapped.id
                onRefresh()
            }
            onBuildingEnterRequested = { tapped ->
                state.enteredBuildingRegionId = region.id
                state.enteredBuildingId = tapped.id
                state.isInsideBuilding = true
                state.subTabIndex = SUBTAB_FACILITIES
                onRefresh()
            }
        }
        mapCard.addView(townMapView)

        // 選択中の建物バー ＋ ワンタップ入館ボタン
        if (selectedBuilding != null) {
            val selBar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(ctx, 11f)
                    setColor(Color.parseColor("#0D223B"))
                    setStroke(dp(ctx, 1), Color.parseColor("#38BDF8"))
                }
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 9) }
            }
            val selCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, 8)
                }
            }
            selCol.addView(TextView(ctx).apply {
                val vipNote = if (selectedBuilding.importantNpcs.isNotEmpty()) " ｜ ★重要人物${selectedBuilding.importantNpcs.size}名" else ""
                text = "[${selectedBuilding.pinNumber}] 📍${selectedBuilding.districtName}$vipNote"
                textSize = 10.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
            })
            selCol.addView(TextView(ctx).apply {
                text = "${selectedBuilding.icon} ${selectedBuilding.simpleMenuTitle}"
                textSize = 13.5f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            selBar.addView(selCol)

            selBar.addView(Button(ctx).apply {
                minHeight = dp(ctx, 44)
                minimumHeight = dp(ctx, 44)
                isAllCaps = false
                text = if (isHere) "🚪 入る ›" else "👁 詳細 ›"
                textSize = 12.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
                setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0)
                setOnClickListener {
                    state.enteredBuildingRegionId = region.id
                    state.enteredBuildingId = selectedBuilding.id
                    state.isInsideBuilding = true
                    state.subTabIndex = SUBTAB_FACILITIES
                    onRefresh()
                }
            })
            mapCard.addView(selBar)
        }

        container.addView(mapCard)

        // マップ番号順・2列クイック入館ボタン（ピン番号と完全連動・押しやすい46dp高）
        container.addView(TextView(ctx).apply {
            text = "🔢 地図番号から直接入る（タップで施設内へ）"
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 6))
        })

        var idx = 0
        while (idx < buildings.size) {
            val pairRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 6) }
            }
            for (col in 0..1) {
                val bld = buildings.getOrNull(idx + col)
                if (bld != null) {
                    val isSel = bld.id == selectedBuilding?.id
                    val cell = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        minimumHeight = dp(ctx, 46)
                        background = StyledChoiceDialog.buildSelectableCardDrawable(
                            ctx,
                            if (isSel) "#123052" else "#111C2E",
                            "#1B3B63",
                            if (isSel) "#38BDF8" else "#273B59",
                            cornerDp = 10,
                            strokeWidthDp = 1
                        )
                        setPadding(dp(ctx, 9), dp(ctx, 7), dp(ctx, 8), dp(ctx, 7))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (col == 0) marginEnd = dp(ctx, 6)
                        }
                        setOnClickListener {
                            state.enteredBuildingRegionId = region.id
                            state.enteredBuildingId = bld.id
                            state.isInsideBuilding = true
                            state.subTabIndex = SUBTAB_FACILITIES
                            onRefresh()
                        }
                    }
                    cell.addView(TextView(ctx).apply {
                        text = "${bld.pinNumber}"
                        textSize = 10.5f
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#0F172A"))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(Color.parseColor(if (bld.importantNpcs.isNotEmpty()) "#FBBF24" else "#7DD3FC"))
                        }
                        val numSz = dp(ctx, 20)
                        layoutParams = LinearLayout.LayoutParams(numSz, numSz).apply {
                            marginEnd = dp(ctx, 7)
                        }
                    })
                    cell.addView(TextView(ctx).apply {
                        text = "${bld.icon} ${bld.simpleMenuTitle}"
                        textSize = 11.6f
                        isSingleLine = true
                        ellipsize = TextUtils.TruncateAt.END
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    pairRow.addView(cell)
                } else {
                    pairRow.addView(View(ctx).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
            }
            container.addView(pairRow)
            idx += 2
        }

        if (!isHere) {
            container.addView(makeSpecialServiceButton(ctx, "🚂 移動タブでこの街へ向かう", "#0284C7") {
                onSwitchToTravel()
            })
        }
    }

    /**
     * ステップ2：選択した施設・建物の「館内シンプルメニュー」
     * - 上部の『← 街の場所・施設一覧へ戻る』でいつでも1タップ帰還
     * - 施設サービスも館内人物との会話も、余計な装飾を削ぎ落とした50〜54dpの押しやすい行ボタンで統一
     */
    private fun buildActiveBuildingInteriorPanel(
        ctx: Context,
        db: Sw25Database,
        region: WorldRegion,
        building: TownMapAndBuildingEngine.TownBuilding,
        isHere: Boolean,
        party: List<CharacterSheet>,
        state: State,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit
    ): View {
        val wrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // 1. 戻るナビゲーション行（46dp高・片手で押しやすいサイズ）
        val navRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        val backBtn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(ctx, 44)
            background = StyledChoiceDialog.buildSelectableCardDrawable(
                ctx, "#17253B", "#223656", "#38BDF8", cornerDp = 11, strokeWidthDp = 1
            )
            setPadding(dp(ctx, 13), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(ctx, 8)
            }
            setOnClickListener {
                state.isInsideBuilding = false
                onRefresh()
            }
        }
        backBtn.addView(TextView(ctx).apply {
            text = "← 街の場所・施設一覧へ戻る"
            textSize = 12.8f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
        })
        navRow.addView(backBtn)

        val mapJumpBtn = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = dp(ctx, 44)
            background = StyledChoiceDialog.buildSelectableCardDrawable(
                ctx, "#111C2E", "#1D2F4D", "#475569", cornerDp = 11, strokeWidthDp = 1
            )
            setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            setOnClickListener {
                state.subTabIndex = SUBTAB_TOWN_MAP
                onRefresh()
            }
        }
        mapJumpBtn.addView(TextView(ctx).apply {
            text = "🗺 街図[${building.pinNumber}]"
            textSize = 11.8f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
        })
        navRow.addView(mapJumpBtn)
        wrapper.addView(navRow)

        // 2. 簡潔な施設ヘッダー
        val headCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 13f)
                setColor(Color.parseColor("#0D1B30"))
                setStroke(dp(ctx, 1), Color.parseColor("#38BDF8"))
            }
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }
        val hRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hRow.addView(buildIconBadge(ctx, building.icon, building.category.pinBgHex, "#38BDF8"))
        val tCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        tCol.addView(TextView(ctx).apply {
            val statusStr = if (isHere) "📍${building.districtName}" else "🔭未到着（${building.districtName}）"
            text = "$statusStr ｜ ${building.category.label}"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
        })
        tCol.addView(TextView(ctx).apply {
            text = building.name
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 2), 0, 0)
        })
        hRow.addView(tCol)
        headCard.addView(hRow)

        if (building.description.isNotBlank()) {
            headCard.addView(TextView(ctx).apply {
                text = building.description
                textSize = 11.2f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(dpF(ctx, 1.5f), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, dp(ctx, 6), 0, 0)
            })
        }
        wrapper.addView(headCard)

        // 3. 施設コマンド（シンプルな1行メニューボタン）
        val fac = building.linkedFacility
        val hasAnyService = fac != null || (building.hasMartialDojo && isHere) || (isHere && building.specialServiceKey.isNotBlank())
        if (hasAnyService) {
            wrapper.addView(TextView(ctx).apply {
                text = "🏛 施設メニュー"
                textSize = 11.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 6))
            })
        }

        if (fac != null) {
            val (svcIcon, svcTitle, svcBadge, svcHex) = when (fac.facilityType) {
                "shop" -> {
                    val buyPct = (fac.priceRate * 100).roundToInt()
                    val sellPct = (fac.sellRate * 100).roundToInt()
                    listOf("🛒", if (isHere) "買い物・売却をする" else "買い物・売却（要現地移動）", "販売${buyPct}%/買取${sellPct}%", "#059669")
                }
                "inn" -> listOf("🛏", "宿泊・食事・休憩をとる", "HP/MP回復", "#2563EB")
                "guild" -> listOf("⚔", "依頼ボード・かけら奉納・昇格", "ギルド業務", "#D97706")
                "temple" -> listOf("⛪", "神殿参拝・ほこら建立", "勢力圏", "#0284C7")
                "forge", "abyss_forge" -> listOf("🔨", "武具鍛冶・アビス強化", "工房", "#EA580C")
                "arena" -> listOf("🏟", "闘技場ランク戦・興行受付", "闘技場", "#E11D48")
                else -> listOf("🏛", "施設サービスを利用する", "", "#3B82F6")
            }
            wrapper.addView(
                buildSimpleMenuRow(
                    ctx = ctx,
                    icon = svcIcon,
                    iconBgHex = svcHex,
                    iconBorderHex = "#BAE6FD",
                    title = svcTitle,
                    rightBadgeText = svcBadge,
                    rightBadgeBgHex = "#0F172A",
                    rightBadgeFgHex = "#FDE68A",
                    rowBgHex = "#102840",
                    rowPressedHex = "#173A5C",
                    rowBorderHex = "#38BDF8",
                    minHeightDp = 52,
                    bottomMarginDp = 7
                ) {
                    handleFacilityClick(ctx, region, fac, isHere, party, onRefresh, onSwitchToTravel)
                }
            )
        }

        if (building.hasMartialDojo && isHere) {
            wrapper.addView(
                buildSimpleMenuRow(
                    ctx = ctx,
                    icon = "🥋",
                    iconBgHex = "#5B21B6",
                    iconBorderHex = "#C4B5FD",
                    title = "流派入門・秘伝を学ぶ",
                    rightBadgeText = "道場",
                    rightBadgeBgHex = "#2E1065",
                    rightBadgeFgHex = "#DDD6FE",
                    minHeightDp = 50,
                    bottomMarginDp = 7
                ) {
                    val candidates = party.ifEmpty { CharacterRepository.loadAll(ctx) }
                    if (candidates.isEmpty()) {
                        Toast.makeText(ctx, "先に冒険者を作成またはスカウトしてください", Toast.LENGTH_SHORT).show()
                    } else if (candidates.size == 1) {
                        MartialSchoolCatalog.showMartialSchoolWorkshopDialog(ctx, db, candidates.first()) { onRefresh() }
                    } else {
                        StyledChoiceDialog.show(
                            ctx = ctx,
                            icon = "🥋",
                            title = "流派・秘伝道場を訪ねる冒険者を選択",
                            items = candidates.map { "${it.characterName}（Lv.${it.adventurerLevel()} ${it.race} ｜ 残名誉:${it.remainingHonorPoints()}点）" }.toTypedArray()
                        ) { idx ->
                            val picked = candidates.getOrNull(idx) ?: return@show
                            MartialSchoolCatalog.showMartialSchoolWorkshopDialog(ctx, db, picked) { onRefresh() }
                        }
                    }
                }
            )
        }

        if (isHere && building.specialServiceKey.isNotBlank()) {
            when (building.specialServiceKey) {
                "kingsfall_rail" -> wrapper.addView(
                    buildSimpleMenuRow(
                        ctx = ctx, icon = "🚃", iconBgHex = "#065F46", iconBorderHex = "#6EE7B7",
                        title = "環城線・東西線に乗車／1日パス購入", rightBadgeText = "鉄道駅",
                        minHeightDp = 50, bottomMarginDp = 7
                    ) {
                        WorldFacilityDialogs.showKingsfallTransitDialog(ctx) { onRefresh() }
                    }
                )
                "cyrekode_fly" -> wrapper.addView(
                    buildSimpleMenuRow(
                        ctx = ctx, icon = "🪽", iconBgHex = "#065F46", iconBorderHex = "#6EE7B7",
                        title = "飛行騎獣レンタル・契約", rightBadgeText = "空遊ギルド",
                        minHeightDp = 50, bottomMarginDp = 7
                    ) {
                        CyrekodeScenarioEngine.showFlyingMountRentalDialog(ctx) { _, _ -> onRefresh() }
                    }
                )
                "yushiz_doll" -> wrapper.addView(
                    buildSimpleMenuRow(
                        ctx = ctx, icon = "🧪", iconBgHex = "#5B21B6", iconBorderHex = "#C4B5FD",
                        title = "ボトルドール工房・特別魔法学", rightBadgeText = "学園工房",
                        minHeightDp = 50, bottomMarginDp = 7
                    ) {
                        val leader = party.firstOrNull() ?: CharacterRepository.loadAll(ctx).firstOrNull()
                        if (leader != null) MartialSchoolCatalog.showMaAndOpbAdvancedRulesDialog(ctx, leader) { onRefresh() }
                    }
                )
                "griffon_platoon" -> wrapper.addView(
                    buildSimpleMenuRow(
                        ctx = ctx, icon = "🦅", iconBgHex = "#92400E", iconBorderHex = "#FBBF24",
                        title = "プラトーン編成・黄金呪刻工房", rightBadgeText = "キャラバン",
                        minHeightDp = 50, bottomMarginDp = 7
                    ) {
                        val st = ScenarioSaveRepository.loadState(ctx, GriffonRoadCampaignEngine.SCENARIO_ID)
                        StyledChoiceDialog.show(
                            ctx = ctx,
                            icon = "🦅",
                            title = "黄金のキャラバン＆黄金呪刻メニュー",
                            items = arrayOf(
                                "🦅 プラトーン編成・人材雇用・専用装備",
                                "✨ 黄金呪刻鍛冶工房（新規呪刻・〈紅金〉強化）",
                                "📘 バトルギミック全25種図鑑"
                            )
                        ) { pick ->
                            when (pick) {
                                0 -> GriffonRoadCampaignEngine.showPlatoonManagerDialog(ctx, GriffonRoadCampaignEngine.currentEpisode(st).coerceAtLeast(1)) { onRefresh() }
                                1 -> GriffonRoadCampaignEngine.showGoldEnchantmentForgeDialog(ctx) { onRefresh() }
                                else -> GriffonRoadCampaignEngine.showBattleGimmickCodexDialog(ctx)
                            }
                        }
                    }
                )
            }
        }

        // 4. 館内にいる人物（重要NPC ＆ 働く住民）とのシンプルな会話選択リスト
        val totalPeople = building.importantNpcs.size + building.residents.size
        if (totalPeople > 0) {
            wrapper.addView(TextView(ctx).apply {
                text = "💬 話しかける人物を選択（${totalPeople}名）"
                textSize = 11.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(ctx, 2), dp(ctx, 6), dp(ctx, 2), dp(ctx, 6))
            })
        }

        // 4-A. 重要NPC（54dp高のシンプル1行タッチカード＋必要時のみコンパクトな🤝人脈ピル）
        for (npc in building.importantNpcs) {
            val accessEval = NpcConversationEngine.evaluateAccess(ctx, db, npc, party)
            val extObj = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
            val scenarioTriggerId = extObj.optString("scenario_trigger_id", "")
            val altScenarioId = extObj.optString("alt_scenario_id", "")
            val viceFocusTarget = extObj.optString("vice_focus_target", "")

            val npcRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                minimumHeight = dp(ctx, 56)
                background = StyledChoiceDialog.buildSelectableCardDrawable(
                    ctx,
                    "#132238",
                    "#1D3354",
                    if (accessEval.status.isConversable) "#38BDF8" else "#F59E0B",
                    cornerDp = 12,
                    strokeWidthDp = 1
                )
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 7) }
                setOnClickListener {
                    if (isHere) {
                        launchNpcConversationInBuilding(
                            ctx = ctx,
                            npc = npc,
                            building = building,
                            scenarioTriggerId = scenarioTriggerId,
                            altScenarioId = altScenarioId,
                            viceFocusTarget = viceFocusTarget
                        )
                    } else {
                        Toast.makeText(ctx, "この街へ移動して入館すると『${npc.name}』と会話できます", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val spriteId = PixelArtIconRenderer.resolveForWorldNpc(npc)
            val npcDemo = listOf(npc.roleTitle, npc.race, npc.gender, npc.age).filter { it.isNotBlank() }.joinToString(" · ")
            npcRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    ctx, spriteId, sizeDp = 48, bgHex = "#090E1A",
                    borderHex = if (npc.alignment == "hostile") "#FB7185" else "#FBBF24"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 10)
                    setOnClickListener {
                        PixelArtIconRenderer.showPortraitPreviewDialog(ctx, spriteId, npc.fullDisplayName, npcDemo)
                    }
                }
            )

            val nCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            nCol.addView(TextView(ctx).apply {
                text = "★ ${npc.fullDisplayName}"
                textSize = 13.4f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            nCol.addView(TextView(ctx).apply {
                val roleShort = npc.roleTitle.ifBlank { npc.race }.ifBlank { "重要人物" }
                text = "$roleShort ｜ ${accessEval.badgeLabel}"
                textSize = 10.6f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor(if (accessEval.status.isConversable) "#86EFAC" else "#FDE68A"))
            })
            npcRow.addView(nCol)

            if (isHere && npc.isConnectable) {
                val tiers = listOfNotNull(
                    npc.honorAcquaintance?.let { "顔見知り" to it },
                    npc.honorFriend?.let { "友人" to it },
                    npc.honorCloseFriend?.let { "貴重な友人" to it }
                )
                if (tiers.isNotEmpty()) {
                    npcRow.addView(TextView(ctx).apply {
                        text = "🤝人脈"
                        textSize = 10.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FDE68A"))
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dpF(ctx, 8f)
                            setColor(Color.parseColor("#422006"))
                            setStroke(dp(ctx, 1), Color.parseColor("#F59E0B"))
                        }
                        setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = dp(ctx, 6) }
                        setOnClickListener {
                            val labels = tiers.map { "${it.first}（名誉点 ${it.second}点）" }.toTypedArray()
                            StyledChoiceDialog.Builder(ctx)
                                .setTitle("🤝 ${npc.name} と結ぶコネクション")
                                .setItems(labels) { _, which ->
                                    val (tName, cost) = tiers[which]
                                    promptAcquireNpcConnection(ctx, npc, tName, cost, onRefresh)
                                }
                                .setNegativeButton("キャンセル", null)
                                .show()
                        }
                    })
                }
            }

            npcRow.addView(TextView(ctx).apply {
                text = if (isHere) "💬 ›" else "🔒"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (isHere) "#7DD3FC" else "#64748B"))
                setPadding(dp(ctx, 8), 0, dp(ctx, 2), 0)
            })
            wrapper.addView(npcRow)
        }

        // 4-B. 館内で働く多様な職業の住民（52dp高のシンプル1行タッチカード）
        for (res in building.residents) {
            val resRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                minimumHeight = dp(ctx, 52)
                background = StyledChoiceDialog.buildSelectableCardDrawable(
                    ctx, "#111C2E", "#1A2C47", "#273B59", cornerDp = 12, strokeWidthDp = 1
                )
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 7) }
                setOnClickListener {
                    if (isHere) {
                        ctx.startActivity(
                            Intent(ctx, GmScenarioActivity::class.java)
                                .putExtra(GmScenarioActivity.EXTRA_RESIDENT_JSON, res.toJson().toString())
                                .putExtra(GmScenarioActivity.EXTRA_BUILDING_ID, building.id)
                                .putExtra(GmScenarioActivity.EXTRA_BUILDING_NAME, building.name)
                        )
                    } else {
                        Toast.makeText(ctx, "現地に到着して施設に入ると住民と会話できます", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val rSprite = PixelArtIconRenderer.resolveForSpeaker(res.name, "${res.jobTitle} ${res.ageLabel}", res.race, res.gender)
            val rDemo = "${res.jobTitle} · ${res.race} · ${res.gender} · ${res.ageLabel}"
            resRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    ctx, rSprite, sizeDp = 46, bgHex = "#090E1A", borderHex = "#475569"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 10)
                    setOnClickListener {
                        PixelArtIconRenderer.showPortraitPreviewDialog(ctx, rSprite, res.name, rDemo)
                    }
                }
            )

            val rCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            rCol.addView(TextView(ctx).apply {
                text = res.name
                textSize = 13.0f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            rCol.addView(TextView(ctx).apply {
                text = "🛠 ${res.jobTitle}（${res.race}・${res.ageLabel}）"
                textSize = 10.5f
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor("#93C5FD"))
            })
            resRow.addView(rCol)

            resRow.addView(TextView(ctx).apply {
                text = if (isHere) "話す ›" else "🔒"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (isHere) "#7DD3FC" else "#64748B"))
                setPadding(dp(ctx, 8), 0, dp(ctx, 2), 0)
            })
            wrapper.addView(resRow)
        }

        if (!isHere) {
            wrapper.addView(makeSpecialServiceButton(ctx, "🚂 移動タブを開いてこの街へ向かう", "#0284C7") {
                onSwitchToTravel()
            })
        }

        return wrapper
    }

    private fun buildIconBadge(ctx: Context, emoji: String, bgHex: String, strokeHex: String): TextView {
        val sz = dp(ctx, 42)
        return TextView(ctx).apply {
            text = emoji
            textSize = 18f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 12f)
                setColor(Color.parseColor(bgHex))
                setStroke(dp(ctx, 1), Color.parseColor(strokeHex))
            }
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginEnd = dp(ctx, 10)
            }
        }
    }

    private fun buildModernFacilityCard(
        ctx: Context,
        region: WorldRegion,
        fac: WorldFacility,
        isHere: Boolean,
        party: List<CharacterSheet>,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit
    ): View {
        val (icon, typeLabel, badgeBg, badgeFg, btnHex) = when (fac.facilityType) {
            "shop" -> listOf("🛒", "店舗・地域特産", "#064E3B", "#6EE7B7", "#10B981")
            "inn" -> listOf("🛏", "宿屋・酒場", "#1E3A8A", "#93C5FD", "#2563EB")
            "guild" -> listOf("⚔", "冒険者ギルド", "#78350F", "#FDE68A", "#D97706")
            "temple" -> listOf("⛪", "神殿・聖堂", "#164E63", "#A5F3FC", "#0284C7")
            "forge", "abyss_forge" -> listOf(
                "🔨",
                if (fac.facilityType == "abyss_forge") "アビス強化工房" else "鍛冶・武具工房",
                "#7C2D12",
                "#FDBA74",
                "#EA580C"
            )
            "arena" -> listOf("🏟", "闘技場", "#7F1D1D", "#FECACA", "#E11D48")
            else -> listOf("🏛", fac.facilityType, "#1E293B", "#CBD5E1", "#3B82F6")
        }

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(buildIconBadge(ctx, icon, badgeBg, btnHex))

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pillRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pillRow.addView(makePillBadge(ctx, typeLabel, badgeBg, badgeFg))
        if (fac.facilityType == "shop") {
            val buyPct = (fac.priceRate * 100).roundToInt()
            val sellPct = (fac.sellRate * 100).roundToInt()
            pillRow.addView(makePillBadge(ctx, "販売${buyPct}% / 買取${sellPct}%", "#1E293B", "#E2E8F0"))
            pillRow.addView(makePillBadge(ctx, "上限:${fac.maxRank}", "#1E293B", "#FDE68A", marginEndDp = 0))
        }
        titleCol.addView(pillRow)

        titleCol.addView(TextView(ctx).apply {
            text = fac.name
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 2), 0, 0)
        })
        headRow.addView(titleCol)
        card.addView(headRow)

        if (fac.facilityType == "shop" && (fac.specialItemIds.isNotEmpty() || fac.supportsBargainAbyss)) {
            val specRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(ctx, 6), 0, 0)
            }
            if (fac.specialItemIds.isNotEmpty()) {
                specRow.addView(makePillBadge(ctx, "🌟 地域特産・限定品 ${fac.specialItemIds.size}種", "#422006", "#FDE047"))
            }
            if (fac.supportsBargainAbyss) {
                specRow.addView(makePillBadge(ctx, "🕳 掘り出し物(低確率)", "#3B0764", "#E9D5FF", marginEndDp = 0))
            }
            card.addView(specRow)
        }

        if (fac.description.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = fac.description
                textSize = 11.2f
                setLineSpacing(dpF(ctx, 2f), 1f)
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 8))
            })
        }

        val actionLabel = when (fac.facilityType) {
            "shop" -> if (isHere) "🛒 ショップへ入る（売買・特産品）" else "🛒 店頭ラインナップを見る"
            "inn" -> "🛏 宿泊・名物料理・噂の聞き込み"
            "guild" -> "⚔ 依頼ボード・かけら奉納・昇格"
            "temple" -> "⛪ 神殿参拝・勢力圏・ほこら建立"
            "forge", "abyss_forge" -> "🔨 武具鍛冶・アビス強化を開く"
            "arena" -> "🏟 闘技場ランク戦に挑む"
            else -> "施設を利用する"
        }

        card.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = actionLabel
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor(btnHex))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                handleFacilityClick(ctx, region, fac, isHere, party, onRefresh, onSwitchToTravel)
            }
        })
        return card
    }

    private fun handleFacilityClick(
        ctx: Context,
        region: WorldRegion,
        fac: WorldFacility,
        isHere: Boolean,
        party: List<CharacterSheet>,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit
    ) {
        if (!isHere) {
            WorldTravelUiHelper.showRemoteRegionTravelPromptBottomSheet(
                ctx = ctx,
                targetRegion = region,
                targetActionLabel = fac.name,
                onOpenTravelPlan = { onSwitchToTravel() },
                onGmInstantJumpAndOpen = {
                    if (checkViscuneRiverExitLock(ctx, RaxiaWorldRepository.getCurrentPartyRegionId(ctx), region, allowGmForceOverride = true) {
                            RaxiaWorldRepository.setPartyRegion(ctx, region.id)
                            onRefresh()
                            openLocalFacilityDialog(ctx, region, fac, onRefresh)
                        }
                    ) return@showRemoteRegionTravelPromptBottomSheet
                    RaxiaWorldRepository.setPartyRegion(ctx, region.id)
                    onRefresh()
                    openLocalFacilityDialog(ctx, region, fac, onRefresh)
                }
            )
            return
        }
        openLocalFacilityDialog(ctx, region, fac, onRefresh)
    }

    private fun openLocalFacilityDialog(
        ctx: Context,
        region: WorldRegion,
        fac: WorldFacility,
        onRefresh: () -> Unit
    ) {
        when (fac.facilityType) {
            "shop" -> {
                val partyFirst = CharacterRepository.loadPartyMembers(ctx).firstOrNull()?.id
                    ?: CharacterRepository.loadAll(ctx).firstOrNull()?.id.orEmpty()
                ctx.startActivity(
                    Intent(ctx, ShopActivity::class.java)
                        .putExtra(ShopActivity.EXTRA_CHAR_ID, partyFirst)
                        .putExtra(ShopActivity.EXTRA_REGION_ID, region.id)
                        .putExtra(ShopActivity.EXTRA_FACILITY_ID, fac.id)
                )
            }
            "inn" -> WorldFacilityDialogs.showInnDialog(ctx, region, fac) { onRefresh() }
            "guild" -> WorldFacilityDialogs.showGuildDialog(ctx, region, fac) { onRefresh() }
            "temple" -> WorldFacilityDialogs.showTempleDialog(ctx, region, fac) { onRefresh() }
            "forge", "abyss_forge" -> WorldFacilityDialogs.showForgeAndAbyssWorkshopDialog(
                ctx, region, fac, abyssFocusOnly = fac.facilityType == "abyss_forge"
            ) { onRefresh() }
            "arena" -> WorldFacilityDialogs.showArenaDialog(ctx, region, fac)
        }
    }

    private fun renderRegionalStoryAndSpecialServicesCard(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        region: WorldRegion,
        isHere: Boolean,
        party: List<CharacterSheet>,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit
    ) {
        val regionalScenarios = ScenarioSaveRepository.listScenariosForRegion(db, region.id)
        val isKingsfall = region.id == "dorden_kingsfall"
        val isCyrekode = region.id == "ursila_cyrekode"
        val isYushiz = region.id == "bullight_yushiz"
        val isGriffonRoad = region.id in GriffonRoadCampaignEngine.AURELM_REGIONS
        if (regionalScenarios.isEmpty() && !isKingsfall && !isCyrekode && !isYushiz && !isGriffonRoad) return

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_quest_banner)
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }
        card.addView(TextView(ctx).apply {
            text = "✦ TOWN EVENTS & SPECIAL FACILITIES"
            textSize = 9.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#93C5FD"))
        })
        card.addView(TextView(ctx).apply {
            text = "${region.name.substringBefore("（")} の物語・固有施設"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 2), 0, dp(ctx, 6))
        })

        fun statusBadge(id: String): String {
            if (!ScenarioSaveRepository.hasSavedProgress(ctx, id)) return "未開始"
            return if (ScenarioSaveRepository.loadState(ctx, id).isCompleted) "🏆完結" else "▶進行中"
        }

        if (isHere) {
            regionalScenarios.forEach { entry ->
                card.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 40)
                    minimumHeight = dp(ctx, 40)
                    isAllCaps = false
                    text = "🎭 [${statusBadge(entry.scenarioId)}] ${entry.title}（推奨Lv.${entry.recommendedLv}）"
                    textSize = 11.3f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#0F172A"))
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F59E0B"))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(ctx, 5) }
                    setOnClickListener {
                        ctx.startActivity(
                            Intent(ctx, GmScenarioActivity::class.java)
                                .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, entry.scenarioId)
                        )
                    }
                })
            }
            if (isKingsfall) {
                card.addView(makeSpecialServiceButton(ctx, "🚃 環城線＆首都東西線・乗車／1日パス購入", "#059669") {
                    WorldFacilityDialogs.showKingsfallTransitDialog(ctx) { onRefresh() }
                })
            }
            if (isCyrekode) {
                card.addView(makeSpecialServiceButton(ctx, "🪽 空遊ギルド：飛行騎獣レンタル／契約", "#059669") {
                    CyrekodeScenarioEngine.showFlyingMountRentalDialog(ctx) { _, _ -> onRefresh() }
                })
            }
            if (isYushiz) {
                card.addView(makeSpecialServiceButton(ctx, "🧪 『七色のマナ』ボトルドール工房＆特別魔法学", "#7C3AED") {
                    val leader = party.firstOrNull() ?: CharacterRepository.loadAll(ctx).firstOrNull()
                    if (leader != null) {
                        MartialSchoolCatalog.showMaAndOpbAdvancedRulesDialog(ctx, leader) { onRefresh() }
                    }
                })
            }
            if (isGriffonRoad) {
                card.addView(makeSpecialServiceButton(ctx, "🦅 プラトーン編成 ＆ ユシフの黄金呪刻鍛冶屋", "#D97706") {
                    val st = ScenarioSaveRepository.loadState(ctx, GriffonRoadCampaignEngine.SCENARIO_ID)
                    StyledChoiceDialog.show(
                        ctx = ctx,
                        icon = "🦅",
                        title = "黄金のキャラバン＆黄金呪刻メニュー",
                        items = arrayOf(
                            "🦅 プラトーン編成・人材雇用・専用装備（全36種）・修復メニュー",
                            "✨ 黄金呪刻鍛冶工房（新規呪刻・〈紅金〉強化・呪刻点修理）",
                            "📘 バトルギミック全25種図鑑"
                        )
                    ) { pick ->
                        when (pick) {
                            0 -> GriffonRoadCampaignEngine.showPlatoonManagerDialog(ctx, GriffonRoadCampaignEngine.currentEpisode(st).coerceAtLeast(1)) { onRefresh() }
                            1 -> GriffonRoadCampaignEngine.showGoldEnchantmentForgeDialog(ctx) { onRefresh() }
                            else -> GriffonRoadCampaignEngine.showBattleGimmickCodexDialog(ctx)
                        }
                    }
                })
            }
        } else {
            val names = regionalScenarios.joinToString("\n") { "・[${statusBadge(it.scenarioId)}] 『${it.title}』(推奨Lv.${it.recommendedLv})" }
            card.addView(TextView(ctx).apply {
                text = "現地に到着すると以下の物語に挑戦できます：\n$names"
                textSize = 11f
                setTextColor(Color.parseColor("#DBEAFE"))
                setPadding(0, 0, 0, dp(ctx, 7))
            })
            card.addView(makeSpecialServiceButton(ctx, "🚂 移動タブでこの街へ向かう", "#0284C7") {
                onSwitchToTravel()
            })
        }
        container.addView(card)
    }

    private fun makeSpecialServiceButton(ctx: Context, label: String, bgHex: String, onClick: () -> Unit): Button {
        return Button(ctx).apply {
            minHeight = dp(ctx, 40)
            minimumHeight = dp(ctx, 40)
            isAllCaps = false
            text = label
            textSize = 11.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor(bgHex))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 4) }
            setOnClickListener { onClick() }
        }
    }

    // =========================================================================
    // SUB-TAB 1: 🚂 タウン内「移動」タブ（WorldTravelUiHelper 統合モダンナビゲーター）
    // =========================================================================
    private fun renderTravelSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        targetRegion: WorldRegion,
        currentPartyRegion: WorldRegion,
        allRegions: List<WorldRegion>,
        macroRegions: List<WorldMacroRegion>,
        allRoutes: List<WorldRoute>,
        state: State,
        @Suppress("UNUSED_PARAMETER") showDestinationPicker: Boolean,
        onRefresh: () -> Unit,
        onFocusRegionInBrowser: ((String) -> Unit)? = null
    ) {
        WorldTravelUiHelper.renderModernTravelSection(
            ctx = ctx,
            db = db,
            container = container,
            targetRegion = targetRegion,
            currentPartyRegion = currentPartyRegion,
            allRegions = allRegions,
            macroRegions = macroRegions,
            allRoutes = allRoutes,
            state = state,
            onRefresh = onRefresh,
            onOpenOrFocusMap = onFocusRegionInBrowser
        )
    }

    fun checkViscuneRiverExitLock(
        ctx: Context,
        currentPartyRegionId: String,
        destRegion: WorldRegion,
        allowGmForceOverride: Boolean = false,
        onGmForced: (() -> Unit)? = null
    ): Boolean = WorldTravelUiHelper.checkViscuneRiverExitLock(
        ctx = ctx,
        currentPartyRegionId = currentPartyRegionId,
        destRegion = destRegion,
        allowGmForceOverride = allowGmForceOverride,
        onGmForced = onGmForced
    )

    // =========================================================================
    // SUB-TAB 2: 👤 NPCとの会話・人脈コネクション（現代的キャラクター対話カード）
    // =========================================================================
    private fun renderNpcsSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        region: WorldRegion,
        currentPartyRegion: WorldRegion,
        allRegions: List<WorldRegion>,
        state: State,
        onRefresh: () -> Unit,
        onSwitchToTravelForRegion: (WorldRegion) -> Unit
    ) {
        // ルール案内バナー：直接会話ではなく、該当建物へ足を運んで会話する方式
        container.addView(TextView(ctx).apply {
            text = "📖 人物・居場所名鑑：各人物との会話は、その街の該当する施設・建物に入った時のみ行えます（下のボタンから滞在建物へ移動できます）。"
            textSize = 10.8f
            setLineSpacing(dpF(ctx, 1.5f), 1f)
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_rpg_speech_bubble)
            setPadding(dp(ctx, 11), dp(ctx, 8), dp(ctx, 11), dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 9) }
        })

        val scopeRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 9) }
        }
        val scopeLabels = listOf("📍 この街の名鑑", "🗺 地方全域", "🌍 全有名人")
        scopeLabels.forEachIndexed { idx, lbl ->
            val sel = state.npcScopeMode == idx
            scopeRow.addView(TextView(ctx).apply {
                text = lbl
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_rpg_resource_pill)
                setPadding(dp(ctx, 8), dp(ctx, 7), dp(ctx, 8), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 2) marginEnd = dp(ctx, 5)
                }
                setOnClickListener {
                    state.npcScopeMode = idx
                    onRefresh()
                }
            })
        }
        container.addView(scopeRow)

        val allScopedNpcs: List<WorldNpc> = when (state.npcScopeMode) {
            0 -> db.loadWorldNpcs(regionId = region.id)
            1 -> db.loadWorldNpcs(macroRegionId = region.macroRegionId)
            else -> db.loadWorldNpcs()
        }
        val regionMap = allRegions.associateBy { it.id }
        val party = CharacterRepository.loadPartyMembers(ctx)
        val layoutCache = mutableMapOf<String, TownMapAndBuildingEngine.TownLayoutSpec>()

        val evaluatedAll = allScopedNpcs.map { n ->
            n to NpcConversationEngine.evaluateAccess(ctx, db, n, party, allScopedNpcs)
        }
        val cntConversable = evaluatedAll.count { it.second.status.isConversable }
        val cntRestricted = evaluatedAll.count {
            it.second.status in setOf(
                NpcConversationEngine.NpcAccessStatus.BLOCKED_ROYAL_AUDIENCE,
                NpcConversationEngine.NpcAccessStatus.BLOCKED_RECLUSIVE_RACE,
                NpcConversationEngine.NpcAccessStatus.BLOCKED_VIP_WEALTH,
                NpcConversationEngine.NpcAccessStatus.BLOCKED_UNDERWORLD_TIME
            )
        }
        val cntHostileOrSpecial = evaluatedAll.count {
            it.second.status in setOf(
                NpcConversationEngine.NpcAccessStatus.BLOCKED_HOSTILE_FACTION,
                NpcConversationEngine.NpcAccessStatus.BLOCKED_SPECIAL_STATE
            )
        }

        if (evaluatedAll.isNotEmpty()) {
            val filterRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 9) }
            }
            val filterSpecs = listOf(
                "すべて(${evaluatedAll.size})",
                "🟢面会可($cntConversable)",
                "🔒要資格($cntRestricted)",
                "🚫敵対/特殊($cntHostileOrSpecial)"
            )
            filterSpecs.forEachIndexed { fIdx, fLabel ->
                val fSel = state.npcAccessFilter == fIdx
                filterRow.addView(TextView(ctx).apply {
                    text = fLabel
                    textSize = 10.3f
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    setTypeface(null, if (fSel) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(Color.parseColor(if (fSel) "#FFFFFF" else "#94A3B8"))
                    setBackgroundResource(if (fSel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                    setPadding(dp(ctx, 4), dp(ctx, 6), dp(ctx, 4), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (fIdx < filterSpecs.lastIndex) marginEnd = dp(ctx, 4)
                    }
                    setOnClickListener {
                        state.npcAccessFilter = fIdx
                        onRefresh()
                    }
                })
            }
            container.addView(filterRow)
        }

        val filteredPairs = when (state.npcAccessFilter) {
            1 -> evaluatedAll.filter { it.second.status.isConversable }
            2 -> evaluatedAll.filter {
                it.second.status in setOf(
                    NpcConversationEngine.NpcAccessStatus.BLOCKED_ROYAL_AUDIENCE,
                    NpcConversationEngine.NpcAccessStatus.BLOCKED_RECLUSIVE_RACE,
                    NpcConversationEngine.NpcAccessStatus.BLOCKED_VIP_WEALTH,
                    NpcConversationEngine.NpcAccessStatus.BLOCKED_UNDERWORLD_TIME
                )
            }
            3 -> evaluatedAll.filter {
                it.second.status in setOf(
                    NpcConversationEngine.NpcAccessStatus.BLOCKED_HOSTILE_FACTION,
                    NpcConversationEngine.NpcAccessStatus.BLOCKED_SPECIAL_STATE
                )
            }
            else -> evaluatedAll
        }

        if (allScopedNpcs.isEmpty() || filteredPairs.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = if (allScopedNpcs.isEmpty()) {
                    "この街固有の登録重要NPCはいません（各施設内の住民とは『🏛 施設』タブから施設に入ると会話できます）。"
                } else {
                    "選択中のフィルタに該当する人物はいません。"
                }
                textSize = 11.3f
                setTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            })
            return
        }

        for ((npc, accessEval) in filteredPairs) {
            val npcReg = regionMap[npc.regionId]
            val locName = npcReg?.name?.substringBefore("（") ?: npc.regionId
            val isAtNpcRegion = currentPartyRegion.id == npc.regionId
            val npcTownLayout = if (npcReg != null) {
                layoutCache.getOrPut(npcReg.id) { TownMapAndBuildingEngine.buildTownLayout(db, npcReg) }
            } else null
            val assignedBld = npcTownLayout?.buildings?.firstOrNull { b -> b.importantNpcs.any { it.id == npc.id } }

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
            }

            val headRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val spriteId = PixelArtIconRenderer.resolveForWorldNpc(npc)
            val demo = listOf(npc.roleTitle, npc.race, npc.gender, npc.age).filter { it.isNotBlank() }.joinToString(" · ")
            headRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    ctx, spriteId, sizeDp = 56, bgHex = "#090E1A",
                    borderHex = if (npc.alignment == "hostile") "#FB7185" else "#38BDF8"
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 10)
                    setOnClickListener {
                        PixelArtIconRenderer.showPortraitPreviewDialog(ctx, spriteId, npc.fullDisplayName, demo)
                    }
                }
            )

            val titleCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val badgeRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            badgeRow.addView(makePillBadge(ctx, accessEval.badgeLabel, accessEval.status.badgeBgHex, accessEval.status.badgeFgHex))
            badgeRow.addView(makePillBadge(ctx, "📍$locName", "#1E293B", "#CBD5E1", marginEndDp = 0))
            titleCol.addView(badgeRow)

            titleCol.addView(TextView(ctx).apply {
                text = npc.fullDisplayName
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(ctx, 2), 0, dp(ctx, 1))
            })
            if (demo.isNotBlank()) {
                titleCol.addView(TextView(ctx).apply {
                    text = demo
                    textSize = 10.6f
                    setTextColor(Color.parseColor("#7DD3FC"))
                })
            }
            headRow.addView(titleCol)
            card.addView(headRow)

            // 居場所・所属建物バッジ（どこへ行けば会えるかを明示）
            val bldLabel = if (assignedBld != null) {
                "🏛 居場所: 『${assignedBld.name}』（${assignedBld.districtName}）"
            } else {
                "🏛 居場所: $locName の現地施設"
            }
            card.addView(TextView(ctx).apply {
                text = bldLabel
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 2))
            })

            val bubbleText = buildString {
                append(npc.description)
                if (npc.specialtyBenefit.isNotBlank()) {
                    append("\n★ 人脈恩恵: ").append(npc.specialtyBenefit)
                }
            }
            if (bubbleText.isNotBlank()) {
                card.addView(TextView(ctx).apply {
                    text = bubbleText
                    textSize = 10.9f
                    setLineSpacing(dpF(ctx, 1.8f), 1f)
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setBackgroundResource(R.drawable.bg_rpg_speech_bubble)
                    setPadding(dp(ctx, 9), dp(ctx, 7), dp(ctx, 9), dp(ctx, 7))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 4) }
                })
            }

            // 既存コネクション表示
            if (npc.isConnectable) {
                val holders = party.mapNotNull { pc ->
                    pc.honorItems.firstOrNull { it.name.startsWith("コネクション：${npc.name}") }
                        ?.let { "${pc.characterName}[${it.name.substringAfter("（").substringBefore("）")}]" }
                }
                if (holders.isNotEmpty()) {
                    card.addView(TextView(ctx).apply {
                        text = "✅ 結んでいる人脈: ${holders.joinToString("、")}"
                        textSize = 10.6f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#4ADE80"))
                        setPadding(0, dp(ctx, 5), 0, 0)
                    })
                }
            }

            // 名鑑タブからは直接会話を起動せず、必ず「その建物へ移動して入館する」導線に統一！
            val navTitle = if (isAtNpcRegion && assignedBld != null) {
                "🚪 『${assignedBld.shortMapLabel}』へ移動して訪ねる"
            } else {
                "🧭 $locName へ向かう（居場所: ${assignedBld?.shortMapLabel ?: "現地建物"}）"
            }
            val navSub = if (isAtNpcRegion && assignedBld != null) {
                "街マップの該当建物へ入館します（会話は建物内でのみ行えます）"
            } else {
                "まずは『$locName』へ旅をして該当建物に入館してください"
            }
            card.addView(
                StyledChoiceDialog.makeActionCardButton(
                    context = ctx,
                    title = navTitle,
                    subtitle = navSub,
                    bgHex = if (isAtNpcRegion) "#0369A1" else "#1E293B",
                    pressedHex = if (isAtNpcRegion) "#075985" else "#0F172A",
                    borderHex = if (isAtNpcRegion) "#38BDF8" else "#64748B",
                    minHeightDp = 42
                ) {
                    if (isAtNpcRegion && assignedBld != null) {
                        state.enteredBuildingRegionId = npc.regionId
                        state.enteredBuildingId = assignedBld.id
                        state.isInsideBuilding = true
                        state.subTabIndex = SUBTAB_FACILITIES
                        onRefresh()
                    } else if (npcReg != null) {
                        onSwitchToTravelForRegion(npcReg)
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 7) }
                }
            )

            container.addView(card)
        }
    }

    /**
     * 現在地の建物内からのみ呼び出されるNPC会話・関連シナリオ起動ハンドラ
     */
    private fun launchNpcConversationInBuilding(
        ctx: Context,
        npc: WorldNpc,
        building: TownMapAndBuildingEngine.TownBuilding,
        scenarioTriggerId: String,
        altScenarioId: String,
        viceFocusTarget: String
    ) {
        if (scenarioTriggerId.isBlank()) {
            ctx.startActivity(
                Intent(ctx, GmScenarioActivity::class.java)
                    .putExtra(GmScenarioActivity.EXTRA_FREE_TALK_NPC_ID, npc.id)
                    .putExtra(GmScenarioActivity.EXTRA_BUILDING_ID, building.id)
                    .putExtra(GmScenarioActivity.EXTRA_BUILDING_NAME, building.name)
            )
            return
        }

        val db = Sw25Database.getInstance(ctx)
        val party = CharacterRepository.loadPartyMembers(ctx)
        val eval = NpcConversationEngine.evaluateAccess(ctx, db, npc, party)
        val s1Title = NpcConversationEngine.resolveScenarioTitle(scenarioTriggerId)
        val s1Done = ScenarioSaveRepository.hasSavedProgress(ctx, scenarioTriggerId) &&
            ScenarioSaveRepository.loadState(ctx, scenarioTriggerId).isCompleted

        val items = mutableListOf<Pair<String, () -> Unit>>()
        items.add(
            "${eval.actionButtonTitle}（${eval.badgeLabel}）" to {
                ctx.startActivity(
                    Intent(ctx, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_FREE_TALK_NPC_ID, npc.id)
                        .putExtra(GmScenarioActivity.EXTRA_BUILDING_ID, building.id)
                        .putExtra(GmScenarioActivity.EXTRA_BUILDING_NAME, building.name)
                )
            }
        )
        items.add(
            "⚔ シナリオ『$s1Title』を進める" + (if (s1Done) "［クリア済］" else "") to {
                ctx.startActivity(
                    Intent(ctx, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, scenarioTriggerId)
                        .putExtra(GmScenarioActivity.EXTRA_FOCUS_NPC_TARGET, viceFocusTarget)
                        .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, npc.fullDisplayName)
                )
            }
        )
        if (altScenarioId.isNotBlank()) {
            val s2Title = NpcConversationEngine.resolveScenarioTitle(altScenarioId)
            val s2Done = ScenarioSaveRepository.hasSavedProgress(ctx, altScenarioId) &&
                ScenarioSaveRepository.loadState(ctx, altScenarioId).isCompleted
            items.add(
                "⚔ シナリオ『$s2Title』を進める" + (if (s2Done) "［クリア済］" else "") to {
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, altScenarioId)
                            .putExtra(GmScenarioActivity.EXTRA_FOCUS_NPC_TARGET, viceFocusTarget)
                            .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, npc.fullDisplayName)
                    )
                }
            )
        }

        StyledChoiceDialog.Builder(ctx)
            .setTitle("🏛 ${building.shortMapLabel} ｜ ${npc.fullDisplayName}")
            .setItems(items.map { it.first }.toTypedArray()) { _, which ->
                items.getOrNull(which)?.second?.invoke()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    /**
     * WorldMapActivity のレガシー呼び出し箇所からも直接会話はせず、該当建物への誘導を行う
     */
    fun launchNpcConversation(
        ctx: Context,
        npc: WorldNpc,
        scenarioTriggerId: String,
        altScenarioId: String,
        viceFocusTarget: String
    ) {
        val db = Sw25Database.getInstance(ctx)
        val reg = db.loadWorldRegions().firstOrNull { it.id == npc.regionId }
        val bld = if (reg != null) TownMapAndBuildingEngine.findBuildingForNpc(db, reg, npc) else null
        Toast.makeText(
            ctx,
            "会話を行うには『${reg?.name?.substringBefore("（") ?: npc.regionId}』の建物『${bld?.name ?: "該当施設"}』へ入館してください",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun promptAcquireNpcConnection(
        ctx: Context,
        npc: WorldNpc,
        tierLabel: String,
        honorCost: Int,
        onRefresh: () -> Unit
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx)
        if (party.isEmpty()) {
            Toast.makeText(ctx, "出撃パーティに冒険者が編成されていません", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = party.map { pc ->
            "${pc.characterName}（残名誉点: ${pc.remainingHonorPoints()}点 / 総名誉:${pc.honor}点）"
        }.toTypedArray()
        StyledChoiceDialog.Builder(ctx)
            .setTitle("🤝 ${npc.name}［$tierLabel: ${honorCost}点］を取得するPC")
            .setItems(labels) { _, idx ->
                val (ok, msg) = RaxiaWorldRepository.acquireNpcConnection(ctx, party[idx], npc, tierLabel, honorCost)
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                if (ok) onRefresh()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // SUB-TAB 3: 🕳 奈落の魔域（シャロウアビス）＆ アビス強化工房
    // =========================================================================
    private fun renderAbyssSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        region: WorldRegion,
        currentPartyRegion: WorldRegion,
        allRegions: List<WorldRegion>,
        onRefresh: () -> Unit,
        onFocusRegionInBrowser: ((String) -> Unit)?
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx)
        val abyssShards = RaxiaWorldRepository.countPartyItem(party, "gear_dx_abyss_shard", "アビスシャード")
        val disc1 = RaxiaWorldRepository.countPartyItem(party, "gear_dx_blood_disc", "悪魔の血盤")
        val disc2 = RaxiaWorldRepository.countPartyItem(party, "gear_adventuring_gear_demons_blood_scryer", "悪魔の血晶盤")
        val disc3 = RaxiaWorldRepository.countPartyItem(party, "gear_dx_archdemon_blood_crystal_disc", "大悪魔の血晶盤")

        val resCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 9) }
        }
        val mRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        mRow.addView(makeMetricCell(ctx, "💎 アビスシャード", "${abyssShards}個", "#E879F9"))
        mRow.addView(makeMetricCell(ctx, "🩸 血盤(≦8/≦13/≦25)", "$disc1 / $disc2 / $disc3", "#FCA5A5", marginEndDp = 0))
        resCard.addView(mRow)

        if (currentPartyRegion.id == "ursila_suhbar") {
            resCard.addView(TextView(ctx).apply {
                text = "⛓ スフバール聖鉄鎖公国滞在ボーナス：アビスカース2択軽減が適用されます！"
                textSize = 10.8f
                setTextColor(Color.parseColor("#A5F3FC"))
                setPadding(0, dp(ctx, 6), 0, 0)
            })
        }

        resCard.addView(Button(ctx).apply {
            minHeight = dp(ctx, 40)
            minimumHeight = dp(ctx, 40)
            isAllCaps = false
            text = "🕳 武具のアビス強化を行う（1回目シャード×3 / 2回目×6）"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#9333EA"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
            setOnClickListener {
                val localForge = db.loadWorldFacilities(currentPartyRegion.id)
                    .firstOrNull { it.facilityType in setOf("abyss_forge", "forge") }
                WorldFacilityDialogs.showForgeAndAbyssWorkshopDialog(ctx, currentPartyRegion, localForge, abyssFocusOnly = true) {
                    onRefresh()
                }
            }
        })
        container.addView(resCard)

        val abyss = RaxiaWorldRepository.getOrSpawnShallowAbyssForRegion(ctx, region)
        val abCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 13), dp(ctx, 12), dp(ctx, 13), dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 9) }
        }
        val abPills = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        abPills.addView(makePillBadge(ctx, abyss.displayThreatLabel(), "#3B0764", "#F0ABFC"))
        abPills.addView(makePillBadge(ctx, "予想シャード 約${abyss.estimatedAbyssShards(party.size)}個", "#1E293B", "#E2E8F0", marginEndDp = 0))
        abCard.addView(abPills)

        abCard.addView(TextView(ctx).apply {
            text = "🟣 ${abyss.title}"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 5), 0, dp(ctx, 4))
        })

        val stageDesc = when (abyss.stage) {
            0 -> "【未進入】外縁の空間歪曲を観測中。血盤で脅威度を判別するか、内部へ突入できます。"
            1 -> "【最奥・〈奈落の核〉到達】核を守護する「${abyss.guardianMonsterName}」（×${abyss.guardianCount}）が立ち塞がっています！"
            2 -> "【守護魔神撃破】露出した〈奈落の核〉を破壊してアビスシャードを回収できます！"
            else -> "【消滅済】〈奈落の核〉は破壊されました。"
        }
        val envLine = if (abyss.stage >= 1 || abyss.isAppraised) "\n魔域環境: ${abyss.warpEnvironment}" else ""
        abCard.addView(TextView(ctx).apply {
            text = "$stageDesc$envLine"
            textSize = 11.3f
            setLineSpacing(dpF(ctx, 2f), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, dp(ctx, 8))
        })

        if (!abyss.isAppraised && abyss.stage < 2) {
            abCard.addView(Button(ctx).apply {
                minHeight = dp(ctx, 40)
                minimumHeight = dp(ctx, 40)
                isAllCaps = false
                text = "🩸 血盤／血晶盤で脅威度を判別する"
                textSize = 11.2f
                setTextColor(Color.parseColor("#FDE68A"))
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_input))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 6) }
                setOnClickListener {
                    showBloodDiscDialog(ctx, abyss, disc1, disc2, disc3, onRefresh)
                }
            })
        }

        when (abyss.stage) {
            0 -> {
                abCard.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 42)
                    minimumHeight = dp(ctx, 42)
                    isAllCaps = false
                    text = "🚪 魔域内部へ突入する（外縁突破判定）"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    setOnClickListener {
                        if (region.id != currentPartyRegion.id) {
                            Toast.makeText(ctx, "先にこの地域（${region.name}）へ移動してから突入してください", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        val best = party.maxByOrNull { maxOf(it.skillLevel("lvSco"), it.skillLevel("lvRan"), it.skillLevel("lvSag")) + it.intB() }
                        val bonus = if (best != null) maxOf(best.skillLevel("lvSco"), best.skillLevel("lvRan"), best.skillLevel("lvSag")) + best.intB() else 4
                        val roll = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                        val dc = (abyss.threatLevel + 6).coerceIn(9, 22)
                        RaxiaWorldRepository.advanceWorldHours(ctx, 2)
                        val map = RaxiaWorldRepository.loadActiveShallowAbysses(ctx)
                        map[region.id] = abyss.copy(stage = 1)
                        RaxiaWorldRepository.saveActiveShallowAbysses(ctx, map)
                        onRefresh()
                        val msg = if (bonus + roll >= dc) {
                            "探索判定成功（達成値 ${bonus + roll} >= $dc）！最奥の〈奈落の核〉へ到達しました！"
                        } else {
                            "魔域の歪みに翻弄されつつも（達成値 ${bonus + roll} < $dc）、〈奈落の核〉へ到達しました！"
                        }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }
                })
            }
            1 -> {
                abCard.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 42)
                    minimumHeight = dp(ctx, 42)
                    isAllCaps = false
                    text = "⚔ 守護魔神「${abyss.guardianMonsterName}」と決戦！"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E11D48"))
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
                        ctx.startActivity(
                            Intent(ctx, CombatActivity::class.java)
                                .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                        )
                    }
                })
                abCard.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 38)
                    minimumHeight = dp(ctx, 38)
                    isAllCaps = false
                    text = "⚡ テーブル卓用：勝利済として〈奈落の核〉露出へ進める"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#4ADE80"))
                    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_input))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 5) }
                    setOnClickListener {
                        val map = RaxiaWorldRepository.loadActiveShallowAbysses(ctx)
                        map[region.id] = abyss.copy(stage = 2, isAppraised = true)
                        RaxiaWorldRepository.saveActiveShallowAbysses(ctx, map)
                        onRefresh()
                    }
                })
            }
            2 -> {
                abCard.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 42)
                    minimumHeight = dp(ctx, 42)
                    isAllCaps = false
                    text = "💥 〈奈落の核〉を破壊してアビスシャード回収！"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    setOnClickListener {
                        val resultMsg = RaxiaWorldRepository.destroyAbyssCoreAndClaimShards(ctx, abyss)
                        onRefresh()
                        AlertDialog.Builder(ctx)
                            .setTitle("💥 〈奈落の核〉破壊・魔域消滅！")
                            .setMessage(resultMsg)
                            .setPositiveButton("OK", null)
                            .show()
                    }
                })
            }
        }

        abCard.addView(Button(ctx).apply {
            minHeight = dp(ctx, 38)
            minimumHeight = dp(ctx, 38)
            isAllCaps = false
            text = "🔄 新たな“奈落の魔域”を探索・再発生させる"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_input))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
            setOnClickListener {
                RaxiaWorldRepository.spawnNewShallowAbyss(ctx, region)
                onRefresh()
                Toast.makeText(ctx, "新たな“奈落の魔域”の反応を捕捉しました！", Toast.LENGTH_SHORT).show()
            }
        })
        container.addView(abCard)

        if (onFocusRegionInBrowser != null) {
            val famousAbyssSpots = listOf(
                "kolgana_abyss_wall" to "🧱 “奈落の壁”（コルガナ北限）",
                "kolgana_the_abyss" to "🕳 北方“奈落”（深奥領域）",
                "zamsaska_rusea" to "👑 旧王都ルセア（“魔王”ゼガン領）",
                "bullight_chikatro" to "🔔 “箱庭迷宮”チカトロ",
                "randorl_skull_castle" to "💀 髑髏城（“悪夢王”居城）",
                "ursila_suhbar" to "⛓ スフバール聖鉄鎖公国"
            )
            val jumpCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            }
            jumpCard.addView(TextView(ctx).apply {
                text = "🧭 主要アビス・対魔神拠点へジャンプ"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, dp(ctx, 6))
            })
            for ((spotId, label) in famousAbyssSpots) {
                if (allRegions.any { it.id == spotId }) {
                    jumpCard.addView(Button(ctx).apply {
                        minHeight = dp(ctx, 38)
                        minimumHeight = dp(ctx, 38)
                        isAllCaps = false
                        text = label
                        textSize = 11f
                        setTextColor(Color.parseColor("#E2E8F0"))
                        backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_input))
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(ctx, 4) }
                        setOnClickListener { onFocusRegionInBrowser(spotId) }
                    })
                }
            }
            container.addView(jumpCard)
        }
    }

    private fun showBloodDiscDialog(
        ctx: Context,
        abyss: ShallowAbyssInstance,
        disc1: Int,
        disc2: Int,
        disc3: Int,
        onRefresh: () -> Unit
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
        StyledChoiceDialog.Builder(ctx)
            .setTitle("🩸 使用する血盤を選択（使用時に砕け散ります）")
            .setItems(items) { _, which ->
                val (_, msg) = RaxiaWorldRepository.appraiseAbyssWithBloodDisc(ctx, abyss, ids[which])
                onRefresh()
                AlertDialog.Builder(ctx)
                    .setTitle("🩸 血盤による脅威度判別結果")
                    .setMessage(msg)
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }
}
