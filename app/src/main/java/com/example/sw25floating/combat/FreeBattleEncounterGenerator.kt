package com.example.sw25floating.combat

import android.app.Activity
import android.content.Context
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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.sw25floating.R
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 1. フリー戦闘モード選択＆パーティ平均レベル算出による難易度別・自動敵編成＆前線/後方自動配置エンジン
 * 2. 現代的なスマホRPGデザインの「敵魔物選択・追加」ボトムシートUI（検索・適正Lv帯・分類・出現数ステッパー・タイプ別配置バッジ）
 */
object FreeBattleEncounterGenerator {

    enum class EncounterDifficulty(
        val icon: String,
        val title: String,
        val badgeText: String,
        val bgHex: String,
        val borderHex: String,
        val accentHex: String
    ) {
        EASY("🟢", "小手調べ（軽度）", "平均Lv-1〜同Lv", "#0D2620", "#10B981", "#6EE7B7"),
        STANDARD("🔵", "標準遭遇（適正）", "平均Lv〜+1（前衛＋後衛）", "#10253F", "#38BDF8", "#BAE6FD"),
        HARD("🟠", "強敵遭遇（難関）", "平均Lv+1〜+2＋剣のかけら", "#2C1E0E", "#F59E0B", "#FDE68A"),
        DEADLY("🔴", "死闘・ボス級（高難度）", "平均Lv+2〜+3ボス編成", "#31121B", "#F43F5E", "#FECDD3")
    }

    data class PartyLevelMetrics(
        val partySize: Int,
        val avgLevel: Double,
        val baseLevel: Int,
        val minLevel: Int,
        val maxLevel: Int
    ) {
        fun formattedAvg(): String = String.format(Locale.JAPAN, "%.1f", avgLevel)
    }

    data class SpawnEntry(
        val monster: MasterMonster,
        val count: Int,
        val swordShards: Int
    )

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpF(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun computePartyMetrics(engine: BasicCombatEngine): PartyLevelMetrics {
        val pcs = engine.allies().filter { it.companionType.isBlank() }.ifEmpty { engine.allies() }
        if (pcs.isEmpty()) {
            return PartyLevelMetrics(partySize = 4, avgLevel = 2.0, baseLevel = 2, minLevel = 2, maxLevel = 2)
        }
        val lvs = pcs.map { it.level.coerceAtLeast(1) }
        val avg = lvs.average()
        val base = avg.roundToInt().coerceIn(1, 16)
        return PartyLevelMetrics(
            partySize = pcs.size,
            avgLevel = avg,
            baseLevel = base,
            minLevel = lvs.minOrNull() ?: base,
            maxLevel = lvs.maxOrNull() ?: base
        )
    }

    /**
     * パーティ平均レベルと選択難易度・系統テーマからバランスの良い敵部隊（合計2〜4体でスクロールなし視認可能）を自動編成する
     */
    fun generateEncounterForDifficulty(
        db: Sw25Database,
        metrics: PartyLevelMetrics,
        difficulty: EncounterDifficulty,
        categoryTheme: String = ""
    ): List<SpawnEntry> {
        val base = metrics.baseLevel
        val pSize = metrics.partySize.coerceIn(1, 6)

        val (minLv, maxLv, leaderLvMin, leaderLvMax) = when (difficulty) {
            EncounterDifficulty.EASY -> listOf(max(1, base - 1), max(1, base), max(1, base - 1), max(1, base))
            EncounterDifficulty.STANDARD -> listOf(max(1, base), min(17, base + 1), max(1, base), min(17, base + 1))
            EncounterDifficulty.HARD -> listOf(max(1, base), min(17, base + 1), min(17, base + 1), min(18, base + 2))
            EncounterDifficulty.DEADLY -> listOf(max(1, base), min(17, base + 2), min(18, base + 2), min(20, base + 3))
        }

        val allPool = try {
            db.searchMonsters(minLv = max(1, minLv - 1), maxLv = min(20, leaderLvMax + 1), includeDetails = true)
        } catch (_: Exception) {
            emptyList()
        }
        if (allPool.isEmpty()) return emptyList()

        // テーマ絞り込み（未指定の場合はこのレベル帯に豊富な系統から一体感のある編成を選ぶ）
        val themedPool = if (categoryTheme.isNotBlank()) {
            val sub = when (categoryTheme) {
                "魔動機・魔法生物" -> allPool.filter { it.category in setOf("魔動機", "魔法生物") }
                "動物・幻獣・植物" -> allPool.filter { it.category in setOf("動物", "幻獣", "植物") }
                else -> allPool.filter { it.category == categoryTheme }
            }
            sub.ifEmpty { allPool }
        } else {
            val factionGroups = listOf(
                setOf("蛮族", "動物", "幻獣"),
                setOf("アンデッド", "魔法生物"),
                setOf("魔動機", "魔法生物"),
                setOf("魔神"),
                setOf("動物", "植物", "幻獣", "妖精")
            ).map { cats -> allPool.filter { it.category in cats } }
                .filter { grp -> grp.count { it.level in minLv..leaderLvMax } >= 2 }
            if (factionGroups.isNotEmpty()) factionGroups[Random.nextInt(factionGroups.size)] else allPool
        }

        fun pickFrom(pool: List<MasterMonster>, lo: Int, hi: Int, wantBackline: Boolean? = null, preferMultiPart: Boolean = false): MasterMonster {
            var cands = pool.filter { it.level in lo..hi }
            if (cands.isEmpty()) cands = allPool.filter { it.level in lo..hi }
            if (cands.isEmpty()) cands = pool.sortedBy { kotlin.math.abs(it.level - ((lo + hi) / 2)) }.take(8)
            if (wantBackline != null) {
                val roleFiltered = cands.filter { MonsterAiEngine.classifyTacticalRole(it).prefersBackline == wantBackline }
                if (roleFiltered.isNotEmpty()) cands = roleFiltered
            }
            if (preferMultiPart) {
                val multi = cands.filter { it.parts.sumOf { p -> p.partCount.coerceAtLeast(1) } >= 2 }
                if (multi.isNotEmpty()) cands = multi
            }
            return cands[Random.nextInt(cands.size)]
        }

        // 4体までがスクロールなしで一望できるよう、合計敵ユニット数を最大4体以内に美しく収める
        return when (difficulty) {
            EncounterDifficulty.EASY -> {
                val totalCnt = pSize.coerceIn(2, 3)
                val frontMon = pickFrom(themedPool, minLv, maxLv, wantBackline = false)
                if (totalCnt >= 3 && Random.nextBoolean()) {
                    val backMon = pickFrom(themedPool, minLv, maxLv, wantBackline = true)
                    if (backMon.id != frontMon.id) {
                        listOf(SpawnEntry(frontMon, 2, 0), SpawnEntry(backMon, 1, 0))
                    } else {
                        listOf(SpawnEntry(frontMon, totalCnt, 0))
                    }
                } else {
                    listOf(SpawnEntry(frontMon, totalCnt, 0))
                }
            }

            EncounterDifficulty.STANDARD -> {
                val totalCnt = pSize.coerceIn(2, 4)
                val frontCnt = if (totalCnt <= 2) 1 else 2
                val backCnt = totalCnt - frontCnt
                val frontMon = pickFrom(themedPool, minLv, maxLv, wantBackline = false)
                val backMon = pickFrom(themedPool, minLv, maxLv, wantBackline = true)
                if (backMon.id == frontMon.id) {
                    listOf(SpawnEntry(frontMon, totalCnt, 0))
                } else {
                    listOf(
                        SpawnEntry(frontMon, frontCnt, 0),
                        SpawnEntry(backMon, backCnt, 0)
                    )
                }
            }

            EncounterDifficulty.HARD -> {
                val leader = pickFrom(themedPool, leaderLvMin, leaderLvMax, wantBackline = null)
                val leaderIsBack = MonsterAiEngine.classifyTacticalRole(leader).prefersBackline
                val shards = (leader.level * 3).coerceIn(3, 30)
                val escortCnt = (pSize - 1).coerceIn(1, 3)
                // リーダーが後衛型なら護衛は必ず前衛型、リーダーが前衛型なら護衛に後衛支援を混ぜる
                val escort = pickFrom(themedPool, minLv, maxLv, wantBackline = !leaderIsBack)
                listOf(
                    SpawnEntry(leader, 1, shards),
                    SpawnEntry(escort, escortCnt, 0)
                )
            }

            EncounterDifficulty.DEADLY -> {
                val boss = pickFrom(themedPool, leaderLvMin, leaderLvMax, wantBackline = null, preferMultiPart = true)
                val bossParts = boss.parts.sumOf { it.partCount.coerceAtLeast(1) }
                val shards = (boss.level * 5).coerceIn(5, 50)
                if (bossParts >= 3) {
                    // 3部位以上の大型ボスはボス1体＋後衛支援1体（または単体ボス）で圧巻の構図に
                    val support = pickFrom(themedPool, minLv, maxLv, wantBackline = true)
                    if (pSize >= 3 && support.id != boss.id) {
                        listOf(SpawnEntry(boss, 1, shards), SpawnEntry(support, 1, 0))
                    } else {
                        listOf(SpawnEntry(boss, 1, shards))
                    }
                } else {
                    val bossIsBack = MonsterAiEngine.classifyTacticalRole(boss).prefersBackline
                    val guardCnt = if (pSize >= 4) 2 else 1
                    val guard = pickFrom(themedPool, minLv, maxLv, wantBackline = if (bossIsBack) false else true)
                    listOf(
                        SpawnEntry(boss, 1, shards),
                        SpawnEntry(guard, guardCnt, 0)
                    )
                }
            }
        }
    }

    /**
     * フリー戦闘開始時（または「🎲 難易度配置」押下時）のモード＆難易度選択ボトムシート
     * - パーティ平均レベルを自動算出し、4段階の難易度別自動配置 または 自分で敵魔物を選ぶ画面へ分岐
     */
    fun showFreeBattleSetupBottomSheet(
        activity: Activity,
        db: Sw25Database,
        engine: BasicCombatEngine,
        onApplied: () -> Unit,
        onOpenCustomEnemyPicker: () -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val metrics = computePartyMetrics(engine)
        var selectedTheme = "" // "" = お任せ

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
            ).apply { bottomMargin = dp(activity, 8) }
        }
        headRow.addView(TextView(activity).apply {
            text = "⚔ フリー戦闘：敵の編成方法を選択"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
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

        // パーティ平均レベル算出バナー
        root.addView(TextView(activity).apply {
            text = "🛡 出撃パーティ ${metrics.partySize}名 ｜ 平均レベル Lv.${metrics.formattedAvg()}（Lv.${metrics.minLevel}〜${metrics.maxLevel}）\n敵のタイプ（近接前衛／射撃・魔法後衛）を判定して前線・後方へ自動配置します。"
            textSize = 11.2f
            setLineSpacing(dpF(activity, 2f), 1f)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(activity, 10f)
                setColor(Color.parseColor("#10223B"))
                setStroke(dp(activity, 1), Color.parseColor("#38BDF8"))
            }
            setPadding(dp(activity, 11), dp(activity, 8), dp(activity, 11), dp(activity, 8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 10) }
        })

        // 敵系統テーマチップ（任意）
        val themeScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 8) }
        }
        val themeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        themeScroll.addView(themeRow)
        root.addView(themeScroll)

        val themes = listOf(
            "" to "🎲 系統お任せ",
            "蛮族" to "👹 蛮族部隊",
            "アンデッド" to "💀 アンデッド",
            "魔動機・魔法生物" to "⚙ 魔動機・魔法生物",
            "動物・幻獣・植物" to "🐺 動物・幻獣・植物",
            "魔神" to "😈 魔神"
        )
        fun refreshThemes() {
            themeRow.removeAllViews()
            themes.forEach { (key, lbl) ->
                val sel = selectedTheme == key
                themeRow.addView(TextView(activity).apply {
                    text = lbl
                    textSize = 10.8f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                    setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                    setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(activity, 5) }
                    setOnClickListener {
                        selectedTheme = key
                        refreshThemes()
                    }
                })
            }
        }
        refreshThemes()

        // 1. 自分で敵魔物を選ぶボタン（最上段または明快な選択肢）
        val customBtn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            minimumHeight = dp(activity, 52)
            background = StyledChoiceDialog.buildSelectableCardDrawable(
                activity, "#16253D", "#22385C", "#7DD3FC", cornerDp = 12, strokeWidthDp = 1
            )
            setPadding(dp(activity, 13), dp(activity, 10), dp(activity, 12), dp(activity, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 10) }
            setOnClickListener {
                dialog.dismiss()
                onOpenCustomEnemyPicker()
            }
        }
        customBtn.addView(TextView(activity).apply {
            text = "🎯 自分で敵魔物を検索・選択して配置する"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        customBtn.addView(TextView(activity).apply {
            text = "図鑑一覧 ›"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
        })
        root.addView(customBtn)

        root.addView(TextView(activity).apply {
            text = "🎲 難易度を選んで敵を自動編成・配置（平均Lv.${metrics.formattedAvg()} から算出）"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(activity, 2), 0, dp(activity, 2), dp(activity, 6))
        })

        // 2. 4段階の難易度カード
        val base = metrics.baseLevel
        EncounterDifficulty.values().forEach { diff ->
            val lvPreview = when (diff) {
                EncounterDifficulty.EASY -> "目安 Lv.${max(1, base - 1)}〜${base}"
                EncounterDifficulty.STANDARD -> "目安 Lv.${base}〜${min(17, base + 1)}"
                EncounterDifficulty.HARD -> "目安 Lv.${base}〜${min(18, base + 2)}（頭領かけら有）"
                EncounterDifficulty.DEADLY -> "目安 Lv.${min(18, base + 2)}〜${min(20, base + 3)}（ボスかけら有）"
            }
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                minimumHeight = dp(activity, 54)
                background = StyledChoiceDialog.buildSelectableCardDrawable(
                    activity, diff.bgHex, "#1E293B", diff.borderHex, cornerDp = 12, strokeWidthDp = 1
                )
                setPadding(dp(activity, 13), dp(activity, 9), dp(activity, 12), dp(activity, 9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(activity, 7) }
                setOnClickListener {
                    val spawns = generateEncounterForDifficulty(db, metrics, diff, selectedTheme)
                    if (spawns.isEmpty()) {
                        Toast.makeText(activity, "条件に合う魔物データが見つかりませんでした", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    // 既存の敵のみクリアし、新しい難易度編成をタイプ別配置で投入
                    engine.units.removeAll { !it.isAlly }
                    for (sp in spawns) {
                        engine.addEnemyFromMonster(sp.monster, sp.count, sp.swordShards)
                    }
                    engine.rebalanceEnemyZonesForSetup()
                    val frontN = engine.enemies().count { it.area == BasicArea.FRONTLINE }
                    val backN = engine.enemies().count { it.area == BasicArea.ENEMY_BACK }
                    val rosterDesc = spawns.joinToString("、") {
                        "Lv.${it.monster.level} ${it.monster.name}×${it.count}" +
                            if (it.swordShards > 0) "(かけら${it.swordShards})" else ""
                    }
                    engine.log("🎲 【${diff.title}】（パーティ平均Lv.${metrics.formattedAvg()}算出）：$rosterDesc を配置しました（前線:${frontN}体 / 後方:${backN}体）。")
                    dialog.dismiss()
                    onApplied()
                }
            }
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(activity).apply {
                text = "${diff.icon} ${diff.title}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            col.addView(TextView(activity).apply {
                text = "$lvPreview ｜ ${diff.badgeText}"
                textSize = 10.6f
                setTextColor(Color.parseColor(diff.accentHex))
            })
            row.addView(col)
            row.addView(TextView(activity).apply {
                text = "配置 ›"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(diff.accentHex))
            })
            root.addView(row)
        }

        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.peekHeight = (activity.resources.displayMetrics.heightPixels * 0.85f).toInt()
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()
    }

    // =========================================================================
    // 2. 現代的な「敵魔物選択・追加」ボトムシートUI（旧AlertDialog＋生テキスト欄を完全刷新）
    // =========================================================================
    fun showModernAddEnemyBottomSheet(
        activity: Activity,
        db: Sw25Database,
        engine: BasicCombatEngine,
        onRosterChanged: () -> Unit,
        onSwitchToDifficultyAuto: (() -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val metrics = computePartyMetrics(engine)
        val recMin = max(1, metrics.baseLevel - 1)
        val recMax = min(20, metrics.baseLevel + 2)

        var searchQuery = ""
        var selectedLvBand = 0 // 0:適正, 1:全Lv, 2:Lv1-3, 3:Lv4-6, 4:Lv7-10, 5:Lv11-15, 6:Lv16+
        var selectedCategory = "" // "" = 全分類
        var spawnCount = 1
        var swordShards = 0
        var placementMode = 0 // 0:タイプ自動判定, 1:前線固定, 2:後方固定

        val allMonstersCache: List<MasterMonster> = try {
            db.searchMonsters(minLv = 1, maxLv = 25, includeDetails = true)
        } catch (_: Exception) {
            emptyList()
        }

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
            setPadding(dp(activity, 13), dp(activity, 9), dp(activity, 13), dp(activity, 14))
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
                bottomMargin = dp(activity, 7)
            }
        })

        // ヘッダー行：タイトル ＋ 難易度お任せ切替ピル ＋ 完了ボタン
        val headRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 7) }
        }
        val tvSheetTitle = TextView(activity).apply {
            textSize = 14.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun updateRosterHeader() {
            val eCnt = engine.enemies().size
            tvSheetTitle.text = "👾 敵魔物を選択（現在 敵${eCnt}体）"
        }
        updateRosterHeader()
        headRow.addView(tvSheetTitle)

        if (onSwitchToDifficultyAuto != null) {
            headRow.addView(TextView(activity).apply {
                text = "🎲 難易度お任せ"
                textSize = 10.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                setBackgroundResource(R.drawable.bg_rpg_resource_pill)
                setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(activity, 6) }
                setOnClickListener {
                    dialog.dismiss()
                    onSwitchToDifficultyAuto()
                }
            })
        }

        headRow.addView(TextView(activity).apply {
            text = "✓ 完了"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(activity, 99f)
                setColor(Color.parseColor("#38BDF8"))
            }
            setPadding(dp(activity, 12), dp(activity, 5), dp(activity, 12), dp(activity, 5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        // 検索バー
        val searchBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(activity, 10), dp(activity, 3), dp(activity, 8), dp(activity, 3))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 38)
            ).apply { bottomMargin = dp(activity, 6) }
        }
        val etSearch = EditText(activity).apply {
            hint = "🔍 魔物名・分類・特殊能力で検索..."
            textSize = 12.2f
            isSingleLine = true
            background = null
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnClearQuery = TextView(activity).apply {
            text = "✕"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(activity, 6), dp(activity, 2), dp(activity, 4), dp(activity, 2))
            visibility = View.GONE
            setOnClickListener { etSearch.setText("") }
        }
        searchBox.addView(etSearch)
        searchBox.addView(btnClearQuery)
        root.addView(searchBox)

        // レベル帯チップ行
        val lvScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 5) }
        }
        val lvRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        lvScroll.addView(lvRow)
        root.addView(lvScroll)

        // 分類チップ行
        val catScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 6) }
        }
        val catRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        catScroll.addView(catRow)
        root.addView(catScroll)

        // 出現数・剣のかけら・配置モードのステッパーバー（意味不明な生数字入力を排除）
        val configBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(activity, 10f)
                setColor(Color.parseColor("#111C2E"))
                setStroke(dp(activity, 1), Color.parseColor("#243654"))
            }
            setPadding(dp(activity, 9), dp(activity, 6), dp(activity, 9), dp(activity, 6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 7) }
        }

        val tvCountVal = TextView(activity).apply {
            text = "1体"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(activity, 6), 0, dp(activity, 6), 0)
        }
        val tvShardsVal = TextView(activity).apply {
            text = "0個"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE68A"))
            setPadding(dp(activity, 6), 0, dp(activity, 6), 0)
        }
        val tvPlaceMode = TextView(activity).apply {
            text = "配置:自動"
            textSize = 10.6f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
            setBackgroundResource(R.drawable.bg_rpg_resource_pill)
            setPadding(dp(activity, 8), dp(activity, 5), dp(activity, 8), dp(activity, 5))
        }

        fun makeMiniStepBtn(lbl: String, onClick: () -> Unit): TextView = TextView(activity).apply {
            text = lbl
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_stepper_btn)
            val sz = dp(activity, 26)
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            setOnClickListener { onClick() }
        }

        configBar.addView(TextView(activity).apply {
            text = "数:"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, dp(activity, 3), 0)
        })
        configBar.addView(makeMiniStepBtn("－") {
            if (spawnCount > 1) {
                spawnCount -= 1
                tvCountVal.text = "${spawnCount}体"
            }
        })
        configBar.addView(tvCountVal)
        configBar.addView(makeMiniStepBtn("＋") {
            if (spawnCount < 8) {
                spawnCount += 1
                tvCountVal.text = "${spawnCount}体"
            }
        })

        configBar.addView(TextView(activity).apply {
            text = "  🗡かけら:"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(activity, 4), 0, dp(activity, 3), 0)
        })
        configBar.addView(makeMiniStepBtn("－") {
            if (swordShards > 0) {
                swordShards = (swordShards - 1).coerceAtLeast(0)
                tvShardsVal.text = "${swordShards}個"
            }
        })
        configBar.addView(tvShardsVal)
        configBar.addView(makeMiniStepBtn("＋") {
            if (swordShards < 30) {
                swordShards += 1
                tvShardsVal.text = "${swordShards}個"
            }
        })

        configBar.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        val placeLabels = listOf("配置:自動", "配置:前線", "配置:後方")
        tvPlaceMode.setOnClickListener {
            placementMode = (placementMode + 1) % 3
            tvPlaceMode.text = placeLabels[placementMode]
        }
        configBar.addView(tvPlaceMode)
        root.addView(configBar)

        val tvMatchCount = TextView(activity).apply {
            textSize = 10.3f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(activity, 2), 0, dp(activity, 2), dp(activity, 4))
        }
        root.addView(tvMatchCount)

        // 魔物カード一覧スクロール領域
        val listScroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (activity.resources.displayMetrics.heightPixels * 0.50f).toInt()
            )
        }
        val listCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listCol)
        root.addView(listScroll)

        var renderFilterAndList: () -> Unit = {}

        val lvBands = listOf(
            "🎯 適正(Lv$recMin〜$recMax)",
            "全Lv",
            "Lv1〜3",
            "Lv4〜6",
            "Lv7〜10",
            "Lv11〜15",
            "Lv16+"
        )
        val categories = listOf(
            "" to "全分類",
            "蛮族" to "蛮族",
            "動物" to "動物",
            "植物" to "植物",
            "アンデッド" to "アンデッド",
            "魔法生物" to "魔法生物",
            "魔動機" to "魔動機",
            "幻獣" to "幻獣",
            "妖精" to "妖精",
            "魔神" to "魔神",
            "人族" to "人族"
        )

        renderFilterAndList = {
            lvRow.removeAllViews()
            lvBands.forEachIndexed { idx, lbl ->
                val sel = selectedLvBand == idx
                lvRow.addView(TextView(activity).apply {
                    text = lbl
                    textSize = 10.6f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#94A3B8"))
                    setBackgroundResource(if (sel) R.drawable.bg_tab_active else R.drawable.bg_stat_cell)
                    setPadding(dp(activity, 9), dp(activity, 5), dp(activity, 9), dp(activity, 5))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(activity, 4) }
                    setOnClickListener {
                        selectedLvBand = idx
                        renderFilterAndList()
                    }
                })
            }

            catRow.removeAllViews()
            categories.forEach { (catKey, catLbl) ->
                val sel = selectedCategory == catKey
                catRow.addView(TextView(activity).apply {
                    text = catLbl
                    textSize = 10.4f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#0F172A" else "#CBD5E1"))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(activity, 99f)
                        setColor(Color.parseColor(if (sel) "#38BDF8" else "#1E293B"))
                    }
                    setPadding(dp(activity, 9), dp(activity, 4), dp(activity, 9), dp(activity, 4))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(activity, 4) }
                    setOnClickListener {
                        selectedCategory = catKey
                        renderFilterAndList()
                    }
                })
            }

            val q = searchQuery.trim().lowercase()
            val filtered = allMonstersCache.filter { m ->
                // 検索語がある場合はレベル帯を跨いでもヒットしやすくし、未入力時は選択レベル帯を厳密適用
                val lvMatch = when {
                    q.isNotBlank() && selectedLvBand == 0 -> true
                    selectedLvBand == 0 -> m.level in recMin..recMax
                    selectedLvBand == 1 -> true
                    selectedLvBand == 2 -> m.level in 1..3
                    selectedLvBand == 3 -> m.level in 4..6
                    selectedLvBand == 4 -> m.level in 7..10
                    selectedLvBand == 5 -> m.level in 11..15
                    else -> m.level >= 16
                }
                if (!lvMatch) return@filter false
                if (selectedCategory.isNotBlank() && m.category != selectedCategory) return@filter false
                if (q.isNotBlank()) {
                    val inName = m.name.lowercase().contains(q) || m.category.lowercase().contains(q)
                    val inAb = m.abilities.any { it.name.lowercase().contains(q) || it.description.lowercase().contains(q) }
                    if (!inName && !inAb) return@filter false
                }
                true
            }.sortedWith(compareBy<MasterMonster> { it.level }.thenBy { it.category }.thenBy { it.name })

            tvMatchCount.text = "該当魔物 ${filtered.size}種（上位60件を表示 ｜ パーティ平均Lv.${metrics.formattedAvg()}）"
            listCol.removeAllViews()

            if (filtered.isEmpty()) {
                listCol.addView(TextView(activity).apply {
                    text = "条件に一致する魔物が見つかりません。レベル帯を「全Lv」に切り替えるか検索語を変更してください。"
                    textSize = 11.3f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(activity, 8), dp(activity, 18), dp(activity, 8), dp(activity, 18))
                })
            } else {
                filtered.take(60).forEach { mon ->
                    listCol.addView(
                        buildModernMonsterPickerCard(
                            activity = activity,
                            monster = mon,
                            partyBaseLv = metrics.baseLevel
                        ) {
                            val overrideArea = when (placementMode) {
                                1 -> BasicArea.FRONTLINE
                                2 -> BasicArea.ENEMY_BACK
                                else -> null
                            }
                            fun commitAdd(skyStacks: Int) {
                                engine.addEnemyFromMonster(
                                    monster = mon,
                                    count = spawnCount,
                                    swordShards = swordShards,
                                    skyAdaptedStacks = skyStacks,
                                    overrideArea = overrideArea
                                )
                                if (overrideArea == null) {
                                    engine.rebalanceEnemyZonesForSetup()
                                }
                                val role = MonsterAiEngine.classifyTacticalRole(mon)
                                val areaNote = overrideArea?.label ?: if (role.prefersBackline) "後方優先" else "前線優先"
                                engine.log(
                                    "敵追加: Lv.${mon.level} ${mon.name} ×${spawnCount}体［${role.label} / $areaNote］" +
                                        (if (skyStacks > 0) "［適空種×$skyStacks］" else "") +
                                        (if (swordShards > 0) "（剣のかけら${swordShards}個）" else "")
                                )
                                updateRosterHeader()
                                onRosterChanged()
                                Toast.makeText(
                                    activity,
                                    "＋ ${mon.name} ×${spawnCount}体 を追加しました（計${engine.enemies().size}体）",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            commitAdd(0)
                        }
                    )
                }
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString().orEmpty()
                btnClearQuery.visibility = if (searchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                renderFilterAndList()
            }
        })

        renderFilterAndList()
        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.peekHeight = (activity.resources.displayMetrics.heightPixels * 0.88f).toInt()
                behavior.skipCollapsed = true
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
        }
        dialog.show()
    }

    private fun buildModernMonsterPickerCard(
        activity: Context,
        monster: MasterMonster,
        partyBaseLv: Int,
        onAddClicked: () -> Unit
    ): View {
        val role = MonsterAiEngine.classifyTacticalRole(monster)
        val totalParts = monster.parts.sumOf { it.partCount.coerceAtLeast(1) }.coerceAtLeast(1)
        val core = monster.parts.firstOrNull { it.isCore } ?: monster.parts.firstOrNull()
        val lvDiff = monster.level - partyBaseLv
        val lvBgHex = when {
            lvDiff <= -1 -> "#064E3B"
            lvDiff in 0..1 -> "#1E3A8A"
            lvDiff == 2 -> "#78350F"
            else -> "#7F1D1D"
        }

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(activity, 11f)
                setColor(Color.parseColor("#111C2E"))
                setStroke(dp(activity, 1), Color.parseColor("#253754"))
            }
            setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(activity, 6) }
        }

        // 左：レベルバッジ
        card.addView(TextView(activity).apply {
            text = "Lv\n${monster.level}"
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(activity, 9f)
                setColor(Color.parseColor(lvBgHex))
                setStroke(dp(activity, 1), Color.parseColor("#475569"))
            }
            val w = dp(activity, 38)
            val h = dp(activity, 42)
            layoutParams = LinearLayout.LayoutParams(w, h).apply {
                marginEnd = dp(activity, 9)
            }
        })

        // 中央：名前・分類・タイプ配置バッジ・ステータス要約
        val infoCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val pillRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pillRow.addView(makeSmallPill(activity, monster.category.ifBlank { "魔物" }, "#1E293B", "#CBD5E1"))
        pillRow.addView(makeSmallPill(activity, role.label, role.badgeHex, "#FFFFFF"))
        if (totalParts > 1) {
            pillRow.addView(makeSmallPill(activity, "${totalParts}部位", "#4C1D95", "#DDD6FE"))
        }
        infoCol.addView(pillRow)

        infoCol.addView(TextView(activity).apply {
            text = monster.name
            textSize = 13.2f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(activity, 2), 0, dp(activity, 1))
        })

        val hpStr = core?.hp?.toString() ?: "-"
        val mpStr = core?.mp?.toString() ?: "0"
        val defStr = core?.def?.toString() ?: "0"
        val initStr = monster.initiative?.toString() ?: "-"
        val abPreview = monster.abilities.take(2).joinToString("・") { it.name.take(12) }
        infoCol.addView(TextView(activity).apply {
            text = "HP:$hpStr MP:$mpStr 防護:$defStr 先制:$initStr" +
                if (abPreview.isNotBlank()) " ｜ $abPreview" else ""
            textSize = 9.9f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#94A3B8"))
        })
        card.addView(infoCol)

        // 右：ワンタップ追加ボタン
        card.addView(Button(activity).apply {
            minWidth = 0
            minimumWidth = 0
            minHeight = dp(activity, 40)
            minimumHeight = dp(activity, 40)
            isAllCaps = false
            text = "＋追加"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
            setPadding(dp(activity, 11), 0, dp(activity, 11), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(activity, 7) }
            setOnClickListener { onAddClicked() }
        })

        return card
    }

    private fun makeSmallPill(ctx: Context, textVal: String, bgHex: String, fgHex: String): TextView {
        return TextView(ctx).apply {
            text = textVal
            textSize = 9.3f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(fgHex))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(ctx, 6f)
                setColor(Color.parseColor(bgHex))
            }
            setPadding(dp(ctx, 6), dp(ctx, 1), dp(ctx, 6), dp(ctx, 1))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(ctx, 4) }
        }
    }
}
