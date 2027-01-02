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
        val detailsRef: String,
        val explicitRegionIds: Set<String> = emptySet()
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
            if (explicitRegionIds.isNotEmpty()) {
                put("region_ids", JSONArray().apply { explicitRegionIds.forEach { put(it) } })
            }
        }

        companion object {
            fun fromJson(o: JSONObject, defaultPackId: String = "core_bm"): MartialSchoolSpec {
                val itemArr = o.optJSONArray("items") ?: JSONArray()
                val secArr = o.optJSONArray("secrets") ?: JSONArray()
                val regArr = o.optJSONArray("region_ids") ?: JSONArray()
                val regSet = (0 until regArr.length())
                    .mapNotNull { regArr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
                    .toSet()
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
                    detailsRef = o.optString("details_ref", "BM / サプリメント"),
                    explicitRegionIds = regSet
                )
            }
        }
    }

    /**
     * 各流派・秘伝・流派専用装備の伝授地域マッピング（それぞれの本拠地・道場設置地域に滞在中のみ入門・秘伝習得・専用装備入手が可能）
     */
    val SCHOOL_HOME_REGIONS: Map<String, Set<String>> = mapOf(
        // 『魔導の学府ユーシズ』学園流派
        "yushiz_seven_colored_mana" to setOf("bullight_yushiz"),
        // 『バトルマスタリー』アルフレイム大陸発祥10流派
        "ieval_berserk_art" to setOf("dorden_gokelburg"),
        "mihau_flowing_circle" to setOf("kolgana_oksushilda", "kolgana_abyss_wall"),
        "kaslot_iron_sand_fist" to setOf("bullight_jiniasta", "bullight_rajaha"),
        "makajahat_pro_grappling" to setOf("bullight_makajahat"),
        "narzalant_soft_shield" to setOf("ursila_suhbar"),
        "arst_power_archery" to setOf("randorl_halshika"),
        "hiadem_mana_flow_blade" to setOf("randorl_halshika"),
        "morgananshin_tactical_magic" to setOf("kolgana_oksushilda", "kolgana_vice_city"),
        "daikehorn_twin_spirit_ice" to setOf("bullight_dikehorn"),
        "suhorten_mounted_combat" to setOf("aurelm_caravan_camp", "ursila_eyutolgo"),
        // 『バトルマスタリー』大陸伝来・特定地域支部8流派
        "ardrian_ancient_martial_melkiano" to setOf("bullight_sandkia", "bullight_granzale"),
        "elelena_illusion_cloth" to setOf("dorden_orfeed", "bullight_harves"),
        "feilasten_vind_dual_blade" to setOf("dorden_arshonia"),
        "quelan_dark_archery" to setOf("ursila_sebrey", "dorden_fresia"),
        "valt_battlefield_sword" to setOf("kolgana_guild_hq", "kolgana_kurzholm"),
        "gaon_peerless_beast_throw" to setOf("dorden_magnoa", "aurelm_zelgafort"),
        "paladin_logan_iron_wall" to setOf("ursila_ulvadur", "dorden_kingsfall"),
        "kuhaiken_mighty_dragon_riding" to setOf("ursila_cyrekode", "dorden_hisdule"),
        // 『ブルライト博物誌』追加6流派
        "kilgary_dual_blade_dance" to setOf("bullight_rajaha"),
        "estelle_pole_dance" to setOf("bullight_jiniasta", "bullight_makajahat"),
        "nainerga_harpoon_lore" to setOf("bullight_harves"),
        "carcass_gun_play" to setOf("bullight_carcass"),
        "anti_abyss_inversion_divine" to setOf("bullight_abyss_church", "bullight_harves", "bullight_mirage", "bullight_makajahat"),
        "yushiz_demon_shadow_optics" to setOf("bullight_yushiz")
    )

    fun homeRegionIdsForSchool(school: MartialSchoolSpec): Set<String> {
        if (school.explicitRegionIds.isNotEmpty()) return school.explicitRegionIds
        SCHOOL_HOME_REGIONS[school.id]?.let { return it }
        return setOf("kolgana_guild_hq")
    }

    fun isSchoolAvailableInRegion(school: MartialSchoolSpec, regionId: String): Boolean {
        val cleanReg = Sw25Database.LEGACY_REGION_ALIASES[regionId] ?: regionId
        return cleanReg in homeRegionIdsForSchool(school)
    }

    fun hasBuiltInSchoolInRegion(regionId: String): Boolean {
        val cleanReg = Sw25Database.LEGACY_REGION_ALIASES[regionId] ?: regionId
        return SCHOOL_HOME_REGIONS.values.any { cleanReg in it }
    }

    fun builtInSchoolNamesForRegion(regionId: String): List<String> {
        val cleanReg = Sw25Database.LEGACY_REGION_ALIASES[regionId] ?: regionId
        val names = mapOf(
            "yushiz_seven_colored_mana" to "『七色のマナ』特別魔法行使学",
            "ieval_berserk_art" to "イーヴァル狂闘術",
            "mihau_flowing_circle" to "ミハウ式流円闘技",
            "kaslot_iron_sand_fist" to "カスロット豪砂拳・バタス派",
            "makajahat_pro_grappling" to "マカジャハット・プロ・グラップリング",
            "narzalant_soft_shield" to "ナルザラント柔盾活用術",
            "arst_power_archery" to "アースト強射術",
            "hiadem_mana_flow_blade" to "ヒアデム魔力流転操撃",
            "morgananshin_tactical_magic" to "古モルガナンシン王国式戦域魔導術",
            "daikehorn_twin_spirit_ice" to "ダイケホーン双霊氷法",
            "suhorten_mounted_combat" to "スホルテン騎乗戦技",
            "ardrian_ancient_martial_melkiano" to "アードリアン流古武道",
            "elelena_illusion_cloth" to "エルエレナ惑乱操布術",
            "feilasten_vind_dual_blade" to "ファイラステン古流ヴィンド派",
            "quelan_dark_archery" to "クウェラン闇弓術改式",
            "valt_battlefield_sword" to "ヴァルト式戦場剣殺法",
            "gaon_peerless_beast_throw" to "ガオン無双獣投術",
            "paladin_logan_iron_wall" to "聖戦士ローガン鉄壁の型",
            "kuhaiken_mighty_dragon_riding" to "クーハイケン強竜乗法",
            "kilgary_dual_blade_dance" to "キルガリー双刃戦舞闘技",
            "estelle_pole_dance" to "エステル式ポール舞闘術",
            "nainerga_harpoon_lore" to "銛王ナイネルガの伝承",
            "carcass_gun_play" to "死骸銃遊戯",
            "anti_abyss_inversion_divine" to "対奈落教会議・奈落反転神術",
            "yushiz_demon_shadow_optics" to "『七色のマナ』式召異魔法術・魔使影光学理論"
        )
        return SCHOOL_HOME_REGIONS.filterValues { cleanReg in it }.keys.mapNotNull { names[it] }
    }

    fun schoolsAvailableInRegion(db: Sw25Database, regionId: String): List<MartialSchoolSpec> =
        loadAllSchools(db).filter { isSchoolAvailableInRegion(it, regionId) }

    fun isSchoolIdAvailableInRegion(db: Sw25Database, schoolId: String, regionId: String): Boolean {
        if (schoolId.isBlank()) return true
        val cleanReg = db.resolveCanonicalRegionId(regionId)
        SCHOOL_HOME_REGIONS[schoolId]?.let { return cleanReg in it }
        val found = loadAllSchools(db).firstOrNull { it.id == schoolId } ?: return false
        return isSchoolAvailableInRegion(found, cleanReg)
    }

    fun isEnrolledInSchoolId(db: Sw25Database, sheet: CharacterSheet, schoolId: String): Boolean {
        if (schoolId.isBlank()) return true
        val sc = loadAllSchools(db).firstOrNull { it.id == schoolId } ?: return false
        return isEnrolledInSchool(sheet, sc)
    }

    fun schoolNameForId(db: Sw25Database, schoolId: String): String =
        loadAllSchools(db).firstOrNull { it.id == schoolId }?.name ?: schoolId

    fun formatSchoolHomeRegionsLabel(db: Sw25Database, school: MartialSchoolSpec): String {
        val regMap = db.loadWorldRegions().associateBy { it.id }
        val ids = homeRegionIdsForSchool(school)
        val names = ids.map { id -> regMap[id]?.name?.substringBefore("（") ?: id }
        return names.joinToString(" ／ ").ifBlank { school.origin }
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
    // 3. 『魔導の学府ユーシズ』〈ボトルドール〉完全データモデル＆シート盤面エンジン（p.94-101, PDF p.138）
    // =========================================================================
    data class BottleDollCellEffect(
        val x: Int,
        val y: Int,
        val label: String,
        val dmgUp: Int = 0,          // ↑1..↑3（主および血の絆対象の与物理・魔法ダメージ上昇）
        val healReceivedUp: Int = 0, // ♥1..♥3（主および血の絆対象の被HP回復量増加）
        val starSlot: Int = 0,       // ★1..★4（登録セリフ発話マス）
        val specialHealKey: String = "", // "MP5_ALL" | "MP10_ONE" | "HP20_ONE" | "HP10_ALL" | "MP10_ALL" | "MP15_ONE" | "HP30_ONE" | "HP15_ALL"
        val isBust: Boolean = false
    )

    object BottleDollRules {
        val APPEARANCES_1D6 = listOf(
            "人間風ホムンクルス",
            "エルフ風ホムンクルス",
            "タビット／小動物風",
            "ルーンフォーク／騎士人形風",
            "メリア／小妖精風",
            "ナイトメア／竜人風"
        )
        val GENDERS_1D6 = listOf("女性型", "女性型", "男性型", "男性型", "中性的・無性別", "任意の性別")
        val PERSONALITIES_1D6 = listOf(
            "献身的・健気",
            "元気・おしゃべり",
            "冷静・毒舌",
            "臆病・甘えん坊",
            "誇り高い・騎士道",
            "マイペース・不思議"
        )

        fun craftPriceForLevel(lv: Int): Int = when (lv.coerceIn(1, 4)) {
            1 -> 200; 2 -> 300; 3 -> 500; else -> 1000
        }
        fun buyPriceForLevel(lv: Int): Int = when (lv.coerceIn(1, 4)) {
            1 -> 300; 2 -> 500; 3 -> 800; else -> 1500
        }
        fun upkeepForLevel(lv: Int): Int = lv.coerceIn(1, 4) * 100

        /**
         * PDF p.138 公式ボトルドールシート完全準拠セル解決
         * - Lv1 / Lv2: 1次元シート（x=0, y=-3..+3; |y|>=4 で BUST）
         * - Lv3 / Lv4: 2次元シート（内周 x=-2..+2, y=-3..+3 ＋ 外周回復マス8箇所; それより外側は BUST）
         */
        fun resolveCell(level: Int, x: Int, y: Int): BottleDollCellEffect {
            val lv = level.coerceIn(1, 4)
            if (lv <= 2) {
                if (x != 0 || y >= 4 || y <= -4) {
                    return BottleDollCellEffect(x, y, "💥バスト！", isBust = true)
                }
                val topDmg = if (lv == 2) 2 else 1
                val botHeal = if (lv == 2) 2 else 1
                return when (y) {
                    3 -> BottleDollCellEffect(0, 3, "↑$topDmg", dmgUp = topDmg)
                    2 -> BottleDollCellEffect(0, 2, "★1 / ↑1", dmgUp = 1, starSlot = 1)
                    1 -> BottleDollCellEffect(0, 1, "0")
                    0 -> BottleDollCellEffect(0, 0, "start(0)")
                    -1 -> BottleDollCellEffect(0, -1, "0")
                    -2 -> BottleDollCellEffect(0, -2, "★2 / ♥1", healReceivedUp = 1, starSlot = 2)
                    -3 -> BottleDollCellEffect(0, -3, "♥$botHeal", healReceivedUp = botHeal)
                    else -> BottleDollCellEffect(0, y, "💥バスト！", isBust = true)
                }
            }

            // Lv3 & Lv4 Outer Special Heal Cells (1/scenario each)
            val isLv4 = (lv == 4)
            if ((x == -1 && y == 4) || (x == -3 && y == 3) || (x == -2 && y == 3)) {
                val h = if (isLv4 || y == 4) 2 else 1
                val key = if (isLv4) "MP10_ALL" else "MP5_ALL"
                val txt = if (isLv4) "MP10回復(全員)+♥2" else "MP5回復(全員)+♥$h"
                return BottleDollCellEffect(x, y, txt, healReceivedUp = h, specialHealKey = key)
            }
            if ((x == 1 && y == 4) || (x == 3 && y == 3) || (x == 2 && y == 3)) {
                val u = if (isLv4) 3 else 2
                val key = if (isLv4) "MP15_ONE" else "MP10_ONE"
                val txt = if (isLv4) "MP15回復(1体)+↑3" else "MP10回復(1体)+↑2"
                return BottleDollCellEffect(x, y, txt, dmgUp = u, specialHealKey = key)
            }
            if ((x == -1 && y == -4) || (x == -3 && y == -3) || (x == -2 && y == -3)) {
                val h = if (isLv4) 3 else 2
                val key = if (isLv4) "HP30_ONE" else "HP20_ONE"
                val txt = if (isLv4) "HP30回復(1体)+♥3" else "HP20回復(1体)+♥2"
                return BottleDollCellEffect(x, y, txt, healReceivedUp = h, specialHealKey = key)
            }
            if ((x == 1 && y == -4) || (x == 3 && y == -3) || (x == 2 && y == -3)) {
                val h = if (isLv4) (if (y == -4) 3 else 2) else (if (y == -4) 2 else 1)
                val key = if (isLv4) "HP15_ALL" else "HP10_ALL"
                val txt = if (isLv4) "HP15回復(全員)+♥$h" else "HP10回復(全員)+♥$h"
                return BottleDollCellEffect(x, y, txt, healReceivedUp = h, specialHealKey = key)
            }

            // Outside inner 5x7 board -> BUST
            if (x !in -2..2 || y !in -3..3) {
                return BottleDollCellEffect(x, y, "💥バスト！", isBust = true)
            }

            if (!isLv4) {
                // Lv3 Inner Grid (PDF p.138 Upper-Right)
                return when (y) {
                    3 -> when (x) {
                        -1 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        0, 1 -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                        else -> BottleDollCellEffect(x, y, "0")
                    }
                    2 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "0")
                        -1 -> BottleDollCellEffect(x, y, "★2 / ↑1♥1", dmgUp = 1, healReceivedUp = 1, starSlot = 2)
                        0 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        1 -> BottleDollCellEffect(x, y, "★1 / ↑2", dmgUp = 2, starSlot = 1)
                        else -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                    }
                    1 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        -1 -> BottleDollCellEffect(x, y, "0")
                        0, 1 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        else -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                    }
                    0 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        -1 -> BottleDollCellEffect(x, y, "0")
                        0 -> BottleDollCellEffect(x, y, "start(0)")
                        1 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        else -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                    }
                    -1 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥2", healReceivedUp = 2)
                        -1 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        0, 1 -> BottleDollCellEffect(x, y, "0")
                        else -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                    }
                    -2 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥2", healReceivedUp = 2)
                        -1 -> BottleDollCellEffect(x, y, "★3 / ♥2", healReceivedUp = 2, starSlot = 3)
                        0 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        1 -> BottleDollCellEffect(x, y, "★4 / ↑1♥1", dmgUp = 1, healReceivedUp = 1, starSlot = 4)
                        else -> BottleDollCellEffect(x, y, "0")
                    }
                    else -> when (x) { // y == -3
                        -1, 0 -> BottleDollCellEffect(x, y, "♥2", healReceivedUp = 2)
                        1 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        else -> BottleDollCellEffect(x, y, "0")
                    }
                }
            } else {
                // Lv4 Inner Grid (PDF p.138 Lower-Right)
                return when (y) {
                    3 -> when (x) {
                        -1 -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                        0, 1 -> BottleDollCellEffect(x, y, "↑3", dmgUp = 3)
                        else -> BottleDollCellEffect(x, y, "0")
                    }
                    2 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        -1 -> BottleDollCellEffect(x, y, "★2 / ↑1♥1", dmgUp = 1, healReceivedUp = 1, starSlot = 2)
                        0 -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                        1 -> BottleDollCellEffect(x, y, "★1 / ↑3", dmgUp = 3, starSlot = 1)
                        else -> BottleDollCellEffect(x, y, "↑3", dmgUp = 3)
                    }
                    1 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        -1 -> BottleDollCellEffect(x, y, "0")
                        0 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        1 -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                        else -> BottleDollCellEffect(x, y, "↑3", dmgUp = 3)
                    }
                    0 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        -1 -> BottleDollCellEffect(x, y, "0")
                        0 -> BottleDollCellEffect(x, y, "start(0)")
                        1 -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                        else -> BottleDollCellEffect(x, y, "↑2", dmgUp = 2)
                    }
                    -1 -> when (x) {
                        -2, -1 -> BottleDollCellEffect(x, y, "♥2", healReceivedUp = 2)
                        0 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        1 -> BottleDollCellEffect(x, y, "0")
                        else -> BottleDollCellEffect(x, y, "↑1", dmgUp = 1)
                    }
                    -2 -> when (x) {
                        -2 -> BottleDollCellEffect(x, y, "♥3", healReceivedUp = 3)
                        -1 -> BottleDollCellEffect(x, y, "★3 / ♥3", healReceivedUp = 3, starSlot = 3)
                        0 -> BottleDollCellEffect(x, y, "♥2", healReceivedUp = 2)
                        1 -> BottleDollCellEffect(x, y, "★4 / ↑1♥1", dmgUp = 1, healReceivedUp = 1, starSlot = 4)
                        else -> BottleDollCellEffect(x, y, "0")
                    }
                    else -> when (x) { // y == -3
                        -1, 0 -> BottleDollCellEffect(x, y, "♥3", healReceivedUp = 3)
                        1 -> BottleDollCellEffect(x, y, "♥1", healReceivedUp = 1)
                        else -> BottleDollCellEffect(x, y, "0")
                    }
                }
            }
        }

        fun describeBustOutcome(d6: Int): String = when (d6.coerceIn(1, 6)) {
            1 -> "1：瓶の中で目を回す（スタートへ戻り、この戦闘中はボーナス停止）"
            2 -> "2：魔力逆流！（主に確定ダメージ3点＋スタートへ戻る）"
            3 -> "3：すねて背を向ける（残メンタルポイントが0になりスタートへ戻る）"
            4 -> "4：暴走応援！（1R味方全員の物魔ダメージ+2の後、スタートへ戻り戦闘中停止）"
            5 -> "5：癒やしの雫！（主のHPを5点回復した後、スタートへ戻り戦闘中停止）"
            else -> "6：気合で踏みとどまる！（スタートマスへ戻り、そのまま稼働継続！）"
        }

        fun describeDoubleBustOutcome(d6: Int): String = when (d6.coerceIn(1, 6)) {
            1 -> "1：レベルダウン！（ボトルドールのLvが1低下［Lv1時は瓶損傷・修理100G］し休眠）"
            2, 3, 4 -> "${d6}：オールダウン！（このシナリオ終了まで完全に休眠し全効果を失う）"
            else -> "${d6}：奇跡のリセット！（メンタルポイント0でスタートマスへ復帰し稼働継続！）"
        }
    }

    data class CharacterBottleDollConfig(
        val owned: Boolean = false,
        val name: String = "ミィ",
        val level: Int = 1, // 1..4
        val appearance: String = "人間風ホムンクルス",
        val gender: String = "女性型",
        val personality: String = "献身的・健気",
        val gachaTokens: Int = 2,
        val mishaTokens: Int = 1,
        val gachaNum1: Int = 7,   // 7..12（判定成功時に移動）
        val mishaNum1: Int = 6,   // 2..6（成否不問で移動）
        val gachaNum2: Int = 8,   // Lv3〜4用（gachaNum1と別値）
        val mishaNum2: Int = 5,   // Lv3〜4用（mishaNum1と別値）
        val mentalPoints: Int = 1, // 最大=level（1点消費で移動キャンセル）
        val posX: Int = 0,
        val posY: Int = 0,
        val bustCountInSession: Int = 0,
        val experiencedBustForGrowth: Boolean = false,
        val starQuote1: String = "やったね、この調子で行こう！",
        val starQuote2: String = "無理しないで、わたしが守るよ！",
        val starQuote3: String = "傷はわたしが癒やしてあげる！",
        val starQuote4: String = "攻めも守りもバッチリだよ！",
        val bloodBondPartyActive: Boolean = true
    ) {
        fun rangeMeters(): Int = level.coerceIn(1, 4) * 10
        fun upkeepCostGold(): Int = BottleDollRules.upkeepForLevel(level)
        fun nextUpgradeCostGold(isConjurer: Boolean = false): Int? {
            if (level >= 4) return null
            val nextLv = level + 1
            return if (isConjurer) BottleDollRules.craftPriceForLevel(nextLv)
            else BottleDollRules.buyPriceForLevel(nextLv)
        }

        fun currentCell(): BottleDollCellEffect = BottleDollRules.resolveCell(level, posX, posY)

        fun quoteForStar(slot: Int): String = when (slot) {
            1 -> starQuote1
            2 -> starQuote2
            3 -> starQuote3
            4 -> starQuote4
            else -> ""
        }

        fun numbersBadge(): String =
            if (level <= 2) "ガッチャ:$gachaNum1 / ミィシャ:$mishaNum1"
            else "ガッチャⅠ:$gachaNum1・Ⅱ:$gachaNum2 / ミィシャⅠ:$mishaNum1・Ⅱ:$mishaNum2"

        fun summaryBadge(): String {
            if (!owned) return "未所持"
            val cell = currentCell()
            return "🧪 〈ボトルドール〉「$name」Lv.$level（半径${rangeMeters()}m・維持費${upkeepCostGold()}G・メンタル$mentalPoints/$level ｜ ${numbersBadge()} ｜ 現在マス($posX,$posY):[${cell.label}] ｜ $appearance/$gender/$personality）"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("owned", owned)
            put("name", name)
            put("level", level)
            put("appearance", appearance)
            put("gender", gender)
            put("personality", personality)
            put("gachaTokens", gachaTokens)
            put("mishaTokens", mishaTokens)
            put("gachaNum1", gachaNum1)
            put("mishaNum1", mishaNum1)
            put("gachaNum2", gachaNum2)
            put("mishaNum2", mishaNum2)
            put("mentalPoints", mentalPoints)
            put("posX", posX)
            put("posY", posY)
            put("bustCountInSession", bustCountInSession)
            put("experiencedBustForGrowth", experiencedBustForGrowth)
            put("starQuote1", starQuote1)
            put("starQuote2", starQuote2)
            put("starQuote3", starQuote3)
            put("starQuote4", starQuote4)
            put("bloodBondPartyActive", bloodBondPartyActive)
        }

        companion object {
            fun fromJson(o: JSONObject?): CharacterBottleDollConfig {
                if (o == null) return CharacterBottleDollConfig()
                val lv = o.optInt("level", 1).coerceIn(1, 4)
                val g1 = o.optInt("gachaNum1", 7).coerceIn(7, 12)
                var g2 = o.optInt("gachaNum2", 8).coerceIn(7, 12)
                if (g2 == g1) g2 = if (g1 == 12) 11 else g1 + 1
                val m1 = o.optInt("mishaNum1", 6).coerceIn(2, 6)
                var m2 = o.optInt("mishaNum2", 5).coerceIn(2, 6)
                if (m2 == m1) m2 = if (m1 == 2) 3 else m1 - 1
                return CharacterBottleDollConfig(
                    owned = o.optBoolean("owned", false),
                    name = o.optString("name", "ミィ").ifBlank { "ミィ" },
                    level = lv,
                    appearance = o.optString("appearance", "人間風ホムンクルス").ifBlank { "人間風ホムンクルス" },
                    gender = o.optString("gender", "女性型").ifBlank { "女性型" },
                    personality = o.optString("personality", "献身的・健気").ifBlank { "献身的・健気" },
                    gachaTokens = o.optInt("gachaTokens", (lv + 1).coerceAtMost(4)).coerceIn(1, 6),
                    mishaTokens = o.optInt("mishaTokens", 1).coerceIn(1, 4),
                    gachaNum1 = g1,
                    mishaNum1 = m1,
                    gachaNum2 = g2,
                    mishaNum2 = m2,
                    mentalPoints = o.optInt("mentalPoints", lv).coerceIn(0, lv),
                    posX = o.optInt("posX", 0),
                    posY = o.optInt("posY", 0),
                    bustCountInSession = o.optInt("bustCountInSession", 0).coerceAtLeast(0),
                    experiencedBustForGrowth = o.optBoolean("experiencedBustForGrowth", false),
                    starQuote1 = o.optString("starQuote1", "やったね、この調子で行こう！"),
                    starQuote2 = o.optString("starQuote2", "無理しないで、わたしが守るよ！"),
                    starQuote3 = o.optString("starQuote3", "傷はわたしが癒やしてあげる！"),
                    starQuote4 = o.optString("starQuote4", "攻めも守りもバッチリだよ！"),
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
        val allSchools = loadAllSchools(db)
        if (allSchools.isEmpty()) {
            Toast.makeText(ctx, "登録されている流派データがありません", Toast.LENGTH_SHORT).show()
            return
        }
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        val curRegName = db.loadWorldRegions().firstOrNull { it.id == curRegId }?.name?.substringBefore("（") ?: "現在地"

        // 現在地で伝授中の流派を最上段、次いで入門済み流派、最後に他地域の流派案内を表示
        val sortedSchools = allSchools.sortedWith(
            compareByDescending<MartialSchoolSpec> { isSchoolAvailableInRegion(it, curRegId) }
                .thenByDescending { isEnrolledInSchool(sheet, it) }
                .thenBy { it.name }
        )
        val localCount = sortedSchools.count { isSchoolAvailableInRegion(it, curRegId) }

        val labels = sortedSchools.map { sc ->
            val isLocal = isSchoolAvailableInRegion(sc, curRegId)
            val enrolled = isEnrolledInSchool(sheet, sc)
            val homeLabel = formatSchoolHomeRegionsLabel(db, sc)
            when {
                isLocal && enrolled -> "🟢✅【この地で伝授中・入門済】${sc.name}（秘伝${sc.secrets.size}種・専用装備${sc.items.size}種）"
                isLocal -> "🟢🥋【この地で伝授中】${sc.name}（入門:${sc.entryRequirements} ｜ 秘伝${sc.secrets.size}種・専用装備${sc.items.size}種）"
                enrolled -> "📖✅【入門済・他地域流派】${sc.name}（新規秘伝・専用装備は『$homeLabel』滞在時のみ）"
                else -> "🔒【他地域限定】${sc.name}（伝授地: $homeLabel）"
            }
        }.toTypedArray()

        val subNote = if (localCount > 0) {
            "📍 現在地「$curRegName」では $localCount 流派の入門・秘伝・専用装備を習得できます（他地域の流派は現地滞在時のみ習得可）。"
        } else {
            "📍 現在地「$curRegName」に伝授道場のある流派はありません（一覧から各流派の伝授地域を確認し、現地へ移動すると習得できます）。"
        }

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🥋",
            title = "流派・秘伝道場（現在地:$curRegName ｜ 残名誉:${sheet.remainingHonorPoints()}点）",
            subtitle = subNote,
            items = labels
        ) { idx ->
            val school = sortedSchools.getOrNull(idx) ?: return@show
            showSingleSchoolDetailDialog(ctx, sheet, school, onSheetUpdated)
        }
    }

    fun effectiveSchoolEntryHonor(sheet: CharacterSheet, school: MartialSchoolSpec): Pair<Int, String> {
        if ((school.id == "yushiz_seven_colored_mana" || school.name.contains("七色のマナ")) && sheet.isSentinelOrHigherRank()) {
            return 0 to "0点［センチネル以上特例フリー！］"
        }
        if (school.id == "quelan_dark_archery" || school.name.contains("クウェラン闇弓術")) {
            return if (sheet.race.contains("シャドウ") && !sheet.race.contains("ナイトメア")) {
                40 to "40点［シャドウ種族優遇！］"
            } else {
                50 to "50点（シャドウは40点）"
            }
        }
        if (school.id == "paladin_logan_iron_wall" || school.name.contains("聖戦士ローガン")) {
            return if (sheet.faith.contains("ライフォス")) {
                50 to "50点［始祖神ライフォス信徒］"
            } else {
                70 to "70点［ライフォス以外の信仰／無信仰］"
            }
        }
        return school.entryHonor to "${school.entryHonor}点"
    }

    fun checkSchoolEntryPrerequisiteUnmet(sheet: CharacterSheet, school: MartialSchoolSpec): String? {
        val feats = sheet.allFeatNamesCombined()
        if ((school.id == "hiadem_mana_flow_blade" || school.name.contains("ヒアデム魔力流転操撃")) && !feats.contains("マルチアクション")) {
            return "入門には戦闘特技《マルチアクション》の習得が必要です（BM p.54）"
        }
        if ((school.id == "feilasten_vind_dual_blade" || school.name.contains("ファイラステン古流")) && !Sw25EquipRules.hasAmbidexterity(sheet)) {
            return "入門には戦闘特技《両手利き》の習得が必要です（BM p.65）"
        }
        if ((school.id == "kilgary_dual_blade_dance" || school.name.contains("キルガリー双刃")) && !Sw25EquipRules.hasAmbidexterity(sheet)) {
            return "入門には戦闘特技《両手利き》の習得が必要です（ブルライト博物誌 p.18）"
        }
        if ((school.id == "kuhaiken_mighty_dragon_riding" || school.name.contains("クーハイケン強竜乗法")) && sheet.skillLevel("lvRid") < 1) {
            return "入門にはライダー技能Lv1以上の習得が必要です（BM p.70）"
        }
        return null
    }

    private fun showSingleSchoolDetailDialog(
        ctx: Context,
        sheet: CharacterSheet,
        school: MartialSchoolSpec,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val db = Sw25Database.getInstance(ctx)
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        val canLearnHere = isSchoolAvailableInRegion(school, curRegId)
        val homeLabel = formatSchoolHomeRegionsLabel(db, school)
        val enrolled = isEnrolledInSchool(sheet, school)
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        if (!canLearnHere) {
            actions.add("🔒 地域限定流派：『$homeLabel』に滞在している時のみ入門・秘伝習得・専用装備入手が可能です" to {
                Toast.makeText(ctx, "『$homeLabel』へ移動して道場を訪ねると習得・購入できます", Toast.LENGTH_LONG).show()
            })
        }

        if (!enrolled) {
            val (effEntryHonor, costNote) = effectiveSchoolEntryHonor(sheet, school)
            val unmetEntry = checkSchoolEntryPrerequisiteUnmet(sheet, school)
            val lockTag = if (!canLearnHere) " 🔒[要:$homeLabel]" else if (unmetEntry != null) " ⛔[$unmetEntry]" else ""
            actions.add("📜 流派に入門する（必要名誉点: $costNote ／ 条件: ${school.entryRequirements}）$lockTag" to {
                if (!canLearnHere) {
                    Toast.makeText(ctx, "【${school.name}】への入門は『$homeLabel』滞在時のみ可能です", Toast.LENGTH_LONG).show()
                } else if (unmetEntry != null) {
                    Toast.makeText(ctx, unmetEntry, Toast.LENGTH_LONG).show()
                } else if (sheet.remainingHonorPoints() < effEntryHonor) {
                    Toast.makeText(ctx, "残名誉点が不足しています（必要:${effEntryHonor}点 / 現在:${sheet.remainingHonorPoints()}点）", Toast.LENGTH_LONG).show()
                } else {
                    val updated = sheet.copy(
                        honorItems = sheet.honorItems + HonorItemEntry("流派入門：${school.name}", effEntryHonor)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🥋 【${school.name}】に入門しました！（消費名誉点: ${effEntryHonor}点）", Toast.LENGTH_LONG).show()
                }
            })
        }

        for (sec in school.secrets) {
            val already = hasSecret(sheet, sec.name)
            val prefix = when {
                already -> "✅習得済"
                !canLearnHere -> "🔒秘伝($homeLabel)"
                else -> "⚡秘伝習得"
            }
            actions.add("$prefix ${sec.name}（${sec.requiredHonor}名誉点 ｜ ${sec.typeLabel} ｜ ${sec.summary}）" to {
                if (already) {
                    Toast.makeText(ctx, "${sec.name} は既に習得済みです（地域を問わず戦闘で使用可能）", Toast.LENGTH_SHORT).show()
                } else if (!canLearnHere) {
                    Toast.makeText(ctx, "秘伝 ${sec.name} の習得は伝授地『$homeLabel』滞在時のみ可能です", Toast.LENGTH_LONG).show()
                } else if (!enrolled) {
                    Toast.makeText(ctx, "先に【${school.name}】へ入門してください", Toast.LENGTH_LONG).show()
                } else if (sheet.remainingHonorPoints() < sec.requiredHonor) {
                    Toast.makeText(ctx, "残名誉点が不足しています（必要:${sec.requiredHonor}点 / 現在:${sheet.remainingHonorPoints()}点）", Toast.LENGTH_LONG).show()
                } else {
                    var nextInv = sheet.ownedInventory.toMutableList()
                    var nextWeapons = sheet.weapons
                    var extraToast = ""
                    if (sec.name.contains("鉄拳鈍輝")) {
                        nextInv = RaxiaWorldRepository.addInventoryItem(nextInv, "bm_wpn_iron_sand_fist", "鉄砂拳", "weapon", "格闘", 0, 1).toMutableList()
                        nextInv = RaxiaWorldRepository.addInventoryItem(nextInv, "bm_wpn_iron_sand_steel_fist", "鉄砂鋼拳", "weapon", "格闘", 0, 1).toMutableList()
                        nextInv = RaxiaWorldRepository.addInventoryItem(nextInv, "bm_wpn_iron_sand_adamant_fist", "鉄砂金剛拳", "weapon", "格闘", 0, 1).toMutableList()
                        val bestFist = when {
                            Sw25EquipRules.hasWeaponMasteryS(sheet, "格闘") -> WeaponEntry("鉄砂金剛拳", "1H拳", 10, 0, 30, 10, 0, "格闘", "lvGra", "[カスロット豪砂拳・魔法の武器]")
                            Sw25EquipRules.hasWeaponMasteryA(sheet, "格闘") -> WeaponEntry("鉄砂鋼拳", "1H拳", 5, 0, 20, 11, 0, "格闘", "lvGra", "[カスロット豪砂拳]")
                            else -> WeaponEntry("鉄砂拳", "1H拳", 1, 0, 10, 11, 0, "格闘", "lvGra", "[カスロット豪砂拳]")
                        }
                        if (nextWeapons.none { it.name.startsWith("鉄砂") }) {
                            nextWeapons = nextWeapons + bestFist
                        }
                        extraToast = " 〈${bestFist.name}〉を自動獲得しました！"
                    }
                    val updated = sheet.copy(
                        ownedInventory = nextInv,
                        weapons = nextWeapons,
                        honorItems = sheet.honorItems + HonorItemEntry("秘伝：${sec.name}（${school.name}）", sec.requiredHonor)
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "⚡ 秘伝 ${sec.name} を会得しました！$extraToast", Toast.LENGTH_LONG).show()
                }
            })
        }

        if (school.id == "narzalant_soft_shield" || school.name.contains("ナルザラント柔盾")) {
            val lockMark = if (!canLearnHere) "🔒" else "🛡"
            actions.add("$lockMark 【流派盾加工】所持している盾に〈フレックスグリップ〉を施す（B:250/A:500/S:1000/SS:1500G ＋ 10名誉点・所要2日）" to {
                if (!canLearnHere) {
                    Toast.makeText(ctx, "〈フレックスグリップ〉加工は『$homeLabel』の鍛錬場・工房でのみ施工可能です", Toast.LENGTH_LONG).show()
                } else if (!enrolled) {
                    Toast.makeText(ctx, "先に【${school.name}】へ入門してください", Toast.LENGTH_LONG).show()
                } else {
                    showFlexGripShieldForgeDialog(ctx, db, sheet, onSheetUpdated)
                }
            })
        }

        if (school.id == "nainerga_harpoon_lore" || school.name.contains("ナイネルガ")) {
            val lockMark = if (!canLearnHere) "🔒" else "🔱"
            actions.add("$lockMark 【流派武器加工】所持している〈スピア〉兼〈投擲〉武器に〈引き戻しの綱〉を施す（500G＋20名誉点・所要1日）" to {
                if (!canLearnHere) {
                    Toast.makeText(ctx, "〈引き戻しの綱〉加工は『$homeLabel』でのみ施工可能です", Toast.LENGTH_LONG).show()
                } else if (!enrolled) {
                    Toast.makeText(ctx, "先に【${school.name}】へ入門してください", Toast.LENGTH_LONG).show()
                } else {
                    val cands = sheet.weapons.withIndex().filter {
                        val nm = it.value.name
                        nm.isNotBlank() && !it.value.note.contains("引き戻しの綱") && !nm.startsWith("引き戻せる") &&
                            (nm.contains("トライデント") || nm.contains("ジャベリン") || it.value.category == "スピア" || it.value.category == "投擲")
                    }
                    if (cands.isEmpty()) {
                        Toast.makeText(ctx, "加工可能な〈スピア〉／〈投擲〉武器を装備していません", Toast.LENGTH_LONG).show()
                    } else if (sheet.money < 500 || sheet.remainingHonorPoints() < 20) {
                        Toast.makeText(ctx, "費用（500G）または残名誉点（20点）が不足しています", Toast.LENGTH_LONG).show()
                    } else {
                        StyledChoiceDialog.show(
                            ctx, "🔱", "〈引き戻しの綱〉を施す武器を選択", "射程1(10m)投擲後に自動で手元へ戻る『引き戻せる〜』加工を行います（所要1日）。",
                            cands.map { "⚔ ${it.value.name} [${it.value.category} / 命${it.value.hitMod} k${it.value.k}@${it.value.critical}]" }.toTypedArray()
                        ) { pickIdx ->
                            val (wIdx, targetW) = cands[pickIdx]
                            val completed = targetW.copy(
                                name = "引き戻せる${targetW.name}",
                                note = (targetW.note + " [引き戻しの綱:10m投擲自動回収]").trim()
                            )
                            val order = RaxiaWorldRepository.enqueueWeaponCraftOrder(
                                context = ctx,
                                pc = sheet,
                                weaponIdx = wIdx,
                                cost = 500,
                                requiredDays = 1,
                                modLabel = "〈引き戻しの綱〉流派加工",
                                facilityName = "ナイネルガ流派鍛冶所",
                                sourceTag = "自動/流派道場",
                                extraHonorEntry = HonorItemEntry("流派武器加工：〈引き戻しの綱〉（${targetW.name}）", 20),
                                completedWeapon = completed
                            )
                            val reloaded = CharacterRepository.loadAll(ctx).firstOrNull { it.id == sheet.id } ?: sheet
                            onSheetUpdated(reloaded)
                            if (order != null) {
                                Toast.makeText(ctx, "🔱 「${targetW.name}」の〈引き戻しの綱〉加工を預けました（1日後［${order.readyDateLabel}］に自動受領）", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            })
        }
        if (school.id == "anti_abyss_inversion_divine" || school.name.contains("奈落反転神術")) {
            actions.add("🕯 【封呪反転攻術】基本神聖魔法Lv1〜5を永久封印して【ターンバック・グレイスⅠ〜Ⅴ】を解禁する" to {
                BurlightCultureCatalog.showSealCurseInversionDialog(ctx, db, sheet, onSheetUpdated)
            })
            actions.add("🧥 〈奈落教のマント〉侵食段階（第1〜第5段階）を確認・管理する" to {
                BurlightCultureCatalog.showAbyssMantleAndPactStoneDialog(ctx, sheet, onSheetUpdated)
            })
        }
        if (school.id == "yushiz_demon_shadow_optics" || school.name.contains("魔使影光学理論")) {
            actions.add("🩸 〈紅血の契約石〉HP注入・蓄積プール管理を開く" to {
                BurlightCultureCatalog.showAbyssMantleAndPactStoneDialog(ctx, sheet, onSheetUpdated)
            })
        }

        for (gear in school.items) {
            if (gear.id == "bm_itm_flex_grip_kit" || gear.id == "bl_itm_pullback_rope" || gear.priceGold <= 0 && gear.id.startsWith("bm_wpn_iron_sand")) continue
            val gearPrefix = if (canLearnHere) "🗡 流派専用装備入手" else "🔒 流派専用装備($homeLabel)"
            actions.add("$gearPrefix：〈${gear.name}〉（${gear.priceGold}G ＋ ${gear.honorCost}名誉点 ｜ ${gear.categoryLabel}）" to {
                if (!canLearnHere) {
                    Toast.makeText(ctx, "流派専用装備〈${gear.name}〉は伝授地『$homeLabel』でのみ入手可能です", Toast.LENGTH_LONG).show()
                } else if (!enrolled) {
                    Toast.makeText(ctx, "先に【${school.name}】へ入門してください", Toast.LENGTH_LONG).show()
                } else if (sheet.money < gear.priceGold) {
                    Toast.makeText(ctx, "所持金が不足しています（必要:${gear.priceGold}G / 所持:${sheet.money}G）", Toast.LENGTH_LONG).show()
                } else if (sheet.remainingHonorPoints() < gear.honorCost) {
                    Toast.makeText(ctx, "残名誉点が不足しています（必要:${gear.honorCost}点）", Toast.LENGTH_LONG).show()
                } else {
                    val mw = db.searchWeapons(gear.name).firstOrNull { it.name == gear.name }
                    val ma = db.searchArmors(gear.name).firstOrNull { it.name == gear.name }
                    val isShield = ma?.displayCategory == "盾" || gear.categoryLabel.contains("盾")
                    val isArmor = ma != null && !isShield
                    val isWeapon = mw != null
                    val invKind = when {
                        isWeapon -> "weapon"
                        isShield -> "shield"
                        isArmor -> "armor"
                        gear.categoryLabel.contains("装飾品") -> "accessory"
                        else -> "skill_item"
                    }
                    val newInv = RaxiaWorldRepository.addInventoryItem(
                        sheet.ownedInventory.toMutableList(),
                        gear.id,
                        gear.name,
                        invKind,
                        gear.categoryLabel,
                        gear.priceGold,
                        1
                    )
                    var newWpn = sheet.weapons
                    if (mw != null && newWpn.none { it.name == mw.name }) {
                        val sk = Sw25EquipRules.evaluateWeaponEligibility(sheet, mw).recommendedSkillKey
                        newWpn = newWpn + WeaponEntry(
                            name = mw.name,
                            usage = mw.usage,
                            reqStr = mw.reqStr,
                            hitMod = mw.hit,
                            k = mw.k,
                            critical = mw.c,
                            extraDb = mw.db,
                            category = mw.displayCategory,
                            skillKey = sk,
                            note = "[流派:${school.name}]"
                        )
                    }
                    val updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/流派道場",
                        moneyDelta = -gear.priceGold,
                        reason = "流派専用装備〈${gear.name}〉入手（+${gear.honorCost}名誉点）"
                    ).copy(
                        ownedInventory = newInv,
                        weapons = newWpn,
                        honorItems = if (gear.honorCost > 0) sheet.honorItems + HonorItemEntry("流派装備：〈${gear.name}〉", gear.honorCost) else sheet.honorItems
                    )
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🗡 流派専用装備〈${gear.name}〉を入手しました！", Toast.LENGTH_LONG).show()
                }
            })
        }

        val locBanner = if (canLearnHere) "🟢 この地域で伝授中（$homeLabel）" else "🔒 伝授地域限定：$homeLabel"
        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🥋",
            title = "【${school.name}】",
            subtitle = "$locBanner\n${school.description}\n残名誉点:${sheet.remainingHonorPoints()}点 / 所持金:${sheet.money}G",
            items = actions.map { it.first }.toTypedArray()
        ) { aIdx ->
            actions.getOrNull(aIdx)?.second?.invoke()
        }
    }

    /**
     * 『魔導の学府ユーシズ』p.94-101 ＆ PDF p.138 公式〈ボトルドール〉管理・盤面確認・ガッチャ/ミィシャ数設定・血の絆ダイアログ
     */
    fun showBottleDollDialog(
        ctx: Context,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val cfg = sheet.bottleDollConfig
        val isConjurer = sheet.skillLevel("lvCon") >= 1
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        val inYushiz = RaxiaWorldRepository.getCurrentPartyRegionId(ctx) == "bullight_yushiz"
        if (!cfg.owned) {
            for (lv in 1..4) {
                val cost = if (isConjurer) BottleDollRules.craftPriceForLevel(lv) else BottleDollRules.buyPriceForLevel(lv)
                val modeLabel = if (isConjurer) "操霊自作 ${cost}G・所要${lv}日" else "ユーシズ工房購入 ${cost}G"
                val lockMark = if (!inYushiz && !isConjurer) "🔒[要:ユーシズ滞在] " else "🧪 "
                actions.add("${lockMark}Lv.$lv 〈ボトルドール〉を入手［$modeLabel ／ 維持費${BottleDollRules.upkeepForLevel(lv)}G・半径${lv * 10}m］" to {
                    if (!inYushiz && !isConjurer) {
                        Toast.makeText(ctx, "〈ボトルドール〉の工房購入は『ユーシズ魔導公国』滞在時のみ可能です", Toast.LENGTH_LONG).show()
                    } else if (sheet.money < cost) {
                        Toast.makeText(ctx, "所持金が不足しています（必要:${cost}G / 所持:${sheet.money}G）", Toast.LENGTH_LONG).show()
                    } else {
                        val app = BottleDollRules.APPEARANCES_1D6.random()
                        val gen = BottleDollRules.GENDERS_1D6.random()
                        val per = BottleDollRules.PERSONALITIES_1D6.random()
                        val newCfg = cfg.copy(
                            owned = true,
                            level = lv,
                            appearance = app,
                            gender = gen,
                            personality = per,
                            mentalPoints = lv,
                            posX = 0,
                            posY = 0,
                            bustCountInSession = 0,
                            experiencedBustForGrowth = false
                        )
                        if (isConjurer) {
                            val order = RaxiaWorldRepository.enqueueBottleDollCraftOrder(
                                context = ctx,
                                pc = sheet,
                                cost = cost,
                                requiredDays = lv,
                                facilityName = "操霊魔術工房",
                                completedDoll = newCfg
                            )
                            val reloadedAfter = CharacterRepository.loadAll(ctx).firstOrNull { it.id == sheet.id } ?: sheet
                            onSheetUpdated(reloadedAfter)
                            if (order != null) {
                                Toast.makeText(ctx, "🧪 〈ボトルドール〉「${newCfg.name}」(Lv.$lv) の自作を開始しました！（${lv}日後［${order.readyDateLabel}］に『${order.regionName}』で自動完成・受領）", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            val updated = sheet.withAppendedAssetLog(
                                timestamp = CharacterRepository.nowTimestamp(),
                                source = "自動/ショップ購入",
                                moneyDelta = -cost,
                                reason = "〈ボトルドール〉Lv.$lv 入手（$modeLabel）"
                            ).copy(bottleDollConfig = newCfg)
                            CharacterRepository.upsert(ctx, updated)
                            val reloadedAfter = CharacterRepository.loadAll(ctx).firstOrNull { it.id == updated.id } ?: updated
                            onSheetUpdated(reloadedAfter)
                            Toast.makeText(ctx, "🧪 〈ボトルドール〉「${newCfg.name}」(Lv.$lv / $app・$gen・$per) を購入し血の絆を結びました！", Toast.LENGTH_LONG).show()
                        }
                    }
                })
            }
        } else {
            // 1. シート盤面＆現在位置・効果確認
            actions.add("📋 公式ボトルドールシート（Lv.${cfg.level}盤面・現在マス[${cfg.currentCell().label}]）を表示" to {
                val boardPreview = buildString {
                    appendLine("【${cfg.name}（Lv.${cfg.level} ／ メンタル ${cfg.mentalPoints}/${cfg.level} ／ 有効半径${cfg.rangeMeters()}m）】")
                    appendLine("外見: ${cfg.appearance} ／ 性別: ${cfg.gender} ／ 性格: ${cfg.personality}")
                    appendLine("ナンバー: ${cfg.numbersBadge()}")
                    appendLine("現在座標: (${cfg.posX}, ${cfg.posY}) ⇒ 【${cfg.currentCell().label}】")
                    appendLine("（与ダメージ+${cfg.currentCell().dmgUp} ／ 被HP回復+${cfg.currentCell().healReceivedUp}）")
                    appendLine()
                    if (cfg.level <= 2) {
                        appendLine("■ Lv.${cfg.level} 1次元シート（ガッチャ成功→y+1 / ミィシャ→y-1）")
                        for (yy in 4 downTo -4) {
                            val mark = if (cfg.posX == 0 && cfg.posY == yy) "👉" else "　"
                            val c = BottleDollRules.resolveCell(cfg.level, 0, yy)
                            appendLine("$mark [y=${if (yy >= 0) "+$yy" else "$yy"}] ${c.label}")
                        }
                    } else {
                        appendLine("■ Lv.${cfg.level} 2次元シート（ガッチャⅠ:右x+1 / ミィシャⅠ:左x-1 / ガッチャⅡ:上y+1 / ミィシャⅡ:下y-1）")
                        appendLine("外周回復マス(1シナリオ1回): 上左[${BottleDollRules.resolveCell(cfg.level, -1, 4).label}] / 上右[${BottleDollRules.resolveCell(cfg.level, 1, 4).label}]")
                        for (yy in 3 downTo -3) {
                            val rowCells = (-2..2).joinToString(" | ") { xx ->
                                val c = BottleDollRules.resolveCell(cfg.level, xx, yy)
                                if (cfg.posX == xx && cfg.posY == yy) "★[${c.label}]" else c.label
                            }
                            appendLine("y=${if (yy >= 0) "+$yy" else "$yy"}: $rowCells")
                        }
                        appendLine("外周回復マス(1シナリオ1回): 下左[${BottleDollRules.resolveCell(cfg.level, -1, -4).label}] / 下右[${BottleDollRules.resolveCell(cfg.level, 1, -4).label}]")
                    }
                    appendLine("\n※戦闘中の行為判定2d6出目に連動して自動で駒が移動し、メンタルポイントを消費して移動キャンセルも行えます。")
                }
                AlertDialog.Builder(ctx)
                    .setTitle("🧪 ボトルドールシート（ユーシズ p.94-101, 138）")
                    .setMessage(boardPreview)
                    .setPositiveButton("スタート(0,0)＆メンタル全快にリセット") { _, _ ->
                        val resetCfg = cfg.copy(posX = 0, posY = 0, mentalPoints = cfg.level, bustCountInSession = 0)
                        val updated = sheet.copy(bottleDollConfig = resetCfg)
                        CharacterRepository.upsert(ctx, updated)
                        onSheetUpdated(updated)
                        Toast.makeText(ctx, "スタートマス(0,0)・メンタル${cfg.level}点にリセットしました", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("閉じる", null)
                    .show()
            })

            // 2. ガッチャ数（Ⅰ・Ⅱ）＆ミィシャ数（Ⅰ・Ⅱ）変更
            actions.add("🎲 ガッチャ数（7〜12）＆ミィシャ数（2〜6）を設定する（現在: ${cfg.numbersBadge()}）" to {
                val gOpts = (7..12).map { "ガッチャ数Ⅰ = $it（2d6出目$it で判定成功時に移動）" }.toTypedArray()
                StyledChoiceDialog.show(ctx, "🎲", "ガッチャ数Ⅰ（7〜12）を選択", "行為判定に成功し、2d6合計がこの値のときプラス方向へ移動します。", gOpts) { gi1 ->
                    val g1 = 7 + gi1
                    val mOpts = (6 downTo 2).map { "ミィシャ数Ⅰ = $it（2d6出目$it で成否を問わず移動）" }.toTypedArray()
                    StyledChoiceDialog.show(ctx, "🎲", "ミィシャ数Ⅰ（2〜6）を選択", "行為判定の成否にかかわらず、2d6合計がこの値のときマイナス方向へ移動します。", mOpts) { mi1 ->
                        val m1 = 6 - mi1
                        if (cfg.level <= 2) {
                            val updated = sheet.copy(bottleDollConfig = cfg.copy(gachaNum1 = g1, mishaNum1 = m1))
                            CharacterRepository.upsert(ctx, updated)
                            onSheetUpdated(updated)
                            Toast.makeText(ctx, "ガッチャ:$g1 ／ ミィシャ:$m1 に設定しました！", Toast.LENGTH_SHORT).show()
                        } else {
                            val g2Candidates = (7..12).filter { it != g1 }
                            StyledChoiceDialog.show(
                                ctx, "🎲", "ガッチャ数Ⅱ（Lv3〜4：上方向y+1）を選択", "ガッチャ数Ⅰ($g1)とは異なる7〜12の値を選択します。",
                                g2Candidates.map { "ガッチャ数Ⅱ = $it" }.toTypedArray()
                            ) { gi2 ->
                                val g2 = g2Candidates[gi2]
                                val m2Candidates = (6 downTo 2).filter { it != m1 }
                                StyledChoiceDialog.show(
                                    ctx, "🎲", "ミィシャ数Ⅱ（Lv3〜4：下方向y-1）を選択", "ミィシャ数Ⅰ($m1)とは異なる2〜6の値を選択します。",
                                    m2Candidates.map { "ミィシャ数Ⅱ = $it" }.toTypedArray()
                                ) { mi2 ->
                                    val m2 = m2Candidates[mi2]
                                    val updated = sheet.copy(bottleDollConfig = cfg.copy(gachaNum1 = g1, mishaNum1 = m1, gachaNum2 = g2, mishaNum2 = m2))
                                    CharacterRepository.upsert(ctx, updated)
                                    onSheetUpdated(updated)
                                    Toast.makeText(ctx, "ガッチャⅠ:$g1・Ⅱ:$g2 ／ ミィシャⅠ:$m1・Ⅱ:$m2 に設定しました！", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
            })

            // 3. バスト経験後のセッション終了無償成長（Book p.101）または上位製作/購入
            if (cfg.level < 4) {
                val nextLv = cfg.level + 1
                actions.add("🌟 【成長ルール】バスト経験後のセッション終了成長で Lv.$nextLv へ無償成長させる（ユーシズ p.101）" to {
                    val newCfg = cfg.copy(
                        level = nextLv,
                        mentalPoints = nextLv,
                        posX = 0,
                        posY = 0,
                        bustCountInSession = 0,
                        experiencedBustForGrowth = false
                    )
                    val updated = sheet.copy(bottleDollConfig = newCfg)
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🌟 セッション中にバストを経験した絆により「${cfg.name}」が Lv.$nextLv へ成長しました！", Toast.LENGTH_LONG).show()
                })
                cfg.nextUpgradeCostGold(isConjurer)?.let { upCost ->
                    val modeLbl = if (isConjurer) "操霊自作 ${upCost}G" else "工房購入 ${upCost}G"
                    actions.add("⬆ Lv.$nextLv 個体を新規${if (isConjurer) "自作" else "購入"}する（$modeLbl → 半径${nextLv * 10}m・維持費${nextLv * 100}G）" to {
                        if (sheet.money < upCost) {
                            Toast.makeText(ctx, "所持金が不足しています（必要:${upCost}G / 所持:${sheet.money}G）", Toast.LENGTH_LONG).show()
                        } else {
                            val newCfg = cfg.copy(level = nextLv, mentalPoints = nextLv, posX = 0, posY = 0, bustCountInSession = 0)
                            val updated = sheet.withAppendedAssetLog(
                                timestamp = CharacterRepository.nowTimestamp(),
                                source = "自動/ショップ購入",
                                moneyDelta = -upCost,
                                reason = "〈ボトルドール〉Lv.$nextLv ($modeLbl)"
                            ).copy(bottleDollConfig = newCfg)
                            CharacterRepository.upsert(ctx, updated)
                            onSheetUpdated(updated)
                            Toast.makeText(ctx, "✨ 〈ボトルドール〉「${newCfg.name}」が Lv.$nextLv になりました！", Toast.LENGTH_LONG).show()
                        }
                    })
                }
            }

            // 4. シナリオ維持費精算（100/200/300/400G）
            actions.add("💰 シナリオ維持費（Lv.${cfg.level}：${cfg.upkeepCostGold()}G）を精算してメンタル＆盤面を整備" to {
                val upk = cfg.upkeepCostGold()
                if (sheet.money < upk) {
                    Toast.makeText(ctx, "維持費が不足しています（必要:${upk}G）", Toast.LENGTH_LONG).show()
                } else {
                    val updated = sheet.withAppendedAssetLog(
                        timestamp = CharacterRepository.nowTimestamp(),
                        source = "自動/ショップ購入",
                        moneyDelta = -upk,
                        reason = "〈ボトルドール〉Lv.${cfg.level} 維持費精算"
                    ).copy(bottleDollConfig = cfg.copy(mentalPoints = cfg.level, posX = 0, posY = 0, bustCountInSession = 0))
                    CharacterRepository.upsert(ctx, updated)
                    onSheetUpdated(updated)
                    Toast.makeText(ctx, "🧪 維持費 ${upk}G を精算し、メンタルポイント(${cfg.level}点)を最大充填しました！", Toast.LENGTH_SHORT).show()
                }
            })

            // 5. 1d6外見・性別・性格ランダムロール ＆ 名前・★1〜★4台詞編集
            actions.add("🎲 1d6表で外見・性別・性格をランダム決定 ／ ✏️ 名前・★1〜★4セリフを編集" to {
                val box = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(ctx, 18), dp(ctx, 10), dp(ctx, 18), dp(ctx, 8))
                }
                val etName = EditText(ctx).apply { setText(cfg.name); hint = "ボトルドールの名前" }
                val etApp = EditText(ctx).apply { setText(cfg.appearance); hint = "外見（1d6表）" }
                val etGen = EditText(ctx).apply { setText(cfg.gender); hint = "性別（1d6表）" }
                val etPer = EditText(ctx).apply { setText(cfg.personality); hint = "性格（1d6表）" }
                val etQ1 = EditText(ctx).apply { setText(cfg.starQuote1); hint = "★1マス到達セリフ" }
                val etQ2 = EditText(ctx).apply { setText(cfg.starQuote2); hint = "★2マス到達セリフ" }
                val etQ3 = EditText(ctx).apply { setText(cfg.starQuote3); hint = "★3マス到達セリフ(Lv3-4)" }
                val etQ4 = EditText(ctx).apply { setText(cfg.starQuote4); hint = "★4マス到達セリフ(Lv3-4)" }
                val btnRoll = Button(ctx).apply {
                    text = "🎲 公式1d6表で外見・性別・性格を振る"
                    setOnClickListener {
                        etApp.setText(BottleDollRules.APPEARANCES_1D6.random())
                        etGen.setText(BottleDollRules.GENDERS_1D6.random())
                        etPer.setText(BottleDollRules.PERSONALITIES_1D6.random())
                    }
                }
                listOf(btnRoll, etName, etApp, etGen, etPer, etQ1, etQ2, etQ3, etQ4).forEach { box.addView(it) }
                val scroll = ScrollView(ctx).apply { addView(box) }
                AlertDialog.Builder(ctx)
                    .setTitle("🧪 ボトルドール個性＆★セリフ設定（ユーシズ p.96）")
                    .setView(scroll)
                    .setPositiveButton("保存") { _, _ ->
                        val updated = sheet.copy(
                            bottleDollConfig = cfg.copy(
                                name = etName.text.toString().trim().ifBlank { "ミィ" },
                                appearance = etApp.text.toString().trim().ifBlank { "人間風ホムンクルス" },
                                gender = etGen.text.toString().trim().ifBlank { "女性型" },
                                personality = etPer.text.toString().trim().ifBlank { "献身的・健気" },
                                starQuote1 = etQ1.text.toString().trim().ifBlank { cfg.starQuote1 },
                                starQuote2 = etQ2.text.toString().trim().ifBlank { cfg.starQuote2 },
                                starQuote3 = etQ3.text.toString().trim().ifBlank { cfg.starQuote3 },
                                starQuote4 = etQ4.text.toString().trim().ifBlank { cfg.starQuote4 }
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
            title = "〈ボトルドール〉工房（『魔導の学府ユーシズ』p.94-101）",
            subtitle = "${cfg.summaryBadge()}\n主の行為判定2d6出目（ガッチャ成功／ミィシャ）で駒が移動し、半径Lv×10mの「血の絆」仲間全員を支援します。",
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
            actions.add("🚩 【MA軍師加工】スピアに〈戦旗章〉を加工する（2,000G ＋ 30名誉点・所要2日 → 指揮範囲+1＆戦旗鼓舞解禁）" to {
                val spIdx = sheet.weapons.indexOfFirst { it.category == "スピア" && !it.note.contains("戦旗章") }
                if (spIdx < 0) {
                    Toast.makeText(ctx, "未加工の〈スピア〉を装備していません", Toast.LENGTH_LONG).show()
                } else if (sheet.money < 2000 || sheet.remainingHonorPoints() < 30) {
                    Toast.makeText(ctx, "資金（2,000G）または残名誉点（30点）が不足しています", Toast.LENGTH_LONG).show()
                } else {
                    val w = sheet.weapons[spIdx]
                    val completedW = w.copy(note = listOf(w.note.trim(), "[戦旗章:軍師徽章兼用]").filter { it.isNotBlank() }.joinToString(" "))
                    val order = RaxiaWorldRepository.enqueueWeaponCraftOrder(
                        context = ctx,
                        pc = sheet,
                        weaponIdx = spIdx,
                        cost = 2000,
                        requiredDays = 2,
                        modLabel = "〈戦旗章〉加工",
                        facilityName = "軍師武具工房",
                        extraHonorEntry = HonorItemEntry("軍師専用加工：〈戦旗章〉（${w.name}）", 30),
                        completedWeapon = completedW
                    )
                    val reloaded = CharacterRepository.loadAll(ctx).firstOrNull { it.id == sheet.id } ?: sheet
                    onSheetUpdated(reloaded)
                    if (order != null) {
                        Toast.makeText(ctx, "🚩 「${w.name}」の〈戦旗章〉加工を『${order.regionName}』の工房に預けました！（2日後［${order.readyDateLabel}］に自動受領）", Toast.LENGTH_LONG).show()
                    }
                }
            })
            actions.add("🛡 【MA軍師加工】盾に〈盾徽章〉を加工する（1,000G ＋ 20名誉点・所要2日 → 盾が軍師徽章を兼ねる）" to {
                val shIdx = sheet.armors.indexOfFirst { it.category == "盾" && it.name.isNotBlank() && !it.note.contains("盾徽章") }
                if (shIdx < 0) {
                    Toast.makeText(ctx, "未加工の〈盾〉を装備していません", Toast.LENGTH_LONG).show()
                } else if (sheet.money < 1000 || sheet.remainingHonorPoints() < 20) {
                    Toast.makeText(ctx, "資金（1,000G）または残名誉点（20点）が不足しています", Toast.LENGTH_LONG).show()
                } else {
                    val a = sheet.armors[shIdx]
                    val completedA = a.copy(note = listOf(a.note.trim(), "[盾徽章:軍師徽章兼用]").filter { it.isNotBlank() }.joinToString(" "))
                    val order = RaxiaWorldRepository.enqueueArmorCraftOrder(
                        context = ctx,
                        pc = sheet,
                        armorIdx = shIdx,
                        cost = 1000,
                        requiredDays = 2,
                        modLabel = "〈盾徽章〉加工",
                        facilityName = "軍師武具工房",
                        extraHonorEntry = HonorItemEntry("軍師専用加工：〈盾徽章〉（${a.name}）", 20),
                        completedArmor = completedA
                    )
                    val reloaded = CharacterRepository.loadAll(ctx).firstOrNull { it.id == sheet.id } ?: sheet
                    onSheetUpdated(reloaded)
                    if (order != null) {
                        Toast.makeText(ctx, "🛡 「${a.name}」の〈盾徽章〉加工を『${order.regionName}』の工房に預けました！（2日後［${order.readyDateLabel}］に自動受領）", Toast.LENGTH_LONG).show()
                    }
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

    /**
     * バトルマスタリー p.83 〈フレックスグリップ〉盾専用加工ダイアログ（B:250G / A:500G / S:1,000G / SS:1,500G ＋ 10名誉点、必筋+1）
     */
    fun showFlexGripShieldForgeDialog(
        ctx: Context,
        db: Sw25Database,
        sheet: CharacterSheet,
        onSheetUpdated: (CharacterSheet) -> Unit
    ) {
        val curRegId = RaxiaWorldRepository.getCurrentPartyRegionId(ctx)
        if (!isSchoolIdAvailableInRegion(db, "narzalant_soft_shield", curRegId)) {
            Toast.makeText(ctx, "〈フレックスグリップ〉加工は伝授地『スフバール聖鉄鎖公国』滞在時のみ施工可能です", Toast.LENGTH_LONG).show()
            return
        }
        if (!isEnrolledInSchoolId(db, sheet, "narzalant_soft_shield")) {
            Toast.makeText(ctx, "〈フレックスグリップ〉加工を受けるには先に【ナルザラント柔盾活用術】への入門が必要です", Toast.LENGTH_LONG).show()
            return
        }
        val shieldCandidates = sheet.armors.withIndex().filter { (_, a) ->
            a.category == "盾" && a.name.isNotBlank() && !a.note.contains("フレックスグリップ") && a.name != "ナルザラント・グレートシールド"
        }
        if (shieldCandidates.isEmpty()) {
            Toast.makeText(ctx, "装備欄に未加工の〈盾〉がありません（〈ナルザラント・グレートシールド〉は標準加工済です）", Toast.LENGTH_LONG).show()
            return
        }
        val labels = shieldCandidates.map { (_, sh) ->
            val ma = db.searchArmors(sh.name).firstOrNull { it.name == sh.name }
            val rk = ma?.rank?.uppercase() ?: "B"
            val costG = when (rk) { "A" -> 500; "S" -> 1000; "SS" -> 1500; else -> 250 }
            "🛡 ${sh.name}（${rk}ランク盾：加工費 ${costG}G ＋ 10名誉点・所要2日 → 必筋 ${sh.reqStr}→${sh.reqStr + 1}）"
        }.toTypedArray()

        StyledChoiceDialog.show(
            ctx = ctx,
            icon = "🛡",
            title = "〈フレックスグリップ〉盾加工（スフバール限定・所要2日）",
            subtitle = "盾の持ち手を柔軟に改造し、必要筋力+1と引き換えに【ナルザラント柔盾活用術】秘伝を使用可能にします（BM p.83）。",
            items = labels
        ) { pickIdx ->
            val (slotIdx, sh) = shieldCandidates.getOrNull(pickIdx) ?: return@show
            val ma = db.searchArmors(sh.name).firstOrNull { it.name == sh.name }
            val rk = ma?.rank?.uppercase() ?: "B"
            val costG = when (rk) { "A" -> 500; "S" -> 1000; "SS" -> 1500; else -> 250 }
            if (sheet.money < costG || sheet.remainingHonorPoints() < 10) {
                Toast.makeText(ctx, "所持金(${costG}G)または残名誉点(10点)が不足しています", Toast.LENGTH_LONG).show()
                return@show
            }
            val completedA = sh.copy(
                reqStr = sh.reqStr + 1,
                note = listOf(sh.note.trim(), "[フレックスグリップ]").filter { it.isNotBlank() }.joinToString(" ")
            )
            val order = RaxiaWorldRepository.enqueueArmorCraftOrder(
                context = ctx,
                pc = sheet,
                armorIdx = slotIdx,
                cost = costG,
                requiredDays = 2,
                modLabel = "〈フレックスグリップ〉盾加工",
                facilityName = "ナルザラント流派工房",
                extraHonorEntry = HonorItemEntry("流派盾加工：〈フレックスグリップ〉（${sh.name}）", 10),
                completedArmor = completedA
            )
            val reloaded = CharacterRepository.loadAll(ctx).firstOrNull { it.id == sheet.id } ?: sheet
            onSheetUpdated(reloaded)
            if (order != null) {
                Toast.makeText(ctx, "🛡 「${sh.name}」の〈フレックスグリップ〉加工を『${order.regionName}』の工房に預けました！（2日後［${order.readyDateLabel}］に自動受領）", Toast.LENGTH_LONG).show()
            }
        }
    }
}
