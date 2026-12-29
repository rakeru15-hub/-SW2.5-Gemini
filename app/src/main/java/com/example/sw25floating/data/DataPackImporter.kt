package com.example.sw25floating.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

/**
 * MODパック（JSONデータパック v2）インポーター＆テンプレート生成器
 * - 武器 (`weapons`), 防具・盾 (`armors`), 装飾品・消耗品・矢弾・一般アイテム (`items`),
 *   魔物 (`monsters`), ワールド地域 (`regions`), ショップ／宿屋／ギルド／闘技場施設 (`facilities`) を一括取込・削除可能
 */
object DataPackImporter {

    data class ImportSummary(
        val packId: String,
        val packName: String = "",
        val weaponsAdded: Int = 0,
        val armorsAdded: Int = 0,
        val itemsAdded: Int = 0,
        val monstersAdded: Int = 0,
        val regionsAdded: Int = 0,
        val facilitiesAdded: Int = 0
    ) {
        fun toDisplayMessage(): String {
            val parts = mutableListOf<String>()
            if (weaponsAdded > 0) parts.add("武器:$weaponsAdded")
            if (armorsAdded > 0) parts.add("防具:$armorsAdded")
            if (itemsAdded > 0) parts.add("アイテム/装飾:$itemsAdded")
            if (monstersAdded > 0) parts.add("魔物:$monstersAdded")
            if (regionsAdded > 0) parts.add("地域:$regionsAdded")
            if (facilitiesAdded > 0) parts.add("施設/店:$facilitiesAdded")
            val detail = if (parts.isEmpty()) "0件" else parts.joinToString(" / ")
            val title = packName.ifBlank { packId }
            return "MODパック「$title」を導入しました（$detail）"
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
        val db = sw25Db.openRuntimeWritable()

        var wCount = 0
        var aCount = 0
        var iCount = 0
        var mCount = 0
        var rCount = 0
        var fCount = 0

        db.beginTransaction()
        try {
            deletePackInternal(db, packId)

            db.insert("data_packs", null, ContentValues().apply {
                put("pack_id", packId)
                put("name", packName)
                put("version", meta.optString("version", "1.0"))
                put("source_book", meta.optString("source_book", "MOD"))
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
                        // 単一モード省略記法にも対応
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

            // 3. 装飾品・ポーション・矢弾・技能道具・一般アイテム (items)
            root.optJSONArray("items")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val itObj = arr.getJSONObject(i)
                    val itId = itObj.optString("id", "${packId}_item_$i").ifBlank { "${packId}_item_$i" }
                    val rawCat = itObj.optString("category", "Gear").trim()
                    val slotPart = itObj.optString("slot_part", "").trim()

                    val (normCat, normCatJa, defaultSub) = when {
                        rawCat.equals("Accessory", true) || rawCat == "装飾品" || slotPart.isNotEmpty() && rawCat == "Gear" && itObj.has("slot_part") ->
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
                        put("is_for_sale", if (itObj.optBoolean("is_for_sale", true)) 1 else 0)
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
                                put("is_core", if (p.optBoolean("is_core", false)) 1 else 0)
                            })
                        }
                    }
                    mCount++
                }
            }

            // 5. ワールド地域 (regions)
            root.optJSONArray("regions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    val rId = r.optString("id", "${packId}_reg_$i").ifBlank { "${packId}_reg_$i" }
                    db.insertWithOnConflict("world_regions", null, ContentValues().apply {
                        put("id", rId)
                        put("pack_id", packId)
                        put("name", r.getString("name"))
                        put("region_type", r.optString("region_type", "town"))
                        put("recommended_lv", r.optString("recommended_lv", "1〜5"))
                        put("map_x", r.optInt("map_x", 50))
                        put("map_y", r.optInt("map_y", 50))
                        put("unlocked", if (r.optBoolean("unlocked", true)) 1 else 0)
                        put("description", r.optString("description", ""))
                        put("ext_json", r.optJSONObject("ext")?.toString() ?: "{}")
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    rCount++
                }
            }

            // 6. ショップ・宿屋・ギルド・闘技場等の施設 (facilities / shops)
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
                        put("region_id", f.optString("region_id", "region_adventurer_city"))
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

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        return ImportSummary(
            packId = packId,
            packName = packName,
            weaponsAdded = wCount,
            armorsAdded = aCount,
            itemsAdded = iCount,
            monstersAdded = mCount,
            regionsAdded = rCount,
            facilitiesAdded = fCount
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
    }

    private fun deletePackInternal(db: SQLiteDatabase, packId: String) {
        db.execSQL("DELETE FROM weapon_modes WHERE weapon_id IN (SELECT id FROM weapons WHERE pack_id = ?)", arrayOf(packId))
        db.delete("weapons", "pack_id = ?", arrayOf(packId))
        db.delete("armors", "pack_id = ?", arrayOf(packId))
        db.delete("items", "pack_id = ?", arrayOf(packId))
        db.execSQL("DELETE FROM monster_parts WHERE monster_id IN (SELECT id FROM monsters WHERE pack_id = ?)", arrayOf(packId))
        db.delete("monsters", "pack_id = ?", arrayOf(packId))
        db.delete("world_facilities", "pack_id = ?", arrayOf(packId))
        db.delete("world_regions", "pack_id = ?", arrayOf(packId))
        db.delete("data_packs", "pack_id = ?", arrayOf(packId))
    }

    /**
     * スマホから書き出して編集・そのまま再取込できるサンプルMODパックJSONテンプレート
     */
    fun buildSampleModTemplateJson(): String = JSONObject().apply {
        put("pack", JSONObject().apply {
            put("pack_id", "mod_seabreeze_sample_v1")
            put("name", "港町シーブリーズ＆オリジナル装備MOD")
            put("version", "1.0")
            put("source_book", "Custom MOD")
        })
        put("regions", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_region_seabreeze")
                put("name", "交易港シーブリーズ")
                put("region_type", "town")
                put("recommended_lv", "2〜7")
                put("map_x", 78)
                put("map_y", 74)
                put("description", "外洋船が集まる港町。海外の珍しい武具や装飾品が取引される。")
            })
        })
        put("facilities", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_shop_seabreeze_market")
                put("region_id", "mod_region_seabreeze")
                put("facility_type", "shop")
                put("name", "潮風バザール（港町限定品あり・5%OFF）")
                put("price_rate", 0.95)
                put("sell_rate", 0.5)
                put("max_rank", "A")
                put("allowed_kinds", JSONArray())
                put("special_item_ids", JSONArray().apply {
                    put("mod_wpn_coral_cutlass")
                    put("mod_acc_sailor_compass")
                })
                put("description", "港町限定の武器や装飾品を扱う交易市場。")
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
                put("description", "珊瑚の魔力を宿した海賊刀。水中ペナルティを軽減する。")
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
        put("armors", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "mod_arm_sea_leather")
                put("name", "シーサーペントコート")
                put("sub_category_ja", "非金属鎧")
                put("rank", "A")
                put("req_str", 9)
                put("eva_mod", 1)
                put("def_point", 4)
                put("price", 1450)
                put("is_magical", false)
                put("description", "海竜の革で仕立てた軽くて丈夫な外套。")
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
                put("is_for_sale", false)
                put("at_modifier", "@先制+1 @探索+1")
                put("description", "潮風バザール限定品。装備中、先制判定+1（@先制+1）。")
            })
            put(JSONObject().apply {
                put("id", "mod_item_spiced_ration")
                put("name", "港町特製スパイス携帯食")
                put("category", "Potion")
                put("price", 60)
                put("is_magical", false)
                put("is_for_sale", true)
                put("description", "10分休憩時に食べるとHPを5点回復する特製携行食。")
            })
        })
    }.toString(2)
}
