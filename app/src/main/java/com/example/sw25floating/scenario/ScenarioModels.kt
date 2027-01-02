package com.example.sw25floating.scenario

import android.content.Context
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.data.Sw25Database
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// 会話タイムラインの発話ロール
enum class ChatSpeakerRole {
    GM_NARRATION, // GMナレーション・情景描写カード（中央）
    NPC_LEFT,     // NPC発言吹き出し（左寄せ・アバター＆肩書付き）
    PLAYER_RIGHT, // プレイヤー選択発言・行動宣言吹き出し（右寄せ）
    SYSTEM_CHIP   // 判定結果・報酬・状態変化チップ（中央コンパクト）
}

data class ScenarioChatEntry(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatSpeakerRole,
    val speakerName: String = "",
    val speakerTitle: String = "",
    val avatarEmoji: String = "🎭",
    val avatarColorHex: String = "#38BDF8",
    val text: String,
    val subBadge: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("role", role.name)
        put("speakerName", speakerName)
        put("speakerTitle", speakerTitle)
        put("avatarEmoji", avatarEmoji)
        put("avatarColorHex", avatarColorHex)
        put("text", text)
        put("subBadge", subBadge)
    }

    companion object {
        fun fromJson(o: JSONObject): ScenarioChatEntry {
            val rName = o.optString("role", ChatSpeakerRole.GM_NARRATION.name)
            val role = ChatSpeakerRole.values().firstOrNull { it.name == rName } ?: ChatSpeakerRole.GM_NARRATION
            return ScenarioChatEntry(
                id = o.optString("id", UUID.randomUUID().toString()),
                role = role,
                speakerName = o.optString("speakerName", ""),
                speakerTitle = o.optString("speakerTitle", ""),
                avatarEmoji = o.optString("avatarEmoji", "🎭"),
                avatarColorHex = o.optString("avatarColorHex", "#38BDF8"),
                text = o.optString("text", ""),
                subBadge = o.optString("subBadge", "")
            )
        }
    }
}

// SW2.5 シナリオ中の状況別・行為判定実行モード
enum class CheckExecutionMode(val badgeLabel: String, val ruleExplanation: String) {
    REPRESENTATIVE(
        "代表者1名が判定",
        "パーティから適任の代表者1名を選んで2d6を振ります（解除・宝物鑑定・素手捕縛など）。"
    ),
    PARTY_ANY_ONE(
        "パーティ全体［誰か1人成功／最高値採用］",
        "パーティ全員が同時に判定を行い、1人でも目標値に達すれば成功（段階成果がある場合は最高達成値を採用）します。"
    ),
    PARTY_ALL_REQUIRED(
        "パーティ全体［全員成功必須］",
        "パーティ全員が個別に判定を行い、全員が目標値以上を出さなければ成功になりません（集団隠密など）。"
    ),
    PARTY_INDIVIDUAL_SAVE(
        "パーティ全体［個別抵抗・個別適用］",
        "パーティ全員が個別に抵抗・回避判定を行い、失敗したキャラクターごとにダメージや病気・呪い等を適用します。"
    ),
    VANGUARD_TWO(
        "前衛・先頭2名が判定",
        "通路の先頭を歩く前衛2名が対象となり、それぞれ個別に罠回避や登攀などの判定を行います。"
    )
}

// SW2.5 公式行為判定種別（屋内/自然環境のレンジャー適性・スカウト用ツール有無・金属鎧ペナルティ対応）
enum class CheckSkillKind(val displayName: String, val isVerbalOrMagic: Boolean = false) {
    SEARCH_INDOOR("探索判定［屋内・迷宮］"),
    SEARCH_NATURE("探索判定［自然・水路・庭園］"),
    LISTEN("聞き耳判定"),
    DISARM_INDOOR("解除判定［鍵開け・罠解除］"),
    TRAP_EVADE_INDOOR("罠回避判定"),
    DANGER_SENSE_NATURE("危険感知判定［自然環境］"),
    STEALTH_NATURE("隠密判定"),
    CLIMB_JUMP("登攀・運動判定"),
    LORE_SAGE("見識判定"),
    DISEASE_LORE("病気知識判定"),
    PHARMACY_LORE("薬品学判定"),
    LITERATURE_SEARCH("文献判定"),
    TREASURE_APPRAISAL("宝物鑑定判定"),
    GATHER_INFO("聞き込み判定", isVerbalOrMagic = true),
    DISGUISE("変装判定"),
    ADV_INT("冒険者Lv＋知力ボーナス判定"),
    VIT_RESIST("生命抵抗力判定"),
    MND_RESIST("精神抵抗力判定"),
    PUNCH_HIT("素手（パンチ）命中力判定"),
    WEATHER_FORECAST("天候予測判定")
}

data class ActionCheckSpec(
    val checkId: String,
    val title: String,
    val skillKind: CheckSkillKind,
    val mode: CheckExecutionMode,
    val targetDc: Int,
    val extraFlatBonus: Int = 0,
    val description: String = ""
)

data class IndividualRollOutcome(
    val charId: String,
    val charName: String,
    val skillBreakdown: String,
    val baseModifier: Int,
    val d1: Int,
    val d2: Int,
    val isFumble1Zoro: Boolean,
    val isCritical6Zoro: Boolean,
    val totalValue: Int,
    val isSuccess: Boolean,
    val fumbleExpAwarded: Boolean
) {
    fun formatLine(dc: Int): String {
        val diceTag = when {
            isCritical6Zoro -> "[6,6]🌟6ゾロ自動成功!"
            isFumble1Zoro -> "[1,1]💥1ゾロ自動失敗(+50EXP!)"
            else -> "[$d1,$d2]"
        }
        val judge = if (isSuccess) "成功" else "失敗"
        val modSign = if (baseModifier >= 0) "+$baseModifier" else "$baseModifier"
        return "・${charName}（${skillBreakdown} ${modSign}）+ ${diceTag} ⇒ 達成値【${totalValue}】 vs 目標${dc} → 【${judge}】"
    }
}

data class ActionCheckResult(
    val spec: ActionCheckSpec,
    val outcomes: List<IndividualRollOutcome>,
    val overallSuccess: Boolean,
    val highestTotal: Int,
    val successCount: Int
) {
    fun formatChipText(): String {
        val head = "🎲 ${spec.title}（目標値 ${spec.targetDc} ／ ${spec.mode.badgeLabel}）"
        val lines = outcomes.joinToString("\n") { it.formatLine(spec.targetDc) }
        val verdict = when (spec.mode) {
            CheckExecutionMode.PARTY_INDIVIDUAL_SAVE, CheckExecutionMode.VANGUARD_TWO ->
                "結果: 成功 ${successCount}名 ／ 失敗 ${outcomes.size - successCount}名"
            CheckExecutionMode.PARTY_ANY_ONE ->
                if (overallSuccess) "判定結果: ✨ パーティ成功！（最高達成値 ${highestTotal}）" else "判定結果: ❌ 全員失敗（最高達成値 ${highestTotal}）"
            CheckExecutionMode.PARTY_ALL_REQUIRED ->
                if (overallSuccess) "判定結果: ✨ 全員成功！" else "判定結果: ⚠ 失敗者あり（全員成功ならず）"
            CheckExecutionMode.REPRESENTATIVE ->
                if (overallSuccess) "判定結果: ✨ 成功！（達成値 ${highestTotal}）" else "判定結果: ❌ 失敗（達成値 ${highestTotal}）"
        }
        return "$head\n$lines\n$verdict"
    }
}

// プレイヤー選択肢ボタンモデル
data class ScenarioChoiceOption(
    val id: String,
    val categoryIcon: String,
    val label: String,
    val playerSpeechText: String = "",
    val subHint: String = "",
    val accentStyle: String = "primary" // "primary" | "check" | "move" | "combat" | "sub" | "warn"
)

// ダンジョンマップ描画用の部屋＆扉モデル
enum class DoorLockKind(val badge: String) {
    NONE(""),
    NORMAL_LOCK("🔒鍵"),
    MAGIC_LOCK("🔮魔鍵"),
    MARBLE_STAR_3("★★★"),
    MARBLE_STAR_4("★★★★"),
    MARBLE_STAR_5("★★★★★"),
    PASSWORD_LOCK("🗣合言葉"),
    HIDDEN_DOOR("👁隠し扉"),
    PITFALL_HAZARD("🕳落穴")
}

data class DungeonRoomNode(
    val id: String,
    val code: String,      // "A".."P2", "B2F", "①".."⑥"
    val name: String,
    val xNorm: Int,        // 0..1000
    val yNorm: Int,        // 0..1000
    val icon: String = "",
    val isSecretUntilFound: Boolean = false,
    val isDarkZone: Boolean = false,
    val environment: String = "屋内" // "屋内" | "自然"
)

data class DungeonDoorEdge(
    val id: String,        // "#1", "#5", etc.
    val fromRoomId: String,
    val toRoomId: String,
    val label: String,
    val lockKind: DoorLockKind = DoorLockKind.NONE,
    val requiredStars: Int = 0,
    val isSecretEdge: Boolean = false
)

data class DungeonFloorSpec(
    val floorId: String,
    val title: String,
    val rooms: List<DungeonRoomNode>,
    val edges: List<DungeonDoorEdge>
)

// 各PCのシナリオ探索中個別ステータス（HP/MP・腐肺病・毒・呪い・神像許可・案内人祝福）
data class PcScenarioStatus(
    val charId: String,
    val currentHp: Int,
    val maxHp: Int,
    val currentMp: Int,
    val maxMp: Int,
    val hasRotLungDisease: Boolean = false,  // 腐肺病（発声・魔法行使-2）
    val ateMushroomToday: Boolean = false,   // 薬用キノコ摂取済（翌朝抵抗+2）
    val hasPoisonDebuff: Boolean = false,    // 毒ガス（命中・回避-1）
    val hasWraithCurse: Boolean = false,     // 死人の囁き呪い（全行為判定-1）
    val haruhraPermitted: Boolean = false,   // 「ハルーラに許されし者」
    val evePermitted: Boolean = false,       // 「イーヴに許されし者」
    val fairySpringSips: Int = 0,            // 妖精の泉を飲んだ回数 (0..3)
    val guideWeaponBuff: Boolean = false,    // 案内人②: 魔法の武器化＋命中+1/物理D+1
    val guideArmorBuff: Boolean = false,     // 案内人③: 被ダメージ-1
    val guideResistBuff: Boolean = false     // 案内人④: 生命・精神抵抗+1
) {
    fun vitBonusDelta(): Int = if (fairySpringSips in 1..2) 1 else 0
    fun mndBonusDelta(): Int = if (fairySpringSips == 1) -1 else 0

    fun statusTags(): List<String> {
        val list = mutableListOf<String>()
        if (hasRotLungDisease) list.add("🍄腐肺病(-2)")
        if (hasPoisonDebuff) list.add("☠毒(命回-1)")
        if (hasWraithCurse) list.add("👻呪い(判定-1)")
        if (haruhraPermitted) list.add("🌟ハルーラ許")
        if (evePermitted) list.add("🛡イーヴ許")
        if (fairySpringSips == 1) list.add("💧泉(生B+1/精B-1)")
        else if (fairySpringSips == 2) list.add("💧泉(生B+1)")
        if (guideWeaponBuff) list.add("⚔魔剣祝福(+1)")
        if (guideArmorBuff) list.add("🛡守護祝福(被D-1)")
        if (guideResistBuff) list.add("✨抵抗祝福(+1)")
        return list
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("charId", charId)
        put("currentHp", currentHp)
        put("maxHp", maxHp)
        put("currentMp", currentMp)
        put("maxMp", maxMp)
        put("hasRotLungDisease", hasRotLungDisease)
        put("ateMushroomToday", ateMushroomToday)
        put("hasPoisonDebuff", hasPoisonDebuff)
        put("hasWraithCurse", hasWraithCurse)
        put("haruhraPermitted", haruhraPermitted)
        put("evePermitted", evePermitted)
        put("fairySpringSips", fairySpringSips)
        put("guideWeaponBuff", guideWeaponBuff)
        put("guideArmorBuff", guideArmorBuff)
        put("guideResistBuff", guideResistBuff)
    }

    companion object {
        fun fromSheet(sheet: CharacterSheet): PcScenarioStatus = PcScenarioStatus(
            charId = sheet.id,
            currentHp = sheet.maxHp(),
            maxHp = sheet.maxHp(),
            currentMp = sheet.maxMp(),
            maxMp = sheet.maxMp()
        )

        fun fromJson(o: JSONObject): PcScenarioStatus = PcScenarioStatus(
            charId = o.optString("charId", ""),
            currentHp = o.optInt("currentHp", 20),
            maxHp = o.optInt("maxHp", 20),
            currentMp = o.optInt("currentMp", 10),
            maxMp = o.optInt("maxMp", 10),
            hasRotLungDisease = o.optBoolean("hasRotLungDisease", false),
            ateMushroomToday = o.optBoolean("ateMushroomToday", false),
            hasPoisonDebuff = o.optBoolean("hasPoisonDebuff", false),
            hasWraithCurse = o.optBoolean("hasWraithCurse", false),
            haruhraPermitted = o.optBoolean("haruhraPermitted", false),
            evePermitted = o.optBoolean("evePermitted", false),
            fairySpringSips = o.optInt("fairySpringSips", 0),
            guideWeaponBuff = o.optBoolean("guideWeaponBuff", false),
            guideArmorBuff = o.optBoolean("guideArmorBuff", false),
            guideResistBuff = o.optBoolean("guideResistBuff", false)
        )
    }
}

// シナリオ戦闘起動スペック（CombatActivity連携用）
data class ScenarioBattleSpec(
    val battleId: String,
    val title: String,
    val monsters: List<Pair<String, Int>>,
    val leaderSwordShards: Int = 0,
    val useAgedMeatLure: Boolean = false,
    val enemyAmbush: Boolean = false,
    val partyAmbushBonus: Boolean = false,
    val phantomWeaknessKnown: Boolean = false,
    val nonLethalMagiBattle: Boolean = false,
    val openingThunderPts: Int = 0,
    val enemyPreBuffed: Boolean = false,
    val subdueBossAtHpLe: Int = 0,
    val griffonGimmickTag: String = "",
    val bmArenaRegulation: String = "",
    val bmArenaAiRoll: Int = 0
) {
    fun toJsonString(pcStatuses: Map<String, PcScenarioStatus>): String = JSONObject().apply {
        put("battleId", battleId)
        put("title", title)
        put("leaderSwordShards", leaderSwordShards)
        put("useAgedMeatLure", useAgedMeatLure)
        put("enemyAmbush", enemyAmbush)
        put("partyAmbushBonus", partyAmbushBonus)
        put("phantomWeaknessKnown", phantomWeaknessKnown)
        put("nonLethalMagiBattle", nonLethalMagiBattle)
        put("openingThunderPts", openingThunderPts)
        put("enemyPreBuffed", enemyPreBuffed)
        put("subdueBossAtHpLe", subdueBossAtHpLe)
        if (griffonGimmickTag.isNotEmpty()) put("griffonGimmickTag", griffonGimmickTag)
        if (bmArenaRegulation.isNotEmpty()) put("bmArenaRegulation", bmArenaRegulation)
        if (bmArenaAiRoll > 0) put("bmArenaAiRoll", bmArenaAiRoll)
        put("monsters", JSONArray().apply {
            monsters.forEach { (mid, cnt) ->
                put(JSONObject().apply {
                    put("monsterId", mid)
                    put("count", cnt)
                })
            }
        })
        val statusObj = JSONObject()
        pcStatuses.forEach { (cid, st) -> statusObj.put(cid, st.toJson()) }
        put("pcStatuses", statusObj)
    }.toString()
}

// 永続化可能なシナリオ進行ステート
data class ScenarioRuntimeState(
    val scenarioId: String,
    var sceneId: String = "intro",
    var currentRoomId: String = "",
    var inDungeonMapMode: Boolean = false,
    var diveCount: Int = 1,
    var isCompleted: Boolean = false,
    val visitedRooms: MutableSet<String> = LinkedHashSet(),
    val clearedRooms: MutableSet<String> = LinkedHashSet(),
    val unlockedDoors: MutableSet<String> = LinkedHashSet(),
    val disarmedTraps: MutableSet<String> = LinkedHashSet(),
    val discoveredSecrets: MutableSet<String> = LinkedHashSet(),
    val insertedStarKeys: MutableMap<String, List<Int>> = LinkedHashMap(), // doorId -> [1, 2] etc.
    val flags: MutableSet<String> = LinkedHashSet(),
    val counters: MutableMap<String, Int> = LinkedHashMap(),
    val pcStatuses: MutableMap<String, PcScenarioStatus> = LinkedHashMap(),
    val chatHistory: MutableList<ScenarioChatEntry> = ArrayList(),
    var pendingBattleId: String = ""
) {
    fun flag(key: String): Boolean = key in flags
    fun setFlag(key: String, enabled: Boolean = true) {
        if (enabled) flags.add(key) else flags.remove(key)
    }

    fun getFlagString(key: String, default: String = ""): String {
        val prefix = "__kv__${key}="
        return flags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix) ?: default
    }

    fun setFlagString(key: String, value: String) {
        val prefix = "__kv__${key}="
        flags.removeAll { it.startsWith(prefix) }
        if (value.isNotEmpty()) {
            flags.add("$prefix$value")
        }
    }

    fun count(key: String, default: Int = 0): Int = counters[key] ?: default
    fun setCount(key: String, value: Int) {
        counters[key] = value
    }
    fun addCount(key: String, delta: Int): Int {
        val next = count(key, 0) + delta
        counters[key] = next
        return next
    }

    fun appendChat(entry: ScenarioChatEntry) {
        chatHistory.add(entry)
        if (chatHistory.size > 160) {
            val trim = chatHistory.size - 160
            repeat(trim) { chatHistory.removeAt(0) }
        }
    }

    fun appendGm(text: String, badge: String = "") {
        appendChat(
            ScenarioChatEntry(
                role = ChatSpeakerRole.GM_NARRATION,
                speakerName = "GM（進行）",
                text = text,
                subBadge = badge
            )
        )
    }

    fun appendNpc(
        name: String,
        title: String,
        emoji: String,
        colorHex: String,
        speech: String
    ) {
        appendChat(
            ScenarioChatEntry(
                role = ChatSpeakerRole.NPC_LEFT,
                speakerName = name,
                speakerTitle = title,
                avatarEmoji = emoji,
                avatarColorHex = colorHex,
                text = speech
            )
        )
    }

    fun appendPlayer(speech: String, speakerLabel: String = "パーティの選択") {
        if (speech.isBlank()) return
        appendChat(
            ScenarioChatEntry(
                role = ChatSpeakerRole.PLAYER_RIGHT,
                speakerName = speakerLabel,
                text = speech
            )
        )
    }

    fun appendSystem(text: String, badge: String = "システム") {
        appendChat(
            ScenarioChatEntry(
                role = ChatSpeakerRole.SYSTEM_CHIP,
                text = text,
                subBadge = badge
            )
        )
    }

    fun syncPartySheets(party: List<CharacterSheet>) {
        for (pc in party) {
            val cur = pcStatuses[pc.id]
            val mHp = pc.maxHp()
            val mMp = pc.maxMp()
            if (cur == null) {
                pcStatuses[pc.id] = PcScenarioStatus.fromSheet(pc)
            } else {
                pcStatuses[pc.id] = cur.copy(
                    maxHp = mHp,
                    maxMp = mMp,
                    currentHp = cur.currentHp.coerceIn(0, mHp),
                    currentMp = cur.currentMp.coerceIn(0, mMp)
                )
            }
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("scenarioId", scenarioId)
        put("sceneId", sceneId)
        put("currentRoomId", currentRoomId)
        put("inDungeonMapMode", inDungeonMapMode)
        put("diveCount", diveCount)
        put("isCompleted", isCompleted)
        put("pendingBattleId", pendingBattleId)
        put("visitedRooms", JSONArray().apply { visitedRooms.forEach { put(it) } })
        put("clearedRooms", JSONArray().apply { clearedRooms.forEach { put(it) } })
        put("unlockedDoors", JSONArray().apply { unlockedDoors.forEach { put(it) } })
        put("disarmedTraps", JSONArray().apply { disarmedTraps.forEach { put(it) } })
        put("discoveredSecrets", JSONArray().apply { discoveredSecrets.forEach { put(it) } })
        val skObj = JSONObject()
        insertedStarKeys.forEach { (doorId, stars) ->
            skObj.put(doorId, JSONArray().apply { stars.forEach { put(it) } })
        }
        put("insertedStarKeys", skObj)
        put("flags", JSONArray().apply { flags.forEach { put(it) } })
        val cntObj = JSONObject()
        counters.forEach { (k, v) -> cntObj.put(k, v) }
        put("counters", cntObj)
        val pcObj = JSONObject()
        pcStatuses.forEach { (cid, st) -> pcObj.put(cid, st.toJson()) }
        put("pcStatuses", pcObj)
        put("chatHistory", JSONArray().apply { chatHistory.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(raw: String, fallbackScenarioId: String): ScenarioRuntimeState {
            if (raw.isBlank()) return ScenarioRuntimeState(fallbackScenarioId)
            return try {
                val o = JSONObject(raw)
                val st = ScenarioRuntimeState(
                    scenarioId = o.optString("scenarioId", fallbackScenarioId),
                    sceneId = o.optString("sceneId", "intro"),
                    currentRoomId = o.optString("currentRoomId", ""),
                    inDungeonMapMode = o.optBoolean("inDungeonMapMode", false),
                    diveCount = o.optInt("diveCount", 1).coerceAtLeast(1),
                    isCompleted = o.optBoolean("isCompleted", false),
                    pendingBattleId = o.optString("pendingBattleId", "")
                )
                fun readSet(key: String, dest: MutableSet<String>) {
                    val arr = o.optJSONArray(key) ?: return
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i, "")
                        if (v.isNotBlank()) dest.add(v)
                    }
                }
                readSet("visitedRooms", st.visitedRooms)
                readSet("clearedRooms", st.clearedRooms)
                readSet("unlockedDoors", st.unlockedDoors)
                readSet("disarmedTraps", st.disarmedTraps)
                readSet("discoveredSecrets", st.discoveredSecrets)
                readSet("flags", st.flags)

                o.optJSONObject("insertedStarKeys")?.let { skObj ->
                    for (doorId in skObj.keys()) {
                        val arr = skObj.optJSONArray(doorId) ?: continue
                        val list = (0 until arr.length()).map { arr.optInt(it, 0) }.filter { it > 0 }
                        if (list.isNotEmpty()) st.insertedStarKeys[doorId] = list
                    }
                }
                o.optJSONObject("counters")?.let { cObj ->
                    for (k in cObj.keys()) st.counters[k] = cObj.optInt(k, 0)
                }
                o.optJSONObject("pcStatuses")?.let { pObj ->
                    for (cid in pObj.keys()) {
                        pObj.optJSONObject(cid)?.let { st.pcStatuses[cid] = PcScenarioStatus.fromJson(it) }
                    }
                }
                o.optJSONArray("chatHistory")?.let { cArr ->
                    for (i in 0 until cArr.length()) {
                        cArr.optJSONObject(i)?.let { st.chatHistory.add(ScenarioChatEntry.fromJson(it)) }
                    }
                }
                st
            } catch (_: Exception) {
                ScenarioRuntimeState(fallbackScenarioId)
            }
        }
    }
}

// JSON拡張シナリオ定義（今後の地域サプリ・MODから追加可能）
data class CustomJsonScenarioNode(
    val nodeId: String,
    val gmText: String,
    val npcName: String = "",
    val npcTitle: String = "",
    val npcEmoji: String = "🗣",
    val npcSpeech: String = "",
    val choices: List<CustomJsonChoice> = emptyList()
)

data class CustomJsonChoice(
    val id: String,
    val label: String,
    val playerSpeech: String = "",
    val nextNodeId: String = "",
    val checkSkill: String = "",
    val checkMode: String = "REPRESENTATIVE",
    val checkDc: Int = 10,
    val failNodeId: String = "",
    val battleMonsterId: String = "",
    val battleCount: Int = 1,
    val rewardGoldPerPc: Int = 0,
    val rewardExpPerPc: Int = 0
)

data class CustomJsonScenarioDef(
    val id: String,
    val packId: String,
    val regionId: String,
    val title: String,
    val recommendedLv: String,
    val summary: String,
    val startNodeId: String,
    val nodes: Map<String, CustomJsonScenarioNode>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("pack_id", packId)
        put("region_id", regionId)
        put("title", title)
        put("recommended_lv", recommendedLv)
        put("summary", summary)
        put("start_node_id", startNodeId)
        val nArr = JSONArray()
        nodes.values.forEach { n ->
            nArr.put(JSONObject().apply {
                put("id", n.nodeId)
                put("gm_text", n.gmText)
                put("npc_name", n.npcName)
                put("npc_title", n.npcTitle)
                put("npc_emoji", n.npcEmoji)
                put("npc_speech", n.npcSpeech)
                put("choices", JSONArray().apply {
                    n.choices.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("label", c.label)
                            put("player_speech", c.playerSpeech)
                            put("next_node_id", c.nextNodeId)
                            put("check_skill", c.checkSkill)
                            put("check_mode", c.checkMode)
                            put("check_dc", c.checkDc)
                            put("fail_node_id", c.failNodeId)
                            put("battle_monster_id", c.battleMonsterId)
                            put("battle_count", c.battleCount)
                            put("reward_gold_per_pc", c.rewardGoldPerPc)
                            put("reward_exp_per_pc", c.rewardExpPerPc)
                        })
                    }
                })
            })
        }
        put("nodes", nArr)
    }

    companion object {
        fun fromJson(o: JSONObject, defaultPackId: String = "mod"): CustomJsonScenarioDef? {
            val id = o.optString("id", "").trim()
            val title = o.optString("title", "").trim()
            if (id.isEmpty() || title.isEmpty()) return null
            val nArr = o.optJSONArray("nodes") ?: JSONArray()
            val map = LinkedHashMap<String, CustomJsonScenarioNode>()
            for (i in 0 until nArr.length()) {
                val no = nArr.optJSONObject(i) ?: continue
                val nid = no.optString("id", "node_$i")
                val cArr = no.optJSONArray("choices") ?: JSONArray()
                val choices = (0 until cArr.length()).mapNotNull { ci ->
                    val co = cArr.optJSONObject(ci) ?: return@mapNotNull null
                    CustomJsonChoice(
                        id = co.optString("id", "${nid}_c$ci"),
                        label = co.optString("label", "次へ進む"),
                        playerSpeech = co.optString("player_speech", ""),
                        nextNodeId = co.optString("next_node_id", ""),
                        checkSkill = co.optString("check_skill", ""),
                        checkMode = co.optString("check_mode", "REPRESENTATIVE"),
                        checkDc = co.optInt("check_dc", 10),
                        failNodeId = co.optString("fail_node_id", ""),
                        battleMonsterId = co.optString("battle_monster_id", ""),
                        battleCount = co.optInt("battle_count", 1),
                        rewardGoldPerPc = co.optInt("reward_gold_per_pc", 0),
                        rewardExpPerPc = co.optInt("reward_exp_per_pc", 0)
                    )
                }
                map[nid] = CustomJsonScenarioNode(
                    nodeId = nid,
                    gmText = no.optString("gm_text", ""),
                    npcName = no.optString("npc_name", ""),
                    npcTitle = no.optString("npc_title", ""),
                    npcEmoji = no.optString("npc_emoji", "🗣"),
                    npcSpeech = no.optString("npc_speech", ""),
                    choices = choices
                )
            }
            val startId = o.optString("start_node_id", map.keys.firstOrNull() ?: "intro")
            return CustomJsonScenarioDef(
                id = id,
                packId = o.optString("pack_id", defaultPackId),
                regionId = o.optString("region_id", "bullight_granzale"),
                title = title,
                recommendedLv = o.optString("recommended_lv", "1〜5"),
                summary = o.optString("summary", ""),
                startNodeId = startId,
                nodes = map
            )
        }
    }
}

object ScenarioSaveRepository {
    private const val KV_PREFIX = "sw25_scenario_state_v1_"
    private const val KV_CUSTOM_SCENARIOS = "sw25_custom_scenarios_v1"

    const val SCENARIO_1_ID = "granzale_s1_shard_eater"
    const val SCENARIO_2_ID = "granzale_s2_chase_night_eye"
    const val VICE_CITY_SCENARIO_ID = "vice_city_openworld_campaign"
    const val KINGSFALL_S1_ID = "kingsfall_s1_love_song"
    const val KINGSFALL_S2_ID = "kingsfall_s2_subway_ruins"
    const val DEMONS_LINE_SCENARIO_ID = "demons_line_openworld_campaign"
    const val CYREKODE_S1_ID = "cyrekode_s1_gazatoriko"
    const val CYREKODE_S2_ID = "cyrekode_s2_fly_sky"
    const val CYREKODE_S3_ID = "cyrekode_s3_short_stories"
    const val YUSHIZ_S1_ID = "yushiz_s1_martel_crucible"
    const val YUSHIZ_S2_ID = "yushiz_s2_in_name_of_freedom"
    const val YUSHIZ_S3_ID = "yushiz_s3_academy_sources"
    const val GRIFFON_ROAD_SCENARIO_ID = "griffon_road_caravan_campaign"
    const val BM_ALFRAME_ARENA_ID = BattleMasteryArenaEngine.SCENARIO_ID
    const val BURLIGHT_MAKAJAHAT_DARKNESS_ID = MakajahatDarknessScenarioEngine.SCENARIO_ID

    data class RegionalScenarioEntry(
        val scenarioId: String,
        val regionId: String,
        val title: String,
        val recommendedLv: String,
        val summary: String
    )

    fun listScenariosForRegion(db: Sw25Database, regionId: String): List<RegionalScenarioEntry> {
        val out = mutableListOf<RegionalScenarioEntry>()
        when (regionId) {
            "dorden_kingsfall" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = KINGSFALL_S1_ID,
                        regionId = "dorden_kingsfall",
                        title = "ラブソングの行方（キングスフォール公式①）",
                        recommendedLv = "1〜2",
                        summary = "〈軌上の鉄獣〉ダン支部長＆クルーク家未亡人からの極秘依頼・15分刻み環城線捜査＆天誅祭前夜の救出劇"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = KINGSFALL_S2_ID,
                        regionId = "dorden_kingsfall",
                        title = "地下鉄遺跡にて……（キングスフォール公式②）",
                        recommendedLv = "3〜4",
                        summary = "〈智恵の鍵〉マデリンから挑むアウンガルテン地下20エリア地下鉄遺跡・保線管理者クヤ同行＆魔動小艇探索"
                    )
                )
            }
            "kolgana_kurzholm", "kolgana_tuulhidar", "kolgana_oksushilda" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = DEMONS_LINE_SCENARIO_ID,
                        regionId = regionId,
                        title = "デモンズライン ―追憶の守人―",
                        recommendedLv = "3〜12",
                        summary = "コルガナ北西部8都市＆8探索エリア・疲労度＆★成長清算・5人の守人フェロー＆遺品20種・オクスシルダ防衛戦"
                    )
                )
            }
            "kolgana_vice_city" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = VICE_CITY_SCENARIO_ID,
                        regionId = "kolgana_vice_city",
                        title = "悪徳の都ヴァイスシティ ―悪徳の贄―",
                        recommendedLv = "2〜7",
                        summary = "ビスクーネ河北岸の閉鎖都市探索・全36街区d66配置・4大実力者・魔神化・全3導入＆3エンディング"
                    )
                )
            }
            "ursila_cyrekode" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = CYREKODE_S1_ID,
                        regionId = "ursila_cyrekode",
                        title = "ガザトオリコに消える（サイレックオード公式①）",
                        recommendedLv = "1〜2",
                        summary = "ネルゴ師の依頼で消えた見習い魔術師バリスを追う大主坑捜査＆第136支道区全16エリア地下遺跡（②4連スイッチパズル完全収録）"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = CYREKODE_S2_ID,
                        regionId = "ursila_cyrekode",
                        title = "サイレックオードを飛ぶ（サイレックオード公式②）",
                        recommendedLv = "2〜3",
                        summary = "試作『魔動エンジン』を背負うムトゥルをゴンドラ時刻表1d6・滑空騎獣・空路送迎で追い詰める3日間12星チェイス"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = CYREKODE_S3_ID,
                        regionId = "ursila_cyrekode",
                        title = "サイレックオード・シナリオソース全4篇",
                        recommendedLv = "2〜7",
                        summary = "①『氷の乙女傷害事件』②『時告ぐる水晶と迷宮案内人(コディ同行)』③『逃げた実験体(3真相分岐)』④『白銀の来訪者(ロジャー同行)』"
                    )
                )
            }
            "bullight_yushiz" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = YUSHIZ_S1_ID,
                        regionId = "bullight_yushiz",
                        title = "知られざる天地使いの野望（魔導の学府ユーシズ公式①）",
                        recommendedLv = "3〜4",
                        summary = "相域学科ニコロ講師の依頼で挑む地下遺跡“マーテルの坩堝”全13エリア（大水槽ダイヤル計算パズル・落雷誘導ギミック・ククロア戦完全収録）"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = YUSHIZ_S2_ID,
                        regionId = "bullight_yushiz",
                        title = "自由の名の下に（魔導の学府ユーシズ公式②）",
                        recommendedLv = "4〜5",
                        summary = "背景3種・購買部試作品モニター3割引・ジャック同行・公式決闘“魔技戦”・第三棟地下ジン“フリーダム”グレイソン決戦＆“大無頼”バンジョウ復活"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = YUSHIZ_S3_ID,
                        regionId = "bullight_yushiz",
                        title = "『七色のマナ』授業判定・ランダム表＆シナリオソース全4篇",
                        recommendedLv = "1〜6",
                        summary = "公式授業全6科目・学園ランダム表全7表＆簡易シナリオ生成・①紫キノコ採集隊 ②暴走魔動機は花園へ(5×5誘導) ③赤いアマガエル ④夢見る甘い木の実(20R防衛)"
                    )
                )
            }
            in GriffonRoadCampaignEngine.AURELM_REGIONS -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = GRIFFON_ROAD_SCENARIO_ID,
                        regionId = regionId,
                        title = "グリフォンロード ―黄金のキャラバン―（OP＋全12話＋マルチED）",
                        recommendedLv = "1〜7",
                        summary = "オーレルム全18拠点・オープニング〜第12話＆真黒幕3設問マルチED・プラトーン全20種＆装備36種・黄金呪刻術＆紅金強化・バトルギミック25種"
                    )
                )
            }
            "bullight_makajahat" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = BURLIGHT_MAKAJAHAT_DARKNESS_ID,
                        regionId = "bullight_makajahat",
                        title = "マカジャハットの闇（ブルライト博物誌公式シティアドベンチャー）",
                        recommendedLv = "5",
                        summary = "〈夕焼けのダンサー〉＆軍情報部長ヤロスラフの極秘依頼・砂鷲団アナベル同行・全10拠点8日間捜査・国立劇場盗聴＆ゼアネモライダー洋上決戦"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = BM_ALFRAME_ARENA_ID,
                        regionId = regionId,
                        title = "アルフレイムの闘技場（バトルマスタリー公式フル興行モード）",
                        recommendedLv = "2〜15",
                        summary = "AL算出・栄光点＆悪評点・全7ランク・街角イベントD66・交流NPC4名・ボス/ザコオーダー・5種戦場レギュレーション・栄光アイテム全24種"
                    )
                )
            }
            "bullight_jiniasta" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = BM_ALFRAME_ARENA_ID,
                        regionId = regionId,
                        title = "アルフレイムの闘技場（バトルマスタリー公式フル興行モード）",
                        recommendedLv = "2〜15",
                        summary = "AL算出・栄光点＆悪評点・全7ランク・街角イベントD66・交流NPC4名・ボス/ザコオーダー・5種戦場レギュレーション・栄光アイテム全24種"
                    )
                )
            }
            "bullight_granzale" -> {
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = SCENARIO_1_ID,
                        regionId = "bullight_granzale",
                        title = "魔剣の迷宮〈欠片喰らい〉の冒険",
                        recommendedLv = "2〜3",
                        summary = "〈女神の微笑み亭〉ヤーラ＆冒険者ギルドのジャクリーンから始まる全18エリア迷宮探索"
                    )
                )
                out.add(
                    RegionalScenarioEntry(
                        scenarioId = SCENARIO_2_ID,
                        regionId = "bullight_granzale",
                        title = "夜の目を追え",
                        recommendedLv = "4",
                        summary = "盗賊ギルドのファティマ・情報屋トーマスと追う違法魔香草事件＆枯れた迷宮捜査"
                    )
                )
            }
        }
        for (c in loadCustomScenarios(db).filter { it.regionId == regionId }) {
            out.add(
                RegionalScenarioEntry(
                    scenarioId = c.id,
                    regionId = c.regionId,
                    title = c.title,
                    recommendedLv = c.recommendedLv,
                    summary = c.summary.ifBlank { "地域拡張パック追加シナリオ" }
                )
            )
        }
        return out
    }

    /**
     * オープンワールドで指定地域に到着した際、自動移行すべき未完了シナリオを返す（すべてクリア済なら null）
     */
    fun resolveArrivalScenarioForRegion(context: Context, db: Sw25Database, regionId: String): RegionalScenarioEntry? {
        val candidates = listScenariosForRegion(db, regionId)
        if (candidates.isEmpty()) return null
        // すでに進行中（未クリア）のシナリオがあれば最優先で再開
        val inProgress = candidates.firstOrNull { hasSavedProgress(context, it.scenarioId) && !loadState(context, it.scenarioId).isCompleted }
        if (inProgress != null) return inProgress
        // まだ開始していない新規シナリオがあれば順番に発生
        return candidates.firstOrNull { !hasSavedProgress(context, it.scenarioId) }
    }

    fun hasSavedProgress(context: Context, scenarioId: String): Boolean {
        val raw = Sw25Database.getInstance(context).getKv("$KV_PREFIX$scenarioId", "")
        return raw.isNotBlank()
    }

    fun loadState(context: Context, scenarioId: String): ScenarioRuntimeState {
        val raw = Sw25Database.getInstance(context).getKv("$KV_PREFIX$scenarioId", "")
        return ScenarioRuntimeState.fromJson(raw, scenarioId)
    }

    fun saveState(context: Context, state: ScenarioRuntimeState) {
        Sw25Database.getInstance(context).setKv("$KV_PREFIX${state.scenarioId}", state.toJson().toString())
    }

    fun resetState(context: Context, scenarioId: String) {
        Sw25Database.getInstance(context).setKv("$KV_PREFIX$scenarioId", "")
    }

    fun loadCustomScenarios(db: Sw25Database): List<CustomJsonScenarioDef> {
        val raw = db.getKv(KV_CUSTOM_SCENARIOS, "[]")
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let { CustomJsonScenarioDef.fromJson(it) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsertCustomScenariosFromPack(db: Sw25Database, packId: String, defs: List<CustomJsonScenarioDef>) {
        val existing = loadCustomScenarios(db).filterNot { it.packId == packId || defs.any { d -> d.id == it.id } }
        val merged = existing + defs
        val arr = JSONArray().apply { merged.forEach { put(it.toJson()) } }
        db.setKv(KV_CUSTOM_SCENARIOS, arr.toString())
    }

    fun deleteCustomScenariosForPack(db: Sw25Database, packId: String) {
        val filtered = loadCustomScenarios(db).filterNot { it.packId == packId }
        val arr = JSONArray().apply { filtered.forEach { put(it.toJson()) } }
        db.setKv(KV_CUSTOM_SCENARIOS, arr.toString())
    }
}
