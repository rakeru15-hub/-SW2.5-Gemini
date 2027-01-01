package com.example.sw25floating.combat

import com.example.sw25floating.calc.RatingCalculator
import com.example.sw25floating.character.ArmorEntry
import com.example.sw25floating.character.ArcaneRelicRaceCatalog
import com.example.sw25floating.character.CharacterSheet
import com.example.sw25floating.character.EpicTreasuryCatalog
import com.example.sw25floating.combat.ExpertCombatRules.setHexCoord
import com.example.sw25floating.combat.ExpertCombatRules.syncIntPosAndBasicArea
import com.example.sw25floating.character.MountRuleCalculator
import com.example.sw25floating.character.GolemRuleCatalog
import com.example.sw25floating.character.MonstrousLoreCatalog
import com.example.sw25floating.character.GolemEnhanceSpec
import com.example.sw25floating.character.FellowProfile
import com.example.sw25floating.character.FellowActionRow
import com.example.sw25floating.character.FellowActionOption
import com.example.sw25floating.character.Sw25EquipRules
import com.example.sw25floating.character.WeaponEntry
import com.example.sw25floating.data.MasterArt
import com.example.sw25floating.data.MasterMagic
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.MasterMonsterAbility
import com.example.sw25floating.data.MasterMonsterSpoil
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.Sw25EquipSort
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class BasicArea(val label: String) {
    ENEMY_BACK("敵軍後方エリア"),
    FRONTLINE("前線エリア"),
    ALLY_BACK("自軍後方エリア")
}

enum class MoveType(val label: String) {
    NONE("未選択"),
    LIMITED("制限移動"),
    NORMAL("通常移動"),
    FULL("全力移動")
}

enum class CombatPhase(val label: String) {
    SETUP("1. 編成"),
    PREP("2. 戦闘準備"),
    CHECK_KNOWLEDGE_INIT("3. 魔物知識・先制"),
    DEPLOY_FIRST("4. 初期配置（先攻）"),
    DEPLOY_SECOND("5. 初期配置（後攻）"),
    SECOND_PREP("6. 第二戦闘準備（ET熟練）"),
    TURN_FIRST("先攻側ターン"),
    TURN_SECOND("後攻側ターン"),
    FINISHED("戦闘終了・戦利品")
}

data class CompanionSpecialAction(
    val key: String,
    val label: String,
    val needsEnemyTarget: Boolean = false,
    val needsAreaTarget: Boolean = false,
    val isMainAction: Boolean = true
)

data class RacialCombatAction(
    val key: String,
    val label: String,
    val needsEnemyTarget: Boolean = false,
    val sameAreaEnemyOnly: Boolean = false,
    val isMainAction: Boolean = false
)

data class CombatWeaponOption(
    val name: String,
    val category: String,
    val usage: String,
    val hitBase: Int,
    val k: Int,
    val crit: Int,
    val db: Int,
    val attackKind: String, // "melee" | "shoot" | "gun" | "throw"
    val range: Int,
    val rangeMeters: Int = if (attackKind == "melee") 0 else if (range == 1) 10 else 20,
    val isMagical: Boolean = false,
    val isSilver: Boolean = false,
    val isBladed: Boolean = true,
    val skillKey: String = "lvFig",
    val reqStr: Int = 0
)

data class LoadedBullet(
    val magicName: String,
    val k: Int,
    val critDelta: Int = 0,
    val hitBonus: Int = 0,
    val isHeal: Boolean = false,
    val isArea: Boolean = false,
    val extraDebuff: String = "",
    val element: String = ""
)

data class ActiveGeomancy(
    val artName: String,
    val aspect: String, // "天" | "地" | "人"
    var costSpent: Int,
    val summary: String
)

data class ObstacleRule(
    val protectedPartKeys: Set<String>,
    val blockerPartKeys: Set<String>,
    val meleeBlocked: Boolean,
    val meleeEvaBonus: Int,
    val rangedBlocked: Boolean,
    val rangedEvaBonus: Int
)

data class OnHitPoisonRule(
    val partScope: String,
    val baseVal: Int,
    val fixedVal: Int,
    val resistKind: String, // "vit" | "mnd"
    val damage: Int,
    val attribute: String,
    val debuffNote: String = ""
)

data class TimedEffect(
    val sourceKey: String,
    val label: String,
    val casterId: String,
    var remainingRounds: Int, // 999 = 戦闘終了まで持続
    val isMagic: Boolean = false,
    val isHarmful: Boolean = false,
    val attribute: String = "",
    val hitMod: Int = 0,
    val rangedHitMod: Int = 0,
    val evaMod: Int = 0,
    val defMod: Int = 0,
    val physDmgMod: Int = 0,
    val magicDmgMod: Int = 0,
    val magicPowerMod: Int = 0,
    val magicCastMod: Int = 0,
    val vitResMod: Int = 0,
    val mndResMod: Int = 0,
    val critMod: Int = 0,
    var critRayBonus: Int = 0,
    val physReduce: Int = 0,
    val magicReduce: Int = 0,
    val elementReduce: Map<String, Int> = emptyMap(),
    val regenHp: Int = 0,
    val dotDmg: Int = 0,
    val dotAttribute: String = "",
    val weaponMagical: Boolean = false,
    val weaponElement: String = "",
    var blinkActive: Boolean = false,
    val oneShotOffense: Boolean = false,
    val oneShotCast: Boolean = false,
    val oneShotMagicBoost: Boolean = false,
    val provokerId: String? = null,
    val actionLocked: Boolean = false,
    val declarationLocked: Boolean = false,
    val mpCostReduce: Int = 0,
    val healBonus: Int = 0,
    var barrierHp: Int = 0
)

data class UnitPart(
    val name: String,
    val attackMethod: String,
    val hitBase: Int,
    val hitFixed: Int,
    val damageExpr: String?,
    val evaBase: Int,
    val evaFixed: Int,
    val defPoint: Int,
    var maxHp: Int,
    var currentHp: Int,
    var maxMp: Int,
    var currentMp: Int,
    val isCore: Boolean,
    val basePartName: String = name.trimEnd { it.isDigit() }.ifBlank { name }
) {
    val isDefeated: Boolean get() = currentHp <= 0
}

data class CombatUnit(
    val id: String,
    val sheetId: String = "",
    val isAlly: Boolean,
    var fumbleExpEarnedInBattle: Int = 0,
    val name: String,
    val level: Int,
    var area: BasicArea,
    var posX: Int = 0,
    var posY: Int = 0,
    var hexQ: Int = 0,
    var hexR: Int = 0,
    var displayHexQ: Int = 0,
    var displayHexR: Int = 0,
    var initialDeployHexQ: Int = 0,
    var initialDeployHexR: Int = 0,
    var turnStartHexQ: Int = 0,
    var turnStartHexR: Int = 0,
    var turnMovedHexPath: List<HexCoord> = emptyList(),
    var lastMoveRound: Int = 0,
    var lastMoveOriginQ: Int = 0,
    var lastMoveOriginR: Int = 0,
    var lastMovedMeters: Int = 0,
    var lastMovedHexPath: List<HexCoord> = emptyList(),
    val pixelIconId: String = "",
    var expertX: Double = 0.0,
    var expertY: Double = 0.0,
    var moveSpeedMeters: Int = 15,
    var skirmishAreaId: String? = null,
    var actualMovedMetersThisTurn: Int = 0,
    val hasMeasuringWandItem: Boolean = false,
    val hasNoEscapeGlassesItem: Boolean = false,
    val hasLuckyFeatherItem: Boolean = false,
    val hasChickenBeltItem: Boolean = false,
    val hasReflectorShieldItem: Boolean = false,
    val hasTotalReflectorItem: Boolean = false,
    val treasureEnhancements: MutableList<EpicTreasuryCatalog.MonsterTreasureEnhancement> = mutableListOf(),
    val treasureUsedFlags: MutableSet<String> = mutableSetOf(),
    val category: String = "人族",
    val race: String = "人間",
    val raceAbility: String = "",
    val faith: String = "",
    val intelligence: String = "人間並み",
    val perception: String = "五感",
    val skillLevels: Map<String, Int> = emptyMap(),
    val dexB: Int = 0,
    val agiB: Int = 0,
    val strB: Int = 0,
    val vitB: Int = 0,
    val intB: Int = 0,
    val mndB: Int = 0,
    val raceMagicBonus: Int = 0,
    val globalMagicMod: Int = 0,
    val initiativeBase: Int,
    val knowledgeBase: Int,
    val canReadWeakness: Boolean = true,
    val hasWeaknessExploitFeat: Boolean = false,
    val notoriety: Int = 0,
    val weaknessVal: Int? = null,
    val weaknessText: String = "",
    val vitResBase: Int = 0,
    val vitResFixed: Int = vitResBase + 7,
    val mndResBase: Int = 0,
    val mndResFixed: Int = mndResBase + 7,
    val magicPower: Int = 0,
    val magicSkillLv: Int = 0,
    val weaponName: String = "武器",
    val weaponCategory: String = "ソード",
    val weaponK: Int = 10,
    val weaponC: Int = 10,
    val weaponDb: Int = 0,
    val attackKind: String = "melee",
    val weaponRange: Int = 0,
    var weaponOptions: List<CombatWeaponOption> = emptyList(),
    var selectedWeaponIndex: Int = 0,
    val learnedFeats: Set<String> = emptySet(),
    val learnedEnhancerArts: List<MasterArt> = emptyList(),
    val learnedSongs: List<MasterArt> = emptyList(),
    val learnedRidingArts: List<MasterArt> = emptyList(),
    val learnedAlchemyArts: List<MasterArt> = emptyList(),
    val learnedGeomancyArts: List<MasterArt> = emptyList(),
    val learnedWarleaderArts: List<MasterArt> = emptyList(),
    val hasTargeting: Boolean = false,
    val hasHawkEye: Boolean = false,
    val hasCoverFeat: Boolean = false,
    val isFencer: Boolean = false,
    val hasMetalArmor: Boolean = false,
    val hasHeavyNonMetalArmor: Boolean = false,
    val ignoresArmorCastPenalty: Boolean = false,
    val hasHolySymbol: Boolean = true,
    val magisphereMaxTier: Int = 3,
    val hasMagicCatalyst: Boolean = true,
    val fairyGemCount: Int = 6,
    var fairyContractMode: String = "4系統", // "4系統" | "3系統" | "全系統"
    val bottleDollLevel: Int = 0,
    val bottleDollName: String = "",
    var bottleDollGachaLeft: Int = 0,
    val bottleDollConfig: com.example.sw25floating.character.MartialSchoolCatalog.CharacterBottleDollConfig = com.example.sw25floating.character.MartialSchoolCatalog.CharacterBottleDollConfig(),
    var bottleDollPosX: Int = 0,
    var bottleDollPosY: Int = 0,
    var bottleDollMental: Int = 0,
    var bottleDollBustCount: Int = 0,
    var bottleDollDisabledThisBattle: Boolean = false,
    var bottleDollAutoMentalGuard: Boolean = true,
    val bottleDollUsedHealKeys: MutableSet<String> = mutableSetOf(),
    var limitOverNextMagic: Boolean = false,
    var burstMagicNextMagic: Boolean = false,
    var streamMagicNextMagic: Boolean = false,
    val hasEvenGloveItem: Boolean = false,
    val hasVandorShieldItem: Boolean = false,
    val hasLightningLureAmmo: Boolean = false,
    var hasManaRecycrystal: Boolean = false,
    var manaRecycrystalPoints: Int = 0,
    var manaRecycrystalRechargePending: Boolean = false,
    var mashouRensekiCount: Int = 0,
    var instantScrollCount: Int = 0,
    var quickChargeJellyCount: Int = 0,
    var graceWaterCount: Int = 0,
    var slipperySprayCount: Int = 0,
    var meleeAttackedThisTurn: Boolean = false,
    var magicCastThisTurn: Boolean = false,
    val hasInstrument: Boolean = true,
    val hasAlchemyKit: Boolean = true,
    val geographName: String = "",
    val geographCapTen: Int = 0,
    val geographCapChi: Int = 0,
    val geographCapJin: Int = 0,
    var geographDeployed: Boolean = false,
    var myakuTen: Int = 0,
    var myakuChi: Int = 0,
    var myakuJin: Int = 0,
    val activeGeomancies: MutableList<ActiveGeomancy> = mutableListOf(),
    var shunmyaku1Count: Int = 0,
    var shunmyaku2Count: Int = 0,
    var soukokuBeadCount: Int = 0,
    var shunmyakuUsedThisTurn: Boolean = false,
    val geoHealUsedTargets: MutableSet<String> = mutableSetOf(),
    val geoMpUsedTargets: MutableSet<String> = mutableSetOf(),
    val hasWarleaderEmblem: Boolean = false,
    val hasFameEmblem: Boolean = false,
    var fameEmblemUsedThisBattle: Boolean = false,
    val hasGloryEmblem: Boolean = false,
    var gloryEmblemUsedThisBattle: Boolean = false,
    val hasWarBannerEmblem: Boolean = false,
    val hasShieldEmblem: Boolean = false,
    var shieldEmblemUsedThisBattle: Boolean = false,
    var jinki: Int = 0,
    var prevKohoRank: Int = 0,
    var prevKohoSystem: String = "",
    var kohoInspireMaxRankNext: Int = 0,
    var kohoUsedThisRound: Boolean = false,
    var jinritsuUsedThisRound: Boolean = false,
    var jinritsuUsedCountThisRound: Int = 0,
    var flexibleCommandRounds: Int = 0,
    var usedKohoThisRoundRank: Int = 0,
    var upbeat: Int = 0,
    var calm: Int = 0,
    var charm: Int = 0,
    var activeSongName: String = "",
    var usedFinaleLastTurn: Boolean = false,
    val bardPets: List<String> = emptyList(),
    var petActiveSongName: String = "",
    var petActiveKind: String = "",
    var petSongRemainingRounds: Int = 0,
    var petSongsRemainingToday: Int = 3,
    var isMounted: Boolean = false,
    val manaCrystals: MutableList<Int> = mutableListOf(),
    val materialCards: MutableMap<String, Int> = mutableMapOf(),
    val combatPotions: MutableMap<String, Int> = mutableMapOf(),
    var loadedBullet: LoadedBullet? = null,
    val swordShards: Int = 0,
    val spoils: List<MasterMonsterSpoil> = emptyList(),
    val parts: MutableList<UnitPart>,
    val rawAbilities: List<MasterMonsterAbility> = emptyList(),
    val obstacleRules: List<ObstacleRule> = emptyList(),
    val onHitPoisons: List<OnHitPoisonRule> = emptyList(),
    val flightBonus: Int = 0,
    val standPenaltyPartKeys: Set<String> = emptySet(),
    val immuneNormalWeapon: Boolean = false,
    val immuneBladedCrit: Boolean = false,
    val bladedExtraDef: Int = 0,
    val slashImpactReduce: Int = 0,
    val immuneElements: Set<String> = emptySet(),
    val weakElements: Map<String, Int> = emptyMap(),
    val immuneMindEffect: Boolean = false,
    val immuneMindWeakOnly: Boolean = false,
    val immunePoisonDisease: Boolean = false,
    var fateFlipAvailable: Boolean = false,
    val abilityCooldowns: MutableMap<String, Int> = mutableMapOf(),
    val abilityUsesCount: MutableMap<String, Int> = mutableMapOf(),
    val effects: MutableList<TimedEffect> = mutableListOf(),
    val prepUsedKeys: MutableSet<String> = mutableSetOf(),
    var knowledgeKnown: Boolean = false,
    var weaknessRevealed: Boolean = false,
    var weaknessDoubled: Boolean = false,
    var hasActed: Boolean = false,
    var remainingMainActions: Int = 1,
    var selectedDeclFeat: String = "",
    var movedThisTurn: MoveType = MoveType.NONE,
    var fullMovePenalty: Boolean = false,
    var withdrawPrepared: Boolean = false,
    var fullAttackActive: Boolean = false,
    var defenseStanceMode: String = "", // "" | "eva" | "def"
    var magicStrikeActive: Boolean = false,
    var enhancerUsedThisTurn: Boolean = false,
    var recoveryArtUsedThisRound: Boolean = false,
    var alchemyUsedThisTurn: Boolean = false,
    var geomancyUsedThisTurn: Boolean = false,
    var extraAttackUsedThisTurn: Boolean = false,
    var coverTargetId: String? = null,
    var coverMaxCount: Int = 1,
    var coverUsedCountThisRound: Int = 0,
    var isProne: Boolean = false,
    var stoodUpPenalty: Boolean = false,
    var bonusHit: Int = 0,
    var bonusDmg: Int = 0,
    var bonusDef: Int = 0,
    var excludedFromField: Boolean = false,
    val companionType: String = "", // "" | "mount" | "golem" | "fellow"
    val ownerUnitId: String = "",
    var summonRemainingRounds: Int = 999,
    val maxTurnActionsBase: Int = 1,
    val use2dFlatDamage: Boolean = false,
    val hasSnakeFamiliarPoison: Boolean = false,
    val mountAutonomousWhenDismounted: Boolean = true,
    val golemAllOutDmgBonus: Int = 0,
    val golemChargeDmgBonus: Int = 0,
    val golemTailSwing: Boolean = false,
    val golemBreaths: List<GolemEnhanceSpec> = emptyList(),
    val mountSpecialNames: List<String> = emptyList(),
    val fellowProfile: FellowProfile? = null,
    val equippedShieldReqStr: Int = -1,
    val equippedShieldDef: Int = 0,
    val equippedShieldPosEva: Int = 0,
    val taint: Int = 0,
    val pcRacialWeakness: String = "",
    var pcWeaknessConcealed: Boolean = false,
    var lastBasiliskGazeRound: Int = -99,
    var rangekiUsedThisRound: Boolean = false,
    var kasumetoriDeclared: Boolean = false,
    var kasumetoriUsedThisRound: Boolean = false,
    val robbedSpoilParts: MutableSet<String> = mutableSetOf(),
    var swordGraceEnabled: Boolean = false,
    var swordGraceAvailable: Boolean = false,
    var swordGracePhrase: String = "",
    var swordGraceSelfPreDeclared: Boolean = false,
    var swordGraceAllySupportBonus: Int = 0,
    var swordGraceMidRecoveries: Int = 0,
    var shadowStepEvaRerollTier: Int = 0,
    val castSpellCounts: MutableMap<String, Int> = mutableMapOf(),
    val doorImpVesselKey: String = "emblem",
    var activeSummonedDemon: MonstrousLoreCatalog.SummonableDemonSpec? = null,
    var demonDirectMpSpent: Int = 0,
    var demonActedThisRound: Boolean = false,
    var demonReturnPenalty: Int = 0,
    var demonPotentialMod: Int = 0,
    var demonEvilContract: Boolean = false,
    var demonMighty: Boolean = false,
    var demonRecommandReady: Boolean = false,
    var demonBranchReady: Boolean = false,
    var demonDismissRetryCount: Int = 0,
    val symbolicLoreAppliedGroups: MutableSet<String> = mutableSetOf()
) {
    fun skillLv(key: String): Int = skillLevels[key] ?: 0

    fun hasFeat(keyword: String): Boolean =
        learnedFeats.any { it.contains(keyword) }

    fun currentWeapon(): CombatWeaponOption =
        weaponOptions.getOrNull(selectedWeaponIndex)
            ?: weaponOptions.firstOrNull()
            ?: CombatWeaponOption(
                name = weaponName,
                category = weaponCategory,
                usage = "1H",
                hitBase = parts.firstOrNull()?.hitBase ?: 0,
                k = weaponK,
                crit = weaponC,
                db = weaponDb,
                attackKind = attackKind,
                range = weaponRange,
                isFencer = isFencer
            )

    private fun CombatWeaponOption(
        name: String,
        category: String,
        usage: String,
        hitBase: Int,
        k: Int,
        crit: Int,
        db: Int,
        attackKind: String,
        range: Int,
        isFencer: Boolean
    ): CombatWeaponOption = CombatWeaponOption(
        name = name,
        category = category,
        usage = usage,
        hitBase = hitBase,
        k = k,
        crit = if (isFencer) (crit - 1).coerceAtLeast(8) else crit,
        db = db,
        attackKind = attackKind,
        range = range,
        rangeMeters = if (attackKind == "melee") 0 else if (range == 1) 10 else 20,
        skillKey = if (isFencer) "lvFen" else "lvFig"
    )

    fun isUnconscious(): Boolean {
        val cores = parts.filter { it.isCore }
        val zeroed = if (cores.isNotEmpty()) cores.all { it.isDefeated } else parts.all { it.isDefeated }
        if (!zeroed) return false
        // 《不屈》習得PCはHP0以下でも生死判定失敗まで気絶しない（ただしHP-生命力以下は戦闘不能）
        if (isAlly && hasFeat("不屈")) {
            val minAliveFloor = -(level * 2 + 12)
            return parts.first().currentHp <= minAliveFloor
        }
        return true
    }

    fun isDefeated(): Boolean = isUnconscious()

    fun isActiveOnField(): Boolean = !excludedFromField && !isDefeated()
    fun primaryPart(): UnitPart = parts.firstOrNull { !it.isDefeated } ?: parts.first()

    fun isFlightActive(): Boolean {
        if (flightBonus <= 0 && effects.none { it.sourceKey.contains("flight") || it.label.contains("飛行") || it.label.contains("ウイング") }) {
            return false
        }
        val wingParts = parts.filter { it.basePartName.contains("翼") }
        if (wingParts.isNotEmpty() && wingParts.any { it.isDefeated }) return false
        return true
    }

    fun activeFlightMeleeBonus(): Int {
        val wingParts = parts.filter { it.basePartName.contains("翼") }
        val bodyDependentFlight = rawAbilities.any { it.partScope.contains("胴体") && it.name.contains("飛翔") }
        val bodyOk = !bodyDependentFlight || parts.none { it.basePartName.contains("胴体") && it.isDefeated }
        val monsterWingOk = (wingParts.isEmpty() || wingParts.none { it.isDefeated }) && bodyOk
        val baseB = if (monsterWingOk) flightBonus else 0
        val buffFlight = if (effects.any { it.label.contains("飛行") || it.label.contains("ワイドウィング") || it.label.contains("ウイングフライヤー") }) 1 else 0
        return maxOf(baseB, buffFlight)
    }

    fun standPenaltyActive(): Boolean {
        if (standPenaltyPartKeys.isEmpty()) return false
        return parts.any { it.basePartName in standPenaltyPartKeys && it.isDefeated }
    }

    fun totalHitMod(isMelee: Boolean): Int {
        var m = bonusHit
        if (rawAbilities.any { it.name.contains("低動力稼働") } && primaryPart().currentMp <= 0) m -= 2
        if (isProne || stoodUpPenalty) m -= 2
        if (defenseStanceMode.isNotEmpty()) m -= 4
        if (isMelee) m += activeFlightMeleeBonus()
        for (ef in effects) {
            m += ef.hitMod
            if (!isMelee) m += ef.rangedHitMod
        }
        if (isMounted) {
            if (learnedRidingArts.any { it.name.contains("騎乗指揮") } && effects.any { it.sourceKey == "ride:騎乗指揮" }) {
                // handled by effect
            }
        }
        return m
    }

    fun totalEvaMod(isMelee: Boolean, part: UnitPart = primaryPart()): Int {
        var m = 0
        if (rawAbilities.any { it.name.contains("低動力稼働") } && primaryPart().currentMp <= 0) m -= 2
        if (fullMovePenalty) m -= 4
        if (withdrawPrepared) m -= 4
        if (fullAttackActive) m -= 2
        if (isProne || stoodUpPenalty) m -= 2
        if (defenseStanceMode == "eva") m += 4
        if (isMelee) m += activeFlightMeleeBonus()
        if (standPenaltyActive() && part.basePartName !in standPenaltyPartKeys) m -= 2
        for (ef in effects) m += ef.evaMod
        if (isMounted) {
            when {
                learnedRidingArts.any { it.name == "超攻撃阻害" } -> m += 2
                learnedRidingArts.any { it.name == "攻撃阻害" } -> m += 1
            }
        }
        // 攻撃障害による部位回避ボーナス
        for (obs in obstacleRules) {
            val blockerAlive = parts.any { it.basePartName in obs.blockerPartKeys && !it.isDefeated }
            if (blockerAlive && part.basePartName in obs.protectedPartKeys) {
                if (isMelee) m += obs.meleeEvaBonus else m += obs.rangedEvaBonus
            }
        }
        return m
    }

    fun totalDefMod(): Int {
        var d = bonusDef
        if (defenseStanceMode == "def") d += 4
        for (ef in effects) d += ef.defMod
        return d
    }

    fun totalPhysDmgMod(): Int {
        var d = bonusDmg
        for (ef in effects) d += ef.physDmgMod
        if (isMounted) {
            d += when {
                learnedRidingArts.any { it.name == "極高所攻撃" } -> 4
                learnedRidingArts.any { it.name == "超高所攻撃" } -> 2
                learnedRidingArts.any { it.name == "高所攻撃" } -> 1
                else -> 0
            }
        }
        return d
    }

    fun totalMagicDmgMod(): Int = effects.sumOf { it.magicDmgMod }
    fun totalMagicPowerMod(): Int = effects.sumOf { it.magicPowerMod }
    fun totalMagicCastMod(): Int =
        effects.sumOf { it.magicCastMod } + (if (isProne || stoodUpPenalty) -2 else 0) + (if (defenseStanceMode.isNotEmpty()) -4 else 0)

    fun totalVitResMod(): Int =
        effects.sumOf { it.vitResMod } + (if (magicStrikeActive) -2 else 0)

    fun totalMndResMod(): Int =
        effects.sumOf { it.mndResMod } + (if (magicStrikeActive) -2 else 0)

    fun isActionLocked(): Boolean = effects.any { it.actionLocked }
    fun isDeclarationLocked(): Boolean = effects.any { it.declarationLocked }

    fun activeProvokerId(): String? = effects.lastOrNull { it.provokerId != null }?.provokerId

    fun consumeOneShotOffense() {
        effects.removeAll { it.oneShotOffense }
    }

    fun consumeOneShotCast() {
        effects.removeAll { it.oneShotCast }
    }

    fun consumeOneShotMagicBoost() {
        effects.removeAll { it.oneShotMagicBoost }
    }

    fun upsertEffect(effect: TimedEffect) {
        // メイガスアーツ p.64 / p.19 / p.152: 同名魔法・練技・鼓咆・呪歌の非重複（効果時間上書き）
        val existingIdx = effects.indexOfFirst { it.sourceKey == effect.sourceKey }
        if (existingIdx >= 0) {
            val prev = effects[existingIdx]
            val keepRounds = maxOf(prev.remainingRounds, effect.remainingRounds)
            effects[existingIdx] = effect.copy(remainingRounds = keepRounds)
        } else {
            effects.add(effect)
        }
    }

    fun hpSummary(): String {
        if (companionType == "fellow") return "HP ―(フェロー・被弾なし)"
        val mpCrystalStr = if (manaCrystals.isNotEmpty()) "+石${manaCrystals.sum()}" else ""
        if (parts.size == 1) {
            val p = parts.first()
            return "HP ${p.currentHp}/${p.maxHp} MP ${p.currentMp}/${p.maxMp}$mpCrystalStr"
        }
        return parts.joinToString(" / ") { "${it.name}:${it.currentHp}/${it.maxHp}" }
    }

    fun statusFlags(): String {
        val list = mutableListOf<String>()
        if (isDefeated()) list.add("気絶/撃破")
        if (hasActed && !isDefeated()) list.add("済")
        if (!isAlly && knowledgeKnown) list.add("知能:$intelligence")
        if (fullAttackActive) list.add("全力攻撃")
        if (magicStrikeActive) list.add("魔力撃抵抗-2")
        if (defenseStanceMode == "eva") list.add("防専:回避+4")
        if (defenseStanceMode == "def") list.add("防専:防護+4")
        if (fullMovePenalty) list.add("全力移動回避-4")
        if (withdrawPrepared) list.add("離脱準備")
        if (coverTargetId != null) list.add("かばう中")
        if (isProne) list.add("転倒")
        if (isMounted) list.add("騎乗")
        if (companionType == "mount") list.add("騎獣")
        if (companionType == "golem") {
            val dur = if (summonRemainingRounds < 100) "残${summonRemainingRounds}R" else "使役"
            list.add("ゴーレム:$dur")
        }
        if (companionType == "undead") {
            val dur = if (summonRemainingRounds < 100) "残${summonRemainingRounds}R" else "使役"
            list.add("アンデッド:$dur")
        }
        if (petActiveSongName.isNotEmpty() && petSongRemainingRounds > 0) {
            list.add("ペット歌唱:$petActiveSongName(${petSongRemainingRounds}R)")
        }
        if (companionType == "fellow") list.add("1d6同行")
        if (loadedBullet != null) list.add("装填:${loadedBullet!!.magicName}")
        if (geographDeployed) list.add("相域[天$myakuTen/地$myakuChi/人$myakuJin]")
        if (skillLv("lvWar") > 0 || jinki > 0) list.add("陣気:$jinki")
        if (skillLv("lvBar") > 0 || upbeat + calm + charm > 0) list.add("楽素[↑$upbeat/↓$calm/♡$charm]")
        effects.take(4).forEach { ef ->
            val rStr = if (ef.remainingRounds >= 100) "" else "(${ef.remainingRounds}R)"
            list.add("${ef.label}$rStr")
        }
        if (effects.size > 4) list.add("他${effects.size - 4}件")
        if (!isAlly && weaknessRevealed) {
            val dbl = if (weaknessDoubled) "×2" else ""
            list.add("弱点看破$dbl")
        }
        return if (list.isEmpty()) "" else " [${list.joinToString(",")}]"
    }
}

class BasicCombatEngine(
    val calculator: RatingCalculator,
    val random: Random = Random.Default,
    var db: Sw25Database? = null
) {
    companion object {
        fun fairyContractStaticMaxRanks(faiLv: Int, mode: String): Pair<Int, Int> {
            if (faiLv <= 0) return 0 to 0
            if (faiLv < 3 || mode == "4系統") return faiLv to 0
            return if (mode == "3系統") {
                val r = when (faiLv) {
                    3 -> 4; 4 -> 5; 5 -> 6; 6 -> 8; 7 -> 9; 8 -> 10
                    9 -> 12; 10 -> 13; 11 -> 14; else -> 15
                }
                r to 0
            } else {
                when (faiLv) {
                    3 -> 2 to 1; 4 -> 3 to 1; 5 -> 4 to 1
                    6 -> 4 to 2; 7 -> 5 to 2; 8 -> 6 to 2
                    9 -> 6 to 3; 10 -> 7 to 3; 11 -> 8 to 3
                    12 -> 8 to 4; 13 -> 9 to 4; 14 -> 10 to 4
                    else -> 10 to 5
                }
            }
        }
    }
    val units = mutableListOf<CombatUnit>()
    val logs = mutableListOf<String>()

    var phase: CombatPhase = CombatPhase.SETUP
    var round: Int = 1
    var allyFirst: Boolean = true
    var useMonsterFixedValue: Boolean = true
    var bonusExpFromFumble: Int = 0
    var activeUnitId: String? = null
    var onPcFumbleExp: ((sheetId: String, unitName: String, rollContext: String) -> Unit)? = null
    var onSwordGraceConsumed: ((sheetId: String, unitName: String) -> Unit)? = null

    fun recoverSwordGraceByRoleplay(unit: CombatUnit): String {
        if (!unit.swordGraceEnabled) return "${unit.name} は選択ルール「剣の恩寵」が有効になっていません。"
        if (unit.swordGraceAvailable) return "${unit.name} は既に「剣の恩寵」を保有しています（重複保有は不可・OPB p.105）。"
        if (unit.swordGraceMidRecoveries >= 2) return "セッション途中のロールプレイによる「剣の恩寵」再獲得は1セッション2回までです（OPB p.105）。"
        unit.swordGraceMidRecoveries += 1
        unit.swordGraceAvailable = true
        unit.swordGraceSelfPreDeclared = false

        log("  🗣✨ [剣の恩寵・RP再獲得(${unit.swordGraceMidRecoveries}/2)] ${unit.name} が信条・矜持に沿ったロールプレイで「剣の恩寵」を再獲得！")
        return "OK"
    }

    private fun consumeSwordGraceOf(unit: CombatUnit) {
        unit.swordGraceAvailable = false
        unit.swordGraceSelfPreDeclared = false
        if (unit.sheetId.isNotBlank()) {
            onSwordGraceConsumed?.invoke(unit.sheetId, unit.name)
        }
    }

    fun declareOwnSwordGrace(unit: CombatUnit): String {
        if (!unit.swordGraceEnabled || !unit.swordGraceAvailable) {
            return "${unit.name} の「剣の恩寵」は現在使用できません。"
        }
        if (unit.swordGraceSelfPreDeclared) {
            unit.swordGraceSelfPreDeclared = false
            log("  [剣の恩寵] ${unit.name}: 事前宣言を取り消しました。")
            return "OK"
        }
        unit.swordGraceSelfPreDeclared = true
        val phrasePart = if (unit.swordGracePhrase.isNotBlank()) " ${unit.swordGracePhrase}" else ""
        log("  🗣 [剣の恩寵・事前宣言] ${unit.name}:$phrasePart → 次の自身の行為判定に【+4】！（※失敗した場合、恩寵は失われず温存されます）")
        return "OK"
    }

    fun grantAllySwordGrace(donor: CombatUnit, recipient: CombatUnit): String {
        if (!donor.swordGraceEnabled || !donor.swordGraceAvailable) {
            return "${donor.name} の「剣の恩寵」は既に使用済みか無効です。"
        }
        if (donor.id == recipient.id) {
            return "他者支援(+2)は自分以外の味方にのみ使用できます（自身には事前宣言+4を使用してください）。"
        }
        if (recipient.swordGraceAllySupportBonus >= 2) {
            return "${recipient.name} は既に他者からの「剣の恩寵(+2)」支援を受けています（重複不可）。"
        }
        consumeSwordGraceOf(donor)
        recipient.swordGraceAllySupportBonus = 2
        val phrasePart = if (donor.swordGracePhrase.isNotBlank()) " ${donor.swordGracePhrase}" else ""
        log("  🤝 [剣の恩寵・仲間支援] ${donor.name} → ${recipient.name} へ恩寵を託した！$phrasePart（次の行為判定に【+2】／消費）")
        return "OK"
    }

    fun awardPcFumbleExp(unit: CombatUnit, rollContext: String) {
        if (!unit.isAlly) return
        bonusExpFromFumble += 50
        unit.fumbleExpEarnedInBattle += 50
        if (unit.sheetId.isNotBlank()) {
            onPcFumbleExp?.invoke(unit.sheetId, unit.name, rollContext)
        }
    }

    fun log(msg: String) {
        logs.add(msg)
        if (logs.size > 400) logs.removeAt(0)
    }

    fun allies(): List<CombatUnit> = units.filter { it.isAlly }
    fun combatantAllies(): List<CombatUnit> = units.filter { it.isAlly && it.companionType != "fellow" }
    fun enemies(): List<CombatUnit> = units.filter { !it.isAlly }
    fun activeAllies(): List<CombatUnit> = units.filter { it.isAlly && it.companionType != "fellow" && it.isActiveOnField() }
    fun activeAlliesWithFellows(): List<CombatUnit> = units.filter { it.isAlly && it.isActiveOnField() }
    fun activeEnemies(): List<CombatUnit> = units.filter { !it.isAlly && it.isActiveOnField() }
    fun activeUnit(): CombatUnit? = units.find { it.id == activeUnitId }

    // ==================== エピックトレジャリー：熟練戦闘(2D SRPG) ＆ トレジャー強化状態 ====================
    var nonLethalMagiBattle: Boolean = false
    var subdueBossAtHpLe: Int = 0
    var bossCapturedAlive: Boolean? = null
    var isExpertCombatMode: Boolean = false
    var expertEncounterDistanceM: Int = 20
    var battlefieldTheme: HexBattlefieldTheme = HexBattlefieldTheme.URBAN_STREET
    var deployFormationStyle: Int = 0
    var terrainMap: HexTerrainMap = HexTerrainMap.generate(battlefieldTheme, expertEncounterDistanceM)
    val expertSkirmishAreas: MutableList<ExpertSkirmishArea> = mutableListOf()

    fun applyBattlefieldTheme(newTheme: HexBattlefieldTheme, redeployIfSetup: Boolean = true) {
        battlefieldTheme = newTheme
        terrainMap = HexTerrainMap.generate(newTheme, expertEncounterDistanceM)
        if (redeployIfSetup && phase in setOf(CombatPhase.SETUP, CombatPhase.PREP, CombatPhase.CHECK_KNOWLEDGE_INIT, CombatPhase.DEPLOY_FIRST, CombatPhase.DEPLOY_SECOND)) {
            ExpertCombatRules.deployInitial2dFormation(units, expertEncounterDistanceM, terrainMap, deployFormationStyle)
        } else {
            ExpertCombatRules.assignSnappedDisplayHexes(units, expertSkirmishAreas, terrainMap)
        }
    }
    var pcAmbushActiveRound1: Boolean = false
    var earnedTreasurePoints: Int = 0
    var spentTreasurePoints: Int = 0
    private val weaponRangeRawCache: Map<String, String> by lazy { db?.loadWeaponRangeMetersMap() ?: emptyMap() }

    fun remainingTreasurePoints(): Int = (earnedTreasurePoints - spentTreasurePoints).coerceAtLeast(0)

    fun unitLocationLabel(u: CombatUnit): String {
        return if (isExpertCombatMode) {
            val st = if (u.skirmishAreaId != null) "⚔乱戦" else "独立"
            "Hex(${u.hexQ},${u.hexR})[$st]"
        } else {
            areaDisplayName(u.area)
        }
    }

    fun areUnitsCoLocatedForCoverOrSupport(a: CombatUnit, b: CombatUnit): Boolean {
        return if (isExpertCombatMode) {
            (a.skirmishAreaId != null && a.skirmishAreaId == b.skirmishAreaId) ||
                ExpertCombatRules.distanceMetersCeil(a.expertX, a.expertY, b.expertX, b.expertY) <= 3
        } else {
            a.area == b.area
        }
    }

    fun isMeleeArea(area: BasicArea): Boolean {
        val hasAlly = units.any { it.isAlly && it.companionType != "fellow" && it.isActiveOnField() && it.area == area }
        val hasEnemy = units.any { !it.isAlly && it.isActiveOnField() && it.area == area }
        return hasAlly && hasEnemy
    }

    fun areaDisplayName(area: BasicArea): String =
        if (isMeleeArea(area)) area.label.replace("エリア", "乱戦エリア") else area.label

    var currentRollingActor: CombatUnit? = null

    fun roll2d6(actor: CombatUnit? = currentRollingActor ?: activeUnit()): Pair<Int, Int> {
        val d1 = random.nextInt(1, 7)
        val d2 = random.nextInt(1, 7)
        // メイガスアーツ p.16【天相：七星流れ】（出目7でHP・MPが命脈点ぶん回復）＆【地相：大いなる蛇の目】（範囲内ゾロ目で命脈点×2確定D）
        if (phase == CombatPhase.TURN_FIRST || phase == CombatPhase.TURN_SECOND) {
            if (d1 + d2 == 7 && actor != null && actor.isActiveOnField()) {
                val sev = actor.effects.firstOrNull { it.sourceKey == "geo:七星流れ" }
                if (sev != null && sev.healBonus > 0) {
                    val p = actor.primaryPart()
                    p.currentHp = (p.currentHp + sev.healBonus).coerceAtMost(p.maxHp)
                    p.currentMp = (p.currentMp + sev.healBonus).coerceAtMost(p.maxMp)
                    log("  ☯✨ 【天相:七星流れ】出目7！ ${actor.name} のHP+${sev.healBonus}・MP+${sev.healBonus}")
                }
            }
            if (d1 == d2) {
                for (victim in units.filter { it.isActiveOnField() }) {
                    val snake = victim.effects.firstOrNull { it.sourceKey == "geo:大いなる蛇の目" }
                    if (snake != null && snake.dotDmg > 0) {
                        val vp = victim.primaryPart()
                        vp.currentHp -= snake.dotDmg
                        log("  ☯🐍 【地相:大いなる蛇の目】ゾロ目($d1,$d2)発生！ ${victim.name}(${vp.name}) に確定ダメージ【${snake.dotDmg}点】(残HP ${vp.currentHp}/${vp.maxHp})")
                    }
                }
            }
        }
        return Pair(d1, d2)
    }
    fun roll1d6(): Int = random.nextInt(1, 7)

    // =========================================================================
    // 味方PC生成（習得上限・装備適性・触媒・所持カードを厳密同期）
    // =========================================================================
    fun addAllyFromSheet(sheet: CharacterSheet): CombatUnit {
        val database = db
        val allArtsPool = database?.searchArts("", "") ?: emptyList()

        // 厳密に上限チェック済みの戦闘特技と各技能1Lv1枠の技リストを取得
        val validFeats = (sheet.effectiveCombatFeats() + com.example.sw25floating.character.MartialSchoolCatalog.learnedSecretNames(sheet)).distinct().toSet()
        val featsCombined = validFeats.joinToString("\n")

        fun resolveLearnedMasterArts(artKey: String): List<MasterArt> {
            val targetTypes = when (artKey) {
                "呪歌" -> setOf("呪歌", "終律")
                "鼓咆" -> setOf("鼓咆", "陣率")
                else -> setOf(artKey)
            }
            val subPool = allArtsPool.filter { it.artType in targetTypes }
            val names = sheet.effectiveLearnedArts(artKey, subPool.ifEmpty { null })
            return names.map { n ->
                subPool.firstOrNull { it.name.removePrefix("【").removeSuffix("】").trim() == n }
                    ?: MasterArt("custom_${artKey}_$n", n, artKey, 1, "習得技", "[]")
            }
        }

        val enhancerArts = resolveLearnedMasterArts("練技")
        val bardArts = resolveLearnedMasterArts("呪歌")
        val ridingArts = resolveLearnedMasterArts("騎芸")
        val alchemyArts = resolveLearnedMasterArts("賦術")
        val geomancyArts = resolveLearnedMasterArts("相域")
        val warleaderArts = resolveLearnedMasterArts("鼓咆")

        // 武器オプション構築（CharacterSheet の正確な計算式を使用）
        val rawWeapons = sheet.weapons.filter { it.name.isNotBlank() }.ifEmpty {
            listOf(WeaponEntry(name = "パンチ", usage = "1H拳", reqStr = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvGra"))
        }
        val weaponOpts = rawWeapons.map { w ->
            val isGun = w.category.contains("ガン") || w.category.equals("Gun", true)
            val isShoot = isGun || w.category.contains("ボウ") || w.category.contains("クロスボウ") ||
                w.category.equals("Bow", true) || w.category.equals("Crossbow", true)
            val isThrow = w.category.contains("投擲") || w.category.equals("Throwing", true) || w.usage.contains("投")
            val atkKind = when {
                isGun -> "gun"
                isShoot -> "shoot"
                isThrow -> "throw"
                else -> "melee"
            }
            val range = when (atkKind) {
                "shoot", "gun" -> 2
                "throw" -> 1
                else -> 0
            }
            val isBladed = w.category in setOf("ソード", "アックス", "スピア", "投擲") &&
                !w.name.contains("クラブ") && !w.name.contains("スリング") && !w.name.contains("ストーン")
            val isMag = w.name.contains("+1") || w.name.contains("＋1") || w.note.contains("魔法の武器") || isGun
            val isSilv = w.name.contains("銀") || w.note.contains("銀製")
            val rawRangeDb = weaponRangeRawCache[w.name]
            val parsedRangeM = ExpertCombatRules.parseWeaponRangeMeters(rawRangeDb, atkKind, w.name, w.category)
            CombatWeaponOption(
                name = w.name,
                category = w.category,
                usage = w.usage,
                hitBase = sheet.calcWeaponHit(w),
                k = sheet.calcWeaponEffectiveK(w),
                crit = sheet.calcWeaponEffectiveCrit(w),
                db = sheet.calcWeaponDb(w),
                attackKind = atkKind,
                range = range,
                rangeMeters = parsedRangeM,
                isMagical = isMag,
                isSilver = isSilv,
                isBladed = isBladed,
                skillKey = w.skillKey,
                reqStr = w.reqStr
            )
        }
        val mainW = weaponOpts.first()

        // 防具（CharacterSheet の合算1行目を正確に反映）
        val primaryCombo = sheet.armorCombos.firstOrNull() ?: com.example.sw25floating.character.ArmorComboEntry(
            checkedIndices = sheet.armors.indices.toList()
        )
        val (evaTotal, defTotal) = sheet.calcArmorComboEvaAndDef(primaryCombo)
        val checkedArmorSet = primaryCombo.checkedIndices.toSet()
        val equippedArmors = sheet.armors.withIndex()
            .filter { (idx, a) -> idx in checkedArmorSet && a.name.isNotBlank() }
            .map { it.value }

        val hasMetal = equippedArmors.any { it.category == "金属鎧" && !it.note.contains("非金属鎧として扱う") }
        val hasHeavyNonMetal = equippedArmors.any { it.category == "非金属鎧" && it.reqStr >= 10 && it.name != "マナコート" && it.name != "マナコートプラス" }
        val ignoresArmorPen = sheet.race.contains("ナイトメア")

        // 所持品・装備装飾品からの触媒・魔晶石・マテリアルカード・ポーション同期
        val allOwnedAndEquippedNames = (
            sheet.ownedInventory.filter { it.quantity > 0 }.map { it.name } +
                sheet.accessories.filter { it.name.isNotBlank() }.map { it.name } +
                sheet.weapons.filter { it.name.isNotBlank() }.map { it.name } +
                sheet.itemsText.lines().map { it.trim() }.filter { it.isNotBlank() }
            )

        // レガシー／サンプルシート（inventory未購入）は触媒所持扱いとし、ショップ運用中シートは実所持をチェック
        val strictInv = sheet.ownedInventory.isNotEmpty()
        val hasHoly = !strictInv || allOwnedAndEquippedNames.any { it.contains("聖印") }
        val magTier = if (!strictInv) 3 else when {
            allOwnedAndEquippedNames.any { it.contains("マギスフィア（大）") || it.contains("マギスフィア(大)") } -> 3
            allOwnedAndEquippedNames.any { it.contains("マギスフィア（中）") || it.contains("マギスフィア(中)") } -> 2
            allOwnedAndEquippedNames.any { it.contains("マギスフィア") } -> 1
            else -> 0
        }
        val hasCatalyst = !strictInv || allOwnedAndEquippedNames.any {
            it.contains("発動体") || it.contains("スタッフ") || it.contains("ロッド") || it.contains("ワンド") || it.contains("文字舞いの靴")
        } || sheet.weapons.any { it.category == "スタッフ" || it.note.contains("発動体") }
        val hasGem = !strictInv || allOwnedAndEquippedNames.any { it.contains("妖精") && it.contains("宝石") || it.contains("宝石飾り") }
        val hasInst = !strictInv || allOwnedAndEquippedNames.any { it.contains("楽器") || it.contains("フルート") || it.contains("リュート") || it.contains("ハープ") } ||
            sheet.weapons.any { Sw25EquipRules.isSpecialInstrumentWeapon(it.name, it.note) } ||
            sheet.armors.any { Sw25EquipRules.isSpecialInstrumentShield(it.name, it.note) }
        val hasAlcKit = !strictInv || allOwnedAndEquippedNames.any { it.contains("アルケミーキット") || it.contains("カードシューター") }

        // ジオグラフ検出（メイガスアーツ p.13）
        val geoSpecs = listOf(
            "マーテルのジオグラフ（試作品）" to Triple(3, 3, 3),
            "マーテルのジオグラフ" to Triple(4, 4, 4),
            "太極のジオグラフ" to Triple(4, 4, 4),
            "天壊のジオグラフ" to Triple(2, 4, 4),
            "地壊のジオグラフ" to Triple(4, 2, 4),
            "人壊のジオグラフ" to Triple(4, 4, 2),
            "熟達のジオグラフ" to Triple(3, 3, 3),
            "天星のジオグラフ" to Triple(3, 2, 2),
            "地脈のジオグラフ" to Triple(2, 3, 2),
            "人事のジオグラフ" to Triple(2, 2, 3),
            "初心のジオグラフ" to Triple(2, 2, 2)
        )
        val foundGeo = geoSpecs.firstOrNull { (gName, _) -> allOwnedAndEquippedNames.any { it.contains(gName) } }
            ?: if (!strictInv && sheet.skillLevel("lvGeo") > 0) ("初心のジオグラフ" to Triple(2, 2, 2)) else null

        val hasFameEmb = allOwnedAndEquippedNames.any { it.contains("名声の軍師徽章") } ||
            sheet.honorItems.any { it.name.contains("名声の軍師徽章") }
        val hasGloryEmb = allOwnedAndEquippedNames.any { it.contains("栄誉の軍師徽章") } ||
            sheet.honorItems.any { it.name.contains("栄誉の軍師徽章") }
        val hasBannerEmb = sheet.hasWarBannerEmblem() || allOwnedAndEquippedNames.any { it.contains("戦旗章") }
        val hasShieldEmb = sheet.hasShieldEmblem() || allOwnedAndEquippedNames.any { it.contains("盾徽章") }
        val hasEmblem = (!strictInv && sheet.skillLevel("lvWar") > 0) ||
            hasFameEmb || hasGloryEmb || hasBannerEmb || hasShieldEmb ||
            allOwnedAndEquippedNames.any { it.contains("軍師徽章") || it.contains("戦旗") || it.contains("軍師盾") }

        val shun1Cnt = sheet.accessories.count { it.name.contains("瞬脈の念珠（+1）") || it.name.contains("瞬脈の念珠(+1)") } +
            sheet.ownedInventory.filter { it.quantity > 0 && (it.name.contains("瞬脈の念珠（+1）") || it.name.contains("瞬脈の念珠(+1)")) }.sumOf { it.quantity }
        val shun2Cnt = sheet.accessories.count { it.name.contains("瞬脈の念珠（+2）") || it.name.contains("瞬脈の念珠(+2)") } +
            sheet.ownedInventory.filter { it.quantity > 0 && (it.name.contains("瞬脈の念珠（+2）") || it.name.contains("瞬脈の念珠(+2)")) }.sumOf { it.quantity }
        val soukokuCnt = sheet.accessories.count { it.name.contains("相克の念珠") } +
            sheet.ownedInventory.filter { it.quantity > 0 && it.name.contains("相克の念珠") }.sumOf { it.quantity }

        // 魔晶石・マテリアルカード・戦闘用ポーション抽出
        val crystals = mutableListOf<Int>()
        val matCards = mutableMapOf<String, Int>()
        val potions = mutableMapOf<String, Int>()

        for (entry in sheet.ownedInventory.filter { it.quantity > 0 }) {
            val n = entry.name
            when {
                n.startsWith("魔晶石") -> {
                    val pts = Regex("([0-9]+)").find(n)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 3
                    repeat(entry.quantity.coerceAtMost(20)) { crystals.add(pts) }
                }
                n.contains("マテリアルカード") -> {
                    val rank = when {
                        n.contains("SS") -> "SS"
                        n.contains("Sランク") || n.endsWith("・S】") -> "S"
                        n.contains("Aランク") || n.endsWith("・A】") -> "A"
                        else -> "B"
                    }
                    val color = listOf("赤", "緑", "黒", "白", "金").firstOrNull { n.contains("【$it") || n.contains("($it") } ?: "共通"
                    val key = "$color:$rank"
                    matCards[key] = (matCards[key] ?: 0) + entry.quantity
                }
                n in setOf("ヒーリングポーション", "ヒーリングポーション+1", "トリートポーション", "アウェイクポーション", "魔香水", "リペアテープ") -> {
                    potions[n] = (potions[n] ?: 0) + entry.quantity
                }
            }
        }
        if (!strictInv && sheet.skillLevel("lvAlc") > 0 && matCards.isEmpty()) {
            matCards["共通:B"] = 10
            matCards["共通:A"] = 4
        }
        crystals.sort() // 小さい魔晶石から優先消費できるように昇順整列

        val maxMagicLv = CharacterSheet.MAGIC_SKILL_KEYS.maxOfOrNull { sheet.skillLevel(it) } ?: 0
        val maxMagicPwr = CharacterSheet.MAGIC_SKILL_KEYS
            .filter { sheet.skillLevel(it) > 0 }
            .maxOfOrNull { sheet.magicPower(it) } ?: 0

        val sagLv = sheet.skillLevel("lvSag")
        val ridLv = sheet.skillLevel("lvRid")
        // ライダーの魔物知識判定で弱点を見抜くにはセージ兼業が必要（ルールブックⅢ準拠）
        val canWeak = sagLv > 0
        val hasWeakExploit = sagLv >= 7 || featsCombined.contains("弱点看破")

        // ウォーリーダー【陣率:軍師の知略】習得時は先制基準値に ウォーリーダーLv + 知力B + 1 を選択可能（メイガスアーツ p.29）
        val baseInit = sheet.initiative()
        val tacticianInit = if (sheet.skillLevel("lvWar") > 0 && warleaderArts.any { it.name.contains("軍師の知略") }) {
            sheet.skillLevel("lvWar") + sheet.intB() + 1 + sheet.initiativeAdd + sheet.globalAtMods().initiativeMod
        } else 0
        val bestInit = maxOf(baseInit, tacticianInit)

        val unit = CombatUnit(
            id = "ally_${sheet.id}_${units.size}",
            sheetId = sheet.id,
            isAlly = true,
            name = sheet.characterName,
            level = sheet.adventurerLevel(),
            area = if (mainW.attackKind == "melee") BasicArea.FRONTLINE else BasicArea.ALLY_BACK,
            category = "人族",
            race = sheet.race,
            raceAbility = sheet.raceAbility,
            faith = sheet.faith,
            intelligence = "人間並み",
            skillLevels = sheet.skills.filterValues { it > 0 },
            dexB = sheet.dexB(),
            agiB = sheet.agiB(),
            strB = sheet.strB(),
            vitB = sheet.vitB(),
            intB = sheet.intB(),
            mndB = sheet.mndB(),
            raceMagicBonus = sheet.raceMagicPowerBonus(),
            globalMagicMod = sheet.globalAtMods().magicPowerMod,
            initiativeBase = bestInit,
            knowledgeBase = sheet.monsterKnowledge(),
            canReadWeakness = canWeak,
            hasWeaknessExploitFeat = hasWeakExploit,
            vitResBase = sheet.vitResist(),
            mndResBase = sheet.mndResist(),
            magicPower = maxMagicPwr,
            magicSkillLv = maxMagicLv,
            weaponName = mainW.name,
            pixelIconId = sheet.pixelIconId,
            moveSpeedMeters = sheet.moveSpeed().coerceAtLeast(3),
            hasMeasuringWandItem = allOwnedAndEquippedNames.any { it.contains("測量のワンド") },
            hasNoEscapeGlassesItem = allOwnedAndEquippedNames.any { it.contains("逃さずの眼鏡") },
            hasLuckyFeatherItem = allOwnedAndEquippedNames.any { it.contains("幸運の羽") },
            hasChickenBeltItem = allOwnedAndEquippedNames.any { it.contains("チキンベルト") },
            hasReflectorShieldItem = allOwnedAndEquippedNames.any { it.contains("リフレクターシールド") },
            hasTotalReflectorItem = allOwnedAndEquippedNames.any { it.contains("トータルリフレクター") },
            weaponCategory = mainW.category,
            weaponK = mainW.k,
            weaponC = mainW.crit,
            weaponDb = mainW.db,
            attackKind = mainW.attackKind,
            weaponRange = mainW.range,
            weaponOptions = weaponOpts,
            selectedWeaponIndex = 0,
            learnedFeats = validFeats,
            learnedEnhancerArts = enhancerArts,
            learnedSongs = bardArts,
            learnedRidingArts = ridingArts,
            learnedAlchemyArts = alchemyArts,
            learnedGeomancyArts = geomancyArts,
            learnedWarleaderArts = warleaderArts,
            hasTargeting = featsCombined.contains("ターゲッティング"),
            hasHawkEye = featsCombined.contains("鷹の目"),
            hasCoverFeat = featsCombined.contains("かばう"),
            isFencer = mainW.skillKey == "lvFen",
            hasMetalArmor = hasMetal,
            hasHeavyNonMetalArmor = hasHeavyNonMetal,
            ignoresArmorCastPenalty = ignoresArmorPen,
            hasHolySymbol = hasHoly,
            magisphereMaxTier = magTier,
            hasMagicCatalyst = hasCatalyst,
            fairyGemCount = if (hasGem) 6 else 0,
            fairyContractMode = sheet.fairyContractPattern.ifBlank { "4系統" },
            bottleDollLevel = if (sheet.bottleDollConfig.owned) sheet.bottleDollConfig.level else 0,
            bottleDollName = sheet.bottleDollConfig.name,
            bottleDollGachaLeft = if (sheet.bottleDollConfig.owned) sheet.bottleDollConfig.gachaTokens else 0,
            bottleDollConfig = sheet.bottleDollConfig,
            bottleDollPosX = sheet.bottleDollConfig.posX,
            bottleDollPosY = sheet.bottleDollConfig.posY,
            bottleDollMental = if (sheet.bottleDollConfig.owned) sheet.bottleDollConfig.mentalPoints else 0,
            bottleDollBustCount = sheet.bottleDollConfig.bustCountInSession,
            hasEvenGloveItem = sheet.hasEvenGloveEquipped(),
            hasVandorShieldItem = equippedArmors.any { it.name.contains("ヴァンドルの方盾") } || allOwnedAndEquippedNames.any { it.contains("ヴァンドルの方盾") },
            hasLightningLureAmmo = allOwnedAndEquippedNames.any { it.contains("誘雷の矢") || it.contains("誘雷の太矢") },
            hasManaRecycrystal = allOwnedAndEquippedNames.any { it.contains("マナリサイクリスタル") },
            manaRecycrystalPoints = if (allOwnedAndEquippedNames.any { it.contains("マナリサイクリスタル") }) 3 else 0,
            mashouRensekiCount = sheet.ownedInventory.filter { it.quantity > 0 && it.name.contains("魔晶練石") }.sumOf { it.quantity },
            instantScrollCount = sheet.ownedInventory.filter { it.quantity > 0 && it.name.contains("インスタントスクロール") }.sumOf { it.quantity },
            quickChargeJellyCount = sheet.ownedInventory.filter { it.quantity > 0 && it.name.contains("マナクイックチャージゼリー") }.sumOf { it.quantity },
            graceWaterCount = sheet.ownedInventory.filter { it.quantity > 0 && it.name.contains("恩寵の水") }.sumOf { it.quantity },
            slipperySprayCount = sheet.ownedInventory.filter { it.quantity > 0 && it.name.contains("スリパリースプレー") }.sumOf { it.quantity },
            hasInstrument = hasInst,
            hasAlchemyKit = hasAlcKit,
            geographName = foundGeo?.first ?: "",
            geographCapTen = foundGeo?.second?.first ?: 0,
            geographCapChi = foundGeo?.second?.second ?: 0,
            geographCapJin = foundGeo?.second?.third ?: 0,
            shunmyaku1Count = shun1Cnt,
            shunmyaku2Count = shun2Cnt,
            soukokuBeadCount = soukokuCnt,
            hasWarleaderEmblem = hasEmblem,
            hasFameEmblem = hasFameEmb,
            hasGloryEmblem = hasGloryEmb,
            hasWarBannerEmblem = hasBannerEmb,
            hasShieldEmblem = hasShieldEmb,
            bardPets = sheet.effectiveBardPets(),
            isMounted = (sheet.mountConfig.enabled && sheet.mountConfig.defaultMounted && ridLv > 0) ||
                (!sheet.mountConfig.enabled && ridLv > 0 && allOwnedAndEquippedNames.any { it.contains("ホース") || it.contains("バイク") || it.contains("騎獣") }),
            hasSnakeFamiliarPoison = sheet.familiarConfig.enabled && sheet.familiarConfig.animalKind == "蛇",
            manaCrystals = crystals,
            materialCards = matCards,
            combatPotions = potions,
            fateFlipAvailable = sheet.raceAbility.contains("運命変転") || sheet.race.trim() == "人間",
            equippedShieldReqStr = sheet.armors.firstOrNull { it.equipped && it.category == "盾" && it.name.isNotBlank() }?.reqStr ?: -1,
            equippedShieldDef = sheet.armors.firstOrNull { it.equipped && it.category == "盾" && it.name.isNotBlank() }?.defPoint ?: 0,
            equippedShieldPosEva = (sheet.armors.firstOrNull { it.equipped && it.category == "盾" && it.name.isNotBlank() }?.evaMod ?: 0).coerceAtLeast(0),
            taint = sheet.sin,
            pcRacialWeakness = ArcaneRelicRaceCatalog.findVariant(sheet.race, sheet.raceAbility)?.weaknessText.orEmpty(),
            swordGraceEnabled = sheet.swordGraceEnabled,
            swordGraceAvailable = sheet.swordGraceEnabled && sheet.swordGraceAvailable,
            swordGracePhrase = sheet.swordGracePhrase,
            doorImpVesselKey = when {
                sheet.doorImpConfig.enabled -> sheet.doorImpConfig.vesselKey
                allOwnedAndEquippedNames.any { it.contains("魔神の苗床") } -> "seedbed"
                allOwnedAndEquippedNames.any { it.contains("魔神の大型容器") } -> "large_vessel"
                allOwnedAndEquippedNames.any { it.contains("魔神の小型容器") } -> "small_vessel"
                allOwnedAndEquippedNames.any { it.contains("召異の刺青") || it.contains("悪魔の印") } -> "tattoo"
                else -> "emblem"
            },
            parts = mutableListOf(
                UnitPart(
                    name = "本体",
                    attackMethod = mainW.name,
                    hitBase = mainW.hitBase,
                    hitFixed = mainW.hitBase + 7,
                    damageExpr = null,
                    evaBase = evaTotal,
                    evaFixed = evaTotal + 7,
                    defPoint = defTotal,
                    maxHp = sheet.maxHp().coerceAtLeast(1),
                    currentHp = sheet.maxHp().coerceAtLeast(1),
                    maxMp = sheet.maxMp().coerceAtLeast(0),
                    currentMp = sheet.maxMp().coerceAtLeast(0),
                    isCore = true
                )
            )
        )
        syncBottleDollBloodBondAuras()
        if (sheet.statusEffectNote.contains("[獣変貌:")) {
            unit.upsertEffect(TimedEffect("race:beast_form", "獣変貌(シート維持中・魔法不可)", unit.id, 999))
        }
        if (sheet.statusEffectNote.contains("[巨人化ON]")) {
            unit.upsertEffect(TimedEffect("race:giant_sheet", "巨人化(シート維持中)", unit.id, 999))
        }
        if (sheet.statusEffectNote.contains("[ポケットヒーター]")) {
            unit.upsertEffect(TimedEffect("item:pocket_heater", "ポケットヒーター(水・氷被D-1)", unit.id, 999))
        }
        if (sheet.statusEffectNote.contains("[氷結トラウト]")) {
            unit.upsertEffect(TimedEffect("item:frozen_trout_smoke", "氷結トラウトスモーク(冷気・氷生抵+1)", unit.id, 999))
        }
        // OPB ソレイユ［太陽の子］（OPB p.27, 123）：日中(06:00〜17:59)は「精神効果属性」への生命・精神抵抗+4、夜間は-4（※全属性ではなく精神効果属性限定！）
        if (sheet.race.contains("ソレイユ") && !sheet.race.contains("ナイトメア")) {
            val hour = db?.let { com.example.sw25floating.world.RaxiaCalendarState.fromJson(it.getKv("raxia_world_calendar_v1", "")).hour } ?: 12
            val delta = if (hour in 6..17) 4 else -4
            val label = if (delta > 0) "太陽の子:日中(対精神効果+4)" else "太陽の子:夜間(対精神効果-4)"
            unit.upsertEffect(TimedEffect("race:soleil_sun", label, unit.id, 999, attribute = if (delta > 0) "sun_day" else "sun_night"))
        }
        units.add(unit)
        // 契約中の騎獣・作成済みゴーレムを連動味方ユニットとして自動展開
        if (sheet.mountConfig.enabled && sheet.mountConfig.mountId.isNotBlank()) {
            spawnLinkedMountForSheet(sheet, unit)
        }
        if (sheet.golemConfig.enabled && sheet.golemConfig.golemMonsterId.isNotBlank() && sheet.skillLevel("lvCon") >= 3) {
            spawnLinkedGolemForSheet(sheet, unit, isInstantSummon = false)
        }
        if (sheet.undeadConfig.enabled && sheet.undeadConfig.undeadMonsterId.isNotBlank() && sheet.skillLevel("lvCon") >= 3) {
            spawnLinkedUndeadForSheet(sheet, unit, isInstantSummon = false)
        }
        return unit
    }

    fun addSamplePartyIfEmpty() {
        if (allies().isNotEmpty()) return
        val fighter = CharacterSheet(
            characterName = "ウォルフ(戦士)",
            race = "人間",
            sttBaseTec = 7, sttBasePhy = 9, sttBaseSpi = 6,
            sttBaseA = 8, sttBaseB = 6, sttBaseC = 9, sttBaseD = 8, sttBaseE = 6, sttBaseF = 6,
            skills = mapOf("lvFig" to 2, "lvSco" to 1, "lvEnh" to 1),
            featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
            artSlots = mapOf("練技" to listOf("【キャッツアイ】")),
            weapons = listOf(WeaponEntry(name = "バスタードソード", usage = "2H", k = 17, critical = 10, skillKey = "lvFig")),
            armors = listOf(ArmorEntry(name = "ハードレザー", defPoint = 4))
        )
        val mage = CharacterSheet(
            characterName = "リーナ(魔術師)",
            race = "エルフ",
            faith = "“太陽神”ティダン",
            sttBaseTec = 9, sttBasePhy = 5, sttBaseSpi = 10,
            sttBaseA = 6, sttBaseB = 6, sttBaseC = 5, sttBaseD = 6, sttBaseE = 10, sttBaseF = 8,
            skills = mapOf("lvSor" to 2, "lvSag" to 2),
            featSlots = mapOf("1" to "《ターゲッティング》"),
            weapons = listOf(WeaponEntry(name = "メイジスタッフ", usage = "2H", k = 10, critical = 12, category = "スタッフ", skillKey = "lvSor")),
            armors = listOf(ArmorEntry(name = "ソフトレザー", defPoint = 3))
        )
        addAllyFromSheet(fighter)
        addAllyFromSheet(mage)
    }

    // =========================================================================
    // 敵魔物生成（知能・特殊能力・攻撃障害・飛翔・属性耐性・毒等を完全解析）
    // =========================================================================
    fun addEnemyFromMonster(monster: MasterMonster, count: Int = 1, swordShards: Int = 0, skyAdaptedStacks: Int = 0) {
        val shardBonusRes = when {
            swordShards <= 0 -> 0
            swordShards <= 5 -> 1
            swordShards <= 10 -> 2
            swordShards <= 15 -> 3
            else -> 4
        }
        val existingSame = enemies().count { it.name.startsWith(monster.name) }
        val parsedTraits = MonsterAiEngine.parsePassiveTraits(monster)

        repeat(count.coerceIn(1, 10)) { idx ->
            val labelIdx = existingSame + idx
            val suffix = if (count == 1 && existingSame == 0) "" else ('A' + (labelIdx % 26)).toString()
            val partTotalCount = monster.parts.sumOf { it.partCount.coerceAtLeast(1) }.coerceAtLeast(1)
            val hpBonusPerPart = (swordShards * 5) / partTotalCount + if (partTotalCount == 1) 0 else (swordShards * 5).coerceAtLeast(0) / partTotalCount
            val exactShardHp = swordShards * 5
            val exactShardMp = swordShards

            val unitParts = monster.parts.flatMap { p ->
                val pCnt = p.partCount.coerceAtLeast(1)
                (1..pCnt).map { sub ->
                    val pName = if (pCnt > 1) "${p.name}$sub" else p.name
                    val maxSky = if (monster.category == "動物") ((monster.level + 4) / 5).coerceAtLeast(1) else 0
                    val effSky = skyAdaptedStacks.coerceIn(0, maxSky)
                    val mHp = ((p.hp ?: 15) + exactShardHp - effSky * 5).coerceAtLeast(1)
                    val mMp = (p.mp + exactShardMp).coerceAtLeast(0)
                    val hb = (p.hitBase ?: 0) + effSky
                    val eb = p.evaBase ?: 0
                    val baseDmgExpr = p.dmg ?: "2d"
                    val effDmgExpr = if (effSky > 0) "${baseDmgExpr}+${effSky}" else baseDmgExpr
                    UnitPart(
                        name = pName,
                        attackMethod = p.attack.ifBlank { "武器" },
                        hitBase = hb,
                        hitFixed = (p.hitFixed ?: ((p.hitBase ?: 0) + 7)) + effSky,
                        damageExpr = effDmgExpr,
                        evaBase = eb,
                        evaFixed = p.evaFixed ?: (eb + 7),
                        defPoint = p.def,
                        maxHp = mHp,
                        currentHp = mHp,
                        maxMp = mMp,
                        currentMp = mMp,
                        isCore = p.isCore || (monster.corePart.isNotBlank() && p.name == monster.corePart),
                        basePartName = p.name
                    )
                }
            }.toMutableList()

            val isRangedOrBackCaster = MonsterAiEngine.prefersBacklineDeployment(monster)
            val vitB = (monster.vitResBase ?: 0) + shardBonusRes
            val mndB = (monster.mndResBase ?: 0) + shardBonusRes
            val unit = CombatUnit(
                id = "enemy_${monster.id}_${units.size}",
                isAlly = false,
                name = (if (skyAdaptedStacks > 0 && monster.category == "動物") "【適空種×${skyAdaptedStacks.coerceAtMost(((monster.level + 4) / 5).coerceAtLeast(1))}】" else "") + "${monster.name}$suffix",
                level = monster.level,
                area = if (isRangedOrBackCaster) BasicArea.ENEMY_BACK else BasicArea.FRONTLINE,
                moveSpeedMeters = ExpertCombatRules.parseMonsterMoveMeters(monster.moveGround, monster.moveOther, monster.level),
                category = monster.category.ifBlank { "魔物" },
                intelligence = monster.intelligence.ifBlank { "人間並み" },
                perception = monster.perception.ifBlank { "五感" },
                initiativeBase = monster.initiative ?: 10,
                knowledgeBase = 0,
                notoriety = monster.notoriety ?: 8,
                weaknessVal = monster.weaknessVal,
                weaknessText = monster.weakness,
                vitResBase = vitB,
                vitResFixed = (monster.vitResFixed ?: ((monster.vitResBase ?: 0) + 7)) + shardBonusRes,
                mndResBase = mndB,
                mndResFixed = (monster.mndResFixed ?: ((monster.mndResBase ?: 0) + 7)) + shardBonusRes,
                magicPower = parsedTraits.maxMagicPower,
                magicSkillLv = parsedTraits.maxMagicLevel,
                attackKind = if (parsedTraits.hasInnateRangedAttack) "shoot" else "melee",
                weaponRange = if (parsedTraits.hasInnateRangedAttack) 2 else 0,
                hasTargeting = parsedTraits.hasTargeting,
                hasHawkEye = parsedTraits.hasHawkEye,
                hasCoverFeat = parsedTraits.hasCover,
                swordShards = swordShards,
                spoils = monster.spoils,
                parts = unitParts,
                rawAbilities = monster.abilities,
                obstacleRules = parsedTraits.obstacles,
                onHitPoisons = parsedTraits.onHitPoisons,
                flightBonus = parsedTraits.flightBonus,
                standPenaltyPartKeys = parsedTraits.standPenaltyPartKeys,
                immuneNormalWeapon = parsedTraits.immuneNormalWeapon,
                immuneBladedCrit = parsedTraits.immuneBladedCrit,
                bladedExtraDef = parsedTraits.bladedExtraDef,
                slashImpactReduce = parsedTraits.slashImpactReduce,
                immuneElements = parsedTraits.immuneElements,
                weakElements = parsedTraits.weakElements,
                immuneMindEffect = parsedTraits.immuneMindEffect,
                immuneMindWeakOnly = parsedTraits.immuneMindWeakOnly,
                immunePoisonDisease = parsedTraits.immunePoisonDisease,
                fateFlipAvailable = parsedTraits.hasFateFlip
            )
            units.add(unit)
        }
    }

    // =========================================================================
    // 戦闘準備・魔物知識判定・先制判定・初期配置
    // =========================================================================
    fun startCombatPreparation() {
        round = 1
        bonusExpFromFumble = 0
        pcAmbushActiveRound1 = false
        earnedTreasurePoints = 0
        spentTreasurePoints = 0
        expertSkirmishAreas.clear()
        phase = CombatPhase.PREP
        units.forEach {
            it.prepUsedKeys.clear()
            it.treasureUsedFlags.clear()
            it.skirmishAreaId = null
            it.effects.clear()
            it.jinki = 0
            it.prevKohoRank = 0
            it.prevKohoSystem = ""
            it.kohoInspireMaxRankNext = 0
            it.upbeat = 0; it.calm = 0; it.charm = 0
            it.activeSongName = ""
            it.geographDeployed = false
            it.myakuTen = 0; it.myakuChi = 0; it.myakuJin = 0
            it.activeGeomancies.clear()
            it.shunmyakuUsedThisTurn = false
            it.fameEmblemUsedThisBattle = false
            it.gloryEmblemUsedThisBattle = false
            it.shieldEmblemUsedThisBattle = false
            it.jinritsuUsedCountThisRound = 0
            it.flexibleCommandRounds = 0
            it.petActiveSongName = ""
            it.petSongRemainingRounds = 0
            it.loadedBullet = null
        }
        if (isExpertCombatMode) {
            terrainMap = HexTerrainMap.generate(battlefieldTheme, expertEncounterDistanceM)
            ExpertCombatRules.deployInitial2dFormation(units, expertEncounterDistanceM, terrainMap, deployFormationStyle)
            log("========== 熟練戦闘開始（2D SRPG盤面 / ET p.68〜81） ==========")
            log("【1.1 陣営確認】味方 ${allies().size}名 vs 敵 ${enemies().size}体 ｜ 初期遭遇距離: ${expertEncounterDistanceM}m")
        } else {
            log("========== 戦闘開始 ==========")
            log("【1.1 陣営確認】味方 ${allies().size}名 vs 敵 ${enemies().size}体")
        }
        val enhancedEnemies = enemies().filter { it.treasureEnhancements.isNotEmpty() }
        if (enhancedEnemies.isNotEmpty()) {
            val sumTp = enhancedEnemies.sumOf { e -> e.treasureEnhancements.sumOf { it.points } }
            log("💎 【ETトレジャー強化魔物】${enhancedEnemies.joinToString("、") { "${it.name}(${it.treasureEnhancements.joinToString("/") { enh -> enh.displayBadge() }})" }} [撃破時計 ${sumTp}TP]")
        }
        log("【1.2 戦闘準備】△戦闘準備で使える練技・魔法・賦術や《かばう》宣言を行い、「魔物知識・先制判定を実行」を押してください。")
    }

    /**
     * 熟練戦闘選択ルール：PCによる不意打ち（ET p.80）
     */
    fun runExpertPcAmbush(pcMoveBonus: Int): Boolean {
        val (ok, lines) = ExpertCombatRules.executePcAmbushCheck(
            units = units,
            encounterDistM = expertEncounterDistanceM,
            pcMoveBonus = pcMoveBonus,
            useEnemyFixed = useMonsterFixedValue,
            random = random,
            onFumble = { pc -> awardPcFumbleExp(pc, "不意打ち隠密判定") }
        )
        lines.forEach { log(it) }
        pcAmbushActiveRound1 = ok
        runKnowledgeAndInitiative(forceAllyFirstByAmbush = ok)
        return ok
    }

    fun setAllyInitial2dPosition(unit: CombatUnit, newX: Double, newY: Double): String? {
        if (!unit.isAlly) return "味方キャラクターのみ初期ヘクスを変更できます。"
        val nq = kotlin.math.round(newX).toInt()
        val nr = kotlin.math.round(newY).toInt()
        if (!terrainMap.isPassable(nq, nr, unit.flightBonus > 0)) {
            return "そのマスは【${terrainMap.tileAt(nq, nr).label}】のため初期配置できません。"
        }
        for (e in enemies()) {
            val d = HexCoord.distance(nq, nr, e.hexQ, e.hexR)
            if (d < expertEncounterDistanceM) {
                return "初期配置では全ての敵から遭遇距離(${expertEncounterDistanceM}m＝${expertEncounterDistanceM}ヘクス)以上離れる必要があります（${e.name} まで ${d}m：ET p.70）。"
            }
        }
        if (units.any { it.id != unit.id && it.isActiveOnField() && it.companionType != "fellow" && it.hexQ == nq && it.hexR == nr }) {
            return "そのヘクス Hex($nq,$nr) には既に他の味方が配置されています。"
        }
        unit.setHexCoord(nq, nr, expertEncounterDistanceM)
        unit.initialDeployHexQ = nq; unit.initialDeployHexR = nr
        unit.turnStartHexQ = nq; unit.turnStartHexR = nr
        if (unit.isMounted) {
            units.filter { it.companionType == "mount" && it.ownerUnitId == unit.id }.forEach {
                it.setHexCoord(nq, nr, expertEncounterDistanceM)
                it.initialDeployHexQ = nq; it.initialDeployHexR = nr
            }
        }
        ExpertCombatRules.assignSnappedDisplayHexes(units, expertSkirmishAreas, terrainMap)
        log("  📍 初期ヘクス変更: ${unit.name} → Hex($nq, $nr)")
        return null
    }

    fun confirmSecondPrepAndBeginRound1() {
        log("【1.6 第二戦闘準備完了】2D盤面での位置確定後の準備を終え、第1ラウンドを開始します！")
        beginRound(1)
    }

    fun runKnowledgeAndInitiative(forceAllyFirstByAmbush: Boolean = false) {
        phase = CombatPhase.CHECK_KNOWLEDGE_INIT
        log("--- 【1.3 魔物知識判定】 ---")
        val loreCheckers = allies().filter { it.isActiveOnField() && (it.skillLv("lvSag") > 0 || it.skillLv("lvRid") > 0 || it.knowledgeBase > 0) }
        if (loreCheckers.isEmpty()) {
            log("  魔物知識判定を行えるPC（セージ／ライダー）がいません。")
        } else {
            data class LoreRoll(val unit: CombatUnit, val achieved: Int, val isSixZoro: Boolean, val canWeak: Boolean, val hasExploit: Boolean)
            val rolls = loreCheckers.map { u ->
                val prepBonus = u.effects.filter { it.sourceKey.startsWith("prep_lore") }.sumOf { it.hitMod }
                val (d1, d2) = roll2d6()
                val sum = d1 + d2
                if (sum == 2) awardPcFumbleExp(u, "魔物知識判定")
                val ach = if (sum == 2) 0 else u.knowledgeBase + prepBonus + sum
                val modeTag = if (u.canReadWeakness) "セージ" else "ライダー(弱点不可)"
                log("  ${u.name}[$modeTag]: 基準値${u.knowledgeBase + prepBonus}+($d1,$d2)=$ach" +
                    when (sum) {
                        2 -> "【1ゾロ自動失敗！(経験点+50)】"
                        12 -> "【6ゾロ自動成功！】"
                        else -> ""
                    })
                LoreRoll(u, ach, sum == 12, u.canReadWeakness, u.hasWeaknessExploitFeat)
            }
            for (e in enemies()) {
                val demonBonus: Int = if (
                    e.category.contains("魔神") &&
                    allies().any { u -> u.prepUsedKeys.contains("magic:ディスクローズ・デーモン") }
                ) 2 else 0
                val known = rolls.any { it.isSixZoro || it.achieved + demonBonus >= e.notoriety }
                val etWeakAdd = e.treasureEnhancements
                    .filter { it.kind == EpicTreasuryCatalog.TreasureEnhanceKind.WEAKNESS_UP }
                    .sumOf { it.kind.effectMagnitude(it.points) }
                val effWeakVal = e.weaknessVal?.let { it + etWeakAdd }
                val weakRolls = rolls.filter { it.canWeak && effWeakVal != null && (it.isSixZoro || it.achieved + demonBonus >= effWeakVal) }
                val weak = weakRolls.isNotEmpty()
                val exploit = weakRolls.any { it.hasExploit }
                e.knowledgeKnown = known
                e.weaknessRevealed = weak
                e.weaknessDoubled = exploit
                val status = when {
                    weak -> "弱点看破${if (exploit) "《×2倍！》" else ""}！（${e.weaknessText} / 知能:${e.intelligence}）"
                    known -> "正体判明（知名度${e.notoriety} / 知能:${e.intelligence}）"
                    else -> "不明（知名度${e.notoriety}未満）"
                }
                log("  → ${e.name}: $status")
            }
        }

        // OPB p.124 ウィークリング［蛮族の身体］弱点隠蔽判定（戦闘準備：受動側PC［冒険者Lv+知力B］ vs 能動側敵［知能:人間並み/高い の魔力またはセージ相当基準値］）
        val weaklingAllies = allies().filter { it.isActiveOnField() && it.race.contains("ウィークリング") && it.pcRacialWeakness.isNotBlank() }
        if (weaklingAllies.isNotEmpty()) {
            log("--- 【1.3b ウィークリング弱点隠蔽判定（OPB p.124）】 ---")
            val smartEnemies = enemies().filter { it.intelligence in setOf("人間並み", "高い") }
            if (smartEnemies.isEmpty()) {
                weaklingAllies.forEach { w ->
                    w.pcWeaknessConcealed = true
                    log("  🎭 ${w.name}: 敵にウィークリングの特徴を識別できる知能（人間並み／高い）を持つ者がいないため弱点隠蔽成功！")
                }
            } else {
                val topEnemy = smartEnemies.maxByOrNull { maxOf(it.magicPower, it.level + 2) }!!
                val enemyBase = maxOf(topEnemy.magicPower, topEnemy.level + 2)
                val enemyAch = if (useMonsterFixedValue) enemyBase + 7 else (enemyBase + roll2d6().let { it.first + it.second })
                for (w in weaklingAllies) {
                    val wBase = w.level + w.intB
                    val (d1, d2) = roll2d6()
                    val s = d1 + d2
                    if (s == 2) awardPcFumbleExp(w, "弱点隠蔽判定")
                    val wAch = if (s == 2) 0 else wBase + s
                    val concealed = (s == 12) || (s != 2 && wAch >= enemyAch) // 受動側優先
                    w.pcWeaknessConcealed = concealed
                    if (concealed) {
                        log("  🎭 ${w.name}: 隠蔽達成値[$wBase+($d1,$d2)=$wAch] ≥ ${topEnemy.name}見識[$enemyAch] → 【隠蔽成功！弱点(${w.pcRacialWeakness})無効】")
                    } else {
                        log("  ⚠ ${w.name}: 隠蔽達成値[$wBase+($d1,$d2)=$wAch] < ${topEnemy.name}見識[$enemyAch] → 【正体露見！弱点(${w.pcRacialWeakness})適用】")
                    }
                }
            }
        }

        log("--- 【1.4 先制判定】 ---")
        val initCheckers = allies().filter { it.isActiveOnField() }
        val enemyMaxInit = enemies().maxOfOrNull { e ->
            val etInitAdd = e.treasureEnhancements
                .filter { it.kind == EpicTreasuryCatalog.TreasureEnhanceKind.INITIATIVE_UP }
                .sumOf { it.kind.effectMagnitude(it.points) }
            e.initiativeBase + etInitAdd
        } ?: 10
        var bestAchieved = -99
        var anySixZoro = false
        val winners = mutableListOf<CombatUnit>()

        val eligibleScouts = initCheckers.filter { it.skillLv("lvSco") > 0 || it.skillLv("lvWar") > 0 || it.initiativeBase > 0 }
            .ifEmpty { listOfNotNull(initCheckers.firstOrNull()) }

        for (u in eligibleScouts) {
            val prepInit = u.effects.filter { it.sourceKey.startsWith("prep_init") }.sumOf { it.hitMod }
            val (d1, d2) = roll2d6()
            val sum = d1 + d2
            if (sum == 2) awardPcFumbleExp(u, "先制判定")
            val ach = if (sum == 2) -99 else u.initiativeBase + prepInit + sum
            if (sum == 12) anySixZoro = true
            if (ach > bestAchieved) bestAchieved = ach
            if (sum == 12 || (sum != 2 && ach >= enemyMaxInit)) winners.add(u)
            val rollStr = when (sum) {
                2 -> "1ゾロ(自動失敗・経験点+50)"
                12 -> "$ach【6ゾロ自動成功！】"
                else -> "$ach"
            }
            log("  ${u.name}: 基準値${u.initiativeBase + prepInit}+($d1,$d2) = $rollStr")
        }
        // メイガスアーツ p.24: 魔物データの先制値「以上」で先制獲得
        allyFirst = forceAllyFirstByAmbush || anySixZoro || bestAchieved >= enemyMaxInit
        log("  敵陣営先制値 $enemyMaxInit → " + when {
            forceAllyFirstByAmbush -> "🥷 不意打ち成功によりPC陣営が【自動先攻】（1R敵行動不能）！"
            allyFirst -> "PC陣営が【先攻】を獲得！"
            else -> "敵陣営が【先攻】を獲得！"
        })

        // △《先陣の才覚》（メイガスアーツ p.24）：先制勝利したウォーリーダーに陣気+2
        if (allyFirst) {
            for (w in winners) {
                if (w.skillLv("lvWar") >= 5 && w.hasFeat("先陣の才覚") && w.hasWarleaderEmblem) {
                    w.jinki += 2
                    log("  🚩 ${w.name} の△《先陣の才覚》発動！ 陣気+2（現在:${w.jinki}）")
                }
            }
        }

        // 一回限りの先制・魔物知識バフを消費
        allies().forEach { u ->
            u.effects.removeAll { it.sourceKey.startsWith("prep_init") || it.sourceKey.startsWith("prep_lore") }
        }

        phase = CombatPhase.DEPLOY_FIRST
        if (isExpertCombatMode) {
            ExpertCombatRules.deployInitial2dFormation(units, expertEncounterDistanceM)
            if (!allyFirst) phase = CombatPhase.DEPLOY_SECOND
            log("【1.5 位置と距離の決定（熟練戦闘）】遭遇距離 ${expertEncounterDistanceM}m で初期2D座標へ展開しました。盤面の空マスをタップして味方の初期座標を調整できます（敵から${expertEncounterDistanceM}m以上）。")
        } else if (!allyFirst) {
            autoDeployEnemies(isFirstSide = true, opponentFrontCount = 0)
            phase = CombatPhase.DEPLOY_SECOND
            val reqFront = requiredSecondSideFrontCount(enemies().count { it.area == BasicArea.FRONTLINE })
            log("【1.5 初期配置】敵前線 ${enemies().count { it.area == BasicArea.FRONTLINE }}体。後攻PC陣営は最低 $reqFront 名を前線へ配置してください。")
        } else {
            log("【1.5 初期配置】先攻PC陣営は前線・後方を自由に決定してください（前線0名も可）。")
        }
    }

    fun requiredSecondSideFrontCount(firstSideFrontCount: Int): Int {
        val minReq = if (firstSideFrontCount <= 0) 1 else ceil(firstSideFrontCount / 2.0).toInt()
        val avail = if (allyFirst) enemies().size else combatantAllies().size
        return minReq.coerceAtMost(avail)
    }

    private fun autoDeployEnemies(isFirstSide: Boolean, opponentFrontCount: Int) {
        val es = enemies()
        val req = if (isFirstSide) 0 else max(1, ceil(opponentFrontCount / 2.0).toInt()).coerceAtMost(es.size)
        for (e in es) {
            val prefersBack = e.attackKind != "melee" || (e.magicPower > 0 && e.intelligence in setOf("人間並み", "高い", "命令を聞く"))
            e.area = if (prefersBack && es.size > 1) BasicArea.ENEMY_BACK else BasicArea.FRONTLINE
        }
        var frontCnt = es.count { it.area == BasicArea.FRONTLINE }
        if (frontCnt == 0 && es.isNotEmpty() && !(isFirstSide && es.all { it.attackKind != "melee" })) {
            es.first().area = BasicArea.FRONTLINE
            frontCnt = 1
        }
        if (frontCnt < req) {
            for (e in es.filter { it.area != BasicArea.FRONTLINE }.sortedByDescending { it.primaryPart().maxHp }) {
                e.area = BasicArea.FRONTLINE
                frontCnt++
                if (frontCnt >= req) break
            }
        }
        log("敵陣営の初期配置完了（前線:${es.count { it.area == BasicArea.FRONTLINE }}体 / 後方:${es.count { it.area == BasicArea.ENEMY_BACK }}体）")
    }

    fun confirmAllyDeployment(): String? {
        if (isExpertCombatMode) {
            for (a in combatantAllies()) {
                for (e in enemies()) {
                    val d = ExpertCombatRules.distanceMetersCeil(a.expertX, a.expertY, e.expertX, e.expertY)
                    if (d < expertEncounterDistanceM) {
                        return "${a.name} と ${e.name} の距離(${d}m)が遭遇距離(${expertEncounterDistanceM}m)未満です。"
                    }
                }
            }
            log("【1.5 2D配置確定】初期遭遇距離 ${expertEncounterDistanceM}m で両陣営の2D座標が確定しました。")
            phase = CombatPhase.SECOND_PREP
            log("【1.6 第二戦闘準備（ET p.70）】配置確定後に追加の△戦闘準備（1.2と合わせて各能力1回まで）や《かばう》を行えます。準備完了後「第1ラウンド開始」を押してください。")
            return null
        }
        val allyFront = combatantAllies().count { it.area == BasicArea.FRONTLINE }
        if (!allyFirst) {
            val req = requiredSecondSideFrontCount(enemies().count { it.area == BasicArea.FRONTLINE })
            if (allyFront < req) return "後攻側は最低 $req 名を前線エリアに配置する必要があります（現在 $allyFront 名）。"
        } else {
            autoDeployEnemies(isFirstSide = false, opponentFrontCount = allyFront)
        }
        log("PC陣営の初期配置完了（前線:${allyFront}名 / 後方:${allies().count { it.area == BasicArea.ALLY_BACK }}名）")
        beginRound(1)
        return null
    }

    // =========================================================================
    // ラウンド・手番進行管理（メイガスアーツ p.61 時間経過・楽素減衰・命脈点獲得）
    // =========================================================================
    private fun beginRound(r: Int) {
        round = r
        units.forEach { u ->
            u.hasActed = false
            u.recoveryArtUsedThisRound = false
            u.coverUsedCountThisRound = 0
            // ウォーリーダー鼓咆ランク維持チェック（前Rに鼓咆未使用ならリセット：メイガスアーツ p.21）
            if (r > 1 && !u.kohoUsedThisRound) {
                u.prevKohoRank = 0
                u.prevKohoSystem = ""
                u.kohoInspireMaxRankNext = 0
            }
            u.kohoUsedThisRound = false
            u.jinritsuUsedThisRound = false
            u.jinritsuUsedCountThisRound = 0
            if (u.flexibleCommandRounds > 0) u.flexibleCommandRounds -= 1
            u.demonActedThisRound = false
            u.rangekiUsedThisRound = false
            u.kasumetoriUsedThisRound = false
            u.usedKohoThisRoundRank = 0
        }
        // インスタント・ゴーレム／インスタント・アンデッド残り時間カウントダウン（6ラウンド）
        for (g in units.filter { it.companionType in setOf("golem", "undead") && it.isActiveOnField() && it.summonRemainingRounds < 100 }) {
            if (r > 1) {
                g.summonRemainingRounds -= 1
                if (g.summonRemainingRounds <= 0) {
                    g.excludedFromField = true
                    g.parts.forEach { it.currentHp = 0 }
                    val spName = if (g.companionType == "undead") "インスタント・アンデッド" else "インスタント・ゴーレム"
                    log("  ⏱ ${g.name}: 【$spName】の効果時間(6R)が満了し、消滅した。")
                }
            }
        }
        if (r == 1 && pcAmbushActiveRound1) {
            enemies().forEach { e ->
                e.upsertEffect(TimedEffect("et:ambush", "不意打ち驚愕(1R行動・回避不可)", "ambush", 1, isHarmful = true, actionLocked = true, evaMod = -99))
            }
        }
        if (r > 1) pcAmbushActiveRound1 = false
        log("========== 第 $round ラウンド開始 ==========")
        // 『グリフォンロード』プラトーン自動連携支援（オーレルム地方またはプラトーン編成中）
        db?.let { database ->
            val curReg = database.resolveCanonicalRegionId(database.getKv("raxia_current_party_region_id", "bullight_harves"))
            if (curReg in com.example.sw25floating.scenario.GriffonRoadCampaignEngine.AURELM_REGIONS) {
                val (pDmg, pHeal, pNames) = com.example.sw25floating.scenario.GriffonRoadCampaignEngine.computeActivePlatoonCombatAssistFromDb(database)
                if (pDmg > 0 || pHeal > 0) {
                    val foe = activeEnemies().firstOrNull()
                    if (foe != null && pDmg > 0) {
                        val fp = foe.primaryPart()
                        fp.currentHp = (fp.currentHp - pDmg).coerceAtLeast(0)
                        log("  🦅 【プラトーン支援($pNames)】${foe.name} へ確定ダメージ【$pDmg 点】！(残HP ${fp.currentHp}/${fp.maxHp})")
                        handlePostDamage(foe, fp, null)
                    }
                    if (pHeal > 0) {
                        val wounded = activeAllies().minByOrNull { it.primaryPart().currentHp.toDouble() / it.primaryPart().maxHp.coerceAtLeast(1) }
                        if (wounded != null) {
                            val wp = wounded.primaryPart()
                            val before = wp.currentHp
                            wp.currentHp = (wp.currentHp + pHeal).coerceAtMost(wp.maxHp)
                            if (wp.currentHp > before) {
                                log("  ✨ 【プラトーン神徒支援】${wounded.name} のHPを【+${wp.currentHp - before}点】回復！")
                            }
                        }
                    }
                }
            }
        }
        phase = CombatPhase.TURN_FIRST
        val firstList = if (allyFirst) activeAlliesWithFellows() else activeEnemies()
        if (allyFirst) {
            selectActiveUnit(firstList.firstOrNull())
        } else {
            activeUnitId = firstList.firstOrNull()?.id
            log("敵陣営（先攻）の手番です。「敵ターンを実行」を押してください。")
        }
    }

    fun selectActiveUnit(unit: CombatUnit?) {
        activeUnitId = unit?.id
        if (unit == null) return

        // 1. このユニットが発生させた効果の残りラウンドを1減算（メイガスアーツ p.61）
        for (target in units) {
            val expired = mutableListOf<TimedEffect>()
            for (ef in target.effects) {
                if (ef.casterId == unit.id && ef.remainingRounds < 900) {
                    ef.remainingRounds -= 1
                    if (ef.remainingRounds <= 0) expired.add(ef)
                }
            }
            if (expired.isNotEmpty()) {
                target.effects.removeAll(expired)
                log("  ⏱ ${target.name}: ${expired.joinToString("、") { it.label }} の効果が終了")
            }
        }

        // 2. 魔物のクールダウン減算（連続した手番に使用不可など）
        val cdKeys = unit.abilityCooldowns.keys.toList()
        for (k in cdKeys) {
            val next = (unit.abilityCooldowns[k] ?: 0) - 1
            if (next <= 0) unit.abilityCooldowns.remove(k) else unit.abilityCooldowns[k] = next
        }

        // 3. 手番開始時の状態リセット
        unit.fullMovePenalty = false
        unit.fullAttackActive = false
        unit.magicStrikeActive = false
        unit.defenseStanceMode = ""
        unit.stoodUpPenalty = false
        unit.coverTargetId = null
        unit.selectedDeclFeat = ""
        unit.enhancerUsedThisTurn = false
        unit.alchemyUsedThisTurn = false
        unit.geomancyUsedThisTurn = false
        unit.limitOverNextMagic = false
        unit.meleeAttackedThisTurn = false
        unit.magicCastThisTurn = false
        if (unit.hasManaRecycrystal && unit.manaRecycrystalRechargePending) {
            unit.manaRecycrystalRechargePending = false
            unit.manaRecycrystalPoints = 3
            log("  💎♻️ ${unit.name} の★〈マナリサイクリスタル〉がマナを再吸収し、3点まで自動再充填された！（ユーシズ p.106）")
        }
        unit.extraAttackUsedThisTurn = false
        unit.loadedBullet = null
        unit.movedThisTurn = MoveType.NONE
        unit.actualMovedMetersThisTurn = 0
        unit.turnStartHexQ = unit.displayHexQ
        unit.turnStartHexR = unit.displayHexR
        unit.turnMovedHexPath = emptyList()

        // 《ファストアクション》（スカウトLv7）：先攻第1ラウンドのみ主動作2回！
        val isFirstSide = (allyFirst && unit.isAlly) || (!allyFirst && !unit.isAlly)
        unit.shunmyakuUsedThisTurn = false
        val alivePartsActions = if (unit.companionType in setOf("golem", "undead")) {
            unit.parts.count { !it.isDefeated }.coerceAtLeast(1)
        } else if (unit.companionType == "mount") {
            val riderOwner = units.find { it.id == unit.ownerUnitId }
            if (riderOwner != null && !riderOwner.isMounted && !unit.mountAutonomousWhenDismounted) 0 else unit.maxTurnActionsBase
        } else {
            unit.maxTurnActionsBase
        }
        unit.remainingMainActions = if (round == 1 && isFirstSide && unit.hasFeat("ファストアクション")) 2 else alivePartsActions
        if (unit.companionType == "mount" && unit.remainingMainActions == 0) {
            log("  ※ ${unit.name} は魔動機乗り物のため、騎手が下馬中は自律行動できません。")
            unit.hasActed = true
        }

        // 4. バード楽素減衰＆バード用ペット継続歌唱（メイガスアーツ p.160-161：ペット歌唱中は奏者が演奏しなくても楽素減衰-1が発生しない！）
        if (unit.skillLv("lvBar") > 0) {
            val petSinging = unit.petActiveSongName.isNotEmpty() && unit.petSongRemainingRounds > 0
            if (petSinging) {
                applyPetSustainedSongAura(unit)
                unit.petSongRemainingRounds -= 1
                if (unit.petSongRemainingRounds <= 0) {
                    log("  🐦 ${unit.name} のペット（${unit.petActiveKind}）による【${unit.petActiveSongName}】継続歌唱(3分)が終了した。")
                    unit.petActiveSongName = ""
                    unit.petActiveKind = ""
                }
            } else if (unit.activeSongName.isEmpty() && !unit.usedFinaleLastTurn && (unit.upbeat > 0 || unit.calm > 0 || unit.charm > 0)) {
                unit.upbeat = (unit.upbeat - 1).coerceAtLeast(0)
                unit.calm = (unit.calm - 1).coerceAtLeast(0)
                unit.charm = (unit.charm - 1).coerceAtLeast(0)
                log("  ♪ ${unit.name}: 演奏途切れにより楽素-1（↑${unit.upbeat}/↓${unit.calm}/♡${unit.charm}）")
            }
            unit.usedFinaleLastTurn = false
            unit.activeSongName = ""
        }

        // 5. ジオマンサー：〈ジオグラフ〉展開中なら手番開始時に命脈点3種+1（メイガスアーツ p.9）
        if (unit.geographDeployed) {
            unit.myakuTen = (unit.myakuTen + 1).coerceAtMost(unit.geographCapTen)
            unit.myakuChi = (unit.myakuChi + 1).coerceAtMost(unit.geographCapChi)
            unit.myakuJin = (unit.myakuJin + 1).coerceAtMost(unit.geographCapJin)
            unit.movedThisTurn = MoveType.LIMITED // 展開維持中は制限移動のみ
            log("  ☯ ${unit.name}: 〈${unit.geographName}〉展開維持により命脈点+1（天${unit.myakuTen}/地${unit.myakuChi}/人${unit.myakuJin}）")
        }

        // 6. 基本戦闘の第1ラウンド前衛配置ユニットは通常移動扱い（熟練戦闘では遭遇距離を隔てた独立状態で始まるため自由移動！）
        if (!isExpertCombatMode && round == 1 && unit.area == BasicArea.FRONTLINE && !unit.geographDeployed) {
            unit.movedThisTurn = MoveType.NORMAL
            val faTag = if (unit.remainingMainActions > 1) "【ファストアクション:主動作2回】" else ""
            log("▶ ${unit.name} の手番$faTag（1R前線配置＝通常移動扱い：練技・鼓咆・賦術は可、魔法・射撃は制限移動が必要）")
        } else {
            val faTag = if (unit.remainingMainActions > 1) "【ファストアクション:主動作2回】" else ""
            log("▶ ${unit.name} の手番$faTag（現在地: ${unitLocationLabel(unit)} / 移動力:${unit.moveSpeedMeters}m）")
        }

        if (unit.isActionLocked()) {
            log("  ⛔ ${unit.name} は行動不能状態のため手番を行えません！")
        }
    }

    // =========================================================================
    // 移動処理（乱戦離脱・前線阻止・全力移動×練技/賦術/ジオグラフ排他ルール）
    // =========================================================================
    fun moveUnit(unit: CombatUnit, moveType: MoveType, targetArea: BasicArea): String {
        if (unit.companionType == "fellow") {
            unit.area = targetArea
            unit.movedThisTurn = moveType
            log("  🤝 ${unit.name}: ${areaDisplayName(targetArea)} へ移動（フェローは乱戦制限を受けず同行移動）")
            return "OK"
        }
        if (unit.isActionLocked()) return "行動不能状態のため移動できません。"
        if (unit.geographDeployed && moveType != MoveType.LIMITED) {
            return "〈ジオグラフ〉展開中は「制限移動」しか行えません（移動するには補助動作で収納してください）。"
        }
        if (moveType == MoveType.FULL && (unit.enhancerUsedThisTurn || unit.alchemyUsedThisTurn)) {
            return "練技または賦術を使用した手番には「全力移動」を選択できません（メイガスアーツ p.152/p.173）。"
        }
        if (unit.movedThisTurn != MoveType.NONE && !(round == 1 && unit.movedThisTurn == MoveType.NORMAL && targetArea == unit.area)) {
            return "この手番はすでに移動済みです（${unit.movedThisTurn.label}）。"
        }
        if (moveType == MoveType.LIMITED) {
            if (round == 1 && unit.area == BasicArea.FRONTLINE) {
                return "第1ラウンドに前線エリアへ初期配置されたキャラクターは既に通常移動済み扱いのため制限移動に変更できません。"
            }
            unit.movedThisTurn = MoveType.LIMITED
            log("  ${unit.name}: 制限移動（${areaDisplayName(unit.area)}に留まる）")
            return "OK"
        }

        val inMelee = isMeleeArea(unit.area)
        val isOwnBack = (unit.isAlly && unit.area == BasicArea.ALLY_BACK) || (!unit.isAlly && unit.area == BasicArea.ENEMY_BACK)
        if (inMelee && isOwnBack) return "自軍後方乱戦エリア（背水の陣）からは離脱・移動できません。"

        if (inMelee && !unit.hasFeat("影走り")) {
            val alliesHere = units.count { it.isAlly == unit.isAlly && it.isActiveOnField() && it.area == unit.area && it.id != unit.id }
            val enemiesHere = units.count { it.isAlly != unit.isAlly && it.isActiveOnField() && it.area == unit.area }
            val canFreeEscape = enemiesHere > 0 && alliesHere >= enemiesHere * 2
            if (!unit.withdrawPrepared && !canFreeEscape) {
                return "乱戦エリアからは移動できません（前手番に「離脱準備」を行うか、味方が敵の2倍以上、または《影走り》が必要）。"
            }
            val retreatOk = if (unit.isAlly) {
                (unit.area == BasicArea.FRONTLINE && targetArea == BasicArea.ALLY_BACK) ||
                    (unit.area == BasicArea.ENEMY_BACK && targetArea != BasicArea.ENEMY_BACK)
            } else {
                (unit.area == BasicArea.FRONTLINE && targetArea == BasicArea.ENEMY_BACK) ||
                    (unit.area == BasicArea.ALLY_BACK && targetArea != BasicArea.ALLY_BACK)
            }
            if (!retreatOk) return "乱戦離脱は後退方向へのみ移動可能です。"
        }

        val enemyFrontExists = units.any { it.isAlly != unit.isAlly && it.isActiveOnField() && it.area == BasicArea.FRONTLINE }
        val enteringEnemyBack = (unit.isAlly && targetArea == BasicArea.ENEMY_BACK) || (!unit.isAlly && targetArea == BasicArea.ALLY_BACK)
        if (enteringEnemyBack && enemyFrontExists && !unit.hasFeat("影走り")) {
            return "前線エリアに敵が残っているため、敵軍後方エリアへは進めません。"
        }

        val dist = abs(unit.area.ordinal - targetArea.ordinal)
        if (moveType == MoveType.NORMAL && dist != 1) return "通常移動は隣接エリアのみ移動できます。"
        if (moveType == MoveType.FULL) {
            if (dist != 2) return "全力移動は自軍後方↔敵軍後方（2エリア分）へ移動します。"
            if (enemyFrontExists && !unit.hasFeat("影走り")) return "前線エリアに敵がいるため全力移動はできません。"
            unit.fullMovePenalty = true
            unit.remainingMainActions = 0
            unit.hasActed = true
        }

        unit.area = targetArea
        unit.withdrawPrepared = false
        unit.movedThisTurn = moveType
        log("  ${unit.name}: ${moveType.label} → ${areaDisplayName(targetArea)}" +
            if (moveType == MoveType.FULL) "（次手番まで回避-4・主動作不可）" else "")
        return "OK"
    }

    /**
     * 熟練戦闘：2D座標 (destX, destY) への移動 ＆ 移動妨害・乱戦参加/離脱解決
     */
    fun moveUnit2d(unit: CombatUnit, moveType: MoveType, destX: Double, destY: Double, ignoreInterception: Boolean = false): String {
        val outcome = ExpertCombatRules.execute2dMovement(
            mover = unit,
            moveType = moveType,
            destX = destX,
            destY = destY,
            units = units,
            skirmishes = expertSkirmishAreas,
            ignoreInterception = ignoreInterception,
            terrainMap = terrainMap,
            currentRound = round.coerceAtLeast(1)
        )
        if (!outcome.ok) return outcome.errorMsg ?: "移動できません。"
        outcome.logLines.forEach { log(it) }
        // 騎乗中なら騎獣の2D座標も同期
        if (unit.isMounted) {
            units.filter { it.companionType == "mount" && it.ownerUnitId == unit.id }.forEach { m ->
                m.skirmishAreaId = unit.skirmishAreaId
                m.setHexCoord(unit.hexQ, unit.hexR, expertEncounterDistanceM)
            }
            ExpertCombatRules.assignSnappedDisplayHexes(units, expertSkirmishAreas, terrainMap)
        } else if (unit.companionType == "mount") {
            units.find { it.id == unit.ownerUnitId && it.isMounted }?.let { r ->
                r.skirmishAreaId = unit.skirmishAreaId
                r.setHexCoord(unit.hexQ, unit.hexR, expertEncounterDistanceM)
            }
            ExpertCombatRules.assignSnappedDisplayHexes(units, expertSkirmishAreas, terrainMap)
        }
        return "OK"
    }

    /**
     * 〈チキンベルト〉（ET p.146）：補助動作で離脱準備なしに乱戦から後方20mへ緊急射出脱出（落下20点確定ダメージ）
     */
    fun useChickenBeltEscape(unit: CombatUnit): String {
        if (!unit.hasChickenBeltItem) return "〈チキンベルト〉を装備・所持していません。"
        val dR = if (unit.isAlly) -20 else 20
        val rawQ = unit.hexQ - (dR / 2)
        val rawR = unit.hexR + dR
        val safeDest = terrainMap.nearestPassableHex(rawQ, rawR, unit.flightBonus > 0)
        val startH = HexCoord(unit.displayHexQ, unit.displayHexR)
        unit.skirmishAreaId = null
        unit.setHexCoord(safeDest.q, safeDest.r, expertEncounterDistanceM)
        unit.actualMovedMetersThisTurn = 20
        val pth = HexCoord.buildStepPath(startH.q, startH.r, safeDest.q, safeDest.r)
        unit.turnMovedHexPath = pth
        unit.lastMoveRound = round.coerceAtLeast(1)
        unit.lastMoveOriginQ = startH.q; unit.lastMoveOriginR = startH.r
        unit.lastMovedMeters = 20
        unit.lastMovedHexPath = pth
        if (!isExpertCombatMode) {
            unit.area = if (unit.isAlly) BasicArea.ALLY_BACK else BasicArea.ENEMY_BACK
        }
        ExpertCombatRules.reconcileSkirmishAreas(units, expertSkirmishAreas, ::log)
        val p = unit.primaryPart()
        p.currentHp -= 20
        log("🐔 ${unit.name} が〈チキンベルト〉を起動！ 離脱準備なしで後方20mへ吹き飛び緊急離脱！（落下確定ダメージ20点 → 残HP ${p.currentHp}/${p.maxHp}：ET p.146）")
        handlePostDamage(unit, p, unit)
        return "OK"
    }

    // =========================================================================
    // MP消費ヘルパー（《MP軽減》《マナセーブ》・強靭なる丈陣Ⅴ:魔泉・〈魔晶石〉代用）
    // =========================================================================
    fun calcAdjustedMpCost(unit: CombatUnit, baseCost: Int, magicSkillKey: String?, targetMultiplier: Int = 1, allowReduction: Boolean = true): Int {
        if (baseCost <= 0) return 0
        var single = baseCost
        if (allowReduction) {
            // メイガスアーツ p.28: 【強靭なる丈陣Ⅴ:魔泉】消費MP-5（半減より先、最低1）
            val effectReduce = unit.effects.sumOf { it.mpCostReduce }
            if (effectReduce > 0) single = max(1, single - effectReduce)

            // 《マナセーブ》（セージLv9自動習得: あらゆるMP消費-1）
            if (unit.hasFeat("マナセーブ")) single = max(1, single - 1)

            // 《MP軽減／**》（メイガスアーツ p.86: 深智魔法および練技には適用不可）
            if (magicSkillKey != null && magicSkillKey != "deep") {
                val skName = CharacterSheet.SKILL_DEF_MAP[magicSkillKey]?.name ?: ""
                if (skName.isNotEmpty() && (unit.hasFeat("MP軽減/$skName") || unit.hasFeat("MP軽減／$skName"))) {
                    single = max(1, single - 1)
                }
            }
        }
        // メイガスアーツ p.64: MP消費倍加時は先に減算してから倍加計算を行う
        return single * targetMultiplier.coerceAtLeast(1)
    }

    fun canAffordMpWithCrystal(unit: CombatUnit, requiredMp: Int, useCrystal: Boolean = true, partIdx: Int = 0): Boolean {
        if (requiredMp <= 0) return true
        val part = unit.parts.getOrNull(partIdx) ?: unit.primaryPart()
        val stdMax = if (useCrystal && unit.manaCrystals.isNotEmpty()) unit.manaCrystals.maxOrNull() ?: 0 else 0
        val recMax = if (useCrystal && unit.hasManaRecycrystal) unit.manaRecycrystalPoints else 0
        val crystalMax = maxOf(stdMax, recMax)
        return part.currentMp + crystalMax >= requiredMp
    }

    fun spendMpWithCrystal(unit: CombatUnit, requiredMp: Int, useCrystal: Boolean = true, partIdx: Int = 0): Boolean {
        if (requiredMp <= 0) return true
        val part = unit.parts.getOrNull(partIdx) ?: unit.primaryPart()
        if (!canAffordMpWithCrystal(unit, requiredMp, useCrystal, partIdx)) return false

        // 優先1: ★〈マナリサイクリスタル〉（ユーシズ p.106: 3点使い切り時に1dを振り3〜6なら砕けず次Rに3点再充填！）
        if (useCrystal && unit.hasManaRecycrystal && unit.manaRecycrystalPoints > 0 &&
            part.currentMp + unit.manaRecycrystalPoints >= requiredMp
        ) {
            val fromRec = minOf(unit.manaRecycrystalPoints, requiredMp)
            val fromSelf = requiredMp - fromRec
            part.currentMp -= fromSelf
            unit.manaRecycrystalPoints -= fromRec
            if (unit.manaRecycrystalPoints <= 0) {
                val d = roll1d6()
                if (d <= 2) {
                    unit.hasManaRecycrystal = false
                    log("  💎💥 ★〈マナリサイクリスタル〉から${fromRec}点代用 → 砕け判定1d=[$d]（1〜2）により結晶が砕け散った！（自身MP-$fromSelf）")
                } else {
                    unit.manaRecycrystalRechargePending = true
                    log("  💎♻️ ★〈マナリサイクリスタル〉から${fromRec}点代用 → 砕け判定1d=[$d]（3〜6）成功！次手番開始時に3点へ再充填！（自身MP-$fromSelf）")
                }
            } else {
                log("  💎♻️ ★〈マナリサイクリスタル〉から${fromRec}点代用（結晶残り${unit.manaRecycrystalPoints}点 / 自身MP-$fromSelf）")
            }
            return true
        }

        if (useCrystal && unit.manaCrystals.isNotEmpty() && (part.currentMp < requiredMp || unit.manaCrystals.any { it <= requiredMp })) {
            // 1動作につき魔晶石1個まで使用可（メイガスアーツ p.55-56）
            val deficit = (requiredMp - part.currentMp).coerceAtLeast(0)
            val chosenIdx = unit.manaCrystals.indexOfFirst { it >= maxOf(1, deficit) }
                .let { if (it >= 0) it else unit.manaCrystals.lastIndex }
            val crystalVal = unit.manaCrystals[chosenIdx]
            val fromCrystal = minOf(crystalVal, requiredMp)
            val remainCrystal = crystalVal - fromCrystal
            val fromSelf = requiredMp - fromCrystal
            part.currentMp -= fromSelf
            if (remainCrystal <= 0) {
                unit.manaCrystals.removeAt(chosenIdx)
                log("  💎 〈魔晶石(${crystalVal}点)〉から${fromCrystal}点代用し砕け散った（自身MP-$fromSelf）")
            } else {
                unit.manaCrystals[chosenIdx] = remainCrystal
                log("  💎 〈魔晶石〉から${fromCrystal}点代用（石残り${remainCrystal}点 / 自身MP-$fromSelf）")
            }
            return true
        }
        if (part.currentMp < requiredMp) return false
        part.currentMp -= requiredMp
        return true
    }

    // =========================================================================
    // 『魔導の学府ユーシズ』〈ボトルドール〉盤面進行＆血の絆オーラ同期（p.94-101, PDF p.138）
    // =========================================================================
    fun syncBottleDollBloodBondAuras() {
        for (u in units) {
            u.effects.removeAll { it.sourceKey.startsWith("ysz:bottle_aura_") }
        }
        for (owner in activeAllies()) {
            if (owner.bottleDollLevel <= 0 || owner.bottleDollDisabledThisBattle) continue
            val cell = com.example.sw25floating.character.MartialSchoolCatalog.BottleDollRules.resolveCell(
                owner.bottleDollLevel, owner.bottleDollPosX, owner.bottleDollPosY
            )
            if (cell.dmgUp == 0 && cell.healReceivedUp == 0) continue
            val rangeM = owner.bottleDollLevel * 10
            for (ally in activeAllies()) {
                val inRange = if (isExpertCombatMode) {
                    ExpertCombatRules.unitDistanceCeil(owner, ally, expertSkirmishAreas) <= rangeM
                } else {
                    owner.bottleDollLevel >= 3 || abs(owner.area.ordinal - ally.area.ordinal) <= 1
                }
                if (inRange) {
                    ally.upsertEffect(
                        TimedEffect(
                            sourceKey = "ysz:bottle_aura_${owner.id}",
                            label = "🧪${owner.bottleDollName}[${cell.label}]",
                            casterId = owner.id,
                            remainingRounds = 999,
                            physDmgMod = cell.dmgUp,
                            magicDmgMod = cell.dmgUp,
                            healBonus = cell.healReceivedUp
                        )
                    )
                }
            }
        }
    }

    fun advanceBottleDollOn2d6(unit: CombatUnit, diceSum: Int, checkSucceeded: Boolean, actionLabel: String) {
        if (!unit.isAlly || unit.bottleDollLevel <= 0 || unit.bottleDollDisabledThisBattle) return
        val cfg = unit.bottleDollConfig
        val lv = unit.bottleDollLevel
        var dx = 0
        var dy = 0
        var reason = ""
        if (lv <= 2) {
            if (checkSucceeded && diceSum == cfg.gachaNum1) {
                dy = 1; reason = "ガッチャ数[$diceSum]成功(↑y+1)"
            } else if (diceSum == cfg.mishaNum1) {
                dy = -1; reason = "ミィシャ数[$diceSum]一致(↓y-1)"
            }
        } else {
            if (checkSucceeded && diceSum == cfg.gachaNum1) {
                dx = 1; reason = "ガッチャ数Ⅰ[$diceSum]成功(→x+1)"
            } else if (diceSum == cfg.mishaNum1) {
                dx = -1; reason = "ミィシャ数Ⅰ[$diceSum]一致(←x-1)"
            } else if (checkSucceeded && diceSum == cfg.gachaNum2) {
                dy = 1; reason = "ガッチャ数Ⅱ[$diceSum]成功(↑y+1)"
            } else if (diceSum == cfg.mishaNum2) {
                dy = -1; reason = "ミィシャ数Ⅱ[$diceSum]一致(↓y-1)"
            }
        }
        if (dx == 0 && dy == 0) return

        val nextX = unit.bottleDollPosX + dx
        val nextY = unit.bottleDollPosY + dy
        val nextCell = com.example.sw25floating.character.MartialSchoolCatalog.BottleDollRules.resolveCell(lv, nextX, nextY)

        if (nextCell.isBust && unit.bottleDollAutoMentalGuard && unit.bottleDollMental > 0) {
            unit.bottleDollMental -= 1
            log("  🧪🛡 【ボトルドール:${unit.bottleDollName}】$actionLabel で $reason → バスト寸前のためメンタルポイント1点消費（残${unit.bottleDollMental}）で移動キャンセル！")
            return
        }

        unit.bottleDollPosX = nextX
        unit.bottleDollPosY = nextY
        if (nextCell.isBust) {
            unit.bottleDollBustCount += 1
            val bRoll = roll1d6()
            if (unit.bottleDollBustCount == 1) {
                val desc = com.example.sw25floating.character.MartialSchoolCatalog.BottleDollRules.describeBustOutcome(bRoll)
                log("  🧪💥 【ボトルドール:${unit.bottleDollName}】$reason → バスト発生！ バスト表1d=[$bRoll] ⇒ $desc")
                unit.bottleDollPosX = 0
                unit.bottleDollPosY = 0
                when (bRoll) {
                    1 -> unit.bottleDollDisabledThisBattle = true
                    2 -> {
                        val p = unit.primaryPart()
                        p.currentHp = (p.currentHp - 3).coerceAtLeast(1)
                    }
                    3 -> unit.bottleDollMental = 0
                    4 -> {
                        activeAllies().forEach {
                            it.upsertEffect(TimedEffect("ysz:bust_cheer", "暴走応援(物魔D+2)", unit.id, 1, physDmgMod = 2, magicDmgMod = 2))
                        }
                        unit.bottleDollDisabledThisBattle = true
                    }
                    5 -> {
                        val p = unit.primaryPart()
                        p.currentHp = (p.currentHp + 5).coerceAtMost(p.maxHp)
                        unit.bottleDollDisabledThisBattle = true
                    }
                    6 -> { /* スタートに戻り稼働継続 */ }
                }
            } else {
                val desc = com.example.sw25floating.character.MartialSchoolCatalog.BottleDollRules.describeDoubleBustOutcome(bRoll)
                log("  🧪💥💥 【ボトルドール:${unit.bottleDollName}】2回目のバスト → ダブルバスト表1d=[$bRoll] ⇒ $desc")
                unit.bottleDollPosX = 0
                unit.bottleDollPosY = 0
                if (bRoll <= 4) {
                    unit.bottleDollDisabledThisBattle = true
                } else {
                    unit.bottleDollMental = 0
                }
            }
            syncBottleDollBloodBondAuras()
            return
        }

        val quote = if (nextCell.starSlot > 0) " 「${cfg.quoteForStar(nextCell.starSlot)}」" else ""
        log("  🧪✨ 【ボトルドール:${unit.bottleDollName}】$reason → マス($nextX,$nextY)[${nextCell.label}]へ移動！$quote")
        if (nextCell.specialHealKey.isNotEmpty() && unit.bottleDollUsedHealKeys.add(nextCell.specialHealKey)) {
            val alliesInBond = activeAllies()
            when (nextCell.specialHealKey) {
                "MP5_ALL", "MP10_ALL" -> {
                    val amt = if (nextCell.specialHealKey == "MP10_ALL") 10 else 5
                    alliesInBond.forEach { a -> val p = a.primaryPart(); p.currentMp = (p.currentMp + amt).coerceAtMost(p.maxMp) }
                    log("    🌟 ボトルドール外周回復マス発動（1シナリオ1回）：味方全員のMP+${amt}点回復！")
                }
                "MP10_ONE", "MP15_ONE" -> {
                    val amt = if (nextCell.specialHealKey == "MP15_ONE") 15 else 10
                    val tgt = alliesInBond.minByOrNull { it.primaryPart().currentMp } ?: unit
                    val p = tgt.primaryPart(); p.currentMp = (p.currentMp + amt).coerceAtMost(p.maxMp)
                    log("    🌟 ボトルドール外周回復マス発動（1シナリオ1回）：${tgt.name} のMP+${amt}点回復！")
                }
                "HP20_ONE", "HP30_ONE" -> {
                    val amt = if (nextCell.specialHealKey == "HP30_ONE") 30 else 20
                    val tgt = alliesInBond.minByOrNull { it.primaryPart().currentHp } ?: unit
                    val p = tgt.primaryPart(); p.currentHp = (p.currentHp + amt).coerceAtMost(p.maxHp)
                    log("    🌟 ボトルドール外周回復マス発動（1シナリオ1回）：${tgt.name} のHP+${amt}点回復！")
                }
                "HP10_ALL", "HP15_ALL" -> {
                    val amt = if (nextCell.specialHealKey == "HP15_ALL") 15 else 10
                    alliesInBond.forEach { a -> val p = a.primaryPart(); p.currentHp = (p.currentHp + amt).coerceAtMost(p.maxHp) }
                    log("    🌟 ボトルドール外周回復マス発動（1シナリオ1回）：味方全員のHP+${amt}点回復！")
                }
            }
        }
        syncBottleDollBloodBondAuras()
    }

    // =========================================================================
    // 宣言特技・姿勢・かばう・消耗品
    // =========================================================================
    fun availableAttackDeclarationFeats(unit: CombatUnit): List<String> {
        if (unit.isDeclarationLocked()) return emptyList()
        val out = mutableListOf<String>()
        when {
            unit.hasFeat("全力攻撃Ⅲ") -> out.add("《全力攻撃Ⅲ》")
            unit.hasFeat("全力攻撃Ⅱ") -> out.add("《全力攻撃Ⅱ》")
            unit.hasFeat("全力攻撃Ⅰ") || unit.hasFeat("全力攻撃") -> out.add("《全力攻撃Ⅰ》")
        }
        when {
            unit.hasFeat("必殺攻撃Ⅲ") -> out.add("《必殺攻撃Ⅲ》")
            unit.hasFeat("必殺攻撃Ⅱ") -> out.add("《必殺攻撃Ⅱ》")
            unit.hasFeat("必殺攻撃Ⅰ") || unit.hasFeat("必殺攻撃") -> out.add("《必殺攻撃Ⅰ》")
        }
        if (unit.hasFeat("魔力撃") && unit.magicPower > 0) out.add("《魔力撃》")
        when {
            unit.hasFeat("牽制攻撃Ⅲ") -> out.add("《牽制攻撃Ⅲ》")
            unit.hasFeat("牽制攻撃Ⅱ") -> out.add("《牽制攻撃Ⅱ》")
            unit.hasFeat("牽制攻撃Ⅰ") || unit.hasFeat("牽制攻撃") -> out.add("《牽制攻撃Ⅰ》")
        }
        when {
            unit.hasFeat("挑発攻撃Ⅱ") -> out.add("《挑発攻撃Ⅱ》")
            unit.hasFeat("挑発攻撃Ⅰ") || unit.hasFeat("挑発攻撃") -> out.add("《挑発攻撃Ⅰ》")
        }
        when {
            unit.hasFeat("鎧貫きⅢ") -> out.add("《鎧貫きⅢ》")
            unit.hasFeat("鎧貫きⅡ") -> out.add("《鎧貫きⅡ》")
            unit.hasFeat("鎧貫きⅠ") || unit.hasFeat("鎧貫き") -> out.add("《鎧貫きⅠ》")
        }
        when {
            unit.hasFeat("なぎ払いⅡ") || unit.hasFeat("薙ぎ払いⅡ") -> out.add("《なぎ払いⅡ》")
            unit.hasFeat("なぎ払いⅠ") || unit.hasFeat("薙ぎ払いⅠ") || unit.hasFeat("なぎ払い") -> out.add("《なぎ払いⅠ》")
        }
        // --- アウトロープロファイルブック（OPB）ヴァグランツ戦闘特技 ---
        when {
            unit.hasFeat("捨て身攻撃Ⅲ") -> out.add("《捨て身攻撃Ⅲ》")
            unit.hasFeat("捨て身攻撃Ⅱ") -> out.add("《捨て身攻撃Ⅱ》")
            unit.hasFeat("捨て身攻撃Ⅰ") || unit.hasFeat("捨て身攻撃") -> out.add("《捨て身攻撃Ⅰ》")
        }
        if (unit.hasFeat("露払い")) out.add("《露払い》")
        if ((unit.hasFeat("跳び蹴り") || unit.skillLv("lvGra") >= 9) &&
            unit.currentWeapon().category == "格闘" &&
            unit.movedThisTurn == MoveType.NORMAL &&
            (!isExpertCombatMode || unit.actualMovedMetersThisTurn >= 10)
        ) {
            out.add("《跳び蹴り》(10m助走:命中+1/打撃+5)")
        }
        val curW = unit.currentWeapon()
        if (curW.attackKind == "melee" && !curW.usage.contains("2H") && !unit.rangekiUsedThisRound) {
            when {
                unit.hasFeat("乱撃Ⅱ") -> out.add("《乱撃Ⅱ》")
                unit.hasFeat("乱撃Ⅰ") || unit.hasFeat("乱撃") -> out.add("《乱撃Ⅰ》")
            }
        }
        if (unit.equippedShieldReqStr >= 0 && curW.attackKind == "melee") {
            when {
                unit.hasFeat("シールドバッシュⅡ") -> out.add("《シールドバッシュⅡ》")
                unit.hasFeat("シールドバッシュⅠ") || unit.hasFeat("シールドバッシュ") -> out.add("《シールドバッシュⅠ》")
            }
        }
        when {
            unit.hasFeat("シャドウステップⅡ") -> {
                out.add("《シャドウステップⅡ》(効果1:回避失敗時+1振り直し)")
                if (curW.attackKind == "melee") out.add("《シャドウステップⅡ》(効果2:部位数優勢で近接D+4)")
            }
            unit.hasFeat("シャドウステップⅠ") || unit.hasFeat("シャドウステップ") -> {
                out.add("《シャドウステップⅠ》(効果1:回避失敗時振り直し)")
                if (curW.attackKind == "melee") out.add("《シャドウステップⅠ》(効果2:部位数優勢で近接D+2)")
            }
        }
        if (unit.hasFeat("クイックキャスト")) out.add("《クイックキャスト》")
        when {
            unit.hasFeat("カニングキャストⅡ") -> out.add("《カニングキャストⅡ》")
            unit.hasFeat("カニングキャストⅠ") || unit.hasFeat("カニングキャスト") -> out.add("《カニングキャストⅠ》")
        }
        if (unit.hasFeat("怒レル熊ノ一撃") && unit.currentWeapon().attackKind == "melee") {
            out.add("《怒レル熊ノ一撃》(流派秘伝:近接D+6・怯み/回避-2)")
        }
        out.add("【BM選択:部位狙い】(命中-2・狙った部位へ集中打撃)")
        if (unit.currentWeapon().attackKind == "melee") {
            out.add("【BM選択:武器破壊狙い】(命中-4・敵の次手番打撃-4)")
        }
        return out
    }

    fun toggleFullAttack(unit: CombatUnit): String {
        val feat = availableAttackDeclarationFeats(unit).firstOrNull { it.contains("全力攻撃") }
            ?: return "${unit.name} は《全力攻撃》を習得していません。"
        unit.selectedDeclFeat = if (unit.selectedDeclFeat == feat) "" else feat
        unit.fullAttackActive = unit.selectedDeclFeat.isNotEmpty()
        log("  [宣言] ${unit.name}: $feat ${if (unit.fullAttackActive) "セット" else "解除"}")
        return "OK"
    }

    fun declareDefenseStance(unit: CombatUnit, mode: String): String {
        if (!unit.hasFeat("ディフェンススタンス")) return "${unit.name} は《ディフェンススタンス》を習得していません。"
        if (unit.isDeclarationLocked()) return "宣言特技が封じられています。"
        unit.defenseStanceMode = mode
        val label = if (mode == "eva") "回避力+4" else "防護点+4"
        log("  [宣言] ${unit.name}: 《ディフェンススタンス》（$label / その他判定-4）")
        return "OK"
    }

    fun standUp(unit: CombatUnit): String {
        if (!unit.isProne) return "転倒していません。"
        unit.isProne = false
        unit.stoodUpPenalty = true
        log("  [補助] ${unit.name}: 起き上がり（この手番のあらゆる行動判定-2）")
        return "OK"
    }

    fun declareCover(unit: CombatUnit, target: CombatUnit): String {
        if (unit.isAlly && !unit.hasCoverFeat) return "${unit.name} は《かばう》を習得していません。"
        if (unit.isDeclarationLocked()) return "宣言特技が封じられています。"
        unit.coverTargetId = target.id
        unit.coverMaxCount = if (unit.hasFeat("かばうⅡ")) 3 else 1
        log("  [宣言] ${unit.name}: 《かばう》→ ${target.name}（同エリア内で最大${unit.coverMaxCount}回身代わり）")
        return "OK"
    }

    fun prepareWithdraw(unit: CombatUnit): String {
        if (!isMeleeArea(unit.area)) return "乱戦エリア内にいません。"
        unit.withdrawPrepared = true
        consumeMainAction(unit)
        log("  [主動作] ${unit.name}: 乱戦エリアからの離脱準備（次手番まで回避-4）")
        return "OK"
    }

    fun useCombatPotion(unit: CombatUnit, potionName: String, target: CombatUnit): String {
        val count = unit.combatPotions[potionName] ?: 0
        if (count <= 0) return "〈$potionName〉を所持していません。"
        val isAux = unit.hasFeat("ポーションマスター")
        if (!isAux && unit.remainingMainActions <= 0) return "主動作が残っていません。"
        if (unit.area != target.area) return "同じエリア内のキャラクターにしか使用できません。"

        unit.combatPotions[potionName] = count - 1
        if ((unit.combatPotions[potionName] ?: 0) <= 0) unit.combatPotions.remove(potionName)
        val ranBonus = unit.skillLv("lvRan") + (if (unit.skillLv("lvRan") > 0) unit.intB else 0)
        val tPart = target.primaryPart()

        when (potionName) {
            "ヒーリングポーション", "ヒーリングポーション+1", "トリートポーション" -> {
                val k = when (potionName) {
                    "トリートポーション" -> 30
                    else -> 20
                }
                val extra = if (potionName.contains("+1")) 1 else 0
                val res = calculator.calculate(k, 13, ranBonus + extra, random)
                if (res.isFumble) awardPcFumbleExp(unit, "$potionName(威力表)")
                val heal = (if (res.isFumble) 0 else res.totalDamage) + target.effects.sumOf { it.healBonus }
                val rollInfo = formatRatingSteps(res, k, 13, ranBonus + extra, "威力表")
                val before = tPart.currentHp
                tPart.currentHp = (tPart.currentHp + heal).coerceAtMost(tPart.maxHp)
                log("  🧪 [${if (isAux) "補助" else "主動作"}] ${unit.name} → ${target.name} に〈$potionName〉($rollInfo) → HP+$heal ($before→${tPart.currentHp}/${tPart.maxHp})")
            }
            "アウェイクポーション" -> {
                if (tPart.currentHp <= 0) tPart.currentHp = 1
                target.effects.removeAll { it.actionLocked }
                log("  🧪 [${if (isAux) "補助" else "主動作"}] ${unit.name} → ${target.name} に〈アウェイクポーション〉使用！ 気絶からHP1で覚醒！")
            }
            "魔香水" -> {
                val res = calculator.calculate(0, 13, ranBonus, random)
                if (res.isFumble) awardPcFumbleExp(unit, "魔香水(威力表)")
                val mpHeal = (if (res.isFumble) 0 else res.totalDamage).coerceAtLeast(1)
                val before = tPart.currentMp
                tPart.currentMp = (tPart.currentMp + mpHeal).coerceAtMost(tPart.maxMp)
                log("  🧪 [${if (isAux) "補助" else "主動作"}] ${unit.name} → ${target.name} に〈魔香水〉使用！ MP+$mpHeal ($before→${tPart.currentMp}/${tPart.maxMp})")
            }
            "リペアテープ" -> {
                if (!target.category.contains("魔動機") && !target.race.contains("ルーンフォーク")) {
                    unit.combatPotions[potionName] = count
                    return "〈リペアテープ〉は魔動機騎獣またはルーンフォークにのみ使用できます。"
                }
                val magBonus = unit.skillLv("lvMag") + (if (unit.skillLv("lvMag") > 0) unit.intB else 0)
                val res = calculator.calculate(20, 13, maxOf(magBonus, ranBonus), random)
                if (res.isFumble) awardPcFumbleExp(unit, "リペアテープ(威力表)")
                val heal = if (res.isFumble) 0 else res.totalDamage
                val before = tPart.currentHp
                tPart.currentHp = (tPart.currentHp + heal).coerceAtMost(tPart.maxHp)
                log("  🔧 [${if (isAux) "補助" else "主動作"}] ${unit.name} → ${target.name} に〈リペアテープ〉使用！ HP+$heal ($before→${tPart.currentHp}/${tPart.maxHp})")
            }
        }
        if (!isAux) consumeMainAction(unit)
        return "OK"
    }

    // =========================================================================
    // 1レベル1習得系の技（練技・呪歌/終律・賦術・相域・鼓咆/陣率・騎芸）厳密実行
    // =========================================================================

    /**
     * 1. エンハンサー【練技】（習得済み learnedEnhancerArts のみ使用可能！ メイガスアーツ p.152-156）
     */
    fun useEnhancerArt(unit: CombatUnit, artNameRaw: String, isPrep: Boolean = false): String {
        val clean = artNameRaw.removePrefix("【").removeSuffix("】").trim()
        val learned = unit.learnedEnhancerArts.firstOrNull { it.name.removePrefix("【").removeSuffix("】").trim() == clean }
            ?: return "【$clean】は習得していません（エンハンサーLv.${unit.skillLv("lvEnh")} 習得数:${unit.learnedEnhancerArts.size}）。"

        if (!isPrep && unit.movedThisTurn == MoveType.FULL) {
            return "全力移動を行った手番に練技は使用できません（メイガスアーツ p.152）。"
        }
        if (isPrep) {
            val prepAllowed = setOf(
                "アンチボディ", "ガゼルフット", "ストロングブラッド", "ビートルスキン", "メディテーション",
                "ケンタウロスレッグ", "スフィンクスノレッジ", "カメレオンカムフラージュ", "クラーケンスタビリティ",
                "ジィプロフェシー", "トロールバイタル"
            )
            if (clean !in prepAllowed) {
                return "練技【$clean】は△マークがないため「戦闘準備」では使用できません。"
            }
            if (!unit.prepUsedKeys.add("art:$clean")) {
                return "戦闘準備で同じ練技【$clean】は既に1回使用済みです。"
            }
        }
        if (clean == "リカバリィ" && unit.recoveryArtUsedThisRound) {
            return "練技【リカバリィ】は1ラウンドに1回しか使用できません。"
        }

        // 《練体の極意》習得時は練技MP消費-1（3 -> 2）、《マナセーブ》も有効（《MP軽減/**》は対象外: MA p.153）
        var mpCost = 3
        if (unit.hasFeat("練体の極意")) mpCost -= 1
        mpCost = calcAdjustedMpCost(unit, mpCost, magicSkillKey = null, allowReduction = true)

        if (!spendMpWithCrystal(unit, mpCost)) {
            return "MPが不足しています（必要:$mpCost / 残:${unit.primaryPart().currentMp}）。"
        }

        unit.enhancerUsedThisTurn = true
        val enhLv = unit.skillLv("lvEnh").coerceAtLeast(1)
        val part = unit.primaryPart()

        when (clean) {
            "キャッツアイ" -> unit.upsertEffect(TimedEffect("art:キャッツアイ", "キャッツアイ(命中+1)", unit.id, 3, hitMod = 1))
            "ガゼルフット" -> unit.upsertEffect(TimedEffect("art:ガゼルフット", "ガゼルフット(回避+1)", unit.id, 3, evaMod = 1))
            "ビートルスキン" -> unit.upsertEffect(TimedEffect("art:ビートルスキン", "ビートルスキン(防護+2)", unit.id, 3, defMod = 2))
            "マッスルベアー" -> unit.upsertEffect(TimedEffect("art:マッスルベアー", "マッスルベアー(筋B+2)", unit.id, 3, physDmgMod = 2))
            "アンチボディ" -> unit.upsertEffect(TimedEffect("art:アンチボディ", "アンチボディ(毒病抵抗+4)", unit.id, 3, vitResMod = 4, mndResMod = 4))
            "メディテーション" -> unit.upsertEffect(TimedEffect("art:メディテーション", "メディテーション(精神抵抗+4)", unit.id, 3, mndResMod = 4))
            "ストロングブラッド" -> unit.upsertEffect(
                TimedEffect("art:ストロングブラッド", "ストロングブラッド(炎氷-5)", unit.id, 3, elementReduce = mapOf("炎" to 5, "水・氷" to 5))
            )
            "ドラゴンテイル" -> unit.upsertEffect(TimedEffect("art:ドラゴンテイル", "ドラゴンテイル(命中+1/D+2)", unit.id, 18, hitMod = 1, physDmgMod = 2))
            "ケンタウロスレッグ" -> unit.upsertEffect(TimedEffect("art:ケンタウロスレッグ", "ケンタウロスレッグ(敏捷+6)", unit.id, 1, evaMod = 1))
            "ジャイアントアーム" -> unit.upsertEffect(TimedEffect("art:ジャイアントアーム", "ジャイアントアーム(筋力+12)", unit.id, 1, physDmgMod = 2))
            "スフィンクスノレッジ" -> unit.upsertEffect(
                TimedEffect("art:スフィンクスノレッジ", "スフィンクスノレッジ(知力+6)", unit.id, 1, magicPowerMod = 1, magicCastMod = 1)
            )
            "デーモンフィンガー" -> unit.upsertEffect(TimedEffect("art:デーモンフィンガー", "デーモンフィンガー(器用+6)", unit.id, 1, hitMod = 1))
            "ファイアブレス" -> unit.upsertEffect(TimedEffect("art:ファイアブレス", "ファイアブレス待機", unit.id, 3))
            "リカバリィ" -> {
                unit.recoveryArtUsedThisRound = true
                val heal = enhLv + unit.effects.sumOf { it.healBonus }
                val before = part.currentHp
                part.currentHp = (part.currentHp + heal).coerceAtMost(part.maxHp)
                log("  [練技] ${unit.name}: 【リカバリィ】(MP-$mpCost) → HP+$heal ($before→${part.currentHp}/${part.maxHp})")
                return "OK"
            }
            "ワイドウィング" -> unit.upsertEffect(TimedEffect("art:ワイドウィング", "ワイドウィング(飛行:近接命回+1)", unit.id, 18))
            "ジィプロフェシー" -> {
                unit.upsertEffect(TimedEffect("prep_init:ジィプロフェシー", "ジィプロフェシー(先制+2)", unit.id, 18, hitMod = 2))
            }
            "トロールバイタル" -> unit.upsertEffect(TimedEffect("art:トロールバイタル", "トロールバイタル(魔法被D-4)", unit.id, 3, magicReduce = 4))
            "フェンリルバイト" -> unit.upsertEffect(TimedEffect("art:フェンリルバイト", "フェンリルバイト(牙追撃)", unit.id, 18, hitMod = 1, physDmgMod = 2))
            "ヘルシーボディ" -> {
                val removed = unit.effects.firstOrNull { it.isHarmful }
                if (removed != null) {
                    unit.effects.remove(removed)
                    log("  [練技] ${unit.name}: 【ヘルシーボディ】(MP-$mpCost) → 「${removed.label}」を解除！")
                } else {
                    log("  [練技] ${unit.name}: 【ヘルシーボディ】(MP-$mpCost) → 解除すべき不利効果なし")
                }
                return "OK"
            }
            else -> unit.upsertEffect(TimedEffect("art:$clean", "$clean(${learned.summary})", unit.id, 3))
        }
        log("  [練技] ${unit.name}: 【$clean】使用（MP-$mpCost / ${learned.summary}）")
        return "OK"
    }

    /**
     * 練技【ファイアブレス】による主動作攻撃（メイガスアーツ p.155）
     */
    fun performEnhancerFireBreath(attacker: CombatUnit, targetArea: BasicArea): String {
        if (attacker.effects.none { it.sourceKey == "art:ファイアブレス" }) {
            return "先に補助動作で練技【ファイアブレス】を使用してください。"
        }
        val targets = if (isExpertCombatMode) {
            val nearest = activeEnemies().minByOrNull { ExpertCombatRules.unitDistanceCeil(attacker, it, expertSkirmishAreas) }
                ?: return "射程内に敵がいません。"
            val d = ExpertCombatRules.unitDistanceCeil(attacker, nearest, expertSkirmishAreas)
            if (d > 10) return "【ファイアブレス】の射程は10mです（最も近い敵まで ${d}m）。"
            ExpertCombatRules.collectCircularAoeTargets(attacker, nearest.expertX, nearest.expertY, 3, units, expertSkirmishAreas, excludeSide = true).take(5)
        } else {
            if (abs(attacker.area.ordinal - targetArea.ordinal) > 1) return "射程1（隣接エリア）までしか届きません。"
            activeEnemies().filter { it.area == targetArea }.take(5)
        }
        if (targets.isEmpty()) return "対象エリアに敵がいません。"

        val basePower = attacker.skillLv("lvEnh") + attacker.intB
        val (d1, d2) = roll2d6()
        val sum = d1 + d2
        val ach = basePower + attacker.totalHitMod(false) + sum
        log("🔥 ${attacker.name} の【ファイアブレス】！(基準値$basePower+($d1,$d2)=$ach)")
        if (sum == 2) {
            awardPcFumbleExp(attacker, "練技ファイアブレス判定")
            log("  【1ゾロ自動失敗！】（経験点+50）")
            consumeMainAction(attacker)
            return "FUMBLE"
        }
        for (t in targets) {
            val resVal = resolveResistance(t, isMind = true)
            val resisted = sum != 12 && resVal >= ach
            val crit = if (resisted) 13 else 10
            val dmgRes = calculator.calculate(10, crit, basePower, random)
            if (dmgRes.isFumble) {
                awardPcFumbleExp(attacker, "練技ファイアブレス威力")
                log("  → ${t.name}: 威力表k10 1ゾロ（ダメージ0・経験点+50）")
            } else {
                val rollInfo = formatRatingSteps(dmgRes, 10, crit, basePower, "威力表")
                var dmg = if (resisted) ceil(dmgRes.totalDamage / 2.0).toInt() else dmgRes.totalDamage
                dmg = applyMonsterElementalModifiers(t, dmg, "炎", isMagic = true)
                val p = t.primaryPart()
                p.currentHp -= dmg
                log("  → ${t.name}(${p.name}): ${if (resisted) "抵抗半減" else "直撃"} [$rollInfo] → 炎魔法D【$dmg 点】(残HP ${p.currentHp}/${p.maxHp})")
                handlePostDamage(t, p, attacker)
            }
        }
        consumeMainAction(attacker)
        return "OK"
    }

    /**
     * 2. バード【呪歌・終律】（習得済み learnedSongs のみ使用可能！ メイガスアーツ p.157-166）
     */
    fun performBardArt(bard: CombatUnit, art: MasterArt, target: CombatUnit? = null): String {
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        if (bard.learnedSongs.none { it.name.removePrefix("【").removeSuffix("】").trim() == clean }) {
            return "【$clean】は習得していません。"
        }
        if (bard.movedThisTurn == MoveType.NORMAL || bard.movedThisTurn == MoveType.FULL) {
            return "呪歌・終律は「制限移動」の手番にしか演奏できません（メイガスアーツ p.158）。"
        }
        if (!bard.hasInstrument) return "楽器を所持・装備していないため演奏できません。"
        if (bard.movedThisTurn == MoveType.NONE) bard.movedThisTurn = MoveType.LIMITED

        val bardLv = bard.skillLv("lvBar").coerceAtLeast(1)
        val souRyoku = bardLv + bard.mndB

        if (art.artType == "終律") {
            // 終律の楽素コスト判定（メイガスアーツ p.165-166）
            val (reqUp, reqCalm, reqCharm) = finaleRakusoCost(clean)
            if (bard.upbeat < reqUp || bard.calm < reqCalm || bard.charm < reqCharm) {
                return "楽素が不足しています（必要: ↑$reqUp ↓$reqCalm ♡$reqCharm / 現在: ↑${bard.upbeat} ↓${bard.calm} ♡${bard.charm}）。"
            }
            bard.upbeat -= reqUp
            bard.calm -= reqCalm
            bard.charm -= reqCharm
            bard.usedFinaleLastTurn = true

            val (d1, d2) = roll2d6()
            val sum = d1 + d2
            val ach = souRyoku + sum
            log("🎵 ${bard.name} は【$clean】を奏でた！(演奏判定:$souRyoku+($d1,$d2)=$ach / 残り楽素 ↑${bard.upbeat}/↓${bard.calm}/♡${bard.charm})")
            if (sum == 2) {
                awardPcFumbleExp(bard, "終律演奏判定")
                log("  【1ゾロ自動失敗！】（経験点+50）")
                consumeMainAction(bard)
                return "FUMBLE"
            }

            val maxTargets = when {
                art.level >= 10 -> 5
                art.level >= 5 -> 3
                else -> 1
            }
            val isHealHp = clean in setOf("終律:夏の生命", "終律:草原の息吹", "終律:白日の暖")
            val isHealMp = clean in setOf("終律:秋の実り", "終律:華の宴", "終律:蒼月の光")
            val k = when (clean) {
                "終律:秋の実り" -> 0
                "終律:春の強風", "終律:冬の寒風", "終律:華の宴" -> 10
                "終律:夏の生命", "終律:獣の咆吼", "終律:蛇穴の苦鳴", "終律:蒼月の光" -> 20
                "終律:草原の息吹", "終律:火竜の舞", "終律:水竜の轟" -> 30
                "終律:白日の暖" -> 40
                else -> 20
            }
            val elem = when (clean) {
                "終律:春の強風" -> "風"
                "終律:冬の寒風" -> "水・氷"
                "終律:獣の咆吼" -> "衝撃"
                "終律:蛇穴の苦鳴" -> "呪い"
                "終律:火竜の舞" -> "炎"
                "終律:水竜の轟" -> "水・氷"
                else -> ""
            }

            val targets = if (isHealHp || isHealMp) {
                val pool = activeAllies().sortedBy { if (isHealHp) it.primaryPart().currentHp else it.primaryPart().currentMp }
                if (target != null && target.isAlly) (listOf(target) + pool.filter { it.id != target.id }).take(maxTargets) else pool.take(maxTargets)
            } else {
                val pool = activeEnemies()
                if (target != null && !target.isAlly) (listOf(target) + pool.filter { it.id != target.id }).take(maxTargets) else pool.take(maxTargets)
            }

            for (t in targets) {
                val p = t.primaryPart()
                if (isHealHp || isHealMp) {
                    if (t.category in setOf("アンデッド", "魔法生物", "魔動機")) {
                        log("  → ${t.name}: [${t.category}]には効果なし")
                        continue
                    }
                    val res = calculator.calculate(k, 13, souRyoku, random)
                    if (res.isFumble) awardPcFumbleExp(bard, "終律威力")
                    val amt = if (res.isFumble) 0 else res.totalDamage
                    val rollInfo = formatRatingSteps(res, k, 13, souRyoku, "威力表")
                    if (isHealHp) {
                        val totalHeal = amt + t.effects.sumOf { it.healBonus }
                        val b = p.currentHp
                        p.currentHp = (p.currentHp + totalHeal).coerceAtMost(p.maxHp)
                        log("  → ${t.name}: [$rollInfo] → HP回復 +$totalHeal ($b→${p.currentHp}/${p.maxHp})")
                    } else {
                        val b = p.currentMp
                        p.currentMp = (p.currentMp + amt).coerceAtMost(p.maxMp)
                        log("  → ${t.name}: [$rollInfo] → MP回復 +$amt ($b→${p.currentMp}/${p.maxMp})")
                    }
                } else {
                    val resVal = resolveResistance(t, isMind = true)
                    val resisted = sum != 12 && resVal >= ach
                    val crit = if (resisted) 13 else 10
                    val dmgRes = calculator.calculate(k, crit, souRyoku, random)
                    if (dmgRes.isFumble) {
                        awardPcFumbleExp(bard, "終律威力")
                        log("  → ${t.name}: 威力表k$k 1ゾロ（ダメージ0・経験点+50）")
                    } else {
                        val rollInfo = formatRatingSteps(dmgRes, k, crit, souRyoku, "威力表")
                        var dmg = if (resisted) ceil(dmgRes.totalDamage / 2.0).toInt() else dmgRes.totalDamage
                        dmg = applyMonsterElementalModifiers(t, dmg, elem, isMagic = true)
                        p.currentHp -= dmg
                        log("  → ${t.name}(${p.name}): ${if (resisted) "抵抗半減($resVal)" else "抵抗失敗($resVal)"} [$rollInfo] → 魔法D【$dmg 点】(残HP ${p.currentHp}/${p.maxHp})")
                        handlePostDamage(t, p, bard)
                    }
                }
            }
            consumeMainAction(bard)
            return "OK"
        }

        // 呪歌（主動作・範囲効果・基礎楽素＋巧奏値以上で追加楽素：メイガスアーツ p.158, 162-164）
        val (d1, d2) = roll2d6()
        val sum = d1 + d2
        val ach = souRyoku + sum
        log("♪ ${bard.name} は呪歌【$clean】を演奏！(達成値:$souRyoku+($d1,$d2)=$ach)")
        if (sum == 2) {
            awardPcFumbleExp(bard, "呪歌演奏判定")
            log("  【1ゾロ自動失敗！】効果・楽素蓄積なし（経験点+50）")
            consumeMainAction(bard)
            return "FUMBLE"
        }

        bard.activeSongName = clean
        val reachAllAreas = bardLv >= 2
        val inScopeUnits = units.filter {
            it.isActiveOnField() && (reachAllAreas || abs(it.area.ordinal - bard.area.ordinal) <= 1)
        }

        // 呪歌効果適用
        when (clean) {
            "モラル" -> inScopeUnits.filter { it.isAlly }.forEach {
                it.upsertEffect(TimedEffect("song", "呪歌:モラル(命中+1)", bard.id, 1, hitMod = 1))
            }
            "レジスタンス" -> inScopeUnits.filter { it.isAlly }.forEach {
                it.upsertEffect(TimedEffect("song", "呪歌:レジスタンス(抵抗+1)", bard.id, 1, vitResMod = 1, mndResMod = 1))
            }
            "トランス" -> inScopeUnits.filter { it.isAlly }.forEach {
                it.upsertEffect(TimedEffect("song", "呪歌:トランス(行使+1)", bard.id, 1, magicCastMod = 1))
            }
            "アトリビュート" -> inScopeUnits.filter { it.isAlly }.forEach {
                it.upsertEffect(TimedEffect("song", "呪歌:アトリビュート(属性D+2)", bard.id, 1, magicDmgMod = 2))
            }
            "リダクション" -> if (bard.upbeat >= 2 && bard.charm >= 4) {
                inScopeUnits.filter { it.isAlly }.forEach {
                    it.upsertEffect(TimedEffect("song", "呪歌:リダクション(MP消費-1)", bard.id, 1, mpCostReduce = 1))
                }
            }
            "アンビエント" -> inScopeUnits.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (sum == 12 || resolveResistance(e, true) < ach) {
                    e.upsertEffect(TimedEffect("song", "呪歌:アンビエント(命中-1)", bard.id, 1, isHarmful = true, hitMod = -1))
                }
            }
            "バラード" -> inScopeUnits.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (sum == 12 || resolveResistance(e, true) < ach) {
                    e.upsertEffect(TimedEffect("song", "呪歌:バラード(回避-1)", bard.id, 1, isHarmful = true, evaMod = -1))
                }
            }
            "ノイズ" -> inScopeUnits.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (sum == 12 || resolveResistance(e, true) < ach) {
                    e.upsertEffect(TimedEffect("song", "呪歌:ノイズ(行使-1)", bard.id, 1, isHarmful = true, magicCastMod = -1))
                }
            }
            "ブレイク" -> inScopeUnits.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (sum == 12 || resolveResistance(e, true) < ach) {
                    e.upsertEffect(TimedEffect("song", "呪歌:ブレイク(抵抗-1)", bard.id, 1, isHarmful = true, vitResMod = -1, mndResMod = -1))
                }
            }
            "ダル" -> inScopeUnits.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (sum == 12 || resolveResistance(e, true) < ach) {
                    e.upsertEffect(TimedEffect("song", "呪歌:ダル(宣言封じ)", bard.id, 1, isHarmful = true, declarationLocked = true))
                }
            }
            "ダンス", "レイジィ" -> inScopeUnits.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (sum == 12 || resolveResistance(e, true) < ach) {
                    val d = if (clean == "ダンス") -2 else -1
                    e.upsertEffect(TimedEffect("song", "呪歌:$clean($d)", bard.id, 1, isHarmful = true, hitMod = d, evaMod = d))
                }
            }
            else -> log("  効果発動: ${art.summary}")
        }

        // 楽素の生成（extJson の bard_info.rakuso_generation を解析）
        gainRakusoFromSong(bard, art, ach, sum == 12)
        consumeMainAction(bard)
        return "OK"
    }

    private fun finaleRakusoCost(cleanName: String): Triple<Int, Int, Int> = when (cleanName) {
        "終律:春の強風" -> Triple(2, 0, 0)
        "終律:夏の生命" -> Triple(1, 0, 1)
        "終律:秋の実り" -> Triple(0, 1, 1)
        "終律:冬の寒風" -> Triple(0, 2, 0)
        "終律:獣の咆吼" -> Triple(4, 0, 0)
        "終律:草原の息吹" -> Triple(2, 0, 2)
        "終律:華の宴" -> Triple(0, 2, 2)
        "終律:蛇穴の苦鳴" -> Triple(0, 4, 0)
        "終律:火竜の舞" -> Triple(6, 0, 0)
        "終律:水竜の轟" -> Triple(0, 6, 0)
        "終律:蒼月の光" -> Triple(0, 3, 3)
        "終律:白日の暖" -> Triple(3, 0, 3)
        else -> Triple(2, 0, 0)
    }

    /**
     * メイガスアーツ p.160-161 バード用ペット（小鳥・蛙・虫）への呪歌引き継ぎ（1日3曲・最大18R・楽素自然減少防止）
     */
    fun compatiblePetsForSong(art: MasterArt): List<String> {
        return try {
            val arr = JSONObject(art.extJson).optJSONObject("bard_info")?.optJSONArray("compatible_pet") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun delegateSongToBardPet(bard: CombatUnit, art: MasterArt): String {
        if (art.artType == "終律") return "バード用ペットは終律を奏でることはできません（MA p.161）。"
        if (bard.bardPets.isEmpty()) return "バード用ペット（小鳥・蛙・虫）を編成していません。"
        if (bard.petSongsRemainingToday <= 0) return "バード用ペットが歌える回数（1日3曲まで）を使い切っています。"
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        val compat = compatiblePetsForSong(art)
        val matchedPet = bard.bardPets.firstOrNull { it in compat }
            ?: return "【$clean】は所持ペット（${bard.bardPets.joinToString("・")}）では歌えません（対応ペット:${compat.joinToString("・").ifBlank { "なし（歌唱必須）" }}）。"
        bard.petActiveSongName = clean
        bard.petActiveKind = matchedPet
        bard.petSongRemainingRounds = 18
        bard.petSongsRemainingToday -= 1
        applyPetSustainedSongAura(bard)
        log("  🐦 [補助] ${bard.name}: ペット（$matchedPet）に呪歌【$clean】を引き継がせた！（最大18R継続・楽素減衰防止 / 本日残り${bard.petSongsRemainingToday}曲）")
        return "OK"
    }

    private fun applyPetSustainedSongAura(bard: CombatUnit) {
        val songName = bard.petActiveSongName
        if (songName.isBlank()) return
        val inScope = units.filter { it.isActiveOnField() && abs(it.area.ordinal - bard.area.ordinal) <= 1 }
        val ach = if (bard.hasFeat("ハーモニー")) (bard.skillLv("lvBar") + bard.mndB + 7) else 0
        when (songName) {
            "モラル" -> inScope.filter { it.isAlly }.forEach { it.upsertEffect(TimedEffect("song", "ペット呪歌:モラル(命中+1)", bard.id, 1, hitMod = 1)) }
            "レジスタンス" -> inScope.filter { it.isAlly }.forEach { it.upsertEffect(TimedEffect("song", "ペット呪歌:レジスタンス(抵抗+1)", bard.id, 1, vitResMod = 1, mndResMod = 1)) }
            "トランス" -> inScope.filter { it.isAlly }.forEach { it.upsertEffect(TimedEffect("song", "ペット呪歌:トランス(行使+1)", bard.id, 1, magicCastMod = 1)) }
            "アトリビュート" -> inScope.filter { it.isAlly }.forEach { it.upsertEffect(TimedEffect("song", "ペット呪歌:アトリビュート(属性D+2)", bard.id, 1, magicDmgMod = 2)) }
            "リダクション" -> if (bard.upbeat >= 2 && bard.charm >= 4) {
                inScope.filter { it.isAlly }.forEach { it.upsertEffect(TimedEffect("song", "ペット呪歌:リダクション(MP消費-1)", bard.id, 1, mpCostReduce = 1)) }
            }
            "アンビエント" -> if (ach > 0) inScope.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (resolveResistance(e, true) < ach) e.upsertEffect(TimedEffect("song", "ペット呪歌:アンビエント(命中-1)", bard.id, 1, isHarmful = true, hitMod = -1))
            }
            "バラード" -> if (ach > 0) inScope.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (resolveResistance(e, true) < ach) e.upsertEffect(TimedEffect("song", "ペット呪歌:バラード(回避-1)", bard.id, 1, isHarmful = true, evaMod = -1))
            }
            "ノイズ" -> if (ach > 0) inScope.filter { !it.isAlly && !it.immuneMindEffect }.forEach { e ->
                if (resolveResistance(e, true) < ach) e.upsertEffect(TimedEffect("song", "ペット呪歌:ノイズ(行使-1)", bard.id, 1, isHarmful = true, magicCastMod = -1))
            }
        }
        log("  🐦♪ ペット（${bard.petActiveKind}）が【$songName】を継続歌唱中（残${bard.petSongRemainingRounds}R・奏者の楽素減衰なし）")
    }

    private fun gainRakusoFromSong(bard: CombatUnit, art: MasterArt, ach: Int, isSixZoro: Boolean) {
        try {
            val gen = JSONObject(art.extJson).optJSONObject("bard_info")?.optJSONObject("rakuso_generation")
            if (gen != null) {
                fun addArr(arr: JSONArray?) {
                    if (arr == null) return
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val amt = o.optInt("amount", 1)
                        when (o.optString("type", "")) {
                            "高揚" -> bard.upbeat += amt
                            "鎮静" -> bard.calm += amt
                            "魅惑" -> bard.charm += amt
                        }
                    }
                }
                addArr(gen.optJSONArray("base"))
                val mastery = gen.optInt("mastery_value", 13)
                val bonusHit = isSixZoro || ach >= mastery
                if (bonusHit) addArr(gen.optJSONArray("bonus"))
                log("  ♪ 楽素獲得${if (bonusHit) "(巧奏値$mastery 達成！追加楽素あり)" else ""} → 現在[↑高揚:${bard.upbeat} / ↓鎮静:${bard.calm} / ♡魅惑:${bard.charm}]")
                return
            }
        } catch (_: Exception) {
        }
        bard.upbeat += 1
        log("  ♪ 楽素獲得 → 現在[↑高揚:${bard.upbeat} / ↓鎮静:${bard.calm} / ♡魅惑:${bard.charm}]")
    }

    /**
     * 3. アルケミスト【賦術】（習得済み learnedAlchemyArts のみ使用可能！ メイガスアーツ p.173-179）
     */
    fun performAlchemyArt(
        alchemist: CombatUnit,
        art: MasterArt,
        rank: String,
        asAuxiliary: Boolean,
        target: CombatUnit,
        isPrep: Boolean = false
    ): String {
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        if (alchemist.learnedAlchemyArts.none { it.name.removePrefix("【").removeSuffix("】").trim() == clean }) {
            return "【$clean】は習得していません。"
        }
        if (!alchemist.hasAlchemyKit) return "〈アルケミーキット〉を装備・所持していません。"
        if (!isPrep && alchemist.movedThisTurn == MoveType.FULL) {
            return "全力移動を行った手番に賦術は使用できません（メイガスアーツ p.173）。"
        }
        if (!isPrep && alchemist.alchemyUsedThisTurn) {
            return "賦術は1手番に1回（主動作または補助動作のいずれか一方のみ）しか使用できません。"
        }
        if (isPrep) {
            val prepArts = setOf(
                "クラッシュファング", "バークメイル", "ミラージュデイズ", "イニシアティブブースト",
                "エンサイクロペディア", "バインドアビリティ", "マナスプラウト", "マナダウン",
                "コンバインマテリアル", "デラックスマテリアル"
            )
            if (clean !in prepArts) return "賦術【$clean】には△がないため戦闘準備では使用できません。"
            if (alchemist.prepUsedKeys.any { it.startsWith("alchemy:") }) {
                return "戦闘準備で賦術を使用できるのは習得しているいずれか1つを1回のみです（メイガスアーツ p.174）。"
            }
        }

        val (reqColor, reqAmount) = parseAlchemyCardCost(art)
        if (!consumeMaterialCards(alchemist, reqColor, rank, reqAmount)) {
            return "〈マテリアルカード($reqColor・${rank}ランク×${reqAmount}枚)〉が不足しています。"
        }

        if (isPrep) alchemist.prepUsedKeys.add("alchemy:$clean") else alchemist.alchemyUsedThisTurn = true

        val alcLv = alchemist.skillLv("lvAlc").coerceAtLeast(1)
        var achieved = 0
        if (!asAuxiliary && !isPrep) {
            val (d1, d2) = roll2d6()
            val sum = d1 + d2
            if (sum == 2) {
                awardPcFumbleExp(alchemist, "賦術【$clean】判定")
                log("⚗ ${alchemist.name} の主動作賦術【$clean】($rank): 1ゾロ自動失敗！（カード消費・経験点+50）")
                consumeMainAction(alchemist)
                return "FUMBLE"
            }
            achieved = alcLv + alchemist.intB + sum
            log("⚗ ${alchemist.name} の主動作賦術【$clean】(${reqColor}${rank}×$reqAmount / 達成値:$achieved) → ${target.name}")
        } else {
            log("⚗ ${alchemist.name} の補助賦術【$clean】(${reqColor}${rank}×$reqAmount / 達成値:0 自動発動) → ${target.name}")
        }

        // 抵抗判定（短縮・消滅の敵対賦術）
        val isHostile = !target.isAlly
        var durationRounds = when {
            art.duration.contains("18ラウンド") -> 18
            art.duration.contains("6ラウンド") -> 6
            else -> 1
        }
        if (isHostile && art.resistance in setOf("短縮", "消滅")) {
            val resisted = if (asAuxiliary || isPrep) true else (resolveResistance(target, true) >= achieved)
            if (resisted) {
                if (art.resistance == "消滅") {
                    log("  → ${target.name}: 抵抗成功により消滅！")
                    if (!asAuxiliary && !isPrep) consumeMainAction(alchemist)
                    return "OK"
                } else {
                    durationRounds = 1 // 抵抗:短縮は1ラウンドのみ持続（メイガスアーツ p.62, 174）
                    log("  → ${target.name}: 抵抗成功（効果時間1ラウンドに短縮）")
                }
            }
        }

        val rIdx = when (rank) { "SS" -> 3; "S" -> 2; "A" -> 1; else -> 0 }
        when (clean) {
            "ヴォーパルウェポン" -> {
                val v = intArrayOf(1, 2, 3, 6)[rIdx] // MA p.177: B+1 / A+2 / S+3 / SS+6
                target.upsertEffect(TimedEffect("alc:ヴォーパルウェポン", "ヴォーパル($rank:物理D+$v)", alchemist.id, durationRounds, physDmgMod = v))
            }
            "バークメイル" -> {
                val v = intArrayOf(1, 2, 4, 8)[rIdx]
                target.upsertEffect(TimedEffect("alc:バークメイル", "バークメイル($rank:防護+$v)", alchemist.id, durationRounds, defMod = v))
            }
            "クリティカルレイ" -> {
                val v = intArrayOf(1, 2, 3, 6)[rIdx]
                target.upsertEffect(TimedEffect("alc:クリティカルレイ", "クリティカルレイ($rank:威力出目+$v)", alchemist.id, 1, critRayBonus = v))
            }
            "インスタントウェポン" -> {
                val v = intArrayOf(1, 2, 3, 5)[rIdx]
                target.upsertEffect(TimedEffect("alc:インスタントウェポン", "簡易魔法武器($rank)", alchemist.id, 6, physDmgMod = v, weaponMagical = true))
            }
            "クラッシュファング" -> {
                val v = intArrayOf(-1, -2, -4, -10)[rIdx]
                target.upsertEffect(TimedEffect("alc:クラッシュファング", "クラッシュファング(物理D$v)", alchemist.id, durationRounds, isHarmful = true, physDmgMod = v))
            }
            "パラライズミスト" -> {
                val v = intArrayOf(0, -1, -2, -4)[rIdx]
                if (v != 0) target.upsertEffect(TimedEffect("alc:パラライズミスト", "パラライズミスト(回避$v)", alchemist.id, durationRounds, isHarmful = true, evaMod = v))
                else log("  ※Bランクカードでは【パラライズミスト】は効果なし（Aランク以上が必要）")
            }
            "ミラージュデイズ" -> {
                val v = intArrayOf(0, -1, -2, -4)[rIdx]
                if (v != 0) target.upsertEffect(TimedEffect("alc:ミラージュデイズ", "ミラージュデイズ(命中$v)", alchemist.id, durationRounds, isHarmful = true, hitMod = v))
                else log("  ※Bランクカードでは【ミラージュデイズ】は効果なし（Aランク以上が必要）")
            }
            "ポイズンニードル" -> {
                val v = intArrayOf(1, 3, 5, 10)[rIdx]
                target.upsertEffect(TimedEffect("alc:ポイズンニードル", "ポイズンニードル(毎R毒$v)", alchemist.id, durationRounds, isHarmful = true, dotDmg = v, dotAttribute = "毒"))
            }
            "ヒールスプレー" -> {
                val v = intArrayOf(3, 10, 20, 50)[rIdx] + target.effects.sumOf { it.healBonus }
                val p = target.primaryPart()
                val b = p.currentHp
                p.currentHp = (p.currentHp + v).coerceAtMost(p.maxHp)
                log("  → ${target.name}: HP +$v 回復 ($b→${p.currentHp}/${p.maxHp})")
            }
            "アーマーラスト" -> {
                val v = intArrayOf(-1, -3, -5, -10)[rIdx]
                target.upsertEffect(TimedEffect("alc:アーマーラスト", "アーマーラスト(防護$v)", alchemist.id, durationRounds, isHarmful = true, defMod = v))
            }
            "イニシアティブブースト" -> {
                val v = intArrayOf(1, 2, 4, 8)[rIdx]
                target.upsertEffect(TimedEffect("prep_init:イニシアティブ", "先制+$v", alchemist.id, 1, hitMod = v))
            }
            "エンサイクロペディア" -> {
                val v = intArrayOf(1, 2, 4, 8)[rIdx]
                target.upsertEffect(TimedEffect("prep_lore:エンサイクロペディア", "魔物知識+$v", alchemist.id, 1, hitMod = v))
            }
            "ビビッドリキッド" -> {
                val v = intArrayOf(0, 3, 10, 20)[rIdx]
                val p = target.primaryPart()
                p.currentMp = (p.currentMp + v).coerceAtMost(p.maxMp)
                log("  → ${target.name}: MP +$v 回復")
            }
            "マナスプラウト" -> {
                val v = intArrayOf(1, 3, 10, 20)[rIdx]
                val p = target.primaryPart()
                p.currentMp = (p.currentMp + v).coerceAtMost(p.maxMp)
                log("  → ${target.name}: 一時MP +$v 付与")
            }
            "マナダウン" -> {
                val v = intArrayOf(-1, -2, -4, -8)[rIdx]
                target.upsertEffect(TimedEffect("alc:マナダウン", "マナダウン(魔法D$v)", alchemist.id, durationRounds, isHarmful = true, magicDmgMod = v))
            }
            "リーンフォース" -> {
                val v = intArrayOf(0, 1, 3, 6)[rIdx]
                if (v > 0) target.upsertEffect(TimedEffect("alc:リーンフォース", "リーンフォース(魔法D+$v)", alchemist.id, durationRounds, magicDmgMod = v))
            }
            "ディスペルニードル" -> {
                target.effects.removeAll { if (target.isAlly) it.isHarmful else !it.isHarmful }
                log("  → ${target.name} の持続効果を解除！")
            }
            else -> target.upsertEffect(TimedEffect("alc:$clean", "$clean($rank)", alchemist.id, durationRounds))
        }

        if (!asAuxiliary && !isPrep) consumeMainAction(alchemist)
        return "OK"
    }

    private fun parseAlchemyCardCost(art: MasterArt): Pair<String, Int> {
        return try {
            val v = JSONObject(art.costJson).optJSONObject("value")
            val col = v?.optString("color", "赤")?.substringBefore("×")?.trim().orEmpty().ifEmpty { "赤" }
            val amt = v?.optInt("amount", 1) ?: 1
            col to amt
        } catch (_: Exception) {
            "赤" to 1
        }
    }

    fun availableCardRanksFor(unit: CombatUnit, color: String, amount: Int): List<String> =
        listOf("B", "A", "S", "SS").filter { r ->
            val exact = unit.materialCards["$color:$r"] ?: 0
            val common = unit.materialCards["共通:$r"] ?: 0
            exact + common >= amount
        }

    private fun consumeMaterialCards(unit: CombatUnit, color: String, rank: String, amount: Int): Boolean {
        val exactKey = "$color:$rank"
        val commonKey = "共通:$rank"
        val exact = unit.materialCards[exactKey] ?: 0
        val common = unit.materialCards[commonKey] ?: 0
        if (exact + common < amount) return false
        val useExact = minOf(exact, amount)
        val useCommon = amount - useExact
        if (useExact > 0) {
            val rem = exact - useExact
            if (rem <= 0) unit.materialCards.remove(exactKey) else unit.materialCards[exactKey] = rem
        }
        if (useCommon > 0) {
            val rem = common - useCommon
            if (rem <= 0) unit.materialCards.remove(commonKey) else unit.materialCards[commonKey] = rem
        }
        return true
    }

    /**
     * 4. ジオマンサー【相域】（〈ジオグラフ〉展開・命脈点消費・手番終了時無作為発動：メイガスアーツ p.8-16）
     */
    /**
     * メイガスアーツ p.9 強制移動による〈ジオグラフ〉自動収納＆命脈点消失
     */
    fun onUnitForcedMoved(unit: CombatUnit, reason: String) {
        if (unit.geographDeployed) {
            unit.geographDeployed = false
            unit.myakuTen = 0
            unit.myakuChi = 0
            unit.myakuJin = 0
            unit.activeGeomancies.clear()
            log("  ☯⚠ ${unit.name} は強制移動（$reason）を受けたため〈${unit.geographName}〉が自動収納され、命脈点がすべて失われた！（MA p.9）")
        }
    }

    /**
     * メイガスアーツ p.13 〈瞬脈の念珠（+1/+2）〉（補助動作で破壊して即座に命脈点上昇・1手番1回制限）
     */
    fun breakShunmyakuBead(unit: CombatUnit, aspect: String, usePlusTwo: Boolean): String {
        if (!unit.geographDeployed) return "先に〈ジオグラフ〉を展開してください。"
        if (unit.shunmyakuUsedThisTurn) return "〈瞬脈の念珠〉は1手番に1個しか使用できません（MA p.13）。"
        val gain = if (usePlusTwo) {
            if (unit.shunmyaku2Count <= 0) return "〈瞬脈の念珠（+2）〉を所持していません。"
            unit.shunmyaku2Count -= 1
            2
        } else {
            if (unit.shunmyaku1Count <= 0) return "〈瞬脈の念珠（+1）〉を所持していません。"
            unit.shunmyaku1Count -= 1
            1
        }
        unit.shunmyakuUsedThisTurn = true
        when (aspect) {
            "天" -> unit.myakuTen = (unit.myakuTen + gain).coerceAtMost(unit.geographCapTen)
            "地" -> unit.myakuChi = (unit.myakuChi + gain).coerceAtMost(unit.geographCapChi)
            else -> unit.myakuJin = (unit.myakuJin + gain).coerceAtMost(unit.geographCapJin)
        }
        log("  ☯📿 [補助] ${unit.name}: 〈瞬脈の念珠（+$gain）〉を砕き、${aspect}の命脈点+$gain！（天${unit.myakuTen}/地${unit.myakuChi}/人${unit.myakuJin}）")
        return "OK"
    }

    fun toggleGeograph(unit: CombatUnit): String {
        if (unit.skillLv("lvGeo") <= 0) return "ジオマンサー技能を習得していません。"
        if (unit.geographName.isBlank()) return "〈ジオグラフ〉を所持していません（ショップで購入してください）。"
        if (!unit.geographDeployed) {
            if (unit.movedThisTurn == MoveType.FULL) return "全力移動を行った手番には〈ジオグラフ〉を展開できません。"
            unit.geographDeployed = true
            unit.myakuTen = (unit.myakuTen + 1).coerceAtMost(unit.geographCapTen)
            unit.myakuChi = (unit.myakuChi + 1).coerceAtMost(unit.geographCapChi)
            unit.myakuJin = (unit.myakuJin + 1).coerceAtMost(unit.geographCapJin)
            log("  ☯ [補助] ${unit.name}: 〈${unit.geographName}〉を展開！ 3種の命脈点+1（天${unit.myakuTen}/地${unit.myakuChi}/人${unit.myakuJin}）")
        } else {
            unit.geographDeployed = false
            unit.myakuTen = 0; unit.myakuChi = 0; unit.myakuJin = 0
            unit.activeGeomancies.clear()
            log("  ☯ [補助] ${unit.name}: 〈${unit.geographName}〉を収納（蓄積命脈点と展開中の相域はすべて解除）")
        }
        return "OK"
    }

    fun activateGeomancy(unit: CombatUnit, art: MasterArt, spendPoints: Int): String {
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        if (unit.learnedGeomancyArts.none { it.name.removePrefix("【").removeSuffix("】").trim() == clean }) {
            return "相域【$clean】は習得していません。"
        }
        if (!unit.geographDeployed) return "先に補助動作で〈ジオグラフ〉を展開してください。"
        if (unit.movedThisTurn == MoveType.NORMAL || unit.movedThisTurn == MoveType.FULL) {
            return "通常移動後に展開した直後の手番では相域を使用できません（メイガスアーツ p.9）。"
        }
        if (unit.geomancyUsedThisTurn) return "相域の使用は1手番につき1回までです（メイガスアーツ p.10）。"

        val aspect = when {
            clean.startsWith("天相") -> "天"
            clean.startsWith("地相") -> "地"
            else -> "人"
        }
        val avail = when (aspect) { "天" -> unit.myakuTen; "地" -> unit.myakuChi; else -> unit.myakuJin }
        val cost = spendPoints.coerceIn(1, 4)
        if (avail < cost) return "${aspect}の命脈点が不足しています（消費:$cost / 現在:$avail）。"

        when (aspect) {
            "天" -> unit.myakuTen -= cost
            "地" -> unit.myakuChi -= cost
            else -> unit.myakuJin -= cost
        }
        unit.geomancyUsedThisTurn = true
        val existingIdx = unit.activeGeomancies.indexOfFirst { it.artName == clean }
        val entry = ActiveGeomancy(clean, aspect, cost, art.summary)
        if (existingIdx >= 0) unit.activeGeomancies[existingIdx] = entry else unit.activeGeomancies.add(entry)
        log("  ☯ [補助] ${unit.name}: 相域【$clean】を発動（${aspect}の命脈点-$cost → 手番終了時に無作為対象へ持続発揮）")
        return "OK"
    }

    private fun resolveEndOfTurnGeomancies(geo: CombatUnit) {
        if (!geo.geographDeployed || geo.activeGeomancies.isEmpty() || !geo.isActiveOnField()) return
        val reachAll = !geo.geographName.contains("初心")
        val pool = mutableListOf<Pair<CombatUnit, UnitPart>>()
        for (u in units.filter { it.isActiveOnField() }) {
            if (reachAll || abs(u.area.ordinal - geo.area.ordinal) <= 1) {
                for (p in u.parts.filter { !it.isDefeated }) {
                    pool.add(u to p)
                }
            }
        }
        if (pool.isEmpty()) return

        // 《相克の標的》（メイガスアーツ p.13）：無作為に異なる2体（2部位）を選択
        val targetCount = if (geo.hasFeat("相克の標的") && pool.size >= 2) 2 else 1
        val hasThunder = geo.activeGeomancies.any { it.artName == "天相:降雷" }
        val luredPool = if (hasThunder) pool.filter { (u, _) -> u.effects.any { ef -> ef.sourceKey == "ysz:lightning_lure" } } else emptyList()
        var chosen = if (luredPool.isNotEmpty()) {
            log("  ⚡🗡 突き刺さった〈誘雷〉武器が【天相：降雷】の雷撃を ${luredPool.first().first.name} へ誘導した！（ユーシズ p.104-105）")
            (luredPool.shuffled(random) + pool.filterNot { it in luredPool }.shuffled(random)).take(targetCount)
        } else {
            pool.shuffled(random).take(targetCount)
        }
        val hasSelectiveCancel = geo.hasFeat("相克の別離")
        val harmfulCount = geo.activeGeomancies.count { isHarmfulGeomancy(it.artName) }
        val beneficialCount = geo.activeGeomancies.size - harmfulCount

        // 〈相克の念珠〉（MA p.13）：望まない対象が選ばれたとき、壊して一度だけ無作為対象を選び直す
        if (geo.soukokuBeadCount > 0 && pool.size > targetCount) {
            val allUnfavorable = chosen.all { (u, _) ->
                (u.isAlly && harmfulCount > beneficialCount) || (!u.isAlly && harmfulCount == 0 && beneficialCount > 0)
            }
            if (allUnfavorable) {
                geo.soukokuBeadCount -= 1
                val prevNames = chosen.joinToString("・") { "${it.first.name}(${it.second.name})" }
                chosen = pool.shuffled(random).take(targetCount)
                log("  ☯📿 ${geo.name} は〈相克の念珠〉を砕き、相域の対象（$prevNames）を再抽選した！（残り:${geo.soukokuBeadCount}個）")
            }
        }

        for ((tUnit, tPart) in chosen) {
            if (!hasSelectiveCancel) {
                // 味方に有害相域が過半、または敵に有益相域のみが当たった場合は自動キャンセル（メイガスアーツ p.11）
                if ((tUnit.isAlly && harmfulCount > beneficialCount) || (!tUnit.isAlly && harmfulCount == 0 && beneficialCount > 0)) {
                    log("  ☯ 相域抽選 → ${tUnit.name}(${tPart.name}) が選ばれたため ${geo.name} は相域を【キャンセル】した")
                    continue
                }
            }

            for (g in geo.activeGeomancies) {
                val harmful = isHarmfulGeomancy(g.artName)
                if (hasSelectiveCancel && ((tUnit.isAlly && harmful) || (!tUnit.isAlly && !harmful))) {
                    log("  ☯ 《相克の別離》により ${tUnit.name} への【${g.artName}】のみキャンセル")
                    continue
                }
                val pts = g.costSpent
                val targetPartKey = "${tUnit.id}:${tPart.name}"
                when (g.artName) {
                    "天相:降雷", "人相:夢喰い" -> {
                        val dmg = pts * 2
                        tPart.currentHp -= dmg
                        log("  ☯ 【${g.artName}】(${pts}点) → ${tUnit.name}(${tPart.name}) に確定ダメージ【$dmg 点】(残HP ${tPart.currentHp}/${tPart.maxHp})")
                        handlePostDamage(tUnit, tPart, geo, appliedDamage = dmg)
                    }
                    "天相:空を欺く" -> {
                        tUnit.upsertEffect(TimedEffect("geo:空を欺く", "空を欺く(太陽光無効/雷無効)", geo.id, 1, elementReduce = mapOf("雷" to 999)))
                        log("  ☯ 【天相:空を欺く】 → ${tUnit.name} 太陽光影響無効＆雷属性無効")
                    }
                    "天相:見えない傘" -> {
                        if (tUnit.parts.size > 1) {
                            log("  ☯ 【天相:見えない傘】 → ${tUnit.name} は複数部位のため無効（MA p.14）")
                        } else {
                            val flyDrop = tUnit.flightBonus
                            if (pts >= 3 && flyDrop > 0) tUnit.isProne = true
                            tUnit.upsertEffect(TimedEffect("geo:見えない傘", "見えない傘(飛行封じ${if (pts >= 3 && flyDrop > 0) "/落下転倒" else ""})", geo.id, 1, isHarmful = true, hitMod = -flyDrop, evaMod = -flyDrop))
                            log("  ☯ 【天相:見えない傘】(${pts}点) → ${tUnit.name} の飛行能力を封じた${if (pts >= 3 && flyDrop > 0) "（落下・転倒！）" else ""}")
                        }
                    }
                    "地相:地脈の吸収" -> {
                        if (targetPartKey in geo.geoHealUsedTargets) {
                            log("  ☯ 【地相:地脈の吸収】 → ${tUnit.name}(${tPart.name}) は本日すでに効果を受けているため無効（1日1回制限）")
                        } else {
                            geo.geoHealUsedTargets.add(targetPartKey)
                            val heal = (pts * 2 + tUnit.effects.sumOf { it.healBonus }).coerceAtLeast(0)
                            tPart.currentHp = (tPart.currentHp + heal).coerceAtMost(tPart.maxHp)
                            log("  ☯ 【地相:地脈の吸収】(${pts}点) → ${tUnit.name}(${tPart.name}) のHP+$heal (1日1回)")
                        }
                    }
                    "地相:泥濘に沈む" -> {
                        if (tUnit.flightBonus > 0) {
                            log("  ☯ 【地相:泥濘に沈む】 → ${tUnit.name} は飛行中のため無効（MA p.14）")
                        } else {
                            val evaPen = if (pts >= 3) -2 else if (pts >= 2) -1 else 0
                            tUnit.upsertEffect(TimedEffect("geo:泥濘", "泥濘(移動不可/回避$evaPen)", geo.id, 1, isHarmful = true, evaMod = evaPen))
                            log("  ☯ 【地相:泥濘に沈む】(${pts}点) → ${tUnit.name} 移動不可・回避$evaPen")
                        }
                    }
                    "地相:地を泳ぐ" -> {
                        val waterBonus = if (pts >= 2 && (tUnit.raceAbility.contains("優しき水") || tUnit.rawAbilities.any { it.name.contains("水中") })) 1 else 0
                        tUnit.upsertEffect(TimedEffect("geo:地を泳ぐ", "地を泳ぐ(水中扱い${if (waterBonus > 0) "/全判定+1" else ""})", geo.id, 1, hitMod = waterBonus, evaMod = waterBonus, magicCastMod = waterBonus))
                        log("  ☯ 【地相:地を泳ぐ】(${pts}点) → ${tUnit.name} 水中扱い${if (waterBonus > 0) "（水中適性ボーナス+1）" else ""}")
                    }
                    "人相:活" -> {
                        if (targetPartKey in geo.geoMpUsedTargets) {
                            log("  ☯ 【人相:活】 → ${tUnit.name}(${tPart.name}) は本日すでに効果を受けているため無効（1日1回制限）")
                        } else {
                            geo.geoMpUsedTargets.add(targetPartKey)
                            val halfCap = (tPart.maxMp + 1) / 2
                            val rec = (pts + tUnit.effects.sumOf { it.healBonus }).coerceAtLeast(0)
                            val beforeMp = tPart.currentMp
                            if (beforeMp < halfCap) {
                                tPart.currentMp = minOf(halfCap, beforeMp + rec)
                            }
                            log("  ☯ 【人相:活】(${pts}点) → ${tUnit.name}(${tPart.name}) のMP ${beforeMp}→${tPart.currentMp}（最大MP半分[$halfCap]上限・1日1回：MA p.15）")
                        }
                    }
                    "人相:反撃の意思" -> {
                        val maxAch = 10 + pts * 5 // 1:15, 2:20, 3:25, 4:30
                        val removable = tUnit.effects.firstOrNull { it.isHarmful && it.remainingRounds < 60 }
                        if (removable != null) {
                            tUnit.effects.remove(removable)
                            log("  ☯ 【人相:反撃の意思】(上限達成値$maxAch) → ${tUnit.name} の不利な効果［${removable.label}］を解除！")
                        } else {
                            log("  ☯ 【人相:反撃の意思】(上限達成値$maxAch) → ${tUnit.name} に解除対象の不利な効果なし")
                        }
                    }
                    "人相:恐慌" -> {
                        val red = pts * 2
                        tUnit.upsertEffect(TimedEffect("geo:恐慌", "恐慌(対天地使い与D-$red)", geo.id, 1, isHarmful = true, attribute = "fear_geo:$red"))
                        log("  ☯ 【人相:恐慌】(${pts}点) → ${tUnit.name} が ${geo.name} に与える物理・魔法ダメージ-$red")
                    }
                    "天相:導きの矢" -> {
                        tUnit.upsertEffect(TimedEffect("geo:導きの矢", "導きの矢(遠隔命中+$pts)", geo.id, 1, rangedHitMod = pts))
                        log("  ☯ 【天相:導きの矢】 → ${tUnit.name} 遠隔命中+$pts")
                    }
                    "天相:天魔の一撃" -> {
                        tUnit.upsertEffect(TimedEffect("geo:天魔の一撃", "天魔の一撃(魔法D+$pts)", geo.id, 1, magicDmgMod = pts))
                        log("  ☯ 【天相:天魔の一撃】 → ${tUnit.name} 魔法D+$pts")
                    }
                    "天相:因果" -> {
                        tUnit.upsertEffect(TimedEffect("geo:因果", "因果(与ダメ時反動${pts}点)", geo.id, 1, isHarmful = true, dotDmg = pts))
                        log("  ☯ 【天相:因果】(${pts}点) → ${tUnit.name} がダメージを与えるたび自身に確定${pts}点ダメージ")
                    }
                    "地相:巻き上がる砂塵の鎧" -> {
                        val defAdd = pts * 2
                        tUnit.upsertEffect(TimedEffect("geo:砂塵の鎧", "砂塵の鎧(防護+$defAdd)", geo.id, 1, defMod = defAdd))
                        log("  ☯ 【地相:巻き上がる砂塵の鎧】 → ${tUnit.name} 防護+$defAdd")
                    }
                    "地相:宿命の戦士" -> {
                        if (tPart.currentHp <= 0) {
                            tPart.currentHp = minOf(10, tPart.maxHp)
                            tUnit.effects.removeAll { it.actionLocked }
                            log("  ☯ 【地相:宿命の戦士】 → ${tUnit.name}(${tPart.name}) がHP${tPart.currentHp}で覚醒！")
                        } else {
                            log("  ☯ 【地相:宿命の戦士】 → ${tUnit.name}(${tPart.name}) はHP1以上のため変化なし")
                        }
                    }
                    "地相:属性の乖離" -> {
                        tUnit.upsertEffect(
                            TimedEffect(
                                "geo:属性の乖離", "属性の乖離(属性与被D無効)", geo.id, 1, isHarmful = harmful,
                                elementReduce = mapOf("炎" to 999, "水・氷" to 999, "風" to 999, "土" to 999, "雷" to 999, "純エネルギー" to 999, "衝撃" to 999, "断空" to 999)
                            )
                        )
                        log("  ☯ 【地相:属性の乖離】 → ${tUnit.name} は属性ダメージを与えられず受けない")
                    }
                    "人相:魂の別離" -> {
                        val pen = pts * 2
                        tUnit.upsertEffect(TimedEffect("geo:魂の別離", "魂の別離(HP/MP回復-$pen)", geo.id, 1, isHarmful = true, healBonus = -pen))
                        log("  ☯ 【人相:魂の別離】(${pts}点) → ${tUnit.name} の受けるHP・MP回復量-$pen")
                    }
                    "人相:漏れ出るマナ" -> {
                        tUnit.upsertEffect(TimedEffect("geo:漏れ出るマナ", "漏れ出るマナ(魔力-$pts)", geo.id, 1, isHarmful = true, magicPowerMod = -pts, magicCastMod = -pts))
                        log("  ☯ 【人相:漏れ出るマナ】 → ${tUnit.name} 魔力-$pts")
                    }
                    "天相:マナの離別" -> {
                        val loss = pts * 2
                        tPart.currentMp = (tPart.currentMp - loss).coerceAtLeast(0)
                        log("  ☯ 【天相:マナの離別】 → ${tUnit.name}(${tPart.name}) のMP-$loss")
                    }
                    "天相:七星流れ" -> {
                        tUnit.upsertEffect(TimedEffect("geo:七星流れ", "七星流れ(出目7でHP/MP+$pts)", geo.id, 1, healBonus = pts))
                        log("  ☯ 【天相:七星流れ】(${pts}点) → ${tUnit.name} は2dで7が出るたびHP・MP+$pts")
                    }
                    "天相:烙印" -> {
                        tUnit.upsertEffect(TimedEffect("geo:烙印", "烙印(属性被D+$pts)", geo.id, 1, isHarmful = true, dotDmg = pts))
                        log("  ☯ 【天相:烙印】(${pts}点) → ${tUnit.name} に属性弱点+${pts}点を付与")
                    }
                    "地相:蜃気楼" -> {
                        val red = pts * 2
                        tUnit.upsertEffect(
                            TimedEffect(
                                "geo:蜃気楼", "蜃気楼(属性被D-$red)", geo.id, 1,
                                elementReduce = mapOf("炎" to red, "水・氷" to red, "風" to red, "土" to red, "雷" to red, "純エネルギー" to red)
                            )
                        )
                        log("  ☯ 【地相:蜃気楼】(${pts}点) → ${tUnit.name} の属性ダメージ-$red")
                    }
                    "地相:足掻き" -> {
                        if (tUnit.flightBonus > 0) {
                            log("  ☯ 【地相:足掻き】 → ${tUnit.name} は地に足を着けていないため無効（MA p.16）")
                        } else {
                            tUnit.upsertEffect(TimedEffect("geo:足掻き", "足掻き(移動半減/全判定-$pts)", geo.id, 1, isHarmful = true, hitMod = -pts, evaMod = -pts, magicCastMod = -pts))
                            log("  ☯ 【地相:足掻き】(${pts}点) → ${tUnit.name} 移動力半減・行動判定-$pts")
                        }
                    }
                    "地相:大いなる蛇の目" -> {
                        val dmg = pts * 2
                        tUnit.upsertEffect(TimedEffect("geo:大いなる蛇の目", "蛇の目(ゾロ目ごと確定${dmg}点)", geo.id, 1, isHarmful = true, dotDmg = dmg))
                        log("  ☯ 【地相:大いなる蛇の目】(${pts}点) → 範囲内で2dゾロ目が出るたび ${tUnit.name} に確定${dmg}点ダメージ")
                    }
                    "人相:残像" -> {
                        tUnit.upsertEffect(TimedEffect("geo:残像", "残像(ブリンク)", geo.id, 1, blinkActive = true))
                        log("  ☯ 【人相:残像】 → ${tUnit.name} にブリンク付与")
                    }
                    "人相:人写し" -> {
                        val minReflect = pts * 2
                        tUnit.upsertEffect(TimedEffect("geo:人写し", "人写し(天地使い被D転写[最低$minReflect])", geo.id, 1, isHarmful = true, dotDmg = minReflect))
                        log("  ☯ 【人相:人写し】(${pts}点) → ${geo.name} が被ダメージ時、${tUnit.name} に確定ダメージ転写")
                    }
                    "人相:存在の消失" -> {
                        tUnit.upsertEffect(TimedEffect("geo:存在の消失", "存在の消失(範囲対象除外×$pts)", geo.id, 1, barrierHp = pts))
                        log("  ☯ 【人相:存在の消失】(${pts}点) → ${tUnit.name} は最大対象数を持つ範囲/貫通/突破効果から${pts}回自動除外")
                    }
                    else -> {
                        tUnit.upsertEffect(TimedEffect("geo:${g.artName}", g.artName, geo.id, 1, isHarmful = harmful))
                        log("  ☯ 【${g.artName}】 → ${tUnit.name} (${g.summary})")
                    }
                }
            }
        }
    }

    private fun isHarmfulGeomancy(name: String): Boolean = name in setOf(
        "天相:降雷", "天相:見えない傘", "地相:泥濘に沈む", "人相:恐慌",
        "天相:因果", "地相:属性の乖離", "人相:魂の別離", "人相:漏れ出るマナ", "人相:夢喰い",
        "天相:マナの離別", "天相:烙印", "地相:足掻き", "地相:大いなる蛇の目", "人相:人写し"
    )

    /**
     * 5. ウォーリーダー【鼓咆・陣率】（ランク変動・系統ルール・陣気管理完全準拠：メイガスアーツ p.18-30）
     */
    fun checkKohoUsableReason(leader: CombatUnit, art: MasterArt): String? {
        if (!leader.hasWarleaderEmblem) return "〈軍師徽章〉を装備・所持していません。"
        if (leader.kohoUsedThisRound) return "鼓咆は1ラウンドに1回しか使用できません。"
        val (sys, rank, _, jinkiCost) = parseKohoInfo(art)
        if (leader.jinki < jinkiCost) return "陣気が不足しています（必要:$jinkiCost / 現在:${leader.jinki}）。"

        val canUseFameEmblemKeep = leader.hasFameEmblem && !leader.fameEmblemUsedThisBattle &&
            leader.prevKohoRank >= 2 && sys != leader.prevKohoSystem && sys != "鼓舞系"
        val maxAllowedRank = when {
            leader.prevKohoRank <= 0 -> 1 // 第1Rまたは前R未使用は1ランク限定（メイガスアーツ p.21）
            leader.kohoInspireMaxRankNext > 0 -> leader.kohoInspireMaxRankNext
            sys == "鼓舞系" -> leader.prevKohoRank // 鼓舞系への切替は直前と同ランクまで可（MA p.22）
            sys == leader.prevKohoSystem -> leader.prevKohoRank + 1 // 同系統は+1ランクまで
            canUseFameEmblemKeep -> leader.prevKohoRank // 〈名声の軍師徽章〉（戦闘中1回別系統でも同ランク維持：MA p.20）
            else -> max(1, leader.prevKohoRank - 1) // 別系統は-1ランク（最低1）まで
        }
        return if (rank > maxAllowedRank) {
            "現在の戦況では${sys}は最大${maxAllowedRank}ランクまで使用可能です（選択:${rank}ランク / 前R:${if (leader.prevKohoRank == 0) "未使用" else "${leader.prevKohoSystem}${leader.prevKohoRank}ランク"}）"
        } else null
    }

    fun useWarleaderArt(leader: CombatUnit, art: MasterArt): String {
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        if (leader.learnedWarleaderArts.none { it.name.removePrefix("【").removeSuffix("】").trim() == clean }) {
            return "【$clean】は習得していません。"
        }
        if (!leader.hasWarleaderEmblem) return "〈軍師徽章〉を装備・所持していません。"

        if (art.artType == "陣率") {
            if (clean.contains("軍師の知略")) return "【陣率:軍師の知略】は先制判定時に自動適用済みです。"
            if (clean.contains("掃討の勝鬨") || clean.contains("堅固なる布陣")) return "この陣率は条件達成時に自動発動します。"
            val maxJinritsu = if (leader.flexibleCommandRounds > 0) 2 else 1
            if (leader.jinritsuUsedCountThisRound >= maxJinritsu) {
                return "陣率は原則1ラウンドに${maxJinritsu}回までしか使用できません。"
            }
            val cost = try { JSONObject(art.costJson).optInt("value", 3) } catch (_: Exception) { 3 }
            if (leader.jinki < cost) return "陣気が不足しています（消費:$cost / 現在:${leader.jinki}）。"
            leader.jinki -= cost
            leader.jinritsuUsedCountThisRound += 1
            leader.jinritsuUsedThisRound = (leader.jinritsuUsedCountThisRound >= maxJinritsu)

            when {
                clean.contains("慮外なる烈撃Ⅱ") -> leader.upsertEffect(TimedEffect("jin:烈撃", "烈撃Ⅱ(1回命+4/D+4)", leader.id, 1, hitMod = 4, physDmgMod = 4, oneShotOffense = true))
                clean.contains("慮外なる烈撃") -> leader.upsertEffect(TimedEffect("jin:烈撃", "烈撃Ⅰ(1回命+2/D+2)", leader.id, 1, hitMod = 2, physDmgMod = 2, oneShotOffense = true))
                clean.contains("挙措の予見Ⅱ") -> leader.upsertEffect(TimedEffect("jin:予見", "予見Ⅱ(回避+5)", leader.id, 1, evaMod = 5))
                clean.contains("挙措の予見") -> leader.upsertEffect(TimedEffect("jin:予見", "予見Ⅰ(回避+3)", leader.id, 1, evaMod = 3))
                clean.contains("衝戟の刪削Ⅱ") -> leader.upsertEffect(TimedEffect("jin:刪削", "刪削Ⅱ(被ダメ-7)", leader.id, 1, physReduce = 7, magicReduce = 7))
                clean.contains("衝戟の刪削") -> leader.upsertEffect(TimedEffect("jin:刪削", "刪削Ⅰ(被ダメ-4)", leader.id, 1, physReduce = 4, magicReduce = 4))
                clean.contains("抗拒の推断Ⅱ") -> leader.upsertEffect(TimedEffect("jin:推断", "推断Ⅱ(抵抗+5)", leader.id, 1, vitResMod = 5, mndResMod = 5))
                clean.contains("抗拒の推断") -> leader.upsertEffect(TimedEffect("jin:推断", "推断Ⅰ(抵抗+3)", leader.id, 1, vitResMod = 3, mndResMod = 3))
                clean.contains("行使専心Ⅱ") -> leader.upsertEffect(TimedEffect("jin:専心", "専心Ⅱ(1回行使+2)", leader.id, 1, magicCastMod = 2, oneShotCast = true))
                clean.contains("行使専心") -> leader.upsertEffect(TimedEffect("jin:専心", "専心Ⅰ(1回行使+1)", leader.id, 1, magicCastMod = 1, oneShotCast = true))
                clean.contains("効力亢進Ⅱ") -> leader.upsertEffect(TimedEffect("jin:亢進", "亢進Ⅱ(1回魔法D/回復+7)", leader.id, 1, magicDmgMod = 7, healBonus = 7, oneShotMagicBoost = true))
                clean.contains("効力亢進") -> leader.upsertEffect(TimedEffect("jin:亢進", "亢進Ⅰ(1回魔法D/回復+4)", leader.id, 1, magicDmgMod = 4, healBonus = 4, oneShotMagicBoost = true))
            }
            log("  🚩 [陣率] ${leader.name}: 【$clean】発動！（陣気-$cost → 残:${leader.jinki}）")
            return "OK"
        }

        // 鼓咆
        checkKohoUsableReason(leader, art)?.let { return it }
        val (sys, rank, jinkiGain, jinkiCost) = parseKohoInfo(art)
        val prevRankBefore = leader.prevKohoRank
        val prevSysBefore = leader.prevKohoSystem
        if (prevRankBefore >= 2 && leader.kohoInspireMaxRankNext == 0 &&
            sys != prevSysBefore && sys != "鼓舞系" && rank == prevRankBefore &&
            leader.hasFameEmblem && !leader.fameEmblemUsedThisBattle
        ) {
            leader.fameEmblemUsedThisBattle = true
            log("  🚩🏅 ${leader.name} の〈名声の軍師徽章〉発動！（戦闘中1回：別系統への切替でも${rank}ランクを維持！）")
        }
        leader.jinki -= jinkiCost
        leader.kohoUsedThisRound = true
        leader.usedKohoThisRoundRank = rank
        leader.prevKohoRank = rank
        leader.prevKohoSystem = sys
        leader.kohoInspireMaxRankNext = if (sys == "鼓舞系") (rank + 1) else 0

        // 鼓咆の対象：原則軍師自身を除く味方全員（知能:低い/人間並み/高い が必要：メイガスアーツ p.20）
        val includeSelf = clean.contains("勇壮なる軍歌") || clean.contains("大いなる挑発")
        val validIntelligence = setOf("低い", "人間並み", "高い")
        val recipients = activeAllies().filter { a ->
            (includeSelf || a.id != leader.id) && a.intelligence in validIntelligence
        }

        for (ally in recipients) {
            val ef = buildKohoTimedEffect(clean, leader.id)
            ally.upsertEffect(ef)
        }
        if (clean.contains("大いなる挑発")) {
            leader.upsertEffect(TimedEffect("koho_self_pen", "大いなる挑発(軍師回抵-3)", leader.id, 1, evaMod = -3, vitResMod = -3, mndResMod = -3, provokerId = leader.id))
        }
        if (recipients.isNotEmpty() && jinkiGain > 0) {
            leader.jinki += jinkiGain
        }
        // 《高度な柔軟性》（メイガスアーツ p.24）：直前より2ランク以上低い鼓咆使用で陣気+2
        if (prevRankBefore >= rank + 2 && leader.hasFeat("高度な柔軟性")) {
            leader.jinki += 2
            log("  🚩 《高度な柔軟性》自動宣言！ 陣気+2")
        }

        log("  🚩 [鼓咆] ${leader.name}: 【$clean】($sys/${rank}ランク) → 味方${recipients.size}名に適用！（陣気:${leader.jinki}）")
        return "OK"
    }

    /**
     * メイガスアーツ p.20 〈栄誉の軍師徽章〉（自身の5ランク鼓咆が味方2体以上に適用中、戦闘中1回補助動作で陣気+2）
     */
    fun useGloryWarleaderEmblem(leader: CombatUnit): String {
        if (!leader.hasGloryEmblem) return "〈栄誉の軍師徽章〉を装備・所持していません。"
        if (leader.gloryEmblemUsedThisBattle) return "〈栄誉の軍師徽章〉の効果は戦闘中1回のみです。"
        val affectedCount = activeAllies().count { a -> a.effects.any { it.sourceKey == "koho" && it.casterId == leader.id } }
        if (leader.usedKohoThisRoundRank < 5 || affectedCount < 2) {
            return "自身の5ランク鼓咆が味方2体以上に適用されている必要があります（現在:${leader.usedKohoThisRoundRank}ランク / 適用:${affectedCount}体）。"
        }
        leader.gloryEmblemUsedThisBattle = true
        leader.jinki += 2
        log("  🚩🎖 [補助] ${leader.name}: 〈栄誉の軍師徽章〉発動！ 陣気+2（現在:${leader.jinki}）")
        return "OK"
    }

    /**
     * メイガスアーツ p.23 〈戦旗章〉主動作「戦旗鼓舞」（自身の3〜5ランク鼓咆が味方2体以上に適用中、主動作で陣気+1）
     */
    fun useWarBannerInspire(leader: CombatUnit): String {
        if (!leader.hasWarBannerEmblem) return "〈戦旗章〉加工を施したスピアを所持・装備していません。"
        if (leader.remainingMainActions <= 0 || leader.hasActed) return "この手番の主動作はすでに終了しています。"
        val affectedCount = activeAllies().count { a -> a.effects.any { it.sourceKey == "koho" && it.casterId == leader.id } }
        val activeRank = maxOf(leader.usedKohoThisRoundRank, leader.prevKohoRank)
        if (activeRank < 3 || affectedCount < 2) {
            return "自身の3〜5ランク鼓咆が味方2体以上に適用されている必要があります（現在:${activeRank}ランク / 適用:${affectedCount}体）。"
        }
        leader.jinki += 1
        log("  🚩⚔ [主動作:戦旗鼓舞] ${leader.name} が戦旗を高く掲げた！ 陣気+1（現在:${leader.jinki}）")
        consumeMainAction(leader)
        return "OK"
    }

    private fun parseKohoInfo(art: MasterArt): List<Any> {
        var sys = "攻撃系"
        var rank = 1
        var gain = 1
        var cost = 0
        try {
            val wi = JSONObject(art.extJson).optJSONObject("warleader_info")
            if (wi != null) {
                sys = wi.optString("system", "攻撃系")
                rank = wi.optInt("rank", 1)
                gain = wi.optInt("jinki_generation", 1)
            }
            if (art.costJson.isNotBlank()) cost = JSONObject(art.costJson).optInt("value", 0)
        } catch (_: Exception) {
        }
        return listOf(sys, rank, gain, cost)
    }

    private operator fun List<Any>.component1(): String = this[0] as String
    private operator fun List<Any>.component2(): Int = this[1] as Int
    private operator fun List<Any>.component3(): Int = this[2] as Int
    private operator fun List<Any>.component4(): Int = this[3] as Int

    private fun buildKohoTimedEffect(clean: String, leaderId: String): TimedEffect = when {
        clean.contains("怒涛の攻陣Ⅰ") -> TimedEffect("koho", "攻陣Ⅰ(物理D+1)", leaderId, 1, physDmgMod = 1)
        clean.contains("怒涛の攻陣Ⅱ:烈火") -> TimedEffect("koho", "攻陣Ⅱ烈火(物理D+2)", leaderId, 1, physDmgMod = 2)
        clean.contains("怒涛の攻陣Ⅱ:旋風") -> TimedEffect("koho", "攻陣Ⅱ旋風(命中+1)", leaderId, 1, hitMod = 1)
        clean.contains("怒涛の攻陣Ⅲ:轟炎") || clean.contains("怒涛の攻陣Ⅳ:爆焔") -> TimedEffect("koho", "$clean(物理D+3)", leaderId, 1, physDmgMod = 3)
        clean.contains("怒涛の攻陣Ⅲ:旋刃") || clean.contains("怒涛の攻陣Ⅳ:輝斬") -> TimedEffect("koho", "$clean(命+1/D+1)", leaderId, 1, hitMod = 1, physDmgMod = 1)
        clean.contains("怒涛の攻陣Ⅴ:獄火") -> TimedEffect("koho", "攻陣Ⅴ獄火(物理D+6)", leaderId, 1, physDmgMod = 6)
        clean.contains("怒涛の攻陣Ⅴ:颱風") -> TimedEffect("koho", "攻陣Ⅴ颱風(命+2/D+2)", leaderId, 1, hitMod = 2, physDmgMod = 2)
        clean.contains("流麗なる俊陣Ⅰ") || clean.contains("流麗なる俊陣Ⅱ") -> TimedEffect("koho", "$clean(回避+1)", leaderId, 1, evaMod = 1)
        clean.contains("流麗なる俊陣Ⅲ") || clean.contains("流麗なる俊陣Ⅳ") -> TimedEffect("koho", "$clean(回避+2)", leaderId, 1, evaMod = 2)
        clean.contains("流麗なる俊陣Ⅴ") -> TimedEffect("koho", "俊陣Ⅴ(回避+4)", leaderId, 1, evaMod = 4)
        clean.contains("鉄壁の防陣Ⅰ") -> TimedEffect("koho", "防陣Ⅰ(防護+1)", leaderId, 1, defMod = 1)
        clean.contains("鉄壁の防陣Ⅱ:鉄鎧") -> TimedEffect("koho", "防陣Ⅱ鉄鎧(防護+2)", leaderId, 1, defMod = 2)
        clean.contains("鉄壁の防陣Ⅱ:堅体") || clean.contains("甲盾") || clean.contains("鏡盾") -> TimedEffect("koho", "$clean(被D-1)", leaderId, 1, physReduce = 1, magicReduce = 1)
        clean.contains("鋼鎧") || clean.contains("城鎧") -> TimedEffect("koho", "$clean(防護+3)", leaderId, 1, defMod = 3)
        clean.contains("防陣Ⅴ:鋼城") || clean.contains("防陣Ⅴ:城") -> TimedEffect("koho", "防陣Ⅴ鋼城(防護+7)", leaderId, 1, defMod = 7)
        clean.contains("防陣Ⅴ:巨壁") -> TimedEffect("koho", "防陣Ⅴ巨壁(被D-3)", leaderId, 1, physReduce = 3, magicReduce = 3)
        clean.contains("強靭なる丈陣Ⅰ") || clean.contains("強靭なる丈陣Ⅱ") -> TimedEffect("koho", "$clean(抵抗+1)", leaderId, 1, vitResMod = 1, mndResMod = 1)
        clean.contains("強靭なる丈陣Ⅲ") || clean.contains("強靭なる丈陣Ⅳ") || clean.contains("激生") -> TimedEffect("koho", "$clean(抵抗+2)", leaderId, 1, vitResMod = 2, mndResMod = 2)
        clean.contains("魔泉") -> TimedEffect("koho", "丈陣Ⅴ魔泉(MP消費-5)", leaderId, 1, mpCostReduce = 5)
        clean.contains("傷痍の見立て") -> TimedEffect("koho", "傷痍の見立て(被回復+5)", leaderId, 1, healBonus = 5)
        clean.contains("大いなる挑発") -> TimedEffect("koho", "大いなる挑発(回避抵抗+1)", leaderId, 1, evaMod = 1, vitResMod = 1, mndResMod = 1)
        clean.contains("瑕疵への追撃") -> TimedEffect("koho", "瑕疵への追撃(弱点D+1)", leaderId, 1, physDmgMod = 1, magicDmgMod = 1)
        else -> TimedEffect("koho", clean, leaderId, 1)
    }

    /**
     * 6. ライダー【騎芸】（騎乗状態切替＋主動作/補助動作騎芸：メイガスアーツ p.168-172）
     */
    fun toggleMountState(rider: CombatUnit): String {
        if (rider.skillLv("lvRid") <= 0) return "ライダー技能を習得していません。"
        val linkedMount = units.firstOrNull { it.companionType == "mount" && it.ownerUnitId == rider.id }
        if (!rider.isMounted && linkedMount != null) {
            if (linkedMount.isDefeated()) return "契約騎獣（${linkedMount.name}）が行動不能のため騎乗できません。"
            if (linkedMount.area != rider.area) {
                linkedMount.area = rider.area
            }
        }
        rider.isMounted = !rider.isMounted
        log("  🐎 [補助] ${rider.name}: ${if (rider.isMounted) "騎乗状態に移行（習得済みの常時騎芸が有効化）" else "下馬状態に移行"}")
        return "OK"
    }

    fun useRidingArt(rider: CombatUnit, art: MasterArt, target: CombatUnit? = null): String {
        val clean = art.name.removePrefix("【").removeSuffix("】").trim()
        if (rider.learnedRidingArts.none { it.name.removePrefix("【").removeSuffix("】").trim() == clean }) {
            return "騎芸【$clean】は習得していません。"
        }
        if (!rider.isMounted) return "騎乗状態でのみ使用できます（先に「騎乗切替」を行ってください）。"

        when (clean) {
            "威嚇" -> {
                val t = target ?: activeEnemies().firstOrNull { areUnitsCoLocatedForCoverOrSupport(it, rider) } ?: return "同じ乱戦エリアに敵がいません。"
                if (t.immuneMindEffect) {
                    log("  🐎 [補助] ${rider.name} の騎獣が【威嚇】→ ${t.name} は精神効果無効")
                    return "OK"
                }
                val (d1, d2) = roll2d6()
                val ach = rider.skillLv("lvRid") + rider.mndB + d1 + d2
                if (d1 + d2 != 2 && (d1 + d2 == 12 || resolveResistance(t, true) < ach)) {
                    t.upsertEffect(TimedEffect("ride:威嚇", "威嚇(命行-1)", rider.id, 1, isHarmful = true, hitMod = -1, magicCastMod = -1))
                    log("  🐎 [補助] 【威嚇】成功($ach) → ${t.name} の命中・行使-1！")
                } else {
                    log("  🐎 [補助] 【威嚇】($ach) → ${t.name} に抵抗された")
                }
            }
            "限界駆動" -> {
                val hasOver = rider.learnedRidingArts.any { it.name.contains("超過駆動") }
                val hitB = if (hasOver) 4 else 2
                val dmgB = if (hasOver) 8 else 4
                rider.upsertEffect(TimedEffect("ride:限界駆動", "${if (hasOver) "超過" else "限界"}駆動(命+$hitB/D+$dmgB/回-2)", rider.id, 1, hitMod = hitB, physDmgMod = dmgB, evaMod = -2))
                log("  🐎 [補助] ${rider.name}: 【${if (hasOver) "超過駆動" else "限界駆動"}】発動！")
            }
            "騎乗指揮" -> {
                activeAllies().forEach {
                    it.upsertEffect(TimedEffect("ride:騎乗指揮", "騎乗指揮(命中+2)", rider.id, 1, hitMod = 2))
                }
                log("  🐎 [主動作] ${rider.name}: 【騎乗指揮】→ 味方全員の命中力+2！")
                consumeMainAction(rider)
            }
            "チャージ", "トランプル" -> {
                val t = target ?: activeEnemies().firstOrNull { canWeaponReach(rider, it) == null }
                    ?: return "攻撃可能な敵がいません。"
                val bonus = if (rider.movedThisTurn == MoveType.FULL && rider.learnedRidingArts.any { it.name.contains("スーパーチャージ") }) 4 else 2
                rider.upsertEffect(TimedEffect("ride:チャージ", "チャージ(追加D+$bonus)", rider.id, 1, physDmgMod = bonus, oneShotOffense = true))
                return performWeaponAttack(rider, t, 0)
            }
            else -> {
                log("  🐎 ${rider.name}: 常時騎芸【$clean】（${art.summary}）は騎乗中自動適用されています。")
            }
        }
        return "OK"
    }

    // =========================================================================
    // 武器攻撃（複数武器・宣言特技・装填弾丸・攻撃障害・通常武器無効・毒・追撃対応）
    // =========================================================================
    fun canTargetPartWithObstacle(attacker: CombatUnit, target: CombatUnit, partIdx: Int, isMelee: Boolean): String? {
        val part = target.parts.getOrNull(partIdx) ?: return "部位が存在しません。"
        if (part.isDefeated) return "${part.name} は既にHP0以下です。"
        for (obs in target.obstacleRules) {
            val blockerAlive = target.parts.any { it.basePartName in obs.blockerPartKeys && !it.isDefeated }
            if (blockerAlive && part.basePartName in obs.protectedPartKeys) {
                if (isMelee && obs.meleeBlocked) {
                    return "○攻撃障害により、[${obs.blockerPartKeys.joinToString("/")}]が健在の間は[${part.name}]に近接攻撃できません！"
                }
                if (!isMelee && obs.rangedBlocked) {
                    return "○攻撃障害により、[${obs.blockerPartKeys.joinToString("/")}]が健在の間は[${part.name}]に遠隔攻撃できません！"
                }
            }
        }
        return null
    }

    fun canWeaponReach(attacker: CombatUnit, target: CombatUnit, weaponOpt: CombatWeaponOption? = null): String? {
        val w = weaponOpt ?: attacker.currentWeapon()
        if (isExpertCombatMode) {
            if (w.attackKind == "melee") {
                val sameSk = attacker.skirmishAreaId != null && attacker.skirmishAreaId == target.skirmishAreaId
                val attackerSk = attacker.skirmishAreaId?.let { id -> expertSkirmishAreas.firstOrNull { it.id == id } }
                val targetInsideAttackerSkRadius = attackerSk != null && target.skirmishAreaId == null &&
                    ExpertCombatRules.rawDistance(target.expertX, target.expertY, attackerSk.centerX, attackerSk.centerY) <= attackerSk.radiusMeters(units) + 0.05
                val targetSk = target.skirmishAreaId?.let { id -> expertSkirmishAreas.firstOrNull { it.id == id } }
                val attackerInsideTargetSkRadius = targetSk != null && attacker.skirmishAreaId == null &&
                    ExpertCombatRules.rawDistance(attacker.expertX, attacker.expertY, targetSk.centerX, targetSk.centerY) <= targetSk.radiusMeters(units) + 0.05
                val zeroDist = ExpertCombatRules.distanceMetersCeil(attacker.expertX, attacker.expertY, target.expertX, target.expertY) == 0
                if (!sameSk && !targetInsideAttackerSkRadius && !attackerInsideTargetSkRadius && !zeroDist) {
                    val d = ExpertCombatRules.unitDistanceCeil(attacker, target, expertSkirmishAreas)
                    return "近接攻撃は同座標(0m)または同一乱戦エリア内の敵にしか届きません（現在距離:${d}m — 盤面タップまたは「いどう」で接敵してください）。"
                }
                return null
            } else {
                val hasRunAndGun = attacker.hasFeat("ランアンドガン")
                if (w.attackKind in listOf("shoot", "gun") && attacker.movedThisTurn == MoveType.NORMAL && !hasRunAndGun) {
                    return "通常移動を行った手番は射撃攻撃できません（制限移動または《ランアンドガン》が必要）。"
                }
                if (w.attackKind == "gun" && attacker.isAlly && attacker.loadedBullet == null) {
                    return "〈ガン〉で射撃するには、先に補助動作の魔動機術（【ソリッド・バレット】等）で弾丸に魔力を込めてください。"
                }
                val sniperBonusM = if (attacker.effects.any { it.label.contains("スナイパーレンジ") }) 10 else 0
                val maxRangeM = (w.rangeMeters + sniperBonusM).coerceAtLeast(10)
                val distM = ExpertCombatRules.unitDistanceCeil(attacker, target, expertSkirmishAreas)
                if (distM > maxRangeM) {
                    return "射程外です（武器射程:${maxRangeM}m / 対象までの距離:${distM}m）。"
                }
                val coverErr = ExpertCombatRules.checkLineOfSightCover(
                    attacker = attacker,
                    targetX = target.expertX,
                    targetY = target.expertY,
                    targetUnit = target,
                    units = units,
                    skirmishes = expertSkirmishAreas,
                    terrainMap = terrainMap
                )
                if (coverErr != null) return coverErr
                return null
            }
        }

        val dist = abs(attacker.area.ordinal - target.area.ordinal)
        if (w.attackKind == "melee") {
            if (dist > 0) return "近接攻撃は同じエリア内の対象にしか届きません。"
            if (!isMeleeArea(attacker.area)) return "乱戦エリア内にいる必要があります。"
        } else {
            val hasRunAndGun = attacker.hasFeat("ランアンドガン")
            if (w.attackKind in listOf("shoot", "gun") && attacker.movedThisTurn == MoveType.NORMAL && !hasRunAndGun) {
                return "通常移動を行った手番は射撃攻撃できません（制限移動または《ランアンドガン》が必要）。"
            }
            if (w.attackKind == "gun" && attacker.isAlly && attacker.loadedBullet == null) {
                return "〈ガン〉で射撃するには、先に補助動作の魔動機術（【ソリッド・バレット】等）で弾丸に魔力を込めてください（メイガスアーツ p.117）。"
            }
            if (dist > w.range) return "射程外です（射程:${w.range} / 距離:$dist）。"
            if (dist == 2) {
                val enemyFront = units.any { it.isAlly != attacker.isAlly && it.isActiveOnField() && it.area == BasicArea.FRONTLINE }
                if (enemyFront && !attacker.hasHawkEye) return "前線に敵がいるため、後方への遠隔攻撃には《鷹の目》が必要です。"
            }
        }
        return null
    }

    fun performWeaponAttack(
        attacker: CombatUnit,
        intendedTarget: CombatUnit,
        targetPartIdx: Int = 0,
        attackerPartIdx: Int = 0,
        declarationFeat: String = attacker.selectedDeclFeat,
        consumeTurnAction: Boolean = true,
        rerollOnMiss: Boolean = false,
        painStrikeBonus: Int = 0
    ): String {
        if (attacker.isActionLocked()) return "行動不能状態のため攻撃できません。"
        val w = attacker.currentWeapon()
        if (attacker.isAlly && attacker.isMounted && attacker.companionType.isEmpty()) {
            val isPureTwoHand = w.usage.contains("2H") && !w.usage.contains("1H")
            val hasJinbaIttai = attacker.learnedRidingArts.any { it.name.contains("人馬一体") }
            if (isPureTwoHand && !hasJinbaIttai) {
                return "騎乗中は片手で手綱を取るため両手用(${w.usage})武器「${w.name}」は使用できません（騎芸【人馬一体】を習得するか、補助動作で下馬してください）。"
            }
        }
        val isMelee = w.attackKind == "melee"
        val bullet = if (w.attackKind == "gun") attacker.loadedBullet else null

        if (bullet != null && bullet.isHeal) {
            return performHealingBulletShot(attacker, w, bullet, intendedTarget, targetPartIdx, consumeTurnAction)
        }

        canWeaponReach(attacker, intendedTarget, w)?.let { return it }
        canTargetPartWithObstacle(attacker, intendedTarget, targetPartIdx, isMelee)?.let { return it }

        if (isExpertCombatMode && isMelee) {
            ExpertCombatRules.engageInSkirmish(attacker, intendedTarget, units, expertSkirmishAreas, ::log)
        }

        // 《なぎ払いⅠ/Ⅱ》またはOPB《乱撃Ⅰ/Ⅱ》宣言時は同乱戦エリア内の敵最大3体/5体を一括攻撃
        if (isMelee && (declarationFeat.contains("なぎ払い") || declarationFeat.contains("薙ぎ払い") || declarationFeat.contains("乱撃"))) {
            val isRangeki = declarationFeat.contains("乱撃")
            if (isRangeki) {
                if (w.usage.contains("2H")) return "《乱撃》は「用法：1H」の武器でのみ宣言できます（OPB p.135）。"
                if (attacker.rangekiUsedThisRound) return "《乱撃》は1ラウンドに1回しか宣言できません（OPB p.135）。"
                attacker.rangekiUsedThisRound = true
            }
            val maxSweep = if (!isRangeki && (declarationFeat.contains("Ⅱ") || declarationFeat.contains("II"))) 5 else 3
            val sweepTargets = (if (attacker.isAlly) activeEnemies() else activeAllies())
                .filter {
                    if (isExpertCombatMode) attacker.skirmishAreaId != null && it.skirmishAreaId == attacker.skirmishAreaId
                    else it.area == attacker.area
                }
                .take(maxSweep)
            if (sweepTargets.size > 1) {
                return performSweepMeleeAttack(attacker, w, sweepTargets, declarationFeat, consumeTurnAction)
            }
        }

        // 宣言特技の効果セット（OPBヴァグランツ戦闘特技対応）
        var declHit = 0
        var declDmg = 0
        var declCritMod = 0
        var armorPierceFactor = 1.0
        var provokeTier = 0
        var sutemiSelfDmg = 0
        var tsuyuharaiActive = false
        var shieldBashTier = 0

        if (declarationFeat.isNotBlank() && !attacker.isDeclarationLocked()) {
            when {
                declarationFeat.contains("全力攻撃Ⅲ") -> { declDmg += 20; attacker.fullAttackActive = true }
                declarationFeat.contains("全力攻撃Ⅱ") -> { declDmg += 12; attacker.fullAttackActive = true }
                declarationFeat.contains("全力攻撃") -> { declDmg += 4; attacker.fullAttackActive = true }
                declarationFeat.contains("必殺攻撃") -> { declCritMod -= 1; attacker.fullAttackActive = true }
                declarationFeat.contains("魔力撃") -> { declDmg += attacker.magicPower + attacker.totalMagicPowerMod(); attacker.magicStrikeActive = true }
                declarationFeat.contains("牽制攻撃Ⅲ") -> { declHit += 3; declDmg -= 6 }
                declarationFeat.contains("牽制攻撃Ⅱ") -> { declHit += 2; declDmg -= 4 }
                declarationFeat.contains("牽制攻撃") -> { declHit += 1; declDmg -= 2 }
                declarationFeat.contains("挑発攻撃Ⅱ") -> { declDmg -= 2; provokeTier = 2 }
                declarationFeat.contains("挑発攻撃") -> { declDmg -= 2; provokeTier = 1 }
                declarationFeat.contains("鎧貫きⅢ") -> armorPierceFactor = 0.0
                declarationFeat.contains("鎧貫きⅡ") -> armorPierceFactor = 0.25
                declarationFeat.contains("鎧貫き") -> armorPierceFactor = 0.5
                declarationFeat.contains("捨て身攻撃Ⅲ") -> { if (isMelee) { declDmg += 30; sutemiSelfDmg = 30 } }
                declarationFeat.contains("捨て身攻撃Ⅱ") -> { if (isMelee) { declDmg += 10; sutemiSelfDmg = 10 } }
                declarationFeat.contains("捨て身攻撃") -> { if (isMelee) { declDmg += 5; sutemiSelfDmg = 5 } }
                declarationFeat.contains("露払い") -> { tsuyuharaiActive = true }
                declarationFeat.contains("跳び蹴り") -> {
                    if (!isExpertCombatMode || attacker.actualMovedMetersThisTurn >= 10) {
                        declHit += 1; declDmg += 5
                    } else {
                        log("  ⚠ 移動妨害等により助走距離が10m未満(${attacker.actualMovedMetersThisTurn}m)のため《跳び蹴り》不発！（ET p.74）")
                    }
                }
                declarationFeat.contains("シールドバッシュⅡ") -> {
                    if (isMelee && attacker.equippedShieldReqStr >= 0) { declHit += 2; shieldBashTier = 2 }
                }
                declarationFeat.contains("シールドバッシュ") -> {
                    if (isMelee && attacker.equippedShieldReqStr >= 0) {
                        declHit += 2
                        shieldBashTier = 1
                        // OPB p.133 リスク：次手番開始時まで使用した〈盾〉の防護点と回避力プラス修正が失われる
                        if (attacker.equippedShieldDef > 0 || attacker.equippedShieldPosEva > 0) {
                            attacker.upsertEffect(
                                TimedEffect(
                                    "risk:shield_bash",
                                    "盾バッシュ隙(防護-${attacker.equippedShieldDef}/回避-${attacker.equippedShieldPosEva})",
                                    attacker.id,
                                    1,
                                    defMod = -attacker.equippedShieldDef,
                                    evaMod = -attacker.equippedShieldPosEva
                                )
                            )
                        }
                    }
                }
                declarationFeat.contains("怒レル熊ノ一撃") -> {
                    if (isMelee) {
                        declDmg += 6
                        attacker.upsertEffect(TimedEffect("bm:bear_strike", "怒レル熊ノ一撃(回避-2)", attacker.id, 1, evaMod = -2))
                        intendedTarget.upsertEffect(TimedEffect("bm:bear_flinch", "熊ノ咆哮怯み(命中-1)", attacker.id, 1, isHarmful = true, hitMod = -1))
                    }
                }
                declarationFeat.contains("部位狙い") -> {
                    declHit -= 2
                    declDmg += 2
                }
                declarationFeat.contains("武器破壊狙い") -> {
                    declHit -= 4
                    intendedTarget.upsertEffect(TimedEffect("bm:wpn_break", "武器損傷(物理D-4)", attacker.id, 1, isHarmful = true, physDmgMod = -4))
                }
                declarationFeat.contains("シャドウステップ") -> {
                    val tier = if (declarationFeat.contains("Ⅱ")) 2 else 1
                    val wantEffect2 = declarationFeat.contains("効果2")
                    val wantEffect1 = declarationFeat.contains("効果1") || !wantEffect2
                    if (wantEffect1) {
                        attacker.shadowStepEvaRerollTier = tier
                    }
                    if (wantEffect2 && isMelee) {
                        // OPB p.134：騎獣等は除外、《ブロッキング》習得者は自身の部位数を2倍として計上
                        fun countSideParts(allySide: Boolean): Int =
                            units.filter {
                                it.isActiveOnField() && it.companionType !in setOf("fellow", "mount") &&
                                    it.isAlly == allySide && areUnitsCoLocatedForCoverOrSupport(it, attacker)
                            }.sumOf { u ->
                                val activeParts = u.parts.count { !it.isDefeated }.coerceAtLeast(1)
                                if (u.hasFeat("ブロッキング")) activeParts * 2 else activeParts
                            }
                        val allyParts = countSideParts(attacker.isAlly)
                        val enemyParts = countSideParts(!attacker.isAlly)
                        if (allyParts > enemyParts) {
                            declDmg += if (tier == 2) 4 else 2
                            log("  🌑 《シャドウステップ》効果2：味方部位数($allyParts)＞敵部位数($enemyParts)により打撃点+${if (tier == 2) 4 else 2}！")
                        } else {
                            log("  ※ 《シャドウステップ》効果2：味方部位数($allyParts)≤敵部位数($enemyParts)のため追加ダメージ不発（OPB p.134）")
                        }
                    }
                }
            }
            log("  [宣言] ${attacker.name}: $declarationFeat")
        }

        var actualTarget = intendedTarget
        var actualPartIdx = targetPartIdx
        if (!isMelee) {
            if (isExpertCombatMode) {
                val (picked, strayed) = ExpertCombatRules.resolveStrayShotTargetIfApplicable(attacker, intendedTarget, units, random)
                if (strayed) {
                    actualTarget = picked
                    actualPartIdx = 0
                    log("  ⚠ 誤射発生！（乱戦エリア内への遠隔攻撃・《ターゲッティング》なし：ET p.73）→ 無作為に ${actualTarget.name} へ！")
                }
            } else if (attacker.area != intendedTarget.area && isMeleeArea(intendedTarget.area) && !attacker.hasTargeting) {
                val pool = units.filter { it.isActiveOnField() && it.companionType != "fellow" && it.area == intendedTarget.area }
                if (pool.isNotEmpty()) {
                    actualTarget = pool[random.nextInt(pool.size)]
                    actualPartIdx = 0
                    log("  ⚠ 誤射発生！（《ターゲッティング》なし）→ 無作為に ${actualTarget.name} へ！")
                }
            }
        }

        val coverer = units.firstOrNull {
            it.isAlly == actualTarget.isAlly && it.isActiveOnField() && areUnitsCoLocatedForCoverOrSupport(it, actualTarget) &&
                it.coverTargetId == actualTarget.id && it.coverUsedCountThisRound < it.coverMaxCount && !it.isActionLocked()
        }
        var coveredAutoHit = false
        if (coverer != null) {
            coverer.coverUsedCountThisRound += 1
            actualTarget = coverer
            actualPartIdx = 0
            coveredAutoHit = true // SW2.5ルール：《かばう》実行時は回避力判定を行えない（自動命中）
            log("  🛡 ${coverer.name} が ${intendedTarget.name} をかばった！（回避不可）")
        }

        val atkPart = attacker.parts.getOrNull(attackerPartIdx)?.takeIf { !it.isDefeated } ?: attacker.primaryPart()
        val defPart = pickTargetablePart(actualTarget, actualPartIdx, isMelee)

        val baseHit = if (attacker.isAlly) w.hitBase else atkPart.hitBase
        val baseFixedHit = if (attacker.isAlly) (w.hitBase + 7) else atkPart.hitFixed
        val usingSelfGrace = attacker.isAlly && attacker.swordGraceSelfPreDeclared && attacker.swordGraceAvailable
        val usingAllyGraceBonus = if (attacker.isAlly) attacker.swordGraceAllySupportBonus else 0
        val graceHitAdd = (if (usingSelfGrace) 4 else 0) + usingAllyGraceBonus
        if (usingAllyGraceBonus > 0) attacker.swordGraceAllySupportBonus = 0
        val etInstantHitAdd = if (!attacker.isAlly) {
            val enh = attacker.treasureEnhancements.firstOrNull {
                it.kind == EpicTreasuryCatalog.TreasureEnhanceKind.INSTANT_ACHIEVE && "instant_ach" !in attacker.treasureUsedFlags
            }
            if (enh != null) {
                attacker.treasureUsedFlags.add("instant_ach")
                val v = enh.kind.effectMagnitude(enh.points)
                log("  💎 [ETトレジャー強化：瞬間達成値] ${attacker.name} の命中達成値 +$v！（1日1回）")
                v
            } else 0
        } else 0
        val hitMod = attacker.totalHitMod(isMelee) + declHit + (bullet?.hitBonus ?: 0) + graceHitAdd + etInstantHitAdd

        fun rollHitOnce(): Triple<Pair<Int, Int>?, Int, Boolean> {
            return if (!attacker.isAlly && useMonsterFixedValue) {
                Triple(null, baseFixedHit + hitMod, false)
            } else if (tsuyuharaiActive) {
                // OPB p.135 《露払い》：命中力判定の2d出目を「5」に固定（1ゾロも6ゾロも発生しない）
                Triple(Pair(2, 3), baseHit + hitMod + 5, false)
            } else {
                val (d1, d2) = roll2d6()
                val s = d1 + d2
                if (s == 2 && attacker.isAlly) awardPcFumbleExp(attacker, "命中力判定(${w.name})")
                Triple(Pair(d1, d2), baseHit + hitMod + s, s == 2)
            }
        }

        var (hitRoll, hitVal, hitAutoFail) = rollHitOnce()
        val hitAutoSuccess = hitRoll != null && (hitRoll!!.first + hitRoll!!.second == 12)
        val atkMethodLabel = if (bullet != null) "${w.name}【${bullet.magicName}】" else if (attacker.isAlly) w.name else atkPart.attackMethod
        log("⚔ ${attacker.name}(${atkPart.name}) → ${actualTarget.name}(${defPart.name}) へ $atkMethodLabel 攻撃！")

        if (hitAutoFail && !rerollOnMiss) {
            val hitDesc = "${baseHit + hitMod}+(${hitRoll!!.first},${hitRoll!!.second})=$hitVal"
            log("  命中判定: $hitDesc 【1ゾロ自動失敗！】" + if (attacker.isAlly) "（経験点+50）" else "")
            if (usingSelfGrace) {
                attacker.swordGraceSelfPreDeclared = false
                log("  ✨ OPBルール：判定失敗のため ${attacker.name} の「剣の恩寵」は失われず温存されました！")
            }
            attacker.consumeOneShotOffense()
            if (bullet != null) attacker.loadedBullet = null
            if (consumeTurnAction) consumeMainAction(attacker)
            return "MISS"
        }

        // ブリンク（メイガスアーツ p.72）：回避判定要求時に自動回避して消滅
        val blinkEf = actualTarget.effects.firstOrNull { it.blinkActive }
        if (blinkEf != null && !coveredAutoHit) {
            blinkEf.blinkActive = false
            actualTarget.effects.remove(blinkEf)
            log("  ✨ ${actualTarget.name} の【ブリンク】発動！ 分身が身代わりとなり自動回避！")
            attacker.consumeOneShotOffense()
            if (bullet != null) attacker.loadedBullet = null
            if (consumeTurnAction) consumeMainAction(attacker)
            return "MISS"
        }

        var isHit: Boolean
        if (coveredAutoHit) {
            isHit = !hitAutoFail
            log("  命中[$hitVal] → かばう身代わりのため【自動命中！】")
        } else {
            val evaMod = actualTarget.totalEvaMod(isMelee, defPart)
            val evaRoll: Pair<Int, Int>?
            val evaVal: Int
            val evaAutoSuccess: Boolean
            val evaAutoFail: Boolean
            if (!actualTarget.isAlly && useMonsterFixedValue) {
                evaRoll = null; evaVal = defPart.evaFixed + evaMod; evaAutoSuccess = false; evaAutoFail = false
            } else {
                val (d1, d2) = roll2d6()
                evaRoll = Pair(d1, d2)
                val s = d1 + d2
                evaAutoFail = (s == 2); evaAutoSuccess = (s == 12); evaVal = defPart.evaBase + evaMod + s
                if (evaAutoFail && actualTarget.isAlly) awardPcFumbleExp(actualTarget, "回避力判定")
            }

            isHit = when {
                hitAutoFail -> false
                evaAutoSuccess -> false
                hitAutoSuccess || evaAutoFail -> true
                else -> hitVal > evaVal
            }

            // 魔物宣言能力「斬り返し」（2回まで命中判定を行える）
            if (!isHit && rerollOnMiss) {
                val second = rollHitOnce()
                hitRoll = second.first; hitVal = second.second; hitAutoFail = second.third
                val s2Auto = hitRoll != null && (hitRoll!!.first + hitRoll!!.second == 12)
                isHit = !hitAutoFail && !evaAutoSuccess && (s2Auto || evaAutoFail || hitVal > evaVal)
                log("  🔁 [斬り返し] 2回目の命中判定($hitVal) vs 回避($evaVal) → ${if (isHit) "【命中！】" else "回避"}")
            } else {
                val hitDesc = if (hitRoll == null) "固定値$hitVal" else "${baseHit + hitMod}+(${hitRoll!!.first},${hitRoll!!.second})=$hitVal"
                val evaDesc = if (evaRoll == null) "固定値$evaVal" else "${defPart.evaBase + evaMod}+(${evaRoll.first},${evaRoll.second})=$evaVal"
                log("  命中[$hitDesc] vs 回避[$evaDesc] → ${if (isHit) "【命中！】" else "回避成功"}")
            }
        }

        // OPB《シャドウステップⅠ/Ⅱ》による回避振り直し（1ラウンド1回）
        if (isHit && !coveredAutoHit && actualTarget.shadowStepEvaRerollTier > 0) {
            val tier = actualTarget.shadowStepEvaRerollTier
            actualTarget.shadowStepEvaRerollTier = 0
            val (rd1, rd2) = roll2d6()
            val rs = rd1 + rd2
            val rBonus = if (tier >= 2) 1 else 0
            val newEva = defPart.evaBase + actualTarget.totalEvaMod(isMelee, defPart) + rBonus + rs
            if (rs == 12 || (rs != 2 && !hitAutoSuccess && newEva >= hitVal)) {
                isHit = false
                log("  🌑 ${actualTarget.name} の《シャドウステップ》発動！ 回避再判定($rd1,$rd2)=$newEva → 【回避成功に逆転！】")
            } else {
                log("  🌑 ${actualTarget.name} の《シャドウステップ》回避再判定($rd1,$rd2)=$newEva → 命中維持")
            }
        }

        if (usingSelfGrace) {
            if (isHit) {
                consumeSwordGraceOf(attacker)
                log("  ✨ ${attacker.name} の「剣の恩寵(+4)」が命中を導いた！（恩寵を消費）")
            } else {
                attacker.swordGraceSelfPreDeclared = false
                log("  ✨ OPBルール：判定失敗のため ${attacker.name} の「剣の恩寵」は失われず温存されました！")
            }
        }
        if (isMelee) attacker.meleeAttackedThisTurn = true
        if (attacker.isAlly && hitRoll != null) {
            advanceBottleDollOn2d6(attacker, hitRoll!!.first + hitRoll!!.second, isHit, "命中判定(${w.name})")
        }
        if (isHit && (w.name.contains("誘雷") || (w.attackKind in setOf("bow", "crossbow") && attacker.hasLightningLureAmmo))) {
            actualTarget.upsertEffect(TimedEffect("ysz:lightning_lure", "⚡誘雷針(降雷誘導)", attacker.id, 18, isHarmful = true))
            log("  ⚡🗡 ${actualTarget.name} に〈誘雷〉の刃/矢が突き刺さった！（引き抜かれるまで【天相：降雷】を誘導）")
        }

        if (!isHit) {
            // グラップラーLv7《カウンター》：近接攻撃を回避成功時に反撃！
            if (isMelee && actualTarget.isAlly && actualTarget.hasFeat("カウンター") && !actualTarget.isActionLocked()) {
                log("  ⚡ ${actualTarget.name} の《カウンター》発動！ ${attacker.name} に反撃ダメージ！")
                val cw = actualTarget.currentWeapon()
                val cRes = calculator.calculate(cw.k, cw.crit.coerceAtLeast(8), cw.db + actualTarget.totalPhysDmgMod(), random)
                if (cRes.isFumble) {
                    awardPcFumbleExp(actualTarget, "カウンター威力")
                } else {
                    val cApplied = (cRes.totalDamage - atkPart.defPoint).coerceAtLeast(0)
                    atkPart.currentHp -= cApplied
                    log("  → カウンター適用ダメージ【$cApplied 点】(残HP ${atkPart.currentHp}/${atkPart.maxHp})")
                    handlePostDamage(attacker, atkPart, actualTarget)
                }
            }
            attacker.consumeOneShotOffense()
            if (bullet != null) attacker.loadedBullet = null
            if (consumeTurnAction) consumeMainAction(attacker)
            return "MISS"
        }

        // ダメージ算出
        val isMagicDmg = w.attackKind == "gun"
        val weaponIsMagical = w.isMagical || attacker.effects.any { it.weaponMagical } || declarationFeat.contains("魔力撃")
        val weaponElement = bullet?.element?.ifEmpty {
            attacker.effects.firstOrNull { it.weaponElement.isNotEmpty() }?.weaponElement.orEmpty()
        } ?: attacker.effects.firstOrNull { it.weaponElement.isNotEmpty() }?.weaponElement.orEmpty()

        // ○通常武器無効チェック
        if (!isMagicDmg && actualTarget.immuneNormalWeapon && !weaponIsMagical && !w.isSilver) {
            log("  🛡 ${actualTarget.name} は【○通常武器無効】のため、銀製・魔法の武器以外の物理ダメージを0点にした！（エンチャント・ウェポンや魔力撃が必要）")
            attacker.consumeOneShotOffense()
            if (consumeTurnAction) consumeMainAction(attacker)
            return "HIT"
        }

        var rawDmg: Int
        if (attacker.isAlly && attacker.use2dFlatDamage) {
            val (d1, d2) = roll2d6()
            val rollSum = d1 + d2
            val flatBonus = w.db + attacker.totalPhysDmgMod() + declDmg
            rawDmg = rollSum + flatBonus
            val signB = if (flatBonus >= 0) "+$flatBonus" else "$flatBonus"
            log("  打撃点(2d$signB): ($d1,$d2)$signB = 算出$rawDmg")
        } else if (attacker.isAlly) {
            val shieldBaseK = attacker.equippedShieldReqStr.coerceAtLeast(0)
            val useK = if (shieldBashTier > 0) shieldBaseK.coerceIn(0, 100) else (bullet?.k ?: w.k)
            val baseWeaponDb = if (shieldBashTier > 0) {
                // 〈盾〉自体の追加Dは0、技能レベル＋筋力Bのみ加算（OPB p.133）
                val meleeSkLv = maxOf(attacker.skillLv("lvFig"), attacker.skillLv("lvGra"), attacker.skillLv("lvFen"), attacker.skillLv("lvBat"))
                meleeSkLv + attacker.strB
            } else w.db
            var critVal = if (shieldBashTier > 0) 12 else (w.crit + (bullet?.critDelta ?: 0) + declCritMod + attacker.effects.sumOf { it.critMod }).coerceAtLeast(8)
            // ○機械の身体 / ○骨の身体 / ○石の身体：刃武器からクリティカルを受けない
            if (!isMagicDmg && shieldBashTier == 0 && w.isBladed && actualTarget.immuneBladedCrit) {
                critVal = 13
                log("  ※ ${actualTarget.name} の身体特性により刃武器クリティカル無効")
            }
            val critRayEf = attacker.effects.firstOrNull { it.critRayBonus > 0 }
            val extraDmgMod = (if (isMagicDmg) attacker.totalMagicDmgMod() else attacker.totalPhysDmgMod()) + declDmg
            val firstRollBoost = critRayEf?.critRayBonus ?: 0
            val kasumetoriActive = isMelee && !w.usage.contains("2H") && shieldBashTier == 0 &&
                attacker.kasumetoriDeclared && !attacker.kasumetoriUsedThisRound && !actualTarget.isAlly
            var kasumetoriTriggered = false
            val res = if (firstRollBoost > 0 || tsuyuharaiActive || kasumetoriActive) {
                if (critRayEf != null) {
                    attacker.effects.remove(critRayEf)
                    log("  ✨ 【クリティカルレイ】適用（1回目の威力出目+${critRayEf.critRayBonus}）")
                }
                if (tsuyuharaiActive) {
                    log("  ⚔ 《露払い》効果適用（威力表の2d出目3〜11をすべて+1！）")
                }
                val (rCalc, interruptedByKasume) = calculateWithOpbRollModifiers(
                    k = useK,
                    crit = critVal,
                    db = baseWeaponDb + extraDmgMod,
                    firstBoost = firstRollBoost,
                    tsuyuharaiAllRolls = tsuyuharaiActive,
                    haltOnFirstCritForKasumetori = kasumetoriActive
                )
                kasumetoriTriggered = interruptedByKasume
                rCalc
            } else {
                calculator.calculate(useK, critVal, baseWeaponDb + extraDmgMod, random)
            }
            if (res.isFumble) {
                awardPcFumbleExp(attacker, "武器威力(${w.name})")
                log("  威力表 k$useK@$critVal: 1回目(1,1) 【1ゾロ！ダメージ0・経験点+50】")
                attacker.consumeOneShotOffense()
                if (bullet != null) attacker.loadedBullet = null
                if (consumeTurnAction) consumeMainAction(attacker)
                return "FUMBLE"
            }
            rawDmg = res.totalDamage
            val rollStr = res.steps.joinToString("+") { "(${it.die1},${it.die2})->${it.damage}" }
            log("  威力表 k$useK@${if (critVal >= 13) "なし" else critVal}: $rollStr + 追加D(${baseWeaponDb + extraDmgMod}) = 算出$rawDmg")
            if (kasumetoriTriggered) {
                attacker.kasumetoriUsedThisRound = true
                attacker.kasumetoriDeclared = false
                val partKey = "${actualTarget.id}:${defPart.basePartName}"
                if (partKey in actualTarget.robbedSpoilParts) {
                    log("  💰 ●《掠め取り》発動（クリティカル中断）→ この部位（${defPart.name}）からは既に掠め取り済みのため追加獲得なし（OPB p.135）")
                } else {
                    actualTarget.robbedSpoilParts.add(partKey)
                    val (sd1, sd2) = roll2d6()
                    val tBonus = if (attacker.hasFeat("トレジャーマスター")) 2 else if (attacker.hasFeat("トレジャーハント")) 1 else 0
                    val sEye = if (attacker.hasFeat("鋭い目")) 1 else 0
                    val sTotal = sd1 + sd2 + tBonus + sEye
                    val spEntry = actualTarget.spoils.firstOrNull { !it.rollRange.contains("自動") && matchesRollRange(it.rollRange, sTotal) }?.itemText ?: "戦利品なし"
                    log("  💰🦅 ●《掠め取り》成功！（クリティカル振り足し中断・1R1回）戦利品判定 2d6=($sd1,$sd2)+${tBonus + sEye}=$sTotal → 「${actualTarget.name}の大切な物」（価値:$spEntry ※売却専用）を即座に獲得！")
                }
            }
        } else {
            val (baseBonus, exprStr) = parseMonsterDmgExpr(atkPart.damageExpr ?: "2d")
            val (d1, d2) = roll2d6()
            val rollSum = d1 + d2
            val painAdd = if (painStrikeBonus > 0 && rollSum >= 10) painStrikeBonus else 0
            var etBurstDmg = 0
            attacker.treasureEnhancements.forEachIndexed { eIdx, enh ->
                val flagKey = "instant_dmg_$eIdx"
                val roundTargetKey = "instant_dmg_r${round}_${actualTarget.id}"
                if (enh.kind == EpicTreasuryCatalog.TreasureEnhanceKind.INSTANT_DMG &&
                    flagKey !in attacker.treasureUsedFlags && roundTargetKey !in attacker.treasureUsedFlags
                ) {
                    attacker.treasureUsedFlags.add(flagKey)
                    attacker.treasureUsedFlags.add(roundTargetKey)
                    etBurstDmg = enh.kind.effectMagnitude(enh.points)
                    log("  💎 [ETトレジャー強化：瞬間打撃点] ${attacker.name} の打撃点 +$etBurstDmg！（1日1回）")
                }
            }
            rawDmg = rollSum + baseBonus + attacker.totalPhysDmgMod() + declDmg + painAdd + etBurstDmg
            val painStr = if (painAdd > 0) " + 痛恨撃($painAdd)" else ""
            val etStr = if (etBurstDmg > 0) " + 瞬間打撃($etBurstDmg)" else ""
            log("  打撃点($exprStr): ($d1,$d2)+$baseBonus$painStr$etStr = 算出$rawDmg")
        }

        var combined = rawDmg
        if (!actualTarget.isAlly && actualTarget.weaknessRevealed) {
            val weakBonus = calcWeaknessBonus(actualTarget.weaknessText, isMagicDmg, weaponElement, actualTarget.weaknessDoubled)
            if (weakBonus > 0) {
                combined += weakBonus
                log("  ＋弱点(${actualTarget.weaknessText})+$weakBonus → 合算$combined")
            }
        } else if (actualTarget.isAlly && actualTarget.pcRacialWeakness.isNotBlank() && !actualTarget.pcWeaknessConcealed) {
            val silverWeak = if (!isMagicDmg && w.isSilver && actualTarget.pcRacialWeakness.contains("銀の武器")) 2 else 0
            val elemWeak = calcWeaknessBonus(actualTarget.pcRacialWeakness, isMagicDmg, weaponElement, false)
            val pcWeakAdd = maxOf(silverWeak, elemWeak)
            if (pcWeakAdd > 0) {
                combined += pcWeakAdd
                log("  ＋種族弱点(${actualTarget.pcRacialWeakness})+$pcWeakAdd → 合算$combined")
            }
        }
        combined = applyMonsterElementalModifiers(actualTarget, combined, weaponElement, isMagicDmg)
        if (actualTarget.isAlly && actualTarget.race.contains("シャドウ") && !actualTarget.race.contains("ナイトメア") &&
            actualTarget.level >= 6 && (weaponElement.contains("毒") || weaponElement.contains("病気") || weaponElement.contains("呪い"))
        ) {
            val moonRed = if (actualTarget.level >= 11) 6 else 3
            combined = (combined - moonRed).coerceAtLeast(0)
            log("  🌙 シャドウ［月光の守り］により${weaponElement}属性ダメージ-${moonRed}点！")
        }

        val extraBladeDef = if (!isMagicDmg && w.isBladed) actualTarget.bladedExtraDef else 0
        val rawDef = if (isMagicDmg) 0 else ((defPart.defPoint + actualTarget.totalDefMod() + extraBladeDef) * armorPierceFactor).toInt().coerceAtLeast(0)
        val flatReduce = (if (isMagicDmg) actualTarget.effects.sumOf { it.magicReduce } else actualTarget.effects.sumOf { it.physReduce }) +
            (if (!isMagicDmg && w.isBladed) actualTarget.slashImpactReduce else 0) +
            (if (weaponElement.isNotEmpty()) actualTarget.effects.sumOf { it.elementReduce[weaponElement] ?: 0 } else 0)

        val fearGeoRed = attacker.effects.filter { it.sourceKey == "geo:恐慌" && it.casterId == actualTarget.id }
            .sumOf { it.attribute.substringAfter("fear_geo:", "0").toIntOrNull() ?: 0 }
        var applied = (combined - rawDef - flatReduce - fearGeoRed).coerceAtLeast(0)
        if (!isMagicDmg && !actualTarget.isAlly && applied > 3) {
            val defEnh = actualTarget.treasureEnhancements.firstOrNull {
                it.kind == EpicTreasuryCatalog.TreasureEnhanceKind.INSTANT_DEF && "instant_def" !in actualTarget.treasureUsedFlags
            }
            if (defEnh != null) {
                actualTarget.treasureUsedFlags.add("instant_def")
                val red = defEnh.kind.effectMagnitude(defEnh.points)
                applied = (applied - red).coerceAtLeast(0)
                log("  💎🛡 [ETトレジャー強化：瞬間防護点] ${actualTarget.name} が物理ダメージを -$red 点軽減！（残適用 $applied 点）")
            }
        }
        val fellowCover = actualTarget.effects.firstOrNull { it.sourceKey == "fellow:cover" }
        if (fellowCover != null && applied > 0) {
            actualTarget.effects.remove(fellowCover)
            log("  🤝 [${fellowCover.label}]発動！ 同行フェローが身代わりとなって ${actualTarget.name} へのダメージ($applied 点)を無効化！")
            applied = 0
        }
        applied = absorbWithBarrier(actualTarget, applied)

        // 騎芸【騎獣の献身】：騎手が物理ダメージでHP0以下になるとき、同エリアの契約騎獣が身代わりになる
        val sacrificeMount = if (!isMagicDmg && actualTarget.isAlly && actualTarget.companionType.isEmpty() &&
            defPart.currentHp - applied <= 0 && actualTarget.learnedRidingArts.any { it.name.contains("騎獣の献身") }
        ) {
            units.firstOrNull { it.companionType == "mount" && it.ownerUnitId == actualTarget.id && it.isActiveOnField() && areUnitsCoLocatedForCoverOrSupport(it, actualTarget) }
        } else null

        if (sacrificeMount != null) {
            val mp = sacrificeMount.primaryPart()
            mp.currentHp -= applied
            log("  🐎 騎芸【騎獣の献身】発動！ ${sacrificeMount.name} が騎手 ${actualTarget.name} の致命傷【$applied 点】を身代わりに受けた！(騎獣残HP ${mp.currentHp}/${mp.maxHp})")
            handlePostDamage(sacrificeMount, mp, attacker)
        } else {
            defPart.currentHp -= applied
            val dmgLabel = if (isMagicDmg) "魔法" else "物理"
            log("  ${dmgLabel}ダメージ: 合算$combined - 防護$rawDef${if (flatReduce > 0) " - 軽減$flatReduce" else ""} = 【適用 $applied 点】→ ${actualTarget.name}(${defPart.name}) 残HP ${defPart.currentHp}/${defPart.maxHp}")
        }

        // ファミリア・蛇［毒牙支援］：主の近接攻撃命中時に毒属性魔法ダメージ1点
        if (attacker.hasSnakeFamiliarPoison && isMelee && !actualTarget.isDefeated() && !actualTarget.immunePoisonDisease) {
            defPart.currentHp -= 1
            log("  🐍 使い魔［毒牙支援］発動！ ${actualTarget.name} に毒属性魔法ダメージ【1点】(残HP ${defPart.currentHp}/${defPart.maxHp})")
        }

        // 《挑発攻撃Ⅰ/Ⅱ》命中時のターゲット誘導付与（知能:高い・なし・精神効果無効には無効）
        if (provokeTier > 0 && applied >= 0 && !actualTarget.isDefeated()) {
            val canProvoke = !actualTarget.immuneMindEffect &&
                actualTarget.intelligence != "なし" &&
                actualTarget.intelligence != "高い" &&
                (provokeTier >= 2 || actualTarget.intelligence != "命令を聞く")
            if (canProvoke) {
                actualTarget.upsertEffect(TimedEffect("provoke", "挑発中(→${attacker.name})", attacker.id, 1, isHarmful = true, provokerId = attacker.id))
                log("  💢 《挑発攻撃》成功！ ${actualTarget.name}(知能:${actualTarget.intelligence})の注意を ${attacker.name} に引きつけた！")
            } else {
                log("  ※ ${actualTarget.name}(知能:${actualTarget.intelligence})には《挑発攻撃》は通じない！")
            }
        }

        // 弾丸追加効果（スタン・バレット／ティアガス・バレット等）
        if (bullet != null && bullet.extraDebuff.isNotEmpty() && !actualTarget.isDefeated()) {
            if (bullet.extraDebuff == "ティアガス") {
                actualTarget.upsertEffect(TimedEffect("bullet:ティアガス", "催涙(全判定-2)", attacker.id, 1, isHarmful = true, hitMod = -2, evaMod = -2, magicCastMod = -2))
                log("  💨 【ティアガス・バレット】効果で ${actualTarget.name} は1R行動判定-2！")
            } else if (bullet.extraDebuff == "スタン") {
                actualTarget.upsertEffect(TimedEffect("bullet:スタン", "麻痺(補助・宣言不可)", attacker.id, 1, isHarmful = true, declarationLocked = true))
                log("  ⚡ 【スタン・バレット】効果で ${actualTarget.name} は1R補助・宣言封じ！")
            }
        }

        // 魔物の攻撃命中時：○毒／麻痺などの自動追加効果判定
        if (!attacker.isAlly && !actualTarget.isDefeated()) {
            applyMonsterOnHitEffects(attacker, atkPart, actualTarget)
        }

        // OPB p.133-134《シールドバッシュⅠ/Ⅱ》：命中したらダメージ処理後に1部位の対象を転倒させる（Ⅰ:1部位かつ二足歩行［飛行でない］ / Ⅱ:移動方法・足の数不問で1部位すべて）＋《追い打ち》1H追撃！
        var knockedDownByBash = false
        if (shieldBashTier > 0 && !actualTarget.isDefeated()) {
            val isSinglePart = actualTarget.parts.size == 1
            val canKnockdown = if (shieldBashTier >= 2) {
                isSinglePart
            } else {
                isSinglePart && actualTarget.flightBonus <= 0
            }
            if (canKnockdown) {
                actualTarget.isProne = true
                knockedDownByBash = true
                log("  🛡💥 《シールドバッシュ${if (shieldBashTier >= 2) "Ⅱ" else "Ⅰ"}》により ${actualTarget.name} を【転倒】（移動不可・命中/回避-2）させた！")
            } else {
                log("  ※ ${actualTarget.name} は${if (!isSinglePart) "複数部位(${actualTarget.parts.size}部位)" else "二足歩行状態ではない"}ため《シールドバッシュ》の転倒無効")
            }
        }
        // OPB《捨て身攻撃Ⅰ〜Ⅲ》：命中時に自身が確定反動ダメージを受ける
        if (sutemiSelfDmg > 0) {
            val selfPart = attacker.primaryPart()
            selfPart.currentHp -= sutemiSelfDmg
            log("  🩸 《捨て身攻撃》の反動で ${attacker.name} に確定【$sutemiSelfDmg 点】ダメージ！(残HP ${selfPart.currentHp}/${selfPart.maxHp})")
            handlePostDamage(attacker, selfPart, attacker)
        }
        handlePostDamage(actualTarget, defPart, attacker, isMeleePhysical = isMelee && !isMagicDmg && applied > 0, appliedDamage = applied)
        attacker.consumeOneShotOffense()
        if (bullet != null) attacker.loadedBullet = null

        // OPB p.133《追い打ち》：《シールドバッシュ》で対象を転倒させた直後、「用法：1H」の近接武器で追加の近接攻撃を1回行う！
        if (knockedDownByBash && attacker.isAlly && attacker.hasFeat("追い打ち") && !actualTarget.isDefeated() && phase != CombatPhase.FINISHED) {
            val oneHandIdx = attacker.weaponOptions.indexOfFirst { it.attackKind == "melee" && !it.usage.contains("2H") }
            if (oneHandIdx >= 0) {
                val prevIdx = attacker.selectedWeaponIndex
                val prevDecl = attacker.selectedDeclFeat
                attacker.selectedWeaponIndex = oneHandIdx
                attacker.selectedDeclFeat = ""
                log("  ⚔💥 OPB《追い打ち》発動！ 転倒した ${actualTarget.name} に1H武器（${attacker.weaponOptions[oneHandIdx].name}）で追加近接攻撃！")
                performWeaponAttack(attacker, actualTarget, actualPartIdx, declarationFeat = "", consumeTurnAction = false)
                attacker.selectedWeaponIndex = prevIdx
                attacker.selectedDeclFeat = prevDecl
            }
        }

        // グラップラー《追加攻撃》または《二刀流》の自動追撃（PC側、1手番1回）
        if (consumeTurnAction && attacker.isAlly && isMelee && !attacker.extraAttackUsedThisTurn && phase != CombatPhase.FINISHED) {
            val hasGrapplerExtra = attacker.hasFeat("追加攻撃") && w.category == "格闘" && !w.usage.contains("2H")
            val secondWeapon = attacker.weaponOptions.withIndex()
                .firstOrNull { it.index != attacker.selectedWeaponIndex && it.value.attackKind == "melee" && !it.value.usage.contains("2H") }
            val hasDualWield = (attacker.hasFeat("両手利き") || attacker.hasFeat("二刀流")) && !w.usage.contains("2H") && secondWeapon != null

            if (hasGrapplerExtra || hasDualWield) {
                attacker.extraAttackUsedThisTurn = true
                val nextTarget = if (!actualTarget.isDefeated()) actualTarget else activeEnemies().firstOrNull { if (isExpertCombatMode) attacker.skirmishAreaId != null && it.skirmishAreaId == attacker.skirmishAreaId else it.area == attacker.area }
                if (nextTarget != null) {
                    val prevIdx = attacker.selectedWeaponIndex
                    val tag = if (hasGrapplerExtra) "《追加攻撃》" else "《両手利き》2撃目"
                    if (hasDualWield && secondWeapon != null) {
                        attacker.selectedWeaponIndex = secondWeapon.index
                    } else if (hasGrapplerExtra && secondWeapon != null && secondWeapon.value.category == "格闘") {
                        attacker.selectedWeaponIndex = secondWeapon.index
                    }
                    log("  🥊 ${attacker.name} の $tag 発動！")
                    performWeaponAttack(attacker, nextTarget, 0, consumeTurnAction = false)
                    attacker.selectedWeaponIndex = prevIdx
                }
            }
        }

        if (consumeTurnAction) consumeMainAction(attacker)
        return "HIT"
    }

    private fun performSweepMeleeAttack(
        attacker: CombatUnit,
        w: CombatWeaponOption,
        targets: List<CombatUnit>,
        declFeat: String,
        consumeTurnAction: Boolean
    ): String {
        val atkPart = attacker.primaryPart()
        val baseHit = if (attacker.isAlly) w.hitBase else atkPart.hitBase
        val baseFixedHit = if (attacker.isAlly) (w.hitBase + 7) else atkPart.hitFixed
        val rangekiPen = if (declFeat.contains("乱撃") && !declFeat.contains("Ⅱ") && !declFeat.contains("II")) -2 else 0
        val hitMod = attacker.totalHitMod(true) + rangekiPen
        val hitVal: Int
        val hitAutoFail: Boolean
        val hitAutoSuccess: Boolean
        if (!attacker.isAlly && useMonsterFixedValue) {
            hitVal = baseFixedHit + hitMod; hitAutoFail = false; hitAutoSuccess = false
            log("⚔ ${attacker.name} の $declFeat！（対象${targets.size}体 / 命中固定値:$hitVal）")
        } else {
            val (d1, d2) = roll2d6()
            val s = d1 + d2
            hitAutoFail = s == 2; hitAutoSuccess = s == 12
            hitVal = baseHit + hitMod + s
            if (hitAutoFail && attacker.isAlly) awardPcFumbleExp(attacker, "範囲命中力判定")
            log("⚔ ${attacker.name} の $declFeat！（対象${targets.size}体 / 命中一括:${baseHit + hitMod}+($d1,$d2)=$hitVal）")
        }
        if (hitAutoFail) {
            log("  【1ゾロ自動失敗！】")
            if (consumeTurnAction) consumeMainAction(attacker)
            return "FUMBLE"
        }
        for (t in targets) {
            if (!t.isActiveOnField()) continue
            val defPart = pickTargetablePart(t, 0, true)
            val evaMod = t.totalEvaMod(true, defPart)
            val evaVal = if (!t.isAlly && useMonsterFixedValue) defPart.evaFixed + evaMod else {
                val (e1, e2) = roll2d6()
                if (e1 + e2 == 2 && t.isAlly) awardPcFumbleExp(t, "回避力判定")
                defPart.evaBase + evaMod + e1 + e2
            }
            if (hitAutoSuccess || hitVal > evaVal) {
                val rawDmg = if (attacker.isAlly) {
                    val res = calculator.calculate(w.k, w.crit.coerceAtLeast(8), w.db + attacker.totalPhysDmgMod(), random)
                    if (res.isFumble) { awardPcFumbleExp(attacker, "なぎ払い威力"); 0 } else res.totalDamage
                } else {
                    val (b, _) = parseMonsterDmgExpr(atkPart.damageExpr ?: "2d")
                    val (r1, r2) = roll2d6()
                    r1 + r2 + b + attacker.totalPhysDmgMod()
                }
                val defTot = defPart.defPoint + t.totalDefMod()
                val app = absorbWithBarrier(t, (rawDmg - defTot - t.effects.sumOf { it.physReduce }).coerceAtLeast(0))
                defPart.currentHp -= app
                log("  → ${t.name}(${defPart.name}): 命中！ 適用ダメージ【$app 点】(残HP ${defPart.currentHp}/${defPart.maxHp})")
                handlePostDamage(t, defPart, attacker, isMeleePhysical = app > 0)
            } else {
                log("  → ${t.name}(${defPart.name}): 回避($evaVal)")
            }
        }
        attacker.consumeOneShotOffense()
        if (consumeTurnAction) consumeMainAction(attacker)
        return "HIT"
    }

    private fun performHealingBulletShot(
        attacker: CombatUnit,
        w: CombatWeaponOption,
        bullet: LoadedBullet,
        target: CombatUnit,
        targetPartIdx: Int,
        consumeTurnAction: Boolean
    ): String {
        val (d1, d2) = roll2d6()
        if (d1 + d2 == 2) {
            awardPcFumbleExp(attacker, "回復弾命中判定")
            log("🔫 ${attacker.name} の回復弾【${bullet.magicName}】: 命中判定1ゾロ失敗！（経験点+50）")
            attacker.loadedBullet = null
            if (consumeTurnAction) consumeMainAction(attacker)
            return "FUMBLE"
        }
        // メイガスアーツ p.119/124: ヒーリング・バレット／トリート・バレットは1ゾロ以外自動命中、クリティカルなし
        val magPwr = magicPowerForSkill(attacker, "lvMag")
        val targets = if (bullet.isArea) activeAllies().filter { areUnitsCoLocatedForCoverOrSupport(it, target) } else listOf(target)
        for (t in targets) {
            if (t.category in setOf("アンデッド", "魔法生物", "魔動機")) continue
            val p = t.parts.getOrNull(targetPartIdx) ?: t.primaryPart()
            val res = calculator.calculate(bullet.k, 13, magPwr, random)
            if (res.isFumble) awardPcFumbleExp(attacker, "回復弾威力")
            val heal = (if (res.isFumble) 0 else res.totalDamage) + t.effects.sumOf { it.healBonus }
            val b = p.currentHp
            p.currentHp = (p.currentHp + heal).coerceAtMost(p.maxHp)
            log("🔫 ${attacker.name} → ${t.name} へ【${bullet.magicName}】命中！ HP+$heal ($b→${p.currentHp}/${p.maxHp})")
        }
        attacker.loadedBullet = null
        if (consumeTurnAction) consumeMainAction(attacker)
        return "HIT"
    }

    private fun calculateWithOpbRollModifiers(
        k: Int,
        crit: Int,
        db: Int,
        firstBoost: Int,
        tsuyuharaiAllRolls: Boolean = false,
        haltOnFirstCritForKasumetori: Boolean = false
    ): Pair<com.example.sw25floating.calc.CalculationResult, Boolean> {
        val safeK = k.coerceIn(0, 100)
        val safeCrit = crit.coerceIn(3, 13)
        val steps = mutableListOf<com.example.sw25floating.calc.DiceRollStep>()
        var ratingTotal = 0
        var count = 0
        var capped = false
        var kasumetoriHalted = false
        while (true) {
            count++
            val (d1, d2) = roll2d6()
            val rawSum = d1 + d2
            var effSum = if (count == 1 && firstBoost > 0) (rawSum + firstBoost).coerceIn(2, 12) else rawSum
            // OPB p.135 《露払い》：威力表の2d出目が3〜11の場合すべて+1（1ゾロ[2]・6ゾロ[12]はそのまま、クリティカル後の振り足しにも有効）
            if (tsuyuharaiAllRolls && effSum in 3..11) {
                effSum = (effSum + 1).coerceAtMost(12)
            }
            if (effSum == 2) {
                steps.add(com.example.sw25floating.calc.DiceRollStep(count, d1, d2, 0, false))
                if (count == 1) {
                    return com.example.sw25floating.calc.CalculationResult(safeK, safeCrit, db, steps, 0, isFumble = true) to false
                }
                break
            }
            val dmg = calculator.lookupDamage(safeK, effSum)
            val isCrit = effSum >= safeCrit
            steps.add(com.example.sw25floating.calc.DiceRollStep(count, d1, d2, dmg, isCrit))
            ratingTotal += dmg
            if (isCrit && haltOnFirstCritForKasumetori) {
                // OPB p.135 ●《掠め取り》：クリティカル発生時に振り足しによるダメージ上昇を行わず直ちにダメージを確定！
                kasumetoriHalted = true
                break
            }
            if (!isCrit) break
            if (count >= 100) {
                capped = true
                break
            }
        }
        return com.example.sw25floating.calc.CalculationResult(
            rating = safeK,
            criticalValue = safeCrit,
            damageBonus = db,
            steps = steps,
            totalDamage = ratingTotal + db,
            isFumble = false,
            capped = capped
        ) to kasumetoriHalted
    }

    // =========================================================================
    // 魔法行使エンジン（メイガスアーツ 第三部 魔法総則・全系統完全準拠）
    // =========================================================================

    fun magicSkillKeyFor(magic: MasterMagic): String = when {
        magic.magicGroup == "true_word_magic" || magic.skillCategory.contains("真語") -> "lvSor"
        magic.magicGroup == "spirit_magic" || magic.skillCategory.contains("操霊") -> "lvCon"
        magic.magicGroup == "deep_wisdom_magic" || magic.skillCategory.contains("深智") -> "deep"
        magic.magicGroup.startsWith("divine") || magic.skillCategory.contains("神聖") -> "lvPri"
        magic.magicGroup == "magitech" || magic.skillCategory.contains("魔動機") -> "lvMag"
        magic.magicGroup.startsWith("fairy") || magic.skillCategory.contains("妖精") -> "lvFai"
        magic.magicGroup == "forest_magic" || magic.skillCategory.contains("森羅") -> "lvDru"
        magic.magicGroup == "summoning_magic" || magic.skillCategory.contains("召異") -> "lvDem"
        else -> "lvSor"
    }

    fun magicPowerForSkill(unit: CombatUnit, skillKey: String): Int {
        if (!unit.isAlly) return (unit.magicPower + unit.totalMagicPowerMod()).coerceAtLeast(0)
        val lv = when (skillKey) {
            "deep" -> maxOf(unit.skillLv("lvSor"), unit.skillLv("lvCon")) // MA p.86: 深智魔法の魔力＝高い方の技能Lv＋知力B
            else -> unit.skillLv(skillKey)
        }
        if (lv <= 0) return 0
        // ドルイドは金属鎧装備時、魔力そのものにペナルティを受ける（MA p.43）
        val druidMetalPen = if (skillKey == "lvDru" && unit.hasMetalArmor && !unit.ignoresArmorCastPenalty) -4 else 0
        return (lv + unit.intB + unit.raceMagicBonus + unit.globalMagicMod + unit.totalMagicPowerMod() + druidMetalPen).coerceAtLeast(0)
    }

    fun armorCastPenaltyFor(unit: CombatUnit, skillKey: String): Int {
        if (!unit.isAlly || unit.ignoresArmorCastPenalty) return 0
        return when (skillKey) {
            "lvSor", "lvCon", "deep" -> when {
                unit.hasMetalArmor -> -4
                unit.hasHeavyNonMetalArmor -> -2
                else -> 0
            }
            "lvFai" -> if (unit.hasMetalArmor) -4 else 0
            "lvDem" -> {
                val vesselMod = MonstrousLoreCatalog.DOOR_IMP_VESSELS.firstOrNull { it.key == unit.doorImpVesselKey }?.castMod ?: 0
                (if (unit.hasMetalArmor) -4 else 0) + vesselMod
            }
            else -> 0 // 神聖魔法・魔動機術は鎧制限なし（MA p.92, p.117）
        }
    }

    /**
     * キャラクターが実際に習得・行使可能な魔法のみを厳密にフィルタリング（メイガスアーツ準拠）
     */
    fun getUsableMagicsForUnit(unit: CombatUnit, query: String = "", onlyPrep: Boolean = false): List<MasterMagic> {
        val database = db ?: return emptyList()
        val all = database.searchMagics(query = query, onlyWithPower = false)
        val q = query.trim().lowercase()

        val sorLv = unit.skillLv("lvSor")
        val conLv = unit.skillLv("lvCon")
        val priLv = unit.skillLv("lvPri")
        val magLv = unit.skillLv("lvMag")
        val faiLv = unit.skillLv("lvFai")
        val druLv = unit.skillLv("lvDru")
        val demLv = unit.skillLv("lvDem")

        val faithClean = normalizeDeityName(unit.faith)
        val swordGroup = deitySwordGroup(faithClean) // 1, 2, 3, or 0(ラーリス=両方 / 未設定=1)

        val limitOverBonus = if (unit.limitOverNextMagic) 1 else 0
        val (baseFairyElemMaxRank, fairySpecialMaxRank) = fairyContractMaxRanks(faiLv, unit.fairyContractMode)
        val fairyElemMaxRank = if (baseFairyElemMaxRank > 0) baseFairyElemMaxRank + limitOverBonus else 0

        return all.filter { m ->
            if (m.magicGroup == "cantrips" || m.skillCategory == "小魔法") return@filter false
            if (onlyPrep && !m.isPrepMagic) return@filter false
            if (q.isNotEmpty() && !m.name.lowercase().contains(q) && !m.summary.lowercase().contains(q) && !m.skillCategory.lowercase().contains(q)) {
                return@filter false
            }

            when {
                m.magicGroup == "true_word_magic" || m.skillCategory == "真語魔法" ->
                    sorLv > 0 && (sorLv + limitOverBonus) >= m.level
                m.magicGroup == "spirit_magic" || m.skillCategory == "操霊魔法" ->
                    conLv > 0 && (conLv + limitOverBonus) >= m.level
                m.magicGroup == "deep_wisdom_magic" || m.skillCategory == "深智魔法" ->
                    sorLv >= 1 && conLv >= 1 && (minOf(sorLv, conLv) + limitOverBonus) >= m.level
                m.magicGroup == "divine_magic_basic" || m.skillCategory == "基本神聖魔法" -> {
                    if (priLv <= 0 || (priLv + limitOverBonus) < m.level) false
                    else if (m.name.contains("†")) swordGroup != 2
                    else if (m.name.contains("‡")) swordGroup == 2 || swordGroup == 9
                    else true
                }
                m.magicGroup == "divine_special" || m.skillCategory == "特殊神聖魔法" -> {
                    priLv > 0 && (priLv + limitOverBonus) >= m.level && faithClean.isNotEmpty() && normalizeDeityName(m.faith) == faithClean
                }
                m.magicGroup == "magitech" || m.skillCategory == "魔動機術" ->
                    magLv > 0 && (magLv + limitOverBonus) >= m.level
                m.magicGroup == "fairy_basic" || m.skillCategory == "基本妖精魔法" ->
                    faiLv > 0 && (faiLv + limitOverBonus) >= m.level
                m.magicGroup == "fairy_special" || m.skillCategory == "特殊妖精魔法" ->
                    fairySpecialMaxRank >= m.level
                m.magicGroup.startsWith("fairy_") || m.skillCategory.startsWith("属性妖精魔法") ->
                    fairyElemMaxRank >= m.level
                m.magicGroup == "forest_magic" || m.skillCategory == "森羅魔法" ->
                    druLv > 0 && (druLv + limitOverBonus) >= m.level
                m.magicGroup == "summoning_magic" || m.skillCategory == "召異魔法" ->
                    demLv > 0 && (demLv + limitOverBonus) >= m.level
                else -> false
            }
        }
    }

    /**
     * 妖精との契約パターン別ランク上限表（メイガスアーツ p.128 完全準拠）
     */
    fun fairyContractMaxRanks(faiLv: Int, mode: String): Pair<Int, Int> {
        if (faiLv <= 0) return 0 to 0
        if (faiLv < 3 || mode == "4系統") return faiLv to 0
        return if (mode == "3系統") {
            val r = when (faiLv) {
                3 -> 4; 4 -> 5; 5 -> 6; 6 -> 8; 7 -> 9; 8 -> 10
                9 -> 12; 10 -> 13; 11 -> 14; else -> 15
            }
            r to 0
        } else {
            // 全系統契約: 属性ランク & 特殊妖精魔法(カオス系)ランク
            when (faiLv) {
                3 -> 2 to 1; 4 -> 3 to 1; 5 -> 4 to 1
                6 -> 4 to 2; 7 -> 5 to 2; 8 -> 6 to 2
                9 -> 6 to 3; 10 -> 7 to 3; 11 -> 8 to 3
                12 -> 8 to 4; 13 -> 9 to 4; 14 -> 10 to 4
                else -> 10 to 5
            }
        }
    }

    private fun normalizeDeityName(raw: String): String {
        if (raw.isBlank()) return ""
        val s = raw.replace("＝", "=").replace("“", "").replace("”", "").replace("\"", "").trim()
        val known = listOf(
            "ライフォス", "ティダン", "キルヒア", "アステリア", "グレンダール", "ガメル",
            "シーン", "ミルタバル", "イーヴ", "ハルーラ", "ミリッツァ", "ダリオン",
            "ミィルズ", "アールマータ", "パロ", "アーデニ",
            "フルシル", "ストラスフォード", "サドゥール",
            "テケルロコ",
            "ダルクレム", "エイリャーク", "ツァイデス", "ニバセプス", "グルヴァゾ", "ゾラス=バレス", "メイガル",
            "ラーリス"
        )
        return known.firstOrNull { s.contains(it) } ?: s.substringAfterLast("神").trim()
    }

    private fun deitySwordGroup(cleanDeity: String): Int = when (cleanDeity) {
        "ラーリス" -> 9 // 双方向使可能（メイガスアーツ p.93）
        "ダルクレム", "エイリャーク", "ツァイデス", "ニバセプス", "グルヴァゾ", "ゾラス=バレス", "メイガル" -> 2
        "キルヒア", "パロ", "アーデニ" -> 3
        else -> 1
    }

    private fun deityRankTier(cleanDeity: String): String = when (cleanDeity) {
        "ライフォス", "ティダン", "アステリア", "グレンダール", "ガメル", "キルヒア", "ダルクレム" -> "古代神"
        "フルシル", "ストラスフォード", "サドゥール", "メイガル" -> "小神"
        else -> "大神"
    }

    /**
     * 魔法行使（単体・範囲・《魔法拡大／数》・《魔法制御》・補助動作魔法・弾丸装填・抵抗半減Cなし端数切上げ完全対応）
     */
    fun castMagic(
        caster: CombatUnit,
        magic: MasterMagic,
        target: CombatUnit,
        targetPartIdx: Int = 0,
        extraTargets: List<CombatUnit> = emptyList(),
        useControlExcludeAllies: Boolean = caster.hasFeat("魔法制御"),
        useCrystal: Boolean = true,
        isPrep: Boolean = false,
        rangeExpandMult: Int = 1,
        areaExpandSteps: Int = 0,
        customOriginCoord: Pair<Double, Double>? = null,
        customTargetCoord: Pair<Double, Double>? = null
    ): String {
        if (caster.isActionLocked()) return "行動不能状態のため魔法を行使できません。"
        val skKey = magicSkillKeyFor(magic)
        if (caster.effects.any { it.sourceKey == "race:beast_form" } && skKey != "lvDru") {
            return "［獣変貌］中は森羅魔法以外の魔法を行使できません（ML p.10：森羅魔法のみ行使可）。"
        }
        val isAux = magic.isAuxiliaryMagic

        if (!isPrep) {
            if (caster.movedThisTurn == MoveType.NORMAL || caster.movedThisTurn == MoveType.FULL) {
                // 森羅魔法の補助動作支援魔法でも移動制限自体は制限移動が必要（MA p.65）
                return "通常移動・全力移動を行った手番は魔法を行使できません（制限移動が必要：メイガスアーツ p.55/p.65）。"
            }
            if (caster.movedThisTurn == MoveType.NONE) caster.movedThisTurn = MoveType.LIMITED
        } else {
            if (nonLethalMagiBattle) return "学園公式“魔技戦”ルールにより、戦闘開始前の事前魔法行使は禁止されています（ユーシズ p.84）。"
            if (!magic.isPrepMagic) return "【${magic.name}】には△がないため戦闘準備では行使できません。"
            if (!caster.prepUsedKeys.add("magic:${magic.name}")) return "戦闘準備で同じ魔法【${magic.name}】は1回しか行使できません（メイガスアーツ p.65）。"
        }

        // 媒体チェック（PC側）
        if (caster.isAlly) {
            when (skKey) {
                "lvPri" -> if (!caster.hasHolySymbol) return "神聖魔法の行使に必須の〈聖印〉を所持していません。"
                "lvMag" -> if (caster.magisphereMaxTier <= 0) return "魔動機術の行使に必須の〈マギスフィア〉を所持していません。"
                "lvSor", "lvCon", "deep" -> if (!caster.hasMagicCatalyst && !caster.ignoresArmorCastPenalty) return "〈魔法の発動体〉または杖を所持していません。"
                "lvFai" -> if (caster.fairyGemCount <= 0) return "妖精魔法の行使に必須の〈妖精使いの宝石〉を所持していません。"
            }
            if (magic.target.contains("弾丸") && caster.weaponOptions.none { it.attackKind == "gun" }) {
                return "弾丸魔法の対象となる〈ガン〉を装備していません。"
            }
        }

        // 【ゴッド・フィスト】（MA p.97: 古代神 MP12/k40@10, 大神 MP10/k30@11, 小神 MP8/k20@12）＆【スリーショット・ライトニング】（基本戦闘3本束ね=k30@10）
        val cleanSpellName = magic.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        val deityRank = deityRankTier(normalizeDeityName(caster.faith))
        val baseMp = if (cleanSpellName == "ゴッド・フィスト") {
            when (deityRank) { "古代神" -> 12; "小神" -> 8; else -> 10 }
        } else (magic.mpCost ?: 0)
        val effK: Int? = when {
            cleanSpellName == "ゴッド・フィスト" -> when (deityRank) { "古代神" -> 40; "小神" -> 20; else -> 30 }
            cleanSpellName == "スリーショット・ライトニング" -> 30
            else -> magic.k
        }
        val effC: Int? = when {
            cleanSpellName == "ゴッド・フィスト" -> when (deityRank) { "古代神" -> 10; "小神" -> 12; else -> 11 }
            cleanSpellName == "ジャイアントキック" || cleanSpellName == "シュートアロー" -> 11
            cleanSpellName == "アースハンマー" -> 12
            magic.c != null -> magic.c
            effK != null && !isNoCritRatingMagic(cleanSpellName, magic) -> 10 // MA p.63: ダメージ威力魔法の標準C値は10
            effK != null -> 13 // 回復魔法・C値なし明記魔法はクリティカルなし
            else -> null
        }

        val usingStreamMagic = caster.streamMagicNextMagic
        if (usingStreamMagic) {
            val tRaw = magic.target.trim()
            val singleTargetOnly = (tRaw == "1体" || tRaw == "任意の地点") &&
                !tRaw.contains("1体X") && !tRaw.contains("1体全") && !tRaw.contains("・")
            val validStreamRange = (magic.rangeShape.contains("1(") || magic.rangeShape.contains("2(") || magic.rangeShape.startsWith("1") || magic.rangeShape.startsWith("2")) &&
                !magic.rangeShape.contains("接触") && !magic.rangeShape.contains("術者")
            if (!singleTargetOnly || !validStreamRange) {
                return "《ストリームマジック》は「対象：1体」（1体X／1体全／1体・1体除く）かつ「射程：1(10m)〜2(50m)」の魔法にのみ適用できます（ユーシズ p.103）。"
            }
        }
        val usingLimitOver = caster.limitOverNextMagic
        val usingBurstMagic = caster.burstMagicNextMagic
        if (usingBurstMagic && caster.manaCrystals.none { it >= 5 }) {
            return "《バーストマジック》の発動には5点以上の〈魔晶石〉1個が必要です（ユーシズ p.103）。"
        }

        val effRangeMult = rangeExpandMult.coerceAtLeast(1)
        val effAreaSteps = areaExpandSteps.coerceAtLeast(0)
        val effectiveMagicForGeom = if (usingStreamMagic) magic.copy(target = "1体全", rangeShape = magic.rangeShape.substringBefore("／") + "／貫通") else magic
        val geom = ExpertCombatRules.parseSpellGeometry(effectiveMagicForGeom, effRangeMult, effAreaSteps)
        val isAreaSpell = usingStreamMagic || magic.target.contains("エリア") || magic.target.contains("すべて") ||
            magic.rangeShape.contains("貫通") || magic.rangeShape.contains("突破") || geom.aoeRadiusMeters > 0

        // 射程・遮蔽・空間対象解決（熟練戦闘2D SRPG vs 基本戦闘3エリア）
        val allTargets: List<CombatUnit>
        if (isExpertCombatMode && !isPrep) {
            val (ox, oy) = if (customOriginCoord != null && caster.hasMeasuringWandItem) {
                val wandDist = ExpertCombatRules.distanceMetersCeil(caster.expertX, caster.expertY, customOriginCoord.first, customOriginCoord.second)
                if (wandDist > geom.baseRangeMeters) {
                    return "〈測量のワンド〉の起点が魔法射程(${geom.baseRangeMeters}m)を超えています（${wandDist}m）。"
                }
                customOriginCoord
            } else {
                caster.expertX to caster.expertY
            }
            val (tx, ty) = customTargetCoord ?: if (geom.isSelfOrigin) (caster.expertX to caster.expertY) else ExpertCombatRules.effectiveAoeCoord(target, expertSkirmishAreas)

            if (!geom.isSelfOrigin) {
                if (geom.isTouch) {
                    val sameSk = caster.skirmishAreaId != null && caster.skirmishAreaId == target.skirmishAreaId
                    val dTouch = ExpertCombatRules.unitDistanceCeil(caster, target, expertSkirmishAreas)
                    if (!sameSk && dTouch > 0) {
                        return "【射程：接触】の魔法は同座標(0m)または同一乱戦エリアの対象にしか行使できません（現在距離:${dTouch}m）。"
                    }
                } else {
                    val distM = ExpertCombatRules.distanceMetersCeil(ox, oy, tx, ty)
                    if (distM > geom.baseRangeMeters) {
                        return "射程外です（射程:${geom.baseRangeMeters}m / 対象までの距離:${distM}m — 《魔法拡大／距離》または移動で接近してください）。"
                    }
                    if (geom.shapeKind in setOf("shoot", "point") && distM > 0) {
                        val coverErr = ExpertCombatRules.checkLineOfSightCover(
                            attacker = caster,
                            targetX = tx,
                            targetY = ty,
                            targetUnit = if (customTargetCoord == null) target else null,
                            units = units,
                            skirmishes = expertSkirmishAreas,
                            terrainMap = terrainMap
                        )
                        if (coverErr != null) return coverErr
                    }
                }
            }

            allTargets = when {
                geom.shapeKind == "pierce" || geom.shapeKind == "breakthrough" -> {
                    if (customOriginCoord != null && caster.hasMeasuringWandItem) {
                        log("  🪄 〈測量のワンド〉発動！起点 (${ExpertCombatRules.fmtCoord(ox)},${ExpertCombatRules.fmtCoord(oy)}) → 終点 (${ExpertCombatRules.fmtCoord(tx)},${ExpertCombatRules.fmtCoord(ty)}) へ幅2m射線を設定！（ET p.127）")
                    }
                    val hits = ExpertCombatRules.resolvePiercingCorridorTargets(
                        caster = caster,
                        originX = ox,
                        originY = oy,
                        endX = tx,
                        endY = ty,
                        primaryTarget = if (customTargetCoord == null) target else null,
                        units = units,
                        skirmishes = expertSkirmishAreas,
                        useControlExcludeAllies = useControlExcludeAllies && caster.hasFeat("魔法制御"),
                        hasNoEscapeGlasses = caster.hasNoEscapeGlassesItem,
                        random = random,
                        logFn = ::log
                    )
                    if (geom.shapeKind == "breakthrough") {
                        val bq = kotlin.math.round(tx).toInt()
                        val br = kotlin.math.round(ty).toInt()
                        val stH = HexCoord(caster.displayHexQ, caster.displayHexR)
                        caster.skirmishAreaId = null
                        caster.setHexCoord(bq, br, expertEncounterDistanceM)
                        caster.turnMovedHexPath = HexCoord.buildStepPath(stH.q, stH.r, bq, br)
                        ExpertCombatRules.reconcileSkirmishAreas(units, expertSkirmishAreas, ::log)
                        log("  ⚡ 【形状：突破】により ${caster.name} は移動妨害を無視して Hex($bq,$br) へ突破移動！（ET p.73）")
                    }
                    hits.ifEmpty { if (customTargetCoord == null) listOf(target) else emptyList() }
                }
                geom.aoeRadiusMeters > 0 -> {
                    val wantAllies = isHealingOrBuffMagic(magic)
                    val excludeFlag = if (useControlExcludeAllies && caster.hasFeat("魔法制御")) !wantAllies else null
                    val centerX = if (geom.isSelfOrigin) caster.expertX else tx
                    val centerY = if (geom.isSelfOrigin) caster.expertY else ty
                    val hits = ExpertCombatRules.collectCircularAoeTargets(
                        caster = caster,
                        centerX = centerX,
                        centerY = centerY,
                        radiusMeters = geom.aoeRadiusMeters,
                        units = units,
                        skirmishes = expertSkirmishAreas,
                        excludeSide = excludeFlag
                    )
                    log("  🎯 範囲魔法［中心 (${ExpertCombatRules.fmtCoord(centerX)},${ExpertCombatRules.fmtCoord(centerY)}) / 半径${geom.aoeRadiusMeters}m］対象: ${hits.joinToString("、") { it.name }.ifBlank { "なし" }}")
                    hits
                }
                cleanSpellName == "ダブルストンプ" -> {
                    val nearEnemies = units.filter {
                        it.isActiveOnField() && it.isAlly != caster.isAlly &&
                            ExpertCombatRules.unitDistanceCeil(caster, it, expertSkirmishAreas) <= geom.baseRangeMeters
                    }
                    (listOf(target) + nearEnemies.filter { it.id != target.id }).take(2)
                }
                else -> {
                    val candidates = (listOf(target) + extraTargets).distinctBy { it.id }
                    for (t in candidates) {
                        val dt = ExpertCombatRules.unitDistanceCeil(caster, t, expertSkirmishAreas)
                        if (!geom.isSelfOrigin && dt > geom.baseRangeMeters) {
                            return "《魔法拡大／数》の対象「${t.name}」が射程(${geom.baseRangeMeters}m)外です（距離:${dt}m）。"
                        }
                    }
                    candidates
                }
            }
            if (allTargets.isEmpty() && !geom.isSelfOrigin) {
                return "指定した範囲内に有効な対象が1体もいません。"
            }
            if (geom.isTouch && target.isAlly != caster.isAlly) {
                ExpertCombatRules.engageInSkirmish(caster, target, units, expertSkirmishAreas, ::log)
            }
        } else {
            val dist = abs(caster.area.ordinal - target.area.ordinal)
            val magicRange = when {
                magic.rangeShape.contains("2(") || magic.rangeShape.startsWith("2") || magic.rangeShape.contains("無限") -> 2
                magic.rangeShape.contains("1(") || magic.rangeShape.startsWith("1") -> 1
                else -> 0
            }
            if (!isPrep && dist > magicRange && !magic.rangeShape.contains("術者") && magic.target != "術者") {
                return "射程外です（${magic.rangeShape} / 距離:$dist）。"
            }
            allTargets = if (usingStreamMagic) {
                val pool = units.filter { it.isActiveOnField() && it.area == target.area && it.id != caster.id && it.id != target.id }
                val pierced = mutableListOf(target)
                for (cand in pool) {
                    val r1d = roll1d6()
                    val featherShift = if (caster.hasLuckyFeatherItem) {
                        if (cand.isAlly == caster.isAlly && r1d == 3) 1 else if (cand.isAlly != caster.isAlly && r1d == 4) -1 else 0
                    } else 0
                    val adj = r1d + featherShift
                    if (adj <= 3) {
                        if (!(useControlExcludeAllies && caster.hasFeat("魔法制御") && cand.isAlly == caster.isAlly)) {
                            pierced.add(cand)
                            log("  🌊 《ストリームマジック》貫通射線巻き込み判定(${cand.name}): 1d=$r1d${if (featherShift != 0) "(幸運の羽→$adj)" else ""} ⇒ 射線命中！")
                        }
                    } else {
                        log("  🌊 《ストリームマジック》貫通射線巻き込み判定(${cand.name}): 1d=$r1d${if (featherShift != 0) "(幸運の羽→$adj)" else ""} ⇒ 巻き込み回避")
                    }
                }
                pierced
            } else if (isAreaSpell) {
                val pool = units.filter { it.isActiveOnField() && it.area == target.area }
                if (useControlExcludeAllies && caster.hasFeat("魔法制御")) {
                    val wantAllies = isHealingOrBuffMagic(magic)
                    pool.filter { it.isAlly == (if (wantAllies) caster.isAlly else !caster.isAlly) }
                } else pool
            } else if (cleanSpellName == "ダブルストンプ") {
                val sameAreaEnemies = units.filter { it.isActiveOnField() && it.isAlly != caster.isAlly && it.area == target.area }
                (listOf(target) + sameAreaEnemies.filter { it.id != target.id }).take(2)
            } else {
                (listOf(target) + extraTargets).distinctBy { it.id }
            }
        }

        val countMult = if (!isAreaSpell && cleanSpellName != "ダブルストンプ" && allTargets.size > 1) allTargets.size else 1
        val expandMultiplier = countMult * effRangeMult * (1 + effAreaSteps)
        val symGroup = if (skKey == "lvDru") MonstrousLoreCatalog.symbolicLoreBaseGroup(cleanSpellName) else null
        if (symGroup != null) {
            if (expandMultiplier > 1) {
                return "シンボリックロア【${magic.name}】には《魔法拡大／＊》を適用できません（ML p.12）。"
            }
            val invalidTarget = allTargets.firstOrNull { !it.isAlly && it.category !in MonstrousLoreCatalog.SYMBOLIC_LORE_ELIGIBLE_CATEGORIES }
                ?: allTargets.firstOrNull { it.companionType == "golem" || it.category in setOf("魔法生物", "魔動機", "アンデッド", "魔神", "ゴーレム") }
            if (invalidTarget != null) {
                return "シンボリックロアは「人族・蛮族・動物・植物・幻獣・妖精」（〈受益者のシンボル〉所持者）にしか行使できません（対象外: ${invalidTarget.name}・ML p.11）。"
            }
            val already = allTargets.firstOrNull { symGroup in it.symbolicLoreAppliedGroups }
            if (already != null) {
                return "同じ対象（${already.name}）に同系統のシンボリックロア【${symGroup}】を重複・1日2回以上付与することはできません（ML p.11-12）。"
            }
        }
        if (usingLimitOver && expandMultiplier > 1) {
            return "《リミットオーバー》適用中はあらゆる《魔法拡大／＊》を同時宣言できません（ユーシズ p.103）。"
        }
        val quickCastEligible = caster.isAlly && !caster.isDeclarationLocked() && !usingStreamMagic && !usingLimitOver && !usingBurstMagic &&
            (caster.selectedDeclFeat.contains("クイックキャスト") || (caster.selectedDeclFeat.isBlank() && caster.hasFeat("クイックキャスト") && expandMultiplier == 1)) &&
            expandMultiplier == 1 && magic.resistance.contains("消滅")
        val quickAdjustedBaseMp = if (quickCastEligible && baseMp > 1) (baseMp + 1) / 2 else baseMp
        var secretAdjustedBaseMp = quickAdjustedBaseMp
        if (usingStreamMagic) secretAdjustedBaseMp *= 2
        if (usingLimitOver) {
            secretAdjustedBaseMp = if (caster.hasFeat("魔法拡大の達人")) (secretAdjustedBaseMp * 3 + 1) / 2 else secretAdjustedBaseMp * 2
        }
        val totalMpCost = calcAdjustedMpCost(
            caster,
            secretAdjustedBaseMp,
            skKey,
            targetMultiplier = expandMultiplier,
            allowReduction = !cleanSpellName.contains("トランスファー・マナポイント")
        )

        val burstCrystalIdx = if (usingBurstMagic) caster.manaCrystals.indexOfFirst { it >= 5 } else -1
        val burstCrystalSurplus = if (burstCrystalIdx >= 0) (caster.manaCrystals[burstCrystalIdx] - 5).coerceAtLeast(0) else 0
        if (usingBurstMagic) {
            if (caster.primaryPart().currentMp + burstCrystalSurplus < totalMpCost) {
                return "《バーストマジック》のMPが不足しています（消費:$totalMpCost / 魔晶石余剰充当:$burstCrystalSurplus + 残MP:${caster.primaryPart().currentMp}）。"
            }
        } else if (!canAffordMpWithCrystal(caster, totalMpCost, useCrystal)) {
            return "MPが不足しています（消費:$totalMpCost / 残:${caster.primaryPart().currentMp}）。"
        }

        // 1. 補助動作・戦闘準備での行使（メイガスアーツ p.65: サイコロを振らず達成値0で自動成功！）
        if (isAux || isPrep) {
            spendMpWithCrystal(caster, totalMpCost, useCrystal)
            log("✨ [${if (isPrep) "戦闘準備" else "補助魔法"}] ${caster.name}: 【${magic.name}】発動！(MP-$totalMpCost / 自動成功)")
            applyAuxiliaryOrBuffMagic(caster, magic, allTargets, effK, effC)
            return "OK"
        }

        // 2. 主動作での魔法行使判定（ハイマン［魔法の申し子］AR p.10: 6ゾロで消費MP0、Lv6以上は1ゾロでも消費MP0・魔晶石消費も免除）
        val magPwr = magicPowerForSkill(caster, skKey)
        val armorPen = armorCastPenaltyFor(caster, skKey)
        val prevCastCount = caster.castSpellCounts[cleanSpellName] ?: 0
        caster.castSpellCounts[cleanSpellName] = prevCastCount + 1
        val canUseCunning = !caster.isDeclarationLocked() && !quickCastEligible &&
            (caster.selectedDeclFeat.contains("カニングキャスト") || (caster.selectedDeclFeat.isBlank() && expandMultiplier == 1))
        val cunningBonus = when {
            canUseCunning && prevCastCount >= 1 && caster.hasFeat("カニングキャストⅡ") -> 3
            canUseCunning && prevCastCount >= 1 && (caster.hasFeat("カニングキャストⅠ") || caster.hasFeat("カニングキャスト")) -> 2
            else -> 0
        }
        val usingSelfGrace = caster.isAlly && caster.swordGraceSelfPreDeclared && caster.swordGraceAvailable
        val usingAllyGraceBonus = if (caster.isAlly) caster.swordGraceAllySupportBonus else 0
        if (usingAllyGraceBonus > 0) caster.swordGraceAllySupportBonus = 0
        val graceCastAdd = (if (usingSelfGrace) 4 else 0) + usingAllyGraceBonus
        val castMod = caster.totalMagicCastMod() + armorPen + cunningBonus + graceCastAdd
        val (d1, d2) = if (!caster.isAlly && useMonsterFixedValue) Pair(3, 4) else roll2d6()
        val sum = d1 + d2
        val isFumble = (caster.isAlly || !useMonsterFixedValue) && sum == 2
        val isSixZoro = (caster.isAlly || !useMonsterFixedValue) && sum == 12
        val isHighmanZeroMp = caster.race.contains("ハイマン") &&
            (isSixZoro || (isFumble && caster.level >= 6))
        val actualMpSpent = if (isHighmanZeroMp) 0 else totalMpCost
        if (!isHighmanZeroMp) {
            if (usingBurstMagic && burstCrystalIdx >= 0) {
                val cVal = caster.manaCrystals.removeAt(burstCrystalIdx)
                val surplusUsed = minOf(burstCrystalSurplus, totalMpCost)
                val selfMpUsed = (totalMpCost - surplusUsed).coerceAtLeast(0)
                val cp = caster.primaryPart()
                cp.currentMp -= selfMpUsed
                if (selfMpUsed > 0) {
                    cp.maxMp = (cp.maxMp - selfMpUsed).coerceAtLeast(0)
                    cp.currentMp = cp.currentMp.coerceAtMost(cp.maxMp)
                }
                log("  💥 《バーストマジック》発動！〈魔晶石(${cVal}点)〉を粉砕消費（余剰${surplusUsed}点充当 / 自身消費MP:$selfMpUsed → 1日の間、最大MP-${selfMpUsed}減少［現在最大MP:${cp.maxMp}］）！")
            } else {
                spendMpWithCrystal(caster, totalMpCost, useCrystal)
            }
        }
        if (usingStreamMagic) {
            caster.streamMagicNextMagic = false
            log("  🌊 《ストリームマジック》適用！（対象:1体 → 形状:貫通・基本MP2倍）")
        }
        if (usingBurstMagic) {
            caster.burstMagicNextMagic = false
            caster.effects.removeAll { it.sourceKey == "ysz:burst_magic" }
        }
        caster.magicCastThisTurn = true
        if (quickCastEligible && baseMp > 1) {
            log("  ⚡ 《クイックキャスト》適用！（抵抗:消滅のため消費MP $baseMp → $quickAdjustedBaseMp）")
        }
        if (cunningBonus > 0) {
            log("  🔥 《カニングキャスト》発動！（【$cleanSpellName】${prevCastCount + 1}回目の行使：達成値+$cunningBonus）")
        }
        if (usingSelfGrace) {
            if (isFumble) {
                caster.swordGraceSelfPreDeclared = false
                log("  ✨ OPBルール：1ゾロ失敗のため ${caster.name} の「剣の恩寵」は失われず温存されました！")
            } else {
                consumeSwordGraceOf(caster)
                log("  ✨ ${caster.name} の「剣の恩寵(+4)」を行使判定に適用！（恩寵を消費）")
            }
        }
        val castVal = magPwr + castMod + sum

        val penNote = if (armorPen != 0) "(鎧修正$armorPen)" else ""
        val formulaTag = describeMagicFormulaBadge(magic, caster)
        val mpTag = if (isHighmanZeroMp) "MP-0［魔法の申し子発動!］" else "MP-$actualMpSpent"
        log("✨ ${caster.name} は${magic.skillCategory}【${magic.name}】$formulaTag を行使！($mpTag / 魔力$magPwr$penNote+($d1,$d2)=$castVal)")
        caster.consumeOneShotCast()
        if (caster.isAlly) {
            advanceBottleDollOn2d6(caster, sum, !isFumble, "魔法行使(${magic.name})")
            if (caster.hasVandorShieldItem && caster.meleeAttackedThisTurn && caster.primaryPart().currentMp >= 1 &&
                caster.effects.none { it.sourceKey == "ysz:vandor_shield" }
            ) {
                caster.primaryPart().currentMp -= 1
                caster.upsertEffect(TimedEffect("ysz:vandor_shield", "ヴァンドルの方盾(回避+1)", caster.id, 1, evaMod = 1))
                log("  🛡✨ ${caster.name} の★〈ヴァンドルの方盾〉発動！（マルチアクション達成＋MP1消費 → 次手番まで回避力判定+1！）")
            }
        }

        if (isFumble) {
            if (caster.isAlly) awardPcFumbleExp(caster, "魔法行使(${magic.name})")
            log("  【1ゾロ自動失敗！】（経験点+50）")
            consumeMainAction(caster)
            return "FUMBLE"
        }

        // 術者自身への特殊生成・MP獲得魔法（攻撃ダメージ魔法として誤爆しないよう専用処理！）
        if (cleanSpellName in setOf("ナチュラルパワー", "ナチュラルパワーII", "ナチュラルパワーⅡ")) {
            val npK = effK ?: if (cleanSpellName.contains("II") || cleanSpellName.contains("Ⅱ")) 30 else 10
            val npRes = calculator.calculate(npK, 13, 0, random) // MA p.181: クリティカルなし、魔力追加なし
            if (npRes.isFumble) awardPcFumbleExp(caster, "ナチュラルパワー威力")
            val gainMp = if (npRes.isFumble) 0 else npRes.totalDamage
            val rollInfo = formatRatingSteps(npRes, npK, 13, 0, "威力表")
            val cp = caster.primaryPart()
            val before = cp.currentMp
            cp.currentMp = (cp.currentMp + gainMp).coerceAtMost(cp.maxMp + gainMp)
            log("  → ${caster.name}: [$rollInfo] → 一時MP +$gainMp 獲得 ($before→${cp.currentMp})")
            consumeMainAction(caster)
            return "OK"
        }
        if (cleanSpellName == "ソウルイーター") {
            val gainMp = caster.skillLv("lvDem").coerceAtLeast(1)
            val cp = caster.primaryPart()
            val before = cp.currentMp
            cp.currentMp = (cp.currentMp + gainMp).coerceAtMost(cp.maxMp)
            log("  → ${caster.name}: [固定式(召異Lv$gainMp)] → MP +$gainMp 回復 ($before→${cp.currentMp}/${cp.maxMp})")
            consumeMainAction(caster)
            return "OK"
        }
        if (cleanSpellName in setOf("デモンズブレード", "パイルシューター", "オメガシューター")) {
            val wK = effK ?: 50
            val wC = (effC ?: 10).coerceIn(8, 12)
            val hitSkill = if (cleanSpellName == "デモンズブレード") "lvDem" else "lvFig"
            val hitScore = if (cleanSpellName == "デモンズブレード") (caster.skillLv("lvDem") + caster.dexB)
            else (maxOf(caster.skillLv("lvFig"), caster.skillLv("lvGra"), caster.skillLv("lvFen"), caster.skillLv("lvSho")) + caster.dexB)
            val created = CombatWeaponOption(
                name = cleanSpellName,
                category = "魔法生成武器",
                usage = "1H",
                hitBase = hitScore,
                k = wK,
                crit = wC,
                db = magPwr,
                attackKind = "melee",
                range = 0,
                isMagical = true,
                isBladed = cleanSpellName != "オメガシューター",
                skillKey = hitSkill,
                reqStr = 1
            )
            caster.weaponOptions = caster.weaponOptions.filterNot { it.name == cleanSpellName } + created
            caster.selectedWeaponIndex = caster.weaponOptions.lastIndex
            log("  🗡 ${caster.name} は魔法武器〈$cleanSpellName〉(命中+$hitScore / 威力表k$wK@$wC / 追加D+$magPwr)を具現化して装備した！")
            consumeMainAction(caster)
            return "OK"
        }
        if (cleanSpellName == "アヴェンジャー") {
            // MA p.148: 術者自身に5点の確定ダメージ（拡大/数でも5点のまま）
            val cp = caster.primaryPart()
            cp.currentHp -= 5
            log("  🩸 【アヴェンジャー】代償：${caster.name} に確定ダメージ 5 点 (残HP ${cp.currentHp}/${cp.maxHp})")
        }

        resolveMagicEffectOnTargets(
            caster = caster,
            magic = magic,
            cleanSpellName = cleanSpellName,
            skKey = skKey,
            magPwr = magPwr,
            castVal = castVal,
            isSixZoro = isSixZoro,
            isAreaSpell = isAreaSpell,
            allTargets = allTargets,
            preferredPartIdx = targetPartIdx,
            effK = effK,
            effC = effC
        )

        caster.consumeOneShotMagicBoost()
        consumeMainAction(caster)
        return "OK"
    }

    /**
     * 魔法ごとの算出方式（①威力表 ②森羅2d三段階表 ③2d/1dダイス目合算 ④固定式）の判別ラベル
     */
    fun describeMagicFormulaBadge(magic: MasterMagic, caster: CombatUnit? = null): String {
        val clean = magic.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        getDruidTieredTable(clean)?.let { t ->
            return "[2d段階表(${t.low}/${t.mid}/${t.high})+魔力・物理]"
        }
        getFixedDamageOrHealSpec(clean)?.let { f ->
            return "[${f.badge}]"
        }
        parseModDiceMagicSpec(magic)?.let { d ->
            return "[ダイス目(${d.diceCount}d${if (d.flatBonus >= 0) "+${d.flatBonus}" else "${d.flatBonus}"}${if (d.addMagicPower) "+魔力" else ""})]"
        }
        if (magic.k != null || clean == "ゴッド・フィスト" || clean == "スリーショット・ライトニング") {
            val deityRank = deityRankTier(normalizeDeityName(caster?.faith.orEmpty()))
            val k = when (clean) {
                "ゴッド・フィスト" -> when (deityRank) { "古代神" -> 40; "小神" -> 20; else -> 30 }
                "スリーショット・ライトニング" -> 30
                else -> magic.k ?: 10
            }
            val c = when {
                clean == "ゴッド・フィスト" -> when (deityRank) { "古代神" -> 10; "小神" -> 12; else -> 11 }
                clean == "ジャイアントキック" || clean == "シュートアロー" -> 11
                clean == "アースハンマー" -> 12
                magic.c != null -> magic.c
                isNoCritRatingMagic(clean, magic) -> 13
                else -> 10
            }
            val cText = when {
                c < 0 -> "銃C$c"
                c >= 13 -> "Cなし"
                else -> "@$c"
            }
            val physTag = if (isPhysicalRatingMagic(clean, magic)) "・物理" else ""
            return "[威力表 k$k$cText$physTag]"
        }
        return ""
    }

    fun formatRatingSteps(
        res: com.example.sw25floating.calc.CalculationResult,
        k: Int,
        crit: Int,
        addBonus: Int,
        prefix: String = "威力表"
    ): String {
        val cStr = if (crit >= 13) "Cなし" else "@$crit"
        if (res.isFumble) return "${prefix}k$k($cStr)[(1,1)→1ゾロ自動失敗]"
        val rolls = res.steps.joinToString("+") { "(${it.die1},${it.die2})=${it.sum}→${it.damage}" }
        val bonusStr = if (addBonus != 0) "+魔力$addBonus" else ""
        return "${prefix}k$k($cStr)[$rolls]$bonusStr=${res.totalDamage}"
    }

    private data class DruidTierTable(val low: Int, val mid: Int, val high: Int)

    /**
     * 森羅魔法の2d三段階ダメージ表（メイガスアーツ p.180-192 完全準拠：2~6 / 7~9 / 10~12 の表参照＋魔力）
     */
    private fun getDruidTieredTable(cleanName: String): DruidTierTable? = when (cleanName) {
        "ウルフバイト" -> DruidTierTable(0, 3, 6)
        "ソーンバッシュ" -> DruidTierTable(4, 7, 13)
        "コングスマッシュ" -> DruidTierTable(12, 15, 18)
        "ボアラッシュ" -> DruidTierTable(13, 16, 19)
        "マルサーヴラプレス" -> DruidTierTable(18, 21, 24)
        "ルナアタック" -> DruidTierTable(18, 21, 36)
        "ダブルストンプ" -> DruidTierTable(24, 27, 30)
        else -> null
    }

    private data class FixedMagicFormulaSpec(
        val kind: String, // "heal_hp" | "phys_dmg" | "mag_dmg" | "instant_undead" | "discriminate"
        val flatAmount: Int,
        val powerMultiplier: Int, // 0, 1, or 5
        val drainHp: Boolean = false,
        val inflictsProne: Boolean = false,
        val badge: String
    )

    /**
     * ダイスも威力表も使わない固定式（固定値 / 魔力+N / 魔力×N）の魔法一覧
     */
    private fun getFixedDamageOrHealSpec(cleanName: String): FixedMagicFormulaSpec? = when (cleanName) {
        // 妖精魔法(光) ＆ 神聖魔法の固定式HP回復
        "ウィスパーヒール" -> FixedMagicFormulaSpec("heal_hp", 0, 1, badge = "固定式:魔力")
        "プライマリィヒーリング", "ヒールウォーター" -> FixedMagicFormulaSpec("heal_hp", 4, 1, badge = "固定式:魔力+4")
        "リッチヒール" -> FixedMagicFormulaSpec("heal_hp", 6, 1, badge = "固定式:魔力+6")
        "アドバンストヒーリング" -> FixedMagicFormulaSpec("heal_hp", 8, 1, badge = "固定式:魔力+8")
        "エクステンドヒーリング" -> FixedMagicFormulaSpec("heal_hp", 12, 1, badge = "固定式:魔力+12")
        "アルティメットヒーリング" -> FixedMagicFormulaSpec("heal_hp", 100, 0, badge = "固定式:100点")
        "シャッター・シンボル" -> FixedMagicFormulaSpec("heal_hp", 30, 0, badge = "固定式:30点")
        "レストレーション" -> FixedMagicFormulaSpec("heal_hp", 0, 5, badge = "固定式:魔力×5")
        // 森羅魔法の固定値＋魔力の物理ダメージ魔法（MA p.185, 190, 191）
        "クリムゾンファング" -> FixedMagicFormulaSpec("phys_dmg", 11, 1, drainHp = true, badge = "固定式:11+魔力・物理")
        "イグゾースティヴサック" -> FixedMagicFormulaSpec("phys_dmg", 18, 1, drainHp = true, badge = "固定式:18+魔力・物理")
        "バイオレントストーム" -> FixedMagicFormulaSpec("phys_dmg", 12, 1, inflictsProne = true, badge = "固定式:12+魔力・物理")
        // 固定値魔法ダメージ
        "アースクェイク" -> FixedMagicFormulaSpec("mag_dmg", 50, 0, inflictsProne = true, badge = "固定式:50点")
        "ブラッドブランデッド" -> FixedMagicFormulaSpec("mag_dmg", 2, 0, drainHp = true, badge = "固定式:2点吸収")
        "ディスクリミネイト" -> FixedMagicFormulaSpec("discriminate", 5, 0, badge = "固定式:5点")
        "イクソシズム", "ピュリファイ・ソウル" -> FixedMagicFormulaSpec("instant_undead", 0, 0, badge = "対アンデッド消滅")
        else -> null
    }

    private data class ModDiceMagicSpec(
        val diceCount: Int,
        val flatBonus: Int,
        val addMagicPower: Boolean,
        val isPhysical: Boolean
    )

    /**
     * MODパック追加魔法などで「2d+6点の魔法ダメージ」「2d+魔力点の物理ダメージ」のようにダイス目合算が指定された場合のパーサ
     */
    private fun parseModDiceMagicSpec(magic: MasterMagic): ModDiceMagicSpec? {
        if (magic.k != null) return null
        val clean = magic.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        if (getDruidTieredTable(clean) != null || getFixedDamageOrHealSpec(clean) != null) return null
        val rx = Regex("「?([123])d([+-]\\d+)?(\\+魔力)?」?点の(魔法|物理)ダメージ", RegexOption.IGNORE_CASE)
        val m = rx.find(magic.description) ?: rx.find(magic.summary) ?: return null
        val cnt = m.groupValues[1].toIntOrNull() ?: return null
        val flat = m.groupValues[2].toIntOrNull() ?: 0
        val addPwr = m.groupValues[3].isNotEmpty()
        val isPhys = m.groupValues[4] == "物理"
        return ModDiceMagicSpec(cnt, flat, addPwr, isPhys)
    }

    private fun isNoCritRatingMagic(cleanName: String, magic: MasterMagic): Boolean {
        if (isPureHealingMagic(magic)) return true
        if (cleanName in setOf(
                "ナチュラルパワー", "ナチュラルパワーII", "ナチュラルパワーⅡ",
                "ヒーリング・バレット", "メディカルキット", "トリート・バレット", "ヒーリングシャワー・バレット",
                "リーサルディメンジョン", "フレイムガイザー", "サモン・インセクト", "ブレード・ネット", "ライトニング・バインド"
            )
        ) return true
        return magic.description.contains("クリティカルしません") || magic.description.contains("クリティカルは起こりません")
    }

    private fun isPhysicalRatingMagic(cleanName: String, magic: MasterMagic): Boolean {
        return cleanName in setOf("ショック", "アースハンマー", "シュートアロー", "ジャイアントキック") ||
            magic.summary.contains("物理ダメージ")
    }

    /**
     * PC・魔物双方から共通利用する4方式完全対応の魔法効果適用エンジン
     */
    fun resolveMagicEffectOnTargets(
        caster: CombatUnit,
        magic: MasterMagic,
        cleanSpellName: String,
        skKey: String,
        magPwr: Int,
        castVal: Int,
        isSixZoro: Boolean,
        isAreaSpell: Boolean,
        allTargets: List<CombatUnit>,
        preferredPartIdx: Int,
        effK: Int?,
        effC: Int?
    ) {
        val elem = parseFirstAttribute(magic.attributesJson)
        val magicDmgBonus = caster.totalMagicDmgMod()
        val healExtra = caster.effects.filter { it.oneShotMagicBoost }.sumOf { it.healBonus }
        val druidTable = getDruidTieredTable(cleanSpellName)
        val fixedSpec = getFixedDamageOrHealSpec(cleanSpellName)
        val modDiceSpec = parseModDiceMagicSpec(magic)

        var totalHealedByCast = 0
        for (rawT in allTargets) {
            val vanishEf = rawT.effects.firstOrNull { it.sourceKey == "geo:存在の消失" }
            if (vanishEf != null && vanishEf.barrierHp > 0 && ((isAreaSpell && !magic.target.contains("すべて") && !magic.target.contains("空間")) || magic.rangeShape.contains("貫通") || magic.rangeShape.contains("突破"))) {
                vanishEf.barrierHp -= 1
                if (vanishEf.barrierHp <= 0) rawT.effects.remove(vanishEf)
                log("  ☯🌫 【人相:存在の消失】により ${rawT.name} は範囲/貫通効果の対象から自動除外された！")
                continue
            }
            var actualTarget = rawT
            if (!isAreaSpell && magic.rangeShape.contains("射撃")) {
                if (isExpertCombatMode) {
                    val (picked, strayed) = ExpertCombatRules.resolveStrayShotTargetIfApplicable(caster, rawT, units, random)
                    if (strayed) {
                        actualTarget = picked
                        log("  ⚠ 射撃魔法が乱戦エリアへ誤射！（《ターゲッティング》なし：ET p.73）→ ${actualTarget.name} へ！")
                    }
                } else if (caster.area != rawT.area && isMeleeArea(rawT.area) && !caster.hasTargeting) {
                    val pool = units.filter { it.isActiveOnField() && it.companionType != "fellow" && it.area == rawT.area }
                    if (pool.isNotEmpty()) {
                        actualTarget = pool[random.nextInt(pool.size)]
                        log("  ⚠ 射撃魔法が誤射！ → ${actualTarget.name} へ！")
                    }
                }
            }
            val tPart = actualTarget.parts.getOrNull(if (allTargets.size == 1) preferredPartIdx else 0)?.takeIf { !it.isDefeated }
                ?: actualTarget.primaryPart()

            // 分類限定チェック（ホーリー・ライト / ホーリー・ライトⅡ / デーモン・バスター）
            if (cleanSpellName in setOf("ホーリー・ライト", "ホーリー・ライトⅡ", "ホーリー・ライトII") && !actualTarget.category.contains("アンデッド")) {
                log("  → ${actualTarget.name}: [分類:${actualTarget.category}]のため【$cleanSpellName】効果なし（アンデッド専用）")
                continue
            }
            if (cleanSpellName == "デーモン・バスター" && !actualTarget.category.contains("魔神")) {
                log("  → ${actualTarget.name}: [分類:${actualTarget.category}]のため【デーモン・バスター】効果なし（魔神専用）")
                continue
            }
            val targetFlying = (actualTarget.flightBonus > 0 && actualTarget.parts.none { it.isDefeated && (it.basePartName.contains("翼") || it.basePartName.contains("羽")) }) || actualTarget.effects.any { it.sourceKey == "art:ワイドウィング" || it.sourceKey == "mag:ウイングフライヤー" }
            if (cleanSpellName in setOf("クラック", "アースクェイク") && targetFlying) {
                log("  → ${actualTarget.name}: 飛行中のため【$cleanSpellName】無効")
                continue
            }

            val isUndeadReverse = actualTarget.category.contains("アンデッド") &&
                cleanSpellName in setOf("キュア・ウーンズ", "キュア・ハート", "キュア・インジャリー", "キュア・モータリー")
            val isHeal = !isUndeadReverse && isPureHealingMagic(magic)

            // -----------------------------------------------------------------
            // 分岐A: HP回復魔法（固定式 vs 威力表［クリティカルなし］を厳密分岐！）
            // -----------------------------------------------------------------
            if (isHeal) {
                if (actualTarget.category in setOf("魔法生物", "魔動機", "アンデッド", "ゴーレム") && skKey in setOf("lvPri", "lvFai", "lvDru")) {
                    log("  → ${actualTarget.name}: [${actualTarget.category}]には通常の回復魔法は無効（操霊魔法【アース・ヒール】や【メディカルキット】が必要）")
                    continue
                }
                if (cleanSpellName == "レストレーション") {
                    actualTarget.effects.removeAll { it.isHarmful }
                }
                val (baseHeal, calcDesc) = if (fixedSpec != null && fixedSpec.kind == "heal_hp") {
                    val v = fixedSpec.flatAmount + magPwr * fixedSpec.powerMultiplier
                    val expr = when {
                        fixedSpec.powerMultiplier > 1 -> "固定式(魔力$magPwr×${fixedSpec.powerMultiplier})=$v"
                        fixedSpec.powerMultiplier == 1 && fixedSpec.flatAmount > 0 -> "固定式(魔力$magPwr+${fixedSpec.flatAmount})=$v"
                        fixedSpec.powerMultiplier == 1 -> "固定式(魔力$magPwr)=$v"
                        else -> "固定式(${fixedSpec.flatAmount})=$v"
                    }
                    v to expr
                } else {
                    // キュア・ウーンズ/ハート/インジャリー/モータリー、アース・ヒール/II、メディカルキットは威力表(Cなし)を使用！
                    val k = effK ?: 10
                    val runeBonus = if (cleanSpellName == "メディカルキット" && actualTarget.category.contains("魔動機")) 5 else 0
                    val res = calculator.calculate(k, 13, magPwr + runeBonus, random)
                    if (res.isFumble && caster.isAlly) awardPcFumbleExp(caster, "回復魔法威力(${magic.name})")
                    val v = if (res.isFumble) 0 else res.totalDamage
                    v to formatRatingSteps(res, k, 13, magPwr + runeBonus, "威力表")
                }
                var healAmt = (baseHeal + healExtra + actualTarget.effects.sumOf { it.healBonus }).coerceAtLeast(0)
                if (actualTarget.effects.any { it.sourceKey == "mag:ハーベスト" }) healAmt *= 2
                val before = tPart.currentHp
                tPart.currentHp = (tPart.currentHp + healAmt).coerceAtMost(tPart.maxHp)
                val actualHealed = (tPart.currentHp - before).coerceAtLeast(0)
                totalHealedByCast += actualHealed
                log("  → ${actualTarget.name}(${tPart.name}): [$calcDesc] → HP回復 +$healAmt ($before→${tPart.currentHp}/${tPart.maxHp})")
                continue
            }

            // -----------------------------------------------------------------
            // 分岐B: 森羅魔法の「2d三段階ダメージ表（2~6 / 7~9 / 10~12）＋魔力」（物理D）
            // -----------------------------------------------------------------
            if (druidTable != null) {
                if (magic.resistance.contains("消滅")) {
                    val useVit = magic.resistance.contains("生命")
                    val resVal = resolveResistance(actualTarget, isMind = !useVit)
                    if (!isSixZoro && resVal >= castVal) {
                        log("  → ${actualTarget.name}: 抵抗成功($resVal ≥ $castVal) → 消滅（ダメージ0）")
                        continue
                    }
                }
                val (r1, r2) = roll2d6()
                val rSum = r1 + r2
                val (tierLabel, tableBase) = when {
                    rSum <= 6 -> "2~6欄" to druidTable.low
                    rSum <= 9 -> "7~9欄" to druidTable.mid
                    else -> "10~12欄" to druidTable.high
                }
                var combined = tableBase + magPwr + caster.totalPhysDmgMod()
                if (!actualTarget.isAlly && actualTarget.weaknessRevealed) {
                    combined += calcWeaknessBonus(actualTarget.weaknessText, isMagic = false, elem = elem, doubled = actualTarget.weaknessDoubled)
                }
                combined = applyMonsterElementalModifiers(actualTarget, combined, elem, isMagic = false)
                val defTot = tPart.defPoint + actualTarget.totalDefMod()
                val physRed = actualTarget.effects.sumOf { it.physReduce }
                val applied = absorbWithBarrier(actualTarget, (combined - defTot - physRed).coerceAtLeast(0))
                tPart.currentHp -= applied
                log("  → ${actualTarget.name}(${tPart.name}): [森羅2d表($r1,$r2)=$rSum→$tierLabel:$tableBase + 魔力$magPwr = 合算$combined] - 防護$defTot = 物理D【$applied 点】(残HP ${tPart.currentHp}/${tPart.maxHp})")
                handlePostDamage(actualTarget, tPart, caster)
                continue
            }

            // -----------------------------------------------------------------
            // 分岐C: 固定式ダメージ／特殊審判魔法（クリムゾンファング・アースクェイク等）
            // -----------------------------------------------------------------
            if (fixedSpec != null && fixedSpec.kind != "heal_hp") {
                if (fixedSpec.kind == "discriminate" && actualTarget.isAlly == caster.isAlly) {
                    tPart.maxHp += 5
                    tPart.currentHp = (tPart.currentHp + 5).coerceAtMost(tPart.maxHp)
                    log("  → ${actualTarget.name}: 【ディスクリミネイト(味方)】最大HP+5 ＆ HP+5回復 (${tPart.currentHp}/${tPart.maxHp})")
                    continue
                }
                if (fixedSpec.kind == "instant_undead") {
                    if (!actualTarget.category.contains("アンデッド") || (cleanSpellName == "イクソシズム" && actualTarget.level > 8)) {
                        log("  → ${actualTarget.name}: 【$cleanSpellName】対象外")
                        continue
                    }
                    val resVal = resolveResistance(actualTarget, isMind = true)
                    if (!isSixZoro && resVal >= castVal) {
                        log("  → ${actualTarget.name}: 抵抗成功($resVal ≥ $castVal) → 消滅")
                    } else {
                        actualTarget.parts.forEach { it.currentHp = 0; it.currentMp = 0 }
                        log("  → ${actualTarget.name}: 抵抗失敗($resVal) → 【$cleanSpellName】によりアンデッド浄化消滅！")
                        handlePostDamage(actualTarget, tPart, caster)
                    }
                    continue
                }

                val useVit = magic.resistance.contains("生命")
                val resVal = resolveResistance(actualTarget, isMind = !useVit)
                val resisted = when {
                    magic.resistance.contains("必中") || magic.resistance == "なし" -> false
                    else -> !isSixZoro && (resVal >= castVal)
                }
                if (resisted && magic.resistance.contains("消滅")) {
                    log("  → ${actualTarget.name}: 抵抗成功($resVal ≥ $castVal) → 消滅（ダメージ0）")
                    continue
                }

                val isPhys = fixedSpec.kind == "phys_dmg"
                var raw = fixedSpec.flatAmount + magPwr * fixedSpec.powerMultiplier
                if (resisted && magic.resistance.contains("半減")) raw = ceil(raw / 2.0).toInt()
                raw += if (isPhys) caster.totalPhysDmgMod() else magicDmgBonus
                if (!actualTarget.isAlly && actualTarget.weaknessRevealed) {
                    raw += calcWeaknessBonus(actualTarget.weaknessText, isMagic = !isPhys, elem = elem, doubled = actualTarget.weaknessDoubled)
                }
                raw = applyMonsterElementalModifiers(actualTarget, raw, elem, isMagic = !isPhys)
                val mitigation = if (isPhys) (tPart.defPoint + actualTarget.totalDefMod() + actualTarget.effects.sumOf { it.physReduce })
                else (actualTarget.effects.sumOf { it.magicReduce } + (if (elem.isNotEmpty()) actualTarget.effects.sumOf { it.elementReduce[elem] ?: 0 } else 0))
                val finalDmg = absorbWithBarrier(actualTarget, (raw - mitigation).coerceAtLeast(0))
                tPart.currentHp -= finalDmg
                if (fixedSpec.drainHp && finalDmg > 0 && !(isPhys && actualTarget.immunePoisonDisease)) {
                    val cp = caster.primaryPart()
                    cp.currentHp = (cp.currentHp + finalDmg).coerceAtMost(cp.maxHp)
                }
                if (!resisted && fixedSpec.inflictsProne && actualTarget.parts.size <= 1) {
                    actualTarget.isProne = true
                }
                val exprDesc = if (fixedSpec.powerMultiplier > 0) "固定式(${fixedSpec.flatAmount}+魔力$magPwr)" else "固定式(${fixedSpec.flatAmount})"
                log("  → ${actualTarget.name}(${tPart.name}): [$exprDesc] ${if (isPhys) "- 防護$mitigation = 物理" else "→ 魔法"}D【$finalDmg 点】(残HP ${tPart.currentHp}/${tPart.maxHp})")
                handlePostDamage(actualTarget, tPart, caster)
                continue
            }

            // -----------------------------------------------------------------
            // 分岐D: ダイス目合算（2d / 1d + 固定値 [+ 魔力]）を採用するカスタム/特殊魔法
            // -----------------------------------------------------------------
            if (modDiceSpec != null) {
                val useVit = magic.resistance.contains("生命")
                val resVal = resolveResistance(actualTarget, isMind = !useVit)
                val resisted = when {
                    magic.resistance.contains("必中") || magic.resistance == "なし" -> false
                    else -> !isSixZoro && (resVal >= castVal)
                }
                if (resisted && magic.resistance.contains("消滅")) {
                    log("  → ${actualTarget.name}: 抵抗成功($resVal ≥ $castVal) → 消滅（ダメージ0）")
                    continue
                }
                val rolls = (1..modDiceSpec.diceCount).map { roll1d6() }
                val diceSum = rolls.sum()
                val baseAdd = modDiceSpec.flatBonus + (if (modDiceSpec.addMagicPower) magPwr else 0)
                var raw = diceSum + baseAdd
                if (resisted && magic.resistance.contains("半減")) raw = ceil(raw / 2.0).toInt()
                val isPhys = modDiceSpec.isPhysical
                raw += if (isPhys) caster.totalPhysDmgMod() else magicDmgBonus
                if (!actualTarget.isAlly && actualTarget.weaknessRevealed) {
                    raw += calcWeaknessBonus(actualTarget.weaknessText, isMagic = !isPhys, elem = elem, doubled = actualTarget.weaknessDoubled)
                }
                raw = applyMonsterElementalModifiers(actualTarget, raw, elem, isMagic = !isPhys)
                val mitigation = if (isPhys) (tPart.defPoint + actualTarget.totalDefMod() + actualTarget.effects.sumOf { it.physReduce })
                else actualTarget.effects.sumOf { it.magicReduce }
                val finalDmg = absorbWithBarrier(actualTarget, (raw - mitigation).coerceAtLeast(0))
                tPart.currentHp -= finalDmg
                log("  → ${actualTarget.name}(${tPart.name}): [ダイス目(${rolls.joinToString(",")})=$diceSum+$baseAdd] → ${if (isPhys) "物理" else "魔法"}D【$finalDmg 点】(残HP ${tPart.currentHp}/${tPart.maxHp})")
                handlePostDamage(actualTarget, tPart, caster)
                continue
            }

            // -----------------------------------------------------------------
            // 分岐E: 威力表（k[威力]@C値 + 魔力）を用いる攻撃・MP奪取・物理威力魔法
            // -----------------------------------------------------------------
            if ((effK != null && magic.target != "任意の地点") || isUndeadReverse) {
                val useK = effK ?: 10
                val useVitRes = magic.resistance.contains("生命")
                val resVal = resolveResistance(actualTarget, isMind = !useVitRes)
                val resisted = when {
                    magic.resistance.contains("必中") || magic.resistance == "なし" -> false
                    magic.resistance.contains("任意") -> actualTarget.isAlly != caster.isAlly
                    else -> !isSixZoro && (resVal >= castVal) // メイガスアーツ p.62: 同値は抵抗側有利！
                }

                if (resisted && magic.resistance.contains("消滅") && !isUndeadReverse) {
                    log("  → ${actualTarget.name}: 抵抗成功($resVal ≥ $castVal) → 消滅（ダメージ0）")
                    continue
                }

                // メイガスアーツ p.63: 「抵抗:半減」で抵抗成功時はクリティカル発生なし！
                val isNoCrit = isUndeadReverse || isNoCritRatingMagic(cleanSpellName, magic)
                val critBase = if (isNoCrit) 13 else ((effC ?: 10) + (if (caster.hasFeat("クリティカルキャスト")) -1 else 0)).coerceAtLeast(8)
                val crit = if (resisted) 13 else critBase
                val dmgRes = calculator.calculate(useK, crit, magPwr, random)
                if (dmgRes.isFumble) {
                    if (caster.isAlly) awardPcFumbleExp(caster, "魔法威力(${magic.name})")
                    log("  → ${actualTarget.name}: [威力表k$useK (1,1)→1ゾロ] ダメージ0（経験点+50）")
                    continue
                }

                val rollInfo = formatRatingSteps(dmgRes, useK, crit, magPwr, "威力表")
                val rawCalc = dmgRes.totalDamage
                val isHalfApplied = resisted && (magic.resistance.contains("半減") || isUndeadReverse)
                var afterHalf = if (isHalfApplied) ceil(rawCalc / 2.0).toInt() else rawCalc
                val halfNote = if (isHalfApplied) "→半減$afterHalf" else ""

                // MP専用ダメージ魔法（スティール・マインド / マナ・シンク）
                if (cleanSpellName in setOf("スティール・マインド", "マナ・シンク")) {
                    val mpDmg = afterHalf.coerceAtLeast(0)
                    val beforeMp = tPart.currentMp
                    tPart.currentMp = (tPart.currentMp - mpDmg).coerceAtLeast(0)
                    val actualLost = beforeMp - tPart.currentMp
                    if (cleanSpellName == "スティール・マインド" && actualLost > 0) {
                        val cap = ceil(tPart.maxMp / 10.0).toInt().coerceAtLeast(1)
                        val gain = minOf(actualLost, cap)
                        val cp = caster.primaryPart()
                        cp.currentMp = (cp.currentMp + gain).coerceAtMost(cp.maxMp)
                        log("  → ${actualTarget.name}(${tPart.name}): [$rollInfo$halfNote] → MPダメージ【$mpDmg 点】(残MP ${tPart.currentMp}) / ${caster.name} MP+$gain")
                    } else {
                        log("  → ${actualTarget.name}(${tPart.name}): [$rollInfo$halfNote] → MPダメージ【$mpDmg 点】(残MP ${tPart.currentMp})")
                    }
                    continue
                }

                val isPhysRating = isPhysicalRatingMagic(cleanSpellName, magic)
                afterHalf += if (isPhysRating) caster.totalPhysDmgMod() else magicDmgBonus
                if (actualTarget.category.contains("アンデッド") && cleanSpellName == "レイ") afterHalf += 3
                if (actualTarget.category in setOf("アンデッド", "魔法生物", "魔動機") && cleanSpellName == "クリメイション") afterHalf += 5
                if (cleanSpellName == "ミルストーム" && actualTarget.parts.size > 1) afterHalf += (actualTarget.parts.size - 1) * 2
                if (!actualTarget.isAlly && actualTarget.weaknessRevealed) {
                    afterHalf += calcWeaknessBonus(actualTarget.weaknessText, isMagic = !isPhysRating, elem = elem, doubled = actualTarget.weaknessDoubled)
                }
                afterHalf = applyMonsterElementalModifiers(actualTarget, afterHalf, elem, isMagic = !isPhysRating)

                val defSub = if (isPhysRating) (tPart.defPoint + actualTarget.totalDefMod()) else 0
                val flatRed = if (isPhysRating) actualTarget.effects.sumOf { it.physReduce }
                else (actualTarget.effects.sumOf { it.magicReduce } + (if (elem.isNotEmpty()) actualTarget.effects.sumOf { it.elementReduce[elem] ?: 0 } else 0))
                val finalDmg = absorbWithBarrier(actualTarget, (afterHalf - defSub - flatRed).coerceAtLeast(0))

                if (cleanSpellName in setOf("ショック", "ドロー・アウト", "ソウルドレイン")) {
                    tPart.currentMp = (tPart.currentMp - finalDmg).coerceAtLeast(0)
                }
                tPart.currentHp -= finalDmg

                if (cleanSpellName in setOf("ドレイン・タッチ", "ドロー・アウト", "ライフ・デリバー") && finalDmg > 0) {
                    val recipient = if (cleanSpellName == "ライフ・デリバー") {
                        activeAllies().minByOrNull { it.primaryPart().currentHp.toDouble() / it.primaryPart().maxHp.coerceAtLeast(1) }
                            ?: caster
                    } else caster
                    val rPart = recipient.primaryPart()
                    val healGain = (finalDmg + recipient.effects.sumOf { it.healBonus }).coerceAtLeast(0)
                    val beforeHp = rPart.currentHp
                    rPart.currentHp = (rPart.currentHp + healGain).coerceAtMost(rPart.maxHp)
                    totalHealedByCast += (rPart.currentHp - beforeHp).coerceAtLeast(0)
                    if (cleanSpellName == "ライフ・デリバー") {
                        log("    💚 【ライフ・デリバー】奪ったHPを ${recipient.name} に分け与えた！（+$healGain → ${rPart.currentHp}/${rPart.maxHp}）")
                    }
                    if (cleanSpellName == "ドロー・アウト") {
                        val mpCap = ceil(tPart.maxMp / 10.0).toInt().coerceAtLeast(1)
                        rPart.currentMp = (rPart.currentMp + minOf(finalDmg, mpCap)).coerceAtMost(rPart.maxMp)
                    }
                }
                if (cleanSpellName == "ソウルドレイン" && !resisted) {
                    val cPart = caster.primaryPart()
                    cPart.currentHp = (cPart.currentHp + 10).coerceAtMost(cPart.maxHp)
                    cPart.currentMp = (cPart.currentMp + 10).coerceAtMost(cPart.maxMp)
                }
                if (!resisted && !actualTarget.isDefeated()) {
                    if (cleanSpellName in setOf("クラック", "ウィンドストーム", "トルネード", "マキーナー・ハンマー", "ファントム・フラッド") && actualTarget.parts.size <= 1) {
                        actualTarget.isProne = true
                    } else if (cleanSpellName == "ジャイアントキック" && actualTarget.parts.size <= 1 && roll1d6() <= 3) {
                        actualTarget.isProne = true
                    }
                    if (cleanSpellName in setOf("ホーリー・ライトⅡ", "ホーリー・ライトII")) {
                        actualTarget.upsertEffect(TimedEffect("mag:ホーリーライト2", "精神抵抗-2", caster.id, 18, isMagic = true, isHarmful = true, mndResMod = -2))
                    } else if (cleanSpellName == "チリングブレス") {
                        actualTarget.upsertEffect(TimedEffect("mag:チリング", "凍え(命回-2)", caster.id, 1, isMagic = true, isHarmful = true, hitMod = -2, evaMod = -2))
                    } else if (cleanSpellName == "コールドレイン") {
                        actualTarget.upsertEffect(TimedEffect("mag:コールドレイン", "回避-1", caster.id, 1, isMagic = true, isHarmful = true, evaMod = -1))
                    } else if (cleanSpellName == "フリーズ") {
                        actualTarget.upsertEffect(TimedEffect("mag:フリーズ", "全判定-4", caster.id, 1, isMagic = true, isHarmful = true, hitMod = -4, evaMod = -4, magicCastMod = -4))
                    } else if (cleanSpellName == "デーモン・バスター") {
                        actualTarget.upsertEffect(TimedEffect("mag:デーモンバスター", "与D-5", caster.id, 1, isMagic = true, isHarmful = true, physDmgMod = -5, magicDmgMod = -5))
                    }
                }

                val resTag = when {
                    magic.resistance.contains("必中") || magic.resistance == "なし" -> "必中"
                    resisted -> "抵抗半減($resVal)"
                    else -> "抵抗失敗($resVal)"
                }
                val defNote = if (isPhysRating) " - 防護$defSub" else ""
                val kindLabel = if (isPhysRating) "物理D" else "魔法D"
                if (cleanSpellName == "オーバーブロウ" && !resisted && actualTarget.isActiveOnField()) {
                    onUnitForcedMoved(actualTarget, "オーバーブロウ吹き飛ばし")
                }
                log("  → ${actualTarget.name}(${tPart.name}): $resTag [$rollInfo$halfNote]$defNote → $kindLabel【$finalDmg 点】(残HP ${tPart.currentHp}/${tPart.maxHp})")
                handlePostDamage(actualTarget, tPart, caster, appliedDamage = finalDmg)
            } else {
                applySupportOrDebuffMagic(caster, magic, actualTarget, castVal, isSixZoro)
            }
        }
        // メイガスアーツ p.29【陣率：堅固なる布陣】（軍師が味方のHPを合計30点以上回復したとき陣気+1・回数制限対象外）
        if (totalHealedByCast >= 30 && caster.isAlly && caster.skillLv("lvWar") >= 5 &&
            caster.hasWarleaderEmblem && caster.learnedWarleaderArts.any { it.name.contains("堅固なる布陣") }
        ) {
            caster.jinki += 1
            log("  🚩 ${caster.name} の【陣率:堅固なる布陣】発動！（味方HP合計${totalHealedByCast}点回復 ≥ 30 → 陣気+1 / 現在:${caster.jinki}）")
        }
    }

    private fun applyAuxiliaryOrBuffMagic(
        caster: CombatUnit,
        magic: MasterMagic,
        targets: List<CombatUnit>,
        effK: Int?,
        effC: Int?
    ) {
        val clean = magic.name.removePrefix("△").trim()
        // 弾丸装填系魔動機術（メイガスアーツ p.117-126）
        if (magic.target.contains("弾丸")) {
            val bullet = when {
                clean.contains("クリティカル・バレット") -> LoadedBullet(clean, 20, critDelta = -1)
                clean.contains("レーザー・バレット") -> LoadedBullet(clean, 30, critDelta = -1, element = "純エネルギー")
                clean.contains("ヒーリングシャワー") -> LoadedBullet(clean, 30, isHeal = true, isArea = true)
                clean.contains("ヒーリング・バレット") -> LoadedBullet(clean, 10, isHeal = true)
                clean.contains("トリート・バレット") -> LoadedBullet(clean, 30, isHeal = true)
                clean.contains("バースト・ショット") -> LoadedBullet(clean, 30, hitBonus = 2)
                clean.contains("エフェクト・バレット") -> LoadedBullet(clean, 20, element = "炎")
                clean.contains("ティアガス") -> LoadedBullet(clean, 0, extraDebuff = "ティアガス")
                clean.contains("スタン・バレット") -> LoadedBullet(clean, 10, extraDebuff = "スタン")
                clean.contains("キャノン・バレット") -> LoadedBullet(clean, 40, isArea = true)
                clean.contains("ジェノサイド・バレット") -> LoadedBullet(clean, 70, isArea = true)
                else -> LoadedBullet(clean, effK ?: 20)
            }
            caster.loadedBullet = bullet
            log("  🔫 ${caster.name} の〈ガン〉に【$clean】(威力表k${bullet.k})を装填！")
            return
        }

        for (t in targets) {
            when {
                clean == "ターゲットサイト" -> t.upsertEffect(TimedEffect("mag:ターゲットサイト", "ターゲットサイト(命+1)", caster.id, 1, isMagic = true, hitMod = 1))
                clean == "オートガード" -> t.upsertEffect(TimedEffect("mag:オートガード", "オートガード(回+1/防+1)", caster.id, 1, isMagic = true, evaMod = 1, defMod = 1))
                clean == "オートガードⅡ" -> t.upsertEffect(TimedEffect("mag:オートガード", "オートガードⅡ(回+1/防+2)", caster.id, 1, isMagic = true, evaMod = 1, defMod = 2))
                clean == "ブリンク" -> t.upsertEffect(TimedEffect("mag:ブリンク", "ブリンク(1回自動回避)", caster.id, 18, isMagic = true, blinkActive = true))
                clean == "ロックオン" -> caster.upsertEffect(TimedEffect("mag:ロックオン", "ロックオン(誤射なし)", caster.id, 18, isMagic = true, hitMod = 1))
                clean == "マナ・コンバージェンス" -> t.upsertEffect(TimedEffect("mag:マナコンバージェンス", "魔力+1", caster.id, 1, isMagic = true, magicPowerMod = 1, magicCastMod = 1))
                clean == "ヒート・ウェポン" -> t.upsertEffect(TimedEffect("mag:ヒートウェポン", "ヒート・ウェポン(炎物理D+2)", caster.id, 18, isMagic = true, physDmgMod = 2, weaponMagical = true, weaponElement = "炎"))
                clean == "エフェクトウェポン" -> t.upsertEffect(TimedEffect("mag:エフェクトウェポン", "エフェクトウェポン(属性物理D+1)", caster.id, 18, isMagic = true, physDmgMod = 1, weaponMagical = true, weaponElement = "炎"))
                clean == "ペネトレイト" -> t.upsertEffect(TimedEffect("prep_lore:ペネトレイト", "ペネトレイト(魔物知識+2)", caster.id, 1, isMagic = true, hitMod = 2))
                clean == "シャープアイ/タイガー" -> t.upsertEffect(TimedEffect("prep_init:シャープアイ", "シャープアイ(先制+2)", caster.id, 1, isMagic = true, hitMod = 2))
                clean == "シャープアイ/ジャイアントイーグル" -> t.upsertEffect(TimedEffect("prep_init:シャープアイ", "シャープアイ(先制+4)", caster.id, 1, isMagic = true, hitMod = 4))
                clean == "ウイングフライヤー" -> t.upsertEffect(TimedEffect("mag:ウイングフライヤー", "飛行(近接命回+1)", caster.id, 1, isMagic = true, hitMod = 1, evaMod = 1))
                clean == "ウイングフライヤーII" -> t.upsertEffect(TimedEffect("mag:ウイングフライヤー", "高飛行(近接命回+2)", caster.id, 1, isMagic = true, hitMod = 2, evaMod = 2))
                clean == "シャープアタッカー" -> t.upsertEffect(TimedEffect("mag:シャープアタッカー", "牽制付与(命+1)", caster.id, 1, isMagic = true, hitMod = 1))
                clean.startsWith("ビッグディフェンダー") -> {
                    t.symbolicLoreAppliedGroups.add("ビッグディフェンダー")
                    t.upsertEffect(TimedEffect("mag:ビッグディフェンダー", "${clean}(回避+2/防護+3)", caster.id, 18, isMagic = true, evaMod = 2, defMod = 3))
                }
                clean.startsWith("マルチプルアクター") -> {
                    t.symbolicLoreAppliedGroups.add("マルチプルアクター")
                    t.upsertEffect(TimedEffect("mag:マルチプルアクター", "${clean}(命中+2/物理D+2)", caster.id, 18, isMagic = true, hitMod = 2, physDmgMod = 2))
                }
                clean.startsWith("ギフテッドプラント") -> {
                    t.symbolicLoreAppliedGroups.add("ギフテッドプラント")
                    t.upsertEffect(TimedEffect("mag:ギフテッドプラント", "${clean}(生命・精神抵抗+2/再生3)", caster.id, 18, isMagic = true, vitResMod = 2, mndResMod = 2, regenHp = 3))
                }
                clean.contains("イビルコントラクト") -> {
                    caster.demonEvilContract = true
                    caster.demonReturnPenalty = (caster.demonReturnPenalty - 1).coerceAtLeast(-8)
                    log("  😈 【イビルコントラクト】召喚魔神の近接・遠隔達成値+2＆物理D+2！（送還判定累積 ${caster.demonReturnPenalty}）")
                }
                clean.contains("デモンズポテンシャル") -> {
                    caster.demonPotentialMod = maxOf(caster.demonPotentialMod, if (clean.contains("Ⅱ") || clean.contains("II")) 2 else 1)
                    caster.demonReturnPenalty = (caster.demonReturnPenalty - 1).coerceAtLeast(-8)
                    log("  😈 【${clean}】召喚魔神の達成値+${caster.demonPotentialMod}！（送還判定累積 ${caster.demonReturnPenalty}）")
                }
                clean.contains("マイティデーモン") -> {
                    caster.demonMighty = true
                    caster.demonReturnPenalty = (caster.demonReturnPenalty - 2).coerceAtLeast(-8)
                    log("  😈 【マイティデーモン】召喚魔神の物理・魔法ダメージ+3！（送還判定累積 ${caster.demonReturnPenalty}）")
                }
                clean.contains("リコマンド") -> {
                    caster.demonRecommandReady = true
                    caster.demonReturnPenalty = (caster.demonReturnPenalty - 1).coerceAtLeast(-8)
                    log("  😈 【リコマンド】次の魔神行動表1d6を1回振り直し可能！（送還判定累積 ${caster.demonReturnPenalty}）")
                }
                clean.contains("ブランチ") -> {
                    caster.demonBranchReady = true
                    caster.demonReturnPenalty = (caster.demonReturnPenalty - 2).coerceAtLeast(-8)
                    log("  😈 【ブランチ】次の魔神行動表で2回行動可能！（送還判定累積 ${caster.demonReturnPenalty}）")
                }
                clean == "フォトニックバリア" -> t.upsertEffect(TimedEffect("mag:フォトニックバリア", "光障壁(50点)", caster.id, 18, isMagic = true, barrierHp = 50))
                clean == "ハーベスト・フィールド" -> t.upsertEffect(TimedEffect("mag:ハーベスト", "回復量2倍", caster.id, 1, isMagic = true))
                clean == "ウォークライ" -> if (t.category == "蛮族") t.upsertEffect(TimedEffect("mag:ウォークライ", "ウォークライ(D+2)", caster.id, 1, isMagic = true, physDmgMod = 2))
                clean == "バーサーク" -> t.upsertEffect(TimedEffect("mag:バーサーク", "バーサーク(命抵+3/D+6/回-3)", caster.id, 18, isMagic = true, hitMod = 3, physDmgMod = 6, evaMod = -3, vitResMod = 3, mndResMod = 3))
                clean == "ハイパー・アクセラレーション" -> t.upsertEffect(TimedEffect("mag:ハイパー", "器用敏捷+12(命回+2)", caster.id, 1, isMagic = true, hitMod = 2, evaMod = 2))
                else -> t.upsertEffect(TimedEffect("mag:$clean", clean, caster.id, 1, isMagic = true))
            }
        }
    }

    private fun applySupportOrDebuffMagic(
        caster: CombatUnit,
        magic: MasterMagic,
        target: CombatUnit,
        castVal: Int,
        isSixZoro: Boolean
    ) {
        val clean = magic.name.removeSuffix("†").removeSuffix("‡").trim()
        val isHostile = target.isAlly != caster.isAlly
        if (isHostile && magic.resistance in setOf("消滅", "短縮")) {
            val isMindWeak = magic.attributesJson.contains("精神効果(弱)") || magic.attributesJson.contains("精神効果（弱）")
            val isMind = magic.attributesJson.contains("精神効果")
            if ((isMind && target.immuneMindEffect) || (isMindWeak && target.immuneMindWeakOnly)) {
                log("  → ${target.name}: 精神効果無効！")
                return
            }
            val resVal = resolveResistance(target, isMind = !magic.resistance.contains("生命"))
            if (!isSixZoro && resVal >= castVal) {
                if (magic.resistance == "消滅") {
                    log("  → ${target.name}: 抵抗成功($resVal ≥ $castVal) → 効果消滅")
                    return
                }
            }
        }

        when (clean) {
            "インテンス・コントロール" -> {
                if (target.category !in setOf("ゴーレム", "アンデッド", "魔法生物", "ファミリア")) {
                    log("  → ${target.name}: 【インテンス・コントロール】はゴーレム・アンデッド・人形以外には効果がありません")
                    return
                }
                target.upsertEffect(
                    TimedEffect(
                        sourceKey = "mag:インテンスC",
                        label = "インテンスC(命回+2/D+2/被D-2)",
                        casterId = caster.id,
                        remainingRounds = 18,
                        isMagic = true,
                        hitMod = 2,
                        evaMod = 2,
                        physDmgMod = 2,
                        physReduce = 2,
                        magicReduce = 2
                    )
                )
                log("  🗿✨ ${target.name} に【インテンス・コントロール】付与！（18R 命中+2・回避+2・物理D+2・被ダメージ-2）")
            }
            "インスタント・ゴーレム", "クリエイト・ゴーレム" -> {
                summonMidBattleGolem(caster, isInstant = clean == "インスタント・ゴーレム")
            }
            "インスタント・アンデッド", "クリエイト・アンデッド" -> {
                summonMidBattleUndead(caster, isInstant = clean == "インスタント・アンデッド")
            }
            "フレキシブル・コマンド" -> {
                target.flexibleCommandRounds = maxOf(target.flexibleCommandRounds, 1)
                log("  🚩✨ ${target.name} に【フレキシブル・コマンド】付与！（このラウンド陣率を2回まで使用可能：MA p.108）")
                return
            }
            "バランス・ウェポン" -> {
                if (isHostile) {
                    target.upsertEffect(TimedEffect("mag:バランスW敵", "バランスW(物理D-4)", caster.id, 18, isMagic = true, isHarmful = true, physDmgMod = -4))
                    val allyBoost = activeAllies().filter { it.id != caster.id }.maxByOrNull { it.weaponK } ?: caster
                    allyBoost.upsertEffect(TimedEffect("mag:バランスW味", "バランスW(物理D+1)", caster.id, 18, isMagic = true, physDmgMod = 1))
                    log("  ⚖ 【バランス・ウェポン】${target.name}(物理D-4) ＆ ${allyBoost.name}(物理D+1)！")
                } else {
                    target.upsertEffect(TimedEffect("mag:バランスW味", "バランスW(物理D+1)", caster.id, 18, isMagic = true, physDmgMod = 1))
                }
                return
            }
            "バランス・タイム" -> {
                if (isHostile) {
                    target.upsertEffect(TimedEffect("mag:スロウ", "バランスT遅(命-1/回-2)", caster.id, 6, isMagic = true, isHarmful = true, hitMod = -1, evaMod = -2))
                    val allyBoost = activeAllies().filter { it.id != caster.id }.maxByOrNull { it.weaponK } ?: caster
                    allyBoost.upsertEffect(TimedEffect("mag:ヘイスト", "バランスT速(命回+1)", caster.id, 6, isMagic = true, hitMod = 1, evaMod = 1))
                    log("  ⏳ 【バランス・タイム】${target.name}(遅滞) ＆ ${allyBoost.name}(加速)！")
                } else {
                    target.upsertEffect(TimedEffect("mag:ヘイスト", "バランスT速(命回+1)", caster.id, 6, isMagic = true, hitMod = 1, evaMod = 1))
                }
                return
            }
            "プロテクション" -> target.upsertEffect(TimedEffect("mag:プロテクション", "プロテクション(被D-1)", caster.id, 18, isMagic = true, physReduce = 1, magicReduce = 1))
            "プロテクションII", "プロテクションⅡ" -> target.upsertEffect(TimedEffect("mag:プロテクション", "プロテクションⅡ(被D-3)", caster.id, 18, isMagic = true, physReduce = 3, magicReduce = 3))
            "プロテクションⅢ", "プロテクションIII" -> target.upsertEffect(TimedEffect("mag:プロテクション", "プロテクションⅢ(被D-4)", caster.id, 18, isMagic = true, physReduce = 4, magicReduce = 4))
            "フィールド・プロテクション" -> target.upsertEffect(TimedEffect("mag:Fプロテクション", "Fプロテクション(被D-1)", caster.id, 18, isMagic = true, physReduce = 1, magicReduce = 1))
            "フィールド・プロテクションⅡ" -> target.upsertEffect(TimedEffect("mag:Fプロテクション", "FプロテクションⅡ(被D-2)", caster.id, 18, isMagic = true, physReduce = 2, magicReduce = 2))
            "エンチャント・ウェポン" -> target.upsertEffect(TimedEffect("mag:エンチャントW", "エンチャントW(物理D+1/魔法武器)", caster.id, 18, isMagic = true, physDmgMod = 1, weaponMagical = true))
            "ファイア・ウェポン" -> target.upsertEffect(TimedEffect("mag:ファイアW", "ファイアW(炎物理D+2)", caster.id, 18, isMagic = true, physDmgMod = 2, weaponMagical = true, weaponElement = "炎"))
            "アイシクル・ウェポン" -> target.upsertEffect(TimedEffect("mag:アイシクルW", "アイシクルW(氷物理D+3)", caster.id, 18, isMagic = true, physDmgMod = 3, weaponMagical = true, weaponElement = "水・氷"))
            "ソニック・ウェポン" -> target.upsertEffect(TimedEffect("mag:ソニックW", "ソニックW(風C-1/D+2)", caster.id, 18, isMagic = true, physDmgMod = 2, critMod = -1, weaponMagical = true, weaponElement = "風"))
            "セイクリッド・ウェポン", "ヴァイス・ウェポン" -> target.upsertEffect(TimedEffect("mag:$clean", "$clean(命+1/D+2)", caster.id, 18, isMagic = true, hitMod = 1, physDmgMod = 2, weaponMagical = true))
            "セイクリッド・シールド", "ヴァイス・シールド" -> target.upsertEffect(TimedEffect("mag:$clean", "$clean(物理被D-3)", caster.id, 18, isMagic = true, physReduce = 3))
            "アース・シールド" -> target.upsertEffect(TimedEffect("mag:アースシールド", "アース・シールド(防護+2)", caster.id, 18, isMagic = true, defMod = 2))
            "カウンター・マジック" -> target.upsertEffect(TimedEffect("mag:カウンターM", "カウンターM(精神抵抗+2)", caster.id, 18, isMagic = true, mndResMod = 2))
            "バイタリティ" -> target.upsertEffect(TimedEffect("mag:バイタリティ", "バイタリティ(生命抵抗+2)", caster.id, 18, isMagic = true, vitResMod = 2))
            "タフパワー" -> {
                target.upsertEffect(TimedEffect("mag:バイタリティ", "バイタリティ(生命抵抗+2)", caster.id, 18, isMagic = true, vitResMod = 2))
                target.upsertEffect(TimedEffect("mag:カウンターM", "カウンターM(精神抵抗+2)", caster.id, 18, isMagic = true, mndResMod = 2))
            }
            "ファナティシズム" -> target.upsertEffect(TimedEffect("mag:ファナティシズム", "ファナティシズム(命+2/回-2)", caster.id, 18, isMagic = true, hitMod = 2, evaMod = -2))
            "ブレス" -> target.upsertEffect(TimedEffect("mag:ブレス", "ブレス(能力B+1)", caster.id, 18, isMagic = true, hitMod = 1, physDmgMod = 1, evaMod = 1))
            "ブレスⅡ" -> target.upsertEffect(TimedEffect("mag:ブレスⅡ", "ブレスⅡ(全能力B+1)", caster.id, 18, isMagic = true, hitMod = 1, physDmgMod = 1, evaMod = 1, vitResMod = 1, mndResMod = 1, magicPowerMod = 1, magicCastMod = 1))
            "ホーリー・ブレッシング" -> target.upsertEffect(TimedEffect("mag:ホーリーB", "力場(30点)", caster.id, 18, isMagic = true, barrierHp = 30))
            "スペル・エンハンス" -> target.upsertEffect(TimedEffect("mag:スペルエンハンス", "魔力+1", caster.id, 18, isMagic = true, magicPowerMod = 1, magicCastMod = 1))
            "ブラント・ウェポン" -> target.upsertEffect(TimedEffect("mag:ブラントW", "ブラントW(物理D-4)", caster.id, 18, isMagic = true, isHarmful = true, physDmgMod = -4))
            "パラライズ" -> target.upsertEffect(TimedEffect("mag:パラライズ", "パラライズ(回避-2)", caster.id, 18, isMagic = true, isHarmful = true, evaMod = -2))
            "ダーク・ミスト" -> target.upsertEffect(TimedEffect("mag:ダークミスト", "ダーク・ミスト(回避-2)", caster.id, 1, isMagic = true, isHarmful = true, evaMod = -2))
            "ナップ", "スリープ・クラウド" -> target.upsertEffect(TimedEffect("mag:睡眠", "睡眠(行動不可/回避-4)", caster.id, 3, isMagic = true, isHarmful = true, evaMod = -4, actionLocked = true))
            "バニッシュ", "フィアー" -> {
                val (b1, b2) = roll2d6()
                val bSum = b1 + b2
                when {
                    bSum <= 5 -> target.upsertEffect(TimedEffect("mag:バニッシュ", "$clean(2d=$bSum:全判定-1)", caster.id, 3, isMagic = true, isHarmful = true, hitMod = -1, evaMod = -1, magicCastMod = -1))
                    bSum <= 9 -> target.upsertEffect(TimedEffect("mag:バニッシュ", "$clean(2d=$bSum:全判定-2)", caster.id, 3, isMagic = true, isHarmful = true, hitMod = -2, evaMod = -2, magicCastMod = -2))
                    else -> target.upsertEffect(TimedEffect("mag:バニッシュ", "$clean(2d=$bSum:怯え行動不能)", caster.id, 1, isMagic = true, isHarmful = true, actionLocked = true))
                }
            }
            "スネア", "グレートスネア" -> {
                target.isProne = true
                log("  → ${target.name} は転倒した！")
                return
            }
            "ミストハイド" -> target.upsertEffect(TimedEffect("mag:ミストハイド", "ミストハイド(回避+2)", caster.id, 1, isMagic = true, evaMod = 2))
            "アウェイクン" -> {
                val p = target.primaryPart()
                if (p.currentHp <= 0) p.currentHp = 1
                target.effects.removeAll { it.actionLocked }
                log("  → ${target.name} は気絶・睡眠から覚醒した！(HP:${p.currentHp})")
                return
            }
            "サニティ", "キュア・ポイズン", "キュア・ディジーズ", "リフレッシュ", "ディスペル・マジック" -> {
                target.effects.removeAll { it.isHarmful }
                log("  → ${target.name} の不利な状態異常を解除！")
                return
            }
            "デモンズアーム" -> target.upsertEffect(TimedEffect("mag:デモンズアーム", "デモンズアーム(D+2/防+2)", caster.id, 18, isMagic = true, physDmgMod = 2, defMod = 2, weaponMagical = true))
            else -> target.upsertEffect(TimedEffect("mag:$clean", "$clean(${magic.summary.take(14)})", caster.id, 3, isMagic = true, isHarmful = isHostile))
        }
        log("  → ${target.name}: 【$clean】効果適用（${magic.summary}）")
    }

    fun isOffensiveCombatMagic(m: MasterMagic): Boolean {
        val clean = m.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        if (m.isAuxiliaryMagic || isPureHealingMagic(m)) return false
        if (m.target == "術者" || m.target == "任意の地点" || m.target.contains("弾丸")) return false
        if (clean in setOf("ナチュラルパワー", "ナチュラルパワーII", "ナチュラルパワーⅡ", "デモンズブレード", "パイルシューター", "オメガシューター")) return false
        return m.k != null || getDruidTieredTable(clean) != null ||
            clean in setOf("クリムゾンファング", "イグゾースティヴサック", "バイオレントストーム", "アースクェイク", "ブラッドブランデッド")
    }

    private fun isHealingOrBuffMagic(m: MasterMagic): Boolean =
        isPureHealingMagic(m) || m.resistance == "任意"

    fun isPureHealingMagic(m: MasterMagic): Boolean {
        val clean = m.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        return clean in setOf(
            "キュア・ウーンズ", "キュア・ハート", "キュア・インジャリー", "キュア・モータリー",
            "アース・ヒール", "アース・ヒールII", "アース・ヒールⅡ", "メディカルキット",
            "ウィスパーヒール", "プライマリィヒーリング", "ヒールウォーター",
            "アドバンストヒーリング", "エクステンドヒーリング", "リッチヒール",
            "アルティメットヒーリング", "シャッター・シンボル", "レストレーション"
        )
    }

    private fun parseFirstAttribute(attributesJson: String): String {
        if (attributesJson.isBlank() || attributesJson == "[]") return ""
        return try {
            val arr = JSONArray(attributesJson)
            if (arr.length() > 0) arr.optString(0, "") else ""
        } catch (_: Exception) {
            ""
        }
    }

    // =========================================================================
    // 共通ダメージ後処理・抵抗判定・バリア吸収・手番終了処理
    // =========================================================================
    fun resolveResistance(target: CombatUnit, isMind: Boolean, attribute: String = ""): Int {
        var mod = if (isMind) target.totalMndResMod() else target.totalVitResMod()
        if (attribute.contains("精神効果")) {
            // OPB p.27/123 ソレイユ［太陽の子］：精神効果属性に対する生命・精神抵抗のみ日中+4／夜間-4
            val sunEf = target.effects.firstOrNull { it.sourceKey == "race:soleil_sun" }
            if (sunEf != null) {
                mod += if (sunEf.attribute == "sun_day") 4 else -4
            }
            // AR希少種 シャドウナイトメア：精神効果属性に対する生命・精神抵抗-1
            if (target.race.contains("シャドウナイトメア")) {
                mod -= 1
            }
        }
        return if (!target.isAlly && useMonsterFixedValue) {
            (if (isMind) target.mndResFixed else target.vitResFixed) + mod
        } else {
            val (d1, d2) = roll2d6()
            if (d1 + d2 == 2 && target.isAlly) awardPcFumbleExp(target, if (isMind) "精神抵抗力判定" else "生命抵抗力判定")
            (if (isMind) target.mndResBase else target.vitResBase) + mod + d1 + d2
        }
    }

    fun applyMonsterElementalModifiers(target: CombatUnit, dmg: Int, elem: String, isMagic: Boolean): Int {
        if (elem.isEmpty() || dmg <= 0) return dmg
        if (target.effects.any { it.sourceKey == "geo:属性の乖離" }) {
            log("  ☯ 【地相:属性の乖離】により ${target.name} への${elem}属性ダメージは0！")
            return 0
        }
        if (target.immuneElements.any { elem.contains(it) || it.contains(elem) }) {
            log("  🛡 ${target.name} は【○${elem}無効】！")
            return 0
        }
        var out = dmg
        val brandEf = target.effects.firstOrNull { it.sourceKey == "geo:烙印" }
        if (brandEf != null && brandEf.dotDmg > 0) {
            out += brandEf.dotDmg
            log("  ☯🔥 【天相:烙印】属性弱点によりダメージ+${brandEf.dotDmg}")
        }
        for ((wElem, bonus) in target.weakElements) {
            if (elem.contains(wElem) || wElem.contains(elem)) {
                out += bonus
                log("  ＋特性【○${wElem}に弱い】+$bonus")
            }
        }
        if (elem.contains("水・氷") && target.effects.any { it.sourceKey == "item:pocket_heater" }) {
            out = (out - 1).coerceAtLeast(0)
            log("  🔥 〈ポケットヒーター〉防寒効果により水・氷属性ダメージ-1点！")
        }
        if (elem.contains("炎") && out >= 1 && target.rawAbilities.any { it.name.contains("溶ける牙") }) {
            target.upsertEffect(TimedEffect("cyk_melted_fang", "溶ける牙(氷結化の牙喪失)", target.id, 1, isHarmful = true))
            log("  🔥 ${target.name} の【○溶ける牙】発効！ 1ラウンドの間「○氷結化の牙」が失われた！")
        }
        return out
    }

    fun absorbWithBarrier(target: CombatUnit, incomingDmg: Int): Int {
        if (incomingDmg <= 0) return 0
        var remain = incomingDmg
        val barriers = target.effects.filter { it.barrierHp > 0 }
        for (b in barriers) {
            if (remain <= 0) break
            val absorbed = minOf(b.barrierHp, remain)
            b.barrierHp -= absorbed
            remain -= absorbed
            log("  🛡 ${target.name} の[${b.label}]が $absorbed 点肩代わり（残り障壁:${b.barrierHp}）")
            if (b.barrierHp <= 0) target.effects.remove(b)
        }
        return remain
    }

    private fun applyMonsterOnHitEffects(attacker: CombatUnit, atkPart: UnitPart, target: CombatUnit) {
        // ゴーストカーテン［○平時透明］：命中成功時に発光して1R透明解除
        if (attacker.rawAbilities.any { it.name.contains("平時透明") }) {
            attacker.upsertEffect(TimedEffect("cyk_glowing_exposed", "発光(透明解除)", attacker.id, 1))
        }
        if (target.rawAbilities.any { it.name.contains("平時透明") }) {
            target.upsertEffect(TimedEffect("cyk_glowing_exposed", "発光(透明解除)", target.id, 1))
        }
        // コールドメデューサ［○氷結化の牙／7(14)／生命抵抗力／消滅］（「○溶ける牙」発効中は無効）
        if (attacker.rawAbilities.any { it.name.contains("氷結化の牙") } &&
            attacker.effects.none { it.sourceKey == "cyk_melted_fang" }
        ) {
            val fangAch = if (useMonsterFixedValue) 14 else (7 + roll2d6().let { it.first + it.second })
            val iceResMod = if (target.effects.any { it.sourceKey == "item:frozen_trout_smoke" }) 1 else 0
            val resVal = resolveResistance(target, isMind = false) + iceResMod
            if (resVal < fangAch) {
                target.upsertEffect(
                    TimedEffect(
                        "cyk_ice_petrify",
                        "氷結化の牙(石化進行:器用or敏捷-12[命回-2])",
                        attacker.id,
                        18,
                        isHarmful = true,
                        hitMod = -2,
                        evaMod = -2
                    )
                )
                log("  ❄️ 【○氷結化の牙】抵抗失敗($resVal < $fangAch) → ${target.name} に「呪い＋水・氷」石化進行（器用度or敏捷度-12／命中・回避-2）！")
            } else {
                log("  ✨ 【○氷結化の牙】に生命抵抗成功($resVal ≥ $fangAch)")
            }
        }
        for (pRule in attacker.onHitPoisons) {
            if (pRule.partScope != "全身" && !atkPart.basePartName.contains(pRule.partScope) && !pRule.partScope.contains(atkPart.basePartName)) {
                continue
            }
            if (target.immunePoisonDisease && pRule.attribute in setOf("毒", "病気")) continue
            val atkAch = if (useMonsterFixedValue) pRule.fixedVal else (pRule.baseVal + roll2d6().let { it.first + it.second })
            val resVal = resolveResistance(target, isMind = pRule.resistKind == "mnd")
            if (resVal < atkAch) {
                val p = target.primaryPart()
                val red = target.effects.sumOf { it.magicReduce }
                val app = (pRule.damage - red).coerceAtLeast(0)
                if (app > 0) {
                    p.currentHp -= app
                    log("  ☠ 追撃効果【${pRule.attribute}】抵抗失敗($resVal < $atkAch) → ${target.name} に${pRule.attribute}魔法D【$app 点】！")
                    handlePostDamage(target, p, attacker)
                }
            } else {
                log("  ✨ 追撃効果【${pRule.attribute}】に抵抗成功($resVal ≥ $atkAch)")
            }
        }
    }

    fun pickTargetablePart(target: CombatUnit, preferredIdx: Int, isMelee: Boolean): UnitPart {
        val pref = target.parts.getOrNull(preferredIdx)
        if (pref != null && !pref.isDefeated && canTargetPartWithObstacle(target, target, preferredIdx, isMelee) == null) {
            return pref
        }
        for ((i, p) in target.parts.withIndex()) {
            if (!p.isDefeated && canTargetPartWithObstacle(target, target, i, isMelee) == null) return p
        }
        return target.primaryPart()
    }

    fun handlePostDamage(
        target: CombatUnit,
        part: UnitPart,
        attacker: CombatUnit? = null,
        isMeleePhysical: Boolean = false,
        appliedDamage: Int = 0
    ) {
        // 精神効果(弱)（睡眠など）はHPダメージを受けると即座に解除（メイガスアーツ p.65）
        target.effects.removeAll { it.label.contains("睡眠") }
        // ゴーストカーテン［○平時透明］：HPダメージで発光し1R透明解除
        if (target.rawAbilities.any { it.name.contains("平時透明") }) {
            target.upsertEffect(TimedEffect("cyk_glowing_exposed", "発光(透明解除)", target.id, 1))
        }

        // メイガスアーツ p.23 〈盾徽章〉（戦闘中1回、1点以上の適用ダメージを受けてHPが最大値の半分以下になったとき陣気+3）
        if (appliedDamage >= 1 && target.isAlly && target.hasShieldEmblem && !target.shieldEmblemUsedThisBattle &&
            part.currentHp <= part.maxHp / 2
        ) {
            target.shieldEmblemUsedThisBattle = true
            target.jinki += 3
            log("  🚩🛡 ${target.name} の〈盾徽章〉発動！（被ダメージによりHP半分以下 → 陣気+3 / 現在:${target.jinki}）")
        }

        // メイガスアーツ p.15 【天相：因果】（1点以上の適用ダメージを与えた対象自身が命脈点ぶんの確定ダメージを受ける）
        if (appliedDamage >= 1 && attacker != null && attacker != target && attacker.isActiveOnField()) {
            val karma = attacker.effects.firstOrNull { it.sourceKey == "geo:因果" }
            if (karma != null && karma.dotDmg > 0) {
                val ap = attacker.primaryPart()
                ap.currentHp -= karma.dotDmg
                log("  ☯⚡ 【天相:因果】により攻撃者 ${attacker.name} に反動確定ダメージ【${karma.dotDmg}点】(残HP ${ap.currentHp}/${ap.maxHp})")
            }
        }

        // メイガスアーツ p.16 【人相：人写し】（天地使いが他者からダメージを受けたとき、減少HPか命脈点×2の大きい方を転写）
        if (appliedDamage >= 1 && attacker != null && attacker != target && target.skillLv("lvGeo") > 0) {
            for (mirrorVictim in units.filter { it.isActiveOnField() && it.id != target.id }) {
                val mirror = mirrorVictim.effects.firstOrNull { it.sourceKey == "geo:人写し" && it.casterId == target.id }
                if (mirror != null) {
                    val refDmg = maxOf(appliedDamage, mirror.dotDmg)
                    val mp = mirrorVictim.primaryPart()
                    mp.currentHp -= refDmg
                    log("  ☯🪞 【人相:人写し】${target.name} の被ダメージに連動し、${mirrorVictim.name} に確定ダメージ【$refDmg 点】(残HP ${mp.currentHp}/${mp.maxHp})")
                }
            }
        }

        // OPB p.120 ウィークリング（バジリスク）［毒の血液］：近接攻撃で物理ダメージを受けた直後のみ攻撃者へ毒属性魔法ダメージ反撃（1d-2[最低1] / Lv6:1d / Lv11:1d+2）
        if (isMeleePhysical && attacker != null && attacker != target && target.isAlly &&
            (target.race.contains("バジリスク") || target.raceAbility.contains("毒の血液")) &&
            areUnitsCoLocatedForCoverOrSupport(target, attacker)
        ) {
            if (!attacker.immunePoisonDisease) {
                val rawSplash = when {
                    target.level >= 11 -> roll1d6() + 2
                    target.level >= 6 -> roll1d6()
                    else -> (roll1d6() - 2).coerceAtLeast(1)
                }
                val ap = attacker.primaryPart()
                ap.currentHp = (ap.currentHp - rawSplash).coerceAtLeast(0)
                log("  🐍 【種族:毒の血液】${target.name} の飛沫が ${attacker.name} を蝕む！ 毒魔法D【$rawSplash 点】(残HP ${ap.currentHp}/${ap.maxHp})")
            }
        }

        // ET p.60 トレジャー強化『世界の汚染』（1日1回、初めてHPダメージを受けた直後に半径20m/すべて［味方除外可］へ必中毒属性魔法D[C値10]）
        if (!target.isAlly && part.currentHp < part.maxHp) {
            val pollEnh = target.treasureEnhancements.firstOrNull {
                it.kind == EpicTreasuryCatalog.TreasureEnhanceKind.WORLD_POLLUTION && "world_pollution" !in target.treasureUsedFlags
            }
            if (pollEnh != null) {
                target.treasureUsedFlags.add("world_pollution")
                val kVal = pollEnh.kind.effectMagnitude(pollEnh.points)
                val pollBonus = target.level + 3
                val victims = if (isExpertCombatMode) {
                    ExpertCombatRules.collectCircularAoeTargets(target, target.expertX, target.expertY, 20, units, expertSkirmishAreas, excludeSide = true)
                } else {
                    activeAllies()
                }
                log("  ☣💎 【ETトレジャー強化：世界の汚染】${target.name} から毒瘴気が爆発！（半径20m / 必中毒属性魔法D 威力k${kVal}@10+${pollBonus}）")
                for (v in victims) {
                    if (v.immunePoisonDisease) {
                        log("    → ${v.name}: 毒属性無効")
                        continue
                    }
                    val roll = calculator.calculate(kVal, 10, pollBonus, random)
                    val dmg = if (roll.isFumble) 0 else applyMonsterElementalModifiers(v, roll.totalDamage, "毒", isMagic = true)
                    val vp = v.primaryPart()
                    val app = absorbWithBarrier(v, dmg)
                    vp.currentHp -= app
                    log("    → ${v.name}: 世界の汚染により毒魔法D【$app 点】(残HP ${vp.currentHp}/${vp.maxHp})")
                }
            }
        }

        // シナリオ1ボス ククロア・ロコア専用ルール（ユーシズ p.74: 残りHP5点以下で気絶＆生死判定！）
        if (!target.isAlly && subdueBossAtHpLe > 0 && target.name.contains("ククロア") &&
            !target.excludedFromField && part.currentHp <= subdueBossAtHpLe
        ) {
            val penalty = if (part.currentHp < 0) -part.currentHp else 0
            val (s1, s2) = roll2d6()
            val saveTotal = target.vitResBase + s1 + s2
            val dc = 7 + penalty
            val alive = (s1 + s2 != 2) && (s1 + s2 == 12 || saveTotal >= dc)
            bossCapturedAlive = alive
            part.currentHp = 0
            target.excludedFromField = true
            if (alive) {
                log("  ⚡ ${target.name} は残りHP5以下で意識を失った！ 生死判定: 生命抵抗${target.vitResBase}+($s1,$s2)=$saveTotal vs 目標$dc ⇒ 【成功：気絶（生け捕り成功！）】")
            } else {
                log("  💀 ${target.name} は深手を負い倒れた！ 生死判定: 生命抵抗${target.vitResBase}+($s1,$s2)=$saveTotal vs 目標$dc ⇒ 【失敗：死亡】")
            }
            checkCombatEnd()
            return
        }

        if (part.isDefeated) {
            if (nonLethalMagiBattle) {
                log("  🏅 [魔技戦保護結界] ${target.name} の[${part.name}]がHP0以下 → 学園結界により死亡せず安全に気絶・戦闘離脱！")
            } else if (target.isAlly && target.hasEvenGloveItem) {
                log("  💥 ${target.name} の[${part.name}]がHP0以下！（★〈イーブングラブ〉効果により生死判定+10ボーナス適用！）")
            } else {
                log("  💥 ${target.name} の[${part.name}]がHP0以下！")
            }
            // 攻撃障害の喪失アナウンス
            for (obs in target.obstacleRules) {
                if (part.basePartName in obs.blockerPartKeys && target.parts.none { it.basePartName in obs.blockerPartKeys && !it.isDefeated }) {
                    log("  🔓 [${part.basePartName}]撃破により ${target.name} の【○攻撃障害】が消滅！[${obs.protectedPartKeys.joinToString("/")}]を狙えるようになった！")
                }
            }
            if (part.basePartName.contains("翼") && target.flightBonus > 0) {
                log("  🪶 [${part.name}]破損により ${target.name} の【○飛翔】ボーナスが失われた！")
            }
            if (target.isDefeated()) {
                if (!target.isAlly) {
                    target.excludedFromField = true
                    log("  ★ ${target.name} を撃破した！")
                    if (target.treasureEnhancements.isNotEmpty() && "tp_awarded" !in target.treasureUsedFlags) {
                        target.treasureUsedFlags.add("tp_awarded")
                        val pts = target.treasureEnhancements.sumOf { it.points }
                        earnedTreasurePoints += pts
                        log("  💎 ${target.name} の撃破によりトレジャーポイント【+${pts} pt】を獲得！（累計保有: ${remainingTreasurePoints()} pt）")
                    }
                    // ウォーリーダー【陣率:掃討の勝鬨】（メイガスアーツ p.30: 敵HP0以下時に陣気+1）
                    if (attacker != null && attacker.isAlly && attacker.skillLv("lvWar") >= 5 &&
                        attacker.hasWarleaderEmblem && attacker.learnedWarleaderArts.any { it.name.contains("掃討の勝鬨") }
                    ) {
                        attacker.jinki += 1
                        log("  🚩 ${attacker.name} の【陣率:掃討の勝鬨】発動！ 陣気+1（現在:${attacker.jinki}）")
                    }
                } else {
                    target.jinki = 0
                    target.effects.removeAll { it.sourceKey == "koho" }
                    if (target.companionType == "mount") {
                        target.excludedFromField = true
                        val rider = units.find { it.id == target.ownerUnitId }
                        if (rider != null && rider.isMounted) {
                            rider.isMounted = false
                            log("  ⚠ 騎獣 ${target.name} が行動不能！ 騎手 ${rider.name} は強制下馬となりました。")
                        } else {
                            log("  ⚠ 騎獣 ${target.name} は行動不能になった！")
                        }
                    } else if (target.companionType == "golem") {
                        target.excludedFromField = true
                        log("  💥 使役ゴーレム ${target.name} が破壊された！（装着していた強化アイテムは自動回収されます）")
                    } else if (target.companionType == "undead") {
                        target.excludedFromField = true
                        log("  💀 使役アンデッド ${target.name} が破壊され、動かなくなった！")
                    } else {
                        log("  ⚠ ${target.name} は気絶した！（回復または【アウェイクン】で復帰可能）")
                    }
                }
            }
        }
        if (isExpertCombatMode) {
            ExpertCombatRules.reconcileSkirmishAreas(units, expertSkirmishAreas, ::log)
        }
        checkCombatEnd()
    }


    // =========================================================================
    // アーケインレリック準拠：種族特徴アクティブ能力（補助動作・主動作）
    // =========================================================================
    fun availableRacialCombatActions(unit: CombatUnit, isPrep: Boolean): List<RacialCombatAction> {
        if (!unit.isAlly) return emptyList()
        val out = mutableListOf<RacialCombatAction>()
        val r = unit.race
        val ab = unit.raceAbility
        val lv = unit.level

        // 1. スプリガン［巨人化］（補助・戦闘準備可）
        if (r.contains("スプリガン") || ab.contains("巨人化")) {
            val active = unit.effects.any { it.sourceKey == "race:giant" }
            val sheetLocked = unit.effects.any { it.sourceKey == "race:giant_sheet" }
            if (!sheetLocked) {
                if (active) {
                    out.add(RacialCombatAction("spriggan_off", "🗿 [補助:種族] ［巨人化］を解除"))
                } else {
                    val strGain = when { lv >= 11 -> 12; lv >= 6 -> 9; else -> 6 }
                    val dmgGain = if (lv >= 6) 2 else 1
                    out.add(RacialCombatAction("spriggan_on", "🗿 [補助:種族] ［巨人化］（器敏-6・筋生+$strGain / 命中-1・回避-1・物理D+$dmgGain）"))
                }
            }
        }

        // 2. リカント系［獣変貌］（補助・戦闘準備可）
        if (r.contains("リカント") || ab.contains("獣変貌")) {
            val active = unit.effects.any { it.sourceKey == "race:beast_form" }
            if (active) {
                out.add(RacialCombatAction("beast_off", "🐾 [補助:種族] ［獣変貌］を解除（魔法行使可能に戻る）"))
            } else {
                val desc = when {
                    r.contains("クーシー") || ab.contains("大型草食獣") -> {
                        val d = when { lv >= 11 -> 4; lv >= 6 -> 3; else -> 2 }
                        "防護点+$d・魔法不可"
                    }
                    r.contains("ダスキー") || ab.contains("小型草食獣") -> {
                        val e = when { lv >= 11 -> 3; lv >= 6 -> 2; else -> 1 }
                        "回避+$e・魔法不可"
                    }
                    else -> {
                        val h = if (lv >= 6) 2 else 1
                        val dStr = if (lv >= 11) "・物理D+2" else ""
                        "頭部系命中+$h$dStr・魔法不可"
                    }
                }
                out.add(RacialCombatAction("beast_on", "🐾 [補助:種族] ［獣変貌］（$desc）"))
            }
        }

        // 3. アビスボーン［アビスアイ］（補助・戦闘準備可）
        if (ab.contains("アビスアイ")) {
            val active = unit.effects.any { it.sourceKey == "race:abyss_eye" }
            if (active) {
                out.add(RacialCombatAction("abyss_eye_off", "👁 [補助:種族] ［アビスアイ］を閉じる"))
            } else {
                val h = if (lv >= 6) 2 else 1
                out.add(RacialCombatAction("abyss_eye_on", "👁 [補助:種族] ［アビスアイ］開眼（近接・射撃命中+$h）"))
            }
        }

        if (isPrep) return out

        // 4. OPB p.123 ソレイユ［輝く肉体］（補助動作・MP0・1日1回［Lv11:2回］・接触1体［Lv6:1エリア任意すべて］・必中・1R 命中/回避/魔法行使-2［金属鎧装備時-1］）
        val maxSoleilUses = if (lv >= 11) 2 else 1
        val curSoleilUses = unit.abilityUsesCount["soleil_shine"] ?: 0
        if (((r.contains("ソレイユ") && !r.contains("ナイトメア")) || ab.contains("輝く肉体")) && curSoleilUses < maxSoleilUses) {
            val pen = if (unit.hasMetalArmor) 1 else 2
            val scopeLbl = if (lv >= 6) "1エリア敵全員" else "同エリア敵1体"
            out.add(
                RacialCombatAction(
                    key = "soleil_shine",
                    label = "☀️ [補助:種族/残${maxSoleilUses - curSoleilUses}回] ［輝く肉体］（MP0 / $scopeLbl 必中→1R 命中・回避・行使-$pen）",
                    needsEnemyTarget = lv < 6,
                    sameAreaEnemyOnly = lv < 6,
                    isMainAction = false
                )
            )
        }

        // 5. ダークドワーフ［黒炎の遣い手］（補助・MP3/5/7）
        if (r.contains("ダークドワーフ") || ab.contains("黒炎の遣い手")) {
            out.add(RacialCombatAction("dark_flame_1", "🔥 [補助:種族] ［黒炎の遣い手］（MP3 / 1R物理D+1＆魔法の炎属性化）"))
            if (lv >= 6) {
                out.add(RacialCombatAction("dark_flame_2", "🔥 [補助:種族] ［黒炎の遣い手・強］（MP5 / 1R物理D+2＆魔法の炎属性化）"))
            }
            if (lv >= 11) {
                out.add(RacialCombatAction("dark_flame_3", "🔥 [補助:種族] ［黒炎の遣い手・極］（MP7 / 1R物理D+3＆魔法の炎属性化）"))
            }
        }

        // 6. ミストエルフ［剣の加護／惑いの霧］（補助・1日1回）
        if ((r.contains("ミストエルフ") || ab.contains("惑いの霧")) && (unit.abilityUsesCount["mist_fog"] ?: 0) == 0) {
            val ev = if (lv >= 6) 2 else 1
            val targetNote = if (lv >= 11) "同エリア味方の回避+$ev" else "同エリア全員の回避+$ev"
            out.add(RacialCombatAction("mist_fog", "🌫 [補助:種族/1日1回] ［剣の加護／惑いの霧］（3R $targetNote）"))
        }

        // 7. スノウエルフ［剣の加護／厳つき氷］（主動作・1日1回・敵単体）
        if ((r.contains("スノウエルフ") || ab.contains("厳つき氷")) && (unit.abilityUsesCount["snow_ice"] ?: 0) == 0) {
            val k = if (lv >= 11) 30 else 20
            val c = if (lv >= 11) 9 else 10
            out.add(
                RacialCombatAction(
                    key = "snow_ice",
                    label = "❄️ [主動作:種族/1日1回] ［剣の加護／厳つき氷］（敵単体 k$k@$c 水・氷魔法D）",
                    needsEnemyTarget = true,
                    isMainAction = true
                )
            )
        }

        // 8. 小翼種リルドラケン［剣の加護／竜の咆哮］（主動作・1日1回・同エリア敵全体）
        if ((r.contains("小翼種") || ab.contains("竜の咆哮")) && (unit.abilityUsesCount["dragon_roar"] ?: 0) == 0) {
            val pen = if (lv >= 11) 2 else 1
            out.add(
                RacialCombatAction(
                    key = "dragon_roar",
                    label = "🐉 [主動作:種族/1日1回] ［剣の加護／竜の咆哮］（同エリア敵全体 精神抵抗消滅→命中・回避-$pen）",
                    isMainAction = true
                )
            )
        }

        // 9. ファンギーメリア［胞子散布］（主動作・MP4・同エリア敵単体）
        if (r.contains("ファンギーメリア") || ab.contains("胞子散布")) {
            val dot = when { lv >= 11 -> 8; lv >= 6 -> 5; else -> 3 }
            out.add(
                RacialCombatAction(
                    key = "fungi_spore",
                    label = "🍄 [主動作:種族] ［胞子散布］（MP4 / 同エリア敵単体 生命抵抗消滅→3R毒継続D$dot）",
                    needsEnemyTarget = true,
                    sameAreaEnemyOnly = true,
                    isMainAction = true
                )
            )
        }

        // 10. OPB p.119 ウィークリング（ガルーダ）［切り裂く風］（主動作・射程2[30m]・冒険者Lv+生命B vs 精神抵抗半減・MP4:k10 / Lv6+MP8:k30 / Lv11+MP12:k50 任意選択可）
        if (r.contains("ガルーダ") || ab.contains("切り裂く風")) {
            out.add(RacialCombatAction("garuda_wind_10", "🌪 [主動作:種族] ［切り裂く風］（MP4 / 射程30m敵単体 k10@10 風魔法D）", needsEnemyTarget = true, isMainAction = true))
            if (lv >= 6) {
                out.add(RacialCombatAction("garuda_wind_30", "🌪 [主動作:種族/Lv6強化] ［切り裂く風・強］（MP8 / 射程30m敵単体 k30@10 風魔法D）", needsEnemyTarget = true, isMainAction = true))
            }
            if (lv >= 11) {
                out.add(RacialCombatAction("garuda_wind_50", "🌪 [主動作:種族/Lv11強化] ［切り裂く風・極］（MP12 / 射程30m敵単体 k50@10 風魔法D）", needsEnemyTarget = true, isMainAction = true))
            }
        }

        // 11. OPB p.120 ウィークリング（バジリスク）［石化の視線］（補助動作・1R1回・連続手番不可・MP5・射程2[30m]・冒険者Lv+精神B vs 精神抵抗消滅・呪い属性）
        if ((r.contains("バジリスク") || ab.contains("石化の視線")) && unit.lastBasiliskGazeRound < round - 1) {
            out.add(
                RacialCombatAction(
                    key = "basilisk_gaze",
                    label = "🐍 [補助:種族] ［石化の視線］（MP5 / 敵単体 精神抵抗消滅→呪い石化進行:器用or敏捷-6）",
                    needsEnemyTarget = true,
                    isMainAction = false
                )
            )
        }

        // 13. 『魔導の学府ユーシズ』〈ボトルドール〉シート状態＆メンタルバスト保護切替（p.94-101）
        if (unit.bottleDollLevel > 0) {
            val cell = com.example.sw25floating.character.MartialSchoolCatalog.BottleDollRules.resolveCell(
                unit.bottleDollLevel, unit.bottleDollPosX, unit.bottleDollPosY
            )
            val guardLbl = if (unit.bottleDollAutoMentalGuard) "バスト自動防御ON" else "バスト自動防御OFF"
            out.add(
                RacialCombatAction(
                    key = "bottle_doll_gacha",
                    label = "🧪 [補助:ボトルドール] 「${unit.bottleDollName}」Lv.${unit.bottleDollLevel} 現在(${unit.bottleDollPosX},${unit.bottleDollPosY})[${cell.label}] メンタル${unit.bottleDollMental}/${unit.bottleDollLevel}（$guardLbl）",
                    isMainAction = false
                )
            )
        }

        // 14. 『七色のマナ』特別魔法行使学 秘伝3種：《ストリームマジック》／《バーストマジック》／《リミットオーバー》（p.102-103）
        if (unit.hasFeat("ストリームマジック")) {
            val st = if (unit.streamMagicNextMagic) "ON→解除" else "OFF→ON（対象1体魔法を形状:貫通化・基本MP2倍）"
            out.add(RacialCombatAction("secret_stream_magic", "🌊 [秘伝宣言] 《ストリームマジック》切替［$st］", isMainAction = false))
        }
        if (unit.hasFeat("バーストマジック")) {
            val st = if (unit.burstMagicNextMagic) "ON→解除" else "OFF→ON（5点以上魔晶石消費で行使+2・自身MP消費分1日最大MP減）"
            out.add(RacialCombatAction("secret_burst_magic", "💥 [秘伝宣言] 《バーストマジック》切替［$st］", isMainAction = false))
        }
        if (unit.hasFeat("リミットオーバー")) {
            val mpMultTxt = if (unit.hasFeat("魔法拡大の達人")) "1.5倍" else "2倍"
            val st = if (unit.limitOverNextMagic) "ON→解除" else "OFF→ON（1R 魔法Lv/属性ランク+1解禁・基本MP${mpMultTxt}・拡大不可）"
            out.add(RacialCombatAction("secret_limit_over", "⚡ [秘伝宣言] 《リミットオーバー》切替［$st］", isMainAction = false))
        }

        // 14b. ユーシズ試作品消耗アイテム群（魔晶練石・インスタントスクロール・マナクイックチャージゼリー・恩寵の水・スリパリースプレー）
        if (unit.mashouRensekiCount > 0 && unit.learnedEnhancerArts.isNotEmpty()) {
            out.add(RacialCombatAction("ysz_mashou_renseki", "💎 [補助:試作品/残${unit.mashouRensekiCount}] ★〈魔晶練石〉砕き（先頭練技をMP消費なし4R発動＋1d半分確定D）", isMainAction = false))
        }
        if (!isPrep && unit.instantScrollCount > 0) {
            out.add(RacialCombatAction("ysz_instant_scroll", "📜 [主動作:試作品/残${unit.instantScrollCount}] ★〈インスタントスクロール〉発動（達成値2×(1d+1)・MP不要のエネルギーボルト）", needsEnemyTarget = true, isMainAction = true))
        }
        if (!isPrep && unit.quickChargeJellyCount > 0) {
            out.add(RacialCombatAction("ysz_quick_jelly", "🍮 [主動作:食料/残${unit.quickChargeJellyCount}] 〈マナクイックチャージゼリー〉摂取（一時MP+1）", isMainAction = true))
        }
        if (!isPrep && unit.graceWaterCount > 0) {
            out.add(RacialCombatAction("ysz_grace_water", "💧 [主動作:試作品/残${unit.graceWaterCount}] ★〈恩寵の水〉飲用（生・精抵抗+1）", isMainAction = true))
        }
        if (!isPrep && unit.slipperySprayCount > 0) {
            out.add(RacialCombatAction("ysz_slippery_spray", "💨 [主動作:試作品/残${unit.slipperySprayCount}] ★〈スリパリースプレー〉噴霧（敵1体転倒誘発・拘束解除）", needsEnemyTarget = true, isMainAction = true))
        }

        // 12. OPB p.118 アルヴ［吸精］（主動作・1日「精神力B」回・接触［Lv6:射程1(10m)］・必中・人族/蛮族のMP確定吸収「精神力B+穢れ［Lv11:+2］」）
        val maxAlvUses = unit.mndB.coerceAtLeast(0)
        val curAlvUses = unit.abilityUsesCount["alv_drain"] ?: 0
        if ((r.contains("アルヴ") || ab.contains("吸精")) && curAlvUses < maxAlvUses) {
            val drainAmt = (unit.mndB + unit.taint + if (lv >= 11) 2 else 0).coerceAtLeast(1)
            val rangeNote = if (lv >= 6) "射程10m" else "接触(同エリア)"
            out.add(
                RacialCombatAction(
                    key = "alv_drain",
                    label = "🦇 [主動作:種族/残${maxAlvUses - curAlvUses}回] ［吸精］（$rangeNote 人族/蛮族1体 必中→MP${drainAmt}点確定吸収）",
                    needsEnemyTarget = true,
                    sameAreaEnemyOnly = lv < 6,
                    isMainAction = true
                )
            )
        }

        // 15. OPB p.135 ●《掠め取り》（宣言回数に含まれず他宣言特技と併用可能・1R1回・用法1H近接武器）
        if (unit.hasFeat("掠め取り") && !unit.kasumetoriUsedThisRound && !unit.isDeclarationLocked()) {
            val st = if (unit.kasumetoriDeclared) "ON→解除" else "OFF→ON（1H近接クリティカル中断で即戦利品獲得・他宣言特技と併用可！）"
            out.add(RacialCombatAction("opb_kasumetori_toggle", "💰 [OPB無料宣言/1R1回] ●《掠め取り》切替［$st］", isMainAction = false))
        }

        return out
    }

    fun executeRacialCombatAction(
        unit: CombatUnit,
        actionKey: String,
        target: CombatUnit? = null,
        isPrep: Boolean = false
    ): String {
        val lv = unit.level
        val p = unit.primaryPart()

        when (actionKey) {
            "spriggan_on" -> {
                val dmgGain = if (lv >= 6) 2 else 1
                val vitGain = if (lv >= 6) 2 else 1
                val hpGain = when { lv >= 11 -> 6; lv >= 6 -> 5; else -> 3 }
                unit.upsertEffect(
                    TimedEffect(
                        sourceKey = "race:giant",
                        label = "巨人化(命-1/回-1/D+$dmgGain)",
                        casterId = unit.id,
                        remainingRounds = 18,
                        hitMod = -1,
                        evaMod = -1,
                        physDmgMod = dmgGain,
                        vitResMod = vitGain
                    )
                )
                p.maxHp += hpGain
                p.currentHp += hpGain
                log("  🗿 [補助:種族] ${unit.name}: ［巨人化］発動！（18R 命中-1・回避-1・物理D+$dmgGain・最大/現在HP+$hpGain）")
                return "OK"
            }
            "spriggan_off" -> {
                val removed = unit.effects.removeAll { it.sourceKey == "race:giant" }
                if (removed) {
                    val hpGain = when { lv >= 11 -> 6; lv >= 6 -> 5; else -> 3 }
                    p.maxHp = (p.maxHp - hpGain).coerceAtLeast(1)
                    p.currentHp = p.currentHp.coerceAtMost(p.maxHp)
                }
                log("  🗿 [補助:種族] ${unit.name}: ［巨人化］を解除")
                return "OK"
            }
            "beast_on" -> {
                val r = unit.race
                val ab = unit.raceAbility
                val ef = when {
                    r.contains("クーシー") || ab.contains("大型草食獣") -> {
                        val d = when { lv >= 11 -> 4; lv >= 6 -> 3; else -> 2 }
                        TimedEffect("race:beast_form", "獣変貌:大型草食獣(防護+$d/魔法不可)", unit.id, 999, defMod = d)
                    }
                    r.contains("ダスキー") || ab.contains("小型草食獣") -> {
                        val e = when { lv >= 11 -> 3; lv >= 6 -> 2; else -> 1 }
                        TimedEffect("race:beast_form", "獣変貌:小型草食獣(回避+$e/魔法不可)", unit.id, 999, evaMod = e)
                    }
                    else -> {
                        val h = if (lv >= 6) 2 else 1
                        val dmg = if (lv >= 11) 2 else 0
                        TimedEffect("race:beast_form", "獣変貌(命中+$h/魔法不可)", unit.id, 999, hitMod = h, physDmgMod = dmg)
                    }
                }
                unit.upsertEffect(ef)
                log("  🐾 [補助:種族] ${unit.name}: ［${ef.label}］へ変貌！")
                return "OK"
            }
            "beast_off" -> {
                unit.effects.removeAll { it.sourceKey == "race:beast_form" }
                log("  🐾 [補助:種族] ${unit.name}: ［獣変貌］を解除（魔法行使が可能になりました）")
                return "OK"
            }
            "abyss_eye_on" -> {
                val h = if (lv >= 6) 2 else 1
                unit.upsertEffect(TimedEffect("race:abyss_eye", "アビスアイ開眼(命中+$h)", unit.id, 999, hitMod = h, rangedHitMod = h))
                log("  👁 [補助:種族] ${unit.name}: ［アビスアイ］を開眼！（命中+$h）")
                return "OK"
            }
            "abyss_eye_off" -> {
                unit.effects.removeAll { it.sourceKey == "race:abyss_eye" }
                log("  👁 [補助:種族] ${unit.name}: ［アビスアイ］を閉じた")
                return "OK"
            }
            "soleil_shine" -> {
                val maxUses = if (lv >= 11) 2 else 1
                val curUses = unit.abilityUsesCount["soleil_shine"] ?: 0
                if (curUses >= maxUses) return "［輝く肉体］は1日に${maxUses}回までしか使用できません。"
                val pen = if (unit.hasMetalArmor) 1 else 2
                val targets = if (lv >= 6) {
                    activeEnemies().filter { areUnitsCoLocatedForCoverOrSupport(it, unit) }.take(20)
                        .ifEmpty { listOfNotNull(target) }
                } else {
                    val t = target ?: return "眩惑する対象を選択してください。"
                    if (!areUnitsCoLocatedForCoverOrSupport(t, unit)) return "Lv5以下の［輝く肉体］は接触（同エリア）の対象にのみ使用できます（OPB p.123）。"
                    listOf(t)
                }
                if (targets.isEmpty()) return "対象範囲内に敵がいません。"
                unit.abilityUsesCount["soleil_shine"] = curUses + 1
                targets.forEach { e ->
                    e.upsertEffect(
                        TimedEffect(
                            "race:soleil_dazzle",
                            "輝く肉体眩惑(命-$pen/回-$pen/行使-$pen)",
                            unit.id,
                            1,
                            isHarmful = true,
                            hitMod = -pen,
                            rangedHitMod = -pen,
                            evaMod = -pen,
                            magicCastMod = -pen
                        )
                    )
                }
                val armorNote = if (unit.hasMetalArmor) "※金属鎧装備中のため-1" else "-2"
                log("  ☀️ [補助:種族] ${unit.name}: ［輝く肉体］発動！（必中 / 対象:${targets.joinToString("・") { it.name }} → 1R 命中・回避・魔法行使$armorNote）")
                return "OK"
            }
            "opb_kasumetori_toggle" -> {
                if (unit.kasumetoriUsedThisRound) return "●《掠め取り》は1ラウンドに1回までです。"
                unit.kasumetoriDeclared = !unit.kasumetoriDeclared
                log("  💰 [OPB無料宣言] ${unit.name}: ●《掠め取り》を ${if (unit.kasumetoriDeclared) "セット（他宣言特技と併用可・1Hクリティカル時に即戦利品獲得）" else "解除"} しました。")
                return "OK"
            }
            "dark_flame_1", "dark_flame_2", "dark_flame_3" -> {
                val tier = actionKey.substringAfterLast("_").toIntOrNull() ?: 1
                val cost = 1 + tier * 2 // 3, 5, 7
                if (!spendMpWithCrystal(unit, cost)) return "MPが不足しています（必要:$cost）。"
                unit.upsertEffect(
                    TimedEffect(
                        sourceKey = "race:dark_flame",
                        label = "黒炎(物理D+$tier/炎魔法武器化)",
                        casterId = unit.id,
                        remainingRounds = 1,
                        physDmgMod = tier,
                        weaponMagical = true,
                        weaponElement = "炎"
                    )
                )
                log("  🔥 [補助:種族] ${unit.name}: ［黒炎の遣い手］発動！（MP-$cost / 1R 物理D+$tier・魔法の炎属性化）")
                return "OK"
            }
            "basilisk_gaze" -> {
                val tgt = target ?: return "対象を選択してください。"
                if (unit.lastBasiliskGazeRound >= round - 1) {
                    return "［石化の視線］は1ラウンド1回、かつ連続した手番には使用できません（OPB p.120）。"
                }
                if (isExpertCombatMode) {
                    val dist = ExpertCombatRules.distanceMetersCeil(unit.expertX, unit.expertY, tgt.expertX, tgt.expertY)
                    if (dist > 30) return "射程2（30m）を超えています（現在 ${dist}m）。"
                }
                if (!spendMpWithCrystal(unit, 5)) return "MPが不足しています（必要:5）。"
                unit.lastBasiliskGazeRound = round
                val base = lv + unit.mndB
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "石化の視線判定")
                    log("  🐍 [補助:種族] ${unit.name} → ${tgt.name}: ［石化の視線］(MP-5) 2d6=($d1,$d2) → 自動失敗！")
                    return "OK"
                }
                if (tgt.immuneElements.any { it.contains("呪い") } || tgt.rawAbilities.any { it.name.contains("呪い無効") }) {
                    log("  🐍 [補助:種族] ${unit.name} → ${tgt.name}: ［石化の視線］(MP-5) → 対象は呪い属性無効！")
                    return "OK"
                }
                val ach = base + d1 + d2
                val res = resolveResistance(tgt, isMind = true, attribute = "呪い")
                if (d1 + d2 == 12 || ach > res) {
                    val prevStacks = tgt.effects.count { it.sourceKey.startsWith("race:basilisk_gaze") }
                    val chooseDex = (prevStacks % 2 == 0)
                    val efKey = "race:basilisk_gaze_${prevStacks + 1}"
                    val ef = if (chooseDex) {
                        TimedEffect(efKey, "石化進行:器用-6(命中-1)", unit.id, 18, isHarmful = true, attribute = "呪い", hitMod = -1, rangedHitMod = -1)
                    } else {
                        TimedEffect(efKey, "石化進行:敏捷-6(回避-1)", unit.id, 18, isHarmful = true, attribute = "呪い", evaMod = -1)
                    }
                    tgt.upsertEffect(ef)
                    log("  🐍 [補助:種族] ${unit.name} → ${tgt.name}: ［石化の視線］(MP-5) 精神抵抗突破($ach>$res) → 呪い属性・石化進行（${if (chooseDex) "器用度-6［命中-1］" else "敏捷度-6［回避-1］"}）！")
                } else {
                    log("  🐍 [補助:種族] ${unit.name} → ${tgt.name}: ［石化の視線］(MP-5) 精神抵抗消滅($res≥$ach)")
                }
                return "OK"
            }
            "mist_fog" -> {
                unit.abilityUsesCount["mist_fog"] = 1
                val ev = if (lv >= 6) 2 else 1
                val targets = if (lv >= 11) {
                    activeAllies().filter { areUnitsCoLocatedForCoverOrSupport(it, unit) }
                } else {
                    units.filter { it.isActiveOnField() && areUnitsCoLocatedForCoverOrSupport(it, unit) }
                }
                targets.forEach { t ->
                    t.upsertEffect(TimedEffect("race:mist_fog", "惑いの霧(回避+$ev)", unit.id, 3, evaMod = ev))
                }
                log("  🌫 [補助:種族] ${unit.name}: ［剣の加護／惑いの霧］展開！（3R 同エリア${if (lv >= 11) "味方" else "全員"}の回避+$ev）")
                return "OK"
            }
            "bottle_doll_gacha" -> {
                unit.bottleDollAutoMentalGuard = !unit.bottleDollAutoMentalGuard
                val cell = com.example.sw25floating.character.MartialSchoolCatalog.BottleDollRules.resolveCell(
                    unit.bottleDollLevel, unit.bottleDollPosX, unit.bottleDollPosY
                )
                log("  🧪 【ボトルドール:${unit.bottleDollName}(Lv.${unit.bottleDollLevel})】現在マス(${unit.bottleDollPosX},${unit.bottleDollPosY})[${cell.label}]（${unit.bottleDollConfig.numbersBadge()} / メンタル${unit.bottleDollMental}/${unit.bottleDollLevel}）｜ バスト自動メンタル防御を ${if (unit.bottleDollAutoMentalGuard) "ON" else "OFF"} に切替")
                syncBottleDollBloodBondAuras()
                return "OK"
            }
            "secret_stream_magic" -> {
                unit.streamMagicNextMagic = !unit.streamMagicNextMagic
                log("  🌊 [秘伝] ${unit.name}: 《ストリームマジック》を ${if (unit.streamMagicNextMagic) "セット（対象1体魔法を形状:貫通化・基本MP2倍）" else "解除"} しました。")
                return "OK"
            }
            "secret_limit_over" -> {
                unit.limitOverNextMagic = !unit.limitOverNextMagic
                log("  ⚡ [秘伝] ${unit.name}: 《リミットオーバー》を ${if (unit.limitOverNextMagic) "セット（1R 魔法Lv/属性ランク+1解禁・他の魔法拡大不可）" else "解除"} しました。")
                return "OK"
            }
            "secret_burst_magic" -> {
                if (!unit.burstMagicNextMagic && unit.manaCrystals.none { it >= 5 }) {
                    return "《バーストマジック》には5点以上の〈魔晶石〉が必要です（ユーシズ p.103）。"
                }
                unit.burstMagicNextMagic = !unit.burstMagicNextMagic
                if (unit.burstMagicNextMagic) {
                    unit.upsertEffect(TimedEffect("ysz:burst_magic", "バーストマジック(行使+2)", unit.id, 1, magicCastMod = 2))
                } else {
                    unit.effects.removeAll { it.sourceKey == "ysz:burst_magic" }
                }
                log("  💥 [秘伝] ${unit.name}: 《バーストマジック》を ${if (unit.burstMagicNextMagic) "セット（5点以上魔晶石消費で行使+2）" else "解除"} しました。")
                return "OK"
            }
            "ysz_mashou_renseki" -> {
                if (unit.mashouRensekiCount <= 0) return "★〈魔晶練石〉が残っていません。"
                val art = unit.learnedEnhancerArts.firstOrNull() ?: return "習得している練技がありません。"
                unit.mashouRensekiCount -= 1
                val clean = art.name.removePrefix("【").removeSuffix("】").trim()
                val selfDmg = (roll1d6() + 1) / 2
                p.currentHp = (p.currentHp - selfDmg).coerceAtLeast(1)
                val ef = when (clean) {
                    "キャッツアイ" -> TimedEffect("art:キャッツアイ", "キャッツアイ[練石4R](命中+1)", unit.id, 4, hitMod = 1)
                    "ガゼルフット" -> TimedEffect("art:ガゼルフット", "ガゼルフット[練石4R](回避+1)", unit.id, 4, evaMod = 1)
                    "ビートルスキン" -> TimedEffect("art:ビートルスキン", "ビートルスキン[練石4R](防護+2)", unit.id, 4, defMod = 2)
                    "マッスルベアー" -> TimedEffect("art:マッスルベアー", "マッスルベアー[練石4R](筋B+2)", unit.id, 4, physDmgMod = 2)
                    else -> TimedEffect("art:$clean", "$clean[練石+1R]", unit.id, 4, hitMod = 1, physDmgMod = 1)
                }
                unit.upsertEffect(ef)
                log("  💎🔥 [補助:試作品] ${unit.name} は★〈魔晶練石〉を砕いて練技【$clean】を4ラウンド持続発動！ 反動確定ダメージ【$selfDmg 点】(残HP ${p.currentHp}/${p.maxHp})")
                return "OK"
            }
        }

        // 以下は主動作の種族特徴
        if (!isPrep && unit.remainingMainActions <= 0) return "主動作が残っていません。"

        when (actionKey) {
            "snow_ice" -> {
                val tgt = target ?: return "対象を選択してください。"
                unit.abilityUsesCount["snow_ice"] = 1
                val base = lv + unit.intB
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "厳つき氷判定")
                    log("  ❄️ [主動作:種族] ${unit.name} → ${tgt.name}: ［剣の加護／厳つき氷］ 2d6=($d1,$d2) → 自動失敗！")
                    consumeMainAction(unit)
                    return "OK"
                }
                val ach = base + d1 + d2
                val res = resolveResistance(tgt, isMind = false)
                val resisted = (d1 + d2 != 12) && (res >= ach)
                val k = if (lv >= 11) 30 else 20
                val c = if (lv >= 11) 9 else 10
                val critUsed = if (resisted) 13 else c
                val calc = calculator.calculate(k, critUsed, base, random)
                if (calc.isFumble) awardPcFumbleExp(unit, "厳つき氷威力")
                var dmg = if (calc.isFumble) 0 else calc.totalDamage
                if (resisted && dmg > 0) dmg = (dmg + 1) / 2
                dmg = applyMonsterElementalModifiers(tgt, dmg, "水・氷", isMagic = true)
                val red = tgt.effects.sumOf { it.magicReduce } + (tgt.effects.sumOf { it.elementReduce["水・氷"] ?: 0 })
                val finalDmg = absorbWithBarrier(tgt, (dmg - red).coerceAtLeast(0))
                val tp = tgt.primaryPart()
                tp.currentHp -= finalDmg
                val resLabel = if (resisted) "抵抗半減($res≥$ach)" else "抵抗突破($ach>$res)"
                log("  ❄️ [主動作:種族] ${unit.name} → ${tgt.name}: ［厳つき氷］ 達成値$ach / $resLabel → 水・氷魔法D【$finalDmg 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                handlePostDamage(tgt, tp, unit)
                consumeMainAction(unit)
                return "OK"
            }
            "dragon_roar" -> {
                val targets = activeEnemies().filter { areUnitsCoLocatedForCoverOrSupport(it, unit) }
                if (targets.isEmpty()) return "同じエリア・乱戦内に敵がいません。"
                unit.abilityUsesCount["dragon_roar"] = 1
                val base = lv + unit.vitB
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "竜の咆哮判定")
                    log("  🐉 [主動作:種族] ${unit.name}: ［剣の加護／竜の咆哮］ 2d6=($d1,$d2) → 自動失敗！")
                    consumeMainAction(unit)
                    return "OK"
                }
                val ach = base + d1 + d2
                val pen = if (lv >= 11) 2 else 1
                val dur = if (lv >= 6) 18 else 3
                log("  🐉 [主動作:種族] ${unit.name}: ［剣の加護／竜の咆哮］！（基準値$base+($d1,$d2)=$ach）")
                for (e in targets) {
                    if (e.immuneMindEffect) {
                        log("    → ${e.name}: 精神効果無効")
                        continue
                    }
                    val res = resolveResistance(e, isMind = true, attribute = "精神効果")
                    if (d1 + d2 == 12 || ach > res) {
                        e.upsertEffect(TimedEffect("race:dragon_roar", "竜の咆哮(命-$pen/回-$pen)", unit.id, dur, isHarmful = true, hitMod = -pen, evaMod = -pen))
                        log("    → ${e.name}: 抵抗失敗($res<$ach) → ${dur}R 命中-$pen・回避-$pen！")
                    } else {
                        log("    → ${e.name}: 抵抗消滅($res≥$ach)")
                    }
                }
                consumeMainAction(unit)
                return "OK"
            }
            "fungi_spore" -> {
                val tgt = target ?: return "対象を選択してください。"
                if (tgt.area != unit.area) return "同じエリア内の敵にしか使用できません。"
                if (!spendMpWithCrystal(unit, 4)) return "MPが不足しています（必要:4）。"
                val base = lv + unit.vitB
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "胞子散布判定")
                    log("  🍄 [主動作:種族] ${unit.name} → ${tgt.name}: ［胞子散布］(MP-4) 2d6=($d1,$d2) → 自動失敗！")
                    consumeMainAction(unit)
                    return "OK"
                }
                val ach = base + d1 + d2
                val res = resolveResistance(tgt, isMind = false)
                val dot = when { lv >= 11 -> 8; lv >= 6 -> 5; else -> 3 }
                if (tgt.immunePoisonDisease) {
                    log("  🍄 [主動作:種族] ${unit.name} → ${tgt.name}: ［胞子散布］(MP-4) → 対象は毒属性無効！")
                } else if (d1 + d2 == 12 || ach > res) {
                    tgt.upsertEffect(TimedEffect("race:fungi_spore", "胞子毒(継続D$dot)", unit.id, 3, isHarmful = true, attribute = "毒", dotDmg = dot, dotAttribute = "毒"))
                    log("  🍄 [主動作:種族] ${unit.name} → ${tgt.name}: ［胞子散布］(MP-4) 抵抗突破($ach>$res) → 3R 手番終了時に毒D${dot}点！")
                } else {
                    log("  🍄 [主動作:種族] ${unit.name} → ${tgt.name}: ［胞子散布］(MP-4) 抵抗消滅($res≥$ach)")
                }
                consumeMainAction(unit)
                return "OK"
            }
            "garuda_wind", "garuda_wind_10", "garuda_wind_30", "garuda_wind_50" -> {
                val tgt = target ?: return "対象を選択してください。"
                if (isExpertCombatMode) {
                    val dist = ExpertCombatRules.distanceMetersCeil(unit.expertX, unit.expertY, tgt.expertX, tgt.expertY)
                    if (dist > 30) return "射程2（30m）を超えています（現在 ${dist}m）。"
                }
                val (mpReq, k) = when (actionKey) {
                    "garuda_wind_50" -> 12 to 50
                    "garuda_wind_30" -> 8 to 30
                    "garuda_wind_10" -> 4 to 10
                    else -> when {
                        lv >= 11 && canAffordMpWithCrystal(unit, 12) -> 12 to 50
                        lv >= 6 && canAffordMpWithCrystal(unit, 8) -> 8 to 30
                        else -> 4 to 10
                    }
                }
                if (!spendMpWithCrystal(unit, mpReq)) return "MPが不足しています（必要:$mpReq）。"
                // OPB p.119：基準値は「冒険者レベル＋生命力ボーナス」（抵抗：精神抵抗／半減）
                val base = lv + unit.vitB
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "切り裂く風判定")
                    log("  🌪 [主動作:種族] ${unit.name} → ${tgt.name}: ［切り裂く風］(MP-$mpReq) 2d6=($d1,$d2) → 自動失敗！")
                    consumeMainAction(unit)
                    return "OK"
                }
                val ach = base + d1 + d2
                val res = resolveResistance(tgt, isMind = true)
                val resisted = (d1 + d2 != 12) && (res >= ach)
                val critUsed = if (resisted) 13 else 10
                val calc = calculator.calculate(k, critUsed, base, random)
                if (calc.isFumble) awardPcFumbleExp(unit, "切り裂く風威力")
                var dmg = if (calc.isFumble) 0 else calc.totalDamage
                if (resisted && dmg > 0) dmg = (dmg + 1) / 2
                dmg = applyMonsterElementalModifiers(tgt, dmg, "風", isMagic = true)
                val red = tgt.effects.sumOf { it.magicReduce } + (tgt.effects.sumOf { it.elementReduce["風"] ?: 0 })
                val finalDmg = absorbWithBarrier(tgt, (dmg - red).coerceAtLeast(0))
                val tp = tgt.primaryPart()
                tp.currentHp -= finalDmg
                val resLabel = if (resisted) "抵抗半減($res≥$ach)" else "抵抗突破($ach>$res)"
                log("  🌪 [主動作:種族] ${unit.name} → ${tgt.name}: ［切り裂く風］(MP-$mpReq/k$k) $resLabel → 風魔法D【$finalDmg 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                handlePostDamage(tgt, tp, unit)
                consumeMainAction(unit)
                return "OK"
            }

            "ysz_instant_scroll" -> {
                val tgt = target ?: return "対象を選択してください。"
                if (unit.instantScrollCount <= 0) return "★〈インスタントスクロール〉が残っていません。"
                unit.instantScrollCount -= 1
                val d = roll1d6()
                val ach = 2 * (d + 1)
                val res = resolveResistance(tgt, isMind = true)
                val resisted = res >= ach
                val calc = calculator.calculate(10, if (resisted) 13 else 10, ach / 2, random)
                var dmg = if (calc.isFumble) 0 else calc.totalDamage
                if (resisted && dmg > 0) dmg = (dmg + 1) / 2
                val tp = tgt.primaryPart()
                val finalDmg = (dmg - tgt.effects.sumOf { it.magicReduce }).coerceAtLeast(0)
                tp.currentHp -= finalDmg
                log("  📜⚡ [主動作:試作品] ${unit.name} → ${tgt.name}: ★〈インスタントスクロール〉発動！ 達成値=2×($d+1)【$ach】(${if (resisted) "抵抗半減" else "突破"}) → 純エネルギー魔法D【$finalDmg 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                handlePostDamage(tgt, tp, unit, appliedDamage = finalDmg)
                consumeMainAction(unit)
                return "OK"
            }
            "ysz_quick_jelly" -> {
                if (unit.quickChargeJellyCount <= 0) return "〈マナクイックチャージゼリー〉が残っていません。"
                unit.quickChargeJellyCount -= 1
                p.currentMp += 1
                log("  🍮 [主動作] ${unit.name} は〈マナクイックチャージゼリー〉を飲み干した！ 一時MP+1（現在MP:${p.currentMp} ／ 戦闘終了時に反動MP-2：ユーシズ p.105）")
                consumeMainAction(unit)
                return "OK"
            }
            "ysz_grace_water" -> {
                if (unit.graceWaterCount <= 0) return "★〈恩寵の水〉が残っていません。"
                unit.graceWaterCount -= 1
                unit.upsertEffect(TimedEffect("ysz:grace_water", "恩寵の水(抵抗+1)", unit.id, 60, vitResMod = 1, mndResMod = 1))
                log("  💧 [主動作:試作品] ${unit.name} は★〈恩寵の水〉を飲用！（10分間、生命・精神抵抗力判定+1）")
                consumeMainAction(unit)
                return "OK"
            }
            "ysz_slippery_spray" -> {
                val tgt = target ?: return "対象を選択してください。"
                if (unit.slipperySprayCount <= 0) return "★〈スリパリースプレー〉が残っていません。"
                unit.slipperySprayCount -= 1
                unit.effects.removeAll { it.label.contains("絡みつき") || it.label.contains("粘糸") || it.label.contains("捕獲") }
                val tp = tgt.primaryPart()
                val evaCheck = if (!tgt.isAlly && useMonsterFixedValue) tp.evaFixed else tp.evaBase + roll2d6().let { it.first + it.second }
                if (evaCheck < 11) {
                    tgt.isProne = true
                    log("  💨 [主動作:試作品] ${unit.name} → ${tgt.name}: ★〈スリパリースプレー〉噴霧！ バランス失敗($evaCheck < 11) → 転倒！（ユーシズ p.107）")
                } else {
                    log("  💨 [主動作:試作品] ${unit.name} → ${tgt.name}: ★〈スリパリースプレー〉噴霧！（自身の拘束解除 ／ 敵転倒回避:$evaCheck ≥ 11）")
                }
                consumeMainAction(unit)
                return "OK"
            }
            "alv_drain" -> {
                val tgt = target ?: return "対象を選択してください。"
                val maxUses = unit.mndB.coerceAtLeast(0)
                val curUses = unit.abilityUsesCount["alv_drain"] ?: 0
                if (curUses >= maxUses) return "［吸精］は1日に精神力ボーナス（${maxUses}）回までしか使用できません（OPB p.118）。"
                if (lv < 6) {
                    if (!areUnitsCoLocatedForCoverOrSupport(tgt, unit)) return "Lv5以下の［吸精］は接触（同エリア）の対象にのみ使用できます。"
                } else if (isExpertCombatMode) {
                    val dist = ExpertCombatRules.distanceMetersCeil(unit.expertX, unit.expertY, tgt.expertX, tgt.expertY)
                    if (dist > 10) return "Lv6以上の［吸精］の射程は1（10m）です（現在 ${dist}m）。"
                }
                val validCat = (tgt.category.contains("人族") || tgt.category.contains("蛮族")) && !tgt.race.contains("アルヴ")
                if (!validCat) {
                    return "［吸精］の対象はアルヴ以外の「分類：人族」または「分類：蛮族」に限られます（対象分類:${tgt.category}・OPB p.118）。"
                }
                val tp = tgt.parts.firstOrNull { !it.isDefeated && it.maxMp > 0 } ?: tgt.primaryPart()
                if (tp.maxMp <= 0) return "${tgt.name} はMPを持たないため［吸精］の対象にできません（OPB p.118）。"
                unit.abilityUsesCount["alv_drain"] = curUses + 1
                val rawAmt = (unit.mndB + unit.taint + if (lv >= 11) 2 else 0).coerceAtLeast(0)
                val drained = rawAmt.coerceAtMost(tp.currentMp.coerceAtLeast(0))
                tp.currentMp -= drained
                val beforeMp = p.currentMp
                p.currentMp = (p.currentMp + drained).coerceAtMost(p.maxMp)
                log("  🦇 [主動作:種族] ${unit.name} → ${tgt.name}: ［吸精］発動（抵抗:必中）！ 対象MPを確定で ${drained}点 減少（残MP ${tp.currentMp}/${tp.maxMp}）し、自身MP+${p.currentMp - beforeMp}回復（${p.currentMp}/${p.maxMp}）！")
                consumeMainAction(unit)
                return "OK"
            }
        }
        return "未対応の種族能力です。"
    }


    // =========================================================================
    // 騎獣・クリエイトゴーレム・フェロー展開 ＆ 専用アクション・1d6行動表エンジン
    // =========================================================================
    fun spawnLinkedMountForSheet(sheet: CharacterSheet, riderUnit: CombatUnit): CombatUnit? {
        val database = db ?: return null
        val mountMaster = database.loadMounts().firstOrNull { it.id == sheet.mountConfig.mountId } ?: return null
        val computed = MountRuleCalculator.compute(sheet, mountMaster, sheet.mountConfig)

        val wOpts = computed.parts.map { p ->
            CombatWeaponOption(
                name = p.attackMethod,
                category = "騎獣(${computed.categoryJa})",
                usage = "騎獣",
                hitBase = p.hitBase,
                k = 0,
                crit = (10 + p.critMod).coerceAtLeast(8),
                db = p.dmgBonus,
                attackKind = "melee",
                range = 0,
                isMagical = mountMaster.subCategory != "Animal",
                isBladed = p.attackMethod.contains("牙") || p.attackMethod.contains("爪") || p.attackMethod.contains("角") || p.attackMethod.contains("ハサミ"),
                skillKey = "lvRid"
            )
        }
        val uParts = computed.parts.mapIndexed { idx, p ->
            UnitPart(
                name = p.partName,
                attackMethod = p.attackMethod,
                hitBase = p.hitBase,
                hitFixed = p.hitBase + 7,
                damageExpr = "2d+${p.dmgBonus}",
                evaBase = p.evaBase,
                evaFixed = p.evaBase + 7,
                defPoint = p.defPoint,
                maxHp = p.maxHp.coerceAtLeast(1),
                currentHp = p.maxHp.coerceAtLeast(1),
                maxMp = p.maxMp.coerceAtLeast(0),
                currentMp = p.maxMp.coerceAtLeast(0),
                isCore = idx == 0
            )
        }.toMutableList()

        val unlockedSpecials = computed.specials.filter { it.unlocked && !it.name.contains("信頼") }.map { it.name }
        if (computed.isEligibleLevel && sheet.mountConfig.defaultMounted) {
            riderUnit.isMounted = true
            if (unlockedSpecials.any { it.contains("飛行") || it.contains("飛翔") }) {
                riderUnit.upsertEffect(TimedEffect("mount:flight_bonus", "飛行騎乗(近接命回+1)", riderUnit.id, 999))
            }
        }
        val isMagitech = mountMaster.subCategory == "Magitech"
        val mountUnit = CombatUnit(
            id = "mount_${sheet.id}_${units.size}",
            sheetId = sheet.id,
            isAlly = true,
            name = "🐎${computed.displayName}(${sheet.characterName})",
            level = computed.effectiveLevel,
            area = riderUnit.area,
            category = computed.categoryJa,
            race = "騎獣:${mountMaster.name}",
            intelligence = mountMaster.intelligence,
            perception = mountMaster.perception,
            initiativeBase = 0,
            knowledgeBase = 0,
            canReadWeakness = false,
            vitResBase = computed.vitResBase,
            mndResBase = computed.mndResBase,
            weaponName = wOpts.first().name,
            weaponCategory = wOpts.first().category,
            weaponDb = wOpts.first().db,
            weaponOptions = wOpts,
            immunePoisonDisease = isMagitech || unlockedSpecials.any { it.contains("病気無効") },
            immuneMindEffect = isMagitech,
            parts = uParts,
            companionType = "mount",
            ownerUnitId = riderUnit.id,
            maxTurnActionsBase = computed.maxActionsPerTurn,
            use2dFlatDamage = true,
            mountAutonomousWhenDismounted = computed.autonomousWhenDismounted,
            mountSpecialNames = unlockedSpecials
        )
        units.add(mountUnit)
        return mountUnit
    }

    fun spawnLinkedGolemForSheet(sheet: CharacterSheet, masterUnit: CombatUnit, isInstantSummon: Boolean): CombatUnit? {
        val database = db ?: return null
        val golems = database.searchMonsters(category = "ゴーレム", minLv = 0, maxLv = 25, includeDetails = true)
        val golemMon = golems.firstOrNull { it.id == sheet.golemConfig.golemMonsterId } ?: return null
        val computedG = GolemRuleCatalog.compute(sheet, golemMon, sheet.golemConfig)
        return buildAndAddAlliedGolemUnit(masterUnit, computedG, isInstantSummon)
    }

    fun summonMidBattleGolem(caster: CombatUnit, isInstant: Boolean): CombatUnit? {
        val database = db ?: return null
        val maxLv = if (isInstant) minOf(caster.skillLv("lvCon"), caster.skillLv("lvSor")) else caster.skillLv("lvCon")
        if (maxLv < 2) {
            log("  ⚠ ${caster.name}: 作成可能なゴーレムの技能レベルに達していません。")
            return null
        }
        // 既存の使役ゴーレムがいれば置換（1術者1体原則）
        units.filter { it.companionType == "golem" && it.ownerUnitId == caster.id && it.isActiveOnField() }.forEach { old ->
            old.excludedFromField = true
            log("  ※ 旧ゴーレム ${old.name} の使役を解除して再構築します。")
        }
        val golems = database.searchMonsters(category = "ゴーレム", minLv = 0, maxLv = maxLv, includeDetails = true)
            .filter { g -> g.abilities.none { it.name.contains("水中専用") } }
        val picked = golems.maxByOrNull { it.level } ?: return null
        val dummySheet = CharacterSheet(
            id = caster.sheetId,
            characterName = caster.name,
            skills = caster.skillLevels,
            golemConfig = com.example.sw25floating.character.CharacterGolemConfig(
                enabled = true,
                golemMonsterId = picked.id,
                useSuperiorMaterial = false
            )
        )
        val computedG = GolemRuleCatalog.compute(dummySheet, picked, dummySheet.golemConfig)
        val spawned = buildAndAddAlliedGolemUnit(caster, computedG, isInstant)
        val durNote = if (isInstant) "効果時間:6ラウンド" else "効果時間:1日"
        log("  🗿✨ ${caster.name} がLv.${picked.level}【${picked.name}】を戦場（${areaDisplayName(caster.area)}）へ召喚した！（$durNote）")
        return spawned
    }

    private fun buildAndAddAlliedGolemUnit(
        masterUnit: CombatUnit,
        computedG: com.example.sw25floating.character.ComputedGolemStats,
        isInstantSummon: Boolean
    ): CombatUnit {
        val gMon = computedG.monster
        val wOpts = computedG.parts.map { p ->
            CombatWeaponOption(
                name = "${p.partName}:${p.attackMethod}",
                category = "ゴーレム",
                usage = "1H",
                hitBase = p.hitBase,
                k = 0,
                crit = 13,
                db = p.dmgBonus,
                attackKind = "melee",
                range = 0,
                isMagical = true,
                isBladed = p.attackMethod.contains("牙") || p.attackMethod.contains("爪") || p.attackMethod.contains("嘴"),
                skillKey = "lvCon"
            )
        }
        val uParts = computedG.parts.map { p ->
            UnitPart(
                name = p.partName,
                attackMethod = p.attackMethod,
                hitBase = p.hitBase,
                hitFixed = p.hitBase + 7,
                damageExpr = "2d+${p.dmgBonus}",
                evaBase = p.evaBase,
                evaFixed = p.evaBase + 7,
                defPoint = p.defPoint,
                maxHp = p.maxHp.coerceAtLeast(1),
                currentHp = p.maxHp.coerceAtLeast(1),
                maxMp = 0,
                currentMp = 0,
                isCore = p.isCore
            )
        }.toMutableList()

        val feats = mutableSetOf<String>()
        if (computedG.hasCover) feats.add(if (computedG.coverMaxCount >= 3) "かばうⅡ" else "かばうⅠ")
        if (computedG.hasFootwork) feats.add("影走り") // 乱戦離脱相当の足さばき

        val golemUnit = CombatUnit(
            id = "golem_${masterUnit.id}_${units.size}",
            sheetId = masterUnit.sheetId,
            isAlly = true,
            name = "🗿${computedG.displayName}(${masterUnit.name})",
            level = gMon.level,
            area = if (phase == CombatPhase.SETUP) BasicArea.FRONTLINE else masterUnit.area,
            category = "ゴーレム",
            race = "ゴーレム:${gMon.name}",
            intelligence = "命令を聞く",
            perception = "魔法",
            initiativeBase = gMon.initiative ?: 9,
            knowledgeBase = 0,
            canReadWeakness = false,
            vitResBase = computedG.vitResBase,
            mndResBase = computedG.mndResBase,
            weaponName = wOpts.first().name,
            weaponCategory = "ゴーレム",
            weaponDb = wOpts.first().db,
            weaponOptions = wOpts,
            learnedFeats = feats,
            hasTargeting = computedG.hasBreathControl,
            hasCoverFeat = computedG.hasCover,
            immuneBladedCrit = gMon.abilities.any { it.description.contains("クリティカルを受け") },
            immuneMindEffect = true,
            immunePoisonDisease = true,
            parts = uParts,
            rawAbilities = gMon.abilities,
            coverMaxCount = computedG.coverMaxCount.coerceAtLeast(1),
            companionType = "golem",
            ownerUnitId = masterUnit.id,
            summonRemainingRounds = if (isInstantSummon) 6 else 999,
            maxTurnActionsBase = uParts.size.coerceAtLeast(1),
            use2dFlatDamage = true,
            golemAllOutDmgBonus = computedG.allOutDmgBonus,
            golemChargeDmgBonus = computedG.chargeDmgBonus,
            golemTailSwing = computedG.hasTailSwing,
            golemBreaths = computedG.breathSpecs
        )
        if (computedG.magicReduce > 0) {
            golemUnit.upsertEffect(
                TimedEffect("golem:onyx", "縞瑪瑙(被魔法D-${computedG.magicReduce})", golemUnit.id, 999, magicReduce = computedG.magicReduce)
            )
        }
        units.add(golemUnit)
        return golemUnit
    }

    /**
     * メイガスアーツ p.77 / p.88 操霊魔法【クリエイト・アンデッド】＆深智魔法【インスタント・アンデッド】連動味方ユニット生成
     */
    fun spawnLinkedUndeadForSheet(sheet: CharacterSheet, masterUnit: CombatUnit, isInstantSummon: Boolean): CombatUnit? {
        val database = db ?: return null
        val undeads = database.searchMonsters(category = "アンデッド", minLv = 0, maxLv = 25, includeDetails = true)
        val uMon = undeads.firstOrNull { it.id == sheet.undeadConfig.undeadMonsterId } ?: return null
        val customLabel = sheet.undeadConfig.customName.trim().ifBlank { uMon.name }
        return buildAndAddAlliedUndeadUnit(masterUnit, uMon, customLabel, isInstantSummon)
    }

    fun summonMidBattleUndead(caster: CombatUnit, isInstant: Boolean): CombatUnit? {
        val database = db ?: return null
        val effSpellLv = if (isInstant) minOf(caster.skillLv("lvCon"), caster.skillLv("lvSor")) else caster.skillLv("lvCon")
        val eligibleSpec = com.example.sw25floating.character.UndeadRuleCatalog.UNDEAD_SPECS
            .filter { it.reqConjurerLv <= effSpellLv }
            .maxByOrNull { it.reqConjurerLv }
        if (eligibleSpec == null) {
            log("  ⚠ ${caster.name}: 作製可能なアンデッドの技能レベル（Lv3以上）に達していません。")
            return null
        }
        units.filter { it.companionType == "undead" && it.ownerUnitId == caster.id && it.isActiveOnField() }.forEach { old ->
            old.excludedFromField = true
            log("  ※ 旧アンデッド ${old.name} の使役を解除して再召喚します。")
        }
        val undeads = database.searchMonsters(category = "アンデッド", minLv = 0, maxLv = 25, includeDetails = true)
        val uMon = undeads.firstOrNull { it.id == eligibleSpec.monsterId || it.name == eligibleSpec.undeadName } ?: return null
        val spawned = buildAndAddAlliedUndeadUnit(caster, uMon, uMon.name, isInstant)
        val durNote = if (isInstant) "効果時間:6ラウンド" else "使役持続"
        log("  💀✨ ${caster.name} がLv.${uMon.level}【${uMon.name}】を戦場（${areaDisplayName(caster.area)}）へ召喚・使役した！（$durNote）")
        return spawned
    }

    private fun buildAndAddAlliedUndeadUnit(
        masterUnit: CombatUnit,
        uMon: MasterMonster,
        displayName: String,
        isInstantSummon: Boolean
    ): CombatUnit {
        val rawParts = uMon.parts.ifEmpty {
            listOf(
                com.example.sw25floating.data.MasterMonsterPart(
                    name = "全身", attack = "武器", hitBase = uMon.level + 2, hitFixed = uMon.level + 9,
                    dmg = "2d+${uMon.level + 1}", evaBase = uMon.level + 1, evaFixed = uMon.level + 8,
                    def = uMon.level, hp = 15 + uMon.level * 4, mp = 0, isCore = true, partCount = 1
                )
            )
        }
        val uParts = mutableListOf<UnitPart>()
        val wOpts = mutableListOf<CombatWeaponOption>()
        for (mp in rawParts) {
            val cnt = mp.partCount.coerceAtLeast(1)
            val dmgFlat = Regex("2d([+-]\\d+)?", RegexOption.IGNORE_CASE)
                .find(mp.dmg ?: "2d")?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val isRanged = uMon.name.contains("アーチャー") || mp.attack.contains("射撃") || mp.attack.contains("弓")
            for (idx in 1..cnt) {
                val pName = if (cnt > 1) "${mp.name}$idx" else mp.name
                val hb = mp.hitBase ?: (uMon.level + 2)
                val eb = mp.evaBase ?: (uMon.level + 1)
                val mHp = (mp.hp ?: 18).coerceAtLeast(1)
                uParts.add(
                    UnitPart(
                        name = pName,
                        attackMethod = mp.attack.ifBlank { "武器" },
                        hitBase = hb,
                        hitFixed = mp.hitFixed ?: (hb + 7),
                        damageExpr = mp.dmg ?: "2d+$dmgFlat",
                        evaBase = eb,
                        evaFixed = mp.evaFixed ?: (eb + 7),
                        defPoint = mp.def,
                        maxHp = mHp,
                        currentHp = mHp,
                        maxMp = mp.mp,
                        currentMp = mp.mp,
                        isCore = mp.isCore || rawParts.size == 1
                    )
                )
                wOpts.add(
                    CombatWeaponOption(
                        name = "$pName:${mp.attack.ifBlank { "武器" }}",
                        category = "アンデッド",
                        usage = if (isRanged) "2H" else "1H",
                        hitBase = hb,
                        k = 0,
                        crit = 13,
                        db = dmgFlat,
                        attackKind = if (isRanged) "ranged" else "melee",
                        range = if (isRanged) 2 else 0,
                        isMagical = uMon.level >= 7,
                        isBladed = true,
                        skillKey = "lvCon"
                    )
                )
            }
        }
        val isArcher = uMon.name.contains("アーチャー")
        val undeadUnit = CombatUnit(
            id = "undead_${masterUnit.id}_${units.size}",
            sheetId = masterUnit.sheetId,
            isAlly = true,
            name = "💀$displayName(${masterUnit.name})",
            level = uMon.level,
            area = if (phase == CombatPhase.SETUP) {
                if (isArcher) BasicArea.ALLY_BACK else BasicArea.FRONTLINE
            } else masterUnit.area,
            category = "アンデッド",
            race = "アンデッド:${uMon.name}",
            intelligence = "命令を聞く",
            perception = "魔法",
            initiativeBase = uMon.initiative ?: 8,
            knowledgeBase = 0,
            canReadWeakness = false,
            vitResBase = uMon.vitResBase ?: (uMon.level + 2),
            mndResBase = uMon.mndResBase ?: (uMon.level + 2),
            weaponName = wOpts.first().name,
            weaponCategory = "アンデッド",
            weaponDb = wOpts.first().db,
            attackKind = wOpts.first().attackKind,
            weaponRange = wOpts.first().range,
            weaponOptions = wOpts,
            hasTargeting = isArcher,
            immuneMindEffect = true,
            immunePoisonDisease = true,
            parts = uParts,
            rawAbilities = uMon.abilities,
            companionType = "undead",
            ownerUnitId = masterUnit.id,
            summonRemainingRounds = if (isInstantSummon) 6 else 999,
            maxTurnActionsBase = uParts.size.coerceAtLeast(1),
            use2dFlatDamage = true
        )
        units.add(undeadUnit)
        return undeadUnit
    }

    fun addFellowUnit(fellow: FellowProfile): CombatUnit {
        val u = CombatUnit(
            id = "fellow_${fellow.id}_${units.size}",
            isAlly = true,
            name = "🤝${fellow.name}",
            level = fellow.level,
            area = if (fellow.preferFrontline) BasicArea.FRONTLINE else BasicArea.ALLY_BACK,
            category = "フェロー",
            race = fellow.race,
            initiativeBase = 0,
            knowledgeBase = 0,
            canReadWeakness = false,
            parts = mutableListOf(
                UnitPart("フェロー", "1d6行動表", 0, 7, null, 0, 7, 0, 1, 1, 0, 0, true)
            ),
            companionType = "fellow",
            fellowProfile = fellow
        )
        units.add(u)
        return u
    }

    /**
     * 騎獣・ゴーレム固有の特殊能力一覧（ブレス・テイルスイング・渾身攻撃・甲羅ガード・レーザーガン等）
     */
    fun availableCompanionSpecialActions(unit: CombatUnit): List<CompanionSpecialAction> {
        val out = mutableListOf<CompanionSpecialAction>()
        if (unit.companionType == "golem") {
            if (unit.golemAllOutDmgBonus > 0) {
                out.add(
                    CompanionSpecialAction(
                        "golem_allout",
                        "💥 [宣言:強化品] 《渾身攻撃》セット（次の打撃点+${unit.golemAllOutDmgBonus}・回避-3）",
                        isMainAction = false
                    )
                )
            }
            if (unit.golemChargeDmgBonus > 0 && unit.movedThisTurn == MoveType.NORMAL) {
                out.add(
                    CompanionSpecialAction(
                        "golem_charge",
                        "🦌 [宣言:強化品] ▶チャージ（通常移動攻撃：打撃点+${unit.golemChargeDmgBonus}）",
                        isMainAction = false
                    )
                )
            }
            if (unit.golemTailSwing && !unit.abilityCooldowns.containsKey("tail_swing")) {
                out.add(
                    CompanionSpecialAction(
                        "tail_swing",
                        "🌀 [主動作:強化品] ▶テイルスイング（同乱戦内の敵最大5体をなぎ払う／連続手番不可）",
                        isMainAction = true
                    )
                )
            }
            for (b in unit.golemBreaths) {
                if (unit.abilityCooldowns.containsKey("golem_breath")) continue
                val bTitle = when (b.breathType) {
                    "fire" -> "🔥 [主動作:強化品] ▶火炎のブレス（敵エリア最大5体に 2d+${b.breathBaseBonus} 炎魔法D）"
                    "lightning" -> "⚡ [主動作:強化品] ▶電光（敵単体に 2d+${b.breathBaseBonus} 雷魔法D）"
                    else -> "❄️ [主動作:強化品] ▶氷雪のブレス（敵エリア最大5体に 2d+${b.breathBaseBonus} 水・氷魔法D）"
                }
                out.add(
                    CompanionSpecialAction(
                        key = "golem_breath:${b.breathType}:${b.breathBaseBonus}",
                        label = bTitle,
                        needsEnemyTarget = b.breathType == "lightning",
                        needsAreaTarget = b.breathType != "lightning",
                        isMainAction = true
                    )
                )
            }
            if (unit.race.contains("グラナイトシェル")) {
                out.add(CompanionSpecialAction("shell_guard", "🐢 [主動作] ▶甲羅ガード（1R 防護点+10）", isMainAction = true))
            }
        } else if (unit.companionType == "mount") {
            for (sp in unit.mountSpecialNames) {
                when {
                    sp.contains("テイルスイング") && !unit.abilityCooldowns.containsKey("tail_swing") -> {
                        out.add(CompanionSpecialAction("tail_swing", "🌀 [主動作:騎獣] ○テイルスイング（乱戦内の敵全員に打撃ダメージ）", isMainAction = true))
                    }
                    sp.contains("炎のブレス") && !unit.abilityCooldowns.containsKey("mount_breath") -> {
                        out.add(CompanionSpecialAction("mount_breath:炎", "🔥 [主動作:騎獣] ▶炎のブレス（MP5 / 敵単体〜範囲に炎魔法D）", needsEnemyTarget = true, isMainAction = true))
                    }
                    sp.contains("酸のブレス") && !unit.abilityCooldowns.containsKey("mount_breath") -> {
                        out.add(CompanionSpecialAction("mount_breath:土", "🧪 [主動作:騎獣] ▶酸のブレス（MP5 / 敵単体に土・酸魔法D）", needsEnemyTarget = true, isMainAction = true))
                    }
                    sp.contains("レーザーガン") -> {
                        out.add(CompanionSpecialAction("mount_laser", "🔫 [主動作:騎獣] ▶レーザーガン（射撃 純エネルギー魔法D）", needsEnemyTarget = true, isMainAction = true))
                    }
                    sp.contains("疾風") -> {
                        out.add(CompanionSpecialAction("mount_gale", "💨 [補助:騎獣] ○疾風（1R 自身の回避力+2）", isMainAction = false))
                    }
                }
            }
        }
        return out
    }

    fun executeCompanionSpecialAction(
        unit: CombatUnit,
        actionKey: String,
        targetEnemy: CombatUnit? = null,
        targetArea: BasicArea? = null
    ): String {
        when {
            actionKey == "golem_allout" -> {
                unit.upsertEffect(
                    TimedEffect("golem:allout", "渾身攻撃(D+${unit.golemAllOutDmgBonus}/回-3)", unit.id, 1, physDmgMod = unit.golemAllOutDmgBonus, evaMod = -3, oneShotOffense = true)
                )
                log("  💥 ${unit.name}: 《渾身攻撃》宣言！（次の攻撃の打撃点+${unit.golemAllOutDmgBonus}・回避-3）")
                return "OK"
            }
            actionKey == "golem_charge" -> {
                unit.upsertEffect(
                    TimedEffect("golem:charge", "チャージ(D+${unit.golemChargeDmgBonus})", unit.id, 1, physDmgMod = unit.golemChargeDmgBonus, oneShotOffense = true)
                )
                log("  🦌 ${unit.name}: ▶チャージ宣言！（次の近接打撃点+${unit.golemChargeDmgBonus}）")
                return "OK"
            }
            actionKey == "mount_gale" -> {
                unit.upsertEffect(TimedEffect("mount:gale", "疾風(回避+2)", unit.id, 1, evaMod = 2))
                log("  💨 ${unit.name}: ［○疾風］発動！（1R 回避力+2）")
                return "OK"
            }
        }

        if (unit.remainingMainActions <= 0) return "主動作が残っていません。"

        when {
            actionKey == "shell_guard" -> {
                unit.upsertEffect(TimedEffect("golem:shell", "甲羅ガード(防護+10)", unit.id, 1, defMod = 10))
                log("  🐢 ${unit.name}: ▶甲羅ガード！（1R 防護点+10）")
                consumeMainAction(unit)
                return "OK"
            }
            actionKey == "tail_swing" -> {
                val foes = activeEnemies().filter { areUnitsCoLocatedForCoverOrSupport(it, unit) }.take(5)
                if (foes.isEmpty()) return "同じ乱戦エリアに敵がいません。"
                unit.abilityCooldowns["tail_swing"] = 2
                val w = unit.currentWeapon()
                log("  🌀 ${unit.name}: ▶テイルスイング！（乱戦内の敵${foes.size}体をなぎ払う）")
                for (f in foes) {
                    performWeaponAttack(unit, f, 0, consumeTurnAction = false)
                }
                consumeMainAction(unit)
                return "OK"
            }
            actionKey.startsWith("golem_breath:") -> {
                val segs = actionKey.split(":")
                val bType = segs.getOrNull(1) ?: "fire"
                val flat = segs.getOrNull(2)?.toIntOrNull() ?: 6
                val elem = when (bType) { "fire" -> "炎"; "lightning" -> "雷"; else -> "水・氷" }
                val baseAch = unit.level + 2
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "ゴーレムブレス判定")
                    log("  💥 ${unit.name}: ブレス判定 2d6=($d1,$d2) → 1ゾロ自動失敗！")
                    unit.abilityCooldowns["golem_breath"] = 2
                    consumeMainAction(unit)
                    return "OK"
                }
                val ach = baseAch + d1 + d2
                val targets = if (bType == "lightning") {
                    listOfNotNull(targetEnemy ?: activeEnemies().firstOrNull())
                } else {
                    val area = targetArea ?: activeEnemies().firstOrNull()?.area ?: BasicArea.FRONTLINE
                    activeEnemies().filter { it.area == area }.take(5)
                }
                if (targets.isEmpty()) return "対象にできる敵がいません。"
                unit.abilityCooldowns["golem_breath"] = 2
                val (r1, r2) = roll2d6()
                val rawBreath = r1 + r2 + flat
                log("  🔥 ${unit.name}: ブレス放射！(達成値$ach / 威力2d+$flat=($r1,$r2)+$flat=$rawBreath [$elem])")
                for (t in targets) {
                    val res = resolveResistance(t, isMind = false)
                    val half = (d1 + d2 != 12) && res >= ach
                    var dmg = if (half) ceil(rawBreath / 2.0).toInt() else rawBreath
                    dmg = applyMonsterElementalModifiers(t, dmg, elem, isMagic = true)
                    val red = t.effects.sumOf { it.magicReduce } + (t.effects.sumOf { it.elementReduce[elem] ?: 0 })
                    val app = absorbWithBarrier(t, (dmg - red).coerceAtLeast(0))
                    val tp = t.primaryPart()
                    tp.currentHp -= app
                    log("    → ${t.name}: ${if (half) "抵抗半減($res)" else "抵抗突破($res)"} → ${elem}魔法D【$app 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                    handlePostDamage(t, tp, unit)
                }
                consumeMainAction(unit)
                return "OK"
            }
            actionKey.startsWith("mount_breath:") || actionKey == "mount_laser" -> {
                val tgt = targetEnemy ?: activeEnemies().firstOrNull() ?: return "対象の敵がいません。"
                val isLaser = actionKey == "mount_laser"
                val elem = if (isLaser) "純エネルギー" else actionKey.substringAfter(":")
                if (!isLaser && unit.primaryPart().currentMp >= 5) {
                    unit.primaryPart().currentMp -= 5
                }
                if (!isLaser) unit.abilityCooldowns["mount_breath"] = 2
                val baseAch = unit.level + 2
                val (d1, d2) = roll2d6()
                if (d1 + d2 == 2) {
                    awardPcFumbleExp(unit, "騎獣特殊攻撃")
                    log("  🐎 ${unit.name}: 特殊攻撃 2d6=($d1,$d2) → 自動失敗！")
                    consumeMainAction(unit)
                    return "OK"
                }
                val ach = baseAch + d1 + d2
                val res = resolveResistance(tgt, isMind = isLaser)
                val half = (d1 + d2 != 12) && res >= ach
                val (r1, r2) = roll2d6()
                val raw = r1 + r2 + unit.level + 2
                var dmg = if (half) ceil(raw / 2.0).toInt() else raw
                dmg = applyMonsterElementalModifiers(tgt, dmg, elem, isMagic = true)
                val app = absorbWithBarrier(tgt, (dmg - tgt.effects.sumOf { it.magicReduce }).coerceAtLeast(0))
                val tp = tgt.primaryPart()
                tp.currentHp -= app
                log("  🐎 ${unit.name} → ${tgt.name}: ${if (isLaser) "▶レーザーガン" else "▶${elem}のブレス"} 達成値$ach → ${elem}魔法D【$app 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                handlePostDamage(tgt, tp, unit)
                consumeMainAction(unit)
                return "OK"
            }
        }
        return "未対応の従者能力です。"
    }

    /**
     * フェロー1d6ロール＆選択アクション実行（ルールブックⅠ p.260-262 準拠）
     */
    fun rollFellowRow(fellowUnit: CombatUnit): Pair<Int, FellowActionRow>? {
        val fp = fellowUnit.fellowProfile ?: return null
        val d6 = roll1d6()
        return d6 to fp.rowFor1d6(d6)
    }

    fun executeFellowAction(
        fellowUnit: CombatUnit,
        d6: Int,
        row: FellowActionRow,
        option: FellowActionOption,
        target: CombatUnit? = null
    ): String {
        val lineStr = if (option.dialogue.isNotBlank()) " ${option.dialogue}" else ""
        log("🤝 [フェロー1d6=$d6(${row.rollRange}欄)] ${fellowUnit.name}: 【${option.title}】$lineStr")

        when (option.actionKind) {
            "phys_melee", "phys_ranged" -> {
                val isMelee = option.actionKind == "phys_melee"
                val foe = target ?: activeEnemies().firstOrNull { !isMelee || it.area == fellowUnit.area }
                    ?: activeEnemies().firstOrNull()
                if (foe == null) {
                    log("  → 攻撃対象の敵がいません。")
                } else {
                    if (isMelee && fellowUnit.area != foe.area) fellowUnit.area = foe.area
                    val tp = pickTargetablePart(foe, 0, isMelee)
                    val evaMod = foe.totalEvaMod(isMelee, tp)
                    val evaVal = if (!foe.isAlly && useMonsterFixedValue) tp.evaFixed + evaMod
                    else tp.evaBase + evaMod + roll2d6().let { it.first + it.second }
                    if (option.achieveVal > evaVal) {
                        val raw = if (option.fixedVal > 0) {
                            option.fixedVal
                        } else {
                            val calc = calculator.calculate(option.k, option.crit.coerceAtLeast(8), option.bonusVal, random)
                            if (calc.isFumble) 0 else calc.totalDamage
                        }
                        val def = tp.defPoint + foe.totalDefMod()
                        val app = absorbWithBarrier(foe, (raw - def - foe.effects.sumOf { it.physReduce }).coerceAtLeast(0))
                        tp.currentHp -= app
                        log("  → ${foe.name}(${tp.name}): 達成値${option.achieveVal} vs 回避$evaVal 【命中！】 → 物理D【$app 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                        handlePostDamage(foe, tp, fellowUnit)
                    } else {
                        log("  → ${foe.name}(${tp.name}): 達成値${option.achieveVal} vs 回避$evaVal → 回避された")
                    }
                }
            }
            "mag_attack_single", "mag_attack_area" -> {
                val isArea = option.actionKind == "mag_attack_area"
                val foes = if (isArea) {
                    val area = target?.area ?: activeEnemies().firstOrNull()?.area ?: BasicArea.FRONTLINE
                    activeEnemies().filter { it.area == area }.take(5)
                } else {
                    listOfNotNull(target ?: activeEnemies().firstOrNull())
                }
                for (foe in foes) {
                    val useVit = option.resistType.startsWith("vit")
                    val resVal = resolveResistance(foe, isMind = !useVit)
                    val resisted = resVal >= option.achieveVal
                    if (resisted && option.resistType.endsWith("neg")) {
                        log("  → ${foe.name}: 抵抗消滅($resVal ≥ ${option.achieveVal})")
                        continue
                    }
                    val crit = if (resisted) 13 else option.crit.coerceAtLeast(8)
                    val calc = calculator.calculate(option.k, crit, option.bonusVal, random)
                    var dmg = if (calc.isFumble) 0 else calc.totalDamage
                    if (resisted && dmg > 0) dmg = ceil(dmg / 2.0).toInt()
                    val elem = option.element.ifBlank { "純エネルギー" }
                    dmg = applyMonsterElementalModifiers(foe, dmg, elem, isMagic = true)
                    val red = foe.effects.sumOf { it.magicReduce }
                    val app = absorbWithBarrier(foe, (dmg - red).coerceAtLeast(0))
                    val tp = foe.primaryPart()
                    tp.currentHp -= app
                    log("  → ${foe.name}: ${if (resisted) "抵抗半減($resVal)" else "抵抗突破($resVal)"} → ${elem}魔法D【$app 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                    handlePostDamage(foe, tp, fellowUnit)
                }
            }
            "heal_single", "heal_area" -> {
                val isArea = option.actionKind == "heal_area"
                val healPool = activeAllies().sortedBy { it.primaryPart().currentHp.toDouble() / it.primaryPart().maxHp.coerceAtLeast(1) }
                val targets = if (isArea) healPool else listOfNotNull(target ?: healPool.firstOrNull())
                for (al in targets) {
                    val p = al.primaryPart()
                    val heal = if (option.fixedVal > 0) {
                        option.fixedVal
                    } else {
                        val calc = calculator.calculate(option.k, 13, option.bonusVal, random)
                        if (calc.isFumble) 0 else calc.totalDamage
                    }
                    val before = p.currentHp
                    p.currentHp = (p.currentHp + heal).coerceAtMost(p.maxHp)
                    log("  💚 → ${al.name}: HP回復 +$heal ($before→${p.currentHp}/${p.maxHp})")
                }
            }
            "buff_party" -> {
                val targets = activeAllies()
                for (al in targets) {
                    when (option.buffKey) {
                        "field_protection" -> al.upsertEffect(TimedEffect("mag:Fプロテクション", "Fプロテクション(被D-1)", fellowUnit.id, 18, isMagic = true, physReduce = 1, magicReduce = 1))
                        "protection" -> al.upsertEffect(TimedEffect("mag:プロテクション", "プロテクション(被D-1)", fellowUnit.id, 18, isMagic = true, physReduce = 1, magicReduce = 1))
                        "enchant_weapon" -> al.upsertEffect(TimedEffect("mag:エンチャントW", "エンチャントW(物理D+1/魔法武器)", fellowUnit.id, 18, isMagic = true, physDmgMod = 1, weaponMagical = true))
                        "sacred_weapon" -> al.upsertEffect(TimedEffect("mag:セイクリッド・ウェポン", "セイクリッドW(命+1/D+2)", fellowUnit.id, 18, isMagic = true, hitMod = 1, physDmgMod = 2, weaponMagical = true))
                        "fanaticism" -> al.upsertEffect(TimedEffect("mag:ファナティシズム", "ファナティシズム(命+2/回-2)", fellowUnit.id, 18, isMagic = true, hitMod = 2, evaMod = -2))
                        "koho_attack" -> al.upsertEffect(TimedEffect("koho", "鼓咆:攻撃陣形(物理D+1)", fellowUnit.id, 1, physDmgMod = 1))
                        "koho_defense" -> al.upsertEffect(TimedEffect("koho", "鼓咆:堅陣(防護+1)", fellowUnit.id, 1, defMod = 1))
                        "barkmail" -> al.upsertEffect(TimedEffect("alc:バークメイル", "バークメイル(防護+1)", fellowUnit.id, 18, defMod = 1))
                        "morale" -> al.upsertEffect(TimedEffect("song:モラル", "呪歌:モラル(命中+1)", fellowUnit.id, 1, hitMod = 1))
                        else -> al.upsertEffect(TimedEffect("mag:ブレス", "フェロー鼓舞(命回D+1)", fellowUnit.id, 3, hitMod = 1, evaMod = 1, physDmgMod = 1))
                    }
                }
                log("  ✨ → 味方陣営(${targets.size}名)に支援効果【${option.title}】を付与！")
            }
            "debuff_enemy" -> {
                val foe = target ?: activeEnemies().firstOrNull()
                if (foe != null) {
                    val resVal = resolveResistance(foe, isMind = option.resistType.startsWith("mnd"))
                    if (option.achieveVal > resVal) {
                        foe.upsertEffect(TimedEffect("fellow:debuff", "フェロー牽制(回避-2)", fellowUnit.id, 1, isHarmful = true, evaMod = -2))
                        log("  → ${foe.name}: 抵抗突破(${option.achieveVal}>$resVal) → 1R 回避力-2！")
                    } else {
                        log("  → ${foe.name}: 抵抗消滅($resVal ≥ ${option.achieveVal})")
                    }
                }
            }
            "cover_ally" -> {
                val guardTarget = target ?: activeAllies()
                    .filter { it.area == fellowUnit.area }
                    .minByOrNull { it.primaryPart().currentHp }
                    ?: activeAllies().minByOrNull { it.primaryPart().currentHp }
                if (guardTarget != null) {
                    fellowUnit.area = guardTarget.area
                    guardTarget.upsertEffect(
                        TimedEffect("fellow:cover", "${fellowUnit.name}のかばう(1回被弾無効)", fellowUnit.id, 1)
                    )
                    log("  🛡 → ${fellowUnit.name} が ${guardTarget.name} を護衛！（次手番まで ${guardTarget.name} への物理攻撃1回をフェローが身代わりに無効化）")
                }
            }
        }
        fellowUnit.remainingMainActions = 0
        fellowUnit.hasActed = true
        checkCombatEnd()
        return "OK"
    }

    fun consumeMainAction(unit: CombatUnit) {
        unit.remainingMainActions -= 1
        if (unit.remainingMainActions <= 0) {
            unit.hasActed = true
        } else {
            log("  ⚡ ${unit.name}: 《ファストアクション》により、もう1回主動作を行えます！")
        }
    }

    fun finishCurrentUnitTurn() {
        val cur = activeUnit()
        if (cur != null) {
            // 手番終了時の継続ダメージ／再生処理・ジオマンサー相域発動
            for (ef in cur.effects.toList()) {
                if (ef.regenHp > 0 && !cur.isDefeated()) {
                    val p = cur.primaryPart()
                    p.currentHp = (p.currentHp + ef.regenHp).coerceAtMost(p.maxHp)
                    log("  💚 ${cur.name}: [${ef.label}]によりHP+${ef.regenHp}")
                }
                if (ef.dotDmg > 0 && !cur.isDefeated()) {
                    val p = cur.primaryPart()
                    p.currentHp -= ef.dotDmg
                    log("  ☠ ${cur.name}: [${ef.label}]によりダメージ${ef.dotDmg}点 (残HP ${p.currentHp}/${p.maxHp})")
                    handlePostDamage(cur, p)
                }
            }
            resolveEndOfTurnGeomancies(cur)
            if (cur.activeSummonedDemon != null && !cur.demonActedThisRound && !cur.isDefeated()) {
                executeSummonedDemonAutoTurn(cur)
            }
            cur.remainingMainActions = 0
            cur.hasActed = true
        }
        if (checkCombatEnd()) return

        val isAllySideTurn = (phase == CombatPhase.TURN_FIRST && allyFirst) ||
            (phase == CombatPhase.TURN_SECOND && !allyFirst)
        val remaining = if (isAllySideTurn) {
            activeAlliesWithFellows().filter { !it.hasActed }
        } else {
            activeEnemies().filter { !it.hasActed }
        }

        if (remaining.isNotEmpty()) {
            if (isAllySideTurn) selectActiveUnit(remaining.first()) else activeUnitId = remaining.first().id
            return
        }

        if (phase == CombatPhase.TURN_FIRST) {
            phase = CombatPhase.TURN_SECOND
            val nextSideIsAlly = !allyFirst
            val nextList = if (nextSideIsAlly) activeAlliesWithFellows() else activeEnemies()
            if (nextSideIsAlly) {
                log("--- PC陣営（後攻）の手番 ---")
                selectActiveUnit(nextList.firstOrNull())
            } else {
                activeUnitId = nextList.firstOrNull()?.id
                log("--- 敵陣営（後攻）の手番（「敵ターンを実行」を押してください） ---")
            }
        } else {
            beginRound(round + 1)
        }
    }

    /**
     * 敵陣営ターン自動解決（知能6段階AI＋特殊能力・魔法・多部位行動エンジンへ委譲）
     */
    fun runEnemyTurnAuto() {
        val todo = activeEnemies().filter { !it.hasActed }
        if (todo.isEmpty()) {
            finishCurrentUnitTurn()
            return
        }
        for (enemy in todo) {
            if (checkCombatEnd()) return
            selectActiveUnit(enemy)
            if (enemy.isActionLocked()) {
                enemy.hasActed = true
                continue
            }
            MonsterAiEngine.executeEnemyTurn(this, enemy)
            resolveEtTreasureEndOfTurnEffects(enemy)
            resolveEndOfTurnGeomancies(enemy)
            enemy.hasActed = true
        }
        finishCurrentUnitTurn()
    }

    private fun resolveEtTreasureEndOfTurnEffects(enemy: CombatUnit) {
        if (enemy.isDefeated() || checkCombatEnd()) return
        for ((idx, enh) in enemy.treasureEnhancements.withIndex()) {
            when (enh.kind) {
                EpicTreasuryCatalog.TreasureEnhanceKind.EXTRA_ATTACK -> {
                    val maxUses = when { enh.points >= 10 -> 3; enh.points >= 4 -> 2; else -> 1 }
                    val usedCount = enemy.abilityUsesCount["et_extra_atk_$idx"] ?: 0
                    if (usedCount < maxUses) {
                        val minDie = when { enh.points >= 7 -> 4; enh.points >= 2 -> 5; else -> 6 }
                        val d = roll1d6()
                        val meleeCandidates = activeAllies().filter { canWeaponReach(enemy, it) == null }
                        if (d >= minDie && meleeCandidates.isNotEmpty()) {
                            enemy.abilityUsesCount["et_extra_atk_$idx"] = usedCount + 1
                            val pick = meleeCandidates[random.nextInt(meleeCandidates.size)]
                            log("  💎⚔ [ETトレジャー強化：追加攻撃] ${enemy.name} の手番終了時1d=[$d]≧$minDie 発動！（残り${maxUses - usedCount - 1}回）→ ${pick.name} へ追撃！")
                            performWeaponAttack(enemy, pick, 0, consumeTurnAction = false)
                        } else if (meleeCandidates.isNotEmpty()) {
                            log("  💎 [ET追加攻撃判定] ${enemy.name}: 1d=[$d]（$minDie 以上で発動せず）")
                        }
                    }
                }
                EpicTreasuryCatalog.TreasureEnhanceKind.CURSE_WAVE -> {
                    val activeKey = "et_curse_wave_rem_$idx"
                    var rem = enemy.abilityCooldowns[activeKey] ?: -1
                    if (rem == -1 && "et_curse_started_$idx" !in enemy.treasureUsedFlags) {
                        enemy.treasureUsedFlags.add("et_curse_started_$idx")
                        rem = 6
                        enemy.abilityCooldowns[activeKey] = 6
                        log("  💎☠ [ETトレジャー強化：呪いの波動] ${enemy.name} が禍々しい呪いの波動を展開！（6ラウンド持続）")
                    }
                    if (rem > 0) {
                        val meleeCandidates = activeAllies().filter {
                            if (isExpertCombatMode) (enemy.skirmishAreaId != null && it.skirmishAreaId == enemy.skirmishAreaId) ||
                                ExpertCombatRules.unitDistanceCeil(enemy, it, expertSkirmishAreas) == 0
                            else it.area == enemy.area
                        }
                        if (meleeCandidates.isNotEmpty()) {
                            val victim = meleeCandidates[random.nextInt(meleeCandidates.size)]
                            val dmg = enh.kind.effectMagnitude(enh.points)
                            val vp = victim.primaryPart()
                            vp.currentHp -= dmg
                            log("  💎☠ [呪いの波動] ${victim.name} に必中呪い確定ダメージ【$dmg 点】！(残HP ${vp.currentHp}/${vp.maxHp})")
                            handlePostDamage(victim, vp, enemy)
                        }
                    }
                }
                else -> {}
            }
        }
    }

    fun checkCombatEnd(): Boolean {
        if (phase == CombatPhase.SETUP || phase == CombatPhase.FINISHED) return phase == CombatPhase.FINISHED
        if (activeEnemies().isEmpty()) {
            phase = CombatPhase.FINISHED
            log("========== 戦闘勝利！ ==========")
            rollSpoilsReport()
            return true
        }
        if (activeAllies().isEmpty()) {
            phase = CombatPhase.FINISHED
            log("========== PC陣営全滅… ==========")
            return true
        }
        return false
    }

    fun endCombatManually(reason: String) {
        phase = CombatPhase.FINISHED
        log("========== 戦闘終了（$reason） ==========")
        if (enemies().any { it.isDefeated() }) rollSpoilsReport()
    }

    private fun rollSpoilsReport() {
        log("--- 【5. 戦闘後処理：戦利品獲得】 ---")
        val treasureBonus = if (allies().any { it.hasFeat("トレジャーマスター") }) 2
        else if (allies().any { it.hasFeat("トレジャーハント") }) 1 else 0
        val sharpEyeBonus = if (allies().any { it.hasFeat("鋭い目") }) 1 else 0
        val spoilBonus = treasureBonus + sharpEyeBonus
        if (spoilBonus > 0) log("  ★ 戦利品出目ボーナス +$spoilBonus（トレジャーハント/鋭い目）適用！")

        val hasCrudeTake = allies().any { it.hasFeat("クルードテイク") }
        if (hasCrudeTake) {
            log("  🦅 OPB《クルードテイク》適用：戦利品獲得判定を2dではなく「1d×2」（2倍後に出目修正加算）で行います！")
        }
        val defeatedEnemies = enemies().filter { it.isDefeated() }
        var totalShards = 0
        for (e in defeatedEnemies) {
            totalShards += e.swordShards
            val rollDesc: String
            val baseDiceVal: Int
            if (hasCrudeTake) {
                val d = roll1d6()
                baseDiceVal = d * 2
                rollDesc = "1d[$d]×2=$baseDiceVal"
            } else {
                val (d1, d2) = roll2d6()
                baseDiceVal = d1 + d2
                rollDesc = "2d6=($d1,$d2)"
            }
            val sum = baseDiceVal + spoilBonus
            val autoItems = e.spoils.filter { it.rollRange.contains("自動") }.map { it.itemText }
            val rolledItem = e.spoils.firstOrNull { !it.rollRange.contains("自動") && matchesRollRange(it.rollRange, sum) }?.itemText ?: "なし"
            val autoStr = if (autoItems.isNotEmpty()) "自動:[${autoItems.joinToString(", ")}] / " else ""
            val bStr = if (spoilBonus > 0) "+$spoilBonus" else ""
            log("  ${e.name}: ${autoStr}$rollDesc$bStr=$sum → $rolledItem")
        }
        if (totalShards > 0) log("  獲得〈剣のかけら〉合計: ${totalShards}個")
        if (bonusExpFromFumble > 0) log("  1ゾロボーナス経験点: +${bonusExpFromFumble}点")
    }

    internal fun parseMonsterDmgExpr(expr: String): Pair<Int, String> {
        val clean = expr.replace(" ", "")
        val m = Regex("2d([+-]\\d+)?", RegexOption.IGNORE_CASE).find(clean)
        val bonus = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return Pair(bonus, clean)
    }

    internal fun calcWeaknessBonus(weakness: String, isMagic: Boolean, elem: String = "", doubled: Boolean = false): Int {
        val m = Regex("\\+(\\d+)").find(weakness) ?: return 0
        val baseV = m.groupValues[1].toIntOrNull() ?: 0
        val mult = if (doubled) 2 else 1
        val matched = when {
            !isMagic && weakness.contains("物理") -> true
            isMagic && weakness.contains("魔法") -> true
            elem.isNotEmpty() && weakness.contains(elem) -> true
            weakness.contains("炎") && elem.contains("炎") -> true
            weakness.contains("水・氷") && elem.contains("氷") -> true
            weakness.contains("風") && elem.contains("風") -> true
            weakness.contains("土") && elem.contains("土") -> true
            weakness.contains("雷") && elem.contains("雷") -> true
            weakness.contains("純エネルギー") && elem.contains("純エネルギー") -> true
            weakness.contains("衝撃") && elem.contains("衝撃") -> true
            weakness.contains("断空") && elem.contains("断空") -> true
            else -> false
        }
        return if (matched) baseV * mult else 0
    }

    private fun matchesRollRange(rangeStr: String, roll: Int): Boolean {
        val s = rangeStr.replace(" ", "").replace("~", "-").replace("〜", "-")
        val parts = s.split("-")
        return when {
            parts.size == 2 && parts[0].toIntOrNull() != null && parts[1].isBlank() -> roll >= parts[0].toInt()
            parts.size == 2 && parts[0].toIntOrNull() != null && parts[1].toIntOrNull() != null ->
                roll in parts[0].toInt()..parts[1].toInt()
            s.toIntOrNull() != null -> roll == s.toInt()
            else -> false
        }
    }

    fun formatBattlefieldText(): String {
        val sb = StringBuilder()
        val modeBadge = if (isExpertCombatMode) "[熟練ヘクスマップ(1マス=1m) / 遭遇${expertEncounterDistanceM}m]" else "[基本戦闘]"
        sb.append("【第${round}ラウンド】 ${phase.label} $modeBadge ")
        sb.append(if (useMonsterFixedValue) "[魔物:固定値]" else "[魔物:2d6]")
        if (earnedTreasurePoints > 0) sb.append(" [💎TP:${remainingTreasurePoints()}/${earnedTreasurePoints}]")
        sb.append("\n")
        if (isExpertCombatMode) {
            if (expertSkirmishAreas.isNotEmpty()) {
                for ((i, sk) in expertSkirmishAreas.withIndex()) {
                    val r = sk.radiusMeters(units)
                    val pts = sk.totalSkirmishParts(units)
                    sb.append("────────────────────\n")
                    sb.append("⚔ 乱戦エリア#${i + 1} 中心(${ExpertCombatRules.fmtCoord(sk.centerX)},${ExpertCombatRules.fmtCoord(sk.centerY)}) 半径${r}m [${pts}部位]\n")
                    for (u in sk.participants(units)) {
                        val mark = if (u.id == activeUnitId) "▶" else " "
                        val side = if (u.isAlly) "[味]" else "[敵]"
                        sb.append("$mark $side ${u.name}  ${u.hpSummary()}${u.statusFlags()}\n")
                    }
                }
            }
            sb.append("────────────────────\n")
            sb.append("📍 独立状態ユニット（2D座標）\n")
            val indep = units.filter { !it.excludedFromField && (it.skirmishAreaId == null || it.companionType == "fellow") }
            if (indep.isEmpty()) {
                sb.append("  （なし）\n")
            } else {
                for (u in indep) {
                    val mark = if (u.id == activeUnitId) "▶" else " "
                    val side = if (u.isAlly) "[味]" else "[敵]"
                    sb.append("$mark $side ${u.name} Hex(${u.hexQ},${u.hexR}) ${u.hpSummary()}${u.statusFlags()}\n")
                }
            }
            return sb.toString().trimEnd()
        }

        for (area in listOf(BasicArea.ENEMY_BACK, BasicArea.FRONTLINE, BasicArea.ALLY_BACK)) {
            val tag = if (isMeleeArea(area)) "★" else "・"
            sb.append("────────────────────\n")
            sb.append("$tag ${areaDisplayName(area)}\n")
            val inArea = units.filter { !it.excludedFromField && it.area == area }
            if (inArea.isEmpty()) {
                sb.append("  （なし）\n")
            } else {
                for (u in inArea) {
                    val mark = if (u.id == activeUnitId) "▶" else " "
                    val side = if (u.isAlly) "[味]" else "[敵]"
                    sb.append("$mark $side ${u.name}  ${u.hpSummary()}${u.statusFlags()}\n")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    // =========================================================================
    // モンストラスロア：デーモンルーラー【異界の門】魔神召喚・魔神行動表・送還判定（ML p.26〜46）
    // =========================================================================
    fun summonDemonViaGate(
        summoner: CombatUnit,
        demon: MonstrousLoreCatalog.SummonableDemonSpec,
        useCrystal: Boolean = true
    ): String {
        if (summoner.isActionLocked()) return "行動不能のため【異界の門】を使用できません。"
        val demLv = summoner.skillLv("lvDem")
        if (demLv <= 0) return "デーモンルーラー技能を習得していません。"
        if (summoner.movedThisTurn == MoveType.NORMAL || summoner.movedThisTurn == MoveType.FULL) {
            return "通常移動・全力移動を行った手番は魔神を召喚できません（制限移動が必要）。"
        }
        val mpCost = demon.summonMp
        if (!canAffordMpWithCrystal(summoner, mpCost, useCrystal)) {
            return "召喚に必要なMPが不足しています（必要MP:${mpCost} / 現在MP:${summoner.primaryPart().currentMp}）。"
        }
        val mpBefore = summoner.primaryPart().currentMp
        spendMpWithCrystal(summoner, mpCost, useCrystal)
        val directSpent = (mpBefore - summoner.primaryPart().currentMp).coerceAtLeast(0)

        if (summoner.movedThisTurn == MoveType.NONE) summoner.movedThisTurn = MoveType.LIMITED
        summoner.activeSummonedDemon = demon
        summoner.demonDirectMpSpent = directSpent
        summoner.demonActedThisRound = false
        summoner.demonDismissRetryCount = 0

        val vessel = MonstrousLoreCatalog.DOOR_IMP_VESSELS.firstOrNull { it.key == summoner.doorImpVesselKey }
        val vNote = if (vessel != null) "［封入具:${vessel.name}］" else ""
        log("🚪 【異界の門】${summoner.name}${vNote} は供物（${demon.summonOffering}）を捧げ、Lv.${demon.level} 魔神『${demon.name}』を召喚した！(消費MP:${mpCost})")
        consumeMainAction(summoner)
        return "OK"
    }

    fun cancelSummonedDemonAction(summoner: CombatUnit, d6: Int, row: MonstrousLoreCatalog.DemonActionRowSpec): String {
        val demon = summoner.activeSummonedDemon ?: return "召喚中の魔神がいません。"
        val cost = demon.cancelMp
        if (!canAffordMpWithCrystal(summoner, cost, true)) {
            return "行動キャンセルに必要なMP（${cost}点）が不足しています！"
        }
        spendMpWithCrystal(summoner, cost, true)
        summoner.demonActedThisRound = true
        log("⏹ [魔神キャンセル] ${summoner.name} は MP${cost}点を消費して『${demon.name}』の出目[${d6}]（${row.actionTitle}）を強制キャンセルした！（ML p.26）")
        return "OK"
    }

    fun executeSummonedDemonAutoTurn(summoner: CombatUnit) {
        val demon = summoner.activeSummonedDemon ?: return
        val rolls = if (summoner.demonBranchReady) {
            summoner.demonBranchReady = false
            listOf(roll1d6(), roll1d6())
        } else {
            listOf(roll1d6())
        }
        for (d6 in rolls) {
            if (checkCombatEnd()) break
            val row = demon.rowForRoll(d6)
            executeSummonedDemonRow(summoner, demon, d6, row, chosenTargets = emptyList())
        }
        summoner.demonActedThisRound = true
    }

    fun executeSummonedDemonRow(
        summoner: CombatUnit,
        demon: MonstrousLoreCatalog.SummonableDemonSpec,
        d6: Int,
        row: MonstrousLoreCatalog.DemonActionRowSpec,
        chosenTargets: List<CombatUnit> = emptyList()
    ) {
        summoner.demonActedThisRound = true
        val vessel = MonstrousLoreCatalog.DOOR_IMP_VESSELS.firstOrNull { it.key == summoner.doorImpVesselKey }
        val vesselAchMod = vessel?.demonAchieveMod ?: 0
        val contractAchMod = if (summoner.demonEvilContract && row.actionKind in setOf("melee", "ranged", "multi_melee_rating")) 2 else 0
        val contractDmgMod = if (summoner.demonEvilContract && row.actionKind in setOf("melee", "ranged", "multi_melee_rating")) 2 else 0
        val mightyDmgMod = if (summoner.demonMighty) 3 else 0
        val achTotal = row.achieveVal + vesselAchMod + summoner.demonPotentialMod + contractAchMod

        val activeFoes = activeEnemies()
        val activeAll = (activeAllies() + activeFoes).filter { it.isActiveOnField() }
        if (activeAll.isEmpty()) return

        val targets: List<CombatUnit> = when (row.targetMode) {
            "INDISC_1" -> listOf(activeAll[random.nextInt(activeAll.size)])
            "INDISC_2" -> activeAll.shuffled(random).take(2)
            "INDISC_3" -> activeAll.shuffled(random).take(3)
            "INDISC_5" -> activeAll.shuffled(random).take(5)
            "INDISC_6" -> activeAll.shuffled(random).take(6)
            "INDISC_ALL" -> activeAll.filter { it.area == summoner.area }.ifEmpty { activeAll }
            "ALLY_1" -> chosenTargets.filter { it.isAlly && it.isActiveOnField() }.take(1)
                .ifEmpty { listOf(summoner) }
            "ANY_ALL_CTRL" -> activeFoes
            "ANY_2" -> chosenTargets.filter { it.isActiveOnField() }.take(2).ifEmpty { activeFoes.take(2) }
            "ANY_3" -> chosenTargets.filter { it.isActiveOnField() }.take(3).ifEmpty { activeFoes.take(3) }
            "ANY_5" -> chosenTargets.filter { it.isActiveOnField() }.take(5).ifEmpty { activeFoes.take(5) }
            else -> chosenTargets.filter { it.isActiveOnField() }.take(1).ifEmpty { activeFoes.take(1) }
        }

        if (targets.isEmpty()) {
            log("😈 [魔神行動 1d6=${d6}] ${demon.name}：『${row.actionTitle}』→ 有効な対象がいないため待機")
            return
        }

        val tgtLabel = targets.joinToString("、") { it.name }
        log("😈 [魔神行動 1d6=${d6} (${row.rollRangeLabel}欄)] Lv.${demon.level} ${demon.name} → ${tgtLabel} に『${row.actionTitle}』(達成値:${achTotal})！")

        when (row.actionKind) {
            "guard_buff" -> {
                for (t in targets) {
                    if (row.extraEffectKey == "stone_guard") {
                        t.upsertEffect(TimedEffect("demon:stone_guard", "ストーンガード(防護+5)", summoner.id, 18, isMagic = true, defMod = 5))
                        log("  🛡 → ${t.name} の防護点+5（18R）！")
                    } else if (row.extraEffectKey == "argagis_cover") {
                        t.upsertEffect(TimedEffect("demon:argagis", "アルガギス護衛(被物理-9/魔法-13)", summoner.id, 1, physReduce = 9, magicReduce = 13))
                        log("  🛡 → アルガギスが ${t.name} を護衛（1Rの間、被物理D-9／被魔法D-13）！")
                    } else if (row.extraEffectKey == "zang_cover") {
                        t.upsertEffect(TimedEffect("demon:zang", "ザング盾腕護衛(被物魔-3)", summoner.id, 1, physReduce = 3, magicReduce = 3))
                        log("  🛡 → ザングが鉄壁の盾腕で ${t.name} を護衛（1Rの間、被物理・魔法D-3：ユーシズ p.115）！")
                    }
                }
            }
            "debuff" -> {
                for (t in targets) {
                    val isMind = row.resistKind.startsWith("mnd")
                    val resVal = resolveResistance(t, isMind = isMind)
                    if (resVal >= achTotal) {
                        log("  → ${t.name}: 抵抗成功(${resVal} ≥ ${achTotal}) → 無効化")
                    } else {
                        val ef = when (row.extraEffectKey) {
                            "confusion_gaze" -> TimedEffect("demon:confuse", "混乱の眼差し(行動-1)", summoner.id, 1, isHarmful = true, hitMod = -1, evaMod = -1)
                            "frenzy_gaze" -> TimedEffect("demon:frenzy", "狂熱の視線(行動+2/HP-5)", summoner.id, 3, isHarmful = true, hitMod = 2, dotDmg = 5)
                            "awe_gaze" -> TimedEffect("demon:awe", "威圧の視線(行動-2)", summoner.id, 1, isHarmful = true, hitMod = -2, evaMod = -2)
                            "red_eye" -> TimedEffect("demon:redeye", "赤い目の威嚇(命回-2)", summoner.id, 1, isHarmful = true, hitMod = -2, evaMod = -2)
                            "stench" -> TimedEffect("demon:stench", "異臭(精神抵抗-2)", summoner.id, 3, isHarmful = true, mndResMod = -2)
                            "mana_mist" -> TimedEffect("demon:manamist", "マナ縛りの霧(魔力-5)", summoner.id, 3, isHarmful = true, magicPowerMod = -5)
                            "hair_curse" -> TimedEffect("demon:hair_curse", "魔髪の呪縛(魔法行使-2)", summoner.id, 3, isHarmful = true, attribute = "呪い", magicCastMod = -2)
                            else -> TimedEffect("demon:curse", row.actionTitle, summoner.id, 3, isHarmful = true, evaMod = -1)
                        }
                        t.upsertEffect(ef)
                        log("  ☠ → ${t.name}: 抵抗失敗(${resVal} < ${achTotal}) → [${ef.label}]付与！")
                    }
                }
            }
            "magic_2d" -> {
                for (t in targets) {
                    val isMind = row.resistKind.startsWith("mnd")
                    val resVal = resolveResistance(t, isMind = isMind)
                    val (r1, r2) = roll2d6()
                    var rawDmg = r1 + r2 + row.flatDmgBonus + mightyDmgMod
                    if (resVal >= achTotal) {
                        rawDmg = (rawDmg + 1) / 2
                        log("  → ${t.name}: 抵抗成功(${resVal} ≥ ${achTotal}) 半減！")
                    }
                    val tp = t.primaryPart()
                    val applied = (rawDmg - t.effects.sumOf { it.magicReduce }).coerceAtLeast(0)
                    tp.currentHp -= applied
                    log("  🔥 → ${t.name}(${tp.name}) に ${applied} 点の${row.element.ifBlank { "魔法" }}ダメージ (2d=[${r1},${r2}]+${row.flatDmgBonus + mightyDmgMod} / 残HP ${tp.currentHp}/${tp.maxHp})")
                    handlePostDamage(t, tp, summoner)
                }
            }
            "magic_rating" -> {
                for (t in targets) {
                    val isMind = row.resistKind.startsWith("mnd")
                    val resVal = resolveResistance(t, isMind = isMind)
                    val resisted = resVal >= achTotal
                    val effC = if (resisted) 13 else row.magicCrit
                    val calcRes = calculator.calculate(row.magicK, effC, row.magicFlatBonus + mightyDmgMod, random)
                    var dmg = if (calcRes.isFumble) 0 else calcRes.totalDamage
                    if (resisted) dmg = (dmg + 1) / 2
                    val tp = t.primaryPart()
                    val applied = (dmg - t.effects.sumOf { it.magicReduce }).coerceAtLeast(0)
                    tp.currentHp -= applied
                    log("  ⚡ → ${t.name}(${tp.name}) [${if (resisted) "抵抗半減" else "突破"}] ${applied} 点ダメージ (k${row.magicK}+${row.magicFlatBonus + mightyDmgMod} / 残HP ${tp.currentHp}/${tp.maxHp})")
                    handlePostDamage(t, tp, summoner)
                }
            }
            "melee", "ranged", "multi_melee_rating" -> {
                val totalHitsToDistribute = row.attackCount.coerceAtLeast(1)
                for (hitIdx in 0 until totalHitsToDistribute) {
                    val aliveTargets = targets.filter { it.isActiveOnField() }
                    if (aliveTargets.isEmpty()) break
                    val t = aliveTargets[hitIdx % aliveTargets.size]
                    var extraLoop = 0
                    while (true) {
                        val tp = t.primaryPart()
                        val isMeleeAtk = row.actionKind != "ranged"
                        val evaMod = t.totalEvaMod(isMeleeAtk, tp)
                        val evaVal = if (!t.isAlly && useMonsterFixedValue) tp.evaFixed + evaMod else tp.evaBase + evaMod + roll2d6().let { it.first + it.second }
                        if (evaVal >= achTotal) {
                            log("  → ${t.name}(${tp.name}): 回避成功！(回避${evaVal} ≥ 達成${achTotal})")
                            break
                        }
                        val (d1, d2) = roll2d6()
                        val diceSum = d1 + d2
                        val critExtra = if (row.critThresholdDice > 0 && diceSum >= row.critThresholdDice) row.critBonusAdd else 0
                        val rawPhys = diceSum + row.flatDmgBonus + contractDmgMod + mightyDmgMod + critExtra
                        val rawDef = (tp.defPoint + t.totalDefMod()).coerceAtLeast(0)
                        val effDef = if (row.armorPiercingHalf) (rawDef + 1) / 2 else rawDef
                        val applied = (rawPhys - effDef - t.effects.sumOf { it.physReduce }).coerceAtLeast(0)
                        tp.currentHp -= applied
                        val critNote = if (critExtra > 0) "［痛恨/急所+${critExtra}!］" else ""
                        log("  ⚔ → ${t.name}(${tp.name}) に命中！ ${applied} 点物理ダメージ (2d=[${d1},${d2}]+${row.flatDmgBonus + contractDmgMod + mightyDmgMod}${critNote} - 防護${effDef} / 残HP ${tp.currentHp}/${tp.maxHp})")
                        if (row.acidMeltDef && applied >= 0) {
                            t.upsertEffect(TimedEffect("demon:acid_${hitIdx}", "酸の唾液(防護-1)", summoner.id, 18, isHarmful = true, defMod = -1))
                        }
                        if (applied > 0 && row.extraEffectKey.isNotBlank()) {
                            val secAch = (if (row.secondAchieveVal > 0) row.secondAchieveVal else row.achieveVal) + vesselAchMod + summoner.demonPotentialMod
                            val vitRes = resolveResistance(t, isMind = row.extraEffectKey == "hallucination")
                            if (vitRes < secAch) {
                                when (row.extraEffectKey) {
                                    "rot_venom" -> {
                                        t.upsertEffect(TimedEffect("demon:rot_venom", "腐毒(毎手番HP-2)", summoner.id, 18, isHarmful = true, dotDmg = 2))
                                        log("    ☠ 腐毒の注入！（抵抗失敗 ${vitRes} < ${secAch}）")
                                    }
                                    "deadly_venom_8", "deadly_venom_12" -> {
                                        val vBonus = if (row.extraEffectKey == "deadly_venom_12") 12 else 8
                                        val (v1, v2) = roll2d6()
                                        val vDmg = (v1 + v2 + vBonus - t.effects.sumOf { it.magicReduce }).coerceAtLeast(0)
                                        tp.currentHp -= vDmg
                                        log("    ☠ 猛毒の注入！さらに ${vDmg} 点の毒魔法ダメージ (2d+${vBonus} / 残HP ${tp.currentHp}/${tp.maxHp})")
                                    }
                                    "black_smoke" -> {
                                        t.upsertEffect(TimedEffect("demon:black_smoke", "黒煙毒(行動-1)", summoner.id, 6, isHarmful = true, hitMod = -1, evaMod = -1))
                                        log("    ☠ 黒煙毒付与！（行動判定-1）")
                                    }
                                    "hallucination" -> {
                                        t.upsertEffect(TimedEffect("demon:hallucination", "幻覚の毒針(行動制限)", summoner.id, 1, isHarmful = true, hitMod = -2))
                                        log("    ☠ 幻覚の毒針！（1Rの間、魔神と魔神使いへの攻撃が封じられる）")
                                    }
                                    "snake_paralysis" -> {
                                        t.upsertEffect(TimedEffect("demon:snake_para", "蛇髪の麻痺毒(命回-1)", summoner.id, 3, isHarmful = true, attribute = "毒", hitMod = -1, evaMod = -1))
                                        log("    🐍 蛇髪の麻痺毒！（3Rの間、命中・回避-1：ユーシズ p.115）")
                                    }
                                }
                            }
                        }
                        handlePostDamage(t, tp, summoner)
                        if (!t.isActiveOnField() || extraLoop >= row.continuousMax) break
                        extraLoop += 1
                        log("    ⚡ [連続攻撃] ${demon.name} の追撃！")
                    }
                }
                if (row.actionKind == "multi_melee_rating") {
                    val magAch = row.secondAchieveVal + vesselAchMod + summoner.demonPotentialMod
                    for (t in targets.filter { it.isActiveOnField() }) {
                        val resVal = resolveResistance(t, isMind = !row.resistKind.startsWith("vit"))
                        val resisted = resVal >= magAch
                        val calcRes = calculator.calculate(row.magicK, if (resisted) 13 else row.magicCrit, row.magicFlatBonus + mightyDmgMod, random)
                        var mDmg = if (calcRes.isFumble) 0 else calcRes.totalDamage
                        if (resisted) mDmg = (mDmg + 1) / 2
                        val tp = t.primaryPart()
                        val applied = (mDmg - t.effects.sumOf { it.magicReduce }).coerceAtLeast(0)
                        tp.currentHp -= applied
                        log("  ⚡ [マルチ追撃魔法] → ${t.name}(${tp.name}) に ${applied} 点ダメージ (達成${magAch} / 残HP ${tp.currentHp}/${tp.maxHp})")
                        handlePostDamage(t, tp, summoner)
                    }
                }
            }
        }
    }

    /**
     * 魔神の送還処理（ML p.27〜28 完全準拠）
     * - デーモンルーラーLv >= 魔神Lv かつ useReturnOffering=true → 自動成功！
     * - デーモンルーラーLv < 魔神Lv → 送還供物必須＋送還判定に+4ボーナス
     * - 送還成功時は召喚時に直接消費したMP（demonDirectMpSpent）が魔神使いに返還！
     * - 送還失敗時は「魔物Lv + 2d」点の確定ダメージを受け、最大6回まで再挑戦可能
     */
    fun dismissSummonedDemon(summoner: CombatUnit, useReturnOffering: Boolean): String {
        val demon = summoner.activeSummonedDemon ?: return "現在召喚中の魔神はいません。"
        val demLv = summoner.skillLv("lvDem")
        val vessel = MonstrousLoreCatalog.DOOR_IMP_VESSELS.firstOrNull { it.key == summoner.doorImpVesselKey }
        val vesselRetMod = vessel?.returnMod ?: 0
        val armorPen = if (summoner.ignoresArmorCastPenalty) 0 else when {
            summoner.hasMetalArmor -> -4
            summoner.hasHeavyNonMetalArmor -> -2
            else -> 0
        }
        val higherLevelDemon = demon.level > demLv
        if (higherLevelDemon && !useReturnOffering) {
            return "技能レベル(Lv.${demLv})を超える魔神『${demon.name}(Lv.${demon.level})』の送還には送還供物（${demon.returnOfferingG}G相当）が必須です（ML p.27）。"
        }

        // 自動成功ケース（技能Lv >= 魔物Lv かつ 送還供物使用）
        if (!higherLevelDemon && useReturnOffering) {
            val refund = summoner.demonDirectMpSpent
            val p = summoner.primaryPart()
            val beforeMp = p.currentMp
            p.currentMp = (p.currentMp + refund).coerceAtMost(p.maxMp)
            summoner.activeSummonedDemon = null
            summoner.demonDirectMpSpent = 0
            summoner.demonPotentialMod = 0
            summoner.demonEvilContract = false
            summoner.demonMighty = false
            val msg = "🔮 [魔神送還・自動成功] ${summoner.name} は送還供物（${demon.returnOfferingG}G相当）を用いて『${demon.name}』を安全に異界へ送還した！（召喚MP +${p.currentMp - beforeMp} 返還 → 現在MP ${p.currentMp}/${p.maxMp}）"
            log(msg)
            return msg
        }

        // 送還判定ロール（ML p.28: 達成値の比べあいで魔神使いが上回れば成功、同点以下は失敗）
        val offeringBonus = if (higherLevelDemon && useReturnOffering) 4 else 0
        val baseScore = demLv + summoner.intB + vesselRetMod + armorPen + summoner.demonReturnPenalty + offeringBonus
        val (d1, d2) = roll2d6()
        val isFumble = d1 == 1 && d2 == 1
        val isSixZoro = d1 == 6 && d2 == 6
        val total = if (isFumble) 0 else baseScore + d1 + d2
        val targetRes = demon.mndResistFixed
        val success = isSixZoro || (!isFumble && total > targetRes)

        return if (success) {
            val refund = summoner.demonDirectMpSpent
            val p = summoner.primaryPart()
            val beforeMp = p.currentMp
            p.currentMp = (p.currentMp + refund).coerceAtMost(p.maxMp)
            summoner.activeSummonedDemon = null
            summoner.demonDirectMpSpent = 0
            summoner.demonPotentialMod = 0
            summoner.demonEvilContract = false
            summoner.demonMighty = false
            val msg = "🔮 [送還判定・成功！] ${summoner.name} 達成値【${total}】(基準${baseScore}+[${d1},${d2}]) > ${demon.name}精神抵抗【${targetRes}】\n『${demon.name}』を異界へ送還し、“異界の門”を閉じた！（召喚MP +${p.currentMp - beforeMp} 返還 → 現在MP ${p.currentMp}/${p.maxMp}）"
            log(msg)
            msg
        } else {
            summoner.demonDismissRetryCount += 1
            if (isFumble) awardPcFumbleExp(summoner, "魔神送還判定")
            val (b1, b2) = roll2d6()
            val backlash = demon.level + b1 + b2
            val p = summoner.primaryPart()
            p.currentHp -= backlash
            handlePostDamage(summoner, p)
            val retryLeft = (6 - summoner.demonDismissRetryCount).coerceAtLeast(0)
            val msg = "💥 [送還判定・失敗…] ${summoner.name} 達成値【${total}】(基準${baseScore}+[${d1},${d2}]) ≤ ${demon.name}精神抵抗【${targetRes}】\n魔神の反撃により ${summoner.name} に確定ダメージ【${backlash}点】(Lv${demon.level}+2d[${b1},${b2}])！（残HP ${p.currentHp}/${p.maxHp} ／ 残り送還挑戦回数:${retryLeft}回）"
            log(msg)
            if (retryLeft == 0) {
                summoner.activeSummonedDemon = null
                log("⚠ 6回の送還挑戦に失敗したため“異界の門”が固定され、『${demon.name}』が完全解放されました！（ML p.28）")
            }
            msg
        }
    }

}
