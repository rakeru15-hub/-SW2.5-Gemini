package com.example.sw25floating.scenario

import android.content.Context
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import org.json.JSONArray
import org.json.JSONObject

/**
 * 『グリフォンロード ―黄金のキャラバン―』オーレルム地方オープンキャラバン・キャンペーンエンジン
 * - 検証済み第1話〜第7話フルプレイアブル進行 ＋ 第8話以降JSON拡張フック
 * - 「チャレンジ判定」＆「疲労点（1点ごとに最大HP/最大MP-1、3時間睡眠ごとに冒険者Lv点回復・1日最大6時間、ヴィゴラスハーブ/タブレット回復）」
 * - 「プラトーン（最大6名：前衛最大3・後衛最大3・後衛<=前衛、毒/病気/精神無効、確定ダメージ＆回復支援、戦後10分全快、蘇生＝話数×200G）」＆プラトーン専用装備6種
 * - 「黄金呪刻術（ユシフの鍛冶屋：1武器1呪刻・Bランク必筋20以下・喝采2以上で20%割引・【瞬撃の呪刻】【萌芽の呪刻】【強者喰いの呪刻】＋JSON拡張対応）」
 */
object GriffonRoadCampaignEngine {

    const val SCENARIO_ID = "griffon_road_caravan_campaign"
    const val KV_PLATOON_STATE = "sw25_griffon_platoon_v1"
    const val KV_CUSTOM_GOLD_ENCHANTS = "sw25_griffon_gold_enchants_v1"

    val AURELM_REGIONS = setOf(
        "aurelm_zelgafort",
        "aurelm_dadoami",
        "aurelm_caravan_camp",
        "aurelm_ailia_aliia",
        "aurelm_ruduk",
        "aurelm_martias"
    )

    val AURELM_CARAVAN_MAP_SPEC = DungeonFloorSpec(
        floorId = "aurelm_caravan_trail",
        title = "オーレルム地方・“黄金のキャラバン”巡回ルートマップ（全14拠点）",
        rooms = listOf(
            DungeonRoomNode("GR_MAKAP", "起点", "マカプ（西境出発地）", 80, 520, "🏜", environment = "自然"),
            DungeonRoomNode("GR_ZELGA", "Ep1", "ゼルガフォート（地下水路・列車終点）", 200, 520, "🏰"),
            DungeonRoomNode("GR_BALSAGO", "Ep2", "バルサゴ（ユシフ黄金呪刻・市）", 300, 620, "🔨"),
            DungeonRoomNode("GR_ABASHIRA", "村", "アバシーラの村", 390, 460, "🌾", environment = "自然"),
            DungeonRoomNode("GR_DADOAMI", "Ep3", "ダドワミ（時計塔5区画）", 470, 520, "🕰"),
            DungeonRoomNode("GR_CAMP", "本隊", "黄金のキャラバン野営地", 560, 620, "🦅", environment = "自然"),
            DungeonRoomNode("GR_HUMA", "Ep4A", "無法都市ヒューマ", 540, 340, "🎲"),
            DungeonRoomNode("GR_NUI", "Ep4B", "ヌイ関連遺跡", 640, 340, "🏛", isDarkZone = true),
            DungeonRoomNode("GR_AILIA", "Ep5", "双子河港アイリア＆アリイア", 690, 520, "⛵", environment = "自然"),
            DungeonRoomNode("GR_NEJD", "中継", "プレジピオ＆ネジュドナジュ", 760, 650, "🐎"),
            DungeonRoomNode("GR_SUNSHINE", "Ep6", "サンシャイン駅（廃坑道魔動炉）", 820, 400, "🚂"),
            DungeonRoomNode("GR_RUDUK", "Ep7", "ルードゥーク（グリフォン営巣地）", 850, 580, "🪺", environment = "自然"),
            DungeonRoomNode("GR_MARTIAS", "王都", "“太陽王国”マーティアス", 930, 470, "☀️")
        ),
        edges = listOf(
            DungeonDoorEdge("g1", "GR_MAKAP", "GR_ZELGA", "7日砂漠路"),
            DungeonDoorEdge("g2", "GR_ZELGA", "GR_BALSAGO", "近郊街道"),
            DungeonDoorEdge("g3", "GR_BALSAGO", "GR_ABASHIRA", "3日平原路"),
            DungeonDoorEdge("g4", "GR_ABASHIRA", "GR_DADOAMI", "時計塔街道"),
            DungeonDoorEdge("g5", "GR_DADOAMI", "GR_CAMP", "キャラバン合流"),
            DungeonDoorEdge("g6", "GR_CAMP", "GR_HUMA", "2日護衛路"),
            DungeonDoorEdge("g7", "GR_CAMP", "GR_NUI", "遺跡調査路"),
            DungeonDoorEdge("g8", "GR_CAMP", "GR_AILIA", "東平原路"),
            DungeonDoorEdge("g9", "GR_AILIA", "GR_NEJD", "渡船50G・馬車20G"),
            DungeonDoorEdge("g10", "GR_NEJD", "GR_RUDUK", "山麓道"),
            DungeonDoorEdge("g11", "GR_AILIA", "GR_SUNSHINE", "北東線路"),
            DungeonDoorEdge("g12", "GR_SUNSHINE", "GR_RUDUK", "山麓連絡路"),
            DungeonDoorEdge("g13", "GR_SUNSHINE", "GR_MARTIAS", "太陽鉄道本線"),
            DungeonDoorEdge("g14", "GR_RUDUK", "GR_MARTIAS", "王都街道")
        )
    )

    // =========================================================================
    // 1. プラトーン編成＆専用装備モデル（公式ルール準拠）
    // =========================================================================
    data class PlatoonMemberSpec(
        val id: String,
        val name: String,
        val roleType: String,     // "神徒" | "術徒" | "従騎" | "前衛"
        val defaultLine: String,  // "front" | "back"
        val baseAtk: Int,
        val baseDef: Int,
        val baseHeal: Int,
        val baseMp: Int,
        val joinEpisode: Int,
        val summary: String,
        var unlocked: Boolean = false,
        var activeLine: String = "none", // "front" | "back" | "none"
        var equippedGearId: String = "",
        var isDown: Boolean = false
    ) {
        fun effectiveAtk(): Int {
            var a = baseAtk
            if (equippedGearId == "gr_plt_acolyte_staff") a = (a - 1).coerceAtLeast(0)
            if (equippedGearId == "gr_plt_mage_ring") a += 1
            if (equippedGearId == "gr_plt_squire_claw") a += 1
            return a
        }

        fun effectiveDef(): Int = baseDef + (if (equippedGearId == "gr_plt_squire_chain") 1 else 0)
        fun effectiveHeal(): Int = baseHeal + (if (equippedGearId == "gr_plt_acolyte_staff" && baseHeal > 0) 1 else 0)
        fun effectiveMp(): Int = baseMp + (if (equippedGearId == "gr_plt_acolyte_ring") 3 else 0)
        fun hasMonsterLoreHat(): Boolean = equippedGearId == "gr_plt_mage_hat"

        fun gearDisplayName(): String = when (equippedGearId) {
            "gr_plt_acolyte_ring" -> "〈神徒の指輪〉(MP+3)"
            "gr_plt_acolyte_staff" -> "〈神徒の錫杖〉(攻-1/回復+1)"
            "gr_plt_mage_ring" -> "〈術徒の指輪〉(魔法D+1)"
            "gr_plt_mage_hat" -> "〈術徒の帽子〉(魔物知識2d+6)"
            "gr_plt_squire_chain" -> "〈従騎の鎖帷子〉(防護+1)"
            "gr_plt_squire_claw" -> "〈従騎の鋼爪〉(攻撃+1)"
            else -> "装備なし"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("unlocked", unlocked)
            put("activeLine", activeLine)
            put("equippedGearId", equippedGearId)
            put("isDown", isDown)
        }
    }

    private fun defaultPlatoonRoster(griffonName: String): List<PlatoonMemberSpec> = listOf(
        PlatoonMemberSpec("plt_ulrisa", "ウルリサ", "神徒", "front", 4, 4, 4, 12, 2, "テケルロコ神官戦士の双子妹（前衛・HP回復支援）"),
        PlatoonMemberSpec("plt_sauril", "サウリル", "術徒", "back", 5, 2, 0, 15, 2, "真語魔術師の双子姉（後衛・確定魔法ダメージ支援）"),
        PlatoonMemberSpec("plt_griffon_cub", "仔グリフォン「$griffonName」", "従騎", "front", 5, 3, 0, 8, 2, "「翼の友」で絆を結んだ黄金の仔グリフォン（前衛・確定爪撃）"),
        PlatoonMemberSpec("plt_shivanika", "シヴァニカ", "従騎", "front", 6, 5, 0, 10, 4, "オーマ家の戦闘ルーンフォークメイド（第4話ヒューマ護衛で加入）"),
        PlatoonMemberSpec("plt_kadea", "カデア・オーマ", "前衛", "front", 6, 4, 0, 10, 4, "遺跡探求に燃えるオーマ家の青年（第4話ヌイ遺跡で加入）"),
        PlatoonMemberSpec("plt_yazan", "ヤザン", "前衛", "front", 7, 5, 0, 12, 5, "双子河港のエルフ熟練戦士（第5話で加入）"),
        PlatoonMemberSpec("plt_haris", "ハリス・レイハーン", "神徒", "front", 6, 6, 4, 14, 6, "サンシャイン駅のメリア神殿騎士（第6話で共闘加入）"),
        PlatoonMemberSpec("plt_fadiya", "ファディヤ", "術徒", "back", 6, 2, 0, 16, 6, "黄金呪刻を学ぶエルフ少女（第6話で加入）"),
        PlatoonMemberSpec("plt_arnab", "アルナブ", "術徒", "back", 7, 2, 0, 18, 7, "11歳のタビット天才少年魔術師（第7話で加入）")
    )

    fun loadPlatoonRoster(context: Context, state: ScenarioRuntimeState? = null): List<PlatoonMemberSpec> =
        loadPlatoonRosterFromDb(Sw25Database.getInstance(context))

    fun loadPlatoonRosterFromDb(db: Sw25Database): List<PlatoonMemberSpec> {
        val gName = db.getKv("sw25_griffon_wing_friend_name", "オーロ")
        val base = defaultPlatoonRoster(gName)
        val raw = db.getKv(KV_PLATOON_STATE, "{}")
        try {
            val mapObj = JSONObject(raw)
            for (m in base) {
                val saved = mapObj.optJSONObject(m.id) ?: continue
                m.unlocked = saved.optBoolean("unlocked", m.unlocked)
                m.activeLine = saved.optString("activeLine", m.activeLine)
                m.equippedGearId = saved.optString("equippedGearId", "")
                m.isDown = saved.optBoolean("isDown", false)
            }
        } catch (_: Exception) {
        }
        return base
    }

    fun savePlatoonRoster(context: Context, roster: List<PlatoonMemberSpec>) {
        val obj = JSONObject()
        roster.forEach { obj.put(it.id, it.toJson()) }
        Sw25Database.getInstance(context).setKv(KV_PLATOON_STATE, obj.toString())
    }

    fun unlockPlatoonMembers(context: Context, ids: List<String>) {
        val roster = loadPlatoonRoster(context)
        var frontCnt = roster.count { it.activeLine == "front" }
        var backCnt = roster.count { it.activeLine == "back" }
        for (m in roster) {
            if (m.id in ids && !m.unlocked) {
                m.unlocked = true
                if (m.defaultLine == "front" && frontCnt < 3 && (frontCnt + backCnt) < 6) {
                    m.activeLine = "front"
                    frontCnt++
                } else if (m.defaultLine == "back" && backCnt < 3 && backCnt < frontCnt && (frontCnt + backCnt) < 6) {
                    m.activeLine = "back"
                    backCnt++
                }
            }
        }
        savePlatoonRoster(context, roster)
    }

    /**
     * 戦闘中のプラトーン支援値（1ラウンドごとの確定物理/魔法ダメージ合計 ＆ 味方HP回復量合計）を算出
     */
    fun computeActivePlatoonCombatAssist(context: Context): Triple<Int, Int, String> =
        computeActivePlatoonCombatAssistFromDb(Sw25Database.getInstance(context))

    fun computeActivePlatoonCombatAssistFromDb(db: Sw25Database): Triple<Int, Int, String> {
        val active = loadPlatoonRosterFromDb(db).filter { it.unlocked && !it.isDown && it.activeLine in setOf("front", "back") }
        if (active.isEmpty()) return Triple(0, 0, "")
        val totalDmg = active.sumOf { it.effectiveAtk() }
        val totalHeal = active.sumOf { it.effectiveHeal() }
        val names = active.joinToString("・") { "${it.name}[${if (it.activeLine == "front") "前" else "後"}]" }
        return Triple(totalDmg, totalHeal, names)
    }

    // =========================================================================
    // 2. 疲労点（Fatigue Points）管理（1点＝最大HP/MP-1、3h睡眠で冒険者Lv点回復）
    // =========================================================================
    fun getFatiguePoints(state: ScenarioRuntimeState, charId: String): Int =
        state.count("gr_fatigue_$charId", 0).coerceAtLeast(0)

    fun setFatiguePoints(state: ScenarioRuntimeState, charId: String, value: Int) {
        state.setCount("gr_fatigue_$charId", value.coerceAtLeast(0))
    }

    fun addPartyFatigue(context: Context, state: ScenarioRuntimeState, delta: Int) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        for (pc in party) {
            val next = (getFatiguePoints(state, pc.id) + delta).coerceAtLeast(0)
            setFatiguePoints(state, pc.id, next)
            val cur = state.pcStatuses[pc.id] ?: PcScenarioStatus.fromSheet(pc)
            val effMaxHp = (pc.maxHp() - next).coerceAtLeast(1)
            val effMaxMp = (pc.maxMp() - next).coerceAtLeast(0)
            state.pcStatuses[pc.id] = cur.copy(
                maxHp = effMaxHp,
                maxMp = effMaxMp,
                currentHp = cur.currentHp.coerceAtMost(effMaxHp),
                currentMp = cur.currentMp.coerceAtMost(effMaxMp)
            )
        }
    }

    fun recoverPartyFatigueBySleep(context: Context, state: ScenarioRuntimeState, sleepBlocks3h: Int): String {
        val blocks = sleepBlocks3h.coerceIn(1, 2) // 1日最大6時間（3h×2枠）
        val party = ScenarioPartyHelper.loadActiveParty(context)
        RaxiaWorldRepository.advanceWorldHours(context, blocks * 3)
        val details = mutableListOf<String>()
        for (pc in party) {
            val heal = pc.adventurerLevel().coerceAtLeast(1) * blocks
            val prev = getFatiguePoints(state, pc.id)
            val next = (prev - heal).coerceAtLeast(0)
            setFatiguePoints(state, pc.id, next)
            val effMaxHp = (pc.maxHp() - next).coerceAtLeast(1)
            val effMaxMp = (pc.maxMp() - next).coerceAtLeast(0)
            state.pcStatuses[pc.id] = PcScenarioStatus(
                charId = pc.id,
                currentHp = effMaxHp,
                maxHp = effMaxHp,
                currentMp = effMaxMp,
                maxMp = effMaxMp
            )
            details.add("${pc.characterName}:疲労$prev→$next")
        }
        // プラトーンも戦闘外10分以上で全快
        val roster = loadPlatoonRoster(context)
        roster.forEach { it.isDown = false }
        savePlatoonRoster(context, roster)
        return "⛺ ${blocks * 3}時間の睡眠休息をとり、各PCの疲労点が「冒険者Lv×$blocks」点回復しました！（${details.joinToString(" / ")}）"
    }

    // =========================================================================
    // 3. 黄金呪刻術（ユシフの鍛冶屋 ＆ JSON拡張対応）
    // =========================================================================
    data class GoldEnchantSpec(
        val id: String,
        val name: String,
        val baseCostGold: Int,
        val combatTag: String,
        val summary: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("base_cost_gold", baseCostGold)
            put("combat_tag", combatTag)
            put("summary", summary)
        }

        companion object {
            fun fromJson(o: JSONObject): GoldEnchantSpec = GoldEnchantSpec(
                id = o.optString("id", "gold_enc_${o.optString("name").hashCode()}"),
                name = o.optString("name", "黄金呪刻"),
                baseCostGold = o.optInt("base_cost_gold", 2000),
                combatTag = o.optString("combat_tag", "[黄金呪刻]"),
                summary = o.optString("summary", "")
            )
        }
    }

    fun loadGoldEnchantSpecs(db: Sw25Database): List<GoldEnchantSpec> {
        val defaults = listOf(
            GoldEnchantSpec(
                "ge_flash_strike",
                "【瞬撃の呪刻】",
                2000,
                "[黄金呪刻:瞬撃の呪刻]",
                "グリフォンロード黄金呪刻術（1武器1呪刻まで）。素早い初撃を補助する黄金の呪刻（詳細数値はJSONデータパックで上書き可能）。"
            ),
            GoldEnchantSpec(
                "ge_sprout",
                "【萌芽の呪刻】",
                2000,
                "[黄金呪刻:萌芽の呪刻]",
                "グリフォンロード黄金呪刻術（1武器1呪刻まで）。成長と活力を宿す黄金の呪刻（詳細数値はJSONデータパックで上書き可能）。"
            ),
            GoldEnchantSpec(
                "ge_giant_slayer",
                "【強者喰いの呪刻】",
                3000,
                "[黄金呪刻:強者喰いの呪刻]",
                "グリフォンロード黄金呪刻術（1武器1呪刻まで）。格上の強敵に挑む力を宿す黄金の呪刻（詳細数値はJSONデータパックで上書き可能）。"
            )
        )
        val byId = LinkedHashMap<String, GoldEnchantSpec>()
        defaults.forEach { byId[it.id] = it }
        try {
            val arr = JSONArray(db.getKv(KV_CUSTOM_GOLD_ENCHANTS, "[]"))
            for (i in 0 until arr.length()) {
                val spec = arr.optJSONObject(i)?.let(GoldEnchantSpec::fromJson) ?: continue
                byId[spec.id] = spec
            }
        } catch (_: Exception) {
        }
        return byId.values.toList()
    }

    fun upsertCustomGoldEnchants(db: Sw25Database, specs: List<GoldEnchantSpec>) {
        val current = loadGoldEnchantSpecs(db).associateBy { it.id }.toMutableMap()
        specs.forEach { current[it.id] = it }
        db.setKv(KV_CUSTOM_GOLD_ENCHANTS, JSONArray().apply { current.values.forEach { put(it.toJson()) } }.toString())
    }

    fun showGoldEnchantmentForgeDialog(
        ctx: Context,
        onApplied: (() -> Unit)? = null
    ) {
        val db = Sw25Database.getInstance(ctx)
        val st = ScenarioSaveRepository.loadState(ctx, SCENARIO_ID)
        val applause = st.count("gr_applause", 0)
        val hasSayariBook = ScenarioPartyHelper.countItem(ScenarioPartyHelper.loadActiveParty(ctx), "gr_itm_sayari_notebook", "サヤリの手帳") > 0
        val discountRate = if (applause >= 2) 0.8 else 1.0
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        if (party.isEmpty()) return

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "✨",
            title = "ユシフの黄金呪刻鍛冶屋（喝采:$applause ${if (applause >= 2) "→ 20%OFF適用！" else ""}）",
            subtitle = "1つの武器に最大1つまで「黄金呪刻術」を刻めます（ユシフ条件：Bランク＆必筋20以下${if (hasSayariBook) " ／〈サヤリの手帳〉所持によりAランク・必筋上限解放！" else ""}）。",
            items = party.map { "${it.characterName}（所持金: ${it.money}G ／ 武器${it.weapons.size}種）" }.toTypedArray()
        ) { pIdx ->
            val pc = party[pIdx]
            val eligibleWeapons = pc.weapons.withIndex().filter { (_, w) ->
                w.name.isNotBlank() && w.name != "パンチ" && !w.note.contains("黄金呪刻:")
            }
            if (eligibleWeapons.isEmpty()) {
                Toast.makeText(ctx, "黄金呪刻を付与できる未呪刻の武器がありません（1武器につき最大1つまで）", Toast.LENGTH_LONG).show()
                return@show
            }
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🗡",
                title = "${pc.characterName} の対象武器を選択",
                subtitle = "ユシフ基準：Bランク＆必要筋力20以下（〈サヤリの手帳〉入手後は上位武器も可）",
                items = eligibleWeapons.map { (_, w) ->
                    val rnk = RaxiaWorldRepository.resolveWeaponRank(db, w.name)
                    "[$rnk] ${w.name}（必筋${w.reqStr} / k${w.k}@${w.critical}）"
                }.toTypedArray()
            ) { wPick ->
                val (origIdx, targetW) = eligibleWeapons[wPick]
                val rnk = RaxiaWorldRepository.resolveWeaponRank(db, targetW.name)
                if (!hasSayariBook && (rnk != "B" || targetW.reqStr > 20)) {
                    Toast.makeText(ctx, "ユシフの工房ではBランクかつ必要筋力20以下の武器のみ施術可能です（第5話〈サヤリの手帳〉入手で解放）", Toast.LENGTH_LONG).show()
                    return@show
                }
                val specs = loadGoldEnchantSpecs(db)
                StyledChoiceDialog.show(
                    ctx = ctx,
                    icon = "✨",
                    title = "刻む黄金呪刻を選択（${targetW.name}）",
                    subtitle = if (applause >= 2) "バルサゴの喝采ボーナスにより費用20%割引中！" else "基本費用で施術します。",
                    items = specs.map { sp ->
                        val cost = (sp.baseCostGold * discountRate).toInt()
                        "${sp.name}（費用: ${cost}G）— ${sp.summary}"
                    }.toTypedArray()
                ) { sIdx ->
                    val chosen = specs[sIdx]
                    val finalCost = (chosen.baseCostGold * discountRate).toInt()
                    if (pc.money < finalCost) {
                        Toast.makeText(ctx, "所持金が不足しています（必要:${finalCost}G / 所持:${pc.money}G）", Toast.LENGTH_LONG).show()
                        return@show
                    }
                    val newWeapons = pc.weapons.toMutableList()
                    newWeapons[origIdx] = targetW.copy(
                        note = listOf(targetW.note.trim(), chosen.combatTag).filter { it.isNotBlank() }.joinToString(" ")
                    )
                    val updated = pc.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -finalCost,
                        reason = "黄金呪刻術${chosen.name}付与（${targetW.name}）"
                    ).copy(weapons = newWeapons)
                    CharacterRepository.upsert(ctx, updated)
                    Toast.makeText(ctx, "✨ 「${targetW.name}」に ${chosen.name} を刻みました！", Toast.LENGTH_LONG).show()
                    onApplied?.invoke()
                }
            }
        }
    }

    /**
     * プラトーン編成・専用装備（6種）・蘇生ダイアログ
     */
    fun showPlatoonManagerDialog(
        ctx: Context,
        currentEpisode: Int,
        onUpdated: (() -> Unit)? = null
    ) {
        val roster = loadPlatoonRoster(ctx)
        val unlocked = roster.filter { it.unlocked }
        if (unlocked.isEmpty()) {
            Toast.makeText(ctx, "プラトーンは第2話『バルサゴの市にて』（ウルリサ・サウリル・仔グリフォン加入）から編成可能になります！", Toast.LENGTH_LONG).show()
            return
        }
        val frontCnt = unlocked.count { it.activeLine == "front" && !it.isDown }
        val backCnt = unlocked.count { it.activeLine == "back" && !it.isDown }
        val (dmg, heal, _) = computeActivePlatoonCombatAssist(ctx)

        val labels = unlocked.map { m ->
            val posBadge = when {
                m.isDown -> "💀戦闘不能(蘇生:${currentEpisode * 200}G)"
                m.activeLine == "front" -> "🛡【前衛】"
                m.activeLine == "back" -> "🏹【後衛】"
                else -> "⛺待機"
            }
            "$posBadge ${m.name}［${m.roleType}］ 確定攻:${m.effectiveAtk()} / 防:${m.effectiveDef()} / 回復:${m.effectiveHeal()} ｜ ${m.gearDisplayName()}"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🦅",
            title = "プラトーン編成（前衛:$frontCnt/3・後衛:$backCnt/3 ｜ 毎R確定D+$dmg・回復+$heal）",
            subtitle = "公式ルール：最大6名（前衛3・後衛3・後衛数は前衛数以下）。毒・病気・精神効果無効、戦闘後10分でHP/MP全快。",
            items = labels
        ) { idx ->
            val member = unlocked[idx]
            val party = ScenarioPartyHelper.loadActiveParty(ctx)
            val subOpts = mutableListOf<Pair<String, () -> Unit>>()

            if (member.isDown) {
                val revCost = currentEpisode.coerceAtLeast(1) * 200
                subOpts.add("✨ 蘇生・戦線復帰させる（費用: 現在第${currentEpisode}話 × 200G ＝ ${revCost}G）" to {
                    if (ScenarioPartyHelper.payPartyGold(ctx, revCost, "プラトーン「${member.name}」蘇生費")) {
                        member.isDown = false
                        savePlatoonRoster(ctx, roster)
                        Toast.makeText(ctx, "${member.name} が戦線に復帰しました！", Toast.LENGTH_SHORT).show()
                        onUpdated?.invoke()
                    } else {
                        Toast.makeText(ctx, "パーティ所持金が不足しています（必要:${revCost}G）", Toast.LENGTH_LONG).show()
                    }
                })
            } else {
                subOpts.add("🛡 【前衛】に配置する（最大3名）" to {
                    val otherFront = unlocked.count { it.id != member.id && it.activeLine == "front" }
                    val totalOther = unlocked.count { it.id != member.id && it.activeLine != "none" }
                    if (otherFront >= 3 || totalOther >= 6) {
                        Toast.makeText(ctx, "前衛枠（最大3名）または総枠（6名）が上限です", Toast.LENGTH_SHORT).show()
                    } else {
                        member.activeLine = "front"
                        savePlatoonRoster(ctx, roster)
                        onUpdated?.invoke()
                    }
                })
                subOpts.add("🏹 【後衛】に配置する（最大3名・前衛人数以下のみ可）" to {
                    val curFront = unlocked.count { it.id != member.id && it.activeLine == "front" }
                    val otherBack = unlocked.count { it.id != member.id && it.activeLine == "back" }
                    if (otherBack + 1 > curFront || otherBack >= 3) {
                        Toast.makeText(ctx, "公式ルールにより、後衛の人数は前衛の人数（現在${curFront}名）を超えられません", Toast.LENGTH_LONG).show()
                    } else {
                        member.activeLine = "back"
                        savePlatoonRoster(ctx, roster)
                        onUpdated?.invoke()
                    }
                })
                subOpts.add("⛺ 控え（待機）に下げる" to {
                    val nextFront = unlocked.count { it.id != member.id && it.activeLine == "front" }
                    val curBack = unlocked.count { it.id != member.id && it.activeLine == "back" }
                    if (member.activeLine == "front" && curBack > nextFront) {
                        Toast.makeText(ctx, "前衛を減らすと後衛人数が前衛を超えてしまいます。先に後衛を下げてください。", Toast.LENGTH_LONG).show()
                    } else {
                        member.activeLine = "none"
                        savePlatoonRoster(ctx, roster)
                        onUpdated?.invoke()
                    }
                })
            }

            // プラトーン専用装備の装着（所持品から照合）
            val compatibleGears = listOf(
                Triple("gr_plt_acolyte_ring", "神徒の指輪", "神徒"),
                Triple("gr_plt_acolyte_staff", "神徒の錫杖", "神徒"),
                Triple("gr_plt_mage_ring", "術徒の指輪", "術徒"),
                Triple("gr_plt_mage_hat", "術徒の帽子", "術徒"),
                Triple("gr_plt_squire_chain", "従騎の鎖帷子", "従騎"),
                Triple("gr_plt_squire_claw", "従騎の鋼爪", "従騎")
            ).filter { (gid, gname, roleReq) ->
                member.roleType == roleReq && ScenarioPartyHelper.countItem(party, gid, gname) > 0
            }
            for ((gid, gname, _) in compatibleGears) {
                subOpts.add("💍 専用装備〈$gname〉を装備させる" to {
                    member.equippedGearId = gid
                    savePlatoonRoster(ctx, roster)
                    Toast.makeText(ctx, "${member.name} に〈$gname〉を装備しました！", Toast.LENGTH_SHORT).show()
                    onUpdated?.invoke()
                })
            }

            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🦅",
                title = "${member.name}［${member.roleType}］設定",
                subtitle = member.summary,
                items = subOpts.map { it.first }.toTypedArray()
            ) { sIdx ->
                subOpts.getOrNull(sIdx)?.second?.invoke()
            }
        }
    }

    // =========================================================================
    // 4. キャンペーン本編（第1話〜第7話）進行エンジン
    // =========================================================================
    fun currentEpisode(state: ScenarioRuntimeState): Int =
        state.count("gr_episode", 1).coerceIn(1, 8)

    fun ensureInitialized(context: Context, state: ScenarioRuntimeState) {
        val party = ScenarioPartyHelper.loadActiveParty(context)
        state.syncPartySheets(party)
        state.inDungeonMapMode = true
        if (state.chatHistory.isNotEmpty()) return

        state.setCount("gr_episode", 1)
        state.currentRoomId = "GR_ZELGA"
        state.visitedRooms.addAll(listOf("GR_MAKAP", "GR_ZELGA"))
        state.appendGm(
            "【グリフォンロード ―黄金のキャラバン―】\nアルフレイム大陸南部中央、東西500kmに広がるオーレルム大平原。吸血鬼ニオの陰謀により妹マウアーが攫われ、君たちはマカプから7日の砂漠路を越えて魔動列車終点の砦町ゼルガフォートへと辿り着いた！"
        )
        state.appendNpc(
            "ワリム",
            "ゼルガフォートの老協力者",
            "🏜",
            "#F59E0B",
            "「よく無事で着いたな！だがニオの手先が砦の警備網を動かしておる。地下水路を通って市場町バルサゴへ抜けるぞ。水路の奥には古い鍛冶道具も眠っているはずだ！」"
        )
    }

    fun buildStatusSummaryBanner(context: Context, state: ScenarioRuntimeState): String {
        val ep = currentEpisode(state)
        val party = ScenarioPartyHelper.loadActiveParty(context)
        val maxFat = party.maxOfOrNull { getFatiguePoints(state, it.id) } ?: 0
        val (pDmg, pHeal, _) = computeActivePlatoonCombatAssist(context)
        val epTitle = when (ep) {
            1 -> "第1話『陰謀の幕開け』(Lv2)"
            2 -> "第2話『バルサゴの市にて』(Lv2〜3)"
            3 -> "第3話『黄金のキャラバンへ』(Lv3)"
            4 -> "第4話『キャラバンの仕事』(Lv3〜4)"
            5 -> "第5話『過去からの呼び声』(Lv4〜5)"
            6 -> "第6話『腐った太陽』(Lv5〜)"
            7 -> "第7話『密猟者たちの狂想曲』(Lv5〜6)"
            else -> "第1部完（オーレルム自由巡回・JSON拡張対応）"
        }
        return "🦅 $epTitle ｜ 最大疲労点:$maxFat ｜ 喝采:${state.count("gr_applause", 0)} ｜ プラトーン支援:攻+$pDmg/癒+$pHeal"
    }

    fun buildChoices(context: Context, state: ScenarioRuntimeState): List<ScenarioChoiceOption> {
        val ep = currentEpisode(state)
        val out = mutableListOf<ScenarioChoiceOption>()

        when (ep) {
            1 -> {
                if (!state.flag("gr_ep1_sewer_checked")) {
                    out.add(ScenarioChoiceOption("gr_ep1_challenge", "🎲", "【第1話チャレンジ】ゼルガフォート地下水路の突破（探索/運動 目標値10・失敗時疲労+1）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep1_battle", "⚔️", "【第1話クライマックス】地下水路出口を塞ぐ追手部隊を撃破して脱出する！", accentStyle = "combat"))
                }
            }
            2 -> {
                if (!state.flag("gr_ep2_applause_done")) {
                    out.add(ScenarioChoiceOption("gr_ep2_applause", "🎭", "【第2話チャレンジ】バルサゴの市で芸を披露して「喝采」を集める（ベルファナ協力・目標値11）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep2_battle", "⚔️", "【第2話クライマックス】市場で暴れる魔獣を捕獲し、双子ウルリサ＆サウリルと仔グリフォンを救う！", accentStyle = "combat"))
                }
            }
            3 -> {
                if (!state.flag("gr_ep3_abashira_done")) {
                    out.add(ScenarioChoiceOption("gr_ep3_abashira", "🌾", "【第3話前半】3日かけてアバシーラの村を救援しダドワミへ向かう（危険感知 目標値11）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep3_battle", "⚔️", "【第3話クライマックス】時計塔の街ダドワミ5区画の魔域で魔神アザービーストを討伐！", accentStyle = "combat"))
                }
            }
            4 -> {
                if (!state.flag("gr_ep4_named_wing")) {
                    out.add(ScenarioChoiceOption("gr_ep4_name_wing", "🦅", "【翼の友の儀】メゼー長老たちに認められ、黄金の仔グリフォンに名前を授ける", accentStyle = "primary"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep4_huma", "🛡", "【第4話分岐A】無法都市ヒューマへの隊商馬車護衛任務（クリアで戦闘メイド「シヴァニカ」加入！）", accentStyle = "combat"))
                    out.add(ScenarioChoiceOption("gr_ep4_nui", "🏛", "【第4話分岐B】ヌイ関連遺跡の黄金遺物調査任務（クリアで青年「カデア」加入！）", accentStyle = "combat"))
                }
            }
            5 -> {
                if (!state.flag("gr_ep5_river_done")) {
                    out.add(ScenarioChoiceOption("gr_ep5_river", "⛵", "【第5話前半】双子河港アイリア＆アリイア（渡船50G）：大河水中戦・氷の大蟹を迎撃！", accentStyle = "combat"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep5_hound", "🌙", "【第5話後半】河港の夜襲！ヴァンパイアハウンド群を撃退しヤザンと〈サヤリの手帳〉を得る", accentStyle = "combat"))
                }
            }
            6 -> {
                if (!state.flag("gr_ep6_reactor_prep")) {
                    out.add(ScenarioChoiceOption("gr_ep6_prep", "⚙️", "【第6話バトルギミック】サンシャイン廃坑道の暴走魔動炉（耐久90点）の冷却回路を解析（目標値13）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep6_battle", "🔥", "【第6話クライマックス】廃坑道魔動炉前：首謀者ラウダ・シラージュ部隊を討伐！（ファディヤ＆ハリス加入）", accentStyle = "combat"))
                }
            }
            7 -> {
                if (!state.flag("gr_ep7_poacher_caught")) {
                    out.add(ScenarioChoiceOption("gr_ep7_poacher", "🪺", "【第7話前半】ルードゥーク営巣地を巡回し密猟者ジェイクを捕縛する（目標値13・アルナブ合流）", accentStyle = "check"))
                } else {
                    out.add(ScenarioChoiceOption("gr_ep7_battle", "⚔️", "【第7話クライマックス】営巣地を襲うアビスタトゥートロールを討伐してグリフォンの巣を守り抜く！", accentStyle = "combat"))
                }
            }
        }

        // 共通キャラバンコマンド（プラトーン・黄金呪刻・睡眠＆ハーブ疲労回復）
        out.add(ScenarioChoiceOption("gr_platoon_menu", "🦅", "プラトーン編成・専用装備・蘇生メニューを開く", accentStyle = "sub"))
        if (ep >= 2) {
            out.add(ScenarioChoiceOption("gr_gold_forge", "✨", "ユシフの黄金呪刻鍛冶屋を開く（武器への黄金呪刻付与）", accentStyle = "sub"))
        }
        out.add(ScenarioChoiceOption("gr_rest_recover", "⛺", "野営睡眠（3h／6h）または〈ヴィゴラスハーブ／タブレット〉で疲労点を回復する", accentStyle = "sub"))
        out.add(ScenarioChoiceOption("gr_return_map", "🗺", "オーレルム世界地図へ戻る（自動セーブ）", accentStyle = "sub"))
        return out
    }

    fun handleChoice(
        context: Context,
        state: ScenarioRuntimeState,
        choice: ScenarioChoiceOption,
        onRequestCheck: (ActionCheckSpec, (ActionCheckResult) -> Unit) -> Unit,
        onRequestBattle: (ScenarioBattleSpec) -> Unit,
        onNavigateWorldMap: () -> Unit,
        onUpdated: () -> Unit
    ) {
        val ep = currentEpisode(state)
        when (choice.id) {
            "gr_return_map" -> onNavigateWorldMap()
            "gr_platoon_menu" -> showPlatoonManagerDialog(context, ep) { onUpdated() }
            "gr_gold_forge" -> showGoldEnchantmentForgeDialog(context) { onUpdated() }
            "gr_rest_recover" -> showFatigueRecoveryDialog(context, state, onUpdated)

            "gr_ep1_challenge" -> {
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep1_sewer",
                        title = "第1話チャレンジ：ゼルガフォート地下水路探索",
                        skillKind = CheckSkillKind.SEARCH_INDOOR,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 10
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep1_sewer_checked", true)
                    ScenarioPartyHelper.grantItem(
                        context, "gr_itm_old_hand_hammer", "古びた手槌", "gear", "イベントアイテム", 0, 1
                    )
                    if (!res.overallSuccess) {
                        addPartyFatigue(context, state, 1)
                        state.appendGm("濁流に足を取られ全員に【疲労点+1】（最大HP/MP-1）が蓄積したが、水路脇の隠し棚から〈古びた手槌〉を発見した！")
                    } else {
                        state.appendGm("水路の仕掛けを見破って疲労なく突破し、さらに謎の鍛冶道具〈古びた手槌〉を入手した！")
                    }
                    onUpdated()
                }
            }
            "gr_ep1_battle" -> {
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep1",
                        title = "第1話『陰謀の幕開け』：地下水路出口の追手戦",
                        monsters = listOf("mon_蛮族_lv2_ゴブリン" to 2, "mon_蛮族_lv1_コボルド" to 2),
                        leaderSwordShards = 3
                    )
                )
            }
            "gr_ep2_applause" -> {
                state.currentRoomId = "GR_BALSAGO"
                state.visitedRooms.add("GR_BALSAGO")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep2_show",
                        title = "第2話チャレンジ：バルサゴの市・大道芸チャレンジ",
                        skillKind = CheckSkillKind.CLIMB_JUMP,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep2_applause_done", true)
                    val applause = if (res.overallSuccess) ((res.highestTotal - 9).coerceIn(2, 5)) else 1
                    state.setCount("gr_applause", applause)
                    state.appendNpc(
                        "ユシフ",
                        "“黄金呪刻の鍛冶師”",
                        "🔨",
                        "#F59E0B",
                        "「見事な芸だったな！（獲得喝采: $applause）その〈古びた手槌〉を拾ってくれた礼も兼ねて、俺の鍛冶屋で武器に『黄金呪刻術』を刻んでやろう。喝采2以上だから費用は2割引きだ！」"
                    )
                    onUpdated()
                }
            }
            "gr_ep2_battle" -> {
                state.currentRoomId = "GR_BALSAGO"
                state.appendNpc(
                    "ウルリサ＆サウリル",
                    "テケルロコ神官戦士＆真語魔術師の双子姉妹",
                    "✨",
                    "#38BDF8",
                    "「大変！傷ついた黄金の仔グリフォンを狙って、市場に大型魔獣が突っ込んできました！一緒に食い止めてください！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep2",
                        title = "第2話『バルサゴの市にて』：市場の暴走魔獣捕獲戦",
                        monsters = listOf("mon_動物_lv4_ジャイアントクラブ" to 1, "mon_蛮族_lv2_ゴブリン" to 2),
                        leaderSwordShards = 3
                    )
                )
            }
            "gr_ep3_abashira" -> {
                state.currentRoomId = "GR_ABASHIRA"
                state.visitedRooms.addAll(listOf("GR_ABASHIRA", "GR_DADOAMI"))
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep3_march",
                        title = "第3話チャレンジ：3日間の平原行軍＆アバシーラ村救援",
                        skillKind = CheckSkillKind.DANGER_SENSE_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 11
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    RaxiaWorldRepository.advanceWorldHours(context, 72)
                    state.setFlag("gr_ep3_abashira_done", true)
                    if (!res.overallSuccess) addPartyFatigue(context, state, 2)
                    ScenarioPartyHelper.awardPartyGoldAndExp(context, 600, 0, 5, "アバシーラの村救援報酬（計2,400G分配）")
                    state.appendGm("アバシーラの村を救って謝礼（計2,400G）を受け取り、時計塔の街ダドワミへ到着した！だが街の5区画は“奈落の魔域”に呑み込まれていた！")
                    onUpdated()
                }
            }
            "gr_ep3_battle" -> {
                state.currentRoomId = "GR_DADOAMI"
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep3",
                        title = "第3話『黄金のキャラバンへ』：魔域ダドワミ・アザービースト戦",
                        monsters = listOf("mon_魔神_lv4_アザービースト" to 2),
                        leaderSwordShards = 4
                    )
                )
            }
            "gr_ep4_name_wing" -> {
                state.currentRoomId = "GR_CAMP"
                state.visitedRooms.add("GR_CAMP")
                val et = EditText(context).apply {
                    setText(Sw25Database.getInstance(context).getKv("sw25_griffon_wing_friend_name", "オーロ"))
                    hint = "黄金の仔グリフォンの名前"
                }
                AlertDialog.Builder(context)
                    .setTitle("🦅 「翼の友」仔グリフォン命名の儀")
                    .setMessage("移動部族カビの4長老「メゼー」（クセナウイ・ディクシャ・ルドラ・シュルカ）が見守る中、君たちと絆を結んだ黄金の仔グリフォンに名前を授けます。")
                    .setView(et)
                    .setPositiveButton("絆を結ぶ") { _, _ ->
                        val gName = et.text.toString().trim().ifBlank { "オーロ" }
                        Sw25Database.getInstance(context).setKv("sw25_griffon_wing_friend_name", gName)
                        state.setFlag("gr_ep4_named_wing", true)
                        state.visitedRooms.addAll(listOf("GR_HUMA", "GR_NUI"))
                        state.appendNpc(
                            "メゼー・クセナウイ",
                            "“カビの筆頭長老”",
                            "🦅",
                            "#F59E0B",
                            "「今日よりお前たちは『翼の友』だ！黄金の仔グリフォン『$gName』と共に、無法都市ヒューマへの馬車護衛か、ヌイ遺跡の調査を選んで挑むがよい！」"
                        )
                        onUpdated()
                    }
                    .show()
            }
            "gr_ep4_huma" -> {
                state.currentRoomId = "GR_HUMA"
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep4_huma",
                        title = "第4話『キャラバンの仕事』A：ヒューマ隊商馬車護衛戦",
                        monsters = listOf("mon_ar_lv5_goblin_raid_leader" to 1, "mon_蛮族_lv5_ゴブリンシャーマン" to 1),
                        leaderSwordShards = 4
                    )
                )
            }
            "gr_ep4_nui" -> {
                state.currentRoomId = "GR_NUI"
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep4_nui",
                        title = "第4話『キャラバンの仕事』B：ヌイ関連遺跡守護者戦",
                        monsters = listOf("mon_蛮族_lv5_アンドロスコーピオン" to 2),
                        leaderSwordShards = 4
                    )
                )
            }
            "gr_ep5_river" -> {
                state.currentRoomId = "GR_AILIA"
                state.visitedRooms.addAll(listOf("GR_AILIA", "GR_NEJD"))
                ScenarioPartyHelper.payPartyGold(context, 50, "双子河港アイリア〜アリイア渡し船運賃")
                state.appendGm("双子河港アイリアから渡し船（50G）で大河ゴードへ乗り出した直後、冷気を纏う巨大甲殻獣が船底へ襲いかかる！")
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep5_river",
                        title = "第5話前半：ゴード大河水中戦・氷の大蟹迎撃",
                        monsters = listOf("mon_動物_lv4_ジャイアントクラブ" to 2),
                        leaderSwordShards = 4
                    )
                )
            }
            "gr_ep5_hound" -> {
                state.currentRoomId = "GR_AILIA"
                state.appendNpc(
                    "ヤザン",
                    "“熟練の河港戦士”",
                    "⚔️",
                    "#38BDF8",
                    "「ニオが放った猟犬どもが街に紛れ込んだぞ！双子の母サヤリが遺した手帳は渡さん、共闘するぞ！」"
                )
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep5_hound",
                        title = "第5話『過去からの呼び声』：河港市街・ヴァンパイアハウンド戦",
                        monsters = listOf("mon_幻獣_lv4_ヘルハウンド" to 2, "mon_アンデッド_lv4_ボーンハウンド" to 2),
                        leaderSwordShards = 5
                    )
                )
            }
            "gr_ep6_prep" -> {
                state.currentRoomId = "GR_SUNSHINE"
                state.visitedRooms.add("GR_SUNSHINE")
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep6_reactor",
                        title = "第6話ギミック：サンシャイン廃坑道・魔動炉（耐久90点）冷却解析",
                        skillKind = CheckSkillKind.LORE_SAGE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 13
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep6_reactor_prep", true)
                    if (res.overallSuccess) {
                        state.setFlag("gr_ep6_reactor_shielded", true)
                        state.appendGm("冷却バイパスを確保！魔動炉（耐久90点）の誘爆リスクを抑え込み、有利な態勢で首謀者ラウダ・シラージュとの決戦へ突入できる！")
                    } else {
                        addPartyFatigue(context, state, 2)
                        state.appendGm("廃坑道の高熱で全員に【疲労点+2】が蓄積したが、ティダン神殿のリーム司祭と騎士ハリスの援護で魔動炉前に到達した！")
                    }
                    onUpdated()
                }
            }
            "gr_ep6_battle" -> {
                state.currentRoomId = "GR_SUNSHINE"
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep6",
                        title = "第6話『腐った太陽』：廃坑道魔動炉・ラウダ部隊決戦",
                        monsters = listOf("mon_蛮族_lv7_シザースコーピオン" to 1, "mon_蛮族_lv5_ゴブリンシャーマン" to 2),
                        leaderSwordShards = 6,
                        partyAmbushBonus = state.flag("gr_ep6_reactor_shielded")
                    )
                )
            }
            "gr_ep7_poacher" -> {
                state.currentRoomId = "GR_RUDUK"
                state.visitedRooms.addAll(listOf("GR_RUDUK", "GR_MARTIAS"))
                onRequestCheck(
                    ActionCheckSpec(
                        checkId = "gr_ep7_patrol",
                        title = "第7話チャレンジ：ルードゥーク営巣地・密猟者ジェイク追跡捕縛",
                        skillKind = CheckSkillKind.STEALTH_NATURE,
                        mode = CheckExecutionMode.PARTY_ANY_ONE,
                        targetDc = 13
                    )
                ) { res ->
                    state.appendSystem(res.formatChipText())
                    state.setFlag("gr_ep7_poacher_caught", true)
                    unlockPlatoonMembers(context, listOf("plt_arnab"))
                    state.appendNpc(
                        "アルナブ",
                        "“天才少年魔術師”（タビット11歳）",
                        "🐰",
                        "#A78BFA",
                        "「密猟者のジェイクを捕まえてくれてありがとう！でも奥の岩場に、アビスの文様を刻まれた凶暴なトロールが潜んでいるんだ。ボクもプラトーン［術徒］で援護するよ！」"
                    )
                    onUpdated()
                }
            }
            "gr_ep7_battle" -> {
                state.currentRoomId = "GR_RUDUK"
                onRequestBattle(
                    ScenarioBattleSpec(
                        battleId = "gr_battle_ep7",
                        title = "第7話『密猟者たちの狂想曲』：アビスタトゥートロール討伐戦",
                        monsters = listOf("mon_蛮族_lv8_ダークトロール" to 1, "mon_蛮族_lv6_トロール" to 1),
                        leaderSwordShards = 7
                    )
                )
            }
        }
    }

    fun onBattleFinished(
        context: Context,
        state: ScenarioRuntimeState,
        battleId: String,
        victory: Boolean,
        defeatedLvSum: Int
    ) {
        if (!victory) {
            addPartyFatigue(context, state, 2)
            state.appendGm("激戦の末に一時退却し、各PCに【疲労点+2】が蓄積した。野営睡眠や〈ヴィゴラスハーブ〉で疲労を癒やして再挑戦しよう。")
            return
        }

        // プラトーンは戦闘終了10分後にHP/MP全快
        RaxiaWorldRepository.advanceWorldHours(context, 1)

        when (battleId) {
            "gr_battle_ep1" -> {
                state.clearedRooms.add("GR_ZELGA")
                state.setCount("gr_episode", 2)
                state.currentRoomId = "GR_BALSAGO"
                state.visitedRooms.add("GR_BALSAGO")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_zelgafort")
                ScenarioPartyHelper.grantItem(context, "gear_dx_sword_shard", "剣のかけら", "gear", "貴重品", 0, 3)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2000, 1000, 15, "第1話『陰謀の幕開け』達成報酬")
                state.appendGm("🎉 第1話『陰謀の幕開け』クリア！（各PC +2,000G / +1,000EXP / 〈剣のかけら〉×3）パーティは市場町バルサゴへ到達した！")
            }
            "gr_battle_ep2" -> {
                state.clearedRooms.add("GR_BALSAGO")
                state.setCount("gr_episode", 3)
                unlockPlatoonMembers(context, listOf("plt_ulrisa", "plt_sauril", "plt_griffon_cub"))
                val applauseBonus = state.count("gr_applause", 1) * 420
                val totalGold = 3000 + 600 + applauseBonus // 捕獲2,400G分配(+600)＋基本3,000G＋喝采×420G
                ScenarioPartyHelper.awardPartyGoldAndExp(context, totalGold, 1000, 20, "第2話『バルサゴの市にて』達成報酬")
                state.appendGm("🎉 第2話『バルサゴの市にて』クリア！（各PC +${totalGold}G / +1,000EXP）双子のウルリサ［神徒］・サウリル［術徒］と黄金の仔グリフォン［従騎］がプラトーンに加入した！")
            }
            "gr_battle_ep3" -> {
                state.clearedRooms.add("GR_DADOAMI")
                state.setCount("gr_episode", 4)
                state.currentRoomId = "GR_CAMP"
                state.visitedRooms.add("GR_CAMP")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_caravan_camp")
                ScenarioPartyHelper.grantItem(context, "gear_dx_abyss_shard", "アビスシャード", "skill_item", "魔晶石・強化品", 400, 4)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 3600, 1000, 25, "第3話『黄金のキャラバンへ』達成報酬")
                state.appendGm("🎉 第3話『黄金のキャラバンへ』クリア！（各PC +3,600G / +1,000EXP / 〈アビスシャード〉×4）ついに“黄金のキャラバン”本隊と合流し、移動購買（常時基本価格＆プラトーン専用装備）が利用可能になった！")
            }
            "gr_battle_ep4_huma", "gr_battle_ep4_nui" -> {
                val isHuma = battleId == "gr_battle_ep4_huma"
                state.clearedRooms.add(if (isHuma) "GR_HUMA" else "GR_NUI")
                state.setCount("gr_episode", 5)
                state.currentRoomId = "GR_AILIA"
                state.visitedRooms.add("GR_AILIA")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ailia_aliia")
                if (isHuma) {
                    unlockPlatoonMembers(context, listOf("plt_shivanika"))
                } else {
                    unlockPlatoonMembers(context, listOf("plt_kadea"))
                }
                val rewardG = 3000 + 1800 + 1200 // 基本3,000G + 馬車3台×600G + 1,200G
                ScenarioPartyHelper.awardPartyGoldAndExp(context, rewardG, 1000, 25, "第4話『キャラバンの仕事』達成報酬")
                val joinedName = if (isHuma) "戦闘メイド「シヴァニカ」［従騎］" else "青年「カデア・オーマ」［前衛］"
                state.appendGm("🎉 第4話『キャラバンの仕事』クリア！（各PC +${rewardG}G / +1,000EXP）$joinedName がプラトーンに加入し、キャラバンは双子河港アイリア＆アリイアへ進んだ！")
            }
            "gr_battle_ep5_river" -> {
                state.setFlag("gr_ep5_river_done", true)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 2700, 0, 10, "第5話前半・大河渡河護衛報酬")
                state.appendGm("大河の怪物を撃退して対岸アリイアへ渡河成功！（中間報酬：各PC +2,700G）")
            }
            "gr_battle_ep5_hound" -> {
                state.clearedRooms.add("GR_AILIA")
                state.setCount("gr_episode", 6)
                state.currentRoomId = "GR_SUNSHINE"
                state.visitedRooms.add("GR_SUNSHINE")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_ruduk")
                unlockPlatoonMembers(context, listOf("plt_yazan"))
                ScenarioPartyHelper.grantItem(context, "gr_itm_sayari_notebook", "サヤリの手帳", "gear", "イベントアイテム", 0, 1)
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 4500, 1000, 30, "第5話『過去からの呼び声』達成報酬（2,400G+2,100G）")
                state.appendGm("🎉 第5話『過去からの呼び声』クリア！（各PC +4,500G / +1,000EXP）エルフ戦士「ヤザン」がプラトーンに加入し、双子の母が遺した〈サヤリの手帳〉を入手（黄金呪刻の上位武器制限解放）！")
            }
            "gr_battle_ep6" -> {
                state.clearedRooms.add("GR_SUNSHINE")
                state.setCount("gr_episode", 7)
                state.currentRoomId = "GR_RUDUK"
                state.visitedRooms.add("GR_RUDUK")
                unlockPlatoonMembers(context, listOf("plt_fadiya", "plt_haris"))
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 9000, 1000, 35, "第6話『腐った太陽』達成報酬")
                state.appendGm("🎉 第6話『腐った太陽』クリア！（各PC +9,000G / +1,000EXP）魔動炉の暴走を阻止し、呪刻弟子「ファディヤ」［術徒］と神殿騎士「ハリス」［神徒］がプラトーンに合流した！")
            }
            "gr_battle_ep7" -> {
                state.clearedRooms.add("GR_RUDUK")
                state.setCount("gr_episode", 8)
                state.isCompleted = true
                state.currentRoomId = "GR_MARTIAS"
                state.visitedRooms.add("GR_MARTIAS")
                RaxiaWorldRepository.setPartyRegion(context, "aurelm_martias")
                ScenarioPartyHelper.awardPartyGoldAndExp(context, 5400, 1000, 45, "第7話『密猟者たちの狂想曲』達成報酬")
                state.appendGm("🏆 第7話『密猟者たちの狂想曲』クリア！（各PC +5,400G / +1,000EXP / 名誉+45点）グリフォン営巣地を守り抜き、“黄金のキャラバン”は“太陽王国”マーティアスまで全ルートを開通した！（※第8話以降の追加シナリオはJSONデータパック機能からシームレスに追加可能です）")
            }
        }
    }

    private fun showFatigueRecoveryDialog(
        ctx: Context,
        state: ScenarioRuntimeState,
        onUpdated: () -> Unit
    ) {
        val party = ScenarioPartyHelper.loadActiveParty(ctx)
        val herbs = ScenarioPartyHelper.countItem(party, "gr_itm_vigorous_herb", "ヴィゴラスハーブ")
        val tablets = ScenarioPartyHelper.countItem(party, "gr_itm_vigorous_tablet", "ヴィゴラスタブレット")
        val opts = mutableListOf<Pair<String, () -> Unit>>()

        opts.add("⛺ 3時間睡眠をとる（+3時間経過 → 各PCの疲労点が「冒険者Lv」点回復＆HP/MP回復）" to {
            val msg = recoverPartyFatigueBySleep(ctx, state, 1)
            state.appendSystem(msg)
            onUpdated()
        })
        opts.add("🌙 6時間しっかり眠る（+6時間経過 → 各PCの疲労点が「冒険者Lv×2」点回復＆HP/MP全快）" to {
            val msg = recoverPartyFatigueBySleep(ctx, state, 2)
            state.appendSystem(msg)
            onUpdated()
        })
        if (herbs > 0) {
            opts.add("🌿 〈ヴィゴラスハーブ〉を使用する（所持:${herbs}個 → 代表PCの疲労点-2回復［1日1回］）" to {
                val target = party.maxByOrNull { getFatiguePoints(state, it.id) } ?: party.firstOrNull()
                if (target != null && ScenarioPartyHelper.consumeItem(ctx, "gr_itm_vigorous_herb", "ヴィゴラスハーブ", 1)) {
                    val prev = getFatiguePoints(state, target.id)
                    val next = (prev - 2).coerceAtLeast(0)
                    setFatiguePoints(state, target.id, next)
                    state.appendSystem("🌿 ${target.characterName} が〈ヴィゴラスハーブ〉を服用し、疲労点が $prev → $next に回復しました！")
                    onUpdated()
                }
            })
        }
        if (tablets > 0) {
            opts.add("💊 〈ヴィゴラスタブレット〉を使用する（所持:${tablets}個 → 代表PCの疲労点-4回復［1日1回］）" to {
                val target = party.maxByOrNull { getFatiguePoints(state, it.id) } ?: party.firstOrNull()
                if (target != null && ScenarioPartyHelper.consumeItem(ctx, "gr_itm_vigorous_tablet", "ヴィゴラスタブレット", 1)) {
                    val prev = getFatiguePoints(state, target.id)
                    val next = (prev - 4).coerceAtLeast(0)
                    setFatiguePoints(state, target.id, next)
                    state.appendSystem("💊 ${target.characterName} が〈ヴィゴラスタブレット〉を服用し、疲労点が $prev → $next に回復しました！")
                    onUpdated()
                }
            })
        }

        val summary = party.joinToString(" / ") { "${it.characterName}:疲労${getFatiguePoints(state, it.id)}" }
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "⛺",
            title = "疲労点回復・キャラバン野営（$summary）",
            subtitle = "公式ルール：疲労点1点ごとに最大HP・最大MPが1点減少します。3時間の睡眠ごとに冒険者Lv点（1日最大6時間分）回復します。",
            items = opts.map { it.first }.toTypedArray()
        ) { idx ->
            opts.getOrNull(idx)?.second?.invoke()
        }
    }
}
