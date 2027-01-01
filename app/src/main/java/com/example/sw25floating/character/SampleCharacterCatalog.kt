package com.example.sw25floating.character

import android.content.Context
import java.util.UUID

/**
 * 事前登録された公式＆スターター「サンプルキャラクター群」カタログ
 * - 『アーケインレリック』（p.144〜171）収録の全28種族・希少種サンプルキャラクター（初期作成Lv.2）
 * - 基本種族スターターサンプル4種（人間の重戦士・エルフの妖精魔術師・ドワーフの神官戦士・ナイトメアの魔導師）
 * 普段は「サンプル群」として独立管理され、プレイヤーが任意のサンプルキャラクターを複製してパーティへ自由に追加可能。
 */
object SampleCharacterCatalog {

    enum class RoleFilter(val label: String) {
        ALL("すべて"),
        VANGUARD("前衛・重戦士"),
        LIGHT_MELEE("軽戦士・拳闘士"),
        RANGED("射手・銃手"),
        MAGIC_SUPPORT("魔法・神官・支援")
    }

    enum class SeriesFilter(val label: String) {
        ALL("すべて"),
        BATTLE_MASTERY("バトルマスタリー"),
        MAGUS_ARTS("メイガスアーツ"),
        AR_NEW_OPB("AR新種族・OPB"),
        AR_RARE("AR希少種"),
        CORE_STARTER("基本種族")
    }

    data class SampleCharacterTemplate(
        val sampleId: String,
        val title: String,
        val roleFilter: RoleFilter,
        val seriesFilter: SeriesFilter,
        val catchphrase: String,
        val sheet: CharacterSheet,
        val extraConsumables: List<Pair<String, Int>> = emptyList()
    )

    private fun buildAccList(vararg pairs: Pair<String, String>, addLeprechaunSub: Boolean = false): List<AccessoryEntry> {
        val list = CharacterSheet.defaultAccessories().toMutableList()
        for ((slot, itemName) in pairs) {
            val note = when (itemName) {
                "俊足の指輪" -> "@敏捷度+1"
                "巧みの指輪" -> "@器用度+1"
                "怪力の指輪" -> "@筋力+1"
                "知性の指輪" -> "@知力+1"
                "剛力の腕輪" -> "@筋力+2"
                "信念のリング" -> "@精神抵抗+1"
                else -> ""
            }
            val idx = list.indexOfFirst { it.slot == slot && it.name.isBlank() }
            if (idx >= 0) {
                list[idx] = list[idx].copy(name = itemName, note = note)
            } else {
                list.add(AccessoryEntry(slot = slot, name = itemName, note = note, isSubSlot = true))
            }
        }
        if (addLeprechaunSub && list.none { it.slot == "他" && it.isSubSlot }) {
            list.add(AccessoryEntry(slot = "他", isSubSlot = true))
        }
        return list
    }

    val ALL_SAMPLES: List<SampleCharacterTemplate> by lazy {
        listOf(
            // =================================================================
            // I. アーケインレリック新種族・復活種族・OPB種族（9種：AR p.144〜152）
            // =================================================================
            SampleCharacterTemplate(
                sampleId = "ar_01_spriggan_heavy_warrior",
                title = "スプリガンの重戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "普段は小柄な密偵、［巨人化］で筋力30・HP32の超重戦士へ変身！（AR p.144）",
                sheet = CharacterSheet(
                    id = "sample_ar_01", group = "sample", characterName = "スプリガンの重戦士",
                    race = "スプリガン", raceAbility = "［暗視］［巨人化］", birth = "戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 5,
                    sttBaseTec = 10, sttBasePhy = 12, sttBaseSpi = 6,
                    sttBaseA = 3, sttBaseB = 7, sttBaseC = 6, sttBaseD = 3, sttBaseE = 6, sttBaseF = 3,
                    skills = mapOf("lvFig" to 2, "lvSco" to 1, "lvEnh" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    artSlots = mapOf("練技" to listOf("ビートルスキン")),
                    weapons = listOf(
                        WeaponEntry("オーガモール", "2H", reqStr = 30, hitMod = 1, k = 45, critical = 12, category = "メイス", skillKey = "lvFig", note = "[巨人化]")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / クロースアーマー（通常形態用） / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "クロースアーマー" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_02_abyssborne_spellsword",
                title = "アビスボーンの魔法戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "［アビスアーム］で常時近接D+2！操霊魔法支援も兼ねる万能前衛（AR p.145）",
                sheet = CharacterSheet(
                    id = "sample_ar_02", group = "sample", characterName = "アビスボーンの魔法戦士",
                    race = "アビスボーン（アビスアーム）",
                    raceAbility = "［奈落の落とし子／アビスアーム］", birth = "傭兵", sin = 0,
                    exp = 3000, initialExp = 3000, money = 0,
                    sttBaseTec = 8, sttBasePhy = 11, sttBaseSpi = 8,
                    sttBaseA = 8, sttBaseB = 4, sttBaseC = 8, sttBaseD = 7, sttBaseE = 6, sttBaseF = 4,
                    skills = mapOf("lvFig" to 2, "lvCon" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    weapons = listOf(
                        WeaponEntry("バスタードソード", "1H両", reqStr = 17, hitMod = 0, k = 17, critical = 10, category = "ソード", skillKey = "lvFig"),
                        WeaponEntry("バスタードソード", "2H", reqStr = 17, hitMod = 0, k = 27, critical = 10, category = "ソード", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    armorCombos = listOf(ArmorComboEntry(checkedIndices = listOf(0, 1))),
                    itemsText = "スカウト用ツール / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_03_highman_fairy_tamer",
                title = "ハイマンの妖精使い",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "［魔法の申し子］で初期から魔力6＆6ゾロMP消費0の天才術師（AR p.146）",
                sheet = CharacterSheet(
                    id = "sample_ar_03", group = "sample", characterName = "ハイマンの妖精使い",
                    race = "ハイマン", raceAbility = "［魔法の申し子］［デジャヴ］", birth = "妖精使い", sin = 0,
                    exp = 3000, initialExp = 3000, money = 60,
                    sttBaseTec = 7, sttBasePhy = 6, sttBaseSpi = 14,
                    sttBaseA = 5, sttBaseB = 2, sttBaseC = 7, sttBaseD = 4, sttBaseE = 4, sttBaseF = 5,
                    skills = mapOf("lvFai" to 2, "lvSho" to 1, "lvSag" to 1),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("ロングボウ", "2H", reqStr = 12, hitMod = 0, k = 22, critical = 10, category = "ボウ", skillKey = "lvSho")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList(
                        "頭" to "妖精使いの宝石", "顔" to "妖精使いの宝石", "耳" to "妖精使いの宝石",
                        "首" to "妖精使いの宝石", "背中" to "矢筒"
                    ),
                    itemsText = "矢（12本） / 魔香草×2 / 冒険者セット"
                ),
                extraConsumables = listOf("矢（12本）" to 1, "魔香草" to 2, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_04_flowlight_priest",
                title = "フロウライトの神官",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "［晶石の身体］で初期MP49・防護点6を誇る鉱石生命体の神官（AR p.147）",
                sheet = CharacterSheet(
                    id = "sample_ar_04", group = "sample", characterName = "フロウライトの神官",
                    race = "フロウライト", raceAbility = "［魂の輝き］［鉱石の生命］［晶石の身体］",
                    birth = "魔術師", faith = "キルヒア", sin = 0,
                    exp = 3000, initialExp = 3000, money = 240,
                    sttBaseTec = 7, sttBasePhy = 0, sttBaseSpi = 12,
                    sttBaseA = 6, sttBaseB = 6, sttBaseC = 12, sttBaseD = 6, sttBaseE = 6, sttBaseF = 13,
                    skills = mapOf("lvPri" to 2, "lvSor" to 1),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("メイジスタッフ", "2H", reqStr = 1, hitMod = 1, k = 11, critical = 12, category = "スタッフ", skillKey = "lvPri", note = "@防護点+1")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("腰" to "聖印"),
                    itemsText = "陽光の魔符（+1） / 冒険者セット"
                ),
                extraConsumables = listOf("陽光の魔符（+1）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_05_dark_dwarf_warrior",
                title = "ダークドワーフの戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "器用19・筋力18と［黒炎の遣い手］で圧倒的火力を叩き出す重戦士（AR p.148）",
                sheet = CharacterSheet(
                    id = "sample_ar_05", group = "sample", characterName = "ダークドワーフの戦士",
                    race = "ダークドワーフ", raceAbility = "［暗視］［黒炎の遣い手］", birth = "戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 10,
                    sttBaseTec = 7, sttBasePhy = 11, sttBaseSpi = 8,
                    sttBaseA = 12, sttBaseB = 5, sttBaseC = 7, sttBaseD = 4, sttBaseE = 3, sttBaseF = 12,
                    skills = mapOf("lvFig" to 2, "lvRan" to 1, "lvEnh" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    artSlots = mapOf("練技" to listOf("ビートルスキン")),
                    weapons = listOf(
                        WeaponEntry("グレートアックス", "2H", reqStr = 18, hitMod = 0, k = 33, critical = 11, category = "アックス", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("スプリントアーマー", "金属鎧", reqStr = 15, evaMod = 0, defPoint = 5),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "アウェイクポーション / 救命草×2 / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "救命草" to 2, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_06_alf_magic_fencer",
                title = "アルヴの魔法剣士",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "《魔力撃》と［吸精］によるMP吸収を使いこなす軽装魔法剣士（AR p.149）",
                sheet = CharacterSheet(
                    id = "sample_ar_06", group = "sample", characterName = "アルヴの魔法剣士",
                    race = "アルヴ", raceAbility = "［暗視］［吸精］", birth = "魔法使い", sin = 1,
                    exp = 3000, initialExp = 3000, money = 290,
                    sttBaseTec = 9, sttBasePhy = 5, sttBaseSpi = 11,
                    sttBaseA = 3, sttBaseB = 9, sttBaseC = 8, sttBaseD = 4, sttBaseE = 7, sttBaseF = 4,
                    skills = mapOf("lvSor" to 2, "lvFen" to 1, "lvSco" to 1),
                    featSlots = mapOf("1" to "《魔力撃》"),
                    weapons = listOf(
                        WeaponEntry("カッツバルゲル", "1H", reqStr = 7, hitMod = 0, k = 12, critical = 10, category = "ソード", skillKey = "lvFen", note = "発動体加工")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("バックラー", "盾", reqStr = 1, evaMod = 1, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / アウェイクポーション / 魔香草×2 / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "魔香草" to 2, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_07_shadow_archer",
                title = "シャドウの射手",
                roleFilter = RoleFilter.RANGED,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "器用20・敏捷20・［月光の守り］精神抵抗7の高速スナイパー（AR p.150）",
                sheet = CharacterSheet(
                    id = "sample_ar_07", group = "sample", characterName = "シャドウの射手",
                    race = "シャドウ", raceAbility = "［暗視］［月光の守り］", birth = "密偵", sin = 0,
                    exp = 3000, initialExp = 3000, money = 20,
                    sttBaseTec = 16, sttBasePhy = 7, sttBaseSpi = 4,
                    sttBaseA = 4, sttBaseB = 4, sttBaseC = 5, sttBaseD = 6, sttBaseE = 8, sttBaseF = 7,
                    skills = mapOf("lvSho" to 2, "lvSco" to 2),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("ロングボウ", "2H", reqStr = 12, hitMod = 0, k = 22, critical = 10, category = "ボウ", skillKey = "lvSho")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("背中" to "矢筒", "腰" to "矢筒"),
                    itemsText = "矢（12本）×2 / スカウト用ツール / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("矢（12本）" to 2, "スカウト用ツール" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_08_soleil_battledancer",
                title = "ソレイユの戦舞士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "初期筋力24！［輝く肉体］と《全力攻撃Ⅰ》で敵を粉砕する突撃戦舞士（AR p.151）",
                sheet = CharacterSheet(
                    id = "sample_ar_08", group = "sample", characterName = "ソレイユの戦舞士",
                    race = "ソレイユ", raceAbility = "［輝く肉体］［太陽の再生］［太陽の子］", birth = "野伏", sin = 0,
                    exp = 3000, initialExp = 3000, money = 30,
                    sttBaseTec = 10, sttBasePhy = 13, sttBaseSpi = 3,
                    sttBaseA = 3, sttBaseB = 8, sttBaseC = 11, sttBaseD = 7, sttBaseE = 3, sttBaseF = 6,
                    skills = mapOf("lvBat" to 2, "lvRan" to 1, "lvEnh" to 1),
                    featSlots = mapOf("1" to "《防具習熟A/非金属鎧》", "bat" to "《全力攻撃Ⅰ》"),
                    artSlots = mapOf("練技" to listOf("キャッツアイ")),
                    weapons = listOf(
                        WeaponEntry("モール", "2H", reqStr = 20, hitMod = 1, k = 35, critical = 12, category = "メイス", skillKey = "lvBat")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "救命草×3 / 魔香草 / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("救命草" to 3, "魔香草" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_09_weakling_garuda_grappler",
                title = "ウィークリング（ガルーダ）の拳闘士",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_NEW_OPB,
                catchphrase = "《両手利き》＋《追加攻撃》3連撃と遠隔［切り裂く風］を併せ持つ拳闘士（AR p.152）",
                sheet = CharacterSheet(
                    id = "sample_ar_09", group = "sample", characterName = "ウィークリングの拳闘士",
                    race = "ウィークリング（ガルーダ）",
                    raceAbility = "［蛮族の身体（ガルーダ）］［未熟な翼］［切り裂く風］", birth = "拳闘士", sin = 2,
                    exp = 3000, initialExp = 3000, money = 180,
                    sttBaseTec = 9, sttBasePhy = 9, sttBaseSpi = 5,
                    sttBaseA = 9, sttBaseB = 6, sttBaseC = 5, sttBaseD = 8, sttBaseE = 7, sttBaseF = 7,
                    sttAddB = 3,
                    skills = mapOf("lvGra" to 2, "lvSco" to 1, "lvEnh" to 1),
                    featSlots = mapOf("1" to "《両手利き》"),
                    artSlots = mapOf("練技" to listOf("キャッツアイ")),
                    weapons = listOf(
                        WeaponEntry("アイアンナックル", "1H拳", reqStr = 5, hitMod = 1, k = 10, critical = 10, category = "格闘", skillKey = "lvGra"),
                        WeaponEntry("シンガード", "1H拳", reqStr = 10, hitMod = -1, k = 20, critical = 11, category = "格闘", skillKey = "lvGra"),
                        WeaponEntry("投げ", "2H#", reqStr = 0, hitMod = 0, k = 10, critical = 12, category = "格闘", skillKey = "lvGra")
                    ),
                    armors = listOf(
                        ArmorEntry("ポイントガード", "非金属鎧", reqStr = 1, evaMod = 1, defPoint = 0),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),

            // =================================================================
            // II. アーケインレリック希少種（19種：AR p.153〜171）
            // =================================================================
            SampleCharacterTemplate(
                sampleId = "ar_10_snow_elf_mage",
                title = "スノウエルフの魔導師",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "神聖＆操霊魔法の援護と［厳つき氷］の確定ダメージを両立（AR p.153）",
                sheet = CharacterSheet(
                    id = "sample_ar_10", group = "sample", characterName = "スノウエルフの魔導師",
                    race = "スノウエルフ", raceAbility = "［暗視］［剣の加護／厳つき氷］",
                    birth = "操霊術師", faith = "シーン", sin = 0,
                    exp = 3000, initialExp = 3000, money = 140,
                    sttBaseTec = 9, sttBasePhy = 4, sttBaseSpi = 13,
                    sttBaseA = 6, sttBaseB = 7, sttBaseC = 3, sttBaseD = 8, sttBaseE = 8, sttBaseF = 7,
                    skills = mapOf("lvPri" to 2, "lvCon" to 1),
                    featSlots = mapOf("1" to "《魔法拡大/数》"),
                    weapons = listOf(
                        WeaponEntry("メイジスタッフ", "2H", reqStr = 1, hitMod = 1, k = 11, critical = 12, category = "スタッフ", skillKey = "lvPri", note = "@防護点+1")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("腰" to "聖印"),
                    itemsText = "魔香草 / 魔晶石（5点） / 冒険者セット"
                ),
                extraConsumables = listOf("魔香草" to 1, "魔晶石（5点）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_11_mist_elf_grappler",
                title = "ミストエルフの拳闘士",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "アラミドコート＋［惑いの霧］で敵の攻撃を躱し続ける高回避拳闘士（AR p.154）",
                sheet = CharacterSheet(
                    id = "sample_ar_11", group = "sample", characterName = "ミストエルフの拳闘士",
                    race = "ミストエルフ", raceAbility = "［暗視］［剣の加護／惑いの霧］", birth = "密偵", sin = 0,
                    exp = 3000, initialExp = 3000, money = 50,
                    sttBaseTec = 12, sttBasePhy = 4, sttBaseSpi = 10,
                    sttBaseA = 6, sttBaseB = 7, sttBaseC = 4, sttBaseD = 8, sttBaseE = 8, sttBaseF = 5,
                    skills = mapOf("lvGra" to 2, "lvSco" to 1, "lvSag" to 1),
                    featSlots = mapOf("1" to "《防具習熟A/非金属鎧》"),
                    weapons = listOf(
                        WeaponEntry("アイアンナックル", "1H拳", reqStr = 5, hitMod = 1, k = 10, critical = 10, category = "格闘", skillKey = "lvGra"),
                        WeaponEntry("キック", "1H拳", reqStr = 0, hitMod = -1, k = 5, critical = 12, category = "格闘", skillKey = "lvGra"),
                        WeaponEntry("投げ", "2H#", reqStr = 0, hitMod = 0, k = 10, critical = 12, category = "格闘", skillKey = "lvGra")
                    ),
                    armors = listOf(
                        ArmorEntry("アラミドコート", "非金属鎧", reqStr = 5, evaMod = 1, defPoint = 2),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_12_paika_tabbit_gunner",
                title = "パイカ種タビットの銃手",
                roleFilter = RoleFilter.RANGED,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "器用+3＆知力21！高命中・高魔力の魔動機銃撃アタッカー（AR p.155）",
                sheet = CharacterSheet(
                    id = "sample_ar_12", group = "sample", characterName = "パイカ種タビットの銃手",
                    race = "パイカ種タビット", raceAbility = "［第六感］［ホイッスル］", birth = "魔動機師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 15,
                    sttBaseTec = 8, sttBasePhy = 5, sttBaseSpi = 9,
                    sttBaseA = 4, sttBaseB = 3, sttBaseC = 4, sttBaseD = 7, sttBaseE = 12, sttBaseF = 7,
                    sttAddA = 3, sttAddB = 3, sttAddC = -3, sttAddD = -3,
                    skills = mapOf("lvMag" to 2, "lvSho" to 1, "lvSag" to 1),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("トラドール", "2H", reqStr = 5, hitMod = 0, k = 0, critical = 10, category = "ガン", skillKey = "lvSho")
                    ),
                    armors = listOf(
                        ArmorEntry("クロースアーマー", "非金属鎧", reqStr = 1, evaMod = 0, defPoint = 2),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("背中" to "ガンベルト", "腰" to "マギスフィア（小）"),
                    itemsText = "弾丸（12個） / 冒険者セット"
                ),
                extraConsumables = listOf("弾丸（12個）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_13_lipas_tabbit_conjurer",
                title = "リパス種タビットの操霊術師",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "［暗視］と筋力・敏捷+3で護身剣術もこなす夜行性タビット術師（AR p.156）",
                sheet = CharacterSheet(
                    id = "sample_ar_13", group = "sample", characterName = "リパス種タビットの操霊術師",
                    race = "リパス種タビット", raceAbility = "［暗視］［第六感］", birth = "操霊術師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 190,
                    sttBaseTec = 6, sttBasePhy = 6, sttBaseSpi = 10,
                    sttBaseA = 6, sttBaseB = 3, sttBaseC = 4, sttBaseD = 7, sttBaseE = 11, sttBaseF = 6,
                    sttAddB = 3, sttAddC = 3, sttAddE = -3, sttAddF = -3,
                    skills = mapOf("lvCon" to 2, "lvFen" to 1, "lvEnh" to 1),
                    featSlots = mapOf("1" to "《魔法拡大/数》"),
                    artSlots = mapOf("練技" to listOf("キャッツアイ")),
                    weapons = listOf(
                        WeaponEntry("カッツバルゲル", "1H", reqStr = 7, hitMod = 0, k = 12, critical = 10, category = "ソード", skillKey = "lvFen", note = "発動体加工")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("バックラー", "盾", reqStr = 1, evaMod = 1, defPoint = 0)
                    ),
                    itemsText = "アウェイクポーション / 魔香草 / 魔晶石（3点） / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "魔香草" to 1, "魔晶石（3点）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_14_guardian_runefolk_warrior",
                title = "護衛型ルーンフォークの戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "《かばうⅠ》＋［仲間との絆］＋賦術支援で仲間を護り抜く守護戦士（AR p.157）",
                sheet = CharacterSheet(
                    id = "sample_ar_14", group = "sample", characterName = "護衛型ルーンフォークの戦士",
                    race = "護衛型ルーンフォーク", raceAbility = "［暗視］［仲間との絆］", birth = "錬金術師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 30,
                    sttBaseTec = 11, sttBasePhy = 7, sttBaseSpi = 9,
                    sttBaseA = 8, sttBaseB = 3, sttBaseC = 8, sttBaseD = 7, sttBaseE = 7, sttBaseF = 3,
                    skills = mapOf("lvFig" to 2, "lvRan" to 1, "lvAlc" to 1),
                    featSlots = mapOf("1" to "《かばうⅠ》"),
                    artSlots = mapOf("賦術" to listOf("ヴォーパルウェポン")),
                    weapons = listOf(
                        WeaponEntry("スピア", "1H両", reqStr = 15, hitMod = -1, k = 20, critical = 10, category = "スピア", skillKey = "lvFig"),
                        WeaponEntry("スピア", "2H", reqStr = 15, hitMod = 0, k = 25, critical = 10, category = "スピア", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    accessories = buildAccList("腰" to "アルケミーキット"),
                    itemsText = "アウェイクポーション / 救命草×3 / マテリアルカード（赤B）×3 / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "救命草" to 3, "マテリアルカード（赤B）" to 3, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_15_combat_runefolk_fencer",
                title = "戦闘型ルーンフォークの軽戦士",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "C値9レイピア×《必殺攻撃Ⅰ》×［任務遂行の意志］で回転を狙う爆発型軽戦士（AR p.158）",
                sheet = CharacterSheet(
                    id = "sample_ar_15", group = "sample", characterName = "戦闘型ルーンフォークの軽戦士",
                    race = "戦闘型ルーンフォーク", raceAbility = "［暗視］［任務遂行の意志］", birth = "軽戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 80,
                    sttBaseTec = 12, sttBasePhy = 6, sttBaseSpi = 8,
                    sttBaseA = 6, sttBaseB = 6, sttBaseC = 9, sttBaseD = 6, sttBaseE = 5, sttBaseF = 2,
                    skills = mapOf("lvFen" to 2, "lvSco" to 2),
                    featSlots = mapOf("1" to "《必殺攻撃Ⅰ》"),
                    weapons = listOf(
                        WeaponEntry("レイピア", "1H", reqStr = 8, hitMod = 0, k = 8, critical = 10, category = "ソード", skillKey = "lvFen")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("バックラー", "盾", reqStr = 1, evaMod = 1, defPoint = 0)
                    ),
                    accessories = buildAccList("右手" to "俊足の指輪"),
                    itemsText = "スカウト用ツール / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_16_shadow_nightmare_paladin",
                title = "シャドウナイトメアの神官戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "金属鎧＋盾の防護6でも［異貌］で自在に神聖魔法を行使する前衛神官（AR p.159）",
                sheet = CharacterSheet(
                    id = "sample_ar_16", group = "sample", characterName = "シャドウナイトメアの神官戦士",
                    race = "シャドウナイトメア", raceAbility = "［異貌］［弱点（精神効果属性抵抗-1）］",
                    birth = "神官", faith = "ティダン", sin = 1,
                    exp = 3000, initialExp = 3000, money = 50,
                    sttBaseTec = 6, sttBasePhy = 14, sttBaseSpi = 10,
                    sttBaseA = 7, sttBaseB = 6, sttBaseC = 4, sttBaseD = 4, sttBaseE = 7, sttBaseF = 8,
                    skills = mapOf("lvPri" to 2, "lvFig" to 1),
                    featSlots = mapOf("1" to "《魔法拡大/数》"),
                    weapons = listOf(
                        WeaponEntry("ヘビーメイス", "1H両", reqStr = 15, hitMod = 1, k = 20, critical = 12, category = "メイス", skillKey = "lvFig"),
                        WeaponEntry("ヘビーメイス", "2H", reqStr = 15, hitMod = 1, k = 30, critical = 12, category = "メイス", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("スプリントアーマー", "金属鎧", reqStr = 15, evaMod = 0, defPoint = 5),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    accessories = buildAccList("腰" to "聖印"),
                    itemsText = "冒険者セット"
                ),
                extraConsumables = listOf("冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_17_large_lycan_warrior",
                title = "大型草食獣リカントの重戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "獣変貌で最大HP32へ上昇し、補助動作「頭突き」で確定追撃するタフ前衛（AR p.160）",
                sheet = CharacterSheet(
                    id = "sample_ar_17", group = "sample", characterName = "大型草食獣リカントの重戦士",
                    race = "大型草食獣リカント", raceAbility = "［暗視（獣変貌）］［獣変貌（大型草食獣）］", birth = "戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 120,
                    sttBaseTec = 10, sttBasePhy = 9, sttBaseSpi = 6,
                    sttBaseA = 4, sttBaseB = 8, sttBaseC = 6, sttBaseD = 7, sttBaseE = 8, sttBaseF = 3,
                    skills = mapOf("lvFig" to 2, "lvSco" to 1, "lvSag" to 1),
                    featSlots = mapOf("1" to "《切り返しⅠ》"),
                    weapons = listOf(
                        WeaponEntry("ヘビーフレイル", "1H両", reqStr = 15, hitMod = -1, k = 20, critical = 10, category = "フレイル", skillKey = "lvFig"),
                        WeaponEntry("ヘビーフレイル", "2H", reqStr = 15, hitMod = -1, k = 30, critical = 10, category = "フレイル", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    itemsText = "スカウト用ツール / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_18_small_lycan_dancer",
                title = "小型草食獣リカントの戦舞士",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "《両手利き》二刀ブージと獣変貌の敏捷B+1で先手と回避を制する戦舞士（AR p.161）",
                sheet = CharacterSheet(
                    id = "sample_ar_18", group = "sample", characterName = "小型草食獣リカントの戦舞士",
                    race = "小型草食獣リカント", raceAbility = "［暗視（獣変貌）］［獣変貌（小型草食獣）］", birth = "戦舞士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 90,
                    sttBaseTec = 12, sttBasePhy = 7, sttBaseSpi = 6,
                    sttBaseA = 4, sttBaseB = 6, sttBaseC = 6, sttBaseD = 8, sttBaseE = 9, sttBaseF = 4,
                    skills = mapOf("lvBat" to 2, "lvSco" to 1, "lvRan" to 1),
                    featSlots = mapOf("1" to "《両手利き》", "bat" to "《牽制攻撃Ⅰ》"),
                    weapons = listOf(
                        WeaponEntry("ブージ", "1H", reqStr = 11, hitMod = 0, k = 16, critical = 11, category = "アックス", skillKey = "lvBat"),
                        WeaponEntry("ブージ", "1H", reqStr = 11, hitMod = 0, k = 16, critical = 11, category = "アックス", skillKey = "lvBat")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / 救命草×3 / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "救命草" to 3, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_19_small_wing_lildraken_commander",
                title = "小翼種リルドラケンの戦軍師",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "［竜の咆哮］＋鼓咆＋賦術の三重全体強化を備えたHP31の前線指揮官（AR p.162）",
                sheet = CharacterSheet(
                    id = "sample_ar_19", group = "sample", characterName = "小翼種リルドラケンの戦軍師",
                    race = "小翼種リルドラケン", raceAbility = "［鱗の皮膚］［尻尾が武器］［剣の加護／竜の咆哮］",
                    birth = "錬金術師", sin = 0, hasPhysicalTail = true,
                    exp = 3000, initialExp = 3000, money = 70,
                    sttBaseTec = 6, sttBasePhy = 12, sttBaseSpi = 7,
                    sttBaseA = 4, sttBaseB = 7, sttBaseC = 10, sttBaseD = 13, sttBaseE = 3, sttBaseF = 7,
                    skills = mapOf("lvFig" to 2, "lvAlc" to 1, "lvWar" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    artSlots = mapOf("賦術" to listOf("ヴォーパルウェポン"), "鼓咆" to listOf("怒涛の攻陣Ⅰ")),
                    weapons = listOf(
                        WeaponEntry("アローバ", "2H", reqStr = 22, hitMod = 0, k = 37, critical = 10, category = "フレイル", skillKey = "lvFig"),
                        WeaponEntry("尻尾", "1H#", reqStr = 0, hitMod = 1, k = 11, critical = 12, category = "格闘", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("首" to "軍師徽章", "腰" to "アルケミーキット"),
                    itemsText = "マテリアルカード（赤B）×3 / 冒険者セット"
                ),
                extraConsumables = listOf("マテリアルカード（赤B）" to 3, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_20_hairy_lildraken_magiwarrior",
                title = "有毛種リルドラケンの魔動戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "HP33の頑健な肉体と魔動機術自己強化・［暖かき風］を備えた重戦士（AR p.163）",
                sheet = CharacterSheet(
                    id = "sample_ar_20", group = "sample", characterName = "有毛種リルドラケンの魔動戦士",
                    race = "有毛種リルドラケン", raceAbility = "［暖かき風］［剣の加護／風の翼］", birth = "戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 20,
                    sttBaseTec = 5, sttBasePhy = 14, sttBaseSpi = 6,
                    sttBaseA = 4, sttBaseB = 7, sttBaseC = 7, sttBaseD = 13, sttBaseE = 3, sttBaseF = 7,
                    skills = mapOf("lvFig" to 2, "lvMag" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    weapons = listOf(
                        WeaponEntry("モール", "2H", reqStr = 20, hitMod = 1, k = 35, critical = 12, category = "メイス", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("腰" to "マギスフィア（小）"),
                    itemsText = "アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_21_alicia_bard",
                title = "アリーシャの吟遊詩人",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "精神25（+4）の呪歌・終律と高いスカウト探索力を誇る支援特化詩人（AR p.164）",
                sheet = CharacterSheet(
                    id = "sample_ar_21", group = "sample", characterName = "アリーシャの吟遊詩人",
                    race = "アリーシャ", raceAbility = "［マナ不干渉］［虫や植物との意思疎通］", birth = "盗っ人", sin = 0,
                    exp = 3000, initialExp = 3000, money = 285,
                    sttBaseTec = 13, sttBasePhy = 0, sttBaseSpi = 12,
                    sttBaseA = 5, sttBaseB = 7, sttBaseC = 4, sttBaseD = 15, sttBaseE = 3, sttBaseF = 13,
                    skills = mapOf("lvSco" to 2, "lvBar" to 2),
                    featSlots = mapOf("1" to "《呪歌追加Ⅰ》"),
                    artSlots = mapOf("呪歌" to listOf("モラル", "レジスタンス", "終律：春の強風")),
                    weapons = listOf(
                        WeaponEntry("パンチ", "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvFen")
                    ),
                    armors = listOf(
                        ArmorEntry("クロースアーマー", "非金属鎧", reqStr = 1, evaMod = 0, defPoint = 2),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / 楽器 / アウェイクポーション / 月光の魔符（+1） / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "楽器" to 1, "アウェイクポーション" to 1, "月光の魔符（+1）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_22_crimenos_fencer",
                title = "クリメノスの軽戦士",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "器用20・敏捷22・［マナ不干渉］＋《挑発攻撃Ⅰ》で敵を翻弄する回避盾（AR p.165）",
                sheet = CharacterSheet(
                    id = "sample_ar_22", group = "sample", characterName = "クリメノスの軽戦士",
                    race = "クリメノス", raceAbility = "［マナ不干渉］［虫や植物との意思疎通］", birth = "軽戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 275,
                    sttBaseTec = 14, sttBasePhy = 1, sttBaseSpi = 10,
                    sttBaseA = 6, sttBaseB = 7, sttBaseC = 5, sttBaseD = 12, sttBaseE = 3, sttBaseF = 14,
                    skills = mapOf("lvFen" to 2, "lvSco" to 2),
                    featSlots = mapOf("1" to "《挑発攻撃Ⅰ》"),
                    weapons = listOf(
                        WeaponEntry("ダガー", "1H", reqStr = 3, hitMod = 0, k = 3, critical = 10, category = "ソード", skillKey = "lvFen")
                    ),
                    armors = listOf(
                        ArmorEntry("クロースアーマー", "非金属鎧", reqStr = 1, evaMod = 0, defPoint = 2),
                        ArmorEntry("バックラー", "盾", reqStr = 1, evaMod = 1, defPoint = 0)
                    ),
                    accessories = buildAccList("右手" to "俊足の指輪"),
                    itemsText = "スカウト用ツール / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_23_carnivorous_melia_sorcerer",
                title = "カーニバラスメリアの魔術師",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "攻撃魔法の与ダメージで自己HP回復する［捕食する生命］持ち魔術師（AR p.166）",
                sheet = CharacterSheet(
                    id = "sample_ar_23", group = "sample", characterName = "カーニバラスメリアの魔術師",
                    race = "カーニバラスメリア", raceAbility = "［捕食する生命］", birth = "魔術師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 140,
                    sttBaseTec = 8, sttBasePhy = 6, sttBaseSpi = 15,
                    sttBaseA = 3, sttBaseB = 3, sttBaseC = 4, sttBaseD = 12, sttBaseE = 4, sttBaseF = 4,
                    skills = mapOf("lvSor" to 2, "lvRan" to 1, "lvSag" to 1),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("メイジスタッフ", "2H", reqStr = 1, hitMod = 1, k = 11, critical = 12, category = "スタッフ", skillKey = "lvSor", note = "@防護点+1")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "アウェイクポーション / 救命草×3 / 魔晶石（3点） / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "救命草" to 3, "魔晶石（3点）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_24_fungi_melia_druid_warrior",
                title = "ファンギーメリアの森羅戦士",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "前線で［胞子散布］デバフと森羅魔法・《魔力撃》を振るう菌類戦士（AR p.167）",
                sheet = CharacterSheet(
                    id = "sample_ar_24", group = "sample", characterName = "ファンギーメリアの森羅戦士",
                    race = "ファンギーメリア", raceAbility = "［胞子散布］", birth = "森羅導師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 110,
                    sttBaseTec = 6, sttBasePhy = 7, sttBaseSpi = 16,
                    sttBaseA = 6, sttBaseB = 2, sttBaseC = 2, sttBaseD = 13, sttBaseE = 3, sttBaseF = 4,
                    skills = mapOf("lvFig" to 2, "lvDru" to 1),
                    featSlots = mapOf("1" to "《魔力撃》"),
                    weapons = listOf(
                        WeaponEntry("クォータースタッフ", "2H", reqStr = 4, hitMod = 1, k = 14, critical = 12, category = "スタッフ", skillKey = "lvFig", note = "@防護点+1 宿木加工")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "アウェイクポーション / 魔香草 / 魔晶石（3点） / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "魔香草" to 1, "魔晶石（3点）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_25_machine_tience_rider",
                title = "ティエンス機解種の騎手",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "魔動ミニバイクと心を通わせ強化して駆け抜ける機解種ライダー（AR p.168）",
                sheet = CharacterSheet(
                    id = "sample_ar_25", group = "sample", characterName = "ティエンス機解種の騎手",
                    race = "ティエンス機解種", raceAbility = "［無生物と通じ合う意識］", birth = "騎手", sin = 0,
                    exp = 3000, initialExp = 3000, money = 50,
                    sttBaseTec = 10, sttBasePhy = 11, sttBaseSpi = 7,
                    sttBaseA = 8, sttBaseB = 6, sttBaseC = 3, sttBaseD = 7, sttBaseE = 6, sttBaseF = 11,
                    skills = mapOf("lvFen" to 2, "lvRid" to 2),
                    featSlots = mapOf("1" to "《必殺攻撃Ⅰ》"),
                    artSlots = mapOf("騎芸" to listOf("攻撃阻害", "騎獣強化")),
                    weapons = listOf(
                        WeaponEntry("カッツバルゲル", "1H", reqStr = 7, hitMod = 0, k = 12, critical = 10, category = "ソード", skillKey = "lvFen")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "騎獣契約スフィア（魔動機ミニバイク） / アウェイクポーション / リペアテープ×2 / 冒険者セット"
                ),
                extraConsumables = listOf("騎獣契約スフィア（魔動機ミニバイク）" to 1, "アウェイクポーション" to 1, "リペアテープ" to 2, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_26_demon_tience_ruler",
                title = "ティエンス魔解種の魔神使い",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "魔神の暴走を制御する［魔神と通じ合う意識］と弓射撃を兼ねる召異術師（AR p.169）",
                sheet = CharacterSheet(
                    id = "sample_ar_26", group = "sample", characterName = "ティエンス魔解種の魔神使い",
                    race = "ティエンス魔解種", raceAbility = "［魔神と通じ合う意識］", birth = "魔神使い", sin = 0,
                    exp = 3000, initialExp = 3000, money = 320,
                    sttBaseTec = 9, sttBasePhy = 10, sttBaseSpi = 9,
                    sttBaseA = 9, sttBaseB = 5, sttBaseC = 3, sttBaseD = 7, sttBaseE = 9, sttBaseF = 8,
                    skills = mapOf("lvDem" to 2, "lvSho" to 1, "lvSag" to 1),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("ロングボウ", "2H", reqStr = 12, hitMod = 0, k = 22, critical = 10, category = "ボウ", skillKey = "lvSho")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("首" to "召異の徽章", "背中" to "矢筒", "腰" to "矢筒"),
                    itemsText = "矢（12本）×2 / アウェイクポーション / 魔晶石（3点） / 冒険者セット"
                ),
                extraConsumables = listOf("矢（12本）" to 2, "アウェイクポーション" to 1, "魔晶石（3点）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_27_wandering_leprechaun_conjurer",
                title = "放浪種レプラカーンの操霊術師",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "操霊魔法＋賦術【バークメイル】＋瞬間転移［姿消す職人］の万能サポーター（AR p.170）",
                sheet = CharacterSheet(
                    id = "sample_ar_27", group = "sample", characterName = "放浪種レプラカーンの操霊術師",
                    race = "放浪種レプラカーン", raceAbility = "［暗視］［見えざる手］［姿消す職人］", birth = "魔術師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 340,
                    sttBaseTec = 11, sttBasePhy = 3, sttBaseSpi = 9,
                    sttBaseA = 7, sttBaseB = 4, sttBaseC = 6, sttBaseD = 7, sttBaseE = 6, sttBaseF = 8,
                    skills = mapOf("lvCon" to 2, "lvSco" to 1, "lvAlc" to 1),
                    featSlots = mapOf("1" to "《魔法拡大/数》"),
                    artSlots = mapOf("賦術" to listOf("バークメイル")),
                    weapons = listOf(
                        WeaponEntry("メイジスタッフ", "2H", reqStr = 1, hitMod = 1, k = 11, critical = 12, category = "スタッフ", skillKey = "lvCon", note = "@防護点+1")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("腰" to "アルケミーキット", addLeprechaunSub = true),
                    itemsText = "スカウト用ツール / アウェイクポーション / マテリアルカード（緑B）×5 / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "マテリアルカード（緑B）" to 5, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ar_28_explorer_leprechaun_magitech",
                title = "探索種レプラカーンの魔動機師",
                roleFilter = RoleFilter.RANGED,
                seriesFilter = SeriesFilter.AR_RARE,
                catchphrase = "器用19の銃撃と人形遠隔操作［群れなす職人］を操る迷宮探索ガンナー（AR p.171）",
                sheet = CharacterSheet(
                    id = "sample_ar_28", group = "sample", characterName = "探索種レプラカーンの魔動機師",
                    race = "探索種レプラカーン", raceAbility = "［暗視］［見えざる手］［群れなす職人］", birth = "魔動機師", sin = 0,
                    exp = 3000, initialExp = 3000, money = 15,
                    sttBaseTec = 12, sttBasePhy = 4, sttBaseSpi = 7,
                    sttBaseA = 7, sttBaseB = 4, sttBaseC = 6, sttBaseD = 8, sttBaseE = 7, sttBaseF = 7,
                    skills = mapOf("lvMag" to 2, "lvSho" to 1, "lvSco" to 1),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("トラドール", "2H", reqStr = 5, hitMod = 0, k = 0, critical = 10, category = "ガン", skillKey = "lvSho")
                    ),
                    armors = listOf(
                        ArmorEntry("クロースアーマー", "非金属鎧", reqStr = 1, evaMod = 0, defPoint = 2),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("背中" to "マギスフィア（小）", "腰" to "ガンベルト", addLeprechaunSub = true),
                    itemsText = "スカウト用ツール / 弾丸（12個） / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "弾丸（12個）" to 1, "冒険者セット" to 1)
            ),

            // =================================================================
            // III. 基本種族王道スターターサンプル（4種：初心者パーティ即編成対応）
            // =================================================================
            SampleCharacterTemplate(
                sampleId = "core_01_human_vanguard",
                title = "人間の剣士（王道前衛）",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.CORE_STARTER,
                catchphrase = "［運命変転］でピンチを覆す王道ファイター＆スカウト（初心者おすすめ）",
                sheet = CharacterSheet(
                    id = "sample_core_01", group = "sample", characterName = "人間の剣士",
                    race = "人間", raceAbility = "［剣の加護／運命変転］", birth = "傭兵", sin = 0,
                    exp = 3000, initialExp = 3000, money = 150,
                    sttBaseTec = 7, sttBasePhy = 10, sttBaseSpi = 4,
                    sttBaseA = 8, sttBaseB = 7, sttBaseC = 7, sttBaseD = 8, sttBaseE = 7, sttBaseF = 7,
                    skills = mapOf("lvFig" to 2, "lvSco" to 1, "lvEnh" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    artSlots = mapOf("練技" to listOf("キャッツアイ")),
                    weapons = listOf(
                        WeaponEntry("バスタードソード", "1H両", reqStr = 17, hitMod = 0, k = 17, critical = 10, category = "ソード", skillKey = "lvFig"),
                        WeaponEntry("バスタードソード", "2H", reqStr = 17, hitMod = 0, k = 27, critical = 10, category = "ソード", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    itemsText = "スカウト用ツール / 救命草×2 / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "救命草" to 2, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "core_02_dwarf_paladin",
                title = "ドワーフの神官戦士（炎無効タンク）",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.CORE_STARTER,
                catchphrase = "［炎身］で炎ブレス完全無効！前線回復と壁役を担う頼れる重装神官",
                sheet = CharacterSheet(
                    id = "sample_core_02", group = "sample", characterName = "ドワーフの神官戦士",
                    race = "ドワーフ", raceAbility = "［暗視］［剣の加護／炎身］",
                    birth = "神官", faith = "ライフォス", sin = 0,
                    exp = 3000, initialExp = 3000, money = 100,
                    sttBaseTec = 6, sttBasePhy = 10, sttBaseSpi = 7,
                    sttBaseA = 13, sttBaseB = 4, sttBaseC = 7, sttBaseD = 8, sttBaseE = 4, sttBaseF = 13,
                    skills = mapOf("lvPri" to 2, "lvFig" to 1),
                    featSlots = mapOf("1" to "《魔法拡大/数》"),
                    weapons = listOf(
                        WeaponEntry("ヘビーメイス", "1H両", reqStr = 15, hitMod = 1, k = 20, critical = 12, category = "メイス", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("スプリントアーマー", "金属鎧", reqStr = 15, evaMod = 0, defPoint = 5),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    accessories = buildAccList("腰" to "聖印"),
                    itemsText = "魔香草 / 救命草 / 冒険者セット"
                ),
                extraConsumables = listOf("魔香草" to 1, "救命草" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "core_03_elf_sorcerer",
                title = "エルフの真語魔術師（王道火力・識者）",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.CORE_STARTER,
                catchphrase = "《ターゲッティング》攻撃魔法とセージ魔物知識判定を担う定番後衛",
                sheet = CharacterSheet(
                    id = "sample_core_03", group = "sample", characterName = "エルフの真語魔術師",
                    race = "エルフ", raceAbility = "［暗視］［剣の加護／優しき水］", birth = "妖精使い", sin = 0,
                    exp = 3000, initialExp = 3000, money = 290,
                    sttBaseTec = 9, sttBasePhy = 4, sttBaseSpi = 10,
                    sttBaseA = 7, sttBaseB = 8, sttBaseC = 3, sttBaseD = 7, sttBaseE = 9, sttBaseF = 8,
                    skills = mapOf("lvSor" to 2, "lvSag" to 2),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("メイジスタッフ", "2H", reqStr = 1, hitMod = 1, k = 11, critical = 12, category = "スタッフ", skillKey = "lvSor", note = "@防護点+1")
                    ),
                    armors = listOf(
                        ArmorEntry("ソフトレザー", "非金属鎧", reqStr = 7, evaMod = 0, defPoint = 3),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList("右手" to "知性の指輪"),
                    itemsText = "魔香草×2 / 冒険者セット"
                ),
                extraConsumables = listOf("魔香草" to 2, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "core_04_nightmare_wizard",
                title = "ナイトメアの深智魔導師（真語＆操霊）",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.CORE_STARTER,
                catchphrase = "初期から真語・操霊・深智魔法を使い分ける多芸な魔導師",
                sheet = CharacterSheet(
                    id = "sample_core_04", group = "sample", characterName = "ナイトメアの深智魔導師",
                    race = "ナイトメア（人間生まれ）", raceAbility = "［異貌］［弱点（土属性+2）］", birth = "魔術師", sin = 1,
                    exp = 3000, initialExp = 3000, money = 240,
                    sttBaseTec = 7, sttBasePhy = 10, sttBaseSpi = 13,
                    sttBaseA = 7, sttBaseB = 7, sttBaseC = 4, sttBaseD = 4, sttBaseE = 8, sttBaseF = 7,
                    skills = mapOf("lvSor" to 1, "lvCon" to 1, "lvSag" to 2),
                    featSlots = mapOf("1" to "《ターゲッティング》"),
                    weapons = listOf(
                        WeaponEntry("メイジスタッフ", "2H", reqStr = 1, hitMod = 1, k = 11, critical = 12, category = "スタッフ", skillKey = "lvSor", note = "@防護点+1")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "魔香草×2 / 魔晶石（3点） / 冒険者セット"
                ),
                extraConsumables = listOf("魔香草" to 2, "魔晶石（3点）" to 1, "冒険者セット" to 1)
            ),

            // =================================================================
            // IV. メイガスアーツ公式サンプルキャラクター（4種：MA p.4〜7 初期Lv2＆高Lv11）
            // =================================================================
            SampleCharacterTemplate(
                sampleId = "ma_01_melia_geomancer_lv2",
                title = "メリアの天地使い戦士（初期作成 Lv2）",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.MAGUS_ARTS,
                catchphrase = "生命25・HP28のタフな前衛！練技と相域【天相：降雷】で必中追撃する天地使い（MA p.4-5）",
                sheet = CharacterSheet(
                    id = "sample_ma_01", group = "sample", characterName = "メリアの天地使い戦士",
                    race = "メリア", raceAbility = "［繁茂する生命（短命種）］",
                    gender = "男", age = "3", birth = "練体士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 30,
                    sttBaseTec = 9, sttBasePhy = 9, sttBaseSpi = 11,
                    sttBaseA = 3, sttBaseB = 3, sttBaseC = 6, sttBaseD = 16, sttBaseE = 1, sttBaseF = 1,
                    skills = mapOf("lvFig" to 2, "lvEnh" to 1, "lvGeo" to 1),
                    featSlots = mapOf("1" to "《全力攻撃Ⅰ》"),
                    artSlots = mapOf(
                        "練技" to listOf("キャッツアイ"),
                        "相域" to listOf("天相:降雷")
                    ),
                    weapons = listOf(
                        WeaponEntry("ヘビーメイス", "1H両", reqStr = 15, hitMod = 1, k = 20, critical = 12, category = "メイス", skillKey = "lvFig"),
                        WeaponEntry("ヘビーメイス", "2H", reqStr = 15, hitMod = 1, k = 30, critical = 12, category = "メイス", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    accessories = buildAccList("耳" to "初心のジオグラフ"),
                    itemsText = "アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ma_02_melia_geomancer_lv11",
                title = "メリアの天地使い戦士（高レベル Lv11）",
                roleFilter = RoleFilter.VANGUARD,
                seriesFilter = SeriesFilter.MAGUS_ARTS,
                catchphrase = "HP95！〈太極のジオグラフ〉＋《相克の標的》《相克の別離》で戦場を支配する熟練天地使い（MA p.5）",
                sheet = CharacterSheet(
                    id = "sample_ma_02", group = "sample", characterName = "メリアの天地使い戦士（Lv11）",
                    race = "メリア", raceAbility = "［繁茂する生命（短命種）］",
                    gender = "男", age = "7", birth = "練体士", sin = 0,
                    adventurerRank = "センチネル", honor = 900,
                    exp = 55000, initialExp = 3000, earnedExp = 52000, money = 1200,
                    sttBaseTec = 9, sttBasePhy = 9, sttBaseSpi = 11,
                    sttBaseA = 3, sttBaseB = 3, sttBaseC = 6, sttBaseD = 16, sttBaseE = 1, sttBaseF = 1,
                    sttGrowA = 6, sttGrowB = 7, sttGrowC = 9, sttGrowD = 7, sttGrowE = 1, sttGrowF = 4,
                    sttAddA = 2,
                    skills = mapOf("lvFig" to 11, "lvEnh" to 6, "lvGeo" to 10),
                    featSlots = mapOf(
                        "1" to "《全力攻撃Ⅱ》",
                        "3" to "《武器習熟A/メイス》",
                        "5" to "《相克の標的》",
                        "7" to "《頑強》",
                        "9" to "《相克の別離》",
                        "11" to "《防具習熟A/非金属鎧》",
                        "auto_fig7" to "《タフネス》"
                    ),
                    artSlots = mapOf(
                        "練技" to listOf("キャッツアイ", "マッスルベアー", "ビートルスキン", "ガゼルフット", "リカバリィ", "ストロングブラッド"),
                        "相域" to listOf(
                            "天相:降雷", "天相:導きの矢", "天相:因果",
                            "地相:地脈の吸収", "地相:巻き上がる砂塵の鎧", "地相:蜃気楼",
                            "人相:活", "人相:反撃の意思", "人相:夢喰い", "人相:残像"
                        )
                    ),
                    weapons = listOf(
                        WeaponEntry("ポールメイス+1", "2H", reqStr = 20, hitMod = 2, k = 40, critical = 12, extraDb = 1, category = "メイス", skillKey = "lvFig", note = "魔法の武器")
                    ),
                    armors = listOf(
                        ArmorEntry("ボーンベスト+1", "非金属鎧", reqStr = 21, evaMod = 0, defPoint = 8),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList(
                        "頭" to "セーフティメット",
                        "耳" to "瞬脈の念珠（+2）",
                        "首" to "熊の爪",
                        "背中" to "英雄のマント",
                        "右手" to "宗匠の腕輪",
                        "左手" to "正しき信念のリング",
                        "腰" to "ブラックベルト",
                        "足" to "幸運の羽",
                        "他" to "太極のジオグラフ"
                    ),
                    itemsText = "瞬脈の念珠（+2）×2 / 相克の念珠×2 / アウェイクポーション / 冒険者セット"
                ),
                extraConsumables = listOf("瞬脈の念珠（+2）" to 2, "相克の念珠" to 2, "アウェイクポーション" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ma_03_human_warleader_lv2",
                title = "人間の神官軍師（初期作成 Lv2）",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.MAGUS_ARTS,
                catchphrase = "知力18・精神18！イーヴ神聖魔法と鼓咆【怒涛の攻陣Ⅰ】＋先制・魔物知識を一手に担う軍師（MA p.6-7）",
                sheet = CharacterSheet(
                    id = "sample_ma_03", group = "sample", characterName = "人間の神官軍師",
                    race = "人間", raceAbility = "［剣の加護／運命変転］",
                    gender = "女", age = "17", birth = "神官", faith = "“奈落の盾神”イーヴ", sin = 0,
                    exp = 3000, initialExp = 3000, money = 160,
                    sttBaseTec = 4, sttBasePhy = 8, sttBaseSpi = 9,
                    sttBaseA = 4, sttBaseB = 8, sttBaseC = 5, sttBaseD = 5, sttBaseE = 9, sttBaseF = 9,
                    skills = mapOf("lvPri" to 2, "lvSag" to 1, "lvWar" to 1),
                    featSlots = mapOf("1" to "《魔法拡大/数》"),
                    artSlots = mapOf("鼓咆" to listOf("怒涛の攻陣Ⅰ")),
                    weapons = listOf(
                        WeaponEntry("パンチ", "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("ハードレザー", "非金属鎧", reqStr = 13, evaMod = 0, defPoint = 4),
                        ArmorEntry("ラウンドシールド", "盾", reqStr = 8, evaMod = 0, defPoint = 1)
                    ),
                    accessories = buildAccList("首" to "聖印", "手" to "軍師徽章"),
                    itemsText = "魔晶石（3点） / 冒険者セット"
                ),
                extraConsumables = listOf("魔晶石（3点）" to 1, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "ma_04_human_warleader_lv11",
                title = "人間の神官軍師（高レベル Lv11）",
                roleFilter = RoleFilter.MAGIC_SUPPORT,
                seriesFilter = SeriesFilter.MAGUS_ARTS,
                catchphrase = "知力30(+5)！【陣率：軍師の知略】先制14＆鼓咆・陣率11種＆イーヴ神聖Lv11の総司令官（MA p.7）",
                sheet = CharacterSheet(
                    id = "sample_ma_04", group = "sample", characterName = "人間の神官軍師（Lv11）",
                    race = "人間", raceAbility = "［剣の加護／運命変転］",
                    gender = "女", age = "21", birth = "神官", faith = "“奈落の盾神”イーヴ", sin = 0,
                    adventurerRank = "センチネル", honor = 900,
                    exp = 55000, initialExp = 3000, earnedExp = 52000, money = 1500,
                    sttBaseTec = 4, sttBasePhy = 8, sttBaseSpi = 9,
                    sttBaseA = 4, sttBaseB = 8, sttBaseC = 5, sttBaseD = 5, sttBaseE = 9, sttBaseF = 9,
                    sttGrowA = 1, sttGrowB = 4, sttGrowC = 6, sttGrowD = 7, sttGrowE = 10, sttGrowF = 7,
                    sttAddE = 2,
                    skills = mapOf("lvPri" to 11, "lvSag" to 9, "lvWar" to 8),
                    featSlots = mapOf(
                        "1" to "《魔法拡大/数》",
                        "3" to "《MP軽減/プリースト》",
                        "5" to "△《先陣の才覚》",
                        "7" to "《鼓咆陣率追加Ⅲ》",
                        "9" to "《マナセーブ》",
                        "11" to "《キャパシティ》",
                        "auto_sag5" to "《鋭い目》",
                        "auto_sag7" to "《弱点看破》",
                        "auto_pri11" to "《ルーンマスター》"
                    ),
                    artSlots = mapOf(
                        "鼓咆" to listOf(
                            "怒涛の攻陣Ⅰ", "怒涛の攻陣Ⅱ:旋風", "怒涛の攻陣Ⅲ:旋刃",
                            "鉄壁の防陣Ⅰ", "鉄壁の防陣Ⅱ:堅体", "鉄壁の防陣Ⅲ:甲盾",
                            "陣率:軍師の知略", "陣率:抗拒の推断Ⅰ", "陣率:抗拒の推断Ⅱ",
                            "陣率:堅固なる布陣", "陣率:効力亢進Ⅰ"
                        )
                    ),
                    weapons = listOf(
                        WeaponEntry("パンチ", "1H拳", reqStr = 0, hitMod = 0, k = 0, critical = 12, category = "格闘", skillKey = "lvFig")
                    ),
                    armors = listOf(
                        ArmorEntry("チェインメイル", "金属鎧", reqStr = 18, evaMod = -1, defPoint = 6),
                        ArmorEntry("アステリアの守り", "盾", reqStr = 17, evaMod = 0, defPoint = 3, note = "[盾徽章:軍師徽章兼用]")
                    ),
                    accessories = buildAccList(
                        "頭" to "とんがり帽子",
                        "顔" to "ひらめき眼鏡",
                        "首" to "聖印",
                        "背中" to "栄誉の軍師徽章",
                        "右手" to "叡智の腕輪",
                        "左手" to "信念のリング",
                        "腰" to "不撓のバックル",
                        "足" to "幸運の羽",
                        "他" to "学王の証"
                    ),
                    honorItems = listOf(
                        HonorItemEntry("称号：救世主", 500),
                        HonorItemEntry("称号：騎士団長", 200),
                        HonorItemEntry("称号：マナセーブ", 80),
                        HonorItemEntry("栄誉の軍師徽章", 100),
                        HonorItemEntry("軍師専用加工：〈盾徽章〉（アステリアの守り）", 20)
                    ),
                    itemsText = "魔晶石（5点）×5 / 魔香草×5 / 冒険者セット"
                ),
                extraConsumables = listOf("魔晶石（5点）" to 5, "魔香草" to 5, "冒険者セット" to 1)
            ),
            // =================================================================
            // V. 『バトルマスタリー』（p.5）公式サンプルキャラクター2種（Lv.2 & Lv.11）
            // =================================================================
            SampleCharacterTemplate(
                sampleId = "bm_01_lycanthrope_battledancer_lv2",
                title = "リカントの戦舞士（初期Lv.2）",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.BATTLE_MASTERY,
                catchphrase = "《両手利き》＋追加宣言枠《牽制攻撃Ⅰ》で双剣を舞わせる公式初期戦舞士（BM p.5）",
                sheet = CharacterSheet(
                    id = "sample_bm_01", group = "sample", characterName = "リカントの戦舞士",
                    race = "リカント", raceAbility = "［暗視（獣変貌）］［獣変貌］", birth = "軽戦士", sin = 0,
                    exp = 3000, initialExp = 3000, money = 396,
                    sttBaseTec = 13, sttBasePhy = 6, sttBaseSpi = 6,
                    sttBaseA = 5, sttBaseB = 5, sttBaseC = 9, sttBaseD = 6, sttBaseE = 8, sttBaseF = 2,
                    skills = mapOf("lvBat" to 2, "lvSco" to 1, "lvRan" to 1),
                    featSlots = mapOf("1" to "《両手利き》", "bat" to "《牽制攻撃Ⅰ》"),
                    weapons = listOf(
                        WeaponEntry("ブロードソード", "1H", reqStr = 15, hitMod = 0, k = 15, critical = 10, category = "ソード", skillKey = "lvBat"),
                        WeaponEntry("ブロードソード", "1H", reqStr = 15, hitMod = 0, k = 15, critical = 10, category = "ソード", skillKey = "lvBat")
                    ),
                    armors = listOf(
                        ArmorEntry("ポイントガード", "非金属鎧", reqStr = 1, evaMod = 1, defPoint = 0),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    itemsText = "スカウト用ツール / アウェイクポーション / 救命草×3 / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "アウェイクポーション" to 1, "救命草" to 3, "冒険者セット" to 1)
            ),
            SampleCharacterTemplate(
                sampleId = "bm_02_lycanthrope_battledancer_lv11",
                title = "リカントの戦舞士（熟練Lv.11）",
                roleFilter = RoleFilter.LIGHT_MELEE,
                seriesFilter = SeriesFilter.BATTLE_MASTERY,
                catchphrase = "《二刀無双》《舞い流し》《変幻自在Ⅰ》＋フランベルジュ二刀流の公式高Lv戦舞士！（BM p.5）",
                sheet = CharacterSheet(
                    id = "sample_bm_02", group = "sample", characterName = "リカントの戦舞士（Lv11）",
                    race = "リカント", raceAbility = "［暗視（獣変貌）］［獣変貌］", birth = "踊り子", sin = 0,
                    exp = 55350, initialExp = 3000, earnedExp = 52350, money = 15900, honor = 850,
                    sttBaseTec = 13, sttBasePhy = 6, sttBaseSpi = 6,
                    sttBaseA = 5, sttBaseB = 5, sttBaseC = 9, sttBaseD = 6, sttBaseE = 8, sttBaseF = 2,
                    sttGrowA = 6, sttGrowB = 6, sttGrowC = 7, sttGrowD = 6, sttGrowE = 5, sttGrowF = 8,
                    skills = mapOf("lvBat" to 11, "lvSco" to 10, "lvEnh" to 6, "lvRan" to 1),
                    featSlots = mapOf(
                        "1" to "《両手利き》",
                        "3" to "《武器習熟A/ソード》",
                        "5" to "《二刀流》",
                        "7" to "《必殺攻撃Ⅲ》",
                        "9" to "《変幻自在Ⅰ》",
                        "11" to "《二刀無双》",
                        "bat" to "《牽制攻撃Ⅰ》"
                    ),
                    artSlots = mapOf(
                        "練技" to listOf("ガゼルフット", "キャッツアイ", "ストロングブラッド", "ビートルスキン", "マッスルベアー", "リカバリィ")
                    ),
                    weapons = listOf(
                        WeaponEntry("フランベルジュ", "1H", reqStr = 23, hitMod = 1, k = 28, critical = 10, category = "ソード", skillKey = "lvBat"),
                        WeaponEntry("フランベルジュ", "1H", reqStr = 23, hitMod = 1, k = 28, critical = 10, category = "ソード", skillKey = "lvBat"),
                        WeaponEntry("フランベルジュ", "2H", reqStr = 23, hitMod = 1, k = 38, critical = 10, category = "ソード", skillKey = "lvBat")
                    ),
                    armors = listOf(
                        ArmorEntry("ポイントガード＋1", "非金属鎧", reqStr = 1, evaMod = 1, defPoint = 1, note = "グラップラー専用"),
                        ArmorEntry("", "盾", reqStr = 0, evaMod = 0, defPoint = 0)
                    ),
                    accessories = buildAccList(
                        "頭" to "ひらめき眼鏡",
                        "耳" to "熊の爪",
                        "背中" to "野伏のマント",
                        "右手" to "剛力の腕輪",
                        "左手" to "信念のリング",
                        "腰" to "レースアップコルセット",
                        "足" to "妖精の羽",
                        "他" to "ブレードスカート"
                    ),
                    honorItems = listOf(HonorItemEntry("専用装飾品：〈レースアップコルセット〉", 50)),
                    itemsText = "スカウト用ツール / 救命草×10 / 魔香草×10 / 陽光の魔符(+1)×4・(+2)×2・(+3)×2 / 月光の魔符(+1)×4・(+2)×2・(+3)×2 / 魔晶石(3点)×10 / 冒険者セット"
                ),
                extraConsumables = listOf("スカウト用ツール" to 1, "救命草" to 10, "魔香草" to 10, "魔晶石（3点）" to 10, "冒険者セット" to 1)
            )
        )
    }

    /**
     * おすすめ一括編成セット
     */
    val RECOMMENDED_AR_PARTY_IDS = listOf(
        "ar_01_spriggan_heavy_warrior",
        "ar_07_shadow_archer",
        "ar_03_highman_fairy_tamer",
        "ar_04_flowlight_priest"
    )

    val RECOMMENDED_CORE_PARTY_IDS = listOf(
        "core_01_human_vanguard",
        "ar_15_combat_runefolk_fencer",
        "core_03_elf_sorcerer",
        "core_02_dwarf_paladin"
    )

    fun filterSamples(
        role: RoleFilter = RoleFilter.ALL,
        series: SeriesFilter = SeriesFilter.ALL,
        query: String = ""
    ): List<SampleCharacterTemplate> {
        val q = query.trim().lowercase()
        return ALL_SAMPLES.filter { t ->
            val rOk = role == RoleFilter.ALL || t.roleFilter == role
            val sOk = series == SeriesFilter.ALL || t.seriesFilter == series
            if (!rOk || !sOk) return@filter false
            if (q.isEmpty()) return@filter true
            t.title.lowercase().contains(q) ||
                t.sheet.race.lowercase().contains(q) ||
                t.catchphrase.lowercase().contains(q) ||
                t.sheet.raceAbility.lowercase().contains(q)
        }
    }

    /**
     * サンプルテンプレートから独立したプレイヤー用PCシートを生成して保存・パーティ加入させる
     */
    fun instantiateToParty(
        context: Context,
        template: SampleCharacterTemplate,
        customName: String? = null
    ): CharacterSheet {
        val existing = CharacterRepository.loadAll(context)
        val baseTitle = customName?.trim()?.takeIf { it.isNotEmpty() } ?: template.title
        val sameNameCount = existing.count {
            it.characterName == baseTitle || it.characterName.startsWith("$baseTitle#")
        }
        val finalName = if (customName == null && sameNameCount > 0) {
            "$baseTitle#${sameNameCount + 1}"
        } else {
            baseTitle
        }

        // まず装備品から所持インベントリを構築
        val rawClone = template.sheet.copy(
            id = UUID.randomUUID().toString(),
            group = "pc",
            characterName = finalName,
            inParty = true,
            sampleOriginId = template.sampleId,
            ownedInventory = emptyList(),
            inventoryInitialized = false
        )
        val withEquipInv = CharacterRepository.migrateLegacyInventoryIfNeeded(context, rawClone)

        // さらにサンプルの所持消耗品・道具類をインベントリへ追加
        val db = com.example.sw25floating.data.Sw25Database.getInstance(context)
        val catalog = db.loadShopCatalogItems()
        val inv = withEquipInv.ownedInventory.toMutableList()
        for ((itemName, qty) in template.extraConsumables) {
            if (qty <= 0) continue
            val matched = catalog.firstOrNull { it.name == itemName }
            val itemId = matched?.id ?: "sample_item_$itemName"
            val kind = matched?.kind ?: "gear"
            val existIdx = inv.indexOfFirst { it.itemId == itemId || (it.name == itemName && it.kind == kind) }
            if (existIdx >= 0) {
                // migrateLegacyInventoryIfNeeded で未登録だった消耗品のみ加算、既存防具（クロースアーマー控え等）は+1
                val cur = inv[existIdx]
                if (itemName == "クロースアーマー") {
                    inv[existIdx] = cur.copy(quantity = cur.quantity + qty)
                }
            } else {
                inv.add(
                    OwnedItemEntry(
                        itemId = itemId,
                        name = itemName,
                        kind = kind,
                        subCategory = matched?.subCategoryJa ?: "一般装備",
                        unitPrice = matched?.basePrice ?: 0,
                        quantity = qty
                    )
                )
            }
        }

        // ライダー技能習得サンプルには所持品または初期適正に応じた契約騎獣を自動セットアップ
        val autoMountCfg = when {
            withEquipInv.mountConfig.enabled -> withEquipInv.mountConfig
            inv.any { it.name.contains("ミニバイク") } -> CharacterMountConfig(
                enabled = true,
                mountId = "mount_magitech_magic_minibike",
                customName = "魔動ミニバイク",
                contractType = "rental",
                defaultMounted = true
            )
            withEquipInv.skillLevel("lvRid") > 0 -> CharacterMountConfig(
                enabled = true,
                mountId = "mount_animal_horse",
                customName = "ホース",
                contractType = "rental",
                defaultMounted = true
            )
            else -> withEquipInv.mountConfig
        }
        val autoGolemCfg = if (!withEquipInv.golemConfig.enabled && withEquipInv.skillLevel("lvCon") >= 3) {
            CharacterGolemConfig(
                enabled = true,
                golemMonsterId = "mon_ゴーレム_lv2_オーク",
                customName = "オーク",
                useSuperiorMaterial = true
            )
        } else {
            withEquipInv.golemConfig
        }

        val logged = withEquipInv.copy(
            ownedInventory = inv,
            mountConfig = autoMountCfg,
            golemConfig = autoGolemCfg
        ).withAppendedAssetLog(
            timestamp = CharacterRepository.nowTimestamp(),
            source = "サンプル加入",
            expDelta = 0,
            moneyDelta = 0,
            reason = "サンプル群「${template.title}」をパーティへ追加（初期EXP ${rawClone.initialExp} / 残所持金 ${rawClone.money}G）"
        )
        CharacterRepository.upsert(context, logged)
        return logged
    }
}
