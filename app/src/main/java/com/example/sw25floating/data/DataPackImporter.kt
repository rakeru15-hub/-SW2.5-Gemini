package com.example.sw25floating.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.scenario.CustomJsonScenarioDef
import com.example.sw25floating.scenario.GriffonRoadCampaignEngine
import com.example.sw25floating.scenario.ScenarioSaveRepository
import com.example.sw25floating.world.AlframeHighResAtlasEngine
import org.json.JSONArray
import org.json.JSONObject

/**
 * 地域サプリメント・MODパック（JSONデータパック v3）インポーター＆テンプレート生成器
 * - 優先度 `priority`: 公式サプリメント(100) > ユーザーMOD(50) > 基本ルルブDX(10) で自動上書き・拡張
 * - 武器 (`weapons`), 防具・盾 (`armors`), アイテム・地域特産品 (`items`), 魔物 (`monsters`),
 *   大陸地方 (`macro_regions`), 街・地域 (`regions`), 店舗・宿・ギルド・神殿・工房 (`facilities`),
 *   移動ルート (`routes`), 有名人NPC・コネクション (`npcs`) を一括取込・削除可能
 */
object DataPackImporter {

    data class ImportSummary(
        val packId: String,
        val packName: String = "",
        val priority: Int = 50,
        val weaponsAdded: Int = 0,
        val armorsAdded: Int = 0,
        val itemsAdded: Int = 0,
        val monstersAdded: Int = 0,
        val macroRegionsAdded: Int = 0,
        val regionsAdded: Int = 0,
        val facilitiesAdded: Int = 0,
        val routesAdded: Int = 0,
        val npcsAdded: Int = 0,
        val scenariosAdded: Int = 0,
        val schoolsAdded: Int = 0,
        val goldEnchantsAdded: Int = 0,
        val mapOverlaysAdded: Int = 0
    ) {
        fun toDisplayMessage(): String {
            val parts = mutableListOf<String>()
            if (macroRegionsAdded > 0) parts.add("地方:$macroRegionsAdded")
            if (regionsAdded > 0) parts.add("街/拠点:$regionsAdded")
            if (facilitiesAdded > 0) parts.add("施設/店:$facilitiesAdded")
            if (routesAdded > 0) parts.add("移動路:$routesAdded")
            if (npcsAdded > 0) parts.add("NPC:$npcsAdded")
            if (weaponsAdded > 0) parts.add("武器:$weaponsAdded")
            if (armorsAdded > 0) parts.add("防具:$armorsAdded")
            if (itemsAdded > 0) parts.add("アイテム/特産:$itemsAdded")
            if (monstersAdded > 0) parts.add("魔物:$monstersAdded")
            if (scenariosAdded > 0) parts.add("シナリオ:$scenariosAdded")
            if (schoolsAdded > 0) parts.add("流派:$schoolsAdded")
            if (goldEnchantsAdded > 0) parts.add("黄金呪刻:$goldEnchantsAdded")
            if (mapOverlaysAdded > 0) parts.add("地図レイヤー:$mapOverlaysAdded")
            val detail = if (parts.isEmpty()) "0件" else parts.joinToString(" / ")
            val title = packName.ifBlank { packId }
            val tier = if (priority >= 100) "公式地域サプリ優先" else "MOD拡張"
            return "データパック「$title」[$tier] を導入しました（$detail）"
        }
    }

    private val weaponCatJa = mapOf(
        "Sword" to "ソード", "Axe" to "アックス", "Spear" to "スピア", "Mace" to "メイス",
        "Staff" to "スタッフ", "Flail" to "フレイル", "Warhammer" to "ウォーハンマー",
        "Grapple" to "格闘", "Throwing" to "投擲", "Bow" to "ボウ",
        "Crossbow" to "クロスボウ", "Gun" to "ガン"
    )
    private val weaponCatEn = weaponCatJa.entries.associate { (en, ja) -> ja to en }

    private val armorCatJa = mapOf(
        "NonMetalArmor" to "非金属鎧", "MetalArmor" to "金属鎧", "Shield" to "盾"
    )
    private val armorCatEn = armorCatJa.entries.associate { (en, ja) -> ja to en }

    fun importJsonPack(sw25Db: Sw25Database, rawJson: String): ImportSummary {
        val root = JSONObject(rawJson)
        val meta = root.optJSONObject("pack") ?: JSONObject()
        val packId = meta.optString("pack_id", root.optString("pack_id", "mod_${System.currentTimeMillis()}"))
            .trim()
            .ifBlank { "mod_${System.currentTimeMillis()}" }
        val packName = meta.optString("name", root.optString("name", packId)).ifBlank { packId }
        val sourceBook = meta.optString("source_book", root.optString("source_book", "MOD"))
        val isSupplement = meta.optBoolean("is_official_supplement", false) ||
            sourceBook.contains("サプリ") || sourceBook.contains("ワールド") || sourceBook.contains("博物誌")
        val priority = meta.optInt("priority", if (isSupplement) 100 else 50)

        val db = sw25Db.openRuntimeWritable()

        var wCount = 0
        var aCount = 0
        var iCount = 0
        var mCount = 0
        var mrCount = 0
        var rCount = 0
        var fCount = 0
        var rtCount = 0
        var nCount = 0
        val importedScenarios = mutableListOf<CustomJsonScenarioDef>()
        val importedSchools = mutableListOf<MartialSchoolCatalog.MartialSchoolSpec>()
        val importedGoldEnchants = mutableListOf<GriffonRoadCampaignEngine.GoldEnchantSpec>()

        db.beginTransaction()
        try {
            deletePackInternal(db, packId)

            db.insert("data_packs", null, ContentValues().apply {
                put("pack_id", packId)
                put("name", packName)
                put("version", meta.optString("version", "1.0"))
                put("source_book", sourceBook)
                put("priority", priority)
                put("enabled", 1)
                put("installed_at", System.currentTimeMillis())
            })

            // 1. 武器 (weapons)
            root.optJSONArray("weapons")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val w = arr.getJSONObject(i)
                    val wId = w.optString("id", "${packId}_wpn_$i").ifBlank { "${packId}_wpn_$i" }
                    val rawCat = w.optString("sub_category_ja", w.optString("category", w.optString("sub_category", "ソード")))
                    val subCatJa = weaponCatJa[rawCat] ?: rawCat
                    val subCatEn = weaponCatEn[subCatJa] ?: w.optString("sub_category", "Sword")

                    db.insertWithOnConflict("weapons", null, ContentValues().apply {
                        put("id", wId)
                        put("pack_id", packId)
                        put("name", w.getString("name"))
                        put("sub_category", subCatEn)
                        put("sub_category_ja", subCatJa)
                        put("rank", w.optString("rank", "B"))
                        if (!w.isNull("price")) put("price", w.optInt("price", 100))
                        put("is_magical", if (w.optBoolean("is_magical", false)) 1 else 0)
                        put("description", w.optString("description", ""))
                        put("ext_json", w.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)

                    val modes = w.optJSONArray("modes")
                    if (modes != null && modes.length() > 0) {
                        for (j in 0 until modes.length()) {
                            val m = modes.getJSONObject(j)
                            db.insert("weapon_modes", null, ContentValues().apply {
                                put("weapon_id", wId)
                                put("mode_order", j)
                                put("usage", m.optString("usage", "1H"))
                                put("req_str", m.optInt("req_str", 1))
                                put("hit_mod", m.optInt("hit_mod", 0))
                                put("power_k", m.optInt("power_k", m.optInt("k", 10)))
                                put("crit_c", m.optInt("crit_c", m.optInt("c", 10)))
                                put("extra_db", m.optInt("extra_db", m.optInt("db", 0)))
                                put("range_m", m.optString("range_m", ""))
                            })
                        }
                    } else {
                        db.insert("weapon_modes", null, ContentValues().apply {
                            put("weapon_id", wId)
                            put("mode_order", 0)
                            put("usage", w.optString("usage", "1H"))
                            put("req_str", w.optInt("req_str", 1))
                            put("hit_mod", w.optInt("hit_mod", 0))
                            put("power_k", w.optInt("power_k", w.optInt("k", 10)))
                            put("crit_c", w.optInt("crit_c", w.optInt("c", 10)))
                            put("extra_db", w.optInt("extra_db", w.optInt("db", 0)))
                            put("range_m", w.optString("range_m", ""))
                        })
                    }
                    wCount++
                }
            }

            // 2. 防具・盾 (armors)
            root.optJSONArray("armors")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val a = arr.getJSONObject(i)
                    val aId = a.optString("id", "${packId}_arm_$i").ifBlank { "${packId}_arm_$i" }
                    val rawCat = a.optString("sub_category_ja", a.optString("category", a.optString("sub_category", "非金属鎧")))
                    val subCatJa = armorCatJa[rawCat] ?: rawCat
                    val subCatEn = armorCatEn[subCatJa] ?: a.optString("sub_category", "NonMetalArmor")

                    db.insertWithOnConflict("armors", null, ContentValues().apply {
                        put("id", aId)
                        put("pack_id", packId)
                        put("name", a.getString("name"))
                        put("sub_category", subCatEn)
                        put("sub_category_ja", subCatJa)
                        put("rank", a.optString("rank", "B"))
                        put("req_str", a.optInt("req_str", 1))
                        put("eva_mod", a.optInt("eva_mod", 0))
                        put("def_point", a.optInt("def_point", 1))
                        if (!a.isNull("price")) put("price", a.optInt("price", 100))
                        put("is_magical", if (a.optBoolean("is_magical", false)) 1 else 0)
                        put("description", a.optString("description", ""))
                        put("ext_json", a.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    aCount++
                }
            }

            // 3. 装飾品・ポーション・矢弾・技能道具・地域特産アイテム (items)
            root.optJSONArray("items")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val itObj = arr.getJSONObject(i)
                    val itId = itObj.optString("id", "${packId}_item_$i").ifBlank { "${packId}_item_$i" }
                    val rawCat = itObj.optString("category", "Gear").trim()
                    val slotPart = itObj.optString("slot_part", "").trim()

                    val (normCat, normCatJa, defaultSub) = when {
                        rawCat.equals("Accessory", true) || rawCat == "装飾品" || (slotPart.isNotEmpty() && rawCat == "Gear" && itObj.has("slot_part")) ->
                            Triple("Accessory", "装飾品", slotPart.ifBlank { "任意" })
                        rawCat.equals("Ammunition", true) || rawCat == "矢弾" ->
                            Triple("Ammunition", "矢弾", itObj.optString("sub_category", "矢弾"))
                        rawCat.equals("Potion", true) || rawCat.equals("Medicine", true) || rawCat.contains("薬") || rawCat.contains("ポーション") ->
                            Triple("Gear", "一般装備", "Potion")
                        rawCat.equals("SkillItem", true) || rawCat.contains("技能") ->
                            Triple("Gear", "一般装備", "SkillItem")
                        else ->
                            Triple("Gear", itObj.optString("category_ja", "一般装備"), itObj.optString("sub_category", "AdventuringGear"))
                    }

                    val regionalOnly = itObj.optBoolean("regional_only", false)
                    val forSale = if (regionalOnly) false else itObj.optBoolean("is_for_sale", true)

                    db.insertWithOnConflict("items", null, ContentValues().apply {
                        put("id", itId)
                        put("pack_id", packId)
                        put("name", itObj.getString("name"))
                        put("category", normCat)
                        put("category_ja", normCatJa)
                        put("sub_category", itObj.optString("sub_category", defaultSub))
                        if (slotPart.isNotEmpty()) put("slot_part", slotPart)
                        put("usage", itObj.optString("usage", "-"))
                        if (!itObj.isNull("price")) put("price", itObj.optInt("price", 100))
                        put("is_magical", if (itObj.optBoolean("is_magical", false)) 1 else 0)
                        put("is_for_sale", if (forSale) 1 else 0)
                        put("at_modifier", itObj.optString("at_modifier", ""))
                        put("description", itObj.optString("description", ""))
                        put("ext_json", itObj.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    iCount++
                }
            }

            // 4. 魔物 (monsters)
            root.optJSONArray("monsters")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val mId = m.optString("id", "${packId}_mon_$i").ifBlank { "${packId}_mon_$i" }
                    db.insertWithOnConflict("monsters", null, ContentValues().apply {
                        put("id", mId)
                        put("pack_id", packId)
                        put("category", m.optString("category", "蛮族"))
                        put("level", m.optInt("level", 1))
                        put("name", m.getString("name"))
                        put("intelligence", m.optString("intelligence", "人間並み"))
                        put("perception", m.optString("perception", "五感"))
                        put("reaction", m.optString("reaction", "敵対的"))
                        put("initiative", m.optInt("initiative", 10))
                        put("notoriety", m.optInt("notoriety", 10))
                        if (!m.isNull("weakness_val")) put("weakness_val", m.optInt("weakness_val"))
                        put("weakness", m.optString("weakness", ""))
                        put("vit_res_base", m.optInt("vit_res_base", 0))
                        put("mnd_res_base", m.optInt("mnd_res_base", 0))
                        put("core_part", m.optString("core_part", "本体"))
                        put("description", m.optString("description", ""))
                        put("ext_json", m.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)

                    m.optJSONArray("parts")?.let { pArr ->
                        for (j in 0 until pArr.length()) {
                            val p = pArr.getJSONObject(j)
                            db.insert("monster_parts", null, ContentValues().apply {
                                put("monster_id", mId)
                                put("part_order", j)
                                put("part_name", p.optString("part_name", "本体"))
                                put("part_count", p.optInt("part_count", 1))
                                put("attack_method", p.optString("attack_method", "武器"))
                                if (!p.isNull("hit_base")) put("hit_base", p.optInt("hit_base"))
                                if (!p.isNull("hit_fixed")) put("hit_fixed", p.optInt("hit_fixed"))
                                put("damage_expr", p.optString("damage_expr", "2d"))
                                if (!p.isNull("eva_base")) put("eva_base", p.optInt("eva_base"))
                                if (!p.isNull("eva_fixed")) put("eva_fixed", p.optInt("eva_fixed"))
                                put("def_point", p.optInt("def_point", 0))
                                if (!p.isNull("max_hp")) put("max_hp", p.optInt("max_hp"))
                                put("max_mp", p.optInt("max_mp", 0))
                                put("is_core", if (p.optBoolean("is_core", j == 0)) 1 else 0)
                            })
                        }
                    }
                    mCount++
                }
            }

            // 5. 大陸・地方区分 (macro_regions)
            root.optJSONArray("macro_regions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val mr = arr.getJSONObject(i)
                    val mrId = mr.optString("id", "${packId}_macro_$i").ifBlank { "${packId}_macro_$i" }
                    db.insertWithOnConflict("world_macro_regions", null, ContentValues().apply {
                        put("id", mrId)
                        put("pack_id", packId)
                        put("priority", mr.optInt("priority", priority))
                        put("continent", mr.optString("continent", "アルフレイム大陸"))
                        put("name", mr.getString("name"))
                        put("subtitle", mr.optString("subtitle", ""))
                        put("climate_overview", mr.optString("climate_overview", ""))
                        put("local_gods_json", (mr.optJSONArray("local_gods") ?: JSONArray()).toString())
                        put("map_bounds_json", mr.optJSONObject("map_bounds")?.toString() ?: "{}")
                        put("sort_order", mr.optInt("sort_order", 50 + i))
                        put("ext_json", mr.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    mrCount++
                }
            }

            // 6. ワールド街・地域 (regions)
            root.optJSONArray("regions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val rId = r.optString("id", "${packId}_reg_$i").ifBlank { "${packId}_reg_$i" }
                    val rawX = r.optInt("map_x", 500)
                    val rawY = r.optInt("map_y", 500)
                    val use1000 = r.optInt("coord_scale", if (rawX > 100 || rawY > 100) 1000 else 100) == 1000
                    val extObj = (r.optJSONObject("ext") ?: JSONObject()).apply {
                        if (use1000) put("coord_1000", true)
                    }
                    db.insertWithOnConflict("world_regions", null, ContentValues().apply {
                        put("id", rId)
                        put("pack_id", packId)
                        put("priority", r.optInt("priority", priority))
                        put("macro_region_id", r.optString("macro_region_id", "bullight"))
                        put("name", r.getString("name"))
                        put("epithet", r.optString("epithet", ""))
                        put("region_type", r.optString("region_type", "town"))
                        put("recommended_lv", r.optString("recommended_lv", "1〜5"))
                        put("population", r.optString("population", ""))
                        put("ruler", r.optString("ruler", ""))
                        put("government", r.optString("government", ""))
                        put("has_defense_sword", r.optInt("has_defense_sword", 1))
                        put("danger_level", r.optInt("danger_level", 1))
                        put("map_x", if (use1000) rawX else rawX * 10)
                        put("map_y", if (use1000) rawY else rawY * 10)
                        put("unlocked", if (r.optBoolean("unlocked", true)) 1 else 0)
                        put("climate_culture", r.optString("climate_culture", ""))
                        put("description", r.optString("description", ""))
                        put("tags_json", (r.optJSONArray("tags") ?: JSONArray()).toString())
                        put("abyss_threat_min", r.optInt("abyss_threat_min", 3))
                        put("abyss_threat_max", r.optInt("abyss_threat_max", 8))
                        put("ext_json", extObj.toString())
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    rCount++
                }
            }

            // 7. ショップ・宿屋・ギルド・神殿・工房・闘技場等の施設 (facilities / shops)
            val facArrays = listOfNotNull(root.optJSONArray("facilities"), root.optJSONArray("shops"))
            facArrays.forEach { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.getJSONObject(i)
                    val fId = f.optString("id", "${packId}_fac_${fCount}").ifBlank { "${packId}_fac_${fCount}" }
                    val catsJson = (f.optJSONArray("allowed_kinds") ?: f.optJSONArray("categories") ?: JSONArray()).toString()
                    val specialJson = (f.optJSONArray("special_item_ids") ?: JSONArray()).toString()
                    db.insertWithOnConflict("world_facilities", null, ContentValues().apply {
                        put("id", fId)
                        put("pack_id", packId)
                        put("priority", f.optInt("priority", priority))
                        put("region_id", f.optString("region_id", "bullight_harves"))
                        put("facility_type", f.optString("facility_type", "shop"))
                        put("name", f.getString("name"))
                        put("price_rate", f.optDouble("price_rate", 1.0))
                        put("sell_rate", f.optDouble("sell_rate", 0.5))
                        put("max_rank", f.optString("max_rank", "SS"))
                        put("categories_json", catsJson)
                        put("special_item_ids_json", specialJson)
                        put("exclude_magical", if (f.optBoolean("exclude_magical", false)) 1 else 0)
                        put("description", f.optString("description", ""))
                        put("config_json", f.optJSONObject("config")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    fCount++
                }
            }

            // 8. 街間の移動ルート (routes)
            root.optJSONArray("routes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val rt = arr.getJSONObject(i)
                    val rtId = rt.optString("id", "${packId}_rt_$i").ifBlank { "${packId}_rt_$i" }
                    db.insertWithOnConflict("world_routes", null, ContentValues().apply {
                        put("id", rtId)
                        put("pack_id", packId)
                        put("priority", rt.optInt("priority", priority))
                        put("from_region_id", rt.getString("from_region_id"))
                        put("to_region_id", rt.getString("to_region_id"))
                        put("bidirectional", if (rt.optBoolean("bidirectional", true)) 1 else 0)
                        put("transport_mode", rt.optString("transport_mode", "stagecoach"))
                        put("route_name", rt.optString("route_name", "街道ルート"))
                        put("hours", rt.optInt("hours", 6))
                        put("cost_per_person", rt.optInt("cost_per_person", 0))
                        put("charter_cost_group", rt.optInt("charter_cost_group", 0))
                        put("danger_rate", rt.optInt("danger_rate", 15))
                        put("encounter_tags_json", (rt.optJSONArray("encounter_tags") ?: JSONArray()).toString())
                        put("req_note", rt.optString("req_note", ""))
                        put("description", rt.optString("description", ""))
                        put("ext_json", rt.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    rtCount++
                }
            }

            // 9. 有名人NPC・コネクション (npcs)
            root.optJSONArray("npcs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val n = arr.getJSONObject(i)
                    val nId = n.optString("id", "${packId}_npc_$i").ifBlank { "${packId}_npc_$i" }
                    db.insertWithOnConflict("world_npcs", null, ContentValues().apply {
                        put("id", nId)
                        put("pack_id", packId)
                        put("priority", n.optInt("priority", priority))
                        put("region_id", n.optString("region_id", "bullight_harves"))
                        put("macro_region_id", n.optString("macro_region_id", "bullight"))
                        put("name", n.getString("name"))
                        put("epithet", n.optString("epithet", ""))
                        put("race", n.optString("race", ""))
                        put("gender", n.optString("gender", ""))
                        put("age", n.optString("age", ""))
                        put("role_title", n.optString("role_title", ""))
                        put("alignment", n.optString("alignment", "friendly"))
                        if (!n.isNull("honor_acquaintance") && n.has("honor_acquaintance")) {
                            put("honor_acquaintance", n.optInt("honor_acquaintance"))
                        }
                        if (!n.isNull("honor_friend") && n.has("honor_friend")) {
                            put("honor_friend", n.optInt("honor_friend"))
                        }
                        if (!n.isNull("honor_close_friend") && n.has("honor_close_friend")) {
                            put("honor_close_friend", n.optInt("honor_close_friend"))
                        }
                        put("description", n.optString("description", ""))
                        put("specialty_benefit", n.optString("specialty_benefit", ""))
                        put("ext_json", n.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    nCount++
                }
            }

            root.optJSONArray("scenarios")?.let { sArr ->
                for (i in 0 until sArr.length()) {
                    val so = sArr.optJSONObject(i) ?: continue
                    CustomJsonScenarioDef.fromJson(so, packId)?.let { importedScenarios.add(it) }
                }
            }

            root.optJSONArray("schools")?.let { scArr ->
                for (i in 0 until scArr.length()) {
                    val sco = scArr.optJSONObject(i) ?: continue
                    importedSchools.add(MartialSchoolCatalog.MartialSchoolSpec.fromJson(sco, packId))
                }
            }

            root.optJSONArray("gold_enchantments")?.let { geArr ->
                for (i in 0 until geArr.length()) {
                    val geo = geArr.optJSONObject(i) ?: continue
                    importedGoldEnchants.add(GriffonRoadCampaignEngine.GoldEnchantSpec.fromJson(geo))
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (importedScenarios.isNotEmpty()) {
            ScenarioSaveRepository.upsertCustomScenariosFromPack(sw25Db, packId, importedScenarios)
        }
        if (importedSchools.isNotEmpty()) {
            MartialSchoolCatalog.upsertCustomSchools(sw25Db, packId, importedSchools)
        }
        if (importedGoldEnchants.isNotEmpty()) {
            GriffonRoadCampaignEngine.upsertCustomGoldEnchants(sw25Db, importedGoldEnchants)
        }

        return ImportSummary(
            packId = packId,
            packName = packName,
            priority = priority,
            weaponsAdded = wCount,
            armorsAdded = aCount,
            itemsAdded = iCount,
            monstersAdded = mCount,
            macroRegionsAdded = mrCount,
            regionsAdded = rCount,
            facilitiesAdded = fCount,
            routesAdded = rtCount,
            npcsAdded = nCount,
            scenariosAdded = importedScenarios.size,
            schoolsAdded = importedSchools.size,
            goldEnchantsAdded = importedGoldEnchants.size,
            mapOverlaysAdded = root.optJSONArray("map_overlays")?.let { AlframeHighResAtlasEngine.upsertCustomOverlaysForPack(sw25Db, packId, priority, it) } ?: 0
        )
    }

    fun deletePack(sw25Db: Sw25Database, packId: String) {
        val db = sw25Db.openRuntimeWritable()
        db.beginTransaction()
        try {
            deletePackInternal(db, packId)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        ScenarioSaveRepository.deleteCustomScenariosForPack(sw25Db, packId)
        MartialSchoolCatalog.deleteCustomSchoolsForPack(sw25Db, packId)
        AlframeHighResAtlasEngine.deleteCustomOverlaysForPack(sw25Db, packId)
    }

    private fun deletePackInternal(db: SQLiteDatabase, packId: String) {
        db.execSQL("DELETE FROM weapon_modes WHERE weapon_id IN (SELECT id FROM weapons WHERE pack_id = ?)", arrayOf(packId))
        db.delete("weapons", "pack_id = ?", arrayOf(packId))
        db.delete("armors", "pack_id = ?", arrayOf(packId))
        db.delete("items", "pack_id = ?", arrayOf(packId))
        db.execSQL("DELETE FROM monster_parts WHERE monster_id IN (SELECT id FROM monsters WHERE pack_id = ?)", arrayOf(packId))
        db.delete("monsters", "pack_id = ?", arrayOf(packId))
        try { db.delete("world_npcs", "pack_id = ?", arrayOf(packId)) } catch (_: Exception) {}
        try { db.delete("world_routes", "pack_id = ?", arrayOf(packId)) } catch (_: Exception) {}
        db.delete("world_facilities", "pack_id = ?", arrayOf(packId))
        db.delete("world_regions", "pack_id = ?", arrayOf(packId))
        try { db.delete("world_macro_regions", "pack_id = ?", arrayOf(packId)) } catch (_: Exception) {}
        db.delete("data_packs", "pack_id = ?", arrayOf(packId))
    }

    /**
     * 今後の地域サプリメント（例：ブルライト博物誌・ドーデン博物誌・ケルディオン拡張等）や
     * オリジナル街・移動路・NPC・地域特産品を追加・上書きできる v3 拡張テンプレートJSON
     */
    fun buildSampleModTemplateJson(): String = JSONObject().apply {
        put("pack", JSONObject().apply {
            put("pack_id", "supp_region_seabreeze_v1")
            put("name", "地域拡張サンプル：潮風の港町シーブリーズ（サプリ優先度100対応）")
            put("version", "1.0")
            put("source_book", "地域拡張サプリメント / Custom MOD")
            put("is_official_supplement", true)
            put("priority", 100)
        })
        put("regions", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "bullight_seabreeze")
                put("macro_region_id", "bullight")
                put("epithet", "“珊瑚の港”")
                put("name", "シーブリーズ")
                put("region_type", "town")
                put("recommended_lv", "2〜8")
                put("population", "約1万2,000人")
                put("ruler", "港長マチルダ・ヴェール")
                put("government", "船乗り組合自治")
                put("has_defense_sword", 1)
                put("danger_level", 1)
                put("coord_scale", 1000)
                put("map_x", 228)
                put("map_y", 848)
                put("climate_culture", "オーランドレック海の白砂と珊瑚礁に面した温暖な港町。新鮮な魚介市と海賊警戒の自警船団で知られる。")
                put("description", "ハーヴェス王国の西に位置する中継港。海外の珍しい武具や珊瑚細工の地域特産品が取引される。")
                put("tags", JSONArray().apply {
                    put("珊瑚細工")
                    put("沿岸魔船艇")
                    put("地域拡張サンプル")
                })
                put("abyss_threat_min", 3)
                put("abyss_threat_max", 8)
            })
        })
        put("facilities", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_shop_seabreeze_market")
                put("region_id", "bullight_seabreeze")
                put("facility_type", "shop")
                put("name", "潮風バザール（港町限定特産あり・5%OFF）")
                put("price_rate", 0.95)
                put("sell_rate", 0.5)
                put("max_rank", "A")
                put("allowed_kinds", JSONArray())
                put("special_item_ids", JSONArray().apply {
                    put("mod_wpn_coral_cutlass")
                    put("mod_acc_sailor_compass")
                    put("mod_item_spiced_ration")
                })
                put("config", JSONObject().apply {
                    put("bargain_abyss", true)
                    put("merge_special_items", true)
                })
                put("description", "シーブリーズ限定の珊瑚刀や羅針盤を扱う港町バザール。")
            })
            put(JSONObject().apply {
                put("id", "mod_inn_seabreeze")
                put("region_id", "bullight_seabreeze")
                put("facility_type", "inn")
                put("name", "海鳴り亭（新鮮魚介の船乗り宿）")
                put("description", "オーランドレック海の波音を聞きながら休める旅籠。")
            })
        })
        put("routes", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_rt_harves_seabreeze_ship")
                put("from_region_id", "bullight_harves")
                put("to_region_id", "bullight_seabreeze")
                put("bidirectional", true)
                put("transport_mode", "ship")
                put("route_name", "ハーヴェス〜シーブリーズ沿岸快速魔船艇")
                put("hours", 4)
                put("cost_per_person", 50)
                put("danger_rate", 10)
                put("encounter_tags", JSONArray().apply { put("蛮族") })
                put("description", "オーランドレック海沿岸を4時間で結ぶ連絡船。")
            })
        })
        put("npcs", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_npc_matilda")
                put("region_id", "bullight_seabreeze")
                put("macro_region_id", "bullight")
                put("name", "マチルダ・ヴェール")
                put("epithet", "“白波の舵手”")
                put("race", "人間")
                put("gender", "女")
                put("age", "42歳")
                put("role_title", "シーブリーズ港長")
                put("alignment", "friendly")
                put("honor_acquaintance", 100)
                put("honor_friend", 250)
                put("honor_close_friend", 500)
                put("description", "元冒険者の女船長にして港町の顔役。西の海賊艦隊の動向に詳しい。")
                put("specialty_benefit", "沿岸船便の手配・海上魔域の情報提供")
            })
        })
        put("weapons", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_wpn_coral_cutlass")
                put("name", "コーラルカトラス")
                put("sub_category_ja", "ソード")
                put("rank", "B")
                put("price", 680)
                put("is_magical", true)
                put("description", "【地域特産/シーブリーズ】珊瑚の魔力を宿した海賊刀。")
                put("modes", JSONArray().apply {
                    put(JSONObject().apply {
                        put("usage", "1H")
                        put("req_str", 11)
                        put("hit_mod", 1)
                        put("power_k", 14)
                        put("crit_c", 10)
                        put("extra_db", 0)
                    })
                })
            })
        })
        put("items", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_acc_sailor_compass")
                put("name", "星読みの羅針盤")
                put("category", "Accessory")
                put("slot_part", "腰")
                put("price", 1200)
                put("is_magical", true)
                put("regional_only", true)
                put("at_modifier", "@先制+1")
                put("description", "【地域特産/シーブリーズ】装備中、先制判定+1（@先制+1）。")
            })
            put(JSONObject().apply {
                put("id", "mod_item_spiced_ration")
                put("name", "港町特製スパイス携帯食（1週間分）")
                put("category", "Gear")
                put("sub_category", "CampingGear")
                put("price", 60)
                put("is_magical", false)
                put("regional_only", true)
                put("description", "【地域特産/シーブリーズ】潮風と香辛料で仕上げた日持ち抜群の保存食。")
            })
        })
    }.toString(2)
}
