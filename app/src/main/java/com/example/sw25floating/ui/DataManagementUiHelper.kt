package com.example.sw25floating.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.sw25floating.character.CharacterGrowthEngine
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.Sw25Calc
import com.example.sw25floating.character.YutoSheetConverter
import com.example.sw25floating.data.AdventureBackupManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

/**
 * 冒険データ全体のバックアップ（インポート／エクスポート＆互換コンバート）、
 * ゆとシートⅡ連携、およびキャラクター画面の切替・管理メニューを統合する現代的ダークRPGボトムシート群
 */
object DataManagementUiHelper {

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    private fun roundedBg(
        ctx: Context,
        fillHex: String,
        strokeHex: String? = null,
        radiusDp: Int = 12,
        strokeDp: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(Color.parseColor(fillHex))
        if (!strokeHex.isNullOrBlank() && strokeDp > 0) {
            setStroke(dp(ctx, strokeDp), Color.parseColor(strokeHex))
        }
    }

    private fun createBottomSheet(ctx: Context): Pair<BottomSheetDialog, LinearLayout> {
        val dialog = BottomSheetDialog(ctx)
        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(Color.parseColor("#0B1120"))
            isFillViewport = true
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 24))
        }
        // ドラッグハンドル
        root.addView(View(ctx).apply {
            background = roundedBg(ctx, "#475569", null, 999, 0)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 12)
            }
        })
        scroll.addView(root)
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT)
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog to root
    }

    private fun makeActionCardButton(
        ctx: Context,
        title: String,
        subtitle: String,
        fillHex: String,
        strokeHex: String,
        titleHex: String = "#F8FAFC",
        subHex: String = "#CBD5E1",
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, fillHex, strokeHex, 12, 1)
            setPadding(dp(ctx, 13), dp(ctx, 10), dp(ctx, 13), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 7) }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            addView(TextView(ctx).apply {
                text = title
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(titleHex))
            })
            if (subtitle.isNotBlank()) {
                addView(TextView(ctx).apply {
                    text = subtitle
                    textSize = 10.8f
                    setTextColor(Color.parseColor(subHex))
                    setPadding(0, dp(ctx, 2), 0, 0)
                })
            }
        }
    }

    private fun makePillCta(
        ctx: Context,
        label: String,
        fillHex: String,
        strokeHex: String? = null,
        textHex: String = "#FFFFFF",
        weight: Float = 1f,
        marginEndDp: Int = 0,
        onClick: () -> Unit
    ): TextView {
        return TextView(ctx).apply {
            text = label
            textSize = 11.8f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(textHex))
            background = roundedBg(ctx, fillHex, strokeHex, 10, if (strokeHex != null) 1 else 0)
            setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10))
            layoutParams = if (weight > 0f) {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
                    if (marginEndDp > 0) marginEnd = dp(ctx, marginEndDp)
                }
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (marginEndDp > 0) marginEnd = dp(ctx, marginEndDp)
                }
            }
            setOnClickListener { onClick() }
        }
    }

    // =========================================================================
    // 1. 編成・設定 統合ハブ：冒険データバックアップ ＆ ゆとシートⅡ連携
    // =========================================================================
    fun showAdventureAndYutoHubBottomSheet(
        ctx: Context,
        characters: List<CharacterSheet>,
        onRequestExportBackupFile: () -> Unit,
        onRequestImportBackupFile: () -> Unit,
        onRequestImportYutoFile: (joinParty: Boolean) -> Unit,
        onRequestExportYutoFile: (CharacterSheet) -> Unit,
        onCharactersChanged: (CharacterSheet?) -> Unit
    ) {
        val (dialog, root) = createBottomSheet(ctx)

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = "🔄 冒険データ管理 ＆ ゆとシートⅡ連携"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "閉じる"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            background = roundedBg(ctx, "#1E293B", "#334155", 999, 1)
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        // --- セクション1: これまでの冒険データ全体のバックアップ ---
        val backupBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#111827", "#0284C7", 14, 1)
            setPadding(dp(ctx, 13), dp(ctx, 12), dp(ctx, 13), dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
        }
        backupBox.addView(TextView(ctx).apply {
            text = "💾 これまでの冒険データ（全体セーブ・引き継ぎ）"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
        })
        backupBox.addView(TextView(ctx).apply {
            text = AdventureBackupManager.buildCurrentSaveQuickSummary(ctx)
            textSize = 11f
            setLineSpacing(dp(ctx, 2).toFloat(), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
            background = roundedBg(ctx, "#0F172A", "#1E293B", 9, 1)
            setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6) }
        })
        backupBox.addView(TextView(ctx).apply {
            text = "※全員のステータス・所持品・成長記録・現在地・暦・工房預かり品・シナリオ進行・フェロー・MODを一括保存します。バージョン改修によるデータ差異も読込時に自動コンバートします。"
            textSize = 10.3f
            setLineSpacing(dp(ctx, 2).toFloat(), 1f)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 8))
        })
        val backupBtnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        backupBtnRow.addView(
            makePillCta(ctx, "📤 冒険データ出力", "#0284C7", "#38BDF8", "#FFFFFF", 1f, 6) {
                dialog.dismiss()
                onRequestExportBackupFile()
            }
        )
        backupBtnRow.addView(
            makePillCta(ctx, "📥 冒険データ読込", "#1E293B", "#38BDF8", "#E0F2FE", 1f, 0) {
                dialog.dismiss()
                onRequestImportBackupFile()
            }
        )
        backupBox.addView(backupBtnRow)
        root.addView(backupBox)

        // --- セクション2: ゆとシートⅡ連携 ---
        val yutoBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#111827", "#7C3AED", 14, 1)
            setPadding(dp(ctx, 13), dp(ctx, 12), dp(ctx, 13), dp(ctx, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
        }
        yutoBox.addView(TextView(ctx).apply {
            text = "📄 ゆとシートⅡ for SW2.5 連携（キャラクター単位）"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#DDD6FE"))
        })
        yutoBox.addView(TextView(ctx).apply {
            text = "ゆとシートⅡのJSON出力データから冒険者を迎え入れたり、育てたキャラクターをゆとシートⅡ互換JSONとして書き出し／コピーできます。"
            textSize = 10.6f
            setLineSpacing(dp(ctx, 2).toFloat(), 1f)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 8))
        })
        yutoBox.addView(
            makePillCta(ctx, "📄 ゆとシートⅡ インポート・エクスポートを開く ▸", "#6D28D9", "#A78BFA", "#FFFFFF", 0f) {
                dialog.dismiss()
                showYutoSheetHubBottomSheet(
                    ctx = ctx,
                    characters = characters,
                    currentEditingSheet = null,
                    onRequestImportYutoFile = { joinParty, _ -> onRequestImportYutoFile(joinParty) },
                    onRequestExportYutoFile = onRequestExportYutoFile,
                    onImportedSheetReady = { imported, _ -> onCharactersChanged(imported) }
                )
            }
        )
        root.addView(yutoBox)

        dialog.show()
    }

    // =========================================================================
    // 2. ゆとシートⅡ 専用連携シート（作成・募集 ／ 設定 ／ キャラ管理メニュー共通）
    // =========================================================================
    fun showYutoSheetHubBottomSheet(
        ctx: Context,
        characters: List<CharacterSheet>,
        currentEditingSheet: CharacterSheet? = null,
        onRequestImportYutoFile: (joinParty: Boolean, overwriteCurrent: Boolean) -> Unit,
        onRequestExportYutoFile: (CharacterSheet) -> Unit,
        onImportedSheetReady: (sheet: CharacterSheet, overwriteCurrent: Boolean) -> Unit
    ) {
        val (dialog, root) = createBottomSheet(ctx)
        var importToParty = true
        var overwriteCurrentMode = false

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = "📄 ゆとシートⅡ 連携（インポート・エクスポート）"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "閉じる"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            background = roundedBg(ctx, "#1E293B", "#334155", 999, 1)
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        // --- インポート枠 ---
        val importCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#111827", "#8B5CF6", 13, 1)
            setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 12) }
        }
        importCard.addView(TextView(ctx).apply {
            text = "📥 ゆとシートⅡからキャラクターを取り込む"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#DDD6FE"))
        })

        // 加入先トグルピル
        val destRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8); bottomMargin = dp(ctx, 8) }
        }
        val pillParty = TextView(ctx)
        val pillStandby = TextView(ctx)
        val pillOverwrite = TextView(ctx)

        fun refreshDestPills() {
            val opts = mutableListOf(
                Triple(pillParty, !overwriteCurrentMode && importToParty, "⚔ 新規(出撃)"),
                Triple(pillStandby, !overwriteCurrentMode && !importToParty, "⛺ 新規(待機)")
            )
            if (currentEditingSheet != null) {
                opts.add(Triple(pillOverwrite, overwriteCurrentMode, "🔄 このキャラへ上書き"))
            }
            opts.forEachIndexed { idx, (tv, active, lbl) ->
                tv.text = lbl
                tv.textSize = 10.8f
                tv.gravity = Gravity.CENTER
                tv.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                tv.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#94A3B8"))
                tv.background = roundedBg(
                    ctx,
                    if (active) "#6D28D9" else "#1E293B",
                    if (active) "#A78BFA" else "#334155",
                    9,
                    1
                )
                tv.setPadding(dp(ctx, 8), dp(ctx, 7), dp(ctx, 8), dp(ctx, 7))
                tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < opts.lastIndex) marginEnd = dp(ctx, 5)
                }
            }
        }
        pillParty.setOnClickListener { overwriteCurrentMode = false; importToParty = true; refreshDestPills() }
        pillStandby.setOnClickListener { overwriteCurrentMode = false; importToParty = false; refreshDestPills() }
        pillOverwrite.setOnClickListener { overwriteCurrentMode = true; refreshDestPills() }
        destRow.addView(pillParty)
        destRow.addView(pillStandby)
        if (currentEditingSheet != null) destRow.addView(pillOverwrite)
        refreshDestPills()
        importCard.addView(destRow)

        val impBtns = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        impBtns.addView(
            makePillCta(ctx, "📂 JSONファイル選択", "#6D28D9", "#A78BFA", "#FFFFFF", 1f, 6) {
                dialog.dismiss()
                onRequestImportYutoFile(importToParty, overwriteCurrentMode)
            }
        )
        impBtns.addView(
            makePillCta(ctx, "📋 テキスト貼付・読込", "#1E293B", "#8B5CF6", "#EDE9FE", 1f, 0) {
                dialog.dismiss()
                showPasteYutoJsonDialog(
                    ctx = ctx,
                    joinParty = importToParty,
                    overwriteTarget = if (overwriteCurrentMode) currentEditingSheet else null,
                    onImported = { sheet, wasOverwrite ->
                        onImportedSheetReady(sheet, wasOverwrite)
                    }
                )
            }
        )
        importCard.addView(impBtns)
        root.addView(importCard)

        // --- エクスポート枠 ---
        val exportTitle = TextView(ctx).apply {
            text = "📤 キャラクターをゆとシートⅡ互換JSONで出力"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#6EE7B7"))
            setPadding(0, dp(ctx, 14), 0, dp(ctx, 4))
        }
        root.addView(exportTitle)

        val exportCandidates = buildList {
            if (currentEditingSheet != null) add(currentEditingSheet)
            characters.forEach { c ->
                if (currentEditingSheet == null || c.id != currentEditingSheet.id) add(c)
            }
        }

        if (exportCandidates.isEmpty()) {
            root.addView(TextView(ctx).apply {
                text = "まだ出力可能なキャラクターが登録されていません。"
                textSize = 11.5f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 4), dp(ctx, 8))
            })
        } else {
            exportCandidates.forEach { pc ->
                val isCurrent = currentEditingSheet?.id == pc.id
                val rowCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedBg(
                        ctx,
                        if (isCurrent) "#172554" else "#111827",
                        if (isCurrent) "#38BDF8" else "#1E293B",
                        11,
                        1
                    )
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 6) }
                }

                rowCard.addView(
                    PixelArtIconRenderer.createAvatarImageView(
                        context = ctx,
                        spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc),
                        sizeDp = 34,
                        bgHex = "#090E1A",
                        borderHex = if (pc.inParty) "#38BDF8" else "#64748B"
                    ).apply {
                        (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 8)
                    }
                )

                val info = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val badge = when {
                    isCurrent -> "［表示中］ "
                    pc.inParty -> "［出撃］ "
                    else -> "［待機］ "
                }
                info.addView(TextView(ctx).apply {
                    text = "$badge${pc.characterName}"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    maxLines = 1
                })
                val topSk = pc.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " / $it" else "" }
                info.addView(TextView(ctx).apply {
                    text = "Lv.${pc.adventurerLevel()} ${pc.race}$topSk"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    maxLines = 1
                })
                rowCard.addView(info)

                rowCard.addView(TextView(ctx).apply {
                    text = "📋コピー"
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E0F2FE"))
                    background = roundedBg(ctx, "#1E293B", "#38BDF8", 8, 1)
                    setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(ctx, 5)
                    }
                    setOnClickListener {
                        val jsonStr = YutoSheetConverter.toJson(pc).toString(2)
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("sw25_yutosheet_${pc.characterName}", jsonStr))
                        Toast.makeText(ctx, "「${pc.characterName}」のゆとシートⅡ互換JSONをコピーしました", Toast.LENGTH_SHORT).show()
                    }
                })

                rowCard.addView(TextView(ctx).apply {
                    text = "💾保存"
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = roundedBg(ctx, "#059669", "#34D399", 8, 1)
                    setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
                    setOnClickListener {
                        dialog.dismiss()
                        onRequestExportYutoFile(pc)
                    }
                })
                root.addView(rowCard)
            }
        }

        dialog.show()
    }

    private fun showPasteYutoJsonDialog(
        ctx: Context,
        joinParty: Boolean,
        overwriteTarget: CharacterSheet?,
        onImported: (CharacterSheet, Boolean) -> Unit
    ) {
        val (dialog, root) = createBottomSheet(ctx)
        root.addView(TextView(ctx).apply {
            text = if (overwriteTarget != null) {
                "📋 JSON貼付 → 「${overwriteTarget.characterName}」へ上書き反映"
            } else {
                "📋 ゆとシートⅡ互換JSON 貼り付け読込"
            }
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        root.addView(TextView(ctx).apply {
            text = "ゆとシートⅡのJSON出力データ（`{ ... }`）を貼り付けてインポートできます。データ形式の差異は自動コンバートされます。"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 8))
        })

        val etJson = EditText(ctx).apply {
            hint = "{\n  \"characterName\": \"...\",\n  \"race\": \"...\"\n}"
            minLines = 6
            maxLines = 10
            textSize = 11.5f
            gravity = Gravity.TOP or Gravity.START
            setTextColor(Color.parseColor("#F8FAFC"))
            setHintTextColor(Color.parseColor("#64748B"))
            background = roundedBg(ctx, "#0F172A", "#334155", 10, 1)
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
        }
        root.addView(etJson)

        val btnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 10) }
        }
        btnRow.addView(
            makePillCta(ctx, "📋 クリップボード貼付", "#1E293B", "#475569", "#E2E8F0", 1f, 6) {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                if (txt.isBlank()) {
                    Toast.makeText(ctx, "クリップボードが空です", Toast.LENGTH_SHORT).show()
                } else {
                    etJson.setText(txt)
                }
            }
        )
        btnRow.addView(
            makePillCta(ctx, "✨ コンバートして取込", "#6D28D9", "#A78BFA", "#FFFFFF", 1.15f, 0) {
                val raw = etJson.text.toString().trim().removePrefix("\uFEFF")
                if (raw.isEmpty()) {
                    Toast.makeText(ctx, "JSONテキストを貼り付けてください", Toast.LENGTH_SHORT).show()
                    return@makePillCta
                }
                try {
                    val notes = mutableListOf<String>()
                    val imported = if (raw.startsWith("[")) {
                        val arr = JSONArray(raw)
                        var first: CharacterSheet? = null
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val s = AdventureBackupManager.importSingleYutoCharacter(
                                context = ctx,
                                rawObj = o,
                                forceInParty = joinParty,
                                overwriteTargetId = if (i == 0) overwriteTarget?.id else null,
                                notesOut = notes
                            )
                            if (first == null) first = s
                        }
                        first ?: throw IllegalArgumentException("有効なキャラクターがありません")
                    } else {
                        val obj = JSONObject(raw)
                        val targetJson = if (obj.has("characters") && obj.optJSONArray("characters")?.length() ?: 0 > 0) {
                            obj.getJSONArray("characters").getJSONObject(0)
                        } else {
                            obj
                        }
                        AdventureBackupManager.importSingleYutoCharacter(
                            context = ctx,
                            rawObj = targetJson,
                            forceInParty = if (overwriteTarget != null) null else joinParty,
                            overwriteTargetId = overwriteTarget?.id,
                            notesOut = notes
                        )
                    }
                    dialog.dismiss()
                    val convSuffix = if (notes.isNotEmpty()) "（自動コンバート${notes.distinct().size}件適用）" else ""
                    Toast.makeText(ctx, "「${imported.characterName}」を取り込みました！$convSuffix", Toast.LENGTH_LONG).show()
                    onImported(imported, overwriteTarget != null)
                } catch (e: Exception) {
                    Toast.makeText(ctx, "JSON解析エラー: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        )
        root.addView(btnRow)
        dialog.show()
    }

    // =========================================================================
    // 3. 冒険データ インポート時のプレビュー＆互換コンバート確認ボトムシート
    // =========================================================================
    fun showBackupImportPreviewBottomSheet(
        ctx: Context,
        rawJson: String,
        onImportCompleted: (AdventureBackupManager.ImportExecutionReport) -> Unit
    ) {
        val inspection = AdventureBackupManager.inspectAndPreviewInputJson(ctx, rawJson)
        if (inspection.kind == AdventureBackupManager.DetectedInputKind.INVALID) {
            Toast.makeText(ctx, inspection.errorMessage, Toast.LENGTH_LONG).show()
            return
        }

        val (dialog, root) = createBottomSheet(ctx)

        val kindTitle = when (inspection.kind) {
            AdventureBackupManager.DetectedInputKind.ADVENTURE_BACKUP -> "💾 冒険データ全体バックアップの読込"
            AdventureBackupManager.DetectedInputKind.CHARACTER_LIST -> "👥 複数キャラクターデータの読込"
            AdventureBackupManager.DetectedInputKind.SINGLE_CHARACTER_YUTO -> "📄 ゆとシートⅡ互換キャラクターの読込"
            AdventureBackupManager.DetectedInputKind.MOD_DATA_PACK -> "📦 MOD・拡張データパックの読込"
            AdventureBackupManager.DetectedInputKind.INVALID -> "読込エラー"
        }

        root.addView(TextView(ctx).apply {
            text = kindTitle
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })

        // サマリーボックス
        val summaryCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(ctx, "#111827", "#334155", 12, 1)
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 10) }
        }

        val metaLines = mutableListOf<String>()
        if (inspection.exportedAt.isNotBlank()) metaLines.add("🕒 出力日時: ${inspection.exportedAt}")
        if (inspection.kind == AdventureBackupManager.DetectedInputKind.ADVENTURE_BACKUP) {
            metaLines.add("📍 現在地: ${inspection.currentRegionName} ｜ ${inspection.calendarDisplay}")
            metaLines.add(
                "🛡 キャラクター: ${inspection.characterCount}名（出撃${inspection.partyCount}・待機${inspection.standbyCount}）" +
                    " ／ フェロー: ${inspection.fellowCount}名"
            )
            metaLines.add(
                "📖 シナリオ進行: ${inspection.scenarioSaveCount}件" +
                    (if (inspection.pendingCraftCount > 0) " ／ 🔨 工房預かり: ${inspection.pendingCraftCount}件" else "") +
                    (if (inspection.modPackCount > 0) " ／ 📦 MOD: ${inspection.modPackCount}件" else "")
            )
        } else if (inspection.characterCount > 0) {
            metaLines.add("🛡 対象キャラクター: ${inspection.characterCount}名")
        }

        summaryCard.addView(TextView(ctx).apply {
            text = metaLines.joinToString("\n")
            textSize = 11.3f
            setLineSpacing(dp(ctx, 3).toFloat(), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
        })

        if (inspection.characterPreviewLines.isNotEmpty()) {
            summaryCard.addView(TextView(ctx).apply {
                text = inspection.characterPreviewLines.joinToString("\n") { "・$it" } +
                    (if (inspection.characterCount > inspection.characterPreviewLines.size) "\n  …ほか ${inspection.characterCount - inspection.characterPreviewLines.size}名" else "")
                textSize = 10.8f
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#93C5FD"))
                setPadding(0, dp(ctx, 6), 0, 0)
            })
        }
        root.addView(summaryCard)

        // 自動コンバート検出ボックス
        val convBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val hasNotes = inspection.conversionNotes.isNotEmpty()
            background = roundedBg(
                ctx,
                if (hasNotes) "#1C1917" else "#064E3B",
                if (hasNotes) "#F59E0B" else "#10B981",
                11,
                1
            )
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 9) }
        }
        if (inspection.conversionNotes.isNotEmpty()) {
            convBox.addView(TextView(ctx).apply {
                text = "🔧 自動コンバート・データ整合補正（${inspection.conversionNotes.size}件）"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
            })
            convBox.addView(TextView(ctx).apply {
                text = inspection.conversionNotes.take(8).joinToString("\n") { "・$it" }
                textSize = 10.5f
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#FEF3C7"))
                setPadding(0, dp(ctx, 4), 0, 0)
            })
        } else {
            convBox.addView(TextView(ctx).apply {
                text = "✅ 現行データ構造と完全互換です（不整合なし）"
                textSize = 11.2f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#A7F3D0"))
            })
        }
        root.addView(convBox)

        // 実行ボタン群
        if (inspection.kind == AdventureBackupManager.DetectedInputKind.ADVENTURE_BACKUP) {
            root.addView(
                makeActionCardButton(
                    ctx = ctx,
                    title = "🔄 冒険データを完全復元する（上書きロード）",
                    subtitle = "現在端末にある編成・暦・現在地・シナリオ進行をこのバックアップの状態へ置き換えます。",
                    fillHex = "#0369A1",
                    strokeHex = "#38BDF8",
                    titleHex = "#FFFFFF",
                    subHex = "#E0F2FE"
                ) {
                    dialog.dismiss()
                    val report = AdventureBackupManager.importAdventureDataJson(ctx, rawJson, mergeOnly = false)
                    Toast.makeText(ctx, report.message, Toast.LENGTH_LONG).show()
                    if (report.success) onImportCompleted(report)
                }
            )
            root.addView(
                makeActionCardButton(
                    ctx = ctx,
                    title = "➕ キャラクター・フェロー・MODのみ追加マージ",
                    subtitle = "現在の街・暦・シナリオ進行はそのまま維持し、バックアップ内の冒険者・フェロー・MODだけを取り込みます。",
                    fillHex = "#1E293B",
                    strokeHex = "#64748B"
                ) {
                    dialog.dismiss()
                    val report = AdventureBackupManager.importAdventureDataJson(ctx, rawJson, mergeOnly = true)
                    Toast.makeText(ctx, report.message, Toast.LENGTH_LONG).show()
                    if (report.success) onImportCompleted(report)
                }
            )
        } else {
            root.addView(
                makeActionCardButton(
                    ctx = ctx,
                    title = "✨ 現在の冒険データへインポートする",
                    subtitle = "現在のワールド進行は維持したまま、自動コンバートを適用して取り込みます。",
                    fillHex = "#059669",
                    strokeHex = "#34D399",
                    titleHex = "#FFFFFF",
                    subHex = "#D1FAE5"
                ) {
                    dialog.dismiss()
                    val report = AdventureBackupManager.importAdventureDataJson(ctx, rawJson, mergeOnly = true)
                    Toast.makeText(ctx, report.message, Toast.LENGTH_LONG).show()
                    if (report.success) onImportCompleted(report)
                }
            )
        }

        root.addView(
            makePillCta(ctx, "キャンセル", "#1E293B", "#334155", "#94A3B8", 0f) {
                dialog.dismiss()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = dp(ctx, 10)
            }
        )

        dialog.show()
    }

    // =========================================================================
    // 4. CharacterActivity 用：現代的キャラクター切替ボトムシート（👥 切替）
    // =========================================================================
    fun showModernCharacterSwitcherBottomSheet(
        ctx: Context,
        characters: List<CharacterSheet>,
        currentId: String,
        onSelectCharacter: (CharacterSheet) -> Unit,
        onCreateNewCharacter: () -> Unit
    ) {
        val (dialog, root) = createBottomSheet(ctx)

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = "👥 キャラクター切替（全${characters.size}名）"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "＋ 新規作成"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E0F2FE"))
            background = roundedBg(ctx, "#0369A1", "#38BDF8", 999, 1)
            setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
            setOnClickListener {
                dialog.dismiss()
                onCreateNewCharacter()
            }
        })
        root.addView(headRow)

        val partyList = characters.filter { it.inParty }
        val standbyList = characters.filter { !it.inParty }

        fun addSectionGroup(title: String, list: List<CharacterSheet>) {
            if (list.isEmpty()) return
            root.addView(TextView(ctx).apply {
                text = title
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#93C5FD"))
                setPadding(0, dp(ctx, 12), 0, dp(ctx, 4))
            })
            list.forEach { pc ->
                val selected = pc.id == currentId
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedBg(
                        ctx,
                        if (selected) "#172554" else "#111827",
                        if (selected) "#FBBF24" else "#1E293B",
                        12,
                        if (selected) 2 else 1
                    )
                    setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 6) }
                    setOnClickListener {
                        dialog.dismiss()
                        onSelectCharacter(pc)
                    }
                }

                card.addView(
                    PixelArtIconRenderer.createAvatarImageView(
                        context = ctx,
                        spriteId = PixelArtIconRenderer.resolveForCharacterSheet(pc),
                        sizeDp = 40,
                        bgHex = "#090E1A",
                        borderHex = if (selected) "#FBBF24" else "#38BDF8"
                    ).apply {
                        (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(ctx, 10)
                    }
                )

                val col = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                col.addView(TextView(ctx).apply {
                    text = pc.characterName + (if (selected) "  ★表示中" else "")
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (selected) "#FDE68A" else "#F8FAFC"))
                    maxLines = 1
                })
                val topSk = pc.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " ／ $it" else "" }
                col.addView(TextView(ctx).apply {
                    text = "Lv.${pc.adventurerLevel()} ／ ${pc.race}$topSk"
                    textSize = 11f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    maxLines = 1
                })
                val availGrow = CharacterGrowthEngine.availableAbilityGrowthCount(ctx, pc)
                val canSkillUp = CharacterSheet.SKILL_DEFS.any { sk ->
                    val diff = Sw25Calc.nextLevelDiffExp(sk.expTable, pc.skillLevel(sk.key))
                    diff != null && pc.remainingExp() >= diff
                }
                val growTag = when {
                    availGrow > 0 && canSkillUp -> "  ｜ 🌟成長${availGrow}回・▲LvUP可"
                    availGrow > 0 -> "  ｜ 🌟能力成長${availGrow}回"
                    canSkillUp -> "  ｜ ▲技能LvUP可"
                    else -> ""
                }
                col.addView(TextView(ctx).apply {
                    text = "💰 ${fmtNum(pc.money)}G ｜ 残EXP ${fmtNum(pc.remainingExp())}$growTag"
                    textSize = 10.3f
                    setTextColor(Color.parseColor(if (growTag.isNotEmpty()) "#6EE7B7" else "#94A3B8"))
                })
                card.addView(col)
                root.addView(card)
            }
        }

        if (characters.isEmpty()) {
            root.addView(TextView(ctx).apply {
                text = "保存済みのキャラクターがいません。「＋ 新規作成」または『作成・募集』から作成できます。"
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 14), 0, dp(ctx, 8))
            })
        } else {
            addSectionGroup("⚔ 出撃パーティ (${partyList.size}名)", partyList)
            addSectionGroup("⛺ 待機ベンチ (${standbyList.size}名)", standbyList)
        }

        dialog.show()
    }

    // =========================================================================
    // 5. CharacterActivity 用：キャラクター管理・ゆとシート連携メニュー（⋯）
    // =========================================================================
    fun showCharacterSheetMenuBottomSheet(
        ctx: Context,
        currentSheet: CharacterSheet,
        allCharacters: List<CharacterSheet>,
        isCreationMode: Boolean,
        onOpenYutoHub: () -> Unit,
        onTogglePartyMembership: () -> Unit,
        onCreateNewCharacter: () -> Unit,
        onRequestExportAdventureBackup: () -> Unit,
        onRequestImportAdventureBackup: () -> Unit,
        onDeleteCurrentCharacter: () -> Unit
    ) {
        val (dialog, root) = createBottomSheet(ctx)

        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(TextView(ctx).apply {
            text = "⚙️ シート管理・外部データ連携"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headRow.addView(TextView(ctx).apply {
            text = "閉じる"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            background = roundedBg(ctx, "#1E293B", "#334155", 999, 1)
            setPadding(dp(ctx, 12), dp(ctx, 5), dp(ctx, 12), dp(ctx, 5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(headRow)

        val topSk = currentSheet.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " ／ $it" else "" }
        root.addView(TextView(ctx).apply {
            text = "対象: ${currentSheet.characterName.ifBlank { "新規冒険者" }}（Lv.${currentSheet.adventurerLevel()} ／ ${currentSheet.race}$topSk）"
            textSize = 11.2f
            setTextColor(Color.parseColor("#93C5FD"))
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 6))
        })

        root.addView(
            makeActionCardButton(
                ctx = ctx,
                title = "📄 ゆとシートⅡ 連携（インポート・エクスポート）",
                subtitle = "このキャラのゆとシートⅡ互換JSON保存／コピー、または外部ゆとシートJSONからの読込・上書き反映",
                fillHex = "#1E1B4B",
                strokeHex = "#8B5CF6",
                titleHex = "#EDE9FE",
                subHex = "#C4B5FD"
            ) {
                dialog.dismiss()
                onOpenYutoHub()
            }
        )

        if (!isCreationMode) {
            val toggleTitle = if (currentSheet.inParty) {
                "⛺ このキャラクターを「待機ベンチ」へ移す"
            } else {
                "⚔ このキャラクターを「出撃パーティ」へ編成する"
            }
            root.addView(
                makeActionCardButton(
                    ctx = ctx,
                    title = toggleTitle,
                    subtitle = if (currentSheet.inParty) "現在: 出撃パーティ編成中" else "現在: 待機ベンチ保管中",
                    fillHex = "#111827",
                    strokeHex = "#334155"
                ) {
                    dialog.dismiss()
                    onTogglePartyMembership()
                }
            )
        }

        root.addView(
            makeActionCardButton(
                ctx = ctx,
                title = "✨ 新規キャラクター作成フォームを開く",
                subtitle = "新しい冒険者をゼロから、またはOPB一括ビルドで作成します（全${allCharacters.size}名登録中）",
                fillHex = "#111827",
                strokeHex = "#334155"
            ) {
                dialog.dismiss()
                onCreateNewCharacter()
            }
        )

        // 冒険データ全体バックアップへのショートカット
        val backupRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 9) }
        }
        backupRow.addView(
            makePillCta(ctx, "💾 冒険データ全体出力", "#0F172A", "#0284C7", "#7DD3FC", 1f, 6) {
                dialog.dismiss()
                onRequestExportAdventureBackup()
            }
        )
        backupRow.addView(
            makePillCta(ctx, "📥 冒険データ全体読込", "#0F172A", "#0284C7", "#7DD3FC", 1f, 0) {
                dialog.dismiss()
                onRequestImportAdventureBackup()
            }
        )
        root.addView(backupRow)

        if (!isCreationMode && currentSheet.id.isNotBlank()) {
            root.addView(
                makeActionCardButton(
                    ctx = ctx,
                    title = "🗑 このキャラクターを削除する",
                    subtitle = "「${currentSheet.characterName}」のデータを削除します（取り消し不可）",
                    fillHex = "#2A0F14",
                    strokeHex = "#EF4444",
                    titleHex = "#FCA5A5",
                    subHex = "#FECACA"
                ) {
                    dialog.dismiss()
                    AlertDialog.Builder(ctx)
                        .setTitle("キャラクター削除の確認")
                        .setMessage("「${currentSheet.characterName}」（Lv.${currentSheet.adventurerLevel()} / ${currentSheet.race}）を削除しますか？")
                        .setPositiveButton("削除する") { _, _ -> onDeleteCurrentCharacter() }
                        .setNegativeButton("キャンセル", null)
                        .show()
                }
            )
        }

        dialog.show()
    }
}
