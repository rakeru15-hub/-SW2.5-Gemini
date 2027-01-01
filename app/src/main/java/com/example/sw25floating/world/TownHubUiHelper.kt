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

    class State {
        var subTabIndex: Int = 0 // 0:施設, 1:移動, 2:NPC・会話, 3:魔域
        var npcScopeMode: Int = 0 // 0:この街, 1:地方全域, 2:大陸全有名人
        var npcAccessFilter: Int = 0 // 0:全員, 1:いま会話可, 2:要資格/条件, 3:敵対/特殊
        var isLoreExpanded: Boolean = false
        var isTravelLogExpanded: Boolean = false
        var remoteTravelDestId: String = "" // 移動タブ内で遠方目的地を選択した際のターゲットID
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
                mapActionLabel = "🗺 地図",
                onMapAction = { onOpenFullWorldMap(true) },
                onToggleLore = {
                    state.isLoreExpanded = !state.isLoreExpanded
                    onStateChanged()
                }
            )
        )

        // 2. タウン内4サブタブ（🏛 施設 ｜ 🚂 移動 ｜ 👤 NPC・会話 ｜ 🕳 魔域）
        val facilitiesCount = db.loadWorldFacilities(regionId = curRegion.id).size
        val localNpcCount = db.loadWorldNpcs(regionId = curRegion.id).size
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
            "🏛 施設($facilitiesCount)",
            "🚂 移動",
            "👤 NPC($localNpcCount)",
            "🕳 魔域"
        )
        tabSpecs.forEachIndexed { idx, title ->
            val sel = state.subTabIndex == idx
            tabBar.addView(TextView(ctx).apply {
                text = title
                textSize = 11.2f
                gravity = Gravity.CENTER
                isSingleLine = true
                setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                setBackgroundResource(if (sel) R.drawable.bg_tab_active else 0)
                setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    state.subTabIndex = idx
                    onStateChanged()
                }
            })
        }
        container.addView(tabBar)

        // 3. アクティブサブタブの内容を描画
        val bodyBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(bodyBox)

        val targetTravelRegion = state.remoteTravelDestId
            .takeIf { it.isNotBlank() && it != curRegion.id }
            ?.let { tid -> allRegions.firstOrNull { it.id == tid } }
            ?: curRegion

        renderActiveSubTabInto(
            ctx = ctx,
            db = db,
            container = bodyBox,
            viewedRegion = if (state.subTabIndex == 1) targetTravelRegion else curRegion,
            currentPartyRegion = curRegion,
            allRegions = allRegions,
            macroRegions = macroRegions,
            allRoutes = allRoutes,
            state = state,
            showDestinationPickerInTravel = true,
            onRefresh = onStateChanged,
            onSwitchToTravelForRegion = { destReg ->
                state.remoteTravelDestId = destReg.id
                state.subTabIndex = 1
                onStateChanged()
            },
            onFocusRegionInBrowser = null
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
        onFocusRegionInBrowser: ((String) -> Unit)?
    ) {
        when (state.subTabIndex) {
            0 -> renderFacilitiesSection(
                ctx = ctx,
                db = db,
                container = container,
                region = viewedRegion,
                currentPartyRegion = currentPartyRegion,
                macro = macroRegions.firstOrNull { it.id == viewedRegion.macroRegionId },
                onRefresh = onRefresh,
                onSwitchToTravel = { onSwitchToTravelForRegion(viewedRegion) }
            )
            1 -> renderTravelSection(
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
            2 -> renderNpcsSection(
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
            3 -> renderAbyssSection(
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

    // =========================================================================
    // SUB-TAB 0: 🏛 現在地の施設一覧（現代的RPGカードレイアウト）
    // =========================================================================
    private fun renderFacilitiesSection(
        ctx: Context,
        db: Sw25Database,
        container: LinearLayout,
        region: WorldRegion,
        currentPartyRegion: WorldRegion,
        macro: WorldMacroRegion?,
        onRefresh: () -> Unit,
        onSwitchToTravel: () -> Unit
    ) {
        val isHere = region.id == currentPartyRegion.id
        val party = CharacterRepository.loadPartyMembers(ctx)

        // 1. 神聖魔法・勢力圏コンパクトバナー（プリースト同行時のみ）
        val spheres = RaxiaWorldRepository.evaluatePartyDivineSpheres(ctx, region, macro)
        if (spheres.isNotEmpty()) {
            val anyPenalty = spheres.any { it.effectiveExtraMp > 0 }
            val spCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
            }
            spCard.addView(TextView(ctx).apply {
                text = if (anyPenalty) "⛪ 神聖魔法の勢力圏（圏外MP増加あり）" else "⛪ 神聖魔法の勢力圏（全員MP増加なし）"
                textSize = 11.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (anyPenalty) "#FBBF24" else "#4ADE80"))
            })
            spheres.forEach { s ->
                spCard.addView(TextView(ctx).apply {
                    text = "・${s.pcName}［${s.godName}(${s.godRank})］: ${s.explanation}"
                    textSize = 10.8f
                    setTextColor(Color.parseColor(if (s.effectiveExtraMp > 0) "#FDE68A" else "#94A3B8"))
                    setPadding(0, dp(ctx, 2), 0, 0)
                })
            }
            container.addView(spCard)
        }

        // 2. この街で発生する物語・固有都市サービスカード（環城線／空遊ギルド／ボトルドール／プラトーン等）
        renderRegionalStoryAndSpecialServicesCard(ctx, db, container, region, isHere, party, onRefresh, onSwitchToTravel)

        // 3. 街の施設・店舗カード一覧
        val facilities = db.loadWorldFacilities(regionId = region.id)
        container.addView(TextView(ctx).apply {
            text = "🏛 ${region.name.substringBefore("（")} の施設・店舗（${facilities.size}件）"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 6))
        })

        if (facilities.isEmpty()) {
            container.addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
                addView(TextView(ctx).apply {
                    text = "⛺ 常設の都市施設がない未開・魔域エリアです"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                })
                addView(TextView(ctx).apply {
                    text = "『🚂 移動』タブから近隣都市へ移動するか、『🕳 魔域』タブから“奈落の魔域”を探索できます。"
                    textSize = 11.2f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(0, dp(ctx, 4), 0, 0)
                })
            })
        } else {
            for (fac in facilities) {
                container.addView(
                    buildModernFacilityCard(
                        ctx = ctx,
                        region = region,
                        fac = fac,
                        isHere = isHere,
                        party = party,
                        onRefresh = onRefresh,
                        onSwitchToTravel = onSwitchToTravel
                    )
                )
            }
        }

        // 4. 滞在都市からの流派・秘伝道場カード（バトルマスタリー全18流派＋地方流派）
        if (isHere) {
            val dojoCard = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 8) }
            }
            val head = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(buildIconBadge(ctx, "🥋", "#3B0764", "#C084FC"))
            val tCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            tCol.addView(makePillBadge(ctx, "流派道場・秘伝", "#3B0764", "#E9D5FF"))
            tCol.addView(TextView(ctx).apply {
                text = "武芸流派・秘伝師範の稽古場"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(ctx, 2), 0, 0)
            })
            head.addView(tCol)
            dojoCard.addView(head)

            dojoCard.addView(TextView(ctx).apply {
                text = "名誉点を捧げてラクシア各地の流派へ入門し、秘伝や流派装備を習得できます。"
                textSize = 11.2f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 8))
            })
            dojoCard.addView(Button(ctx).apply {
                minHeight = dp(ctx, 40)
                minimumHeight = dp(ctx, 40)
                isAllCaps = false
                text = "🥋 流派入門・秘伝道場を開く"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#7C3AED"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setOnClickListener {
                    val candidates = party.ifEmpty { CharacterRepository.loadAll(ctx) }
                    if (candidates.isEmpty()) {
                        Toast.makeText(ctx, "先に冒険者を作成またはスカウトしてください", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    if (candidates.size == 1) {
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
            })
            container.addView(dojoCard)
        }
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
                specRow.addView(makePillBadge(ctx, "🕳 掘り出し物アビス武具", "#3B0764", "#E9D5FF", marginEndDp = 0))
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
        if (fac.facilityType == "shop") {
            val partyFirst = party.firstOrNull()?.id ?: CharacterRepository.loadAll(ctx).firstOrNull()?.id.orEmpty()
            ctx.startActivity(
                Intent(ctx, ShopActivity::class.java)
                    .putExtra(ShopActivity.EXTRA_CHAR_ID, partyFirst)
                    .putExtra(ShopActivity.EXTRA_REGION_ID, region.id)
                    .putExtra(ShopActivity.EXTRA_FACILITY_ID, fac.id)
            )
            return
        }
        if (!isHere) {
            AlertDialog.Builder(ctx)
                .setTitle("現在地から離れています")
                .setMessage("「${region.name}」の施設を利用するには、移動タブから旅をするか、即時移動して利用してください。")
                .setPositiveButton("🚂 移動タブを開く") { _, _ -> onSwitchToTravel() }
                .setNeutralButton("⚡ 即時移動して利用") { _, _ ->
                    if (checkViscuneRiverExitLock(ctx, RaxiaWorldRepository.getCurrentPartyRegionId(ctx), region, allowGmForceOverride = true) {
                            RaxiaWorldRepository.setPartyRegion(ctx, region.id)
                            onRefresh()
                            openLocalFacilityDialog(ctx, region, fac, onRefresh)
                        }
                    ) return@setNeutralButton
                    RaxiaWorldRepository.setPartyRegion(ctx, region.id)
                    onRefresh()
                    openLocalFacilityDialog(ctx, region, fac, onRefresh)
                }
                .setNegativeButton("キャンセル", null)
                .show()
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
    // SUB-TAB 1: 🚂 タウン内「移動」タブ（現代的ルートチケット＆遠方乗継プランナー）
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
        showDestinationPicker: Boolean,
        onRefresh: () -> Unit
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx)
        val pSize = party.size.coerceAtLeast(1)
        val totalGold = party.sumOf { it.money }
        val splitMode = RaxiaWorldRepository.isSplitFareEnabled(ctx)
        val rationDays = RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1d", "保存食（1日分）") +
            RaxiaWorldRepository.countPartyItem(party, "gear_dx_rations_1w", "保存食（1週間分）") * 7
        val capsules = RaxiaWorldRepository.countPartyItem(party, "gear_dx_nutrition_capsule", "栄養カプセル")

        // 1. 旅装・資金・精算方式モダンカード
        val walletCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }

        val metricsRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        metricsRow.addView(makeMetricCell(ctx, "💰 パーティ資金", "${fmtNum(totalGold)} G", "#FBBF24"))
        metricsRow.addView(makeMetricCell(ctx, "🍖 保存食", "延べ ${rationDays}日分", "#4ADE80"))
        metricsRow.addView(makeMetricCell(ctx, "💊 栄養カプセル", "${capsules}粒", "#38BDF8", marginEndDp = 0))
        walletCard.addView(metricsRow)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        }
        btnRow.addView(Button(ctx).apply {
            minHeight = dp(ctx, 38)
            minimumHeight = dp(ctx, 38)
            isAllCaps = false
            text = if (splitMode) "💳 割り勘精算" else "💳 代表一括払い"
            textSize = 10.5f
            setTextColor(Color.parseColor("#FDE68A"))
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_input))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 5) }
            setOnClickListener {
                RaxiaWorldRepository.setSplitFareEnabled(ctx, !splitMode)
                onRefresh()
            }
        })
        btnRow.addView(Button(ctx).apply {
            minHeight = dp(ctx, 38)
            minimumHeight = dp(ctx, 38)
            isAllCaps = false
            text = "🍖 保存食1週分補充"
            textSize = 10.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                quickBuyPartyRations(ctx, party, onRefresh)
            }
        })
        walletCard.addView(btnRow)

        // ホームのタウン内移動タブでも、地図を開かずに全49拠点への遠方乗継プランを検索・出発可能！
        if (showDestinationPicker) {
            val pickerRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 6) }
            }
            pickerRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 40)
                minimumHeight = dp(ctx, 40)
                isAllCaps = false
                text = if (targetRegion.id == currentPartyRegion.id) {
                    "🌍 遠方の都市・目的地を選ぶ（全${allRegions.size}拠点・乗継検索）"
                } else {
                    "🎯 目的地選択中: ${targetRegion.name.substringBefore("（")}（変更する）"
                }
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    showDestinationRegionPickerDialog(ctx, currentPartyRegion, allRegions, macroRegions) { picked ->
                        state.remoteTravelDestId = if (picked.id == currentPartyRegion.id) "" else picked.id
                        onRefresh()
                    }
                }
            })
            if (targetRegion.id != currentPartyRegion.id) {
                pickerRow.addView(Button(ctx).apply {
                    minHeight = dp(ctx, 40)
                    minimumHeight = dp(ctx, 40)
                    isAllCaps = false
                    text = "× 直通一覧へ"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_input))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(ctx, 5) }
                    setOnClickListener {
                        state.remoteTravelDestId = ""
                        onRefresh()
                    }
                })
            }
            walletCard.addView(pickerRow)
        }
        container.addView(walletCard)

        // 2. 出発ルートチケット一覧
        if (targetRegion.id == currentPartyRegion.id) {
            val regMap = allRegions.associateBy { it.id }
            val outgoing = allRoutes.mapNotNull { rt ->
                when {
                    rt.fromRegionId == currentPartyRegion.id -> regMap[rt.toRegionId]?.let { it to rt }
                    rt.bidirectional && rt.toRegionId == currentPartyRegion.id -> regMap[rt.fromRegionId]?.let { it to rt }
                    else -> null
                }
            }.sortedWith(compareBy({ it.first.macroRegionId != currentPartyRegion.macroRegionId }, { it.second.hours }))

            container.addView(TextView(ctx).apply {
                text = "🚂 「${currentPartyRegion.name.substringBefore("（")}」からの直通出発便（${outgoing.size}路線）"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 6))
            })

            if (outgoing.isEmpty()) {
                container.addView(TextView(ctx).apply {
                    text = "この地点からの一般直通交通網はありません。上の目的地選択から飛空船チャーター等を手配できます。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setBackgroundResource(R.drawable.bg_rpg_tile_card)
                    setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                })
            } else {
                for ((destReg, rt) in outgoing) {
                    container.addView(
                        buildModernRouteTicketCard(ctx, db, currentPartyRegion, destReg, rt, pSize, state, onRefresh)
                    )
                }
            }
        } else {
            container.addView(TextView(ctx).apply {
                text = "🚩 ${currentPartyRegion.name.substringBefore("（")} ➔ ${targetRegion.name.substringBefore("（")}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FBBF24"))
                setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 6))
            })

            val directOptions = RaxiaWorldRepository.findDirectRouteOptions(db, currentPartyRegion.id, targetRegion.id, party)
            val nonCharterDirect = directOptions.filter { it.transportMode != "airship_charter" }
            nonCharterDirect.forEach { rt ->
                container.addView(
                    buildModernRouteTicketCard(ctx, db, currentPartyRegion, targetRegion, rt, pSize, state, onRefresh)
                )
            }

            if (nonCharterDirect.isEmpty()) {
                val plans = RaxiaWorldRepository.planMultiHopItineraries(db, currentPartyRegion.id, targetRegion.id, pSize)
                if (plans.isNotEmpty()) {
                    container.addView(TextView(ctx).apply {
                        text = "🧭 自動乗継ルート提案（${plans.size}プラン）"
                        textSize = 12f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#7DD3FC"))
                        setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 5))
                    })
                    plans.forEach { plan ->
                        container.addView(
                            buildModernMultiHopCard(ctx, db, currentPartyRegion, targetRegion, plan, state, onRefresh)
                        )
                    }
                }
            }

            directOptions.filter { it.transportMode == "airship_charter" }.forEach { charterRt ->
                container.addView(
                    buildModernRouteTicketCard(ctx, db, currentPartyRegion, targetRegion, charterRt, pSize, state, onRefresh)
                )
            }
        }

        // 3. 旅の履歴アコーディオン
        val logs = RaxiaWorldRepository.loadTravelLogs(ctx)
        if (logs.isNotEmpty()) {
            container.addView(TextView(ctx).apply {
                text = if (state.isTravelLogExpanded) "▲ 旅と移動の記録（${logs.size}件）を閉じる" else "▼ 旅と移動の記録（直近${logs.size}件）を見る"
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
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
                container.addView(TextView(ctx).apply {
                    text = logs.joinToString("\n")
                    textSize = 10.5f
                    setLineSpacing(dpF(ctx, 2f), 1f)
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setBackgroundResource(R.drawable.bg_result_panel)
                    setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 4) }
                })
            }
        }
    }

    private fun showDestinationRegionPickerDialog(
        ctx: Context,
        currentRegion: WorldRegion,
        allRegions: List<WorldRegion>,
        macroRegions: List<WorldMacroRegion>,
        onPicked: (WorldRegion) -> Unit
    ) {
        val macroLabels = listOf("🌍 アルフレイム大陸 全拠点（${allRegions.size}）") +
            macroRegions.map { m ->
                val cnt = allRegions.count { it.macroRegionId == m.id }
                "🗺 ${m.name}（${cnt}拠点）"
            }
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🧭",
            title = "向かう地方を選択（現在地: ${currentRegion.name.substringBefore("（")}）",
            items = macroLabels.toTypedArray()
        ) { mIdx ->
            val filtered = if (mIdx == 0) allRegions else {
                val mId = macroRegions[mIdx - 1].id
                allRegions.filter { it.macroRegionId == mId }
            }
            val cityLabels = filtered.map { r ->
                val mark = if (r.id == currentRegion.id) "📍[現在地] " else ""
                "$mark${r.fullTitle}（推奨Lv.${r.recommendedLv} / ${r.defenseSwordLabel()}）"
            }.toTypedArray()
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🏙",
                title = "目的地を選択（乗継・直通ルートを自動表示）",
                items = cityLabels
            ) { cIdx ->
                filtered.getOrNull(cIdx)?.let(onPicked)
            }
        }
    }

    private fun buildModernRouteTicketCard(
        ctx: Context,
        db: Sw25Database,
        fromReg: WorldRegion,
        toReg: WorldRegion,
        route: WorldRoute,
        partySize: Int,
        state: State,
        onRefresh: () -> Unit
    ): View {
        val totalCost = RaxiaWorldRepository.calcRoutePartyCost(route, partySize)
        val costShort = if (totalCost == 0) "無料 (0 G)" else "計 ${fmtNum(totalCost)} G"
        val dangerHex = when {
            route.dangerRate >= 40 -> "#FCA5A5"
            route.dangerRate >= 15 -> "#FDE68A"
            else -> "#6EE7B7"
        }
        val btnHex = when {
            route.dangerRate >= 45 -> "#E11D48"
            route.transportMode in setOf("train", "train_first", "teleporter", "airship") -> "#2563EB"
            else -> "#059669"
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

        // 上段：移動手段ピル ＋ 推奨Lv ＋ 行先タイトル
        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(buildIconBadge(ctx, route.transportIcon(), "#172554", btnHex))

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val pRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        pRow.addView(makePillBadge(ctx, route.transportLabel(), "#1E3A8A", "#BAE6FD"))
        pRow.addView(makePillBadge(ctx, "到着先 推奨Lv.${toReg.recommendedLv}", "#1E293B", "#FDE68A", marginEndDp = 0))
        titleCol.addView(pRow)

        titleCol.addView(TextView(ctx).apply {
            text = "➔ ${toReg.name.substringBefore("（")}"
            textSize = 15f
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

        // 中段：3列メトリクス（所要時間 ／ 運賃 ／ 危険度）
        val metrics = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
        }
        metrics.addView(makeMetricCell(ctx, "⏱ 所要時間", route.durationLabel(), "#F8FAFC"))
        metrics.addView(makeMetricCell(ctx, "💰 パーティ運賃", costShort, "#FBBF24"))
        metrics.addView(makeMetricCell(ctx, "🛡 遭遇危険度", "${route.dangerRate}%", dangerHex, marginEndDp = 0))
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
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 2))
            })
        }

        card.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "${route.transportIcon()} 「${toReg.name.substringBefore("（")}」へ出発する"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor(btnHex))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
            setOnClickListener {
                executeTownTravel(
                    ctx = ctx,
                    db = db,
                    fromRegionId = fromReg.id,
                    destRegion = toReg,
                    routeTitle = "${route.routeName}［${route.transportLabel()}］",
                    totalHours = route.hours,
                    totalPartyCost = totalCost,
                    dangerRate = route.dangerRate,
                    encounterTags = route.encounterTags,
                    needsRations = route.transportMode in setOf("walk", "mount", "sand_ship") && route.hours >= 24,
                    state = state,
                    onRefresh = onRefresh
                )
            }
        })
        return card
    }

    private fun buildModernMultiHopCard(
        ctx: Context,
        db: Sw25Database,
        fromReg: WorldRegion,
        toReg: WorldRegion,
        plan: PlannedItinerary,
        state: State,
        onRefresh: () -> Unit
    ): View {
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_rpg_tile_card)
            setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        card.addView(makePillBadge(ctx, "${plan.legs.size}区間乗継ルート", "#1E3A8A", "#BAE6FD"))
        card.addView(TextView(ctx).apply {
            text = plan.title
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 3))
        })
        card.addView(TextView(ctx).apply {
            text = plan.stepsSummary()
            textSize = 11.2f
            setLineSpacing(dpF(ctx, 2f), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
        })

        val metrics = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
        }
        metrics.addView(makeMetricCell(ctx, "⏱ 総所要", plan.durationSummary(), "#F8FAFC"))
        metrics.addView(makeMetricCell(ctx, "💰 総費用", "${fmtNum(plan.totalCostForParty)} G", "#FBBF24"))
        metrics.addView(makeMetricCell(ctx, "🛡 最大危険度", "${plan.maxDangerRate}%", "#BAE6FD", marginEndDp = 0))
        card.addView(metrics)

        card.addView(Button(ctx).apply {
            minHeight = dp(ctx, 42)
            minimumHeight = dp(ctx, 42)
            isAllCaps = false
            text = "🧭 この乗継ルートで「${toReg.name.substringBefore("（")}」へ出発"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8) }
            setOnClickListener {
                val combinedTags = plan.legs.flatMap { it.route.encounterTags }.distinct()
                executeTownTravel(
                    ctx = ctx,
                    db = db,
                    fromRegionId = fromReg.id,
                    destRegion = toReg,
                    routeTitle = "${fromReg.name.substringBefore("（")}→${toReg.name.substringBefore("（")}（${plan.legs.size}区間乗継）",
                    totalHours = plan.totalHours,
                    totalPartyCost = plan.totalCostForParty,
                    dangerRate = plan.maxDangerRate,
                    encounterTags = combinedTags,
                    needsRations = plan.totalHours >= 36,
                    state = state,
                    onRefresh = onRefresh
                )
            }
        })
        return card
    }

    private fun quickBuyPartyRations(ctx: Context, party: List<CharacterSheet>, onRefresh: () -> Unit) {
        if (party.isEmpty()) {
            Toast.makeText(ctx, "出撃パーティに冒険者が編成されていません", Toast.LENGTH_SHORT).show()
            return
        }
        val totalCost: Int = party.sumOf { pc -> val cost: Int = if (pc.race.contains("ルーンフォーク")) 100 else 50; cost }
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

        val builder = AlertDialog.Builder(ctx)
            .setTitle("💂 ビスクーネ河・船着き場の渡河検問")
            .setMessage(
                "衛兵「待て！“千年の”チェザーリ様とナグーザーバラの掟により、〈ビスクーネ渡河許可証〉を持たぬ者は南岸へ渡る舟には乗せん！」\n\n" +
                    "① 新市街地〈黄金の盾〉で住民証＋かけら15個を納める\n" +
                    "② 西街区チェザーリ邸で住民証＋3,000Gを支払う\n" +
                    "③ 旧市街【12:船乗りの家】マシューの依頼を達成する\n" +
                    "④ 旧市街【61:魔神窟】地下の古代転移装置を起動する"
            )
            .setPositiveButton("🏙 ヴァイスシティ探索へ") { _, _ ->
                ctx.startActivity(
                    Intent(ctx, GmScenarioActivity::class.java)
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

    private fun executeTownTravel(
        ctx: Context,
        db: Sw25Database,
        fromRegionId: String,
        destRegion: WorldRegion,
        routeTitle: String,
        totalHours: Int,
        totalPartyCost: Int,
        dangerRate: Int,
        encounterTags: List<String>,
        needsRations: Boolean,
        state: State,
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

        var rationNote = ""
        if (needsRations) {
            val days = (totalHours / 24).coerceAtLeast(1)
            val consumed = RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_rations_1d", "保存食（1日分）", days)
            if (consumed) rationNote = "\n（野営中に携行していた保存食 ${days}日分を消費しました）"
        }

        val newCal = RaxiaWorldRepository.advanceWorldHours(ctx, totalHours)
        RaxiaWorldRepository.setPartyRegion(ctx, destRegion.id)
        RaxiaWorldRepository.appendTravelLog(
            ctx,
            "【移動】$routeTitle にて「${destRegion.fullTitle}」へ到着（${totalHours}時間 / 計${totalPartyCost}G）。"
        )

        // 到着後は遠方ターゲットをクリアして新しい街の「🏛 施設」タブへ遷移！
        state.remoteTravelDestId = ""
        state.subTabIndex = 0
        onRefresh()

        val roll100 = Random.nextInt(1, 101)
        if (dangerRate > 0 && roll100 <= dangerRate) {
            showTravelAmbushDialog(ctx, db, destRegion, routeTitle, encounterTags, "$payMsg$rationNote\n到着時刻: ${newCal.formatDisplay()}", onRefresh)
            return
        }

        val arrivalScenario = ScenarioSaveRepository.resolveArrivalScenarioForRegion(ctx, db, destRegion.id)
        if (arrivalScenario != null) {
            RaxiaWorldRepository.appendTravelLog(ctx, "【物語発生】「${destRegion.fullTitle}」到着に伴い『${arrivalScenario.title}』が発生！")
            AlertDialog.Builder(ctx)
                .setTitle("🏙 「${destRegion.fullTitle}」に到着！")
                .setMessage("$payMsg$rationNote\n現在時刻: ${newCal.formatDisplay()}\n\n🎭 この街で物語『${arrivalScenario.title}』（推奨Lv.${arrivalScenario.recommendedLv}）が進行可能です！")
                .setPositiveButton("🎭 物語へ進む") { _, _ ->
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, arrivalScenario.scenarioId)
                    )
                }
                .setNegativeButton("先に街の施設を見る", null)
                .show()
        } else {
            Toast.makeText(ctx, "📍 「${destRegion.fullTitle}」に到着しました！（${newCal.formatDisplay()}）", Toast.LENGTH_LONG).show()
        }
    }

    private fun showTravelAmbushDialog(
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
            else -> "蛮族"
        }
        val pool = db.searchMonsters(
            category = cat,
            minLv = (avgLv - 1).coerceAtLeast(1),
            maxLv = (avgLv + 2).coerceAtMost(15)
        ).ifEmpty { db.searchMonsters(minLv = 1, maxLv = 6) }
        val foe = pool.randomOrNull() ?: return
        val cnt = if (foe.level <= avgLv) 2 else 1
        val bestScout = party.maxOfOrNull { maxOf(it.skillLevel("lvSco"), it.skillLevel("lvRan")) + it.agiB() } ?: 4
        val targetDc = (foe.level + 8).coerceIn(10, 20)

        AlertDialog.Builder(ctx)
            .setTitle("⚠ 旅路での遭遇イベント！（$routeTitle）")
            .setMessage("$arrivalSummary\n\n道中で ${foe.category}「${foe.name}」（Lv.${foe.level}）×${cnt}体 と遭遇しました！")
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
                ctx.startActivity(
                    Intent(ctx, CombatActivity::class.java)
                        .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                )
            }
            .setNeutralButton("🎲 スカウト/レンジャー回避(+$bestScout)") { _, _ ->
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val ach = bestScout + d1 + d2
                if (ach >= targetDc && !(d1 == 1 && d2 == 1)) {
                    Toast.makeText(ctx, "🎲 回避成功！（達成値 $ach >= $targetDc）無事「${destRegion.name}」へ到着！", Toast.LENGTH_LONG).show()
                } else {
                    RaxiaWorldRepository.advanceWorldHours(ctx, 3)
                    onRefresh()
                    Toast.makeText(ctx, "🎲 回避失敗（達成値 $ach < $targetDc）…3時間迂回して「${destRegion.name}」へ到着しました。", Toast.LENGTH_LONG).show()
                }
            }
            .setCancelable(false)
            .show()
    }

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
        val scopeRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 10) }
        }
        val scopeLabels = listOf("📍 この街のNPC", "🗺 地方全域", "🌍 全有名人")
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
        val regNameMap = allRegions.associateBy({ it.id }, { it.name.substringBefore("（") })
        val party = CharacterRepository.loadPartyMembers(ctx)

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
                "🟢会話可($cntConversable)",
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

        if (allScopedNpcs.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "この街固有の登録NPCはいません。上の『🗺 地方全域』に切り替えると周辺都市の人物を確認できます。"
                textSize = 11.5f
                setTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            })
            return
        }

        if (filteredPairs.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "選択した会話条件フィルタに該当する人物はいません。『すべて』に戻すと全員を表示します。"
                textSize = 11.5f
                setTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 13), dp(ctx, 11), dp(ctx, 13), dp(ctx, 11))
            })
            return
        }

        for ((npc, accessEval) in filteredPairs) {
            val extObj = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
            val scenarioTriggerId = extObj.optString("scenario_trigger_id", "")
            val altScenarioId = extObj.optString("alt_scenario_id", "")
            val viceFocusTarget = extObj.optString("vice_focus_target", "")
            val isKeyNpc = scenarioTriggerId.isNotBlank()
            val isHostile = npc.alignment == "hostile"
            val locName = regNameMap[npc.regionId] ?: npc.regionId
            val isAtNpcRegion = currentPartyRegion.id == npc.regionId

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 13), dp(ctx, 12), dp(ctx, 13), dp(ctx, 12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 9) }
            }

            // 上段：ポートレート(58dp) ＋ 属性ピル ＋ 名前・肩書
            val headRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val borderHex = when {
                isHostile -> "#FB7185"
                isKeyNpc -> "#C084FC"
                else -> "#38BDF8"
            }
            val spriteId = PixelArtIconRenderer.resolveForWorldNpc(npc)
            val demo = listOf(npc.roleTitle, npc.race, npc.gender, npc.age).filter { it.isNotBlank() }.joinToString(" · ")
            headRow.addView(
                PixelArtIconRenderer.createAvatarImageView(
                    context = ctx,
                    spriteId = spriteId,
                    sizeDp = 58,
                    bgHex = "#090E1A",
                    borderHex = borderHex
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 11)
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
            badgeRow.addView(
                makePillBadge(
                    ctx,
                    accessEval.badgeLabel,
                    accessEval.status.badgeBgHex,
                    accessEval.status.badgeFgHex
                )
            )
            if (isKeyNpc) {
                badgeRow.addView(makePillBadge(ctx, "🌟 物語関連", "#3B0764", "#E9D5FF"))
            } else if (accessEval.status.isConversable) {
                val modeShort = if (accessEval.sufficiency == NpcConversationEngine.ProfileSufficiency.SUFFICIENT_VERIFIED) {
                    "🎭 個別対話"
                } else {
                    "📖 実務応対"
                }
                badgeRow.addView(
                    makePillBadge(
                        ctx,
                        modeShort,
                        accessEval.sufficiency.badgeBgHex,
                        accessEval.sufficiency.badgeFgHex
                    )
                )
            }
            badgeRow.addView(makePillBadge(ctx, "📍$locName", "#1E293B", "#CBD5E1", marginEndDp = 0))
            titleCol.addView(badgeRow)

            titleCol.addView(TextView(ctx).apply {
                text = npc.fullDisplayName
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(ctx, 2), 0, dp(ctx, 1))
            })
            if (demo.isNotBlank()) {
                titleCol.addView(TextView(ctx).apply {
                    text = demo
                    textSize = 10.8f
                    setTextColor(Color.parseColor("#7DD3FC"))
                })
            }
            headRow.addView(titleCol)
            card.addView(headRow)

            // 中段：現代的な人物紹介＆人脈恩恵吹き出しパネル
            val bubbleText = buildString {
                append(npc.description)
                if (npc.specialtyBenefit.isNotBlank()) {
                    append("\n★ 人脈恩恵: ").append(npc.specialtyBenefit)
                }
            }
            if (bubbleText.isNotBlank()) {
                card.addView(TextView(ctx).apply {
                    text = bubbleText
                    textSize = 11.2f
                    setLineSpacing(dpF(ctx, 2f), 1f)
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setBackgroundResource(R.drawable.bg_rpg_speech_bubble)
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 8) }
                })
            }

            // 現在の冒険者状況に基づく会話可否インジケータ
            card.addView(TextView(ctx).apply {
                text = accessEval.statusSummary
                textSize = 10.6f
                setLineSpacing(dpF(ctx, 1.5f), 1f)
                setTextColor(
                    Color.parseColor(
                        when {
                            accessEval.status == NpcConversationEngine.NpcAccessStatus.CONVERSABLE_DIRECT -> "#86EFAC"
                            accessEval.status == NpcConversationEngine.NpcAccessStatus.CONVERSABLE_INDIRECT -> "#93C5FD"
                            accessEval.status == NpcConversationEngine.NpcAccessStatus.BLOCKED_HOSTILE_FACTION -> "#FDA4AF"
                            else -> "#FDE68A"
                        }
                    )
                )
                setPadding(dp(ctx, 2), dp(ctx, 7), dp(ctx, 2), dp(ctx, 2))
            })

            // 会話・接触アクションボタン（状況判定・情報充足度分岐つき会話画面へ遷移）
            val talkTitle = if (isAtNpcRegion) {
                accessEval.actionButtonTitle
            } else {
                "🧭 $locName へ向かう（${accessEval.badgeLabel}）"
            }
            val talkSub = accessEval.actionButtonSubtitle
            card.addView(
                StyledChoiceDialog.makeActionCardButton(
                    context = ctx,
                    title = talkTitle,
                    subtitle = talkSub,
                    bgHex = accessEval.buttonBgHex,
                    pressedHex = accessEval.buttonPressedHex,
                    borderHex = accessEval.buttonBorderHex,
                    minHeightDp = 46
                ) {
                    if (!isAtNpcRegion) {
                        val destReg = allRegions.firstOrNull { it.id == npc.regionId }
                        AlertDialog.Builder(ctx)
                            .setTitle("🧭 『${npc.fullDisplayName}』のいる街へ移動")
                            .setMessage("現在パーティは「${currentPartyRegion.name.substringBefore("（")}」にいます。\n「$locName」へ移動して『${npc.name}』と会話しますか？")
                            .setPositiveButton("🚂 移動ルートを選ぶ") { _, _ ->
                                if (destReg != null) onSwitchToTravelForRegion(destReg)
                            }
                            .setNeutralButton("⚡ 現地へ直行して会話") { _, _ ->
                                if (destReg != null) {
                                    if (checkViscuneRiverExitLock(ctx, currentPartyRegion.id, destReg, allowGmForceOverride = true) {
                                            RaxiaWorldRepository.setPartyRegion(ctx, destReg.id)
                                            onRefresh()
                                            launchNpcConversation(ctx, npc, scenarioTriggerId, altScenarioId, viceFocusTarget)
                                        }
                                    ) return@setNeutralButton
                                    RaxiaWorldRepository.setPartyRegion(ctx, destReg.id)
                                    onRefresh()
                                    launchNpcConversation(ctx, npc, scenarioTriggerId, altScenarioId, viceFocusTarget)
                                }
                            }
                            .setNegativeButton("キャンセル", null)
                            .show()
                    } else {
                        launchNpcConversation(ctx, npc, scenarioTriggerId, altScenarioId, viceFocusTarget)
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 8) }
                }
            )

            // 名誉点コネクション3段階ピル
            if (npc.isConnectable) {
                val holders = party.mapNotNull { pc ->
                    pc.honorItems.firstOrNull { it.name.startsWith("コネクション：${npc.name}") }
                        ?.let { "${pc.characterName}[${it.name.substringAfter("（").substringBefore("）")}]" }
                }
                if (holders.isNotEmpty()) {
                    card.addView(TextView(ctx).apply {
                        text = "✅ 結んでいる人脈: ${holders.joinToString("、")}"
                        textSize = 10.8f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#4ADE80"))
                        setPadding(0, dp(ctx, 6), 0, 0)
                    })
                }
                val tiers = listOfNotNull(
                    npc.honorAcquaintance?.let { "顔見知り" to it },
                    npc.honorFriend?.let { "友人" to it },
                    npc.honorCloseFriend?.let { "貴重な友人" to it }
                )
                if (tiers.isNotEmpty()) {
                    val tierRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(ctx, 6) }
                    }
                    tiers.forEachIndexed { tIdx, (tName, cost) ->
                        tierRow.addView(
                            StyledChoiceDialog.makeTwoLineTierCard(
                                context = ctx,
                                topLabel = "🤝 $tName",
                                bottomBadge = "名誉 ${cost}点",
                                bgHex = "#151F33",
                                borderHex = "#F59E0B",
                                topColorHex = "#F8FAFC",
                                bottomColorHex = "#FBBF24"
                            ) {
                                promptAcquireNpcConnection(ctx, npc, tName, cost, onRefresh)
                            }.apply {
                                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    if (tIdx < tiers.lastIndex) marginEnd = dp(ctx, 5)
                                }
                            }
                        )
                    }
                    card.addView(tierRow)
                }
            }
            container.addView(card)
        }
    }

    fun launchNpcConversation(
        ctx: Context,
        npc: WorldNpc,
        scenarioTriggerId: String,
        altScenarioId: String,
        viceFocusTarget: String
    ) {
        if (scenarioTriggerId.isBlank()) {
            ctx.startActivity(
                Intent(ctx, GmScenarioActivity::class.java)
                    .putExtra(GmScenarioActivity.EXTRA_FREE_TALK_NPC_ID, npc.id)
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
            .setTitle("💬 ${npc.fullDisplayName}")
            .setItems(items.map { it.first }.toTypedArray()) { _, which ->
                items.getOrNull(which)?.second?.invoke()
            }
            .setNegativeButton("キャンセル", null)
            .show()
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
