package com.example.sw25floating.combat

import com.example.sw25floating.data.MasterMagic
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 1ヘクス ＝ 1m のアキシャル（軸）ヘクス座標 (q, r)［キューブ座標 s = -q - r］
 * - 隣接する6方向すべてのヘクスへの移動が厳密に「1ヘクス ＝ 1m」となる直感的なSRPGヘクス座標系
 */
data class HexCoord(val q: Int, val r: Int) {
    val s: Int get() = -q - r

    /**
     * 中心間距離 = 1.0m の尖頭（Pointy-Top）ヘクス平面における実メートル直交座標 (mx, my)
     * （視線遮蔽・幅2m貫通射線の幾何判定に使用）
     */
    fun toMeterCartesian(): Pair<Double, Double> {
        val mx = q + 0.5 * r
        val my = (SQRT3 / 2.0) * r
        return mx to my
    }

    override fun toString(): String = "($q,$r)"

    companion object {
        val SQRT3: Double = sqrt(3.0)

        val DIRECTIONS_6: List<HexCoord> = listOf(
            HexCoord(+1, 0),
            HexCoord(+1, -1),
            HexCoord(0, -1),
            HexCoord(-1, 0),
            HexCoord(-1, +1),
            HexCoord(0, +1)
        )

        /**
         * 2つのヘクス間の最短ステップ距離（1ヘクス ＝ 1m）
         */
        fun distance(q1: Int, r1: Int, q2: Int, r2: Int): Int {
            val dq = q1 - q2
            val dr = r1 - r2
            val ds = (q1 + r1) - (q2 + r2)
            return (abs(dq) + abs(dr) + abs(ds)) / 2
        }

        fun distance(a: HexCoord, b: HexCoord): Int = distance(a.q, a.r, b.q, b.r)

        /**
         * 連続値のアキシャル座標 (qf, rf) を最近傍の整数ヘクス座標へ厳密丸め（グリッド完全吸着用）
         */
        fun axialRound(qf: Double, rf: Double): HexCoord {
            val sf = -qf - rf
            var rq = qf.roundToInt()
            var rr = rf.roundToInt()
            val rs = sf.roundToInt()

            val qDiff = abs(rq - qf)
            val rDiff = abs(rr - rf)
            val sDiff = abs(rs - sf)

            if (qDiff > rDiff && qDiff > sDiff) {
                rq = -rr - rs
            } else if (rDiff > sDiff) {
                rr = -rq - rs
            }
            return HexCoord(rq, rr)
        }

        /**
         * 実メートル直交座標 (mx, my) から整数ヘクス座標へ変換
         */
        fun fromMeterCartesian(mx: Double, my: Double): HexCoord {
            val rf = my / (SQRT3 / 2.0)
            val qf = mx - 0.5 * rf
            return axialRound(qf, rf)
        }

        /**
         * 始点 (q0, r0) から終点 (q1, r1) までの 1ヘクス(1m)刻みの最短ヘクス経路リスト（始点含む N+1 要素）を生成
         */
        fun buildStepPath(q0: Int, r0: Int, q1: Int, r1: Int): List<HexCoord> {
            val n = distance(q0, r0, q1, r1)
            if (n == 0) return listOf(HexCoord(q0, r0))
            val out = ArrayList<HexCoord>(n + 1)
            val s0 = -q0 - r0
            val s1 = -q1 - r1
            for (i in 0..n) {
                val t = i.toDouble() / n.toDouble()
                // 境界上のタイブレークぶれを防ぐ微小オフセット
                val qf = q0 + (q1 - q0) * t + 1e-6
                val rf = r0 + (r1 - r0) * t + 1e-6
                val sf = s0 + (s1 - s0) * t - 2e-6
                var rq = qf.roundToInt()
                var rr = rf.roundToInt()
                val rs = sf.roundToInt()
                val qDiff = abs(rq - qf)
                val rDiff = abs(rr - rf)
                val sDiff = abs(rs - sf)
                if (qDiff > rDiff && qDiff > sDiff) rq = -rr - rs
                else if (rDiff > sDiff) rr = -rq - rs
                out.add(HexCoord(rq, rr))
            }
            return out
        }

        /**
         * 中心 (cq, cr) から半径 radius ヘクス以内の全ヘクス一覧を返す
         */
        fun hexesInRange(cq: Int, cr: Int, radius: Int): List<HexCoord> {
            val out = mutableListOf<HexCoord>()
            for (dq in -radius..radius) {
                val rMin = max(-radius, -dq - radius)
                val rMax = min(radius, -dq + radius)
                for (dr in rMin..rMax) {
                    out.add(HexCoord(cq + dq, cr + dr))
                }
            }
            return out
        }
    }
}

/**
 * 初期遭遇距離プリセット（エピックトレジャリー p.70「1.5 位置と距離の決定」：1ヘクス＝1m）
 */
enum class ExpertEncounterPreset(val label: String, val distanceMeters: Int, val summary: String) {
    NARROW_INDOOR("狭い室内・通路 (5m = 5ヘクス)", 5, "屋内・迷宮の小部屋や狭い通路での接敵"),
    WIDE_OR_FOREST("広い室内・森・悪天候 (10m = 10ヘクス)", 10, "大広間・森林・夜間・雨雪など視界制限下"),
    STANDARD_OUTDOOR("見通しの良い屋外標準 (20m = 20ヘクス)", 20, "平原・街道・広場など標準的な屋外戦闘"),
    LONG_MOUNTED("騎乗・大型魔物・遠距離 (30m = 30ヘクス)", 30, "騎乗中(+10〜20m)や多部位大型魔物(+5〜10m)との遭遇")
}

/**
 * 熟練戦闘におけるヘクス「乱戦エリア」（ET p.71「乱戦エリア範囲表」：中心ヘクスから半径 3〜6 ヘクス圏）
 */
data class ExpertSkirmishArea(
    val id: String,
    var centerQ: Int,
    var centerR: Int,
    var maxPartsCap: Int = 20
) {
    // 旧来互換プロパティ
    var centerX: Double
        get() = centerQ.toDouble()
        set(value) { centerQ = value.roundToInt() }
    var centerY: Double
        get() = centerR.toDouble()
        set(value) { centerR = value.roundToInt() }

    val centerHex: HexCoord get() = HexCoord(centerQ, centerR)

    fun participants(allUnits: List<CombatUnit>): List<CombatUnit> =
        allUnits.filter { it.isActiveOnField() && it.companionType != "fellow" && it.skirmishAreaId == id }

    fun totalSkirmishParts(allUnits: List<CombatUnit>): Int =
        participants(allUnits).sumOf { ExpertCombatRules.unitPartCount(it) }

    /**
     * 乱戦エリア範囲表（ET p.71）:
     * 2〜5部位 -> 半径3m(3ヘクス圏) / 6〜10部位 -> 半径4m / 11〜15部位 -> 半径5m / 16〜20部位(以上) -> 半径6m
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
 * 魔法・特殊能力の熟練戦闘ジオメトリ解析結果（射程m＝ヘクス数・形状・範囲半径m＝ヘクス数）
 */
data class ExpertSpellGeometry(
    val baseRangeMeters: Int,
    val isSelfOrigin: Boolean,
    val isTouch: Boolean,
    val shapeKind: String, // "shoot" | "point" | "pierce" | "breakthrough" | "self" | "touch"
    val aoeRadiusMeters: Int, // 0 = 個体対象, >=3 = 半径Xヘクス空間対象
    val maxTargetsCap: Int
)

/**
 * ヘクスマップ盤面上に描画する移動ステップ経路・射程・視線・範囲（ヘクスAoE／幅2m貫通ヘクス帯）プレビュー
 */
data class ExpertBoardOverlayPreview(
    val originQ: Int,
    val originR: Int,
    val targetQ: Int,
    val targetR: Int,
    val maxRangeMeters: Int,
    val shapeKind: String, // "move" | "shoot" | "point" | "pierce" | "breakthrough" | "melee"
    val aoeRadiusMeters: Int = 0,
    val blockedReason: String? = null,
    val strayShotWarning: Boolean = false,
    val label: String = "",
    val stepPath: List<HexCoord> = HexCoord.buildStepPath(originQ, originR, targetQ, targetR)
) {
    constructor(
        originX: Double,
        originY: Double,
        targetX: Double,
        targetY: Double,
        maxRangeMeters: Int,
        shapeKind: String,
        aoeRadiusMeters: Int = 0,
        blockedReason: String? = null,
        strayShotWarning: Boolean = false,
        label: String = ""
    ) : this(
        originQ = originX.roundToInt(),
        originR = originY.roundToInt(),
        targetQ = targetX.roundToInt(),
        targetR = targetY.roundToInt(),
        maxRangeMeters = maxRangeMeters,
        shapeKind = shapeKind,
        aoeRadiusMeters = aoeRadiusMeters,
        blockedReason = blockedReason,
        strayShotWarning = strayShotWarning,
        label = label
    )
}

/**
 * ヘクス移動＋移動妨害の解決結果（踏破した全ヘクス経路 stepPath と実移動メートル数を含む）
 */
data class ExpertMoveOutcome(
    val ok: Boolean,
    val errorMsg: String? = null,
    val finalQ: Int = 0,
    val finalR: Int = 0,
    val actualMovedMeters: Int = 0,
    val traversedPath: List<HexCoord> = emptyList(),
    val interceptedByNames: List<String> = emptyList(),
    val logLines: List<String> = emptyList()
)

/**
 * エピックトレジャリー p.68〜81『熟練戦闘』ヘクスマップ（1ヘクス＝1m）空間・視線・乱戦・移動妨害・範囲計算エンジン
 */
object ExpertCombatRules {

    fun unitPartCount(u: CombatUnit): Int {
        if (u.companionType == "fellow" || !u.isActiveOnField()) return 0
        return u.parts.count { !it.isDefeated }.coerceAtLeast(1)
    }

    /**
     * ヘクス距離（1ヘクス ＝ 1m）：隣接6方向のいずれへ進んでもぴったり 1m として直感的にカウント
     */
    fun hexDistanceMeters(q1: Int, r1: Int, q2: Int, r2: Int): Int =
        HexCoord.distance(q1, r1, q2, r2)

    fun distanceMetersCeil(x1: Double, y1: Double, x2: Double, y2: Double): Int =
        HexCoord.distance(x1.roundToInt(), y1.roundToInt(), x2.roundToInt(), y2.roundToInt())

    fun rawDistance(x1: Double, y1: Double, x2: Double, y2: Double): Double =
        HexCoord.distance(x1.roundToInt(), y1.roundToInt(), x2.roundToInt(), y2.roundToInt()).toDouble()

    /**
     * 範囲攻撃・範囲魔法におけるユニットの実効判定ヘクス（ET p.78: 乱戦状態なら「乱戦エリアの中心ヘクス」、独立状態なら「本人のヘクス」）
     */
    fun effectiveAoeHex(u: CombatUnit, skirmishes: List<ExpertSkirmishArea>): HexCoord {
        val skId = u.skirmishAreaId
        if (skId != null) {
            skirmishes.firstOrNull { it.id == skId }?.let { return HexCoord(it.centerQ, it.centerR) }
        }
        return HexCoord(u.hexQ, u.hexR)
    }

    fun effectiveAoeCoord(u: CombatUnit, skirmishes: List<ExpertSkirmishArea>): Pair<Double, Double> {
        val h = effectiveAoeHex(u, skirmishes)
        return h.q.toDouble() to h.r.toDouble()
    }

    fun unitDistanceCeil(
        a: CombatUnit,
        b: CombatUnit,
        skirmishes: List<ExpertSkirmishArea> = emptyList()
    ): Int {
        if (a.skirmishAreaId != null && a.skirmishAreaId == b.skirmishAreaId) return 0
        val ha = effectiveAoeHex(a, skirmishes)
        val hb = effectiveAoeHex(b, skirmishes)
        return HexCoord.distance(ha, hb)
    }

    /**
     * 実メートル直交空間での線分 AB と点 P の最短距離(m)およびパラメータ t in [0, 1]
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

    fun parseMonsterMoveMeters(moveGround: String, moveOther: String, fallbackLevel: Int): Int {
        val nums = mutableListOf<Int>()
        val re = Regex("(\\d+)")
        re.findAll(moveGround).forEach { m -> m.groupValues[1].toIntOrNull()?.let { nums.add(it) } }
        re.findAll(moveOther).forEach { m -> m.groupValues[1].toIntOrNull()?.let { nums.add(it) } }
        return nums.maxOrNull()?.coerceIn(0, 80) ?: (12 + fallbackLevel.coerceAtMost(15))
    }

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
     * 初期ヘクス展開（1ヘクス＝1m）：
     * - 味方前衛を r = 0、味方後衛を r = -2 に配置
     * - 敵前衛を r = D（ちょうど画面真北方向 q = -D/2 中心）、敵後衛を r = D + 2 に配置
     * - 全ての駒が独立した整数ヘクスに完全吸着し、どの敵味方ペアもヘクス距離 D(m) 未満にならない！
     */
    fun deployInitial2dFormation(
        units: List<CombatUnit>,
        encounterDistanceM: Int,
        terrainMap: HexTerrainMap? = null,
        formationStyle: Int = 0
    ) {
        val d = encounterDistanceM.coerceIn(3, 60)
        val allies = units.filter { it.isAlly }
        val enemies = units.filter { !it.isAlly }

        val frontAllies = when (formationStyle) {
            1 -> allies.filter { it.companionType != "fellow" } // 前衛密集陣
            else -> allies.filter { it.companionType != "fellow" && it.currentWeapon().attackKind == "melee" && it.magicPower <= it.level }
        }
        val backAllies = allies.filter { it !in frontAllies }

        fun centeredOffsets(total: Int, spacing: Int = 1): List<Int> {
            if (total <= 0) return emptyList()
            val out = mutableListOf(0)
            var step = 1
            while (out.size < total) {
                out.add(-step * spacing)
                if (out.size < total) out.add(+step * spacing)
                step++
            }
            return out
        }

        val usedAllyHexes = HashSet<HexCoord>()
        val spacing = if (formationStyle == 2) 2 else 1

        val frontAllyOffs = centeredOffsets(frontAllies.size, spacing)
        frontAllies.forEachIndexed { i, u ->
            val r = if (formationStyle == 3 && i > 0) -1 else 0
            val baseQ = -(r / 2)
            val rawQ = baseQ + frontAllyOffs[i]
            val safeHex = terrainMap?.nearestPassableHex(rawQ, r, u.flightBonus > 0, usedAllyHexes) ?: HexCoord(rawQ, r)
            usedAllyHexes.add(safeHex)
            u.setHexCoord(safeHex.q, safeHex.r, d)
            u.skirmishAreaId = null
            u.initialDeployHexQ = u.hexQ; u.initialDeployHexR = u.hexR
            u.turnStartHexQ = u.hexQ; u.turnStartHexR = u.hexR
            u.turnMovedHexPath = emptyList()
            u.lastMoveRound = 0; u.lastMovedMeters = 0; u.lastMovedHexPath = emptyList()
        }

        val backAllyOffs = centeredOffsets(backAllies.size, spacing)
        backAllies.forEachIndexed { i, u ->
            val r = when {
                frontAllies.isEmpty() -> 0
                formationStyle == 3 -> -3
                else -> -2
            }
            val baseQ = -(r / 2)
            val rawQ = baseQ + backAllyOffs[i]
            val safeHex = terrainMap?.nearestPassableHex(rawQ, r, u.flightBonus > 0, usedAllyHexes) ?: HexCoord(rawQ, r)
            usedAllyHexes.add(safeHex)
            u.setHexCoord(safeHex.q, safeHex.r, d)
            u.skirmishAreaId = null
            u.initialDeployHexQ = u.hexQ; u.initialDeployHexR = u.hexR
            u.turnStartHexQ = u.hexQ; u.turnStartHexR = u.hexR
            u.turnMovedHexPath = emptyList()
            u.lastMoveRound = 0; u.lastMovedMeters = 0; u.lastMovedHexPath = emptyList()
        }

        val frontEnemies = enemies.filter { it.attackKind == "melee" }
        val backEnemies = enemies.filter { it !in frontEnemies }
        val allyHexList = allies.filter { it.companionType != "fellow" }.map { HexCoord(it.hexQ, it.hexR) }
        val usedEnemyHexes = HashSet<HexCoord>()

        fun placeEnemyRow(list: List<CombatUnit>, rowR: Int) {
            val offs = centeredOffsets(list.size, 1)
            list.forEachIndexed { i, e ->
                var candR = rowR
                var candQ = -(candR / 2) + offs[i]
                var guard = 0
                while (guard < 25 && (
                        allyHexList.any { ah -> HexCoord.distance(ah.q, ah.r, candQ, candR) < d } ||
                            HexCoord(candQ, candR) in usedEnemyHexes ||
                            (terrainMap != null && !terrainMap.isPassable(candQ, candR, e.flightBonus > 0))
                        )
                ) {
                    guard++
                    candR += 1
                    candQ = -(candR / 2) + offs[i]
                }
                val safe = terrainMap?.nearestPassableHex(
                    candQ, candR, e.flightBonus > 0, usedEnemyHexes,
                    minEnemyDistanceFrom = allyHexList to d
                ) ?: HexCoord(candQ, candR)
                usedEnemyHexes.add(safe)
                e.setHexCoord(safe.q, safe.r, d)
                e.skirmishAreaId = null
                e.initialDeployHexQ = e.hexQ; e.initialDeployHexR = e.hexR
                e.turnStartHexQ = e.hexQ; e.turnStartHexR = e.hexR
                e.turnMovedHexPath = emptyList()
                e.lastMoveRound = 0; e.lastMovedMeters = 0; e.lastMovedHexPath = emptyList()
            }
        }

        placeEnemyRow(frontEnemies, d)
        placeEnemyRow(backEnemies, if (frontEnemies.isEmpty()) d else d + 2)
        assignSnappedDisplayHexes(units, emptyList(), terrainMap)
    }

    fun CombatUnit.setHexCoord(q: Int, r: Int, encounterDist: Int = 20) {
        this.hexQ = q
        this.hexR = r
        this.displayHexQ = q
        this.displayHexR = r
        this.expertX = q.toDouble()
        this.expertY = r.toDouble()
        this.posX = q
        this.posY = r
        this.area = when {
            this.skirmishAreaId != null -> BasicArea.FRONTLINE
            r <= 2 -> BasicArea.ALLY_BACK
            r >= encounterDist - 2 -> BasicArea.ENEMY_BACK
            else -> BasicArea.FRONTLINE
        }
    }

    fun CombatUnit.syncIntPosAndBasicArea(encounterDist: Double = 20.0) {
        val q = this.expertX.roundToInt()
        val r = this.expertY.roundToInt()
        setHexCoord(q, r, encounterDist.roundToInt())
    }

    /**
     * 全キャラクターの駒が必ず「1つのヘクスマスのど真ん中」に吸い付くよう表示ヘクス (displayHexQ, displayHexR) を割り当てる！
     * - 独立状態のユニットは自身の論理ヘクス (hexQ, hexR) にそのまま吸着（同座標重複があれば隣接空きヘクスへ吸着）
     * - 乱戦状態のユニットは論理的には乱戦中心 (sk.centerQ, sk.centerR) を共有しつつ、
     *   乱戦ヘクス領域内の個別ヘクス（味方は中心〜南側ヘクス、敵は北側ヘクス）へ重ならず綺麗に整列吸着！
     */
    fun assignSnappedDisplayHexes(
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>,
        terrainMap: HexTerrainMap? = null
    ) {
        val occupied = HashSet<HexCoord>()
        val activeUnits = units.filter { it.isActiveOnField() && it.companionType != "fellow" }

        for (sk in skirmishes) {
            val members = sk.participants(units)
            if (members.isEmpty()) continue
            val rad = sk.radiusMeters(units).coerceAtLeast(2)
            val clusterHexes = HexCoord.hexesInRange(sk.centerQ, sk.centerR, rad)

            val alliesInSk = members.filter { it.isAlly }
            val enemiesInSk = members.filter { !it.isAlly }

            val allyCandidates = clusterHexes.sortedWith(
                compareBy<HexCoord> { if (terrainMap == null || terrainMap.isPassable(it.q, it.r, false)) 0 else 1 }
                    .thenBy { if (it.r <= sk.centerR) 0 else 1 }
                    .thenBy { HexCoord.distance(sk.centerQ, sk.centerR, it.q, it.r) }
                    .thenByDescending { it.r }
                    .thenBy { abs(it.q - sk.centerQ) }
            )
            for (a in alliesInSk) {
                val pick = allyCandidates.firstOrNull {
                    it !in occupied && (terrainMap == null || terrainMap.isPassable(it.q, it.r, a.flightBonus > 0))
                } ?: allyCandidates.firstOrNull { it !in occupied } ?: HexCoord(sk.centerQ, sk.centerR)
                occupied.add(pick)
                a.displayHexQ = pick.q
                a.displayHexR = pick.r
            }

            val enemyCandidates = clusterHexes.sortedWith(
                compareBy<HexCoord> { if (terrainMap == null || terrainMap.isPassable(it.q, it.r, false)) 0 else 1 }
                    .thenBy { if (it.r > sk.centerR) 0 else 1 }
                    .thenBy { HexCoord.distance(sk.centerQ, sk.centerR, it.q, it.r) }
                    .thenBy { it.r }
                    .thenBy { abs(it.q - sk.centerQ) }
            )
            for (e in enemiesInSk) {
                val pick = enemyCandidates.firstOrNull {
                    it !in occupied && (terrainMap == null || terrainMap.isPassable(it.q, it.r, e.flightBonus > 0))
                } ?: enemyCandidates.firstOrNull { it !in occupied } ?: HexCoord(sk.centerQ, sk.centerR + 1)
                occupied.add(pick)
                e.displayHexQ = pick.q
                e.displayHexR = pick.r
            }
        }

        for (u in activeUnits.filter { it.skirmishAreaId == null }) {
            val canFly = u.flightBonus > 0
            val own = HexCoord(u.hexQ, u.hexR)
            val ownPassable = terrainMap == null || terrainMap.isPassable(own.q, own.r, canFly)
            val pick = if (ownPassable && occupied.add(own)) {
                own
            } else {
                HexCoord.hexesInRange(u.hexQ, u.hexR, 3)
                    .filter { terrainMap == null || terrainMap.isPassable(it.q, it.r, canFly) }
                    .sortedBy { HexCoord.distance(u.hexQ, u.hexR, it.q, it.r) }
                    .firstOrNull { occupied.add(it) } ?: own
            }
            u.displayHexQ = pick.q
            u.displayHexR = pick.r
        }
    }

    /**
     * 乱戦エリアの整合性維持（ET p.71〜81）：気絶離脱・中間ヘクス結合・片側全滅時の消滅＋グリッド吸着再計算
     */
    fun reconcileSkirmishAreas(
        units: List<CombatUnit>,
        skirmishes: MutableList<ExpertSkirmishArea>,
        logFn: ((String) -> Unit)? = null,
        terrainMap: HexTerrainMap? = null
    ) {
        for (u in units) {
            val sleeping = u.effects.any { it.label.contains("睡眠") }
            if (u.skirmishAreaId != null && (!u.isActiveOnField() || sleeping || u.companionType == "fellow")) {
                // 気絶・撃破時は現在表示されていたヘクスに独立状態で倒れる
                u.setHexCoord(u.displayHexQ, u.displayHexR)
                u.skirmishAreaId = null
            }
        }

        // 結合チェック（ET p.76: 一方の中心ヘクスが他方の乱戦半径ヘクス以内に入ったら中間ヘクスへ丸めて結合）
        var mergedAny = true
        while (mergedAny) {
            mergedAny = false
            outer@ for (i in skirmishes.indices) {
                for (j in i + 1 until skirmishes.size) {
                    val a = skirmishes[i]
                    val b = skirmishes[j]
                    val ra = a.radiusMeters(units)
                    val rb = b.radiusMeters(units)
                    val dist = HexCoord.distance(a.centerQ, a.centerR, b.centerQ, b.centerR)
                    if (dist <= max(ra, rb)) {
                        val (amx, amy) = a.centerHex.toMeterCartesian()
                        val (bmx, bmy) = b.centerHex.toMeterCartesian()
                        val midHex = HexCoord.fromMeterCartesian((amx + bmx) / 2.0, (amy + bmy) / 2.0)
                        a.centerQ = midHex.q
                        a.centerR = midHex.r
                        a.maxPartsCap = max(a.maxPartsCap, b.maxPartsCap)
                        units.filter { it.skirmishAreaId == b.id }.forEach { it.skirmishAreaId = a.id }
                        skirmishes.removeAt(j)
                        logFn?.invoke("  ⚔ 2つの乱戦エリアが接近し、中間ヘクス ${fmtHex(midHex.q, midHex.r)} で1つの乱戦エリアに【結合】しました！（ET p.76）")
                        mergedAny = true
                        break@outer
                    }
                }
            }
        }

        val toRemove = mutableListOf<ExpertSkirmishArea>()
        for (sk in skirmishes) {
            val members = sk.participants(units)
            val hasAlly = members.any { it.isAlly }
            val hasEnemy = members.any { !it.isAlly }
            if (!hasAlly || !hasEnemy || members.size < 2) {
                members.forEach {
                    it.skirmishAreaId = null
                    it.setHexCoord(it.displayHexQ, it.displayHexR)
                }
                toRemove.add(sk)
                if (members.isNotEmpty()) {
                    logFn?.invoke("  🔓 ヘクス ${fmtHex(sk.centerQ, sk.centerR)} の乱戦エリアが解消され、各駒は現在のヘクスで独立状態へ戻りました。")
                }
            } else {
                members.forEach {
                    it.hexQ = sk.centerQ
                    it.hexR = sk.centerR
                    it.expertX = sk.centerQ.toDouble()
                    it.expertY = sk.centerR.toDouble()
                    it.posX = sk.centerQ
                    it.posY = sk.centerR
                    it.area = BasicArea.FRONTLINE
                }
            }
        }
        skirmishes.removeAll(toRemove)
        assignSnappedDisplayHexes(units, skirmishes, terrainMap)
    }

    /**
     * 近接攻撃・接触効果・移動妨害による乱戦発生／参加（ET p.71, p.77）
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
                    val (amx, amy) = actorSk.centerHex.toMeterCartesian()
                    val (bmx, bmy) = targetSk.centerHex.toMeterCartesian()
                    val mid = HexCoord.fromMeterCartesian((amx + bmx) / 2.0, (amy + bmy) / 2.0)
                    actorSk.centerQ = mid.q
                    actorSk.centerR = mid.r
                    units.filter { it.skirmishAreaId == targetSk.id }.forEach { it.skirmishAreaId = actorSk.id }
                    skirmishes.remove(targetSk)
                    logFn?.invoke("  ⚔ 乱戦エリア同士が接触し、ヘクス ${fmtHex(mid.q, mid.r)} で結合しました！")
                }
            }
            targetSk != null -> {
                actor.skirmishAreaId = targetSk.id
                actor.setHexCoord(targetSk.centerQ, targetSk.centerR)
                logFn?.invoke("  ⚔ ${actor.name} が既存の乱戦エリア（半径${targetSk.radiusMeters(units)}m＝${targetSk.radiusMeters(units)}ヘクス圏）に参加し【乱戦状態】になりました！")
            }
            actorSk != null -> {
                target.skirmishAreaId = actorSk.id
                target.setHexCoord(actorSk.centerQ, actorSk.centerR)
                logFn?.invoke("  ⚔ 独立状態だった ${target.name} が乱戦中心ヘクス ${fmtHex(actorSk.centerQ, actorSk.centerR)} へ巻き込まれ【乱戦状態】になりました！（ET p.77）")
            }
            else -> {
                val cq = target.hexQ
                val cr = target.hexR
                val newId = "sk_${System.nanoTime()}"
                val newSk = ExpertSkirmishArea(id = newId, centerQ = cq, centerR = cr)
                skirmishes.add(newSk)
                actor.skirmishAreaId = newId
                target.skirmishAreaId = newId
                actor.setHexCoord(cq, cr)
                target.setHexCoord(cq, cr)
                logFn?.invoke("  ⚔ ヘクス ${fmtHex(cq, cr)} に新たな【乱戦エリア（半径${newSk.radiusMeters(units)}m＝${newSk.radiusMeters(units)}ヘクス圏）】が発生！（${actor.name} ＆ ${target.name}）")
            }
        }
        reconcileSkirmishAreas(units, skirmishes, logFn)
    }

    /**
     * 視線・遮蔽チェック（ET p.73「遮蔽」）：
     * ヘクス中心の実メートル座標 (mx, my) 間の射線が、
     * 1. 無関係な乱戦エリア（半径R m）をはさんで向こう側へ抜ける場合
     * 2. 独立状態の敵の周囲「半径1m（敵ヘクス中心から1.0m）」を通過する場合
     * に遮蔽と判定（《鷹の目》で無視・味方は遮蔽にならない）
     */
    fun checkLineOfSightCover(
        attacker: CombatUnit,
        targetQ: Int,
        targetR: Int,
        targetUnit: CombatUnit?,
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>,
        terrainMap: HexTerrainMap? = null
    ): String? {
        val hasHawk = attacker.hasHawkEye || attacker.hasFeat("鷹の目")
        // 0. 地形タイル（市街地の建物・迷宮壁・石柱・巨木）による遮蔽チェック
        val terrainBlocker = terrainMap?.checkTerrainLineOfSight(attacker.displayHexQ, attacker.displayHexR, targetQ, targetR)
        if (terrainBlocker != null) {
            val (bh, bTile) = terrainBlocker
            val isTreeOnly = bTile == HexTileType.FOREST_TREE
            if (!isTreeOnly || !hasHawk) {
                val shortName = bTile.label.substringBefore("（")
                val note = if (isTreeOnly) "（《鷹の目》で無視可能）" else "（物理建造物・壁のため回り込んで射線を確保してください）"
                return "射線上に地形【$shortName】${fmtHex(bh.q, bh.r)} があり遮蔽されています$note。"
            }
        }
        if (hasHawk) return null
        val (ax, ay) = HexCoord(attacker.displayHexQ, attacker.displayHexR).toMeterCartesian()
        val (tx, ty) = HexCoord(targetQ, targetR).toMeterCartesian()
        if (hypot(tx - ax, ty - ay) < 0.5) return null

        // 1. 乱戦エリアをはさんで向こう側への射線チェック
        for (sk in skirmishes) {
            if (attacker.skirmishAreaId == sk.id) continue
            if (targetUnit != null && targetUnit.skirmishAreaId == sk.id) continue
            val rad = sk.radiusMeters(units)
            if (HexCoord.distance(targetQ, targetR, sk.centerQ, sk.centerR) <= rad) continue
            val (skx, sky) = sk.centerHex.toMeterCartesian()
            val (perpDist, t) = pointToSegmentDistanceAndParam(skx, sky, ax, ay, tx, ty)
            if (t in 0.03..0.97 && perpDist <= rad.toDouble() - 0.1) {
                return "射線上に乱戦エリア（中心 ${fmtHex(sk.centerQ, sk.centerR)} / 半径${rad}m）が遮蔽となっています（《鷹の目》が必要：ET p.73）。"
            }
        }

        // 2. 独立状態の敵キャラクター（半径1m＝1ヘクス幅）による遮蔽チェック
        for (e in units) {
            if (!e.isActiveOnField() || e.companionType == "fellow") continue
            if (e.isAlly == attacker.isAlly) continue
            if (e.id == targetUnit?.id) continue
            if (e.skirmishAreaId != null) continue
            val (ex, ey) = HexCoord(e.displayHexQ, e.displayHexR).toMeterCartesian()
            val (perpDist, t) = pointToSegmentDistanceAndParam(ex, ey, ax, ay, tx, ty)
            if (t in 0.04..0.96 && perpDist <= 0.98) {
                return "射線上に敵「${e.name}」（ヘクス ${fmtHex(e.hexQ, e.hexR)} 半径1m圏）が立ち塞がり遮蔽となっています（《鷹の目》が必要：ET p.73）。"
            }
        }
        return null
    }

    fun checkLineOfSightCover(
        attacker: CombatUnit,
        targetX: Double,
        targetY: Double,
        targetUnit: CombatUnit?,
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>,
        terrainMap: HexTerrainMap? = null
    ): String? {
        val tq = targetUnit?.displayHexQ ?: targetX.roundToInt()
        val tr = targetUnit?.displayHexR ?: targetY.roundToInt()
        return checkLineOfSightCover(attacker, tq, tr, targetUnit, units, skirmishes, terrainMap)
    }

    /**
     * 誤射（ET p.73）判定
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
                it.hexQ == intendedTarget.hexQ && it.hexR == intendedTarget.hexR
        }
        if (coLocated.size > 1 && !(attacker.hexQ == intendedTarget.hexQ && attacker.hexR == intendedTarget.hexR)) {
            return coLocated[random.nextInt(coLocated.size)] to true
        }
        return intendedTarget to false
    }

    /**
     * ヘクス範囲（半径Rヘクス＝半径Rm）に含まれる対象ユニットを抽出（ET p.78：乱戦状態は乱戦エリアの中心ヘクスで判定！）
     */
    fun collectCircularAoeTargets(
        caster: CombatUnit,
        centerX: Double,
        centerY: Double,
        radiusMeters: Int,
        units: List<CombatUnit>,
        skirmishes: List<ExpertSkirmishArea>,
        excludeSide: Boolean? = null
    ): List<CombatUnit> {
        val cq = centerX.roundToInt()
        val cr = centerY.roundToInt()
        return units.filter { u ->
            if (!u.isActiveOnField() || u.companionType == "fellow") return@filter false
            if (excludeSide == true && u.isAlly == caster.isAlly) return@filter false
            if (excludeSide == false && u.isAlly != caster.isAlly) return@filter false
            val uh = effectiveAoeHex(u, skirmishes)
            HexCoord.distance(cq, cr, uh.q, uh.r) <= radiusMeters
        }
    }

    /**
     * 幅2m（左右1m）の貫通・突破ヘクス帯に含まれる全ヘクスを計算（盤面ハイライト＆対象判定共通）
     */
    fun collectPiercingCorridorHexes(
        originQ: Int,
        originR: Int,
        endQ: Int,
        endR: Int
    ): Set<HexCoord> {
        val (ox, oy) = HexCoord(originQ, originR).toMeterCartesian()
        val (ex, ey) = HexCoord(endQ, endR).toMeterCartesian()
        val span = HexCoord.distance(originQ, originR, endQ, endR) + 2
        val midHex = HexCoord.fromMeterCartesian((ox + ex) / 2.0, (oy + ey) / 2.0)
        val out = LinkedHashSet<HexCoord>()
        for (h in HexCoord.hexesInRange(midHex.q, midHex.r, (span / 2) + 2)) {
            val (hx, hy) = h.toMeterCartesian()
            val (perpDist, t) = pointToSegmentDistanceAndParam(hx, hy, ox, oy, ex, ey)
            if (t in 0.0..1.0 && perpDist <= 1.05) {
                out.add(h)
            }
        }
        out.add(HexCoord(endQ, endR))
        return out
    }

    /**
     * 「形状：貫通」「形状：突破」（幅2m＝左右1mヘクス帯、ET p.73）の対象解決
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
        val corridorHexes = collectPiercingCorridorHexes(
            originX.roundToInt(), originY.roundToInt(),
            endX.roundToInt(), endY.roundToInt()
        )
        val hitList = mutableListOf<CombatUnit>()
        var glassesUsed = false

        for (u in units) {
            if (!u.isActiveOnField() || u.companionType == "fellow") continue
            if (u.id == caster.id) continue
            if (primaryTarget != null && u.id == primaryTarget.id) {
                hitList.add(u)
                continue
            }
            val uh = effectiveAoeHex(u, skirmishes)
            val dispH = HexCoord(u.displayHexQ, u.displayHexR)
            if (uh in corridorHexes || (u.skirmishAreaId == null && dispH in corridorHexes)) {
                if (useControlExcludeAllies && u.isAlly == caster.isAlly) {
                    logFn("  ✨ 《魔法制御》により幅2m貫通ヘクス帯内の味方 ${u.name} を対象から除外！")
                    continue
                }
                if (hasNoEscapeGlasses && !glassesUsed && u.isAlly != caster.isAlly) {
                    glassesUsed = true
                    hitList.add(u)
                    logFn("  👓 〈逃さずの眼鏡〉効果発動！射線ヘクス内の ${u.name} を1d判定なしで確実に対象へ追加！（ET p.140）")
                    continue
                }
                val threshold = if (u.hasLuckyFeatherItem) 2 else 3
                val d = random.nextInt(1, 7)
                val featherNote = if (u.hasLuckyFeatherItem) "〈幸運の羽:1〜2のみ被弾〉" else "1〜3で被弾"
                if (d <= threshold) {
                    hitList.add(u)
                    logFn("  ⚡ 貫通ヘクス帯(幅2m)内の ${u.name}: 1d=[$d] ($featherNote) → 【巻き込まれ発生！】")
                } else {
                    logFn("  💨 貫通ヘクス帯(幅2m)内の ${u.name}: 1d=[$d] ($featherNote) → 回避（対象外）")
                }
            }
        }
        return hitList.distinctBy { it.id }
    }

    /**
     * ヘクスマップにおける移動（1ヘクス＝1m）＆ 経路ヘクスごとの「移動妨害」（ET p.70, 72, 74〜75, 80〜81）一括解決
     * - 実際に踏んだ1m刻みのヘクス経路を `mover.turnMovedHexPath` に保存し、盤面上で何m歩いたか一目瞭然にする！
     */
    fun execute2dMovement(
        mover: CombatUnit,
        moveType: MoveType,
        destX: Double,
        destY: Double,
        units: List<CombatUnit>,
        skirmishes: MutableList<ExpertSkirmishArea>,
        ignoreInterception: Boolean = false,
        terrainMap: HexTerrainMap? = null,
        currentRound: Int = 1
    ): ExpertMoveOutcome {
        val destQ = destX.roundToInt()
        val destR = destY.roundToInt()
        val logs = mutableListOf<String>()
        val canFly = mover.flightBonus > 0

        if (mover.companionType == "fellow") {
            mover.setHexCoord(destQ, destR)
            mover.movedThisTurn = moveType
            return ExpertMoveOutcome(
                true, finalQ = destQ, finalR = destR, actualMovedMeters = 0,
                traversedPath = listOf(HexCoord(destQ, destR)),
                logLines = listOf("  🤝 ${mover.name}: ヘクス ${fmtHex(destQ, destR)} へ同行移動")
            )
        }
        if (mover.isActionLocked()) {
            return ExpertMoveOutcome(false, "行動不能状態のため移動できません。")
        }
        if (mover.geographDeployed && moveType != MoveType.LIMITED) {
            return ExpertMoveOutcome(false, "〈ジオグラフ〉展開中は「制限移動(3m＝3ヘクス)」しか行えません。")
        }
        if (moveType == MoveType.FULL && (mover.enhancerUsedThisTurn || mover.alchemyUsedThisTurn)) {
            return ExpertMoveOutcome(false, "練技または賦術を使用した手番には「全力移動」を選択できません。")
        }
        if (mover.movedThisTurn != MoveType.NONE) {
            return ExpertMoveOutcome(false, "この手番は既に移動済みです（${mover.movedThisTurn.label} / ${mover.actualMovedMetersThisTurn}m）。")
        }

        val maxMeters = when (moveType) {
            MoveType.LIMITED -> min(3, mover.moveSpeedMeters)
            MoveType.NORMAL -> mover.moveSpeedMeters
            MoveType.FULL -> mover.moveSpeedMeters * 3
            MoveType.NONE -> 0
        }

        if (terrainMap != null && !terrainMap.isPassable(destQ, destR, canFly)) {
            val tName = terrainMap.tileAt(destQ, destR).label
            return ExpertMoveOutcome(false, "選択したヘクス ${fmtHex(destQ, destR)} は【$tName】のため進入できません。")
        }

        // 乱戦中なら論理起点は乱戦中心、独立状態なら現在のヘクス
        val startQ = mover.hexQ
        val startR = mover.hexR
        val visualStart = HexCoord(mover.displayHexQ, mover.displayHexR)

        // 建物・水路等の障害物を迂回する実ステップ経路をBFSで算出
        val routedPath = if (startQ == destQ && startR == destR) {
            listOf(HexCoord(startQ, startR))
        } else if (terrainMap != null) {
            terrainMap.findShortestPassablePath(startQ, startR, destQ, destR, canFly, maxMeters + 12)
                ?: return ExpertMoveOutcome(false, "建物・水路などの障害物に阻まれており、そのヘクスへの通行ルートがありません。")
        } else {
            HexCoord.buildStepPath(startQ, startR, destQ, destR)
        }
        val reqMeters = (routedPath.size - 1).coerceAtLeast(0)

        if (reqMeters > maxMeters) {
            return ExpertMoveOutcome(
                false,
                "${moveType.label}の上限は ${maxMeters}m（${maxMeters}ヘクス）です（障害物迂回ルートで ${reqMeters}ヘクス ＝ ${reqMeters}m）。"
            )
        }

        val hasShadowRun = ignoreInterception || mover.hasFeat("影走り")
        val moverParts = unitPartCount(mover)

        // 1. 現在「乱戦状態」にある場合の離脱可否チェック（ET p.72, p.75, p.81）
        val currentSk = mover.skirmishAreaId?.let { id -> skirmishes.firstOrNull { it.id == id } }
        if (currentSk != null && reqMeters > 0) {
            val rad = currentSk.radiusMeters(units)
            val alliedSkirmishPartsExSelf = currentSk.participants(units)
                .filter { it.isAlly == mover.isAlly && it.id != mover.id }
                .sumOf { unitPartCount(it) }
            val allEnemyPartsInArea = units.filter {
                it.isActiveOnField() && it.companionType != "fellow" && it.isAlly != mover.isAlly &&
                    (it.skirmishAreaId == currentSk.id || HexCoord.distance(it.hexQ, it.hexR, currentSk.centerQ, currentSk.centerR) <= rad)
            }.sumOf { unitPartCount(it) }

            val outnumberDisengage = allEnemyPartsInArea > 0 && alliedSkirmishPartsExSelf > allEnemyPartsInArea * 2
            val overCapEmergencyFullMove = currentSk.isOverCapacity(units) && moveType == MoveType.FULL
            if (!mover.withdrawPrepared && !hasShadowRun && !outnumberDisengage && !overCapEmergencyFullMove) {
                return ExpertMoveOutcome(
                    false,
                    "乱戦状態からは移動できません（前手番の「離脱準備」、《影走り》、味方乱戦部位(${alliedSkirmishPartsExSelf})＞敵全部位(${allEnemyPartsInArea})×2、または超過乱戦からの全力移動が必要：ET p.72/75）。"
                )
            }
            logs.add("  🔓 ${mover.name} が乱戦エリア（半径${rad}m）から離脱！")
            mover.skirmishAreaId = null
            mover.withdrawPrepared = false
            reconcileSkirmishAreas(units, skirmishes, { logs.add(it) })
        } else if (reqMeters == 0) {
            mover.movedThisTurn = moveType
            mover.actualMovedMetersThisTurn = 0
            mover.turnStartHexQ = visualStart.q
            mover.turnStartHexR = visualStart.r
            mover.turnMovedHexPath = listOf(visualStart)
            if (moveType == MoveType.FULL) {
                mover.fullMovePenalty = true
                mover.remainingMainActions = 0
                mover.hasActed = true
            }
            logs.add("  👣 ${mover.name}: その場で${moveType.label}（移動 0m / ヘクス ${fmtHex(startQ, startR)} 維持）")
            return ExpertMoveOutcome(
                true, finalQ = startQ, finalR = startR, actualMovedMeters = 0,
                traversedPath = listOf(visualStart), logLines = logs
            )
        }

        // 障害物迂回済みの1m(1ヘクス)刻みステップ経路を使用
        val fullStepPath = routedPath
        var finalQ = destQ
        var finalR = destR
        var stoppedStepIdx = fullStepPath.lastIndex
        val interceptors = mutableListOf<CombatUnit>()

        // 2. 1ヘクス(1m)進むごとに経路上の「移動妨害」を判定（ET p.74〜75）
        if (!hasShadowRun && fullStepPath.size > 1) {
            val freeEnemies = units.filter {
                it.isActiveOnField() && it.companionType != "fellow" &&
                    it.isAlly != mover.isAlly && it.skirmishAreaId == null && !it.isActionLocked()
            }

            stepLoop@ for (stepIdx in 1..fullStepPath.lastIndex) {
                val stepHex = fullStepPath[stepIdx]

                // (A) 既存の乱戦エリアへの進入・通過妨害（ET p.75）
                for (sk in skirmishes.toList()) {
                    if (sk.id == currentSk?.id) continue
                    val rad = sk.radiusMeters(units)
                    if (HexCoord.distance(stepHex.q, stepHex.r, sk.centerQ, sk.centerR) <= rad) {
                        val enemiesInSk = sk.participants(units).filter { it.isAlly != mover.isAlly }
                        if (enemiesInSk.isNotEmpty()) {
                            val allySkParts = sk.participants(units).filter { it.isAlly == mover.isAlly }.sumOf { unitPartCount(it) }
                            val allEnemyParts = units.filter {
                                it.isActiveOnField() && it.companionType != "fellow" && it.isAlly != mover.isAlly &&
                                    (it.skirmishAreaId == sk.id || HexCoord.distance(it.hexQ, it.hexR, sk.centerQ, sk.centerR) <= rad)
                            }.sumOf { unitPartCount(it) }
                            if (moverParts + allySkParts <= allEnemyParts * 2) {
                                finalQ = sk.centerQ
                                finalR = sk.centerR
                                stoppedStepIdx = stepIdx
                                interceptors.addAll(enemiesInSk)
                                mover.skirmishAreaId = sk.id
                                logs.add("  🛑 【移動妨害(${stepIdx}m地点)】乱戦エリア（半径${rad}m）を通過しようとした ${mover.name} を ${enemiesInSk.first().name} らが阻止！乱戦エリアへ引きずり込まれた！（ET p.75）")
                                break@stepLoop
                            }
                        }
                    }
                }

                // (B) 乱戦エリア外の独立状態の敵による移動妨害（ET p.74: 3ヘクス=3m［《足さばき》は通常移動ヘクス］で到達でき、部位数×2 >= 移動者部位数）
                val insideExistingSk = skirmishes.any { sk ->
                    HexCoord.distance(stepHex.q, stepHex.r, sk.centerQ, sk.centerR) <= sk.radiusMeters(units)
                }
                if (!insideExistingSk && freeEnemies.isNotEmpty()) {
                    val reachingEnemies = freeEnemies.filter { e ->
                        val reach = if (e.hasFeat("足さばき") || e.rawAbilities.any { a -> a.name.contains("足さばき") }) {
                            e.moveSpeedMeters
                        } else {
                            min(3, e.moveSpeedMeters)
                        }
                        val wantsToIntercept = e.attackKind == "melee" || (e.hexQ == stepHex.q && e.hexR == stepHex.r)
                        wantsToIntercept && HexCoord.distance(e.hexQ, e.hexR, stepHex.q, stepHex.r) <= reach
                    }
                    val totalInterceptorParts = reachingEnemies.sumOf { unitPartCount(it) }
                    if (reachingEnemies.isNotEmpty() && totalInterceptorParts * 2 >= moverParts) {
                        finalQ = stepHex.q
                        finalR = stepHex.r
                        stoppedStepIdx = stepIdx
                        interceptors.addAll(reachingEnemies)
                        val newSkId = "sk_${System.nanoTime()}"
                        val newSk = ExpertSkirmishArea(id = newSkId, centerQ = finalQ, centerR = finalR)
                        skirmishes.add(newSk)
                        mover.skirmishAreaId = newSkId
                        reachingEnemies.forEach { e ->
                            e.setHexCoord(finalQ, finalR)
                            e.skirmishAreaId = newSkId
                        }
                        val names = reachingEnemies.joinToString("・") { it.name }
                        if (stepIdx < fullStepPath.lastIndex) {
                            logs.add("  🛑 【移動妨害(${stepIdx}m地点)】$names がヘクス ${fmtHex(finalQ, finalR)} へ踏み込み、${mover.name} の移動を ${stepIdx}m 地点で阻止して乱戦に持ち込んだ！（ET p.74）")
                        } else {
                            logs.add("  ⚔ ${mover.name} が ${stepIdx}m 移動してヘクス ${fmtHex(finalQ, finalR)} で $names と接敵し、乱戦エリアを形成！")
                        }
                        break@stepLoop
                    }
                }
            }
        }

        val actualSteps = stoppedStepIdx.coerceAtLeast(0)
        mover.turnStartHexQ = startQ
        mover.turnStartHexR = startR
        mover.setHexCoord(finalQ, finalR)
        mover.actualMovedMetersThisTurn = actualSteps
        mover.movedThisTurn = moveType
        if (moveType == MoveType.FULL) {
            mover.fullMovePenalty = true
            mover.remainingMainActions = 0
            mover.hasActed = true
        }
        reconcileSkirmishAreas(units, skirmishes, { logs.add(it) }, terrainMap)

        // 実際に踏破したヘクス軌跡（始点は移動前の表示ヘクス visualStart、終点は吸着後の表示ヘクス snappedEnd に一致させる）
        val traversed = fullStepPath.take(stoppedStepIdx + 1).toMutableList()
        if (traversed.isNotEmpty() && traversed.first() != visualStart) {
            traversed[0] = visualStart
        }
        val snappedEnd = HexCoord(mover.displayHexQ, mover.displayHexR)
        if (traversed.isNotEmpty() && traversed.last() != snappedEnd) {
            if (traversed.size == 1) traversed.add(snappedEnd)
            else traversed[traversed.lastIndex] = snappedEnd
        }
        mover.turnMovedHexPath = traversed
        mover.lastMoveRound = currentRound
        mover.lastMoveOriginQ = visualStart.q
        mover.lastMoveOriginR = visualStart.r
        mover.lastMovedMeters = actualSteps
        mover.lastMovedHexPath = traversed.toList()

        logs.add(
            0,
            "  👣 ${mover.name}: ${moveType.label}で 【 ${actualSteps}ヘクス ＝ ${actualSteps}m 】移動 ${fmtHex(startQ, startR)} → ${fmtHex(finalQ, finalR)}" +
                if (moveType == MoveType.FULL) "（次手番まで回避-4・主動作不可）" else ""
        )

        return ExpertMoveOutcome(
            ok = true,
            finalQ = finalQ,
            finalR = finalR,
            actualMovedMeters = actualSteps,
            traversedPath = traversed,
            interceptedByNames = interceptors.map { it.name },
            logLines = logs
        )
    }

    /**
     * PCによる不意打ち判定（ET p.80）
     */
    fun executePcAmbushCheck(
        units: List<CombatUnit>,
        encounterDistM: Int,
        pcMoveBonus: Int,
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
        logs.add("--- 🥷 【PCによる不意打ち判定（ET p.80 / 距離${encounterDistM}m＝${encounterDistM}ヘクス: 敵危険感知${if (distMod >= 0) "+$distMod" else "$distMod"}）】 ---")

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

    fun fmtHex(q: Int, r: Int): String = "Hex($q,$r)"

    fun fmtCoord(v: Double): String = "${v.roundToInt()}m"
}
