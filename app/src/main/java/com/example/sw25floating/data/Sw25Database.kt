package com.example.sw25floating.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileOutputStream

/**
 * 2層SQLite統合マネージャー
 * - sw25_master.db : assets同梱の読み取り専用マスタ（v13 / ET・ML・MA・AR・OPB・グランゼール・ヴァイスシティサプリ優先＋ルルブDXラクシア世界収録）
 * - sw25_runtime.db : PC・プリセット6枠・設定KV・戦闘セッション・地域サプリ/MODパック（priority優先上書き・拡張）永続保存（v4）
 */
class Sw25Database private constructor(private val appContext: Context) {

    companion object {
        private const val MASTER_DB_NAME = "sw25_master.db"
        private const val MASTER_ASSET_VERSION = 25
        private const val PREF_META = "sw25_db_meta"
        private const val PREF_KEY_VER = "master_asset_version"

        val LEGACY_REGION_ALIASES = mapOf(
            "region_adventurer_city" to "bullight_harves",
            "region_frontier_village" to "bullight_dikehorn",
            "region_royal_capital" to "dorden_kingsfall"
        )

        @Volatile
        private var instance: Sw25Database? = null

        fun getInstance(context: Context): Sw25Database =
            instance ?: synchronized(this) {
                instance ?: Sw25Database(context.applicationContext).also { instance = it }
            }
    }

    private val runtimeHelper = RuntimeDbHelper(appContext)
    private var masterDb: SQLiteDatabase? = null

    @Synchronized
    fun openMaster(): SQLiteDatabase {
        masterDb?.let { if (it.isOpen) return it }
        val dbFile = appContext.getDatabasePath(MASTER_DB_NAME)
        val prefs = appContext.getSharedPreferences(PREF_META, Context.MODE_PRIVATE)
        val installedVer = prefs.getInt(PREF_KEY_VER, 0)

        if (!dbFile.exists() || installedVer < MASTER_ASSET_VERSION) {
            dbFile.parentFile?.mkdirs()
            appContext.assets.open(MASTER_DB_NAME).use { input ->
                FileOutputStream(dbFile).use { output -> input.copyTo(output) }
            }
            prefs.edit().putInt(PREF_KEY_VER, MASTER_ASSET_VERSION).apply()
        }
        return SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY).also {
            masterDb = it
        }
    }

    fun openRuntimeWritable(): SQLiteDatabase = runtimeHelper.writableDatabase
    fun openRuntimeReadable(): SQLiteDatabase = runtimeHelper.readableDatabase

    fun resolveCanonicalRegionId(rawRegionId: String): String {
        val trimmed = rawRegionId.trim()
        if (trimmed.isEmpty()) return "bullight_harves"
        val regions = loadWorldRegions()
        if (regions.any { it.id == trimmed }) return trimmed
        val mapped = LEGACY_REGION_ALIASES[trimmed]
        if (mapped != null && regions.any { it.id == mapped }) return mapped
        return regions.firstOrNull()?.id ?: "bullight_harves"
    }

    // =========================================================================
    // マスタ＋ランタイムMOD統合参照 API
    // =========================================================================
    fun loadRatingTable(): Map<Int, IntArray> {
        val map = HashMap<Int, IntArray>(101)
        openMaster().rawQuery(
            "SELECT rating, d2, d3, d4, d5, d6, d7, d8, d9, d10, d11, d12 FROM rating_table ORDER BY rating",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val r = c.getInt(0)
                val arr = IntArray(11) { idx -> c.getInt(idx + 1) }
                map[r] = arr
            }
        }
        return map
    }

    fun loadRaces(): List<MasterRace> {
        val out = mutableListOf<MasterRace>()
        openMaster().rawQuery(
            """
            SELECT id, name, taint, base_tec, base_phy, base_spi,
                   COALESCE(dice_a,'2d'), COALESCE(dice_b,'2d'), COALESCE(dice_c,'2d'),
                   COALESCE(dice_d,'2d'), COALESCE(dice_e,'2d'), COALESCE(dice_f,'2d'),
                   COALESCE(initial_languages_json,'[]'), COALESCE(features_json,'[]'),
                   COALESCE(unselectable_skills_json,'[]')
            FROM races ORDER BY rowid
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MasterRace(
                        id = c.getString(0),
                        name = c.getString(1),
                        taint = c.getInt(2),
                        baseTec = c.getInt(3),
                        basePhy = c.getInt(4),
                        baseSpi = c.getInt(5),
                        diceA = c.getString(6),
                        diceB = c.getString(7),
                        diceC = c.getString(8),
                        diceD = c.getString(9),
                        diceE = c.getString(10),
                        diceF = c.getString(11),
                        languagesJson = c.getString(12),
                        featuresJson = c.getString(13),
                        unselectableSkillsJson = c.getString(14)
                    )
                )
            }
        }
        return out
    }

    fun loadAdventurerSkills(): List<MasterSkill> {
        val out = mutableListOf<MasterSkill>()
        openMaster().rawQuery(
            """
            SELECT id, name, COALESCE(category,''), COALESCE(exp_table,'B'), COALESCE(yuto_key,'')
            FROM skills WHERE skill_kind = 'adventurer' ORDER BY rowid
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(MasterSkill(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4)))
            }
        }
        return out
    }

    fun loadCreationRows(tableGroup: String, tableName: String? = null): List<MasterCreationRow> {
        val out = mutableListOf<MasterCreationRow>()
        val sql = if (tableName != null) {
            """
            SELECT id, COALESCE(pack_id,'core_v2'), table_group, table_name, COALESCE(roll_key,''), entry_json
            FROM creation_tables
            WHERE table_group = ? AND table_name = ?
            ORDER BY id
            """.trimIndent()
        } else {
            """
            SELECT id, COALESCE(pack_id,'core_v2'), table_group, table_name, COALESCE(roll_key,''), entry_json
            FROM creation_tables
            WHERE table_group = ?
            ORDER BY id
            """.trimIndent()
        }
        val args = if (tableName != null) arrayOf(tableGroup, tableName) else arrayOf(tableGroup)
        openMaster().rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MasterCreationRow(
                        id = c.getInt(0),
                        packId = c.getString(1),
                        tableGroup = c.getString(2),
                        tableName = c.getString(3),
                        rollKey = c.getString(4),
                        entryJson = c.getString(5)
                    )
                )
            }
        }
        return out
    }

    fun loadGeneralSkillNames(): List<String> {
        val out = mutableListOf<String>()
        openMaster().rawQuery(
            "SELECT name FROM skills WHERE skill_kind != 'adventurer' ORDER BY name",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val raw = c.getString(0).trim()
                val cleaned = if (raw.endsWith("技能") && raw.length > 2) raw.removeSuffix("技能") else raw
                if (cleaned.isNotBlank()) out.add(cleaned)
            }
        }
        return out
    }

    fun loadGodNames(): List<String> {
        val out = mutableListOf<String>()
        openMaster().rawQuery(
            "SELECT name FROM gods ORDER BY rowid",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0).trim()
                if (name.isNotBlank()) out.add(name)
            }
        }
        return out
    }

    fun loadGodRanksMap(): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        openMaster().rawQuery(
            "SELECT name, COALESCE(rank, '大神') FROM gods ORDER BY rowid",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0).trim()
                if (name.isNotBlank()) map[name] = c.getString(1).trim()
            }
        }
        return map
    }

    fun loadGodEtMaximsMap(): Map<String, List<String>> {
        val map = LinkedHashMap<String, List<String>>()
        try {
            openMaster().rawQuery("SELECT name, COALESCE(ext_json, '{}') FROM gods ORDER BY rowid", null).use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0).trim()
                    val ext = c.getString(1)
                    if (name.isNotBlank() && ext.contains("et_maxims")) {
                        val arr = org.json.JSONObject(ext).optJSONArray("et_maxims")
                        if (arr != null && arr.length() > 0) {
                            val list = (0 until arr.length()).map { arr.optString(it, "").trim() }.filter { it.isNotEmpty() }
                            if (list.isNotEmpty()) map[name] = list
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return map
    }

    private fun inferAccessorySlotPart(id: String, rawPart: String): String {
        val trimmed = rawPart.trim()
        if (trimmed.isNotBlank()) return trimmed
        return when {
            id == "gear_other_alchemy_kit" -> "右手/左手/腰/他"
            id == "gear_other_magic_catalyst" -> "右手/左手/他"
            id == "gear_other_quiver" || id == "gear_skill_ebira" ||
                id == "gear_skill_gunbelt" || id == "gear_magitech_magisphere_medium" -> "背中/腰/他"
            id == "gear_magitech_magisphere_large" -> "背中/他"
            id == "gear_skill_bullet_slinger" -> "足/他"
            id == "gear_skill_bullet_pouch" -> "背中/腰/足/他"
            id == "gear_other_holy_symbol" || id == "gear_skill_item_holy_symbol_of_purification" ||
                id == "gear_magitech_magisphere_small" || id == "gear_skill_fairy_gem" ||
                id == "gear_skill_gem_case" -> "任意"
            id.startsWith("accessory_head_") -> "頭"
            id.startsWith("accessory_face_") -> "顔"
            id.startsWith("accessory_ear_") -> "耳"
            id.startsWith("accessory_neck_") -> "首"
            id.startsWith("accessory_back_") -> "背中"
            id.startsWith("accessory_hand_") -> "手"
            id.startsWith("accessory_waist_") -> "腰"
            id.startsWith("accessory_feet_") -> "足"
            id.startsWith("accessory_other_") -> "他"
            else -> "任意"
        }
    }

    /**
     * 装飾品＋装備可能技能アイテム（聖印・矢筒・ガンベルト・アルケミーキット等）をマスタDB＋MODパックから統合ロード
     */
    fun loadAccessories(): List<MasterAccessory> {
        val byId = LinkedHashMap<String, MasterAccessory>()

        openMaster().rawQuery(
            """
            SELECT id, name, COALESCE(slot_part, ''), price, COALESCE(is_magical, 0),
                   COALESCE(description, ''), COALESCE(pack_id, 'master')
            FROM items
            WHERE category = 'Accessory'
               OR category_ja = '装飾品'
               OR (slot_part IS NOT NULL AND TRIM(slot_part) != '')
               OR id IN (
                   'gear_other_holy_symbol',
                   'gear_skill_item_holy_symbol_of_purification',
                   'gear_other_alchemy_kit',
                   'gear_other_quiver'
               )
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                byId[id] = MasterAccessory(
                    id = id,
                    name = c.getString(1),
                    slotPart = inferAccessorySlotPart(id, c.getString(2)),
                    price = if (c.isNull(3)) null else c.getInt(3),
                    isMagical = c.getInt(4) == 1,
                    description = c.getString(5),
                    atModifier = "",
                    packId = c.getString(6)
                )
            }
        }

        openRuntimeReadable().rawQuery(
            """
            SELECT id, name, COALESCE(slot_part, ''), price, COALESCE(is_magical, 0),
                   COALESCE(description, ''), COALESCE(at_modifier, ''), COALESCE(pack_id, 'mod')
            FROM items
            WHERE category = 'Accessory'
               OR category_ja = '装飾品'
               OR (slot_part IS NOT NULL AND TRIM(slot_part) != '')
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                byId[id] = MasterAccessory(
                    id = id,
                    name = c.getString(1),
                    slotPart = inferAccessorySlotPart(id, c.getString(2)),
                    price = if (c.isNull(3)) null else c.getInt(3),
                    isMagical = c.getInt(4) == 1,
                    description = c.getString(5),
                    atModifier = c.getString(6),
                    packId = c.getString(7)
                )
            }
        }

        return byId.values.sortedWith(Sw25EquipSort.accessoryComparator)
    }

    fun loadWeaponRangeMetersMap(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        try {
            openMaster().rawQuery(
                "SELECT w.name, COALESCE(m.range_m, '') FROM weapons w JOIN weapon_modes m ON w.id = m.weapon_id WHERE m.range_m IS NOT NULL AND TRIM(m.range_m) != ''",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0)?.trim().orEmpty()
                    val r = c.getString(1)?.trim().orEmpty()
                    if (n.isNotEmpty() && r.isNotEmpty()) out[n] = r
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun searchWeapons(query: String = "", limit: Int = 600): List<MasterWeapon> {
        val byKey = LinkedHashMap<String, MasterWeapon>()
        val like = "%${query.trim()}%"
        val sql = """
            SELECT w.id, w.name, w.sub_category, COALESCE(w.sub_category_ja, ''), COALESCE(w.rank, ''),
                   m.usage, m.req_str, m.hit_mod, m.power_k, m.crit_c, m.extra_db, w.price,
                   COALESCE(w.is_magical, 0), COALESCE(w.description, ''), COALESCE(w.pack_id, 'master')
            FROM weapons w
            JOIN weapon_modes m ON w.id = m.weapon_id
            WHERE w.name LIKE ? OR w.sub_category LIKE ? OR w.sub_category_ja LIKE ?
            ORDER BY w.name, m.mode_order
            LIMIT ?
        """.trimIndent()

        fun queryDb(db: SQLiteDatabase, replaceExistingWeapon: Boolean) {
            val replacedWeaponIds = HashSet<String>()
            db.rawQuery(sql, arrayOf(like, like, like, limit.toString())).use { c ->
                while (c.moveToNext()) {
                    val wId = c.getString(0)
                    val usage = c.getString(5)
                    if (replaceExistingWeapon && replacedWeaponIds.add(wId)) {
                        val toRemove = byKey.keys.filter { it.startsWith("$wId::") }
                        toRemove.forEach { byKey.remove(it) }
                    }
                    byKey["$wId::$usage"] = MasterWeapon(
                        id = wId,
                        name = c.getString(1),
                        categoryEn = c.getString(2),
                        categoryJa = c.getString(3),
                        rank = c.getString(4),
                        usage = usage,
                        reqStr = c.getInt(6),
                        hit = c.getInt(7),
                        k = c.getInt(8),
                        c = c.getInt(9),
                        db = c.getInt(10),
                        price = if (c.isNull(11)) null else c.getInt(11),
                        isMagical = c.getInt(12) == 1,
                        description = c.getString(13),
                        packId = c.getString(14)
                    )
                }
            }
        }
        queryDb(openMaster(), replaceExistingWeapon = false)
        queryDb(openRuntimeReadable(), replaceExistingWeapon = true)
        return byKey.values.sortedWith(Sw25EquipSort.weaponComparator)
    }

    fun searchArmors(query: String = "", limit: Int = 300): List<MasterArmor> {
        val byId = LinkedHashMap<String, MasterArmor>()
        val like = "%${query.trim()}%"
        val sql = """
            SELECT id, name, sub_category, COALESCE(sub_category_ja, ''), COALESCE(rank, ''),
                   req_str, eva_mod, def_point, price, COALESCE(is_magical, 0),
                   COALESCE(description, ''), COALESCE(pack_id, 'master')
            FROM armors
            WHERE name LIKE ? OR sub_category LIKE ? OR sub_category_ja LIKE ?
            ORDER BY name
            LIMIT ?
        """.trimIndent()

        fun queryDb(db: SQLiteDatabase) {
            db.rawQuery(sql, arrayOf(like, like, like, limit.toString())).use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    byId[id] = MasterArmor(
                        id = id,
                        name = c.getString(1),
                        categoryEn = c.getString(2),
                        categoryJa = c.getString(3),
                        rank = c.getString(4),
                        reqStr = c.getInt(5),
                        eva = c.getInt(6),
                        def = c.getInt(7),
                        price = if (c.isNull(8)) null else c.getInt(8),
                        isMagical = c.getInt(9) == 1,
                        description = c.getString(10),
                        packId = c.getString(11)
                    )
                }
            }
        }
        queryDb(openMaster())
        queryDb(openRuntimeReadable())
        return byId.values.sortedWith(Sw25EquipSort.armorComparator)
    }

    /**
     * ショップ画面用：武器（1武器1商品として全用法集約）・鎧・盾・装飾品・薬草ポーション・矢弾・技能道具・一般装備・地域特産品を統合ロード
     */
    fun loadShopCatalogItems(): List<MasterShopItem> {
        val catalog = LinkedHashMap<String, MasterShopItem>()

        // 流派専用装備・栄光アイテム・非売加工証フラグを ext_json から事前取得
        data class ItemSchoolExtMeta(
            val schoolId: String = "",
            val honorCost: Int = 0,
            val notNormalShelf: Boolean = false,
            val requiredSpoilName: String = "",
            val requiredSpoilCount: Int = 0
        )
        val extMetaMap = HashMap<String, ItemSchoolExtMeta>()
        val modificationOnlyIds = setOf(
            "ma_itm_war_banner_emblem",
            "ma_itm_shield_emblem",
            "bm_itm_flex_grip_kit",
            "bl_itm_pullback_rope",
            "bl_itm_golden_tassel",
            "bl_itm_cotton_cushion"
        )
        for (tbl in listOf("weapons", "armors", "items")) {
            try {
                openMaster().rawQuery("SELECT id, COALESCE(ext_json,'{}') FROM $tbl", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val rawExt = c.getString(1)
                        val o = try { JSONObject(rawExt) } catch (_: Exception) { JSONObject() }
                        val scId = o.optString("school_id", "").trim()
                        val hCost = o.optInt("honor_cost", 0)
                        val spName = o.optString("required_spoil_name", "").trim()
                        val spCnt = o.optInt("required_spoil_count", 0)
                        val noSale = o.optBoolean("no_for_sale", false) ||
                            o.optBoolean("arena_glory_item", false) ||
                            id in modificationOnlyIds
                        if (scId.isNotEmpty() || hCost > 0 || noSale || spCnt > 0) {
                            extMetaMap[id] = ItemSchoolExtMeta(scId, hCost, noSale, spName, spCnt)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 1. 武器（weapon_id 単位で用法を1行にまとめる）
        val allModes = searchWeapons("", limit = 1000)
        allModes.groupBy { it.id }.forEach { (wId, modes) ->
            val first = modes.first()
            if (first.name in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES) return@forEach
            val price = first.price
            val meta = extMetaMap[wId]
            val schoolId = meta?.schoolId.orEmpty()
            // 流派専用装備は一般の全国共通棚には並べず、該当流派の地域ショップ／道場でのみ取り扱う
            val forSale = schoolId.isEmpty() &&
                meta?.notNormalShelf != true &&
                price != null && price > 0 && !first.description.contains("非売品")
            val modesSummary = modes.joinToString(" / ") { m ->
                val hitS = if (m.hit >= 0) "+${m.hit}" else "${m.hit}"
                val dbS = if (m.db != 0) " D${if (m.db > 0) "+${m.db}" else "${m.db}"}" else ""
                "${m.usage}:必${m.reqStr} 命$hitS k${m.k}@${m.c}$dbS"
            }
            val minReqStr = modes.minOfOrNull { it.reqStr } ?: 0
            catalog[wId] = MasterShopItem(
                id = wId,
                name = first.name,
                kind = "weapon",
                subCategoryJa = first.displayCategory,
                rank = first.displayRank,
                basePrice = price ?: 0,
                reqStr = minReqStr,
                isMagical = first.isMagical,
                isForSale = forSale,
                statsSummary = "〈${first.displayCategory}〉 $modesSummary",
                description = first.description,
                packId = first.packId,
                requiredSchoolId = schoolId,
                requiredHonorCost = meta?.honorCost ?: 0
            )
        }

        // 2. 防具（鎧・盾）
        searchArmors("", limit = 500).forEach { a ->
            val price = a.price
            val isShield = a.displayCategory == "盾"
            val evaS = if (a.eva >= 0) "+${a.eva}" else "${a.eva}"
            val meta = extMetaMap[a.id]
            val schoolId = meta?.schoolId.orEmpty()
            val forSale = schoolId.isEmpty() &&
                meta?.notNormalShelf != true &&
                price != null && price > 0 && !a.description.contains("非売品")
            catalog[a.id] = MasterShopItem(
                id = a.id,
                name = a.name,
                kind = if (isShield) "shield" else "armor",
                subCategoryJa = a.displayCategory,
                rank = a.displayRank,
                basePrice = price ?: 0,
                reqStr = a.reqStr,
                isMagical = a.isMagical,
                isForSale = forSale,
                statsSummary = "〈${a.displayCategory}〉 必筋:${a.reqStr}  防護点:${a.def}  回避:$evaS",
                description = a.description,
                packId = a.packId,
                requiredSchoolId = schoolId,
                requiredHonorCost = meta?.honorCost ?: 0
            )
        }

        // 3. アイテム（装飾品・矢弾・ポーション・薬品・技能道具・冒険道具・地域特産・MOD追加アイテム）
        val skillGearIds = setOf(
            "gear_other_holy_symbol",
            "gear_skill_item_holy_symbol_of_purification",
            "gear_other_magic_catalyst",
            "gear_other_alchemy_kit",
            "gear_other_fairy_contract_jewel",
            "gear_other_instrument",
            "gear_other_quiver",
            "gear_other_ammunition_pouch"
        )

        fun descContainsGolem(itemId: String): Boolean =
            itemId.contains("twig_of_intellect") || itemId.contains("stone_of_life") ||
                itemId.contains("crystal_of_magic") || itemId.startsWith("golem_")

        fun classifyItemKindAndSubCat(
            id: String,
            name: String,
            category: String,
            categoryJa: String,
            subCategory: String,
            slotPart: String
        ): Pair<String, String> {
            if (id.startsWith("acc_ma_geograph_") || id.startsWith("acc_ma_gunshi_") ||
                id.startsWith("acc_ma_meisei_gunshi_") || id.startsWith("acc_ma_eiyo_gunshi_") ||
                id == "acc_ma_kabi_houseki_kazari" ||
                id.startsWith("gear_skill_")
            ) {
                return "skill_item" to "技能用アイテム"
            }
            if (category == "Accessory" || categoryJa == "装飾品") {
                val rawPart = inferAccessorySlotPart(id, slotPart)
                val normalizedPart = when {
                    rawPart == "右手/左手" || rawPart == "手" -> "手"
                    rawPart in Sw25EquipSort.ACCESSORY_SUB_CATEGORIES -> rawPart
                    rawPart.contains("頭") -> "頭"
                    rawPart.contains("顔") -> "顔"
                    rawPart.contains("耳") -> "耳"
                    rawPart.contains("首") -> "首"
                    rawPart.contains("背中") -> "背中"
                    rawPart.contains("手") -> "手"
                    rawPart.contains("腰") -> "腰"
                    rawPart.contains("足") -> "足"
                    rawPart.contains("他") -> "他"
                    else -> "任意"
                }
                return "accessory" to normalizedPart
            }
            if (category == "Ammunition" || categoryJa == "矢弾") {
                val subJa = when (subCategory) {
                    "Bow" -> "ボウ用矢"
                    "Crossbow" -> "クロスボウ太矢"
                    "Bow/Crossbow" -> "矢／太矢共通"
                    "Gun" -> "ガン用弾丸"
                    else -> subCategory.ifBlank { "矢／太矢共通" }
                }
                return "ammo" to subJa
            }
            if (id in skillGearIds) {
                return "skill_item" to "技能用アイテム"
            }
            if (name.startsWith("魔晶石") || name.startsWith("消魔の守護石") || name == "アビスシャード") {
                return "skill_item" to "魔晶石・強化品"
            }
            if (name.contains("マテリアルカード")) {
                return "skill_item" to "賦術カード・素材"
            }
            return when (subCategory) {
                "Medicine" -> "potion" to "薬草・薬品"
                "Potion" -> "potion" to "ポーション類"
                "RepairKit" -> "potion" to "修理具"
                "SkillItem" -> "skill_item" to "技能用アイテム"
                "Magitech" -> "skill_item" to "魔動機術具"
                "Enhancement" -> "skill_item" to "魔晶石・強化品"
                "CraftingMaterial" -> if (name.contains("ゴーレム") || descContainsGolem(id)) "skill_item" to "ゴーレム素材・強化品" else "skill_item" to "賦術カード・素材"
                "GolemMaterial", "GolemEnhance" -> "skill_item" to "ゴーレム素材・強化品"
                "AdventureSet" -> "gear" to "冒険者セット"
                "AdventuringGear" -> "gear" to "冒険道具"
                "Lighting" -> "gear" to "照明・火起こし"
                "CampingGear", "Camp" -> "gear" to "野営・生活道具"
                "Ticket" -> "gear" to "乗車券・通行証"
                "Specialty" -> "gear" to "地域特産品"
                "Bag" -> "gear" to "袋・収納具"
                "Clothing" -> "gear" to "衣服・日用品"
                "MountEquipment", "ServiceAnimal" -> "gear" to "騎獣・動物関連"
                else -> {
                    when {
                        id == "gear_other_scabbard" -> "gear" to "袋・収納具"
                        category.equals("Potion", ignoreCase = true) || categoryJa.contains("ポーション") ->
                            "potion" to "ポーション類"
                        categoryJa.contains("薬") ->
                            "potion" to "薬草・薬品"
                        category.equals("SkillItem", ignoreCase = true) || categoryJa.contains("技能") ->
                            "skill_item" to "技能用アイテム"
                        else -> "gear" to "食料・一般雑貨"
                    }
                }
            }
        }

        val seenGearNames = HashSet<String>()

        openMaster().rawQuery(
            """
            SELECT id, name, COALESCE(category,''), COALESCE(category_ja,''), COALESCE(sub_category,''),
                   COALESCE(slot_part,''), COALESCE(usage,''), price, COALESCE(is_magical,0),
                   COALESCE(description,''), COALESCE(pack_id,'master')
            FROM items
            ORDER BY CASE WHEN pack_id IN ('core_et','core_ma','core_ar','core_companion','core_v2') THEN 0 ELSE 1 END,
                     category, price, name
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val cat = c.getString(2)
                val catJa = c.getString(3)
                val subCat = c.getString(4)
                val slotPart = c.getString(5)
                val usage = c.getString(6)
                val price = if (c.isNull(7)) null else c.getInt(7)
                val isMag = c.getInt(8) == 1
                val desc = c.getString(9)
                val packId = c.getString(10)

                val (kind, subJa) = classifyItemKindAndSubCat(id, name, cat, catJa, subCat, slotPart)
                val dedupKey = "$kind::$name"
                if (!seenGearNames.add(dedupKey)) continue

                val summary = when (kind) {
                    "accessory" -> "装飾品［部位:$subJa］"
                    "ammo" -> "矢弾［$subJa］"
                    else -> if (usage.isNotBlank() && usage != "-") "$subJa（用法:$usage）" else subJa
                }
                // core_world_specialty（地域特産品）および流派専用装備は標準店舗には並べず、該当地域のみに陳列
                val meta = extMetaMap[id]
                val schoolId = meta?.schoolId.orEmpty()
                val regionalOnly = packId == "core_world_specialty" || packId.startsWith("supp_")
                val forSale = !regionalOnly &&
                    schoolId.isEmpty() &&
                    meta?.notNormalShelf != true &&
                    price != null && price > 0 && !desc.contains("非売品")
                catalog[id] = MasterShopItem(
                    id = id,
                    name = name,
                    kind = kind,
                    subCategoryJa = subJa,
                    rank = "",
                    basePrice = price ?: 0,
                    reqStr = 0,
                    isMagical = isMag,
                    isForSale = forSale,
                    statsSummary = summary,
                    description = desc,
                    packId = packId,
                    requiredSchoolId = schoolId,
                    requiredHonorCost = meta?.honorCost ?: 0,
                    requiredSpoilName = meta?.requiredSpoilName.orEmpty(),
                    requiredSpoilCount = meta?.requiredSpoilCount ?: 0
                )
            }
        }

        openRuntimeReadable().rawQuery(
            """
            SELECT id, name, COALESCE(category,''), COALESCE(category_ja,''), COALESCE(sub_category,''),
                   COALESCE(slot_part,''), COALESCE(usage,''), price, COALESCE(is_magical,0),
                   COALESCE(is_for_sale,1), COALESCE(at_modifier,''), COALESCE(description,''), COALESCE(pack_id,'mod')
            FROM items
            ORDER BY category, price, name
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val cat = c.getString(2)
                val catJa = c.getString(3)
                val subCat = c.getString(4)
                val slotPart = c.getString(5)
                val usage = c.getString(6)
                val price = if (c.isNull(7)) null else c.getInt(7)
                val isMag = c.getInt(8) == 1
                val isForSaleFlag = c.getInt(9) == 1
                val atMod = c.getString(10)
                val desc = c.getString(11)
                val packId = c.getString(12)

                val (kind, subJa) = classifyItemKindAndSubCat(id, name, cat, catJa, subCat, slotPart)
                val atNote = if (atMod.isNotBlank()) " $atMod" else ""
                val summary = when (kind) {
                    "accessory" -> "装飾品［部位:$subJa］$atNote"
                    "ammo" -> "矢弾［$subJa］"
                    else -> (if (usage.isNotBlank() && usage != "-") "$subJa（用法:$usage）" else subJa) + atNote
                }
                catalog[id] = MasterShopItem(
                    id = id,
                    name = name,
                    kind = kind,
                    subCategoryJa = subJa,
                    rank = "",
                    basePrice = price ?: 0,
                    reqStr = 0,
                    isMagical = isMag,
                    isForSale = isForSaleFlag && price != null && price >= 0 && !desc.contains("非売品"),
                    statsSummary = summary,
                    description = desc,
                    packId = packId
                )
            }
        }

        // 騎獣マスタ（30種）の「レンタル契約」および「購入所有」をショップカタログへ統合
        for (mnt in loadMounts()) {
            if (mnt.rentalPrice > 0) {
                val rentId = "mount_rent_${mnt.id}"
                val atkPreview = mnt.attacks.firstOrNull()?.let { "${it.name}(命${it.hitBase}/2d+${it.dmgBonus}/防${it.defPoint})" } ?: ""
                catalog[rentId] = MasterShopItem(
                    id = rentId,
                    name = "【騎獣レンタル】${mnt.name}",
                    kind = "gear",
                    subCategoryJa = "騎獣・動物関連",
                    rank = "",
                    basePrice = mnt.rentalPrice,
                    reqStr = 0,
                    isMagical = mnt.subCategory != "Animal",
                    isForSale = true,
                    statsSummary = "騎獣貸出［${mnt.categoryJa} 適正Lv.${mnt.levelRange} / HP${mnt.baseHp} / 移動:${mnt.moveSpeed}］$atkPreview",
                    description = "1回の冒険の間「${mnt.name}」をレンタル契約して騎乗・同行します（購入するとキャラクターの契約騎獣として自動設定されます）。",
                    packId = "core_companion"
                )
            }
            if (mnt.price > 0) {
                val buyId = "mount_buy_${mnt.id}"
                val atkPreview = mnt.attacks.firstOrNull()?.let { "${it.name}(命${it.hitBase}/2d+${it.dmgBonus}/防${it.defPoint})" } ?: ""
                catalog[buyId] = MasterShopItem(
                    id = buyId,
                    name = "【騎獣購入】${mnt.name}",
                    kind = "gear",
                    subCategoryJa = "騎獣・動物関連",
                    rank = "",
                    basePrice = mnt.price,
                    reqStr = 0,
                    isMagical = mnt.subCategory != "Animal",
                    isForSale = true,
                    statsSummary = "騎獣所有［${mnt.categoryJa} 適正Lv.${mnt.levelRange} / HP${mnt.baseHp} / 移動:${mnt.moveSpeed}］$atkPreview",
                    description = "「${mnt.name}」を永続所有の騎獣として購入します（〈騎獣縮小の札〉等での携行対象・購入時に契約騎獣として自動設定）。",
                    packId = "core_companion"
                )
            }
        }

        return catalog.values.toList()
    }

    // =========================================================================
    // ラクシア・ワールドマップ 5テーブル統合ロード（priority によるサプリ優先上書き対応）
    // =========================================================================
    fun loadWorldMacroRegions(): List<WorldMacroRegion> {
        val byId = LinkedHashMap<String, WorldMacroRegion>()
        val sql = """
            SELECT id, COALESCE(pack_id,'core_dx_world'), COALESCE(priority,10),
                   COALESCE(continent,'アルフレイム大陸'), name, COALESCE(subtitle,''),
                   COALESCE(climate_overview,''), COALESCE(local_gods_json,'[]'),
                   COALESCE(map_bounds_json,'{}'), COALESCE(sort_order,0), COALESCE(ext_json,'{}')
            FROM world_macro_regions
            ORDER BY sort_order, rowid
        """.trimIndent()

        fun readFrom(db: SQLiteDatabase) {
            try {
                db.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val prio = c.getInt(2)
                        val prev = byId[id]
                        if (prev != null && prev.priority > prio) continue
                        val bObj = try { JSONObject(c.getString(8)) } catch (_: Exception) { JSONObject() }
                        byId[id] = WorldMacroRegion(
                            id = id,
                            packId = c.getString(1),
                            priority = prio,
                            continent = c.getString(3),
                            name = c.getString(4),
                            subtitle = c.getString(5),
                            climateOverview = c.getString(6),
                            localGods = parseJsonStringList(c.getString(7)),
                            boundsX1 = bObj.optInt("x1", 0),
                            boundsY1 = bObj.optInt("y1", 0),
                            boundsX2 = bObj.optInt("x2", 1000),
                            boundsY2 = bObj.optInt("y2", 1000),
                            sortOrder = c.getInt(9),
                            extJson = c.getString(10)
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        readFrom(openMaster())
        readFrom(openRuntimeReadable())
        return byId.values.sortedBy { it.sortOrder }
    }

    fun loadWorldRegions(macroRegionId: String = ""): List<WorldRegion> {
        val byId = LinkedHashMap<String, WorldRegion>()
        val sql = """
            SELECT id, COALESCE(pack_id,'core_dx_world'), name, COALESCE(region_type,'town'),
                   COALESCE(recommended_lv,'1〜5'), map_x, map_y, unlocked, COALESCE(description,''),
                   COALESCE(priority,10), COALESCE(macro_region_id,'bullight'), COALESCE(epithet,''),
                   COALESCE(population,''), COALESCE(ruler,''), COALESCE(government,''),
                   COALESCE(has_defense_sword,1), COALESCE(danger_level,1), COALESCE(climate_culture,''),
                   COALESCE(tags_json,'[]'), COALESCE(abyss_threat_min,3), COALESCE(abyss_threat_max,8),
                   COALESCE(ext_json,'{}')
            FROM world_regions
            ORDER BY rowid
        """.trimIndent()

        fun readFrom(db: SQLiteDatabase, isRuntime: Boolean) {
            try {
                db.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val prio = c.getInt(9).let { if (isRuntime && it <= 10) 50 else it }
                        val prev = byId[id]
                        if (prev != null && prev.priority > prio) continue
                        val rawX = c.getInt(5)
                        val rawY = c.getInt(6)
                        val extStr = c.getString(21)
                        val scale10 = isRuntime && rawX in 1..100 && rawY in 1..100 && !extStr.contains("\"coord_1000\":true")
                        val normX = (if (scale10) rawX * 10 else rawX).coerceIn(20, 980)
                        val normY = (if (scale10) rawY * 10 else rawY).coerceIn(20, 980)

                        byId[id] = WorldRegion(
                            id = id,
                            packId = c.getString(1),
                            name = c.getString(2),
                            regionType = c.getString(3),
                            recommendedLv = c.getString(4),
                            mapX = normX,
                            mapY = normY,
                            unlocked = c.getInt(7) == 1,
                            description = c.getString(8),
                            priority = prio,
                            macroRegionId = c.getString(10).ifBlank { "bullight" },
                            epithet = c.getString(11),
                            population = c.getString(12),
                            ruler = c.getString(13),
                            government = c.getString(14),
                            hasDefenseSword = c.getInt(15),
                            dangerLevel = c.getInt(16),
                            climateCulture = c.getString(17),
                            tags = parseJsonStringList(c.getString(18)),
                            abyssThreatMin = c.getInt(19),
                            abyssThreatMax = c.getInt(20),
                            extJson = extStr
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        readFrom(openMaster(), isRuntime = false)
        readFrom(openRuntimeReadable(), isRuntime = true)

        return byId.values.filter { r ->
            macroRegionId.isBlank() || r.macroRegionId == macroRegionId
        }
    }

    fun loadWorldFacilities(regionId: String = "", facilityType: String = ""): List<WorldFacility> {
        val byId = LinkedHashMap<String, WorldFacility>()
        val knownRegionIds = loadWorldRegions().map { it.id }.toSet()

        val sql = """
            SELECT id, COALESCE(pack_id,'core_dx_world'), region_id, facility_type, name,
                   price_rate, sell_rate, COALESCE(max_rank,'SS'), COALESCE(categories_json,'[]'),
                   COALESCE(special_item_ids_json,'[]'), exclude_magical,
                   COALESCE(description,''), COALESCE(config_json,'{}'), COALESCE(priority,10)
            FROM world_facilities
            ORDER BY rowid
        """.trimIndent()

        fun readFrom(db: SQLiteDatabase, isRuntime: Boolean) {
            try {
                db.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val prio = c.getInt(13).let { if (isRuntime && it <= 10) 50 else it }
                        val prev = byId[id]
                        if (prev != null && prev.priority > prio) continue

                        val rawRegId = c.getString(2)
                        val resolvedRegId = if (rawRegId in knownRegionIds) {
                            rawRegId
                        } else {
                            LEGACY_REGION_ALIASES[rawRegId] ?: rawRegId
                        }
                        val kinds = parseJsonStringList(c.getString(8))
                        val newSpecials = parseJsonStringList(c.getString(9)).toSet()
                        val cfgStr = c.getString(12)
                        val mergeSpecials = try {
                            JSONObject(cfgStr).optBoolean("merge_special_items", true)
                        } catch (_: Exception) {
                            true
                        }
                        val combinedSpecials = if (prev != null && mergeSpecials) {
                            prev.specialItemIds + newSpecials
                        } else {
                            newSpecials
                        }

                        byId[id] = WorldFacility(
                            id = id,
                            packId = c.getString(1),
                            regionId = resolvedRegId,
                            facilityType = c.getString(3),
                            name = c.getString(4),
                            priceRate = c.getDouble(5),
                            sellRate = c.getDouble(6),
                            maxRank = c.getString(7),
                            allowedKinds = kinds,
                            specialItemIds = combinedSpecials,
                            excludeMagical = c.getInt(10) == 1,
                            description = c.getString(11),
                            configJson = cfgStr,
                            priority = prio
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        readFrom(openMaster(), isRuntime = false)
        readFrom(openRuntimeReadable(), isRuntime = true)

        val canonicalTarget = if (regionId.isBlank()) "" else resolveCanonicalRegionId(regionId)
        return byId.values.filter { f ->
            (canonicalTarget.isBlank() || f.regionId == canonicalTarget) &&
                (facilityType.isBlank() || f.facilityType == facilityType)
        }
    }

    fun loadWorldRoutes(): List<WorldRoute> {
        val byId = LinkedHashMap<String, WorldRoute>()
        val sql = """
            SELECT id, COALESCE(pack_id,'core_dx_world'), COALESCE(priority,10),
                   from_region_id, to_region_id, COALESCE(bidirectional,1),
                   transport_mode, route_name, COALESCE(hours,6),
                   COALESCE(cost_per_person,0), COALESCE(charter_cost_group,0),
                   COALESCE(danger_rate,15), COALESCE(encounter_tags_json,'[]'),
                   COALESCE(req_note,''), COALESCE(description,''), COALESCE(ext_json,'{}')
            FROM world_routes
            ORDER BY rowid
        """.trimIndent()

        fun readFrom(db: SQLiteDatabase, isRuntime: Boolean) {
            try {
                db.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val prio = c.getInt(2).let { if (isRuntime && it <= 10) 50 else it }
                        val prev = byId[id]
                        if (prev != null && prev.priority > prio) continue
                        byId[id] = WorldRoute(
                            id = id,
                            packId = c.getString(1),
                            priority = prio,
                            fromRegionId = LEGACY_REGION_ALIASES[c.getString(3)] ?: c.getString(3),
                            toRegionId = LEGACY_REGION_ALIASES[c.getString(4)] ?: c.getString(4),
                            bidirectional = c.getInt(5) == 1,
                            transportMode = c.getString(6),
                            routeName = c.getString(7),
                            hours = c.getInt(8).coerceAtLeast(1),
                            costPerPerson = c.getInt(9).coerceAtLeast(0),
                            charterCostGroup = c.getInt(10).coerceAtLeast(0),
                            dangerRate = c.getInt(11).coerceIn(0, 100),
                            encounterTags = parseJsonStringList(c.getString(12)),
                            reqNote = c.getString(13),
                            description = c.getString(14),
                            extJson = c.getString(15)
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        readFrom(openMaster(), isRuntime = false)
        readFrom(openRuntimeReadable(), isRuntime = true)
        return byId.values.toList()
    }

    fun loadWorldNpcs(regionId: String = "", macroRegionId: String = ""): List<WorldNpc> {
        val byId = LinkedHashMap<String, WorldNpc>()
        val sql = """
            SELECT id, COALESCE(pack_id,'core_dx_world'), COALESCE(priority,10),
                   region_id, COALESCE(macro_region_id,'bullight'), name, COALESCE(epithet,''),
                   COALESCE(race,''), COALESCE(gender,''), COALESCE(age,''),
                   COALESCE(role_title,''), COALESCE(alignment,'friendly'),
                   honor_acquaintance, honor_friend, honor_close_friend,
                   COALESCE(description,''), COALESCE(specialty_benefit,''), COALESCE(ext_json,'{}')
            FROM world_npcs
            ORDER BY rowid
        """.trimIndent()

        fun readFrom(db: SQLiteDatabase, isRuntime: Boolean) {
            try {
                db.rawQuery(sql, null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val prio = c.getInt(2).let { if (isRuntime && it <= 10) 50 else it }
                        val prev = byId[id]
                        if (prev != null && prev.priority > prio) continue
                        byId[id] = WorldNpc(
                            id = id,
                            packId = c.getString(1),
                            priority = prio,
                            regionId = LEGACY_REGION_ALIASES[c.getString(3)] ?: c.getString(3),
                            macroRegionId = c.getString(4),
                            name = c.getString(5),
                            epithet = c.getString(6),
                            race = c.getString(7),
                            gender = c.getString(8),
                            age = c.getString(9),
                            roleTitle = c.getString(10),
                            alignment = c.getString(11),
                            honorAcquaintance = if (c.isNull(12)) null else c.getInt(12),
                            honorFriend = if (c.isNull(13)) null else c.getInt(13),
                            honorCloseFriend = if (c.isNull(14)) null else c.getInt(14),
                            description = c.getString(15),
                            specialtyBenefit = c.getString(16),
                            extJson = c.getString(17)
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        readFrom(openMaster(), isRuntime = false)
        readFrom(openRuntimeReadable(), isRuntime = true)

        val canonicalReg = if (regionId.isBlank()) "" else resolveCanonicalRegionId(regionId)
        return byId.values.filter { n ->
            (canonicalReg.isBlank() || n.regionId == canonicalReg || n.id == "npc_dark_dwarf_smith") &&
                (macroRegionId.isBlank() || n.macroRegionId == macroRegionId)
        }
    }

    private fun parseJsonStringList(raw: String): List<String> = try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    } catch (_: Exception) {
        emptyList()
    }

    fun loadMounts(): List<MasterMount> {
        val out = mutableListOf<MasterMount>()
        fun parseFirstInt(raw: String, fallback: Int = 0): Int =
            Regex("-?\\d+").find(raw)?.value?.toIntOrNull() ?: fallback

        openMaster().rawQuery(
            """
            SELECT id, name, COALESCE(sub_category, 'Animal'), COALESCE(level_range, '1-3'),
                   COALESCE(price, 0), COALESCE(rental_price, 0), COALESCE(description, ''),
                   COALESCE(base_info_json, '{}'), COALESCE(stats_json, '{}'),
                   COALESCE(attacks_json, '[]'), COALESCE(abilities_json, '[]')
            FROM mounts
            ORDER BY price, name
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val name = c.getString(1)
                val subCat = c.getString(2)
                val lvRange = c.getString(3)
                val price = c.getInt(4)
                val rentPrice = c.getInt(5)
                val desc = c.getString(6)
                val baseObj = try { JSONObject(c.getString(7)) } catch (_: Exception) { JSONObject() }
                val statsObj = try { JSONObject(c.getString(8)) } catch (_: Exception) { JSONObject() }
                val atkArr = try { JSONArray(c.getString(9)) } catch (_: Exception) { JSONArray() }
                val abArr = try { JSONArray(c.getString(10)) } catch (_: Exception) { JSONArray() }

                val rangeNums = Regex("\\d+").findAll(lvRange).mapNotNull { it.value.toIntOrNull() }.toList()
                val minLv = rangeNums.firstOrNull() ?: 1
                val maxLv = rangeNums.getOrNull(1) ?: minLv

                val attacks = mutableListOf<MountAttackSpec>()
                for (i in 0 until atkArr.length()) {
                    val ao = atkArr.optJSONObject(i) ?: continue
                    val dmgRaw = ao.optString("damage", "2d")
                    val dmgBonus = Regex("2d([+-]\\d+)?", RegexOption.IGNORE_CASE)
                        .find(dmgRaw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    attacks.add(
                        MountAttackSpec(
                            name = ao.optString("name", "攻撃"),
                            hitBase = parseFirstInt(ao.optString("accuracy", "4"), 4),
                            dmgBonus = dmgBonus,
                            evaBase = parseFirstInt(ao.optString("evasion", "4"), 4),
                            defPoint = ao.optInt("defense", 2)
                        )
                    )
                }

                val abilities = mutableListOf<MountAbilitySpec>()
                for (i in 0 until abArr.length()) {
                    val abo = abArr.optJSONObject(i) ?: continue
                    val abName = abo.optString("name", "").trim()
                    if (abName.isNotBlank()) {
                        abilities.add(MountAbilitySpec(abName, abo.optString("description", "")))
                    }
                }

                val levelRows = LinkedHashMap<Int, MountLevelRow>()
                statsObj.optJSONObject("levels")?.let { lvMapObj ->
                    val keys = lvMapObj.keys()
                    while (keys.hasNext()) {
                        val kStr = keys.next()
                        val lvNum = kStr.toIntOrNull() ?: continue
                        val rowObj = lvMapObj.optJSONObject(kStr) ?: continue
                        val pArr = rowObj.optJSONArray("parts") ?: JSONArray()
                        val pList = mutableListOf<MountLevelPartRow>()
                        for (pi in 0 until pArr.length()) {
                            val po = pArr.optJSONObject(pi) ?: continue
                            pList.add(
                                MountLevelPartRow(
                                    partName = po.optString("partName", "本体"),
                                    attack = po.optString("attack", "攻撃"),
                                    hit = po.optInt("hit", 0),
                                    dmgBonus = po.optInt("dmgBonus", 0),
                                    eva = po.optInt("eva", 0),
                                    def = po.optInt("def", 0),
                                    hp = po.optInt("hp", 10),
                                    mp = po.optInt("mp", 0)
                                )
                            )
                        }
                        if (pList.isNotEmpty()) {
                            levelRows[lvNum] = MountLevelRow(
                                level = lvNum,
                                vitRes = rowObj.optInt("vitRes", 0),
                                mndRes = rowObj.optInt("mndRes", 0),
                                parts = pList
                            )
                        }
                    }
                }

                out.add(
                    MasterMount(
                        id = id,
                        name = name,
                        subCategory = subCat,
                        levelRange = lvRange,
                        minLevel = minLv,
                        maxLevel = maxLv,
                        price = price,
                        rentalPrice = rentPrice,
                        intelligence = baseObj.optString("intelligence", "低い"),
                        perception = baseObj.optString("perception", "五感"),
                        weakness = baseObj.optString("weakness", ""),
                        moveSpeed = statsObj.optString("moveSpeed", "20"),
                        baseVitRes = parseFirstInt(statsObj.optString("lifeResistance", "5"), 5),
                        baseMndRes = parseFirstInt(statsObj.optString("mentalResistance", "4"), 4),
                        baseHp = statsObj.optInt("hp", 22),
                        baseMp = statsObj.optInt("mp", 0),
                        attacks = attacks,
                        abilities = abilities,
                        description = desc,
                        levelRows = levelRows
                    )
                )
            }
        }
        return out.sortedWith(compareBy<MasterMount>({ it.minLevel }, { it.rentalPrice }, { it.price }, { it.name }))
    }

    fun searchMagics(query: String = "", onlyWithPower: Boolean = false): List<MasterMagic> {
        val result = mutableListOf<MasterMagic>()
        val like = "%${query.trim()}%"
        val powerClause = if (onlyWithPower) "AND power_k IS NOT NULL" else ""
        val sql = """
            SELECT id, name, skill_category, level, mp_cost, power_k, crit_c,
                   COALESCE(range_shape, ''), COALESCE(target, ''), COALESCE(resistance, ''),
                   COALESCE(summary, ''), COALESCE(faith, ''), COALESCE(magic_group, ''),
                   COALESCE(duration, ''), COALESCE(attributes_json, '[]'), COALESCE(description, '')
            FROM magics
            WHERE (name LIKE ? OR skill_category LIKE ?) $powerClause
            ORDER BY skill_category, level, name
        """.trimIndent()

        openMaster().rawQuery(sql, arrayOf(like, like)).use { c ->
            while (c.moveToNext()) {
                result.add(
                    MasterMagic(
                        id = c.getString(0),
                        name = c.getString(1),
                        skillCategory = c.getString(2),
                        level = c.getInt(3),
                        mpCost = if (c.isNull(4)) null else c.getInt(4),
                        k = if (c.isNull(5)) null else c.getInt(5),
                        c = if (c.isNull(6)) null else c.getInt(6),
                        rangeShape = c.getString(7),
                        target = c.getString(8),
                        resistance = c.getString(9),
                        summary = c.getString(10),
                        faith = c.getString(11),
                        magicGroup = c.getString(12),
                        duration = c.getString(13),
                        attributesJson = c.getString(14),
                        description = c.getString(15)
                    )
                )
            }
        }
        return result
    }

    fun searchFeats(query: String = ""): List<MasterFeat> {
        val list = mutableListOf<MasterFeat>()
        val like = "%${query.trim()}%"
        openMaster().rawQuery(
            """
            SELECT id, name, feat_type, COALESCE(risk, ''), COALESCE(description, ''),
                   COALESCE(modifiers_json, '[]'), COALESCE(prerequisites_json, '[]'), COALESCE(pack_id, 'core_v2')
            FROM combat_feats WHERE name LIKE ? OR description LIKE ?
            ORDER BY feat_type, name
            """.trimIndent(),
            arrayOf(like, like)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    MasterFeat(
                        id = c.getString(0),
                        name = c.getString(1),
                        featType = c.getString(2),
                        risk = c.getString(3),
                        description = c.getString(4),
                        modifiersJson = c.getString(5),
                        prerequisitesJson = c.getString(6),
                        packId = c.getString(7)
                    )
                )
            }
        }
        return list
    }

    fun searchArts(query: String = "", artType: String = ""): List<MasterArt> {
        val list = mutableListOf<MasterArt>()
        val like = "%${query.trim()}%"
        val typeArg = if (artType.isBlank()) "%" else artType
        openMaster().rawQuery(
            """
            SELECT id, name, art_type, level, COALESCE(summary, ''), COALESCE(modifiers_json, '[]'),
                   COALESCE(cost_json, ''), COALESCE(duration, ''), COALESCE(resistance, ''),
                   COALESCE(ext_json, '{}'), COALESCE(description, '')
            FROM arts WHERE (name LIKE ? OR summary LIKE ?) AND art_type LIKE ?
            ORDER BY art_type, level, name
            """.trimIndent(),
            arrayOf(like, like, typeArg)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    MasterArt(
                        id = c.getString(0),
                        name = c.getString(1),
                        artType = c.getString(2),
                        level = c.getInt(3),
                        summary = c.getString(4),
                        modifiersJson = c.getString(5),
                        costJson = c.getString(6),
                        duration = c.getString(7),
                        resistance = c.getString(8),
                        extJson = c.getString(9),
                        description = c.getString(10)
                    )
                )
            }
        }
        return list
    }

    fun searchMonsters(
        query: String = "",
        category: String = "",
        minLv: Int = 0,
        maxLv: Int = 30,
        includeDetails: Boolean = false
    ): List<MasterMonster> {
        val byId = LinkedHashMap<String, MasterMonster>()
        val like = "%${query.trim()}%"
        val catArg = if (category.isBlank()) "%" else category
        val masterSql = """
            SELECT id, category, level, name, initiative, notoriety, weakness_val,
                   COALESCE(weakness, ''), vit_res_base, mnd_res_base, COALESCE(core_part, ''), COALESCE(ext_json, '{}'),
                   COALESCE(intelligence, '人間並み'), COALESCE(perception, '五感'), COALESCE(reaction, '敵対的'),
                   vit_res_fixed, mnd_res_fixed, COALESCE(move_ground, ''), COALESCE(move_other, '')
            FROM monsters
            WHERE (name LIKE ? OR category LIKE ?)
              AND category LIKE ?
              AND level BETWEEN ? AND ?
            ORDER BY level, name
        """.trimIndent()

        val runtimeSql = """
            SELECT id, category, level, name, initiative, notoriety, weakness_val,
                   COALESCE(weakness, ''), vit_res_base, mnd_res_base, COALESCE(core_part, ''), COALESCE(ext_json, '{}'),
                   COALESCE(intelligence, '人間並み'), COALESCE(perception, '五感'), COALESCE(reaction, '敵対的')
            FROM monsters
            WHERE (name LIKE ? OR category LIKE ?)
              AND category LIKE ?
              AND level BETWEEN ? AND ?
            ORDER BY level, name
        """.trimIndent()

        openMaster().let { db ->
            db.rawQuery(masterSql, arrayOf(like, like, catArg, minLv.toString(), maxLv.toString())).use { c ->
                while (c.moveToNext()) {
                    val mId = c.getString(0)
                    byId[mId] = MasterMonster(
                        id = mId,
                        category = c.getString(1),
                        level = c.getInt(2),
                        name = c.getString(3),
                        initiative = if (c.isNull(4)) null else c.getInt(4),
                        notoriety = if (c.isNull(5)) null else c.getInt(5),
                        weaknessVal = if (c.isNull(6)) null else c.getInt(6),
                        weakness = c.getString(7),
                        vitResBase = if (c.isNull(8)) null else c.getInt(8),
                        mndResBase = if (c.isNull(9)) null else c.getInt(9),
                        corePart = c.getString(10),
                        extJson = c.getString(11),
                        parts = loadMonsterParts(db, mId),
                        abilities = if (includeDetails) loadMonsterAbilities(db, mId) else emptyList(),
                        spoils = if (includeDetails) loadMonsterSpoils(db, mId) else emptyList(),
                        intelligence = c.getString(12).ifBlank { "人間並み" },
                        perception = c.getString(13),
                        reaction = c.getString(14),
                        vitResFixed = if (c.isNull(15)) null else c.getInt(15),
                        mndResFixed = if (c.isNull(16)) null else c.getInt(16),
                        moveGround = c.getString(17),
                        moveOther = c.getString(18)
                    )
                }
            }
        }

        try { openRuntimeReadable().let { db ->
            db.rawQuery(runtimeSql, arrayOf(like, like, catArg, minLv.toString(), maxLv.toString())).use { c ->
                while (c.moveToNext()) {
                    val mId = c.getString(0)
                    byId[mId] = MasterMonster(
                        id = mId,
                        category = c.getString(1),
                        level = c.getInt(2),
                        name = c.getString(3),
                        initiative = if (c.isNull(4)) null else c.getInt(4),
                        notoriety = if (c.isNull(5)) null else c.getInt(5),
                        weaknessVal = if (c.isNull(6)) null else c.getInt(6),
                        weakness = c.getString(7),
                        vitResBase = if (c.isNull(8)) null else c.getInt(8),
                        mndResBase = if (c.isNull(9)) null else c.getInt(9),
                        corePart = c.getString(10),
                        extJson = c.getString(11),
                        parts = loadMonsterParts(db, mId),
                        abilities = if (includeDetails) loadMonsterAbilities(db, mId) else emptyList(),
                        spoils = if (includeDetails) loadMonsterSpoils(db, mId) else emptyList(),
                        intelligence = c.getString(12).ifBlank { "人間並み" },
                        perception = c.getString(13),
                        reaction = c.getString(14)
                    )
                }
            }
        } } catch (_: Exception) {}
        return byId.values.toList()
    }

    private fun loadMonsterParts(db: SQLiteDatabase, monsterId: String): List<MasterMonsterPart> {
        val parts = mutableListOf<MasterMonsterPart>()
        db.rawQuery(
            """
            SELECT part_name, part_count, COALESCE(attack_method, ''), hit_base, hit_fixed,
                   damage_expr, eva_base, eva_fixed, def_point, max_hp, max_mp, is_core
            FROM monster_parts WHERE monster_id = ? ORDER BY part_order
            """.trimIndent(),
            arrayOf(monsterId)
        ).use { c ->
            while (c.moveToNext()) {
                parts.add(
                    MasterMonsterPart(
                        name = c.getString(0),
                        partCount = c.getInt(1),
                        attack = c.getString(2),
                        hitBase = if (c.isNull(3)) null else c.getInt(3),
                        hitFixed = if (c.isNull(4)) null else c.getInt(4),
                        dmg = if (c.isNull(5)) null else c.getString(5),
                        evaBase = if (c.isNull(6)) null else c.getInt(6),
                        evaFixed = if (c.isNull(7)) null else c.getInt(7),
                        def = c.getInt(8),
                        hp = if (c.isNull(9)) null else c.getInt(9),
                        mp = c.getInt(10),
                        isCore = c.getInt(11) == 1
                    )
                )
            }
        }
        return parts
    }

    private fun loadMonsterAbilities(db: SQLiteDatabase, monsterId: String): List<MasterMonsterAbility> {
        val list = mutableListOf<MasterMonsterAbility>()
        try {
            db.rawQuery(
                "SELECT part_scope, action_type, name, COALESCE(description, '') FROM monster_abilities WHERE monster_id = ? ORDER BY id",
                arrayOf(monsterId)
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(MasterMonsterAbility(c.getString(0), c.getString(1), c.getString(2), c.getString(3)))
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun loadMonsterSpoils(db: SQLiteDatabase, monsterId: String): List<MasterMonsterSpoil> {
        val list = mutableListOf<MasterMonsterSpoil>()
        try {
            db.rawQuery(
                "SELECT COALESCE(roll_range, ''), item_text FROM monster_spoils WHERE monster_id = ? ORDER BY spoil_order",
                arrayOf(monsterId)
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(MasterMonsterSpoil(c.getString(0), c.getString(1)))
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun listDataPacks(): List<DataPackInfo> {
        val out = mutableListOf<DataPackInfo>()
        openMaster().rawQuery(
            "SELECT pack_id, name, version, COALESCE(source_book,''), COALESCE(priority,10) FROM data_packs ORDER BY priority DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(DataPackInfo(c.getString(0), c.getString(1), c.getString(2), c.getString(3), true, c.getInt(4)))
            }
        }
        openRuntimeReadable().rawQuery(
            "SELECT pack_id, name, version, COALESCE(source_book,''), COALESCE(priority,50) FROM data_packs ORDER BY priority DESC, installed_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(DataPackInfo(c.getString(0), c.getString(1), c.getString(2), c.getString(3), false, c.getInt(4)))
            }
        }
        return out
    }

    // =========================================================================
    // ランタイム永続保存 API（キャラ / プリセット / KV）
    // =========================================================================
    fun loadCharacterJsons(): List<String> {
        val out = mutableListOf<String>()
        openRuntimeReadable().rawQuery("SELECT data_json FROM characters ORDER BY updated_at DESC", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun upsertCharacterJson(id: String, name: String, json: String) {
        openRuntimeWritable().insertWithOnConflict("characters", null, ContentValues().apply {
            put("id", id)
            put("name", name)
            put("data_json", json)
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteCharacterById(id: String) {
        openRuntimeWritable().delete("characters", "id = ?", arrayOf(id))
    }

    fun loadPresetJsonMap(): Map<Int, String> {
        val map = mutableMapOf<Int, String>()
        openRuntimeReadable().rawQuery("SELECT slot, data_json FROM calc_presets ORDER BY slot", null).use { c ->
            while (c.moveToNext()) map[c.getInt(0)] = c.getString(1)
        }
        return map
    }

    fun savePresetJson(slot: Int, json: String) {
        openRuntimeWritable().insertWithOnConflict("calc_presets", null, ContentValues().apply {
            put("slot", slot)
            put("data_json", json)
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deletePresetSlot(slot: Int) {
        openRuntimeWritable().delete("calc_presets", "slot = ?", arrayOf(slot.toString()))
    }

    fun getKv(key: String, default: String = ""): String {
        openRuntimeReadable().rawQuery("SELECT value FROM app_kv WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return default
    }

    fun setKv(key: String, value: String) {
        openRuntimeWritable().insertWithOnConflict("app_kv", null, ContentValues().apply {
            put("key", key)
            put("value", value)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private class RuntimeDbHelper(context: Context) :
        SQLiteOpenHelper(context, "sw25_runtime.db", null, 4) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS app_kv (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS characters (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    data_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS calc_presets (
                    slot INTEGER PRIMARY KEY,
                    data_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS data_packs (
                    pack_id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    version TEXT NOT NULL,
                    source_book TEXT,
                    priority INTEGER NOT NULL DEFAULT 50,
                    enabled INTEGER NOT NULL DEFAULT 1,
                    installed_at INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS weapons (
                    id TEXT PRIMARY KEY, pack_id TEXT NOT NULL, name TEXT NOT NULL,
                    sub_category TEXT NOT NULL, sub_category_ja TEXT NOT NULL DEFAULT '',
                    rank TEXT, price INTEGER,
                    is_magical INTEGER NOT NULL DEFAULT 0, weapon_types_json TEXT NOT NULL DEFAULT '[]',
                    description TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS weapon_modes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, weapon_id TEXT NOT NULL,
                    mode_order INTEGER NOT NULL DEFAULT 0, usage TEXT NOT NULL,
                    req_str INTEGER NOT NULL DEFAULT 0, hit_mod INTEGER NOT NULL DEFAULT 0,
                    power_k INTEGER NOT NULL DEFAULT 0, crit_c INTEGER NOT NULL DEFAULT 10,
                    extra_db INTEGER NOT NULL DEFAULT 0, range_m TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS armors (
                    id TEXT PRIMARY KEY, pack_id TEXT NOT NULL, name TEXT NOT NULL,
                    sub_category TEXT NOT NULL, sub_category_ja TEXT NOT NULL DEFAULT '',
                    rank TEXT, req_str INTEGER NOT NULL DEFAULT 0,
                    eva_mod INTEGER NOT NULL DEFAULT 0, def_point INTEGER NOT NULL DEFAULT 0,
                    price INTEGER, is_magical INTEGER NOT NULL DEFAULT 0,
                    notes_json TEXT NOT NULL DEFAULT '[]', description TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS monsters (
                    id TEXT PRIMARY KEY, pack_id TEXT NOT NULL, category TEXT NOT NULL,
                    level INTEGER NOT NULL, name TEXT NOT NULL, ref_page TEXT,
                    intelligence TEXT, perception TEXT, reaction TEXT, taint INTEGER NOT NULL DEFAULT 0,
                    languages TEXT, habitat TEXT, notoriety INTEGER, weakness_val INTEGER,
                    weakness TEXT, initiative INTEGER, move_ground INTEGER, move_other TEXT,
                    vit_res_base INTEGER, vit_res_fixed INTEGER, mnd_res_base INTEGER,
                    mnd_res_fixed INTEGER, part_count_spec TEXT, core_part TEXT NOT NULL DEFAULT '本体',
                    description TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS monster_parts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, monster_id TEXT NOT NULL,
                    part_order INTEGER NOT NULL DEFAULT 0, part_name TEXT NOT NULL,
                    part_count INTEGER NOT NULL DEFAULT 1, attack_method TEXT,
                    hit_base INTEGER, hit_fixed INTEGER, damage_expr TEXT,
                    eva_base INTEGER, eva_fixed INTEGER, def_point INTEGER NOT NULL DEFAULT 0,
                    max_hp INTEGER, max_mp INTEGER NOT NULL DEFAULT 0,
                    is_core INTEGER NOT NULL DEFAULT 0, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS combat_sessions (
                    session_id TEXT PRIMARY KEY,
                    title TEXT NOT NULL,
                    round_num INTEGER NOT NULL DEFAULT 1,
                    phase TEXT NOT NULL DEFAULT 'prep',
                    grid_width INTEGER NOT NULL DEFAULT 15,
                    grid_height INTEGER NOT NULL DEFAULT 15,
                    state_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
            """)
            createV3ModAndWorldTables(db)
            createOrUpgradeV4RaxiaWorldTables(db)
        }

        private fun createV3ModAndWorldTables(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS items (
                    id TEXT PRIMARY KEY,
                    pack_id TEXT NOT NULL,
                    name TEXT NOT NULL,
                    category TEXT NOT NULL,
                    category_ja TEXT NOT NULL DEFAULT '',
                    sub_category TEXT NOT NULL DEFAULT '',
                    slot_part TEXT,
                    usage TEXT,
                    price INTEGER,
                    is_magical INTEGER NOT NULL DEFAULT 0,
                    is_for_sale INTEGER NOT NULL DEFAULT 1,
                    at_modifier TEXT NOT NULL DEFAULT '',
                    description TEXT,
                    ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS world_regions (
                    id TEXT PRIMARY KEY,
                    pack_id TEXT NOT NULL,
                    priority INTEGER NOT NULL DEFAULT 50,
                    macro_region_id TEXT NOT NULL DEFAULT 'bullight',
                    name TEXT NOT NULL,
                    epithet TEXT NOT NULL DEFAULT '',
                    region_type TEXT NOT NULL DEFAULT 'town',
                    recommended_lv TEXT NOT NULL DEFAULT '1〜5',
                    population TEXT NOT NULL DEFAULT '',
                    ruler TEXT NOT NULL DEFAULT '',
                    government TEXT NOT NULL DEFAULT '',
                    has_defense_sword INTEGER NOT NULL DEFAULT 1,
                    danger_level INTEGER NOT NULL DEFAULT 1,
                    map_x INTEGER NOT NULL DEFAULT 500,
                    map_y INTEGER NOT NULL DEFAULT 500,
                    unlocked INTEGER NOT NULL DEFAULT 1,
                    climate_culture TEXT NOT NULL DEFAULT '',
                    description TEXT NOT NULL DEFAULT '',
                    tags_json TEXT NOT NULL DEFAULT '[]',
                    abyss_threat_min INTEGER NOT NULL DEFAULT 3,
                    abyss_threat_max INTEGER NOT NULL DEFAULT 8,
                    ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS world_facilities (
                    id TEXT PRIMARY KEY,
                    pack_id TEXT NOT NULL,
                    priority INTEGER NOT NULL DEFAULT 50,
                    region_id TEXT NOT NULL,
                    facility_type TEXT NOT NULL,
                    name TEXT NOT NULL,
                    price_rate REAL NOT NULL DEFAULT 1.0,
                    sell_rate REAL NOT NULL DEFAULT 0.5,
                    max_rank TEXT NOT NULL DEFAULT 'SS',
                    categories_json TEXT NOT NULL DEFAULT '[]',
                    special_item_ids_json TEXT NOT NULL DEFAULT '[]',
                    exclude_magical INTEGER NOT NULL DEFAULT 0,
                    description TEXT NOT NULL DEFAULT '',
                    config_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
        }

        private fun createOrUpgradeV4RaxiaWorldTables(db: SQLiteDatabase) {
            fun tryAlter(sql: String) {
                try { db.execSQL(sql) } catch (_: Exception) {}
            }
            tryAlter("ALTER TABLE data_packs ADD COLUMN priority INTEGER NOT NULL DEFAULT 50")
            tryAlter("ALTER TABLE data_packs ADD COLUMN installed_at INTEGER NOT NULL DEFAULT 0")
            tryAlter("ALTER TABLE items ADD COLUMN category_ja TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE items ADD COLUMN is_for_sale INTEGER NOT NULL DEFAULT 1")
            tryAlter("ALTER TABLE items ADD COLUMN at_modifier TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE monsters ADD COLUMN intelligence TEXT")
            tryAlter("ALTER TABLE monsters ADD COLUMN perception TEXT")
            tryAlter("ALTER TABLE monsters ADD COLUMN reaction TEXT")
            tryAlter("ALTER TABLE monsters ADD COLUMN core_part TEXT NOT NULL DEFAULT '本体'")
            tryAlter("ALTER TABLE monsters ADD COLUMN ext_json TEXT NOT NULL DEFAULT '{}'")
            tryAlter("ALTER TABLE monster_parts ADD COLUMN part_count INTEGER NOT NULL DEFAULT 1")
            tryAlter("ALTER TABLE monster_parts ADD COLUMN hit_fixed INTEGER")
            tryAlter("ALTER TABLE monster_parts ADD COLUMN eva_fixed INTEGER")

            tryAlter("ALTER TABLE world_regions ADD COLUMN priority INTEGER NOT NULL DEFAULT 50")
            tryAlter("ALTER TABLE world_regions ADD COLUMN macro_region_id TEXT NOT NULL DEFAULT 'bullight'")
            tryAlter("ALTER TABLE world_regions ADD COLUMN epithet TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE world_regions ADD COLUMN population TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE world_regions ADD COLUMN ruler TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE world_regions ADD COLUMN government TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE world_regions ADD COLUMN has_defense_sword INTEGER NOT NULL DEFAULT 1")
            tryAlter("ALTER TABLE world_regions ADD COLUMN danger_level INTEGER NOT NULL DEFAULT 1")
            tryAlter("ALTER TABLE world_regions ADD COLUMN climate_culture TEXT NOT NULL DEFAULT ''")
            tryAlter("ALTER TABLE world_regions ADD COLUMN tags_json TEXT NOT NULL DEFAULT '[]'")
            tryAlter("ALTER TABLE world_regions ADD COLUMN abyss_threat_min INTEGER NOT NULL DEFAULT 3")
            tryAlter("ALTER TABLE world_regions ADD COLUMN abyss_threat_max INTEGER NOT NULL DEFAULT 8")

            tryAlter("ALTER TABLE world_facilities ADD COLUMN priority INTEGER NOT NULL DEFAULT 50")

            db.execSQL("""
                CREATE TABLE IF NOT EXISTS world_macro_regions (
                    id TEXT PRIMARY KEY,
                    pack_id TEXT NOT NULL,
                    priority INTEGER NOT NULL DEFAULT 50,
                    continent TEXT NOT NULL DEFAULT 'アルフレイム大陸',
                    name TEXT NOT NULL,
                    subtitle TEXT NOT NULL DEFAULT '',
                    climate_overview TEXT NOT NULL DEFAULT '',
                    local_gods_json TEXT NOT NULL DEFAULT '[]',
                    map_bounds_json TEXT NOT NULL DEFAULT '{}',
                    sort_order INTEGER NOT NULL DEFAULT 99,
                    ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS world_routes (
                    id TEXT PRIMARY KEY,
                    pack_id TEXT NOT NULL,
                    priority INTEGER NOT NULL DEFAULT 50,
                    from_region_id TEXT NOT NULL,
                    to_region_id TEXT NOT NULL,
                    bidirectional INTEGER NOT NULL DEFAULT 1,
                    transport_mode TEXT NOT NULL,
                    route_name TEXT NOT NULL,
                    hours INTEGER NOT NULL DEFAULT 6,
                    cost_per_person INTEGER NOT NULL DEFAULT 0,
                    charter_cost_group INTEGER NOT NULL DEFAULT 0,
                    danger_rate INTEGER NOT NULL DEFAULT 15,
                    encounter_tags_json TEXT NOT NULL DEFAULT '[]',
                    req_note TEXT NOT NULL DEFAULT '',
                    description TEXT NOT NULL DEFAULT '',
                    ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS world_npcs (
                    id TEXT PRIMARY KEY,
                    pack_id TEXT NOT NULL,
                    priority INTEGER NOT NULL DEFAULT 50,
                    region_id TEXT NOT NULL,
                    macro_region_id TEXT NOT NULL DEFAULT 'bullight',
                    name TEXT NOT NULL,
                    epithet TEXT NOT NULL DEFAULT '',
                    race TEXT NOT NULL DEFAULT '',
                    gender TEXT NOT NULL DEFAULT '',
                    age TEXT NOT NULL DEFAULT '',
                    role_title TEXT NOT NULL DEFAULT '',
                    alignment TEXT NOT NULL DEFAULT 'friendly',
                    honor_acquaintance INTEGER,
                    honor_friend INTEGER,
                    honor_close_friend INTEGER,
                    description TEXT NOT NULL DEFAULT '',
                    specialty_benefit TEXT NOT NULL DEFAULT '',
                    ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("CREATE TABLE IF NOT EXISTS app_kv (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS characters (id TEXT PRIMARY KEY, name TEXT NOT NULL, data_json TEXT NOT NULL, updated_at INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS calc_presets (slot INTEGER PRIMARY KEY, data_json TEXT NOT NULL, updated_at INTEGER NOT NULL)")
                try { db.execSQL("ALTER TABLE weapons ADD COLUMN sub_category_ja TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
                try { db.execSQL("ALTER TABLE armors ADD COLUMN sub_category_ja TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            }
            if (oldVersion < 3) {
                createV3ModAndWorldTables(db)
            }
            if (oldVersion < 4) {
                createOrUpgradeV4RaxiaWorldTables(db)
            }
        }
    }
}
