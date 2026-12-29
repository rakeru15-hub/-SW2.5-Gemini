package com.example.sw25floating.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.FileOutputStream

/**
 * 2層SQLite統合マネージャー
 * - sw25_master.db : assets同梱の読み取り専用マスタ（v3）
 * - sw25_runtime.db : PC・プリセット6枠・設定KV・戦闘セッション・拡張データパック永続保存
 */
class Sw25Database private constructor(private val appContext: Context) {

    companion object {
        private const val MASTER_DB_NAME = "sw25_master.db"
        private const val MASTER_ASSET_VERSION = 3
        private const val PREF_META = "sw25_db_meta"
        private const val PREF_KEY_VER = "master_asset_version"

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

    // =========================================================================
    // マスタ参照 API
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

    fun loadAccessories(): List<MasterAccessory> {
        val out = mutableListOf<MasterAccessory>()
        openMaster().rawQuery(
            """
            SELECT id, name, COALESCE(slot_part, ''), price, COALESCE(is_magical, 0), COALESCE(description, '')
            FROM items
            WHERE category = 'Accessory'
               OR category_ja = '装飾品'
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
                val rawPart = c.getString(2).trim()
                val inferredPart = if (rawPart.isNotBlank()) {
                    rawPart
                } else {
                    when {
                        id == "gear_other_alchemy_kit" -> "腰"
                        id == "gear_other_quiver" -> "背中"
                        id == "gear_other_holy_symbol" || id == "gear_skill_item_holy_symbol_of_purification" -> "任意"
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
                out.add(
                    MasterAccessory(
                        id = id,
                        name = c.getString(1),
                        slotPart = inferredPart,
                        price = if (c.isNull(3)) null else c.getInt(3),
                        isMagical = c.getInt(4) == 1,
                        description = c.getString(5)
                    )
                )
            }
        }
        return out.sortedWith(Sw25EquipSort.accessoryComparator)
    }

    fun searchWeapons(query: String = "", limit: Int = 500): List<MasterWeapon> {
        val result = mutableListOf<MasterWeapon>()
        val like = "%${query.trim()}%"
        val sql = """
            SELECT w.id, w.name, w.sub_category, COALESCE(w.sub_category_ja, ''), COALESCE(w.rank, ''),
                   m.usage, m.req_str, m.hit_mod, m.power_k, m.crit_c, m.extra_db, w.price
            FROM weapons w
            JOIN weapon_modes m ON w.id = m.weapon_id
            WHERE w.name LIKE ? OR w.sub_category LIKE ? OR w.sub_category_ja LIKE ?
            ORDER BY w.name, m.mode_order
            LIMIT ?
        """.trimIndent()

        fun queryDb(db: SQLiteDatabase) {
            db.rawQuery(sql, arrayOf(like, like, like, limit.toString())).use { c ->
                while (c.moveToNext()) {
                    result.add(
                        MasterWeapon(
                            id = c.getString(0),
                            name = c.getString(1),
                            categoryEn = c.getString(2),
                            categoryJa = c.getString(3),
                            rank = c.getString(4),
                            usage = c.getString(5),
                            reqStr = c.getInt(6),
                            hit = c.getInt(7),
                            k = c.getInt(8),
                            c = c.getInt(9),
                            db = c.getInt(10),
                            price = if (c.isNull(11)) null else c.getInt(11)
                        )
                    )
                }
            }
        }
        queryDb(openMaster())
        queryDb(openRuntimeReadable())
        return result.sortedWith(Sw25EquipSort.weaponComparator)
    }

    fun searchArmors(query: String = "", limit: Int = 300): List<MasterArmor> {
        val result = mutableListOf<MasterArmor>()
        val like = "%${query.trim()}%"
        val sql = """
            SELECT id, name, sub_category, COALESCE(sub_category_ja, ''), COALESCE(rank, ''),
                   req_str, eva_mod, def_point, price
            FROM armors
            WHERE name LIKE ? OR sub_category LIKE ? OR sub_category_ja LIKE ?
            ORDER BY name
            LIMIT ?
        """.trimIndent()

        fun queryDb(db: SQLiteDatabase) {
            db.rawQuery(sql, arrayOf(like, like, like, limit.toString())).use { c ->
                while (c.moveToNext()) {
                    result.add(
                        MasterArmor(
                            id = c.getString(0),
                            name = c.getString(1),
                            categoryEn = c.getString(2),
                            categoryJa = c.getString(3),
                            rank = c.getString(4),
                            reqStr = c.getInt(5),
                            eva = c.getInt(6),
                            def = c.getInt(7),
                            price = if (c.isNull(8)) null else c.getInt(8)
                        )
                    )
                }
            }
        }
        queryDb(openMaster())
        queryDb(openRuntimeReadable())
        return result.sortedWith(Sw25EquipSort.armorComparator)
    }

    fun searchMagics(query: String = "", onlyWithPower: Boolean = false): List<MasterMagic> {
        val result = mutableListOf<MasterMagic>()
        val like = "%${query.trim()}%"
        val powerClause = if (onlyWithPower) "AND power_k IS NOT NULL" else ""
        val sql = """
            SELECT id, name, skill_category, level, mp_cost, power_k, crit_c,
                   COALESCE(range_shape, ''), COALESCE(target, ''), COALESCE(resistance, ''),
                   COALESCE(summary, ''), COALESCE(faith, '')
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
                        faith = c.getString(11)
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
                   COALESCE(modifiers_json, '[]'), COALESCE(prerequisites_json, '[]')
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
                        prerequisitesJson = c.getString(6)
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
            SELECT id, name, art_type, level, COALESCE(summary, ''), COALESCE(modifiers_json, '[]')
            FROM arts WHERE (name LIKE ? OR summary LIKE ?) AND art_type LIKE ?
            ORDER BY art_type, level, name
            """.trimIndent(),
            arrayOf(like, like, typeArg)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(MasterArt(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getString(4), c.getString(5)))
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
        val list = mutableListOf<MasterMonster>()
        val like = "%${query.trim()}%"
        val catArg = if (category.isBlank()) "%" else category
        val sql = """
            SELECT id, category, level, name, initiative, notoriety, weakness_val,
                   COALESCE(weakness, ''), vit_res_base, mnd_res_base, core_part, COALESCE(ext_json, '{}')
            FROM monsters
            WHERE (name LIKE ? OR category LIKE ?)
              AND category LIKE ?
              AND level BETWEEN ? AND ?
            ORDER BY level, name
        """.trimIndent()

        fun queryDb(db: SQLiteDatabase, isMaster: Boolean) {
            db.rawQuery(sql, arrayOf(like, like, catArg, minLv.toString(), maxLv.toString())).use { c ->
                while (c.moveToNext()) {
                    val mId = c.getString(0)
                    list.add(
                        MasterMonster(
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
                            abilities = if (includeDetails && isMaster) loadMonsterAbilities(db, mId) else emptyList(),
                            spoils = if (includeDetails && isMaster) loadMonsterSpoils(db, mId) else emptyList()
                        )
                    )
                }
            }
        }
        queryDb(openMaster(), true)
        queryDb(openRuntimeReadable(), false)
        return list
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
        db.rawQuery(
            "SELECT part_scope, action_type, name, COALESCE(description, '') FROM monster_abilities WHERE monster_id = ? ORDER BY id",
            arrayOf(monsterId)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(MasterMonsterAbility(c.getString(0), c.getString(1), c.getString(2), c.getString(3)))
            }
        }
        return list
    }

    private fun loadMonsterSpoils(db: SQLiteDatabase, monsterId: String): List<MasterMonsterSpoil> {
        val list = mutableListOf<MasterMonsterSpoil>()
        db.rawQuery(
            "SELECT COALESCE(roll_range, ''), item_text FROM monster_spoils WHERE monster_id = ? ORDER BY spoil_order",
            arrayOf(monsterId)
        ).use { c ->
            while (c.moveToNext()) {
                list.add(MasterMonsterSpoil(c.getString(0), c.getString(1)))
            }
        }
        return list
    }

    fun listDataPacks(): List<DataPackInfo> {
        val out = mutableListOf<DataPackInfo>()
        openMaster().rawQuery("SELECT pack_id, name, version, COALESCE(source_book,'') FROM data_packs ORDER BY priority", null).use { c ->
            while (c.moveToNext()) {
                out.add(DataPackInfo(c.getString(0), c.getString(1), c.getString(2), c.getString(3), true))
            }
        }
        openRuntimeReadable().rawQuery("SELECT pack_id, name, version, COALESCE(source_book,'') FROM data_packs ORDER BY installed_at", null).use { c ->
            while (c.moveToNext()) {
                out.add(DataPackInfo(c.getString(0), c.getString(1), c.getString(2), c.getString(3), false))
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
        SQLiteOpenHelper(context, "sw25_runtime.db", null, 2) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE app_kv (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE characters (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    data_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE calc_presets (
                    slot INTEGER PRIMARY KEY,
                    data_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE data_packs (
                    pack_id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    version TEXT NOT NULL,
                    source_book TEXT,
                    enabled INTEGER NOT NULL DEFAULT 1,
                    installed_at INTEGER NOT NULL
                )
            """)
            db.execSQL("""
                CREATE TABLE weapons (
                    id TEXT PRIMARY KEY, pack_id TEXT NOT NULL, name TEXT NOT NULL,
                    sub_category TEXT NOT NULL, sub_category_ja TEXT NOT NULL DEFAULT '',
                    rank TEXT, price INTEGER,
                    is_magical INTEGER NOT NULL DEFAULT 0, weapon_types_json TEXT NOT NULL DEFAULT '[]',
                    description TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE weapon_modes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, weapon_id TEXT NOT NULL,
                    mode_order INTEGER NOT NULL DEFAULT 0, usage TEXT NOT NULL,
                    req_str INTEGER NOT NULL DEFAULT 0, hit_mod INTEGER NOT NULL DEFAULT 0,
                    power_k INTEGER NOT NULL DEFAULT 0, crit_c INTEGER NOT NULL DEFAULT 10,
                    extra_db INTEGER NOT NULL DEFAULT 0, range_m TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE armors (
                    id TEXT PRIMARY KEY, pack_id TEXT NOT NULL, name TEXT NOT NULL,
                    sub_category TEXT NOT NULL, sub_category_ja TEXT NOT NULL DEFAULT '',
                    rank TEXT, req_str INTEGER NOT NULL DEFAULT 0,
                    eva_mod INTEGER NOT NULL DEFAULT 0, def_point INTEGER NOT NULL DEFAULT 0,
                    price INTEGER, is_magical INTEGER NOT NULL DEFAULT 0,
                    notes_json TEXT NOT NULL DEFAULT '[]', description TEXT, ext_json TEXT NOT NULL DEFAULT '{}'
                )
            """)
            db.execSQL("""
                CREATE TABLE monsters (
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
                CREATE TABLE monster_parts (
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
                CREATE TABLE combat_sessions (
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
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("CREATE TABLE IF NOT EXISTS app_kv (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS characters (id TEXT PRIMARY KEY, name TEXT NOT NULL, data_json TEXT NOT NULL, updated_at INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS calc_presets (slot INTEGER PRIMARY KEY, data_json TEXT NOT NULL, updated_at INTEGER NOT NULL)")
                try { db.execSQL("ALTER TABLE weapons ADD COLUMN sub_category_ja TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
                try { db.execSQL("ALTER TABLE armors ADD COLUMN sub_category_ja TEXT NOT NULL DEFAULT ''") } catch (_: Exception) {}
            }
        }
    }
}
