package com.example.sw25floating.combat

import com.example.sw25floating.data.MasterMagic
import com.example.sw25floating.data.MasterMonster
import com.example.sw25floating.data.MasterMonsterAbility
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * SW2.5 魔物知能6段階（なし／動物並み／低い／命令を聞く／人間並み／高い）戦術AI ＆ 特殊能力実行エンジン
 */
object MonsterAiEngine {

    enum class IntelProfile(val label: String) {
        NONE("なし"),
        ANIMAL("動物並み"),
        LOW("低い"),
        OBEDIENT("命令を聞く"),
        HUMAN("人間並み"),
        HIGH("高い");

        companion object {
            fun fromText(raw: String): IntelProfile = when {
                raw.contains("高い") -> HIGH
                raw.contains("人間") -> HUMAN
                raw.contains("命令") -> OBEDIENT
                raw.contains("低い") -> LOW
                raw.contains("動物") -> ANIMAL
                raw.contains("なし") -> NONE
                else -> HUMAN
            }
        }
    }

    data class ParsedPassiveTraits(
        val flightBonus: Int,
        val obstacles: List<ObstacleRule>,
        val standPenaltyPartKeys: Set<String>,
        val onHitPoisons: List<OnHitPoisonRule>,
        val immuneNormalWeapon: Boolean,
        val immuneBladedCrit: Boolean,
        val bladedExtraDef: Int,
        val slashImpactReduce: Int,
        val immuneElements: Set<String>,
        val weakElements: Map<String, Int>,
        val immuneMindEffect: Boolean,
        val immuneMindWeakOnly: Boolean,
        val immunePoisonDisease: Boolean,
        val hasTargeting: Boolean,
        val hasHawkEye: Boolean,
        val hasCover: Boolean,
        val hasFateFlip: Boolean,
        val maxMagicPower: Int,
        val maxMagicLevel: Int,
        val hasInnateRangedAttack: Boolean
    )

    data class MonsterMagicSpec(
        val partScope: String,
        val systemKeyword: String, // "真語魔法" | "操霊魔法" | "神聖魔法" | "妖精魔法" | "魔動機術" | "森羅魔法" | "召異魔法"
        val level: Int,
        val power: Int
    )

    data class MonsterSpecialAttackSpec(
        val key: String,
        val partScope: String,
        val displayName: String,
        val baseAch: Int,
        val fixedAch: Int,
        val resistType: String, // "eva" | "vit" | "mnd" | "auto"
        val halfOnResist: Boolean,
        val rangeAreas: Int,
        val maxTargets: Int,
        val diceCount: Int,
        val flatDmg: Int,
        val isMagicDmg: Boolean,
        val element: String,
        val mpCost: Int,
        val inflictsProne: Boolean,
        val inflictsActionLock: Boolean,
        val debuffHitEva: Int,
        val healAmount: Int,
        val nonConsecutive: Boolean,
        val maxUsesPerBattle: Int,
        val requiresNormalMove: Boolean
    )

    enum class MonsterTacticalRole(
        val label: String,
        val badgeHex: String,
        val prefersBackline: Boolean
    ) {
        FRONTLINE_MELEE("⚔前線・近接", "#BE123C", false),
        FRONTLINE_TANK("🛡前線・重装", "#B45309", false),
        FRONTLINE_MAGIC_WARRIOR("⚡前線・魔戦", "#6D28D9", false),
        BACKLINE_SHOOTER("🏹後方・射撃", "#0369A1", true),
        BACKLINE_CASTER("✨後方・魔法", "#7E22CE", true)
    }

    /**
     * 魔物の部位構成・攻撃方法・特殊能力・名前・知能から「前線タイプ／後方タイプ」を精密判定する
     */
    fun classifyTacticalRole(monster: MasterMonster): MonsterTacticalRole {
        val totalParts = monster.parts.sumOf { it.partCount.coerceAtLeast(1) }.coerceAtLeast(1)
        val abText = monster.abilities.joinToString(" ") { "${it.name} ${it.description}" }
        val nameText = monster.name

        // 1. 部位の武器が射撃専用、または射撃兵科名を持つ魔物
        val hasRangedPart = monster.parts.any { pt ->
            val atk = pt.attack
            atk.contains("弓") || atk.contains("銃") || atk.contains("砲") ||
                atk.contains("射撃") || atk.contains("クロスボウ") || atk.contains("投石") || atk.contains("吹矢")
        }
        val isShooterName = listOf("アーチャー", "スナイパー", "ガンナー", "シューター", "ボウマン", "弩兵", "弓兵", "銃兵")
            .any { nameText.contains(it) }
        if ((hasRangedPart || isShooterName) && totalParts == 1) {
            return MonsterTacticalRole.BACKLINE_SHOOTER
        }

        // 2. 多部位・攻撃障害・かばう持ちは原則として前線を支える重装/大型前衛（全箇所が砲塔の場合のみ後方射撃）
        val hasTankAbility = abText.contains("攻撃障害") || abText.contains("かばう")
        if (totalParts >= 2 || hasTankAbility) {
            val allTurrets = monster.parts.isNotEmpty() && monster.parts.all {
                it.attack.contains("銃") || it.attack.contains("砲") || it.attack.contains("射撃")
            }
            return if (allTurrets) MonsterTacticalRole.BACKLINE_SHOOTER else MonsterTacticalRole.FRONTLINE_TANK
        }

        // 3. 魔法・魔動機術・呪歌・賦術などの後衛術者 vs 魔法戦士ハイブリッド判定
        val magicSystems = listOf("真語魔法", "操霊魔法", "深智魔法", "神聖魔法", "妖精魔法", "魔動機術", "森羅魔法", "召異魔法")
        val maxMagicPwr = monster.abilities.flatMap { extractMagicSpecs(it) }.maxOfOrNull { it.power } ?: 0
        val hasAnyMagicOrSupport = maxMagicPwr > 0 ||
            magicSystems.any { abText.contains(it) } ||
            abText.contains("呪歌") ||
            (abText.contains("賦術") && !abText.contains("全力攻撃"))

        val isCasterName = listOf(
            "シャーマン", "メイジ", "ソーサラー", "ウィザード", "プリースト", "ビショップ",
            "魔術師", "妖術師", "神官", "司祭", "祈祷師", "フェアリー", "ピクシー", "ドライアド", "リッチ"
        ).any { nameText.contains(it) }

        val hasVanguardMeleeFeats = abText.contains("マルチアクション") ||
            abText.contains("全力攻撃") || abText.contains("薙ぎ払い") ||
            abText.contains("連続攻撃") || abText.contains("痛恨撃")
        val isMagicWarriorName = listOf("魔法戦士", "剣士", "騎士", "パラディン", "ジェネラル", "ロード", "チャンピオン")
            .any { nameText.contains(it) }

        if (hasAnyMagicOrSupport || isCasterName) {
            val coreHit = monster.parts.firstOrNull()?.hitBase ?: 0
            val coreHp = monster.parts.firstOrNull()?.hp ?: 25
            val tankyWarriorBody = coreHp >= monster.level * 7 + 22 && coreHit >= maxMagicPwr + 2
            return if (hasVanguardMeleeFeats || isMagicWarriorName || tankyWarriorBody) {
                MonsterTacticalRole.FRONTLINE_MAGIC_WARRIOR
            } else {
                MonsterTacticalRole.BACKLINE_CASTER
            }
        }

        // 4. 遠隔特殊能力（射撃・投擲・光線・射程2エリア）主体で近接打撃が控えめな魔物
        val hasRangedAbility = monster.abilities.any { ab ->
            val t = "${ab.name} ${ab.description}"
            t.contains("射撃") || t.contains("投擲") || t.contains("光線") ||
                t.contains("射程：2") || t.contains("射程:2") || t.contains("射程2エリア")
        }
        if (hasRangedAbility) {
            val coreHp = monster.parts.firstOrNull()?.hp ?: 25
            if (coreHp <= monster.level * 5 + 16) {
                return MonsterTacticalRole.BACKLINE_SHOOTER
            }
        }

        return MonsterTacticalRole.FRONTLINE_MELEE
    }

    fun prefersBacklineDeployment(monster: MasterMonster): Boolean =
        classifyTacticalRole(monster).prefersBackline

    fun parsePassiveTraits(monster: MasterMonster): ParsedPassiveTraits {
        var flight = 0
        val obstacles = mutableListOf<ObstacleRule>()
        val standKeys = mutableSetOf<String>()
        val poisons = mutableListOf<OnHitPoisonRule>()
        var immNormal = false
        var immBladeCrit = false
        var bladeDef = 0
        var slashRed = 0
        val immElems = mutableSetOf<String>()
        val weakElems = mutableMapOf<String, Int>()
        var immMind = false
        var immMindWeak = monster.category.contains("アンデッド")
        var immPoison = monster.category in setOf("アンデッド", "魔法生物", "魔動機")
        var targeting = false
        var hawkEye = false
        var cover = false
        var fateFlip = false
        var maxMagPwr = 0
        var maxMagLv = 0
        var hasRanged = monster.parts.any {
            it.attack.contains("弓") || it.attack.contains("銃") || it.attack.contains("砲")
        }

        for (ab in monster.abilities) {
            val n = ab.name.replace("○", "").replace("◯", "").trim()
            val d = ab.description
            val combined = "$n $d"

            if (n.contains("飛翔Ⅱ") || n.contains("飛翔II")) flight = maxOf(flight, 2)
            else if (n == "飛行" || n.startsWith("飛翔") || combined.contains("近接攻撃の命中・回避+1") || combined.contains("近接攻撃における命中力・回避力判定に+1")) {
                flight = maxOf(flight, 1)
            }

            if (n.contains("攻撃障害") || n.contains("攻擊障害") || d.contains("攻撃障害")) {
                parseObstacleFromText(n, d, monster)?.let { obstacles.add(it) }
            }
            if (n.contains("棒立ち") || d.contains("棒立ち")) {
                val m = Regex("\\[部位:([^\\]]+)\\]").find(d)
                standKeys.add(m?.groupValues?.getOrNull(1)?.trim() ?: "胴体")
            }
            if (n.startsWith("毒/") || n.startsWith("毒／") || (ab.actionType == "常時" && n.contains("毒") && n.contains("/"))) {
                parseOnHitPoison(ab)?.let { poisons.add(it) }
            }

            if (combined.contains("通常武器無効")) immNormal = true
            if (combined.contains("刃武器からクリティカルを受け") || n.contains("機械の身体") || n.contains("骨の身体") || n.contains("石の身体")) {
                immBladeCrit = true
            }
            if (n.contains("断空無効")) bladeDef = maxOf(bladeDef, 3)
            if (n.contains("強靭な皮膚")) slashRed = maxOf(slashRed, 3)

            for (el in listOf("炎", "水・氷", "風", "土", "雷", "純エネルギー", "断空", "衝撃")) {
                if (combined.contains("${el}無効")) immElems.add(el)
                if (combined.contains("${el}に弱い")) {
                    val v = Regex("「?(\\d+)」?点").find(d)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: Regex("\\+(\\d+)").find(d)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 3
                    weakElems[el] = maxOf(weakElems[el] ?: 0, v)
                }
            }

            if (n.contains("精神効果無効") && !d.contains("(弱)") && !n.contains("(弱)")) immMind = true
            if (combined.contains("精神効果属性(弱)") || combined.contains("精神効果(弱)無効")) immMindWeak = true
            if (combined.contains("毒無効") || combined.contains("病気無効")) immPoison = true

            if (combined.contains("ターゲッティング")) targeting = true
            if (combined.contains("鷹の目")) hawkEye = true
            if (n.contains("かばう")) cover = true
            if (n.contains("運命変転")) fateFlip = true

            if (n.contains("弓") || n.contains("銃撃") || n.contains("投擲") || n.contains("射撃")) hasRanged = true

            for (ms in extractMagicSpecs(ab)) {
                maxMagLv = maxOf(maxMagLv, ms.level)
                maxMagPwr = maxOf(maxMagPwr, ms.power)
            }
        }

        return ParsedPassiveTraits(
            flightBonus = flight,
            obstacles = obstacles,
            standPenaltyPartKeys = standKeys,
            onHitPoisons = poisons,
            immuneNormalWeapon = immNormal,
            immuneBladedCrit = immBladeCrit,
            bladedExtraDef = bladeDef,
            slashImpactReduce = slashRed,
            immuneElements = immElems,
            weakElements = weakElems,
            immuneMindEffect = immMind,
            immuneMindWeakOnly = immMindWeak,
            immunePoisonDisease = immPoison,
            hasTargeting = targeting,
            hasHawkEye = hawkEye,
            hasCover = cover,
            hasFateFlip = fateFlip,
            maxMagicPower = maxMagPwr,
            maxMagicLevel = maxMagLv,
            hasInnateRangedAttack = hasRanged
        )
    }

    private fun parseObstacleFromText(name: String, desc: String, monster: MasterMonster): ObstacleRule? {
        val spec = (if (name.contains("=")) name.substringAfter("=") else desc.substringAfter("攻撃障害=", "")).trim()
        val tokens = spec.lineSequence().firstOrNull()?.split("・")?.map { it.trim() } ?: emptyList()
        val meleeSide = tokens.getOrNull(0) ?: "不可"
        val rangedSide = tokens.getOrNull(1) ?: "なし"

        val meleeBlocked = meleeSide.contains("不可")
        val meleeEva = Regex("\\+(\\d+)").find(meleeSide)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val rangedBlocked = rangedSide.contains("不可")
        val rangedEva = Regex("\\+(\\d+)").find(rangedSide)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val partMentions = Regex("[\\[【]部位[:：]([^\\]】]+)[\\]】]").findAll(desc).map { it.groupValues[1].trim() }.toList()
        val protectedKey = when {
            partMentions.isNotEmpty() -> setOf(partMentions.first())
            desc.contains("頭部") -> setOf("頭部")
            desc.contains("上半身") -> setOf("上半身")
            else -> setOf(monster.corePart.ifBlank { "頭部" })
        }
        val blockerKey = when {
            partMentions.size >= 2 -> setOf(partMentions[1])
            desc.contains("胴体") -> setOf("胴体")
            desc.contains("下半身") -> setOf("下半身")
            desc.contains("脚") -> setOf("脚")
            else -> monster.parts.map { it.name }.filter { it !in protectedKey }.toSet().ifEmpty { setOf("胴体") }
        }
        return ObstacleRule(protectedKey, blockerKey, meleeBlocked, meleeEva, rangedBlocked, rangedEva)
    }

    private fun parseOnHitPoison(ab: MasterMonsterAbility): OnHitPoisonRule? {
        val m = Regex("(\\d+)\\((\\d+)\\)").find(ab.name) ?: return null
        val baseV = m.groupValues[1].toIntOrNull() ?: return null
        val fixedV = m.groupValues[2].toIntOrNull() ?: (baseV + 7)
        val isMind = ab.name.contains("精神") || ab.description.contains("精神抵抗")
        val dmg = Regex("「(\\d+)」点").find(ab.description)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 3
        val attr = when {
            ab.description.contains("呪い") -> "呪い"
            ab.description.contains("病気") -> "病気"
            else -> "毒"
        }
        return OnHitPoisonRule(ab.partScope.ifBlank { "全身" }, baseV, fixedV, if (isMind) "mnd" else "vit", dmg, attr)
    }

    private fun extractMagicSpecs(ab: MasterMonsterAbility): List<MonsterMagicSpec> {
        val text = "${ab.name} ${ab.description}"
        if (!text.contains("魔力")) return emptyList()
        val pwrMatch = Regex("魔力\\s*(\\d+)").find(text) ?: return emptyList()
        val pwr = pwrMatch.groupValues[1].toIntOrNull() ?: return emptyList()
        val systems = listOf("真語魔法", "操霊魔法", "深智魔法", "神聖魔法", "妖精魔法", "魔動機術", "森羅魔法", "召異魔法")
        val matchedSystems = systems.filter { text.contains(it) }
        if (matchedSystems.isEmpty()) return emptyList()
        val lvMatch = Regex("(\\d+)\\s*レベル").find(text)
        val lv = lvMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
        return matchedSystems.map { sys -> MonsterMagicSpec(ab.partScope.ifBlank { "全身" }, sys, lv, pwr) }
    }

    // =========================================================================
    // 敵ターンのメイン意思決定・実行フロー
    // =========================================================================
    fun executeEnemyTurn(engine: BasicCombatEngine, enemy: CombatUnit) {
        val profile = IntelProfile.fromText(enemy.intelligence)
        val allMagicSpecs = enemy.rawAbilities.flatMap { extractMagicSpecs(it) }
        val hasExpandCount = enemy.rawAbilities.any {
            val t = "${it.name} ${it.description}"
            t.contains("魔法拡大/数") || t.contains("魔法拡大／数") || t.contains("魔法拡大すべて")
        }
        val hasMagicControl = enemy.rawAbilities.any {
            val t = "${it.name} ${it.description}"
            t.contains("魔法制御") || t.contains("魔法拡大すべて")
        }
        val specialAttacks = parseSpecialAttacks(enemy)

        // 0. 転倒している場合は補助動作で起き上がり
        if (enemy.isProne) {
            engine.standUp(enemy)
        }

        // 1. 知能に応じた移動判断
        val movedNormally = decideEnemyMovement(engine, enemy, profile, allMagicSpecs, specialAttacks)

        // 2. 補助動作の特殊能力（練技・機動飛行・高機動化・かばう等）を状況に応じて使用
        executeSituationalAuxiliaryAbilities(engine, enemy, profile)

        // 3. 多部位／単部位ごとの主動作ループ（enemy.parts の順序は一切変更しない！）
        val hasLimitedDoubleAction = enemy.rawAbilities.any { it.name.contains("限定2回行動") }

        for ((partIdx, part) in enemy.parts.withIndex()) {
            if (engine.checkCombatEnd()) return
            if (part.isDefeated) continue

            val partMagicSpecs = allMagicSpecs.filter { scopeMatches(it.partScope, part.basePartName) }
            val partSpecials = specialAttacks.filter { scopeMatches(it.partScope, part.basePartName) }
            val partDecls = enemy.rawAbilities.filter {
                it.actionType == "宣言" && scopeMatches(it.partScope, part.basePartName)
            }
            val partMains = enemy.rawAbilities.filter {
                it.actionType == "主動作" && scopeMatches(it.partScope, part.basePartName)
            }
            val partPassives = enemy.rawAbilities.filter {
                it.actionType == "常時" && scopeMatches(it.partScope, part.basePartName)
            }

            // 攻撃手段を持たず魔法・特殊能力もない部位（戦車・車輪などの補助部位）はスキップ
            val hasAttack = part.attackMethod.isNotBlank() && part.attackMethod != "なし" && part.attackMethod != "-"
            if (!hasAttack && partMagicSpecs.isEmpty() && partSpecials.isEmpty()) continue

            var actedWithPart = false

            // (A) 緊急回復判断（知能:人間並み・高い・命令を聞く は瀕死の味方/自身を回復、低い は自身の重傷時のみ）
            if (!actedWithPart && profile !in setOf(IntelProfile.NONE, IntelProfile.ANIMAL)) {
                actedWithPart = tryExecuteMonsterHealing(engine, enemy, partIdx, part, profile, partMagicSpecs, partSpecials, hasExpandCount)
            }

            // (B) 特殊範囲攻撃・ブレス・眼光・呪歌/終律・突撃などの状況判断
            if (!actedWithPart && partSpecials.isNotEmpty()) {
                actedWithPart = tryExecuteSpecialAttack(engine, enemy, partIdx, part, profile, partSpecials, movedNormally)
            }

            // (C) 魔法行使判断（範囲魔法・デバフ・高威力単体魔法・魔法拡大/数）
            if (!actedWithPart && partMagicSpecs.isNotEmpty() && enemy.movedThisTurn != MoveType.NORMAL) {
                actedWithPart = tryExecuteMonsterMagic(
                    engine, enemy, partIdx, part, profile, partMagicSpecs, hasExpandCount, hasMagicControl
                )
            }

            // (D) 近接範囲攻撃（テイルスイープ・薙ぎ払い・同時攻撃・一掃）
            if (!actedWithPart) {
                actedWithPart = tryExecuteMeleeSweep(engine, enemy, partIdx, part, profile, partDecls, partMains)
            }

            // (E) 通常攻撃／複数回攻撃（2回攻撃&双撃・3回攻撃・連続攻撃・追撃）＋状況別宣言特技（全力攻撃・魔力撃・痛恨撃・斬り返し）
            if (!actedWithPart && hasAttack) {
                actedWithPart = executePartWeaponOffense(engine, enemy, partIdx, part, profile, partDecls, partMains, partPassives)
            }

            // ○限定2回行動を持つ魔物は、別種の特殊攻撃が残っていればもう1回主動作を実行！
            if (actedWithPart && hasLimitedDoubleAction && !engine.checkCombatEnd() && partSpecials.isNotEmpty()) {
                tryExecuteSpecialAttack(engine, enemy, partIdx, part, profile, partSpecials, movedNormally)
            }

            if (!actedWithPart && partIdx == 0) {
                engine.log("  ${enemy.name}(${part.name}): 有効な行動対象がおらず待機。")
            }
        }
    }

    private fun scopeMatches(scope: String, basePartName: String): Boolean {
        val clean = scope.trim()
        return clean.isEmpty() || clean == "全身" || clean.contains(basePartName) || basePartName.contains(clean)
    }

    // =========================================================================
    // 1. 知能別移動ロジック
    // =========================================================================
    private fun decideEnemyMovement(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        profile: IntelProfile,
        magicSpecs: List<MonsterMagicSpec>,
        specials: List<MonsterSpecialAttackSpec>
    ): Boolean {
        if (engine.isExpertCombatMode) {
            val inSkirmishWithPc = enemy.skirmishAreaId != null &&
                engine.activeAllies().any { it.skirmishAreaId == enemy.skirmishAreaId }
            val isPureRangedOrCaster = (enemy.attackKind != "melee" || (magicSpecs.isNotEmpty() && enemy.parts.size == 1 && (enemy.primaryPart().maxHp <= enemy.level * 7 + 12)))
            val frontGuardsExist = engine.activeEnemies().any { it.id != enemy.id && it.attackKind == "melee" }

            if (isPureRangedOrCaster && !inSkirmishWithPc && frontGuardsExist && profile !in setOf(IntelProfile.NONE, IntelProfile.ANIMAL)) {
                if (enemy.movedThisTurn == MoveType.NONE) {
                    enemy.movedThisTurn = MoveType.LIMITED
                    engine.log("  🧠 [知能:${profile.label}/2D盤面] ${enemy.name}: 射線を保ちその場で制限移動（魔法・遠隔攻撃態勢）")
                }
                return false
            }

            if (!inSkirmishWithPc && enemy.attackKind == "melee") {
                val targetPc = chooseTargetByIntelligence(engine, enemy, engine.activeAllies(), profile)
                val distM = ExpertCombatRules.unitDistanceCeil(enemy, targetPc, engine.expertSkirmishAreas)
                if (distM > 0) {
                    val normCap = enemy.moveSpeedMeters.coerceAtLeast(3)
                    val canFly = enemy.flightBonus > 0
                    val goalHex = engine.terrainMap.nearestPassableHex(targetPc.hexQ, targetPc.hexR, canFly)
                    val bfsPath = engine.terrainMap.findShortestPassablePath(enemy.hexQ, enemy.hexR, goalHex.q, goalHex.r, canFly, normCap * 3 + 10)
                        ?: HexCoord.buildStepPath(enemy.hexQ, enemy.hexR, goalHex.q, goalHex.r)
                    val walkSteps = (bfsPath.size - 1).coerceAtLeast(0)

                    if (walkSteps <= normCap) {
                        val res = engine.moveUnit2d(enemy, MoveType.NORMAL, goalHex.q.toDouble(), goalHex.r.toDouble())
                        if (res == "OK") {
                            if (HexCoord.distance(enemy.hexQ, enemy.hexR, targetPc.hexQ, targetPc.hexR) <= 1) {
                                ExpertCombatRules.engageInSkirmish(enemy, targetPc, engine.units, engine.expertSkirmishAreas, engine::log)
                            }
                            return true
                        }
                    } else {
                        val hasRangedFallback = magicSpecs.isNotEmpty() || specials.any { it.maxTargets > 1 || it.rangeAreas >= 1 }
                        val useFull = !hasRangedFallback && walkSteps > normCap
                        val maxSteps = if (useFull) normCap * 3 else normCap
                        val destHex = bfsPath.getOrElse(maxSteps.coerceAtMost(bfsPath.lastIndex)) { bfsPath.last() }
                        val mvType = if (useFull) MoveType.FULL else MoveType.NORMAL
                        val res = engine.moveUnit2d(enemy, mvType, destHex.q.toDouble(), destHex.r.toDouble())
                        if (res == "OK") {
                            if (HexCoord.distance(enemy.hexQ, enemy.hexR, targetPc.hexQ, targetPc.hexR) <= 1) {
                                ExpertCombatRules.engageInSkirmish(enemy, targetPc, engine.units, engine.expertSkirmishAreas, engine::log)
                            }
                            return mvType == MoveType.NORMAL
                        }
                    }
                }
            }
            if (magicSpecs.isNotEmpty() && enemy.movedThisTurn == MoveType.NONE) {
                enemy.movedThisTurn = MoveType.LIMITED
            }
            return enemy.movedThisTurn == MoveType.NORMAL
        }

        val allyInSameArea = engine.activeAllies().any { it.area == enemy.area }
        val isPureRangedOrCaster = (enemy.attackKind != "melee" || (magicSpecs.isNotEmpty() && enemy.parts.size == 1 && (enemy.primaryPart().maxHp <= enemy.level * 7 + 12)))
        val hasCharge = specials.any { it.requiresNormalMove }

        // 後衛術師・射手で、前線に味方の魔物が壁として健在なら後方に留まり「制限移動」を選択（知能:低い以上）
        val frontlineGuardsExist = engine.activeEnemies().any { it.id != enemy.id && it.area == BasicArea.FRONTLINE }
        if (isPureRangedOrCaster && !allyInSameArea && frontlineGuardsExist && profile !in setOf(IntelProfile.NONE, IntelProfile.ANIMAL)) {
            if (enemy.movedThisTurn == MoveType.NONE) {
                enemy.movedThisTurn = MoveType.LIMITED
                engine.log("  🧠 [知能:${profile.label}] ${enemy.name}: 後衛を維持し制限移動（魔法・遠隔攻撃態勢）")
            }
            return false
        }

        // 同エリアにPCがいない近接魔物（または突撃持ち）は前進
        if (!allyInSameArea && (enemy.attackKind == "melee" || hasCharge)) {
            val nextArea = when (enemy.area) {
                BasicArea.ENEMY_BACK -> BasicArea.FRONTLINE
                BasicArea.FRONTLINE -> BasicArea.ALLY_BACK
                BasicArea.ALLY_BACK -> BasicArea.ALLY_BACK
            }
            if (nextArea != enemy.area) {
                val res = engine.moveUnit(enemy, MoveType.NORMAL, nextArea)
                if (res == "OK") return true
            }
        }

        // すでに敵と同じエリアにいて魔法を使いたい場合、可能なら制限移動を宣言
        if (magicSpecs.isNotEmpty() && enemy.movedThisTurn == MoveType.NONE) {
            enemy.movedThisTurn = MoveType.LIMITED
        }
        return enemy.movedThisTurn == MoveType.NORMAL
    }

    // =========================================================================
    // 2. 状況に応じた補助動作（練技・機動飛行・高機動化・異臭・かばう）
    // =========================================================================
    private fun executeSituationalAuxiliaryAbilities(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        profile: IntelProfile
    ) {
        val core = enemy.primaryPart()
        val hpRatio = core.currentHp.toDouble() / core.maxHp.coerceAtLeast(1)

        for (ab in enemy.rawAbilities) {
            val rawName = ab.name.replace("▶▶", "").replace("△", "").trim()
            val text = "${ab.name} ${ab.description}"

            // (1) 魔物の【練技】使用
            if (rawName.contains("練技")) {
                if (text.contains("リカバリィ") && hpRatio <= 0.65 && core.currentMp >= 3 && !enemy.recoveryArtUsedThisRound) {
                    val recVal = Regex("リカバリィ\\((\\d+)").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: max(3, enemy.level / 2 + 2)
                    core.currentMp -= 3
                    enemy.recoveryArtUsedThisRound = true
                    val before = core.currentHp
                    core.currentHp = (core.currentHp + recVal).coerceAtMost(core.maxHp)
                    engine.log("  [敵練技] ${enemy.name}: 【リカバリィ】(MP-3) → HP+$recVal ($before→${core.currentHp}/${core.maxHp})")
                }
                if (text.contains("ビートルスキン") && core.currentMp >= 6 && enemy.effects.none { it.sourceKey == "art:ビートルスキン" }) {
                    core.currentMp -= 3
                    enemy.upsertEffect(TimedEffect("art:ビートルスキン", "ビートルスキン(防護+2)", enemy.id, 3, defMod = 2))
                    engine.log("  [敵練技] ${enemy.name}: 【ビートルスキン】(MP-3 / 防護点+2)")
                }
                if (text.contains("マッスルベアー") && core.currentMp >= 6 && enemy.effects.none { it.sourceKey == "art:マッスルベアー" }) {
                    core.currentMp -= 3
                    enemy.upsertEffect(TimedEffect("art:マッスルベアー", "マッスルベアー(打撃+2)", enemy.id, 3, physDmgMod = 2))
                    engine.log("  [敵練技] ${enemy.name}: 【マッスルベアー】(MP-3 / 打撃点+2)")
                }
                if (text.contains("キャッツアイ") && core.currentMp >= 9 && enemy.effects.none { it.sourceKey == "art:キャッツアイ" }) {
                    core.currentMp -= 3
                    enemy.upsertEffect(TimedEffect("art:キャッツアイ", "キャッツアイ(命中+1)", enemy.id, 3, hitMod = 1))
                    engine.log("  [敵練技] ${enemy.name}: 【キャッツアイ】(MP-3 / 命中+1)")
                }
                if (text.contains("ガゼルフット") && core.currentMp >= 12 && enemy.effects.none { it.sourceKey == "art:ガゼルフット" }) {
                    core.currentMp -= 3
                    enemy.upsertEffect(TimedEffect("art:ガゼルフット", "ガゼルフット(回避+1)", enemy.id, 3, evaMod = 1))
                    engine.log("  [敵練技] ${enemy.name}: 【ガゼルフット】(MP-3 / 回避+1)")
                }
            }

            // (2) 機動飛行（連続した手番には使用不可）
            if (rawName.contains("機動飛行") && !enemy.abilityCooldowns.containsKey("機動飛行")) {
                enemy.abilityCooldowns["機動飛行"] = 2 // 次の手番終了までクールダウン
                enemy.upsertEffect(TimedEffect("mob_flight", "機動飛行(近接命回+1)", enemy.id, 1, hitMod = 1, evaMod = 1))
                engine.log("  [敵補助] ${enemy.name}: 【機動飛行】発動！（1R 近接命中・回避+1）")
            }

            // (3) 高機動化
            if (rawName.contains("高機動化") && enemy.effects.none { it.sourceKey == "high_mob" }) {
                enemy.upsertEffect(TimedEffect("high_mob", "高機動化(回避+2)", enemy.id, 18, evaMod = 2))
                engine.log("  [敵補助] ${enemy.name}: 【高機動化】発動！（回避力+2）")
            }

            // (3b) ビバルク【▶▶ショックバトン】（MP2消費：1R 雷属性魔法武器化＆打撃点+4・生死判定1ゾロ以外成功）
            if (rawName.contains("ショックバトン") && core.currentMp >= 2 && enemy.effects.none { it.sourceKey == "cyk_shock_baton" }) {
                core.currentMp -= 2
                enemy.upsertEffect(
                    TimedEffect(
                        "cyk_shock_baton",
                        "ショックバトン(雷魔法武器・打撃+4・非致死)",
                        enemy.id,
                        1,
                        physDmgMod = 4,
                        weaponMagical = true,
                        weaponElement = "雷"
                    )
                )
                engine.log("  ⚡ [敵補助] ${enemy.name}: 【ショックバトン】起動！(MP-2 / 1R 雷属性魔法武器＆打撃点+4)")
            }

            // (4) 異臭を放つ
            if (rawName.contains("異臭") && core.currentMp >= 5 && !enemy.abilityCooldowns.containsKey("異臭")) {
                val sameAreaPcs = engine.activeAllies().filter { it.area == enemy.area }
                if (sameAreaPcs.isNotEmpty()) {
                    core.currentMp -= 5
                    enemy.abilityCooldowns["異臭"] = 2
                    val m = Regex("(\\d+)\\((\\d+)\\)").find(ab.name)
                    val ach = if (engine.useMonsterFixedValue) (m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 14)
                    else ((m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7) + engine.roll2d6().let { it.first + it.second })
                    engine.log("  [敵補助] ${enemy.name}: 【異臭を放つ】(MP-5 / 達成値:$ach)")
                    for (pc in sameAreaPcs) {
                        if (engine.resolveResistance(pc, isMind = false) < ach) {
                            pc.upsertEffect(TimedEffect("stench", "異臭(精神抵抗-2)", enemy.id, 18, isHarmful = true, mndResMod = -2))
                            engine.log("    → ${pc.name}: 抵抗失敗（精神抵抗-2）")
                        }
                    }
                }
            }
        }

        // (5) 《かばう》持ち護衛魔物（シールドフッド等）：同エリアに術師・上位魔物または負傷した味方がいれば庇う
        if (enemy.hasCoverFeat && profile !in setOf(IntelProfile.NONE, IntelProfile.ANIMAL)) {
            val protectCandidate = engine.activeEnemies()
                .filter { it.id != enemy.id && it.area == enemy.area }
                .maxByOrNull { ally ->
                    val p = ally.primaryPart()
                    val woundedScore = if (p.currentHp * 2 <= p.maxHp) 30 else 0
                    val casterScore = if (ally.magicPower > 0) 25 else 0
                    val bossScore = (ally.level - enemy.level) * 10
                    woundedScore + casterScore + bossScore
                }
            if (protectCandidate != null && (protectCandidate.magicPower > 0 || protectCandidate.level > enemy.level || protectCandidate.primaryPart().currentHp * 2 <= protectCandidate.primaryPart().maxHp)) {
                engine.declareCover(enemy, protectCandidate)
            }
        }
    }

    // =========================================================================
    // 3. 知能別の標的スコアリング（挑発・後衛狙撃・瀕死確殺・無作為を厳密反映）
    // =========================================================================
    fun chooseTargetByIntelligence(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        candidates: List<CombatUnit>,
        profile: IntelProfile,
        preferMagicTarget: Boolean = false
    ): CombatUnit {
        if (candidates.size <= 1) return candidates.first()

        // 0. 『アルフレイムの闘技場』魔物行動指針 1d6（BM p.183）が指定されている場合は公式指針に従って標的決定！
        if (engine.bmArenaAiRoll in 1..6) {
            val arenaPick = when (engine.bmArenaAiRoll) {
                1 -> candidates.filter { it.area == BasicArea.FRONTLINE }.ifEmpty { candidates }.maxByOrNull { it.primaryPart().currentHp }
                2 -> candidates.minByOrNull { it.primaryPart().currentHp }
                3 -> candidates.maxByOrNull { (if (it.magicPower > 0) 100 + it.magicPower else 0) + (if (it.attackKind != "melee") 50 else 0) }
                4 -> candidates[engine.random.nextInt(candidates.size)]
                5 -> candidates.maxByOrNull { it.level * 10 + it.weaponK }
                else -> candidates.minByOrNull { it.primaryPart().defPoint * 2 + it.primaryPart().evaBase }
            }
            if (arenaPick != null) return arenaPick
        }

        // 1. 《挑発攻撃》による強制誘導チェック（知能:動物並み・低い・人間並み は挑発者を優先！）
        val provokerId = enemy.activeProvokerId()
        if (provokerId != null && profile in setOf(IntelProfile.ANIMAL, IntelProfile.LOW, IntelProfile.HUMAN)) {
            val provoker = candidates.firstOrNull { it.id == provokerId }
            if (provoker != null) {
                engine.log("  🧠 [知能:${profile.label}/挑発誘導] ${enemy.name} は挑発中の ${provoker.name} を狙う！")
                return provoker
            }
        }

        return when (profile) {
            IntelProfile.NONE -> {
                val pick = candidates[engine.random.nextInt(candidates.size)]
                engine.log("  🧠 [知能:なし] 無作為に ${pick.name} を標的に選択")
                pick
            }
            IntelProfile.ANIMAL -> {
                // 本能：前線にいる相手の中からランダム寄り（大怪我している獲物がいれば少し優先）
                val front = candidates.filter { it.area == enemy.area }.ifEmpty { candidates }
                val wounded = front.filter { it.primaryPart().currentHp * 3 <= it.primaryPart().maxHp }
                val pick = if (wounded.isNotEmpty() && engine.random.nextBoolean()) wounded.random(engine.random) else front.random(engine.random)
                pick
            }
            IntelProfile.LOW -> {
                // 低い知能：目の前で一番HPが減っているか防護点が低い相手を素直に狙う
                candidates.minByOrNull { c ->
                    val p = c.primaryPart()
                    p.currentHp + p.defPoint * 2
                } ?: candidates.first()
            }
            IntelProfile.OBEDIENT -> {
                // 命令を聞く：淡々と最も効率よく削れる対象（残りHP最小）を攻撃
                candidates.minByOrNull { it.primaryPart().currentHp } ?: candidates.first()
            }
            IntelProfile.HUMAN -> {
                // 人間並み：倒しきれる相手・回復/魔法職・防護や回避の低い相手をバランス評価
                candidates.maxByOrNull { c ->
                    val p = c.primaryPart()
                    val finishBonus = if (p.currentHp <= enemy.level * 3 + 8) 35 else 0
                    val roleBonus = if (c.skillLv("lvPri") > 0 || c.magicPower > 0) 15 else 0
                    val vulnBonus = if (preferMagicTarget) (20 - c.mndResBase) else (25 - p.defPoint * 2 - p.evaBase)
                    finishBonus + roleBonus + vulnBonus - (p.currentHp / 3)
                } ?: candidates.first()
            }
            IntelProfile.HIGH -> {
                // 高い知能：確殺ライン・ヒーラー/魔術師潰し・低抵抗/低防護を鋭く突く！
                val picked = candidates.maxByOrNull { c ->
                    val p = c.primaryPart()
                    val expectedHitDmg = max(8, enemy.level * 3 + 7 - (if (preferMagicTarget) 0 else p.defPoint))
                    val koBonus = if (p.currentHp <= expectedHitDmg) 60 else if (p.currentHp <= expectedHitDmg * 2) 25 else 0
                    val healerBonus = if (c.skillLv("lvPri") > 0) 28 else if (c.magicPower > 0) 20 else 0
                    val defWeak = if (preferMagicTarget) (24 - c.mndResBase * 2) else (30 - p.defPoint * 3 - p.evaBase)
                    koBonus + healerBonus + defWeak
                } ?: candidates.first()
                if (picked.skillLv("lvPri") > 0 || picked.magicPower > 0 || picked.primaryPart().currentHp <= enemy.level * 3 + 8) {
                    engine.log("  🧠 [知能:高い] 戦局を見極め ${picked.name} を最優先標的にロックオン！")
                }
                picked
            }
        }
    }

    // =========================================================================
    // 4. 状況に応じた回復行動（神聖魔法・妖精光・操霊アースヒール・豊穣の角杯）
    // =========================================================================
    private fun tryExecuteMonsterHealing(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        partIdx: Int,
        part: UnitPart,
        profile: IntelProfile,
        magicSpecs: List<MonsterMagicSpec>,
        specials: List<MonsterSpecialAttackSpec>,
        hasExpandCount: Boolean
    ): Boolean {
        val threshold = if (profile == IntelProfile.LOW) 0.40 else 0.58
        val candidates = if (profile == IntelProfile.LOW) listOf(enemy) else engine.activeEnemies()

        val woundedTargets = mutableListOf<Pair<CombatUnit, Int>>()
        for (ally in candidates) {
            if (abs(ally.area.ordinal - enemy.area.ordinal) > 1) continue
            for ((pIdx, ap) in ally.parts.withIndex()) {
                if (!ap.isDefeated && ap.currentHp.toDouble() / ap.maxHp.coerceAtLeast(1) <= threshold) {
                    woundedTargets.add(ally to pIdx)
                }
            }
        }
        if (woundedTargets.isEmpty()) return false

        // 特殊回復能力（豊穣の角杯など）
        val specialHeal = specials.firstOrNull { it.healAmount > 0 && part.currentMp >= it.mpCost && !isOnCooldown(enemy, it) }
        if (specialHeal != null) {
            val (bestU, bestPIdx) = woundedTargets.minByOrNull { it.first.parts[it.second].currentHp }!!
            part.currentMp -= specialHeal.mpCost
            markSpecialUsed(enemy, specialHeal)
            val tp = bestU.parts[bestPIdx]
            val b = tp.currentHp
            tp.currentHp = (tp.currentHp + specialHeal.healAmount).coerceAtMost(tp.maxHp)
            engine.log("  💚 [敵特殊能力/知能:${profile.label}] ${enemy.name}: 【${specialHeal.displayName}】→ ${bestU.name}(${tp.name}) HP+${specialHeal.healAmount} ($b→${tp.currentHp}/${tp.maxHp})")
            return true
        }

        if (enemy.movedThisTurn == MoveType.NORMAL) return false

        // 回復魔法（神聖魔法・操霊魔法・妖精魔法）
        val db = engine.db ?: return false
        val healSpell = magicSpecs.firstNotNullOfOrNull { spec ->
            val spells = db.searchMagics("", false).filter { m ->
                m.level <= spec.level && (m.mpCost ?: 0) <= part.currentMp &&
                    when (spec.systemKeyword) {
                        "神聖魔法" -> m.skillCategory == "基本神聖魔法" && m.name in setOf("キュア・モータリー", "キュア・インジャリー", "キュア・ハート", "キュア・ウーンズ")
                        "操霊魔法" -> m.skillCategory == "操霊魔法" && m.name in setOf("アース・ヒールII", "アース・ヒール")
                        "妖精魔法" -> m.skillCategory == "属性妖精魔法(光)" && m.name in setOf("プライマリィヒーリング", "アドバンストヒーリング", "エクステンドヒーリング", "ウィスパーヒール")
                        else -> false
                    }
            }.maxByOrNull { it.level }
            if (spells != null) spec to spells else null
        } ?: return false

        val (spec, magic) = healSpell
        val sortedWounded = woundedTargets.sortedBy { it.first.parts[it.second].currentHp }
        val maxExpand = if (hasExpandCount && profile in setOf(IntelProfile.HUMAN, IntelProfile.HIGH)) {
            (part.currentMp / (magic.mpCost ?: 3).coerceAtLeast(1)).coerceIn(1, min(3, sortedWounded.size))
        } else 1
        val targetsToHeal = sortedWounded.take(maxExpand)
        val mpCost = (magic.mpCost ?: 3) * targetsToHeal.size
        part.currentMp -= mpCost

        val ach = if (engine.useMonsterFixedValue) (spec.power + 7) else {
            val (d1, d2) = engine.roll2d6()
            if (d1 + d2 == 2) {
                engine.log("  ✨ [敵回復魔法/知能:${profile.label}] ${enemy.name}(${part.name}) の【${magic.name}】: 1ゾロ自動失敗！")
                return true
            }
            spec.power + d1 + d2
        }
        val castDesc = if (targetsToHeal.size > 1) "《魔法拡大/数×${targetsToHeal.size}》" else ""
        val badge = engine.describeMagicFormulaBadge(magic, enemy)
        engine.log("  ✨ [敵回復魔法/知能:${profile.label}] ${enemy.name}(${part.name}) は${castDesc}【${magic.name}】$badge を行使！(MP-$mpCost / 達成値:$ach)")
        for ((tU, tPIdx) in targetsToHeal) {
            val tp = tU.parts[tPIdx]
            val clean = magic.name.trim()
            val (heal, calcDesc) = when (clean) {
                "ウィスパーヒール" -> spec.power to "固定式(魔力${spec.power})=${spec.power}"
                "プライマリィヒーリング", "ヒールウォーター" -> (spec.power + 4) to "固定式(魔力${spec.power}+4)=${spec.power + 4}"
                "リッチヒール" -> (spec.power + 6) to "固定式(魔力${spec.power}+6)=${spec.power + 6}"
                "アドバンストヒーリング" -> (spec.power + 8) to "固定式(魔力${spec.power}+8)=${spec.power + 8}"
                "エクステンドヒーリング" -> (spec.power + 12) to "固定式(魔力${spec.power}+12)=${spec.power + 12}"
                else -> {
                    val k = magic.k ?: 10
                    val res = engine.calculator.calculate(k, 13, spec.power, engine.random)
                    val v = if (res.isFumble) 0 else res.totalDamage
                    v to engine.formatRatingSteps(res, k, 13, spec.power, "威力表")
                }
            }
            val b = tp.currentHp
            tp.currentHp = (tp.currentHp + heal).coerceAtMost(tp.maxHp)
            engine.log("    → ${tU.name}(${tp.name}): [$calcDesc] → HP +$heal 回復 ($b→${tp.currentHp}/${tp.maxHp})")
        }
        return true
    }

    // =========================================================================
    // 5. 敵の特殊攻撃・ブレス・眼光・射撃・突撃・呪歌/終律の実行
    // =========================================================================
    private fun parseSpecialAttacks(enemy: CombatUnit): List<MonsterSpecialAttackSpec> {
        val list = mutableListOf<MonsterSpecialAttackSpec>()
        for (ab in enemy.rawAbilities) {
            if (ab.actionType != "主動作") continue
            val rawN = ab.name.replace("▶", "").replace("〆", "").trim()
            if (rawN.contains("魔法") && rawN.contains("魔力")) continue
            if (rawN.contains("2回攻撃") || rawN.contains("3回攻撃") || rawN.contains("4回攻撃")) continue
            if (rawN in setOf("テイルスイープ", "同時攻撃", "一掃", "人間化", "魔物化", "竜化")) continue

            val d = ab.description
            val combined = "$rawN $d"

            // 回復系特殊能力
            val healMatch = Regex("HPを「?(\\d+)」?点回復").find(d)
            val achMatch = Regex("(\\d+)\\((\\d+)\\)").find(rawN)
            val baseAch = achMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: (enemy.level + 3)
            val fixedAch = achMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: (baseAch + 7)

            val resistType = when {
                rawN.contains("必中") -> "auto"
                rawN.contains("回避") -> "eva"
                rawN.contains("生命抵抗") -> "vit"
                rawN.contains("精神抵抗") -> "mnd"
                rawN == "弓" || rawN.contains("投擲") || rawN.contains("銃撃") || rawN.contains("突撃") -> "eva"
                else -> if (achMatch != null) "mnd" else "none"
            }
            if (resistType == "none" && healMatch == null && !rawN.contains("鼓舞") && !rawN.contains("呪歌")) continue

            val halfOnRes = rawN.contains("半減")
            val range = when {
                combined.contains("全エリア") || combined.contains("射程:2") || combined.contains("射程/形状:2") ||
                    combined.contains("30m") || combined.contains("20m") || combined.contains("40m") || combined.contains("50m") ||
                    rawN == "弓" || rawN.contains("銃撃") -> 2
                combined.contains("射程:1") || combined.contains("射程/形状:1") || combined.contains("10m") || rawN.contains("投擲") -> 1
                else -> 0
            }
            val maxTargets = when {
                combined.contains("すべて") || combined.contains("全員") -> 6
                combined.contains("5体") -> 5
                combined.contains("3体") -> 3
                else -> 1
            }

            val dmg2d = Regex("「?2d([+-]\\d+)?」?点").find(d)
            val dmgFixed = if (dmg2d == null) Regex("「(\\d+)」点の[^、。]*ダメージ").find(d) else null
            val partAtk = enemy.parts.firstOrNull()
            val (diceCnt, flatDmg) = when {
                dmg2d != null -> 2 to (dmg2d.groupValues.getOrNull(1)?.toIntOrNull() ?: 0)
                dmgFixed != null -> 0 to (dmgFixed.groupValues[1].toIntOrNull() ?: 3)
                rawN == "弓" || rawN.contains("銃撃") -> {
                    val (b, _) = engineParseDmg(partAtk?.damageExpr ?: "2d+2")
                    2 to b
                }
                else -> 0 to 0
            }

            val isMagDmg = combined.contains("魔法ダメージ") || rawN.contains("銃撃") || rawN.contains("終律") || rawN.contains("眼光") || rawN.contains("ブレス")
            val elem = listOf("炎", "水・氷", "風", "土", "雷", "毒", "呪い", "精神効果", "純エネルギー", "衝撃", "断空")
                .firstOrNull { combined.contains("${it}属性") } ?: ""
            val mpCost = Regex("MP\\s*(\\d+)").find(d)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val prone = d.contains("転倒")
            val lock = d.contains("主動作不可") || d.contains("行動不可") || d.contains("仮死")
            val debuff = if (rawN.contains("基本呪歌")) -1 else 0
            val nonConsec = d.contains("連続した手番には使えません")
            val maxUses = Regex("1戦闘(\\d+)回").find(d)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 99
            val reqNormalMove = d.contains("通常移動を行ったラウンドのみ")

            if (diceCnt == 0 && flatDmg == 0 && healMatch == null && !prone && !lock && debuff == 0 && !rawN.contains("鼓舞")) {
                continue
            }

            list.add(
                MonsterSpecialAttackSpec(
                    key = "sp_${ab.partScope}_$rawN",
                    partScope = ab.partScope.ifBlank { "全身" },
                    displayName = rawN.substringBefore("/").trim(),
                    baseAch = baseAch,
                    fixedAch = fixedAch,
                    resistType = resistType,
                    halfOnResist = halfOnRes,
                    rangeAreas = range,
                    maxTargets = maxTargets,
                    diceCount = diceCnt,
                    flatDmg = flatDmg,
                    isMagicDmg = isMagDmg,
                    element = elem,
                    mpCost = mpCost,
                    inflictsProne = prone,
                    inflictsActionLock = lock,
                    debuffHitEva = debuff,
                    healAmount = healMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0,
                    nonConsecutive = nonConsec,
                    maxUsesPerBattle = maxUses,
                    requiresNormalMove = reqNormalMove
                )
            )
        }
        return list
    }

    private fun engineParseDmg(expr: String): Pair<Int, String> {
        val clean = expr.replace(" ", "")
        val m = Regex("2d([+-]\\d+)?", RegexOption.IGNORE_CASE).find(clean)
        return (m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0) to clean
    }

    private fun isOnCooldown(enemy: CombatUnit, sp: MonsterSpecialAttackSpec): Boolean {
        if (enemy.abilityCooldowns.containsKey(sp.key)) return true
        if ((enemy.abilityUsesCount[sp.key] ?: 0) >= sp.maxUsesPerBattle) return true
        return false
    }

    private fun markSpecialUsed(enemy: CombatUnit, sp: MonsterSpecialAttackSpec) {
        if (sp.nonConsecutive) enemy.abilityCooldowns[sp.key] = 2
        enemy.abilityUsesCount[sp.key] = (enemy.abilityUsesCount[sp.key] ?: 0) + 1
    }

    private fun tryExecuteSpecialAttack(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        partIdx: Int,
        part: UnitPart,
        profile: IntelProfile,
        specials: List<MonsterSpecialAttackSpec>,
        movedNormally: Boolean
    ): Boolean {
        val usable = specials.filter { sp ->
            sp.healAmount == 0 &&
                part.currentMp >= sp.mpCost &&
                !isOnCooldown(enemy, sp) &&
                (!sp.requiresNormalMove || movedNormally) &&
                !(sp.displayName in setOf("弓", "銃撃") && enemy.movedThisTurn == MoveType.NORMAL)
        }
        if (usable.isEmpty()) return false

        // 仲間鼓舞能力（旗槍の鼓舞など）
        val inspire = usable.firstOrNull { it.displayName.contains("鼓舞") }
        if (inspire != null && engine.round == 1 && engine.activeEnemies().size >= 2) {
            markSpecialUsed(enemy, inspire)
            engine.activeEnemies().forEach {
                it.upsertEffect(TimedEffect("enemy_inspire", "${inspire.displayName}(命中・打撃+1)", enemy.id, 1, hitMod = 1, physDmgMod = 1))
            }
            engine.log("  🚩 [敵特殊能力] ${enemy.name}: 【${inspire.displayName}】→ 敵味方全体の命中・打撃点+1！")
            return true
        }

        // 範囲特殊攻撃はPCが2体以上射程内にいるか、近接攻撃が届かない遠距離時に優先使用
        val reachableAlliesByRange = { sp: MonsterSpecialAttackSpec ->
            engine.activeAllies().filter { abs(it.area.ordinal - enemy.area.ordinal) <= sp.rangeAreas }
        }
        val meleeReachable = engine.activeAllies().any { it.area == enemy.area }

        val chosen = usable.maxByOrNull { sp ->
            val inRange = reachableAlliesByRange(sp)
            if (inRange.isEmpty()) -999.0
            else {
                val targetCnt = min(sp.maxTargets, inRange.size)
                val avgDmg = sp.diceCount * 3.5 + sp.flatDmg + (if (sp.inflictsProne) 6 else 0) + (if (sp.inflictsActionLock) 12 else 0)
                val rangedUtility = if (!meleeReachable && sp.rangeAreas > 0) 25.0 else 0.0
                avgDmg * targetCnt + rangedUtility
            }
        } ?: return false

        val inRange = reachableAlliesByRange(chosen)
        if (inRange.isEmpty()) return false
        val avgNormalMelee = 7.0 + engineParseDmg(part.damageExpr ?: "2d").first
        val estSpecialTotal = (chosen.diceCount * 3.5 + chosen.flatDmg) * min(chosen.maxTargets, inRange.size)
        if (meleeReachable && chosen.maxTargets == 1 && !chosen.requiresNormalMove && !chosen.inflictsProne && !chosen.inflictsActionLock && estSpecialTotal < avgNormalMelee) {
            return false
        }

        val ghostWasTransparent = chosen.displayName.contains("バーストライト") &&
            enemy.effects.none { it.sourceKey == "cyk_glowing_exposed" }
        part.currentMp -= chosen.mpCost
        if (chosen.mpCost > 0 && enemy.rawAbilities.any { it.name.contains("平時透明") }) {
            enemy.upsertEffect(TimedEffect("cyk_glowing_exposed", "発光(透明解除)", enemy.id, 1))
        }
        markSpecialUsed(enemy, chosen)

        val targets = if (chosen.maxTargets > 1) {
            inRange.take(chosen.maxTargets)
        } else {
            listOf(chooseTargetByIntelligence(engine, enemy, inRange, profile, preferMagicTarget = chosen.isMagicDmg))
        }

        val ach = if (engine.useMonsterFixedValue) chosen.fixedAch
        else (chosen.baseAch + engine.roll2d6().let { it.first + it.second })

        engine.log("  🔥 [敵特殊能力/知能:${profile.label}] ${enemy.name}(${part.name}): 【${chosen.displayName}】！(達成値:${if (chosen.resistType == "auto") "必中" else "$ach"})")

        for (t in targets) {
            val tp = t.primaryPart()
            if (targets.size == 1 && chosen.rangeAreas >= 1 && chosen.resistType in setOf("vit", "mnd") &&
                engine.tryBattleDancerMaiNagashi(t, ach, false, chosen.displayName)
            ) {
                continue
            }
            val resisted = when (chosen.resistType) {
                "auto" -> false
                "eva" -> {
                    val (d1, d2) = engine.roll2d6()
                    if (d1 + d2 == 2) engine.awardPcFumbleExp(t, "特殊攻撃回避判定")
                    val eva = tp.evaBase + t.totalEvaMod(chosen.rangeAreas == 0, tp) + d1 + d2
                    d1 + d2 == 12 || eva >= ach
                }
                "vit" -> engine.resolveResistance(t, isMind = false) >= ach
                else -> engine.resolveResistance(t, isMind = true) >= ach
            }

            if (resisted && !chosen.halfOnResist) {
                engine.log("    → ${t.name}: 回避／抵抗成功！")
                continue
            }

            val effFlat = if (chosen.displayName.contains("バーストライト")) {
                if (ghostWasTransparent) 10 else 4
            } else chosen.flatDmg
            var rawDmg = effFlat
            var calcInfo = "固定式($effFlat)"
            if (chosen.diceCount == 2) {
                val (r1, r2) = engine.roll2d6()
                val dSum = r1 + r2
                rawDmg += dSum
                val signFlat = if (effFlat >= 0) "+$effFlat" else "$effFlat"
                calcInfo = "ダイス目(2d$signFlat)[($r1,$r2)=$dSum]$signFlat=$rawDmg"
            }
            if (rawDmg > 0) {
                if (resisted && chosen.halfOnResist) {
                    rawDmg = ceil(rawDmg / 2.0).toInt()
                    calcInfo += "→半減$rawDmg"
                }
                val defSub = if (chosen.isMagicDmg) t.effects.sumOf { it.magicReduce } else (tp.defPoint + t.totalDefMod() + t.effects.sumOf { it.physReduce })
                val finalDmg = engine.absorbWithBarrier(t, (rawDmg - defSub).coerceAtLeast(0))
                tp.currentHp -= finalDmg
                engine.log("    → ${t.name}: ${if (resisted) "抵抗半減 " else ""}[$calcInfo] → ${if (chosen.isMagicDmg) "魔法" else "物理"}D【$finalDmg 点】(残HP ${tp.currentHp}/${tp.maxHp})")
                engine.handlePostDamage(t, tp, enemy)
            }
            if (!resisted && !t.isDefeated()) {
                if (chosen.inflictsProne) {
                    t.isProne = true
                    engine.log("    → ${t.name} は転倒した！")
                }
                if (chosen.inflictsActionLock && !t.immuneMindEffect) {
                    t.upsertEffect(TimedEffect("sp_lock:${chosen.key}", "${chosen.displayName}(行動不能)", enemy.id, 2, isHarmful = true, actionLocked = true))
                    engine.log("    → ${t.name} は行動不能に陥った！")
                }
                if (chosen.debuffHitEva != 0) {
                    t.upsertEffect(TimedEffect("sp_deb:${chosen.key}", "${chosen.displayName}(判定${chosen.debuffHitEva})", enemy.id, 1, isHarmful = true, hitMod = chosen.debuffHitEva, evaMod = chosen.debuffHitEva))
                }
            }
        }
        return true
    }

    // =========================================================================
    // 6. 敵の魔法行使AI（状況に応じた範囲魔法・デバフ・単体攻撃魔法・魔法拡大/数）
    // =========================================================================
    private fun tryExecuteMonsterMagic(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        partIdx: Int,
        part: UnitPart,
        profile: IntelProfile,
        magicSpecs: List<MonsterMagicSpec>,
        hasExpandCount: Boolean,
        hasMagicControl: Boolean
    ): Boolean {
        val db = engine.db ?: return false
        val bestSpec = magicSpecs.maxByOrNull { it.power } ?: return false
        if (part.currentMp < 2) return false

        val allSysSpells = db.searchMagics("", false).filter { m ->
            m.level <= bestSpec.level && (m.mpCost ?: 0) in 1..part.currentMp &&
                when (bestSpec.systemKeyword) {
                    "真語魔法" -> m.skillCategory == "真語魔法"
                    "操霊魔法" -> m.skillCategory == "操霊魔法"
                    "深智魔法" -> m.skillCategory == "深智魔法"
                    "神聖魔法" -> m.skillCategory == "基本神聖魔法"
                    "魔動機術" -> m.skillCategory == "魔動機術" && !m.target.contains("弾丸")
                    "妖精魔法" -> m.skillCategory.contains("妖精魔法") && !m.skillCategory.contains("光") && !m.skillCategory.contains("特殊")
                    "森羅魔法" -> m.skillCategory == "森羅魔法"
                    "召異魔法" -> m.skillCategory == "召異魔法"
                    else -> false
                }
        }
        if (allSysSpells.isEmpty()) return false

        val alliesInFront = engine.activeAllies().filter { it.area == BasicArea.FRONTLINE }
        val enemiesInFront = engine.activeEnemies().filter { it.area == BasicArea.FRONTLINE }

        // (1) 知能:人間並み/高い は複数PCが固まっており味方巻き込みがない（または魔法制御あり）なら範囲攻撃魔法を選択
        val aoeSpells = allSysSpells.filter { engine.isOffensiveCombatMagic(it) && (it.target.contains("エリア") || it.target.contains("すべて") || it.rangeShape.contains("貫通")) }
        if (profile in setOf(IntelProfile.HUMAN, IntelProfile.HIGH) && alliesInFront.size >= 2 && (hasMagicControl || enemiesInFront.isEmpty())) {
            val bestAoe = aoeSpells.maxByOrNull { (it.k ?: (it.level * 3)) + it.level * 2 }
            if (bestAoe != null) {
                return castMonsterOffensiveSpell(engine, enemy, part, bestSpec, bestAoe, alliesInFront, profile, isAoe = true)
            }
        }

        // (2) 知能:高い/人間並み は序盤ラウンドに厄介な前衛へデバフ魔法（パラライズ / ダーク・ミスト / ブラント・ウェポン）も活用
        if (engine.round == 1 && profile in setOf(IntelProfile.HUMAN, IntelProfile.HIGH) && part.currentMp >= 12 && engine.random.nextInt(100) < 35) {
            val debuff = allSysSpells.firstOrNull { it.name in setOf("パラライズ", "ブラント・ウェポン", "ダーク・ミスト") }
            if (debuff != null) {
                val t = chooseTargetByIntelligence(engine, enemy, engine.activeAllies(), profile, preferMagicTarget = true)
                val cost = debuff.mpCost ?: 3
                part.currentMp -= cost
                val ach = if (engine.useMonsterFixedValue) (bestSpec.power + 7) else (bestSpec.power + engine.roll2d6().let { it.first + it.second })
                engine.log("  ✨ [敵妨害魔法/知能:${profile.label}] ${enemy.name}(${part.name}): 【${debuff.name}】→ ${t.name} (MP-$cost / 達成値:$ach)")
                if (engine.resolveResistance(t, isMind = true) < ach) {
                    when (debuff.name) {
                        "パラライズ" -> t.upsertEffect(TimedEffect("mag:パラライズ", "パラライズ(回避-2)", enemy.id, 18, isMagic = true, isHarmful = true, evaMod = -2))
                        "ダーク・ミスト" -> t.upsertEffect(TimedEffect("mag:ダークミスト", "ダーク・ミスト(回避-2)", enemy.id, 1, isMagic = true, isHarmful = true, evaMod = -2))
                        "ブラント・ウェポン" -> t.upsertEffect(TimedEffect("mag:ブラントW", "ブラントW(物理D-4)", enemy.id, 18, isMagic = true, isHarmful = true, physDmgMod = -4))
                    }
                    engine.log("    → ${t.name}: 抵抗失敗！【${debuff.name}】適用！")
                } else {
                    engine.log("    → ${t.name}: 抵抗成功！")
                }
                return true
            }
        }

        // (3) 単体攻撃魔法（威力表魔法・森羅2d段階表魔法・固定式魔法すべて対応、《魔法拡大/数》対応）
        val singleNukes = allSysSpells.filter { m ->
            engine.isOffensiveCombatMagic(m) && !m.target.contains("エリア") && !m.target.contains("すべて") &&
                engine.activeAllies().any { pc ->
                    val r = if (m.rangeShape.startsWith("2") || m.rangeShape.contains("2(")) 2 else if (m.rangeShape.startsWith("1") || m.rangeShape.contains("1(")) 1 else 0
                    abs(pc.area.ordinal - enemy.area.ordinal) <= r
                }
        }
        val bestNuke = singleNukes.maxByOrNull { (it.k ?: (it.level * 3)) + it.level } ?: return false
        val reachablePcs = engine.activeAllies().filter { pc ->
            val r = if (bestNuke.rangeShape.startsWith("2") || bestNuke.rangeShape.contains("2(")) 2 else if (bestNuke.rangeShape.startsWith("1") || bestNuke.rangeShape.contains("1(")) 1 else 0
            abs(pc.area.ordinal - enemy.area.ordinal) <= r
        }
        if (reachablePcs.isEmpty()) return false

        val primaryTarget = chooseTargetByIntelligence(engine, enemy, reachablePcs, profile, preferMagicTarget = true)
        val targets = if (hasExpandCount && profile in setOf(IntelProfile.HUMAN, IntelProfile.HIGH) && reachablePcs.size >= 2) {
            val maxCnt = (part.currentMp / (bestNuke.mpCost ?: 5).coerceAtLeast(1)).coerceIn(1, min(3, reachablePcs.size))
            (listOf(primaryTarget) + reachablePcs.filter { it.id != primaryTarget.id }).take(maxCnt)
        } else listOf(primaryTarget)

        return castMonsterOffensiveSpell(engine, enemy, part, bestSpec, bestNuke, targets, profile, isAoe = false)
    }

    private fun castMonsterOffensiveSpell(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        part: UnitPart,
        spec: MonsterMagicSpec,
        magic: MasterMagic,
        targets: List<CombatUnit>,
        profile: IntelProfile,
        isAoe: Boolean
    ): Boolean {
        val clean = magic.name.removePrefix("△").removeSuffix("†").removeSuffix("‡").trim()
        val mpCost = (magic.mpCost ?: 4) * (if (isAoe || clean == "ダブルストンプ") 1 else targets.size)
        if (part.currentMp < mpCost) return false
        part.currentMp -= mpCost

        var isSixZoro = false
        val ach = if (engine.useMonsterFixedValue) (spec.power + 7)
        else {
            val (d1, d2) = engine.roll2d6()
            if (d1 + d2 == 2) {
                engine.log("  ✨ ${enemy.name} の【${magic.name}】: 1ゾロ自動失敗！")
                return true
            }
            if (d1 + d2 == 12) isSixZoro = true
            spec.power + d1 + d2
        }
        val expandTag = if (!isAoe && targets.size > 1) "《魔法拡大/数×${targets.size}》" else ""
        val badge = engine.describeMagicFormulaBadge(magic, enemy)
        engine.log("  ✨ [敵攻撃魔法/知能:${profile.label}] ${enemy.name}(${part.name}): $expandTag【${magic.name}】$badge！(MP-$mpCost / 達成値:$ach)")

        val effK = if (clean == "スリーショット・ライトニング") 30 else magic.k
        val effC = magic.c ?: if (effK != null) 10 else null
        engine.resolveMagicEffectOnTargets(
            caster = enemy,
            magic = magic,
            cleanSpellName = clean,
            skKey = engine.magicSkillKeyFor(magic),
            magPwr = spec.power,
            castVal = ach,
            isSixZoro = isSixZoro,
            isAreaSpell = isAoe,
            allTargets = targets,
            preferredPartIdx = 0,
            effK = effK,
            effC = effC
        )
        return true
    }

    // =========================================================================
    // 7. 敵の近接範囲攻撃（テイルスイープ・薙ぎ払い・同時攻撃・一掃）
    // =========================================================================
    private fun tryExecuteMeleeSweep(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        partIdx: Int,
        part: UnitPart,
        profile: IntelProfile,
        decls: List<MasterMonsterAbility>,
        mains: List<MasterMonsterAbility>
    ): Boolean {
        val meleePcs = engine.activeAllies().filter { it.area == enemy.area }
        if (meleePcs.size < 2) return false

        val sweepAb = (mains + decls).firstOrNull { ab ->
            val n = ab.name
            (n.contains("テイルスイープ") || n.contains("薙ぎ払い") || n.contains("なぎ払い") || n.contains("同時攻撃") || n.contains("一掃")) &&
                !enemy.abilityCooldowns.containsKey("sweep_${ab.name}")
        } ?: return false

        if (sweepAb.description.contains("連続した手番には使えません")) {
            enemy.abilityCooldowns["sweep_${sweepAb.name}"] = 2
        }
        val maxCnt = when {
            sweepAb.name.contains("同時攻撃") || sweepAb.name.contains("一掃") -> meleePcs.size
            sweepAb.name.contains("II") || sweepAb.name.contains("Ⅱ") || sweepAb.name.contains("テイルスイープ") -> 5
            else -> 3
        }
        val targets = meleePcs.take(maxCnt)
        val cleanLabel = sweepAb.name.replace("▶", "").replace("〆", "").trim()
        val hitVal = if (engine.useMonsterFixedValue) (part.hitFixed + enemy.totalHitMod(true))
        else (part.hitBase + enemy.totalHitMod(true) + engine.roll2d6().let { it.first + it.second })

        engine.log("  🌀 [敵範囲攻撃/知能:${profile.label}] ${enemy.name}(${part.name}): 【$cleanLabel】！（対象${targets.size}名 / 命中:$hitVal）")
        val hitPcs = mutableListOf<CombatUnit>()
        for (pc in targets) {
            val tp = pc.primaryPart()
            val (e1, e2) = engine.roll2d6()
            if (e1 + e2 == 2) engine.awardPcFumbleExp(pc, "範囲攻撃回避判定")
            val evaVal = tp.evaBase + pc.totalEvaMod(true, tp) + e1 + e2
            if (e1 + e2 != 12 && (e1 + e2 == 2 || hitVal > evaVal)) {
                hitPcs.add(pc)
            } else {
                engine.log("    → ${pc.name}: 回避($evaVal)")
            }
        }
        val multiHitPen = if (hitPcs.size >= 2 && sweepAb.description.contains("-3")) -3 else 0
        for (pc in hitPcs) {
            val tp = pc.primaryPart()
            val (baseB, _) = engine.parseMonsterDmgExpr(part.damageExpr ?: "2d")
            val (r1, r2) = engine.roll2d6()
            val rawDmg = (r1 + r2 + baseB + enemy.totalPhysDmgMod() + multiHitPen).coerceAtLeast(0)
            val app = engine.absorbWithBarrier(pc, (rawDmg - tp.defPoint - pc.totalDefMod() - pc.effects.sumOf { it.physReduce }).coerceAtLeast(0))
            tp.currentHp -= app
            engine.log("    → ${pc.name}: 命中！${if (multiHitPen < 0) "(複数命中-3) " else ""}物理D【$app 点】(残HP ${tp.currentHp}/${tp.maxHp})")
            engine.handlePostDamage(pc, tp, enemy)
        }
        return true
    }

    // =========================================================================
    // 8. 部位ごとの通常攻撃・複数回攻撃・宣言能力（全力攻撃・魔力撃・痛恨撃・斬り返し・連続攻撃）
    // =========================================================================
    private fun executePartWeaponOffense(
        engine: BasicCombatEngine,
        enemy: CombatUnit,
        partIdx: Int,
        part: UnitPart,
        profile: IntelProfile,
        decls: List<MasterMonsterAbility>,
        mains: List<MasterMonsterAbility>,
        passives: List<MasterMonsterAbility>
    ): Boolean {
        val reachable = engine.activeAllies().filter { engine.canWeaponReach(enemy, it) == null }
        if (reachable.isEmpty()) return false

        // 状況に応じた宣言特技選択（複数宣言=2回にも対応）
        val maxDeclCount = if (passives.any { it.name.contains("複数宣言") }) 2 else 1
        var selectedDeclLabel = ""
        var rerollMiss = false
        var painBonus = 0
        var extraDeclDmg = 0
        var usedDecls = 0

        if (!enemy.isDeclarationLocked()) {
            // (a) 痛恨撃（リスクなしのため常時優先宣言）
            val painAb = (decls + passives).firstOrNull { it.name.contains("痛恨撃") }
            if (painAb != null) {
                painBonus = Regex("\\+(\\d+)").find(painAb.description)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 4
                if (painAb.actionType == "宣言") usedDecls += 1
            }

            // (b) 斬り返し（命中不安がある場合や低〜中HP相手に安定命中を狙う）
            val slashBack = decls.firstOrNull { it.name.contains("斬り返し") }
            if (slashBack != null && usedDecls < maxDeclCount) {
                rerollMiss = true
                usedDecls += 1
            }

            // (b2) サピンガ／イラサピンガ【〆宙返り攻撃】（近接命中+1・回避-1、連続手番不可）
            val somersault = decls.firstOrNull { it.name.contains("宙返り攻撃") }
            if (somersault != null && usedDecls < maxDeclCount && !enemy.abilityCooldowns.containsKey("宙返り攻撃")) {
                enemy.abilityCooldowns["宙返り攻撃"] = 2
                enemy.upsertEffect(TimedEffect("cyk_somersault", "宙返り攻撃(命中+1/回避-1)", enemy.id, 1, hitMod = 1, evaMod = -1))
                usedDecls += 1
                engine.log("  [敵宣言] ${enemy.name}(${part.name}): 【宙返り攻撃】(近接命中+1 / 回避-1)")
            }

            // (c) 魔力撃 / 全力攻撃 / 渾身攻撃（知能が高い場合、自身が瀕死で集中砲火を浴びる状況では回避低下リスクを控える判断も行う）
            val hpRatio = part.currentHp.toDouble() / part.maxHp.coerceAtLeast(1)
            val safeToTakeRisk = profile in setOf(IntelProfile.NONE, IntelProfile.ANIMAL, IntelProfile.LOW) || hpRatio >= 0.30 || reachable.any { it.primaryPart().currentHp <= enemy.level * 3 + 12 }

            if (safeToTakeRisk && usedDecls < maxDeclCount) {
                val magicStrikeAb = decls.firstOrNull { it.name.contains("魔力撃") }
                val powerStrikeAb = decls.firstOrNull { it.name.contains("全力攻撃") || it.name.contains("渾身攻撃") }
                if (magicStrikeAb != null) {
                    val v = Regex("\\+(\\d+)").find("${magicStrikeAb.name} ${magicStrikeAb.description}")?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: max(4, enemy.magicPower)
                    extraDeclDmg += v
                    enemy.magicStrikeActive = true
                    usedDecls += 1
                    engine.log("  [敵宣言] ${enemy.name}(${part.name}): 【魔力撃】(打撃点+$v / 抵抗-2)")
                } else if (powerStrikeAb != null) {
                    when {
                        powerStrikeAb.name.contains("Ⅲ") || powerStrikeAb.name.contains("III") -> selectedDeclLabel = "《全力攻撃Ⅲ》"
                        powerStrikeAb.name.contains("Ⅱ") || powerStrikeAb.name.contains("II") -> selectedDeclLabel = "《全力攻撃Ⅱ》"
                        powerStrikeAb.name.contains("渾身") -> {
                            extraDeclDmg += 8
                            enemy.fullAttackActive = true
                            engine.log("  [敵宣言] ${enemy.name}(${part.name}): 【渾身攻撃】(打撃点+8 / 回避-3)")
                        }
                        else -> selectedDeclLabel = "《全力攻撃Ⅰ》"
                    }
                    usedDecls += 1
                }
            }
        }

        // 攻撃回数と対象選択方式（2回攻撃&双撃 / 2回攻撃 / 3回攻撃 / 4回攻撃(無作為)）
        val multiAb = mains.firstOrNull { it.name.contains("回攻撃") }
        val strikeCount = when {
            multiAb == null -> 1
            multiAb.name.contains("4回") -> 4
            multiAb.name.contains("3回") -> 3
            else -> 2
        }
        val canRetarget = multiAb != null && (multiAb.name.contains("双撃") || multiAb.name.contains("自在"))
        val forceRandomEach = multiAb != null && multiAb.name.contains("無作為")

        if (extraDeclDmg > 0) {
            enemy.upsertEffect(TimedEffect("enemy_decl_dmg", "宣言打撃+$extraDeclDmg", enemy.id, 1, physDmgMod = extraDeclDmg))
        }

        var currentTarget = chooseTargetByIntelligence(engine, enemy, reachable, profile)
        var anyHit = false

        for (hitNum in 1..strikeCount) {
            if (engine.checkCombatEnd()) break
            val nowReachable = engine.activeAllies().filter { engine.canWeaponReach(enemy, it) == null }
            if (nowReachable.isEmpty()) break

            if (forceRandomEach) {
                currentTarget = nowReachable[engine.random.nextInt(nowReachable.size)]
            } else if (hitNum > 1 && (canRetarget || currentTarget.isDefeated())) {
                if (currentTarget.isDefeated() || profile == IntelProfile.HIGH) {
                    currentTarget = chooseTargetByIntelligence(engine, enemy, nowReachable, profile)
                }
            } else if (currentTarget.isDefeated()) {
                break
            }

            val res = engine.performWeaponAttack(
                attacker = enemy,
                intendedTarget = currentTarget,
                targetPartIdx = 0,
                attackerPartIdx = partIdx,
                declarationFeat = if (hitNum == 1) selectedDeclLabel else "",
                consumeTurnAction = false,
                rerollOnMiss = rerollMiss && hitNum == 1,
                painStrikeBonus = painBonus
            )
            if (res == "HIT") anyHit = true
        }

        // ○連続攻撃 / ○翼での追撃 / ○槍での追撃（命中または飛行中に追加1回攻撃）
        val hasChainOnHit = (decls + passives).any { it.name.contains("連続攻撃") }
        val hasFollowUp = passives.any {
            (it.name.contains("追撃") && !it.description.contains("機動飛行を使用した手番には使えません")) ||
                (it.name.contains("翼での追撃") && !enemy.abilityCooldowns.containsKey("機動飛行"))
        }
        if (!engine.checkCombatEnd() && !currentTarget.isDefeated()) {
            if (hasChainOnHit && anyHit) {
                engine.log("  ⚡ ${enemy.name}(${part.name}) の【○連続攻撃】発動！ 同じ対象にもう1撃！")
                engine.performWeaponAttack(enemy, currentTarget, 0, attackerPartIdx = partIdx, consumeTurnAction = false, painStrikeBonus = painBonus)
            } else if (hasFollowUp) {
                engine.log("  🦅 ${enemy.name}(${part.name}) の【追撃】発動！")
                engine.performWeaponAttack(enemy, currentTarget, 0, attackerPartIdx = partIdx, consumeTurnAction = false, painStrikeBonus = painBonus)
            }
        }

        enemy.effects.removeAll { it.sourceKey == "enemy_decl_dmg" }
        return true
    }
}
