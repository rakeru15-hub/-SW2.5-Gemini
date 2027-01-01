package com.example.sw25floating.ui

import android.app.Activity
import android.content.Context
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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.sw25floating.R
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.EpicTreasuryCatalog
import com.example.sw25floating.combat.BasicCombatEngine
import com.example.sw25floating.combat.CombatResolutionUiHelper
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.world.RaxiaWorldRepository
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * 1. ホーム画面「☀️ 日常を過ごす」（パーティメンバー全員の個別イベント＆個別2d6判定エンジン＋現代的カードUI）
 * 2. 冒険・日常・移動・収支ログ ＆ 戦闘タイムラインログの現代的カードUIビルダー
 */
object ModernLogAndDailyLifeUiHelper {

    enum class DailyActivityMode(val label: String, val subtitle: String) {
        DAILY_EVENT("☀️ 街の日常イベント", "全員個別にd66イベント＋対応能力/一般技能2d6判定"),
        GENERAL_WORK("💼 一般技能・得意仕事", "全員個別に一般技能（または冒険者技能）で収入判定"),
        TRAINING_RAPPORT("🏋️ 自主鍛錬・街角交流", "全員個別に役割別の鍛錬・見聞2d6判定")
    }

    data class IndividualDailyCheckResult(
        val pcId: String,
        val pcName: String,
        val spriteId: String,
        val level: Int,
        val race: String,
        val eventBadge: String,
        val eventTitle: String,
        val eventStory: String,
        val checkSkillLabel: String,
        val baseBonus: Int,
        val die1: Int,
        val die2: Int,
        val totalAchieved: Int,
        val targetDc: Int,
        val isSixZoro: Boolean,
        val isOneZoro: Boolean,
        val checkSuccess: Boolean,
        val goldDelta: Int,
        val moneyAfter: Int,
        val fumbleExpGained: Int,
        val outcomeNote: String
    )

    private data class ParsedLogItem(
        val timestamp: String,
        val categoryTag: String,
        val icon: String,
        val accentHex: String,
        val badgeBgHex: String,
        val bodyText: String,
        val deltaChips: List<Pair<String, String>>, // text to hex
        val filterBucket: String // "daily" | "travel" | "battle"
    )

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpF(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    // =========================================================================
    // 1. ホーム画面「☀️ 日常を過ごす」— パーティ全員個別判定ボトムシート
    // =========================================================================
    fun showDailyLifePartyBottomSheet(
        activity: Activity,
        db: Sw25Database,
        onSwitchToRecruit: (() -> Unit)? = null,
        onCompleted: () -> Unit
    ) {
        val party = CharacterRepository.loadPartyMembers(activity)
        if (party.isEmpty()) {
            Toast.makeText(activity, "出撃パーティが未編成です。先に冒険者を編成してください。", Toast.LENGTH_SHORT).show()
            onSwitchToRecruit?.invoke()
            return
        }

        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(activity)
        val curRegion = db.loadWorldRegions().firstOrNull { it.id == curRegId }
        val isKingsfall = curRegId == "dorden_kingsfall"

        var selectedMode = DailyActivityMode.DAILY_EVENT
        var useKingsfallTable = isKingsfall
        var selectedHours = 24 // 12h / 24h / 72h
        var latestResults: List<IndividualDailyCheckResult> = emptyList()
        var latestLivingSettlement: RaxiaWorldRepository.LivingExpenseSettlement? = null

        val dialog = BottomSheetDialog(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dpF(activity, 20f), dpF(activity, 20f),
                    dpF(activity, 20f), dpF(activity, 20f),
                    0f, 0f, 0f, 0f
                )
                setColor(Color.parseColor("#0B1324"))
                setStroke(dp(activity, 1), Color.parseColor("#2A4365"))
            }
            setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 16))
        }

        // ハンドルバー
        root.addView(View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(activity, 99f)
                setColor(Color.parseColor("#475569"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(activity, 8)
            }
        })

        // ヘッダー
        val headRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 6) }
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = "☀️ 日常を過ごす（パーティ全員・個別判定）"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        val tvSubCalendar = TextView(activity).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#93C5FD"))
        }
        fun updateHeaderCalendar() {
            val cal = RaxiaWorldRepository.loadCalendar(activity)
            val curParty = CharacterRepository.loadPartyMembers(activity)
            val totalG = curParty.sumOf { it.money }
            tvSubCalendar.text = "📍 ${curRegion?.name?.substringBefore("（") ?: "現在地"} ｜ ${cal.formatDisplay()} ｜ 総資金 ${fmtNum(totalG)}G"
        }
        updateHeaderCalendar()
        titleCol.addView(tvSubCalendar)
        headRow.addView(titleCol)

        headRow.addView(TextView(activity).apply {
            text = "✕ 閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val bodyScroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val bodyCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        bodyScroll.addView(bodyCol)
        root.addView(bodyScroll)

        var rebuildSheetContent: () -> Unit = {}

        rebuildSheetContent = {
            bodyCol.removeAllViews()
            val freshParty = CharacterRepository.loadPartyMembers(activity)
            updateHeaderCalendar()

            // 1. 過ごし方モード選択（3択ピルカード）
            bodyCol.addView(TextView(activity).apply {
                text = "過ごし方を選択（メンバー ${freshParty.size}名がそれぞれ個別に判定します）"
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, dp(activity, 4), 0, dp(activity, 6))
            })

            DailyActivityMode.values().forEach { mode ->
                val sel = selectedMode == mode
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    isClickable = true
                    isFocusable = true
                    background = StyledChoiceDialog.buildSelectableCardDrawable(
                        activity,
                        if (sel) "#132E4F" else "#111C2E",
                        "#1B3B63",
                        if (sel) "#38BDF8" else "#273B59",
                        cornerDp = 11,
                        strokeWidthDp = 1
                    )
                    setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(activity, 6) }
                    setOnClickListener {
                        selectedMode = mode
                        rebuildSheetContent()
                    }
                }
                val r1 = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(TextView(activity).apply {
                    text = (if (sel) "● " else "○ ") + mode.label
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FDE68A" else "#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                card.addView(r1)
                card.addView(TextView(activity).apply {
                    text = mode.subtitle
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(activity, 16), dp(activity, 2), 0, 0)
                })
                bodyCol.addView(card)
            }

            // キングスフォール滞在時は専用日常表/汎用表の切替を表示
            if (isKingsfall && selectedMode == DailyActivityMode.DAILY_EVENT) {
                val kfRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(activity, 6) }
                }
                listOf(true to "🚂 KF日常表(p.86)", false to "📘 ET汎用日常表(p.66)").forEachIndexed { idx, (flag, lbl) ->
                    val sel = useKingsfallTable == flag
                    kfRow.addView(TextView(activity).apply {
                        text = lbl
                        textSize = 10.8f
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                        setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                        setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx == 0) marginEnd = dp(activity, 6)
                        }
                        setOnClickListener {
                            useKingsfallTable = flag
                            rebuildSheetContent()
                        }
                    })
                }
                bodyCol.addView(kfRow)
            }

            // 2. 現在地の生活費（町滞在 vs 移動中）案内バー ＆ 経過時間ピル選択
            bodyCol.addView(TextView(activity).apply {
                text = RaxiaWorldRepository.estimatePartyDailyLivingSummary(activity, curRegion) +
                    "\n※午前6:00をまたぐ日数経過ごとに滞在生活費が自動精算されます"
                textSize = 10.3f
                setLineSpacing(dpF(activity, 1.5f), 1f)
                setTextColor(Color.parseColor("#FDE68A"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(activity, 8f)
                    setColor(Color.parseColor("#1E293B"))
                    setStroke(dp(activity, 1), Color.parseColor("#334155"))
                }
                setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(activity, 7) }
            })

            val durRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(activity, 8) }
            }
            durRow.addView(TextView(activity).apply {
                text = "⏰ 経過時間:"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, 0, dp(activity, 8), 0)
            })
            listOf(12 to "半日(+12h)", 24 to "1日(+24h)", 72 to "3日間(+72h)").forEachIndexed { idx, (hrs, lbl) ->
                val sel = selectedHours == hrs
                durRow.addView(TextView(activity).apply {
                    text = lbl
                    textSize = 11f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#0F172A" else "#CBD5E1"))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(activity, 8f)
                        setColor(Color.parseColor(if (sel) "#FBBF24" else "#1E293B"))
                        setStroke(dp(activity, 1), Color.parseColor(if (sel) "#FDE68A" else "#334155"))
                    }
                    setPadding(dp(activity, 8), dp(activity, 6), dp(activity, 8), dp(activity, 6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < 2) marginEnd = dp(activity, 5)
                    }
                    setOnClickListener {
                        selectedHours = hrs
                        rebuildSheetContent()
                    }
                })
            }
            bodyCol.addView(durRow)

            // 3. 実行ボタン（全員個別ロール＆判定）
            bodyCol.addView(Button(activity).apply {
                minHeight = dp(activity, 48)
                minimumHeight = dp(activity, 48)
                isAllCaps = false
                text = if (latestResults.isEmpty()) {
                    "🎲 パーティ全員（${freshParty.size}名）で個別に判定する"
                } else {
                    "🎲 続けてもう一度、全員個別に日常を過ごす"
                }
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F59E0B"))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(activity, 10) }
                setOnClickListener {
                    latestResults = executeIndividualDailyChecksForParty(
                        context = activity,
                        party = freshParty,
                        region = curRegion,
                        mode = selectedMode,
                        useKingsfallTable = useKingsfallTable,
                        advanceHours = selectedHours
                    )
                    latestLivingSettlement = RaxiaWorldRepository.lastLivingExpenseSettlement
                    onCompleted()
                    rebuildSheetContent()
                }
            })

            // 4. 個別判定結果タイムラインカード一覧
            if (latestResults.isNotEmpty()) {
                val sumGold = latestResults.sumOf { it.goldDelta }
                val sumExp = latestResults.sumOf { it.fumbleExpGained }
                val sumSuccess = latestResults.count { it.checkSuccess }
                val summaryText = buildString {
                    append("📋 判定結果：成功 $sumSuccess/${latestResults.size}名")
                    if (sumGold != 0) append(" ｜ 日常収支 ${if (sumGold > 0) "+${fmtNum(sumGold)}" else fmtNum(sumGold)} G")
                    if (sumExp > 0) append(" ｜ 1ゾロ経験点 +${sumExp} EXP")
                    latestLivingSettlement?.let { lv ->
                        append("\n").append(lv.summaryLine)
                    }
                }
                bodyCol.addView(TextView(activity).apply {
                    text = summaryText
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#A7F3D0"))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(activity, 9f)
                        setColor(Color.parseColor("#063729"))
                        setStroke(dp(activity, 1), Color.parseColor("#10B981"))
                    }
                    setPadding(dp(activity, 11), dp(activity, 7), dp(activity, 11), dp(activity, 7))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(activity, 8) }
                })

                latestResults.forEach { res ->
                    bodyCol.addView(buildIndividualDailyResultCard(activity, res))
                }
            }
        }

        rebuildSheetContent()
        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.peekHeight = (activity.resources.displayMetrics.heightPixels * 0.84f).toInt()
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()
    }

    private fun resolveBestCheckSpecForDaily(
        pc: CharacterSheet,
        mode: DailyActivityMode,
        eventTitle: String,
        eventDesc: String
    ): Triple<String, Int, Int> {
        val lv = pc.adventurerLevel().coerceAtLeast(1)
        val bestCommon = pc.commonSkills.filter { it.name.isNotBlank() && it.level > 0 }.maxByOrNull { it.level }
        val combinedText = "$eventTitle $eventDesc"

        // イベント内容に合った能力値ボーナスを選択
        val (statLabel, statB) = when {
            combinedText.contains("料理") || combinedText.contains("絵") || combinedText.contains("手品") ||
                combinedText.contains("修繕") || combinedText.contains("メンテナンス") || combinedText.contains("釣り") ->
                "器用B" to pc.dexB()
            combinedText.contains("競走") || combinedText.contains("ぶつか") || combinedText.contains("転") ||
                combinedText.contains("バイク") || combinedText.contains("スリ") || combinedText.contains("引ったくり") ||
                combinedText.contains("救出") ->
                "敏捷B" to pc.agiB()
            combinedText.contains("筋トレ") || combinedText.contains("解体") || combinedText.contains("山") ||
                combinedText.contains("押して") || combinedText.contains("家畜") ->
                "筋力B" to pc.strB()
            combinedText.contains("宴会") || combinedText.contains("体調") || combinedText.contains("大雨") ||
                combinedText.contains("海") ->
                "生命B" to pc.vitB()
            combinedText.contains("読書") || combinedText.contains("パズル") || combinedText.contains("掘り出し物") ||
                combinedText.contains("ノミの市") || combinedText.contains("講義") || combinedText.contains("裁判") ||
                combinedText.contains("調査") || combinedText.contains("博物館") ->
                "知力B" to pc.intB()
            else ->
                "精神B" to pc.mndB()
        }

        return when (mode) {
            DailyActivityMode.GENERAL_WORK -> {
                if (bestCommon != null) {
                    val bestStat = listOf(
                        "器用B" to pc.dexB(), "知力B" to pc.intB(), "精神B" to pc.mndB(), "筋力B" to pc.strB()
                    ).maxBy { it.second }
                    val dc = (8 + bestCommon.level + bestStat.second / 2).coerceIn(9, 15)
                    Triple("${bestCommon.name}Lv${bestCommon.level}+${bestStat.first}", bestCommon.level + bestStat.second, dc)
                } else {
                    val bestStat = listOf(
                        "器用B" to pc.dexB(), "敏捷B" to pc.agiB(), "筋力B" to pc.strB(),
                        "知力B" to pc.intB(), "精神B" to pc.mndB()
                    ).maxBy { it.second }
                    val dc = (8 + lv / 2 + bestStat.second / 2).coerceIn(9, 16)
                    Triple("平目労働+${bestStat.first}", lv / 2 + bestStat.second, dc)
                }
            }
            DailyActivityMode.TRAINING_RAPPORT -> {
                val (roleSkill, roleBonus, roleDc) = when {
                    pc.isFrontlinePreferred() -> {
                        val b = maxOf(pc.strB(), pc.agiB())
                        val bName = if (pc.strB() >= pc.agiB()) "筋力B" else "敏捷B"
                        Triple("武芸鍛錬(Lv$lv+$bName)", lv + b, (lv + b + 6).coerceIn(9, 18))
                    }
                    pc.skillLevel("lvSor") > 0 || pc.skillLevel("lvCon") > 0 || pc.skillLevel("lvMag") > 0 -> {
                        Triple("魔導研鑽(Lv$lv+知力B)", lv + pc.intB(), (lv + pc.intB() + 6).coerceIn(9, 18))
                    }
                    pc.skillLevel("lvPri") > 0 || pc.skillLevel("lvFai") > 0 || pc.skillLevel("lvDru") > 0 -> {
                        Triple("祈り・交感(Lv$lv+精神B)", lv + pc.mndB(), (lv + pc.mndB() + 6).coerceIn(9, 18))
                    }
                    else -> {
                        Triple("街角見聞(Lv$lv+器用B)", lv + pc.dexB(), (lv + pc.dexB() + 6).coerceIn(9, 18))
                    }
                }
                Triple(roleSkill, roleBonus, roleDc)
            }
            DailyActivityMode.DAILY_EVENT -> {
                if (bestCommon != null && bestCommon.level >= (lv + 1) / 2) {
                    val bonus = bestCommon.level + statB
                    val dc = (bonus + 6).coerceIn(8, 16)
                    Triple("${bestCommon.name}Lv${bestCommon.level}+$statLabel", bonus, dc)
                } else {
                    val halfLv = ((lv + 1) / 2).coerceAtLeast(1)
                    val bonus = halfLv + statB
                    val dc = (bonus + 6).coerceIn(8, 16)
                    Triple("冒険者Lv/2+$statLabel", bonus, dc)
                }
            }
        }
    }

    private fun executeIndividualDailyChecksForParty(
        context: Context,
        party: List<CharacterSheet>,
        region: WorldRegion?,
        mode: DailyActivityMode,
        useKingsfallTable: Boolean,
        advanceHours: Int
    ): List<IndividualDailyCheckResult> {
        val afterCal = RaxiaWorldRepository.advanceWorldHours(context, advanceHours)
        val townShort = region?.name?.substringBefore("（") ?: "街"
        val durScale = when {
            advanceHours >= 72 -> 2
            else -> 1
        }
        val dateStamp = "${afterCal.month}/${afterCal.day}"
        val results = mutableListOf<IndividualDailyCheckResult>()

        for (freshPc in party) {
            // Reload latest sheet before mutating
            val pc = CharacterRepository.loadAll(context).firstOrNull { it.id == freshPc.id } ?: freshPc
            val lv = pc.adventurerLevel().coerceAtLeast(1)

            // 1. 個別イベントまたは業務テーマ決定
            val d1 = Random.nextInt(1, 7)
            val d2 = Random.nextInt(1, 7)
            val tableKind = if (useKingsfallTable) {
                EpicTreasuryCatalog.DailyEventTableKind.KINGSFALL
            } else {
                EpicTreasuryCatalog.DailyEventTableKind.ET_GENERIC
            }

            val (evBadge, evTitle, evStory, formulaKind) = when (mode) {
                DailyActivityMode.DAILY_EVENT -> {
                    val pool = if (useKingsfallTable) {
                        EpicTreasuryCatalog.KINGSFALL_DAILY_LIFE_EVENTS_36
                    } else {
                        EpicTreasuryCatalog.DAILY_LIFE_EVENTS_36
                    }
                    val ev = pool.first { it.d1 == d1 && it.d2 == d2 }
                    listOf("${tableKind.shortTag}[${d1}-${d2}]", ev.title, ev.description, ev.goldFormulaKind)
                }
                DailyActivityMode.GENERAL_WORK -> {
                    val bestCommon = pc.commonSkills.filter { it.name.isNotBlank() && it.level > 0 }.maxByOrNull { it.level }
                    val jobName = bestCommon?.let { "『${it.name}』の仕事" } ?: "${townShort}での日雇い協力業務"
                    val jobDesc = bestCommon?.let {
                        "${townShort}の工房・店舗にて一般技能『${it.name}(Lv.${it.level})』を活かして働いた。"
                    } ?: "${townShort}の商会やギルド窓口を手伝い、汗を流して働いた。"
                    listOf("労働判定", jobName, jobDesc, "general_work")
                }
                DailyActivityMode.TRAINING_RAPPORT -> {
                    val themes = listOf(
                        "街外れの訓練場での反復稽古" to "${townShort}の訓練場で基礎動作と呼吸を徹底的に磨いた。",
                        "地元職人・先輩冒険者との情報交換" to "${townShort}の酒場や広場で地元の流儀や魔物の癖を聞き込んだ。",
                        "装備と道具の徹底手入れ" to "宿の一室で武器・防具・発動体の手入れを行い万全に整えた。",
                        "街角の困り事へのちょっとした手助け" to "${townShort}の住民の荷物運びや道案内を手伝い感謝された。"
                    )
                    val picked = themes[(d1 + d2) % themes.size]
                    listOf("鍛錬・交流", picked.first, picked.second, "training")
                }
            }

            // 2. このPC固有の個別 2d6 判定ロール！
            val (checkLabel, baseBonus, targetDc) = resolveBestCheckSpecForDaily(pc, mode, evTitle, evStory)
            val c1 = Random.nextInt(1, 7)
            val c2 = Random.nextInt(1, 7)
            val isOneZoro = c1 == 1 && c2 == 1
            val isSixZoro = c1 == 6 && c2 == 6
            val achieved = if (isOneZoro) 0 else baseBonus + c1 + c2
            val checkSuccess = isSixZoro || (!isOneZoro && achieved >= targetDc)

            // 3. 収支計算（原作ET/KF式 ＋ 個別判定成否ボーナス）
            var goldDelta = 0
            var outcomeNote: String
            when (formulaKind) {
                "contest" -> {
                    if (isSixZoro || (checkSuccess && c1 + c2 >= 9)) {
                        goldDelta = lv * 50 * durScale
                        outcomeNote = "🏆 個別判定で見事入賞！賞金 +${fmtNum(goldDelta)}G を獲得！"
                    } else if (checkSuccess) {
                        goldDelta = lv * 20 * durScale
                        outcomeNote = "✨ 健闘賞として +${fmtNum(goldDelta)}G を獲得！"
                    } else {
                        outcomeNote = "惜しくも入賞ならず、良い刺激になった。"
                    }
                }
                "entertainer" -> {
                    goldDelta = if (checkSuccess) -(lv * 30) else -(lv * 50)
                    outcomeNote = if (checkSuccess) "芸人と意気投合し気持ちよく投げ銭した（${goldDelta}G）。" else "熱中して気前よく投げ銭した（${goldDelta}G）。"
                }
                "banquet" -> {
                    goldDelta = if (checkSuccess) -(lv * 60) else -(lv * 100)
                    outcomeNote = if (checkSuccess) "顔馴染みの店で割引してもらいつつ大宴会！（${goldDelta}G）" else "飲めや歌えの大盤振る舞い！（${goldDelta}G）"
                }
                "part_time" -> {
                    val mult = if (isSixZoro) 14 else if (checkSuccess) (c1 + c2).coerceAtLeast(8) else (c1 + c2).coerceAtMost(6)
                    goldDelta = lv * 10 * mult * durScale
                    outcomeNote = if (checkSuccess) "💼 手際の良さを褒められ報酬 +${fmtNum(goldDelta)}G！" else "💼 コツコツ働いて報酬 +${fmtNum(goldDelta)}G を得た。"
                }
                "donate" -> {
                    goldDelta = -10
                    outcomeNote = if (checkSuccess) "心温まる感謝の言葉をもらい清々しい気分になった（-10G）。" else "ささやかな善意の寄付を行った（-10G）。"
                }
                "gamble" -> {
                    val netStep = when {
                        isSixZoro -> 4
                        checkSuccess -> ((achieved - targetDc) / 2 + 1).coerceIn(1, 3)
                        isOneZoro -> -3
                        else -> -((targetDc - achieved) / 2 + 1).coerceIn(1, 3)
                    }
                    goldDelta = lv * 20 * netStep
                    outcomeNote = if (goldDelta >= 0) "🎰 勝負勘が冴えて +${fmtNum(goldDelta)}G の勝ち！" else "🎰 流れを掴めず ${fmtNum(goldDelta)}G の出費…"
                }
                "goods" -> {
                    goldDelta = if (checkSuccess) -(lv * 35) else -(lv * 50)
                    outcomeNote = if (checkSuccess) "目利きが効いて良品をお得に入手！（${goldDelta}G）" else "趣味の品を買い込んだ（${goldDelta}G）。"
                }
                "kf_survey_job" -> {
                    goldDelta = (if (checkSuccess) lv * 15 else lv * 10) * durScale
                    outcomeNote = "駅調査バイト報酬 +${fmtNum(goldDelta)}G！"
                }
                "kf_fashion_buy" -> {
                    goldDelta = -(lv * 10)
                    outcomeNote = if (checkSuccess) "似合う一着を掘り出した！（${goldDelta}G）" else "最新流行の装いを購入（${goldDelta}G）。"
                }
                "kf_catch_thief" -> {
                    goldDelta = if (checkSuccess) (c1 + c2) * 10 else d1 * 10
                    outcomeNote = "迅速な捕物で謝礼 +${fmtNum(goldDelta)}G！"
                }
                "kf_pickpocket" -> {
                    if (checkSuccess) {
                        goldDelta = 0
                        outcomeNote = "🛡 個別判定に成功し、スリの手を寸前で払い除けて被害ゼロ！"
                    } else {
                        goldDelta = -(d1 * 10)
                        outcomeNote = "混雑の中で小銭を掏られてしまった（${goldDelta}G）…"
                    }
                }
                "kf_slum_kids" -> {
                    goldDelta = -(d1.coerceAtMost(5) * 10)
                    outcomeNote = "子供たちに笑顔でパンと小銭を分けた（${goldDelta}G）。"
                }
                "kf_ekiben" -> {
                    goldDelta = -((d1 % 3 + 1) * 10)
                    outcomeNote = "名物駅弁とお土産を堪能した（${goldDelta}G）。"
                }
                "general_work" -> {
                    goldDelta = when {
                        isSixZoro -> (lv * 90 + baseBonus * 25) * durScale
                        checkSuccess -> (lv * 45 + (achieved - targetDc).coerceAtLeast(0) * 15 + 30) * durScale
                        isOneZoro -> 0
                        else -> (lv * 15 + 10) * durScale
                    }
                    outcomeNote = when {
                        isSixZoro -> "🌟 評判を呼ぶ見事な仕事ぶり！特別報酬 +${fmtNum(goldDelta)}G！"
                        checkSuccess -> "✅ 順調に仕事を完遂し、報酬 +${fmtNum(goldDelta)}G を獲得！"
                        isOneZoro -> "💥 段取りで大失敗して報酬は棒に振ったが、失敗から学んだ（EXP+50）！"
                        else -> "💦 慣れない作業に苦戦しつつ日当 +${fmtNum(goldDelta)}G を受け取った。"
                    }
                }
                "training" -> {
                    goldDelta = if (isSixZoro) lv * 20 else if (checkSuccess && (d1 + d2) >= 10) lv * 10 else 0
                    outcomeNote = when {
                        isSixZoro -> "🌟 抜群の手応え！見物人や師範代から差し入れ（+${fmtNum(goldDelta)}G）も受け取った！"
                        checkSuccess -> if (goldDelta > 0) "✅ 充実した鍛錬と交流ができ、礼金 +${fmtNum(goldDelta)}G も得た！" else "✅ 狙い通りの鍛錬・情報交換ができ、次の冒険への自信を深めた。"
                        isOneZoro -> "💥 思わぬハプニングで転倒！しかし実戦に活きる教訓を得た（EXP+50）！"
                        else -> "💦 思うように集中しきれなかったが、良い気分転換にはなった。"
                    }
                }
                else -> {
                    if (isSixZoro) {
                        goldDelta = lv * 25
                        outcomeNote = "🌟 幸運な展開に恵まれ、思わぬ臨時収入 +${fmtNum(goldDelta)}G も舞い込んだ！"
                    } else if (checkSuccess) {
                        outcomeNote = "✅ 判定成功！充実したひとときを過ごし、街での評判も高まった。"
                    } else if (isOneZoro) {
                        outcomeNote = "💥 思わぬ失敗で冷や汗をかいたが、貴重な経験（EXP+50）になった！"
                    } else {
                        outcomeNote = "穏やかなオフの時間を過ごした。"
                    }
                }
            }

            val actualGoldDelta = if (goldDelta < 0) -minOf(-goldDelta, pc.money) else goldDelta
            val nextMoney = (pc.money + actualGoldDelta).coerceAtLeast(0)
            val memoLine = "[日常($dateStamp)] $evTitle [$checkLabel:$achieved/$targetDc] $outcomeNote"

            var updatedSheet = if (actualGoldDelta != 0) {
                pc.withAppendedAssetLog(
                    timestamp = CharacterRepository.nowTimestamp(),
                    source = "自動/日常判定",
                    moneyDelta = actualGoldDelta,
                    reason = "日常『$evTitle』($checkLabel)",
                    newMoney = nextMoney
                ).copy(sessionHistoryText = (pc.sessionHistoryText + "\n" + memoLine).trim())
            } else {
                pc.copy(sessionHistoryText = (pc.sessionHistoryText + "\n" + memoLine).trim())
            }
            CharacterRepository.upsert(context, updatedSheet)

            var fumbleExp = 0
            if (isOneZoro) {
                val afterFumble = CharacterRepository.recordCombatFumbleExp(
                    context,
                    updatedSheet.id,
                    "日常判定『$evTitle』($checkLabel)で1ゾロ"
                )
                if (afterFumble != null) {
                    updatedSheet = afterFumble
                    fumbleExp = 50
                }
            }

            val gTag = if (actualGoldDelta != 0) "（${if (actualGoldDelta > 0) "+$actualGoldDelta" else "$actualGoldDelta"}G）" else ""
            val expTag = if (fumbleExp > 0) "（1ゾロEXP+50）" else ""
            val judgeMark = when {
                isSixZoro -> "6ゾロ大成功"
                isOneZoro -> "1ゾロ自動失敗"
                checkSuccess -> "判定成功($achieved≧$targetDc)"
                else -> "判定失敗($achieved<$targetDc)"
            }
            RaxiaWorldRepository.appendTravelLog(
                context,
                "【日常】${pc.characterName}：『$evTitle』［$checkLabel ➔ $judgeMark］$gTag$expTag"
            )

            results.add(
                IndividualDailyCheckResult(
                    pcId = updatedSheet.id,
                    pcName = updatedSheet.characterName,
                    spriteId = PixelArtIconRenderer.resolveForCharacterSheet(updatedSheet),
                    level = lv,
                    race = updatedSheet.race,
                    eventBadge = evBadge,
                    eventTitle = evTitle,
                    eventStory = evStory,
                    checkSkillLabel = checkLabel,
                    baseBonus = baseBonus,
                    die1 = c1,
                    die2 = c2,
                    totalAchieved = achieved,
                    targetDc = targetDc,
                    isSixZoro = isSixZoro,
                    isOneZoro = isOneZoro,
                    checkSuccess = checkSuccess,
                    goldDelta = actualGoldDelta,
                    moneyAfter = nextMoney,
                    fumbleExpGained = fumbleExp,
                    outcomeNote = outcomeNote
                )
            )
        }
        return results
    }

    private fun buildIndividualDailyResultCard(ctx: Context, res: IndividualDailyCheckResult): View {
        val borderHex = when {
            res.isSixZoro -> "#FBBF24"
            res.isOneZoro -> "#FB7185"
            res.checkSuccess -> "#34D399"
            else -> "#475569"
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 12f)
                setColor(Color.parseColor("#111C2E"))
                setStroke(dp(ctx, 1), Color.parseColor(borderHex))
            }
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }

        // 上段：アバター ＋ PC名 ＋ イベント種別バッジ ＋ 収支/EXPピル
        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = ctx,
                spriteId = res.spriteId,
                sizeDp = 36,
                bgHex = "#090E1A",
                borderHex = borderHex
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 9)
            }
        )
        val nameCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        nameCol.addView(TextView(ctx).apply {
            text = "${res.pcName}（Lv.${res.level} ${res.race}）"
            textSize = 12.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        nameCol.addView(TextView(ctx).apply {
            text = "🎲 ${res.eventBadge} ｜ 『${res.eventTitle}』"
            textSize = 11.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
        })
        topRow.addView(nameCol)

        if (res.goldDelta != 0) {
            val pos = res.goldDelta > 0
            topRow.addView(makeChipPill(
                ctx,
                if (pos) "+${fmtNum(res.goldDelta)}G" else "${fmtNum(res.goldDelta)}G",
                bgHex = if (pos) "#064E3B" else "#450A0A",
                fgHex = if (pos) "#6EE7B7" else "#FCA5A5"
            ))
        }
        if (res.fumbleExpGained > 0) {
            topRow.addView(makeChipPill(ctx, "+${res.fumbleExpGained}EXP", "#4C1D95", "#DDD6FE"))
        }
        card.addView(topRow)

        // 中段：イベント本文
        card.addView(TextView(ctx).apply {
            text = res.eventStory
            textSize = 10.8f
            setLineSpacing(dpF(ctx, 1.5f), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(ctx, 5), 0, dp(ctx, 5))
        })

        // 下段：グラフィカル2Dダイス付き個別判定ボックス
        val checkBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 8f)
                setColor(Color.parseColor("#0B1324"))
                setStroke(dp(ctx, 1), Color.parseColor("#1E3A5F"))
            }
            setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5))
        }
        checkBox.addView(buildDieBadge(ctx, res.die1, res.isSixZoro, res.isOneZoro))
        checkBox.addView(buildDieBadge(ctx, res.die2, res.isSixZoro, res.isOneZoro))

        val verdictText = when {
            res.isSixZoro -> "🌟 6ゾロ自動成功！"
            res.isOneZoro -> "💥 1ゾロ自動失敗(+50EXP)"
            res.checkSuccess -> "✅ 成功 (${res.totalAchieved}≧${res.targetDc})"
            else -> "💦 失敗 (${res.totalAchieved}<${res.targetDc})"
        }
        val verdictColor = when {
            res.isSixZoro -> "#FDE047"
            res.isOneZoro -> "#FDA4AF"
            res.checkSuccess -> "#6EE7B7"
            else -> "#94A3B8"
        }
        checkBox.addView(TextView(ctx).apply {
            text = "${res.checkSkillLabel}(+${res.baseBonus}) + [${res.die1}+${res.die2}] ➔ $verdictText"
            textSize = 10.6f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(verdictColor))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(ctx, 4)
            }
        })
        card.addView(checkBox)

        card.addView(TextView(ctx).apply {
            text = res.outcomeNote
            textSize = 10.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, dp(ctx, 5), 0, 0)
        })

        return card
    }

    private fun buildDieBadge(ctx: Context, face: Int, isCrit: Boolean, isFumble: Boolean): TextView {
        val (bg, fg, stroke) = when {
            isCrit -> Triple("#422006", "#FDE047", "#F59E0B")
            isFumble -> Triple("#450A0A", "#FECACA", "#EF4444")
            else -> Triple("#1E293B", "#F8FAFC", "#64748B")
        }
        val sz = dp(ctx, 22)
        return TextView(ctx).apply {
            text = face.toString()
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor(fg))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 5f)
                setColor(Color.parseColor(bg))
                setStroke(dp(ctx, 1), Color.parseColor(stroke))
            }
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                marginEnd = dp(ctx, 3)
            }
        }
    }

    private fun makeChipPill(ctx: Context, textVal: String, bgHex: String, fgHex: String): TextView {
        return TextView(ctx).apply {
            text = textVal
            textSize = 9.8f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(fgHex))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 99f)
                setColor(Color.parseColor(bgHex))
            }
            setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(ctx, 4) }
        }
    }

    // =========================================================================
    // 2. 冒険・日常・移動・収支ログの現代的タイムラインUI
    // =========================================================================
    private fun parseRawTravelLogLine(raw: String): ParsedLogItem {
        var rest = raw.trim()
        var timestamp = ""
        if (rest.startsWith("[") && rest.contains("]")) {
            timestamp = rest.substringAfter("[").substringBefore("]")
            rest = rest.substringAfter("]").trim()
        }
        var rawTag = "記録"
        if (rest.startsWith("【") && rest.contains("】")) {
            rawTag = rest.substringAfter("【").substringBefore("】")
            rest = rest.substringAfter("】").trim()
        }

        val (icon, accent, badgeBg, bucket) = when {
            rawTag.contains("生活費(移動") -> listOf("⛺", "#34D399", "#064E3B", "travel")
            rawTag.contains("生活費") -> listOf("🏠", "#FDBA74", "#431407", "daily")
            rawTag.contains("日常") -> listOf("☀️", "#FBBF24", "#422006", "daily")
            rawTag.contains("宿泊") || rawTag.contains("酒場") || rawTag.contains("入浴") || rawTag.contains("休息") ->
                listOf("🛏", "#60A5FA", "#172554", "daily")
            rawTag.contains("魔域") || rawTag.contains("討伐") || rawTag.contains("戦闘") ->
                listOf("⚔", "#FB7185", "#4C0519", "battle")
            rawTag.contains("物語") || rawTag.contains("完結") ->
                listOf("🎭", "#C084FC", "#3B0764", "battle")
            rawTag.contains("ギルド") || rawTag.contains("依頼") || rawTag.contains("奉納") ->
                listOf("🎖", "#34D399", "#064E3B", "battle")
            else ->
                listOf("🚂", "#38BDF8", "#0C4A6E", "travel")
        }

        val deltas = mutableListOf<Pair<String, String>>()
        Regex("([+-]\\d[\\d,]*)\\s*G").findAll(raw).forEach { m ->
            val v = m.groupValues[1]
            deltas.add("${v}G" to if (v.startsWith("+")) "#6EE7B7" else "#FCA5A5")
        }
        Regex("名誉点?\\s*\\+?(\\d+)").find(raw)?.let { m ->
            deltas.add("🎖+${m.groupValues[1]}" to "#7DD3FC")
        }
        Regex("EXP\\+(\\d+)").find(raw)?.let { m ->
            deltas.add("✨+${m.groupValues[1]}EXP" to "#DDD6FE")
        }

        return ParsedLogItem(
            timestamp = timestamp,
            categoryTag = rawTag,
            icon = icon,
            accentHex = accent,
            badgeBgHex = badgeBg,
            bodyText = rest.ifBlank { raw },
            deltaChips = deltas.take(3),
            filterBucket = bucket
        )
    }

    fun buildModernLogTimelineCard(ctx: Context, rawLine: String): View {
        val item = parseRawTravelLogLine(rawLine)
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 11f)
                setColor(Color.parseColor("#111A2C"))
                setStroke(dp(ctx, 1), Color.parseColor("#22324D"))
            }
            setPadding(dp(ctx, 11), dp(ctx, 8), dp(ctx, 11), dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 6) }
        }

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = "${item.icon} ${item.categoryTag}"
            textSize = 10.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(item.accentHex))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 99f)
                setColor(Color.parseColor(item.badgeBgHex))
            }
            setPadding(dp(ctx, 8), dp(ctx, 2), dp(ctx, 8), dp(ctx, 2))
        })

        if (item.timestamp.isNotBlank()) {
            headRow.addView(TextView(ctx).apply {
                text = "🕒 ${item.timestamp}"
                textSize = 9.8f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(dp(ctx, 8), 0, 0, 0)
            })
        }
        headRow.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        item.deltaChips.forEach { (lbl, fg) ->
            headRow.addView(makeChipPill(ctx, lbl, "#1E293B", fg))
        }
        card.addView(headRow)

        card.addView(TextView(ctx).apply {
            text = item.bodyText
            textSize = 11.2f
            setLineSpacing(dpF(ctx, 1.5f), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, dp(ctx, 4), 0, 0)
        })
        return card
    }

    fun renderCompactLogPreviewInto(
        ctx: Context,
        container: LinearLayout,
        maxItems: Int = 3,
        onOpenFullLog: (() -> Unit)? = null
    ) {
        container.removeAllViews()
        val logs = RaxiaWorldRepository.loadTravelLogs(ctx)
        if (logs.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "📜 まだ記録がありません。『☀️ 日常を過ごす』や都市間移動・依頼達成を行うと、ここに現代的なタイムライン形式で記録されます。"
                textSize = 10.8f
                setLineSpacing(dpF(ctx, 1.5f), 1f)
                setTextColor(Color.parseColor("#94A3B8"))
                setBackgroundResource(R.drawable.bg_rpg_tile_card)
                setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            })
            return
        }

        logs.take(maxItems).forEach { line ->
            container.addView(buildModernLogTimelineCard(ctx, line))
        }

        if (onOpenFullLog != null && logs.size > maxItems) {
            container.addView(TextView(ctx).apply {
                text = "📜 ログ履歴をすべて見る（全${logs.size}件・フィルタ切替） ›"
                textSize = 11.2f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                setBackgroundResource(R.drawable.bg_rpg_resource_pill)
                setPadding(dp(ctx, 12), dp(ctx, 7), dp(ctx, 12), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 2) }
                setOnClickListener { onOpenFullLog() }
            })
        }
    }

    fun showModernAdventureLogBottomSheet(ctx: Context, onLogsChanged: (() -> Unit)? = null) {
        val dialog = BottomSheetDialog(ctx)
        var activeTab = 0 // 0:すべて, 1:日常・休息, 2:移動・施設, 3:戦闘・物語, 4:PC収支履歴

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dpF(ctx, 20f), dpF(ctx, 20f),
                    dpF(ctx, 20f), dpF(ctx, 20f),
                    0f, 0f, 0f, 0f
                )
                setColor(Color.parseColor("#0B1324"))
                setStroke(dp(ctx, 1), Color.parseColor("#2A4365"))
            }
            setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 16))
        }

        root.addView(View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 99f)
                setColor(Color.parseColor("#475569"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 8)
            }
        })

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        headRow.addView(TextView(ctx).apply {
            text = "📜 冒険・日常・収支タイムライン"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "✕ 閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val chipScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        val chipRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        chipScroll.addView(chipRow)
        root.addView(chipScroll)

        val listScroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (ctx.resources.displayMetrics.heightPixels * 0.62f).toInt()
            )
        }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        root.addView(listScroll)

        var renderBody: () -> Unit = {}
        renderBody = {
            chipRow.removeAllViews()
            listCol.removeAllViews()

            val allLogs = RaxiaWorldRepository.loadTravelLogs(ctx)
            val tabs = listOf(
                "すべて(${allLogs.size})",
                "☀️ 日常・休息",
                "🚂 移動・施設",
                "⚔ 戦闘・物語",
                "💰 PC収支ログ"
            )
            tabs.forEachIndexed { idx, lbl ->
                val sel = activeTab == idx
                chipRow.addView(TextView(ctx).apply {
                    text = lbl
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                    setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                    setPadding(dp(ctx, 11), dp(ctx, 6), dp(ctx, 11), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(ctx, 6) }
                    setOnClickListener {
                        activeTab = idx
                        renderBody()
                    }
                })
            }

            if (activeTab == 4) {
                val pcs = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx) }
                val merged = pcs.flatMap { pc ->
                    pc.assetLogs.takeLast(15).map { entry -> pc to entry }
                }.sortedByDescending { it.second.timestamp }

                if (merged.isEmpty()) {
                    listCol.addView(TextView(ctx).apply {
                        text = "PCの収支・経験点履歴はまだありません。"
                        textSize = 11.5f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(dp(ctx, 8), dp(ctx, 18), dp(ctx, 8), dp(ctx, 18))
                    })
                } else {
                    merged.take(40).forEach { (pc, entry) ->
                        val card = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = dpF(ctx, 11f)
                                setColor(Color.parseColor("#111A2C"))
                                setStroke(dp(ctx, 1), Color.parseColor("#22324D"))
                            }
                            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(ctx, 6) }
                        }
                        card.addView(
                            PixelArtIconRenderer.createAvatarImageView(
                                ctx, PixelArtIconRenderer.resolveForCharacterSheet(pc), 32, "#090E1A", "#38BDF8"
                            ).apply {
                                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 8)
                            }
                        )
                        val cCol = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        cCol.addView(TextView(ctx).apply {
                            text = "${pc.characterName} ｜ ${entry.source}（${entry.timestamp}）"
                            textSize = 10.2f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor("#93C5FD"))
                        })
                        cCol.addView(TextView(ctx).apply {
                            text = entry.reason.ifBlank { "資産・経験点更新" }
                            textSize = 11.3f
                            setTextColor(Color.WHITE)
                        })
                        card.addView(cCol)

                        if (entry.moneyDelta != 0) {
                            val pos = entry.moneyDelta > 0
                            card.addView(makeChipPill(
                                ctx,
                                if (pos) "+${fmtNum(entry.moneyDelta)}G" else "${fmtNum(entry.moneyDelta)}G",
                                if (pos) "#064E3B" else "#450A0A",
                                if (pos) "#6EE7B7" else "#FCA5A5"
                            ))
                        }
                        if (entry.expDelta != 0) {
                            card.addView(makeChipPill(
                                ctx,
                                "${if (entry.expDelta > 0) "+" else ""}${fmtNum(entry.expDelta)}EXP",
                                "#3B0764",
                                "#E9D5FF"
                            ))
                        }
                        listCol.addView(card)
                    }
                }
            } else {
                val filtered = allLogs.filter { raw ->
                    val p = parseRawTravelLogLine(raw)
                    when (activeTab) {
                        1 -> p.filterBucket == "daily"
                        2 -> p.filterBucket == "travel"
                        3 -> p.filterBucket == "battle"
                        else -> true
                    }
                }
                if (filtered.isEmpty()) {
                    listCol.addView(TextView(ctx).apply {
                        text = "該当するカテゴリのログはまだありません。"
                        textSize = 11.5f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(dp(ctx, 8), dp(ctx, 18), dp(ctx, 8), dp(ctx, 18))
                    })
                } else {
                    filtered.forEach { raw ->
                        listCol.addView(buildModernLogTimelineCard(ctx, raw))
                    }
                }
            }
        }

        renderBody()
        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.peekHeight = (ctx.resources.displayMetrics.heightPixels * 0.80f).toInt()
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.setOnDismissListener { onLogsChanged?.invoke() }
        dialog.show()
    }

    // =========================================================================
    // 3. 戦闘ログの現代的タイムライン・ボトムシート（生テキスト羅列を刷新）
    // =========================================================================
    fun showModernCombatLogBottomSheet(ctx: Context, engine: BasicCombatEngine) {
        val dialog = BottomSheetDialog(ctx)
        var filterMode = 0 // 0:アクションカード一覧, 1:攻撃・ダメージ, 2:判定・バフ・移動, 3:詳細行タイムライン

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(
                    dpF(ctx, 20f), dpF(ctx, 20f),
                    dpF(ctx, 20f), dpF(ctx, 20f),
                    0f, 0f, 0f, 0f
                )
                setColor(Color.parseColor("#0B1324"))
                setStroke(dp(ctx, 1), Color.parseColor("#2A4365"))
            }
            setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 16))
        }

        root.addView(View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 99f)
                setColor(Color.parseColor("#475569"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 8)
            }
        })

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        headRow.addView(TextView(ctx).apply {
            text = "📜 バトルログ・タイムライン（第${engine.round}R ｜ ${engine.phase.label}）"
            textSize = 14.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "✕ 閉じる"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val chipRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 8) }
        }
        root.addView(chipRow)

        val listScroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (ctx.resources.displayMetrics.heightPixels * 0.64f).toInt()
            )
        }
        val listCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        root.addView(listScroll)

        val allCards = CombatResolutionUiHelper.parseAllActionCardsFromLogs(engine.logs, engine.units)

        var renderCombatLog: () -> Unit = {}
        renderCombatLog = {
            chipRow.removeAllViews()
            listCol.removeAllViews()

            val tabs = listOf("すべて", "💥 攻防・回復", "🎲 判定・移動", "📋 全行詳細")
            tabs.forEachIndexed { idx, lbl ->
                val sel = filterMode == idx
                chipRow.addView(TextView(ctx).apply {
                    text = lbl
                    textSize = 10.6f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                    setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                    setPadding(dp(ctx, 4), dp(ctx, 6), dp(ctx, 4), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < tabs.lastIndex) marginEnd = dp(ctx, 4)
                    }
                    setOnClickListener {
                        filterMode = idx
                        renderCombatLog()
                    }
                })
            }

            if (filterMode == 3) {
                // 全行詳細モードでも単なる生テキストではなくラウンド見出しや成否色分けされたモダン行で表示
                if (engine.logs.isEmpty()) {
                    listCol.addView(TextView(ctx).apply {
                        text = "戦闘ログはまだありません。"
                        textSize = 11.5f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(dp(ctx, 8), dp(ctx, 16), dp(ctx, 8), dp(ctx, 16))
                    })
                } else {
                    engine.logs.forEach { line ->
                        val trimmed = line.trim()
                        if (trimmed.isBlank()) return@forEach
                        val isRoundHeader = trimmed.startsWith("===") || trimmed.startsWith("--- 【") || trimmed.startsWith("【")
                        val fg = when {
                            isRoundHeader -> "#FDE047"
                            trimmed.contains("撃破") || trimmed.contains("ダメージ") -> "#FCA5A5"
                            trimmed.contains("回復") || trimmed.contains("先攻") || trimmed.contains("成功") -> "#6EE7B7"
                            trimmed.contains("回避") || trimmed.contains("移動") -> "#7DD3FC"
                            else -> "#CBD5E1"
                        }
                        listCol.addView(TextView(ctx).apply {
                            text = trimmed
                            textSize = if (isRoundHeader) 11.5f else 10.6f
                            setTypeface(null, if (isRoundHeader) Typeface.BOLD else Typeface.NORMAL)
                            setTextColor(Color.parseColor(fg))
                            if (isRoundHeader) {
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.RECTANGLE
                                    cornerRadius = dpF(ctx, 7f)
                                    setColor(Color.parseColor("#1E293B"))
                                }
                                setPadding(dp(ctx, 9), dp(ctx, 5), dp(ctx, 9), dp(ctx, 5))
                            } else {
                                setPadding(dp(ctx, if (line.startsWith("  ")) 14 else 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
                            }
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(ctx, if (isRoundHeader) 5 else 2) }
                        })
                    }
                }
            } else {
                val cards = when (filterMode) {
                    1 -> allCards.filter { it.outcomeTone in setOf("damage", "defeat", "heal", "evade") }
                    2 -> allCards.filter { it.outcomeTone in setOf("move", "buff", "warn") }
                    else -> allCards
                }.asReversed() // 最新アクションを最上段に表示

                if (cards.isEmpty()) {
                    listCol.addView(TextView(ctx).apply {
                        text = "該当する戦闘アクションログはまだありません（「📋 全行詳細」で編成ログ等も確認できます）。"
                        textSize = 11.3f
                        setTextColor(Color.parseColor("#94A3B8"))
                        setPadding(dp(ctx, 8), dp(ctx, 18), dp(ctx, 8), dp(ctx, 18))
                    })
                } else {
                    cards.forEach { c ->
                        listCol.addView(buildModernCombatActionLogCard(ctx, c))
                    }
                }
            }
        }

        renderCombatLog()
        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.peekHeight = (ctx.resources.displayMetrics.heightPixels * 0.80f).toInt()
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()
    }

    private fun buildModernCombatActionLogCard(
        ctx: Context,
        item: CombatResolutionUiHelper.CombatActionSummaryCard
    ): View {
        val (toneBg, toneBorder, toneText) = when (item.outcomeTone) {
            "defeat" -> Triple("#2E1020", "#FB7185", "#FFE4E6")
            "damage" -> Triple("#241419", "#F87171", "#FECACA")
            "heal" -> Triple("#0D2B22", "#34D399", "#A7F3D0")
            "evade" -> Triple("#112338", "#38BDF8", "#BAE6FD")
            "move" -> Triple("#112533", "#22D3EE", "#CFFAFE")
            "warn" -> Triple("#2A1E10", "#F59E0B", "#FDE68A")
            else -> Triple("#131D30", "#334155", "#E2E8F0")
        }

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 11f)
                setColor(Color.parseColor("#111928"))
                setStroke(dp(ctx, 1), Color.parseColor(toneBorder))
            }
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 7) }
        }

        val r1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        r1.addView(
            PixelArtIconRenderer.createAvatarImageView(ctx, item.actorSpriteId, 30, "#090E1A", toneBorder).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 8)
            }
        )
        r1.addView(TextView(ctx).apply {
            text = item.headline
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        card.addView(r1)

        if (item.diceRolls.isNotEmpty()) {
            val dRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(ctx, 5), 0, 0)
            }
            item.diceRolls.forEach { dr ->
                val lineBox = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(ctx, 2), 0, dp(ctx, 2))
                }
                dr.dice.take(4).forEach { face ->
                    lineBox.addView(buildDieBadge(ctx, face, dr.isCriticalOrSixZoro, dr.isFumble))
                }
                lineBox.addView(TextView(ctx).apply {
                    text = "${dr.label}: ${dr.detailText}"
                    textSize = 10.2f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = dp(ctx, 4)
                    }
                })
                dRow.addView(lineBox)
            }
            card.addView(dRow)
        }

        if (item.triggeredEffects.isNotEmpty()) {
            card.addView(TextView(ctx).apply {
                text = item.triggeredEffects.joinToString("  ")
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(0, dp(ctx, 4), 0, 0)
            })
        }

        card.addView(TextView(ctx).apply {
            text = item.outcomeSummary
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(toneText))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 7f)
                setColor(Color.parseColor(toneBg))
            }
            setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 5) }
        })

        return card
    }
}
