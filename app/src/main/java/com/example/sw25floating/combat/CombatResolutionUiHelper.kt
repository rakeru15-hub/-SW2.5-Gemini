package com.example.sw25floating.combat

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.sw25floating.ui.PixelArtIconRenderer

/**
 * 現代的な戦闘UIコンポーネントビルダー：
 * 1. ダイス目（2Dグラフィカルダイス）・発動特技/効果チップ・最終結果が一目で分かる「アクション解決カード」
 * 2. HPバー・MPバー・🛡防護点・💨回避・⚔命中/✨魔力・バフタグを視覚化した「現代的キャラクター＆魔物ステータスカード」
 * 3. 基本戦闘（3エリア制）でも文字の羅列ではなくエリア別ビジュアルカードで戦況を表示
 */
object CombatResolutionUiHelper {

    data class DiceRollChip(
        val label: String,
        val dice: List<Int>,
        val detailText: String,
        val isCriticalOrSixZoro: Boolean = false,
        val isFumble: Boolean = false
    )

    data class CombatActionSummaryCard(
        val headline: String,
        val actorSpriteId: String,
        val diceRolls: List<DiceRollChip>,
        val triggeredEffects: List<String>,
        val outcomeSummary: String,
        val outcomeTone: String // "damage" | "defeat" | "evade" | "heal" | "move" | "buff" | "warn"
    )

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun dpF(ctx: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    // =========================================================================
    // 1. エンジンログ群から「ダイス目・発動効果・結果」アクションカード一覧を構造化抽出
    // =========================================================================
    fun parseActionCardsFromLogs(logs: List<String>, units: List<CombatUnit>): List<CombatActionSummaryCard> {
        if (logs.isEmpty()) return emptyList()

        val actionBlocks = mutableListOf<MutableList<String>>()
        val headerStarters = listOf("⚔ ", "✨ ", "🎵 ", "☯ ", "🚩 ", "🃏 ", "🧪 ", "🌿 ", "🐔 ", "💎 [ET", "--- 【", "--- 🥷")

        for (raw in logs) {
            val trimmed = raw.trimEnd()
            if (trimmed.isBlank()) continue
            val isIndented = raw.startsWith("  ") && !trimmed.trimStart().startsWith("👣 ") &&
                !trimmed.trimStart().startsWith("[敵") && !trimmed.trimStart().startsWith("🎲 ")
            val clean = trimmed.trim()
            val startsNewCard = !isIndented && (
                headerStarters.any { clean.startsWith(it) } ||
                    clean.startsWith("▶ ")
                ) || clean.startsWith("👣 ") ||
                clean.startsWith("[敵特殊]") || clean.startsWith("[敵魔法]") ||
                clean.startsWith("[敵練技]") || clean.startsWith("[敵補助]") ||
                clean.startsWith("🎲 ") || clean.startsWith("🤝 ")

            if (clean.startsWith("▶ ") && clean.contains("の手番")) {
                // 手番見出し単体はスキップし、その直後の実アクションをカード化する
                continue
            }

            if (startsNewCard || actionBlocks.isEmpty()) {
                actionBlocks.add(mutableListOf(clean))
            } else {
                actionBlocks.last().add(clean)
            }
        }

        // 直近24件の有意なアクションブロックをカード化
        return parseAllActionCardsFromLogs(logs, units).takeLast(24)
    }

    fun parseAllActionCardsFromLogs(logs: List<String>, units: List<CombatUnit>): List<CombatActionSummaryCard> {
        if (logs.isEmpty()) return emptyList()
        val actionBlocks = mutableListOf<MutableList<String>>()
        val headerStarters = listOf("⚔ ", "✨ ", "🎵 ", "☯ ", "🚩 ", "🃏 ", "🧪 ", "🌿 ", "🐔 ", "💎 [ET", "--- 【", "--- 🥷", "🎲 ")
        for (raw in logs) {
            val trimmed = raw.trimEnd()
            if (trimmed.isBlank()) continue
            val isIndented = raw.startsWith("  ") && !trimmed.trimStart().startsWith("👣 ") &&
                !trimmed.trimStart().startsWith("[敵") && !trimmed.trimStart().startsWith("🎲 ")
            val clean = trimmed.trim()
            val startsNewCard = !isIndented && (
                headerStarters.any { clean.startsWith(it) } ||
                    clean.startsWith("▶ ")
                ) || clean.startsWith("👣 ") ||
                clean.startsWith("[敵特殊]") || clean.startsWith("[敵魔法]") ||
                clean.startsWith("[敵練技]") || clean.startsWith("[敵補助]") ||
                clean.startsWith("🎲 ") || clean.startsWith("🤝 ")
            if (clean.startsWith("▶ ") && clean.contains("の手番")) continue
            if (startsNewCard || actionBlocks.isEmpty()) {
                actionBlocks.add(mutableListOf(clean))
            } else {
                actionBlocks.last().add(clean)
            }
        }
        return actionBlocks
            .filter { blk ->
                val joined = blk.joinToString(" ")
                !joined.startsWith("編成フェイズ") && !joined.startsWith("パーティ編成から")
            }
            .map { blk -> buildCardFromBlock(blk, units) }
    }

    private fun buildCardFromBlock(lines: List<String>, units: List<CombatUnit>): CombatActionSummaryCard {
        val head = lines.first()
        val matchedUnit = units.firstOrNull { u -> head.contains(u.name) }
        val spriteId = if (matchedUnit != null) {
            PixelArtIconRenderer.resolveForCombatUnit(matchedUnit)
        } else {
            PixelArtIconRenderer.resolveForSpeaker(head, "")
        }

        val diceList = mutableListOf<DiceRollChip>()
        val triggers = LinkedHashSet<String>()
        val outcomes = mutableListOf<String>()
        var tone = "buff"

        val pairDiceRegex = Regex("\\(([1-6]),([1-6])\\)")
        val singleDieRegex = Regex("1d=\\[([1-6])]|出目\\[([1-6])]|出目【([1-6])】")
        val featRegex = Regex("《([^》]+)》")
        val bracketSkillRegex = Regex("【([^】]+)】")

        for ((idx, line) in lines.withIndex()) {
            // 1. ダイス目の抽出
            val pairs = pairDiceRegex.findAll(line).map {
                listOf(it.groupValues[1].toInt(), it.groupValues[2].toInt())
            }.toList()

            if (pairs.isNotEmpty()) {
                val tag = when {
                    line.contains("命中") && line.contains("回避") -> "命中/回避"
                    line.contains("命中") -> "命中判定"
                    line.contains("回避") -> "回避判定"
                    line.contains("威力表") -> "威力ロール"
                    line.contains("打撃点") -> "打撃ロール"
                    line.contains("行使") || line.contains("賦術") || line.contains("呪歌") -> "行使判定"
                    line.contains("抵抗") -> "抵抗判定"
                    line.contains("先制") || head.contains("先制") -> "先制判定"
                    line.contains("知識") || head.contains("魔物知識") -> "知識判定"
                    line.contains("隠密") -> "隠密判定"
                    else -> "2d6判定"
                }
                val isCrit = (line.contains("威力表") && pairs.size >= 2) || line.contains("6ゾロ") || pairs.any { it.sum() == 12 }
                val isFum = line.contains("1ゾロ") || pairs.first().sum() == 2
                val flatDice = pairs.flatten()
                val summary = line
                    .replace("  ", "")
                    .let { if (it.length > 54) it.take(54) + "…" else it }
                diceList.add(
                    DiceRollChip(
                        label = if (line.contains("威力表") && pairs.size >= 2) "$tag(${pairs.size}回転!)" else tag,
                        dice = flatDice.take(6),
                        detailText = summary,
                        isCriticalOrSixZoro = isCrit,
                        isFumble = isFum
                    )
                )
                if (line.contains("威力表") && pairs.size >= 2) {
                    triggers.add("✨クリティカル${pairs.size - 1}回転！")
                }
            } else {
                val sMatch = singleDieRegex.find(line)
                if (sMatch != null) {
                    val dVal = sMatch.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toIntOrNull()
                    if (dVal != null) {
                        diceList.add(
                            DiceRollChip(
                                label = "1d6ロール",
                                dice = listOf(dVal),
                                detailText = if (line.length > 52) line.take(52) + "…" else line
                            )
                        )
                    }
                }
            }

            // 2. 発動した特技・効果・弱点・ギミックの抽出
            featRegex.findAll(line).forEach { m ->
                triggers.add("⚡《${m.groupValues[1]}》")
            }
            bracketSkillRegex.findAll(line).forEach { m ->
                val inner = m.groupValues[1]
                when {
                    inner in setOf("命中！", "自動命中！") -> {}
                    inner.contains("点") && (line.contains("ダメージ") || line.contains("物理D") || line.contains("魔法D") || line.contains("回復")) -> {}
                    inner.startsWith("1.") -> {}
                    else -> triggers.add("✨$inner")
                }
            }
            if (line.contains("弱点")) triggers.add("🔥弱点ボーナス発動")
            if (line.contains("かばった")) triggers.add("🛡かばう発動")
            if (line.contains("魔晶石")) triggers.add("💎魔晶石MP代用")
            if (line.contains("移動妨害")) {
                triggers.add("🛑移動妨害発生！")
                tone = "warn"
            }
            if (line.contains("乱戦エリア") && (line.contains("発生") || line.contains("参加") || line.contains("結合"))) {
                triggers.add("⚔乱戦突入")
            }
            if (line.contains("誤射")) {
                triggers.add("⚠誤射発生")
                tone = "warn"
            }
            if (line.contains("恩寵")) triggers.add("🗡剣の恩寵(+4)")

            // 3. 最終結果（ダメージ・撃破・回復・回避・移動）の抽出
            when {
                line.contains("撃破") || line.contains("戦闘不能") || line.contains("気絶") -> {
                    outcomes.add("☠ $line")
                    tone = "defeat"
                }
                line.contains("ダメージ") || line.contains("物理D【") || line.contains("魔法D【") -> {
                    outcomes.add("💥 ${line.removePrefix("→ ").trim()}")
                    if (tone != "defeat") tone = "damage"
                }
                line.contains("回復") && idx > 0 -> {
                    outcomes.add("💚 ${line.removePrefix("→ ").trim()}")
                    if (tone == "buff") tone = "heal"
                }
                line.contains("回避成功") || line.contains("自動回避") || line.contains("→ 回避") -> {
                    outcomes.add("💨 ${line.removePrefix("→ ").trim()}")
                    if (tone == "buff") tone = "evade"
                }
                line.contains("1ゾロ") -> {
                    outcomes.add("💥 1ゾロ自動失敗！（PCは経験点+50）")
                    tone = "warn"
                }
                line.startsWith("👣 ") -> {
                    outcomes.add(line)
                    tone = "move"
                }
                line.contains("【先攻】") -> {
                    outcomes.add("🏁 $line")
                    tone = if (line.contains("PC陣営")) "heal" else "warn"
                }
            }
        }

        val finalOutcome = when {
            outcomes.isNotEmpty() -> outcomes.takeLast(2).joinToString(" ／ ")
            lines.size >= 2 -> lines.last()
            else -> head
        }

        return CombatActionSummaryCard(
            headline = head,
            actorSpriteId = spriteId,
            diceRolls = diceList.take(3),
            triggeredEffects = triggers.take(6).toList(),
            outcomeSummary = finalOutcome,
            outcomeTone = tone
        )
    }

    // =========================================================================
    // 2. ダイス目・発動効果・結果の現代的ビジュアルカード View 生成
    // =========================================================================
    fun renderResolutionBannerInto(
        context: Context,
        container: LinearLayout,
        cards: List<CombatActionSummaryCard>,
        currentIndex: Int,
        isRawLogExpanded: Boolean,
        totalRawLogLines: Int,
        onSelectCardIndex: (Int) -> Unit,
        onToggleRawLog: () -> Unit
    ) {
        container.removeAllViews()

        val (toneBg, toneBorder, toneText) = when (cards.getOrNull(currentIndex)?.outcomeTone) {
            "defeat" -> Triple("#2E1020", "#FB7185", "#FFE4E6")
            "damage" -> Triple("#29161B", "#F87171", "#FECACA")
            "heal" -> Triple("#0D2B22", "#34D399", "#A7F3D0")
            "evade" -> Triple("#13253A", "#38BDF8", "#BAE6FD")
            "move" -> Triple("#112633", "#22D3EE", "#CFFAFE")
            "warn" -> Triple("#2C1F10", "#F59E0B", "#FDE68A")
            else -> Triple("#151F32", "#475569", "#E2E8F0")
        }

        val cardBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 10f)
                setColor(Color.parseColor("#111927"))
                setStroke(dp(context, 1), Color.parseColor(toneBorder))
            }
            setPadding(dp(context, 9), dp(context, 7), dp(context, 9), dp(context, 7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        if (cards.isEmpty()) {
            val emptyRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            emptyRow.addView(TextView(context).apply {
                text = "🎲 行動を実行すると、ここにダイス目・発動特技・ダメージ結果が分かりやすく表示されます"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            emptyRow.addView(buildLogToggleChip(context, isRawLogExpanded, totalRawLogLines, onToggleRawLog))
            cardBox.addView(emptyRow)
            container.addView(cardBox)
            return
        }

        val safeIdx = currentIndex.coerceIn(0, cards.lastIndex)
        val item = cards[safeIdx]

        // 1段目：キャラアイコン ＋ アクション見出し ＋ ページ送り ＆ ログ格納ボタン
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = context,
                spriteId = item.actorSpriteId,
                sizeDp = 28,
                bgHex = "#0B1120",
                borderHex = toneBorder
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 7)
            }
        )
        topRow.addView(TextView(context).apply {
            text = item.headline
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        // 複数アクション履歴送りボタン [◀ 3/5 ▶]
        if (cards.size > 1) {
            val pagerBox = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 4), 0, dp(context, 4), 0)
            }
            pagerBox.addView(buildMiniNavBtn(context, "◀", safeIdx > 0) {
                if (safeIdx > 0) onSelectCardIndex(safeIdx - 1)
            })
            pagerBox.addView(TextView(context).apply {
                text = "${safeIdx + 1}/${cards.size}"
                textSize = 9.8f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(dp(context, 3), 0, dp(context, 3), 0)
            })
            pagerBox.addView(buildMiniNavBtn(context, "▶", safeIdx < cards.lastIndex) {
                if (safeIdx < cards.lastIndex) onSelectCardIndex(safeIdx + 1)
            })
            topRow.addView(pagerBox)
        }
        topRow.addView(buildLogToggleChip(context, isRawLogExpanded, totalRawLogLines, onToggleRawLog))
        cardBox.addView(topRow)

        // 2段目：グラフィカルダイス目表示（🎲 [4] [5] = 9 等）
        if (item.diceRolls.isNotEmpty()) {
            val diceContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(context, 5), 0, 0)
            }
            for (dr in item.diceRolls) {
                val dRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(context, 1), 0, dp(context, 1))
                }
                dRow.addView(TextView(context).apply {
                    text = dr.label
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(
                        Color.parseColor(
                            when {
                                dr.isFumble -> "#FCA5A5"
                                dr.isCriticalOrSixZoro -> "#FDE047"
                                else -> "#7DD3FC"
                            }
                        )
                    )
                    setPadding(0, 0, dp(context, 5), 0)
                })
                for (dieVal in dr.dice) {
                    dRow.addView(buildDieFaceBadge(context, dieVal, dr.isCriticalOrSixZoro, dr.isFumble))
                }
                dRow.addView(TextView(context).apply {
                    text = dr.detailText
                    textSize = 10.2f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(context, 5), 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                diceContainer.addView(dRow)
            }
            cardBox.addView(diceContainer)
        }

        // 3段目：発動した特技・効果・弱点・乱戦チップ列
        if (item.triggeredEffects.isNotEmpty()) {
            val hsv = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                setPadding(0, dp(context, 4), 0, 0)
            }
            val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (ef in item.triggeredEffects) {
                val isWarn = ef.contains("妨害") || ef.contains("誤射")
                val isCrit = ef.contains("クリティカル") || ef.contains("弱点")
                chipRow.addView(TextView(context).apply {
                    text = ef
                    textSize = 9.8f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(
                        Color.parseColor(
                            when {
                                isWarn -> "#FECACA"
                                isCrit -> "#FEF08A"
                                else -> "#BAE6FD"
                            }
                        )
                    )
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dpF(context, 6f)
                        setColor(
                            Color.parseColor(
                                when {
                                    isWarn -> "#450A0A"
                                    isCrit -> "#422006"
                                    else -> "#172554"
                                }
                            )
                        )
                        setStroke(
                            dp(context, 1),
                            Color.parseColor(
                                when {
                                    isWarn -> "#F87171"
                                    isCrit -> "#FACC15"
                                    else -> "#38BDF8"
                                }
                            )
                        )
                    }
                    setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(context, 5) }
                })
            }
            hsv.addView(chipRow)
            cardBox.addView(hsv)
        }

        // 4段目：最終結果ハイライトピル（どうなったか）
        if (item.outcomeSummary.isNotBlank() && item.outcomeSummary != item.headline) {
            cardBox.addView(TextView(context).apply {
                text = item.outcomeSummary
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(toneText))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(context, 7f)
                    setColor(Color.parseColor(toneBg))
                }
                setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(context, 5) }
            })
        }

        container.addView(cardBox)
    }

    private fun buildDieFaceBadge(context: Context, dieVal: Int, isCrit: Boolean, isFumble: Boolean): View {
        val bg = when {
            isFumble -> "#7F1D1D"
            isCrit -> "#854D0E"
            dieVal == 6 -> "#1E3A8A"
            else -> "#1E293B"
        }
        val border = when {
            isFumble -> "#F87171"
            isCrit -> "#FACC15"
            dieVal == 6 -> "#60A5FA"
            else -> "#64748B"
        }
        return TextView(context).apply {
            text = "$dieVal"
            textSize = 10.8f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 4.5f)
                setColor(Color.parseColor(bg))
                setStroke(dp(context, 1), Color.parseColor(border))
            }
            layoutParams = LinearLayout.LayoutParams(dp(context, 20), dp(context, 20)).apply {
                marginEnd = dp(context, 3)
            }
        }
    }

    private fun buildMiniNavBtn(context: Context, label: String, enabled: Boolean, onClick: () -> Unit): View {
        return TextView(context).apply {
            text = label
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(if (enabled) "#E2E8F0" else "#475569"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 5f)
                setColor(Color.parseColor("#1E293B"))
            }
            setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2))
            isClickable = enabled
            setOnClickListener { if (enabled) onClick() }
        }
    }

    private fun buildLogToggleChip(
        context: Context,
        expanded: Boolean,
        totalLines: Int,
        onToggle: () -> Unit
    ): View {
        return TextView(context).apply {
            text = "📜 ログ履歴($totalLines)"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 99f)
                setColor(Color.parseColor("#132A46"))
                setStroke(dp(context, 1), Color.parseColor("#38BDF8"))
            }
            setPadding(dp(context, 9), dp(context, 4), dp(context, 9), dp(context, 4))
            setOnClickListener { onToggle() }
        }
    }

    // =========================================================================
    // 3. 現代的キャラクター＆魔物ステータスカード（HPバー・MPバー・🛡防護点・💨回避・バフ）
    // =========================================================================
    fun renderUnitStatusStripInto(
        context: Context,
        container: LinearLayout,
        engine: BasicCombatEngine,
        selectedUnitId: String?,
        onUnitCardTapped: (CombatUnit) -> Unit
    ) {
        container.removeAllViews()
        val activeId = engine.activeUnitId

        // 手番中ユニット・味方・敵を見やすく横スクロールで一覧表示
        val orderedUnits = buildList {
            addAll(engine.allies().filter { !it.isDefeated() })
            addAll(engine.enemies().filter { !it.isDefeated() })
            addAll(engine.units.filter { it.isDefeated() })
        }

        for (u in orderedUnits) {
            val card = buildSingleUnitCard(
                context = context,
                unit = u,
                engine = engine,
                isCurrentTurn = u.id == activeId,
                isSelected = u.id == selectedUnitId,
                compactWidthDp = 166,
                onClick = { onUnitCardTapped(u) }
            )
            container.addView(card)
        }
    }

    /**
     * 基本戦闘（3エリア制）用の現代的ビジュアル戦場パネルを描画：
     * - 表示すべき陣営がいない空エリアは省略表示（縦領域を無駄に消費しない）
     * - 各エリア内は「上段：敵陣営」「下段：味方陣営」に明確に区分し、存在しない陣営は省略表示
     * - 各陣営は横スクロール不要の「2列グリッド」で描画し、4体（敵4体＋味方4体）までスクロールなしで一望可能
     */
    fun renderModernBasicBattlefieldInto(
        context: Context,
        container: LinearLayout,
        engine: BasicCombatEngine,
        selectedUnitId: String?,
        onUnitCardTapped: (CombatUnit) -> Unit
    ) {
        container.removeAllViews()
        val activeId = engine.activeUnitId
        val zones = listOf(
            Triple(BasicArea.ENEMY_BACK, "🏰 敵軍後方エリア", "#3B131D"),
            Triple(BasicArea.FRONTLINE, "⚔ 前線エリア（乱戦・接敵）", "#2C2010"),
            Triple(BasicArea.ALLY_BACK, "🛡 自軍後方エリア", "#10233A")
        )

        var renderedAnyZone = false

        for ((area, areaTitle, headerBg) in zones) {
            val unitsHere = engine.units.filter { it.area == area }
            val enemiesHere = unitsHere.filter { !it.isAlly }
            val alliesHere = unitsHere.filter { it.isAlly }

            // 表示すべき陣営のないエリアは省略し、戦闘中のユニット視認性を最大化
            if (enemiesHere.isEmpty() && alliesHere.isEmpty()) {
                continue
            }
            renderedAnyZone = true

            val zoneBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(context, 10f)
                    setColor(Color.parseColor("#0F172A"))
                    setStroke(dp(context, 1), Color.parseColor("#26354D"))
                }
                setPadding(dp(context, 7), dp(context, 5), dp(context, 7), dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 5) }
            }

            // エリア見出しバー（そのエリアに存在する陣営数のみスッキリ表示）
            val countParts = mutableListOf<String>()
            if (enemiesHere.isNotEmpty()) countParts.add("敵${enemiesHere.count { !it.isDefeated() }}")
            if (alliesHere.isNotEmpty()) countParts.add("味方${alliesHere.count { !it.isDefeated() }}")
            zoneBox.addView(TextView(context).apply {
                text = "$areaTitle（${countParts.joinToString(" / ")}）"
                textSize = 10.8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F1F5F9"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(context, 6f)
                    setColor(Color.parseColor(headerBg))
                }
                setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
            })

            // 上段：敵陣営（敵がいる場合のみ表示、味方のみのエリアでは省略）
            if (enemiesHere.isNotEmpty()) {
                zoneBox.addView(buildCampSubHeader(context, isAlly = false, units = enemiesHere))
                zoneBox.addView(
                    buildTwoColumnUnitGrid(
                        context = context,
                        units = enemiesHere,
                        engine = engine,
                        activeId = activeId,
                        selectedUnitId = selectedUnitId,
                        onUnitCardTapped = onUnitCardTapped
                    )
                )
            }

            // 両陣営が同一エリアにいる場合のみ、上段（敵）と下段（味方）の間に接敵セパレータを描画
            if (enemiesHere.isNotEmpty() && alliesHere.isNotEmpty()) {
                val clashRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(context, 4), dp(context, 3), dp(context, 4), dp(context, 1))
                }
                clashRow.addView(View(context).apply {
                    setBackgroundColor(Color.parseColor("#334155"))
                    layoutParams = LinearLayout.LayoutParams(0, dp(context, 1), 1f)
                })
                clashRow.addView(TextView(context).apply {
                    text = if (area == BasicArea.FRONTLINE) " ⚔ 接敵・交戦ライン " else " ⚡ 同一エリア交戦 "
                    textSize = 9.0f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FBBF24"))
                })
                clashRow.addView(View(context).apply {
                    setBackgroundColor(Color.parseColor("#334155"))
                    layoutParams = LinearLayout.LayoutParams(0, dp(context, 1), 1f)
                })
                zoneBox.addView(clashRow)
            }

            // 下段：味方陣営（味方がいる場合のみ表示、敵のみのエリアでは省略）
            if (alliesHere.isNotEmpty()) {
                zoneBox.addView(buildCampSubHeader(context, isAlly = true, units = alliesHere))
                zoneBox.addView(
                    buildTwoColumnUnitGrid(
                        context = context,
                        units = alliesHere,
                        engine = engine,
                        activeId = activeId,
                        selectedUnitId = selectedUnitId,
                        onUnitCardTapped = onUnitCardTapped
                    )
                )
            }

            container.addView(zoneBox)
        }

        if (!renderedAnyZone) {
            container.addView(TextView(context).apply {
                text = "戦場にユニットが配置されていません。下のボタンから味方や敵魔物を追加してください。"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(dp(context, 10), dp(context, 14), dp(context, 10), dp(context, 14))
            })
        }
    }

    private fun buildCampSubHeader(context: Context, isAlly: Boolean, units: List<CombatUnit>): View {
        val liveCount = units.count { !it.isDefeated() }
        return TextView(context).apply {
            text = if (isAlly) "🛡 味方陣営（${liveCount}名）" else "👾 敵陣営（${liveCount}体）"
            textSize = 9.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (isAlly) "#93C5FD" else "#FDA4AF"))
            setPadding(dp(context, 2), dp(context, 4), dp(context, 2), dp(context, 2))
        }
    }

    private fun buildTwoColumnUnitGrid(
        context: Context,
        units: List<CombatUnit>,
        engine: BasicCombatEngine,
        activeId: String?,
        selectedUnitId: String?,
        onUnitCardTapped: (CombatUnit) -> Unit
    ): View {
        val gridCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        var i = 0
        while (i < units.size) {
            val pairRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (i + 2 < units.size) bottomMargin = dp(context, 4)
                }
            }
            val uLeft = units[i]
            val uRight = units.getOrNull(i + 1)

            pairRow.addView(
                buildCompactGridUnitCard(
                    context = context,
                    unit = uLeft,
                    engine = engine,
                    isCurrentTurn = uLeft.id == activeId,
                    isSelected = uLeft.id == selectedUnitId,
                    onClick = { onUnitCardTapped(uLeft) }
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(context, if (uRight != null) 4 else 0)
                    }
                }
            )

            if (uRight != null) {
                pairRow.addView(
                    buildCompactGridUnitCard(
                        context = context,
                        unit = uRight,
                        engine = engine,
                        isCurrentTurn = uRight.id == activeId,
                        isSelected = uRight.id == selectedUnitId,
                        onClick = { onUnitCardTapped(uRight) }
                    ).apply {
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }
                )
            } else {
                // 奇数体（1体・3体）の時も2列グリッドのカード幅を揃えて視認性を統一
                pairRow.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
            gridCol.addView(pairRow)
            i += 2
        }
        return gridCol
    }

    /**
     * 2列グリッド専用の高視認・省高さユニットカード（4体＝2×2段でもスクロール不要なコンパクト設計）
     */
    private fun buildCompactGridUnitCard(
        context: Context,
        unit: CombatUnit,
        engine: BasicCombatEngine,
        isCurrentTurn: Boolean,
        isSelected: Boolean,
        onClick: () -> Unit
    ): View {
        val defeated = unit.isDefeated()
        val isFellow = unit.companionType == "fellow"
        val core = unit.primaryPart()

        val bgHex = when {
            defeated -> "#111827"
            isCurrentTurn -> if (unit.isAlly) "#162C4E" else "#3F1522"
            unit.isAlly -> "#132034"
            else -> "#28131B"
        }
        val borderHex = when {
            defeated -> "#334155"
            isCurrentTurn -> "#FACC15"
            isSelected -> "#38BDF8"
            unit.isAlly -> "#2563EB"
            else -> "#E11D48"
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            alpha = if (defeated) 0.52f else 1.0f
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 8f)
                setColor(Color.parseColor(bgHex))
                setStroke(dp(context, if (isCurrentTurn || isSelected) 2 else 1), Color.parseColor(borderHex))
            }
            setPadding(dp(context, 6), dp(context, 5), dp(context, 6), dp(context, 5))
            setOnClickListener { onClick() }
        }

        // 1段目：22dpアイコン ＋ 名前 ＋ Lvバッジ
        val headRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = context,
                spriteId = PixelArtIconRenderer.resolveForCombatUnit(unit),
                sizeDp = 23,
                bgHex = "#090F1A",
                borderHex = borderHex
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 5)
            }
        )
        val turnPrefix = if (isCurrentTurn) "▶" else ""
        headRow.addView(TextView(context).apply {
            text = "$turnPrefix${unit.name}"
            textSize = 10.6f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (isCurrentTurn) "#FDE047" else "#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(context).apply {
            text = if (defeated) "☠" else "Lv${unit.level}"
            textSize = 9.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (defeated) "#FCA5A5" else "#94A3B8"))
            setPadding(dp(context, 3), 0, 0, 0)
        })
        card.addView(headRow)

        if (isFellow) {
            card.addView(TextView(context).apply {
                text = "🤝 フェロー（手番1d6行動）"
                textSize = 9.2f
                setTextColor(Color.parseColor("#A7F3D0"))
                setPadding(0, dp(context, 3), 0, 0)
            })
            return card
        }

        // 2段目：スリムHPバー＆MPバー
        val hpCur = core.currentHp.coerceAtLeast(0)
        val hpMax = core.maxHp.coerceAtLeast(1)
        val hpPct = ((hpCur * 100f) / hpMax).toInt().coerceIn(0, 100)
        val hpColor = when {
            hpPct > 50 -> "#22C55E"
            hpPct > 25 -> "#F59E0B"
            else -> "#EF4444"
        }
        card.addView(buildSlimBarRow(context, "HP", "$hpCur/$hpMax", hpPct, hpColor))

        val mpCur = core.currentMp.coerceAtLeast(0)
        val mpMax = core.maxMp
        val mpPct = if (mpMax > 0) ((mpCur * 100f) / mpMax).toInt().coerceIn(0, 100) else 0
        card.addView(buildSlimBarRow(context, "MP", if (mpMax > 0) "$mpCur/$mpMax" else "-", mpPct, "#3B82F6"))

        // 3段目：防護・回避・命中/魔力・部位/バフ1行要約
        val defBuff = unit.totalDefMod()
        val effDef = (core.defPoint + defBuff).coerceAtLeast(0)
        val evaBuff = unit.totalEvaMod(true, core)
        val effEva = if (!unit.isAlly && engine.useMonsterFixedValue) core.evaFixed + evaBuff else core.evaBase + evaBuff
        val evaStr = if (!unit.isAlly && engine.useMonsterFixedValue) "回($effEva)" else "回${if (effEva >= 0) "+$effEva" else "$effEva"}"
        val offStr = if (unit.magicPower > 0 && unit.magicPower >= core.hitBase) {
            "魔${unit.magicPower}"
        } else if (unit.isAlly) {
            val hb = unit.currentWeapon().hitBase + unit.totalHitMod(unit.currentWeapon().attackKind == "melee")
            "命+$hb"
        } else {
            val hf = if (engine.useMonsterFixedValue) "(${core.hitFixed})" else "+${core.hitBase}"
            "命$hf"
        }
        val livePartsCnt = unit.parts.count { !it.isDefeated }
        val partNote = if (unit.parts.size > 1) " · ${livePartsCnt}/${unit.parts.size}部位" else ""
        val roleNote = if (!unit.isAlly && unit.tacticalRoleLabel.isNotBlank() && unit.parts.size <= 1) {
            " · ${unit.tacticalRoleLabel.take(3)}"
        } else ""

        card.addView(TextView(context).apply {
            text = "🛡防$effDef · 💨$evaStr · ⚔$offStr$partNote$roleNote"
            textSize = 8.9f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(context, 2), 0, 0)
        })

        return card
    }

    private fun buildSlimBarRow(
        context: Context,
        label: String,
        valueText: String,
        percent: Int,
        fillHex: String
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 2), 0, 0)
        }
        row.addView(TextView(context).apply {
            text = label
            textSize = 8.6f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(dp(context, 16), ViewGroup.LayoutParams.WRAP_CONTENT)
        })

        val bgShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(context, 3f)
            setColor(Color.parseColor("#1E293B"))
        }
        val fgShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(context, 3f)
            setColor(Color.parseColor(fillHex))
        }
        val clip = ClipDrawable(fgShape, Gravity.START, ClipDrawable.HORIZONTAL)
        val layer = LayerDrawable(arrayOf(bgShape, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
        row.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = percent
            progressDrawable = layer
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 5), 1f).apply {
                marginEnd = dp(context, 4)
            }
        })
        row.addView(TextView(context).apply {
            text = valueText
            textSize = 8.8f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#F1F5F9"))
        })
        return row
    }

    fun buildSingleUnitCard(
        context: Context,
        unit: CombatUnit,
        engine: BasicCombatEngine,
        isCurrentTurn: Boolean,
        isSelected: Boolean,
        compactWidthDp: Int,
        onClick: () -> Unit
    ): View {
        val defeated = unit.isDefeated()
        val isFellow = unit.companionType == "fellow"
        val core = unit.primaryPart()

        val bgHex = when {
            defeated -> "#111827"
            isCurrentTurn -> if (unit.isAlly) "#162C4E" else "#3F1522"
            unit.isAlly -> "#132034"
            else -> "#28131B"
        }
        val borderHex = when {
            defeated -> "#334155"
            isCurrentTurn -> "#FACC15"
            isSelected -> "#38BDF8"
            unit.isAlly -> "#2563EB"
            else -> "#E11D48"
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            alpha = if (defeated) 0.52f else 1.0f
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 10f)
                setColor(Color.parseColor(bgHex))
                setStroke(dp(context, if (isCurrentTurn || isSelected) 2 else 1), Color.parseColor(borderHex))
            }
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(
                dp(context, compactWidthDp),
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(context, 6) }
            setOnClickListener { onClick() }
        }

        // 1段目：キャラアイコン ＋ 名前 ＆ 状態バッジ
        val headRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(
            PixelArtIconRenderer.createAvatarImageView(
                context = context,
                spriteId = PixelArtIconRenderer.resolveForCombatUnit(unit),
                sizeDp = 30,
                bgHex = "#090F1A",
                borderHex = borderHex
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(context, 6)
            }
        )

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val turnPrefix = if (isCurrentTurn) "▶ " else ""
        titleCol.addView(TextView(context).apply {
            text = "$turnPrefix${unit.name}"
            textSize = 11.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (isCurrentTurn) "#FDE047" else "#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })

        val subLoc = when {
            defeated -> "☠ 戦闘不能"
            isFellow -> "🤝 フェロー(1d6)"
            engine.isExpertCombatMode -> {
                val mvTag = if (unit.lastMoveRound == engine.round && unit.lastMovedMeters > 0) " 👣${unit.lastMovedMeters}m" else ""
                val skTag = if (unit.skirmishAreaId != null) "⚔乱戦" else "独立"
                "Lv.${unit.level} [$skTag]$mvTag"
            }
            else -> "Lv.${unit.level} [${unit.area.label.removeSuffix("エリア")}]"
        }
        titleCol.addView(TextView(context).apply {
            text = subLoc
            textSize = 9.5f
            setTextColor(Color.parseColor(if (unit.skirmishAreaId != null) "#FBBF24" else "#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        headRow.addView(titleCol)
        card.addView(headRow)

        if (isFellow) {
            card.addView(TextView(context).apply {
                text = "HP/MP被弾なし（手番1d6行動）"
                textSize = 9.6f
                setTextColor(Color.parseColor("#A7F3D0"))
                setPadding(0, dp(context, 5), 0, dp(context, 2))
            })
            return card
        }

        // 2段目：HPプログレスバー ＋ MPプログレスバー
        val hpCur = core.currentHp.coerceAtLeast(0)
        val hpMax = core.maxHp.coerceAtLeast(1)
        val hpPct = ((hpCur * 100f) / hpMax).toInt().coerceIn(0, 100)
        val hpColor = when {
            hpPct > 50 -> "#22C55E"
            hpPct > 25 -> "#F59E0B"
            else -> "#EF4444"
        }
        card.addView(buildLabeledBarRow(context, "HP", "$hpCur/$hpMax", hpPct, hpColor, "#1E293B"))

        val mpCur = core.currentMp.coerceAtLeast(0)
        val mpMax = core.maxMp
        val mpPct = if (mpMax > 0) ((mpCur * 100f) / mpMax).toInt().coerceIn(0, 100) else 0
        card.addView(buildLabeledBarRow(context, "MP", if (mpMax > 0) "$mpCur/$mpMax" else "なし", mpPct, "#3B82F6", "#1E293B"))

        // 3段目：🛡防護点・💨回避・⚔命中/✨魔力 バッジ列
        val defBuff = unit.totalDefMod()
        val effDef = (core.defPoint + defBuff).coerceAtLeast(0)
        val evaBuff = unit.totalEvaMod(true, core)
        val effEva = if (!unit.isAlly && engine.useMonsterFixedValue) core.evaFixed + evaBuff else core.evaBase + evaBuff

        val statRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        statRow.addView(
            buildStatMiniBadge(
                context,
                "🛡防護 $effDef",
                bg = if (defBuff > 0) "#064E3B" else "#1E293B",
                fg = if (defBuff > 0) "#6EE7B7" else "#FDE68A"
            )
        )
        val evaText = if (!unit.isAlly && engine.useMonsterFixedValue) "💨回避($effEva)" else "💨回避${if (effEva >= 0) "+$effEva" else "$effEva"}"
        statRow.addView(
            buildStatMiniBadge(
                context,
                evaText,
                bg = if (evaBuff < 0) "#450A0A" else "#1E293B",
                fg = if (evaBuff < 0) "#FCA5A5" else "#BAE6FD"
            )
        )

        val thirdStat = if (unit.magicPower > 0 && unit.magicPower >= core.hitBase) {
            "✨魔${unit.magicPower}"
        } else if (unit.isAlly) {
            val hb = unit.currentWeapon().hitBase + unit.totalHitMod(unit.currentWeapon().attackKind == "melee")
            "⚔命+$hb"
        } else {
            val hf = if (engine.useMonsterFixedValue) "(${core.hitFixed})" else "+${core.hitBase}"
            "⚔命$hf"
        }
        statRow.addView(buildStatMiniBadge(context, thirdStat, bg = "#1E293B", fg = "#E2E8F0", marginEndDp = 0))
        card.addView(statRow)

        // 4段目：多部位HP または 有効バフ・状態異常タグ（存在する場合のみコンパクト表示）
        val extraBadges = mutableListOf<String>()
        if (unit.parts.size > 1) {
            unit.parts.forEach { pt ->
                val mark = if (pt.isDefeated) "×" else "${pt.currentHp}"
                extraBadges.add("${pt.name}:$mark(防${pt.defPoint})")
            }
        }
        unit.effects.take(3).forEach { ef ->
            val shortLbl = ef.label.substringBefore("(")
            extraBadges.add(shortLbl)
        }
        if (unit.coverTargetId != null) extraBadges.add("🛡かばう中")
        if (unit.withdrawPrepared) extraBadges.add("🏃離脱準備")

        if (extraBadges.isNotEmpty()) {
            card.addView(TextView(context).apply {
                text = extraBadges.joinToString(" · ")
                textSize = 9.2f
                setTextColor(Color.parseColor("#C4B5FD"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(context, 3), 0, 0)
            })
        }

        return card
    }

    private fun buildLabeledBarRow(
        context: Context,
        label: String,
        valueText: String,
        percent: Int,
        fillHex: String,
        trackHex: String
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 3), 0, 0)
        }
        row.addView(TextView(context).apply {
            text = label
            textSize = 9.5f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(dp(context, 20), ViewGroup.LayoutParams.WRAP_CONTENT)
        })

        val bgShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(context, 4f)
            setColor(Color.parseColor(trackHex))
        }
        val fgShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(context, 4f)
            setColor(Color.parseColor(fillHex))
        }
        val clip = ClipDrawable(fgShape, Gravity.START, ClipDrawable.HORIZONTAL)
        val layer = LayerDrawable(arrayOf(bgShape, clip)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }

        val pb = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = percent
            progressDrawable = layer
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 7), 1f).apply {
                marginEnd = dp(context, 5)
            }
        }
        row.addView(pb)

        row.addView(TextView(context).apply {
            text = valueText
            textSize = 9.5f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(Color.parseColor("#F1F5F9"))
        })
        return row
    }

    private fun buildStatMiniBadge(
        context: Context,
        textVal: String,
        bg: String,
        fg: String,
        marginEndDp: Int = 3
    ): View {
        return TextView(context).apply {
            text = textVal
            textSize = 9.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(fg))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(context, 4.5f)
                setColor(Color.parseColor(bg))
                setStroke(dp(context, 1), Color.parseColor("#334155"))
            }
            setPadding(dp(context, 4), dp(context, 1), dp(context, 4), dp(context, 1))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { if (marginEndDp > 0) marginEnd = dp(context, marginEndDp) }
        }
    }
}
