package com.example.sw25floating.world

import com.example.sw25floating.character.MartialSchoolCatalog
import com.example.sw25floating.data.Sw25Database
import com.example.sw25floating.data.WorldFacility
import com.example.sw25floating.data.WorldNpc
import com.example.sw25floating.data.WorldRegion
import org.json.JSONObject
import kotlin.math.abs

/**
 * 全49拠点の「固有街マップ構造」「施設・商店・建物の配置」「重要NPCの建物割り当て」「多様な職業をもつ住民生成」エンジン（v16）
 *
 * - NPCタブからの直接会話を廃止し、「その街の該当する建物に入った時のみ会話が成立する」空間体験を実現
 * - 全49拠点それぞれに地形・都市構造（環城線鉄道都市／大迷宮門都市／河分断悪徳都市／浮遊星座群島／五区画魔導学園都市／
 *   運河港湾都市／円形闘技場都市／砂漠城塞・隊商宿営／世界樹冠都市／北壁要塞／雪嶺温泉郷／前線野営地）を反映した固有マップ座標を付与
 * - 重要NPC（306名）に加え、建物種別と地域文化・種族分布に合致した40職種以上の「街の住民（TownResident）」を各建物へ配置
 */
object TownMapAndBuildingEngine {

    enum class UrbanMapTheme(
        val label: String,
        val groundHex: String,
        val accentRoadHex: String,
        val waterOrTrackHex: String
    ) {
        RING_RAIL_METROPOLIS("環城線・鉄道首都", "#0D1524", "#64748B", "#F59E0B"),
        LABYRINTH_GATE_CAPITAL("大迷宮門・迷宮王都", "#121626", "#94A3B8", "#8B5CF6"),
        RIVER_DIVIDED_VICE("大河分断・新旧街区", "#111320", "#64748B", "#0284C7"),
        FLOATING_CONSTELLATION("浮遊群星・空路都市", "#091326", "#7DD3FC", "#38BDF8"),
        ACADEMY_PENTAGON("五区画・魔導学府", "#10162B", "#818CF8", "#38BDF8"),
        HARBOR_CANAL_CITY("運河・外洋港湾都市", "#0A1929", "#94A3B8", "#0EA5E9"),
        COLOSSEUM_RING("円形闘技場・興行都市", "#1A1418", "#D97706", "#F43F5E"),
        DESERT_OASIS_CITADEL("砂漠城塞・隊商オアシス", "#1C1610", "#D97706", "#14B8A6"),
        FOREST_CANOPY_SANCTUARY("聖樹・大樹海集落", "#0B1D17", "#65A30D", "#2DD4BF"),
        FORTRESS_FRONTIER_WALL("対奈落城塞・前線拠点", "#131822", "#64748B", "#EF4444"),
        MOUNTAIN_SNOW_THERMAL("雪嶺・火山温泉郷", "#111B29", "#93C5FD", "#38BDF8"),
        STEPPE_RIVER_CROSSROAD("草原・湖畔・街道都市", "#0F1A1C", "#A3A3A3", "#0EA5E9"),
        RUIN_WILDERNESS_CAMP("未踏遺跡・魔域前線野営", "#16111D", "#6B7280", "#A855F7")
    }

    enum class BuildingCategory(
        val label: String,
        val defaultIcon: String,
        val pinBgHex: String,
        val pinBorderHex: String
    ) {
        GUILD("ギルド・詰所", "⚔", "#451A03", "#F59E0B"),
        SHOP("商店・市場", "🛒", "#064E3B", "#10B981"),
        FORGE("鍛冶・工房", "🔨", "#7C2D12", "#F97316"),
        INN("宿屋・酒場", "🛏", "#1E3A8A", "#60A5FA"),
        TEMPLE("神殿・聖堂", "⛪", "#164E63", "#22D3EE"),
        ARENA_DOJO("闘技場・道場", "🏟", "#4C0519", "#FB7185"),
        PALACE_HALL("王城・公邸・議事堂", "🏰", "#3B0764", "#C084FC"),
        ACADEMY_LAB("学府・図書館・研究所", "📚", "#1E1B4B", "#818CF8"),
        TRANSIT_PORT("駅・港・騎獣厩舎", "🚂", "#0F2942", "#38BDF8"),
        PLAZA_RESIDENTIAL("広場・職人街・住宅", "🏘", "#1E293B", "#94A3B8"),
        BACK_ALLEY_WATCH("裏通り・警戒区画", "🌑", "#271726", "#F472B6")
    }

    data class TownResident(
        val id: String,
        val regionId: String,
        val regionName: String,
        val buildingId: String,
        val buildingName: String,
        val name: String,
        val jobTitle: String,
        val race: String,
        val gender: String,
        val ageLabel: String,
        val demeanor: String,
        val greeting: String,
        val workTalk: String,
        val townTalk: String,
        val rumorOrVipHint: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("regionId", regionId)
            put("regionName", regionName)
            put("buildingId", buildingId)
            put("buildingName", buildingName)
            put("name", name)
            put("jobTitle", jobTitle)
            put("race", race)
            put("gender", gender)
            put("ageLabel", ageLabel)
            put("demeanor", demeanor)
            put("greeting", greeting)
            put("workTalk", workTalk)
            put("townTalk", townTalk)
            put("rumorOrVipHint", rumorOrVipHint)
        }

        companion object {
            fun fromJson(o: JSONObject): TownResident = TownResident(
                id = o.optString("id"),
                regionId = o.optString("regionId"),
                regionName = o.optString("regionName"),
                buildingId = o.optString("buildingId"),
                buildingName = o.optString("buildingName"),
                name = o.optString("name"),
                jobTitle = o.optString("jobTitle"),
                race = o.optString("race"),
                gender = o.optString("gender"),
                ageLabel = o.optString("ageLabel"),
                demeanor = o.optString("demeanor"),
                greeting = o.optString("greeting"),
                workTalk = o.optString("workTalk"),
                townTalk = o.optString("townTalk"),
                rumorOrVipHint = o.optString("rumorOrVipHint")
            )
        }
    }

    data class DistrictLabelSpec(
        val name: String,
        val x: Float,
        val y: Float
    )

    data class TownBuilding(
        val id: String,
        val regionId: String,
        val pinNumber: Int,
        val name: String,
        val simpleMenuTitle: String,
        val shortMapLabel: String,
        val districtName: String,
        val category: BuildingCategory,
        val icon: String,
        val description: String,
        val mapX: Float, // 0.10f .. 0.90f
        val mapY: Float, // 0.12f .. 0.88f
        val linkedFacility: WorldFacility? = null,
        val hasMartialDojo: Boolean = false,
        val specialServiceKey: String = "", // "kingsfall_rail" | "cyrekode_fly" | "yushiz_doll" | "griffon_platoon"
        val importantNpcs: List<WorldNpc> = emptyList(),
        val residents: List<TownResident> = emptyList()
    )

    data class TownLayoutSpec(
        val region: WorldRegion,
        val theme: UrbanMapTheme,
        val mapSubtitle: String,
        val districtLabels: List<DistrictLabelSpec>,
        val roadEdges: List<Pair<Int, Int>>,
        val buildings: List<TownBuilding>
    )

    // 未開・廃墟・魔域領域（一般商店や住民住宅街を置かず、前線斥候野営地・警戒地点として構成する地域）
    private val WILDERNESS_OR_HOSTILE_REGIONS = setOf(
        "bullight_kororopokka", "bullight_carcass", "bullight_chikatro",
        "dorden_hisdule", "kolgana_the_abyss", "randorl_skull_castle", "zamsaska_rusea"
    )

    fun resolveUrbanTheme(region: WorldRegion): UrbanMapTheme {
        return when (region.id) {
            "dorden_kingsfall" -> UrbanMapTheme.RING_RAIL_METROPOLIS
            "bullight_granzale" -> UrbanMapTheme.LABYRINTH_GATE_CAPITAL
            "kolgana_vice_city" -> UrbanMapTheme.RIVER_DIVIDED_VICE
            "ursila_cyrekode", "bullight_sandkia" -> UrbanMapTheme.FLOATING_CONSTELLATION
            "bullight_yushiz", "ursila_haroon" -> UrbanMapTheme.ACADEMY_PENTAGON
            "bullight_harves", "dorden_arshonia", "aurelm_ailia_aliia",
            "aurelm_nazalea", "kerdion_expedition_port", "kolgana_abyss_sea", "randorl_giginar" ->
                UrbanMapTheme.HARBOR_CANAL_CITY
            "bullight_jiniasta", "bullight_makajahat" -> UrbanMapTheme.COLOSSEUM_RING
            "bullight_rajaha", "aurelm_caravan_camp", "aurelm_zelgafort",
            "aurelm_martias", "aurelm_dadoami" -> UrbanMapTheme.DESERT_OASIS_CITADEL
            "ursila_avalf", "dorden_fresia", "ursila_sebrey" -> UrbanMapTheme.FOREST_CANOPY_SANCTUARY
            "kolgana_oksushilda", "kolgana_guild_hq", "kolgana_abyss_wall",
            "dorden_gokelburg", "ursila_suhbar", "kolgana_kurzholm", "aurelm_ruduk" ->
                UrbanMapTheme.FORTRESS_FRONTIER_WALL
            "bullight_dikehorn", "kolgana_tuulhidar", "aurelm_goldran_peak" ->
                UrbanMapTheme.MOUNTAIN_SNOW_THERMAL
            in WILDERNESS_OR_HOSTILE_REGIONS -> UrbanMapTheme.RUIN_WILDERNESS_CAMP
            else -> UrbanMapTheme.STEPPE_RIVER_CROSSROAD
        }
    }

    fun findBuildingForNpc(db: Sw25Database, region: WorldRegion, npc: WorldNpc): TownBuilding? {
        val layout = buildTownLayout(db, region)
        return layout.buildings.firstOrNull { b -> b.importantNpcs.any { it.id == npc.id } }
    }

    fun buildTownLayout(db: Sw25Database, region: WorldRegion): TownLayoutSpec {
        val theme = resolveUrbanTheme(region)
        val facilities = db.loadWorldFacilities(regionId = region.id)
        val npcs = db.loadWorldNpcs(regionId = region.id)
        val isWilderness = region.id in WILDERNESS_OR_HOSTILE_REGIONS

        val rawBuildings = mutableListOf<MutableBuildingDraft>()

        // 1. 既存DB施設（WorldFacility 146件）をすべて固有建物として配置
        for (fac in facilities) {
            val cat = when (fac.facilityType) {
                "guild" -> if (fac.name.contains("道場") || fac.name.contains("訓練所") || fac.name.contains("鍛錬")) BuildingCategory.ARENA_DOJO else BuildingCategory.GUILD
                "shop" -> BuildingCategory.SHOP
                "forge", "abyss_forge" -> BuildingCategory.FORGE
                "inn" -> BuildingCategory.INN
                "temple" -> if (fac.name.contains("図書館") || fac.name.contains("氷導院")) BuildingCategory.ACADEMY_LAB else BuildingCategory.TEMPLE
                "arena" -> BuildingCategory.ARENA_DOJO
                else -> BuildingCategory.SHOP
            }
            val icon = when (fac.facilityType) {
                "guild" -> if (cat == BuildingCategory.ARENA_DOJO) "🥋" else "⚔"
                "shop" -> "🛒"
                "forge", "abyss_forge" -> "🔨"
                "inn" -> "🛏"
                "temple" -> "⛪"
                "arena" -> "🏟"
                else -> cat.defaultIcon
            }
            val specialKey = when {
                region.id == "dorden_kingsfall" && fac.name.contains("グランドターミナル") -> "kingsfall_rail"
                region.id == "ursila_cyrekode" && fac.name.contains("空遊ギルド") -> "cyrekode_fly"
                region.id == "bullight_yushiz" && fac.name.contains("マギスイーパー") -> "yushiz_doll"
                region.id in setOf("aurelm_caravan_camp", "aurelm_zelgafort", "aurelm_nazalea") &&
                    (fac.facilityType == "forge" || fac.name.contains("メゼー")) -> "griffon_platoon"
                else -> ""
            }
            rawBuildings.add(
                MutableBuildingDraft(
                    id = "bld_fac_${fac.id}",
                    name = fac.name,
                    shortLabel = shortenBuildingName(fac.name),
                    district = inferDistrictFromText(region, fac.name + " " + fac.description, cat),
                    category = cat,
                    icon = icon,
                    description = fac.description.ifBlank { "${region.name}で営業する${cat.label}。" },
                    linkedFacility = fac,
                    hasMartialDojo = cat == BuildingCategory.ARENA_DOJO && !fac.facilityType.equals("arena", true),
                    specialServiceKey = specialKey
                )
            )
        }

        // 2. 都市固有の象徴的建物・統治公邸・専門施設・広場・住宅・裏通りを追加配置
        addCanonicalAndCivicBuildings(region, theme, isWilderness, npcs, rawBuildings)

        // 3. 地域内の全重要NPC（WorldNpc）を最も相応しい建物へ厳密に割り当て
        for (npc in npcs) {
            val targetDraft = matchBestBuildingForNpc(region, npc, rawBuildings)
            targetDraft.npcs.add(npc)
        }

        // 4. 都市テーマと建物カテゴリ・街区に基づいて固有マップ座標 (mapX, mapY) を重複ゼロの3列×N行グリッドスロットへ配置
        val districts = buildDistrictLabels(region, theme)
        assignMapCoordinates(region, theme, rawBuildings)

        // 5. 各建物で働く・暮らす多様な職業の住民（TownResident）を生成して配置
        val finalBuildings = rawBuildings.mapIndexed { idx, d ->
            val residents = generateResidentsForBuilding(region, d, idx, isWilderness)
            TownBuilding(
                id = d.id,
                regionId = region.id,
                pinNumber = idx + 1,
                name = d.name,
                simpleMenuTitle = buildSimpleMenuTitle(d.name, d.category),
                shortMapLabel = d.shortLabel,
                districtName = d.district,
                category = d.category,
                icon = d.icon,
                description = d.description,
                mapX = d.x,
                mapY = d.y,
                linkedFacility = d.linkedFacility,
                hasMartialDojo = d.hasMartialDojo,
                specialServiceKey = d.specialServiceKey,
                importantNpcs = d.npcs.toList(),
                residents = residents
            )
        }

        val roadEdges = buildRoadNetworkEdges(finalBuildings, theme)
        val mapSub = "${theme.label} ｜ 全${finalBuildings.size}施設・建物（重要NPC ${npcs.size}名 ／ 住民 ${finalBuildings.sumOf { b -> val c: Int = b.residents.size; c }}名）"

        return TownLayoutSpec(
            region = region,
            theme = theme,
            mapSubtitle = mapSub,
            districtLabels = districts,
            roadEdges = roadEdges,
            buildings = finalBuildings
        )
    }

    private class MutableBuildingDraft(
        val id: String,
        val name: String,
        val shortLabel: String,
        val district: String,
        val category: BuildingCategory,
        val icon: String,
        val description: String,
        val linkedFacility: WorldFacility? = null,
        val hasMartialDojo: Boolean = false,
        val specialServiceKey: String = "",
        var preferredX: Float? = null,
        var preferredY: Float? = null
    ) {
        val npcs = mutableListOf<WorldNpc>()
        var x: Float = 0.5f
        var y: Float = 0.5f
    }

    private fun shortenBuildingName(raw: String): String {
        val bracketMatch = Regex("〈([^〉]{2,8})〉|「([^」]{2,8})」|『([^』]{2,8})』").find(raw)
        if (bracketMatch != null) {
            val inner = bracketMatch.groupValues.drop(1).firstOrNull { it.isNotBlank() }
            if (!inner.isNullOrBlank()) return if (inner.length > 7) inner.take(6) + "…" else inner
        }
        val cleaned = raw
            .substringAfter("・", raw)
            .substringAfter("：", raw)
            .substringBefore("（")
            .substringBefore("＆")
            .trim()
        return if (cleaned.length > 7) cleaned.take(6) + "…" else cleaned.ifBlank { raw.take(6) }
    }

    private fun buildSimpleMenuTitle(raw: String, cat: BuildingCategory): String {
        // 『世界樹の迷宮』等の街メニューのように一目で分かる簡潔な1行施設名を抽出
        val bracketMatch = Regex("([^・＆（\\s]{0,6}[〈「『][^〉」』]{2,12}[〉」』])").find(raw)
        if (bracketMatch != null) {
            val hit = bracketMatch.groupValues[1].trim()
            if (hit.length in 3..16) return hit
        }
        val primary = raw
            .substringBefore("（")
            .substringBefore("＆")
            .let { s ->
                if (s.contains("・") && s.substringBefore("・").length <= 8) s.substringAfter("・") else s
            }
            .trim()
        return if (primary.length > 16) primary.take(15) + "…" else primary.ifBlank { cat.label }
    }

    private fun inferDistrictFromText(region: WorldRegion, text: String, cat: BuildingCategory): String {
        return when (region.id) {
            "dorden_kingsfall" -> when {
                text.contains("アウンガルテン") || text.contains("学究") || text.contains("智恵の鍵") -> "アウンガルテン駅区"
                text.contains("グランドターミナル") || text.contains("大鉄堂") -> "中央ターミナル区"
                text.contains("高炉") || text.contains("鍛冶") || text.contains("サンビアード") -> "東部・高炉工業街"
                text.contains("港") || text.contains("魚河岸") || text.contains("ファーグ") -> "南部・グロッソ港区"
                text.contains("トライネヤ") || text.contains("カジノ") -> "西部・トライネヤ街区"
                else -> "環城線沿線街区"
            }
            "bullight_granzale" -> when {
                text.contains("入門") || text.contains("カトレア") || text.contains("灯火") -> "入門街区"
                text.contains("女神") || text.contains("王城") || text.contains("迷宮門") -> "中央迷宮・王城区"
                text.contains("冒険道具") || text.contains("四つの象") || text.contains("職人") -> "冒険道具街区"
                text.contains("西港") || text.contains("封印門") || text.contains("コルンウッド") -> "西港街区"
                text.contains("東港") || text.contains("カジノ") || text.contains("大蔵礁") -> "東港街区"
                text.contains("裁き") -> "裁き街区"
                text.contains("成功者") || text.contains("黒亭") -> "成功者街区"
                text.contains("下町") || text.contains("オーガ") -> "下町・貧民街区"
                else -> "中央迷宮街区"
            }
            "kolgana_vice_city" -> when {
                text.contains("モルガナンシン") || text.contains("黒剣") -> "北西・城塞区[A-4]"
                text.contains("チェザーリ") || text.contains("西街区") || text.contains("船乗り") -> "西街区・河港区"
                text.contains("旧市街") || text.contains("常夜紅城") || text.contains("黒メノウ") -> "東部・旧市街"
                text.contains("茨の館") || text.contains("黒鉄城") -> "街外縁・秘匿区"
                else -> "中央・新市街大通り"
            }
            "bullight_yushiz" -> when {
                text.contains("七色のマナ") || text.contains("学園") || text.contains("マギスイーパー") -> "魔法学園『七色のマナ』"
                text.contains("東区") || text.contains("公王城") || text.contains("図書館") -> "東区・公王城街"
                text.contains("北区") || text.contains("古本") || text.contains("爆熱") -> "北区・古本満腹街"
                text.contains("南区") || text.contains("宿営") || text.contains("資料館") -> "南区・街道宿営区"
                text.contains("西区") || text.contains("孤児院") || text.contains("夢うつつ") -> "西区・住宅歓楽区"
                text.contains("郊外") || text.contains("ヴェイネ") || text.contains("坩堝") -> "都市周辺・郊外"
                else -> "中央区"
            }
            "ursila_cyrekode" -> when {
                text.contains("ガザトオリコ") || text.contains("宮殿") || text.contains("心臓") || text.contains("支道") -> "ガザトオリコ星"
                text.contains("ゴクモーク") || text.contains("五鋼") || text.contains("焔風呂") -> "ゴクモーク星"
                text.contains("トリネス") || text.contains("空遊") -> "トリネスの星屑"
                text.contains("ステアラ") || text.contains("つらら") || text.contains("静寂荘") -> "ステアラ星"
                text.contains("テルメアルノ") || text.contains("キルヒア") || text.contains("共生") -> "テルメアルノ星"
                text.contains("カーリーヴェリ") || text.contains("階梯") || text.contains("無垢") -> "カーリーヴェリ星"
                text.contains("サイレック") && !text.contains("サイレックオード") -> "地上街サイレック"
                else -> "中央浮遊星群"
            }
            else -> when (cat) {
                BuildingCategory.PALACE_HALL -> "中枢・政庁区"
                BuildingCategory.TRANSIT_PORT -> "交通・発着区"
                BuildingCategory.FORGE -> "職人・工房街"
                BuildingCategory.SHOP, BuildingCategory.PLAZA_RESIDENTIAL -> "中央市場・広場"
                BuildingCategory.TEMPLE, BuildingCategory.ACADEMY_LAB -> "聖堂・文教区"
                BuildingCategory.BACK_ALLEY_WATCH -> "外縁・警備区"
                else -> "大通り・中心街"
            }
        }
    }

    private fun addCanonicalAndCivicBuildings(
        region: WorldRegion,
        theme: UrbanMapTheme,
        isWilderness: Boolean,
        npcs: List<WorldNpc>,
        drafts: MutableList<MutableBuildingDraft>
    ) {
        val rid = region.id
        if (isWilderness) {
            if (drafts.isEmpty()) {
                drafts.add(
                    MutableBuildingDraft(
                        id = "bld_${rid}_camp",
                        name = "${region.name.substringBefore("（")}・前線探索野営地",
                        shortLabel = "前線野営地",
                        district = "外縁安全圏",
                        category = BuildingCategory.GUILD,
                        icon = "⛺",
                        description = "危険領域の入口に設営された探索者・斥候たちの前線野営テント。補給確認や現地斥候からの情報収集が行える。",
                        preferredX = 0.28f, preferredY = 0.72f
                    )
                )
            }
            drafts.add(
                MutableBuildingDraft(
                    id = "bld_${rid}_watch",
                    name = "深部警戒監視所・遺跡入口",
                    shortLabel = "深部監視所",
                    district = "深奥境界",
                    category = BuildingCategory.BACK_ALLEY_WATCH,
                    icon = "🚨",
                    description = "魔神やアンデッド、支配者の動向を遠方から監視する前線観測地点。手配書や脅威情報の照会が可能。",
                    preferredX = 0.72f, preferredY = 0.26f
                )
            )
            return
        }

        // 1. 主要大都市の原作固有ランドマーク建物を追加
        when (rid) {
            "dorden_kingsfall" -> {
                drafts.add(MutableBuildingDraft(
                    "bld_kf_presidency", "総裁府＆上下両院議事堂（鋼の元老・鉄の代議）", "総裁府・議事堂", "中央政庁区",
                    BuildingCategory.PALACE_HALL, "🏛", "キングスレイ鉄鋼共和国の中枢。ゴーティエ総裁や元老・代議員たちが国政と鉄道法を議論する。",
                    preferredX = 0.30f, preferredY = 0.26f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_kf_dark_forge", "高炉街・黒炎の秘鍛冶工房＆サンビアード重工", "黒炎秘鍛冶炉", "東部・高炉工業街",
                    BuildingCategory.FORGE, "🔥", "黒煙が立ち上る東部高炉街の奥にある鍛冶区画。他種族との対面を嫌うダークドワーフの秘鍛冶職人や重工名匠が炉を構える。",
                    preferredX = 0.82f, preferredY = 0.44f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_kf_academy", "アウンガルテン遺跡群学究院＆バイロン学園", "遺跡学究院", "アウンガルテン駅区",
                    BuildingCategory.ACADEMY_LAB, "📚", "地下遺跡群の調査研究を担う最高学府と技術者育成学園。教授陣や学生・研究員が行き交う。",
                    preferredX = 0.56f, preferredY = 0.17f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_kf_ring_station", "環城線操車場・鉄道ギルド本部＆駅前クレープ広場", "鉄道ギルド・駅広場", "中央ターミナル区",
                    BuildingCategory.TRANSIT_PORT, "🚂", "定刻運行を司る鉄道ギルド本部と環城線ホーム。駅前には名物クレープ屋台や旅人が集う。",
                    specialServiceKey = "kingsfall_rail", preferredX = 0.50f, preferredY = 0.52f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_kf_port_market", "グロッソ港・ファーグ魚河岸＆香辛料通り", "グロッソ港・魚河岸", "南部・グロッソ港区",
                    BuildingCategory.TRANSIT_PORT, "⚓", "外洋魔動船が発着する港湾と活気あふれる魚河岸・香辛料市場。",
                    preferredX = 0.52f, preferredY = 0.84f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_kf_traineya", "トライネヤ服飾大通り・公認カジノ＆裏路地警戒所", "トライネヤ・カジノ", "西部・トライネヤ街区",
                    BuildingCategory.BACK_ALLEY_WATCH, "🎲", "華やかなファッション街と公認カジノ〈ハニーバッジャー〉の裏手に、衛兵隊が監視する路地裏が広がる。",
                    preferredX = 0.18f, preferredY = 0.62f
                ))
            }
            "bullight_granzale" -> {
                drafts.add(MutableBuildingDraft(
                    "bld_grz_castle", "グランゼール王城＆大迷宮門・財宝鑑定局", "王城・大迷宮門", "中央迷宮・王城区",
                    BuildingCategory.PALACE_HALL, "🏰", "国王ジョエルⅡ世の居城と魔剣の迷宮への唯一の大門。近衛騎士団詰所や出納長ザワーの鑑定局が併設されている。",
                    preferredX = 0.50f, preferredY = 0.22f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_grz_court", "裁き街区・最高裁判所＆中央衛士隊本部", "最高裁判所・衛士隊", "裁き街区",
                    BuildingCategory.PALACE_HALL, "⚖️", "迷宮都市の法秩序を守る裁判所と衛士隊本部。調査探偵や弁護人、衛士たちが出入りする。",
                    preferredX = 0.30f, preferredY = 0.36f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_grz_vip_salon", "成功者街〈純粋なる黒亭〉＆東港「カジノ・イーライオー」", "黒亭・東港カジノ", "東港・成功者街区",
                    BuildingCategory.INN, "💎", "富豪と一流冒険者が集う黒カード会員制サロンおよび巨大カジノ施設。",
                    preferredX = 0.82f, preferredY = 0.38f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_grz_slum", "下町広場・大蔵礁倉庫群＆オーガストリート裏通り", "下町・オーガ通り", "下町・貧民街区",
                    BuildingCategory.BACK_ALLEY_WATCH, "🌑", "占い師の露店や遺品回収屋、そして〈守りの剣〉の加護外となるオーガストリートの顔役が睨みを利かせる区画。",
                    preferredX = 0.78f, preferredY = 0.76f
                ))
            }
            "kolgana_vice_city" -> {
                drafts.add(MutableBuildingDraft(
                    "bld_vc_cesare", "西街区・チェザーリ河港邸＆船乗りの家", "チェザーリ河港邸", "西街区・河港区",
                    BuildingCategory.PALACE_HALL, "🏛", "ビスクーネ河の渡河許可証を掌握する名門チェザーリ邸と老船乗りたちの集会所。",
                    preferredX = 0.18f, preferredY = 0.44f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_vc_thorn", "街外縁・茨の館＆魔女の占いの店", "茨の館・占い店", "街外縁・秘匿区",
                    BuildingCategory.ACADEMY_LAB, "🔮", "深い茨に守られた秘匿館と、レイチェン＆毒舌メイドのコーティが営む占いと薬草の店。",
                    preferredX = 0.26f, preferredY = 0.80f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_vc_silver", "大通り・聖銀同盟事務所＆時計塔屋敷・流民街", "聖銀同盟・時計塔", "中央・新市街大通り",
                    BuildingCategory.BACK_ALLEY_WATCH, "⚖️", "あらゆる仕事を仲介する聖銀同盟、新人冒険者アパート「時計塔屋敷」、および孤児たちが暮らす流民街。",
                    preferredX = 0.54f, preferredY = 0.64f
                ))
            }
            "bullight_yushiz" -> {
                drafts.add(MutableBuildingDraft(
                    "bld_ysz_palace", "東区・ユーシズ公王城＆ロタ貴族サロン・出版局", "ユーシズ公王城", "東区・公王城街",
                    BuildingCategory.PALACE_HALL, "🏰", "“大魔導公”ヴァンデルケンが政務を執る公王城と、東区の貴族サロン・カルディア出版編集部。",
                    preferredX = 0.84f, preferredY = 0.34f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_ysz_campus", "魔法学園『七色のマナ』本館・講義棟・生徒会室", "『七色のマナ』本館", "魔法学園『七色のマナ』",
                    BuildingCategory.ACADEMY_LAB, "🎓", "全13学科を擁する魔導の最高学府。学長室、生徒会室、各学科研究室、ジゴ・マギテカ競技場や歌劇部講堂が並ぶ。",
                    specialServiceKey = "yushiz_doll", preferredX = 0.50f, preferredY = 0.20f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_ysz_commissary", "『七色のマナ』購買部・試作工房＆地下霊廟", "学園購買・地下霊廟", "魔法学園『七色のマナ』",
                    BuildingCategory.FORGE, "🧪", "エゾビ主任が学園試作品を扱う購買部と、伝説の卒業生“大無頼”バンジョウが眠る静謐な地下霊廟。",
                    preferredX = 0.32f, preferredY = 0.24f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_ysz_central", "中央区“刑吏館”・異種族研究所＆古本・魔物屋通り", "刑吏館・古本魔物街", "中央区",
                    BuildingCategory.BACK_ALLEY_WATCH, "⚖️", "違法魔術を取り締まる“刑吏館”と、古書店や魔物調教店が軒を連ねる専門街。",
                    preferredX = 0.48f, preferredY = 0.56f
                ))
            }
            "ursila_cyrekode" -> {
                drafts.add(MutableBuildingDraft(
                    "bld_cyk_palace", "ガザトオリコ星・マルズ宮殿＆評議会議事堂・博物館", "マルズ宮殿・議事堂", "ガザトオリコ星",
                    BuildingCategory.PALACE_HALL, "🏰", "名目領主ゴベリアリ伯爵夫妻のマルズ宮殿と、ミュイアーレ議長率いる評議会議事堂・歴史博物館。",
                    preferredX = 0.50f, preferredY = 0.22f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_cyk_theater", "ゴールザック大劇場・歓楽街〈瑠璃色のまなざし〉＆共生の園", "大劇場・共生の園", "中央浮遊星群",
                    BuildingCategory.PLAZA_RESIDENTIAL, "🎭", "人気俳優や艶やかな女主人が彩る劇場・歓楽星と、生態研究所が置かれた緑の浮遊星。",
                    preferredX = 0.22f, preferredY = 0.38f
                ))
                drafts.add(MutableBuildingDraft(
                    "bld_cyk_ground", "地上街サイレック荷役人協会・日陰の影通り＆支道区", "地上街・支道裏通り", "地上街サイレック",
                    BuildingCategory.BACK_ALLEY_WATCH, "🌑", "浮遊星の影に広がる地上街の荷役協会と、情報屋や復讐代行者が潜む支道区の裏通り。",
                    preferredX = 0.52f, preferredY = 0.84f
                ))
            }
        }

        // 2. まだ統治館・王城がなく、王族・領主・評議長・高官NPCが存在する都市には「王城／公邸／政庁」を自動配置
        val hasPalace = drafts.any { it.category == BuildingCategory.PALACE_HALL }
        val hasRulerNpc = npcs.any {
            val c = NpcConversationEngine.classifyArchetype(it)
            c == NpcConversationEngine.RoleArchetype.MONARCH_SOVEREIGN || c == NpcConversationEngine.RoleArchetype.NOBLE_STATESMAN
        }
        if (!hasPalace && (hasRulerNpc || region.ruler.isNotBlank())) {
            val palaceTitle = when {
                region.name.contains("王国") || region.name.contains("女王国") -> "${region.name.substringBefore("（")}・王城（謁見の間・近衛詰所）"
                region.name.contains("帝国") -> "${region.name.substringBefore("（")}・皇帝宮殿"
                region.name.contains("公国") -> "${region.name.substringBefore("（")}・公王城"
                region.name.contains("共和") || region.name.contains("商協") || region.name.contains("連邦") -> "${region.name.substringBefore("（")}・中央評議会議事堂"
                region.id == "aurelm_caravan_camp" -> "長老メゼー天幕＆黄金鷲獅子の止まり木広場"
                else -> "${region.name.substringBefore("（")}・領主館＆政庁舎"
            }
            drafts.add(
                MutableBuildingDraft(
                    id = "bld_${rid}_palace",
                    name = palaceTitle,
                    shortLabel = shortenBuildingName(palaceTitle),
                    district = "中枢・政庁区",
                    category = BuildingCategory.PALACE_HALL,
                    icon = "🏰",
                    description = "この地を統治する指導者や高官、近衛兵・行政書記が詰める中枢建築。相応の名声や紹介状を持つ者が拝謁を許される。",
                    preferredX = 0.50f, preferredY = 0.18f
                )
            )
        }

        // 3. その地域に伝授流派が存在する都市のみ、該当流派の道場建物を配置（流派が存在しない地域には道場を置かない）
        val hasDojo = drafts.any { it.hasMartialDojo }
        val localSchoolNames = MartialSchoolCatalog.builtInSchoolNamesForRegion(rid)
        if (!hasDojo && localSchoolNames.isNotEmpty()) {
            val schoolTitle = localSchoolNames.first()
            drafts.add(
                MutableBuildingDraft(
                    id = "bld_${rid}_dojo",
                    name = "${schoolTitle}・伝授道場",
                    shortLabel = "流派伝授道場",
                    district = "修練・武家区",
                    category = BuildingCategory.ARENA_DOJO,
                    icon = "🥋",
                    description = "この地域に伝わる【${localSchoolNames.joinToString("／")}】の稽古場。名誉点を捧げて入門・秘伝習得・流派専用装備の授与を受けられる。",
                    hasMartialDojo = true
                )
            )
        }

        // 4. どの街にも「中央広場・職人住宅通り」と「衛兵詰所・交通発着所」を配置し、多様な住民の生活圏を可視化
        if (drafts.none { it.category == BuildingCategory.PLAZA_RESIDENTIAL }) {
            drafts.add(
                MutableBuildingDraft(
                    id = "bld_${rid}_plaza",
                    name = "${region.name.substringBefore("（")}・中央市場広場＆職人長屋通り",
                    shortLabel = "市場広場・住宅街",
                    district = "中央市場・生活区",
                    category = BuildingCategory.PLAZA_RESIDENTIAL,
                    icon = "🏘",
                    description = "パン窯の香ばしい匂いや露店の呼び声が響く市民の生活拠点。様々な仕事をもつ街の住民たちが行き交い、地域の暮らしぶりを肌で感じられる。"
                )
            )
        }
        if (drafts.none { it.category == BuildingCategory.BACK_ALLEY_WATCH || it.category == BuildingCategory.TRANSIT_PORT }) {
            val isPort = theme == UrbanMapTheme.HARBOR_CANAL_CITY
            drafts.add(
                MutableBuildingDraft(
                    id = "bld_${rid}_gatewatch",
                    name = if (isPort) "港湾発着桟橋＆水上警備詰所" else "街道城門・衛兵警備詰所＆馬車発着場",
                    shortLabel = if (isPort) "港桟橋・警備所" else "城門詰所・発着場",
                    district = if (isPort) "港湾・桟橋区" else "城門・街道口",
                    category = BuildingCategory.TRANSIT_PORT,
                    icon = if (isPort) "⚓" else "🛡",
                    description = "旅人や隊商の出入りを検める衛兵詰所と発着場。近隣の街道の危険度や指名手配犯・魔域の警戒情報が集まる。"
                )
            )
        }
    }

    // =========================================================================
    // 重要NPC（306名）の所属・滞在建物マッチング
    // =========================================================================
    private fun matchBestBuildingForNpc(
        region: WorldRegion,
        npc: WorldNpc,
        buildings: List<MutableBuildingDraft>
    ): MutableBuildingDraft {
        val ext = try { JSONObject(npc.extJson) } catch (_: Exception) { JSONObject() }
        val viceTarget = ext.optString("vice_focus_target", "")
        val district = ext.optString("district", "")
        val schoolId = ext.optString("school_id", "")
        val isArenaNpc = ext.optBoolean("arena_npc", false)
        val blob = "${npc.name} ${npc.epithet} ${npc.roleTitle} ${npc.description} $district $viceTarget"

        // 個別IDによる厳密指定（特殊な居場所をもつ重要人物）
        val explicitHint: ((MutableBuildingDraft) -> Boolean)? = when (npc.id) {
            "npc_dark_dwarf_smith", "npc_dl_tuulhidar_dark_dwarf", "npc_dulgrock_sunbeard" -> { b -> b.id == "bld_kf_dark_forge" || b.category == BuildingCategory.FORGE }
            "npc_gautier", "npc_kf_alice_alicedale", "npc_kf_rad_hollyhock" -> { b -> b.id == "bld_kf_presidency" || b.category == BuildingCategory.PALACE_HALL }
            "npc_kf_hartmut_stalf", "npc_kf_lou_alay", "npc_kf_sendor_prof", "npc_kf_lillian_byron" -> { b -> b.id == "bld_kf_academy" || b.category == BuildingCategory.ACADEMY_LAB }
            "npc_kf_friedrich_strasford", "npc_kf_karen_gilliam", "npc_kf_noi_numeric", "npc_kf_fritz_schreiber", "npc_kf_hanna", "npc_kf_kuya" -> { b -> b.id == "bld_kf_ring_station" }
            "npc_kf_vivica_farg", "npc_kf_alberan_faharis", "npc_kf_beol", "npc_kf_zalbed_isis" -> { b -> b.id == "bld_kf_port_market" }
            "npc_kf_gaius", "npc_kf_nira_sisk", "npc_kf_casenum" -> { b -> b.id == "bld_kf_traineya" }
            "npc_grz_joel_ii", "npc_grz_graf", "npc_grz_zawar" -> { b -> b.id == "bld_grz_castle" }
            "npc_grz_lena" -> { b -> b.category == BuildingCategory.PLAZA_RESIDENTIAL || b.id == "bld_grz_castle" }
            "npc_grz_daytona", "npc_grz_elaior" -> { b -> b.id == "bld_grz_vip_salon" }
            "npc_grz_hopt", "npc_grz_rubert", "npc_grz_nasca_nine", "npc_grz_shawn", "npc_grz_thomas" -> { b -> b.id == "bld_grz_court" }
            "npc_grz_garun", "npc_grz_orca", "npc_grz_amizar", "npc_grz_kuriko" -> { b -> b.id == "bld_grz_slum" }
            "npc_vc_yuinie", "npc_vc_queria" -> { b -> b.name.contains("モルガナンシン城") }
            "npc_vc_cesare", "npc_vc_karin", "npc_vc_matthew" -> { b -> b.id == "bld_vc_cesare" }
            "npc_vc_lapyusaris", "npc_vc_edward", "npc_vc_mary", "npc_vc_raychen", "npc_vc_corty" -> { b -> b.id == "bld_vc_thorn" }
            "npc_vc_naguzabara", "npc_vc_walter" -> { b -> b.name.contains("常夜紅城") || b.category == BuildingCategory.ARENA_DOJO }
            "npc_vc_ionis", "npc_vc_uld", "npc_vc_tiera", "npc_vc_claude", "npc_vc_beneas" -> { b -> b.id == "bld_vc_silver" }
            "npc_vanderken_magnus", "npc_ysz_azor", "npc_ysz_digitus", "npc_ysz_alphas_rota", "npc_ysz_sarashine", "npc_ysz_selma", "npc_ysz_karshfuem_doni" -> { b -> b.id == "bld_ysz_palace" }
            "npc_ysz_emery_garnt", "npc_ysz_yelda_yaya", "npc_ysz_jack_garson", "npc_ysz_cornelius_rowny", "npc_ysz_geno_kandenski", "npc_ysz_kron", "npc_ysz_nicolo_noesra", "npc_ysz_rai_weller", "npc_ysz_troira_tinyfell", "npc_ysz_ade_yukirra", "npc_ysz_el", "npc_ysz_ursula", "npc_ysz_rick_petersen", "npc_ysz_jin_grayson" -> { b -> b.id == "bld_ysz_campus" }
            "npc_ysz_ezobi_chichitrov", "npc_ysz_banjo_krobios" -> { b -> b.id == "bld_ysz_commissary" }
            "npc_ysz_finn_handston", "npc_ysz_magisweeper_desk" -> { b -> b.name.contains("マギスイーパー") }
            "npc_ysz_sine_nomine", "npc_ysz_jaydee", "npc_ysz_kicks_barcus", "npc_ysz_janeer" -> { b -> b.id == "bld_ysz_central" }
            "npc_cyk_gilles", "npc_cyk_henrika", "npc_cyk_muiare", "npc_cyk_christa", "npc_cyk_dial" -> { b -> b.id == "bld_cyk_palace" }
            "npc_cyk_amarie", "npc_cyk_arthur", "npc_cyk_wainde", "npc_cyk_thompson", "npc_cyk_ira", "npc_cyk_holhook" -> { b -> b.id == "bld_cyk_theater" }
            "npc_cyk_drac", "npc_cyk_hald", "npc_cyk_kutia", "npc_cyk_randel", "npc_cyk_sturul", "npc_cyk_dirty_heroes", "npc_cyk_sanela", "npc_cyk_lonka" -> { b -> b.id == "bld_cyk_ground" }
            else -> null
        }
        if (explicitHint != null) {
            buildings.firstOrNull(explicitHint)?.let { return it }
        }

        // 敵対人物は衛兵詰所・警戒区画・ギルド手配掲示板へ配置
        if (npc.alignment == "hostile") {
            buildings.firstOrNull { it.category == BuildingCategory.BACK_ALLEY_WATCH }?.let { return it }
            buildings.firstOrNull { it.category == BuildingCategory.GUILD || it.category == BuildingCategory.TRANSIT_PORT }?.let { return it }
        }

        // 施設名キーワード一致（例：『〈女神の微笑み亭〉』『〈智恵の鍵〉』『空遊ギルド』等）
        var bestScore = -1
        var bestBld = buildings.first()
        val arch = NpcConversationEngine.classifyArchetype(npc)

        for (b in buildings) {
            var sc = 0
            // 括弧内の固有店名・施設名の一致を高優先評価
            for (m in Regex("〈([^〉]+)〉|「([^」]+)」|『([^』]+)』").findAll(b.name)) {
                val kw = m.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
                if (kw.length >= 2 && blob.contains(kw)) sc += 30
            }
            if (district.isNotBlank() && b.district.contains(district)) sc += 10
            if (isArenaNpc && b.category == BuildingCategory.ARENA_DOJO) sc += 25
            if (schoolId.isNotBlank() && (b.hasMartialDojo || b.category == BuildingCategory.ARENA_DOJO)) sc += 25

            sc += when (arch) {
                NpcConversationEngine.RoleArchetype.MONARCH_SOVEREIGN,
                NpcConversationEngine.RoleArchetype.NOBLE_STATESMAN ->
                    if (b.category == BuildingCategory.PALACE_HALL) 20 else 0
                NpcConversationEngine.RoleArchetype.KNIGHT_COMMANDER ->
                    when (b.category) {
                        BuildingCategory.PALACE_HALL, BuildingCategory.TRANSIT_PORT, BuildingCategory.GUILD -> 14
                        else -> 0
                    }
                NpcConversationEngine.RoleArchetype.GUILD_LEADER ->
                    if (b.category == BuildingCategory.GUILD) 22 else 0
                NpcConversationEngine.RoleArchetype.SCHOLAR_ARCHMAGE ->
                    when (b.category) {
                        BuildingCategory.ACADEMY_LAB -> 22
                        BuildingCategory.TEMPLE, BuildingCategory.SHOP -> 10
                        else -> 0
                    }
                NpcConversationEngine.RoleArchetype.CLERIC_ORACLE ->
                    if (b.category == BuildingCategory.TEMPLE) 22 else 0
                NpcConversationEngine.RoleArchetype.ARTISAN_SMITH ->
                    if (b.category == BuildingCategory.FORGE) 22 else if (b.category == BuildingCategory.SHOP) 10 else 0
                NpcConversationEngine.RoleArchetype.MARTIAL_ARENA ->
                    if (b.category == BuildingCategory.ARENA_DOJO) 22 else 0
                NpcConversationEngine.RoleArchetype.UNDERWORLD_BROKER ->
                    if (b.category == BuildingCategory.BACK_ALLEY_WATCH) 20 else if (b.category == BuildingCategory.INN) 10 else 0
                NpcConversationEngine.RoleArchetype.MERCHANT_ENTERTAINER ->
                    when (b.category) {
                        BuildingCategory.SHOP, BuildingCategory.INN, BuildingCategory.PLAZA_RESIDENTIAL -> 15
                        else -> 0
                    }
                NpcConversationEngine.RoleArchetype.NON_HUMAN_MYTHIC ->
                    when (b.category) {
                        BuildingCategory.PALACE_HALL, BuildingCategory.TEMPLE -> 16
                        else -> 0
                    }
                NpcConversationEngine.RoleArchetype.CITIZEN_YOUTH ->
                    when (b.category) {
                        BuildingCategory.PLAZA_RESIDENTIAL, BuildingCategory.INN, BuildingCategory.GUILD -> 14
                        else -> 0
                    }
            }
            if (sc > bestScore) {
                bestScore = sc
                bestBld = b
            }
        }
        return bestBld
    }

    // =========================================================================
    // 都市固有マップの街区ラベル・ピン座標計算（全49拠点それぞれ固有の幾何配置）
    // =========================================================================
    private fun buildDistrictLabels(region: WorldRegion, theme: UrbanMapTheme): List<DistrictLabelSpec> {
        return when (region.id) {
            "dorden_kingsfall" -> listOf(
                DistrictLabelSpec("アウンガルテン遺跡区", 0.52f, 0.10f),
                DistrictLabelSpec("中央ターミナル駅", 0.50f, 0.46f),
                DistrictLabelSpec("高炉・工場街", 0.83f, 0.36f),
                DistrictLabelSpec("トライネヤ街区", 0.18f, 0.52f),
                DistrictLabelSpec("グロッソ港区", 0.52f, 0.92f)
            )
            "bullight_granzale" -> listOf(
                DistrictLabelSpec("王城・大迷宮門", 0.50f, 0.11f),
                DistrictLabelSpec("裁き街区", 0.22f, 0.30f),
                DistrictLabelSpec("成功者・東港区", 0.82f, 0.28f),
                DistrictLabelSpec("西港・道具街区", 0.22f, 0.75f),
                DistrictLabelSpec("入門・下町街区", 0.76f, 0.86f)
            )
            "kolgana_vice_city" -> listOf(
                DistrictLabelSpec("モルガナンシン城区", 0.25f, 0.12f),
                DistrictLabelSpec("ビスクーネ河港", 0.16f, 0.52f),
                DistrictLabelSpec("新市街大通り", 0.50f, 0.48f),
                DistrictLabelSpec("旧市街・常夜紅城", 0.80f, 0.36f),
                DistrictLabelSpec("街外縁・茨の館", 0.32f, 0.90f)
            )
            "bullight_yushiz" -> listOf(
                DistrictLabelSpec("学府『七色のマナ』", 0.48f, 0.11f),
                DistrictLabelSpec("北区・古本満腹街", 0.22f, 0.34f),
                DistrictLabelSpec("中央区", 0.50f, 0.50f),
                DistrictLabelSpec("東区・公王城", 0.84f, 0.42f),
                DistrictLabelSpec("南区・西区", 0.48f, 0.89f)
            )
            "ursila_cyrekode" -> listOf(
                DistrictLabelSpec("ガザトオリコ星", 0.50f, 0.11f),
                DistrictLabelSpec("トリネス空遊星", 0.80f, 0.30f),
                DistrictLabelSpec("ゴクモーク鍛冶星", 0.22f, 0.60f),
                DistrictLabelSpec("カーリーヴェリ星", 0.80f, 0.64f),
                DistrictLabelSpec("地上街サイレック", 0.50f, 0.91f)
            )
            else -> when (theme) {
                UrbanMapTheme.HARBOR_CANAL_CITY -> listOf(
                    DistrictLabelSpec("内陸・王城聖堂区", 0.50f, 0.11f),
                    DistrictLabelSpec("運河商業通り", 0.48f, 0.48f),
                    DistrictLabelSpec("外洋埠頭・港湾区", 0.50f, 0.90f)
                )
                UrbanMapTheme.COLOSSEUM_RING -> listOf(
                    DistrictLabelSpec("中央大闘技場・劇場", 0.50f, 0.47f),
                    DistrictLabelSpec("北外輪・貴賓区", 0.50f, 0.11f),
                    DistrictLabelSpec("南外輪・道場露店街", 0.50f, 0.90f)
                )
                UrbanMapTheme.DESERT_OASIS_CITADEL -> listOf(
                    DistrictLabelSpec("城塞中枢・聖堂区", 0.50f, 0.12f),
                    DistrictLabelSpec("オアシス大バザール", 0.50f, 0.50f),
                    DistrictLabelSpec("隊商門・発着広場", 0.50f, 0.90f)
                )
                UrbanMapTheme.FOREST_CANOPY_SANCTUARY -> listOf(
                    DistrictLabelSpec("長老樹・聖樹冠", 0.50f, 0.12f),
                    DistrictLabelSpec("樹間回廊・工房区", 0.50f, 0.52f),
                    DistrictLabelSpec("森の境界・案内所", 0.50f, 0.90f)
                )
                UrbanMapTheme.FORTRESS_FRONTIER_WALL -> listOf(
                    DistrictLabelSpec("北壁防衛線・司令部", 0.50f, 0.12f),
                    DistrictLabelSpec("軍需廠・鍛錬広場", 0.50f, 0.50f),
                    DistrictLabelSpec("後方補給・宿営区", 0.50f, 0.90f)
                )
                UrbanMapTheme.RUIN_WILDERNESS_CAMP -> listOf(
                    DistrictLabelSpec("深奥危険領域", 0.72f, 0.14f),
                    DistrictLabelSpec("前線野営・観測圏", 0.30f, 0.88f)
                )
                else -> listOf(
                    DistrictLabelSpec("政庁・聖堂高台", 0.50f, 0.12f),
                    DistrictLabelSpec("中央広場・大通り", 0.50f, 0.50f),
                    DistrictLabelSpec("街道門・職人街", 0.50f, 0.90f)
                )
            }
        }
    }

    private fun categoryNorthSouthBand(cat: BuildingCategory): Int = when (cat) {
        BuildingCategory.PALACE_HALL -> 0
        BuildingCategory.ACADEMY_LAB -> 1
        BuildingCategory.TEMPLE -> 1
        BuildingCategory.ARENA_DOJO -> 2
        BuildingCategory.GUILD -> 2
        BuildingCategory.PLAZA_RESIDENTIAL -> 3
        BuildingCategory.SHOP -> 3
        BuildingCategory.FORGE -> 3
        BuildingCategory.INN -> 4
        BuildingCategory.BACK_ALLEY_WATCH -> 4
        BuildingCategory.TRANSIT_PORT -> 5
    }

    private fun categoryWestEastBias(cat: BuildingCategory, idx: Int): Float = when (cat) {
        BuildingCategory.ACADEMY_LAB, BuildingCategory.INN -> 0.22f
        BuildingCategory.PALACE_HALL, BuildingCategory.GUILD, BuildingCategory.PLAZA_RESIDENTIAL, BuildingCategory.TRANSIT_PORT -> 0.50f
        BuildingCategory.TEMPLE, BuildingCategory.FORGE, BuildingCategory.BACK_ALLEY_WATCH, BuildingCategory.ARENA_DOJO -> 0.78f
        BuildingCategory.SHOP -> if (idx % 2 == 0) 0.25f else 0.75f
    }

    /**
     * スマホ縦画面で絶対にピンや建物ラベルが重ならない「地理順3列×N行スロット配置」
     * - 北（王城・学府・聖堂）→ 中央（ギルド・闘技場・広場）→ 市街（商店・鍛冶・宿・裏通り）→ 南（港・駅・城門）の順に整列
     * - 各行の3スロット内で西→中央→東の希望位置（preferredX）順に割り当てるため、街ごとの地理関係と100%非重複タップ性を両立
     */
    private fun assignMapCoordinates(
        region: WorldRegion,
        theme: UrbanMapTheme,
        buildings: MutableList<MutableBuildingDraft>
    ) {
        if (buildings.isEmpty()) return
        val seed = abs(region.id.hashCode())

        // 地理的な南北順でソートし、各行（最大3棟）の中で東西順に並べる
        val northSorted = buildings.withIndex().sortedWith(
            compareBy<IndexedValue<MutableBuildingDraft>> { (_, b) ->
                b.preferredY ?: (0.14f + categoryNorthSouthBand(b.category) * 0.14f)
            }.thenBy { (idx, b) ->
                b.preferredX ?: categoryWestEastBias(b.category, idx)
            }
        ).map { it.value }

        val cols = 3
        val rows = ((northSorted.size + cols - 1) / cols).coerceAtLeast(1)
        val colCenters = floatArrayOf(0.185f, 0.500f, 0.815f)
        val topMargin = 0.13f
        val bottomMargin = 0.84f
        val rowStep = if (rows <= 1) 0f else (bottomMargin - topMargin) / (rows - 1).toFloat()

        val reordered = mutableListOf<MutableBuildingDraft>()
        for (r in 0 until rows) {
            val slice = northSorted.drop(r * cols).take(cols)
                .sortedBy { b -> b.preferredX ?: categoryWestEastBias(b.category, r) }
            val slotCols = when (slice.size) {
                1 -> intArrayOf(1) // 中央列
                2 -> intArrayOf(0, 2) // 西列・東列で広々配置
                else -> intArrayOf(0, 1, 2)
            }
            slice.forEachIndexed { cIdx, b ->
                val colSlot = slotCols[cIdx]
                // スロット安全境界内のごく微小な有機オフセットのみ付与（隣セルとの間隔を常に確保）
                val jx = (((seed + r * 13 + cIdx * 7) % 7) - 3) * 0.006f
                val jy = (((seed / 5 + r * 11 + cIdx * 17) % 5) - 2) * 0.005f
                val baseY = if (rows == 1) 0.48f else (topMargin + r * rowStep)
                b.x = (colCenters[colSlot] + jx).coerceIn(0.16f, 0.84f)
                b.y = (baseY + jy).coerceIn(0.11f, 0.86f)
                reordered.add(b)
            }
        }
        buildings.clear()
        buildings.addAll(reordered)
    }

    private fun buildRoadNetworkEdges(buildings: List<TownBuilding>, theme: UrbanMapTheme): List<Pair<Int, Int>> {
        if (buildings.size <= 1) return emptyList()
        val edges = mutableSetOf<Pair<Int, Int>>()
        // 最小全域木ベース＋近傍リンクで自然な街路・空路ネットワークを生成
        val connected = mutableSetOf(0)
        while (connected.size < buildings.size) {
            var bestPair: Pair<Int, Int>? = null
            var bestDist = Float.MAX_VALUE
            for (u in connected) {
                for (v in buildings.indices) {
                    if (v in connected) continue
                    val dx = buildings[u].mapX - buildings[v].mapX
                    val dy = buildings[u].mapY - buildings[v].mapY
                    val d = dx * dx + dy * dy
                    if (d < bestDist) {
                        bestDist = d
                        bestPair = if (u < v) u to v else v to u
                    }
                }
            }
            if (bestPair != null) {
                edges.add(bestPair)
                connected.add(bestPair.first)
                connected.add(bestPair.second)
            } else break
        }
        // 大通りの回遊性を高めるため各建物から2番目に近い建物への横道も1本追加
        for (i in buildings.indices) {
            val secondNearest = buildings.indices
                .filter { it != i }
                .sortedBy { j ->
                    val dx = buildings[i].mapX - buildings[j].mapX
                    val dy = buildings[i].mapY - buildings[j].mapY
                    dx * dx + dy * dy
                }
                .drop(1)
                .firstOrNull()
            if (secondNearest != null) {
                val dx = buildings[i].mapX - buildings[secondNearest].mapX
                val dy = buildings[i].mapY - buildings[secondNearest].mapY
                if (dx * dx + dy * dy < 0.16f) {
                    edges.add(if (i < secondNearest) i to secondNearest else secondNearest to i)
                }
            }
        }
        return edges.toList()
    }

    // =========================================================================
    // 多様な仕事をもつ街の住民（TownResident）生成エンジン
    // =========================================================================
    private data class JobTemplate(
        val jobTitle: String,
        val demeanor: String,
        val greetingFmt: String,
        val workFmt: String
    )

    private fun jobPoolForBuilding(
        region: WorldRegion,
        theme: UrbanMapTheme,
        cat: BuildingCategory,
        isWilderness: Boolean
    ): List<JobTemplate> {
        if (isWilderness) {
            return listOf(
                JobTemplate("前線斥候員", "周囲の魔物気配に目を光らせる実務的な斥候", "「……声を押さえてくれ。ここは街中とは違う、いつ魔物が湧いてもおかしくない前線だ」", "「足跡とマナの歪みを毎日記録してギルドへ送っているんだ。深入りする前に退路だけは確保しておきな」"),
                JobTemplate("遺物調査助手", "記録帳と測量具を抱えた調査隊員", "「ああ、冒険者の方々ですね。護衛の腕が立つ方が近くにいると調査も心強いです」", "「この一帯の魔動機遺構や汚染度を測るのが私の仕事です。珍しい戦利品が出たら街のギルドで高く売れますよ」")
            )
        }
        return when (cat) {
            BuildingCategory.GUILD -> listOf(
                JobTemplate("ギルド受付書記", "依頼票を手際よく仕分ける実務慣れした書記", "「いらっしゃいませ、冒険者の方ですね！ 本日の依頼掲示と〈剣のかけら〉奉納受付はこちらで承っております」", "「討伐証明の照合から報酬精算、新米パーティへの注意喚起まで、ギルドの窓口は朝から晩まで大忙しですよ」"),
                JobTemplate("荷物持ち（ポーター）", "背負子とロープを整える健脚の運び手", "「ちわっす！ 迷宮や魔域へ向かう前の予備食料やロープの点検、抜かりないですか？」", "「先輩冒険者の荷物を運びながら、どの街道でどんな魔物が出たか耳に入れるのが俺たちポーターの商売道具でしてね」"),
                JobTemplate("常連の古参冒険者", "傷だらけの革鎧で掲示板を眺めるベテラン", "「おう、いい目をしたパーティだな。これから一仕事かい？」", "「若い頃は無茶もしたが、今は後進に近隣の魔域の癖や引き際を教えてやるのが日課になってな」")
            )
            BuildingCategory.SHOP -> listOf(
                JobTemplate("商店の目利き番頭", "天秤と帳簿を操る商売上手な番頭", "「いらっしゃい！ 旅の消耗品からこの街ならではの特産品まで、しっかり揃えておりますよ！」", "「街道の治安や季節によって仕入れ値は動くからね、掘り出し物を見つけたら迷わず押さえておくのが旅の知恵さ」"),
                JobTemplate("薬草調合師", "乳鉢で救命草と魔香草を挽く薬師", "「こんにちは。遠出の前なら救命草やポーションの予備は足りていますか？」", "「同じ薬草でも産地の水と乾燥具合で効き目の馴染みが変わるんです。前衛さんも後衛さんも回復手段は切らさないでくださいね」"),
                JobTemplate("魔晶石充填職人", "拡大鏡で魔晶石の純度を検める職人", "「おや、魔法使いの方がいらっしゃるようですね。魔晶石の在庫なら良質なものが入っていますよ」", "「ひび割れた石が混じらないよう一つずつマナの通りを確かめて店頭に並べています。ここぞの詠唱で頼りにしてください」")
            )
            BuildingCategory.FORGE -> listOf(
                JobTemplate("鎚打ち鍛冶職人", "煤けた革エプロン姿で鉄床を打つ職人", "「おう、刃こぼれか新調か？ 鍛冶場の熱気に当てられねえよう足元に気をつけな」", "「鋼を赤めて槌を入れる瞬間の音で、その武器が戦場で折れねえかどうかが決まる。手抜きは一切しねえよ」"),
                JobTemplate("ふいご番の見習い工", "汗を拭いながら炉の火力を保つ若手見習い", "「こ、こんにちは！ 親方の手が空くまで、武具の手入れ用の油なら僕がお出しできます！」", "「まだ一人前の剣は打てませんけど、毎日炉の温度とアビスシャードの扱いを目に焼き付けて修行してるんです！」"),
                JobTemplate("防具革なめし職人", "厚手の獣革と留め具を縫い合わせる防具職人", "「旅の冒険者さんかい。鎧は硬けりゃいいってもんじゃない、動きやすさと留め具の馴染みが命さ」", "「被弾で歪んだバックルや革帯をそのままにしてると咄嗟の回避に響くからね、定期的な整備が一番だよ」")
            )
            BuildingCategory.INN -> listOf(
                JobTemplate("宿屋の料理番", "大鍋から湯気を立ち上らせる威勢の良い料理人", "「いらっしゃい！ 冷えた身体にうちの熱々の煮込みと焼きたてパンはどうだい？」", "「長旅から戻った冒険者が一口食べて肩の力を抜く顔を見るのが、料理番として一番の冥利に尽きるね」"),
                JobTemplate("酒場の給仕係", "ジョッキを両手に軽やかに卓を回る給仕", "「お疲れさまです！ 空いている奥のテーブルへどうぞ、今夜のおすすめ料理をお持ちしますね！」", "「夜の酒場には隊商の御者から衛兵、旅の魔術師まで集まりますから、自然と街中の噂話が耳に入ってくるんです」"),
                JobTemplate("滞在中の旅商人", "地図と商品見本を広げて一息つく行商人", "「やあ、あんたたちも旅の途中かい？ 護衛の腕が立ちそうな顔ぶれで羨ましいねえ」", "「隣の街との交易ルートで何を運べば喜ばれるか、宿で街道の安全情報を確かめながら旅程を組んでいるところさ」")
            )
            BuildingCategory.TEMPLE -> listOf(
                JobTemplate("神殿の侍祭（アコライト）", "聖印を胸に穏やかに礼拝堂を整える侍祭", "「神々の祝福があらんことを。参拝や旅の安全祈願でしたらどうぞ奥へお進みください」", "「日々の祈祷と礼拝堂の清め、そして心に不安を抱えて訪れる市民や冒険者の方々のお話を聴くのが私たちの務めです」"),
                JobTemplate("施療院の救護薬師", "清潔な包帯と薬湯を用意する施療師", "「怪我や呪いの障りはありませんか？ 神殿の施療院はどんな種族の方にも開かれていますよ」", "「魔域帰りの冒険者さんの手当てをすることも多くてね、毒や病気の処置だけは早め早めにお願いしますよ」")
            )
            BuildingCategory.ARENA_DOJO -> listOf(
                JobTemplate("道場の高弟・稽古番", "木刀を構えて門下生の型を指導する熟練門人", "「押忍！ 稽古の見学か、それとも流派の技に興味がおありかな？」", "「秘伝というのは頭で覚えるものじゃなく、何千回と足を運んで身体に染み込ませるものだ。いつでも胸を貸すぞ」"),
                JobTemplate("武具手入れ・救護係", "練習用の木剣と冷やし水を管理する裏方スタッフ", "「お疲れさまです！ 激しい手合わせの後は防具の締め直しと水分補給を忘れないでくださいね」", "「道場や闘技場で皆さんが全力で技を競えるよう、床の整備と練習具の補修を毎日欠かさず行っています」")
            )
            BuildingCategory.PALACE_HALL -> listOf(
                JobTemplate("公邸の行政文官", "羊皮紙の束と羽ペンを抱えた礼儀正しい書記官", "「ご来庁ご苦労さまです。公的な通達や地域の法令・統治記録についてのご照会でしょうか」", "「税や交易の許認可から冒険者ギルドへの公的依頼の発行まで、都市を滞りなく動かすための文書実務を担っております」"),
                JobTemplate("近衛・警備衛士", "磨き上げられた槍を携え姿勢を正す衛士", "「異常なし！ 旅の冒険者殿、公邸内では礼節を守って通行されたし」", "「要人の警護と中枢区画の治安維持が我らの任務だ。名声ある冒険者の来訪であれば心強い限りである」")
            )
            BuildingCategory.ACADEMY_LAB -> listOf(
                JobTemplate("研究室の文献司書", "古今東西の目録を管理する物静かな司書", "「お静かにどうぞ……ああ、調査依頼の冒険者さんですね。閲覧可能な資料なら案内いたします」", "「湿気や魔力の暴走から貴重な古文書や研究記録を守り、必要な知識を後世へ繋ぐのが司書の誇りです」"),
                JobTemplate("魔導工学の研究助手", "白衣の袖をまくって計測器を調整する若手研究者", "「わっ、ちょうどいいところに！ 現場を歩く冒険者さんから実際の魔域の話を聞けると論文が捗るんです！」", "「机上の魔術理論と実戦の環境にはどうしても差が出ますからね、皆さんの実地報告は何より貴重なデータなんですよ」")
            )
            BuildingCategory.TRANSIT_PORT -> when (theme) {
                UrbanMapTheme.RING_RAIL_METROPOLIS -> listOf(
                    JobTemplate("魔動列車機関整備士", "スパナと油差しを手にした鉄道整備士", "「よう！ 魔動列車のボイラー圧力もマナタイト炉もバッチリ整備済みだぜ！」", "「数分の遅れも出さずに何百人もの乗客と貨物を運ぶのが鉄道屋の意地さ。線路沿いの魔物退治は頼りにしてるぜ！」"),
                    JobTemplate("駅務・切符案内係", "制帽を端正に被った駅の案内係", "「ご乗車ありがとうございます！ 環城線および各都市への長距離列車のご案内はこちらです」", "「一等個室の手配から冒険者パーティの団体運賃精算まで、安全で快適な鉄道の旅をお手伝いしております」")
                )
                UrbanMapTheme.HARBOR_CANAL_CITY -> listOf(
                    JobTemplate("港の船大工", "竜骨の木材と防水樹脂を扱う熟練船大工", "「おう、潮風が気持ちいいだろう！ 魔船艇の船底修理なら俺たちの造船所に任せな」", "「荒れる外洋や大河を渡り切るには船体の頑丈さが命だ。港に出入りする船の安全を陰から支えてるのさ」"),
                    JobTemplate("魚河岸・荷揚げ人足", "威勢よく木箱を運び上げる港湾労働者", "「へい通った通った！ 今朝水揚げされたばかりの威勢のいい魚と交易荷が山積みだぜ！」", "「どこの国からどんな船が着いたか、港で荷を下ろしていりゃ街の景気も海の異変も一番最初に分かるってもんよ」")
                )
                UrbanMapTheme.FLOATING_CONSTELLATION -> listOf(
                    JobTemplate("飛行騎獣の厩務員", "ドラゴネットやラッフラッテの鞍を整える飼育員", "「やあ、高空の風は冷たいから防寒と鞍の固定だけはしっかり確かめていきなよ！」", "「星と星を渡る飛行騎獣たちの羽並みと体調を毎日診ているんだ。空の上じゃ相棒との信頼が全てだからね」"),
                    JobTemplate("昇降リフト誘導員", "浮遊星と地上を結ぶ索道を監視する技師", "「足元ご注意くださーい！ 本日の気流は安定、各浮遊星への渡航も順調です！」", "「風向きと浮遊岩の揺れを観測しながら、旅人や荷物を安全に送り出すのが私たちの仕事です」")
                )
                else -> listOf(
                    JobTemplate("乗合馬車の御者", "手綱と馬の蹄鉄を点検するベテラン御者", "「おーい、次の宿場へ向かう冒険者さんかい？ 馬の調子は上々だぜ」", "「雨の日も風の日も街道を走ってるからな、どこの峠に盗賊や魔物が出やすいかは頭に入ってるさ」"),
                    JobTemplate("城門の通行検問衛兵", "旅人の通行証と荷馬車を見守る門番衛兵", "「ご苦労さまです！ 街の出入りは順調ですが、街道を外れる際は魔域の兆候に気をつけてください」", "「不審な密輸品や蛮族の斥候が街に紛れ込まないよう、夜通し交代で門を守っています」")
                )
            }
            BuildingCategory.PLAZA_RESIDENTIAL -> listOf(
                JobTemplate("石窯パン職人", "焼きたての麦パンを並べる街角の職人", "「いらっしゃい！ 今ちょうど石窯から出したばかりの香ばしいパンが焼き上がったところだよ！」", "「夜明け前から生地を仕込んで、衛兵さんや職人、これから旅立つ冒険者のお腹を満たすのが毎日の楽しみさ」"),
                JobTemplate("仕立て・修繕職人", "針と色とりどりの布地を扱う裁縫職人", "「あら冒険者さん、外套の裾が少し擦り切れていません？ 旅立つ前に綺麗にお直ししますよ」", "「この街の気候に合った普段着から旅人向けの丈夫な外套まで、一針ずつ丁寧に仕立てています」"),
                JobTemplate("広場の青果・雑貨露天商", "季節の果物と日用品を並べる快活な露天商", "「見てってよ旅のお方！ 地元採れの瑞々しい果物と保存の利く干し肉、旅のお供にぴったりだよ！」", "「広場に店を出していると、お城のお触れから酒場の噂話まで街中の出来事が風みたいに集まってくるんだよね」")
            )
            BuildingCategory.BACK_ALLEY_WATCH -> listOf(
                JobTemplate("夜回り巡回衛士", "ランタンと警棒を携えて路地を見回る衛士", "「おや、冒険者の方々ですね。この先の裏通りは入り組んでいますからスリや揉め事にはご注意を」", "「表通りの賑わいの裏で違法な取引や危険人物が蠢かないよう、目を光らせて巡回しています」"),
                JobTemplate("路地裏の古物・事情通", "軒先で雑多な古道具を磨く耳の早い住人", "「……へえ、あんたたちなかなか場数を踏んでる目をしてるね。裏通りの噂でも探しに来たかい？」", "「表の商店じゃ扱わない古い掘り出し物や、誰がどこに出入りしてるかって噂が自然と集まる場所なのさ」")
            )
        }
    }

    private val GIVEN_NAMES_M = listOf(
        "マルコ", "トビアス", "ギュンター", "ラルフ", "ベルント", "カシム", "エミール", "ダリオ",
        "ロルフ", "ニクラス", "ハルヴァル", "セリム", "コルネリ", "オットー", "フィンレイ", "ガストン"
    )
    private val GIVEN_NAMES_F = listOf(
        "クララ", "ミリア", "ハンネ", "ロッテ", "シルヴィ", "ナディア", "エステル", "リーゼ",
        "ファナ", "ベアト", "コレット", "タニア", "メルナ", "イリス", "ソフィア", "ノラ"
    )

    private fun regionalRacesFor(region: WorldRegion): List<String> = when (region.macroRegionId) {
        "aurelm" -> listOf("人間", "ティエンス", "リカント", "ドワーフ", "タビット", "エルフ", "リルドラケン")
        "ursila" -> when (region.id) {
            "ursila_avalf" -> listOf("エルフ", "メリア", "タビット", "グラスランナー")
            "ursila_cyrekode" -> listOf("人間", "ドワーフ", "ティエンス", "ルーンフォーク", "タビット", "リカント", "レプラカーン")
            else -> listOf("人間", "エルフ", "タビット", "ルーンフォーク", "ナイトメア", "リルドラケン")
        }
        "dorden" -> when (region.id) {
            "dorden_fresia" -> listOf("メリア", "エルフ", "人間")
            "dorden_kingsfall" -> listOf("人間", "ドワーフ", "ルーンフォーク", "レプラカーン", "タビット", "リカント", "エルフ")
            else -> listOf("人間", "ドワーフ", "リカント", "リルドラケン", "エルフ")
        }
        else -> listOf("人間", "ドワーフ", "エルフ", "タビット", "リカント", "ルーンフォーク", "ナイトメア", "グラスランナー")
    }

    private fun generateResidentsForBuilding(
        region: WorldRegion,
        draft: MutableBuildingDraft,
        bldIdx: Int,
        isWilderness: Boolean
    ): List<TownResident> {
        val pool = jobPoolForBuilding(region, resolveUrbanTheme(region), draft.category, isWilderness)
        val races = regionalRacesFor(region)
        val hBase = abs((region.id + "_" + draft.id).hashCode())
        val count = if (isWilderness) 2 else if (draft.npcs.size >= 3) 2 else 2 + (hBase % 2)
        val regShort = region.name.substringBefore("（")
        val out = mutableListOf<TownResident>()

        for (i in 0 until count.coerceAtMost(pool.size)) {
            val tmpl = pool[(hBase + i) % pool.size]
            val h = abs(hBase + i * 7919 + bldIdx * 313)
            val isFemale = (h % 2 == 1)
            val firstName = if (isFemale) GIVEN_NAMES_F[h % GIVEN_NAMES_F.size] else GIVEN_NAMES_M[h % GIVEN_NAMES_M.size]
            val race = races[(h / 7) % races.size]
            val ageLabel = when (h % 3) {
                0 -> "若年"
                1 -> "壮年"
                else -> "熟練"
            }

            val vipInSame = draft.npcs.firstOrNull { it.alignment != "hostile" }
            val hostileInSame = draft.npcs.firstOrNull { it.alignment == "hostile" }
            val rumorText = when {
                vipInSame != null ->
                    "「ここ（${draft.shortLabel}）には『${vipInSame.fullDisplayName}』（${vipInSame.roleTitle}）様もいらっしゃるんですよ。${vipInSame.specialtyBenefit.takeIf { it.isNotBlank() }?.let { "『$it』の件で頼りにする方も多いですね。" } ?: "機会があれば礼儀を持って声をかけてみるといいかもしれません。"}」"
                hostileInSame != null ->
                    "「声を潜めて言いますがね……この界隈では『${hostileInSame.fullDisplayName}』（${hostileInSame.roleTitle}）への警戒手配が回っています。不用意に近づける相手じゃありませんよ」"
                else ->
                    "「この『$regShort』では建物ごとに専門の職人や有力者が詰めていますから、街マップを見ながら色々な施設を回ってみると掘り出し話が聞けますよ」"
            }

            val cultureSnippet = region.climateCulture.ifBlank { region.description }.take(64)
            val townTalk = "「ここ『$regShort』での暮らしですか？ ${region.defenseSwordLabel()}ですし、$cultureSnippet……働く私たちにとっても愛着のある場所ですよ」"

            out.add(
                TownResident(
                    id = "res_${region.id}_${bldIdx}_$i",
                    regionId = region.id,
                    regionName = regShort,
                    buildingId = draft.id,
                    buildingName = draft.name,
                    name = "$firstName（${tmpl.jobTitle}）",
                    jobTitle = tmpl.jobTitle,
                    race = race,
                    gender = if (isFemale) "女" else "男",
                    ageLabel = ageLabel,
                    demeanor = tmpl.demeanor,
                    greeting = tmpl.greetingFmt,
                    workTalk = tmpl.workFmt,
                    townTalk = townTalk,
                    rumorOrVipHint = rumorText
                )
            )
        }
        return out
    }
}
