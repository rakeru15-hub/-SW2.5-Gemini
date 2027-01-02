package com.example.sw25floating.data

import org.json.JSONObject
import java.text.Collator
import java.util.Locale

data class StatModifier(
    val name: String,
    val target: String, // "k" | "crit" | "db" | "hit" | "eva" | "def" | "vit_res" | "mnd_res"
    val delta: Int,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("target", target)
        put("delta", delta)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): StatModifier = StatModifier(
            name = obj.optString("name", "補正"),
            target = obj.optString("target", "db"),
            delta = obj.optInt("delta", 0),
            enabled = obj.optBoolean("enabled", true)
        )
    }
}

data class DataPackInfo(
    val packId: String,
    val name: String,
    val version: String,
    val sourceBook: String,
    val isMaster: Boolean,
    val priority: Int = 10
)

data class MasterRace(
    val id: String,
    val name: String,
    val taint: Int,
    val baseTec: Int,
    val basePhy: Int,
    val baseSpi: Int,
    val diceA: String,
    val diceB: String,
    val diceC: String,
    val diceD: String,
    val diceE: String,
    val diceF: String,
    val languagesJson: String,
    val featuresJson: String,
    val unselectableSkillsJson: String = "[]"
) {
    fun diceList(): List<String> = listOf(diceA, diceB, diceC, diceD, diceE, diceF)
    override fun toString(): String = name
}

data class MasterSkill(
    val id: String,
    val name: String,
    val category: String,
    val expTable: String,
    val yutoKey: String
) {
    override fun toString(): String = name
}

data class MasterWeapon(
    val id: String,
    val name: String,
    val categoryEn: String,
    val categoryJa: String,
    val rank: String,
    val usage: String,
    val reqStr: Int,
    val hit: Int,
    val k: Int,
    val c: Int,
    val db: Int,
    val price: Int?,
    val isMagical: Boolean = false,
    val description: String = "",
    val packId: String = "master"
) {
    val displayCategory: String get() = categoryJa.ifBlank { categoryEn }
    val displayRank: String get() = rank.ifBlank { "-" }
    override fun toString(): String = "[$displayRank] $name ($usage) 必筋$reqStr k$k @$c"
}

data class MasterArmor(
    val id: String,
    val name: String,
    val categoryEn: String,
    val categoryJa: String,
    val rank: String,
    val reqStr: Int,
    val eva: Int,
    val def: Int,
    val price: Int?,
    val isMagical: Boolean = false,
    val description: String = "",
    val packId: String = "master"
) {
    val displayCategory: String get() = categoryJa.ifBlank { categoryEn }
    val displayRank: String get() = rank.ifBlank { "-" }
    override fun toString(): String = "[$displayRank] $name (必筋$reqStr 防$def 回$eva)"
}

data class MasterAccessory(
    val id: String,
    val name: String,
    val slotPart: String,
    val price: Int?,
    val isMagical: Boolean,
    val description: String,
    val atModifier: String = "",
    val packId: String = "master"
) {
    override fun toString(): String {
        val partStr = if (slotPart.isBlank()) "任意" else slotPart
        val priceStr = price?.let { "${it}G" } ?: "-"
        return "$name [$partStr / $priceStr]"
    }
}

/**
 * ショップ・インベントリ共通の商品カタログエントリ（マスタDB＋地域特産＋サプリ/MODパック統合）
 */
data class MasterShopItem(
    val id: String,
    val name: String,
    val kind: String,          // "weapon" | "armor" | "shield" | "accessory" | "potion" | "ammo" | "skill_item" | "gear"
    val subCategoryJa: String, // 例: "ソード", "非金属鎧", "盾", "手", "薬草・ポーション", "矢弾", "技能・魔導具", "冒険道具"
    val rank: String,          // "B" | "A" | "S" | "SS" | ""
    val basePrice: Int,
    val reqStr: Int = 0,
    val isMagical: Boolean = false,
    val isForSale: Boolean = true,
    val statsSummary: String = "",
    val description: String = "",
    val packId: String = "master",
    val requiredSchoolId: String = "",
    val requiredHonorCost: Int = 0,
    val requiredSpoilName: String = "",
    val requiredSpoilCount: Int = 0
) {
    val isRegionalSpecialty: Boolean
        get() = packId == "core_world_specialty" ||
            description.startsWith("【地域特産") ||
            description.startsWith("【希少特産")

    val isModItem: Boolean
        get() = packId != "master" && !packId.startsWith("core")
}

/**
 * ラクシア大陸・地方区分データ（アルフレイム大陸6地方 ＋ ケルディオン大陸 ＋ サプリ追加地方）
 */
data class WorldMacroRegion(
    val id: String,
    val packId: String = "core_dx_world",
    val priority: Int = 10,
    val continent: String = "アルフレイム大陸",
    val name: String,
    val subtitle: String = "",
    val climateOverview: String = "",
    val localGods: List<String> = emptyList(),
    val boundsX1: Int = 0,
    val boundsY1: Int = 0,
    val boundsX2: Int = 1000,
    val boundsY2: Int = 1000,
    val sortOrder: Int = 0,
    val extJson: String = "{}"
)

/**
 * ワールドマップ上の地域・国家・街・拠点データ（今後の地域サプリメント拡張に priority で準拠対応）
 */
data class WorldRegion(
    val id: String,
    val packId: String,
    val name: String,
    val regionType: String = "town", // "capital" | "city" | "town" | "village" | "fort" | "floating" | "ruin" | "wilderness" | "abyss" | "labyrinth" | "arena"
    val recommendedLv: String = "1〜5",
    val mapX: Int = 500,             // 0..1000 正規化マップ座標
    val mapY: Int = 500,             // 0..1000 正規化マップ座標
    val unlocked: Boolean = true,
    val description: String = "",
    val priority: Int = 10,
    val macroRegionId: String = "bullight",
    val epithet: String = "",
    val population: String = "",
    val ruler: String = "",
    val government: String = "",
    val hasDefenseSword: Int = 1,    // 1:〈守りの剣〉あり, 0:なし(魔域/無法域), 2:一部未設置の噂
    val dangerLevel: Int = 1,        // 0..5
    val climateCulture: String = "",
    val tags: List<String> = emptyList(),
    val abyssThreatMin: Int = 3,
    val abyssThreatMax: Int = 8,
    val extJson: String = "{}"
) {
    val fullTitle: String
        get() = if (epithet.isNotBlank() && !name.startsWith(epithet)) "$epithet$name" else name

    fun defenseSwordLabel(): String = when (hasDefenseSword) {
        1 -> "🛡 〈守りの剣〉守護圏内"
        2 -> "⚠ 〈守りの剣〉あり（一部未設置区画の噂）"
        else -> "☠ 〈守りの剣〉圏外（魔神・魔域警戒域）"
    }
}

/**
 * 地域内の施設データ（shop / inn / guild / temple / forge / abyss_forge / arena 対応）
 */
data class WorldFacility(
    val id: String,
    val packId: String,
    val regionId: String,
    val facilityType: String, // "shop" | "inn" | "guild" | "temple" | "forge" | "abyss_forge" | "arena"
    val name: String,
    val priceRate: Double = 1.0,
    val sellRate: Double = 0.5,
    val maxRank: String = "SS",
    val allowedKinds: List<String> = emptyList(), // 空なら全種別取扱
    val specialItemIds: Set<String> = emptySet(),
    val excludeMagical: Boolean = false,
    val description: String = "",
    val configJson: String = "{}",
    val priority: Int = 10
) {
    fun categoryPriceMultiplier(kind: String): Double {
        if (configJson.isBlank() || configJson == "{}") return priceRate
        return try {
            val obj = JSONObject(configJson)
            val catObj = obj.optJSONObject("category_rates")
            if (catObj != null && catObj.has(kind)) {
                catObj.optDouble(kind, priceRate)
            } else {
                priceRate
            }
        } catch (_: Exception) {
            priceRate
        }
    }

    val supportsBargainAbyss: Boolean
        get() = try {
            JSONObject(configJson).optBoolean("bargain_abyss", false)
        } catch (_: Exception) {
            false
        }

    val hasSuhbarSpecialAbyssArt: Boolean
        get() = try {
            JSONObject(configJson).optBoolean("suhbar_special_abyss_art", false)
        } catch (_: Exception) {
            false
        }
}

/**
 * 街間の多様な移動ルートデータ（徒歩・乗合馬車・荷馬車チャーター・騎獣・魔動列車・魔船艇・渡し船・砂上船・飛空船・テレポーター）
 */
data class WorldRoute(
    val id: String,
    val packId: String = "core_dx_world",
    val priority: Int = 10,
    val fromRegionId: String,
    val toRegionId: String,
    val bidirectional: Boolean = true,
    val transportMode: String,
    val routeName: String,
    val hours: Int = 6,
    val costPerPerson: Int = 0,
    val charterCostGroup: Int = 0,
    val dangerRate: Int = 15,
    val encounterTags: List<String> = emptyList(),
    val reqNote: String = "",
    val description: String = "",
    val extJson: String = "{}"
) {
    fun transportIcon(): String = Companion.modeIcon(transportMode)
    fun transportLabel(): String = Companion.modeLabel(transportMode)

    fun durationLabel(): String {
        return if (hours < 24) {
            "約${hours}時間"
        } else {
            val d = hours / 24
            val rem = hours % 24
            if (rem == 0) "約${d}日（${hours}時間）" else "約${d}日${rem}時間"
        }
    }

    companion object {
        fun modeIcon(mode: String): String = when (mode) {
            "train", "train_first" -> "🚂"
            "stagecoach" -> "🐴"
            "wagon_charter" -> "🛞"
            "mount" -> "🐎"
            "ship" -> "⛵"
            "ferry" -> "🛶"
            "sand_ship" -> "🏜"
            "airship", "airship_charter" -> "🛩"
            "teleporter" -> "✨"
            else -> "🥾"
        }

        fun modeLabel(mode: String): String = when (mode) {
            "walk" -> "徒歩・野営"
            "stagecoach" -> "乗合馬車"
            "wagon_charter" -> "荷馬車チャーター"
            "mount" -> "契約騎獣・魔動バイク"
            "train" -> "魔動列車（二等）"
            "train_first" -> "魔動列車（一等個室）"
            "ship" -> "外洋・沿岸魔船艇"
            "ferry" -> "渡し舟・昇降機"
            "sand_ship" -> "砂上船・ラクダ隊商"
            "airship" -> "飛空船（定期便）"
            "airship_charter" -> "小型飛空船チャーター"
            "teleporter" -> "古代テレポーター"
            else -> mode
        }
    }
}

/**
 * 各地域の有名人・NPC・コネクションデータ
 */
data class WorldNpc(
    val id: String,
    val packId: String = "core_dx_world",
    val priority: Int = 10,
    val regionId: String,
    val macroRegionId: String,
    val name: String,
    val epithet: String = "",
    val race: String = "",
    val gender: String = "",
    val age: String = "",
    val roleTitle: String = "",
    val alignment: String = "friendly", // "friendly" | "neutral" | "hostile"
    val honorAcquaintance: Int? = null,
    val honorFriend: Int? = null,
    val honorCloseFriend: Int? = null,
    val description: String = "",
    val specialtyBenefit: String = "",
    val extJson: String = "{}"
) {
    val isConnectable: Boolean
        get() = alignment != "hostile" && honorAcquaintance != null

    val fullDisplayName: String
        get() = if (epithet.isNotBlank()) "$epithet $name" else name
}

/**
 * SW2.5 装備品ソート規則（ランク B -> A -> S -> SS -> その他 の順、同一ランク内は日本語五十音・名前順）
 */
object Sw25EquipSort {
    private val jpCollator: Collator = Collator.getInstance(Locale.JAPAN)

    val WEAPON_CATEGORIES = listOf(
        "ソード", "アックス", "スピア", "メイス", "スタッフ", "フレイル",
        "ウォーハンマー", "格闘", "投擲", "ボウ", "クロスボウ", "ガン"
    )

    val BODY_ARMOR_CATEGORIES = listOf("非金属鎧", "金属鎧")

    val ACCESSORY_SUB_CATEGORIES = listOf("頭", "顔", "耳", "首", "背中", "手", "腰", "足", "他", "任意")
    val POTION_SUB_CATEGORIES = listOf("薬草・薬品", "ポーション類", "修理具")
    val AMMO_SUB_CATEGORIES = listOf("ボウ用矢", "クロスボウ太矢", "矢／太矢共通", "ガン用弾丸")
    val SKILL_ITEM_SUB_CATEGORIES = listOf("技能用アイテム", "魔動機術具", "魔晶石・強化品", "賦術カード・素材", "ゴーレム素材・強化品")
    val GEAR_SUB_CATEGORIES = listOf(
        "冒険者セット", "冒険道具", "照明・火起こし", "野営・生活道具",
        "袋・収納具", "衣服・日用品", "騎獣・動物関連", "食料・一般雑貨"
    )

    val SHOP_KIND_ORDER = listOf(
        "weapon", "armor", "shield", "accessory", "potion", "ammo", "skill_item", "gear"
    )

    val SHOP_KIND_LABELS = mapOf(
        "weapon" to "武器",
        "armor" to "鎧",
        "shield" to "盾",
        "accessory" to "装飾品",
        "potion" to "薬草・ポーション",
        "ammo" to "矢弾",
        "skill_item" to "技能・魔晶石",
        "gear" to "冒険道具・一般"
    )

    val INNATE_FREE_WEAPON_NAMES = setOf("パンチ", "キック", "投げ", "尻尾", "牙", "ストーン", "甲殻爪", "甲殻鋭爪", "甲殻烈爪", "甲殻剛爪", "甲殻烈爪（甲殻剛爪）")

    fun shopKindOrder(kind: String): Int {
        val idx = SHOP_KIND_ORDER.indexOf(kind)
        return if (idx >= 0) idx else 99
    }

    fun shopKindLabel(kind: String): String = SHOP_KIND_LABELS[kind] ?: kind

    fun shopSubCategoriesForKind(kind: String): List<String> = when (kind) {
        "weapon" -> WEAPON_CATEGORIES
        "armor" -> BODY_ARMOR_CATEGORIES
        "shield" -> listOf("盾")
        "accessory" -> ACCESSORY_SUB_CATEGORIES
        "potion" -> POTION_SUB_CATEGORIES
        "ammo" -> AMMO_SUB_CATEGORIES
        "skill_item" -> SKILL_ITEM_SUB_CATEGORIES
        "gear" -> GEAR_SUB_CATEGORIES
        else -> emptyList()
    }

    fun shopSubCategoryOrder(kind: String, subCategoryJa: String): Int {
        val list = shopSubCategoriesForKind(kind)
        val idx = list.indexOf(subCategoryJa)
        if (idx >= 0) return idx
        // マルチ部位装飾品（例: 右手/左手）は「手」の位置へ整列
        if (kind == "accessory") {
            if (subCategoryJa.contains("手")) return ACCESSORY_SUB_CATEGORIES.indexOf("手")
            for ((i, part) in ACCESSORY_SUB_CATEGORIES.withIndex()) {
                if (subCategoryJa.startsWith(part)) return i
            }
        }
        return 999
    }

    /**
     * ショップ標準ソート比較器:
     * - groupByCategoryAndSub == true のとき: 大分類（カテゴリ）順 -> 小分類順 -> 実売価格順 -> 五十音名前順
     * - groupByCategoryAndSub == false のとき: 実売価格順（全カテゴリ横断） -> 五十音名前順
     */
    fun buildShopPriceComparator(
        priceSelector: (MasterShopItem) -> Int,
        groupByCategoryAndSub: Boolean = true,
        priceDescending: Boolean = false
    ): Comparator<MasterShopItem> = Comparator { a, b ->
        if (groupByCategoryAndSub) {
            val kc = shopKindOrder(a.kind).compareTo(shopKindOrder(b.kind))
            if (kc != 0) return@Comparator kc

            val sa = shopSubCategoryOrder(a.kind, a.subCategoryJa)
            val sb = shopSubCategoryOrder(b.kind, b.subCategoryJa)
            val sc = sa.compareTo(sb)
            if (sc != 0) return@Comparator sc
            if (sa == 999 && a.subCategoryJa != b.subCategoryJa) {
                val subNameCmp = jpCollator.compare(a.subCategoryJa, b.subCategoryJa)
                if (subNameCmp != 0) return@Comparator subNameCmp
            }
        }

        val pa = priceSelector(a)
        val pb = priceSelector(b)
        val pc = if (priceDescending) pb.compareTo(pa) else pa.compareTo(pb)
        if (pc != 0) return@Comparator pc

        jpCollator.compare(a.name, b.name)
    }

    fun buildShopCategoryRankComparator(): Comparator<MasterShopItem> = Comparator { a, b ->
        val kc = shopKindOrder(a.kind).compareTo(shopKindOrder(b.kind))
        if (kc != 0) return@Comparator kc
        val sc = shopSubCategoryOrder(a.kind, a.subCategoryJa).compareTo(shopSubCategoryOrder(b.kind, b.subCategoryJa))
        if (sc != 0) return@Comparator sc
        val rc = rankOrder(a.rank).compareTo(rankOrder(b.rank))
        if (rc != 0) return@Comparator rc
        val nc = jpCollator.compare(a.name, b.name)
        if (nc != 0) return@Comparator nc
        a.basePrice.compareTo(b.basePrice)
    }

    fun rankOrder(rank: String): Int = when (rank.trim().uppercase()) {
        "B" -> 1
        "A" -> 2
        "S" -> 3
        "SS" -> 4
        else -> 5
    }

    fun compareNames(a: String, b: String): Int = jpCollator.compare(a, b)

    val weaponComparator: Comparator<MasterWeapon> = Comparator { a, b ->
        val r = rankOrder(a.rank).compareTo(rankOrder(b.rank))
        if (r != 0) return@Comparator r
        val n = jpCollator.compare(a.name, b.name)
        if (n != 0) return@Comparator n
        a.usage.compareTo(b.usage)
    }

    val armorComparator: Comparator<MasterArmor> = Comparator { a, b ->
        val r = rankOrder(a.rank).compareTo(rankOrder(b.rank))
        if (r != 0) return@Comparator r
        jpCollator.compare(a.name, b.name)
    }

    val accessoryComparator: Comparator<MasterAccessory> = Comparator { a, b ->
        jpCollator.compare(a.name, b.name)
    }

    val shopItemRankNameComparator: Comparator<MasterShopItem> = Comparator { a, b ->
        val r = rankOrder(a.rank).compareTo(rankOrder(b.rank))
        if (r != 0) return@Comparator r
        val n = jpCollator.compare(a.name, b.name)
        if (n != 0) return@Comparator n
        a.basePrice.compareTo(b.basePrice)
    }

    val shopItemPriceComparator: Comparator<MasterShopItem> = Comparator { a, b ->
        val p = a.basePrice.compareTo(b.basePrice)
        if (p != 0) return@Comparator p
        jpCollator.compare(a.name, b.name)
    }
}

data class MasterMagic(
    val id: String,
    val name: String,
    val skillCategory: String,
    val level: Int,
    val mpCost: Int?,
    val k: Int?,
    val c: Int?,
    val rangeShape: String,
    val target: String,
    val resistance: String,
    val summary: String,
    val faith: String = "",
    val magicGroup: String = "",
    val duration: String = "",
    val attributesJson: String = "[]",
    val description: String = ""
) {
    val isAuxiliaryMagic: Boolean
        get() = target.contains("弾丸") ||
            name in AUXILIARY_MAGIC_NAMES ||
            description.contains("補助動作で行使") ||
            description.contains("補助動作で使用")

    val isPrepMagic: Boolean
        get() = name.contains("△") ||
            name in PREP_MAGIC_NAMES ||
            description.contains("「戦闘準備」で行使") ||
            description.contains("「戦闘準備」で使用")

    override fun toString(): String = "$name ($skillCategory Lv.$level)"

    companion object {
        val AUXILIARY_MAGIC_NAMES = setOf(
            "ブリンク", "ダブル・インディケイト", "チェンジ・ポジション",
            "ロックオン", "リプレイス・サウンド", "マナ・コンバージェンス", "マルチターゲット",
            "ヒート・ウェポン", "ペネトレイト", "プレコグ", "コンプレーション",
            "クイックギビング", "ハイパー・アクセラレーション",
            "セイクリッド・オーラ", "ハーベスト・フィールド",
            "リダイレクト・ウーンズ", "リベンジ・フォース",
            "マキーナー・グリーヴ", "ファー・コマンド", "フレキシブル・コマンド",
            "ロングストライド", "ウォークライ", "フレンジィ", "バーサーク",
            "ウェーブ・ライディング", "アルティメット・ビーイング",
            "ヒット・アドバンテージ", "リベンジ・トリガー", "フォール・ライトニング",
            "シグナル・バレット", "ソリッド・バレット", "ターゲットサイト",
            "クリティカル・バレット", "ヒーリング・バレット",
            "エフェクト・バレット", "ティアガス・バレット", "エフェクトウェポン",
            "アナライズ", "オートガード", "クイックローダー",
            "ショットガン・バレット", "バースト・ショット",
            "スタン・バレット", "タイマー・クロック", "グライダーマント", "パイルシューター",
            "ハイブリッド", "レーザー・バレット", "トリート・バレット", "ホーミングレーザー",
            "スナイパーレンジ", "オートガードⅡ", "キャノン・バレット",
            "ダブルアップ", "ヒーリングシャワー・バレット",
            "ミニマムリープ", "オメガシューター", "フォトニックバリア", "ジェノサイド・バレット",
            "バイタルフォース", "インビジビリティ",
            "ウイングフライヤー", "ウォータードゥエラー", "ネイチャーマスター", "シャープアタッカー",
            "ビッグディフェンダー/ディノス", "マルチプルアクター/ジャイアントクラブ",
            "スタップボーンサバイバー", "ラタイトランナー", "リプロデューサー/ブラッディーベタル",
            "ファイアプロテクター", "フォッシルアブソーバー",
            "コールドプロテクター", "ビッグディフェンダー/シーサーペント",
            "ウイングフライヤーII", "リプロデューサー/リビングツリー",
            "ビッグディフェンダー/ヒドラ", "ポイズナスアタッカー", "マインドプロテクター",
            "ギフテッドプラント", "ビッグディフェンダー/ロック",
            "デモンズドッジ", "リコマンド", "アナザーノレッジ", "イビルコントラクト", "デモンズテイル",
            "デモンズタックス", "アンチマジックバリア", "ディフィシェンシー", "リープトゥゲート",
            "デモンズブレード", "デモンズスプレッド", "ドレスアップデーモン"
        )

        val PREP_MAGIC_NAMES = setOf(
            "ダブル・インディケイト", "ペネトレイト", "プレコグ", "コンプレーション",
            "クイックギビング", "ハイパー・アクセラレーション", "ディスクローズ・デーモン",
            "リダイレクト・ウーンズ", "リベンジ・フォース",
            "ウェーブ・ライディング", "アナライズ", "ダブルアップ", "ミニマムリープ", "フォトニックバリア",
            "ウイングフライヤー", "ウォータードゥエラー", "ネイチャーマスター",
            "ビッグディフェンダー/ディノス", "シャープアイ/タイガー", "スタップボーンサバイバー",
            "ラタイトランナー", "ファイアプロテクター", "シャープアイ/ジャイアントイーグル",
            "フォッシルアブソーバー", "コールドプロテクター", "ビッグディフェンダー/シーサーペント",
            "ウイングフライヤーII", "ビッグディフェンダー/ヒドラ", "マインドプロテクター",
            "ギフテッドプラント", "ビッグディフェンダー/ロック",
            "デモンズドッジ", "アナザーノレッジ", "デモンズタックス", "アンチマジックバリア",
            "アトロフィー", "ディフィシェンシー", "リープトゥゲート", "デモンズスプレッド"
        )
    }
}

data class MasterFeat(
    val id: String,
    val name: String,
    val featType: String,
    val risk: String,
    val description: String,
    val modifiersJson: String,
    val prerequisitesJson: String = "[]",
    val packId: String = "core_v2"
) {
    override fun toString(): String = "$name - $description"
}

data class MasterArt(
    val id: String,
    val name: String,
    val artType: String,
    val level: Int,
    val summary: String,
    val modifiersJson: String,
    val costJson: String = "",
    val duration: String = "",
    val resistance: String = "",
    val extJson: String = "{}",
    val description: String = ""
) {
    override fun toString(): String = "[$artType Lv.$level] $name - $summary"
}

data class MasterMonsterPart(
    val name: String,
    val partCount: Int,
    val attack: String,
    val hitBase: Int?,
    val hitFixed: Int?,
    val dmg: String?,
    val evaBase: Int?,
    val evaFixed: Int?,
    val def: Int,
    val hp: Int?,
    val mp: Int,
    val isCore: Boolean
)

data class MasterMonsterAbility(
    val partScope: String,
    val actionType: String,
    val name: String,
    val description: String
)

data class MasterMonsterSpoil(
    val rollRange: String,
    val itemText: String
)

data class MasterMonster(
    val id: String,
    val category: String,
    val level: Int,
    val name: String,
    val initiative: Int?,
    val notoriety: Int?,
    val weaknessVal: Int?,
    val weakness: String,
    val vitResBase: Int?,
    val mndResBase: Int?,
    val corePart: String,
    val extJson: String,
    val parts: List<MasterMonsterPart>,
    val abilities: List<MasterMonsterAbility> = emptyList(),
    val spoils: List<MasterMonsterSpoil> = emptyList(),
    val intelligence: String = "人間並み",
    val perception: String = "五感",
    val reaction: String = "敵対的",
    val vitResFixed: Int? = null,
    val mndResFixed: Int? = null,
    val moveGround: String = "",
    val moveOther: String = ""
) {
    override fun toString(): String = "Lv.$level $name [$category / 知能:$intelligence]"
}

data class MountAttackSpec(
    val name: String,
    val hitBase: Int,
    val dmgBonus: Int,
    val evaBase: Int,
    val defPoint: Int
)

data class MountAbilitySpec(
    val name: String,
    val description: String
)

data class MountLevelPartRow(
    val partName: String,
    val attack: String,
    val hit: Int,
    val dmgBonus: Int,
    val eva: Int,
    val def: Int,
    val hp: Int,
    val mp: Int
)

data class MountLevelRow(
    val level: Int,
    val vitRes: Int,
    val mndRes: Int,
    val parts: List<MountLevelPartRow>
)

data class MasterMount(
    val id: String,
    val name: String,
    val subCategory: String, // "Animal" | "Magitech" | "Mythical"
    val levelRange: String,
    val minLevel: Int,
    val maxLevel: Int,
    val price: Int,
    val rentalPrice: Int,
    val intelligence: String,
    val perception: String,
    val weakness: String,
    val moveSpeed: String,
    val baseVitRes: Int,
    val baseMndRes: Int,
    val baseHp: Int,
    val baseMp: Int,
    val attacks: List<MountAttackSpec>,
    val abilities: List<MountAbilitySpec>,
    val description: String = "",
    val levelRows: Map<Int, MountLevelRow> = emptyMap()
) {
    val categoryJa: String
        get() = when (subCategory) {
            "Magitech" -> "魔動機"
            "Mythical", "MythicalBeast" -> "幻獣"
            else -> "動物"
        }

    override fun toString(): String = "[$categoryJa Lv.$levelRange] $name (購入:${price}G / 貸出:${rentalPrice}G)"
}

data class MasterCreationRow(
    val id: Int,
    val packId: String,
    val tableGroup: String,
    val tableName: String,
    val rollKey: String,
    val entryJson: String
)
