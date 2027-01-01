package com.example.sw25floating.world

import com.example.sw25floating.data.WorldRoute
import org.json.JSONArray
import org.json.JSONObject

// ラクシア世界暦（ルールブックDX p.308: 1年=12ヶ月×30日=360日、1日の境界は午前6:00）
data class RaxiaCalendarState(
    val year: Int = 1,
    val month: Int = 4,
    val day: Int = 1,
    val hour: Int = 8
) {
    fun advanceHours(deltaHours: Int): RaxiaCalendarState {
        if (deltaHours <= 0) return this
        var totalHours = (((year - 1) * 360 + (month - 1) * 30 + (day - 1)) * 24) + hour + deltaHours
        if (totalHours < 0) totalHours = 0
        val newHour = totalHours % 24
        val totalDays = totalHours / 24
        val newDay = (totalDays % 30) + 1
        val totalMonths = totalDays / 30
        val newMonth = (totalMonths % 12) + 1
        val newYear = (totalMonths / 12) + 1
        return RaxiaCalendarState(newYear, newMonth, newDay, newHour)
    }

    fun restUntilMorning6Am(): Pair<RaxiaCalendarState, Int> {
        val hoursToNext6 = when {
            hour < 6 -> 6 - hour
            else -> (24 - hour) + 6
        }.coerceAtLeast(4)
        return advanceHours(hoursToNext6) to hoursToNext6
    }

    fun seasonLabel(): String = when (month) {
        3, 4, 5 -> "春"
        6, 7, 8 -> "夏"
        9, 10, 11 -> "秋"
        else -> "冬"
    }

    fun timeOfDayIcon(): String = when (hour) {
        in 6..16 -> "☀"
        in 17..19 -> "🌇"
        else -> "🌙"
    }

    fun formatDisplay(): String {
        val hh = String.format("%02d:00", hour)
        return "${timeOfDayIcon()} 第${year}年目 ${month}月${day}日(${seasonLabel()}) $hh"
    }

    fun dayStampKey(): String = "${year}_${month}_${day}"

    fun absoluteHours(): Long =
        ((((year - 1).toLong() * 360L) + ((month - 1).toLong() * 30L) + (day - 1).toLong()) * 24L) + hour.toLong()

    /**
     * SW2.5 ラクシア暦の1日の境界（午前6:00：DX p.308）を何回またいだかを算出する
     */
    fun morningDayIndex(): Long = Math.floorDiv(this.absoluteHours() - 6L, 24L)

    fun countMorning6AmBoundariesCrossedTo(after: RaxiaCalendarState): Int {
        val beforeDayIdx = this.morningDayIndex()
        val afterDayIdx = after.morningDayIndex()
        return (afterDayIdx - beforeDayIdx).coerceAtLeast(0L).toInt()
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("year", year)
        put("month", month)
        put("day", day)
        put("hour", hour)
    }

    companion object {
        fun fromJson(raw: String): RaxiaCalendarState {
            if (raw.isBlank()) return RaxiaCalendarState()
            return try {
                val o = JSONObject(raw)
                RaxiaCalendarState(
                    year = o.optInt("year", 1).coerceAtLeast(1),
                    month = o.optInt("month", 4).coerceIn(1, 12),
                    day = o.optInt("day", 1).coerceIn(1, 30),
                    hour = o.optInt("hour", 8).coerceIn(0, 23)
                )
            } catch (_: Exception) {
                RaxiaCalendarState()
            }
        }
    }
}

// 神聖魔法の勢力圏判定結果（ルールブックDX p.103-104, 311-314準拠）
data class DivineSphereStatus(
    val pcName: String,
    val priestLv: Int,
    val godName: String,
    val godRank: String,        // "古代神" | "大神" | "小神"
    val baseExtraMp: Int,       // 0 | 1 | 2
    val effectiveExtraMp: Int,  // 〈浄化の聖印〉または「ほこら」建立済みなら 0
    val mitigationNote: String,
    val explanation: String
)

// 複数都市乗り継ぎルートステップ
data class PlannedRouteLeg(
    val fromRegionId: String,
    val fromRegionName: String,
    val toRegionId: String,
    val toRegionName: String,
    val route: WorldRoute
)

data class PlannedItinerary(
    val title: String,
    val legs: List<PlannedRouteLeg>,
    val totalHours: Int,
    val totalCostForParty: Int,
    val perPersonApprox: Int,
    val maxDangerRate: Int
) {
    fun durationSummary(): String {
        return if (totalHours < 24) {
            "計${totalHours}時間"
        } else {
            val d = totalHours / 24
            val h = totalHours % 24
            if (h == 0) "計${d}日" else "計${d}日${h}時間"
        }
    }

    fun stepsSummary(): String =
        legs.joinToString(" → ") { leg ->
            "${leg.fromRegionName}［${leg.route.transportIcon()}${leg.route.transportLabel()}］"
        } + (legs.lastOrNull()?.let { " → ${it.toRegionName}" } ?: "")
}

// “奈落の魔域”（シャロウアビス）＆ 北方“奈落”遠征インスタンス
data class ShallowAbyssInstance(
    val id: String,
    val regionId: String,
    val regionName: String,
    val title: String,
    val threatLevel: Int,
    val isAppraised: Boolean = false,
    val appraisedBy: String = "",
    val warpEnvironment: String = "",
    val guardianMonsterId: String = "",
    val guardianMonsterName: String = "",
    val guardianCount: Int = 1,
    val swordShardCount: Int = 0,
    val stage: Int = 0 // 0:未突入, 1:外縁突破(核の前), 2:守護魔神撃破(核破壊可), 3:〈奈落の核〉破壊完了
) {
    fun displayThreatLabel(): String =
        if (isAppraised || stage >= 2) "脅威度 $threatLevel" else "脅威度 ？？？［未判別］"

    fun estimatedAbyssShards(partySize: Int): Int {
        val base = when {
            threatLevel >= 15 -> 8
            threatLevel >= 11 -> 6
            threatLevel >= 7 -> 4
            threatLevel >= 4 -> 3
            else -> 2
        }
        return base + (partySize.coerceIn(1, 6) / 2)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("regionId", regionId)
        put("regionName", regionName)
        put("title", title)
        put("threatLevel", threatLevel)
        put("isAppraised", isAppraised)
        put("appraisedBy", appraisedBy)
        put("warpEnvironment", warpEnvironment)
        put("guardianMonsterId", guardianMonsterId)
        put("guardianMonsterName", guardianMonsterName)
        put("guardianCount", guardianCount)
        put("swordShardCount", swordShardCount)
        put("stage", stage)
    }

    companion object {
        fun fromJson(o: JSONObject): ShallowAbyssInstance = ShallowAbyssInstance(
            id = o.optString("id", ""),
            regionId = o.optString("regionId", "bullight_harves"),
            regionName = o.optString("regionName", ""),
            title = o.optString("title", "“奈落の魔域”"),
            threatLevel = o.optInt("threatLevel", 4),
            isAppraised = o.optBoolean("isAppraised", false),
            appraisedBy = o.optString("appraisedBy", ""),
            warpEnvironment = o.optString("warpEnvironment", ""),
            guardianMonsterId = o.optString("guardianMonsterId", ""),
            guardianMonsterName = o.optString("guardianMonsterName", "魔神"),
            guardianCount = o.optInt("guardianCount", 1),
            swordShardCount = o.optInt("swordShardCount", 0),
            stage = o.optInt("stage", 0)
        )
    }
}

// 冒険者ギルドの地域別依頼データ
data class RegionalGuildQuest(
    val id: String,
    val regionId: String,
    val category: String, // "魔域討伐" | "街道・鉄道警備" | "魔物討伐" | "遺跡・迷宮調査"
    val title: String,
    val client: String,
    val targetLv: Int,
    val enemyMonsterId: String,
    val enemyName: String,
    val enemyCount: Int,
    val swordShards: Int,
    val rewardGoldPerPc: Int,
    val rewardExpPerPc: Int,
    val rewardHonor: Int,
    val description: String,
    val status: String = "open" // "open" | "battle_won" | "completed"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("regionId", regionId)
        put("category", category)
        put("title", title)
        put("client", client)
        put("targetLv", targetLv)
        put("enemyMonsterId", enemyMonsterId)
        put("enemyName", enemyName)
        put("enemyCount", enemyCount)
        put("swordShards", swordShards)
        put("rewardGoldPerPc", rewardGoldPerPc)
        put("rewardExpPerPc", rewardExpPerPc)
        put("rewardHonor", rewardHonor)
        put("description", description)
        put("status", status)
    }

    companion object {
        fun fromJson(o: JSONObject): RegionalGuildQuest = RegionalGuildQuest(
            id = o.optString("id", ""),
            regionId = o.optString("regionId", ""),
            category = o.optString("category", "魔物討伐"),
            title = o.optString("title", "討伐依頼"),
            client = o.optString("client", "冒険者ギルド"),
            targetLv = o.optInt("targetLv", 2),
            enemyMonsterId = o.optString("enemyMonsterId", ""),
            enemyName = o.optString("enemyName", ""),
            enemyCount = o.optInt("enemyCount", 1),
            swordShards = o.optInt("swordShards", 0),
            rewardGoldPerPc = o.optInt("rewardGoldPerPc", 300),
            rewardExpPerPc = o.optInt("rewardExpPerPc", 200),
            rewardHonor = o.optInt("rewardHonor", 10),
            description = o.optString("description", ""),
            status = o.optString("status", "open")
        )
    }
}

// CombatActivity と連携するワールド戦闘エンカウントペイロード
data class WorldCombatPayload(
    val sourceKind: String, // "abyss_guardian" | "guild_quest" | "travel_ambush" | "arena_match" | "northern_abyss"
    val referenceId: String,
    val title: String,
    val regionId: String,
    val monsterIds: List<Pair<String, Int>>, // (monsterId, count)
    val swordShardsOnLeader: Int = 0,
    val suggestedGoldPerPc: Int = 0,
    val suggestedExpPerPc: Int = 0,
    val suggestedHonor: Int = 0
) {
    fun toJsonString(): String = JSONObject().apply {
        put("sourceKind", sourceKind)
        put("referenceId", referenceId)
        put("title", title)
        put("regionId", regionId)
        put("swordShardsOnLeader", swordShardsOnLeader)
        put("suggestedGoldPerPc", suggestedGoldPerPc)
        put("suggestedExpPerPc", suggestedExpPerPc)
        put("suggestedHonor", suggestedHonor)
        put("monsters", JSONArray().apply {
            monsterIds.forEach { (mid, cnt) ->
                put(JSONObject().apply {
                    put("monsterId", mid)
                    put("count", cnt)
                })
            }
        })
    }.toString()

    companion object {
        fun fromJsonString(raw: String): WorldCombatPayload? {
            if (raw.isBlank()) return null
            return try {
                val o = JSONObject(raw)
                val arr = o.optJSONArray("monsters") ?: JSONArray()
                val mons = (0 until arr.length()).mapNotNull { idx ->
                    val mo = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val mid = mo.optString("monsterId", "")
                    if (mid.isBlank()) null else (mid to mo.optInt("count", 1).coerceIn(1, 8))
                }
                WorldCombatPayload(
                    sourceKind = o.optString("sourceKind", ""),
                    referenceId = o.optString("referenceId", ""),
                    title = o.optString("title", "遭遇戦"),
                    regionId = o.optString("regionId", ""),
                    monsterIds = mons,
                    swordShardsOnLeader = o.optInt("swordShardsOnLeader", 0),
                    suggestedGoldPerPc = o.optInt("suggestedGoldPerPc", 0),
                    suggestedExpPerPc = o.optInt("suggestedExpPerPc", 0),
                    suggestedHonor = o.optInt("suggestedHonor", 0)
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

/**
 * 鍛冶・アビス・呪刻・ボトルドール作成などの日数経過後受領キュー（現地滞在時・再訪時に自動受領）
 */
data class PendingCraftOrder(
    val orderId: String,
    val characterId: String,
    val characterName: String,
    val regionId: String,
    val regionName: String,
    val facilityName: String,
    val targetKind: String,          // "weapon" | "armor" | "bottle_doll"
    val preferredSlotIndex: Int = 0,
    val originalItemName: String,
    val completedItemName: String,
    val modLabel: String,
    val requiredDays: Int,
    val orderedMorningIndex: Long,
    val readyMorningIndex: Long,
    val readyDateLabel: String,
    val completedWeaponJson: String = "",
    val completedArmorJson: String = "",
    val completedBottleDollJson: String = "",
    val extraDetailNote: String = "",
    val notifiedReadyWhileAway: Boolean = false
) {
    fun remainingDays(cal: RaxiaCalendarState): Int =
        (readyMorningIndex - cal.morningDayIndex()).coerceAtLeast(0L).toInt()

    fun isReady(cal: RaxiaCalendarState): Boolean =
        cal.morningDayIndex() >= readyMorningIndex

    fun toJson(): JSONObject = JSONObject().apply {
        put("orderId", orderId)
        put("characterId", characterId)
        put("characterName", characterName)
        put("regionId", regionId)
        put("regionName", regionName)
        put("facilityName", facilityName)
        put("targetKind", targetKind)
        put("preferredSlotIndex", preferredSlotIndex)
        put("originalItemName", originalItemName)
        put("completedItemName", completedItemName)
        put("modLabel", modLabel)
        put("requiredDays", requiredDays)
        put("orderedMorningIndex", orderedMorningIndex)
        put("readyMorningIndex", readyMorningIndex)
        put("readyDateLabel", readyDateLabel)
        put("completedWeaponJson", completedWeaponJson)
        put("completedArmorJson", completedArmorJson)
        put("completedBottleDollJson", completedBottleDollJson)
        put("extraDetailNote", extraDetailNote)
        put("notifiedReadyWhileAway", notifiedReadyWhileAway)
    }

    companion object {
        fun fromJson(o: JSONObject): PendingCraftOrder = PendingCraftOrder(
            orderId = o.optString("orderId", ""),
            characterId = o.optString("characterId", ""),
            characterName = o.optString("characterName", "冒険者"),
            regionId = o.optString("regionId", "bullight_harves"),
            regionName = o.optString("regionName", "街"),
            facilityName = o.optString("facilityName", "鍛冶工房"),
            targetKind = o.optString("targetKind", "weapon"),
            preferredSlotIndex = o.optInt("preferredSlotIndex", 0),
            originalItemName = o.optString("originalItemName", ""),
            completedItemName = o.optString("completedItemName", ""),
            modLabel = o.optString("modLabel", "武具加工"),
            requiredDays = o.optInt("requiredDays", 1).coerceAtLeast(1),
            orderedMorningIndex = o.optLong("orderedMorningIndex", 0L),
            readyMorningIndex = o.optLong("readyMorningIndex", 0L),
            readyDateLabel = o.optString("readyDateLabel", ""),
            completedWeaponJson = o.optString("completedWeaponJson", ""),
            completedArmorJson = o.optString("completedArmorJson", ""),
            completedBottleDollJson = o.optString("completedBottleDollJson", ""),
            extraDetailNote = o.optString("extraDetailNote", ""),
            notifiedReadyWhileAway = o.optBoolean("notifiedReadyWhileAway", false)
        )
    }
}
