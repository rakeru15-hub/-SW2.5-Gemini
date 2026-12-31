package com.example.sw25floating.combat

import com.example.sw25floating.data.MasterMagic
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 初期遭遇距離プリセット（エピックトレジャリー p.70「1.5 位置と距離の決定」）
 */
enum class ExpertEncounterPreset(val label: String, val distanceMeters: Int, val summary: String) {
    NARROW_INDOOR("狭い室内・通路 (5m)", 5, "屋内・迷宮の小部屋や狭い通路での接敵"),
    WIDE_OR_FOREST("広い室内・森・悪天候 (10m)", 10, "大広間・森林・夜間・雨雪など視界制限下"),
    STANDARD_OUTDOOR("見通しの良い屋外標準 (20m)", 20, "平原・街道・広場など標準的な屋外戦闘"),
    LONG_MOUNTED("騎乗・大型魔物・遠距離 (30m)", 30, "騎乗中(+10〜20m)や多部位大型魔物(+5〜10m)との遭遇")
}

/**
 * 熟練戦闘における円形「乱戦エリア」（エピックトレジャリー p.71「乱戦エリア範囲表」・p.76結合・p.80超過乱戦）
 */
data class ExpertSkirmishArea(
    val id: String,
    var centerX: Double,
    var centerY: Double,
    var maxPartsCap: Int = 20
) {
    fun participants(allUnits: List<CombatUnit>): List<CombatUnit> =
        allUnits.filter { it.isActiveOnField() && it.companionType != "fellow" && it.skirmishAreaId == id }

    fun totalSkirmishParts(allUnits: List<CombatUnit>): Int =
        participants(allUnits).sumOf { ExpertCombatRules.unitPartCount(it) }

    /**
     * 乱戦エリア範囲表（ET p.71）:
     * 2〜5部位 -> 半径3m / 6〜10部位 -> 半径4m / 11〜15部位 -> 半径5m / 16〜20部位(以上) -> 半径6m
     */
    fun radiusMeters(allUnits: List<CombatUnit>): Int {
        val parts = totalSkirmishParts(allUnits)
        return when {
            parts >= 16 -> 6
            parts >= 11 -> 5
            parts >= 6 -> 4
            else -> 3
        }
    }

    fun isOverCapacity(allUnits: List<CombatUnit>): Boolean =
        totalSkirmishParts(allUnits) > maxPartsCap
}

/**
 * 魔法・特殊能力の熟練戦闘ジオメトリ解析結果（射程m・形状・範囲半径m）
 */
data class ExpertSpellGeometry(
    val baseRangeMeters: Int,
    val isSelfOrigin: Boolean,
    val isTouch: Boolean,
    val shapeKind: String, // "shoot" | "point" | "pierce" | "breakthrough" | "self" | "touch"
    val aoeRadiusMeters: Int, // 0 = 個体対象, >=3 = 半径Xm空間対象
    val maxTargetsCap: Int // 例: 1エリア(半径3m)/5 -> 5 (熟練戦闘では空間内すべて対象が原則だが情報保持)
)

/**
 * 2D SRPG盤面上に描画する射程・視線・範囲（円形AoE／幅2m貫通帯）プレビュー情報
 */
data class ExpertBoardOverlayPreview(
    val originX: Double,
    val originY: Double,
    val targetX: Double,
    val targetY: Double,
    val maxRangeMeters: Int,
    val shapeKind: String, // "move" | "shoot" | "point" | "pierce" | "breakthrough" | "melee"
    val aoeRadiusMeters: Int = 0,
    val blockedReason: String? = null,
    val strayShotWarning: Boolean = false,
    val label: String = ""
)

/**
 * 2D移動＋移動妨害の解決結果
 */
data class ExpertMoveOutcome(
    val ok: Boolean,
    val errorMsg: String? = null,
    val finalX: Double = 0.0,
    val finalY: Double = 0.0,
    val actualMovedMeters: Int = 0,
    val interceptedByNames: List<String> = emptyList(),
    val logLines: List<String> = emptyList()
)

/**
 * エピックトレジャリー p.68〜81『熟練戦闘』完全準拠の空間・視線・乱戦・移動妨害・範囲計算エンジン
 */
object ExpertCombatRules {

    fun unitPartCount(u: CombatUnit): Int {
        if (u.companionType == "fellow" || !u.isActiveOnField()) return 0
        return u.parts.count { !it.isDefeated }.coerceAtLeast(1)
    }

    /**
     * ET p.69: 端数距離は切り上げ（例: 斜め 4.24m -> 5m）
     */
    fun distanceMetersCeil(x1: Double, y1: Double, x2: Double, y2: Double): Int {
        val raw = hypot(x2 - x1, y2 - y1)
        if (raw < 0.05) return 0
        return ceil(raw - 1e-6).toInt()
    }

    fun rawDistance(x1: Double, y1: Double, x2: Double, y2: Double): Double =
        hypot(x2 - x1, y2 - y1)

    /**
     * 範囲攻撃・範囲魔法におけるユニットの実効判定座標（ET p.78: 乱戦状態なら「乱戦エリアの中心座標」、独立状態なら「本人の座標」）
     */
    fun effectiveAoeCoord(u: CombatUnit, skirmishes: List<ExpertSkirmishArea>): Pair<Double, Double> {
        val skId = u.skirmishAreaId
        if (skId != null) {
            skirmishes.firstOrNull { it.id == skId }?.let { return it.centerX to it.centerY }
        }
        return u.expertX to u.expertY
    }

    fun unitDistanceCeil(
        a: CombatUnit,
        b: CombatUnit,
        skirmishes: List<ExpertSkirmishArea> = emptyList()
    ): Int {
        if (a.skirmishAreaId != null && a.skirmishAreaId == b.skirmishAreaId) return 0
        val (ax, ay) = effectiveAoeCoord(a, skirmishes)
        val (bx, by) = effectiveAoeCoord(b, skirmishes)
        return distanceMetersCeil(ax, ay, bx, by)
    }

    /**
     * 線分 AB と点 P の最短距離および線分上の最近接パラメータ t in [0, 1]
     */
    fun pointToSegmentDistanceAndParam(
        px: Double,
        py: Double,
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double
    ): Pair<Double, Double> {
        val vx = bx - ax
        val vy = by - ay
        val lenSq = vx * vx + vy * vy
        if (lenSq < 1e-9) return hypot(px - ax, py - ay) to 0.0
        val t = (((px - ax) * vx + (py - ay) * vy) / lenSq).coerceIn(0.0, 1.0)
        val cx = ax + t * vx
        val cy = ay + t * vy
        return hypot(px - cx, py - cy) to t
    }

    /**
     * 魔物DBの移動速度文字列（例: "14", "15/30(飛行)", "20(四足)", "-"）からメートル移動力を抽出
     */
    fun parseMonsterMoveMeters(moveGround: String, moveOther: String, fallbackLevel: Int): Int {
        val nums = mutableListOf<Int>()
        val re = Regex("(\\d+)")
        re.findAll(moveGround).forEach { m -> m.groupValues[1].toIntOrNull()?.let { nums.add(it) } }
        re.findAll(moveOther).forEach { m -> m.groupValues[1].toIntOrNull()?.let { nums.add(it) } }
        return nums.maxOrNull()?.coerceIn(0, 80) ?: (12 + fallbackLevel.coerceAtMost(15))
    }

    /**
     * DB武器射程文字列（例: "1(10m)", "2(30m)", "2(60m)"）および武器種別から正確な射程(m)を算出
     */
    fun parseWeaponRangeMeters(rawDbRange: String?, attackKind: String, weaponName: String, weaponCategory: String): Int {
        if (attackKind == "melee") return 0
        if (!rawDbRange.isNullOrBlank()) {
            Regex("(\\d+)\\s*m").find(rawDbRange)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        return when {
            weaponName.contains("ロングボウ") || weaponName.contains("コンポジットボウ") || weaponName.contains("バリスタ") -> 30
            weaponName.contains("スナイパー") || weaponName.contains("ライフル") || weaponName.contains("カルバリン") -> 50
            weaponName.contains("ジェザイル") -> 60
            weaponName.contains("ショートボウ") || weaponName.contains("ライトクロスボウ") || weaponName.contains("サーペンタイン") || weaponName.contains("デリンジャー") -> 20
            weaponCategory.contains("ボウ") || weaponCategory.contains("クロスボウ") -> 30
            attackKind == "gun" -> 20
            attackKind == "throw" -> 10
            else -> 20
        }
    }

    /**
     * MasterMagic の rangeShape / target から熟練戦闘の射程(m)・形状・範囲半径(m)を厳密解析
     */
    fun parseSpellGeometry(
        magic: MasterMagic,
        rangeMultiplier: Int = 1,
        areaRadiusBonusSteps: Int = 0
    ): ExpertSpellGeometry {
        val rs = magic.rangeShape.trim()
        val tg = magic.target.trim()

        val isSelf = rs.startsWith("術者") || tg == "術者"
        val isTouch = rs.startsWith("接触")
        val rawMeters = when {
            isSelf || isTouch -> 0
            rs.contains("無限") -> 999
            else -> Regex("(\\d+)\\s*m").find(rs)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: when {
                    rs.startsWith("2") -> 30
                    rs.startsWith("1") -> 10
                    else -> 0
                }
        }
        val effRange = if (rawMeters in 1..900) rawMeters * rangeMultiplier.coerceAtLeast(1) else rawMeters

        val shapeKind = when {
            rs.contains("貫通") -> "pierce"
            rs.contains("突破") -> "breakthrough"
            rs.contains("射撃") -> "shoot"
            rs.contains("起点指定") -> "point"
            isSelf -> "self"
            isTouch -> "touch"
            else -> "point"
        }

        val baseRadius = Regex("半径\\s*(\\d+)\\s*m").find(tg)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Regex("半径\\s*(\\d+)\\s*m").find(rs)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: when {
                tg.contains("2〜3エリア") || tg.contains("全エリア") -> 6
                tg.contains("1エリア") -> 3
                else -> 0
            }
        val expandedRadius = if (baseRadius > 0 && areaRadiusBonusSteps > 0) {
            baseRadius + areaRadiusBonusSteps
        } else baseRadius

        val capMatch = Regex("/\\s*(\\d+)").find(tg)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 99
        return ExpertSpellGeometry(
            baseRangeMeters = effRange,
            isSelfOrigin = isSelf,
            isTouch = isTouch,
            shapeKind = shapeKind,
            aoeRadiusMeters = expandedRadius,
            maxTargetsCap = capMatch
        )
    }

    /**
     * 初期配置：遭遇距離 D (m) に応じて味方(y<=0)・敵(y>=D)を2D座標へ自動展開（ET p.70: どの敵味方ペアも D 未満にならない）
     */
    fun deployInitial2dFormation(units: List<CombatUnit>, encounterDistanceM: Int) {
        val d = encounterDistanceM.coerceIn(3, 60).toDouble()
        val allies = units.filter { it.isAlly }
        val enemies = units.filter { !it.isAlly }

        val frontAllies = allies.filter { it.companionType != "fellow" && it.currentWeapon().attackKind == "melee" && it.magicPower <= it.level }
        val backAllies = allies.filter { it !in frontAllies }

        fun spreadX(idx: Int, total: Int): Double {
            if (total <= 1) return 0.0
            val step = 2.0
            val start = -((total - 1) * step) / 2.0
            return (start + idx * step).roundToInt().toDouble()
        }

        frontAllies.forEachIndexed { i, u ->
            u.expertX = spreadX(i, frontAllies.size)
            u.expertY = 0.0
            u.syncIntPosAndBasicArea(d)
            u.skirmishAreaId = null
        }
        backAllies.forEachIndexed { i, u ->
            u.expertX = spreadX(i, backAllies.size)
            u.expertY = if (frontAllies.isEmpty()) 0.0 else -3.0
            u.syncIntPosAndBasicArea(d)
            u.skirmishAreaId = null
        }

        val frontEnemies = enemies.filter { it.attackKind == "melee" }
        val backEnemies = enemies.filter { it !in frontEnemies }

        frontEnemies.forEachIndexed { i, e ->
            e.expertX = spreadX(i, frontEnemies.size)
            e.expertY = d
            e.syncIntPosAndBasicArea(d)
            e.skirmishAreaId = null
        }
        backEnemies.forEachIndexed { i, e ->
            e.expertX = spreadX(i, backEnemies.size)
            e.expertY = if (frontEnemies.isEmpty()) d else d + 3.0
            e.syncIntPosAndBasicArea(d)
            e.skirmishAreaId = null
        }
    }

    fun CombatUnit.syncIntPosAndBasicArea(encounterDist: Double = 20.0) {
        this.posX = this.expertX.roundToInt()
        this.posY = this.expertY.roundToInt()
        this.area = when {
            this.skirmishAreaId != null -> BasicArea.FRONTLINE
            this.expertY <= 2.0 -> BasicArea.ALLY_BACK
            this.expertY >= encounterDist - 2.0 -> BasicArea.ENEMY_BACK
            else -> BasicArea.FRONTLINE
        }
    }

    /**
     * 乱戦エリアの整合性維持（ET p.71〜81）：
     * - 気絶・撃破・睡眠状態になったユニットは即座に独立状態へ移行
     * - 片側陣営のみになった乱戦エリアは即座に消滅し、残存者は独立状態へ戻る
     * - 一方の乱戦エリアの中心が他方の乱戦エリア半径内に入った場合、中間点で「結合」（ET p.76）
     */
    fun reconcileSkirmishAreas(
        units: List<CombatUnit>,
        skirmishes: MutableList<ExpertSkirmishArea>,
        logFn: ((String) -> Unit)? = null
    ) {
        // 1. 戦闘不能・睡眠・フェローは乱戦状態から外れて独立状態へ
        for (u in units) {
            val sleeping = u.effects.any { it.label.contains("睡眠") }
            if (u.skirmishAreaId != null && (!u.isActiveOnField() || sleeping || u.companionType == "fellow")) {
                u.skirmishAreaId = null
            }
        }

        // 2. 結合チェック（ET p.76: 一方の中心座標がもう一方の乱戦エリア半径内に入ったら中間点で結合）
        var mergedAny = true
        while (mergedAny) {
            mergedAny = false
            outer@ for (i in skirmishes.indices) {
                for (j in i + 1 until skirmishes.size) {
                    val a = skirmishes[i]
                    val b = skirmishes[j]
                    val ra = a.radiusMeters(units).toDouble()
                    val rb = b.radiusMeters(units).toDouble()
                    val dist = rawDistance(a.centerX, a.centerY, b.centerX, b.centerY)
                    if (dist <= max(ra, rb) + 1e-6) {
                        val midX = ((a.centerX + b.centerX) / 2.0 * 2.0).roundToInt() / 2.0
                        val midY = ((a.centerY + b.centerY) / 2.0 * 2.0).roundToInt() / 2.0
                        a.centerX = midX
                        a.centerY = midY
                        a.maxPartsCap = max(a.maxPartsCap, b.maxPartsCap)
                        units.filter { it.skirmishAreaId == b.id }.forEach { it.skirmishAreaId = a.id }
                        skirmishes.removeAt(j)
                        logFn?.invoke("  ⚔ 2つの乱戦エリアが接近し、中間座標 (${fmtCoord(midX)}, ${fmtCoord(midY)}) で1つの乱戦エリアに【結合】しました！（ET p.76）")
                        mergedAny = true
                        break@outer
                    }
                }
            }
        }

        // 3. 敵対陣営がいなくなった乱戦エリアは消滅、有効な乱戦エリアの参加者は中心座標へ同期
        val toRemove = mutableListOf<ExpertSkirmishArea>()
        for (sk in skirmishes) {
            val members = sk.participants(units)
            val hasAlly = members.any { it.isAlly }
            val hasEnemy = members.any { !it.isAlly }
            if (!hasAlly || !hasEnemy || members.size < 2) {
                members.forEach { it.skirmishAreaId = null }
                toRemove.add(sk)
                if (members.isNotEmpty()) {
                    logFn?.invoke("  🔓 座標 (${fmtCoord(sk.centerX)}, ${fmtCoord(sk.centerY)}) の乱戦エリアが解消され、独立状態へ戻りました。")
                }
            } else {
                members.forEach {
                    it.expertX = sk.centerX
                    it.expertY = sk.centerY
                    it.posX = sk.centerX.roundToInt()
                    it.posY = sk.centerY.roundToInt()
                    it.area = BasicArea.FRONTLINE
                }
            }
        }
        skirmishes.removeAll(toRemove)
    }

    /**
     * 近接攻撃・接触効果・移動妨害により2ユニット間で乱戦発生／参加（ET p.71, p.77）
     */
    fun engageInSkirmish(
        actor: CombatUnit,
        target: CombatUnit,
        units: List<CombatUnit>,
        skirmishes: MutableList<ExpertSkirmishArea>,
        logFn: ((String) -> Unit)? = null
    ) {
        if (actor.companionType == "fellow" || target.companionType == "fellow") return
        if (actor.isAlly == target.isAlly) return
        if (!actor.isActiveOnField() || !target.isActiveOnField()) return

        val actorSk = actor.skirmishAreaId?.let { id -> skirmishes.firstOrNull { it.id == id } }
        val targetSk = target.skirmishAreaId?.let { id -> skirmishes.firstOrNull { it.id == id } }

        when {
            actorSk != null && targetSk != null -> {
                if (actorSk.id != targetSk.id) {
                    val midX = ((actorSk.centerX + targetSk.centerX) / 2.0 * 2.0).roundToInt() / 2.0
                    val midY = ((actorSk.centerY + targetSk.centerY) / 2.0 * 2.0).roundToInt() / 2.0
                    actorSk.centerX = midX
                    actorSk.centerY = midY
                    units.filter { it.skirmishAreaId == targetSk.id }.forEach { it.skirmishAreaId = actorSk.id }
                    skirmishes.remove(targetSk)
                    logFn?.invoke("  ⚔ 乱戦エリア同士が接触し (${fmtCoord(midX)}, ${fmtCoord(midY)}) で結合しました！")
                }
            }
            targetSk != null -> {
                actor.skirmishAreaId = targetSk.id
                actor.expertX = targetSk.centerX
                actor.expertY = targetSk.centerY
                logFn?.invoke("  ⚔ ${actor.name} が既存の乱戦エリア（半径${targetSk.radiusMeters(units)}m）に参加し【乱戦状態】になりました！")
            }
            actorSk != null -> {
                target.skirmishAreaId = actorSk.id
                target.expertX = actorSk.centerX
                target.expertY = actorSk.centerY
                logFn?.invoke("  ⚔ 独立状態だった ${target.name} が乱戦中心 (${fmtCoord(actorSk.centerX)}, ${fmtCoord(actorSk.centerY)}) へ巻き込まれ【乱戦状態】になりました！（ET p.77）")
            }
            else -> {
                val cx = target.expertX
                val cy = target.expertY
                val newId = "sk_${System.nanoTime()}"
                val newSk = ExpertSkirmishArea(id = newId, centerX = cx, centerY = cy)
                skirmishes.add(newSk)
                actor.skirmishAreaId = newId
                target.skirmishAreaId = newId
                actor.expertX = cx; actor.expertY = cy
                logFn?.invoke("  ⚔ 座標 (${fmtCoord(cx)}, ${fmtCoord(cy)}) に新たな【乱戦エリア（半径${newSk.radiusMeters(units)}m）】が発生！（${actor.name} ＆ ${target.name}）")
            }
        }
        reconcileSkirmishAreas(units, skirmishes, logFn)
    }

    /**
     * 熟練戦闘における視線・遮蔽チェック（ET p.73「遮蔽」）：
     * 1. 乱戦エリアを「はさんで向こう」への遠隔攻撃・射撃魔法は不可（《鷹の目》で無視）
     *    ※ 乱戦エリアの外から、その乱戦エリア内のキャラクターを狙うのは遮蔽にならない！
     * 2. 独立状態の敵キャラクターの周囲「半径1m」を通過する射線は遮蔽となり不可（《鷹の目》で無視）
     *    ※ 味方キャラクターは遮蔽にならない！
     */
    fun checkLineOfSightCover(
        attacker: CombatUnit,
        targetX: Double,
        targetY: Double,
        targetUnit: CombatUnit?,
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>
    ): String? {
        if (attacker.hasHawkEye || attacker.hasFeat("鷹の目")) return null
        val ax = attacker.expertX
        val ay = attacker.expertY
        val totalLen = rawDistance(ax, ay, targetX, targetY)
        if (totalLen < 0.5) return null

        // 1. 乱戦エリアをはさんで向こうへの射線チェック
        for (sk in skirmishes) {
            if (attacker.skirmishAreaId == sk.id) continue
            if (targetUnit != null && targetUnit.skirmishAreaId == sk.id) continue
            val rad = sk.radiusMeters(units).toDouble()
            // ターゲット自体がその乱戦エリア円の内部にいる独立ユニットの場合は「乱戦の向こう」ではない
            if (rawDistance(targetX, targetY, sk.centerX, sk.centerY) <= rad + 0.05) continue
            val (perpDist, t) = pointToSegmentDistanceAndParam(sk.centerX, sk.centerY, ax, ay, targetX, targetY)
            if (t in 0.02..0.98 && perpDist <= rad - 0.05) {
                return "射線上に乱戦エリア（中心 ${fmtCoord(sk.centerX)},${fmtCoord(sk.centerY)} / 半径${rad.toInt()}m）が遮蔽となっています（《鷹の目》が必要：ET p.73）。"
            }
        }

        // 2. 独立状態の敵キャラクター（半径1m）による遮蔽チェック
        for (e in units) {
            if (!e.isActiveOnField() || e.companionType == "fellow") continue
            if (e.isAlly == attacker.isAlly) continue // 味方は遮蔽にならない（ET p.73）
            if (e.id == targetUnit?.id) continue
            if (e.skirmishAreaId != null) continue // 乱戦状態の敵は上の乱戦エリア遮蔽で判定済み
            val (perpDist, t) = pointToSegmentDistanceAndParam(e.expertX, e.expertY, ax, ay, targetX, targetY)
            if (t in 0.03..0.97 && perpDist <= 1.0) {
                return "射線上に敵「${e.name}」（半径1m圏）が立ち塞がり遮蔽となっています（《鷹の目》が必要：ET p.73）。"
            }
        }
        return null
    }

    /**
     * 誤射（ET p.73）の発生チェック＆対象抽選：
     * 乱戦エリアの外から乱戦エリア内（または複数ユニット同座標）へ遠隔攻撃／形状:射撃魔法を行う際、
     * 《ターゲッティング》がなければ無作為に対象を決定する。
     */
    fun resolveStrayShotTargetIfApplicable(
        attacker: CombatUnit,
        intendedTarget: CombatUnit,
        units: List<CombatUnit>,
        random: Random
    ): Pair<CombatUnit, Boolean> {
        if (attacker.hasTargeting || attacker.hasFeat("ターゲッティング")) return intendedTarget to false
        val targetSkId = intendedTarget.skirmishAreaId
        if (targetSkId != null && attacker.skirmishAreaId != targetSkId) {
            val pool = units.filter { it.isActiveOnField() && it.companionType != "fellow" && it.skirmishAreaId == targetSkId }
            if (pool.size > 1) {
                return pool[random.nextInt(pool.size)] to true
            }
        }
        val coLocated = units.filter {
            it.isActiveOnField() && it.companionType != "fellow" &&
                rawDistance(it.expertX, it.expertY, intendedTarget.expertX, intendedTarget.expertY) < 0.4
        }
        if (coLocated.size > 1 && rawDistance(attacker.expertX, attacker.expertY, intendedTarget.expertX, intendedTarget.expertY) >= 0.5) {
            return coLocated[random.nextInt(coLocated.size)] to true
        }
        return intendedTarget to false
    }

    /**
     * 円形範囲（半径Xm）に含まれる対象ユニットを抽出（ET p.78：乱戦状態は乱戦エリアの中心座標で判定！）
     */
    fun collectCircularAoeTargets(
        caster: CombatUnit,
        centerX: Double,
        centerY: Double,
        radiusMeters: Int,
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>,
        excludeSide: Boolean? = null // true = 味方除外, false = 敵除外, null = すべて巻き込む
    ): List<CombatUnit> {
        val r = radiusMeters.toDouble() + 0.05
        return units.filter { u ->
            if (!u.isActiveOnField() || u.companionType == "fellow") return@filter false
            if (excludeSide == true && u.isAlly == caster.isAlly) return@filter false
            if (excludeSide == false && u.isAlly != caster.isAlly) return@filter false
            val (ux, uy) = effectiveAoeCoord(u, skirmishes)
            rawDistance(centerX, centerY, ux, uy) <= r
        }
    }

    /**
     * 「形状：貫通」「形状：突破」（幅2m＝中心線から左右1mの長方形領域、ET p.73）の対象解決！
     * - プライマリ対象（または〈逃さずの眼鏡〉指定1体）は確定で巻き込む
     * - 領域内の他キャラクターは 1d6 を振り、1〜3（〈幸運の羽〉所持者は 1〜2）で対象に含まれる
     * - 《魔法制御》があれば任意のキャラクター（味方など）を事前除外可能
     */
    fun resolvePiercingCorridorTargets(
        caster: CombatUnit,
        originX: Double,
        originY: Double,
        endX: Double,
        endY: Double,
        primaryTarget: CombatUnit?,
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>,
        useControlExcludeAllies: Boolean,
        hasNoEscapeGlasses: Boolean,
        random: Random,
        logFn: (String) -> Unit
    ): List<CombatUnit> {
        val hitList = mutableListOf<CombatUnit>()
        var glassesUsed = false

        for (u in units) {
            if (!u.isActiveOnField() || u.companionType == "fellow") continue
            if (u.id == caster.id) continue
            if (primaryTarget != null && u.id == primaryTarget.id) {
                hitList.add(u)
                continue
            }
            val (ux, uy) = effectiveAoeCoord(u, skirmishes)
            val (perpDist, t) = pointToSegmentDistanceAndParam(ux, uy, originX, originY, endX, endY)
            if (t in 0.0..1.0 && perpDist <= 1.05) {
                if (useControlExcludeAllies && u.isAlly == caster.isAlly) {
                    logFn("  ✨ 《魔法制御》により幅2m射線内の味方 ${u.name} を対象から除外！")
                    continue
                }
                if (hasNoEscapeGlasses && !glassesUsed && u.isAlly != caster.isAlly) {
                    glassesUsed = true
                    hitList.add(u)
                    logFn("  👓 〈逃さずの眼鏡〉効果発動！射線内の ${u.name} を1d判定なしで確実に対象へ追加！（ET p.140）")
                    continue
                }
                val hasLuckyFeather = u.hasLuckyFeatherItem
                val threshold = if (hasLuckyFeather) 2 else 3
                val d = random.nextInt(1, 7)
                val featherNote = if (hasLuckyFeather) "〈幸運の羽:1〜2のみ被弾〉" else "1〜3で被弾"
                if (d <= threshold) {
                    hitList.add(u)
                    logFn("  ⚡ 貫通射線(幅2m)内の ${u.name}: 1d=[$d] ($featherNote) → 【巻き込まれ発生！】")
                } else {
                    logFn("  💨 貫通射線(幅2m)内の ${u.name}: 1d=[$d] ($featherNote) → 回避（対象外）")
                }
            }
        }
        return hitList.distinctBy { it.id }
    }

    /**
     * 熟練戦闘における2D移動＆「移動妨害」（ET p.70, 72, 74〜75, 80〜81）の一括解決
     */
    fun execute2dMovement(
        mover: CombatUnit,
        moveType: MoveType,
        destX: Double,
        destY: Double,
        units: List<CombatUnit>,
        skirmishes: MutableList<ExpertSkirmishArea>,
        ignoreInterception: Boolean = false
    ): ExpertMoveOutcome {
        val logs = mutableListOf<String>()
        if (mover.companionType == "fellow") {
            mover.expertX = destX
            mover.expertY = destY
            mover.movedThisTurn = moveType
            return ExpertMoveOutcome(true, finalX = destX, finalY = destY, actualMovedMeters = 0, logLines = listOf("  🤝 ${mover.name}: (${fmtCoord(destX)}, ${fmtCoord(destY)}) へ同行移動"))
        }
        if (mover.isActionLocked()) {
            return ExpertMoveOutcome(false, "行動不能状態のため移動できません。")
        }
        if (mover.geographDeployed && moveType != MoveType.LIMITED) {
            return ExpertMoveOutcome(false, "〈ジオグラフ〉展開中は「制限移動(3m)」しか行えません。")
        }
        if (moveType == MoveType.FULL && (mover.enhancerUsedThisTurn || mover.alchemyUsedThisTurn)) {
            return ExpertMoveOutcome(false, "練技または賦術を使用した手番には「全力移動」を選択できません。")
        }
        if (mover.movedThisTurn != MoveType.NONE) {
            return ExpertMoveOutcome(false, "この手番は既に移動済みです（${mover.movedThisTurn.label}）。")
        }

        val maxMeters = when (moveType) {
            MoveType.LIMITED -> min(3, mover.moveSpeedMeters)
            MoveType.NORMAL -> mover.moveSpeedMeters
            MoveType.FULL -> mover.moveSpeedMeters * 3
            MoveType.NONE -> 0
        }

        val startX = mover.expertX
        val startY = mover.expertY
        val reqMeters = distanceMetersCeil(startX, startY, destX, destY)
        if (reqMeters > maxMeters) {
            return ExpertMoveOutcome(false, "${moveType.label}の上限は ${maxMeters}m です（指定地点まで ${reqMeters}m）。")
        }

        val hasShadowRun = ignoreInterception || mover.hasFeat("影走り")
        val moverParts = unitPartCount(mover)

        // 1. 現在「乱戦状態」にある場合の離脱可否チェック（ET p.72, p.75, p.81）
        val currentSk = mover.skirmishAreaId?.let { id -> skirmishes.firstOrNull { it.id == id } }
        if (currentSk != null && reqMeters > 0) {
            val rad = currentSk.radiusMeters(units).toDouble()
            val alliedSkirmishPartsExSelf = currentSk.participants(units)
                .filter { it.isAlly == mover.isAlly && it.id != mover.id }
                .sumOf { unitPartCount(it) }
            val allEnemyPartsInArea = units.filter {
                it.isActiveOnField() && it.companionType != "fellow" && it.isAlly != mover.isAlly &&
                    (it.skirmishAreaId == currentSk.id || rawDistance(it.expertX, it.expertY, currentSk.centerX, currentSk.centerY) <= rad + 0.05)
            }.sumOf { unitPartCount(it) }

            val outnumberDisengage = allEnemyPartsInArea > 0 && alliedSkirmishPartsExSelf > allEnemyPartsInArea * 2
            val overCapEmergencyFullMove = currentSk.isOverCapacity(units) && moveType == MoveType.FULL
            if (!mover.withdrawPrepared && !hasShadowRun && !outnumberDisengage && !overCapEmergencyFullMove) {
                return ExpertMoveOutcome(
                    false,
                    "乱戦状態からは移動できません（前手番の「離脱準備」、《影走り》、味方乱戦部位(${alliedSkirmishPartsExSelf})＞敵全部位(${allEnemyPartsInArea})×2、または超過乱戦からの全力移動が必要：ET p.72/75）。"
                )
            }
            if (reqMeters.toDouble() <= rad && rawDistance(destX, destY, currentSk.centerX, currentSk.centerY) <= rad) {
                logs.add("  🔓 ${mover.name} は乱戦エリアから離脱し、エリア内の独立状態へ移行します。")
            } else {
                logs.add("  🔓 ${mover.name} が乱戦エリア（半径${rad.toInt()}m）から離脱！")
            }
            mover.skirmishAreaId = null
            mover.withdrawPrepared = false
            reconcileSkirmishAreas(units, skirmishes, { logs.add(it) })
        } else if (reqMeters == 0) {
            mover.movedThisTurn = moveType
            if (moveType == MoveType.FULL) {
                mover.fullMovePenalty = true
                mover.remainingMainActions = 0
                mover.hasActed = true
            }
            logs.add("  👣 ${mover.name}: その場で${moveType.label}（座標 ${fmtCoord(startX)}, ${fmtCoord(startY)}）")
            return ExpertMoveOutcome(true, finalX = startX, finalY = startY, actualMovedMeters = 0, logLines = logs)
        }

        var finalX = destX
        var finalY = destY
        val interceptors = mutableListOf<CombatUnit>()

        // 2. 移動経路上の「移動妨害」判定（《影走り》がない場合、ET p.74〜75）
        if (!hasShadowRun && reqMeters > 0) {
            // (A) 既存の乱戦エリアを通過・脱出する際の移動妨害（ET p.75表：通過・脱出は (自身+味方乱戦部位) > 敵全部位×2 でない限り妨害可能）
            for (sk in skirmishes.toList()) {
                if (sk.id == currentSk?.id) continue
                val rad = sk.radiusMeters(units).toDouble()
                val (perpDist, t) = pointToSegmentDistanceAndParam(sk.centerX, sk.centerY, startX, startY, destX, destY)
                if (perpDist <= rad + 0.05 && t > 0.01) {
                    val enemiesInSk = sk.participants(units).filter { it.isAlly != mover.isAlly }
                    if (enemiesInSk.isNotEmpty()) {
                        val allySkParts = sk.participants(units).filter { it.isAlly == mover.isAlly }.sumOf { unitPartCount(it) }
                        val allEnemyParts = units.filter {
                            it.isActiveOnField() && it.companionType != "fellow" && it.isAlly != mover.isAlly &&
                                (it.skirmishAreaId == sk.id || rawDistance(it.expertX, it.expertY, sk.centerX, sk.centerY) <= rad + 0.05)
                        }.sumOf { unitPartCount(it) }
                        if (moverParts + allySkParts <= allEnemyParts * 2) {
                            finalX = sk.centerX
                            finalY = sk.centerY
                            interceptors.addAll(enemiesInSk)
                            mover.skirmishAreaId = sk.id
                            logs.add("  🛑 【移動妨害】乱戦エリア（半径${rad.toInt()}m）を通過しようとした ${mover.name} を ${enemiesInSk.first().name} らが阻止！乱戦エリアへ引きずり込まれた！（ET p.75）")
                            break
                        }
                    }
                }
            }

            // (B) 乱戦エリア外の独立状態の敵による移動妨害（ET p.74: 制限移動3m［《足さばき》所持者は通常移動］で経路上へ到達でき、部位数×2 >= 移動者部位数）
            if (interceptors.isEmpty()) {
                val freeEnemies = units.filter {
                    it.isActiveOnField() && it.companionType != "fellow" &&
                        it.isAlly != mover.isAlly && it.skirmishAreaId == null && !it.isActionLocked()
                }
                if (freeEnemies.isNotEmpty()) {
                    val steps = max(1, (rawDistance(startX, startY, destX, destY) * 2.0).roundToInt())
                    for (s in 1..steps) {
                        val ratio = s.toDouble() / steps.toDouble()
                        val px = startX + (destX - startX) * ratio
                        val py = startY + (destY - startY) * ratio
                        // 既存の乱戦エリア内では新たな外部移動妨害は発生しない（ET p.74）
                        val insideExistingSk = skirmishes.any { sk ->
                            rawDistance(px, py, sk.centerX, sk.centerY) <= sk.radiusMeters(units).toDouble()
                        }
                        if (insideExistingSk) continue

                        // もし移動者の目的地そのものに敵がいるなら接敵なので終点で合流
                        val reachingEnemies = freeEnemies.filter { e ->
                            val reach = if (e.hasFeat("足さばき") || e.rawAbilities.any { a -> a.name.contains("足さばき") }) {
                                e.moveSpeedMeters
                            } else {
                                min(3, e.moveSpeedMeters)
                            }
                            // 敵の知能が後衛術師で既に距離を取っている場合は自ら前に出て移動妨害しない
                            val wantsToIntercept = e.attackKind == "melee" || rawDistance(e.expertX, e.expertY, px, py) < 0.8
                            wantsToIntercept && distanceMetersCeil(e.expertX, e.expertY, px, py) <= reach
                        }
                        val totalInterceptorParts = reachingEnemies.sumOf { unitPartCount(it) }
                        if (reachingEnemies.isNotEmpty() && totalInterceptorParts * 2 >= moverParts) {
                            finalX = (px * 2.0).roundToInt() / 2.0
                            finalY = (py * 2.0).roundToInt() / 2.0
                            interceptors.addAll(reachingEnemies)
                            val newSkId = "sk_${System.nanoTime()}"
                            val newSk = ExpertSkirmishArea(id = newSkId, centerX = finalX, centerY = finalY)
                            skirmishes.add(newSk)
                            mover.skirmishAreaId = newSkId
                            reachingEnemies.forEach { e ->
                                e.expertX = finalX
                                e.expertY = finalY
                                e.skirmishAreaId = newSkId
                            }
                            val names = reachingEnemies.joinToString("・") { it.name }
                            if (s < steps) {
                                logs.add("  🛑 【移動妨害】$names が経路上の座標 (${fmtCoord(finalX)}, ${fmtCoord(finalY)}) へ踏み込み、${mover.name} の移動を妨害して乱戦に持ち込んだ！（ET p.74）")
                            } else {
                                logs.add("  ⚔ ${mover.name} が座標 (${fmtCoord(finalX)}, ${fmtCoord(finalY)}) で $names と接敵し、乱戦エリアを形成！")
                            }
                            break
                        }
                    }
                }
            }
        }

        val actualDist = distanceMetersCeil(startX, startY, finalX, finalY)
        mover.expertX = finalX
        mover.expertY = finalY
        mover.actualMovedMetersThisTurn = actualDist
        mover.movedThisTurn = moveType
        if (moveType == MoveType.FULL) {
            mover.fullMovePenalty = true
            mover.remainingMainActions = 0
            mover.hasActed = true
        }
        reconcileSkirmishAreas(units, skirmishes, { logs.add(it) })
        units.forEach { it.syncIntPosAndBasicArea() }

        logs.add(
            0,
            "  👣 ${mover.name}: ${moveType.label} (${fmtCoord(startX)},${fmtCoord(startY)}) → (${fmtCoord(finalX)},${fmtCoord(finalY)}) [実移動 ${actualDist}m]" +
                if (moveType == MoveType.FULL) "（次手番まで回避-4・主動作不可）" else ""
        )

        return ExpertMoveOutcome(
            ok = true,
            finalX = finalX,
            finalY = finalY,
            actualMovedMeters = actualDist,
            interceptedByNames = interceptors.map { it.name },
            logLines = logs
        )
    }

    /**
     * PCによる不意打ち判定（ET p.80）：
     * - 味方全員が隠密判定（スカウトorレンジャー＋敏捷度B、制限移動/移動なし+2、全力移動-4）
     * - 敵全員が危険感知判定（先制値基準、距離10m以内+4 / 11〜20m+2 / 21〜30m±0 / 31m以上-2）
     * - PC側の最小達成値 > 敵側の最大達成値 なら「不意打ち成功」（第1ラウンド敵は回避・移動・行動不可！）
     */
    fun executePcAmbushCheck(
        units: List<CombatUnit>,
        encounterDistM: Int,
        pcMoveBonus: Int, // +2 (制限移動/待機), 0 (通常移動), -4 (全力移動)
        useEnemyFixed: Boolean,
        random: Random,
        onFumble: (CombatUnit) -> Unit
    ): Pair<Boolean, List<String>> {
        val logs = mutableListOf<String>()
        val pcs = units.filter { it.isAlly && it.isActiveOnField() && it.companionType != "fellow" }
        val foes = units.filter { !it.isAlly && it.isActiveOnField() }
        if (pcs.isEmpty() || foes.isEmpty()) return false to listOf("不意打ち対象がいません。")

        val distMod = when {
            encounterDistM <= 10 -> 4
            encounterDistM <= 20 -> 2
            encounterDistM <= 30 -> 0
            else -> -2
        }
        logs.add("--- 🥷 【PCによる不意打ち判定（ET p.80 / 距離${encounterDistM}m: 敵危険感知${if (distMod >= 0) "+$distMod" else "$distMod"}）】 ---")

        var minPcAch = Int.MAX_VALUE
        for (pc in pcs) {
            val stealthLv = max(pc.skillLv("lvSco"), pc.skillLv("lvRan"))
            val armorStealthPen = if (pc.hasMetalArmor) -4 else 0
            val d1 = random.nextInt(1, 7)
            val d2 = random.nextInt(1, 7)
            val sum = d1 + d2
            val ach = if (sum == 2) {
                onFumble(pc)
                -50
            } else {
                stealthLv + pc.agiB + pcMoveBonus + armorStealthPen + sum
            }
            minPcAch = min(minPcAch, ach)
            logs.add("  🥷 ${pc.name} 隠密判定: 基準${stealthLv + pc.agiB + pcMoveBonus + armorStealthPen}+($d1,$d2) = ${if (sum == 2) "1ゾロ自動失敗" else ach.toString()}")
        }

        var maxEnemyAch = Int.MIN_VALUE
        for (foe in foes) {
            val senseBase = (foe.initiativeBase - 2).coerceAtLeast(foe.level) + distMod
            val ach = if (useEnemyFixed) {
                senseBase + 7
            } else {
                val d1 = random.nextInt(1, 7)
                val d2 = random.nextInt(1, 7)
                if (d1 + d2 == 2) -40 else senseBase + d1 + d2
            }
            maxEnemyAch = max(maxEnemyAch, ach)
            logs.add("  👁 ${foe.name} 危険感知: 達成値 $ach")
        }

        val success = minPcAch > maxEnemyAch && minPcAch > -40
        if (success) {
            logs.add("  🌟 【不意打ち大成功！】（PC最小 $minPcAch ＞ 敵最大 $maxEnemyAch）→ PC陣営が自動先攻＆第1ラウンド敵全員は行動不能・回避不可！")
        } else {
            logs.add("  ⚠ 不意打ち失敗（PC最小 $minPcAch ≦ 敵最大 $maxEnemyAch）→ 通常の魔物知識・先制判定へ移行します。")
        }
        return success to logs
    }

    fun fmtCoord(v: Double): String {
        val rounded = (v * 2.0).roundToInt() / 2.0
        return if (rounded == rounded.toInt().toDouble()) "${rounded.toInt()}m" else "${rounded}m"
    }
}
