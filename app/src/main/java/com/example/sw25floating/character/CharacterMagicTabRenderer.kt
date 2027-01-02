package com.example.sw25floating.character

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.sw25floating.combat.BasicCombatEngine
import com.example.sw25floating.data.MasterMagic
import com.example.sw25floating.data.Sw25Database
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlin.random.Random

/**
 * キャラクター画面「魔法」サブタブ：
 * 習得している魔法技能・契約パターン・信仰神・秘伝から「現在使用可能な魔法一覧」を自動抽出し、
 * 魔力・消費MP（軽減反映）・威力表・射程・対象・効果要約・行使試振を現代的カードUIで表示する。
 */
object CharacterMagicTabRenderer {

    private var cachedAllMagics: List<MasterMagic>? = null

    private val DAIKEHORN_SECRET_SPELL_NAMES = setOf(
        "スノウメン",
        "フロストフィールドⅠ",
        "フロストフィールドⅡ",
        "エレメントスワップ",
        "シバリング・レゾナンス",
        "フリージング・ゾーン"
    )

    data class MagicSystemEntry(
        val systemKey: String,
        val displayTitle: String,
        val icon: String,
        val skillLv: Int,
        val magicPower: Int,
        val accentHex: String,
        val badgeBgHex: String,
        val note: String = ""
    )

    data class UsableSpellItem(
        val magic: MasterMagic,
        val systemKey: String,
        val systemTitle: String,
        val systemIcon: String,
        val magicPower: Int,
        val baseMp: Int,
        val effectiveMp: Int,
        val roleType: String, // "attack" | "heal" | "support"
        val accentHex: String
    )

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun makeBg(
        ctx: Context,
        fillHex: String,
        strokeHex: String? = null,
        radiusDp: Int = 12,
        strokeDp: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null) {
            setStroke(dp(ctx, strokeDp).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    private fun loadAllMagicsCached(ctx: Context): List<MasterMagic> {
        val existing = cachedAllMagics
        if (existing != null) return existing
        val loaded = Sw25Database.getInstance(ctx).searchMagics("")
        cachedAllMagics = loaded
        return loaded
    }

    private fun normalizeFaithName(raw: String): String =
        raw.replace("＝", "=")
            .substringBefore("（")
            .substringBefore("(")
            .replace("“", "")
            .replace("”", "")
            .trim()

    private fun matchesCharacterFaith(charFaithRaw: String, spellFaithRaw: String): Boolean {
        if (charFaithRaw.isBlank() || spellFaithRaw.isBlank()) return false
        val cf = normalizeFaithName(charFaithRaw)
        val sf = normalizeFaithName(spellFaithRaw)
        return cf.isNotEmpty() && sf.isNotEmpty() && (cf.contains(sf) || sf.contains(cf))
    }

    fun collectMagicSystems(sheet: CharacterSheet): List<MagicSystemEntry> {
        val out = mutableListOf<MagicSystemEntry>()
        val sor = sheet.skillLevel("lvSor")
        val con = sheet.skillLevel("lvCon")
        val pri = sheet.skillLevel("lvPri")
        val mag = sheet.skillLevel("lvMag")
        val fai = sheet.skillLevel("lvFai")
        val dru = sheet.skillLevel("lvDru")
        val dem = sheet.skillLevel("lvDem")
        val extraMag = sheet.raceMagicPowerBonus() + sheet.globalAtMods().magicPowerMod

        if (sor > 0) {
            out.add(MagicSystemEntry("sor", "真語魔法", "🔥", sor, sheet.magicPower("lvSor"), "#38BDF8", "#0C4A6E"))
        }
        if (con > 0) {
            out.add(MagicSystemEntry("con", "操霊魔法", "👻", con, sheet.magicPower("lvCon"), "#A78BFA", "#2E1065"))
        }
        if (sor >= 1 && con >= 1) {
            val deepMaxLv = minOf(sor, con)
            val deepPower = maxOf(sor, con) + sheet.intB() + extraMag
            out.add(
                MagicSystemEntry(
                    "deep",
                    "深智魔法",
                    "🔮",
                    deepMaxLv,
                    deepPower,
                    "#F472B6",
                    "#500724",
                    note = "ウィザード Lv.$deepMaxLv まで行使可"
                )
            )
        }
        if (pri > 0) {
            val faithLabel = normalizeFaithName(sheet.faith).ifEmpty { "信仰未設定" }
            out.add(
                MagicSystemEntry(
                    "pri",
                    "神聖魔法",
                    "🙏",
                    pri,
                    sheet.magicPower("lvPri"),
                    "#FCD34D",
                    "#451A03",
                    note = "信仰: $faithLabel"
                )
            )
        }
        if (mag > 0) {
            out.add(MagicSystemEntry("mag", "魔動機術", "⚙", mag, sheet.magicPower("lvMag"), "#67E8F9", "#083344"))
        }
        if (fai > 0) {
            val (elemRank, spRank) = BasicCombatEngine.fairyContractStaticMaxRanks(fai, sheet.fairyContractPattern)
            val rankNote = "${sheet.fairyContractPattern}（属性Rank$elemRank${if (spRank > 0) " / カオスRank$spRank" else ""}）"
            out.add(
                MagicSystemEntry(
                    "fai",
                    "妖精魔法",
                    "🧚",
                    fai,
                    sheet.magicPower("lvFai"),
                    "#34D399",
                    "#064E3B",
                    note = rankNote
                )
            )
        }
        if (dru > 0) {
            out.add(MagicSystemEntry("dru", "森羅魔法", "🌿", dru, sheet.magicPower("lvDru"), "#86EFAC", "#14532D"))
        }
        if (dem > 0) {
            out.add(MagicSystemEntry("dem", "召異魔法", "👿", dem, sheet.magicPower("lvDem"), "#FCA5A5", "#450A0A"))
        }
        return out
    }

    private fun computeMpReductionForSystem(sheet: CharacterSheet, systemKey: String): Int {
        val feats = sheet.allFeatNamesCombined()
        var red = 0
        if (sheet.skillLevel("lvSag") >= 9 || feats.contains("マナセーブ")) red += 1
        val targetFeatSub = when (systemKey) {
            "sor" -> listOf("MP軽減/ソーサラー", "MP軽減／ソーサラー")
            "con" -> listOf("MP軽減/コンジャラー", "MP軽減／コンジャラー")
            "deep" -> listOf("MP軽減/ウィザード", "MP軽減／ウィザード", "MP軽減/ソーサラー", "MP軽減/コンジャラー")
            "pri" -> listOf("MP軽減/プリースト", "MP軽減／プリースト")
            "mag" -> listOf("MP軽減/マギテック", "MP軽減／マギテック")
            "fai" -> listOf("MP軽減/フェアリーテイマー", "MP軽減／フェアリーテイマー")
            "dru" -> listOf("MP軽減/ドルイド", "MP軽減／ドルイド")
            "dem" -> listOf("MP軽減/デーモンルーラー", "MP軽減／デーモンルーラー")
            else -> emptyList()
        }
        if (targetFeatSub.any { feats.contains(it) }) red += 1
        return red
    }

    private fun classifySpellRole(m: MasterMagic): String {
        val txt = "${m.name} ${m.summary} ${m.description}"
        val isHeal = txt.contains("回復") || txt.contains("キュア") || txt.contains("ヒール") || txt.contains("再生")
        if (isHeal && !txt.contains("ダメージを与")) return "heal"
        if (m.k != null || txt.contains("ダメージ") || txt.contains("物理ダメージ") || txt.contains("魔法ダメージ")) {
            return "attack"
        }
        return "support"
    }

    fun collectUsableSpells(ctx: Context, sheet: CharacterSheet, includeCantrips: Boolean = false): List<UsableSpellItem> {
        val systems = collectMagicSystems(sheet).associateBy { it.systemKey }
        if (systems.isEmpty() && !includeCantrips) return emptyList()

        val allMagics = loadAllMagicsCached(ctx)
        val mysticText = sheet.mysticArtsText
        val (fairyElemRank, fairySpecialRank) = BasicCombatEngine.fairyContractStaticMaxRanks(
            sheet.skillLevel("lvFai"),
            sheet.fairyContractPattern
        )

        val result = mutableListOf<UsableSpellItem>()
        for (m in allMagics) {
            val cleanName = m.name.removePrefix("【").removeSuffix("】").trim()
            val matchedSys: MagicSystemEntry? = when {
                m.skillCategory == "真語魔法" -> {
                    systems["sor"]?.takeIf { m.level <= it.skillLv }
                }
                m.skillCategory == "操霊魔法" -> {
                    val sys = systems["con"]
                    if (sys == null || m.level > sys.skillLv) null
                    else if (cleanName in DAIKEHORN_SECRET_SPELL_NAMES && !mysticText.contains(cleanName) && !mysticText.contains("ダイケホーン")) null
                    else sys
                }
                m.skillCategory == "深智魔法" -> {
                    systems["deep"]?.takeIf { m.level <= it.skillLv }
                }
                m.skillCategory == "基本神聖魔法" -> {
                    val sys = systems["pri"]
                    if (sys == null || m.level > sys.skillLv) {
                        null
                    } else if (cleanName.startsWith("ターンバック・グレイス")) {
                        if (BurlightCultureCatalog.sealedBaseMpForTurnbackLevel(sheet, m.level) != null) sys else null
                    } else if (BurlightCultureCatalog.isBasicDivineSpellSealed(sheet, cleanName)) {
                        null
                    } else {
                        sys
                    }
                }
                m.skillCategory == "特殊神聖魔法" -> {
                    val mantleRhalis = BurlightCultureCatalog.unlockedRhalisSpellsByMantle(sheet)
                    systems["pri"]?.takeIf {
                        m.level <= it.skillLv &&
                            (matchesCharacterFaith(sheet.faith, m.faith) || cleanName in mantleRhalis)
                    }
                }
                m.skillCategory == "魔動機術" -> {
                    systems["mag"]?.takeIf { m.level <= it.skillLv }
                }
                m.skillCategory == "基本妖精魔法" -> {
                    systems["fai"]?.takeIf { m.level <= it.skillLv }
                }
                m.skillCategory.startsWith("属性妖精魔法") -> {
                    systems["fai"]?.takeIf { m.level <= fairyElemRank }
                }
                m.skillCategory == "特殊妖精魔法" -> {
                    systems["fai"]?.takeIf { fairySpecialRank > 0 && m.level <= fairySpecialRank }
                }
                m.skillCategory == "森羅魔法" -> {
                    systems["dru"]?.takeIf { m.level <= it.skillLv }
                }
                m.skillCategory == "召異魔法" -> {
                    systems["dem"]?.takeIf { m.level <= it.skillLv }
                }
                m.skillCategory == "小魔法" && includeCantrips -> {
                    MagicSystemEntry("cantrip", "小魔法", "✨", 1, 0, "#CBD5E1", "#1E293B")
                }
                else -> null
            }

            if (matchedSys != null) {
                val rawMp = m.mpCost ?: 0
                val red = if (rawMp > 0) computeMpReductionForSystem(sheet, matchedSys.systemKey) else 0
                val effMp = if (rawMp <= 0) 0 else (rawMp - red).coerceAtLeast(1)
                result.add(
                    UsableSpellItem(
                        magic = m,
                        systemKey = matchedSys.systemKey,
                        systemTitle = when {
                            m.skillCategory == "特殊神聖魔法" -> "特殊神聖(${m.faith})"
                            m.skillCategory.startsWith("属性妖精魔法") -> m.skillCategory.replace("属性妖精魔法", "妖精")
                            m.skillCategory == "特殊妖精魔法" -> "妖精(カオス)"
                            else -> matchedSys.displayTitle
                        },
                        systemIcon = matchedSys.icon,
                        magicPower = matchedSys.magicPower,
                        baseMp = rawMp,
                        effectiveMp = effMp,
                        roleType = classifySpellRole(m),
                        accentHex = matchedSys.accentHex
                    )
                )
            }
        }
        return result
    }

    fun countUsableMagics(ctx: Context, sheet: CharacterSheet): Int =
        collectUsableSpells(ctx, sheet, includeCantrips = false).size

    // UIフィルタ状態（タブ切替中も保持）
    private var selectedSystemFilter: String = "all"
    private var selectedRoleFilter: String = "all"
    private var selectedFairyAttrFilter: String = "all"
    private var sortDescendingLevel: Boolean = false
    private var includeCantripsToggle: Boolean = false
    private var searchQueryText: String = ""

    fun renderMagicSubTab(
        ctx: Context,
        container: LinearLayout,
        sheet: CharacterSheet,
        onJumpToSkillsTab: () -> Unit,
        onOpenMagicShop: () -> Unit
    ) {
        container.removeAllViews()
        val systems = collectMagicSystems(sheet)
        val allUsable = collectUsableSpells(ctx, sheet, includeCantrips = includeCantripsToggle)

        if (selectedSystemFilter != "all" && selectedSystemFilter != "cantrip" && systems.none { it.systemKey == selectedSystemFilter }) {
            selectedSystemFilter = "all"
        }

        // 1. 上部キャスターサマリーカード
        val heroCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeBg(ctx, "#111827", "#334155", 14, 1)
            setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
        }

        val hTop = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hTop.addView(TextView(ctx).apply {
            text = "✦ 使用可能な魔法一覧"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        hTop.addView(TextView(ctx).apply {
            text = "🛒 魔晶石・発動体ショップ"
            textSize = 10.5f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#ECFDF5"))
            background = makeBg(ctx, "#059669", "#34D399", 999, 1)
            setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
            setOnClickListener { onOpenMagicShop() }
        })
        heroCard.addView(hTop)

        if (systems.isEmpty()) {
            heroCard.addView(TextView(ctx).apply {
                text = "現在、習得している魔法使い系技能はありません。\nソーサラー・コンジャラー・プリースト・マギテック・フェアリーテイマー・ドルイド・デーモンルーラーを習得すると、行使できるすべての魔法・消費MP・威力・魔力がここに一覧表示されます。"
                textSize = 11.5f
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 10))
            })

            val emptyBtnRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            emptyBtnRow.addView(TextView(ctx).apply {
                text = "⬆️ 「技能」タブで魔法技能を習得する"
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = makeBg(ctx, "#0284C7", "#38BDF8", 10, 1)
                setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, 6)
                }
                setOnClickListener { onJumpToSkillsTab() }
            })
            emptyBtnRow.addView(TextView(ctx).apply {
                text = if (includeCantripsToggle) "✨ 小魔法を隠す" else "✨ 小魔法(19種)を見る"
                textSize = 11f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#BAE6FD"))
                background = makeBg(ctx, "#1E293B", "#334155", 10, 1)
                setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                setOnClickListener {
                    includeCantripsToggle = !includeCantripsToggle
                    renderMagicSubTab(ctx, container, sheet, onJumpToSkillsTab, onOpenMagicShop)
                }
            })
            heroCard.addView(emptyBtnRow)
            container.addView(heroCard)
            if (!includeCantripsToggle) return
        } else {
            val mpDisplay = if (sheet.hasNoMp()) "なし(マナ不干渉)" else "${sheet.maxMp()}"
            heroCard.addView(TextView(ctx).apply {
                text = "💧 最大MP: $mpDisplay  ｜  知力B: +${sheet.intB()}  ｜  使用可能: 全 ${allUsable.size} 種"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
            })

            // 習得魔法系統ごとの魔力カードグリッド（2列）
            systems.chunked(2).forEachIndexed { rIdx, pair ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        if (rIdx > 0) topMargin = dp(ctx, 5)
                    }
                }
                pair.forEachIndexed { cIdx, sys ->
                    val tile = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        background = makeBg(ctx, "#1E293B", sys.accentHex, 10, 1)
                        setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (cIdx == 0 && pair.size == 2) marginEnd = dp(ctx, 6)
                        }
                        setOnClickListener {
                            selectedSystemFilter = if (selectedSystemFilter == sys.systemKey) "all" else sys.systemKey
                            renderMagicSubTab(ctx, container, sheet, onJumpToSkillsTab, onOpenMagicShop)
                        }
                    }
                    val tr = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    tr.addView(TextView(ctx).apply {
                        text = "${sys.icon} ${sys.displayTitle} Lv.${sys.skillLv}"
                        textSize = 11.5f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#F8FAFC"))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    tr.addView(TextView(ctx).apply {
                        text = "魔力 +${sys.magicPower}"
                        textSize = 11.5f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(sys.accentHex))
                    })
                    tile.addView(tr)
                    if (sys.note.isNotBlank()) {
                        tile.addView(TextView(ctx).apply {
                            text = sys.note
                            textSize = 9.8f
                            isSingleLine = true
                            setTextColor(Color.parseColor("#CBD5E1"))
                            setPadding(0, dp(ctx, 2), 0, 0)
                        })
                    }
                    row.addView(tile)
                }
                heroCard.addView(row)
            }

            // 魔法関連の有効戦闘特技・防具ペナルティ注意表示
            val feats = sheet.effectiveCombatFeats()
            val magicFeats = feats.filter { f ->
                f.contains("魔法") || f.contains("ターゲッティング") || f.contains("鷹の目") ||
                    f.contains("MP軽減") || f.contains("魔力強化") || f.contains("キャスト") || f.contains("マルチアクション") || f.contains("マナセーブ")
            }
            if (magicFeats.isNotEmpty()) {
                heroCard.addView(TextView(ctx).apply {
                    text = "⚡ 魔法特技: " + magicFeats.joinToString("・") { "《${it.removePrefix("《").removeSuffix("》")}》" }
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#6EE7B7"))
                    setPadding(0, dp(ctx, 6), 0, 0)
                })
            }
            val eqArmors = sheet.armors.filterIndexed { idx, a ->
                a.name.isNotBlank() && (sheet.armorCombos.firstOrNull()?.checkedIndices?.contains(idx) != false)
            }
            val armorPen = Sw25EquipRules.calcArmorMagicPenaltyNote(sheet, eqArmors)
            if (!armorPen.isNullOrBlank()) {
                heroCard.addView(TextView(ctx).apply {
                    text = "⚠ 防具による行使制限・修正: $armorPen"
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FCA5A5"))
                    setPadding(0, dp(ctx, 4), 0, 0)
                })
            }
            if (systems.any { it.systemKey == "pri" } && sheet.faith.isBlank()) {
                heroCard.addView(TextView(ctx).apply {
                    text = "💡 神聖魔法: プロフィールで信仰する神格を設定すると、その神固有の【特殊神聖魔法】も自動追加されます。"
                    textSize = 10.3f
                    setTextColor(Color.parseColor("#FCD34D"))
                    setPadding(0, dp(ctx, 4), 0, 0)
                })
            }
            container.addView(heroCard)
        }

        // 2. 検索バー＆フィルタチップパネル
        val filterCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeBg(ctx, "#111827", "#334155", 14, 1)
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 8)
            }
        }

        val listContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 8)
            }
        }
        lateinit var countBannerTv: TextView
        lateinit var sysChipRow: LinearLayout
        lateinit var roleChipRow: LinearLayout
        lateinit var fairyAttrScroll: HorizontalScrollView
        lateinit var fairyAttrRow: LinearLayout

        fun makeFilterChip(label: String, selected: Boolean, activeBg: String = "#0284C7", onClick: () -> Unit): TextView =
            TextView(ctx).apply {
                text = label
                textSize = 10.8f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (selected) "#FFFFFF" else "#CBD5E1"))
                background = makeBg(ctx, if (selected) activeBg else "#1E293B", if (selected) "#7DD3FC" else "#334155", 999, 1)
                setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(ctx, 5)
                }
                setOnClickListener { onClick() }
            }

        fun rebuildSpellCards() {
            val currentAll = collectUsableSpells(ctx, sheet, includeCantrips = includeCantripsToggle)
            sysChipRow.removeAllViews()
            sysChipRow.addView(makeFilterChip("すべて (${currentAll.size})", selectedSystemFilter == "all") {
                selectedSystemFilter = "all"
                rebuildSpellCards()
            })
            systems.forEach { sys ->
                val cnt = currentAll.count { it.systemKey == sys.systemKey }
                sysChipRow.addView(makeFilterChip("${sys.icon} ${sys.displayTitle} ($cnt)", selectedSystemFilter == sys.systemKey) {
                    selectedSystemFilter = sys.systemKey
                    rebuildSpellCards()
                })
            }
            sysChipRow.addView(
                makeFilterChip(
                    if (includeCantripsToggle) "✨小魔法:ON" else "✨小魔法",
                    includeCantripsToggle,
                    activeBg = "#475569"
                ) {
                    includeCantripsToggle = !includeCantripsToggle
                    if (!includeCantripsToggle && selectedSystemFilter == "cantrip") selectedSystemFilter = "all"
                    rebuildSpellCards()
                }
            )

            // 妖精属性サブチップ
            if (systems.any { it.systemKey == "fai" } && (selectedSystemFilter == "all" || selectedSystemFilter == "fai")) {
                fairyAttrScroll.visibility = View.VISIBLE
                fairyAttrRow.removeAllViews()
                val attrOpts = listOf(
                    "all" to "妖精:全系統",
                    "基本" to "基本",
                    "土" to "🪨土",
                    "水・氷" to "💧水・氷",
                    "炎" to "🔥炎",
                    "風" to "🍃風",
                    "光" to "✨光",
                    "闇" to "🌑闇",
                    "特殊" to "🌀カオス"
                )
                attrOpts.forEach { (k, lbl) ->
                    fairyAttrRow.addView(makeFilterChip(lbl, selectedFairyAttrFilter == k, activeBg = "#059669") {
                        selectedFairyAttrFilter = k
                        rebuildSpellCards()
                    })
                }
            } else {
                fairyAttrScroll.visibility = View.GONE
            }

            roleChipRow.removeAllViews()
            listOf(
                "all" to "全用途",
                "attack" to "💥威力・攻撃",
                "heal" to "💚回復",
                "support" to "🛡補助・付与"
            ).forEach { (rk, rLbl) ->
                roleChipRow.addView(makeFilterChip(rLbl, selectedRoleFilter == rk, activeBg = "#0369A1") {
                    selectedRoleFilter = rk
                    rebuildSpellCards()
                })
            }
            roleChipRow.addView(
                makeFilterChip(
                    if (sortDescendingLevel) "⇅ 高Lv順" else "⇅ Lv1→順",
                    true,
                    activeBg = "#334155"
                ) {
                    sortDescendingLevel = !sortDescendingLevel
                    rebuildSpellCards()
                }
            )

            val q = searchQueryText.trim().lowercase()
            val filtered = currentAll
                .filter { selectedSystemFilter == "all" || it.systemKey == selectedSystemFilter }
                .filter { sp ->
                    if (selectedFairyAttrFilter == "all" || sp.systemKey != "fai") true
                    else when (selectedFairyAttrFilter) {
                        "基本" -> sp.magic.skillCategory == "基本妖精魔法"
                        "特殊" -> sp.magic.skillCategory == "特殊妖精魔法"
                        else -> sp.magic.skillCategory.contains("($selectedFairyAttrFilter)")
                    }
                }
                .filter { selectedRoleFilter == "all" || it.roleType == selectedRoleFilter }
                .filter { sp ->
                    if (q.isEmpty()) true
                    else sp.magic.name.lowercase().contains(q) ||
                        sp.magic.summary.lowercase().contains(q) ||
                        sp.magic.description.lowercase().contains(q) ||
                        sp.magic.target.lowercase().contains(q) ||
                        sp.magic.rangeShape.lowercase().contains(q) ||
                        sp.systemTitle.lowercase().contains(q)
                }
                .let { list ->
                    if (sortDescendingLevel) {
                        list.sortedWith(compareByDescending<UsableSpellItem> { it.magic.level }.thenBy { it.systemKey }.thenBy { it.magic.name })
                    } else {
                        list.sortedWith(compareBy<UsableSpellItem>({ it.systemKey }, { it.magic.level }, { it.magic.name }))
                    }
                }

            countBannerTv.text = "表示中 ${filtered.size} 種 ／ 全使用可能 ${currentAll.size} 種（カードタップで詳細・🎲で行使試振）"
            listContainer.removeAllViews()

            if (filtered.isEmpty()) {
                listContainer.addView(TextView(ctx).apply {
                    text = "条件に一致する魔法がありません。フィルタまたは検索語を変更してください。"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(dp(ctx, 8), dp(ctx, 14), dp(ctx, 8), dp(ctx, 14))
                })
                return
            }

            for (sp in filtered) {
                listContainer.addView(buildSpellCardView(ctx, sheet, sp))
            }
        }

        // 検索バー
        val searchBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeBg(ctx, "#1E293B", "#334155", 10, 1)
            setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4))
        }
        searchBox.addView(TextView(ctx).apply {
            text = "🔍"
            textSize = 12f
            setPadding(0, 0, dp(ctx, 6), 0)
        })
        val etSearch = EditText(ctx).apply {
            setText(searchQueryText)
            hint = "魔法名・効果・対象・射程で検索"
            textSize = 12.5f
            setSingleLine(true)
            background = null
            setTextColor(Color.parseColor("#F8FAFC"))
            setHintTextColor(Color.parseColor("#64748B"))
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnClear = TextView(ctx).apply {
            text = "✕"
            textSize = 11.5f
            visibility = if (searchQueryText.isEmpty()) View.GONE else View.VISIBLE
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(ctx, 8), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
            setOnClickListener { etSearch.setText("") }
        }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchQueryText = s?.toString().orEmpty()
                btnClear.visibility = if (searchQueryText.isEmpty()) View.GONE else View.VISIBLE
                rebuildSpellCards()
            }
        })
        searchBox.addView(etSearch)
        searchBox.addView(btnClear)
        filterCard.addView(searchBox)

        val sysScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 7)
            }
        }
        sysChipRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        sysScroll.addView(sysChipRow)
        filterCard.addView(sysScroll)

        fairyAttrScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 5)
            }
        }
        fairyAttrRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        fairyAttrScroll.addView(fairyAttrRow)
        filterCard.addView(fairyAttrScroll)

        val roleScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 5)
            }
        }
        roleChipRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        roleScroll.addView(roleChipRow)
        filterCard.addView(roleScroll)

        countBannerTv = TextView(ctx).apply {
            textSize = 10.3f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(ctx, 2), dp(ctx, 6), dp(ctx, 2), 0)
        }
        filterCard.addView(countBannerTv)

        container.addView(filterCard)
        container.addView(listContainer)
        rebuildSpellCards()
    }

    private fun buildSpellCardView(ctx: Context, sheet: CharacterSheet, sp: UsableSpellItem): LinearLayout {
        val m = sp.magic
        val cleanTitle = if (m.name.startsWith("【")) m.name else "【${m.name}】"
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeBg(ctx, "#162032", "#334155", 12, 1)
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(ctx, 7)
            }
            setOnClickListener { showSpellDetailBottomSheet(ctx, sheet, sp) }
        }

        // 1段目: [系統 Lv.X] + 【魔法名】 + [MPバッジ]
        val r1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        r1.addView(TextView(ctx).apply {
            text = "${sp.systemIcon} ${sp.systemTitle} Lv.${m.level}"
            textSize = 10f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(sp.accentHex))
            background = makeBg(ctx, "#0F172A", sp.accentHex, 7, 1)
            setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(ctx, 6)
            }
        })
        r1.addView(TextView(ctx).apply {
            text = cleanTitle
            textSize = 13.5f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        val mpLabel = when {
            sp.baseMp <= 0 -> "MP なし"
            sp.effectiveMp < sp.baseMp -> "💧 MP ${sp.baseMp}→${sp.effectiveMp}"
            else -> "💧 MP ${sp.baseMp}"
        }
        r1.addView(TextView(ctx).apply {
            text = mpLabel
            textSize = 10.5f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (sp.effectiveMp < sp.baseMp) "#6EE7B7" else "#BAE6FD"))
            background = makeBg(ctx, if (sp.effectiveMp < sp.baseMp) "#064E3B" else "#0C4A6E", null, 999, 0)
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
        })
        card.addView(r1)

        // 2段目: 対象・射程・時間・抵抗メタ情報
        val metaParts = buildList {
            if (m.target.isNotBlank()) add("対象:${m.target}")
            if (m.rangeShape.isNotBlank()) add("射程:${m.rangeShape}")
            if (m.duration.isNotBlank()) add("時間:${m.duration}")
            if (m.resistance.isNotBlank()) add("抵抗:${m.resistance}")
        }
        if (metaParts.isNotBlankList()) {
            card.addView(TextView(ctx).apply {
                text = metaParts.joinToString("  ｜  ")
                textSize = 10.2f
                maxLines = 2
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 4), 0, 0)
            })
        }

        // 3段目: 威力・魔力バー ＋ 1タップ行使試振ピル
        val powerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 5)
            }
        }
        val kVal = m.k
        if (kVal != null) {
            val critVal = if (sp.roleType == "heal") "Cなし" else "@${m.c ?: 10}"
            val pwrColor = if (sp.roleType == "heal") "#34D399" else "#FCD34D"
            powerRow.addView(TextView(ctx).apply {
                text = if (sp.roleType == "heal") {
                    "💚 回復威力 k$kVal ($critVal) ＋ 魔力 ${sp.magicPower}"
                } else {
                    "💥 威力 k$kVal $critVal ＋ 魔力 ${sp.magicPower}"
                }
                textSize = 11.2f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(pwrColor))
                background = makeBg(ctx, "#0F172A", "#1E293B", 7, 1)
                setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, 6)
                }
            })
        } else {
            powerRow.addView(TextView(ctx).apply {
                text = "✦ 行使基準値: 2d6 ＋ 魔力 ${sp.magicPower}"
                textSize = 10.8f
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#93C5FD"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, 6)
                }
            })
        }

        powerRow.addView(TextView(ctx).apply {
            text = "🎲 行使試振"
            textSize = 10.2f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E0F2FE"))
            background = makeBg(ctx, "#0369A1", "#38BDF8", 999, 1)
            setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
            setOnClickListener { rollSpellCastPreview(ctx, sp) }
        })
        card.addView(powerRow)

        // 4段目: 効果要約
        val sumTxt = m.summary.ifBlank { m.description.lineSequence().firstOrNull().orEmpty() }.trim()
        if (sumTxt.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = sumTxt
                textSize = 11.2f
                maxLines = 2
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(0, dp(ctx, 5), 0, 0)
            })
        }
        return card
    }

    private fun List<String>.isNotBlankList(): Boolean = isNotEmpty()

    private fun rollSpellCastPreview(ctx: Context, sp: UsableSpellItem) {
        val m = sp.magic
        val cd1 = Random.nextInt(1, 7)
        val cd2 = Random.nextInt(1, 7)
        val cSum = cd1 + cd2
        val isFumble = cd1 == 1 && cd2 == 1
        val isAutoCrit = cd1 == 6 && cd2 == 6
        val castTotal = if (isFumble) 0 else cSum + sp.magicPower

        val sb = StringBuilder()
        sb.append("【${m.name.removePrefix("【").removeSuffix("】")}】（消費MP ${sp.effectiveMp}）\n")
        if (isFumble) {
            sb.append("💥 魔法行使判定: 2d6=[1,1] ⇒ 自動失敗（1ゾロ）！")
            Toast.makeText(ctx, sb.toString(), Toast.LENGTH_LONG).show()
            return
        }
        val sixMark = if (isAutoCrit) " 🌟自動成功(6ゾロ)!" else ""
        sb.append("✦ 魔法行使判定: 2d6=[$cd1,$cd2]($cSum) + 魔力${sp.magicPower} ⇒ 達成値【 $castTotal 】$sixMark")

        val kVal = m.k
        if (kVal != null) {
            val ratingTable = Sw25Database.getInstance(ctx).loadRatingTable()
            val row = ratingTable[kVal]
            val critThreshold = if (sp.roleType == "heal" || (m.c ?: 99) >= 13) 99 else (m.c ?: 10).coerceIn(8, 12)
            var totalRatingDmg = 0
            val rollsDesc = mutableListOf<String>()
            var safety = 0
            var fumbledPower = false
            while (safety < 12) {
                safety++
                val pd1 = Random.nextInt(1, 7)
                val pd2 = Random.nextInt(1, 7)
                val pSum = pd1 + pd2
                if (safety == 1 && pSum == 2) {
                    fumbledPower = true
                    rollsDesc.add("[$pd1,$pd2]=1ゾロ")
                    break
                }
                val baseVal = if (row != null && pSum in 3..12) row[pSum - 3] else (kVal / 4 + pSum / 2)
                totalRatingDmg += baseVal
                rollsDesc.add("[$pd1,$pd2]→$baseVal")
                if (pSum < critThreshold) break
            }
            if (fumbledPower) {
                sb.append("\n💥 威力表(k$kVal): 1ゾロ（威力0）")
            } else {
                val finalAmount = totalRatingDmg + sp.magicPower
                val label = if (sp.roleType == "heal") "HP回復量" else "魔法ダメージ"
                val revNote = if (rollsDesc.size >= 2) " 🔥回転(${rollsDesc.size - 1}回)!" else ""
                sb.append("\n⚡ 威力k$kVal: ${rollsDesc.joinToString(" + ")} + 魔力${sp.magicPower} ⇒ $label【 $finalAmount 】$revNote")
            }
        }
        Toast.makeText(ctx, sb.toString(), Toast.LENGTH_LONG).show()
    }

    private fun showSpellDetailBottomSheet(ctx: Context, sheet: CharacterSheet, sp: UsableSpellItem) {
        val m = sp.magic
        val dialog = BottomSheetDialog(ctx)
        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeBg(ctx, "#0F172A", "#334155", 18, 1)
            setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 20))
        }
        scroll.addView(root)

        root.addView(View(ctx).apply {
            background = makeBg(ctx, "#475569", null, 999, 0)
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(ctx, 10)
            }
        })

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            text = "${sp.systemIcon} 【${m.name.removePrefix("【").removeSuffix("】")}】"
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(TextView(ctx).apply {
            text = "閉じる"
            textSize = 11.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            background = makeBg(ctx, "#1E293B", "#475569", 999, 1)
            setPadding(dp(ctx, 11), dp(ctx, 5), dp(ctx, 11), dp(ctx, 5))
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(head)

        val mpInfo = if (sp.effectiveMp < sp.baseMp) "${sp.effectiveMp}（基本${sp.baseMp}から軽減適用）" else "${sp.baseMp}"
        val specCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeBg(ctx, "#1E293B", "#334155", 11, 1)
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 10)
            }
        }
        val specLines = buildList {
            add("系統・習得レベル: ${sp.systemTitle} Lv.${m.level}  ｜  行使魔力: +${sp.magicPower}")
            add("消費MP: $mpInfo" + (if (!sheet.hasNoMp()) "（最大MP ${sheet.maxMp()}）" else ""))
            if (m.target.isNotBlank()) add("対象: ${m.target}")
            if (m.rangeShape.isNotBlank()) add("射程／形状: ${m.rangeShape}")
            if (m.duration.isNotBlank()) add("時間: ${m.duration}")
            if (m.resistance.isNotBlank()) add("抵抗: ${m.resistance}")
            if (m.k != null) {
                val cNote = if (sp.roleType == "heal") "クリティカルなし" else "C値 ${m.c ?: 10}"
                add("威力表: k${m.k}（$cNote）＋ 魔力 ${sp.magicPower}")
            }
        }
        specCard.addView(TextView(ctx).apply {
            text = specLines.joinToString("\n")
            textSize = 11.8f
            setLineSpacing(dp(ctx, 3).toFloat(), 1f)
            setTextColor(Color.parseColor("#E2E8F0"))
        })
        root.addView(specCard)

        val bodyText = listOf(m.summary.trim(), m.description.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n\n")
        if (bodyText.isNotBlank()) {
            root.addView(TextView(ctx).apply {
                text = bodyText
                textSize = 12.5f
                setLineSpacing(dp(ctx, 3).toFloat(), 1f)
                setTextColor(Color.parseColor("#F1F5F9"))
                setPadding(dp(ctx, 2), dp(ctx, 12), dp(ctx, 2), dp(ctx, 12))
            })
        }

        root.addView(TextView(ctx).apply {
            text = "🎲 この魔法の行使・威力ロールを試す（2d6 + 魔力${sp.magicPower}）"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = makeBg(ctx, "#0284C7", "#38BDF8", 10, 1)
            setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
            setOnClickListener { rollSpellCastPreview(ctx, sp) }
        })

        dialog.setContentView(scroll)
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
    }
}
