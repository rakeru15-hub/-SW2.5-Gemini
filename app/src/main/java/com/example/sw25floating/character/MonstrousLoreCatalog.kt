package com.example.sw25floating.character

import org.json.JSONObject
import kotlin.random.Random

/**
 * 『モンストラスロア』（ML）拡張ルール・データ統合カタログ
 * - デーモンルーラー「“扉の小魔”の個性（外見6種・性格6種・出会い6種）」＆〈小魔の封入具〉全6種（ML p.29-30, 47）
 * - 【異界の門】魔神召喚表＆全37種「魔神行動表（1d6）」完全データ・送還判定ルール（ML p.30-31, 41-46）
 * - ドルイド「シンボリックロア」行使制約チェック（ML p.11-13）
 */
object MonstrousLoreCatalog {

    // =========================================================================
    // 1. “扉の小魔” 設定モデル ＆ 封入具カタログ（ML p.29-30, 47）
    // =========================================================================
    data class DoorImpVesselSpec(
        val key: String,
        val name: String,
        val usageSlot: String,
        val price: Int,
        val castMod: Int,
        val returnMod: Int,
        val demonAchieveMod: Int,
        val summary: String
    )

    val DOOR_IMP_VESSELS: List<DoorImpVesselSpec> = listOf(
        DoorImpVesselSpec("emblem", "召異の徽章", "装飾品：任意", 200, 0, 0, 0, "修正なし（標準的な封入具）"),
        DoorImpVesselSpec("tattoo", "召異の刺青（“悪魔の印”）", "装備不要（衣服で隠せる）", 100, -1, 0, 0, "召異魔法の行使判定-1"),
        DoorImpVesselSpec("weapon", "小魔の封入具（武器加工）", "任意の武器に加工", 200, 0, 0, 0, "加工武器装備中に行使可（修正なし）"),
        DoorImpVesselSpec("small_vessel", "魔神の小型容器", "用法：1H", 500, 0, 1, 0, "送還判定+1"),
        DoorImpVesselSpec("large_vessel", "魔神の大型容器", "用法：2H", 2000, 0, 1, 1, "召喚魔神の達成値+1 ／ 送還判定+1"),
        DoorImpVesselSpec("seedbed", "魔神の苗床", "体内（取引不能）", 0, 1, 2, 0, "召異魔法の行使判定+1 ／ 送還判定+2")
    )

    val DOOR_IMP_APPEARANCES: List<Pair<String, String>> = listOf(
        "小魔神（見識12）" to "もっともよく見られる魔神インプに近い外見。小さな角と蝙蝠の翼を持ち、衣服を纏う個体もいる。",
        "小妖精（見識15）" to "愛らしい少女・少年または無性的な幼児の姿で、背中に昆虫の羽を生やしている。",
        "小動物（見識14）" to "猫や犬など愛玩動物に似た姿だが、角や小さな翼など奇妙な特徴を併せ持つ。",
        "小竜（見識13）" to "翼を持つ小さな蛇や蜥蜴の姿。パステル調の鱗や淡く発光する体表など非現実的な色彩を持つ。",
        "異形（見識11）" to "獣の体に人の顔、触手や8本の足など一見して異界の存在とわかる奇抜な姿。",
        "無生物（見識15）" to "人形、手鏡、風船など明らかに生物ではない器物の外見をしている。"
    )

    val DOOR_IMP_PERSONALITIES: List<Pair<String, String>> = listOf(
        "陽気" to "いつも楽天的な見通しをし、失敗してもプラス材料を探す。魔神使いを常に持ち上げ褒めそやすおだて上手。",
        "気取り屋" to "冷笑ぶった言い回しや皮肉を好むが、ちょっとしたはずみで感情を露わにし、いざという時は頼りになる。",
        "強気" to "いけいけどんどんで危ない橋もなんのその、直線的に進む提案を繰り返す強気な相棒。",
        "臆病" to "悲観的な見通しに流れ、わずかなリスクでも声を大に訴えて魔神使いに保護を求める（長続きはしない）。",
        "笑い上戸" to "ちょっとしたはずみで笑い転げ、何でも面白く可笑しいことのように解釈する（主には懐いている）。",
        "泣き虫" to "悲しい・辛い・感激したですぐに泣き出し、いつも魔神使いにまとわりつきたがる。"
    )

    val DOOR_IMP_ENCOUNTERS: List<Pair<String, String>> = listOf(
        "自ら契約した" to "デーモンルーラー技能習得直後に儀式を行い、自ら“扉の小魔”を召喚して契約を結んだ。",
        "師匠からの餞別" to "魔神使いの業を教えてくれた師匠に当たる人物から、一人前の証として譲り受けた。",
        "禁断の秘儀に触れた" to "知らない魔法の儀式や魔法陣、古書物にうっかり触れてしまい契約することになった。",
        "声を掛けられた（形見・贈り物）" to "伴侶や親族・友人から受け取った美術品や宝飾品が〈小魔の封入具〉であり、誘いに乗って契約した。",
        "声を掛けられた（拾い物）" to "ガラクタと思って拾った品物が〈小魔の封入具〉であり、主を失っていた小魔と契約した。",
        "気づいたら相棒" to "いつ契約を交わしたか記憶がないまま、気づけばいつの間にか行動を共にしていた。"
    )

    data class CharacterDoorImpConfig(
        val enabled: Boolean = false,
        val customName: String = "",
        val vesselKey: String = "emblem",
        val appearance: String = "小魔神（見識12）",
        val personality: String = "陽気",
        val encounter: String = "自ら契約した"
    ) {
        fun vesselSpec(): DoorImpVesselSpec =
            DOOR_IMP_VESSELS.firstOrNull { it.key == vesselKey } ?: DOOR_IMP_VESSELS.first()

        fun summaryLine(): String {
            if (!enabled) return "未設定"
            val nm = customName.ifBlank { "名無しの小魔" }
            val v = vesselSpec()
            return "😈 ${nm}［${appearance}・${personality} ／ 封入具:${v.name}］"
        }

        fun toJson(): JSONObject = JSONObject().apply {
            put("enabled", enabled)
            put("customName", customName)
            put("vesselKey", vesselKey)
            put("appearance", appearance)
            put("personality", personality)
            put("encounter", encounter)
        }

        companion object {
            fun fromJson(obj: JSONObject?): CharacterDoorImpConfig {
                if (obj == null) return CharacterDoorImpConfig()
                return CharacterDoorImpConfig(
                    enabled = obj.optBoolean("enabled", false),
                    customName = obj.optString("customName", ""),
                    vesselKey = obj.optString("vesselKey", "emblem").ifBlank { "emblem" },
                    appearance = obj.optString("appearance", "小魔神（見識12）").ifBlank { "小魔神（見識12）" },
                    personality = obj.optString("personality", "陽気").ifBlank { "陽気" },
                    encounter = obj.optString("encounter", "自ら契約した").ifBlank { "自ら契約した" }
                )
            }

            fun rollRandom(vesselKey: String = "emblem"): CharacterDoorImpConfig {
                val app = DOOR_IMP_APPEARANCES[Random.nextInt(DOOR_IMP_APPEARANCES.size)].first
                val per = DOOR_IMP_PERSONALITIES[Random.nextInt(DOOR_IMP_PERSONALITIES.size)].first
                val enc = DOOR_IMP_ENCOUNTERS[Random.nextInt(DOOR_IMP_ENCOUNTERS.size)].first
                return CharacterDoorImpConfig(
                    enabled = true,
                    customName = "",
                    vesselKey = vesselKey,
                    appearance = app,
                    personality = per,
                    encounter = enc
                )
            }
        }
    }

    // =========================================================================
    // 2. ドルイド「シンボリックロア」判定ヘルパー（ML p.11-13）
    // =========================================================================
    private val SYMBOLIC_LORE_PREFIXES = listOf("ビッグディフェンダー", "マルチプルアクター", "ギフテッドプラント")
    val SYMBOLIC_LORE_ELIGIBLE_CATEGORIES = setOf("人族", "蛮族", "動物", "植物", "幻獣", "妖精")

    fun symbolicLoreBaseGroup(spellNameRaw: String): String? {
        val clean = spellNameRaw.removePrefix("△").removePrefix("【").removeSuffix("】").trim()
        return SYMBOLIC_LORE_PREFIXES.firstOrNull { clean.startsWith(it) }
    }

    fun isSymbolicLore(spellNameRaw: String): Boolean = symbolicLoreBaseGroup(spellNameRaw) != null

    // =========================================================================
    // 3. 【異界の門】召喚可能魔神 全37種 ＆ 魔神行動表（ML p.41-46 完全準拠）
    // =========================================================================
    data class DemonActionRowSpec(
        val rollRangeLabel: String, // "1" | "2〜3" | "4〜5" | "6"
        val rollMin: Int,
        val rollMax: Int,
        val targetMode: String,
        // "INDISC_1" | "INDISC_2" | "INDISC_3" | "INDISC_ALL" |
        // "ANY_1" | "ANY_2" | "ANY_3" | "ANY_5" | "ANY_ALL_CTRL" | "ALLY_1"
        val actionTitle: String,
        val actionKind: String,
        // "melee" | "ranged" | "magic_rating" | "magic_2d" | "multi_melee_rating" | "debuff" | "guard_buff"
        val achieveVal: Int,
        val secondAchieveVal: Int = 0,
        val flatDmgBonus: Int = 0,      // 2d + flatDmgBonus
        val attackCount: Int = 1,       // 2回攻撃=2, 3回攻撃=3, 6回攻撃=6
        val continuousMax: Int = 0,     // 連続攻撃=1, 連続攻撃Ⅱ=2
        val critThresholdDice: Int = 0, // 急所への一撃=9, 痛恨撃=10
        val critBonusAdd: Int = 0,      // +6 / +5 / +9
        val armorPiercingHalf: Boolean = false, // 防護点半減（端数切上げ）：魔神の飛沫・落雷の刃
        val acidMeltDef: Boolean = false,       // 防護点-1累積：メルビズ酸の唾液
        val magicK: Int = 0,
        val magicCrit: Int = 10,
        val magicFlatBonus: Int = 0,
        val element: String = "",
        val resistKind: String = "eva", // "eva" | "mnd_half" | "vit_half" | "mnd_neg" | "vit_neg" | "none"
        val extraEffectKey: String = "" // "confusion_gaze" | "frenzy_gaze" | "awe_gaze" | "hallucination" | "red_eye" | "translucent" | "rot_venom" | "deadly_venom_8" | "deadly_venom_12" | "black_smoke" | "stench" | "mana_mist" | "stone_guard" | "argagis_cover"
    ) {
        fun matchesRoll(d6: Int): Boolean = d6 in rollMin..rollMax

        fun compactSummary(): String {
            val tgt = when (targetMode) {
                "INDISC_1" -> "無差別1体"
                "INDISC_2" -> "無差別2体"
                "INDISC_3" -> "無差別3体"
                "INDISC_5" -> "無差別5体"
                "INDISC_6" -> "無差別6体"
                "INDISC_ALL" -> "無差別全体"
                "ANY_1" -> "任意1体"
                "ANY_2" -> "任意2体"
                "ANY_3" -> "任意3体"
                "ANY_5" -> "任意1〜5体"
                "ANY_ALL_CTRL" -> "敵全体(制御)"
                "ALLY_1" -> "味方1体"
                else -> "対象1体"
            }
            val dmgInfo = when (actionKind) {
                "melee", "ranged" -> {
                    val mult = if (attackCount > 1) "×${attackCount}" else ""
                    "達成${achieveVal}${mult} / 2d+${flatDmgBonus}${mult}"
                }
                "magic_rating" -> "達成${achieveVal} / k${magicK}@${if (magicCrit >= 13) "Cなし" else magicCrit}+${magicFlatBonus}"
                "magic_2d" -> "達成${achieveVal} / 2d+${flatDmgBonus}(${element})"
                "multi_melee_rating" -> "達成${achieveVal}&${secondAchieveVal} / 2d+${flatDmgBonus}＋k${magicK}+${magicFlatBonus}"
                "debuff" -> "達成${achieveVal} / 弱体付与"
                "guard_buff" -> "防護援護"
                else -> "達成${achieveVal}"
            }
            return "[${rollRangeLabel}] ${tgt}：${actionTitle}（${dmgInfo}）"
        }
    }

    data class SummonableDemonSpec(
        val level: Int,
        val name: String,
        val summonMp: Int,
        val cancelMp: Int,
        val mndResistFixed: Int,
        val summonOffering: String,
        val returnOfferingG: Int,
        val rows: List<DemonActionRowSpec>
    ) {
        fun rowForRoll(d6: Int): DemonActionRowSpec =
            rows.firstOrNull { it.matchesRoll(d6) } ?: rows.last()
    }

    private fun r(
        range: String, min: Int, max: Int, tgt: String, title: String, kind: String,
        ach: Int, ach2: Int = 0, flat: Int = 0, cnt: Int = 1, cont: Int = 0,
        cDice: Int = 0, cAdd: Int = 0, halfDef: Boolean = false, acid: Boolean = false,
        mk: Int = 0, mc: Int = 10, mFlat: Int = 0, elem: String = "", res: String = "eva",
        eff: String = ""
    ) = DemonActionRowSpec(
        rollRangeLabel = range, rollMin = min, rollMax = max, targetMode = tgt,
        actionTitle = title, actionKind = kind, achieveVal = ach, secondAchieveVal = ach2,
        flatDmgBonus = flat, attackCount = cnt, continuousMax = cont,
        critThresholdDice = cDice, critBonusAdd = cAdd, armorPiercingHalf = halfDef,
        acidMeltDef = acid, magicK = mk, magicCrit = mc, magicFlatBonus = mFlat,
        element = elem, resistKind = res, extraEffectKey = eff
    )

    val SUMMONABLE_DEMONS_37: List<SummonableDemonSpec> = listOf(
        // Lv1
        SummonableDemonSpec(1, "メングル", 2, 1, 9, "ゾンビの眼球(60G)", 50, listOf(
            r("1", 1, 1, "INDISC_1", "「混乱の眼差し」(1R行動-1)", "debuff", 11, res = "mnd_neg", eff = "confusion_gaze"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 10, flat = 1),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 11, flat = 1),
            r("6", 6, 6, "ANY_1", "「混乱の眼差し」(1R行動-1)", "debuff", 13, res = "mnd_neg", eff = "confusion_gaze")
        )),
        // Lv2
        SummonableDemonSpec(2, "インプ", 4, 2, 11, "コウモリの羽(60G)", 100, listOf(
            r("1", 1, 1, "INDISC_1", "【マナ・シンク】", "magic_rating", 12, mk = 0, mc = 10, mFlat = 4, res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 11, flat = 3),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 12, flat = 3),
            r("6", 6, 6, "ANY_1", "【マナ・シンク】", "magic_rating", 14, mk = 0, mc = 10, mFlat = 4, res = "mnd_half")
        )),
        // Lv3
        SummonableDemonSpec(3, "エルビレア", 6, 3, 12, "エビ(20G分)", 150, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃", "melee", 12, flat = 6),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 13, flat = 6),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 14, flat = 6),
            r("6", 6, 6, "ANY_1", "近接攻撃", "melee", 15, flat = 6)
        )),
        SummonableDemonSpec(3, "ヌズマル", 6, 3, 12, "生きた蛙(10G)", 150, listOf(
            r("1", 1, 1, "INDISC_1", "「緑血の呪い」", "magic_2d", 12, flat = 4, elem = "呪い", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 12, flat = 2),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 13, flat = 2),
            r("6", 6, 6, "ANY_1", "「緑血の呪い」", "magic_2d", 14, flat = 4, elem = "呪い", res = "mnd_half")
        )),
        SummonableDemonSpec(3, "ジャレーカ", 6, 3, 12, "蛇の皮(20G)", 150, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃＆「蛇髪の麻痺毒」(3R命回-1)", "melee", 12, ach2 = 12, flat = 4, eff = "snake_paralysis"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 12, flat = 4),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 13, flat = 4),
            r("6", 6, 6, "ANY_1", "近接攻撃＆「蛇髪の麻痺毒」(3R命回-1)", "melee", 14, ach2 = 14, flat = 4, eff = "snake_paralysis")
        )),
        // Lv4
        SummonableDemonSpec(4, "アザービースト", 8, 4, 12, "動物の毛皮(40G)", 250, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃", "melee", 14, flat = 5),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 14, flat = 5),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 15, flat = 5),
            r("6", 6, 6, "ANY_1", "近接攻撃", "melee", 16, flat = 5)
        )),
        SummonableDemonSpec(4, "アビスミニオンズ", 8, 4, 13, "コウモリの羽×2(120G)", 250, listOf(
            r("1", 1, 1, "INDISC_1", "「交差攻撃」", "melee", 15, flat = 10),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 15, flat = 5),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 16, flat = 5),
            r("6", 6, 6, "ANY_1", "「交差攻撃」", "melee", 17, flat = 10)
        )),
        SummonableDemonSpec(4, "ケッククパック", 8, 4, 13, "宝石(150G)", 200, listOf(
            r("1", 1, 1, "INDISC_1", "【ファイアボルト】", "magic_rating", 13, mk = 10, mc = 10, mFlat = 5, elem = "炎", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "【ストーンガード】(防護+5)", "guard_buff", 13, res = "none", eff = "stone_guard"),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 14, flat = 5),
            r("6", 6, 6, "ANY_1", "【ファイアボルト】", "magic_rating", 15, mk = 10, mc = 10, mFlat = 5, elem = "炎", res = "mnd_half")
        )),
        // Lv5
        SummonableDemonSpec(5, "アガル", 10, 5, 14, "蜘蛛の脚(50G)", 450, listOf(
            r("1", 1, 1, "INDISC_2", "「2回攻撃＆双撃」", "melee", 15, flat = 7, cnt = 2),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 15, flat = 7),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 16, flat = 7),
            r("6", 6, 6, "ANY_1", "「2回攻撃＆双撃」", "melee", 17, flat = 7, cnt = 2)
        )),
        SummonableDemonSpec(5, "ナズラック", 10, 5, 14, "タコの足(100G分)", 350, listOf(
            r("1", 1, 1, "INDISC_1", "「狂熱の視線」(行動+2/手番終了HP-5)", "debuff", 13, res = "mnd_neg", eff = "frenzy_gaze"),
            r("2〜3", 2, 3, "ANY_3", "「テイルスイープ」", "melee", 15, flat = 6),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 16, flat = 7),
            r("6", 6, 6, "ANY_1", "「威圧の視線」(1R行動-2)", "debuff", 16, res = "mnd_neg", eff = "awe_gaze")
        )),
        SummonableDemonSpec(5, "モヴキラ", 10, 5, 14, "毒蜘蛛(100G)", 450, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃＆「幻覚の毒針」", "melee", 15, ach2 = 13, flat = 7, eff = "hallucination"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 15, flat = 7),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 16, flat = 7),
            r("6", 6, 6, "ANY_1", "「多脚で締める」", "melee", 18, flat = 10)
        )),
        SummonableDemonSpec(5, "ザング", 10, 5, 14, "ラウンドシールド(100G)", 400, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃", "melee", 14, flat = 7),
            r("2〜3", 2, 3, "ALLY_1", "《かばう》(被物魔D-3)", "guard_buff", 14, res = "none", eff = "zang_cover"),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 15, flat = 7),
            r("6", 6, 6, "ANY_1", "盾刃強撃", "melee", 16, flat = 7)
        )),
        // Lv6
        SummonableDemonSpec(6, "ザルバード", 12, 6, 16, "折れた角(60G)", 650, listOf(
            r("1", 1, 1, "INDISC_1", "「炎の息吹」", "magic_2d", 17, flat = 8, elem = "炎", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 17, flat = 12),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 18, flat = 12),
            r("6", 6, 6, "ANY_1", "「炎の息吹」", "magic_2d", 19, flat = 8, elem = "炎", res = "vit_half")
        )),
        SummonableDemonSpec(6, "ゼヌン", 12, 6, 15, "アリクイの舌(100G)", 550, listOf(
            r("1", 1, 1, "INDISC_ALL", "【ファイアボール】", "magic_rating", 16, mk = 20, mc = 10, mFlat = 8, elem = "炎", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 16, flat = 9),
            r("4〜5", 4, 5, "ANY_1", "【リープ・スラッシュ】", "magic_rating", 17, mk = 20, mc = 10, mFlat = 8, elem = "断空", res = "mnd_half"),
            r("6", 6, 6, "ANY_1", "【ブラスト】", "magic_rating", 18, mk = 30, mc = 10, mFlat = 8, elem = "衝撃", res = "mnd_half")
        )),
        SummonableDemonSpec(6, "ダブラブルグ", 12, 6, 15, "仮面(60G)", 550, listOf(
            r("1", 1, 1, "INDISC_1", "「2回攻撃」", "melee", 17, flat = 8, cnt = 2),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 17, flat = 8),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 18, flat = 8),
            r("6", 6, 6, "ANY_1", "「2回攻撃」", "melee", 19, flat = 8, cnt = 2)
        )),
        SummonableDemonSpec(6, "リエラム", 12, 6, 16, "毛髪(50G分)", 600, listOf(
            r("1", 1, 1, "INDISC_1", "「魔髪の呪縛」(3R魔法行使-2)", "debuff", 15, res = "mnd_neg", eff = "hair_curse"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 15, flat = 7),
            r("4〜5", 4, 5, "ANY_1", "【ライトニング】", "magic_rating", 16, mk = 20, mc = 10, mFlat = 8, elem = "雷", res = "mnd_half"),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【エネルギー・ボルト】", "multi_melee_rating", 16, ach2 = 16, flat = 7, mk = 10, mc = 10, mFlat = 8, elem = "純エネルギー", res = "mnd_half")
        )),
        // Lv7
        SummonableDemonSpec(7, "アルガギス", 14, 7, 16, "穿山甲の舌(100G)", 750, listOf(
            r("1", 1, 1, "INDISC_1", "「渾身攻撃」", "melee", 16, flat = 19),
            r("2〜3", 2, 3, "ALLY_1", "《かばう》(被物理-9/魔法-13)", "guard_buff", 16, res = "none", eff = "argagis_cover"),
            r("4〜5", 4, 5, "ANY_1", "「連続攻撃」", "melee", 17, flat = 11, cont = 1),
            r("6", 6, 6, "ANY_1", "「渾身攻撃」", "melee", 18, flat = 19)
        )),
        SummonableDemonSpec(7, "グルネル", 14, 7, 17, "上質なつる(60G)", 800, listOf(
            r("1", 1, 1, "INDISC_1", "「魔力撃」", "melee", 17, flat = 20),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 17, flat = 10),
            r("4〜5", 4, 5, "ANY_1", "【ブラスト】", "magic_rating", 19, mk = 30, mc = 10, mFlat = 10, elem = "衝撃", res = "mnd_half"),
            r("6", 6, 6, "ANY_1", "「魔力撃」", "melee", 19, flat = 20)
        )),
        SummonableDemonSpec(7, "ジヌゥネ", 14, 7, 16, "馬の尻尾(50G)", 750, listOf(
            r("1", 1, 1, "INDISC_1", "「赤い目の威嚇」(1R命中回避-2)", "debuff", 17, res = "mnd_neg", eff = "red_eye"),
            r("2〜3", 2, 3, "ANY_1", "「急所への一撃」(出目9+でD+6)", "melee", 18, flat = 9, cDice = 9, cAdd = 6),
            r("4〜5", 4, 5, "ANY_1", "「急所への一撃」(出目9+でD+6)", "melee", 19, flat = 9, cDice = 9, cAdd = 6),
            r("6", 6, 6, "ANY_1", "「赤い目の威嚇」(1R命中回避-2)", "debuff", 18, res = "mnd_neg", eff = "red_eye")
        )),
        SummonableDemonSpec(7, "シハルス", 14, 7, 16, "透明石(400G)", 450, listOf(
            r("1", 1, 1, "INDISC_3", "「テイルスイープ」", "melee", 17, flat = 9),
            r("2〜3", 2, 3, "INDISC_1", "「半透明化の呪い」", "debuff", 17, res = "mnd_neg", eff = "translucent"),
            r("4〜5", 4, 5, "ANY_1", "「痛恨撃」(出目10+でD+5)", "melee", 18, flat = 8, cDice = 10, cAdd = 5),
            r("6", 6, 6, "ANY_ALL_CTRL", "《魔法制御》【ファイアボール】", "magic_rating", 18, mk = 20, mc = 10, mFlat = 8, elem = "炎", res = "mnd_half")
        )),
        // Lv8
        SummonableDemonSpec(8, "ダルグブーリー", 16, 8, 17, "黒い外套(50G)", 1400, listOf(
            r("1", 1, 1, "INDISC_1", "「連続攻撃Ⅱ」", "melee", 18, flat = 7, cont = 2),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 18, flat = 7),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃", "melee", 19, flat = 7),
            r("6", 6, 6, "ANY_1", "「連続攻撃Ⅱ」", "melee", 20, flat = 7, cont = 2)
        )),
        SummonableDemonSpec(8, "テラービースト", 16, 8, 17, "牙(200G)", 1200, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃＆【フォース】", "multi_melee_rating", 21, ach2 = 16, flat = 8, mk = 10, mc = 10, mFlat = 6, res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃＆「腐毒の注入」", "melee", 19, ach2 = 19, flat = 8, eff = "rot_venom"),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃＆「腐毒の注入」", "melee", 20, ach2 = 20, flat = 8, eff = "rot_venom"),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【フォース】", "multi_melee_rating", 21, ach2 = 16, flat = 8, mk = 10, mc = 10, mFlat = 6, res = "mnd_half")
        )),
        // Lv9
        SummonableDemonSpec(9, "ゴードベル", 18, 9, 19, "(X)首の無い人族の死体", 2100, listOf(
            r("1", 1, 1, "INDISC_2", "「2回攻撃＆双撃」", "melee", 19, flat = 11, cnt = 2),
            r("2〜3", 2, 3, "ANY_1", "「2回攻撃＆双撃」", "melee", 19, flat = 11, cnt = 2),
            r("4〜5", 4, 5, "ANY_1", "「2回攻撃＆双撃」", "melee", 20, flat = 11, cnt = 2),
            r("6", 6, 6, "ANY_1", "「2回攻撃＆双撃」", "melee", 21, flat = 11, cnt = 2)
        )),
        SummonableDemonSpec(9, "シャバライ", 18, 9, 19, "人族の血液(200G)", 1800, listOf(
            r("1", 1, 1, "INDISC_ALL", "「赤い飛沫」", "magic_2d", 19, flat = 8, elem = "毒", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_1", "「魔神の飛沫」(防護半減遠隔)", "ranged", 20, flat = 5, halfDef = true),
            r("4〜5", 4, 5, "ANY_1", "「魔神の飛沫」(防護半減遠隔)", "ranged", 21, flat = 5, halfDef = true),
            r("6", 6, 6, "ANY_1", "「魔神の飛沫」(防護半減遠隔)", "ranged", 22, flat = 5, halfDef = true)
        )),
        SummonableDemonSpec(9, "ラグナカング", 18, 9, 18, "亜竜鱗(700G)", 1500, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃＆「猛毒の注入」(毒2d+8)", "melee", 20, ach2 = 20, flat = 13, eff = "deadly_venom_8"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃＆「黒煙毒」(行動-1累積)", "melee", 20, ach2 = 19, flat = 12, eff = "black_smoke"),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃＆「黒煙毒」(行動-1累積)", "melee", 21, ach2 = 20, flat = 12, eff = "black_smoke"),
            r("6", 6, 6, "ANY_1", "近接攻撃＆「猛毒の注入」(毒2d+8)", "melee", 22, ach2 = 22, flat = 13, eff = "deadly_venom_8")
        )),
        // Lv10
        SummonableDemonSpec(10, "セラッサルーイ", 20, 10, 20, "宝石(500G)", 3500, listOf(
            r("1", 1, 1, "INDISC_2", "遠隔攻撃×2", "ranged", 21, flat = 13, cnt = 2),
            r("2〜3", 2, 3, "ANY_1", "「2回攻撃＆双撃」", "melee", 22, flat = 14, cnt = 2),
            r("4〜5", 4, 5, "ANY_2", "「2回攻撃＆双撃」", "melee", 23, flat = 14, cnt = 2),
            r("6", 6, 6, "ANY_2", "遠隔攻撃×2", "ranged", 23, flat = 13, cnt = 2)
        )),
        SummonableDemonSpec(10, "マハティガ", 20, 10, 20, "象の鼻(500G)", 3000, listOf(
            r("1", 1, 1, "INDISC_ALL", "【フォース・イクスプロージョン】", "magic_rating", 20, mk = 30, mc = 10, mFlat = 12, elem = "純エネルギー", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_2", "「2回攻撃＆双撃」", "melee", 23, flat = 10, cnt = 2),
            r("4〜5", 4, 5, "ANY_1", "「魔力撃」", "melee", 23, flat = 24),
            r("6", 6, 6, "ANY_1", "「切り裂く風刃」", "magic_2d", 22, flat = 12, elem = "断空", res = "vit_half")
        )),
        SummonableDemonSpec(10, "メルビズ", 20, 10, 19, "大型魚(500G分)", 2500, listOf(
            r("1", 1, 1, "INDISC_1", "「酸の唾液」(防護-1累積)", "ranged", 20, flat = 7, acid = true, elem = "毒"),
            r("2〜3", 2, 3, "ANY_1", "「2回攻撃＆双撃」", "melee", 21, flat = 13, cnt = 2),
            r("4〜5", 4, 5, "ANY_2", "「2回攻撃＆双撃」", "melee", 22, flat = 13, cnt = 2),
            r("6", 6, 6, "ANY_1", "「酸の唾液」(防護-1累積)", "ranged", 22, flat = 7, acid = true, elem = "毒")
        )),
        // Lv11
        SummonableDemonSpec(11, "エゼルヴ", 22, 11, 21, "白い外套(200G)", 4500, listOf(
            r("1", 1, 1, "INDISC_ALL", "「魔刃一閃」", "melee", 22, flat = 15),
            r("2〜3", 2, 3, "ANY_1", "「痛恨撃」(出目10+でD+9)", "melee", 23, flat = 15, cDice = 10, cAdd = 9),
            r("4〜5", 4, 5, "ANY_1", "「痛恨撃」(出目10+でD+9)", "melee", 24, flat = 15, cDice = 10, cAdd = 9),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【サンダー・ボルト】", "multi_melee_rating", 24, ach2 = 22, flat = 17, mk = 20, mc = 10, mFlat = 12, elem = "雷", res = "mnd_half")
        )),
        SummonableDemonSpec(11, "ケルベロス", 22, 11, 20, "幻獣の皮(140G)", 4000, listOf(
            r("1", 1, 1, "INDISC_ALL", "「火炎の息」", "magic_2d", 23, flat = 20, elem = "炎", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_3", "「3回攻撃」", "melee", 21, flat = 16, cnt = 3),
            r("4〜5", 4, 5, "ANY_3", "「3回攻撃」", "melee", 22, flat = 16, cnt = 3),
            r("6", 6, 6, "ANY_1", "「3回攻撃」", "melee", 23, flat = 16, cnt = 3)
        )),
        SummonableDemonSpec(11, "サリティガーン", 22, 11, 21, "石灰岩(700G分)", 4500, listOf(
            r("1", 1, 1, "INDISC_ALL", "「異臭を放つ」(3R精神抵抗-2)", "debuff", 21, res = "vit_neg", eff = "stench"),
            r("2〜3", 2, 3, "ANY_1", "「渾身撃」", "melee", 23, flat = 20),
            r("4〜5", 4, 5, "ANY_1", "「渾身撃」", "melee", 24, flat = 20),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【ゴッド・フィスト】", "multi_melee_rating", 25, ach2 = 23, flat = 12, mk = 30, mc = 11, mFlat = 13, res = "mnd_half")
        )),
        // Lv12
        SummonableDemonSpec(12, "ホルグラド", 24, 12, 22, "魔法文明の本(340G)", 6000, listOf(
            r("1", 1, 1, "INDISC_ALL", "【シャイニング・スポット】", "magic_rating", 23, mk = 40, mc = 10, mFlat = 15, elem = "純エネルギー", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "「マナ縛りの霧」(3R魔力-5)", "debuff", 23, res = "mnd_neg", eff = "mana_mist"),
            r("4〜5", 4, 5, "ANY_1", "「魔力撃」", "melee", 24, flat = 26),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【ショック】", "multi_melee_rating", 25, ach2 = 25, flat = 11, mk = 30, mc = 10, mFlat = 15, res = "mnd_half")
        )),
        SummonableDemonSpec(12, "ルンゼマーゼ", 24, 12, 23, "ヒーターシールド(1,000G)", 6000, listOf(
            r("1", 1, 1, "INDISC_2", "「2回攻撃＆双撃」で「落雷の刃」(防護半減)", "melee", 24, flat = 18, cnt = 2, halfDef = true),
            r("2〜3", 2, 3, "ANY_1", "「2回攻撃＆双撃」で「落雷の刃」(防護半減)", "melee", 24, flat = 18, cnt = 2, halfDef = true),
            r("4〜5", 4, 5, "ANY_1", "「2回攻撃＆双撃」で「落雷の刃」(防護半減)", "melee", 25, flat = 18, cnt = 2, halfDef = true),
            r("6", 6, 6, "ANY_2", "「2回攻撃＆双撃」で「落雷の刃」(防護半減)", "melee", 26, flat = 18, cnt = 2, halfDef = true)
        )),
        // Lv13
        SummonableDemonSpec(13, "フォルゴーン", 26, 13, 24, "ヤギの死体(500G)", 9000, listOf(
            r("1", 1, 1, "INDISC_1", "【サモン・インセクト】", "magic_rating", 24, mk = 10, mc = 13, mFlat = 16, res = "vit_half"),
            r("2〜3", 2, 3, "ANY_2", "「2回攻撃＆双撃」", "melee", 25, flat = 14, cnt = 2),
            r("4〜5", 4, 5, "ANY_2", "「2回攻撃＆双撃」", "melee", 26, flat = 14, cnt = 2),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【サモン・インセクト】", "multi_melee_rating", 27, ach2 = 26, flat = 14, mk = 10, mc = 13, mFlat = 16, res = "vit_half")
        )),
        SummonableDemonSpec(13, "リゴーガン", 26, 13, 23, "ファストボウ(1,200G)", 9000, listOf(
            r("1", 1, 1, "INDISC_ALL", "「豪弓」(貫通遠隔)", "ranged", 25, flat = 20),
            r("2〜3", 2, 3, "ANY_1", "遠隔攻撃", "ranged", 26, flat = 16),
            r("4〜5", 4, 5, "ANY_1", "遠隔攻撃", "ranged", 27, flat = 16),
            r("6", 6, 6, "ANY_5", "「連射弓」(1〜5体遠隔)", "ranged", 27, flat = 13)
        )),
        // Lv14
        SummonableDemonSpec(14, "ヴァンギガ", 28, 14, 23, "生きた大猿(2,000G)", 13000, listOf(
            r("1", 1, 1, "INDISC_6", "「6回攻撃」", "melee", 27, flat = 16, cnt = 6),
            r("2〜3", 2, 3, "ANY_ALL_CTRL", "《魔法制御》【アシッド・クラウド】", "magic_rating", 24, mk = 20, mc = 10, mFlat = 16, elem = "毒", res = "vit_half"),
            r("4〜5", 4, 5, "ANY_1", "「3回攻撃」", "melee", 28, flat = 16, cnt = 3),
            r("6", 6, 6, "ANY_3", "「3回攻撃」", "melee", 29, flat = 16, cnt = 3)
        )),
        SummonableDemonSpec(14, "ドレッドバール", 28, 14, 25, "生きたワニ(1,000G)", 13000, listOf(
            r("1", 1, 1, "INDISC_ALL", "「氷雪のブレス」", "magic_2d", 24, flat = 15, elem = "水・氷", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_2", "「2回攻撃＆双撃」", "melee", 24, flat = 20, cnt = 2),
            r("4〜5", 4, 5, "ANY_1", "「魔力撃」", "melee", 25, flat = 37),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【ゴッド・フィスト】", "multi_melee_rating", 28, ach2 = 27, flat = 20, mk = 30, mc = 11, mFlat = 17, res = "mnd_half")
        )),
        // Lv15
        SummonableDemonSpec(15, "ドッペルゲンガー", 30, 15, 28, "(X)人族の脳", 20000, listOf(
            r("1", 1, 1, "INDISC_ALL", "【メテオ・ストライク】", "magic_rating", 29, mk = 100, mc = 10, mFlat = 21, elem = "炎", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "【ライトニング・バインド】", "magic_rating", 29, mk = 20, mc = 13, mFlat = 21, elem = "雷", res = "mnd_half"),
            r("4〜5", 4, 5, "ANY_1", "近接攻撃＆【サンダー・ボルト】", "multi_melee_rating", 29, ach2 = 30, flat = 18, mk = 50, mc = 10, mFlat = 20, elem = "雷", res = "mnd_half"),
            r("6", 6, 6, "ANY_ALL_CTRL", "《魔法制御》【メテオ・ストライク】", "magic_rating", 31, mk = 100, mc = 10, mFlat = 21, elem = "炎", res = "mnd_half")
        )),
        SummonableDemonSpec(15, "バルーサビヨーネ", 30, 15, 27, "スーツアーマー(2,500G)", 20000, listOf(
            r("1", 1, 1, "INDISC_ALL", "「水氷のブレス」", "magic_2d", 25, flat = 20, elem = "水・氷", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_1", "「全力攻撃Ⅱ」", "melee", 27, flat = 28),
            r("4〜5", 4, 5, "ANY_1", "「全力攻撃Ⅱ」", "melee", 28, flat = 28),
            r("6", 6, 6, "ANY_ALL_CTRL", "「水氷のブレス」", "magic_2d", 27, flat = 20, elem = "水・氷", res = "vit_half")
        )),
        // Lv16
        SummonableDemonSpec(16, "ラグアドログ", 32, 16, 28, "(X)人族の背骨", 30000, listOf(
            r("1", 1, 1, "INDISC_5", "「テイルスイープ」", "melee", 28, flat = 17),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃＆「猛毒の注入」(毒2d+12)", "melee", 28, ach2 = 30, flat = 22, eff = "deadly_venom_12"),
            r("4〜5", 4, 5, "ANY_2", "「2回攻撃＆双撃」", "melee", 30, flat = 18, cnt = 2),
            r("6", 6, 6, "ANY_1", "近接攻撃＆「猛毒の注入」(毒2d+12)", "melee", 30, ach2 = 32, flat = 22, eff = "deadly_venom_12")
        )),
        // --- 『バトルマスタリー』p.170-171 追加魔神行動表（新規8種＋既存ジャレーカ・ザング・リエラム計11種対応） ---
        SummonableDemonSpec(5, "ダスキーグレイス", 10, 5, 15, "上質なワイン(30G)", 400, listOf(
            r("1", 1, 1, "INDISC_1", "【ファイアボルト】", "magic_rating", 14, mk = 10, mc = 10, mFlat = 6, elem = "炎", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 14, flat = 5),
            r("4〜5", 4, 5, "ANY_1", "【ファイアボルト】", "magic_rating", 15, mk = 10, mc = 10, mFlat = 6, elem = "炎", res = "mnd_half"),
            r("6", 6, 6, "ANY_1", "「誘惑の微笑み」(1R全判定-2)", "debuff", 16, res = "mnd_neg", eff = "awe_gaze")
        )),
        SummonableDemonSpec(7, "ワフーシュ", 14, 7, 16, "猛禽の羽(100G)", 800, listOf(
            r("1", 1, 1, "INDISC_1", "「疾風の爪撃」", "melee", 17, flat = 9, cnt = 2),
            r("2〜3", 2, 3, "ANY_1", "近接攻撃", "melee", 17, flat = 10),
            r("4〜5", 4, 5, "ANY_1", "【ウインド・カッター】", "magic_rating", 17, mk = 20, mc = 10, mFlat = 9, elem = "風", res = "mnd_half"),
            r("6", 6, 6, "ANY_2", "「2回攻撃＆双撃」", "melee", 18, flat = 10, cnt = 2)
        )),
        SummonableDemonSpec(8, "キューゼルダス", 16, 8, 18, "螺旋の角(250G)", 1300, listOf(
            r("1", 1, 1, "INDISC_1", "「迅雷角」(貫通雷撃)", "magic_2d", 18, flat = 10, elem = "雷", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "「2回攻撃＆双撃」", "melee", 18, flat = 10, cnt = 2),
            r("4〜5", 4, 5, "ANY_2", "「2回攻撃＆双撃」", "melee", 19, flat = 10, cnt = 2),
            r("6", 6, 6, "ANY_1", "「迅雷角」(貫通雷撃)", "magic_2d", 20, flat = 10, elem = "雷", res = "mnd_half")
        )),
        SummonableDemonSpec(9, "ティキラ", 18, 9, 19, "サソリの毒針(300G)", 1800, listOf(
            r("1", 1, 1, "INDISC_2", "「焦熱毒針」", "magic_2d", 19, flat = 11, elem = "炎・毒", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_1", "「2回攻撃＆双撃」", "melee", 20, flat = 10, cnt = 2),
            r("4〜5", 4, 5, "ANY_2", "「2回攻撃＆双撃」", "melee", 21, flat = 10, cnt = 2),
            r("6", 6, 6, "ANY_2", "「焦熱毒針」", "magic_2d", 21, flat = 11, elem = "炎・毒", res = "vit_half")
        )),
        SummonableDemonSpec(10, "ブガラドレ", 20, 10, 20, "強酸の瓶(500G)", 3000, listOf(
            r("1", 1, 1, "INDISC_ALL", "「強酸砲」(防護-2)", "magic_2d", 20, flat = 13, acid = true, elem = "毒", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_1", "「破城爪」(防護半減)", "melee", 21, flat = 15, halfDef = true),
            r("4〜5", 4, 5, "ANY_1", "「破城爪」(防護半減)", "melee", 22, flat = 15, halfDef = true),
            r("6", 6, 6, "ANY_ALL_CTRL", "「強酸砲」(敵全体・防護-2)", "magic_2d", 22, flat = 13, acid = true, elem = "毒", res = "vit_half")
        )),
        SummonableDemonSpec(11, "エルガクレオ", 22, 11, 22, "銀の槍穂(700G)", 4500, listOf(
            r("1", 1, 1, "INDISC_1", "近接攻撃＆【ライトニング】", "multi_melee_rating", 22, ach2 = 21, flat = 15, mk = 20, mc = 10, mFlat = 14, elem = "雷", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "「奈落魔槍」2回攻撃", "melee", 22, flat = 15, cnt = 2),
            r("4〜5", 4, 5, "ANY_2", "「奈落魔槍」2回攻撃", "melee", 23, flat = 15, cnt = 2),
            r("6", 6, 6, "ANY_1", "近接攻撃＆【ブラスト】", "multi_melee_rating", 24, ach2 = 23, flat = 15, mk = 30, mc = 10, mFlat = 14, elem = "衝撃", res = "mnd_half")
        )),
        SummonableDemonSpec(12, "ジャーグラッド", 24, 12, 22, "獅子のたてがみ(800G)", 6000, listOf(
            r("1", 1, 1, "INDISC_ALL", "「獄炎ブレス」", "magic_2d", 23, flat = 17, elem = "炎", res = "vit_half"),
            r("2〜3", 2, 3, "ANY_1", "「劫火の大剣」", "melee", 24, flat = 19),
            r("4〜5", 4, 5, "ANY_3", "「薙ぎ払いⅡ」", "melee", 25, flat = 19),
            r("6", 6, 6, "ANY_ALL_CTRL", "「獄炎ブレス」(敵全体)", "magic_2d", 25, flat = 17, elem = "炎", res = "vit_half")
        )),
        SummonableDemonSpec(13, "ティキティキ", 26, 13, 25, "道化の仮面(1,000G)", 9000, listOf(
            r("1", 1, 1, "INDISC_3", "「怪光線乱舞」", "magic_2d", 24, flat = 18, elem = "断空", res = "mnd_half"),
            r("2〜3", 2, 3, "ANY_1", "【ディメンジョン・ソード】", "magic_rating", 25, mk = 40, mc = 10, mFlat = 17, elem = "断空", res = "mnd_half"),
            r("4〜5", 4, 5, "ANY_3", "「怪光線乱舞」", "magic_2d", 26, flat = 18, elem = "断空", res = "mnd_half"),
            r("6", 6, 6, "ANY_ALL_CTRL", "《魔法制御》【シャイニング・スポット】", "magic_rating", 27, mk = 40, mc = 10, mFlat = 17, elem = "純エネルギー", res = "mnd_half")
        ))
    ).sortedWith(compareBy<SummonableDemonSpec> { it.level }.thenBy { it.name })

    fun summonableDemonsForLevel(maxDemonLevel: Int, allowLaguadlog16: Boolean = false): List<SummonableDemonSpec> =
        SUMMONABLE_DEMONS_37.filter { it.level <= maxDemonLevel || (allowLaguadlog16 && it.level == 16) }
}
