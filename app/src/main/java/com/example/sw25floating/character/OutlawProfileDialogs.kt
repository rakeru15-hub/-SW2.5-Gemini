package com.example.sw25floating.character

import com.example.sw25floating.ui.StyledChoiceDialog
import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.data.Sw25Database
import kotlin.random.Random

/**
 * 『アウトロープロファイルブック（OPB）』キャラクタービルド＆選択ルール用インタラクティブUIダイアログ群
 * - ランダム名前表ピッカー（公式OPB 5表 ＋ 未掲載種族Gemini補完5表・出典バッジ明示）
 * - お任せ一括ビルド事前確認ダイアログ（冒険者／ヴァグランツ・性別・種族・タイプ・Lv2/Lv4・選択ルール確認）
 * - 手動ビルド用 OPB経歴・パーソナリティ・剣の恩寵 ワークショップ
 * - OPBタイプ別装備品表＋特定技能用アイテムパック一括購入ダイアログ
 * - 剣の恩寵（+4事前宣言［失敗時温存］／+2他者事後支援）対応 2d6 行為判定ローラー
 */
object OutlawProfileDialogs {

    private fun dp(context: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    // =========================================================================
    // 1. ランダム名前決定表ダイアログ
    // =========================================================================
    fun showRandomNamePickerDialog(
        context: Context,
        db: Sw25Database,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        currentGender: String,
        onSelected: (chosenName: String, genderUsed: String, isGeminiSupplement: Boolean) -> Unit
    ) {
        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(context, R.color.accent_amber)
        val colorGreen = ContextCompat.getColor(context, R.color.accent_green)
        val colorBlue = ContextCompat.getColor(context, R.color.accent_blue)

        val defaultSingleOnly = variant.parentRaceId in setOf("tabbit", "runefolk", "grassrunner", "melia", "flowlight", "weakling")
        var genderPref = when {
            currentGender.contains("男") -> "男性"
            currentGender.contains("女") -> "女性"
            else -> "ランダム"
        }
        var includeSurname = !defaultSingleOnly
        var weaklingHumanMode = false

        val scroll = ScrollView(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 8))
        }
        scroll.addView(root)

        val tvTableHeader = TextView(context).apply {
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(context, 6))
        }
        root.addView(tvTableHeader)

        val spGender = Spinner(context).apply {
            val opts = listOf("🎲 男女ランダム", "男性名から選択", "女性名から選択")
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, opts)
            setSelection(when (genderPref) { "男性" -> 1; "女性" -> 2; else -> 0 })
        }
        root.addView(spGender)

        val cbSurname = CheckBox(context).apply {
            text = "姓（ファミリーネーム／輝称）を含める"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = includeSurname
        }
        root.addView(cbSurname)

        val cbWeaklingHuman = CheckBox(context).apply {
            text = "人族社会風の姓名表を使う（罵倒語を使わない）"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = false
            visibility = if (variant.parentRaceId == "weakling") View.VISIBLE else View.GONE
        }
        root.addView(cbWeaklingHuman)

        val candidatesBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 8), 0, dp(context, 4))
        }
        root.addView(candidatesBox)

        lateinit var dialog: AlertDialog

        fun refreshCandidates() {
            genderPref = when (spGender.selectedItemPosition) {
                1 -> "男性"
                2 -> "女性"
                else -> "ランダム"
            }
            includeSurname = cbSurname.isChecked
            weaklingHumanMode = cbWeaklingHuman.isChecked

            val cands = OutlawProfileBuilder.rollNameCandidates(
                db = db,
                variant = variant,
                genderPreference = genderPref,
                includeSurname = includeSurname,
                weaklingUseHumanName = weaklingHumanMode,
                count = 6
            )
            val first = cands.firstOrNull()
            tvTableHeader.text = "対象種族: ${variant.displayName}\n参照表: ${first?.tableTitle ?: "ランダム名前表"}"
            tvTableHeader.setTextColor(if (first?.isGeminiSupplement == true) colorAmber else colorGreen)

            candidatesBox.removeAllViews()
            cands.forEach { c ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_stat_cell)
                    setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(context, 6) }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        onSelected(c.fullName, c.genderUsed, c.isGeminiSupplement)
                        dialog.dismiss()
                    }
                }
                row.addView(TextView(context).apply {
                    text = "✨ ${c.fullName}  （${c.genderUsed}名 / ${c.rollInfo}）"
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorPrimary)
                })
                if (c.meaningNote.isNotBlank() || c.isGeminiSupplement) {
                    val subParts = mutableListOf<String>()
                    if (c.meaningNote.isNotBlank()) subParts.add(c.meaningNote)
                    if (c.isGeminiSupplement) subParts.add("※公式OPB未掲載種族用のGemini独自補完名前表")
                    row.addView(TextView(context).apply {
                        text = subParts.joinToString(" ｜ ")
                        textSize = 10.5f
                        setTextColor(if (c.isGeminiSupplement) colorAmber else colorSecondary)
                    })
                }
                candidatesBox.addView(row)
            }

            val btnReroll = Button(context).apply {
                text = "🎲 名前候補をもう6件振り直す"
                textSize = 12f
                setTextColor(colorBlue)
                setOnClickListener { refreshCandidates() }
            }
            candidatesBox.addView(btnReroll)
        }

        spGender.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                refreshCandidates()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        cbSurname.setOnCheckedChangeListener { _, _ -> refreshCandidates() }
        cbWeaklingHuman.setOnCheckedChangeListener { _, _ -> refreshCandidates() }

        dialog = AlertDialog.Builder(context)
            .setTitle("🎲 ランダム名前決定表（タップで採用）")
            .setView(scroll)
            .setNegativeButton("閉じる", null)
            .create()

        refreshCandidates()
        dialog.show()
    }

    // =========================================================================
    // 2. お任せ一括ビルド 事前確認ダイアログ（OPB完全対応）
    // =========================================================================
    fun showOpbBatchBuildConfirmDialog(
        context: Context,
        db: Sw25Database,
        baseSheet: CharacterSheet,
        defaultVariant: ArcaneRelicRaceCatalog.PlayableRaceVariant?,
        defaultRandomRace: Boolean = false,
        onCommitReport: (OutlawProfileBuilder.BatchBuildReport) -> Unit
    ) {
        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(context, R.color.accent_amber)

        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 6))
        }
        scroll.addView(box)

        fun addLabel(title: String) {
            box.addView(TextView(context).apply {
                text = title
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorSecondary)
                setPadding(0, dp(context, 7), 0, dp(context, 2))
            })
        }

        // ① 立場（冒険者 vs ヴァグランツ）
        val spStandpoint = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "🗡 冒険者として生成（ギルド所属・通常戦闘特技・『冒険に出た理由』表）",
                    "🦅 ヴァグランツとして生成（放浪者・ヴァグランツ戦闘特技解禁・『ヴァグランツ理由』表）",
                    "🎲 ランダム（冒険者 ／ ヴァグランツ）"
                )
            )
            setSelection(if (baseSheet.isVagrant || baseSheet.allowVagrantFeats) 1 else 0)
        }
        addLabel("① 立場（冒険者 ／ ヴァグランツ）")
        box.addView(spStandpoint)

        // ② 性別
        val spGender = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "🎲 ランダム（男性 ／ 女性）",
                    "男性",
                    "女性",
                    "その他・不明（名前は男女表からランダム選出）"
                )
            )
            setSelection(
                when (baseSheet.gender.trim()) {
                    "男性" -> 1
                    "女性" -> 2
                    "その他" -> 3
                    else -> 0
                }
            )
        }
        addLabel("② 性別（ランダム名前表＆プロフィール連動）")
        box.addView(spGender)

        // ③ 種族・希少種（お任せオプション＋全バリアント＋出典明示）
        val allVariants = ArcaneRelicRaceCatalog.ALL_VARIANTS
        val raceSpinnerItems = mutableListOf(
            "🎲 完全お任せ（AR希少種含む全${allVariants.size}種からランダム）",
            "🎲 公式OPB掲載16種族のみからランダム"
        )
        allVariants.forEach { v ->
            val tag = if (OutlawProfileCatalog.isOfficialOpbStandardVariant(v)) "公式OPB" else "※Gemini補完"
            raceSpinnerItems.add("${v.displayName} [$tag]")
        }
        val spRace = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, raceSpinnerItems)
            val initIdx = if (defaultRandomRace || defaultVariant == null) {
                0
            } else {
                val found = allVariants.indexOfFirst { it.id == defaultVariant.id }
                if (found >= 0) found + 2 else 0
            }
            setSelection(initIdx)
        }
        addLabel("③ 種族・希少種（※OPB未掲載種族はGemini補完であることを明記）")
        box.addView(spRace)

        // ④ ビルド方針（カテゴリ・タイプ）
        val allTypes = OutlawProfileCatalog.ALL_BUILD_TYPES
        val typeSpinnerItems = mutableListOf(
            "🎲 種族に合うタイプをお任せ自動選択",
            "⚔ 戦士系お任せ（野伏／錬金戦士／騎兵）",
            "🗡 密偵系お任せ（強襲兵／偵察兵／狙撃兵）",
            "🪄 遠隔支援系お任せ（魔導師／妖精神官／森羅導師／魔神使い／錬金術師／獣使い）",
            "⚡ 魔法戦士系お任せ（魔法拳士／森羅戦士／召異戦士／森羅剣士／魔神剣士）"
        )
        allTypes.forEach { t -> typeSpinnerItems.add(t.displayLabel()) }
        val spType = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, typeSpinnerItems)
            setSelection(0)
        }
        addLabel("④ カテゴリ・タイプ（OPB全タイプ対応）")
        box.addView(spType)

        // ⑤ 作成レベル帯（初期Lv.2 vs OPB 4レベル作成）
        val spReg = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "初期作成（Lv.2 ／ 3,000EXP ／ 1,200G）",
                    "OPB 4レベル作成（Lv.4 ／ 7,000EXP ／ 4,000G ／ 成長3回 ／ 名誉50点）"
                )
            )
            setSelection(0)
        }
        addLabel("⑤ 作成レギュレーション")
        box.addView(spReg)

        val spLv4Growth = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "🅰 OPB固定成長A（任意の能力値5つを+1ずつ成長：OPB p.107）",
                    "🅱 OPB固定成長B（主能力1つを+2、他3つを+1ずつ成長：OPB p.107）",
                    "🎲 標準成長ダイス3回（2d振り選択×3回）"
                )
            )
            setSelection(1)
            visibility = View.GONE
        }
        spReg.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                spLv4Growth.visibility = if (position == 1) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        box.addView(spLv4Growth)

        // ⑥ 選択ルール＆自動処理チェックボックス群
        addLabel("⑥ 適用するOPBルール・自動処理")
        val cbAutoName = CheckBox(context).apply {
            text = "ランダム名前表から自動命名する"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = true
        }
        val cbLifePath = CheckBox(context).apply {
            text = "幼少期の経験（能力値決定）・環境・ハプニング・年齢・理由を生成"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = true
        }
        val cbPersonality = CheckBox(context).apply {
            text = "選択ルール「パーソナリティ」（信条2つ[肯定/否定]・矜持・関係性）を生成"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = true
        }
        val cbSwordGrace = CheckBox(context).apply {
            text = "選択ルール「剣の恩寵」（名乗りゼリフ自動生成・判定+4/+2ボーナス有効化）"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = true
        }
        val cbEquipPack = CheckBox(context).apply {
            text = "タイプ別装備品表＋特定技能用アイテムパックから装備を自動購入"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = true
        }
        box.addView(cbAutoName)
        box.addView(cbLifePath)
        box.addView(cbPersonality)
        box.addView(cbSwordGrace)
        box.addView(cbEquipPack)

        box.addView(TextView(context).apply {
            text = "※OPB未掲載種族（スプリガン・アビスボーン・ハイマン・フロウライト・ダークドワーフ・希少種）を選択した場合、種族ダイス期待値に合わせてバランス調整した補完表を使用し、将来の公式データと混同しないよう『※Gemini独自補完』と明記します。"
            textSize = 10f
            setTextColor(colorAmber)
            setPadding(0, dp(context, 6), 0, 0)
        })

        fun executeOnceAndShowPreview() {
            val chosenVagrant = when (spStandpoint.selectedItemPosition) {
                0 -> false
                1 -> true
                else -> Random.nextBoolean()
            }
            val chosenGender = when (spGender.selectedItemPosition) {
                1 -> "男性"
                2 -> "女性"
                3 -> "その他"
                else -> "ランダム"
            }
            val chosenVariant = when (val rPos = spRace.selectedItemPosition) {
                0 -> allVariants.random()
                1 -> allVariants.filter { OutlawProfileCatalog.isOfficialOpbStandardVariant(it) }.random()
                else -> allVariants[(rPos - 2).coerceIn(0, allVariants.lastIndex)]
            }
            val compatTypes = OutlawProfileCatalog.compatibleBuildTypesFor(chosenVariant)
            val chosenBuildType = when (val tPos = spType.selectedItemPosition) {
                0 -> compatTypes.filter { it.isOpbOfficialType }.ifEmpty { compatTypes }.random()
                1 -> compatTypes.filter { it.category == OutlawProfileCatalog.OpbCategory.WARRIOR }.ifEmpty { compatTypes }.random()
                2 -> compatTypes.filter { it.category == OutlawProfileCatalog.OpbCategory.SCOUT }.ifEmpty { compatTypes }.random()
                3 -> compatTypes.filter { it.category == OutlawProfileCatalog.OpbCategory.SUPPORT }.ifEmpty { compatTypes }.random()
                4 -> compatTypes.filter { it.category == OutlawProfileCatalog.OpbCategory.MAGIC_WARRIOR }.ifEmpty { compatTypes }.random()
                else -> {
                    val requested = allTypes[(tPos - 5).coerceIn(0, allTypes.lastIndex)]
                    if (requested in compatTypes) requested else compatTypes.first()
                }
            }

            val opts = OutlawProfileBuilder.BatchBuildOptions(
                isVagrant = chosenVagrant,
                genderChoice = chosenGender,
                variant = chosenVariant,
                buildType = chosenBuildType,
                isLevel4Creation = spReg.selectedItemPosition == 1,
                lv4GrowthMode = when (spLv4Growth.selectedItemPosition) {
                    0 -> "growth_a"
                    1 -> "growth_b"
                    else -> "dice3"
                },
                autoNameFromTable = cbAutoName.isChecked,
                applyOpbLifePath = cbLifePath.isChecked,
                applyPersonality = cbPersonality.isChecked,
                applySwordGrace = cbSwordGrace.isChecked,
                applyTypeEquipmentPurchase = cbEquipPack.isChecked
            )
            val report = OutlawProfileBuilder.generateFullOpbCharacter(db, baseSheet, opts)

            AlertDialog.Builder(context)
                .setTitle("✨ ${report.headline}")
                .setMessage(report.detailReport)
                .setPositiveButton("この内容で反映") { _, _ ->
                    onCommitReport(report)
                }
                .setNeutralButton("🎲 同条件で振り直す") { _, _ ->
                    executeOnceAndShowPreview()
                }
                .setNegativeButton("条件変更に戻る") { _, _ ->
                    showOpbBatchBuildConfirmDialog(context, db, baseSheet, defaultVariant, defaultRandomRace, onCommitReport)
                }
                .show()
        }

        AlertDialog.Builder(context)
            .setTitle("★ おまかせ一括ビルド確認（OPB＆AR完全対応）")
            .setView(scroll)
            .setPositiveButton("✨ 一括生成する") { _, _ ->
                executeOnceAndShowPreview()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 3. 手動ビルド派向け「OPB経歴・パーソナリティ・剣の恩寵」個別ワークショップ
    // =========================================================================
    fun showInteractiveOpbWorkshopDialog(
        context: Context,
        db: Sw25Database,
        currentSheet: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        leftNeighborName: String,
        onApplyUpdatedSheet: (CharacterSheet, String) -> Unit
    ) {
        val standStr = currentSheet.opbStandpointBadge()
        val graceStr = when {
            !currentSheet.swordGraceEnabled -> "OFF"
            currentSheet.swordGraceAvailable -> "✨使用可(+4/+2)"
            else -> "消費済"
        }
        val menuItems = arrayOf(
            "① 立場を切替（現在: $standStr ⇔ 冒険者／ヴァグランツ）",
            "② 『生まれた環境』表を振る／一覧から選ぶ",
            "③ 『幼少期の経験』表で能力値(A〜F)を決定する",
            "④ 『ハプニング表(1〜3回)＆年齢』を自動ロール",
            "⑤ 『${if (currentSheet.isVagrant) "ヴァグランツになった理由" else "冒険に出た理由"}』表を振る／選ぶ",
            "⑥ 選択ルール『パーソナリティ』（信条×2・矜持・左隣関係）を設定",
            "⑦ 選択ルール『剣の恩寵』（現在: $graceStr ／ 名乗りゼリフ・恩寵回復）"
        )

        StyledChoiceDialog.Builder(context)
            .setTitle("📜 OPB経歴・パーソナリティ・剣の恩寵（${variant.displayName}）")
            .setItems(menuItems) { _, which ->
                when (which) {
                    0 -> {
                        val nextVag = !currentSheet.isVagrant
                        val updated = currentSheet.copy(
                            isVagrant = nextVag,
                            allowVagrantFeats = nextVag || currentSheet.allowVagrantFeats
                        )
                        onApplyUpdatedSheet(
                            updated,
                            "立場を「${if (nextVag) "ヴァグランツ（ヴァグランツ戦闘特技解禁）" else "冒険者"}」に切り替えました"
                        )
                    }
                    1 -> showBirthEnvironmentPicker(context, db, currentSheet, variant, onApplyUpdatedSheet)
                    2 -> showChildhoodExperiencePicker(context, db, currentSheet, variant, onApplyUpdatedSheet)
                    3 -> {
                        val hap = OutlawProfileBuilder.rollHappeningsAndAge(db, variant)
                        val hapText = hap.events.joinToString(" ／ ")
                        val prov = if (hap.ageIsGeminiSupplement) OutlawProfileCatalog.BADGE_GEMINI_SUPP else currentSheet.opbProvenanceNote.ifBlank { OutlawProfileCatalog.BADGE_OFFICIAL_OPB }
                        var updated = currentSheet.copy(
                            age = hap.formattedAge,
                            opbHappenings = hapText,
                            opbProvenanceNote = prov
                        )
                        updated = syncSheetOpbMemo(updated, variant)
                        onApplyUpdatedSheet(updated, "ハプニング＆年齢（${hap.formattedAge}）を反映しました")
                    }
                    4 -> showReasonPicker(context, db, currentSheet, variant, onApplyUpdatedSheet)
                    5 -> showPersonalityEditorDialog(context, db, currentSheet, variant, leftNeighborName, onApplyUpdatedSheet)
                    6 -> showSwordGraceEditorDialog(context, currentSheet, variant, onApplyUpdatedSheet)
                }
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun syncSheetOpbMemo(
        s: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant
    ): CharacterSheet {
        val isGem = !OutlawProfileCatalog.isOfficialOpbStandardVariant(variant)
        val block = OutlawProfileBuilder.buildFormattedProfileMemo(
            sheet = s,
            hasGeminiEnv = variant.parentRaceId !in OutlawProfileCatalog.OFFICIAL_OPB_PARENT_RACE_IDS,
            hasGeminiChildhood = isGem && s.opbChildhood.isNotBlank(),
            hasGeminiName = false,
            hasGeminiAge = isGem && s.opbHappenings.isNotBlank()
        )
        return s.copy(
            opbProvenanceNote = if (isGem) OutlawProfileCatalog.BADGE_GEMINI_SUPP else OutlawProfileCatalog.BADGE_OFFICIAL_OPB,
            appearanceMemo = OutlawProfileBuilder.mergeProfileMemoBlock(s.appearanceMemo, block)
        )
    }

    private fun showBirthEnvironmentPicker(
        context: Context,
        db: Sw25Database,
        currentSheet: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        onApplyUpdatedSheet: (CharacterSheet, String) -> Unit
    ) {
        val list = OutlawProfileBuilder.loadBirthEnvironmentItems(db, variant)
        if (list.isEmpty()) return
        val badge = OutlawProfileCatalog.provenanceBadge(list.first().isGeminiSupplement)
        val labels = mutableListOf("🎲 D66でランダムに環境を決定する")
        labels.addAll(list.map { "[${it.rollKey}] ${it.environment} — ${it.description}" })

        StyledChoiceDialog.Builder(context)
            .setTitle("生まれた環境表（${variant.displayName}）$badge")
            .setItems(labels.toTypedArray()) { _, idx ->
                val item = if (idx == 0) list.random() else list[idx - 1]
                val res = OutlawProfileBuilder.resolveEnvironmentWithSubTables(variant, item)
                val envStr = "${res.title}${if (res.subDetail.isNotBlank()) "（${res.subDetail}）" else ""}"
                var updated = currentSheet.copy(opbEnvironment = envStr)
                updated = syncSheetOpbMemo(updated, variant)
                onApplyUpdatedSheet(updated, "生まれた環境「$envStr」$badge を反映しました")
            }
            .setNegativeButton("戻る", null)
            .show()
    }

    private fun showChildhoodExperiencePicker(
        context: Context,
        db: Sw25Database,
        currentSheet: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        onApplyUpdatedSheet: (CharacterSheet, String) -> Unit
    ) {
        val categories = OutlawProfileCatalog.OpbCategory.values().filter { cat ->
            // グラスランナー系はMPなしのため純魔法カテゴリを非推奨注記付きまたは除外
            !(variant.parentRaceId == "grassrunner" && cat == OutlawProfileCatalog.OpbCategory.MAGIC_WARRIOR)
        }
        val catLabels = categories.map { "${it.label}の『幼少期の経験』表を開く" }.toTypedArray()

        StyledChoiceDialog.Builder(context)
            .setTitle("幼少期の経験：カテゴリを選択（${variant.displayName}）")
            .setItems(catLabels) { _, cIdx ->
                val cat = categories[cIdx]
                val rows = OutlawProfileCatalog.getChildhoodTableFor(variant, cat, db)
                val badge = OutlawProfileCatalog.provenanceBadge(rows.first().isGeminiSupplement)
                val diceLabel = if (rows.size > 6) "D66" else "1d6"
                val rowLabels = mutableListOf("🎲 ${diceLabel}でランダムに幼少期の経験を決定")
                rowLabels.addAll(
                    rows.map { r ->
                        "[${r.rollLabel}] ${r.title}［${r.tendency}］\n  能力値: ${r.previewStats(variant)}"
                    }
                )
                StyledChoiceDialog.Builder(context)
                    .setTitle("${variant.displayName}・${cat.label} $badge")
                    .setItems(rowLabels.toTypedArray()) { _, rIdx ->
                        val picked = if (rIdx == 0) rows.random() else rows[rIdx - 1]
                        var updated = currentSheet.copy(
                            birth = "${cat.label}（${picked.tendency}）",
                            sttBaseTec = picked.baseTec,
                            sttBasePhy = picked.basePhy,
                            sttBaseSpi = picked.baseSpi,
                            sttBaseA = picked.sttA,
                            sttBaseB = picked.sttB,
                            sttBaseC = picked.sttC,
                            sttBaseD = picked.sttD,
                            sttBaseE = picked.sttE,
                            sttBaseF = picked.sttF,
                            sttAddA = variant.statModA,
                            sttAddB = variant.statModB,
                            sttAddC = variant.statModC,
                            sttAddD = variant.statModD,
                            sttAddE = variant.statModE,
                            sttAddF = variant.statModF,
                            opbCategoryType = currentSheet.opbCategoryType.ifBlank { cat.label },
                            opbChildhood = "${picked.title}［${picked.tendency}］"
                        )
                        updated = syncSheetOpbMemo(updated, variant)
                        onApplyUpdatedSheet(
                            updated,
                            "幼少期の経験「${picked.title}」(${picked.previewStats(variant)}) $badge を反映しました"
                        )
                    }
                    .setNegativeButton("戻る", null)
                    .show()
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showReasonPicker(
        context: Context,
        db: Sw25Database,
        currentSheet: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        onApplyUpdatedSheet: (CharacterSheet, String) -> Unit
    ) {
        val isVag = currentSheet.isVagrant
        val entries = OutlawProfileBuilder.loadReasonEntries(db, isVag)
        val tableTitle = if (isVag) "ヴァグランツになった理由" else "冒険に出た理由"
        val opts = mutableListOf("🎲 D66でランダムに決定する")
        opts.addAll(entries.map { "[${it.first}] ${it.second}" })

        StyledChoiceDialog.Builder(context)
            .setTitle("$tableTitle 表（全${entries.size}項目）")
            .setItems(opts.toTypedArray()) { _, idx ->
                val chosen = if (idx == 0) entries.random() else entries[idx - 1]
                var updated = currentSheet.copy(opbReason = "[${chosen.first}] ${chosen.second}")
                updated = syncSheetOpbMemo(updated, variant)
                onApplyUpdatedSheet(updated, "$tableTitle「${chosen.second}」を反映しました")
            }
            .setNegativeButton("戻る", null)
            .show()
    }

    private fun showPersonalityEditorDialog(
        context: Context,
        db: Sw25Database,
        currentSheet: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        leftNeighborName: String,
        onApplyUpdatedSheet: (CharacterSheet, String) -> Unit
    ) {
        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorBlue = ContextCompat.getColor(context, R.color.accent_blue)

        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 8))
        }
        scroll.addView(box)

        val etCreed1 = EditText(context).apply {
            setText(currentSheet.personalityCreed1)
            hint = "信条1（例: 自由［肯定］）"
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
        }
        val etCreed2 = EditText(context).apply {
            setText(currentSheet.personalityCreed2)
            hint = "信条2（例: 権力［否定］）"
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
        }
        val etPride = EditText(context).apply {
            setText(currentSheet.personalityPride)
            hint = "矜持／執着（例: 敵に背を向けない）"
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
        }
        val neighborHint = if (leftNeighborName.isNotBlank()) "左隣（$leftNeighborName）との関係性" else "左隣のキャラクターとの関係性"
        val etRelation = EditText(context).apply {
            setText(currentSheet.neighborRelation)
            hint = "$neighborHint（例: 友人/腐れ縁）"
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
        }

        val btnRollAll = Button(context).apply {
            text = "🎲 信条×2［肯定/否定］・矜持・関係性を一括ダイス決定"
            textSize = 11.5f
            setTextColor(colorBlue)
            setOnClickListener {
                val rolled = OutlawProfileBuilder.rollPersonality(db)
                etCreed1.setText(rolled.creed1)
                etCreed2.setText(rolled.creed2)
                etPride.setText(rolled.pride)
                etRelation.setText(rolled.neighborRelation)
            }
        }
        box.addView(btnRollAll)

        fun addField(lbl: String, ed: EditText, pickBtnLabel: String, onPick: () -> Unit) {
            val rowHdr = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(context, 6), 0, 0)
            }
            rowHdr.addView(TextView(context).apply {
                text = lbl
                textSize = 11f
                setTextColor(colorSecondary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            rowHdr.addView(Button(context).apply {
                text = pickBtnLabel
                textSize = 10f
                setOnClickListener { onPick() }
            })
            box.addView(rowHdr)
            box.addView(ed)
        }

        val creedRows = OutlawProfileBuilder.loadCreedRows(db)
        val prideRows = OutlawProfileBuilder.loadPrideRows(db)
        val relRows = OutlawProfileBuilder.loadNeighborRelationRows(db)

        fun pickCreedInto(targetEd: EditText) {
            val labels = creedRows.flatMap { r ->
                listOf("${r.creed}［肯定］", "${r.creed}［否定］")
            }.toTypedArray()
            StyledChoiceDialog.Builder(context)
                .setTitle("「信条」決定表（肯定／否定）")
                .setItems(labels) { _, i -> targetEd.setText(labels[i]) }
                .show()
        }

        addField("信条①（肯定／否定）", etCreed1, "表から選択") { pickCreedInto(etCreed1) }
        addField("信条②（肯定／否定）", etCreed2, "表から選択") { pickCreedInto(etCreed2) }
        addField("矜持／執着", etPride, "表から選択") {
            val labels = prideRows.map { "[${it.first}] ${it.second}" }.toTypedArray()
            StyledChoiceDialog.Builder(context)
                .setTitle("「矜持／執着」決定表")
                .setItems(labels) { _, i -> etPride.setText(prideRows[i].second) }
                .show()
        }
        addField(neighborHint, etRelation, "表から選択") {
            val labels = relRows.map { "[${it.first}] ${it.second}" }.toTypedArray()
            StyledChoiceDialog.Builder(context)
                .setTitle("左隣のキャラクターとの関係性表")
                .setItems(labels) { _, i -> etRelation.setText(relRows[i].second) }
                .show()
        }

        if (currentSheet.personalityCreed1.isBlank() && currentSheet.personalityPride.isBlank()) {
            btnRollAll.performClick()
        }

        AlertDialog.Builder(context)
            .setTitle("選択ルール：パーソナリティ設定")
            .setView(scroll)
            .setPositiveButton("反映") { _, _ ->
                var updated = currentSheet.copy(
                    personalityCreed1 = etCreed1.text.toString().trim(),
                    personalityCreed2 = etCreed2.text.toString().trim(),
                    personalityPride = etPride.text.toString().trim(),
                    neighborRelation = etRelation.text.toString().trim()
                )
                updated = syncSheetOpbMemo(updated, variant)
                onApplyUpdatedSheet(updated, "パーソナリティ（信条・矜持・関係性）を反映しました")
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun showSwordGraceEditorDialog(
        context: Context,
        currentSheet: CharacterSheet,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        onApplyUpdatedSheet: (CharacterSheet, String) -> Unit
    ) {
        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(context, R.color.accent_amber)

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 8))
        }

        box.addView(TextView(context).apply {
            text = "【OPB選択ルール：ロールプレイボーナス「剣の恩寵」】\n" +
                "セッション開始時に『名乗りゼリフ』（2回目以降は『冒険の宣誓』）を読み上げることで1セッション1回獲得します。\n" +
                "・効果①（事前宣言）：自分の行為判定前に宣言して【+4】（失敗した場合、剣の恩寵は失われません！）\n" +
                "・効果②（事後支援）：他者の行為判定結果を見てから宣言して【+2】（重複不可・成否問わず消費）"
            textSize = 11f
            setTextColor(colorSecondary)
            setPadding(0, 0, 0, dp(context, 8))
        })

        val cbEnable = CheckBox(context).apply {
            text = "このキャラクターで選択ルール「剣の恩寵」を有効にする"
            textSize = 12f
            setTextColor(colorPrimary)
            isChecked = currentSheet.swordGraceEnabled || currentSheet.swordGracePhrase.isNotBlank()
        }
        box.addView(cbEnable)

        val cbAvailable = CheckBox(context).apply {
            text = "✨ 現在「剣の恩寵」を保有中（未使用・1回発動可能）"
            textSize = 12f
            setTextColor(colorAmber)
            isChecked = if (currentSheet.swordGraceEnabled) currentSheet.swordGraceAvailable else true
        }
        box.addView(cbAvailable)

        val etPhrase = EditText(context).apply {
            setText(
                currentSheet.swordGracePhrase.ifBlank {
                    OutlawProfileCatalog.generateSwordGracePhrase(
                        name = currentSheet.characterName,
                        raceDisplay = variant.displayName,
                        isVagrant = currentSheet.isVagrant,
                        creed1 = currentSheet.personalityCreed1,
                        creed2 = currentSheet.personalityCreed2,
                        pride = currentSheet.personalityPride,
                        reason = currentSheet.opbReason
                    )
                }
            )
            hint = "名乗りゼリフ／冒険の宣誓を入力"
            minLines = 3
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
        }
        box.addView(etPhrase)

        box.addView(Button(context).apply {
            text = "🎲 信条・矜持から名乗りゼリフを自動生成し直す"
            textSize = 11.5f
            setOnClickListener {
                etPhrase.setText(
                    OutlawProfileCatalog.generateSwordGracePhrase(
                        name = currentSheet.characterName,
                        raceDisplay = variant.displayName,
                        isVagrant = currentSheet.isVagrant,
                        creed1 = currentSheet.personalityCreed1,
                        creed2 = currentSheet.personalityCreed2,
                        pride = currentSheet.personalityPride,
                        reason = currentSheet.opbReason
                    )
                )
            }
        })

        AlertDialog.Builder(context)
            .setTitle("✨ 選択ルール：剣の恩寵＆名乗りゼリフ")
            .setView(box)
            .setPositiveButton("保存・名乗り獲得") { _, _ ->
                var updated = currentSheet.copy(
                    swordGraceEnabled = cbEnable.isChecked,
                    swordGraceAvailable = cbEnable.isChecked && cbAvailable.isChecked,
                    swordGracePhrase = etPhrase.text.toString().trim()
                )
                updated = syncSheetOpbMemo(updated, variant)
                onApplyUpdatedSheet(updated, "「剣の恩寵」設定を更新しました")
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 4. OPB「タイプ別装備品表＋特定技能用アイテムパック」一括購入ダイアログ
    // =========================================================================
    fun showOpbEquipSetPurchaseDialog(
        context: Context,
        db: Sw25Database,
        currentSheet: CharacterSheet,
        onPurchased: (CharacterSheet, String) -> Unit
    ) {
        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(context, R.color.accent_green)

        val allSets = OutlawProfileBuilder.loadOutlawEquipmentSets(db)
        val recSet = OutlawProfileBuilder.recommendBestEquipSet(db, currentSheet)
        val strVal = currentSheet.str()
        val fenLim = Sw25EquipRules.fencerReqStrLimit(currentSheet, strVal)

        val sortedSets = allSets.sortedByDescending { row ->
            var s = 0
            if (recSet != null && row.index == recSet.index) s += 10000
            val compatible = if (row.mainSkillName == "フェンサー") row.reqStr <= strVal else row.reqStr <= strVal
            if (compatible) s += 1000
            s - row.index
        }

        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 8))
        }
        scroll.addView(box)

        box.addView(TextView(context).apply {
            text = "現在所持金: ${currentSheet.money}G ｜ 筋力: $strVal（フェンサー必筋上限: $fenLim）\n" +
                "習得技能: ${currentSheet.learnedSkillsCompactSummary(6)}"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorGreen)
            setPadding(0, 0, 0, dp(context, 6))
        })

        val setLabels = mutableListOf("（タイプ別装備セットは買わず、下の技能パック／追加パックのみ購入）")
        sortedSets.forEach { row ->
            val recMark = if (recSet != null && row.index == recSet.index) "★推奨 " else ""
            setLabels.add("$recMark${row.typeLabel} [約${row.estimatedSetCost}G]\n  (${row.itemsPreview()})")
        }
        val spSet = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, setLabels)
            setSelection(if (sortedSets.isNotEmpty()) 1 else 0)
        }
        box.addView(TextView(context).apply {
            text = "OPB タイプ別装備品表（全${allSets.size}セット）"
            textSize = 11f
            setTextColor(colorSecondary)
        })
        box.addView(spSet)

        val cbSkillPacks = CheckBox(context).apply {
            text = "特定技能用アイテムパックを同時購入（習得中の全技能分・重複触媒は自動免除）"
            textSize = 11.5f
            setTextColor(colorPrimary)
            isChecked = true
        }
        box.addView(cbSkillPacks)

        val extraOptions = mutableListOf("追加パックなし（初期作成1,200G向け）")
        OutlawProfileCatalog.OPB_EXTRA_EQUIP_PACKS.forEach { p ->
            extraOptions.add("${p.title} — ${p.targetRoleLabel}")
        }
        val spExtra = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, extraOptions)
            setSelection(0)
        }
        box.addView(TextView(context).apply {
            text = "追加装備品パック（4Lv作成や余剰資金向け・任意）"
            textSize = 11f
            setTextColor(colorSecondary)
            setPadding(0, dp(context, 6), 0, 0)
        })
        box.addView(spExtra)

        val cbReplace = CheckBox(context).apply {
            text = "現在の武器・防具・インベントリを初期精算して入れ替える（新規作成時推奨）"
            textSize = 11f
            setTextColor(colorSecondary)
            isChecked = currentSheet.ownedInventory.isEmpty()
        }
        box.addView(cbReplace)

        AlertDialog.Builder(context)
            .setTitle("🎒 OPBタイプ別装備品表＆技能パック購入")
            .setView(scroll)
            .setPositiveButton("一括購入して装備") { _, _ ->
                val chosenSet = if (spSet.selectedItemPosition == 0) null else sortedSets[spSet.selectedItemPosition - 1]
                val chosenExtra = if (spExtra.selectedItemPosition == 0) null else OutlawProfileCatalog.OPB_EXTRA_EQUIP_PACKS[spExtra.selectedItemPosition - 1]
                val res = OutlawProfileBuilder.applyOpbEquipmentAndPacksToSheet(
                    db = db,
                    sheet = currentSheet,
                    chosenSet = chosenSet,
                    includeSkillPacks = cbSkillPacks.isChecked,
                    extraPack = chosenExtra,
                    replaceCurrentLoadout = cbReplace.isChecked,
                    sourceLabel = "OPBタイプ別装備表購入"
                )
                if (res.purchasedLabels.isEmpty()) {
                    Toast.makeText(context, "所持金不足または購入対象アイテムがありませんでした", Toast.LENGTH_LONG).show()
                } else {
                    val msg = "計${res.totalSpentGold}Gで購入＆自動装備しました！（残金 ${res.updatedSheet.money}G）\n${res.purchasedLabels.joinToString("、")}"
                    onPurchased(res.updatedSheet, msg)
                }
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 5. 2d6 行為判定ローラー（剣の恩寵 +4［失敗時温存］／仲間支援 +2 ＆ ピンゾロ+50EXP対応）
    // =========================================================================
    data class CheckOptionItem(
        val label: String,
        val baseValue: Int
    )

    fun showActionCheckWithSwordGraceDialog(
        context: Context,
        currentSheet: CharacterSheet,
        onSheetStateMutated: (CharacterSheet, String) -> Unit
    ) {
        val colorPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val colorAmber = ContextCompat.getColor(context, R.color.accent_amber)
        val colorGreen = ContextCompat.getColor(context, R.color.accent_green)

        val bestSco = maxOf(currentSheet.skillLevel("lvSco"), currentSheet.skillLevel("lvRan"))
        val bestSag = maxOf(currentSheet.skillLevel("lvSag"), currentSheet.skillLevel("lvRan"))
        val deathPenalty = if (currentSheet.raceAbility.contains("死に近い")) currentSheet.adventurerLevel() else 0
        val checks = mutableListOf(
            CheckOptionItem("生命抵抗力判定", currentSheet.vitResist()),
            CheckOptionItem("精神抵抗力判定", currentSheet.mndResist()),
            CheckOptionItem("生死判定（生命抵抗基準＋抵抗強化）", currentSheet.vitResist() - deathPenalty),
            CheckOptionItem("魔物知識判定", currentSheet.monsterKnowledge()),
            CheckOptionItem("先制判定", currentSheet.initiative()),
            CheckOptionItem("技巧パッケージ（スカウト/レンジャー+器用B）", (if (bestSco > 0) bestSco + currentSheet.dexB() else 0) + currentSheet.packTecAdd),
            CheckOptionItem("運動パッケージ（スカウト/レンジャー+敏捷B）", (if (bestSco > 0) bestSco + currentSheet.agiB() else 0) + currentSheet.packAgiAdd),
            CheckOptionItem("観察パッケージ（スカウト/レンジャー+知力B）", (if (bestSco > 0) bestSco + currentSheet.intB() else 0) + currentSheet.packObsAdd),
            CheckOptionItem("知識パッケージ（セージ+知力B）", (if (currentSheet.skillLevel("lvSag") > 0) currentSheet.skillLevel("lvSag") + currentSheet.intB() else if (bestSag > 0) 0 else 0) + currentSheet.packKnoAdd)
        )
        currentSheet.weapons.filter { it.name.isNotBlank() }.forEach { w ->
            checks.add(CheckOptionItem("命中力判定（${w.name}）", currentSheet.calcWeaponHit(w)))
        }
        CharacterSheet.MAGIC_SKILL_KEYS.filter { currentSheet.skillLevel(it) > 0 }.forEach { mk ->
            val mName = CharacterSheet.SKILL_DEF_MAP[mk]?.name ?: mk
            checks.add(CheckOptionItem("魔法行使判定（$mName）", currentSheet.magicPower(mk)))
        }
        if (currentSheet.race.contains("ウィークリング")) {
            checks.add(CheckOptionItem("弱点隠蔽判定（［蛮族の身体］冒険者Lv+知力B）", currentSheet.adventurerLevel() + currentSheet.intB()))
        }

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 8))
        }

        val spCheck = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                checks.map { "${it.label}（基準値: ${it.baseValue}）" }
            )
        }
        box.addView(spCheck)

        val rowInputs = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, dp(context, 6))
        }
        val etTarget = EditText(context).apply {
            hint = "目標値(任意: 例 12)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(context, 6) }
        }
        val etMod = EditText(context).apply {
            hint = "一時修正(例 +1 / -2)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            setTextColor(colorPrimary)
            setHintTextColor(colorSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowInputs.addView(etTarget)
        rowInputs.addView(etMod)
        box.addView(rowInputs)

        val graceReady = currentSheet.swordGraceEnabled && currentSheet.swordGraceAvailable
        val cbUseOwnGrace = CheckBox(context).apply {
            text = if (graceReady) {
                "✨ 剣の恩寵を事前宣言する（達成値+4 ／ 失敗時は恩寵を失わない！）"
            } else if (currentSheet.swordGraceEnabled) {
                "剣の恩寵（現在消費済み — 下のボタンで回復可能）"
            } else {
                "剣の恩寵（未有効化 — OPB経歴設定から有効化可能）"
            }
            textSize = 11.5f
            setTextColor(if (graceReady) colorAmber else colorSecondary)
            isEnabled = graceReady
            isChecked = false
        }
        box.addView(cbUseOwnGrace)

        val tvResult = TextView(context).apply {
            text = "判定項目を選んで「🎲 2d6判定を実行」を押してください。"
            textSize = 12.5f
            setBackgroundResource(R.drawable.bg_stat_cell)
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            setTextColor(colorGreen)
        }
        box.addView(tvResult)

        var workingSheet = currentSheet

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 8), 0, 0)
        }
        val btnRoll = Button(context).apply {
            text = "🎲 2d6判定を実行"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f).apply { marginEnd = dp(context, 4) }
            setOnClickListener {
                val item = checks[spCheck.selectedItemPosition]
                val targetVal = etTarget.text.toString().trim().toIntOrNull()
                val modVal = etMod.text.toString().trim().toIntOrNull() ?: 0
                val useGrace = cbUseOwnGrace.isChecked && workingSheet.swordGraceEnabled && workingSheet.swordGraceAvailable

                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val diceSum = d1 + d2
                val isFumble = diceSum == 2
                val isCritSix = diceSum == 12
                val graceAdd = if (useGrace && !isFumble) 4 else 0
                val total = if (isFumble) 0 else item.baseValue + modVal + graceAdd + diceSum

                val outcomeMsg = buildString {
                    if (useGrace && workingSheet.swordGracePhrase.isNotBlank()) {
                        appendLine("🗣 名乗り: ${workingSheet.swordGracePhrase}")
                    }
                    val modStr = if (modVal != 0) (if (modVal > 0) "+$modVal" else "$modVal") else ""
                    val graceStr = if (graceAdd > 0) "+恩寵4" else ""
                    appendLine("🎲 ${item.label}: 基準${item.baseValue}$modStr$graceStr + ($d1,$d2)[$diceSum] = 【達成値 $total】")
                    when {
                        isFumble -> {
                            appendLine("💥 1ゾロ自動失敗！（ピンゾロ経験点 +50 EXP を自動加算）")
                            workingSheet = workingSheet.withAppendedAssetLog(
                                timestamp = CharacterRepository.nowTimestamp(),
                                source = "判定ロール",
                                expDelta = 50,
                                moneyDelta = 0,
                                reason = "ピンゾロ(1ゾロ)自動失敗ボーナス [${item.label}]",
                                newFumbleExp = workingSheet.fumbleExp + 50
                            )
                            if (useGrace) {
                                appendLine("✨ OPBルール：失敗したため「剣の恩寵」は失われず温存されました！")
                            }
                            onSheetStateMutated(workingSheet, "ピンゾロ +50 EXP を記録しました")
                        }
                        isCritSix -> {
                            appendLine("🌟 6ゾロ自動成功！")
                            if (useGrace) {
                                workingSheet = workingSheet.copy(swordGraceAvailable = false)
                                cbUseOwnGrace.isChecked = false
                                cbUseOwnGrace.isEnabled = false
                                appendLine("✨ 「剣の恩寵(+4)」を消費しました。")
                                onSheetStateMutated(workingSheet, "剣の恩寵を使用して判定に成功しました")
                            }
                        }
                        targetVal != null -> {
                            val success = total >= targetVal
                            appendLine(if (success) "✅ 目標値 $targetVal → 【成功！】" else "❌ 目標値 $targetVal → 【失敗】")
                            if (useGrace) {
                                if (success) {
                                    workingSheet = workingSheet.copy(swordGraceAvailable = false)
                                    cbUseOwnGrace.isChecked = false
                                    cbUseOwnGrace.isEnabled = false
                                    appendLine("✨ 判定成功により「剣の恩寵(+4)」を消費しました。")
                                    onSheetStateMutated(workingSheet, "剣の恩寵(+4)で目標値$targetVal に成功！（恩寵消費）")
                                } else {
                                    appendLine("✨ OPBルール：ボーナスを得ても失敗したため、「剣の恩寵」は失われず温存されました！")
                                }
                            }
                        }
                        useGrace -> {
                            workingSheet = workingSheet.copy(swordGraceAvailable = false)
                            cbUseOwnGrace.isChecked = false
                            cbUseOwnGrace.isEnabled = false
                            appendLine("✨ 「剣の恩寵(+4)」を消費しました（※もしGM目標値に届かず失敗だった場合は下の「恩寵獲得/回復」で戻せます）。")
                            onSheetStateMutated(workingSheet, "剣の恩寵(+4)を使用しました")
                        }
                    }
                }
                tvResult.text = outcomeMsg.trim()
            }
        }
        btnRow.addView(btnRoll)

        if (currentSheet.swordGraceEnabled) {
            val btnAllyOrRestore = Button(context).apply {
                text = if (workingSheet.swordGraceAvailable) "🤝 仲間支援+2消費" else "🗣 名乗りで恩寵回復"
                textSize = 11f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    if (workingSheet.swordGraceAvailable) {
                        workingSheet = workingSheet.copy(swordGraceAvailable = false)
                        cbUseOwnGrace.isChecked = false
                        cbUseOwnGrace.isEnabled = false
                        text = "🗣 名乗りで恩寵回復"
                        tvResult.text = "🤝 仲間の行為判定結果を見てから「剣の恩寵」を宣言！\n対象の味方の達成値に【+2】（重複不可）を与え、恩寵を消費しました。"
                        onSheetStateMutated(workingSheet, "仲間の判定支援(+2)に剣の恩寵を使用しました")
                    } else {
                        workingSheet = workingSheet.copy(swordGraceAvailable = true)
                        cbUseOwnGrace.isEnabled = true
                        cbUseOwnGrace.setTextColor(colorAmber)
                        cbUseOwnGrace.text = "✨ 剣の恩寵を事前宣言する（達成値+4 ／ 失敗時は恩寵を失わない！）"
                        text = "🤝 仲間支援+2消費"
                        tvResult.text = "🗣 ${workingSheet.swordGracePhrase.ifBlank { "名乗り／冒険の宣誓！" }}\n→ 「剣の恩寵」を獲得（回復）しました！"
                        onSheetStateMutated(workingSheet, "名乗りを上げて「剣の恩寵」を獲得しました")
                    }
                }
            }
            btnRow.addView(btnAllyOrRestore)
        }
        box.addView(btnRow)

        AlertDialog.Builder(context)
            .setTitle("🎲 2d6行為判定 ＆ 剣の恩寵ローラー")
            .setView(box)
            .setPositiveButton("閉じる", null)
            .show()
    }
}
