package com.example.sw25floating.combat

import com.example.sw25floating.data.WorldRegion
import com.example.sw25floating.world.WorldCombatPayload
import org.json.JSONObject
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * ラクシア世界の風土・都市・迷宮・魔域を表現するヘクスマップ地形タイル種別（1ヘクス ＝ 1m）
 */
enum class HexTileType(
    val label: String,
    val passableGround: Boolean,
    val passableFlying: Boolean,
    val blocksLineOfSight: Boolean,
    val fillHexA: String,
    val fillHexB: String,
    val strokeHex: String,
    val motif: String // "none" | "cobble" | "building" | "stall" | "water" | "bridge" | "tree" | "thicket" | "sand" | "wall" | "snow" | "ruin_floor" | "pillar" | "rail" | "scrap" | "miasma" | "crystal"
) {
    GRASS(
        label = "草原・平地",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#14291D",
        fillHexB = "#102318",
        strokeHex = "#244734",
        motif = "none"
    ),
    THICKET(
        label = "草木・茂み",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#183623",
        fillHexB = "#15301F",
        strokeHex = "#2D5A3F",
        motif = "thicket"
    ),
    FOREST_TREE(
        label = "樹木（通行不可・遮蔽）",
        passableGround = false,
        passableFlying = false,
        blocksLineOfSight = true,
        fillHexA = "#0F291A",
        fillHexB = "#0D2417",
        strokeHex = "#22C55E",
        motif = "tree"
    ),
    COBBLESTONE(
        label = "石畳・街道",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#1C2536",
        fillHexB = "#172030",
        strokeHex = "#334155",
        motif = "cobble"
    ),
    BUILDING(
        label = "建物・家屋（通行不可・遮蔽）",
        passableGround = false,
        passableFlying = false,
        blocksLineOfSight = true,
        fillHexA = "#2A1F2D",
        fillHexB = "#251B28",
        strokeHex = "#94A3B8",
        motif = "building"
    ),
    MARKET_STALL(
        label = "露店・木箱（通行不可）",
        passableGround = false,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#2C2218",
        fillHexB = "#261D14",
        strokeHex = "#D97706",
        motif = "stall"
    ),
    CANAL_WATER(
        label = "水路・運河（歩行不可・飛行可）",
        passableGround = false,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#0B2942",
        fillHexB = "#092238",
        strokeHex = "#0284C7",
        motif = "water"
    ),
    BRIDGE(
        label = "石橋・桟橋",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#3B2A1A",
        fillHexB = "#332416",
        strokeHex = "#F59E0B",
        motif = "bridge"
    ),
    DESERT_SAND(
        label = "砂漠・砂地",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#332613",
        fillHexB = "#2C2010",
        strokeHex = "#78572A",
        motif = "sand"
    ),
    SANDSTONE_WALL(
        label = "城塞壁・岩柱（通行不可・遮蔽）",
        passableGround = false,
        passableFlying = false,
        blocksLineOfSight = true,
        fillHexA = "#3F2E1E",
        fillHexB = "#362719",
        strokeHex = "#FBBF24",
        motif = "wall"
    ),
    SNOW_ICE(
        label = "雪原・凍土",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#1C2E40",
        fillHexB = "#172738",
        strokeHex = "#476B8E",
        motif = "snow"
    ),
    RUIN_FLOOR(
        label = "迷宮石床・遺跡",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#181F2C",
        fillHexB = "#131924",
        strokeHex = "#2E3B52",
        motif = "ruin_floor"
    ),
    RUIN_PILLAR(
        label = "迷宮壁・石柱（通行不可・遮蔽）",
        passableGround = false,
        passableFlying = false,
        blocksLineOfSight = true,
        fillHexA = "#2B3445",
        fillHexB = "#242C3B",
        strokeHex = "#94A3B8",
        motif = "pillar"
    ),
    RAIL_TRACK(
        label = "魔動鉄道線路",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#23232A",
        fillHexB = "#1E1E24",
        strokeHex = "#64748B",
        motif = "rail"
    ),
    MAGITECH_SCRAP(
        label = "魔動機残骸・蒸気管（通行不可・遮蔽）",
        passableGround = false,
        passableFlying = false,
        blocksLineOfSight = true,
        fillHexA = "#1D2A3A",
        fillHexB = "#182330",
        strokeHex = "#38BDF8",
        motif = "scrap"
    ),
    ABYSS_MIASMA(
        label = "魔域大地・奈落床",
        passableGround = true,
        passableFlying = true,
        blocksLineOfSight = false,
        fillHexA = "#20112E",
        fillHexB = "#1A0D26",
        strokeHex = "#4C1D95",
        motif = "miasma"
    ),
    ABYSS_CRYSTAL(
        label = "奈落結晶柱（通行不可・遮蔽）",
        passableGround = false,
        passableFlying = false,
        blocksLineOfSight = true,
        fillHexA = "#3B0F47",
        fillHexB = "#310B3B",
        strokeHex = "#E879F9",
        motif = "crystal"
    );

    fun isPassable(canFly: Boolean): Boolean = if (canFly) passableFlying else passableGround
}

/**
 * ラクシア世界の地域・風土・戦闘シチュエーションに応じた12種の戦場テーマ
 */
enum class HexBattlefieldTheme(
    val shortName: String,
    val title: String,
    val subtitle: String
) {
    URBAN_STREET(
        shortName = "市街地",
        title = "🏙 市街地・石畳大通りと建物群",
        subtitle = "グランゼール・マカジャハット・ウル・ヴァ・ドゥール等の市街戦（建物は通行不可＆射線遮蔽）"
    ),
    CANAL_PORT_CITY(
        shortName = "水路港街",
        title = "🌉 水路港湾都市・運河と石橋",
        subtitle = "ハーヴェス王国・ハルシカ商協国・河港街（水路は歩行不可、石橋が戦術上の要衝）"
    ),
    VICE_CITY_BACKALLEY(
        shortName = "悪徳路地",
        title = "🏚 ヴァイスシティ・裏路地と暗渠",
        subtitle = "旧市街の入り組んだ建物・木箱バリケード・暗渠水路が交錯する市街戦場"
    ),
    LABYRINTH_DUNGEON(
        shortName = "迷宮遺跡",
        title = "🏛 迷宮・古代地下遺跡",
        subtitle = "魔剣の迷宮〈欠片喰らい〉・枯れた迷宮・水没宮殿・チカトロ（石壁と古代柱が射線を遮る）"
    ),
    MAGITECH_RAIL_YARD(
        shortName = "魔動鉄道",
        title = "🚂 鉄鋼都市・魔動鉄道と魔動死骸区",
        subtitle = "キングスフォール・ドーデン横断鉄道・魔動死骸区（鉄道路線と魔動機残骸）"
    ),
    SACRED_FOREST(
        shortName = "魔力の森",
        title = "🌲 魔力の森・大樹海",
        subtitle = "コロロポッカ・フレジア森林国・セブレイ大樹海・妖精郷アヴァルフ（巨木が射線を遮る森林戦）"
    ),
    DESERT_FORTRESS(
        shortName = "砂漠城塞",
        title = "🏜 カスロット砂漠・オアシス城塞",
        subtitle = "ラージャハ帝国・ミラージュ共和連邦（砂丘・砂岩壁・オアシス水辺）"
    ),
    SNOW_HIGHLAND(
        shortName = "豪雪防壁",
        title = "❄ 豪雪山岳・北方の防壁",
        subtitle = "ダイケホーン・スフバール聖鉄鎖公国・ヒスドゥール・“奈落の壁”（凍土と防壁塔）"
    ),
    GRASSLAND_HIGHWAY(
        shortName = "草原街道",
        title = "🌿 大草原と交易街道",
        subtitle = "マグノア草原国・エユトルゴ騎兵国・サンリオン街道（中央街道と見通しの良い草原）"
    ),
    FLOATING_SKY_ISLE(
        shortName = "浮遊白磁",
        title = "✨ 天空浮遊島・白磁の魔導宮",
        subtitle = "天空都市サンドキア・オルフィード湖国・ユーシズ魔法学舎・ハールーン（白石床と水盤・マナ結晶）"
    ),
    ARENA_COLOSSEUM(
        shortName = "大闘技場",
        title = "⚔ 大闘技場コロシアム",
        subtitle = "ジニアスタ闘技場・常夜紅城地下闘技場（外周観客席壁に囲まれた円形決闘場と4本の闘技柱）"
    ),
    SHALLOW_ABYSS(
        shortName = "奈落魔域",
        title = "🕳 “奈落の魔域”・アビス深奥",
        subtitle = "シャロウアビス・北方“奈落”・髑髏城・ザムサスカ魔王領（瘴気大地と歪んだ奈落結晶柱）"
    )
}

/**
 * 熟練戦闘ヘクスマップの地形タイル保持・地域連動生成・障害物回避BFS経路探索・地形遮蔽判定クラス
 */
class HexTerrainMap(
    val theme: HexBattlefieldTheme,
    val encounterDistanceM: Int,
    private val explicitTiles: Map<HexCoord, HexTileType>,
    val defaultOuterTile: HexTileType
) {
    fun tileAt(q: Int, r: Int): HexTileType =
        explicitTiles[HexCoord(q, r)] ?: defaultOuterTile

    fun tileAt(h: HexCoord): HexTileType =
        explicitTiles[h] ?: defaultOuterTile

    fun isPassable(q: Int, r: Int, canFly: Boolean = false): Boolean =
        tileAt(q, r).isPassable(canFly)

    /**
     * 指定座標が建物・水路等の通行不可タイルだった場合、最も近い通行可能ヘクスを返す（初期配置・乱戦吸着の完全保証）
     */
    fun nearestPassableHex(
        q: Int,
        r: Int,
        canFly: Boolean = false,
        excluded: Set<HexCoord> = emptySet(),
        minEnemyDistanceFrom: Pair<List<HexCoord>, Int>? = null
    ): HexCoord {
        val origin = HexCoord(q, r)
        for (rad in 0..12) {
            val ring = HexCoord.hexesInRange(q, r, rad)
                .filter { HexCoord.distance(origin, it) == rad }
                .sortedWith(compareBy<HexCoord> { abs(it.r - r) }.thenBy { abs(it.q - q) })
            for (cand in ring) {
                if (cand in excluded) continue
                if (!isPassable(cand.q, cand.r, canFly)) continue
                if (minEnemyDistanceFrom != null) {
                    val (foeHexes, minD) = minEnemyDistanceFrom
                    if (foeHexes.any { HexCoord.distance(cand, it) < minD }) continue
                }
                return cand
            }
        }
        return origin
    }

    /**
     * 建物・水路等の障害物を迂回する実歩行距離マップ（1ステップ ＝ 1m）をBFSで算出
     * 盤面の「水色（1〜3m制限移動）」「緑（4〜移動力m通常移動）」ハイライトと完全一致する！
     */
    fun computeReachableDistanceMap(
        startQ: Int,
        startR: Int,
        maxSteps: Int,
        canFly: Boolean = false
    ): Map<HexCoord, Int> {
        val start = HexCoord(startQ, startR)
        if (maxSteps <= 0) return mapOf(start to 0)
        val distMap = HashMap<HexCoord, Int>()
        val queue = ArrayDeque<HexCoord>()
        distMap[start] = 0
        queue.add(start)

        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            val d = distMap[cur] ?: continue
            if (d >= maxSteps) continue
            for (dir in HexCoord.DIRECTIONS_6) {
                val nxt = HexCoord(cur.q + dir.q, cur.r + dir.r)
                if (distMap.containsKey(nxt)) continue
                if (!isPassable(nxt.q, nxt.r, canFly)) continue
                distMap[nxt] = d + 1
                queue.add(nxt)
            }
        }
        return distMap
    }

    /**
     * 始点から終点まで建物・水路等の通行不可ヘクスを自然に迂回する最短ステップ経路（始点含む N+1 要素）をBFS探索！
     * 到達不能（建物の真上をタップした場合や閉鎖空間）なら null を返す。
     */
    fun findShortestPassablePath(
        startQ: Int,
        startR: Int,
        goalQ: Int,
        goalR: Int,
        canFly: Boolean = false,
        maxSearchSteps: Int = 65
    ): List<HexCoord>? {
        val start = HexCoord(startQ, startR)
        val goal = HexCoord(goalQ, goalR)
        if (start == goal) return listOf(start)
        if (!isPassable(goalQ, goalR, canFly)) return null
        if (HexCoord.distance(start, goal) > maxSearchSteps) return null

        val parent = HashMap<HexCoord, HexCoord>()
        val dist = HashMap<HexCoord, Int>()
        val queue = ArrayDeque<HexCoord>()
        dist[start] = 0
        queue.add(start)

        val (gmx, gmy) = goal.toMeterCartesian()
        val (smx, smy) = start.toMeterCartesian()

        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            val d = dist[cur] ?: continue
            if (cur == goal) break
            if (d >= maxSearchSteps) continue

            // 直線に最も近い自然な経路を選ぶため、始点-終点直線に近い隣接方向から優先探索
            val sortedDirs = HexCoord.DIRECTIONS_6.sortedBy { dir ->
                val nh = HexCoord(cur.q + dir.q, cur.r + dir.r)
                val (nmx, nmy) = nh.toMeterCartesian()
                val (perp, _) = ExpertCombatRules.pointToSegmentDistanceAndParam(nmx, nmy, smx, smy, gmx, gmy)
                HexCoord.distance(nh, goal) * 10.0 + perp
            }

            for (dir in sortedDirs) {
                val nxt = HexCoord(cur.q + dir.q, cur.r + dir.r)
                if (dist.containsKey(nxt)) continue
                if (!isPassable(nxt.q, nxt.r, canFly)) continue
                dist[nxt] = d + 1
                parent[nxt] = cur
                queue.add(nxt)
            }
        }

        if (!parent.containsKey(goal)) return null
        val path = ArrayList<HexCoord>()
        var curr: HexCoord? = goal
        while (curr != null) {
            path.add(curr)
            curr = parent[curr]
        }
        path.reverse()
        return path
    }

    /**
     * 建物・迷宮壁・巨木などの高層地形タイルによる射線遮蔽チェック
     * ※ 建物や岩壁・石柱などの物理壁は《鷹の目》でも貫通できない（キャラクター遮蔽とは独立した地形遮蔽）
     */
    fun checkTerrainLineOfSight(q0: Int, r0: Int, q1: Int, r1: Int): Pair<HexCoord, HexTileType>? {
        if (q0 == q1 && r0 == r1) return null
        val (ax, ay) = HexCoord(q0, r0).toMeterCartesian()
        val (bx, by) = HexCoord(q1, r1).toMeterCartesian()
        val segLen = hypot(bx - ax, by - ay)
        if (segLen < 1.1) return null

        val midHex = HexCoord.fromMeterCartesian((ax + bx) / 2.0, (ay + by) / 2.0)
        val searchRad = (HexCoord.distance(q0, r0, q1, r1) / 2) + 2
        var closestT = Double.MAX_VALUE
        var blocker: Pair<HexCoord, HexTileType>? = null

        for (h in HexCoord.hexesInRange(midHex.q, midHex.r, searchRad)) {
            if ((h.q == q0 && h.r == r0) || (h.q == q1 && h.r == r1)) continue
            val tile = tileAt(h)
            if (!tile.blocksLineOfSight) continue
            val (hx, hy) = h.toMeterCartesian()
            val (perpDist, t) = ExpertCombatRules.pointToSegmentDistanceAndParam(hx, hy, ax, ay, bx, by)
            if (t in 0.05..0.95 && perpDist <= 0.56 && t < closestT) {
                closestT = t
                blocker = h to tile
            }
        }
        return blocker
    }

    companion object {
        /**
         * ワールド地域・シナリオ・遭遇種別からラクシア世界の風土に合致するヘクスマップテーマを自動決定！
         */
        fun resolveThemeForContext(
            region: WorldRegion?,
            payload: WorldCombatPayload?,
            scenarioJson: JSONObject?
        ): HexBattlefieldTheme {
            val title = "${payload?.title.orEmpty()} ${scenarioJson?.optString("title").orEmpty()} ${scenarioJson?.optString("battleId").orEmpty()}"
            val srcKind = payload?.sourceKind.orEmpty()
            val regId = payload?.regionId?.ifBlank { region?.id.orEmpty() } ?: region?.id.orEmpty()
            val regText = "${region?.name.orEmpty()} ${region?.climateCulture.orEmpty()} ${region?.tags?.joinToString(" ").orEmpty()} ${region?.regionType.orEmpty()}"

            // 1. 明確な戦闘シチュエーション優先（闘技場 / アビス魔域 / 迷宮ダンジョン / 鉄道）
            if (srcKind == "arena_match" || title.contains("闘技") || regId == "bullight_jiniasta") {
                return HexBattlefieldTheme.ARENA_COLOSSEUM
            }
            if (srcKind in setOf("abyss_guardian", "northern_abyss") ||
                title.contains("魔域") || title.contains("奈落") || title.contains("アビス") ||
                regId in setOf("kolgana_the_abyss", "randorl_skull_castle", "zamsaska_rusea")
            ) {
                return HexBattlefieldTheme.SHALLOW_ABYSS
            }
            if (title.contains("迷宮") || title.contains("欠片喰らい") || title.contains("水没宮殿") ||
                title.contains("地下") || title.contains("醸造") || title.contains("遺跡") ||
                regId == "bullight_chikatro"
            ) {
                return HexBattlefieldTheme.LABYRINTH_DUNGEON
            }
            if (title.contains("列車") || title.contains("鉄道") ||
                regId in setOf("dorden_kingsfall", "bullight_carcass", "dorden_arshonia")
            ) {
                return HexBattlefieldTheme.MAGITECH_RAIL_YARD
            }

            // 2. ヴァイスシティ内の街区・施設シチュエーション
            if (regId == "kolgana_vice_city" || title.contains("ヴァイス")) {
                return if (title.contains("船") || title.contains("河") || title.contains("暗渠") || title.contains("西街区")) {
                    HexBattlefieldTheme.CANAL_PORT_CITY
                } else {
                    HexBattlefieldTheme.VICE_CITY_BACKALLEY
                }
            }

            // 3. ラクシア各地域の気候・風土に基づく自動選定
            return when {
                regId in setOf("bullight_harves", "randorl_halshika", "bullight_bodorof_falls", "kolgana_abyss_sea", "kerdion_expedition_port", "randorl_giginar") ||
                    regText.contains("水路") || regText.contains("港湾") || regText.contains("大河") ->
                    HexBattlefieldTheme.CANAL_PORT_CITY

                regId in setOf("bullight_rajaha", "bullight_mirage") || regText.contains("砂漠") || regText.contains("オアシス") ->
                    HexBattlefieldTheme.DESERT_FORTRESS

                regId in setOf("bullight_dikehorn", "ursila_suhbar", "dorden_hisdule", "kolgana_abyss_wall", "dorden_gokelburg") ||
                    regText.contains("豪雪") || regText.contains("厳冬") || regText.contains("防壁") ->
                    HexBattlefieldTheme.SNOW_HIGHLAND

                regId in setOf("bullight_kororopokka", "dorden_fresia", "ursila_sebrey", "ursila_avalf") ||
                    regText.contains("森林") || regText.contains("大樹海") || regText.contains("妖精") ->
                    HexBattlefieldTheme.SACRED_FOREST

                regId in setOf("bullight_sandkia", "dorden_orfeed", "bullight_yushiz", "ursila_haroon") ||
                    regText.contains("浮遊") || regText.contains("白磁") || regText.contains("魔術") ->
                    HexBattlefieldTheme.FLOATING_SKY_ISLE

                regId in setOf("dorden_magnoa", "ursila_eyutolgo", "kolgana_sanrion", "kolgana_guild_hq") ||
                    srcKind == "travel_ambush" || regText.contains("草原") || regText.contains("牧畜") ->
                    HexBattlefieldTheme.GRASSLAND_HIGHWAY

                regId in setOf("bullight_granzale", "bullight_makajahat", "ursila_ulvadur") ||
                    regText.contains("都市") || regText.contains("市街") ->
                    HexBattlefieldTheme.URBAN_STREET

                else -> HexBattlefieldTheme.URBAN_STREET
            }
        }

        /**
         * 遭遇距離 encounterDistanceM (5m〜30m) に合わせて戦術的にバランスの取れた地形ヘクスマップを生成
         * - 味方初期配置ゾーン (r = -4..1) と敵初期配置ゾーン (r = D-1..D+4) の中央は必ず通行可能に保ちつつ、
         *   中央戦場 (r = 2..D-2) と両翼に地域風土ならではの建物・水路と橋・樹木・石柱・線路を配置！
         */
        fun generate(theme: HexBattlefieldTheme, encounterDistanceM: Int): HexTerrainMap {
            val d = encounterDistanceM.coerceIn(5, 40)
            val tiles = HashMap<HexCoord, HexTileType>()
            val rMin = -7
            val rMax = d + 7
            val midR = d / 2

            // (mx ≈ xCol) となる軸変換ヘルパー: r行において画面中央 (mx=0) 付近の q は -(r / 2)
            fun qAtCol(r: Int, colOffset: Int): Int = -(r / 2) + colOffset

            fun setTile(r: Int, colOffset: Int, type: HexTileType) {
                tiles[HexCoord(qAtCol(r, colOffset), r)] = type
            }

            // 初期配置コア領域（味方 r in -3..1, col in -3..3 ／ 敵 r in d-1..d+3, col in -3..3）は障害物を置かない安全保護枠
            fun isProtectedDeployCore(r: Int, col: Int): Boolean {
                val inAllyCore = r in -3..1 && col in -4..4
                val inEnemyCore = r in (d - 1)..(d + 3) && col in -4..4
                return inAllyCore || inEnemyCore
            }

            val outerDefault = when (theme) {
                HexBattlefieldTheme.URBAN_STREET -> HexTileType.COBBLESTONE
                HexBattlefieldTheme.CANAL_PORT_CITY -> HexTileType.COBBLESTONE
                HexBattlefieldTheme.VICE_CITY_BACKALLEY -> HexTileType.COBBLESTONE
                HexBattlefieldTheme.LABYRINTH_DUNGEON -> HexTileType.RUIN_FLOOR
                HexBattlefieldTheme.MAGITECH_RAIL_YARD -> HexTileType.COBBLESTONE
                HexBattlefieldTheme.SACRED_FOREST -> HexTileType.GRASS
                HexBattlefieldTheme.DESERT_FORTRESS -> HexTileType.DESERT_SAND
                HexBattlefieldTheme.SNOW_HIGHLAND -> HexTileType.SNOW_ICE
                HexBattlefieldTheme.GRASSLAND_HIGHWAY -> HexTileType.GRASS
                HexBattlefieldTheme.FLOATING_SKY_ISLE -> HexTileType.RUIN_FLOOR
                HexBattlefieldTheme.ARENA_COLOSSEUM -> HexTileType.DESERT_SAND
                HexBattlefieldTheme.SHALLOW_ABYSS -> HexTileType.ABYSS_MIASMA
            }

            // まず盤面全域をベース地形で初期化
            for (r in rMin..rMax) {
                for (col in -14..14) {
                    setTile(r, col, outerDefault)
                }
            }

            when (theme) {
                HexBattlefieldTheme.URBAN_STREET -> {
                    // 中央大通り（col -2..2）＋左右に石造りの建物群と脇路地（col ±5..6 は裏通りとして通行可！）
                    for (r in rMin..rMax) {
                        // 建物の町並み（左右 col ±7..10）
                        for (c in listOf(-9, -8, -7, 7, 8, 9)) {
                            if ((r + 20) % 5 != 0) setTile(r, c, HexTileType.BUILDING)
                        }
                    }
                    // 戦場中盤の建物ブロックと市場の露店（遮蔽を使って射撃をかわしたり路地を回り込める！）
                    if (d >= 8) {
                        for (r in 2..(d - 2)) {
                            if (isProtectedDeployCore(r, -4)) continue
                            if (r in (midR - 2)..(midR + 1)) {
                                setTile(r, -4, HexTileType.BUILDING)
                                setTile(r, -3, if (r == midR) HexTileType.MARKET_STALL else HexTileType.BUILDING)
                                setTile(r, 4, HexTileType.BUILDING)
                                setTile(r, 3, if (r == midR - 1) HexTileType.MARKET_STALL else HexTileType.BUILDING)
                            } else if ((r + 1) % 4 == 0) {
                                setTile(r, -4, HexTileType.MARKET_STALL)
                                setTile(r, 4, HexTileType.MARKET_STALL)
                            }
                        }
                    }
                }

                HexBattlefieldTheme.CANAL_PORT_CITY -> {
                    // ハーヴェス・ハルシカ・河港街：戦場中央を横切る運河と2本の石橋＋川沿いの倉庫建物
                    val canalRows = if (d >= 12) listOf(midR - 1, midR) else listOf(midR)
                    for (r in canalRows) {
                        if (r in 2..(d - 2)) {
                            for (col in -13..13) {
                                val isBridge = col in -1..1 || col in -6..-5 || col in 5..6
                                setTile(r, col, if (isBridge) HexTileType.BRIDGE else HexTileType.CANAL_WATER)
                            }
                        }
                    }
                    for (r in rMin..rMax) {
                        if (r in canalRows) continue
                        for (c in listOf(-9, -8, 8, 9)) {
                            if ((r + 24) % 4 != 0) setTile(r, c, HexTileType.BUILDING)
                        }
                        if (!isProtectedDeployCore(r, -3) && (r == midR - 3 || r == midR + 2)) {
                            setTile(r, -3, HexTileType.MARKET_STALL)
                            setTile(r, 3, HexTileType.BUILDING)
                        }
                    }
                }

                HexBattlefieldTheme.VICE_CITY_BACKALLEY -> {
                    // ヴァイスシティ裏路地：両側に密集するスラム建物群・暗渠の細い水路・木箱バリケード
                    for (r in rMin..rMax) {
                        setTile(r, -6, if ((r + 30) % 6 == 0) HexTileType.BRIDGE else HexTileType.CANAL_WATER)
                        for (c in listOf(-9, -8, 7, 8, 9)) {
                            if ((r + 18) % 4 != 0) setTile(r, c, HexTileType.BUILDING)
                        }
                    }
                    if (d >= 8) {
                        for (r in 2..(d - 2)) {
                            if (r == midR - 1 || r == midR) {
                                setTile(r, -2, HexTileType.BUILDING)
                                setTile(r, 3, HexTileType.BUILDING)
                                setTile(r, 4, HexTileType.BUILDING)
                            }
                            if (r == midR + 2 && !isProtectedDeployCore(r, 1)) {
                                setTile(r, -4, HexTileType.MARKET_STALL)
                                setTile(r, 1, HexTileType.MARKET_STALL)
                            }
                            if (r == midR - 3 && !isProtectedDeployCore(r, -1)) {
                                setTile(r, -1, HexTileType.MARKET_STALL)
                                setTile(r, 5, HexTileType.BUILDING)
                            }
                        }
                    }
                }

                HexBattlefieldTheme.LABYRINTH_DUNGEON -> {
                    // 迷宮・遺跡：左右を画する重厚な迷宮石壁（col ±6 以遠）と広間内の古代石柱列
                    for (r in rMin..rMax) {
                        for (c in -14..14) {
                            if (abs(c) >= 7) setTile(r, c, HexTileType.RUIN_PILLAR)
                        }
                        if (r in 2..(d - 2) && (r - 2) % 3 == 1) {
                            setTile(r, -3, HexTileType.RUIN_PILLAR)
                            setTile(r, 3, HexTileType.RUIN_PILLAR)
                        }
                    }
                    if (d >= 12) {
                        setTile(midR, 0, HexTileType.RUIN_PILLAR)
                    }
                }

                HexBattlefieldTheme.MAGITECH_RAIL_YARD -> {
                    // キングスフォール・横断鉄道・魔動死骸区：南北または斜めに貫く複線レールと魔動機残骸
                    for (r in rMin..rMax) {
                        setTile(r, -2, HexTileType.RAIL_TRACK)
                        setTile(r, 2, HexTileType.RAIL_TRACK)
                        for (c in listOf(-8, -7, 7, 8)) {
                            if ((r + 15) % 4 != 0) setTile(r, c, HexTileType.BUILDING)
                        }
                        if (r in 2..(d - 2) && !isProtectedDeployCore(r, 0)) {
                            if (r == midR || r == midR - 1) {
                                setTile(r, -4, HexTileType.MAGITECH_SCRAP)
                                setTile(r, 4, HexTileType.MAGITECH_SCRAP)
                            } else if (r == midR + 2) {
                                setTile(r, 0, HexTileType.MAGITECH_SCRAP)
                            }
                        }
                    }
                }

                HexBattlefieldTheme.SACRED_FOREST -> {
                    // コロロポッカ・フレジア・セブレイ・アヴァルフ：木漏れ日の小径と巨木・茂み・清流
                    for (r in rMin..rMax) {
                        for (c in -13..13) {
                            if (abs(c) <= 1) {
                                setTile(r, c, HexTileType.THICKET)
                            } else if (abs(c) >= 7 && (r + abs(c)) % 2 == 0) {
                                setTile(r, c, HexTileType.FOREST_TREE)
                            } else if ((r * 3 + c * 5 + 40) % 7 == 0 && !isProtectedDeployCore(r, c)) {
                                setTile(r, c, HexTileType.FOREST_TREE)
                            } else if ((r + c + 40) % 3 == 0) {
                                setTile(r, c, HexTileType.THICKET)
                            }
                        }
                    }
                    if (d >= 10) {
                        setTile(midR, -2, HexTileType.FOREST_TREE)
                        setTile(midR + 1, 2, HexTileType.FOREST_TREE)
                    }
                }

                HexBattlefieldTheme.DESERT_FORTRESS -> {
                    // ラージャハ帝国・カスロット砂漠：オアシス水場と砂岩の防壁・岩柱
                    for (r in rMin..rMax) {
                        if (abs(r - midR) <= 1 && r in 2..(d - 2)) {
                            setTile(r, -5, HexTileType.CANAL_WATER)
                            setTile(r, -4, HexTileType.CANAL_WATER)
                            setTile(r, -3, HexTileType.THICKET)
                        }
                        if (r in 2..(d - 2)) {
                            if (r == midR - 1) {
                                setTile(r, 2, HexTileType.SANDSTONE_WALL)
                                setTile(r, 3, HexTileType.SANDSTONE_WALL)
                            }
                            if (r == midR + 2 && !isProtectedDeployCore(r, -2)) {
                                setTile(r, -2, HexTileType.SANDSTONE_WALL)
                            }
                        }
                        for (c in listOf(-9, -8, 8, 9)) {
                            if ((r + 12) % 3 != 0) setTile(r, c, HexTileType.SANDSTONE_WALL)
                        }
                    }
                }

                HexBattlefieldTheme.SNOW_HIGHLAND -> {
                    // ダイケホーン・スフバール・奈落の壁：雪原の中の石畳防衛路と防壁塔・針葉樹
                    for (r in rMin..rMax) {
                        setTile(r, 0, HexTileType.COBBLESTONE)
                        for (c in listOf(-8, 8)) {
                            if ((r + 18) % 3 == 0) setTile(r, c, HexTileType.FOREST_TREE)
                            else setTile(r, c, HexTileType.SANDSTONE_WALL)
                        }
                        if (r in 2..(d - 2) && (r == midR || r == midR - 2)) {
                            setTile(r, -3, HexTileType.SANDSTONE_WALL)
                            setTile(r, 3, HexTileType.SANDSTONE_WALL)
                        }
                    }
                }

                HexBattlefieldTheme.GRASSLAND_HIGHWAY -> {
                    // マグノア・エユトルゴ・交易街道：中央を走る石畳街道と草原の木立・荷馬車
                    for (r in rMin..rMax) {
                        for (c in -1..1) setTile(r, c, HexTileType.COBBLESTONE)
                        for (c in -12..12) {
                            if (abs(c) >= 5 && (r * 2 + c * 3 + 50) % 8 == 0 && !isProtectedDeployCore(r, c)) {
                                setTile(r, c, HexTileType.FOREST_TREE)
                            } else if (abs(c) >= 3 && (r + c + 30) % 4 == 0) {
                                setTile(r, c, HexTileType.THICKET)
                            }
                        }
                    }
                    if (d >= 10) {
                        setTile(midR, -3, HexTileType.MARKET_STALL)
                        setTile(midR + 1, 3, HexTileType.FOREST_TREE)
                    }
                }

                HexBattlefieldTheme.FLOATING_SKY_ISLE -> {
                    // サンドキア・オルフィード・ユーシズ：白石宮殿タイルと左右の水盤・マナ結晶柱
                    for (r in rMin..rMax) {
                        for (c in listOf(-6, -5, 5, 6)) {
                            if (r in 1..(d - 1)) {
                                setTile(r, c, if (r == midR) HexTileType.BRIDGE else HexTileType.CANAL_WATER)
                            }
                        }
                        if (r in 2..(d - 2) && (r == midR - 2 || r == midR + 2)) {
                            setTile(r, -3, HexTileType.RUIN_PILLAR)
                            setTile(r, 3, HexTileType.RUIN_PILLAR)
                        }
                    }
                }

                HexBattlefieldTheme.ARENA_COLOSSEUM -> {
                    // ジニアスタ闘技場・常夜紅城闘技場：外周観客席壁＋4本の闘技石柱
                    val centerHex = HexCoord(qAtCol(midR, 0), midR)
                    val arenaRadius = max(7, (d / 2) + 5)
                    for (r in rMin..rMax) {
                        for (c in -14..14) {
                            val h = HexCoord(qAtCol(r, c), r)
                            val distFromCenter = HexCoord.distance(centerHex, h)
                            if (distFromCenter >= arenaRadius && !isProtectedDeployCore(r, c)) {
                                tiles[h] = HexTileType.SANDSTONE_WALL
                            } else if (distFromCenter == arenaRadius - 1) {
                                tiles[h] = HexTileType.COBBLESTONE
                            }
                        }
                    }
                    if (d >= 10) {
                        setTile(midR - 2, -3, HexTileType.RUIN_PILLAR)
                        setTile(midR - 2, 3, HexTileType.RUIN_PILLAR)
                        setTile(midR + 2, -3, HexTileType.RUIN_PILLAR)
                        setTile(midR + 2, 3, HexTileType.RUIN_PILLAR)
                    }
                }

                HexBattlefieldTheme.SHALLOW_ABYSS -> {
                    // 奈落の魔域・アビス深奥：瘴気の大地と不気味な奈落結晶柱・亀裂水脈
                    for (r in rMin..rMax) {
                        for (c in -13..13) {
                            if (abs(c) >= 8 && (r + abs(c) + 20) % 2 == 0) {
                                setTile(r, c, HexTileType.ABYSS_CRYSTAL)
                            } else if (r in 2..(d - 2) && !isProtectedDeployCore(r, c)) {
                                if ((r == midR - 1 && (c == -3 || c == 2)) ||
                                    (r == midR + 1 && (c == -2 || c == 3))
                                ) {
                                    setTile(r, c, HexTileType.ABYSS_CRYSTAL)
                                }
                            }
                        }
                    }
                }
            }

            return HexTerrainMap(
                theme = theme,
                encounterDistanceM = d,
                explicitTiles = tiles,
                defaultOuterTile = outerDefault
            )
        }
    }
}
