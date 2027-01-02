package com.example.sw25floating.world

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.EpicTreasuryCatalog
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.character.Sw25Calc
import com.example.sw25floating.scenario.GriffonRoadCampaignEngine
import com.example.sw25floating.combat.CombatActivity
import com.example.sw25floating.scenario.GmScenarioActivity
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.scenario.ViceCityCampaignEngine
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldFacility
import com.example.sw25floating.data.WorldRegion
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * 各地域の施設インタラクション・ダイアログ集
 * - 宿屋・酒場・大衆浴場（宿泊ランク選択・名物食事・午前6時時刻進行・剣の恩寵回復・聞き込み判定）
 * - 冒険者ギルド（〈剣のかけら〉換金/奉納・〈奈落のかけら〉精算・冒険者ランク昇格・地域依頼受注＆報告）
 * - 神殿・ほこら（神聖魔法の勢力圏外を解消する「ほこら」建立［1,000G・3日］・祈祷）
 * - 鍛冶・アビス強化工房（オーダーメイド・銀製・魔法+1・妖精武器・イグニダイト・防弾・マナタイト・アビス強化＆スフバール秘法）
 * - 闘技場（ジニアスタ満月決闘大会・ランク別興行バトル）
 */
object WorldFacilityDialogs {

    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun fmtNum(v: Int): String = NumberFormat.getNumberInstance(Locale.JAPAN).format(v)

    // =========================================================================
    // 1. 宿屋・酒場・大衆浴場ダイアログ（DX p.259 生活・宿泊価格表準拠）
    // =========================================================================
    fun showInnDialog(
        ctx: Context,
        region: WorldRegion,
        facility: WorldFacility,
        onStateChanged: () -> Unit
    ) {
        val party = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
        val pSize = party.size.coerceAtLeast(1)
        val cfg = try { JSONObject(facility.configJson) } catch (_: Exception) { JSONObject() }
        val mealName = cfg.optString("specialty_meal", "${region.name}風日替わり定食とエール")
        val mealCost = cfg.optInt("meal_cost", 8)
        val rumorBonus = cfg.optInt("rumor_bonus", 0)
        val hasBath = cfg.optBoolean("bath_bonus", false)

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 10))
        }

        val colorPrimary = ContextCompat.getColor(ctx, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(ctx, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(ctx, R.color.accent_green)
        val colorBlue = ContextCompat.getColor(ctx, R.color.accent_blue)
        val colorAmber = ContextCompat.getColor(ctx, R.color.accent_amber)
        val colorSurface = ContextCompat.getColor(ctx, R.color.surface_input)

        root.addView(TextView(ctx).apply {
            val bathTxt = if (hasBath) "\n♨ 大衆浴場併設（入浴リフレッシュ付）" else ""
            text = "${facility.description}$bathTxt\n現在のパーティ人数: ${pSize}名（ルーンフォークは食事不要／栄養カプセル対応）"
            textSize = 11.5f
            setTextColor(colorSecondary)
            setPadding(0, 0, 0, dp(ctx, 10))
        })

        var dlg: AlertDialog? = null

        if (region.id == "bullight_granzale" && facility.id == "fac_granzale_inn_goddess") {
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "💬 女主人ヤーラに話しかける（〈欠片喰らい〉の冒険へ移行）"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F46E5"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    dlg?.dismiss()
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ScenarioSaveRepository.SCENARIO_1_ID)
                            .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, "ヤーラ・エルティナーサ")
                    )
                }
            })
        } else if (region.id == "kolgana_vice_city") {
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "🏙 ヴァイスシティ街区探索・〈ドワーフの火祭り亭〉イベントへ入る"
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F46E5"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    dlg?.dismiss()
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ViceCityCampaignEngine.SCENARIO_ID)
                            .putExtra(GmScenarioActivity.EXTRA_FOCUS_NPC_TARGET, "P11_inn")
                    )
                }
            })
        }

        val stayPlans = listOf(
            Triple("🛏 馬小屋の隅・大部屋雑魚寝", 5, "1泊（翌朝6:00まで休息）"),
            Triple("🛏 素泊まり（一般個室）", 15, "1泊（DX標準素泊まり 15G/人）"),
            Triple("🛏 スタンダード宿泊（朝夕食付）", 30, "1泊2食付（30G/人）"),
            Triple("👑 スイート貴賓室（剣の恩寵リフレッシュ）", 100, "最高級スイート（100G/人・剣の恩寵使用可に回復）"),
            Triple("📅 長期1週間滞在パック", 150, "7日間滞在（150G/人・長期休養）")
        )

        stayPlans.forEachIndexed { idx, (label, unitG, sub) ->
            val totalG = unitG * pSize
            val btn = Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "$label — 計${fmtNum(totalG)}G (${unitG}G×${pSize}名)\n$sub"
                textSize = 11f
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9))
                setTextColor(if (idx == 3) colorAmber else colorPrimary)
                backgroundTintList = ColorStateList.valueOf(colorSurface)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(ctx, 6) }
                setOnClickListener {
                    val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
                        context = ctx,
                        totalGoldCost = totalG,
                        reason = "${facility.name}［$label］",
                        sourceTag = "自動/宿屋・生活",
                        splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(ctx)
                    )
                    if (!ok) {
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        return@setOnClickListener
                    }
                    if (idx == 4) {
                        RaxiaWorldRepository.advanceWorldHours(
                            ctx,
                            24 * 7,
                            RaxiaWorldRepository.LivingExpenseMode.COVERED_BY_INN
                        )
                    } else {
                        RaxiaWorldRepository.restUntilMorning6Am(
                            ctx,
                            RaxiaWorldRepository.LivingExpenseMode.COVERED_BY_INN
                        )
                    }
                    if (idx >= 2 || hasBath) {
                        // スタンダード以上または浴場付き宿で剣の恩寵が有効なPCを再チャージ
                        party.filter { it.swordGraceEnabled && !it.swordGraceAvailable }.forEach { pc ->
                            CharacterRepository.setSwordGraceAvailability(ctx, pc.id, true)
                        }
                    }
                    RaxiaWorldRepository.appendTravelLog(ctx, "【宿泊】${region.name}「${facility.name}」で休息（計${totalG}G）。HP/MP全快！")
                    dlg?.dismiss()
                    onStateChanged()
                    Toast.makeText(ctx, "ぐっすり休んで翌朝6:00になりました！（$msg）", Toast.LENGTH_LONG).show()
                }
            }
            root.addView(btn)
        }

        // 名物料理＆酒場での聞き込み判定
        val nonRunefolkCount = party.count { !it.race.contains("ルーンフォーク") }.coerceAtLeast(1)
        val mealTotal = mealCost * nonRunefolkCount
        root.addView(Button(ctx).apply {
            text = "🍺 名物「$mealName」を注文（計${mealTotal}G）"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(colorGreen)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 4) }
            setOnClickListener {
                val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
                    context = ctx,
                    totalGoldCost = mealTotal,
                    reason = "${facility.name}で食事（$mealName）",
                    sourceTag = "自動/宿屋・生活",
                    splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(ctx)
                )
                if (!ok) {
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                RaxiaWorldRepository.advanceWorldHours(ctx, 1)
                RaxiaWorldRepository.appendTravelLog(ctx, "【酒場】${region.name}の名物「$mealName」を堪能した。")
                onStateChanged()
                Toast.makeText(ctx, "「$mealName」を堪能しました！（$msg）", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            val bonusTxt = if (rumorBonus > 0) "［宿ボーナス+$rumorBonus］" else ""
            text = "🎲 酒場で噂話・魔域情報を集める（聞き込み判定$bonusTxt）"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(colorBlue)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 6) }
            setOnClickListener {
                val bestChecker = party.maxByOrNull {
                    maxOf(it.skillLevel("lvSco"), it.skillLevel("lvSag"), it.skillLevel("lvBar"), it.skillLevel("lvRan")) + maxOf(it.intB(), it.mndB())
                }
                val baseBonus = if (bestChecker != null) {
                    val sk = maxOf(bestChecker.skillLevel("lvSco"), bestChecker.skillLevel("lvSag"), bestChecker.skillLevel("lvBar"), 1)
                    sk + maxOf(bestChecker.intB(), bestChecker.mndB()) + rumorBonus
                } else {
                    4 + rumorBonus
                }
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val total = baseBonus + d1 + d2
                RaxiaWorldRepository.advanceWorldHours(ctx, 2)
                val abyss = RaxiaWorldRepository.getOrSpawnShallowAbyssForRegion(ctx, region)
                val rumorDetail = when {
                    total >= 14 -> "【大成功！】旅商人と熟練冒険者から詳しい情報を入手！\n・近郊で確認された「${abyss.title}」は脅威度 ${abyss.threatLevel} 前後の気配があり、内部は「${abyss.warpEnvironment}」という噂です。\n・地域風土メモ：${region.climateCulture}"
                    total >= 10 -> "【成功】酒場の常連から地域の近況を聞き出しました。\n・近郊に「${abyss.title}」の前兆が出ています（正確な脅威度は〈悪魔の血盤〉等で判別可能）。\n・${region.description}"
                    else -> "【平凡】世間話に花が咲きました。\n・${region.climateCulture.ifBlank { region.description }}"
                }
                val who = bestChecker?.characterName ?: "パーティ代表"
                onStateChanged()
                AlertDialog.Builder(ctx)
                    .setTitle("🎲 聞き込み判定：$who 達成値【$total】($baseBonus + [$d1,$d2])")
                    .setMessage(rumorDetail)
                    .setPositiveButton("OK", null)
                    .show()
            }
        })

        root.addView(
            StyledChoiceDialog.makeActionCardButton(
                context = ctx,
                title = if (region.id == "dorden_kingsfall") {
                    "🚂 冒険の合間に：日常のイベント表（キングスフォール編／汎用ET・1日経過）"
                } else {
                    "☀ 冒険の合間に：日常のイベント表（汎用ET／キングスフォール編・1日経過）"
                },
                subtitle = "d66全36種をロールして収支を自動精算し、カレンダー時間を1日（24時間）進めます",
                bgHex = "#1E3A8A",
                pressedHex = "#1E40AF",
                borderHex = "#60A5FA",
                minHeightDp = 48
            ) {
                val tables = if (region.id == "dorden_kingsfall") {
                    listOf(
                        EpicTreasuryCatalog.DailyEventTableKind.KINGSFALL,
                        EpicTreasuryCatalog.DailyEventTableKind.ET_GENERIC
                    )
                } else {
                    listOf(
                        EpicTreasuryCatalog.DailyEventTableKind.ET_GENERIC,
                        EpicTreasuryCatalog.DailyEventTableKind.KINGSFALL
                    )
                }
                StyledChoiceDialog.show(
                    context = ctx,
                    title = "🎲 使用する「日常のイベント表」を選択（+1日［24時間］経過）",
                    options = tables.map { it.titleJa }
                ) { tIdx ->
                    val chosenTable = tables[tIdx]
                    val latestParty = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
                    val opts = listOf("🌟 パーティ全員それぞれ日常イベントを1回ずつ振る（${latestParty.size}名 ／ 計1日経過）") +
                        latestParty.map { "👤 ${it.characterName} (Lv.${it.adventurerLevel()} / 所持金 ${it.money}G) のみ振る（1日経過）" }
                    StyledChoiceDialog.show(
                        context = ctx,
                        title = "☀ ${chosenTable.titleJa}",
                        options = opts
                    ) { pickIdx ->
                        val targets = if (pickIdx == 0) latestParty else listOf(latestParty[pickIdx - 1])
                        val fullReport = EpicTreasuryCatalog.executeDailyLifeEventForParty(
                            context = ctx,
                            targets = targets,
                            tableKind = chosenTable,
                            advanceCalendarHours = 24
                        )
                        onStateChanged()
                        AlertDialog.Builder(ctx)
                            .setTitle("☀ ${chosenTable.shortTag}イベント結果（+1日経過）")
                            .setMessage(fullReport)
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(ctx, 7) }
            }
        )

        // キングスフォール滞在時：城壁環状線（環城線）＆首都東西線 乗車・時刻表案内
        if (region.id == "dorden_kingsfall") {
            root.addView(
                StyledChoiceDialog.makeActionCardButton(
                    context = ctx,
                    title = "🚃 城壁環状線（環城線）＆首都東西線・都内魔動列車に乗る",
                    subtitle = "運賃1回5G（1日パス所持で無料）／全駅区案内・〈守りの剣〉特別車両ダイヤ確認",
                    bgHex = "#065F46",
                    pressedHex = "#047857",
                    borderHex = "#34D399",
                    minHeightDp = 48
                ) {
                    showKingsfallTransitDialog(ctx, onStateChanged)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 7) }
                }
            )
        }

        // デモンズライン北西コルガナ滞在時：大浴場（20G・疲労-1）／エルヤビビ火山温泉（50G・疲労-2）
        if (region.id in setOf("kolgana_kurzholm", "kolgana_tuulhidar", "kolgana_oksushilda")) {
            val isOnsen = facility.id.contains("elyabibi") || facility.name.contains("温泉")
            val bathCost = if (isOnsen) 50 else 20
            val healSteps = if (isOnsen) 2 else 1
            val bathTitle = if (isOnsen) "♨ エルヤビビ火山温泉に入浴する（1人${bathCost}G ／ 疲労度-${healSteps}・HP/MP回復）"
            else "♨ 宿の大浴場で疲れを癒やす（1人${bathCost}G ／ 疲労度-${healSteps}）"
            root.addView(
                StyledChoiceDialog.makeActionCardButton(
                    context = ctx,
                    title = bathTitle,
                    subtitle = "『デモンズライン ―追憶の守人―』の蓄積疲労度を回復し時間を2時間進めます",
                    bgHex = "#7C2D12",
                    pressedHex = "#9A3412",
                    borderHex = "#FB923C",
                    minHeightDp = 48
                ) {
                    val latestParty = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
                    val totalCost = bathCost * latestParty.size.coerceAtLeast(1)
                    val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
                        context = ctx,
                        totalGoldCost = totalCost,
                        reason = if (isOnsen) "エルヤビビ火山温泉入浴" else "北西宿場の大浴場入浴",
                        sourceTag = "自動/温泉入浴",
                        splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(ctx)
                    )
                    if (!ok) {
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                        return@makeActionCardButton
                    }
                    RaxiaWorldRepository.advanceWorldHours(ctx, 2)
                    recoverDemonsLineFatigueFromWorld(ctx, healSteps)
                    RaxiaWorldRepository.appendTravelLog(ctx, "【入浴】${facility.name}で湯に浸かり、疲労度が ${healSteps} 段階回復した（+2時間経過）。")
                    onStateChanged()
                    Toast.makeText(ctx, "湯上がりの温もりで疲労度が ${healSteps} 段階回復しました！（+2時間経過）", Toast.LENGTH_LONG).show()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(ctx, 7) }
                }
            )
        }

        dlg = AlertDialog.Builder(ctx)
            .setTitle("🛏 ${facility.name}")
            .setView(ScrollView(ctx).apply { addView(root) })
            .setNegativeButton("閉じる", null)
            .create()
        dlg.show()
    }

    // =========================================================================
    // 2. 冒険者ギルドダイアログ（剣のかけら換金/奉納・奈落のかけら・ランク昇格・地域依頼）
    // =========================================================================
    fun showGuildDialog(
        ctx: Context,
        region: WorldRegion,
        facility: WorldFacility,
        onStateChanged: () -> Unit
    ) {
        val all = CharacterRepository.loadAll(ctx)
        val party = all.filter { it.inParty }.ifEmpty { all.take(1) }
        val swordShards = RaxiaWorldRepository.countPartyItem(party, "gear_dx_sword_shard", "剣のかけら")
        val abyssFragments = RaxiaWorldRepository.countPartyItem(party, "gear_dx_abyss_fragment", "奈落のかけら")
        val quests = RaxiaWorldRepository.loadGuildQuestsForRegion(ctx, region.id)

        val colorPrimary = ContextCompat.getColor(ctx, R.color.text_primary)
        val colorSecondary = ContextCompat.getColor(ctx, R.color.text_secondary)
        val colorGreen = ContextCompat.getColor(ctx, R.color.accent_green)
        val colorBlue = ContextCompat.getColor(ctx, R.color.accent_blue)
        val colorAmber = ContextCompat.getColor(ctx, R.color.accent_amber)
        val colorRed = ContextCompat.getColor(ctx, R.color.accent_red)
        val colorSurface = ContextCompat.getColor(ctx, R.color.surface_input)

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 10))
        }
        var dlg: AlertDialog? = null

        root.addView(TextView(ctx).apply {
            text = "${facility.description}\n所持〈剣のかけら〉: ${swordShards}個 ｜ 所持〈奈落のかけら〉: ${abyssFragments}個"
            textSize = 11.5f
            setTextColor(colorAmber)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(ctx, 8))
        })

        // 〈剣のかけら〉奉納（1d6名誉点×全員）＆ 換金（200G/個）
        val shardRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        shardRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            text = "✨ 剣のかけら奉納(名誉1d)"
            textSize = 10.5f
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(colorBlue)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 4) }
            setOnClickListener {
                if (swordShards <= 0) {
                    Toast.makeText(ctx, "パーティ内に〈剣のかけら〉がありません（魔域討伐やギルド依頼で入手できます）", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (!RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_sword_shard", "剣のかけら", swordShards)) return@setOnClickListener
                val rolls = (1..swordShards).map { Random.nextInt(1, 7) }
                val gainedHonor = rolls.sum()
                val latestParty = CharacterRepository.loadAll(ctx).filter { it.inParty }.ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
                latestParty.forEach { pc ->
                    CharacterRepository.upsert(ctx, pc.copy(honor = pc.honor + gainedHonor))
                }
                RaxiaWorldRepository.appendTravelLog(ctx, "【ギルド奉納】〈剣のかけら〉${swordShards}個を奉納し、全員が名誉点 +${gainedHonor}点 を獲得！")
                dlg?.dismiss()
                onStateChanged()
                AlertDialog.Builder(ctx)
                    .setTitle("✨ 〈剣のかけら〉奉納完了！")
                    .setMessage("〈剣のかけら〉${swordShards}個を奉納しました！\n出目: ${rolls.joinToString("+")} = 【+${gainedHonor} 名誉点】\n\nパーティメンバー全員（${latestParty.size}名）の総獲得名誉点に +${gainedHonor}点 が加算されました（DX p.159準拠）。")
                    .setPositiveButton("OK", null)
                    .show()
            }
        })
        shardRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            text = "💰 かけら換金(200G/個)"
            textSize = 10.5f
            setTextColor(colorAmber)
            backgroundTintList = ColorStateList.valueOf(colorSurface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                if (swordShards <= 0 && abyssFragments <= 0) {
                    Toast.makeText(ctx, "換金・精算できる〈剣のかけら〉または〈奈落のかけら〉がありません", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                var totalGold = 0
                var bonusHonor = 0
                if (swordShards > 0 && RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_sword_shard", "剣のかけら", swordShards)) {
                    totalGold += swordShards * 200
                }
                if (abyssFragments > 0 && RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_abyss_fragment", "奈落のかけら", abyssFragments)) {
                    totalGold += abyssFragments * 1200
                    bonusHonor += abyssFragments * 15
                }
                val latestParty = CharacterRepository.loadAll(ctx).filter { it.inParty }.ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
                val perPcGold = totalGold / latestParty.size.coerceAtLeast(1)
                val ts = CharacterRepository.nowTimestamp()
                latestParty.forEach { pc ->
                    val updated = pc.withAppendedAssetLog(
                        timestamp = ts,
                        source = "自動/ギルド精算",
                        moneyDelta = perPcGold,
                        reason = "かけら精算（${facility.name}）",
                        newMoney = pc.money + perPcGold
                    ).copy(honor = pc.honor + bonusHonor)
                    CharacterRepository.upsert(ctx, updated)
                }
                dlg?.dismiss()
                onStateChanged()
                Toast.makeText(ctx, "精算完了：各PCに +${fmtNum(perPcGold)}G" + (if (bonusHonor > 0) " / 名誉+${bonusHonor}点" else ""), Toast.LENGTH_LONG).show()
            }
        })
        root.addView(shardRow)

        // 冒険者ランク昇格ボタン
        root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            text = "🎖 冒険者ランク昇格・前借り上限確認（DX p.160準拠）"
            textSize = 11f
            setTextColor(colorPrimary)
            backgroundTintList = ColorStateList.valueOf(colorSurface)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 6); bottomMargin = dp(ctx, 8) }
            setOnClickListener {
                dlg?.dismiss()
                showRankPromotionDialog(ctx, onStateChanged)
            }
        })

        if (region.id == "bullight_granzale") {
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "💬 ギルド受付嬢ジャクリーンに話しかける（〈欠片喰らい〉の冒険）"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#0284C7"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 5) }
                setOnClickListener {
                    dlg?.dismiss()
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ScenarioSaveRepository.SCENARIO_1_ID)
                            .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, "ジャクリーン・シールズ")
                    )
                }
            })
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "🌙 盗賊ギルドのファティマと密会する（『夜の目を追え』捜査）"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F46E5"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    dlg?.dismiss()
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ScenarioSaveRepository.SCENARIO_2_ID)
                            .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, "ファティマ・ファタール")
                    )
                }
            })
        } else if (region.id == "bullight_makajahat") {
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "🎭 エルモライ支部長から極秘依頼『マカジャハットの闇』(Lv.5)を受ける"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F46E5"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    dlg?.dismiss()
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ScenarioSaveRepository.BURLIGHT_MAKAJAHAT_DARKNESS_ID)
                            .putExtra(GmScenarioActivity.EXTRA_TRIGGER_NPC_NAME, "エルモライ・レズニン")
                    )
                }
            })
        } else if (region.id == "kolgana_vice_city") {
            val isCastle = facility.id == "fac_vc_morgananshin_castle"
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = if (isCastle) {
                    "⚔ 黒剣騎士団詰め所・“深雪の”ユイニー団長イベントへ移行"
                } else {
                    "🛡 〈黄金の盾〉窓口（住民証・渡河許可証・預金・保険・フェロー・★成長）へ移行"
                }
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F46E5"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    dlg?.dismiss()
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ViceCityCampaignEngine.SCENARIO_ID)
                            .putExtra(GmScenarioActivity.EXTRA_FOCUS_NPC_TARGET, if (isCastle) "A4_castle" else "FIXED_A")
                    )
                }
            })
        }

        if (region.macroRegionId == "bullight" || region.id.startsWith("bullight_")) {
            root.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                text = "🏆 ブルライト希少特産品・戦利品納品交換（自傷命令回路／サンドアーマー等）"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#422006"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(ctx, 8) }
                setOnClickListener {
                    com.example.sw25floating.character.BurlightCultureCatalog.showRareSpecialtyExchangeDialog(ctx, Sw25Database.getInstance(ctx), region.id, onStateChanged)
                }
            })
        }

        // 地域依頼ボード
        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(TextView(ctx).apply {
            text = "📜 ${region.name}の掲示板依頼（${quests.size}件）"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
            text = "🔄 依頼更新"
            textSize = 10f
            minWidth = 0
            minHeight = 0
            setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0)
            setTextColor(colorBlue)
            backgroundTintList = ColorStateList.valueOf(colorSurface)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                RaxiaWorldRepository.refreshGuildQuestsForRegion(ctx, region)
                dlg?.dismiss()
                showGuildDialog(ctx, region, facility, onStateChanged)
            }
        })
        root.addView(headerRow)

        for (q in quests) {
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_stat_cell)
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 6) }
            }
            card.addView(TextView(ctx).apply {
                val stBadge = when (q.status) {
                    "completed" -> "［達成報告済］"
                    "battle_won" -> "［★討伐完了・報告可］"
                    else -> "［推奨Lv.${q.targetLv}］"
                }
                text = "$stBadge ${q.title}"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (q.status == "battle_won") colorGreen else if (q.status == "completed") colorSecondary else colorAmber)
            })
            card.addView(TextView(ctx).apply {
                text = "依頼主: ${q.client} ｜ 標的: ${q.enemyName}×${q.enemyCount}\n報酬(1人): ${fmtNum(q.rewardGoldPerPc)}G ／ EXP+${q.rewardExpPerPc} ／ 名誉+${q.rewardHonor}点" +
                    (if (q.swordShards > 0) " ／ 剣のかけら×${q.swordShards}" else "") +
                    "\n${q.description}"
                textSize = 11f
                setTextColor(colorSecondary)
                setPadding(0, dp(ctx, 3), 0, dp(ctx, 6))
            })

            if (q.status != "completed") {
                val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                if (q.status == "open") {
                    btnRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                        text = "⚔ 受注して戦闘出撃"
                        textSize = 11f
                        setTextColor(Color.WHITE)
                        backgroundTintList = ColorStateList.valueOf(colorRed)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(ctx, 4) }
                        setOnClickListener {
                            val payload = WorldCombatPayload(
                                sourceKind = "guild_quest",
                                referenceId = q.id,
                                title = "【ギルド依頼】${q.title}",
                                regionId = region.id,
                                monsterIds = listOf(q.enemyMonsterId to q.enemyCount),
                                swordShardsOnLeader = q.swordShards,
                                suggestedGoldPerPc = q.rewardGoldPerPc,
                                suggestedExpPerPc = q.rewardExpPerPc,
                                suggestedHonor = q.rewardHonor
                            )
                            dlg?.dismiss()
                            ctx.startActivity(
                                Intent(ctx, CombatActivity::class.java)
                                    .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                            )
                        }
                    })
                }
                btnRow.addView(Button(ctx).apply {
                minHeight = dp(ctx, 42)
                minimumHeight = dp(ctx, 42)
                isAllCaps = false
                setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8))
                    text = if (q.status == "battle_won") "🏆 ギルドへ達成報告して報酬受取" else "✅ 完了扱いで精算"
                    textSize = 10.5f
                    setTextColor(if (q.status == "battle_won") Color.WHITE else colorGreen)
                    backgroundTintList = ColorStateList.valueOf(if (q.status == "battle_won") colorGreen else colorSurface)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        val latestParty = CharacterRepository.loadAll(ctx).filter { it.inParty }.ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
                        for (pc in latestParty) {
                            val afterReward = CharacterRepository.recordBattleReward(
                                context = ctx,
                                sheetId = pc.id,
                                addExp = q.rewardExpPerPc,
                                addMoney = q.rewardGoldPerPc,
                                reason = "ギルド依頼達成「${q.title}」"
                            ) ?: pc
                            CharacterRepository.upsert(ctx, afterReward.copy(honor = afterReward.honor + q.rewardHonor))
                        }
                        if (q.swordShards > 0 && latestParty.isNotEmpty()) {
                            val leader = CharacterRepository.loadAll(ctx).first { it.id == latestParty.first().id }
                            val inv = RaxiaWorldRepository.addInventoryItem(
                                leader.ownedInventory.toMutableList(),
                                "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 400, q.swordShards
                            )
                            CharacterRepository.upsert(ctx, leader.copy(ownedInventory = inv))
                        }
                        val updatedList = quests.map { if (it.id == q.id) it.copy(status = "completed") else it }
                        RaxiaWorldRepository.saveGuildQuestsForRegion(ctx, region.id, updatedList)
                        RaxiaWorldRepository.advanceWorldHours(ctx, 4)
                        RaxiaWorldRepository.appendTravelLog(ctx, "【依頼達成】「${q.title}」を達成報告！（各PC +${q.rewardGoldPerPc}G / EXP+${q.rewardExpPerPc} / 名誉+${q.rewardHonor}）")
                        dlg?.dismiss()
                        onStateChanged()
                        Toast.makeText(ctx, "依頼達成！各PCへ ${q.rewardGoldPerPc}G / EXP+${q.rewardExpPerPc} / 名誉+${q.rewardHonor}点 を付与しました！", Toast.LENGTH_LONG).show()
                    }
                })
                card.addView(btnRow)
            }
            root.addView(card)
        }

        dlg = AlertDialog.Builder(ctx)
            .setTitle("⚔ ${facility.name}")
            .setView(ScrollView(ctx).apply { addView(root) })
            .setNegativeButton("閉じる", null)
            .create()
        dlg.show()
    }

    private fun showRankPromotionDialog(ctx: Context, onStateChanged: () -> Unit) {
        val party = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx) }
        if (party.isEmpty()) return
        val pcLabels = party.map { pc ->
            val curRank = pc.adventurerRank.ifBlank { "なし" }
            val freeFrame = Sw25Calc.rankFreeHonorFrame(pc.adventurerRank)
            val loanMax = Sw25Calc.rankAdvanceLoanLimit(pc.adventurerRank)
            "${pc.characterName} ［現在:$curRank / 残名誉:${pc.remainingHonorPoints()}点 (総:${pc.honor}) / フリー枠:${freeFrame} / 前借上限:${fmtNum(loanMax)}G］"
        }.toTypedArray()

        StyledChoiceDialog.Builder(ctx)
            .setTitle("🎖 ランク昇格するキャラクターを選択")
            .setItems(pcLabels) { _, idx ->
                val pc = party[idx]
                val curCost = Sw25Calc.rankCost(pc.adventurerRank)
                val rankChoices = Sw25Calc.ADVENTURER_RANKS.drop(1)
                val choiceLabels = rankChoices.map { (rName, cumCost) ->
                    val diff = cumCost - curCost
                    val free = Sw25Calc.rankFreeHonorFrame(rName)
                    val loan = Sw25Calc.rankAdvanceLoanLimit(rName)
                    val state = when {
                        cumCost == curCost -> "★現在ランク"
                        cumCost < curCost -> "取得済"
                        pc.remainingHonorPoints() >= diff -> "昇格可（差額 ${diff}点）"
                        else -> "名誉不足（あと${diff - pc.remainingHonorPoints()}点）"
                    }
                    "$rName［累積${cumCost}点 / フリー枠${free} / 前借${fmtNum(loan)}G］— $state"
                }.toTypedArray()

                StyledChoiceDialog.Builder(ctx)
                    .setTitle("${pc.characterName} の冒険者ランク昇格")
                    .setItems(choiceLabels) innerRank@{ _, rIdx ->
                        val (targetRank, targetCost) = rankChoices[rIdx]
                        val diff = targetCost - curCost
                        if (pc.isVagrant) {
                            Toast.makeText(ctx, "ヴァグランツ（放浪者）はギルドランクを取得できません（キャラクター画面の拡張メニューから『冒険者へ転向』すると昇格できます）", Toast.LENGTH_LONG).show()
                            return@innerRank
                        }
                        if (diff <= 0) {
                            Toast.makeText(ctx, "既に同等以上のランクです", Toast.LENGTH_SHORT).show()
                            return@innerRank
                        }
                        if (pc.remainingHonorPoints() < diff) {
                            Toast.makeText(ctx, "残名誉点が ${diff - pc.remainingHonorPoints()}点 不足しています", Toast.LENGTH_LONG).show()
                            return@innerRank
                        }
                        CharacterRepository.upsert(ctx, pc.copy(adventurerRank = targetRank))
                        onStateChanged()
                        Toast.makeText(ctx, "🎉 ${pc.characterName} が冒険者ランク【$targetRank】に昇格しました！", Toast.LENGTH_LONG).show()
                    }
                    .setNegativeButton("戻る", null)
                    .show()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    // =========================================================================
    // 3. 神殿・ほこら建立ダイアログ（DX p.104, 311-314 勢力圏ルール完全連動）
    // =========================================================================
    fun showTempleDialog(
        ctx: Context,
        region: WorldRegion,
        facility: WorldFacility,
        onStateChanged: () -> Unit
    ) {
        val db = Sw25Database.getInstance(ctx)
        val macro = db.loadWorldMacroRegions().firstOrNull { it.id == region.macroRegionId }
        val spheres = RaxiaWorldRepository.evaluatePartyDivineSpheres(ctx, region, macro)
        val cfg = try { JSONObject(facility.configJson) } catch (_: Exception) { JSONObject() }
        val deitiesArr = cfg.optJSONArray("deities")
        val deitiesText = if (deitiesArr != null && deitiesArr.length() > 0) {
            (0 until deitiesArr.length()).joinToString(" ／ ") { deitiesArr.optString(it) }
        } else {
            "始祖神ライフォス・太陽神ティダン・導きの星神ハルーラほか諸神"
        }

        val sphereReport = if (spheres.isEmpty()) {
            "現在パーティ内にプリースト技能習得者はいません。"
        } else {
            spheres.joinToString("\n\n") { s ->
                "・${s.pcName}（プリーストLv.${s.priestLv} / 信仰:${s.godName}［${s.godRank}］）\n  → ${s.explanation}"
            }
        }

        val outOfSpherePriests = spheres.filter { it.baseExtraMp > 0 && it.effectiveExtraMp > 0 }
        val builder = AlertDialog.Builder(ctx)
            .setTitle("⛪ ${facility.name}")
            .setMessage("祭神: $deitiesText\n${facility.description}\n\n【神聖魔法・勢力圏ステータス】\n$sphereReport")
            .setNegativeButton("閉じる", null)

        if (outOfSpherePriests.isNotEmpty()) {
            val target = outOfSpherePriests.first()
            builder.setPositiveButton("⛩ 「${target.godName}」のほこらを建立 (1,000G・3日)") { _, _ ->
                val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
                    context = ctx,
                    totalGoldCost = 1000,
                    reason = "${region.name}に${target.godName}のほこら建立",
                    sourceTag = "自動/神殿・ほこら",
                    splitAcrossParty = RaxiaWorldRepository.isSplitFareEnabled(ctx)
                )
                if (!ok) {
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                RaxiaWorldRepository.buildShrineInRegion(ctx, region.id, target.godName)
                RaxiaWorldRepository.advanceWorldHours(ctx, 72)
                RaxiaWorldRepository.appendTravelLog(ctx, "【ほこら建立】${region.name}に${target.godName}のほこらを建立（3日間・1,000G）。圏外MPペナルティ解消！")
                onStateChanged()
                Toast.makeText(ctx, "⛩ 3日間かけて「ほこら」を建立！この地域での神聖魔法MP増加が解消されました！", Toast.LENGTH_LONG).show()
            }
        }
        builder.show()
    }

    // =========================================================================
    // 4. 鍛冶工房 ＆ アビス強化大工房ダイアログ（DX p.154-165 / スフバール秘法対応）
    // =========================================================================
    fun showForgeAndAbyssWorkshopDialog(
        ctx: Context,
        region: WorldRegion,
        facility: WorldFacility?,
        abyssFocusOnly: Boolean = false,
        onStateChanged: () -> Unit
    ) {
        RaxiaWorldRepository.tryAutoDeliverReadyCraftOrders(ctx, showToast = true)
        val db = Sw25Database.getInstance(ctx)
        val party = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx) }
        if (party.isEmpty()) {
            Toast.makeText(ctx, "パーティにキャラクターがいません", Toast.LENGTH_SHORT).show()
            return
        }
        val isSuhbarSpecial = region.id == "ursila_suhbar" || (facility?.hasSuhbarSpecialAbyssArt == true)
        val partyShards = RaxiaWorldRepository.countPartyItem(party, "gear_dx_abyss_shard", "アビスシャード")
        val pendingOrders = RaxiaWorldRepository.loadPendingCraftOrders(ctx)
        val cal = RaxiaWorldRepository.loadCalendar(ctx)

        val entries = mutableListOf<Pair<String, () -> Unit>>()
        if (pendingOrders.isNotEmpty()) {
            val localCnt = pendingOrders.count { db.resolveCanonicalRegionId(it.regionId) == db.resolveCanonicalRegionId(region.id) }
            val nextRem = pendingOrders.minOf { it.remainingDays(cal) }
            entries.add("📦 工房預かり中の加工品を確認・完成まで滞在待機（全${pendingOrders.size}件 ／ この街:${localCnt}件・最短あと${nextRem}日）" to {
                RaxiaWorldRepository.showPendingCraftOrdersDialog(ctx, onStateChanged)
            })
        }
        party.forEach { pc ->
            val wPreview = pc.weapons.firstOrNull { it.name.isNotBlank() && it.name != "パンチ" }?.name ?: "武器なし"
            val aPreview = pc.armors.firstOrNull { it.name.isNotBlank() }?.name ?: "防具なし"
            val pcPending = pendingOrders.count { it.characterId == pc.id }
            val pendTag = if (pcPending > 0) "［🔨預かり${pcPending}件］" else ""
            entries.add("${pc.characterName} (${fmtNum(pc.money)}G)$pendTag ［主武器:$wPreview / 防具:$aPreview］" to {
                showCharacterEquipmentUpgradeMenu(ctx, db, pc, isSuhbarSpecial, abyssFocusOnly, onStateChanged)
            })
        }

        val titlePrefix = if (isSuhbarSpecial) "⛓ スフバール秘伝アビス工房" else (facility?.name ?: "🔨 武具加工・アビス強化工房")
        StyledChoiceDialog.Builder(ctx)
            .setTitle("$titlePrefix（所持シャード:${partyShards}個）")
            .setItems(entries.map { it.first }.toTypedArray()) { _, idx ->
                entries[idx].second.invoke()
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showCharacterEquipmentUpgradeMenu(
        ctx: Context,
        db: Sw25Database,
        pc: CharacterSheet,
        isSuhbarSpecial: Boolean,
        abyssFocusOnly: Boolean,
        onStateChanged: () -> Unit
    ) {
        val validWeapons = pc.weapons.withIndex().filter { it.value.name.isNotBlank() && it.value.name != "パンチ" }
        val validArmors = pc.armors.withIndex().filter { it.value.name.isNotBlank() }

        val targets = mutableListOf<Pair<String, () -> Unit>>()
        for ((wIdx, w) in validWeapons) {
            val rank = RaxiaWorldRepository.resolveWeaponRank(db, w.name)
            val abCnt = RaxiaWorldRepository.countExistingAbyssEnhancements(w.note)
            targets.add("⚔ 武器#${wIdx + 1}: ${w.name} [${rank}ランク / 必筋${w.reqStr} 命${w.hitMod} k${w.k}@${w.critical} D+${w.extraDb} / アビス強化:${abCnt}/2]" to {
                showWeaponUpgradeOptions(ctx, pc, wIdx, rank, isSuhbarSpecial, abyssFocusOnly, onStateChanged)
            })
        }
        for ((aIdx, a) in validArmors) {
            val rank = RaxiaWorldRepository.resolveArmorRank(db, a.name)
            val abCnt = RaxiaWorldRepository.countExistingAbyssEnhancements(a.note)
            targets.add("🛡 ${a.category}: ${a.name} [${rank}ランク / 必筋${a.reqStr} 防${a.defPoint} 回${a.evaMod} / アビス強化:${abCnt}/2]" to {
                showArmorUpgradeOptions(ctx, pc, aIdx, rank, isSuhbarSpecial, abyssFocusOnly, onStateChanged)
            })
        }

        if (targets.isEmpty()) {
            Toast.makeText(ctx, "${pc.characterName} は加工可能な武器・防具を装備していません（ショップで購入・装備してください）", Toast.LENGTH_LONG).show()
            return
        }

        StyledChoiceDialog.Builder(ctx)
            .setTitle("${pc.characterName} の強化する武具を選択")
            .setItems(targets.map { it.first }.toTypedArray()) { _, which ->
                targets[which].second.invoke()
            }
            .setNegativeButton("戻る", null)
            .show()
    }

    private fun showWeaponUpgradeOptions(
        ctx: Context,
        pc: CharacterSheet,
        weaponIdx: Int,
        rank: String,
        isSuhbarSpecial: Boolean,
        abyssFocusOnly: Boolean,
        onStateChanged: () -> Unit
    ) {
        val w = pc.weapons[weaponIdx]
        val party = CharacterRepository.loadAll(ctx).filter { it.inParty }.ifEmpty { listOf(pc) }
        val partyShards = RaxiaWorldRepository.countPartyItem(party, "gear_dx_abyss_shard", "アビスシャード")
        val abCnt = RaxiaWorldRepository.countExistingAbyssEnhancements(w.note)
        val abGold = RaxiaWorldRepository.abyssEnhanceCostGold(rank)
        val neededShards = if (abCnt == 0) 3 else 6

        val options = mutableListOf<Pair<String, () -> Unit>>()

        // 公式アビス強化 武器全9種（1回目:所要1日 / 2回目:所要2日・上限2回）
        if (abCnt < 2) {
            val abDays = if (abCnt == 0) 1 else 2
            val suhbarTag = when {
                pc.race.contains("アビスボーン") -> "［所要${abDays}日・アビスボーン:カース3択］"
                isSuhbarSpecial -> "［所要${abDays}日・★スフバール秘法:カース2択］"
                else -> "［所要${abDays}日・カース付与］"
            }
            val wpnSpecs = MartialSchoolCatalog.OFFICIAL_ABYSS_ENHANCEMENTS.filter {
                it.gearKind == MartialSchoolCatalog.AbyssTargetGearKind.WEAPON
            }
            for (sp in wpnSpecs) {
                options.add("🕳 アビス強化(${abCnt + 1}回目)【${sp.title}】— ${fmtNum(abGold)}G＋シャード×$neededShards $suhbarTag" to {
                    if (sp.requiresCatalystWeapon && w.category != "スタッフ" && !w.note.contains("発動体")) {
                        Toast.makeText(ctx, "この強化は〈魔法の発動体〉加工済みの武器または〈スタッフ〉のみ選択可能です", Toast.LENGTH_LONG).show()
                    } else if (sp.needsCategoryPick) {
                        StyledChoiceDialog.show(
                            ctx = ctx, icon = "🎯", title = "特効対象の分類を選択（分類決定表）",
                            items = MartialSchoolCatalog.ABYSS_CATEGORIES.map { "${it.first}: ${it.second}" }.toTypedArray()
                        ) { cIdx ->
                            val cat = MartialSchoolCatalog.ABYSS_CATEGORIES[cIdx].second
                            executeWeaponAbyssEnhancement(ctx, pc, weaponIdx, "${sp.code}:$cat", abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                        }
                    } else if (sp.needsAttributePick) {
                        StyledChoiceDialog.show(
                            ctx = ctx, icon = "🔥", title = "強化対象の属性を選択（属性決定表）",
                            items = MartialSchoolCatalog.ABYSS_ATTRIBUTES.map { "${it.first}: ${it.second}" }.toTypedArray()
                        ) { aIdx ->
                            val attr = MartialSchoolCatalog.ABYSS_ATTRIBUTES[aIdx].second
                            executeWeaponAbyssEnhancement(ctx, pc, weaponIdx, "${sp.code}:$attr", abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                        }
                    } else {
                        executeWeaponAbyssEnhancement(ctx, pc, weaponIdx, sp.code, abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                    }
                })
            }
        }
        if (abCnt >= 1) {
            val rerollShards = if (abCnt == 1) 3 else 6
            options.add("🔄 アビスカースの決め直し（シャード×$rerollShards 消費・所要1日・G費用なし）" to {
                if (partyShards < rerollShards) {
                    Toast.makeText(ctx, "〈アビスシャード〉が不足しています（必要:${rerollShards}個 / 所持:${partyShards}個）", Toast.LENGTH_LONG).show()
                } else {
                    val cands = RaxiaWorldRepository.rollAbyssCurseCandidates(pc, isSuhbarSpecial)
                    val chosen = cands.first()
                    if (RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_abyss_shard", "アビスシャード", rerollShards)) {
                        val refreshedBefore = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
                        val curW = refreshedBefore.weapons[weaponIdx]
                        val (newNote, newReq) = RaxiaWorldRepository.rerollSingleAbyssCurseInNote(curW.note, curW.reqStr, chosen)
                        val completedW = curW.copy(note = newNote, reqStr = newReq)
                        val order = RaxiaWorldRepository.enqueueWeaponCraftOrder(
                            context = ctx,
                            pc = refreshedBefore,
                            weaponIdx = weaponIdx,
                            cost = 0,
                            requiredDays = 1,
                            modLabel = "アビスカース決め直し(${chosen.title})",
                            facilityName = if (isSuhbarSpecial) "スフバール秘伝アビス工房" else "アビス強化工房",
                            sourceTag = "自動/アビス強化",
                            extraDetailNote = "新カース: ${chosen.code} ${chosen.title}",
                            completedWeapon = completedW
                        )
                        onStateChanged()
                        if (order != null) {
                            Toast.makeText(ctx, "🔄 「${curW.name}」のアビスカース決め直しを預けました（1日後［${order.readyDateLabel}］に自動受領・新カース:${chosen.title}）", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            })
        }
        if (RaxiaWorldRepository.getCurrentPartyRegionId(ctx).startsWith("aurelm_") && !w.note.contains("黄金呪刻:")) {
            options.add("✨ ユシフの黄金呪刻術を刻む（オーレルム鍛冶秘伝）" to {
                GriffonRoadCampaignEngine.showGoldEnchantmentForgeDialog(ctx) { onStateChanged() }
            })
        }

        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        if (!abyssFocusOnly) {
            val orderCost = when (rank) { "A" -> 1000; "S" -> 3000; "SS" -> 6000; else -> 300 }
            val orderDays = if (rank == "SS") 5 else 3
            if (w.category != "ガン" && !w.note.contains("オーダーメイド")) {
                options.add("🔨 オーダーメイド（必要筋力-1）— ${fmtNum(orderCost)}G［所要${orderDays}日］" to {
                    applyStandardWeaponMod(ctx, pc, weaponIdx, orderCost, orderDays, "オーダーメイド(必筋-1)") {
                        it.copy(reqStr = (it.reqStr - 1).coerceAtLeast(1), note = (it.note + " [オーダーメイド必筋-1]").trim())
                    }.also { if (it) onStateChanged() }
                })
                options.add("🔨 オーダーメイド（必要筋力+1・威力+1）— ${fmtNum(orderCost)}G［所要${orderDays}日］" to {
                    applyStandardWeaponMod(ctx, pc, weaponIdx, orderCost, orderDays, "オーダーメイド(必筋+1)") {
                        it.copy(reqStr = it.reqStr + 1, k = (it.k + 1).coerceAtMost(100), note = (it.note + " [オーダーメイド必筋+1]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }

            if (!w.name.contains("【銀】")) {
                val silverCost = when (rank) { "A" -> 2000; "S" -> 4000; "SS" -> 6000; else -> 1000 }
                val silverDays = if (rank == "B" || rank == "-") 3 else 5
                options.add("🥈 銀製武器化（アンデッド・魔神弱点用）— ${fmtNum(silverCost)}G［所要${silverDays}日］" to {
                    applyStandardWeaponMod(ctx, pc, weaponIdx, silverCost, silverDays, "銀製武器加工") {
                        it.copy(name = "【銀】${it.name}", note = (it.note + " [銀製]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }

            if (!w.name.contains("+1") && rank != "SS") {
                val magCost = when (rank) { "A" -> 10000; "S" -> 20000; else -> 5000 }
                val magDays = if (rank == "S") 7 else 5
                options.add("✨ 魔法の武器+1加工（命中+1・追加D+1）— ${fmtNum(magCost)}G［所要${magDays}日］" to {
                    applyStandardWeaponMod(ctx, pc, weaponIdx, magCost, magDays, "魔法の武器+1加工") {
                        it.copy(name = "${it.name}+1", hitMod = it.hitMod + 1, extraDb = it.extraDb + 1, note = (it.note + " [魔法の武器+1]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }

            if (!w.name.contains("【妖精】")) {
                val fairyBase = when (rank) { "A" -> 3000; "S" -> 6000; "SS" -> 9000; else -> 1500 }
                val fairyCost = if (curRegId == "ursila_avalf") (fairyBase * 9 / 10) else fairyBase
                val fairyDays = if (rank in setOf("S", "SS")) 5 else 3
                options.add("🧚 妖精の武器加工（炎/水氷/土/風/光属性付与）— ${fmtNum(fairyCost)}G［所要${fairyDays}日］" to {
                    applyStandardWeaponMod(ctx, pc, weaponIdx, fairyCost, fairyDays, "妖精の武器加工") {
                        it.copy(name = "【妖精】${it.name}", note = (it.note + " [妖精の武器:属性変換可]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }

            // 『ブルライト博物誌』p.36 武器強化：〈引き戻しの綱〉＆〈一押しの黄金房〉
            if (curRegId.startsWith("bullight_")) {
                if (!w.note.contains("一押しの黄金房") && !w.name.startsWith("一押しできる")) {
                    val tasselCost = when (rank) { "A" -> 2000; "S" -> 4000; "SS" -> 6000; else -> 1000 }
                    options.add("✨ 〈一押しの黄金房〉加工（1点以上適用後の敵残HPが1なら確定1点でHP0化）— ${fmtNum(tasselCost)}G［ブルライト特産・所要2日］" to {
                        applyStandardWeaponMod(ctx, pc, weaponIdx, tasselCost, 2, "〈一押しの黄金房〉加工") {
                            it.copy(name = "一押しできる${it.name}", note = (it.note + " [一押しの黄金房]").trim())
                        }.also { if (it) onStateChanged() }
                    })
                }
                val isSpearThrow = w.name.contains("トライデント") || w.name.contains("ジャベリン") || w.category in setOf("スピア", "投擲")
                if (isSpearThrow && !w.note.contains("引き戻しの綱") && !w.name.startsWith("引き戻せる")) {
                    val dbLocal = Sw25Database.getInstance(ctx)
                    val inHarves = MartialSchoolCatalog.isSchoolIdAvailableInRegion(dbLocal, "nainerga_harpoon_lore", curRegId)
                    val enrolledNainerga = MartialSchoolCatalog.isEnrolledInSchoolId(dbLocal, pc, "nainerga_harpoon_lore")
                    val pfx = if (inHarves && enrolledNainerga) "🔱" else "🔒"
                    val cond = when {
                        !inHarves -> "ハーヴェス限定流派加工"
                        !enrolledNainerga -> "要:銛王ナイネルガの伝承入門"
                        else -> "所要1日・+20名誉点"
                    }
                    options.add("$pfx 〈引き戻しの綱〉加工（射程10m投擲後に自動手元回収）— 500G［$cond］" to {
                        if (!inHarves) {
                            Toast.makeText(ctx, "〈引き戻しの綱〉は伝授地『ハーヴェス王国』限定の流派武器加工です", Toast.LENGTH_LONG).show()
                        } else if (!enrolledNainerga) {
                            Toast.makeText(ctx, "先に【銛王ナイネルガの伝承】へ入門してください", Toast.LENGTH_LONG).show()
                        } else if (pc.remainingHonorPoints() < 20) {
                            Toast.makeText(ctx, "残名誉点が不足しています（必要:20点）", Toast.LENGTH_LONG).show()
                        } else {
                            applyStandardWeaponMod(
                                ctx = ctx,
                                pc = pc,
                                weaponIdx = weaponIdx,
                                cost = 500,
                                requiredDays = 1,
                                label = "〈引き戻しの綱〉加工",
                                extraHonorEntry = com.example.sw25floating.character.HonorItemEntry("流派武器加工：〈引き戻しの綱〉（${w.name}）", 20)
                            ) {
                                it.copy(name = "引き戻せる${it.name}", note = (it.note + " [引き戻しの綱:10m投擲自動回収]").trim())
                            }.also { if (it) onStateChanged() }
                        }
                    })
                }
            }

            // イグニダイト加工：現在地に在住し、かつコネクションを結んだダークドワーフ鍛冶師本人のみが施工可能！
            if (!w.name.contains("【イグニダイト】")) {
                val igniCost = when (rank) { "A" -> 10000; "S" -> 20000; "SS" -> 40000; else -> 5000 }
                val kAdd = if (rank == "SS") 10 else 5
                val igniDays = if (rank == "SS") 14 else 10
                val (ddSmithHere, ddStatusNote) = RaxiaWorldRepository.resolveConnectedDarkDwarfSmithInCurrentRegion(ctx, party, curRegId)
                val prefixIcon = if (ddSmithHere != null) "🔥" else "🔒"
                val statusShort = if (ddSmithHere != null) "★${ddSmithHere.name}が施工" else "要:現地ダークドワーフとのコネクション"
                options.add("$prefixIcon イグニダイト加工（威力+$kAdd / 要名誉100点）— ${fmtNum(igniCost)}G［所要${igniDays}日 ｜ $statusShort］" to {
                    if (ddSmithHere == null) {
                        Toast.makeText(ctx, ddStatusNote, Toast.LENGTH_LONG).show()
                        return@to
                    }
                    if (pc.remainingHonorPoints() < 100) {
                        Toast.makeText(ctx, "${pc.characterName} の残名誉点が100点未満です（現在:${pc.remainingHonorPoints()}点）", Toast.LENGTH_LONG).show()
                        return@to
                    }
                    val ok = applyStandardWeaponMod(
                        ctx = ctx,
                        pc = pc,
                        weaponIdx = weaponIdx,
                        cost = igniCost,
                        requiredDays = igniDays,
                        label = "${ddSmithHere.name}によるイグニダイト加工(威力+$kAdd)",
                        extraHonorEntry = com.example.sw25floating.character.HonorItemEntry("イグニダイト加工（${w.name}／${ddSmithHere.name}）", 100)
                    ) {
                        it.copy(name = "【イグニダイト】${it.name}", k = (it.k + kAdd).coerceAtMost(100), note = (it.note + " [イグニダイト威力+$kAdd]").trim())
                    }
                    if (ok) {
                        onStateChanged()
                    }
                })
            }
        }

        StyledChoiceDialog.Builder(ctx)
            .setTitle("「${w.name}」($rank) の加工メニュー")
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                options[which].second.invoke()
            }
            .setNegativeButton("戻る", null)
            .show()
    }

    private fun executeWeaponAbyssEnhancement(
        ctx: Context,
        pc: CharacterSheet,
        weaponIdx: Int,
        enhanceCode: String,
        goldCost: Int,
        shardCost: Int,
        availableShards: Int,
        isSuhbarSpecial: Boolean,
        onStateChanged: () -> Unit
    ) {
        if (availableShards < shardCost) {
            Toast.makeText(ctx, "〈アビスシャード〉が不足しています（必要:${shardCost}個 / 所持:${availableShards}個）。“奈落の魔域”の核を破壊して入手してください。", Toast.LENGTH_LONG).show()
            return
        }
        if (pc.money < goldCost) {
            Toast.makeText(ctx, "${pc.characterName} の所持金が不足しています（必要:${fmtNum(goldCost)}G / 所持:${fmtNum(pc.money)}G）", Toast.LENGTH_LONG).show()
            return
        }

        val candidates = RaxiaWorldRepository.rollAbyssCurseCandidates(pc, isSuhbarSpecial)
        fun finalizeWithCurse(chosen: ArcaneRelicRaceCatalog.AbyssCurseEntry) {
            val checkPc = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
            if (checkPc.money < goldCost) {
                Toast.makeText(ctx, "${checkPc.characterName} の所持金が不足しています", Toast.LENGTH_LONG).show()
                return
            }
            if (!RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_abyss_shard", "アビスシャード", shardCost)) return
            val freshPc = CharacterRepository.loadAll(ctx).first { it.id == pc.id }
            val targetW = freshPc.weapons[weaponIdx]
            val abDays = if (RaxiaWorldRepository.countExistingAbyssEnhancements(targetW.note) == 0) 1 else 2
            val baseCode = enhanceCode.substringBefore(":")
            val subPick = enhanceCode.substringAfter(":", "")
            val completedW = RaxiaWorldRepository.applyAbyssEnhancementToWeapon(targetW, baseCode, chosen, subPick)
            val order = RaxiaWorldRepository.enqueueWeaponCraftOrder(
                context = ctx,
                pc = freshPc,
                weaponIdx = weaponIdx,
                cost = goldCost,
                requiredDays = abDays,
                modLabel = "アビス強化（シャード×$shardCost / カース:${chosen.title}）",
                facilityName = if (isSuhbarSpecial) "スフバール秘伝アビス工房" else "アビス強化工房",
                sourceTag = "自動/アビス強化",
                extraDetailNote = "カース: 【${chosen.code} ${chosen.title}】(${chosen.timing}) ${chosen.effect}",
                completedWeapon = completedW
            ) ?: return
            onStateChanged()
            AlertDialog.Builder(ctx)
                .setTitle("🕳 アビス強化を工房に預けました（所要${abDays}日）")
                .setMessage(
                    "「${targetW.name}」を『${order.regionName}』の工房に預けました。\n" +
                        "・完成予定: ${abDays}日後（${order.readyDateLabel}）\n" +
                        "※日数経過時にこの街にいれば自動で受領します（街を離れた場合は『${order.regionName}』を再訪した時点で自動受領）。\n\n" +
                        "宿るアビスカース:\n【${chosen.code} ${chosen.title}】(${chosen.timing})\n${chosen.effect}"
                )
                .setPositiveButton("OK", null)
                .setNeutralButton("⏩ ${abDays}日間滞在して今すぐ受領") { _, _ ->
                    RaxiaWorldRepository.advanceWorldHours(ctx, abDays * 24)
                    onStateChanged()
                }
                .show()
        }

        if (candidates.size == 1) {
            finalizeWithCurse(candidates.first())
        } else {
            val reason = if (pc.race.contains("アビスボーン")) "アビスボーン種族特徴（3候補選択）" else "スフバール聖鉄鎖公国・秘伝アビス強化（2候補選択）"
            val labels = candidates.map { c ->
                "【${c.code} ${c.title}】(${c.timing})\n${c.effect}"
            }.toTypedArray()
            StyledChoiceDialog.Builder(ctx)
                .setTitle("⛓ $reason：受け入れるカースを選択")
                .setItems(labels) { _, cIdx -> finalizeWithCurse(candidates[cIdx]) }
                .setCancelable(false)
                .show()
        }
    }

    private fun applyStandardWeaponMod(
        ctx: Context,
        pc: CharacterSheet,
        weaponIdx: Int,
        cost: Int,
        requiredDays: Int,
        label: String,
        extraHonorEntry: com.example.sw25floating.character.HonorItemEntry? = null,
        transform: (com.example.sw25floating.character.WeaponEntry) -> com.example.sw25floating.character.WeaponEntry
    ): Boolean {
        val freshPc = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
        if (weaponIdx !in freshPc.weapons.indices) return false
        if (freshPc.money < cost) {
            Toast.makeText(ctx, "${freshPc.characterName} の所持金が不足しています（必要:${fmtNum(cost)}G / 所持:${fmtNum(freshPc.money)}G）", Toast.LENGTH_LONG).show()
            return false
        }
        val oldW = freshPc.weapons[weaponIdx]
        val completedW = transform(oldW)
        val days = requiredDays.coerceAtLeast(1)
        val order = RaxiaWorldRepository.enqueueWeaponCraftOrder(
            context = ctx,
            pc = freshPc,
            weaponIdx = weaponIdx,
            cost = cost,
            requiredDays = days,
            modLabel = label,
            facilityName = "鍛冶工房",
            sourceTag = "自動/鍛冶工房",
            extraHonorEntry = extraHonorEntry,
            completedWeapon = completedW
        ) ?: return false

        Toast.makeText(
            ctx,
            "🔨 「${oldW.name}」の $label を『${order.regionName}』の工房に預けました！（${days}日後［${order.readyDateLabel}］に自動受領・別地域へ移動した場合は再訪時に自動受領）",
            Toast.LENGTH_LONG
        ).show()
        return true
    }

    private fun showArmorUpgradeOptions(
        ctx: Context,
        pc: CharacterSheet,
        armorIdx: Int,
        rank: String,
        isSuhbarSpecial: Boolean,
        abyssFocusOnly: Boolean,
        onStateChanged: () -> Unit
    ) {
        val a = pc.armors[armorIdx]
        val party = CharacterRepository.loadAll(ctx).filter { it.inParty }.ifEmpty { listOf(pc) }
        val partyShards = RaxiaWorldRepository.countPartyItem(party, "gear_dx_abyss_shard", "アビスシャード")
        val abCnt = RaxiaWorldRepository.countExistingAbyssEnhancements(a.note)
        val abGold = RaxiaWorldRepository.abyssEnhanceCostGold(rank)
        val neededShards = if (abCnt == 0) 3 else 6

        val options = mutableListOf<Pair<String, () -> Unit>>()

        if (abCnt < 2) {
            val abDays = if (abCnt == 0) 1 else 2
            val isShield = a.category == "盾"
            val targetKind = if (isShield) MartialSchoolCatalog.AbyssTargetGearKind.SHIELD else MartialSchoolCatalog.AbyssTargetGearKind.ARMOR
            val armSpecs = MartialSchoolCatalog.OFFICIAL_ABYSS_ENHANCEMENTS.filter { it.gearKind == targetKind }
            for (sp in armSpecs) {
                options.add("🕳 アビス強化(${abCnt + 1}回目)【${sp.title}】— ${fmtNum(abGold)}G＋シャード×$neededShards［所要${abDays}日］" to {
                    when {
                        sp.needsCategoryPick -> StyledChoiceDialog.show(
                            ctx = ctx, icon = "🛡", title = "防護強化する分類を選択",
                            items = MartialSchoolCatalog.ABYSS_CATEGORIES.map { "${it.first}: ${it.second}" }.toTypedArray()
                        ) { cIdx ->
                            val cat = MartialSchoolCatalog.ABYSS_CATEGORIES[cIdx].second
                            executeArmorAbyssEnhancement(ctx, pc, armorIdx, "${sp.code}:$cat", abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                        }
                        sp.needsAttributePick -> StyledChoiceDialog.show(
                            ctx = ctx, icon = "🔥", title = "ダメージ軽減する属性を選択",
                            items = MartialSchoolCatalog.ABYSS_ATTRIBUTES.map { "${it.first}: ${it.second}" }.toTypedArray()
                        ) { aIdx ->
                            val attr = MartialSchoolCatalog.ABYSS_ATTRIBUTES[aIdx].second
                            executeArmorAbyssEnhancement(ctx, pc, armorIdx, "${sp.code}:$attr", abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                        }
                        sp.needsPackagePick -> StyledChoiceDialog.show(
                            ctx = ctx, icon = "📦", title = "+1強化する判定パッケージを選択",
                            items = MartialSchoolCatalog.ABYSS_PACKAGES.toTypedArray()
                        ) { pIdx ->
                            val pkg = MartialSchoolCatalog.ABYSS_PACKAGES[pIdx]
                            executeArmorAbyssEnhancement(ctx, pc, armorIdx, "${sp.code}:$pkg", abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                        }
                        else -> executeArmorAbyssEnhancement(ctx, pc, armorIdx, sp.code, abGold, neededShards, partyShards, isSuhbarSpecial, onStateChanged)
                    }
                })
            }
        }
        if (abCnt >= 1) {
            val rerollShards = if (abCnt == 1) 3 else 6
            options.add("🔄 アビスカースの決め直し（シャード×$rerollShards 消費・所要1日・G費用なし）" to {
                if (partyShards < rerollShards) {
                    Toast.makeText(ctx, "〈アビスシャード〉が不足しています（必要:${rerollShards}個 / 所持:${partyShards}個）", Toast.LENGTH_LONG).show()
                } else {
                    val cands = RaxiaWorldRepository.rollAbyssCurseCandidates(pc, isSuhbarSpecial)
                    val chosen = cands.first()
                    if (RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_abyss_shard", "アビスシャード", rerollShards)) {
                        val refreshedBefore = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
                        val curA = refreshedBefore.armors[armorIdx]
                        val (newNote, newReq) = RaxiaWorldRepository.rerollSingleAbyssCurseInNote(curA.note, curA.reqStr, chosen)
                        val completedA = curA.copy(note = newNote, reqStr = newReq)
                        val order = RaxiaWorldRepository.enqueueArmorCraftOrder(
                            context = ctx,
                            pc = refreshedBefore,
                            armorIdx = armorIdx,
                            cost = 0,
                            requiredDays = 1,
                            modLabel = "アビスカース決め直し(${chosen.title})",
                            facilityName = if (isSuhbarSpecial) "スフバール秘伝アビス工房" else "アビス強化工房",
                            sourceTag = "自動/アビス強化",
                            extraDetailNote = "新カース: ${chosen.code} ${chosen.title}",
                            completedArmor = completedA
                        )
                        onStateChanged()
                        if (order != null) {
                            Toast.makeText(ctx, "🔄 「${curA.name}」のアビスカース決め直しを預けました（1日後［${order.readyDateLabel}］に自動受領・新カース:${chosen.title}）", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            })
        }

        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        val db = Sw25Database.getInstance(ctx)
        if (!abyssFocusOnly) {
            if (!a.note.contains("オーダーメイド") && a.reqStr > 1) {
                val orderCost = when (rank) { "A" -> 1000; "S" -> 3000; "SS" -> 6000; else -> 300 }
                val orderDays = if (rank == "SS") 5 else 3
                options.add("🔨 防具のオーダーメイド（必要筋力-1）— ${fmtNum(orderCost)}G［所要${orderDays}日］" to {
                    applyStandardArmorMod(ctx, pc, armorIdx, orderCost, orderDays, "防具オーダーメイド(必筋-1)") {
                        it.copy(reqStr = (it.reqStr - 1).coerceAtLeast(1), note = (it.note + " [オーダーメイド必筋-1]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }
            if (a.category != "盾" && !a.name.contains("+1") && rank != "SS") {
                val magCost = when (rank) { "A" -> 10000; "S" -> 20000; else -> 5000 }
                val magDays = if (rank == "S") 7 else 5
                options.add("✨ 魔法の鎧+1加工（防護点+1）— ${fmtNum(magCost)}G［所要${magDays}日］" to {
                    applyStandardArmorMod(ctx, pc, armorIdx, magCost, magDays, "魔法の鎧+1加工") {
                        it.copy(name = "${it.name}+1", defPoint = it.defPoint + 1, note = (it.note + " [魔法の鎧+1]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }
            if (a.category != "盾" && !a.name.contains("【防弾】")) {
                val bulletCost = when (rank) { "A" -> 3000; "S" -> 6000; "SS" -> 9000; else -> 1500 }
                val bulletDays = if (rank in setOf("S", "SS")) 5 else 3
                options.add("🛡 防弾加工の鎧（ガン・魔動機射撃の被ダメ軽減）— ${fmtNum(bulletCost)}G［所要${bulletDays}日］" to {
                    applyStandardArmorMod(ctx, pc, armorIdx, bulletCost, bulletDays, "防弾加工") {
                        it.copy(name = "【防弾】${it.name}", note = (it.note + " [防弾加工]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }
            if ((a.category == "金属鎧" || a.category == "盾") && !a.name.contains("【マナタイト】")) {
                val manaCost = when (rank) { "A" -> 10000; "S" -> 20000; "SS" -> 30000; else -> 5000 }
                val manaDays = when (rank) {
                    "SS" -> 14
                    "S" -> 10
                    else -> 7
                }
                options.add("💎 マナタイトの追加装甲（必筋+3・防護点+1）— ${fmtNum(manaCost)}G［所要${manaDays}日］" to {
                    applyStandardArmorMod(ctx, pc, armorIdx, manaCost, manaDays, "マナタイト追加装甲") {
                        it.copy(name = "【マナタイト】${it.name}", reqStr = it.reqStr + 3, defPoint = it.defPoint + 1, note = (it.note + " [マナタイト追加装甲]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }
            if (curRegId.startsWith("bullight_") && a.category == "盾" && !a.note.contains("コットンクラウンのクッション") && !a.name.startsWith("緩衝詰めの")) {
                val cottonCost = when (rank) { "A" -> 12000; "S" -> 24000; "SS" -> 36000; else -> 6000 }
                options.add("☁️ 〈コットンクラウンのクッション〉加工（盾防護点+1／被炎1点以上で焼失）— ${fmtNum(cottonCost)}G［ブルライト特産・所要2日］" to {
                    applyStandardArmorMod(ctx, pc, armorIdx, cottonCost, 2, "〈コットンクラウンのクッション〉加工") {
                        it.copy(name = "緩衝詰めの${it.name}", defPoint = it.defPoint + 1, note = (it.note + " [コットンクラウンのクッション]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }
            if (curRegId == "bullight_dikehorn" && a.category == "金属鎧" && (a.name.contains("スプリント") || a.name.contains("ラメラー")) && !a.note.contains("防寒・水氷被D-2")) {
                options.add("❄️ 〈ダイケホーン重装鎧〉防寒毛皮裏地改造（回避-1／極寒無効＆水・氷被ダメ-2）— 200G［ダイケホーン伝統・所要2日］" to {
                    applyStandardArmorMod(ctx, pc, armorIdx, 200, 2, "ダイケホーン防寒重装鎧改造") {
                        it.copy(name = "【ダイケホーン重装】${it.name}", evaMod = it.evaMod - 1, note = (it.note + " [防寒・水氷被D-2]").trim())
                    }.also { if (it) onStateChanged() }
                })
            }
            if (a.category == "盾" && !a.note.contains("フレックスグリップ") && !a.name.contains("フレックス") && a.name != "ナルザラント・グレートシールド") {
                val inSuhbar = MartialSchoolCatalog.isSchoolIdAvailableInRegion(db, "narzalant_soft_shield", curRegId)
                val enrolledSoftShield = MartialSchoolCatalog.isEnrolledInSchoolId(db, pc, "narzalant_soft_shield")
                val fgCost = when (rank) { "A" -> 500; "S" -> 1000; "SS" -> 1500; else -> 250 }
                val fgPrefix = if (inSuhbar && enrolledSoftShield) "🛡" else "🔒"
                val fgCond = when {
                    !inSuhbar -> "スフバール限定流派加工"
                    !enrolledSoftShield -> "要:ナルザラント柔盾活用術入門"
                    else -> "所要2日・+10名誉点"
                }
                options.add("$fgPrefix 〈フレックスグリップ〉加工（必筋+1）— ${fmtNum(fgCost)}G［$fgCond］" to {
                    if (!inSuhbar) {
                        Toast.makeText(ctx, "〈フレックスグリップ〉は伝授地『スフバール聖鉄鎖公国』限定の流派防具加工です", Toast.LENGTH_LONG).show()
                    } else if (!enrolledSoftShield) {
                        Toast.makeText(ctx, "先に【ナルザラント柔盾活用術】へ入門してください", Toast.LENGTH_LONG).show()
                    } else if (pc.remainingHonorPoints() < 10) {
                        Toast.makeText(ctx, "残名誉点が不足しています（必要:10点）", Toast.LENGTH_LONG).show()
                    } else {
                        applyStandardArmorMod(
                            ctx = ctx,
                            pc = pc,
                            armorIdx = armorIdx,
                            cost = fgCost,
                            requiredDays = 2,
                            label = "〈フレックスグリップ〉加工",
                            extraHonorEntry = com.example.sw25floating.character.HonorItemEntry("流派盾加工：〈フレックスグリップ〉（${a.name}）", 10)
                        ) {
                            it.copy(reqStr = it.reqStr + 1, note = (it.note + " [フレックスグリップ]").trim())
                        }.also { if (it) onStateChanged() }
                    }
                })
            }
        }

        StyledChoiceDialog.Builder(ctx)
            .setTitle("「${a.name}」($rank) の加工メニュー")
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                options[which].second.invoke()
            }
            .setNegativeButton("戻る", null)
            .show()
    }

    private fun executeArmorAbyssEnhancement(
        ctx: Context,
        pc: CharacterSheet,
        armorIdx: Int,
        enhanceCode: String,
        goldCost: Int,
        shardCost: Int,
        availableShards: Int,
        isSuhbarSpecial: Boolean,
        onStateChanged: () -> Unit
    ) {
        if (availableShards < shardCost) {
            Toast.makeText(ctx, "〈アビスシャード〉が不足しています（必要:${shardCost}個 / 所持:${availableShards}個）", Toast.LENGTH_LONG).show()
            return
        }
        if (pc.money < goldCost) {
            Toast.makeText(ctx, "${pc.characterName} の所持金が不足しています", Toast.LENGTH_LONG).show()
            return
        }
        val candidates = RaxiaWorldRepository.rollAbyssCurseCandidates(pc, isSuhbarSpecial)
        fun finalizeWithCurse(chosen: ArcaneRelicRaceCatalog.AbyssCurseEntry) {
            val checkPc = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
            if (checkPc.money < goldCost) {
                Toast.makeText(ctx, "${checkPc.characterName} の所持金が不足しています", Toast.LENGTH_LONG).show()
                return
            }
            if (!RaxiaWorldRepository.consumePartyItem(ctx, "gear_dx_abyss_shard", "アビスシャード", shardCost)) return
            val freshPc = CharacterRepository.loadAll(ctx).first { it.id == pc.id }
            val targetA = freshPc.armors[armorIdx]
            val abDays = if (RaxiaWorldRepository.countExistingAbyssEnhancements(targetA.note) == 0) 1 else 2
            val baseCode = enhanceCode.substringBefore(":")
            val subPick = enhanceCode.substringAfter(":", "")
            val completedA = RaxiaWorldRepository.applyAbyssEnhancementToArmor(targetA, baseCode, chosen, subPick)
            val order = RaxiaWorldRepository.enqueueArmorCraftOrder(
                context = ctx,
                pc = freshPc,
                armorIdx = armorIdx,
                cost = goldCost,
                requiredDays = abDays,
                modLabel = "防具アビス強化（シャード×$shardCost / カース:${chosen.title}）",
                facilityName = if (isSuhbarSpecial) "スフバール秘伝アビス工房" else "アビス強化工房",
                sourceTag = "自動/アビス強化",
                extraDetailNote = "カース: 【${chosen.code} ${chosen.title}】(${chosen.timing}) ${chosen.effect}",
                completedArmor = completedA
            ) ?: return
            onStateChanged()
            AlertDialog.Builder(ctx)
                .setTitle("🕳 防具のアビス強化を工房に預けました（所要${abDays}日）")
                .setMessage(
                    "「${targetA.name}」を『${order.regionName}』の工房に預けました。\n" +
                        "・完成予定: ${abDays}日後（${order.readyDateLabel}）\n" +
                        "※日数経過時にこの街にいれば自動で受領します（街を離れた場合は『${order.regionName}』を再訪した時点で自動受領）。\n\n" +
                        "宿るアビスカース:\n【${chosen.code} ${chosen.title}】(${chosen.timing})\n${chosen.effect}"
                )
                .setPositiveButton("OK", null)
                .setNeutralButton("⏩ ${abDays}日間滞在して今すぐ受領") { _, _ ->
                    RaxiaWorldRepository.advanceWorldHours(ctx, abDays * 24)
                    onStateChanged()
                }
                .show()
        }

        if (candidates.size == 1) {
            finalizeWithCurse(candidates.first())
        } else {
            val labels = candidates.map { "【${it.code} ${it.title}】(${it.timing})\n${it.effect}" }.toTypedArray()
            StyledChoiceDialog.Builder(ctx)
                .setTitle("⛓ 受け入れるアビスカースを選択")
                .setItems(labels) { _, idx -> finalizeWithCurse(candidates[idx]) }
                .setCancelable(false)
                .show()
        }
    }

    private fun applyStandardArmorMod(
        ctx: Context,
        pc: CharacterSheet,
        armorIdx: Int,
        cost: Int,
        requiredDays: Int,
        label: String,
        extraHonorEntry: com.example.sw25floating.character.HonorItemEntry? = null,
        transform: (com.example.sw25floating.character.ArmorEntry) -> com.example.sw25floating.character.ArmorEntry
    ): Boolean {
        val freshPc = CharacterRepository.loadAll(ctx).firstOrNull { it.id == pc.id } ?: pc
        if (armorIdx !in freshPc.armors.indices) return false
        if (freshPc.money < cost) {
            Toast.makeText(ctx, "${freshPc.characterName} の所持金が不足しています（必要:${fmtNum(cost)}G / 所持:${fmtNum(freshPc.money)}G）", Toast.LENGTH_LONG).show()
            return false
        }
        val oldA = freshPc.armors[armorIdx]
        val completedA = transform(oldA)
        val days = requiredDays.coerceAtLeast(1)
        val order = RaxiaWorldRepository.enqueueArmorCraftOrder(
            context = ctx,
            pc = freshPc,
            armorIdx = armorIdx,
            cost = cost,
            requiredDays = days,
            modLabel = label,
            facilityName = "鍛冶工房",
            sourceTag = "自動/鍛冶工房",
            extraHonorEntry = extraHonorEntry,
            completedArmor = completedA
        ) ?: return false

        Toast.makeText(
            ctx,
            "🔨 「${oldA.name}」の $label を『${order.regionName}』の工房に預けました！（${days}日後［${order.readyDateLabel}］に自動受領・別地域へ移動した場合は再訪時に自動受領）",
            Toast.LENGTH_LONG
        ).show()
        return true
    }

    // =========================================================================
    // 5. 闘技場ダイアログ（ジニアスタ闘技場・地下闘技場等）
    // =========================================================================
    fun showArenaDialog(
        ctx: Context,
        region: WorldRegion,
        facility: WorldFacility
    ) {
        if (region.id == "bullight_yushiz") {
            AlertDialog.Builder(ctx)
                .setTitle("⚔️ ${facility.name}")
                .setMessage("『七色のマナ』公式決闘“魔技戦”（事前魔法禁止・死亡保護結界あり）や中央区「魔法アリーナ」の公式興行戦に挑戦できます。")
                .setPositiveButton("🕊 公式シナリオ②『自由の名の下に』（魔技戦イベント）へ") { _, _ ->
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, com.example.sw25floating.scenario.YushizAcademyEngine.SCENARIO_YSZ2_ID)
                    )
                }
                .setNeutralButton("🏟 中央区「魔法アリーナ」ランク興行戦") { _, _ ->
                    showStandardArenaTiers(ctx, region, facility)
                }
                .setNegativeButton("閉じる", null)
                .show()
            return
        }
        if (region.id == "kolgana_vice_city") {
            AlertDialog.Builder(ctx)
                .setTitle("🏟 ${facility.name}")
                .setMessage("常夜紅城の地下格闘場では、連勝を重ねることで4人の実力者のひとり“紅霧の”ナグーザーバラ本人を引きずり出すことができます！")
                .setPositiveButton("🐉 常夜紅城・地下格闘場（本編イベント）へ突入") { _, _ ->
                    ctx.startActivity(
                        Intent(ctx, GmScenarioActivity::class.java)
                            .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, ViceCityCampaignEngine.SCENARIO_ID)
                            .putExtra(GmScenarioActivity.EXTRA_FOCUS_NPC_TARGET, "P41_arena")
                    )
                }
                .setNeutralButton("⚔ 通常の模擬興行戦を行う") { _, _ ->
                    showStandardArenaTiers(ctx, region, facility)
                }
                .setNegativeButton("閉じる", null)
                .show()
            return
        }
        AlertDialog.Builder(ctx)
            .setTitle("🏟 ${facility.name}")
            .setMessage(
                "『バトルマスタリー』公式ルール準拠の『アルフレイムの闘技場』フル興行モードに挑戦できます！\n\n" +
                    "・闘技場レベル［AL］・栄光点＆悪評点・全7ランク昇格\n" +
                    "・街角イベント表 D66（全36種）＆ 交流NPC 4名の親交ボーナス\n" +
                    "・ボス／ザコオーダー表 ＆ 戦場レギュレーション全5種 ＆ 魔物行動指針1d6\n" +
                    "・栄光アイテム全24種 交換ショップ"
            )
            .setPositiveButton("🏟 『アルフレイムの闘技場』公式興行モードへ") { _, _ ->
                ctx.startActivity(
                    Intent(ctx, GmScenarioActivity::class.java)
                        .putExtra(GmScenarioActivity.EXTRA_SCENARIO_ID, com.example.sw25floating.scenario.BattleMasteryArenaEngine.SCENARIO_ID)
                )
            }
            .setNeutralButton("⚔ 簡易模擬戦を行う") { _, _ ->
                showStandardArenaTiers(ctx, region, facility)
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    private fun showStandardArenaTiers(
        ctx: Context,
        region: WorldRegion,
        facility: WorldFacility
    ) {
        val db = Sw25Database.getInstance(ctx)
        val tiers = listOf(
            Triple("🥉 新鋭・ブロードソード級興行（推奨Lv.2〜4）", 3, 500 to 10),
            Triple("🥈 熟練・グレートソード級興行（推奨Lv.5〜7）", 6, 1500 to 25),
            Triple("🥇 満月決闘大会・ハイペリオン級（推奨Lv.8〜11）", 9, 3800 to 50),
            Triple("👑 伝説・〈始まりの剣〉級特別決戦（推奨Lv.12〜15）", 13, 8500 to 100)
        )
        val labels = tiers.map { (name, _, rew) ->
            "$name\n  勝利賞金(1人): ${fmtNum(rew.first)}G ／ 名誉+${rew.second}点"
        }.toTypedArray()

        StyledChoiceDialog.Builder(ctx)
            .setTitle("🏟 ${facility.name}")
            .setItems(labels) { _, idx ->
                val (tTitle, targetLv, rew) = tiers[idx]
                val pool = db.searchMonsters(minLv = (targetLv - 1).coerceAtLeast(1), maxLv = targetLv + 1)
                    .filter { it.category in setOf("幻獣", "魔動機", "蛮族", "動物") }
                    .ifEmpty { db.searchMonsters(minLv = 1, maxLv = 15) }
                val foe = pool.random()
                val payload = WorldCombatPayload(
                    sourceKind = "arena_match",
                    referenceId = "arena_${region.id}_$idx",
                    title = "【闘技場】$tTitle vs ${foe.name}",
                    regionId = region.id,
                    monsterIds = listOf(foe.id to 1),
                    swordShardsOnLeader = 0,
                    suggestedGoldPerPc = rew.first,
                    suggestedExpPerPc = foe.level * 100,
                    suggestedHonor = rew.second
                )
                ctx.startActivity(
                    Intent(ctx, CombatActivity::class.java)
                        .putExtra(CombatActivity.EXTRA_WORLD_ENCOUNTER_JSON, payload.toJsonString())
                )
            }
            .setNegativeButton("閉じる", null)
            .show()
    }

    /**
     * 『鉄道の都キングスフォール』p.42〜43 城壁環状線（環城線）＆首都東西線 乗車・時刻表ダイアログ
     */
    fun showKingsfallTransitDialog(ctx: Context, onStateChanged: () -> Unit) {
        val party = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
        val pSize = party.size.coerceAtLeast(1)
        val cal = RaxiaWorldRepository.loadCalendar(ctx)
        val hasPass = RaxiaWorldRepository.countPartyItem(party, "kf_itm_ring_pass_1d", "環城線・1日フリーパス") >= pSize ||
            RaxiaWorldRepository.countPartyItem(party, "kf_itm_ring_pass_1m", "環城線・1ヶ月定期パス") >= pSize ||
            RaxiaWorldRepository.countPartyItem(party, "kf_itm_guild_free_pass", "冒険者無料鉄道パス") >= 1
        val isOperatingHours = cal.hour in 6..23
        val swordStatus = if (cal.hour in 6..19) {
            "日中巡回中（環城線内回り・外回りの“特別車両”に〈守りの剣〉6本が連結巡回中！）"
        } else {
            "夜間安置中（〈守りの剣〉特別車両は主要駅の厳重な安置室へ格納中）"
        }
        val twinActive = if ((cal.month / 3) % 2 == 0) "青のアルフェント駅（直近のザルファー戦車祭：青組勝利！）"
        else "赤のベラフェント駅（直近のザルファー戦車祭：赤組勝利！）"

        val stations = listOf(
            "① グランドターミナル駅（11階複合駅舎・ギルド・百貨店・議事堂）",
            "② 北東・トライネヤ駅（服飾芸術街・歌声工房・アステリア神殿）",
            "③ 北部・アウンガルテン駅（最大手ギルド〈智恵の鍵〉・遺跡群学究院）",
            "④ カルメンテ駅（高炉製鉄街・サンビアード重工）",
            "⑤ 西部・グロッソ港駅（魚河岸・〈月と錨亭〉・ハルーラ双灯台）",
            "⑥ 南西・双子駅［現在停車: ${twinActive}］",
            "⑦ ゾルウォンド駅［屑鉄町駅］（魔動機スクラップ＆掘り出し物市）",
            "⑧ 南東・ガグホーゲン＆ホルン駅（石火消防隊・香辛料街・〈ピックオブデドロンド〉）",
            "⑨ 首都東西線・中央平和公園駅（ザークルセス討伐騎士像・天誅祭会場）"
        )
        val farePerRide = if (hasPass) 0 else 5 * pSize
        val passLabel = if (hasPass) "🎫 パス所持（運賃無料）" else "切符 5G×${pSize}名 = ${farePerRide}G"
        val options = stations.map { "🚃 ${it} へ移動（${passLabel} ／ 約1時間経過）" } +
            listOf("🎫 環城線・1日フリーパスを全員分購入する（10G×${pSize}名 = ${10 * pSize}G）")

        StyledChoiceDialog.show(
            context = ctx,
            title = "🚂 キングスフォール都内鉄道（06:00〜23:55運行・30分間隔）\n🛡 ${swordStatus}",
            options = options
        ) { idx ->
            if (idx == stations.size) {
                val cost = 10 * pSize
                val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
                    ctx, cost, "環城線・1日フリーパス全員分購入", "自動/都内鉄道",
                    RaxiaWorldRepository.isSplitFareEnabled(ctx)
                )
                if (!ok) {
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    return@show
                }
                val fresh = CharacterRepository.loadPartyMembers(ctx).ifEmpty { CharacterRepository.loadAll(ctx).take(1) }
                for (pc in fresh) {
                    val inv = RaxiaWorldRepository.addInventoryItem(
                        pc.ownedInventory.toMutableList(),
                        "kf_itm_ring_pass_1d", "環城線・1日フリーパス", "gear", "乗車券・通行証", 10, 1
                    )
                    CharacterRepository.upsert(ctx, pc.copy(ownedInventory = inv))
                }
                onStateChanged()
                Toast.makeText(ctx, "🎫 パーティ全員分の〈環城線・1日フリーパス〉を購入しました！", Toast.LENGTH_LONG).show()
                return@show
            }

            if (!isOperatingHours) {
                Toast.makeText(ctx, "現在は深夜（00:00〜05:59）のため環城線・首都東西線は運休中です（始発06:00）。宿屋で朝まで休むか徒歩移動してください。", Toast.LENGTH_LONG).show()
                return@show
            }
            if (farePerRide > 0) {
                val (ok, msg) = RaxiaWorldRepository.settlePartyExpense(
                    ctx, farePerRide, "キングスフォール都内魔動列車運賃", "自動/都内鉄道",
                    RaxiaWorldRepository.isSplitFareEnabled(ctx)
                )
                if (!ok) {
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    return@show
                }
            }
            val destName = stations[idx].substringBefore("（").substringBefore("［")
            val nextCal = RaxiaWorldRepository.advanceWorldHours(ctx, 1)
            RaxiaWorldRepository.appendTravelLog(ctx, "【環城線】魔動列車で『${destName}』へ移動した（${nextCal.formatDisplay()}）。")
            onStateChanged()
            Toast.makeText(ctx, "🚃 魔動列車に揺られて『${destName}』へ到着しました！（+1時間経過）", Toast.LENGTH_LONG).show()
        }
    }

    private fun recoverDemonsLineFatigueFromWorld(ctx: Context, steps: Int) {
        val db = Sw25Database.getInstance(ctx)
        val kvKey = "sw25_scenario_state_v1_demons_line_openworld_campaign"
        val raw = db.getKv(kvKey, "")
        if (raw.isBlank()) return
        try {
            val obj = JSONObject(raw)
            val counters = obj.optJSONObject("counters") ?: return
            for (k in counters.keys().asSequence().toList()) {
                if (k.startsWith("dl_fatigue_")) {
                    val cur = counters.optInt(k, 0)
                    counters.put(k, (cur - steps).coerceAtLeast(0))
                }
            }
            db.setKv(kvKey, obj.toString())
        } catch (_: Exception) {
        }
    }
}
