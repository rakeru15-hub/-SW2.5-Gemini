package com.example.sw25floating.character

import com.example.sw25floating.data.MasterShopItem
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.Sw25EquipSort
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.random.Random

/**
 * 『アウトロープロファイルブック（OPB）』準拠の経歴ロール・ランダム命名・タイプ別装備購入・一括キャラクター生成エンジン
 */
object OutlawProfileBuilder {

    // =========================================================================
    // データモデル
    // =========================================================================
    data class NameCandidate(
        val fullName: String,
        val rollInfo: String,
        val genderUsed: String,
        val meaningNote: String = "",
        val tableTitle: String,
        val isGeminiSupplement: Boolean
    )

    data class RolledEnvironmentResult(
        val rollKey: String,
        val title: String,
        val description: String,
        val subDetail: String,
        val isGeminiSupplement: Boolean
    ) {
        fun shortSummary(): String {
            val badge = OutlawProfileCatalog.provenanceBadge(isGeminiSupplement)
            val sub = if (subDetail.isNotBlank()) "（$subDetail）" else ""
            return "[$rollKey] $title$sub $badge"
        }
    }

    data class RolledAdolescenceResult(
        val summaryTitle: String,
        val descriptions: List<String>,
        val addedSkills: Map<String, Int>,
        val addedLanguages: List<LanguageEntry>,
        val addedArts: Map<String, List<String>>
    )

    data class RolledYoungAdultResult(
        val tableTitle: String,
        val rollKey: String,
        val experienceTitle: String,
        val description: String,
        val normalFeat: String,
        val vagrantFeat: String?,
        val chosenFeat: String,
        val usedVagrantFeat: Boolean
    )

    data class RolledHappeningsResult(
        val events: List<String>,
        val extraHumanYears: Int,
        val formattedAge: String,
        val ageIsGeminiSupplement: Boolean
    )

    data class RolledReasonResult(
        val rollKey: String,
        val reason: String,
        val isVagrantTable: Boolean
    )

    data class RolledPersonalityResult(
        val creed1: String,
        val creed2: String,
        val pride: String,
        val neighborRelation: String
    )

    data class OutlawEquipSetRow(
        val index: Int,
        val typeLabel: String,
        val reqStr: Int,
        val mainSkillName: String,
        val weaponRaw: String?,
        val armorRaw: String?,
        val shieldRaw: String?,
        val pos1Raw: String?,
        val pos2Raw: String?,
        val remainingFrom1200G: Int,
        val isLv4Set: Boolean = false,
        val requirementText: String = ""
    ) {
        val estimatedSetCost: Int get() = ((if (isLv4Set) 4000 else 1200) - remainingFrom1200G).coerceAtLeast(0)

        fun itemsPreview(): String {
            val parts = listOfNotNull(weaponRaw, armorRaw, shieldRaw, pos1Raw, pos2Raw)
                .filter { it.isNotBlank() }
            return parts.joinToString(" / ")
        }
    }

    data class SkillItemPackRow(
        val skillName: String,
        val itemNamesRaw: String,
        val slotRaw: String,
        val price: Int,
        val notes: String
    )

    data class BatchBuildOptions(
        val isVagrant: Boolean = false,
        val genderChoice: String = "ランダム", // "男性" | "女性" | "その他" | "ランダム"
        val variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        val buildType: OutlawProfileCatalog.OpbBuildType,
        val isLevel4Creation: Boolean = false,
        val lv4GrowthMode: String = "growth_a", // "growth_a" (+1×5) | "growth_b" (+2×1 & +1×3) | "dice3" (成長3回振り)
        val autoNameFromTable: Boolean = true,
        val weaklingUseHumanName: Boolean = false,
        val applyOpbLifePath: Boolean = true,
        val applyPersonality: Boolean = true,
        val applySwordGrace: Boolean = true,
        val applyTypeEquipmentPurchase: Boolean = true
    )

    data class BatchBuildReport(
        val sheet: CharacterSheet,
        val headline: String,
        val detailReport: String,
        val hasAnyGeminiSupplement: Boolean
    )

    // =========================================================================
    // ダイスヘルパー
    // =========================================================================
    private fun roll1d6(): Int = Random.nextInt(1, 7)
    private fun roll2d6(): Int = roll1d6() + roll1d6()
    private fun rollD66(): Int = roll1d6() * 10 + roll1d6()

    private fun matchesRollSpec(spec: String?, value: Int): Boolean {
        if (spec.isNullOrBlank()) return false
        val cleaned = spec.trim().replace("〜", "-").replace("~", "-")
        if ("-" in cleaned) {
            val a = cleaned.substringBefore("-").trim().toIntOrNull() ?: return false
            val b = cleaned.substringAfter("-").trim().toIntOrNull() ?: return false
            // D66 範囲の場合は出目リスト内に含まれるか判定
            if (a >= 11 && b >= 11) {
                return value in a..b && (value % 10) in 1..6 && (value / 10) in 1..6
            }
            return value in a..b
        }
        return cleaned.toIntOrNull() == value
    }

    // =========================================================================
    // 1. ランダム名前決定表（公式OPB 5表 ＋ 未掲載種族Gemini補完 5表）
    // =========================================================================
    private fun resolveOfficialNameTableRaceKey(variant: ArcaneRelicRaceCatalog.PlayableRaceVariant): String? {
        return when (variant.parentRaceId) {
            "human" -> "人間"
            "elf" -> "エルフ"
            "dwarf" -> "ドワーフ"
            "tabbit" -> "タビット"
            "runefolk" -> "ルーンフォーク"
            "lycanthrope" -> "リカント"
            "lildraken" -> "リルドラケン"
            "grassrunner" -> "グラスランナー"
            "melia" -> "メリア"
            "tience" -> "ティエンス"
            "leprechaun" -> "レプラカーン"
            "alf" -> "アルヴ"
            "shadow" -> "シャドウ"
            "soleil" -> "ソレイユ"
            "weakling" -> "ウィークリング"
            "nightmare" -> when (variant.id) {
                "nightmare_elf" -> "エルフ"
                "nightmare_dwarf", "shadow_nightmare" -> "ドワーフ"
                "soleil_nightmare" -> "ソレイユ"
                "nightmare_lildraken" -> "リルドラケン"
                else -> "人間"
            }
            else -> null
        }
    }

    fun rollNameCandidates(
        db: Sw25Database,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        genderPreference: String, // "男性" | "女性" | "その他" | "ランダム"
        includeSurname: Boolean = true,
        weaklingUseHumanName: Boolean = false,
        count: Int = 5
    ): List<NameCandidate> {
        // 1) Gemini独自補完表の対象種族（スプリガン・アビスボーン・ハイマン・フロウライト・ダークドワーフ）
        val suppTable = OutlawProfileCatalog.findSupplementNameTable(variant.parentRaceId)
        if (suppTable != null) {
            val useSingle = suppTable.defaultSingleNameOnly && includeSurname
            return (1..count).map {
                val g = when (genderPreference) {
                    "男性" -> "男性"
                    "女性" -> "女性"
                    else -> if (Random.nextBoolean()) "男性" else "女性"
                }
                val r1 = suppTable.rows.random()
                val r2 = suppTable.rows.random()
                val given = if (g == "男性") r1.maleName else r1.femaleName
                val full = if (!includeSurname || suppTable.defaultSingleNameOnly) {
                    given
                } else {
                    "$given・${r2.surname}"
                }
                val extraMeaning = if (useSingle) "輝称候補: ${r2.surname}" else ""
                NameCandidate(
                    fullName = full,
                    rollInfo = if (!includeSurname || suppTable.defaultSingleNameOnly) "D66[${r1.d66}]" else "名[${r1.d66}]・姓[${r2.d66}]",
                    genderUsed = g,
                    meaningNote = extraMeaning,
                    tableTitle = suppTable.title,
                    isGeminiSupplement = true
                )
            }
        }

        // 2) 公式OPB ランダム名前決定表
        val targetRaceJa = if (variant.parentRaceId == "weakling" && weaklingUseHumanName) {
            "人間"
        } else {
            resolveOfficialNameTableRaceKey(variant) ?: "人間"
        }

        val rows = db.loadCreationRows("random_names")
        // ウィークリング罵倒語表
        if (targetRaceJa == "ウィークリング") {
            val weakRow = rows.firstOrNull { it.tableName.contains("ウィークリング") }
            if (weakRow != null) {
                val obj = JSONObject(weakRow.entryJson)
                val tbl = obj.optJSONObject("table")
                val arr13 = tbl?.optJSONArray("row_1_to_3") ?: JSONArray()
                val arr46 = tbl?.optJSONArray("row_4_to_6") ?: JSONArray()
                return (1..count).map {
                    val g = when (genderPreference) {
                        "男性" -> "男性"
                        "女性" -> "女性"
                        else -> if (Random.nextBoolean()) "男性" else "女性"
                    }
                    val first1d = roll1d6()
                    val d66 = rollD66()
                    val srcArr = if (first1d <= 3) arr13 else arr46
                    var pickedName = "ヌル"
                    var pickedMeaning = "名無し"
                    for (i in 0 until srcArr.length()) {
                        val item = srcArr.optJSONObject(i) ?: continue
                        if (matchesRollSpec(item.optString("d66_roll"), d66)) {
                            pickedName = item.optString("name", pickedName)
                            pickedMeaning = item.optString("meaning", pickedMeaning)
                            break
                        }
                    }
                    NameCandidate(
                        fullName = pickedName,
                        rollInfo = "1d[$first1d]→D66[$d66]",
                        genderUsed = g,
                        meaningNote = "蛮族語の意味：「$pickedMeaning」",
                        tableTitle = "ウィークリングに見られる名前(罵倒語) ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}",
                        isGeminiSupplement = false
                    )
                }
            }
        }

        // 一般姓名表（人間等 / エルフ・メリア / ドワーフ等 / ソレイユ）
        val matchedRow = rows.firstOrNull { r ->
            try {
                val arr = JSONObject(r.entryJson).optJSONArray("applicable_races")
                arr != null && (0 until arr.length()).any { arr.optString(it) == targetRaceJa }
            } catch (_: Exception) {
                false
            }
        } ?: rows.lastOrNull()

        val tableObj = matchedRow?.let { JSONObject(it.entryJson) }
        val tableTitleBase = tableObj?.optString("name", "ランダム名前表") ?: "ランダム名前表"
        val entriesArr = tableObj?.optJSONArray("table") ?: JSONArray()
        val parsed = (0 until entriesArr.length()).mapNotNull { idx ->
            val o = entriesArr.optJSONObject(idx) ?: return@mapNotNull null
            OutlawProfileCatalog.D66NameRow(
                d66 = o.optString("dice_roll", ""),
                maleName = o.optString("male_name", ""),
                femaleName = o.optString("female_name", ""),
                surname = o.optString("surname", "")
            )
        }

        if (parsed.isEmpty()) {
            return listOf(
                NameCandidate("アルフレッド・アスター", "D66[11/11]", "男性", "", "$tableTitleBase ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}", false)
            )
        }

        // タビット・ルーンフォーク・グラスランナー・メリア等は姓を持たない個人名文化も多いため両方対応
        return (1..count).map {
            val g = when (genderPreference) {
                "男性" -> "男性"
                "女性" -> "女性"
                else -> if (Random.nextBoolean()) "男性" else "女性"
            }
            val r1 = parsed.random()
            val r2 = parsed.random()
            val given = if (g == "男性") r1.maleName else r1.femaleName
            val full = if (includeSurname && r2.surname.isNotBlank()) "$given・${r2.surname}" else given
            val note = if (variant.parentRaceId == "nightmare") "出自種族（$targetRaceJa）の命名表を参照" else ""
            NameCandidate(
                fullName = full,
                rollInfo = if (includeSurname) "名[${r1.d66}]・姓[${r2.d66}]" else "D66[${r1.d66}]",
                genderUsed = g,
                meaningNote = note,
                tableTitle = "$tableTitleBase ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}",
                isGeminiSupplement = false
            )
        }
    }

    // =========================================================================
    // 2. 生まれた環境表（公式OPB 16種族 ＋ 未掲載5種族Gemini補完 ＋ 派生サブ表）
    // =========================================================================
    fun loadBirthEnvironmentItems(
        db: Sw25Database,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant
    ): List<OutlawProfileCatalog.BirthEnvironmentItem> {
        val geminiList = OutlawProfileCatalog.GEMINI_BIRTH_ENVIRONMENTS[variant.parentRaceId]
        if (geminiList != null) return geminiList

        val raceKeyJa = when (variant.parentRaceId) {
            "human" -> "人間"
            "elf" -> "エルフ"
            "dwarf" -> "ドワーフ"
            "tabbit" -> "タビット"
            "runefolk" -> "ルーンフォーク"
            "nightmare" -> "ナイトメア"
            "lycanthrope" -> "リカント"
            "lildraken" -> "リルドラケン"
            "grassrunner" -> "グラスランナー"
            "melia" -> "メリア"
            "tience" -> "ティエンス"
            "leprechaun" -> "レプラカーン"
            "alf" -> "アルヴ"
            "weakling" -> "ウィークリング"
            "shadow" -> "シャドウ"
            "soleil" -> "ソレイユ"
            else -> "人間"
        }
        val rows = db.loadCreationRows("birth_environment", raceKeyJa)
        val allParsed = rows.mapNotNull { r ->
            try {
                val obj = JSONObject(r.entryJson)
                OutlawProfileCatalog.BirthEnvironmentItem(
                    rollKey = obj.optString("dice_roll", r.rollKey),
                    environment = obj.optString("environment", ""),
                    description = obj.optString("description", ""),
                    isGeminiSupplement = false
                )
            } catch (_: Exception) {
                null
            }
        }
        // ウィークリングは出自（ガルーダ／タンノズ／バジリスク／ミノタウロス）で絞り込み可能
        if (variant.parentRaceId == "weakling") {
            val subFilter = when (variant.id) {
                "weakling_garuda" -> "ガルーダ"
                "weakling_tannoz" -> "タンノズ"
                "weakling_basilisk" -> "バジリスク"
                "weakling_minotaur" -> "ミノタウロス"
                else -> ""
            }
            if (subFilter.isNotEmpty()) {
                val filtered = allParsed.filter { it.description.contains(subFilter) }
                if (filtered.isNotEmpty()) return filtered
            }
        }
        return allParsed
    }

    fun resolveEnvironmentWithSubTables(
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        chosen: OutlawProfileCatalog.BirthEnvironmentItem
    ): RolledEnvironmentResult {
        val extras = mutableListOf<String>()
        val combinedText = "${chosen.environment} ${chosen.description}"
        if (combinedText.contains("貴族") || combinedText.contains("名家") || combinedText.contains("領主") || combinedText.contains("直系")) {
            val (_, r) = OutlawProfileCatalog.NOBLE_ADVENTURE_REASONS.random()
            extras.add("貴族出奔理由:$r")
        }
        if (combinedText.contains("奴隷") || combinedText.contains("闘技場") || combinedText.contains("実験") || combinedText.contains("見世物")) {
            val (_, r) = OutlawProfileCatalog.FREEDOM_REASONS.random()
            extras.add("自由獲得:$r")
        }
        if (variant.parentRaceId == "nightmare" && combinedText.contains("1~2:人")) {
            val d = roll1d6()
            val pName = when (d) {
                1, 2 -> "人間"
                3, 4 -> "エルフ"
                else -> "ドワーフ"
            }
            extras.add("両親出自1d[$d]:$pName")
        }
        if (variant.parentRaceId == "lycanthrope") {
            val head = when (variant.id) {
                "large_herbivore_lycanthrope" -> "馬・鹿・牛・羊系（大型草食獣の気高い頭部）"
                "small_herbivore_lycanthrope" -> "兎・鼠・リス系（小型草食獣の敏感な耳と頭部）"
                else -> OutlawProfileCatalog.LYCANTHROPE_HEAD_SHAPES.random().second
            }
            extras.add("頭部:$head")
        }
        if (variant.parentRaceId == "lildraken") {
            val (_, color) = OutlawProfileCatalog.LILDRAKEN_SCALE_COLORS.random()
            extras.add("鱗色:$color")
        }
        return RolledEnvironmentResult(
            rollKey = chosen.rollKey,
            title = chosen.environment,
            description = chosen.description,
            subDetail = extras.joinToString(" ／ "),
            isGeminiSupplement = chosen.isGeminiSupplement
        )
    }

    fun rollBirthEnvironment(
        db: Sw25Database,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant
    ): RolledEnvironmentResult {
        val items = loadBirthEnvironmentItems(db, variant)
        val picked = items.random()
        return resolveEnvironmentWithSubTables(variant, picked)
    }

    // =========================================================================
    // 3. 少年期の経験表 ＆ 青年期の経験表（公式OPB DB連動）
    // =========================================================================
    private fun parseAdditionalSkillSpec(spec: String?): Pair<String, Int>? {
        if (spec.isNullOrBlank()) return null
        val cleaned = spec.trim().removePrefix("A").removePrefix("B").trim()
        val lvDigits = cleaned.takeLastWhile { it.isDigit() }
        val lv = lvDigits.toIntOrNull() ?: 1
        val skName = cleaned.removeSuffix(lvDigits).trim()
        val def = CharacterSheet.SKILL_DEFS.firstOrNull { it.name == skName } ?: return null
        return def.key to lv
    }

    fun rollAdolescentExperience(
        db: Sw25Database,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant,
        buildType: OutlawProfileCatalog.OpbBuildType,
        currentSkills: Map<String, Int>,
        existingLanguages: List<LanguageEntry>,
        existingArts: Map<String, List<String>>,
        availableExp: Int
    ): RolledAdolescenceResult {
        val rows = db.loadCreationRows("adolescent_experience")
        val tablesJsonStr = rows.firstOrNull { it.tableName == "experience_tables" }?.entryJson ?: "[]"
        val subTablesStr = rows.firstOrNull { it.tableName == "sub_tables" }?.entryJson ?: "{}"
        val tablesArr = JSONArray(tablesJsonStr)
        val subObj = JSONObject(subTablesStr)

        val wantSupportTable = buildType.category == OutlawProfileCatalog.OpbCategory.SUPPORT
        var targetTableArr = JSONArray()
        for (i in 0 until tablesArr.length()) {
            val tObj = tablesArr.optJSONObject(i) ?: continue
            val tName = tObj.optString("type", "")
            if (wantSupportTable && tName.contains("遠隔支援")) {
                targetTableArr = tObj.optJSONArray("table") ?: JSONArray()
                break
            } else if (!wantSupportTable && !tName.contains("遠隔支援")) {
                targetTableArr = tObj.optJSONArray("table") ?: JSONArray()
                break
            }
        }

        val learnedSkills = mutableMapOf<String, Int>()
        val learnedLangs = mutableListOf<LanguageEntry>()
        val learnedArts = mutableMapOf<String, MutableList<String>>()
        val titles = mutableListOf<String>()
        val descs = mutableListOf<String>()

        val noMp = variant.parentRaceId == "grassrunner"
        val isRunefolk = variant.parentRaceId == "runefolk"
        val isBrawler = (currentSkills["lvGra"] ?: 0) > 0

        fun isEntryForbidden(expTitle: String, skKey: String?): Boolean {
            if (noMp && expTitle.contains("グ不可")) return true
            if (isRunefolk && expTitle.contains("ル・グ不可")) return true
            if (isBrawler && expTitle.contains("拳闘士不可")) return true
            if (skKey != null) {
                if (skKey in variant.unselectableSkillKeys) return true
                if (noMp && skKey in CharacterSheet.MAGIC_SKILL_KEYS) return true
                if ((currentSkills[skKey] ?: 0) > 0 || (learnedSkills[skKey] ?: 0) > 0) return true
            }
            return false
        }

        fun applySubTableForSkill(skKey: String) {
            when (skKey) {
                "lvSag" -> {
                    val knownNames = (variant.initialLanguages + existingLanguages + learnedLangs).map {
                        it.name to (it.speak to it.read)
                    }
                    val candidates = listOf(
                        LanguageEntry("汎用蛮族語", speak = true, read = false),
                        LanguageEntry("汎用蛮族語", speak = false, read = true),
                        LanguageEntry("魔動機文明語", speak = false, read = true),
                        LanguageEntry("魔法文明語", speak = false, read = true),
                        LanguageEntry("妖魔語", speak = true, read = false),
                        LanguageEntry("ドラゴン語", speak = true, read = false)
                    )
                    val nextLang = candidates.firstOrNull { cand ->
                        !knownNames.any { (n, sr) ->
                            n == cand.name && ((cand.speak && sr.first) || (cand.read && sr.second))
                        }
                    }
                    if (nextLang != null) learnedLangs.add(nextLang)
                }
                "lvEnh" -> {
                    val rengiArr = subObj.optJSONObject("rengi_acquisition")?.optJSONArray("table")
                    val pool = mutableListOf("キャッツアイ", "マッスルベアー", "ビートルスキン", "ガゼルフット")
                    if (rengiArr != null && rengiArr.length() > 0) {
                        pool.clear()
                        for (i in 0 until rengiArr.length()) {
                            val raw = rengiArr.optJSONObject(i)?.optString("skill_to_learn", "")
                                ?.removePrefix("【")?.removeSuffix("】")?.trim().orEmpty()
                            if (raw.isNotEmpty()) pool.add(raw)
                        }
                    }
                    val cur = (existingArts["練技"].orEmpty() + learnedArts["練技"].orEmpty()).toSet()
                    val pick = pool.filter { it !in cur }.randomOrNull() ?: "キャッツアイ"
                    learnedArts.getOrPut("練技") { mutableListOf() }.add(pick)
                }
                "lvRid" -> {
                    val pool = listOf("騎獣強化", "高所攻撃", "攻撃阻害", "探索指令")
                    val cur = (existingArts["騎芸"].orEmpty() + learnedArts["騎芸"].orEmpty()).toSet()
                    val pick = pool.filter { it !in cur }.randomOrNull() ?: "騎獣強化"
                    learnedArts.getOrPut("騎芸") { mutableListOf() }.add(pick)
                }
                "lvAlc" -> {
                    val pool = listOf("ヴォーパルウェポン", "バークメイル", "クリティカルレイ", "ヒールスプレー")
                    val cur = (existingArts["賦術"].orEmpty() + learnedArts["賦術"].orEmpty()).toSet()
                    val pick = pool.filter { it !in cur }.randomOrNull() ?: "ヴォーパルウェポン"
                    learnedArts.getOrPut("賦術") { mutableListOf() }.add(pick)
                }
            }
        }

        // 残EXP=0 のタイプはフルコースを1回振って背景エピソードのみ獲得（OPB p.90 ルール）
        if (availableExp < 500) {
            val candidates = (0 until targetTableArr.length()).mapNotNull { targetTableArr.optJSONObject(it) }
            val picked = candidates.filter { o ->
                val sk = parseAdditionalSkillSpec(o.optString("additional_skill"))?.first
                !isEntryForbidden(o.optString("experience"), null) && (sk == null || sk !in variant.unselectableSkillKeys)
            }.randomOrNull() ?: candidates.firstOrNull()
            val t = picked?.optString("experience", "修練の日々")?.substringBefore("(")?.trim() ?: "修練の日々"
            val d = picked?.optString("description", "") ?: ""
            return RolledAdolescenceResult(
                summaryTitle = "$t（残EXP0のため経験のみ）",
                descriptions = listOfNotNull(d.takeIf { it.isNotBlank() }),
                addedSkills = emptyMap(),
                addedLanguages = emptyList(),
                addedArts = emptyMap()
            )
        }

        var remExp = availableExp
        var safety = 0
        while (remExp >= 500 && safety < 4) {
            safety++
            val rollKeyField = when {
                remExp >= 1500 -> "full_course_roll"
                remExp >= 1000 -> "advanced_course_roll"
                else -> "basic_course_roll"
            }
            var chosenObj: JSONObject? = null
            repeat(25) {
                if (chosenObj != null) return@repeat
                val d66 = rollD66()
                for (i in 0 until targetTableArr.length()) {
                    val item = targetTableArr.optJSONObject(i) ?: continue
                    val spec = item.optString(rollKeyField, "")
                    if (spec.isNotBlank() && spec != "null" && matchesRollSpec(spec, d66)) {
                        val parsedSk = parseAdditionalSkillSpec(item.optString("additional_skill"))
                        val reqExp = item.optInt("required_exp", 500)
                        if (reqExp <= remExp && !isEntryForbidden(item.optString("experience"), parsedSk?.first)) {
                            chosenObj = item
                        }
                        break
                    }
                }
            }
            // フォールバック：条件を満たすエントリからランダム選出
            if (chosenObj == null) {
                val validPool = (0 until targetTableArr.length()).mapNotNull { targetTableArr.optJSONObject(it) }
                    .filter { item ->
                        val parsedSk = parseAdditionalSkillSpec(item.optString("additional_skill"))
                        val reqExp = item.optInt("required_exp", 500)
                        parsedSk != null && reqExp <= remExp && !isEntryForbidden(item.optString("experience"), parsedSk.first)
                    }
                chosenObj = validPool.randomOrNull()
            }
            if (chosenObj == null) break

            val expName = chosenObj!!.optString("experience", "").substringBefore("(").trim()
            val reqExp = chosenObj!!.optInt("required_exp", 500)
            val parsedSk = parseAdditionalSkillSpec(chosenObj!!.optString("additional_skill"))
            if (parsedSk != null && reqExp <= remExp) {
                learnedSkills[parsedSk.first] = parsedSk.second
                remExp -= reqExp
                applySubTableForSkill(parsedSk.first)
                val skJa = CharacterSheet.SKILL_DEF_MAP[parsedSk.first]?.name ?: parsedSk.first
                titles.add("$expName［${skJa}Lv${parsedSk.second}］")
                descs.add(chosenObj!!.optString("description", ""))
            } else {
                break
            }
        }

        return RolledAdolescenceResult(
            summaryTitle = titles.joinToString(" ＋ ").ifBlank { "基礎鍛練" },
            descriptions = descs.filter { it.isNotBlank() },
            addedSkills = learnedSkills,
            addedLanguages = learnedLangs,
            addedArts = learnedArts
        )
    }

    fun resolvePlaceholderMasteryFeat(
        rawFeat: String,
        skills: Map<String, Int>,
        strVal: Int
    ): String {
        if (!rawFeat.contains("**")) return rawFeat
        return if (rawFeat.contains("武器習熟")) {
            val cat = when {
                (skills["lvGra"] ?: 0) > 0 -> "格闘"
                (skills["lvSho"] ?: 0) > 0 && (skills["lvMag"] ?: 0) > 0 -> "ガン"
                (skills["lvSho"] ?: 0) > 0 -> if (strVal >= 7) "ボウ" else "クロスボウ"
                (skills["lvDru"] ?: 0) > 0 && (skills["lvFig"] ?: 0) > 0 -> "スタッフ"
                else -> "ソード"
            }
            "《武器習熟A/$cat》"
        } else if (rawFeat.contains("防具習熟")) {
            val magicLv = CharacterSheet.MAGIC_SKILL_KEYS.maxOfOrNull { skills[it] ?: 0 } ?: 0
            val cat = when {
                (skills["lvFig"] ?: 0) > 0 && strVal >= 17 && magicLv == 0 -> "金属鎧"
                (skills["lvFen"] ?: 0) > 0 || (skills["lvGra"] ?: 0) > 0 || magicLv > 0 -> "非金属鎧"
                else -> "盾"
            }
            "《防具習熟A/$cat》"
        } else {
            rawFeat
        }
    }

    fun loadYoungAdultTableCandidates(
        db: Sw25Database,
        buildType: OutlawProfileCatalog.OpbBuildType,
        tendency: String
    ): Pair<String, List<JSONObject>> {
        val rows = db.loadCreationRows("young_adult_experience")
        val jsonStr = rows.firstOrNull { it.tableName == "experience_tables" }?.entryJson ?: "[]"
        val arr = JSONArray(jsonStr)

        val matchedTables = mutableListOf<Pair<String, List<JSONObject>>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val tName = obj.optString("type_name", "")
            val tArr = obj.optJSONArray("table") ?: JSONArray()
            val list = (0 until tArr.length()).mapNotNull { tArr.optJSONObject(it) }
            matchedTables.add(tName to list)
        }
        if (matchedTables.isEmpty()) return "青年期の経験" to emptyList()

        val targetIdx = when (buildType.id) {
            "ranger_warrior", "alchemist_warrior", "cavalry_fig", "cavalry_fen" -> when {
                tendency.contains("打点") && buildType.id != "cavalry_fen" -> 0
                tendency.contains("耐久") -> 2
                else -> 1
            }
            "assault_fig", "assault_gra", "recon_fen", "battle_dancer" ->
                if (tendency.contains("戦闘")) 3 else 4
            "sniper_sho", "alchemist_sup", "magitech_gunner" -> 5
            "mage" -> 6
            "fairy_priest", "druid_caster", "demon_caller" -> 7
            "beast_tamer" -> 5
            "magic_brawler", "nature_fencer", "demon_fencer" -> 8
            "nature_warrior", "demon_warrior" ->
                if (tendency.contains("耐久")) 9 else 8
            else -> 1
        }.coerceIn(0, matchedTables.lastIndex)

        return matchedTables[targetIdx]
    }

    fun rollYoungAdultExperience(
        db: Sw25Database,
        buildType: OutlawProfileCatalog.OpbBuildType,
        tendency: String,
        isVagrant: Boolean,
        skills: Map<String, Int>,
        strVal: Int
    ): RolledYoungAdultResult {
        // バトルダンサー・魔動機師など専用最適特技がある場合のフォールバック考慮
        val (tableTitle, entries) = loadYoungAdultTableCandidates(db, buildType, tendency)
        val roll = roll1d6()
        val picked = entries.firstOrNull { matchesRollSpec(it.optString("dice_roll"), roll) }
            ?: entries.randomOrNull()

        val rawNormal = picked?.optString("combat_feat", "《全力攻撃Ⅰ》") ?: "《全力攻撃Ⅰ》"
        val rawVagrant = picked?.optString("vagrant_feat", "")
            ?.takeIf { it.isNotBlank() && it != "null" }

        val resolvedNormal = if ((skills["lvGra"] ?: 0) > 0 && rawNormal.contains("全力攻撃") && tendency.contains("戦闘")) {
            "《鎧貫きⅠ》"
        } else {
            resolvePlaceholderMasteryFeat(rawNormal, skills, strVal)
        }
        val resolvedVagrant = rawVagrant?.let { vf ->
            // シールドバッシュはグラップラー・2H専業では盾を持てないため通常特技または別ヴァグランツ特技へ安全補正
            if (vf.contains("シールドバッシュ") && (skills["lvGra"] ?: 0) > 0) {
                "《シャドウステップⅠ》"
            } else {
                resolvePlaceholderMasteryFeat(vf, skills, strVal)
            }
        }

        val useVag = isVagrant && resolvedVagrant != null
        val finalFeat = if (useVag) resolvedVagrant!! else resolvedNormal

        return RolledYoungAdultResult(
            tableTitle = tableTitle,
            rollKey = picked?.optString("dice_roll", roll.toString()) ?: roll.toString(),
            experienceTitle = picked?.optString("experience", "実戦での開眼") ?: "実戦での開眼",
            description = picked?.optString("description", "") ?: "",
            normalFeat = resolvedNormal,
            vagrantFeat = resolvedVagrant,
            chosenFeat = finalFeat,
            usedVagrantFeat = useVag
        )
    }

    // =========================================================================
    // 4. ハプニング表（1〜3回＋年齢算出）＆ 冒険者／ヴァグランツ理由表
    // =========================================================================
    fun rollHappeningsAndAge(
        db: Sw25Database,
        variant: ArcaneRelicRaceCatalog.PlayableRaceVariant
    ): RolledHappeningsResult {
        val allRows = db.loadCreationRows("happening")
        fun pickSubEvent(subTableName: String): String {
            val subRows = allRows.filter { it.tableName == subTableName }
            val picked = subRows.randomOrNull() ?: return subTableName
            val obj = JSONObject(picked.entryJson)
            val txt = obj.optString("event", obj.optString("background", subTableName))
            val roll = obj.optString("dice_roll", picked.rollKey)
            return "$subTableName[$roll]: $txt"
        }

        fun resolveStep(stepTableName: String): List<String> {
            val stepRows = allRows.filter { it.tableName == stepTableName }
            val d = roll1d6()
            val matched = stepRows.firstOrNull { matchesRollSpec(it.rollKey, d) } ?: stepRows.randomOrNull()
            val resText = matched?.let { JSONObject(it.entryJson).optString("result", "特になし") } ?: "特になし"
            return when {
                resText.contains("事故や悲劇") -> listOf(pickSubEvent("事故や悲劇"))
                resText.contains("恋愛") -> listOf(pickSubEvent("恋愛"))
                resText.contains("幸運/幸福") -> listOf(pickSubEvent("幸運/幸福"))
                resText.contains("秘密の背景") -> listOf(pickSubEvent("秘密の背景"))
                resText.contains("少年期の経験") -> {
                    // OPB p.99：3回目のハプニング出目3「『少年期の経験』表へ」→ フルコースで背景エピソードのみ獲得（技能追加なし）
                    val adRows = db.loadCreationRows("adolescent_experience")
                    val tJson = adRows.firstOrNull { it.tableName == "experience_tables" }?.entryJson ?: "[]"
                    val tArr = JSONArray(tJson).optJSONObject(0)?.optJSONArray("table") ?: JSONArray()
                    val pickedObj = if (tArr.length() > 0) tArr.optJSONObject(Random.nextInt(tArr.length())) else null
                    val epName = pickedObj?.optString("experience", "さらなる修練")?.substringBefore("(")?.trim() ?: "さらなる修練"
                    val epDesc = pickedObj?.optString("description", "")?.substringBefore("→")?.trim().orEmpty()
                    listOf("少年期の追体験[$epName]: $epDesc（経験のみ・技能習得なし）")
                }
                resText.contains("2回") || resText.contains("もう1回") -> {
                    val pool = listOf("事故や悲劇", "恋愛", "幸運/幸福", "秘密の背景")
                    val a = pool.random()
                    val b = pool.filter { it != a }.random()
                    listOf(pickSubEvent(a), pickSubEvent(b))
                }
                else -> emptyList()
            }
        }

        val events = mutableListOf<String>()
        var extraHumanYears = 0

        val h1 = resolveStep("1回目のハプニング")
        if (h1.isNotEmpty()) {
            h1.forEach { events.add("①$it") }
            extraHumanYears += Random.nextInt(0, 3)
        }
        val h2 = resolveStep("2回目のハプニング")
        if (h2.isNotEmpty()) {
            h2.forEach { events.add("②$it") }
            extraHumanYears += Random.nextInt(1, 5)
        } else {
            extraHumanYears += Random.nextInt(0, 3)
        }
        val h3 = resolveStep("3回目のハプニング")
        if (h3.isNotEmpty()) {
            h3.forEach { events.add("③$it") }
            extraHumanYears += Random.nextInt(1, 6)
        }

        val agingProf = OutlawProfileCatalog.agingProfileFor(variant)
        val formattedAge = OutlawProfileCatalog.calculateFormattedAge(variant, extraHumanYears)
        return RolledHappeningsResult(
            events = events.ifEmpty { listOf("平穏に修練を積んだ（大きなハプニングなし）") },
            extraHumanYears = extraHumanYears,
            formattedAge = formattedAge,
            ageIsGeminiSupplement = agingProf.isGeminiSupplement
        )
    }

    fun loadReasonEntries(db: Sw25Database, isVagrant: Boolean): List<Pair<String, String>> {
        val tName = if (isVagrant) "ヴァグランツになった理由" else "冒険に出た理由"
        val rows = db.loadCreationRows("happening", tName)
            .ifEmpty { db.loadCreationRows("reason_for_adventuring") }
        return rows.mapNotNull { r ->
            try {
                val obj = JSONObject(r.entryJson)
                obj.optString("dice_roll", r.rollKey) to obj.optString("reason", "")
            } catch (_: Exception) {
                null
            }
        }.filter { it.second.isNotBlank() }
    }

    fun rollReasonForJourney(db: Sw25Database, isVagrant: Boolean): RolledReasonResult {
        val list = loadReasonEntries(db, isVagrant)
        val picked = list.randomOrNull() ?: ("11" to if (isVagrant) "自由に生きるため" else "蛮族を倒すため")
        return RolledReasonResult(
            rollKey = picked.first,
            reason = picked.second,
            isVagrantTable = isVagrant
        )
    }

    // =========================================================================
    // 5. 選択ルール：パーソナリティ（信条×2［肯定／否定］・矜持/執着・左隣との関係性）
    // =========================================================================
    data class CreedRow(
        val rollKey: String,
        val creed: String,
        val alternatives: List<String>
    )

    fun loadCreedRows(db: Sw25Database): List<CreedRow> =
        db.loadCreationRows("personality", "「信条」決定表").mapNotNull { r ->
            try {
                val o = JSONObject(r.entryJson)
                val alts = mutableListOf<String>()
                o.optJSONArray("alternatives")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i).trim()
                        if (s.isNotBlank()) alts.add(s)
                    }
                }
                CreedRow(o.optString("dice_roll", r.rollKey), o.optString("creed", ""), alts)
            } catch (_: Exception) {
                null
            }
        }

    fun loadPrideRows(db: Sw25Database): List<Pair<String, String>> =
        db.loadCreationRows("personality", "「矜持/執着」決定表").mapNotNull { r ->
            try {
                val o = JSONObject(r.entryJson)
                o.optString("dice_roll", r.rollKey) to o.optString("value", "")
            } catch (_: Exception) {
                null
            }
        }

    fun loadNeighborRelationRows(db: Sw25Database): List<Pair<String, String>> =
        db.loadCreationRows("personality", "左隣のキャラクターとの関係性").mapNotNull { r ->
            try {
                val o = JSONObject(r.entryJson)
                o.optString("dice_roll", r.rollKey) to o.optString("relationship", "")
            } catch (_: Exception) {
                null
            }
        }

    fun rollPersonality(db: Sw25Database): RolledPersonalityResult {
        val creeds = loadCreedRows(db)
        val prides = loadPrideRows(db)
        val relations = loadNeighborRelationRows(db)

        val cRow1 = creeds.randomOrNull()
        val cRow2 = creeds.randomOrNull()
        val word1 = cRow1?.creed?.ifBlank { "自由" } ?: "自由"
        val word2 = if (cRow2 == null) {
            "権力"
        } else if (cRow2.creed == word1 && cRow2.alternatives.isNotEmpty()) {
            // OPB p.102 ルール：同じ目が出た場合は括弧内の代替語から選択
            cRow2.alternatives.random()
        } else if (cRow2.creed == word1) {
            creeds.firstOrNull { it.creed != word1 }?.creed ?: "秩序"
        } else {
            cRow2.creed
        }

        val stance1 = if (Random.nextBoolean()) "肯定" else "否定"
        val stance2 = if (Random.nextBoolean()) "肯定" else "否定"
        val pride = prides.randomOrNull()?.second?.ifBlank { "敵に背を向けない" } ?: "敵に背を向けない"
        val rel = relations.randomOrNull()?.second?.ifBlank { "友人/腐れ縁" } ?: "友人/腐れ縁"

        return RolledPersonalityResult(
            creed1 = "$word1［$stance1］",
            creed2 = "$word2［$stance2］",
            pride = pride,
            neighborRelation = rel
        )
    }

    // =========================================================================
    // 6. OPB「タイプ別装備品表」＋「特定技能用アイテムパック」検索・一括購入エンジン
    // =========================================================================
    fun loadOutlawEquipmentSets(db: Sw25Database, includeLv4Sets: Boolean = true): List<OutlawEquipSetRow> {
        fun parseRows(group: String, isLv4: Boolean, offset: Int): List<OutlawEquipSetRow> =
            db.loadCreationRows(group).mapIndexedNotNull { idx, r ->
                try {
                    val o = JSONObject(r.entryJson)
                    fun cleanOpt(k: String): String? =
                        o.optString(k, "").takeIf { it.isNotBlank() && it != "null" }
                    OutlawEquipSetRow(
                        index = offset + idx,
                        typeLabel = o.optString("type", "装備セット${idx + 1}"),
                        reqStr = o.optInt("required_strength", 1),
                        mainSkillName = o.optString("main_skill", ""),
                        weaponRaw = cleanOpt("weapon"),
                        armorRaw = cleanOpt("armor"),
                        shieldRaw = cleanOpt("shield"),
                        pos1Raw = cleanOpt("possession_1"),
                        pos2Raw = cleanOpt("possession_2"),
                        remainingFrom1200G = o.optInt("money_g", if (isLv4) 2800 else 500),
                        isLv4Set = isLv4,
                        requirementText = o.optString("requirement", "")
                    )
                } catch (_: Exception) {
                    null
                }
            }
        val lv2 = parseRows("equipment_set_outlaw", false, 0)
        return if (includeLv4Sets) lv2 + parseRows("equipment_set_outlaw_lv4", true, lv2.size) else lv2
    }

    fun loadSkillItemPacks(db: Sw25Database): List<SkillItemPackRow> {
        return db.loadCreationRows("skill_item_pack").mapNotNull { r ->
            try {
                val o = JSONObject(r.entryJson)
                val itemRaw = o.optString("item_name", "").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                SkillItemPackRow(
                    skillName = o.optString("skill_name", r.tableName),
                    itemNamesRaw = itemRaw,
                    slotRaw = o.optString("slot", ""),
                    price = o.optInt("price", 0),
                    notes = o.optString("notes", "").let { if (it == "null") "" else it }
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun extractAngleBracketNames(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val regex = Regex("""〈([^〉]+)〉""")
        return regex.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
    }

    private fun normalizeMasterItemName(
        rawToken: String,
        learnedArts: Map<String, List<String>>,
        demonLv: Int
    ): Pair<String, Int> {
        val cleaned = rawToken.trim()
        return when {
            cleaned == "プロードソード" -> "ブロードソード" to 1
            cleaned == "アウェイクボーション" -> "アウェイクポーション" to 1
            cleaned == "アイアンポックス" -> "アイアンボックス" to 1
            cleaned == "マギスフィア(小)" -> "マギスフィア（小）" to 1
            cleaned == "魔晶石(3点)" -> "魔晶石（3点）" to 1
            cleaned == "魔晶石(5点)" -> "魔晶石（5点）" to 1
            cleaned == "矢" -> "矢（12本）" to 1
            cleaned == "太矢" -> "太矢（12本）" to 1
            cleaned == "弾丸" -> "弾丸（12個）" to 1
            cleaned.startsWith("マテリアルカード") -> {
                val fujutsu = learnedArts["賦術"].orEmpty().joinToString(" ")
                val color = when {
                    fujutsu.contains("ヴォーパルウェポン") -> "赤"
                    fujutsu.contains("バークメイル") || fujutsu.contains("パラライズミスト") || fujutsu.contains("ヒールスプレー") -> "緑"
                    fujutsu.contains("クリティカルレイ") -> "金"
                    else -> "赤"
                }
                "マテリアルカード【$color・B】" to 5
            }
            cleaned == "召喚供物" -> {
                if (demonLv >= 2) "コウモリの羽" to 2 else "ゾンビの眼球" to 2
            }
            else -> cleaned to 1
        }
    }

    /**
     * 現在のシートのメイン技能・筋力・予算（1,200G または 4,000G）に最も適した OPB タイプ別装備セットを自動推薦
     */
    fun recommendBestEquipSet(
        db: Sw25Database,
        sheet: CharacterSheet,
        buildType: OutlawProfileCatalog.OpbBuildType? = null
    ): OutlawEquipSetRow? {
        val sets = loadOutlawEquipmentSets(db)
        if (sets.isEmpty()) return null

        val strVal = sheet.str()
        val fenLim = Sw25EquipRules.fencerReqStrLimit(sheet, strVal)
        val hasMag = sheet.skillLevel("lvMag") > 0
        val hasDru = sheet.skillLevel("lvDru") > 0
        val hasDem = sheet.skillLevel("lvDem") > 0
        val magicLvMax = CharacterSheet.MAGIC_SKILL_KEYS.maxOfOrNull { sheet.skillLevel(it) } ?: 0

        val mainSkillJa = when {
            sheet.skillLevel("lvFig") > 0 -> "ファイター"
            sheet.skillLevel("lvGra") > 0 -> "グラップラー"
            sheet.skillLevel("lvFen") > 0 || sheet.skillLevel("lvBat") > 0 -> "フェンサー"
            sheet.skillLevel("lvSho") > 0 -> "シューター"
            else -> "遠隔支援系"
        }
        val effStrLimit = if (mainSkillJa == "フェンサー") fenLim else strVal

        // 必要技能アイテムパックの概算額を計算し、1,200G予算をオーバーしないセットを優先
        val packBudgetReserve = estimateRequiredSkillPackCost(sheet)
        val maxAffordableSetCost = (sheet.money - packBudgetReserve).coerceAtLeast(150)

        val wantLv4 = sheet.adventurerLevel() >= 3 && sheet.money >= 2500
        val allFeatsStr = sheet.allFeatNamesCombined()
        val candidates = sets.filter { row ->
            if (row.isLv4Set != wantLv4) return@filter false
            if (row.mainSkillName != mainSkillJa) return@filter false
            if (row.requirementText.contains("武器習熟A/ソード") && !allFeatsStr.contains("武器習熟A/ソード")) return@filter false
            if (row.requirementText.contains("武器習熟A/格闘") && !allFeatsStr.contains("武器習熟A/格闘")) return@filter false
            // OPB表のフェンサー系セットの required_strength はキャラクター筋力（1 / 9 / 13 -> 必筋1 / 5 / 7）表記！
            val reqCharStr = row.reqStr
            if (mainSkillJa == "フェンサー") {
                if (reqCharStr > strVal) return@filter false
            } else {
                if (reqCharStr > effStrLimit) return@filter false
            }
            if (mainSkillJa == "シューター") {
                val isGunRow = row.typeLabel.contains("マギテック")
                if (hasMag != isGunRow) return@filter false
            }
            if (magicLvMax > 0 && row.typeLabel.contains("金属")) return@filter false
            true
        }.ifEmpty {
            sets.filter { it.mainSkillName == "遠隔支援系" && it.reqStr <= strVal }
        }

        return candidates.maxByOrNull { row ->
            var score = row.reqStr * 10
            if (row.estimatedSetCost <= maxAffordableSetCost) score += 200 else score -= 200
            if (hasDru && row.typeLabel.contains("森羅戦士")) score += 80
            if (hasDem && (row.typeLabel.contains("召異") || row.typeLabel.contains("魔神"))) score += 80
            if (buildType != null && row.typeLabel.contains(buildType.name.substringBefore("（"))) score += 60
            if (row.typeLabel.contains("標準")) score += 25
            score
        }
    }

    private fun estimateRequiredSkillPackCost(sheet: CharacterSheet): Int {
        var sum = 0
        if (sheet.skillLevel("lvSor") > 0 || sheet.skillLevel("lvCon") > 0) sum += 200
        if (sheet.skillLevel("lvPri") > 0) sum += 200
        if (sheet.skillLevel("lvFai") > 0) sum += 200
        if (sheet.skillLevel("lvDru") > 0) sum += 200
        if (sheet.skillLevel("lvDem") > 0) sum += 320
        if (sheet.skillLevel("lvMag") > 0) sum += 270
        if (sheet.skillLevel("lvSco") > 0) sum += 100
        if (sheet.skillLevel("lvRan") > 0) sum += 250
        if (sheet.skillLevel("lvAlc") > 0) sum += 300
        if (sheet.skillLevel("lvRid") > 0) sum += 250
        if (sheet.skillLevel("lvSho") > 0 && sheet.skillLevel("lvMag") == 0) sum += 40
        return sum
    }

    data class EquipPurchaseResult(
        val updatedSheet: CharacterSheet,
        val purchasedLabels: List<String>,
        val totalSpentGold: Int
    )

    /**
     * 指定された OPB タイプ別装備品セット ＋ 習得技能に対応する特定技能用アイテムパック（＋任意の追加パック）を
     * 所持金から購入し、インベントリ・武器・防具・装飾品・騎獣契約（ホース）・資産ログへ一括反映する。
     */
    fun applyOpbEquipmentAndPacksToSheet(
        db: Sw25Database,
        sheet: CharacterSheet,
        chosenSet: OutlawEquipSetRow?,
        includeSkillPacks: Boolean = true,
        extraPack: OutlawProfileCatalog.OpbExtraEquipPack? = null,
        replaceCurrentLoadout: Boolean = true,
        sourceLabel: String = "OPB装備セット購入"
    ): EquipPurchaseResult {
        val catalog = db.loadShopCatalogItems()
        val allMasterWeapons = db.searchWeapons("", limit = 1000)
        val allMasterArmors = db.searchArmors("", limit = 500)
        val allMasterAccs = db.loadAccessories()

        var remainGold = sheet.money
        var totalSpent = 0
        val purchased = mutableListOf<String>()

        val inv = if (replaceCurrentLoadout) mutableListOf() else sheet.ownedInventory.toMutableList()
        val weapons = if (replaceCurrentLoadout) mutableListOf() else sheet.weapons.filter { it.name != "パンチ" }.toMutableList()
        val armors = if (replaceCurrentLoadout) mutableListOf() else sheet.armors.filter { it.name.isNotBlank() }.toMutableList()
        val accs = if (replaceCurrentLoadout) {
            CharacterSheet.defaultAccessories().toMutableList()
        } else {
            sheet.accessories.toMutableList()
        }
        if (sheet.race.contains("レプラカーン") && accs.none { it.slot == "他" && it.isSubSlot }) {
            accs.add(AccessoryEntry(slot = "他", isSubSlot = true))
        }
        var mountCfg = sheet.mountConfig

        fun findCatalogItem(name: String, preferredKinds: Set<String>? = null): MasterShopItem? {
            if (preferredKinds != null) {
                catalog.firstOrNull { it.name == name && it.kind in preferredKinds && it.basePrice >= 0 }?.let { return it }
            }
            return catalog.firstOrNull { it.name == name && it.basePrice >= 0 }
        }

        fun buyItemToInventory(name: String, qty: Int = 1, preferredKinds: Set<String>? = null): MasterShopItem? {
            if (name in Sw25EquipSort.INNATE_FREE_WEAPON_NAMES) return null
            val item = findCatalogItem(name, preferredKinds) ?: return null
            val unitCost = item.basePrice.coerceAtLeast(0)
            val totalCost = unitCost * qty
            if (totalCost > remainGold) return null
            remainGold -= totalCost
            totalSpent += totalCost
            val existingIdx = inv.indexOfFirst { it.itemId == item.id || (it.name == item.name && it.kind == item.kind) }
            if (existingIdx >= 0) {
                val cur = inv[existingIdx]
                inv[existingIdx] = cur.copy(quantity = cur.quantity + qty)
            } else {
                inv.add(
                    OwnedItemEntry(
                        itemId = item.id,
                        name = item.name,
                        kind = item.kind,
                        subCategory = item.subCategoryJa,
                        unitPrice = unitCost,
                        quantity = qty
                    )
                )
            }
            purchased.add(if (qty > 1) "${item.name}×$qty" else item.name)
            return item
        }

        fun equipWeaponByName(wName: String) {
            val modes = allMasterWeapons.filter { it.name == wName }
            val firstMw = modes.firstOrNull() ?: return
            val bestSk = when {
                firstMw.displayCategory == "ガン" -> "lvSho"
                firstMw.displayCategory in setOf("ボウ", "クロスボウ") -> "lvSho"
                firstMw.displayCategory == "格闘" -> if (sheet.skillLevel("lvGra") > 0) "lvGra" else "lvFig"
                sheet.skillLevel("lvFig") > 0 -> "lvFig"
                sheet.skillLevel("lvFen") > 0 -> "lvFen"
                sheet.skillLevel("lvBat") > 0 -> "lvBat"
                sheet.skillLevel("lvGra") > 0 -> "lvGra"
                else -> "lvFig"
            }
            val lim = if (bestSk == "lvFen") Sw25EquipRules.fencerReqStrLimit(sheet, sheet.str()) else sheet.str()
            val hasShield = chosenSet?.shieldRaw != null
            val chosenMode = modes.filter { it.reqStr <= lim }
                .sortedByDescending { m ->
                    val oneHandPref = if (hasShield && m.usage.contains("1H")) 50 else 0
                    oneHandPref + m.k
                }.firstOrNull() ?: firstMw

            val noteStr = if (firstMw.name == "オークスタッフ") "@防護点+1" else ""
            weapons.add(
                WeaponEntry(
                    name = chosenMode.name,
                    usage = chosenMode.usage,
                    reqStr = chosenMode.reqStr,
                    hitMod = chosenMode.hit,
                    k = chosenMode.k,
                    critical = chosenMode.c,
                    extraDb = chosenMode.db,
                    category = chosenMode.displayCategory,
                    skillKey = bestSk,
                    note = noteStr
                )
            )
        }

        fun equipArmorOrShieldByName(aName: String) {
            val ma = allMasterArmors.firstOrNull { it.name == aName } ?: return
            armors.add(
                ArmorEntry(
                    name = ma.name,
                    category = ma.displayCategory,
                    reqStr = ma.reqStr,
                    evaMod = ma.eva,
                    defPoint = ma.def,
                    equipped = true
                )
            )
        }

        fun equipAccessoryByName(accName: String, preferredSlots: List<String> = emptyList()) {
            val mAcc = allMasterAccs.firstOrNull { it.name == accName }
            val noteAt = when {
                accName.contains("巧みの指輪") -> "@器用度増強+1"
                accName.contains("俊足の指輪") -> "@敏捷度増強+1"
                accName.contains("剛力の指輪") -> "@筋力増強+1"
                accName.contains("知性の指輪") -> "@知力増強+1"
                accName.contains("宗匠の腕輪") -> "@器用度増強+2"
                accName.contains("疾風の腕輪") -> "@敏捷度増強+2"
                accName.contains("怪力の腕輪") -> "@筋力増強+2"
                accName.contains("叡智の腕輪") -> "@知力増強+2"
                else -> mAcc?.description?.let { "" } ?: ""
            }
            val candidateSlots = if (preferredSlots.isNotEmpty()) {
                preferredSlots
            } else {
                val sp = mAcc?.slotPart.orEmpty()
                when {
                    sp.contains("手") -> listOf("右手", "左手", "他")
                    sp.contains("頭") -> listOf("頭", "他")
                    sp.contains("顔") -> listOf("顔", "他")
                    sp.contains("耳") -> listOf("耳", "他")
                    sp.contains("首") -> listOf("首", "他")
                    sp.contains("背中") -> listOf("背中", "腰", "他")
                    sp.contains("腰") -> listOf("腰", "他")
                    sp.contains("足") -> listOf("足", "他")
                    else -> listOf("他", "腰", "首", "右手", "左手", "背中", "耳")
                }
            }
            val targetIdx = candidateSlots.firstNotNullOfOrNull { sl ->
                accs.indexOfFirst { it.slot == sl && it.name.isBlank() }.takeIf { it >= 0 }
            } ?: accs.indexOfFirst { it.name.isBlank() }.takeIf { it >= 0 }

            if (targetIdx != null) {
                accs[targetIdx] = accs[targetIdx].copy(name = accName, note = noteAt)
            } else {
                accs.add(AccessoryEntry(slot = "他", name = accName, note = noteAt, isSubSlot = true))
            }
        }

        // --- A. タイプ別装備品セットの購入・装備 ---
        if (chosenSet != null) {
            extractAngleBracketNames(chosenSet.weaponRaw).forEach { wToken ->
                val (normName, _) = normalizeMasterItemName(wToken, sheet.artSlots, sheet.skillLevel("lvDem"))
                if (normName == "投げ") {
                    if (sheet.skillLevel("lvGra") > 0) {
                        equipWeaponByName("投げ")
                    }
                } else if (buyItemToInventory(normName, 1, setOf("weapon")) != null) {
                    equipWeaponByName(normName)
                }
            }
            extractAngleBracketNames(chosenSet.armorRaw).forEach { aToken ->
                val (normName, _) = normalizeMasterItemName(aToken, sheet.artSlots, sheet.skillLevel("lvDem"))
                if (buyItemToInventory(normName, 1, setOf("armor")) != null) {
                    equipArmorOrShieldByName(normName)
                }
            }
            extractAngleBracketNames(chosenSet.shieldRaw).forEach { sToken ->
                val (normName, _) = normalizeMasterItemName(sToken, sheet.artSlots, sheet.skillLevel("lvDem"))
                if (buyItemToInventory(normName, 1, setOf("shield")) != null) {
                    equipArmorOrShieldByName(normName)
                }
            }
            listOf(chosenSet.pos1Raw, chosenSet.pos2Raw).forEach { pRaw ->
                extractAngleBracketNames(pRaw).forEach { pToken ->
                    val (normName, qty) = normalizeMasterItemName(pToken, sheet.artSlots, sheet.skillLevel("lvDem"))
                    buyItemToInventory(normName, qty)
                }
            }
        }

        // --- B. 特定技能用アイテムパックの購入・装備（公式OPB重複免除ルール完全準拠） ---
        if (includeSkillPacks) {
            val allPacks = loadSkillItemPacks(db)
            var boughtMagicalFocus = weapons.any { it.category == "スタッフ" }
            val hasStaffWeapon = weapons.any { it.category == "スタッフ" }
            val hasCrossbow = weapons.any { it.category == "クロスボウ" }
            val hasBow = weapons.any { it.category == "ボウ" }
            val hasGun = weapons.any { it.category == "ガン" }

            CharacterSheet.SKILL_DEFS.forEach { skDef ->
                if (sheet.skillLevel(skDef.key) <= 0) return@forEach
                val matchingPacks = allPacks.filter { it.skillName == skDef.name }
                for (pack in matchingPacks) {
                    // シューターは装備中武器（ボウ vs クロスボウ vs ガン）と一致する矢弾パックのみ購入
                    if (skDef.key == "lvSho") {
                        if (hasGun) continue
                        if (pack.notes.contains("クロスボウ") && !hasCrossbow) continue
                        if (pack.notes.contains("ボウ") && !pack.notes.contains("クロスボウ") && !hasBow) continue
                        if (!hasBow && !hasCrossbow) continue
                    }
                    // エンハンサーの魔晶石(3点)は予算に余裕があるときのみ（OPB注記「所持金が乏しい場合、無理に買わなくてもよい」）
                    if (skDef.key == "lvEnh" && remainGold < 400) continue

                    val lines = pack.itemNamesRaw.lines().map { it.trim() }.filter { it.isNotBlank() }
                    for (line in lines) {
                        val multFromLine = Regex("""×\s*([0-9]+)""").find(line)?.groupValues?.get(1)?.toIntOrNull()
                        val tokens = extractAngleBracketNames(line)
                        for (tok in tokens) {
                            // ソーサラー＆コンジャラー重複時、またはメイジスタッフ等装備時は魔法の発動体を1つに省略
                            if (tok == "魔法の発動体") {
                                if (boughtMagicalFocus) continue
                                boughtMagicalFocus = true
                            }
                            // スタッフ装備時のドルイドは宿り木の棒杖を省略可
                            if (tok == "宿り木の棒杖" && hasStaffWeapon) continue

                            val (normName, defaultQty) = normalizeMasterItemName(tok, sheet.artSlots, sheet.skillLevel("lvDem"))
                            val qty = if (tok.startsWith("マテリアルカード") || tok == "召喚供物") {
                                defaultQty
                            } else {
                                multFromLine ?: defaultQty
                            }

                            val bought = buyItemToInventory(normName, qty)
                            if (bought != null) {
                                when {
                                    normName == "アルケミーキット" -> equipAccessoryByName(normName, listOf("腰", "他"))
                                    normName == "矢筒" || normName == "ガンベルト" -> equipAccessoryByName(normName, listOf("背中", "腰", "他"))
                                    normName == "魔法の発動体" || normName == "宿り木の棒杖" -> equipAccessoryByName(normName, listOf("右手", "左手", "腰", "他"))
                                    normName == "聖印" || normName == "召異の徽章" || normName == "妖精使いの宝石" || normName == "マギスフィア（小）" ->
                                        equipAccessoryByName(normName, listOf("首", "腰", "他", "耳"))
                                    normName == "ホースの騎獣契約証" -> {
                                        mountCfg = CharacterMountConfig(
                                            enabled = true,
                                            mountId = "mount_animal_horse",
                                            customName = "ホース",
                                            contractType = "rental",
                                            defaultMounted = sheet.isFrontlinePreferred()
                                        )
                                    }
                                    normName == "ダウレスの騎獣契約証" -> {
                                        mountCfg = CharacterMountConfig(
                                            enabled = true,
                                            mountId = "mount_animal_daouless",
                                            customName = "ダウレス",
                                            contractType = "rental",
                                            defaultMounted = sheet.isFrontlinePreferred()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- C. 追加装備品パック（4Lv作成時または手動選択時） ---
        if (extraPack != null) {
            extraPack.itemsWithQty.forEach { (itemName, qty) ->
                val bought = buyItemToInventory(itemName, qty)
                if (bought != null && (itemName.contains("指輪") || itemName.contains("腕輪"))) {
                    equipAccessoryByName(itemName, listOf("右手", "左手", "他"))
                }
            }
        }

        // タンノズのウィークリング［甲殻の手］生体武器を武器習熟ランクに応じて自動装備（OPB p.120）
        if ((sheet.race.contains("タンノズ") || sheet.raceAbility.contains("甲殻の手")) &&
            weapons.none { it.name.startsWith("甲殻") }
        ) {
            val allFeats = sheet.allFeatNamesCombined()
            val (clawName, clawK) = when {
                allFeats.contains("武器習熟S/格闘") || allFeats.contains("武器の達人") -> "甲殻烈爪" to 20
                allFeats.contains("武器習熟A/格闘") -> "甲殻鋭爪" to 15
                else -> "甲殻爪" to 10
            }
            val clawSk = listOf("lvGra", "lvFig", "lvBat", "lvFen").firstOrNull { sheet.skillLevel(it) > 0 } ?: "lvGra"
            weapons.add(0, WeaponEntry(name = clawName, usage = "1H拳", reqStr = 0, hitMod = 1, k = clawK, critical = 10, category = "格闘", skillKey = clawSk, note = "[甲殻の手]"))
        }
        // 4Lv作成時はライダーLv3以上ならウォーホースまたは魔動バイクへのアップグレードも対応、さらに公式ルール通りアビスシャード×2を自動支給
        if (chosenSet?.isLv4Set == true && inv.none { it.name == "アビスシャード" }) {
            inv.add(
                OwnedItemEntry(
                    itemId = "gear_dx_abyss_shard",
                    name = "アビスシャード",
                    kind = "skill_item",
                    subCategory = "魔晶石・強化品",
                    unitPrice = 0,
                    quantity = 2
                )
            )
            purchased.add("アビスシャード×2(4Lv作成支給)")
        }

        // グラップラーまたは武器未装備時は基本格闘「パンチ」（グラップラーならキックも）を確保
        if (sheet.skillLevel("lvGra") > 0 && weapons.none { it.name == "パンチ" }) {
            weapons.add(WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra"))
        }
        if (weapons.isEmpty()) {
            weapons.add(WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra"))
        }

        // 防具枠の鎧・盾最低枠保証と合算チェック同期
        val hasBodyArmor = armors.any { it.category != "盾" }
        val hasShieldArmor = armors.any { it.category == "盾" }
        if (!hasBodyArmor) armors.add(0, ArmorEntry(name = "", category = "非金属鎧", equipped = true))
        if (!hasShieldArmor) armors.add(ArmorEntry(name = "", category = "盾", equipped = true))
        val comboChecked = armors.indices.toList()

        var nextSheet = sheet.copy(
            weapons = weapons,
            armors = armors,
            armorCombos = listOf(ArmorComboEntry(skillKey = "auto", checkedIndices = comboChecked)),
            accessories = accs,
            ownedInventory = inv,
            inventoryInitialized = true,
            mountConfig = mountCfg
        )
        if (totalSpent > 0) {
            nextSheet = nextSheet.withAppendedAssetLog(
                timestamp = CharacterRepository.nowTimestamp(),
                source = sourceLabel,
                expDelta = 0,
                moneyDelta = -totalSpent,
                reason = "$sourceLabel（${purchased.take(5).joinToString("・")}${if (purchased.size > 5) " 他${purchased.size - 5}点" else ""}）",
                newMoney = remainGold
            )
        } else {
            nextSheet = nextSheet.copy(money = remainGold)
        }

        return EquipPurchaseResult(
            updatedSheet = nextSheet,
            purchasedLabels = purchased,
            totalSpentGold = totalSpent
        )
    }

    // =========================================================================
    // 7. 経歴・パーソナリティ・剣の恩寵 整形メモ出力（出典明記ルール徹底）
    // =========================================================================
    const val OPB_MEMO_HEADER = "=== 【プロファイル経歴・パーソナリティ】 ==="
    const val OPB_MEMO_FOOTER = "=== 【プロファイル末尾】 ==="

    fun mergeProfileMemoBlock(existingMemo: String, newBlock: String): String {
        val start = existingMemo.indexOf(OPB_MEMO_HEADER)
        val end = existingMemo.indexOf(OPB_MEMO_FOOTER)
        val stripped = if (start >= 0 && end > start) {
            (existingMemo.substring(0, start) + existingMemo.substring(end + OPB_MEMO_FOOTER.length)).trim()
        } else {
            existingMemo.trim()
        }
        return if (stripped.isEmpty()) newBlock else "$newBlock\n\n$stripped"
    }

    fun buildFormattedProfileMemo(
        sheet: CharacterSheet,
        hasGeminiEnv: Boolean,
        hasGeminiChildhood: Boolean,
        hasGeminiName: Boolean,
        hasGeminiAge: Boolean,
        lv4Achievement: String = ""
    ): String {
        val anyGemini = hasGeminiEnv || hasGeminiChildhood || hasGeminiName || hasGeminiAge
        return buildString {
            appendLine(OPB_MEMO_HEADER)
            if (anyGemini) {
                appendLine("※注意：公式『アウトロープロファイルブック（OPB）』未掲載種族（または希少種）の項目には、将来の公式サプリメント掲載データと衝突・混同しないよう ${OutlawProfileCatalog.BADGE_GEMINI_SUPP} を明記しています。")
            } else {
                appendLine("出典：『アウトロープロファイルブック』準拠 ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}")
            }
            appendLine("・立場：${if (sheet.isVagrant) "ヴァグランツ（放浪者）" else "冒険者（ギルド所属）"}${if (sheet.opbCategoryType.isNotBlank()) " ／ タイプ：${sheet.opbCategoryType}" else ""}")
            if (hasGeminiName) {
                appendLine("・命名表：種族専用補完名前表より命名 ${OutlawProfileCatalog.BADGE_GEMINI_SUPP}")
            }
            if (sheet.opbEnvironment.isNotBlank()) {
                appendLine("・生まれた環境：${sheet.opbEnvironment} ${OutlawProfileCatalog.provenanceBadge(hasGeminiEnv)}")
            }
            if (sheet.opbChildhood.isNotBlank()) {
                appendLine("・幼少期の経験：${sheet.opbChildhood} ${OutlawProfileCatalog.provenanceBadge(hasGeminiChildhood)}")
            }
            if (sheet.opbAdolescence.isNotBlank()) {
                appendLine("・少年期の経験：${sheet.opbAdolescence} ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}")
            }
            if (sheet.opbYoungAdult.isNotBlank()) {
                appendLine("・青年期の経験：${sheet.opbYoungAdult} ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}")
            }
            if (sheet.opbHappenings.isNotBlank()) {
                val ageBadge = if (hasGeminiAge) "（年齢係数:${OutlawProfileCatalog.BADGE_GEMINI_SUPP}）" else ""
                appendLine("・ハプニング：${sheet.opbHappenings}$ageBadge")
            }
            if (sheet.opbReason.isNotBlank()) {
                val rLabel = if (sheet.isVagrant) "ヴァグランツになった理由" else "冒険に出た理由"
                appendLine("・$rLabel：${sheet.opbReason} ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}")
            }
            if (lv4Achievement.isNotBlank()) {
                appendLine("・4レベルまでの活躍：$lv4Achievement ${OutlawProfileCatalog.BADGE_OFFICIAL_OPB}")
            }
            if (sheet.personalityCreed1.isNotBlank() || sheet.personalityPride.isNotBlank() || sheet.neighborRelation.isNotBlank()) {
                appendLine("・信条：${listOf(sheet.personalityCreed1, sheet.personalityCreed2).filter { it.isNotBlank() }.joinToString(" ／ ")}")
                if (sheet.personalityPride.isNotBlank()) appendLine("・矜持／執着：${sheet.personalityPride}")
                if (sheet.neighborRelation.isNotBlank()) appendLine("・左隣のPCとの関係性：${sheet.neighborRelation}")
            }
            if (sheet.swordGraceEnabled || sheet.swordGracePhrase.isNotBlank()) {
                appendLine("・剣の恩寵（名乗り／宣誓）：${sheet.swordGracePhrase}")
            }
            append(OPB_MEMO_FOOTER)
        }
    }

    // =========================================================================
    // 8. お任せ一括ビルド（初期Lv.2 ＆ OPB 4レベル作成 完全統合パイプライン）
    // =========================================================================
    fun generateFullOpbCharacter(
        db: Sw25Database,
        baseSheet: CharacterSheet,
        options: BatchBuildOptions
    ): BatchBuildReport {
        val variant = options.variant
        val buildType = options.buildType
        val isVagrant = options.isVagrant

        // 1. 性別決定
        val resolvedGender = when (options.genderChoice) {
            "男性" -> "男性"
            "女性" -> "女性"
            "その他" -> "その他"
            else -> if (Random.nextBoolean()) "男性" else "女性"
        }

        // 2. ランダム名前表による命名
        var hasGeminiName = false
        var nameRollReport = ""
        val includeSurnameDefault = variant.parentRaceId !in setOf("tabbit", "runefolk", "grassrunner", "melia", "flowlight", "weakling")
        val finalName = if (options.autoNameFromTable) {
            val cand = rollNameCandidates(
                db = db,
                variant = variant,
                genderPreference = resolvedGender,
                includeSurname = includeSurnameDefault,
                weaklingUseHumanName = options.weaklingUseHumanName,
                count = 1
            ).first()
            hasGeminiName = cand.isGeminiSupplement
            val mNote = if (cand.meaningNote.isNotBlank()) "（${cand.meaningNote}）" else ""
            nameRollReport = "${cand.fullName} [${cand.rollInfo}]$mNote — ${cand.tableTitle}"
            cand.fullName
        } else {
            baseSheet.characterName.ifBlank { "${variant.parentRaceName}の${if (isVagrant) "放浪者" else "冒険者"}" }
        }

        // 3. 幼少期の経験（能力値決定）
        val childhoodList = OutlawProfileCatalog.getChildhoodTableFor(variant, buildType.category, db)
        val childhood = childhoodList.random()
        val hasGeminiChildhood = childhood.isGeminiSupplement

        // 4Lv作成時の能力値成長（OPB p.107：成長A［+1×5箇所］／成長B［+2×1箇所＆+1×3箇所］／通常成長ダイス3回）
        val growths = IntArray(6)
        if (options.isLevel4Creation) {
            when (options.lv4GrowthMode) {
                "growth_a" -> {
                    buildType.primaryStatPriority.distinct().take(5).forEach { idx ->
                        if (idx in 0..5) growths[idx] += 1
                    }
                }
                "growth_b" -> {
                    val prio = buildType.primaryStatPriority.distinct()
                    prio.firstOrNull()?.let { if (it in 0..5) growths[it] += 2 }
                    prio.drop(1).take(3).forEach { idx ->
                        if (idx in 0..5) growths[idx] += 1
                    }
                }
                else -> {
                    repeat(3) {
                        val c1 = Random.nextInt(0, 6)
                        val c2 = Random.nextInt(0, 6)
                        val p1 = buildType.primaryStatPriority.indexOf(c1).let { if (it < 0) 9 else it }
                        val p2 = buildType.primaryStatPriority.indexOf(c2).let { if (it < 0) 9 else it }
                        val pick = if (p1 <= p2) c1 else c2
                        growths[pick] += 1
                    }
                }
            }
        }

        // 4. 初期技能＋少年期の経験（副技能・言語・練技/騎芸/賦術）
        val skillsMap = buildType.initialSkills
            .filterKeys { it !in variant.unselectableSkillKeys }
            .toMutableMap()
        // 魔法拳士で種族がソーサラー不可などの場合、利用可能な魔法技能へ安全スイッチ
        if (buildType.id == "magic_brawler" && skillsMap.none { it.key in CharacterSheet.MAGIC_SKILL_KEYS }) {
            val altMag = listOf("lvCon", "lvDru", "lvDem", "lvFai", "lvPri")
                .firstOrNull { it !in variant.unselectableSkillKeys }
            if (altMag != null) skillsMap[altMag] = 2
        }

        val artsMap = mutableMapOf<String, MutableList<String>>()
        buildType.fixedArtsLv2.forEach { (k, list) -> artsMap[k] = list.toMutableList() }

        val customLangs = mutableListOf<LanguageEntry>()
        val adolResult = rollAdolescentExperience(
            db = db,
            variant = variant,
            buildType = buildType,
            currentSkills = skillsMap,
            existingLanguages = customLangs,
            existingArts = artsMap,
            availableExp = buildType.remainingExpLv2
        )
        adolResult.addedSkills.forEach { (k, lv) ->
            if ((skillsMap[k] ?: 0) < lv) skillsMap[k] = lv
        }
        customLangs.addAll(adolResult.addedLanguages)
        adolResult.addedArts.forEach { (artType, list) ->
            val target = artsMap.getOrPut(artType) { mutableListOf() }
            list.forEach { a -> if (a !in target) target.add(a) }
        }

        // 4レベル作成時は総経験点 7,000点の範囲内で 4Lv推奨技能構成へ引き上げ！
        val startingExp = if (options.isLevel4Creation) 7000 else 3000
        val startingGold = if (options.isLevel4Creation) 4000 else 1200
        val startingHonor = if (options.isLevel4Creation) 50 else 0

        fun calcMapExp(map: Map<String, Int>): Int = map.entries.sumOf { (k, lv) ->
            val tbl = CharacterSheet.SKILL_DEF_MAP[k]?.expTable ?: "B"
            if (lv > 0) Sw25Calc.cumulativeExp(tbl, lv) else 0
        }

        if (options.isLevel4Creation) {
            buildType.lv4TargetSkills.forEach { (sk, targetLv) ->
                if (sk in variant.unselectableSkillKeys) return@forEach
                if (variant.parentRaceId == "grassrunner" && sk in CharacterSheet.MAGIC_SKILL_KEYS) return@forEach
                for (nextLv in ((skillsMap[sk] ?: 0) + 1)..targetLv) {
                    val testMap = skillsMap.toMutableMap().apply { put(sk, nextLv) }
                    if (calcMapExp(testMap) <= startingExp) {
                        skillsMap[sk] = nextLv
                    }
                }
            }
            // 余り経験点が500〜1000点あれば習得済みB技能を伸ばす
            for (sk in listOf("lvSco", "lvRan", "lvSag", "lvEnh", "lvRid", "lvAlc")) {
                val curLv = skillsMap[sk] ?: 0
                if (curLv in 1..3) {
                    val testMap = skillsMap.toMutableMap().apply { put(sk, curLv + 1) }
                    if (calcMapExp(testMap) <= startingExp) {
                        skillsMap[sk] = curLv + 1
                    }
                }
            }
            // 増えたエンハンサー／ライダー／アルケミスト枠に技を自動補充
            val enhLv = skillsMap["lvEnh"] ?: 0
            if (enhLv > 0) {
                val list = artsMap.getOrPut("練技") { mutableListOf() }
                for (cand in listOf("キャッツアイ", "マッスルベアー", "ビートルスキン", "ガゼルフット")) {
                    if (list.size >= enhLv) break
                    if (cand !in list) list.add(cand)
                }
            }
            val ridLv = skillsMap["lvRid"] ?: 0
            if (ridLv > 0) {
                val list = artsMap.getOrPut("騎芸") { mutableListOf() }
                for (cand in listOf("騎獣強化", "高所攻撃", "探索指令", "遠隔指示", "HP強化")) {
                    if (list.size >= ridLv) break
                    if (cand !in list) list.add(cand)
                }
            }
            val alcLv = skillsMap["lvAlc"] ?: 0
            if (alcLv > 0) {
                val list = artsMap.getOrPut("賦術") { mutableListOf() }
                for (cand in listOf("ヴォーパルウェポン", "バークメイル", "パラライズミスト", "クリティカルレイ", "ヒールスプレー")) {
                    if (list.size >= alcLv) break
                    if (cand !in list) list.add(cand)
                }
            }
        }

        val computedStr = childhood.basePhy + childhood.sttC + growths[2] + variant.statModC

        // 5. 青年期の経験（Lv1戦闘特技 ＋ 4Lv時はLv3戦闘特技）
        val youngResult = rollYoungAdultExperience(
            db = db,
            buildType = buildType,
            tendency = childhood.tendency,
            isVagrant = isVagrant,
            skills = skillsMap,
            strVal = computedStr
        )
        val featSlots = mutableMapOf<String, String>()
        featSlots["1"] = youngResult.chosenFeat
        if ((skillsMap["lvBat"] ?: 0) >= 1) {
            featSlots["bat"] = if (youngResult.chosenFeat.contains("必殺攻撃")) "《武器習熟A/ソード》" else "《必殺攻撃Ⅰ》"
        }
        if (options.isLevel4Creation && (skillsMap.values.maxOrNull() ?: 0) >= 3) {
            val lv1Feat = featSlots["1"].orEmpty()
            val lv3Feat = when {
                isVagrant && !lv1Feat.contains("抵抗強化") && Random.nextBoolean() -> "《抵抗強化Ⅰ》"
                !lv1Feat.contains("武器習熟") && buildType.category in setOf(OutlawProfileCatalog.OpbCategory.WARRIOR, OutlawProfileCatalog.OpbCategory.SCOUT) ->
                    resolvePlaceholderMasteryFeat("《武器習熟A/**》", skillsMap, computedStr)
                buildType.category == OutlawProfileCatalog.OpbCategory.SUPPORT && !lv1Feat.contains("魔法誘導") && lv1Feat.contains("ターゲッティング") ->
                    "《魔法拡大/数》"
                buildType.category == OutlawProfileCatalog.OpbCategory.SUPPORT && !lv1Feat.contains("ターゲッティング") ->
                    "《ターゲッティング》"
                !lv1Feat.contains("防具習熟") ->
                    resolvePlaceholderMasteryFeat("《防具習熟A/**》", skillsMap, computedStr)
                else -> "《回避行動Ⅰ》"
            }
            featSlots["3"] = lv3Feat
        }

        // 6. 生まれた環境・ハプニング・年齢・理由
        val envResult = if (options.applyOpbLifePath) rollBirthEnvironment(db, variant) else null
        val hapResult = if (options.applyOpbLifePath) rollHappeningsAndAge(db, variant) else null
        val reasonResult = if (options.applyOpbLifePath) rollReasonForJourney(db, isVagrant) else null
        val lv4Ach = if (options.isLevel4Creation) OutlawProfileCatalog.LV4_ACHIEVEMENTS_TABLE.random().second else ""

        // 7. パーソナリティ ＆ 剣の恩寵
        val persResult = if (options.applyPersonality) rollPersonality(db) else null
        val creed1 = persResult?.creed1.orEmpty()
        val creed2 = persResult?.creed2.orEmpty()
        val pride = persResult?.pride.orEmpty()
        val relation = persResult?.neighborRelation.orEmpty()
        val reasonText = reasonResult?.reason.orEmpty()

        val swordPhrase = if (options.applySwordGrace) {
            OutlawProfileCatalog.generateSwordGracePhrase(
                name = finalName,
                raceDisplay = variant.displayName,
                isVagrant = isVagrant,
                creed1 = creed1,
                creed2 = creed2,
                pride = pride,
                reason = reasonText
            )
        } else ""

        // アビスボーンならアビスカース3回振りから1つを自動付与
        var raceAbilityStr = variant.traitBracketSummary
        if (variant.parentRaceId == "abyssborne") {
            val curse = ArcaneRelicRaceCatalog.rollThreeAbyssCurses().first()
            raceAbilityStr = "${variant.traitBracketSummary} ${curse.formattedTraitTag()}"
        }

        // プリースト習得時に信仰神格が未設定なら代表的な第一の剣／第三の剣の神格を自動設定
        val faithStr = if ((skillsMap["lvPri"] ?: 0) > 0 && baseSheet.faith.isBlank()) {
            listOf("“始祖神”ライフォス", "“太陽神”ティダン", "“妖精の神”アステリア", "“賢神”キルヒア", "“戦神”ダルクレム").take(4).random()
        } else {
            baseSheet.faith
        }

        // 身体的特徴（牙・尻尾）：リカント・リルドラケン・ウィークリング等を自動判定
        val hasFang = variant.parentRaceId in setOf("lycanthrope", "lildraken")
        val hasTail = variant.parentRaceId == "lildraken" || variant.id == "weakling_basilisk"

        val hasGeminiEnv = envResult?.isGeminiSupplement == true
        val hasGeminiAge = hapResult?.ageIsGeminiSupplement == true
        val anyGemini = hasGeminiName || hasGeminiChildhood || hasGeminiEnv || hasGeminiAge
        val provNote = if (anyGemini) {
            OutlawProfileCatalog.BADGE_GEMINI_SUPP
        } else {
            OutlawProfileCatalog.BADGE_OFFICIAL_OPB
        }

        var workingSheet = baseSheet.copy(
            id = baseSheet.id.ifBlank { UUID.randomUUID().toString() },
            characterName = finalName,
            race = variant.displayName,
            raceAbility = raceAbilityStr,
            age = hapResult?.formattedAge ?: baseSheet.age,
            gender = resolvedGender,
            sin = variant.taint,
            birth = "${buildType.name}（${childhood.tendency}）",
            faith = faithStr,
            exp = startingExp,
            initialExp = startingExp,
            earnedExp = 0,
            fumbleExp = 0,
            money = startingGold,
            honor = startingHonor,
            regulationNote = if (options.isLevel4Creation) "OPB 4レベル作成（7,000EXP / 4,000G / 成長3回 / 名誉50点）" else "初期作成（OPBプロファイル作成 / 3,000EXP / 1,200G）",
            sttBaseTec = childhood.baseTec,
            sttBasePhy = childhood.basePhy,
            sttBaseSpi = childhood.baseSpi,
            sttBaseA = childhood.sttA,
            sttBaseB = childhood.sttB,
            sttBaseC = childhood.sttC,
            sttBaseD = childhood.sttD,
            sttBaseE = childhood.sttE,
            sttBaseF = childhood.sttF,
            sttGrowA = growths[0],
            sttGrowB = growths[1],
            sttGrowC = growths[2],
            sttGrowD = growths[3],
            sttGrowE = growths[4],
            sttGrowF = growths[5],
            sttAddA = variant.statModA,
            sttAddB = variant.statModB,
            sttAddC = variant.statModC,
            sttAddD = variant.statModD,
            sttAddE = variant.statModE,
            sttAddF = variant.statModF,
            skills = skillsMap,
            featSlots = featSlots,
            allowVagrantFeats = isVagrant || baseSheet.allowVagrantFeats,
            artSlots = artsMap.mapValues { it.value.toList() },
            languages = customLangs,
            hasPhysicalFang = hasFang,
            hasPhysicalTail = hasTail,
            assetLogs = listOf(
                AssetLogEntry(
                    timestamp = CharacterRepository.nowTimestamp(),
                    source = "OPB一括ビルド",
                    expDelta = startingExp,
                    moneyDelta = startingGold,
                    reason = "${if (options.isLevel4Creation) "OPB 4Lv作成" else "OPB初期作成"}（${variant.displayName}／${buildType.name}）",
                    expAfter = startingExp,
                    moneyAfter = startingGold
                )
            ),
            isVagrant = isVagrant,
            opbCategoryType = "${buildType.category.label}／${buildType.name}",
            opbEnvironment = envResult?.let { "${it.title}${if (it.subDetail.isNotBlank()) "（${it.subDetail}）" else ""}" }.orEmpty(),
            opbChildhood = "${childhood.title}［${childhood.tendency}］",
            opbAdolescence = adolResult.summaryTitle,
            opbYoungAdult = "${youngResult.experienceTitle} → ${youngResult.chosenFeat}",
            opbHappenings = hapResult?.events?.joinToString(" ／ ").orEmpty(),
            opbReason = reasonResult?.let { "[${it.rollKey}] ${it.reason}" }.orEmpty(),
            opbProvenanceNote = provNote,
            personalityCreed1 = creed1,
            personalityCreed2 = creed2,
            personalityPride = pride,
            neighborRelation = relation,
            swordGraceEnabled = options.applySwordGrace,
            swordGraceAvailable = options.applySwordGrace,
            swordGracePhrase = swordPhrase
        )

        // 8. タイプ別装備品表 ＋ 特定技能用アイテムパック（＋4Lv追加パック）自動購入
        var equipReportLine = "装備自動購入：スキップ"
        if (options.applyTypeEquipmentPurchase) {
            val recommendedSet = recommendBestEquipSet(db, workingSheet, buildType)
            val lv4ExtraPack = if (options.isLevel4Creation) {
                when {
                    buildType.category == OutlawProfileCatalog.OpbCategory.SUPPORT ->
                        OutlawProfileCatalog.OPB_EXTRA_EQUIP_PACKS.first { it.id == "pack_caster_int" }
                    workingSheet.skillLevel("lvFen") > 0 || workingSheet.skillLevel("lvGra") > 0 ->
                        OutlawProfileCatalog.OPB_EXTRA_EQUIP_PACKS.first { it.id == "pack_agi_scout" }
                    workingSheet.skillLevel("lvFig") > 0 ->
                        OutlawProfileCatalog.OPB_EXTRA_EQUIP_PACKS.first { it.id == "pack_heavy_str" }
                    else ->
                        OutlawProfileCatalog.OPB_EXTRA_EQUIP_PACKS.first { it.id == "pack_front_rings" }
                }
            } else null

            val purchaseRes = applyOpbEquipmentAndPacksToSheet(
                db = db,
                sheet = workingSheet,
                chosenSet = recommendedSet,
                includeSkillPacks = true,
                extraPack = lv4ExtraPack,
                replaceCurrentLoadout = true,
                sourceLabel = "OPB一括ビルド装備購入"
            )
            workingSheet = purchaseRes.updatedSheet
            val setLabel = recommendedSet?.typeLabel ?: "基本装備"
            equipReportLine = "採用セット「$setLabel」＋技能パック：計${purchaseRes.totalSpentGold}G購入（残金 ${workingSheet.money}G）\n  購入品：${purchaseRes.purchasedLabels.joinToString("、")}"
        }

        // 9. combatFeatsText / craftsText / appearanceMemo 同期
        val syncedFeats = workingSheet.effectiveCombatFeats()
        val syncedCrafts = workingSheet.artSlots.entries.flatMap { (t, l) -> l.map { "[$t] $it" } }
        val profileMemo = buildFormattedProfileMemo(
            sheet = workingSheet,
            hasGeminiEnv = hasGeminiEnv,
            hasGeminiChildhood = hasGeminiChildhood,
            hasGeminiName = hasGeminiName,
            hasGeminiAge = hasGeminiAge,
            lv4Achievement = lv4Ach
        )
        workingSheet = workingSheet.copy(
            combatFeatsText = syncedFeats.joinToString("\n"),
            craftsText = syncedCrafts.joinToString("\n"),
            itemsText = workingSheet.formatOwnedInventorySummary(),
            appearanceMemo = mergeProfileMemoBlock(baseSheet.appearanceMemo, profileMemo)
        )

        val detail = buildString {
            appendLine("■ 名前：${workingSheet.characterName}（${workingSheet.gender} / ${workingSheet.age.ifBlank { "-" }}）")
            if (nameRollReport.isNotBlank()) appendLine("  └ $nameRollReport")
            appendLine("■ 種族：${variant.displayName} ｜ 立場：${workingSheet.opbStandpointBadge()}")
            appendLine("■ タイプ：${workingSheet.opbCategoryType}（Lv.${workingSheet.adventurerLevel()} / 総EXP ${workingSheet.exp}）")
            appendLine("■ 能力値：器${workingSheet.dex()} / 敏${workingSheet.agi()} / 筋${workingSheet.str()} / 生${workingSheet.vit()} / 知${workingSheet.intel()} / 精${workingSheet.mnd()}")
            appendLine("■ 技能：${workingSheet.learnedSkillsCompactSummary(6)}")
            appendLine("■ 戦闘特技：${syncedFeats.joinToString("、").ifBlank { "なし" }}")
            if (syncedCrafts.isNotEmpty()) appendLine("■ 技芸：${syncedCrafts.joinToString("、")}")
            if (options.applyOpbLifePath) {
                appendLine("■ 環境：${workingSheet.opbEnvironment} ${OutlawProfileCatalog.provenanceBadge(hasGeminiEnv)}")
                appendLine("■ 幼少期：${workingSheet.opbChildhood} ${OutlawProfileCatalog.provenanceBadge(hasGeminiChildhood)}")
                appendLine("■ 少年期：${workingSheet.opbAdolescence}")
                appendLine("■ 青年期：${workingSheet.opbYoungAdult}")
                appendLine("■ ハプニング：${workingSheet.opbHappenings}")
                appendLine("■ 理由：${workingSheet.opbReason}")
            }
            if (options.applyPersonality) {
                appendLine("■ 信条：${workingSheet.personalityCreed1} ／ ${workingSheet.personalityCreed2}")
                appendLine("■ 矜持／執着：${workingSheet.personalityPride} ｜ 左隣関係：${workingSheet.neighborRelation}")
            }
            if (options.applySwordGrace) {
                appendLine("■ 剣の恩寵（使用可）：${workingSheet.swordGracePhrase}")
            }
            appendLine("■ $equipReportLine")
            if (anyGemini) {
                appendLine("\n※公式OPB未掲載種族・希少種の補完項目には ${OutlawProfileCatalog.BADGE_GEMINI_SUPP} を明記して保存しています。")
            }
        }

        return BatchBuildReport(
            sheet = workingSheet,
            headline = "「${workingSheet.characterName}」（${variant.displayName}・${buildType.name}）を生成しました！",
            detailReport = detail,
            hasAnyGeminiSupplement = anyGemini
        )
    }
}
