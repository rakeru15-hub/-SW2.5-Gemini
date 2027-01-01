package com.example.sw25floating.character

import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.PixelArtIconRenderer
import com.example.sw25floating.world.RaxiaWorldRepository
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * 登録済みキャラクター向けの現代的ステータス表示（基本・能力タブ再構築）＆
 * SW2.5 キャラクター成長エンジン（能力値成長［6/12/18ボーナス到達・技能別優先度ナビ］＆技能成長UI）
 */
object CharacterGrowthEngine {

    private const val KV_CHAR_GROWTH_LEDGER = "sw25_char_growth_ledger_v1"

    enum class PriorityTier(val badgeText: String, val bgHex: String, val fgHex: String, val weight: Int) {
        TOP("★★★ 最優先", "#451A03", "#FCD34D", 3),
        HIGH("★★ 優先", "#0C4A6E", "#7DD3FC", 2),
        SUB("★ 有効", "#064E3B", "#6EE7B7", 1),
        NORMAL("補助・汎用", "#1E293B", "#94A3B8", 0)
    }

    data class GrowthLedgerEntry(
        val baselinePreGrowTotal: Int,
        val bonusTickets: Int = 0,
        val rolledD1: Int = 0,
        val rolledD2: Int = 0,
        val pendingRolls: List<Pair<Int, Int>> = emptyList()
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("baseGrow", baselinePreGrowTotal)
            put("bonusTickets", bonusTickets)
            val first = pendingRolls.firstOrNull()
            put("d1", first?.first ?: rolledD1)
            put("d2", first?.second ?: rolledD2)
            val arr = JSONArray()
            for ((a, b) in pendingRolls) {
                arr.put(JSONArray().put(a).put(b))
            }
            put("rolls", arr)
        }

        companion object {
            fun fromJson(o: JSONObject?): GrowthLedgerEntry? {
                if (o == null) return null
                val d1 = o.optInt("d1", 0)
                val d2 = o.optInt("d2", 0)
                val parsedRolls = mutableListOf<Pair<Int, Int>>()
                val arr = o.optJSONArray("rolls")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val pairArr = arr.optJSONArray(i)
                        if (pairArr != null && pairArr.length() >= 2) {
                            val r1 = pairArr.optInt(0, 0)
                            val r2 = pairArr.optInt(1, 0)
                            if (r1 in 1..6 && r2 in 1..6) {
                                parsedRolls.add(r1 to r2)
                            }
                        }
                    }
                }
                if (parsedRolls.isEmpty() && d1 in 1..6 && d2 in 1..6) {
                    parsedRolls.add(d1 to d2)
                }
                return GrowthLedgerEntry(
                    baselinePreGrowTotal = o.optInt("baseGrow", 0),
                    bonusTickets = o.optInt("bonusTickets", 0),
                    rolledD1 = parsedRolls.firstOrNull()?.first ?: 0,
                    rolledD2 = parsedRolls.firstOrNull()?.second ?: 0,
                    pendingRolls = parsedRolls
                )
            }
        }
    }

    data class AbilityGrowthAdvice(
        val index: Int,              // 0:器用, 1:敏捷, 2:筋力, 3:生命, 4:知力, 5:精神
        val dieFace: Int,            // 1..6
        val nameJa: String,          // "器用度" 等
        val shortName: String,       // "器用" 等
        val groupLabel: String,      // "技" | "体" | "心"
        val groupAccentHex: String,
        val rawInitial: Int,         // 技/体/心 + A..F
        val growCount: Int,          // sttGrowA..F
        val equipAndAtMod: Int,      // 指輪・腕輪・@補正等
        val currentEffective: Int,
        val currentBonus: Int,
        val afterPlusOne: Int,
        val afterBonus: Int,
        val nextBreakpointScore: Int, // 次にボーナスが上がる6の倍数 (6, 12, 18, 24, 30...)
        val pointsToNextBonus: Int,   // 1..6 (1なら「今回+1で即ボーナス上昇！」)
        val reachesBonusUpNow: Boolean,
        val reachesNextStepReach: Boolean,
        val reachesWithBraceletPlus2: Boolean,
        val priorityTier: PriorityTier,
        val priorityScore: Int,
        val recommendationScore: Int,
        val skillReasons: List<String>,
        val breakpointHeadline: String,
        val immediateEffectNotes: List<String>
    )

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)


    private fun createSingleDieBadge(ctx: Context, face: Int, marginEndDp: Int): TextView {
        val glyph = when (face) {
            1 -> "⚀ 1"
            2 -> "⚁ 2"
            3 -> "⚂ 3"
            4 -> "⚃ 4"
            5 -> "⚄ 5"
            else -> "⚅ 6"
        }
        return TextView(ctx).apply {
            text = glyph
            textSize = 14f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FEF3C7"))
            background = makeRoundedBg("#78350F", "#F59E0B", 8, 1, ctx)
            setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(ctx, marginEndDp)
            }
        }
    }

    private fun create2d6PairBadge(ctx: Context, d1: Int, d2: Int): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(createSingleDieBadge(ctx, d1, 4))
            addView(createSingleDieBadge(ctx, d2, 4))
        }
    }

    private fun makeRoundedBg(
        fillHex: String,
        strokeHex: String? = null,
        radiusDp: Int = 12,
        strokeDp: Int = 1,
        ctx: Context
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null) {
            setStroke(dp(ctx, strokeDp).coerceAtLeast(1), Color.parseColor(strokeHex))
        }
    }

    // =========================================================================
    // 1. キャラクターごとの成長権利台帳（獲得EXP 1,000点ごとに自動+1回 ＋ 手動/報酬枠）
    // =========================================================================
    private fun loadAllLedgerMap(ctx: Context): MutableMap<String, GrowthLedgerEntry> {
        val raw = Sw25Database.getInstance(ctx).getKv(KV_CHAR_GROWTH_LEDGER, "{}")
        val map = LinkedHashMap<String, GrowthLedgerEntry>()
        try {
            val root = JSONObject(raw)
            for (k in root.keys()) {
                GrowthLedgerEntry.fromJson(root.optJSONObject(k))?.let { map[k] = it }
            }
        } catch (_: Exception) {
        }
        return map
    }

    private fun saveAllLedgerMap(ctx: Context, map: Map<String, GrowthLedgerEntry>) {
        val root = JSONObject()
        for ((k, v) in map) root.put(k, v.toJson())
        Sw25Database.getInstance(ctx).setKv(KV_CHAR_GROWTH_LEDGER, root.toString())
    }

    fun getOrInitLedgerEntry(ctx: Context, sheet: CharacterSheet): GrowthLedgerEntry {
        val map = loadAllLedgerMap(ctx)
        val existing = map[sheet.id]
        if (existing != null) return existing
        // 初期状態：サンプル高Lvキャラなどの初期成長分（earnedExp==0時点のgrowthTotal）をベースラインとして保護
        val earnedMilestones = (sheet.earnedExp + sheet.fumbleExp).coerceAtLeast(0) / 1000
        val initBase = if (earnedMilestones == 0) {
            sheet.growthTotal()
        } else {
            (sheet.growthTotal() - earnedMilestones).coerceAtLeast(0)
        }
        val created = GrowthLedgerEntry(baselinePreGrowTotal = initBase)
        map[sheet.id] = created
        saveAllLedgerMap(ctx, map)
        return created
    }

    fun earnedAbilityGrowthMilestones(sheet: CharacterSheet): Int =
        (sheet.earnedExp + sheet.fumbleExp).coerceAtLeast(0) / 1000

    fun availableAbilityGrowthCount(ctx: Context, sheet: CharacterSheet): Int {
        val entry = getOrInitLedgerEntry(ctx, sheet)
        val totalGranted = earnedAbilityGrowthMilestones(sheet) + entry.bonusTickets
        val consumedSinceInit = (sheet.growthTotal() - entry.baselinePreGrowTotal).coerceAtLeast(0)
        return (totalGranted - consumedSinceInit).coerceAtLeast(0)
    }

    fun nextAutoGrowthExpRemaining(sheet: CharacterSheet): Int {
        val prog = (sheet.earnedExp + sheet.fumbleExp).coerceAtLeast(0) % 1000
        return 1000 - prog
    }

    fun adjustBonusGrowthTickets(ctx: Context, sheet: CharacterSheet, delta: Int) {
        val map = loadAllLedgerMap(ctx)
        val cur = getOrInitLedgerEntry(ctx, sheet)
        val minAllowed = -(earnedAbilityGrowthMilestones(sheet) - (sheet.growthTotal() - cur.baselinePreGrowTotal).coerceAtLeast(0))
        val updated = cur.copy(bonusTickets = (cur.bonusTickets + delta).coerceAtLeast(minAllowed))
        map[sheet.id] = updated
        saveAllLedgerMap(ctx, map)
    }

    private fun savePendingRollQueue(ctx: Context, sheet: CharacterSheet, rolls: List<Pair<Int, Int>>) {
        val map = loadAllLedgerMap(ctx)
        val cur = getOrInitLedgerEntry(ctx, sheet)
        val first = rolls.firstOrNull()
        map[sheet.id] = cur.copy(
            rolledD1 = first?.first ?: 0,
            rolledD2 = first?.second ?: 0,
            pendingRolls = rolls
        )
        saveAllLedgerMap(ctx, map)
    }

    /**
     * 成長可能回数 avail 分の2d6ロールを自動生成・保持する（成長ダイスを毎回手動タップする必要をなくす）
     */
    private fun ensurePendingRollsForAvailableCount(ctx: Context, sheet: CharacterSheet, avail: Int): List<Pair<Int, Int>> {
        if (avail <= 0) {
            val cur = getOrInitLedgerEntry(ctx, sheet)
            if (cur.pendingRolls.isNotEmpty() || cur.rolledD1 != 0 || cur.rolledD2 != 0) {
                savePendingRollQueue(ctx, sheet, emptyList())
            }
            return emptyList()
        }
        val cur = getOrInitLedgerEntry(ctx, sheet)
        val validExisting = cur.pendingRolls.filter { it.first in 1..6 && it.second in 1..6 }
        if (validExisting.size == avail) return validExisting
        val updated = validExisting.take(avail).toMutableList()
        while (updated.size < avail) {
            updated.add(Random.nextInt(1, 7) to Random.nextInt(1, 7))
        }
        savePendingRollQueue(ctx, sheet, updated)
        return updated
    }

    fun canLevelUpAnyLearnedSkill(sheet: CharacterSheet): Boolean {
        val rem = sheet.remainingExp()
        return CharacterSheet.SKILL_DEFS.any { def ->
            val lv = sheet.skillLevel(def.key)
            if (lv in 1..14) {
                val need = Sw25Calc.nextLevelDiffExp(def.expTable, lv) ?: Int.MAX_VALUE
                rem >= need
            } else false
        }
    }

    fun countLevelableLearnedSkills(sheet: CharacterSheet): Int {
        val rem = sheet.remainingExp()
        return CharacterSheet.SKILL_DEFS.count { def ->
            val lv = sheet.skillLevel(def.key)
            if (lv in 1..14) {
                val need = Sw25Calc.nextLevelDiffExp(def.expTable, lv) ?: Int.MAX_VALUE
                rem >= need
            } else false
        }
    }

    // =========================================================================
    // 2. 6/12/18/24...ボーナス境界 ＆ 習得技能に基づく能力値優先度アナライザ
    // =========================================================================
    fun analyzeAbilitiesForSheet(sheet: CharacterSheet): List<AbilityGrowthAdvice> {
        val fig = sheet.skillLevel("lvFig")
        val gra = sheet.skillLevel("lvGra")
        val bat = sheet.skillLevel("lvBat")
        val vitSk = sheet.skillLevel("lvVit")
        val fen = sheet.skillLevel("lvFen")
        val sho = sheet.skillLevel("lvSho")

        val sor = sheet.skillLevel("lvSor")
        val con = sheet.skillLevel("lvCon")
        val pri = sheet.skillLevel("lvPri")
        val mag = sheet.skillLevel("lvMag")
        val fai = sheet.skillLevel("lvFai")
        val dru = sheet.skillLevel("lvDru")
        val dem = sheet.skillLevel("lvDem")
        val aby = sheet.skillLevel("lvAby")
        val bib = sheet.skillLevel("lvBib")
        val wit = sheet.skillLevel("lvWit")

        val sco = sheet.skillLevel("lvSco")
        val ran = sheet.skillLevel("lvRan")
        val sag = sheet.skillLevel("lvSag")
        val enh = sheet.skillLevel("lvEnh")
        val bar = sheet.skillLevel("lvBar")
        val rid = sheet.skillLevel("lvRid")
        val alc = sheet.skillLevel("lvAlc")
        val geo = sheet.skillLevel("lvGeo")
        val war = sheet.skillLevel("lvWar")

        val pureMagicSkills = listOf(
            "ソーサラー" to sor, "コンジャラー" to con, "プリースト" to pri,
            "フェアリーテイマー" to fai, "ドルイド" to dru, "デーモンルーラー" to dem,
            "アビスゲイザー" to aby, "ビブリオマンサー" to bib, "ウィッチ" to wit
        ).filter { it.second > 0 }
        val maxPureMagicLv = pureMagicSkills.maxOfOrNull { it.second } ?: 0
        val hasGunWeapon = sheet.weapons.any { it.category == "ガン" } || (sho > 0 && mag > 0)
        val hasBowOrThrow = sheet.weapons.any { it.category in setOf("ボウ", "クロスボウ", "投擲") } || (sho > 0 && mag == 0)

        data class RawStatMeta(
            val idx: Int,
            val nameJa: String,
            val shortName: String,
            val groupLabel: String,
            val accentHex: String,
            val rawInit: Int,
            val grow: Int,
            val eff: Int
        )

        val metas = listOf(
            RawStatMeta(0, "器用度", "器用", "技", "#38BDF8", sheet.sttBaseTec + sheet.sttBaseA, sheet.sttGrowA, sheet.dex()),
            RawStatMeta(1, "敏捷度", "敏捷", "技", "#38BDF8", sheet.sttBaseTec + sheet.sttBaseB, sheet.sttGrowB, sheet.agi()),
            RawStatMeta(2, "筋力", "筋力", "体", "#F59E0B", sheet.sttBasePhy + sheet.sttBaseC, sheet.sttGrowC, sheet.str()),
            RawStatMeta(3, "生命力", "生命", "体", "#34D399", sheet.sttBasePhy + sheet.sttBaseD, sheet.sttGrowD, sheet.vit()),
            RawStatMeta(4, "知力", "知力", "心", "#A78BFA", sheet.sttBaseSpi + sheet.sttBaseE, sheet.sttGrowE, sheet.intel()),
            RawStatMeta(5, "精神力", "精神", "心", "#F472B6", sheet.sttBaseSpi + sheet.sttBaseF, sheet.sttGrowF, sheet.mnd())
        )

        return metas.map { m ->
            val curB = m.eff / 6
            val after = m.eff + 1
            val afterB = after / 6
            val nextBreak = (curB + 1) * 6
            val ptsToNext = (nextBreak - m.eff).coerceIn(1, 6)
            val reachesNow = afterB > curB
            val reachesReach = !reachesNow && ((after + 1) % 6 == 0)
            val reachesBracelet = !reachesNow && !reachesReach && ((after + 2) % 6 == 0)

            var pScore = 0
            val reasons = mutableListOf<String>()
            val immediateNotes = mutableListOf<String>()

            when (m.idx) {
                0 -> { // 器用度
                    val meleeList = listOf("ファイター" to fig, "グラップラー" to gra, "バトルダンサー" to bat, "フェンサー" to fen, "ヴァイタルスミス" to vitSk).filter { it.second > 0 }
                    if (meleeList.isNotEmpty()) {
                        val top = meleeList.maxBy { it.second }
                        pScore += 55 + top.second * 4
                        reasons.add("${top.first}Lv${top.second}の近接命中力に直結")
                    }
                    if (sho > 0) {
                        pScore += 58 + sho * 4
                        reasons.add("シューターLv${sho}の射撃命中力に直結")
                    }
                    if (sco > 0) {
                        pScore += 32 + sco * 2
                        reasons.add("スカウト技巧（解除・隠密・スリ・罠設置）")
                    }
                    if (ran > 0) {
                        pScore += 22 + ran * 2
                        reasons.add("レンジャー技巧（応急手当・解除）")
                    }
                    if (reachesNow) {
                        immediateNotes.add("🎯 命中力判定 +1 ／ 技巧パッケージ判定 +1")
                    }
                }
                1 -> { // 敏捷度
                    val lightMelee = listOf("フェンサー" to fen, "グラップラー" to gra, "バトルダンサー" to bat).filter { it.second > 0 }
                    if (lightMelee.isNotEmpty()) {
                        val top = lightMelee.maxBy { it.second }
                        pScore += 52 + top.second * 4
                        reasons.add("${top.first}Lv${top.second}の回避力に直結")
                    } else if (fig > 0) {
                        pScore += 24 + fig * 2
                        reasons.add("前衛の移動距離＆回避力")
                    }
                    if (sco > 0) {
                        pScore += 40 + sco * 3
                        reasons.add("スカウトLv${sco}の先制判定・運動判定に直結")
                    }
                    if (war > 0) {
                        pScore += 32 + war * 2
                        reasons.add("ウォーリーダーの先制判定")
                    }
                    if (rid > 0) {
                        pScore += 18
                        reasons.add("ライダー騎乗判定")
                    }
                    immediateNotes.add("👟 通常移動力 ${m.eff}m → ${after}m（全力移動 ${after * 3}m）に即上昇")
                    if (reachesNow) {
                        immediateNotes.add("⚡ 回避力 +1 ／ 先制判定 +1 ／ 運動判定 +1")
                    }
                }
                2 -> { // 筋力
                    val heavyMelee = listOf("ファイター" to fig, "グラップラー" to gra, "バトルダンサー" to bat, "ヴァイタルスミス" to vitSk).filter { it.second > 0 }
                    if (heavyMelee.isNotEmpty()) {
                        val top = heavyMelee.maxBy { it.second }
                        pScore += 56 + top.second * 4
                        reasons.add("${top.first}Lv${top.second}の追加ダメージ＆武具必筋上限に直結")
                    }
                    if (fen > 0) {
                        pScore += 45 + fen * 3
                        reasons.add("フェンサー追加ダメージ＆必筋上限（筋力÷2切上）拡大")
                    }
                    if (sho > 0 && hasBowOrThrow) {
                        pScore += 46 + sho * 3
                        reasons.add("弓・投擲シューターの追加ダメージ＆大弓必筋に直結")
                    }
                    immediateNotes.add("⚔ 装備可能な必要筋力上限 ${m.eff} → $after に即上昇")
                    if (fen > 0) {
                        val curFenCap = (m.eff + 1) / 2
                        val nextFenCap = (after + 1) / 2
                        if (nextFenCap > curFenCap) {
                            immediateNotes.add("🤺 フェンサー装備必筋上限も $curFenCap → $nextFenCap に+1上昇！")
                        }
                    }
                    val newlyEquipable = (sheet.weapons.map { it.name to it.reqStr } + sheet.armors.map { it.name to it.reqStr })
                        .firstOrNull { it.first.isNotBlank() && it.first != "パンチ" && it.second == after }
                    if (newlyEquipable != null) {
                        immediateNotes.add("🔓 「${newlyEquipable.first}」(必筋$after)の必筋条件を達成！")
                    }
                    if (reachesNow) {
                        immediateNotes.add("💥 物理攻撃の追加ダメージ +1")
                    }
                }
                3 -> { // 生命力
                    val frontLv = maxOf(fig, gra, bat, fen, vitSk)
                    if (frontLv > 0) {
                        pScore += 38 + frontLv * 3
                        reasons.add("前衛の最大HP＆生命抵抗力（毒・病気・呪い耐性）")
                    } else {
                        pScore += 20
                        reasons.add("全冒険者の生存力（最大HP＆生命抵抗力）")
                    }
                    if (enh > 0) {
                        pScore += 14
                        reasons.add("エンハンサー前線維持")
                    }
                    immediateNotes.add("❤️ 最大HP ${sheet.maxHp()} → ${sheet.maxHp() + 1} (+1) が即上昇")
                    if (reachesNow) {
                        immediateNotes.add("🛡 生命抵抗力 ${sheet.vitResist()} → ${sheet.vitResist() + 1} (+1) も同時上昇！")
                    }
                }
                4 -> { // 知力
                    if (pureMagicSkills.isNotEmpty()) {
                        val topNames = pureMagicSkills.sortedByDescending { it.second }.take(2).joinToString("・") { "${it.first}Lv${it.second}" }
                        pScore += 62 + maxPureMagicLv * 5
                        reasons.add("${topNames}の魔力（行使判定＆魔法威力/回復量）に直結")
                    }
                    if (mag > 0) {
                        pScore += (if (hasGunWeapon) 58 else 52) + mag * 4
                        reasons.add(if (hasGunWeapon) "マギテックLv${mag}の魔力（銃弾ダメージ＆魔動機術）に直結" else "マギテックLv${mag}の魔力に直結")
                    }
                    if (sag > 0) {
                        pScore += 42 + sag * 3
                        reasons.add("セージLv${sag}の魔物知識（弱点看破）・見識・文献判定")
                    }
                    if (alc > 0) {
                        pScore += 42 + alc * 3
                        reasons.add("アルケミストLv${alc}の賦術判定に直結")
                    }
                    if (ran > 0) {
                        pScore += 32 + ran * 2
                        reasons.add("レンジャー薬草・ポーション回復量（知力B加算）＆危険感知")
                    }
                    if (sco > 0) {
                        pScore += 24 + sco * 2
                        reasons.add("スカウト探索・危機感知・罠感知")
                    }
                    if (war > 0 && sheet.allFeatNamesCombined().contains("軍師の知略")) {
                        pScore += 36
                        reasons.add("《軍師の知略》先制判定に直結")
                    }
                    if (reachesNow) {
                        immediateNotes.add("✦ 全習得魔法の魔力 +1 ／ 魔物知識・見識・探索・薬草回復 +1")
                    }
                }
                5 -> { // 精神力
                    if (bar > 0) {
                        pScore += 58 + bar * 4
                        reasons.add("バードLv${bar}の呪歌・終律（演奏判定）に直結")
                    }
                    val totalCasterLv = maxOf(maxPureMagicLv, mag)
                    if (totalCasterLv > 0) {
                        pScore += 44 + totalCasterLv * 3
                        reasons.add("魔法使い系の最大MP確保＆精神抵抗力に直結")
                    } else {
                        pScore += 18
                        reasons.add("魔法ダメージ軽減の精神抵抗力＆魔晶石以外の継戦MP")
                    }
                    if (geo > 0) {
                        pScore += 20
                        reasons.add("ジオマンサー精神抵抗・補助")
                    }
                    if (!sheet.hasNoMp()) {
                        immediateNotes.add("💧 最大MP ${sheet.maxMp()} → ${sheet.maxMp() + 1} (+1) が即上昇")
                    }
                    if (reachesNow) {
                        immediateNotes.add("🛡 精神抵抗力 ${sheet.mndResist()} → ${sheet.mndResist() + 1} (+1)" + (if (bar > 0) " ／ 演奏判定 +1" else ""))
                    }
                }
            }

            if (reasons.isEmpty()) {
                reasons.add("基礎能力と判定底上げ")
            }

            val tier = when {
                pScore >= 52 -> PriorityTier.TOP
                pScore >= 34 -> PriorityTier.HIGH
                pScore >= 22 -> PriorityTier.SUB
                else -> PriorityTier.NORMAL
            }

            val breakHeadline = when {
                reachesNow ->
                    "🔥 今+1で【${after}】到達！ ${m.shortName}ボーナス +$curB → +$afterB にUP！"
                reachesReach ->
                    "⚡ 次のボーナス+${curB + 1}（能力値$nextBreak）へリーチ！（あと2 ／ 指輪+1併用なら即到達）"
                reachesBracelet ->
                    "💍 +1で【$after】（次のB+${curB + 1}［$nextBreak］まであと3 ／ 腕輪+2装備で到達圏）"
                else ->
                    "次のボーナス+${curB + 1}（能力値$nextBreak）まで あと${ptsToNext}（現在 ${m.eff} → $after）"
            }

            val recScore = pScore +
                (if (reachesNow) 68 else 0) +
                (if (reachesReach) 22 else 0) +
                (if (reachesBracelet) 8 else 0)

            AbilityGrowthAdvice(
                index = m.idx,
                dieFace = m.idx + 1,
                nameJa = m.nameJa,
                shortName = m.shortName,
                groupLabel = m.groupLabel,
                groupAccentHex = m.accentHex,
                rawInitial = m.rawInit,
                growCount = m.grow,
                equipAndAtMod = m.eff - (m.rawInit + m.grow),
                currentEffective = m.eff,
                currentBonus = curB,
                afterPlusOne = after,
                afterBonus = afterB,
                nextBreakpointScore = nextBreak,
                pointsToNextBonus = ptsToNext,
                reachesBonusUpNow = reachesNow,
                reachesNextStepReach = reachesReach,
                reachesWithBraceletPlus2 = reachesBracelet,
                priorityTier = tier,
                priorityScore = pScore,
                recommendationScore = recScore,
                skillReasons = reasons,
                breakpointHeadline = breakHeadline,
                immediateEffectNotes = immediateNotes
            )
        }
    }

    // =========================================================================
    // 3. 登録済みキャラクター向け・現代的「基本・能力」ステータスビュー描画
    // =========================================================================
    fun renderRegisteredBasicView(
        ctx: Context,
        container: LinearLayout,
        sheet: CharacterSheet,
        raceSummaryText: String,
        opbSummaryText: String,
        showRacialFormToggle: Boolean,
        racialFormLabel: String,
        onToggleRacialForm: () -> Unit,
        onRestoreSwordGrace: () -> Unit,
        onPickAvatar: () -> Unit,
        onEditProfileBasics: (newName: String, newAka: String, newAkaRuby: String, newAge: String, newGender: String, newFaith: String, newSin: Int) -> Unit,
        onApplyUpdatedSheet: (CharacterSheet) -> Unit,
        onOpenGainExp: () -> Unit,
        onJumpToFeatsTab: () -> Unit,
        onOpenManualCreationEditor: () -> Unit,
        onJumpToSkillsTab: (() -> Unit)? = null,
        onJumpToEquipTab: (() -> Unit)? = null,
        onJumpToMagicTab: (() -> Unit)? = null
    ) {
        container.removeAllViews()

        val advices = analyzeAbilitiesForSheet(sheet)
        val availGrow = availableAbilityGrowthCount(ctx, sheet)
        val levelableCount = countLevelableLearnedSkills(sheet)
        val advLv = sheet.adventurerLevel()
        val remExp = sheet.remainingExp()
        val (eva, def) = sheet.primaryDefensePair()

        // ---------------------------------------------------------------------
        // Card 1: ヒーロープロフィールカード（アバター・名前変更・種族＆生まれピル・種族特徴）
        // ---------------------------------------------------------------------
        val heroCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#111827", "#334155", 14, 1, ctx)
            setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12))
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = PixelArtIconRenderer.createAvatarImageView(
            context = ctx,
            spriteId = PixelArtIconRenderer.resolveForCharacterSheet(sheet),
            sizeDp = 62,
            bgHex = "#1E293B",
            borderHex = "#38BDF8"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 62), dp(ctx, 62)).apply {
                marginEnd = dp(ctx, 12)
            }
            setOnClickListener { onPickAvatar() }
        }
        topRow.addView(avatar)

        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        if (sheet.aka.isNotBlank()) {
            titleCol.addView(TextView(ctx).apply {
                text = "“${sheet.aka}”"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FCD34D"))
            })
        }

        val nameRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nameRow.addView(TextView(ctx).apply {
            text = sheet.characterName.ifBlank { "（名称未設定）" }
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        nameRow.addView(TextView(ctx).apply {
            text = "✏️ 名前変更"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E0F2FE"))
            background = makeRoundedBg("#0369A1", "#38BDF8", 999, 1, ctx)
            setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
            setOnClickListener {
                showEditRegisteredProfileDialog(ctx, sheet, onEditProfileBasics)
            }
        })
        titleCol.addView(nameRow)

        // 登録済み固定プロフィールバッジ群（冒険者Lv・種族・最高技能・年齢性別 ※生まれ表示は省略）
        val metaLine = buildList {
            add("冒険者 Lv.$advLv")
            add(sheet.race.ifBlank { "人間" })
            val topSkill = sheet.highestSkillLabel(includeLevel = true)
            if (topSkill.isNotBlank()) add(topSkill)
            val ag = listOf(sheet.age.takeIf { it.isNotBlank() }?.let { if (it.endsWith("歳")) it else "${it}歳" }, sheet.gender.takeIf { it.isNotBlank() }).filterNotNull().joinToString("・")
            if (ag.isNotBlank()) add(ag)
        }.joinToString("  ｜  ")

        titleCol.addView(TextView(ctx).apply {
            text = metaLine
            textSize = 11.5f
            setTextColor(Color.parseColor("#93C5FD"))
            setPadding(0, dp(ctx, 4), 0, 0)
        })

        val subMetaParts = mutableListOf<String>()
        if (sheet.faith.isNotBlank()) subMetaParts.add("🙏 信仰:${sheet.faith}")
        subMetaParts.add("🎖 名誉:${sheet.remainingHonorPoints()}/${sheet.honor}点")
        if (sheet.sin > 0) subMetaParts.add("☠ 穢れ:${sheet.sin}")
        if (sheet.adventurerRank.isNotBlank()) subMetaParts.add("階級:${sheet.adventurerRank}")
        titleCol.addView(TextView(ctx).apply {
            text = subMetaParts.joinToString("  ｜  ")
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 2), 0, 0)
        })

        topRow.addView(titleCol)
        heroCard.addView(topRow)

        // 種族変身トグル／剣の恩寵回復などの実行時トグルがある場合のみコンパクト行を表示
        if (showRacialFormToggle || sheet.swordGraceEnabled) {
            val runtimeToggleRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 8)
                }
            }
            if (showRacialFormToggle) {
                runtimeToggleRow.addView(TextView(ctx).apply {
                    text = racialFormLabel
                    textSize = 11f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FDE68A"))
                    background = makeRoundedBg("#1E293B", "#F59E0B", 8, 1, ctx)
                    setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (sheet.swordGraceEnabled) marginEnd = dp(ctx, 6)
                    }
                    setOnClickListener { onToggleRacialForm() }
                })
            }
            if (sheet.swordGraceEnabled) {
                val graceLabel = if (sheet.swordGraceAvailable) "✨ 剣の恩寵: 使用可(+4/+2)" else "✨ 剣の恩寵を回復する"
                runtimeToggleRow.addView(TextView(ctx).apply {
                    text = graceLabel
                    textSize = 11f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (sheet.swordGraceAvailable) "#6EE7B7" else "#FDE68A"))
                    background = makeRoundedBg("#064E3B", "#10B981", 8, 1, ctx)
                    setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        if (!sheet.swordGraceAvailable) onRestoreSwordGrace()
                    }
                })
            }
            heroCard.addView(runtimeToggleRow)
        }

        // 種族特徴のみをシンプルに表示（パーソナリティ・OPB経歴文言は省略）
        val cleanRaceTrait = sheet.raceAbility.ifBlank {
            raceSummaryText.lines().firstOrNull { it.contains("特徴") }?.substringAfter("特徴:")?.trim().orEmpty()
        }
        val racialEnhancementLines = raceSummaryText.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    (line.startsWith("Lv6") || line.startsWith("Lv11") || line.startsWith("弱点:"))
            }
            .joinToString("\n")

        if (cleanRaceTrait.isNotBlank() || racialEnhancementLines.isNotBlank()) {
            val traitSummaryBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = makeRoundedBg("#0F172A", "#1E293B", 10, 1, ctx)
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 9)
                }
            }
            if (cleanRaceTrait.isNotBlank()) {
                traitSummaryBox.addView(TextView(ctx).apply {
                    text = "🧬 種族特徴: $cleanRaceTrait"
                    textSize = 11.2f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E2E8F0"))
                })
            }
            if (racialEnhancementLines.isNotBlank()) {
                traitSummaryBox.addView(TextView(ctx).apply {
                    text = racialEnhancementLines
                    textSize = 10.3f
                    setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(0, dp(ctx, 3), 0, 0)
                })
            }
            heroCard.addView(traitSummaryBox)
        }
        container.addView(heroCard)

        // ---------------------------------------------------------------------
        // Card 2: 戦闘・冒険コアステータス ダッシュボード（HP / MP / 抵抗 / 防護・回避・先制・移動）
        // ---------------------------------------------------------------------
        val vitalsCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#111827", "#334155", 14, 1, ctx)
            setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 8)
            }
        }

        fun makeVitalTile(title: String, bigVal: String, subFormula: String, accentHex: String, marginEndDp: Int): LinearLayout {
            return LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = makeRoundedBg("#1E293B", "#334155", 10, 1, ctx)
                setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, marginEndDp)
                }
                addView(TextView(ctx).apply {
                    text = title
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#94A3B8"))
                })
                addView(TextView(ctx).apply {
                    text = bigVal
                    textSize = 18.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(accentHex))
                    setPadding(0, dp(ctx, 1), 0, dp(ctx, 1))
                })
                addView(TextView(ctx).apply {
                    text = subFormula
                    textSize = 9.5f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    maxLines = 1
                })
            }
        }

        val vitalRow1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        vitalRow1.addView(
            makeVitalTile(
                "❤️ 最大ＨＰ",
                "${sheet.maxHp()}",
                "Lv${advLv}×3 + 生命${sheet.vit()}" + (if (sheet.maxHp() - (advLv * 3 + sheet.vit()) != 0) " + 補正${sheet.maxHp() - (advLv * 3 + sheet.vit())}" else ""),
                "#34D399",
                6
            )
        )
        vitalRow1.addView(
            makeVitalTile(
                if (onJumpToMagicTab != null) "💧 最大ＭＰ（魔法一覧▸）" else "💧 最大ＭＰ",
                if (sheet.hasNoMp()) "なし" else "${sheet.maxMp()}",
                if (sheet.hasNoMp()) "マナ不干渉" else "魔Lv計${sheet.magicLvSum()}×3 + 精神${sheet.mnd()}" + (if (sheet.maxMp() - (sheet.magicLvSum() * 3 + sheet.mnd()) != 0) " + 補正${sheet.maxMp() - (sheet.magicLvSum() * 3 + sheet.mnd())}" else ""),
                "#38BDF8",
                0
            ).apply {
                if (onJumpToMagicTab != null) {
                    setOnClickListener { onJumpToMagicTab() }
                }
            }
        )
        vitalsCard.addView(vitalRow1)

        val vitalRow2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 6)
            }
        }
        vitalRow2.addView(
            makeVitalTile(
                "🛡 生命抵抗 ／ 精神抵抗",
                "${sheet.vitResist()}  ／  ${sheet.mndResist()}",
                "生抵(Lv+生命B${sheet.vitB()})・精抵(Lv+精神B${sheet.mndB()})",
                "#FCD34D",
                6
            )
        )
        vitalRow2.addView(
            makeVitalTile(
                "⚔ 回避・防護 ／ 移動・先制",
                "回$eva・防$def ／ ${sheet.moveSpeed()}m",
                "先制+${sheet.initiative()} ｜ 魔物知識+${sheet.monsterKnowledge()} ｜ 全力${sheet.dashMove()}m",
                "#E2E8F0",
                0
            )
        )
        vitalsCard.addView(vitalRow2)

        val at = sheet.globalAtMods()
        if (!at.isEmpty() || sheet.dedicatedAccessoryHpBonus() > 0 || sheet.dedicatedAccessoryMpBonus() > 0 ||
            sheet.brandVitBonus() > 0 || sheet.brandMndBonus() > 0
        ) {
            val parts = mutableListOf<String>()
            if (sheet.dedicatedAccessoryHpBonus() > 0) parts.add("専用装飾HP+2")
            if (sheet.dedicatedAccessoryMpBonus() > 0) parts.add("専用装飾MP+2")
            if (sheet.brandVitBonus() > 0) parts.add("スマルティエ生命+${sheet.brandVitBonus()}")
            if (sheet.brandMndBonus() > 0) parts.add("ラル＝ヴェイネ精神+${sheet.brandMndBonus()}")
            if (!at.isEmpty()) parts.add(at.toSummaryText())
            vitalsCard.addView(TextView(ctx).apply {
                text = "✦ 装備・常時補正適用中: ${parts.joinToString(" ｜ ")}"
                textSize = 10.5f
                setTextColor(Color.parseColor("#6EE7B7"))
                setPadding(dp(ctx, 4), dp(ctx, 6), dp(ctx, 4), 0)
            })
        }
        container.addView(vitalsCard)

        // ---------------------------------------------------------------------
        // Card 2.5: ⚔ 戦闘力（威力・追加D）・習得技能・特技・技芸 総覧カード
        // ---------------------------------------------------------------------
        container.addView(
            buildHolisticCapabilitiesOverviewCard(
                ctx = ctx,
                sheet = sheet,
                eva = eva,
                def = def,
                onJumpToSkillsTab = onJumpToSkillsTab,
                onJumpToFeatsTab = onJumpToFeatsTab,
                onJumpToEquipTab = onJumpToEquipTab,
                onJumpToMagicTab = onJumpToMagicTab
            )
        )

        // ---------------------------------------------------------------------
        // Card 3: 🌟 キャラクター成長センター（能力値成長 ＆ 技能Lvアップ）
        // ---------------------------------------------------------------------
        val hasAnyGrowthNow = availGrow > 0 || levelableCount > 0
        val growthCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(
                if (hasAnyGrowthNow) "#172554" else "#111827",
                if (availGrow > 0) "#F59E0B" else if (levelableCount > 0) "#10B981" else "#334155",
                14,
                if (hasAnyGrowthNow) 2 else 1,
                ctx
            )
            setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 8)
            }
        }

        val gHeaderRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        gHeaderRow.addView(TextView(ctx).apply {
            text = "🌟 キャラクターの成長・レベルアップ"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        gHeaderRow.addView(TextView(ctx).apply {
            text = "＋EXP獲得"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = makeRoundedBg("#1E293B", "#38BDF8", 999, 1, ctx)
            setPadding(dp(ctx, 9), dp(ctx, 3), dp(ctx, 9), dp(ctx, 3))
            setOnClickListener { onOpenGainExp() }
        })
        growthCard.addView(gHeaderRow)

        val reachStatNames = advices.filter { it.reachesBonusUpNow }.map { "${it.shortName}(${it.currentEffective}→${it.afterPlusOne}:B+${it.afterBonus})" }
        val reachHint = if (reachStatNames.isNotEmpty()) {
            "\n🔥 ボーナス上昇リーチ中: ${reachStatNames.joinToString("・")}"
        } else ""
        growthCard.addView(TextView(ctx).apply {
            text = "・能力値成長: 残り ${availGrow} 回（累計 +${sheet.growthTotal()} ／ 次の自動枠まで獲得EXPあと${fmtNum(nextAutoGrowthExpRemaining(sheet))}点）\n" +
                "・残経験点: ${fmtNum(remExp)} 点（総獲得 ${fmtNum(sheet.exp)} 点 ｜ LvUP可能な習得技能: ${levelableCount}種）$reachHint"
            textSize = 11f
            setLineSpacing(dp(ctx, 2).toFloat(), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(ctx, 5), 0, dp(ctx, 8))
        })

        val gBtnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        gBtnRow.addView(TextView(ctx).apply {
            text = if (availGrow > 0) "🎲 能力値を成長 (${availGrow}回)" else "🎲 能力値の成長・診断"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = makeRoundedBg(if (availGrow > 0) "#D97706" else "#334155", if (availGrow > 0) "#F59E0B" else "#475569", 10, 1, ctx)
            setPadding(dp(ctx, 8), dp(ctx, 10), dp(ctx, 8), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 6) }
            setOnClickListener {
                showAbilityGrowthBottomSheet(ctx, sheet, onApplyUpdatedSheet, onOpenGainExp)
            }
        })
        gBtnRow.addView(TextView(ctx).apply {
            text = if (levelableCount > 0) "⬆️ 技能Lvアップ (${levelableCount}種可)" else "⬆️ 技能の成長・習得"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = makeRoundedBg(if (levelableCount > 0) "#059669" else "#0284C7", if (levelableCount > 0) "#34D399" else "#38BDF8", 10, 1, ctx)
            setPadding(dp(ctx, 8), dp(ctx, 10), dp(ctx, 8), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                showSkillGrowthBottomSheet(ctx, sheet, onApplyUpdatedSheet, onOpenGainExp, onJumpToFeatsTab)
            }
        })
        growthCard.addView(gBtnRow)
        container.addView(growthCard)

        // ---------------------------------------------------------------------
        // Card 4: 視認性の高い現代的 6能力値ステータスグリッド（2列×3段・ボーナス境界＆優先度バッジ付き）
        // ---------------------------------------------------------------------
        val statsPanel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#111827", "#334155", 14, 1, ctx)
            setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 8)
            }
        }

        val statsHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statsHeader.addView(TextView(ctx).apply {
            text = "📊 能力値・ボーナス（6の倍数でボーナス+1上昇）"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        statsHeader.addView(TextView(ctx).apply {
            text = "技${sheet.sttBaseTec} / 体${sheet.sttBasePhy} / 心${sheet.sttBaseSpi}"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
        })
        statsPanel.addView(statsHeader)

        for (rowIdx in 0 until 3) {
            val leftAdv = advices[rowIdx * 2]
            val rightAdv = advices[rowIdx * 2 + 1]
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 7)
                }
            }
            row.addView(buildModernAbilityTile(ctx, leftAdv, marginEndDp = 5) {
                showAbilityGrowthBottomSheet(ctx, sheet, onApplyUpdatedSheet, onOpenGainExp)
            })
            row.addView(buildModernAbilityTile(ctx, rightAdv, marginEndDp = 0) {
                showAbilityGrowthBottomSheet(ctx, sheet, onApplyUpdatedSheet, onOpenGainExp)
            })
            statsPanel.addView(row)
        }
        container.addView(statsPanel)

        // ---------------------------------------------------------------------
        // 控えめなGM用初期データ手動補正リンク（普段は誤編集しないよう格納）
        // ---------------------------------------------------------------------
        container.addView(TextView(ctx).apply {
            text = "🔧 初期作成データ（種族・基礎能力値）の手動補正フォームを開く"
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#64748B"))
            setPadding(dp(ctx, 8), dp(ctx, 10), dp(ctx, 8), dp(ctx, 6))
            setOnClickListener {
                AlertDialog.Builder(ctx)
                    .setTitle("初期作成データの手動補正")
                    .setMessage("登録済みキャラクターの種族や初期能力値は通常変更しません。コンバートやルール裁定のために初期作成フォームを一時的に開きますか？")
                    .setPositiveButton("作成フォームを開く") { _, _ -> onOpenManualCreationEditor() }
                    .setNegativeButton("キャンセル", null)
                    .show()
            }
        })
    }

    private fun buildModernAbilityTile(
        ctx: Context,
        adv: AbilityGrowthAdvice,
        marginEndDp: Int,
        onTap: () -> Unit
    ): LinearLayout {
        val borderHex = when {
            adv.reachesBonusUpNow -> "#F59E0B"
            adv.priorityTier == PriorityTier.TOP -> "#38BDF8"
            else -> "#334155"
        }
        val tile = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#1E293B", borderHex, 11, if (adv.reachesBonusUpNow) 2 else 1, ctx)
            setPadding(dp(ctx, 9), dp(ctx, 8), dp(ctx, 9), dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(ctx, marginEndDp)
            }
            setOnClickListener { onTap() }
        }

        // 1段目: [技/体/心] 能力名 ＋ 技能優先度バッジ
        val top = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(TextView(ctx).apply {
            text = "${adv.groupLabel}｜${adv.nameJa}"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(adv.groupAccentHex))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (adv.priorityTier != PriorityTier.NORMAL) {
            top.addView(TextView(ctx).apply {
                text = when (adv.priorityTier) {
                    PriorityTier.TOP -> "★最優先"
                    PriorityTier.HIGH -> "★優先"
                    else -> "有効"
                }
                textSize = 9f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(adv.priorityTier.fgHex))
                background = makeRoundedBg(adv.priorityTier.bgHex, null, 999, 0, ctx)
                setPadding(dp(ctx, 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
            })
        }
        tile.addView(top)

        // 2段目: 大文字の現在能力値 ＆ ボーナスバッジ (B +X)
        val mid = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(ctx, 4), 0, dp(ctx, 4))
        }
        mid.addView(TextView(ctx).apply {
            text = "${adv.currentEffective}"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        if (adv.equipAndAtMod != 0) {
            val sign = if (adv.equipAndAtMod > 0) "+" else ""
            mid.addView(TextView(ctx).apply {
                text = " (${sign}${adv.equipAndAtMod})"
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#6EE7B7"))
            })
        }
        mid.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        mid.addView(TextView(ctx).apply {
            text = "B +${adv.currentBonus}"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E0F2FE"))
            background = makeRoundedBg("#0369A1", "#38BDF8", 8, 1, ctx)
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
        })
        tile.addView(mid)

        // 3段目: 次の6の倍数（6/12/18/24...）までの6セグメント進捗バー
        val filledSegments = (adv.currentEffective % 6) // 0..5 (5ならあと1でボーナス上昇！)
        val segRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 5)).apply {
                bottomMargin = dp(ctx, 4)
            }
        }
        for (sIdx in 0 until 6) {
            val active = sIdx < filledSegments
            val isFinalNext = sIdx == 5 && adv.reachesBonusUpNow
            val segColor = when {
                isFinalNext -> "#F59E0B"
                active && adv.reachesBonusUpNow -> "#FBBF24"
                active -> adv.groupAccentHex
                else -> "#0F172A"
            }
            segRow.addView(View(ctx).apply {
                background = makeRoundedBg(segColor, null, 3, 0, ctx)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (sIdx < 5) marginEnd = dp(ctx, 2)
                }
            })
        }
        tile.addView(segRow)

        // 4段目: 内訳 ＆ 次のボーナス到達案内
        val breakText = if (adv.reachesBonusUpNow) {
            "🔥 あと+1(${adv.nextBreakpointScore})で B+${adv.afterBonus} に上昇！"
        } else {
            "次B+${adv.currentBonus + 1}(${adv.nextBreakpointScore})まであと${adv.pointsToNextBonus}｜素${adv.rawInitial}+成${adv.growCount}"
        }
        tile.addView(TextView(ctx).apply {
            text = breakText
            textSize = 9.8f
            setTypeface(null, if (adv.reachesBonusUpNow) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(Color.parseColor(if (adv.reachesBonusUpNow) "#FCD34D" else "#94A3B8"))
            maxLines = 1
        })

        return tile
    }

    // =========================================================================
    // 4. 登録済みキャラの名前・二つ名・信仰等の軽量プロフィール変更ダイアログ
    // =========================================================================
    private fun showEditRegisteredProfileDialog(
        ctx: Context,
        sheet: CharacterSheet,
        onSave: (newName: String, newAka: String, newAkaRuby: String, newAge: String, newGender: String, newFaith: String, newSin: Int) -> Unit
    ) {
        val db = Sw25Database.getInstance(ctx)
        val godNames = db.loadGodNames()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 18), dp(ctx, 8))
        }

        fun addLabeledField(label: String, initial: String, numeric: Boolean = false): EditText {
            root.addView(TextView(ctx).apply {
                text = label
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 6), 0, dp(ctx, 2))
            })
            return EditText(ctx).apply {
                setText(initial)
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
                setSingleLine(true)
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_input_box)
                setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
            }.also { root.addView(it) }
        }

        val etN = addLabeledField("キャラクター名（いつでも変更可能）", sheet.characterName)
        val etAka = addLabeledField("二つ名・称号（任意）", sheet.aka)
        val etRuby = addLabeledField("二つ名フリガナ（任意）", sheet.akaRuby)

        root.addView(TextView(ctx).apply {
            text = "信仰（任意・神格名）"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 2))
        })
        val etFaith = AutoCompleteTextView(ctx).apply {
            setText(sheet.faith, false)
            threshold = 1
            setSingleLine(true)
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_input_box)
            setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
            setAdapter(ArrayAdapter(ctx, android.R.layout.simple_dropdown_item_1line, godNames))
        }
        root.addView(etFaith)

        val rowSub = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 6)
            }
        }
        fun makeThirdBox(lbl: String, init: String, num: Boolean, endMargin: Int): EditText {
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(ctx, endMargin)
                }
            }
            col.addView(TextView(ctx).apply {
                text = lbl
                textSize = 10.5f
                setTextColor(Color.parseColor("#94A3B8"))
            })
            val et = EditText(ctx).apply {
                setText(init)
                inputType = if (num) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
                setSingleLine(true)
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_input_box)
                setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5))
            }
            col.addView(et)
            rowSub.addView(col)
            return et
        }
        val etAge = makeThirdBox("年齢", sheet.age, false, 4)
        val etGen = makeThirdBox("性別", sheet.gender, false, 4)
        val etSin = makeThirdBox("穢れ(0〜5)", sheet.sin.toString(), true, 0)
        root.addView(rowSub)

        AlertDialog.Builder(ctx)
            .setTitle("✏️ キャラクター名・プロフィールの変更")
            .setView(ScrollView(ctx).apply { addView(root) })
            .setPositiveButton("反映して保存") { _, _ ->
                val cleanName = etN.text.toString().trim().ifEmpty { sheet.characterName }
                val sinVal = (etSin.text.toString().trim().toIntOrNull() ?: sheet.sin).coerceIn(0, 5)
                onSave(
                    cleanName,
                    etAka.text.toString().trim(),
                    etRuby.text.toString().trim(),
                    etAge.text.toString().trim(),
                    etGen.text.toString().trim(),
                    etFaith.text.toString().trim(),
                    sinVal
                )
            }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    // =========================================================================
    // 5. 🎲 能力値の成長ボトムシート（公式2d6ロール選択 ＆ 任意6能力選択 ＋ 6/12/18境界・技能優先ナビ）
    // =========================================================================
    fun showAbilityGrowthBottomSheet(
        ctx: Context,
        initialSheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit,
        onOpenGainExp: (() -> Unit)? = null
    ) {
        val dialog = BottomSheetDialog(ctx)
        var workingSheet = initialSheet
        var freePickMode = false
        val rollChoiceSides = mutableMapOf<Int, Int>() // roundIdx -> 0(d1) or 1(d2)
        val freeAllocCounts = IntArray(6) { 0 }

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#0F172A"))
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 20))
        }
        scroll.addView(root)

        fun rebuildContent() {
            root.removeAllViews()
            val advices = analyzeAbilitiesForSheet(workingSheet)
            val ledger = getOrInitLedgerEntry(ctx, workingSheet)
            val avail = availableAbilityGrowthCount(ctx, workingSheet)

            // ハンドルバー
            root.addView(View(ctx).apply {
                background = makeRoundedBg("#475569", null, 999, 0, ctx)
                layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(ctx, 10)
                }
            })

            val headRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headRow.addView(TextView(ctx).apply {
                text = "🎲 能力値の成長 — ${workingSheet.characterName}"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            headRow.addView(TextView(ctx).apply {
                text = "閉じる"
                textSize = 11.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                background = makeRoundedBg("#1E293B", "#475569", 999, 1, ctx)
                setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
                setOnClickListener { dialog.dismiss() }
            })
            root.addView(headRow)

            // 成長チケット残数＆手動追加バー
            val ticketBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = makeRoundedBg("#1E293B", if (avail > 0) "#F59E0B" else "#334155", 12, 1, ctx)
                setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 8)
                }
            }
            val tTop = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            tTop.addView(TextView(ctx).apply {
                text = if (avail > 0) "🌟 成長可能回数: 残り ${avail} 回（累計成長 +${workingSheet.growthTotal()}）"
                else "現在の成長可能回数: 0 回（累計成長 +${workingSheet.growthTotal()}）"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (avail > 0) "#FCD34D" else "#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            tTop.addView(TextView(ctx).apply {
                text = "＋成長1回追加"
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FEF3C7"))
                background = makeRoundedBg("#78350F", "#F59E0B", 999, 1, ctx)
                setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
                setOnClickListener {
                    adjustBonusGrowthTickets(ctx, workingSheet, 1)
                    Toast.makeText(ctx, "セッション報酬・手動成長枠を +1 回追加しました", Toast.LENGTH_SHORT).show()
                    rebuildContent()
                }
            })
            ticketBox.addView(tTop)
            ticketBox.addView(TextView(ctx).apply {
                text = "※獲得経験点 1,000点ごとに自動で成長1回が追加されます（次の自動枠まであと ${fmtNum(nextAutoGrowthExpRemaining(workingSheet))} EXP）。卓セッション等の成長配布は「＋成長1回追加」から追加できます。"
                textSize = 10f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, dp(ctx, 4), 0, 0)
            })
            root.addView(ticketBox)

            // モード切替タブ（🎲 公式2d6成長ロール ｜ 🎯 6能力から任意選択）
            val modeBar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 10)
                }
            }
            fun buildModeTab(label: String, selected: Boolean, endMargin: Int, onClick: () -> Unit): TextView {
                return TextView(ctx).apply {
                    text = label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(if (selected) "#FFFFFF" else "#94A3B8"))
                    background = makeRoundedBg(if (selected) "#0284C7" else "#1E293B", if (selected) "#38BDF8" else "#334155", 10, 1, ctx)
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = dp(ctx, endMargin)
                    }
                    setOnClickListener { onClick() }
                }
            }
            modeBar.addView(buildModeTab("🎲 公式2d6成長ロール", !freePickMode, 6) {
                freePickMode = false
                rebuildContent()
            })
            modeBar.addView(buildModeTab("🎯 6能力から選んで成長", freePickMode, 0) {
                freePickMode = true
                rebuildContent()
            })
            root.addView(modeBar)

            fun incrementSheetStat(base: CharacterSheet, statIdx: Int, delta: Int = 1): CharacterSheet = when (statIdx) {
                0 -> base.copy(sttGrowA = base.sttGrowA + delta)
                1 -> base.copy(sttGrowB = base.sttGrowB + delta)
                2 -> base.copy(sttGrowC = base.sttGrowC + delta)
                3 -> base.copy(sttGrowD = base.sttGrowD + delta)
                4 -> base.copy(sttGrowE = base.sttGrowE + delta)
                else -> base.copy(sttGrowF = base.sttGrowF + delta)
            }

            fun commitGrowthBatch(
                chosenStatIndices: List<Int>,
                rollNotesPerStep: List<String>,
                remainingPendingRollsAfter: List<Pair<Int, Int>>
            ) {
                if (chosenStatIndices.isEmpty()) return
                val beforeAdvices = analyzeAbilitiesForSheet(workingSheet)
                var nextSheet = workingSheet
                val stepLogs = mutableListOf<String>()

                chosenStatIndices.forEachIndexed { i, stIdx ->
                    val stepAdvices = analyzeAbilitiesForSheet(nextSheet)
                    val adv = stepAdvices[stIdx]
                    nextSheet = incrementSheetStat(nextSheet, stIdx, 1)
                    val bMsg = if (adv.reachesBonusUpNow) "（🔥${adv.shortName}B +${adv.currentBonus}→+${adv.afterBonus}！）" else ""
                    val note = rollNotesPerStep.getOrNull(i) ?: "成長"
                    stepLogs.add("[${CharacterRepository.nowTimestamp()}] 能力値成長($note): ${adv.nameJa} ${adv.currentEffective}→${adv.afterPlusOne}$bMsg")
                }

                val afterAdvices = analyzeAbilitiesForSheet(nextSheet)
                val summaryDiffs = (0 until 6).mapNotNull { idx ->
                    val b = beforeAdvices[idx]
                    val a = afterAdvices[idx]
                    val diff = a.currentEffective - b.currentEffective
                    if (diff <= 0) null
                    else {
                        val bUp = if (a.currentBonus > b.currentBonus) " [🔥B+${b.currentBonus}→+${a.currentBonus}]" else ""
                        "${b.nameJa}+${diff}(${b.currentEffective}→${a.currentEffective})$bUp"
                    }
                }
                val summaryStr = summaryDiffs.joinToString(" ／ ")

                val withHist = nextSheet.copy(
                    sessionHistoryText = (stepLogs.asReversed() + listOf(nextSheet.sessionHistoryText.trim()))
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                )
                CharacterRepository.upsert(ctx, withHist)
                PresetRepository.onCharacterSaved(ctx, withHist)
                savePendingRollQueue(ctx, withHist, remainingPendingRollsAfter)
                RaxiaWorldRepository.appendTravelLog(
                    ctx,
                    "【能力成長×${chosenStatIndices.size}】${withHist.characterName}: $summaryStr"
                )
                rollChoiceSides.clear()
                for (i in 0 until 6) freeAllocCounts[i] = 0
                workingSheet = withHist
                onSheetUpdated(withHist)
                Toast.makeText(ctx, "✨ 成長完了（${chosenStatIndices.size}回）: $summaryStr", Toast.LENGTH_LONG).show()
                rebuildContent()
            }

            val pendingRolls = ensurePendingRollsForAvailableCount(ctx, workingSheet, avail)

            if (!freePickMode) {
                // ---------------- 公式2d6成長ロールモード（自動ロール済・連続一括確定対応） ----------------
                val rollPanel = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg("#111827", "#334155", 12, 1, ctx)
                    setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 12))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(ctx, 10)
                    }
                }
                rollPanel.addView(TextView(ctx).apply {
                    text = "出目対応: [1]器用度 ／ [2]敏捷度 ／ [3]筋力 ／ [4]生命力 ／ [5]知力 ／ [6]精神力"
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                })

                if (avail <= 0 || pendingRolls.isEmpty()) {
                    rollPanel.addView(TextView(ctx).apply {
                        text = "🔒 現在、成長可能回数は 0 回です\n（経験点1,000点獲得ごと、または右上「＋成長1回追加」で実行できます）"
                        gravity = Gravity.CENTER
                        textSize = 11.5f
                        setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#CBD5E1"))
                        background = makeRoundedBg("#1E293B", "#475569", 10, 1, ctx)
                        setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(ctx, 8)
                        }
                    })
                } else if (avail == 1) {
                    val (d1, d2) = pendingRolls.first()
                    val adv1 = advices[d1 - 1]
                    val adv2 = advices[d2 - 1]
                    val diceRow = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dp(ctx, 8), 0, dp(ctx, 6))
                    }
                    diceRow.addView(create2d6PairBadge(ctx, d1, d2))
                    diceRow.addView(TextView(ctx).apply {
                        text = if (d1 == d2) {
                            "  ゾロ目！【${adv1.nameJa}】が確定候補です"
                        } else {
                            "  【${adv1.nameJa}】 または 【${adv2.nameJa}】 をタップして即成長！"
                        }
                        textSize = 12f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FDE68A"))
                    })
                    rollPanel.addView(diceRow)

                    val pickedCandidates = if (d1 == d2) listOf(adv1) else listOf(adv1, adv2)
                    val bestIdx = pickedCandidates.maxByOrNull { it.recommendationScore }?.index ?: adv1.index
                    for (cand in pickedCandidates) {
                        val isRecommended = pickedCandidates.size >= 2 && cand.index == bestIdx &&
                            (pickedCandidates[0].recommendationScore != pickedCandidates[1].recommendationScore)
                        rollPanel.addView(
                            buildDetailedGrowthCandidateCard(
                                ctx = ctx,
                                adv = cand,
                                isTopPick = isRecommended,
                                canApply = true,
                                buttonLabel = "✨ ${cand.nameJa} を +1 成長させる（${cand.currentEffective} → ${cand.afterPlusOne}）"
                            ) {
                                commitGrowthBatch(
                                    chosenStatIndices = listOf(cand.index),
                                    rollNotesPerStep = listOf("2d6=[$d1,$d2]"),
                                    remainingPendingRollsAfter = emptyList()
                                )
                            }
                        )
                    }
                } else {
                    // ======== 複数回（avail >= 2）溜まっている場合：全回数自動ロール＆連続一括消費UI ========
                    data class SimRound(
                        val roundIdx: Int,
                        val d1: Int,
                        val d2: Int,
                        val advLeft: AbilityGrowthAdvice,
                        val advRight: AbilityGrowthAdvice,
                        val recommendedSide: Int,
                        val selectedSide: Int,
                        val chosenAdv: AbilityGrowthAdvice
                    )

                    var simSheet = workingSheet
                    val simRounds = mutableListOf<SimRound>()
                    for ((rIdx, pair) in pendingRolls.withIndex()) {
                        val (d1, d2) = pair
                        val stepAdvices = analyzeAbilitiesForSheet(simSheet)
                        val a1 = stepAdvices[d1 - 1]
                        val a2 = stepAdvices[d2 - 1]
                        val recSide = if (d1 == d2 || a1.recommendationScore >= a2.recommendationScore) 0 else 1
                        val selSide = if (d1 == d2) 0 else (rollChoiceSides[rIdx] ?: recSide).coerceIn(0, 1)
                        rollChoiceSides[rIdx] = selSide
                        val pickedAdv = if (selSide == 0) a1 else a2
                        simRounds.add(SimRound(rIdx, d1, d2, a1, a2, recSide, selSide, pickedAdv))
                        simSheet = incrementSheetStat(simSheet, pickedAdv.index, 1)
                    }

                    val afterSimAdvices = analyzeAbilitiesForSheet(simSheet)
                    val totalPreviewParts = (0 until 6).mapNotNull { idx ->
                        val gain = afterSimAdvices[idx].currentEffective - advices[idx].currentEffective
                        if (gain <= 0) null
                        else {
                            val bUp = if (afterSimAdvices[idx].currentBonus > advices[idx].currentBonus) {
                                "🔥B+${afterSimAdvices[idx].currentBonus}"
                            } else ""
                            "${advices[idx].shortName}+${gain}$bUp"
                        }
                    }
                    val totalPreviewText = totalPreviewParts.joinToString("・")

                    rollPanel.addView(TextView(ctx).apply {
                        text = "🔥 残り ${avail} 回分の成長ダイスをすべて自動ロール済みです！\n各回の伸ばす能力を確認（タップで切替可）して、全回数を一気に成長できます。"
                        textSize = 11.2f
                        setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FDE68A"))
                        setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
                    })

                    // 上部一括確定CTA（スクロールせず即全消費も可能）
                    rollPanel.addView(TextView(ctx).apply {
                        text = "✨ 選択中の全 ${avail} 回分をまとめて成長確定！（$totalPreviewText）"
                        gravity = Gravity.CENTER
                        textSize = 12.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        background = makeRoundedBg("#D97706", "#FBBF24", 10, 1, ctx)
                        setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            bottomMargin = dp(ctx, 8)
                        }
                        setOnClickListener {
                            commitGrowthBatch(
                                chosenStatIndices = simRounds.map { it.chosenAdv.index },
                                rollNotesPerStep = simRounds.map { "連続#${it.roundIdx + 1}:2d6=[${it.d1},${it.d2}]" },
                                remainingPendingRollsAfter = emptyList()
                            )
                        }
                    })

                    // 各ロールラウンドの2択カード
                    for (sr in simRounds) {
                        val rCard = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            background = makeRoundedBg("#162032", "#334155", 10, 1, ctx)
                            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                bottomMargin = dp(ctx, 7)
                            }
                        }
                        val rHead = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        rHead.addView(TextView(ctx).apply {
                            text = "第${sr.roundIdx + 1}回"
                            textSize = 11f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor("#BAE6FD"))
                            background = makeRoundedBg("#0369A1", null, 6, 0, ctx)
                            setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2))
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                marginEnd = dp(ctx, 7)
                            }
                        })
                        rHead.addView(create2d6PairBadge(ctx, sr.d1, sr.d2))
                        rHead.addView(TextView(ctx).apply {
                            text = if (sr.d1 == sr.d2) " ゾロ目（${sr.advLeft.nameJa} 確定）" else " タップで選択切替"
                            textSize = 10.5f
                            setTextColor(Color.parseColor("#94A3B8"))
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        rCard.addView(rHead)

                        val optRow = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = dp(ctx, 6)
                            }
                        }

                        fun buildRoundChoiceOption(side: Int, adv: AbilityGrowthAdvice, isSelected: Boolean, isRec: Boolean, endMarginDp: Int): LinearLayout {
                            val stroke = when {
                                isSelected && adv.reachesBonusUpNow -> "#F59E0B"
                                isSelected -> "#34D399"
                                else -> "#334155"
                            }
                            val fill = when {
                                isSelected && adv.reachesBonusUpNow -> "#3B1D0A"
                                isSelected -> "#064E3B"
                                else -> "#0F172A"
                            }
                            return LinearLayout(ctx).apply {
                                orientation = LinearLayout.VERTICAL
                                background = makeRoundedBg(fill, stroke, 9, if (isSelected) 2 else 1, ctx)
                                setPadding(dp(ctx, 9), dp(ctx, 7), dp(ctx, 9), dp(ctx, 7))
                                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    marginEnd = dp(ctx, endMarginDp)
                                }
                                setOnClickListener {
                                    if (sr.d1 != sr.d2 && rollChoiceSides[sr.roundIdx] != side) {
                                        rollChoiceSides[sr.roundIdx] = side
                                        rebuildContent()
                                    }
                                }
                                val checkPrefix = if (isSelected) "✓ " else ""
                                val recSuffix = if (isRec && sr.d1 != sr.d2) " 👑" else ""
                                addView(TextView(ctx).apply {
                                    text = "$checkPrefix[出目${adv.dieFace}] ${adv.nameJa}$recSuffix"
                                    textSize = 11.8f
                                    isSingleLine = true
                                    setTypeface(null, Typeface.BOLD)
                                    setTextColor(Color.parseColor(if (isSelected) "#FFFFFF" else "#CBD5E1"))
                                })
                                val bTag = if (adv.reachesBonusUpNow) " 🔥B+${adv.afterBonus}UP!" else " (B+${adv.afterBonus})"
                                addView(TextView(ctx).apply {
                                    text = "${adv.currentEffective} → ${adv.afterPlusOne}$bTag"
                                    textSize = 11f
                                    isSingleLine = true
                                    setTypeface(null, if (adv.reachesBonusUpNow) Typeface.BOLD else Typeface.NORMAL)
                                    setTextColor(Color.parseColor(if (adv.reachesBonusUpNow) "#FCD34D" else "#93C5FD"))
                                    setPadding(0, dp(ctx, 2), 0, 0)
                                })
                            }
                        }

                        if (sr.d1 == sr.d2) {
                            optRow.addView(buildRoundChoiceOption(0, sr.advLeft, isSelected = true, isRec = true, endMarginDp = 0))
                        } else {
                            val bothDiffScore = sr.advLeft.recommendationScore != sr.advRight.recommendationScore
                            optRow.addView(buildRoundChoiceOption(0, sr.advLeft, sr.selectedSide == 0, bothDiffScore && sr.recommendedSide == 0, 6))
                            optRow.addView(buildRoundChoiceOption(1, sr.advRight, sr.selectedSide == 1, bothDiffScore && sr.recommendedSide == 1, 0))
                        }
                        rCard.addView(optRow)
                        rollPanel.addView(rCard)
                    }

                    // 下部アクション行（全N回まとめて確定 ＋ 1回ずつ順に進める補助ボタン）
                    rollPanel.addView(TextView(ctx).apply {
                        text = "✨ 全 ${avail} 回分の成長をまとめて確定する！（$totalPreviewText）"
                        gravity = Gravity.CENTER
                        textSize = 12.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        background = makeRoundedBg("#059669", "#34D399", 10, 1, ctx)
                        setPadding(dp(ctx, 12), dp(ctx, 11), dp(ctx, 12), dp(ctx, 11))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(ctx, 2)
                        }
                        setOnClickListener {
                            commitGrowthBatch(
                                chosenStatIndices = simRounds.map { it.chosenAdv.index },
                                rollNotesPerStep = simRounds.map { "連続#${it.roundIdx + 1}:2d6=[${it.d1},${it.d2}]" },
                                remainingPendingRollsAfter = emptyList()
                            )
                        }
                    })

                    val firstRound = simRounds.first()
                    rollPanel.addView(TextView(ctx).apply {
                        text = "▶ 第1回（${firstRound.chosenAdv.nameJa} +1）だけ先に確定して残り ${avail - 1} 回を続ける"
                        gravity = Gravity.CENTER
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#BAE6FD"))
                        background = makeRoundedBg("#1E293B", "#38BDF8", 9, 1, ctx)
                        setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(ctx, 6)
                        }
                        setOnClickListener {
                            val shiftedChoices = mutableMapOf<Int, Int>()
                            for (i in 1 until simRounds.size) {
                                rollChoiceSides[i]?.let { shiftedChoices[i - 1] = it }
                            }
                            commitGrowthBatch(
                                chosenStatIndices = listOf(firstRound.chosenAdv.index),
                                rollNotesPerStep = listOf("2d6=[${firstRound.d1},${firstRound.d2}]"),
                                remainingPendingRollsAfter = pendingRolls.drop(1)
                            )
                            rollChoiceSides.putAll(shiftedChoices)
                            rebuildContent()
                        }
                    })
                }
                root.addView(rollPanel)

                root.addView(TextView(ctx).apply {
                    text = "📋 全6能力の成長優先度・ボーナス到達一覧（確認用）"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(0, dp(ctx, 12), 0, dp(ctx, 4))
                })
                advices.sortedByDescending { it.recommendationScore }.forEach { adv ->
                    root.addView(
                        buildDetailedGrowthCandidateCard(
                            ctx = ctx,
                            adv = adv,
                            isTopPick = false,
                            canApply = false,
                            buttonLabel = null,
                            onSelect = null
                        )
                    )
                }
            } else {
                // ---------------- 6能力から任意選択モード（複数回の一括割振＆1タップ連続成長対応） ----------------
                while (freeAllocCounts.sum() > avail) {
                    val idx = freeAllocCounts.indexOfLast { it > 0 }
                    if (idx >= 0) freeAllocCounts[idx]-- else break
                }

                if (avail >= 2) {
                    val batchBox = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        background = makeRoundedBg("#111827", "#38BDF8", 12, 1, ctx)
                        setPadding(dp(ctx, 11), dp(ctx, 10), dp(ctx, 11), dp(ctx, 10))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(ctx, 9)
                        }
                    }
                    val allocatedSum = freeAllocCounts.sum()
                    val unallocated = (avail - allocatedSum).coerceAtLeast(0)

                    val bHead = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    bHead.addView(TextView(ctx).apply {
                        text = "🎯 まとめて配分（割振済 $allocatedSum / 残り $unallocated 回）"
                        textSize = 12f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#F8FAFC"))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    bHead.addView(TextView(ctx).apply {
                        text = "👑 おすすめ自動配分"
                        textSize = 10.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FEF3C7"))
                        background = makeRoundedBg("#78350F", "#F59E0B", 999, 1, ctx)
                        setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
                        setOnClickListener {
                            for (i in 0 until 6) freeAllocCounts[i] = 0
                            var sim = workingSheet
                            repeat(avail) {
                                val best = analyzeAbilitiesForSheet(sim).maxByOrNull { it.recommendationScore } ?: return@repeat
                                freeAllocCounts[best.index]++
                                sim = incrementSheetStat(sim, best.index, 1)
                            }
                            rebuildContent()
                        }
                    })
                    batchBox.addView(bHead)

                    for (idx in 0 until 6) {
                        val baseAdv = advices[idx]
                        val addCnt = freeAllocCounts[idx]
                        val afterVal = baseAdv.currentEffective + addCnt
                        val afterB = afterVal / 6
                        val bonusUp = afterB > baseAdv.currentBonus

                        val sRow = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dp(ctx, 5), 0, 0)
                        }
                        sRow.addView(TextView(ctx).apply {
                            val bTxt = if (bonusUp) " 🔥B+${baseAdv.currentBonus}→+$afterB!" else " (B+$afterB)"
                            text = "${baseAdv.nameJa}: ${baseAdv.currentEffective}" + (if (addCnt > 0) " → $afterVal (+$addCnt)$bTxt" else bTxt)
                            textSize = 11.5f
                            setTypeface(null, if (addCnt > 0) Typeface.BOLD else Typeface.NORMAL)
                            setTextColor(Color.parseColor(if (bonusUp) "#FCD34D" else if (addCnt > 0) "#6EE7B7" else "#E2E8F0"))
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        sRow.addView(TextView(ctx).apply {
                            text = "－"
                            textSize = 12f
                            gravity = Gravity.CENTER
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor(if (addCnt > 0) "#F8FAFC" else "#475569"))
                            background = makeRoundedBg("#1E293B", "#334155", 7, 1, ctx)
                            layoutParams = LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 28))
                            setOnClickListener {
                                if (freeAllocCounts[idx] > 0) {
                                    freeAllocCounts[idx]--
                                    rebuildContent()
                                }
                            }
                        })
                        sRow.addView(TextView(ctx).apply {
                            text = "+$addCnt"
                            textSize = 11.5f
                            gravity = Gravity.CENTER
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor(if (addCnt > 0) "#FCD34D" else "#94A3B8"))
                            layoutParams = LinearLayout.LayoutParams(dp(ctx, 38), ViewGroup.LayoutParams.WRAP_CONTENT)
                        })
                        sRow.addView(TextView(ctx).apply {
                            text = "＋"
                            textSize = 12f
                            gravity = Gravity.CENTER
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor(if (unallocated > 0) "#FFFFFF" else "#475569"))
                            background = makeRoundedBg(if (unallocated > 0) "#0284C7" else "#1E293B", "#38BDF8", 7, 1, ctx)
                            layoutParams = LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 28))
                            setOnClickListener {
                                if (freeAllocCounts.sum() < avail) {
                                    freeAllocCounts[idx]++
                                    rebuildContent()
                                }
                            }
                        })
                        batchBox.addView(sRow)
                    }

                    if (allocatedSum > 0) {
                        batchBox.addView(TextView(ctx).apply {
                            text = "✨ 配分した ${allocatedSum} 回分の成長をまとめて確定する！"
                            gravity = Gravity.CENTER
                            textSize = 12.2f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.WHITE)
                            background = makeRoundedBg("#059669", "#34D399", 9, 1, ctx)
                            setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10))
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = dp(ctx, 9)
                            }
                            setOnClickListener {
                                val expanded = mutableListOf<Int>()
                                for (i in 0 until 6) repeat(freeAllocCounts[i]) { expanded.add(i) }
                                commitGrowthBatch(
                                    chosenStatIndices = expanded,
                                    rollNotesPerStep = List(expanded.size) { "任意一括選択" },
                                    remainingPendingRollsAfter = pendingRolls.drop(expanded.size)
                                )
                            }
                        })
                    }
                    root.addView(batchBox)
                }

                val bestOverallIdx = advices.maxByOrNull { it.recommendationScore }?.index ?: 0
                root.addView(TextView(ctx).apply {
                    text = "💡 6/12/18/24等のボーナス上昇ラインや、習得技能の優先度が高い順に並べています。"
                    textSize = 11f
                    setTextColor(Color.parseColor("#93C5FD"))
                    setPadding(0, dp(ctx, 8), 0, dp(ctx, 2))
                })
                advices.sortedByDescending { it.recommendationScore }.forEach { adv ->
                    root.addView(
                        buildDetailedGrowthCandidateCard(
                            ctx = ctx,
                            adv = adv,
                            isTopPick = adv.index == bestOverallIdx,
                            canApply = avail > 0,
                            buttonLabel = if (avail > 0) "✨ ${adv.nameJa} を +1 成長させる（${adv.currentEffective} → ${adv.afterPlusOne}）" else "🔒 成長可能回数が0回です"
                        ) {
                            if (avail > 0) {
                                commitGrowthBatch(
                                    chosenStatIndices = listOf(adv.index),
                                    rollNotesPerStep = listOf("任意選択"),
                                    remainingPendingRollsAfter = pendingRolls.drop(1)
                                )
                            }
                        }
                    )
                }
            }

            if (onOpenGainExp != null) {
                root.addView(TextView(ctx).apply {
                    text = "💰 経験点を獲得して成長枠・技能Lvを増やす場合はこちら →［＋経験点を獲得］"
                    textSize = 11f
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#7DD3FC"))
                    setPadding(0, dp(ctx, 12), 0, dp(ctx, 4))
                    setOnClickListener {
                        dialog.dismiss()
                        onOpenGainExp.invoke()
                    }
                })
            }
        }

        rebuildContent()
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            val sheetView = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sheetView != null) {
                val beh = BottomSheetBehavior.from(sheetView)
                beh.state = BottomSheetBehavior.STATE_EXPANDED
                beh.skipCollapsed = true
            }
        }
        dialog.show()
    }

    private fun buildDetailedGrowthCandidateCard(
        ctx: Context,
        adv: AbilityGrowthAdvice,
        isTopPick: Boolean,
        canApply: Boolean,
        buttonLabel: String?,
        onSelect: (() -> Unit)?
    ): LinearLayout {
        val strokeHex = when {
            adv.reachesBonusUpNow -> "#F59E0B"
            isTopPick -> "#10B981"
            adv.priorityTier == PriorityTier.TOP -> "#38BDF8"
            else -> "#334155"
        }
        val bgHex = when {
            adv.reachesBonusUpNow -> "#1C1917"
            isTopPick -> "#0F2922"
            else -> "#1E293B"
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg(bgHex, strokeHex, 12, if (adv.reachesBonusUpNow || isTopPick) 2 else 1, ctx)
            setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(ctx, 7)
            }
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(ctx).apply {
            text = "[出目${adv.dieFace}] ${adv.nameJa}  ${adv.currentEffective} → ${adv.afterPlusOne}  （B +${adv.currentBonus} → +${adv.afterBonus}）"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (isTopPick) {
            topRow.addView(TextView(ctx).apply {
                text = "👑 おすすめ"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#ECFDF5"))
                background = makeRoundedBg("#059669", null, 999, 0, ctx)
                setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(ctx, 4)
                }
            })
        }
        topRow.addView(TextView(ctx).apply {
            text = adv.priorityTier.badgeText
            textSize = 9.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(adv.priorityTier.fgHex))
            background = makeRoundedBg(adv.priorityTier.bgHex, null, 999, 0, ctx)
            setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2))
        })
        card.addView(topRow)

        // ボーナス境界（6, 12, 18, 24...）ヘッドライン
        card.addView(TextView(ctx).apply {
            text = adv.breakpointHeadline
            textSize = 11.5f
            setTypeface(null, if (adv.reachesBonusUpNow || adv.reachesNextStepReach) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(
                Color.parseColor(
                    when {
                        adv.reachesBonusUpNow -> "#FCD34D"
                        adv.reachesNextStepReach -> "#7DD3FC"
                        else -> "#CBD5E1"
                    }
                )
            )
            setPadding(0, dp(ctx, 4), 0, 0)
        })

        // 技能的優先理由
        card.addView(TextView(ctx).apply {
            text = "📌 技能適性: ${adv.skillReasons.joinToString(" ／ ")}"
            textSize = 10.8f
            setTextColor(Color.parseColor("#93C5FD"))
            setPadding(0, dp(ctx, 3), 0, 0)
        })

        // 即効メリット一覧
        if (adv.immediateEffectNotes.isNotEmpty()) {
            card.addView(TextView(ctx).apply {
                text = adv.immediateEffectNotes.joinToString("\n")
                textSize = 10.5f
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#6EE7B7"))
                setPadding(0, dp(ctx, 3), 0, 0)
            })
        }

        if (buttonLabel != null && onSelect != null) {
            val fillHex = when {
                !canApply -> "#1E293B"
                adv.reachesBonusUpNow -> "#D97706"
                isTopPick -> "#059669"
                else -> "#0284C7"
            }
            val borderHex = when {
                !canApply -> "#475569"
                adv.reachesBonusUpNow -> "#FBBF24"
                isTopPick -> "#34D399"
                else -> "#38BDF8"
            }
            card.addView(TextView(ctx).apply {
                text = buttonLabel
                isEnabled = canApply
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (canApply) "#FFFFFF" else "#94A3B8"))
                background = makeRoundedBg(fillHex, borderHex, 9, 1, ctx)
                setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 7)
                }
                if (canApply) {
                    setOnClickListener { onSelect() }
                }
            })
        }
        return card
    }

    // =========================================================================
    // 6. ⬆️ 技能成長（経験点による冒険者技能Lvアップ＆特技/技芸解禁案内）ボトムシート
    // =========================================================================
    fun showSkillGrowthBottomSheet(
        ctx: Context,
        initialSheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit,
        onOpenGainExp: (() -> Unit)? = null,
        onJumpToFeatsTab: (() -> Unit)? = null
    ) {
        val db = Sw25Database.getInstance(ctx)
        val races = db.loadRaces()
        val dialog = BottomSheetDialog(ctx)
        var workingSheet = initialSheet
        var showNewSkillsExpanded = false
        var unlockedFeatOrArtNotice: String? = null

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#0F172A"))
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 20))
        }
        scroll.addView(root)

        fun resolveUnselectableSkills(s: CharacterSheet): Set<String> {
            val variant = ArcaneRelicRaceCatalog.findVariant(s.race, s.raceAbility)
            if (variant != null) return variant.unselectableSkillNames().toSet()
            val mr = races.firstOrNull { it.name == s.race || s.race.contains(it.name) } ?: return emptySet()
            return try {
                val arr = org.json.JSONArray(mr.unselectableSkillsJson)
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { v -> v.isNotBlank() } }.toSet()
            } catch (_: Exception) {
                emptySet()
            }
        }

        fun describeSkillLevelUpEffect(s: CharacterSheet, def: SkillDef, curLv: Int, nextLv: Int): String {
            val curAdv = s.adventurerLevel()
            val nextAdv = maxOf(curAdv, nextLv)
            val notes = mutableListOf<String>()
            if (nextAdv > curAdv) {
                notes.add("🎉 冒険者Lv.$curAdv→Lv.$nextAdv（HP+3・生命/精神抵抗+1）")
                if (nextAdv in CharacterSheet.FEAT_SLOT_LEVELS) {
                    notes.add("⚡ 新規《戦闘特技》習得枠（Lv.$nextAdv）解禁！")
                }
            }
            if (def.key in CharacterSheet.MAGIC_SKILL_KEYS) {
                val mpGain = if (s.hasNoMp()) 0 else 3
                notes.add("✦ 魔力+1" + (if (mpGain > 0) "・最大MP+$mpGain" else ""))
            }
            when (def.key) {
                "lvFig" -> {
                    notes.add("⚔ 命中+1・追加D+1")
                    if (nextLv == 7) notes.add("🎉 自動特技《タフネス》(HP+15)習得！")
                    if (nextLv == 13) notes.add("🎉 自動特技《バトルマスター》習得！")
                }
                "lvGra" -> {
                    notes.add("⚔ 命中+1・追加D+1・回避+1")
                    if (nextLv == 1) notes.add("🎉 自動特技《追加攻撃》習得！")
                    if (nextLv == 7) notes.add("🎉 自動特技《カウンター》習得！")
                }
                "lvBat" -> {
                    notes.add("⚔ 命中+1・追加D+1・回避+1")
                    if (nextLv == 1) notes.add("⚡ バトルダンサー専用《追加宣言特技》枠解禁！")
                    if (nextLv == 7) notes.add("🎉 自動特技《舞い流し》習得！")
                }
                "lvFen" -> notes.add("🤺 命中+1・追加D+1・回避+1")
                "lvSho" -> notes.add("🏹 射撃命中+1・追加D+1")
                "lvSco" -> {
                    notes.add("🗡 先制/技巧/運動/観察+1")
                    if (nextLv == 5) notes.add("🎉 《トレジャーハント》習得！")
                    if (nextLv == 7) notes.add("🎉 《ファストアクション》習得！")
                    if (nextLv == 9) notes.add("🎉 《影走り》習得！")
                }
                "lvRan" -> {
                    notes.add("🌿 薬草回復/技巧/運動/観察+1")
                    if (nextLv == 5) notes.add("🎉 《サバイバビリティ》習得！")
                    if (nextLv == 7) notes.add("🎉 《不屈》習得！")
                    if (nextLv == 9) notes.add("🎉 《ポーションマスター》習得！")
                }
                "lvSag" -> {
                    notes.add("📚 魔物知識/知識判定+1・習得言語枠追加")
                    if (nextLv == 5) notes.add("🎉 《鋭い目》習得！")
                    if (nextLv == 7) notes.add("🎉 《弱点看破》習得！")
                    if (nextLv == 9) notes.add("🎉 《マナセーブ》習得！")
                }
                "lvEnh" -> notes.add("🔥 新規【練技】習得枠 +1 解禁！")
                "lvBar" -> notes.add("🎵 演奏+1・新規【呪歌／終律】習得枠 +1 解禁！")
                "lvRid" -> notes.add("🐎 騎獣Lv上限UP・新規【騎芸】習得枠 +1 解禁！")
                "lvAlc" -> notes.add("🧪 賦術+1・新規【賦術】習得枠 +1 解禁！")
                "lvGeo" -> notes.add("🧭 新規【相域】習得枠 +1 解禁！")
                "lvWar" -> notes.add("🚩 新規【鼓咆／陣率】習得枠 +1 解禁！")
            }
            return notes.joinToString(" ／ ")
        }

        fun rebuildSkillContent() {
            root.removeAllViews()
            val remExp = workingSheet.remainingExp()
            val advLv = workingSheet.adventurerLevel()
            val unselectable = resolveUnselectableSkills(workingSheet)

            root.addView(View(ctx).apply {
                background = makeRoundedBg("#475569", null, 999, 0, ctx)
                layoutParams = LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(ctx, 10)
                }
            })

            val headRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headRow.addView(TextView(ctx).apply {
                text = "⬆️ 技能の成長 — ${workingSheet.characterName}"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (onOpenGainExp != null) {
                headRow.addView(TextView(ctx).apply {
                    text = "＋EXP獲得"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#BAE6FD"))
                    background = makeRoundedBg("#1E293B", "#38BDF8", 999, 1, ctx)
                    setPadding(dp(ctx, 9), dp(ctx, 4), dp(ctx, 9), dp(ctx, 4))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(ctx, 6)
                    }
                    setOnClickListener {
                        dialog.dismiss()
                        onOpenGainExp.invoke()
                    }
                })
            }
            headRow.addView(TextView(ctx).apply {
                text = "閉じる"
                textSize = 11.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                background = makeRoundedBg("#1E293B", "#475569", 999, 1, ctx)
                setPadding(dp(ctx, 10), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4))
                setOnClickListener { dialog.dismiss() }
            })
            root.addView(headRow)

            // 残EXPサマリーバー
            root.addView(TextView(ctx).apply {
                text = "冒険者 Lv.$advLv  ｜  残経験点: ${fmtNum(remExp)} 点（使用 ${fmtNum(workingSheet.usedExp())} / 総計 ${fmtNum(workingSheet.exp)} 点）"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#6EE7B7"))
                background = makeRoundedBg("#1E293B", "#10B981", 10, 1, ctx)
                setPadding(dp(ctx, 11), dp(ctx, 8), dp(ctx, 11), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(ctx, 8)
                }
            })

            // 特技・技芸の新規解禁通知バナー
            if (!unlockedFeatOrArtNotice.isNullOrBlank()) {
                val noticeCard = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeRoundedBg("#064E3B", "#34D399", 10, 1, ctx)
                    setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(ctx, 8)
                    }
                }
                noticeCard.addView(TextView(ctx).apply {
                    text = unlockedFeatOrArtNotice
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#ECFDF5"))
                })
                if (onJumpToFeatsTab != null) {
                    noticeCard.addView(TextView(ctx).apply {
                        text = "⚡ 「特技・判定」タブを開いて新しい特技・技芸を選択する"
                        gravity = Gravity.CENTER
                        textSize = 11.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        background = makeRoundedBg("#059669", "#6EE7B7", 8, 1, ctx)
                        setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(ctx, 6)
                        }
                        setOnClickListener {
                            dialog.dismiss()
                            onJumpToFeatsTab.invoke()
                        }
                    })
                }
                root.addView(noticeCard)
            }

            fun executeSkillStep(def: SkillDef, nextLv: Int, costExp: Int) {
                val prevAdv = workingSheet.adventurerLevel()
                val nextMap = workingSheet.skills.toMutableMap()
                nextMap[def.key] = nextLv
                val updated = workingSheet.copy(
                    skills = nextMap,
                    sessionHistoryText = listOf(
                        "[${CharacterRepository.nowTimestamp()}] 技能成長: ${def.name} Lv.${nextLv - 1}→Lv.$nextLv（消費EXP ${fmtNum(costExp)}点）",
                        workingSheet.sessionHistoryText.trim()
                    ).filter { it.isNotBlank() }.joinToString("\n")
                )
                CharacterRepository.upsert(ctx, updated)
                PresetRepository.onCharacterSaved(ctx, updated)
                RaxiaWorldRepository.appendTravelLog(ctx, "【技能成長】${updated.characterName} が ${def.name} Lv.$nextLv に成長！（-${fmtNum(costExp)} EXP）")

                val newAdv = updated.adventurerLevel()
                val unlockedParts = mutableListOf<String>()
                if (newAdv > prevAdv && newAdv in CharacterSheet.FEAT_SLOT_LEVELS) {
                    unlockedParts.add("冒険者Lv.$newAdv 到達により《戦闘特技》枠が新しく解禁されました")
                }
                if (def.key == "lvBat" && nextLv == 1) {
                    unlockedParts.add("バトルダンサーLv.1習得により専用《追加宣言特技》枠が解禁されました")
                }
                if (def.key in setOf("lvEnh", "lvBar", "lvRid", "lvAlc", "lvGeo", "lvWar")) {
                    unlockedParts.add("${def.name} Lv.$nextLv により新しい技芸習得枠（練技/呪歌/騎芸/賦術/相域/鼓咆）が+1枠解禁されました")
                }
                if (unlockedParts.isNotEmpty()) {
                    unlockedFeatOrArtNotice = "🎉 " + unlockedParts.joinToString(" ／ ")
                }

                workingSheet = updated
                onSheetUpdated(updated)
                Toast.makeText(ctx, "⬆️ ${def.name} が Lv.$nextLv に成長しました！", Toast.LENGTH_SHORT).show()
                rebuildSkillContent()
            }

            // 習得済み技能リスト
            root.addView(TextView(ctx).apply {
                text = "■ 習得中の技能を伸ばす"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E2E8F0"))
                setPadding(0, dp(ctx, 10), 0, dp(ctx, 4))
            })

            val learnedDefs = CharacterSheet.SKILL_DEFS.filter { workingSheet.skillLevel(it.key) > 0 }
                .sortedByDescending { workingSheet.skillLevel(it.key) }

            if (learnedDefs.isEmpty()) {
                root.addView(TextView(ctx).apply {
                    text = "まだ習得している技能がありません。下の「＋新しい技能をLv1で習得する」から選択してください。"
                    textSize = 11f
                    setTextColor(Color.parseColor("#94A3B8"))
                })
            } else {
                for (def in learnedDefs) {
                    val curLv = workingSheet.skillLevel(def.key)
                    val nextDiff = Sw25Calc.nextLevelDiffExp(def.expTable, curLv)
                    val canUp = nextDiff != null && remExp >= nextDiff
                    val sCard = LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        background = makeRoundedBg("#1E293B", if (canUp) "#10B981" else "#334155", 10, 1, ctx)
                        setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            topMargin = dp(ctx, 6)
                        }
                    }
                    val r1 = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    r1.addView(TextView(ctx).apply {
                        text = "${def.name}  Lv.$curLv" + (if (nextDiff != null) " → Lv.${curLv + 1}" else " (上限Lv15)")
                        textSize = 13.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#F8FAFC"))
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    r1.addView(TextView(ctx).apply {
                        text = "テーブル${def.expTable}"
                        textSize = 10f
                        setTextColor(Color.parseColor(if (def.expTable == "A") "#FCD34D" else "#6EE7B7"))
                        background = makeRoundedBg("#0F172A", null, 6, 0, ctx)
                        setPadding(dp(ctx, 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(ctx, 6)
                        }
                    })
                    if (nextDiff != null) {
                        r1.addView(TextView(ctx).apply {
                            text = if (canUp) "Lv.${curLv + 1}へ (${fmtNum(nextDiff)}点)" else "あと${fmtNum(nextDiff - remExp)}点"
                            isEnabled = canUp
                            gravity = Gravity.CENTER
                            textSize = 11f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor(if (canUp) "#FFFFFF" else "#94A3B8"))
                            background = makeRoundedBg(if (canUp) "#059669" else "#1E293B", if (canUp) "#34D399" else "#475569", 8, 1, ctx)
                            setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                            if (canUp) {
                                setOnClickListener { executeSkillStep(def, curLv + 1, nextDiff) }
                            }
                        })
                    }
                    sCard.addView(r1)
                    if (nextDiff != null) {
                        val effPreview = describeSkillLevelUpEffect(workingSheet, def, curLv, curLv + 1)
                        if (effPreview.isNotBlank()) {
                            sCard.addView(TextView(ctx).apply {
                                text = effPreview
                                textSize = 10.5f
                                setTextColor(Color.parseColor("#93C5FD"))
                                setPadding(0, dp(ctx, 4), 0, 0)
                            })
                        }
                    }
                    root.addView(sCard)
                }
            }

            // 未習得技能のLv1新規習得アコーディオン
            val unlearnedDefs = CharacterSheet.SKILL_DEFS.filter {
                workingSheet.skillLevel(it.key) == 0 && it.name !in unselectable
            }
            if (unlearnedDefs.isNotEmpty()) {
                root.addView(TextView(ctx).apply {
                    text = if (showNewSkillsExpanded) "▼ 新しい技能を Lv.1 で習得する（タップで閉じる）"
                    else "▶ ＋ 新しい技能を Lv.1 で習得する（A:1,000点 / B:500点・${unlearnedDefs.size}種）"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#7DD3FC"))
                    background = makeRoundedBg("#1E293B", "#334155", 10, 1, ctx)
                    setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(ctx, 12)
                    }
                    setOnClickListener {
                        showNewSkillsExpanded = !showNewSkillsExpanded
                        rebuildSkillContent()
                    }
                })

                if (showNewSkillsExpanded) {
                    for (def in unlearnedDefs) {
                        val lv1Cost = if (def.expTable == "A") 1000 else 500
                        val canLearn = remExp >= lv1Cost
                        val row = LinearLayout(ctx).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = makeRoundedBg("#111827", "#334155", 9, 1, ctx)
                            setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7))
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                topMargin = dp(ctx, 5)
                            }
                        }
                        val col = LinearLayout(ctx).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        col.addView(TextView(ctx).apply {
                            text = "${def.name}（${def.category} ／ テーブル${def.expTable}）"
                            textSize = 12f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor("#E2E8F0"))
                        })
                        val eff1 = describeSkillLevelUpEffect(workingSheet, def, 0, 1)
                        if (eff1.isNotBlank()) {
                            col.addView(TextView(ctx).apply {
                                text = eff1
                                textSize = 10f
                                setTextColor(Color.parseColor("#94A3B8"))
                            })
                        }
                        row.addView(col)
                        row.addView(TextView(ctx).apply {
                            text = if (canLearn) "Lv.1習得 (${fmtNum(lv1Cost)}点)" else "不足"
                            isEnabled = canLearn
                            gravity = Gravity.CENTER
                            textSize = 10.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(Color.parseColor(if (canLearn) "#FFFFFF" else "#94A3B8"))
                            background = makeRoundedBg(if (canLearn) "#0284C7" else "#1E293B", if (canLearn) "#38BDF8" else "#475569", 8, 1, ctx)
                            setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
                            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                                marginStart = dp(ctx, 6)
                            }
                            if (canLearn) {
                                setOnClickListener { executeSkillStep(def, 1, lv1Cost) }
                            }
                        })
                        root.addView(row)
                    }
                }
            }
        }

        rebuildSkillContent()
        dialog.setContentView(scroll)
        dialog.setOnShowListener {
            val sheetView = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (sheetView != null) {
                val beh = BottomSheetBehavior.from(sheetView)
                beh.state = BottomSheetBehavior.STATE_EXPANDED
                beh.skipCollapsed = true
            }
        }
        dialog.show()
    }

    // =========================================================================
    // 2.5 登録済み「基本・能力」タブ用：攻撃威力・追加D・習得技能・特技・技芸の全体総覧カード
    // =========================================================================
    private var cachedMasterFeatMap: Map<String, com.example.sw25floating.data.MasterFeat>? = null
    private var cachedMasterArtMap: Map<String, com.example.sw25floating.data.MasterArt>? = null

    private fun ensureMasterMaps(ctx: Context) {
        if (cachedMasterFeatMap == null || cachedMasterArtMap == null) {
            val db = Sw25Database.getInstance(ctx)
            cachedMasterFeatMap = db.searchFeats("").associateBy {
                it.name.removePrefix("《").removeSuffix("》").trim()
            }
            cachedMasterArtMap = db.searchArts("").associateBy {
                it.name.removePrefix("【").removeSuffix("】").trim()
            }
        }
    }

    private fun buildHolisticCapabilitiesOverviewCard(
        ctx: Context,
        sheet: CharacterSheet,
        eva: Int,
        def: Int,
        onJumpToSkillsTab: (() -> Unit)?,
        onJumpToFeatsTab: (() -> Unit)?,
        onJumpToEquipTab: (() -> Unit)?,
        onJumpToMagicTab: (() -> Unit)? = null
    ): LinearLayout {
        ensureMasterMaps(ctx)
        val featMap = cachedMasterFeatMap.orEmpty()
        val artMap = cachedMasterArtMap.orEmpty()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#111827", "#334155", 14, 1, ctx)
            setPadding(dp(ctx, 11), dp(ctx, 10), dp(ctx, 11), dp(ctx, 11))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(ctx, 8)
            }
        }

        fun makeJumpPill(label: String, onClick: (() -> Unit)?): TextView = TextView(ctx).apply {
            text = label
            textSize = 10f
            isSingleLine = true
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#BAE6FD"))
            background = makeRoundedBg("#1E293B", "#38BDF8", 999, 1, ctx)
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
            if (onClick != null) setOnClickListener { onClick() }
        }

        fun addSubHeader(title: String, accentHex: String, topMarginDp: Int, pillLabel: String? = null, onPill: (() -> Unit)? = null) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(ctx, topMarginDp)
                    bottomMargin = dp(ctx, 4)
                }
            }
            row.addView(TextView(ctx).apply {
                text = title
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(accentHex))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (pillLabel != null && onPill != null) {
                row.addView(makeJumpPill(pillLabel, onPill))
            }
            card.addView(row)
        }

        val titleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(ctx).apply {
            text = "📋 戦闘力・習得技能・特技 総合サマリー"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        card.addView(titleRow)

        // Section A: 攻撃威力・命中・追加D ＆ 魔法魔力・装備防具
        addSubHeader("⚔ 攻撃威力・ダメージボーナス ＆ 魔力・防具", "#FCD34D", topMarginDp = 6, pillLabel = "装備へ ▸", onPill = onJumpToEquipTab)

        val activeWeapons = sheet.weapons.filter { it.name.isNotBlank() }.ifEmpty { sheet.weapons.take(1) }
        activeWeapons.forEachIndexed { wIdx, w ->
            val hit = sheet.calcWeaponHit(w)
            val effK = sheet.calcWeaponEffectiveK(w)
            val effC = sheet.calcWeaponEffectiveCrit(w)
            val db = sheet.calcWeaponDb(w)
            val hitSign = if (hit >= 0) "+$hit" else "$hit"
            val dbSign = if (db >= 0) "+$db" else "$db"
            val skName = if (w.category == "ガン") {
                "シューターLv.${sheet.skillLevel("lvSho")}"
            } else {
                val nm = CharacterSheet.SKILL_DEF_MAP[w.skillKey]?.name ?: "技能"
                "$nm Lv.${sheet.skillLevel(w.skillKey)}"
            }
            val wBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = makeRoundedBg("#1E293B", "#334155", 9, 1, ctx)
                setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 4)
                }
            }
            val wr1 = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dedMark = if (w.isDedicated) " [専用]" else ""
            wr1.addView(TextView(ctx).apply {
                text = "⚔ 武器${wIdx + 1}：${w.name.ifBlank { "未装備" }}$dedMark"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            wr1.addView(TextView(ctx).apply {
                text = "${w.category}｜用法:${w.usage}｜必筋:${w.reqStr}"
                textSize = 10f
                setTextColor(Color.parseColor("#94A3B8"))
            })
            wBox.addView(wr1)

            val wr2 = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(ctx, 3), 0, 0)
            }
            fun addStatChip(lbl: String, v: String, fgHex: String) {
                wr2.addView(TextView(ctx).apply {
                    text = if (lbl.isEmpty()) v else "$lbl $v"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(fgHex))
                    background = makeRoundedBg("#0F172A", null, 6, 0, ctx)
                    setPadding(dp(ctx, 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(ctx, 5)
                    }
                })
            }
            addStatChip("", skName, "#93C5FD")
            addStatChip("命中", hitSign, "#E2E8F0")
            addStatChip("威力", "k$effK @$effC", "#FCD34D")
            addStatChip("追加D", dbSign, "#34D399")
            wBox.addView(wr2)
            card.addView(wBox)
        }

        val learnedMagicDefs = CharacterSheet.SKILL_DEFS.filter {
            it.key in CharacterSheet.MAGIC_SKILL_KEYS && sheet.skillLevel(it.key) > 0
        }
        if (learnedMagicDefs.isNotEmpty()) {
            val magBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = makeRoundedBg("#172554", "#1E40AF", 9, 1, ctx)
                setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 4)
                }
            }
            val lines = learnedMagicDefs.map { def ->
                val lv = sheet.skillLevel(def.key)
                val pwr = sheet.magicPower(def.key)
                "✦ ${def.name} Lv.$lv  ▶  行使判定・魔力（魔法DB） +$pwr"
            }.toMutableList()
            val sorLv = sheet.skillLevel("lvSor")
            val conLv = sheet.skillLevel("lvCon")
            if (sorLv >= 1 && conLv >= 1) {
                val deepLv = minOf(sorLv, conLv)
                val deepPwr = maxOf(sorLv, conLv) + sheet.intB() + sheet.raceMagicPowerBonus() + sheet.globalAtMods().magicPowerMod
                lines.add("✦ 深智魔法（ウィザード Lv.$deepLv まで） ▶  魔力 +$deepPwr")
            }
            magBox.addView(TextView(ctx).apply {
                text = lines.joinToString("\n")
                textSize = 11.2f
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#BAE6FD"))
            })
            if (onJumpToMagicTab != null) {
                val usableCnt = CharacterMagicTabRenderer.countUsableMagics(ctx, sheet)
                magBox.addView(TextView(ctx).apply {
                    text = "✦ 使用可能な魔法一覧を開く（全 ${usableCnt} 種） ▸"
                    textSize = 11.2f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = makeRoundedBg("#0284C7", "#7DD3FC", 8, 1, ctx)
                    setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(ctx, 6)
                    }
                    setOnClickListener { onJumpToMagicTab() }
                })
            }
            card.addView(magBox)
        } else if (onJumpToMagicTab != null) {
            val nonCasterMagRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = makeRoundedBg("#0F172A", "#1E3A8A", 8, 1, ctx)
                setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(ctx, 4)
                }
                setOnClickListener { onJumpToMagicTab() }
            }
            nonCasterMagRow.addView(TextView(ctx).apply {
                text = "✦ 魔法: 現在習得している魔法技能はありません"
                textSize = 10.8f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            nonCasterMagRow.addView(makeJumpPill("魔法一覧へ ▸", onJumpToMagicTab))
            card.addView(nonCasterMagRow)
        }

        val equippedArmorNames = sheet.armors.filter { it.name.isNotBlank() }.map { a ->
            val ded = if (a.isDedicated) "[専用]" else ""
            "${a.name}$ded(防+${a.defPoint}/回${if (a.evaMod >= 0) "+${a.evaMod}" else "${a.evaMod}"})"
        }
        val equippedAccNames = sheet.accessories.filter { it.name.isNotBlank() }.map { acc ->
            val ded = if (acc.dedicatedType.isNotBlank()) "[専用${acc.dedicatedType}]" else ""
            "${acc.slot}:${acc.name}$ded"
        }
        val companionParts = mutableListOf<String>()
        if (sheet.mountConfig.enabled && sheet.mountConfig.mountId.isNotBlank()) {
            companionParts.add("🐎騎獣:${sheet.mountConfig.customName.ifBlank { sheet.mountConfig.mountId }}")
        }
        if (sheet.golemConfig.enabled && sheet.golemConfig.golemMonsterId.isNotBlank()) {
            companionParts.add("🤖ゴーレム:${sheet.golemConfig.customName.ifBlank { "使役中" }}")
        }
        if (sheet.familiarConfig.enabled && sheet.familiarConfig.familiarMonsterId.isNotBlank()) {
            companionParts.add("🐾ファミリア:${sheet.familiarConfig.customName.ifBlank { sheet.familiarConfig.animalKind }}")
        }
        if (sheet.undeadConfig.enabled && sheet.undeadConfig.undeadMonsterId.isNotBlank()) {
            companionParts.add("💀アンデッド従者")
        }
        if (sheet.doorImpConfig.enabled) {
            companionParts.add("👿ドアインプ:${sheet.doorImpConfig.customName.ifBlank { "契約中" }}")
        }
        if (sheet.bottleDollConfig.owned) {
            companionParts.add("🧪ボトルドール:${sheet.bottleDollConfig.name}(Lv.${sheet.bottleDollConfig.level})")
        }

        val gearSummaryLines = mutableListOf<String>()
        gearSummaryLines.add(
            "🛡 防具: " + (if (equippedArmorNames.isNotEmpty()) equippedArmorNames.joinToString(" ／ ") else "未装備") +
                "  （合計 防護点 $def ／ 回避力 $eva）"
        )
        if (equippedAccNames.isNotEmpty()) {
            gearSummaryLines.add("💍 装飾品: ${equippedAccNames.joinToString(" ／ ")}")
        }
        if (companionParts.isNotEmpty()) {
            gearSummaryLines.add("🤝 騎獣・従者: ${companionParts.joinToString(" ／ ")}")
        }
        card.addView(TextView(ctx).apply {
            text = gearSummaryLines.joinToString("\n")
            textSize = 10.8f
            setLineSpacing(dp(ctx, 2).toFloat(), 1f)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = makeRoundedBg("#0F172A", "#1E293B", 8, 1, ctx)
            setPadding(dp(ctx, 9), dp(ctx, 6), dp(ctx, 9), dp(ctx, 6))
        })

        // Section B: 取得している技能・主要判定値
        addSubHeader("📘 取得している技能・主要判定値", "#38BDF8", topMarginDp = 10, pillLabel = "技能へ ▸", onPill = onJumpToSkillsTab)

        val learnedSkills = CharacterSheet.SKILL_DEFS.filter { sheet.skillLevel(it.key) > 0 }
            .sortedByDescending { sheet.skillLevel(it.key) }

        val skillBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#0F172A", "#1E293B", 9, 1, ctx)
            setPadding(dp(ctx, 9), dp(ctx, 7), dp(ctx, 9), dp(ctx, 7))
        }
        if (learnedSkills.isEmpty()) {
            skillBox.addView(TextView(ctx).apply {
                text = "習得している冒険者技能はありません"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
            })
        } else {
            learnedSkills.chunked(3).forEachIndexed { rIdx, rowDefs ->
                val pillRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        if (rIdx > 0) topMargin = dp(ctx, 4)
                    }
                }
                rowDefs.forEach { def ->
                    val lv = sheet.skillLevel(def.key)
                    val (bgHex, borderHex, fgHex) = when (def.category) {
                        CharacterSheet.CAT_WARRIOR -> Triple("#3B1D0A", "#F59E0B", "#FDE68A")
                        CharacterSheet.CAT_MAGIC -> Triple("#0C2D48", "#38BDF8", "#BAE6FD")
                        else -> Triple("#063729", "#10B981", "#A7F3D0")
                    }
                    val magSuffix = if (def.key in CharacterSheet.MAGIC_SKILL_KEYS) " (魔${sheet.magicPower(def.key)})" else ""
                    pillRow.addView(TextView(ctx).apply {
                        text = "${def.name} Lv.$lv$magSuffix"
                        textSize = 10.8f
                        isSingleLine = true
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(fgHex))
                        background = makeRoundedBg(bgHex, borderHex, 8, 1, ctx)
                        setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                            marginEnd = dp(ctx, 5)
                        }
                    })
                }
                skillBox.addView(pillRow)
            }
        }

        val activeCommon = sheet.commonSkills.filter { it.name.isNotBlank() && it.level > 0 }
        if (activeCommon.isNotEmpty()) {
            skillBox.addView(TextView(ctx).apply {
                text = "🛠 一般技能: " + activeCommon.joinToString(" ／ ") { "${it.name} Lv.${it.level}" }
                textSize = 10.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(0, dp(ctx, 5), 0, 0)
            })
        }

        val sco = sheet.skillLevel("lvSco")
        val ran = sheet.skillLevel("lvRan")
        val sag = sheet.skillLevel("lvSag")
        val bestTec = maxOf(sco, ran).let { if (it > 0) "+${it + sheet.dexB() + sheet.packTecAdd}" else "平目" }
        val bestAgi = maxOf(sco, ran).let { if (it > 0) "+${it + sheet.agiB() + sheet.packAgiAdd}" else "平目" }
        val bestObs = maxOf(sco, ran, sag).let { if (it > 0) "+${it + sheet.intB() + sheet.packObsAdd}" else "平目" }
        val bestKno = if (sag > 0) "+${sag + sheet.intB() + sheet.packKnoAdd}" else "平目"
        skillBox.addView(TextView(ctx).apply {
            text = "🎲 先制 +${sheet.initiative()} ｜ 魔物知識 +${sheet.monsterKnowledge()} ｜ 技巧 $bestTec・運動 $bestAgi・観察 $bestObs・知識 $bestKno"
            textSize = 10.3f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(ctx, 5), 0, 0)
        })
        card.addView(skillBox)

        // Section C: 習得している戦闘特技・技芸・秘伝
        addSubHeader("⚡ 習得している戦闘特技・技芸・秘伝", "#34D399", topMarginDp = 10, pillLabel = "特技・判定へ ▸", onPill = onJumpToFeatsTab)

        val featBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = makeRoundedBg("#0F172A", "#1E293B", 9, 1, ctx)
            setPadding(dp(ctx, 9), dp(ctx, 7), dp(ctx, 9), dp(ctx, 7))
        }

        val autoNameMap = sheet.autoAcquiredFeats().associate {
            it.first.removePrefix("《").removeSuffix("》").trim() to it.second
        }
        val allActiveFeats = sheet.effectiveCombatFeats()

        if (allActiveFeats.isEmpty()) {
            featBox.addView(TextView(ctx).apply {
                text = "習得している戦闘特技はありません（「特技・判定」タブから選択できます）"
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
            })
        } else {
            allActiveFeats.forEachIndexed { fIdx, rawFeat ->
                val clean = rawFeat.removePrefix("《").removeSuffix("》").trim()
                val autoSrc = autoNameMap[clean]
                val mf = featMap[clean]
                    ?: featMap.entries.firstOrNull { clean.startsWith(it.key.substringBefore("*").substringBefore("＊")) && it.key.contains("*") }?.value
                val isDecl = mf?.featType == "declaration"
                val (tagLabel, tagBg, tagFg) = when {
                    autoSrc != null -> Triple("★自動", "#064E3B", "#6EE7B7")
                    isDecl -> Triple("⚡宣言", "#451A03", "#FCD34D")
                    else -> Triple("🛡常時", "#0C4A6E", "#7DD3FC")
                }
                val fRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    if (fIdx > 0) setPadding(0, dp(ctx, 4), 0, 0)
                }
                fRow.addView(TextView(ctx).apply {
                    text = tagLabel
                    textSize = 9.5f
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor(tagFg))
                    background = makeRoundedBg(tagBg, null, 6, 0, ctx)
                    setPadding(dp(ctx, 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(ctx, 6)
                    }
                })
                val summaryShort = mf?.description?.lineSequence()?.firstOrNull()?.trim().orEmpty()
                    .let { if (it.length > 34) it.take(34) + "…" else it }
                val suffix = when {
                    summaryShort.isNotBlank() -> "  — $summaryShort"
                    autoSrc != null -> " （$autoSrc）"
                    else -> ""
                }
                fRow.addView(TextView(ctx).apply {
                    text = "《$clean》$suffix"
                    textSize = 11f
                    setTextColor(Color.parseColor("#E2E8F0"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                featBox.addView(fRow)
            }
        }

        val artGroups = listOf(
            "練技" to "🔥練技",
            "呪歌" to "🎵呪歌/終律",
            "騎芸" to "🐎騎芸",
            "賦術" to "🧪賦術",
            "鼓咆" to "🚩鼓咆/陣率",
            "相域" to "🧭相域"
        )
        val artLines = mutableListOf<String>()
        for ((artKey, label) in artGroups) {
            val learnedArts = sheet.effectiveLearnedArts(artKey)
            if (learnedArts.isNotEmpty()) {
                val formatted = learnedArts.joinToString("・") { aName ->
                    val lv = artMap[aName]?.level
                    if (lv != null && lv > 1) "【$aName(Lv$lv)】" else "【$aName】"
                }
                artLines.add("$label: $formatted")
            }
        }
        if (artLines.isNotEmpty()) {
            featBox.addView(TextView(ctx).apply {
                text = artLines.joinToString("\n")
                textSize = 10.8f
                setLineSpacing(dp(ctx, 2).toFloat(), 1f)
                setTextColor(Color.parseColor("#93C5FD"))
                setPadding(0, dp(ctx, 6), 0, 0)
            })
        }

        val mysticClean = sheet.mysticArtsText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (mysticClean.isNotEmpty()) {
            featBox.addView(TextView(ctx).apply {
                text = "🥋 流派・秘伝: " + mysticClean.joinToString(" ／ ")
                textSize = 10.8f
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(0, dp(ctx, 5), 0, 0)
            })
        }

        card.addView(featBox)
        return card
    }
}
