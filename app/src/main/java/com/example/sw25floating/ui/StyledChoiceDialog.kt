package com.example.sw25floating.ui

import android.content.Context
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * 視認性向上・カード分離型ダイアログ＆埋没防止アクションボタン共通ユーティリティ
 * - 標準 AlertDialog.setItems の「選択肢同士の継ぎ目がなく読みづらい」問題を解消し、
 *   各選択肢を明確な境界線・余白・番号バッジ・2階層タイポグラフィを持つ独立カードとして描画
 * - 標準 Material Button の内部 inset による2行テキスト下端切れ（埋没）を防止するカードボタンを生成
 */
object StyledChoiceDialog {

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private class MaxHeightScrollView(
        context: Context,
        private val maxHeightPx: Int
    ) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val cappedSpec = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST) {
                MeasureSpec.makeMeasureSpec(minOf(MeasureSpec.getSize(heightMeasureSpec), maxHeightPx), MeasureSpec.AT_MOST)
            } else {
                MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
            }
            super.onMeasure(widthMeasureSpec, cappedSpec)
        }
    }

    /**
     * AlertDialog.Builder と互換のビルダークラス（setItems を自動的に高視認性カードリストへ変換）
     */
    class Builder(private val context: Context) {
        private var titleText: String = ""
        private var subtitleText: String = ""
        private var headerView: View? = null
        private var itemList: List<String>? = null
        private var onItemPicked: DialogInterface.OnClickListener? = null
        private var cancelableFlag: Boolean = true

        private var negLabel: String = ""
        private var negListener: DialogInterface.OnClickListener? = null
        private var hasExplicitNeg: Boolean = false

        private var neuLabel: String = ""
        private var neuListener: DialogInterface.OnClickListener? = null

        private var posLabel: String = ""
        private var posListener: DialogInterface.OnClickListener? = null

        fun setTitle(title: CharSequence?): Builder {
            this.titleText = title?.toString().orEmpty()
            return this
        }

        fun setMessage(message: CharSequence?): Builder {
            this.subtitleText = message?.toString().orEmpty()
            return this
        }

        fun setHeaderView(view: View?): Builder {
            this.headerView = view
            return this
        }

        fun setView(view: View?): Builder = setHeaderView(view)

        fun setCancelable(cancelable: Boolean): Builder {
            this.cancelableFlag = cancelable
            return this
        }

        fun setItems(items: Array<out CharSequence>, listener: DialogInterface.OnClickListener?): Builder {
            this.itemList = items.map { it.toString() }
            this.onItemPicked = listener
            return this
        }

        fun setNegativeButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder {
            this.hasExplicitNeg = true
            this.negLabel = text?.toString().orEmpty()
            this.negListener = listener
            return this
        }

        fun setNeutralButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder {
            this.neuLabel = text?.toString().orEmpty()
            this.neuListener = listener
            return this
        }

        fun setPositiveButton(text: CharSequence?, listener: DialogInterface.OnClickListener?): Builder {
            this.posLabel = text?.toString().orEmpty()
            this.posListener = listener
            return this
        }

        fun create(): AlertDialog {
            val opts = itemList ?: emptyList()
            val effectiveCancel = if (hasExplicitNeg) negLabel else if (cancelableFlag) "閉じる" else ""
            return buildDialog(
                context = context,
                title = titleText,
                options = opts,
                subtitle = subtitleText,
                headerView = headerView,
                cancelLabel = effectiveCancel,
                onCancelClick = { dlg -> negListener?.onClick(dlg, DialogInterface.BUTTON_NEGATIVE) },
                cancelable = cancelableFlag,
                neutralLabel = neuLabel,
                onNeutral = if (neuLabel.isNotBlank()) { dlg -> neuListener?.onClick(dlg, DialogInterface.BUTTON_NEUTRAL) } else null,
                positiveLabel = posLabel,
                onPositive = if (posLabel.isNotBlank()) { dlg -> posListener?.onClick(dlg, DialogInterface.BUTTON_POSITIVE) } else null,
                onPicked = { dlg, idx -> onItemPicked?.onClick(dlg, idx) }
            )
        }

        fun show(): AlertDialog = create().also { it.show() }
    }

    fun buildSelectableCardDrawable(
        ctx: Context,
        normalBgHex: String,
        pressedBgHex: String,
        strokeHex: String,
        cornerDp: Int = 11,
        strokeWidthDp: Int = 1
    ): StateListDrawable {
        fun make(bg: String, border: String): GradientDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, cornerDp).toFloat()
            setColor(Color.parseColor(bg))
            setStroke(dp(ctx, strokeWidthDp), Color.parseColor(border))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), make(pressedBgHex, "#7DD3FC"))
            addState(intArrayOf(), make(normalBgHex, strokeHex))
        }
    }

    /**
     * 各選択肢が明確な枠線と間隔で区切られた高視認性リストダイアログを表示
     */
    fun show(
        ctx: Context,
        icon: String,
        title: String,
        subtitle: String = "",
        items: Array<String>,
        onPicked: (Int) -> Unit
    ): AlertDialog = show(
        context = ctx,
        title = if (icon.isNotBlank() && !title.startsWith(icon)) "$icon $title" else title,
        options = items.toList(),
        subtitle = subtitle,
        onPicked = onPicked
    )

    fun show(
        context: Context,
        title: String,
        options: List<String>,
        subtitle: String = "",
        headerView: View? = null,
        cancelLabel: String = "閉じる",
        cancelable: Boolean = true,
        neutralLabel: String = "",
        onNeutral: (() -> Unit)? = null,
        positiveLabel: String = "",
        onPositive: (() -> Unit)? = null,
        onPicked: (Int) -> Unit
    ): AlertDialog {
        return buildDialog(
            context = context,
            title = title,
            options = options,
            subtitle = subtitle,
            headerView = headerView,
            cancelLabel = cancelLabel,
            onCancelClick = null,
            cancelable = cancelable,
            neutralLabel = neutralLabel,
            onNeutral = if (neutralLabel.isNotBlank() && onNeutral != null) { _ -> onNeutral() } else null,
            positiveLabel = positiveLabel,
            onPositive = if (positiveLabel.isNotBlank() && onPositive != null) { _ -> onPositive() } else null,
            onPicked = { _, idx -> onPicked(idx) }
        ).also { it.show() }
    }

    private fun buildDialog(
        context: Context,
        title: String,
        options: List<String>,
        subtitle: String,
        headerView: View?,
        cancelLabel: String,
        onCancelClick: ((AlertDialog) -> Unit)?,
        cancelable: Boolean,
        neutralLabel: String,
        onNeutral: ((AlertDialog) -> Unit)?,
        positiveLabel: String,
        onPositive: ((AlertDialog) -> Unit)?,
        onPicked: (AlertDialog, Int) -> Unit
    ): AlertDialog {
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 8))
        }

        if (title.isNotBlank()) {
            outer.addView(TextView(context).apply {
                text = title
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setLineSpacing(dp(context, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#F8FAFC"))
                setPadding(dp(context, 2), 0, dp(context, 2), dp(context, if (subtitle.isNotBlank()) 6 else 10))
            })
        }

        if (subtitle.isNotBlank()) {
            outer.addView(TextView(context).apply {
                text = subtitle
                textSize = 11.5f
                setLineSpacing(dp(context, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(context, 8).toFloat()
                    setColor(Color.parseColor("#172033"))
                    setStroke(dp(context, 1), Color.parseColor("#334155"))
                }
                setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 10) }
            })
        }

        if (headerView != null) {
            (headerView.parent as? ViewGroup)?.removeView(headerView)
            outer.addView(
                headerView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 10) }
            )
        }

        var dlgRef: AlertDialog? = null

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(context, 4))
        }

        options.forEachIndexed { idx, rawText ->
            val (mainLine, subLine) = splitChoiceHeadlineAndSub(rawText)
            val (bgHex, pressedHex, borderHex, badgeHex) = resolveCardPalette(rawText)

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                background = buildSelectableCardDrawable(context, bgHex, pressedHex, borderHex, cornerDp = 11)
                setPadding(dp(context, 11), dp(context, 10), dp(context, 11), dp(context, 10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < options.lastIndex) bottomMargin = dp(context, 8)
                }
                setOnClickListener {
                    val active = dlgRef
                    active?.dismiss()
                    if (active != null) onPicked(active, idx)
                }
            }

            // 左番号ピルバッジ（選択肢の区切りを一目で判別可能にする）
            val numBadge = TextView(context).apply {
                text = "${idx + 1}"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor(badgeHex))
                }
                layoutParams = LinearLayout.LayoutParams(dp(context, 24), dp(context, 24)).apply {
                    marginEnd = dp(context, 10)
                }
            }
            card.addView(numBadge)

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(context).apply {
                text = mainLine
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setLineSpacing(dp(context, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#F8FAFC"))
            })
            if (subLine.isNotBlank()) {
                textCol.addView(TextView(context).apply {
                    text = subLine
                    textSize = 11.2f
                    setLineSpacing(dp(context, 1).toFloat(), 1f)
                    setTextColor(Color.parseColor("#93C5FD"))
                    setPadding(0, dp(context, 3), 0, 0)
                })
            }
            card.addView(textCol)

            // 右端シェブロン
            card.addView(TextView(context).apply {
                text = "›"
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#64748B"))
                setPadding(dp(context, 6), 0, dp(context, 2), 0)
            })

            listContainer.addView(card)
        }

        val screenH = context.resources.displayMetrics.heightPixels.coerceAtLeast(dp(context, 480))
        val maxScrollPx = (screenH * 0.58f).toInt()
        val scroll = MaxHeightScrollView(context, maxScrollPx).apply {
            isFillViewport = false
            addView(listContainer)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        outer.addView(scroll)

        val builder = AlertDialog.Builder(context)
            .setView(outer)
            .setCancelable(cancelable)

        if (cancelLabel.isNotBlank()) {
            builder.setNegativeButton(cancelLabel) { _, _ ->
                dlgRef?.let { onCancelClick?.invoke(it) }
            }
        }
        if (neutralLabel.isNotBlank() && onNeutral != null) {
            builder.setNeutralButton(neutralLabel) { _, _ ->
                dlgRef?.let { onNeutral.invoke(it) }
            }
        }
        if (positiveLabel.isNotBlank() && onPositive != null) {
            builder.setPositiveButton(positiveLabel) { _, _ ->
                dlgRef?.let { onPositive.invoke(it) }
            }
        }

        val dlg = builder.create()
        dlgRef = dlg
        return dlg
    }

    /**
     * 1行長文（「タイトル（補足・費用・効果）」や改行区切り）を見出し＋サブ情報へきれいに分割
     */
    fun splitChoiceHeadlineAndSub(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        if (trimmed.contains("\n")) {
            val first = trimmed.substringBefore("\n").trim()
            val rest = trimmed.substringAfter("\n").trim()
            return first to rest
        }
        val openIdx = trimmed.lastIndexOf('（')
        if (openIdx >= 5 && trimmed.endsWith("）")) {
            val head = trimmed.substring(0, openIdx).trim()
            val sub = trimmed.substring(openIdx + 1, trimmed.length - 1).trim()
            if (head.isNotEmpty() && sub.length >= 4) {
                return head to sub
            }
        }
        val halfOpenIdx = trimmed.lastIndexOf('(')
        if (halfOpenIdx >= 6 && trimmed.endsWith(")")) {
            val head = trimmed.substring(0, halfOpenIdx).trim()
            val sub = trimmed.substring(halfOpenIdx + 1, trimmed.length - 1).trim()
            if (head.isNotEmpty() && sub.length >= 5) {
                return head to sub
            }
        }
        return trimmed to ""
    }

    data class CardColors(
        val bgHex: String,
        val pressedHex: String,
        val borderHex: String,
        val badgeHex: String
    )

    fun resolveCardPalette(text: String): CardColors = when {
        text.contains("⚔") || text.contains("討伐") || text.contains("攻撃") || text.contains("決戦") ->
            CardColors("#2A151B", "#3F1D26", "#EF4444", "#DC2626")
        text.contains("🎲") || text.contains("判定") ->
            CardColors("#162844", "#1E3A5F", "#38BDF8", "#0284C7")
        text.contains("🌟") || text.contains("🏆") || text.contains("渡河許可証") || text.contains("成長") || text.contains("🤝") ->
            CardColors("#292012", "#3D2E16", "#F59E0B", "#D97706")
        text.contains("⛔") || text.startsWith("×") ->
            CardColors("#1E1B24", "#2D2736", "#64748B", "#475569")
        else ->
            CardColors("#1B263B", "#253654", "#3B82F6", "#2563EB")
    }

    /**
     * 埋没・文字切れゼロの高視認性アクションボタン（Material標準insetなし・自動折り返し対応）
     */
    fun makeActionCardButton(
        context: Context,
        title: String,
        subtitle: String = "",
        bgHex: String = "#0284C7",
        pressedHex: String = "#0369A1",
        borderHex: String = "#7DD3FC",
        textColorHex: String = "#FFFFFF",
        subColorHex: String = "#E0F2FE",
        minHeightDp: Int = 48,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = dp(context, minHeightDp)
            background = buildSelectableCardDrawable(context, bgHex, pressedHex, borderHex, cornerDp = 10)
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            addView(TextView(context).apply {
                text = title
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setLineSpacing(dp(context, 2).toFloat(), 1f)
                setTextColor(Color.parseColor(textColorHex))
            })
            if (subtitle.isNotBlank()) {
                addView(TextView(context).apply {
                    text = subtitle
                    textSize = 10.8f
                    gravity = Gravity.CENTER
                    setLineSpacing(dp(context, 1).toFloat(), 1f)
                    setTextColor(Color.parseColor(subColorHex))
                    setPadding(0, dp(context, 3), 0, 0)
                })
            }
            setOnClickListener { onClick() }
        }
    }

    /**
     * 3列コネクションボタン等（顔見知り / 友人 / 貴重な友人）が絶対に埋没しない2段カードチップ
     */
    fun makeTwoLineTierCard(
        context: Context,
        topLabel: String,
        bottomBadge: String,
        bgHex: String = "#1E293B",
        borderHex: String = "#F59E0B",
        topColorHex: String = "#F8FAFC",
        bottomColorHex: String = "#FBBF24",
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = dp(context, 54)
            background = buildSelectableCardDrawable(context, bgHex, "#29384F", borderHex, cornerDp = 10)
            setPadding(dp(context, 6), dp(context, 9), dp(context, 6), dp(context, 9))
            addView(TextView(context).apply {
                text = topLabel
                textSize = 11.8f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(topColorHex))
            })
            addView(TextView(context).apply {
                text = bottomBadge
                textSize = 10.8f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(bottomColorHex))
                setPadding(0, dp(context, 3), 0, 0)
            })
            setOnClickListener { onClick() }
        }
    }
}
