package com.example.sw25floating.world

import android.content.Context
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.HonorItemEntry
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.character.OwnedItemEntry
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldMacroRegion
import com.example.sw25floating.data.WorldNpc
import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.data.WorldRoute
import org.json.JSONArray
import org.json.JSONObject
import java.util.PriorityQueue
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * ラクシア世界の状態管理・都市間移動計算・神聖魔法勢力圏・シャロウアビス探索・武具＆アビス強化エンジン
 * - 基本ルールブックDXを土台としつつ、既存サプリメント（ET / ML / MA / AR / OPB）および今後の地域サプリ（priority優先）に完全準拠
 */
object RaxiaWorldRepository {

    private const val KV_CALENDAR = "raxia_world_calendar_v1"
    private const val KV_PARTY_REGION = "raxia_party_region_id_v1"
    private const val KV_SHRINES = "raxia_built_shrines_v1"
    private const val KV_SHALLOW_ABYSSES = "raxia_shallow_abysses_v1"
    private const val KV_GUILD_QUESTS = "raxia_guild_quests_v1"
    private const val KV_TRAVEL_LOGS = "raxia_travel_logs_v1"
    private const val KV_SPLIT_FARE = "raxia_travel_split_fare_v1"
    private const val KV_PENDING_VICTORY = "raxia_pending_combat_victory_v1"
    const val KV_BARGAIN_BOUGHT_PREFIX = "raxia_bargain_abyss_bought_"

    private val ABYSS_WARP_TABLE = listOf(
        "空が赤紫のオーロラに覆われ、常に微かな耳鳴りと金属臭が漂う",
        "重力がわずかに歪み、砕けた石片や水滴が宙に静止している",
        "周囲の植物や建材が黒曜石のような結晶に侵食されている",
        "時間の感覚が乱れ、遠くから鈴の音と魔神語の囁きが反響する",
        "地面に幾何学模様の亀裂が走り、青白い魔力の霧が噴き出している",
        "昼夜が逆転した闇のドームが広がり、血色の月影が浮かぶ"
    )

    // =========================================================================
    // カレンダー ＆ 現在地管理
    // =========================================================================
    fun loadCalendar(context: Context): RaxiaCalendarState {
        val raw = Sw25Database.getInstance(context).getKv(KV_CALENDAR, "")
        return RaxiaCalendarState.fromJson(raw)
    }

    enum class LivingExpenseMode {
        /** 町・拠点滞在中（日常を過ごす、工房鍛冶・待機・施設利用・都市シナリオ等） */
        TOWN_STAY,
        /** 移動中（拠点間ルート移動、乗継旅、街道キャラバン・都市間行軍・道中迂回等） */
        TRAVELING,
        /** 宿屋での有料宿泊プラン（1泊プラン・1週間滞在パック等）で宿泊・生活費を決済済み */
        COVERED_BY_INN
    }

    data class LivingExpenseSettlement(
        val daysElapsed: Int,
        val mode: LivingExpenseMode,
        val contextLabel: String,
        val totalGoldRequested: Int,
        val totalGoldPaid: Int,
        val unpaidShortfallGold: Int,
        val rationsConsumedDays: Int,
        val capsulesConsumed: Int,
        val summaryLine: String
    )

    @Volatile
    var lastLivingExpenseSettlement: LivingExpenseSettlement? = null

    fun isUrbanSettlement(region: WorldRegion?): Boolean {
        val rt = region?.regionType ?: "town"
        return rt !in setOf("ruin", "labyrinth", "wilderness", "abyss", "dungeon")
    }

    fun isMajorMetropolis(region: WorldRegion?): Boolean {
        val rt = region?.regionType ?: "town"
        return rt in setOf("capital", "city", "floating", "arena")
    }

    /**
     * 町滞在時の1人1日あたり生活費（宿・食事・都市滞在雑費）
     * - 大都市・首都（capital / city / floating / arena）: 一般PC 20G/日、ルーンフォーク 12G/日
     * - 一般の町・砦・開拓地（town / fort / frontier）: 一般PC 15G/日、ルーンフォーク 9G/日
     */
    fun dailyTownLivingCostPerPc(pc: CharacterSheet, region: WorldRegion?): Int {
        val isRf = pc.race.contains("ルーンフォーク")
        return if (isMajorMetropolis(region)) {
            if (isRf) 12 else 20
        } else {
            if (isRf) 9 else 15
        }
    }

    /**
     * 現在のパーティに対する「町滞在時の生活費（1日）」と「移動中の生活費（1日）」の比較サマリー文字列
     */
    fun estimatePartyDailyLivingSummary(context: Context, region: WorldRegion?): String {
        val all = CharacterRepository.loadAll(context)
        val party = all.filter { it.inParty }.ifEmpty { all.take(1) }
        if (party.isEmpty()) return "🏠 町滞在: 15〜20G/日 ｜ ⛺ 移動中: 保存食+3G/日（食料なし10G/日）"

        val urban = isUrbanSettlement(region)
        val townTierLabel = when {
            !urban -> "現地野営"
            isMajorMetropolis(region) -> "大都市"
            else -> "町・砦"
        }
        val townDailyTotal: Int = if (urban) {
            party.sumOf { pc -> dailyTownLivingCostPerPc(pc, region) }
        } else {
            party.sumOf { pc -> val c: Int = if (pc.race.contains("ルーンフォーク")) 10 else 8; c }
        }

        val travelWithRationsTotal: Int = party.sumOf { pc -> val c: Int = if (pc.race.contains("ルーンフォーク")) 2 else 3; c }
        val travelNoRationsTotal = party.size * 10
        return "🏠 滞在生活費(${townTierLabel}): 計${townDailyTotal}G/日 ｜ ⛺ 移動中生活費: 計${travelWithRationsTotal}G/日+携行食（食料なし時 計${travelNoRationsTotal}G/日）"
    }

    /**
     * 移動中・野営滞在時の1人1日分の携行食（保存食1日分、または保存食1週間分の開封、ルーンフォークは栄養カプセル）を消費する
     */
    private fun consumeOneDayProvisionForPc(context: Context, isRunefolk: Boolean): Boolean {
        if (isRunefolk) {
            return consumePartyItem(context, "gear_dx_nutrition_capsule", "栄養カプセル", 1)
        }
        if (consumePartyItem(context, "gear_dx_rations_1d", "保存食（1日分）", 1)) {
            return true
        }
        // 保存食（1週間分）があれば1個開封して1日分を消費し、残り6日分を保存食（1日分）として所持品に戻す
        val all = CharacterRepository.loadAll(context)
        val party = all.filter { it.inParty }.ifEmpty { all.take(1) }
        for (pc in party) {
            val idx = pc.ownedInventory.indexOfFirst {
                (it.itemId == "gear_dx_rations_1w" || it.name == "保存食（1週間分）" || it.name == "〈保存食（1週間分）〉") && it.quantity > 0
            }
            if (idx >= 0) {
                val mutableInv = pc.ownedInventory.toMutableList()
                val cur = mutableInv[idx]
                if (cur.quantity <= 1) {
                    mutableInv.removeAt(idx)
                } else {
                    mutableInv[idx] = cur.copy(quantity = cur.quantity - 1)
                }
                addInventoryItem(
                    list = mutableInv,
                    itemId = "gear_dx_rations_1d",
                    name = "保存食（1日分）",
                    kind = "gear",
                    subCat = "野営・生活道具",
                    unitPrice = 7,
                    addQty = 6
                )
                CharacterRepository.upsert(context, pc.copy(ownedInventory = mutableInv))
                return true
            }
        }
        return false
    }

    private fun settleElapsedDaysLivingExpense(
        context: Context,
        daysElapsed: Int,
        mode: LivingExpenseMode
    ): LivingExpenseSettlement? {
        if (daysElapsed <= 0 || mode == LivingExpenseMode.COVERED_BY_INN) {
            lastLivingExpenseSettlement = null
            return null
        }
        val allInitial = CharacterRepository.loadAll(context)
        val initialParty = allInitial.filter { it.inParty }.ifEmpty { allInitial.take(1) }
        if (initialParty.isEmpty()) {
            lastLivingExpenseSettlement = null
            return null
        }

        val db = Sw25Database.getInstance(context)
        val curRegId = getCurrentPartyRegionId(context)
        val curReg = db.loadWorldRegions().firstOrNull { it.id == curRegId }
        val regShort = curReg?.name?.substringBefore("（") ?: "現在地"

        val urbanStay = mode == LivingExpenseMode.TOWN_STAY && isUrbanSettlement(curReg)
        val perPcRequired = IntArray(initialParty.size)
        var rationsUsed = 0
        var capsulesUsed = 0

        val contextLabel: String
        val assetSourceTag: String
        val logBadgeTag: String

        if (urbanStay) {
            val tier = if (isMajorMetropolis(curReg)) "大都市" else "町・砦"
            contextLabel = "${regShort}滞在($tier)"
            assetSourceTag = "自動/生活費(町)"
            logBadgeTag = "生活費(町)"
            for (i in initialParty.indices) {
                perPcRequired[i] = dailyTownLivingCostPerPc(initialParty[i], curReg) * daysElapsed
            }
        } else if (mode == LivingExpenseMode.TRAVELING) {
            contextLabel = "移動中(道中・野営)"
            assetSourceTag = "自動/生活費(移動中)"
            logBadgeTag = "生活費(移動中)"
            for (day in 1..daysElapsed) {
                for (i in initialParty.indices) {
                    val isRf = initialParty[i].race.contains("ルーンフォーク")
                    val usedProv = consumeOneDayProvisionForPc(context, isRf)
                    if (usedProv) {
                        if (isRf) capsulesUsed++ else rationsUsed++
                        perPcRequired[i] += if (isRf) 2 else 3
                    } else {
                        perPcRequired[i] += 10
                    }
                }
            }
        } else {
            // 野外・遺跡・迷宮エリアでの現地滞在（町ではないため野営生活費を適用）
            contextLabel = "${regShort}(現地野営)"
            assetSourceTag = "自動/生活費(野営)"
            logBadgeTag = "生活費(野営)"
            for (day in 1..daysElapsed) {
                for (i in initialParty.indices) {
                    val isRf = initialParty[i].race.contains("ルーンフォーク")
                    val usedProv = consumeOneDayProvisionForPc(context, isRf)
                    if (usedProv) {
                        if (isRf) capsulesUsed++ else rationsUsed++
                        perPcRequired[i] += 2
                    } else {
                        perPcRequired[i] += if (isRf) 10 else 8
                    }
                }
            }
        }

        // 携行食消費後の最新シートを再取得して所持金を精算（不足分は仲間が自動立て替え、パーティ全体でも不足なら0G下限で安全精算）
        val refreshedAll = CharacterRepository.loadAll(context)
        val party = initialParty.map { oldPc -> refreshedAll.firstOrNull { it.id == oldPc.id } ?: oldPc }
        val totalRequested = perPcRequired.sum()
        val deductions = IntArray(party.size) { i -> minOf(perPcRequired[i], party[i].money.coerceAtLeast(0)) }
        var remainingNeed = totalRequested - deductions.sum()
        if (remainingNeed > 0 && party.size > 1) {
            for (i in party.indices) {
                val room = (party[i].money - deductions[i]).coerceAtLeast(0)
                if (room > 0) {
                    val cover = minOf(room, remainingNeed)
                    deductions[i] += cover
                    remainingNeed -= cover
                    if (remainingNeed == 0) break
                }
            }
        }

        val totalPaid = deductions.sum()
        val shortfall = (totalRequested - totalPaid).coerceAtLeast(0)
        val provParts = mutableListOf<String>()
        if (rationsUsed > 0) provParts.add("保存食${rationsUsed}食消費")
        if (capsulesUsed > 0) provParts.add("栄養カプセル${capsulesUsed}粒消費")
        val provSuffix = if (provParts.isNotEmpty()) "・${provParts.joinToString("/")}" else ""
        val shortSuffix = if (shortfall > 0) "（資金不足により${shortfall}G切り詰め）" else ""

        val ts = CharacterRepository.nowTimestamp()
        for (i in party.indices) {
            val cost = deductions[i]
            if (cost > 0) {
                val pc = party[i]
                val coveredOther = cost > perPcRequired[i]
                val shareNote = if (coveredOther) "（仲間立替含む）" else ""
                val updated = pc.withAppendedAssetLog(
                    timestamp = ts,
                    source = assetSourceTag,
                    moneyDelta = -cost,
                    reason = "${contextLabel} ${daysElapsed}日分の生活費${provSuffix}${shareNote}",
                    newMoney = (pc.money - cost).coerceAtLeast(0)
                )
                CharacterRepository.upsert(context, updated)
                PresetRepository.onCharacterSaved(context, updated)
            }
        }

        val summary = "💸 ${logBadgeTag}（${daysElapsed}日経過・${contextLabel}）: 計 -${totalPaid}G${provSuffix}${shortSuffix}"
        appendTravelLog(
            context,
            "【${logBadgeTag}】${contextLabel} ${daysElapsed}日経過に伴い生活費を精算（-${totalPaid}G${provSuffix}${shortSuffix}）。"
        )

        val result = LivingExpenseSettlement(
            daysElapsed = daysElapsed,
            mode = mode,
            contextLabel = contextLabel,
            totalGoldRequested = totalRequested,
            totalGoldPaid = totalPaid,
            unpaidShortfallGold = shortfall,
            rationsConsumedDays = rationsUsed,
            capsulesConsumed = capsulesUsed,
            summaryLine = summary
        )
        lastLivingExpenseSettlement = result
        return result
    }

    fun saveCalendar(context: Context, state: RaxiaCalendarState) {
        Sw25Database.getInstance(context).setKv(KV_CALENDAR, state.toJson().toString())
    }

    fun advanceWorldHours(
        context: Context,
        hours: Int,
        expenseMode: LivingExpenseMode = LivingExpenseMode.TOWN_STAY
    ): RaxiaCalendarState {
        val before = loadCalendar(context)
        val updated = before.advanceHours(hours)
        saveCalendar(context, updated)
        val crossedDays = before.countMorning6AmBoundariesCrossedTo(updated)
        if (crossedDays > 0) {
            settleElapsedDaysLivingExpense(context, crossedDays, expenseMode)
        } else {
            lastLivingExpenseSettlement = null
        }
        // 移動中（TRAVELING）は出発元の街を離れている最中のため道中受領せず、到着時の setPartyRegion で到着先を判定する
        if (expenseMode != LivingExpenseMode.TRAVELING) {
            tryAutoDeliverReadyCraftOrders(context, showToast = true)
        }
        return updated
    }

    fun restUntilMorning6Am(
        context: Context,
        expenseMode: LivingExpenseMode = LivingExpenseMode.TOWN_STAY
    ): RaxiaCalendarState {
        val before = loadCalendar(context)
        val (updated, _) = before.restUntilMorning6Am()
        saveCalendar(context, updated)
        val crossedDays = before.countMorning6AmBoundariesCrossedTo(updated)
        if (crossedDays > 0) {
            settleElapsedDaysLivingExpense(context, crossedDays, expenseMode)
        } else {
            lastLivingExpenseSettlement = null
        }
        // 移動中（TRAVELING）は出発元の街を離れている最中のため道中受領せず、到着時の setPartyRegion で到着先を判定する
        if (expenseMode != LivingExpenseMode.TRAVELING) {
            tryAutoDeliverReadyCraftOrders(context, showToast = true)
        }
        return updated
    }

    fun isSplitFareEnabled(context: Context): Boolean =
        Sw25Database.getInstance(context).getKv(KV_SPLIT_FARE, "true") != "false"

    fun setSplitFareEnabled(context: Context, split: Boolean) {
        Sw25Database.getInstance(context).setKv(KV_SPLIT_FARE, if (split) "true" else "false")
    }

    fun getCurrentPartyRegionId(context: Context): String {
        val db = Sw25Database.getInstance(context)
        val saved = db.getKv(KV_PARTY_REGION, "")
        if (saved.isNotBlank()) return db.resolveCanonicalRegionId(saved)
        val partyFirst = CharacterRepository.loadAll(context).firstOrNull { it.inParty }
            ?: CharacterRepository.loadAll(context).firstOrNull()
        val resolved = db.resolveCanonicalRegionId(partyFirst?.currentRegionId ?: "bullight_harves")
        db.setKv(KV_PARTY_REGION, resolved)
        return resolved
    }

    fun setPartyRegion(context: Context, regionId: String) {
        val db = Sw25Database.getInstance(context)
        val canonical = db.resolveCanonicalRegionId(regionId)
        db.setKv(KV_PARTY_REGION, canonical)
        val all = CharacterRepository.loadAll(context)
        val targets = all.filter { it.inParty }.ifEmpty { all.take(1) }
        for (pc in targets) {
            if (pc.currentRegionId != canonical) {
                CharacterRepository.upsert(context, pc.copy(currentRegionId = canonical))
            }
        }
        // 加工を依頼した町を離れていた場合、その町を再訪した時点で完成済みの品物を自動受領する
        tryAutoDeliverReadyCraftOrders(context, showToast = true)
    }

    fun loadTravelLogs(context: Context): List<String> {
        val raw = Sw25Database.getInstance(context).getKv(KV_TRAVEL_LOGS, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun appendTravelLog(context: Context, line: String) {
        val cal = loadCalendar(context)
        val stamped = "[${cal.month}/${cal.day} ${String.format("%02d:00", cal.hour)}] $line"
        val updated = (listOf(stamped) + loadTravelLogs(context)).take(40)
        val arr = JSONArray().apply { updated.forEach { put(it) } }
        Sw25Database.getInstance(context).setKv(KV_TRAVEL_LOGS, arr.toString())
    }

    // =========================================================================
    // 神聖魔法の勢力圏 ＆ ほこら管理（DX p.103-104, 311-314 / メイガスアーツ27神対応）
    // =========================================================================
    fun loadBuiltShrines(context: Context): Map<String, Set<String>> {
        val raw = Sw25Database.getInstance(context).getKv(KV_SHRINES, "{}")
        val out = mutableMapOf<String, Set<String>>()
        try {
            val obj = JSONObject(raw)
            for (regKey in obj.keys()) {
                val arr = obj.optJSONArray(regKey) ?: continue
                val gods = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
                out[regKey] = gods
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun buildShrineInRegion(context: Context, regionId: String, godName: String) {
        val current = loadBuiltShrines(context).toMutableMap()
        val updatedSet = (current[regionId] ?: emptySet()) + godName
        current[regionId] = updatedSet
        val obj = JSONObject()
        current.forEach { (rId, set) ->
            obj.put(rId, JSONArray().apply { set.forEach { put(it) } })
        }
        Sw25Database.getInstance(context).setKv(KV_SHRINES, obj.toString())
    }

    fun evaluatePartyDivineSpheres(
        context: Context,
        region: WorldRegion,
        macro: WorldMacroRegion?
    ): List<DivineSphereStatus> {
        val db = Sw25Database.getInstance(context)
        val godRanks = db.loadGodRanksMap()
        val shrinesHere = loadBuiltShrines(context)[region.id] ?: emptySet()
        val party = CharacterRepository.loadPartyMembers(context)
        val priests = party.filter { it.skillLevel("lvPri") > 0 }
        if (priests.isEmpty()) return emptyList()

        val continent = macro?.continent ?: "アルフレイム大陸"
        val macroId = region.macroRegionId

        return priests.map { pc ->
            val rawFaith = pc.faith.trim().ifBlank { "“始祖神”ライフォス（未設定）" }
            val matchedEntry = godRanks.entries.firstOrNull { (gName, _) ->
                gName == rawFaith || gName.contains(rawFaith) || rawFaith.contains(gName.substringAfter("”", gName))
            }
            val canonicalGod = matchedEntry?.key ?: rawFaith
            val rank = matchedEntry?.value ?: when {
                rawFaith.contains("フルシル") || rawFaith.contains("ストラスフォード") ||
                    rawFaith.contains("サドゥール") || rawFaith.contains("メイガル") -> "小神"
                rawFaith.contains("ライフォス") || rawFaith.contains("ティダン") ||
                    rawFaith.contains("キルヒア") || rawFaith.contains("アステリア") ||
                    rawFaith.contains("グレンダール") || rawFaith.contains("ダルクレム") ||
                    rawFaith.contains("ガメル") -> "古代神"
                else -> "大神"
            }

            val baseExtra = when (rank) {
                "古代神" -> 0
                "大神" -> {
                    if (continent == "アルフレイム大陸" && region.id != "kolgana_the_abyss") 0 else 1
                }
                else -> {
                    val inMinorSphere = when {
                        canonicalGod.contains("フルシル") -> macroId == "bullight"
                        canonicalGod.contains("ストラスフォード") -> macroId == "dorden" || region.id == "bullight_rajaha"
                        canonicalGod.contains("サドゥール") -> true // 放浪神：旅路にある限り勢力圏扱い
                        canonicalGod.contains("メイガル") -> region.regionType in setOf("capital", "city") || region.id == "kolgana_vice_city"
                        macro != null && macro.localGods.any { it.contains(rawFaith) || rawFaith.contains(it) } -> true
                        else -> false
                    }
                    if (inMinorSphere) 0 else 2
                }
            }

            val hasPurificationSymbol = pc.accessories.any { it.name.contains("浄化の聖印") } ||
                pc.ownedInventory.any { it.quantity > 0 && it.name.contains("浄化の聖印") }
            val hasShrine = shrinesHere.any { it == canonicalGod || it.contains(rawFaith) || rawFaith.contains(it) }

            val mitigation = when {
                baseExtra == 0 -> ""
                hasPurificationSymbol -> "〈浄化の聖印〉所持により圏外MP増加を無効化"
                hasShrine -> "この地に建立した「ほこら(半径1km)」によりMP増加なし"
                else -> ""
            }
            val effectiveExtra = if (mitigation.isNotEmpty()) 0 else baseExtra
            val desc = when {
                baseExtra == 0 -> "勢力圏内（神聖魔法の消費MP増加なし）"
                effectiveExtra == 0 -> "本来は勢力圏外(+${baseExtra})ですが、${mitigation}（MP+0）"
                else -> "勢力圏外：神聖魔法の消費MP +${effectiveExtra}点（神殿での「ほこら」建立[1,000G/3日]または〈浄化の聖印〉で解消可）"
            }

            DivineSphereStatus(
                pcName = pc.characterName,
                priestLv = pc.skillLevel("lvPri"),
                godName = canonicalGod,
                godRank = rank,
                baseExtraMp = baseExtra,
                effectiveExtraMp = effectiveExtra,
                mitigationNote = mitigation,
                explanation = desc
            )
        }
    }

    // =========================================================================
    // 多様な移動手段＆マルチホップ最短・最安・最安全経路プランナー
    // =========================================================================
    fun findDirectRouteOptions(
        db: Sw25Database,
        fromRegionId: String,
        toRegionId: String,
        party: List<CharacterSheet>
    ): List<WorldRoute> {
        if (fromRegionId == toRegionId) return emptyList()
        val allRoutes = db.loadWorldRoutes()
        val direct = allRoutes.filter { rt ->
            (rt.fromRegionId == fromRegionId && rt.toRegionId == toRegionId) ||
                (rt.bidirectional && rt.toRegionId == fromRegionId && rt.fromRegionId == toRegionId)
        }.toMutableList()

        // 陸路がある区間でパーティが契約騎獣または魔動ミニバイクを保有している場合、「騎獣・魔動バイク巡航」を自動追加
        val hasLandEdge = direct.any { it.transportMode in setOf("walk", "stagecoach", "wagon_charter") }
        val partyHasMount = party.any { it.mountConfig.enabled && it.mountConfig.mountId.isNotBlank() }
        if (hasLandEdge && direct.none { it.transportMode == "mount" }) {
            val baseHours = direct.filter { it.transportMode in setOf("walk", "stagecoach", "wagon_charter") }
                .maxOfOrNull { it.hours } ?: 16
            val baseDanger = direct.minOfOrNull { it.dangerRate } ?: 12
            val mountHours = (baseHours * 0.45).roundToInt().coerceAtLeast(2)
            val reqHint = if (partyHasMount) "★契約騎獣・魔動バイク同行中（利用可）" else "※契約騎獣または魔動ミニバイク所持時に推奨"
            direct.add(
                WorldRoute(
                    id = "auto_mount_${fromRegionId}_$toRegionId",
                    fromRegionId = fromRegionId,
                    toRegionId = toRegionId,
                    transportMode = "mount",
                    routeName = "契約騎獣・魔動バイク機動巡航",
                    hours = mountHours,
                    costPerPerson = 0,
                    charterCostGroup = 0,
                    dangerRate = (baseDanger - 3).coerceAtLeast(5),
                    encounterTags = direct.first().encounterTags,
                    reqNote = reqHint,
                    description = "パーティの騎獣や魔動バイクを駆って街道を高速踏破します（運賃0G）。"
                )
            )
        }

        // 小型飛空船チャーター（DX p.259: 1日20,000G〜 クルー1チーム込）を長距離直行オプションとして算出
        val regionsById = db.loadWorldRegions().associateBy { it.id }
        val fromReg = regionsById[fromRegionId]
        val toReg = regionsById[toRegionId]
        if (fromReg != null && toReg != null &&
            toReg.id != "kolgana_the_abyss" && fromReg.id != "kolgana_the_abyss" &&
            direct.none { it.transportMode == "airship_charter" }
        ) {
            val dist = hypot((toReg.mapX - fromReg.mapX).toDouble(), (toReg.mapY - fromReg.mapY).toDouble())
            val flightHours = (dist / 22.0).roundToInt().coerceIn(4, 48)
            val charterDays = ((flightHours + 23) / 24).coerceAtLeast(1)
            direct.add(
                WorldRoute(
                    id = "auto_aircharter_${fromRegionId}_$toRegionId",
                    fromRegionId = fromRegionId,
                    toRegionId = toRegionId,
                    transportMode = "airship_charter",
                    routeName = "小型飛空船チャーター直行便（${charterDays}日貸切）",
                    hours = flightHours,
                    costPerPerson = 0,
                    charterCostGroup = 20000 * charterDays,
                    dangerRate = 5,
                    encounterTags = listOf("幻獣"),
                    reqNote = "クルー1チーム込・パーティ全体貸切（DX p.259: 20,000G/日）",
                    description = "小型飛空船を丸ごとチャーターして地形や国境戦乱を飛び越え目的地へ直行します。"
                )
            )
        }

        return direct.sortedWith(
            compareBy<WorldRoute>(
                { it.transportMode == "airship_charter" },
                { it.hours },
                { it.costPerPerson + it.charterCostGroup }
            )
        )
    }

    fun calcRoutePartyCost(route: WorldRoute, partySize: Int): Int {
        val n = partySize.coerceAtLeast(1)
        return (route.costPerPerson * n) + route.charterCostGroup
    }

    /**
     * 直接隣接していない都市へもワンタップで移動できるよう、Dijkstra法で「最速経路」と「最安陸海経路」を自動探索
     */
    fun planMultiHopItineraries(
        db: Sw25Database,
        fromRegionId: String,
        toRegionId: String,
        partySize: Int
    ): List<PlannedItinerary> {
        if (fromRegionId == toRegionId) return emptyList()
        val regionsById = db.loadWorldRegions().associateBy { it.id }
        if (fromRegionId !in regionsById || toRegionId !in regionsById) return emptyList()

        val allRoutes = db.loadWorldRoutes()
        val adj = mutableMapOf<String, MutableList<Pair<String, WorldRoute>>>()
        for (rt in allRoutes) {
            if (rt.transportMode == "airship_charter") continue
            adj.getOrPut(rt.fromRegionId) { mutableListOf() }.add(rt.toRegionId to rt)
            if (rt.bidirectional) {
                adj.getOrPut(rt.toRegionId) { mutableListOf() }.add(rt.fromRegionId to rt)
            }
        }

        fun runDijkstra(title: String, weightFn: (WorldRoute) -> Long): PlannedItinerary? {
            val dist = HashMap<String, Long>()
            val prevNode = HashMap<String, String>()
            val prevRoute = HashMap<String, WorldRoute>()
            val pq = PriorityQueue<Pair<String, Long>>(compareBy { it.second })

            dist[fromRegionId] = 0L
            pq.add(fromRegionId to 0L)

            while (pq.isNotEmpty()) {
                val (u, d) = pq.poll() ?: break
                if (d > (dist[u] ?: Long.MAX_VALUE)) continue
                if (u == toRegionId) break
                for ((v, rt) in adj[u].orEmpty()) {
                    val nd = d + weightFn(rt).coerceAtLeast(1L)
                    if (nd < (dist[v] ?: Long.MAX_VALUE)) {
                        dist[v] = nd
                        prevNode[v] = u
                        prevRoute[v] = rt
                        pq.add(v to nd)
                    }
                }
            }

            if (toRegionId !in prevNode) return null
            val legs = mutableListOf<PlannedRouteLeg>()
            var cur = toRegionId
            while (cur != fromRegionId) {
                val p = prevNode[cur] ?: return null
                val rt = prevRoute[cur] ?: return null
                legs.add(
                    PlannedRouteLeg(
                        fromRegionId = p,
                        fromRegionName = regionsById[p]?.name ?: p,
                        toRegionId = cur,
                        toRegionName = regionsById[cur]?.name ?: cur,
                        route = rt
                    )
                )
                cur = p
            }
            legs.reverse()
            val totalH = legs.sumOf { it.route.hours }
            val totalG = legs.sumOf { calcRoutePartyCost(it.route, partySize) }
            val maxDanger = legs.maxOfOrNull { it.route.dangerRate } ?: 10
            return PlannedItinerary(
                title = title,
                legs = legs,
                totalHours = totalH,
                totalCostForParty = totalG,
                perPersonApprox = (totalG + partySize.coerceAtLeast(1) - 1) / partySize.coerceAtLeast(1),
                maxDangerRate = maxDanger
            )
        }

        val fastest = runDijkstra("⚡ 最短時間ルート") { rt ->
            rt.hours.toLong() * 100L + (calcRoutePartyCost(rt, partySize) / 50).toLong()
        }
        val cheapest = runDijkstra("💰 節約移動ルート") { rt ->
            calcRoutePartyCost(rt, partySize).toLong() * 10L + rt.hours.toLong()
        }
        val safest = runDijkstra("🛡 安全重視ルート") { rt ->
            rt.dangerRate.toLong() * 100L + rt.hours.toLong()
        }

        val unique = LinkedHashMap<String, PlannedItinerary>()
        listOfNotNull(fastest, cheapest, safest).forEach { plan ->
            val key = plan.legs.joinToString(">") { "${it.fromRegionId}:${it.route.id}:${it.toRegionId}" }
            if (key !in unique) unique[key] = plan
        }
        return unique.values.toList()
    }

    /**
     * パーティ全員（割り勘）または代表PCから費用を精算して履歴ログに記録する共通決済ヘルパー
     */
    fun settlePartyExpense(
        context: Context,
        totalGoldCost: Int,
        reason: String,
        sourceTag: String = "自動/旅費・施設",
        splitAcrossParty: Boolean = true,
        payerCharId: String = ""
    ): Pair<Boolean, String> {
        val all = CharacterRepository.loadAll(context)
        val party = all.filter { it.inParty }.ifEmpty { all.take(1) }
        if (party.isEmpty()) return false to "パーティにキャラクターがいません"
        if (totalGoldCost <= 0) return true to "費用 0 G"

        if (!splitAcrossParty || party.size == 1) {
            val payer = party.firstOrNull { it.id == payerCharId } ?: party.first()
            if (payer.money < totalGoldCost) {
                return false to "「${payer.characterName}」の所持金が不足しています（必要:${totalGoldCost}G / 所持:${payer.money}G）"
            }
            val updated = payer.withAppendedAssetLog(
                timestamp = CharacterRepository.nowTimestamp(),
                source = sourceTag,
                moneyDelta = -totalGoldCost,
                reason = reason,
                newMoney = payer.money - totalGoldCost
            )
            CharacterRepository.upsert(context, updated)
            PresetRepository.onCharacterSaved(context, updated)
            return true to "${payer.characterName} が ${totalGoldCost} G を支払いました"
        }

        val totalPartyGold = party.sumOf { it.money }
        if (totalPartyGold < totalGoldCost) {
            return false to "パーティ合計所持金が不足しています（必要:${totalGoldCost}G / 合計:${totalPartyGold}G）"
        }

        val baseShare = totalGoldCost / party.size
        var remainder = totalGoldCost - (baseShare * party.size)
        // 各メンバーの負担額を決定（所持金が少ないメンバーの不足分は余裕のあるメンバーが自動肩代わり）
        val deductions = IntArray(party.size) { idx ->
            val want = baseShare + (if (idx < remainder) 1 else 0)
            minOf(want, party[idx].money)
        }
        var short = totalGoldCost - deductions.sum()
        if (short > 0) {
            for (idx in party.indices) {
                val room = party[idx].money - deductions[idx]
                if (room > 0) {
                    val add = minOf(room, short)
                    deductions[idx] += add
                    short -= add
                    if (short == 0) break
                }
            }
        }
        remainder = 0
        val ts = CharacterRepository.nowTimestamp()
        for (idx in party.indices) {
            val cost = deductions[idx]
            if (cost > 0) {
                val pc = party[idx]
                val updated = pc.withAppendedAssetLog(
                    timestamp = ts,
                    source = sourceTag,
                    moneyDelta = -cost,
                    reason = "$reason（パーティ分担）",
                    newMoney = pc.money - cost
                )
                CharacterRepository.upsert(context, updated)
                PresetRepository.onCharacterSaved(context, updated)
            }
        }
        return true to "パーティ${party.size}名で合計 ${totalGoldCost} G（1人約${(totalGoldCost + party.size - 1) / party.size}G）を精算しました"
    }

    // =========================================================================
    // “奈落の魔域”（シャロウアビス）生成・血盤判別・核破壊・アビスシャード付与
    // =========================================================================
    fun loadActiveShallowAbysses(context: Context): MutableMap<String, ShallowAbyssInstance> {
        val raw = Sw25Database.getInstance(context).getKv(KV_SHALLOW_ABYSSES, "{}")
        val out = LinkedHashMap<String, ShallowAbyssInstance>()
        try {
            val obj = JSONObject(raw)
            for (k in obj.keys()) {
                obj.optJSONObject(k)?.let { out[k] = ShallowAbyssInstance.fromJson(it) }
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun saveActiveShallowAbysses(context: Context, map: Map<String, ShallowAbyssInstance>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v.toJson()) }
        Sw25Database.getInstance(context).setKv(KV_SHALLOW_ABYSSES, obj.toString())
    }

    fun getOrSpawnShallowAbyssForRegion(context: Context, region: WorldRegion): ShallowAbyssInstance {
        val all = loadActiveShallowAbysses(context)
        val existing = all[region.id]
        if (existing != null && existing.stage < 3) return existing
        return spawnNewShallowAbyss(context, region)
    }

    fun spawnNewShallowAbyss(context: Context, region: WorldRegion): ShallowAbyssInstance {
        val db = Sw25Database.getInstance(context)
        val party = CharacterRepository.loadPartyMembers(context)
        val partyAvgLv = if (party.isNotEmpty()) {
            party.map { it.adventurerLevel() }.average().roundToInt().coerceIn(2, 15)
        } else {
            region.abyssThreatMin.coerceAtLeast(3)
        }
        val threat = (partyAvgLv + Random.nextInt(-1, 3)).coerceIn(
            region.abyssThreatMin.coerceAtLeast(2),
            region.abyssThreatMax.coerceAtLeast(region.abyssThreatMin + 1)
        )

        val preferredCat = when (region.id) {
            "randorl_skull_castle" -> "アンデッド"
            "bullight_carcass" -> "魔動機"
            else -> "魔神"
        }
        val candidates = db.searchMonsters(
            category = preferredCat,
            minLv = (threat - 1).coerceAtLeast(1),
            maxLv = (threat + 2).coerceAtMost(20)
        ).ifEmpty {
            db.searchMonsters(category = "魔神", minLv = 1, maxLv = 20)
        }
        val picked = candidates.minByOrNull { kotlin.math.abs(it.level - threat) }
        val gId = picked?.id ?: "mon_魔神_lv4_アザービースト"
        val gName = picked?.name ?: "アザービースト"
        val cnt = if (picked != null && picked.level < threat && picked.parts.size <= 1) 2 else 1

        val titlePrefix = when {
            region.id == "kolgana_the_abyss" -> "“奈落”深奥魔神群"
            region.id == "zamsaska_rusea" -> "旧王都ルセア前線魔域"
            region.id == "bullight_chikatro" -> "“箱庭迷宮”チカトロ外縁歪曲区"
            region.id == "randorl_skull_castle" -> "髑髏城・不死魔域"
            region.id == "bullight_mirage" -> "極光（オーロラ）直下の“奈落の魔域”"
            else -> "${region.name}近郊の“奈落の魔域”"
        }

        val instance = ShallowAbyssInstance(
            id = "abyss_${region.id}_${System.currentTimeMillis()}",
            regionId = region.id,
            regionName = region.name,
            title = titlePrefix,
            threatLevel = threat,
            isAppraised = false,
            warpEnvironment = ABYSS_WARP_TABLE.random(),
            guardianMonsterId = gId,
            guardianMonsterName = gName,
            guardianCount = cnt,
            swordShardCount = (threat / 2).coerceIn(1, 10),
            stage = 0
        )
        val map = loadActiveShallowAbysses(context)
        map[region.id] = instance
        saveActiveShallowAbysses(context, map)
        return instance
    }

    /**
     * 血盤3種（悪魔の血盤<=8 / 悪魔の血晶盤<=13 / 大悪魔の血晶盤<=25）を1個消費して魔域の脅威度を判別（DX p.261/271）
     */
    fun appraiseAbyssWithBloodDisc(
        context: Context,
        abyss: ShallowAbyssInstance,
        discItemId: String
    ): Pair<Boolean, String> {
        val (discName, maxThreat) = when (discItemId) {
            "gear_dx_blood_disc" -> "悪魔の血盤" to 8
            "gear_adventuring_gear_demons_blood_scryer" -> "悪魔の血晶盤" to 13
            "gear_dx_archdemon_blood_crystal_disc" -> "大悪魔の血晶盤" to 25
            else -> return false to "不明な血盤アイテムです"
        }

        val all = CharacterRepository.loadAll(context)
        val holder = all.firstOrNull { pc ->
            pc.ownedInventory.any { it.quantity > 0 && (it.itemId == discItemId || it.name == discName) }
        } ?: return false to "パーティ内に「$discName」を所持しているキャラクターがいません（地域ショップで購入できます）。"

        // 血盤は使用すると砕け散って消費される
        val newInv = holder.ownedInventory.mapNotNull { entry ->
            if (entry.itemId == discItemId || entry.name == discName) {
                val rem = entry.quantity - 1
                if (rem <= 0) null else entry.copy(quantity = rem)
            } else {
                entry
            }
        }
        CharacterRepository.upsert(context, holder.copy(ownedInventory = newInv))

        return if (abyss.threatLevel <= maxThreat) {
            val map = loadActiveShallowAbysses(context)
            val updated = abyss.copy(isAppraised = true, appraisedBy = discName)
            map[abyss.regionId] = updated
            saveActiveShallowAbysses(context, map)
            true to "「${holder.characterName}」の〈$discName〉が赤く輝き砕け散った！\n→ この“奈落の魔域”の正確な脅威度は【脅威度 ${abyss.threatLevel}】（守護魔神目安: Lv.${abyss.threatLevel} ${abyss.guardianMonsterName}）と判明しました！"
        } else {
            false to "「${holder.characterName}」の〈$discName〉は激しく亀裂が入り砕け散った……！\n→ 脅威度が【${maxThreat + 1}以上】であるため〈$discName〉（上限$maxThreat）では測定不能でした！上位の血晶盤が必要です。"
        }
    }

    /**
     * 〈奈落の核〉を破壊し、〈アビスシャード〉と〈奈落のかけら〉（＋剣のかけら）を獲得して魔域を消滅させる
     */
    fun destroyAbyssCoreAndClaimShards(
        context: Context,
        abyss: ShallowAbyssInstance,
        recipientCharId: String = ""
    ): String {
        val all = CharacterRepository.loadAll(context)
        val party = all.filter { it.inParty }.ifEmpty { all.take(1) }
        if (party.isEmpty()) return "パーティメンバーがいません。"
        val receiver = party.firstOrNull { it.id == recipientCharId } ?: party.first()

        val abyssShardQty = abyss.estimatedAbyssShards(party.size)
        val swordShardQty = abyss.swordShardCount

        var updatedInv = receiver.ownedInventory.toMutableList()
        updatedInv = addInventoryItem(updatedInv, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "魔晶石・強化品", 400, abyssShardQty)
        updatedInv = addInventoryItem(updatedInv, "gear_dx_abyss_fragment", "奈落のかけら", "gear", "冒険道具", 0, 1)
        if (swordShardQty > 0) {
            updatedInv = addInventoryItem(updatedInv, "gear_dx_sword_shard", "剣のかけら", "gear", "冒険道具", 400, swordShardQty)
        }

        CharacterRepository.upsert(context, receiver.copy(ownedInventory = updatedInv))

        val map = loadActiveShallowAbysses(context)
        map[abyss.regionId] = abyss.copy(stage = 3, isAppraised = true)
        saveActiveShallowAbysses(context, map)

        appendTravelLog(context, "【魔域消滅】${abyss.title}（脅威度${abyss.threatLevel}）の〈奈落の核〉を破壊！アビスシャード×$abyssShardQty 獲得。")

        val swLine = if (swordShardQty > 0) "・〈剣のかけら〉×$swordShardQty\n" else ""
        return "💥 〈奈落の核〉を打ち砕き、歪んでいた魔域の空が晴れ渡りました！\n\n" +
            "【${receiver.characterName} の所持品へ追加】\n" +
            "・〈アビスシャード〉×$abyssShardQty（アビス強化素材）\n" +
            "・〈奈落のかけら〉×1（冒険者ギルドで討伐報奨金＆名誉点に精算可）\n" +
            swLine
    }

    fun addInventoryItem(
        list: MutableList<OwnedItemEntry>,
        itemId: String,
        name: String,
        kind: String,
        subCat: String,
        unitPrice: Int,
        addQty: Int
    ): MutableList<OwnedItemEntry> {
        if (addQty <= 0) return list
        val idx = list.indexOfFirst { it.itemId == itemId || it.name == name }
        if (idx >= 0) {
            val cur = list[idx]
            list[idx] = cur.copy(quantity = cur.quantity + addQty)
        } else {
            list.add(
                OwnedItemEntry(
                    itemId = itemId,
                    name = name,
                    kind = kind,
                    subCategory = subCat,
                    unitPrice = unitPrice,
                    quantity = addQty
                )
            )
        }
        return list
    }

    fun countPartyItem(party: List<CharacterSheet>, itemId: String, itemName: String): Int =
        party.sumOf { pc ->
            pc.ownedInventory
                .filter { it.itemId == itemId || it.name == itemName || it.name == "〈$itemName〉" }
                .sumOf { it.quantity }
        }

    fun consumePartyItem(context: Context, itemId: String, itemName: String, neededQty: Int): Boolean {
        if (neededQty <= 0) return true
        val all = CharacterRepository.loadAll(context)
        val party = all.filter { it.inParty }.ifEmpty { all }
        if (countPartyItem(party, itemId, itemName) < neededQty) return false

        var remaining = neededQty
        for (pc in party) {
            if (remaining <= 0) break
            var changed = false
            val newInv = pc.ownedInventory.mapNotNull { entry ->
                if (remaining > 0 && (entry.itemId == itemId || entry.name == itemName || entry.name == "〈$itemName〉")) {
                    val take = minOf(entry.quantity, remaining)
                    remaining -= take
                    changed = true
                    val left = entry.quantity - take
                    if (left <= 0) null else entry.copy(quantity = left)
                } else {
                    entry
                }
            }
            if (changed) {
                CharacterRepository.upsert(context, pc.copy(ownedInventory = newInv))
            }
        }
        return true
    }

    // =========================================================================
    // 冒険者ギルド地域依頼ボード ＆ 戦闘勝利フラグ連携
    // =========================================================================
    fun recordPendingCombatVictory(context: Context, payload: WorldCombatPayload) {
        Sw25Database.getInstance(context).setKv(KV_PENDING_VICTORY, payload.toJsonString())
        when (payload.sourceKind) {
            "abyss_guardian", "northern_abyss" -> {
                val map = loadActiveShallowAbysses(context)
                val ab = map[payload.regionId]
                if (ab != null && ab.stage < 2) {
                    map[payload.regionId] = ab.copy(stage = 2, isAppraised = true)
                    saveActiveShallowAbysses(context, map)
                }
            }
            "guild_quest" -> {
                val quests = loadGuildQuestsForRegion(context, payload.regionId).toMutableList()
                val qIdx = quests.indexOfFirst { it.id == payload.referenceId }
                if (qIdx >= 0) {
                    quests[qIdx] = quests[qIdx].copy(status = "battle_won")
                    saveGuildQuestsForRegion(context, payload.regionId, quests)
                }
            }
        }
    }

    fun consumePendingCombatVictory(context: Context): WorldCombatPayload? {
        val db = Sw25Database.getInstance(context)
        val raw = db.getKv(KV_PENDING_VICTORY, "")
        if (raw.isBlank()) return null
        db.setKv(KV_PENDING_VICTORY, "")
        return WorldCombatPayload.fromJsonString(raw)
    }

    fun loadGuildQuestsForRegion(context: Context, regionId: String): List<RegionalGuildQuest> {
        val db = Sw25Database.getInstance(context)
        val raw = db.getKv(KV_GUILD_QUESTS, "{}")
        try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray(regionId)
            if (arr != null && arr.length() > 0) {
                return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> RegionalGuildQuest.fromJson(o) } }
            }
        } catch (_: Exception) {
        }
        val region = db.loadWorldRegions().firstOrNull { it.id == regionId } ?: return emptyList()
        val generated = generateLoreQuestsForRegion(context, region)
        saveGuildQuestsForRegion(context, regionId, generated)
        return generated
    }

    fun saveGuildQuestsForRegion(context: Context, regionId: String, quests: List<RegionalGuildQuest>) {
        val db = Sw25Database.getInstance(context)
        val root = try { JSONObject(db.getKv(KV_GUILD_QUESTS, "{}")) } catch (_: Exception) { JSONObject() }
        root.put(regionId, JSONArray().apply { quests.forEach { put(it.toJson()) } })
        db.setKv(KV_GUILD_QUESTS, root.toString())
    }

    fun refreshGuildQuestsForRegion(context: Context, region: WorldRegion): List<RegionalGuildQuest> {
        val generated = generateLoreQuestsForRegion(context, region)
        saveGuildQuestsForRegion(context, region.id, generated)
        return generated
    }

    private fun generateLoreQuestsForRegion(context: Context, region: WorldRegion): List<RegionalGuildQuest> {
        val db = Sw25Database.getInstance(context)
        val party = CharacterRepository.loadPartyMembers(context)
        val baseLv = if (party.isNotEmpty()) {
            party.map { it.adventurerLevel() }.average().roundToInt().coerceIn(2, 14)
        } else {
            region.abyssThreatMin.coerceIn(2, 8)
        }

        fun pickMonster(cat: String, targetLv: Int): MasterMonster {
            val pool = db.searchMonsters(category = cat, minLv = (targetLv - 1).coerceAtLeast(1), maxLv = (targetLv + 2).coerceAtMost(20))
                .ifEmpty { db.searchMonsters(minLv = 1, maxLv = 15) }
            return pool.minByOrNull { kotlin.math.abs(it.level - targetLv) } ?: pool.first()
        }

        val (cat1, title1, client1, desc1) = when (region.macroRegionId) {
            "dorden" -> Quad(
                "蛮族",
                "ドーデン横断鉄道・列車強盗団の先遣隊撃退",
                "鉄道公社＆鋼の国家同盟警備局",
                "“悪路魔神”デミアン配下の蛮族強盗団が線路沿いに砦を築いている。貨物列車通過前に討伐せよ。"
            )
            "randorl" -> Quad(
                "アンデッド",
                "フラドー街道・髑髏城徘徊アンデッド掃討",
                "ハルシカ商協国・東西隊商組合",
                "ブリエヴィドザ山脈から下りてきた不死者の群れが交易路を脅かしている。速やかに浄化・撃破されたし。"
            )
            "ursila" -> Quad(
                if (region.id == "ursila_suhbar") "魔神" else "幻獣",
                if (region.id == "ursila_suhbar") "ザムサスカ国境・斥候魔神の迎撃" else "樹海・平原境界の暴走魔獣鎮圧",
                if (region.id == "ursila_suhbar") "スフバール聖鉄鎖公国軍司令部" else "ウルシラ諸国共同ギルド",
                "マナの乱れにより凶暴化した個体が集落へ接近している。被害が出る前に討伐せよ。"
            )
            "kolgana_abyss", "zamsaska" -> Quad(
                "魔神",
                "“奈落の壁”越境魔神の緊急迎撃作戦",
                "冒険者ギルド総本部・壁の守人団",
                "奈落側から流出した魔神群が防衛線を突破しようとしている。直ちに迎撃せよ！"
            )
            else -> when (region.id) {
                "bullight_carcass" -> Quad(
                    "魔動機",
                    "巨兵体内・自動製造区画の暴走魔動機破壊",
                    "死骸区・大規模遺跡ギルド",
                    "超大型魔動巨兵の胸部区画で自動製造ラインが再稼働し攻撃魔動機が出現した。破壊して部品を回収せよ。"
                )
                "bullight_rajaha" -> Quad(
                    "蛮族",
                    "カスロット砂漠・オアシス隊商護衛任務",
                    "ラージャハ帝国“砂鷲団”外郭局",
                    "“歪みの砂漠”を通過する砂上船隊商を狙う砂漠の襲撃者を撃退せよ。"
                )
                else -> Quad(
                    "蛮族",
                    "${region.name}街道・蛮族斥候部隊の討伐",
                    "${region.name}冒険者ギルド支部",
                    "近隣の街道・水路周辺に潜伏する蛮族の一団を討伐し、旅人の安全を確保せよ。"
                )
            }
        }

        val m1 = pickMonster(cat1, baseLv)
        val cnt1 = if (m1.parts.size <= 1 && m1.level <= baseLv) 2 else 1

        val m2 = pickMonster("魔神", (baseLv + 1).coerceAtMost(16))
        val m3 = pickMonster(if (region.macroRegionId == "dorden" || region.id == "bullight_yushiz") "魔動機" else "動物", (baseLv - 1).coerceAtLeast(1))

        return listOf(
            RegionalGuildQuest(
                id = "q_${region.id}_1_${UUID.randomUUID().toString().take(6)}",
                regionId = region.id,
                category = "街道・防衛任務",
                title = title1,
                client = client1,
                targetLv = m1.level,
                enemyMonsterId = m1.id,
                enemyName = m1.name,
                enemyCount = cnt1,
                swordShards = (m1.level / 3).coerceAtLeast(1),
                rewardGoldPerPc = m1.level * 250 + 200,
                rewardExpPerPc = m1.level * 120 + 100,
                rewardHonor = m1.level * 3 + 5,
                description = desc1
            ),
            RegionalGuildQuest(
                id = "q_${region.id}_2_${UUID.randomUUID().toString().take(6)}",
                regionId = region.id,
                category = "魔域・魔神警戒",
                title = "【特務】${region.name}周辺の流出魔神「${m2.name}」討伐",
                client = "冒険者ギルド対魔域警戒班",
                targetLv = m2.level,
                enemyMonsterId = m2.id,
                enemyName = m2.name,
                enemyCount = 1,
                swordShards = (m2.level / 2).coerceAtLeast(2),
                rewardGoldPerPc = m2.level * 350 + 300,
                rewardExpPerPc = m2.level * 160 + 150,
                rewardHonor = m2.level * 5 + 10,
                description = "小さな魔域の裂け目から出現した魔神「${m2.name}」を早期に撃破する高報酬依頼。"
            ),
            RegionalGuildQuest(
                id = "q_${region.id}_3_${UUID.randomUUID().toString().take(6)}",
                regionId = region.id,
                category = "遺跡・素材調査",
                title = "近隣遺跡の縄張り魔物「${m3.name}」排除と調査",
                client = "地元商会・学術調査団",
                targetLv = m3.level,
                enemyMonsterId = m3.id,
                enemyName = m3.name,
                enemyCount = 2,
                swordShards = 0,
                rewardGoldPerPc = m3.level * 180 + 150,
                rewardExpPerPc = m3.level * 100 + 80,
                rewardHonor = m3.level * 2 + 4,
                description = "古代遺跡の入口に棲みついた「${m3.name}」を排除し、調査隊の安全を確保する堅実な依頼。"
            )
        )
    }

    private data class Quad(val a: String, val b: String, val c: String, val d: String)

    // =========================================================================
    // 武具加工工房（DX p.154-165）＆ アビス強化工房（スフバール秘法対応）
    // =========================================================================
    fun resolveWeaponRank(db: Sw25Database, weaponName: String): String {
        val base = weaponName
            .replace("【銀】", "")
            .replace("【妖精】", "")
            .replace("【イグニダイト】", "")
            .replace("+1", "")
            .substringBefore("［")
            .trim()
        val found = db.searchWeapons(base, limit = 50).firstOrNull { base.contains(it.name) || it.name.contains(base) }
        return found?.rank?.uppercase()?.takeIf { it in setOf("B", "A", "S", "SS") } ?: "B"
    }

    fun resolveArmorRank(db: Sw25Database, armorName: String): String {
        val base = armorName
            .replace("【防弾】", "")
            .replace("【マナタイト】", "")
            .replace("+1", "")
            .substringBefore("［")
            .trim()
        val found = db.searchArmors(base, limit = 50).firstOrNull { base.contains(it.name) || it.name.contains(base) }
        return found?.rank?.uppercase()?.takeIf { it in setOf("B", "A", "S", "SS") } ?: "B"
    }

    fun countExistingAbyssEnhancements(note: String): Int =
        Regex("""\[アビス強化:""").findAll(note).count()

    fun abyssEnhanceCostGold(rank: String): Int = when (rank.uppercase()) {
        "A" -> 4000
        "S" -> 8000
        "SS" -> 12000
        else -> 2000
    }

    fun rollAbyssCurseCandidates(
        sheet: CharacterSheet,
        isSuhbarSpecialForge: Boolean
    ): List<ArcaneRelicRaceCatalog.AbyssCurseEntry> {
        val isAbyssborne = sheet.race.contains("アビスボーン")
        val count = when {
            isAbyssborne -> 3
            isSuhbarSpecialForge -> 2
            else -> 1
        }
        // ルールブックII p.276: 同一PCが所持する他のアビスカースと同じ出目は自動的に振り直す
        val existingCodes = MartialSchoolCatalog.extractExistingAbyssCurseCodesOnSheet(sheet)
        val pool = ArcaneRelicRaceCatalog.ABYSS_CURSES.filter { it.code !in existingCodes }
            .ifEmpty { ArcaneRelicRaceCatalog.ABYSS_CURSES }
        return pool.shuffled(Random(System.nanoTime())).take(count).map { c ->
            when (c.code) {
                "1-4" -> c.copy(title = "${c.title}(対:${MartialSchoolCatalog.rollRandomAbyssCategory()})")
                "2-5" -> c.copy(title = "${c.title}(弱:${MartialSchoolCatalog.rollRandomAbyssAttribute()})")
                else -> c
            }
        }
    }

    fun rerollSingleAbyssCurseInNote(
        oldNote: String,
        oldReqStr: Int,
        newCurse: ArcaneRelicRaceCatalog.AbyssCurseEntry
    ): Pair<String, Int> {
        val curseRegex = Regex("""［アビスカース\(\d-\d\)[^］]*］\([^)]*\)""")
        val matches = curseRegex.findAll(oldNote).toList()
        if (matches.isEmpty()) return oldNote to oldReqStr
        val targetMatch = matches.last()
        val hadHeavy = targetMatch.value.contains("(2-1)")
        val willHaveHeavy = newCurse.code == "2-1"
        val updatedReq = (oldReqStr - (if (hadHeavy) 2 else 0) + (if (willHaveHeavy) 2 else 0)).coerceAtLeast(0)
        val updatedNote = oldNote.replaceRange(targetMatch.range, newCurse.formattedTraitTag()).trim()
        return updatedNote to updatedReq
    }

    fun applyAbyssEnhancementToWeapon(
        weapon: WeaponEntry,
        enhanceType: String,
        chosenCurse: ArcaneRelicRaceCatalog.AbyssCurseEntry,
        subChoice: String = ""
    ): WeaponEntry {
        var newHit = weapon.hitMod
        var newDb = weapon.extraDb
        var newCrit = weapon.critical
        var newReq = weapon.reqStr
        var tagLabel = ""
        var extraAt = ""

        when (enhanceType) {
            "hit", "wpn_hit" -> {
                newHit += 1
                tagLabel = "[アビス強化:命中+1]"
            }
            "db", "wpn_db" -> {
                newDb += 1
                tagLabel = "[アビス強化:追加D+1]"
            }
            "wpn_reqstr" -> {
                newReq = (newReq - 2).coerceAtLeast(1)
                tagLabel = "[アビス強化:必筋-2]"
            }
            "crit", "wpn_crit" -> {
                // ルールブックII p.277: クリティカル値下限は 7
                newCrit = (newCrit - 1).coerceAtLeast(7)
                tagLabel = "[アビス強化:C値-1]"
            }
            "wpn_cat_db" -> {
                val cat = subChoice.ifBlank { "蛮族" }
                tagLabel = "[アビス強化:対${cat}追加D+2]"
            }
            "wpn_attr_db" -> {
                val attr = subChoice.ifBlank { "炎" }
                tagLabel = "[アビス強化:${attr}属性追加D+1]"
            }
            "magic", "wpn_cast" -> {
                tagLabel = "[アビス強化:行使達成値+1(真語/操霊)]"
                extraAt = " @魔力+1"
            }
            "wpn_mdmg" -> {
                tagLabel = "[アビス強化:魔法D+1(真語/操霊・一瞬)]"
            }
            "wpn_mheal" -> {
                tagLabel = "[アビス強化:魔法回復量+1(一瞬)]"
            }
        }
        if (chosenCurse.code == "2-1") {
            newReq += 2
        }
        if (chosenCurse.code == "5-3") {
            newDb -= 1
        }
        val cleanedPrevNote = listOf(weapon.note.trim(), if (!weapon.note.contains("[魔法の武器]")) "[魔法の武器]" else "")
            .filter { it.isNotBlank() }.joinToString(" ")
        val newNote = listOf(cleanedPrevNote, "$tagLabel$extraAt", chosenCurse.formattedTraitTag())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return weapon.copy(
            hitMod = newHit,
            extraDb = newDb,
            critical = newCrit,
            reqStr = newReq,
            note = newNote
        )
    }

    fun applyAbyssEnhancementToArmor(
        armor: ArmorEntry,
        enhanceType: String,
        chosenCurse: ArcaneRelicRaceCatalog.AbyssCurseEntry,
        subChoice: String = ""
    ): ArmorEntry {
        var newDef = armor.defPoint
        var newEva = armor.evaMod
        var newReq = armor.reqStr
        var extraAt = ""
        val tagLabel = when (enhanceType) {
            "eva", "shd_eva" -> {
                newEva += 1
                "[アビス強化:回避+1]"
            }
            "arm_reqstr", "shd_reqstr" -> {
                newReq = (newReq - 2).coerceAtLeast(1)
                "[アビス強化:必筋-2]"
            }
            "arm_mred", "shd_mred" -> {
                "[アビス強化:被魔法D-1]"
            }
            "arm_cat_def", "shd_cat_def" -> {
                val cat = subChoice.ifBlank { "蛮族" }
                "[アビス強化:対${cat}防護+2]"
            }
            "arm_attr_red", "shd_attr_red" -> {
                val attr = subChoice.ifBlank { "炎" }
                "[アビス強化:対${attr}被物魔D-2]"
            }
            "arm_pkg" -> {
                val pkg = subChoice.ifBlank { "観察" }
                extraAt = " @${pkg}+1"
                "[アビス強化:${pkg}パッケージ+1]"
            }
            else -> {
                newDef += 1
                "[アビス強化:防護+1]"
            }
        }
        if (chosenCurse.code == "2-1") {
            newReq += 2
        }
        if (chosenCurse.code == "5-3") {
            newDef = (newDef - 1).coerceAtLeast(0)
        }
        val baseMagicTag = if (!armor.note.contains("[魔法の防具]")) "[魔法の防具]" else ""
        val newNote = listOf(armor.note.trim(), baseMagicTag, "$tagLabel$extraAt", chosenCurse.formattedTraitTag())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return armor.copy(
            defPoint = newDef,
            evaMod = newEva,
            reqStr = newReq,
            note = newNote
        )
    }

    // =========================================================================
    // 低確率・日替わり「掘り出し物のアビス強化武具」出現判定（DX p.156 / ルールブックII p.275）
    // =========================================================================
    data class BargainAbyssOffer(
        val item: com.example.sw25floating.data.MasterShopItem,
        val enhanceSpec: MartialSchoolCatalog.AbyssEnhancementSpec,
        val enhanceSubPick: String,
        val enhanceDisplayTitle: String,
        val curse: ArcaneRelicRaceCatalog.AbyssCurseEntry,
        val halfPriceGold: Int
    )

    fun isBargainAbyssBoughtToday(context: Context, shop: com.example.sw25floating.data.WorldFacility): Boolean {
        val cal = loadCalendar(context)
        val boughtKey = "${KV_BARGAIN_BOUGHT_PREFIX}${shop.id}_${cal.dayStampKey()}"
        return Sw25Database.getInstance(context).getKv(boughtKey, "") == "1"
    }

    /**
     * アビス強化付きの掘り出し物は低確率（一般取扱市場:15% / 闇市・屑鉄市:20%）でのみその日の店頭に出現する
     */
    fun evaluateDailyBargainAbyssOffers(
        context: Context,
        shop: com.example.sw25floating.data.WorldFacility?,
        allCatalogItems: List<com.example.sw25floating.data.MasterShopItem>,
        priceCalc: (com.example.sw25floating.data.MasterShopItem) -> Int
    ): List<BargainAbyssOffer> {
        if (shop == null || !shop.supportsBargainAbyss) return emptyList()
        if (isBargainAbyssBoughtToday(context, shop)) return emptyList()

        val cal = loadCalendar(context)
        val seed = (shop.id.hashCode().toLong() * 31L) xor (cal.dayStampKey().hashCode().toLong() * 1315423911L)
        val rng = Random(seed)

        // 低確率出現ロール（通常市場15% / 闇市・ジャンク市20%）
        val spawnChancePct = if (shop.id in setOf("fac_carcass_blackmarket", "fac_vice_city_blackmarket", "fac_kf_zolwond_scrap")) {
            20
        } else {
            15
        }
        val spawnRoll = rng.nextInt(100)
        if (spawnRoll >= spawnChancePct) return emptyList()

        val candidates = allCatalogItems.filter {
            it.isForSale &&
                it.requiredSchoolId.isEmpty() &&
                !it.isMagical &&
                it.kind in setOf("weapon", "armor", "shield") &&
                it.rank in setOf("B", "A") &&
                it.basePrice in 200..8000
        }
        if (candidates.isEmpty()) return emptyList()

        // 大半は1点のみ入荷、ごく稀（出目0〜3＝4%）に2点入荷
        val offerCount = if (spawnRoll < 4 && candidates.size >= 2) 2 else 1
        val usedItemIds = HashSet<String>()
        val offers = mutableListOf<BargainAbyssOffer>()

        repeat(offerCount) {
            val pool = candidates.filter { it.id !in usedItemIds }.ifEmpty { candidates }
            val pickedItem = pool[rng.nextInt(pool.size)]
            usedItemIds.add(pickedItem.id)

            val targetKind = when (pickedItem.kind) {
                "weapon" -> MartialSchoolCatalog.AbyssTargetGearKind.WEAPON
                "shield" -> MartialSchoolCatalog.AbyssTargetGearKind.SHIELD
                else -> MartialSchoolCatalog.AbyssTargetGearKind.ARMOR
            }
            val enhPool = MartialSchoolCatalog.OFFICIAL_ABYSS_ENHANCEMENTS.filter {
                it.gearKind == targetKind &&
                    (!it.requiresCatalystWeapon || pickedItem.subCategoryJa == "スタッフ")
            }
            val enh = enhPool[rng.nextInt(enhPool.size)]
            val subPick = when {
                enh.needsCategoryPick -> MartialSchoolCatalog.ABYSS_CATEGORIES[rng.nextInt(MartialSchoolCatalog.ABYSS_CATEGORIES.size)].second
                enh.needsAttributePick -> MartialSchoolCatalog.ABYSS_ATTRIBUTES[rng.nextInt(MartialSchoolCatalog.ABYSS_ATTRIBUTES.size)].second
                enh.needsPackagePick -> MartialSchoolCatalog.ABYSS_PACKAGES[rng.nextInt(MartialSchoolCatalog.ABYSS_PACKAGES.size)]
                else -> ""
            }
            val enhDisplay = if (subPick.isNotEmpty()) "${enh.title}($subPick)" else enh.title
            val rawCurse = ArcaneRelicRaceCatalog.ABYSS_CURSES[rng.nextInt(ArcaneRelicRaceCatalog.ABYSS_CURSES.size)]
            val curse = when (rawCurse.code) {
                "1-4" -> rawCurse.copy(title = "${rawCurse.title}(対:${MartialSchoolCatalog.ABYSS_CATEGORIES[rng.nextInt(MartialSchoolCatalog.ABYSS_CATEGORIES.size)].second})")
                "2-5" -> rawCurse.copy(title = "${rawCurse.title}(弱:${MartialSchoolCatalog.ABYSS_ATTRIBUTES[rng.nextInt(MartialSchoolCatalog.ABYSS_ATTRIBUTES.size)].second})")
                else -> rawCurse
            }
            val halfPrice = (priceCalc(pickedItem) * 0.5).roundToInt().coerceAtLeast(50)
            offers.add(
                BargainAbyssOffer(
                    item = pickedItem,
                    enhanceSpec = enh,
                    enhanceSubPick = subPick,
                    enhanceDisplayTitle = enhDisplay,
                    curse = curse,
                    halfPriceGold = halfPrice
                )
            )
        }
        return offers
    }

    // =========================================================================
    // NPCコネクション取得 ＆ コネクション締結ダークドワーフ鍛冶師の厳密検証
    // =========================================================================
    fun hasConnectionWithNpc(party: List<CharacterSheet>, npc: WorldNpc): Boolean {
        val prefix = "コネクション：${npc.name}"
        return party.any { pc ->
            pc.honorItems.any { it.name.startsWith(prefix) } ||
                pc.honorItemsText.contains(prefix)
        }
    }

    fun hasDarkDwarfConnection(context: Context, party: List<CharacterSheet>): Boolean {
        val ddNpcs = Sw25Database.getInstance(context).loadWorldNpcs().filter { it.race.contains("ダークドワーフ") }
        return ddNpcs.any { hasConnectionWithNpc(party, it) }
    }

    /**
     * 現在滞在中の地域にいるダークドワーフ職人のうち、パーティが正式にコネクションを結んでいる職人を返す。
     * - イグニダイト加工は「コネクションを結んだダークドワーフ本人」のみが行うため、
     *   他地域の人間/通常ドワーフの鍛冶屋や、未コネクションのダークドワーフでは施工できない。
     */
    fun resolveConnectedDarkDwarfSmithInCurrentRegion(
        context: Context,
        party: List<CharacterSheet>,
        regionId: String
    ): Pair<WorldNpc?, String> {
        val db = Sw25Database.getInstance(context)
        val cleanReg = db.resolveCanonicalRegionId(regionId)
        val allDarkDwarves = db.loadWorldNpcs().filter { it.race.contains("ダークドワーフ") }
        val localDarkDwarves = allDarkDwarves.filter { db.resolveCanonicalRegionId(it.regionId) == cleanReg }

        if (localDarkDwarves.isEmpty()) {
            val connectedElsewhere = allDarkDwarves.filter { hasConnectionWithNpc(party, it) }
            val regMap = db.loadWorldRegions().associateBy { it.id }
            return if (connectedElsewhere.isNotEmpty()) {
                val target = connectedElsewhere.first()
                val whereName = regMap[target.regionId]?.name?.substringBefore("（") ?: target.regionId
                null to "この街にはダークドワーフの秘鍛冶職人がいません（コネクション締結済みの『${target.name}』がいる【$whereName】の工房へ赴いて依頼してください）"
            } else {
                val ddPlaces = allDarkDwarves.mapNotNull { regMap[it.regionId]?.name?.substringBefore("（") }.distinct().joinToString("・")
                null to "この街にはダークドワーフの秘鍛冶職人がいません（【${ddPlaces.ifBlank { "キングスフォール" }}】等の秘鍛冶炉でダークドワーフとコネクションを結ぶと施工してもらえます）"
            }
        }

        val connectedLocal = localDarkDwarves.firstOrNull { hasConnectionWithNpc(party, it) }
        if (connectedLocal != null) {
            return connectedLocal to "★コネクション締結済『${connectedLocal.name}』が施工"
        }

        val candidate = localDarkDwarves.first()
        val reqH = candidate.honorAcquaintance ?: 100
        return null to "この街の『${candidate.name}』（ダークドワーフ）とコネクション（顔見知り・名誉${reqH}点〜）を結んでいないため引き受けてもらえません（施設内の本人と会話してコネクションを結んでください）"
    }

    fun acquireNpcConnection(
        context: Context,
        sheet: CharacterSheet,
        npc: WorldNpc,
        tierLabel: String, // "顔見知り" | "友人" | "貴重な友人"
        requiredHonor: Int
    ): Pair<Boolean, String> {
        val prefix = "コネクション：${npc.name}"
        val existingIdx = sheet.honorItems.indexOfFirst { it.name.startsWith(prefix) }
        val alreadyPaid = if (existingIdx >= 0) sheet.honorItems[existingIdx].points else 0
        if (alreadyPaid >= requiredHonor) {
            return false to "「${sheet.characterName}」は既に ${npc.name} と同等以上のコネクションを持っています。"
        }
        val deltaCost = requiredHonor - alreadyPaid
        if (sheet.remainingHonorPoints() < deltaCost) {
            return false to "残名誉点が不足しています（必要差額:${deltaCost}点 / 残名誉点:${sheet.remainingHonorPoints()}点）。冒険者ギルドで〈剣のかけら〉を奉納するか依頼を達成してください。"
        }

        val entry = HonorItemEntry(name = "$prefix（$tierLabel）", points = requiredHonor)
        val newHonors = sheet.honorItems.toMutableList()
        if (existingIdx >= 0) {
            newHonors[existingIdx] = entry
        } else {
            newHonors.add(entry)
        }
        val updated = sheet.copy(honorItems = newHonors)
        CharacterRepository.upsert(context, updated)
        return true to "🤝 「${sheet.characterName}」が ${npc.fullDisplayName} と【$tierLabel】（名誉点${requiredHonor}点）のコネクションを結びました！"
    }

    // =========================================================================
    // 武具加工・製作の日数経過後受領システム（現地滞在または再訪時に手間なく自動受領）
    // =========================================================================
    private const val KV_PENDING_CRAFT_ORDERS = "pending_craft_orders_v1"

    var lastDeliveredCraftOrders: List<PendingCraftOrder> = emptyList()
        private set

    fun loadPendingCraftOrders(context: Context): List<PendingCraftOrder> {
        val raw = Sw25Database.getInstance(context).getKv(KV_PENDING_CRAFT_ORDERS, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let { PendingCraftOrder.fromJson(it) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePendingCraftOrders(context: Context, list: List<PendingCraftOrder>) {
        val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
        Sw25Database.getInstance(context).setKv(KV_PENDING_CRAFT_ORDERS, arr.toString())
    }

    private fun computeReadyDateDisplay(cal: RaxiaCalendarState, requiredDays: Int): String {
        val targetMorningHour = (cal.morningDayIndex() + requiredDays.coerceAtLeast(1)) * 24L + 6L
        val deltaH = (targetMorningHour - cal.absoluteHours()).coerceAtLeast(1L).toInt()
        val readyCal = cal.advanceHours(deltaH)
        return "第${readyCal.year}年目 ${readyCal.month}月${readyCal.day}日 06:00以降"
    }

    private fun currentRegionDisplayName(context: Context, regionId: String): String {
        val db = Sw25Database.getInstance(context)
        val clean = db.resolveCanonicalRegionId(regionId)
        return db.loadWorldRegions().firstOrNull { it.id == clean }?.name?.substringBefore("（") ?: clean
    }

    fun enqueueWeaponCraftOrder(
        context: Context,
        pc: CharacterSheet,
        weaponIdx: Int,
        cost: Int,
        requiredDays: Int,
        modLabel: String,
        facilityName: String = "鍛冶工房",
        sourceTag: String = "自動/鍛冶工房",
        extraHonorEntry: HonorItemEntry? = null,
        extraDetailNote: String = "",
        completedWeapon: com.example.sw25floating.character.WeaponEntry
    ): PendingCraftOrder? {
        val freshPc = CharacterRepository.loadAll(context).firstOrNull { it.id == pc.id } ?: pc
        if (weaponIdx !in freshPc.weapons.indices) return null
        if (freshPc.money < cost) {
            android.widget.Toast.makeText(
                context,
                "${freshPc.characterName} の所持金が不足しています（必要:${cost}G / 所持:${freshPc.money}G）",
                android.widget.Toast.LENGTH_LONG
            ).show()
            return null
        }

        val oldWeapon = freshPc.weapons[weaponIdx]
        val wList = freshPc.weapons.toMutableList()
        wList.removeAt(weaponIdx)
        if (wList.isEmpty()) {
            val punchSkill = listOf("lvGra", "lvBat", "lvFig", "lvFen")
                .filter { freshPc.skillLevel(it) > 0 }
                .maxByOrNull { freshPc.skillLevel(it) } ?: "lvFig"
            wList.add(
                com.example.sw25floating.character.WeaponEntry(
                    name = "パンチ", usage = "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = punchSkill
                )
            )
        }

        val db = Sw25Database.getInstance(context)
        val curRegId = db.resolveCanonicalRegionId(getCurrentPartyRegionId(context))
        val curRegName = currentRegionDisplayName(context, curRegId)
        val cal = loadCalendar(context)
        val days = requiredDays.coerceAtLeast(1)
        val readyLabel = computeReadyDateDisplay(cal, days)

        val nextHonors = if (extraHonorEntry != null) freshPc.honorItems + extraHonorEntry else freshPc.honorItems
        val updatedPc = freshPc.withAppendedAssetLog(
            timestamp = CharacterRepository.nowTimestamp(),
            source = sourceTag,
            moneyDelta = -cost,
            reason = "「${oldWeapon.name}」$modLabel 依頼（『$curRegName』預かり・所要${days}日）",
            newMoney = freshPc.money - cost
        ).copy(weapons = wList, honorItems = nextHonors)

        CharacterRepository.upsert(context, updatedPc)
        PresetRepository.onCharacterSaved(context, updatedPc)

        val order = PendingCraftOrder(
            orderId = java.util.UUID.randomUUID().toString(),
            characterId = updatedPc.id,
            characterName = updatedPc.characterName,
            regionId = curRegId,
            regionName = curRegName,
            facilityName = facilityName,
            targetKind = "weapon",
            preferredSlotIndex = weaponIdx,
            originalItemName = oldWeapon.name,
            completedItemName = completedWeapon.name,
            modLabel = modLabel,
            requiredDays = days,
            orderedMorningIndex = cal.morningDayIndex(),
            readyMorningIndex = cal.morningDayIndex() + days,
            readyDateLabel = readyLabel,
            completedWeaponJson = completedWeapon.toJson().toString(),
            extraDetailNote = extraDetailNote
        )
        savePendingCraftOrders(context, loadPendingCraftOrders(context) + order)
        appendTravelLog(
            context,
            "【加工預かり】『$curRegName』の${facilityName}に「${oldWeapon.name}」の${modLabel}を依頼（所要${days}日・$readyLabel 受領可 / -${cost}G）。"
        )
        return order
    }

    fun enqueueArmorCraftOrder(
        context: Context,
        pc: CharacterSheet,
        armorIdx: Int,
        cost: Int,
        requiredDays: Int,
        modLabel: String,
        facilityName: String = "鍛冶工房",
        sourceTag: String = "自動/鍛冶工房",
        extraHonorEntry: HonorItemEntry? = null,
        extraDetailNote: String = "",
        completedArmor: com.example.sw25floating.character.ArmorEntry
    ): PendingCraftOrder? {
        val freshPc = CharacterRepository.loadAll(context).firstOrNull { it.id == pc.id } ?: pc
        if (armorIdx !in freshPc.armors.indices) return null
        if (freshPc.money < cost) {
            android.widget.Toast.makeText(
                context,
                "${freshPc.characterName} の所持金が不足しています（必要:${cost}G / 所持:${freshPc.money}G）",
                android.widget.Toast.LENGTH_LONG
            ).show()
            return null
        }

        val oldArmor = freshPc.armors[armorIdx]
        val aList = freshPc.armors.toMutableList()
        // armorCombos のインデックス位置を崩さないよう空枠として保持し、受領時に元のスロットへ自動復帰させる
        aList[armorIdx] = com.example.sw25floating.character.ArmorEntry(
            name = "",
            category = oldArmor.category,
            reqStr = 0,
            evaMod = 0,
            defPoint = 0,
            equipped = oldArmor.equipped
        )

        val db = Sw25Database.getInstance(context)
        val curRegId = db.resolveCanonicalRegionId(getCurrentPartyRegionId(context))
        val curRegName = currentRegionDisplayName(context, curRegId)
        val cal = loadCalendar(context)
        val days = requiredDays.coerceAtLeast(1)
        val readyLabel = computeReadyDateDisplay(cal, days)

        val nextHonors = if (extraHonorEntry != null) freshPc.honorItems + extraHonorEntry else freshPc.honorItems
        val updatedPc = freshPc.withAppendedAssetLog(
            timestamp = CharacterRepository.nowTimestamp(),
            source = sourceTag,
            moneyDelta = -cost,
            reason = "「${oldArmor.name}」$modLabel 依頼（『$curRegName』預かり・所要${days}日）",
            newMoney = freshPc.money - cost
        ).copy(armors = aList, honorItems = nextHonors)

        CharacterRepository.upsert(context, updatedPc)
        PresetRepository.onCharacterSaved(context, updatedPc)

        val order = PendingCraftOrder(
            orderId = java.util.UUID.randomUUID().toString(),
            characterId = updatedPc.id,
            characterName = updatedPc.characterName,
            regionId = curRegId,
            regionName = curRegName,
            facilityName = facilityName,
            targetKind = "armor",
            preferredSlotIndex = armorIdx,
            originalItemName = oldArmor.name,
            completedItemName = completedArmor.name,
            modLabel = modLabel,
            requiredDays = days,
            orderedMorningIndex = cal.morningDayIndex(),
            readyMorningIndex = cal.morningDayIndex() + days,
            readyDateLabel = readyLabel,
            completedArmorJson = completedArmor.toJson().toString(),
            extraDetailNote = extraDetailNote
        )
        savePendingCraftOrders(context, loadPendingCraftOrders(context) + order)
        appendTravelLog(
            context,
            "【加工預かり】『$curRegName』の${facilityName}に「${oldArmor.name}」の${modLabel}を依頼（所要${days}日・$readyLabel 受領可 / -${cost}G）。"
        )
        return order
    }

    fun enqueueBottleDollCraftOrder(
        context: Context,
        pc: CharacterSheet,
        cost: Int,
        requiredDays: Int,
        facilityName: String = "操霊魔術工房",
        completedDoll: MartialSchoolCatalog.CharacterBottleDollConfig
    ): PendingCraftOrder? {
        val freshPc = CharacterRepository.loadAll(context).firstOrNull { it.id == pc.id } ?: pc
        if (freshPc.money < cost) return null

        val db = Sw25Database.getInstance(context)
        val curRegId = db.resolveCanonicalRegionId(getCurrentPartyRegionId(context))
        val curRegName = currentRegionDisplayName(context, curRegId)
        val cal = loadCalendar(context)
        val days = requiredDays.coerceAtLeast(1)
        val readyLabel = computeReadyDateDisplay(cal, days)

        val updatedPc = freshPc.withAppendedAssetLog(
            timestamp = CharacterRepository.nowTimestamp(),
            source = "自動/魔術製作",
            moneyDelta = -cost,
            reason = "〈ボトルドール〉「${completedDoll.name}」(Lv.${completedDoll.level}) 自作開始（『$curRegName』所要${days}日）",
            newMoney = freshPc.money - cost
        )
        CharacterRepository.upsert(context, updatedPc)
        PresetRepository.onCharacterSaved(context, updatedPc)

        val order = PendingCraftOrder(
            orderId = java.util.UUID.randomUUID().toString(),
            characterId = updatedPc.id,
            characterName = updatedPc.characterName,
            regionId = curRegId,
            regionName = curRegName,
            facilityName = facilityName,
            targetKind = "bottle_doll",
            preferredSlotIndex = 0,
            originalItemName = "素体素材(Lv.${completedDoll.level})",
            completedItemName = "〈ボトルドール〉${completedDoll.name}(Lv.${completedDoll.level})",
            modLabel = "ボトルドール自作(Lv.${completedDoll.level})",
            requiredDays = days,
            orderedMorningIndex = cal.morningDayIndex(),
            readyMorningIndex = cal.morningDayIndex() + days,
            readyDateLabel = readyLabel,
            completedBottleDollJson = completedDoll.toJson().toString()
        )
        savePendingCraftOrders(context, loadPendingCraftOrders(context) + order)
        appendTravelLog(
            context,
            "【製作開始】『$curRegName』で〈ボトルドール〉「${completedDoll.name}」(Lv.${completedDoll.level})の製作を開始（所要${days}日・$readyLabel 完成）。"
        )
        return order
    }

    /**
     * 完成日数を満たしており、かつパーティが現在その町に滞在（または再訪）している加工品を自動的にキャラクターへ引き渡す。
     * 別の町に移動中の場合は現地保管状態を維持し、再訪時に自動受領する。
     */
    fun tryAutoDeliverReadyCraftOrders(context: Context, showToast: Boolean = true): List<PendingCraftOrder> {
        val currentOrders = loadPendingCraftOrders(context)
        if (currentOrders.isEmpty()) {
            lastDeliveredCraftOrders = emptyList()
            return emptyList()
        }
        val db = Sw25Database.getInstance(context)
        val cal = loadCalendar(context)
        val curRegId = db.resolveCanonicalRegionId(getCurrentPartyRegionId(context))

        val delivered = mutableListOf<PendingCraftOrder>()
        val remaining = mutableListOf<PendingCraftOrder>()
        var mutatedPendingState = false

        for (order in currentOrders) {
            if (!order.isReady(cal)) {
                remaining.add(order)
                continue
            }
            val orderReg = db.resolveCanonicalRegionId(order.regionId)
            if (orderReg != curRegId) {
                if (!order.notifiedReadyWhileAway) {
                    remaining.add(order.copy(notifiedReadyWhileAway = true))
                    mutatedPendingState = true
                    appendTravelLog(
                        context,
                        "【加工完成・現地保管中】『${order.regionName}』の${order.facilityName}で「${order.completedItemName}」が完成しました（『${order.regionName}』を再訪すると自動受領します）。"
                    )
                } else {
                    remaining.add(order)
                }
                continue
            }

            // 現在その町にいるため手間なく自動受領！
            val allChars = CharacterRepository.loadAll(context)
            val targetPc = allChars.firstOrNull { it.id == order.characterId }
                ?: allChars.firstOrNull { it.inParty }
                ?: allChars.firstOrNull()

            if (targetPc != null) {
                var nextPc = targetPc
                when (order.targetKind) {
                    "weapon" -> {
                        val completedW = try {
                            com.example.sw25floating.character.WeaponEntry.fromJson(JSONObject(order.completedWeaponJson))
                        } catch (_: Exception) {
                            null
                        }
                        if (completedW != null) {
                            val wList = nextPc.weapons.toMutableList()
                            if (wList.size == 1 && wList[0].name == "パンチ" && nextPc.skillLevel("lvGra") == 0) {
                                wList.clear()
                            }
                            val insIdx = order.preferredSlotIndex.coerceIn(0, wList.size)
                            wList.add(insIdx, completedW)
                            val inv = nextPc.ownedInventory.toMutableList()
                            if (order.originalItemName != completedW.name) {
                                val invIdx = inv.indexOfFirst { it.name == order.originalItemName && it.kind == "weapon" }
                                if (invIdx >= 0) {
                                    val entry = inv[invIdx]
                                    if (entry.quantity <= 1) {
                                        inv[invIdx] = entry.copy(name = completedW.name)
                                    } else {
                                        inv[invIdx] = entry.copy(quantity = entry.quantity - 1)
                                        inv.add(entry.copy(name = completedW.name, quantity = 1))
                                    }
                                }
                            }
                            nextPc = nextPc.copy(weapons = wList, ownedInventory = inv)
                        }
                    }
                    "armor" -> {
                        val completedA = try {
                            com.example.sw25floating.character.ArmorEntry.fromJson(JSONObject(order.completedArmorJson))
                        } catch (_: Exception) {
                            null
                        }
                        if (completedA != null) {
                            val aList = nextPc.armors.toMutableList()
                            val pIdx = order.preferredSlotIndex
                            if (pIdx in aList.indices && aList[pIdx].name.isBlank()) {
                                aList[pIdx] = completedA
                            } else {
                                aList.add(completedA)
                            }
                            val inv = nextPc.ownedInventory.toMutableList()
                            if (order.originalItemName != completedA.name) {
                                val isShield = completedA.category == "盾"
                                val expectedKind = if (isShield) "shield" else "armor"
                                val invIdx = inv.indexOfFirst { it.name == order.originalItemName && it.kind == expectedKind }
                                if (invIdx >= 0) {
                                    val entry = inv[invIdx]
                                    if (entry.quantity <= 1) {
                                        inv[invIdx] = entry.copy(name = completedA.name)
                                    } else {
                                        inv[invIdx] = entry.copy(quantity = entry.quantity - 1)
                                        inv.add(entry.copy(name = completedA.name, quantity = 1))
                                    }
                                }
                            }
                            nextPc = nextPc.copy(armors = aList, ownedInventory = inv)
                        }
                    }
                    "bottle_doll" -> {
                        val completedDoll = try {
                            MartialSchoolCatalog.CharacterBottleDollConfig.fromJson(JSONObject(order.completedBottleDollJson))
                        } catch (_: Exception) {
                            null
                        }
                        if (completedDoll != null) {
                            nextPc = nextPc.copy(bottleDollConfig = completedDoll)
                        }
                    }
                }
                CharacterRepository.upsert(context, nextPc)
                PresetRepository.onCharacterSaved(context, nextPc)
                delivered.add(order)
                mutatedPendingState = true
                appendTravelLog(
                    context,
                    "【加工受領】『${order.regionName}』の${order.facilityName}から完成した「${order.completedItemName}」（${order.characterName}／${order.modLabel}）を自動受領しました！"
                )
            }
        }

        if (mutatedPendingState) {
            savePendingCraftOrders(context, remaining)
        }
        lastDeliveredCraftOrders = delivered

        if (delivered.isNotEmpty() && showToast) {
            val itemText = delivered.joinToString("・") { "「${it.completedItemName}」(${it.characterName})" }
            val regText = delivered.first().regionName
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(
                    context.applicationContext,
                    "✨ 『$regText』の工房から完成品 $itemText を自動受領しました！",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
        return delivered
    }

    fun formatPendingCraftBannerText(context: Context): String? {
        val list = loadPendingCraftOrders(context)
        if (list.isEmpty()) return null
        val db = Sw25Database.getInstance(context)
        val cal = loadCalendar(context)
        val curReg = db.resolveCanonicalRegionId(getCurrentPartyRegionId(context))
        val readyElsewhere = list.filter { it.isReady(cal) && db.resolveCanonicalRegionId(it.regionId) != curReg }
        val inProgress = list.filter { !it.isReady(cal) }

        val parts = mutableListOf<String>()
        if (readyElsewhere.isNotEmpty()) {
            val first = readyElsewhere.first()
            val more = if (readyElsewhere.size > 1) " 他${readyElsewhere.size - 1}件" else ""
            parts.add("✅『${first.regionName}』で「${first.completedItemName}」完成保管中$more（再訪で自動受領）")
        }
        if (inProgress.isNotEmpty()) {
            val first = inProgress.minBy { it.remainingDays(cal) }
            val rem = first.remainingDays(cal)
            val more = if (inProgress.size > 1) " 他${inProgress.size - 1}件" else ""
            parts.add("🔨 加工中:「${first.completedItemName}」＠${first.regionName}（あと${rem}日）$more")
        }
        return parts.joinToString(" ／ ").ifBlank { null }
    }

    fun showPendingCraftOrdersDialog(context: Context, onStateChanged: (() -> Unit)? = null) {
        tryAutoDeliverReadyCraftOrders(context, showToast = true)
        val orders = loadPendingCraftOrders(context)
        if (orders.isEmpty()) {
            android.widget.Toast.makeText(context, "現在預けている加工品はありません（すべて受領済みです）", android.widget.Toast.LENGTH_SHORT).show()
            onStateChanged?.invoke()
            return
        }
        val db = Sw25Database.getInstance(context)
        val cal = loadCalendar(context)
        val curReg = db.resolveCanonicalRegionId(getCurrentPartyRegionId(context))
        val localInProgress = orders.filter { !it.isReady(cal) && db.resolveCanonicalRegionId(it.regionId) == curReg }

        val lines = orders.mapIndexed { idx, o ->
            val rem = o.remainingDays(cal)
            val stateStr = when {
                o.isReady(cal) && db.resolveCanonicalRegionId(o.regionId) != curReg ->
                    "✅ 完成・現地保管中（『${o.regionName}』を再訪すると自動受領）"
                o.isReady(cal) -> "✅ 受領可能"
                else -> "⏳ 加工中（あと ${rem} 日 ／ ${o.readyDateLabel}）"
            }
            "${idx + 1}. 【${o.characterName}】「${o.originalItemName} → ${o.completedItemName}」\n" +
                "   内容: ${o.modLabel} ＠『${o.regionName}』（${o.facilityName}）\n" +
                "   状態: $stateStr" +
                (if (o.extraDetailNote.isNotBlank()) "\n   備考: ${o.extraDetailNote}" else "")
        }.joinToString("\n\n")

        val builder = androidx.appcompat.app.AlertDialog.Builder(context)
            .setTitle("🔨 工房預かり中の武具・製作一覧（${orders.size}件）")
            .setMessage(
                "$lines\n\n※完成予定日以降にその街に滞在していれば自動で手元に受領されます。別の街へ移動していた場合は、再度その街を訪れた瞬間に自動受領されます。"
            )
            .setNegativeButton("閉じる", null)

        if (localInProgress.isNotEmpty()) {
            val minDays = localInProgress.minOf { it.remainingDays(cal) }.coerceAtLeast(1)
            val maxDays = localInProgress.maxOf { it.remainingDays(cal) }.coerceAtLeast(1)
            val waitDays = minDays
            builder.setPositiveButton("⏩ この街で${waitDays}日間滞在して受領") { _, _ ->
                advanceWorldHours(context, waitDays * 24, LivingExpenseMode.TOWN_STAY)
                onStateChanged?.invoke()
            }
            if (maxDays > minDays) {
                builder.setNeutralButton("⏩ 全品完成まで滞在(${maxDays}日)") { _, _ ->
                    advanceWorldHours(context, maxDays * 24, LivingExpenseMode.TOWN_STAY)
                    onStateChanged?.invoke()
                }
            }
        }
        builder.show()
    }
}
