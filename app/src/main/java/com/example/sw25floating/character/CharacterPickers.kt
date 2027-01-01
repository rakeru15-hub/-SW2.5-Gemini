package com.example.sw25floating.character

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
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
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.data.MasterAccessory
import com.example.sw25floating.data.MasterArmor
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterFeat
import com.example.sw25floating.data.MasterWeapon
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.Sw25EquipSort
import com.example.sw25floating.ui.StyledChoiceDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * 現代的ボトムシートUIによる戦闘特技・技芸（練技/呪歌/騎芸/賦術/鼓咆/相域）・所持武具＆装飾品ピッカー群
 */
object CharacterPickers {

    private fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    private fun makeRoundedBg(
        context: Context,
        fillHex: String,
        strokeHex: String? = null,
        radiusDp: Int = 12,
        strokeDp: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, radiusDp).toFloat()
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null) {
            setStroke(dp(context, strokeDp).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun makePillBadge(
        context: Context,
        label: String,
        bgHex: String,
        fgHex: String,
        strokeHex: String? = null,
        textSizeSp: Float = 10f,
        padH: Int = 8,
        padV: Int = 3,
        marginEndDp: Int = 5
    ): TextView = TextView(context).apply {
        text = label
        textSize = textSizeSp
        isSingleLine = true
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor(fgHex))
        background = makeRoundedBg(context, bgHex, strokeHex, 999, 1)
        setPadding(dp(context, padH), dp(context, padV), dp(context, padH), dp(context, padV))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = dp(context, marginEndDp)
        }
    }

    private fun openExpandedBottomSheet(context: Context, contentView: View): BottomSheetDialog {
        val dialog = BottomSheetDialog(context)
        dialog.setContentView(contentView)
        dialog.setOnShowListener {
            val sheetView = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sheetView != null) {
                sheetView.setBackgroundColor(Color.TRANSPARENT)
                val beh = BottomSheetBehavior.from(sheetView)
                beh.state = BottomSheetBehavior.STATE_EXPANDED
                beh.skipCollapsed = true
            }
        }
        dialog.show()
        return dialog
    }

    private fun createBottomSheetFrame(
        context: Context,
        titleText: String,
        subtitleText: String?,
        actionPills: List<Pair<String, () -> Unit>>,
        onBuildHeaderExtras: (LinearLayout) -> Unit,
        listContainerOut: (LinearLayout) -> Unit
    ): LinearLayout {
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(context, "#0F172A", "#334155", 18, 1)
            setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 14))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        // ドラッグハンドル
        outer.addView(View(context).apply {
            background = makeRoundedBg(context, "#475569", null, 999, 0)
            layoutParams = LinearLayout.LayoutParams(dp(context, 42), dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 10)
            }
        })

        // タイトル＆上部アクションピル行
        val headRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(context).apply {
            text = titleText
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        actionPills.forEachIndexed { idx, (lbl, act) ->
            val isDanger = lbl.contains("クリア") || lbl.contains("外す") || lbl.contains("未装備")
            headRow.addView(TextView(context).apply {
                text = lbl
                textSize = 11f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (isDanger) "#FCA5A5" else "#E2E8F0"))
                background = makeRoundedBg(
                    context,
                    if (isDanger) "#450A0A" else "#1E293B",
                    if (isDanger) "#EF4444" else "#475569",
                    999,
                    1
                )
                setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx < actionPills.lastIndex) marginEnd = dp(context, 5)
                }
                setOnClickListener { act() }
            })
        }
        outer.addView(headRow)

        if (!subtitleText.isNullOrBlank()) {
            outer.addView(TextView(context).apply {
                text = subtitleText
                textSize = 11f
                setTextColor(Color.parseColor("#93C5FD"))
                setPadding(0, dp(context, 4), 0, 0)
            })
        }

        onBuildHeaderExtras(outer)

        val screenH = context.resources.displayMetrics.heightPixels
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * 0.58f).toInt().coerceAtLeast(dp(context, 300))
            ).apply {
                topMargin = dp(context, 8)
            }
        }
        val listBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(context, 18))
        }
        scroll.addView(listBox)
        outer.addView(scroll)
        listContainerOut(listBox)
        return outer
    }

    private fun createModernSearchBar(
        context: Context,
        hintText: String,
        onQueryChanged: (String) -> Unit
    ): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeRoundedBg(context, "#1E293B", "#334155", 10, 1)
            setPadding(dp(context, 10), dp(context, 2), dp(context, 8), dp(context, 2))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 8) }
        }
        bar.addView(TextView(context).apply {
            text = "🔍"
            textSize = 12.5f
            setPadding(0, 0, dp(context, 6), 0)
        })
        val clearBtn = TextView(context).apply {
            text = "✕"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(context, 8), dp(context, 4), dp(context, 6), dp(context, 4))
            visibility = View.GONE
        }
        val input = EditText(context).apply {
            hint = hintText
            textSize = 12.5f
            setSingleLine(true)
            background = null
            setTextColor(Color.parseColor("#F8FAFC"))
            setHintTextColor(Color.parseColor("#64748B"))
            setPadding(0, dp(context, 7), 0, dp(context, 7))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        clearBtn.setOnClickListener { input.setText("") }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty()
                clearBtn.visibility = if (q.isNotEmpty()) View.VISIBLE else View.GONE
                onQueryChanged(q.trim())
            }
        })
        bar.addView(input)
        bar.addView(clearBtn)
        return bar
    }

    // =========================================================================
    // 1. 戦闘特技ピッカー（現代的ボトムシート＋技能適性おすすめ＋カテゴリチップ）
    // =========================================================================
    private fun isFeatRecommendedForSheet(feat: MasterFeat, sheet: CharacterSheet): Boolean {
        val n = feat.name
        val hasCaster = CharacterSheet.MAGIC_SKILL_KEYS.any { sheet.skillLevel(it) > 0 }
        val hasOffensiveCaster = listOf("lvSor", "lvFai", "lvMag", "lvDru", "lvDem", "lvAby", "lvPri").any { sheet.skillLevel(it) > 0 }
        val hasMelee = listOf("lvFig", "lvGra", "lvBat", "lvFen", "lvVit").any { sheet.skillLevel(it) > 0 }
        val hasLightMelee = listOf("lvGra", "lvBat", "lvFen").any { sheet.skillLevel(it) > 0 }
        val hasHeavyFront = sheet.skillLevel("lvFig") > 0
        val hasShooter = sheet.skillLevel("lvSho") > 0
        val hasBard = sheet.skillLevel("lvBar") > 0
        val hasWar = sheet.skillLevel("lvWar") > 0
        val hasAlc = sheet.skillLevel("lvAlc") > 0

        if (hasCaster) {
            if (n.contains("ターゲッティング") || n.contains("魔法拡大") || n.contains("MP軽減") ||
                n.contains("魔力強化") || n.contains("鷹の目") || n.contains("魔法収束") || n.contains("魔法制御")
            ) return true
            if (hasOffensiveCaster && (n.contains("バイオレントキャスト") || n.contains("クリティカルキャスト"))) return true
        }
        if (hasShooter) {
            if (n.contains("ターゲッティング") || n.contains("精密射撃") || n.contains("鷹の目") ||
                n.contains("武器習熟") || n.contains("狙撃") || n.contains("両手利き") || n.contains("二刀流")
            ) return true
        }
        if (hasMelee) {
            if (n.contains("全力攻撃") || n.contains("武器習熟") || n.contains("防具習熟") ||
                n.contains("頑強") || n.contains("薙ぎ払い") || n.contains("斬り返し")
            ) return true
            if (hasLightMelee && (n.contains("必殺攻撃") || n.contains("回避行動") || n.contains("両手利き") || n.contains("二刀流") || n.contains("変幻自在"))) return true
            if (hasHeavyFront && (n.contains("かばう") || n.contains("ガーディアン") || n.contains("ディフェンススタンス") || n.contains("防具習熟"))) return true
        }
        if (hasBard && (n.contains("呪歌追加") || n.contains("楽素転換"))) return true
        if (hasWar && (n.contains("鼓咆陣率追加") || n.contains("軍師の知略"))) return true
        if (hasAlc && n.contains("カード軽減")) return true
        return false
    }

    fun showFeatSlotPicker(
        context: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        slotTitle: String,
        currentValue: String,
        onlyDeclaration: Boolean = false,
        slotLevel: Int = sheet.adventurerLevel(),
        alreadyPickedFeats: Set<String> = emptySet(),
        isBattleDancerExtraSlot: Boolean = false,
        onSelected: (String) -> Unit
    ) {
        val allowVag = sheet.allowVagrantFeats || sheet.isVagrant
        val allFeats = db.searchFeats("")
            .filter { it.featType != "auto" }
            .filter { !onlyDeclaration || it.featType == "declaration" }
            .filter { !isBattleDancerExtraSlot || Sw25Calc.isEligibleForBattleDancerExtraSlot(it, allowVag) }

        val normPickedSet = alreadyPickedFeats
            .map { it.removePrefix("《").removeSuffix("》").trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        val normCurrent = currentValue.removePrefix("《").removeSuffix("》").trim()

        data class FeatCandidate(
            val feat: MasterFeat,
            val unmetReason: String?,
            val isRecommended: Boolean,
            val isCurrent: Boolean,
            val isMasteryOrMagic: String // "decl" | "passive" | "mastery" | "magic" | "vagrant"
        )

        val evaluatedAll = allFeats.map { f ->
            val isWildcard = f.name.contains("**") || f.name.contains("＊＊")
            val cleanFeatName = f.name.removePrefix("《").removeSuffix("》").trim()
            val isCurrent = cleanFeatName.isNotEmpty() && (cleanFeatName == normCurrent || (isWildcard && normCurrent.startsWith(cleanFeatName.substringBefore("*").substringBefore("＊"))))
            val isDup = !isWildcard && !isCurrent && cleanFeatName in normPickedSet
            val baseUnmet = Sw25Calc.checkFeatPrerequisiteUnmetReason(f, sheet)
            val slotUnmet = if (baseUnmet == null && f.prerequisitesJson.contains("level")) {
                val reqDigits = Regex("([0-9]+)").find(f.prerequisitesJson)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                if (reqDigits > slotLevel) "Lv.${reqDigits}枠以降で習得可" else null
            } else null
            val unmet = when {
                isDup -> "他枠で習得済み"
                baseUnmet != null -> baseUnmet
                slotUnmet != null -> slotUnmet
                else -> null
            }
            val subKind = when {
                Sw25Calc.isVagrantExclusiveFeat(f) -> "vagrant"
                f.name.contains("習熟") || f.name.contains("達人") -> "mastery"
                f.name.contains("魔法") || f.name.contains("キャスト") || f.name.contains("魔力") || f.name.contains("MP軽減") || f.name.contains("ターゲッティング") -> "magic"
                f.featType == "declaration" -> "decl"
                else -> "passive"
            }
            FeatCandidate(
                feat = f,
                unmetReason = unmet,
                isRecommended = isFeatRecommendedForSheet(f, sheet),
                isCurrent = isCurrent,
                isMasteryOrMagic = subKind
            )
        }

        var dialogRef: BottomSheetDialog? = null
        var queryText = ""
        var activeFilter = "all" // "all" | "rec" | "decl" | "passive" | "mastery" | "magic" | "vagrant"
        var showUnmetLocal = sheet.showUnmetRequirements
        lateinit var listContainer: LinearLayout
        lateinit var chipStripContainer: LinearLayout
        lateinit var countHintTv: TextView

        fun rebuildList() {
            chipStripContainer.removeAllViews()
            val filterDefs = buildList {
                add("all" to "すべて")
                add("rec" to "★適性おすすめ")
                if (!onlyDeclaration) {
                    add("decl" to "⚡宣言特技")
                    add("passive" to "🛡常時特技")
                    add("mastery" to "⚔習熟・強化")
                    add("magic" to "✦魔法・射撃")
                }
                if (allowVag) add("vagrant" to "🦅ヴァグランツ")
            }
            filterDefs.forEach { (key, title) ->
                val sel = activeFilter == key
                chipStripContainer.addView(TextView(context).apply {
                    text = title
                    textSize = 11f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#CBD5E1"))
                    background = makeRoundedBg(
                        context,
                        if (sel) "#0284C7" else "#1E293B",
                        if (sel) "#38BDF8" else "#334155",
                        999,
                        1
                    )
                    setPadding(dp(context, 11), dp(context, 6), dp(context, 11), dp(context, 6))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(context, 6) }
                    setOnClickListener {
                        activeFilter = key
                        rebuildList()
                    }
                })
            }
            // 条件未達表示トグルピル
            chipStripContainer.addView(TextView(context).apply {
                text = if (showUnmetLocal) "🔒条件未達も表示:ON" else "🔒条件未達を表示"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (showUnmetLocal) "#FCD34D" else "#94A3B8"))
                background = makeRoundedBg(
                    context,
                    if (showUnmetLocal) "#451A03" else "#1E293B",
                    if (showUnmetLocal) "#F59E0B" else "#334155",
                    999,
                    1
                )
                setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                setOnClickListener {
                    showUnmetLocal = !showUnmetLocal
                    rebuildList()
                }
            })

            val q = queryText.lowercase()
            val visible = evaluatedAll
                .filter { showUnmetLocal || it.unmetReason == null || it.isCurrent }
                .filter { c ->
                    when (activeFilter) {
                        "rec" -> c.isRecommended
                        "decl" -> c.feat.featType == "declaration"
                        "passive" -> c.feat.featType != "declaration"
                        "mastery" -> c.isMasteryOrMagic == "mastery"
                        "magic" -> c.isMasteryOrMagic == "magic"
                        "vagrant" -> c.isMasteryOrMagic == "vagrant"
                        else -> true
                    }
                }
                .filter { c ->
                    q.isEmpty() || c.feat.name.lowercase().contains(q) || c.feat.description.lowercase().contains(q)
                }
                .sortedWith(
                    compareByDescending<FeatCandidate> { it.isCurrent }
                        .thenBy { it.unmetReason != null }
                        .thenByDescending { it.isRecommended }
                )

            val eligibleCnt = visible.count { it.unmetReason == null }
            countHintTv.text = "習得可能 ${eligibleCnt} 件 ／ 表示 ${visible.size} 件" +
                (if (currentValue.isNotBlank()) "  ｜  現在: $currentValue" else "")

            listContainer.removeAllViews()
            if (visible.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "該当する戦闘特技が見つかりません。フィルタや検索語を変更するか「🔒条件未達を表示」をONにしてください。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 16), dp(context, 8), dp(context, 16))
                })
                return
            }

            for (cand in visible) {
                val f = cand.feat
                val isDecl = f.featType == "declaration"
                val isLocked = cand.unmetReason != null
                val cardBg = when {
                    cand.isCurrent -> "#064E3B"
                    isLocked -> "#111827"
                    cand.isRecommended -> "#172554"
                    else -> "#1E293B"
                }
                val cardStroke = when {
                    cand.isCurrent -> "#34D399"
                    isLocked -> "#334155"
                    cand.isRecommended -> "#38BDF8"
                    else -> "#334155"
                }

                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg(context, cardBg, cardStroke, 12, if (cand.isCurrent || cand.isRecommended) 2 else 1)
                    setPadding(dp(context, 11), dp(context, 9), dp(context, 11), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(context, 7) }
                    alpha = if (isLocked) 0.72f else 1.0f
                    setOnClickListener {
                        if (cand.unmetReason != null) {
                            Toast.makeText(context, "「${f.name}」は習得条件を満たしていません（${cand.unmetReason}）", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        if (f.name.contains("**") || f.name.contains("＊＊")) {
                            dialogRef?.dismiss()
                            showMasteryCategorySubPicker(context, sheet, f.name, normPickedSet, onSelected)
                        } else {
                            onSelected(f.name)
                            dialogRef?.dismiss()
                        }
                    }
                }

                val row1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row1.addView(
                    makePillBadge(
                        context = context,
                        label = if (isDecl) "⚡ 宣言" else "🛡 常時",
                        bgHex = if (isDecl) "#78350F" else "#065F46",
                        fgHex = if (isDecl) "#FDE68A" else "#A7F3D0"
                    )
                )
                if (Sw25Calc.isVagrantExclusiveFeat(f)) {
                    row1.addView(makePillBadge(context, "🦅 OPB", "#4C1D95", "#DDD6FE"))
                }
                row1.addView(TextView(context).apply {
                    text = f.name
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (isLocked) "#94A3B8" else "#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                when {
                    cand.isCurrent -> row1.addView(makePillBadge(context, "✓ 習得中", "#059669", "#FFFFFF", marginEndDp = 0))
                    isLocked -> row1.addView(makePillBadge(context, "🔒 ${cand.unmetReason}", "#450A0A", "#FCA5A5", marginEndDp = 0))
                    cand.isRecommended -> row1.addView(makePillBadge(context, "★おすすめ", "#0369A1", "#E0F2FE", marginEndDp = 0))
                }
                card.addView(row1)

                card.addView(TextView(context).apply {
                    text = f.description.trim()
                    textSize = 11.5f
                    setLineSpacing(dp(context, 2).toFloat(), 1f)
                    setTextColor(Color.parseColor(if (isLocked) "#64748B" else "#CBD5E1"))
                    setPadding(0, dp(context, 5), 0, 0)
                })

                listContainer.addView(card)
            }
        }

        val subtitle = when {
            isBattleDancerExtraSlot -> "バトルダンサー専用・追加宣言特技枠（奇数Lvで上位特技へ自動成長／《全力攻撃》はⅡ上限）"
            onlyDeclaration -> "宣言特技専用枠 — 戦闘中に宣言して発動する特技から選択"
            else -> "冒険者 Lv.$slotLevel 習得枠 — 技能適性に合う特技には「★おすすめ」が表示されます"
        }

        val root = createBottomSheetFrame(
            context = context,
            titleText = "⚡ $slotTitle を習得",
            subtitleText = subtitle,
            actionPills = buildList {
                add("自由入力" to {
                    dialogRef?.dismiss()
                    showFreeTextFeatDialog(context, slotTitle, currentValue, onSelected)
                })
                if (currentValue.isNotBlank()) {
                    add("枠クリア" to {
                        onSelected("")
                        dialogRef?.dismiss()
                    })
                }
                add("閉じる" to { dialogRef?.dismiss() })
            },
            onBuildHeaderExtras = { headerParent ->
                headerParent.addView(
                    createModernSearchBar(context, "特技名・効果（拡大・習熟・かばう等）で検索") { q ->
                        queryText = q
                        rebuildList()
                    }
                )
                val hsv = HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(context, 8) }
                }
                chipStripContainer = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                hsv.addView(chipStripContainer)
                headerParent.addView(hsv)

                countHintTv = TextView(context).apply {
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 2), dp(context, 6), dp(context, 2), 0)
                }
                headerParent.addView(countHintTv)
            },
            listContainerOut = { listContainer = it }
        )

        rebuildList()
        dialogRef = openExpandedBottomSheet(context, root)
    }

    private fun showMasteryCategorySubPicker(
        context: Context,
        sheet: CharacterSheet,
        templateName: String,
        alreadyPickedClean: Set<String> = emptySet(),
        onSelected: (String) -> Unit
    ) {
        val isArmor = templateName.contains("防具")
        val isMagicMp = templateName.contains("MP軽減")
        val isTierS = templateName.contains("習熟S") || templateName.contains("習熟Ｓ")
        val featsText = sheet.allFeatNamesCombined()

        val rawCats: List<String> = when {
            isMagicMp -> CharacterSheet.SKILL_DEFS
                .filter { it.key in CharacterSheet.MAGIC_SKILL_KEYS }
                .map { it.name }
            isArmor -> listOf("非金属鎧", "金属鎧", "盾")
            else -> Sw25EquipSort.WEAPON_CATEGORIES
        }

        val masteredA = if (isArmor) {
            Sw25EquipRules.extractMasteredCategories(featsText, "防具", "A")
        } else {
            Sw25EquipRules.extractMasteredCategories(featsText, "武器", "A")
        }

        // 現在キャラクターが装備・習得しているカテゴリを先頭おすすめ表示
        val usedBySheet: Set<String> = when {
            isMagicMp -> CharacterSheet.SKILL_DEFS
                .filter { it.key in CharacterSheet.MAGIC_SKILL_KEYS && sheet.skillLevel(it.key) > 0 }
                .map { it.name }.toSet()
            isArmor -> sheet.armors.filter { it.name.isNotBlank() }.map { it.category }.toSet()
            else -> sheet.weapons.filter { it.name.isNotBlank() && it.name != "パンチ" }.map { it.category }.toSet()
        }

        var dialogRef: BottomSheetDialog? = null
        lateinit var listBox: LinearLayout

        val sortedCats = rawCats.sortedWith(
            compareByDescending<String> { !isTierS || it in masteredA }
                .thenByDescending { it in usedBySheet }
        )

        val root = createBottomSheetFrame(
            context = context,
            titleText = "🎯 $templateName の対象選択",
            subtitleText = if (isTierS) "習熟Sの習得には、同じカテゴリの習熟Aが必要です" else "現在使用中・習得中の対象には「★使用中」が表示されます",
            actionPills = listOf("キャンセル" to { dialogRef?.dismiss() }),
            onBuildHeaderExtras = {},
            listContainerOut = { listBox = it }
        )

        for (cat in sortedCats) {
            val replaced = templateName.replace("**", cat).replace("＊＊", cat)
            val cleanRep = replaced.removePrefix("《").removeSuffix("》").trim()
            val missingA = isTierS && cat !in masteredA
            val isDup = cleanRep in alreadyPickedClean
            val inUse = cat in usedBySheet
            val locked = (missingA && !sheet.showUnmetRequirements) || isDup

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = makeRoundedBg(
                    context,
                    if (inUse && !locked) "#172554" else "#1E293B",
                    if (inUse && !locked) "#38BDF8" else "#334155",
                    11,
                    1
                )
                setPadding(dp(context, 12), dp(context, 11), dp(context, 12), dp(context, 11))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(context, 6) }
                alpha = if (locked) 0.65f else 1f
                setOnClickListener {
                    if (missingA && !sheet.showUnmetRequirements) {
                        Toast.makeText(context, "先に同カテゴリの習熟A（《${if (isArmor) "防具" else "武器"}習熟A/$cat》）を習得してください", Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (isDup) {
                        Toast.makeText(context, "「$replaced」は既に別の特技枠で習得済みです", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    onSelected(replaced)
                    dialogRef?.dismiss()
                }
            }
            card.addView(TextView(context).apply {
                text = replaced
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            when {
                isDup -> card.addView(makePillBadge(context, "習得済", "#334155", "#94A3B8", marginEndDp = 0))
                missingA -> card.addView(makePillBadge(context, "🔒 要:習熟A", "#450A0A", "#FCA5A5", marginEndDp = 0))
                inUse -> card.addView(makePillBadge(context, "★使用中", "#0369A1", "#E0F2FE", marginEndDp = 0))
            }
            listBox.addView(card)
        }

        dialogRef = openExpandedBottomSheet(context, root)
    }

    private fun showFreeTextFeatDialog(
        context: Context,
        slotTitle: String,
        currentValue: String,
        onSelected: (String) -> Unit
    ) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 6))
        }
        val input = EditText(context).apply {
            setText(currentValue)
            hint = "例: 《武器習熟A/ソード》"
            setSingleLine(true)
            setTextColor(Color.parseColor("#F8FAFC"))
            setHintTextColor(Color.parseColor("#64748B"))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
        }
        box.addView(input)
        AlertDialog.Builder(context)
            .setTitle("$slotTitle（自由入力）")
            .setView(box)
            .setPositiveButton("決定") { _, _ ->
                val raw = input.text.toString().trim()
                val formatted = if (raw.isNotEmpty() && !raw.startsWith("《") && !raw.startsWith("△") && !raw.startsWith("●")) {
                    "《$raw》"
                } else {
                    raw
                }
                onSelected(formatted)
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 2. 技芸（練技・呪歌/終律・騎芸・賦術・鼓咆/陣率・相域）モダンボトムシートピッカー
    // =========================================================================
    fun showArtSlotPicker(
        context: Context,
        db: Sw25Database,
        artCategoryKey: String,
        skillLv: Int,
        showUnmet: Boolean,
        slotLabel: String,
        currentValue: String,
        slotAcquireLv: Int = skillLv,
        alreadyPickedNames: Set<String> = emptySet(),
        onSelected: (String) -> Unit
    ) {
        val targetTypes = when (artCategoryKey) {
            "呪歌" -> listOf("呪歌", "終律")
            "鼓咆" -> listOf("鼓咆", "陣率")
            else -> listOf(artCategoryKey)
        }
        val allArts = targetTypes.flatMap { t -> db.searchArts("", t) }
        val normPicked = alreadyPickedNames
            .map { it.removePrefix("【").removeSuffix("】").trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        val normCurrent = currentValue.removePrefix("【").removeSuffix("】").trim()

        data class ArtCandidate(
            val art: MasterArt,
            val unmetReason: String?,
            val prereq: String?,
            val isCurrent: Boolean
        )

        val evaluated = allArts.map { a ->
            val cleanName = a.name.removePrefix("【").removeSuffix("】").trim()
            val isCurrent = cleanName.isNotEmpty() && cleanName == normCurrent
            val reqLv = a.level
            val prereq = CharacterSheet.extractArtPrerequisite(a)
            val unmetReason = when {
                !isCurrent && cleanName in normPicked -> "他枠で習得済み"
                reqLv > skillLv -> "要技能Lv.$reqLv（現在Lv.$skillLv）"
                reqLv > slotAcquireLv -> "Lv.${reqLv}枠以降で習得可（この枠はLv.${slotAcquireLv}枠）"
                prereq != null && prereq !in normPicked -> "要前提:【$prereq】"
                else -> null
            }
            ArtCandidate(a, unmetReason, prereq, isCurrent)
        }

        var dialogRef: BottomSheetDialog? = null
        var queryText = ""
        var activeSubFilter = "all"
        var showUnmetLocal = showUnmet
        lateinit var listContainer: LinearLayout
        lateinit var chipStrip: LinearLayout
        lateinit var countHintTv: TextView

        fun rebuildArts() {
            chipStrip.removeAllViews()
            val chips = buildList {
                add("all" to "すべて")
                if (targetTypes.size >= 2) {
                    targetTypes.forEach { t -> add("type:$t" to t) }
                }
                val distinctLvs = allArts.map { it.level }.distinct().sorted()
                distinctLvs.forEach { lv -> add("lv:$lv" to "Lv.$lv") }
            }
            chips.forEach { (key, lbl) ->
                val sel = activeSubFilter == key
                chipStrip.addView(TextView(context).apply {
                    text = lbl
                    textSize = 11f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#CBD5E1"))
                    background = makeRoundedBg(context, if (sel) "#0284C7" else "#1E293B", if (sel) "#38BDF8" else "#334155", 999, 1)
                    setPadding(dp(context, 11), dp(context, 6), dp(context, 11), dp(context, 6))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(context, 6)
                    }
                    setOnClickListener {
                        activeSubFilter = key
                        rebuildArts()
                    }
                })
            }
            chipStrip.addView(TextView(context).apply {
                text = if (showUnmetLocal) "🔒未達表示:ON" else "🔒未達も表示"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (showUnmetLocal) "#FCD34D" else "#94A3B8"))
                background = makeRoundedBg(context, if (showUnmetLocal) "#451A03" else "#1E293B", if (showUnmetLocal) "#F59E0B" else "#334155", 999, 1)
                setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                setOnClickListener {
                    showUnmetLocal = !showUnmetLocal
                    rebuildArts()
                }
            })

            val q = queryText.lowercase()
            val visible = evaluated
                .filter { showUnmetLocal || it.unmetReason == null || it.isCurrent }
                .filter { c ->
                    when {
                        activeSubFilter.startsWith("type:") -> c.art.artType == activeSubFilter.removePrefix("type:")
                        activeSubFilter.startsWith("lv:") -> c.art.level == activeSubFilter.removePrefix("lv:").toIntOrNull()
                        else -> true
                    }
                }
                .filter { c ->
                    q.isEmpty() || c.art.name.lowercase().contains(q) || c.art.summary.lowercase().contains(q)
                }
                .sortedWith(
                    compareByDescending<ArtCandidate> { it.isCurrent }
                        .thenBy { it.unmetReason != null }
                        .thenBy { it.art.level }
                )

            countHintTv.text = "習得可能 ${visible.count { it.unmetReason == null }} 件 ／ 表示 ${visible.size} 件（1レベル1枠・重複不可）"

            listContainer.removeAllViews()
            if (visible.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "該当する${artCategoryKey}がありません。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 16), dp(context, 8), dp(context, 16))
                })
                return
            }

            for (cand in visible) {
                val a = cand.art
                val locked = cand.unmetReason != null
                val formatted = if (a.name.startsWith("【")) a.name else "【${a.name}】"
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg(
                        context,
                        if (cand.isCurrent) "#064E3B" else if (locked) "#111827" else "#1E293B",
                        if (cand.isCurrent) "#34D399" else "#334155",
                        12,
                        if (cand.isCurrent) 2 else 1
                    )
                    setPadding(dp(context, 11), dp(context, 9), dp(context, 11), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 7)
                    }
                    alpha = if (locked) 0.72f else 1f
                    setOnClickListener {
                        if (cand.unmetReason != null) {
                            Toast.makeText(context, "「${a.name}」はこの枠に習得できません（${cand.unmetReason}）", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        onSelected(formatted)
                        dialogRef?.dismiss()
                    }
                }
                val r1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(makePillBadge(context, "${a.artType} Lv.${a.level}", "#0C4A6E", "#7DD3FC"))
                if (cand.prereq != null && !locked) {
                    r1.addView(makePillBadge(context, "前提:${cand.prereq}", "#312E81", "#C4B5FD"))
                }
                r1.addView(TextView(context).apply {
                    text = formatted
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                when {
                    cand.isCurrent -> r1.addView(makePillBadge(context, "✓ 習得中", "#059669", "#FFFFFF", marginEndDp = 0))
                    locked -> r1.addView(makePillBadge(context, "🔒 ${cand.unmetReason}", "#450A0A", "#FCA5A5", marginEndDp = 0))
                }
                card.addView(r1)
                card.addView(TextView(context).apply {
                    text = a.summary.trim()
                    textSize = 11.5f
                    setLineSpacing(dp(context, 2).toFloat(), 1f)
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(context, 4), 0, 0)
                })
                listContainer.addView(card)
            }
        }

        val root = createBottomSheetFrame(
            context = context,
            titleText = "✨ $slotLabel を選択",
            subtitleText = "この枠の上限レベル: Lv.$slotAcquireLv 以下（現在技能 Lv.$skillLv）",
            actionPills = buildList {
                if (currentValue.isNotBlank()) {
                    add("枠クリア" to {
                        onSelected("")
                        dialogRef?.dismiss()
                    })
                }
                add("閉じる" to { dialogRef?.dismiss() })
            },
            onBuildHeaderExtras = { parent ->
                parent.addView(createModernSearchBar(context, "${artCategoryKey}名・効果で検索") { q ->
                    queryText = q
                    rebuildArts()
                })
                val hsv = HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(context, 8)
                    }
                }
                chipStrip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                hsv.addView(chipStrip)
                parent.addView(hsv)

                countHintTv = TextView(context).apply {
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 2), dp(context, 6), dp(context, 2), 0)
                }
                parent.addView(countHintTv)
            },
            listContainerOut = { listContainer = it }
        )

        rebuildArts()
        dialogRef = openExpandedBottomSheet(context, root)
    }

    // =========================================================================
    // 3. 所持武器ピッカー（全カテゴリ横断チップ＋装備ルール適合チェック・現代的ボトムシート）
    // =========================================================================
    fun showCategoryWeaponPicker(
        context: Context,
        sheet: CharacterSheet,
        currentWeaponCardIndex: Int,
        category: String,
        candidatesInCategory: List<MasterWeapon>,
        currentName: String,
        preferredSkillKey: String = "",
        onOpenShop: (() -> Unit)? = null,
        allMasterWeaponsPool: List<MasterWeapon>? = null,
        onSelected: (MasterWeapon?) -> Unit
    ) {
        data class EvaluatedWeapon(
            val weapon: MasterWeapon,
            val eval: Sw25EquipRules.WeaponCheckResult,
            val isFreeInnate: Boolean,
            val ownedQty: Int,
            val usedElsewhere: Int
        )

        fun sameModeEquippedElsewhereCount(w: MasterWeapon): Int =
            sheet.weapons.withIndex().count { (idx, entry) ->
                idx != currentWeaponCardIndex && entry.name == w.name && entry.usage == w.usage
            }

        val masterPool = (allMasterWeaponsPool?.takeIf { it.isNotEmpty() } ?: candidatesInCategory)
        val ownedAll = masterPool
            .filter { sheet.ownedWeaponQuantity(it) > 0 }
            .sortedWith(Sw25EquipSort.weaponComparator)
            .map { w ->
                val isFree = w.name in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES || (w.price != null && w.price == 0)
                EvaluatedWeapon(
                    weapon = w,
                    eval = Sw25EquipRules.evaluateWeaponEligibility(
                        sheet = sheet,
                        mw = w,
                        weaponSlotIndex = currentWeaponCardIndex,
                        preferredSkillKey = preferredSkillKey
                    ),
                    isFreeInnate = isFree,
                    ownedQty = sheet.ownedWeaponQuantity(w),
                    usedElsewhere = sameModeEquippedElsewhereCount(w)
                )
            }

        // 購入済み武器（生来武器以外）があればデフォルトで「購入所持すべて」を表示し、カテゴリ事前切替の手間をゼロにする
        val purchasedCount = ownedAll.count { !it.isFreeInnate }
        var selectedCatChip = if (purchasedCount > 0) "__PURCHASED__" else "__ALL__"
        var showIneligible = ownedAll.none { it.eval.canEquip }
        var queryText = ""
        var dialogRef: BottomSheetDialog? = null
        lateinit var listContainer: LinearLayout
        lateinit var chipStrip: LinearLayout
        lateinit var countHintTv: TextView

        fun rebuildWeapons() {
            chipStrip.removeAllViews()
            val distinctCats = ownedAll.map { it.weapon.displayCategory }.distinct()
            val catTabs = buildList {
                if (purchasedCount > 0) add("__PURCHASED__" to "★所持武器($purchasedCount)")
                add("__ALL__" to "生来含む全て(${ownedAll.size})")
                distinctCats.forEach { c -> add(c to c) }
            }
            catTabs.forEach { (key, title) ->
                val sel = selectedCatChip == key
                chipStrip.addView(TextView(context).apply {
                    text = title
                    textSize = 11f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#CBD5E1"))
                    background = makeRoundedBg(context, if (sel) "#0284C7" else "#1E293B", if (sel) "#38BDF8" else "#334155", 999, 1)
                    setPadding(dp(context, 11), dp(context, 6), dp(context, 11), dp(context, 6))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(context, 6)
                    }
                    setOnClickListener {
                        selectedCatChip = key
                        rebuildWeapons()
                    }
                })
            }
            val blockedTotal = ownedAll.count { !it.eval.canEquip }
            if (blockedTotal > 0) {
                chipStrip.addView(TextView(context).apply {
                    text = if (showIneligible) "🔒装備不可も表示:ON" else "🔒装備不可($blockedTotal)"
                    textSize = 10.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (showIneligible) "#FCD34D" else "#94A3B8"))
                    background = makeRoundedBg(context, if (showIneligible) "#451A03" else "#1E293B", if (showIneligible) "#F59E0B" else "#334155", 999, 1)
                    setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
                    setOnClickListener {
                        showIneligible = !showIneligible
                        rebuildWeapons()
                    }
                })
            }

            val q = queryText.lowercase()
            val filtered = ownedAll
                .filter { ew ->
                    when (selectedCatChip) {
                        "__PURCHASED__" -> !ew.isFreeInnate
                        "__ALL__" -> true
                        else -> ew.weapon.displayCategory == selectedCatChip
                    }
                }
                .filter { showIneligible || it.eval.canEquip }
                .filter { ew ->
                    q.isEmpty() || ew.weapon.name.lowercase().contains(q) ||
                        ew.weapon.displayCategory.lowercase().contains(q) ||
                        ew.weapon.usage.lowercase().contains(q)
                }

            countHintTv.text = "装備可能 ${filtered.count { it.eval.canEquip }} 件 ／ 所持金 ${sheet.money} G"
            listContainer.removeAllViews()

            if (onOpenShop != null) {
                listContainer.addView(Button(context).apply {
                    text = "🛒 ショップで新しい武器を購入・売却する"
                    isAllCaps = false
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                    minHeight = dp(context, 40)
                    setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 8)
                    }
                    setOnClickListener {
                        dialogRef?.dismiss()
                        onOpenShop.invoke()
                    }
                })
            }

            if (filtered.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "該当する所持武器がありません。「生来含む全て」チップに切り替えるか、ショップで武器を購入してください。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 14), dp(context, 8), dp(context, 14))
                })
                return
            }

            for (ew in filtered) {
                val w = ew.weapon
                val isCur = w.name == currentName
                val canEq = ew.eval.canEquip
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg(
                        context,
                        if (isCur && canEq) "#064E3B" else if (!canEq) "#111827" else "#1E293B",
                        if (isCur && canEq) "#34D399" else "#334155",
                        12,
                        if (isCur && canEq) 2 else 1
                    )
                    setPadding(dp(context, 11), dp(context, 9), dp(context, 11), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 7)
                    }
                    alpha = if (canEq) 1f else 0.7f
                    setOnClickListener {
                        if (!canEq) {
                            Toast.makeText(context, "「${w.name}」は装備できません: ${ew.eval.reason}", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        if (!ew.isFreeInnate && ew.usedElsewhere >= ew.ownedQty) {
                            Toast.makeText(context, "「${w.name}(${w.usage})」の所持数(${ew.ownedQty}本)を超えています", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        onSelected(w)
                        dialogRef?.dismiss()
                    }
                }

                val r1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(makePillBadge(context, "${w.displayRank}｜${w.displayCategory}", "#0C4A6E", "#7DD3FC"))
                r1.addView(makePillBadge(context, w.usage, "#312E81", "#DDD6FE"))
                r1.addView(TextView(context).apply {
                    text = w.name
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                when {
                    !canEq -> r1.addView(makePillBadge(context, "🔒装備不可", "#450A0A", "#FCA5A5", marginEndDp = 0))
                    ew.isFreeInnate -> r1.addView(makePillBadge(context, "生来", "#1E293B", "#94A3B8", marginEndDp = 0))
                    ew.usedElsewhere >= ew.ownedQty -> r1.addView(makePillBadge(context, "他枠装備中", "#78350F", "#FDE68A", marginEndDp = 0))
                    else -> r1.addView(makePillBadge(context, "所持×${ew.ownedQty}", "#065F46", "#A7F3D0", marginEndDp = 0))
                }
                card.addView(r1)

                val hitS = if (w.hit >= 0) "+${w.hit}" else "${w.hit}"
                val dbS = if (w.db >= 0) "+${w.db}" else "${w.db}"
                val skName = CharacterSheet.SKILL_DEF_MAP[ew.eval.recommendedSkillKey]?.name.orEmpty()
                val subLine = if (canEq) {
                    "必筋 ${w.reqStr}  ｜  命中修 $hitS  ｜  威力 k${w.k} @${w.c}  ｜  追加D $dbS" +
                        (if (skName.isNotEmpty()) "  （推奨:$skName）" else "")
                } else {
                    "⛔ ${ew.eval.reason}（必筋 ${w.reqStr} ／ k${w.k}@${w.c}）"
                }
                card.addView(TextView(context).apply {
                    text = subLine
                    textSize = 11.2f
                    setTextColor(Color.parseColor(if (canEq) "#CBD5E1" else "#FCA5A5"))
                    setPadding(0, dp(context, 4), 0, 0)
                })
                listContainer.addView(card)
            }
        }

        val root = createBottomSheetFrame(
            context = context,
            titleText = "⚔ 所持武器から装備を選択",
            subtitleText = "購入した全カテゴリの武器を一覧からワンタップで装備できます",
            actionPills = listOf(
                "未装備にする" to {
                    onSelected(null)
                    dialogRef?.dismiss()
                },
                "閉じる" to { dialogRef?.dismiss() }
            ),
            onBuildHeaderExtras = { parent ->
                parent.addView(createModernSearchBar(context, "武器名・カテゴリ・用法で検索") { q ->
                    queryText = q
                    rebuildWeapons()
                })
                val hsv = HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(context, 8)
                    }
                }
                chipStrip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                hsv.addView(chipStrip)
                parent.addView(hsv)

                countHintTv = TextView(context).apply {
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 2), dp(context, 6), dp(context, 2), 0)
                }
                parent.addView(countHintTv)
            },
            listContainerOut = { listContainer = it }
        )

        rebuildWeapons()
        dialogRef = openExpandedBottomSheet(context, root)
    }

    // =========================================================================
    // 4. 所持防具（鎧・盾）ピッカー（非金属鎧＆金属鎧一括表示対応・現代的ボトムシート）
    // =========================================================================
    fun showCategoryArmorPicker(
        context: Context,
        sheet: CharacterSheet,
        currentArmorIndex: Int,
        category: String,
        candidatesInCategory: List<MasterArmor>,
        currentName: String,
        onOpenShop: (() -> Unit)? = null,
        allMasterArmorsPool: List<MasterArmor>? = null,
        onSelected: (MasterArmor?) -> Unit
    ) {
        data class EvaluatedArmor(
            val armor: MasterArmor,
            val blockReason: String?,
            val magicPenaltyNote: String?,
            val ownedQty: Int,
            val usedElsewhere: Int
        )

        val isShieldSlot = category == "盾"
        val poolSource = if (!isShieldSlot && !allMasterArmorsPool.isNullOrEmpty()) {
            allMasterArmorsPool.filter { it.displayCategory in Sw25EquipSort.BODY_ARMOR_CATEGORIES }
        } else {
            candidatesInCategory
        }

        val ownedEvaluated = poolSource
            .filter { sheet.ownedArmorQuantity(it) > 0 }
            .sortedWith(Sw25EquipSort.armorComparator)
            .map { a ->
                val reason = Sw25EquipRules.checkArmorEligibility(sheet, a)
                val tempEntry = ArmorEntry(name = a.name, category = a.displayCategory, reqStr = a.reqStr, evaMod = a.eva, defPoint = a.def)
                val magNote = Sw25EquipRules.calcArmorMagicPenaltyNote(sheet, listOf(tempEntry))
                val usedElse = sheet.armors.withIndex().count { (idx, entry) -> idx != currentArmorIndex && entry.name == a.name }
                EvaluatedArmor(a, reason, magNote, sheet.ownedArmorQuantity(a), usedElse)
            }

        var showIneligible = ownedEvaluated.none { it.blockReason == null } && ownedEvaluated.isNotEmpty()
        var queryText = ""
        var dialogRef: BottomSheetDialog? = null
        lateinit var listContainer: LinearLayout
        lateinit var countHintTv: TextView

        fun rebuildArmors() {
            val q = queryText.lowercase()
            val filtered = ownedEvaluated
                .filter { showIneligible || it.blockReason == null }
                .filter { q.isEmpty() || it.armor.name.lowercase().contains(q) || it.armor.displayCategory.lowercase().contains(q) }

            val blockedCnt = ownedEvaluated.count { it.blockReason != null }
            countHintTv.text = "装備可能 ${ownedEvaluated.count { it.blockReason == null }} 件" +
                (if (blockedCnt > 0) "（条件不足 ${blockedCnt} 件 — タップで切替）" else "")

            listContainer.removeAllViews()
            if (onOpenShop != null) {
                listContainer.addView(Button(context).apply {
                    text = if (isShieldSlot) "🛒 ショップで盾を購入・売却する" else "🛒 ショップで鎧を購入・売却する"
                    isAllCaps = false
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                    minHeight = dp(context, 40)
                    setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 8)
                    }
                    setOnClickListener {
                        dialogRef?.dismiss()
                        onOpenShop.invoke()
                    }
                })
            }

            if (filtered.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = if (isShieldSlot) "所持している〈盾〉がありません。ショップで購入すると装備できます。"
                    else "所持している〈非金属鎧／金属鎧〉がありません。ショップで購入すると装備できます。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 14), dp(context, 8), dp(context, 14))
                })
                return
            }

            for (ea in filtered) {
                val a = ea.armor
                val canEq = ea.blockReason == null
                val isCur = a.name == currentName
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg(
                        context,
                        if (isCur && canEq) "#064E3B" else if (!canEq) "#111827" else "#1E293B",
                        if (isCur && canEq) "#34D399" else "#334155",
                        12,
                        if (isCur && canEq) 2 else 1
                    )
                    setPadding(dp(context, 11), dp(context, 9), dp(context, 11), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 7)
                    }
                    alpha = if (canEq) 1f else 0.7f
                    setOnClickListener {
                        if (!canEq) {
                            Toast.makeText(context, "「${a.name}」は装備できません: ${ea.blockReason}", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        if (ea.usedElsewhere >= ea.ownedQty) {
                            Toast.makeText(context, "「${a.name}」は既に他枠で装備中です", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        onSelected(a)
                        dialogRef?.dismiss()
                    }
                }
                val r1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(makePillBadge(context, "${a.displayRank}｜${a.displayCategory}", "#0C4A6E", "#7DD3FC"))
                r1.addView(TextView(context).apply {
                    text = a.name
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                when {
                    !canEq -> r1.addView(makePillBadge(context, "🔒装備不可", "#450A0A", "#FCA5A5", marginEndDp = 0))
                    isCur -> r1.addView(makePillBadge(context, "✓装備中", "#059669", "#FFFFFF", marginEndDp = 0))
                    else -> r1.addView(makePillBadge(context, "所持×${ea.ownedQty}", "#065F46", "#A7F3D0", marginEndDp = 0))
                }
                card.addView(r1)

                val evaS = if (a.eva >= 0) "+${a.eva}" else "${a.eva}"
                val sub = if (canEq) {
                    "必筋 ${a.reqStr}  ｜  防護点 +${a.def}  ｜  回避修正 $evaS" +
                        (if (ea.magicPenaltyNote != null) "\n⚠ ${ea.magicPenaltyNote}" else "")
                } else {
                    "⛔ ${ea.blockReason}（必筋 ${a.reqStr} ／ 防護点 +${a.def}）"
                }
                card.addView(TextView(context).apply {
                    text = sub
                    textSize = 11.2f
                    setTextColor(Color.parseColor(if (canEq) "#CBD5E1" else "#FCA5A5"))
                    setPadding(0, dp(context, 4), 0, 0)
                })
                listContainer.addView(card)
            }
        }

        val root = createBottomSheetFrame(
            context = context,
            titleText = if (isShieldSlot) "🔰 所持している盾から装備" else "🛡 所持している鎧から装備",
            subtitleText = if (isShieldSlot) "片手が空いている場合（1H武器等）に装備可能です" else "非金属鎧・金属鎧の所持品をまとめて表示しています",
            actionPills = listOf(
                "未装備にする" to {
                    onSelected(null)
                    dialogRef?.dismiss()
                },
                "閉じる" to { dialogRef?.dismiss() }
            ),
            onBuildHeaderExtras = { parent ->
                parent.addView(createModernSearchBar(context, "防具名で検索") { q ->
                    queryText = q
                    rebuildArmors()
                })
                countHintTv = TextView(context).apply {
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 2), dp(context, 6), dp(context, 2), 0)
                    setOnClickListener {
                        showIneligible = !showIneligible
                        rebuildArmors()
                    }
                }
                parent.addView(countHintTv)
            },
            listContainerOut = { listContainer = it }
        )

        rebuildArmors()
        dialogRef = openExpandedBottomSheet(context, root)
    }

    // =========================================================================
    // 5. 所持装飾品ピッカー（部位適合＆「他」枠任意装着対応・現代的ボトムシート）
    // =========================================================================
    fun showSlotAccessoryPicker(
        context: Context,
        sheet: CharacterSheet,
        currentAccessoryIndex: Int,
        slot: String,
        strictSlotCandidates: List<MasterAccessory>,
        allAccessories: List<MasterAccessory>,
        currentName: String,
        onOpenShop: (() -> Unit)? = null,
        onSelected: (MasterAccessory?) -> Unit
    ) {
        data class EvaluatedAcc(val acc: MasterAccessory, val blockReason: String?, val ownedQty: Int, val usedElsewhere: Int)

        val ownedStrictRaw = strictSlotCandidates.filter { sheet.ownedAccessoryQuantity(it) > 0 }
        val ownedAllRaw = allAccessories.filter { sheet.ownedAccessoryQuantity(it) > 0 }

        var allowAllInOtherSlot = slot == "他"
        var showIneligible = false
        var queryText = ""
        var dialogRef: BottomSheetDialog? = null
        lateinit var listContainer: LinearLayout
        lateinit var chipStrip: LinearLayout

        fun rebuildAcc() {
            chipStrip.removeAllViews()
            if (slot == "他") {
                listOf(true to "★全所持装飾品(任意装着)", false to "［他］専用品のみ").forEach { (flag, lbl) ->
                    val sel = allowAllInOtherSlot == flag
                    chipStrip.addView(TextView(context).apply {
                        text = lbl
                        textSize = 11f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(if (sel) "#FFFFFF" else "#CBD5E1"))
                        background = makeRoundedBg(context, if (sel) "#0284C7" else "#1E293B", if (sel) "#38BDF8" else "#334155", 999, 1)
                        setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(context, 6)
                        }
                        setOnClickListener {
                            allowAllInOtherSlot = flag
                            rebuildAcc()
                        }
                    })
                }
            }
            chipStrip.addView(TextView(context).apply {
                text = if (showIneligible) "🔒条件不足も表示:ON" else "🔒条件不足も表示"
                textSize = 10.5f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (showIneligible) "#FCD34D" else "#94A3B8"))
                background = makeRoundedBg(context, if (showIneligible) "#451A03" else "#1E293B", if (showIneligible) "#F59E0B" else "#334155", 999, 1)
                setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
                setOnClickListener {
                    showIneligible = !showIneligible
                    rebuildAcc()
                }
            })

            val baseRaw = if (slot == "他" && allowAllInOtherSlot) ownedAllRaw else ownedStrictRaw
            val evaluated = baseRaw.sortedWith(Sw25EquipSort.accessoryComparator).map { a ->
                val reason = Sw25EquipRules.checkAccessoryEligibility(
                    sheet = sheet,
                    ma = a,
                    targetUiSlot = slot,
                    currentAccessoryIndex = currentAccessoryIndex,
                    allowAnyInOther = allowAllInOtherSlot
                )
                val usedElse = sheet.accessories.withIndex().count { (idx, e) -> idx != currentAccessoryIndex && e.name == a.name }
                EvaluatedAcc(a, reason, sheet.ownedAccessoryQuantity(a), usedElse)
            }

            val q = queryText.lowercase()
            val visible = evaluated
                .filter { showIneligible || it.blockReason == null }
                .filter { q.isEmpty() || it.acc.name.lowercase().contains(q) || it.acc.description.lowercase().contains(q) }

            listContainer.removeAllViews()
            if (onOpenShop != null) {
                listContainer.addView(Button(context).apply {
                    text = "🛒 ショップで装飾品を購入・売却する"
                    isAllCaps = false
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
                    minHeight = dp(context, 40)
                    setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 8)
                    }
                    setOnClickListener {
                        dialogRef?.dismiss()
                        onOpenShop.invoke()
                    }
                })
            }

            if (visible.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "部位［$slot］に装備できる所持装飾品がありません。ショップで購入すると装備できます。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(context, 8), dp(context, 14), dp(context, 8), dp(context, 14))
                })
                return
            }

            for (ea in visible) {
                val a = ea.acc
                val canEq = ea.blockReason == null
                val isCur = a.name == currentName
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg(
                        context,
                        if (isCur && canEq) "#064E3B" else if (!canEq) "#111827" else "#1E293B",
                        if (isCur && canEq) "#34D399" else "#334155",
                        12,
                        if (isCur && canEq) 2 else 1
                    )
                    setPadding(dp(context, 11), dp(context, 9), dp(context, 11), dp(context, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(context, 7)
                    }
                    alpha = if (canEq) 1f else 0.7f
                    setOnClickListener {
                        if (!canEq) {
                            Toast.makeText(context, "「${a.name}」は装備できません: ${ea.blockReason}", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        if (ea.usedElsewhere >= ea.ownedQty) {
                            Toast.makeText(context, "「${a.name}」の所持数(${ea.ownedQty}個)を超えています", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        onSelected(a)
                        dialogRef?.dismiss()
                    }
                }
                val r1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                r1.addView(makePillBadge(context, "部位:${a.slotPart.ifBlank { slot }}", "#312E81", "#DDD6FE"))
                if (a.atModifier.isNotBlank()) {
                    r1.addView(makePillBadge(context, a.atModifier, "#065F46", "#6EE7B7"))
                }
                r1.addView(TextView(context).apply {
                    text = a.name
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                when {
                    !canEq -> r1.addView(makePillBadge(context, "🔒不可", "#450A0A", "#FCA5A5", marginEndDp = 0))
                    isCur -> r1.addView(makePillBadge(context, "✓装備中", "#059669", "#FFFFFF", marginEndDp = 0))
                    else -> r1.addView(makePillBadge(context, "所持×${ea.ownedQty}", "#0C4A6E", "#BAE6FD", marginEndDp = 0))
                }
                card.addView(r1)

                val desc = if (canEq) a.description.trim() else "⛔ ${ea.blockReason} — ${a.description.trim()}"
                if (desc.isNotBlank()) {
                    card.addView(TextView(context).apply {
                        text = desc
                        textSize = 11f
                        setTextColor(Color.parseColor(if (canEq) "#CBD5E1" else "#FCA5A5"))
                        setPadding(0, dp(context, 4), 0, 0)
                    })
                }
                listContainer.addView(card)
            }
        }

        val root = createBottomSheetFrame(
            context = context,
            titleText = "💍 部位［$slot］の装飾品を選択",
            subtitleText = "所持インベントリ内の装備可能な装飾品を一覧表示しています",
            actionPills = listOf(
                "外す(空欄)" to {
                    onSelected(null)
                    dialogRef?.dismiss()
                },
                "閉じる" to { dialogRef?.dismiss() }
            ),
            onBuildHeaderExtras = { parent ->
                parent.addView(createModernSearchBar(context, "装飾品名・効果で検索") { q ->
                    queryText = q
                    rebuildAcc()
                })
                val hsv = HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(context, 8)
                    }
                }
                chipStrip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                hsv.addView(chipStrip)
                parent.addView(hsv)
            },
            listContainerOut = { listContainer = it }
        )

        rebuildAcc()
        dialogRef = openExpandedBottomSheet(context, root)
    }

    /**
     * 武器カードからフロート電卓プリセット6枠の任意の枠へ連動転送するダイアログ
     */
    fun showPresetTransferDialog(
        context: Context,
        sheet: CharacterSheet,
        weapon: WeaponEntry,
        weaponIndex: Int = 0
    ) {
        val presets = PresetRepository.loadAll(context)
        val activeSlot = PresetRepository.getActiveSlot(context)
        val effHit = sheet.calcWeaponHit(weapon)
        val effK = sheet.calcWeaponEffectiveK(weapon)
        val effC = sheet.calcWeaponEffectiveCrit(weapon)
        val effDb = sheet.calcWeaponDb(weapon)

        val labels = presets.mapIndexed { idx, p ->
            val mark = if (idx == activeSlot) "★選択中 " else ""
            val curInfo = if (!p.isEmpty) "${p.displayTitle()} (k${p.effectiveK()} @${p.effectiveCritical()} db${p.effectiveDb()})" else "未登録"
            "${mark}枠${idx + 1}: $curInfo"
        }.toTypedArray()

        StyledChoiceDialog.Builder(context)
            .setTitle("連動登録する枠を選択 (命中+$effHit / k$effK @$effC db$effDb)")
            .setItems(labels) { _, which ->
                PresetRepository.assignWeaponToSlot(
                    context = context,
                    slot = which,
                    sheet = sheet,
                    weapon = weapon,
                    weaponIndex = weaponIndex
                )
                Toast.makeText(
                    context,
                    "枠${which + 1}に「${weapon.name.ifBlank { "武器" }}」をキャラ連動で登録しました",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }
}
