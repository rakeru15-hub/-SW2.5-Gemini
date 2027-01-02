package com.example.sw25floating.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.sw25floating.calc.CalcPreset
import com.example.sw25floating.calc.PresetRepository
import com.example.sw25floating.character.AccessoryEntry
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.character.ArmorComboEntry
import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.CharacterGolemConfig
import com.example.sw25floating.character.CharacterGrowthEngine
import com.example.sw25floating.character.CharacterMountConfig
import com.example.sw25floating.character.CharacterRepository
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.CharacterUndeadConfig
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowRepository
import com.example.sw25floating.character.GolemRuleCatalog
import com.example.sw25floating.character.OwnedItemEntry
import com.example.sw25floating.character.UndeadRuleCatalog
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.character.YutoSheetConverter
import com.example.sw25floating.world.PendingCraftOrder
import com.example.sw25floating.world.RaxiaCalendarState
import com.example.sw25floating.world.RaxiaWorldRepository
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * 冒険データ全体のインポート・エクスポート ＆ 将来の仕様改修・旧バージョン・ゆとシートⅡ間の自動コンバートエンジン
 */
object AdventureBackupManager {

    const val FORMAT_ADVENTURE_BACKUP = "sw25_adventure_backup"
    const val CURRENT_BACKUP_SCHEMA_VERSION = 1
    private const val CURRENT_MASTER_ASSET_VERSION = 24
    private const val MAGIC_HISTORY_PREFS = "sw25_magic_history"

    private val RUNTIME_MOD_TABLES = listOf(
        "data_packs",
        "weapons",
        "weapon_modes",
        "armors",
        "items",
        "monsters",
        "monster_parts",
        "world_macro_regions",
        "world_regions",
        "world_facilities",
        "world_routes",
        "world_npcs"
    )

    enum class DetectedInputKind {
        ADVENTURE_BACKUP,
        CHARACTER_LIST,
        SINGLE_CHARACTER_YUTO,
        MOD_DATA_PACK,
        INVALID
    }

    data class BackupInspectionResult(
        val kind: DetectedInputKind,
        val exportedAt: String = "",
        val sourceMasterVersion: Int = 0,
        val sourceSchemaVersion: Int = 0,
        val characterCount: Int = 0,
        val partyCount: Int = 0,
        val standbyCount: Int = 0,
        val characterPreviewLines: List<String> = emptyList(),
        val fellowCount: Int = 0,
        val currentRegionName: String = "",
        val calendarDisplay: String = "",
        val scenarioSaveCount: Int = 0,
        val pendingCraftCount: Int = 0,
        val modPackCount: Int = 0,
        val conversionNotes: List<String> = emptyList(),
        val errorMessage: String = ""
    )

    data class ImportExecutionReport(
        val success: Boolean,
        val importedCharacterCount: Int = 0,
        val importedFellowCount: Int = 0,
        val importedScenarioCount: Int = 0,
        val importedModPackCount: Int = 0,
        val conversionNotes: List<String> = emptyList(),
        val primaryImportedSheet: CharacterSheet? = null,
        val message: String = ""
    )

    fun defaultBackupFileName(): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.JAPAN).format(Date())
        return "sw25_adventure_backup_$ts.json"
    }

    fun buildCurrentSaveQuickSummary(context: Context): String {
        val db = Sw25Database.getInstance(context)
        val chars = CharacterRepository.loadAll(context)
        val partyCnt = chars.count { it.inParty }
        val standbyCnt = chars.size - partyCnt
        val fellows = FellowRepository.loadAll(context)
        val regId = RaxiaWorldRepository.getCurrentPartyRegionId(context)
        val regName = db.loadWorldRegions().firstOrNull { it.id == regId }?.name?.substringBefore("（") ?: "ハーヴェス"
        val cal = RaxiaWorldRepository.loadCalendar(context).formatDisplay()
        val scenarioCnt = countRuntimeScenarioSaves(db)
        return "PC ${chars.size}名（出撃${partyCnt}・待機${standbyCnt}）／ フェロー${fellows.size}名\n現在地: $regName ｜ $cal ｜ 進行記録: ${scenarioCnt}件"
    }

    private fun countRuntimeScenarioSaves(db: Sw25Database): Int {
        var count = 0
        db.openRuntimeReadable().rawQuery(
            "SELECT value FROM app_kv WHERE key LIKE 'scenario_save_%'",
            null
        ).use { c ->
            while (c.moveToNext()) {
                if (c.getString(0).isNotBlank()) count++
            }
        }
        return count
    }

    // =========================================================================
    // 1. 冒険データ全体のエクスポート
    // =========================================================================
    fun exportAdventureDataJson(context: Context): String {
        val db = Sw25Database.getInstance(context)
        val rt = db.openRuntimeReadable()
        val nowStr = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.JAPAN).format(Date())

        val characters = CharacterRepository.loadAll(context)
        val fellows = FellowRepository.loadAll(context)
        val regId = RaxiaWorldRepository.getCurrentPartyRegionId(context)
        val regName = db.loadWorldRegions().firstOrNull { it.id == regId }?.name ?: "ハーヴェス王国"
        val calStr = RaxiaWorldRepository.loadCalendar(context).formatDisplay()

        // updated_at 情報も保持して並び順を完全再現
        val updatedAtMap = mutableMapOf<String, Long>()
        rt.rawQuery("SELECT id, updated_at FROM characters", null).use { c ->
            while (c.moveToNext()) {
                updatedAtMap[c.getString(0)] = c.getLong(1)
            }
        }

        val kvObj = JSONObject()
        var scenarioCnt = 0
        rt.rawQuery("SELECT key, value FROM app_kv ORDER BY key", null).use { c ->
            while (c.moveToNext()) {
                val k = c.getString(0)
                val v = c.getString(1)
                kvObj.put(k, v)
                if (k.startsWith("scenario_save_") && v.isNotBlank()) scenarioCnt++
            }
        }

        val presetsObj = JSONObject()
        db.loadPresetJsonMap().forEach { (slot, raw) ->
            val parsed = try { JSONObject(raw) } catch (_: Exception) { null }
            if (parsed != null) presetsObj.put(slot.toString(), parsed) else presetsObj.put(slot.toString(), raw)
        }

        val combatSessionsArr = dumpTableRowsAsJsonArray(rt, "combat_sessions")

        val modTablesObj = JSONObject()
        for (tbl in RUNTIME_MOD_TABLES) {
            val arr = dumpTableRowsAsJsonArray(rt, tbl)
            if (arr.length() > 0) {
                modTablesObj.put(tbl, arr)
            }
        }
        val customPackCount = modTablesObj.optJSONArray("data_packs")?.length() ?: 0

        val magicPrefsObj = JSONObject()
        val mPrefs = context.getSharedPreferences(MAGIC_HISTORY_PREFS, Context.MODE_PRIVATE)
        mPrefs.all.forEach { (k, v) ->
            if (v != null) magicPrefsObj.put(k, v.toString())
        }

        val root = JSONObject().apply {
            put("format", FORMAT_ADVENTURE_BACKUP)
            put("backupSchemaVersion", CURRENT_BACKUP_SCHEMA_VERSION)
            put("exportedAt", nowStr)
            put("appVersionName", "2.0.0")
            put("masterAssetVersion", CURRENT_MASTER_ASSET_VERSION)
            put("runtimeDbVersion", 4)

            put("summary", JSONObject().apply {
                put("characterCount", characters.size)
                put("partyCount", characters.count { it.inParty })
                put("standbyCount", characters.count { !it.inParty })
                put("fellowCount", fellows.size)
                put("currentRegionId", regId)
                put("currentRegionName", regName)
                put("calendarDisplay", calStr)
                put("scenarioProgressCount", scenarioCnt)
                put("customModPackCount", customPackCount)
            })

            put("characters", JSONArray().apply {
                characters.forEachIndexed { idx, s ->
                    val cJson = YutoSheetConverter.toJson(s)
                    val uTs: Long = updatedAtMap[s.id] ?: (System.currentTimeMillis() - idx.toLong())
                    cJson.put("_sw25UpdatedAt", uTs)
                    put(cJson)
                }
            })

            put("appKv", kvObj)
            put("calcPresets", presetsObj)
            put("combatSessions", combatSessionsArr)
            put("magicHistoryPrefs", magicPrefsObj)
            put("runtimeModTables", modTablesObj)
        }
        return root.toString(2)
    }

    private fun dumpTableRowsAsJsonArray(db: SQLiteDatabase, tableName: String): JSONArray {
        val arr = JSONArray()
        try {
            db.rawQuery("SELECT * FROM $tableName", null).use { c ->
                val colCount = c.columnCount
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until colCount) {
                        val colName = c.getColumnName(i)
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> row.put(colName, JSONObject.NULL)
                            Cursor.FIELD_TYPE_INTEGER -> row.put(colName, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> row.put(colName, c.getDouble(i))
                            Cursor.FIELD_TYPE_STRING -> row.put(colName, c.getString(i))
                            else -> row.put(colName, c.getString(i) ?: "")
                        }
                    }
                    arr.put(row)
                }
            }
        } catch (_: Exception) {
        }
        return arr
    }

    // =========================================================================
    // 2. 入力JSON自動判別 ＆ ドライラン検証（プレビュー生成）
    // =========================================================================
    fun inspectAndPreviewInputJson(context: Context, rawJson: String): BackupInspectionResult {
        val trimmed = rawJson.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) {
            return BackupInspectionResult(DetectedInputKind.INVALID, errorMessage = "JSONデータが空です。")
        }
        val db = Sw25Database.getInstance(context)
        val notes = mutableListOf<String>()

        return try {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                val converted = mutableListOf<CharacterSheet>()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        converted.add(convertAndRepairCharacterSheet(context, obj, notes))
                    }
                }
                if (converted.isEmpty()) {
                    return BackupInspectionResult(DetectedInputKind.INVALID, errorMessage = "配列内に有効なキャラクターが見つかりませんでした。")
                }
                notes.add(0, "複数キャラクター配列JSONを検出（現在の冒険データへキャラクターとして取り込み可能）")
                return BackupInspectionResult(
                    kind = DetectedInputKind.CHARACTER_LIST,
                    characterCount = converted.size,
                    partyCount = converted.count { it.inParty },
                    standbyCount = converted.count { !it.inParty },
                    characterPreviewLines = converted.take(6).map { formatPcPreviewLine(it) },
                    conversionNotes = notes.distinct()
                )
            }

            val root = JSONObject(trimmed)
            val format = root.optString("format", "")

            // A. フル冒険データバックアップ（過去/将来スキーマ互換）
            if (format == FORMAT_ADVENTURE_BACKUP || (root.has("appKv") && root.has("characters"))) {
                val schemaVer = root.optInt("backupSchemaVersion", 1)
                val masterVer = root.optInt("masterAssetVersion", 0)
                if (schemaVer > CURRENT_BACKUP_SCHEMA_VERSION) {
                    notes.add("新しいバックアップ形式 (v$schemaVer) を検出：現行アプリのスキーマに合わせて互換コンバートします")
                }
                if (masterVer in 1 until CURRENT_MASTER_ASSET_VERSION) {
                    notes.add("旧マスターDB世代 (v$masterVer → v$CURRENT_MASTER_ASSET_VERSION) のデータを現行ルール定義へ自動補正します")
                } else if (masterVer > CURRENT_MASTER_ASSET_VERSION) {
                    notes.add("上位マスターDB世代 (v$masterVer) のデータを検出：未知のIDや地域を安全にフォールバック変換します")
                }

                val charArr = root.optJSONArray("characters") ?: JSONArray()
                val convertedChars = mutableListOf<CharacterSheet>()
                for (i in 0 until charArr.length()) {
                    charArr.optJSONObject(i)?.let { obj ->
                        convertedChars.add(convertAndRepairCharacterSheet(context, obj, notes))
                    }
                }

                val kvObj = root.optJSONObject("appKv") ?: JSONObject()
                val rawRegId = kvObj.optString("raxia_current_party_region_id", "")
                    .ifBlank { root.optJSONObject("summary")?.optString("currentRegionId", "").orEmpty() }
                val resolvedRegId = resolveRegionIdWithFuzzyFallback(
                    db = db,
                    rawRegionId = rawRegId,
                    fallbackRegionName = root.optJSONObject("summary")?.optString("currentRegionName", "").orEmpty(),
                    notesOut = notes
                )
                val regName = db.loadWorldRegions().firstOrNull { it.id == resolvedRegId }?.name ?: resolvedRegId

                val calRaw = kvObj.optString("raxia_world_calendar_v1", "")
                val calDisp = if (calRaw.isNotBlank()) {
                    sanitizeCalendarState(calRaw, notes).formatDisplay()
                } else {
                    root.optJSONObject("summary")?.optString("calendarDisplay", "第1年目 4月1日(春) 08:00").orEmpty()
                }

                var scenarioCnt = 0
                kvObj.keys().forEach { k ->
                    if (k.startsWith("scenario_save_") && kvObj.optString(k, "").isNotBlank()) {
                        scenarioCnt++
                    }
                }
                if (kvObj.has("sw25_griffon_platoons_v1") && !kvObj.has("sw25_griffon_platoons_v2")) {
                    notes.add("旧プラトーン編成データ (v1) を現行 v2 形式へ自動コンバートします")
                }

                val fellowsCnt = try {
                    val fRaw = kvObj.optString("sw25_fellows_v1", "")
                    if (fRaw.isNotBlank()) JSONArray(fRaw).length() else 0
                } catch (_: Exception) {
                    0
                }

                val craftCnt = try {
                    val cRaw = kvObj.optString("raxia_pending_craft_orders_v1", "")
                    if (cRaw.isNotBlank()) JSONArray(cRaw).length() else 0
                } catch (_: Exception) {
                    0
                }

                val modTables = root.optJSONObject("runtimeModTables")
                val modPackCnt = modTables?.optJSONArray("data_packs")?.length() ?: 0
                if (modTables != null) {
                    inspectModTableSchemaDiffs(db.openRuntimeReadable(), modTables, notes)
                }

                BackupInspectionResult(
                    kind = DetectedInputKind.ADVENTURE_BACKUP,
                    exportedAt = root.optString("exportedAt", ""),
                    sourceMasterVersion = masterVer,
                    sourceSchemaVersion = schemaVer,
                    characterCount = convertedChars.size,
                    partyCount = convertedChars.count { it.inParty },
                    standbyCount = convertedChars.count { !it.inParty },
                    characterPreviewLines = convertedChars.take(6).map { formatPcPreviewLine(it) },
                    fellowCount = fellowsCnt,
                    currentRegionName = regName,
                    calendarDisplay = calDisp,
                    scenarioSaveCount = scenarioCnt,
                    pendingCraftCount = craftCnt,
                    modPackCount = modPackCnt,
                    conversionNotes = notes.distinct()
                )
            }
            // B. キャラクターリストのみのJSONオブジェクト
            else if (root.has("characters") && root.optJSONArray("characters") != null) {
                val arr = root.getJSONArray("characters")
                val converted = mutableListOf<CharacterSheet>()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { converted.add(convertAndRepairCharacterSheet(context, it, notes)) }
                }
                BackupInspectionResult(
                    kind = DetectedInputKind.CHARACTER_LIST,
                    characterCount = converted.size,
                    partyCount = converted.count { it.inParty },
                    standbyCount = converted.count { !it.inParty },
                    characterPreviewLines = converted.take(6).map { formatPcPreviewLine(it) },
                    conversionNotes = notes.distinct()
                )
            }
            // C. MOD拡張データパック
            else if (root.has("pack") && (root.has("weapons") || root.has("items") || root.has("regions") || root.has("monsters") || root.has("scenarios"))) {
                val packName = root.optJSONObject("pack")?.optString("name", "MODパック").orEmpty()
                notes.add("MOD・地域拡張データパック「$packName」を検出しました")
                BackupInspectionResult(
                    kind = DetectedInputKind.MOD_DATA_PACK,
                    modPackCount = 1,
                    conversionNotes = notes.distinct()
                )
            }
            // D. 単体キャラクター（ゆとシートⅡ JSON / 旧キャラJSON）
            else if (looksLikeCharacterJson(root)) {
                val sheet = convertAndRepairCharacterSheet(context, root, notes)
                BackupInspectionResult(
                    kind = DetectedInputKind.SINGLE_CHARACTER_YUTO,
                    characterCount = 1,
                    partyCount = if (sheet.inParty) 1 else 0,
                    standbyCount = if (sheet.inParty) 0 else 1,
                    characterPreviewLines = listOf(formatPcPreviewLine(sheet)),
                    conversionNotes = notes.distinct()
                )
            } else {
                BackupInspectionResult(
                    kind = DetectedInputKind.INVALID,
                    errorMessage = "未対応のJSON形式です（冒険バックアップJSONまたはゆとシートⅡ互換JSONを選択してください）。"
                )
            }
        } catch (e: Exception) {
            BackupInspectionResult(
                kind = DetectedInputKind.INVALID,
                errorMessage = "JSONの解析に失敗しました: ${e.message}"
            )
        }
    }

    private fun looksLikeCharacterJson(obj: JSONObject): Boolean {
        return obj.has("characterName") ||
            obj.has("race") ||
            obj.has("sttBaseTec") ||
            obj.has("sttBaseA") ||
            obj.has("expTotal") ||
            obj.has("history0Exp") ||
            obj.has("weapon1Name") ||
            obj.has("weapons") ||
            CharacterSheet.ALL_SKILL_KEYS.any { (k, _) -> obj.has(k) }
    }

    private fun formatPcPreviewLine(s: CharacterSheet): String {
        val tag = if (s.inParty) "[出撃]" else "[待機]"
        val topSk = s.highestSkillLabel(includeLevel = true).let { if (it.isNotBlank()) " / $it" else "" }
        return "$tag ${s.characterName}（Lv.${s.adventurerLevel()} ${s.race}$topSk）"
    }

    // =========================================================================
    // 3. キャラクターシートの多段階スキーマ正規化・互換コンバート
    // =========================================================================
    fun convertAndRepairCharacterSheet(
        context: Context,
        sourceObj: JSONObject,
        notesOut: MutableList<String>? = null
    ): CharacterSheet {
        val db = Sw25Database.getInstance(context)
        val normalizedObj = JSONObject(sourceObj.toString())
        val charLabel = normalizedObj.optString("characterName", "名称未入力").ifBlank { "冒険者" }

        // 1) カンマ付き数値文字列や旧キーの事前正規化
        val numericKeys = listOf(
            "expTotal", "history0Exp", "history0Money", "money", "deposit", "debt",
            "history0Honor", "honor", "dishonor", "honorOffset", "dishonorOffset", "sin",
            "sttBaseTec", "sttBasePhy", "sttBaseSpi",
            "sttBaseA", "sttBaseB", "sttBaseC", "sttBaseD", "sttBaseE", "sttBaseF",
            "sttPreGrowA", "sttPreGrowB", "sttPreGrowC", "sttPreGrowD", "sttPreGrowE", "sttPreGrowF",
            "sttGrowA", "sttGrowB", "sttGrowC", "sttGrowD", "sttGrowE", "sttGrowF",
            "sttAddA", "sttAddB", "sttAddC", "sttAddD", "sttAddE", "sttAddF",
            "sw25InitialExp", "sw25EarnedExp", "sw25FumbleExp"
        )
        for (nk in numericKeys) {
            if (normalizedObj.has(nk) && !normalizedObj.isNull(nk)) {
                val rawVal = normalizedObj.opt(nk)
                if (rawVal is String) {
                    val cleaned = rawVal.replace(",", "").replace("G", "").replace("点", "").trim().removePrefix("+")
                    cleaned.toIntOrNull()?.let { normalizedObj.put(nk, it) }
                }
            }
        }

        // 2) 旧ゆとシート・別形式スキルキー（lvMys → lvGeo, levelFig → lvFig, skillsオブジェクト等）の吸収
        if (normalizedObj.has("lvMys") && !normalizedObj.has("lvGeo")) {
            val v = normalizedObj.optString("lvMys", "").trim().toIntOrNull() ?: normalizedObj.optInt("lvMys", 0)
            if (v > 0) {
                normalizedObj.put("lvGeo", v)
                notesOut?.add("「$charLabel」の旧ジオマンサーキー(lvMys)を現行キー(lvGeo)へ変換")
            }
        }
        val nameToSkillKey = CharacterSheet.ALL_SKILL_KEYS.associate { (k, name) -> name to k }
        normalizedObj.optJSONObject("skills")?.let { skObj ->
            skObj.keys().forEach { k ->
                val targetKey = when {
                    CharacterSheet.SKILL_DEF_MAP.containsKey(k) -> k
                    nameToSkillKey.containsKey(k) -> nameToSkillKey[k]
                    k == "lvMys" -> "lvGeo"
                    else -> null
                }
                if (targetKey != null && !normalizedObj.has(targetKey)) {
                    val lv = skObj.optString(k, "").trim().toIntOrNull() ?: skObj.optInt(k, 0)
                    if (lv > 0) normalizedObj.put(targetKey, lv)
                }
            }
        }
        CharacterSheet.ALL_SKILL_KEYS.forEach { (lvKey, jpName) ->
            val altLevelKey = "level" + lvKey.removePrefix("lv")
            if (!normalizedObj.has(lvKey) && normalizedObj.has(altLevelKey)) {
                val v = normalizedObj.optString(altLevelKey, "").trim().toIntOrNull() ?: normalizedObj.optInt(altLevelKey, 0)
                if (v > 0) normalizedObj.put(lvKey, v)
            } else if (!normalizedObj.has(lvKey) && normalizedObj.has(jpName)) {
                val v = normalizedObj.optString(jpName, "").trim().toIntOrNull() ?: normalizedObj.optInt(jpName, 0)
                if (v > 0) normalizedObj.put(lvKey, v)
            }
        }

        // 3) 旧形式の exp のみ保存されていた場合の獲得経験点整合
        if (normalizedObj.has("exp") && !normalizedObj.has("expTotal") && !normalizedObj.has("sw25EarnedExp")) {
            val legacyExp = normalizedObj.optString("exp", "").replace(",", "").trim().toIntOrNull()
                ?: normalizedObj.optInt("exp", 3000)
            normalizedObj.put("expTotal", legacyExp)
        }

        var sheet = YutoSheetConverter.fromJson(normalizedObj)

        // 4) 種族表記ゆれ＆種族特徴欠落の自動補完
        val canonicalVariant = ArcaneRelicRaceCatalog.findVariant(sheet.race, sheet.raceAbility)
        val masterRaces = db.loadRaces()
        val halfToFullRace = sheet.race.trim()
            .replace("(", "（")
            .replace(")", "）")
        val resolvedRaceName = when {
            masterRaces.any { it.name == sheet.race.trim() } -> sheet.race.trim()
            masterRaces.any { it.name == halfToFullRace } -> {
                notesOut?.add("「$charLabel」の種族表記を「$halfToFullRace」へ正規化")
                halfToFullRace
            }
            canonicalVariant != null && sheet.race.contains(canonicalVariant.parentRaceName) &&
                sheet.race.contains("(") -> canonicalVariant.displayName
            else -> sheet.race.trim().ifBlank { "人間" }
        }
        var resolvedRaceAbility = sheet.raceAbility.trim()
        if (resolvedRaceAbility.isBlank()) {
            val matchedMasterRace: MasterRace? = masterRaces.firstOrNull { r -> r.name == resolvedRaceName }
                ?: canonicalVariant?.let { v -> masterRaces.firstOrNull { r -> r.id == v.parentRaceId || r.name == v.parentRaceName } }
            if (matchedMasterRace != null) {
                resolvedRaceAbility = extractFeatureNames(matchedMasterRace.featuresJson)
                if (resolvedRaceAbility.isNotBlank()) {
                    notesOut?.add("「$charLabel」の種族特徴データをマスターDBから補完")
                }
            }
        }

        // 5) 戦闘特技・技芸スロットのローマ数字・括弧・旧キー正規化
        val masterFeats = db.searchFeats("")
        val featLookup = masterFeats.associateBy { normalizeLookupToken(it.name) }
        val repairedFeatSlots = LinkedHashMap<String, String>()
        sheet.featSlots.forEach { (rawSlot, rawFeat) ->
            val slotKey = when (rawSlot.trim()) {
                "1bat", "lv1bat", "combatFeatsLv1bat" -> "bat"
                else -> rawSlot.trim().removePrefix("Lv").removePrefix("lv")
            }
            val cleanCore = normalizeRomanNumeralsInSkillName(rawFeat.removePrefix("《").removeSuffix("》").trim())
            if (cleanCore.isNotBlank()) {
                val canonicalCore = featLookup[normalizeLookupToken(cleanCore)]?.name?.removePrefix("《")?.removeSuffix("》")
                    ?: cleanCore
                if (canonicalCore != rawFeat.removePrefix("《").removeSuffix("》").trim()) {
                    notesOut?.add("「$charLabel」の戦闘特技表記「$rawFeat」→「《$canonicalCore》」へ正規化")
                }
                repairedFeatSlots[slotKey] = "《$canonicalCore》"
            }
        }

        val masterArts = db.searchArts("")
        val artLookup = masterArts.associateBy { normalizeLookupToken(it.name) }
        val repairedArtSlots = LinkedHashMap<String, List<String>>()
        sheet.artSlots.forEach { (artType, list) ->
            val canonicalType = when (artType.trim()) {
                "呪歌・終律" -> "呪歌"
                "鼓咆・陣率" -> "鼓咆"
                else -> artType.trim()
            }
            val cleanedList = list.mapNotNull { rawArt ->
                val core = normalizeRomanNumeralsInSkillName(rawArt.removePrefix("【").removeSuffix("】").trim())
                if (core.isBlank()) null
                else {
                    val matched = artLookup[normalizeLookupToken(core)]?.name?.removePrefix("【")?.removeSuffix("】") ?: core
                    "【$matched】"
                }
            }
            if (cleanedList.isNotEmpty()) {
                val prev = repairedArtSlots[canonicalType].orEmpty()
                repairedArtSlots[canonicalType] = (prev + cleanedList).distinct()
            }
        }

        // 6) 武器・防具・防具合算・装飾品10部位のマスター照合＆整合修復
        val masterWeapons = db.searchWeapons(limit = 600)
        val masterArmors = db.searchArmors(limit = 300)
        val repairedWeapons = sheet.weapons.map { w ->
            repairWeaponEntry(w, sheet.skills, masterWeapons, charLabel, notesOut)
        }.ifEmpty {
            listOf(WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra"))
        }

        val repairedArmors = sheet.armors.map { a ->
            repairArmorEntry(a, masterArmors)
        }.toMutableList()
        if (repairedArmors.isEmpty()) {
            repairedArmors.add(ArmorEntry(name = "", category = "非金属鎧", reqStr = 0, defPoint = 0))
            repairedArmors.add(ArmorEntry(name = "", category = "盾", reqStr = 0, defPoint = 0))
        }

        val validArmorRange = repairedArmors.indices.toSet()
        val repairedCombos = sheet.armorCombos.map { c ->
            val validIndices = c.checkedIndices.filter { it in validArmorRange }.distinct()
            val validSkill = if (c.skillKey == "auto" || c.skillKey == "none" || CharacterSheet.SKILL_DEF_MAP.containsKey(c.skillKey)) {
                c.skillKey
            } else {
                "auto"
            }
            c.copy(skillKey = validSkill, checkedIndices = validIndices)
        }.ifEmpty {
            listOf(ArmorComboEntry(skillKey = "auto", checkedIndices = repairedArmors.indices.toList()))
        }

        val repairedAccessories = repairAccessorySlots(sheet.accessories)

        // 7) 騎獣・ゴーレム・アンデッド等のID変更フォールバック修復
        val repairedMount = repairMountConfig(db, sheet.mountConfig, charLabel, notesOut)
        val repairedGolem = repairGolemConfig(sheet.golemConfig, charLabel, notesOut)
        val repairedUndead = repairUndeadConfig(sheet.undeadConfig, charLabel, notesOut)
        val repairedFamiliar = sheet.familiarConfig.let { fc ->
            if (fc.enabled && fc.familiarMonsterId.isBlank()) {
                fc.copy(familiarMonsterId = "mon_ファミリア_lv0_ファミリア・猫")
            } else {
                fc
            }
        }

        // 8) 地域ID正規化
        val canonicalRegion = resolveRegionIdWithFuzzyFallback(db, sheet.currentRegionId, "", notesOut)

        // 9) 経験点合計と内訳の厳密一致保証
        val cleanSkills = sheet.skills.filter { (k, lv) ->
            CharacterSheet.SKILL_DEF_MAP.containsKey(k) && lv in 1..17
        }.mapValues { (_, lv) -> lv.coerceIn(1, 15) }

        val totalAuthoritativeExp = maxOf(
            sheet.exp,
            sheet.initialExp + sheet.earnedExp + sheet.fumbleExp
        ).coerceAtLeast(0)
        val fixedInitExp = sheet.initialExp.coerceAtLeast(0)
        val fixedFumbleExp = sheet.fumbleExp.coerceAtLeast(0)
        val fixedEarnedExp = (totalAuthoritativeExp - fixedInitExp - fixedFumbleExp).coerceAtLeast(sheet.earnedExp.coerceAtLeast(0))
        val reconciledExp = fixedInitExp + fixedEarnedExp + fixedFumbleExp

        sheet = sheet.copy(
            id = sheet.id.ifBlank { UUID.randomUUID().toString() },
            characterName = sheet.characterName.trim().ifBlank { "名称未設定" },
            race = resolvedRaceName,
            raceAbility = resolvedRaceAbility,
            skills = cleanSkills,
            exp = reconciledExp,
            initialExp = fixedInitExp,
            earnedExp = fixedEarnedExp,
            fumbleExp = fixedFumbleExp,
            money = sheet.money.coerceAtLeast(0),
            featSlots = repairedFeatSlots,
            artSlots = repairedArtSlots,
            weapons = repairedWeapons,
            armors = repairedArmors,
            armorCombos = repairedCombos,
            accessories = repairedAccessories,
            mountConfig = repairedMount,
            golemConfig = repairedGolem,
            undeadConfig = repairedUndead,
            familiarConfig = repairedFamiliar,
            currentRegionId = canonicalRegion
        )

        // 10) 所持インベントリと装備品の整合（旧データ・外部ゆとシート・カテゴリ変更対応）
        sheet = CharacterRepository.migrateLegacyInventoryIfNeeded(context, sheet)
        sheet = reconcileEquippedItemsWithInventory(db, sheet)

        return sheet
    }

    private fun extractFeatureNames(featuresJson: String): String {
        return try {
            val arr = JSONArray(featuresJson)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val name = arr.optJSONObject(i)?.optString("name", "")?.trim().orEmpty()
                if (name.isNotBlank()) {
                    list.add(if (name.startsWith("［") || name.startsWith("[")) name else "［$name］")
                }
            }
            list.joinToString("")
        } catch (_: Exception) {
            ""
        }
    }

    private fun normalizeRomanNumeralsInSkillName(raw: String): String {
        return raw
            .replace("III", "Ⅲ")
            .replace("II", "Ⅱ")
            .replace(Regex("(?<=[^A-Za-z])I$"), "Ⅰ")
            .replace("／", "/")
    }

    private fun normalizeLookupToken(s: String): String {
        return normalizeRomanNumeralsInSkillName(
            s.removePrefix("《").removeSuffix("》")
                .removePrefix("【").removeSuffix("】")
                .replace(" ", "")
                .replace("　", "")
                .replace("：", "/")
                .replace(":", "/")
                .replace("・", "")
                .trim()
        )
    }

    private fun stripCustomEquipAffixes(rawName: String): String {
        return rawName.trim()
            .removePrefix("専用")
            .removePrefix("魔法の")
            .removePrefix("銀製の")
            .removePrefix("イグニダイト加工の")
            .replace("（専用）", "")
            .replace("(専用)", "")
            .replace("+1", "")
            .replace("＋1", "")
            .trim()
    }

    private fun repairWeaponEntry(
        w: WeaponEntry,
        skills: Map<String, Int>,
        masterWeapons: List<MasterWeapon>,
        charLabel: String,
        notesOut: MutableList<String>?
    ): WeaponEntry {
        if (w.name.isBlank()) return w
        val stripped = stripCustomEquipAffixes(w.name)
        val candidates = masterWeapons.filter { it.name == w.name.trim() }.ifEmpty {
            masterWeapons.filter { it.name == stripped }
        }
        val matched = candidates.firstOrNull { it.usage == w.usage } ?: candidates.firstOrNull()
        val validSkillKey = if (CharacterSheet.SKILL_DEF_MAP.containsKey(w.skillKey)) {
            w.skillKey
        } else {
            val bestWarrior = listOf("lvFig", "lvGra", "lvBat", "lvFen", "lvSho")
                .maxByOrNull { skills[it] ?: 0 }
                ?.takeIf { (skills[it] ?: 0) > 0 }
                ?: "lvFig"
            notesOut?.add("「$charLabel」の武器「${w.name}」の使用技能キーを自動補正")
            bestWarrior
        }
        if (matched == null) {
            return w.copy(
                skillKey = validSkillKey,
                k = w.k.coerceIn(0, 100),
                critical = w.critical.coerceIn(3, 13)
            )
        }
        val fixedCat = matched.displayCategory.ifBlank { w.category.ifBlank { "ソード" } }
        return w.copy(
            category = fixedCat,
            skillKey = validSkillKey,
            usage = w.usage.ifBlank { matched.usage.ifBlank { "1H" } },
            k = (if (w.k <= 0) matched.k else w.k).coerceIn(0, 100),
            critical = (if (w.critical <= 0) matched.c else w.critical).coerceIn(3, 13)
        )
    }

    private fun repairArmorEntry(a: ArmorEntry, masterArmors: List<MasterArmor>): ArmorEntry {
        if (a.name.isBlank()) return a
        val stripped = stripCustomEquipAffixes(a.name)
        val matched = masterArmors.firstOrNull { it.name == a.name.trim() }
            ?: masterArmors.firstOrNull { it.name == stripped }
        if (matched == null) return a
        return a.copy(
            category = matched.displayCategory.ifBlank { a.category.ifBlank { "非金属鎧" } }
        )
    }

    private fun repairAccessorySlots(existing: List<AccessoryEntry>): List<AccessoryEntry> {
        val out = mutableListOf<AccessoryEntry>()
        val used = BooleanArray(existing.size)
        for (slot in CharacterSheet.ACCESSORY_SLOTS) {
            val primaryIdx = existing.indexOfFirst { it.slot == slot && !it.isSubSlot }
                .takeIf { it >= 0 }
                ?: existing.indexOfFirst { it.slot == slot }.takeIf { it >= 0 }
            if (primaryIdx != null) {
                used[primaryIdx] = true
                val p = existing[primaryIdx]
                out.add(p.copy(slot = slot, isSubSlot = false, dedicatedType = normalizeDedicatedType(p.dedicatedType)))
            } else {
                out.add(AccessoryEntry(slot = slot, isSubSlot = false))
            }
            existing.forEachIndexed { idx, item ->
                if (!used[idx] && item.slot == slot) {
                    used[idx] = true
                    out.add(item.copy(slot = slot, isSubSlot = true, dedicatedType = normalizeDedicatedType(item.dedicatedType)))
                }
            }
        }
        // 未知の部位名があった場合もデータを失わず「他」サブスロットへ安全退避
        existing.forEachIndexed { idx, item ->
            if (!used[idx] && (item.name.isNotBlank() || item.note.isNotBlank())) {
                out.add(item.copy(slot = "他", isSubSlot = true, dedicatedType = normalizeDedicatedType(item.dedicatedType)))
            }
        }
        return out
    }

    private fun normalizeDedicatedType(raw: String): String {
        val u = raw.trim().uppercase()
        return when {
            u.contains("HP") -> "HP"
            u.contains("MP") -> "MP"
            else -> ""
        }
    }

    private fun repairMountConfig(
        db: Sw25Database,
        mc: CharacterMountConfig,
        charLabel: String,
        notesOut: MutableList<String>?
    ): CharacterMountConfig {
        if (!mc.enabled && mc.mountId.isBlank()) return mc
        val mounts = db.loadMounts()
        if (mounts.isEmpty()) return mc
        val exact = mounts.firstOrNull { it.id == mc.mountId }
        if (exact != null) return mc
        val fuzzy = mounts.firstOrNull {
            (mc.customName.isNotBlank() && it.name.contains(mc.customName)) ||
                (mc.mountId.isNotBlank() && (it.id.contains(mc.mountId) || it.name.contains(mc.mountId)))
        } ?: mounts.first()
        notesOut?.add("「$charLabel」の騎獣ID (${mc.mountId}) を現行マスター「${fuzzy.name}」へ自動変換")
        return mc.copy(mountId = fuzzy.id)
    }

    private fun repairGolemConfig(
        gc: CharacterGolemConfig,
        charLabel: String,
        notesOut: MutableList<String>?
    ): CharacterGolemConfig {
        if (!gc.enabled && gc.golemMonsterId.isBlank()) return gc
        if (GolemRuleCatalog.materialInfoFor(gc.golemMonsterId) != null) return gc
        val fallback = GolemRuleCatalog.GOLEM_MATERIALS.firstOrNull { m ->
            gc.customName.isNotBlank() && m.golemName.contains(gc.customName)
        } ?: GolemRuleCatalog.GOLEM_MATERIALS.firstOrNull()
        return if (fallback != null) {
            notesOut?.add("「$charLabel」のゴーレムIDを「${fallback.golemName}」へ自動変換")
            gc.copy(golemMonsterId = fallback.monsterId)
        } else {
            gc
        }
    }

    private fun repairUndeadConfig(
        uc: CharacterUndeadConfig,
        charLabel: String,
        notesOut: MutableList<String>?
    ): CharacterUndeadConfig {
        if (!uc.enabled && uc.undeadMonsterId.isBlank()) return uc
        if (UndeadRuleCatalog.specFor(uc.undeadMonsterId) != null) return uc
        val fallback = UndeadRuleCatalog.UNDEAD_SPECS.firstOrNull { sp ->
            uc.customName.isNotBlank() && sp.undeadName.contains(uc.customName)
        } ?: UndeadRuleCatalog.UNDEAD_SPECS.firstOrNull()
        return if (fallback != null) {
            notesOut?.add("「$charLabel」のアンデッドIDを「${fallback.undeadName}」へ自動変換")
            uc.copy(undeadMonsterId = fallback.monsterId)
        } else {
            uc
        }
    }

    private fun reconcileEquippedItemsWithInventory(db: Sw25Database, sheet: CharacterSheet): CharacterSheet {
        val catalog = db.loadShopCatalogItems()
        val inv = sheet.ownedInventory.filter { it.name.isNotBlank() && it.quantity > 0 }.map { entry ->
            val matched = catalog.firstOrNull { it.id == entry.itemId }
                ?: catalog.firstOrNull { it.name == entry.name }
            if (matched != null && (entry.kind.isBlank() || entry.subCategory.isBlank())) {
                entry.copy(kind = matched.kind, subCategory = matched.subCategoryJa)
            } else {
                entry
            }
        }.toMutableList()

        fun ensureOwned(name: String, preferredKinds: Set<String>, fallbackKind: String, fallbackSubCat: String, minQty: Int = 1) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed == "武器" || trimmed in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES) return
            val matched = catalog.firstOrNull { it.name == trimmed && it.kind in preferredKinds }
                ?: catalog.firstOrNull { it.name == stripCustomEquipAffixes(trimmed) && it.kind in preferredKinds }
                ?: catalog.firstOrNull { it.name == trimmed }
            val idx = inv.indexOfFirst {
                it.name == trimmed || (matched != null && it.itemId == matched.id && trimmed == matched.name)
            }
            if (idx >= 0) {
                if (inv[idx].quantity < minQty) {
                    inv[idx] = inv[idx].copy(quantity = minQty)
                }
            } else {
                inv.add(
                    OwnedItemEntry(
                        itemId = matched?.id ?: "conv_${fallbackKind}_$trimmed",
                        name = trimmed,
                        kind = matched?.kind ?: fallbackKind,
                        subCategory = matched?.subCategoryJa ?: fallbackSubCat,
                        unitPrice = matched?.basePrice ?: 0,
                        quantity = minQty
                    )
                )
            }
        }

        val weaponGroups = sheet.weapons
            .filter { it.name.isNotBlank() && it.name != "武器" && it.name !in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES }
            .groupBy { it.name.trim() }
        weaponGroups.forEach { (wName, entries) ->
            val sameUsageMax = entries.groupingBy { it.usage }.eachCount().values.maxOrNull() ?: 1
            ensureOwned(wName, setOf("weapon"), "weapon", entries.first().category.ifBlank { "ソード" }, sameUsageMax)
        }
        sheet.armors.forEach { a ->
            if (a.name.isNotBlank()) {
                val isShield = a.category == "盾"
                ensureOwned(
                    a.name,
                    if (isShield) setOf("shield") else setOf("armor"),
                    if (isShield) "shield" else "armor",
                    a.category.ifBlank { if (isShield) "盾" else "非金属鎧" }
                )
            }
        }
        val accCounts = sheet.accessories.filter { it.name.isNotBlank() }.groupingBy { it.name.trim() }.eachCount()
        accCounts.forEach { (accName, cnt) ->
            ensureOwned(accName, setOf("accessory", "skill_item", "gear"), "accessory", "装飾品", cnt)
        }
        return sheet.copy(ownedInventory = inv, inventoryInitialized = true)
    }

    // =========================================================================
    // 4. ワールド状態・KV・MODテーブルのコンバート＆インポート実行
    // =========================================================================
    fun importAdventureDataJson(
        context: Context,
        rawJson: String,
        mergeOnly: Boolean
    ): ImportExecutionReport {
        val trimmed = rawJson.trim().removePrefix("\uFEFF")
        val inspection = inspectAndPreviewInputJson(context, trimmed)
        if (inspection.kind == DetectedInputKind.INVALID) {
            return ImportExecutionReport(success = false, message = inspection.errorMessage)
        }

        val db = Sw25Database.getInstance(context)
        val notes = mutableListOf<String>()

        return try {
            when (inspection.kind) {
                DetectedInputKind.SINGLE_CHARACTER_YUTO -> {
                    val sheet = importSingleYutoCharacter(context, JSONObject(trimmed), forceInParty = null, overwriteTargetId = null, notesOut = notes)
                    ImportExecutionReport(
                        success = true,
                        importedCharacterCount = 1,
                        conversionNotes = notes.distinct(),
                        primaryImportedSheet = sheet,
                        message = "キャラクター「${sheet.characterName}」をインポートしました。"
                    )
                }

                DetectedInputKind.CHARACTER_LIST -> {
                    val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).getJSONArray("characters")
                    var firstSheet: CharacterSheet? = null
                    var count = 0
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val s = importSingleYutoCharacter(context, obj, forceInParty = null, overwriteTargetId = null, notesOut = notes)
                        if (firstSheet == null) firstSheet = s
                        count++
                    }
                    ImportExecutionReport(
                        success = true,
                        importedCharacterCount = count,
                        conversionNotes = notes.distinct(),
                        primaryImportedSheet = firstSheet,
                        message = "${count}名のキャラクターデータをインポートしました。"
                    )
                }

                DetectedInputKind.MOD_DATA_PACK -> {
                    val summary = DataPackImporter.importJsonPack(db, trimmed)
                    ImportExecutionReport(
                        success = true,
                        importedModPackCount = 1,
                        conversionNotes = listOf("MODパックとして自動判別・登録しました"),
                        message = summary.toDisplayMessage()
                    )
                }

                DetectedInputKind.ADVENTURE_BACKUP -> {
                    executeFullOrMergedBackupRestore(context, JSONObject(trimmed), mergeOnly, notes)
                }

                DetectedInputKind.INVALID -> {
                    ImportExecutionReport(success = false, message = inspection.errorMessage)
                }
            }
        } catch (e: Exception) {
            ImportExecutionReport(
                success = false,
                conversionNotes = notes.distinct(),
                message = "インポート処理中にエラーが発生しました: ${e.message}"
            )
        }
    }

    fun importSingleYutoCharacter(
        context: Context,
        rawObj: JSONObject,
        forceInParty: Boolean? = null,
        overwriteTargetId: String? = null,
        notesOut: MutableList<String>? = null
    ): CharacterSheet {
        var converted = convertAndRepairCharacterSheet(context, rawObj, notesOut)
        val existingAll = CharacterRepository.loadAll(context)

        converted = when {
            !overwriteTargetId.isNullOrBlank() -> {
                val keepParty = existingAll.firstOrNull { it.id == overwriteTargetId }?.inParty ?: converted.inParty
                converted.copy(id = overwriteTargetId, inParty = forceInParty ?: keepParty)
            }
            existingAll.any { it.id == converted.id } -> {
                converted.copy(
                    id = UUID.randomUUID().toString(),
                    inParty = forceInParty ?: converted.inParty
                )
            }
            else -> converted.copy(inParty = forceInParty ?: converted.inParty)
        }

        CharacterRepository.upsert(context, converted)
        PresetRepository.onCharacterSaved(context, converted)
        return converted
    }

    private fun executeFullOrMergedBackupRestore(
        context: Context,
        root: JSONObject,
        mergeOnly: Boolean,
        notes: MutableList<String>
    ): ImportExecutionReport {
        val db = Sw25Database.getInstance(context)
        val writable = db.openRuntimeWritable()

        val charArr = root.optJSONArray("characters") ?: JSONArray()
        val convertedChars = mutableListOf<Pair<CharacterSheet, Long>>()
        for (i in 0 until charArr.length()) {
            val obj = charArr.optJSONObject(i) ?: continue
            val ts = obj.optLong("_sw25UpdatedAt", System.currentTimeMillis() - i.toLong())
            val sheet = convertAndRepairCharacterSheet(context, obj, notes)
            convertedChars.add(sheet to ts)
        }

        val charIdsByName = convertedChars.associate { (s, _) -> s.characterName to s.id }
        val validCharIds = convertedChars.map { it.first.id }.toMutableSet()
        if (mergeOnly) {
            CharacterRepository.loadAll(context).forEach { validCharIds.add(it.id) }
        }

        val kvObj = root.optJSONObject("appKv") ?: JSONObject()
        val modTables = root.optJSONObject("runtimeModTables")
        var importedScenarioCnt = 0
        var importedFellowCnt = 0
        var importedModPackCnt = 0

        writable.beginTransaction()
        try {
            if (!mergeOnly) {
                writable.delete("characters", null, null)
                writable.delete("app_kv", null, null)
                writable.delete("calc_presets", null, null)
                writable.delete("combat_sessions", null, null)
                for (tbl in RUNTIME_MOD_TABLES) {
                    try { writable.delete(tbl, null, null) } catch (_: Exception) {}
                }
            }

            if (modTables != null) {
                for (tbl in RUNTIME_MOD_TABLES) {
                    val rowsArr = modTables.optJSONArray(tbl) ?: continue
                    val inserted = restoreDynamicTableRows(writable, tbl, rowsArr, notes)
                    if (tbl == "data_packs") importedModPackCnt = inserted
                }
            }

            convertedChars.forEach { (sheet, ts) ->
                val syncedRegion = resolveRegionIdWithFuzzyFallback(db, sheet.currentRegionId, "", notes)
                val finalSheet = if (syncedRegion != sheet.currentRegionId) sheet.copy(currentRegionId = syncedRegion) else sheet
                writable.insertWithOnConflict(
                    "characters",
                    null,
                    ContentValues().apply {
                        put("id", finalSheet.id)
                        put("name", finalSheet.characterName)
                        put("data_json", YutoSheetConverter.toJson(finalSheet).toString())
                        put("updated_at", ts)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }

            if (!mergeOnly) {
                if (kvObj.has("sw25_griffon_platoons_v1") && !kvObj.has("sw25_griffon_platoons_v2")) {
                    kvObj.put("sw25_griffon_platoons_v2", kvObj.optString("sw25_griffon_platoons_v1", "{}"))
                    notes.add("グリフォンロード旧プラトーンデータを現行 v2 へ変換しました")
                }

                val keysIter = kvObj.keys()
                while (keysIter.hasNext()) {
                    val key = keysIter.next()
                    val rawVal = kvObj.optString(key, "")
                    val convertedVal = sanitizeKvEntryOnRestore(
                        db = db,
                        key = key,
                        rawVal = rawVal,
                        summaryObj = root.optJSONObject("summary"),
                        validCharIds = validCharIds,
                        charIdsByName = charIdsByName,
                        notes = notes
                    )
                    if (key.startsWith("scenario_save_") && convertedVal.isNotBlank()) {
                        importedScenarioCnt++
                    }
                    if (key == "sw25_fellows_v1" && convertedVal.isNotBlank()) {
                        importedFellowCnt = try { JSONArray(convertedVal).length() } catch (_: Exception) { 0 }
                    }
                    writable.insertWithOnConflict(
                        "app_kv",
                        null,
                        ContentValues().apply {
                            put("key", key)
                            put("value", convertedVal)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }

                val showcase = kvObj.optString("sw25_home_showcase_char_id", "")
                if (showcase.isBlank() || showcase !in validCharIds) {
                    val fallbackLeader = convertedChars.firstOrNull { it.first.inParty }?.first?.id
                        ?: convertedChars.firstOrNull()?.first?.id.orEmpty()
                    if (fallbackLeader.isNotBlank()) {
                        upsertKvDirect(writable, "sw25_home_showcase_char_id", fallbackLeader)
                    }
                }

                root.optJSONObject("calcPresets")?.let { pObj ->
                    pObj.keys().forEach { slotStr ->
                        val slot = slotStr.toIntOrNull() ?: return@forEach
                        if (slot in 0..5) {
                            val rawPreset = pObj.optJSONObject(slotStr)?.toString() ?: pObj.optString(slotStr, "")
                            if (rawPreset.isNotBlank()) {
                                val safePreset = try {
                                    CalcPreset.fromJsonObj(slot, JSONObject(rawPreset)).toJsonObj().toString()
                                } catch (_: Exception) {
                                    null
                                }
                                if (safePreset != null) {
                                    writable.insertWithOnConflict(
                                        "calc_presets",
                                        null,
                                        ContentValues().apply {
                                            put("slot", slot)
                                            put("data_json", safePreset)
                                            put("updated_at", System.currentTimeMillis())
                                        },
                                        SQLiteDatabase.CONFLICT_REPLACE
                                    )
                                }
                            }
                        }
                    }
                }

                root.optJSONArray("combatSessions")?.let { csArr ->
                    restoreDynamicTableRows(writable, "combat_sessions", csArr, notes)
                }
            } else {
                val incomingFellowsRaw = kvObj.optString("sw25_fellows_v1", "")
                if (incomingFellowsRaw.isNotBlank()) {
                    val currentFellows = loadFellowsFromDb(writable).toMutableList()
                    val incomingArr = try { JSONArray(incomingFellowsRaw) } catch (_: Exception) { JSONArray() }
                    for (i in 0 until incomingArr.length()) {
                        val f = incomingArr.optJSONObject(i)?.let { FellowProfile.fromJson(it) } ?: continue
                        val idx = currentFellows.indexOfFirst { it.id == f.id || it.name == f.name }
                        if (idx >= 0) currentFellows[idx] = f else currentFellows.add(f)
                        importedFellowCnt++
                    }
                    val mergedArr = JSONArray().apply { currentFellows.forEach { put(it.toJson()) } }
                    upsertKvDirect(writable, "sw25_fellows_v1", mergedArr.toString())
                }

                val incomingLedgerRaw = kvObj.optString("sw25_char_growth_ledger_v1", "")
                if (incomingLedgerRaw.isNotBlank()) {
                    val curLedger = try {
                        JSONObject(queryKvDirect(writable, "sw25_char_growth_ledger_v1") ?: "{}")
                    } catch (_: Exception) {
                        JSONObject()
                    }
                    val incLedger = sanitizeGrowthLedgerJson(incomingLedgerRaw, validCharIds, charIdsByName, notes)
                    incLedger.keys().forEach { cid ->
                        curLedger.put(cid, incLedger.getJSONObject(cid))
                    }
                    upsertKvDirect(writable, "sw25_char_growth_ledger_v1", curLedger.toString())
                }
            }

            writable.setTransactionSuccessful()
        } finally {
            writable.endTransaction()
        }

        if (!mergeOnly) {
            val mPrefs = context.getSharedPreferences(MAGIC_HISTORY_PREFS, Context.MODE_PRIVATE)
            val editor = mPrefs.edit().clear()
            root.optJSONObject("magicHistoryPrefs")?.let { mp ->
                mp.keys().forEach { k -> editor.putString(k, mp.optString(k, "[]")) }
            }
            editor.apply()
        }

        PresetRepository.ensureCharacterLinked(context)

        val modeLabel = if (mergeOnly) "追加マージ" else "完全復元"
        return ImportExecutionReport(
            success = true,
            importedCharacterCount = convertedChars.size,
            importedFellowCount = importedFellowCnt,
            importedScenarioCount = importedScenarioCnt,
            importedModPackCount = importedModPackCnt,
            conversionNotes = notes.distinct(),
            primaryImportedSheet = convertedChars.firstOrNull()?.first,
            message = "冒険データの${modeLabel}が完了しました（PC ${convertedChars.size}名" +
                (if (!mergeOnly) "／進行記録 ${importedScenarioCnt}件" else "") + "）。"
        )
    }

    private fun queryKvDirect(db: SQLiteDatabase, key: String): String? {
        db.rawQuery("SELECT value FROM app_kv WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return null
    }

    private fun upsertKvDirect(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "app_kv",
            null,
            ContentValues().apply {
                put("key", key)
                put("value", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun loadFellowsFromDb(db: SQLiteDatabase): List<FellowProfile> {
        val raw = queryKvDirect(db, "sw25_fellows_v1").orEmpty()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(FellowProfile::fromJson) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun sanitizeKvEntryOnRestore(
        db: Sw25Database,
        key: String,
        rawVal: String,
        summaryObj: JSONObject?,
        validCharIds: Set<String>,
        charIdsByName: Map<String, String>,
        notes: MutableList<String>
    ): String {
        if (rawVal.isBlank()) return rawVal
        return when {
            key == "raxia_current_party_region_id" -> {
                resolveRegionIdWithFuzzyFallback(
                    db = db,
                    rawRegionId = rawVal,
                    fallbackRegionName = summaryObj?.optString("currentRegionName", "").orEmpty(),
                    notesOut = notes
                )
            }

            key == "raxia_world_calendar_v1" -> {
                sanitizeCalendarState(rawVal, notes).toJson().toString()
            }

            key == "sw25_char_growth_ledger_v1" -> {
                sanitizeGrowthLedgerJson(rawVal, validCharIds, charIdsByName, notes).toString()
            }

            key == "raxia_pending_craft_orders_v1" -> {
                sanitizePendingCraftOrdersJson(db, rawVal, validCharIds, charIdsByName, notes)
            }

            key == "raxia_unlocked_shrines_v1" || key == "raxia_shallow_abysses_v1" || key == "raxia_guild_quests_v1" -> {
                remapRegionKeyedJsonObject(db, rawVal, notes)
            }

            key == "sw25_fellows_v1" -> {
                try {
                    val arr = JSONArray(rawVal)
                    val clean = JSONArray()
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { clean.put(FellowProfile.fromJson(it).toJson()) }
                    }
                    clean.toString()
                } catch (_: Exception) {
                    "[]"
                }
            }

            key.startsWith("scenario_save_") -> {
                sanitizeScenarioSaveJson(rawVal, validCharIds, notes)
            }

            else -> rawVal
        }
    }

    private fun sanitizeCalendarState(rawVal: String, notes: MutableList<String>): RaxiaCalendarState {
        return try {
            val parsed = RaxiaCalendarState.fromJson(rawVal)
            val fixedYear = parsed.year.coerceAtLeast(1)
            val fixedMonth = parsed.month.coerceIn(1, 12)
            val fixedDay = parsed.day.coerceIn(1, 30)
            val fixedHour = parsed.hour.coerceIn(0, 23)
            if (fixedYear != parsed.year || fixedMonth != parsed.month || fixedDay != parsed.day || fixedHour != parsed.hour) {
                notes.add("ラクシア暦の範囲外数値を正常範囲へ補正しました")
            }
            RaxiaCalendarState(
                year = fixedYear,
                month = fixedMonth,
                day = fixedDay,
                hour = fixedHour
            )
        } catch (_: Exception) {
            notes.add("破損していた暦データを初期暦（第1年目4月1日）へ安全復旧しました")
            RaxiaCalendarState()
        }
    }

    private fun sanitizeGrowthLedgerJson(
        rawVal: String,
        validCharIds: Set<String>,
        charIdsByName: Map<String, String>,
        notes: MutableList<String>
    ): JSONObject {
        val out = JSONObject()
        try {
            val root = JSONObject(rawVal)
            root.keys().forEach { rawCid ->
                val targetCid = when {
                    rawCid in validCharIds -> rawCid
                    charIdsByName.containsKey(rawCid) -> charIdsByName.getValue(rawCid)
                    else -> null
                } ?: return@forEach
                val entry = CharacterGrowthEngine.GrowthLedgerEntry.fromJson(root.optJSONObject(rawCid)) ?: return@forEach
                val clampedPending = entry.pendingRolls.map { (a, b) ->
                    a.coerceIn(1, 6) to b.coerceIn(1, 6)
                }
                out.put(
                    targetCid,
                    entry.copy(
                        baselinePreGrowTotal = entry.baselinePreGrowTotal.coerceAtLeast(0),
                        bonusTickets = entry.bonusTickets.coerceAtLeast(0),
                        pendingRolls = clampedPending
                    ).toJson()
                )
            }
        } catch (_: Exception) {
            notes.add("成長ダイス台帳を現行形式へ再構築しました")
        }
        return out
    }

    private fun sanitizePendingCraftOrdersJson(
        db: Sw25Database,
        rawVal: String,
        validCharIds: Set<String>,
        charIdsByName: Map<String, String>,
        notes: MutableList<String>
    ): String {
        return try {
            val arr = JSONArray(rawVal)
            val clean = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)?.let { PendingCraftOrder.fromJson(it) } ?: continue
                val fixedCharId = when {
                    o.characterId in validCharIds -> o.characterId
                    charIdsByName.containsKey(o.characterName) -> {
                        notes.add("工房預かり品「${o.completedItemName}」の所有者IDを名前照合で再接続しました")
                        charIdsByName.getValue(o.characterName)
                    }
                    else -> continue
                }
                val fixedRegId = resolveRegionIdWithFuzzyFallback(db, o.regionId, o.regionName, notes)
                clean.put(o.copy(characterId = fixedCharId, regionId = fixedRegId).toJson())
            }
            clean.toString()
        } catch (_: Exception) {
            "[]"
        }
    }

    private fun remapRegionKeyedJsonObject(
        db: Sw25Database,
        rawVal: String,
        notes: MutableList<String>
    ): String {
        return try {
            val src = JSONObject(rawVal)
            val dst = JSONObject()
            src.keys().forEach { regKey ->
                val canonical = resolveRegionIdWithFuzzyFallback(db, regKey, "", notes)
                dst.put(canonical, src.get(regKey))
            }
            dst.toString()
        } catch (_: Exception) {
            "{}"
        }
    }

    private fun sanitizeScenarioSaveJson(
        rawVal: String,
        validCharIds: Set<String>,
        notes: MutableList<String>
    ): String {
        return try {
            val obj = JSONObject(rawVal)
            obj.optJSONObject("pcStatuses")?.let { pcObj ->
                val staleKeys = mutableListOf<String>()
                pcObj.keys().forEach { cid ->
                    if (validCharIds.isNotEmpty() && cid !in validCharIds) staleKeys.add(cid)
                }
                staleKeys.forEach { pcObj.remove(it) }
            }
            obj.toString()
        } catch (_: Exception) {
            notes.add("破損していた一部のシナリオ中断データをスキップしました")
            ""
        }
    }

    fun resolveRegionIdWithFuzzyFallback(
        db: Sw25Database,
        rawRegionId: String,
        fallbackRegionName: String = "",
        notesOut: MutableList<String>? = null
    ): String {
        val trimmed = rawRegionId.trim()
        val regions = db.loadWorldRegions()
        if (regions.isEmpty()) return "bullight_harves"
        if (trimmed.isNotEmpty() && regions.any { it.id == trimmed }) return trimmed

        if (trimmed.isNotEmpty()) {
            val viaCanonical = db.resolveCanonicalRegionId(trimmed)
            if (viaCanonical != regions.first().id || trimmed == "bullight_harves" || trimmed.contains("harves") || trimmed == "region_adventurer_city") {
                if (trimmed != viaCanonical && trimmed != "region_adventurer_city") {
                    val rName = regions.firstOrNull { it.id == viaCanonical }?.name ?: viaCanonical
                    notesOut?.add("旧地域ID ($trimmed) を「$rName」へ自動変換")
                }
                return viaCanonical
            }
        }

        if (fallbackRegionName.isNotBlank()) {
            val cleanTarget = fallbackRegionName.substringBefore("（").trim()
            val byName = regions.firstOrNull { it.name.contains(cleanTarget) || cleanTarget.contains(it.name.substringBefore("（")) }
            if (byName != null) {
                notesOut?.add("地域名照合により現在地を「${byName.name}」へ自動マッピング")
                return byName.id
            }
        }
        if (trimmed.isNotBlank()) {
            val token = trimmed.substringAfterLast("_")
            val byToken = regions.firstOrNull { it.id.endsWith("_$token") || it.id.contains(token) }
            if (byToken != null) {
                notesOut?.add("地域ID変更 ($trimmed → ${byToken.id}) を自動マッピング")
                return byToken.id
            }
        }
        return "bullight_harves"
    }

    // =========================================================================
    // 5. PRAGMA table_info 動的列照合によるスキーマ変更耐性テーブルリストア
    // =========================================================================
    private data class SqliteColMeta(
        val name: String,
        val type: String,
        val notNull: Boolean,
        val hasDefault: Boolean
    )

    private fun loadTableColumnMeta(db: SQLiteDatabase, tableName: String): Map<String, SqliteColMeta> {
        val out = LinkedHashMap<String, SqliteColMeta>()
        try {
            db.rawQuery("PRAGMA table_info($tableName)", null).use { c ->
                while (c.moveToNext()) {
                    val colName = c.getString(1)
                    val colType = c.getString(2).orEmpty().uppercase()
                    val notNull = c.getInt(3) != 0
                    val hasDef = !c.isNull(4)
                    out[colName] = SqliteColMeta(colName, colType, notNull, hasDef)
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun inspectModTableSchemaDiffs(
        db: SQLiteDatabase,
        modTablesObj: JSONObject,
        notes: MutableList<String>
    ) {
        modTablesObj.keys().forEach { tbl ->
            val meta = loadTableColumnMeta(db, tbl)
            if (meta.isEmpty()) {
                notes.add("廃止または未知の拡張テーブル ($tbl) を安全にスキップします")
                return@forEach
            }
            val arr = modTablesObj.optJSONArray(tbl) ?: return@forEach
            val firstRow = arr.optJSONObject(0) ?: return@forEach
            val unknownCols = mutableListOf<String>()
            firstRow.keys().forEach { col ->
                if (!meta.containsKey(col)) unknownCols.add(col)
            }
            if (unknownCols.isNotEmpty()) {
                notes.add("テーブル $tbl の旧列 (${unknownCols.joinToString(",")}) を現行スキーマへ自動調整します")
            }
        }
    }

    private fun restoreDynamicTableRows(
        db: SQLiteDatabase,
        tableName: String,
        rowsArr: JSONArray,
        notes: MutableList<String>
    ): Int {
        val colMeta = loadTableColumnMeta(db, tableName)
        if (colMeta.isEmpty()) return 0
        var inserted = 0
        for (i in 0 until rowsArr.length()) {
            val rowObj = rowsArr.optJSONObject(i) ?: continue
            val cv = ContentValues()
            colMeta.forEach { (colName, meta) ->
                if (rowObj.has(colName) && !rowObj.isNull(colName)) {
                    val v = rowObj.get(colName)
                    when {
                        meta.type.contains("INT") -> {
                            val num = when (v) {
                                is Number -> v.toLong()
                                is Boolean -> if (v) 1L else 0L
                                else -> v.toString().trim().toLongOrNull() ?: 0L
                            }
                            cv.put(colName, num)
                        }
                        meta.type.contains("REAL") || meta.type.contains("FLOA") || meta.type.contains("DOUB") -> {
                            val d = when (v) {
                                is Number -> v.toDouble()
                                else -> v.toString().trim().toDoubleOrNull() ?: 0.0
                            }
                            cv.put(colName, d)
                        }
                        else -> cv.put(colName, v.toString())
                    }
                } else if (meta.notNull && !meta.hasDefault && colName != "id") {
                    when {
                        meta.type.contains("INT") -> cv.put(colName, 0L)
                        meta.type.contains("REAL") -> cv.put(colName, 0.0)
                        colName.endsWith("_json") -> cv.put(colName, "{}")
                        else -> cv.put(colName, "")
                    }
                }
            }
            if (cv.size() > 0) {
                try {
                    db.insertWithOnConflict(tableName, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    inserted++
                } catch (_: Exception) {
                    notes.add("拡張テーブル ($tableName) の不整合レコード1件をスキップしました")
                }
            }
        }
        return inserted
    }
}
