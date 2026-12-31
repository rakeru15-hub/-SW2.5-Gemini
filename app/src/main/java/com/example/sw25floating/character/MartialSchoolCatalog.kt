package com.example.sw25floating.character

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.sw25floating.R
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.ui.StyledChoiceDialog
import com.example.sw25floating.world.RaxiaWorldRepository
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * 『バトルマスタリー』(BM)・『ルールブックII』(公式アビス強化全21種＆カース決め直し)・
 * 『魔導の学府ユーシズ』(特別魔法行使学＆ボトルドール)・
 * 『メイガスアーツ』(戦旗章/盾徽章＆クリエイト・アンデッド)・
 * 『アウトロープロファイルブック』(ヴァグランツ転向＆Lv5自動習得置換＆ウィークリング弱点隠蔽)
 * 統合カタログ＆インタラクティブUIダイアログ群
 */
object MartialSchoolCatalog {

    const val KV_CUSTOM_SCHOOLS = "sw25_custom_schools_v1"

    // =========================================================================
    // 1. 流派・秘伝・流派装備モデル
    // =========================================================================
    data class SchoolGearSpec(
        val id: String,
        val name: String,
        val categoryLabel: String,
        val priceGold: Int,
        val honorCost: Int,
        val effectSummary: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("type", categoryLabel)
            put("price_gold", priceGold)
            put("honor_cost", honorCost)
            put("effect", effectSummary)
        }

        companion object {
            fun fromJson(o: JSONObject): SchoolGearSpec = SchoolGearSpec(
                id = o.optString("id", "school_gear_${o.optString("name").hashCode()}"),
                name = o.optString("name", "流派装備"),
                categoryLabel = o.optString("type", o.optString("category", "流派装備")),
                priceGold = o.optInt("price_gold", Regex("""\d+""").find(o.optString("price", "0").replace(",", ""))?.value?.toIntOrNull() ?: 0),
                honorCost = o.optInt("honor_cost", 20),
                effectSummary = o.optString("effect", o.optString("summary", ""))
            )
        }
    }

    data class SchoolSecretSpec(
        val id: String,
        val name: String,
        val baseFeat: String,
        val typeLabel: String,
        val requiredHonor: Int,
        val prerequisite: String,
        val conditions: String,
        val risk: String,
        val summary: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("base_feat", baseFeat)
            put("type", typeLabel)
            put("required_honor", requiredHonor)
            put("prerequisite", prerequisite)
            put("conditions", conditions)
            put("risk", risk)
            put("summary", summary)
        }

        companion object {
            fun fromJson(o: JSONObject): SchoolSecretSpec = SchoolSecretSpec(
                id = o.optString("id", "sec_${o.optString("name").hashCode()}"),
                name = o.optString("name", "秘伝"),
                baseFeat = o.optString("base_feat", o.optString("type", "").substringBefore("変化型")),
                typeLabel = o.optString("type", "秘伝"),
                requiredHonor = o.optInt("required_honor", 20),
                prerequisite = o.optString("prerequisite", ""),
                conditions = o.optString("conditions", ""),
                risk = o.optString("risk", ""),
                summary = o.optString("summary", "")
            )
        }
    }

    data class MartialSchoolSpec(
        val id: String,
        val packId: String,
        val name: String,
        val origin: String,
        val entryHonor: Int,
        val entryRequirements: String,
        val description: String,
        val items: List<SchoolGearSpec>,
        val secrets: List<SchoolSecretSpec>,
        val detailsRef: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("pack_id", packId)
            put("name", name)
            put("origin", origin)
            put("entry_honor", entryHonor)
            put("entry_requirements", entryRequirements)
            put("description", description)
            put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
            put("secrets", JSONArray().apply { secrets.forEach { put(it.toJson()) } })
            put("details_ref", detailsRef)
        }

        companion object {
            fun fromJson(o: JSONObject, defaultPackId: String = "core_bm"): MartialSchoolSpec {
                val itemArr = o.optJSONArray("items") ?: JSONArray()
                val secArr = o.optJSONArray("secrets") ?: JSONArray()
                val reqStr = o.optString("entry_requirements", "50名誉点")
                val parsedEntryHonor = o.optInt(
                    "entry_honor",
                    Regex("""\d+""").find(reqStr)?.value?.toIntOrNull() ?: 50
                )
                return MartialSchoolSpec(
                    id = o.optString("id", "school_${o.optString("name").hashCode()}"),
                    packId = o.optString("pack_id", defaultPackId),
                    name = o.optString("name", "流派"),
                    origin = o.optString("origin", "ラクシア流派"),
                    entryHonor = parsedEntryHonor,
                    entryRequirements = reqStr,
                    description = o.optString("description", ""),
                    items = (0 until itemArr.length()).mapNotNull { itemArr.optJSONObject(it)?.let(SchoolGearSpec::fromJson) },
                    secrets = (0 until secArr.length()).mapNotNull { secArr.optJSONObject(it)?.let(SchoolSecretSpec::fromJson) },
                    detailsRef = o.optString("details_ref", "BM / サプリメント")
                )
            }
        }
    }

    fun loadAllSchools(db: Sw25Database): List<MartialSchoolSpec> {
        val byId = LinkedHashMap<String, MartialSchoolSpec>()
        for (row in db.loadCreationRows("school")) {
            try {
                val obj = JSONObject(row.entryJson)
                val spec = MartialSchoolSpec.fromJson(obj, row.packId)
                byId[spec.id] = spec
            } catch (_: Exception) {
            }
        }
        try {
            val customRaw = db.getKv(KV_CUSTOM_SCHOOLS, "[]")
            val arr = JSONArray(customRaw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val spec = MartialSchoolSpec.fromJson(obj, obj.optString("pack_id", "mod"))
                byId[spec.id] = spec
            }
        } catch (_: Exception) {
        }
        return byId.values.toList()
    }

    fun upsertCustomSchools(db: Sw25Database, packId: String, specs: List<MartialSchoolSpec>) {
        val existing = try {
            val arr = JSONArray(db.getKv(KV_CUSTOM_SCHOOLS, "[]"))
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> MartialSchoolSpec.fromJson(o) } }
        } catch (_: Exception) {
            emptyList()
        }.filterNot { it.packId == packId || specs.any { s -> s.id == it.id } }
        val merged = existing + specs
        db.setKv(KV_CUSTOM_SCHOOLS, JSONArray().apply { merged.forEach { put(it.toJson()) } }.toString())
    }

    fun deleteCustomSchoolsForPack(db: Sw25Database, packId: String) {
        val existing = try {
            val arr = JSONArray(db.getKv(KV_CUSTOM_SCHOOLS, "[]"))
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> MartialSchoolSpec.fromJson(o) } }
        } catch (_: Exception) {
            emptyList()
        }.filterNot { it.packId == packId }
        db.setKv(KV_CUSTOM_SCHOOLS, JSONArray().apply { existing.forEach { put(it.toJson()) } }.toString())
    }

    fun isEnrolledInSchool(sheet: CharacterSheet, school: MartialSchoolSpec): Boolean =
        sheet.honorItems.any { it.name.contains("流派入門：${school.name}") || it.name.contains(school.name) }

    fun learnedSecretNames(sheet: CharacterSheet): List<String> =
        sheet.honorItems
            .map { it.name }
            .filter { it.startsWith("秘伝：") || it.contains("《") }
            .map { it.removePrefix("秘伝：").trim() }

    fun hasSecret(sheet: CharacterSheet, secretKeyword: String): Boolean =
        sheet.honorItems.any { it.name.contains(secretKeyword) } ||
            sheet.combatFeatsText.contains(secretKeyword)

    // =========================================================================
    // 2. 公式アビス強化 全21種 ＆ 分類決定表・属性決定表（ルールブックII p.275-287）
    // =========================================================================
    enum class AbyssTargetGearKind { WEAPON, ARMOR, SHIELD }

    data class AbyssEnhancementSpec(
        val code: String,
        val gearKind: AbyssTargetGearKind,
        val title: String,
        val summary: String,
        val needsCategoryPick: Boolean = false,
        val needsAttributePick: Boolean = false,
        val needsPackagePick: Boolean = false,
        val requiresCatalystWeapon: Boolean = false
    )

    val ABYSS_CATEGORIES: List<Pair<String, String>> = listOf(
        "1-1" to "蛮族",
        "1-2" to "動物",
        "1-3" to "植物",
        "1-4" to "アンデッド",
        "1-5" to "魔法生物",
        "2-1" to "魔動機",
        "2-2" to "幻獣",
        "2-3" to "妖精",
        "2-4" to "魔神",
        "2-5" to "人族"
    )

    val ABYSS_ATTRIBUTES: List<Pair<String, String>> = listOf(
        "1-1" to "土",
        "1-2" to "水・氷",
        "1-3" to "炎",
        "1-4" to "風",
        "1-5" to "雷",
        "1-6" to "純エネルギー",
        "2-1" to "断空",
        "2-2" to "衝撃",
        "2-3" to "毒",
        "2-4" to "病気",
        "2-5" to "呪い",
        "2-6" to "精神効果"
    )

    val ABYSS_PACKAGES: List<String> = listOf("技巧", "運動", "観察", "知識")

    val OFFICIAL_ABYSS_ENHANCEMENTS: List<AbyssEnhancementSpec> = listOf(
        // 武器 9種
        AbyssEnhancementSpec("wpn_hit", AbyssTargetGearKind.WEAPON, "命中力+1", "武器の命中力を+1する。"),
        AbyssEnhancementSpec("wpn_db", AbyssTargetGearKind.WEAPON, "追加ダメージ+1", "武器の追加ダメージを+1する。"),
        AbyssEnhancementSpec("wpn_reqstr", AbyssTargetGearKind.WEAPON, "必要筋力-2", "武器の必要筋力を-2する（最低1）。"),
        AbyssEnhancementSpec("wpn_crit", AbyssTargetGearKind.WEAPON, "クリティカル値-1", "武器のC値を-1する（最低7）。"),
        AbyssEnhancementSpec("wpn_cat_db", AbyssTargetGearKind.WEAPON, "特定分類への追加ダメージ+2", "選択した分類への物理・魔法ダメージ+2点。", needsCategoryPick = true),
        AbyssEnhancementSpec("wpn_attr_db", AbyssTargetGearKind.WEAPON, "特定属性による追加ダメージ+1", "選択した属性で物理・魔法ダメージを与えた場合+1点（属性付与自体はしない）。", needsAttributePick = true),
        AbyssEnhancementSpec("wpn_cast", AbyssTargetGearKind.WEAPON, "魔法行使判定の達成値+1", "〈魔法の発動体〉武器のみ。真語・操霊魔法の行使判定+1。", requiresCatalystWeapon = true),
        AbyssEnhancementSpec("wpn_mdmg", AbyssTargetGearKind.WEAPON, "魔法によるダメージ+1", "〈魔法の発動体〉武器のみ。真語・操霊魔法（時間：一瞬）のダメージ+1。", requiresCatalystWeapon = true),
        AbyssEnhancementSpec("wpn_mheal", AbyssTargetGearKind.WEAPON, "魔法による回復量+1", "装備・保持中、魔法（時間：一瞬・系統不問）によるHP回復量+1。"),

        // 鎧 6種
        AbyssEnhancementSpec("arm_def", AbyssTargetGearKind.ARMOR, "防護点+1", "鎧の防護点を+1する。"),
        AbyssEnhancementSpec("arm_reqstr", AbyssTargetGearKind.ARMOR, "必要筋力-2", "鎧の必要筋力を-2する（最低1）。"),
        AbyssEnhancementSpec("arm_mred", AbyssTargetGearKind.ARMOR, "魔法ダメージ1点減少", "受ける魔法ダメージを1点軽減する。"),
        AbyssEnhancementSpec("arm_cat_def", AbyssTargetGearKind.ARMOR, "特定分類に対する防護点+2", "選択した分類から物理ダメージを受ける際、防護点+2。", needsCategoryPick = true),
        AbyssEnhancementSpec("arm_attr_red", AbyssTargetGearKind.ARMOR, "特定属性からの物魔ダメージ2点減少", "選択した属性からの物理・魔法ダメージを2点軽減する。", needsAttributePick = true),
        AbyssEnhancementSpec("arm_pkg", AbyssTargetGearKind.ARMOR, "判定パッケージ強化(+1)", "装備中、任意の行為判定パッケージ1種（技巧/運動/観察/知識）に+1。", needsPackagePick = true),

        // 盾 6種
        AbyssEnhancementSpec("shd_def", AbyssTargetGearKind.SHIELD, "防護点+1", "盾の防護点を+1する（防護0の盾にも有効）。"),
        AbyssEnhancementSpec("shd_eva", AbyssTargetGearKind.SHIELD, "回避力+1", "装備時、回避力判定に+1ボーナス。"),
        AbyssEnhancementSpec("shd_reqstr", AbyssTargetGearKind.SHIELD, "必要筋力-2", "盾の必要筋力を-2する（最低1）。"),
        AbyssEnhancementSpec("shd_mred", AbyssTargetGearKind.SHIELD, "魔法ダメージ1点減少", "受ける魔法ダメージを1点軽減する。"),
        AbyssEnhancementSpec("shd_cat_def", AbyssTargetGearKind.SHIELD, "特定分類に対する防護点+2", "選択した分類から物理ダメージを受ける際、防護点+2。", needsCategoryPick = true),
        AbyssEnhancementSpec("shd_attr_red", AbyssTargetGearKind.SHIELD, "特定属性からの物魔ダメージ2点減少", "選択した属性からの物理・魔法ダメージを2点軽減する。", needsAttributePick = true)
    )

    fun extractExistingAbyssCurseCodesOnSheet(sheet: CharacterSheet): Set<String> {
        val out = HashSet<String>()
        val regex = Regex("""アビスカース\((\d-\d)\)""")
        (sheet.weapons.map { it.note } + sheet.armors.map { it.note } + listOf(sheet.raceAbility, sheet.statusEffectNote)).forEach { s ->
            regex.findAll(s).forEach { m -> out.add(m.groupValues[1]) }
        }
        return out
    }

    fun rollRandomAbyssCategory(): String = ABYSS_CATEGORIES.random().second
    fun rollRandomAbyssAttribute(): String = ABYSS_ATTRIBUTES.random().second

    // =========================================================================
    // 3. 『魔導の学府ユーシズ』〈ボトルドール〉データモデル
    // =========================================================================
    data class CharacterBottleDollConfig(
        val owned: Boolean = false,
        val name: String = "ミィ",
        val level: Int = 1, // 1..4
        val appearance: String = "少女型ホムンクルス",
        val personality: String = "献身的",
        val gachaTokens: Int = 2,
        val mishaTokens: Int = 1,
        val bloodBondPartyActive: Boolean = true
    ) {
        fun rangeMeters(): Int = level.coerceIn(1, 4) * 10
        fun upkeepCostGold(): Int = level.coerceIn(1, 4) * 100
        fun nextUpgradeCostGold(): Int? = when (level) {
            1 -> 500
            2 -> 800
            3 -> 1500
            else -> null
        }

        fun summaryBadge(): String =
            if (!owned) "未所持"
            else "🧪 〈ボトルドール〉「$name」Lv.$level（有効半径${rangeMeters()}m ／ 維持費${upkeepCostGold()}G ｜ 外見:$appearance・性格:$personality）"

        fun toJson(): JSONObject = JSONObject().apply {
            put("owned", owned)
            put("name", name)
            put("level", level)
            put("appearance", appearance)
            put("personality", personality)
            put("gachaTokens", gachaTokens)
            put("mishaTokens", mishaTokens)
            put("bloodBondPartyActive", bloodBondPartyActive)
        }

        companion object {
            fun fromJson(o: JSONObject?): CharacterBottleDollConfig {
                if (o == null) return CharacterBottleDollConfig()
                return CharacterBottleDollConfig(
                    owned = o.optBoolean("owned", false),
                    name = o.optString("name", "ミィ").ifBlank { "ミィ" },
                    level = o.optInt("level", 1).coerceIn(1, 4),
                    appearance = o.optString("appearance", "少女型ホムンクルス"),
                    personality = o.optString("personality", "献身的"),
                    gachaTokens = o.optInt("gachaTokens", 2).coerceIn(1, 6),
                    mishaTokens = o.optInt("mishaTokens", 1).coerceIn(1, 4),
                    bloodBondPartyActive = o.optBoolean("bloodBondPartyActive", true)
                )
            }
        }
    }

    // =========================================================================
    // 4. バトルマスタリー 戦闘選択ルール（部位狙い・武器破壊・蹴り/投げ）
    // =========================================================================
    data class BattleMasteryCombatOptions(
        val enableAimedPart: Boolean = true,      // 部位狙い宣言（命中-2・特定部位への集中打撃）
        val enableWeaponBreak: Boolean = true,    // 武器破壊・武装解除狙い（命中-4→敵の次R打撃-4）
        val enableKickAndThrowExt: Boolean = true // 蹴り・投げ戦術拡張
    )

    // =========================================================================
    // 5. インタラクティブUIダイアログ群
    // =========================================================================
    private fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    /**
     * 流派入門・秘伝習得・流派装備購入ダイアログ（キャラクター画面＆ワールド画面共通）
     */
    fun showMartialSchoolWorkshopDialog(
        ctx: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val schools = loadAllSchools(db)
        if (schools.isEmpty()) {
            Toast.makeText(ctx, "登録されている流派データがありません", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = schools.map { sc ->
            val enrolled = if (isEnrolledInSchool(sheet, sc)) "✅入門済 " else ""
            "${enrolled}🥋 【${sc.name}】（入門:${sc.entryRequirements} ｜ 秘伝${sc.secrets.size}種・装備${sc.items.size}種）"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🥋",
            title = "流派・秘伝ワークショップ（残名誉点: ${sheet.remainingHonorPoints()}点）",
            subtitle = "『バトルマスタリー』『魔導の学府ユーシズ』およびJSONデータパックの流派に入門し、秘伝や流派専用装備を習得できます。",
            items = labels
        ) { idx ->
            val school = schools.getOrNull(idx) ?: return@show
            showSingleSchoolDetailDialog(ctx, sheet, school, onSheetUpdated)
        }
    }

    private fun showSingleSchoolDetailDialog(
        ctx: Context,
        sheet: CharacterSheet,
        school: MartialSchoolSpec,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val enrolled = isEnrolledInSchool(sheet, school)
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        if (!enrolled) {
            actions.add("📜 流派に入門する（必要名誉点: ${school.entryHonor}点 ／ 条件: ${school.entryRequirements}）" to {
                if (sheet.remainingHonorPoints() < school.entryHonor) {
                    Toast.makeText(ctx, "残名誉点が不足しています（必要:${school.entryHonor}点 / 現在:${sheet.remainingHonorPoints()}点）", Toast.LENGTH_LONG).show()
                } else {
                    val updated = sheet.copy(
                        honorItems = sheet.honorItems + HonorItemEntry("流派入門：${school.name}", school.entryHonor)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🥋 【${school.name}】に入門しました！（名誉点 ${school.entryHonor}点使用）", Toast.LENGTH_LONG).show()
                }
            })
        }

        for (sec in school.secrets) {
            val already = hasSecret(sheet, sec.name)
            val prefix = if (already) "✅習得済" else "⚡秘伝習得"
            actions.add("$prefix ${sec.name}（${sec.requiredHonor}名誉点 ｜ ${sec.typeLabel} ｜ ${sec.summary}）" to {
                if (!enrolled) {
                    Toast.makeText(ctx, "先に【${school.name}】へ入門してください（${school.entryHonor}名誉点）", Toast.LENGTH_LONG).show()
                } else if (already) {
                    Toast.makeText(ctx, "${sec.name} は既に習得済みです", Toast.LENGTH_SHORT).show()
                } else if (sheet.remainingHonorPoints() < sec.requiredHonor) {
                    Toast.makeText(ctx, "残名誉点が不足しています（必要:${sec.requiredHonor}点 / 現在:${sheet.remainingHonorPoints()}点）", Toast.LENGTH_LONG).show()
                } else {
                    val updated = sheet.copy(
                        honorItems = sheet.honorItems + HonorItemEntry("秘伝：${sec.name}（${school.name}）", sec.requiredHonor)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "⚡ 秘伝 ${sec.name} を会得しました！戦闘中の宣言特技／魔法行使で使用できます。", Toast.LENGTH_LONG).show()
                }
            })
        }

        for (gear in school.items) {
            actions.add("🗡 流派装備購入：〈${gear.name}〉（${gear.priceGold}G ＋ ${gear.honorCost}名誉点 ｜ ${gear.categoryLabel}）" to {
                if (!enrolled) {
                    Toast.makeText(ctx, "先に【${school.name}】へ入門してください", Toast.LENGTH_LONG).show()
                } else if (sheet.money < gear.priceGold) {
                    Toast.makeText(ctx, "所持金が不足しています（必要:${gear.priceGold}G / 所持:${sheet.money}G）", Toast.LENGTH_LONG).show()
                } else if (sheet.remainingHonorPoints() < gear.honorCost) {
                    Toast.makeText(ctx, "残名誉点が不足しています（必要:${gear.honorCost}点）", Toast.LENGTH_LONG).show()
                } else {
                    val isAccessory = gear.categoryLabel.contains("装飾品")
                    val newInv = RaxiaWorldRepository.addInventoryItem(
                        sheet.ownedInventory.toMutableList(),
                        gear.id,
                        gear.name,
                        if (isAccessory) "accessory" else "weapon",
                        gear.categoryLabel,
                        gear.priceGold,
                        1
                    )
                    val newAcc = if (gear.name.contains("白熊のマント") && sheet.accessories.any { it.slot.contains("背中") && it.name.isBlank() }) {
                        sheet.accessories.map { a ->
                            if (a.slot.contains("背中") && a.name.isBlank()) a.copy(name = gear.name, note = "精神効果抵抗+1 [イーヴァル狂闘術]") else a
                        }
                    } else sheet.accessories
                    val newWpn = if (gear.name.contains("巨熊の牙")) {
                        sheet.weapons + WeaponEntry(
                            name = gear.name,
                            usage = "2H",
                            reqStr = 15,
                            hitMod = 0,
                            k = 25,
                            critical = 10,
                            category = "ソード",
                            skillKey = "lvFig",
                            note = "[流派:イーヴァル狂闘術]"
                        )
                    } else sheet.weapons

                    var updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -gear.priceGold,
                        reason = "流派装備〈${gear.name}〉購入（+${gear.honorCost}名誉点）"
                    ).copy(
                        ownedInventory = newInv,
                        accessories = newAcc,
                        weapons = newWpn,
                        honorItems = sheet.honorItems + HonorItemEntry("流派装備：〈${gear.name}〉", gear.honorCost)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🗡 流派装備〈${gear.name}〉を入手しました！", Toast.LENGTH_LONG).show()
                }
            })
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🥋",
            title = "【${school.name}】（${school.origin}）",
            subtitle = "${school.description}\n出典: ${school.detailsRef} ｜ 残名誉点:${sheet.remainingHonorPoints()}点 / 所持金:${sheet.money}G",
            items = actions.map { it.first }.toTypedArray()
        ) { aIdx ->
            actions.getOrNull(aIdx)?.second?.invoke()
        }
    }

    /**
     * 『魔導の学府ユーシズ』〈ボトルドール〉管理・強化・血の絆ダイアログ
     */
    fun showBottleDollDialog(
        ctx: Context,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val cfg = sheet.bottleDollConfig
        val isConjurer = sheet.skillLevel("lvCon") >= 1
        val acquireCost = if (isConjurer) 200 else 300
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        if (!cfg.owned) {
            val modeLabel = if (isConjurer) "操霊魔法習得者による自作（200G）" else "ユーシズ学園工房で購入（300G）"
            actions.add("🧪 〈ボトルドール〉を入手する［$modeLabel］" to {
                if (sheet.money < acquireCost) {
                    Toast.makeText(ctx, "所持金が不足しています（必要:${acquireCost}G / 所持:${sheet.money}G）", Toast.LENGTH_LONG).show()
                } else {
                    val newCfg = cfg.copy(owned = true, level = 1, gachaTokens = 2, mishaTokens = 1)
                    val updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -acquireCost,
                        reason = "〈ボトルドール〉入手（$modeLabel）"
                    ).copy(bottleDollConfig = newCfg)
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🧪 〈ボトルドール〉「${newCfg.name}」(Lv.1) と血の絆を結びました！", Toast.LENGTH_LONG).show()
                }
            })
        } else {
            cfg.nextUpgradeCostGold()?.let { upCost ->
                val nextLv = cfg.level + 1
                actions.add("⬆ Lv.${nextLv} へ強化する（費用:${upCost}G → 効果範囲${nextLv * 10}m・維持費${nextLv * 100}G）" to {
                    if (sheet.money < upCost) {
                        Toast.makeText(ctx, "所持金が不足しています（必要:${upCost}G / 所持:${sheet.money}G）", Toast.LENGTH_LONG).show()
                    } else {
                        val newCfg = cfg.copy(
                            level = nextLv,
                            gachaTokens = (nextLv + 1).coerceAtMost(5),
                            mishaTokens = ((nextLv + 1) / 2).coerceAtLeast(1)
                        )
                        val updated = sheet.withAppendedAssetLog(
                            timestamp = CharacterRepository.nowTimestamp(),
                            source = "自動/ショップ購入",
                            moneyDelta = -upCost,
                            reason = "〈ボトルドール〉Lv.$nextLv 強化"
                        ).copy(bottleDollConfig = newCfg)
                        CharacterRepository.upsert(ctx, updated)
                        onSheetUpdated(updated)
                        Toast.makeText(ctx, "✨ 〈ボトルドール〉「${newCfg.name}」が Lv.$nextLv に成長しました！", Toast.LENGTH_LONG).show()
                    }
                })
            }

            actions.add("💰 シナリオ維持費（Lv.${cfg.level} × 100G ＝ ${cfg.upkeepCostGold()}G）を支払って駒を充填" to {
                val upk = cfg.upkeepCostGold()
                if (sheet.money < upk) {
                    Toast.makeText(ctx, "維持費が不足しています（必要:${upk}G）", Toast.LENGTH_LONG).show()
                } else {
                    val updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -upk,
                        reason = "〈ボトルドール〉Lv.${cfg.level} 維持費精算"
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🧪 維持費 ${upk}G を精算し、ガッチャ／ミィシャ駒を最大充填しました！", Toast.LENGTH_SHORT).show()
                }
            })

            actions.add("✏️ 名前・外見・性格を変更する" to {
                val box = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(ctx, 18), dp(ctx, 12), dp(ctx, 18), dp(ctx, 8))
                }
                val etName = EditText(ctx).apply { setText(cfg.name); hint = "ボトルドールの名前" }
                val etApp = EditText(ctx).apply { setText(cfg.appearance); hint = "外見（例：小妖精風、騎士人形風）" }
                val etPer = EditText(ctx).apply { setText(cfg.personality); hint = "性格（例：献身的、おしゃべり、冷静）" }
                box.addView(etName)
                box.addView(etApp)
                box.addView(etPer)
                AlertDialog.Builder(ctx)
                    .setTitle("🧪 ボトルドール個性設定")
                    .setView(box)
                    .setPositiveButton("保存") { _, _ ->
                        val updated = sheet.copy(
                            bottleDollConfig = cfg.copy(
                                name = etName.text.toString().trim().ifBlank { "ミィ" },
                                appearance = etApp.text.toString().trim().ifBlank { "少女型ホムンクルス" },
                                personality = etPer.text.toString().trim().ifBlank { "献身的" }
                            )
                        )
                        CharacterRepository.upsert(ctx, updated)
                        onSheetUpdated(updated)
                    }
                    .setNegativeButton("キャンセル", null)
                    .show()
            })
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🧪",
            title = "〈ボトルドール〉工房（『魔導の学府ユーシズ』）",
            subtitle = "${cfg.summaryBadge()}\n戦闘中、効果範囲（Lv×10m）内の「血の絆」仲間の補助動作でガッチャ／ミィシャ支援を発動できます。",
            items = actions.map { it.first }.toTypedArray()
        ) { idx ->
            actions.getOrNull(idx)?.second?.invoke()
        }
    }

    /**
     * 『メイガスアーツ』ウォーリーダー名誉加工（戦旗章・盾徽章）＆【クリエイト・アンデッド】リファレンス＋
     * 『アウトロープロファイルブック』冒険者⇔ヴァグランツ転向・Lv5置換特技・ウィークリング弱点隠蔽ダイアログ
     */
    fun showMaAndOpbAdvancedRulesDialog(
        ctx: Context,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        // 1. OPB 冒険者 ⇔ ヴァグランツ転向
        val curRole = if (sheet.isVagrant) "ヴァグランツ（放浪者）" else "ギルド所属冒険者"
        val nextRole = if (sheet.isVagrant) "ギルド所属冒険者" else "ヴァグランツ（放浪者）"
        actions.add("🔄 【OPB転向ルール】現在:$curRole → 『$nextRole』へ転向する" to {
            val newVagrant = !sheet.isVagrant
            val updated = sheet.copy(
                isVagrant = newVagrant,
                allowVagrantFeats = newVagrant || sheet.allowVagrantFeats
            )
            CharacterRepository.upsert(ctx, updated)
            onSheetUpdated(updated)
            val note = if (newVagrant) {
                "ヴァグランツへ転向しました！既習得の戦闘特技は維持され、今後の習得でヴァグランツ戦闘特技（△・●）およびLv5自動習得置換を選択できます。"
            } else {
                "冒険者ギルドに所属（転向）しました！既習得のヴァグランツ特技はそのまま保持され、今後新たに習得する枠から通常冒険者ルールが適用されます。"
            }
            Toast.makeText(ctx, note, Toast.LENGTH_LONG).show()
        })

        // 2. OPB Lv5自動習得置換（●《掠め取り》／《クルードテイク》：スカウト/レンジャー/セージ各Lv5ごとに個別選択可・同名重複不可）
        fun parseLv5Map(raw: String): MutableMap<String, String> {
            val m = mutableMapOf<String, String>()
            val t = raw.trim()
            if (t.isEmpty()) return m
            if (!t.contains(":")) {
                val firstSk = when {
                    sheet.skillLevel("lvSco") >= 5 -> "sco"
                    sheet.skillLevel("lvRan") >= 5 -> "ran"
                    else -> "sag"
                }
                m[firstSk] = t
                return m
            }
            for (part in t.split(",")) {
                val kv = part.split(":")
                if (kv.size == 2 && kv[1].isNotBlank()) m[kv[0].trim()] = kv[1].trim()
            }
            return m
        }
        val curLv5Map = parseLv5Map(sheet.vagrantLv5LootFeat)
        val curLv5Summary = if (curLv5Map.isEmpty()) {
            "標準（トレジャーハント／サバイバビリティ／鋭い目）"
        } else {
            curLv5Map.entries.joinToString("・") { (k, v) ->
                val skJa = when (k) { "sco" -> "スカ5"; "ran" -> "レン5"; else -> "セージ5" }
                val ftJa = if (v == "kasumetori") "●《掠め取り》" else "《クルードテイク》"
                "$skJa→$ftJa"
            }
        }
        actions.add("💰 【OPB Lv5置換】スカウト/レンジャー/セージLv5自動習得の置換設定（現在: $curLv5Summary）" to {
            val skOptions = arrayOf(
                "スカウトLv5（標準：《トレジャーハント》）を置換／戻す",
                "レンジャーLv5（標準：《サバイバビリティ》）を置換／戻す",
                "セージLv5（標準：《鋭い目》）を置換／戻す"
            )
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "💰",
                title = "置換するLv5技能枠を選択（OPB p.132, 135）",
                subtitle = "ヴァグランツは各技能がLv5に達するごとに入れ替えを選択できます（同名特技の重複習得は不可）。",
                items = skOptions
            ) { skIdx ->
                val skKey = when (skIdx) { 0 -> "sco"; 1 -> "ran"; else -> "sag" }
                val otherUsed = curLv5Map.filterKeys { it != skKey }.values.toSet()
                val featOpts = arrayOf(
                    "標準の自動習得特技を維持する",
                    "●《掠め取り》に置換（1H近接クリティカル時に振り足し中断→即座に戦利品相当『大切な物』を獲得。宣言枠消費なし・1R1回）" +
                        if ("kasumetori" in otherUsed) " ※他技能で選択済" else "",
                    "《クルードテイク》に置換（戦闘終了時の戦利品獲得判定を2dではなく『1d×2』で行える）" +
                        if ("crude_take" in otherUsed) " ※他技能で選択済" else ""
                )
                StyledChoiceDialog.show(
                    ctx = ctx,
                    icon = "🦅",
                    title = "置き換え先のヴァグランツ特技を選択",
                    subtitle = "OPB p.135 公式効果",
                    items = featOpts
                ) { pick ->
                    val code = when (pick) { 1 -> "kasumetori"; 2 -> "crude_take"; else -> "" }
                    if (code.isNotEmpty() && code in otherUsed) {
                        Toast.makeText(ctx, "同じヴァグランツ自動習得特技を重複して選ぶことはできません（OPB p.132）", Toast.LENGTH_LONG).show()
                        return@show
                    }
                    if (code.isEmpty()) curLv5Map.remove(skKey) else curLv5Map[skKey] = code
                    val serialized = curLv5Map.entries.joinToString(",") { "${it.key}:${it.value}" }
                    val updated = sheet.copy(
                        vagrantLv5LootFeat = serialized,
                        allowVagrantFeats = if (serialized.isNotEmpty()) true else sheet.allowVagrantFeats
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "Lv5自動習得置換設定を更新しました！", Toast.LENGTH_SHORT).show()
                }
            }
        })

        // 3. OPB ウィークリング［蛮族の身体］弱点隠蔽判定（OPB p.124）
        if (sheet.race.contains("ウィークリング")) {
            actions.add("🎭 【OPB種族】ウィークリング［蛮族の身体］弱点隠蔽判定（戦闘準備: 2d6＋冒険者Lv＋知力B）" to {
                val base = sheet.adventurerLevel() + sheet.intB()
                val d1 = Random.nextInt(1, 7)
                val d2 = Random.nextInt(1, 7)
                val isFumble = (d1 + d2 == 2)
                val total = if (isFumble) 0 else base + d1 + d2
                AlertDialog.Builder(ctx)
                    .setTitle("🎭 ［蛮族の身体］弱点隠蔽判定（OPB p.124）")
                    .setMessage(
                        "判定式（受動側）: 2d6($d1,$d2) + 冒険者Lv(${sheet.adventurerLevel()}) + 知力B(${sheet.intB()}) ⇒ 達成値【$total】" +
                            (if (isFumble) "（1ゾロ自動失敗！）" else "") + "\n\n" +
                            "敵（能動側）の「セージ技能基準値」または「魔法使い系技能の魔力」と比べ合い、同値以上なら隠蔽成功となり、その戦闘中ウィークリングの種族弱点は適用されません！（※戦闘画面でも戦闘開始時に自動判定されます）"
                    )
                    .setPositiveButton("OK", null)
                    .show()
            })
        }

        // 3b. OPB ソレイユ［太陽の再生］日光浴HP回復（10分ごとにHP10点・1日最大60点：OPB p.123）
        if (sheet.race.contains("ソレイユ") && !sheet.race.contains("ナイトメア")) {
            actions.add("☀️ 【OPB種族】ソレイユ［太陽の再生］日光浴（10分ごとにHP+10／1日最大60点）" to {
                val opts = arrayOf("10分日光浴（HP+10）", "30分日光浴（HP+30）", "1時間日光浴（1日上限：HP+60）")
                StyledChoiceDialog.show(
                    ctx = ctx,
                    icon = "☀️",
                    title = "ソレイユ［太陽の再生］（OPB p.123）",
                    subtitle = "日光を10分浴びるごとにHPが10点回復します（1日合計1時間＝60点まで）。",
                    items = opts
                ) { idx ->
                    val heal = when (idx) { 0 -> 10; 1 -> 30; else -> 60 }
                    Toast.makeText(ctx, "☀️ 日光浴によりHPを +${heal}点 回復しました！（最大HP上限まで）", Toast.LENGTH_LONG).show()
                }
            })
        }

        // 3c. OPB アルヴ［吸精］1週間未吸精による衰弱ペナルティ切替（OPB p.118）
        if (sheet.race.contains("アルヴ")) {
            val starved = sheet.statusEffectNote.contains("[吸精飢餓]")
            actions.add("🦇 【OPB種族】アルヴ［吸精］1週間未吸精の衰弱状態（現在: ${if (starved) "衰弱中[全判定-4]" else "正常"}）" to {
                val nextNote = if (starved) {
                    sheet.statusEffectNote.replace("[吸精飢餓]@命中-4@回避-4@魔力-4@生命抵抗-4@精神抵抗-4", "").replace("[吸精飢餓]", "").trim()
                } else {
                    (sheet.statusEffectNote + " [吸精飢餓]@命中-4@回避-4@魔力-4@生命抵抗-4@精神抵抗-4").trim()
                }
                val updated = sheet.copy(statusEffectNote = nextNote)
                CharacterRepository.upsert(ctx, updated)
                onSheetUpdated(updated)
                val msg = if (!starved) "⚠ 1週間未吸精の衰弱（全行為判定-4・HP/MP回復不可）を適用しました" else "🦇 吸精により衰弱状態を解除しました！"
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            })
        }

        // 4. MA 妖精魔法 契約パターン（4系統／3系統／全6系統）永続保存
        if (sheet.skillLevel("lvFai") >= 1) {
            actions.add("🧚 【MA妖精契約】フェアリーテイマー契約パターン設定（現在: ${sheet.fairyContractPattern}）" to {
                val modes = arrayOf(
                    "4系統（標準：4属性契約・技能Lvと同ランクまで行使可）",
                    "3系統（MA専門特化：3属性に絞る代わりに高ランク属性妖精魔法を早期行使！）",
                    "全系統（MA全6属性契約：全6属性＋特殊妖精魔法［カオス系］を行使可能！）"
                )
                StyledChoiceDialog.show(
                    ctx = ctx,
                    icon = "🧚",
                    title = "妖精との契約パターン選択（メイガスアーツ p.128）",
                    subtitle = "キャラクターシートに永続保存され、戦闘画面の妖精魔法リストに自動反映されます。",
                    items = modes
                ) { mIdx ->
                    val mode = when (mIdx) {
                        1 -> "3系統"
                        2 -> "全系統"
                        else -> "4系統"
                    }
                    val updated = sheet.copy(fairyContractPattern = mode)
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🧚 妖精契約パターンを「$mode」に設定しました！", Toast.LENGTH_SHORT).show()
                }
            })
        }

        // 5. MA ウォーリーダー指揮範囲 ＆ 個人専用名誉加工〈戦旗章〉〈盾徽章〉
        if (sheet.skillLevel("lvWar") >= 1) {
            val (cmdRankLbl, cmdMeters) = sheet.warleaderCommandRangeMeters()
            actions.add("🚩 【MA軍師指揮範囲】現在の指揮範囲: 半径 ${cmdMeters}m（$cmdRankLbl / 先制:${if (sheet.isUsingTacticianInitiative()) "軍師の知略[Lv+知B+1]" else "通常[Lv+敏B]"}）" to {
                AlertDialog.Builder(ctx)
                    .setTitle("🚩 ウォーリーダー指揮範囲表（メイガスアーツ p.20, 23）")
                    .setMessage(
                        "現在の適用ランク: $cmdRankLbl → 指揮範囲【半径 ${cmdMeters}m】\n\n" +
                            "・ランクなし : 半径 5m\n" +
                            "・ダガー(50点〜) : 半径 10m\n" +
                            "・レイピア(100点〜) : 半径 20m\n" +
                            "・ブロードソード(200点〜) : 半径 30m\n" +
                            "・フランベルジュ(500点〜) : 半径 40m\n" +
                            "・センチネル(1000点〜) : 半径 50m\n" +
                            "・ハイペリオン(2000点〜) : 半径 100m\n" +
                            "・始まりの剣(5000点〜) : 半径 200m（★1つごとに+100m）\n\n" +
                            "※〈戦旗章〉加工スピア装備時は指揮範囲ランクが1段階上昇し、3〜5ランク鼓咆が味方2体以上に適用中は主動作「戦旗鼓舞」で陣気+1を得られます。"
                    )
                    .setPositiveButton("閉じる", null)
                    .show()
            })
            actions.add("🚩 【MA軍師加工】スピアに〈戦旗章〉を加工する（2,000G ＋ 30名誉点 → 指揮範囲+1＆戦旗鼓舞解禁）" to {
                val spIdx = sheet.weapons.indexOfFirst { it.category == "スピア" && !it.note.contains("戦旗章") }
                if (spIdx < 0) {
                    Toast.makeText(ctx, "未加工の〈スピア〉を装備していません", Toast.LENGTH_LONG).show()
                } else if (sheet.money < 2000 || sheet.remainingHonorPoints() < 30) {
                    Toast.makeText(ctx, "資金（2,000G）または残名誉点（30点）が不足しています", Toast.LENGTH_LONG).show()
                } else {
                    val wList = sheet.weapons.toMutableList()
                    val w = wList[spIdx]
                    wList[spIdx] = w.copy(note = listOf(w.note.trim(), "[戦旗章:軍師徽章兼用]").filter { it.isNotBlank() }.joinToString(" "))
                    val updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -2000,
                        reason = "〈戦旗章〉加工（${w.name}・+30名誉点）"
                    ).copy(
                        weapons = wList,
                        honorItems = sheet.honorItems + HonorItemEntry("軍師専用加工：〈戦旗章〉（${w.name}）", 30)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🚩 「${w.name}」に〈戦旗章〉を施しました！", Toast.LENGTH_LONG).show()
                }
            })
            actions.add("🛡 【MA軍師加工】盾に〈盾徽章〉を加工する（1,000G ＋ 20名誉点 → 盾が軍師徽章を兼ねる）" to {
                val shIdx = sheet.armors.indexOfFirst { it.category == "盾" && it.name.isNotBlank() && !it.note.contains("盾徽章") }
                if (shIdx < 0) {
                    Toast.makeText(ctx, "未加工の〈盾〉を装備していません", Toast.LENGTH_LONG).show()
                } else if (sheet.money < 1000 || sheet.remainingHonorPoints() < 20) {
                    Toast.makeText(ctx, "資金（1,000G）または残名誉点（20点）が不足しています", Toast.LENGTH_LONG).show()
                } else {
                    val aList = sheet.armors.toMutableList()
                    val a = aList[shIdx]
                    aList[shIdx] = a.copy(note = listOf(a.note.trim(), "[盾徽章:軍師徽章兼用]").filter { it.isNotBlank() }.joinToString(" "))
                    val updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -1000,
                        reason = "〈盾徽章〉加工（${a.name}・+20名誉点）"
                    ).copy(
                        armors = aList,
                        honorItems = sheet.honorItems + HonorItemEntry("軍師専用加工：〈盾徽章〉（${a.name}）", 20)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🛡 「${a.name}」に〈盾徽章〉を施しました！", Toast.LENGTH_LONG).show()
                }
            })
        }

        // 6. MA 深智魔法 ＆ クリエイト・アンデッド確認
        val sorLv = sheet.skillLevel("lvSor")
        val conLv = sheet.skillLevel("lvCon")
        if (sorLv >= 1 || conLv >= 1) {
            val deepLv = minOf(sorLv, conLv)
            val deepPow = if (deepLv > 0) maxOf(sorLv, conLv) + sheet.intB() else 0
            actions.add("🔮 【MA深智魔法＆操霊】深智魔法ステータス確認（現在: 行使Lv.$deepLv / 魔力$deepPow）＆【クリエイト・アンデッド】案内" to {
                AlertDialog.Builder(ctx)
                    .setTitle("🔮 メイガスアーツ魔術ステータス")
                    .setMessage(
                        "■ 深智魔法（ソーサラー＆コンジャラー双方習得で自動解禁）\n" +
                            "・ソーサラー Lv.$sorLv ／ コンジャラー Lv.$conLv\n" +
                            "・使用可能な深智魔法レベル: Lv.$deepLv（低い方の技能Lv）\n" +
                            "・深智魔法の魔力: $deepPow（高い方の技能Lv ＋ 知力B ${sheet.intB()}）\n" +
                            "※《MP軽減／**》は深智魔法には適用されません（MA p.86）。\n\n" +
                    "■ 【クリエイト・アンデッド】運用メモ\n" +
                        "・キャラクターシートの「騎獣・ゴーレム・従者」タブから全9種（スケルトンLv3/MP4〜ロトンビーストLv13/MP44）を作成・同行設定すると、戦闘開始時に自動展開されます（戦闘中の深智魔法【インスタント・アンデッド】召喚にも対応）。"
                    )
                    .setPositiveButton("閉じる", null)
                    .show()
            })
        }

        // 7. MA 小魔法（モデストマジック：全19種）一覧・日常行使（MA p.145-149）
        val hasAnyMagicSkill = CharacterSheet.MAGIC_SKILL_KEYS.any { sheet.skillLevel(it) >= 1 }
        if (hasAnyMagicSkill) {
            actions.add("✨ 【MA小魔法】モデストマジック（全19種）確認・日常行使（MA p.145-149）" to {
                showModestMagicDialog(ctx, sheet)
            })
        }

        // 8. MA アルケミスト戦利品 →〈粗製のマテリアルカード〉変換器（MA p.175）
        if (sheet.skillLevel("lvAlc") >= 1) {
            actions.add("🃏 【MA賦術】戦利品を〈粗製のマテリアルカード〉へ変換する（MA p.175）" to {
                showCoarseMaterialCardConverterDialog(ctx, sheet, onSheetUpdated)
            })
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "📘",
            title = "MA・OPB・BM 拡張ルールメニュー（${sheet.characterName}）",
            subtitle = "転向・Lv5特技置換・妖精契約・軍師名誉加工・ボトルドール・流派などを管理します。",
            items = (actions.map { it.first } + listOf(
                "🥋 流派・秘伝ワークショップを開く",
                "🧪 〈ボトルドール〉工房を開く"
            )).toTypedArray()
        ) { idx ->
            when {
                idx < actions.size -> actions[idx].second.invoke()
                idx == actions.size -> showMartialSchoolWorkshopDialog(ctx, Sw25Database.getInstance(ctx), sheet, onSheetUpdated)
                else -> showBottleDollDialog(ctx, sheet, onSheetUpdated)
            }
        }
    }

    /**
     * メイガスアーツ p.145-149 小魔法（モデストマジック）全19種一覧・習得チェックダイアログ
     */
    private fun showModestMagicDialog(ctx: Context, sheet: CharacterSheet) {
        val db = Sw25Database.getInstance(ctx)
        val cantrips = db.searchMagics("小魔法", false).filter { it.magicGroup == "cantrips" || it.skillCategory == "小魔法" }
        if (cantrips.isEmpty()) {
            Toast.makeText(ctx, "小魔法データが見つかりません", Toast.LENGTH_SHORT).show()
            return
        }
        val sor = sheet.skillLevel("lvSor")
        val con = sheet.skillLevel("lvCon")
        val pri = sheet.skillLevel("lvPri")
        val mag = sheet.skillLevel("lvMag")
        val fai = sheet.skillLevel("lvFai")
        val dru = sheet.skillLevel("lvDru")
        val dem = sheet.skillLevel("lvDem")

        fun isCastable(m: com.example.sw25floating.data.MasterMagic): Pair<Boolean, String> {
            val id = m.id
            return when {
                id.contains("真語魔法") -> (sor >= m.level) to "真語Lv.${m.level}"
                id.contains("操霊魔法") -> (con >= m.level) to "操霊Lv.${m.level}"
                id.contains("基本神聖魔法") -> (pri >= m.level) to "神聖Lv.${m.level}"
                id.contains("魔動機術") -> (mag >= m.level) to "魔動機Lv.${m.level}"
                id.contains("属性妖精魔法") -> {
                    val attr = Regex("\\(([^)]+)\\)").find(id)?.groupValues?.getOrNull(1) ?: "妖精"
                    (fai >= m.level) to "妖精($attr)Rank${m.level}"
                }
                id.contains("森羅魔法") -> (dru >= m.level) to "森羅Lv.${m.level}"
                id.contains("召異魔法") -> (dem >= m.level) to "召異Lv.${m.level}"
                else -> true to "Lv.${m.level}"
            }
        }

        val sorted = cantrips.sortedByDescending { isCastable(it).first }
        val labels = sorted.map { m ->
            val (ok, reqStr) = isCastable(m)
            val mark = if (ok) "✅行使可" else "🔒未習得"
            "$mark【${m.name}】($reqStr / MP${m.mpCost ?: 1})\n  ${m.summary}"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "✨",
            title = "小魔法（モデストマジック）全${sorted.size}種（MA p.145-149）",
            subtitle = "対応する魔法技能レベル（妖精魔法は契約属性ランク）を満たすと自動習得され、日常場面で行使できます。",
            items = labels
        ) { which ->
            val m = sorted[which]
            val (ok, reqStr) = isCastable(m)
            AlertDialog.Builder(ctx)
                .setTitle("✨ 小魔法【${m.name}】（$reqStr）")
                .setMessage(
                    "消費MP: ${m.mpCost ?: 1} ／ 対象: ${m.target} ／ 射程/形状: ${m.rangeShape}\n" +
                        "時間: ${m.duration} ／ 抵抗: ${m.resistance}\n" +
                        "状態: ${if (ok) "✅ 現在の技能レベルで行使可能" else "🔒 $reqStr 以上が必要"}\n\n" +
                        m.description
                )
                .setPositiveButton("閉じる", null)
                .show()
        }
    }

    /**
     * メイガスアーツ p.175 アルケミストの戦利品 →〈粗製のマテリアルカード〉変換ダイアログ
     */
    private fun showCoarseMaterialCardConverterDialog(
        ctx: Context,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val tiers = arrayOf(
            "10〜99G の戦利品1つ → 〈粗製のマテリアルカード（Bランク）〉1枚",
            "100〜999G の戦利品1つ → 〈粗製のマテリアルカード（Aランク）〉1枚",
            "1,000〜9,999G の戦利品1つ → 〈粗製のマテリアルカード（Sランク）〉1枚",
            "10,000G以上 の戦利品1つ → 〈粗製のマテリアルカード（SSランク）〉1枚"
        )
        val ranks = arrayOf("B", "A", "S", "SS")
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🃏",
            title = "戦利品 →〈粗製のマテリアルカード〉変換（MA p.175）",
            subtitle = "換金前の戦利品1つを消費して任意の色の粗製カード1枚に変換します（賦術で使用可・売却不可）。",
            items = tiers
        ) { rIdx ->
            val rank = ranks[rIdx]
            val colors = arrayOf("赤", "緑", "黒", "白", "金")
            val colorLabels = colors.map { c -> "〈粗製のマテリアルカード【$c・$rank】〉を作成する" }.toTypedArray()
            StyledChoiceDialog.show(
                ctx = ctx,
                icon = "🎨",
                title = "変換するカードの色を選択（${rank}ランク）",
                subtitle = "戦利品の色や種類を問わず、アルケミストが望む色に変換できます（MA p.175）。",
                items = colorLabels
            ) { cIdx ->
                val color = colors[cIdx]
                val cardName = "粗製のマテリアルカード【$color・$rank】"
                val invList = sheet.ownedInventory.toMutableList()
                val exIdx = invList.indexOfFirst { it.name == cardName }
                if (exIdx >= 0) {
                    val cur = invList[exIdx]
                    invList[exIdx] = cur.copy(quantity = cur.quantity + 1)
                } else {
                    invList.add(
                        OwnedItemEntry(
                            itemId = "gear_ma_coarse_matcard_${color}_${rank}",
                            name = cardName,
                            kind = "skill_item",
                            subCategory = "粗製マテリアルカード(売却不可)",
                            unitPrice = 0,
                            quantity = 1
                        )
                    )
                }
                val updated = sheet.withAppendedAssetLog(
                    timestamp = CharacterRepository.nowTimestamp(),
                    source = "自動/賦術変換",
                    moneyDelta = 0,
                    reason = "戦利品1つを〈$cardName〉に変換（MA p.175）"
                ).copy(ownedInventory = invList)
                CharacterRepository.upsert(ctx, updated)
                onSheetUpdated(updated)
                Toast.makeText(ctx, "🃏 〈$cardName〉×1 を所持品に追加しました！", Toast.LENGTH_LONG).show()
            }
        }
    }
}
