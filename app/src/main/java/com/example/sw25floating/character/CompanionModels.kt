package com.example.sw25floating.character

import android.content.Context
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.MasterMount
import com.example.sw25floating.data.Sw25Database
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// =============================================================================
// 1. キャラクター従者設定（騎獣 / クリエイト・ゴーレム / ファミリア）
// =============================================================================

data class CharacterMountConfig(
    val enabled: Boolean = false,
    val mountId: String = "",
    val customName: String = "",
    val contractType: String = "rental", // "rental" | "owned"
    val defaultMounted: Boolean = true,
    val armorItemName: String = "",
    val addonItemNames: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("mountId", mountId)
        put("customName", customName)
        put("contractType", contractType)
        put("defaultMounted", defaultMounted)
        put("armorItemName", armorItemName)
        put("addonItemNames", JSONArray(addonItemNames))
    }

    companion object {
        fun fromJson(obj: JSONObject?): CharacterMountConfig {
            if (obj == null) return CharacterMountConfig()
            val addons = mutableListOf<String>()
            obj.optJSONArray("addonItemNames")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) addons.add(v)
                }
            }
            return CharacterMountConfig(
                enabled = obj.optBoolean("enabled", false),
                mountId = obj.optString("mountId", ""),
                customName = obj.optString("customName", ""),
                contractType = obj.optString("contractType", "rental").ifBlank { "rental" },
                defaultMounted = obj.optBoolean("defaultMounted", true),
                armorItemName = obj.optString("armorItemName", ""),
                addonItemNames = addons
            )
        }
    }
}

data class CharacterGolemConfig(
    val enabled: Boolean = false,
    val golemMonsterId: String = "",
    val customName: String = "",
    val useSuperiorMaterial: Boolean = true,
    val enhanceItems: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("golemMonsterId", golemMonsterId)
        put("customName", customName)
        put("useSuperiorMaterial", useSuperiorMaterial)
        put("enhanceItems", JSONArray(enhanceItems))
    }

    companion object {
        fun fromJson(obj: JSONObject?): CharacterGolemConfig {
            if (obj == null) return CharacterGolemConfig()
            val items = mutableListOf<String>()
            obj.optJSONArray("enhanceItems")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) items.add(v)
                }
            }
            return CharacterGolemConfig(
                enabled = obj.optBoolean("enabled", false),
                golemMonsterId = obj.optString("golemMonsterId", ""),
                customName = obj.optString("customName", ""),
                useSuperiorMaterial = obj.optBoolean("useSuperiorMaterial", true),
                enhanceItems = items
            )
        }
    }
}

data class CharacterFamiliarConfig(
    val enabled: Boolean = false,
    val familiarMonsterId: String = "", // 例: "mon_ファミリア_lv0_ファミリア・猫"
    val customName: String = ""
) {
    val isTier2: Boolean get() = familiarMonsterId.contains("ファミリアⅡ") || familiarMonsterId.contains("lv7")
    val sharedMpPool: Int get() = if (!enabled || familiarMonsterId.isBlank()) 0 else if (isTier2) 15 else 10
    val animalKind: String
        get() = when {
            familiarMonsterId.contains("猫") -> "猫"
            familiarMonsterId.contains("蛇") -> "蛇"
            familiarMonsterId.contains("蛙") -> "蛙"
            familiarMonsterId.contains("蜘蛛") -> "蜘蛛"
            familiarMonsterId.contains("鳥") -> "鳥"
            else -> ""
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("familiarMonsterId", familiarMonsterId)
        put("customName", customName)
    }

    companion object {
        fun fromJson(obj: JSONObject?): CharacterFamiliarConfig {
            if (obj == null) return CharacterFamiliarConfig()
            return CharacterFamiliarConfig(
                enabled = obj.optBoolean("enabled", false),
                familiarMonsterId = obj.optString("familiarMonsterId", ""),
                customName = obj.optString("customName", "")
            )
        }
    }
}

// =============================================================================
// 2. 騎獣ステータス自動計算エンジン（適正レベル成長＋騎芸＋騎獣装備完全対応）
// =============================================================================

data class ComputedMountPart(
    val partName: String,
    val attackMethod: String,
    val hitBase: Int,
    val dmgBonus: Int,
    val evaBase: Int,
    val defPoint: Int,
    val maxHp: Int,
    val maxMp: Int,
    val critMod: Int = 0
)

data class ComputedMountSpecial(
    val name: String,
    val description: String,
    val unlocked: Boolean,
    val unlockNote: String
)

data class ComputedMountStats(
    val mount: MasterMount,
    val displayName: String,
    val categoryJa: String,
    val riderLv: Int,
    val effectiveLevel: Int,
    val isEligibleLevel: Boolean,
    val moveText: String,
    val vitResBase: Int,
    val mndResBase: Int,
    val maxActionsPerTurn: Int,
    val autonomousWhenDismounted: Boolean,
    val parts: List<ComputedMountPart>,
    val specials: List<ComputedMountSpecial>
)

object MountRuleCalculator {

    val MOUNT_ARMOR_BONUSES: Map<String, Int> = mapOf(
        "騎獣用の鎧（レザー）" to 2,
        "騎獣用の鎧（チェイン）" to 4,
        "騎獣用の鎧（プレート）" to 6
    )

    fun categoryJaFor(subCat: String): String = when (subCat) {
        "Magitech" -> "魔動機"
        "Mythical", "MythicalBeast" -> "幻獣"
        else -> "動物"
    }

    fun compute(
        sheet: CharacterSheet,
        mount: MasterMount,
        cfg: CharacterMountConfig = sheet.mountConfig,
        allArtsPoolNames: List<String>? = null
    ): ComputedMountStats {
        val riderLv = sheet.skillLevel("lvRid")
        val hasBeginnerSafe = mount.minLevel == 0 || mount.abilities.any { it.name.contains("初心者でも安全") }
        val eligible = hasBeginnerSafe || riderLv >= mount.minLevel
        val effLv = when {
            riderLv > 0 -> riderLv.coerceIn(mount.minLevel, mount.maxLevel)
            hasBeginnerSafe -> 0
            else -> mount.minLevel
        }
        val step = (effLv - mount.minLevel).coerceAtLeast(0)

        val learnedRideArts = (allArtsPoolNames ?: sheet.effectiveLearnedArts("騎芸")).toSet()
        val hitEvaArtBonus = when {
            "騎獣超強化" in learnedRideArts -> 2
            "騎獣強化" in learnedRideArts -> 1
            else -> 0
        }
        val hpArtBonus = when {
            "HP超強化" in learnedRideArts -> 10
            "HP強化" in learnedRideArts -> 5
            else -> 0
        }
        val hasSpecialUnlock1 = "特殊能力解放" in learnedRideArts
        val hasSpecialUnlock2 = "特殊能力完全解放" in learnedRideArts

        // パッシブ特殊能力（○硬い鱗 / ○防護点上昇 / ○飛行 / ○鋭い爪）
        var innateDefBonus = 0
        var innateFlightBonus = 0
        var sharpClawCrit = 0
        var innateTwoAttacks = false
        var autonomousNoRider = "遠隔指示" in learnedRideArts

        val specialsOut = mutableListOf<ComputedMountSpecial>()
        var trustRequiredLv = 0
        for (ab in mount.abilities) {
            if (ab.name.contains("信頼") || ab.name.contains("特殊能力解放")) {
                val m = Regex("レベル(\\d+)以上").find(ab.description)
                trustRequiredLv = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: mount.minLevel
            }
        }

        for (ab in mount.abilities) {
            val directUnlockReq = ab.description.contains("前提：【特殊能力解放】")
            val nonRiderFlightLost = hasBeginnerSafe && riderLv <= 0 && (ab.name.contains("飛行") || ab.name.contains("飛翔"))
            val requiresTrust = trustRequiredLv > 0 && mount.abilities.any {
                (it.name.contains("信頼") || it.name.contains("特殊能力解放")) && it.description.contains(ab.name)
            }
            val unlocked = when {
                nonRiderFlightLost -> false
                directUnlockReq -> riderLv >= mount.minLevel && (hasSpecialUnlock1 || hasSpecialUnlock2)
                !requiresTrust -> true
                else -> {
                    val artOk = if (trustRequiredLv >= 10) (hasSpecialUnlock2 || hasSpecialUnlock1) else hasSpecialUnlock1
                    riderLv >= trustRequiredLv && artOk
                }
            }
            val note = when {
                unlocked -> "使用可"
                nonRiderFlightLost -> "非ライダー搭乗時はLv0扱いのため喪失"
                directUnlockReq -> "要:ライダーLv${mount.minLevel}＋騎芸【特殊能力解放】"
                else -> "要:ライダーLv${trustRequiredLv.coerceAtLeast(5)}＋騎芸【特殊能力解放】"
            }
            specialsOut.add(ComputedMountSpecial(ab.name, ab.description, unlocked, note))

            if (unlocked) {
                if (ab.name.contains("硬い鱗") || ab.name.contains("防護点上昇")) innateDefBonus += 2
                if (ab.name.contains("竜の鱗")) innateDefBonus += 3
                if (ab.name.contains("飛行") || ab.name.contains("飛翔") || ab.name.contains("浮遊")) innateFlightBonus = 1
                if (ab.name.contains("鋭い爪")) sharpClawCrit = -1
                if (ab.name.contains("二回攻撃") || ab.name.contains("2回攻撃")) innateTwoAttacks = true
                if (ab.name.contains("騎乗者不要")) autonomousNoRider = true
            }
        }

        // 騎獣装備補正
        val armorDef = MOUNT_ARMOR_BONUSES[cfg.armorItemName] ?: 0
        val addons = cfg.addonItemNames.toSet()
        var addonDef = 0
        var addonHp = 0
        var addonEva = 0
        var addonMove = 0
        if ("騎獣用の盾" in addons) addonDef += 1
        if ("騎獣用増加装甲" in addons) addonDef += 2
        if ("側車" in addons) {
            addonHp += 20
            addonEva -= 2
            addonMove -= 10
        }
        if ("信頼の側車" in addons) {
            addonHp += 20
            addonMove -= 10
        }
        if ("蹄鉄" in addons && mount.name.contains("ホース")) addonMove += 1
        if ("騎獣用増加エンジン" in addons && mount.subCategory == "Magitech") addonMove += 5
        if (sheet.accessories.any { it.name.contains("黄金の拍車") }) addonMove += 5

        val exactRow = mount.levelRows[effLv]
        val computedParts = if (exactRow != null) {
            exactRow.parts.map { p ->
                var weaponAddonDmg = 0
                if ("角当て" in addons && p.attack.contains("角")) weaponAddonDmg += 1
                if ("爪" in addons && p.attack.contains("爪")) weaponAddonDmg += 2
                if ("牙" in addons && (p.attack.contains("噛") || p.attack.contains("牙"))) weaponAddonDmg += 2
                val noAttack = p.attack == "なし" || p.attack == "-"
                val cMod = if (!noAttack && sharpClawCrit < 0 && p.attack.contains("爪")) -1 else 0
                ComputedMountPart(
                    partName = p.partName,
                    attackMethod = p.attack,
                    hitBase = if (noAttack) 0 else (p.hit + hitEvaArtBonus + innateFlightBonus),
                    dmgBonus = if (noAttack) 0 else (p.dmgBonus + weaponAddonDmg),
                    evaBase = (p.eva + hitEvaArtBonus + innateFlightBonus + addonEva).coerceAtLeast(0),
                    defPoint = p.def + armorDef + addonDef + innateDefBonus,
                    maxHp = p.hp + hpArtBonus + addonHp,
                    maxMp = p.mp,
                    critMod = cMod
                )
            }
        } else {
            val baseHpScaled = mount.baseHp + step * 4 + hpArtBonus + addonHp
            val baseMpScaled = if (mount.baseMp > 0) mount.baseMp + step * 3 else 0
            val defStepBonus = step / 2
            val attackList = mount.attacks.ifEmpty {
                listOf(
                    com.example.sw25floating.data.MountAttackSpec(
                        name = "体当たり",
                        hitBase = 4,
                        dmgBonus = 2,
                        evaBase = 4,
                        defPoint = 2
                    )
                )
            }
            attackList.mapIndexed { idx, atk ->
                var weaponAddonDmg = 0
                if ("角当て" in addons && atk.name.contains("角")) weaponAddonDmg += 1
                if ("爪" in addons && atk.name.contains("爪")) weaponAddonDmg += 2
                if ("牙" in addons && (atk.name.contains("噛") || atk.name.contains("牙"))) weaponAddonDmg += 2
                val noAttack = atk.name == "なし" || atk.name == "-"
                val cMod = if (!noAttack && sharpClawCrit < 0 && atk.name.contains("爪")) -1 else 0
                ComputedMountPart(
                    partName = if (attackList.size == 1) "本体" else "${idx + 1}:${atk.name}",
                    attackMethod = atk.name,
                    hitBase = if (noAttack) 0 else (atk.hitBase + step + hitEvaArtBonus + innateFlightBonus),
                    dmgBonus = if (noAttack) 0 else (atk.dmgBonus + step + weaponAddonDmg),
                    evaBase = (atk.evaBase + step + hitEvaArtBonus + innateFlightBonus + addonEva).coerceAtLeast(0),
                    defPoint = atk.defPoint + defStepBonus + armorDef + addonDef + innateDefBonus,
                    maxHp = baseHpScaled,
                    maxMp = baseMpScaled,
                    critMod = cMod
                )
            }
        }

        val hasAnyOffensivePart = computedParts.any { it.attackMethod != "なし" && it.attackMethod != "-" }
        val maxActions = when {
            !hasAnyOffensivePart -> 0
            "八面六臂" in learnedRideArts -> computedParts.size.coerceAtLeast(1)
            "獅子奮迅" in learnedRideArts || innateTwoAttacks -> minOf(2, computedParts.size.coerceAtLeast(1))
            else -> 1
        }

        val moveSuffix = if (addonMove != 0) {
            val sign = if (addonMove > 0) "+$addonMove" else "$addonMove"
            "${mount.moveSpeed}($sign)"
        } else {
            mount.moveSpeed
        }

        val dispName = cfg.customName.trim().ifBlank { mount.name }
        return ComputedMountStats(
            mount = mount,
            displayName = dispName,
            categoryJa = categoryJaFor(mount.subCategory),
            riderLv = riderLv,
            effectiveLevel = effLv,
            isEligibleLevel = eligible,
            moveText = moveSuffix,
            vitResBase = exactRow?.vitRes ?: (mount.baseVitRes + step),
            mndResBase = exactRow?.mndRes ?: (mount.baseMndRes + step),
            maxActionsPerTurn = maxActions,
            autonomousWhenDismounted = autonomousNoRider || mount.subCategory != "Magitech",
            parts = computedParts,
            specials = specialsOut
        )
    }
}

// =============================================================================
// 3. クリエイト・ゴーレム＆強化アイテムルールカタログ
// =============================================================================

data class GolemMaterialInfo(
    val monsterId: String,
    val golemName: String,
    val level: Int,
    val sizeTier: String, // "小" | "中" | "大"
    val maxEnhanceSlots: Int,
    val materialName: String,
    val basePrice: Int,
    val superiorPrice: Int
) {
    val basicItemName: String get() = "${materialName}（基本）"
    val superiorItemName: String get() = "${materialName}（上級）"
}

data class GolemEnhanceSpec(
    val familyKey: String,
    val itemName: String,
    val sizeTier: String, // "小" | "中" | "大"
    val price: Int,
    val hitBonus: Int = 0,
    val hpBonus: Int = 0,
    val defBonus: Int = 0,
    val magicReduce: Int = 0,
    val moveBonus: Int = 0,
    val grantsCoverTier: Int = 0, // 1=かばうⅠ(1回), 2=かばうⅡ(3回)
    val extraCoverCount: Int = 0,
    val allOutDmgBonus: Int = 0, // 孔雀石の羽根: 渾身攻撃
    val chargeDmgBonus: Int = 0, // 尖晶石の角: チャージ
    val grantsFootwork: Boolean = false,
    val grantsBreathControl: Boolean = false,
    val grantsTailSwing: Boolean = false,
    val breathType: String = "", // "fire" | "lightning" | "ice"
    val breathBaseBonus: Int = 0,
    val summary: String = ""
)

data class ComputedGolemPart(
    val partName: String,
    val attackMethod: String,
    val hitBase: Int,
    val dmgBonus: Int,
    val evaBase: Int,
    val defPoint: Int,
    val maxHp: Int,
    val isCore: Boolean
)

data class ComputedGolemStats(
    val monster: MasterMonster,
    val info: GolemMaterialInfo,
    val displayName: String,
    val conjurerLv: Int,
    val isEligibleLevel: Boolean,
    val maxSlots: Int,
    val validEnhancements: List<GolemEnhanceSpec>,
    val vitResBase: Int,
    val mndResBase: Int,
    val magicReduce: Int,
    val hasCover: Boolean,
    val coverMaxCount: Int,
    val allOutDmgBonus: Int,
    val chargeDmgBonus: Int,
    val hasFootwork: Boolean,
    val hasBreathControl: Boolean,
    val hasTailSwing: Boolean,
    val breathSpecs: List<GolemEnhanceSpec>,
    val parts: List<ComputedGolemPart>
)

object GolemRuleCatalog {

    val GOLEM_MATERIALS: List<GolemMaterialInfo> = listOf(
        GolemMaterialInfo("mon_ゴーレム_lv2_オーク", "オーク", 2, "小", 2, "魔化された樫の枝", 50, 100),
        GolemMaterialInfo("mon_ゴーレム_lv2_オークハウンド", "オークハウンド", 2, "小", 2, "魔化された樫の枝", 50, 100),
        GolemMaterialInfo("mon_ゴーレム_lv3_ストローバード", "ストローバード", 3, "小", 2, "魔化された藁束", 100, 200),
        GolemMaterialInfo("mon_ゴーレム_lv3_ロームパペット", "ロームパペット", 3, "小", 2, "魔化された粘土", 200, 300),
        GolemMaterialInfo("mon_ゴーレム_lv4_ボーンアニマル", "ボーンアニマル", 4, "小", 2, "魔化された動物の骨", 300, 500),
        GolemMaterialInfo("mon_ゴーレム_lv4_フラービィゴーレム", "フラービィゴーレム", 4, "小", 2, "魔化された肉", 300, 500),
        GolemMaterialInfo("mon_ゴーレム_lv4_レザーフィッシュ", "レザーフィッシュ", 4, "小", 2, "魔化された革", 300, 500),
        GolemMaterialInfo("mon_ゴーレム_lv5_ストーンサーバント", "ストーンサーバント", 5, "中", 3, "魔化された石", 1000, 2000),
        GolemMaterialInfo("mon_ゴーレム_lv6_ブラスウィング", "ブラスウィング", 6, "中", 3, "魔化された真鍮", 1200, 2400),
        GolemMaterialInfo("mon_ゴーレム_lv7_スコリアフリッパー", "スコリアフリッパー", 7, "中", 3, "魔化された岩滓", 1500, 3000),
        GolemMaterialInfo("mon_ゴーレム_lv8_ロックゴーレム", "ロックゴーレム", 8, "中", 3, "魔化された岩", 2500, 5000),
        GolemMaterialInfo("mon_ゴーレム_lv9_ブロンズゴーレム", "ブロンズゴーレム", 9, "大", 3, "魔化された青銅", 4000, 10000),
        GolemMaterialInfo("mon_ゴーレム_lv10_ルチルラプター", "ルチルラプター", 10, "大", 3, "魔化された金紅石", 6000, 15000),
        GolemMaterialInfo("mon_ゴーレム_lv11_アイアンゴーレム", "アイアンゴーレム", 11, "大", 4, "魔化された鉄", 8000, 20000),
        GolemMaterialInfo("mon_ゴーレム_lv12_グラナイトシェル", "グラナイトシェル", 12, "大", 4, "魔化された花崗岩", 10000, 25000),
        GolemMaterialInfo("mon_ゴーレム_lv13_ドラコ・プラチニジウム", "ドラコ・プラチニジウム", 13, "大", 4, "魔化された白金合金", 15000, 50000)
    )

    val ENHANCE_ITEMS: List<GolemEnhanceSpec> = listOf(
        // モンストラスロア p.218〜219 完全準拠 全24系統
        GolemEnhanceSpec("cateye1", "猫目石の鋲（小）", "小", 200, summary = "▶2回攻撃(同一対象2回)"),
        GolemEnhanceSpec("cateye1", "猫目石の鋲（中）", "中", 800, summary = "▶2回攻撃(同一対象2回)"),
        GolemEnhanceSpec("cateye1", "猫目石の鋲（大）", "大", 4000, summary = "▶2回攻撃(同一対象2回)"),
        GolemEnhanceSpec("cateye2", "猫目石の金鋲（小）", "小", 200, summary = "▶2回攻撃＆双撃(要:猫目石の鋲)"),
        GolemEnhanceSpec("cateye2", "猫目石の金鋲（中）", "中", 800, summary = "▶2回攻撃＆双撃(要:猫目石の鋲)"),
        GolemEnhanceSpec("cateye2", "猫目石の金鋲（大）", "大", 4000, summary = "▶2回攻撃＆双撃(要:猫目石の鋲)"),

        GolemEnhanceSpec("tigereye1", "虎目石の鋲（小）", "小", 150, summary = "○連続攻撃(命中時もう1回)"),
        GolemEnhanceSpec("tigereye1", "虎目石の鋲（中）", "中", 600, summary = "○連続攻撃(命中時もう1回)"),
        GolemEnhanceSpec("tigereye1", "虎目石の鋲（大）", "大", 3000, summary = "○連続攻撃(命中時もう1回)"),
        GolemEnhanceSpec("tigereye2", "虎目石の金鋲（小）", "小", 300, summary = "○連続攻撃Ⅱ(要:虎目石の鋲)"),
        GolemEnhanceSpec("tigereye2", "虎目石の金鋲（中）", "中", 1200, summary = "○連続攻撃Ⅱ(要:虎目石の鋲)"),
        GolemEnhanceSpec("tigereye2", "虎目石の金鋲（大）", "大", 6000, summary = "○連続攻撃Ⅱ(要:虎目石の鋲)"),

        GolemEnhanceSpec("jet", "黒玉の印（小）", "小", 100, hitBonus = 2, summary = "○狙い打つ(命中+2/打撃-4)"),
        GolemEnhanceSpec("jet", "黒玉の印（中）", "中", 400, hitBonus = 2, summary = "○狙い打つ(命中+2/打撃-4)"),
        GolemEnhanceSpec("jet", "黒玉の印（大）", "大", 2000, hitBonus = 2, summary = "○狙い打つ(命中+2/打撃-4)"),

        GolemEnhanceSpec("sunstone", "太陽石の輝き（中）", "中", 1200, summary = "▶振りかぶる(次手番必中＆打撃上昇)"),
        GolemEnhanceSpec("sunstone", "太陽石の輝き（大）", "大", 6000, summary = "▶振りかぶる(次手番必中＆打撃上昇)"),

        GolemEnhanceSpec("amber", "琥珀の目（小）", "小", 500, hitBonus = 4, summary = "○究極の狙い(命中+4)"),
        GolemEnhanceSpec("amber", "琥珀の目（中）", "中", 2000, hitBonus = 4, summary = "○究極の狙い(命中+4)"),
        GolemEnhanceSpec("amber", "琥珀の目（大）", "大", 10000, hitBonus = 4, summary = "○究極の狙い(命中+4)"),

        GolemEnhanceSpec("obsidian", "黒曜石の盾（小）", "小", 150, grantsCoverTier = 1, summary = "○かばうⅠ(1回)"),
        GolemEnhanceSpec("obsidian", "黒曜石の盾（中）", "中", 600, grantsCoverTier = 2, summary = "○かばうⅡ(3回)"),
        GolemEnhanceSpec("obsidian", "黒曜石の盾（大）", "大", 3000, grantsCoverTier = 2, summary = "○かばうⅡ(3回)"),
        GolemEnhanceSpec("corundum", "鋼玉の守護（小）", "小", 100, defBonus = 1, extraCoverCount = 1, summary = "○ガーディアンⅠ(防護+1/かばう+1)"),
        GolemEnhanceSpec("corundum", "鋼玉の守護（中）", "中", 400, defBonus = 1, extraCoverCount = 1, summary = "○ガーディアンⅠ(防護+1/かばう+1)"),
        GolemEnhanceSpec("corundum", "鋼玉の守護（大）", "大", 2000, defBonus = 2, extraCoverCount = 2, summary = "○ガーディアンⅡ(防護+2/かばう+2)"),
        GolemEnhanceSpec("coral", "珊瑚の枝（小）", "小", 100, summary = "○ブロッキング(移動妨害強化)"),
        GolemEnhanceSpec("coral", "珊瑚の枝（中）", "中", 400, summary = "○ブロッキング(移動妨害強化)"),
        GolemEnhanceSpec("coral", "珊瑚の枝（大）", "大", 2000, summary = "○ブロッキング(移動妨害強化)"),

        GolemEnhanceSpec("garnet1", "柘榴石の活力（小）", "小", 200, hpBonus = 5, summary = "○HP強化(最大HP+5)"),
        GolemEnhanceSpec("garnet1", "柘榴石の活力（中）", "中", 800, hpBonus = 10, summary = "○HP強化(最大HP+10)"),
        GolemEnhanceSpec("garnet1", "柘榴石の活力（大）", "大", 4000, hpBonus = 15, summary = "○HP強化(最大HP+15)"),
        GolemEnhanceSpec("garnet2", "柘榴石の生命力（小）", "小", 300, hpBonus = 5, summary = "○HP超強化(最大HPさらに+5)"),
        GolemEnhanceSpec("garnet2", "柘榴石の生命力（中）", "中", 1200, hpBonus = 10, summary = "○HP超強化(最大HPさらに+10)"),
        GolemEnhanceSpec("garnet2", "柘榴石の生命力（大）", "大", 6000, hpBonus = 15, summary = "○HP超強化(最大HPさらに+15)"),
        GolemEnhanceSpec("legacy_life", "生命の石", "全", 2000, hpBonus = 10, summary = "最大HP+10"),

        GolemEnhanceSpec("onyx", "縞瑪瑙の揺らぎ（小）", "小", 200, magicReduce = 3, summary = "○マナブロック(被魔法D-3)"),
        GolemEnhanceSpec("onyx", "縞瑪瑙の揺らぎ（中）", "中", 600, magicReduce = 3, summary = "○マナブロック(被魔法D-3)"),
        GolemEnhanceSpec("onyx", "縞瑪瑙の揺らぎ（大）", "大", 3000, magicReduce = 3, summary = "○マナブロック(被魔法D-3)"),
        GolemEnhanceSpec("malachite", "孔雀石の羽根（小）", "小", 150, allOutDmgBonus = 8, summary = "○渾身攻撃(打撃+8/回避-3)"),
        GolemEnhanceSpec("malachite", "孔雀石の羽根（中）", "中", 600, allOutDmgBonus = 8, summary = "○渾身攻撃(打撃+8/回避-3)"),
        GolemEnhanceSpec("malachite", "孔雀石の羽根（大）", "大", 3000, allOutDmgBonus = 8, summary = "○渾身攻撃(打撃+8/回避-3)"),
        GolemEnhanceSpec("hematite", "血肉の赤鉄（小）", "小", 100, moveBonus = 5, summary = "○移動力強化(移動速度+5m)"),
        GolemEnhanceSpec("hematite", "血肉の赤鉄（中）", "中", 400, moveBonus = 5, summary = "○移動力強化(移動速度+5m)"),
        GolemEnhanceSpec("hematite", "血肉の赤鉄（大）", "大", 2000, moveBonus = 5, summary = "○移動力強化(移動速度+5m)"),
        GolemEnhanceSpec("pyrite", "石火の黄鉄（小）", "小", 300, grantsFootwork = true, summary = "○高速反応(《足さばき》)"),
        GolemEnhanceSpec("pyrite", "石火の黄鉄（中）", "中", 800, grantsFootwork = true, summary = "○高速反応(《足さばき》)"),
        GolemEnhanceSpec("pyrite", "石火の黄鉄（大）", "大", 4000, grantsFootwork = true, summary = "○高速反応(《足さばき》)"),
        GolemEnhanceSpec("spinel", "尖晶石の角（小）", "小", 150, chargeDmgBonus = 3, summary = "▶チャージ(移動攻撃D+3)"),
        GolemEnhanceSpec("spinel", "尖晶石の角（中）", "中", 600, chargeDmgBonus = 4, summary = "▶チャージ(移動攻撃D+4)"),
        GolemEnhanceSpec("spinel", "尖晶石の角（大）", "大", 3000, chargeDmgBonus = 6, summary = "▶チャージ(移動攻撃D+6)"),
        GolemEnhanceSpec("lapis1", "瑠璃の錘（小）", "小", 200, grantsTailSwing = true, summary = "▶テイルスイングⅠ(3体/命中-1)"),
        GolemEnhanceSpec("lapis1", "瑠璃の錘（中）", "中", 800, grantsTailSwing = true, summary = "▶テイルスイングⅠ(3体/命中-1)"),
        GolemEnhanceSpec("lapis1", "瑠璃の錘（大）", "大", 4000, grantsTailSwing = true, summary = "▶テイルスイングⅠ(3体/命中-1)"),
        GolemEnhanceSpec("lapis2", "玻璃の増錘（小）", "小", 300, grantsTailSwing = true, summary = "▶テイルスイングⅡ(5体/要:瑠璃の錘)"),
        GolemEnhanceSpec("lapis2", "玻璃の増錘（中）", "中", 1200, grantsTailSwing = true, summary = "▶テイルスイングⅡ(5体/要:瑠璃の錘)"),
        GolemEnhanceSpec("lapis2", "玻璃の増錘（大）", "大", 6000, grantsTailSwing = true, summary = "▶テイルスイングⅡ(5体/要:瑠璃の錘)"),

        GolemEnhanceSpec("ruby", "紅蓮の紅玉（中）", "中", 1600, breathType = "fire", breathBaseBonus = 6, summary = "▶火炎のブレス(2d+6炎範囲)"),
        GolemEnhanceSpec("ruby", "紅蓮の紅玉（大）", "大", 8000, breathType = "fire", breathBaseBonus = 10, summary = "▶火炎のブレス(2d+10炎範囲)"),
        GolemEnhanceSpec("amethyst", "紫電の紫水晶（小）", "小", 600, breathType = "lightning", breathBaseBonus = 3, summary = "▶電撃(2d+3雷遠隔)"),
        GolemEnhanceSpec("amethyst", "紫電の紫水晶（中）", "中", 1600, breathType = "lightning", breathBaseBonus = 6, summary = "▶電光(2d+6雷遠隔)"),
        GolemEnhanceSpec("amethyst", "紫電の紫水晶（大）", "大", 8000, breathType = "lightning", breathBaseBonus = 10, summary = "▶電光(2d+10雷貫通)"),
        GolemEnhanceSpec("sapphire", "青蓮の青玉（小）", "小", 600, breathType = "ice", breathBaseBonus = 4, summary = "▶氷鉄岩(2d+4水・氷)"),
        GolemEnhanceSpec("sapphire", "青蓮の青玉（中）", "中", 1600, breathType = "ice", breathBaseBonus = 8, summary = "▶氷雪のブレス(2d+8水・氷)"),
        GolemEnhanceSpec("sapphire", "青蓮の青玉（大）", "大", 8000, breathType = "ice", breathBaseBonus = 12, summary = "▶氷雪のブレス(2d+12氷範囲)"),
        GolemEnhanceSpec("calcite", "方解石の複眼（中）", "中", 800, grantsBreathControl = true, summary = "○ブレス制御(味方誤射なし)"),
        GolemEnhanceSpec("calcite", "方解石の複眼（大）", "大", 4000, grantsBreathControl = true, summary = "○ブレス制御(味方誤射なし)"),

        GolemEnhanceSpec("cordierite", "異方の菫青石（小）", "小", 150, summary = "○水中特化(水中ペナ無効/地上-2)"),
        GolemEnhanceSpec("cordierite", "異方の菫青石（中）", "中", 600, summary = "○水中特化(水中ペナ無効/地上-2)"),
        GolemEnhanceSpec("moonstone", "月長石の安らぎ（小）", "小", 250, summary = "弱点を「なし」に変更・［○＊に弱い］除去"),
        GolemEnhanceSpec("moonstone", "月長石の安らぎ（中）", "中", 1000, summary = "弱点を「なし」に変更・［○＊に弱い］除去"),
        GolemEnhanceSpec("moonstone", "月長石の安らぎ（大）", "大", 5000, summary = "弱点を「なし」に変更・［○＊に弱い］除去"),
        GolemEnhanceSpec("quartz", "石英の途絶（中）", "中", 1000, summary = "○属性耐性(選択1属性半減＆副次無効)"),
        GolemEnhanceSpec("quartz", "石英の途絶（大）", "大", 5000, summary = "○属性耐性(選択1属性半減＆副次無効)")
    )

    fun materialInfoFor(monsterIdOrName: String): GolemMaterialInfo? =
        GOLEM_MATERIALS.firstOrNull { it.monsterId == monsterIdOrName || it.golemName == monsterIdOrName }

    fun enhanceItemsForSize(sizeTier: String): List<GolemEnhanceSpec> =
        ENHANCE_ITEMS.filter { it.sizeTier == sizeTier || it.sizeTier == "全" }

    fun compute(
        sheet: CharacterSheet,
        monster: MasterMonster,
        cfg: CharacterGolemConfig = sheet.golemConfig
    ): ComputedGolemStats {
        val info = materialInfoFor(monster.id)
            ?: GolemMaterialInfo(monster.id, monster.name, monster.level, if (monster.level <= 4) "小" else if (monster.level <= 8) "中" else "大", 3, "魔化された素材", 500, 1000)
        val conLv = sheet.skillLevel("lvCon")
        val eligible = conLv >= 3 && conLv >= monster.level
        val maxSlots = if (cfg.useSuperiorMaterial) info.maxEnhanceSlots else 0

        val usedFamilies = mutableSetOf<String>()
        val validEnh = mutableListOf<GolemEnhanceSpec>()
        for (itemName in cfg.enhanceItems) {
            if (validEnh.size >= maxSlots) break
            val spec = ENHANCE_ITEMS.firstOrNull { it.itemName == itemName } ?: continue
            if (spec.sizeTier != "全" && spec.sizeTier != info.sizeTier) continue
            if (!usedFamilies.add(spec.familyKey)) continue
            validEnh.add(spec)
        }

        val hasControlBracelet = sheet.accessories.any { it.name.contains("操りの腕輪") }
        val braceletBonus = if (hasControlBracelet) 1 else 0
        val flightBonus = if (monster.abilities.any { it.name.contains("飛翔Ⅱ") }) 2
        else if (monster.abilities.any { it.name.contains("飛行") || it.name.contains("飛翔") }) 1 else 0

        val hitAdd = validEnh.sumOf { it.hitBonus } + braceletBonus + flightBonus
        val evaAdd = braceletBonus + flightBonus
        val hpAdd = validEnh.sumOf { it.hpBonus }
        val defAdd = validEnh.sumOf { it.defBonus }
        val magRed = validEnh.sumOf { it.magicReduce }
        val coverTier = validEnh.maxOfOrNull { it.grantsCoverTier } ?: 0
        val extraCov = validEnh.sumOf { it.extraCoverCount }
        val coverCount = when (coverTier) {
            2 -> 3 + extraCov
            1 -> 1 + extraCov
            else -> if (extraCov > 0) 1 + extraCov else 0
        }

        val rawParts = monster.parts.ifEmpty {
            listOf(
                com.example.sw25floating.data.MasterMonsterPart(
                    name = "本体", partCount = 1, attack = "腕", hitBase = 4, hitFixed = 11,
                    dmg = "2d", evaBase = 2, evaFixed = 9, def = 2, hp = 18, mp = 0, isCore = true
                )
            )
        }

        val expandedParts = mutableListOf<ComputedGolemPart>()
        for (mp in rawParts) {
            val cnt = mp.partCount.coerceAtLeast(1)
            val dmgFlat = Regex("2d([+-]\\d+)?", RegexOption.IGNORE_CASE)
                .find(mp.dmg ?: "2d")?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            for (idx in 1..cnt) {
                val pName = if (cnt > 1) "${mp.name}$idx" else mp.name
                expandedParts.add(
                    ComputedGolemPart(
                        partName = pName,
                        attackMethod = mp.attack.ifBlank { mp.name },
                        hitBase = (mp.hitBase ?: 4) + hitAdd,
                        dmgBonus = dmgFlat,
                        evaBase = (mp.evaBase ?: 2) + evaAdd,
                        defPoint = mp.def + defAdd,
                        maxHp = (mp.hp ?: 20) + hpAdd,
                        isCore = mp.isCore || rawParts.size == 1
                    )
                )
            }
        }

        return ComputedGolemStats(
            monster = monster,
            info = info,
            displayName = cfg.customName.trim().ifBlank { monster.name },
            conjurerLv = conLv,
            isEligibleLevel = eligible,
            maxSlots = maxSlots,
            validEnhancements = validEnh,
            vitResBase = monster.vitResBase ?: (monster.level + 2),
            mndResBase = monster.mndResBase ?: (monster.level + 2),
            magicReduce = magRed,
            hasCover = coverCount > 0,
            coverMaxCount = coverCount,
            allOutDmgBonus = validEnh.maxOfOrNull { it.allOutDmgBonus } ?: 0,
            chargeDmgBonus = validEnh.maxOfOrNull { it.chargeDmgBonus } ?: 0,
            hasFootwork = validEnh.any { it.grantsFootwork },
            hasBreathControl = validEnh.any { it.grantsBreathControl },
            hasTailSwing = validEnh.any { it.grantsTailSwing },
            breathSpecs = validEnh.filter { it.breathType.isNotBlank() },
            parts = expandedParts
        )
    }
}

// =============================================================================
// 3B. メイガスアーツ p.77【クリエイト・アンデッド】全9種 ＆ p.160-161 バード用ペット管理
// =============================================================================

data class CharacterUndeadConfig(
    val enabled: Boolean = false,
    val undeadMonsterId: String = "",
    val customName: String = "",
    val usedSubstituteItem: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("undeadMonsterId", undeadMonsterId)
        put("customName", customName)
        put("usedSubstituteItem", usedSubstituteItem)
    }

    companion object {
        fun fromJson(obj: JSONObject?): CharacterUndeadConfig {
            if (obj == null) return CharacterUndeadConfig()
            return CharacterUndeadConfig(
                enabled = obj.optBoolean("enabled", false),
                undeadMonsterId = obj.optString("undeadMonsterId", ""),
                customName = obj.optString("customName", ""),
                usedSubstituteItem = obj.optBoolean("usedSubstituteItem", false)
            )
        }
    }
}

data class UndeadCreationSpec(
    val reqConjurerLv: Int,
    val mpCost: Int,
    val monsterId: String,
    val undeadName: String,
    val monsterLv: Int,
    val materialDesc: String,
    val optionalItemName: String? = null,
    val optionalItemPrice: Int = 0
)

object UndeadRuleCatalog {
    // メイガスアーツ p.77【クリエイト・アンデッド】作製表（全9種完全収録）
    val UNDEAD_SPECS: List<UndeadCreationSpec> = listOf(
        UndeadCreationSpec(3, 4, "mon_アンデッド_lv1_スケルトン", "スケルトン", 1, "白骨化した死体", "魔力を帯びた骨", 500),
        UndeadCreationSpec(4, 8, "mon_アンデッド_lv2_ゾンビ", "ゾンビ", 2, "死体"),
        UndeadCreationSpec(5, 12, "mon_アンデッド_lv3_ドライコープス", "ドライコープス", 3, "死体"),
        UndeadCreationSpec(6, 16, "mon_アンデッド_lv4_スケルトンアーチャー", "スケルトンアーチャー", 4, "白骨化した死体", "魔力を帯びた骨", 500),
        UndeadCreationSpec(7, 20, "mon_アンデッド_lv5_スケルトンソルジャー", "スケルトンソルジャー", 5, "白骨化した死体", "魔力を帯びた骨", 500),
        UndeadCreationSpec(8, 24, "mon_アンデッド_lv6_スケルトンヘビーアーチャー", "スケルトンヘビーアーチャー", 6, "白骨化した死体", "魔力を帯びた骨", 500),
        UndeadCreationSpec(9, 28, "mon_アンデッド_lv7_スケルトンガーディアン", "スケルトンガーディアン", 7, "白骨化した死体", "魔力を帯びた骨", 500),
        UndeadCreationSpec(11, 36, "mon_アンデッド_lv9_マミー", "マミー", 9, "防腐処理された死体（材料費600G必須）", "防腐処理用の材料（マミー用）", 600),
        UndeadCreationSpec(13, 44, "mon_アンデッド_lv11_ロトンビースト", "ロトンビースト", 11, "幻獣の死体")
    )

    fun specFor(monsterIdOrName: String): UndeadCreationSpec? =
        UNDEAD_SPECS.firstOrNull { it.monsterId == monsterIdOrName || it.undeadName == monsterIdOrName }
}

object BardPetRuleCatalog {
    val PET_KINDS = listOf("小鳥", "蛙", "虫")
    const val MIN_PET_PRICE = 100

    fun maxPetSlots(bardLv: Int): Int = when {
        bardLv >= 7 -> 3
        bardLv >= 5 -> 2
        bardLv >= 3 -> 1
        else -> 0
    }
}

// =============================================================================
// 4. フェローシステム（1d6行動表・PCからのワンタップ生成・サンプルフェロー群・永続管理）
// =============================================================================

data class FellowActionOption(
    val title: String,
    val dialogue: String = "",
    val actionKind: String = "phys_melee",
    // "phys_melee" | "phys_ranged" | "mag_attack_single" | "mag_attack_area" |
    // "heal_single" | "heal_area" | "buff_party" | "debuff_enemy" | "cover_ally"
    val achieveVal: Int = 11,
    val k: Int = 10,
    val crit: Int = 10,
    val bonusVal: Int = 4,
    val fixedVal: Int = 0, // >0 の場合は威力表ではなく固定値ダメージ／固定値回復
    val element: String = "",
    val resistType: String = "eva", // "eva" | "mnd_half" | "vit_half" | "mnd_neg" | "vit_neg" | "none"
    val buffKey: String = "", // "protection" | "field_protection" | "enchant_weapon" | "sacred_weapon" | "fanaticism" | "bless" | "koho_attack" | "koho_defense" | "barkmail" | "morale"
    val costNote: String = "なし"
) {
    fun summaryText(): String {
        return when (actionKind) {
            "phys_melee" -> {
                val dmgStr = if (fixedVal > 0) "固定${fixedVal}点" else "k$k@$crit+$bonusVal"
                "近接(達成$achieveVal / $dmgStr)"
            }
            "phys_ranged" -> {
                val dmgStr = if (fixedVal > 0) "固定${fixedVal}点" else "k$k@$crit+$bonusVal"
                "射撃(達成$achieveVal / $dmgStr)"
            }
            "mag_attack_single" -> "単体魔法(達成$achieveVal / k$k@$crit+$bonusVal ${element.ifBlank { "魔法" }})"
            "mag_attack_area" -> "範囲魔法(達成$achieveVal / k$k@$crit+$bonusVal ${element.ifBlank { "魔法" }})"
            "heal_single" -> {
                val hStr = if (fixedVal > 0) "固定${fixedVal}点" else "k$k+$bonusVal(Cなし)"
                "単体HP回復($hStr)"
            }
            "heal_area" -> {
                val hStr = if (fixedVal > 0) "固定${fixedVal}点" else "k$k+$bonusVal(Cなし)"
                "範囲HP回復($hStr)"
            }
            "buff_party" -> "味方支援(${title})"
            "debuff_enemy" -> "敵弱体(達成$achieveVal)"
            "cover_ally" -> "《かばう》(味方1人への攻撃1回を無効化)"
            else -> title
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("dialogue", dialogue)
        put("actionKind", actionKind)
        put("achieveVal", achieveVal)
        put("k", k)
        put("crit", crit)
        put("bonusVal", bonusVal)
        put("fixedVal", fixedVal)
        put("element", element)
        put("resistType", resistType)
        put("buffKey", buffKey)
        put("costNote", costNote)
    }

    companion object {
        fun fromJson(obj: JSONObject): FellowActionOption = FellowActionOption(
            title = obj.optString("title", "通常攻撃"),
            dialogue = obj.optString("dialogue", ""),
            actionKind = obj.optString("actionKind", "phys_melee"),
            achieveVal = obj.optInt("achieveVal", 11),
            k = obj.optInt("k", 10),
            crit = obj.optInt("crit", 10),
            bonusVal = obj.optInt("bonusVal", 4),
            fixedVal = obj.optInt("fixedVal", 0),
            element = obj.optString("element", ""),
            resistType = obj.optString("resistType", "eva"),
            buffKey = obj.optString("buffKey", ""),
            costNote = obj.optString("costNote", "なし")
        )
    }
}

data class FellowActionRow(
    val rollRange: String, // "1〜2" | "3〜4" | "5" | "6"
    val assumedRoll: Int,  // 7 | 8 | 9 | 10
    val options: List<FellowActionOption>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rollRange", rollRange)
        put("assumedRoll", assumedRoll)
        put("options", JSONArray().apply { options.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): FellowActionRow {
            val opts = mutableListOf<FellowActionOption>()
            obj.optJSONArray("options")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { opts.add(FellowActionOption.fromJson(it)) }
                }
            }
            return FellowActionRow(
                rollRange = obj.optString("rollRange", "1〜2"),
                assumedRoll = obj.optInt("assumedRoll", 7),
                options = opts.ifEmpty { listOf(FellowActionOption("待機・援護")) }
            )
        }
    }
}

data class FellowProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val level: Int,
    val race: String,
    val skillsSummary: String,
    val inParty: Boolean = true,
    val wantsReward: Boolean = false, // 報酬・戦利品分配を希望するか（ルールブックⅠ p.262）
    val preferFrontline: Boolean = true,
    val sourceCharId: String = "",
    val bioNote: String = "",
    val rows: List<FellowActionRow>
) {
    fun rowFor1d6(d6: Int): FellowActionRow = when (d6) {
        1, 2 -> rows.getOrElse(0) { defaultRow("1〜2", 7) }
        3, 4 -> rows.getOrElse(1) { defaultRow("3〜4", 8) }
        5 -> rows.getOrElse(2) { defaultRow("5", 9) }
        else -> rows.getOrElse(3) { defaultRow("6", 10) }
    }

    private fun defaultRow(range: String, assumed: Int): FellowActionRow =
        FellowActionRow(range, assumed, listOf(FellowActionOption("援護攻撃", achieveVal = level + 2 + assumed)))

    fun compactTablePreview(): String =
        rows.joinToString("\n") { r ->
            val joinedOpts = r.options.joinToString(" ／ ") { "${it.title}[${it.summaryText()}]" }
            "🎲[${r.rollRange}(出目${r.assumedRoll})] $joinedOpts"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("level", level)
        put("race", race)
        put("skillsSummary", skillsSummary)
        put("inParty", inParty)
        put("wantsReward", wantsReward)
        put("preferFrontline", preferFrontline)
        put("sourceCharId", sourceCharId)
        put("bioNote", bioNote)
        put("rows", JSONArray().apply { rows.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): FellowProfile {
            val rowList = mutableListOf<FellowActionRow>()
            obj.optJSONArray("rows")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { rowList.add(FellowActionRow.fromJson(it)) }
                }
            }
            return FellowProfile(
                id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                name = obj.optString("name", "名無しのフェロー"),
                level = obj.optInt("level", 2).coerceAtLeast(1),
                race = obj.optString("race", "人間"),
                skillsSummary = obj.optString("skillsSummary", ""),
                inParty = obj.optBoolean("inParty", true),
                wantsReward = obj.optBoolean("wantsReward", false),
                preferFrontline = obj.optBoolean("preferFrontline", true),
                sourceCharId = obj.optString("sourceCharId", ""),
                bioNote = obj.optString("bioNote", ""),
                rows = rowList
            )
        }
    }
}

object FellowRepository {
    private const val KV_KEY = "fellows_v1"

    fun loadAll(context: Context): List<FellowProfile> {
        val raw = Sw25Database.getInstance(context).getKv(KV_KEY, "")
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<FellowProfile>(arr.length())
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { list.add(FellowProfile.fromJson(it)) }
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadPartyFellows(context: Context): List<FellowProfile> =
        loadAll(context).filter { it.inParty }

    fun saveAll(context: Context, list: List<FellowProfile>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        Sw25Database.getInstance(context).setKv(KV_KEY, arr.toString())
    }

    fun upsert(context: Context, profile: FellowProfile) {
        val cur = loadAll(context).toMutableList()
        val idx = cur.indexOfFirst { it.id == profile.id }
        if (idx >= 0) cur[idx] = profile else cur.add(0, profile)
        saveAll(context, cur)
    }

    fun setPartyMembership(context: Context, id: String, inParty: Boolean) {
        val cur = loadAll(context).map { if (it.id == id) it.copy(inParty = inParty) else it }
        saveAll(context, cur)
    }

    fun delete(context: Context, id: String) {
        val cur = loadAll(context).filterNot { it.id == id }
        saveAll(context, cur)
    }
}

object FellowGenerator {

    /**
     * 任意の CharacterSheet から公式ルール（想定出目 1〜2=7, 3〜4=8, 5=9, 6=10）準拠のフェローデータを自動生成
     */
    fun fromCharacterSheet(sheet: CharacterSheet): FellowProfile {
        val lv = sheet.adventurerLevel().coerceAtLeast(1)
        val feats = sheet.allFeatNamesCombined()
        val hasCover = feats.contains("かばう")
        val hasFullAtk = feats.contains("全力攻撃")
        val hasMultiSpell = feats.contains("魔法拡大")

        val mainW = sheet.weapons.firstOrNull { it.name.isNotBlank() }
        val isRangedWeapon = mainW != null && (
            mainW.category.contains("ボウ") || mainW.category.contains("クロスボウ") ||
                mainW.category.contains("ガン") || mainW.category.contains("投擲")
            )
        val wName = mainW?.name?.ifBlank { "武器" } ?: "素手"
        val wHitBase = if (mainW != null) sheet.calcWeaponHit(mainW) else (lv + sheet.dexB())
        val wK = if (mainW != null) sheet.calcWeaponEffectiveK(mainW) else 0
        val wC = if (mainW != null) sheet.calcWeaponEffectiveCrit(mainW) else 12
        val wDb = if (mainW != null) sheet.calcWeaponDb(mainW) else sheet.strB()

        val pri = sheet.skillLevel("lvPri")
        val sor = sheet.skillLevel("lvSor")
        val con = sheet.skillLevel("lvCon")
        val fai = sheet.skillLevel("lvFai")
        val dru = sheet.skillLevel("lvDru")
        val mag = sheet.skillLevel("lvMag")
        val dem = sheet.skillLevel("lvDem")
        val war = sheet.skillLevel("lvWar")
        val bar = sheet.skillLevel("lvBar")
        val alc = sheet.skillLevel("lvAlc")

        val bestMagKey = CharacterSheet.MAGIC_SKILL_KEYS.maxByOrNull { sheet.skillLevel(it) } ?: "lvSor"
        val bestMagLv = sheet.skillLevel(bestMagKey)
        val bestMagPwr = if (bestMagLv > 0) sheet.magicPower(bestMagKey) else 0

        fun buildWeaponOption(assumed: Int, extraDmg: Int = 0, labelSuffix: String = "", line: String = ""): FellowActionOption {
            val isGun = mainW?.category?.contains("ガン") == true
            return if (isGun && mag > 0) {
                val gunPwr = sheet.magicPower("lvMag")
                val bulletK = if (mag >= 4) 30 else 20
                FellowActionOption(
                    title = "〈$wName〉弾丸射撃$labelSuffix",
                    dialogue = line.ifBlank { "「狙い撃つ！」" },
                    actionKind = "phys_ranged",
                    achieveVal = wHitBase + assumed,
                    k = bulletK,
                    crit = wC,
                    bonusVal = gunPwr + extraDmg,
                    costNote = "MP1・弾丸1"
                )
            } else {
                FellowActionOption(
                    title = "〈$wName〉攻撃$labelSuffix",
                    dialogue = line.ifBlank { if (isRangedWeapon) "「後方から援護する！」" else "「斬り込む！」" },
                    actionKind = if (isRangedWeapon) "phys_ranged" else "phys_melee",
                    achieveVal = wHitBase + assumed,
                    k = wK,
                    crit = wC,
                    bonusVal = wDb + extraDmg,
                    costNote = if (isRangedWeapon) "矢弾1" else "なし"
                )
            }
        }

        // 出目 1〜2（想定出目 7）：基本行動 ＋ 補助/支援択
        val row1Opts = mutableListOf<FellowActionOption>()
        when {
            bestMagLv > 0 && !sheet.isFrontlinePreferred() -> {
                when {
                    pri > 0 -> {
                        row1Opts.add(
                            FellowActionOption(
                                title = "神聖魔法【フィールド・プロテクション】",
                                dialogue = "「みんなに護りの祝福を！」",
                                actionKind = "buff_party",
                                achieveVal = bestMagPwr + 7,
                                buffKey = "field_protection",
                                costNote = "MP2"
                            )
                        )
                        row1Opts.add(
                            FellowActionOption(
                                title = "神聖魔法【キュア・ウーンズ】",
                                dialogue = "「手当てします！」",
                                actionKind = "heal_single",
                                achieveVal = sheet.magicPower("lvPri") + 7,
                                k = if (pri >= 5) 30 else 10,
                                crit = 13,
                                bonusVal = sheet.magicPower("lvPri"),
                                resistType = "none",
                                costNote = if (pri >= 5) "MP5" else "MP3"
                            )
                        )
                    }
                    con > 0 -> {
                        row1Opts.add(
                            FellowActionOption(
                                title = "操霊魔法【エンチャント・ウェポン】",
                                dialogue = "「武器に魔力を宿すよ！」",
                                actionKind = "buff_party",
                                achieveVal = sheet.magicPower("lvCon") + 7,
                                buffKey = "enchant_weapon",
                                costNote = "MP2"
                            )
                        )
                        row1Opts.add(
                            FellowActionOption(
                                title = "操霊魔法【プロテクション】",
                                dialogue = "「障壁を展開する！」",
                                actionKind = "buff_party",
                                achieveVal = sheet.magicPower("lvCon") + 7,
                                buffKey = "protection",
                                costNote = "MP1"
                            )
                        )
                    }
                    sor > 0 || fai > 0 || dru > 0 || dem > 0 -> {
                        val atkTitle = when {
                            fai > 0 -> "妖精魔法【フェアリー・ウィッシュ/属性矢】"
                            dru > 0 -> "森羅魔法【ウルフバイト】"
                            dem > 0 -> "召異魔法【デモンズブレード】"
                            else -> "真語魔法【エネルギー・ボルト】"
                        }
                        row1Opts.add(
                            FellowActionOption(
                                title = atkTitle,
                                dialogue = "「魔力を放つ！」",
                                actionKind = "mag_attack_single",
                                achieveVal = bestMagPwr + 7,
                                k = if (bestMagLv >= 4) 20 else 10,
                                crit = 10,
                                bonusVal = bestMagPwr,
                                element = if (fai > 0) "炎" else "純エネルギー",
                                resistType = "mnd_half",
                                costNote = "MP5"
                            )
                        )
                    }
                    else -> row1Opts.add(buildWeaponOption(7))
                }
            }
            else -> {
                row1Opts.add(buildWeaponOption(7))
                if (war > 0) {
                    row1Opts.add(
                        FellowActionOption(
                            title = "鼓咆【攻撃陣形】援護",
                            dialogue = "「陣形を整えよ、攻勢に出る！」",
                            actionKind = "buff_party",
                            achieveVal = 7,
                            buffKey = "koho_attack",
                            costNote = "なし"
                        )
                    )
                } else if (alc > 0) {
                    row1Opts.add(
                        FellowActionOption(
                            title = "賦術【バークメイル】援護",
                            dialogue = "「樹皮の鎧を展開する！」",
                            actionKind = "buff_party",
                            achieveVal = 7,
                            buffKey = "barkmail",
                            costNote = "緑B×1"
                        )
                    )
                }
            }
        }

        // 出目 3〜4（想定出目 8）：主力攻撃 または 回復
        val row2Opts = mutableListOf<FellowActionOption>()
        if (pri > 0 || fai >= 2 || dru >= 2 || con >= 2) {
            val healPwr = when {
                pri > 0 -> sheet.magicPower("lvPri")
                fai >= 2 -> sheet.magicPower("lvFai")
                dru >= 2 -> sheet.magicPower("lvDru")
                else -> sheet.magicPower("lvCon")
            }
            val healTitle = when {
                pri >= 5 -> "神聖魔法【キュア・ハート】"
                pri > 0 -> "神聖魔法【キュア・ウーンズ】"
                con >= 2 && pri == 0 -> "操霊魔法【アース・ヒール】"
                else -> "回復魔法援護"
            }
            row2Opts.add(
                FellowActionOption(
                    title = healTitle,
                    dialogue = "「傷を癒やします、下がらないで！」",
                    actionKind = "heal_single",
                    achieveVal = healPwr + 8,
                    k = if (pri >= 5) 30 else if (pri > 0) 10 else 0,
                    crit = 13,
                    bonusVal = healPwr,
                    resistType = "none",
                    costNote = "MP3"
                )
            )
        }
        if (sor > 0 || fai > 0) {
            val pwr = if (sor >= fai) sheet.magicPower("lvSor") else sheet.magicPower("lvFai")
            row2Opts.add(
                FellowActionOption(
                    title = if (sor >= 3) "真語魔法【ライトニング/スパーク】" else "真語魔法【エネルギー・ボルト】",
                    dialogue = "「まとめて撃ち抜く！」",
                    actionKind = if (sor >= 2 || hasMultiSpell) "mag_attack_area" else "mag_attack_single",
                    achieveVal = pwr + 8,
                    k = if (sor >= 4) 20 else if (sor >= 2) 0 else 10,
                    crit = 10,
                    bonusVal = pwr,
                    element = if (sor >= 2) "雷" else "純エネルギー",
                    resistType = "mnd_half",
                    costNote = "MP6"
                )
            )
        } else {
            row2Opts.add(buildWeaponOption(8, line = "「逃がさない！」"))
        }

        // 出目 5（想定出目 9）：特技・かばう・上位支援
        val row3Opts = mutableListOf<FellowActionOption>()
        if (hasCover) {
            row3Opts.add(
                FellowActionOption(
                    title = "《かばう》守護行動",
                    dialogue = "「ここは私が引き受ける！」",
                    actionKind = "cover_ally",
                    achieveVal = 9,
                    costNote = "なし"
                )
            )
        }
        when {
            pri >= 2 -> row3Opts.add(
                FellowActionOption(
                    title = "神聖魔法【セイクリッド・ウェポン】",
                    dialogue = "「聖なる刃の加護を！」",
                    actionKind = "buff_party",
                    achieveVal = sheet.magicPower("lvPri") + 9,
                    buffKey = "sacred_weapon",
                    costNote = "MP3"
                )
            )
            con >= 3 -> row3Opts.add(
                FellowActionOption(
                    title = "操霊魔法【ファナティシズム】",
                    dialogue = "「闘志を高めるぞ！」",
                    actionKind = "buff_party",
                    achieveVal = sheet.magicPower("lvCon") + 9,
                    buffKey = "fanaticism",
                    costNote = "MP3"
                )
            )
            bar > 0 -> row3Opts.add(
                FellowActionOption(
                    title = "呪歌【モラル】演奏",
                    dialogue = "「勇気の旋律を聴いて！」",
                    actionKind = "buff_party",
                    achieveVal = bar + sheet.mndB() + 9,
                    buffKey = "morale",
                    costNote = "なし"
                )
            )
        }
        if (row3Opts.size < 2) {
            val fullBonus = if (hasFullAtk) 4 else 2
            row3Opts.add(buildWeaponOption(9, extraDmg = fullBonus, labelSuffix = if (hasFullAtk) "（全力攻撃）" else "（強打）", line = "「隙ありっ！」"))
        }

        // 出目 6（想定出目 10）：必殺の一撃・切り札
        val row4Opts = mutableListOf<FellowActionOption>()
        if (bestMagLv > 0 && !sheet.isFrontlinePreferred()) {
            if (pri > 0) {
                row4Opts.add(
                    FellowActionOption(
                        title = "《魔法拡大》全体【キュア・ウーンズ】",
                        dialogue = "「大いなる癒やしの奇跡よ！」",
                        actionKind = "heal_area",
                        achieveVal = sheet.magicPower("lvPri") + 10,
                        k = if (pri >= 5) 30 else 10,
                        crit = 13,
                        bonusVal = sheet.magicPower("lvPri"),
                        resistType = "none",
                        costNote = "MP6"
                    )
                )
            }
            row4Opts.add(
                FellowActionOption(
                    title = "渾身の攻撃魔法（最大出力）",
                    dialogue = "「これで決めるよ――爆ぜろ！」",
                    actionKind = if (bestMagLv >= 3 || hasMultiSpell) "mag_attack_area" else "mag_attack_single",
                    achieveVal = bestMagPwr + 10,
                    k = when { bestMagLv >= 6 -> 30; bestMagLv >= 3 -> 20; else -> 10 },
                    crit = 10,
                    bonusVal = bestMagPwr + 2,
                    element = "純エネルギー",
                    resistType = "mnd_half",
                    costNote = "MP7"
                )
            )
        } else {
            val burst = if (hasFullAtk) 4 else 2
            row4Opts.add(
                buildWeaponOption(
                    assumed = 10,
                    extraDmg = burst + 2,
                    labelSuffix = "（渾身の一撃）",
                    line = "「全力で叩き斬る！！」"
                )
            )
            if (hasCover) {
                row4Opts.add(
                    FellowActionOption(
                        title = "鉄壁の《かばう》＆反撃構え",
                        dialogue = "「指一本触れさせん！」",
                        actionKind = "cover_ally",
                        achieveVal = 10,
                        costNote = "なし"
                    )
                )
            }
        }

        return FellowProfile(
            name = "${sheet.characterName}（フェロー）",
            level = lv,
            race = sheet.race,
            skillsSummary = sheet.learnedSkillsCompactSummary(),
            inParty = true,
            wantsReward = false,
            preferFrontline = sheet.isFrontlinePreferred(),
            sourceCharId = sheet.id,
            bioNote = "PCデータ「${sheet.characterName}」から自動生成されたフェロー行動表",
            rows = listOf(
                FellowActionRow("1〜2", 7, row1Opts.take(2)),
                FellowActionRow("3〜4", 8, row2Opts.take(2)),
                FellowActionRow("5", 9, row3Opts.take(2)),
                FellowActionRow("6", 10, row4Opts.take(2))
            )
        )
    }

    /**
     * 事前登録済みスターターフェロー群（ソロ／少人数パーティの穴埋めにワンタップで同行可能）
     */
    val STARTER_FELLOWS: List<FellowProfile> by lazy {
        listOf(
            FellowProfile(
                id = "starter_fellow_milly",
                name = "ミリィ（神官フェロー）",
                level = 3,
                race = "ルーンフォーク",
                skillsSummary = "プリースト3 / セージ2",
                preferFrontline = false,
                bioNote = "回復と防護魔法に長けた従軍神官フェロー。少人数パーティの後衛支援に最適。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("神聖魔法【フィールド・プロテクション】", "「障壁を展開します！」", "buff_party", 12, buffKey = "field_protection", costNote = "MP2"),
                        FellowActionOption("神聖魔法【キュア・ウーンズ】", "「応急処置を行います！」", "heal_single", 12, k = 10, crit = 13, bonusVal = 5, resistType = "none", costNote = "MP3")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("神聖魔法【キュア・ウーンズ】", "「傷を癒やします、無理は禁物です！」", "heal_single", 13, k = 10, crit = 13, bonusVal = 5, resistType = "none", costNote = "MP3")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("神聖魔法【セイクリッド・ウェポン】", "「聖なる武具の祝福を！」", "buff_party", 14, buffKey = "sacred_weapon", costNote = "MP3"),
                        FellowActionOption("神聖魔法【フォース】", "「退きなさい、光の衝撃！」", "mag_attack_single", 14, k = 10, crit = 10, bonusVal = 5, element = "純エネルギー", resistType = "mnd_half", costNote = "MP4")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("《魔法拡大》全体【キュア・ウーンズ】", "「皆さんを同時に治療します！」", "heal_area", 15, k = 10, crit = 13, bonusVal = 5, resistType = "none", costNote = "MP6")
                    ))
                )
            ),
            FellowProfile(
                id = "starter_fellow_gard",
                name = "ガルド（重装盾フェロー）",
                level = 3,
                race = "ドワーフ",
                skillsSummary = "ファイター3 / エンハンサー1",
                preferFrontline = true,
                bioNote = "大盾と《かばう》で後衛や負傷者を守り抜く鉄壁の前衛フェロー。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("《かばう》守護行動", "「わしの盾の後ろに隠れとれ！」", "cover_ally", 12, costNote = "なし"),
                        FellowActionOption("〈ヘビーメイス〉打撃", "「まずは一発じゃ！」", "phys_melee", 12, k = 15, crit = 12, bonusVal = 6, costNote = "なし")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("〈ヘビーメイス〉強打", "「重たいぞ、覚悟せい！」", "phys_melee", 13, k = 15, crit = 12, bonusVal = 6, costNote = "なし")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("鉄壁の《かばう》守護", "「仲間には指一本触れさせん！」", "cover_ally", 14, costNote = "なし")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("練技【ビートルスキン】＋渾身打撃", "「ドワーフの底力を見せてやるわい！」", "phys_melee", 15, k = 15, crit = 12, bonusVal = 9, costNote = "MP3")
                    ))
                )
            ),
            FellowProfile(
                id = "starter_fellow_silvie",
                name = "シルヴィ（斥候弓兵フェロー）",
                level = 3,
                race = "エルフ",
                skillsSummary = "シューター3 / スカウト2",
                preferFrontline = false,
                bioNote = "後方から的確に敵を射抜く精密狙撃フェロー。乱戦誤射なしの《ターゲッティング》習得済み。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("〈ロングボウ〉援護射撃", "「風向きよし、射抜くよ！」", "phys_ranged", 13, k = 22, crit = 10, bonusVal = 5, costNote = "矢1")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("〈ロングボウ〉狙撃", "「急所は見えている！」", "phys_ranged", 14, k = 22, crit = 10, bonusVal = 6, costNote = "矢1")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("牽制の精密矢（敵回避-2）", "「足元を縫い止める！」", "debuff_enemy", 15, resistType = "vit_neg", costNote = "矢1"),
                        FellowActionOption("〈ロングボウ〉強射", "「外さないよ！」", "phys_ranged", 15, k = 22, crit = 10, bonusVal = 7, costNote = "矢1")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("必殺の急所貫通矢", "「一矢で仕留める――貫けっ！」", "phys_ranged", 16, k = 22, crit = 9, bonusVal = 9, costNote = "矢1")
                    ))
                )
            ),
            FellowProfile(
                id = "starter_fellow_theodore",
                name = "セオドア（操霊魔術師フェロー）",
                level = 3,
                race = "ハイマン",
                skillsSummary = "コンジャラー3 / ソーサラー3",
                preferFrontline = false,
                bioNote = "真語魔法の範囲攻撃と操霊魔法の武器強化・ゴーレム回復を兼ね備えた万能術師フェロー。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("操霊魔法【エンチャント・ウェポン】", "「諸君の刃に魔力を付与しよう」", "buff_party", 13, buffKey = "enchant_weapon", costNote = "MP2"),
                        FellowActionOption("操霊魔法【プロテクション】", "「防護結界を張る」", "buff_party", 13, buffKey = "protection", costNote = "MP1")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("真語魔法【スパーク】範囲雷撃", "「雷光よ、敵陣を薙ぎ払え！」", "mag_attack_area", 14, k = 0, crit = 10, bonusVal = 6, element = "雷", resistType = "mnd_half", costNote = "MP6"),
                        FellowActionOption("操霊魔法【アース・ヒール】", "「大地の脈動で修復する（魔動機・ゴーレムも可）」", "heal_single", 14, k = 0, crit = 13, bonusVal = 6, resistType = "none", costNote = "MP3")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("操霊魔法【ファナティシズム】", "「恐れるな、踏み込め！」", "buff_party", 15, buffKey = "fanaticism", costNote = "MP3")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("真語魔法【ライトニング】貫通雷撃", "「一条の紫電にて灰燼と帰せ！」", "mag_attack_area", 16, k = 20, crit = 10, bonusVal = 6, element = "雷", resistType = "mnd_half", costNote = "MP7")
                    ))
                )
            ),
            FellowProfile(
                id = "starter_fellow_lyra",
                name = "ライラ（軍師楽士フェロー）",
                level = 3,
                race = "人間",
                skillsSummary = "ウォーリーダー3 / バード2",
                preferFrontline = false,
                bioNote = "鼓咆と呪歌でパーティ全体の命中・防護・士気を底上げする指揮官フェロー。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("鼓咆【攻撃陣形】号令", "「前衛、呼吸を合わせて踏み込んで！」", "buff_party", 12, buffKey = "koho_attack", costNote = "なし"),
                        FellowActionOption("鼓咆【堅陣の構え】号令", "「盾を固めて耐え抜いて！」", "buff_party", 12, buffKey = "koho_defense", costNote = "なし")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("呪歌【モラル】演奏", "「勝利の歌を響かせるわ♪」", "buff_party", 13, buffKey = "morale", costNote = "なし")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("〈ライトクロスボウ〉援護射撃", "「隙だらけよ！」", "phys_ranged", 13, k = 18, crit = 10, bonusVal = 4, costNote = "太矢1")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("全体鼓舞【ブレス】相当激励", "「今こそ反撃の刻、全員突撃ーっ！」", "buff_party", 15, buffKey = "bless", costNote = "なし")
                    ))
                )
            ),
            FellowProfile(
                id = "starter_fellow_bran",
                name = "ブラン（森羅賦術師フェロー）",
                level = 3,
                race = "メリア",
                skillsSummary = "ドルイド3 / アルケミスト2",
                preferFrontline = false,
                bioNote = "賦術の樹皮防護・敵回避低下と森羅魔法の必中物理ダメージを使いこなす戦術家フェロー。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("賦術【バークメイル】防護支援", "「森の樹皮よ、仲間を包め」", "buff_party", 12, buffKey = "barkmail", costNote = "緑B×1")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("森羅魔法【ウルフバイト】", "「狼の牙よ、噛み砕け！」", "phys_ranged", 14, fixedVal = 13, resistType = "none", costNote = "MP3")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("賦術【パラライズミスト】（敵回避-2）", "「痺れの霧を撒くぞ」", "debuff_enemy", 14, resistType = "vit_neg", costNote = "緑B×1")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("森羅魔法【ソーンバッシュ】最大出力", "「大樹の棘よ、敵を穿て！」", "phys_ranged", 16, fixedVal = 19, resistType = "none", costNote = "MP6")
                    ))
                )
            ),
            FellowProfile(
                id = "granzale_fellow_george_havoc",
                name = "ジョージ・ハボック（グランゼール公式フェロー）",
                level = 3,
                race = "人間",
                skillsSummary = "ファイター3 / スカウト2（報酬要求あり）",
                wantsReward = true,
                preferFrontline = true,
                bioNote = "『冒険の国グランゼール』p.57収録の27歳人間戦士フェロー。〈欠片喰らい〉の牢獄で救出すると同行する前衛アタッカー。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("スカウト運動（達成11）／前衛援護", "「足場は任せろ、慎重に行くぞ！」", "cover_ally", 11, costNote = "なし")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("〈バスタードソード〉で攻撃", "「礼代わりに露払いは引き受けた！」", "phys_melee", 13, k = 15, crit = 10, bonusVal = 6, costNote = "なし")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("スカウト観察（達成13）／急所斬撃", "「見えた、そこの隙間が急所だ！」", "phys_melee", 13, k = 15, crit = 10, bonusVal = 6, costNote = "なし")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("《全力攻撃Ⅰ》バスタードソード強撃", "「こいつで決めるぜ――全力の一太刀だァッ！」", "phys_melee", 15, k = 15, crit = 10, bonusVal = 10, costNote = "次R回避-2")
                    ))
                )
            ),
            FellowProfile(
                id = "yushiz_fellow_jack_garson",
                name = "ジャック・ガーソン（ユーシズ公式フェロー）",
                level = 4,
                race = "人間",
                skillsSummary = "ファイター4 / コンジャラー3 / エンハンサー2 / セージ2（報酬要求なし）",
                wantsReward = false,
                preferFrontline = true,
                bioNote = "『魔導の学府ユーシズ』p.88収録の17歳人間（『七色のマナ』3年黄リボン）。“大無頼”バンジョウを師と仰ぎ、操霊魔法と練技モール打撃で共に戦う熱血学友フェロー。",
                rows = listOf(
                    FellowActionRow("1〜2", 7, listOf(
                        FellowActionOption("操霊魔法【エンチャント・ウェポン】＆援護", "「オレの操霊魔法で武器を強化するぜ！」", "buff_party", 12, buffKey = "enchant_weapon", costNote = "MP2"),
                        FellowActionOption("セージ知識・学園調査（達成11）", "「学園の噂や文献なら心当たりがあるぞ！」", "buff_party", 11, buffKey = "protection", costNote = "MP1")
                    )),
                    FellowActionRow("3〜4", 8, listOf(
                        FellowActionOption("練技【キャッツアイ】＋〈モール〉強打", "「師匠直伝の一撃だ、くらえっ！」", "phys_melee", 13, k = 20, crit = 12, bonusVal = 7, costNote = "MP3")
                    )),
                    FellowActionRow("5", 9, listOf(
                        FellowActionOption("操霊魔法【アース・ヒール】回復", "「大丈夫か！？ 今すぐ手当てする！」", "heal_single", 13, k = 0, crit = 13, bonusVal = 6, resistType = "none", costNote = "MP3"),
                        FellowActionOption("操霊魔法【スパーク】範囲雷撃", "「まとめて痺れやがれ！」", "mag_attack_area", 13, k = 0, crit = 10, bonusVal = 5, element = "雷", resistType = "mnd_half", costNote = "MP6")
                    )),
                    FellowActionRow("6", 10, listOf(
                        FellowActionOption("練技【マッスルベアー】＋《全力攻撃Ⅰ》渾身撃", "「“自由”を履き違えるな――師匠の誇りにかけてぶっ飛ばす！！」", "phys_melee", 15, k = 20, crit = 12, bonusVal = 13, costNote = "MP6/次R回避-2")
                    ))
                )
            )
        ) + com.example.sw25floating.scenario.ViceCityFellowsCatalog.allStarterAndEventFellows() +
            listOf(
                com.example.sw25floating.scenario.KingsfallScenarioEngine.buildKuyaFellow(),
                com.example.sw25floating.scenario.MakajahatDarknessScenarioEngine.buildAnnabelleFellow()
            ) +
            com.example.sw25floating.scenario.DemonsLineCatalog.allDefaultGuardianFellows()
    }
}
