package com.example.sw25floating.character

import android.content.Context
import com.example.sw25floating.world.RaxiaWorldRepository
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import kotlin.random.Random

/**
 * サプリメント『エピックトレジャリー（ET）』選択ルール・データ完全実装カタログ
 * 1. ポイント割り振りによるキャラクター作成（p.54: A〜F決定表 1d/2d ＋ 人間冒険者基礎能力値2d表）
 * 2. 一般技能全72種 ＆ 無作為決定表 A表/B表 ＆ 上限管理（1技能Lv5・合計Lv10）＆ 2d6判定（p.55〜58）
 * 3. トレジャードロップ ＆ トレジャー強化能力一覧（1〜10pt）＆ 全13種トレジャードロップ表 A1〜L（p.59〜65）
 * 4. 冒険の合間に〜日常のイベント表（d66 全36項目＋収支効果自動精算, p.66〜67）
 * 5. フェロー拡張行動表（第二行動欄: 想定出目 6/5/4/3, p.82）
 * 6. 〈スマルティエの装飾品〉＆〈ラル＝ヴェイネの宝飾品〉3部位以上ブランドボーナス（p.137）
 */
object EpicTreasuryCatalog {

    // =========================================================================
    // 1. ポイント割り振りによるキャラクター作成（ET p.54）
    // =========================================================================
    val POINT_TABLE_1D: Map<Int, Int> = mapOf(
        1 to -15, 2 to -10, 3 to -5, 4 to 5, 5 to 10, 6 to 20
    )

    val POINT_TABLE_2D: Map<Int, Int> = mapOf(
        2 to -25, 3 to -20, 4 to -15, 5 to -10, 6 to -5,
        7 to 0, 8 to 5, 9 to 10, 10 to 20, 11 to 40, 12 to 70
    )

    // 人間冒険者の基礎能力値（技・体・心 各2d）用 冒険者2d表（ET p.54右段）
    val HUMAN_BASE_2D_TABLE: Map<Int, Int> = mapOf(
        2 to -100, 3 to -80, 4 to -60, 5 to -40, 6 to -20,
        7 to 0, 8 to 20, 9 to 40, 10 to 70, 11 to 110, 12 to 160
    )

    fun calcAfPointCost(diceExpr: String, value: Int): Int? {
        val clean = diceExpr.trim().lowercase().replace("d6", "d")
        val m = Regex("(\\d+)d(?:\\+(\\d+))?").matchEntire(clean) ?: return null
        val diceCount = m.groupValues[1].toIntOrNull() ?: 1
        val flatAdd = m.groupValues[2].toIntOrNull() ?: 0
        val rawDiceVal = value - flatAdd
        return when (diceCount) {
            1 -> POINT_TABLE_1D[rawDiceVal]
            2 -> POINT_TABLE_2D[rawDiceVal]
            else -> null
        }
    }

    fun minMaxForDiceExpr(diceExpr: String): Pair<Int, Int> {
        val clean = diceExpr.trim().lowercase().replace("d6", "d")
        val m = Regex("(\\d+)d(?:\\+(\\d+))?").matchEntire(clean) ?: return 2 to 12
        val cnt = m.groupValues[1].toIntOrNull() ?: 1
        val add = m.groupValues[2].toIntOrNull() ?: 0
        return (cnt + add) to (cnt * 6 + add)
    }

    /**
     * ET p.54 ポイント割り振り専用インタラクティブダイアログ（A〜F ＋ 人間冒険者の技・体・心2d表に完全対応）
     */
    fun showInteractivePointBuyDialog(
        context: Context,
        raceName: String,
        isHumanAdventurerBirth: Boolean,
        diceSpecs: List<String>, // size 6: A..F
        currentAf: List<Int>,
        currentBaseTps: Triple<Int, Int, Int>,
        onApply: (newAf: List<Int>, newBaseTps: Triple<Int, Int, Int>?) -> Unit
    ) {
        fun dp(v: Int): Int =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

        val afVals = IntArray(6) { idx ->
            val (lo, hi) = minMaxForDiceExpr(diceSpecs.getOrElse(idx) { "2d" })
            currentAf.getOrElse(idx) { (lo + hi) / 2 }.coerceIn(lo, hi)
        }
        val baseVals = intArrayOf(
            currentBaseTps.first.coerceIn(2, 12),
            currentBaseTps.second.coerceIn(2, 12),
            currentBaseTps.third.coerceIn(2, 12)
        )

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(16), dp(14), dp(16), dp(10))
        }

        root.addView(TextView(context).apply {
            text = "⚖ ETポイント割り振り作成（$raceName）"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })

        val tvBudgetBanner = TextView(context).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8); bottomMargin = dp(10) }
        }
        root.addView(tvBudgetBanner)

        val rowsContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val refreshCallbacks = mutableListOf<() -> Unit>()
        fun refreshTotals() {
            refreshCallbacks.forEach { it() }
            val afSum = (0 until 6).sumOf { i -> calcAfPointCost(diceSpecs.getOrElse(i) { "2d" }, afVals[i]) ?: 0 }
            val baseSum = if (isHumanAdventurerBirth) baseVals.sumOf { HUMAN_BASE_2D_TABLE[it] ?: 0 } else 0
            val afOk = afSum <= 0
            val baseOk = !isHumanAdventurerBirth || baseSum <= 0
            val sb = StringBuilder()
            sb.append("A〜F 消費ポイント合計: ${if (afSum > 0) "+$afSum" else "$afSum"} pt ")
            sb.append(if (afOk) "✅(0以下OK)" else "⚠(${afSum}pt超過)")
            if (isHumanAdventurerBirth) {
                sb.append("\n人間冒険者 技/体/心 合計: ${if (baseSum > 0) "+$baseSum" else "$baseSum"} pt ")
                sb.append(if (baseOk) "✅(0以下OK)" else "⚠(${baseSum}pt超過)")
            }
            tvBudgetBanner.text = sb.toString()
            tvBudgetBanner.setTextColor(Color.parseColor(if (afOk && baseOk) "#6EE7B7" else "#FCA5A5"))
        }

        if (isHumanAdventurerBirth) {
            rowsContainer.addView(TextView(context).apply {
                text = "【人間・生まれ「冒険者」専用：基礎能力値 冒険者2d表（独立0pt以下）】"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FBBF24"))
                setPadding(0, 0, 0, dp(4))
            })
            val tpsNames = listOf("心技体の『技』(2d)", "心技体の『体』(2d)", "心技体の『心』(2d)")
            for (bIdx in 0..2) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(3), 0, dp(3))
                }
                val tvLabel = TextView(context).apply {
                    text = tpsNames[bIdx]
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val tvVal = TextView(context).apply {
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#FDE68A"))
                    layoutParams = LinearLayout.LayoutParams(dp(90), ViewGroup.LayoutParams.WRAP_CONTENT)
                }
                val btnMinus = StyledChoiceDialog.makeActionCardButton(context, "－", minHeightDp = 36, bgHex = "#1E293B", borderHex = "#475569") {
                    if (baseVals[bIdx] > 2) { baseVals[bIdx]--; refreshTotals() }
                }.apply { layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT) }
                val btnPlus = StyledChoiceDialog.makeActionCardButton(context, "＋", minHeightDp = 36, bgHex = "#0284C7", borderHex = "#38BDF8") {
                    if (baseVals[bIdx] < 12) { baseVals[bIdx]++; refreshTotals() }
                }.apply { layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT) }

                refreshCallbacks.add {
                    val pt = HUMAN_BASE_2D_TABLE[baseVals[bIdx]] ?: 0
                    val sign = if (pt > 0) "+$pt" else "$pt"
                    tvVal.text = "${baseVals[bIdx]} (${sign}pt)"
                }
                row.addView(tvLabel); row.addView(btnMinus); row.addView(tvVal); row.addView(btnPlus)
                rowsContainer.addView(row)
            }
        }

        val afLabels = listOf("A:器用度", "B:敏捷度", "C:筋力", "D:生命力", "E:知力", "F:精神力")
        rowsContainer.addView(TextView(context).apply {
            text = "【能力値 A〜F 割り振り（合計0pt以下・ET p.54準拠）】"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
            setPadding(0, dp(6), 0, dp(4))
        })

        for (idx in 0 until 6) {
            val spec = diceSpecs.getOrElse(idx) { "2d" }
            val (lo, hi) = minMaxForDiceExpr(spec)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }
            val tvLabel = TextView(context).apply {
                text = "${afLabels[idx]} [$spec]"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvVal = TextView(context).apply {
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#E2E8F0"))
                layoutParams = LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val btnMinus = StyledChoiceDialog.makeActionCardButton(context, "－", minHeightDp = 36, bgHex = "#1E293B", borderHex = "#475569") {
                if (afVals[idx] > lo) { afVals[idx]--; refreshTotals() }
            }.apply { layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT) }
            val btnPlus = StyledChoiceDialog.makeActionCardButton(context, "＋", minHeightDp = 36, bgHex = "#0284C7", borderHex = "#38BDF8") {
                if (afVals[idx] < hi) { afVals[idx]++; refreshTotals() }
            }.apply { layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.WRAP_CONTENT) }

            refreshCallbacks.add {
                val pt = calcAfPointCost(spec, afVals[idx]) ?: 0
                val sign = if (pt > 0) "+$pt" else "$pt"
                tvVal.text = "${afVals[idx]} (${sign}pt)"
            }
            row.addView(tvLabel); row.addView(btnMinus); row.addView(tvVal); row.addView(btnPlus)
            rowsContainer.addView(row)
        }

        root.addView(ScrollView(context).apply { addView(rowsContainer) })
        refreshTotals()

        val dlg = AlertDialog.Builder(context)
            .setView(root)
            .setPositiveButton("この割り振りを反映", null)
            .setNegativeButton("キャンセル", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val afSum = (0 until 6).sumOf { i -> calcAfPointCost(diceSpecs.getOrElse(i) { "2d" }, afVals[i]) ?: 0 }
                val baseSum = if (isHumanAdventurerBirth) baseVals.sumOf { HUMAN_BASE_2D_TABLE[it] ?: 0 } else 0
                if (afSum > 0 || (isHumanAdventurerBirth && baseSum > 0)) {
                    Toast.makeText(context, "消費ポイント合計が0pt以下になるよう調整してください（ET p.54ルール）", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                onApply(
                    afVals.toList(),
                    if (isHumanAdventurerBirth) Triple(baseVals[0], baseVals[1], baseVals[2]) else null
                )
                dlg.dismiss()
            }
        }
        dlg.show()
    }

    // =========================================================================
    // 2. 一般技能 全72種 ＆ 無作為決定表 A表/B表（ET p.55〜58）
    // =========================================================================
    const val MAX_SINGLE_GENERAL_SKILL_LV = 5
    const val MAX_TOTAL_GENERAL_SKILL_LV = 10

    data class GeneralSkillDef(
        val tableGroup: String, // "A" or "B"
        val rowRoll: Int,       // 1..6
        val colRoll: Int,       // 1..6
        val jobTitle: String,
        val skillName: String,
        val summary: String
    )

    val GENERAL_SKILLS_72: List<GeneralSkillDef> = listOf(
        // A表 (p.56, p.58)
        GeneralSkillDef("A", 1, 1, "防具職人", "アーマラー", "鎧や盾を作る職人。金属の接合から皮革や布地の扱いまで精通。"),
        GeneralSkillDef("A", 1, 2, "発明家", "インベンター", "さまざまな素材を使い奇妙な物品を作り出す変人・発明家。"),
        GeneralSkillDef("A", 1, 3, "織り子", "ウィーバー", "簡単な織機を使って布を織りだし、簡単な仕立て作業を行う。"),
        GeneralSkillDef("A", 1, 4, "祈祷師", "ウィッチドクター", "まじないや民間療法で病気を始めとする不幸を払う。"),
        GeneralSkillDef("A", 1, 5, "給仕", "ウェイター/ウェイトレス", "飲食店で接客を行う。"),
        GeneralSkillDef("A", 1, 6, "天候予報士", "ウェザーマン", "さまざまな前兆から短期の天候を予測する。"),
        GeneralSkillDef("A", 2, 1, "武器職人", "ウェポンスミス", "さまざまな武器を作り出す専門家。"),
        GeneralSkillDef("A", 2, 2, "木工職人", "ウッドクラフトマン", "木材を利用した物品を作る技に長けた職人。"),
        GeneralSkillDef("A", 2, 3, "機関士", "エンジニア", "魔動機関車の運転および魔動機関の整備を行う。"),
        GeneralSkillDef("A", 2, 4, "作家", "オーサー", "詩歌や散文の物語を作り、記述して残す者。"),
        GeneralSkillDef("A", 2, 5, "役人", "オフィシャル", "法律に精通し、公文書の扱いや事務手続きに長ける。"),
        GeneralSkillDef("A", 2, 6, "庭師", "ガーデナー", "庭園を飾り管理し、草木の知識を持つ。"),
        GeneralSkillDef("A", 3, 1, "大工", "カーペンター", "建築の専門家。石材や木材の加工に長ける。"),
        GeneralSkillDef("A", 3, 2, "絵具師", "カラーマン", "絵の具や塗料、染料などを作り出す専門家。"),
        GeneralSkillDef("A", 3, 3, "鍵屋", "キースミス", "錠と鍵の専門家であり、細かな機械細工を得意とする。"),
        GeneralSkillDef("A", 3, 4, "聖職者", "クレリック", "神殿で祭祀や儀礼を執り行う（神聖魔法は行使不可）。"),
        GeneralSkillDef("A", 3, 5, "墓守", "グレイブキーパー", "墓所の監視や清掃、葬儀の手伝いを行う。"),
        GeneralSkillDef("A", 3, 6, "御者", "コーチマン", "馬を始めとする動物が引く貨車や客車を操縦する。"),
        GeneralSkillDef("A", 4, 1, "高級娼婦/男娼", "コーティザン", "身分の高い層を対象とし、品格や芸術・社交界の話題に精通する。"),
        GeneralSkillDef("A", 4, 2, "料理人", "コック", "主に飲食店に勤め、料理の腕をふるう。"),
        GeneralSkillDef("A", 4, 3, "作曲家", "コンポーザー", "曲を作り、各地の音楽に通じる。"),
        GeneralSkillDef("A", 4, 4, "外科医", "サージョン", "刃物などを使って患部を切開・縫合する近代医療の知識を持つ。"),
        GeneralSkillDef("A", 4, 5, "信号士", "シグナルマン", "鉄道の要所で手旗信号やポイント切り替えを行う。"),
        GeneralSkillDef("A", 4, 6, "靴職人", "シューメイカー", "さまざまな靴を作る技術を持った職人。"),
        GeneralSkillDef("A", 5, 1, "宝飾師", "ジュエラー", "宝石や貴金属を使った細工物を作る器用な職人。"),
        GeneralSkillDef("A", 5, 2, "歌手", "シンガー", "祝祭に招かれ、独唱や合唱で喉を披露する。"),
        GeneralSkillDef("A", 5, 3, "学生/学者", "スカラー", "勉学にいそしみ、専門知識の収集と理論の組み立てに励む。"),
        GeneralSkillDef("A", 5, 4, "彫刻家", "スカルプター", "石や木の彫刻を生業とする芸術家。"),
        GeneralSkillDef("A", 5, 5, "筆写人", "スクライブ", "書物を書き写したり代書を行い、複数の言語に通じる者も多い。"),
        GeneralSkillDef("A", 5, 6, "水夫", "セイラー", "船、特に帆船を動かす技術に熟達した者。"),
        GeneralSkillDef("A", 6, 1, "兵士", "ソルジャー", "軍隊で行軍や規律、集団行動に慣れた兵士。"),
        GeneralSkillDef("A", 6, 2, "高所作業員", "タワーマン", "高層建築の上層の建築や塗装に関わる。"),
        GeneralSkillDef("A", 6, 3, "踊り子", "ダンサー", "夜会や祝宴を盛り上げる舞踊を披露する。"),
        GeneralSkillDef("A", 6, 4, "旅先案内人", "ツアーガイド", "旅行者を先導し、地域の地理や名所へ案内する。"),
        GeneralSkillDef("A", 6, 5, "(蒸留)酒造家", "ディスティラー", "醸造酒を蒸留して強い酒を作る技術とアルコールの知識を持つ。"),
        GeneralSkillDef("A", 6, 6, "調教師", "テイマー", "動物を飼い慣らし、命令通りに動かす技に熟達した者。"),
        // B表 (p.57, p.58)
        GeneralSkillDef("B", 1, 1, "仕立て屋", "テイラー", "衣服作りの専門家で、布地の扱いに長ける。"),
        GeneralSkillDef("B", 1, 2, "医者", "ドクター", "学術的な医療を志し、薬品や診察の扱いに長ける。"),
        GeneralSkillDef("B", 1, 3, "薬剤師", "ドラッグメイカー", "さまざまな薬物、毒物の調合を行う。"),
        GeneralSkillDef("B", 1, 4, "看護師", "ナース", "神殿や施療院などで司祭や医者を助け病人を看護する。"),
        GeneralSkillDef("B", 1, 5, "航海士", "ナビゲーター", "星の配置やランドマークから水上船・飛空船の現在位置と航路を知る。"),
        GeneralSkillDef("B", 1, 6, "貴族", "ノーブル", "貴族としての立ち居振る舞いや礼儀作法を身につけている。"),
        GeneralSkillDef("B", 2, 1, "牧童", "ハーズマン", "放牧している家畜たちをまとめ操る。"),
        GeneralSkillDef("B", 2, 2, "髪結い/理髪師", "バーバー", "整髪や髭剃り、簡単な外科手当も行う。"),
        GeneralSkillDef("B", 2, 3, "家政婦(夫)", "ハウスキーパー", "家人に代わって清掃や調理などの家事を担当する。"),
        GeneralSkillDef("B", 2, 4, "執事", "バトラー", "貴族や富裕層に仕え、使用人たちをとりまとめる。"),
        GeneralSkillDef("B", 2, 5, "調香師", "パヒューマー", "香料や香水の専門家。"),
        GeneralSkillDef("B", 2, 6, "芸人", "パフォーマー", "大道芸や演芸を見せて観客を楽しませる。"),
        GeneralSkillDef("B", 3, 1, "狩人", "ハンター", "山岳や森林で狩りを行い、狩場の地勢や動物生態に精通する。"),
        GeneralSkillDef("B", 3, 2, "農夫", "ファーマー", "農作物を生産し、耕作や土壌の知識を持つ。"),
        GeneralSkillDef("B", 3, 3, "漁師", "フィッシャーマン", "海や川で小型船を操り漁業を営む。"),
        GeneralSkillDef("B", 3, 4, "占い師", "フォーチュンテラー", "人の運勢を占い、相談者を導く。"),
        GeneralSkillDef("B", 3, 5, "鍛冶屋", "ブラックスミス", "金属を鍛造加工し、農具や日用金属製品を作り出す。"),
        GeneralSkillDef("B", 3, 6, "醸造家", "ブルワー", "発酵現象に熟達した酒作りのプロ。"),
        GeneralSkillDef("B", 4, 1, "手品師", "プレスティディジテイター", "魔法ではなく手業を使い、奇術を見せる。"),
        GeneralSkillDef("B", 4, 2, "娼婦/男娼", "プロスティチュート", "夜の街に立ち、世情や客の機微に通じる。"),
        GeneralSkillDef("B", 4, 3, "絵師", "ペインター", "絵の具を自作して絵画を描く画家。"),
        GeneralSkillDef("B", 4, 4, "物乞い", "ベガー", "街角で施しを受けて生活し、人物観察と街の噂に極めて通じる。"),
        GeneralSkillDef("B", 4, 5, "紋章学者", "ヘラルディスト", "さまざまな家系や組織の紋章・系譜に精通する。"),
        GeneralSkillDef("B", 4, 6, "骨細工師", "ボーンカーバー", "動物の骨や牙、爪を素材として細工物を作る職人。"),
        GeneralSkillDef("B", 5, 1, "商人", "マーチャント", "物品の仕入れ・販売、交渉や金銭管理に長ける。"),
        GeneralSkillDef("B", 5, 2, "坑夫", "マイナー", "鉱山で採掘作業を行い、坑道での災害の前兆に敏感。"),
        GeneralSkillDef("B", 5, 3, "精肉業者", "ミートパッカー", "ハムやソーセージなど加工肉製品を作り出す知識を持つ。"),
        GeneralSkillDef("B", 5, 4, "産婆", "ミッドワイフ", "お産を助け母子の健康を守り、消毒の重要性にも通じる。"),
        GeneralSkillDef("B", 5, 5, "演奏家", "ミュージシャン", "楽器演奏の技を身につけ、名曲の弾き方を心得る。"),
        GeneralSkillDef("B", 5, 6, "石工", "メーソン", "建築資材から彫刻まで石材の加工を行う。"),
        GeneralSkillDef("B", 6, 1, "司書", "ライブラリアン", "公私の書庫・図書館の蔵書管理と検索を行う。"),
        GeneralSkillDef("B", 6, 2, "木こり", "ランバージャック", "材木を森林から切り出し売却する。"),
        GeneralSkillDef("B", 6, 3, "復元師", "リペアラー", "主に魔動機文明時代の物品を遺物から再生・修復する。"),
        GeneralSkillDef("B", 6, 4, "通訳", "リンギスト", "複数の言語を解し、文化の差異にも知識を持つ。"),
        GeneralSkillDef("B", 6, 5, "肉体労働者", "レイバー", "荷役や単純工事などを請け負う頑健な労働者。"),
        GeneralSkillDef("B", 6, 6, "皮革職人", "レザーワーカー", "なめし皮の扱いに長け、革製品全般を作り出す。")
    )

    fun rollRandomGeneralSkill(): Pair<String, GeneralSkillDef> {
        val tableRoll = Random.nextInt(1, 7)
        val grp = if (tableRoll <= 3) "A" else "B"
        val r = Random.nextInt(1, 7)
        val c = Random.nextInt(1, 7)
        val def = GENERAL_SKILLS_72.first { it.tableGroup == grp && it.rowRoll == r && it.colRoll == c }
        return "1d[$tableRoll]→${grp}表($r,$c)" to def
    }

    // =========================================================================
    // 3. トレジャードロップ ＆ トレジャー強化能力一覧（ET p.59〜65 完全収録）
    // =========================================================================
    fun recommendedTreasurePoints(partyTotalAdvLevel: Int): IntRange = when {
        partyTotalAdvLevel < 8 -> 1..1
        partyTotalAdvLevel < 12 -> 1..2
        partyTotalAdvLevel < 16 -> 2..3
        partyTotalAdvLevel < 20 -> 3..4
        partyTotalAdvLevel < 24 -> 4..5
        partyTotalAdvLevel < 28 -> 5..6
        partyTotalAdvLevel < 32 -> 6..8
        partyTotalAdvLevel < 36 -> 8..10
        partyTotalAdvLevel < 40 -> 10..12
        partyTotalAdvLevel < 44 -> 12..15
        partyTotalAdvLevel < 48 -> 15..18
        partyTotalAdvLevel < 52 -> 18..25
        partyTotalAdvLevel < 56 -> 25..35
        partyTotalAdvLevel < 60 -> 35..50
        else -> 50..65
    }

    enum class TreasureEnhanceKind(
        val label: String,
        val validPoints: List<Int>,
        val allowDuplicatesOnSamePart: Boolean = false
    ) {
        WEAKNESS_UP("弱点値上昇", listOf(1, 2, 4, 6, 8, 10)),
        INITIATIVE_UP("先制値上昇", listOf(1, 2, 4, 6, 8, 10)),
        INSTANT_DMG("瞬間打撃点", listOf(1, 2, 3, 4, 6, 8, 10), allowDuplicatesOnSamePart = true),
        INSTANT_DEF("瞬間防護点", listOf(1, 2, 3, 4, 6, 8, 10)),
        INSTANT_ACHIEVE("瞬間達成値", listOf(1, 2, 4, 6, 8, 10)),
        EXTRA_ATTACK("追加攻撃", listOf(1, 2, 4, 7, 10)),
        CURSE_WAVE("呪いの波動", listOf(1, 3, 5, 7, 10)),
        WORLD_POLLUTION("世界の汚染", listOf(2, 4, 6, 8, 10));

        fun effectMagnitude(points: Int): Int = when (this) {
            WEAKNESS_UP, INITIATIVE_UP, INSTANT_ACHIEVE -> when (points) {
                1 -> 1; 2 -> 2; 4 -> 3; 6 -> 4; 8 -> 5; 10 -> 6; else -> 1
            }
            INSTANT_DMG, INSTANT_DEF -> when (points) {
                1 -> 2; 2 -> 4; 3 -> 6; 4 -> 8; 6 -> 10; 8 -> 12; 10 -> 14; else -> 2
            }
            EXTRA_ATTACK -> points // 1:⑥/1, 2:⑤⑥/1, 4:⑤⑥/2, 7:④⑤⑥/2, 10:④⑤⑥/3
            CURSE_WAVE -> when (points) {
                1 -> 1; 3 -> 2; 5 -> 3; 7 -> 4; 10 -> 5; else -> 1
            }
            WORLD_POLLUTION -> when (points) {
                2 -> 10; 4 -> 20; 6 -> 30; 8 -> 40; 10 -> 50; else -> 10
            }
        }

        fun summaryForPoints(points: Int): String {
            val v = effectMagnitude(points)
            return when (this) {
                WEAKNESS_UP -> "弱点値+${v}（${points}pt）"
                INITIATIVE_UP -> "先制値+${v}（${points}pt）"
                INSTANT_DMG -> "瞬間打撃点+${v}［1日1回］（${points}pt）"
                INSTANT_DEF -> "瞬間防護点+${v}［1日1回物理軽減］（${points}pt）"
                INSTANT_ACHIEVE -> "瞬間達成値+${v}［1日1回］（${points}pt）"
                EXTRA_ATTACK -> {
                    val spec = when (points) {
                        1 -> "出目⑥ / 上限1回"
                        2 -> "出目⑤⑥ / 上限1回"
                        4 -> "出目⑤⑥ / 上限2回"
                        7 -> "出目④⑤⑥ / 上限2回"
                        else -> "出目④⑤⑥ / 上限3回"
                    }
                    "手番終了追加近接攻撃［$spec］（${points}pt）"
                }
                CURSE_WAVE -> "呪いの波動［6R手番終了時 接触1体に呪い${v}点確定D］（${points}pt）"
                WORLD_POLLUTION -> "世界の汚染［初HP被弾時 半径20m全体に毒威力${v}(C⑩)必中魔法D］（${points}pt）"
            }
        }
    }

    data class MonsterTreasureEnhancement(
        val kind: TreasureEnhanceKind,
        val points: Int,
        var remainingUses: Int = when (kind) {
            TreasureEnhanceKind.EXTRA_ATTACK -> when (points) { 4, 7 -> 2; 10 -> 3; else -> 1 }
            else -> 1
        },
        var activeRoundsRemaining: Int = 0
    ) {
        fun displayBadge(): String = kind.summaryForPoints(points)
    }

    data class TreasureDropTableSpec(
        val code: String,      // "A1", "A2", "B".."L"
        val pointCost: Int,
        val is2d36Table: Boolean, // true: 6x6 (36 entries, A1..F), false: 2x6 (12 entries: 1~3 / 4~6, G..L)
        val entries: List<Pair<String, String>> // itemRawName to categoryLabel
    )

    val TREASURE_DROP_TABLES: List<TreasureDropTableSpec> = listOf(
        // A1 (1pt, p.61)
        TreasureDropTableSpec("A1", 1, true, listOf(
            "我慢比べのワンド" to "冒険者技能用アイテム", "気になる案山子Ⅰ" to "冒険道具類", "ミスティックインク" to "冒険道具類", "スネークアロー" to "〈矢弾〉", "ウォールベース" to "冒険道具類", "スマルティエの増強の腕輪*" to "装飾品：手",
            "熱狂の酒" to "ポーション", "フェアリードロップ" to "冒険者技能用アイテム", "マギスフィア(大)" to "冒険者技能用アイテム", "オートルーター" to "冒険道具類", "北向きの針" to "冒険道具類", "望遠鏡" to "冒険道具類",
            "マギトーチ" to "冒険道具類", "メッセージルージュ" to "冒険道具類(消耗品)", "絆の陽光の魔符(+1)" to "冒険道具類(消耗品)", "絆の月光の魔符(+1)" to "冒険道具類(消耗品)", "サングラス" to "装飾品：顔", "ウェポンホルダー" to "装飾品：背中",
            "能力増強の腕輪*" to "装飾品：手", "アーバレスト" to "〈クロスボウ〉A", "ブルームヘッド・ボルト(12本)" to "〈矢弾〉", "ブレストアーマー" to "〈非金属鎧〉A", "ヒーターシールド" to "〈盾〉A", "シンバルシールド" to "特殊楽器／〈盾〉A",
            "ガラスのバックラー" to "〈盾〉B", "ソリフェラム" to "〈投擲〉A", "ハルバード" to "〈アックス〉A", "シェルブレイカー" to "〈メイス〉A", "チェインスティック" to "〈格闘〉A", "迷わずのチョーク" to "冒険道具類",
            "ダイノジョー" to "〈アックス〉A", "ノーマルランス" to "〈スピア〉A", "ライジングサン" to "〈フレイル〉A", "ファストボウ" to "〈ボウ〉A", "ジェザイル" to "〈ガン〉B", "スマートカービン" to "〈ガン〉A"
        )),
        // A2 (1pt, p.62)
        TreasureDropTableSpec("A2", 1, true, listOf(
            "プレートアーマー" to "〈金属鎧〉B", "ナイトシールド" to "〈盾〉A", "ハードキッカー" to "〈格闘〉A", "太陽神のハンガー" to "冒険道具類", "魔香のパイプ" to "冒険者技能用アイテム", "マラスマラカ" to "特殊楽器／〈メイス〉A",
            "プラジオン" to "〈メイス〉S", "ウォーターバルーン*1d" to "〈投擲〉B", "スカーレットポーション" to "ポーション", "魔力の矢" to "〈矢弾〉", "スティールブレイド" to "〈ソード〉A", "アンスルーピック" to "〈ウォーハンマー〉A",
            "ティム" to "〈クロスボウ〉A", "マナチャージクリスタル(5点)" to "冒険者技能用アイテム", "カードシューター" to "冒険者技能用アイテム", "陽光の魔符(+2)" to "冒険道具類(消耗品)", "月光の魔符(+2)" to "冒険道具類(消耗品)", "迅雷の髪飾り" to "装飾品：頭",
            "火トカゲの髪飾り" to "装飾品：頭", "雪結晶の髪飾り" to "装飾品：頭", "甘え鳴きのチョーカー" to "装飾品：首", "チキンベルト" to "装飾品：腰", "日輪のバックル" to "装飾品：腰", "無敵に変身ベルト" to "装飾品：腰",
            "クレインクィン" to "〈クロスボウ〉A", "癒やしの角の矢" to "〈矢弾〉", "ゴーデンダッグ" to "〈フレイル〉A", "フランベルジュ" to "〈ソード〉A", "強力タビットにんじん" to "薬品", "レコーディングピアス" to "装飾品：耳",
            "リピータークロスボウ" to "〈クロスボウ〉A", "スティールガード" to "〈金属鎧〉A", "ミサイルトラッパー" to "装飾品：腰", "スモークグラファー" to "冒険道具類", "素敵に変身リボン" to "装飾品：首", "パイク" to "〈スピア〉A"
        )),
        // B (2pt, p.62)
        TreasureDropTableSpec("B", 2, true, listOf(
            "ディフェンダー" to "〈ソード〉A", "ベク・ド・コルバン" to "〈ウォーハンマー〉A", "スパイクシールド" to "〈盾〉A", "ストリングボウ" to "特殊楽器／〈クロスボウ〉A", "バヨネット" to "冒険道具類", "パルチザン" to "〈スピア〉S",
            "アンチドーテポーションⅡ" to "ポーション", "キュアストーンポーションⅡ" to "ポーション", "デクスタリティポーション" to "ポーション", "スピードポーション" to "ポーション", "魔晶石(10点)" to "冒険者技能用アイテム", "マテリアルカードA*10" to "冒険者技能用アイテム",
            "マテリアルカードS*1" to "冒険者技能用アイテム", "エフェクティブカートリッジ" to "冒険道具類", "守りの聖水(6レベル)" to "冒険道具類(消耗品)", "密告者のシール" to "冒険道具類(消耗品)", "絆の陽光の魔符(+2)" to "冒険道具類(消耗品)", "絆の月光の魔符(+2)" to "冒険道具類(消耗品)",
            "決死の鉢巻き" to "装飾品：頭", "セーフティメット" to "装飾品：頭", "アイソアーマスク" to "装飾品：顔", "赤の眼鏡" to "装飾品：顔", "味覚のピアス" to "装飾品：顔", "ゴールデン耳栓" to "装飾品：耳",
            "幸運のお守り" to "装飾品：首", "韋駄天ブーツ" to "装飾品：足", "水蜘蛛のサンダル" to "装飾品：足", "見守りのサンダル" to "装飾品：足", "テンペスト" to "〈ガン〉A", "ボーンベスト" to "〈非金属鎧〉A",
            "獣除けの蝋燭" to "冒険道具類", "ピアシング" to "〈ソード〉S／〈投擲〉S", "スマルティエの聴音器" to "装飾品：耳", "気になる案山子Ⅱ" to "冒険道具類", "ハチェット" to "〈アックス〉S／〈投擲〉S", "テムスガルドのチェインボール" to "〈フレイル〉A／〈投擲〉A"
        )),
        // C (3pt, p.63)
        TreasureDropTableSpec("C", 3, true, listOf(
            "ファインレザー" to "〈非金属鎧〉S", "警戒の石" to "冒険道具類", "アームフッカー" to "〈アックス〉A", "精密ツールセット" to "冒険者技能用アイテム", "ステーブルサイト" to "冒険道具類", "悪寒のウィッグ" to "装飾品：頭",
            "スコーピオンテイル" to "〈フレイル〉A", "チェカン" to "〈ウォーハンマー〉S", "リュンクスベスト" to "〈非金属鎧〉S", "ドラゴンスレイヤー" to "〈ソード〉A", "うっかり者のタグ" to "冒険道具類", "スポッタードール" to "装飾品：耳",
            "土踏まず" to "装飾品：足", "目覚ましのドラ" to "冒険道具類", "弾き玉" to "冒険道具類(消耗品)", "ホプライトシールド" to "〈盾〉S", "ブリットルマイティ" to "〈盾〉B", "アンチマジックポーション" to "ポーション",
            "夢幻の薬" to "ポーション", "リペアテープⅢ" to "修理具", "永久氷片" to "冒険道具類", "とんがり帽子" to "装飾品：頭", "ナイトゴーグル" to "装飾品：顔", "通話のピアスホルダー" to "装飾品：耳",
            "水晶の首飾り" to "装飾品：首", "光のアミュレット" to "装飾品：首", "綺羅星のインパネス" to "装飾品：背中", "リトルウィング" to "装飾品：背中", "ブラックベルト" to "装飾品：腰", "黄金の拍車" to "装飾品：足",
            "ミスリルフィンガー" to "〈格闘〉S", "悪魔の血晶盤" to "冒険道具類", "ダブルイール" to "〈フレイル〉S", "グレートパリー" to "〈盾〉A", "イフリートの髭" to "〈スタッフ〉B", "蝙蝠の耳飾り" to "装飾品：耳"
        )),
        // D (4pt, p.63)
        TreasureDropTableSpec("D", 4, true, listOf(
            "サーマルマント" to "装飾品：背中", "ロングバレル" to "〈ガン〉A", "タイガーバンド" to "〈非金属鎧〉S", "アザガイ" to "〈投擲〉S", "ブリガンディ" to "〈金属鎧〉A", "ゴーツフット" to "〈クロスボウ〉S",
            "アクセルブローグ" to "〈格闘〉S", "マジックコスメ" to "冒険道具類", "魔力感知の角" to "冒険道具類", "ひらめき眼鏡" to "装飾品：顔", "ホーリーパロット" to "装飾品：頭", "ミニマムアーマー*" to "冒険者技能用アイテム",
            "測量のワンド" to "冒険者技能用アイテム", "リフレクターシールド" to "〈盾〉A", "エッジドアーム" to "〈格闘〉S", "マイナーカースレベリオン" to "装飾品：首", "スマルティエのアンクルスリーブ" to "装飾品：足", "ドラゴンスケイル" to "〈非金属鎧〉S",
            "魔晶石(15点)" to "冒険者技能用アイテム", "不敵の仮面" to "装飾品：顔", "ブレードスカート" to "装飾品：腰", "エクセレントレイピア" to "〈ソード〉S", "ミスリルシールド" to "〈盾〉S", "テムスガルドのチェインハンマー" to "〈フレイル〉A／〈投擲〉A",
            "ボルツスウォーム" to "〈クロスボウ〉S", "グランドパートナー" to "〈盾〉S", "悩ましサイン" to "冒険道具類", "スコルピオ" to "〈クロスボウ〉S", "陽光の魔符(+3)" to "冒険道具類(消耗品)", "月光の魔符(+3)" to "冒険道具類(消耗品)",
            "通辞の耳飾り" to "装飾品：耳", "ウェポンホルダー改" to "装飾品：背中", "雫のブレスレット" to "装飾品：手", "信念のリング" to "装飾品：手", "レインボーリング" to "装飾品：手", "覇者のバックル" to "装飾品：腰"
        )),
        // E (6pt, p.64)
        TreasureDropTableSpec("E", 6, true, listOf(
            "サイレントシューズ" to "装飾品：足", "ディスプレーサー・ガジェット" to "装飾品：任意", "ミスリルダート" to "〈投擲〉S", "ジェイルインパクト" to "〈フレイル〉S", "スナイパー" to "〈ボウ〉S", "マナカートリッジX" to "冒険道具類",
            "フランチェスカ" to "〈投擲〉S", "守りの聖水(9レベル)" to "冒険道具類(消耗品)", "コニングシャフト" to "〈アックス〉S", "絆の月光の魔符(+3)" to "冒険道具類(消耗品)", "絆の陽光の魔符(+3)" to "冒険道具類(消耗品)", "スマルティエのヘッドバンド" to "装飾品：頭",
            "水飲み鳥のマスク" to "装飾品：顔", "熊の爪" to "装飾品：首", "ペンギンマント" to "装飾品：背中", "スマルティエの武道帯" to "装飾品：腰", "ミモレの布鎧" to "〈非金属鎧〉B", "ミスリルチェイン" to "〈金属鎧〉S",
            "バルザーの魔光盾" to "〈盾〉B", "コート・オブ・プレート" to "〈金属鎧〉A", "デスペアー" to "〈クロスボウ〉S", "大悪魔の血晶盤" to "冒険道具類", "石人の耳飾り" to "装飾品：耳", "マナスタッフ" to "〈スタッフ〉A",
            "ホロウハンマー" to "〈メイス〉B", "リーチスタッフ" to "〈スタッフ〉A", "ミスリルシューズ" to "〈格闘〉S", "テムスガルドのライトドック" to "〈盾〉A", "機械仕掛けの指" to "冒険者技能用アイテム", "逃さずの眼鏡" to "装飾品：顔",
            "ミスリルメイス" to "〈メイス〉S", "ビーストバスター" to "〈クロスボウ〉B", "ブレードキラー" to "〈盾〉S", "ラル＝ヴェイネの金鎖" to "装飾品：耳", "スマルティエの銀鈴" to "装飾品：首", "ミスリルソード" to "〈ソード〉S"
        )),
        // F (8pt, p.64)
        TreasureDropTableSpec("F", 8, true, listOf(
            "バトルメイジスタッフ" to "〈スタッフ〉B", "ウィークネス・リピーラー" to "〈ソード〉B", "ボールドアサーター" to "〈ボウ〉B", "気になる案山子Ⅲ" to "冒険道具類", "バランストペンジュラム" to "〈フレイル〉B", "炎嵐の盾" to "〈盾〉B",
            "ミスリルスピア" to "〈スピア〉S", "クレイモア" to "〈ソード〉S", "ミスリルアックス" to "〈アックス〉S", "パレットシャワー" to "〈ガン〉S", "テムスガルドのヘビードック" to "〈盾〉A", "魔晶石(20点)" to "冒険者技能用アイテム",
            "セービングマント" to "装飾品：背中", "大きな手袋" to "装飾品：手", "フォートレス" to "〈金属鎧〉A", "ヘビーランス" to "〈スピア〉S", "インテリアニマルサック" to "装飾品：背中", "レインボースピア" to "〈スピア〉B",
            "携帯神殿" to "冒険者技能用アイテム", "バリスタ" to "〈クロスボウ〉S", "楽素のリュート" to "特殊楽器", "ケアフルオートルーター" to "冒険道具類", "狩人の目" to "装飾品：顔", "コンポジットボウ" to "〈ボウ〉S",
            "アンチドーテポーションⅢ" to "ポーション", "キュアストーンポーションⅢ" to "ポーション", "解毒スプーン" to "冒険道具類", "妖精のランタン" to "冒険道具類", "聖王の冠" to "装飾品：頭", "奇跡の首飾り" to "装飾品：首",
            "幸運の羽" to "装飾品：足", "マナリング" to "装飾品：手", "勇者の証" to "装飾品：任意", "軽業のブーツ" to "装飾品：足", "ベク・ド・フォコン" to "〈ウォーハンマー〉S", "バルザーの魔壮鎧" to "〈金属鎧〉B"
        )),
        // G (10pt, p.65, 1~3 / 4~6 x 6)
        TreasureDropTableSpec("G", 10, false, listOf(
            "風切りのサーコート" to "〈非金属鎧〉A", "ギルデッドサバトン" to "〈格闘〉S", "死人の耳飾り" to "装飾品：耳", "トロールバスター" to "〈メイス〉S", "フルメタルアーマー" to "〈金属鎧〉S", "軽業のブーツ" to "装飾品：足",
            "黄金のマトック" to "〈ウォーハンマー〉B", "ミモレの上質布鎧" to "〈非金属鎧〉A", "叡智のとんがり帽子" to "装飾品：頭", "スマルティエのアイガード" to "装飾品：顔", "相互フォローの耳飾り" to "装飾品：耳", "クーゼ" to "〈アックス〉S"
        )),
        // H (12pt, p.65)
        TreasureDropTableSpec("H", 12, false, listOf(
            "不撓のバックル" to "装飾品：腰", "タイタンフレイル" to "〈フレイル〉S", "ドントレシアの堅忍鎧" to "〈金属鎧〉B", "狂戦士の剣" to "〈ソード〉B", "テムスガルドのチェインスター" to "〈フレイル〉S／〈投擲〉S", "浄化の聖印" to "冒険者技能用アイテム",
            "センチネル" to "〈ソード〉S", "ブラッドランサム" to "〈ボウ〉A", "支配の杖" to "〈スタッフ〉B", "ランカスター" to "〈ガン〉S", "デストロイヤー" to "〈ソード〉A", "デーモンスレッシャー" to "〈フレイル〉S"
        )),
        // I (16pt, p.65)
        TreasureDropTableSpec("I", 16, false, listOf(
            "ラル＝ヴェイネの肩掛け" to "装飾品：背中", "ショッキングハンマー" to "〈ウォーハンマー〉A", "バルザーの魔封剣" to "〈ソード〉A", "フィスタロッサム" to "特殊楽器／〈スタッフ〉A", "アンティアーティフィシャル" to "〈メイス〉A", "ミューズのホルン" to "特殊楽器",
            "カルネージ" to "〈ガン〉S", "マナカートリッジXX" to "冒険道具類", "ウォーメイジスタッフ" to "〈スタッフ〉A", "千変万化の衣" to "衣類", "スカベンジャーの帽子" to "装飾品：頭", "空間固定の棒" to "冒険道具類"
        )),
        // J (20pt, p.65)
        TreasureDropTableSpec("J", 20, false, listOf(
            "タートルシェル" to "〈盾〉S", "マテリアルカードSS*1" to "冒険者技能用アイテム", "テムスガルドのチェイングローブ" to "〈フレイル〉S／〈投擲〉S", "ハネムーンカーペット：静" to "冒険道具類", "ハネムーンカーペット：動" to "冒険道具類", "カトレアの花冠" to "装飾品：頭",
            "女神のヴェール" to "装飾品：頭", "ラル＝ヴェイネの観察鏡" to "装飾品：顔", "通話のピアス" to "装飾品：耳", "怪盗の足" to "装飾品：足", "一角獣の角" to "冒険道具類(消耗品)", "ソーサラースタッフ" to "〈スタッフ〉S"
        )),
        // K (25pt, p.65)
        TreasureDropTableSpec("K", 25, false, listOf(
            "ブラックロッド" to "〈スタッフ〉S", "ミスリルプレート" to "〈金属鎧〉S", "コンバットメイド／バトラースーツ" to "〈非金属鎧〉B", "ミモレの極上布鎧" to "〈非金属鎧〉S", "操りの腕輪" to "装飾品：手", "差配の宝冠" to "装飾品：頭",
            "ラル＝ヴェイネの魔宝帯" to "装飾品：首", "スマルティエの風切り布" to "装飾品：背中", "ラル＝ヴェイネの練魔帯" to "装飾品：腰", "デスサイズ" to "〈アックス〉S", "ドントレシアの堅忍大鎧" to "〈金属鎧〉A", "ラル＝ヴェイネのダウンルッカー" to "装飾品：足"
        )),
        // L (40pt, p.65)
        TreasureDropTableSpec("L", 40, false, listOf(
            "ブラッドスクイーズ|アヴェンジャーボウ" to "〈ボウ〉S", "マナコート|マナコートプラス" to "〈非金属鎧〉B", "パワードプレーツ|ドントレシアの堅忍甲冑" to "〈金属鎧〉S", "トータルリフレクター" to "〈盾〉S", "正しき信念のリング" to "装飾品：手", "首切り刀" to "〈ソード〉S",
            "グリーンベルト" to "装飾品：腰", "カーメンキャッパー|ハートトラッカー" to "〈メイス〉S or 〈ウォーハンマー〉S", "カースレベリオン" to "装飾品：首", "ラル＝ヴェイネのマナリング" to "装飾品：手", "竜牙の矢" to "〈矢弾〉", "ラル＝ヴェイネの羽冠" to "装飾品：頭"
        ))
    )

    data class RolledTreasureResult(
        val tableCode: String,
        val rollText: String,
        val resolvedItemName: String,
        val quantity: Int,
        val categoryLabel: String
    )

    fun rollTreasureTable(tableCodeRaw: String): RolledTreasureResult {
        val actualCode = if (tableCodeRaw == "A") {
            if (Random.nextInt(1, 7) <= 3) "A1" else "A2"
        } else tableCodeRaw
        val spec = TREASURE_DROP_TABLES.firstOrNull { it.code == actualCode } ?: TREASURE_DROP_TABLES.first()
        val d1 = Random.nextInt(1, 7)
        val d2 = Random.nextInt(1, 7)
        val idx = if (spec.is2d36Table) {
            (d1 - 1) * 6 + (d2 - 1)
        } else {
            val half = if (d1 <= 3) 0 else 1
            half * 6 + (d2 - 1)
        }
        val (rawName, catLbl) = spec.entries[idx]
        var qty = 1
        val colors = listOf("赤", "緑", "黒", "白", "金")
        val resolved = when {
            rawName.contains("|") -> rawName.split("|").random()
            rawName == "スマルティエの増強の腕輪*" -> listOf("スマルティエの宗匠の腕輪", "スマルティエの疾風の腕輪", "スマルティエの怪力の腕輪", "スマルティエの叡智の腕輪").random()
            rawName == "能力増強の腕輪*" -> listOf("宗匠の腕輪", "疾風の腕輪", "怪力の腕輪", "叡智の腕輪").random()
            rawName == "ウォーターバルーン*1d" -> { qty = Random.nextInt(1, 7); "ウォーターバルーン" }
            rawName == "マテリアルカードA*10" -> { qty = 10; "マテリアルカード【${colors.random()}・A】" }
            rawName == "マテリアルカードS*1" -> "マテリアルカード【${colors.random()}・S】"
            rawName == "マテリアルカードSS*1" -> "マテリアルカード【${colors.random()}・SS】"
            rawName == "ミニマムアーマー*" -> if (Random.nextInt(1, 7) <= 3) "ミニマムアーマー(+3)" else "ミニマムアーマー(+6)"
            rawName == "ウィークネス・リピーラー" -> "ウィークネスリピーラー"
            else -> rawName
        }
        return RolledTreasureResult(
            tableCode = spec.code,
            rollText = "表${spec.code}[$d1,$d2]",
            resolvedItemName = resolved,
            quantity = qty,
            categoryLabel = catLbl
        )
    }

    /**
     * 獲得したトレジャーアイテムをマスタDBから検索して指定PCの所持品(または武器/防具)へ自動付与
     */
    fun grantRolledTreasureToPc(context: Context, db: Sw25Database, sheet: CharacterSheet, res: RolledTreasureResult): String {
        val cleanSearch = res.resolvedItemName.substringBefore("(").trim()
        val masterWeapon = db.searchWeapons(query = cleanSearch).firstOrNull { it.name == res.resolvedItemName }
            ?: db.searchWeapons(query = cleanSearch).firstOrNull()
        val masterArmor = if (masterWeapon == null) {
            db.searchArmors(query = cleanSearch).firstOrNull { it.name == res.resolvedItemName }
                ?: db.searchArmors(query = cleanSearch).firstOrNull()
        } else null
        val catalogItems = db.loadShopCatalogItems()
        val masterItem = catalogItems.firstOrNull { it.name == res.resolvedItemName }
            ?: catalogItems.firstOrNull { it.name.contains(cleanSearch) }

        val updatedInv = sheet.ownedInventory.toMutableList()
        val itemId = masterItem?.id ?: masterWeapon?.id ?: masterArmor?.id ?: "et_treasure_${res.resolvedItemName.hashCode()}"
        val kind = when {
            masterWeapon != null -> "weapon"
            masterArmor != null -> if (masterArmor.displayCategory == "盾") "shield" else "armor"
            masterItem != null -> masterItem.kind
            else -> "gear"
        }
        val subJa = masterItem?.subCategoryJa ?: masterWeapon?.displayCategory ?: masterArmor?.displayCategory ?: res.categoryLabel
        val basePrice = masterItem?.basePrice ?: masterWeapon?.price ?: masterArmor?.price ?: 1000

        val existIdx = updatedInv.indexOfFirst { it.name == res.resolvedItemName }
        if (existIdx >= 0) {
            val cur = updatedInv[existIdx]
            updatedInv[existIdx] = cur.copy(quantity = cur.quantity + res.quantity)
        } else {
            updatedInv.add(
                OwnedItemEntry(
                    itemId = itemId,
                    name = res.resolvedItemName,
                    kind = kind,
                    subCategory = subJa,
                    unitPrice = basePrice,
                    quantity = res.quantity
                )
            )
        }
        CharacterRepository.upsert(context, sheet.copy(ownedInventory = updatedInv))
        return "🎁 ${res.rollText} ⇒ 〈${res.resolvedItemName}〉×${res.quantity}（${res.categoryLabel} / ${basePrice}G相当）を ${sheet.characterName} の所持品に追加！"
    }

    // =========================================================================
    // 4. 冒険の合間に〜冒険者たちの日常（日常のイベント表 ET p.66〜67）
    // =========================================================================
    data class DailyLifeEvent(
        val d1: Int,
        val d2: Int,
        val title: String,
        val description: String,
        val goldFormulaKind: String = "" // "" | "contest" | "entertainer" | "banquet" | "part_time" | "donate" | "gamble" | "goods"
    )

    val DAILY_LIFE_EVENTS_36: List<DailyLifeEvent> = listOf(
        DailyLifeEvent(1, 1, "お祭りがあった", "規模はどうあれ、街で何らかのお祭りがあり、それを楽しんだ。"),
        DailyLifeEvent(1, 2, "結婚式に参列", "家族や友人などの結婚式があり、祝福して参列した。"),
        DailyLifeEvent(1, 3, "授賞式に出席した", "自身あるいは親戚や知人が何らかの賞を受け、その授賞式に出席した。"),
        DailyLifeEvent(1, 4, "コンテストに参加した", "何らかのコンテストに参加！［1d=6で 冒険者Lv×50G の賞金獲得］", "contest"),
        DailyLifeEvent(1, 5, "掘り出し物を探し回っていた", "さまざまな店を回って掘り出し物を探索（1万G以下の任意アイテム1つを1割引で購入できる機会を得た）。"),
        DailyLifeEvent(1, 6, "ノミの市に出品", "不要になった品物をフリーマーケットに出品（任意アイテム1つを基本価格の8割で売却できる機会を得た）。"),
        DailyLifeEvent(2, 1, "街角でぶつかった", "街角で誰かにぶつかってしまう。新しい出会いか、あからさまに剣呑な人物だったかも。"),
        DailyLifeEvent(2, 2, "お気に入りの芸人を見つけた", "大道芸人が気に入って拍手喝采！推しの笑顔は尊い。［冒険者Lv×50G 支出］", "entertainer"),
        DailyLifeEvent(2, 3, "冒険作家のストーキング", "冒険記を書きたいと志した作家に一日付きまとわれ取材された。"),
        DailyLifeEvent(2, 4, "喧嘩するほど仲がいい", "同じギルドの冒険者と些細なことから大喧嘩。仲直りのきっかけは？"),
        DailyLifeEvent(2, 5, "旧友が訪ねてきた", "永らく会っていなかった古い友人がひょっこり訪ねてきて懐かしく語り合った。"),
        DailyLifeEvent(2, 6, "親しい人が引っ越した", "家族か友人か、親しく付き合っていた人が突然引っ越してしまった。"),
        DailyLifeEvent(3, 1, "宴会！ 宴会！ 宴会！", "憂さを晴らすにはこれに限る！連日飲めや歌えの大騒ぎ。［冒険者Lv×100G 支出］", "banquet"),
        DailyLifeEvent(3, 2, "野良猫に餌付け", "かわいい野良猫を見つけてエサをやった（1dで4〜6なら大いに懐かれる！）。"),
        DailyLifeEvent(3, 3, "思索にふけった", "静かな時間を得て、ゆっくりと哲学やこれからの旅路に思いを馳せた。"),
        DailyLifeEvent(3, 4, "アルバイトに励んだ", "仕事をしていないと落ち着かずアルバイトに精を出した！［冒険者Lv×10×2d G の収入］", "part_time"),
        DailyLifeEvent(3, 5, "子供に付き合った", "知人の子か路地で出会った幼い子供たちの良き遊び相手となった。"),
        DailyLifeEvent(3, 6, "寄付をした", "物乞いに恵んだのか孤児院に寄付したのか、善意の寄付を行った。［10G 寄付］", "donate"),
        DailyLifeEvent(4, 1, "炊き出しボランティア", "神殿の炊き出しボランティアに参加し、みんなの笑顔に癒やされた。"),
        DailyLifeEvent(4, 2, "廃屋解体のお手伝い", "ご近所の廃屋の解体作業をお手伝い。ちょっとした宝探し気分を味わった。"),
        DailyLifeEvent(4, 3, "大雨に降られた", "予想外の大雨に降られ、ずぶ濡れ鼠になってしまった。"),
        DailyLifeEvent(4, 4, "派手に転んだ", "靴紐に躓いてすってんころりん！大きな怪我がなかったのは幸いだった。"),
        DailyLifeEvent(4, 5, "体調不良で寝込んだ", "発熱か頭痛か腹痛か、しばらくベッドで休養することになった。"),
        DailyLifeEvent(4, 6, "趣味を満喫", "オフの時間をたっぷり使って自分の趣味を満喫した！"),
        DailyLifeEvent(5, 1, "読書三昧だった", "ひたすら読書に没頭し、新しい知識や気になる物語の続きを楽しんだ。"),
        DailyLifeEvent(5, 2, "賭け事に手を出した", "賭博場に通った！［収支: 冒険者Lv×20×(1d-4) G］", "gamble"),
        DailyLifeEvent(5, 3, "絵を描いた", "趣味の油絵やスケッチに挑戦した。出来映えはどうだったかな？"),
        DailyLifeEvent(5, 4, "凝った料理に挑戦してみた", "手間と時間をたっぷりかけてこだわりの料理を作り仲間に振る舞った。"),
        DailyLifeEvent(5, 5, "このパズルは難しい", "気楽に取りかかった知恵の輪やパズルが意外と難問で夢中になった。"),
        DailyLifeEvent(5, 6, "筋トレに励んだ", "冒険を支えるのは筋肉だ！日々の鍛錬に汗を流した。"),
        DailyLifeEvent(6, 1, "新しい手品を覚えた", "隠し芸の幅が広がった。いつか旅先で役に立つだろう。"),
        DailyLifeEvent(6, 2, "グッズを集めていた", "趣味のコレクションを買いあさった！［冒険者Lv×50G 支出］", "goods"),
        DailyLifeEvent(6, 3, "海に出ていた", "砂浜で遊んだか釣りを楽しんだか、潮風を満喫した。"),
        DailyLifeEvent(6, 4, "山に登ってきた", "そこに山があるから！山頂の空気を胸いっぱいに吸い込んだ。"),
        DailyLifeEvent(6, 5, "魔動バイクを乗り回した", "愛車やレンタルバイクでたっぷりと風を感じてきた。"),
        DailyLifeEvent(6, 6, "演し物を鑑賞した", "演劇、歌劇、サーカスなどの興行を鑑賞して感性を磨いた。")
    )

    enum class DailyEventTableKind(val titleJa: String, val shortTag: String) {
        ET_GENERIC("汎用・日常のイベント表（ET p.66〜67）", "ET日常"),
        KINGSFALL("キングスフォールでの日常のイベント表（KF p.86〜87）", "KF日常")
    }

    // 『鉄道の都キングスフォール』p.86〜87「キングスフォールでの日常のイベント表」（d66全36種）
    val KINGSFALL_DAILY_LIFE_EVENTS_36: List<DailyLifeEvent> = listOf(
        DailyLifeEvent(1, 1, "魔動列車と競走", "環城線の1駅区間で、5分先に出発して魔動列車より先に次の駅へ着けるか競走した（仲間と賭けをしてもよい）。"),
        DailyLifeEvent(1, 2, "鉄道警察からの依頼", "鉄道警察（鉄警）に招かれ、冒険者の実戦知識をレクチャーして大いに喜ばれた。"),
        DailyLifeEvent(1, 3, "脱線車両を押して", "引き込み線で脱線した古い車両を、通りすがりの市民たちと力を合わせて押し戻した。"),
        DailyLifeEvent(1, 4, "選挙に参加", "「鉄の代議」臨時代議員選挙の会場で、熱気あふれる聴衆の人員整理を手伝った。"),
        DailyLifeEvent(1, 5, "環城線のご案内 1", "巨大なグランドターミナル駅構内で迷っていた老人を目的地まで同行案内した。"),
        DailyLifeEvent(1, 6, "環城線のご案内 2", "内回りと外回りの反対列車ですれ違った男女を引き合わせるため駅間を奔走した。"),
        DailyLifeEvent(2, 1, "数を数える簡単なお仕事", "駅の利用客数を数える交通量調査のアルバイトに参加した。［冒険者Lv×10G 獲得］", "kf_survey_job"),
        DailyLifeEvent(2, 2, "ホームの転落にご注意", "ホームから線路へ転落した酔っ払いを間一髪で救出し、駅員と乗客から拍手を浴びた。"),
        DailyLifeEvent(2, 3, "よくある列車事故？ 1", "脱線した家畜運搬列車から逃げ出した羊や家畜たちを追い回して回収した。"),
        DailyLifeEvent(2, 4, "よくある列車事故？ 2", "鉄道ギルドからの賠償金を目当てにした不器用な当たり屋騒動に出くわした。"),
        DailyLifeEvent(2, 5, "水も滴る冒険者", "整備中の魔動列車の洗浄水を頭からかぶってしまい、地元住民に立ち位置を説教された。"),
        DailyLifeEvent(2, 6, "降られても安心", "急な通り雨に降られたが、駅の「忘れ物傘の無料貸出サービス」に助けられた。"),
        DailyLifeEvent(3, 1, "わたしは即興モデル", "トライネヤの服飾デザイナーにスカウトされ、新機軸衣装の即興ファッションモデルを務めた。"),
        DailyLifeEvent(3, 2, "最新モードのお買い物", "都の最新トレンドを取り入れてイメージチェンジ！［冒険者Lv×10G 支出］", "kf_fashion_buy"),
        DailyLifeEvent(3, 3, "次の冒険への準備", "鉄鋼の都の充実した工房街で、武具や道具の入念なメンテナンスを行った。"),
        DailyLifeEvent(3, 4, "留学？ 出向？", "名門バイロン学園で実戦経験の臨時講師を務めるか、魔動工学の特別講義を聴講した。"),
        DailyLifeEvent(3, 5, "裁判の傍聴", "グランドターミナル駅上層で開かれた陪審裁判を傍聴し、共和国の法と弁論に触れた。"),
        DailyLifeEvent(3, 6, "博物館の特設展示", "大陸各地から集まる物流都市ならではの珍しい特設展示を見学した。"),
        DailyLifeEvent(4, 1, "冒険者ギルドの修繕", "所属する冒険者ギルド支部の扉や床の建てつけ修繕を手伝い、支部長に感謝された。"),
        DailyLifeEvent(4, 2, "中央平和公園の演説会", "休日の公園で開かれた市民意見交換会に参加し、現役冒険者としてコメントを求められた。"),
        DailyLifeEvent(4, 3, "アリスデールファンクラブ会合", "“幼き元老”アリス・アリスデールを応援する熱狂的な会合に巻き込まれ一昼夜を過ごした。"),
        DailyLifeEvent(4, 4, "うちのネコ知りませんか", "駅の遺失物取扱所から逃げ出した飼い猫の大捕物騒動を目撃した。"),
        DailyLifeEvent(4, 5, "自分と駅ですれ違う 1", "人混みの駅で自分と瓜二つの他人と出会い、意気投合して一緒に食事を楽しんだ。"),
        DailyLifeEvent(4, 6, "自分と駅ですれ違う 2", "人混みのホームで自分そっくりの人物を見かけたが、雑踏の中へ見失ってしまった。"),
        DailyLifeEvent(5, 1, "引ったくりに遭遇！", "駅構内で引ったくり犯を取り押さえ、被害者から謝礼を受け取った！［1d×10G 獲得］", "kf_catch_thief"),
        DailyLifeEvent(5, 2, "スリに遭遇！", "混雑する切符売り場で移動用の小銭入れを掏られてしまった……。［1d×10G 損失］", "kf_pickpocket"),
        DailyLifeEvent(5, 3, "スラムの子供たち", "外縁スラムの子供たちにちょっとした食べ物や小銭を分けてやった。［1d×10G（10〜50G）支出］", "kf_slum_kids"),
        DailyLifeEvent(5, 4, "子供のおもちゃ", "駅のベンチで、どこかで聞き覚えのある名前が書かれた魔動列車のミニチュアを拾い届けた。"),
        DailyLifeEvent(5, 5, "食べ道楽／クレープ編", "駅前で人気のクレープ〈カルディアの恩寵〉や香辛料通りのケバブラップを食べ比べた。"),
        DailyLifeEvent(5, 6, "食べ道楽／駅弁編", "環城線各駅の名物駅弁と土産を満喫した！［おみやげ代 10G×個数 支出］", "kf_ekiben"),
        DailyLifeEvent(6, 1, "車窓を堪能していた", "環城線の魔動列車に揺られ、移り変わる街並みの車窓を眺めて良い気分転換になった。"),
        DailyLifeEvent(6, 2, "楽団列車", "客車1両を貸し切った楽団の移動リサイタルに同乗し、蒸気音と音楽の調和を満喫した。"),
        DailyLifeEvent(6, 3, "魔動列車の魅力", "駅のホームで熱狂的な鉄道マニアに捕まり、列車が一番セクシーに見える角度を力説された。"),
        DailyLifeEvent(6, 4, "後世に残る壁画？", "城壁の一角に、一夜にして描かれた芸術的な巨大壁画を目撃した。"),
        DailyLifeEvent(6, 5, "海を見ていた", "グロッソ港の双灯台の下から、スィーク海の水平線と行き交う魔動船を静かに眺めた。"),
        DailyLifeEvent(6, 6, "海釣り体験会", "グロッソ港の海釣り1日体験会に参加し、釣り上げた魚を船上で塩焼きにして味わった。")
    )

    // 『鉄道の都キングスフォール』p.88「キングスフォール経歴表A・B」（各36種）
    val KINGSFALL_EXPERIENCE_A_36: List<Pair<String, String>> = listOf(
        "1-1" to "“鉄鋼総裁”ゴーティエと握手したことがある",
        "1-2" to "環城線を丸一日乗り続けたことがある",
        "1-3" to "グランドターミナル駅の中で迷子になった",
        "1-4" to "魔動列車の連結器を外す手伝いをしたことがある",
        "1-5" to "鉄道警察（鉄警）に表彰された、あるいは職務質問された",
        "1-6" to "バイロン学園の試験を受けた（合否は任意）",
        "2-1" to "百貨店〈グランマール〉で迷子センターのお世話になった",
        "2-2" to "高級ホテル〈グラン・フィアンナ〉の天空プールに憧れている",
        "2-3" to "国会議事堂ツアーの抽選に当たったことがある",
        "2-4" to "カジノ〈ハニーバッジャー〉で大勝ち（または大負け）した",
        "2-5" to "グロッソ港の魚河岸で競りの声を真似て怒られた",
        "2-6" to "昼限定のアラ塩スープのために早朝から並んだ",
        "3-1" to "高塔レストラン〈スィークのもてなし〉のラック列車に乗った",
        "3-2" to "ハルーラの双灯台から夜の海を眺めて誓いを立てた",
        "3-3" to "石火消防隊の消火活動に巻き込まれたことがある",
        "3-4" to "“香辛料と油の道”の激辛料理で火を噴いた",
        "3-5" to "ホルン駅の〈ピックオブデドロンド〉を拝んだことがある",
        "3-6" to "円五百教の信者と一緒に環城線を何周もした",
        "4-1" to "トライネヤの春覧祭でランウェイを歩いた（または裏方をした）",
        "4-2" to "アリガ・コアルコ記念館の3階迷路から出られなくなった",
        "4-3" to "クローシェンデ劇場の舞台に感動して涙した",
        "4-4" to "モルタネ工房の録音魔動機に自分の声を吹き込んだことがある",
        "4-5" to "雨の日に水分発色顔料の壁画や雨具を見て驚いた",
        "4-6" to "アウンガルテン遺跡群の浅層で道に迷いかけた",
        "5-1" to "学究院の七不思議“蒼白い扉”を目撃した気がする",
        "5-2" to "“学びの道”で教授の奇妙な実験に付き合わされた",
        "5-3" to "ザルファー戦車祭で青組か赤組の戦車を全力で押した",
        "5-4" to "戦車祭の勝敗のせいで最寄り駅に列車が止まらなくなり困った",
        "5-5" to "ゾルウォンド（屑鉄町）のスクラップ山から宝物を見つけた",
        "5-6" to "カルメンテの高炉の熱気で髪や服を焦がしたことがある",
        "6-1" to "中央平和公園の天誅祭でザークルセス人形を叩いた",
        "6-2" to "移動式ギルド支部〈鋼の水牛号〉で依頼を受けたことがある",
        "6-3" to "サウスロンド駅で妖精ムリアンの駅員に切符を切ってもらった",
        "6-4" to "幼き元老アリス・アリスデールを間近で見たことがある",
        "6-5" to "自分の名前やイニシャルが彫られた古い切符を持っている",
        "6-6" to "聖婚祭にパートナー（あるいは友人）と出席したことがある"
    )

    val KINGSFALL_EXPERIENCE_B_36: List<Pair<String, String>> = listOf(
        "1-1" to "大鉄道祭で蒸気機関車の神輿を担いだことがある",
        "1-2" to "蒸気機関の汽笛の音を聞くと実家のような安心感を覚える",
        "1-3" to "鉄道卿13家のいずれかに恩義（または因縁）がある",
        "1-4" to "代議員選挙の応援演説でサクラの拍手バイトをした",
        "1-5" to "駅の遺失物取扱所に自分の荷物を預けっぱなしにした過去がある",
        "1-6" to "喫茶〈小鳥のさえずり〉の常連客に顔を覚えられている",
        "2-1" to "〈カルディアの恩寵〉のクレープ全種類制覇を目指している",
        "2-2" to "ストラスフォード大鉄堂の歯車装飾に見惚れて遅刻した",
        "2-3" to "魔動機ギルドの試作品暴走騒ぎに居合わせた",
        "2-4" to "酒場〈月と錨亭〉の魚醤“月の雫”が隠し味の料理が得意",
        "2-5" to "ライザン造船所で進水式の紙テープを投げたことがある",
        "2-6" to "ドワーフ料理〈火炎の隠れ家〉の火酒で記憶を飛ばした",
        "3-1" to "闇ギルド〈日没の側線〉の勧誘を断った（または撃退した）",
        "3-2" to "外縁スラムの子供たちにパンや小銭を分けたことがある",
        "3-3" to "〈蜘蛛の巣団〉のチンピラと路地裏で睨み合った",
        "3-4" to "〈ベクトゥマ食堂〉の羊肉串焼きの匂いにつられて財布が軽くなった",
        "3-5" to "〈智恵の鍵〉併設の格安アパートに住んでいた（または友人がいた）",
        "3-6" to "〈深淵の浄火〉でアンデッド対策の講話を聞いた",
        "4-1" to "ナリズ岩礁で潮干狩りや磯釣りをしたことがある",
        "4-2" to "サシャ職人街の職人に道具を直してもらった",
        "4-3" to "ファイラーニ森林公園で昼寝をして終電を逃しかけた",
        "4-4" to "マトックブッチャー駅で羊肉料理の大食い勝負に挑んだ",
        "4-5" to "時刻表（スジ）を読むのが意外と好きだ",
        "4-6" to "鉄道員用の懐中時計を大切に持っている",
        "5-1" to "魔動列車の屋根の上を走ってみたいと密かに思っている",
        "5-2" to "ホームの反対側にいた運命的な誰かと目が合ったまま列車が出発した",
        "5-3" to "駅弁の掛け紙や記念切符をコレクションしていた時期がある",
        "5-4" to "雨のキングスフォールの石畳と蒸気煙の匂いが好きだ",
        "5-5" to "廃線跡や地下トンネルを見ると冒険心が疼く",
        "5-6" to "いつか自分専用の一等貸切列車を走らせるのが夢だ",
        "6-1" to "鉄道事故から乗客や動物を助け出した経験がある",
        "6-2" to "鍛冶場や機関室の油の匂いを嗅ぐと落ち着く",
        "6-3" to "新聞の三面記事に「謎の協力者」として小さく載ったことがある",
        "6-4" to "キングスフォールの複雑な乗り換え案内を完璧に暗記している",
        "6-5" to "旅立つ友人をグランドターミナル駅のホームで見送った",
        "6-6" to "線路の上（廃線）で眠ったことがある"
    )

    fun rollCyrekodeExperienceForPc(context: Context, pc: CharacterSheet, useTableB: Boolean): String {
        val db = Sw25Database.getInstance(context)
        val tableLabel = if (useTableB) "サイレックオード経歴表B" else "サイレックオード経歴表A"
        val d1 = Random.nextInt(1, 7)
        val d2 = Random.nextInt(1, 7)
        val key = "${d1}-${d2}"
        val rows = db.loadCreationRows("cyrekode_experience", tableLabel)
        val matchedText = rows.firstOrNull { it.rollKey == key }?.let { r ->
            try { org.json.JSONObject(r.entryJson).optString("text", "") } catch (_: Exception) { "" }
        }.orEmpty().ifBlank { "各星へのケーブルゴンドラは一通り乗っている" }
        val line = "[${tableLabel}(${key})] ${matchedText}"
        val nextHistory = (pc.sessionHistoryText + "\n" + line).trim()
        CharacterRepository.upsert(context, pc.copy(sessionHistoryText = nextHistory))
        return "🎲 ${tableLabel}（サイレックオード p.108）出目【${key}】\n『${matchedText}』\n\n（キャラクター履歴・メモへ追記しました）"
    }

    fun rollKingsfallExperienceForPc(context: Context, pc: CharacterSheet, useTableB: Boolean): String {
        val d1 = Random.nextInt(1, 7)
        val d2 = Random.nextInt(1, 7)
        val key = "${d1}-${d2}"
        val table = if (useTableB) KINGSFALL_EXPERIENCE_B_36 else KINGSFALL_EXPERIENCE_A_36
        val tableLabel = if (useTableB) "キングスフォール経歴表B" else "キングスフォール経歴表A"
        val text = table.firstOrNull { it.first == key }?.second ?: table.first().second
        val line = "[${tableLabel}(${key})] ${text}"
        val nextHistory = (pc.sessionHistoryText + "\n" + line).trim()
        CharacterRepository.upsert(context, pc.copy(sessionHistoryText = nextHistory))
        return "🎲 ${tableLabel}（KF p.88）出目【${key}】\n『${text}』\n\n（キャラクター履歴・メモへ追記しました）"
    }

    /**
     * 日常のイベント表（汎用ET p.66〜67 ／ キングスフォール編 KF p.86〜87）を1名のPCに実行する。
     * advanceCalendarHours > 0 の場合、ワールドカレンダーを指定時間（標準1日＝24時間）進め、旅ログにも記録する。
     */
    fun executeDailyLifeEventForPc(
        context: Context,
        pc: CharacterSheet,
        tableKind: DailyEventTableKind = DailyEventTableKind.ET_GENERIC,
        advanceCalendarHours: Int = 24
    ): String {
        val beforeCal = RaxiaWorldRepository.loadCalendar(context)
        val afterCal = if (advanceCalendarHours > 0) {
            RaxiaWorldRepository.advanceWorldHours(context, advanceCalendarHours)
        } else {
            beforeCal
        }

        val d1 = Random.nextInt(1, 7)
        val d2 = Random.nextInt(1, 7)
        val pool = when (tableKind) {
            DailyEventTableKind.ET_GENERIC -> DAILY_LIFE_EVENTS_36
            DailyEventTableKind.KINGSFALL -> KINGSFALL_DAILY_LIFE_EVENTS_36
        }
        val ev = pool.first { it.d1 == d1 && it.d2 == d2 }
        val lv = pc.adventurerLevel().coerceAtLeast(1)
        var goldDelta = 0
        var extraNote = ""
        when (ev.goldFormulaKind) {
            "contest" -> {
                val r = Random.nextInt(1, 7)
                if (r == 6) {
                    goldDelta = lv * 50
                    extraNote = "（1d=[6]優勝！賞金 +${goldDelta}G！）"
                } else {
                    extraNote = "（1d=[${r}]入賞ならず）"
                }
            }
            "entertainer" -> goldDelta = -(lv * 50)
            "banquet" -> goldDelta = -(lv * 100)
            "part_time" -> {
                val r = Random.nextInt(1, 7) + Random.nextInt(1, 7)
                goldDelta = lv * 10 * r
                extraNote = "（2d=[${r}] 収入 +${goldDelta}G！）"
            }
            "donate" -> goldDelta = -10
            "gamble" -> {
                val r = Random.nextInt(1, 7)
                goldDelta = lv * 20 * (r - 4)
                extraNote = "（1d=[${r}] 収支 ${if (goldDelta >= 0) "+${goldDelta}" else "${goldDelta}"}G）"
            }
            "goods" -> goldDelta = -(lv * 50)
            "kf_survey_job" -> {
                goldDelta = lv * 10
                extraNote = "（調査バイト報酬 +${goldDelta}G！）"
            }
            "kf_fashion_buy" -> {
                goldDelta = -(lv * 10)
                extraNote = "（衣装代 ${goldDelta}G）"
            }
            "kf_catch_thief" -> {
                val r = Random.nextInt(1, 7)
                goldDelta = r * 10
                extraNote = "（1d=[${r}] 謝礼 +${goldDelta}G！）"
            }
            "kf_pickpocket" -> {
                val r = Random.nextInt(1, 7)
                goldDelta = -(r * 10)
                extraNote = "（1d=[${r}] 被害 ${goldDelta}G）"
            }
            "kf_slum_kids" -> {
                val r = Random.nextInt(1, 6)
                goldDelta = -(r * 10)
                extraNote = "（子供たちへの援助 ${goldDelta}G）"
            }
            "kf_ekiben" -> {
                val r = Random.nextInt(1, 4)
                goldDelta = -(r * 10)
                extraNote = "（おみやげ${r}個 ${goldDelta}G）"
            }
        }
        if (tableKind == DailyEventTableKind.ET_GENERIC && ev.d1 == 3 && ev.d2 == 2) {
            val catRoll = Random.nextInt(1, 7)
            extraNote = if (catRoll >= 4) "（1d=[${catRoll}] 野良猫に大いに懐かれた！）" else "（1d=[${catRoll}] 猫は気まぐれに去っていった）"
        }

        val actualDelta = if (goldDelta < 0) -minOf(-goldDelta, pc.money) else goldDelta
        val nextMoney = (pc.money + actualDelta).coerceAtLeast(0)
        val dateStamp = "${afterCal.month}/${afterCal.day}"
        val memoLine = "[${tableKind.shortTag}(${d1}-${d2}) ${dateStamp}] ${ev.title}${extraNote}"
        val updated = if (actualDelta != 0) {
            pc.withAppendedAssetLog(
                timestamp = CharacterRepository.nowTimestamp(),
                source = "自動/${tableKind.shortTag}表",
                moneyDelta = actualDelta,
                reason = "日常イベント『${ev.title}』",
                newMoney = nextMoney
            ).copy(sessionHistoryText = (pc.sessionHistoryText + "\n" + memoLine).trim())
        } else {
            pc.copy(sessionHistoryText = (pc.sessionHistoryText + "\n" + memoLine).trim())
        }
        CharacterRepository.upsert(context, updated)

        if (advanceCalendarHours > 0) {
            val days = advanceCalendarHours / 24
            val durLabel = if (days >= 1 && advanceCalendarHours % 24 == 0) "${days}日(${advanceCalendarHours}時間)" else "${advanceCalendarHours}時間"
            RaxiaWorldRepository.appendTravelLog(
                context,
                "【${tableKind.shortTag}】${pc.characterName}：『${ev.title}』${extraNote}（+${durLabel}経過）"
            )
        }

        val moneyLine = if (actualDelta != 0) {
            "\n💰 所持金変動: ${if (actualDelta > 0) "+${actualDelta}" else "${actualDelta}"}G（現在 ${nextMoney}G）"
        } else ""
        val timeLine = if (advanceCalendarHours > 0) {
            val days = advanceCalendarHours / 24
            val durLabel = if (days >= 1 && advanceCalendarHours % 24 == 0) "${days}日（${advanceCalendarHours}時間）" else "${advanceCalendarHours}時間"
            "\n⏰ 時間経過: +${durLabel}\n📅 ${beforeCal.formatDisplay()} ➔ ${afterCal.formatDisplay()}"
        } else ""
        return "🎲 ${tableKind.shortTag}【${d1}-${d2}】：『${ev.title}』\n${ev.description}${extraNote}${moneyLine}${timeLine}"
    }

    /**
     * パーティ全員（または選択メンバー）で日常のイベント表を振り、オフの1日（標準24時間）をワールドカレンダー上で経過させる。
     */
    fun executeDailyLifeEventForParty(
        context: Context,
        targets: List<CharacterSheet>,
        tableKind: DailyEventTableKind = DailyEventTableKind.ET_GENERIC,
        advanceCalendarHours: Int = 24
    ): String {
        if (targets.isEmpty()) return "対象キャラクターがいません。"
        val beforeCal = RaxiaWorldRepository.loadCalendar(context)
        val afterCal = if (advanceCalendarHours > 0) {
            RaxiaWorldRepository.advanceWorldHours(context, advanceCalendarHours)
        } else {
            beforeCal
        }
        val reports = targets.map { pc ->
            "■ ${pc.characterName}\n" + executeDailyLifeEventForPc(
                context = context,
                pc = pc,
                tableKind = tableKind,
                advanceCalendarHours = 0
            )
        }
        if (advanceCalendarHours > 0) {
            val names = targets.joinToString("・") { it.characterName }
            RaxiaWorldRepository.appendTravelLog(
                context,
                "【${tableKind.shortTag}】${names} が冒険の合間の日常を過ごした（+1日［${advanceCalendarHours}時間］経過）。"
            )
        }
        val days = advanceCalendarHours / 24
        val durLabel = if (days >= 1 && advanceCalendarHours % 24 == 0) "${days}日（${advanceCalendarHours}時間）" else "${advanceCalendarHours}時間"
        val header = "⏰ 時間経過: +${durLabel}\n📅 ${beforeCal.formatDisplay()} ➔ ${afterCal.formatDisplay()}\n"
        return header + "\n" + reports.joinToString("\n\n")
    }

    // =========================================================================
    // 5. フェロー拡張行動表：第二行動欄の想定出目変換（ET p.82: 7→6, 8→5, 9→4, 10→3）
    // =========================================================================
    fun secondColumnAssumedRoll(primaryAssumedRoll: Int): Int = when (primaryAssumedRoll) {
        7 -> 6   // 1〜2欄: 第一=7 / 第二=6 (-1)
        8 -> 5   // 3〜4欄: 第一=8 / 第二=5 (-3)
        9 -> 4   // 5欄:    第一=9 / 第二=4 (-5)
        10 -> 3  // 6欄:    第一=10 / 第二=3 (-7)
        else -> 5
    }

    fun buildSecondColumnOption(primaryAssumed: Int, baseOpt: FellowActionOption): FellowActionOption {
        val secAssumed = secondColumnAssumedRoll(primaryAssumed)
        val delta = secAssumed - primaryAssumed
        return baseOpt.copy(
            title = "［第二欄］${baseOpt.title}",
            achieveVal = (baseOpt.achieveVal + delta).coerceAtLeast(3)
        )
    }

    // =========================================================================
    // 6. 〈スマルティエ〉＆〈ラル＝ヴェイネ〉3部位以上ブランドボーナス（ET p.137）
    // =========================================================================
    private fun canonicalBrandSlotKey(acc: AccessoryEntry, index: Int): String {
        val raw = acc.slot.trim()
        return when {
            raw.contains("頭") -> "頭"
            raw.contains("顔") -> "顔"
            raw.contains("耳") -> "耳"
            raw.contains("首") -> "首"
            raw.contains("背中") -> "背中"
            raw.contains("右手") -> "右手"
            raw.contains("左手") -> "左手"
            raw.contains("手") -> "手_$index"
            raw.contains("腰") -> "腰"
            raw.contains("足") -> "足"
            else -> "他_$index"
        }
    }

    /**
     * スマルティエ3部位以上で 生命力 +(部位数-2) [最大+6]
     * ラル＝ヴェイネ3部位以上で 精神力 +(部位数-2) [最大+6]
     */
    fun computeBrandVitAndMndBonuses(accessories: List<AccessoryEntry>): Pair<Int, Int> {
        val smaltierSlots = mutableSetOf<String>()
        val lalVeyneSlots = mutableSetOf<String>()
        accessories.forEachIndexed { idx, acc ->
            val n = acc.name
            if (n.isBlank()) return@forEachIndexed
            val slotKey = canonicalBrandSlotKey(acc, idx)
            if (n.contains("スマルティエ")) smaltierSlots.add(slotKey)
            if (n.contains("ラル＝ヴェイネ") || n.contains("ラル=ヴェイネ")) lalVeyneSlots.add(slotKey)
        }
        val vitAdd = if (smaltierSlots.size >= 3) (smaltierSlots.size - 2).coerceAtMost(6) else 0
        val mndAdd = if (lalVeyneSlots.size >= 3) (lalVeyneSlots.size - 2).coerceAtMost(6) else 0
        return vitAdd to mndAdd
    }
}
